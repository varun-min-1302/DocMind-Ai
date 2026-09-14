package com.example.benchmark.suite

import com.example.data.retrieval.CitationValidator
import com.example.data.retrieval.HeuristicTokenEstimator
import com.example.data.retrieval.RagContextBuilder
import com.example.data.retrieval.RagContextBuilderImpl
import com.example.domain.model.RagContext
import com.example.domain.model.RagContextSource
import com.example.domain.model.RerankedSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RagAndCitationBenchmarkTest {

    private val contextBuilder: RagContextBuilder = RagContextBuilderImpl(HeuristicTokenEstimator())

    @Test
    fun `benchmark RAG context builder budget adherence across various source counts`() {
        val testBudgets = listOf(500, 1000, 2500)

        for (budget in testBudgets) {
            // Case A: 0 sources
            val zeroCtx = contextBuilder.buildContext("query", emptyList(), maxTokenBudget = budget)
            assertEquals(0, zeroCtx.estimatedTokenCount)
            assertTrue(zeroCtx.formattedContext.isEmpty())

            // Case B: 1 source
            val oneCandidate = listOf(
                createCandidate(1, "Document 1", "This is a single paragraph chunk containing approximately twenty words of real text for validation.")
            )
            val oneCtx = contextBuilder.buildContext("query", oneCandidate, maxTokenBudget = budget)
            assertTrue("Token count (${oneCtx.estimatedTokenCount}) must be <= budget ($budget)", oneCtx.estimatedTokenCount <= budget)
            assertEquals(1, oneCtx.sources.size)

            // Case C: 5 normal sources
            val fiveCandidates = (1..5).map {
                createCandidate(it.toLong(), "Document $it", "This is normal chunk text for source $it containing several informative sentences about the topic.")
            }
            val fiveCtx = contextBuilder.buildContext("query", fiveCandidates, maxTokenBudget = budget)
            assertTrue("Token count (${fiveCtx.estimatedTokenCount}) must be <= budget ($budget)", fiveCtx.estimatedTokenCount <= budget)
            assertTrue(fiveCtx.sources.size in 1..5)

            // Case D: 20 sources (must bound to max 5 sources and budget)
            val twentyCandidates = (1..20).map {
                createCandidate(it.toLong(), "Document $it", "Chunk text $it with several lines describing technical specifications and numbers 123456.")
            }
            val twentyCtx = contextBuilder.buildContext("query", twentyCandidates, maxTokenBudget = budget)
            assertTrue("Token count (${twentyCtx.estimatedTokenCount}) must be <= budget ($budget)", twentyCtx.estimatedTokenCount <= budget)
            assertTrue("Max sources must not exceed 5", twentyCtx.sources.size <= RagContextBuilder.DEFAULT_MAX_SOURCES)
        }
    }

    @Test
    fun `benchmark RAG context builder deterministic truncation of oversized source`() {
        val budget = 200
        val oversizedText = (1..300).joinToString(" ") { "word$it" }
        val candidate = createCandidate(99L, "OversizedDoc", oversizedText)

        val ctx = contextBuilder.buildContext("query", listOf(candidate), maxTokenBudget = budget)

        assertTrue("Context token count (${ctx.estimatedTokenCount}) must be <= budget ($budget)", ctx.estimatedTokenCount <= budget)
        assertEquals(1, ctx.sources.size)
        val source = ctx.sources.first()
        assertTrue("Source must be marked as truncated", source.isTruncated)
        assertTrue("Truncated text must end with truncation marker", source.chunkText.endsWith(RagContextBuilder.TRUNCATION_MARKER))
        assertTrue("Original token count must be greater than truncated token count", source.originalTokenCount > source.estimatedTokenCount)
        assertEquals("OversizedDoc", source.documentName)
        assertEquals(99L, source.chunkId)
    }

    @Test
    fun `benchmark citation regression across representative answer fixtures`() {
        val mockContext = RagContext(
            query = "What is the policy?",
            sources = listOf(
                createRagSource(1, 101L, 1L, "PolicyDoc.pdf"),
                createRagSource(2, 102L, 2L, "ManualDoc.pdf")
            ),
            formattedContext = "[Source 1] ... [Source 2] ...",
            estimatedTokenCount = 200,
            maxTokenBudget = 2500
        )

        val validator = com.example.data.retrieval.CitationValidatorImpl()

        // 1. Valid single citation
        val val1 = validator.validate("According to [Source 1], encryption is mandatory.", mockContext)
        assertEquals(1, val1.validCitations.size)
        assertEquals(1, val1.validCitations[0].sourceIndex)
        assertEquals(101L, val1.validCitations[0].chunkId)
        assertTrue(val1.invalidSourceIndices.isEmpty())

        // 2. Valid multiple citations
        val val2 = validator.validate("Found in [Source 1] and also confirmed in [Source 2].", mockContext)
        assertEquals(2, val2.validCitations.size)
        assertEquals(listOf(1, 2), val2.validCitations.map { it.sourceIndex })
        assertTrue(val2.invalidSourceIndices.isEmpty())

        // 3. Out-of-bounds citation [Source 999]
        val val3 = validator.validate("Details in [Source 999].", mockContext)
        assertTrue("Valid citations must be empty for nonexistent source", val3.validCitations.isEmpty())
        assertTrue("Must record rejected source index", val3.invalidSourceIndices.contains(999))
        assertFalse("Cleaned answer must strip invalid citation marker", val3.cleanedAnswer.contains("[Source 999]"))

        // 4. Negative number [Source -1] (not matched by regex)
        val val4 = validator.validate("Reference [Source -1].", mockContext)
        assertTrue(val4.validCitations.isEmpty())

        // 5. Overflow number [Source 999999999999999999999]
        val val5 = validator.validate("Reference [Source 999999999999999999999].", mockContext)
        assertTrue(val5.validCitations.isEmpty())

        // 6. Non-numeric [Source abc]
        val val6 = validator.validate("Reference [Source abc].", mockContext)
        assertTrue(val6.validCitations.isEmpty())

        // 7. Missing space [Source1]
        val val7 = validator.validate("Reference [Source1].", mockContext)
        assertTrue(val7.validCitations.isEmpty())

        // 8. Lowercase [source 1] (case-sensitive check)
        val val8 = validator.validate("Reference [source 1].", mockContext)
        assertTrue(val8.validCitations.isEmpty())
    }

    private fun createCandidate(id: Long, docName: String, text: String): RerankedSearchResult {
        return RerankedSearchResult(
            chunkId = id,
            documentId = id,
            documentName = docName,
            pageNumber = 1,
            chunkText = text,
            rrfScore = 0.030f,
            finalScore = 0.030f
        )
    }

    private fun createRagSource(index: Int, chunkId: Long, docId: Long, docName: String): RagContextSource {
        return RagContextSource(
            sourceIndex = index,
            chunkId = chunkId,
            documentId = docId,
            documentName = docName,
            pageNumber = 1,
            chunkText = "Sample text for source $index",
            rrfScore = 0.030f,
            finalScore = 0.030f,
            isLowConfidence = false,
            isTruncated = false,
            estimatedTokenCount = 50,
            originalTokenCount = 50
        )
    }
}
