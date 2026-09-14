package com.example.data.embedding

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.Locale

/**
 * WordPiece tokenizer compliant with BERT and all-MiniLM-L6-v2.
 *
 * Loads vocabulary directly from `vocab.txt` and dynamically discovers
 * special token IDs without assuming hardcoded values.
 */
class WordPieceTokenizer private constructor(
    private val tokenToId: Map<String, Int>,
    private val idToToken: List<String>,
    val padId: Long,
    val unkId: Long,
    val clsId: Long,
    val sepId: Long
) {
    companion object {
        const val MAX_SEQUENCE_LENGTH = 256
        private const val MAX_INPUT_CHARS_PER_WORD = 100

        /**
         * Loads tokenizer from an InputStream pointing to `vocab.txt`.
         */
        fun fromInputStream(inputStream: InputStream): WordPieceTokenizer {
            val tokenToId = mutableMapOf<String, Int>()
            val idToToken = mutableListOf<String>()

            BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).useLines { lines ->
                lines.forEachIndexed { index, line ->
                    val token = line.trim()
                    if (token.isNotEmpty()) {
                        tokenToId[token] = index
                        idToToken.add(token)
                    }
                }
            }

            val padId = (tokenToId["[PAD]"] ?: error("vocab.txt missing [PAD] token")).toLong()
            val unkId = (tokenToId["[UNK]"] ?: error("vocab.txt missing [UNK] token")).toLong()
            val clsId = (tokenToId["[CLS]"] ?: error("vocab.txt missing [CLS] token")).toLong()
            val sepId = (tokenToId["[SEP]"] ?: error("vocab.txt missing [SEP] token")).toLong()

            return WordPieceTokenizer(
                tokenToId = tokenToId,
                idToToken = idToToken,
                padId = padId,
                unkId = unkId,
                clsId = clsId,
                sepId = sepId
            )
        }
    }

    val vocabSize: Int get() = idToToken.size

    fun getTokenId(token: String): Long? = tokenToId[token]?.toLong()

    fun getToken(id: Int): String? = idToToken.getOrNull(id)

    /**
     * Splits raw text into WordPiece tokens.
     * Special sequence boundary tokens ([CLS], [SEP]) are NOT added here.
     */
    fun tokenize(text: String): List<String> {
        val normalized = normalize(text)
        if (normalized.isBlank()) return emptyList()

        val words = splitOnPunctuationAndWhitespace(normalized)
        val tokens = mutableListOf<String>()

        for (word in words) {
            if (word.length > MAX_INPUT_CHARS_PER_WORD) {
                tokens.add("[UNK]")
                continue
            }

            var start = 0
            var isBad = false
            val subTokens = mutableListOf<String>()

            while (start < word.length) {
                var end = word.length
                var curSubstr: String? = null

                while (start < end) {
                    val substr = word.substring(start, end)
                    val candidate = if (start > 0) "##$substr" else substr
                    if (tokenToId.containsKey(candidate)) {
                        curSubstr = candidate
                        break
                    }
                    end--
                }

                if (curSubstr == null) {
                    isBad = true
                    break
                }

                subTokens.add(curSubstr)
                start = end
            }

            if (isBad) {
                tokens.add("[UNK]")
            } else {
                tokens.addAll(subTokens)
            }
        }

        return tokens
    }

    /**
     * Encodes raw text into model tensor inputs:
     * `[CLS] + tokens + [SEP]`, with attention mask and token type IDs.
     *
     * @param maxSeqLen Maximum allowed sequence length (defaults to 256).
     * @param padToMaxLen If true, sequence is padded with [PAD] (id 0) to maxSeqLen.
     *                    If false, returns dynamic length tensor matching actual tokens.
     *
     * Definition of `tokenCount`:
     * The number of actual model tokens included, including [CLS] and [SEP],
     * excluding any padding tokens.
     */
    fun encode(
        text: String,
        maxSeqLen: Int = MAX_SEQUENCE_LENGTH,
        padToMaxLen: Boolean = false
    ): TokenizedSequence {
        require(maxSeqLen in 3..MAX_SEQUENCE_LENGTH) {
            "maxSeqLen must be between 3 and $MAX_SEQUENCE_LENGTH"
        }

        val rawTokens = tokenize(text)
        val maxContentTokens = maxSeqLen - 2 // Leave room for [CLS] and [SEP]
        val truncatedTokens = if (rawTokens.size > maxContentTokens) {
            rawTokens.subList(0, maxContentTokens)
        } else {
            rawTokens
        }

        val sequenceTokens = mutableListOf<String>()
        sequenceTokens.add("[CLS]")
        sequenceTokens.addAll(truncatedTokens)
        sequenceTokens.add("[SEP]")

        val actualLength = sequenceTokens.size
        val outputLength = if (padToMaxLen) maxSeqLen else actualLength

        val inputIds = LongArray(outputLength) { padId }
        val attentionMask = LongArray(outputLength) { 0L }
        val tokenTypeIds = LongArray(outputLength) { 0L }

        for (i in 0 until actualLength) {
            val token = sequenceTokens[i]
            inputIds[i] = tokenToId[token]?.toLong() ?: unkId
            attentionMask[i] = 1L
        }

        return TokenizedSequence(
            tokens = sequenceTokens,
            inputIds = inputIds,
            attentionMask = attentionMask,
            tokenTypeIds = tokenTypeIds,
            tokenCount = actualLength
        )
    }

    /**
     * Normalizes text: lowercase and strips diacritical accents.
     */
    private fun normalize(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        val nfd = Normalizer.normalize(lower, Normalizer.Form.NFD)
        // Strip combining diacritical marks
        return nfd.replace(Regex("\\p{M}"), "")
    }

    /**
     * Splits normalized text by whitespace and isolates punctuation marks as standalone tokens.
     */
    private fun splitOnPunctuationAndWhitespace(text: String): List<String> {
        val tokens = mutableListOf<String>()
        val currentWord = StringBuilder()

        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)

            if (Character.isWhitespace(cp)) {
                if (currentWord.isNotEmpty()) {
                    tokens.add(currentWord.toString())
                    currentWord.clear()
                }
            } else if (isPunctuation(cp)) {
                if (currentWord.isNotEmpty()) {
                    tokens.add(currentWord.toString())
                    currentWord.clear()
                }
                tokens.add(String(Character.toChars(cp)))
            } else {
                currentWord.appendCodePoint(cp)
            }

            i += charCount
        }

        if (currentWord.isNotEmpty()) {
            tokens.add(currentWord.toString())
        }

        return tokens
    }

    private fun isPunctuation(cp: Int): Boolean {
        // ASCII punctuation
        if ((cp in 33..47) || (cp in 58..64) || (cp in 91..96) || (cp in 123..126)) {
            return true
        }
        // Unicode general punctuation categories
        return when (Character.getType(cp).toByte()) {
            Character.CONNECTOR_PUNCTUATION,
            Character.DASH_PUNCTUATION,
            Character.START_PUNCTUATION,
            Character.END_PUNCTUATION,
            Character.INITIAL_QUOTE_PUNCTUATION,
            Character.FINAL_QUOTE_PUNCTUATION,
            Character.OTHER_PUNCTUATION,
            Character.MATH_SYMBOL,
            Character.CURRENCY_SYMBOL,
            Character.MODIFIER_SYMBOL,
            Character.OTHER_SYMBOL -> true
            else -> false
        }
    }
}

