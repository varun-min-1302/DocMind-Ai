package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.local.entity.DocumentEntity
import com.example.data.repository.DocumentRepositoryImpl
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FtsLexicalSearchTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private lateinit var repository: DocumentRepositoryImpl

    private var doc1Id: Long = 0L
    private var doc2Id: Long = 0L

    private var chunkAId: Long = 0L
    private var chunkBId: Long = 0L
    private var chunkCId: Long = 0L
    private var chunkDId: Long = 0L

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = DocumentRepositoryImpl(database)

        // Setup base category and test documents
        database.categoryDao().insertCategory(
            CategoryEntity(id = 1L, name = "General", iconName = "folder", colorHex = "#616161")
        )

        doc1Id = database.documentDao().insertDocument(
            DocumentEntity(
                id = 10L,
                name = "Financial_Policies.pdf",
                mimeType = "application/pdf",
                fileUri = "file:///test/doc1.pdf",
                categoryId = 1L,
                createdAt = 1000L,
                modifiedAt = 1000L,
                size = 1024L,
                pageCount = 2,
                summary = "Financial and insurance policies",
                extractedText = "Annual insurance premium and electricity bills."
            )
        )

        doc2Id = database.documentDao().insertDocument(
            DocumentEntity(
                id = 20L,
                name = "Agreements_Certificates.pdf",
                mimeType = "application/pdf",
                fileUri = "file:///test/doc2.pdf",
                categoryId = 1L,
                createdAt = 2000L,
                modifiedAt = 2000L,
                size = 2048L,
                pageCount = 2,
                summary = "Agreements and credentials",
                extractedText = "Rental agreement and course certificates."
            )
        )

        // Seed realistic test chunks from prompt Section 9
        val chunksDoc1 = listOf(
            DocumentChunkEntity(
                id = 101L,
                documentId = doc1Id,
                pageNumber = 1,
                chunkIndex = 0,
                chunkText = "Annual insurance premium is due on 15 October."
            ),
            DocumentChunkEntity(
                id = 102L,
                documentId = doc1Id,
                pageNumber = 2,
                chunkIndex = 1,
                chunkText = "The electricity bill for September must be paid before 20 October."
            )
        )

        val chunksDoc2 = listOf(
            DocumentChunkEntity(
                id = 201L,
                documentId = doc2Id,
                pageNumber = 1,
                chunkIndex = 0,
                chunkText = "The rental agreement expires on 31 December."
            ),
            DocumentChunkEntity(
                id = 202L,
                documentId = doc2Id,
                pageNumber = 2,
                chunkIndex = 1,
                chunkText = "Machine learning course certificate was issued in June."
            )
        )

        database.documentDao().insertChunks(chunksDoc1)
        database.documentDao().insertChunks(chunksDoc2)

        chunkAId = 101L
        chunkBId = 102L
        chunkCId = 201L
        chunkDId = 202L
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `test 1 - basic search finds correct chunk`() = runTest {
        val results = repository.searchChunksLexical("insurance")
        assertEquals(1, results.size)
        val match = results.single()
        assertEquals(chunkAId, match.chunkId)
        assertEquals(doc1Id, match.documentId)
        assertEquals(1, match.pageNumber)
        assertTrue(match.chunkText.contains("insurance premium"))
        assertTrue(match.snippetText.contains("insurance"))
    }

    @Test
    fun `test 2 - multiple terms query ranks relevant chunk appropriately`() = runTest {
        val results = repository.searchChunksLexical("electricity bill")
        assertFalse(results.isEmpty())
        val top = results.first()
        assertEquals(chunkBId, top.chunkId)
        assertEquals(doc1Id, top.documentId)
        assertTrue(top.chunkText.contains("electricity bill"))
        assertTrue(top.score > 0f)
    }

    @Test
    fun `test 3 - case handling matches equivalently across upper and lower case`() = runTest {
        val lowerResults = repository.searchChunksLexical("insurance")
        val upperResults = repository.searchChunksLexical("INSURANCE")
        val mixedResults = repository.searchChunksLexical("InSuRaNcE")

        assertEquals(1, lowerResults.size)
        assertEquals(1, upperResults.size)
        assertEquals(1, mixedResults.size)

        assertEquals(lowerResults.single().chunkId, upperResults.single().chunkId)
        assertEquals(lowerResults.single().chunkId, mixedResults.single().chunkId)
    }

    @Test
    fun `test 4 - no match returns zero matching chunks`() = runTest {
        val results = repository.searchChunksLexical("quantum")
        assertTrue(results.isEmpty())
    }

    @Test
    fun `test 5 - empty query returns empty list without error or crash`() = runTest {
        val results = repository.searchChunksLexical("")
        assertTrue(results.isEmpty())
    }

    @Test
    fun `test 6 - whitespace query returns empty list without error or crash`() = runTest {
        val results = repository.searchChunksLexical("   \t  \n  ")
        assertTrue(results.isEmpty())
    }

    @Test
    fun `test 7 - special characters and punctuation do not crash search`() = runTest {
        val queries = listOf(
            "insurance*",
            "electricity, bill!",
            "\"rental agreement\"",
            "machine -learning (certificate)?",
            ":::^^^$$$***",
            "premium / due & 15"
        )

        for (query in queries) {
            val results = repository.searchChunksLexical(query)
            assertNotNull(results)
        }
    }

    @Test
    fun `test 8 - insert synchronization makes newly inserted chunk immediately searchable`() = runTest {
        val newChunk = DocumentChunkEntity(
            id = 301L,
            documentId = doc1Id,
            pageNumber = 3,
            chunkIndex = 2,
            chunkText = "Passport renewal application submitted at post office."
        )

        database.documentDao().insertChunks(listOf(newChunk))

        val results = repository.searchChunksLexical("passport")
        assertEquals(1, results.size)
        assertEquals(301L, results.single().chunkId)
        assertTrue(results.single().chunkText.contains("Passport renewal"))
    }

    @Test
    fun `test 9 - update synchronization removes old terms and makes new terms searchable`() = runTest {
        // Verify old text matches first
        val before = repository.searchChunksLexical("rental agreement")
        assertEquals(1, before.size)
        assertEquals(chunkCId, before.single().chunkId)

        // Update Chunk C
        val updatedChunk = DocumentChunkEntity(
            id = chunkCId,
            documentId = doc2Id,
            pageNumber = 1,
            chunkIndex = 0,
            chunkText = "The commercial lease contract expires on 15 January."
        )
        database.documentDao().updateChunk(updatedChunk)

        // Verify old text no longer matches
        val afterOld = repository.searchChunksLexical("rental agreement")
        assertTrue(afterOld.isEmpty())

        // Verify new text matches
        val afterNew = repository.searchChunksLexical("commercial lease")
        assertEquals(1, afterNew.size)
        assertEquals(chunkCId, afterNew.single().chunkId)
    }

    @Test
    fun `test 10 - delete synchronization removes deleted chunk from FTS results`() = runTest {
        // Verify Chunk A matches before deletion
        val before = repository.searchChunksLexical("insurance")
        assertEquals(1, before.size)

        // Delete Chunk A
        database.documentDao().deleteChunkById(chunkAId)

        // Verify Chunk A no longer appears in FTS search
        val after = repository.searchChunksLexical("insurance")
        assertTrue(after.isEmpty())
    }

    @Test
    fun `test 11 - document isolation returns correct chunk and document relationship`() = runTest {
        val resultsDoc1 = repository.searchChunksLexical("insurance")
        val resultsDoc2 = repository.searchChunksLexical("certificate")

        assertEquals(1, resultsDoc1.size)
        assertEquals(doc1Id, resultsDoc1.single().documentId)
        assertEquals(chunkAId, resultsDoc1.single().chunkId)

        assertEquals(1, resultsDoc2.size)
        assertEquals(doc2Id, resultsDoc2.single().documentId)
        assertEquals(chunkDId, resultsDoc2.single().chunkId)
    }

    @Test
    fun `test 12 - fresh installation database contains zero FTS records initially`() = runTest {
        val cleanDb = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(0, cleanDb.documentDao().getFtsChunkCount())
            assertEquals(0, cleanDb.documentDao().getAllChunks().size)
            assertEquals(0, cleanDb.documentDao().getAllDocumentsDirect().size)
            assertEquals(0, cleanDb.categoryDao().getAllCategoriesDirect().size)
        } finally {
            cleanDb.close()
        }
    }
}
