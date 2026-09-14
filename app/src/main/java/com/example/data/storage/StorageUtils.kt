package com.example.data.storage

import android.content.Context
import java.io.File

data class StorageBreakdown(
    val documentsBytes: Long,
    val databaseBytes: Long,
    val embeddingsBytes: Long,
    val cacheBytes: Long,
    val totalBytes: Long
)

object StorageUtils {

    fun calculateStorageUsage(context: Context): StorageBreakdown {
        val docsDir = File(context.filesDir, "documents")
        val docsBytes = if (docsDir.exists()) docsDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L

        val dbFile = context.getDatabasePath("docmind_database")
        var dbBytes = 0L
        if (dbFile.exists()) dbBytes += dbFile.length()
        val walFile = File(dbFile.parentFile, "${dbFile.name}-wal")
        if (walFile.exists()) dbBytes += walFile.length()
        val shmFile = File(dbFile.parentFile, "${dbFile.name}-shm")
        if (shmFile.exists()) dbBytes += shmFile.length()

        val modelsDir = File(context.filesDir, "models")
        val embeddingsBytes = if (modelsDir.exists()) modelsDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L

        val cacheBytes = if (context.cacheDir.exists()) context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L

        val totalBytes = docsBytes + dbBytes + embeddingsBytes + cacheBytes

        return StorageBreakdown(
            documentsBytes = docsBytes,
            databaseBytes = dbBytes,
            embeddingsBytes = embeddingsBytes,
            cacheBytes = cacheBytes,
            totalBytes = totalBytes
        )
    }

    fun clearTemporaryFiles(context: Context): Long {
        var freedBytes = 0L
        val cache = context.cacheDir
        if (cache.exists()) {
            cache.listFiles()?.forEach { file ->
                freedBytes += file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                file.deleteRecursively()
            }
        }
        val tmpCaptures = File(context.filesDir, "tmp_captures")
        if (tmpCaptures.exists()) {
            freedBytes += tmpCaptures.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            tmpCaptures.deleteRecursively()
        }
        return freedBytes
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val kb = bytes / 1024.0
        if (kb < 1.0) return "$bytes B"
        val mb = kb / 1024.0
        if (mb < 1.0) return "%.1f KB".format(java.util.Locale.US, kb)
        val gb = mb / 1024.0
        if (gb < 1.0) return "%.2f MB".format(java.util.Locale.US, mb)
        return "%.2f GB".format(java.util.Locale.US, gb)
    }
}
