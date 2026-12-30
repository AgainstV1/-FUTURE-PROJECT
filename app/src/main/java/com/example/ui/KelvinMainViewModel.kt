package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.device.DeviceTelemetry
import com.example.data.local.KelvinPrefsState
import com.example.data.localai.LocalModelEngine
import com.example.data.localai.LocalModelServer
import com.example.data.localai.LocalModelService
import com.example.data.localai.LocalModelState
import com.example.data.localai.LocalRuntimeRegistry
import com.example.data.model.AdaptationProfileEntity
import com.example.data.model.AgentActivityLogEntity
import com.example.data.model.AgentTaskEntity
import com.example.data.model.AgentTaskStatus
import com.example.data.model.AvoidListEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ConversationEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadedModelEntity
import com.example.data.model.ExecutionMode
import com.example.data.model.LayoutDensity
import com.example.data.model.MemoryEntity
import com.example.data.model.MessageRole
import com.example.data.model.MessageStatus
import com.example.data.model.OptimizationGoal
import com.example.data.model.ProgressVerbosity
import com.example.data.model.ProviderConfigEntity
import com.example.data.model.ProviderType
import com.example.data.model.SelectableModel
import com.example.data.model.ThemePosture
import com.example.data.model.WorkspaceMode
import com.example.data.model.safeEnum
import com.example.data.remote.ConnectionTestResult
import com.example.data.remote.GitHubRepoItem
import com.example.data.remote.InferenceResult
import com.example.data.remote.NetworkModule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PendingSafeApproval(
    val promptText: String,
    val isGoalTask: Boolean,
    val explanation: String
)

data class PendingOutageState(
    val modelLabel: String,
    val message: String,
    val lastPrompt: String
)

data class CommunityUiState(
    val loading: Boolean = false,
    val repos: List<GitHubRepoItem> = emptyList(),
    val error: String? = null
)

