package com.example.data.remote

import com.example.data.device.DeviceTelemetryMonitor
import com.example.data.local.KelvinDao
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadedModelEntity
import com.example.data.security.SecureKeyVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class ModelDownloadManager(
    private val dao: KelvinDao,
    private val keyVault: SecureKeyVault,
    private val telemetryMonitor: DeviceTelemetryMonitor,
    private val scope: CoroutineScope
) {
    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun startOneTapDownload(
        repoId: String,
        pipelineTag: String,
        lastModified: String,
        sibling: HfSibling,
        storageTier: String = "INTERNAL",
        onMessage: (String) -> Unit
    ) {
        val modelKey = "$repoId::${sibling.rfilename}"
        if (activeJobs.containsKey(modelKey)) {
            onMessage("Already downloading ${sibling.rfilename}")
            return
        }

        val targetDir = resolveStorageDir(storageTier)
        val safeName = sibling.rfilename.replace("/", "__")
        val finalFile = File(targetDir, "${repoId.replace("/", "__")}__$safeName")
        val tempFile = File(targetDir, "${finalFile.name}.part")
        val runtimeNote = buildRuntimeNote(sibling.formatLabel)

        val job = scope.launch(Dispatchers.IO) {
            var currentBytes = 0L
            try {
                dao.upsertDownloadedModel(
                    DownloadedModelEntity(
                        modelKey = modelKey,
                        repoId = repoId,
                        fileName = sibling.rfilename,
                        format = sibling.formatLabel,
                        pipelineTag = pipelineTag.ifBlank { "general" },
                        sizeBytes = sibling.effectiveSizeBytes,
                        progressBytes = 0L,
                        localPath = finalFile.absolutePath,
                        storageTier = storageTier,
                        sha256 = sibling.lfs?.oid.orEmpty(),
                        status = DownloadStatus.DOWNLOADING.name,
                        lastModified = lastModified,
                        runtimeNote = runtimeNote,
                        downloadedAt = System.currentTimeMillis()
                    )
                )

                val url = NetworkModule.buildHfDownloadUrl(repoId, sibling.rfilename)
                val reqBuilder = Request.Builder().url(url)
                val hfToken = keyVault.readHuggingFaceToken()
                if (!hfToken.isNullOrBlank()) {
                    reqBuilder.header("Authorization", "Bearer $hfToken")
                }

                NetworkModule.downloadClient.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        val hint = when (response.code) {
                            401, 403 -> "Gated or private repo. Add your Hugging Face token in Settings."
                            404 -> "File not found on main branch."
                            else -> "Download failed (HTTP ${response.code})."
                        }
                        throw IllegalStateException(hint)
                    }
                    val body = response.body ?: throw IllegalStateException("Empty download stream.")
                    val totalBytes = if (body.contentLength() > 0L) body.contentLength() else sibling.effectiveSizeBytes

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var lastDbUpdate = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                currentBytes += read
                                val now = System.currentTimeMillis()
                                if (now - lastDbUpdate > 350L) {
                                    lastDbUpdate = now
                                    dao.upsertDownloadedModel(
                                        DownloadedModelEntity(
                                            modelKey = modelKey,
                                            repoId = repoId,
                                            fileName = sibling.rfilename,
                                            format = sibling.formatLabel,
                                            pipelineTag = pipelineTag.ifBlank { "general" },
                                            sizeBytes = totalBytes,
                                            progressBytes = currentBytes,
                                            localPath = finalFile.absolutePath,
                                            storageTier = storageTier,
                                            sha256 = sibling.lfs?.oid.orEmpty(),
                                            status = DownloadStatus.DOWNLOADING.name,
                                            lastModified = lastModified,
                                            runtimeNote = runtimeNote
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if (finalFile.exists()) finalFile.delete()
                    tempFile.renameTo(finalFile)

                    val digest = if (finalFile.length() <= 50L * 1024 * 1024) computeSha256(finalFile) else sibling.lfs?.oid.orEmpty()
                    dao.upsertDownloadedModel(
                        DownloadedModelEntity(
                            modelKey = modelKey,
                            repoId = repoId,
                            fileName = sibling.rfilename,
                            format = sibling.formatLabel,
                            pipelineTag = pipelineTag.ifBlank { "general" },
                            sizeBytes = finalFile.length(),
                            progressBytes = finalFile.length(),
                            localPath = finalFile.absolutePath,
                            storageTier = storageTier,
                            sha256 = digest,
                            status = DownloadStatus.COMPLETED.name,
                            lastModified = lastModified,
                            runtimeNote = runtimeNote,
                            downloadedAt = System.currentTimeMillis()
                        )
                    )
                    onMessage("Downloaded ${sibling.rfilename}")
                }
            } catch (e: CancellationException) {
                tempFile.delete()
                dao.getDownloadedModel(modelKey)?.let {
                    dao.upsertDownloadedModel(it.copy(status = DownloadStatus.PAUSED.name, progressBytes = currentBytes))
                }
                throw e
            } catch (e: Exception) {
                tempFile.delete()
                dao.getDownloadedModel(modelKey)?.let {
                    dao.upsertDownloadedModel(
                        it.copy(
                            status = DownloadStatus.FAILED.name,
                            errorMessage = e.localizedMessage ?: "Download error"
                        )
                    )
                }
                onMessage(e.localizedMessage ?: "Download failed")
            } finally {
                activeJobs.remove(modelKey)
            }
        }
        activeJobs[modelKey] = job
    }

    fun cancelDownload(modelKey: String) {
        activeJobs[modelKey]?.cancel()
    }

    suspend fun deleteModel(modelKey: String) {
        cancelDownload(modelKey)
        dao.getDownloadedModel(modelKey)?.let { model ->
            runCatching { File(model.localPath).delete() }
            runCatching { File("${model.localPath}.part").delete() }
        }
        dao.deleteDownloadedModel(modelKey)
    }

    /**
     * Manual internal <-> external app-specific storage relocation (Q97).
     */
    suspend fun moveStorageTier(modelKey: String, targetTier: String): Result<String> {
        val model = dao.getDownloadedModel(modelKey)
            ?: return Result.failure(IllegalStateException("Model record not found."))
        if (model.storageTier == targetTier) return Result.success("Already in $targetTier storage.")
        val targetDir = if (targetTier == "EXTERNAL") {
            telemetryMonitor.getExternalModelsRoot()
                ?: return Result.failure(IllegalStateException("No external app storage available on this device."))
        } else {
            telemetryMonitor.getInternalModelsDir()
        }
        return runCatching {
            val src = File(model.localPath)
            val dst = File(targetDir, src.name)
            if (src.exists()) {
                src.copyTo(dst, overwrite = true)
                src.delete()
            }
            dao.upsertDownloadedModel(
                model.copy(localPath = dst.absolutePath, storageTier = targetTier)
            )
            "Moved to ${if (targetTier == "EXTERNAL") "external" else "internal"} storage."
        }
    }

    private fun resolveStorageDir(storageTier: String): File {
        if (storageTier == "EXTERNAL") {
            telemetryMonitor.getExternalModelsRoot()?.let { return it }
        }
        return telemetryMonitor.getInternalModelsDir()
    }

    private fun buildRuntimeNote(format: String): String = when (format) {
        "GGUF" -> "Stored on disk. Connect a local llama.cpp / Ollama endpoint in Settings to run chat inference."
        "LiteRT", "TFLite", "MediaPipe" -> "Stored on disk. Ready for inspection, hash check, or compatible LiteRT runtime."
        "ONNX" -> "Stored on disk. Ready for inspection, hash check, or ONNX runtime execution."
        "Safetensors" -> "Full weights stored on disk. Best served via a desktop/LAN server or HF Inference API."
        else -> "Stored on disk and kept until manually deleted."
    }

    private fun computeSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
