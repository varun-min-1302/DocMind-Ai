package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.ChatMessageCitationEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Migration2To3Test {

    private lateinit var context: Context
    private val testDbName = "migration_test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getDatabasePath(testDbName).delete()
    }

    @After
    fun tearDown() {
        context.getDatabasePath(testDbName).delete()
    }

    @Test
    fun `migration 2 to 3 preserves realistic data, adds chunk fields, and creates citation table`() = runTest {
        // 1. Create a genuine version 2 database with schema matching Room schema 2.json
        createVersion2Database(testDbName) { db ->
            // Insert Category
            db.execSQL(
                """
                INSERT INTO `categories` (`id`, `name`, `iconName`, `colorHex`, `normalizedName`)
                VALUES (1, 'Education', 'school', '#4CAF50', 'education')
                """.trimIndent()
            )

            // Insert Document
            db.execSQL(
                """
                INSERT INTO `documents` (
                    `id`, `name`, `mimeType`, `fileUri`, `categoryId`,
                    `createdAt`, `modifiedAt`, `size`, `pageCount`,
                    `summary`, `extractedText`, `isFavorite`,
                    `issueDate`, `expiryDate`, `processingStatus`, `thumbnailUri`
                ) VALUES (
                    10, 'Transcript.pdf', 'application/pdf', 'file:///data/docs/transcript.pdf', 1,
                    1700000000000, 1700000500000, 204800, 2,
                    'Official university academic transcript', 'University Transcript Text Page 1 Text Page 2', 1,
                    1690000000000, NULL, 'COMPLETED', NULL
                )
                """.trimIndent()
            )

            // Insert multiple Chunks for Document 10
            db.execSQL(
                """
                INSERT INTO `document_chunks` (`id`, `documentId`, `pageNumber`, `chunkIndex`, `chunkText`, `embeddingJson`)
                VALUES (101, 10, 1, 0, 'Transcript Page 1 Course List', '{"keywords":["gpa","grade"]}')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `document_chunks` (`id`, `documentId`, `pageNumber`, `chunkIndex`, `chunkText`, `embeddingJson`)
                VALUES (102, 10, 2, 1, 'Transcript Page 2 Degree Conferred', '{"keywords":["degree","honors"]}')
                """.trimIndent()
            )

            // Insert Tag
            db.execSQL(
                """
                INSERT INTO `document_tags` (`id`, `documentId`, `tag`)
                VALUES (1, 10, 'Academic')
                """.trimIndent()
            )

            // Insert Chat Session
            db.execSQL(
                """
                INSERT INTO `chat_sessions` (`id`, `title`, `createdAt`, `updatedAt`)
                VALUES (50, 'Academic questions', 1700001000000, 1700001500000)
                """.trimIndent()
            )

            // Insert Chat Messages
            db.execSQL(
                """
                INSERT INTO `chat_messages` (`id`, `sessionId`, `role`, `content`, `sourceDocIds`, `timestamp`)
                VALUES (501, 50, 'user', 'What is my GPA?', '', 1700001100000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `chat_messages` (`id`, `sessionId`, `role`, `content`, `sourceDocIds`, `timestamp`)
                VALUES (502, 50, 'assistant', 'Your GPA is 3.85.', '10|Transcript.pdf|1|Transcript Page 1 Course List', 1700001200000)
                """.trimIndent()
            )
        }

        // 2. Open via Room databaseBuilder with MIGRATION_2_3 to migrate from v2 to v3
        val v3Db = Room.databaseBuilder(context, DocMindDatabase::class.java, testDbName)
            .addMigrations(DocMindDatabase.MIGRATION_1_2, DocMindDatabase.MIGRATION_2_3, DocMindDatabase.MIGRATION_3_4, DocMindDatabase.MIGRATION_4_5)
            .build()

        try {
            // 3. Verify all original records are preserved
            val category = v3Db.categoryDao().getCategoryById(1)
            assertNotNull(category)
            assertEquals("Education", category?.name)
            assertEquals("education", category?.normalizedName)

            val document = v3Db.documentDao().getDocumentByIdDirect(10)
            assertNotNull(document)
            assertEquals("Transcript.pdf", document?.name)
            assertEquals("Official university academic transcript", document?.summary)
            assertEquals(1L, document?.categoryId)
            assertTrue(document?.isFavorite == true)

            // 4. Verify multiple chunks survive with accurate ordering and legacy embeddingJson
            val chunks = v3Db.documentDao().getChunksForDocument(10)
            assertEquals(2, chunks.size)

            val chunk1 = chunks[0]
            assertEquals(101L, chunk1.id)
            assertEquals(10L, chunk1.documentId)
            assertEquals(1, chunk1.pageNumber)
            assertEquals(0, chunk1.chunkIndex)
            assertEquals("Transcript Page 1 Course List", chunk1.chunkText)
            assertEquals("{\"keywords\":[\"gpa\",\"grade\"]}", chunk1.embeddingJson)
            // Verify new Phase 3 fields have safe defaults / NULL
            assertEquals(0, chunk1.tokenCount)
            assertNull(chunk1.embeddingData)
            assertNull(chunk1.embeddingModel)
            assertNull(chunk1.embeddingVersion)
            assertNull(chunk1.contentHash)
            assertEquals(0L, chunk1.createdAt)
            assertEquals(0L, chunk1.updatedAt)

            val chunk2 = chunks[1]
            assertEquals(102L, chunk2.id)
            assertEquals(10L, chunk2.documentId)
            assertEquals(2, chunk2.pageNumber)
            assertEquals(1, chunk2.chunkIndex)
            assertEquals("Transcript Page 2 Degree Conferred", chunk2.chunkText)
            assertEquals("{\"keywords\":[\"degree\",\"honors\"]}", chunk2.embeddingJson)
            assertEquals(0, chunk2.tokenCount)
            assertNull(chunk2.embeddingData)
            assertNull(chunk2.embeddingModel)
            assertNull(chunk2.embeddingVersion)
            assertNull(chunk2.contentHash)
            assertEquals(0L, chunk2.createdAt)
            assertEquals(0L, chunk2.updatedAt)

            // 5. Verify chat sessions and messages survive
            val sessions = v3Db.chatDao().getAllSessions().first()
            assertEquals(1, sessions.size)
            assertEquals(50L, sessions[0].id)
            assertEquals("Academic questions", sessions[0].title)

            val messages = v3Db.chatDao().getMessagesForSession(50).first()
            assertEquals(2, messages.size)
            assertEquals("What is my GPA?", messages[0].content)
            assertEquals("Your GPA is 3.85.", messages[1].content)
            assertEquals("10|Transcript.pdf|1|Transcript Page 1 Course List", messages[1].sourceDocIds)

            // 6. Verify chat_message_citations table functionality
            val citation = ChatMessageCitationEntity(
                messageId = 502,
                chunkId = 101,
                documentId = 10,
                documentName = "Transcript.pdf",
                pageNumber = 1,
                sourceIndex = 1,
                snippetText = "Transcript Page 1 Course List"
            )
            v3Db.chatDao().insertCitations(listOf(citation))

            val retrievedCitations = v3Db.chatDao().getCitationsForMessage(502)
            assertEquals(1, retrievedCitations.size)
            val retrieved = retrievedCitations[0]
            assertEquals(502L, retrieved.messageId)
            assertEquals(101L, retrieved.chunkId)
            assertEquals(10L, retrieved.documentId)
            assertEquals("Transcript.pdf", retrieved.documentName)
            assertEquals(1, retrieved.pageNumber)
            assertEquals(1, retrieved.sourceIndex)
            assertEquals("Transcript Page 1 Course List", retrieved.snippetText)

            // 7. Verify Foreign Key constraint on chat_message_citations (cascade delete)
            v3Db.chatDao().deleteSession(50)
            assertTrue(v3Db.chatDao().getMessagesForSession(50).first().isEmpty())
            assertTrue(v3Db.chatDao().getCitationsForMessage(502).isEmpty())

            // 8. Verify Foreign Key constraint on document_chunks (cascade delete)
            v3Db.documentDao().deleteDocumentById(10)
            assertTrue(v3Db.documentDao().getChunksForDocument(10).isEmpty())

        } finally {
            v3Db.close()
        }
    }

    @Test
    fun `empty version 2 database migrates to version 3 cleanly`() = runTest {
        // Create an empty v2 database
        createVersion2Database(testDbName) { /* no rows inserted */ }

        // Open via Room to trigger MIGRATION_2_3
        val v3Db = Room.databaseBuilder(context, DocMindDatabase::class.java, testDbName)
            .addMigrations(DocMindDatabase.MIGRATION_1_2, DocMindDatabase.MIGRATION_2_3, DocMindDatabase.MIGRATION_3_4, DocMindDatabase.MIGRATION_4_5)
            .build()

        try {
            assertTrue(v3Db.categoryDao().getAllCategories().first().isEmpty())
            assertTrue(v3Db.documentDao().getAllDocumentsDirect().isEmpty())
            assertTrue(v3Db.documentDao().getAllChunks().isEmpty())
            assertTrue(v3Db.chatDao().getAllSessions().first().isEmpty())
        } finally {
            v3Db.close()
        }
    }

    @Test
    fun `v3 database supports populating all new chunk fields including blob`() = runTest {
        val v3Db = Room.inMemoryDatabaseBuilder(context, DocMindDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val catId = v3Db.categoryDao().insertCategory(
                com.example.data.local.entity.CategoryEntity(name = "Tax", iconName = "receipt", colorHex = "#000000")
            )
            val docId = v3Db.documentDao().insertDocument(
                com.example.data.local.entity.DocumentEntity(
                    name = "W2.pdf",
                    mimeType = "application/pdf",
                    fileUri = "file:///w2.pdf",
                    categoryId = catId,
                    size = 1000,
                    pageCount = 1,
                    summary = "W2 Form",
                    extractedText = "W2 Tax Form Text"
                )
            )

            val mockEmbedding = ByteArray(1536) { (it % 128).toByte() }
            val chunk = com.example.data.local.entity.DocumentChunkEntity(
                documentId = docId,
                pageNumber = 1,
                chunkIndex = 0,
                chunkText = "W2 Tax Form Text",
                tokenCount = 4,
                embeddingData = mockEmbedding,
                embeddingModel = "all-MiniLM-L6-v2-qint8-arm64",
                embeddingVersion = 1,
                contentHash = "mock-sha-256-hash",
                createdAt = 1710000000000L,
                updatedAt = 1710000005000L
            )
            v3Db.documentDao().insertChunks(listOf(chunk))

            val loaded = v3Db.documentDao().getChunksForDocument(docId)
            assertEquals(1, loaded.size)
            val loadedChunk = loaded[0]
            assertEquals(4, loadedChunk.tokenCount)
            assertNotNull(loadedChunk.embeddingData)
            assertArrayEquals(mockEmbedding, loadedChunk.embeddingData)
            assertEquals("all-MiniLM-L6-v2-qint8-arm64", loadedChunk.embeddingModel)
            assertEquals(1, loadedChunk.embeddingVersion)
            assertEquals("mock-sha-256-hash", loadedChunk.contentHash)
            assertEquals(1710000000000L, loadedChunk.createdAt)
            assertEquals(1710000005000L, loadedChunk.updatedAt)
        } finally {
            v3Db.close()
        }
    }

    private fun createVersion2Database(dbName: String, populate: (SupportSQLiteDatabase) -> Unit) {
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    // Exact DDL from Room schema 2.json
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `iconName` TEXT NOT NULL, `colorHex` TEXT NOT NULL, `normalizedName` TEXT NOT NULL)"
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_normalizedName` ON `categories` (`normalizedName`)"
                    )

                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `fileUri` TEXT NOT NULL, `categoryId` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `modifiedAt` INTEGER NOT NULL, `size` INTEGER NOT NULL, `pageCount` INTEGER NOT NULL, `summary` TEXT NOT NULL, `extractedText` TEXT NOT NULL, `isFavorite` INTEGER NOT NULL, `issueDate` INTEGER, `expiryDate` INTEGER, `processingStatus` TEXT NOT NULL, `thumbnailUri` TEXT, FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET DEFAULT )"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_categoryId` ON `documents` (`categoryId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_isFavorite` ON `documents` (`isFavorite`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_expiryDate` ON `documents` (`expiryDate`)")

                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `document_chunks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `documentId` INTEGER NOT NULL, `pageNumber` INTEGER NOT NULL, `chunkIndex` INTEGER NOT NULL, `chunkText` TEXT NOT NULL, `embeddingJson` TEXT NOT NULL, FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_chunks_documentId` ON `document_chunks` (`documentId`)")

                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `document_tags` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `documentId` INTEGER NOT NULL, `tag` TEXT NOT NULL, FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_tags_documentId` ON `document_tags` (`documentId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_tags_tag` ON `document_tags` (`tag`)")

                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `chat_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
                    )

                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `role` TEXT NOT NULL, `content` TEXT NOT NULL, `sourceDocIds` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `chat_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_sessionId` ON `chat_messages` (`sessionId`)")

                    // Room master table for v2 identity hash
                    db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                    db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'f781b0a04694d08e4e7f47340db3acb3')")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        val db = helper.writableDatabase
        try {
            populate(db)
        } finally {
            db.close()
            helper.close()
        }
    }
}
