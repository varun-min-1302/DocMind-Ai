package com.example.data.retrieval

import com.example.data.embedding.WordPieceTokenizer
import kotlin.math.max

/**
 * Strategy contract for estimating context token consumption.
 *
 * NOTE: Embedding-token count != guaranteed generation-model token count.
 * Cloud or local LLM generation providers may employ different tokenizers (e.g., SentencePiece, BPE).
 * This estimator provides deterministic, conservative bounds to guard against context overflow.
 */
fun interface ContextTokenEstimator {
    fun estimateTokens(text: String): Int
}

/**
 * Token estimator utilizing the project's verified local WordPiece vocabulary (`vocab.txt`).
 */
class WordPieceTokenEstimator(
    val tokenizer: WordPieceTokenizer
) : ContextTokenEstimator {
    override fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        return tokenizer.tokenize(text).size
    }
}

/**
 * Lightweight heuristic subword estimator used when WordPiece vocabulary is unavailable.
 * Conservatively estimates tokens based on word splits and ~4 characters per subword.
 */
class HeuristicTokenEstimator : ContextTokenEstimator {
    override fun estimateTokens(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        val words = trimmed.split(Regex("\\s+"))
        var total = 0
        for (w in words) {
            total += max(1, (w.length + 3) / 4)
        }
        return total
    }
}
