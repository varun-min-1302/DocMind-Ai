package com.example.data.retrieval

import com.example.domain.model.DocumentRerankMetadata
import com.example.domain.model.HybridSearchResult
import com.example.domain.model.RerankedSearchResult
import java.util.Locale
import kotlin.math.max

/**
 * Contract for post-retrieval heuristic reranking.
 */
interface HeuristicReranker {

    /**
     * Reranks [candidates] based on query-category matching, favorite preference,
     * document recency, and conservative document diversity.
     *
     * @param query The user query.
     * @param candidates Up to 20 candidates produced by Phase 3E RRF.
     * @param metadataMap Document metadata lookup keyed by documentId.
     * @param limit Maximum number of candidates to return (default 5).
     * @param currentTimeMillis Current timestamp for deterministic recency evaluation.
     * @return Deterministically ordered top candidates.
     */
    fun rerank(
        query: String,
        candidates: List<HybridSearchResult>,
        metadataMap: Map<Long, DocumentRerankMetadata> = emptyMap(),
        limit: Int = DEFAULT_TOP_K,
        currentTimeMillis: Long = System.currentTimeMillis()
    ): List<RerankedSearchResult>

    companion object {
        const val DEFAULT_TOP_K = 5

        // -----------------------------------------------------------------------
        // Relative boost model (Phase 3J fix)
        // -----------------------------------------------------------------------
        // Boosts are now relative fractions of the candidate's RRF score rather
        // than fixed additive constants. This prevents metadata from overriding a
        // genuinely higher-ranked retrieval result.
        //
        // Scoring formula:
        //   boostFraction = min(rawBoost / MAX_TOTAL_BOOST, 1.0) * MAX_RELATIVE_BOOST
        //   baseAdjustedScore = rrfScore * (1.0 + boostFraction)
        //
        // The old public constants are preserved for backward-compatible test
        // assertions. They now serve as per-signal weight inputs (not absolute
        // additive values): their sum equals MAX_TOTAL_BOOST and is normalized
        // before being scaled by MAX_RELATIVE_BOOST.
        // -----------------------------------------------------------------------

        /** Weight of category-match signal within the [0, MAX_TOTAL_BOOST] range. */
        const val MAX_CATEGORY_BOOST = 0.05f

        /** Weight of favorite signal within the [0, MAX_TOTAL_BOOST] range. */
        const val MAX_FAVORITE_BOOST = 0.02f

        /** Weight of recency signal within the [0, MAX_TOTAL_BOOST] range. */
        const val MAX_RECENCY_BOOST = 0.01f

        /** Sum of per-signal weights; used as the normalizer. */
        const val MAX_TOTAL_BOOST = 0.08f

        /**
         * Maximum fractional uplift applied to rrfScore from positive metadata signals.
         *
         * A candidate with rrfScore R and all boosts active receives:
         *   baseAdjustedScore = R × (1 + MAX_RELATIVE_BOOST)
         *
         * Positive boost bound: A lower-RRF candidate L cannot overtake a higher-RRF
         * candidate H purely via the positive boost when L × (1 + MAX_RELATIVE_BOOST) < H.
         * Note: the diversity penalty is a separate mechanism and is not bounded by this constant.
         */
        const val MAX_RELATIVE_BOOST = 0.25f

        /**
         * Fractional diversity penalty per prior same-document chunk already selected.
         * Applied as:
         *   effectiveScore = baseAdjustedScore × (1 − priorChunks × MAX_RELATIVE_DIVERSITY_PENALTY)
         * Bounded so effectiveScore ≥ 0.
         */
        const val MAX_RELATIVE_DIVERSITY_PENALTY = 0.10f

        /** Kept for API/test stability. No longer used in scoring arithmetic. */
        @Deprecated("Use MAX_RELATIVE_DIVERSITY_PENALTY instead", level = DeprecationLevel.WARNING)
        const val DIVERSITY_PENALTY_PER_CHUNK = 0.008f

        const val RECENCY_WINDOW_DAYS = 30f
    }
}

