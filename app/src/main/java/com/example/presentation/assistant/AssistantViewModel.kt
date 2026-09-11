package com.example.presentation.assistant

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AIProviderManager
import com.example.data.local.database.DocMindDatabase
import com.example.data.repository.ChatRepositoryImpl
import com.example.data.repository.DocumentRepositoryImpl
import com.example.domain.model.RagChunkMatch
import com.example.domain.repository.ChatRepository
import com.example.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AssistantUiMessage(
    val id: Long,
    val role: String,
    val content: String,
    val sources: List<RagChunkMatch> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class AssistantUiState(
    val messages: List<AssistantUiMessage> = emptyList(),
    val isThinking: Boolean = false,
    val currentInput: String = "",
    val activeSessionId: Long = 0L,
    val isCloudEngine: Boolean = false,
    val engineName: String = "",
    val errorMessage: String? = null
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    private val database = DocMindDatabase.getInstance(application)
    private val documentRepository: DocumentRepository = DocumentRepositoryImpl(database)
    private val chatRepository: ChatRepository = ChatRepositoryImpl(database.chatDao())
    val aiProviderManager = AIProviderManager(application)

    private val _uiState = MutableStateFlow(
        AssistantUiState(
            isCloudEngine = aiProviderManager.isCloudBased,
            engineName = aiProviderManager.providerName
        )
    )
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private val activeSessionId = MutableStateFlow<Long?>(null)
    private val sessionMutex = Mutex()
    private val sendMutex = Mutex()

    init {
        viewModelScope.launch {
            ensureActiveSession()
        }

        viewModelScope.launch {
            activeSessionId
                .flatMapLatest { id ->
                    if (id == null) kotlinx.coroutines.flow.flowOf(emptyList())
                    else chatRepository.getMessagesForSession(id)
                }
                .collect { entities ->
                    val uiMessages = entities.map { entity ->
                        AssistantUiMessage(
                            id = entity.id,
                            role = entity.role,
                            content = entity.content,
                            sources = parseSourceDocIds(entity.sourceDocIds),
                            timestamp = entity.timestamp
                        )
                    }
                    _uiState.value = _uiState.value.copy(
                        activeSessionId = activeSessionId.value ?: 0L,
                        messages = uiMessages,
                        isCloudEngine = aiProviderManager.isCloudBased,
                        engineName = aiProviderManager.providerName
                    )
                }
        }
    }

    fun onInputChange(input: String) {
        _uiState.value = _uiState.value.copy(currentInput = input)
    }

    fun sendMessage(queryText: String) {
        val cleanQuery = queryText.trim()
        if (cleanQuery.isBlank()) return
        if (_uiState.value.isThinking) return

        _uiState.value = _uiState.value.copy(
            currentInput = "",
            isThinking = true,
            errorMessage = null
        )

        viewModelScope.launch {
            sendMutex.withLock {
                try {
                    val sessionId = ensureActiveSession()

                    // 1. Record user message before running retrieval/AI so the conversation survives failures.
                    chatRepository.addMessage(sessionId, "user", cleanQuery, "")

                    // 2. Retrieve the most relevant chunks from the vault.
                    val relevantChunks = documentRepository.findRelevantChunks(cleanQuery, topK = 3)

                    // 3. Synthesize an answer with the active provider.
                    val aiResponse = aiProviderManager.answerQuestion(cleanQuery, relevantChunks)

                    // 4. Persist source references using the existing compact wire format.
                    val sourceString = relevantChunks.joinToString(";") {
                        "${it.documentId}|${it.documentTitle}|${it.pageNumber}|${it.chunkText.replace("|", "").replace(";", "")}"
                    }

                    chatRepository.addMessage(sessionId, "assistant", aiResponse.text, sourceString)
                } catch (e: Exception) {
                    // Keep the UI usable if retrieval/provider work fails.
                    val message = e.message ?: "Please try again."
                    val sessionId = activeSessionId.value
                    if (sessionId != null) {
                        runCatching {
                            chatRepository.addMessage(
                                sessionId,
                                "assistant",
                                "I couldn't complete that request. $message",
                                ""
                            )
                        }
                    }
                    _uiState.value = _uiState.value.copy(errorMessage = message)
                } finally {
                    _uiState.value = _uiState.value.copy(isThinking = false)
                }
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            sendMutex.withLock {
                sessionMutex.withLock {
                    val oldSessionId = activeSessionId.value
                    if (oldSessionId != null) {
                        chatRepository.deleteSession(oldSessionId)
                    }
                    activeSessionId.value = chatRepository.createSession("New conversation")
                }
            }
        }
    }

    private suspend fun ensureActiveSession(): Long {
        activeSessionId.value?.let { return it }
        return sessionMutex.withLock {
            activeSessionId.value?.let { return@withLock it }
            val sessions = chatRepository.getAllSessions().first()
            val sessionId = sessions.firstOrNull()?.id
                ?: chatRepository.createSession("New conversation")
            activeSessionId.value = sessionId
            sessionId
        }
    }

    private fun parseSourceDocIds(raw: String): List<RagChunkMatch> {
        if (raw.isBlank()) return emptyList()
        return raw.split(";").mapNotNull { part ->
            val pieces = part.split("|")
            if (pieces.size >= 4) {
                val docId = pieces[0].toLongOrNull() ?: 0L
                val docTitle = pieces[1]
                val pageNum = pieces[2].toIntOrNull() ?: 1
                val chunkText = pieces[3]
                RagChunkMatch(
                    documentId = docId,
                    documentTitle = docTitle,
                    pageNumber = pageNum,
                    chunkText = chunkText,
                    score = 1f
                )
            } else null
        }
    }
}
