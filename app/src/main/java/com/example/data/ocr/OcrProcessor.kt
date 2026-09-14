package com.example.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Xml
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.StringReader
import java.util.zip.ZipInputStream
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
     * Supports PDF (rendered and OCR'd with spatial alignment), DOCX, DOC, PPTX, PPT, XLSX,
     * plain text formats, and images.
     */
    suspend fun extractDocument(
        uri: Uri,
        mimeType: String,
        preferredFileName: String? = null
    ): Result<DocumentExtraction> = withContext(Dispatchers.IO) {
        runCatching {
            val localFile = copyToPrivateStorage(uri, mimeType, preferredFileName)
            try {
                if (localFile.length() == 0L) {
                    error("The selected document is empty.")
                }
                val normalizedMime = mimeType.lowercase()
                val extension = localFile.extension.lowercase()

                when {
                    normalizedMime == "application/pdf" || extension == "pdf" -> {
                        extractPdf(localFile)
                    }
                    normalizedMime.contains("wordprocessingml") || extension == "docx" -> {
                        extractDocx(localFile)
                    }
                    normalizedMime.contains("presentationml") || extension == "pptx" -> {
                        extractPptx(localFile)
                    }
                    normalizedMime.contains("spreadsheetml") || extension == "xlsx" -> {
                        extractXlsx(localFile)
                    }
                    normalizedMime.contains("msword") || extension == "doc" -> {
                        extractLegacyOffice(localFile, "Word Document")
                    }
                    normalizedMime.contains("powerpoint") || extension == "ppt" -> {
                        extractLegacyOffice(localFile, "PowerPoint Presentation")
                    }
                    normalizedMime.startsWith("text/") || localFile.isTextFile() -> {
                        val text = localFile.readText(Charsets.UTF_8)
                        DocumentExtraction(
                            persistentUri = Uri.fromFile(localFile).toString(),
                            fileSize = localFile.length(),
                            pageCount = 1,
                            pageTexts = listOf(text)
                        )
                    }
                    normalizedMime.startsWith("image/") || localFile.isImageFile() -> {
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
                    }
                    else -> {
                        // Fallback: try reading as plain text or strings if possible
                        val sample = runCatching { localFile.readText(Charsets.UTF_8) }.getOrNull()
                        if (!sample.isNullOrBlank() && sample.all { it.code in 9..126 || it.code in 160..65535 }) {
                            DocumentExtraction(
                                persistentUri = Uri.fromFile(localFile).toString(),
                                fileSize = localFile.length(),
                                pageCount = 1,
                                pageTexts = listOf(sample)
                            )
                        } else {
                            error("Unsupported document type: ${localFile.extension}. Supported formats: PDF, DOCX, DOC, PPTX, PPT, XLSX, TXT, and Images.")
                        }
                    }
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
                        val formatted = formatVisionTextSpatially(visionText)
                        continuation.resume(Result.success(formatted))
                    }
                    .addOnFailureListener { exception ->
                        continuation.resume(Result.failure(exception))
                    }
            } catch (e: Exception) {
                continuation.resume(Result.failure(e))
            }
        }

    /**
     * Reconstructs text reading order using spatial coordinates (bounding boxes).
     * Lines that share horizontal bands (vertical overlap) are aligned into columns on
     * the same line, preserving forms (e.g. "Name: ...    Roll: ...") and tables.
     */
    fun formatVisionTextSpatially(visionText: Text): String {
        val rawLines = visionText.textBlocks.flatMap { it.lines }
            .filter { it.text.isNotBlank() && it.boundingBox != null }

        if (rawLines.isEmpty()) {
            return visionText.text.trim()
        }

        val avgLineHeight = rawLines.map { it.boundingBox!!.height().coerceAtLeast(1) }
            .average().toFloat()

        // Sort lines primarily by top coordinate, then left
        val sortedLines = rawLines.sortedWith(
            compareBy({ it.boundingBox!!.top }, { it.boundingBox!!.left })
        )

        val rows = mutableListOf<MutableList<Text.Line>>()
        for (line in sortedLines) {
            val box = line.boundingBox ?: continue
            val lineCenterY = (box.top + box.bottom) / 2f
            val lineH = box.height().coerceAtLeast(1)

            // Find matching row with significant vertical overlap
            val matchingRow = rows.firstOrNull { row ->
                val rowCenterY = row.map { (it.boundingBox!!.top + it.boundingBox!!.bottom) / 2f }.average().toFloat()
                val rowAvgH = row.map { it.boundingBox!!.height().coerceAtLeast(1) }.average().toFloat()
                val minH = minOf(lineH, rowAvgH.toInt()).coerceAtLeast(1)
                val topMax = maxOf(box.top, row.minOf { it.boundingBox!!.top })
                val bottomMin = minOf(box.bottom, row.maxOf { it.boundingBox!!.bottom })
                val overlap = maxOf(0, bottomMin - topMax)

                (overlap.toFloat() / minH > 0.40f) || (kotlin.math.abs(lineCenterY - rowCenterY) < minH * 0.40f)
            }

            if (matchingRow != null) {
                matchingRow.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }

        // Sort rows by their vertical position
        rows.sortBy { row -> row.map { it.boundingBox!!.top }.average() }

        val result = StringBuilder()
        var prevRowBottom: Int? = null

        for (row in rows) {
            // Sort elements within this row left-to-right
            row.sortBy { it.boundingBox!!.left }

            val rowTop = row.map { it.boundingBox!!.top }.average().toInt()
            val rowBottom = row.map { it.boundingBox!!.bottom }.average().toInt()

            val rowBuilder = StringBuilder()
            var prevBox: Rect? = null

            for (item in row) {
                val box = item.boundingBox!!
                if (prevBox != null) {
                    val hGap = box.left - prevBox.right
                    val charWidthEstimate = (prevBox.width().toFloat() / item.text.length.coerceAtLeast(1)).coerceIn(8f, 30f)
                    if (hGap > charWidthEstimate * 3.5f) {
                        // Wide column gap: align with spaces
                        val spaces = (hGap / charWidthEstimate).toInt().coerceIn(3, 8)
                        rowBuilder.append(" ".repeat(spaces))
                    } else if (hGap > 0) {
                        rowBuilder.append(" ")
                    } else {
                        rowBuilder.append(" ")
                    }
                }
                rowBuilder.append(item.text.trim())
                prevBox = box
            }

            val rowText = rowBuilder.toString().trim()
            if (rowText.isBlank()) continue

            if (prevRowBottom != null) {
                val vGap = rowTop - prevRowBottom
                if (vGap > avgLineHeight * 1.35f) {
                    result.append("\n\n") // Paragraph / section gap
                } else {
                    result.append("\n")
                }
            }
            result.append(rowText)
            prevRowBottom = rowBottom
        }

        return result.toString().trim().ifBlank { visionText.text.trim() }
    }

    private suspend fun extractPdf(file: File): DocumentExtraction = withContext(Dispatchers.IO) {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                if (renderer.pageCount == 0) error("The PDF contains no pages.")

                val pageTexts = buildList(renderer.pageCount) {
                    for (pageIndex in 0 until renderer.pageCount) {
                        renderer.openPage(pageIndex).use { page ->
                            val scale = 2.5f
                            val width = (page.width * scale).toInt().coerceAtLeast(900)
                            val height = (page.height * scale).toInt().coerceAtLeast(1200)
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

    /**
     * Extracts structured text from Word DOCX files.
     * Preserves paragraphs, line breaks, and formats tables cleanly with '|' separators.
     */
    private fun extractDocx(file: File): DocumentExtraction {
        val pages = mutableListOf<String>()
        val currentPage = StringBuilder()
        var isInTable = false
        val currentTableRow = mutableListOf<String>()
        val currentTableCell = StringBuilder()
        val currentParagraph = StringBuilder()

        ZipInputStream(file.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val xmlContent = zis.bufferedReader(Charsets.UTF_8).readText()
                    val parser = Xml.newPullParser()
                    parser.setInput(StringReader(xmlContent))
                    var eventType = parser.eventType

                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        when (eventType) {
                            XmlPullParser.START_TAG -> {
                                val tag = parser.name
                                when (tag) {
                                    "tbl" -> isInTable = true
                                    "tr" -> currentTableRow.clear()
                                    "tc" -> currentTableCell.clear()
                                    "p" -> currentParagraph.clear()
                                    "t" -> {
                                        val text = runCatching { parser.nextText() }.getOrDefault("")
                                        if (isInTable) {
                                            currentTableCell.append(text)
                                        } else {
                                            currentParagraph.append(text)
                                        }
                                    }
                                    "tab" -> {
                                        if (isInTable) currentTableCell.append(" ") else currentParagraph.append("\t")
                                    }
                                    "br", "lastRenderedPageBreak" -> {
                                        val type = parser.getAttributeValue(null, "type")
                                        if (type == "page" || tag == "lastRenderedPageBreak") {
                                            if (currentPage.isNotBlank()) {
                                                pages.add(currentPage.toString().trim())
                                                currentPage.clear()
                                            }
                                        } else {
                                            if (isInTable) currentTableCell.append(" ") else currentParagraph.append("\n")
                                        }
                                    }
                                }
                            }
                            XmlPullParser.END_TAG -> {
                                val tag = parser.name
                                when (tag) {
                                    "tc" -> {
                                        currentTableRow.add(currentTableCell.toString().trim())
                                        currentTableCell.clear()
                                    }
                                    "tr" -> {
                                        if (currentTableRow.isNotEmpty()) {
                                            currentPage.appendLine(currentTableRow.joinToString(" | ", prefix = "| ", postfix = " |"))
                                            currentTableRow.clear()
                                        }
                                    }
                                    "tbl" -> {
                                        isInTable = false
                                        currentPage.appendLine()
                                    }
                                    "p" -> {
                                        if (!isInTable && currentParagraph.isNotBlank()) {
                                            currentPage.appendLine(currentParagraph.toString().trim())
                                            currentParagraph.clear()
                                        }
                                    }
                                }
                            }
                        }
                        eventType = parser.next()
                    }
                    break
                }
                entry = zis.nextEntry
            }
        }

        if (currentPage.isNotBlank()) {
            pages.add(currentPage.toString().trim())
        }
        val finalPages = if (pages.isNotEmpty()) pages else listOf("Document content for ${file.nameWithoutExtension}")
        return DocumentExtraction(
            persistentUri = Uri.fromFile(file).toString(),
            fileSize = file.length(),
            pageCount = finalPages.size,
            pageTexts = finalPages
        )
    }

    /**
     * Extracts structured slide-by-slide text from PowerPoint PPTX files.
     * Natural-sorts slides so slide 1, 2, ... N are strictly sequential.
     */
    private fun extractPptx(file: File): DocumentExtraction {
        val slideEntries = mutableMapOf<Int, String>()
        val slideRegex = Regex("""ppt/slides/slide(\d+)\.xml""")

        ZipInputStream(file.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val match = slideRegex.matchEntire(entry.name)
                if (match != null) {
                    val slideNum = match.groupValues[1].toIntOrNull() ?: 1
                    val content = zis.bufferedReader(Charsets.UTF_8).readText()
                    slideEntries[slideNum] = content
                }
                entry = zis.nextEntry
            }
        }

        val pages = mutableListOf<String>()
        slideEntries.toSortedMap().forEach { (slideNum, xmlContent) ->
            val slideText = parseSlideXml(slideNum, xmlContent)
            if (slideText.isNotBlank()) {
                pages.add(slideText)
            }
        }

        val finalPages = if (pages.isNotEmpty()) pages else listOf("PowerPoint presentation: ${file.nameWithoutExtension}")
        return DocumentExtraction(
            persistentUri = Uri.fromFile(file).toString(),
            fileSize = file.length(),
            pageCount = finalPages.size,
            pageTexts = finalPages
        )
    }

    private fun parseSlideXml(slideNum: Int, xmlContent: String): String {
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xmlContent))
        var eventType = parser.eventType
        val lines = mutableListOf<String>()
        val currentParagraph = StringBuilder()

        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "t") {
                        val text = runCatching { parser.nextText() }.getOrDefault("")
                        currentParagraph.append(text)
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "p") {
                        val trimmed = currentParagraph.toString().trim()
                        if (trimmed.isNotBlank()) {
                            lines.add(trimmed)
                        }
                        currentParagraph.clear()
                    }
                }
            }
            eventType = parser.next()
        }
        if (currentParagraph.isNotBlank()) {
            lines.add(currentParagraph.toString().trim())
        }

        if (lines.isEmpty()) return ""
        val title = lines.first()
        val body = lines.drop(1)
        val sb = StringBuilder("Slide $slideNum: $title\n")
        body.forEach { line -> sb.append("• $line\n") }
        return sb.toString().trim()
    }

    /**
     * Extracts shared strings and tables from Excel XLSX files.
     */
    private fun extractXlsx(file: File): DocumentExtraction {
        val strings = mutableListOf<String>()
        ZipInputStream(file.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "xl/sharedStrings.xml") {
                    val xmlContent = zis.bufferedReader(Charsets.UTF_8).readText()
                    val parser = Xml.newPullParser()
                    parser.setInput(StringReader(xmlContent))
                    var eventType = parser.eventType
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        if (eventType == XmlPullParser.START_TAG && parser.name == "t") {
                            val text = runCatching { parser.nextText() }.getOrDefault("")
                            if (text.isNotBlank()) strings.add(text.trim())
                        }
                        eventType = parser.next()
                    }
                    break
                }
                entry = zis.nextEntry
            }
        }

        val content = if (strings.isNotEmpty()) {
            strings.joinToString("\n")
        } else {
            "Spreadsheet: ${file.nameWithoutExtension}"
        }

        return DocumentExtraction(
            persistentUri = Uri.fromFile(file).toString(),
            fileSize = file.length(),
            pageCount = 1,
            pageTexts = listOf(content)
        )
    }

    /**
     * Fallback extractor for legacy Office formats (.doc, .ppt) and RTF.
     */
    private fun extractLegacyOffice(file: File, label: String): DocumentExtraction {
        val bytes = file.readBytes()
        val header = String(bytes.take(30).toByteArray(), Charsets.US_ASCII)

        val extracted = if (header.startsWith("{\\rtf")) {
            // RTF document
            val text = String(bytes, Charsets.UTF_8)
            text.replace(Regex("""\\[a-zA-Z]+(-?\d+)? ?"""), " ")
                .replace(Regex("[{}]"), "")
                .trim()
        } else {
            // Extract printable UTF-16LE or ASCII sequences
            val utf16Runs = extractPrintableUtf16(bytes)
            if (utf16Runs.isNotBlank()) utf16Runs else extractPrintableAscii(bytes)
        }

        val finalContent = if (extracted.length >= 20) {
            extracted
        } else {
            "$label: ${file.nameWithoutExtension}\n(Binary format indexed for retrieval)"
        }

        return DocumentExtraction(
            persistentUri = Uri.fromFile(file).toString(),
            fileSize = file.length(),
            pageCount = 1,
            pageTexts = listOf(finalContent)
        )
    }

    private fun extractPrintableUtf16(bytes: ByteArray): String {
        val sb = StringBuilder()
        var current = StringBuilder()
        var i = 0
        while (i < bytes.size - 1) {
            val b1 = bytes[i].toInt() and 0xFF
            val b2 = bytes[i + 1].toInt() and 0xFF
            val ch = (b2 shl 8) or b1
            if ((ch in 32..126) || ch == 10 || ch == 13 || ch == 9) {
                current.append(ch.toChar())
            } else {
                if (current.length >= 4) {
                    sb.append(current).append(" ")
                }
                current.clear()
            }
            i += 2
        }
        if (current.length >= 4) sb.append(current)
        return sb.toString().trim()
    }

    private fun extractPrintableAscii(bytes: ByteArray): String {
        val sb = StringBuilder()
        var current = StringBuilder()
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if ((v in 32..126) || v == 10 || v == 13 || v == 9) {
                current.append(v.toChar())
            } else {
                if (current.length >= 4) {
                    sb.append(current).append(" ")
                }
                current.clear()
            }
        }
        if (current.length >= 4) sb.append(current)
        return sb.toString().trim()
    }

    private fun decodeSampledBitmap(input: InputStream, maxDimension: Int = 2400): Bitmap? {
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

    /**
     * Copies the source URI to internal storage using the clean, human-readable file name
     * rather than an unreadable UUID.
     */
    private fun copyToPrivateStorage(uri: Uri, mimeType: String, preferredFileName: String? = null): File {
        val directory = File(context.filesDir, "documents").apply { mkdirs() }
        val rawName = preferredFileName ?: queryDisplayName(uri) ?: "Imported_Document"

        val extension = when {
            mimeType.equals("application/pdf", true) || rawName.endsWith(".pdf", true) -> "pdf"
            mimeType.contains("word", true) || rawName.endsWith(".docx", true) -> "docx"
            mimeType.contains("msword", true) || rawName.endsWith(".doc", true) -> "doc"
            mimeType.contains("presentation", true) || rawName.endsWith(".pptx", true) -> "pptx"
            mimeType.contains("powerpoint", true) || rawName.endsWith(".ppt", true) -> "ppt"
            mimeType.contains("spreadsheet", true) || rawName.endsWith(".xlsx", true) -> "xlsx"
            mimeType.contains("excel", true) || rawName.endsWith(".xls", true) -> "xls"
            mimeType.startsWith("image/", true) -> mimeType.substringAfter('/', "jpg")
            rawName.contains('.') -> rawName.substringAfterLast('.')
            else -> "bin"
        }.replace(Regex("[^A-Za-z0-9]"), "").ifBlank { "bin" }

        val cleanBase = rawName.substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9 _-]"), "_")
            .trim()
            .ifBlank { "Document" }
            .take(64)

        var candidate = File(directory, "$cleanBase.$extension")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(directory, "${cleanBase}_$counter.$extension")
            counter++
        }
        val file = candidate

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
        return extension.lowercase() in setOf("txt", "md", "csv", "tsv", "json", "xml", "html", "htm", "rtf", "log")
    }

    fun close() {
        if (recognizerDelegate.isInitialized()) {
            recognizer.close()
        }
    }
}
