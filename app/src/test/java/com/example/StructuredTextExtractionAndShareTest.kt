package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.ingestion.DocumentFileUtils
import com.example.data.ocr.OcrProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StructuredTextExtractionAndShareTest {

    private lateinit var context: Context
    private lateinit var ocrProcessor: OcrProcessor

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ocrProcessor = OcrProcessor(context)
        File(context.filesDir, "documents").deleteRecursively()
        File(context.cacheDir, "shared_documents").deleteRecursively()
        File(context.filesDir, "test_input").deleteRecursively()
    }

    @Test
    fun `DocumentFileUtils resolves MIME types from extensions accurately`() {
        val dummyUri = Uri.parse("content://dummy/file")
        assertEquals(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            DocumentFileUtils.resolveMimeType(context, dummyUri, "Resume.docx")
        )
        assertEquals(
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            DocumentFileUtils.resolveMimeType(context, dummyUri, "PitchDeck.pptx")
        )
        assertEquals(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            DocumentFileUtils.resolveMimeType(context, dummyUri, "Budget.xlsx")
        )
        assertEquals(
            "application/pdf",
            DocumentFileUtils.resolveMimeType(context, dummyUri, "HallTicket.pdf")
        )
        assertEquals(
            "text/plain",
            DocumentFileUtils.resolveMimeType(context, dummyUri, "Notes.txt")
        )
        assertEquals(
            "text/markdown",
            DocumentFileUtils.resolveMimeType(context, dummyUri, "README.md")
        )
    }

    @Test
    fun `DocumentFileUtils prepares shareable URI with exact real document name`() {
        val storageDir = File(context.filesDir, "documents").apply { mkdirs() }
        val rawDocFile = File(storageDir, "uuid-1234-5678.pdf").apply {
            writeText("Sample content of document")
        }

        val shareUri = DocumentFileUtils.prepareShareableUri(
            context = context,
            fileUri = Uri.fromFile(rawDocFile).toString(),
            docName = "NPTEL HALL TICKET 2026",
            mimeType = "application/pdf"
        )

        // Verify share URI contains the clean human-readable name, NOT uuid-1234-5678
        assertTrue(
            "Share URI should contain actual document name",
            shareUri.toString().contains("NPTEL%20HALL%20TICKET%202026.pdf") ||
                shareUri.toString().contains("NPTEL HALL TICKET 2026.pdf")
        )

        val sharedFile = File(context.cacheDir, "shared_documents/NPTEL HALL TICKET 2026.pdf")
        assertTrue("Shared file should exist in cache/shared_documents", sharedFile.exists())
        assertEquals("Sample content of document", sharedFile.readText())
    }

    @Test
    fun `DocumentFileUtils sanitizes storage filenames safely`() {
        val clean = DocumentFileUtils.sanitizeStorageFileName("My Resume / 2026 : Draft #1.pdf", "pdf")
        assertEquals("My Resume _ 2026 _ Draft _1.pdf", clean)
        assertFalse(clean.contains("/"))
        assertFalse(clean.contains(":"))
    }

    @Test
    fun `OcrProcessor extracts DOCX paragraphs and tables natively with cell borders`() = kotlinx.coroutines.test.runTest {
        val testDir = File(context.filesDir, "test_input").apply { mkdirs() }
        val docxFile = File(testDir, "test_doc.docx")

        val docXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                <w:body>
                    <w:p><w:r><w:t>Candidate Application Details</w:t></w:r></w:p>
                    <w:tbl>
                        <w:tr>
                            <w:tc><w:p><w:r><w:t>Field</w:t></w:r></w:p></w:tc>
                            <w:tc><w:p><w:r><w:t>Value</w:t></w:r></w:p></w:tc>
                        </w:tr>
                        <w:tr>
                            <w:tc><w:p><w:r><w:t>Name</w:t></w:r></w:p></w:tc>
                            <w:tc><w:p><w:r><w:t>Varun</w:t></w:r></w:p></w:tc>
                        </w:tr>
                        <w:tr>
                            <w:tc><w:p><w:r><w:t>Roll No</w:t></w:r></w:p></w:tc>
                            <w:tc><w:p><w:r><w:t>812502</w:t></w:r></w:p></w:tc>
                        </w:tr>
                    </w:tbl>
                    <w:p><w:r><w:t>Declaration: All information is authentic.</w:t></w:r></w:p>
                </w:body>
            </w:document>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(docxFile)).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(docXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val result = ocrProcessor.extractDocument(
            uri = Uri.fromFile(docxFile),
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            preferredFileName = "test_doc.docx"
        ).getOrThrow()

        assertTrue(result.text.contains("Candidate Application Details"))
        assertTrue(result.text.contains("| Field | Value |"))
        assertTrue(result.text.contains("| Name | Varun |"))
        assertTrue(result.text.contains("| Roll No | 812502 |"))
        assertTrue(result.text.contains("Declaration: All information is authentic."))
        assertEquals(1, result.pageCount)
    }

    @Test
    fun `OcrProcessor extracts PPTX slides in natural numerical order`() = kotlinx.coroutines.test.runTest {
        val testDir = File(context.filesDir, "test_input").apply { mkdirs() }
        val pptxFile = File(testDir, "presentation.pptx")

        val slide1Xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
                <p:spTree>
                    <p:sp><p:txBody><a:p><a:r><a:t>Introduction to DocMind</a:t></a:r></a:p></p:txBody></p:sp>
                    <p:sp><p:txBody><a:p><a:r><a:t>AI Powered Document Assistant</a:t></a:r></a:p></p:txBody></p:sp>
                </p:spTree>
            </p:sld>
        """.trimIndent()

        val slide2Xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
                <p:spTree>
                    <p:sp><p:txBody><a:p><a:r><a:t>Features Overview</a:t></a:r></a:p></p:txBody></p:sp>
                    <p:sp><p:txBody><a:p><a:r><a:t>Hybrid Retrieval with RRF</a:t></a:r></a:p></p:txBody></p:sp>
                </p:spTree>
            </p:sld>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(pptxFile)).use { zos ->
            // Insert out of order to verify sorting
            zos.putNextEntry(ZipEntry("ppt/slides/slide2.xml"))
            zos.write(slide2Xml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("ppt/slides/slide1.xml"))
            zos.write(slide1Xml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val result = ocrProcessor.extractDocument(
            uri = Uri.fromFile(pptxFile),
            mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            preferredFileName = "presentation.pptx"
        ).getOrThrow()

        assertEquals(2, result.pageCount)
        assertEquals(2, result.pageTexts.size)
        assertTrue("Page 1 must be Slide 1", result.pageTexts[0].contains("Introduction to DocMind"))
        assertTrue("Page 2 must be Slide 2", result.pageTexts[1].contains("Features Overview"))
    }

    @Test
    fun `OcrProcessor extracts Markdown and CSV structured text`() = kotlinx.coroutines.test.runTest {
        val testDir = File(context.filesDir, "test_input").apply { mkdirs() }
        val csvFile = File(testDir, "expenses.csv").apply {
            writeText("Date,Item,Amount\n2026-03-01,Groceries,45.50\n2026-03-02,Internet,60.00")
        }

        val result = ocrProcessor.extractDocument(
            uri = Uri.fromFile(csvFile),
            mimeType = "text/csv",
            preferredFileName = "expenses.csv"
        ).getOrThrow()

        assertTrue(result.text.contains("Date,Item,Amount"))
        assertTrue(result.text.contains("Groceries,45.50"))
        assertEquals(1, result.pageCount)
    }
}
