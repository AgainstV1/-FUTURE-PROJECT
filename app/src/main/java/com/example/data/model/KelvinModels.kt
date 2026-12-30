package com.example.data.model

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ExecutionMode(val label: String, val plainSummary: String) {
    SAFE("Safe", "Asks before every command in plain language."),
    COMMON("Common", "Asks before real changes or unknown sites."),
    UNRESTRICTED("Unrestricted", "Maximum autonomy within Android limits.")
}

enum class WorkspaceMode(val label: String) {
    CHAT("Chat"),
    GENERATIVE("Generative"),
    CODING("Kelvin Code")
}

enum class ProgressVerbosity(val label: String) {
    DETAILED("Detailed"),
    MINIMAL("Minimal")
}

enum class ProviderType(val label: String, val defaultBaseUrl: String, val requiresApiKey: Boolean) {
    LOCAL_OPENAI("Local Server (Ollama / llama.cpp)", "http://127.0.0.1:11434/v1/", false),
    OPENAI("OpenAI", "https://api.openai.com/v1/", true),
    GEMINI("Google Gemini (Your Key)", "https://generativelanguage.googleapis.com/", true),
    ANTHROPIC("Anthropic Claude", "https://api.anthropic.com/", true),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1/", true),
    HUGGINGFACE("Hugging Face Inference", "https://router.huggingface.co/v1/", true)
}

enum class OptimizationGoal(val label: String) {
    BALANCED("Balanced"),
    BATTERY("Battery Saver"),
    SPEED("Max Throughput"),
    QUIET_LOCAL("Quiet Local")
}

enum class LayoutDensity(val label: String) {
    AIRY("Airy"),
    COMPACT("Compact")
}

enum class ThemePosture(val label: String) {
    SYSTEM("System"),
    LIGHT("Warm Light"),
    DARK("Warm Dark")
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    PAUSED,
    FAILED
}

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM,
    AGENT
}

enum class MessageStatus {
    SENT,
    PAUSED,
    ERROR
}

enum class AgentTaskStatus {
    ACTIVE,
    PAUSED,
    COMPLETED,
    TERMINATED
}

enum class HfModelCategory(val label: String, val pipelineTag: String? = null, val searchBoost: String? = null) {
    ALL("All"),
    TEXT_GEN("Text Gen", pipelineTag = "text-generation"),
    VISION("Vision", pipelineTag = "image-text-to-text"),
    IMAGE_GEN("Image Gen", pipelineTag = "text-to-image"),
    AUDIO("Audio", pipelineTag = "automatic-speech-recognition"),
    CODE("Code", searchBoost = "coder"),
    EMBEDDINGS("Embeddings", pipelineTag = "feature-extraction"),
    VIDEO("Video", pipelineTag = "text-to-video"),
    GGUF("GGUF", searchBoost = "gguf"),
    ONNX_LITERT("ONNX / LiteRT", searchBoost = "onnx"),
    SAFETENSORS("Safetensors", searchBoost = "safetensors")
}

enum class HfSortOption(val label: String, val apiValue: String) {
    LATEST("Latest", "lastModified"),
    TRENDING("Trending", "trendingScore"),
    DOWNLOADS("Popular", "downloads"),
    LIKES("Most Liked", "likes")
}

enum class KelvinDestination(val route: String, val label: String) {
    CHAT("chat", "Chat"),
    MODELS("models", "Models"),
    GENERATIVE("generative", "Generative"),
    KELVIN_CODE("kelvin_code", "Kelvin Code"),
    ORCHESTRATOR("orchestrator", "Orchestrator"),
    DIAGNOSTICS("diagnostics", "Diagnostics"),
    COMMUNITY("community", "Community"),
    DATA_SYNC("data_sync", "Data & Sync"),
    SETTINGS("settings", "Settings")
}

// --- Room Entities (Local-first source of truth) ---

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val mode: String = WorkspaceMode.CHAT.name,
    val activeModelId: String = "local:unconfigured",
    val separateTab: Boolean = false,
    val contextPooled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String = MessageRole.USER.name,
    val content: String,
    val modelLabel: String,
    val executionMode: String = ExecutionMode.SAFE.name,
    val status: String = MessageStatus.SENT.name,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey val id: String,
    val sourceConversationId: String? = null,
    val summary: String,
    val compressed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloaded_models")
