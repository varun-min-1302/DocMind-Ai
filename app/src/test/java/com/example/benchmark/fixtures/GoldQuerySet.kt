package com.example.benchmark.fixtures

enum class QueryCategory {
    EXACT_LEXICAL,
    SEMANTIC,
    MIXED,
    TECHNICAL,
    NEGATIVE,
    AMBIGUOUS
}

data class RetrievalBenchmarkCase(
    val id: String,
    val query: String,
    val category: QueryCategory,
    val relevantChunkIds: Set<Long>,
    val description: String
)

object GoldQuerySet {

    val cases: List<RetrievalBenchmarkCase> = listOf(
        // 1. EXACT LEXICAL QUERIES
        RetrievalBenchmarkCase(
            id = "LEX-01",
            query = "CS-401 Machine Learning syllabus",
            category = QueryCategory.EXACT_LEXICAL,
            relevantChunkIds = setOf(1021L),
            description = "Exact course code and syllabus title"
        ),
        RetrievalBenchmarkCase(
            id = "LEX-02",
            query = "INVOICE #INV-2026-089",
            category = QueryCategory.EXACT_LEXICAL,
            relevantChunkIds = setOf(1051L),
            description = "Exact invoice number and prefix"
        ),
        RetrievalBenchmarkCase(
            id = "LEX-03",
            query = "Standing Desk Converter $189.99",
            category = QueryCategory.EXACT_LEXICAL,
            relevantChunkIds = setOf(1061L),
            description = "Exact line item and price from receipt"
        ),

        // 2. SEMANTIC PARAPHRASED QUERIES (Different words, same concepts)
        RetrievalBenchmarkCase(
            id = "SEM-01",
            query = "student academic grades and university diploma courses",
            category = QueryCategory.SEMANTIC,
            relevantChunkIds = setOf(1011L, 1012L),
            description = "Paraphrased academic achievement and marks"
        ),
        RetrievalBenchmarkCase(
            id = "SEM-02",
            query = "rules for working from home and hard drive encryption requirements",
            category = QueryCategory.SEMANTIC,
            relevantChunkIds = setOf(1101L),
            description = "Paraphrased telecommuting security guidelines"
        ),
        RetrievalBenchmarkCase(
            id = "SEM-03",
            query = "mobile developer employment history and on-device neural networks",
            category = QueryCategory.SEMANTIC,
            relevantChunkIds = setOf(1031L, 1032L),
            description = "Paraphrased career background and ML experience"
        ),

        // 3. MIXED QUERIES (Both exact and semantic signals)
        RetrievalBenchmarkCase(
            id = "MIX-01",
            query = "Alex Rivera consulting invoice total balance and payment due",
            category = QueryCategory.MIXED,
            relevantChunkIds = setOf(1051L, 1052L),
            description = "Exact name and mixed semantic billing concepts"
        ),
        RetrievalBenchmarkCase(
            id = "MIX-02",
            query = "quantized INT8 MiniLM vector search on ARM64 phones",
            category = QueryCategory.MIXED,
            relevantChunkIds = setOf(1071L, 1072L),
            description = "Exact model names with natural language retrieval query"
        ),

        // 4. TECHNICAL QUERIES (Numbers, hyphens, dates, ports, error codes)
        RetrievalBenchmarkCase(
            id = "TECH-01",
            query = "port 8080 timeout 30s bind host 0.0.0.0",
            category = QueryCategory.TECHNICAL,
            relevantChunkIds = setOf(1081L),
            description = "Network binding parameters and timeout seconds"
        ),
        RetrievalBenchmarkCase(
            id = "TECH-02",
            query = "Error 5002 upstream socket timeout",
            category = QueryCategory.TECHNICAL,
            relevantChunkIds = setOf(1082L),
            description = "Specific numeric error code and description"
        ),
        RetrievalBenchmarkCase(
            id = "TECH-03",
            query = "Passport Number P982341109 expiration 17 JUN 2031",
            category = QueryCategory.TECHNICAL,
            relevantChunkIds = setOf(1041L, 1042L),
            description = "Exact alphanumeric passport ID and date format"
        ),
        RetrievalBenchmarkCase(
            id = "TECH-04",
            query = "Certificate CSA-2023-9941 valid through 2026",
            category = QueryCategory.TECHNICAL,
            relevantChunkIds = setOf(1091L, 1092L),
            description = "Hyphenated certification identifier and year"
        ),

        // 5. NEGATIVE QUERIES (Concepts absent from vault)
        RetrievalBenchmarkCase(
            id = "NEG-01",
            query = "dentistry dental cleaning root canal procedure",
            category = QueryCategory.NEGATIVE,
            relevantChunkIds = emptySet(),
            description = "Completely unrepresented dental topic"
        ),
        RetrievalBenchmarkCase(
            id = "NEG-02",
            query = "automobile brake pad replacement repair warranty",
            category = QueryCategory.NEGATIVE,
            relevantChunkIds = emptySet(),
            description = "Completely unrepresented automotive maintenance"
        ),

        // 6. AMBIGUOUS QUERIES (Legitimately touches multiple documents)
        RetrievalBenchmarkCase(
            id = "AMB-01",
            query = "Alex Rivera credentials and certifications",
            category = QueryCategory.AMBIGUOUS,
            relevantChunkIds = setOf(1011L, 1031L, 1091L),
            description = "Name appears across transcript, resume, and certificate"
        ),
        RetrievalBenchmarkCase(
            id = "AMB-02",
            query = "security and encryption protocols",
            category = QueryCategory.AMBIGUOUS,
            relevantChunkIds = setOf(1081L, 1101L, 1102L),
            description = "Touches both API config manual (TLS 1.3) and Remote work policy (AES-256/VPN)"
        )
    )
}