/**
 * Pure Kotlin, deterministic implementation of [HeuristicReranker].
 *
 * ## Scoring model (Phase 3J revised — relative boost)
 *
 * Each candidate's score is computed as:
 * ```
 *   rawBoost     = categorySignal + favoriteSignal + recencySignal   // ∈ [0, 0.08]
 *   boostFraction = (rawBoost / MAX_TOTAL_BOOST).coerceIn(0,1) * MAX_RELATIVE_BOOST  // ∈ [0, 0.25]
 *   baseAdjustedScore = rrfScore * (1.0 + boostFraction)
 * ```
 *
 * The diversity penalty in the greedy selection step is also relative:
 * ```
 *   penaltyFraction = (priorChunks × MAX_RELATIVE_DIVERSITY_PENALTY).coerceAtMost(1.0)
 *   effectiveScore  = baseAdjustedScore × (1 − penaltyFraction)
 * ```
 *
 * ## Why this fixes the regression
 *
 * Under the previous absolute-additive model:
 *   - Maximum RRF score ≈ 1/61 + 1/61 ≈ 0.0328 (rank-1 in both channels)
 *   - Maximum additive boost = 0.08 (constant, independent of RRF score)
 *   - A rank-10 chunk with all boosts: 0.0143 + 0.08 = 0.0943 outranked rank-1 chunk at 0.0328
 *
 * Under the new relative model:
 *   - Same rank-10 chunk: 0.0143 × 1.25 = 0.0179
 *   - Rank-1 chunk with no boost: 0.0328 × 1.00 = 0.0328  ← still wins
 *   - Rank-1 chunk with all boosts: 0.0328 × 1.25 = 0.0410
 *
 * Positive boost bound: The metadata boost is bounded to a maximum 25% relative
 * uplift of the candidate's own RRF score. This means a lower-RRF candidate
 * cannot overtake a higher-RRF candidate purely via the positive boost when
 * L × 1.25 < H (where L = lower RRF score, H = higher RRF score).
 *
 * Diversity penalty: The diversity penalty is a separate proportional adjustment
 * applied during greedy selection. A higher-RRF candidate from the same document
 * as a previously selected chunk will receive a penalty fraction and may therefore
 * be outranked by a lower-RRF candidate from a different document, regardless of
 * the 25% boost bound. These are independent mechanisms.
 */
class HeuristicRerankerImpl : HeuristicReranker {

    private data class ScoredCandidate(
        val candidate: HybridSearchResult,
        val categoryBoost: Float,
        val favoriteBoost: Float,
        val recencyBoost: Float,
        val baseAdjustedScore: Float,
        val categoryName: String?
    )

    override fun rerank(
        query: String,
        candidates: List<HybridSearchResult>,
        metadataMap: Map<Long, DocumentRerankMetadata>,
        limit: Int,
        currentTimeMillis: Long
    ): List<RerankedSearchResult> {
        if (query.isBlank() || candidates.isEmpty() || limit <= 0) {
            return emptyList()
        }

        // 1. Deduplicate chunks with identical normalized text, keeping higher rrfScore
        val deduplicated = deduplicateIdenticalText(candidates)

        // 2. Extract query tokens for conservative category matching
        val queryTokens = query.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 }
            .toSet()

        // 3. Compute relative metadata boosts for each candidate
        val scoredCandidates = deduplicated.map { candidate ->
            val meta = metadataMap[candidate.documentId]

            // A. Category Relevance signal (weight 0.05 out of 0.08)
            val categoryBoost = calculateCategoryBoost(queryTokens, meta?.categoryName)

            // B. Favorite signal (weight 0.02 out of 0.08)
            val favoriteBoost = if (meta?.isFavorite == true) {
                HeuristicReranker.MAX_FAVORITE_BOOST
            } else {
                0.0f
            }

            // C. Recency signal (weight ≤0.01 out of 0.08, linear decay over 30 days)
            val recencyBoost = calculateRecencyBoost(meta?.modifiedAt ?: 0L, currentTimeMillis)

            // D. Convert to a relative fractional uplift bounded at MAX_RELATIVE_BOOST (0.25).
            //    rawBoost sums to at most MAX_TOTAL_BOOST (0.08).
            //    Normalizing by MAX_TOTAL_BOOST maps rawBoost → [0, 1], then scaling by
            //    MAX_RELATIVE_BOOST (0.25) gives the final fractional uplift.
            //    Result: baseAdjustedScore ∈ [rrfScore, rrfScore × 1.25]
            val rawBoost = (categoryBoost + favoriteBoost + recencyBoost)
                .coerceAtMost(HeuristicReranker.MAX_TOTAL_BOOST)
            val boostFraction = (rawBoost / HeuristicReranker.MAX_TOTAL_BOOST)
                .coerceIn(0.0f, 1.0f) * HeuristicReranker.MAX_RELATIVE_BOOST

            val baseAdjustedScore = candidate.rrfScore * (1.0f + boostFraction)

            ScoredCandidate(
                candidate = candidate,
                categoryBoost = categoryBoost,
                favoriteBoost = favoriteBoost,
                recencyBoost = recencyBoost,
                baseAdjustedScore = baseAdjustedScore,
                categoryName = meta?.categoryName
            )
        }

        // 4. Greedy selection applying relative document diversity penalty
        val remaining = scoredCandidates.toMutableList()
        val selected = ArrayList<RerankedSearchResult>(limit.coerceAtMost(candidates.size))
        val docChunkCounts = mutableMapOf<Long, Int>()

