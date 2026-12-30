package com.example.data.apinex

import com.squareup.moshi.Json

enum class TaskProfile(val label: String) {
    FAST_ACTION("Voice & Actions"),
    DEEP_REASONING("Deep Reasoning"),
    FILE_ANALYSIS("Files & Long Context"),
    VISION("Vision & Photo"),
    CREATIVE("Creative Writing"),
    GENERAL("General Chat")
}

data class ApinexModelSpec(
    val id: String,
    val displayName: String,
    val providerTag: String,
    val description: String,
    val bestFor: Set<TaskProfile>,
    val speedRank: Int, // higher = faster
    val qualityRank: Int, // higher = smarter
    val supportsVision: Boolean = false,
    val supportsTools: Boolean = true,
    val supportsFiles: Boolean = true,
    val supportsImageGen: Boolean = false,
    val supportsVideoGen: Boolean = false,
    val isLiveDiscovered: Boolean = false
)

data class ModelHealthSnapshot(
    val modelId: String,
    val avgLatencyMs: Long = 0L,
    val lastLatencyMs: Long? = null,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val lastError: String? = null,
    val cooldownUntilMs: Long = 0L,
    val healthScore: Int = 100
) {
    val isCoolingDown: Boolean
        get() = System.currentTimeMillis() < cooldownUntilMs
}

data class ChatCompletionRequest(
    val model: String,
    val messages: List<WireMessage>,
    val temperature: Double = 0.4,
    @Json(name = "max_tokens") val maxTokens: Int = 1200
)

data class WireMessage(
    val role: String,
    val content: Any // String or List<Map<String, Any>> for vision multimodal messages
)

data class ChatCompletionResponse(
    val id: String? = null,
    val model: String? = null,
    val choices: List<ChatChoice>? = null
)

data class ChatChoice(
    val index: Int = 0,
    val message: ChatChoiceMessage? = null
)

data class ChatChoiceMessage(
    val role: String? = null,
    val content: String? = null
)

data class ModelsListResponse(
    val data: List<RemoteModelInfo>? = null
)

data class RemoteModelInfo(
    val id: String,
    val name: String? = null,
    val owned_by: String? = null,
    val capabilities: List<String>? = null,
    val modalities: List<String>? = null,
    val type: String? = null
)

data class WebSearchRequest(
    val query: String,
    @Json(name = "max_results") val maxResults: Int = 5
)

data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String
)

data class RoutedAiResult(
    val text: String,
    val modelUsed: String,
    val switchedFromModel: String?,
    val failoverCount: Int,
    val latencyMs: Long,
    val switchDecisionMs: Double,
    val webResults: List<WebSearchResult> = emptyList()
)

data class AttachmentPayload(
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val extractedText: String? = null,
    val imageDataUrl: String? = null
)

object ApinexCatalog {
    const val BASE_URL = "https://api.apinex.bond/v1/"

