package com.example.data.hf

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Queries the public Hugging Face Hub API (no login or API key required)
 * and streams open-weight model files directly into app-private storage.
 */
class HuggingFaceRepository(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val modelsDir: File
        get() = (context.getExternalFilesDir("models") ?: File(context.filesDir, "models")).apply {
            if (!exists()) mkdirs()
        }

    suspend fun searchModels(
        query: String,
        filter: ModelFormatFilter,
        limit: Int = 20
    ): Result<List<HfModelSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedQuery = URLEncoder.encode(query.trim(), "UTF-8")
            val filterPart = filter.hfFilterTag?.let { "&filter=$it" }.orEmpty()
            val url = "https://huggingface.co/api/models?search=$encodedQuery$filterPart&sort=downloads&direction=-1&limit=$limit"
            val req = Request.Builder().url(url).get().build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Hugging Face search failed (HTTP ${resp.code})")
                }
                val raw = resp.body?.string().orEmpty()
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").ifBlank { continue }
                        val parts = id.split("/")
                        val author = if (parts.size > 1) parts[0] else "community"
                        val name = if (parts.size > 1) parts.drop(1).joinToString("/") else id
                        val tagsArr = obj.optJSONArray("tags") ?: JSONArray()
                        val tags = buildList {
                            for (t in 0 until minOf(tagsArr.length(), 6)) {
                                add(tagsArr.optString(t))
                            }
                        }
                        add(
                            HfModelSummary(
                                id = id,
                                author = author,
                                name = name,
                                downloads = obj.optLong("downloads", 0L),
                                likes = obj.optLong("likes", 0L),
                                pipelineTag = obj.optString("pipeline_tag", "text-generation"),
                                tags = tags
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun listDownloadableFiles(repoId: String): Result<List<HfRepoFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://huggingface.co/api/models/$repoId?blobs=true"
            val req = Request.Builder().url(url).get().build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Could not load repository files (HTTP ${resp.code})")
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                val siblings = root.optJSONArray("siblings") ?: JSONArray()
                val weightExtensions = listOf(".gguf", ".tflite", ".litertlm", ".task", ".onnx", ".safetensors", ".bin")
                buildList {
                    for (i in 0 until siblings.length()) {
                        val s = siblings.optJSONObject(i) ?: continue
                        val rfilename = s.optString("rfilename").ifBlank { continue }
                        val lower = rfilename.lowercase()
                        if (weightExtensions.none { lower.endsWith(it) }) continue
                        val size = s.optLong("size", s.optJSONObject("lfs")?.optLong("size", 0L) ?: 0L)
                        val format = when {
                            lower.endsWith(".gguf") -> "GGUF"
                            lower.endsWith(".tflite") || lower.endsWith(".litertlm") || lower.endsWith(".task") -> "LiteRT"
                            lower.endsWith(".onnx") -> "ONNX"
                            lower.endsWith(".safetensors") -> "SafeTensors"
                            else -> "BIN"
                        }
                        val encodedFile = rfilename.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
                        add(
                            HfRepoFile(
                                fileName = rfilename,
                                sizeBytes = size,
                                format = format,
                                downloadUrl = "https://huggingface.co/$repoId/resolve/main/$encodedFile?download=true"
                            )
                        )
                    }
                }.sortedBy { if (it.sizeBytes > 0) it.sizeBytes else Long.MAX_VALUE }
            }
        }
    }

    suspend fun downloadFile(
        repoId: String,
        fileName: String,
        downloadUrl: String,
        onProgress: suspend (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeName = "${repoId.replace('/', '_')}_${fileName.substringAfterLast('/')}"
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destFile = File(modelsDir, safeName)
        val tmpFile = File(modelsDir, "$safeName.part")

        runCatching {
            val req = Request.Builder().url(downloadUrl).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Download failed (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IOException("Empty download stream")
                val total = body.contentLength().coerceAtLeast(0L)
                var downloaded = 0L
                var lastEmit = 0L

                body.byteStream().use { input ->
                    tmpFile.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 250L) {
                                lastEmit = now
                                onProgress(downloaded, total)
                            }
                        }
                        output.flush()
                    }
                }
                if (destFile.exists()) destFile.delete()
                if (!tmpFile.renameTo(destFile)) {
                    throw IOException("Could not finalize downloaded file")
                }
                onProgress(downloaded, total.coerceAtLeast(downloaded))
                destFile
            }
        }.onFailure {
            tmpFile.delete()
        }
    }

    fun deleteLocalFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching { File(path).delete() }.getOrDefault(false)
    }
}
