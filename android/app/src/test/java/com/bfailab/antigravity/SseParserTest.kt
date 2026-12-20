package com.bfailab.antigravity

import com.bfailab.antigravity.data.SseParser
import com.bfailab.antigravity.data.StreamEvent
import com.bfailab.antigravity.model.ToolCallStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SseParserTest {

    @Test
    fun parsesBridgeThoughtTextToolAndUsageEvents() {
        val thought = SseParser.parseBridgeEvent("thought_delta", """{"delta":"Анализирую запрос"}""")
        assertEquals(StreamEvent.ThoughtDelta("Анализирую запрос"), thought)

        val text = SseParser.parseBridgeEvent("text_delta", """{"delta":"Готово!"}""")
        assertEquals(StreamEvent.TextDelta("Готово!"), text)

        val tool = SseParser.parseBridgeEvent(
            "tool_call",
            """{"id":"t1","name":"read_file","args":"{\"path\":\"App.kt\"}","status":"completed","result":"ok"}""",
        ) as StreamEvent.ToolCallUpdate
        assertEquals("read_file", tool.toolCall.name)
        assertEquals(ToolCallStatus.COMPLETED, tool.toolCall.status)

        val usage = SseParser.parseBridgeEvent(
            "usage",
            """{"promptTokens":120,"outputTokens":340,"thoughtTokens":80}""",
        ) as StreamEvent.UsageUpdate
        assertEquals(540, usage.usage.totalTokens)
    }

    @Test
    fun parsesGeminiSseThoughtAndAnswerParts() {
        val payload = """
            {
              "candidates": [{
                "content": {
                  "parts": [
                    {"text": "Проверяю архитектуру...", "thought": true},
                    {"text": "Вот решение:"}
                  ]
                }
              }],
              "usageMetadata": {
                "promptTokenCount": 50,
                "candidatesTokenCount": 90,
                "thoughtsTokenCount": 35
              }
            }
        """.trimIndent()

        val events = SseParser.parseGeminiSseData(payload)
        assertEquals(3, events.size)
        assertTrue(events[0] is StreamEvent.ThoughtDelta)
        assertEquals("Проверяю архитектуру...", (events[0] as StreamEvent.ThoughtDelta).delta)
        assertTrue(events[1] is StreamEvent.TextDelta)
        assertEquals("Вот решение:", (events[1] as StreamEvent.TextDelta).delta)
        assertTrue(events[2] is StreamEvent.UsageUpdate)
        assertEquals(175, (events[2] as StreamEvent.UsageUpdate).usage.totalTokens)
    }
}
