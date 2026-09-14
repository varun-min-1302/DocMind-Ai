package com.example.benchmark.fixtures

/**
 * Deterministic synthetic benchmark fixtures representing realistic user document vaults.
 *
 * NOTE: Strictly defined in test sources. Never introduced as production seed or demo data.
 */
data class BenchmarkDocument(
    val id: Long,
    val name: String,
    val categoryName: String,
    val isFavorite: Boolean = false,
    val modifiedAt: Long = 1700000000000L,
    val chunks: List<BenchmarkChunk>
)

data class BenchmarkChunk(
    val chunkId: Long,
    val documentId: Long,
    val pageNumber: Int,
    val chunkText: String
)

object BenchmarkDataset {

    val transcriptDoc = BenchmarkDocument(
        id = 101L,
        name = "Official_Transcript_Fall2025.pdf",
        categoryName = "Education",
        isFavorite = true,
        modifiedAt = 1735000000000L,
        chunks = listOf(
            BenchmarkChunk(
                chunkId = 1011L,
                documentId = 101L,
                pageNumber = 1,
                chunkText = "Springfield University Official Academic Transcript. Student: Alex Rivera. Degree: Bachelor of Science in Computer Science. Cumulative GPA: 3.88. Honors: Dean's Honor List."
            ),
            BenchmarkChunk(
                chunkId = 1012L,
                documentId = 101L,
                pageNumber = 1,
                chunkText = "Completed Courses: CS-301 Algorithms (Grade: A), CS-401 Machine Learning (Grade: A-), CS-420 Database Systems (Grade: A), MATH-240 Linear Algebra (Grade: B+)."
            )
        )
    )

    val syllabusDoc = BenchmarkDocument(
        id = 102L,
        name = "CS401_Machine_Learning_Syllabus.pdf",
        categoryName = "Education",
        isFavorite = false,
        modifiedAt = 1734000000000L,
        chunks = listOf(
            BenchmarkChunk(
                chunkId = 1021L,
                documentId = 102L,
                pageNumber = 1,
                chunkText = "Course Syllabus: CS-401 Machine Learning and Deep Neural Networks. Prerequisites: CS-301 Data Structures and MATH-240 Linear Algebra. Required textbook: Deep Learning by Goodfellow."
            ),
            BenchmarkChunk(
                chunkId = 1022L,
                documentId = 102L,
                pageNumber = 2,
                chunkText = "Grading Policy: Midterm Exam accounts for 25%, Final Project accounts for 35%, Homework assignments 30%, and Class Participation 10%. Late submissions incur 10% penalty per day."
            )
        )
    )

    val resumeDoc = BenchmarkDocument(
        id = 103L,
        name = "Alex_Rivera_Resume_2026.pdf",
        categoryName = "Career",
        isFavorite = true,
        modifiedAt = 1736000000000L,
        chunks = listOf(
            BenchmarkChunk(
                chunkId = 1031L,
                documentId = 103L,
                pageNumber = 1,
                chunkText = "Alex Rivera - Senior Mobile Software Engineer. Specializing in Android Native, Kotlin Coroutines, Jetpack Compose, and On-Device Machine Learning with ONNX Runtime."
            ),
            BenchmarkChunk(
                chunkId = 1032L,
                documentId = 103L,
                pageNumber = 1,
                chunkText = "Professional Experience: Lead Android Developer at CloudScale Systems (2022-2025). Architected offline-first vector search engine with Room FTS4 and reciprocal rank fusion."
            )
        )
    )

    val passportDoc = BenchmarkDocument(
        id = 104L,
        name = "Passport_Scan_Rivera.pdf",
        categoryName = "Government",
        isFavorite = false,
        modifiedAt = 1720000000000L,
        chunks = listOf(
            BenchmarkChunk(
                chunkId = 1041L,
                documentId = 104L,
                pageNumber = 1,
                chunkText = "United States of America Passport. Passport Number: P982341109. Given Names: Alex. Surname: Rivera. Nationality: USA. Date of Birth: 14 MAR 1996. Sex: M."
            ),
            BenchmarkChunk(
                chunkId = 1042L,
                documentId = 104L,
                pageNumber = 1,
                chunkText = "Passport Issuing Authority: Department of State. Date of Issue: 18 JUN 2021. Expiration Date: 17 JUN 2031. Endorsement: Bearer is a citizen of the United States."
            )
        )
    )

    val invoiceDoc = BenchmarkDocument(
        id = 105L,
        name = "Consulting_Invoice_INV-2026-089.pdf",
        categoryName = "Finance",
        isFavorite = false,
        modifiedAt = 1735500000000L,
        chunks = listOf(
            BenchmarkChunk(
                chunkId = 1051L,
                documentId = 105L,
                pageNumber = 1,
                chunkText = "INVOICE #INV-2026-089. Issued by Apex Cloud Consulting LLC. Bill To: Rivera Tech Ventures. Issue Date: January 15, 2026. Payment Due Date: February 14, 2026."
            ),
            BenchmarkChunk(
                chunkId = 1052L,
                documentId = 105L,
                pageNumber = 1,
                chunkText = "Line Items: Mobile Architecture Review 40 hrs @ $150/hr = $6,000.00. Subtotal: $6,000.00. Sales Tax (8.25%): $495.00. Total Balance Due: $6,495.00 USD. Wire transfer routing: #021000021."
            )
        )
    )

