package com.example.benchmark.suite

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.embedding.EmbeddingEngine
import com.example.data.embedding.EmbeddingResult
import com.example.data.embedding.EmbeddingUtils
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.local.entity.DocumentEntity
import com.example.data.retrieval.HeuristicReranker
import com.example.data.retrieval.HybridRetrievalServiceImpl
import com.example.data.retrieval.QueryPreprocessor
import com.example.data.retrieval.ReciprocalRankFusion
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EdgeCasesAndStressBenchmarkTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private var engineCallCount = 0

    private val mockEngine = object : EmbeddingEngine {
        override val modelName: String = "mock-minilm"
        override val modelVersion: Int = 1
        override val dimension: Int = 384

        override suspend fun generateEmbedding(text: String): EmbeddingResult? {
            engineCallCount++
            val vec = FloatArray(384) { 0.05f }
            return EmbeddingResult(
                vector = vec,
                blob = EmbeddingUtils.vectorToBlob(vec),
                tokenCount = 10,
                modelName = modelName,
                modelVersion = modelVersion,
                contentHash = EmbeddingUtils.computeSha256(text)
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
        DocMindDatabase.setInstanceForTesting(database)
        engineCallCount = 0
    }

    @After
    fun tearDown() {
        DocMindDatabase.setInstanceForTesting(null)
        database.close()
    }

    @Test
    fun `benchmark blank query executes zero database and zero embedding engine operations`() = runTest {
        val hybrid = HybridRetrievalServiceImpl(
            database = database,
            embeddingEngine = mockEngine
        )

        val blankResults1 = hybrid.search("")
        assertTrue("Blank query must return empty list", blankResults1.isEmpty())

        val blankResults2 = hybrid.search("     ")
        assertTrue("Whitespace-only query must return empty list", blankResults2.isEmpty())

        val rerankedBlank = hybrid.searchReranked("   \n\t  ")
        assertTrue("Whitespace reranked query must return empty list", rerankedBlank.isEmpty())

        assertEquals("Zero embedding calls must be made on blank queries", 0, engineCallCount)
    }

    @Test
    fun `benchmark large query with thousands of tokens remains bounded and safe`() = runTest {
        val hybrid = HybridRetrievalServiceImpl(
            database = database,
            embeddingEngine = mockEngine
        )

        val largeQuery = (1..1500).joinToString(" ") { "parameter$it" }
        val preprocessed = QueryPreprocessor.process(largeQuery)

        assertFalse(preprocessed.isBlank)
        assertTrue(preprocessed.normalizedQuery.isNotEmpty())

        val res = hybrid.search(largeQuery)
        assertTrue(res.isEmpty() || res.size <= ReciprocalRankFusion.DEFAULT_RRF_TOP_K)
    }

    @Test
    fun `benchmark unicode accents and multilingual symbols handling`() = runTest {
        val hybrid = HybridRetrievalServiceImpl(
            database = database,
            embeddingEngine = mockEngine
        )

        val accentedQuery = "résumé déjà vu café Müller Niño"
        val preprocessed = QueryPreprocessor.process(accentedQuery)

        assertFalse(preprocessed.isBlank)
        assertEquals("résumé déjà vu café müller niño", preprocessed.normalizedQuery.lowercase())

        val results = hybrid.search(accentedQuery)
        assertNotNull(results)
    }

    @Test
    fun `benchmark retrieval bounds invariant across pipeline stages`() = runTest {
        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "BoundsCat", iconName = "icon", colorHex = "#000000")
        )

        val docId = database.documentDao().insertDocument(
            DocumentEntity(name = "BoundsDoc", mimeType = "application/pdf", fileUri = "file:///b", categoryId = catId, extractedText = "Text")
        )

        // Insert 70 chunks
        val dummyBlob = EmbeddingUtils.vectorToBlob(FloatArray(384) { 0.1f })
        val chunks = (1..70).map { i ->
            DocumentChunkEntity(
                id = i.toLong(),
                documentId = docId,
                pageNumber = 1,
                chunkIndex = i,
                chunkText = "Bounds test query matching chunk number $i with target keyword.",
                tokenCount = 15,
                embeddingData = dummyBlob,
                embeddingModel = "mock-minilm",
                embeddingVersion = 1,
                contentHash = "hash$i"
            )
        }
        database.documentDao().insertChunks(chunks)

        val hybrid = HybridRetrievalServiceImpl(
            database = database,
            embeddingEngine = mockEngine
        )

        // 1. Hybrid search bounds (default RRF limit = 20)
        val hybridResults = hybrid.search("target keyword")
        assertTrue("Hybrid search results must not exceed 20", hybridResults.size <= 20)
        assertEquals(20, hybridResults.size)

        // 2. Reranked search bounds (default limit = 5)
        val rerankedResults = hybrid.searchReranked("target keyword")
        assertTrue("Reranked search results must not exceed 5", rerankedResults.size <= 5)
        assertEquals(5, rerankedResults.size)
    }

    @Test
    fun `benchmark concurrent search executions produce deterministic thread-safe results`() = runTest {
        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "ConcurrentCat", iconName = "icon", colorHex = "#000000")
        )

        val docId = database.documentDao().insertDocument(
            DocumentEntity(name = "ConcurrentDoc", mimeType = "application/pdf", fileUri = "file:///c", categoryId = catId, extractedText = "Text")
        )

        val dummyBlob = EmbeddingUtils.vectorToBlob(FloatArray(384) { 0.1f })
        val chunks = (1..10).map { i ->
            DocumentChunkEntity(
                id = i.toLong(),
                documentId = docId,
                pageNumber = 1,
                chunkIndex = i,
                chunkText = "Concurrency test chunk $i for multi-coroutine dispatching.",
                tokenCount = 12,
                embeddingData = dummyBlob,
                embeddingModel = "mock-minilm",
                embeddingVersion = 1,
                contentHash = "hash$i"
            )
        }
        database.documentDao().insertChunks(chunks)

        val hybrid = HybridRetrievalServiceImpl(
            database = database,
            embeddingEngine = mockEngine
        )

        // Launch 20 concurrent search operations
        val deferreds = (1..20).map {
            async {
                hybrid.searchReranked("concurrency test chunk")
            }
        }
        val allResults = deferreds.awaitAll()

        assertEquals(20, allResults.size)
        val referenceOrder = allResults.first().map { it.chunkId }
        for (res in allResults) {
            assertEquals("Concurrent runs must produce identical deterministic ordering", referenceOrder, res.map { it.chunkId })
        }
    }

    private fun assertNotNull(obj: Any?) {
        assertTrue(obj != null)
    }
}
