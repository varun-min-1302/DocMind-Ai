package com.example.presentation.home

import com.example.domain.model.DocumentItem
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeScreenUnitTest {

    private fun createDoc(
        id: Long,
        name: String,
        mimeType: String,
        categoryId: Long = 1L
    ): DocumentItem {
        return DocumentItem(
            id = id,
            name = name,
            mimeType = mimeType,
            fileUri = "file:///dummy/$name",
            categoryId = categoryId,
            categoryName = "General",
            createdAt = System.currentTimeMillis(),
            modifiedAt = System.currentTimeMillis(),
            size = 1024L,
            pageCount = 1,
            summary = "Summary",
            extractedText = "Extracted text content",
            isFavorite = false,
            isArchived = false,
            issueDate = null,
            expiryDate = null,
            processingStatus = "COMPLETED"
        )
    }

    @Test
    fun testEmptyVaultTypeCounts_areAllZero() {
        val emptyDocs = emptyList<DocumentItem>()

        val totalAll = emptyDocs.size
        val pdfCount = emptyDocs.count { it.mimeType.contains("pdf", ignoreCase = true) }
        val notesCount = emptyDocs.count {
            it.mimeType.contains("text", ignoreCase = true) ||
                    it.mimeType.contains("markdown", ignoreCase = true) ||
                    it.name.endsWith(".txt", ignoreCase = true) ||
                    it.name.endsWith(".md", ignoreCase = true)
        }
        val imagesCount = emptyDocs.count { it.mimeType.startsWith("image/", ignoreCase = true) }
        val othersCount = emptyDocs.count {
            !it.mimeType.contains("pdf", ignoreCase = true) &&
                    !it.mimeType.contains("text", ignoreCase = true) &&
                    !it.mimeType.contains("markdown", ignoreCase = true) &&
                    !it.mimeType.startsWith("image/", ignoreCase = true)
        }

        assertEquals(0, totalAll)
        assertEquals(0, pdfCount)
        assertEquals(0, notesCount)
        assertEquals(0, imagesCount)
        assertEquals(0, othersCount)
    }

    @Test
    fun testPopulatedVaultTypeCounts_matchRealDocumentTypes() {
        val docs = listOf(
            createDoc(1L, "contract.pdf", "application/pdf"),
            createDoc(2L, "report.pdf", "application/pdf"),
            createDoc(3L, "meeting_notes.txt", "text/plain"),
            createDoc(4L, "readme.md", "text/markdown"),
            createDoc(5L, "scan_receipt.jpg", "image/jpeg"),
            createDoc(6L, "diagram.png", "image/png"),
            createDoc(7L, "spreadsheet.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
        )

        val totalAll = docs.size
        val pdfCount = docs.count { it.mimeType.contains("pdf", ignoreCase = true) }
        val notesCount = docs.count {
            it.mimeType.contains("text", ignoreCase = true) ||
                    it.mimeType.contains("markdown", ignoreCase = true) ||
                    it.name.endsWith(".txt", ignoreCase = true) ||
                    it.name.endsWith(".md", ignoreCase = true)
        }
        val imagesCount = docs.count { it.mimeType.startsWith("image/", ignoreCase = true) }
        val othersCount = docs.count {
            !it.mimeType.contains("pdf", ignoreCase = true) &&
                    !it.mimeType.contains("text", ignoreCase = true) &&
                    !it.mimeType.contains("markdown", ignoreCase = true) &&
                    !it.mimeType.startsWith("image/", ignoreCase = true)
        }

        assertEquals(7, totalAll)
        assertEquals(2, pdfCount)
        assertEquals(2, notesCount)
        assertEquals(2, imagesCount)
        assertEquals(1, othersCount)
    }
}
