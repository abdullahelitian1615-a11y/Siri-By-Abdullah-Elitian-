package com.example.data.apinex

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class MissingApinexKeyException : IOException(
    "APINEX_API_KEY is not configured. Add it in the AI Studio Secrets panel."
)

class ApinexRepository(
    val router: SmartModelRouter
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildClient(timeoutMs: Int): OkHttpClient {
        val safeTimeout = timeoutMs.coerceIn(1500, 30000).toLong()
        return OkHttpClient.Builder()
            .connectTimeout(safeTimeout.coerceAtMost(5000L), TimeUnit.MILLISECONDS)
            .readTimeout(safeTimeout, TimeUnit.MILLISECONDS)
            .writeTimeout(safeTimeout, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    fun isApiKeyConfigured(): Boolean {
        val key = runCatching { BuildConfig.APINEX_API_KEY }.getOrDefault("")
        return key.isNotBlank() && !key.startsWith("MY_")
    }

    private fun requireApiKey(): String {
        val key = runCatching { BuildConfig.APINEX_API_KEY }.getOrDefault("").trim()
        if (key.isBlank() || key.startsWith("MY_")) {
            throw MissingApinexKeyException()
        }
        return key
    }

    suspend fun syncLiveModels(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val client = buildClient(8000)
            val requestBuilder = Request.Builder()
                .url("${ApinexCatalog.BASE_URL}models")
                .get()
            if (isApiKeyConfigured()) {
                requestBuilder.header("Authorization", "Bearer ${requireApiKey()}")
            }
            val response = client.newCall(requestBuilder.build()).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Model sync failed (HTTP ${resp.code})")
                }
                val body = resp.body?.string().orEmpty()
                val parsed = moshi.adapter(ModelsListResponse::class.java).fromJson(body)
                val list = parsed?.data.orEmpty()
                router.mergeRemoteModels(list)
                list.size
            }
        }
    }

    suspend fun webSearch(query: String, maxResults: Int = 5): Result<List<WebSearchResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = requireApiKey()
            val client = buildClient(8000)
            val payload = JSONObject()
                .put("query", query)
                .put("max_results", maxResults)
                .toString()
            val request = Request.Builder()
                .url("${ApinexCatalog.BASE_URL}tools/web/search")
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Web search failed (HTTP ${resp.code})")
                }
                val raw = resp.body?.string().orEmpty()
                val root = JSONObject(raw)
                val arr = root.optJSONArray("results")
                    ?: root.optJSONArray("data")
                    ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val title = obj.optString("title", "Result ${i + 1}")
                        val url = obj.optString("url", obj.optString("link", ""))
                        val snippet = obj.optString("snippet", obj.optString("content", ""))
                        if (url.isNotBlank() || snippet.isNotBlank()) {
                            add(WebSearchResult(title, url, snippet))
                        }
                    }
                }
            }
        }
    }

    suspend fun sendCommand(
        userPrompt: String,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        attachment: AttachmentPayload?,
        autoSwitch: Boolean,
        preferredModelId: String,
        failoverTimeoutMs: Int,
        enableWebSearch: Boolean
    ): Result<RoutedAiResult> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = requireApiKey()
            val profile = router.classifyTask(
                prompt = userPrompt,
                hasImage = attachment?.imageDataUrl != null,
                hasFile = attachment != null && attachment.imageDataUrl == null
            )

            // Optional real APinex web search enrichment when user asks for web/current info
            val shouldSearch = enableWebSearch && (
                userPrompt.contains("search", ignoreCase = true) ||
                    userPrompt.contains("latest", ignoreCase = true) ||
                    userPrompt.contains("weather", ignoreCase = true) ||
                    userPrompt.contains("news", ignoreCase = true) ||
                    userPrompt.contains("download link", ignoreCase = true)
                )
            val webResults = if (shouldSearch) {
                webSearch(userPrompt, maxResults = 4).getOrDefault(emptyList())
            } else emptyList()

            val webContext = if (webResults.isNotEmpty()) {
                buildString {
                    appendLine("\n[LIVE WEB SEARCH RESULTS]:")
                    webResults.forEachIndexed { idx, r ->
                        appendLine("${idx + 1}. ${r.title} (${r.url}): ${r.snippet}")
                    }
                }
            } else ""

            val (candidates, decisionMs) = router.rankCandidates(
                profile = profile,
                autoSwitch = autoSwitch,
                preferredModelId = preferredModelId,
                requireVision = attachment?.imageDataUrl != null
            )

            val client = buildClient(failoverTimeoutMs)
            var lastError: Throwable? = null
            var firstFailedModel: String? = null
            var failovers = 0

            val maxAttempts = if (autoSwitch) candidates.size.coerceAtMost(5) else 1
            for (index in 0 until maxAttempts) {
                val spec = candidates[index]
                val nextModel = candidates.getOrNull(index + 1)?.id
                val startMs = System.currentTimeMillis()
                try {
                    val bodyJson = buildChatPayload(
                        modelId = spec.id,
                        systemPrompt = systemPrompt + webContext,
                        history = history,
                        userPrompt = userPrompt,
                        attachment = attachment,
                        includeVision = spec.supportsVision && attachment?.imageDataUrl != null
                    )
                    val request = Request.Builder()
                        .url("${ApinexCatalog.BASE_URL}chat/completions")
                        .header("Authorization", "Bearer $apiKey")
                        .header("Content-Type", "application/json")
                        .post(bodyJson.toRequestBody(jsonMediaType))
                        .build()

                    val responseText = client.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            val errBody = resp.body?.string().orEmpty().take(180)
                            throw IOException("HTTP ${resp.code}: $errBody")
                        }
                        val raw = resp.body?.string().orEmpty()
                        val parsed = moshi.adapter(ChatCompletionResponse::class.java).fromJson(raw)
                        parsed?.choices?.firstOrNull()?.message?.content?.trim()
                            ?: throw IOException("Empty response from ${spec.id}")
                    }

                    val elapsed = System.currentTimeMillis() - startMs
                    router.recordSuccess(spec.id, elapsed)
                    return@runCatching RoutedAiResult(
                        text = responseText,
                        modelUsed = spec.id,
                        switchedFromModel = firstFailedModel,
                        failoverCount = failovers,
                        latencyMs = elapsed,
                        switchDecisionMs = decisionMs,
                        webResults = webResults
                    )
                } catch (e: Throwable) {
                    lastError = e
                    if (firstFailedModel == null) firstFailedModel = spec.id
                    failovers++
                    router.recordFailure(spec.id, e.message ?: "Request failed", nextModel)
                }
            }
            throw lastError ?: IOException("All APinex models failed to respond.")
        }
    }

    private fun buildChatPayload(
        modelId: String,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userPrompt: String,
        attachment: AttachmentPayload?,
        includeVision: Boolean
    ): String {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))

        history.takeLast(8).forEach { (role, text) ->
            messages.put(JSONObject().put("role", role).put("content", text))
        }

        val enrichedPrompt = buildString {
            append(userPrompt)
            if (attachment != null && attachment.imageDataUrl == null) {
                append("\n\n[ATTACHED FILE: ${attachment.displayName} (${attachment.mimeType}, ${attachment.sizeBytes} bytes)]")
                if (!attachment.extractedText.isNullOrBlank()) {
                    append("\n").append(attachment.extractedText.take(6000))
                }
            }
        }

        if (includeVision && attachment?.imageDataUrl != null) {
            val contentArray = JSONArray()
            contentArray.put(JSONObject().put("type", "text").put("text", enrichedPrompt))
            contentArray.put(
                JSONObject()
                    .put("type", "image_url")
                    .put("image_url", JSONObject().put("url", attachment.imageDataUrl))
            )
            messages.put(JSONObject().put("role", "user").put("content", contentArray))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", enrichedPrompt))
        }

        return JSONObject()
            .put("model", modelId)
            .put("messages", messages)
            .put("temperature", 0.35)
            .put("max_tokens", 1200)
            .toString()
    }
}
