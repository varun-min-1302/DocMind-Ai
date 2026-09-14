package com.example.retrieval

import com.example.data.retrieval.CitationValidator
import com.example.data.retrieval.CitationValidatorImpl
import com.example.domain.model.RagContext
import com.example.domain.model.RagContextSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CitationValidatorTest {

    private lateinit var validator: CitationValidator

    @Before
    fun setUp() {
        validator = CitationValidatorImpl()
    }

    private fun createTestContext(
        sources: List<RagContextSource> = listOf(
            RagContextSource(
                sourceIndex = 1,
                chunkId = 101L,
                documentId = 10L,
                documentName = "Financial_Report.pdf",
                pageNumber = 3,
                chunkText = "Q3 revenue grew by 14.2% reaching $4.2B.",
                rrfScore = 0.85f,
                finalScore = 0.90f,
                isLowConfidence = false
            ),
            RagContextSource(
                sourceIndex = 2,
                chunkId = 205L,
                documentId = 11L,
                documentName = "Contract_Agreement.pdf",
                pageNumber = 7,
                chunkText = "The term of this lease agreement expires on June 30, 2028.",
                rrfScore = 0.75f,
                finalScore = 0.80f,
                isLowConfidence = false
            ),
            RagContextSource(
                sourceIndex = 3,
                chunkId = 310L,
                documentId = 10L,
                documentName = "Financial_Report.pdf",
                pageNumber = 12,
                chunkText = "Operating income reached $820M with strong cash flow.",
                rrfScore = 0.65f,
                finalScore = 0.70f,
                isLowConfidence = false
            )
        )
    ): RagContext {
        return RagContext(
            query = "What is the revenue and agreement term?",
            sources = sources,
            formattedContext = "...",
            estimatedTokenCount = 150,
            maxTokenBudget = 2500
        )
    }

    @Test
    fun `basic parsing - single citation`() {
        val context = createTestContext()
        val result = validator.validate("Revenue grew significantly [Source 1].", context)

        assertEquals(1, result.validCitations.size)
        assertEquals(1, result.validCitations.first().sourceIndex)
        assertEquals(101L, result.validCitations.first().chunkId)
        assertEquals(1, result.occurrences.size)
        assertTrue(result.invalidSourceIndices.isEmpty())
    }

    @Test
    fun `basic parsing - multiple citations`() {
        val context = createTestContext()
        val result = validator.validate("Revenue grew [Source 1] and lease ends in 2028 [Source 2].", context)

        assertEquals(listOf(1, 2), result.validCitations.map { it.sourceIndex })
        assertEquals(listOf(1, 2), result.occurrences.map { it.sourceIndex })
        assertTrue(result.invalidSourceIndices.isEmpty())
    }

    @Test
    fun `basic parsing - repeated citation preserves occurrences and deduplicates persisted`() {
        val context = createTestContext()
        val result = validator.validate("[Source 1] some details [Source 2] more details [Source 1]", context)

        assertEquals(listOf(1, 2, 1), result.occurrences.map { it.sourceIndex })
        assertEquals(listOf(1, 2), result.validCitations.map { it.sourceIndex })
        assertTrue(result.invalidSourceIndices.isEmpty())
    }

    @Test
    fun `invalid syntax rejection - unsupported formats are not parsed`() {
        val context = createTestContext()

        val invalidSnippets = listOf(
            "[Source]",
            "[Source X]",
            "[source 1]",
            "[Sources 1]",
            "(Source 1)",
            "Source 1",
            "[Source -1]",
            "[Source 1.5]"
        )

        for (snippet in invalidSnippets) {
            val result = validator.validate("Test answer containing $snippet in text.", context)
            assertTrue("Expected no valid citations for '$snippet'", result.validCitations.isEmpty())
            assertTrue("Expected no occurrences for '$snippet'", result.occurrences.isEmpty())
        }
    }

    @Test
    fun `validation against authoritative sources maps metadata accurately`() {
        val sources = listOf(
            RagContextSource(
                sourceIndex = 1,
                chunkId = 10L,
                documentId = 100L,
                documentName = "Doc1.pdf",
                pageNumber = 1,
                chunkText = "Chunk text 1",
                rrfScore = 0.5f,
                finalScore = 0.5f,
                isLowConfidence = false
            ),
            RagContextSource(
                sourceIndex = 2,
                chunkId = 20L,
                documentId = 200L,
                documentName = "Doc2.pdf",
                pageNumber = 2,
                chunkText = "Chunk text 2",
                rrfScore = 0.5f,
                finalScore = 0.5f,
                isLowConfidence = false
            ),
            RagContextSource(
                sourceIndex = 3,
                chunkId = 30L,
                documentId = 300L,
                documentName = "Doc3.pdf",
                pageNumber = 3,
                chunkText = "Chunk text 3",
                rrfScore = 0.5f,
                finalScore = 0.5f,
                isLowConfidence = false
            )
        )
        val context = createTestContext(sources)
        val result = validator.validate("Something [Source 2].", context)

        assertEquals(1, result.validCitations.size)
        val citation = result.validCitations.first()
        assertEquals(2, citation.sourceIndex)
        assertEquals(20L, citation.chunkId)
        assertEquals(200L, citation.documentId)
        assertEquals("Doc2.pdf", citation.documentName)
        assertEquals(2, citation.pageNumber)
        assertEquals("Chunk text 2", citation.snippetText)
    }

    @Test
    fun `hallucinated source - rejected and flagged in invalid list`() {
        val context = createTestContext()
        val result = validator.validate("Something [Source 99].", context)

        assertTrue(result.validCitations.isEmpty())
        assertEquals(listOf(99), result.invalidSourceIndices)
        assertEquals("Something.", result.cleanedAnswer)
    }

    @Test
    fun `source index 0 - rejected as invalid citation`() {
        val context = createTestContext()
        val result = validator.validate("Information from [Source 0].", context)

        assertTrue(result.validCitations.isEmpty())
        assertEquals(listOf(0), result.invalidSourceIndices)
        assertEquals("Information from.", result.cleanedAnswer)
    }

    @Test
    fun `mixed valid and invalid citations - valid kept, invalid cleaned`() {
        val context = createTestContext()
        val result = validator.validate(
            "Fact A [Source 1]. Fact B [Source 99]. Fact C [Source 3].",
            context
        )

        assertEquals(listOf(1, 3), result.validCitations.map { it.sourceIndex })
        assertEquals(listOf(99), result.invalidSourceIndices)
        assertEquals("Fact A [Source 1]. Fact B. Fact C [Source 3].", result.cleanedAnswer)
    }

    @Test
    fun `duplicate citations - deduplicated in valid list but preserved in occurrences`() {
        val context = createTestContext()
        val result = validator.validate("Fact [Source 2]. Another fact [Source 2].", context)

        assertEquals(listOf(2, 2), result.occurrences.map { it.sourceIndex })
        assertEquals(listOf(2), result.validCitations.map { it.sourceIndex })
    }

    @Test
    fun `no citations in generated text - returns empty list without inventing sources`() {
        val context = createTestContext()
        val result = validator.validate("There is not enough evidence to answer this question.", context)

        assertTrue(result.validCitations.isEmpty())
        assertTrue(result.invalidSourceIndices.isEmpty())
        assertTrue(result.occurrences.isEmpty())
        assertEquals("There is not enough evidence to answer this question.", result.cleanedAnswer)
    }

    @Test
    fun `source metadata mapping - all fields derived strictly from authoritative source`() {
        val source = RagContextSource(
            sourceIndex = 2,
            chunkId = 123L,
            documentId = 456L,
            documentName = "Actual Document.pdf",
            pageNumber = 7,
            chunkText = "Actual evidence text",
            rrfScore = 0.88f,
            finalScore = 0.92f,
            isLowConfidence = false
        )
        val context = createTestContext(listOf(source))
        val result = validator.validate("Answer [Source 2]", context)

        assertEquals(1, result.validCitations.size)
        val citation = result.validCitations.single()
        assertEquals(2, citation.sourceIndex)
        assertEquals(123L, citation.chunkId)
        assertEquals(456L, citation.documentId)
        assertEquals("Actual Document.pdf", citation.documentName)
        assertEquals(7, citation.pageNumber)
        assertEquals("Actual evidence text", citation.snippetText)
    }

    @Test
    fun `source mapping order - preserves first-appearance order in answer`() {
        val context = createTestContext()
        val result = validator.validate("[Source 3] [Source 1] [Source 3]", context)

        assertEquals(listOf(3, 1), result.validCitations.map { it.sourceIndex })
        assertEquals(listOf(3, 1, 3), result.occurrences.map { it.sourceIndex })
    }

    @Test
    fun `blank or null output handling`() {
        val context = createTestContext()

        val blankInputs = listOf("", "   ", "\n", "\t\n  ", null)
        for (input in blankInputs) {
            val result = validator.validate(input, context)
            assertTrue(result.validCitations.isEmpty())
            assertTrue(result.invalidSourceIndices.isEmpty())
            assertTrue(result.occurrences.isEmpty())
            assertEquals(input.orEmpty(), result.cleanedAnswer)
        }
    }

    @Test
    fun `exact answer preservation - substantive facts and identifiers are not altered`() {
        val context = createTestContext()
        val answer = "The value is 1099-B. [Source 1]"
        val result = validator.validate(answer, context)

        assertEquals("The value is 1099-B. [Source 1]", result.cleanedAnswer)
        assertTrue(result.cleanedAnswer.contains("1099-B"))
    }

    @Test
    fun `adversarial model output - large integer overflow handled safely without crash`() {
        val context = createTestContext()
        val adversarialAnswer = "Adversarial [Source 99999999999999999999999999999999] [Source 1]"

        val result = validator.validate(adversarialAnswer, context)

        assertEquals(listOf(1), result.validCitations.map { it.sourceIndex })
        assertEquals(1, result.validCitations.size)
        assertFalse(result.cleanedAnswer.contains("99999999999999999999999999999999"))
        assertTrue(result.cleanedAnswer.contains("[Source 1]"))
    }
}
