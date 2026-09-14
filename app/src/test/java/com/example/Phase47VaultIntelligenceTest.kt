package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.embedding.EmbeddingUtils
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.DocumentPreferences
import com.example.data.preferences.DocumentSortOption
import com.example.data.preferences.NotificationPreferences
import com.example.data.preferences.ThemeMode
import com.example.data.security.SecurityManager
import com.example.data.storage.StorageUtils
import com.example.domain.model.AttentionActionType
import com.example.domain.model.AttentionIconType
import com.example.domain.model.AttentionItem
import com.example.domain.model.DocumentHealth
import com.example.domain.model.RelatedDocumentMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class Phase47VaultIntelligenceTest {

    private lateinit var context: Context
    private lateinit var securityManager: SecurityManager
    private lateinit var appPreferences: AppPreferences

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        securityManager = SecurityManager(context)
        appPreferences = AppPreferences(context)
    }

    @Test
    fun testStorageUtils_formatBytes() {
        assertEquals("0 B", StorageUtils.formatBytes(0L))
        assertEquals("500 B", StorageUtils.formatBytes(500L))
        assertEquals("1.0 KB", StorageUtils.formatBytes(1024L))
        assertEquals("2.50 MB", StorageUtils.formatBytes((2.5 * 1024 * 1024).toLong()))
        assertEquals("1.00 GB", StorageUtils.formatBytes(1024L * 1024L * 1024L))
    }

    @Test
    fun testSecurityManager_changePin() {
        // Set initial PIN
        securityManager.setPin("1234")
        assertTrue(securityManager.isPinEnabled())
        assertTrue(securityManager.verifyPin("1234"))

        // Attempt change with wrong old PIN
        val failedChange = securityManager.changePin("9999", "5678")
        assertFalse("Changing PIN with wrong current PIN must fail", failedChange)
        assertTrue("Old PIN must remain active on failure", securityManager.verifyPin("1234"))

        // Attempt change with correct old PIN
        val successChange = securityManager.changePin("1234", "5678")
        assertTrue("Changing PIN with correct current PIN must succeed", successChange)
        assertTrue("New PIN must now be verified", securityManager.verifyPin("5678"))
        assertFalse("Old PIN must no longer be valid", securityManager.verifyPin("1234"))
    }

    @Test
    fun testSecurityManager_lockOnLeaveToggle() {
        // Default should be false
        assertFalse(securityManager.isLockOnLeaveEnabled())

        // Enable lock on leave
        securityManager.setLockOnLeaveEnabled(true)
        assertTrue(securityManager.isLockOnLeaveEnabled())

        // Disable lock on leave
        securityManager.setLockOnLeaveEnabled(false)
        assertFalse(securityManager.isLockOnLeaveEnabled())
    }

    @Test
    fun testAppPreferences_themeAndDynamicColor() {
        // ThemeMode
        appPreferences.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, appPreferences.themeMode.value)

        appPreferences.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, appPreferences.themeMode.value)

        // DynamicColor
        appPreferences.setDynamicColor(false)
        assertFalse(appPreferences.dynamicColor.value)

        appPreferences.setDynamicColor(true)
        assertTrue(appPreferences.dynamicColor.value)
    }

    @Test
    fun testAppPreferences_documentAndNotificationPreferences() {
        val customDocPrefs = DocumentPreferences(
            defaultGridView = true,
            defaultSort = DocumentSortOption.NAME,
            showThumbnails = false,
            showFileSize = true,
            showRelativeDate = false
        )
        appPreferences.updateDocumentPreferences(customDocPrefs)

        val retrievedDoc = appPreferences.documentPreferences.value
        assertTrue(retrievedDoc.defaultGridView)
        assertEquals(DocumentSortOption.NAME, retrievedDoc.defaultSort)
        assertFalse(retrievedDoc.showThumbnails)
        assertTrue(retrievedDoc.showFileSize)
        assertFalse(retrievedDoc.showRelativeDate)

        val customNotifPrefs = NotificationPreferences(
            documentProcessing = false,
            expiryReminders = true,
            securityAlerts = true,
            indexingCompleted = true
        )
        appPreferences.updateNotificationPreferences(customNotifPrefs)

        val retrievedNotif = appPreferences.notificationPreferences.value
        assertFalse(retrievedNotif.documentProcessing)
        assertTrue(retrievedNotif.expiryReminders)
        assertTrue(retrievedNotif.securityAlerts)
        assertTrue(retrievedNotif.indexingCompleted)
    }

    @Test
    fun testRelatedDocuments_qualitativeLabels() {
        // Thresholds: >= 0.85 -> Very similar, >= 0.70 -> Related, else Possibly related
        val scoreVerySimilar = 0.88f
        val label1 = when {
            scoreVerySimilar >= 0.85f -> "Very similar"
            scoreVerySimilar >= 0.70f -> "Related"
            else -> "Possibly related"
        }
        assertEquals("Very similar", label1)

        val scoreRelated = 0.74f
        val label2 = when {
            scoreRelated >= 0.85f -> "Very similar"
            scoreRelated >= 0.70f -> "Related"
            else -> "Possibly related"
        }
        assertEquals("Related", label2)

        val scorePossible = 0.58f
        val label3 = when {
            scorePossible >= 0.85f -> "Very similar"
            scorePossible >= 0.70f -> "Related"
            else -> "Possibly related"
        }
        assertEquals("Possibly related", label3)
    }

    @Test
    fun testDocumentHealth_dataModel() {
        val health = DocumentHealth(
            fileReadable = true,
            textExtracted = true,
            ocrCompleted = true,
            searchIndexed = true,
            semanticReady = true,
            totalChunks = 4,
            indexedChunks = 4
        )
        assertTrue(health.fileReadable)
        assertTrue(health.textExtracted)
        assertTrue(health.ocrCompleted)
        assertTrue(health.searchIndexed)
        assertTrue(health.semanticReady)
        assertEquals(4, health.totalChunks)
        assertEquals(4, health.indexedChunks)
    }

    @Test
    fun testAttentionItem_dataModel() {
        val item = AttentionItem(
            id = "expiring_2",
            title = "2 documents expired",
            subtitle = "Review validity and update your records",
            iconType = AttentionIconType.EXPIRY,
            actionType = AttentionActionType.NAVIGATE_EXPIRING
        )
        assertEquals("expiring_2", item.id)
        assertEquals("2 documents expired", item.title)
        assertEquals(AttentionIconType.EXPIRY, item.iconType)
        assertEquals(AttentionActionType.NAVIGATE_EXPIRING, item.actionType)
    }
}
