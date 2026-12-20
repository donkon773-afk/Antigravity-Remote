package com.bfailab.antigravity.data

import com.bfailab.antigravity.model.Conversation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Direct Connect Protocol v1 HTTP+JSON client for Antigravity's documented
 * `product.v1.ConversationService` endpoints:
 *   - ListConversations
 *   - CreateConversation
 *   - GetConversation
 *   - UpdateConversation
 *   - DeleteConversation
 */
class ConversationServiceClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun endpoint(lsAddress: String, method: String): String {
        val clean = lsAddress.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        return "http://$clean/product.v1.ConversationService/$method"
    }

    private suspend fun callRpc(
        lsAddress: String,
        csrfToken: String,
        method: String,
        bodyJson: String,
    ): JsonObject = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(endpoint(lsAddress, method))
            .post(bodyJson.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .header("Connect-Protocol-Version", "1")
            .header("x-antigravity-csrf-token", csrfToken.trim())
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("Connect RPC HTTP ${resp.code}: ${raw.take(300)}")
            }
            if (raw.isBlank()) JsonObject(emptyMap())
            else json.parseToJsonElement(raw).jsonObject
        }
    }

    suspend fun listConversations(
        lsAddress: String,
        csrfToken: String,
        includeArchived: Boolean = false,
    ): Result<List<Conversation>> = runCatching {
        val payload = buildJsonObject {
            put("pageSize", 50)
            put("includeArchived", includeArchived)
        }.toString()
        val resp = callRpc(lsAddress, csrfToken, "ListConversations", payload)
        resp["conversations"]?.jsonArray.orEmpty().map { parseLsConversation(it.jsonObject) }
    }

    suspend fun createConversation(
        lsAddress: String,
        csrfToken: String,
        title: String,
        model: String,
        initialPrompt: String?,
    ): Result<Conversation> = runCatching {
        val payload = buildJsonObject {
            if (title.isNotBlank()) put("title", title)
            if (model.isNotBlank()) put("model", model)
            if (!initialPrompt.isNullOrBlank()) {
                putJsonArray("prompt") {
                    addJsonObject { put("text", initialPrompt) }
                }
            }
        }.toString()
        val resp = callRpc(lsAddress, csrfToken, "CreateConversation", payload)
        val obj = resp["conversation"]?.jsonObject ?: resp
        parseLsConversation(obj)
    }

    suspend fun getConversation(
        lsAddress: String,
        csrfToken: String,
        conversationId: String,
    ): Result<Conversation> = runCatching {
        val payload = buildJsonObject { put("conversationId", conversationId) }.toString()
        val resp = callRpc(lsAddress, csrfToken, "GetConversation", payload)
        parseLsConversation(resp)
    }

    suspend fun updateConversation(
        lsAddress: String,
        csrfToken: String,
        conversationId: String,
        title: String? = null,
        pinned: Boolean? = null,
        starred: Boolean? = null,
        archived: Boolean? = null,
    ): Result<Conversation> = runCatching {
        val payload = buildJsonObject {
            put("conversationId", conversationId)
            putJsonObject("annotations") {
                title?.let { put("title", it) }
                pinned?.let { put("pinned", it) }
                starred?.let { put("starred", it) }
                archived?.let { put("archived", it) }
            }
        }.toString()
        val resp = callRpc(lsAddress, csrfToken, "UpdateConversation", payload)
        parseLsConversation(resp)
    }

    suspend fun deleteConversation(
        lsAddress: String,
        csrfToken: String,
        conversationId: String,
    ): Result<Unit> = runCatching {
        val payload = buildJsonObject { put("conversationId", conversationId) }.toString()
        callRpc(lsAddress, csrfToken, "DeleteConversation", payload)
        Unit
    }

    private fun parseLsConversation(o: JsonObject): Conversation {
        val metadata = o["metadata"]?.jsonObject
        val annotations = o["annotations"]?.jsonObject
        val state = o["state"]?.jsonObject

        val customTitle = annotations?.get("title")?.jsonPrimitive?.content.orEmpty()
        val summary = state?.get("summary")?.jsonPrimitive?.content.orEmpty()
        val displayTitle = customTitle.ifBlank { summary }.ifBlank { "Antigravity Session" }

        return Conversation(
            id = o["id"]?.jsonPrimitive?.content.orEmpty(),
            title = displayTitle,
            summary = summary,
            model = "Antigravity LS",
            workspacePath = metadata?.get("projectId")?.jsonPrimitive?.content.orEmpty(),
            pinned = annotations?.get("pinned")?.jsonPrimitive?.booleanOrNull == true,
            starred = annotations?.get("starred")?.jsonPrimitive?.booleanOrNull == true,
            archived = annotations?.get("archived")?.jsonPrimitive?.booleanOrNull == true,
            runState = state?.get("runState")?.jsonPrimitive?.content.orEmpty().ifBlank { "RUN_STATE_IDLE" },
            source = "ls",
            createdAt = metadata?.get("createTime")?.jsonPrimitive?.content.orEmpty(),
            updatedAt = state?.get("updateTime")?.jsonPrimitive?.content.orEmpty(),
        )
    }
}
