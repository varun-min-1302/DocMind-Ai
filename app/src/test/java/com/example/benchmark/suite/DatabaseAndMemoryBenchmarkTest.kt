package com.example.benchmark.suite

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.embedding.EmbeddingUtils
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.local.entity.DocumentEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseAndMemoryBenchmarkTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DocMindDatabase.setInstanceForTesting(database)
    }

    @After
    fun tearDown() {
        DocMindDatabase.setInstanceForTesting(null)
        database.close()
    }

    @Test
    fun `benchmark Float32 embedding vector BLOB size verification`() {
        val dummyVector = FloatArray(384) { 0.05f }
        val blob = EmbeddingUtils.vectorToBlob(dummyVector)

        assertEquals("Float32 384D embedding BLOB must be exactly 1536 bytes", 1536, blob.size)
        assertEquals(384 * 4, blob.size)

        val restored = EmbeddingUtils.blobToVector(blob)
        assertEquals(384, restored.size)
        assertEquals(0.05f, restored[0], 0.0001f)
    }

    @Test
    fun `benchmark database storage scaling across 100 and 1000 chunks`() = runTest {
        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "ScaleTest", iconName = "scale", colorHex = "#000000")
        )

        val docId = database.documentDao().insertDocument(
            DocumentEntity(
                name = "ScaleDoc.pdf",
                mimeType = "application/pdf",
                fileUri = "file:///scale.pdf",
                categoryId = catId,
                extractedText = "Scale test document content."
            )
        )

        val dummyVector = FloatArray(384) { 0.01f }
        val blob = EmbeddingUtils.vectorToBlob(dummyVector)

        // Measure for 100 chunks
        val chunks100 = (1..100).map { i ->
            DocumentChunkEntity(
                id = i.toLong(),
                documentId = docId,
                pageNumber = 1,
                chunkIndex = i,
                chunkText = "Scale test chunk number $i containing representative text content for database measurement.",
                tokenCount = 25,
                embeddingData = blob,
                embeddingModel = "all-MiniLM-L6-v2-qint8-arm64",
                embeddingVersion = 1,
                contentHash = "hash$i"
            )
        }
        database.documentDao().insertChunks(chunks100)

        val stored100 = database.documentDao().getChunksForDocument(docId)
        assertEquals(100, stored100.size)
        val embeddingBytes100 = stored100.sumOf { it.embeddingData?.size?.toLong() ?: 0L }
        val textBytes100 = stored100.sumOf { it.chunkText.toByteArray(Charsets.UTF_8).size.toLong() }
        assertEquals(100L * 1536L, embeddingBytes100)

        // Insert additional 900 chunks to reach 1,000 chunks
        val chunks900 = (101..1000).map { i ->
            DocumentChunkEntity(
                id = i.toLong(),
                documentId = docId,
                pageNumber = (i / 10) + 1,
                chunkIndex = i,
                chunkText = "Scale test chunk number $i containing representative text content for database measurement.",
                tokenCount = 25,
                embeddingData = blob,
                embeddingModel = "all-MiniLM-L6-v2-qint8-arm64",
                embeddingVersion = 1,
                contentHash = "hash$i"
            )
        }
        database.documentDao().insertChunks(chunks900)

        val stored1000 = database.documentDao().getChunksForDocument(docId)
        assertEquals(1000, stored1000.size)
        val embeddingBytes1000 = stored1000.sumOf { it.embeddingData?.size?.toLong() ?: 0L }
        val textBytes1000 = stored1000.sumOf { it.chunkText.toByteArray(Charsets.UTF_8).size.toLong() }
        assertEquals(1000L * 1536L, embeddingBytes1000)

        println("==========================================================================================")
        println("PHASE 3J BENCHMARK: DATABASE VECTOR & TEXT STORAGE SCALING")
        println("==========================================================================================")
        println(String.format("%-14s | %-16s | %-16s | %-16s", "Chunk Count", "Embedding Storage", "Raw Text Storage", "Total Payload"))
        println("------------------------------------------------------------------------------------------")
        println(String.format("%-14d | %-13.2f KB | %-13.2f KB | %-13.2f KB", 100, embeddingBytes100 / 1024.0, textBytes100 / 1024.0, (embeddingBytes100 + textBytes100) / 1024.0))
        println(String.format("%-14d | %-13.2f MB | %-13.2f KB | %-13.2f MB", 1000, embeddingBytes1000 / (1024.0 * 1024.0), textBytes1000 / 1024.0, (embeddingBytes1000 + textBytes1000) / (1024.0 * 1024.0)))
        println("------------------------------------------------------------------------------------------")
        println(String.format("10,000 chunks (projected): ~%.2f MB embedding storage", (10000L * 1536L) / (1024.0 * 1024.0)))
        println(String.format("100,000 chunks (projected): ~%.2f MB embedding storage", (100000L * 1536L) / (1024.0 * 1024.0)))
        println("==========================================================================================")
    }

    @Test
    fun `benchmark JVM memory footprint measurement`() {
        val runtime = Runtime.getRuntime()
        System.gc()
        val beforeMem = runtime.totalMemory() - runtime.freeMemory()

        val largeVectors = Array(1000) { FloatArray(384) { 0.1f } }
        val afterMem = runtime.totalMemory() - runtime.freeMemory()
        val allocatedBytes = (afterMem - beforeMem).coerceAtLeast(0L)

        println("==========================================================================================")
        println("PHASE 3J BENCHMARK: JVM HEAP ALLOCATION PROFILING")
        println("==========================================================================================")
        println(String.format("Memory Before: %8.2f MB", beforeMem / (1024.0 * 1024.0)))
        println(String.format("Memory After (1000 384D float arrays): %8.2f MB", afterMem / (1024.0 * 1024.0)))
        println(String.format("Delta Allocation: %8.2f KB", allocatedBytes / 1024.0))
        println("==========================================================================================")
        assertTrue(largeVectors.size == 1000)
    }
}
