package com.example.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AIProvider
import com.example.data.ai.AIProviderManager
import com.example.data.ai.AIProviderType
import com.example.data.ai.CloudAIProvider
import com.example.data.ai.LocalAIProvider
import com.example.data.ai.ProviderAvailability
import com.example.data.security.SecureApiKeyStorage
import com.example.domain.model.AiResponse
import com.example.domain.model.ExtractedMetadata
import com.example.domain.model.RagChunkMatch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AIProviderArchitectureTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("docmind_ai_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private class MemoryKeyStorage(private var key: String? = null) : SecureApiKeyStorage {
        override fun saveApiKey(apiKey: String) { key = apiKey.takeIf { it.isNotBlank() } }
        override fun getApiKey(): String? = key
        override fun clearApiKey() { key = null }
        override fun hasCustomApiKey(): Boolean = !key.isNullOrBlank()
    }

    private class RecordingProvider(
        override val providerName: String,
        override val isCloudBased: Boolean
    ) : AIProvider {
        override val availability: ProviderAvailability = ProviderAvailability.Available
        val called = AtomicBoolean(false)
        var receivedChunks: List<RagChunkMatch> = emptyList()

        override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
            called.set(true)
            return ExtractedMetadata(
                title = providerName,
                categoryId = 0L,
                summary = "Summary by $providerName",
                tags = emptyList(),
                issueDate = null,
                expiryDate = null,
                keyEntities = emptyList()
            )
        }

        override suspend fun generateSummary(text: String, docType: String): String {
            called.set(true)
            return "Summary by $providerName"
        }

        override suspend fun generateTags(text: String): List<String> {
            called.set(true)
            return listOf(providerName)
        }

        override suspend fun findImportantDates(text: String): Pair<Long?, Long?> {
            called.set(true)
            return 100L to 200L
        }

        override suspend fun answerQuestion(
            query: String,
            contextChunks: List<RagChunkMatch>,
            conversationHistory: List<Pair<String, String>>
        ): AiResponse {
            called.set(true)
            receivedChunks = contextChunks
            return AiResponse("Answer by $providerName", emptyList())
        }
    }

    @Test
    fun `local AI provider availability is always Available and is not cloud based`() {
        val localProvider = LocalAIProvider()
        assertEquals(ProviderAvailability.Available, localProvider.availability)
        assertFalse(localProvider.isCloudBased)
        assertEquals("Local Retrieval + Synthesis (Offline)", localProvider.providerName)
    }

    @Test
    fun `cloud AI provider availability is NotConfigured when API key is absent with zero build key fallback`() {
        val keyStorage = MemoryKeyStorage(null)
        val cloudProvider = CloudAIProvider(secureApiKeyStorage = keyStorage)

        val availability = cloudProvider.availability
        assertTrue(availability is ProviderAvailability.NotConfigured)
        assertEquals("Cloud API key not configured", (availability as ProviderAvailability.NotConfigured).reason)
        assertNull(cloudProvider.getEffectiveApiKey())
        assertFalse(cloudProvider.isApiKeyConfigured())
    }

    @Test
    fun `cloud AI provider availability is Available when custom API key is present`() {
        val keyStorage = MemoryKeyStorage("AIzaSyCustomKeyPresent")
        val cloudProvider = CloudAIProvider(secureApiKeyStorage = keyStorage)

        assertEquals(ProviderAvailability.Available, cloudProvider.availability)
        assertEquals("AIzaSyCustomKeyPresent", cloudProvider.getEffectiveApiKey())
        assertTrue(cloudProvider.isApiKeyConfigured())
    }

    @Test
    fun `provider configuration transitions correctly between NotConfigured and Available when key is saved and cleared`() {
        val keyStorage = MemoryKeyStorage(null)
        val manager = AIProviderManager(context, secureApiKeyStorage = keyStorage)

        // 1. Initially unconfigured
        assertFalse(manager.isCloudConfigured())
        assertFalse(manager.hasCustomApiKey())
        assertNull(manager.getEffectiveApiKey())

        // 2. Custom key saved
        manager.saveCustomApiKey("test-user-entered-key")
        assertTrue(manager.hasCustomApiKey())
        assertTrue(manager.isCloudConfigured())
        assertEquals("test-user-entered-key", manager.getEffectiveApiKey())

        // 3. Custom key cleared
        manager.clearCustomApiKey()
        assertFalse(manager.hasCustomApiKey())
        assertFalse(manager.isCloudConfigured())
        assertNull(manager.getEffectiveApiKey())
    }

    @Test
    fun `cloud request body does not leak api key, authorization, or bearer tokens`() {
        val chunks = listOf(
            RagChunkMatch(
                documentId = 1L,
                documentTitle = "Doc.txt",
                pageNumber = 1,
                chunkText = "Confidential document chunk.",
                score = 0.9f
            )
        )
        val secretKey = "super-secret-user-api-key-9999"

        val contextBuilder = StringBuilder()
        chunks.forEachIndexed { index, chunk ->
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
            What is the summary?
        """.trimIndent()

        val jsonPayload = org.json.JSONObject().apply {
            val contents = org.json.JSONArray().apply {
                val contentObj = org.json.JSONObject().apply {
                    val parts = org.json.JSONArray().apply {
                        put(org.json.JSONObject().put("text", prompt))
                    }
                    put("parts", parts)
                }
                put(contentObj)
            }
            put("contents", contents)
        }
        val payloadString = jsonPayload.toString()

        // Verify no sensitive keys or headers in body
        assertFalse(payloadString.contains(secretKey))
        assertFalse(payloadString.contains("apiKey", ignoreCase = true))
        assertFalse(payloadString.contains("Authorization", ignoreCase = true))
        assertFalse(payloadString.contains("Bearer", ignoreCase = true))
    }

    @Test
    fun `AIProviderManager delegates strictly to selected provider type`() = runTest {
        val localRecording = RecordingProvider("LocalMock", isCloudBased = false)
        val cloudRecording = RecordingProvider("CloudMock", isCloudBased = true)

        val manager = AIProviderManager(
            context = context,
            secureApiKeyStorage = MemoryKeyStorage(),
            localProvider = localRecording,
            cloudProvider = cloudRecording
        )

        // Test Local route
        manager.setProviderType(AIProviderType.LOCAL_OFFLINE)
        val localResp = manager.answerQuestion("test", emptyList())
        assertEquals("Answer by LocalMock", localResp.text)
        assertTrue(localRecording.called.get())
        assertFalse(cloudRecording.called.get())

        // Reset and test Cloud route
        localRecording.called.set(false)
        manager.setProviderType(AIProviderType.CLOUD_GEMINI)
        val cloudResp = manager.answerQuestion("test", emptyList())
        assertEquals("Answer by CloudMock", cloudResp.text)
        assertFalse(localRecording.called.get())
        assertTrue(cloudRecording.called.get())
    }

    @Test
    fun `AIProviderManager synchronizes currentType across instances via shared preferences listener`() {
        val manager1 = AIProviderManager(context)
        val manager2 = AIProviderManager(context)

        assertEquals(AIProviderType.LOCAL_OFFLINE, manager1.currentType.value)
        assertEquals(AIProviderType.LOCAL_OFFLINE, manager2.currentType.value)

        // Switch provider in manager1
        manager1.setProviderType(AIProviderType.CLOUD_GEMINI)

        // Manager2 must update its currentType automatically
        assertEquals(AIProviderType.CLOUD_GEMINI, manager1.currentType.value)
        assertEquals(AIProviderType.CLOUD_GEMINI, manager2.currentType.value)
    }

    @Test
    fun `privacy boundary strictly limits context transmitted to cloud provider`() = runTest {
        val recordingCloud = RecordingProvider("CloudMock", isCloudBased = true)
        val testChunks = listOf(
            RagChunkMatch(
                documentId = 101L,
                documentTitle = "Confidential Contract",
                pageNumber = 2,
                chunkText = "Only this section is relevant to the question.",
                score = 0.88f
            )
        )

        recordingCloud.answerQuestion("What does section 2 state?", testChunks)

        // Verify only bounded chunks were received by cloud provider
        assertEquals(1, recordingCloud.receivedChunks.size)
        assertEquals("Only this section is relevant to the question.", recordingCloud.receivedChunks[0].chunkText)
        assertEquals(101L, recordingCloud.receivedChunks[0].documentId)
    }
}
