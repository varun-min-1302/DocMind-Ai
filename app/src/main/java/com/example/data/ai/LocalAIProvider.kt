package com.example.data.ai

import com.example.domain.model.AiResponse
import com.example.domain.model.ExtractedMetadata
import com.example.domain.model.RagChunkMatch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.regex.Pattern

class LocalAIProvider : AIProvider {
    override val providerName: String = "Local On-Device AI (Private & Offline)"
    override val isCloudBased: Boolean = false

    override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
        val lower = extractedText.lowercase(Locale.getDefault())
        val nameLower = fileName.lowercase(Locale.getDefault())

        // 1. Detect Category
        val categoryId = detectCategory(lower, nameLower)

        // 2. Generate Summary
        val summary = generateSummary(extractedText, fileName)

        // 3. Generate Tags
        val tags = generateTags(extractedText)

        // 4. Find Dates
        val (issueDate, expiryDate) = findImportantDates(extractedText)

        // 5. Key entities
        val entities = extractEntities(extractedText)

        val cleanTitle = fileName.substringBeforeLast(".")
            .replace("_", " ")
            .replace("-", " ")
            .split(" ")
            .joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }

        return ExtractedMetadata(
            title = cleanTitle,
            categoryId = categoryId,
            summary = summary,
            tags = tags,
            issueDate = issueDate,
            expiryDate = expiryDate,
            keyEntities = entities
        )
    }

    private fun detectCategory(text: String, fileName: String): Long {
        val combined = "$text $fileName"
        return when {
            combined.contains("resume") || combined.contains("curriculum vitae") || combined.contains("job offer") ||
                    combined.contains("employment") || combined.contains("experience") -> 2L // Career

            combined.contains("certificate") || combined.contains("certification") || combined.contains("credential") ||
                    combined.contains("diploma") || combined.contains("award") || combined.contains("honors") -> 4L // Certificates

            combined.contains("bill") || combined.contains("invoice") || combined.contains("utility") ||
                    combined.contains("electric") || combined.contains("water bill") || combined.contains("charge") ||
                    combined.contains("amount due") || combined.contains("payment due") -> 5L // Bills

            combined.contains("bank") || combined.contains("tax") || combined.contains("w2") ||
                    combined.contains("1099") || combined.contains("financial") || combined.contains("statement") ||
                    combined.contains("loan") || combined.contains("mortgage") -> 3L // Finance

            combined.contains("university") || combined.contains("college") || combined.contains("degree") ||
                    combined.contains("school") || combined.contains("student") || combined.contains("grade") ||
                    combined.contains("course") || combined.contains("syllabus") || combined.contains("gpa") -> 1L // Education

            combined.contains("lease") || combined.contains("rent") || combined.contains("passport") ||
                    combined.contains("license") || combined.contains("insurance") || combined.contains("id card") ||
                    combined.contains("personal") -> 6L // Personal

            combined.contains("project") || combined.contains("architecture") || combined.contains("github") ||
                    combined.contains("code") || combined.contains("repository") || combined.contains("spec") -> 7L // Projects

            else -> 8L // Other
        }
    }

    override suspend fun generateSummary(text: String, docType: String): String {
        if (text.isBlank()) return "Empty document or non-text file."
        val sentences = text.split(Regex("[.!?\\n]+"))
            .map { it.trim() }
            .filter { it.length > 20 && !it.contains("http") }

        if (sentences.isEmpty()) {
            return "Document with extracted content: ${text.take(150).trim()}..."
        }

        // Pick 2-3 most informative sentences based on keywords
        val highInfoSentences = sentences.filter { s ->
            val lower = s.lowercase(Locale.getDefault())
            lower.contains("certif") || lower.contains("summary") || lower.contains("agreement") ||
                    lower.contains("due") || lower.contains("total") || lower.contains("experience") ||
                    lower.contains("completed") || lower.contains("valid") || lower.contains("rent") ||
                    lower.contains("grade") || lower.contains("term")
        }

        val selected = if (highInfoSentences.isNotEmpty()) {
            highInfoSentences.take(2).joinToString(" ")
        } else {
            sentences.take(2).joinToString(" ")
        }

        return if (selected.length > 300) selected.take(297) + "..." else selected
    }

    override suspend fun generateTags(text: String): List<String> {
        val lower = text.lowercase(Locale.getDefault())
        val foundTags = mutableSetOf<String>()

        val domainKeywords = mapOf(
            "resume" to "Resume",
            "curriculum vitae" to "CV",
            "android" to "Android",
            "kotlin" to "Kotlin",
            "python" to "Python",
            "java" to "Java",
            "machine learning" to "MachineLearning",
            "certificate" to "Certificate",
            "certification" to "Certification",
            "diploma" to "Diploma",
            "stanford" to "Stanford",
            "lease" to "Lease",
            "rental" to "Rent",
            "apartment" to "Housing",
            "electricity" to "Electricity",
            "utility" to "Utility",
            "bill" to "Bill",
            "invoice" to "Invoice",
            "tax" to "Tax",
            "bank" to "Bank",
            "student" to "Student",
            "university" to "University",
            "passport" to "Passport",
            "license" to "License",
            "insurance" to "Insurance",
            "contract" to "Contract"
        )

        for ((key, tag) in domainKeywords) {
            if (lower.contains(key)) {
                foundTags.add(tag)
            }
        }

        if (foundTags.isEmpty()) {
            foundTags.add("Document")
        }
        return foundTags.take(6).toList()
    }

    override suspend fun findImportantDates(text: String): Pair<Long?, Long?> {
        val lower = text.lowercase(Locale.getDefault())
        val dateCandidates = extractDateCandidates(text)
        if (dateCandidates.isEmpty()) return Pair(null, null)

        val expiryKeywords = listOf(
            "valid through",
            "valid until",
            "expiration date",
            "expires",
            "expiry",
            "due date",
            "due on",
            "term expires"
        )
        val issueKeywords = listOf(
            "issue date",
            "issued",
            "date of issue",
            "effective date",
            "term beginning",
            "billing period"
        )

        return Pair(
            findDateNearKeywords(lower, dateCandidates, issueKeywords),
            findDateNearKeywords(lower, dateCandidates, expiryKeywords)
        )
    }

    private data class DateCandidate(val timestamp: Long, val startIndex: Int)

    private fun extractDateCandidates(text: String): List<DateCandidate> {
        val monthDate = Regex(
            "\\b(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|" +
                "Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|" +
                "Dec(?:ember)?)\\s+\\d{1,2}(?:,?\\s+\\d{2,4})?\\b",
            RegexOption.IGNORE_CASE
        )
        val numericDate = Regex("\\b\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}\\b")
        val isoDate = Regex("\\b\\d{4}-\\d{1,2}-\\d{1,2}\\b")

        return (monthDate.findAll(text) + numericDate.findAll(text) + isoDate.findAll(text))
            .mapNotNull { match ->
                parseDate(match.value)?.let { DateCandidate(it, match.range.first) }
            }
            .sortedBy { it.startIndex }
            .toList()
    }

    private fun parseDate(rawValue: String): Long? {
        val normalized = rawValue.trim().replace(Regex("\\s+"), " ")
        val hasYear = Regex("(?:,?\\s+\\d{4}|[/-]\\d{2,4})$").containsMatchIn(normalized)
        val value = if (hasYear) normalized else {
            val year = Calendar.getInstance().get(Calendar.YEAR)
            "$normalized $year"
        }
        val patterns = listOf(
            "MMMM d, yyyy",
            "MMMM d yyyy",
            "MMM d, yyyy",
            "MMM d yyyy",
            "M/d/yyyy",
            "M/d/yy",
            "M-d-yyyy",
            "M-d-yy",
            "yyyy-M-d"
        )

        return patterns.firstNotNullOfOrNull { pattern ->
            runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                    .parse(value)
                    ?.time
            }.getOrNull()
        }
    }

    private fun findDateNearKeywords(
        lowerText: String,
        dateCandidates: List<DateCandidate>,
        keywords: List<String>
    ): Long? {
        val keywordRanges = keywords.flatMap { keyword ->
            Regex("\\b${Regex.escape(keyword)}\\b").findAll(lowerText)
                .map { it.range }
                .toList()
        }
        return keywordRanges
            .flatMap { range ->
                dateCandidates.mapNotNull { candidate ->
                    val distance = when {
                        candidate.startIndex >= range.first -> candidate.startIndex - range.first
                        range.first - candidate.startIndex <= 80 -> range.first - candidate.startIndex
                        else -> null
                    }
                    if (distance != null && distance <= 120) distance to candidate.timestamp else null
                }
            }
            .minByOrNull { it.first }
            ?.second
    }

    private fun extractEntities(text: String): List<String> {
        val entities = mutableListOf<String>()
        // Simple extraction of capitalized proper names, numbers with currency, emails
        val emailMatcher = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,6}").matcher(text)
        if (emailMatcher.find()) entities.add("Email: " + emailMatcher.group())

        val amountMatcher = Pattern.compile("\\$[0-9]+(\\.[0-9]{2})?").matcher(text)
        if (amountMatcher.find()) entities.add("Amount: " + amountMatcher.group())

        val idMatcher = Pattern.compile("(ID|Account|Credential)\\s*(#|Number)?[:\\s]*[A-Z0-9-]+").matcher(text)
        if (idMatcher.find()) entities.add(idMatcher.group().trim())

        return entities.take(5)
    }

    override suspend fun answerQuestion(
        query: String,
        contextChunks: List<RagChunkMatch>,
        conversationHistory: List<Pair<String, String>>
    ): AiResponse {
        val queryLower = query.lowercase(Locale.getDefault())

        // Strict RAG Rule from prompt:
        // "The AI must NOT blindly answer from general knowledge when the user asks about their documents.
        // If the required information cannot be found: 'I couldn't find this information in your documents.'"
        if (contextChunks.isEmpty()) {
            return AiResponse(
                text = "I couldn't find this information in your documents. Try searching for specific filenames, keywords, or categories present in your vault.",
                sources = emptyList(),
                isFromOfflineEngine = true
            )
        }

        // Relevant chunks retrieved! Formulate structured, grounded answer
        val matchingSources = contextChunks.take(3)
        val answerBuilder = StringBuilder()

        val topChunk = matchingSources.first()
        val docName = topChunk.documentTitle

        when {
            queryLower.contains("certificate") || queryLower.contains("credential") || queryLower.contains("course") -> {
                val certChunks = matchingSources.filter { it.documentTitle.contains("Certificate", ignoreCase = true) }
                if (certChunks.isNotEmpty()) {
                    answerBuilder.append("I found relevant certificate records in your vault:\n\n")
                    certChunks.forEach { chunk ->
                        answerBuilder.append("• **${chunk.documentTitle}**: ${chunk.chunkText}\n\n")
                    }
                } else {
                    answerBuilder.append("Based on your documents in **$docName**:\n\n${topChunk.chunkText}\n\n")
                }
            }

            queryLower.contains("resume") || queryLower.contains("skill") || queryLower.contains("experience") || queryLower.contains("job") -> {
                answerBuilder.append("Here is the relevant experience retrieved from your **$docName**:\n\n")
                matchingSources.forEach { chunk ->
                    answerBuilder.append("• ${chunk.chunkText}\n\n")
                }
            }

            queryLower.contains("rent") || queryLower.contains("lease") || queryLower.contains("apartment") || queryLower.contains("landlord") -> {
                answerBuilder.append("Here are the lease terms found in **$docName**:\n\n")
                matchingSources.forEach { chunk ->
                    answerBuilder.append("• ${chunk.chunkText}\n\n")
                }
            }

            queryLower.contains("bill") || queryLower.contains("due") || queryLower.contains("utility") || queryLower.contains("pay") || queryLower.contains("electric") -> {
                answerBuilder.append("Details regarding charges and due dates from **$docName**:\n\n")
                matchingSources.forEach { chunk ->
                    answerBuilder.append("• ${chunk.chunkText}\n\n")
                }
            }

            queryLower.contains("expire") || queryLower.contains("expiry") || queryLower.contains("valid") -> {
                answerBuilder.append("Found document validity information from **$docName**:\n\n")
                matchingSources.forEach { chunk ->
                    answerBuilder.append("• ${chunk.chunkText}\n\n")
                }
            }

            else -> {
                answerBuilder.append("Based on your document **$docName**:\n\n")
                answerBuilder.append(topChunk.chunkText)
                answerBuilder.append("\n\n")
                if (matchingSources.size > 1) {
                    answerBuilder.append("Additional context from **${matchingSources[1].documentTitle}**:\n")
                    answerBuilder.append(matchingSources[1].chunkText)
                    answerBuilder.append("\n\n")
                }
            }
        }

        return AiResponse(
            text = answerBuilder.toString().trim(),
            sources = matchingSources,
            isFromOfflineEngine = true
        )
    }
}
