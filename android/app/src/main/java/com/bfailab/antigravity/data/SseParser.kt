package com.bfailab.antigravity.data

import com.bfailab.antigravity.model.TokenUsage
import com.bfailab.antigravity.model.ToolCallItem
import com.bfailab.antigravity.model.ToolCallStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Pure, testable SSE payload parsers for both the Antigravity Companion Bridge
 * protocol and the official Gemini REST `streamGenerateContent?alt=sse` API.
 */
object SseParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseBridgeEvent(eventName: String, dataJson: String): StreamEvent? {
        if (dataJson.isBlank()) return null
        val obj = runCatching { json.parseToJsonElement(dataJson).jsonObject }.getOrNull()
            ?: return null

        return when (eventName) {
            "thought_delta" -> {
                val delta = obj["delta"]?.jsonPrimitive?.content.orEmpty()
                if (delta.isNotEmpty()) StreamEvent.ThoughtDelta(delta) else null
            }

            "text_delta" -> {
                val delta = obj["delta"]?.jsonPrimitive?.content.orEmpty()
                if (delta.isNotEmpty()) StreamEvent.TextDelta(delta) else null
            }

            "tool_call" -> {
                val id = obj["id"]?.jsonPrimitive?.content.orEmpty()
                val name = obj["name"]?.jsonPrimitive?.content.orEmpty().ifBlank { "tool" }
                val args = obj["args"]?.jsonPrimitive?.content.orEmpty()
                val result = obj["result"]?.jsonPrimitive?.content.orEmpty()
                val statusStr = obj["status"]?.jsonPrimitive?.content.orEmpty().lowercase()
                val status = when (statusStr) {
                    "completed", "done", "ok" -> ToolCallStatus.COMPLETED
                    "error", "failed" -> ToolCallStatus.ERROR
                    else -> ToolCallStatus.RUNNING
                }
                StreamEvent.ToolCallUpdate(
                    ToolCallItem(
                        id = id.ifBlank { name },
                        name = name,
                        args = args,
                        status = status,
                        result = result,
                    )
                )
            }

            "usage" -> {
                StreamEvent.UsageUpdate(
                    TokenUsage(
                        promptTokens = obj["promptTokens"]?.jsonPrimitive?.intOrNull ?: 0,
                        outputTokens = obj["outputTokens"]?.jsonPrimitive?.intOrNull ?: 0,
                        thoughtTokens = obj["thoughtTokens"]?.jsonPrimitive?.intOrNull ?: 0,
                    )
                )
            }

            "done" -> {
                StreamEvent.Done(
                    conversationId = obj["conversationId"]?.jsonPrimitive?.content.orEmpty(),
                    title = obj["title"]?.jsonPrimitive?.content,
                    cancelled = obj["cancelled"]?.jsonPrimitive?.booleanOrNull ?: false,
                )
            }

            "error" -> {
                StreamEvent.Error(
                    obj["message"]?.jsonPrimitive?.content ?: "Неизвестная ошибка ПК-моста"
                )
            }

            else -> null
        }
    }

    fun parseGeminiSseData(dataJson: String): List<StreamEvent> {
        if (dataJson.isBlank() || dataJson == "[DONE]") return emptyList()
        val obj = runCatching { json.parseToJsonElement(dataJson).jsonObject }.getOrNull()
            ?: return emptyList()

        val events = mutableListOf<StreamEvent>()

        obj["error"]?.jsonObject?.let { errObj ->
            val msg = errObj["message"]?.jsonPrimitive?.content ?: "Ошибка Gemini API"
            events += StreamEvent.Error(msg)
            return events
        }

        val candidates = obj["candidates"]?.jsonArray.orEmpty()
        for (candEl in candidates) {
            val parts = candEl.jsonObject["content"]?.jsonObject?.get("parts")?.jsonArray.orEmpty()
            for (partEl in parts) {
                val part = partEl.jsonObject
                val text = part["text"]?.jsonPrimitive?.content.orEmpty()
                val isThought = part["thought"]?.jsonPrimitive?.booleanOrNull == true
                if (text.isNotEmpty()) {
                    if (isThought) {
                        events += StreamEvent.ThoughtDelta(text)
                    } else {
                        events += StreamEvent.TextDelta(text)
                    }
                }
                part["functionCall"]?.jsonObject?.let { fn ->
                    val name = fn["name"]?.jsonPrimitive?.content ?: "function_call"
                    val args = fn["args"]?.toString().orEmpty()
                    events += StreamEvent.ToolCallUpdate(
                        ToolCallItem(
                            name = name,
                            args = args,
                            status = ToolCallStatus.RUNNING,
                        )
                    )
                }
            }
        }

        obj["usageMetadata"]?.jsonObject?.let { usage ->
            events += StreamEvent.UsageUpdate(
                TokenUsage(
                    promptTokens = usage["promptTokenCount"]?.jsonPrimitive?.intOrNull ?: 0,
                    outputTokens = usage["candidatesTokenCount"]?.jsonPrimitive?.intOrNull ?: 0,
                    thoughtTokens = usage["thoughtsTokenCount"]?.jsonPrimitive?.intOrNull ?: 0,
                )
            )
        }

        return events
    }
}
