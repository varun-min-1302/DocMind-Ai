package com.example.data.retrieval

import com.example.domain.model.CitationOccurrence
import com.example.domain.model.CitationValidationResult
import com.example.domain.model.RagContext
import com.example.domain.model.ValidatedCitation

/**
 * Authoritative citation parser and validator for DocMind AI.
 *
 * Enforces:
 * 1. Application-authoritative source mapping strictly through [RagContext.sources].
 * 2. Deterministic regex parsing for supported model citation syntax: `[Source N]`.
 * 3. Safe rejection of invalid, hallucinated, or out-of-bounds source references.
 * 4. Removal of invalid citation markers from the generated answer text without altering
 *    substantive factual content.
 * 5. Preservation of unique validated citations in first-occurrence order.
 * 6. Protection against numeric overflow on adversarial model outputs.
 * 7. Zero network, database, or LLM dependencies (pure Kotlin).
 */
interface CitationValidator {
    /**
     * Parses and validates citation markers in [generatedAnswer] against [ragContext].
     *
     * @param generatedAnswer The raw output from the generation engine.
     * @param ragContext The authoritative context used during generation.
     * @return [CitationValidationResult] containing cleaned text, valid citations, and invalid indices.
     */
    fun validate(generatedAnswer: String?, ragContext: RagContext): CitationValidationResult

    companion object {
        val CITATION_REGEX = Regex("""\[Source\s+(\d+)\]""")
    }
}

/**
 * Pure Kotlin implementation of [CitationValidator].
 */
class CitationValidatorImpl : CitationValidator {

    override fun validate(
        generatedAnswer: String?,
        ragContext: RagContext
    ): CitationValidationResult {
        if (generatedAnswer.isNullOrBlank()) {
            return CitationValidationResult(
                cleanedAnswer = generatedAnswer.orEmpty(),
                validCitations = emptyList(),
                invalidSourceIndices = emptyList(),
                occurrences = emptyList()
            )
        }

        val sourceMap = ragContext.sources.associateBy { it.sourceIndex }
        val matches = CitationValidator.CITATION_REGEX.findAll(generatedAnswer).toList()

        if (matches.isEmpty()) {
            return CitationValidationResult(
                cleanedAnswer = generatedAnswer,
                validCitations = emptyList(),
                invalidSourceIndices = emptyList(),
                occurrences = emptyList()
            )
        }

        val occurrences = mutableListOf<CitationOccurrence>()
        val validCitationsOrdered = mutableListOf<ValidatedCitation>()
        val seenValidIndices = mutableSetOf<Int>()
        val invalidSourceIndices = mutableListOf<Int>()
        val invalidRanges = mutableListOf<IntRange>()

        for (match in matches) {
            val rawNum = match.groupValues[1]
            val sourceIndex = rawNum.toIntOrNull()

            if (sourceIndex != null && sourceIndex > 0 && sourceMap.containsKey(sourceIndex)) {
                // Valid citation
                occurrences.add(
                    CitationOccurrence(
                        sourceIndex = sourceIndex,
                        startIndex = match.range.first,
                        endIndex = match.range.last + 1,
                        rawText = match.value
                    )
                )

                if (seenValidIndices.add(sourceIndex)) {
                    val source = sourceMap.getValue(sourceIndex)
                    validCitationsOrdered.add(
                        ValidatedCitation(
                            sourceIndex = source.sourceIndex,
                            chunkId = source.chunkId,
                            documentId = source.documentId,
                            documentName = source.documentName,
                            pageNumber = source.pageNumber ?: 1,
                            snippetText = source.chunkText
                        )
                    )
                }
            } else {
                // Invalid citation reference (out-of-bounds, 0, or overflow)
                if (sourceIndex != null) {
                    if (!invalidSourceIndices.contains(sourceIndex)) {
                        invalidSourceIndices.add(sourceIndex)
                    }
                }
                invalidRanges.add(match.range)
            }
        }

        val cleanedAnswer = cleanAnswerText(generatedAnswer, invalidRanges)

        return CitationValidationResult(
            cleanedAnswer = cleanedAnswer,
            validCitations = validCitationsOrdered,
            invalidSourceIndices = invalidSourceIndices,
            occurrences = occurrences
        )
    }

    /**
     * Removes invalid citation ranges and normalizes spacing around punctuation
     * without altering substantive content (numbers, dates, proper nouns).
     */
    private fun cleanAnswerText(text: String, invalidRanges: List<IntRange>): String {
        if (invalidRanges.isEmpty()) {
            return text
        }

        val sb = StringBuilder()
        var lastIdx = 0
        for (range in invalidRanges) {
            if (range.first > lastIdx) {
                sb.append(text.substring(lastIdx, range.first))
            }
            lastIdx = range.last + 1
        }
        if (lastIdx < text.length) {
            sb.append(text.substring(lastIdx))
        }

        // Post-cleaning: safely collapse spaces before punctuation and excessive whitespace
        return sb.toString()
            .replace(Regex("""[ \t]+([.,;:!?])"""), "$1")
            .replace(Regex("""[ \t]{2,}"""), " ")
            .trim()
    }
}
