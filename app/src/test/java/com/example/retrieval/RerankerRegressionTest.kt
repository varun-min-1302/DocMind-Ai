package com.example.retrieval

import com.example.data.retrieval.HeuristicReranker
import com.example.data.retrieval.HeuristicRerankerImpl
import com.example.domain.model.DocumentRerankMetadata
import com.example.domain.model.HybridSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the Phase 3J reranker fix.
 *
 * These tests codify the exact invariants that were violated by the previous
 * absolute-additive boost model and must never regress again:
 *
 * 1. Scale invariant: metadata boosts (MAX_RELATIVE_BOOST = 25%) must never
 *    override a candidate whose RRF score is more than 25% higher than the
 *    boosted candidate.
 *
 * 2. No catastrophic regression: reranked top chunk must remain within top-3
 *    of hybrid RRF when no strong metadata signals are active.
 *
 * 3. Diversity works proportionally: proportional penalty, never negative scores.
 *
 * 4. Determinism: 100 identical runs produce identical output.
 */
class RerankerRegressionTest {

    private val reranker = HeuristicRerankerImpl()
    private val fixedNow = 1_700_000_000_000L

    // -----------------------------------------------------------------------
    // REGRESSION 1: Absolute boost scale mismatch (the original bug)
    // -----------------------------------------------------------------------

    @Test
    fun `regression - max boosted low RRF chunk must not outrank high RRF chunk`() {
        // Old model: lowRrf + 0.07 = 0.0843 > highRrf 0.0328 -> WRONG
        // New model: lowRrf * 1.21875 = 0.0174 < highRrf 0.0328 -> CORRECT
        val highRrf = HybridSearchResult(
            chunkId = 1L, documentId = 10L, documentName = "RelevantDoc",
            pageNumber = 1, chunkText = "Relevant content matching the query precisely.",
            rrfScore = (1f / 61f) + (1f / 61f)  // rank-1 dual-channel ~ 0.032787
        )
        val lowRrf = HybridSearchResult(
            chunkId = 2L, documentId = 20L, documentName = "FavoriteDoc",
            pageNumber = 1, chunkText = "Tangentially related content from a favourite document.",
            rrfScore = 1f / 70f  // rank-10 single-channel ~ 0.014286
        )

        val metaMap = mapOf(
            10L to DocumentRerankMetadata(id = 10L, isFavorite = false, modifiedAt = 0L,
                createdAt = 0L, categoryId = 1L, categoryName = null),
            20L to DocumentRerankMetadata(id = 20L, isFavorite = true, modifiedAt = fixedNow,
                createdAt = fixedNow, categoryId = 2L, categoryName = "Finance")
        )

        val results = reranker.rerank(
            query = "finance report query",
            candidates = listOf(highRrf, lowRrf),
            metadataMap = metaMap,
            currentTimeMillis = fixedNow
        )

        assertEquals(2, results.size)
        assertEquals(
            "High-RRF chunk (rank-1 dual-channel) must rank first despite max metadata boost on low-RRF chunk",
            1L, results[0].chunkId
        )
    }

    @Test
    fun `regression - max boost fraction is strictly bounded at MAX_RELATIVE_BOOST`() {
        val rrfScore = 0.025f
        val candidate = HybridSearchResult(
            chunkId = 1L, documentId = 10L, documentName = "Doc",
            pageNumber = 1, chunkText = "Medical patient history details.",
            rrfScore = rrfScore
        )
        val meta = DocumentRerankMetadata(
            id = 10L, isFavorite = true, modifiedAt = fixedNow, createdAt = fixedNow,
            categoryId = 1L, categoryName = "Medical"
        )

        val results = reranker.rerank(
            query = "medical records", candidates = listOf(candidate),
            metadataMap = mapOf(10L to meta), currentTimeMillis = fixedNow
        )

        val maxAllowedFinalScore = rrfScore * (1.0f + HeuristicReranker.MAX_RELATIVE_BOOST)
        assertTrue(
            "finalScore (${results[0].finalScore}) must not exceed rrfScore * (1 + MAX_RELATIVE_BOOST) = $maxAllowedFinalScore",
            results[0].finalScore <= maxAllowedFinalScore + 1e-5f
        )
        assertTrue(
            "finalScore must be > rrfScore when boosted",
            results[0].finalScore > rrfScore
        )
    }

    // -----------------------------------------------------------------------
    // REGRESSION 2: No catastrophic regression vs hybrid RRF ordering
    // -----------------------------------------------------------------------

    @Test
    fun `regression - top RRF chunk stays in top-3 when no metadata signals active`() {
        val candidates = (1..10).map { rank ->
            HybridSearchResult(
                chunkId = rank.toLong(), documentId = rank.toLong() * 100L,
                documentName = "Doc$rank", pageNumber = 1,
                chunkText = "Content chunk for rank $rank.",
                rrfScore = 0.040f - (rank - 1) * 0.002f
            )
        }

        val results = reranker.rerank(
            query = "generic query with no category signal",
            candidates = candidates, metadataMap = emptyMap(), currentTimeMillis = fixedNow
        )

        assertTrue(
            "Top-RRF chunk (#1) must be in top-3 reranked when no metadata boosts apply",
            results.take(3).map { it.chunkId }.contains(1L)
        )
    }

