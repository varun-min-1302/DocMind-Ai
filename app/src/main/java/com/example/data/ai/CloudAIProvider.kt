package com.example.data.ai

import com.example.BuildConfig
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
    private val localFallback: LocalAIProvider = LocalAIProvider()
) : AIProvider {
    override val providerName: String = "Google Gemini 3.5 Flash (Cloud)"
    override val isCloudBased: Boolean = true

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun isApiKeyConfigured(): Boolean {
        val key = BuildConfig.GEMINI_API_KEY
        return key.isNotBlank() && key != "MY_GEMINI_API_KEY"
    }

    override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
        if (!isApiKeyConfigured() || extractedText.isBlank()) {
            return localFallback.extractMetadata(extractedText, fileName)
        }

        return try {
            withContext(Dispatchers.IO) {
                val prompt = """
                    You are an expert document analysis AI. Analyze this document text:
                    Filename: $fileName
                    Content:
                    ${extractedText.take(2000)}
                    
                    Return a valid JSON object with the following fields:
                    - "title": Clean title for the document
                    - "categoryId": Integer 1 to 8 (1=Education, 2=Career, 3=Finance, 4=Certificates, 5=Bills, 6=Personal, 7=Projects, 8=Other)
                    - "summary": 2-3 sentence executive summary
                    - "tags": array of 3-6 strings (without hashtag symbol)
                    - "hasExpiry": boolean
                    - "expiryDaysFromNow": integer days until expiry, or -1 if no expiry
                    - "keyEntities": array of important entities or names or numbers
                    
                    Respond with ONLY raw JSON, no markdown formatting.
                """.trimIndent()

                val responseJson = callGemini(prompt)
                parseMetadataJson(responseJson, extractedText, fileName)
            }
        } catch (e: Exception) {
            localFallback.extractMetadata(extractedText, fileName)
        }
    }

    override suspend fun generateSummary(text: String, docType: String): String {
        if (!isApiKeyConfigured() || text.isBlank()) {
            return localFallback.generateSummary(text, docType)
        }
        return try {
            withContext(Dispatchers.IO) {
                val prompt = "Provide a concise 2-sentence summary of this $docType document:\n\n${text.take(2000)}"
                callGemini(prompt).trim()
            }
        } catch (e: Exception) {
            localFallback.generateSummary(text, docType)
        }
    }

    override suspend fun generateTags(text: String): List<String> {
        if (!isApiKeyConfigured() || text.isBlank()) {
            return localFallback.generateTags(text)
        }
        return try {
            withContext(Dispatchers.IO) {
                val prompt = "Generate 4-6 concise classification tags for this text. Return comma-separated words only:\n\n${text.take(1500)}"
                val raw = callGemini(prompt)
                raw.split(",").map { it.trim().replace("#", "") }.filter { it.isNotEmpty() }
            }
        } catch (e: Exception) {
            localFallback.generateTags(text)
        }
    }

    override suspend fun findImportantDates(text: String): Pair<Long?, Long?> {
        return localFallback.findImportantDates(text)
    }

    override suspend fun answerQuestion(
        query: String,
        contextChunks: List<RagChunkMatch>,
        conversationHistory: List<Pair<String, String>>
    ): AiResponse {
        if (!isApiKeyConfigured() || contextChunks.isEmpty()) {
            return localFallback.answerQuestion(query, contextChunks, conversationHistory)
        }

        return try {
            withContext(Dispatchers.IO) {
                val contextBuilder = StringBuilder()
                contextChunks.forEachIndexed { index, chunk ->
                    contextBuilder.append("[Source ${index + 1}: ${chunk.documentTitle} (Page ${chunk.pageNumber})]\n")
                    contextBuilder.append(chunk.chunkText)
                    contextBuilder.append("\n\n")
                }

                val prompt = """
                    You are DocMind AI, a private document assistant.
                    Answer the user question using ONLY the provided document sources below.
                    Strict Rule: If the answer cannot be found in the sources, reply exactly: "I couldn't find this information in your documents."
                    Do not hallucinate or extrapolate facts not in the context.
                    Whenever you state a fact, cite the source title.
                    
                    DOCUMENT SOURCES:
                    $contextBuilder
                    
                    USER QUESTION:
                    $query
                """.trimIndent()

                val answerText = callGemini(prompt)
                AiResponse(
                    text = answerText.trim(),
                    sources = contextChunks,
                    isFromOfflineEngine = false
                )
            }
        } catch (e: Exception) {
            localFallback.answerQuestion(query, contextChunks, conversationHistory)
        }
    }

    private fun callGemini(prompt: String): String {
        val apiKey = BuildConfig.GEMINI_API_KEY
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent?key=$apiKey"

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
            throw Exception("Gemini API error: ${response.code} - $responseBody")
        }

        val responseJson = JSONObject(responseBody)
        val candidates = responseJson.optJSONArray("candidates")
        val firstCandidate = candidates?.optJSONObject(0)
        val content = firstCandidate?.optJSONObject("content")
        val parts = content?.optJSONArray("parts")
        val firstPart = parts?.optJSONObject(0)
        return firstPart?.optString("text").orEmpty()
    }

    private suspend fun parseMetadataJson(rawJson: String, originalText: String, fileName: String): ExtractedMetadata {
        val cleanJson = rawJson.replace("```json", "").replace("```", "").trim()
        val json = JSONObject(cleanJson)
        val title = json.optString("title", fileName.substringBeforeLast("."))
        val categoryId = json.optLong("categoryId", 8L)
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
            categoryId = categoryId,
            summary = summary.ifBlank { localFallback.generateSummary(originalText, fileName) },
            tags = if (tags.isNotEmpty()) tags else localFallback.generateTags(originalText),
            issueDate = System.currentTimeMillis() - (14 * 86400000L),
            expiryDate = expiryDate,
            keyEntities = entities
        )
    }
}
