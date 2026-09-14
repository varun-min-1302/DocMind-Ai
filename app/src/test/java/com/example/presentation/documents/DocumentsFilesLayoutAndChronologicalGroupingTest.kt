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

    @Test
    fun testGroupDocuments_dateDesc() {
        val doc1 = createDoc(1L, "Old.pdf", 1000L)
        val doc2 = createDoc(2L, "Newest.pdf", 3000L)
        val doc3 = createDoc(3L, "Middle.pdf", 2000L)

        val groups = DocumentGroupingUtils.groupDocuments(
            listOf(doc1, doc2, doc3),
            DocumentSortOrder.DATE_DESC
        )
        val flattenedDocs = groups.flatMap { it.documents }
        assertEquals(listOf(2L, 3L, 1L), flattenedDocs.map { it.id })
    }

    @Test
    fun testGroupDocuments_dateAsc() {
        val doc1 = createDoc(1L, "Old.pdf", 1000L)
        val doc2 = createDoc(2L, "Newest.pdf", 3000L)
        val doc3 = createDoc(3L, "Middle.pdf", 2000L)

        val groups = DocumentGroupingUtils.groupDocuments(
            listOf(doc2, doc1, doc3),
            DocumentSortOrder.DATE_ASC
        )
        val flattenedDocs = groups.flatMap { it.documents }
        assertEquals(listOf(1L, 3L, 2L), flattenedDocs.map { it.id })
    }

    @Test
    fun testGroupDocuments_nameAsc() {
        val docZ = createDoc(1L, "Zebra.pdf", 1000L)
        val docA = createDoc(2L, "Alpha.pdf", 2000L)
        val docM = createDoc(3L, "Mango.pdf", 3000L)

        val groups = DocumentGroupingUtils.groupDocuments(
            listOf(docZ, docA, docM),
            DocumentSortOrder.NAME_ASC
        )
        val flattenedDocs = groups.flatMap { it.documents }
        assertEquals(listOf("Alpha.pdf", "Mango.pdf", "Zebra.pdf"), flattenedDocs.map { it.name })
        assertEquals(listOf("A", "M", "Z"), groups.map { it.title })
    }

    @Test
    fun testGroupDocuments_nameDesc() {
        val docZ = createDoc(1L, "Zebra.pdf", 1000L)
        val docA = createDoc(2L, "Alpha.pdf", 2000L)
        val docM = createDoc(3L, "Mango.pdf", 3000L)

        val groups = DocumentGroupingUtils.groupDocuments(
            listOf(docA, docZ, docM),
            DocumentSortOrder.NAME_DESC
        )
        val flattenedDocs = groups.flatMap { it.documents }
        assertEquals(listOf("Zebra.pdf", "Mango.pdf", "Alpha.pdf"), flattenedDocs.map { it.name })
        assertEquals(listOf("Z", "M", "A"), groups.map { it.title })
    }

    @Test
    fun testGroupDocuments_sizeDesc() {
        val docSmall = createDoc(1L, "Small.pdf", 1000L, size = 50 * 1024L) // 50 kB
        val docLarge = createDoc(2L, "Large.pdf", 2000L, size = 5 * 1024 * 1024L) // 5 MB
        val docMedium = createDoc(3L, "Medium.pdf", 3000L, size = 500 * 1024L) // 500 kB
        val docVLarge = createDoc(4L, "VLarge.pdf", 4000L, size = 25 * 1024 * 1024L) // 25 MB

        val groups = DocumentGroupingUtils.groupDocuments(
            listOf(docSmall, docLarge, docMedium, docVLarge),
            DocumentSortOrder.SIZE_DESC
        )
        val flattenedDocs = groups.flatMap { it.documents }
        assertEquals(listOf(4L, 2L, 3L, 1L), flattenedDocs.map { it.id })
    }

    @Test
    fun testGroupDocuments_sizeAsc() {
        val docSmall = createDoc(1L, "Small.pdf", 1000L, size = 50 * 1024L)
        val docLarge = createDoc(2L, "Large.pdf", 2000L, size = 5 * 1024 * 1024L)
        val docMedium = createDoc(3L, "Medium.pdf", 3000L, size = 500 * 1024L)
        val docVLarge = createDoc(4L, "VLarge.pdf", 4000L, size = 25 * 1024 * 1024L)

        val groups = DocumentGroupingUtils.groupDocuments(
            listOf(docVLarge, docLarge, docMedium, docSmall),
            DocumentSortOrder.SIZE_ASC
        )
        val flattenedDocs = groups.flatMap { it.documents }
        assertEquals(listOf(1L, 3L, 2L, 4L), flattenedDocs.map { it.id })
    }
}
