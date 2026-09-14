package com.example.data.retrieval

import java.util.Locale

/**
 * Result of query preprocessing.
 */
data class PreprocessedQuery(
    val originalQuery: String,
    val normalizedQuery: String,
    val tokens: List<String>,
    val isBlank: Boolean
)

/**
 * Deterministic, conservative query preprocessing layer for DocMind AI.
 *
 * Performs:
 * - Trimming of leading/trailing whitespace
 * - Collapsing runs of internal whitespace, tabs, and newlines to a single space
 * - Extraction of searchable tokens while preserving technical terms (hyphens, dots, slashes), numbers, dates, and abbreviations
 * - Immediate identification of blank/empty queries to guard downstream inference
 */
object QueryPreprocessor {

    /**
     * Processes [rawQuery] into a normalized form suitable for lexical and semantic retrieval.
     */
    fun process(rawQuery: String?): PreprocessedQuery {
        if (rawQuery == null || rawQuery.isBlank()) {
            return PreprocessedQuery(
                originalQuery = rawQuery ?: "",
                normalizedQuery = "",
                tokens = emptyList(),
                isBlank = true
            )
        }

        // 1. Trim leading and trailing whitespace
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return PreprocessedQuery(
                originalQuery = rawQuery,
                normalizedQuery = "",
                tokens = emptyList(),
                isBlank = true
            )
        }

        // 2. Collapse internal whitespace (spaces, tabs, newlines) into a single space
        val collapsed = trimmed.replace(Regex("\\s+"), " ")

        // 3. Extract meaningful tokens preserving alphanumeric, hyphens, dots, and slashes in technical terms/dates
        val tokens = collapsed
            .split(Regex("[^\\p{L}\\p{N}_\\-./]+"))
            .filter { it.isNotBlank() }

        return PreprocessedQuery(
            originalQuery = rawQuery,
            normalizedQuery = collapsed,
            tokens = tokens,
            isBlank = collapsed.isBlank()
        )
    }
}
