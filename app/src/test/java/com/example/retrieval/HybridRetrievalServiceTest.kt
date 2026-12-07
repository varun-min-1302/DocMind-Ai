package com.example.retrieval

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.embedding.EmbeddingEngine
import com.example.data.embedding.EmbeddingResult
import com.example.data.embedding.EmbeddingUtils
import com.example.data.embedding.OnnxEmbeddingEngine
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.local.entity.DocumentEntity
import com.example.data.repository.DocumentRepositoryImpl
import com.example.data.retrieval.HybridRetrievalServiceImpl
import com.example.data.retrieval.ReciprocalRankFusion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HybridRetrievalServiceTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private val testDispatcher = UnconfinedTestDispatcher()

    /**
     * Fake embedding engine with controllable vector responses for synthetic tests.
     */
    class FakeEmbeddingEngine(
        override val modelName: String = EmbeddingUtils.DEFAULT_MODEL_NAME,
        override val modelVersion: Int = EmbeddingUtils.CURRENT_EMBEDDING_VERSION,
        override val dimension: Int = EmbeddingUtils.EMBEDDING_DIMENSION
    ) : EmbeddingEngine {
        var nextVector: FloatArray = FloatArray(dimension) { 0f }.apply { this[0] = 1f }
        var callCount = 0

        override suspend fun generateEmbedding(text: String): EmbeddingResult? {
            callCount++
            return EmbeddingResult(
                vector = nextVector,
                blob = EmbeddingUtils.vectorToBlob(nextVector),
                tokenCount = 5,
                modelName = modelName,
                modelVersion = modelVersion,
                contentHash = "test_hash"
            )
        }

        override fun close() {}
    }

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

    private suspend fun insertTestCategoryAndDoc(docId: Long, docName: String): Long {
        database.categoryDao().insertCategory(
            CategoryEntity(id = 1L, name = "General", iconName = "folder", colorHex = "#616161")
        )
        return database.documentDao().insertDocument(
            DocumentEntity(
                id = docId,
                name = docName,
                mimeType = "application/pdf",
                fileUri = "file:///test/$docName",
                categoryId = 1L,
                createdAt = 1000L,
                modifiedAt = 1000L,
                extractedText = "",
                summary = "",
                pageCount = 1
            )
        )
    }

    private fun createUnitVector(hotIndex: Int): FloatArray {
        val vector = FloatArray(EmbeddingUtils.EMBEDDING_DIMENSION) { 0.0f }
        vector[hotIndex] = 1.0f
        return vector
    }

    @Test
    fun `synthetic orthogonal vector test verifies cosine similarity`() = runTest {
        insertTestCategoryAndDoc(10L, "Doc_Orthogonal.pdf")

        // Chunk 1: Unit vector in dimension 0 [1, 0, 0, ...]
        // Chunk 2: Unit vector in dimension 1 [0, 1, 0, ...]
        val vec0 = createUnitVector(0)
        val vec1 = createUnitVector(1)

        val chunk1Id = database.documentDao().insertChunk(
            DocumentChunkEntity(
                documentId = 10L,
                pageNumber = 1,
                chunkIndex = 0,
                chunkText = "Alpha chunk information",
                embeddingData = EmbeddingUtils.vectorToBlob(vec0),
                embeddingModel = EmbeddingUtils.DEFAULT_MODEL_NAME,
                embeddingVersion = EmbeddingUtils.CURRENT_EMBEDDING_VERSION
            )
        )

        val chunk2Id = database.documentDao().insertChunk(
            DocumentChunkEntity(
                documentId = 10L,
                pageNumber = 1,
                chunkIndex = 1,
                chunkText = "Beta chunk information",
                embeddingData = EmbeddingUtils.vectorToBlob(vec1),
                embeddingModel = EmbeddingUtils.DEFAULT_MODEL_NAME,
                embeddingVersion = EmbeddingUtils.CURRENT_EMBEDDING_VERSION
            )
        )

        // Query with vector vec0
        val fakeEngine = FakeEmbeddingEngine().apply { nextVector = vec0 }
        val service = HybridRetrievalServiceImpl(
            documentDao = database.documentDao(),
            embeddingEngine = fakeEngine,
            dispatcher = testDispatcher
        )

        // Query matches neither lexically ("zeta"), so only semantic channel fires
        val results = service.search("zeta", limit = 10)

        assertEquals(2, results.size)
        // Chunk 1 has similarity 1.0, Chunk 2 has similarity 0.0
        assertEquals(chunk1Id, results[0].chunkId)
        assertEquals(1.0f, results[0].semanticScore!!, 1e-5f)
        assertEquals(1, results[0].semanticRank)

        assertEquals(chunk2Id, results[1].chunkId)
        assertEquals(0.0f, results[1].semanticScore!!, 1e-5f)
        assertEquals(2, results[1].semanticRank)
    }

    @Test
    fun `corrupt and mismatched embeddings are safely ignored`() = runTest {
        insertTestCategoryAndDoc(20L, "Doc_Corrupt.pdf")
        val validVec = createUnitVector(0)

        // Valid chunk
        val validChunkId = database.documentDao().insertChunk(
            DocumentChunkEntity(
                documentId = 20L,
                pageNumber = 1,
                chunkIndex = 0,
                chunkText = "Valid chunk",
                embeddingData = EmbeddingUtils.vectorToBlob(validVec),
                embeddingModel = EmbeddingUtils.DEFAULT_MODEL_NAME,
                embeddingVersion = EmbeddingUtils.CURRENT_EMBEDDING_VERSION
            )
        )

        // Corrupt size (500 bytes instead of 1536)
        database.documentDao().insertChunk(
            DocumentChunkEntity(
                documentId = 20L,
                pageNumber = 1,
                chunkIndex = 1,
                chunkText = "Corrupt size chunk",
                embeddingData = ByteArray(500) { 1 },
                embeddingModel = EmbeddingUtils.DEFAULT_MODEL_NAME,
                embeddingVersion = EmbeddingUtils.CURRENT_EMBEDDING_VERSION
            )
        )

        // Mismatched model name
        database.documentDao().insertChunk(
            DocumentChunkEntity(
                documentId = 20L,
                pageNumber = 1,
                chunkIndex = 2,
                chunkText = "Wrong model chunk",
                embeddingData = EmbeddingUtils.vectorToBlob(validVec),
                embeddingModel = "legacy-bert-model",
                embeddingVersion = EmbeddingUtils.CURRENT_EMBEDDING_VERSION
            )
        )

        // Mismatched version
        database.documentDao().insertChunk(
            DocumentChunkEntity(
                documentId = 20L,
                pageNumber = 1,
                chunkIndex = 3,
                chunkText = "Wrong version chunk",
                embeddingData = EmbeddingUtils.vectorToBlob(validVec),
                embeddingModel = EmbeddingUtils.DEFAULT_MODEL_NAME,
                embeddingVersion = 999
            )
        )

        val fakeEngine = FakeEmbeddingEngine().apply { nextVector = validVec }
        val service = HybridRetrievalServiceImpl(
            documentDao = database.documentDao(),
            embeddingEngine = fakeEngine,
            dispatcher = testDispatcher
        )

        // Non-lexical query "xyz"
        val results = service.search("xyz", limit = 10)

        // Only the valid chunk should be returned
        assertEquals(1, results.size)
        assertEquals(validChunkId, results[0].chunkId)
        assertEquals("Valid chunk", results[0].chunkText)
    }

    @Test
    fun `asymmetric recovery - lexical only when embedding engine is null`() = runTest {
        insertTestCategoryAndDoc(30L, "Doc_LexicalOnly.pdf")

        val chunkId = database.documentDao().insertChunk(
            DocumentChunkEntity(
                documentId = 30L,
                pageNumber = 1,
                chunkIndex = 0,
                chunkText = "Tax exemption policy certificate",
                embeddingData = null
            )
        )

        val service = HybridRetrievalServiceImpl(
            documentDao = database.documentDao(),
            embeddingEngine = null,
            dispatcher = testDispatcher
        )

        val results = service.search("tax exemption", limit = 10)

        assertEquals(1, results.size)
        assertEquals(chunkId, results[0].chunkId)
        assertEquals(1, results[0].lexicalRank)
        assertNull(results[0].semanticRank)
        assertEquals("Doc_LexicalOnly.pdf", results[0].documentName)
    }

    @Test
    fun `asymmetric recovery - semantic only when lexical matches zero`() = runTest {
        insertTestCategoryAndDoc(40L, "Doc_SemanticOnly.pdf")
        val vec = createUnitVector(0)

        val chunkId = database.documentDao().insertChunk(
            DocumentChunkEntity(
                documentId = 40L,
                pageNumber = 1,
                chunkIndex = 0,
                chunkText = "Monthly compensation payout guidelines",
                embeddingData = EmbeddingUtils.vectorToBlob(vec),
                embeddingModel = EmbeddingUtils.DEFAULT_MODEL_NAME,
                embeddingVersion = EmbeddingUtils.CURRENT_EMBEDDING_VERSION
            )
        )

        val fakeEngine = FakeEmbeddingEngine().apply { nextVector = vec }
        val service = HybridRetrievalServiceImpl(
            documentDao = database.documentDao(),
            embeddingEngine = fakeEngine,
            dispatcher = testDispatcher
        )

        // Query "salary disbursement" shares 0 words with chunk text -> FTS returns empty
        val results = service.search("salary disbursement", limit = 10)

        assertEquals(1, results.size)
        assertEquals(chunkId, results[0].chunkId)
        assertNull(results[0].lexicalRank)
        assertEquals(1, results[0].semanticRank)
        assertEquals(1.0f, results[0].semanticScore!!, 1e-5f)
    }

    @Test
    fun `both channels active boosts candidate appearing in both`() = runTest {
        insertTestCategoryAndDoc(50L, "Doc_Dual.pdf")
        val queryVec = createUnitVector(0)
        val otherVec = createUnitVector(1)

        // Chunk A matches both lexically ("insurance") and semantically (queryVec)
        val chunkAId = database.documentDao().insertChunk(
            DocumentChunkEntity(
                documentId = 50L,
                pageNumber = 1,
                chunkIndex = 0,
                chunkText = "Comprehensive healthcare insurance policy",
                embeddingData = EmbeddingUtils.vectorToBlob(queryVec),
                embeddingModel = EmbeddingUtils.DEFAULT_MODEL_NAME,
                embeddingVersion = EmbeddingUtils.CURRENT_EMBEDDING_VERSION
            )
        )

        // Chunk B matches only lexically ("insurance")
        val chunkBId = database.documentDao().insertChunk(
            DocumentChunkEntity(
                documentId = 50L,
                pageNumber = 2,
                chunkIndex = 1,
                chunkText = "Vehicle insurance registration details",
                embeddingData = EmbeddingUtils.vectorToBlob(otherVec),
                embeddingModel = EmbeddingUtils.DEFAULT_MODEL_NAME,
                embeddingVersion = EmbeddingUtils.CURRENT_EMBEDDING_VERSION
            )
        )

        val fakeEngine = FakeEmbeddingEngine().apply { nextVector = queryVec }
        val service = HybridRetrievalServiceImpl(
            documentDao = database.documentDao(),
            embeddingEngine = fakeEngine,
            dispatcher = testDispatcher
        )

        val results = service.search("insurance", limit = 10)

        assertEquals(2, results.size)
        // Chunk A is rank 1 because it appeared in both channels with higher semantic similarity
        assertEquals(chunkAId, results[0].chunkId)
        assertNotNull(results[0].lexicalRank)
        assertNotNull(results[0].semanticRank)

        // Chunk B is rank 2 (matched lexically, lower semantic similarity)
        assertEquals(chunkBId, results[1].chunkId)
        assertNotNull(results[1].lexicalRank)
        assertNotNull(results[1].semanticRank)
        assertTrue(results[0].rrfScore > results[1].rrfScore)
    }

    @Test
    fun `blank and whitespace queries return empty list immediately`() = runTest {
        val fakeEngine = FakeEmbeddingEngine()
        val service = HybridRetrievalServiceImpl(
            documentDao = database.documentDao(),
            embeddingEngine = fakeEngine,
            dispatcher = testDispatcher
        )

        val r1 = service.search("", limit = 10)
        val r2 = service.search("   \t\n  ", limit = 10)

        assertTrue(r1.isEmpty())
        assertTrue(r2.isEmpty())
        assertEquals(0, fakeEngine.callCount)
    }

    @Test
    fun `full end-to-end test with real ONNX engine and repository integration`() = runTest {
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

        val categoryId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Finance", iconName = "folder", colorHex = "#2196F3")
        )

        // Ingest Document A
        val docId = repository.insertDocument(
            name = "Lease_Contract_2026.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///storage/lease.pdf",
            categoryId = categoryId,
            extractedText = "Tenant agrees to pay monthly rent on the first day of each calendar month. Security deposit is refundable upon termination.",
            summary = "Residential lease agreement",
            tags = listOf("finance", "lease"),
            issueDate = 1000L,
            expiryDate = 2000L,
            fileSize = 1024L,
            pageTexts = listOf(
                "Tenant agrees to pay monthly rent on the first day of each calendar month.",
                "Security deposit is refundable upon termination."
            )
        )

        // Populate embeddings for the chunks using the real ONNX engine
        val chunks = database.documentDao().getChunksForDocument(docId)
        assertEquals(2, chunks.size)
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

        // Execute hybrid retrieval via repository with query matching chunk text
        val results = repository.searchHybrid("monthly rent", limit = 5)

        assertFalse(results.isEmpty())
        val topResult = results[0]
        assertEquals("Lease_Contract_2026.pdf", topResult.documentName)
        assertEquals(1, topResult.pageNumber)
        assertTrue(topResult.chunkText.contains("monthly rent"))
        assertNotNull(topResult.lexicalRank)
        assertNotNull(topResult.semanticRank)
        assertTrue(topResult.rrfScore > 0.020f)
        assertFalse(topResult.isLowConfidence)

        realEngine.close()
    }

    @Test
    fun `full end-to-end test with heuristic reranker and repository integration`() = runTest {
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

        // Setup real category "RealEstate"
        val categoryId = database.categoryDao().insertCategory(
            CategoryEntity(name = "RealEstate", iconName = "home", colorHex = "#2196F3")
        )

        // Ingest Document A (marked favorite)
        val docId = repository.insertDocument(
            name = "Lease_Contract_Rerank.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///storage/lease_rerank.pdf",
            categoryId = categoryId,
            extractedText = "Tenant agrees to pay monthly rent on the first day of each calendar month. Security deposit is refundable upon termination.",
            summary = "Residential lease agreement",
            tags = listOf("lease"),
            issueDate = 1000L,
            expiryDate = 2000L,
            fileSize = 1024L,
            pageTexts = listOf(
                "Tenant agrees to pay monthly rent on the first day of each calendar month.",
                "Security deposit is refundable upon termination."
            )
        )
        database.documentDao().updateFavorite(docId, true)

        // Populate embeddings for the chunks using the real ONNX engine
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

        // Query mentioning the category "realestate" and terms "monthly rent"
        val reranked = repository.searchReranked("realestate monthly rent", limit = 5)

        assertFalse(reranked.isEmpty())
        val top = reranked[0]
        assertEquals("Lease_Contract_Rerank.pdf", top.documentName)
        assertEquals(0.02f, top.favoriteBoost, 1e-6f) // isFavorite
        assertEquals(0.05f, top.categoryBoost, 1e-6f) // "realestate" matched category
        assertTrue(top.recencyBoost > 0.0f) // created recently
        assertTrue(top.finalScore > top.rrfScore)
        assertEquals("RealEstate", top.categoryName)

        realEngine.close()
    }
}
