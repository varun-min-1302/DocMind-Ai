package com.example.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.CategoryDao
import com.example.data.local.dao.ChatDao
import com.example.data.local.dao.DocumentDao
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ChatMessageCitationEntity
import com.example.data.local.entity.ChatMessageEntity
import com.example.data.local.entity.ChatSessionEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.local.entity.DocumentChunkFtsEntity
import com.example.data.local.entity.DocumentEntity
import com.example.data.local.entity.DocumentTagEntity

@Database(
    entities = [
        CategoryEntity::class,
        DocumentEntity::class,
        DocumentChunkEntity::class,
        DocumentChunkFtsEntity::class,
        DocumentTagEntity::class,
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        ChatMessageCitationEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class DocMindDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun categoryDao(): CategoryDao
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var INSTANCE: DocMindDatabase? = null

        fun getInstance(context: Context): DocMindDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    DocMindDatabase::class.java,
                    "docmind_vault.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                INSTANCE = instance
                instance
            }
        }

        @androidx.annotation.VisibleForTesting
        fun setInstanceForTesting(database: DocMindDatabase?) {
            synchronized(this) {
                INSTANCE = database
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN normalizedName TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE categories SET normalizedName = lower(trim(name))")
                db.execSQL(
                    """
                    UPDATE documents
                    SET categoryId = (
                        SELECT MIN(kept.id)
                        FROM categories kept
                        WHERE kept.normalizedName = (
                            SELECT current.normalizedName
                            FROM categories current
                            WHERE current.id = documents.categoryId
                        )
                    )
                    WHERE categoryId IN (
                        SELECT duplicate.id
                        FROM categories duplicate
                        WHERE duplicate.id NOT IN (
                            SELECT MIN(id)
                            FROM categories
                            GROUP BY normalizedName
                        )
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM categories
                    WHERE id NOT IN (
                        SELECT MIN(id)
                        FROM categories
                        GROUP BY normalizedName
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_normalizedName` ON `categories` (`normalizedName`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Add new Phase 3 columns to document_chunks
                db.execSQL("ALTER TABLE `document_chunks` ADD COLUMN `tokenCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `document_chunks` ADD COLUMN `embeddingData` BLOB DEFAULT NULL")
                db.execSQL("ALTER TABLE `document_chunks` ADD COLUMN `embeddingModel` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `document_chunks` ADD COLUMN `embeddingVersion` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `document_chunks` ADD COLUMN `contentHash` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `document_chunks` ADD COLUMN `createdAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `document_chunks` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")

                // 2. Create chat_message_citations table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_message_citations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `messageId` INTEGER NOT NULL,
                        `chunkId` INTEGER,
                        `documentId` INTEGER NOT NULL,
                        `documentName` TEXT NOT NULL,
                        `pageNumber` INTEGER NOT NULL,
                        `sourceIndex` INTEGER NOT NULL,
                        `snippetText` TEXT NOT NULL,
                        FOREIGN KEY(`messageId`) REFERENCES `chat_messages`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )

                // 3. Create index on messageId for fast citation queries
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chat_message_citations_messageId` ON `chat_message_citations` (`messageId`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Create FTS4 virtual table backed by document_chunks in external content mode
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `document_chunks_fts` USING FTS4(`chunkText` TEXT NOT NULL, tokenize=unicode61, content=`document_chunks`)"
                )

                // 2. Create sync triggers between document_chunks and document_chunks_fts
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_document_chunks_fts_BEFORE_UPDATE` BEFORE UPDATE ON `document_chunks` BEGIN DELETE FROM `document_chunks_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_document_chunks_fts_BEFORE_DELETE` BEFORE DELETE ON `document_chunks` BEGIN DELETE FROM `document_chunks_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_document_chunks_fts_AFTER_UPDATE` AFTER UPDATE ON `document_chunks` BEGIN INSERT INTO `document_chunks_fts`(`docid`, `chunkText`) VALUES (NEW.`rowid`, NEW.`chunkText`); END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_document_chunks_fts_AFTER_INSERT` AFTER INSERT ON `document_chunks` BEGIN INSERT INTO `document_chunks_fts`(`docid`, `chunkText`) VALUES (NEW.`rowid`, NEW.`chunkText`); END"
                )

                // 3. Populate existing document_chunks into the FTS table
                db.execSQL(
                    "INSERT INTO `document_chunks_fts`(`docid`, `chunkText`) SELECT `id`, `chunkText` FROM `document_chunks`"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `documents` ADD COLUMN `isArchived` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `documents` ADD COLUMN `contentHash` TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_isArchived` ON `documents` (`isArchived`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_contentHash` ON `documents` (`contentHash`)")
            }
        }
    }
}

