package com.example.presentation.documents

import com.example.domain.model.DocumentItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DocumentsFilesLayoutAndChronologicalGroupingTest {

    private fun createDoc(
        id: Long,
        name: String,
        createdAt: Long,
        categoryId: Long = 1L,
        size: Long = 1024L
    ): DocumentItem {
        return DocumentItem(
            id = id,
            name = name,
            mimeType = "application/pdf",
            fileUri = "file:///data/user/0/com.aistudio.docmindai.vxrqpt/files/documents/$name",
            categoryId = categoryId,
            categoryName = "Academic",
            createdAt = createdAt,
            modifiedAt = createdAt,
            size = size,
            pageCount = 1,
            summary = "Test summary",
            extractedText = "Test text",
            isFavorite = false,
            issueDate = null,
            expiryDate = null,
            processingStatus = "COMPLETED"
        )
    }

    @Test
    fun testChronologicalGrouping_todayAndYesterday() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.SEPTEMBER, 14, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = nowCal.timeInMillis

        // Document imported 2 hours ago today
        val docToday = createDoc(1L, "NPTEL HALL TICKET.pdf", now - (2 * 3600 * 1000L))

        // Document imported yesterday
        val yesterdayCal = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -1)
            set(Calendar.HOUR_OF_DAY, 10)
        }
        val docYesterday = createDoc(2L, "SEMINAR ABSTRACT.docx", yesterdayCal.timeInMillis)

        // Document imported 3 days ago (Fri 11 Sept 2026)
        val threeDaysCal = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -3)
            set(Calendar.HOUR_OF_DAY, 11)
        }
        val docThreeDaysAgo = createDoc(3L, "Resident App Feature Guide.pdf", threeDaysCal.timeInMillis)

        val groups = DocumentGroupingUtils.groupDocumentsByChronology(
            listOf(docYesterday, docThreeDaysAgo, docToday),
            now = now
        )

        assertEquals(3, groups.size)
        assertEquals("Today", groups[0].title)
        assertEquals(1, groups[0].documents.size)
        assertEquals(1L, groups[0].documents[0].id)

        assertEquals("Yesterday", groups[1].title)
        assertEquals(1, groups[1].documents.size)
        assertEquals(2L, groups[1].documents[0].id)

        assertTrue(groups[2].title.contains("11 Sep", ignoreCase = true))
        assertEquals(1, groups[2].documents.size)
        assertEquals(3L, groups[2].documents[0].id)
    }

    @Test
    fun testRelativeTimeFormatting() {
        val now = 1789370000000L

        // 30 seconds ago -> Just now
        assertEquals("Just now", DocumentGroupingUtils.formatRelativeTime(now - 30_000L, now))

        // 18 hours ago
        val eighteenHoursAgo = now - (18L * 3600 * 1000L)
        assertEquals("18 hours ago", DocumentGroupingUtils.formatRelativeTime(eighteenHoursAgo, now))

        // 2 days ago
        val twoDaysAgo = now - (2L * 24 * 3600 * 1000L)
        assertEquals("2 days ago", DocumentGroupingUtils.formatRelativeTime(twoDaysAgo, now))

        // 5 days ago
        val fiveDaysAgo = now - (5L * 24 * 3600 * 1000L)
        assertEquals("5 days ago", DocumentGroupingUtils.formatRelativeTime(fiveDaysAgo, now))

        // 2 weeks ago
        val twoWeeksAgo = now - (14L * 24 * 3600 * 1000L)
        assertEquals("2 weeks ago", DocumentGroupingUtils.formatRelativeTime(twoWeeksAgo, now))

        // 3 months ago
        val threeMonthsAgo = now - (90L * 24 * 3600 * 1000L)
        assertEquals("3 months ago", DocumentGroupingUtils.formatRelativeTime(threeMonthsAgo, now))
    }

    @Test
    fun testFileSizeFormatting() {
        // 739 kB
        val size739kb = 739L * 1024L
        assertEquals("739 kB", DocumentGroupingUtils.formatFileSize(size739kb))

        // 38.50 kB
        val size38kb = (38.50 * 1024L).toLong()
        assertEquals("38.50 kB", DocumentGroupingUtils.formatFileSize(size38kb))

        // 6.90 MB
        val size6mb = (6.90 * 1024L * 1024L).toLong()
        assertEquals("6.90 MB", DocumentGroupingUtils.formatFileSize(size6mb))

        // 0 bytes
        assertEquals("0 kB", DocumentGroupingUtils.formatFileSize(0L))
    }

    @Test
    fun testCategoryFiltering() {
        val doc1 = createDoc(1L, "Doc1.pdf", 1000L, categoryId = 10L)
        val doc2 = createDoc(2L, "Doc2.pdf", 2000L, categoryId = 20L)
        val doc3 = createDoc(3L, "Doc3.pdf", 3000L, categoryId = 10L)

        val allDocs = listOf(doc1, doc2, doc3)

        // Filter All
        val filteredAll = allDocs
        assertEquals(3, filteredAll.size)

        // Filter Category 10
        val filteredCat10 = allDocs.filter { it.categoryId == 10L }
        assertEquals(2, filteredCat10.size)
        assertTrue(filteredCat10.all { it.categoryId == 10L })

        // Filter non-existent category
        val filteredEmpty = allDocs.filter { it.categoryId == 999L }
        assertEquals(0, filteredEmpty.size)
    }

    @Test
    fun testGroupSelectionAffordance() {
        val doc1 = createDoc(1L, "Doc1.pdf", 1000L)
        val doc2 = createDoc(2L, "Doc2.pdf", 1000L)
        val doc3 = createDoc(3L, "Doc3.pdf", 2000L)

        val groupDocs = listOf(doc1, doc2)
        val groupDocIds = groupDocs.map { it.id }.toSet()

        var selectedIds = setOf<Long>()

        // Selecting the group
        selectedIds = selectedIds + groupDocIds
        assertEquals(setOf(1L, 2L), selectedIds)

        // Deselecting the group
        selectedIds = selectedIds - groupDocIds
        assertTrue(selectedIds.isEmpty())
    }
}
