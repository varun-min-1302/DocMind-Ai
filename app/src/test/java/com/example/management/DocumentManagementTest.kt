package com.example.management

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ingestion.DocumentFileUtils
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.local.entity.DocumentEntity
import com.example.data.repository.DocumentRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class DocumentManagementTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private lateinit var repository: DocumentRepositoryImpl
    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = DocumentRepositoryImpl(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `sanitizeDisplayName strips illegal characters, prevents path traversal, and preserves extension`() {
        // Test illegal characters
        val dirtyName = "My:Report*<Final>?|2026.pdf"
        val cleanName = DocumentFileUtils.sanitizeDisplayName(dirtyName, "pdf")
        assertFalse(cleanName.contains(":"))
        assertFalse(cleanName.contains("*"))
        assertFalse(cleanName.contains("<"))
        assertFalse(cleanName.contains(">"))
        assertFalse(cleanName.contains("?"))
        assertFalse(cleanName.contains("|"))
        assertTrue(cleanName.endsWith(".pdf"))

        // Test path traversal prevention
        val traversalName = "../../../etc/passwd.txt"
        val safeName = DocumentFileUtils.sanitizeDisplayName(traversalName, "txt")
        assertFalse(safeName.contains(".."))
        assertFalse(safeName.contains("/"))
        assertTrue(safeName.endsWith(".txt"))

        // Test extension preservation when user omits extension
        val noExt = "Quarterly_Summary"
        val preservedExt = DocumentFileUtils.sanitizeDisplayName(noExt, "docx")
        assertEquals("Quarterly_Summary.docx", preservedExt)

        // Test fallback for blank or dot-only names
        val blankName = "   "
        val fallback = DocumentFileUtils.sanitizeDisplayName(blankName, "pdf")
        assertTrue(fallback.startsWith("Document"))
        assertTrue(fallback.endsWith(".pdf"))
    }

    @Test
    fun `computeFileSha256 produces consistent and correct hash for file content`() {
        val testFile1 = File(context.cacheDir, "test_hash_1.txt").apply {
            writeText("Hello DocMind AI - Hash Test Content")
        }
        val testFile2 = File(context.cacheDir, "test_hash_2.txt").apply {
            writeText("Hello DocMind AI - Hash Test Content")
        }
        val testFileDifferent = File(context.cacheDir, "test_hash_diff.txt").apply {
            writeText("Different content entirely")
        }

        try {
            val hash1 = DocumentFileUtils.computeFileSha256(testFile1)
            val hash2 = DocumentFileUtils.computeFileSha256(testFile2)
            val hashDiff = DocumentFileUtils.computeFileSha256(testFileDifferent)

            assertTrue(hash1.isNotBlank())
            assertEquals("Identical file content must produce identical hash", hash1, hash2)
            assertNotEquals("Different file content must produce different hash", hash1, hashDiff)
        } finally {
            testFile1.delete()
            testFile2.delete()
            testFileDifferent.delete()
        }
    }

    @Test
    fun `renameDocument updates display name, preserves extension, renames physical file, and updates modifiedAt`() = runTest {
        // Setup category & physical file
        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Personal", iconName = "person", colorHex = "#2196F3", normalizedName = "personal")
        )

        val docDir = File(context.filesDir, "documents").apply { mkdirs() }
        val physicalFile = File(docDir, "original_note.txt").apply {
            writeText("Test notes content for rename test")
        }

        val docId = database.documentDao().insertDocument(
            DocumentEntity(
                name = "original_note.txt",
                mimeType = "text/plain",
                fileUri = "file://${physicalFile.absolutePath}",
                categoryId = catId,
                createdAt = 1000L,
                modifiedAt = 1000L,
                size = physicalFile.length(),
                pageCount = 1,
                summary = "Summary",
                extractedText = "Test notes content for rename test",
                processingStatus = "COMPLETED"
            )
        )

        // Perform rename
        val renameResult = repository.renameDocument(docId, "renamed_note")
        assertTrue("Rename must succeed", renameResult.isSuccess)

        // Verify DB update
        val updatedDoc = repository.getDocumentByIdDirect(docId)
        assertNotNull(updatedDoc)
        assertEquals("renamed_note.txt", updatedDoc?.name)
        assertTrue("modifiedAt timestamp must be updated", (updatedDoc?.modifiedAt ?: 0) > 1000L)

        // Verify physical file was renamed and old file does not exist
        assertFalse("Old file must no longer exist", physicalFile.exists())
        val newUri = updatedDoc?.fileUri ?: ""
        val newPhysicalFile = android.net.Uri.parse(newUri).path?.let { File(it) } ?: File(newUri.removePrefix("file://"))
        assertTrue("New physical file must exist", newPhysicalFile.exists())
        assertEquals("Test notes content for rename test", newPhysicalFile.readText())

        // Cleanup
        newPhysicalFile.delete()
    }

    @Test
    fun `updateDocumentCategory moves document and rejects nonexistent category without silent fallback`() = runTest {
        val catA = database.categoryDao().insertCategory(
            CategoryEntity(name = "Work", iconName = "work", colorHex = "#FF9800", normalizedName = "work")
        )
        val catB = database.categoryDao().insertCategory(
            CategoryEntity(name = "Tax", iconName = "receipt", colorHex = "#4CAF50", normalizedName = "tax")
        )

        val docId = database.documentDao().insertDocument(
            DocumentEntity(
                name = "W2.pdf",
                mimeType = "application/pdf",
                fileUri = "file:///fake/w2.pdf",
                categoryId = catA,
                createdAt = 1000L,
                modifiedAt = 1000L,
                size = 5000L,
                pageCount = 2,
                summary = "W2 tax form",
                extractedText = "W2 tax form text",
                processingStatus = "COMPLETED"
            )
        )

        // Verify initially in category A
        val inCatA = repository.getDocumentsByCategory(catA).first()
        assertEquals(1, inCatA.size)
        assertEquals("W2.pdf", inCatA[0].name)

        // Move to Category B
        repository.updateDocumentCategory(docId, catB)

        val inCatAAfter = repository.getDocumentsByCategory(catA).first()
        assertTrue("Document must no longer appear in old category", inCatAAfter.isEmpty())

        val inCatBAfter = repository.getDocumentsByCategory(catB).first()
        assertEquals(1, inCatBAfter.size)
        assertEquals("W2.pdf", inCatBAfter[0].name)

        // Attempt move to NON-EXISTENT category (ID 999999L) -> must throw exception, NOT fallback silently
        var caughtException = false
        try {
            repository.updateDocumentCategory(docId, 999999L)
        } catch (e: IllegalArgumentException) {
            caughtException = true
        }
        assertTrue("Moving to invalid category must fail with IllegalArgumentException", caughtException)

        // Verify document remains in Category B
        val stillInCatB = repository.getDocumentsByCategory(catB).first()
        assertEquals(1, stillInCatB.size)
    }

    @Test
    fun `copyDocument clones entity, chunks, and creates independent physical file`() = runTest {
        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Contracts", iconName = "description", colorHex = "#9C27B0", normalizedName = "contracts")
        )

        val docDir = File(context.filesDir, "documents").apply { mkdirs() }
        val origFile = File(docDir, "Contract_Orig.txt").apply {
            writeText("Original contract confidential clause.")
        }

        val origDocId = database.documentDao().insertDocument(
            DocumentEntity(
                name = "Contract_Orig.txt",
                mimeType = "text/plain",
                fileUri = "file://${origFile.absolutePath}",
                categoryId = catId,
                createdAt = 1000L,
                modifiedAt = 1000L,
                size = origFile.length(),
                pageCount = 1,
                summary = "Contract summary",
                extractedText = "Original contract confidential clause.",
                processingStatus = "COMPLETED"
            )
        )

        database.documentDao().insertChunks(
            listOf(
                DocumentChunkEntity(
                    id = 501L,
                    documentId = origDocId,
                    pageNumber = 1,
                    chunkIndex = 0,
                    chunkText = "Original contract confidential clause."
                )
            )
        )

        // Copy document
        val copyResult = repository.copyDocument(origDocId)
        assertTrue("Copy operation must succeed", copyResult.isSuccess)
        val copyDocId = copyResult.getOrThrow()
        assertNotEquals("Copy must have a different ID", origDocId, copyDocId)

        // Verify copy in database
        val copyDoc = repository.getDocumentByIdDirect(copyDocId)
        assertNotNull(copyDoc)
        assertTrue("Copy name should indicate copy", copyDoc!!.name.contains("Copy") || copyDoc.name.startsWith("Contract_Orig"))
        assertEquals("Category must match", catId, copyDoc.categoryId)

        // Verify copy physical file is INDEPENDENT from original
        val origPath = android.net.Uri.parse(repository.getDocumentByIdDirect(origDocId)!!.fileUri).path
        val copyPath = android.net.Uri.parse(copyDoc.fileUri).path
        val origUri = origPath?.let { File(it) } ?: File(origFile.absolutePath)
        val copyUri = copyPath?.let { File(it) } ?: File(copyDoc.fileUri.removePrefix("file://"))
        assertNotEquals("Copy must have distinct physical file path", origUri.absolutePath, copyUri.absolutePath)
        assertTrue("Copy physical file must exist", copyUri.exists())
        assertEquals(origFile.readText(), copyUri.readText())

        // Verify chunks cloned
        val copyChunks = database.documentDao().getChunksForDocument(copyDocId)
        assertEquals(1, copyChunks.size)
        assertEquals("Original contract confidential clause.", copyChunks[0].chunkText)

        // Cleanup
        origFile.delete()
        copyUri.delete()
    }

    @Test
    fun `deleteDocument removes DB record, associated chunks, and physically deletes private storage file`() = runTest {
        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Drafts", iconName = "drafts", colorHex = "#795548", normalizedName = "drafts")
        )

        val docDir = File(context.filesDir, "documents").apply { mkdirs() }
        val physicalFile = File(docDir, "temp_delete_test.txt").apply {
            writeText("Delete me completely from private vault.")
        }
        assertTrue(physicalFile.exists())

        val docId = database.documentDao().insertDocument(
            DocumentEntity(
                name = "temp_delete_test.txt",
                mimeType = "text/plain",
                fileUri = "file://${physicalFile.absolutePath}",
                categoryId = catId,
                createdAt = 1000L,
                modifiedAt = 1000L,
                size = physicalFile.length(),
                pageCount = 1,
                summary = "To delete",
                extractedText = "Delete me completely from private vault.",
                processingStatus = "COMPLETED"
            )
        )

        database.documentDao().insertChunks(
            listOf(
                DocumentChunkEntity(
                    id = 601L,
                    documentId = docId,
                    pageNumber = 1,
                    chunkIndex = 0,
                    chunkText = "Chunk to delete"
                )
            )
        )

        // Delete document
        repository.deleteDocument(docId)

        // Verify document deleted from database
        val docAfter = repository.getDocumentByIdDirect(docId)
        assertNull("Document entity must be deleted", docAfter)

        // Verify chunks deleted
        val chunksAfter = database.documentDao().getChunksForDocument(docId)
        assertTrue("Chunks must be removed", chunksAfter.isEmpty())

        // Verify physical file is purged from private storage
        assertFalse("Physical file must be deleted from storage", physicalFile.exists())
    }

    @Test
    fun `archive and restore correctly filters active queries and preserves integrity`() = runTest {
        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "Vault", iconName = "lock", colorHex = "#607D8B", normalizedName = "vault")
        )

        val docId = database.documentDao().insertDocument(
            DocumentEntity(
                name = "ArchivedDoc.pdf",
                mimeType = "application/pdf",
                fileUri = "file:///vault/doc.pdf",
                categoryId = catId,
                createdAt = 1000L,
                modifiedAt = 1000L,
                size = 1024L,
                pageCount = 1,
                summary = "Summary",
                extractedText = "Archived content",
                isFavorite = true,
                processingStatus = "COMPLETED",
                isArchived = false
            )
        )

        // Active state
        assertEquals(1, repository.getAllDocuments().first().size)
        assertEquals(1, repository.getFavoriteDocuments().first().size)
        assertEquals(0, repository.getArchivedDocuments().first().size)

        // Archive
        repository.archiveDocument(docId)

        assertEquals("Archived doc must not be in active list", 0, repository.getAllDocuments().first().size)
        assertEquals("Archived doc must not be in favorites list", 0, repository.getFavoriteDocuments().first().size)
        assertEquals("Archived doc must appear in archived list", 1, repository.getArchivedDocuments().first().size)
        assertEquals("ArchivedDoc.pdf", repository.getArchivedDocuments().first()[0].name)

        // Restore
        repository.restoreDocument(docId)

        assertEquals("Restored doc must return to active list", 1, repository.getAllDocuments().first().size)
        assertEquals("Restored doc must retain favorite state", 1, repository.getFavoriteDocuments().first().size)
        assertEquals("Restored doc must not be in archived list", 0, repository.getArchivedDocuments().first().size)
    }

    @Test
    fun `findDocumentByContentHash detects duplicate files by SHA-256`() = runTest {
        val catId = database.categoryDao().insertCategory(
            CategoryEntity(name = "General", iconName = "folder", colorHex = "#9E9E9E", normalizedName = "general")
        )

        val hash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        val docId = database.documentDao().insertDocument(
            DocumentEntity(
                name = "Existing.pdf",
                mimeType = "application/pdf",
                fileUri = "file:///docs/existing.pdf",
                categoryId = catId,
                createdAt = 1000L,
                modifiedAt = 1000L,
                size = 2048L,
                pageCount = 1,
                summary = "Existing document",
                extractedText = "Existing text",
                contentHash = hash,
                processingStatus = "COMPLETED"
            )
        )

        val found = repository.findDocumentByContentHash(hash)
        assertNotNull(found)
        assertEquals(docId, found?.id)
        assertEquals("Existing.pdf", found?.name)

        val notFound = repository.findDocumentByContentHash("different_hash_value")
        assertNull(notFound)
    }
}
