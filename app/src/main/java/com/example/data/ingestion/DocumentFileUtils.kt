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
        var resolvedName: String? = null
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index != -1) {
                        val name = cursor.getString(index)
                        if (!name.isNullOrBlank()) {
                            resolvedName = name
                        }
                    }
                }
            }
        } catch (_: Throwable) {}

        val candidate = resolvedName ?: uri.lastPathSegment
        val cleanName = candidate
            ?.substringAfterLast('\\')
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')

        return if (!cleanName.isNullOrBlank()) cleanName else "Imported_Document"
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

    /**
     * Sanitizes a user-entered display name to prevent directory traversal and invalid characters.
     */
    fun sanitizeDisplayName(rawName: String, originalExtension: String = ""): String {
        var clean = rawName
            .replace(Regex("[/\\\\:*?\"<>|]"), " ")
            .replace(Regex("\\s+"), " ")
            .replace("..", "")
            .trim()
        if (clean.isBlank()) clean = "Document"
        if (originalExtension.isNotBlank() && !clean.contains('.')) {
            val ext = originalExtension.removePrefix(".")
            clean = "$clean.$ext"
        }
        return clean
    }

    /**
     * Computes the SHA-256 hash of a file's content using an 8KB streaming buffer.
     */
    fun computeFileSha256(file: File): String {
        if (!file.exists() || !file.isFile) return ""
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var bytesRead = input.read(buffer)
            while (bytesRead != -1) {
                digest.update(buffer, 0, bytesRead)
                bytesRead = input.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Launches the system Open With chooser using a secure FileProvider content URI.
     */
    fun openWithDocumentFile(
        context: Context,
        fileUri: String,
        mimeType: String,
        docName: String
    ): Result<Unit> = runCatching {
        val contentUri = prepareShareableUri(context, fileUri, docName, mimeType)
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, mimeType)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = android.content.Intent.createChooser(intent, "Open with").apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    /**
     * Launches the system Share sheet using a secure FileProvider content URI.
     */
    fun shareDocumentFile(
        context: Context,
        fileUri: String,
        mimeType: String,
        docName: String
    ): Result<Unit> = runCatching {
        val contentUri = prepareShareableUri(context, fileUri, docName, mimeType)
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
            putExtra(android.content.Intent.EXTRA_STREAM, contentUri)
            putExtra(android.content.Intent.EXTRA_SUBJECT, docName)
            clipData = android.content.ClipData.newRawUri(docName, contentUri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = android.content.Intent.createChooser(intent, "Share $docName").apply {
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