data class DownloadedModelEntity(
    @PrimaryKey val modelKey: String, // repoId::fileName
    val repoId: String,
    val fileName: String,
    val format: String,
    val pipelineTag: String,
    val sizeBytes: Long,
    val progressBytes: Long = 0L,
    val localPath: String,
    val storageTier: String = "INTERNAL", // INTERNAL or EXTERNAL
    val sha256: String = "",
    val status: String = DownloadStatus.QUEUED.name,
    val lastModified: String = "",
    val runtimeNote: String = "",
    val autoUpdate: Boolean = false,
    val previousVersionPath: String = "",
    val errorMessage: String = "",
    val downloadedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "provider_configs")
data class ProviderConfigEntity(
    @PrimaryKey val id: String,
    val providerType: String,
    val displayName: String,
    val baseUrl: String,
    val defaultModelId: String,
    val historySharingEnabled: Boolean = true,
    val networkWarningsEnabled: Boolean = true,
    val enabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "agent_activity_logs")
data class AgentActivityLogEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val taskId: String,
    val actionType: String,
    val description: String,
    val reversible: Boolean = true,
    val snapshotJson: String = "",
    val reverted: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey val id: String,
    val goal: String,
    val status: String = AgentTaskStatus.ACTIVE.name,
    val priority: Int = 2, // 1 High, 2 Normal, 3 Low
    val protectedFlag: Boolean = false,
    val cloudTask: Boolean = false,
    val assignedModelId: String = "",
    val checkpointJson: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "avoid_list")
data class AvoidListEntity(
    @PrimaryKey val id: String,
    val mistakeSummary: String,
    val cause: String,
    val resolution: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "adaptation_profiles")
data class AdaptationProfileEntity(
    @PrimaryKey val id: String = "device_default",
    val phoneModelLabel: String = "",
    val optimizationGoal: String = OptimizationGoal.BALANCED.name,
    val layoutDensity: String = LayoutDensity.AIRY.name,
    val themePosture: String = ThemePosture.SYSTEM.name,
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

// --- Selectable Unified Model Descriptor for Manual Delegation ---

data class SelectableModel(
    val id: String,
    val label: String,
    val subtitle: String,
    val isLocal: Boolean,
    val isDownloadedFile: Boolean = false,
    val providerConfigId: String? = null,
    val apiModelName: String? = null,
    val runtimeStatus: String = "Ready",
    /** Base URL shown in the picker for API providers. */
    val baseUrl: String = "",
    /** True when requests go through a router / custom proxy rather than the vendor directly. */
    val isProxy: Boolean = false,
    /** True for cloud / API entries; false for models running on this device. */
    val isApiProvider: Boolean = false
)

// --- Firestore Sync DTOs (1:1 parity with firestore.rules, no `id` written, no `is`-prefix booleans) ---

@Keep
@IgnoreExtraProperties
data class FsConversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val mode: String = WorkspaceMode.CHAT.name,
    val activeModelId: String = "",
    val separateTab: Boolean = false,
    val contextPooled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = MessageRole.USER.name,
    val content: String = "",
    val modelLabel: String = "",
    val executionMode: String = ExecutionMode.SAFE.name,
    val status: String = MessageStatus.SENT.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsMemoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceConversationId: String? = null,
    val summary: String = "",
    val compressed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsAvoidListEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mistakeSummary: String = "",
    val cause: String = "",
    val resolution: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val defaultExecutionMode: String = ExecutionMode.SAFE.name,
    val progressVerbosity: String = ProgressVerbosity.MINIMAL.name,
    val contextPooled: Boolean = true,
    val storageThresholdPercent: Long = 75L,
    val orchestratorModelId: String = "local:auto",
    val autoModelUpdates: Boolean = false,
    val skipUnrestrictedConfirm: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsAdaptation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val phoneModelLabel: String = "",
    val optimizationGoal: String = OptimizationGoal.BALANCED.name,
    val layoutDensity: String = LayoutDensity.AIRY.name,
    val themePosture: String = ThemePosture.SYSTEM.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// Safe enum deserialization helper
inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: default
