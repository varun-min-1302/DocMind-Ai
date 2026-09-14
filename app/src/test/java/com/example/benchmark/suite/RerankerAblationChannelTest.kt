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
import com.example.data.search.FtsQuerySanitizer
import com.example.domain.model.DocumentRerankMetadata
import com.example.domain.model.HybridSearchResult
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Section 7 — Reranker Feature Ablation Benchmark.
 *
 * Measures retrieval quality with each individual metadata feature enabled/disabled
 * to verify no single feature causes a major regression.
 *
 * Channels tested (using mock candidates from hybrid RRF):
 *   1. RRF only (no reranker)
 *   2. RRF + category boost only
 *   3. RRF + favorite boost only
 *   4. RRF + recency boost only
 *   5. RRF + diversity only
 *   6. RRF + all features (full reranker)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RerankerAblationChannelTest {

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

        val categoryMap = mutableMapOf<String, Long>()
        for (doc in BenchmarkDataset.allDocuments) {
            val catId = categoryMap.getOrPut(doc.categoryName) {
                database.categoryDao().insertCategory(
                    CategoryEntity(name = doc.categoryName, iconName = "folder", colorHex = "#000000")
                )
            }
            database.documentDao().insertDocument(
                DocumentEntity(
                    id = doc.id, name = doc.name, mimeType = "application/pdf",
                    fileUri = "file:///${doc.name}", categoryId = catId,
                    extractedText = doc.chunks.joinToString("\n") { it.chunkText },
                    summary = doc.name, isFavorite = doc.isFavorite, modifiedAt = doc.modifiedAt
                )
            )
            for ((idx, chunk) in doc.chunks.withIndex()) {
                val emb = embeddingEngine.generateEmbedding(chunk.chunkText)
                database.documentDao().insertChunk(
                    DocumentChunkEntity(
                        id = chunk.chunkId, documentId = doc.id,
                        pageNumber = chunk.pageNumber, chunkIndex = idx,
                        chunkText = chunk.chunkText, tokenCount = emb?.tokenCount ?: 30,
                        embeddingData = emb?.blob, embeddingModel = emb?.modelName,
                        embeddingVersion = emb?.modelVersion, contentHash = emb?.contentHash
                    )
                )
            }
        }

        hybridService = HybridRetrievalServiceImpl(database = database, embeddingEngine = embeddingEngine)
    }

    @After
    fun tearDown() {
        DocMindDatabase.setInstanceForTesting(null)
        database.close()
    }

    @Test
    fun `section7 - reranker feature ablation across gold queries`() = runTest {
        val evaluatableCases = GoldQuerySet.cases.filter { it.category != QueryCategory.NEGATIVE }

        // 1. RRF only baseline (no reranker)
        val rrfResults = evaluatableCases.map { case ->
            val results = hybridService.search(case.query, limit = 5)
            results.map { it.chunkId } to case.relevantChunkIds
        }
        val rrfMetrics = RetrievalMetrics.evaluateBatch(rrfResults)

        // Get RRF top-20 candidates for ablation (reranker variations operate on same input)
        // 2-6: Vary which features are active in the reranker
        val reranker = HeuristicRerankerImpl()
        val fixedNow = System.currentTimeMillis()

        // Build metadata map from DB for all evaluatable docs
        val allDocIds = BenchmarkDataset.allDocuments.map { it.id }.toSet()
        val metaMap = buildMetadataMap(allDocIds)

        // Helper to rerank with only selected signals
        fun rerank(
            candidates: List<HybridSearchResult>,
            query: String,
            useCategory: Boolean,
            useFavorite: Boolean,
            useRecency: Boolean
        ): List<Long> {
            // Build filtered metadata: zero out signals not in use
            val filteredMeta = metaMap.mapValues { (_, m) ->
                m.copy(
                    isFavorite = if (useFavorite) m.isFavorite else false,
                    categoryName = if (useCategory) m.categoryName else null,
                    modifiedAt = if (useRecency) m.modifiedAt else 0L
                )
            }
            return reranker.rerank(query, candidates, filteredMeta, limit = 5, currentTimeMillis = fixedNow)
                .map { it.chunkId }
        }

        // Collect ablation results
        val catResults = mutableListOf<Pair<List<Long>, Set<Long>>>()
        val favResults = mutableListOf<Pair<List<Long>, Set<Long>>>()
        val recResults = mutableListOf<Pair<List<Long>, Set<Long>>>()
        val divResults = mutableListOf<Pair<List<Long>, Set<Long>>>()  // diversity only (no meta boosts)
        val allResults = mutableListOf<Pair<List<Long>, Set<Long>>>()

        for (case in evaluatableCases) {
            val rrfTop20 = hybridService.search(case.query, limit = 20)

            catResults.add(rerank(rrfTop20, case.query, useCategory = true,  useFavorite = false, useRecency = false) to case.relevantChunkIds)
            favResults.add(rerank(rrfTop20, case.query, useCategory = false, useFavorite = true,  useRecency = false) to case.relevantChunkIds)
            recResults.add(rerank(rrfTop20, case.query, useCategory = false, useFavorite = false, useRecency = true)  to case.relevantChunkIds)
            divResults.add(rerank(rrfTop20, case.query, useCategory = false, useFavorite = false, useRecency = false) to case.relevantChunkIds)
            allResults.add(rerank(rrfTop20, case.query, useCategory = true,  useFavorite = true,  useRecency = true)  to case.relevantChunkIds)
        }

        val catMetrics = RetrievalMetrics.evaluateBatch(catResults)
        val favMetrics = RetrievalMetrics.evaluateBatch(favResults)
        val recMetrics = RetrievalMetrics.evaluateBatch(recResults)
        val divMetrics = RetrievalMetrics.evaluateBatch(divResults)
        val allMetrics = RetrievalMetrics.evaluateBatch(allResults)

        println("=========================================================================================")
        println("PHASE 3J SECTION 7: RERANKER FEATURE ABLATION (N = ${evaluatableCases.size} Gold Queries)")
        println("=========================================================================================")
        println(String.format("%-22s | %-7s | %-7s | %-7s | %-8s | %-6s",
            "Channel", "Hit@1", "Hit@3", "Hit@5", "Recall@5", "MRR"))
        println("-----------------------------------------------------------------------------------------")
        println(String.format("%-22s | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f",
            "RRF only (top 5)",
            rrfMetrics.hitRateAt1, rrfMetrics.hitRateAt3, rrfMetrics.hitRateAt5, rrfMetrics.recallAt5, rrfMetrics.mrr))
        println(String.format("%-22s | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f",
            "RRF + category",
            catMetrics.hitRateAt1, catMetrics.hitRateAt3, catMetrics.hitRateAt5, catMetrics.recallAt5, catMetrics.mrr))
        println(String.format("%-22s | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f",
            "RRF + favorite",
            favMetrics.hitRateAt1, favMetrics.hitRateAt3, favMetrics.hitRateAt5, favMetrics.recallAt5, favMetrics.mrr))
        println(String.format("%-22s | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f",
            "RRF + recency",
            recMetrics.hitRateAt1, recMetrics.hitRateAt3, recMetrics.hitRateAt5, recMetrics.recallAt5, recMetrics.mrr))
        println(String.format("%-22s | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f",
            "RRF + diversity",
            divMetrics.hitRateAt1, divMetrics.hitRateAt3, divMetrics.hitRateAt5, divMetrics.recallAt5, divMetrics.mrr))
        println(String.format("%-22s | %-7.3f | %-7.3f | %-7.3f | %-8.3f | %-6.3f",
            "RRF + all features",
            allMetrics.hitRateAt1, allMetrics.hitRateAt3, allMetrics.hitRateAt5, allMetrics.recallAt5, allMetrics.mrr))
        println("=========================================================================================")

        // Safety assertions: no ablation channel should cause catastrophic regression
        // vs RRF baseline (allowing up to 15% tolerance since dataset is small)
        val tolerance = 0.15f
        assertTrue("RRF+category Hit@5 must not fall >15% below RRF baseline",
            catMetrics.hitRateAt5 >= rrfMetrics.hitRateAt5 - tolerance)
        assertTrue("RRF+favorite Hit@5 must not fall >15% below RRF baseline",
            favMetrics.hitRateAt5 >= rrfMetrics.hitRateAt5 - tolerance)
        assertTrue("RRF+recency Hit@5 must not fall >15% below RRF baseline",
            recMetrics.hitRateAt5 >= rrfMetrics.hitRateAt5 - tolerance)
        assertTrue("RRF+diversity Hit@5 must not fall >15% below RRF baseline",
            divMetrics.hitRateAt5 >= rrfMetrics.hitRateAt5 - tolerance)
        assertTrue("RRF+all Hit@5 must not fall >15% below RRF baseline",
            allMetrics.hitRateAt5 >= rrfMetrics.hitRateAt5 - tolerance)
    }

    private suspend fun buildMetadataMap(docIds: Set<Long>): Map<Long, DocumentRerankMetadata> {
        return database.documentDao()
            .getRerankMetadataForDocuments(docIds.toList())
            .associateBy { it.id }
    }
}
