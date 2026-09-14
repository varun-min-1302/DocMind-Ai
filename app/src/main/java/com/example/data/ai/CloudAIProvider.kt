package com.example.data.ai

import com.example.data.security.SecureApiKeyStorage
import com.example.domain.model.AiResponse
import com.example.domain.model.ExtractedMetadata
import com.example.domain.model.RagChunkMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class CloudAIProvider(
    private val secureApiKeyStorage: SecureApiKeyStorage? = null
) : AIProvider {
    override val providerName: String = "Google Gemini 1.5 Flash (Cloud AI)"
    override val isCloudBased: Boolean = true

    override val availability: ProviderAvailability
        get() = if (isApiKeyConfigured()) {
            ProviderAvailability.Available
        } else {
            ProviderAvailability.NotConfigured("Cloud API key not configured")
        }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun getEffectiveApiKey(): String? {
        val customKey = secureApiKeyStorage?.getApiKey()
        if (!customKey.isNullOrBlank()) {
            return customKey
        }
        return null
    }

    fun isApiKeyConfigured(): Boolean {
        return getEffectiveApiKey() != null
    }

    override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
        val apiKey = getEffectiveApiKey()
            ?: throw IllegalStateException("Cloud API key not configured")

        if (extractedText.isBlank()) {
            return ExtractedMetadata(
                title = fileName.substringBeforeLast("."),
                categoryId = 0L,
                summary = "",
                tags = emptyList(),
                issueDate = null,
                expiryDate = null,
                keyEntities = emptyList()
            )
        }

        return withContext(Dispatchers.IO) {
            val prompt = """
                You are an expert document analysis AI. Analyze this document text:
                Filename: $fileName
                Content:
                ${extractedText.take(2000)}
                
                Return a valid JSON object with the following fields:
                - "title": Clean title for the document
                - "summary": 2-3 sentence executive summary
                - "tags": array of 3-6 strings (without hashtag symbol)
                - "hasExpiry": boolean
                - "expiryDaysFromNow": integer days until expiry, or -1 if no expiry
                - "keyEntities": array of important entities or names or numbers
                
                Respond with ONLY raw JSON, no markdown formatting.
            """.trimIndent()

            val responseJson = callGemini(prompt, apiKey)
            parseMetadataJson(responseJson, extractedText, fileName)
        }
    }

    override suspend fun generateSummary(text: String, docType: String): String {
        val apiKey = getEffectiveApiKey()
            ?: throw IllegalStateException("Cloud API key not configured")

        if (text.isBlank()) return ""

        return withContext(Dispatchers.IO) {
            val prompt = "Provide a concise 2-sentence summary of this $docType document:\n\n${text.take(2000)}"
            callGemini(prompt, apiKey).trim()
        }
    }

    override suspend fun generateTags(text: String): List<String> {
        val apiKey = getEffectiveApiKey()
            ?: throw IllegalStateException("Cloud API key not configured")

        if (text.isBlank()) return emptyList()

        return withContext(Dispatchers.IO) {
            val prompt = """
                Generate 3-5 concise topic tags for this document text.
                Return ONLY a comma-separated list of tags, no numbers or bullet points.
                Text:
                ${text.take(1500)}
            """.trimIndent()

            val rawTags = callGemini(prompt, apiKey)
            rawTags.split(",")
                .map { it.trim().replace("#", "") }
                .filter { it.isNotBlank() }
                .take(6)
        }
    }

    override suspend fun findImportantDates(text: String): Pair<Long?, Long?> {
        return Pair(null, null)
    }

    override suspend fun answerQuestion(
        query: String,
        contextChunks: List<RagChunkMatch>,
        conversationHistory: List<Pair<String, String>>
    ): AiResponse {
        val apiKey = getEffectiveApiKey()
            ?: throw IllegalStateException("Cloud API key not configured")

        if (contextChunks.isEmpty()) {
            return AiResponse(
                text = "I couldn't find this information in your documents.",
                sources = emptyList(),
                isFromOfflineEngine = false
            )
        }

        return withContext(Dispatchers.IO) {
            val contextBuilder = StringBuilder()
            contextChunks.forEachIndexed { index, chunk ->
                contextBuilder.append("[Source ${index + 1}]\n")
                contextBuilder.append("Document: ${chunk.documentTitle}\n")
                contextBuilder.append("Page: ${chunk.pageNumber}\n\n")
                contextBuilder.append(chunk.chunkText)
                contextBuilder.append("\n\n")
            }

            val prompt = """
                You are DocMind AI, a private document assistant.
                Answer the user question using ONLY the provided document sources below.
                Strict Rule: If the answer cannot be found in the sources, reply exactly: "I couldn't find this information in your documents."
                Do not hallucinate or extrapolate facts not in the context.
                Whenever you state a fact from the documents, cite the source using its tag, e.g. [Source 1], [Source 2].
                
                DOCUMENT SOURCES:
                $contextBuilder
                
                USER QUESTION:
                $query
            """.trimIndent()

            val answerText = callGemini(prompt, apiKey)
            AiResponse(
                text = answerText.trim(),
                sources = contextChunks,
                isFromOfflineEngine = false
            )
        }
    }

    private fun callGemini(prompt: String, apiKey: String): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent?key=$apiKey"

        val jsonPayload = JSONObject().apply {
            val contents = JSONArray().apply {
                val contentObj = JSONObject().apply {
                    val parts = JSONArray().apply {
                        put(JSONObject().put("text", prompt))
                    }
                    put("parts", parts)
                }
                put(contentObj)
            }
            put("contents", contents)
        }

        val requestBody = jsonPayload.toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string().orEmpty()

        if (!response.isSuccessful) {
            throw Exception("Gemini API error: HTTP ${response.code}")
        }

        val responseJson = JSONObject(responseBody)
        val candidates = responseJson.optJSONArray("candidates")
        val firstCandidate = candidates?.optJSONObject(0)
        val content = firstCandidate?.optJSONObject("content")
        val parts = content?.optJSONArray("parts")
        val firstPart = parts?.optJSONObject(0)
        return firstPart?.optString("text").orEmpty()
    }

    private fun parseMetadataJson(rawJson: String, originalText: String, fileName: String): ExtractedMetadata {
        val cleanJson = rawJson.replace("```json", "").replace("```", "").trim()
        val json = JSONObject(cleanJson)
        val title = json.optString("title", fileName.substringBeforeLast("."))
        val summary = json.optString("summary", "")
        val tagsArray = json.optJSONArray("tags")
        val tags = mutableListOf<String>()
        if (tagsArray != null) {
            for (i in 0 until tagsArray.length()) {
                tags.add(tagsArray.getString(i))
            }
        }

        val expiryDays = json.optInt("expiryDaysFromNow", -1)
        val expiryDate = if (expiryDays > 0) System.currentTimeMillis() + (expiryDays * 86400000L) else null

        val entitiesArray = json.optJSONArray("keyEntities")
        val entities = mutableListOf<String>()
        if (entitiesArray != null) {
            for (i in 0 until entitiesArray.length()) {
                entities.add(entitiesArray.getString(i))
            }
        }

        return ExtractedMetadata(
            title = title,
            categoryId = 0L,
            summary = summary,
            tags = tags,
            issueDate = null,
            expiryDate = expiryDate,
            keyEntities = entities
        )
    }
}
