package com.example.embedding

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.embedding.EmbeddingUtils
import com.example.data.embedding.OnnxEmbeddingEngine
import com.example.data.embedding.WordPieceTokenizer
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.repository.DocumentRepositoryImpl
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnnxEmbeddingEngineTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private lateinit var embeddingEngine: OnnxEmbeddingEngine
    private lateinit var modelFile: File
    private lateinit var vocabFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()

        modelFile = listOf(
            File("src/main/assets/models/all-MiniLM-L6-v2/model_qint8_arm64.onnx"),
            File("app/src/main/assets/models/all-MiniLM-L6-v2/model_qint8_arm64.onnx")
        ).firstOrNull { it.exists() } ?: error("model_qint8_arm64.onnx not found")

        vocabFile = listOf(
            File("src/main/assets/models/all-MiniLM-L6-v2/vocab.txt"),
            File("app/src/main/assets/models/all-MiniLM-L6-v2/vocab.txt")
        ).firstOrNull { it.exists() } ?: error("vocab.txt not found")

        embeddingEngine = OnnxEmbeddingEngine.fromFiles(modelFile, vocabFile)

        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        embeddingEngine.close()
        database.close()
    }

    @Test
    fun `model artifact exists and matches expected size and contract`() {
        assertEquals(23026053L, modelFile.length())
        assertEquals(231508L, vocabFile.length())
        assertEquals(384, embeddingEngine.dimension)
        assertEquals("all-MiniLM-L6-v2-qint8-arm64", embeddingEngine.modelName)
        assertEquals(1, embeddingEngine.modelVersion)
    }

    @Test
    fun `generates 384-dimensional unit vector and 1536-byte blob for real document chunk`() = runTest {
        val text = "This is an official university academic transcript."
        val result = embeddingEngine.generateEmbedding(text)

        assertNotNull(result)
        val r = result!!
        assertEquals(384, r.vector.size)
        assertEquals(1536, r.blob.size)
        assertEquals("all-MiniLM-L6-v2-qint8-arm64", r.modelName)
        assertEquals(1, r.modelVersion)
        assertEquals(EmbeddingUtils.computeSha256(text), r.contentHash)

        // Verify L2 norm == 1.0f
        var normSq = 0f
        for (v in r.vector) {
            normSq += v * v
        }
        val norm = sqrt(normSq)
        assertEquals(1.0f, norm, 1e-4f)

        // Verify tokenCount matches [CLS] + tokens + [SEP]
        assertTrue(r.tokenCount > 2)
    }

    @Test
    fun `verifies generated vector against golden reference vector for transcript text`() = runTest {
        val text = "This is an official university academic transcript."
        val result = embeddingEngine.generateEmbedding(text)
        assertNotNull(result)

        // First 10 expected golden reference floats computed from all-MiniLM-L6-v2 INT8 ONNX
        val expectedFirst10 = floatArrayOf(
            -0.03127843f, 0.06463347f, 0.01095284f, 0.00189883f, 0.04903182f,
            0.02798808f, -0.07340505f, 0.01409833f, -0.01999450f, 0.04413928f
        )

        val actualVector = result!!.vector
        for (i in 0 until 10) {
            assertEquals(
                "Mismatch at index $i",
                expectedFirst10[i],
                actualVector[i],
                1e-4f
            )
        }
    }

    @Test
    fun `semantic separation confirms high similarity for related and low for unrelated sentences`() = runTest {
        val baseText = "This is an official university academic transcript."
        val relatedText = "College student grades and course list."
        val unrelatedText = "Homemade pepperoni pizza recipe."

        val baseRes = embeddingEngine.generateEmbedding(baseText)!!
        val relatedRes = embeddingEngine.generateEmbedding(relatedText)!!
        val unrelatedRes = embeddingEngine.generateEmbedding(unrelatedText)!!

        val simSelf = EmbeddingUtils.cosineSimilarity(baseRes.vector, baseRes.vector)
        val simRelated = EmbeddingUtils.cosineSimilarity(baseRes.vector, relatedRes.vector)
        val simUnrelated = EmbeddingUtils.cosineSimilarity(baseRes.vector, unrelatedRes.vector)

        // Self similarity must be 1.0f
        assertEquals(1.0f, simSelf, 1e-5f)

        // Related similarity should be > 0.45
        assertTrue("Related similarity was $simRelated (expected > 0.45)", simRelated > 0.45f)

        // Unrelated similarity should be < 0.20
        assertTrue("Unrelated similarity was $simUnrelated (expected < 0.20)", simUnrelated < 0.20f)

        // Related must be significantly higher than unrelated
        assertTrue(simRelated > simUnrelated + 0.30f)
    }

    @Test
    fun `blob serialization round-trip perfectly preserves FloatArray values`() = runTest {
        val text = "DocMind AI secure document vault with on-device intelligence."
        val result = embeddingEngine.generateEmbedding(text)!!

        val recoveredVector = EmbeddingUtils.blobToVector(result.blob)
        assertEquals(384, recoveredVector.size)

        for (i in 0 until 384) {
            assertEquals(result.vector[i], recoveredVector[i], 0.0f)
        }
    }

    @Test
    fun `blank and whitespace inputs return null safely without inference error`() = runTest {
        val emptyResult = embeddingEngine.generateEmbedding("")
        assertNull(emptyResult)

        val whitespaceResult = embeddingEngine.generateEmbedding("   \n\t  ")
        assertNull(whitespaceResult)
    }

    @Test
    fun `ingestion pipeline stores real embeddingData blob and metadata in Room v4 database`() = runTest {
        val categoryId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Education", iconName = "school", colorHex = "#4CAF50")
        )

        val repository = DocumentRepositoryImpl(database, embeddingEngine)

        val docId = repository.insertDocument(
            name = "Transcript.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///data/docs/transcript.pdf",
            categoryId = categoryId,
            extractedText = "Official university academic transcript. Cumulative GPA is 3.85 with honors.",
            summary = "University academic transcript with honors.",
            tags = listOf("Academic", "College"),
            issueDate = 1700000000000L,
            expiryDate = null,
            fileSize = 102400L,
            pageTexts = listOf("Official university academic transcript. Cumulative GPA is 3.85 with honors.")
        )

        val chunks = database.documentDao().getChunksForDocument(docId)
        assertTrue("Chunks should not be empty", chunks.isNotEmpty())

        val chunk = chunks[0]
        assertEquals(docId, chunk.documentId)
        assertEquals(1, chunk.pageNumber)
        assertTrue(chunk.tokenCount > 0)
        assertNotNull(chunk.embeddingData)
        assertEquals(1536, chunk.embeddingData?.size)
        assertEquals("all-MiniLM-L6-v2-qint8-arm64", chunk.embeddingModel)
        assertEquals(1, chunk.embeddingVersion)
        assertNotNull(chunk.contentHash)

        // Verify that the chunk is also immediately searchable in Room FTS (Phase 3B sync)
        val ftsMatches = database.documentDao().searchChunksFts("transcript*")
        assertEquals(1, ftsMatches.size)
        assertEquals(chunk.id, ftsMatches[0].chunkId)
    }

    @Test
    fun `ingestion without embedding engine falls back safely to null embeddingData while preserving FTS`() = runTest {
        val categoryId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Billing", iconName = "receipt", colorHex = "#2196F3")
        )

        // Ingestion with NO embedding engine
        val repository = DocumentRepositoryImpl(database, embeddingEngine = null)

        val docId = repository.insertDocument(
            name = "ElectricBill.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///data/docs/bill.pdf",
            categoryId = categoryId,
            extractedText = "Electric utility bill for the month of September.",
            summary = "Monthly electric bill.",
            tags = listOf("Utility"),
            issueDate = null,
            expiryDate = null,
            fileSize = 51200L,
            pageTexts = listOf("Electric utility bill for the month of September.")
        )

        val chunks = database.documentDao().getChunksForDocument(docId)
        assertEquals(1, chunks.size)
        val chunk = chunks[0]
        assertNull(chunk.embeddingData)

        // FTS search still works cleanly
        val ftsMatches = database.documentDao().searchChunksFts("electric*")
        assertEquals(1, ftsMatches.size)
        assertEquals(chunk.id, ftsMatches[0].chunkId)
    }
}
