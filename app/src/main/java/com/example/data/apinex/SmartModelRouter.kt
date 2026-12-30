package com.example.data.apinex

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

/**
 * Ultra-fast (<10ms decision time) adaptive router with circuit-breaker cooldowns,
 * EWMA latency scoring, and task-profile matching.
 */
class SmartModelRouter {
    private val healthMap = ConcurrentHashMap<String, ModelHealthSnapshot>()

    private val _models = MutableStateFlow(ApinexCatalog.defaultModels)
    val models: StateFlow<List<ApinexModelSpec>> = _models.asStateFlow()

    private val _healthSnapshots = MutableStateFlow<Map<String, ModelHealthSnapshot>>(
        ApinexCatalog.defaultModels.associate { it.id to ModelHealthSnapshot(it.id) }
    )
    val healthSnapshots: StateFlow<Map<String, ModelHealthSnapshot>> = _healthSnapshots.asStateFlow()

    private val _lastSwitchBanner = MutableStateFlow<String?>(null)
    val lastSwitchBanner: StateFlow<String?> = _lastSwitchBanner.asStateFlow()

    init {
        ApinexCatalog.defaultModels.forEach {
            healthMap[it.id] = ModelHealthSnapshot(it.id)
        }
    }

    /** True only if at least one active or live-discovered model reports image generation capability. */
    fun hasImageGenerationCapability(): Boolean = _models.value.any { it.supportsImageGen }

    /** True only if at least one active or live-discovered model reports video generation capability. */
    fun hasVideoGenerationCapability(): Boolean = _models.value.any { it.supportsVideoGen }

    fun mergeRemoteModels(remoteList: List<RemoteModelInfo>) {
        if (remoteList.isEmpty()) return
        val existingById = _models.value.associateBy { it.id }.toMutableMap()
        val remoteIds = remoteList.map { it.id }.toSet()

        remoteList.forEach { remote ->
            val caps = (remote.capabilities.orEmpty() + remote.modalities.orEmpty() + listOfNotNull(remote.type))
                .joinToString(" ")
                .lowercase()
            val supportsImgGen = caps.contains("image_gen") || caps.contains("image-generation") ||
                caps.contains("text-to-image") || remote.id.contains("flux", ignoreCase = true) ||
                remote.id.contains("imagen", ignoreCase = true) || remote.id.contains("dall-e", ignoreCase = true)
            val supportsVidGen = caps.contains("video_gen") || caps.contains("video-generation") ||
                caps.contains("text-to-video") || remote.id.contains("sora", ignoreCase = true) ||
                remote.id.contains("veo", ignoreCase = true) || remote.id.contains("kling", ignoreCase = true)
            val supportsVis = caps.contains("vision") || caps.contains("image") ||
                remote.id.contains("vl", ignoreCase = true) ||
                existingById[remote.id]?.supportsVision == true

            val existing = existingById[remote.id]
            if (existing != null) {
                existingById[remote.id] = existing.copy(
                    supportsVision = supportsVis,
                    supportsImageGen = supportsImgGen || existing.supportsImageGen,
                    supportsVideoGen = supportsVidGen || existing.supportsVideoGen,
                    isLiveDiscovered = true
                )
            } else if (remote.id.startsWith("free/")) {
                existingById[remote.id] = ApinexModelSpec(
                    id = remote.id,
                    displayName = remote.name ?: remote.id.removePrefix("free/"),
                    providerTag = remote.owned_by ?: "APinex",
                    description = "Discovered live from APinex gateway.",
                    bestFor = setOf(TaskProfile.GENERAL),
                    speedRank = 75,
                    qualityRank = 82,
                    supportsVision = supportsVis,
                    supportsImageGen = supportsImgGen,
                    supportsVideoGen = supportsVidGen,
                    isLiveDiscovered = true
                )
                healthMap.putIfAbsent(remote.id, ModelHealthSnapshot(remote.id))
            }
        }

        // Preserve user's 12 curated models plus any live-discovered free models
        val merged = existingById.values
            .filter { it.id in ApinexCatalog.defaultModels.map { d -> d.id }.toSet() || it.id in remoteIds }
            .sortedByDescending { it.qualityRank + (if (it.id in remoteIds) 5 else 0) }

        _models.value = merged
        syncHealthFlow()
    }

