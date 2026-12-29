package com.example.data.remote

import com.example.data.model.ChatMessageEntity
import com.example.data.model.MessageRole
import com.example.data.model.ProviderConfigEntity
import com.example.data.model.ProviderType
import com.example.data.model.safeEnum
import com.example.data.security.SecureKeyVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

sealed class InferenceResult {
    data class Success(val text: String, val modelLabel: String) : InferenceResult()
    data class OutageOrError(val message: String, val isNetworkOutage: Boolean) : InferenceResult()
}

/**
 * Dual Local-Server + BYOK Cloud Inference Router.
 * Strictly honors Kelvin's "no silent substitution" rule: if the selected endpoint
 * fails or is missing a key, it pauses and explains why rather than switching models.
 */
class InferenceRouter(private val keyVault: SecureKeyVault) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun generateReply(
        provider: ProviderConfigEntity,
        modelName: String,
        history: List<ChatMessageEntity>,
        systemPrompt: String
    ): InferenceResult = withContext(Dispatchers.IO) {
        val type = safeEnum(provider.providerType, ProviderType.LOCAL_OPENAI)
        val apiKey = if (type == ProviderType.HUGGINGFACE) {
            keyVault.readSecret(provider.id) ?: keyVault.readHuggingFaceToken()
        } else {
            keyVault.readSecret(provider.id)
        }

        if (type.requiresApiKey && apiKey.isNullOrBlank()) {
            return@withContext InferenceResult.OutageOrError(
                message = "No API key saved for ${provider.displayName}. Add your own key in Settings.",
                isNetworkOutage = false
            )
        }

        val effectiveHistory = if (provider.historySharingEnabled) history else history.takeLast(1)

        try {
            val replyText = when (type) {
                ProviderType.LOCAL_OPENAI,
                ProviderType.OPENAI,
                ProviderType.OPENROUTER,
                ProviderType.HUGGINGFACE -> callOpenAiCompatible(provider.baseUrl, apiKey, modelName, effectiveHistory, systemPrompt)
                ProviderType.GEMINI -> callGeminiRest(apiKey!!, modelName, effectiveHistory, systemPrompt)
                ProviderType.ANTHROPIC -> callAnthropicRest(apiKey!!, modelName, effectiveHistory, systemPrompt)
            }
            InferenceResult.Success(text = replyText.trim(), modelLabel = modelName)
        } catch (e: java.io.IOException) {
            InferenceResult.OutageOrError(
                message = "${provider.displayName} is unreachable right now (${e.localizedMessage ?: "network error"}). Progress is saved—choose retry or switch models manually.",
                isNetworkOutage = true
            )
        } catch (e: Exception) {
            InferenceResult.OutageOrError(
                message = e.localizedMessage ?: "Request failed on ${provider.displayName}.",
                isNetworkOutage = false
            )
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String?,
        modelName: String,
        history: List<ChatMessageEntity>,
        systemPrompt: String
    ): String {
        val normalizedBase = baseUrl.trimEnd('/')
        val url = if (normalizedBase.endsWith("/chat/completions")) normalizedBase else "$normalizedBase/chat/completions"

        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        history.forEach { msg ->
            val role = when (safeEnum(msg.role, MessageRole.USER)) {
                MessageRole.USER -> "user"
                MessageRole.ASSISTANT, MessageRole.AGENT -> "assistant"
                MessageRole.SYSTEM -> "system"
            }
            messages.put(JSONObject().put("role", role).put("content", msg.content))
        }

        val payload = JSONObject()
            .put("model", modelName)
            .put("messages", messages)
            .put("temperature", 0.7)

        val builder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")
        if (!apiKey.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }

        NetworkModule.okHttpClient.newCall(builder.build()).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${extractErrorMessage(bodyStr)}")
            }
            val json = JSONObject(bodyStr)
            return json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        }
    }

    private fun callGeminiRest(
        apiKey: String,
        modelName: String,
        history: List<ChatMessageEntity>,
        systemPrompt: String
    ): String {
        val cleanModel = modelName.ifBlank { "gemini-2.5-flash" }.removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=$apiKey"
        val contents = JSONArray()
        history.forEach { msg ->
            val role = if (safeEnum(msg.role, MessageRole.USER) == MessageRole.USER) "user" else "model"
            contents.put(
                JSONObject()
                    .put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
            )
        }
        val payload = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")
            .build()

        NetworkModule.okHttpClient.newCall(request).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}: ${extractErrorMessage(bodyStr)}")
            val json = JSONObject(bodyStr)
            return json.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
        }
    }

    private fun callAnthropicRest(
        apiKey: String,
        modelName: String,
        history: List<ChatMessageEntity>,
        systemPrompt: String
    ): String {
        val messages = JSONArray()
        history.forEach { msg ->
            val role = if (safeEnum(msg.role, MessageRole.USER) == MessageRole.USER) "user" else "assistant"
            messages.put(JSONObject().put("role", role).put("content", msg.content))
        }
        val payload = JSONObject()
            .put("model", modelName.ifBlank { "claude-3-5-sonnet-latest" })
            .put("max_tokens", 1024)
            .put("system", systemPrompt)
            .put("messages", messages)

        val request = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .post(payload.toString().toRequestBody(jsonMedia))
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .build()

        NetworkModule.okHttpClient.newCall(request).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}: ${extractErrorMessage(bodyStr)}")
            val json = JSONObject(bodyStr)
            return json.getJSONArray("content").getJSONObject(0).getString("text")
        }
    }

    private fun extractErrorMessage(bodyStr: String): String = runCatching {
        val json = JSONObject(bodyStr)
        when {
            json.has("error") -> {
                val err = json.get("error")
                if (err is JSONObject) err.optString("message", bodyStr.take(140)) else err.toString().take(140)
            }
            json.has("message") -> json.optString("message").take(140)
            else -> bodyStr.take(140)
        }
    }.getOrDefault(bodyStr.take(140).ifBlank { "Unexpected response" })
}
