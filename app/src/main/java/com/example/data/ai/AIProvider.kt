package com.example.data.ai

import com.example.domain.model.AiResponse
import com.example.domain.model.ExtractedMetadata
import com.example.domain.model.RagChunkMatch

/**
 * Represents the operational readiness state of an AI provider.
 */
sealed class ProviderAvailability {
    data object Available : ProviderAvailability()
    data class Unavailable(val reason: String) : ProviderAvailability()
    data class NotConfigured(val reason: String = "API key not configured") : ProviderAvailability()
}

interface AIProvider {
    val providerName: String
    val isCloudBased: Boolean
    val availability: ProviderAvailability
        get() = ProviderAvailability.Available

    suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata
    suspend fun generateSummary(text: String, docType: String): String
    suspend fun generateTags(text: String): List<String>
    suspend fun findImportantDates(text: String): Pair<Long?, Long?> // (issueDate, expiryDate)
    suspend fun answerQuestion(
        query: String,
        contextChunks: List<RagChunkMatch>,
        conversationHistory: List<Pair<String, String>> = emptyList()
    ): AiResponse
}
