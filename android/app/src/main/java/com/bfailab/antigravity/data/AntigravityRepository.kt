package com.bfailab.antigravity.data

import com.bfailab.antigravity.model.AppSettings
import com.bfailab.antigravity.model.ArtifactSummary
import com.bfailab.antigravity.model.BridgeHealth
import com.bfailab.antigravity.model.ChatMessage
import com.bfailab.antigravity.model.ConnectionMode
import com.bfailab.antigravity.model.Conversation
import com.bfailab.antigravity.model.DefaultCatalog
import com.bfailab.antigravity.model.ModelOption
import com.bfailab.antigravity.model.WorkspaceFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Instant
import java.util.UUID

data class LoadedConversation(
    val conversation: Conversation,
    val messages: List<ChatMessage>,
    val artifacts: List<ArtifactSummary> = emptyList(),
)

/**
 * Unified hybrid repository that routes operations across:
 *  - PC Companion Bridge (Antigravity SDK + local Desktop sessions)
 *  - Direct Gemini API (standalone mobile mode)
 *  - Direct Connect RPC (`product.v1.ConversationService`)
 * while persisting local state seamlessly via [LocalStore].
 */
class AntigravityRepository(
    private val localStore: LocalStore,
    private val bridgeClient: AntigravityBridgeClient = AntigravityBridgeClient(),
    private val geminiClient: GeminiDirectClient = GeminiDirectClient(),
    private val lsClient: ConversationServiceClient = ConversationServiceClient(),
    private val endpointResolver: BridgeEndpointResolver = BridgeEndpointResolver(),
) {
    suspend fun loadSettings(): AppSettings = localStore.getSettings()

    suspend fun saveSettings(settings: AppSettings) = localStore.saveSettings(settings)

    suspend fun resolveBoundBridge(settings: AppSettings): Result<ResolvedEndpoint> {
        return endpointResolver.resolve(settings, bridgeClient)
    }

    suspend fun testConnection(settings: AppSettings): Result<Pair<String, BridgeHealth?>> {
        return when (settings.connectionMode) {
            ConnectionMode.PC_BRIDGE -> {
                val resolvedRes = if (settings.permanentDeviceBinding && DeviceBinding.isBound) {
                    endpointResolver.resolve(settings, bridgeClient)
                } else {
                    bridgeClient.checkHealth(settings.bridgeUrl, settings.bridgeToken).map { health ->
                        ResolvedEndpoint(
                            url = DeviceBinding.profile.normalizeUrl(settings.bridgeUrl),
                            routeLabel = DeviceBinding.profile.routeLabel(settings.bridgeUrl),
                            health = health,
                        )
                    }
                }
                resolvedRes.map { resolved ->
                    val health = resolved.health
                    val engineDesc = when (health.engine) {
                        "agy-cli" -> "Antigravity CLI (Gemini 4 / Claude 5.5)"
                        "antigravity-sdk" -> "Antigravity SDK активен"
                        "gemini-api" -> "Gemini API на ПК"
                        else -> "Синхронизация Desktop"
                    }
                    "Подключено к ${health.hostname.ifBlank { "PC Bridge" }} • ${resolved.routeLabel} ($engineDesc)" to health
                }
            }

            ConnectionMode.DIRECT_GEMINI -> {
                geminiClient.verifyApiKey(settings.geminiApiKey).map { count ->
                    "Gemini API ключ подтверждён (доступно моделей: $count+)" to null
                }
            }

            ConnectionMode.CONVERSATION_SERVICE -> {
                lsClient.listConversations(settings.lsAddress, settings.lsCsrfToken).map { list ->
                    "Подключено к ConversationService (диалогов: ${list.size})" to null
                }
            }
        }
    }

    suspend fun fetchModels(settings: AppSettings): List<ModelOption> {
        if (settings.connectionMode == ConnectionMode.PC_BRIDGE) {
            val remote = bridgeClient.listModels(settings.bridgeUrl, settings.bridgeToken).getOrNull()
            if (!remote.isNullOrEmpty()) return remote
        }
        return DefaultCatalog.models
    }

    suspend fun fetchWorkspaceFiles(settings: AppSettings): Result<Pair<String, List<WorkspaceFile>>> {
        if (settings.connectionMode != ConnectionMode.PC_BRIDGE) {
            return Result.failure(IllegalStateException("Просмотр файлов проекта доступен в режиме ПК-моста"))
        }
        return bridgeClient.listWorkspaceFiles(settings.bridgeUrl, settings.bridgeToken)
    }

    suspend fun listConversations(settings: AppSettings): Pair<List<Conversation>, String?> {
        val localConvs = localStore.getConversations()
        return when (settings.connectionMode) {
            ConnectionMode.PC_BRIDGE -> {
                val res = bridgeClient.listConversations(
                    baseUrl = settings.bridgeUrl,
                    token = settings.bridgeToken,
                    includeDesktop = settings.showDesktopSessions,
                )
                res.fold(
                    onSuccess = { remote ->
                        val localOnly = localConvs.filter { it.source == "local" }
                        val merged = sortConversations(remote + localOnly)
                        localStore.saveConversations(merged)
                        merged to null
                    },
                    onFailure = { err ->
                        sortConversations(localConvs) to err.message
                    },
                )
            }

            ConnectionMode.CONVERSATION_SERVICE -> {
                val res = lsClient.listConversations(settings.lsAddress, settings.lsCsrfToken)
                res.fold(
                    onSuccess = { remote ->
                        val localOnly = localConvs.filter { it.source == "local" }
                        val merged = sortConversations(remote + localOnly)
                        localStore.saveConversations(merged)
                        merged to null
                    },
                    onFailure = { err ->
                        sortConversations(localConvs) to err.message
                    },
                )
            }

            ConnectionMode.DIRECT_GEMINI -> {
                sortConversations(localConvs) to null
            }
        }
    }

    suspend fun createConversation(
        settings: AppSettings,
        title: String = "Новый диалог",
    ): Conversation {
        val now = Instant.now().toString()
        if (settings.connectionMode == ConnectionMode.PC_BRIDGE) {
            val remote = bridgeClient.createConversation(
                baseUrl = settings.bridgeUrl,
                token = settings.bridgeToken,
                title = title,
                model = settings.selectedModel,
                systemInstructions = settings.systemInstructions,
            ).getOrNull()
            if (remote != null) {
                localStore.upsertConversation(remote)
                return remote
            }
        }
        val local = Conversation(
            id = UUID.randomUUID().toString(),
            title = title,
            model = settings.selectedModel,
            source = "local",
            createdAt = now,
            updatedAt = now,
        )
        localStore.upsertConversation(local)
        return local
    }

    suspend fun loadConversation(
        settings: AppSettings,
        conversation: Conversation,
    ): LoadedConversation {
        if (settings.connectionMode == ConnectionMode.PC_BRIDGE &&
            (conversation.source == "bridge" || conversation.source == "desktop")
        ) {
            val remote = bridgeClient.getConversationDetail(
                baseUrl = settings.bridgeUrl,
                token = settings.bridgeToken,
                conversationId = conversation.id,
            ).getOrNull()
            if (remote != null) {
                localStore.saveMessages(conversation.id, remote.messages)
                return LoadedConversation(
                    conversation = remote.conversation.copy(
                        title = conversation.title.ifBlank { remote.conversation.title }
                    ),
                    messages = remote.messages,
                    artifacts = remote.artifacts,
                )
            }
        }
        val cached = localStore.getMessages(conversation.id)
        return LoadedConversation(conversation = conversation, messages = cached)
    }

    suspend fun readArtifact(
        settings: AppSettings,
        conversationId: String,
        artifactName: String,
    ): Result<String> {
        return bridgeClient.readArtifact(
            baseUrl = settings.bridgeUrl,
            token = settings.bridgeToken,
            conversationId = conversationId,
            artifactName = artifactName,
        )
    }

    suspend fun updateConversation(
        settings: AppSettings,
        conversation: Conversation,
        title: String? = null,
        pinned: Boolean? = null,
        starred: Boolean? = null,
        archived: Boolean? = null,
    ): Conversation {
        val updated = conversation.copy(
            title = title ?: conversation.title,
            pinned = pinned ?: conversation.pinned,
            starred = starred ?: conversation.starred,
            archived = archived ?: conversation.archived,
            updatedAt = Instant.now().toString(),
        )
        localStore.upsertConversation(updated)
        when {
            settings.connectionMode == ConnectionMode.PC_BRIDGE && conversation.source == "bridge" -> {
                bridgeClient.updateConversation(
                    baseUrl = settings.bridgeUrl,
                    token = settings.bridgeToken,
                    conversationId = conversation.id,
                    title = title,
                    pinned = pinned,
                    starred = starred,
                    archived = archived,
                )
            }

            settings.connectionMode == ConnectionMode.CONVERSATION_SERVICE && conversation.source == "ls" -> {
                lsClient.updateConversation(
                    lsAddress = settings.lsAddress,
                    csrfToken = settings.lsCsrfToken,
                    conversationId = conversation.id,
                    title = title,
                    pinned = pinned,
                    starred = starred,
                    archived = archived,
                )
            }
        }
        return updated
    }

    suspend fun deleteConversation(settings: AppSettings, conversation: Conversation) {
        localStore.deleteConversation(conversation.id)
        when {
            settings.connectionMode == ConnectionMode.PC_BRIDGE && conversation.source == "bridge" -> {
                bridgeClient.deleteConversation(settings.bridgeUrl, settings.bridgeToken, conversation.id)
            }

            settings.connectionMode == ConnectionMode.CONVERSATION_SERVICE && conversation.source == "ls" -> {
                lsClient.deleteConversation(settings.lsAddress, settings.lsCsrfToken, conversation.id)
            }
        }
    }

    suspend fun persistConversationMessages(conversation: Conversation, messages: List<ChatMessage>) {
        localStore.upsertConversation(
            conversation.copy(
                messageCount = messages.size,
                updatedAt = Instant.now().toString(),
            )
        )
        localStore.saveMessages(conversation.id, messages)
    }

    fun streamPrompt(
        settings: AppSettings,
        conversation: Conversation,
        historyWithNewUserMsg: List<ChatMessage>,
        promptText: String,
    ): Flow<StreamEvent> {
        return when (settings.connectionMode) {
            ConnectionMode.PC_BRIDGE -> {
                bridgeClient.streamChat(
                    baseUrl = settings.bridgeUrl,
                    token = settings.bridgeToken,
                    conversationId = conversation.id,
                    prompt = promptText,
                    model = settings.selectedModel,
                    systemInstructions = settings.systemInstructions,
                    thinkingEnabled = settings.thinkingLevel.budgetTokens > 0,
                    geminiApiKeyFallback = settings.geminiApiKey,
                )
            }

            ConnectionMode.DIRECT_GEMINI -> {
                geminiClient.streamChat(
                    apiKey = settings.geminiApiKey,
                    model = settings.selectedModel,
                    history = historyWithNewUserMsg,
                    systemInstructions = settings.systemInstructions,
                    thinkingLevel = settings.thinkingLevel,
                )
            }

            ConnectionMode.CONVERSATION_SERVICE -> flow {
                val res = lsClient.createConversation(
                    lsAddress = settings.lsAddress,
                    csrfToken = settings.lsCsrfToken,
                    title = conversation.title.takeIf { it != "Новый диалог" }.orEmpty(),
                    model = settings.selectedModel,
                    initialPrompt = promptText,
                )
                res.fold(
                    onSuccess = { created ->
                        emit(
                            StreamEvent.ThoughtDelta(
                                "Запрос отправлен в Antigravity ConversationService (ID: ${created.id})."
                            )
                        )
                        emit(
                            StreamEvent.TextDelta(
                                "Сессия **${created.title}** запущена на Antigravity Language Server.\n\n" +
                                    "- **Conversation ID:** `${created.id}`\n" +
                                    "- **Статус:** `${created.runState}`\n\n" +
                                    "Обновите список диалогов, чтобы отслеживать состояние выполнения, или переключитесь в режим **ПК-мост Antigravity** для полного стриминга ответов и вызовов инструментов."
                            )
                        )
                        emit(StreamEvent.Done(conversationId = created.id, title = created.title))
                    },
                    onFailure = { err ->
                        emit(StreamEvent.Error("ConversationService: ${err.message}"))
                    },
                )
            }
        }
    }

    suspend fun cancelActiveTurn(settings: AppSettings, conversationId: String) {
        if (settings.connectionMode == ConnectionMode.PC_BRIDGE) {
            bridgeClient.cancelTurn(settings.bridgeUrl, settings.bridgeToken, conversationId)
        }
    }

    private fun sortConversations(list: List<Conversation>): List<Conversation> {
        return list
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<Conversation> { it.pinned }
                    .thenByDescending { it.updatedAt }
            )
    }
}
