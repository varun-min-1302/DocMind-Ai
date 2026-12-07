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
import com.example.data.search.FtsQuerySanitizer
import com.example.data.retrieval.HeuristicTokenEstimator
import com.example.data.retrieval.HybridRetrievalService
import com.example.data.retrieval.HybridRetrievalServiceImpl
import com.example.data.retrieval.RagContextBuilder
import com.example.data.retrieval.RagContextBuilderImpl
import com.example.data.retrieval.WordPieceTokenEstimator
import com.example.domain.model.CategoryItem
import com.example.domain.model.DocumentItem
import com.example.domain.model.HybridSearchResult
import com.example.domain.model.LexicalChunkMatch
import com.example.domain.model.RagChunkMatch
import com.example.domain.model.DocumentHealth
import com.example.domain.model.IndexingStats
import com.example.domain.model.RagContext
import com.example.domain.model.RelatedDocumentMatch
import com.example.domain.model.RerankedSearchResult
import com.example.domain.model.SearchResult
import com.example.domain.repository.DocumentRepository
import com.example.data.embedding.EmbeddingUtils
import com.example.data.local.entity.DocumentChunkEntity
import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import com.example.data.ingestion.DocumentFileUtils
import java.io.File
import java.util.Locale


class DocumentRepositoryImpl(
    private val documentDao: DocumentDao,
    private val categoryDao: CategoryDao,
    private val database: DocMindDatabase? = null,
    private val embeddingScheduler: com.example.data.work.EmbeddingScheduler? = null,
    private val embeddingEngine: com.example.data.embedding.EmbeddingEngine? = null,
    private val hybridRetrievalService: HybridRetrievalService? = null,
    private val ragContextBuilder: RagContextBuilder? = null
) : DocumentRepository {
    constructor(
        database: DocMindDatabase,
        embeddingScheduler: com.example.data.work.EmbeddingScheduler? = null,
        embeddingEngine: com.example.data.embedding.EmbeddingEngine? = null,
        hybridRetrievalService: HybridRetrievalService? = null,
        ragContextBuilder: RagContextBuilder? = null
    ) : this(
        database.documentDao(),
        database.categoryDao(),
        database,
        embeddingScheduler,
        embeddingEngine,
        hybridRetrievalService,
        ragContextBuilder
    )
    constructor(
        database: DocMindDatabase,
        embeddingEngine: com.example.data.embedding.EmbeddingEngine?
    ) : this(
        database.documentDao(),
        database.categoryDao(),
        database,
        null,
        embeddingEngine,
        null,
        null
    )

    private val effectiveHybridRetrievalService by lazy {
        hybridRetrievalService ?: HybridRetrievalServiceImpl(
            documentDao = documentDao,
            embeddingEngine = embeddingEngine
        )
    }

    private val effectiveRagContextBuilder by lazy {
        ragContextBuilder ?: run {
            val estimator = (embeddingEngine as? com.example.data.embedding.OnnxEmbeddingEngine)?.let {
                WordPieceTokenEstimator(it.tokenizer)
            } ?: HeuristicTokenEstimator()
            RagContextBuilderImpl(tokenEstimator = estimator)
        }
    }

    override fun getAllDocuments(): Flow<List<DocumentItem>> {
        return combine(
            documentDao.getAllDocuments(),
            categoryDao.getAllCategories(),
            documentDao.getAllTagsFlow()
        ) { docs, categories, tags ->
            val catMap = categories.associateBy { it.id }
            val tagsMap = tags.groupBy({ it.documentId }, { it.tag })
            docs.map { it.toDomain(catMap[it.categoryId], tagsMap[it.id] ?: emptyList()) }
        }
    }

    override suspend fun getAllDocumentsDirect(): List<DocumentItem> {
        val tagsMap = documentDao.getAllTagsDirect().groupBy({ it.documentId }, { it.tag })
        val catMap = categoryDao.getAllCategoriesDirect().associateBy { it.id }
        return documentDao.getAllDocumentsDirect().map { doc ->
            doc.toDomain(catMap[doc.categoryId], tagsMap[doc.id] ?: emptyList())
        }
    }

    override fun getDocumentById(id: Long): Flow<DocumentItem?> {
        return combine(
            documentDao.getDocumentById(id),
            categoryDao.getAllCategories(),
            documentDao.getTagsForDocument(id)
        ) { doc, categories, tags ->
            if (doc == null) null
            else {
                val cat = categories.find { it.id == doc.categoryId }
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
            categoryDao.getAllCategories(),
            documentDao.getAllTagsFlow()
        ) { docs, categories, tags ->
            val catMap = categories.associateBy { it.id }
            val tagsMap = tags.groupBy({ it.documentId }, { it.tag })
            docs.map { it.toDomain(catMap[it.categoryId], tagsMap[it.id] ?: emptyList()) }
        }
    }

    override fun getArchivedDocuments(): Flow<List<DocumentItem>> {
        return combine(
            documentDao.getArchivedDocuments(),
            categoryDao.getAllCategories(),
            documentDao.getAllTagsFlow()
        ) { docs, categories, tags ->
            val catMap = categories.associateBy { it.id }
            val tagsMap = tags.groupBy({ it.documentId }, { it.tag })
            docs.map { it.toDomain(catMap[it.categoryId], tagsMap[it.id] ?: emptyList()) }
        }
    }

    override fun getRecentDocuments(limit: Int): Flow<List<DocumentItem>> {
        return combine(
            documentDao.getRecentDocuments(limit),
            categoryDao.getAllCategories(),
            documentDao.getAllTagsFlow()
        ) { docs, categories, tags ->
            val catMap = categories.associateBy { it.id }
            val tagsMap = tags.groupBy({ it.documentId }, { it.tag })
            docs.map { it.toDomain(catMap[it.categoryId], tagsMap[it.id] ?: emptyList()) }
        }
    }

    override fun getExpiringDocuments(): Flow<List<DocumentItem>> {
        return combine(
            documentDao.getExpiringDocuments(),
            categoryDao.getAllCategories(),
            documentDao.getAllTagsFlow()
        ) { docs, categories, tags ->
            val catMap = categories.associateBy { it.id }
            val tagsMap = tags.groupBy({ it.documentId }, { it.tag })
            docs.map { it.toDomain(catMap[it.categoryId], tagsMap[it.id] ?: emptyList()) }
        }
    }

    override fun getDocumentsByCategory(categoryId: Long): Flow<List<DocumentItem>> {
        return combine(
            documentDao.getDocumentsByCategory(categoryId),
            categoryDao.getAllCategories(),
            documentDao.getAllTagsFlow()
        ) { docs, categories, tags ->
            val catMap = categories.associateBy { it.id }
            val tagsMap = tags.groupBy({ it.documentId }, { it.tag })
            docs.map { it.toDomain(catMap[it.categoryId], tagsMap[it.id] ?: emptyList()) }
        }
    }

    override fun searchDocuments(query: String): Flow<List<SearchResult>> {
        return combine(
            documentDao.searchDocuments(query),
            categoryDao.getAllCategories(),
            documentDao.getAllTagsFlow()
        ) { docs, categories, tags ->
            val catMap = categories.associateBy { it.id }
            val tagsMap = tags.groupBy({ it.documentId }, { it.tag })
            docs.map { doc ->
                val docTags = tagsMap[doc.id] ?: emptyList()
                val item = doc.toDomain(catMap[doc.categoryId], docTags)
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
        val allCategories = categoryDao.getAllCategoriesDirect().associateBy { it.id }

        val results = mutableListOf<SearchResult>()

        for (doc in allDocs) {
            val docText = "${doc.name} ${doc.summary} ${doc.extractedText}".lowercase(Locale.getDefault())
            val tags = documentDao.getTagsForDocumentDirect(doc.id)
            val cat = allCategories[doc.categoryId]

            var tokenMatches = 0
            for (token in queryTokens) {
                if (docText.contains(token) || tags.any { it.contains(token, ignoreCase = true) }) {
                    tokenMatches++
                }
            }

            // Natural language intent matching against real user document metadata
            var intentBonus = 0f
            var reason = "Semantic relevance match"

            if (cleanQuery.contains("expir") && (doc.expiryDate != null || doc.name.contains("bill", ignoreCase = true))) {
                intentBonus += 2.0f
                reason = "Matched query intent for expiring documents"
            }
            if (cleanQuery.contains("certificate") && (cat?.normalizedName?.contains("cert") == true || doc.name.contains("cert", ignoreCase = true))) {
                intentBonus += 2.0f
                reason = "Matched query intent for credential/certificate"
            }
            if (cleanQuery.contains("course") || cleanQuery.contains("college") || cleanQuery.contains("university")) {
                if (cat?.normalizedName?.contains("edu") == true || doc.name.contains("student", ignoreCase = true)) {
                    intentBonus += 2.0f
                    reason = "Matched education & academic course intent"
                }
            }
            if (cleanQuery.contains("work") || cleanQuery.contains("career") || cleanQuery.contains("job") || cleanQuery.contains("cv") || cleanQuery.contains("resume")) {
                if (cat?.normalizedName?.contains("work") == true || cat?.normalizedName?.contains("career") == true || doc.name.contains("resume", ignoreCase = true)) {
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
                (query.contains("rent", ignoreCase = true) || query.contains("lease", ignoreCase = true) || query.contains("contract", ignoreCase = true)) &&
                        (doc.name.contains("lease", ignoreCase = true) || doc.name.contains("contract", ignoreCase = true) || doc.name.contains("agreement", ignoreCase = true)) -> 2.5f
                (query.contains("bill", ignoreCase = true) || query.contains("invoice", ignoreCase = true) || query.contains("utility", ignoreCase = true)) &&
                        (doc.name.contains("bill", ignoreCase = true) || doc.name.contains("invoice", ignoreCase = true)) -> 2.5f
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

    override suspend fun searchChunksLexical(query: String): List<LexicalChunkMatch> {
        val sanitized = FtsQuerySanitizer.sanitize(query) ?: return emptyList()
        val rawMatches = documentDao.searchChunksFts(sanitized)
        if (rawMatches.isEmpty()) return emptyList()

        val queryTokens = query.lowercase(Locale.getDefault())
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.isNotBlank() }
        val cleanQuery = query.trim().lowercase(Locale.getDefault())

        return rawMatches.map { match ->
            val chunkLower = match.chunkText.lowercase(Locale.getDefault())
            var tokenMatches = 0
            for (token in queryTokens) {
                if (chunkLower.contains(token)) tokenMatches++
            }
            val isPhraseMatch = queryTokens.size > 1 && chunkLower.contains(cleanQuery)
            val score = (tokenMatches.toFloat() / queryTokens.size.coerceAtLeast(1).toFloat() * 2.0f) +
                    (if (isPhraseMatch) 3.0f else 0.0f)
            match.copy(score = score)
        }.sortedByDescending { it.score }
    }

    override suspend fun searchHybrid(query: String, limit: Int): List<HybridSearchResult> {
        return effectiveHybridRetrievalService.search(query, limit)
    }

    override suspend fun searchReranked(query: String, limit: Int): List<RerankedSearchResult> {
        return effectiveHybridRetrievalService.searchReranked(query, limit)
    }

    override suspend fun buildRagContext(query: String, maxTokenBudget: Int): RagContext {
        val reranked = searchReranked(query, limit = RagContextBuilder.DEFAULT_MAX_SOURCES)
        return effectiveRagContextBuilder.buildContext(query, reranked, maxTokenBudget)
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
        pageTexts: List<String>,
        contentHash: String?
    ): Long {
        val insertBlock: suspend () -> Long = {
            val targetCategoryId = resolveCategoryId(categoryId)
            val pages = if (pageTexts.isNotEmpty()) pageTexts else listOf(extractedText)
            val now = System.currentTimeMillis()
            val doc = DocumentEntity(
                name = name,
                mimeType = mimeType,
                fileUri = fileUri,
                categoryId = targetCategoryId,
                createdAt = now,
                modifiedAt = now,
                size = fileSize.coerceAtLeast(0L),
                pageCount = pages.size.coerceAtLeast(1),
                summary = summary,
                extractedText = extractedText,
                isFavorite = false,
                isArchived = false,
                contentHash = contentHash,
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
            val engine = embeddingEngine
            val embeddedChunks = if (engine != null) {
                chunks.map { chunk ->
                    val emb = runCatching { engine.generateEmbedding(chunk.chunkText) }.getOrNull()
                    if (emb != null) {
                        chunk.copy(
                            tokenCount = emb.tokenCount,
                            embeddingData = emb.blob,
                            embeddingModel = emb.modelName,
                            embeddingVersion = emb.modelVersion,
                            contentHash = emb.contentHash,
                            createdAt = now,
                            updatedAt = now
                        )
                    } else {
                        chunk
                    }
                }
            } else {
                chunks
            }
            if (embeddedChunks.isNotEmpty()) documentDao.insertChunks(embeddedChunks)
            embeddingScheduler?.scheduleDocumentIndexing(docId)
            docId
        }

        return if (database != null) {
            database.withTransaction { insertBlock() }
        } else {
            insertBlock()
        }
    }

    private suspend fun resolveCategoryId(requestedId: Long): Long {
        if (requestedId > 0) {
            val existing = categoryDao.getCategoryById(requestedId)
                ?: throw IllegalArgumentException("The selected category (ID: $requestedId) does not exist or was deleted.")
            return existing.id
        }
        // If targetCategoryId was not supplied (requestedId <= 0), use the intentional default-category behavior:
        val allCategories = categoryDao.getAllCategoriesDirect()
        if (allCategories.isNotEmpty()) {
            return allCategories.first().id
        }
        // When database has no categories (e.g. fresh install), create a default "General" category
        // on-demand to satisfy SQLite foreign key constraint on documents(categoryId).
        return categoryDao.insertCategory(
            CategoryEntity(
                name = "General",
                iconName = "folder",
                colorHex = "#616161",
                normalizedName = "general"
            )
        )
    }

    override suspend fun updateDocumentCategory(documentId: Long, newCategoryId: Long) {
        val category = categoryDao.getCategoryById(newCategoryId)
            ?: throw IllegalArgumentException("Cannot move document: target category (ID: $newCategoryId) does not exist.")
        documentDao.updateDocumentCategory(documentId, category.id)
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
            isArchived = document.isArchived,
            contentHash = document.contentHash,
            issueDate = document.issueDate,
            expiryDate = document.expiryDate,
            processingStatus = document.processingStatus
        )
        documentDao.updateDocument(entity)
    }

    override suspend fun deleteDocument(id: Long) {
        val doc = documentDao.getDocumentByIdDirect(id)
        val deleteBlock: suspend () -> Unit = {
            documentDao.deleteTagsForDocument(id)
            documentDao.deleteChunksForDocument(id)
            documentDao.deleteDocumentById(id)
        }
        if (database != null) {
            database.withTransaction { deleteBlock() }
        } else {
            deleteBlock()
        }

        if (doc != null) {
            runCatching {
                val uri = Uri.parse(doc.fileUri)
                if (uri.scheme == "file") {
                    val file = uri.path?.let { File(it) }
                    if (file != null && file.exists()) {
                        file.delete()
                    }
                }
            }
        }
    }

    override suspend fun toggleFavorite(id: Long, isFavorite: Boolean) {
        documentDao.updateFavorite(id, isFavorite)
    }

    override suspend fun archiveDocument(id: Long) {
        documentDao.updateArchived(id, true)
    }

    override suspend fun restoreDocument(id: Long) {
        documentDao.updateArchived(id, false)
    }

    override suspend fun renameDocument(documentId: Long, newName: String): Result<Unit> = runCatching {
        val cleanName = newName.trim()
        if (cleanName.isBlank()) {
            throw IllegalArgumentException("Document name cannot be empty.")
        }
        val doc = documentDao.getDocumentByIdDirect(documentId)
            ?: throw IllegalArgumentException("Document with ID $documentId does not exist.")

        val originalExt = doc.name.substringAfterLast('.', "").ifBlank {
            doc.fileUri.substringAfterLast('.', "")
        }
        val sanitizedName = DocumentFileUtils.sanitizeDisplayName(cleanName, originalExt)

        var newFileUri = doc.fileUri
        val uri = Uri.parse(doc.fileUri)
        if (uri.scheme == "file") {
            val oldFile = uri.path?.let { File(it) }
            if (oldFile != null && oldFile.exists()) {
                val parentDir = oldFile.parentFile
                if (parentDir != null) {
                    val safeStorageName = DocumentFileUtils.sanitizeStorageFileName(sanitizedName, originalExt)
                    val targetFile = File(parentDir, "${System.currentTimeMillis()}_$safeStorageName")
                    if (oldFile.renameTo(targetFile)) {
                        newFileUri = Uri.fromFile(targetFile).toString()
                    }
                }
            }
        }

        documentDao.updateDocumentName(
            id = documentId,
            newName = sanitizedName,
            newFileUri = newFileUri
        )
    }

    override suspend fun copyDocument(documentId: Long, newName: String?): Result<Long> = runCatching {
        val original = documentDao.getDocumentByIdDirect(documentId)
            ?: throw IllegalArgumentException("Document with ID $documentId does not exist.")

        val originalExt = original.name.substringAfterLast('.', "").ifBlank {
            original.fileUri.substringAfterLast('.', "")
        }
        val baseName = if (!newName.isNullOrBlank()) {
            DocumentFileUtils.sanitizeDisplayName(newName.trim(), originalExt)
        } else {
            val nameWithoutExt = original.name.substringBeforeLast('.')
            if (originalExt.isNotBlank()) "Copy of $nameWithoutExt.$originalExt" else "Copy of ${original.name}"
        }

        var copiedFileUri = original.fileUri
        val uri = Uri.parse(original.fileUri)
        if (uri.scheme == "file") {
            val srcFile = uri.path?.let { File(it) }
            if (srcFile != null && srcFile.exists()) {
                val destDir = srcFile.parentFile ?: File(srcFile.path).parentFile
                val destFile = File(destDir, "copy_${System.currentTimeMillis()}_${srcFile.name}")
                srcFile.copyTo(destFile, overwrite = true)
                copiedFileUri = Uri.fromFile(destFile).toString()
            }
        }

        val originalTags = documentDao.getTagsForDocumentDirect(documentId)
        val originalChunks = documentDao.getChunksForDocument(documentId)

        val copyBlock: suspend () -> Long = {
            val now = System.currentTimeMillis()
            val newDoc = original.copy(
                id = 0L,
                name = baseName,
                fileUri = copiedFileUri,
                createdAt = now,
                modifiedAt = now,
                isFavorite = false,
                isArchived = false
            )
            val newDocId = documentDao.insertDocument(newDoc)

            originalTags.forEach { tag ->
                documentDao.insertTag(DocumentTagEntity(documentId = newDocId, tag = tag))
            }

            val newChunks = originalChunks.map { chunk ->
                chunk.copy(
                    id = 0L,
                    documentId = newDocId,
                    createdAt = now,
                    updatedAt = now
                )
            }
            if (newChunks.isNotEmpty()) {
                documentDao.insertChunks(newChunks)
            }
            embeddingScheduler?.scheduleDocumentIndexing(newDocId)
            newDocId
        }

        if (database != null) {
            database.withTransaction { copyBlock() }
        } else {
            copyBlock()
        }
    }

    override suspend fun findDocumentByContentHash(hash: String): DocumentItem? {
        if (hash.isBlank()) return null
        val entity = documentDao.findDocumentByContentHash(hash) ?: return null
        val cat = categoryDao.getCategoryById(entity.categoryId)
        val tags = documentDao.getTagsForDocumentDirect(entity.id)
        return entity.toDomain(cat, tags)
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

    override fun getCategoryDocumentCounts(): Flow<Map<Long, Int>> {
        return documentDao.getCategoryDocCounts().map { list ->
            list.associate { it.categoryId to it.docCount }
        }
    }

    override suspend fun renameCategory(id: Long, newName: String) {
        val cleanName = newName.trim()
        require(cleanName.isNotBlank()) { "Category name cannot be blank." }
        val normalizedName = cleanName.lowercase(Locale.ROOT)
        try {
            categoryDao.updateCategoryName(id, cleanName, normalizedName)
        } catch (e: SQLiteConstraintException) {
            throw IllegalArgumentException("A category named \"$cleanName\" already exists.", e)
        }
    }

    override suspend fun deleteCategory(id: Long) {
        val remaining = categoryDao.getAllCategoriesDirect().filter { it.id != id }
        val fallbackCategory = remaining.firstOrNull() ?: run {
            val newId = categoryDao.insertCategory(
                CategoryEntity(
                    name = "General",
                    iconName = "folder",
                    colorHex = "#616161",
                    normalizedName = "general"
                )
            )
            categoryDao.getCategoryById(newId)!!
        }
        documentDao.reassignCategory(oldCategoryId = id, newCategoryId = fallbackCategory.id)
        categoryDao.deleteCategory(id)
    }

    override suspend fun rebuildSearchIndex() {
        val allDocs = documentDao.getAllDocumentsDirect()
        val now = System.currentTimeMillis()
        val engine = embeddingEngine

        for (doc in allDocs) {
            val pages = if (doc.pageCount > 1) {
                doc.extractedText.split("\n\n").filter { it.isNotBlank() }.ifEmpty { listOf(doc.extractedText) }
            } else {
                listOf(doc.extractedText)
            }
            val chunks = PageAwareChunker.chunk(
                documentId = doc.id,
                pageTexts = pages.mapIndexed { index, text ->
                    PageText(pageNumber = index + 1, text = text)
                }
            )
            val embeddedChunks = if (engine != null) {
                chunks.map { chunk ->
                    val emb = runCatching { engine.generateEmbedding(chunk.chunkText) }.getOrNull()
                    if (emb != null) {
                        chunk.copy(
                            tokenCount = emb.tokenCount,
                            embeddingData = emb.blob,
                            embeddingModel = emb.modelName,
                            embeddingVersion = emb.modelVersion,
                            contentHash = emb.contentHash,
                            createdAt = now,
                            updatedAt = now
                        )
                    } else chunk
                }
            } else chunks

            documentDao.deleteChunksForDocument(doc.id)
            if (embeddedChunks.isNotEmpty()) {
                documentDao.insertChunks(embeddedChunks)
            }
        }
        embeddingScheduler?.scheduleAllPendingIndexing()
    }

    override suspend fun reindexDocument(documentId: Long) {
        val doc = documentDao.getDocumentByIdDirect(documentId) ?: return
        val now = System.currentTimeMillis()
        val engine = embeddingEngine

        val pages = if (doc.pageCount > 1) {
            doc.extractedText.split("\n\n").filter { it.isNotBlank() }.ifEmpty { listOf(doc.extractedText) }
        } else {
            listOf(doc.extractedText)
        }
        val chunks = PageAwareChunker.chunk(
            documentId = doc.id,
            pageTexts = pages.mapIndexed { index, text ->
                PageText(pageNumber = index + 1, text = text)
            }
        )
        val embeddedChunks = if (engine != null) {
            chunks.map { chunk ->
                val emb = runCatching { engine.generateEmbedding(chunk.chunkText) }.getOrNull()
                if (emb != null) {
                    chunk.copy(
                        tokenCount = emb.tokenCount,
                        embeddingData = emb.blob,
                        embeddingModel = emb.modelName,
                        embeddingVersion = emb.modelVersion,
                        contentHash = emb.contentHash,
                        createdAt = now,
                        updatedAt = now
                    )
                } else chunk
            }
        } else chunks

        documentDao.deleteChunksForDocument(doc.id)
        if (embeddedChunks.isNotEmpty()) {
            documentDao.insertChunks(embeddedChunks)
        }
        embeddingScheduler?.scheduleDocumentIndexing(doc.id)
    }

    override suspend fun getRelatedDocuments(documentId: Long, topK: Int): List<RelatedDocumentMatch> {
        val allEmbeddedChunks = documentDao.getStoredEmbeddingChunks()
        val targetChunks = allEmbeddedChunks.filter { it.documentId == documentId }
        if (targetChunks.isEmpty()) return emptyList()

        val otherChunks = allEmbeddedChunks.filter { it.documentId != documentId }
        if (otherChunks.isEmpty()) return emptyList()

        val targetVectors = targetChunks.mapNotNull { chunk ->
            chunk.embeddingData?.let { runCatching { EmbeddingUtils.blobToVector(it) }.getOrNull() }
        }
        if (targetVectors.isEmpty()) return emptyList()

        val otherChunksByDoc = otherChunks.groupBy { it.documentId }
        val allCategories = categoryDao.getAllCategoriesDirect().associateBy { it.id }
        val allDocs = documentDao.getAllDocumentsDirect().associateBy { it.id }
        val allTags = documentDao.getAllTagsDirect().groupBy({ it.documentId }, { it.tag })

        val scoredDocuments = mutableListOf<RelatedDocumentMatch>()

        for ((otherDocId, chunks) in otherChunksByDoc) {
            val docEntity = allDocs[otherDocId] ?: continue
            val docItem = docEntity.toDomain(allCategories[docEntity.categoryId], allTags[otherDocId] ?: emptyList())

            var maxSim = 0f
            for (chunk in chunks) {
                val chunkBytes = chunk.embeddingData ?: continue
                val chunkVector = runCatching { EmbeddingUtils.blobToVector(chunkBytes) }.getOrNull() ?: continue
                for (targetVector in targetVectors) {
                    val sim = EmbeddingUtils.cosineSimilarity(targetVector, chunkVector)
                    if (sim > maxSim) maxSim = sim
                }
            }

            if (maxSim >= 0.50f) {
                val label = when {
                    maxSim >= 0.85f -> "Very similar"
                    maxSim >= 0.70f -> "Related"
                    else -> "Possibly related"
                }
                scoredDocuments.add(
                    RelatedDocumentMatch(
                        document = docItem,
                        similarityScore = maxSim,
                        confidenceLabel = label
                    )
                )
            }
        }

        return scoredDocuments.sortedByDescending { it.similarityScore }.take(topK)
    }

    override suspend fun getIndexingStats(): IndexingStats {
        val totalDocs = documentDao.getDocumentCount()
        val totalChunks = documentDao.getTotalChunkCount()
        val indexedChunks = documentDao.getIndexedChunkCount()
        val pendingChunks = documentDao.getPendingChunkCount()
        val failedDocs = documentDao.getFailedDocumentCount()
        val ftsCount = documentDao.getFtsChunkCount()
        return IndexingStats(
            totalDocuments = totalDocs,
            totalChunks = totalChunks,
            indexedChunks = indexedChunks,
            pendingChunks = pendingChunks,
            failedDocuments = failedDocs,
            ftsCount = ftsCount
        )
    }

    override suspend fun getDocumentHealth(documentId: Long): DocumentHealth {
        val doc = documentDao.getDocumentByIdDirect(documentId)
        val fileReadable = if (doc != null) {
            val uri = Uri.parse(doc.fileUri)
            if (uri.scheme == "file") {
                val file = uri.path?.let { File(it) }
                file != null && file.exists() && file.canRead()
            } else true
        } else false

        val textExtracted = doc?.extractedText?.isNotBlank() == true
        val ocrCompleted = doc?.processingStatus == "COMPLETED"
        val chunks = if (doc != null) documentDao.getChunksForDocument(doc.id) else emptyList()
        val searchIndexed = chunks.isNotEmpty()
        val indexedChunks = chunks.count { it.embeddingData != null }
        val semanticReady = chunks.isNotEmpty() && indexedChunks == chunks.size

        return DocumentHealth(
            fileReadable = fileReadable,
            textExtracted = textExtracted,
            ocrCompleted = ocrCompleted,
            searchIndexed = searchIndexed,
            semanticReady = semanticReady,
            totalChunks = chunks.size,
            indexedChunks = indexedChunks
        )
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
            isArchived = isArchived,
            contentHash = contentHash,
            issueDate = issueDate,
            expiryDate = expiryDate,
            processingStatus = processingStatus,
            tags = tags
        )
    }
}
