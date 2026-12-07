package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.database.DocMindDatabase
import com.example.data.repository.DocumentRepositoryImpl
import kotlinx.coroutines.flow.first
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Migration4To5Test {

    private lateinit var context: Context
    private val testDbName = "migration_4_5_test.db"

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
    fun `migration 4 to 5 preserves existing data, adds isArchived and contentHash columns and indices`() = runTest {
        // 1. Create genuine version 4 database
        createVersion4Database(testDbName) { db ->
            db.execSQL(
                """
                INSERT INTO `categories` (`id`, `name`, `iconName`, `colorHex`, `normalizedName`)
                VALUES (1, 'Finance', 'payments', '#4CAF50', 'finance')
                """.trimIndent()
            )

            db.execSQL(
                """
                INSERT INTO `documents` (
                    `id`, `name`, `mimeType`, `fileUri`, `categoryId`,
                    `createdAt`, `modifiedAt`, `size`, `pageCount`,
                    `summary`, `extractedText`, `isFavorite`,
                    `issueDate`, `expiryDate`, `processingStatus`, `thumbnailUri`
                ) VALUES (
                    10, 'BankStatement.pdf', 'application/pdf', 'file:///data/docs/bank.pdf', 1,
                    1700000000000, 1700000500000, 102400, 3,
                    'Monthly bank statement', 'Transactions and balances', 1,
                    1690000000000, NULL, 'COMPLETED', NULL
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
                    101, 10, 1, 0, 'Opening balance USD 5,000.00', '{"keywords":["balance"]}',
                    6, NULL, 'model-v1', 1, 'hash-101', 1700000000000, 1700000000000
                )
                """.trimIndent()
            )

            // Index in FTS table
            db.execSQL(
                """
                INSERT INTO `document_chunks_fts` (`rowid`, `chunkText`) VALUES (101, 'Opening balance USD 5,000.00')
                """.trimIndent()
            )
        }

        // 2. Open via Room v5 with MIGRATION_4_5
        val v5Db = Room.databaseBuilder(context, DocMindDatabase::class.java, testDbName)
            .addMigrations(
                DocMindDatabase.MIGRATION_1_2,
                DocMindDatabase.MIGRATION_2_3,
                DocMindDatabase.MIGRATION_3_4,
                DocMindDatabase.MIGRATION_4_5
            )
            .build()

        try {
            val repository = DocumentRepositoryImpl(v5Db)

            // Verify existing document has default values: isArchived = false, contentHash = null
            val activeDocs = v5Db.documentDao().getAllDocumentsDirect()
            assertEquals(1, activeDocs.size)
            val doc = activeDocs[0]
            assertEquals("BankStatement.pdf", doc.name)
            assertFalse(doc.isArchived)
            assertNull(doc.contentHash)

            // Verify archived list is initially empty
            val archivedDocs = v5Db.documentDao().getArchivedDocuments().first()
            assertTrue(archivedDocs.isEmpty())

            // Test Archiving
            repository.archiveDocument(10L)

            val activeAfterArchive = v5Db.documentDao().getAllDocumentsDirect()
            assertTrue("Archived doc must not appear in active documents", activeAfterArchive.isEmpty())

            val archivedAfterArchive = v5Db.documentDao().getArchivedDocuments().first()
            assertEquals(1, archivedAfterArchive.size)
            assertEquals("BankStatement.pdf", archivedAfterArchive[0].name)
            assertTrue(archivedAfterArchive[0].isArchived)

            // Test Restoring
            repository.restoreDocument(10L)

            val activeAfterRestore = v5Db.documentDao().getAllDocumentsDirect()
            assertEquals(1, activeAfterRestore.size)
            assertFalse(activeAfterRestore[0].isArchived)

            val archivedAfterRestore = v5Db.documentDao().getArchivedDocuments().first()
            assertTrue(archivedAfterRestore.isEmpty())

            // Test contentHash duplicate detection
            v5Db.documentDao().insertDocument(
                doc.copy(
                    id = 20L,
                    name = "Invoice.pdf",
                    contentHash = "abc123sha256hash"
                )
            )

            val foundByHash = v5Db.documentDao().findDocumentByContentHash("abc123sha256hash")
            assertNotNull(foundByHash)
            assertEquals(20L, foundByHash?.id)
            assertEquals("Invoice.pdf", foundByHash?.name)

            val notFound = v5Db.documentDao().findDocumentByContentHash("nonexistent")
            assertNull(notFound)

        } finally {
            v5Db.close()
        }
    }

    private fun createVersion4Database(dbName: String, populate: (SupportSQLiteDatabase) -> Unit) {
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                override fun onCreate(db: SupportSQLiteDatabase) {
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

                    db.execSQL(
                        "CREATE VIRTUAL TABLE IF NOT EXISTS `document_chunks_fts` USING FTS4(`chunkText` TEXT, tokenize=unicode61, content=`document_chunks`)"
                    )

                    db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                    db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'room_master_hash')")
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
