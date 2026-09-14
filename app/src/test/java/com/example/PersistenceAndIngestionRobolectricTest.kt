package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AIProvider
import com.example.data.ingestion.DocumentIngestionManager
import com.example.data.ingestion.DocumentSource
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ChatSessionEntity
import com.example.data.ocr.OcrProcessor
import com.example.data.repository.ChatRepositoryImpl
import com.example.data.repository.DocumentRepositoryImpl
import com.example.data.security.SecurityManager
import com.example.domain.model.AiResponse
import com.example.domain.model.ExtractedMetadata
import com.example.domain.model.RagChunkMatch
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
class PersistenceAndIngestionRobolectricTest {
    private lateinit var context: Context
    private lateinit var database: DocMindDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("docmind_security_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        File(context.filesDir, "documents").deleteRecursively()
        File(context.filesDir, "test_inputs").deleteRecursively()
        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `empty chat database can create session insert message and retrieve it`() = runTest {
        val repository = ChatRepositoryImpl(database.chatDao())

        val sessionId = repository.createSession("New conversation")
        repository.addMessage(sessionId, "user", "hello", "")

        val messages = repository.getMessagesForSession(sessionId).first()
        assertEquals(1, messages.size)
        assertEquals(sessionId, messages.single().sessionId)
        assertEquals("hello", messages.single().content)
    }

    @Test
    fun `chat sessions are ordered with latest session first`() = runTest {
        val dao = database.chatDao()
        dao.insertSession(ChatSessionEntity(title = "Old", createdAt = 1L, updatedAt = 1L))
        val newestId = dao.insertSession(ChatSessionEntity(title = "New", createdAt = 2L, updatedAt = 5L))

        val sessions = dao.getAllSessions().first()
        assertEquals(newestId, sessions.first().id)
    }

    @Test
    fun `clear history style flow creates a fresh valid chat session`() = runTest {
        val repository = ChatRepositoryImpl(database.chatDao())
        val firstSession = repository.createSession("First")
        repository.addMessage(firstSession, "user", "before clear", "")

        repository.deleteSession(firstSession)
        val secondSession = repository.createSession("New conversation")

        assertNotEquals(firstSession, secondSession)
        assertTrue(repository.getMessagesForSession(firstSession).first().isEmpty())
        assertNotNull(database.chatDao().getAllSessions().first().single { it.id == secondSession })
    }

    @Test
    fun `create category persists through repository and rejects duplicates`() = runTest {
        val repository = DocumentRepositoryImpl(database)

        val categoryId = repository.createCategory(" Receipts ", "folder", "#616161")
        val categories = repository.getAllCategories().first()

        assertEquals("Receipts", categories.single { it.id == categoryId }.name)
        assertTrue(
            runCatching {
                repository.createCategory("receipts", "folder", "#616161")
            }.isFailure
        )
    }

    @Test
    fun `create category rejects blank names`() = runTest {
        val repository = DocumentRepositoryImpl(database)

        val result = runCatching {
            repository.createCategory("   ", "folder", "#616161")
        }

        assertTrue(result.isFailure)
        assertTrue(repository.getAllCategories().first().isEmpty())
    }

    @Test
    fun `category uniqueness is enforced at database layer`() = runTest {
        val dao = database.categoryDao()
        dao.insertCategory(CategoryEntity(name = "Receipts", iconName = "folder"))

        val result = runCatching {
            dao.insertCategory(CategoryEntity(name = "receipts", iconName = "folder"))
        }

        assertTrue(result.isFailure)
    }

    @Test
    fun `fresh database starts completely empty across all tables`() = runTest {
        val docs = database.documentDao().getAllDocumentsDirect()
        val categories = database.categoryDao().getAllCategoriesDirect()
        val chunks = database.documentDao().getAllChunks()
        val sessions = database.chatDao().getAllSessions().first()

        assertEquals(0, docs.size)
        assertEquals(0, categories.size)
        assertEquals(0, chunks.size)
        assertEquals(0, sessions.size)
    }

    @Test
    fun `insertDocument with zero categories creates general category on demand without foreign key violation`() = runTest {
        val repository = DocumentRepositoryImpl(database)
        val initialCategories = database.categoryDao().getAllCategoriesDirect()
        assertEquals(0, initialCategories.size)

        val docId = repository.insertDocument(
            name = "TestDoc.txt",
            mimeType = "text/plain",
            fileUri = "file:///dummy/path",
            categoryId = 0L,
            extractedText = "Sample content for testing on-demand category creation",
            summary = "Test summary",
            tags = listOf("TestTag"),
            issueDate = null,
            expiryDate = null,
            fileSize = 100L,
            pageTexts = listOf("Sample content for testing on-demand category creation")
        )

        assertTrue(docId > 0)
        val categoriesAfter = database.categoryDao().getAllCategoriesDirect()
        assertEquals(1, categoriesAfter.size)
        assertEquals("General", categoriesAfter.single().name)
        val insertedDoc = database.documentDao().getDocumentByIdDirect(docId)
        assertNotNull(insertedDoc)
        assertEquals(categoriesAfter.single().id, insertedDoc?.categoryId)
    }

    @Test
    fun `set pin stores hash not plaintext and verifies input`() {
        val securityManager = SecurityManager(context)
        securityManager.setPin("1234")

        val prefs = context.getSharedPreferences("docmind_security_prefs", Context.MODE_PRIVATE)
        assertNull(prefs.getString("user_pin", null))
        assertNotEquals("1234", prefs.getString("pin_hash", null))
        assertTrue(securityManager.verifyPin("1234"))
        assertFalse(securityManager.verifyPin("9999"))
    }

    @Test
    fun `auto lock uses background timestamp and timeout`() {
        val securityManager = SecurityManager(context)
        securityManager.setPin("1234")
        assertTrue(securityManager.verifyPin("1234"))
        securityManager.setAutoLockTimeout(5)

        securityManager.markAppBackgrounded(now = 1_000L)
        securityManager.lockIfAutoLockExpired(now = 1_000L + 4 * 60_000L)
        assertFalse(securityManager.isAppLocked.value)

        securityManager.lockIfAutoLockExpired(now = 1_000L + 5 * 60_000L)
        assertTrue(securityManager.isAppLocked.value)
    }

    @Test
    fun `text document ingestion extracts metadata and persists chunks`() = runTest {
        database.categoryDao().insertCategory(
            CategoryEntity(id = 8L, name = "Other", iconName = "folder", colorHex = "#616161")
        )
        val testInputDir = File(context.filesDir, "test_inputs").apply { mkdirs() }
        val sourceFile = File(testInputDir, "membership.txt").apply {
            writeText(
                "Membership Renewal\nDue date: March 4, 2027.\nThis document proves active membership.",
                Charsets.UTF_8
            )
        }
        val repository = DocumentRepositoryImpl(database)
        val manager = DocumentIngestionManager(
            extractor = OcrProcessor(context),
            aiProvider = FixedMetadataProvider(),
            repository = repository
        )

        val result = manager.ingest(
            DocumentSource.PickedFile(
                uri = Uri.fromFile(sourceFile),
                fileName = "membership.txt",
                mimeType = "text/plain"
            )
        ).getOrThrow()

        val document = database.documentDao().getDocumentByIdDirect(result.documentId)
        val chunks = database.documentDao().getChunksForDocument(result.documentId)
        assertNotNull(document)
        assertTrue(document?.extractedText?.contains("Membership Renewal") == true)
        assertEquals(sourceFile.length(), document?.size)
        assertTrue(chunks.isNotEmpty())
        assertTrue(chunks.all { it.pageNumber == 1 })
    }

    @Test
    fun `ingestion deletes copied source when metadata fails`() = runTest {
        val testInputDir = File(context.filesDir, "test_inputs").apply { mkdirs() }
        val sourceFile = File(testInputDir, "failure.txt").apply {
            writeText("Readable text that should be copied first.", Charsets.UTF_8)
        }
        val repository = DocumentRepositoryImpl(database)
        val manager = DocumentIngestionManager(
            extractor = OcrProcessor(context),
            aiProvider = FailingMetadataProvider(),
            repository = repository
        )

        val result = manager.ingest(
            DocumentSource.PickedFile(
                uri = Uri.fromFile(sourceFile),
                fileName = "failure.txt",
                mimeType = "text/plain"
            )
        )

        assertTrue(result.isFailure)
        assertTrue(File(context.filesDir, "documents").listFiles().isNullOrEmpty())
    }

    private open class FixedMetadataProvider : AIProvider {
        override val providerName: String = "Fixed Test Provider"
        override val isCloudBased: Boolean = false

        open override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
            return ExtractedMetadata(
                title = fileName,
                categoryId = 8L,
                summary = "Membership document with renewal date.",
                tags = listOf("Membership", "Renewal"),
                issueDate = null,
                expiryDate = null,
                keyEntities = emptyList()
            )
        }

        override suspend fun generateSummary(text: String, docType: String): String = text
        override suspend fun generateTags(text: String): List<String> = emptyList()
        override suspend fun findImportantDates(text: String): Pair<Long?, Long?> = Pair(null, null)
        override suspend fun answerQuestion(
            query: String,
            contextChunks: List<RagChunkMatch>,
            conversationHistory: List<Pair<String, String>>
        ): AiResponse = AiResponse("ok")
    }

    private class FailingMetadataProvider : FixedMetadataProvider() {
        override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
            error("metadata failed")
        }
    }
}
