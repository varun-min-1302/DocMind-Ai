package com.example.embedding

import com.example.data.embedding.WordPieceTokenizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class WordPieceTokenizerTest {

    private lateinit var tokenizer: WordPieceTokenizer

    @Before
    fun setUp() {
        val vocabFile = listOf(
            File("src/main/assets/models/all-MiniLM-L6-v2/vocab.txt"),
            File("app/src/main/assets/models/all-MiniLM-L6-v2/vocab.txt")
        ).firstOrNull { it.exists() } ?: error("vocab.txt not found in project assets")

        tokenizer = WordPieceTokenizer.fromInputStream(vocabFile.inputStream())
    }

    @Test
    fun `vocab size and special tokens match expected BERT constants`() {
        assertEquals(30522, tokenizer.vocabSize)
        assertEquals(0L, tokenizer.padId)
        assertEquals(100L, tokenizer.unkId)
        assertEquals(101L, tokenizer.clsId)
        assertEquals(102L, tokenizer.sepId)
        assertEquals("[PAD]", tokenizer.getToken(0))
        assertEquals("[UNK]", tokenizer.getToken(100))
        assertEquals("[CLS]", tokenizer.getToken(101))
        assertEquals("[SEP]", tokenizer.getToken(102))
    }

    @Test
    fun `tokenizes official university transcript correctly`() {
        // Words verified directly against vocab.txt
        assertEquals(2880L, tokenizer.getTokenId("official"))
        assertEquals(2118L, tokenizer.getTokenId("university"))
        assertEquals(24051L, tokenizer.getTokenId("transcript"))

        val tokens = tokenizer.tokenize("official university transcript")
        assertEquals(listOf("official", "university", "transcript"), tokens)

        val encoded = tokenizer.encode("official university transcript")
        assertEquals(listOf("[CLS]", "official", "university", "transcript", "[SEP]"), encoded.tokens)
        assertEquals(5, encoded.tokenCount)
        assertEquals(101L, encoded.inputIds[0])
        assertEquals(2880L, encoded.inputIds[1])
        assertEquals(2118L, encoded.inputIds[2])
        assertEquals(24051L, encoded.inputIds[3])
        assertEquals(102L, encoded.inputIds[4])
        assertTrue(encoded.attentionMask.all { it == 1L })
        assertTrue(encoded.tokenTypeIds.all { it == 0L })
    }

    @Test
    fun `tokenizes DocMind and embeddings into expected subwords`() {
        // As verified from vocab.txt:
        // doc -> 9986, ##mind -> 23356
        // em -> 7861, ##bed -> 8270, ##ding -> 4667, ##s -> 2015
        val docMindTokens = tokenizer.tokenize("DocMind")
        assertEquals(listOf("doc", "##mind"), docMindTokens)

        val embeddingsTokens = tokenizer.tokenize("embeddings")
        assertEquals(listOf("em", "##bed", "##ding", "##s"), embeddingsTokens)

        val encoded = tokenizer.encode("DocMind embeddings")
        assertEquals(
            listOf("[CLS]", "doc", "##mind", "em", "##bed", "##ding", "##s", "[SEP]"),
            encoded.tokens
        )
        assertEquals(8, encoded.tokenCount)
        assertEquals(101L, encoded.inputIds[0])
        assertEquals(9986L, encoded.inputIds[1])
        assertEquals(23356L, encoded.inputIds[2])
        assertEquals(7861L, encoded.inputIds[3])
        assertEquals(8270L, encoded.inputIds[4])
        assertEquals(4667L, encoded.inputIds[5])
        assertEquals(2015L, encoded.inputIds[6])
        assertEquals(102L, encoded.inputIds[7])
    }

    @Test
    fun `handles mixed CASE and diacritical accents with lowercase normalization`() {
        val mixedCase = tokenizer.tokenize("UnIvErSiTy TrAnScRiPt")
        assertEquals(listOf("university", "transcript"), mixedCase)

        val accented = tokenizer.tokenize("résumé café")
        assertEquals(listOf("resume", "cafe"), accented)
    }

    @Test
    fun `correctly isolates punctuation marks into individual tokens`() {
        val tokens = tokenizer.tokenize("DocMind: AI-powered, vault.")
        // Punctuation characters : - , . should be isolated
        assertTrue(tokens.contains(":"))
        assertTrue(tokens.contains("-"))
        assertTrue(tokens.contains(","))
        assertTrue(tokens.contains("."))
    }

    @Test
    fun `handles unknown characters gracefully with UNK`() {
        // A character not in BERT vocabulary
        val tokens = tokenizer.tokenize("Hello 你 world")
        assertTrue(tokens.contains("[UNK]"))
    }

    @Test
    fun `handles empty string and whitespace safely`() {
        val emptyTokens = tokenizer.tokenize("")
        assertTrue(emptyTokens.isEmpty())

        val whitespaceTokens = tokenizer.tokenize("   \n\t  ")
        assertTrue(whitespaceTokens.isEmpty())

        val encodedEmpty = tokenizer.encode("")
        assertEquals(listOf("[CLS]", "[SEP]"), encodedEmpty.tokens)
        assertEquals(2, encodedEmpty.tokenCount)
        assertEquals(101L, encodedEmpty.inputIds[0])
        assertEquals(102L, encodedEmpty.inputIds[1])
    }

    @Test
    fun `caps sequence length at 256 and handles truncation on long input`() {
        // Construct a long text with 400 words
        val longText = (1..400).joinToString(" ") { "university" }
        val encoded = tokenizer.encode(longText, maxSeqLen = 256)

        assertEquals(256, encoded.tokens.size)
        assertEquals(256, encoded.tokenCount)
        assertEquals("[CLS]", encoded.tokens.first())
        assertEquals("[SEP]", encoded.tokens.last())
        assertEquals(101L, encoded.inputIds.first())
        assertEquals(102L, encoded.inputIds.last())
        assertEquals(256, encoded.inputIds.size)
        assertEquals(256, encoded.attentionMask.size)
        assertEquals(256, encoded.tokenTypeIds.size)
        assertTrue(encoded.attentionMask.all { it == 1L })
    }

    @Test
    fun `padding to max sequence length populates padId and attentionMask zeros`() {
        val encodedPadded = tokenizer.encode("official transcript", maxSeqLen = 16, padToMaxLen = true)

        assertEquals(4, encodedPadded.tokenCount) // [CLS], official, transcript, [SEP]
        assertEquals(16, encodedPadded.inputIds.size)
        assertEquals(16, encodedPadded.attentionMask.size)
        assertEquals(16, encodedPadded.tokenTypeIds.size)

        // First 4 should be active tokens
        assertEquals(101L, encodedPadded.inputIds[0])
        assertEquals(2880L, encodedPadded.inputIds[1])
        assertEquals(24051L, encodedPadded.inputIds[2])
        assertEquals(102L, encodedPadded.inputIds[3])
        for (i in 0 until 4) {
            assertEquals(1L, encodedPadded.attentionMask[i])
        }

        // Remaining 12 should be padding
        for (i in 4 until 16) {
            assertEquals(0L, encodedPadded.inputIds[i])
            assertEquals(0L, encodedPadded.attentionMask[i])
            assertEquals(0L, encodedPadded.tokenTypeIds[i])
        }
    }
}
