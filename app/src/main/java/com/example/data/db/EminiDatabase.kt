package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        WakePhraseEntity::class,
        ApkEntryEntity::class,
        ActionLogEntity::class,
        LocalModelEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class EminiDatabase : RoomDatabase() {
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun wakePhraseDao(): WakePhraseDao
    abstract fun apkEntryDao(): ApkEntryDao
    abstract fun actionLogDao(): ActionLogDao
    abstract fun localModelDao(): LocalModelDao

    companion object {
        @Volatile
        private var instance: EminiDatabase? = null

        fun getInstance(context: Context): EminiDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    EminiDatabase::class.java,
                    "emini_local.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