class KelvinMainViewModel(
    val container: KelvinAppContainer
) : ViewModel() {

    private val dao = container.dao
    private val prefsStore = container.preferences

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val prefs: StateFlow<KelvinPrefsState> = prefsStore.state.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = KelvinPrefsState()
    )

    val conversations: StateFlow<List<ConversationEntity>> = dao.observeConversations().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _activeConversationId = MutableStateFlow("conv_default")
    val activeConversationId: StateFlow<String> = _activeConversationId.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<ChatMessageEntity>> = _activeConversationId
        .flatMapLatest { id -> if (id.isBlank()) flowOf(emptyList()) else dao.observeMessages(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val providers: StateFlow<List<ProviderConfigEntity>> = dao.observeProviders().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val memories: StateFlow<List<MemoryEntity>> = dao.observeMemories().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val activityLogs: StateFlow<List<AgentActivityLogEntity>> = dao.observeActivityLogs().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val tasks: StateFlow<List<AgentTaskEntity>> = dao.observeTasks().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val avoidList: StateFlow<List<AvoidListEntity>> = dao.observeAvoidList().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val adaptationProfile: StateFlow<AdaptationProfileEntity> = dao.observeAdaptation()
        .combine(flowOf(Unit)) { entity, _ ->
            entity ?: defaultAdaptation()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), defaultAdaptation())

    val selectableModels: StateFlow<List<SelectableModel>> = combine(
        providers,
        dao.observeDownloadedModels()
    ) { provs, downloaded ->
        val list = mutableListOf<SelectableModel>()

        // 1. Every downloaded model record — the only thing a local user needs to pick.
        //    Records that are still downloading, paused, failed or not runnable stay
        //    visible with their state instead of silently vanishing from the picker.
        downloaded.forEach { m ->
            val runnable = LocalRuntimeRegistry.isRunnable(m.format, m.localPath)
            val statusLabel = when {
                m.status == DownloadStatus.COMPLETED.name && runnable -> "On device"
                m.status == DownloadStatus.COMPLETED.name -> "Can't run"
                m.status == DownloadStatus.DOWNLOADING.name -> "Downloading"
                m.status == DownloadStatus.PAUSED.name -> "Paused"
                m.status == DownloadStatus.FAILED.name -> "Failed"
                else -> m.status.lowercase()
            }
            list.add(
                SelectableModel(
                    id = "downloaded:${m.modelKey}",
                    label = m.repoId.substringAfter("/"),
                    subtitle = "${m.fileName} · ${m.format}",
                    isLocal = true,
                    isDownloadedFile = true,
                    runtimeStatus = statusLabel
                )
            )
        }

        // 2. Cloud APIs — optional, shown under a fold-out in the picker.
        //    The loopback "Local Server" provider is not listed: local models are the
        //    downloaded ones above and llama.cpp runs behind the scenes.
        provs.filter { it.enabled }.forEach { p ->
            val type = safeEnum(p.providerType, ProviderType.LOCAL_OPENAI)
            if (type == ProviderType.LOCAL_OPENAI) return@forEach
            val keyReady = container.keyVault.hasSecret(p.id) ||
                (type == ProviderType.HUGGINGFACE && container.keyVault.hasHuggingFaceToken())
            val customBase = p.baseUrl.trim().trimEnd('/').isNotBlank() &&
                p.baseUrl.trim().trimEnd('/') != type.defaultBaseUrl.trimEnd('/')
            val isProxy = type == ProviderType.OPENROUTER || type == ProviderType.HUGGINGFACE || customBase
            list.add(
                SelectableModel(
                    id = "provider:${p.id}",
                    label = p.displayName,
                    subtitle = "${p.defaultModelId} · ${p.baseUrl}",
                    isLocal = false,
                    providerConfigId = p.id,
                    apiModelName = p.defaultModelId,
                    runtimeStatus = if (keyReady) (if (isProxy) "Proxy" else "Direct") else "Needs API key",
                    baseUrl = p.baseUrl,
                    isProxy = isProxy,
                    isApiProvider = true
                )
            )
        }

        if (list.isEmpty()) {
            list.add(
                SelectableModel(
                    id = "local:unconfigured",
                    label = "Choose a model",
                    subtitle = "Download a model from Models, or add an API key in Settings",
                    isLocal = true,
                    runtimeStatus = "Setup needed"
                )
            )
        }
        list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedModelId = MutableStateFlow("local:unconfigured")
    val selectedModelId: StateFlow<String> = _selectedModelId.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _pendingSafeApproval = MutableStateFlow<PendingSafeApproval?>(null)
    val pendingSafeApproval: StateFlow<PendingSafeApproval?> = _pendingSafeApproval.asStateFlow()

    private val _pendingOutage = MutableStateFlow<PendingOutageState?>(null)
    val pendingOutage: StateFlow<PendingOutageState?> = _pendingOutage.asStateFlow()

    private val _telemetry = MutableStateFlow(container.telemetryMonitor.snapshot())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _communityState = MutableStateFlow(CommunityUiState())
    val communityState: StateFlow<CommunityUiState> = _communityState.asStateFlow()

    private val _syncBusy = MutableStateFlow(false)
    val syncBusy: StateFlow<Boolean> = _syncBusy.asStateFlow()

    private val _testingProviderId = MutableStateFlow<String?>(null)
    val testingProviderId: StateFlow<String?> = _testingProviderId.asStateFlow()

    private val _providerTestResults = MutableStateFlow<Map<String, ConnectionTestResult>>(emptyMap())
    val providerTestResults: StateFlow<Map<String, ConnectionTestResult>> = _providerTestResults.asStateFlow()

    private val _pendingDeleteConvMemories = MutableStateFlow<Pair<ConversationEntity, Int>?>(null)
    val pendingDeleteConvMemories: StateFlow<Pair<ConversationEntity, Int>?> = _pendingDeleteConvMemories.asStateFlow()

    val modelsViewModel = KelvinModelsViewModel(container) { emitToast(it) }

    val sandboxViewModel = KelvinSandboxViewModel(
        container = container,
        getActiveModel = { selectableModels.value.firstOrNull { it.id == _selectedModelId.value } },
        getExecutionMode = { prefs.value.defaultExecutionMode },
        logAction = { type, description, reversible -> logAction(type, description, reversible, taskId = "sandbox") },
        onToast = { emitToast(it) }
    )

    init {
        viewModelScope.launch {
            ensureDefaultsSeeded()
            val firstConv = dao.observeConversations().first().firstOrNull()
            val resolved = resolveModelId(firstConv?.activeModelId)
            if (firstConv != null) {
                _activeConversationId.value = firstConv.id
                if (firstConv.activeModelId != resolved) {
                    dao.upsertConversation(firstConv.copy(activeModelId = resolved))
                }
            }
            _selectedModelId.value = resolved
            refreshCommunityHub("gguf llm mobile")
        }
        // A model just finished downloading: pick it if nothing valid is selected yet.
        viewModelScope.launch {
            dao.observeDownloadedModels().collect { models ->
                val current = _selectedModelId.value
                val stale = current == "local:unconfigured" ||
                    current.startsWith("provider:prov_ollama") ||
                    current.startsWith("downloaded:") && models.none { "downloaded:${it.modelKey}" == current && it.status == DownloadStatus.COMPLETED.name }
                if (stale) {
                    val candidate = models.firstOrNull {
                        it.status == DownloadStatus.COMPLETED.name && LocalRuntimeRegistry.isRunnable(it.format, it.localPath)
                    }
                    if (candidate != null) selectModel("downloaded:${candidate.modelKey}")
                }
            }
        }
    }

    /**
     * Keeps the user's own choice when it still exists, otherwise falls back to a
     * downloaded model that can run on this device.
     */
    private suspend fun resolveModelId(saved: String?): String {
        val downloaded = dao.observeDownloadedModels().first()
        val providers = dao.observeProviders().first()
        val savedUsable = when {
            saved.isNullOrBlank() -> false
            saved == "local:unconfigured" -> false
            saved.startsWith("downloaded:") -> downloaded.any {
                "downloaded:${it.modelKey}" == saved && it.status == DownloadStatus.COMPLETED.name
            }
            saved.startsWith("provider:") -> {
                val provider = providers.firstOrNull { "provider:${it.id}" == saved }
                provider != null && safeEnum(provider.providerType, ProviderType.LOCAL_OPENAI) != ProviderType.LOCAL_OPENAI
            }
            else -> false
        }
        if (savedUsable) return saved!!
        val local = downloaded.firstOrNull {
            it.status == DownloadStatus.COMPLETED.name && LocalRuntimeRegistry.isRunnable(it.format, it.localPath)
        }
        if (local != null) return "downloaded:${local.modelKey}"
        return "local:unconfigured"
    }

    private fun defaultAdaptation(): AdaptationProfileEntity {
        val t = container.telemetryMonitor.snapshot()
        return AdaptationProfileEntity(
            id = "device_default",
            phoneModelLabel = "${t.manufacturer} ${t.model}",
            optimizationGoal = OptimizationGoal.BALANCED.name,
            layoutDensity = LayoutDensity.AIRY.name,
            themePosture = ThemePosture.SYSTEM.name,
            notes = "Calm warm defaults tuned to ${t.manufacturer} ${t.model}."
        )
    }

    private suspend fun ensureDefaultsSeeded() {
        if (dao.getConversation("conv_default") == null) {
            dao.upsertConversation(
                ConversationEntity(
                    id = "conv_default",
                    title = "Main Workspace",
                    mode = WorkspaceMode.CHAT.name,
                    activeModelId = "local:unconfigured"
                )
            )
        }
        val existingProviders = dao.observeProviders().first()
        if (existingProviders.isEmpty()) {
            listOf(
                ProviderConfigEntity(
                    id = "prov_hf",
                    providerType = ProviderType.HUGGINGFACE.name,
                    displayName = "Hugging Face Router",
                    baseUrl = ProviderType.HUGGINGFACE.defaultBaseUrl,
                    defaultModelId = "Qwen/Qwen2.5-7B-Instruct",
                    enabled = true
                ),
                ProviderConfigEntity(
                    id = "prov_gemini",
                    providerType = ProviderType.GEMINI.name,
                    displayName = "Google Gemini (BYOK)",
                    baseUrl = ProviderType.GEMINI.defaultBaseUrl,
                    defaultModelId = "gemini-2.5-flash",
                    enabled = true
                ),
                ProviderConfigEntity(
                    id = "prov_openai",
                    providerType = ProviderType.OPENAI.name,
                    displayName = "OpenAI (BYOK)",
                    baseUrl = ProviderType.OPENAI.defaultBaseUrl,
                    defaultModelId = "gpt-4o-mini",
                    enabled = true
                ),
                ProviderConfigEntity(
                    id = "prov_anthropic",
                    providerType = ProviderType.ANTHROPIC.name,
                    displayName = "Anthropic Claude (BYOK)",
                    baseUrl = ProviderType.ANTHROPIC.defaultBaseUrl,
                    defaultModelId = "claude-3-5-sonnet-latest",
                    enabled = true
                )
            ).forEach { dao.upsertProvider(it) }
        }
        if (dao.observeAdaptation().first() == null) {
            dao.upsertAdaptation(defaultAdaptation())
        }
    }

    fun emitToast(message: String) {
        _toastMessage.value = message
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun refreshTelemetry() {
        _telemetry.value = container.telemetryMonitor.snapshot()
        modelsViewModel.refreshTelemetry()
    }

    fun selectModel(modelId: String) {
        _selectedModelId.value = modelId
        viewModelScope.launch {
            dao.getConversation(_activeConversationId.value)?.let {
                dao.upsertConversation(it.copy(activeModelId = modelId, updatedAt = System.currentTimeMillis()))
            }
            val label = selectableModels.value.firstOrNull { it.id == modelId }?.label ?: modelId
            logAction("MODEL_SELECT", "Switched responding model manually to $label", reversible = false)
            _pendingOutage.value = null
            if (modelId.startsWith("downloaded:")) {
                startLocalModelFor(modelId.removePrefix("downloaded:"))
            }
        }
    }

    /** Launches Kelvin's background local-model service for a downloaded model record. */
    private suspend fun startLocalModelFor(modelKey: String) {
        val record = dao.getDownloadedModel(modelKey) ?: return
        if (record.status != DownloadStatus.COMPLETED.name) return
        if (LocalRuntimeRegistry.runtimeFor(record.format, record.localPath) == null) {
            emitToast(LocalRuntimeRegistry.unsupportedReason(record.format))
            return
        }
        LocalModelService.start(container.appContext, record.modelKey)
    }

    private suspend fun postLocalNote(convId: String, modelLabel: String, mode: ExecutionMode, note: String) {
        dao.upsertMessage(
            ChatMessageEntity(
                id = "msg_${UUID.randomUUID().toString().take(8)}",
                conversationId = convId,
                role = MessageRole.AGENT.name,
                content = note,
                modelLabel = modelLabel,
                executionMode = mode.name,
                status = MessageStatus.PAUSED.name
            )
        )
    }

    fun openNewConversation(mode: WorkspaceMode, separateTab: Boolean) {
        viewModelScope.launch {
            val id = "conv_${UUID.randomUUID().toString().take(8)}"
            val title = when (mode) {
                WorkspaceMode.CHAT -> "New Chat"
                WorkspaceMode.GENERATIVE -> if (separateTab) "Generative Session" else "Generative Studio"
                WorkspaceMode.CODING -> if (separateTab) "Kelvin Code Session" else "Kelvin Code"
            }
            val entity = ConversationEntity(
                id = id,
                title = title,
                mode = mode.name,
                activeModelId = _selectedModelId.value,
                separateTab = separateTab,
                contextPooled = prefs.value.contextPooled
            )
            dao.upsertConversation(entity)
            _activeConversationId.value = id
            emitToast("Opened $title")
        }
    }

    fun selectConversation(id: String) {
        _activeConversationId.value = id
        viewModelScope.launch {
            dao.getConversation(id)?.let { _selectedModelId.value = it.activeModelId }
        }
    }

    fun requestDeleteConversation(conv: ConversationEntity) {
        viewModelScope.launch {
            val memCount = dao.countMemoriesForConversation(conv.id)
            if (memCount > 0) {
                _pendingDeleteConvMemories.value = conv to memCount
            } else {
                executeDeleteConversation(conv, deleteDerivedMemories = false)
            }
        }
    }

    fun confirmDeleteConversation(deleteDerivedMemories: Boolean) {
        val pair = _pendingDeleteConvMemories.value ?: return
        _pendingDeleteConvMemories.value = null
        viewModelScope.launch {
            executeDeleteConversation(pair.first, deleteDerivedMemories)
        }
    }

    fun dismissDeleteConversationDialog() {
        _pendingDeleteConvMemories.value = null
    }

    private suspend fun executeDeleteConversation(conv: ConversationEntity, deleteDerivedMemories: Boolean) {
        dao.deleteMessagesForConversation(conv.id)
        if (deleteDerivedMemories) {
            dao.deleteMemoriesForConversation(conv.id)
        }
        dao.deleteConversation(conv.id)
        val remaining = dao.observeConversations().first()
        if (remaining.isEmpty()) {
            ensureDefaultsSeeded()
            _activeConversationId.value = "conv_default"
        } else if (_activeConversationId.value == conv.id) {
            _activeConversationId.value = remaining.first().id
        }
        emitToast(if (deleteDerivedMemories) "Deleted chat & derived memories" else "Deleted chat (memories kept)")
    }

    fun sendPrompt(rawText: String) {
        val text = rawText.trim()
        if (text.isBlank()) return
        val isGoal = text.startsWith("/goal ") || text.equals("/goal", ignoreCase = true)
        val mode = prefs.value.defaultExecutionMode

        if (prefs.value.agentEnabled && mode == ExecutionMode.SAFE && isGoal) {
            _pendingSafeApproval.value = PendingSafeApproval(
                promptText = text,
                isGoalTask = true,
                explanation = "Safe mode asks before running a multi-step /goal task. Kelvin will save checkpoints and log every step."
            )
            return
        }
        dispatchMessage(text, isGoal)
    }

    fun approveSafePrompt() {
        val pending = _pendingSafeApproval.value ?: return
        _pendingSafeApproval.value = null
        dispatchMessage(pending.promptText, pending.isGoalTask)
    }

    fun dismissSafePrompt() {
        _pendingSafeApproval.value = null
    }

    fun retryOutagePrompt() {
        val outage = _pendingOutage.value ?: return
        _pendingOutage.value = null
        dispatchMessage(outage.lastPrompt, outage.lastPrompt.startsWith("/goal"))
    }

    fun dismissOutage() {
        _pendingOutage.value = null
    }

    private fun dispatchMessage(text: String, isGoal: Boolean) {
        viewModelScope.launch {
            val t = container.telemetryMonitor.snapshot()
            _telemetry.value = t
            val threshold = prefs.value.storageThresholdPercent
            if (t.internalUsedPercent >= threshold) {
                logAvoidEntry(
                    "Storage reached ${t.internalUsedPercent}% (threshold $threshold%)",
                    "On-device storage exceeded configured safety limit",
                    "Paused heavy local operations at checkpoint; free space or adjust cutoff in Settings."
                )
            }

            val convId = _activeConversationId.value
            val currentModel = selectableModels.value.firstOrNull { it.id == _selectedModelId.value }
            val modelLabel = currentModel?.label ?: "Unconfigured"
            val mode = prefs.value.defaultExecutionMode

            val userMsg = ChatMessageEntity(
                id = "msg_${UUID.randomUUID().toString().take(8)}",
                conversationId = convId,
                role = MessageRole.USER.name,
                content = text,
                modelLabel = "You",
                executionMode = mode.name
            )
            dao.upsertMessage(userMsg)
            dao.getConversation(convId)?.let { conv ->
                val newTitle = if (conv.title == "Main Workspace" || conv.title == "New Chat") {
                    text.removePrefix("/goal").trim().take(36).ifBlank { conv.title }
                } else conv.title
                dao.upsertConversation(conv.copy(title = newTitle, updatedAt = System.currentTimeMillis()))
            }

            val taskId = if (isGoal && prefs.value.agentEnabled) {
                val id = "task_${UUID.randomUUID().toString().take(8)}"
                dao.upsertTask(
                    AgentTaskEntity(
                        id = id,
                        goal = text.removePrefix("/goal").trim().ifBlank { "Autonomous task" },
                        status = AgentTaskStatus.ACTIVE.name,
                        priority = 1,
                        protectedFlag = currentModel?.isLocal == false,
                        cloudTask = currentModel?.isLocal == false,
                        assignedModelId = currentModel?.id.orEmpty()
                    )
                )
                id
            } else "chat_turn"

            logAction("PROMPT_SENT", "Sent message to $modelLabel in ${mode.label} mode", reversible = true, taskId = taskId)

            // Decide what answers this turn: a downloaded model on this device, or an API provider.
            val providerConfig = currentModel?.providerConfigId?.let { dao.getProvider(it) }
            val providerType = providerConfig?.let { safeEnum(it.providerType, ProviderType.LOCAL_OPENAI) }
            val wantsLocalModel = currentModel == null ||
                currentModel.isDownloadedFile ||
                currentModel.providerConfigId == null ||
                providerConfig == null ||
                providerType == ProviderType.LOCAL_OPENAI

            var localRecord: DownloadedModelEntity? = null
            if (wantsLocalModel) {
                val downloaded = dao.observeDownloadedModels().first()
                val wantedKey = if (currentModel != null && currentModel.isDownloadedFile) currentModel.id.removePrefix("downloaded:") else null
                val record = wantedKey?.let { key -> downloaded.firstOrNull { it.modelKey == key } }
                    ?: downloaded.firstOrNull {
                        it.status == DownloadStatus.COMPLETED.name && LocalRuntimeRegistry.isRunnable(it.format, it.localPath)
                    }
                if (record == null) {
                    postLocalNote(
                        convId, modelLabel, mode,
                        "No model is downloaded yet. Open **Models**, download a GGUF or LiteRT model, then pick it here."
                    )
                    return@launch
                }
                if (record.status != DownloadStatus.COMPLETED.name) {
                    val what = when (record.status) {
                        DownloadStatus.FAILED.name -> "failed to download — open Models and download it again"
                        DownloadStatus.PAUSED.name -> "is paused — resume it in Models"
                        else -> "is still downloading — wait for it to finish"
                    }
                    postLocalNote(convId, modelLabel, mode, "**${record.repoId.substringAfter('/')}** $what.")
                    return@launch
                }
                if (LocalRuntimeRegistry.runtimeFor(record.format, record.localPath) == null) {
                    postLocalNote(
                        convId, modelLabel, mode,
                        "**${record.repoId.substringAfter('/')}** (${record.format}) cannot run on this device. ${LocalRuntimeRegistry.unsupportedReason(record.format)}"
                    )
                    return@launch
                }
                // Start the background service, then wait for the model to be ready.
                LocalModelService.start(container.appContext, record.modelKey)
                val settled = withTimeoutOrNull(120_000) {
                    LocalModelEngine.state.first { state ->
                        (state is LocalModelState.Ready && state.modelKey == record.modelKey) ||
                            (state is LocalModelState.Failed && state.modelKey == record.modelKey)
                    }
                }
                val state = settled ?: LocalModelEngine.state.value
                if (state !is LocalModelState.Ready) {
                    val reason = (state as? LocalModelState.Failed)?.message
                        ?: "The model did not finish loading in time."
                    postLocalNote(
                        convId, modelLabel, mode,
                        "Could not start **${record.repoId.substringAfter('/')}** on this device: $reason"
                    )
                    return@launch
                }
                localRecord = record
            }

            val provider = if (localRecord != null) {
                ProviderConfigEntity(
                    id = "kelvin_local_engine",
                    providerType = ProviderType.LOCAL_OPENAI.name,
                    displayName = "Local model",
                    baseUrl = "http://127.0.0.1:${LocalModelEngine.port ?: LocalModelServer.DEFAULT_PORT}/v1/",
                    defaultModelId = localRecord.fileName,
                    enabled = true
                )
            } else {
                providerConfig ?: return@launch
            }
            val activeModel = currentModel ?: SelectableModel(
                id = "kelvin_local_engine",
                label = localRecord?.repoId?.substringAfter('/') ?: "Local model",
                subtitle = localRecord?.fileName.orEmpty(),
                isLocal = true,
                isDownloadedFile = true
            )
            _isSending.value = true
            try {
                val history = dao.getMessagesForConversation(convId)
                val systemPrompt = buildString {
                    append("You are Kelvin, a calm, clear, helpful AI assistant. ")
                    if (prefs.value.agentEnabled) {
                        append("Agent mode is enabled in ${mode.label} autonomy (${mode.plainSummary}). ")
                    }
                    if (isGoal) {
                        append("The user invoked /goal. Break the request into clear, actionable steps and note assumptions clearly. ")
                    }
                }
                when (val res = container.inferenceRouter.generateReply(
                    provider = provider,
                    modelName = activeModel.apiModelName ?: provider.defaultModelId,
                    history = history,
                    systemPrompt = systemPrompt
                )) {
                    is InferenceResult.Success -> {
                        dao.upsertMessage(
                            ChatMessageEntity(
                                id = "msg_${UUID.randomUUID().toString().take(8)}",
                                conversationId = convId,
                                role = if (prefs.value.agentEnabled) MessageRole.AGENT.name else MessageRole.ASSISTANT.name,
                                content = res.text,
                                modelLabel = activeModel.label,
                                executionMode = mode.name
                            )
                        )
                        if (text.length > 24 && prefs.value.contextPooled) {
                            dao.upsertMemory(
                                MemoryEntity(
                                    id = "mem_${UUID.randomUUID().toString().take(8)}",
                                    sourceConversationId = convId,
                                    summary = "Discussed: ${text.take(90)}"
                                )
                            )
                        }
                        if (taskId != "chat_turn") {
                            dao.upsertTask(
                                AgentTaskEntity(
                                    id = taskId,
                                    goal = text.removePrefix("/goal").trim(),
                                    status = AgentTaskStatus.COMPLETED.name,
                                    priority = 2,
                                    cloudTask = !activeModel.isLocal,
                                    protectedFlag = !activeModel.isLocal,
                                    assignedModelId = activeModel.id
                                )
                            )
                        }
                        logAction("REPLY_RECEIVED", "Received reply from ${activeModel.label}", reversible = true, taskId = taskId)
                    }
                    is InferenceResult.OutageOrError -> {
                        _pendingOutage.value = PendingOutageState(activeModel.label, res.message, text)
                        dao.upsertMessage(
                            ChatMessageEntity(
                                id = "msg_${UUID.randomUUID().toString().take(8)}",
                                conversationId = convId,
                                role = MessageRole.SYSTEM.name,
                                content = res.message,
                                modelLabel = activeModel.label,
                                executionMode = mode.name,
                                status = MessageStatus.ERROR.name
                            )
                        )
                        logAvoidEntry(
                            "${activeModel.label} request paused",
                            res.message.take(240),
                            "Kept original model selected (no silent substitution). User decides to retry or switch."
                        )
                    }
                }
            } finally {
                _isSending.value = false
            }
        }
    }

    fun logAction(type: String, description: String, reversible: Boolean, taskId: String = "system") {
        viewModelScope.launch {
            dao.upsertActivityLog(
                AgentActivityLogEntity(
                    id = "log_${UUID.randomUUID().toString().take(8)}",
                    conversationId = _activeConversationId.value,
                    taskId = taskId,
                    actionType = type,
                    description = description,
                    reversible = reversible
                )
            )
        }
    }

    fun revertActivityLog(log: AgentActivityLogEntity) {
        viewModelScope.launch {
            dao.markLogReverted(log.id)
            emitToast("Marked action reverted: ${log.actionType}")
        }
    }

    fun rollbackTask(taskId: String, timestamp: Long) {
        viewModelScope.launch {
            dao.markTaskLogsRevertedSince(taskId, timestamp)
            emitToast("Rolled back task checkpoint")
        }
    }

    fun logAvoidEntry(summary: String, cause: String, resolution: String) {
        viewModelScope.launch {
            dao.upsertAvoidEntry(
                AvoidListEntity(
                    id = "avoid_${UUID.randomUUID().toString().take(8)}",
                    mistakeSummary = summary,
                    cause = cause,
                    resolution = resolution
                )
            )
        }
    }

    fun deleteAvoidEntry(id: String) {
        viewModelScope.launch { dao.deleteAvoidEntry(id) }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch { dao.deleteMemoryById(id) }
    }

    // --- Preferences & Execution Modes ---
    fun setExecutionMode(mode: ExecutionMode) {
        viewModelScope.launch {
            prefsStore.setDefaultExecutionMode(mode)
            logAction("MODE_CHANGE", "Execution mode switched immediately to ${mode.label}", reversible = false)
            emitToast("Mode set to ${mode.label}")
        }
    }

    fun setSkipUnrestrictedConfirm(skip: Boolean) {
        viewModelScope.launch { prefsStore.setSkipUnrestrictedConfirm(skip) }
    }

    fun setPersistentMode(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setPersistentMode(enabled)
            emitToast(if (enabled) "Persistent Mode unlocked via device lock" else "Persistent Mode turned off")
        }
    }

    fun setAgentEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setAgentEnabled(enabled)
            emitToast(if (enabled) "Agent mode enabled" else "Plain chat mode enabled")
        }
    }

    fun setProgressVerbosity(v: ProgressVerbosity) {
        viewModelScope.launch { prefsStore.setProgressVerbosity(v) }
    }

    fun setContextPooled(pooled: Boolean) {
        viewModelScope.launch {
            prefsStore.setContextPooled(pooled)
            emitToast(if (pooled) "Workspace context pooled" else "Workspace context isolated")
        }
    }

    fun setStorageThreshold(percent: Int) {
        viewModelScope.launch { prefsStore.setStorageThreshold(percent) }
    }

    fun setOrchestratorModelId(id: String) {
        viewModelScope.launch {
            prefsStore.setOrchestratorModelId(id)
            emitToast("Orchestrator model updated")
        }
    }

    fun setAutoModelUpdates(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAutoModelUpdates(enabled) }
    }

    fun setMaxConcurrentAgents(count: Int) {
        viewModelScope.launch { prefsStore.setMaxConcurrentAgents(count) }
    }

    fun setAdaptiveLearning(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAdaptiveLearning(enabled) }
    }

    // --- Orchestrator Task Actions ---
    fun toggleTaskProtection(task: AgentTaskEntity) {
        viewModelScope.launch {
            dao.upsertTask(task.copy(protectedFlag = !task.protectedFlag, updatedAt = System.currentTimeMillis()))
        }
    }

    fun cycleTaskPriority(task: AgentTaskEntity) {
        viewModelScope.launch {
            val next = when (task.priority) {
                1 -> 2
                2 -> 3
                else -> 1
            }
            dao.upsertTask(task.copy(priority = next, updatedAt = System.currentTimeMillis()))
        }
    }

    fun terminateTask(task: AgentTaskEntity) {
        viewModelScope.launch {
            dao.upsertTask(task.copy(status = AgentTaskStatus.TERMINATED.name, updatedAt = System.currentTimeMillis()))
            emitToast("Saved checkpoint & paused ${task.goal.take(24)}")
        }
    }

    // --- Provider & BYOK Keys (Settings) ---
    fun saveProvider(provider: ProviderConfigEntity, apiKeyInput: String?) {
        viewModelScope.launch {
            dao.upsertProvider(provider)
            if (apiKeyInput != null) {
                container.keyVault.saveSecret(provider.id, apiKeyInput)
            }
            emitToast("Saved ${provider.displayName}")
        }
    }

    fun hasProviderSecret(providerId: String): Boolean = container.keyVault.hasSecret(providerId)

    fun toggleProviderHistory(provider: ProviderConfigEntity) {
        viewModelScope.launch {
            dao.upsertProvider(provider.copy(historySharingEnabled = !provider.historySharingEnabled))
        }
    }

    fun toggleProviderNetworkWarning(provider: ProviderConfigEntity) {
        viewModelScope.launch {
            dao.upsertProvider(provider.copy(networkWarningsEnabled = !provider.networkWarningsEnabled))
        }
    }

    fun testProviderConnection(provider: ProviderConfigEntity) {
        viewModelScope.launch {
            _testingProviderId.value = provider.id
            try {
                val result = container.inferenceRouter.testConnection(provider)
                _providerTestResults.value = _providerTestResults.value + (provider.id to result)
                emitToast(if (result.ok) "${provider.displayName}: ${result.message}" else "${provider.displayName} test failed: ${result.message}")
            } finally {
                if (_testingProviderId.value == provider.id) {
                    _testingProviderId.value = null
                }
            }
        }
    }

    fun addCustomProvider(
        displayName: String,
        providerType: ProviderType,
        baseUrl: String,
        defaultModelId: String,
        apiKey: String?
    ) {
        viewModelScope.launch {
            val id = "custom_${UUID.randomUUID().toString().take(8)}"
            val entity = ProviderConfigEntity(
                id = id,
                providerType = providerType.name,
                displayName = displayName.trim().ifBlank { "Custom Endpoint" },
                baseUrl = baseUrl.trim().ifBlank { providerType.defaultBaseUrl },
                defaultModelId = defaultModelId.trim().ifBlank { "default" },
                enabled = true
            )
            dao.upsertProvider(entity)
            if (!apiKey.isNullOrBlank()) {
                container.keyVault.saveSecret(id, apiKey)
            }
            emitToast("Added custom provider ${entity.displayName}")
        }
    }

    fun deleteCustomProvider(provider: ProviderConfigEntity) {
        if (!provider.id.startsWith("custom_")) return
        viewModelScope.launch {
            dao.deleteProvider(provider.id)
            container.keyVault.removeSecret(provider.id)
            _providerTestResults.value = _providerTestResults.value - provider.id
            if (_selectedModelId.value == "provider:${provider.id}") {
                _selectedModelId.value = "local:unconfigured"
            }
            emitToast("Removed ${provider.displayName}")
        }
    }

    // --- Device Adaptation (Right Panel Q91-Q94) ---
    fun saveAdaptation(profile: AdaptationProfileEntity) {
        viewModelScope.launch {
            dao.upsertAdaptation(profile.copy(id = "device_default", updatedAt = System.currentTimeMillis()))
            emitToast("Applied device adaptation for ${profile.phoneModelLabel.ifBlank { "this device" }}")
        }
    }

    // --- Community Hub (Live GitHub API, Q13-Q25) ---
    fun refreshCommunityHub(query: String) {
        viewModelScope.launch {
            _communityState.value = _communityState.value.copy(loading = true, error = null)
            try {
                val resp = NetworkModule.gitHubApi.searchRepositories(query = query.ifBlank { "gguf llm android" })
                _communityState.value = CommunityUiState(loading = false, repos = resp.items)
            } catch (e: Exception) {
                _communityState.value = CommunityUiState(
                    loading = false,
                    repos = _communityState.value.repos,
                    error = e.localizedMessage ?: "GitHub Community Hub unreachable."
                )
            }
        }
    }

    // --- Local Data Export (Q65) ---
    suspend fun buildExportJson(): String {
        val convs = dao.observeConversations().first()
        val mems = dao.observeMemories().first()
        val avoids = dao.observeAvoidList().first()
        return JSONObject().apply {
            put("app", "Kelvin")
            put("exportedAt", System.currentTimeMillis())
            put("conversationCount", convs.size)
            put("conversations", JSONArray(convs.map {
                JSONObject().put("id", it.id).put("title", it.title).put("mode", it.mode)
            }))
            put("memories", JSONArray(mems.map {
                JSONObject().put("id", it.id).put("summary", it.summary)
            }))
            put("avoidList", JSONArray(avoids.map {
                JSONObject().put("summary", it.mistakeSummary).put("resolution", it.resolution)
            }))
        }.toString(2)
    }

    // --- Optional Google Sign-In Cloud Sync ---
    fun syncUpToCloud() {
        viewModelScope.launch {
            _syncBusy.value = true
            val res = container.cloudSyncRepository.pushSnapshot(prefs.value)
            _syncBusy.value = false
            emitToast(res.getOrElse { it.localizedMessage ?: "Cloud sync failed" })
        }
    }

    fun syncDownFromCloud() {
        viewModelScope.launch {
            _syncBusy.value = true
            val res = container.cloudSyncRepository.pullSnapshot()
            _syncBusy.value = false
            emitToast(res.getOrElse { it.localizedMessage ?: "Cloud restore failed" })
        }
    }
}