    @Test
    fun `regression - dominant RRF chunk stays at rank-1 despite others having max boosts`() {
        val dominant = HybridSearchResult(
            chunkId = 99L, documentId = 1L, documentName = "TopDoc",
            pageNumber = 1, chunkText = "Dominant highly relevant result.",
            rrfScore = 0.050f   // 2.5x the others
        )
        val others = (1..4).map { i ->
            HybridSearchResult(
                chunkId = i.toLong(), documentId = (i + 10).toLong(),
                documentName = "OtherDoc$i", pageNumber = 1,
                chunkText = "Other result $i.", rrfScore = 0.020f
            )
        }

        val metaMap = mutableMapOf<Long, DocumentRerankMetadata>(
            1L to DocumentRerankMetadata(id = 1L, isFavorite = false, modifiedAt = 0L,
                createdAt = 0L, categoryId = 0L, categoryName = null)
        )
        for (i in 1..4) {
            metaMap[(i + 10).toLong()] = DocumentRerankMetadata(
                id = (i + 10).toLong(), isFavorite = true, modifiedAt = fixedNow,
                createdAt = fixedNow, categoryId = 1L, categoryName = "Finance"
            )
        }

        val results = reranker.rerank(
            query = "finance report", candidates = listOf(dominant) + others,
            metadataMap = metaMap, currentTimeMillis = fixedNow
        )

        // dominant: 0.050 * 1.0 = 0.050 (no boost)
        // others: 0.020 * 1.25 = 0.025 (max boost) < 0.050
        assertEquals("Dominant RRF chunk must stay rank-1", 99L, results[0].chunkId)
    }

    // -----------------------------------------------------------------------
    // REGRESSION 3: Relative diversity proportionality
    // -----------------------------------------------------------------------

    @Test
    fun `regression - diversity penalty does not zero out all-same-document results`() {
        val chunks = listOf(
            HybridSearchResult(chunkId = 1L, documentId = 5L, documentName = "Doc",
                pageNumber = 1, chunkText = "First chunk.", rrfScore = 0.030f),
            HybridSearchResult(chunkId = 2L, documentId = 5L, documentName = "Doc",
                pageNumber = 2, chunkText = "Second chunk.", rrfScore = 0.028f),
            HybridSearchResult(chunkId = 3L, documentId = 5L, documentName = "Doc",
                pageNumber = 3, chunkText = "Third chunk.", rrfScore = 0.026f)
        )

        val results = reranker.rerank("query", chunks, limit = 3, currentTimeMillis = fixedNow)

        assertEquals(3, results.size)
        results.forEach { assertTrue("finalScore must be >= 0", it.finalScore >= 0f) }
        val ids = results.map { it.chunkId }.toSet()
        assertTrue(ids.contains(1L) && ids.contains(2L) && ids.contains(3L))
    }

    @Test
    fun `regression - diversity penalty fraction bounded at 1_0 prevents negative scores`() {
        val manyChunks = (1..5).map { i ->
            HybridSearchResult(
                chunkId = i.toLong(), documentId = 1L, documentName = "OneDoc",
                pageNumber = i, chunkText = "Chunk $i unique text.",
                rrfScore = 0.025f - i * 0.001f
            )
        }

        val results = reranker.rerank("query", manyChunks, limit = 5, currentTimeMillis = fixedNow)
        results.forEach { r ->
            assertTrue("finalScore must be >= 0, got ${r.finalScore}", r.finalScore >= 0f)
        }
    }

    // -----------------------------------------------------------------------
    // REGRESSION 4: Determinism (100 runs)
    // -----------------------------------------------------------------------

    @Test
    fun `regression - 100 identical runs produce identical reranked output`() {
        val candidates = listOf(
            HybridSearchResult(chunkId = 10L, documentId = 1L, documentName = "A",
                pageNumber = 1, chunkText = "Text A.", rrfScore = 0.031f),
            HybridSearchResult(chunkId = 20L, documentId = 2L, documentName = "B",
                pageNumber = 1, chunkText = "Text B.", rrfScore = 0.028f),
            HybridSearchResult(chunkId = 30L, documentId = 1L, documentName = "A",
                pageNumber = 2, chunkText = "Text A2.", rrfScore = 0.025f),
            HybridSearchResult(chunkId = 40L, documentId = 3L, documentName = "C",
                pageNumber = 1, chunkText = "Text C.", rrfScore = 0.022f),
            HybridSearchResult(chunkId = 50L, documentId = 2L, documentName = "B",
                pageNumber = 2, chunkText = "Text B2.", rrfScore = 0.019f)
        )
        val metaMap = mapOf(
            1L to DocumentRerankMetadata(id = 1L, isFavorite = true, modifiedAt = fixedNow,
                createdAt = fixedNow, categoryId = 1L, categoryName = "Technical"),
            2L to DocumentRerankMetadata(id = 2L, isFavorite = false, modifiedAt = 0L,
                createdAt = 0L, categoryId = 2L, categoryName = "Finance"),
            3L to DocumentRerankMetadata(id = 3L, isFavorite = false, modifiedAt = 0L,
                createdAt = 0L, categoryId = 3L, categoryName = "Policy")
        )

        val firstRun = reranker.rerank(
            "technical report", candidates, metaMap, limit = 5, currentTimeMillis = fixedNow
        )

        for (i in 1..100) {
            val run = reranker.rerank(
                "technical report", candidates, metaMap, limit = 5, currentTimeMillis = fixedNow
            )
            assertEquals("Run #$i size", firstRun.size, run.size)
            for (j in firstRun.indices) {
                assertEquals("Run #$i, rank $j: chunkId", firstRun[j].chunkId, run[j].chunkId)
                assertEquals("Run #$i, rank $j: finalScore", firstRun[j].finalScore, run[j].finalScore, 1e-6f)
            }
        }
    }
}
