package com.example.data.localai

import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import dev.ffmpegkit.llama.LlamaModel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * GGUF runtime backed by llama.cpp (the `dev.ffmpegkit-maintained:llama-android` AAR).
 *
 * Covers every architecture llama.cpp understands (Llama, Qwen, Gemma, Mistral,
 * DeepSeek/Mixtral-style mixture-of-experts, …). llama.cpp opens the GGUF with
 * `use_mmap = true` by default, so the weights stay in the file on disk and the
 * kernel pages in only what a token touches. For a MoE model that means only the
 * experts routed to for the current token sit in RAM — the rest stay on disk.
 */
class GgufLlamaRuntime : LocalModelRuntime {
    override val id: String = "llama.cpp"
    override val displayName: String = "llama.cpp · GGUF"

    override fun supports(format: String, path: String): Boolean =
        format.equals("GGUF", ignoreCase = true) || path.endsWith(".gguf", ignoreCase = true)

    override suspend fun load(path: String, settings: LocalLoadSettings): LoadedLocalModel {
        val ggufFile = resolveGgufFile(path)
            ?: throw IllegalStateException("No .gguf weights found in $path")
        val header = GgufHeaderReader.read(ggufFile.absolutePath)

        val config = LlamaConfig(
            contextSize = settings.contextSize,
            threads = settings.threads,
            gpuLayers = 0,
            temperature = 0.7f,
            topP = 0.9f,
            topK = 40,
            seed = -1
        )
        val model = Llama.loadModel(ggufFile.absolutePath, config)

        val expertCount = header?.expertCount ?: 0
        val activeExperts = header?.expertsUsedPerToken ?: 0
        val notes = if (expertCount > 1) {
            "Mixture of experts: $expertCount experts, $activeExperts active per token. " +
                "All experts stay in the GGUF on disk; llama.cpp mmaps the file, so only the " +
                "routed experts are paged into RAM."
        } else {
            "GGUF weights stay in the file on disk and are paged in on demand (mmap)."
        }

        val info = LocalModelInfo(
            modelId = ggufFile.name,
            displayName = header?.modelName?.takeIf { it.isNotBlank() } ?: ggufFile.name,
            runtimeId = id,
            format = "GGUF",
            architecture = header?.architecture.orEmpty(),
            expertCount = expertCount,
            activeExpertsPerToken = activeExperts,
            contextLength = header?.contextLength ?: 0,
            fileSizeBytes = ggufFile.length(),
            notes = notes
        )
        return LlamaLoadedModel(model, info)
    }

    /**
     * A downloaded record may be a single .gguf or a bundle folder holding shards,
     * configs and an mmproj projector. Pick the first shard (or the largest weight).
     */
    private fun resolveGgufFile(path: String): File? {
        val file = File(path)
        if (file.isFile) return file
        if (!file.isDirectory) return null
        val candidates = file.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) && !it.name.contains("mmproj", ignoreCase = true) }
            .orEmpty()
        if (candidates.isEmpty()) return null
        return candidates.firstOrNull { it.name.contains("00001-of-", ignoreCase = true) }
            ?: candidates.maxByOrNull { it.length() }
    }

    private class LlamaLoadedModel(
        private val model: LlamaModel,
        override val info: LocalModelInfo
    ) : LoadedLocalModel {
        private val gate = Mutex()

        override suspend fun generate(
            messages: List<LocalChatMessage>,
            systemPrompt: String,
            maxTokens: Int
        ): LocalGeneration = gate.withLock {
            val result = Llama.complete(
                model = model,
                prompt = flattenTranscript(messages),
                systemPrompt = systemPrompt,
                maxTokens = maxTokens
            )
            LocalGeneration(
                text = result.text,
                tokens = result.tokensGenerated,
                tokensPerSecond = result.tokensPerSecond
            )
        }

        override fun close() {
            runCatching { Llama.releaseModel(model) }
        }
    }
}

/** Earlier turns as plain transcript lines; the last message is the prompt itself. */
internal fun flattenTranscript(messages: List<LocalChatMessage>): String {
    if (messages.isEmpty()) return ""
    if (messages.size == 1) return messages.last().content
    return buildString {
        messages.dropLast(1).forEach { message ->
            append(if (message.role == "assistant") "Assistant: " else "User: ")
            append(message.content.trim())
            append("\n\n")
        }
        append(messages.last().content)
    }
}
