package com.example.retrieval

import com.example.data.retrieval.RankedCandidate
import com.example.data.retrieval.ReciprocalRankFusion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReciprocalRankFusionTest {

    private val rrf = ReciprocalRankFusion(k = 60)

    private fun candidate(
        chunkId: Long,
        documentId: Long = 100L,
        documentName: String = "Doc_$documentId",
        pageNumber: Int = 1,
        chunkText: String = "Chunk text for $chunkId",
        score: Float = 1.0f
    ) = RankedCandidate(
        chunkId = chunkId,
        documentId = documentId,
        documentName = documentName,
        pageNumber = pageNumber,
        chunkText = chunkText,
        score = score
    )

    @Test
    fun `mathematical formula verification for single-channel candidate`() {
        // Lexical candidate at rank 1: 1 / (60 + 1) = 1/61
        val lexicalList = listOf(candidate(chunkId = 1L, score = 3.5f))
        val semanticList = emptyList<RankedCandidate>()

        val results = rrf.fuse(lexicalList, semanticList, limit = 10)

        assertEquals(1, results.size)
        val item = results[0]
        assertEquals(1L, item.chunkId)
        assertEquals(1, item.lexicalRank)
        assertNull(item.semanticRank)
        assertEquals(3.5f, item.lexicalScore)
        assertNull(item.semanticScore)

        val expectedScore = 1.0f / 61.0f
        assertEquals(expectedScore, item.rrfScore, 1e-6f)
        // 1/61 ~ 0.016393 < 0.020 => low confidence
        assertTrue(item.isLowConfidence)
    }

    @Test
    fun `mathematical formula verification for candidate in both channels`() {
        // Chunk 1 is rank 1 in lexical and rank 2 in semantic
        // RRF score = 1/(60+1) + 1/(60+2) = 1/61 + 1/62
        val lexicalList = listOf(candidate(chunkId = 1L, score = 4.0f))
        val semanticList = listOf(candidate(chunkId = 2L, score = 0.9f), candidate(chunkId = 1L, score = 0.85f))

        val results = rrf.fuse(lexicalList, semanticList, limit = 10)

        assertEquals(2, results.size)
        val fusedChunk1 = results.first { it.chunkId == 1L }

        assertEquals(1, fusedChunk1.lexicalRank)
        assertEquals(2, fusedChunk1.semanticRank)
        assertEquals(4.0f, fusedChunk1.lexicalScore)
        assertEquals(0.85f, fusedChunk1.semanticScore)

        val expectedScore = (1.0f / 61.0f) + (1.0f / 62.0f)
        assertEquals(expectedScore, fusedChunk1.rrfScore, 1e-6f)
        // 1/61 + 1/62 ~ 0.016393 + 0.016129 = 0.032522 >= 0.020 => high confidence
        assertFalse(fusedChunk1.isLowConfidence)
    }

    @Test
    fun `deduplication preserves chunkId identity and merges metadata`() {
        val lexical = listOf(
            candidate(chunkId = 10L, score = 2.0f),
            candidate(chunkId = 20L, score = 1.5f)
        )
        val semantic = listOf(
            candidate(chunkId = 20L, score = 0.95f),
            candidate(chunkId = 30L, score = 0.80f)
        )

        val results = rrf.fuse(lexical, semantic, limit = 10)

        assertEquals(3, results.size)
        val ids = results.map { it.chunkId }
        assertEquals(listOf(20L, 10L, 30L), ids)

        val chunk20 = results[0]
        assertEquals(20L, chunk20.chunkId)
        assertEquals(2, chunk20.lexicalRank)
        assertEquals(1, chunk20.semanticRank)
    }

    @Test
    fun `deterministic tie-breaker orders by chunkId ascending when scores tie`() {
        // Chunk 200 is rank 1 in lexical only: 1/61
        // Chunk 100 is rank 1 in semantic only: 1/61
        // Scores tie! Tie-breaker must put 100 before 200.
        val lexical = listOf(candidate(chunkId = 200L))
        val semantic = listOf(candidate(chunkId = 100L))

        val results = rrf.fuse(lexical, semantic, limit = 10)

        assertEquals(2, results.size)
        assertEquals(100L, results[0].chunkId)
        assertEquals(200L, results[1].chunkId)
        assertEquals(results[0].rrfScore, results[1].rrfScore, 1e-6f)
    }

    @Test
    fun `candidate bounded to top 50 in each channel`() {
        val lexical = (1..60).map { id -> candidate(chunkId = id.toLong()) }
        val semantic = (101..160).map { id -> candidate(chunkId = id.toLong()) }

        val results = rrf.fuse(lexical, semantic, limit = 100)

        // Only 50 from lexical and 50 from semantic should be considered
        assertEquals(100, results.size)
        val resultIds = results.map { it.chunkId }.toSet()

        assertTrue(resultIds.contains(50L))
        assertFalse(resultIds.contains(51L))
        assertFalse(resultIds.contains(60L))

        assertTrue(resultIds.contains(150L))
        assertFalse(resultIds.contains(151L))
        assertFalse(resultIds.contains(160L))
    }

    @Test
    fun `limit parameter restricts output size`() {
        val lexical = (1..30).map { candidate(chunkId = it.toLong()) }
        val results = rrf.fuse(lexical, emptyList(), limit = 7)

        assertEquals(7, results.size)
        assertEquals(1L, results[0].chunkId)
        assertEquals(7L, results[6].chunkId)
    }

    @Test
    fun `empty inputs return empty list`() {
        val results = rrf.fuse(emptyList(), emptyList(), limit = 20)
        assertTrue(results.isEmpty())
    }

    @Test
    fun `low confidence flag behaves correctly at boundary`() {
        // Rank 1 single channel: 1/61 ~ 0.016393 < 0.020 => low confidence
        val r1 = rrf.fuse(listOf(candidate(chunkId = 1L)), emptyList(), limit = 1)
        assertTrue(r1[0].isLowConfidence)

        // Rank 1 in both channels: 1/61 + 1/61 ~ 0.032786 >= 0.020 => high confidence
        val r2 = rrf.fuse(listOf(candidate(chunkId = 1L)), listOf(candidate(chunkId = 1L)), limit = 1)
        assertFalse(r2[0].isLowConfidence)
    }
}
