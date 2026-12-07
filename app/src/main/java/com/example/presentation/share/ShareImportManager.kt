package com.example.presentation.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.data.ingestion.DocumentFileUtils
import java.io.File
import java.util.Locale

data class SharedDocumentItem(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long? = null,
    val temporaryFile: File? = null
)

data class ShareImportState(
    val items: List<SharedDocumentItem>,
    val isColdShare: Boolean = false,
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
    val error: String? = null
)

object ShareImportManager {

    fun isShareIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        val action = intent.action ?: return false
        return action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE
    }

    fun extractSharedItems(context: Context, intent: Intent): List<SharedDocumentItem> {
        val action = intent.action ?: return emptyList()
        val items = mutableListOf<SharedDocumentItem>()

        when (action) {
            Intent.ACTION_SEND -> {
                val streamUri = extractSingleUri(intent)
                if (streamUri != null) {
                    resolveItem(context, streamUri)?.let { items.add(it) }
                } else {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrBlank()) {
                        createTempTextItem(context, sharedText)?.let { items.add(it) }
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = extractMultipleUris(intent)
                for (uri in uris) {
                    resolveItem(context, uri)?.let { items.add(it) }
                }
            }
        }

        return items
    }

    private fun extractSingleUri(intent: Intent): Uri? {
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

        if (streamUri != null) return streamUri

        // Fallback: check clipData
        intent.clipData?.let { clipData ->
            if (clipData.itemCount > 0) {
                return clipData.getItemAt(0)?.uri
            }
        }

        return intent.data
    }

    private fun extractMultipleUris(intent: Intent): List<Uri> {
        val uris = mutableListOf<Uri>()

        val list: ArrayList<Uri>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }

        if (!list.isNullOrEmpty()) {
            uris.addAll(list)
        } else {
            intent.clipData?.let { clipData ->
                for (i in 0 until clipData.itemCount) {
                    clipData.getItemAt(i)?.uri?.let { uris.add(it) }
                }
            }
        }

        return uris.filterNotNull()
    }

    private fun resolveItem(context: Context, uri: Uri): SharedDocumentItem? {
        // Safely attempt to persist URI permissions if supported by provider
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val displayName = DocumentFileUtils.queryDisplayName(context, uri)
        val mimeType = DocumentFileUtils.resolveMimeType(context, uri, displayName)
        val sizeBytes = queryFileSize(context, uri)

        return SharedDocumentItem(
            uri = uri,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            temporaryFile = null
        )
    }

    private fun queryFileSize(context: Context, uri: Uri): Long? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex != -1 && !cursor.isNull(sizeIndex)) {
                        cursor.getLong(sizeIndex)
                    } else null
                } else null
            }
        }.getOrNull()
    }

    private fun createTempTextItem(context: Context, text: String): SharedDocumentItem? {
        return runCatching {
            val tempDir = File(context.cacheDir, "shared_temp").apply { mkdirs() }
            val tempFile = File(tempDir, "shared_note_${System.currentTimeMillis()}.txt")
            tempFile.writeText(text, Charsets.UTF_8)

            SharedDocumentItem(
                uri = Uri.fromFile(tempFile),
                displayName = "Shared Note.txt",
                mimeType = "text/plain",
                sizeBytes = tempFile.length(),
                temporaryFile = tempFile
            )
        }.getOrNull()
    }

    fun cleanupTemporaryFiles(items: List<SharedDocumentItem>) {
        for (item in items) {
            runCatching {
                item.temporaryFile?.delete()
            }
        }
    }

    fun formatFileSize(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.getDefault(), "%.1f KB", kb)
            else -> "$bytes B"
        }
    }
}
