package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.device.CompatibilityAssessment
import com.example.data.localai.LocalModelService
import com.example.data.device.DeviceTelemetry
import com.example.data.model.DownloadedModelEntity
import com.example.data.model.HfModelCategory
import com.example.data.model.HfSortOption
import com.example.data.remote.HfModelSummary
import com.example.data.remote.HfSibling
import com.example.data.remote.NetworkModule
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class HfBrowserState {
    data object Loading : HfBrowserState()
    data class Success(val models: List<HfModelSummary>) : HfBrowserState()
    data class Empty(val query: String) : HfBrowserState()
    data class Error(val message: String) : HfBrowserState()
}

data class PendingDownloadWarning(
    val model: HfModelSummary,
    val sibling: HfSibling,
    val assessment: CompatibilityAssessment,
    val smallerAlternative: HfSibling?
)

data class ModelDetailState(
    val model: HfModelSummary,
    val isLoadingFiles: Boolean = true,
    val errorMessage: String? = null
)

class KelvinModelsViewModel(
    private val container: KelvinAppContainer,
    private val onToast: (String) -> Unit
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow(HfModelCategory.ALL)
    val selectedCategory: StateFlow<HfModelCategory> = _selectedCategory.asStateFlow()

    private val _selectedSort = MutableStateFlow(HfSortOption.LATEST)
    val selectedSort: StateFlow<HfSortOption> = _selectedSort.asStateFlow()

    private val _browserState = MutableStateFlow<HfBrowserState>(HfBrowserState.Loading)
    val browserState: StateFlow<HfBrowserState> = _browserState.asStateFlow()

    private val _detailState = MutableStateFlow<ModelDetailState?>(null)
    val detailState: StateFlow<ModelDetailState?> = _detailState.asStateFlow()

    private val _pendingWarning = MutableStateFlow<PendingDownloadWarning?>(null)
    val pendingWarning: StateFlow<PendingDownloadWarning?> = _pendingWarning.asStateFlow()

    private val _resolvingDownloadId = MutableStateFlow<String?>(null)
    val resolvingDownloadId: StateFlow<String?> = _resolvingDownloadId.asStateFlow()

    private val _telemetry = MutableStateFlow(container.telemetryMonitor.snapshot())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _storageThreshold = MutableStateFlow(75)
    val storageThreshold: StateFlow<Int> = _storageThreshold.asStateFlow()

    val downloadedModels: StateFlow<List<DownloadedModelEntity>> =
        container.dao.observeDownloadedModels().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private var fetchJob: Job? = null
    private var searchDebounceJob: Job? = null

    init {
        viewModelScope.launch {
            container.preferences.state.collect { prefs ->
                _storageThreshold.value = prefs.storageThresholdPercent
            }
        }
        refreshModels()
    }

    fun onQueryChanged(query: String) {
        _searchQuery.value = query
        searchDebounceJob?.cancel()
        searchDebounceJob = viewModelScope.launch {
            delay(380)
            refreshModels()
        }
    }

    fun onCategorySelected(category: HfModelCategory) {
        _selectedCategory.value = category
        refreshModels()
    }

    fun onSortSelected(sort: HfSortOption) {
        _selectedSort.value = sort
        refreshModels()
    }

    fun refreshTelemetry() {
        _telemetry.value = container.telemetryMonitor.snapshot()
    }

    fun refreshModels() {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _browserState.value = HfBrowserState.Loading
            _telemetry.value = container.telemetryMonitor.snapshot()
            try {
                val category = _selectedCategory.value
                val rawQuery = _searchQuery.value.trim()
                val effectiveSearch = when {
                    rawQuery.isNotBlank() && category.searchBoost != null -> "$rawQuery ${category.searchBoost}"
                    rawQuery.isNotBlank() -> rawQuery
                    category.searchBoost != null -> category.searchBoost
                    else -> null
                }
                val token = container.keyVault.readHuggingFaceToken()
                val authHeader = if (!token.isNullOrBlank()) "Bearer $token" else null
                val result = NetworkModule.huggingFaceApi.listModels(
                    search = effectiveSearch,
                    pipelineTag = category.pipelineTag,
                    sort = _selectedSort.value.apiValue,
                    direction = -1,
                    limit = 25,
                    full = true,
                    authHeader = authHeader
                )
                _browserState.value = if (result.isEmpty()) {
                    HfBrowserState.Empty(rawQuery.ifBlank { category.label })
                } else {
                    HfBrowserState.Success(result)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _browserState.value = HfBrowserState.Error(
                    e.localizedMessage ?: "Could not reach Hugging Face Hub. Check your connection and retry."
                )
            }
        }
    }

    fun openModelDetail(model: HfModelSummary) {
        _detailState.value = ModelDetailState(model = model, isLoadingFiles = true)
        viewModelScope.launch {
            try {
                val token = container.keyVault.readHuggingFaceToken()
                val authHeader = if (!token.isNullOrBlank()) "Bearer $token" else null
                val detailed = NetworkModule.huggingFaceApi.getModelDetails(
                    repoId = model.id,
                    blobs = true,
                    authHeader = authHeader
                )
                _detailState.value = ModelDetailState(model = detailed, isLoadingFiles = false)
            } catch (e: Exception) {
                _detailState.value = ModelDetailState(
                    model = model,
                    isLoadingFiles = false,
                    errorMessage = e.localizedMessage ?: "Could not load exact file sizes."
                )
            }
        }
    }

    fun closeModelDetail() {
        _detailState.value = null
    }

    fun triggerOneTapDownload(model: HfModelSummary, explicitSibling: HfSibling? = null) {
        viewModelScope.launch {
            _resolvingDownloadId.value = model.id
            try {
                val detailed = if (explicitSibling != null || model.siblings.any { it.effectiveSizeBytes > 0L }) {
                    model
                } else {
                    val token = container.keyVault.readHuggingFaceToken()
                    val authHeader = if (!token.isNullOrBlank()) "Bearer $token" else null
                    runCatching {
                        NetworkModule.huggingFaceApi.getModelDetails(model.id, blobs = true, authHeader = authHeader)
                    }.getOrDefault(model)
                }

                val chosen = explicitSibling ?: NetworkModule.pickBestOneTapFile(detailed.siblings)
                if (chosen == null) {
                    onToast("No downloadable files listed for ${model.displayName}.")
                    return@launch
                }

                val assessment = container.telemetryMonitor.assessModelCompatibility(
                    estimatedSizeBytes = chosen.effectiveSizeBytes,
                    storageThresholdPercent = _storageThreshold.value
                )
                if (assessment.isWarning) {
                    val smaller = detailed.siblings
                        .filter { it.isModelWeight && it.rfilename != chosen.rfilename && it.effectiveSizeBytes in 1L until chosen.effectiveSizeBytes }
                        .minByOrNull { it.effectiveSizeBytes }
                    _pendingWarning.value = PendingDownloadWarning(
                        model = detailed,
                        sibling = chosen,
                        assessment = assessment,
                        smallerAlternative = smaller
                    )
                } else {
                    executeDownload(detailed, chosen)
                }
            } finally {
                _resolvingDownloadId.value = null
            }
        }
    }

    fun confirmWarningDownload(useSmaller: Boolean) {
        val pending = _pendingWarning.value ?: return
        _pendingWarning.value = null
        val targetFile = if (useSmaller && pending.smallerAlternative != null) pending.smallerAlternative else pending.sibling
        executeDownload(pending.model, targetFile)
    }

    fun dismissWarning() {
        _pendingWarning.value = null
    }

    private fun executeDownload(model: HfModelSummary, sibling: HfSibling) {
        container.downloadManager.startOneTapDownload(
            repoId = model.id,
            pipelineTag = model.pipelineTag.orEmpty(),
            lastModified = model.lastModified.orEmpty(),
            sibling = sibling,
            storageTier = "INTERNAL",
            onMessage = { msg -> onToast(msg) }
        )
        onToast("Downloading ${sibling.rfilename}")
    }

    fun cancelDownload(modelKey: String) {
        container.downloadManager.cancelDownload(modelKey)
        onToast("Download paused")
    }

    /** Starts the foreground local-model service for a downloaded model record. */
    fun runOnDevice(modelKey: String) {
        LocalModelService.start(container.appContext, modelKey)
        onToast("Starting local model on device…")
    }

    fun stopLocalModel() {
        LocalModelService.stop(container.appContext)
        onToast("Local model stopped")
    }

    fun deleteDownloadedModel(modelKey: String) {
        viewModelScope.launch {
            container.downloadManager.deleteModel(modelKey)
            onToast("Removed model from device")
        }
    }

    fun moveStorageTier(modelKey: String, targetTier: String) {
        viewModelScope.launch {
            val result = container.downloadManager.moveStorageTier(modelKey, targetTier)
            onToast(result.getOrElse { it.localizedMessage ?: "Move failed" })
            refreshTelemetry()
        }
    }

    fun toggleAutoUpdate(model: DownloadedModelEntity) {
        viewModelScope.launch {
            container.dao.upsertDownloadedModel(model.copy(autoUpdate = !model.autoUpdate))
        }
    }

    fun planBundle(model: HfModelSummary, preferredWeightFile: String? = null): NetworkModule.BundlePlan =
        NetworkModule.planCompleteBundle(model.siblings, preferredWeightFile)

    fun triggerBundleDownload(model: HfModelSummary, preferredWeightFile: String? = null) {
        val plan = NetworkModule.planCompleteBundle(model.siblings, preferredWeightFile)
        if (plan.files.isEmpty()) {
            onToast("No downloadable files found for ${model.displayName}.")
            return
        }
        container.downloadManager.startBundleDownload(
            repoId = model.id,
            pipelineTag = model.pipelineTag.orEmpty(),
            lastModified = model.lastModified.orEmpty(),
            plan = plan,
            storageTier = "INTERNAL",
            onMessage = { msg -> onToast(msg) }
        )
        onToast("Downloading bundle (${plan.files.size} files) for ${model.displayName}")
    }

    fun hasHuggingFaceToken(): Boolean = container.keyVault.hasHuggingFaceToken()

    fun saveHuggingFaceToken(token: String) {
        container.keyVault.saveHuggingFaceToken(token)
        onToast(if (token.isBlank()) "Hugging Face token cleared" else "Hugging Face token encrypted on device")
    }

    fun estimateCompat(model: HfModelSummary): CompatibilityAssessment {
        val best = NetworkModule.pickBestOneTapFile(model.siblings)
        return container.telemetryMonitor.assessModelCompatibility(
            estimatedSizeBytes = best?.effectiveSizeBytes ?: 0L,
            storageThresholdPercent = _storageThreshold.value,
            telemetry = _telemetry.value
        )
    }
}
