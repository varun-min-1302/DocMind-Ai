package com.example.data.retrieval

import com.example.domain.model.RagContext
import com.example.domain.model.RagContextSource
import com.example.domain.model.RerankedSearchResult
import java.util.Locale

/**
 * Contract for building bounded, evidence-preserving RAG contexts from reranked candidates.
 */
interface RagContextBuilder {

    /**
     * Converts [candidates] into an evidence-preserving, bounded [RagContext].
     *
     * @param query The user query.
     * @param candidates Final reranked candidates produced by Phase 3F.
     * @param maxTokenBudget Maximum allowable token count (defaults to 2,500).
     * @return Bounded [RagContext] containing structured source metadata and formatted evidence.
     */
    fun buildContext(
        query: String,
        candidates: List<RerankedSearchResult>,
        maxTokenBudget: Int = DEFAULT_MAX_CONTEXT_TOKENS
    ): RagContext

    companion object {
        const val DEFAULT_MAX_CONTEXT_TOKENS = 2500
        const val DEFAULT_MAX_SOURCES = 5
        const val TRUNCATION_MARKER = "... [truncated]"
        private const val MIN_CHUNK_REMAINING_TOKENS = 15
    }
}

/**
 * Pure Kotlin, deterministic implementation of [RagContextBuilder].
 *
 * Guarantees:
 * 1. `estimatedTokenCount <= maxTokenBudget`
 * 2. Exact preservation of retrieved chunk text (no paraphrasing, no grammar modifications)
 * 3. Deterministic source indexing: [Source 1], [Source 2], ... strictly matching reranker order
 * 4. Preservation of document ID, chunk ID, document name, page number, and retrieval confidence
 * 5. Deterministic truncation of oversized chunks with explicit metadata tracking
 * 6. Zero network, zero database access, and zero logging of user document contents
 */
class RagContextBuilderImpl(
    private val tokenEstimator: ContextTokenEstimator = HeuristicTokenEstimator()
) : RagContextBuilder {

    override fun buildContext(
        query: String,
        candidates: List<RerankedSearchResult>,
        maxTokenBudget: Int
    ): RagContext {
        if (query.isBlank() || candidates.isEmpty() || maxTokenBudget <= 0) {
            return RagContext(
                query = query,
                sources = emptyList(),
                formattedContext = "",
                estimatedTokenCount = 0,
                maxTokenBudget = maxTokenBudget
            )
        }

        // 1. Defensive deduplication of identical chunk text, preserving order
        val deduplicated = deduplicateExactText(candidates)

        // 2. Bound candidates to maximum allowed source count
        val boundedCandidates = deduplicated.take(RagContextBuilder.DEFAULT_MAX_SOURCES)

        val sources = mutableListOf<RagContextSource>()
        val formattedBlocks = mutableListOf<String>()
        var totalTokens = 0

        for (candidate in boundedCandidates) {
            val sourceIndex = sources.size + 1
            val header = buildSourceHeader(sourceIndex, candidate.documentName, candidate.pageNumber)
            val fullBlock = "$header\n\n${candidate.chunkText}"

            val delimiter = if (formattedBlocks.isEmpty()) "" else "\n\n"
            val blockWithDelimiter = delimiter + fullBlock
            val blockTokens = tokenEstimator.estimateTokens(blockWithDelimiter)
            val remainingBudget = maxTokenBudget - totalTokens

            if (blockTokens <= remainingBudget) {
                // Whole chunk fits
                formattedBlocks.add(fullBlock)
                totalTokens += blockTokens
                sources.add(
                    RagContextSource(
                        sourceIndex = sourceIndex,
                        chunkId = candidate.chunkId,
                        documentId = candidate.documentId,
                        documentName = candidate.documentName,
                        pageNumber = candidate.pageNumber,
                        chunkText = candidate.chunkText,
                        rrfScore = candidate.rrfScore,
                        finalScore = candidate.finalScore,
                        isLowConfidence = candidate.isLowConfidence,
                        isTruncated = false,
                        estimatedTokenCount = blockTokens,
                        originalTokenCount = blockTokens
                    )
                )
            } else {
                // Chunk exceeds remaining budget: attempt deterministic truncation
                val headerWithDelimiter = delimiter + header + "\n\n"
                val headerTokens = tokenEstimator.estimateTokens(headerWithDelimiter)
                val availTokensForText = remainingBudget - headerTokens

                if (availTokensForText >= 15) {
                    val truncatedText = truncateTextToBudget(candidate.chunkText, availTokensForText)
                    if (truncatedText.isNotBlank()) {
                        val truncatedBlock = "$header\n\n$truncatedText"
                        val truncatedTokens = tokenEstimator.estimateTokens(delimiter + truncatedBlock)

                        if (truncatedTokens <= remainingBudget) {
                            formattedBlocks.add(truncatedBlock)
                            totalTokens += truncatedTokens
                            sources.add(
                                RagContextSource(
                                    sourceIndex = sourceIndex,
                                    chunkId = candidate.chunkId,
                                    documentId = candidate.documentId,
                                    documentName = candidate.documentName,
                                    pageNumber = candidate.pageNumber,
                                    chunkText = truncatedText,
                                    rrfScore = candidate.rrfScore,
                                    finalScore = candidate.finalScore,
                                    isLowConfidence = candidate.isLowConfidence,
                                    isTruncated = true,
                                    estimatedTokenCount = truncatedTokens,
                                    originalTokenCount = blockTokens
                                )
                            )
                        }
                    }
                }
                // Once an item does not fit completely or is truncated, stop packing
                break
            }
        }

        val formattedContext = formattedBlocks.joinToString("\n\n")

        return RagContext(
            query = query,
            sources = sources,
            formattedContext = formattedContext,
            estimatedTokenCount = totalTokens,
            maxTokenBudget = maxTokenBudget
        )
    }

    private fun buildSourceHeader(sourceIndex: Int, documentName: String, pageNumber: Int?): String {
        val cleanName = documentName.ifBlank { "Document" }
        val pageLine = if (pageNumber != null && pageNumber > 0) "\nPage: $pageNumber" else ""
        return "[Source $sourceIndex]\nDocument: $cleanName$pageLine"
    }

    private fun deduplicateExactText(candidates: List<RerankedSearchResult>): List<RerankedSearchResult> {
        val seen = mutableSetOf<String>()
        val unique = mutableListOf<RerankedSearchResult>()
        for (c in candidates) {
            val key = c.chunkText.trim().lowercase(Locale.ROOT)
            if (seen.add(key)) {
                unique.add(c)
            }
        }
        return unique
    }

    private fun truncateTextToBudget(text: String, availTokens: Int): String {
        val words = text.trim().split(Regex("\\s+"))
        var accumulated = ""
        for (word in words) {
            val next = if (accumulated.isEmpty()) word else "$accumulated $word"
            val candidateWithMarker = "$next ${RagContextBuilder.TRUNCATION_MARKER}"
            if (tokenEstimator.estimateTokens(candidateWithMarker) <= availTokens) {
                accumulated = next
            } else {
                break
            }
        }
        return if (accumulated.isNotBlank()) {
            "$accumulated ${RagContextBuilder.TRUNCATION_MARKER}"
        } else {
            ""
        }
    }
}
