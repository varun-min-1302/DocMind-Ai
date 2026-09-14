package com.example.benchmark.suite

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.benchmark.fixtures.BenchmarkDataset
import com.example.benchmark.fixtures.GoldQuerySet
import com.example.benchmark.fixtures.QueryCategory
import com.example.benchmark.metrics.RetrievalMetrics
import com.example.data.embedding.EmbeddingUtils
import com.example.data.embedding.OnnxEmbeddingEngine
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.local.entity.DocumentEntity
import com.example.data.retrieval.HeuristicRerankerImpl
import com.example.data.retrieval.HybridRetrievalServiceImpl
import com.example.data.retrieval.QueryPreprocessor
import com.example.data.retrieval.RankedCandidate
import com.example.data.retrieval.ReciprocalRankFusion
import com.example.data.search.FtsQuerySanitizer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RetrievalCalibrationBenchmarkTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private lateinit var embeddingEngine: OnnxEmbeddingEngine
    private lateinit var hybridService: HybridRetrievalServiceImpl

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()

        val modelFile = listOf(
            File("src/main/assets/models/all-MiniLM-L6-v2/model_qint8_arm64.onnx"),
            File("app/src/main/assets/models/all-MiniLM-L6-v2/model_qint8_arm64.onnx")
        ).firstOrNull { it.exists() } ?: error("model_qint8_arm64.onnx not found")

        val vocabFile = listOf(
            File("src/main/assets/models/all-MiniLM-L6-v2/vocab.txt"),
            File("app/src/main/assets/models/all-MiniLM-L6-v2/vocab.txt")
        ).firstOrNull { it.exists() } ?: error("vocab.txt not found")

        embeddingEngine = OnnxEmbeddingEngine.fromFiles(modelFile, vocabFile)

        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DocMindDatabase.setInstanceForTesting(database)

        // Populate benchmark documents and pre-generate embeddings
        val categoryMap = mutableMapOf<String, Long>()
        for (doc in BenchmarkDataset.allDocuments) {
            val catId = categoryMap.getOrPut(doc.categoryName) {
                database.categoryDao().insertCategory(
                    CategoryEntity(name = doc.categoryName, iconName = "folder", colorHex = "#000000")
                )
            }
            val docId = database.documentDao().insertDocument(
                DocumentEntity(
                    id = doc.id,
                    name = doc.name,
                    mimeType = "application/pdf",
                    fileUri = "file:///${doc.name}",
                    categoryId = catId,
                    extractedText = doc.chunks.joinToString("\n") { it.chunkText },
                    summary = doc.name,
                    isFavorite = doc.isFavorite,
                    modifiedAt = doc.modifiedAt
                )
            )

            for ((idx, chunk) in doc.chunks.withIndex()) {
                val emb = embeddingEngine.generateEmbedding(chunk.chunkText)
                database.documentDao().insertChunk(
                    DocumentChunkEntity(
                        id = chunk.chunkId,
                        documentId = docId,
                        pageNumber = chunk.pageNumber,
                        chunkIndex = idx,
                        chunkText = chunk.chunkText,
                        tokenCount = emb?.tokenCount ?: 30,
                        embeddingData = emb?.blob,
                        embeddingModel = emb?.modelName,
                        embeddingVersion = emb?.modelVersion,
                        contentHash = emb?.contentHash
                    )
                )
            }
        }

        hybridService = HybridRetrievalServiceImpl(
            database = database,
            embeddingEngine = embeddingEngine
        )
    }

    @After
    fun tearDown() {
        DocMindDatabase.setInstanceForTesting(null)
        database.close()
    }

    @Test
    fun `benchmark comparison of all retrieval channels across gold queries`() = runTest {
        val evaluatableCases = GoldQuerySet.cases.filter { it.category != QueryCategory.NEGATIVE }

        // 1. Lexical FTS only
        val ftsResults = evaluatableCases.map { case ->
            val clean = QueryPreprocessor.process(case.query).normalizedQuery
            val sanitized = FtsQuerySanitizer.sanitize(clean)
            val matches = if (sanitized != null) database.documentDao().searchChunksFts(sanitized) else emptyList()
            matches.map { it.chunkId } to case.relevantChunkIds
        }
        val ftsMetrics = RetrievalMetrics.evaluateBatch(ftsResults)

        // 2. Semantic ONNX only
        val semanticResults = evaluatableCases.map { case ->
            val clean = QueryPreprocessor.process(case.query).normalizedQuery
            val qVec = embeddingEngine.generateEmbedding(clean)!!.vector
            val stored = database.documentDao().getStoredEmbeddingChunks()
            val scored = stored.map {
                val vec = EmbeddingUtils.blobToVector(it.embeddingData!!)
                it.chunkId to EmbeddingUtils.cosineSimilarity(qVec, vec)
            }.sortedByDescending { it.second }
            scored.map { it.first } to case.relevantChunkIds
        }
        val semanticMetrics = RetrievalMetrics.evaluateBatch(semanticResults)

        // 3. Hybrid RRF (k=60)
        val hybridResults = evaluatableCases.map { case ->
            val results = hybridService.search(case.query, limit = 20)
            results.map { it.chunkId } to case.relevantChunkIds
        }
        val hybridMetrics = RetrievalMetrics.evaluateBatch(hybridResults)

        // 4. Reranked Hybrid (Top 5)
        val rerankedResults = evaluatableCases.map { case ->
            val results = hybridService.searchReranked(case.query, limit = 5)
            results.map { it.chunkId } to case.relevantChunkIds
        }
        val rerankedMetrics = RetrievalMetrics.evaluateBatch(rerankedResults)

        println("==========================================================================================")
        println("PHASE 3J BENCHMARK: RETRIEVAL CHANNEL COMPARISON (N = ${evaluatableCases.size} Gold Queries)")
        println("==========================================================================================")
        println(String.format("%-18s | %-7s | %-7s | %-7s | %-7s | %-8s | %-6s", "Method", "Hit@1", "Hit@3", "Hit@5", "Hit@10", "Recall@5", "MRR"))
        println("------------------------------------------------------------------------------------------")
        println(String.format("%-18s | %-7.3f | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f", "FTS Only", ftsMetrics.hitRateAt1, ftsMetrics.hitRateAt3, ftsMetrics.hitRateAt5, ftsMetrics.hitRateAt10, ftsMetrics.recallAt5, ftsMetrics.mrr))
        println(String.format("%-18s | %-7.3f | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f", "Semantic Only", semanticMetrics.hitRateAt1, semanticMetrics.hitRateAt3, semanticMetrics.hitRateAt5, semanticMetrics.hitRateAt10, semanticMetrics.recallAt5, semanticMetrics.mrr))
        println(String.format("%-18s | %-7.3f | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f", "Hybrid RRF (k=60)", hybridMetrics.hitRateAt1, hybridMetrics.hitRateAt3, hybridMetrics.hitRateAt5, hybridMetrics.hitRateAt10, hybridMetrics.recallAt5, hybridMetrics.mrr))
        println(String.format("%-18s | %-7.3f | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f", "Reranked Hybrid", rerankedMetrics.hitRateAt1, rerankedMetrics.hitRateAt3, rerankedMetrics.hitRateAt5, rerankedMetrics.hitRateAt10, rerankedMetrics.recallAt5, rerankedMetrics.mrr))
        println("==========================================================================================")

        // Validations
        assertTrue("Hybrid RRF Hit@5 must be >= 0.70", hybridMetrics.hitRateAt5 >= 0.70)
        assertTrue("Reranked Hybrid Hit@5 must be >= 0.70", rerankedMetrics.hitRateAt5 >= 0.70)
        assertTrue("MRR must be non-zero", hybridMetrics.mrr > 0.5)
    }

    @Test
    fun `benchmark RRF k parameter calibration sweep across 20 40 60 80 100`() = runTest {
        val evaluatableCases = GoldQuerySet.cases.filter { it.category != QueryCategory.NEGATIVE }
        val kValues = listOf(20, 40, 60, 80, 100)

        println("==========================================================================================")
        println("PHASE 3J BENCHMARK: RRF k CALIBRATION SWEEP")
        println("==========================================================================================")
        println(String.format("%-8s | %-7s | %-7s | %-7s | %-8s | %-6s", "k Value", "Hit@1", "Hit@3", "Hit@5", "Recall@5", "MRR"))
        println("------------------------------------------------------------------------------------------")

        for (k in kValues) {
            val rrfInstance = ReciprocalRankFusion(k = k)
            val sweepService = HybridRetrievalServiceImpl(
                database = database,
                embeddingEngine = embeddingEngine,
                rrf = rrfInstance
            )

            val sweepResults = evaluatableCases.map { case ->
                val results = sweepService.search(case.query, limit = 20)
                results.map { it.chunkId } to case.relevantChunkIds
            }
            val metrics = RetrievalMetrics.evaluateBatch(sweepResults)
            println(String.format("%-8d | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f", k, metrics.hitRateAt1, metrics.hitRateAt3, metrics.hitRateAt5, metrics.recallAt5, metrics.mrr))
        }
        println("==========================================================================================")
    }

    @Test
    fun `benchmark low-confidence threshold sweep and score distributions`() = runTest {
        val positiveCases = GoldQuerySet.cases.filter { it.category != QueryCategory.NEGATIVE }
        val negativeCases = GoldQuerySet.cases.filter { it.category == QueryCategory.NEGATIVE }

        val positiveScores = mutableListOf<Float>()
        for (case in positiveCases) {
            val res = hybridService.search(case.query, limit = 5)
            res.firstOrNull()?.let { positiveScores.add(it.rrfScore) }
        }

        val negativeScores = mutableListOf<Float>()
        for (case in negativeCases) {
            val res = hybridService.search(case.query, limit = 5)
            res.firstOrNull()?.let { negativeScores.add(it.rrfScore) }
        }

        val thresholds = listOf(0.005f, 0.010f, 0.015f, 0.020f, 0.025f, 0.030f, 0.040f)

        println("==========================================================================================")
        println("PHASE 3J BENCHMARK: LOW-CONFIDENCE THRESHOLD SWEEP (Current Default = 0.020)")
        println("==========================================================================================")
        println("Positive cases top score range: [${positiveScores.minOrNull() ?: 0f} .. ${positiveScores.maxOrNull() ?: 0f}], avg: ${if (positiveScores.isNotEmpty()) positiveScores.average() else 0.0}")
        println("Negative cases top score range: [${negativeScores.minOrNull() ?: 0f} .. ${negativeScores.maxOrNull() ?: 0f}], avg: ${if (negativeScores.isNotEmpty()) negativeScores.average() else 0.0}")
        println("------------------------------------------------------------------------------------------")
        println(String.format("%-10s | %-20s | %-20s", "Threshold", "Pos Flagged LowConf", "Neg Flagged LowConf"))
        println("------------------------------------------------------------------------------------------")

        for (th in thresholds) {
            val posFlagged = positiveScores.count { it < th }
            val negFlagged = negativeScores.count { it < th }
            println(String.format("%-10.3f | %-20s | %-20s", th, "$posFlagged / ${positiveScores.size}", "$negFlagged / ${negativeScores.size}"))
        }
        println("==========================================================================================")
    }

    @Test
    fun `benchmark query preprocessing evaluation raw vs normalized`() = runTest {
        val testQueries = listOf(
            "Invoice   #INV-2026-089   with  spaces" to "Invoice #INV-2026-089 with spaces",
            "port: 8080 / timeout (30s)!" to "port: 8080 / timeout (30s)!",
            "CS-401:   Machine Learning   & Neural Networks..." to "CS-401: Machine Learning & Neural Networks..."
        )

        for ((raw, expectedClean) in testQueries) {
            val processed = QueryPreprocessor.process(raw)
            assertEquals(expectedClean, processed.normalizedQuery)
            assertTrue("Tokens must be extracted", processed.tokens.isNotEmpty())
        }

        val cs401Tokens = QueryPreprocessor.process("CS-401: Machine Learning").tokens
        assertTrue("Tokens preserve technical hyphen", cs401Tokens.contains("CS-401"))
    }
}
