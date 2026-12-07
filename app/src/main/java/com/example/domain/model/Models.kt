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
    val isArchived: Boolean = false,
    val contentHash: String? = null,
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

data class LexicalChunkMatch(
    val chunkId: Long,
    val documentId: Long,
    val documentName: String = "",
    val pageNumber: Int,
    val chunkText: String,
    val snippetText: String,
    val score: Float = 0f
)

data class HybridSearchResult(
    val chunkId: Long,
    val documentId: Long,
    val documentName: String,
    val pageNumber: Int,
    val chunkText: String,
    val lexicalRank: Int? = null,
    val semanticRank: Int? = null,
    val lexicalScore: Float? = null,
    val semanticScore: Float? = null,
    val rrfScore: Float,
    val isLowConfidence: Boolean = rrfScore < 0.020f
)

data class RerankedSearchResult(
    val chunkId: Long,
    val documentId: Long,
    val documentName: String,
    val pageNumber: Int,
    val chunkText: String,
    val lexicalRank: Int? = null,
    val semanticRank: Int? = null,
    val lexicalScore: Float? = null,
    val semanticScore: Float? = null,
    val rrfScore: Float,
    val finalScore: Float,
    val categoryBoost: Float = 0.0f,
    val favoriteBoost: Float = 0.0f,
    val recencyBoost: Float = 0.0f,
    val diversityPenalty: Float = 0.0f,
    val isLowConfidence: Boolean = rrfScore < 0.020f,
    val categoryName: String? = null
)

data class DocumentRerankMetadata(
    val id: Long,
    val isFavorite: Boolean,
    val modifiedAt: Long,
    val createdAt: Long,
    val categoryId: Long,
    val categoryName: String?
)

data class RagContext(
    val query: String,
    val sources: List<RagContextSource>,
    val formattedContext: String,
    val estimatedTokenCount: Int,
    val maxTokenBudget: Int
)

data class RagContextSource(
    val sourceIndex: Int,
    val chunkId: Long,
    val documentId: Long,
    val documentName: String,
    val pageNumber: Int?,
    val chunkText: String,
    val rrfScore: Float,
    val finalScore: Float,
    val isLowConfidence: Boolean,
    val isTruncated: Boolean = false,
    val estimatedTokenCount: Int = 0,
    val originalTokenCount: Int = estimatedTokenCount
)

data class CitationOccurrence(
    val sourceIndex: Int,
    val startIndex: Int,
    val endIndex: Int,
    val rawText: String
)

data class ValidatedCitation(
    val sourceIndex: Int,
    val chunkId: Long?,
    val documentId: Long,
    val documentName: String,
    val pageNumber: Int,
    val snippetText: String
)

data class CitationValidationResult(
    val cleanedAnswer: String,
    val validCitations: List<ValidatedCitation>,
    val invalidSourceIndices: List<Int>,
    val occurrences: List<CitationOccurrence> = emptyList()
)

data class RelatedDocumentMatch(
    val document: DocumentItem,
    val similarityScore: Float,
    val confidenceLabel: String
)

data class IndexingStats(
    val totalDocuments: Int,
    val totalChunks: Int,
    val indexedChunks: Int,
    val pendingChunks: Int,
    val failedDocuments: Int,
    val ftsCount: Int
)

data class DocumentHealth(
    val fileReadable: Boolean,
    val textExtracted: Boolean,
    val ocrCompleted: Boolean,
    val searchIndexed: Boolean,
    val semanticReady: Boolean,
    val totalChunks: Int,
    val indexedChunks: Int
)

data class AttentionItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val iconType: AttentionIconType,
    val actionType: AttentionActionType,
    val targetId: Long? = null
)

enum class AttentionIconType {
    WARNING,
    PENDING,
    ERROR,
    EXPIRY
}

enum class AttentionActionType {
    NAVIGATE_EXPIRING,
    NAVIGATE_SEARCH_INDEXING,
    RETRY_FAILED,
    NAVIGATE_DOCUMENT
}

