package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.Locale

@Entity(
    tableName = "categories",
    indices = [Index(value = ["normalizedName"], unique = true)]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val iconName: String,
    val colorHex: String = "#1B6EF3",
    val normalizedName: String = name.trim().lowercase(Locale.ROOT)
)

@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_DEFAULT
        )
    ],
    indices = [
        Index(value = ["categoryId"]),
        Index(value = ["isFavorite"]),
        Index(value = ["expiryDate"]),
        Index(value = ["isArchived"]),
        Index(value = ["contentHash"])
    ]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mimeType: String,
    val fileUri: String,
    val categoryId: Long = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
    val size: Long = 0,
    val pageCount: Int = 1,
    val summary: String = "",
    val extractedText: String = "",
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val contentHash: String? = null,
    val issueDate: Long? = null,
    val expiryDate: Long? = null,
    val processingStatus: String = "COMPLETED", // PENDING, PROCESSING, COMPLETED, FAILED
    val thumbnailUri: String? = null
)

@Entity(
    tableName = "document_chunks",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["documentId"])]
)
data class DocumentChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val pageNumber: Int = 1,
    val chunkIndex: Int = 0,
    val chunkText: String,
    val embeddingJson: String = "", // Legacy field preserved for backward compatibility
    val tokenCount: Int = 0,
    val embeddingData: ByteArray? = null,
    val embeddingModel: String? = null,
    val embeddingVersion: Int? = null,
    val contentHash: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as DocumentChunkEntity

        if (id != other.id) return false
        if (documentId != other.documentId) return false
        if (pageNumber != other.pageNumber) return false
        if (chunkIndex != other.chunkIndex) return false
        if (chunkText != other.chunkText) return false
        if (embeddingJson != other.embeddingJson) return false
        if (tokenCount != other.tokenCount) return false
        if (embeddingData != null) {
            if (other.embeddingData == null) return false
            if (!embeddingData.contentEquals(other.embeddingData)) return false
        } else if (other.embeddingData != null) return false
        if (embeddingModel != other.embeddingModel) return false
        if (embeddingVersion != other.embeddingVersion) return false
        if (contentHash != other.contentHash) return false
        if (createdAt != other.createdAt) return false
        if (updatedAt != other.updatedAt) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + documentId.hashCode()
        result = 31 * result + pageNumber
        result = 31 * result + chunkIndex
        result = 31 * result + chunkText.hashCode()
        result = 31 * result + embeddingJson.hashCode()
        result = 31 * result + tokenCount
        result = 31 * result + (embeddingData?.contentHashCode() ?: 0)
        result = 31 * result + (embeddingModel?.hashCode() ?: 0)
        result = 31 * result + (embeddingVersion ?: 0)
        result = 31 * result + (contentHash?.hashCode() ?: 0)
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + updatedAt.hashCode()
        return result
    }
}

@Entity(
    tableName = "document_tags",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["documentId"]), Index(value = ["tag"])]
)
data class DocumentTagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val tag: String
)

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val role: String, // "user" or "assistant"
    val content: String,
    val sourceDocIds: String = "", // e.g., "1:Resume.pdf:Page 1, 2:Certificate.pdf:Page 1"
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_message_citations",
    foreignKeys = [
        ForeignKey(
            entity = ChatMessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["messageId"])]
)
data class ChatMessageCitationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: Long,
    val chunkId: Long? = null,
    val documentId: Long,
    val documentName: String,
    val pageNumber: Int,
    val sourceIndex: Int,
    val snippetText: String
)
