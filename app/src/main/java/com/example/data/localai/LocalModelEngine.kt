package com.example.data.localai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lifecycle of the one local model Kelvin holds in memory at a time. */
sealed class LocalModelState {
    data object Idle : LocalModelState()
    data class Loading(val modelKey: String, val label: String) : LocalModelState()
    data class Ready(val modelKey: String, val info: LocalModelInfo, val port: Int) : LocalModelState()
    data class Failed(val modelKey: String, val message: String) : LocalModelState()
}

/**
 * Process-wide holder for the loaded local model and its loopback server.
 * The foreground [LocalModelService] drives it: start = load + serve, stop = unload.
 */
object LocalModelEngine {
    private val _state = MutableStateFlow<LocalModelState>(LocalModelState.Idle)
    val state: StateFlow<LocalModelState> = _state.asStateFlow()

    private val mutex = Mutex()
    private var loaded: LoadedLocalModel? = null
    private var server: LocalModelServer? = null
    private var serverScope: CoroutineScope? = null

    val isReady: Boolean get() = _state.value is LocalModelState.Ready
    val port: Int? get() = (_state.value as? LocalModelState.Ready)?.port

    /**
     * Loads [path] with the runtime that supports [format] and starts the loopback
     * OpenAI-compatible server. Returns true when the model is ready to answer.
     */
    suspend fun load(
        modelKey: String,
        label: String,
        path: String,
        format: String,
        settings: LocalLoadSettings
    ): Boolean = mutex.withLock {
        val current = _state.value
        if (current is LocalModelState.Ready && current.modelKey == modelKey && loaded != null) {
            return@withLock true
        }

        unloadLocked()
        _state.value = LocalModelState.Loading(modelKey, label)

        val runtime = LocalRuntimeRegistry.runtimeFor(format, path)
        if (runtime == null) {
            _state.value = LocalModelState.Failed(modelKey, LocalRuntimeRegistry.unsupportedReason(format))
            return@withLock false
        }

        try {
            val model = runtime.load(path, settings)
            loaded = model

            val handler = object : LocalInferenceHandler {
                override fun modelInfo(): LocalModelInfo = model.info
                override suspend fun complete(
                    messages: List<LocalChatMessage>,
                    systemPrompt: String,
                    maxTokens: Int
                ): LocalGeneration = model.generate(messages, systemPrompt, maxTokens)
            }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val http = LocalModelServer(handler)
            val boundPort = http.start(LocalModelServer.DEFAULT_PORT, scope)

            serverScope = scope
            server = http
            _state.value = LocalModelState.Ready(modelKey = modelKey, info = model.info, port = boundPort)
            true
        } catch (t: Throwable) {
            unloadLocked()
            _state.value = LocalModelState.Failed(modelKey, describeFailure(t))
            false
        }
    }

    suspend fun complete(
        messages: List<LocalChatMessage>,
        systemPrompt: String,
        maxTokens: Int
    ): LocalGeneration {
        val model = loaded ?: throw IllegalStateException("No local model is loaded. Pick a downloaded model first.")
        return model.generate(messages, systemPrompt, maxTokens)
    }

    suspend fun unload() {
        mutex.withLock { unloadLocked() }
    }

    /** Synchronous teardown for Service.onDestroy (never suspends). */
    fun unloadNow() {
        unloadLocked()
    }

    private fun unloadLocked() {
        server?.stop()
        server = null
        serverScope?.cancel()
        serverScope = null
        val model = loaded
        loaded = null
        runCatching { model?.close() }
        _state.value = LocalModelState.Idle
    }

    private fun describeFailure(t: Throwable): String = when (t) {
        is UnsatisfiedLinkError ->
            "This build has no native inference library for this device's CPU (arm64-v8a is required)."
        is OutOfMemoryError ->
            "The device ran out of memory while loading the model. Try a smaller or more quantized file."
        else -> t.localizedMessage ?: t.javaClass.simpleName
    }
}
