package com.bfailab.antigravity.model

import androidx.annotation.StringRes
import com.bfailab.antigravity.R
import com.bfailab.antigravity.data.DeviceBinding
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class ConnectionMode(@get:StringRes val labelRes: Int, @get:StringRes val shortLabelRes: Int) {
    PC_BRIDGE(R.string.mode_pc_bridge_label, R.string.mode_pc_bridge_short),
    DIRECT_GEMINI(R.string.mode_direct_gemini_label, R.string.mode_direct_gemini_short),
    CONVERSATION_SERVICE(R.string.mode_connect_rpc_label, R.string.mode_connect_rpc_short),
}

@Serializable
enum class ThinkingLevel(@get:StringRes val labelRes: Int, val budgetTokens: Int) {
    OFF(R.string.thinking_off, 0),
    LOW(R.string.thinking_low, 2048),
    MEDIUM(R.string.thinking_medium, 8192),
    HIGH(R.string.thinking_high, 16384),
}

@Serializable
enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM,
}

@Serializable
enum class ToolCallStatus {
    RUNNING,
    COMPLETED,
    ERROR,
}

@Serializable
data class ToolCallItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val args: String = "",
    val status: ToolCallStatus = ToolCallStatus.RUNNING,
    val result: String = "",
)

@Serializable
data class TokenUsage(
    val promptTokens: Int = 0,
    val outputTokens: Int = 0,
    val thoughtTokens: Int = 0,
) {
    val totalTokens: Int get() = promptTokens + outputTokens + thoughtTokens
}

@Serializable
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val content: String = "",
    val thinking: String = "",
    val toolCalls: List<ToolCallItem> = emptyList(),
    val usage: TokenUsage? = null,
    val timestamp: String = "",
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
)

@Serializable
data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val summary: String = "",
    val model: String = "gemini-2.5-flash",
    val workspacePath: String = "",
    val pinned: Boolean = false,
    val starred: Boolean = false,
    val archived: Boolean = false,
    val runState: String = "RUN_STATE_IDLE",
    val source: String = "local", // "local", "bridge", "desktop", "ls"
    val createdAt: String = "",
    val updatedAt: String = "",
    val messageCount: Int = 0,
    val artifactCount: Int = 0,
)

@Serializable
data class ArtifactSummary(
    val name: String,
    val path: String = "",
    val sizeBytes: Long = 0L,
    val updatedAt: String = "",
)

@Serializable
data class WorkspaceFile(
    val path: String,
    val sizeBytes: Long = 0L,
)

@Serializable
data class ModelOption(
    val id: String,
    val name: String,
    val provider: String,
    val supportsThinking: Boolean = true,
    val badge: String = "",
)

@Serializable
data class BridgeHealth(
    val status: String = "offline",
    val service: String = "",
    val version: String = "",
    val engine: String = "",
    val sdkInstalled: Boolean = false,
    val geminiKeyConfigured: Boolean = false,
    val workspace: String = "",
    val hostname: String = "",
    val authRequired: Boolean = false,
    val authenticated: Boolean = true,
    val bindingId: String = "",
    val boundDevice: String = "",
    val lanIps: List<String> = emptyList(),
)

@Serializable
data class AppSettings(
    val connectionMode: ConnectionMode = ConnectionMode.PC_BRIDGE,
    val bridgeUrl: String = DeviceBinding.defaultBridgeUrl,
    val bridgeToken: String = DeviceBinding.token,
    val permanentDeviceBinding: Boolean = DeviceBinding.isBound,
    val boundHostName: String = DeviceBinding.hostName,
    val boundDeviceLabel: String = DeviceBinding.deviceName,
    val geminiApiKey: String = "",
    val lsAddress: String = "10.0.2.2:42100",
    val lsCsrfToken: String = "",
    val selectedModel: String = "gemini-4-neon-high",
    val thinkingLevel: ThinkingLevel = ThinkingLevel.MEDIUM,
    val systemInstructions: String =
        "You are Antigravity, an expert AI engineering assistant. Be concise, accurate, and format code cleanly in Markdown.",
    val showDesktopSessions: Boolean = true,
)

