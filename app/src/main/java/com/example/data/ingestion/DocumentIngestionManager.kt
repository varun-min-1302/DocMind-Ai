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

            onStatus("Indexing document...")
            val documentId = repository.insertDocument(
                name = source.fileName,
                mimeType = source.mimeType,
                fileUri = extraction.persistentUri,
                categoryId = metadata.categoryId,
                extractedText = extraction.text,
                summary = metadata.summary,
                tags = metadata.tags,
                issueDate = metadata.issueDate,
                expiryDate = metadata.expiryDate,
                fileSize = extraction.fileSize,
                pageTexts = extraction.pageTexts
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
