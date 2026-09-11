package com.example.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import kotlin.coroutines.resume

/** Result of the real document ingestion step. */
data class DocumentExtraction(
    val persistentUri: String,
    val fileSize: Long,
    val pageCount: Int,
    val pageTexts: List<String>
) {
    val text: String
        get() = pageTexts.mapIndexed { index, value ->
            "[Page ${index + 1}]\n$value"
        }.joinToString("\n\n").trim()
}

class OcrProcessor(private val context: Context) {
    private val recognizerDelegate = lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val recognizer by recognizerDelegate

    /**
     * Copies the source into app-private persistent storage and extracts text from every page.
     * PDFs are rendered page-by-page and passed through ML Kit OCR, which works for both
     * scanned PDFs and ordinary PDFs whose visual representation contains readable text.
     */
    suspend fun extractDocument(uri: Uri, mimeType: String): Result<DocumentExtraction> =
        withContext(Dispatchers.IO) {
            runCatching {
                val localFile = copyToPrivateStorage(uri, mimeType)
                try {
                    if (localFile.length() == 0L) {
                        error("The selected document is empty.")
                    }
                    val normalizedMime = mimeType.lowercase()
                    if (normalizedMime == "application/pdf" || localFile.extension.equals("pdf", true)) {
                        extractPdf(localFile)
                    } else if (normalizedMime.startsWith("text/") || localFile.isTextFile()) {
                        val text = localFile.readText(Charsets.UTF_8)
                        DocumentExtraction(
                            persistentUri = Uri.fromFile(localFile).toString(),
                            fileSize = localFile.length(),
                            pageCount = 1,
                            pageTexts = listOf(text)
                        )
                    } else if (normalizedMime.startsWith("image/") || localFile.isImageFile()) {
                        val bitmap = decodeSampledBitmap(localFile.inputStream())
                            ?: error("Could not decode the selected image.")
                        try {
                            val text = recognizeTextFromBitmap(bitmap).getOrThrow()
                            DocumentExtraction(
                                persistentUri = Uri.fromFile(localFile).toString(),
                                fileSize = localFile.length(),
                                pageCount = 1,
                                pageTexts = listOf(text)
                            )
                        } finally {
                            bitmap.recycle()
                        }
                    } else {
                        error("Unsupported document type: $mimeType")
                    }
                } catch (error: Throwable) {
                    localFile.delete()
                    throw error
                }
            }
        }

    suspend fun recognizeTextFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val inputStream: InputStream = context.contentResolver.openInputStream(uri)
                ?: error("Could not open the selected image.")
            inputStream.use { stream ->
                val bitmap = decodeSampledBitmap(stream)
                    ?: error("Could not decode image from URI.")
                try {
                    recognizeTextFromBitmap(bitmap).getOrThrow()
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    suspend fun recognizeTextFromBitmap(bitmap: Bitmap): Result<String> =
        suspendCancellableCoroutine { continuation ->
            try {
                val inputImage = InputImage.fromBitmap(bitmap, 0)
                recognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        continuation.resume(Result.success(visionText.text.trim()))
                    }
                    .addOnFailureListener { exception ->
                        continuation.resume(Result.failure(exception))
                    }
            } catch (e: Exception) {
                continuation.resume(Result.failure(e))
            }
        }

    private suspend fun extractPdf(file: File): DocumentExtraction = withContext(Dispatchers.IO) {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                if (renderer.pageCount == 0) error("The PDF contains no pages.")

                val pageTexts = buildList(renderer.pageCount) {
                    for (pageIndex in 0 until renderer.pageCount) {
                        renderer.openPage(pageIndex).use { page ->
                            val scale = 2f
                            val width = (page.width * scale).toInt().coerceAtLeast(800)
                            val height = (page.height * scale).toInt().coerceAtLeast(1000)
                            val bitmap = Bitmap.createBitmap(
                                width,
                                height,
                                Bitmap.Config.ARGB_8888
                            )
                            try {
                                bitmap.eraseColor(android.graphics.Color.WHITE)
                                page.render(
                                    bitmap,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                                )
                                val text = recognizeTextFromBitmap(bitmap).getOrThrow().trim()
                                add(text)
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }

                DocumentExtraction(
                    persistentUri = Uri.fromFile(file).toString(),
                    fileSize = file.length(),
                    pageCount = renderer.pageCount,
                    pageTexts = pageTexts
                )
            }
        }
    }

    private fun decodeSampledBitmap(input: InputStream, maxDimension: Int = 2200): Bitmap? {
        input.use { stream ->
            val bytes = stream.readBytes()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }
    }

    private fun copyToPrivateStorage(uri: Uri, mimeType: String): File {
        val directory = File(context.filesDir, "documents").apply { mkdirs() }
        val extension = when {
            mimeType.equals("application/pdf", true) -> "pdf"
            mimeType.startsWith("image/", true) -> mimeType.substringAfter('/', "jpg")
            else -> queryDisplayName(uri)?.substringAfterLast('.', "bin") ?: "bin"
        }.replace(Regex("[^A-Za-z0-9]"), "").ifBlank { "bin" }

        val file = File(directory, "${UUID.randomUUID()}.$extension")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("Could not open the selected document.")
            input.use { source ->
                FileOutputStream(file).use { target -> source.copyTo(target) }
            }
        } catch (error: Throwable) {
            file.delete()
            throw error
        }
        return file
    }

    private fun queryDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return cursor.getString(0)
                }
            }
        return null
    }

    private fun File.isImageFile(): Boolean {
        return extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "bmp")
    }

    private fun File.isTextFile(): Boolean {
        return extension.lowercase() in setOf("txt", "md", "csv", "json")
    }

    fun close() {
        if (recognizerDelegate.isInitialized()) {
            recognizer.close()
        }
    }
}
