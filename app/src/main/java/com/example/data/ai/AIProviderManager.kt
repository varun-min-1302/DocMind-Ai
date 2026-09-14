package com.example.data.ai

import android.content.Context
import com.example.data.security.AndroidKeystoreApiKeyStorage
import com.example.data.security.SecureApiKeyStorage
import com.example.domain.model.AiResponse
import com.example.domain.model.ExtractedMetadata
import com.example.domain.model.RagChunkMatch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AIProviderType {
    LOCAL_OFFLINE,
    CLOUD_GEMINI
}

class AIProviderManager(
    private val context: Context,
    val secureApiKeyStorage: SecureApiKeyStorage = AndroidKeystoreApiKeyStorage(context),
    private val localProvider: AIProvider = LocalAIProvider(),
    private val cloudProvider: AIProvider = CloudAIProvider(secureApiKeyStorage)
) : AIProvider {

    private val prefs = context.getSharedPreferences("docmind_ai_prefs", Context.MODE_PRIVATE)

    private val _currentType = MutableStateFlow(
        if (prefs.getString("ai_provider_type", "LOCAL") == "CLOUD") AIProviderType.CLOUD_GEMINI
        else AIProviderType.LOCAL_OFFLINE
    )
    val currentType: StateFlow<AIProviderType> = _currentType.asStateFlow()

    private val prefListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "ai_provider_type") {
            _currentType.value = if (prefs.getString("ai_provider_type", "LOCAL") == "CLOUD") AIProviderType.CLOUD_GEMINI
            else AIProviderType.LOCAL_OFFLINE
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
    }

    fun setProviderType(type: AIProviderType) {
        _currentType.value = type
        prefs.edit().putString("ai_provider_type", if (type == AIProviderType.CLOUD_GEMINI) "CLOUD" else "LOCAL").apply()
    }

    val activeProvider: AIProvider
        get() = when (_currentType.value) {
            AIProviderType.LOCAL_OFFLINE -> localProvider
            AIProviderType.CLOUD_GEMINI -> cloudProvider
        }

    override val providerName: String
        get() = activeProvider.providerName

    override val isCloudBased: Boolean
        get() = activeProvider.isCloudBased

    override val availability: ProviderAvailability
        get() = activeProvider.availability

    fun saveCustomApiKey(key: String) {
        secureApiKeyStorage.saveApiKey(key)
    }

    fun clearCustomApiKey() {
        secureApiKeyStorage.clearApiKey()
    }

    fun hasCustomApiKey(): Boolean {
        return secureApiKeyStorage.hasCustomApiKey()
    }

    fun getEffectiveApiKey(): String? {
        val customKey = secureApiKeyStorage.getApiKey()
        if (!customKey.isNullOrBlank()) return customKey
        return null
    }

    fun isCloudConfigured(): Boolean {
        return getEffectiveApiKey() != null
    }

    override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
        return activeProvider.extractMetadata(extractedText, fileName)
    }

    override suspend fun generateSummary(text: String, docType: String): String {
        return activeProvider.generateSummary(text, docType)
    }

    override suspend fun generateTags(text: String): List<String> {
        return activeProvider.generateTags(text)
    }

    override suspend fun findImportantDates(text: String): Pair<Long?, Long?> {
        return activeProvider.findImportantDates(text)
    }

    override suspend fun answerQuestion(
        query: String,
        contextChunks: List<RagChunkMatch>,
        conversationHistory: List<Pair<String, String>>
    ): AiResponse {
        // Authoritative provider routing:
        // When LOCAL_OFFLINE is selected, ONLY localProvider is executed.
        // If it throws or is unavailable, zero cloud requests are ever sent.
        return activeProvider.answerQuestion(query, contextChunks, conversationHistory)
    }
}
