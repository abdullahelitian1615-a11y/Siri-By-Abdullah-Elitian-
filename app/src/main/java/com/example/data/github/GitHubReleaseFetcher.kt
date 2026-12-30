package com.example.data.github

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class GitHubApkRelease(
    val repo: String,
    val tagName: String,
    val assetName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val releasePageUrl: String
)

/**
 * Fetches the latest pre-built APK asset directly from a public GitHub Release
 * (no login, sign-up, or OAuth token required).
 */
object GitHubReleaseFetcher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLatestApk(repoInput: String): Result<GitHubApkRelease> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = repoInput.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trimEnd('/')
                .removeSuffix(".git")
            val parts = cleaned.split("/")
            if (parts.size < 2 || parts[0].isBlank() || parts[1].isBlank()) {
                throw IOException("Enter repo as owner/repository (for example: myname/emini-app).")
            }
            val ownerRepo = "${parts[0]}/${parts[1]}"
            val req = Request.Builder()
                .url("https://api.github.com/repos/$ownerRepo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    throw IOException("No published release found for $ownerRepo yet. Push to GitHub to trigger the APK build workflow.")
                }
                if (!resp.isSuccessful) {
                    throw IOException("GitHub API error (HTTP ${resp.code}). Make sure the repository is public.")
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                val tag = root.optString("tag_name", "latest")
                val pageUrl = root.optString("html_url", "https://github.com/$ownerRepo/releases")
                val assets = root.optJSONArray("assets") ?: JSONArray()
                var bestApk: GitHubApkRelease? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                        bestApk = GitHubApkRelease(
                            repo = ownerRepo,
                            tagName = tag,
                            assetName = name,
                            downloadUrl = url,
                            sizeBytes = asset.optLong("size", 0L),
                            releasePageUrl = pageUrl
                        )
                        break
                    }
                }
                bestApk ?: throw IOException("Latest release ($tag) has no .apk asset attached yet.")
            }
        }
    }
}
