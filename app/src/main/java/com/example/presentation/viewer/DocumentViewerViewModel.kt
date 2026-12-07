package com.example.presentation.viewer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AIProviderManager
import com.example.data.local.database.DocMindDatabase
import com.example.data.repository.DocumentRepositoryImpl
import com.example.domain.model.CategoryItem
import com.example.domain.model.DocumentHealth
import com.example.domain.model.DocumentItem
import com.example.domain.model.RelatedDocumentMatch
import com.example.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DocumentViewerUiState(
    val document: DocumentItem? = null,
    val isLoading: Boolean = true,
    val isAiProcessing: Boolean = false,
    val aiInsightText: String? = null,
    val selectedTab: Int = 0, // 0: Overview, 1: Extracted Text, 2: AI Insights
    val health: DocumentHealth? = null,
    val relatedDocuments: List<RelatedDocumentMatch> = emptyList(),
    val isReindexing: Boolean = false
)

class DocumentViewerViewModel(
    application: Application,
    private val documentId: Long
) : AndroidViewModel(application) {
    private val database = DocMindDatabase.getInstance(application)
    private val repository: DocumentRepository = DocumentRepositoryImpl(database)
    val aiProviderManager = AIProviderManager(application)

    private val _uiState = MutableStateFlow(DocumentViewerUiState())
    val uiState: StateFlow<DocumentViewerUiState> = _uiState.asStateFlow()
    val categories: Flow<List<CategoryItem>> = repository.getAllCategories()

    init {
        loadDocument()
        refreshHealthAndRelated()
    }

    private fun loadDocument() {
        viewModelScope.launch {
            repository.getDocumentById(documentId).collect { doc ->
                _uiState.value = _uiState.value.copy(
                    document = doc,
                    isLoading = false
                )
                refreshHealthAndRelated()
            }
        }
    }

    fun refreshHealthAndRelated() {
        viewModelScope.launch {
            val health = repository.getDocumentHealth(documentId)
            val related = repository.getRelatedDocuments(documentId)
            _uiState.value = _uiState.value.copy(
                health = health,
                relatedDocuments = related
            )
        }
    }

    fun retryIndexing() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isReindexing = true)
            repository.reindexDocument(documentId)
            val health = repository.getDocumentHealth(documentId)
            val related = repository.getRelatedDocuments(documentId)
            _uiState.value = _uiState.value.copy(
                health = health,
                relatedDocuments = related,
                isReindexing = false
            )
        }
    }

    fun selectTab(index: Int) {
        _uiState.value = _uiState.value.copy(selectedTab = index)
    }

    fun toggleFavorite() {
        val current = _uiState.value.document ?: return
        viewModelScope.launch {
            repository.toggleFavorite(current.id, !current.isFavorite)
        }
    }

    fun deleteDocument(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteDocument(documentId)
            onDeleted()
        }
    }

    fun updateTags(newTags: List<String>) {
        viewModelScope.launch {
            repository.updateDocumentTags(documentId, newTags)
        }
    }

    fun regenerateSummary() {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isAiProcessing = true)
            val newSummary = aiProviderManager.generateSummary(doc.extractedText, doc.mimeType)
            repository.updateDocument(doc.copy(summary = newSummary))
            val updated = repository.getDocumentByIdDirect(documentId)
            _uiState.value = _uiState.value.copy(
                document = updated,
                isAiProcessing = false
            )
        }
    }

    fun runAiSummarize() {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isAiProcessing = true, selectedTab = 2)
            val summary = aiProviderManager.generateSummary(doc.extractedText, doc.mimeType)
            _uiState.value = _uiState.value.copy(
                aiInsightText = "### AI Executive Summary\n\n$summary",
                isAiProcessing = false
            )
        }
    }

    fun runAiExtractEntities() {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isAiProcessing = true, selectedTab = 2)
            val meta = aiProviderManager.extractMetadata(doc.extractedText, doc.name)
            val entitiesText = StringBuilder("### Key Information Extracted\n\n")
            if (meta.keyEntities.isNotEmpty()) {
                entitiesText.append("**Identified Entities:**\n")
                meta.keyEntities.forEach { entitiesText.append("• $it\n") }
                entitiesText.append("\n")
            }
            entitiesText.append("**Suggested Tags:** ${meta.tags.joinToString(", ")}\n\n")
            if (meta.expiryDate != null) {
                val expDate = java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault()).format(java.util.Date(meta.expiryDate))
                entitiesText.append("**Detected Expiry/Due Date:** $expDate\n")
            }
            _uiState.value = _uiState.value.copy(
                aiInsightText = entitiesText.toString(),
                isAiProcessing = false
            )
        }
    }

    fun runAiFindDates() {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isAiProcessing = true, selectedTab = 2)
            val (issue, expiry) = aiProviderManager.findImportantDates(doc.extractedText)
            val dateStr = StringBuilder("### Important Dates Detected\n\n")
            val format = java.text.SimpleDateFormat("MMMM d, yyyy", java.util.Locale.getDefault())
            if (issue != null) {
                dateStr.append("• **Issue / Billing Date:** ${format.format(java.util.Date(issue))}\n")
            } else {
                dateStr.append("• **Issue Date:** None detected\n")
            }
            if (expiry != null) {
                dateStr.append("• **Expiry / Due Date:** ${format.format(java.util.Date(expiry))}\n")
            } else {
                dateStr.append("• **Expiry / Due Date:** None detected\n")
            }
            _uiState.value = _uiState.value.copy(
                aiInsightText = dateStr.toString(),
                isAiProcessing = false
            )
        }
    }

    fun archiveDocument(onArchived: () -> Unit) {
        viewModelScope.launch {
            repository.archiveDocument(documentId)
            onArchived()
        }
    }

    fun restoreDocument(onRestored: () -> Unit) {
        viewModelScope.launch {
            repository.restoreDocument(documentId)
            onRestored()
        }
    }

    fun renameDocument(newName: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = repository.renameDocument(documentId, newName)
            if (result.isSuccess) {
                val updated = repository.getDocumentByIdDirect(documentId)
                if (updated != null) {
                    _uiState.value = _uiState.value.copy(document = updated)
                }
            }
            onDone(result.isSuccess)
        }
    }

    fun moveDocument(newCategoryId: Long, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                repository.updateDocumentCategory(documentId, newCategoryId)
                val updated = repository.getDocumentByIdDirect(documentId)
                if (updated != null) {
                    _uiState.value = _uiState.value.copy(document = updated)
                }
                onDone(true)
            } catch (e: Exception) {
                onDone(false)
            }
        }
    }

    fun copyDocument(onDone: (Long?) -> Unit) {
        viewModelScope.launch {
            val result = repository.copyDocument(documentId)
            onDone(result.getOrNull())
        }
    }
}
