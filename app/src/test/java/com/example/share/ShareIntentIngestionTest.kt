package com.example.share

import android.content.Context
import android.content.Intent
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
import com.example.data.security.SecurityManager
import com.example.domain.model.AiResponse
import com.example.domain.model.ExtractedMetadata
import com.example.domain.model.RagChunkMatch
import com.example.presentation.share.ShareImportManager
import com.example.presentation.share.SharedDocumentItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareIntentIngestionTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private lateinit var repository: DocumentRepositoryImpl
    private lateinit var ingestionManager: DocumentIngestionManager

    private class TestAiProvider : AIProvider {
        override val providerName: String = "TestShareAiProvider"
        override val isCloudBased: Boolean = false

        override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
            return ExtractedMetadata(
                title = fileName,
                categoryId = 0L,
                summary = "Automated test metadata for share import",
                tags = listOf("shared", "statement"),
                issueDate = null,
                expiryDate = null,
                keyEntities = emptyList()
            )
        }

        override suspend fun generateSummary(text: String, docType: String): String = "Summary"
        override suspend fun generateTags(text: String): List<String> = listOf("shared")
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
        File(context.cacheDir, "shared_temp").deleteRecursively()

        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        // Seed default "Documents" category (ID: 1)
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
        File(context.filesDir, "documents").deleteRecursively()
        File(context.filesDir, "test_inputs").deleteRecursively()
        File(context.cacheDir, "shared_temp").deleteRecursively()
    }

    private fun createTestFile(name: String, content: String): File {
        val dir = File(context.filesDir, "test_inputs").apply { mkdirs() }
        val file = File(dir, name)
        file.writeText(content)
        return file
    }

    @Test
    fun testIsShareIntentRecognizesSendAndSendMultiple() {
        val mainIntent = Intent(Intent.ACTION_MAIN)
        assertFalse(ShareImportManager.isShareIntent(mainIntent))

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
        }
        assertTrue(ShareImportManager.isShareIntent(sendIntent))

        val sendMultipleIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
        }
        assertTrue(ShareImportManager.isShareIntent(sendMultipleIntent))

        assertFalse(ShareImportManager.isShareIntent(null))
    }

    @Test
    fun testExtractSharedItemsFromActionSendPdf() {
        val testFile = createTestFile("bank_statement.pdf", "Sample PDF byte stream data")
        val uri = Uri.fromFile(testFile)

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
        }

        val items = ShareImportManager.extractSharedItems(context, intent)
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals("bank_statement.pdf", item.displayName)
        assertEquals("application/pdf", item.mimeType)
        assertNull(item.temporaryFile)
    }

    @Test
    fun testExtractSharedItemsFromActionSendImage() {
        val testFile = createTestFile("receipt.png", "PNG binary content")
        val uri = Uri.fromFile(testFile)

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
        }

        val items = ShareImportManager.extractSharedItems(context, intent)
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals("receipt.png", item.displayName)
        assertEquals("image/png", item.mimeType)
    }

    @Test
    fun testExtractSharedItemsFromActionSendText() {
        val noteContent = "Important medical prescription notes"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, noteContent)
        }

        val items = ShareImportManager.extractSharedItems(context, intent)
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals("Shared Note.txt", item.displayName)
        assertEquals("text/plain", item.mimeType)
        assertNotNull(item.temporaryFile)
        assertTrue(item.temporaryFile!!.exists())
        assertEquals(noteContent, item.temporaryFile!!.readText())

        // Verify cleanup removes the temporary file
        ShareImportManager.cleanupTemporaryFiles(items)
        assertFalse(item.temporaryFile!!.exists())
    }

    @Test
    fun testExtractSharedItemsFromActionSendMultiple() {
        val file1 = createTestFile("invoice_1.txt", "Invoice 1 contents")
        val file2 = createTestFile("invoice_2.txt", "Invoice 2 contents")
        val uriList = arrayListOf(Uri.fromFile(file1), Uri.fromFile(file2))

        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "text/plain"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uriList)
        }

        val items = ShareImportManager.extractSharedItems(context, intent)
        assertEquals(2, items.size)
        assertEquals("invoice_1.txt", items[0].displayName)
        assertEquals("invoice_2.txt", items[1].displayName)
    }

    @Test
    fun testShareImportAuthoritativeCategoryPlacement() = runTest {
        // 1. Setup user categories
        val bankCatId = repository.createCategory("Bank Documents", "account_balance", "#4CAF50")
        val collegeCatId = repository.createCategory("College Documents", "school", "#FF9800")
        assertTrue(bankCatId > 0)
        assertTrue(collegeCatId > 0)

        // 2. Simulate shared bank statement file
        val file = createTestFile("bank_statement.txt", "Bank Account Statement Balance: $5000")
        val sharedItem = SharedDocumentItem(
            uri = Uri.fromFile(file),
            displayName = file.name,
            mimeType = "text/plain",
            sizeBytes = file.length()
        )

        // 3. User selects "Bank Documents" category
        val selectedCategoryId = bankCatId
        val source = DocumentSource.SharedFile(
            uri = sharedItem.uri,
            fileName = sharedItem.displayName,
            mimeType = sharedItem.mimeType,
            temporaryFile = sharedItem.temporaryFile
        )

        val result = ingestionManager.ingest(source, targetCategoryId = selectedCategoryId)
        assertTrue("Ingestion should succeed", result.isSuccess)
        val docId = result.getOrThrow().documentId

        // 4. Assert document.categoryId == bankCatId
        val doc = repository.getDocumentByIdDirect(docId)
        assertNotNull(doc)
        assertEquals("Target category ID must be bankCatId", selectedCategoryId, doc!!.categoryId)
        assertEquals("Bank Documents", doc.categoryName)

        // 5. Assert document appears in Bank Documents
        val bankDocs = repository.getDocumentsByCategory(bankCatId).first()
        assertEquals(1, bankDocs.size)
        assertEquals(docId, bankDocs.first().id)

        // 6. Assert document does NOT appear in College Documents
        val collegeDocs = repository.getDocumentsByCategory(collegeCatId).first()
        assertTrue("College Documents must be empty", collegeDocs.isEmpty())

        // 7. Assert document does NOT appear in generic/default Documents (ID 1)
        val defaultDocs = repository.getDocumentsByCategory(1L).first()
        assertTrue("Generic Documents category must be empty", defaultDocs.isEmpty())
    }

    @Test
    fun testShareImportNonExistentCategoryFailsWithZeroSilentFallback() = runTest {
        val nonExistentCatId = 8888L

        val file = createTestFile("confidential.txt", "Confidential tax records")
        val source = DocumentSource.SharedFile(
            uri = Uri.fromFile(file),
            fileName = file.name,
            mimeType = "text/plain"
        )

        val result = ingestionManager.ingest(source, targetCategoryId = nonExistentCatId)
        assertTrue("Ingestion must fail for non-existent category", result.isFailure)
        val exception = result.exceptionOrNull()
        assertNotNull(exception)
        assertTrue(exception is IllegalArgumentException)
        assertTrue(exception!!.message!!.contains("does not exist or was deleted"))

        // Verify document was NOT persisted under default category (ID 1)
        val allDocs = repository.getAllDocuments().first()
        assertTrue("No documents should be persisted when target category is invalid", allDocs.isEmpty())
    }

    @Test
    fun testShareImportCancellationCleansUpTemporaryFiles() {
        val noteContent = "Sensitive temporary text from external app"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, noteContent)
        }

        val items = ShareImportManager.extractSharedItems(context, intent)
        assertEquals(1, items.size)
        val tempFile = items.first().temporaryFile
        assertNotNull(tempFile)
        assertTrue(tempFile!!.exists())

        // Simulate user clicking Cancel on the Category Selection bottom sheet
        ShareImportManager.cleanupTemporaryFiles(items)

        // Temporary file must be immediately deleted
        assertFalse("Temporary file must be deleted upon cancel", tempFile.exists())
    }

    @Test
    fun testShareImportMultipleFilesBatchIngestion() = runTest {
        val userCatId = repository.createCategory("Tax Invoices", "receipt", "#9C27B0")

        val file1 = createTestFile("tax_2025.txt", "Tax Return 2025 details")
        val file2 = createTestFile("tax_2026.txt", "Tax Return 2026 details")

        val sources = listOf(
            DocumentSource.SharedFile(Uri.fromFile(file1), file1.name, "text/plain"),
            DocumentSource.SharedFile(Uri.fromFile(file2), file2.name, "text/plain")
        )

        val docIds = mutableListOf<Long>()
        for (source in sources) {
            val res = ingestionManager.ingest(source, targetCategoryId = userCatId)
            assertTrue(res.isSuccess)
            docIds.add(res.getOrThrow().documentId)
        }

        assertEquals(2, docIds.size)

        val categoryDocs = repository.getDocumentsByCategory(userCatId).first()
        assertEquals(2, categoryDocs.size)
        val fetchedIds = categoryDocs.map { it.id }.toSet()
        assertTrue(fetchedIds.containsAll(docIds))
    }

    @Test
    fun testSecurityManagerAppLockedGatesShareFlow() = runTest {
        val securityManager = SecurityManager(context)
        securityManager.setPin("4321")

        // When PIN is set, isAppLocked must be true
        assertTrue("App must be locked", securityManager.isAppLocked.value)

        // Incorrect PIN fails and keeps app locked
        val wrongAttempt = securityManager.verifyPin("0000")
        assertFalse("Wrong PIN should fail", wrongAttempt)
        assertTrue("App must remain locked after wrong PIN", securityManager.isAppLocked.value)

        // Correct PIN unlocks the app
        val correctAttempt = securityManager.verifyPin("4321")
        assertTrue("Correct PIN should succeed", correctAttempt)
        assertFalse("App must be unlocked after correct PIN", securityManager.isAppLocked.value)
    }
}
