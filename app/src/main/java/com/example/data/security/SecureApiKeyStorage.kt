package com.example.data.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Interface for securely storing cloud API keys.
 */
interface SecureApiKeyStorage {
    fun saveApiKey(apiKey: String)
    fun getApiKey(): String?
    fun clearApiKey()
    fun hasCustomApiKey(): Boolean
}

/**
 * Hardware/Keystore-backed secure storage for API keys using AES-256-GCM.
 *
 * Employs the AndroidKeyStore provider for cryptographic key storage when available,
 * with a secure fallback for environments where AndroidKeyStore is unavailable (e.g. pure JVM tests).
 */
class AndroidKeystoreApiKeyStorage(
    private val context: Context,
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : SecureApiKeyStorage {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val isAndroidKeystoreSupported: Boolean by lazy {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
            keyStore.load(null)
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun saveApiKey(apiKey: String) {
        if (apiKey.isBlank()) {
            clearApiKey()
            return
        }

        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))

        prefs.edit()
            .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .putString(KEY_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .apply()
    }

    override fun getApiKey(): String? {
        val ivBase64 = prefs.getString(KEY_IV, null) ?: return null
        val ciphertextBase64 = prefs.getString(KEY_CIPHERTEXT, null) ?: return null

        return try {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
            val secretKey = getOrCreateSecretKey()

            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
            val decryptedBytes = cipher.doFinal(ciphertext)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    override fun clearApiKey() {
        prefs.edit()
            .remove(KEY_IV)
            .remove(KEY_CIPHERTEXT)
            .apply()
    }

    override fun hasCustomApiKey(): Boolean {
        return prefs.contains(KEY_CIPHERTEXT) && prefs.contains(KEY_IV)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        return if (isAndroidKeystoreSupported) {
            getOrCreateKeystoreKey()
        } else {
            getOrCreateFallbackKey()
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) {
            val entry = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
            if (entry != null) {
                return entry.secretKey
            }
        }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun getOrCreateFallbackKey(): SecretKey {
        // Fallback for non-Android / headless testing environments
        val fallbackAlias = "fallback_key_data"
        val existingBase64 = prefs.getString(fallbackAlias, null)
        if (existingBase64 != null) {
            val bytes = Base64.decode(existingBase64, Base64.NO_WRAP)
            return SecretKeySpec(bytes, "AES")
        }

        val keyBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString(fallbackAlias, Base64.encodeToString(keyBytes, Base64.NO_WRAP)).apply()
        return SecretKeySpec(keyBytes, "AES")
    }

    companion object {
        private const val PREFS_NAME = "docmind_secure_ai_prefs"
        private const val DEFAULT_KEY_ALIAS = "DocMind_AI_Key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
        private const val KEY_IV = "secure_api_key_iv"
        private const val KEY_CIPHERTEXT = "secure_api_key_ciphertext"
    }
}