    val defaultModels: List<ApinexModelSpec> = listOf(
        ApinexModelSpec(
            id = "free/glm-5.3-flash",
            displayName = "GLM 5.3 Flash",
            providerTag = "Zhipu",
            description = "Ultra-low latency voice & action JSON router.",
            bestFor = setOf(TaskProfile.FAST_ACTION, TaskProfile.GENERAL),
            speedRank = 100,
            qualityRank = 82
        ),
        ApinexModelSpec(
            id = "free/deepseek-v4.1-flash",
            displayName = "DeepSeek V4.1 Flash",
            providerTag = "DeepSeek",
            description = "Fast structured reasoning and command parsing.",
            bestFor = setOf(TaskProfile.FAST_ACTION, TaskProfile.DEEP_REASONING),
            speedRank = 96,
            qualityRank = 89
        ),
        ApinexModelSpec(
            id = "free/glm-5.3-flashx",
            displayName = "GLM 5.3 FlashX",
            providerTag = "Zhipu",
            description = "Turbo flash endpoint for instant replies.",
            bestFor = setOf(TaskProfile.FAST_ACTION, TaskProfile.GENERAL),
            speedRank = 98,
            qualityRank = 80
        ),
        ApinexModelSpec(
            id = "free/minimax-m3.1-flash",
            displayName = "MiniMax M3.1 Flash",
            providerTag = "MiniMax",
            description = "Natural conversational tone with quick startup.",
            bestFor = setOf(TaskProfile.FAST_ACTION, TaskProfile.CREATIVE, TaskProfile.GENERAL),
            speedRank = 93,
            qualityRank = 84
        ),
        ApinexModelSpec(
            id = "free/deepseek-v4-flash-0731",
            displayName = "DeepSeek V4 Flash",
            providerTag = "DeepSeek",
            description = "Reliable fast fallback for automation chains.",
            bestFor = setOf(TaskProfile.FAST_ACTION, TaskProfile.DEEP_REASONING),
            speedRank = 91,
            qualityRank = 86
        ),
        ApinexModelSpec(
            id = "free/qwen4-35B-A3B",
            displayName = "Qwen 4 35B-A3B",
            providerTag = "Qwen",
            description = "Balanced MoE powerhouse for daily assistance.",
            bestFor = setOf(TaskProfile.GENERAL, TaskProfile.FAST_ACTION, TaskProfile.FILE_ANALYSIS),
            speedRank = 88,
            qualityRank = 90
        ),
        ApinexModelSpec(
            id = "free/gpt-6-luna",
            displayName = "GPT-6 Luna",
            providerTag = "OpenAI",
            description = "Strong generalist for multi-step task plans.",
            bestFor = setOf(TaskProfile.GENERAL, TaskProfile.FAST_ACTION, TaskProfile.CREATIVE),
            speedRank = 85,
            qualityRank = 94,
            supportsVision = true
        ),
        ApinexModelSpec(
            id = "free/kimi-k3",
            displayName = "Kimi K3",
            providerTag = "Moonshot",
            description = "Long-context specialist for documents and files.",
            bestFor = setOf(TaskProfile.FILE_ANALYSIS, TaskProfile.DEEP_REASONING),
            speedRank = 76,
            qualityRank = 92
        ),
        ApinexModelSpec(
            id = "free/glm-5.3",
            displayName = "GLM 5.3",
            providerTag = "Zhipu",
            description = "High-accuracy planning and multi-app workflows.",
            bestFor = setOf(TaskProfile.DEEP_REASONING, TaskProfile.FILE_ANALYSIS),
            speedRank = 74,
            qualityRank = 91
        ),
        ApinexModelSpec(
            id = "free/muse-spark-1.3",
            displayName = "Muse Spark 1.3",
            providerTag = "Muse",
            description = "Creative synthesis, writing, and photo guidance.",
            bestFor = setOf(TaskProfile.CREATIVE, TaskProfile.VISION, TaskProfile.GENERAL),
            speedRank = 80,
            qualityRank = 88,
            supportsVision = true
        ),
        ApinexModelSpec(
            id = "free/deepseek-v4-pro-0813",
            displayName = "DeepSeek V4 Pro",
            providerTag = "DeepSeek",
            description = "Heavy analytical reasoning and code generation.",
            bestFor = setOf(TaskProfile.DEEP_REASONING, TaskProfile.FILE_ANALYSIS),
            speedRank = 65,
            qualityRank = 96
        ),
        ApinexModelSpec(
            id = "free/qwen-3.8-max",
            displayName = "Qwen 3.8 Max",
            providerTag = "Qwen",
            description = "Flagship quality for complex research & vision.",
            bestFor = setOf(TaskProfile.DEEP_REASONING, TaskProfile.VISION, TaskProfile.FILE_ANALYSIS),
            speedRank = 68,
            qualityRank = 97,
            supportsVision = true
        )
    )
}
