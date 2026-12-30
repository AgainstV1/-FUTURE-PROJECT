package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class HfSibling(
    val rfilename: String = "",
    val size: Long? = null,
    val lfs: HfLfsInfo? = null
) {
    val effectiveSizeBytes: Long
        get() = size ?: lfs?.size ?: 0L

    val formatLabel: String
        get() {
            val lower = rfilename.lowercase()
            return when {
                lower.endsWith(".gguf") -> "GGUF"
                lower.endsWith(".litertlm") -> "LiteRT"
                lower.endsWith(".task") -> "MediaPipe"
                lower.endsWith(".tflite") -> "TFLite"
                lower.endsWith(".onnx") -> "ONNX"
                lower.endsWith(".safetensors") -> "Safetensors"
                lower.endsWith(".bin") || lower.endsWith(".pt") -> "Weights"
                lower.endsWith(".json") -> "Config"
                else -> "File"
            }
        }

    val isModelWeight: Boolean
        get() {
            val lower = rfilename.lowercase()
            return lower.endsWith(".gguf") ||
                lower.endsWith(".litertlm") ||
                lower.endsWith(".task") ||
                lower.endsWith(".tflite") ||
                lower.endsWith(".onnx") ||
                lower.endsWith(".safetensors") ||
                lower.endsWith(".bin") ||
                lower.endsWith(".pt")
        }
}

@JsonClass(generateAdapter = true)
data class HfLfsInfo(
    val oid: String = "",
    val size: Long? = null
)

@JsonClass(generateAdapter = true)
data class HfSafetensorsInfo(
    val total: Long? = null
)

@JsonClass(generateAdapter = true)
data class HfModelSummary(
    val id: String = "",
    val author: String? = null,
    val downloads: Long = 0L,
    val likes: Long = 0L,
    val lastModified: String? = null,
    @Json(name = "pipeline_tag") val pipelineTag: String? = null,
    val tags: List<String> = emptyList(),
    val gated: Any? = null,
    @Json(name = "private") val isPrivate: Boolean = false,
    val siblings: List<HfSibling> = emptyList(),
    val safetensors: HfSafetensorsInfo? = null
) {
    val displayAuthor: String
        get() = author ?: id.substringBefore("/", "community")

    val displayName: String
        get() = id.substringAfter("/", id)

    val isGatedRepo: Boolean
        get() = when (gated) {
            is Boolean -> gated
            is String -> gated.isNotBlank() && gated != "false"
            else -> false
        }

    val isMobileFriendlyFormat: Boolean
        get() {
            val tagSet = tags.map { it.lowercase() }
            return tagSet.any { it in listOf("gguf", "tflite", "litert", "onnx", "mediapipe") } ||
                siblings.any {
                    val l = it.rfilename.lowercase()
                    l.endsWith(".gguf") || l.endsWith(".tflite") || l.endsWith(".litertlm") || l.endsWith(".task") || l.endsWith(".onnx")
                }
        }

    val primaryFormat: String
        get() {
            val lowerTags = tags.map { it.lowercase() }
            return when {
                lowerTags.contains("gguf") || siblings.any { it.rfilename.endsWith(".gguf", true) } -> "GGUF"
                siblings.any { it.rfilename.endsWith(".litertlm", true) || it.rfilename.endsWith(".task", true) } -> "LiteRT"
                lowerTags.contains("tflite") || siblings.any { it.rfilename.endsWith(".tflite", true) } -> "TFLite"
                lowerTags.contains("onnx") || siblings.any { it.rfilename.endsWith(".onnx", true) } -> "ONNX"
                lowerTags.contains("safetensors") || siblings.any { it.rfilename.endsWith(".safetensors", true) } -> "Safetensors"
                else -> pipelineTag?.replace("-", " ")?.replaceFirstChar { it.uppercase() } ?: "Model"
            }
        }

    val paramLabel: String?
        get() {
            val total = safetensors?.total ?: return null
            return when {
                total >= 1_000_000_000L -> String.format("%.1fB params", total / 1_000_000_000.0)
                total >= 1_000_000L -> String.format("%.0fM params", total / 1_000_000.0)
                else -> "$total params"
            }
        }
}

interface HuggingFaceApi {
    @GET("api/models")
    suspend fun listModels(
        @Query("search") search: String? = null,
        @Query("pipeline_tag") pipelineTag: String? = null,
        @Query("sort") sort: String = "lastModified",
        @Query("direction") direction: Int = -1,
        @Query("limit") limit: Int = 25,
        @Query("full") full: Boolean = true,
        @Header("Authorization") authHeader: String? = null
    ): List<HfModelSummary>

