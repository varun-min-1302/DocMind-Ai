package com.example.retrieval

import com.example.data.retrieval.QueryPreprocessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryPreprocessorTest {

    @Test
    fun `empty query returns blank result`() {
        val res = QueryPreprocessor.process("")
        assertTrue(res.isBlank)
        assertEquals("", res.normalizedQuery)
        assertTrue(res.tokens.isEmpty())
    }

    @Test
    fun `whitespace query returns blank result`() {
        val res = QueryPreprocessor.process("   ")
        assertTrue(res.isBlank)
        assertEquals("", res.normalizedQuery)
        assertTrue(res.tokens.isEmpty())
    }

    @Test
    fun `tabs and newlines return blank result`() {
        val res = QueryPreprocessor.process("\t\n  \r\n \t")
        assertTrue(res.isBlank)
        assertEquals("", res.normalizedQuery)
        assertTrue(res.tokens.isEmpty())
    }

    @Test
    fun `leading and trailing spaces are trimmed`() {
        val res = QueryPreprocessor.process("   annual insurance premium   ")
        assertFalse(res.isBlank)
        assertEquals("annual insurance premium", res.normalizedQuery)
        assertEquals(listOf("annual", "insurance", "premium"), res.tokens)
    }

    @Test
    fun `repeated internal spaces and newlines are collapsed to single space`() {
        val res = QueryPreprocessor.process("machine    learning \n\t  deep \r\n   neural   networks")
        assertFalse(res.isBlank)
        assertEquals("machine learning deep neural networks", res.normalizedQuery)
        assertEquals(listOf("machine", "learning", "deep", "neural", "networks"), res.tokens)
    }

    @Test
    fun `technical terms with hyphens and dots are preserved in tokens`() {
        val res = QueryPreprocessor.process("model all-MiniLM-L6-v2 architecture")
        assertFalse(res.isBlank)
        assertEquals("model all-MiniLM-L6-v2 architecture", res.normalizedQuery)
        assertTrue(res.tokens.contains("all-MiniLM-L6-v2"))
    }

    @Test
    fun `numbers and alphanumeric forms are preserved`() {
        val res = QueryPreprocessor.process("Tax Form 1099-MISC section 42")
        assertFalse(res.isBlank)
        assertEquals("Tax Form 1099-MISC section 42", res.normalizedQuery)
        assertTrue(res.tokens.contains("1099-MISC"))
        assertTrue(res.tokens.contains("42"))
    }

    @Test
    fun `dates with slashes or hyphens are preserved`() {
        val res = QueryPreprocessor.process("Contract dated 2026-09-13 or 15/10/2026")
        assertFalse(res.isBlank)
        assertEquals("Contract dated 2026-09-13 or 15/10/2026", res.normalizedQuery)
        assertTrue(res.tokens.contains("2026-09-13"))
        assertTrue(res.tokens.contains("15/10/2026"))
    }

    @Test
    fun `mixed case is preserved in normalizedQuery`() {
        val res = QueryPreprocessor.process("  InSuRaNcE   PoLiCy   ")
        assertFalse(res.isBlank)
        assertEquals("InSuRaNcE PoLiCy", res.normalizedQuery)
        assertEquals(listOf("InSuRaNcE", "PoLiCy"), res.tokens)
    }

    @Test
    fun `punctuation symbols are separated cleanly without destroying terms`() {
        val res = QueryPreprocessor.process("What is the rent? (Due: Oct 1st!)")
        assertFalse(res.isBlank)
        assertEquals("What is the rent? (Due: Oct 1st!)", res.normalizedQuery)
        assertTrue(res.tokens.contains("rent"))
        assertTrue(res.tokens.contains("Due"))
        assertTrue(res.tokens.contains("Oct"))
        assertTrue(res.tokens.contains("1st"))
    }

    @Test
    fun `null query handled safely`() {
        val res = QueryPreprocessor.process(null)
        assertTrue(res.isBlank)
        assertEquals("", res.normalizedQuery)
        assertTrue(res.tokens.isEmpty())
    }
}
