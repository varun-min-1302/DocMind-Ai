package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.PrimaryKey

/**
 * Room-managed FTS4 virtual table entity for lexical indexing and search over document chunks.
 * Uses external content mode backed by [DocumentChunkEntity] to avoid duplicating text storage.
 */
@Entity(tableName = "document_chunks_fts")
@Fts4(
    contentEntity = DocumentChunkEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61
)
data class DocumentChunkFtsEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowid: Long = 0,
    val chunkText: String
)
