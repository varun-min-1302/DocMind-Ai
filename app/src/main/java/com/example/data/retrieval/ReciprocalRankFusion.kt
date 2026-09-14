package com.example.data.retrieval

import com.example.domain.model.HybridSearchResult

/**
 * Intermediate candidate representation produced by a retrieval channel before fusion.
 */
data class RankedCandidate(
    val chunkId: Long,
    val documentId: Long,
    val documentName: String,
    val pageNumber: Int,
    val chunkText: String,
    val score: Float
)

/**
 * Pure, deterministic Reciprocal Rank Fusion (RRF) implementation.
 *
 * Merges ranked candidates from multiple retrieval channels according to:
 * RRFScore = Sum( 1.0 / (k + rank) ), where rank starts at 1.
 *
 * Deduplication identity is strictly `chunkId`.
 * Tie-breaker ordering is strictly `chunkId ASC`.
 */
class ReciprocalRankFusion(
    val k: Int = DEFAULT_K
) {
    companion object {
        const val DEFAULT_K = 60
        const val DEFAULT_LEXICAL_TOP_K = 50
        const val DEFAULT_SEMANTIC_TOP_K = 50
        const val DEFAULT_RRF_TOP_K = 20
        const val LOW_CONFIDENCE_THRESHOLD = 0.020f
    }

    private class CandidateAccumulator(
        val chunkId: Long,
        val documentId: Long,
        val documentName: String,
        val pageNumber: Int,
        val chunkText: String,
        var lexicalRank: Int? = null,
        var semanticRank: Int? = null,
        var lexicalScore: Float? = null,
        var semanticScore: Float? = null,
        var rrfScore: Float = 0.0f
    )

    /**
     * Fuses lexical and semantic candidate lists into a single ranked list.
     */
    fun fuse(
        lexicalCandidates: List<RankedCandidate>,
        semanticCandidates: List<RankedCandidate>,
        limit: Int = DEFAULT_RRF_TOP_K
    ): List<HybridSearchResult> {
        val candidatesByChunkId = LinkedHashMap<Long, CandidateAccumulator>()

        // 1. Process Lexical Candidates (Rank 1..50)
        val boundedLexical = lexicalCandidates.take(DEFAULT_LEXICAL_TOP_K)
        for ((index, candidate) in boundedLexical.withIndex()) {
            val rank = index + 1
            val rrfContribution = 1.0f / (k + rank).toFloat()

            val accumulator = candidatesByChunkId.getOrPut(candidate.chunkId) {
                CandidateAccumulator(
                    chunkId = candidate.chunkId,
                    documentId = candidate.documentId,
                    documentName = candidate.documentName,
                    pageNumber = candidate.pageNumber,
                    chunkText = candidate.chunkText
                )
            }
            accumulator.lexicalRank = rank
            accumulator.lexicalScore = candidate.score
            accumulator.rrfScore += rrfContribution
        }

        // 2. Process Semantic Candidates (Rank 1..50)
        val boundedSemantic = semanticCandidates.take(DEFAULT_SEMANTIC_TOP_K)
        for ((index, candidate) in boundedSemantic.withIndex()) {
            val rank = index + 1
            val rrfContribution = 1.0f / (k + rank).toFloat()

            val accumulator = candidatesByChunkId.getOrPut(candidate.chunkId) {
                CandidateAccumulator(
                    chunkId = candidate.chunkId,
                    documentId = candidate.documentId,
                    documentName = candidate.documentName,
                    pageNumber = candidate.pageNumber,
                    chunkText = candidate.chunkText
                )
            }
            accumulator.semanticRank = rank
            accumulator.semanticScore = candidate.score
            accumulator.rrfScore += rrfContribution
        }

        // 3. Map to Domain HybridSearchResult and sort deterministically
        return candidatesByChunkId.values
            .map { acc ->
                HybridSearchResult(
                    chunkId = acc.chunkId,
                    documentId = acc.documentId,
                    documentName = acc.documentName,
                    pageNumber = acc.pageNumber,
                    chunkText = acc.chunkText,
                    lexicalRank = acc.lexicalRank,
                    semanticRank = acc.semanticRank,
                    lexicalScore = acc.lexicalScore,
                    semanticScore = acc.semanticScore,
                    rrfScore = acc.rrfScore,
                    isLowConfidence = acc.rrfScore < LOW_CONFIDENCE_THRESHOLD
                )
            }
            .sortedWith(
                compareByDescending<HybridSearchResult> { it.rrfScore }
                    .thenBy { it.chunkId }
            )
            .take(limit)
    }
}
