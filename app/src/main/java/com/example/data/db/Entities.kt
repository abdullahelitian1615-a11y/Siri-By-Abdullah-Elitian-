package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user" | "assistant" | "system"
    val content: String,
    val modelUsed: String? = null,
    val latencyMs: Long? = null,
    val switchedFromModel: String? = null,
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val generatedImageUrl: String? = null,
    val actionsJson: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "wake_phrases")
data class WakePhraseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phrase: String,
    val requireEminiName: Boolean = false,
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "apk_entries")
data class ApkEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val appName: String,
    val version: String,
    val downloadUrl: String,
    val notes: String = "",
    val packageName: String = "",
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val commandText: String,
    val actionType: String,
    val summary: String,
    val status: String, // "COMPLETED" | "FALLBACK" | "NEEDS_PERMISSION" | "FAILED"
    val modelUsed: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_models")
data class LocalModelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val repoId: String,
    val fileName: String,
    val format: String,
    val downloadUrl: String,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val localPath: String? = null,
    val status: String = "DOWNLOADING", // "DOWNLOADING" | "COMPLETED" | "FAILED" | "CANCELLED"
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
