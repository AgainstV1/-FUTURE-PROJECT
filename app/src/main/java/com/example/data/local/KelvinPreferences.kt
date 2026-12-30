package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ExecutionMode
import com.example.data.model.ProgressVerbosity
import com.example.data.model.safeEnum
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.kelvinDataStore by preferencesDataStore(name = "kelvin_preferences")

data class KelvinPrefsState(
    val onboardingModeChosen: Boolean = false,
    val defaultExecutionMode: ExecutionMode = ExecutionMode.SAFE,
    val persistentModeEnabled: Boolean = false,
    val skipUnrestrictedConfirm: Boolean = false,
    val agentEnabled: Boolean = true,
    val progressVerbosity: ProgressVerbosity = ProgressVerbosity.MINIMAL,
    val contextPooled: Boolean = true,
    val storageThresholdPercent: Int = 75,
    val orchestratorModelId: String = "local:auto",
    val autoModelUpdates: Boolean = false,
    val maxConcurrentAgents: Int = 2,
    val adaptiveLearningEnabled: Boolean = true,
    val cloudSyncEnabled: Boolean = false
)

class KelvinPreferences(private val context: Context) {
    private object Keys {
        val ONBOARDING_MODE_CHOSEN = booleanPreferencesKey("onboarding_mode_chosen")
        val DEFAULT_EXECUTION_MODE = stringPreferencesKey("default_execution_mode")
        val PERSISTENT_MODE = booleanPreferencesKey("persistent_mode")
        val SKIP_UNRESTRICTED_CONFIRM = booleanPreferencesKey("skip_unrestricted_confirm")
        val AGENT_ENABLED = booleanPreferencesKey("agent_enabled")
        val PROGRESS_VERBOSITY = stringPreferencesKey("progress_verbosity")
        val CONTEXT_POOLED = booleanPreferencesKey("context_pooled")
        val STORAGE_THRESHOLD = intPreferencesKey("storage_threshold_percent")
        val ORCHESTRATOR_MODEL_ID = stringPreferencesKey("orchestrator_model_id")
        val AUTO_MODEL_UPDATES = booleanPreferencesKey("auto_model_updates")
        val MAX_CONCURRENT_AGENTS = intPreferencesKey("max_concurrent_agents")
        val ADAPTIVE_LEARNING = booleanPreferencesKey("adaptive_learning_enabled")
        val CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
    }

    val state: Flow<KelvinPrefsState> = context.kelvinDataStore.data.map { p ->
        KelvinPrefsState(
            onboardingModeChosen = p[Keys.ONBOARDING_MODE_CHOSEN] ?: false,
            defaultExecutionMode = safeEnum(p[Keys.DEFAULT_EXECUTION_MODE], ExecutionMode.SAFE),
            persistentModeEnabled = p[Keys.PERSISTENT_MODE] ?: false,
            skipUnrestrictedConfirm = p[Keys.SKIP_UNRESTRICTED_CONFIRM] ?: false,
            agentEnabled = p[Keys.AGENT_ENABLED] ?: true,
            progressVerbosity = safeEnum(p[Keys.PROGRESS_VERBOSITY], ProgressVerbosity.MINIMAL),
            contextPooled = p[Keys.CONTEXT_POOLED] ?: true,
            storageThresholdPercent = (p[Keys.STORAGE_THRESHOLD] ?: 75).coerceIn(25, 98),
            orchestratorModelId = p[Keys.ORCHESTRATOR_MODEL_ID] ?: "local:auto",
            autoModelUpdates = p[Keys.AUTO_MODEL_UPDATES] ?: false,
            maxConcurrentAgents = (p[Keys.MAX_CONCURRENT_AGENTS] ?: 2).coerceIn(1, 6),
            adaptiveLearningEnabled = p[Keys.ADAPTIVE_LEARNING] ?: true,
            cloudSyncEnabled = p[Keys.CLOUD_SYNC_ENABLED] ?: false
        )
    }

    suspend fun setDefaultExecutionMode(mode: ExecutionMode, markChosen: Boolean = true) {
        context.kelvinDataStore.edit {
            it[Keys.DEFAULT_EXECUTION_MODE] = mode.name
            if (markChosen) it[Keys.ONBOARDING_MODE_CHOSEN] = true
            if (mode != ExecutionMode.UNRESTRICTED) it[Keys.PERSISTENT_MODE] = false
        }
    }

    suspend fun setPersistentMode(enabled: Boolean) {
        context.kelvinDataStore.edit { it[Keys.PERSISTENT_MODE] = enabled }
    }

    suspend fun setSkipUnrestrictedConfirm(skip: Boolean) {
        context.kelvinDataStore.edit { it[Keys.SKIP_UNRESTRICTED_CONFIRM] = skip }
    }

    suspend fun setAgentEnabled(enabled: Boolean) {
        context.kelvinDataStore.edit { it[Keys.AGENT_ENABLED] = enabled }
    }

    suspend fun setProgressVerbosity(verbosity: ProgressVerbosity) {
        context.kelvinDataStore.edit { it[Keys.PROGRESS_VERBOSITY] = verbosity.name }
    }

    suspend fun setContextPooled(pooled: Boolean) {
        context.kelvinDataStore.edit { it[Keys.CONTEXT_POOLED] = pooled }
    }

    suspend fun setStorageThreshold(percent: Int) {
        context.kelvinDataStore.edit { it[Keys.STORAGE_THRESHOLD] = percent.coerceIn(25, 98) }
    }

    suspend fun setOrchestratorModelId(modelId: String) {
        context.kelvinDataStore.edit { it[Keys.ORCHESTRATOR_MODEL_ID] = modelId }
    }

    suspend fun setAutoModelUpdates(enabled: Boolean) {
        context.kelvinDataStore.edit { it[Keys.AUTO_MODEL_UPDATES] = enabled }
    }

    suspend fun setMaxConcurrentAgents(count: Int) {
        context.kelvinDataStore.edit { it[Keys.MAX_CONCURRENT_AGENTS] = count.coerceIn(1, 6) }
    }

    suspend fun setAdaptiveLearning(enabled: Boolean) {
        context.kelvinDataStore.edit { it[Keys.ADAPTIVE_LEARNING] = enabled }
    }

    suspend fun setCloudSyncEnabled(enabled: Boolean) {
        context.kelvinDataStore.edit { it[Keys.CLOUD_SYNC_ENABLED] = enabled }
    }
}
