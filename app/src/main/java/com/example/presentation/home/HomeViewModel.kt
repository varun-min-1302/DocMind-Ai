package com.example.presentation.home

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AIProviderManager
import com.example.data.ingestion.DocumentIngestionManager
import com.example.data.ingestion.DocumentSource
import com.example.data.local.database.DocMindDatabase
import com.example.data.ocr.OcrProcessor
import com.example.data.repository.DocumentRepositoryImpl
import com.example.data.security.SecurityManager
import com.example.domain.model.CategoryItem
import com.example.domain.model.DocumentItem
import com.example.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

data class HomeUiState(
    val recentDocuments: List<DocumentItem> = emptyList(),
    val categories: List<CategoryItem> = emptyList(),
    val expiringDocuments: List<DocumentItem> = emptyList(),
    val favoriteDocuments: List<DocumentItem> = emptyList(),
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val isProcessingNewDoc: Boolean = false,
    val processingMessage: String = ""
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val database = DocMindDatabase.getInstance(application)
    private val repository: DocumentRepository = DocumentRepositoryImpl(database)
    val securityManager = SecurityManager(application)
    val aiProviderManager = AIProviderManager(application)
    private val ocrProcessor = OcrProcessor(application)
    private val ingestionManager = DocumentIngestionManager(
        extractor = ocrProcessor,
        aiProvider = aiProviderManager,
        repository = repository
    )

    val allDocuments = repository.getAllDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentDocuments = repository.getRecentDocuments(6)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categories = repository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expiringDocuments = repository.getExpiringDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _processingStatus = MutableStateFlow("")
    val processingStatus: StateFlow<String> = _processingStatus.asStateFlow()
    private val importMutex = Mutex()

    fun toggleFavorite(documentId: Long, currentFav: Boolean) {
        viewModelScope.launch {
            repository.toggleFavorite(documentId, !currentFav)
        }
    }

    suspend fun createCategory(name: String): Result<Long> {
        return runCatching {
            repository.createCategory(name, iconName = "folder", colorHex = "#616161")
        }
    }

    fun processNewDocument(
        sourceUri: Uri,
        fileName: String,
        mimeType: String,
        onComplete: (Long) -> Unit
    ) = processNewDocument(
        source = DocumentSource.PickedFile(sourceUri, fileName, mimeType),
        onComplete = onComplete
    )

    fun processNewDocument(
        source: DocumentSource,
        onComplete: (Long) -> Unit
    ) {
        viewModelScope.launch {
            if (!importMutex.tryLock()) {
                _processingStatus.value = "Another document is already being processed."
                return@launch
            }
            _isProcessing.value = true
            try {
                val result = ingestionManager.ingest(source) { status ->
                    _processingStatus.value = status
                }.getOrThrow()
                kotlinx.coroutines.delay(300)
                onComplete(result.documentId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _processingStatus.value = e.message ?: "Document processing failed."
            } finally {
                _isProcessing.value = false
                importMutex.unlock()
            }
        }
    }

    override fun onCleared() {
        ocrProcessor.close()
        super.onCleared()
    }
}
