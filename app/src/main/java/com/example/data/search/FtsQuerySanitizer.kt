package com.example.data.search

/**
 * Sanitizes and formats user input queries for safe SQLite FTS4 execution.
 * Prevents SQL syntax errors caused by unescaped operators, punctuation, or empty queries.
 */
object FtsQuerySanitizer {

    /**
     * Sanitizes [rawQuery] for FTS4 MATCH operator.
     * Returns null if the query contains no searchable alphanumeric tokens.
     */
    fun sanitize(rawQuery: String): String? {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return null

        val isExplicitPhrase = trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length > 2

        // Extract alphanumeric tokens (supporting Unicode letters and digits)
        val tokens = trimmed
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.isNotBlank() }

        if (tokens.isEmpty()) return null

        return if (isExplicitPhrase) {
            "\"${tokens.joinToString(" ")}\""
        } else {
            // Append prefix wildcards for responsive prefix matching in FTS4
            tokens.joinToString(" ") { "$it*" }
        }
    }
}
