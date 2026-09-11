package com.example.data.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Handles app lock state and PIN verification without storing the PIN itself. */
class SecurityManager(private val context: Context) {
    private val prefs = context.getSharedPreferences(
        "docmind_security_prefs",
        Context.MODE_PRIVATE
    )

    private val _isAppLocked = MutableStateFlow(isBiometricEnabled() || isPinEnabled())
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _autoLockTimeoutMinutes = MutableStateFlow(
        prefs.getInt(KEY_AUTO_LOCK_TIMEOUT, 5).coerceAtLeast(1)
    )
    val autoLockTimeoutMinutes: StateFlow<Int> = _autoLockTimeoutMinutes.asStateFlow()

    fun isBiometricEnabled(): Boolean =
        prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        if (!enabled && !isPinEnabled()) {
            _isAppLocked.value = false
        }
    }

    fun isPinEnabled(): Boolean =
        prefs.contains(KEY_PIN_HASH) || prefs.contains(KEY_LEGACY_PIN)

    /** Sets a PIN using PBKDF2 with a random salt. The plaintext PIN is never persisted. */
    fun setPin(pin: String?) {
        if (pin == null) {
            prefs.edit()
                .remove(KEY_PIN_HASH)
                .remove(KEY_PIN_SALT)
                .remove(KEY_LEGACY_PIN)
                .apply()
            if (!isBiometricEnabled()) _isAppLocked.value = false
            return
        }

        require(pin.length >= 4) { "PIN must contain at least 4 digits." }
        require(pin.all(Char::isDigit)) { "PIN must contain digits only." }

        val salt = ByteArray(SALT_SIZE).also(SecureRandom()::nextBytes)
        val hash = derivePinHash(pin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, salt.toHex())
            .putString(KEY_PIN_HASH, hash.toHex())
            .remove(KEY_LEGACY_PIN)
            .apply()
        _isAppLocked.value = true
    }

    fun verifyPin(input: String): Boolean {
        val storedHash = prefs.getString(KEY_PIN_HASH, null)
        val storedSalt = prefs.getString(KEY_PIN_SALT, null)

        val valid = if (storedHash != null && storedSalt != null) {
            val salt = storedSalt.hexToBytesOrNull()
            val expected = storedHash.hexToBytesOrNull()
            salt != null && expected != null &&
                MessageDigest.isEqual(derivePinHash(input, salt), expected)
        } else {
            // One-time migration for versions that stored the PIN as plaintext.
            val legacy = prefs.getString(KEY_LEGACY_PIN, null)
            val legacyValid = legacy != null && legacy == input
            if (legacyValid) setPin(input)
            legacyValid
        }

        if (valid) _isAppLocked.value = false
        return valid
    }

    fun setAutoLockTimeout(minutes: Int) {
        val normalized = minutes.coerceAtLeast(1)
        prefs.edit().putInt(KEY_AUTO_LOCK_TIMEOUT, normalized).apply()
        _autoLockTimeoutMinutes.value = normalized
    }

    fun markAppBackgrounded(now: Long = System.currentTimeMillis()) {
        if (isBiometricEnabled() || isPinEnabled()) {
            prefs.edit().putLong(KEY_LAST_BACKGROUNDED_AT, now).apply()
        }
    }

    fun lockIfAutoLockExpired(now: Long = System.currentTimeMillis()) {
        if (!isBiometricEnabled() && !isPinEnabled()) return
        val lastBackgroundedAt = prefs.getLong(KEY_LAST_BACKGROUNDED_AT, 0L)
        if (lastBackgroundedAt <= 0L) return

        val timeoutMs = _autoLockTimeoutMinutes.value * 60_000L
        if (now - lastBackgroundedAt >= timeoutMs) {
            lockApp()
        }
    }

    fun unlockApp() { _isAppLocked.value = false }

    fun lockApp() {
        if (isBiometricEnabled() || isPinEnabled()) _isAppLocked.value = true
    }

    fun canAuthenticateWithBiometrics(): Boolean {
        val biometricManager = BiometricManager.from(context)
        return biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticateWithBiometrics(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    _isAppLocked.value = false
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onError("Biometric authentication failed. Try again or use PIN.")
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock DocMind AI")
            .setSubtitle("Authenticate to access your private document vault")
            .setNegativeButtonText(if (isPinEnabled()) "Use PIN" else "Cancel")
            .build()

        prompt.authenticate(promptInfo)
    }

    private fun derivePinHash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }

    private fun String.hexToBytesOrNull(): ByteArray? {
        if (length % 2 != 0) return null
        return runCatching {
            ByteArray(length / 2) { index ->
                substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }

    private companion object {
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_LEGACY_PIN = "user_pin"
        const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        const val KEY_AUTO_LOCK_TIMEOUT = "auto_lock_timeout"
        const val KEY_LAST_BACKGROUNDED_AT = "last_backgrounded_at"
        const val SALT_SIZE = 16
        const val PBKDF2_ITERATIONS = 120_000
        const val HASH_BITS = 256
    }
}
