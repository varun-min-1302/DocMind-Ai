package com.example

import com.example.data.ai.LocalAIProvider
import com.example.data.ingestion.PageAwareChunker
import com.example.data.ingestion.PageText
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChunkingAndAiUnitTest {
    @Test
    fun `short text creates one complete chunk`() {
        val chunks = PageAwareChunker.chunk(
            documentId = 1L,
            pageTexts = listOf(PageText(pageNumber = 1, text = "one two three")),
            targetWords = 20,
            overlapWords = 4
        )

        assertEquals(1, chunks.size)
        assertEquals("one two three", chunks.single().chunkText)
    }

    @Test
    fun `empty pages do not create empty chunks`() {
        val chunks = PageAwareChunker.chunk(
            documentId = 1L,
            pageTexts = listOf(
                PageText(pageNumber = 1, text = ""),
                PageText(pageNumber = 2, text = "   "),
                PageText(pageNumber = 3, text = "real text here")
            ),
            targetWords = 20,
            overlapWords = 4
        )

        assertEquals(1, chunks.size)
        assertEquals(3, chunks.single().pageNumber)
    }

    @Test
    fun `multi-page chunking preserves page numbers and ordering`() {
        val chunks = PageAwareChunker.chunk(
            documentId = 42L,
            pageTexts = listOf(
                PageText(pageNumber = 1, text = "alpha beta gamma"),
                PageText(pageNumber = 2, text = "delta epsilon zeta")
            ),
            targetWords = 10,
            overlapWords = 2
        )

        assertEquals(listOf(1, 2), chunks.map { it.pageNumber })
        assertEquals(listOf(0, 1), chunks.map { it.chunkIndex })
    }

    @Test
    fun `large text creates bounded overlapping chunks`() {
        val text = (1..95).joinToString(" ") { "word$it" }

        val chunks = PageAwareChunker.chunk(
            documentId = 7L,
            pageTexts = listOf(PageText(pageNumber = 3, text = text)),
            targetWords = 40,
            overlapWords = 8
        )

        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.chunkText.split(" ").size <= 40 })
        assertTrue(chunks.all { it.pageNumber == 3 })
        assertTrue(chunks.zipWithNext().all { (left, right) -> left.chunkIndex < right.chunkIndex })
    }

    @Test
    fun `overlap keeps tail words from previous chunk`() {
        val chunks = PageAwareChunker.chunk(
            documentId = 9L,
            pageTexts = listOf(PageText(pageNumber = 1, text = (1..30).joinToString(" ") { "w$it" })),
            targetWords = 10,
            overlapWords = 3
        )

        assertEquals(listOf("w8", "w9", "w10"), chunks[1].chunkText.split(" ").take(3))
    }

    @Test
    fun `paragraph whitespace is normalized without losing words`() {
        val chunks = PageAwareChunker.chunk(
            documentId = 10L,
            pageTexts = listOf(PageText(pageNumber = 1, text = "first\n\nsecond\tthird")),
            targetWords = 20,
            overlapWords = 4
        )

        assertEquals("first second third", chunks.single().chunkText)
    }

    @Test
    fun `date extraction is not tied to seeded sample dates`() = runTest {
        val provider = LocalAIProvider()
        val (_, expiryDate) = provider.findImportantDates(
            "Membership notice. Renewal due date: March 4, 2027. Keep this for records."
        )

        assertTrue(expiryDate != null)
    }
}
