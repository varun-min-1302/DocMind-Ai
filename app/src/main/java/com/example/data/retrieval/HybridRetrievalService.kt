package com.example.data.retrieval

import com.example.data.embedding.EmbeddingEngine
import com.example.data.embedding.EmbeddingUtils
import com.example.data.local.dao.DocumentDao
import com.example.data.local.database.DocMindDatabase
import com.example.data.search.FtsQuerySanitizer
import com.example.domain.model.HybridSearchResult
import com.example.domain.model.RerankedSearchResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Service orchestrating hybrid retrieval across lexical and semantic channels,
 * with optional post-retrieval heuristic reranking.
 */
interface HybridRetrievalService {
    /**
     * Executes hybrid retrieval for [query], returning up to [limit] fused results.
     */
    suspend fun search(
        query: String,
        limit: Int = ReciprocalRankFusion.DEFAULT_RRF_TOP_K
    ): List<HybridSearchResult>

    /**
     * Executes the complete Phase 3F pipeline:
     * Query Preprocessing -> Hybrid Retrieval (Top 20) -> Heuristic Reranking -> Top [limit] (default 5).
     */
    suspend fun searchReranked(
        query: String,
        limit: Int = HeuristicReranker.DEFAULT_TOP_K
    ): List<RerankedSearchResult>
}

/**
 * Default implementation of [HybridRetrievalService].
 *
 * Runs lexical search (Room FTS4) and semantic search (Float32 cosine similarity)
 * in parallel over [dispatcher], bounding each to top 50 candidates, fuses
 * them with Reciprocal Rank Fusion (k=60) producing the top 20 candidates,
 * and optionally reranks them via [HeuristicReranker].
 */
class HybridRetrievalServiceImpl(
    private val documentDao: DocumentDao,
    private val embeddingEngine: EmbeddingEngine? = null,
    private val rrf: ReciprocalRankFusion = ReciprocalRankFusion(),
    private val reranker: HeuristicReranker = HeuristicRerankerImpl(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : HybridRetrievalService {

    constructor(
        database: DocMindDatabase,
        embeddingEngine: EmbeddingEngine? = null,
        rrf: ReciprocalRankFusion = ReciprocalRankFusion(),
        reranker: HeuristicReranker = HeuristicRerankerImpl(),
        dispatcher: CoroutineDispatcher = Dispatchers.Default
    ) : this(
        documentDao = database.documentDao(),
        embeddingEngine = embeddingEngine,
        rrf = rrf,
        reranker = reranker,
        dispatcher = dispatcher
    )

    override suspend fun search(
        query: String,
        limit: Int
    ): List<HybridSearchResult> {
        val preprocessed = QueryPreprocessor.process(query)
        if (preprocessed.isBlank) {
            return emptyList()
        }
        val cleanQuery = preprocessed.normalizedQuery

        return withContext(dispatcher) {
            coroutineScope {
                val lexicalDeferred = async { retrieveLexical(cleanQuery) }
                val semanticDeferred = async { retrieveSemantic(cleanQuery) }

                val lexicalCandidates = lexicalDeferred.await()
                val semanticCandidates = semanticDeferred.await()

                rrf.fuse(lexicalCandidates, semanticCandidates, limit)
            }
        }
    }

    override suspend fun searchReranked(
        query: String,
        limit: Int
    ): List<RerankedSearchResult> {
        val preprocessed = QueryPreprocessor.process(query)
        if (preprocessed.isBlank) {
            return emptyList()
        }

        // 1. Retrieve top 20 candidates via Phase 3E hybrid search
        val candidates = search(preprocessed.normalizedQuery, limit = ReciprocalRankFusion.DEFAULT_RRF_TOP_K)
        if (candidates.isEmpty()) {
            return emptyList()
        }

        // 2. Batch fetch document metadata for candidates in a single query
        val docIds = candidates.map { it.documentId }.distinct()
        val metadataList = runCatching { documentDao.getRerankMetadataForDocuments(docIds) }.getOrDefault(emptyList())
        val metadataMap = metadataList.associateBy { it.id }

        // 3. Post-retrieval heuristic reranking
        return withContext(dispatcher) {
            reranker.rerank(
                query = preprocessed.normalizedQuery,
                candidates = candidates,
                metadataMap = metadataMap,
                limit = limit
            )
        }
    }

    private suspend fun retrieveLexical(query: String): List<RankedCandidate> {
        val sanitized = FtsQuerySanitizer.sanitize(query) ?: return emptyList()
        val rawMatches = runCatching { documentDao.searchChunksFts(sanitized) }.getOrNull() ?: return emptyList()
        if (rawMatches.isEmpty()) return emptyList()

        val queryTokens = query.lowercase(Locale.getDefault())
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.isNotBlank() }
        val cleanQuery = query.trim().lowercase(Locale.getDefault())

        val scored = rawMatches.map { match ->
            val chunkLower = match.chunkText.lowercase(Locale.getDefault())
            var tokenMatches = 0
            for (token in queryTokens) {
                if (chunkLower.contains(token)) tokenMatches++
            }
            val isPhraseMatch = queryTokens.size > 1 && chunkLower.contains(cleanQuery)
            val score = (tokenMatches.toFloat() / queryTokens.size.coerceAtLeast(1).toFloat() * 2.0f) +
                    (if (isPhraseMatch) 3.0f else 0.0f)
            RankedCandidate(
                chunkId = match.chunkId,
                documentId = match.documentId,
                documentName = match.documentName,
                pageNumber = match.pageNumber,
                chunkText = match.chunkText,
                score = score
            )
        }

        return scored.sortedWith(
            compareByDescending<RankedCandidate> { it.score }
                .thenBy { it.chunkId }
        ).take(ReciprocalRankFusion.DEFAULT_LEXICAL_TOP_K)
    }

    private suspend fun retrieveSemantic(query: String): List<RankedCandidate> {
        val engine = embeddingEngine ?: return emptyList()
        val embeddingResult = runCatching { engine.generateEmbedding(query) }.getOrNull() ?: return emptyList()
        val queryVector = embeddingResult.vector

        val storedChunks = runCatching { documentDao.getStoredEmbeddingChunks() }.getOrNull() ?: return emptyList()
        if (storedChunks.isEmpty()) return emptyList()

        val scored = ArrayList<RankedCandidate>(storedChunks.size)
        for (chunk in storedChunks) {
            currentCoroutineContext().ensureActive()
            val blob = chunk.embeddingData ?: continue
            if (blob.size != EmbeddingUtils.BLOB_BYTE_SIZE) continue
            if (chunk.embeddingModel != engine.modelName) continue
            if (chunk.embeddingVersion != engine.modelVersion) continue

            val chunkVector = runCatching { EmbeddingUtils.blobToVector(blob) }.getOrNull() ?: continue
            val similarity = EmbeddingUtils.cosineSimilarity(queryVector, chunkVector)

            scored.add(
                RankedCandidate(
                    chunkId = chunk.chunkId,
                    documentId = chunk.documentId,
                    documentName = chunk.documentName,
                    pageNumber = chunk.pageNumber,
                    chunkText = chunk.chunkText,
                    score = similarity
                )
            )
        }

        return scored.sortedWith(
            compareByDescending<RankedCandidate> { it.score }
                .thenBy { it.chunkId }
        ).take(ReciprocalRankFusion.DEFAULT_SEMANTIC_TOP_K)
    }
}
