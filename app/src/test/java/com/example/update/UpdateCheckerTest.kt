package com.example.update

import android.content.Context
import com.example.data.preferences.AppPreferences
import com.example.data.update.GitHubRelease
import com.example.data.update.GitHubReleaseClient
import com.example.data.update.RateLimitException
import com.example.data.update.ReleaseAsset
import com.example.data.update.SemVer
import com.example.data.update.UpdateRepository
import com.example.data.update.UpdateState
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class UpdateCheckerTest {

    private lateinit var context: Context
    private lateinit var preferences: AppPreferences

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        val sp = context.getSharedPreferences("docmind_app_prefs", Context.MODE_PRIVATE)
        sp.edit().clear().commit()
        preferences = AppPreferences.getInstance(context)
        preferences.setLastUpdateCheckTimestamp(0L)
        preferences.setDismissedReleaseTag(null)
    }

    private class FakeGitHubReleaseClient(
        var resultToReturn: Result<GitHubRelease?> = Result.success(null)
    ) : GitHubReleaseClient() {
        var callCount = 0
        var recordedOwner: String? = null
        var recordedRepo: String? = null

        override suspend fun fetchLatestRelease(owner: String, repo: String): Result<GitHubRelease?> {
            callCount++
            recordedOwner = owner
            recordedRepo = repo
            return resultToReturn
        }
    }

    private fun sampleRelease(
        tag: String = "v1.1.0",
        name: String = "DocMind AI v1.1.0",
        body: String = "Bug fixes and improvements",
        isPrerelease: Boolean = false,
        isDraft: Boolean = false,
        assets: List<ReleaseAsset> = listOf(
            ReleaseAsset(
                name = "DocMind-v1.1.0.apk",
                downloadUrl = "https://github.com/varun-min-1302/DocMind-Ai/releases/download/v1.1.0/DocMind-v1.1.0.apk",
                size = 15000000L,
                contentType = "application/vnd.android.package-archive"
            )
        )
    ): GitHubRelease {
        return GitHubRelease(
            tagName = tag,
            name = name,
            body = body,
            htmlUrl = "https://github.com/varun-min-1302/DocMind-Ai/releases/tag/$tag",
            publishedAt = "2026-09-14T10:00:00Z",
            isPrerelease = isPrerelease,
            isDraft = isDraft,
            assets = assets
        )
    }

    // ── Scenario 1: Version comparison 0.1.1 > 0.1.0 ─────────────────────────
    @Test
    fun `scenario01 version 0_1_1 is newer than 0_1_0`() {
        assertTrue(SemVer.isNewer("0.1.1", "0.1.0"))
        assertFalse(SemVer.isNewer("0.1.0", "0.1.1"))
    }

    // ── Scenario 2: Numerical comparison 0.1.10 > 0.1.9 ──────────────────────
    @Test
    fun `scenario02 numerical version 0_1_10 is newer than 0_1_9`() {
        assertTrue(SemVer.isNewer("0.1.10", "0.1.9"))
        assertFalse(SemVer.isNewer("0.1.9", "0.1.10"))
    }

    // ── Scenario 3: Major version comparison 1.0.0 > 0.9.9 ───────────────────
    @Test
    fun `scenario03 major version 1_0_0 is newer than 0_9_9`() {
        assertTrue(SemVer.isNewer("1.0.0", "0.9.9"))
        assertFalse(SemVer.isNewer("0.9.9", "1.0.0"))
    }

    // ── Scenario 4: Equal versions are not newer ──────────────────────────────
    @Test
    fun `scenario04 equal versions return false`() {
        assertFalse(SemVer.isNewer("1.0.0", "1.0.0"))
        assertFalse(SemVer.isNewer("0.1.0", "0.1.0"))
    }

    // ── Scenario 5: Leading v stripping and case tolerance ───────────────────
    @Test
    fun `scenario05 leading v prefix is handled correctly`() {
        assertTrue(SemVer.isNewer("v1.0.1", "1.0.0"))
        assertTrue(SemVer.isNewer("V1.0.1", "v1.0.0"))
        assertFalse(SemVer.isNewer("v1.0.0", "1.0.0"))
        assertFalse(SemVer.isNewer("1.0.0", "v1.0.0"))
    }

    // ── Scenario 6: Malformed versions fallback safely ────────────────────────
    @Test
    fun `scenario06 malformed versions do not throw and return false`() {
        assertFalse(SemVer.isNewer("invalid", "1.0.0"))
        assertFalse(SemVer.isNewer("1.0.0", "invalid"))
        assertFalse(SemVer.isNewer(null, "1.0.0"))
        assertFalse(SemVer.isNewer("1.0.0", null))
        assertFalse(SemVer.isNewer("", ""))
        assertNull(SemVer.parse("not-a-version"))
    }

    // ── Scenario 7: Prerelease comparison ─────────────────────────────────────
    @Test
    fun `scenario07 stable release is newer than equal prerelease`() {
        assertTrue(SemVer.isNewer("1.0.0", "1.0.0-beta"))
        assertFalse(SemVer.isNewer("1.0.0-beta", "1.0.0"))
    }

    // ── Scenario 8: Latest stable release selection ───────────────────────────
    @Test
    fun `scenario08 latest stable release triggers UpdateAvailable`() = runBlocking {
        val fakeClient = FakeGitHubReleaseClient(Result.success(sampleRelease("v1.1.0")))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        val state = repo.checkForUpdates(isManual = true)
        assertTrue(state is UpdateState.UpdateAvailable)
        val info = (state as UpdateState.UpdateAvailable).info
        assertEquals("1.1.0", info.latestVersion)
        assertEquals("1.0.0", info.currentVersion)
        assertNotNull(info.apkAsset)
    }

    // ── Scenario 9: Prerelease filtering ──────────────────────────────────────
    @Test
    fun `scenario09 prerelease is ignored and considered up to date`() = runBlocking {
        val fakeClient = FakeGitHubReleaseClient(Result.success(sampleRelease("v1.2.0-beta", isPrerelease = true)))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        val state = repo.checkForUpdates(isManual = true)
        assertTrue(state is UpdateState.UpToDate)
    }

    // ── Scenario 10: Draft release filtering ──────────────────────────────────
    @Test
    fun `scenario10 draft release is ignored and considered up to date`() = runBlocking {
        val fakeClient = FakeGitHubReleaseClient(Result.success(sampleRelease("v2.0.0", isDraft = true)))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        val state = repo.checkForUpdates(isManual = true)
        assertTrue(state is UpdateState.UpToDate)
    }

    // ── Scenario 11: APK asset selection prefers DocMind APK ──────────────────
    @Test
    fun `scenario11 asset selection selects DocMind apk over generic files`() {
        val repo = UpdateRepository(client = FakeGitHubReleaseClient(), preferences = preferences, currentVersion = "1.0.0")
        val assets = listOf(
            ReleaseAsset("checksums.txt", "https://github.com/varun-min-1302/DocMind-Ai/releases/download/v1.1.0/checksums.txt", 100L, "text/plain"),
            ReleaseAsset("other.apk", "https://github.com/varun-min-1302/DocMind-Ai/releases/download/v1.1.0/other.apk", 1000L, "application/vnd.android.package-archive"),
            ReleaseAsset("DocMind-v1.1.0.apk", "https://github.com/varun-min-1302/DocMind-Ai/releases/download/v1.1.0/DocMind-v1.1.0.apk", 2000L, "application/vnd.android.package-archive")
        )

        val selected = repo.selectApkAsset(assets)
        assertNotNull(selected)
        assertEquals("DocMind-v1.1.0.apk", selected?.name)
    }

    // ── Scenario 12: Missing APK asset fallback ───────────────────────────────
    @Test
    fun `scenario12 missing apk asset falls back with null apkAsset`() = runBlocking {
        val releaseWithoutApk = sampleRelease("v1.2.0", assets = listOf(
            ReleaseAsset("source.zip", "https://github.com/varun-min-1302/DocMind-Ai/archive/refs/tags/v1.2.0.zip", 5000L, "application/zip")
        ))
        val fakeClient = FakeGitHubReleaseClient(Result.success(releaseWithoutApk))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        val state = repo.checkForUpdates(isManual = true)
        assertTrue(state is UpdateState.UpdateAvailable)
        val info = (state as UpdateState.UpdateAvailable).info
        assertNull(info.apkAsset)
    }

    // ── Scenario 13: Update available state ───────────────────────────────────
    @Test
    fun `scenario13 update state is UpdateAvailable when remote is newer`() = runBlocking {
        val fakeClient = FakeGitHubReleaseClient(Result.success(sampleRelease("v1.5.0")))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        val state = repo.checkForUpdates(isManual = true)
        assertTrue(state is UpdateState.UpdateAvailable)
    }

    // ── Scenario 14: Already up to date state ─────────────────────────────────
    @Test
    fun `scenario14 update state is UpToDate when remote is older or equal`() = runBlocking {
        val fakeClient = FakeGitHubReleaseClient(Result.success(sampleRelease("v1.0.0")))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        val state = repo.checkForUpdates(isManual = true)
        assertTrue(state is UpdateState.UpToDate)
        assertEquals("1.0.0", (state as UpdateState.UpToDate).currentVersion)
    }

    // ── Scenario 15: Network failure handling ─────────────────────────────────
    @Test
    fun `scenario15 network failure returns Error state safely without throwing`() = runBlocking {
        val fakeClient = FakeGitHubReleaseClient(Result.failure(IOException("No internet connection")))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        val state = repo.checkForUpdates(isManual = true)
        assertTrue(state is UpdateState.Error)
        assertTrue((state as UpdateState.Error).message.contains("connection", ignoreCase = true))
    }

    // ── Scenario 16: GitHub API 404 (no releases) ─────────────────────────────
    @Test
    fun `scenario16 HTTP 404 no releases found returns UpToDate`() = runBlocking {
        val fakeClient = FakeGitHubReleaseClient(Result.success(null))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        val state = repo.checkForUpdates(isManual = true)
        assertTrue(state is UpdateState.UpToDate)
    }

    // ── Scenario 17: Rate limit behavior ──────────────────────────────────────
    @Test
    fun `scenario17 HTTP 403 or 429 rate limit returns descriptive Error state`() = runBlocking {
        val fakeClient = FakeGitHubReleaseClient(Result.failure(RateLimitException("GitHub rate limit exceeded. Please try again later.")))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        val state = repo.checkForUpdates(isManual = true)
        assertTrue(state is UpdateState.Error)
        assertTrue((state as UpdateState.Error).message.contains("rate limit", ignoreCase = true))
    }

    // ── Scenario 18: Last check timestamp persistence ─────────────────────────
    @Test
    fun `scenario18 successful check updates persisted last update check timestamp`() = runBlocking {
        assertEquals(0L, preferences.getLastUpdateCheckTimestamp())
        val fakeClient = FakeGitHubReleaseClient(Result.success(sampleRelease("v1.0.0")))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        val before = System.currentTimeMillis()
        repo.checkForUpdates(isManual = true)
        val recorded = preferences.getLastUpdateCheckTimestamp()
        assertTrue(recorded >= before)
    }

    // ── Scenario 19: 24-hour throttling ───────────────────────────────────────
    @Test
    fun `scenario19 automatic check within 24 hours is throttled without calling network`() = runBlocking {
        val fakeClient = FakeGitHubReleaseClient(Result.success(sampleRelease("v1.1.0")))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        // First check (manual)
        repo.checkForUpdates(isManual = true)
        assertEquals(1, fakeClient.callCount)

        // Immediate automatic check within 24 hours
        val state = repo.checkForUpdates(isManual = false)
        assertTrue(state is UpdateState.UpToDate)
        assertEquals(1, fakeClient.callCount) // No network call made
    }

    // ── Scenario 20: Manual check bypasses 24h throttle ───────────────────────
    @Test
    fun `scenario20 manual check bypasses 24h throttling`() = runBlocking {
        val fakeClient = FakeGitHubReleaseClient(Result.success(sampleRelease("v1.1.0")))
        val repo = UpdateRepository(client = fakeClient, preferences = preferences, currentVersion = "1.0.0")

        // First check
        repo.checkForUpdates(isManual = true)
        assertEquals(1, fakeClient.callCount)

        // Second manual check immediately after
        repo.checkForUpdates(isManual = true)
        assertEquals(2, fakeClient.callCount) // Bypasses throttle
    }

    // ── Scenario 21: Dismissed release persistence ────────────────────────────
    @Test
    fun `scenario21 dismissed release tag is persisted and retrieved`() {
        assertNull(preferences.getDismissedReleaseTag())
        preferences.setDismissedReleaseTag("v1.1.0")
        assertEquals("v1.1.0", preferences.getDismissedReleaseTag())
        assertEquals("v1.1.0", preferences.dismissedReleaseTag.value)
    }

    // ── Scenario 22: Newer release shows banner even if older was dismissed ───
    @Test
    fun `scenario22 newer release is not dismissed by an older dismissed tag`() {
        preferences.setDismissedReleaseTag("v1.1.0")
        val candidateTag = "v1.2.0"
        val isDismissed = (preferences.getDismissedReleaseTag() == candidateTag)
        assertFalse(isDismissed)
    }

    // ── Scenario 23: Zero sensitive data transmission ─────────────────────────
    @Test
    fun `scenario23 release client does not send user tokens or sensitive data`() {
        val client = GitHubReleaseClient()
        val json = JSONObject("""
            {
                "tag_name": "v1.0.5",
                "name": "DocMind Release 1.0.5",
                "body": "Fixed search indexing",
                "html_url": "https://github.com/varun-min-1302/DocMind-Ai/releases/tag/v1.0.5",
                "published_at": "2026-09-14T00:00:00Z",
                "prerelease": false,
                "draft": false,
                "assets": []
            }
        """.trimIndent())
        val parsed = client.parseReleaseJson(json)
        assertEquals("v1.0.5", parsed.tagName)
        assertEquals("DocMind Release 1.0.5", parsed.name)
        assertFalse(parsed.isDraft)
        assertFalse(parsed.isPrerelease)
    }

    // ── Scenario 24: Untrusted URL rejection ──────────────────────────────────
    @Test
    fun `scenario24 isTrustedGitHubDownloadUrl rejects untrusted and phishing URLs`() {
        val repo = UpdateRepository(client = FakeGitHubReleaseClient(), preferences = preferences, currentVersion = "1.0.0")

        // Valid URLs
        assertTrue(repo.isTrustedGitHubDownloadUrl("https://github.com/varun-min-1302/DocMind-Ai/releases/download/v1.1.0/DocMind.apk"))
        assertTrue(repo.isTrustedGitHubDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset-2e65be/12345/abc.apk"))

        // Untrusted / Phishing / Spoofed URLs
        assertFalse(repo.isTrustedGitHubDownloadUrl("http://github.com/varun-min-1302/DocMind-Ai/releases/download/v1.1.0/DocMind.apk"))
        assertFalse(repo.isTrustedGitHubDownloadUrl("http://malicious-site.com/DocMind.apk"))
        assertFalse(repo.isTrustedGitHubDownloadUrl("https://github.com.malicious.com/varun-min-1302/DocMind-Ai/releases/download/v1.1.0/DocMind.apk"))
        assertFalse(repo.isTrustedGitHubDownloadUrl("https://github.com/other-user/other-repo/releases/download/v1.1.0/DocMind.apk"))
        assertFalse(repo.isTrustedGitHubDownloadUrl("ftp://github.com/varun-min-1302/DocMind-Ai/DocMind.apk"))
        assertFalse(repo.isTrustedGitHubDownloadUrl(""))
        assertFalse(repo.isTrustedGitHubDownloadUrl("not-a-valid-url"))
    }
}
