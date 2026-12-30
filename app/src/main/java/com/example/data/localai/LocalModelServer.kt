package com.example.data.localai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** What the HTTP server asks the loaded model to do. */
interface LocalInferenceHandler {
    fun modelInfo(): LocalModelInfo
    suspend fun complete(messages: List<LocalChatMessage>, systemPrompt: String, maxTokens: Int): LocalGeneration
}

/**
 * A tiny loopback HTTP server that speaks the OpenAI chat-completions API:
 *
 *   GET  /health
 *   GET  /v1/models
 *   POST /v1/chat/completions
 *
 * It binds to 127.0.0.1 only, so nothing on the network can reach it. Other apps on
 * the phone (or Kelvin's own "Local Server" provider) can point at
 * http://127.0.0.1:<port>/v1/ and talk to the model running in Kelvin's foreground service.
 */
class LocalModelServer(private val handler: LocalInferenceHandler) {
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    val port: Int get() = serverSocket?.localPort ?: -1

    /** Starts the server on [preferredPort] (falling back to a free port) and returns the port. */
    fun start(preferredPort: Int, scope: CoroutineScope): Int {
        val socket = bind(preferredPort)
        serverSocket = socket
        acceptJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val client = try {
                    socket.accept()
                } catch (e: Exception) {
                    break
                }
                try {
                    handleClient(client)
                } catch (e: Exception) {
                    // A malformed request or a dropped client must not take the server down.
                } finally {
                    runCatching { client.close() }
                }
            }
        }
        return socket.localPort
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun bind(preferredPort: Int): ServerSocket {
        val loopback = InetAddress.getByName("127.0.0.1")
        if (preferredPort > 0) {
            val attempt = runCatching { ServerSocket(preferredPort, 8, loopback) }
            if (attempt.isSuccess) return attempt.getOrThrow()
        }
        return ServerSocket(0, 8, loopback)
    }

    private suspend fun handleClient(client: Socket) {
        val input = BufferedInputStream(client.getInputStream())
        val output = BufferedOutputStream(client.getOutputStream())

        val requestLine = readLine(input) ?: return
        val parts = requestLine.split(" ")
        val method = parts.getOrElse(0) { "" }
        val path = parts.getOrElse(1) { "/" }.substringBefore('?')

        var contentLength = 0
        var line = readLine(input)
        while (!line.isNullOrEmpty()) {
            val separator = line.indexOf(':')
            if (separator > 0 && line.substring(0, separator).trim().equals("Content-Length", ignoreCase = true)) {
                contentLength = line.substring(separator + 1).trim().toIntOrNull() ?: 0
            }
            line = readLine(input)
        }

        val body = if (contentLength > 0) readBody(input, contentLength) else ""
        val (status, payload) = route(method, path, body)
        writeResponse(output, status, payload)
        output.flush()
    }

    private suspend fun route(method: String, path: String, body: String): Pair<Int, String> = when {
        method == "GET" && (path == "/health" || path == "/v1/health") -> 200 to healthJson()
        method == "GET" && (path == "/v1/models" || path == "/models") -> 200 to modelsJson()
        method == "POST" && (path == "/v1/chat/completions" || path == "/chat/completions") -> chatCompletion(body)
        else -> 404 to errorJson("No such endpoint: $method $path")
    }

    private fun healthJson(): String {
        val info = handler.modelInfo()
        return JSONObject()
            .put("status", "ok")
            .put("model", info.modelId)
            .put("runtime", info.runtimeId)
            .put("format", info.format)
            .put("mixture_of_experts", info.isMixtureOfExperts)
            .put("experts", info.expertCount)
            .put("active_experts_per_token", info.activeExpertsPerToken)
            .toString()
    }

    private fun modelsJson(): String {
        val info = handler.modelInfo()
        val data = JSONArray().put(
            JSONObject()
                .put("id", info.modelId)
                .put("object", "model")
                .put("created", System.currentTimeMillis() / 1000)
                .put("owned_by", "kelvin-local")
        )
        return JSONObject().put("object", "list").put("data", data).toString()
    }

    private suspend fun chatCompletion(body: String): Pair<Int, String> {
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return 400 to errorJson("Request body is not valid JSON.")
        val messagesJson = json.optJSONArray("messages") ?: JSONArray()
        val messages = ArrayList<LocalChatMessage>()
        for (i in 0 until messagesJson.length()) {
            val item = messagesJson.optJSONObject(i) ?: continue
            messages.add(LocalChatMessage(role = item.optString("role", "user"), content = item.optString("content", "")))
        }
        if (messages.isEmpty()) return 400 to errorJson("messages must not be empty.")

        val systemPrompt = messages.filter { it.role == "system" }.joinToString("\n") { it.content }
        val chat = messages.filter { it.role != "system" }
        val maxTokens = json.optInt("max_tokens", 512).coerceIn(16, 4096)

        return try {
            val generation = handler.complete(chat, systemPrompt, maxTokens)
            val response = JSONObject()
                .put("id", "chatcmpl-${System.currentTimeMillis()}")
                .put("object", "chat.completion")
                .put("created", System.currentTimeMillis() / 1000)
                .put("model", handler.modelInfo().modelId)
                .put(
                    "choices",
                    JSONArray().put(
                        JSONObject()
                            .put("index", 0)
                            .put(
                                "message",
                                JSONObject().put("role", "assistant").put("content", generation.text)
                            )
                            .put("finish_reason", "stop")
                    )
                )
                .put(
                    "usage",
                    JSONObject()
                        .put("prompt_tokens", 0)
                        .put("completion_tokens", generation.tokens)
                        .put("total_tokens", generation.tokens)
                )
            200 to response.toString()
        } catch (e: Exception) {
            500 to errorJson(e.localizedMessage ?: "Local inference failed.")
        }
    }

    private fun errorJson(message: String): String =
        JSONObject().put("error", JSONObject().put("message", message)).toString()

    private fun readLine(input: InputStream): String? {
        val buffer = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buffer.isEmpty()) null else buffer.toString()
            if (b == '\n'.code) return buffer.toString()
            if (b == '\r'.code) continue
            buffer.append(b.toChar())
            if (buffer.length > 16 * 1024) return null
        }
    }

    private fun readBody(input: InputStream, length: Int): String {
        val safeLength = length.coerceIn(0, 8 * 1024 * 1024)
        val bytes = ByteArray(safeLength)
        var offset = 0
        while (offset < safeLength) {
            val read = input.read(bytes, offset, safeLength - offset)
            if (read < 0) break
            offset += read
        }
        return String(bytes, 0, offset, Charsets.UTF_8)
    }

    private fun writeResponse(output: OutputStream, status: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val reason = if (status == 200) "OK" else "Error"
        val header = "HTTP/1.1 $status $reason\r\n" +
            "Content-Type: application/json; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n" +
            "\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.write(bytes)
    }

    companion object {
        /** Matches the default "Local Server (Ollama / llama.cpp)" provider URL. */
        const val DEFAULT_PORT: Int = 11434
    }
}
