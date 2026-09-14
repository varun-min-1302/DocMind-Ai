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

/**
 * Authoritative security states for the DocMind document vault.
 * Exactly one authentication state is active at any time.
 */
sealed interface VaultAuthState {
    /**
     * Vault is locked. When only biometric is enabled and cancelled/failed,
     * this state displays a truthful status and retry path (no PIN fallback).
     */
    data class Locked(val message: String? = null) : VaultAuthState

    /**
     * System BiometricPrompt is actively authenticating.
     * PIN keypad and text fields are strictly NOT visible.
     */
    data object BiometricAuthenticating : VaultAuthState

    /**
     * PIN authentication is required. Biometric prompt is dismissed/not running.
     */
    data class PinRequired(
        val errorMessage: String? = null,
        val canRetryBiometric: Boolean = false
    ) : VaultAuthState

    /**
     * PIN is being verified (hash derivation).
     */
    data object AuthenticatingPin : VaultAuthState

    /**
     * Vault is unlocked. Normal app navigation is permitted without re-prompting.
     */
    data object Unlocked : VaultAuthState
}

/** Handles app lock state and PIN verification without storing the PIN itself. */
class SecurityManager(private val context: Context) {
    private val prefs = context.getSharedPreferences(
        "docmind_security_prefs",
        Context.MODE_PRIVATE
    )

    private fun determineInitialState(): VaultAuthState {
        val pinOn = isPinEnabled()
        val bioOn = isBiometricEnabled()
        val bioAvailable = canAuthenticateWithBiometrics()

        return when {
            !pinOn && !bioOn -> VaultAuthState.Unlocked
            bioOn && bioAvailable -> VaultAuthState.BiometricAuthenticating
            pinOn -> VaultAuthState.PinRequired(canRetryBiometric = false)
            bioOn && !bioAvailable -> VaultAuthState.Locked(message = "Biometric unlock isn't available on this device.")
            else -> VaultAuthState.Unlocked
        }
    }

    private val _authState = MutableStateFlow<VaultAuthState>(determineInitialState())
    val authState: StateFlow<VaultAuthState> = _authState.asStateFlow()

    private val _isAppLocked = MutableStateFlow(_authState.value !is VaultAuthState.Unlocked)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _autoLockTimeoutMinutes = MutableStateFlow(
        prefs.getInt(KEY_AUTO_LOCK_TIMEOUT, 5).coerceAtLeast(1)
    )
    val autoLockTimeoutMinutes: StateFlow<Int> = _autoLockTimeoutMinutes.asStateFlow()

    @Volatile
    private var isBiometricPromptActive = false

    private fun setAuthState(state: VaultAuthState) {
        _authState.value = state
        _isAppLocked.value = state !is VaultAuthState.Unlocked
    }

    @androidx.annotation.VisibleForTesting(otherwise = androidx.annotation.VisibleForTesting.NONE)
    fun setAuthStateForTesting(state: VaultAuthState) {
        setAuthState(state)
    }

    fun isBiometricEnabled(): Boolean =
        prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        if (!enabled && !isPinEnabled()) {
            setAuthState(VaultAuthState.Unlocked)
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
            if (!isBiometricEnabled()) {
                setAuthState(VaultAuthState.Unlocked)
            }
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
        setAuthState(determineInitialState())
    }

    fun verifyPin(input: String): Boolean {
        setAuthState(VaultAuthState.AuthenticatingPin)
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

        if (valid) {
            setAuthState(VaultAuthState.Unlocked)
        } else {
            setAuthState(
                VaultAuthState.PinRequired(
                    errorMessage = "Incorrect PIN. Try again.",
                    canRetryBiometric = isBiometricEnabled() && canAuthenticateWithBiometrics()
                )
            )
        }
        return valid
    }

    fun setAutoLockTimeout(minutes: Int) {
        val normalized = minutes.coerceAtLeast(1)
        prefs.edit().putInt(KEY_AUTO_LOCK_TIMEOUT, normalized).apply()
        _autoLockTimeoutMinutes.value = normalized
    }

