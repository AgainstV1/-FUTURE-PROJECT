package com.example.data.localai

import android.app.ActivityManager
import android.content.Context

/** One chat turn handed to a local runtime. `role` is "user" or "assistant". */
data class LocalChatMessage(val role: String, val content: String)

/** What a loaded local model is: enough to show in the UI and the notification. */
data class LocalModelInfo(
    val modelId: String,
    val displayName: String,
    val runtimeId: String,
    val format: String,
    val architecture: String = "",
    val expertCount: Int = 0,
    val activeExpertsPerToken: Int = 0,
    val contextLength: Int = 0,
    val fileSizeBytes: Long = 0L,
    val notes: String = ""
) {
    val isMixtureOfExperts: Boolean get() = expertCount > 1
}

data class LocalGeneration(
    val text: String,
    val tokens: Int = 0,
    val tokensPerSecond: Float? = null
)

/** A model held in memory by a runtime. Calls are serialised by the implementation. */
interface LoadedLocalModel {
    val info: LocalModelInfo
    suspend fun generate(messages: List<LocalChatMessage>, systemPrompt: String, maxTokens: Int): LocalGeneration
    fun close()
}

/**
 * Memory settings for loading a local model. Chosen from the device's RAM so the
 * same code path runs on a 3 GB phone and a 12 GB tablet.
 */
data class LocalLoadSettings(
    val contextSize: Int,
    val threads: Int,
    val maxTokens: Int,
    val cacheDir: String
) {
    companion object {
        fun fromDevice(context: Context): LocalLoadSettings {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            runCatching { activityManager?.getMemoryInfo(memInfo) }
            val totalGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
            val contextSize = when {
                totalGb <= 4.0 -> 1024
                totalGb <= 6.0 -> 2048
                else -> 4096
            }
            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            val threads = (cores / 2).coerceIn(2, 6)
            return LocalLoadSettings(
                contextSize = contextSize,
                threads = threads,
                maxTokens = 512,
                cacheDir = context.cacheDir.absolutePath
            )
        }
    }
}

/** One inference engine. Each runtime owns one family of model files. */
interface LocalModelRuntime {
    val id: String
    val displayName: String

    /** True when this runtime can execute the given downloaded format / file. */
    fun supports(format: String, path: String): Boolean

    suspend fun load(path: String, settings: LocalLoadSettings): LoadedLocalModel
}

/**
 * The runtimes Kelvin ships. GGUF goes to llama.cpp; LiteRT-LM runs `.litertlm` / `.task`.
 * Anything else is reported honestly instead of pretending to run.
 */
object LocalRuntimeRegistry {
    private val runtimes: List<LocalModelRuntime> = listOf(
        GgufLlamaRuntime(),
        LiteRtLmRuntime()
    )

    fun runtimes(): List<LocalModelRuntime> = runtimes

    fun runtimeFor(format: String, path: String): LocalModelRuntime? =
        runtimes.firstOrNull { it.supports(format, path) }

    fun isRunnable(format: String, path: String): Boolean = runtimeFor(format, path) != null

    fun unsupportedReason(format: String): String = when (format.uppercase()) {
        "ONNX" -> "ONNX files need the ONNX Runtime GenAI engine, which this build does not include."
        "SAFETENSORS" -> "Safetensors are full-precision weights meant for a desktop runtime; they cannot execute on a phone."
        else -> "$format is not a format Kelvin can execute on this device."
    }
}
