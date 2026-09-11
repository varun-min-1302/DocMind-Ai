package com.example.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.example.data.local.dao.CategoryDao
import com.example.data.local.dao.DocumentDao
import com.example.data.ingestion.PageAwareChunker
import com.example.data.ingestion.PageText
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DocumentEntity
import com.example.data.local.entity.DocumentTagEntity
import com.example.domain.model.CategoryItem
import com.example.domain.model.DocumentItem
import com.example.domain.model.RagChunkMatch
import com.example.domain.model.SearchResult
import com.example.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.Locale

class DocumentRepositoryImpl(
    private val documentDao: DocumentDao,
    private val categoryDao: CategoryDao,
    private val database: DocMindDatabase? = null
) : DocumentRepository {
    constructor(database: DocMindDatabase) : this(
        database.documentDao(),
        database.categoryDao(),
        database
    )

    override fun getAllDocuments(): Flow<List<DocumentItem>> {
        return combine(
            documentDao.getAllDocuments(),
            categoryDao.getAllCategories(),
            documentDao.getAllDistinctTags()
        ) { docs, categories, _ ->
            val catMap = categories.associateBy { it.id }
            docs.map { it.toDomain(catMap[it.categoryId], documentDao.getTagsForDocumentDirect(it.id)) }
        }
    }

    override suspend fun getAllDocumentsDirect(): List<DocumentItem> {
        return documentDao.getAllDocumentsDirect().map { doc ->
            val cat = categoryDao.getCategoryById(doc.categoryId)
            val tags = documentDao.getTagsForDocumentDirect(doc.id)
            doc.toDomain(cat, tags)
        }
    }

    override fun getDocumentById(id: Long): Flow<DocumentItem?> {
        return combine(
            documentDao.getDocumentById(id),
            categoryDao.getAllCategories()
        ) { doc, categories ->
            if (doc == null) null
            else {
                val cat = categories.find { it.id == doc.categoryId }
                val tags = documentDao.getTagsForDocumentDirect(doc.id)
                doc.toDomain(cat, tags)
            }
        }
    }

    override suspend fun getDocumentByIdDirect(id: Long): DocumentItem? {
        val doc = documentDao.getDocumentByIdDirect(id) ?: return null
        val cat = categoryDao.getCategoryById(doc.categoryId)
        val tags = documentDao.getTagsForDocumentDirect(doc.id)
        return doc.toDomain(cat, tags)
    }

    override fun getFavoriteDocuments(): Flow<List<DocumentItem>> {
        return combine(
            documentDao.getFavoriteDocuments(),
            categoryDao.getAllCategories()
        ) { docs, categories ->
            val catMap = categories.associateBy { it.id }
            docs.map { it.toDomain(catMap[it.categoryId], documentDao.getTagsForDocumentDirect(it.id)) }
        }
    }

    override fun getRecentDocuments(limit: Int): Flow<List<DocumentItem>> {
        return combine(
            documentDao.getRecentDocuments(limit),
            categoryDao.getAllCategories()
        ) { docs, categories ->
            val catMap = categories.associateBy { it.id }
            docs.map { it.toDomain(catMap[it.categoryId], documentDao.getTagsForDocumentDirect(it.id)) }
        }
    }

    override fun getExpiringDocuments(): Flow<List<DocumentItem>> {
        return combine(
            documentDao.getExpiringDocuments(),
            categoryDao.getAllCategories()
        ) { docs, categories ->
            val catMap = categories.associateBy { it.id }
            docs.map { it.toDomain(catMap[it.categoryId], documentDao.getTagsForDocumentDirect(it.id)) }
        }
    }

    override fun getDocumentsByCategory(categoryId: Long): Flow<List<DocumentItem>> {
        return combine(
            documentDao.getDocumentsByCategory(categoryId),
            categoryDao.getAllCategories()
        ) { docs, categories ->
            val catMap = categories.associateBy { it.id }
            docs.map { it.toDomain(catMap[it.categoryId], documentDao.getTagsForDocumentDirect(it.id)) }
        }
    }

    override fun searchDocuments(query: String): Flow<List<SearchResult>> {
        return combine(
            documentDao.searchDocuments(query),
            categoryDao.getAllCategories()
        ) { docs, categories ->
            val catMap = categories.associateBy { it.id }
            docs.map { doc ->
                val tags = documentDao.getTagsForDocumentDirect(doc.id)
                val item = doc.toDomain(catMap[doc.categoryId], tags)
                val snippet = extractSnippet(doc.extractedText, query)
                SearchResult(
                    document = item,
                    matchingSnippet = snippet,
                    matchReason = "Keyword match in document content",
                    score = 1.0f
                )
            }
        }
    }

    override suspend fun performSemanticSearch(query: String): List<SearchResult> {
        val cleanQuery = query.lowercase(Locale.getDefault()).trim()
        val queryTokens = cleanQuery.split(Regex("[^a-zA-Z0-9]+")).filter { it.length > 2 }
        if (queryTokens.isEmpty()) return emptyList()

        val allDocs = documentDao.getAllDocumentsDirect()
        val allCategories = categoryDao.getCategoryById(1)?.let { listOf(it) } ?: emptyList() // or map
        val catList = mutableMapOf<Long, CategoryEntity>()

        val results = mutableListOf<SearchResult>()

        for (doc in allDocs) {
            val docText = "${doc.name} ${doc.summary} ${doc.extractedText}".lowercase(Locale.getDefault())
            val tags = documentDao.getTagsForDocumentDirect(doc.id)
            val cat = categoryDao.getCategoryById(doc.categoryId)
            if (cat != null) catList[cat.id] = cat

            var tokenMatches = 0
            for (token in queryTokens) {
                if (docText.contains(token) || tags.any { it.contains(token, ignoreCase = true) }) {
                    tokenMatches++
                }
            }

            // Natural language intent matching: e.g. "internship certificate", "documents expiring", "python course"
            var intentBonus = 0f
            var reason = "Semantic relevance match"

            if (cleanQuery.contains("expir") && (doc.expiryDate != null || doc.name.contains("bill", ignoreCase = true))) {
                intentBonus += 2.0f
                reason = "Matched query intent for expiring documents"
            }
            if (cleanQuery.contains("certificate") && (doc.categoryId == 4L || doc.name.contains("cert", ignoreCase = true))) {
                intentBonus += 2.0f
                reason = "Matched query intent for credential/certificate"
            }
            if (cleanQuery.contains("course") || cleanQuery.contains("college") || cleanQuery.contains("university")) {
                if (doc.categoryId == 1L || doc.name.contains("student", ignoreCase = true)) {
                    intentBonus += 2.0f
                    reason = "Matched education & academic course intent"
                }
            }
            if (cleanQuery.contains("work") || cleanQuery.contains("career") || cleanQuery.contains("job") || cleanQuery.contains("cv") || cleanQuery.contains("resume")) {
                if (doc.categoryId == 2L || doc.name.contains("resume", ignoreCase = true)) {
                    intentBonus += 2.0f
                    reason = "Matched career and employment history intent"
                }
            }

            val score = (tokenMatches.toFloat() / queryTokens.size.toFloat()) + intentBonus
            if (score > 0.3f) {
                val snippet = extractSnippet(doc.extractedText.ifBlank { doc.summary }, queryTokens.firstOrNull() ?: cleanQuery)
                results.add(
                    SearchResult(
                        document = doc.toDomain(cat, tags),
                        matchingSnippet = snippet,
                        matchReason = reason,
                        score = score
                    )
                )
            }
        }

        return results.sortedByDescending { it.score }
    }

    override suspend fun findRelevantChunks(query: String, topK: Int): List<RagChunkMatch> {
        val queryTokens = query.lowercase(Locale.getDefault()).split(Regex("[^a-zA-Z0-9]+")).filter { it.length > 2 }
        val allChunks = documentDao.getAllChunks()
        val allDocs = documentDao.getAllDocumentsDirect().associateBy { it.id }

        val scored = allChunks.mapNotNull { chunk ->
            val doc = allDocs[chunk.documentId] ?: return@mapNotNull null
            val chunkLower = chunk.chunkText.lowercase(Locale.getDefault())
            var matchCount = 0
            for (token in queryTokens) {
                if (chunkLower.contains(token)) matchCount++
            }

            // Natural language semantic boost:
            val intentBoost = when {
                (query.contains("certificate", ignoreCase = true) || query.contains("credential", ignoreCase = true)) &&
                        doc.name.contains("cert", ignoreCase = true) -> 2.5f
                (query.contains("resume", ignoreCase = true) || query.contains("skill", ignoreCase = true)) &&
                        doc.name.contains("resume", ignoreCase = true) -> 2.5f
                (query.contains("rent", ignoreCase = true) || query.contains("lease", ignoreCase = true)) &&
                        doc.name.contains("lease", ignoreCase = true) -> 2.5f
                (query.contains("bill", ignoreCase = true) || query.contains("electric", ignoreCase = true)) &&
                        doc.name.contains("bill", ignoreCase = true) -> 2.5f
                else -> 0.0f
            }

            val score = matchCount.toFloat() + intentBoost
            if (score > 0) {
                RagChunkMatch(
                    documentId = doc.id,
                    documentTitle = doc.name,
                    pageNumber = chunk.pageNumber,
                    chunkText = chunk.chunkText,
                    score = score
                )
            } else null
        }

        return scored.sortedByDescending { it.score }.take(topK)
    }

    override suspend fun insertDocument(
        name: String,
        mimeType: String,
        fileUri: String,
        categoryId: Long,
        extractedText: String,
        summary: String,
        tags: List<String>,
        issueDate: Long?,
        expiryDate: Long?,
        fileSize: Long,
        pageTexts: List<String>
    ): Long {
        val insertBlock: suspend () -> Long = {
            val pages = if (pageTexts.isNotEmpty()) pageTexts else listOf(extractedText)
            val now = System.currentTimeMillis()
            val doc = DocumentEntity(
                name = name,
                mimeType = mimeType,
                fileUri = fileUri,
                categoryId = categoryId,
                createdAt = now,
                modifiedAt = now,
                size = fileSize.coerceAtLeast(0L),
                pageCount = pages.size.coerceAtLeast(1),
                summary = summary,
                extractedText = extractedText,
                isFavorite = false,
                issueDate = issueDate,
                expiryDate = expiryDate,
                processingStatus = "COMPLETED"
            )
            val docId = documentDao.insertDocument(doc)

            tags.map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.getDefault()) }
                .forEach { tag ->
                    documentDao.insertTag(DocumentTagEntity(documentId = docId, tag = tag))
                }

            val chunks = PageAwareChunker.chunk(
                documentId = docId,
                pageTexts = pages.mapIndexed { index, text ->
                    PageText(pageNumber = index + 1, text = text)
                }
            )
            if (chunks.isNotEmpty()) documentDao.insertChunks(chunks)
            docId
        }

        return if (database != null) {
            database.withTransaction { insertBlock() }
        } else {
            insertBlock()
        }
    }

    override suspend fun updateDocument(document: DocumentItem) {
        val entity = DocumentEntity(
            id = document.id,
            name = document.name,
            mimeType = document.mimeType,
            fileUri = document.fileUri,
            categoryId = document.categoryId,
            createdAt = document.createdAt,
            modifiedAt = System.currentTimeMillis(),
            size = document.size,
            pageCount = document.pageCount,
            summary = document.summary,
            extractedText = document.extractedText,
            isFavorite = document.isFavorite,
            issueDate = document.issueDate,
            expiryDate = document.expiryDate,
            processingStatus = document.processingStatus
        )
        documentDao.updateDocument(entity)
    }

    override suspend fun deleteDocument(id: Long) {
        documentDao.deleteDocumentById(id)
    }

    override suspend fun toggleFavorite(id: Long, isFavorite: Boolean) {
        documentDao.updateFavorite(id, isFavorite)
    }

    override fun getAllCategories(): Flow<List<CategoryItem>> {
        return combine(
            categoryDao.getAllCategories(),
            documentDao.getAllDocuments()
        ) { categories, docs ->
            val counts = docs.groupingBy { it.categoryId }.eachCount()
            categories.map { cat ->
                CategoryItem(
                    id = cat.id,
                    name = cat.name,
                    iconName = cat.iconName,
                    colorHex = cat.colorHex,
                    documentCount = counts[cat.id] ?: 0
                )
            }
        }
    }

    override suspend fun createCategory(name: String, iconName: String, colorHex: String): Long {
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Category name cannot be empty." }
        val normalizedName = cleanName.lowercase(Locale.ROOT)
        val existing = categoryDao.getCategoryByNormalizedName(normalizedName)
        require(existing == null) { "A category named \"$cleanName\" already exists." }
        return try {
            categoryDao.insertCategory(
                CategoryEntity(
                    name = cleanName,
                    iconName = iconName,
                    colorHex = colorHex,
                    normalizedName = normalizedName
                )
            )
        } catch (e: SQLiteConstraintException) {
            throw IllegalArgumentException("A category named \"$cleanName\" already exists.", e)
        }
    }

    override suspend fun deleteCategory(id: Long) {
        categoryDao.deleteCategory(id)
    }

    override fun getAllTags(): Flow<List<String>> {
        return documentDao.getAllDistinctTags()
    }

    override suspend fun updateDocumentTags(documentId: Long, tags: List<String>) {
        documentDao.deleteTagsForDocument(documentId)
        for (tag in tags) {
            documentDao.insertTag(DocumentTagEntity(documentId = documentId, tag = tag))
        }
    }

    private fun extractSnippet(text: String, query: String): String {
        if (text.isBlank()) return "Document archived in vault."
        val lowerText = text.lowercase(Locale.getDefault())
        val lowerQuery = query.lowercase(Locale.getDefault())
        val index = lowerText.indexOf(lowerQuery)
        return if (index >= 0) {
            val start = (index - 40).coerceAtLeast(0)
            val end = (index + query.length + 60).coerceAtMost(text.length)
            val prefix = if (start > 0) "..." else ""
            val suffix = if (end < text.length) "..." else ""
            prefix + text.substring(start, end).replace("\n", " ") + suffix
        } else {
            text.take(120).replace("\n", " ") + "..."
        }
    }

    private fun DocumentEntity.toDomain(category: CategoryEntity?, tags: List<String>): DocumentItem {
        return DocumentItem(
            id = id,
            name = name,
            mimeType = mimeType,
            fileUri = fileUri,
            categoryId = categoryId,
            categoryName = category?.name ?: "Other",
            categoryColor = category?.colorHex ?: "#1B6EF3",
            createdAt = createdAt,
            modifiedAt = modifiedAt,
            size = size,
            pageCount = pageCount,
            summary = summary,
            extractedText = extractedText,
            isFavorite = isFavorite,
            issueDate = issueDate,
            expiryDate = expiryDate,
            processingStatus = processingStatus,
            tags = tags
        )
    }
}
