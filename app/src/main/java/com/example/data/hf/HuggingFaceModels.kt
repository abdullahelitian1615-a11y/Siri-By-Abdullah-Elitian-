package com.example.data.hf

enum class ModelFormatFilter(val label: String, val hfFilterTag: String?) {
    GGUF("GGUF", "gguf"),
    LITE("TFLite / LiteRT", "tflite"),
    ONNX("ONNX", "onnx"),
    ALL("All Types", null)
}

data class HfModelSummary(
    val id: String,
    val author: String,
    val name: String,
    val downloads: Long,
    val likes: Long,
    val pipelineTag: String,
    val tags: List<String>
)

data class HfRepoFile(
    val fileName: String,
    val sizeBytes: Long,
    val format: String,
    val downloadUrl: String
)
