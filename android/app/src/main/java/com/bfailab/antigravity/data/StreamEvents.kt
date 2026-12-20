package com.bfailab.antigravity.data

import com.bfailab.antigravity.model.TokenUsage
import com.bfailab.antigravity.model.ToolCallItem

sealed class StreamEvent {
    data class ThoughtDelta(val delta: String) : StreamEvent()
    data class TextDelta(val delta: String) : StreamEvent()
    data class ToolCallUpdate(val toolCall: ToolCallItem) : StreamEvent()
    data class UsageUpdate(val usage: TokenUsage) : StreamEvent()
    data class Done(
        val conversationId: String = "",
        val title: String? = null,
        val cancelled: Boolean = false,
    ) : StreamEvent()
    data class Error(val message: String) : StreamEvent()
}
