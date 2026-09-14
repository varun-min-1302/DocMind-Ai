package com.example.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class RateLimitException(message: String) : IOException(message)

/**
 * Client for the public GitHub Releases API.
 * Uses existing project OkHttpClient. Does not send any user or document data.
 */
open class GitHubReleaseClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val DEFAULT_OWNER = "varun-min-1302"
        const val DEFAULT_REPO = "DocMind-Ai"
    }

    open suspend fun fetchLatestRelease(
        owner: String = DEFAULT_OWNER,
        repo: String = DEFAULT_REPO
    ): Result<GitHubRelease?> = withContext(Dispatchers.IO) {
        val url = "https://api.github.com/repos/$owner/$repo/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github.v3+json")
            .header("User-Agent", "DocMind-AI-Android")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                when (response.code) {
                    200 -> {
                        val bodyString = response.body?.string()
                            ?: return@withContext Result.failure(IOException("Empty response body from GitHub"))
                        val json = JSONObject(bodyString)
                        val release = parseReleaseJson(json)
                        Result.success(release)
                    }
                    404 -> {
                        // No published releases found
                        Result.success(null)
                    }
                    403, 429 -> {
                        val retryAfter = response.header("Retry-After")
                        val msg = if (retryAfter != null) {
                            "GitHub rate limit exceeded. Try again in $retryAfter seconds."
                        } else {
                            "GitHub rate limit exceeded. Please try again later."
                        }
                        Result.failure(RateLimitException(msg))
                    }
                    else -> {
                        Result.failure(IOException("GitHub release check failed with HTTP ${response.code}"))
                    }
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun parseReleaseJson(json: JSONObject): GitHubRelease {
        val tagName = json.optString("tag_name", "")
        val name = json.optString("name").takeIf { it.isNotBlank() }
        val body = json.optString("body").takeIf { it.isNotBlank() }
        val htmlUrl = json.optString("html_url", "")
        val publishedAt = json.optString("published_at").takeIf { it.isNotBlank() }
        val isPrerelease = json.optBoolean("prerelease", false)
        val isDraft = json.optBoolean("draft", false)

        val assetsJson: JSONArray? = json.optJSONArray("assets")
        val assets = mutableListOf<ReleaseAsset>()
        if (assetsJson != null) {
            for (i in 0 until assetsJson.length()) {
                val assetObj = assetsJson.optJSONObject(i) ?: continue
                val assetName = assetObj.optString("name", "")
                val downloadUrl = assetObj.optString("browser_download_url", "")
                val size = assetObj.optLong("size", 0L)
                val contentType = assetObj.optString("content_type", "")
                if (assetName.isNotBlank() && downloadUrl.isNotBlank()) {
                    assets.add(
                        ReleaseAsset(
                            name = assetName,
                            downloadUrl = downloadUrl,
                            size = size,
                            contentType = contentType
                        )
                    )
                }
            }
        }

        return GitHubRelease(
            tagName = tagName,
            name = name,
            body = body,
            htmlUrl = htmlUrl,
            publishedAt = publishedAt,
            isPrerelease = isPrerelease,
            isDraft = isDraft,
            assets = assets
        )
    }
}
