package com.example.data.update

/**
 * Represents a single asset attached to a GitHub release (e.g., an APK file).
 */
data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val size: Long,
    val contentType: String
)

/**
 * Parsed representation of a GitHub release from the GitHub Releases API.
 */
data class GitHubRelease(
    val tagName: String,
    val name: String?,
    val body: String?,
    val htmlUrl: String,
    val publishedAt: String?,
    val isPrerelease: Boolean,
    val isDraft: Boolean,
    val assets: List<ReleaseAsset>
)

/**
 * Details of an available update compared against the currently installed version.
 */
data class UpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val release: GitHubRelease,
    val apkAsset: ReleaseAsset?
)

/**
 * Explicit state model for update status in the application.
 */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String, val lastCheckedTime: Long) : UpdateState
    data class UpdateAvailable(val info: UpdateInfo) : UpdateState
    data class Error(val message: String) : UpdateState
}
