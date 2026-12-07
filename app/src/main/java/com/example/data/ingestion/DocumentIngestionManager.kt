package com.example.data.ingestion

import android.net.Uri
import com.example.data.ai.AIProvider
import com.example.data.ocr.DocumentExtraction
import com.example.data.ocr.OcrProcessor
import com.example.domain.repository.DocumentRepository
import java.io.File
import java.net.URI

sealed interface DocumentSource {
    val uri: Uri
    val fileName: String
    val mimeType: String

    data class PickedFile(
        override val uri: Uri,
        override val fileName: String,
        override val mimeType: String
    ) : DocumentSource

    data class GalleryImage(
        override val uri: Uri,
        override val fileName: String,
        override val mimeType: String
    ) : DocumentSource

    data class CameraCapture(
        override val uri: Uri,
        override val fileName: String,
        override val mimeType: String,
        val temporaryFile: File
    ) : DocumentSource

    data class SharedFile(
        override val uri: Uri,
        override val fileName: String,
        override val mimeType: String,
        val temporaryFile: File? = null
    ) : DocumentSource
}

data class DocumentIngestionResult(
    val documentId: Long,
    val extraction: DocumentExtraction
)

class DocumentIngestionManager(
    private val extractor: OcrProcessor,
    private val aiProvider: AIProvider,
    private val repository: DocumentRepository
) {
    suspend fun ingest(
        source: DocumentSource,
        targetCategoryId: Long? = null,
        onStatus: (String) -> Unit = {}
    ): Result<DocumentIngestionResult> = runCatching {
        var persistentUri: String? = null
        try {
            onStatus("Extracting text and structure...")
            val extraction = extractor.extractDocument(source.uri, source.mimeType, source.fileName).getOrThrow()
            persistentUri = extraction.persistentUri
            if (extraction.text.isBlank()) {
                error("No readable text was found in the document.")
            }

            onStatus("Analyzing with AI: categorizing and tagging...")
            val metadata = aiProvider.extractMetadata(extraction.text, source.fileName)

            // Strict category resolution:
            // When targetCategoryId is supplied by user/category screen, treat it as authoritative.
            // If null or <= 0, fall back to metadata.categoryId (0L = intentional default-category behavior).
            val finalCategoryId = if (targetCategoryId != null && targetCategoryId > 0) {
                targetCategoryId
            } else {
                metadata.categoryId
            }

            onStatus("Indexing document...")
            val contentHash = runCatching {
                val pUri = Uri.parse(extraction.persistentUri)
                if (pUri.scheme == "file") {
                    pUri.path?.let { File(it) }?.let { DocumentFileUtils.computeFileSha256(it) }
                } else null
            }.getOrNull()

            val documentId = repository.insertDocument(
                name = source.fileName,
                mimeType = source.mimeType,
                fileUri = extraction.persistentUri,
                categoryId = finalCategoryId,
                extractedText = extraction.text,
                summary = metadata.summary,
                tags = metadata.tags,
                issueDate = metadata.issueDate,
                expiryDate = metadata.expiryDate,
                fileSize = extraction.fileSize,
                pageTexts = extraction.pageTexts,
                contentHash = contentHash
            )

            onStatus("Document indexed in vault!")
            persistentUri = null
            DocumentIngestionResult(documentId, extraction)
        } catch (error: Throwable) {
            persistentUri?.let(::deleteLocalFile)
            throw error
        } finally {
            if (source is DocumentSource.CameraCapture) {
                source.temporaryFile.delete()
            } else if (source is DocumentSource.SharedFile) {
                source.temporaryFile?.delete()
            }
        }
    }

    private fun deleteLocalFile(uriString: String) {
        val uri = Uri.parse(uriString)
        if (uri.scheme == "file") {
            runCatching { File(URI(uriString)).delete() }
                .recoverCatching { File(requireNotNull(uri.path)).delete() }
        }
    }
}
