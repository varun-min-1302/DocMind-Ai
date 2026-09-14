package com.example.benchmark.suite

import com.example.benchmark.fixtures.BenchmarkDataset
import com.example.benchmark.fixtures.GoldQuerySet
import com.example.benchmark.fixtures.QueryCategory
import com.example.benchmark.metrics.RetrievalMetrics
import com.example.data.retrieval.HeuristicReranker
import com.example.data.retrieval.HeuristicRerankerImpl
import com.example.domain.model.DocumentRerankMetadata
import com.example.domain.model.HybridSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RerankerAblationBenchmarkTest {

    private val reranker = HeuristicRerankerImpl()

    @Test
    fun `benchmark reranker determinism across 100 identical runs`() {
        val candidates = listOf(
            HybridSearchResult(
                chunkId = 101L,
                documentId = 1L,
                documentName = "DocA",
                pageNumber = 1,
                chunkText = "Sample chunk text for determinism testing.",
                rrfScore = 0.030f
            ),
            HybridSearchResult(
                chunkId = 102L,
                documentId = 2L,
                documentName = "DocB",
                pageNumber = 1,
                chunkText = "Another chunk text.",
                rrfScore = 0.028f
            ),
            HybridSearchResult(
                chunkId = 103L,
                documentId = 3L,
                documentName = "DocC",
                pageNumber = 1,
                chunkText = "Third chunk text.",
                rrfScore = 0.028f
            )
        )

        val metaMap = mapOf(
            1L to DocumentRerankMetadata(id = 1L, isFavorite = true, modifiedAt = 1000L, createdAt = 1000L, categoryId = 1L, categoryName = "Testing"),
            2L to DocumentRerankMetadata(id = 2L, isFavorite = false, modifiedAt = 2000L, createdAt = 2000L, categoryId = 2L, categoryName = "Production"),
            3L to DocumentRerankMetadata(id = 3L, isFavorite = false, modifiedAt = 2000L, createdAt = 2000L, categoryId = 2L, categoryName = "Production")
        )

        val baseRun = reranker.rerank("testing doc", candidates, metaMap, limit = 3, currentTimeMillis = 5000L)
        val expectedOrder = baseRun.map { it.chunkId }

        for (i in 1..100) {
            val run = reranker.rerank("testing doc", candidates, metaMap, limit = 3, currentTimeMillis = 5000L)
            assertEquals("Run #$i must match expected deterministic order", expectedOrder, run.map { it.chunkId })
        }
    }

    @Test
    fun `benchmark feature boost bounds and combined cap`() {
        val now = 10000000L
        val candidate = HybridSearchResult(
            chunkId = 101L,
            documentId = 1L,
            documentName = "DocA",
            pageNumber = 1,
            chunkText = "Important financial report.",
            rrfScore = 0.020f
        )

        // Case 1: All boosts active
        // Category "Finance" matches "financial" query -> +0.05
        // Favorite -> +0.02
        // Recency (exact now) -> +0.01
        // Total theoretical = 0.08
        val metaAll = DocumentRerankMetadata(
            id = 1L,
            isFavorite = true,
            modifiedAt = now,
            createdAt = now,
            categoryId = 10L,
            categoryName = "Finance"
        )

        val resultAll = reranker.rerank(
            query = "finance report summary",
            candidates = listOf(candidate),
            metadataMap = mapOf(1L to metaAll),
            limit = 1,
            currentTimeMillis = now
        )

        val item = resultAll.first()
        assertTrue("Category boost must be <= 0.05", item.categoryBoost <= HeuristicReranker.MAX_CATEGORY_BOOST)
        assertTrue("Favorite boost must be <= 0.02", item.favoriteBoost <= HeuristicReranker.MAX_FAVORITE_BOOST)
        assertTrue("Recency boost must be <= 0.01", item.recencyBoost <= HeuristicReranker.MAX_RECENCY_BOOST)
        val totalAdjustment = item.categoryBoost + item.favoriteBoost + item.recencyBoost
        assertTrue("Combined additive boost must not exceed MAX_TOTAL_BOOST (0.08)", totalAdjustment <= HeuristicReranker.MAX_TOTAL_BOOST + 0.0001f)
        assertEquals(0.08f, totalAdjustment, 0.001f)
    }

    @Test
    fun `benchmark duplicate suppression with identical normalized text`() {
        val candidates = listOf(
            HybridSearchResult(
                chunkId = 201L,
                documentId = 1L,
                documentName = "DocA",
                pageNumber = 1,
                chunkText = "Exact same policy text content.",
                rrfScore = 0.030f
            ),
            HybridSearchResult(
                chunkId = 202L,
                documentId = 2L,
                documentName = "DocB",
                pageNumber = 1,
                chunkText = "  exact same policy text content.   ", // identical normalized
                rrfScore = 0.025f
            ),
            HybridSearchResult(
                chunkId = 203L,
                documentId = 3L,
                documentName = "DocC",
                pageNumber = 1,
                chunkText = "Unique different content.",
                rrfScore = 0.020f
            )
        )

        val reranked = reranker.rerank("policy", candidates, limit = 5)
        assertEquals(2, reranked.size)
        assertEquals(201L, reranked[0].chunkId)
        assertEquals(203L, reranked[1].chunkId)
    }

    @Test
    fun `benchmark document diversity penalty prevents single-document monopolization`() {
        // Document 1 has 3 candidates with slightly descending scores
        // Document 2 has 1 candidate whose score is between doc 1's second and third chunk
        // With 10% relative penalty:
        //   Doc 1 Chunk 1 selected first (no penalty, effective = 0.035)
        //   For second slot:
        //     Doc 1 Chunk 2 effective = 0.030 * (1 - 0.10) = 0.027
        //     Doc 2 Chunk 1 effective = 0.028 * 1.0        = 0.028
        //   Therefore Doc 2 Chunk 1 (0.028) is elevated over Doc 1 Chunk 2 (0.027)!
        val candidates = listOf(
            HybridSearchResult(chunkId = 301L, documentId = 1L, documentName = "Doc1", pageNumber = 1, chunkText = "Doc 1 Chunk 1", rrfScore = 0.035f),
            HybridSearchResult(chunkId = 302L, documentId = 1L, documentName = "Doc1", pageNumber = 2, chunkText = "Doc 1 Chunk 2", rrfScore = 0.030f),
            HybridSearchResult(chunkId = 303L, documentId = 2L, documentName = "Doc2", pageNumber = 1, chunkText = "Doc 2 Chunk 1", rrfScore = 0.028f),
            HybridSearchResult(chunkId = 304L, documentId = 1L, documentName = "Doc1", pageNumber = 3, chunkText = "Doc 1 Chunk 3", rrfScore = 0.027f)
        )

        val reranked = reranker.rerank("test query", candidates, limit = 4)
        assertEquals(301L, reranked[0].chunkId)
        assertEquals(303L, reranked[1].chunkId) // Elevated by diversity
        assertEquals(302L, reranked[2].chunkId)
    }
}
