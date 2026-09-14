package com.example.data.ingestion

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File

object DocumentFileUtils {

    /**
     * Resolves the human-readable display name from a Content URI via OpenableColumns.
     * Falls back to the URI's last path segment if query fails.
     */
    fun queryDisplayName(context: Context, uri: Uri): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index != -1) {
                        val name = cursor.getString(index)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        } catch (_: Throwable) {}
        val fallback = uri.lastPathSegment?.substringAfterLast("/")?.substringAfterLast(":")
        return if (!fallback.isNullOrBlank()) fallback else "Imported_Document"
    }

    /**
     * Resolves the true MIME type, checking filename extension if the content resolver
     * returns generic application/octet-stream or null.
     */
    fun resolveMimeType(context: Context, uri: Uri, fileName: String): String {
        val resolverType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!resolverType.isNullOrBlank() && resolverType != "application/octet-stream") {
            return resolverType
        }
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "doc" -> "application/msword"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "ppt" -> "application/vnd.ms-powerpoint"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "xls" -> "application/vnd.ms-excel"
            "txt" -> "text/plain"
            "md" -> "text/markdown"
            "csv" -> "text/csv"
            "tsv" -> "text/tab-separated-values"
            "json" -> "application/json"
            "html", "htm" -> "text/html"
            "xml" -> "application/xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> resolverType ?: "application/octet-stream"
        }
    }

    fun getFileProviderAuthority(context: Context): String {
        return runCatching {
            "${com.example.BuildConfig.APPLICATION_ID}.fileprovider"
        }.getOrDefault("${context.packageName}.fileprovider")
    }

    /**
     * Prepares a shareable FileProvider URI in `cache/shared_documents/` with the exact,
     * human-readable document name so external apps (WhatsApp, Drive, Gmail, etc.)
     * display the real document name instead of an internal UUID.
     */
    fun prepareShareableUri(
        context: Context,
        fileUri: String,
        docName: String,
        mimeType: String
    ): Uri {
        val uri = Uri.parse(fileUri)
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) }
            if (file != null && file.exists()) {
                val expectedExt = when {
                    mimeType.contains("pdf", ignoreCase = true) -> "pdf"
                    mimeType.contains("word", ignoreCase = true) || mimeType.contains("docx", ignoreCase = true) -> "docx"
                    mimeType.contains("msword", ignoreCase = true) -> "doc"
                    mimeType.contains("presentation", ignoreCase = true) || mimeType.contains("pptx", ignoreCase = true) -> "pptx"
                    mimeType.contains("powerpoint", ignoreCase = true) -> "ppt"
                    mimeType.contains("spreadsheet", ignoreCase = true) || mimeType.contains("xlsx", ignoreCase = true) -> "xlsx"
                    mimeType.contains("excel", ignoreCase = true) -> "xls"
                    mimeType.contains("png", ignoreCase = true) -> "png"
                    mimeType.contains("jpeg", ignoreCase = true) || mimeType.contains("jpg", ignoreCase = true) -> "jpg"
                    file.extension.isNotBlank() -> file.extension
                    else -> "bin"
                }

                val cleanBase = docName.replace(Regex("[/\\\\:*?\"<>|]"), "_").trim()
                val targetFileName = if (cleanBase.endsWith(".$expectedExt", ignoreCase = true)) {
                    cleanBase
                } else if (cleanBase.contains(".")) {
                    cleanBase
                } else {
                    "$cleanBase.$expectedExt"
                }

                val shareDir = File(context.cacheDir, "shared_documents").apply { mkdirs() }
                val targetShareFile = File(shareDir, targetFileName)
                val authority = getFileProviderAuthority(context)
                try {
                    file.copyTo(targetShareFile, overwrite = true)
                    return FileProvider.getUriForFile(
                        context,
                        authority,
                        targetShareFile
                    )
                } catch (_: Throwable) {
                    return runCatching {
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            targetShareFile
                        )
                    }.recoverCatching {
                        FileProvider.getUriForFile(
                            context,
                            authority,
                            file
                        )
                    }.getOrDefault(Uri.fromFile(targetShareFile))
                }
            }
        }
        return uri
    }

    /**
     * Sanitizes a file name for safe storage on disk while preserving readability.
     */
    fun sanitizeStorageFileName(rawName: String, extension: String): String {
        val baseName = rawName.substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9 _-]"), "_")
            .trim()
            .ifBlank { "Document" }
            .take(64)
        val ext = extension.replace(Regex("[^A-Za-z0-9]"), "").ifBlank { "bin" }
        return "$baseName.$ext"
    }
}