    val receiptDoc = BenchmarkDocument(
        id = 106L,
        name = "Office_Supplies_Receipt_Jan2026.pdf",
        categoryName = "Finance",
        isFavorite = false,
        modifiedAt = 1735200000000L,
        chunks = listOf(
            BenchmarkChunk(
                chunkId = 1061L,
                documentId = 106L,
                pageNumber = 1,
                chunkText = "OfficeMart Store #442. Date: 01/10/2026 14:22. Items: Standing Desk Converter $189.99, Ergonomic Keyboard $89.00, USB-C Docking Station $129.50. Total: $408.49 Paid via VISA *1234."
            )
        )
    )

    val researchPaperDoc = BenchmarkDocument(
        id = 107L,
        name = "Efficient_Vector_Search_Mobile_2025.pdf",
        categoryName = "Research",
        isFavorite = true,
        modifiedAt = 1734500000000L,
        chunks = listOf(
            BenchmarkChunk(
                chunkId = 1071L,
                documentId = 107L,
                pageNumber = 1,
                chunkText = "Abstract: Efficient Subword Embedding and Hybrid Retrieval on Edge Devices. We evaluate quantized INT8 transformer models with all-MiniLM-L6-v2 on ARM64 mobile hardware."
            ),
            BenchmarkChunk(
                chunkId = 1072L,
                documentId = 107L,
                pageNumber = 2,
                chunkText = "Methodology: We combine inverted index lexical matching (BM25 / FTS4) with 384-dimensional dense vector embeddings using Reciprocal Rank Fusion (k=60), boosting Recall@5 by 24% over single-channel retrieval."
            )
        )
    )

    val manualDoc = BenchmarkDocument(
        id = 108L,
        name = "EdgeGateway_API_Config_Manual.pdf",
        categoryName = "Technical",
        isFavorite = false,
        modifiedAt = 1733000000000L,
        chunks = listOf(
            BenchmarkChunk(
                chunkId = 1081L,
                documentId = 108L,
                pageNumber = 1,
                chunkText = "EdgeGateway v3.4 Deployment Guide. Configuration: bind host 0.0.0.0, port 8080, TLS 1.3 only. Maximum concurrent connections: 5000. Request timeout parameter: 30s."
            ),
            BenchmarkChunk(
                chunkId = 1082L,
                documentId = 108L,
                pageNumber = 2,
                chunkText = "Troubleshooting and Error Codes: Error 5002 indicates upstream socket timeout. Error 5004 indicates invalid authentication header or missing bearer token."
            )
        )
    )

    val certificateDoc = BenchmarkDocument(
        id = 109L,
        name = "Cloud_Solutions_Architect_Certificate.pdf",
        categoryName = "Career",
        isFavorite = true,
        modifiedAt = 1732000000000L,
        chunks = listOf(
            BenchmarkChunk(
                chunkId = 1091L,
                documentId = 109L,
                pageNumber = 1,
                chunkText = "Certificate of Achievement. This certifies that Alex Rivera has successfully earned the credential: Professional Cloud Solutions Architect. Certificate ID: CSA-2023-9941."
            ),
            BenchmarkChunk(
                chunkId = 1092L,
                documentId = 109L,
                pageNumber = 1,
                chunkText = "Certification Issue Date: November 15, 2023. Valid Through: November 15, 2026. Verification URL: https://credentials.cloudexample.org/verify/CSA-2023-9941."
            )
        )
    )

    val policyDoc = BenchmarkDocument(
        id = 110L,
        name = "Corporate_Remote_Work_Security_Policy.pdf",
        categoryName = "Policy",
        isFavorite = false,
        modifiedAt = 1731000000000L,
        chunks = listOf(
            BenchmarkChunk(
                chunkId = 1101L,
                documentId = 110L,
                pageNumber = 1,
                chunkText = "Corporate Information Security Policy 4.2: Remote Work Guidelines. All remote laptop storage must have full disk encryption enabled using AES-256 or hardware BitLocker."
            ),
            BenchmarkChunk(
                chunkId = 1102L,
                documentId = 110L,
                pageNumber = 2,
                chunkText = "Network Security: Connecting to corporate resources requires multi-factor authentication (MFA) and an encrypted WireGuard or IPsec VPN tunnel. Public Wi-Fi without VPN is strictly prohibited."
            )
        )
    )

    val allDocuments: List<BenchmarkDocument> = listOf(
        transcriptDoc,
        syllabusDoc,
        resumeDoc,
        passportDoc,
        invoiceDoc,
        receiptDoc,
        researchPaperDoc,
        manualDoc,
        certificateDoc,
        policyDoc
    )

    val allChunks: List<BenchmarkChunk> = allDocuments.flatMap { it.chunks }
}