    fun isLockOnLeaveEnabled(): Boolean =
        prefs.getBoolean(KEY_LOCK_ON_LEAVE, false)

    fun setLockOnLeaveEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_ON_LEAVE, enabled).apply()
    }

    fun changePin(oldPin: String, newPin: String): Boolean {
        if (!verifyPin(oldPin)) return false
        setPin(newPin)
        return true
    }

    fun markAppBackgrounded(now: Long = System.currentTimeMillis()) {
        if (isBiometricEnabled() || isPinEnabled()) {
            if (isLockOnLeaveEnabled()) {
                lockApp()
            }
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

    fun lockApp() {
        if (isBiometricEnabled() || isPinEnabled()) {
            setAuthState(determineInitialState())
        }
    }

    fun retryBiometric() {
        if (isBiometricEnabled() && canAuthenticateWithBiometrics()) {
            setAuthState(VaultAuthState.BiometricAuthenticating)
        }
    }

    fun requestPinFallback(reason: String? = null) {
        if (isPinEnabled()) {
            setAuthState(
                VaultAuthState.PinRequired(
                    errorMessage = reason ?: "Use your PIN to unlock DocMind.",
                    canRetryBiometric = isBiometricEnabled() && canAuthenticateWithBiometrics()
                )
            )
        } else {
            setAuthState(VaultAuthState.Locked(message = reason ?: "Biometric verification wasn't completed."))
        }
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
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (_authState.value is VaultAuthState.Unlocked) {
            return
        }
        if (isBiometricPromptActive) {
            return
        }
        if (!canAuthenticateWithBiometrics()) {
            val msg = "Biometric unlock isn't available on this device."
            if (isPinEnabled()) {
                setAuthState(VaultAuthState.PinRequired(errorMessage = msg, canRetryBiometric = false))
            } else {
                setAuthState(VaultAuthState.Locked(message = msg))
            }
            onError(msg)
            return
        }

        isBiometricPromptActive = true
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    isBiometricPromptActive = false
                    setAuthState(VaultAuthState.Unlocked)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    isBiometricPromptActive = false
                    val friendlyError = when (errorCode) {
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON -> "Use your PIN to unlock DocMind."
                        BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_CANCELED -> "Biometric verification wasn't completed."
                        BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "Biometric locked due to too many attempts."
                        BiometricPrompt.ERROR_HW_NOT_PRESENT, BiometricPrompt.ERROR_HW_UNAVAILABLE, BiometricPrompt.ERROR_NO_BIOMETRICS ->
                            "Biometric unlock isn't available on this device."
                        else -> "Biometric verification wasn't completed."
                    }

                    if (isPinEnabled()) {
                        setAuthState(
                            VaultAuthState.PinRequired(
                                errorMessage = friendlyError,
                                canRetryBiometric = canAuthenticateWithBiometrics() &&
                                        errorCode != BiometricPrompt.ERROR_LOCKOUT_PERMANENT
                            )
                        )
                    } else {
                        setAuthState(VaultAuthState.Locked(message = friendlyError))
                    }
                    onError(friendlyError)
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    // System BiometricPrompt natively displays "Not recognized" on the prompt dialog
                    // and allows the user to re-touch the sensor without closing the prompt.
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock DocMind")
            .setSubtitle("Use your fingerprint or face to continue.")
            .setNegativeButtonText(if (isPinEnabled()) "Use PIN" else "Cancel")
            .build()

        try {
            prompt.authenticate(promptInfo)
        } catch (e: Exception) {
            isBiometricPromptActive = false
            if (isPinEnabled()) {
                setAuthState(
                    VaultAuthState.PinRequired(
                        errorMessage = "Biometric unlock isn't available on this device.",
                        canRetryBiometric = false
                    )
                )
            } else {
                setAuthState(VaultAuthState.Locked(message = "Biometric unlock isn't available on this device."))
            }
            onError("Biometric unlock isn't available on this device.")
        }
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
        const val KEY_LOCK_ON_LEAVE = "lock_on_leave"
        const val SALT_SIZE = 16

        const val PBKDF2_ITERATIONS = 120_000
        const val HASH_BITS = 256
    }
}
