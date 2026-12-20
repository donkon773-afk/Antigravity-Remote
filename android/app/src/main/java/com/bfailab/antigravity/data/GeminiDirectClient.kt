package com.bfailab.antigravity.data

import android.content.Context
import androidx.annotation.StringRes
import com.bfailab.antigravity.R
import com.bfailab.antigravity.model.ChatMessage
import com.bfailab.antigravity.model.MessageRole
import com.bfailab.antigravity.model.ThinkingLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Direct standalone Gemini REST SSE client so the Android app works anywhere
 * without requiring a PC bridge. Supports real-time token streaming, native
 * `thinkingConfig` reasoning deltas, multi-turn context, and instant cancellation.
 */
class GeminiDirectClient(
    private val appContext: Context? = null,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun s(@StringRes resId: Int, fallback: String, vararg args: Any): String {
        val ctx = appContext ?: return fallback
        return LocaleHelper.getString(ctx, resId, *args)
    }

    suspend fun verifyApiKey(apiKey: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val url = "https://generativelanguage.googleapis.com/v1beta/models?key=$encodedKey&pageSize=10"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException("Gemini HTTP ${resp.code}: ${body.take(260)}")
                }
                // Count models returned
                body.split("\"name\":").size - 1
            }
        }
    }

    fun streamChat(
        apiKey: String,
        model: String,
        history: List<ChatMessage>,
        systemInstructions: String,
        thinkingLevel: ThinkingLevel,
    ): Flow<StreamEvent> = callbackFlow {
        if (apiKey.isBlank()) {
            trySend(
                StreamEvent.Error(
                    s(
                        R.string.err_missing_gemini_key,
                        "Gemini API Key is not set. Open Connection Settings and enter a key from aistudio.google.com/app/api-keys.",
                    )
                )
            )
            close()
            return@callbackFlow
        }

        val cleanModel = model.trim().ifBlank { "gemini-2.5-flash" }
        val encodedModel = URLEncoder.encode(cleanModel, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:streamGenerateContent?alt=sse&key=$encodedKey"

        val bodyJson = buildJsonObject {
            putJsonArray("contents") {
                history.takeLast(28)
                    .filter { it.role != MessageRole.SYSTEM && it.content.isNotBlank() }
                    .forEach { msg ->
                        addJsonObject {
                            put("role", if (msg.role == MessageRole.USER) "user" else "model")
                            putJsonArray("parts") {
                                addJsonObject { put("text", msg.content) }
                            }
                        }
                    }
            }
            if (systemInstructions.isNotBlank()) {
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") {
                        addJsonObject { put("text", systemInstructions.trim()) }
                    }
                }
            }
            val supportsThinking =
                cleanModel.contains("2.5") || cleanModel.contains("3.") || cleanModel.contains("thinking")
            if (supportsThinking && thinkingLevel != ThinkingLevel.OFF) {
                putJsonObject("generationConfig") {
                    putJsonObject("thinkingConfig") {
                        put("includeThoughts", true)
                        if (thinkingLevel.budgetTokens > 0) {
                            put("thinkingBudget", thinkingLevel.budgetTokens)
                        }
                    }
                }
            }
        }.toString()

        val req = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody(jsonMediaType))
            .header("Accept", "text/event-stream")
            .build()

        val call: Call = httpClient.newCall(req)
        val thread = Thread {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.string().orEmpty()
                        trySend(StreamEvent.Error("Gemini HTTP ${resp.code}: ${errBody.take(360)}"))
                        close()
                        return@use
                    }
                    val source = resp.body?.source()
                    if (source == null) {
                        trySend(StreamEvent.Error(s(R.string.err_gemini_empty_stream, "Empty SSE stream from Gemini API")))
                        close()
                        return@use
                    }
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (line.startsWith("data:")) {
                            val data = line.removePrefix("data:").trim()
                            val events = SseParser.parseGeminiSseData(data)
                            events.forEach { trySend(it) }
                        }
                    }
                    trySend(StreamEvent.Done())
                    close()
                }
            } catch (e: IOException) {
                if (!call.isCanceled()) {
                    val detail = e.message ?: e.javaClass.simpleName
                    trySend(StreamEvent.Error(s(R.string.err_gemini_network, "Gemini API network error: $detail", detail)))
                }
                close()
            } catch (e: Exception) {
                val detail = e.message ?: e.javaClass.simpleName
                trySend(StreamEvent.Error(s(R.string.err_gemini_stream, "Gemini stream error: $detail", detail)))
                close()
            }
        }
        thread.start()

        awaitClose {
            call.cancel()
        }
    }
}
