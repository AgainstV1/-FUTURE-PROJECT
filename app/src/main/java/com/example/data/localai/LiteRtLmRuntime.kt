package com.example.data.localai

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * LiteRT-LM runtime for Google's `.litertlm` bundles and MediaPipe `.task` models.
 * Runs on the CPU backend and keeps its weights in the model file on disk.
 */
class LiteRtLmRuntime : LocalModelRuntime {
    override val id: String = "litert-lm"
    override val displayName: String = "LiteRT-LM · .litertlm / .task"

    override fun supports(format: String, path: String): Boolean {
        val normalized = format.lowercase()
        return normalized == "litert" ||
            normalized == "tflite" ||
            normalized == "mediapipe" ||
            path.endsWith(".litertlm", ignoreCase = true) ||
            path.endsWith(".task", ignoreCase = true)
    }

    override suspend fun load(path: String, settings: LocalLoadSettings): LoadedLocalModel {
        val modelFile = resolveModelFile(path)
            ?: throw IllegalStateException("No .litertlm or .task model found in $path")

        val engine = withContext(Dispatchers.IO) {
            val engine = Engine(
                EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = Backend.CPU(),
                    cacheDir = settings.cacheDir
                )
            )
            engine.initialize()
            engine
        }

        val info = LocalModelInfo(
            modelId = modelFile.name,
            displayName = modelFile.name,
            runtimeId = id,
            format = "LiteRT",
            fileSizeBytes = modelFile.length(),
            notes = "LiteRT-LM runs this file on the CPU backend; the weights stay in the model file on disk."
        )
        return LiteRtLoadedModel(engine, info)
    }

    private fun resolveModelFile(path: String): File? {
        val file = File(path)
        if (file.isFile) return file
        if (!file.isDirectory) return null
        return file.listFiles()
            ?.filter {
                it.isFile && (it.name.endsWith(".litertlm", ignoreCase = true) || it.name.endsWith(".task", ignoreCase = true))
            }
            ?.maxByOrNull { it.length() }
    }

    private class LiteRtLoadedModel(
        private val engine: Engine,
        override val info: LocalModelInfo
    ) : LoadedLocalModel {
        private val gate = Mutex()

        override suspend fun generate(
            messages: List<LocalChatMessage>,
            systemPrompt: String,
            maxTokens: Int
        ): LocalGeneration = gate.withLock {
            withContext(Dispatchers.IO) {
                val conversationConfig = ConversationConfig(
                    systemInstruction = Contents.of(systemPrompt),
                    initialMessages = messages.dropLast(1).map { message ->
                        if (message.role == "assistant") Message.model(message.content) else Message.user(message.content)
                    }
                )
                val conversation = engine.createConversation(conversationConfig)
                try {
                    val reply = conversation.sendMessage(messages.lastOrNull()?.content.orEmpty())
                    LocalGeneration(text = reply.toString().trim())
                } finally {
                    runCatching { conversation.close() }
                }
            }
        }

        override fun close() {
            runCatching { engine.close() }
        }
    }
}