data class SlashCommandSpec(
    val command: String,
    @get:StringRes val titleRes: Int,
    @get:StringRes val descriptionRes: Int,
    val promptPrefix: String,
)

object DefaultCatalog {
    val models: List<ModelOption> = listOf(
        ModelOption(
            id = "gemini-4-neon-high",
            name = "Gemini 4 Neon (High)",
            provider = "Antigravity • Gemini 4",
            supportsThinking = true,
            badge = "Neon 4",
        ),
        ModelOption(
            id = "gemini-4-neon-xhigh",
            name = "Gemini 4 Neon (XHigh)",
            provider = "Antigravity • Gemini 4",
            supportsThinking = true,
            badge = "XHigh",
        ),
        ModelOption(
            id = "gemini-4-neon-medium",
            name = "Gemini 4 Neon (Medium)",
            provider = "Antigravity • Gemini 4",
            supportsThinking = true,
            badge = "Neon 4",
        ),
        ModelOption(
            id = "gemini-4-carbon-high",
            name = "Gemini 4 Carbon (High)",
            provider = "Antigravity • Gemini 4",
            supportsThinking = true,
            badge = "Carbon 4",
        ),
        ModelOption(
            id = "gemini-4-hydrogen-high",
            name = "Gemini 4 Hydrogen (High)",
            provider = "Antigravity • Gemini 4",
            supportsThinking = true,
            badge = "Fast 4",
        ),
        ModelOption(
            id = "gemini-pro-orchestrator-neon",
            name = "Orchestrator (Neon)",
            provider = "Antigravity • Orchestrator",
            supportsThinking = true,
            badge = "Orchestrator",
        ),
        ModelOption(
            id = "claude-opus-5-5-high",
            name = "Claude Opus 5.5 (High)",
            provider = "Antigravity • Anthropic",
            supportsThinking = true,
            badge = "Opus 5.5",
        ),
        ModelOption(
            id = "claude-sonnet-5-5-high",
            name = "Claude Sonnet 5.5 (High)",
            provider = "Antigravity • Anthropic",
            supportsThinking = true,
            badge = "Sonnet 5.5",
        ),
        ModelOption(
            id = "gemini-2.5-pro",
            name = "Gemini 2.5 Pro",
            provider = "Gemini API",
            supportsThinking = true,
            badge = "API",
        ),
        ModelOption(
            id = "gemini-2.5-flash",
            name = "Gemini 2.5 Flash",
            provider = "Gemini API",
            supportsThinking = true,
            badge = "API",
        ),
    )

    val slashCommands: List<SlashCommandSpec> = listOf(
        SlashCommandSpec(
            command = "/plan",
            titleRes = R.string.slash_plan_title,
            descriptionRes = R.string.slash_plan_desc,
            promptPrefix = "Create a structured, step-by-step architectural and implementation plan before writing code:\n\n",
        ),
        SlashCommandSpec(
            command = "/debug",
            titleRes = R.string.slash_debug_title,
            descriptionRes = R.string.slash_debug_desc,
            promptPrefix = "Diagnose the root cause systematically, list hypotheses, and provide the minimal verified fix:\n\n",
        ),
        SlashCommandSpec(
            command = "/review",
            titleRes = R.string.slash_review_title,
            descriptionRes = R.string.slash_review_desc,
            promptPrefix = "Perform a thorough engineering code review focusing on bugs, security, edge cases, and performance:\n\n",
        ),
        SlashCommandSpec(
            command = "/refactor",
            titleRes = R.string.slash_refactor_title,
            descriptionRes = R.string.slash_refactor_desc,
            promptPrefix = "Refactor the following code for clarity, modularity, and maintainability while preserving behavior:\n\n",
        ),
        SlashCommandSpec(
            command = "/explain",
            titleRes = R.string.slash_explain_title,
            descriptionRes = R.string.slash_explain_desc,
            promptPrefix = "Explain clearly and concisely with concrete examples:\n\n",
        ),
        SlashCommandSpec(
            command = "/test",
            titleRes = R.string.slash_test_title,
            descriptionRes = R.string.slash_test_desc,
            promptPrefix = "Write comprehensive unit tests covering normal paths and edge cases for:\n\n",
        ),
    )
}
