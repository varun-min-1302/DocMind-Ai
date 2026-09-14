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
import com.example.data.preferences.AppColorTheme
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.DocumentPreferences
import com.example.data.preferences.NotificationPreferences
import com.example.data.preferences.ThemeMode
import com.example.data.storage.StorageBreakdown
import com.example.data.storage.StorageUtils
import com.example.data.update.UpdateRepository
import com.example.data.update.UpdateState
import com.example.domain.model.AttentionActionType
import com.example.domain.model.AttentionIconType
import com.example.domain.model.AttentionItem
import com.example.domain.model.IndexingStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
    private val repository: DocumentRepository = DocumentRepositoryImpl(
        database = database,
        embeddingScheduler = com.example.data.work.WorkManagerEmbeddingScheduler(application)
    )
    val securityManager = SecurityManager(application)
    val aiProviderManager = AIProviderManager(application)
    private val ocrProcessor = OcrProcessor(application)
    private val ingestionManager = DocumentIngestionManager(
        extractor = ocrProcessor,
        aiProvider = aiProviderManager,
        repository = repository
    )

    val allDocuments = repository.getAllDocuments()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentDocuments = repository.getRecentDocuments(6)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val categories = repository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val expiringDocuments = repository.getExpiringDocuments()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val appPreferences = AppPreferences.getInstance(application)
    val themeMode = appPreferences.themeMode
    val dynamicColor = appPreferences.dynamicColor
    val colorTheme = appPreferences.colorTheme
    val documentPreferences = appPreferences.documentPreferences
    val notificationPreferences = appPreferences.notificationPreferences

    val categoryDocCounts = repository.getCategoryDocumentCounts()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val updateRepository = UpdateRepository(preferences = appPreferences)
    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    val isUpdateBannerVisible: StateFlow<Boolean> = kotlinx.coroutines.flow.combine(
        updateState,
        appPreferences.dismissedReleaseTag
    ) { state, dismissedTag ->
        if (state is UpdateState.UpdateAvailable) {
            state.info.release.tagName != dismissedTag
        } else {
            false
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val importMutex = Mutex()
    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _processingStatus = MutableStateFlow("")
    val processingStatus: StateFlow<String> = _processingStatus.asStateFlow()

    private val _storageBreakdown = MutableStateFlow(StorageUtils.calculateStorageUsage(application))
    val storageBreakdown: StateFlow<StorageBreakdown> = _storageBreakdown.asStateFlow()

    private val _indexingStats = MutableStateFlow(
        IndexingStats(
            totalDocuments = 0,
            totalChunks = 0,
            indexedChunks = 0,
            pendingChunks = 0,
            failedDocuments = 0,
            ftsCount = 0
        )
    )
    val indexingStats: StateFlow<IndexingStats> = _indexingStats.asStateFlow()

    private val _isReindexing = MutableStateFlow(false)
    val isReindexing: StateFlow<Boolean> = _isReindexing.asStateFlow()

    init {
        refreshIndexingStats()
        checkForUpdates(isManual = false)
    }

    fun checkForUpdates(isManual: Boolean = false) {
        viewModelScope.launch {
            _updateState.value = UpdateState.Checking
            _updateState.value = updateRepository.checkForUpdates(isManual = isManual)
        }
    }

    fun dismissUpdate(tagName: String) {
        appPreferences.setDismissedReleaseTag(tagName)
    }

    fun setThemeMode(mode: ThemeMode) = appPreferences.setThemeMode(mode)
    fun setDynamicColor(enabled: Boolean) = appPreferences.setDynamicColor(enabled)
    fun setColorTheme(theme: AppColorTheme) = appPreferences.setColorTheme(theme)
    fun setDocumentPreferences(prefs: DocumentPreferences) = appPreferences.updateDocumentPreferences(prefs)
    fun setNotificationPreferences(prefs: NotificationPreferences) = appPreferences.updateNotificationPreferences(prefs)
    fun deleteCategory(categoryId: Long) {
        viewModelScope.launch {
            repository.deleteCategory(categoryId)
        }
    }

    val attentionItems: StateFlow<List<AttentionItem>> = combine(
        expiringDocuments,
        allDocuments,
        _isProcessing,
        _processingStatus
    ) { expiring, all, processing, status ->
        val items = mutableListOf<AttentionItem>()

        if (processing) {
            items.add(
                AttentionItem(
                    id = "processing",
                    title = "Processing Document",
                    subtitle = if (status.isNotBlank()) status else "Extracting text and indexing...",
                    iconType = AttentionIconType.PENDING,
                    actionType = AttentionActionType.NAVIGATE_SEARCH_INDEXING
                )
            )
        }

        val failedDocs = all.filter { it.processingStatus.equals("FAILED", ignoreCase = true) }
        if (failedDocs.isNotEmpty()) {
            items.add(
                AttentionItem(
                    id = "failed_${failedDocs.size}",
                    title = "${failedDocs.size} Document${if (failedDocs.size > 1) "s" else ""} Failed",
                    subtitle = "Tap to retry search and OCR indexing",
                    iconType = AttentionIconType.ERROR,
                    actionType = AttentionActionType.RETRY_FAILED
                )
            )
        }

        if (expiring.isNotEmpty()) {
            val expiredCount = expiring.count { it.isExpired }
            val soonCount = expiring.size - expiredCount
            val title = when {
                expiredCount > 0 && soonCount > 0 -> "$expiredCount expired, $soonCount expiring soon"
                expiredCount > 0 -> "$expiredCount document${if (expiredCount > 1) "s" else ""} expired"
                else -> "$soonCount document${if (soonCount > 1) "s" else ""} expire soon"
            }
            items.add(
                AttentionItem(
                    id = "expiring_${expiring.size}",
                    title = title,
                    subtitle = "Review validity and update your records",
                    iconType = AttentionIconType.EXPIRY,
                    actionType = AttentionActionType.NAVIGATE_EXPIRING
                )
            )
        }

        items
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun refreshStorageBreakdown() {
        viewModelScope.launch {
            _storageBreakdown.value = StorageUtils.calculateStorageUsage(getApplication())
        }
    }

    fun clearTemporaryFiles() {
        viewModelScope.launch {
            StorageUtils.clearTemporaryFiles(getApplication())
            refreshStorageBreakdown()
        }
    }

    fun refreshIndexingStats() {
        viewModelScope.launch {
            _indexingStats.value = repository.getIndexingStats()
        }
    }

    fun rebuildSearchIndex() {
        viewModelScope.launch {
            _isReindexing.value = true
            repository.rebuildSearchIndex()
            _indexingStats.value = repository.getIndexingStats()
            _isReindexing.value = false
        }
    }

    fun renameCategory(categoryId: Long, newName: String) {
        viewModelScope.launch {
            repository.renameCategory(categoryId, newName)
        }
    }


    fun toggleFavorite(documentId: Long, currentFav: Boolean) {
        viewModelScope.launch {
            repository.toggleFavorite(documentId, !currentFav)
        }
    }

    fun deleteDocument(documentId: Long) {
        viewModelScope.launch {
            repository.deleteDocument(documentId)
        }
    }

    fun deleteDocuments(documentIds: Set<Long>) {
        viewModelScope.launch {
            documentIds.forEach { id ->
                repository.deleteDocument(id)
            }
        }
    }

    fun toggleFavoriteBatch(documentIds: Set<Long>, targetFavorite: Boolean) {
        viewModelScope.launch {
            documentIds.forEach { id ->
                repository.toggleFavorite(id, targetFavorite)
            }
        }
    }

    fun updateDocumentCategory(documentId: Long, newCategoryId: Long) {
        viewModelScope.launch {
            val doc = allDocuments.value.find { it.id == documentId }
            if (doc != null) {
                repository.updateDocument(doc.copy(categoryId = newCategoryId))
            }
        }
    }

    fun updateDocumentsCategory(documentIds: Set<Long>, newCategoryId: Long) {
        viewModelScope.launch {
            documentIds.forEach { id ->
                val doc = allDocuments.value.find { it.id == id }
                if (doc != null) {
                    repository.updateDocument(doc.copy(categoryId = newCategoryId))
                }
            }
        }
    }

    fun renameDocument(documentId: Long, newName: String) {
        viewModelScope.launch {
            val doc = allDocuments.value.find { it.id == documentId }
            if (doc != null && newName.isNotBlank()) {
                repository.updateDocument(doc.copy(name = newName.trim()))
            }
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

    fun processMultipleDocuments(
        sources: List<DocumentSource>,
        onComplete: (List<Long>) -> Unit = {}
    ) {
        if (sources.isEmpty()) return
        viewModelScope.launch {
            if (!importMutex.tryLock()) {
                _processingStatus.value = "Another document is already being processed."
                return@launch
            }
            _isProcessing.value = true
            val createdDocIds = mutableListOf<Long>()
            val total = sources.size
            try {
                sources.forEachIndexed { index, source ->
                    val filePrefix = if (total > 1) "[${index + 1}/$total] ${source.fileName}: " else ""
                    val result = ingestionManager.ingest(source) { status ->
                        _processingStatus.value = "$filePrefix$status"
                    }
                    result.onSuccess { res ->
                        createdDocIds.add(res.documentId)
                    }.onFailure { error ->
                        _processingStatus.value = "$filePrefix${error.message ?: "Failed"}"
                    }
                }
                if (createdDocIds.isNotEmpty()) {
                    _processingStatus.value = if (createdDocIds.size == 1) {
                        "Document indexed in vault!"
                    } else {
                        "Successfully indexed ${createdDocIds.size} documents in vault!"
                    }
                    kotlinx.coroutines.delay(300)
                    onComplete(createdDocIds)
                } else {
                    _processingStatus.value = "Failed to import selected document(s)."
                }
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

    fun processNewDocument(
        source: DocumentSource,
        onComplete: (Long) -> Unit
    ) {
        processMultipleDocuments(listOf(source)) { ids ->
            if (ids.isNotEmpty()) onComplete(ids.first())
        }
    }

    override fun onCleared() {
        ocrProcessor.close()
        super.onCleared()
    }
}
