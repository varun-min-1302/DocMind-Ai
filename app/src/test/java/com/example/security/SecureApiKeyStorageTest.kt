package com.example.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.security.AndroidKeystoreApiKeyStorage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecureApiKeyStorageTest {

    private lateinit var context: Context
    private lateinit var storage: AndroidKeystoreApiKeyStorage

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("docmind_secure_ai_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        storage = AndroidKeystoreApiKeyStorage(context)
    }

    @After
    fun tearDown() {
        storage.clearApiKey()
    }

    @Test
    fun `saving API key encrypts it and getApiKey returns original plaintext`() {
        val testKey = "AIzaSyFakeTestKey1234567890abcdef"
        storage.saveApiKey(testKey)

        assertTrue(storage.hasCustomApiKey())
        assertEquals(testKey, storage.getApiKey())

        // Verify stored value in SharedPreferences is encrypted (not plaintext)
        val prefs = context.getSharedPreferences("docmind_secure_ai_prefs", Context.MODE_PRIVATE)
        val encryptedData = prefs.getString("secure_api_key_ciphertext", null)
        org.junit.Assert.assertNotNull(encryptedData)
        assertFalse(encryptedData!!.contains(testKey))
    }

    @Test
    fun `clearing API key removes it and hasCustomApiKey returns false`() {
        storage.saveApiKey("AIzaSyTestKeyToClear")
        assertTrue(storage.hasCustomApiKey())

        storage.clearApiKey()
        assertFalse(storage.hasCustomApiKey())
        assertNull(storage.getApiKey())
    }

    @Test
    fun `saving blank key clears the stored key`() {
        storage.saveApiKey("AIzaSyInitialKey")
        assertTrue(storage.hasCustomApiKey())

        storage.saveApiKey("   ")
        assertFalse(storage.hasCustomApiKey())
        assertNull(storage.getApiKey())
    }

    @Test
    fun `key persists and is readable across different storage instances`() {
        val testKey = "AIzaSyPersistAcrossInstances"
        storage.saveApiKey(testKey)

        val newStorageInstance = AndroidKeystoreApiKeyStorage(context)
        assertTrue(newStorageInstance.hasCustomApiKey())
        assertEquals(testKey, newStorageInstance.getApiKey())
    }

    @Test
    fun `corrupted ciphertext returns null rather than throwing an unhandled crash`() {
        val prefs = context.getSharedPreferences("docmind_secure_ai_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("secure_api_key_iv", "dGVzdF9pdg==")
            .putString("secure_api_key_ciphertext", "completely_invalid_ciphertext_not_matching_format")
            .commit()

        val retrievedKey = storage.getApiKey()
        assertNull(retrievedKey)
    }
}
