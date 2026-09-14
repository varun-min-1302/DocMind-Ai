package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.security.SecurityManager
import com.example.data.security.VaultAuthState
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
@Config(manifest = Config.NONE)
class Phase48SecurityHardeningTest {

    private lateinit var context: Context
    private lateinit var securityManager: SecurityManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        // Clear prefs before each test
        val prefs = context.getSharedPreferences("docmind_security_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        securityManager = SecurityManager(context)
    }

    @Test
    fun testCaseA_noPinNoBiometric_opensDirectly() {
        // CASE A: Both disabled
        assertFalse(securityManager.isPinEnabled())
        assertFalse(securityManager.isBiometricEnabled())
        assertEquals(VaultAuthState.Unlocked, securityManager.authState.value)
        assertFalse(securityManager.isAppLocked.value)
    }

    @Test
    fun testCaseB_pinOnly_requiresPin() {
        // CASE B: PIN enabled, biometric disabled
        securityManager.setPin("1234")
        assertTrue(securityManager.isPinEnabled())
        assertFalse(securityManager.isBiometricEnabled())

        // Must be in PinRequired state
        val state = securityManager.authState.value
        assertTrue("State must be PinRequired but was $state", state is VaultAuthState.PinRequired)
        assertFalse("Cannot retry biometric when biometric disabled", (state as VaultAuthState.PinRequired).canRetryBiometric)
        assertTrue(securityManager.isAppLocked.value)

        // Incorrect PIN: remains in PinRequired with error
        val wrongPin = securityManager.verifyPin("9999")
        assertFalse(wrongPin)
        val failState = securityManager.authState.value
        assertTrue("State must remain PinRequired on wrong PIN", failState is VaultAuthState.PinRequired)
        assertEquals("Incorrect PIN. Try again.", (failState as VaultAuthState.PinRequired).errorMessage)
        assertTrue(securityManager.isAppLocked.value)

        // Correct PIN: transitions to Unlocked
        val correctPin = securityManager.verifyPin("1234")
        assertTrue(correctPin)
        assertEquals(VaultAuthState.Unlocked, securityManager.authState.value)
        assertFalse(securityManager.isAppLocked.value)
    }

    @Test
    fun testCaseC_biometricOnly_failureLeavesNoPinFallback() {
        // CASE C: Biometric enabled, PIN disabled
        securityManager.setBiometricEnabled(true)
        assertTrue(securityManager.isBiometricEnabled())
        assertFalse(securityManager.isPinEnabled())

        // If biometric fails or is cancelled, requestPinFallback with disabled PIN transitions to Locked
        securityManager.requestPinFallback("Biometric verification wasn't completed.")
        val state = securityManager.authState.value
        assertTrue("State must be Locked without PIN fallback", state is VaultAuthState.Locked)
        assertEquals("Biometric verification wasn't completed.", (state as VaultAuthState.Locked).message)
        assertTrue(securityManager.isAppLocked.value)
    }

    @Test
    fun testCaseD_bothEnabled_biometricFirstAndPinFallback() {
        // CASE D: Both enabled
        securityManager.setPin("4321")
        securityManager.setBiometricEnabled(true)
        assertTrue(securityManager.isPinEnabled())
        assertTrue(securityManager.isBiometricEnabled())

        // Lock the vault
        securityManager.lockApp()

        // Fallback to PIN (e.g. user tapped "Use PIN" on biometric prompt or prompt error)
        securityManager.requestPinFallback("Use your PIN to unlock DocMind.")
        val state = securityManager.authState.value
        assertTrue("State must transition to PinRequired on fallback", state is VaultAuthState.PinRequired)
        assertEquals("Use your PIN to unlock DocMind.", (state as VaultAuthState.PinRequired).errorMessage)
        assertTrue(securityManager.isAppLocked.value)

        // Verify PIN unlocks successfully
        val success = securityManager.verifyPin("4321")
        assertTrue(success)
        assertEquals(VaultAuthState.Unlocked, securityManager.authState.value)
        assertFalse(securityManager.isAppLocked.value)
    }

    @Test
    fun testDeterministicTransitions_retryBiometric() {
        securityManager.setPin("7890")
        securityManager.setBiometricEnabled(true)

        // Start in PinRequired
        securityManager.requestPinFallback("Use your PIN")
        assertTrue(securityManager.authState.value is VaultAuthState.PinRequired)

        // User taps "Try biometric again"
        securityManager.retryBiometric()
        if (securityManager.canAuthenticateWithBiometrics()) {
            assertEquals(VaultAuthState.BiometricAuthenticating, securityManager.authState.value)
        }
    }

    @Test
    fun testAutoLock_timeoutBehavior() {
        securityManager.setPin("1111")
        securityManager.verifyPin("1111")
        assertEquals(VaultAuthState.Unlocked, securityManager.authState.value)

        securityManager.setAutoLockTimeout(5) // 5 minutes
        val now = System.currentTimeMillis()

        // Backgrounded
        securityManager.markAppBackgrounded(now)

        // Resumed before 5 minutes (e.g. 2 minutes later)
        securityManager.lockIfAutoLockExpired(now + 2 * 60_000L)
        assertEquals("Should remain Unlocked if timeout not reached", VaultAuthState.Unlocked, securityManager.authState.value)

        // Resumed after 5 minutes (e.g. 6 minutes later)
        securityManager.lockIfAutoLockExpired(now + 6 * 60_000L)
        assertTrue("Must lock after timeout expired", securityManager.authState.value !is VaultAuthState.Unlocked)
        assertTrue(securityManager.isAppLocked.value)
    }

    @Test
    fun testLockOnLeave_immediateLock() {
        securityManager.setPin("2222")
        securityManager.verifyPin("2222")
        assertEquals(VaultAuthState.Unlocked, securityManager.authState.value)

        securityManager.setLockOnLeaveEnabled(true)
        assertTrue(securityManager.isLockOnLeaveEnabled())

        // App backgrounded
        securityManager.markAppBackgrounded()
        assertTrue("Must immediately lock when lock-on-leave is enabled", securityManager.authState.value !is VaultAuthState.Unlocked)
        assertTrue(securityManager.isAppLocked.value)
    }

    @Test
    fun testDisablingPin_whenBiometricDisabled_unlocks() {
        securityManager.setPin("3333")
        securityManager.setBiometricEnabled(false)
        securityManager.lockApp()
        assertTrue(securityManager.isAppLocked.value)

        // Disable PIN
        securityManager.setPin(null)
        assertFalse(securityManager.isPinEnabled())
        assertEquals(VaultAuthState.Unlocked, securityManager.authState.value)
        assertFalse(securityManager.isAppLocked.value)
    }
}
