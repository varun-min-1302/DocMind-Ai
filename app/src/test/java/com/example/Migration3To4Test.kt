package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.ChatMessageCitationEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.repository.DocumentRepositoryImpl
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Migration3To4Test {

    private lateinit var context: Context
    private val testDbName = "migration_3_4_test.db"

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
    fun `migration 3 to 4 preserves existing data, creates FTS table, and indexes existing chunks`() = runTest {
        // 1. Create genuine version 3 database matching Room schema 3.json
        createVersion3Database(testDbName) { db ->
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
                    'Academic transcript summary', 'Full text of transcript', 1,
                    1690000000000, NULL, 'COMPLETED', NULL
                )
                """.trimIndent()
            )

            // Insert Chunks with Phase 3A columns
            db.execSQL(
                """
                INSERT INTO `document_chunks` (
                    `id`, `documentId`, `pageNumber`, `chunkIndex`, `chunkText`, `embeddingJson`,
                    `tokenCount`, `embeddingData`, `embeddingModel`, `embeddingVersion`, `contentHash`,
                    `createdAt`, `updatedAt`
                ) VALUES (
                    101, 10, 1, 0, 'Official university academic course transcript', '{"keywords":["gpa"]}',
                    6, NULL, 'model-v1', 1, 'hash-101', 1700000000000, 1700000000000
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `document_chunks` (
                    `id`, `documentId`, `pageNumber`, `chunkIndex`, `chunkText`, `embeddingJson`,
                    `tokenCount`, `embeddingData`, `embeddingModel`, `embeddingVersion`, `contentHash`,
                    `createdAt`, `updatedAt`
                ) VALUES (
                    102, 10, 2, 1, 'Bachelor of Science degree awarded with honors', '{"keywords":["degree"]}',
                    8, NULL, 'model-v1', 1, 'hash-102', 1700000000000, 1700000000000
                )
                """.trimIndent()
            )

            // Insert Chat Session
            db.execSQL(
                """
                INSERT INTO `chat_sessions` (`id`, `title`, `createdAt`, `updatedAt`)
                VALUES (50, 'Academic questions', 1700001000000, 1700001500000)
                """.trimIndent()
            )

            // Insert Chat Message
            db.execSQL(
                """
                INSERT INTO `chat_messages` (`id`, `sessionId`, `role`, `content`, `sourceDocIds`, `timestamp`)
                VALUES (501, 50, 'user', 'What degree was awarded?', '', 1700001010000)
                """.trimIndent()
            )

            // Insert Citation
            db.execSQL(
                """
                INSERT INTO `chat_message_citations` (`id`, `messageId`, `chunkId`, `documentId`, `documentName`, `pageNumber`, `sourceIndex`, `snippetText`)
                VALUES (601, 501, 102, 10, 'Transcript.pdf', 2, 1, 'Bachelor of Science degree awarded')
                """.trimIndent()
            )
        }

        // 2. Open via Room v4 with MIGRATION_3_4
        val v4Db = Room.databaseBuilder(context, DocMindDatabase::class.java, testDbName)
            .addMigrations(
                DocMindDatabase.MIGRATION_1_2,
                DocMindDatabase.MIGRATION_2_3,
                DocMindDatabase.MIGRATION_3_4,
                DocMindDatabase.MIGRATION_4_5
            )
            .build()

        try {
            // Verify existing categories, documents, and chunks are fully preserved
            val categories = v4Db.categoryDao().getAllCategories().first()
            assertEquals(1, categories.size)
            assertEquals("Education", categories[0].name)

            val docs = v4Db.documentDao().getAllDocumentsDirect()
            assertEquals(1, docs.size)
            assertEquals("Transcript.pdf", docs[0].name)

            val chunks = v4Db.documentDao().getChunksForDocument(10)
            assertEquals(2, chunks.size)
            assertEquals("Official university academic course transcript", chunks[0].chunkText)
            assertEquals("Bachelor of Science degree awarded with honors", chunks[1].chunkText)

            // Verify citations preserved
            val citations = v4Db.chatDao().getCitationsForMessage(501)
            assertEquals(1, citations.size)
            assertEquals("Transcript.pdf", citations[0].documentName)

            // 3. Verify FTS table exists and has indexed existing chunks
            assertEquals(2, v4Db.documentDao().getFtsChunkCount())

            // 4. Verify lexical search works on pre-existing chunks after migration
            val repository = DocumentRepositoryImpl(v4Db)
            val searchTranscript = repository.searchChunksLexical("transcript")
            assertEquals(1, searchTranscript.size)
            assertEquals(101L, searchTranscript.single().chunkId)

            val searchDegree = repository.searchChunksLexical("degree honors")
            assertEquals(1, searchDegree.size)
            assertEquals(102L, searchDegree.single().chunkId)

        } finally {
            v4Db.close()
        }
    }

    @Test
    fun `empty version 3 database migrates to version 4 cleanly with zero initial records`() = runTest {
        createVersion3Database(testDbName) { /* empty */ }

        val v4Db = Room.databaseBuilder(context, DocMindDatabase::class.java, testDbName)
            .addMigrations(
                DocMindDatabase.MIGRATION_1_2,
                DocMindDatabase.MIGRATION_2_3,
                DocMindDatabase.MIGRATION_3_4,
                DocMindDatabase.MIGRATION_4_5
            )
            .build()

        try {
            assertEquals(0, v4Db.categoryDao().getAllCategoriesDirect().size)
            assertEquals(0, v4Db.documentDao().getAllDocumentsDirect().size)
            assertEquals(0, v4Db.documentDao().getAllChunks().size)
            assertEquals(0, v4Db.documentDao().getFtsChunkCount())
            assertEquals(0, v4Db.chatDao().getAllSessions().first().size)
        } finally {
            v4Db.close()
        }
    }

    @Test
    fun `after migration 3 to 4, new chunk operations automatically sync to FTS virtual table`() = runTest {
        createVersion3Database(testDbName) { db ->
            db.execSQL(
                "INSERT INTO `categories` (`id`, `name`, `iconName`, `colorHex`, `normalizedName`) VALUES (1, 'General', 'folder', '#616161', 'general')"
            )
            db.execSQL(
                "INSERT INTO `documents` (`id`, `name`, `mimeType`, `fileUri`, `categoryId`, `createdAt`, `modifiedAt`, `size`, `pageCount`, `summary`, `extractedText`, `isFavorite`, `processingStatus`) VALUES (1, 'Doc.txt', 'text/plain', 'file:///d.txt', 1, 100, 100, 10, 1, 'Sum', 'Text', 0, 'COMPLETED')"
            )
        }

        val v4Db = Room.databaseBuilder(context, DocMindDatabase::class.java, testDbName)
            .addMigrations(
                DocMindDatabase.MIGRATION_1_2,
                DocMindDatabase.MIGRATION_2_3,
                DocMindDatabase.MIGRATION_3_4,
                DocMindDatabase.MIGRATION_4_5
            )
            .build()

        try {
            val repository = DocumentRepositoryImpl(v4Db)

            // Insert new chunk
            val chunk = DocumentChunkEntity(
                id = 1L,
                documentId = 1L,
                pageNumber = 1,
                chunkIndex = 0,
                chunkText = "Confidential business audit findings and recommendations."
            )
            v4Db.documentDao().insertChunks(listOf(chunk))

            assertEquals(1, v4Db.documentDao().getFtsChunkCount())
            val findAudit = repository.searchChunksLexical("confidential audit")
            assertEquals(1, findAudit.size)
            assertEquals(1L, findAudit.single().chunkId)

            // Update chunk
            v4Db.documentDao().updateChunk(
                chunk.copy(chunkText = "Public annual financial review and balance sheet.")
            )
            assertTrue(repository.searchChunksLexical("confidential audit").isEmpty())
            val findFinancial = repository.searchChunksLexical("financial review")
            assertEquals(1, findFinancial.size)

            // Delete chunk
            v4Db.documentDao().deleteChunkById(1L)
            assertTrue(repository.searchChunksLexical("financial review").isEmpty())
            assertEquals(0, v4Db.documentDao().getFtsChunkCount())

        } finally {
            v4Db.close()
        }
    }

    private fun createVersion3Database(dbName: String, populate: (SupportSQLiteDatabase) -> Unit) {
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    // DDL from Room schema 3.json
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
                        "CREATE TABLE IF NOT EXISTS `document_chunks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `documentId` INTEGER NOT NULL, `pageNumber` INTEGER NOT NULL, `chunkIndex` INTEGER NOT NULL, `chunkText` TEXT NOT NULL, `embeddingJson` TEXT NOT NULL, `tokenCount` INTEGER NOT NULL DEFAULT 0, `embeddingData` BLOB DEFAULT NULL, `embeddingModel` TEXT DEFAULT NULL, `embeddingVersion` INTEGER DEFAULT NULL, `contentHash` TEXT DEFAULT NULL, `createdAt` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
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

                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `chat_message_citations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `messageId` INTEGER NOT NULL, `chunkId` INTEGER, `documentId` INTEGER NOT NULL, `documentName` TEXT NOT NULL, `pageNumber` INTEGER NOT NULL, `sourceIndex` INTEGER NOT NULL, `snippetText` TEXT NOT NULL, FOREIGN KEY(`messageId`) REFERENCES `chat_messages`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_message_citations_messageId` ON `chat_message_citations` (`messageId`)")

                    // Room master table for v3 identity hash
                    db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                    db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '64728757de1bdc148a7af6edf95cceca')")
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
