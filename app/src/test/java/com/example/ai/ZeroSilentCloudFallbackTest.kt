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
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZeroSilentCloudFallbackTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("docmind_ai_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private class MockCloudProvider(
        val callCount: AtomicInteger = AtomicInteger(0)
    ) : AIProvider {
        override val providerName: String = "Mock Cloud"
        override val isCloudBased: Boolean = true
        override val availability: ProviderAvailability = ProviderAvailability.Available

        override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
            callCount.incrementAndGet()
            return ExtractedMetadata(
                title = "Mock Title",
                categoryId = 0L,
                summary = "Mock Summary",
                tags = emptyList(),
                issueDate = null,
                expiryDate = null,
                keyEntities = emptyList()
            )
        }

        override suspend fun generateSummary(text: String, docType: String): String {
            callCount.incrementAndGet()
            return "Cloud summary"
        }

        override suspend fun generateTags(text: String): List<String> {
            callCount.incrementAndGet()
            return listOf("cloud")
        }

        override suspend fun findImportantDates(text: String): Pair<Long?, Long?> {
            callCount.incrementAndGet()
            return null to null
        }

        override suspend fun answerQuestion(
            query: String,
            contextChunks: List<RagChunkMatch>,
            conversationHistory: List<Pair<String, String>>
        ): AiResponse {
            callCount.incrementAndGet()
            return AiResponse("Cloud generated answer", emptyList())
        }
    }

    private class FailingLocalProvider : AIProvider {
        override val providerName: String = "Failing Local"
        override val isCloudBased: Boolean = false
        override val availability: ProviderAvailability = ProviderAvailability.Available

        override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata {
            throw IllegalStateException("Simulated local synthesis or retrieval crash")
        }

        override suspend fun generateSummary(text: String, docType: String): String {
            throw IllegalStateException("Simulated local synthesis or retrieval crash")
        }

        override suspend fun generateTags(text: String): List<String> {
            throw IllegalStateException("Simulated local synthesis or retrieval crash")
        }

        override suspend fun findImportantDates(text: String): Pair<Long?, Long?> {
            throw IllegalStateException("Simulated local synthesis or retrieval crash")
        }

        override suspend fun answerQuestion(
            query: String,
            contextChunks: List<RagChunkMatch>,
            conversationHistory: List<Pair<String, String>>
        ): AiResponse {
            throw IllegalStateException("Simulated local synthesis or retrieval crash")
        }
    }

    private class MockKeyStorage(private var key: String? = null) : SecureApiKeyStorage {
        override fun saveApiKey(apiKey: String) { key = apiKey }
        override fun getApiKey(): String? = key
        override fun clearApiKey() { key = null }
        override fun hasCustomApiKey(): Boolean = !key.isNullOrBlank()
    }

    @Test
    fun `when local provider fails, zero cloud requests are made and error is propagated directly`() = runTest {
        val cloudCallCount = AtomicInteger(0)
        val mockCloud = MockCloudProvider(cloudCallCount)
        val failingLocal = FailingLocalProvider()

        val manager = AIProviderManager(
            context = context,
            secureApiKeyStorage = MockKeyStorage(),
            localProvider = failingLocal,
            cloudProvider = mockCloud
        )

        // Enforce LOCAL_OFFLINE
        manager.setProviderType(AIProviderType.LOCAL_OFFLINE)
        assertEquals(AIProviderType.LOCAL_OFFLINE, manager.currentType.value)

        // Calling manager.answerQuestion MUST throw the local exception directly
        try {
            manager.answerQuestion("test query", emptyList())
            fail("Expected local provider exception to be thrown directly")
        } catch (e: IllegalStateException) {
            assertEquals("Simulated local synthesis or retrieval crash", e.message)
        }

        // CRITICAL INVARIANT: Zero cloud calls
        assertEquals(0, cloudCallCount.get())

        // Preference must remain LOCAL_OFFLINE (no silent auto-switch)
        assertEquals(AIProviderType.LOCAL_OFFLINE, manager.currentType.value)
    }

    @Test
    fun `when local provider is active, cloud provider is never invoked`() = runTest {
        val cloudCallCount = AtomicInteger(0)
        val mockCloud = MockCloudProvider(cloudCallCount)
        val localProvider = LocalAIProvider()

        val manager = AIProviderManager(
            context = context,
            secureApiKeyStorage = MockKeyStorage(),
            localProvider = localProvider,
            cloudProvider = mockCloud
        )
        manager.setProviderType(AIProviderType.LOCAL_OFFLINE)

        val chunks = listOf(
            RagChunkMatch(
                documentId = 1L,
                documentTitle = "Invoice.pdf",
                pageNumber = 1,
                chunkText = "Total due is $500 payable by end of month.",
                score = 0.95f
            )
        )

        val response = manager.answerQuestion("What is the total due?", chunks)
        assertTrue(response.text.isNotBlank())
        assertFalse(manager.isCloudBased)
        assertEquals("Local Retrieval + Synthesis (Offline)", manager.providerName)

        // Cloud was never contacted
        assertEquals(0, cloudCallCount.get())
    }

    @Test
    fun `cloud provider failure never falls back silently to local provider`() = runTest {
        // Test CloudAIProvider directly with no key
        val unconfiguredKeyStorage = MockKeyStorage(null)
        val cloudProvider = CloudAIProvider(secureApiKeyStorage = unconfiguredKeyStorage)

        // Availability must be NotConfigured
        assertTrue(cloudProvider.availability is ProviderAvailability.NotConfigured)

        try {
            cloudProvider.answerQuestion("test query", emptyList())
            fail("Expected IllegalStateException due to missing API key")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("Cloud API key not configured") == true)
        }
    }

    @Test
    fun `when cloud is selected and fails, local provider is never invoked and preference remains CLOUD`() = runTest {
        val localCallCount = AtomicInteger(0)
        val mockLocal = object : AIProvider {
            override val providerName: String = "Mock Local"
            override val isCloudBased: Boolean = false
            override val availability: ProviderAvailability = ProviderAvailability.Available
            override suspend fun extractMetadata(extractedText: String, fileName: String): ExtractedMetadata = TODO()
            override suspend fun generateSummary(text: String, docType: String): String = TODO()
            override suspend fun generateTags(text: String): List<String> = TODO()
            override suspend fun findImportantDates(text: String): Pair<Long?, Long?> = TODO()
            override suspend fun answerQuestion(
                query: String,
                contextChunks: List<RagChunkMatch>,
                conversationHistory: List<Pair<String, String>>
            ): AiResponse {
                localCallCount.incrementAndGet()
                return AiResponse("Local Answer", emptyList())
            }
        }

        val unconfiguredKeyStorage = MockKeyStorage(null)
        val cloudProvider = CloudAIProvider(secureApiKeyStorage = unconfiguredKeyStorage)

        val manager = AIProviderManager(
            context = context,
            secureApiKeyStorage = unconfiguredKeyStorage,
            localProvider = mockLocal,
            cloudProvider = cloudProvider
        )
        manager.setProviderType(AIProviderType.CLOUD_GEMINI)
        assertEquals(AIProviderType.CLOUD_GEMINI, manager.currentType.value)

        try {
            manager.answerQuestion("test query", emptyList())
            fail("Expected exception when cloud has no configured key")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("Cloud API key not configured") == true)
        }

        // CRITICAL INVARIANT: Zero local calls on cloud failure (no silent local fallback)
        assertEquals(0, localCallCount.get())

        // Preference remains CLOUD_GEMINI
        assertEquals(AIProviderType.CLOUD_GEMINI, manager.currentType.value)
    }

    @Test
    fun `when local fails, preference is not mutated, and explicit user switch is required to invoke cloud`() = runTest {
        val cloudCallCount = AtomicInteger(0)
        val mockCloud = MockCloudProvider(cloudCallCount)
        val failingLocal = FailingLocalProvider()

        val manager = AIProviderManager(
            context = context,
            secureApiKeyStorage = MockKeyStorage("custom-key"),
            localProvider = failingLocal,
            cloudProvider = mockCloud
        )
        manager.setProviderType(AIProviderType.LOCAL_OFFLINE)

        // 1. Local failure
        try {
            manager.answerQuestion("query", emptyList())
            fail("Expected failure")
        } catch (e: IllegalStateException) {
            // Expected
        }

        // Invariant: Preference is strictly LOCAL_OFFLINE and zero cloud calls
        assertEquals(AIProviderType.LOCAL_OFFLINE, manager.currentType.value)
        assertEquals(0, cloudCallCount.get())

        // 2. User explicitly initiates switch to Cloud
        manager.setProviderType(AIProviderType.CLOUD_GEMINI)
        assertEquals(AIProviderType.CLOUD_GEMINI, manager.currentType.value)

        // 3. Cloud provider now executes
        val response = manager.answerQuestion("query", emptyList())
        assertEquals(1, cloudCallCount.get())
        assertEquals("Cloud generated answer", response.text)
    }
}
