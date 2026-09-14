package com.example.benchmark.metrics

import kotlin.math.ln

data class RetrievalEvaluationResult(
    val hitRateAt1: Double,
    val hitRateAt3: Double,
    val hitRateAt5: Double,
    val hitRateAt10: Double,
    val precisionAt1: Double,
    val precisionAt3: Double,
    val precisionAt5: Double,
    val precisionAt10: Double,
    val recallAt1: Double,
    val recallAt3: Double,
    val recallAt5: Double,
    val recallAt10: Double,
    val mrr: Double,
    val ndcgAt5: Double
)

object RetrievalMetrics {

    fun hitRateAtK(retrievedChunkIds: List<Long>, relevantChunkIds: Set<Long>, k: Int): Double {
        if (relevantChunkIds.isEmpty()) return 0.0
        val topK = retrievedChunkIds.take(k)
        return if (topK.any { relevantChunkIds.contains(it) }) 1.0 else 0.0
    }

    fun precisionAtK(retrievedChunkIds: List<Long>, relevantChunkIds: Set<Long>, k: Int): Double {
        if (k <= 0) return 0.0
        val topK = retrievedChunkIds.take(k)
        if (topK.isEmpty()) return 0.0
        val hits = topK.count { relevantChunkIds.contains(it) }
        return hits.toDouble() / topK.size.toDouble()
    }

    fun recallAtK(retrievedChunkIds: List<Long>, relevantChunkIds: Set<Long>, k: Int): Double {
        if (relevantChunkIds.isEmpty()) return 0.0
        val topK = retrievedChunkIds.take(k)
        val hits = topK.count { relevantChunkIds.contains(it) }
        return hits.toDouble() / relevantChunkIds.size.toDouble()
    }

    fun meanReciprocalRank(retrievedChunkIds: List<Long>, relevantChunkIds: Set<Long>): Double {
        if (relevantChunkIds.isEmpty()) return 0.0
        for ((index, id) in retrievedChunkIds.withIndex()) {
            if (relevantChunkIds.contains(id)) {
                return 1.0 / (index + 1).toDouble()
            }
        }
        return 0.0
    }

    fun ndcgAtK(retrievedChunkIds: List<Long>, relevantChunkIds: Set<Long>, k: Int): Double {
        if (relevantChunkIds.isEmpty()) return 0.0
        val topK = retrievedChunkIds.take(k)
        var dcg = 0.0
        for ((index, id) in topK.withIndex()) {
            if (relevantChunkIds.contains(id)) {
                dcg += 1.0 / (ln((index + 2).toDouble()) / ln(2.0))
            }
        }

        var idcg = 0.0
        val idealHits = minOf(relevantChunkIds.size, k)
        for (i in 0 until idealHits) {
            idcg += 1.0 / (ln((i + 2).toDouble()) / ln(2.0))
        }

        return if (idcg > 0.0) dcg / idcg else 0.0
    }

    fun evaluateBatch(
        queryResults: List<Pair<List<Long>, Set<Long>>>
    ): RetrievalEvaluationResult {
        // Exclude negative queries (relevantChunkIds.isEmpty()) from hit rate / recall metrics
        val evaluatable = queryResults.filter { it.second.isNotEmpty() }
        if (evaluatable.isEmpty()) {
            return RetrievalEvaluationResult(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }

        val hit1 = evaluatable.map { hitRateAtK(it.first, it.second, 1) }.average()
        val hit3 = evaluatable.map { hitRateAtK(it.first, it.second, 3) }.average()
        val hit5 = evaluatable.map { hitRateAtK(it.first, it.second, 5) }.average()
        val hit10 = evaluatable.map { hitRateAtK(it.first, it.second, 10) }.average()

        val p1 = evaluatable.map { precisionAtK(it.first, it.second, 1) }.average()
        val p3 = evaluatable.map { precisionAtK(it.first, it.second, 3) }.average()
        val p5 = evaluatable.map { precisionAtK(it.first, it.second, 5) }.average()
        val p10 = evaluatable.map { precisionAtK(it.first, it.second, 10) }.average()

        val r1 = evaluatable.map { recallAtK(it.first, it.second, 1) }.average()
        val r3 = evaluatable.map { recallAtK(it.first, it.second, 3) }.average()
        val r5 = evaluatable.map { recallAtK(it.first, it.second, 5) }.average()
        val r10 = evaluatable.map { recallAtK(it.first, it.second, 10) }.average()

        val mrr = evaluatable.map { meanReciprocalRank(it.first, it.second) }.average()
        val ndcg5 = evaluatable.map { ndcgAtK(it.first, it.second, 5) }.average()

        return RetrievalEvaluationResult(
            hitRateAt1 = hit1,
            hitRateAt3 = hit3,
            hitRateAt5 = hit5,
            hitRateAt10 = hit10,
            precisionAt1 = p1,
            precisionAt3 = p3,
            precisionAt5 = p5,
            precisionAt10 = p10,
            recallAt1 = r1,
            recallAt3 = r3,
            recallAt5 = r5,
            recallAt10 = r10,
            mrr = mrr,
            ndcgAt5 = ndcg5
        )
    }
}
