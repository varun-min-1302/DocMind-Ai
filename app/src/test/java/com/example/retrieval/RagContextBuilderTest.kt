package com.example.retrieval

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.embedding.OnnxEmbeddingEngine
import com.example.data.embedding.WordPieceTokenizer
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.repository.DocumentRepositoryImpl
import com.example.data.retrieval.HeuristicTokenEstimator
import com.example.data.retrieval.RagContextBuilder
import com.example.data.retrieval.RagContextBuilderImpl
import com.example.data.retrieval.WordPieceTokenEstimator
import com.example.domain.model.RerankedSearchResult
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RagContextBuilderTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private val builder = RagContextBuilderImpl(tokenEstimator = HeuristicTokenEstimator())

    private fun candidate(
        chunkId: Long,
        documentId: Long = 100L,
        documentName: String = "Doc_$documentId.pdf",
        pageNumber: Int = 1,
        chunkText: String = "Chunk evidence text for chunk $chunkId.",
        rrfScore: Float = 0.030f,
        finalScore: Float = 0.050f,
        isLowConfidence: Boolean = false
    ) = RerankedSearchResult(
        chunkId = chunkId,
        documentId = documentId,
        documentName = documentName,
        pageNumber = pageNumber,
        chunkText = chunkText,
        lexicalRank = 1,
        semanticRank = 1,
        lexicalScore = 2.0f,
        semanticScore = 0.9f,
        rrfScore = rrfScore,
        finalScore = finalScore,
        categoryBoost = 0.0f,
        favoriteBoost = 0.0f,
        recencyBoost = 0.0f,
        diversityPenalty = 0.0f,
        isLowConfidence = isLowConfidence,
        categoryName = "General"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `empty input sources returns valid empty context`() {
        val result = builder.buildContext(
            query = "annual lease agreement",
            candidates = emptyList()
        )

        assertEquals("annual lease agreement", result.query)
        assertTrue(result.sources.isEmpty())
        assertEquals("", result.formattedContext)
        assertEquals(0, result.estimatedTokenCount)
        assertEquals(RagContextBuilder.DEFAULT_MAX_CONTEXT_TOKENS, result.maxTokenBudget)
    }

    @Test
    fun `blank and whitespace queries produce empty context`() {
        val candidates = listOf(candidate(chunkId = 1L))

        val r1 = builder.buildContext("", candidates)
        val r2 = builder.buildContext("   \t\n  ", candidates)

        assertTrue(r1.sources.isEmpty())
        assertEquals(0, r1.estimatedTokenCount)
        assertEquals("", r1.formattedContext)

        assertTrue(r2.sources.isEmpty())
        assertEquals(0, r2.estimatedTokenCount)
        assertEquals("", r2.formattedContext)
    }

    @Test
    fun `single source creates deterministic header and preserves exact text`() {
        val c = candidate(
            chunkId = 42L,
            documentId = 7L,
            documentName = "Lease_Contract_2026.pdf",
            pageNumber = 3,
            chunkText = "Tenant agrees to pay monthly rent on the 1st of each calendar month."
        )

        val result = builder.buildContext(
            query = "monthly rent",
            candidates = listOf(c)
        )

        assertEquals(1, result.sources.size)
        val s = result.sources[0]
        assertEquals(1, s.sourceIndex)
        assertEquals(42L, s.chunkId)
        assertEquals(7L, s.documentId)
        assertEquals("Lease_Contract_2026.pdf", s.documentName)
        assertEquals(3, s.pageNumber)
        assertEquals("Tenant agrees to pay monthly rent on the 1st of each calendar month.", s.chunkText)
        assertFalse(s.isTruncated)
        assertTrue(result.estimatedTokenCount > 0)
        assertTrue(result.estimatedTokenCount <= result.maxTokenBudget)

        val expectedFormat = """
            [Source 1]
            Document: Lease_Contract_2026.pdf
            Page: 3

            Tenant agrees to pay monthly rent on the 1st of each calendar month.
        """.trimIndent()

        assertEquals(expectedFormat, result.formattedContext)
    }

    @Test
    fun `multiple sources are numbered deterministically following candidate order`() {
        val c1 = candidate(chunkId = 10L, documentId = 1L, documentName = "Doc_A.pdf", pageNumber = 1)
        val c2 = candidate(chunkId = 20L, documentId = 2L, documentName = "Doc_B.pdf", pageNumber = 5)
        val c3 = candidate(chunkId = 30L, documentId = 1L, documentName = "Doc_A.pdf", pageNumber = 7)

        val result = builder.buildContext(
            query = "policy",
            candidates = listOf(c1, c2, c3)
        )

        assertEquals(3, result.sources.size)
        assertEquals(1, result.sources[0].sourceIndex)
        assertEquals(10L, result.sources[0].chunkId)
        assertEquals(1L, result.sources[0].documentId)
        assertEquals(1, result.sources[0].pageNumber)

        assertEquals(2, result.sources[1].sourceIndex)
        assertEquals(20L, result.sources[1].chunkId)
        assertEquals(2L, result.sources[1].documentId)
        assertEquals(5, result.sources[1].pageNumber)

        assertEquals(3, result.sources[2].sourceIndex)
        assertEquals(30L, result.sources[2].chunkId)
        assertEquals(1L, result.sources[2].documentId)
        assertEquals(7, result.sources[2].pageNumber)

        assertTrue(result.formattedContext.contains("[Source 1]"))
        assertTrue(result.formattedContext.contains("[Source 2]"))
        assertTrue(result.formattedContext.contains("[Source 3]"))
    }

    @Test
    fun `exact text preservation guarantees technical terms dates and symbols are not altered`() {
        val exactText = "Model all-MiniLM-L6-v2 generated vector on 2026-09-13 for Tax Form 1099-B (Ref: COVID-19 @ 100%)."
        val c = candidate(chunkId = 99L, chunkText = exactText)

        val result = builder.buildContext("technical terms", listOf(c))

        assertEquals(1, result.sources.size)
        assertEquals(exactText, result.sources[0].chunkText)
        assertTrue(result.formattedContext.contains(exactText))
    }

    @Test
    fun `more than 5 input sources are bounded to default max sources`() {
        val candidates = (1..8).map { id ->
            candidate(chunkId = id.toLong(), chunkText = "Unique text for chunk $id")
        }

        val result = builder.buildContext("query", candidates)

        assertEquals(RagContextBuilder.DEFAULT_MAX_SOURCES, result.sources.size)
        assertEquals(1, result.sources.first().sourceIndex)
        assertEquals(5, result.sources.last().sourceIndex)
    }

    @Test
    fun `context packing respects token budget and stops when budget is exhausted`() {
        // Create candidates with ~40 tokens each
        val longText = "This is a detailed paragraph of evidence text intended to consume a predictable number of tokens during context packing verification."
        val candidates = (1..5).map { id ->
            candidate(chunkId = id.toLong(), chunkText = "$longText Chunk #$id")
        }

        // Budget of 60 tokens fits only 1 full chunk and header
        val result = builder.buildContext("query", candidates, maxTokenBudget = 60)

        assertTrue(result.estimatedTokenCount <= 60)
        assertTrue(result.sources.isNotEmpty())
        assertTrue(result.sources.size < 5)
    }

    @Test
    fun `single oversized chunk is deterministically truncated with metadata`() {
        // Very large chunk
        val hugeText = (1..100).joinToString(" ") { "word$it" }
        val c = candidate(chunkId = 1L, chunkText = hugeText)

        // Restrict budget to 30 tokens
        val result = builder.buildContext("test", listOf(c), maxTokenBudget = 30)

        assertEquals(1, result.sources.size)
        val s = result.sources[0]
        assertTrue(s.isTruncated)
        assertTrue(s.originalTokenCount > s.estimatedTokenCount)
        assertTrue(s.chunkText.contains(RagContextBuilder.TRUNCATION_MARKER))
        assertTrue(result.estimatedTokenCount <= 30)
    }

    @Test
    fun `defensive text deduplication eliminates identical chunk texts`() {
        val c1 = candidate(chunkId = 1L, chunkText = "Identical evidence text.")
        val c2 = candidate(chunkId = 2L, chunkText = "  identical evidence text.  ")
        val c3 = candidate(chunkId = 3L, chunkText = "Distinct evidence text.")

        val result = builder.buildContext("query", listOf(c1, c2, c3))

        assertEquals(2, result.sources.size)
        assertEquals(1L, result.sources[0].chunkId)
        assertEquals(3L, result.sources[1].chunkId)
    }

    @Test
    fun `low confidence flag is strictly preserved from candidate input`() {
        val cLow = candidate(chunkId = 1L, isLowConfidence = true)
        val cHigh = candidate(chunkId = 2L, isLowConfidence = false)

        val result = builder.buildContext("query", listOf(cLow, cHigh))

        assertEquals(2, result.sources.size)
        assertTrue(result.sources[0].isLowConfidence)
        assertFalse(result.sources[1].isLowConfidence)
    }

    @Test
    fun `determinism test - repeated execution produces byte-for-byte identical output`() {
        val candidates = (1..4).map { id ->
            candidate(chunkId = id.toLong(), chunkText = "Deterministic text for chunk $id.")
        }

        val firstRun = builder.buildContext("determinism", candidates)

        for (i in 1..10) {
            val nextRun = builder.buildContext("determinism", candidates)
            assertEquals(firstRun.formattedContext, nextRun.formattedContext)
            assertEquals(firstRun.estimatedTokenCount, nextRun.estimatedTokenCount)
            assertEquals(firstRun.sources.size, nextRun.sources.size)
            for (j in firstRun.sources.indices) {
                assertEquals(firstRun.sources[j].sourceIndex, nextRun.sources[j].sourceIndex)
                assertEquals(firstRun.sources[j].chunkId, nextRun.sources[j].chunkId)
                assertEquals(firstRun.sources[j].chunkText, nextRun.sources[j].chunkText)
            }
        }
    }

    @Test
    fun `wordPiece token estimator integration with real vocab file`() {
        val vocabFile = listOf(
            File("src/main/assets/models/all-MiniLM-L6-v2/vocab.txt"),
            File("app/src/main/assets/models/all-MiniLM-L6-v2/vocab.txt")
        ).firstOrNull { it.exists() } ?: error("vocab.txt not found")

        val tokenizer = WordPieceTokenizer.fromInputStream(vocabFile.inputStream())
        val wpEstimator = WordPieceTokenEstimator(tokenizer)
        val wpBuilder = RagContextBuilderImpl(tokenEstimator = wpEstimator)

        val c = candidate(
            chunkId = 1L,
            documentName = "Policy.pdf",
            pageNumber = 2,
            chunkText = "Standard insurance premium schedule and renewal guidelines."
        )

        val result = wpBuilder.buildContext("insurance renewal", listOf(c))

        assertEquals(1, result.sources.size)
        assertTrue(result.estimatedTokenCount > 0)
        assertTrue(result.estimatedTokenCount <= 2500)
    }

    @Test
    fun `full end-to-end repository integration builds valid RAG context from real ingestion`() = runTest {
        val modelFile = listOf(
            File("src/main/assets/models/all-MiniLM-L6-v2/model_qint8_arm64.onnx"),
            File("app/src/main/assets/models/all-MiniLM-L6-v2/model_qint8_arm64.onnx")
        ).firstOrNull { it.exists() } ?: error("model_qint8_arm64.onnx not found")

        val vocabFile = listOf(
            File("src/main/assets/models/all-MiniLM-L6-v2/vocab.txt"),
            File("app/src/main/assets/models/all-MiniLM-L6-v2/vocab.txt")
        ).firstOrNull { it.exists() } ?: error("vocab.txt not found")

        val realEngine = OnnxEmbeddingEngine.fromFiles(modelFile, vocabFile)
        val repository = DocumentRepositoryImpl(
            database = database,
            embeddingScheduler = null,
            embeddingEngine = realEngine
        )

        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Finance", iconName = "receipt", colorHex = "#4CAF50")
        )

        val docId = repository.insertDocument(
            name = "Annual_Budget_Report.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///storage/budget.pdf",
            categoryId = catId,
            extractedText = "Operating expenses decreased by 12 percent in Q4. Capital reserves remain solvent.",
            summary = "Annual budget report summary",
            tags = listOf("budget", "finance"),
            issueDate = 1000L,
            expiryDate = 2000L,
            fileSize = 2048L,
            pageTexts = listOf(
                "Operating expenses decreased by 12 percent in Q4.",
                "Capital reserves remain solvent."
            )
        )

        // Populate chunk embeddings with real ONNX engine
        val chunks = database.documentDao().getChunksForDocument(docId)
        for (chunk in chunks) {
            val res = realEngine.generateEmbedding(chunk.chunkText)
            assertNotNull(res)
            database.documentDao().updateChunk(
                chunk.copy(
                    embeddingData = res!!.blob,
                    embeddingModel = res.modelName,
                    embeddingVersion = res.modelVersion,
                    contentHash = res.contentHash,
                    tokenCount = res.tokenCount,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

        // Build RAG context through repository
        val ragContext = repository.buildRagContext("operating expenses Q4", maxTokenBudget = 2500)

        assertFalse(ragContext.sources.isEmpty())
        val topSource = ragContext.sources[0]
        assertEquals(1, topSource.sourceIndex)
        assertEquals("Annual_Budget_Report.pdf", topSource.documentName)
        assertTrue(topSource.chunkText.contains("Operating expenses decreased"))
        assertTrue(ragContext.estimatedTokenCount <= 2500)
        assertTrue(ragContext.formattedContext.contains("[Source 1]"))
        assertTrue(ragContext.formattedContext.contains("Document: Annual_Budget_Report.pdf"))

        realEngine.close()
    }
}