    fun classifyTask(prompt: String, hasImage: Boolean, hasFile: Boolean): TaskProfile {
        if (hasImage) return TaskProfile.VISION
        if (hasFile) return TaskProfile.FILE_ANALYSIS
        val lower = prompt.lowercase()
        return when {
            lower.containsAny("alarm", "timer", "scroll", "swipe", "open ", "go to", "airplane", "wifi", "bluetooth", "dismiss", "navigate", "route to", "message", "text ", "call ", "crop", "edit my photo", "tap ", "click ") ->
                TaskProfile.FAST_ACTION
            lower.containsAny("code", "debug", "algorithm", "analyze", "compare", "math", "proof", "architecture", "explain deeply", "research") ->
                TaskProfile.DEEP_REASONING
            lower.containsAny("write a", "story", "poem", "caption", "script", "email draft", "creative") ->
                TaskProfile.CREATIVE
            else -> TaskProfile.GENERAL
        }
    }

    fun rankCandidates(
        profile: TaskProfile,
        autoSwitch: Boolean,
        preferredModelId: String,
        requireVision: Boolean
    ): Pair<List<ApinexModelSpec>, Double> {
        val startNanos = System.nanoTime()
        val now = System.currentTimeMillis()
        val all = _models.value
        val filtered = if (requireVision && all.any { it.supportsVision }) {
            all.filter { it.supportsVision }
        } else all

        val result = if (!autoSwitch) {
            val preferred = filtered.find { it.id == preferredModelId }
                ?: all.find { it.id == preferredModelId }
                ?: filtered.first()
            listOf(preferred)
        } else {
            filtered.sortedByDescending { spec ->
                val health = healthMap[spec.id] ?: ModelHealthSnapshot(spec.id)
                val profileBonus = if (profile in spec.bestFor) 35 else 0
                val speedWeight = when (profile) {
                    TaskProfile.FAST_ACTION -> spec.speedRank * 1.15
                    TaskProfile.DEEP_REASONING, TaskProfile.FILE_ANALYSIS -> spec.speedRank * 0.4
                    else -> spec.speedRank * 0.75
                }
                val qualityWeight = when (profile) {
                    TaskProfile.DEEP_REASONING, TaskProfile.FILE_ANALYSIS, TaskProfile.VISION -> spec.qualityRank * 1.25
                    TaskProfile.FAST_ACTION -> spec.qualityRank * 0.65
                    else -> spec.qualityRank * 0.9
                }
                val latencyPenalty = if (health.avgLatencyMs > 0) (health.avgLatencyMs / 180.0).coerceAtMost(45.0) else 0.0
                val cooldownPenalty = if (now < health.cooldownUntilMs) 500.0 else 0.0
                val score = profileBonus + speedWeight + qualityWeight + (health.healthScore * 0.5) - latencyPenalty - cooldownPenalty
                score
            }
        }
        val decisionMs = (System.nanoTime() - startNanos) / 1_000_000.0
        return result to decisionMs
    }

    fun recordSuccess(modelId: String, latencyMs: Long) {
        val prev = healthMap[modelId] ?: ModelHealthSnapshot(modelId)
        val newAvg = if (prev.avgLatencyMs == 0L) latencyMs else ((prev.avgLatencyMs * 7) + (latencyMs * 3)) / 10
        val newScore = (prev.healthScore + 8).coerceAtMost(100)
        healthMap[modelId] = prev.copy(
            avgLatencyMs = newAvg,
            lastLatencyMs = latencyMs,
            successCount = prev.successCount + 1,
            lastError = null,
            cooldownUntilMs = 0L,
            healthScore = newScore
        )
        syncHealthFlow()
    }

    fun recordFailure(modelId: String, error: String, switchedTo: String?) {
        val prev = healthMap[modelId] ?: ModelHealthSnapshot(modelId)
        val cooldownMs = 25_000L // instant circuit-breaker skip for 25s
        val newScore = max(10, prev.healthScore - 28)
        healthMap[modelId] = prev.copy(
            failureCount = prev.failureCount + 1,
            lastError = error.take(120),
            cooldownUntilMs = System.currentTimeMillis() + cooldownMs,
            healthScore = newScore
        )
        if (switchedTo != null) {
            _lastSwitchBanner.value = "Switched ${modelId.removePrefix("free/")} → ${switchedTo.removePrefix("free/")} (failover)"
        }
        syncHealthFlow()
    }

    fun clearBanner() {
        _lastSwitchBanner.value = null
    }

    fun resetHealth() {
        _models.value.forEach {
            healthMap[it.id] = ModelHealthSnapshot(it.id)
        }
        _lastSwitchBanner.value = null
        syncHealthFlow()
    }

    private fun syncHealthFlow() {
        _healthSnapshots.update { healthMap.toMap() }
    }

    private fun String.containsAny(vararg needles: String): Boolean = needles.any { this.contains(it) }
}
