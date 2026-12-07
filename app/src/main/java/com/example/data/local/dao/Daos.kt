package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ChatMessageCitationEntity
import com.example.data.local.entity.ChatMessageEntity
import com.example.data.local.entity.ChatSessionEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.local.entity.DocumentEntity
import com.example.data.local.entity.DocumentTagEntity
import com.example.domain.model.DocumentRerankMetadata
import com.example.domain.model.LexicalChunkMatch
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents WHERE isArchived = 0 ORDER BY modifiedAt DESC")
    fun getAllDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isArchived = 1 ORDER BY modifiedAt DESC")
    fun getArchivedDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id")
    fun getDocumentById(id: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getDocumentByIdDirect(id: Long): DocumentEntity?

    @Query("SELECT * FROM documents WHERE isFavorite = 1 AND isArchived = 0 ORDER BY modifiedAt DESC")
    fun getFavoriteDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isArchived = 0 ORDER BY modifiedAt DESC LIMIT :limit")
    fun getRecentDocuments(limit: Int = 10): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE expiryDate IS NOT NULL AND expiryDate > 0 AND isArchived = 0 ORDER BY expiryDate ASC")
    fun getExpiringDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE categoryId = :categoryId AND isArchived = 0 ORDER BY modifiedAt DESC")
    fun getDocumentsByCategory(categoryId: Long): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE categoryId = :categoryId AND isArchived = 0 ORDER BY modifiedAt DESC")
    suspend fun getDocumentsByCategoryDirect(categoryId: Long): List<DocumentEntity>

    @Query("""
        SELECT * FROM documents 
        WHERE isArchived = 0
          AND (name LIKE '%' || :query || '%' 
               OR summary LIKE '%' || :query || '%' 
               OR extractedText LIKE '%' || :query || '%')
        ORDER BY modifiedAt DESC
    """)
    fun searchDocuments(query: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isArchived = 0")
    suspend fun getAllDocumentsDirect(): List<DocumentEntity>

    @Query("SELECT * FROM documents")
    suspend fun getAllDocumentsIncludingArchivedDirect(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE contentHash = :hash AND isArchived = 0 LIMIT 1")
    suspend fun findDocumentByContentHash(hash: String): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Update
    suspend fun updateDocument(document: DocumentEntity)

    @Query("UPDATE documents SET name = :newName, fileUri = :newFileUri, modifiedAt = :now WHERE id = :id")
    suspend fun updateDocumentName(id: Long, newName: String, newFileUri: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET categoryId = :newCategoryId, modifiedAt = :now WHERE id = :documentId")
    suspend fun updateDocumentCategory(documentId: Long, newCategoryId: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET categoryId = :newCategoryId, modifiedAt = :now WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: Long, newCategoryId: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDocumentById(id: Long)

    @Query("UPDATE documents SET isFavorite = :isFav WHERE id = :id")
    suspend fun updateFavorite(id: Long, isFav: Boolean)

    @Query("UPDATE documents SET isArchived = :isArchived, modifiedAt = :now WHERE id = :id")
    suspend fun updateArchived(id: Long, isArchived: Boolean, now: Long = System.currentTimeMillis())

    // Tags
    @Query("SELECT tag FROM document_tags WHERE documentId = :documentId")
    fun getTagsForDocument(documentId: Long): Flow<List<String>>

    @Query("SELECT tag FROM document_tags WHERE documentId = :documentId")
    suspend fun getTagsForDocumentDirect(documentId: Long): List<String>

    @Query("SELECT DISTINCT tag FROM document_tags ORDER BY tag ASC")
    fun getAllDistinctTags(): Flow<List<String>>

    @Query("SELECT * FROM document_tags")
    fun getAllTagsFlow(): Flow<List<DocumentTagEntity>>

    @Query("SELECT * FROM document_tags")
    suspend fun getAllTagsDirect(): List<DocumentTagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTag(tag: DocumentTagEntity)

    @Query("DELETE FROM document_tags WHERE documentId = :documentId")
    suspend fun deleteTagsForDocument(documentId: Long)

    // Chunks
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunk(chunk: DocumentChunkEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<DocumentChunkEntity>)

    @Query("SELECT * FROM document_chunks WHERE documentId = :documentId ORDER BY chunkIndex ASC")
    suspend fun getChunksForDocument(documentId: Long): List<DocumentChunkEntity>

    @Query("SELECT * FROM document_chunks")
    suspend fun getAllChunks(): List<DocumentChunkEntity>

    @Query("SELECT categoryId, COUNT(*) as docCount FROM documents WHERE isArchived = 0 GROUP BY categoryId")
    fun getCategoryDocCounts(): Flow<List<CategoryDocCount>>

    @Query("SELECT categoryId, COUNT(*) as docCount FROM documents WHERE isArchived = 0 GROUP BY categoryId")
    suspend fun getCategoryDocCountsDirect(): List<CategoryDocCount>

    @Query("SELECT COUNT(*) FROM document_chunks WHERE embeddingData IS NOT NULL")
    suspend fun getIndexedChunkCount(): Int

    @Query("SELECT COUNT(*) FROM document_chunks WHERE embeddingData IS NULL")
    suspend fun getPendingChunkCount(): Int

    @Query("SELECT COUNT(*) FROM documents WHERE processingStatus = 'FAILED'")
    suspend fun getFailedDocumentCount(): Int

    @Query("SELECT COUNT(*) FROM documents WHERE isArchived = 0")
    suspend fun getDocumentCount(): Int

    @Query("SELECT COUNT(*) FROM document_chunks")
    suspend fun getTotalChunkCount(): Int

    @Query("DELETE FROM document_chunks WHERE documentId = :documentId")
    suspend fun deleteChunksForDocument(documentId: Long)


    @Query("DELETE FROM document_chunks WHERE id = :chunkId")
    suspend fun deleteChunkById(chunkId: Long)

    @Update
    suspend fun updateChunk(chunk: DocumentChunkEntity)

    @Update
    suspend fun updateChunks(chunks: List<DocumentChunkEntity>)

    @Query("""
        SELECT * FROM document_chunks 
        WHERE documentId = :documentId 
          AND (embeddingData IS NULL 
               OR embeddingVersion != :currentVersion 
               OR embeddingModel != :currentModel)
        ORDER BY chunkIndex ASC
        LIMIT :limit
    """)
    suspend fun getPendingChunksForDocument(
        documentId: Long,
        currentVersion: Int,
        currentModel: String,
        limit: Int = 20
    ): List<DocumentChunkEntity>

    @Query("""
        SELECT * FROM document_chunks 
        WHERE (embeddingData IS NULL 
               OR embeddingVersion != :currentVersion 
               OR embeddingModel != :currentModel)
        ORDER BY id ASC
        LIMIT :limit
    """)
    suspend fun getAllPendingChunks(
        currentVersion: Int,
        currentModel: String,
        limit: Int = 20
    ): List<DocumentChunkEntity>

    // FTS Lexical Search
    @Query("""
        SELECT 
            c.id AS chunkId,
            c.documentId AS documentId,
            d.name AS documentName,
            c.pageNumber AS pageNumber,
            c.chunkText AS chunkText,
            snippet(document_chunks_fts, '<b>', '</b>', '...', -1, 30) AS snippetText,
            0.0 AS score
        FROM document_chunks c
        JOIN document_chunks_fts fts ON c.id = fts.rowid
        JOIN documents d ON c.documentId = d.id
        WHERE document_chunks_fts MATCH :query
    """)
    suspend fun searchChunksFts(query: String): List<LexicalChunkMatch>

    @Query("SELECT COUNT(*) FROM document_chunks_fts")
    suspend fun getFtsChunkCount(): Int

    @Query("""
        SELECT 
            c.id AS chunkId,
            c.documentId AS documentId,
            d.name AS documentName,
            c.pageNumber AS pageNumber,
            c.chunkText AS chunkText,
            c.embeddingData AS embeddingData,
            c.embeddingModel AS embeddingModel,
            c.embeddingVersion AS embeddingVersion
        FROM document_chunks c
        JOIN documents d ON c.documentId = d.id
        WHERE c.embeddingData IS NOT NULL
    """)
    suspend fun getStoredEmbeddingChunks(): List<StoredEmbeddingChunk>

    @Query("""
        SELECT 
            d.id AS id,
            d.isFavorite AS isFavorite,
            d.modifiedAt AS modifiedAt,
            d.createdAt AS createdAt,
            d.categoryId AS categoryId,
            c.name AS categoryName
        FROM documents d
        LEFT JOIN categories c ON d.categoryId = c.id
        WHERE d.id IN (:documentIds)
    """)
    suspend fun getRerankMetadataForDocuments(documentIds: List<Long>): List<DocumentRerankMetadata>
}

data class StoredEmbeddingChunk(
    val chunkId: Long,
    val documentId: Long,
    val documentName: String,
    val pageNumber: Int,
    val chunkText: String,
    val embeddingData: ByteArray?,
    val embeddingModel: String?,
    val embeddingVersion: Int?
)

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY id ASC")
    fun getAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun getAllCategoriesDirect(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun getCategoryCount(): Int

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getCategoryById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun getCategoryByNormalizedName(normalizedName: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Query("UPDATE categories SET name = :newName, normalizedName = :normalizedName WHERE id = :id")
    suspend fun updateCategoryName(id: Long, newName: String, normalizedName: String)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: Long)
}

data class CategoryDocCount(
    val categoryId: Long,
    val docCount: Int
)


@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun getAllSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getMessagesForSession(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("UPDATE chat_sessions SET updatedAt = :timestamp WHERE id = :sessionId")
    suspend fun updateSessionTimestamp(sessionId: Long, timestamp: Long)

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    // Citations
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCitations(citations: List<ChatMessageCitationEntity>)

    @Transaction
    suspend fun insertAssistantMessageWithCitations(
        message: ChatMessageEntity,
        citations: List<ChatMessageCitationEntity>
    ): Long {
        val messageId = insertMessage(message)
        if (citations.isNotEmpty()) {
            val citationsWithMessageId = citations.map { it.copy(messageId = messageId) }
            insertCitations(citationsWithMessageId)
        }
        return messageId
    }

    @Query("SELECT * FROM chat_message_citations WHERE messageId = :messageId ORDER BY sourceIndex ASC")
    suspend fun getCitationsForMessage(messageId: Long): List<ChatMessageCitationEntity>

    @Query("SELECT * FROM chat_message_citations WHERE messageId = :messageId ORDER BY sourceIndex ASC")
    fun getCitationsForMessageFlow(messageId: Long): Flow<List<ChatMessageCitationEntity>>
}

