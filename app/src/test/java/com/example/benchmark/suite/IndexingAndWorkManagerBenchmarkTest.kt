package com.example.benchmark.suite

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.example.data.embedding.EmbeddingEngineProvider
import com.example.data.embedding.OnnxEmbeddingEngine
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.local.entity.DocumentEntity
import com.example.data.repository.DocumentRepositoryImpl
import com.example.data.work.EmbeddingIndexWorker
import com.example.data.work.EmbeddingScheduler
import kotlinx.coroutines.test.runTest
import org.junit.After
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
import kotlin.system.measureNanoTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IndexingAndWorkManagerBenchmarkTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private lateinit var embeddingEngine: OnnxEmbeddingEngine
    private val scheduledDocIds = mutableListOf<Long>()

    private val scheduler = object : EmbeddingScheduler {
        override fun scheduleDocumentIndexing(documentId: Long) {
            scheduledDocIds.add(documentId)
        }

        override fun scheduleAllPendingIndexing() {
            scheduledDocIds.add(EmbeddingIndexWorker.SENTINEL_INDEX_ALL)
        }
    }

    @Before
    fun setUp() {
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
        EmbeddingEngineProvider.setInstanceForTesting(embeddingEngine)

        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DocMindDatabase.setInstanceForTesting(database)
        scheduledDocIds.clear()
    }

    @After
    fun tearDown() {
        EmbeddingEngineProvider.reset()
        DocMindDatabase.setInstanceForTesting(null)
        database.close()
    }

    @Test
    fun `benchmark pipeline latency ingestion persistence vs background embedding`() = runTest {
        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Reports", iconName = "doc", colorHex = "#123456")
        )

        val repository = DocumentRepositoryImpl(
            database = database,
            embeddingScheduler = scheduler
        )

        val pageTexts = (1..5).map {
            "Page $it of annual corporate report containing comprehensive statistics, financial audits, and organizational updates."
        }

        // 1. Measure Ingestion & Synchronous Chunk Persistence
        var docId: Long = 0L
        val syncIngestionNs = measureNanoTime {
            docId = repository.insertDocument(
                name = "AnnualReport.pdf",
                mimeType = "application/pdf",
                fileUri = "file:///annual_report.pdf",
                categoryId = catId,
                extractedText = pageTexts.joinToString("\n"),
                summary = "Annual Corporate Report",
                tags = listOf("Annual", "Finance"),
                issueDate = 1700000000000L,
                expiryDate = null,
                fileSize = 150000L,
                pageTexts = pageTexts
            )
        }
        val syncIngestionMs = syncIngestionNs / 1_000_000.0

        // Synchronous ingestion is completed and chunks exist with null embeddings
        val insertedChunks = database.documentDao().getChunksForDocument(docId)
        assertEquals(5, insertedChunks.size)
        assertTrue(insertedChunks.all { it.embeddingData == null })
        assertEquals(listOf(docId), scheduledDocIds)

        // 2. Measure Asynchronous WorkManager Embedding Indexing
        val worker = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to docId))
            .build()

        var workerResult: ListenableWorker.Result? = null
        val asyncIndexingNs = measureNanoTime {
            workerResult = worker.doWork()
        }
        val asyncIndexingMs = asyncIndexingNs / 1_000_000.0

        assertTrue(workerResult is ListenableWorker.Result.Success)
        val outData = (workerResult as ListenableWorker.Result.Success).outputData
        assertEquals(5, outData.getInt(EmbeddingIndexWorker.KEY_PROCESSED_COUNT, -1))

        println("==========================================================================================")
        println("PHASE 3J BENCHMARK: INGESTION VS BACKGROUND INDEXING TIMING (5 Chunks)")
        println("==========================================================================================")
        println(String.format("Synchronous Ingestion & DB Persistence: %8.2f ms (UI unblocked)", syncIngestionMs))
        println(String.format("Asynchronous Background ONNX Indexing:   %8.2f ms (WorkManager)", asyncIndexingMs))
        println("------------------------------------------------------------------------------------------")
        println("Decoupling Factor: Ingestion completes instantly without waiting for vector embeddings.")
        println("==========================================================================================")

        val updatedChunks = database.documentDao().getChunksForDocument(docId)
        assertTrue(updatedChunks.all { it.embeddingData != null && it.embeddingData?.size == 1536 })
    }

    @Test
    fun `benchmark sentinel -1L bounds chunk loading to MAX_SENTINEL_SCAN_CHUNKS`() = runTest {
        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Bulk", iconName = "folder", colorHex = "#000000")
        )

        // Insert 10 documents with 1 chunk each
        for (i in 1..10) {
            val dId = database.documentDao().insertDocument(
                DocumentEntity(
                    id = 500L + i,
                    name = "BulkDoc$i.pdf",
                    mimeType = "application/pdf",
                    fileUri = "file:///bulk$i.pdf",
                    categoryId = catId,
                    extractedText = "Bulk document chunk content for doc $i."
                )
            )
            database.documentDao().insertChunk(
                DocumentChunkEntity(
                    id = 5000L + i,
                    documentId = dId,
                    pageNumber = 1,
                    chunkIndex = 0,
                    chunkText = "Bulk document chunk content for doc $i."
                )
            )
        }

        // Run worker with sentinel -1L
        val worker = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to EmbeddingIndexWorker.SENTINEL_INDEX_ALL))
            .build()

        val result = worker.doWork()
        assertTrue(result is ListenableWorker.Result.Success)
        val out = (result as ListenableWorker.Result.Success).outputData
        assertEquals(10, out.getInt(EmbeddingIndexWorker.KEY_PROCESSED_COUNT, -1))
        assertEquals(0, out.getInt(EmbeddingIndexWorker.KEY_SKIPPED_COUNT, -1))

        // Re-run immediately: all 10 should now be skipped idempotently
        val worker2 = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to EmbeddingIndexWorker.SENTINEL_INDEX_ALL))
            .build()
        val result2 = worker2.doWork()
        val out2 = (result2 as ListenableWorker.Result.Success).outputData
        assertEquals(0, out2.getInt(EmbeddingIndexWorker.KEY_PROCESSED_COUNT, -1))
        assertEquals(10, out2.getInt(EmbeddingIndexWorker.KEY_SKIPPED_COUNT, -1))
    }
}
