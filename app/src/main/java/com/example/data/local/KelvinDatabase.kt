package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.AdaptationProfileEntity
import com.example.data.model.AgentActivityLogEntity
import com.example.data.model.AgentTaskEntity
import com.example.data.model.AvoidListEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ConversationEntity
import com.example.data.model.DownloadedModelEntity
import com.example.data.model.MemoryEntity
import com.example.data.model.ProviderConfigEntity

@Database(
    entities = [
        ConversationEntity::class,
        ChatMessageEntity::class,
        MemoryEntity::class,
        DownloadedModelEntity::class,
        ProviderConfigEntity::class,
        AgentActivityLogEntity::class,
        AgentTaskEntity::class,
        AvoidListEntity::class,
        AdaptationProfileEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class KelvinDatabase : RoomDatabase() {
    abstract fun dao(): KelvinDao

    companion object {
        @Volatile
        private var INSTANCE: KelvinDatabase? = null

        fun getInstance(context: Context): KelvinDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KelvinDatabase::class.java,
                    "kelvin_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build()
                    .also { INSTANCE = it }
            }
    }
}
