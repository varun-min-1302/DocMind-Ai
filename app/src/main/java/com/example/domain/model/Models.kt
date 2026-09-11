package com.example.domain.model

data class DocumentItem(
    val id: Long,
    val name: String,
    val mimeType: String,
    val fileUri: String,
    val categoryId: Long,
    val categoryName: String = "Other",
    val categoryColor: String = "#1B6EF3",
    val createdAt: Long,
    val modifiedAt: Long,
    val size: Long,
    val pageCount: Int,
    val summary: String,
    val extractedText: String,
    val isFavorite: Boolean,
    val issueDate: Long?,
    val expiryDate: Long?,
    val processingStatus: String,
    val tags: List<String> = emptyList()
) {
    val isExpiringSoon: Boolean
        get() {
            if (expiryDate == null) return false
            val now = System.currentTimeMillis()
            val thirtyDaysMs = 30L * 24 * 60 * 60 * 1000
            return expiryDate > now && (expiryDate - now) <= thirtyDaysMs
        }

    val isExpired: Boolean
        get() {
            if (expiryDate == null) return false
            return expiryDate <= System.currentTimeMillis()
        }

    val formattedSize: String
        get() {
            if (size <= 0) return "0 KB"
            val kb = size / 1024.0
            return if (kb < 1024) "%.1f KB".format(kb) else "%.2f MB".format(kb / 1024.0)
        }
}

data class CategoryItem(
    val id: Long,
    val name: String,
    val iconName: String,
    val colorHex: String,
    val documentCount: Int = 0
)

data class SearchResult(
    val document: DocumentItem,
    val matchingSnippet: String,
    val matchReason: String,
    val score: Float
)

data class RagChunkMatch(
    val documentId: Long,
    val documentTitle: String,
    val pageNumber: Int,
    val chunkText: String,
    val score: Float
)

data class AiResponse(
    val text: String,
    val sources: List<RagChunkMatch> = emptyList(),
    val isFromOfflineEngine: Boolean = true
)

data class ExtractedMetadata(
    val title: String,
    val categoryId: Long,
    val summary: String,
    val tags: List<String>,
    val issueDate: Long?,
    val expiryDate: Long?,
    val keyEntities: List<String>
)
