package com.example.presentation.assistant

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AIProviderManager
import com.example.data.ai.AIProviderType
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.ChatMessageCitationEntity
import com.example.data.repository.ChatRepositoryImpl
import com.example.data.repository.DocumentRepositoryImpl
import com.example.data.retrieval.CitationValidator
import com.example.data.retrieval.CitationValidatorImpl
import com.example.domain.model.RagChunkMatch
import com.example.domain.repository.ChatRepository
import com.example.domain.repository.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import com.example.data.retrieval.RagContextBuilder
import com.example.data.retrieval.RagContextBuilderImpl
import com.example.data.local.entity.ChatSessionEntity
import com.example.domain.model.DocumentItem
import com.example.domain.model.RerankedSearchResult

data class AssistantUiMessage(
    val id: Long,
    val role: String,
    val content: String,
    val sources: List<RagChunkMatch> = emptyList(),
    val citations: List<ChatMessageCitationEntity> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class AssistantUiState(
    val messages: List<AssistantUiMessage> = emptyList(),
    val isThinking: Boolean = false,
    val currentInput: String = "",
    val activeSessionId: Long = 0L,
    val isCloudEngine: Boolean = false,
    val engineName: String = "",
    val errorMessage: String? = null,
    val showSwitchToCloudAction: Boolean = false,
    val selectedContextDocId: Long? = null,
    val selectedContextDocName: String? = null,
    val availableDocuments: List<DocumentItem> = emptyList(),
    val chatSessions: List<ChatSessionEntity> = emptyList()
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    private val database = DocMindDatabase.getInstance(application)
    private val documentRepository: DocumentRepository = DocumentRepositoryImpl(database)
    private val chatRepository: ChatRepository = ChatRepositoryImpl(database.chatDao())
    private val citationValidator: CitationValidator = CitationValidatorImpl()
    private val ragContextBuilder: RagContextBuilder = RagContextBuilderImpl()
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
        viewModelScope.launch(Dispatchers.IO) {
            val sessions = chatRepository.getAllSessions().first()
            if (sessions.isNotEmpty()) {
                activeSessionId.value = sessions.first().id
            }
        }

        viewModelScope.launch {
            chatRepository.getAllSessions().collect { sessions ->
                _uiState.value = _uiState.value.copy(chatSessions = sessions)
            }
        }

        viewModelScope.launch {
            documentRepository.getAllDocuments().collect { docs ->
                _uiState.value = _uiState.value.copy(availableDocuments = docs)
                // If a document was preselected by ID, resolve its title
                val currentDocId = _uiState.value.selectedContextDocId
                if (currentDocId != null) {
                    val matchingDoc = docs.firstOrNull { it.id == currentDocId }
                    if (matchingDoc != null) {
                        _uiState.value = _uiState.value.copy(selectedContextDocName = matchingDoc.name)
                    }
                }
            }
        }

        viewModelScope.launch {
            activeSessionId
                .flatMapLatest { id ->
                    if (id == null) kotlinx.coroutines.flow.flowOf(emptyList())
                    else chatRepository.getMessagesForSession(id)
                }
                .map { entities ->
                    entities.map { entity ->
                        val citations = chatRepository.getCitationsForMessage(entity.id)
                        AssistantUiMessage(
                            id = entity.id,
                            role = entity.role,
                            content = entity.content,
                            sources = parseSourceDocIds(entity.sourceDocIds),
                            citations = citations,
                            timestamp = entity.timestamp
                        )
                    }
                }
                .flowOn(Dispatchers.IO)
                .collect { uiMessages ->
                    _uiState.value = _uiState.value.copy(
                        activeSessionId = activeSessionId.value ?: 0L,
                        messages = uiMessages,
                        isCloudEngine = aiProviderManager.isCloudBased,
                        engineName = aiProviderManager.providerName
                    )
                }
        }

        viewModelScope.launch {
            aiProviderManager.currentType.collect { _ ->
                _uiState.value = _uiState.value.copy(
                    isCloudEngine = aiProviderManager.isCloudBased,
                    engineName = aiProviderManager.providerName
                )
            }
        }
    }

    fun setContextDocument(docId: Long?) {
        val docName = if (docId != null) {
            _uiState.value.availableDocuments.firstOrNull { it.id == docId }?.name
        } else null
        _uiState.value = _uiState.value.copy(
            selectedContextDocId = docId,
            selectedContextDocName = docName
        )
    }

    fun createNewSession() {
        viewModelScope.launch {
            sessionMutex.withLock {
                val newId = chatRepository.createSession("Chat ${java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}")
                activeSessionId.value = newId
            }
        }
    }

    fun switchSession(sessionId: Long) {
        viewModelScope.launch {
            sessionMutex.withLock {
                activeSessionId.value = sessionId
            }
        }
    }

    fun onInputChange(input: String) {
        _uiState.value = _uiState.value.copy(currentInput = input)
    }

    fun switchToCloudProvider() {
        aiProviderManager.setProviderType(AIProviderType.CLOUD_GEMINI)
        _uiState.value = _uiState.value.copy(
            isCloudEngine = true,
            engineName = aiProviderManager.providerName,
            errorMessage = null,
            showSwitchToCloudAction = false
        )
    }

    fun sendMessage(queryText: String) {
        val cleanQuery = queryText.trim()
        if (cleanQuery.isBlank()) return
        if (_uiState.value.isThinking) return

        _uiState.value = _uiState.value.copy(
            currentInput = "",
            isThinking = true,
            errorMessage = null,
            showSwitchToCloudAction = false
        )

        viewModelScope.launch {
            sendMutex.withLock {
                try {
                    val sessionId = ensureActiveSession()

                    // 1. Record user message before running retrieval/AI so the conversation survives failures.
                    chatRepository.addMessage(sessionId, "user", cleanQuery, "")

                    // 2. Build authoritative RAG context from the vault or scoped document.
                    val targetDocId = _uiState.value.selectedContextDocId
                    val ragContext = if (targetDocId != null) {
                        val reranked = documentRepository.searchReranked(cleanQuery, limit = 10)
                            .filter { it.documentId == targetDocId }
                        if (reranked.isNotEmpty()) {
                            ragContextBuilder.buildContext(cleanQuery, reranked, maxTokenBudget = 2500)
                        } else {
                            val docChunks = database.documentDao().getChunksForDocument(targetDocId)
                            val targetDoc = documentRepository.getDocumentByIdDirect(targetDocId)
                            val docName = targetDoc?.name ?: "Document"
                            val candidates = docChunks.take(5).mapIndexed { idx, chunk ->
                                RerankedSearchResult(
                                    chunkId = chunk.id,
                                    documentId = targetDocId,
                                    documentName = docName,
                                    pageNumber = chunk.pageNumber,
                                    chunkText = chunk.chunkText,
                                    rrfScore = 1f / (idx + 1),
                                    finalScore = 1f / (idx + 1),
                                    lexicalRank = idx + 1,
                                    semanticRank = idx + 1,
                                    isLowConfidence = false
                                )
                            }
                            ragContextBuilder.buildContext(cleanQuery, candidates, maxTokenBudget = 2500)
                        }
                    } else {
                        documentRepository.buildRagContext(cleanQuery, maxTokenBudget = 2500)
                    }

                    // 3. Synthesize an answer with the active provider using retrieved context chunks.
                    val contextChunks = ragContext.sources.map { source ->
                        RagChunkMatch(
                            documentId = source.documentId,
                            documentTitle = source.documentName,
                            pageNumber = source.pageNumber ?: 1,
                            chunkText = source.chunkText,
                            score = source.finalScore
                        )
                    }
                    val aiResponse = aiProviderManager.answerQuestion(cleanQuery, contextChunks)

                    // 4. Validate citations against the authoritative RagContext.
                    val validationResult = citationValidator.validate(aiResponse.text, ragContext)

                    // 5. Persist assistant message and valid citations atomically.
                    val sourceString = validationResult.validCitations.joinToString(";") { citation ->
                        "${citation.documentId}|${citation.documentName}|${citation.pageNumber}|${citation.snippetText.replace("|", "").replace(";", "")}"
                    }

                    chatRepository.addAssistantMessageWithCitations(
                        sessionId = sessionId,
                        content = validationResult.cleanedAnswer,
                        sourceDocIds = sourceString,
                        citations = validationResult.validCitations
                    )
                } catch (e: Exception) {
                    // Keep the UI usable if retrieval/provider work fails.
                    val message = e.message ?: "Please try again."
                    val sessionId = activeSessionId.value
                    if (sessionId != null) {
                        runCatching {
                            chatRepository.addMessage(
                                sessionId,
                                "assistant",
                                "I couldn't complete that request using ${aiProviderManager.providerName}. $message",
                                ""
                            )
                        }
                    }
                    val canOfferCloud = !aiProviderManager.isCloudBased && aiProviderManager.isCloudConfigured()
                    _uiState.value = _uiState.value.copy(
                        errorMessage = if (!aiProviderManager.isCloudBased) {
                            "Local processing failed: $message"
                        } else {
                            "Cloud processing failed: $message"
                        },
                        showSwitchToCloudAction = canOfferCloud
                    )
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
                    activeSessionId.value = null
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
