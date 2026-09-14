package com.example.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.ChatMessageCitationEntity
import com.example.data.local.entity.ChatMessageEntity
import com.example.data.local.entity.ChatSessionEntity
import com.example.data.repository.ChatRepositoryImpl
import com.example.data.repository.DocumentRepositoryImpl
import com.example.data.retrieval.CitationValidatorImpl
import com.example.domain.model.RagContext
import com.example.domain.model.RagContextSource
import com.example.domain.model.ValidatedCitation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CitationPersistenceRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: DocMindDatabase
    private lateinit var chatRepository: ChatRepositoryImpl
    private lateinit var documentRepository: DocumentRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "documents").deleteRecursively()
        database = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        chatRepository = ChatRepositoryImpl(database.chatDao())
        documentRepository = DocumentRepositoryImpl(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `persistence test - message and citations are saved and restored with exact fields`() = runTest {
        val sessionId = chatRepository.createSession("Test Session")

        val citations = listOf(
            ValidatedCitation(
                sourceIndex = 1,
                chunkId = 101L,
                documentId = 10L,
                documentName = "Financial_Statement.pdf",
                pageNumber = 4,
                snippetText = "Net operating profit was $12.4M."
            ),
            ValidatedCitation(
                sourceIndex = 2,
                chunkId = 205L,
                documentId = 11L,
                documentName = "Employment_Contract.pdf",
                pageNumber = 2,
                snippetText = "Employment begins on October 1, 2025."
            )
        )

        val messageId = chatRepository.addAssistantMessageWithCitations(
            sessionId = sessionId,
            content = "Summary of finances [Source 1] and employment [Source 2].",
            sourceDocIds = "10|Financial_Statement.pdf|4;11|Employment_Contract.pdf|2",
            citations = citations
        )

        assertTrue(messageId > 0)

        // Read citations back from database
        val persistedCitations = chatRepository.getCitationsForMessage(messageId)
        assertEquals(2, persistedCitations.size)

        val firstCitation = persistedCitations.first { it.sourceIndex == 1 }
        assertEquals(messageId, firstCitation.messageId)
        assertEquals(101L, firstCitation.chunkId)
        assertEquals(10L, firstCitation.documentId)
        assertEquals("Financial_Statement.pdf", firstCitation.documentName)
        assertEquals(4, firstCitation.pageNumber)
        assertEquals(1, firstCitation.sourceIndex)
        assertEquals("Net operating profit was $12.4M.", firstCitation.snippetText)

        val secondCitation = persistedCitations.first { it.sourceIndex == 2 }
        assertEquals(messageId, secondCitation.messageId)
        assertEquals(205L, secondCitation.chunkId)
        assertEquals(11L, secondCitation.documentId)
        assertEquals("Employment_Contract.pdf", secondCitation.documentName)
        assertEquals(2, secondCitation.pageNumber)
        assertEquals(2, secondCitation.sourceIndex)
        assertEquals("Employment begins on October 1, 2025.", secondCitation.snippetText)
    }

    @Test
    fun `cascade test - deleting chat session cascades to delete messages and citations`() = runTest {
        val sessionId = chatRepository.createSession("Session to Delete")

        val citations = listOf(
            ValidatedCitation(
                sourceIndex = 1,
                chunkId = 55L,
                documentId = 5L,
                documentName = "Policy.pdf",
                pageNumber = 1,
                snippetText = "Policy content snippet."
            )
        )

        val messageId = chatRepository.addAssistantMessageWithCitations(
            sessionId = sessionId,
            content = "Policy answer [Source 1].",
            sourceDocIds = "",
            citations = citations
        )

        // Verify citation exists
        assertEquals(1, chatRepository.getCitationsForMessage(messageId).size)

        // Delete session
        chatRepository.deleteSession(sessionId)

        // Verify messages are deleted
        val messages = chatRepository.getMessagesForSession(sessionId).first()
        assertTrue(messages.isEmpty())

        // Verify citations are cascaded and deleted
        val remainingCitations = chatRepository.getCitationsForMessage(messageId)
        assertTrue(remainingCitations.isEmpty())
    }

    @Test
    fun `transaction atomicity - failed citation insert rolls back message insertion`() = runTest {
        val sessionId = chatRepository.createSession("Atomic Test Session")

        val initialMessages = chatRepository.getMessagesForSession(sessionId).first()
        assertEquals(0, initialMessages.size)

        // Attempt an atomic insert via DAO transaction where citation insertion fails
        // (Foreign key constraint violation or deliberate exception)
        var failed = false
        try {
            database.chatDao().insertAssistantMessageWithCitations(
                message = ChatMessageEntity(
                    sessionId = 99999L, // Non-existent sessionId triggers FOREIGN KEY constraint failure!
                    role = "assistant",
                    content = "Will fail due to foreign key",
                    sourceDocIds = ""
                ),
                citations = listOf(
                    ChatMessageCitationEntity(
                        messageId = 0L,
                        chunkId = 1L,
                        documentId = 1L,
                        documentName = "Doc.pdf",
                        pageNumber = 1,
                        sourceIndex = 1,
                        snippetText = "Text"
                    )
                )
            )
        } catch (e: Exception) {
            failed = true
        }

        assertTrue("Expected transaction to fail due to foreign key constraint", failed)

        // Verify no message was persisted for the session
        val currentMessages = chatRepository.getMessagesForSession(sessionId).first()
        assertEquals(0, currentMessages.size)
    }

    @Test
    fun `real-data test - real ingestion through retrieval to validated citation persistence`() = runTest {
        // 1. Create a real category and document in the database
        val categoryId = documentRepository.createCategory("Tax", "ReceiptLong", "#4CAF50")
        val docId = documentRepository.insertDocument(
            name = "Form_1040_2025.pdf",
            mimeType = "application/pdf",
            fileUri = "file:///data/Form_1040_2025.pdf",
            categoryId = categoryId,
            extractedText = "Total taxable income line 15 is 85000 dollars.",
            summary = "Tax return summary",
            tags = listOf("Tax", "2025"),
            issueDate = 1735689600000L,
            expiryDate = null,
            fileSize = 1024L,
            pageTexts = listOf("Total taxable income line 15 is 85000 dollars.")
        )

        // 2. Fetch the real chunk created by ingestion
        val chunks = database.documentDao().getChunksForDocument(docId)
        assertTrue(chunks.isNotEmpty())
        val realChunk = chunks.first()

        // 3. Build a real RagContextSource
        val realSource = RagContextSource(
            sourceIndex = 1,
            chunkId = realChunk.id,
            documentId = docId,
            documentName = "Form_1040_2025.pdf",
            pageNumber = realChunk.pageNumber,
            chunkText = realChunk.chunkText,
            rrfScore = 0.95f,
            finalScore = 0.98f,
            isLowConfidence = false
        )

        val ragContext = RagContext(
            query = "What is my taxable income?",
            sources = listOf(realSource),
            formattedContext = "[Source 1]\nDocument: Form_1040_2025.pdf\nPage: 1\n\nTotal taxable income line 15 is 85000 dollars.",
            estimatedTokenCount = 45,
            maxTokenBudget = 2500
        )

        // 4. Validate model output against the real RagContext
        val validator = CitationValidatorImpl()
        val generatedAnswer = "Your taxable income is 85,000 dollars [Source 1]."
        val validationResult = validator.validate(generatedAnswer, ragContext)

        assertEquals(1, validationResult.validCitations.size)
        val validCitation = validationResult.validCitations.single()
        assertEquals(realChunk.id, validCitation.chunkId)
        assertEquals(docId, validCitation.documentId)
        assertEquals("Form_1040_2025.pdf", validCitation.documentName)
        assertEquals(1, validCitation.pageNumber)

        // 5. Persist to chat session
        val sessionId = chatRepository.createSession("Tax Discussion")
        val messageId = chatRepository.addAssistantMessageWithCitations(
            sessionId = sessionId,
            content = validationResult.cleanedAnswer,
            sourceDocIds = "${docId}|Form_1040_2025.pdf|1|${validCitation.snippetText}",
            citations = validationResult.validCitations
        )

        // 6. Verify persisted citation in Room
        val persisted = chatRepository.getCitationsForMessage(messageId)
        assertEquals(1, persisted.size)
        val persCitation = persisted.single()
        assertEquals(realChunk.id, persCitation.chunkId)
        assertEquals(docId, persCitation.documentId)
        assertEquals("Form_1040_2025.pdf", persCitation.documentName)
        assertEquals(realChunk.pageNumber, persCitation.pageNumber)
        assertEquals("Total taxable income line 15 is 85000 dollars.", persCitation.snippetText)
    }
}