    @GET("api/models/{repoId}")
    suspend fun getModelDetails(
        @Path(value = "repoId", encoded = true) repoId: String,
        @Query("blobs") blobs: Boolean = true,
        @Header("Authorization") authHeader: String? = null
    ): HfModelSummary
}

@JsonClass(generateAdapter = true)
data class GitHubOwner(
    val login: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubRepoItem(
    val id: Long = 0L,
    val name: String = "",
    @Json(name = "full_name") val fullName: String = "",
    val description: String? = null,
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "stargazers_count") val stars: Int = 0,
    @Json(name = "updated_at") val updatedAt: String = "",
    val language: String? = null,
    val owner: GitHubOwner = GitHubOwner()
)

@JsonClass(generateAdapter = true)
data class GitHubSearchResponse(
    val items: List<GitHubRepoItem> = emptyList()
)

interface GitHubCommunityApi {
    @GET("search/repositories")
    suspend fun searchRepositories(
        @Query("q") query: String,
        @Query("sort") sort: String = "updated",
        @Query("order") order: String = "desc",
        @Query("per_page") perPage: Int = 20
    ): GitHubSearchResponse
}

object NetworkModule {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        })
        .build()

    val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val huggingFaceApi: HuggingFaceApi = Retrofit.Builder()
        .baseUrl("https://huggingface.co/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(HuggingFaceApi::class.java)

    val gitHubApi: GitHubCommunityApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubCommunityApi::class.java)

    fun buildHfDownloadUrl(repoId: String, rfilename: String): String {
        val cleanFile = rfilename.trimStart('/')
        return "https://huggingface.co/$repoId/resolve/main/$cleanFile?download=true"
    }

    /**
     * Automatically selects the best single artifact for one-tap download:
     * prefers mobile-ready Q4_K_M / Q4 GGUF -> any GGUF -> LiteRT/MediaPipe/TFLite -> ONNX -> Safetensors -> first weight -> config.json.
     */
    fun pickBestOneTapFile(siblings: List<HfSibling>): HfSibling? {
        if (siblings.isEmpty()) return null
        val ggufs = siblings.filter { it.rfilename.endsWith(".gguf", true) && !it.rfilename.contains("mmproj", true) }
        if (ggufs.isNotEmpty()) {
            ggufs.firstOrNull { it.rfilename.contains("Q4_K_M", true) }?.let { return it }
            ggufs.firstOrNull { it.rfilename.contains("Q4_K_S", true) || it.rfilename.contains("Q4_0", true) }?.let { return it }
            return ggufs.minByOrNull { if (it.effectiveSizeBytes > 0) it.effectiveSizeBytes else Long.MAX_VALUE }
        }
        siblings.firstOrNull { it.rfilename.endsWith(".litertlm", true) || it.rfilename.endsWith(".task", true) }?.let { return it }
        siblings.firstOrNull { it.rfilename.endsWith(".tflite", true) }?.let { return it }
        siblings.firstOrNull { it.rfilename.endsWith(".onnx", true) }?.let { return it }
        val safes = siblings.filter { it.rfilename.endsWith(".safetensors", true) }
        if (safes.isNotEmpty()) {
            return safes.minByOrNull { if (it.effectiveSizeBytes > 0) it.effectiveSizeBytes else Long.MAX_VALUE }
        }
        siblings.firstOrNull { it.isModelWeight }?.let { return it }
        return siblings.firstOrNull { it.rfilename.equals("config.json", true) } ?: siblings.first()
    }

    data class BundlePlan(
        val files: List<HfSibling>,
        val primaryFormat: String,
        val totalSizeBytes: Long,
        val hasMmproj: Boolean = false
    )

    private val shardRegex = Regex("""^(.*)-(\d{5})-of-(\d{5})(\.[^.]+)$""", RegexOption.IGNORE_CASE)

    fun isSetupConfigFile(rfilename: String): Boolean {
        val base = rfilename.substringAfterLast('/').lowercase()
        return base in setOf(
            "config.json",
            "generation_config.json",
            "tokenizer.json",
            "tokenizer_config.json",
            "tokenizer.model",
            "vocab.json",
            "vocab.txt",
            "merges.txt",
            "added_tokens.json",
            "special_tokens_map.json",
            "chat_template.json",
            "preprocessor_config.json",
            "processor_config.json",
            "model.safetensors.index.json",
            "pytorch_model.bin.index.json",
            "quantize_config.json",
            "sentencepiece.bpe.model",
            "spiece.model",
            "modules.json",
            "config_sentence_transformers.json"
        ) || base.endsWith(".index.json") || base.endsWith("tokenizer.json")
    }

    /**
     * When a selected weight file is part of a sharded set (e.g. model-00001-of-00004.gguf),
     * returns all shards belonging to that same prefix and extension.
     */
    fun selectShardGroup(candidates: List<HfSibling>, preferred: HfSibling): List<HfSibling> {
        val match = shardRegex.matchEntire(preferred.rfilename) ?: return listOf(preferred)
        val prefix = match.groupValues[1].lowercase()
        val ext = match.groupValues[4].lowercase()
        return candidates.filter { s ->
            val m = shardRegex.matchEntire(s.rfilename)
            m != null && m.groupValues[1].lowercase() == prefix && m.groupValues[4].lowercase() == ext
        }
    }

    /**
     * Builds a complete runnable bundle plan: config/tokenizer files, matching shard group,
     * and vision projectors (mmproj) for multimodal GGUF repos, or quantized ONNX files.
     */
    fun planCompleteBundle(siblings: List<HfSibling>, preferredWeightFile: String? = null): BundlePlan {
        if (siblings.isEmpty()) return BundlePlan(emptyList(), "Empty", 0L)
        val chosen = linkedMapOf<String, HfSibling>()
        siblings.filter { isSetupConfigFile(it.rfilename) }.forEach { chosen[it.rfilename] = it }

        val ggufs = siblings.filter { it.rfilename.endsWith(".gguf", true) }
        val mainGgufs = ggufs.filterNot { it.rfilename.contains("mmproj", true) }
        val mmprojs = ggufs.filter { it.rfilename.contains("mmproj", true) }
        val onnxFiles = siblings.filter {
            val l = it.rfilename.lowercase()
            l.endsWith(".onnx") || l.endsWith(".onnx_data")
        }
        val safetensors = siblings.filter { it.rfilename.endsWith(".safetensors", true) }

        val explicit = preferredWeightFile?.let { name -> siblings.firstOrNull { it.rfilename == name } }
        val format = when {
            explicit != null && explicit.rfilename.endsWith(".gguf", true) -> {
                selectShardGroup(mainGgufs, explicit).forEach { chosen[it.rfilename] = it }
                mmprojs.forEach { chosen[it.rfilename] = it }
                "GGUF"
            }
            explicit != null -> {
                selectShardGroup(siblings, explicit).forEach { chosen[it.rfilename] = it }
                explicit.formatLabel
            }
            onnxFiles.isNotEmpty() -> {
                val q4 = onnxFiles.filter { Regex("(^|[_.-])(q4|q4f16|int4)([_.-]|$)", RegexOption.IGNORE_CASE).containsMatchIn(it.rfilename) }
                val q8 = onnxFiles.filter { Regex("(^|[_.-])(quantized|q8|int8|uint8)([_.-]|$)", RegexOption.IGNORE_CASE).containsMatchIn(it.rfilename) }
                val pick = when {
                    onnxFiles.size <= 6 -> onnxFiles
                    q4.isNotEmpty() -> q4
                    q8.isNotEmpty() -> q8
                    else -> onnxFiles.filterNot { Regex("fp16|bnb4", RegexOption.IGNORE_CASE).containsMatchIn(it.rfilename) }
                }
                pick.forEach { chosen[it.rfilename] = it }
                siblings.filter { it.rfilename.startsWith("onnx/", true) && it.rfilename.endsWith(".json", true) }
                    .forEach { chosen[it.rfilename] = it }
                "ONNX"
            }
            mainGgufs.isNotEmpty() -> {
                val pref = pickBestOneTapFile(mainGgufs) ?: mainGgufs.first()
                selectShardGroup(mainGgufs, pref).forEach { chosen[it.rfilename] = it }
                mmprojs.forEach { chosen[it.rfilename] = it }
                "GGUF"
            }
            safetensors.isNotEmpty() -> {
                safetensors.forEach { chosen[it.rfilename] = it }
                "Safetensors"
            }
            else -> {
                val best = pickBestOneTapFile(siblings)
                if (best != null) {
                    chosen[best.rfilename] = best
                    best.formatLabel
                } else "Files"
            }
        }

        val list = chosen.values.toList()
        return BundlePlan(
            files = list,
            primaryFormat = format,
            totalSizeBytes = list.sumOf { it.effectiveSizeBytes },
            hasMmproj = list.any { it.rfilename.contains("mmproj", true) }
        )
    }
}