        while (selected.size < limit && remaining.isNotEmpty()) {
            // Find the candidate with the highest effective score considering prior chunks from same doc
            var bestIndex = 0
            var bestEffectiveScore = -Float.MAX_VALUE
            var bestAbsolutePenalty = 0.0f

            for (i in remaining.indices) {
                val sc = remaining[i]
                val priorChunks = docChunkCounts.getOrDefault(sc.candidate.documentId, 0)
                // Relative diversity penalty: each prior chunk from same doc discounts by 10%
                val penaltyFraction = (priorChunks * HeuristicReranker.MAX_RELATIVE_DIVERSITY_PENALTY)
                    .coerceAtMost(1.0f)
                val effectiveScore = sc.baseAdjustedScore * (1.0f - penaltyFraction)

                if (effectiveScore > bestEffectiveScore ||
                    (effectiveScore == bestEffectiveScore && sc.candidate.rrfScore > remaining[bestIndex].candidate.rrfScore) ||
                    (effectiveScore == bestEffectiveScore && sc.candidate.rrfScore == remaining[bestIndex].candidate.rrfScore && sc.candidate.chunkId < remaining[bestIndex].candidate.chunkId)
                ) {
                    bestIndex = i
                    bestEffectiveScore = effectiveScore
                    val pc = docChunkCounts.getOrDefault(sc.candidate.documentId, 0)
                    val pf = (pc * HeuristicReranker.MAX_RELATIVE_DIVERSITY_PENALTY).coerceAtMost(1.0f)
                    bestAbsolutePenalty = sc.baseAdjustedScore * pf
                }
            }

            val chosen = remaining.removeAt(bestIndex)
            val finalScore = bestEffectiveScore.coerceAtLeast(0.0f)
            val docId = chosen.candidate.documentId
            docChunkCounts[docId] = (docChunkCounts[docId] ?: 0) + 1

            selected.add(
                RerankedSearchResult(
                    chunkId = chosen.candidate.chunkId,
                    documentId = chosen.candidate.documentId,
                    documentName = chosen.candidate.documentName,
                    pageNumber = chosen.candidate.pageNumber,
                    chunkText = chosen.candidate.chunkText,
                    lexicalRank = chosen.candidate.lexicalRank,
                    semanticRank = chosen.candidate.semanticRank,
                    lexicalScore = chosen.candidate.lexicalScore,
                    semanticScore = chosen.candidate.semanticScore,
                    rrfScore = chosen.candidate.rrfScore,
                    finalScore = finalScore,
                    categoryBoost = chosen.categoryBoost,
                    favoriteBoost = chosen.favoriteBoost,
                    recencyBoost = chosen.recencyBoost,
                    diversityPenalty = bestAbsolutePenalty,
                    isLowConfidence = chosen.candidate.isLowConfidence,
                    categoryName = chosen.categoryName
                )
            )
        }

        return selected
    }

    private fun deduplicateIdenticalText(candidates: List<HybridSearchResult>): List<HybridSearchResult> {
        val seenText = LinkedHashMap<String, HybridSearchResult>()
        for (c in candidates) {
            val key = c.chunkText.trim().lowercase(Locale.ROOT)
            val existing = seenText[key]
            if (existing == null) {
                seenText[key] = c
            } else {
                // Keep higher rrfScore; tie-break with chunkId ASC
                if (c.rrfScore > existing.rrfScore ||
                    (c.rrfScore == existing.rrfScore && c.chunkId < existing.chunkId)
                ) {
                    seenText[key] = c
                }
            }
        }
        return seenText.values.toList()
    }

    private fun calculateCategoryBoost(queryTokens: Set<String>, categoryName: String?): Float {
        if (categoryName.isNullOrBlank() || queryTokens.isEmpty()) return 0.0f

        val catTokens = categoryName.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 }

        val matches = catTokens.any { token -> queryTokens.contains(token) }
        return if (matches) HeuristicReranker.MAX_CATEGORY_BOOST else 0.0f
    }

    private fun calculateRecencyBoost(docTime: Long, currentTimeMillis: Long): Float {
        if (docTime <= 0L || docTime > currentTimeMillis) return 0.0f

        val ageMs = currentTimeMillis - docTime
        val ageDays = ageMs.toFloat() / (24f * 60f * 60f * 1000f)

        return if (ageDays <= HeuristicReranker.RECENCY_WINDOW_DAYS) {
            val factor = 1.0f - (ageDays / HeuristicReranker.RECENCY_WINDOW_DAYS)
            (factor * HeuristicReranker.MAX_RECENCY_BOOST).coerceIn(0.0f, HeuristicReranker.MAX_RECENCY_BOOST)
        } else {
            0.0f
        }
    }
}