/**
 * Encoded sequence output ready for ONNX tensor creation.
 *
 * @property tokens Token strings including [CLS] and [SEP].
 * @property inputIds Sequence of WordPiece token IDs.
 * @property attentionMask 1 for actual tokens, 0 for padding tokens.
 * @property tokenTypeIds Single sentence segment IDs (all zeros).
 * @property tokenCount The number of actual model tokens included, including [CLS] and [SEP],
 *                      excluding any padding tokens.
 */
data class TokenizedSequence(
    val tokens: List<String>,
    val inputIds: LongArray,
    val attentionMask: LongArray,
    val tokenTypeIds: LongArray,
    val tokenCount: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as TokenizedSequence
        if (tokens != other.tokens) return false
        if (!inputIds.contentEquals(other.inputIds)) return false
        if (!attentionMask.contentEquals(other.attentionMask)) return false
        if (!tokenTypeIds.contentEquals(other.tokenTypeIds)) return false
        if (tokenCount != other.tokenCount) return false

        return true
    }

    override fun hashCode(): Int {
        var result = tokens.hashCode()
        result = 31 * result + inputIds.contentHashCode()
        result = 31 * result + attentionMask.contentHashCode()
        result = 31 * result + tokenTypeIds.contentHashCode()
        result = 31 * result + tokenCount
        return result
    }
}
