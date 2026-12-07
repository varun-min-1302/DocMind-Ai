package com.example.presentation.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.database.DocMindDatabase
import com.example.data.repository.DocumentRepositoryImpl
import com.example.domain.model.CategoryItem
import com.example.domain.model.DocumentItem
import com.example.domain.model.SearchResult
import com.example.domain.repository.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SearchUiState(
    val query: String = "",
    val results: List<SearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val selectedCategoryId: Long? = null,
    val isFavoritesOnly: Boolean = false,
    val isExpiringOnly: Boolean = false,
    val isSemanticMode: Boolean = true
)

class SearchViewModel(application: Application) : AndroidViewModel(application) {
    private val database = DocMindDatabase.getInstance(application)
    private val repository: DocumentRepository = DocumentRepositoryImpl(database)

    val categories = repository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDocs = repository.getAllDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        executeSearch("")
    }

    fun onQueryChange(newQuery: String) {
        _uiState.value = _uiState.value.copy(query = newQuery)
        executeSearch(newQuery)
    }

    fun setSelectedCategory(catId: Long?) {
        _uiState.value = _uiState.value.copy(selectedCategoryId = catId)
        executeSearch(_uiState.value.query)
    }

    fun setCategoryFilter(catId: Long?) {
        val current = _uiState.value.selectedCategoryId
        _uiState.value = _uiState.value.copy(
            selectedCategoryId = if (current == catId) null else catId
        )
        executeSearch(_uiState.value.query)
    }

    fun toggleFavoritesOnly() {
        _uiState.value = _uiState.value.copy(isFavoritesOnly = !_uiState.value.isFavoritesOnly)
        executeSearch(_uiState.value.query)
    }

    fun toggleExpiringOnly() {
        _uiState.value = _uiState.value.copy(isExpiringOnly = !_uiState.value.isExpiringOnly)
        executeSearch(_uiState.value.query)
    }

    fun toggleSemanticMode() {
        _uiState.value = _uiState.value.copy(isSemanticMode = !_uiState.value.isSemanticMode)
        executeSearch(_uiState.value.query)
    }

    private fun executeSearch(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSearching = true)
            val currentState = _uiState.value

            val filtered = withContext(Dispatchers.IO) {
                val searchResults: List<SearchResult> = if (query.isBlank()) {
                    val docs = repository.getAllDocumentsDirect()
                    docs.map {
                        SearchResult(
                            document = it,
                            matchingSnippet = it.summary.ifBlank { it.extractedText.take(100) },
                            matchReason = "Vault document",
                            score = 1f
                        )
                    }
                } else {
                    if (currentState.isSemanticMode) {
                        repository.performSemanticSearch(query)
                    } else {
                        val docs = repository.getAllDocumentsDirect()
                        docs.filter {
                            it.name.contains(query, ignoreCase = true) ||
                                    it.summary.contains(query, ignoreCase = true) ||
                                    it.extractedText.contains(query, ignoreCase = true) ||
                                    it.tags.any { tag -> tag.contains(query, ignoreCase = true) }
                        }.map {
                            SearchResult(
                                document = it,
                                matchingSnippet = it.summary.ifBlank { it.extractedText.take(100) },
                                matchReason = "Keyword match",
                                score = 1f
                            )
                        }
                    }
                }

                searchResults.filter { res ->
                    val doc = res.document
                    val matchesCategory = currentState.selectedCategoryId == null || doc.categoryId == currentState.selectedCategoryId
                    val matchesFav = !currentState.isFavoritesOnly || doc.isFavorite
                    val matchesExpiring = !currentState.isExpiringOnly || doc.isExpiringSoon || doc.isExpired
                    matchesCategory && matchesFav && matchesExpiring
                }
            }

            _uiState.value = _uiState.value.copy(
                results = filtered,
                isSearching = false
            )
        }
    }
}
