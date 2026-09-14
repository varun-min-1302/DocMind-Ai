package com.example.presentation.documents

import com.example.domain.model.DocumentItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Represents a section holding documents grouped by date, name, or size.
 */
data class DateGroup(
    val title: String,              // e.g. "Today", "Yesterday", "Sat 12 Sept", "A", "Large"
    val dateStartMillis: Long = 0L, // Midnight timestamp representing the day (or 0L if not date)
    val monthYearLabel: String? = null, // e.g. "Sept 2026", "A–Z", "File Size"
    val documents: List<DocumentItem>,
    val groupKey: String = "group_${dateStartMillis}_$title"
)

object DocumentGroupingUtils {

    /**
     * Groups documents according to the specified sort order:
     * - DATE_DESC: Day buckets descending (Today, Yesterday, ...)
     * - DATE_ASC: Day buckets ascending (oldest dates first, up to Today)
     * - NAME_ASC: Alphabetical letter buckets A–Z
     * - NAME_DESC: Reverse alphabetical letter buckets Z–A
     * - SIZE_DESC: File size tiers largest first
     * - SIZE_ASC: File size tiers smallest first
     */
    fun groupDocuments(
        documents: List<DocumentItem>,
        sortOrder: DocumentSortOrder = DocumentSortOrder.DATE_DESC,
        now: Long = System.currentTimeMillis()
    ): List<DateGroup> {
        if (documents.isEmpty()) return emptyList()

        return when (sortOrder) {
            DocumentSortOrder.DATE_DESC -> groupDocumentsByChronology(documents, now)

            DocumentSortOrder.DATE_ASC -> {
                val nowCal = Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val todayStart = nowCal.timeInMillis
                val currentYear = nowCal.get(Calendar.YEAR)

                val yesterdayCal = Calendar.getInstance().apply {
                    timeInMillis = todayStart
                    add(Calendar.DAY_OF_YEAR, -1)
                }
                val yesterdayStart = yesterdayCal.timeInMillis

                val dayFormatCurrentYear = SimpleDateFormat("EEE dd MMM", Locale.ENGLISH)
                val dayFormatPastYear = SimpleDateFormat("EEE dd MMM yyyy", Locale.ENGLISH)
                val monthYearFormat = SimpleDateFormat("MMM yyyy", Locale.ENGLISH)

                val sortedDocs = documents.sortedWith(
                    compareBy<DocumentItem> {
                        if (it.createdAt > 0) it.createdAt else it.modifiedAt
                    }.thenBy { it.name.lowercase(Locale.ROOT) }
                )

                val groupedMap = LinkedHashMap<Long, MutableList<DocumentItem>>()
                for (doc in sortedDocs) {
                    val ts = if (doc.createdAt > 0) doc.createdAt else doc.modifiedAt
                    val docCal = Calendar.getInstance().apply {
                        timeInMillis = if (ts > 0) ts else now
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val dayStart = docCal.timeInMillis
                    groupedMap.getOrPut(dayStart) { mutableListOf() }.add(doc)
                }

                val sortedDays = groupedMap.keys.sorted()
                sortedDays.map { dayStart ->
                    val docs = groupedMap[dayStart] ?: emptyList()
                    val groupCal = Calendar.getInstance().apply { timeInMillis = dayStart }
                    val groupYear = groupCal.get(Calendar.YEAR)
                    val dateObj = Date(dayStart)

                    val title = when (dayStart) {
                        todayStart -> "Today"
                        yesterdayStart -> "Yesterday"
                        else -> {
                            if (groupYear == currentYear) {
                                dayFormatCurrentYear.format(dateObj)
                            } else {
                                dayFormatPastYear.format(dateObj)
                            }
                        }
                    }

                    val monthYearLabel = monthYearFormat.format(dateObj)

                    DateGroup(
                        title = title,
                        dateStartMillis = dayStart,
                        monthYearLabel = monthYearLabel,
                        documents = docs,
                        groupKey = "group_${dayStart}_$title"
                    )
                }
            }

            DocumentSortOrder.NAME_ASC -> {
                val sortedDocs = documents.sortedBy { it.name.lowercase(Locale.ROOT) }
                val groupedMap = LinkedHashMap<String, MutableList<DocumentItem>>()
                for (doc in sortedDocs) {
                    val firstChar = doc.name.firstOrNull()?.uppercaseChar() ?: '#'
                    val bucket = if (firstChar in 'A'..'Z') firstChar.toString() else "#"
                    groupedMap.getOrPut(bucket) { mutableListOf() }.add(doc)
                }

                groupedMap.map { (bucket, docs) ->
                    DateGroup(
                        title = bucket,
                        dateStartMillis = 0L,
                        monthYearLabel = "A–Z",
                        documents = docs,
                        groupKey = "group_name_$bucket"
                    )
                }
            }

            DocumentSortOrder.NAME_DESC -> {
                val sortedDocs = documents.sortedByDescending { it.name.lowercase(Locale.ROOT) }
                val groupedMap = LinkedHashMap<String, MutableList<DocumentItem>>()
                for (doc in sortedDocs) {
                    val firstChar = doc.name.firstOrNull()?.uppercaseChar() ?: '#'
                    val bucket = if (firstChar in 'A'..'Z') firstChar.toString() else "#"
                    groupedMap.getOrPut(bucket) { mutableListOf() }.add(doc)
                }

                groupedMap.map { (bucket, docs) ->
                    DateGroup(
                        title = bucket,
                        dateStartMillis = 0L,
                        monthYearLabel = "Z–A",
                        documents = docs,
                        groupKey = "group_name_$bucket"
                    )
                }
            }

            DocumentSortOrder.SIZE_DESC -> {
                val sortedDocs = documents.sortedByDescending { it.size }
                val tierVeryLarge = mutableListOf<DocumentItem>()
                val tierLarge = mutableListOf<DocumentItem>()
                val tierMedium = mutableListOf<DocumentItem>()
                val tierSmall = mutableListOf<DocumentItem>()

                for (doc in sortedDocs) {
                    when {
                        doc.size >= 10 * 1024 * 1024L -> tierVeryLarge.add(doc)
                        doc.size >= 1024 * 1024L -> tierLarge.add(doc)
                        doc.size >= 100 * 1024L -> tierMedium.add(doc)
                        else -> tierSmall.add(doc)
                    }
                }

                val groups = mutableListOf<DateGroup>()
                if (tierVeryLarge.isNotEmpty()) {
                    groups.add(DateGroup("Very Large (> 10 MB)", 0L, "File Size", tierVeryLarge, "group_size_vlarge"))
                }
                if (tierLarge.isNotEmpty()) {
                    groups.add(DateGroup("Large (1 MB – 10 MB)", 0L, "File Size", tierLarge, "group_size_large"))
                }
                if (tierMedium.isNotEmpty()) {
                    groups.add(DateGroup("Medium (100 kB – 1 MB)", 0L, "File Size", tierMedium, "group_size_medium"))
                }
                if (tierSmall.isNotEmpty()) {
                    groups.add(DateGroup("Small (< 100 kB)", 0L, "File Size", tierSmall, "group_size_small"))
                }
                groups
            }

            DocumentSortOrder.SIZE_ASC -> {
                val sortedDocs = documents.sortedBy { it.size }
                val tierVeryLarge = mutableListOf<DocumentItem>()
                val tierLarge = mutableListOf<DocumentItem>()
                val tierMedium = mutableListOf<DocumentItem>()
                val tierSmall = mutableListOf<DocumentItem>()

                for (doc in sortedDocs) {
                    when {
                        doc.size < 100 * 1024L -> tierSmall.add(doc)
                        doc.size < 1024 * 1024L -> tierMedium.add(doc)
                        doc.size < 10 * 1024 * 1024L -> tierLarge.add(doc)
                        else -> tierVeryLarge.add(doc)
                    }
                }

                val groups = mutableListOf<DateGroup>()
                if (tierSmall.isNotEmpty()) {
                    groups.add(DateGroup("Small (< 100 kB)", 0L, "File Size", tierSmall, "group_size_small"))
                }
                if (tierMedium.isNotEmpty()) {
                    groups.add(DateGroup("Medium (100 kB – 1 MB)", 0L, "File Size", tierMedium, "group_size_medium"))
                }
                if (tierLarge.isNotEmpty()) {
                    groups.add(DateGroup("Large (1 MB – 10 MB)", 0L, "File Size", tierLarge, "group_size_large"))
                }
                if (tierVeryLarge.isNotEmpty()) {
                    groups.add(DateGroup("Very Large (> 10 MB)", 0L, "File Size", tierVeryLarge, "group_size_vlarge"))
                }
                groups
            }
        }
    }

    /**
     * Groups documents into chronological day buckets based on their canonical createdAt timestamp (falling back to modifiedAt).
     * Buckets are returned descending by date (most recent first).
     * Documents inside each bucket are ordered descending by timestamp.
     */
    fun groupDocumentsByChronology(
        documents: List<DocumentItem>,
        now: Long = System.currentTimeMillis()
    ): List<DateGroup> {
        if (documents.isEmpty()) return emptyList()

        val nowCal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = nowCal.timeInMillis
        val currentYear = nowCal.get(Calendar.YEAR)

        val yesterdayCal = Calendar.getInstance().apply {
            timeInMillis = todayStart
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val yesterdayStart = yesterdayCal.timeInMillis

        val dayFormatCurrentYear = SimpleDateFormat("EEE dd MMM", Locale.ENGLISH)
        val dayFormatPastYear = SimpleDateFormat("EEE dd MMM yyyy", Locale.ENGLISH)
        val monthYearFormat = SimpleDateFormat("MMM yyyy", Locale.ENGLISH)

        // Sort documents by canonical timestamp descending
        val sortedDocs = documents.sortedWith(
            compareByDescending<DocumentItem> {
                if (it.createdAt > 0) it.createdAt else it.modifiedAt
            }.thenBy { it.name.lowercase(Locale.ROOT) }
        )

        val groupedMap = LinkedHashMap<Long, MutableList<DocumentItem>>()

        for (doc in sortedDocs) {
            val ts = if (doc.createdAt > 0) doc.createdAt else doc.modifiedAt
            val docCal = Calendar.getInstance().apply {
                timeInMillis = if (ts > 0) ts else now
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val dayStart = docCal.timeInMillis
            groupedMap.getOrPut(dayStart) { mutableListOf() }.add(doc)
        }

        return groupedMap.map { (dayStart, docs) ->
            val groupCal = Calendar.getInstance().apply { timeInMillis = dayStart }
            val groupYear = groupCal.get(Calendar.YEAR)
            val dateObj = Date(dayStart)

            val title = when (dayStart) {
                todayStart -> "Today"
                yesterdayStart -> "Yesterday"
                else -> {
                    if (groupYear == currentYear) {
                        dayFormatCurrentYear.format(dateObj)
                    } else {
                        dayFormatPastYear.format(dateObj)
                    }
                }
            }

            val monthYearLabel = monthYearFormat.format(dateObj)

            DateGroup(
                title = title,
                dateStartMillis = dayStart,
                monthYearLabel = monthYearLabel,
                documents = docs,
                groupKey = "group_${dayStart}_$title"
            )
        }
    }

    /**
     * Formats a document's timestamp into a human-readable relative time string matching Files by Google:
     * e.g. "18 hours ago", "2 days ago", "5 days ago", "2 weeks ago".
     */
    fun formatRelativeTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
        if (timestamp <= 0) return "Unknown date"
        val diffMs = now - timestamp

        if (diffMs < 0) return "Just now"

        val seconds = diffMs / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        val days = hours / 24
        val weeks = days / 7
        val months = days / 30
        val years = days / 365

        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> if (minutes == 1L) "1 minute ago" else "$minutes minutes ago"
            hours < 24 -> if (hours == 1L) "1 hour ago" else "$hours hours ago"
            days < 7 -> if (days == 1L) "1 day ago" else "$days days ago"
            weeks < 4 -> if (weeks == 1L) "1 week ago" else "$weeks weeks ago"
            months < 12 -> if (months == 1L) "1 month ago" else "$months months ago"
            else -> if (years == 1L) "1 year ago" else "$years years ago"
        }
    }

    /**
     * Formats file size in bytes to clean representation matching the screenshot (e.g. 739 kB, 38.50 kB, 6.90 MB).
     */
    fun formatFileSize(sizeBytes: Long): String {
        if (sizeBytes <= 0) return "0 kB"
        val kb = sizeBytes / 1024.0
        return when {
            kb < 100 -> "%.2f kB".format(Locale.US, kb)
            kb < 1024 -> "%.0f kB".format(Locale.US, kb)
            else -> {
                val mb = kb / 1024.0
                if (mb < 100) "%.2f MB".format(Locale.US, mb) else "%.1f MB".format(Locale.US, mb)
            }
        }
    }
}
