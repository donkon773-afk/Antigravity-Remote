package com.bfailab.antigravity.data

import android.content.Context
import androidx.annotation.StringRes
import com.bfailab.antigravity.R
import com.bfailab.antigravity.model.ArtifactSummary
import com.bfailab.antigravity.model.BridgeHealth
import com.bfailab.antigravity.model.ChatMessage
import com.bfailab.antigravity.model.Conversation
import com.bfailab.antigravity.model.MessageRole
import com.bfailab.antigravity.model.ModelOption
import com.bfailab.antigravity.model.TokenUsage
import com.bfailab.antigravity.model.ToolCallItem
import com.bfailab.antigravity.model.ToolCallStatus
import com.bfailab.antigravity.model.WorkspaceFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class BridgeConversationDetail(
    val conversation: Conversation,
    val messages: List<ChatMessage>,
    val artifacts: List<ArtifactSummary>,
)

/**
 * Native HTTP + SSE client for the Antigravity PC Companion Bridge (`bridge/server.py`).
 */
class AntigravityBridgeClient(
    private val appContext: Context? = null,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // Infinite read timeout for SSE streams
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) {
    private fun s(@StringRes resId: Int, fallback: String, vararg args: Any): String {
        val ctx = appContext ?: return fallback
        return LocaleHelper.getString(ctx, resId, *args)
    }
    private val probeClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(2200, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .writeTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    private fun Request.Builder.withAuth(token: String): Request.Builder {
        if (token.isNotBlank()) {
            header("Authorization", "Bearer ${token.trim()}")
        }
        return this
    }

    suspend fun checkHealth(baseUrl: String, token: String): Result<BridgeHealth> =
        executeHealthCheck(httpClient, baseUrl, token)

    suspend fun checkHealthFast(baseUrl: String, token: String): Result<BridgeHealth> =
        executeHealthCheck(probeClient, baseUrl, token)

    private suspend fun executeHealthCheck(
        client: OkHttpClient,
        baseUrl: String,
        token: String,
    ): Result<BridgeHealth> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${normalizeBaseUrl(baseUrl)}/api/v1/health"
                val req = Request.Builder().url(url).get().withAuth(token).build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IOException("HTTP ${resp.code}: $body")
                    }
                    val obj = json.parseToJsonElement(body).jsonObject
                    val authRequired = obj["authRequired"]?.jsonPrimitive?.booleanOrNull == true
                    val authenticated = obj["authenticated"]?.jsonPrimitive?.booleanOrNull ?: true
                    if (authRequired && !authenticated) {
                        throw IOException(
                            s(
                                R.string.err_bridge_auth_mismatch,
                                "Authentication error: binding token does not match PC Bridge",
                            )
                        )
                    }
                    BridgeHealth(
                        status = obj["status"]?.jsonPrimitive?.content ?: "ok",
                        service = obj["service"]?.jsonPrimitive?.content.orEmpty(),
                        version = obj["version"]?.jsonPrimitive?.content.orEmpty(),
                        engine = obj["engine"]?.jsonPrimitive?.content.orEmpty(),
                        sdkInstalled = obj["sdkInstalled"]?.jsonPrimitive?.booleanOrNull == true,
                        geminiKeyConfigured = obj["geminiKeyConfigured"]?.jsonPrimitive?.booleanOrNull == true,
                        workspace = obj["workspace"]?.jsonPrimitive?.content.orEmpty(),
                        hostname = obj["hostname"]?.jsonPrimitive?.content.orEmpty(),
                        authRequired = authRequired,
                        authenticated = authenticated,
                        bindingId = obj["bindingId"]?.jsonPrimitive?.content.orEmpty(),
                        boundDevice = obj["boundDevice"]?.jsonPrimitive?.content.orEmpty(),
                        lanIps = obj["lanIps"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.content.takeIf(String::isNotBlank) },
                    )
                }
            }
        }

    suspend fun listModels(baseUrl: String, token: String): Result<List<ModelOption>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${normalizeBaseUrl(baseUrl)}/api/v1/models"
                val req = Request.Builder().url(url).get().withAuth(token).build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: $body")
                    val arr = json.parseToJsonElement(body).jsonObject["models"]?.jsonArray.orEmpty()
                    arr.map { el ->
                        val o = el.jsonObject
                        ModelOption(
                            id = o["id"]?.jsonPrimitive?.content.orEmpty(),
                            name = o["name"]?.jsonPrimitive?.content.orEmpty(),
                            provider = o["provider"]?.jsonPrimitive?.content.orEmpty(),
                            supportsThinking = o["supportsThinking"]?.jsonPrimitive?.booleanOrNull ?: true,
                            badge = o["badge"]?.jsonPrimitive?.content.orEmpty(),
                        )
                    }
                }
            }
        }

    suspend fun listWorkspaceFiles(baseUrl: String, token: String): Result<Pair<String, List<WorkspaceFile>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${normalizeBaseUrl(baseUrl)}/api/v1/workspace/files"
                val req = Request.Builder().url(url).get().withAuth(token).build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: $body")
                    val obj = json.parseToJsonElement(body).jsonObject
                    val ws = obj["workspace"]?.jsonPrimitive?.content.orEmpty()
                    val files = obj["files"]?.jsonArray.orEmpty().map { el ->
                        val o = el.jsonObject
                        WorkspaceFile(
                            path = o["path"]?.jsonPrimitive?.content.orEmpty(),
                            sizeBytes = o["sizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                        )
                    }
                    ws to files
                }
            }
        }

    suspend fun listConversations(
        baseUrl: String,
        token: String,
        includeArchived: Boolean = false,
        includeDesktop: Boolean = true,
    ): Result<List<Conversation>> = withContext(Dispatchers.IO) {
        runCatching {
            val url =
                "${normalizeBaseUrl(baseUrl)}/api/v1/conversations?includeArchived=$includeArchived&includeDesktop=$includeDesktop"
            val req = Request.Builder().url(url).get().withAuth(token).build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: $body")
                val arr = json.parseToJsonElement(body).jsonObject["conversations"]?.jsonArray.orEmpty()
                arr.map { parseConversation(it.jsonObject) }
            }
        }
    }

    suspend fun createConversation(
        baseUrl: String,
        token: String,
        title: String,
        model: String,
        systemInstructions: String,
    ): Result<Conversation> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${normalizeBaseUrl(baseUrl)}/api/v1/conversations"
            val payload = buildJsonObject {
                put("title", title)
                put("model", model)
                put("systemInstructions", systemInstructions)
            }.toString()
            val req = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(jsonMediaType))
                .withAuth(token)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: $body")
                val convObj = json.parseToJsonElement(body).jsonObject["conversation"]?.jsonObject
                    ?: throw IOException("Missing conversation object")
                parseConversation(convObj)
            }
        }
    }

    suspend fun getConversationDetail(
        baseUrl: String,
        token: String,
        conversationId: String,
    ): Result<BridgeConversationDetail> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(conversationId, "UTF-8")
            val url = "${normalizeBaseUrl(baseUrl)}/api/v1/conversations/$encodedId"
            val req = Request.Builder().url(url).get().withAuth(token).build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: $body")
                val root = json.parseToJsonElement(body).jsonObject
                val conv = parseConversation(root["conversation"]?.jsonObject ?: JsonObject(emptyMap()))
                val messages = root["messages"]?.jsonArray.orEmpty().map { parseMessage(it.jsonObject) }
                val artifacts = root["artifacts"]?.jsonArray.orEmpty().map { el ->
                    val o = el.jsonObject
                    ArtifactSummary(
                        name = o["name"]?.jsonPrimitive?.content.orEmpty(),
                        path = o["path"]?.jsonPrimitive?.content.orEmpty(),
                        sizeBytes = o["sizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                        updatedAt = o["updatedAt"]?.jsonPrimitive?.content.orEmpty(),
                    )
                }
                BridgeConversationDetail(conv, messages, artifacts)
            }
        }
    }

    suspend fun updateConversation(
        baseUrl: String,
        token: String,
        conversationId: String,
        title: String? = null,
        pinned: Boolean? = null,
        starred: Boolean? = null,
        archived: Boolean? = null,
    ): Result<Conversation> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(conversationId, "UTF-8")
            val url = "${normalizeBaseUrl(baseUrl)}/api/v1/conversations/$encodedId"
            val payload = buildJsonObject {
                title?.let { put("title", it) }
                pinned?.let { put("pinned", it) }
                starred?.let { put("starred", it) }
                archived?.let { put("archived", it) }
            }.toString()
            val req = Request.Builder()
                .url(url)
                .patch(payload.toRequestBody(jsonMediaType))
                .withAuth(token)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: $body")
                val convObj = json.parseToJsonElement(body).jsonObject["conversation"]?.jsonObject
                    ?: throw IOException("Missing conversation object")
                parseConversation(convObj)
            }
        }
    }

    suspend fun deleteConversation(baseUrl: String, token: String, conversationId: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val encodedId = URLEncoder.encode(conversationId, "UTF-8")
                val url = "${normalizeBaseUrl(baseUrl)}/api/v1/conversations/$encodedId"
                val req = Request.Builder().url(url).delete().withAuth(token).build()
                httpClient.newCall(req).execute().use { resp ->
                    resp.isSuccessful
                }
            }
        }

    suspend fun cancelTurn(baseUrl: String, token: String, conversationId: String) {
        withContext(Dispatchers.IO) {
            runCatching {
                val encodedId = URLEncoder.encode(conversationId, "UTF-8")
                val url = "${normalizeBaseUrl(baseUrl)}/api/v1/conversations/$encodedId/cancel"
                val req = Request.Builder()
                    .url(url)
                    .post("{}".toRequestBody(jsonMediaType))
                    .withAuth(token)
                    .build()
                httpClient.newCall(req).execute().close()
            }
        }
    }

    suspend fun readArtifact(
        baseUrl: String,
        token: String,
        conversationId: String,
        artifactName: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(conversationId, "UTF-8")
            val encodedName = URLEncoder.encode(artifactName, "UTF-8")
            val url = "${normalizeBaseUrl(baseUrl)}/api/v1/conversations/$encodedId/artifacts/$encodedName"
            val req = Request.Builder().url(url).get().withAuth(token).build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: $body")
                json.parseToJsonElement(body).jsonObject["content"]?.jsonPrimitive?.content.orEmpty()
            }
        }
    }

    fun streamChat(
        baseUrl: String,
        token: String,
        conversationId: String,
        prompt: String,
        model: String,
        systemInstructions: String,
        thinkingEnabled: Boolean,
        geminiApiKeyFallback: String,
    ): Flow<StreamEvent> = callbackFlow {
        val encodedId = URLEncoder.encode(conversationId, "UTF-8")
        val url = "${normalizeBaseUrl(baseUrl)}/api/v1/conversations/$encodedId/chat"
        val payload = buildJsonObject {
            put("prompt", prompt)
            put("model", model)
            put("systemInstructions", systemInstructions)
            put("thinkingEnabled", thinkingEnabled)
            if (geminiApiKeyFallback.isNotBlank()) {
                put("apiKey", geminiApiKeyFallback.trim())
            }
        }.toString()

        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(jsonMediaType))
            .header("Accept", "text/event-stream")
            .withAuth(token)
            .build()

        val call: Call = httpClient.newCall(req)
        val thread = Thread {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.string().orEmpty()
                        trySend(StreamEvent.Error("Bridge HTTP ${resp.code}: ${errBody.take(300)}"))
                        close()
                        return@use
                    }
                    val source = resp.body?.source()
                    if (source == null) {
                        trySend(StreamEvent.Error(s(R.string.err_bridge_empty_stream, "Empty response stream from PC Bridge")))
                        close()
                        return@use
                    }
                    var currentEvent = "message"
                    var receivedDone = false
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        when {
                            line.startsWith("event:") -> {
                                currentEvent = line.removePrefix("event:").trim()
                            }

                            line.startsWith("data:") -> {
                                val data = line.removePrefix("data:").trim()
                                val parsed = SseParser.parseBridgeEvent(currentEvent, data)
                                if (parsed != null) {
                                    if (parsed is StreamEvent.Done) receivedDone = true
                                    trySend(parsed)
                                }
                            }
                        }
                    }
                    if (!receivedDone) {
                        trySend(StreamEvent.Done(conversationId = conversationId))
                    }
                    close()
                }
            } catch (e: IOException) {
                if (!call.isCanceled()) {
                    val detail = e.message ?: e.javaClass.simpleName
                    trySend(StreamEvent.Error(s(R.string.err_bridge_connect, "PC Bridge connection error: $detail", detail)))
                }
                close()
            } catch (e: Exception) {
                val detail = e.message ?: e.javaClass.simpleName
                trySend(StreamEvent.Error(s(R.string.err_stream_failed, "Streaming error: $detail", detail)))
                close()
            }
        }
        thread.start()

        awaitClose {
            call.cancel()
        }
    }

    private fun parseConversation(o: JsonObject): Conversation = Conversation(
        id = o["id"]?.jsonPrimitive?.content.orEmpty(),
        title = o["title"]?.jsonPrimitive?.content.orEmpty().ifBlank {
            s(R.string.new_conversation, "New chat")
        },
        summary = o["summary"]?.jsonPrimitive?.content.orEmpty(),
        model = o["model"]?.jsonPrimitive?.content.orEmpty().ifBlank { "gemini-2.5-flash" },
        workspacePath = o["workspacePath"]?.jsonPrimitive?.content.orEmpty(),
        pinned = o["pinned"]?.jsonPrimitive?.booleanOrNull == true,
        starred = o["starred"]?.jsonPrimitive?.booleanOrNull == true,
        archived = o["archived"]?.jsonPrimitive?.booleanOrNull == true,
        runState = o["runState"]?.jsonPrimitive?.content.orEmpty().ifBlank { "RUN_STATE_IDLE" },
        source = o["source"]?.jsonPrimitive?.content.orEmpty().ifBlank { "bridge" },
        createdAt = o["createdAt"]?.jsonPrimitive?.content.orEmpty(),
        updatedAt = o["updatedAt"]?.jsonPrimitive?.content.orEmpty(),
        messageCount = o["messageCount"]?.jsonPrimitive?.intOrNull ?: 0,
        artifactCount = o["artifactCount"]?.jsonPrimitive?.intOrNull ?: 0,
    )

    private fun parseMessage(o: JsonObject): ChatMessage {
        val roleStr = o["role"]?.jsonPrimitive?.content.orEmpty().lowercase()
        val role = when (roleStr) {
            "user" -> MessageRole.USER
            "system" -> MessageRole.SYSTEM
            else -> MessageRole.ASSISTANT
        }
        val tools = o["toolCalls"]?.jsonArray.orEmpty().map { el ->
            val t = el.jsonObject
            val st = when (t["status"]?.jsonPrimitive?.content.orEmpty().lowercase()) {
                "completed", "done" -> ToolCallStatus.COMPLETED
                "error", "failed" -> ToolCallStatus.ERROR
                else -> ToolCallStatus.RUNNING
            }
            ToolCallItem(
                id = t["id"]?.jsonPrimitive?.content.orEmpty(),
                name = t["name"]?.jsonPrimitive?.content.orEmpty().ifBlank { "tool" },
                args = t["args"]?.jsonPrimitive?.content.orEmpty(),
                status = st,
                result = t["result"]?.jsonPrimitive?.content.orEmpty(),
            )
        }
        val usageObj = o["usage"]?.jsonObject
        val usage = if (usageObj != null && usageObj.isNotEmpty()) {
            TokenUsage(
                promptTokens = usageObj["promptTokens"]?.jsonPrimitive?.intOrNull ?: 0,
                outputTokens = usageObj["outputTokens"]?.jsonPrimitive?.intOrNull ?: 0,
                thoughtTokens = usageObj["thoughtTokens"]?.jsonPrimitive?.intOrNull ?: 0,
            )
        } else null

        return ChatMessage(
            id = o["id"]?.jsonPrimitive?.content.orEmpty(),
            role = role,
            content = o["content"]?.jsonPrimitive?.content.orEmpty(),
            thinking = o["thinking"]?.jsonPrimitive?.content.orEmpty(),
            toolCalls = tools,
            usage = usage,
            timestamp = o["timestamp"]?.jsonPrimitive?.content.orEmpty(),
        )
    }
}
