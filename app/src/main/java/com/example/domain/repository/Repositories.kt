package com.example.domain.repository

import com.example.data.local.entity.ChatMessageEntity
import com.example.data.local.entity.ChatSessionEntity
import com.example.domain.model.CategoryItem
import com.example.domain.model.DocumentItem
import com.example.domain.model.RagChunkMatch
import com.example.domain.model.SearchResult
import kotlinx.coroutines.flow.Flow

interface DocumentRepository {
    fun getAllDocuments(): Flow<List<DocumentItem>>
    suspend fun getAllDocumentsDirect(): List<DocumentItem>
    fun getDocumentById(id: Long): Flow<DocumentItem?>
    suspend fun getDocumentByIdDirect(id: Long): DocumentItem?
    fun getFavoriteDocuments(): Flow<List<DocumentItem>>
    fun getRecentDocuments(limit: Int = 10): Flow<List<DocumentItem>>
    fun getExpiringDocuments(): Flow<List<DocumentItem>>
    fun getDocumentsByCategory(categoryId: Long): Flow<List<DocumentItem>>
    fun searchDocuments(query: String): Flow<List<SearchResult>>
    suspend fun performSemanticSearch(query: String): List<SearchResult>
    suspend fun findRelevantChunks(query: String, topK: Int = 3): List<RagChunkMatch>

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
        pageTexts: List<String> = emptyList()
    ): Long

    suspend fun updateDocument(document: DocumentItem)
    suspend fun deleteDocument(id: Long)
    suspend fun toggleFavorite(id: Long, isFavorite: Boolean)

    fun getAllCategories(): Flow<List<CategoryItem>>
    suspend fun createCategory(name: String, iconName: String, colorHex: String): Long
    suspend fun deleteCategory(id: Long)

    fun getAllTags(): Flow<List<String>>
    suspend fun updateDocumentTags(documentId: Long, tags: List<String>)
}

interface ChatRepository {
    fun getAllSessions(): Flow<List<ChatSessionEntity>>
    fun getMessagesForSession(sessionId: Long): Flow<List<ChatMessageEntity>>
    suspend fun createSession(title: String): Long
    suspend fun addMessage(sessionId: Long, role: String, content: String, sourceDocIds: String): Long
    suspend fun deleteSession(sessionId: Long)
}
