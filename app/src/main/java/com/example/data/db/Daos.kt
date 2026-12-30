package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface WakePhraseDao {
    @Query("SELECT * FROM wake_phrases ORDER BY isBuiltIn DESC, createdAt ASC")
    fun observeAll(): Flow<List<WakePhraseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(phrase: WakePhraseEntity): Long

    @Update
    suspend fun update(phrase: WakePhraseEntity)

    @Delete
    suspend fun delete(phrase: WakePhraseEntity)

    @Query("SELECT COUNT(*) FROM wake_phrases")
    suspend fun count(): Int
}

@Dao
interface ApkEntryDao {
    @Query("SELECT * FROM apk_entries ORDER BY isPinned DESC, createdAt DESC")
    fun observeAll(): Flow<List<ApkEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ApkEntryEntity): Long

    @Update
    suspend fun update(entry: ApkEntryEntity)

    @Delete
    suspend fun delete(entry: ApkEntryEntity)

    @Query("SELECT COUNT(*) FROM apk_entries")
    suspend fun count(): Int
}

@Dao
interface ActionLogDao {
    @Query("SELECT * FROM action_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeRecent(): Flow<List<ActionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ActionLogEntity): Long

    @Query("DELETE FROM action_logs")
    suspend fun clearAll()
}

@Dao
interface LocalModelDao {
    @Query("SELECT * FROM local_models ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<LocalModelEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(model: LocalModelEntity): Long

    @Query("UPDATE local_models SET downloadedBytes = :downloaded, totalBytes = :total, status = :status, localPath = :path, errorMessage = :error WHERE id = :id")
    suspend fun updateProgress(
        id: Long,
        downloaded: Long,
        total: Long,
        status: String,
        path: String?,
        error: String?
    )

    @Delete
    suspend fun delete(model: LocalModelEntity)
}
