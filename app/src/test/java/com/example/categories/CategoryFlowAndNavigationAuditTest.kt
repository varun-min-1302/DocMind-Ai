package com.example.categories

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AIProvider
import com.example.data.ingestion.DocumentIngestionManager
import com.example.data.ingestion.DocumentSource
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.ocr.OcrProcessor
import com.example.data.repository.DocumentRepositoryImpl
import com.example.domain.model.AiResponse
import com.example.domain.model.ExtractedMetadata
import com.example.domain.model.RagChunkMatch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CategoryFlowAndNavigationAuditTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private lateinit var repository: DocumentRepositoryImpl
    private lateinit var ingestionManager: DocumentIngestionManager

    private class TestAiProvider : AIProvider {
        override val providerName: String = "TestProvider"
        override val isCloudBased: Boolean = false

        override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
            return ExtractedMetadata(
                title = fileName,
                categoryId = 0L, // AI provider suggests 0L (no explicit category)
                summary = "Automated test statement",
                tags = listOf("finance", "bank"),
                issueDate = null,
                expiryDate = null,
                keyEntities = emptyList()
            )
        }

        override suspend fun generateSummary(text: String, docType: String): String = "Automated test statement"
        override suspend fun generateTags(text: String): List<String> = listOf("finance", "bank")
        override suspend fun findImportantDates(text: String): Pair<Long?, Long?> = Pair(null, null)
        override suspend fun answerQuestion(
            query: String,
            contextChunks: List<RagChunkMatch>,
            conversationHistory: List<Pair<String, String>>
        ): AiResponse = AiResponse("Answer", emptyList())
    }

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "documents").deleteRecursively()
        File(context.filesDir, "test_inputs").deleteRecursively()

        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        // Seed default categories
        database.categoryDao().insertCategory(
            CategoryEntity(
                id = 1L,
                name = "Documents",
                iconName = "description",
                colorHex = "#2196F3",
                normalizedName = "documents"
            )
        )

        repository = DocumentRepositoryImpl(database)
        ingestionManager = DocumentIngestionManager(
            extractor = OcrProcessor(context),
            aiProvider = TestAiProvider(),
            repository = repository
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun createDummyTestFile(name: String, content: String): File {
        val dir = File(context.filesDir, "test_inputs").apply { mkdirs() }
        val file = File(dir, name)
        file.writeText(content)
        return file
    }

    @Test
    fun testExplicitTargetCategoryIsAuthoritative() = runTest {
        // 1. User creates custom category: "Bank Documents"
        val bankCategoryId = repository.createCategory("Bank Documents", "account_balance", "#4CAF50")
        assertTrue(bankCategoryId > 0)

        // 2. User adds a file and explicitly assigns it to "Bank Documents"
        val testFile = createDummyTestFile("account_statement.txt", "Account statement for August 2026 balance is 5000 USD")
        val source = DocumentSource.PickedFile(
            uri = Uri.fromFile(testFile),
            fileName = testFile.name,
            mimeType = "text/plain"
        )

        val result = ingestionManager.ingest(source, targetCategoryId = bankCategoryId)
        assertTrue("Ingestion should succeed", result.isSuccess)
        val docId = result.getOrThrow().documentId

        // 3. Verify document is assigned to "Bank Documents"
        val doc = repository.getDocumentByIdDirect(docId)
        assertNotNull(doc)
        assertEquals("Document categoryId must match bankCategoryId", bankCategoryId, doc!!.categoryId)
        assertEquals("Bank Documents", doc.categoryName)

        // 4. Verify document appears ONLY under "Bank Documents"
        val bankDocs = repository.getDocumentsByCategory(bankCategoryId).first()
        assertEquals(1, bankDocs.size)
        assertEquals(docId, bankDocs.first().id)

        // 5. Verify document DOES NOT appear under the generic "Documents" category
        val defaultDocs = repository.getDocumentsByCategory(1L).first()
        assertTrue("Default Documents category must be empty", defaultDocs.isEmpty())
    }

    @Test
    fun testExplicitInvalidTargetCategoryThrowsAndDoesNotPersist() = runTest {
        // Supplying a non-existent category must fail with zero silent fallback
        val invalidCatId = 99999L
        val testFile = createDummyTestFile("invalid_cat_test.txt", "Should fail ingestion")
        val source = DocumentSource.PickedFile(
            uri = Uri.fromFile(testFile),
            fileName = testFile.name,
            mimeType = "text/plain"
        )

        val result = ingestionManager.ingest(source, targetCategoryId = invalidCatId)
        assertTrue("Ingestion must fail when targetCategoryId does not exist", result.isFailure)
        val exception = result.exceptionOrNull()
        assertNotNull(exception)
        assertTrue(exception is IllegalArgumentException)
        assertTrue(exception!!.message!!.contains("does not exist or was deleted"))

        // Verify nothing was persisted in the vault
        val allDocs = repository.getAllDocumentsDirect()
        assertTrue("No documents should be saved in the database", allDocs.isEmpty())
    }

    @Test
    fun testNullTargetCategoryUsesIntentionalDefaultCategory() = runTest {
        // When targetCategoryId == null, app intentionally falls back to default category
        val testFile = createDummyTestFile("generic_note.txt", "Some generic content that will be parsed")
        val source = DocumentSource.PickedFile(
            uri = Uri.fromFile(testFile),
            fileName = testFile.name,
            mimeType = "text/plain"
        )

        val result = ingestionManager.ingest(source, targetCategoryId = null)
        assertTrue(result.isSuccess)
        val docId = result.getOrThrow().documentId

        val doc = repository.getDocumentByIdDirect(docId)
        assertNotNull(doc)
        assertEquals(1L, doc!!.categoryId) // Default "Documents" category
    }

    @Test
    fun testEmptyCategoryDocumentListReturnsEmptyWithoutNavigatingElsewhere() = runTest {
        // User creates "Taxes" category with no documents
        val taxesCatId = repository.createCategory("Taxes", "receipt_long", "#FF9800")
        val docs = repository.getDocumentsByCategory(taxesCatId).first()

        // Opening an empty category must return an empty list for that category
        assertTrue("Newly created category must have 0 documents", docs.isEmpty())
    }

    @Test
    fun testUpdateDocumentCategoryMovesDocumentAtomically() = runTest {
        val catA = repository.createCategory("Category A", "folder", "#000000")
        val catB = repository.createCategory("Category B", "folder", "#FFFFFF")

        val testFile = createDummyTestFile("move_doc.txt", "Doc to be moved between categories")
        val source = DocumentSource.PickedFile(
            uri = Uri.fromFile(testFile),
            fileName = testFile.name,
            mimeType = "text/plain"
        )

        val result = ingestionManager.ingest(source, targetCategoryId = catA)
        val docId = result.getOrThrow().documentId

        assertEquals(1, repository.getDocumentsByCategory(catA).first().size)
        assertEquals(0, repository.getDocumentsByCategory(catB).first().size)

        // Move doc to Category B
        repository.updateDocumentCategory(docId, catB)

        val docsAAfter = repository.getDocumentsByCategory(catA).first()
        val docsBAfter = repository.getDocumentsByCategory(catB).first()

        assertEquals(0, docsAAfter.size)
        assertEquals(1, docsBAfter.size)
        assertEquals(docId, docsBAfter.first().id)
        assertEquals("Category B", docsBAfter.first().categoryName)
    }

    @Test
    fun testUpdateDocumentCategoryWithInvalidCategoryFails() = runTest {
        val catA = repository.createCategory("Category A", "folder", "#000000")
        val testFile = createDummyTestFile("test_doc.txt", "Doc text content for testing")
        val source = DocumentSource.PickedFile(
            uri = Uri.fromFile(testFile),
            fileName = testFile.name,
            mimeType = "text/plain"
        )
        val docId = ingestionManager.ingest(source, targetCategoryId = catA).getOrThrow().documentId

        try {
            repository.updateDocumentCategory(docId, 88888L)
            fail("Expected IllegalArgumentException when moving to non-existent category")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("does not exist"))
        }

        // Verify document is still in Category A
        val doc = repository.getDocumentByIdDirect(docId)
        assertNotNull(doc)
        assertEquals(catA, doc!!.categoryId)
    }

    @Test
    fun testDeleteCategorySafelyReassignsDocumentsToFallback() = runTest {
        val catToDelete = repository.createCategory("Temporary", "folder", "#123456")
        val testFile = createDummyTestFile("preserved_doc.txt", "Doc that should survive category deletion")
        val source = DocumentSource.PickedFile(
            uri = Uri.fromFile(testFile),
            fileName = testFile.name,
            mimeType = "text/plain"
        )
        val docId = ingestionManager.ingest(source, targetCategoryId = catToDelete).getOrThrow().documentId

        assertEquals(1, repository.getDocumentsByCategory(catToDelete).first().size)

        // Delete the category
        repository.deleteCategory(catToDelete)

        // Verify category is gone
        val allCategories = database.categoryDao().getAllCategoriesDirect()
        assertNull(allCategories.find { it.id == catToDelete })

        // Verify document still exists and was safely reassigned to fallback category
        val doc = repository.getDocumentByIdDirect(docId)
        assertNotNull("Document must not be deleted when its category is deleted", doc)
        assertNotEquals("Document must have a new category ID", catToDelete, doc!!.categoryId)
        assertEquals("Documents", doc.categoryName)
    }
}
