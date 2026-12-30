package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.AdaptationProfileEntity
import com.example.data.model.AgentActivityLogEntity
import com.example.data.model.AgentTaskEntity
import com.example.data.model.AvoidListEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ConversationEntity
import com.example.data.model.DownloadedModelEntity
import com.example.data.model.MemoryEntity
import com.example.data.model.ProviderConfigEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface KelvinDao {
    // Conversations
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversation(id: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    // Messages
    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeAllMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    suspend fun getMessagesForConversation(conversationId: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: String)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteMessageById(id: String)

    // Memories
    @Query("SELECT * FROM memories ORDER BY updatedAt DESC")
    fun observeMemories(): Flow<List<MemoryEntity>>

    @Query("SELECT COUNT(*) FROM memories WHERE sourceConversationId = :conversationId")
    suspend fun countMemoriesForConversation(conversationId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE sourceConversationId = :conversationId")
    suspend fun deleteMemoriesForConversation(conversationId: String)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteMemoryById(id: String)

    // Downloaded Models
    @Query("SELECT * FROM downloaded_models ORDER BY downloadedAt DESC")
    fun observeDownloadedModels(): Flow<List<DownloadedModelEntity>>

    @Query("SELECT * FROM downloaded_models WHERE modelKey = :modelKey LIMIT 1")
    suspend fun getDownloadedModel(modelKey: String): DownloadedModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownloadedModel(model: DownloadedModelEntity)

    @Query("DELETE FROM downloaded_models WHERE modelKey = :modelKey")
    suspend fun deleteDownloadedModel(modelKey: String)

    // Provider Configs (API keys stored separately in SecureKeyVault)
    @Query("SELECT * FROM provider_configs ORDER BY displayName ASC")
    fun observeProviders(): Flow<List<ProviderConfigEntity>>

    @Query("SELECT * FROM provider_configs WHERE id = :id LIMIT 1")
    suspend fun getProvider(id: String): ProviderConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProvider(provider: ProviderConfigEntity)

    @Query("DELETE FROM provider_configs WHERE id = :id")
    suspend fun deleteProvider(id: String)

    // Agent Activity Logs (Q39, Q40)
    @Query("SELECT * FROM agent_activity_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeActivityLogs(): Flow<List<AgentActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActivityLog(log: AgentActivityLogEntity)

    @Query("UPDATE agent_activity_logs SET reverted = 1 WHERE id = :id")
    suspend fun markLogReverted(id: String)

    @Query("UPDATE agent_activity_logs SET reverted = 1 WHERE taskId = :taskId AND timestamp >= :sinceTimestamp")
    suspend fun markTaskLogsRevertedSince(taskId: String, sinceTimestamp: Long)

    // Agent Tasks (Orchestrator)
    @Query("SELECT * FROM agent_tasks ORDER BY priority ASC, updatedAt DESC")
    fun observeTasks(): Flow<List<AgentTaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: AgentTaskEntity)

    @Query("DELETE FROM agent_tasks WHERE id = :id")
    suspend fun deleteTask(id: String)

    // Avoid List (Q108)
    @Query("SELECT * FROM avoid_list ORDER BY createdAt DESC")
    fun observeAvoidList(): Flow<List<AvoidListEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAvoidEntry(entry: AvoidListEntity)

    @Query("DELETE FROM avoid_list WHERE id = :id")
    suspend fun deleteAvoidEntry(id: String)

    // Device Adaptation Profile (Q91-Q94)
    @Query("SELECT * FROM adaptation_profiles WHERE id = 'device_default' LIMIT 1")
    fun observeAdaptation(): Flow<AdaptationProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdaptation(profile: AdaptationProfileEntity)
}
