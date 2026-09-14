package com.example.work

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.example.data.embedding.EmbeddingEngineProvider
import com.example.data.embedding.EmbeddingUtils
import com.example.data.embedding.OnnxEmbeddingEngine
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EmbeddingIndexWorkerTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private lateinit var embeddingEngine: OnnxEmbeddingEngine
    private val scheduledDocIds = mutableListOf<Long>()

    private val customEmbeddingScheduler = object : EmbeddingScheduler {
        override fun scheduleDocumentIndexing(documentId: Long) {
            scheduledDocIds.add(documentId)
        }

        override fun scheduleAllPendingIndexing() {
            scheduledDocIds.add(-1L)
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
    fun `document ingestion saves chunks immediately and enqueues indexing without waiting`() = runTest {
        val categoryId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Education", iconName = "school", colorHex = "#4CAF50")
        )

        val repository = DocumentRepositoryImpl(
            database = database,
            embeddingScheduler = customEmbeddingScheduler
        )

        val docId = repository.insertDocument(
            name = "Diploma.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///diploma.pdf",
            categoryId = categoryId,
            extractedText = "Official University Diploma conferring Bachelor of Science in Computer Science.",
            summary = "University Diploma.",
            tags = listOf("Degree"),
            issueDate = 1700000000000L,
            expiryDate = null,
            fileSize = 100000L,
            pageTexts = listOf("Official University Diploma conferring Bachelor of Science in Computer Science.")
        )

        // 1. Chunks are persisted immediately with NULL embeddingData
        val chunks = database.documentDao().getChunksForDocument(docId)
        assertEquals(1, chunks.size)
        val chunk = chunks[0]
        assertNull("Embedding data must be null immediately after ingestion", chunk.embeddingData)

        // 2. FTS lexical search is already 100% operational
        val ftsMatches = database.documentDao().searchChunksFts("diploma*")
        assertEquals(1, ftsMatches.size)
        assertEquals(chunk.id, ftsMatches[0].chunkId)

        // 3. EmbeddingScheduler received the scheduling call
        assertEquals(listOf(docId), scheduledDocIds)
    }

    @Test
    fun `worker processes document chunks and populates embeddingData blob and metadata`() = runTest {
        val categoryId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Medical", iconName = "health", colorHex = "#E91E63")
        )

        val repository = DocumentRepositoryImpl(
            database = database,
            embeddingScheduler = customEmbeddingScheduler
        )

        val docId = repository.insertDocument(
            name = "LabResults.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///lab.pdf",
            categoryId = categoryId,
            extractedText = "Annual comprehensive metabolic blood panel and cholesterol profile.",
            summary = "Lab test report.",
            tags = listOf("Health"),
            issueDate = 1700000000000L,
            expiryDate = null,
            fileSize = 80000L,
            pageTexts = listOf("Annual comprehensive metabolic blood panel and cholesterol profile.")
        )

        // Build and run the worker via TestListenableWorkerBuilder
        val worker = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to docId))
            .build()

        val result = worker.doWork()
        assertTrue(result is ListenableWorker.Result.Success)

        val output = (result as ListenableWorker.Result.Success).outputData
        assertEquals(1, output.getInt(EmbeddingIndexWorker.KEY_PROCESSED_COUNT, -1))
        assertEquals(0, output.getInt(EmbeddingIndexWorker.KEY_SKIPPED_COUNT, -1))

        // Verify chunk in database now has 1,536-byte vector and metadata
        val updatedChunk = database.documentDao().getChunksForDocument(docId)[0]
        assertNotNull(updatedChunk.embeddingData)
        assertEquals(1536, updatedChunk.embeddingData?.size)
        assertEquals("all-MiniLM-L6-v2-qint8-arm64", updatedChunk.embeddingModel)
        assertEquals(1, updatedChunk.embeddingVersion)
        assertEquals(
            EmbeddingUtils.computeSha256(updatedChunk.chunkText),
            updatedChunk.contentHash
        )
        assertTrue(updatedChunk.tokenCount > 0)
        assertTrue(updatedChunk.updatedAt > 0)
    }

    @Test
    fun `idempotent execution skips already indexed chunks with matching content hash`() = runTest {
        val categoryId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Finance", iconName = "money", colorHex = "#009688")
        )

        val repository = DocumentRepositoryImpl(database = database, embeddingScheduler = customEmbeddingScheduler)
        val docId = repository.insertDocument(
            name = "Statement.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///stmt.pdf",
            categoryId = categoryId,
            extractedText = "Bank savings account statement for month end balance.",
            summary = "Bank statement.",
            tags = listOf("Bank"),
            issueDate = null,
            expiryDate = null,
            fileSize = 50000L,
            pageTexts = listOf("Bank savings account statement for month end balance.")
        )

        // First run: processes the chunk
        val worker1 = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to docId))
            .build()
        val result1 = worker1.doWork()
        assertTrue(result1 is ListenableWorker.Result.Success)
        val out1 = (result1 as ListenableWorker.Result.Success).outputData
        assertEquals(1, out1.getInt(EmbeddingIndexWorker.KEY_PROCESSED_COUNT, -1))

        val firstEmbeddingData = database.documentDao().getChunksForDocument(docId)[0].embeddingData
        val firstUpdatedAt = database.documentDao().getChunksForDocument(docId)[0].updatedAt

        // Second run on same document: MUST skip without recomputing
        val worker2 = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to docId))
            .build()
        val result2 = worker2.doWork()
        assertTrue(result2 is ListenableWorker.Result.Success)
        val out2 = (result2 as ListenableWorker.Result.Success).outputData
        assertEquals(0, out2.getInt(EmbeddingIndexWorker.KEY_PROCESSED_COUNT, -1))
        assertEquals(1, out2.getInt(EmbeddingIndexWorker.KEY_SKIPPED_COUNT, -1))

        // Verify data was untouched
        val afterChunk = database.documentDao().getChunksForDocument(docId)[0]
        assertEquals(firstUpdatedAt, afterChunk.updatedAt)
        assertTrue(firstEmbeddingData!!.contentEquals(afterChunk.embeddingData!!))
    }

    @Test
    fun `content drift detection re-embeds chunk when chunkText has changed`() = runTest {
        val categoryId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Tax", iconName = "receipt", colorHex = "#795548")
        )

        val repository = DocumentRepositoryImpl(database = database, embeddingScheduler = customEmbeddingScheduler)
        val docId = repository.insertDocument(
            name = "TaxReturn.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///tax.pdf",
            categoryId = categoryId,
            extractedText = "Initial drafted tax return deductions list.",
            summary = "Tax return draft.",
            tags = listOf("Tax"),
            issueDate = null,
            expiryDate = null,
            fileSize = 60000L,
            pageTexts = listOf("Initial drafted tax return deductions list.")
        )

        // 1. Initial indexing
        val worker1 = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to docId))
            .build()
        worker1.doWork()

        val initialChunk = database.documentDao().getChunksForDocument(docId)[0]
        val initialBlob = initialChunk.embeddingData
        val initialHash = initialChunk.contentHash

        // 2. Modify chunkText in database to simulate OCR update / content drift
        val modifiedText = "Revised finalized tax return with charitable donation credits."
        val modifiedChunk = initialChunk.copy(chunkText = modifiedText)
        database.documentDao().updateChunk(modifiedChunk)

        // 3. Re-run worker: must detect that contentHash != sha256(modifiedText)
        val worker2 = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to docId))
            .build()
        val result2 = worker2.doWork()
        val out2 = (result2 as ListenableWorker.Result.Success).outputData
        assertEquals(1, out2.getInt(EmbeddingIndexWorker.KEY_PROCESSED_COUNT, -1))
        assertEquals(0, out2.getInt(EmbeddingIndexWorker.KEY_SKIPPED_COUNT, -1))

        // 4. Verify updated chunk has new hash and new vector
        val updatedChunk = database.documentDao().getChunksForDocument(docId)[0]
        assertEquals(EmbeddingUtils.computeSha256(modifiedText), updatedChunk.contentHash)
        assertTrue(initialHash != updatedChunk.contentHash)
        assertTrue(!initialBlob!!.contentEquals(updatedChunk.embeddingData!!))
    }

    @Test
    fun `model or version mismatch triggers re-embedding to match current engine`() = runTest {
        val categoryId = database.categoryDao().insertCategory(
            CategoryEntity(name = "General", iconName = "folder", colorHex = "#607D8B")
        )

        val repository = DocumentRepositoryImpl(database = database, embeddingScheduler = customEmbeddingScheduler)
        val docId = repository.insertDocument(
            name = "Note.txt",
            mimeType = "text/plain",
            fileUri = "file:///note.txt",
            categoryId = categoryId,
            extractedText = "Meeting notes regarding project roadmap.",
            summary = "Notes.",
            tags = listOf("Notes"),
            issueDate = null,
            expiryDate = null,
            fileSize = 1000L,
            pageTexts = listOf("Meeting notes regarding project roadmap.")
        )

        // Index initially
        val worker1 = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to docId))
            .build()
        worker1.doWork()

        // Downgrade version to 0
        val chunk = database.documentDao().getChunksForDocument(docId)[0]
        database.documentDao().updateChunk(chunk.copy(embeddingVersion = 0))

        // Re-run worker: must detect version mismatch
        val worker2 = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to docId))
            .build()
        val result2 = worker2.doWork()
        val out2 = (result2 as ListenableWorker.Result.Success).outputData
        assertEquals(1, out2.getInt(EmbeddingIndexWorker.KEY_PROCESSED_COUNT, -1))

        val reindexed = database.documentDao().getChunksForDocument(docId)[0]
        assertEquals(1, reindexed.embeddingVersion)
    }

    @Test
    fun `worker with -1 documentId processes all pending chunks across multiple documents`() = runTest {
        val categoryId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Archive", iconName = "archive", colorHex = "#795548")
        )

        val repository = DocumentRepositoryImpl(database = database, embeddingScheduler = customEmbeddingScheduler)

        // Insert Doc 1
        repository.insertDocument(
            name = "Doc1.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///doc1.pdf",
            categoryId = categoryId,
            extractedText = "First document content text.",
            summary = "Doc 1.",
            tags = listOf("Archive"),
            issueDate = null,
            expiryDate = null,
            fileSize = 10000L,
            pageTexts = listOf("First document content text.")
        )

        // Insert Doc 2
        repository.insertDocument(
            name = "Doc2.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///doc2.pdf",
            categoryId = categoryId,
            extractedText = "Second document content text.",
            summary = "Doc 2.",
            tags = listOf("Archive"),
            issueDate = null,
            expiryDate = null,
            fileSize = 12000L,
            pageTexts = listOf("Second document content text.")
        )

        // Run worker for ALL documents (documentId = -1L)
        val worker = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to -1L))
            .build()

        val result = worker.doWork()
        assertTrue(result is ListenableWorker.Result.Success)
        val out = (result as ListenableWorker.Result.Success).outputData
        assertEquals(2, out.getInt(EmbeddingIndexWorker.KEY_PROCESSED_COUNT, -1))
        assertEquals(0, out.getInt(EmbeddingIndexWorker.KEY_SKIPPED_COUNT, -1))

        // All chunks in database are now embedded
        val allChunks = database.documentDao().getAllChunks()
        assertEquals(2, allChunks.size)
        assertTrue(allChunks.all { it.embeddingData != null && it.embeddingData?.size == 1536 })
    }

    @Test
    fun `empty database completes safely with 0 processed`() = runTest {
        val worker = TestListenableWorkerBuilder<EmbeddingIndexWorker>(context)
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to -1L))
            .build()

        val result = worker.doWork()
        assertTrue(result is ListenableWorker.Result.Success)
        val out = (result as ListenableWorker.Result.Success).outputData
        assertEquals(0, out.getInt(EmbeddingIndexWorker.KEY_PROCESSED_COUNT, -1))
        assertEquals(0, out.getInt(EmbeddingIndexWorker.KEY_TOTAL_CHUNKS, -1))
    }
}
