package com.example.data.update

import com.example.BuildConfig
import com.example.data.preferences.AppPreferences
import java.net.URI

/**
 * Repository responsible for checking GitHub releases, throttling requests,
 * evaluating semantic versions, and ensuring download safety.
 */
class UpdateRepository(
    private val client: GitHubReleaseClient = GitHubReleaseClient(),
    private val preferences: AppPreferences,
    private val currentVersion: String = BuildConfig.VERSION_NAME
) {
    companion object {
        const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L // 24 hours
        const val EXPECTED_OWNER = "varun-min-1302"
        const val EXPECTED_REPO = "DocMind-Ai"
    }

    suspend fun checkForUpdates(isManual: Boolean = false): UpdateState {
        val now = System.currentTimeMillis()
        val lastCheck = preferences.getLastUpdateCheckTimestamp()

        if (!isManual && (now - lastCheck < CHECK_INTERVAL_MS) && lastCheck > 0L) {
            // Throttled: 24h interval has not elapsed yet
            return UpdateState.UpToDate(currentVersion, lastCheck)
        }

        val result = client.fetchLatestRelease(EXPECTED_OWNER, EXPECTED_REPO)
        val release = result.getOrElse { error ->
            val userMsg = when (error) {
                is RateLimitException -> error.message ?: "GitHub rate limit reached. Try again later."
                else -> "Couldn't check for updates. Check your connection and try again."
            }
            return UpdateState.Error(userMsg)
        }

        preferences.setLastUpdateCheckTimestamp(now)

        if (release == null || release.isDraft || release.isPrerelease) {
            return UpdateState.UpToDate(currentVersion, now)
        }

        val isNewer = SemVer.isNewer(candidate = release.tagName, current = currentVersion)
        if (!isNewer) {
            return UpdateState.UpToDate(currentVersion, now)
        }

        // Find best APK asset
        val apkAsset = selectApkAsset(release.assets)
        val validatedApk = if (apkAsset != null && isTrustedGitHubDownloadUrl(apkAsset.downloadUrl)) {
            apkAsset
        } else {
            null
        }

        return UpdateState.UpdateAvailable(
            UpdateInfo(
                currentVersion = currentVersion,
                latestVersion = release.tagName.removePrefix("v").removePrefix("V"),
                release = release,
                apkAsset = validatedApk
            )
        )
    }

    internal fun selectApkAsset(assets: List<ReleaseAsset>): ReleaseAsset? {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        return apkAssets.firstOrNull { it.name.startsWith("DocMind", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
    }

    internal fun isTrustedGitHubDownloadUrl(url: String): Boolean {
        return try {
            val uri = URI.create(url)
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https") return false

            val host = uri.host?.lowercase() ?: return false
            val isGitHubHost = host == "github.com" ||
                    host.endsWith(".github.com") ||
                    host == "objects.githubusercontent.com"
            val path = uri.path ?: ""
            // Must target the official repository
            val hasExpectedRepo = path.contains("$EXPECTED_OWNER/$EXPECTED_REPO", ignoreCase = true) ||
                    host == "objects.githubusercontent.com" // GitHub CDN uses signed object hashes
            isGitHubHost && (hasExpectedRepo || host == "objects.githubusercontent.com")
        } catch (_: Exception) {
            false
        }
    }
}
