package com.example.domain.repository

import com.example.data.local.entity.ChatMessageCitationEntity
import com.example.data.local.entity.ChatMessageEntity
import com.example.data.local.entity.ChatSessionEntity
import com.example.domain.model.CategoryItem
import com.example.domain.model.DocumentItem
import com.example.domain.model.HybridSearchResult
import com.example.domain.model.RagChunkMatch
import com.example.domain.model.RagContext
import com.example.domain.model.RerankedSearchResult
import com.example.domain.model.SearchResult
import com.example.domain.model.ValidatedCitation
import kotlinx.coroutines.flow.Flow

interface DocumentRepository {
    fun getAllDocuments(): Flow<List<DocumentItem>>
    suspend fun getAllDocumentsDirect(): List<DocumentItem>
    fun getDocumentById(id: Long): Flow<DocumentItem?>
    suspend fun getDocumentByIdDirect(id: Long): DocumentItem?
    fun getFavoriteDocuments(): Flow<List<DocumentItem>>
    fun getArchivedDocuments(): Flow<List<DocumentItem>>
    fun getRecentDocuments(limit: Int = 10): Flow<List<DocumentItem>>
    fun getExpiringDocuments(): Flow<List<DocumentItem>>
    fun getDocumentsByCategory(categoryId: Long): Flow<List<DocumentItem>>
    fun searchDocuments(query: String): Flow<List<SearchResult>>
    suspend fun performSemanticSearch(query: String): List<SearchResult>
    suspend fun findRelevantChunks(query: String, topK: Int = 3): List<RagChunkMatch>
    suspend fun searchChunksLexical(query: String): List<com.example.domain.model.LexicalChunkMatch>
    suspend fun searchHybrid(query: String, limit: Int = 20): List<HybridSearchResult>
    suspend fun searchReranked(query: String, limit: Int = 5): List<RerankedSearchResult>
    suspend fun buildRagContext(query: String, maxTokenBudget: Int = 2500): RagContext

    suspend fun insertDocument(
        name: String,
        mimeType: String,
        fileUri: String,
        categoryId: Long,
        extractedText: String,
        summary: String,
        tags: List<String>,
        issueDate: Long?,
        expiryDate: Long?,
        fileSize: Long = 0L,
        pageTexts: List<String> = emptyList(),
        contentHash: String? = null
    ): Long

    suspend fun updateDocument(document: DocumentItem)
    suspend fun updateDocumentCategory(documentId: Long, newCategoryId: Long)
    suspend fun deleteDocument(id: Long)
    suspend fun toggleFavorite(id: Long, isFavorite: Boolean)
    suspend fun archiveDocument(id: Long)
    suspend fun restoreDocument(id: Long)
    suspend fun renameDocument(documentId: Long, newName: String): Result<Unit>
    suspend fun copyDocument(documentId: Long, newName: String? = null): Result<Long>
    suspend fun findDocumentByContentHash(hash: String): DocumentItem?

    fun getAllCategories(): Flow<List<CategoryItem>>
    fun getCategoryDocumentCounts(): Flow<Map<Long, Int>>
    suspend fun createCategory(name: String, iconName: String, colorHex: String): Long
    suspend fun renameCategory(id: Long, newName: String)
    suspend fun deleteCategory(id: Long)

    fun getAllTags(): Flow<List<String>>
    suspend fun updateDocumentTags(documentId: Long, tags: List<String>)

    suspend fun rebuildSearchIndex()
    suspend fun reindexDocument(documentId: Long)
    suspend fun getRelatedDocuments(documentId: Long, topK: Int = 3): List<com.example.domain.model.RelatedDocumentMatch>
    suspend fun getIndexingStats(): com.example.domain.model.IndexingStats
    suspend fun getDocumentHealth(documentId: Long): com.example.domain.model.DocumentHealth
}


interface ChatRepository {
    fun getAllSessions(): Flow<List<ChatSessionEntity>>
    fun getMessagesForSession(sessionId: Long): Flow<List<ChatMessageEntity>>
    suspend fun createSession(title: String): Long
    suspend fun addMessage(sessionId: Long, role: String, content: String, sourceDocIds: String): Long
    suspend fun addAssistantMessageWithCitations(
        sessionId: Long,
        content: String,
        sourceDocIds: String,
        citations: List<ValidatedCitation>
    ): Long
    suspend fun getCitationsForMessage(messageId: Long): List<ChatMessageCitationEntity>
    fun getCitationsForMessageFlow(messageId: Long): Flow<List<ChatMessageCitationEntity>>
    suspend fun deleteSession(sessionId: Long)
}

