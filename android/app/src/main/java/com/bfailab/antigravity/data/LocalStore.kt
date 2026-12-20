package com.bfailab.antigravity.data

import android.content.Context
import com.bfailab.antigravity.model.AppSettings
import com.bfailab.antigravity.model.ChatMessage
import com.bfailab.antigravity.model.Conversation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class PersistedState(
    val settings: AppSettings = AppSettings(),
    val conversations: List<Conversation> = emptyList(),
    val messagesByConversation: Map<String, List<ChatMessage>> = emptyMap(),
)

/**
 * Lightweight, atomic JSON persistence stored in app internal storage (`filesDir`).
 * Keeps all local conversations, cached bridge histories, and user settings across restarts.
 */
class LocalStore(context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
    private val mutex = Mutex()
    private val stateFile = File(context.filesDir, "antigravity_state.json")
    private var cache: PersistedState? = null

    private suspend fun loadLocked(): PersistedState {
        cache?.let { return it }
        val loaded = withContext(Dispatchers.IO) {
            if (!stateFile.exists()) {
                PersistedState()
            } else {
                runCatching {
                    json.decodeFromString<PersistedState>(stateFile.readText(Charsets.UTF_8))
                }.getOrDefault(PersistedState())
            }
        }
        val migratedSettings = DeviceBinding.profile.applyPermanentBinding(loaded.settings)
        val effective = if (migratedSettings != loaded.settings) {
            loaded.copy(settings = migratedSettings).also { updated ->
                withContext(Dispatchers.IO) {
                    runCatching {
                        val tmp = File(stateFile.parentFile, "antigravity_state.tmp")
                        tmp.writeText(json.encodeToString(updated), Charsets.UTF_8)
                        tmp.renameTo(stateFile)
                    }
                }
            }
        } else {
            loaded
        }
        cache = effective
        return effective
    }

    private suspend fun saveLocked(state: PersistedState) {
        cache = state
        withContext(Dispatchers.IO) {
            val tmp = File(stateFile.parentFile, "antigravity_state.tmp")
            tmp.writeText(json.encodeToString(state), Charsets.UTF_8)
            tmp.renameTo(stateFile)
        }
    }

    suspend fun getSettings(): AppSettings = mutex.withLock {
        loadLocked().settings
    }

    suspend fun saveSettings(settings: AppSettings) = mutex.withLock {
        val current = loadLocked()
        saveLocked(current.copy(settings = settings))
    }

    suspend fun getConversations(): List<Conversation> = mutex.withLock {
        loadLocked().conversations
    }

    suspend fun saveConversations(conversations: List<Conversation>) = mutex.withLock {
        val current = loadLocked()
        saveLocked(current.copy(conversations = conversations))
    }

    suspend fun upsertConversation(conversation: Conversation) = mutex.withLock {
        val current = loadLocked()
        val updated = current.conversations.filterNot { it.id == conversation.id } + conversation
        saveLocked(current.copy(conversations = updated))
    }

    suspend fun deleteConversation(conversationId: String) = mutex.withLock {
        val current = loadLocked()
        val updatedConvs = current.conversations.filterNot { it.id == conversationId }
        val updatedMsgs = current.messagesByConversation - conversationId
        saveLocked(
            current.copy(
                conversations = updatedConvs,
                messagesByConversation = updatedMsgs,
            )
        )
    }

    suspend fun getMessages(conversationId: String): List<ChatMessage> = mutex.withLock {
        loadLocked().messagesByConversation[conversationId].orEmpty()
    }

    suspend fun saveMessages(conversationId: String, messages: List<ChatMessage>) = mutex.withLock {
        val current = loadLocked()
        val updated = current.messagesByConversation.toMutableMap()
        updated[conversationId] = messages
        saveLocked(current.copy(messagesByConversation = updated))
    }
}
