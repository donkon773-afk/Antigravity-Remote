package com.bfailab.antigravity.ui.state

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bfailab.antigravity.R
import com.bfailab.antigravity.data.AntigravityRepository
import com.bfailab.antigravity.data.DeviceBinding
import com.bfailab.antigravity.data.LocaleHelper
import com.bfailab.antigravity.data.StreamEvent
import com.bfailab.antigravity.model.AppSettings
import com.bfailab.antigravity.model.ArtifactSummary
import com.bfailab.antigravity.model.BridgeHealth
import com.bfailab.antigravity.model.ChatMessage
import com.bfailab.antigravity.model.ConnectionMode
import com.bfailab.antigravity.model.Conversation
import com.bfailab.antigravity.model.DefaultCatalog
import com.bfailab.antigravity.model.MessageRole
import com.bfailab.antigravity.model.ModelOption
import com.bfailab.antigravity.model.ThinkingLevel
import com.bfailab.antigravity.model.TokenUsage
import com.bfailab.antigravity.model.ToolCallItem
import com.bfailab.antigravity.model.WorkspaceFile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

enum class ConnectionState {
    CONNECTED,
    CONNECTING,
    OFFLINE,
    DIRECT_READY,
    NEEDS_SETUP,
}

data class AntigravityUiState(
    val settings: AppSettings = AppSettings(),
    val connectionState: ConnectionState = ConnectionState.OFFLINE,
    val bridgeHealth: BridgeHealth? = null,
    val activeRouteLabel: String = "",
    val connectionBanner: String? = null,
    val isTestingConnection: Boolean = false,
    val connectionTestResult: Pair<Boolean, String>? = null,
    val conversations: List<Conversation> = emptyList(),
    val activeConversation: Conversation? = null,
    val messages: List<ChatMessage> = emptyList(),
    val artifacts: List<ArtifactSummary> = emptyList(),
    val activeArtifactContent: Pair<String, String>? = null,
    val workspacePath: String = "",
    val workspaceFiles: List<WorkspaceFile> = emptyList(),
    val models: List<ModelOption> = DefaultCatalog.models,
    val searchQuery: String = "",
    val isStreaming: Boolean = false,
    val isSyncing: Boolean = false,
    val showSettingsDialog: Boolean = false,
    val showModelSheet: Boolean = false,
    val showInspectorSheet: Boolean = false,
    val renamingConversation: Conversation? = null,
    val snackbarMessage: String? = null,
) {
    val sessionTokens: TokenUsage
        get() {
            var p = 0
            var o = 0
            var t = 0
            messages.forEach { m ->
                m.usage?.let { u ->
                    p += u.promptTokens
                    o += u.outputTokens
                    t += u.thoughtTokens
                }
            }
            return TokenUsage(p, o, t)
        }

    val allSessionToolCalls: List<ToolCallItem>
        get() = messages.flatMap { it.toolCalls }
}

class AntigravityViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Context = application.applicationContext
    private val repository = AntigravityRepository(appContext)

    private fun s(@StringRes resId: Int, vararg args: Any): String =
        LocaleHelper.getString(appContext, resId, *args)

    private val _uiState = MutableStateFlow(AntigravityUiState())
    val uiState: StateFlow<AntigravityUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null
    private var bootstrapped: Boolean = false
    private val connectivityManager =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (!bootstrapped) return
            val state = _uiState.value
            if (state.settings.connectionMode == ConnectionMode.PC_BRIDGE &&
                state.settings.permanentDeviceBinding &&
                !state.isSyncing
            ) {
                refreshAll(silent = true)
            }
        }
    }

    init {
        bootstrap()
        registerNetworkObserver()
    }

    private fun registerNetworkObserver() {
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager?.registerNetworkCallback(req, networkCallback)
        }
    }

    override fun onCleared() {
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        super.onCleared()
    }

    fun onAppResumed() {
        if (!bootstrapped) return
        val state = _uiState.value
        if (state.settings.connectionMode == ConnectionMode.PC_BRIDGE &&
            state.connectionState != ConnectionState.CONNECTED &&
            !state.isSyncing
        ) {
            refreshAll(silent = true)
        }
    }

    private fun bootstrap() {
        viewModelScope.launch {
            val settings = repository.loadSettings()
            _uiState.update { it.copy(settings = settings) }
            bootstrapped = true
            refreshAll(silent = true)
        }
    }

    fun refreshAll(silent: Boolean = false) {
        viewModelScope.launch {
            val settings = _uiState.value.settings
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    connectionState = when (settings.connectionMode) {
                        ConnectionMode.DIRECT_GEMINI ->
                            if (settings.geminiApiKey.isNotBlank()) ConnectionState.DIRECT_READY
                            else ConnectionState.NEEDS_SETUP

                        else -> ConnectionState.CONNECTING
                    },
                )
            }

            var effectiveSettings = settings
            if (settings.connectionMode == ConnectionMode.PC_BRIDGE) {
                repository.resolveBoundBridge(settings).fold(
                    onSuccess = { resolved ->
                        val updatedSettings = settings.copy(
                            bridgeUrl = resolved.url,
                            bridgeToken = settings.bridgeToken.ifBlank { DeviceBinding.token },
                            boundHostName = resolved.health.hostname.ifBlank { settings.boundHostName },
                        )
                        if (updatedSettings != settings) {
                            repository.saveSettings(updatedSettings)
                        }
                        effectiveSettings = updatedSettings
                        _uiState.update {
                            it.copy(
                                settings = updatedSettings,
                                connectionState = ConnectionState.CONNECTED,
                                bridgeHealth = resolved.health,
                                activeRouteLabel = resolved.routeLabel,
                                connectionBanner = null,
                                workspacePath = resolved.health.workspace,
                            )
                        }
                        val models = repository.fetchModels(effectiveSettings)
                        _uiState.update { it.copy(models = models) }
                        repository.fetchWorkspaceFiles(effectiveSettings).onSuccess { (ws, files) ->
                            _uiState.update { it.copy(workspacePath = ws, workspaceFiles = files) }
                        }
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                connectionState = ConnectionState.OFFLINE,
                                bridgeHealth = null,
                                activeRouteLabel = "",
                                connectionBanner = if (silent) null else s(R.string.err_bridge_unavailable, err.message.orEmpty()),
                            )
                        }
                    },
                )
            } else if (settings.connectionMode == ConnectionMode.CONVERSATION_SERVICE) {
                repository.testConnection(settings).fold(
                    onSuccess = {
                        _uiState.update {
                            it.copy(connectionState = ConnectionState.CONNECTED, connectionBanner = null)
                        }
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                connectionState = ConnectionState.OFFLINE,
                                connectionBanner = if (silent) null else s(R.string.err_ls_unavailable, err.message.orEmpty()),
                            )
                        }
                    },
                )
            }

            val (convs, errMsg) = repository.listConversations(effectiveSettings)
            _uiState.update { state ->
                val currentActive = state.activeConversation?.let { active ->
                    convs.find { it.id == active.id } ?: active
                }
                state.copy(
                    conversations = convs,
                    activeConversation = currentActive,
                    isSyncing = false,
                    connectionBanner = if (silent) state.connectionBanner else (errMsg ?: state.connectionBanner),
                )
            }
        }
    }

    fun startNewConversation() {
        stopGeneration()
        _uiState.update {
            it.copy(
                activeConversation = null,
                messages = emptyList(),
                artifacts = emptyList(),
                activeArtifactContent = null,
            )
        }
    }

    fun selectConversation(conversation: Conversation) {
        stopGeneration()
        viewModelScope.launch {
            val loaded = repository.loadConversation(_uiState.value.settings, conversation)
            _uiState.update {
                it.copy(
                    activeConversation = loaded.conversation,
                    messages = loaded.messages,
                    artifacts = loaded.artifacts,
                    activeArtifactContent = null,
                )
            }
        }
    }

    fun sendMessage(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || _uiState.value.isStreaming) return

        // Expand slash commands cleanly while keeping user's visible message natural
        val matchedSlash = DefaultCatalog.slashCommands.firstOrNull { spec ->
            trimmed == spec.command || trimmed.startsWith("${spec.command} ")
        }
        val effectivePrompt = if (matchedSlash != null) {
            val rest = trimmed.removePrefix(matchedSlash.command).trim()
            if (rest.isNotEmpty()) "${matchedSlash.promptPrefix}$rest" else matchedSlash.promptPrefix + "Help me with my current task."
        } else {
            trimmed
        }

        viewModelScope.launch {
            var settings = _uiState.value.settings
            if (settings.connectionMode == ConnectionMode.PC_BRIDGE &&
                _uiState.value.connectionState != ConnectionState.CONNECTED &&
                settings.permanentDeviceBinding
            ) {
                repository.resolveBoundBridge(settings).onSuccess { resolved ->
                    val updated = settings.copy(
                        bridgeUrl = resolved.url,
                        bridgeToken = settings.bridgeToken.ifBlank { DeviceBinding.token },
                        boundHostName = resolved.health.hostname.ifBlank { settings.boundHostName },
                    )
                    if (updated != settings) {
                        repository.saveSettings(updated)
                    }
                    settings = updated
                    _uiState.update {
                        it.copy(
                            settings = updated,
                            connectionState = ConnectionState.CONNECTED,
                            bridgeHealth = resolved.health,
                            activeRouteLabel = resolved.routeLabel,
                            connectionBanner = null,
                        )
                    }
                }
            }
            var conv = _uiState.value.activeConversation
            if (conv == null || conv.source == "desktop") {
                val initialTitle = trimmed.lines().first().take(48)
                conv = repository.createConversation(settings, title = initialTitle)
                _uiState.update { state ->
                    state.copy(
                        activeConversation = conv,
                        conversations = listOf(conv) + state.conversations.filterNot { it.id == conv.id },
                        messages = if (state.activeConversation?.source == "desktop") emptyList() else state.messages,
                    )
                }
            } else if (conv.title.isBlank() || conv.title == s(R.string.new_conversation) || conv.title == "New chat") {
                val newTitle = trimmed.lines().first().take(48)
                conv = repository.updateConversation(settings, conv, title = newTitle)
                updateConversationInList(conv)
            }

            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = MessageRole.USER,
                content = trimmed,
                timestamp = Instant.now().toString(),
            )
            val assistantId = UUID.randomUUID().toString()
            val assistantPlaceholder = ChatMessage(
                id = assistantId,
                role = MessageRole.ASSISTANT,
                content = "",
                thinking = "",
                timestamp = Instant.now().toString(),
                isStreaming = true,
            )

            val historyForApi = _uiState.value.messages + userMsg.copy(content = effectivePrompt)
            val updatedMessages = _uiState.value.messages + userMsg + assistantPlaceholder
            _uiState.update {
                it.copy(
                    messages = updatedMessages,
                    isStreaming = true,
                )
            }

            val activeConv = conv
            streamJob?.cancel()
            streamJob = viewModelScope.launch {
                try {
                    repository.streamPrompt(
                        settings = settings,
                        conversation = activeConv,
                        historyWithNewUserMsg = historyForApi,
                        promptText = effectivePrompt,
                    ).collect { event ->
                        handleStreamEvent(assistantId, activeConv, event)
                    }
                } finally {
                    finalizeStreamingMessage(assistantId, activeConv)
                }
            }
        }
    }

    private fun handleStreamEvent(
        assistantId: String,
        conversation: Conversation,
        event: StreamEvent,
    ) {
        when (event) {
            is StreamEvent.ThoughtDelta -> {
                mutateAssistantMessage(assistantId) { msg ->
                    msg.copy(thinking = msg.thinking + event.delta)
                }
            }

            is StreamEvent.TextDelta -> {
                mutateAssistantMessage(assistantId) { msg ->
                    msg.copy(content = msg.content + event.delta)
                }
            }

            is StreamEvent.ToolCallUpdate -> {
                mutateAssistantMessage(assistantId) { msg ->
                    val existingIdx = msg.toolCalls.indexOfFirst { it.id == event.toolCall.id }
                    val updatedTools = if (existingIdx >= 0) {
                        msg.toolCalls.toMutableList().apply { set(existingIdx, event.toolCall) }
                    } else {
                        msg.toolCalls + event.toolCall
                    }
                    msg.copy(toolCalls = updatedTools)
                }
            }

            is StreamEvent.UsageUpdate -> {
                mutateAssistantMessage(assistantId) { msg ->
                    msg.copy(usage = event.usage)
                }
            }

            is StreamEvent.Done -> {
                mutateAssistantMessage(assistantId) { msg ->
                    msg.copy(isStreaming = false)
                }
                if (!event.title.isNullOrBlank() && event.title != conversation.title) {
                    val renamed = conversation.copy(title = event.title)
                    updateConversationInList(renamed)
                }
            }

            is StreamEvent.Error -> {
                mutateAssistantMessage(assistantId) { msg ->
                    val combined = if (msg.content.isBlank()) {
                        event.message
                    } else {
                        "${msg.content}\n\n> **${s(R.string.err_markdown_prefix)}** ${event.message}"
                    }
                    msg.copy(content = combined, isStreaming = false, isError = true)
                }
            }
        }
    }

    private fun mutateAssistantMessage(
        assistantId: String,
        transform: (ChatMessage) -> ChatMessage,
    ) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { m ->
                    if (m.id == assistantId) transform(m) else m
                }
            )
        }
    }

    private suspend fun finalizeStreamingMessage(assistantId: String, conversation: Conversation) {
        mutateAssistantMessage(assistantId) { it.copy(isStreaming = false) }
        _uiState.update { it.copy(isStreaming = false) }
        val finalMessages = _uiState.value.messages
        val latestConv = _uiState.value.activeConversation ?: conversation
        repository.persistConversationMessages(latestConv, finalMessages)
        updateConversationInList(
            latestConv.copy(
                messageCount = finalMessages.size,
                updatedAt = Instant.now().toString(),
                summary = finalMessages.lastOrNull()?.content?.replace("\n", " ")?.take(100).orEmpty(),
            )
        )
    }

    fun stopGeneration() {
        val convId = _uiState.value.activeConversation?.id
        streamJob?.cancel()
        streamJob = null
        if (_uiState.value.isStreaming && convId != null) {
            viewModelScope.launch {
                repository.cancelActiveTurn(_uiState.value.settings, convId)
            }
        }
        _uiState.update { state ->
            state.copy(
                isStreaming = false,
                messages = state.messages.map { it.copy(isStreaming = false) },
            )
        }
    }

    fun regenerateLastResponse() {
        val msgs = _uiState.value.messages
        val lastUserIdx = msgs.indexOfLast { it.role == MessageRole.USER }
        if (lastUserIdx < 0 || _uiState.value.isStreaming) return
        val lastUserText = msgs[lastUserIdx].content
        _uiState.update { it.copy(messages = msgs.take(lastUserIdx)) }
        sendMessage(lastUserText)
    }

    fun togglePin(conversation: Conversation) {
        viewModelScope.launch {
            val updated = repository.updateConversation(
                _uiState.value.settings,
                conversation,
                pinned = !conversation.pinned,
            )
            updateConversationInList(updated)
        }
    }

    fun toggleStar(conversation: Conversation) {
        viewModelScope.launch {
            val updated = repository.updateConversation(
                _uiState.value.settings,
                conversation,
                starred = !conversation.starred,
            )
            updateConversationInList(updated)
        }
    }

    fun renameConversation(conversation: Conversation, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val updated = repository.updateConversation(
                _uiState.value.settings,
                conversation,
                title = clean,
            )
            updateConversationInList(updated)
            _uiState.update { it.copy(renamingConversation = null) }
        }
    }

    fun deleteConversation(conversation: Conversation) {
        viewModelScope.launch {
            repository.deleteConversation(_uiState.value.settings, conversation)
            _uiState.update { state ->
                val remaining = state.conversations.filterNot { it.id == conversation.id }
                val isCurrent = state.activeConversation?.id == conversation.id
                state.copy(
                    conversations = remaining,
                    activeConversation = if (isCurrent) null else state.activeConversation,
                    messages = if (isCurrent) emptyList() else state.messages,
                    snackbarMessage = s(R.string.msg_chat_deleted),
                )
            }
        }
    }

    fun openArtifact(artifact: ArtifactSummary) {
        val convId = _uiState.value.activeConversation?.id ?: return
        viewModelScope.launch {
            repository.readArtifact(_uiState.value.settings, convId, artifact.name).fold(
                onSuccess = { content ->
                    _uiState.update { it.copy(activeArtifactContent = artifact.name to content) }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(snackbarMessage = s(R.string.err_open_artifact, err.message.orEmpty())) }
                },
            )
        }
    }

    fun closeArtifactPreview() {
        _uiState.update { it.copy(activeArtifactContent = null) }
    }

    fun selectModel(modelId: String) {
        val updated = _uiState.value.settings.copy(selectedModel = modelId)
        viewModelScope.launch {
            repository.saveSettings(updated)
            _uiState.update { it.copy(settings = updated, showModelSheet = false) }
        }
    }

    fun setThinkingLevel(level: ThinkingLevel) {
        val updated = _uiState.value.settings.copy(thinkingLevel = level)
        viewModelScope.launch {
            repository.saveSettings(updated)
            _uiState.update { it.copy(settings = updated) }
        }
    }

    fun updateSettingsAndSave(newSettings: AppSettings) {
        viewModelScope.launch {
            val effective = if (newSettings.permanentDeviceBinding && DeviceBinding.isBound) {
                DeviceBinding.profile.applyPermanentBinding(newSettings)
            } else {
                newSettings
            }
            repository.saveSettings(effective)
            _uiState.update {
                it.copy(
                    settings = effective,
                    showSettingsDialog = false,
                    connectionTestResult = null,
                    snackbarMessage = s(R.string.msg_settings_saved),
                )
            }
            refreshAll(silent = false)
        }
    }

    fun restorePermanentBinding() {
        viewModelScope.launch {
            val restored = DeviceBinding.profile.resetToBoundProfile(_uiState.value.settings)
            repository.saveSettings(restored)
            _uiState.update {
                it.copy(
                    settings = restored,
                    connectionTestResult = null,
                    snackbarMessage = s(
                        R.string.msg_binding_restored,
                        restored.boundHostName.ifBlank { s(R.string.label_pc_fallback) },
                    ),
                )
            }
            refreshAll(silent = false)
        }
    }

    fun testConnectionDraft(draft: AppSettings) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, connectionTestResult = null) }
            val result = repository.testConnection(draft)
            result.fold(
                onSuccess = { (msg, health) ->
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            bridgeHealth = health ?: it.bridgeHealth,
                            connectionTestResult = true to msg,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            connectionTestResult = false to (err.message ?: s(R.string.err_connection_failed)),
                        )
                    }
                },
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setShowSettingsDialog(show: Boolean) {
        _uiState.update { it.copy(showSettingsDialog = show, connectionTestResult = null) }
    }

    fun setShowModelSheet(show: Boolean) {
        _uiState.update { it.copy(showModelSheet = show) }
    }

    fun setShowInspectorSheet(show: Boolean) {
        _uiState.update { it.copy(showInspectorSheet = show) }
    }

    fun setRenamingConversation(conversation: Conversation?) {
        _uiState.update { it.copy(renamingConversation = conversation) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun updateConversationInList(updated: Conversation) {
        _uiState.update { state ->
            val list = (listOf(updated) + state.conversations.filterNot { it.id == updated.id })
                .sortedWith(
                    compareByDescending<Conversation> { it.pinned }
                        .thenByDescending { it.updatedAt }
                )
            state.copy(
                conversations = list,
                activeConversation = if (state.activeConversation?.id == updated.id) updated else state.activeConversation,
            )
        }
    }
}
