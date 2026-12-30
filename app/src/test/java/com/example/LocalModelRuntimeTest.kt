package com.example

import com.example.data.localai.GgufHeaderReader
import com.example.data.localai.LocalChatMessage
import com.example.data.localai.LocalGeneration
import com.example.data.localai.LocalInferenceHandler
import com.example.data.localai.LocalModelInfo
import com.example.data.localai.LocalModelServer
import com.example.data.localai.LocalRuntimeRegistry
import com.example.data.localai.flattenTranscript
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.Socket

@RunWith(RobolectricTestRunner::class)
class LocalModelRuntimeTest {

    private class GgufBuilder {
        private val out = ByteArrayOutputStream()

        fun u32(value: Int) {
            out.write(value and 0xFF)
            out.write((value shr 8) and 0xFF)
            out.write((value shr 16) and 0xFF)
            out.write((value shr 24) and 0xFF)
        }

        fun u64(value: Long) {
            for (i in 0 until 8) out.write(((value shr (8 * i)) and 0xFF).toInt())
        }

        fun str(value: String) {
            val bytes = value.toByteArray(Charsets.UTF_8)
            u64(bytes.size.toLong())
            out.write(bytes)
        }

        fun kvString(key: String, value: String) {
            str(key); u32(8); str(value)
        }

        fun kvU32(key: String, value: Int) {
            str(key); u32(4); u32(value)
        }

        fun kvStringArray(key: String, values: List<String>) {
            str(key); u32(9); u32(8); u64(values.size.toLong())
            values.forEach { str(it) }
        }

        fun bytes(): ByteArray = out.toByteArray()
    }

    private fun moeGguf(): ByteArray {
        val b = GgufBuilder()
        val header = ByteArrayOutputStream()
        header.write("GGUF".toByteArray(Charsets.US_ASCII))
        val meta = GgufBuilder()
        meta.kvString("general.architecture", "qwen2moe")
        meta.kvString("general.name", "Qwen2 MoE test")
        meta.kvU32("general.file_type", 15)
        meta.kvU32("qwen2moe.expert_count", 60)
        meta.kvU32("qwen2moe.expert_used_count", 4)
        meta.kvU32("qwen2moe.block_count", 28)
        meta.kvStringArray("tokenizer.ggml.tokens", listOf("a", "bc", "def"))
        meta.kvString("tokenizer.ggml.model", "gpt2")

        // version 3, 0 tensors, 8 metadata entries
        b.u32(3)
        b.u64(0L)
        b.u64(8L)
        val body = meta.bytes()
        return header.toByteArray() + b.bytes() + body
    }

    @Test
    fun `gguf reader finds mixture-of-experts metadata and skips arrays`() {
        val info = GgufHeaderReader.parse(ByteArrayInputStream(moeGguf()))
        assertTrue(info != null)
        assertEquals("qwen2moe", info!!.architecture)
        assertEquals("Qwen2 MoE test", info.modelName)
        assertEquals(60, info.expertCount)
        assertEquals(4, info.expertsUsedPerToken)
        assertEquals(28, info.blockCount)
        assertTrue(info.isMixtureOfExperts)
    }

    @Test
    fun `gguf reader rejects non-gguf data`() {
        assertNull(GgufHeaderReader.parse(ByteArrayInputStream("not a model at all".toByteArray())))
    }

    @Test
    fun `runtime registry routes gguf and litert and refuses onnx`() {
        assertEquals("llama.cpp", LocalRuntimeRegistry.runtimeFor("GGUF", "/models/a.gguf")?.id)
        assertEquals("litert-lm", LocalRuntimeRegistry.runtimeFor("LiteRT", "/models/a.litertlm")?.id)
        assertEquals("litert-lm", LocalRuntimeRegistry.runtimeFor("MediaPipe", "/models/a.task")?.id)
        assertNull(LocalRuntimeRegistry.runtimeFor("ONNX", "/models/a.onnx"))
        assertFalse(LocalRuntimeRegistry.isRunnable("Safetensors", "/models/a.safetensors"))
        assertTrue(LocalRuntimeRegistry.unsupportedReason("ONNX").contains("ONNX"))
    }

    @Test
    fun `transcript flattening keeps earlier turns and the latest prompt`() {
        val transcript = flattenTranscript(
            listOf(
                LocalChatMessage("user", "hi"),
                LocalChatMessage("assistant", "hello"),
                LocalChatMessage("user", "how are you?")
            )
        )
        assertTrue(transcript.contains("User: hi"))
        assertTrue(transcript.contains("Assistant: hello"))
        assertTrue(transcript.endsWith("how are you?"))
        assertEquals("solo", flattenTranscript(listOf(LocalChatMessage("user", "solo"))))
    }

    @Test
    fun `loopback server answers health models and chat completions`() = runBlocking {
        val handler = object : LocalInferenceHandler {
            override fun modelInfo(): LocalModelInfo = LocalModelInfo(
                modelId = "test.gguf",
                displayName = "Test model",
                runtimeId = "llama.cpp",
                format = "GGUF",
                expertCount = 8,
                activeExpertsPerToken = 2
            )

            override suspend fun complete(
                messages: List<LocalChatMessage>,
                systemPrompt: String,
                maxTokens: Int
            ): LocalGeneration = LocalGeneration(text = "hi ${messages.last().content}", tokens = 3)
        }
        val server = LocalModelServer(handler)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val port = server.start(0, scope)
        try {
            val health = rawRequest(port, "GET", "/health", null)
            assertTrue(health.contains("\"status\":\"ok\""))
            assertTrue(health.contains("\"mixture_of_experts\":true"))

            val models = rawRequest(port, "GET", "/v1/models", null)
            assertTrue(models.contains("\"id\":\"test.gguf\""))

            val chat = rawRequest(
                port,
                "POST",
                "/v1/chat/completions",
                """{"model":"test.gguf","messages":[{"role":"user","content":"ping"}]}"""
            )
            assertTrue(chat.contains("\"content\":\"hi ping\""))
            assertTrue(chat.contains("\"object\":\"chat.completion\""))
        } finally {
            server.stop()
            scope.cancel()
        }
    }

    private fun rawRequest(port: Int, method: String, path: String, body: String?): String {
        Socket("127.0.0.1", port).use { socket ->
            val out = socket.getOutputStream()
            val payload = (body ?: "").toByteArray(Charsets.UTF_8)
            val header = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: 127.0.0.1\r\n")
                if (body != null) {
                    append("Content-Type: application/json\r\n")
                    append("Content-Length: ${payload.size}\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            out.write(header.toByteArray(Charsets.US_ASCII))
            if (body != null) out.write(payload)
            out.flush()
            return socket.getInputStream().readBytes().toString(Charsets.UTF_8)
        }
    }
}
