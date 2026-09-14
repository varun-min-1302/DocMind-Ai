package com.example.retrieval

import com.example.data.retrieval.HeuristicReranker
import com.example.data.retrieval.HeuristicRerankerImpl
import com.example.domain.model.DocumentRerankMetadata
import com.example.domain.model.HybridSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeuristicRerankerTest {

    private val reranker: HeuristicReranker = HeuristicRerankerImpl()
    private val fixedNow = 1_700_000_000_000L // arbitrary stable reference epoch

    private fun candidate(
        chunkId: Long,
        documentId: Long = 100L,
        documentName: String = "Doc_$documentId",
        pageNumber: Int = 1,
        chunkText: String = "Chunk text for chunk $chunkId",
        rrfScore: Float = 0.025f,
        isLowConfidence: Boolean = rrfScore < 0.020f
    ) = HybridSearchResult(
        chunkId = chunkId,
        documentId = documentId,
        documentName = documentName,
        pageNumber = pageNumber,
        chunkText = chunkText,
        lexicalRank = 1,
        semanticRank = 1,
        lexicalScore = 2.0f,
        semanticScore = 0.85f,
        rrfScore = rrfScore,
        isLowConfidence = isLowConfidence
    )

    private fun metadata(
        id: Long,
        isFavorite: Boolean = false,
        modifiedAt: Long = 0L,
        categoryId: Long = 1L,
        categoryName: String? = null
    ) = DocumentRerankMetadata(
        id = id,
        isFavorite = isFavorite,
        modifiedAt = modifiedAt,
        createdAt = modifiedAt,
        categoryId = categoryId,
        categoryName = categoryName
    )

    @Test
    fun `no boosts applied when metadata has no preferences or matches`() {
        val candidates = listOf(candidate(chunkId = 1L, documentId = 10L, rrfScore = 0.030f))
        val metaMap = mapOf(10L to metadata(id = 10L, isFavorite = false, modifiedAt = 0L, categoryName = "Other"))

        val results = reranker.rerank(
            query = "policy guidelines",
            candidates = candidates,
            metadataMap = metaMap,
            currentTimeMillis = fixedNow
        )

        assertEquals(1, results.size)
        val r = results[0]
        // No boosts → boostFraction = 0 → finalScore = rrfScore × 1.0 = rrfScore
        assertEquals(0.030f, r.finalScore, 1e-6f)
        assertEquals(0.030f, r.rrfScore, 1e-6f)
        assertEquals(0.0f, r.favoriteBoost, 1e-6f)
        assertEquals(0.0f, r.categoryBoost, 1e-6f)
        assertEquals(0.0f, r.recencyBoost, 1e-6f)
        assertEquals(0.0f, r.diversityPenalty, 1e-6f)
    }

    @Test
    fun `favorite boost applies correct relative uplift`() {
        val rrfScore = 0.025f
        val candidates = listOf(candidate(chunkId = 1L, documentId = 10L, rrfScore = rrfScore))
        val metaMap = mapOf(10L to metadata(id = 10L, isFavorite = true, modifiedAt = 0L))

        val results = reranker.rerank(
            query = "policy guidelines",
            candidates = candidates,
            metadataMap = metaMap,
            currentTimeMillis = fixedNow
        )

        assertEquals(1, results.size)
        val r = results[0]
        assertEquals(0.02f, r.favoriteBoost, 1e-6f)

        // New model: boostFraction = (0.02 / 0.08) * 0.25 = 0.0625
        // finalScore = 0.025 * (1 + 0.0625) = 0.025 * 1.0625 = 0.026563
        val expectedFraction = (HeuristicReranker.MAX_FAVORITE_BOOST / HeuristicReranker.MAX_TOTAL_BOOST) * HeuristicReranker.MAX_RELATIVE_BOOST
        val expectedFinal = rrfScore * (1.0f + expectedFraction)
        assertEquals(expectedFinal, r.finalScore, 1e-5f)
        assertTrue("Final score must be strictly greater than rrf score when boosted", r.finalScore > r.rrfScore)
    }

    @Test
    fun `category boost applies relative uplift on genuine match and zero on non-match`() {
        val rrfScore = 0.020f
        val candidate1 = candidate(chunkId = 1L, documentId = 10L, rrfScore = rrfScore)
        val candidate2 = candidate(chunkId = 2L, documentId = 20L, rrfScore = rrfScore)

        val metaMap = mapOf(
            10L to metadata(id = 10L, categoryName = "Academic"),
            20L to metadata(id = 20L, categoryName = "Finance")
        )

        val results = reranker.rerank(
            query = "show my academic transcripts",
            candidates = listOf(candidate1, candidate2),
            metadataMap = metaMap,
            currentTimeMillis = fixedNow
        )

        val academicResult = results.first { it.chunkId == 1L }
        val financeResult = results.first { it.chunkId == 2L }

        assertEquals(0.05f, academicResult.categoryBoost, 1e-6f)
        // boostFraction = (0.05 / 0.08) * 0.25 = 0.15625
        val expectedFraction = (HeuristicReranker.MAX_CATEGORY_BOOST / HeuristicReranker.MAX_TOTAL_BOOST) * HeuristicReranker.MAX_RELATIVE_BOOST
        val expectedAcademic = rrfScore * (1.0f + expectedFraction)
        assertEquals(expectedAcademic, academicResult.finalScore, 1e-5f)

        assertEquals(0.0f, financeResult.categoryBoost, 1e-6f)
        assertEquals(rrfScore, financeResult.finalScore, 1e-6f)
    }

    @Test
    fun `recency boost bounded to 0_01 with linear decay and zero for expired or invalid dates`() {
        val oneDayMs = 24L * 60 * 60 * 1000
        val brandNew = fixedNow
        val fifteenDaysOld = fixedNow - (15 * oneDayMs)
        val fortyDaysOld = fixedNow - (40 * oneDayMs)
        val futureDate = fixedNow + (10 * oneDayMs)

        val cBrandNew = candidate(chunkId = 1L, documentId = 1L, rrfScore = 0.010f)
        val c15Days = candidate(chunkId = 2L, documentId = 2L, rrfScore = 0.010f)
        val c40Days = candidate(chunkId = 3L, documentId = 3L, rrfScore = 0.010f)
        val cFuture = candidate(chunkId = 4L, documentId = 4L, rrfScore = 0.010f)
        val cInvalid = candidate(chunkId = 5L, documentId = 5L, rrfScore = 0.010f)

        val metaMap = mapOf(
            1L to metadata(id = 1L, modifiedAt = brandNew),
            2L to metadata(id = 2L, modifiedAt = fifteenDaysOld),
            3L to metadata(id = 3L, modifiedAt = fortyDaysOld),
            4L to metadata(id = 4L, modifiedAt = futureDate),
            5L to metadata(id = 5L, modifiedAt = -1L)
        )

        val results = reranker.rerank(
            query = "test",
            candidates = listOf(cBrandNew, c15Days, c40Days, cFuture, cInvalid),
            metadataMap = metaMap,
            limit = 10,
            currentTimeMillis = fixedNow
        ).associateBy { it.chunkId }

        assertEquals(0.01f, results[1L]!!.recencyBoost, 1e-5f)
        assertEquals(0.005f, results[2L]!!.recencyBoost, 1e-4f)
        assertEquals(0.0f, results[3L]!!.recencyBoost, 1e-6f)
        assertEquals(0.0f, results[4L]!!.recencyBoost, 1e-6f)
        assertEquals(0.0f, results[5L]!!.recencyBoost, 1e-6f)
    }

    @Test
    fun `combined boosts result in correct relative uplift capped at MAX_RELATIVE_BOOST`() {
        val rrfScore = 0.030f
        val c = candidate(chunkId = 1L, documentId = 10L, rrfScore = rrfScore)
        val metaMap = mapOf(
            10L to metadata(
                id = 10L,
                isFavorite = true, // +0.02 weight
                categoryName = "Medical", // +0.05 weight (matches "medical")
                modifiedAt = fixedNow // +0.01 weight
            )
        )

        val results = reranker.rerank(
            query = "medical records",
            candidates = listOf(c),
            metadataMap = metaMap,
            currentTimeMillis = fixedNow
        )

        val r = results.single()
        // Signal values are preserved unchanged in the output fields
        assertEquals(0.05f, r.categoryBoost, 1e-6f)
        assertEquals(0.02f, r.favoriteBoost, 1e-6f)
        assertEquals(0.01f, r.recencyBoost, 1e-6f)

        // Combined rawBoost = 0.08 (= MAX_TOTAL_BOOST, full fraction = 1.0)
        // boostFraction = 1.0 * MAX_RELATIVE_BOOST = 0.25
        // finalScore = 0.030 * 1.25 = 0.0375
        val expectedScore = rrfScore * (1.0f + HeuristicReranker.MAX_RELATIVE_BOOST)
        assertEquals(expectedScore, r.finalScore, 1e-5f)
    }

    @Test
    fun `relevance correctness - high RRF chunk wins over boosted low RRF chunk (regression fix)`() {
        // FIXED behavior: the new relative model must not invert the ranking when
        // the RRF difference exceeds the boost capacity.
        //
        // Candidate A: Rank 1 dual-channel: 1/61 + 1/61 ≈ 0.032787. NOT favorite.
        // Candidate B: Rank 10 single-channel: 1/70 ≈ 0.014286. IS favorite + category match.
        //
        // Old absolute model: B scored 0.014286 + 0.07 = 0.084286 > A at 0.032787 → WRONG
        // New relative model:
        //   A: 0.032787 * 1.00 = 0.032787  (no boosts, query "rental" doesn't match null category)
        //   B rawBoost = 0.02 + 0.05 = 0.07, fraction = (0.07/0.08).coerceIn(0,1)*0.25 = 0.875*0.25 = 0.21875
        //   B: 0.014286 * 1.21875 ≈ 0.017410
        //   A (0.032787) > B (0.017410) → CORRECT

        val candidateA = candidate(chunkId = 1L, documentId = 100L, rrfScore = (1f / 61f) + (1f / 61f))
        val candidateB = candidate(chunkId = 2L, documentId = 200L, rrfScore = 1f / 70f)

        val metaMap = mapOf(
            100L to metadata(id = 100L, isFavorite = false, categoryName = null),
            200L to metadata(id = 200L, isFavorite = true, categoryName = "Rental")
        )

        // Query has "rental" → category token "rental" (6 chars ≥ 3) matches "Rental" category
        val results = reranker.rerank(
            query = "rental agreement",
            candidates = listOf(candidateA, candidateB),
            metadataMap = metaMap,
            currentTimeMillis = fixedNow
        )

        assertEquals(2, results.size)
        // Candidate A must rank first: its large RRF advantage exceeds max 25% relative boost on B
        assertEquals(1L, results[0].chunkId) // Candidate A — high relevance wins
        assertEquals(2L, results[1].chunkId) // Candidate B
        assertTrue(
            "High-RRF chunk must outrank boosted low-RRF chunk after regression fix",
            results[0].finalScore > results[1].finalScore
        )
    }

    @Test
    fun `identical chunk text deduplication retains higher score and prunes duplicate`() {
        // Chunk 1 and Chunk 2 have identical text
        val c1 = candidate(chunkId = 1L, chunkText = "Annual premium due October 15", rrfScore = 0.030f)
        val c2 = candidate(chunkId = 2L, chunkText = "  annual premium due october 15  ", rrfScore = 0.020f)
        val c3 = candidate(chunkId = 3L, chunkText = "Different unique chunk", rrfScore = 0.025f)

        val results = reranker.rerank(
            query = "premium",
            candidates = listOf(c1, c2, c3),
            limit = 5
        )

        assertEquals(2, results.size)
        val ids = results.map { it.chunkId }
        assertTrue(ids.contains(1L))
        assertFalse(ids.contains(2L)) // Duplicate pruned
        assertTrue(ids.contains(3L))
    }

    @Test
    fun `relative diversity penalty discounts subsequent chunks from same document`() {
        // Doc A has three chunks descending in RRF score
        // Doc B has one chunk whose base score is between Doc A's first and second
        // With 10% relative penalty:
        //   After A1 selected, A2 effective = 0.030 * (1 - 0.10) = 0.027
        //   B1 effective = 0.028 * 1.00 = 0.028
        //   B1 (0.028) > A2 (0.027) → diversity fires correctly
        val a1 = candidate(chunkId = 1L, documentId = 10L, chunkText = "A1 text", rrfScore = 0.035f)
        val a2 = candidate(chunkId = 2L, documentId = 10L, chunkText = "A2 text", rrfScore = 0.030f)
        val b1 = candidate(chunkId = 3L, documentId = 20L, chunkText = "B1 text", rrfScore = 0.028f)
        val a3 = candidate(chunkId = 4L, documentId = 10L, chunkText = "A3 text", rrfScore = 0.027f)

        val results = reranker.rerank("test query", listOf(a1, a2, b1, a3), limit = 4)

        assertEquals(4, results.size)
        assertEquals(1L, results[0].chunkId) // A1 — best raw score, no penalty
        assertEquals(3L, results[1].chunkId) // B1 — diversity elevated over penalized A2
        // A2 and A3 follow in score order
        val remaining = results.drop(2).map { it.chunkId }.toSet()
        assertTrue(remaining.contains(2L))
        assertTrue(remaining.contains(4L))
    }

    @Test
    fun `determinism test - repeated rerank calls produce identical results`() {
        val candidates = (1..10).map { id ->
            candidate(chunkId = id.toLong(), documentId = (id % 3).toLong(), rrfScore = 0.010f + (id * 0.002f))
        }

        val firstRun = reranker.rerank("contract", candidates, limit = 5, currentTimeMillis = fixedNow)

        for (i in 1..10) {
            val nextRun = reranker.rerank("contract", candidates, limit = 5, currentTimeMillis = fixedNow)
            assertEquals(firstRun.size, nextRun.size)
            for (j in firstRun.indices) {
                assertEquals(firstRun[j].chunkId, nextRun[j].chunkId)
                assertEquals(firstRun[j].finalScore, nextRun[j].finalScore, 1e-6f)
                assertEquals(firstRun[j].rrfScore, nextRun[j].rrfScore, 1e-6f)
            }
        }
    }

    @Test
    fun `empty inputs and blank queries return empty list`() {
        val candidates = listOf(candidate(chunkId = 1L))

        assertTrue(reranker.rerank("", emptyList()).isEmpty())
        assertTrue(reranker.rerank("valid query", emptyList()).isEmpty())
        assertTrue(reranker.rerank("   \t\n  ", candidates).isEmpty())
        assertTrue(reranker.rerank("valid query", candidates, limit = 0).isEmpty())
    }

    @Test
    fun `low confidence flag preserves retrieval confidence regardless of reranking boosts`() {
        // Candidate with rrfScore < 0.020 is low confidence in retrieval
        val lowConfCandidate = candidate(chunkId = 1L, documentId = 10L, rrfScore = 0.015f, isLowConfidence = true)

        // Even with all boosts (×1.25), finalScore = 0.01875, isLowConfidence MUST remain true!
        val metaMap = mapOf(
            10L to metadata(id = 10L, isFavorite = true, categoryName = "Medical", modifiedAt = fixedNow)
        )

        val results = reranker.rerank(
            query = "medical",
            candidates = listOf(lowConfCandidate),
            metadataMap = metaMap,
            currentTimeMillis = fixedNow
        )

        val r = results.single()
        assertTrue("Final score must be boosted above rrfScore", r.finalScore > lowConfCandidate.rrfScore)
        assertTrue("Low confidence from retrieval must be preserved", r.isLowConfidence)
    }
}
