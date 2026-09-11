package com.example.data.ai

import com.example.domain.model.AiResponse
import com.example.domain.model.ExtractedMetadata
import com.example.domain.model.RagChunkMatch

interface AIProvider {
    val providerName: String
    val isCloudBased: Boolean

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
