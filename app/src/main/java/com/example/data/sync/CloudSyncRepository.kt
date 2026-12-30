package com.example.data.sync

import android.content.Context
import com.example.data.local.KelvinDao
import com.example.data.local.KelvinPrefsState
import com.example.data.model.AdaptationProfileEntity
import com.example.data.model.AvoidListEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ConversationEntity
import com.example.data.model.MemoryEntity
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await

/**
 * Optional Google Sign-In Firestore cloud sync repository.
 * ALWAYS uses the named database from R.string.firestore_database_id.
 * Never syncs API keys, HF tokens, or large model binary weights.
 */
class CloudSyncRepository(
    private val dbProvider: () -> FirebaseFirestore?,
    private val dao: KelvinDao,
    private val userIdProvider: () -> String? = { currentFirebaseUserOrNull()?.uid }
) {
    constructor(db: FirebaseFirestore, dao: KelvinDao) : this(
        dbProvider = { db },
        dao = dao
    )

    constructor(context: Context, dao: KelvinDao) : this(
        dbProvider = { firebaseFirestoreOrNull(context.applicationContext) },
        dao = dao,
        userIdProvider = { currentFirebaseUserOrNull(context.applicationContext)?.uid }
    )

    private fun requireDatabase(): FirebaseFirestore =
        dbProvider() ?: throw IllegalStateException(
            "Cloud sync is unavailable in this build (Firebase is not configured). Your data remains safely on this device."
        )

    private fun requireUserId(): String =
        userIdProvider()?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Sign in with Google before syncing with the cloud.")

    suspend fun pushSnapshot(prefs: KelvinPrefsState): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val rootPath = "users/$uid"
        return try {
            val db = requireDatabase()
            val conversations = dao.observeConversations().first()
            var syncedCount = 0

            for (conv in conversations.take(30)) {
                val safeId = sanitizeDocId(conv.id)
                val convRef = db.collection("users").document(uid)
                    .collection("conversations").document(safeId)
                val existing = convRef.get().await()
                if (existing.exists()) {
                    convRef.update(
                        mapOf(
                            "title" to conv.title.take(200).ifBlank { "Conversation" },
                            "mode" to conv.mode,
                            "activeModelId" to conv.activeModelId.take(240),
                            "separateTab" to conv.separateTab,
                            "contextPooled" to conv.contextPooled,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    convRef.set(
                        mapOf(
                            "userId" to uid,
                            "title" to conv.title.take(200).ifBlank { "Conversation" },
                            "mode" to conv.mode,
                            "activeModelId" to conv.activeModelId.take(240),
                            "separateTab" to conv.separateTab,
                            "contextPooled" to conv.contextPooled,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                syncedCount++

                val messages = dao.getMessagesForConversation(conv.id).takeLast(50)
                for (msg in messages) {
                    val msgRef = convRef.collection("messages").document(sanitizeDocId(msg.id))
                    val msgSnap = msgRef.get().await()
                    if (!msgSnap.exists()) {
                        msgRef.set(
                            mapOf(
                                "userId" to uid,
                                "conversationId" to safeId,
                                "role" to msg.role,
                                "content" to msg.content.take(32000),
                                "modelLabel" to msg.modelLabel.take(200),
                                "executionMode" to msg.executionMode,
                                "status" to msg.status,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            val memories = dao.observeMemories().first().take(50)
            for (mem in memories) {
                val memRef = db.collection("users").document(uid)
                    .collection("memories").document(sanitizeDocId(mem.id))
                val exists = memRef.get().await().exists()
                val basePayload = mutableMapOf<String, Any?>(
                    "sourceConversationId" to mem.sourceConversationId?.let { sanitizeDocId(it) },
                    "summary" to mem.summary.take(4000).ifBlank { "Memory" },
                    "compressed" to mem.compressed,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                if (exists) {
                    memRef.update(basePayload).await()
                } else {
                    memRef.set(
                        basePayload + mapOf(
                            "userId" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val avoids = dao.observeAvoidList().first().take(50)
            for (entry in avoids) {
                val ref = db.collection("users").document(uid)
                    .collection("avoid_list").document(sanitizeDocId(entry.id))
                if (!ref.get().await().exists()) {
                    ref.set(
                        mapOf(
                            "userId" to uid,
                            "mistakeSummary" to entry.mistakeSummary.take(500).ifBlank { "Issue" },
                            "cause" to entry.cause.take(1000),
                            "resolution" to entry.resolution.take(1000),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val prefRef = db.collection("users").document(uid).collection("preferences").document("default")
            val prefData = mapOf(
                "defaultExecutionMode" to prefs.defaultExecutionMode.name,
                "progressVerbosity" to prefs.progressVerbosity.name,
                "contextPooled" to prefs.contextPooled,
                "storageThresholdPercent" to prefs.storageThresholdPercent,
                "orchestratorModelId" to prefs.orchestratorModelId.take(240),
                "autoModelUpdates" to prefs.autoModelUpdates,
                "skipUnrestrictedConfirm" to prefs.skipUnrestrictedConfirm,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (prefRef.get().await().exists()) {
                prefRef.update(prefData).await()
            } else {
                prefRef.set(prefData + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            }

            dao.observeAdaptation().first()?.let { adapt ->
                val adaptRef = db.collection("users").document(uid)
                    .collection("adaptations").document("device_default")
                val adaptData = mapOf(
                    "phoneModelLabel" to adapt.phoneModelLabel.take(120),
                    "optimizationGoal" to adapt.optimizationGoal,
                    "layoutDensity" to adapt.layoutDensity,
                    "themePosture" to adapt.themePosture,
                    "notes" to adapt.notes.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (adaptRef.get().await().exists()) {
                    adaptRef.update(adaptData).await()
                } else {
                    adaptRef.set(adaptData + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
                }
            }

            Result.success("Synced $syncedCount conversations & preferences to your private cloud.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, rootPath)
            Result.failure(e)
        }
    }

    suspend fun pullSnapshot(): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val rootPath = "users/$uid/conversations"
        return try {
            val db = requireDatabase()
            val convSnap = db.collection("users").document(uid).collection("conversations").get().await()
            var pulled = 0
            for (doc in convSnap.documents) {
                val conv = ConversationEntity(
                    id = doc.id,
                    title = doc.getString("title") ?: "Conversation",
                    mode = doc.getString("mode") ?: "CHAT",
                    activeModelId = doc.getString("activeModelId") ?: "local:unconfigured",
                    separateTab = doc.getBoolean("separateTab") ?: false,
                    contextPooled = doc.getBoolean("contextPooled") ?: true
                )
                dao.upsertConversation(conv)
                pulled++

                val msgSnap = doc.reference.collection("messages").get().await()
                for (mDoc in msgSnap.documents) {
                    dao.upsertMessage(
                        ChatMessageEntity(
                            id = mDoc.id,
                            conversationId = doc.id,
                            role = mDoc.getString("role") ?: "USER",
                            content = mDoc.getString("content") ?: "",
                            modelLabel = mDoc.getString("modelLabel") ?: "Kelvin",
                            executionMode = mDoc.getString("executionMode") ?: "SAFE",
                            status = mDoc.getString("status") ?: "SENT"
                        )
                    )
                }
            }

            val memSnap = db.collection("users").document(uid).collection("memories").get().await()
            for (doc in memSnap.documents) {
                dao.upsertMemory(
                    MemoryEntity(
                        id = doc.id,
                        sourceConversationId = doc.getString("sourceConversationId"),
                        summary = doc.getString("summary") ?: "",
                        compressed = doc.getBoolean("compressed") ?: false
                    )
                )
            }

            val avoidSnap = db.collection("users").document(uid).collection("avoid_list").get().await()
            for (doc in avoidSnap.documents) {
                dao.upsertAvoidEntry(
                    AvoidListEntity(
                        id = doc.id,
                        mistakeSummary = doc.getString("mistakeSummary") ?: "",
                        cause = doc.getString("cause") ?: "",
                        resolution = doc.getString("resolution") ?: ""
                    )
                )
            }

            val adaptDoc = db.collection("users").document(uid).collection("adaptations").document("device_default").get().await()
            if (adaptDoc.exists()) {
                dao.upsertAdaptation(
                    AdaptationProfileEntity(
                        id = "device_default",
                        phoneModelLabel = adaptDoc.getString("phoneModelLabel") ?: "",
                        optimizationGoal = adaptDoc.getString("optimizationGoal") ?: "BALANCED",
                        layoutDensity = adaptDoc.getString("layoutDensity") ?: "AIRY",
                        themePosture = adaptDoc.getString("themePosture") ?: "SYSTEM",
                        notes = adaptDoc.getString("notes") ?: ""
                    )
                )
            }

            Result.success("Restored $pulled conversations from your private cloud.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, rootPath)
            Result.failure(e)
        }
    }

    private fun sanitizeDocId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "doc_default" }
}
