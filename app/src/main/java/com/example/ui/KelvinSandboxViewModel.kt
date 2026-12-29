package com.example.ui

import com.example.data.model.ChatMessageEntity
import com.example.data.model.ExecutionMode
import com.example.data.model.MessageRole
import com.example.data.model.SelectableModel
import com.example.data.remote.InferenceResult
import com.example.data.sandbox.ProposedSandboxEdit
import com.example.data.sandbox.SandboxFileItem
import com.example.data.sandbox.TerminalEntry
import com.example.data.sandbox.TerminalLineKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class KelvinSandboxViewModel(
    private val container: KelvinAppContainer,
    private val getActiveModel: () -> SelectableModel?,
    private val getExecutionMode: () -> ExecutionMode,
    private val logAction: (type: String, description: String, reversible: Boolean) -> Unit,
    private val onToast: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = container.sandboxEngine

    private val _entries = MutableStateFlow(
        listOf(
            TerminalEntry(
                kind = TerminalLineKind.AGENT,
                text = "Kelvin Code Sandbox · isolated workspace ~/kelvin_sandbox\n" +
                    "Type `help` for shell commands, or switch to Agent mode to ask your active model to inspect and edit files."
            )
        )
    )
    val entries: StateFlow<List<TerminalEntry>> = _entries.asStateFlow()

    private val _files = MutableStateFlow<List<SandboxFileItem>>(emptyList())
    val files: StateFlow<List<SandboxFileItem>> = _files.asStateFlow()

    private val _cwd = MutableStateFlow(engine.relativeCwd())
    val cwd: StateFlow<String> = _cwd.asStateFlow()

    private val _undoCount = MutableStateFlow(engine.undoCount())
    val undoCount: StateFlow<Int> = _undoCount.asStateFlow()

    private val _totalSizeBytes = MutableStateFlow(0L)
    val totalSizeBytes: StateFlow<Long> = _totalSizeBytes.asStateFlow()

    private val _selectedFilePath = MutableStateFlow<String?>(null)
    val selectedFilePath: StateFlow<String?> = _selectedFilePath.asStateFlow()

    private val _editorContent = MutableStateFlow("")
    val editorContent: StateFlow<String> = _editorContent.asStateFlow()

    private val _editorDirty = MutableStateFlow(false)
    val editorDirty: StateFlow<Boolean> = _editorDirty.asStateFlow()

    private val _agentMode = MutableStateFlow(false)
    val agentMode: StateFlow<Boolean> = _agentMode.asStateFlow()

    private val _isAgentBusy = MutableStateFlow(false)
    val isAgentBusy: StateFlow<Boolean> = _isAgentBusy.asStateFlow()

    private val _pendingRmPath = MutableStateFlow<String?>(null)
    val pendingRmPath: StateFlow<String?> = _pendingRmPath.asStateFlow()

    private val _pendingProposedEdits = MutableStateFlow<List<ProposedSandboxEdit>>(emptyList())
    val pendingProposedEdits: StateFlow<List<ProposedSandboxEdit>> = _pendingProposedEdits.asStateFlow()

    init {
        refreshWorkspace()
    }

    fun refreshWorkspace() {
        val list = engine.listAllFiles()
        _files.value = list
        _cwd.value = engine.relativeCwd()
        _undoCount.value = engine.undoCount()
        _totalSizeBytes.value = engine.totalSizeBytes()
        if (_selectedFilePath.value == null) {
            list.firstOrNull { !it.isDirectory }?.let { openFile(it.relativePath) }
        }
    }

    fun setAgentMode(enabled: Boolean) {
        _agentMode.value = enabled
    }

    fun submitInput(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return
        if (_agentMode.value && !text.startsWith("/")) {
            sendToCodingAgent(text)
            return
        }
        val cleaned = if (text.startsWith("/")) text.removePrefix("/") else text
        runShellCommand(cleaned)
    }

    fun runShellCommand(command: String) {
        scope.launch {
            val mode = getExecutionMode()
            val requireConfirm = mode != ExecutionMode.UNRESTRICTED
            val result = engine.execute(command, requireConfirmForRm = requireConfirm)
            if (result.clearBuffer) {
                _entries.value = listOf(
                    TerminalEntry(kind = TerminalLineKind.OUTPUT, text = "Terminal cleared. Workspace ~/kelvin_sandbox intact.")
                )
            } else if (result.entries.isNotEmpty()) {
                _entries.value = _entries.value + result.entries
            }
            result.snapshot?.let { snap ->
                logAction("SANDBOX_EDIT", snap.description, true)
            }
            result.changedFile?.let { rel ->
                refreshWorkspace()
                if (_selectedFilePath.value == rel) {
                    reloadSelectedFile()
                }
            } ?: run {
                _cwd.value = engine.relativeCwd()
                _undoCount.value = engine.undoCount()
            }
            result.needsApprovalForRm?.let { path ->
                _pendingRmPath.value = path
            }
            result.askAgentPrompt?.let { prompt ->
                sendToCodingAgent(prompt)
            }
        }
    }

    fun confirmPendingRm() {
        val target = _pendingRmPath.value ?: return
        _pendingRmPath.value = null
        scope.launch {
            val res = engine.deleteConfirmed(target)
            _entries.value = _entries.value + res.entries
            res.snapshot?.let { logAction("SANDBOX_DELETE", it.description, true) }
            if (_selectedFilePath.value == res.changedFile) {
                _selectedFilePath.value = null
                _editorContent.value = ""
                _editorDirty.value = false
            }
            refreshWorkspace()
        }
    }

    fun dismissPendingRm() {
        _pendingRmPath.value = null
        appendEntry(TerminalLineKind.OUTPUT, "Cancelled delete.")
    }

    fun openFile(relativePath: String) {
        scope.launch {
            val text = engine.readFile(relativePath)
            _selectedFilePath.value = relativePath
            _editorContent.value = text
            _editorDirty.value = false
        }
    }

    private fun reloadSelectedFile() {
        val path = _selectedFilePath.value ?: return
        scope.launch {
            val text = engine.readFile(path)
            _editorContent.value = text
            _editorDirty.value = false
        }
    }

    fun onEditorTextChange(newText: String) {
        _editorContent.value = newText
        _editorDirty.value = true
    }

    fun saveCurrentFile() {
        val path = _selectedFilePath.value ?: return
        val content = _editorContent.value
        scope.launch {
            val snap = engine.writeFileDirect(path, content)
            if (snap != null) {
                _editorDirty.value = false
                logAction("SANDBOX_SAVE", snap.description, true)
                appendEntry(TerminalLineKind.SUCCESS, "Saved $path (${content.lines().size} lines · undoable)")
                refreshWorkspace()
                onToast("Saved $path")
            } else {
                appendEntry(TerminalLineKind.ERROR, "Blocked: path escapes sandbox root.")
            }
        }
    }

    fun createNewFile(rawName: String) {
        val clean = rawName.trim().removePrefix("/").removePrefix("~/")
        if (clean.isBlank()) return
        scope.launch {
            val snap = engine.writeFileDirect(clean, "")
            if (snap != null) {
                logAction("SANDBOX_CREATE", "Created $clean", true)
                appendEntry(TerminalLineKind.SUCCESS, "Created $clean")
                refreshWorkspace()
                openFile(snap.relativePath)
            } else {
                onToast("Invalid file name")
            }
        }
    }

    fun runUndo() {
        runShellCommand("undo")
    }

    fun clearTerminal() {
        runShellCommand("clear")
    }

    fun applyProposedEdit(edit: ProposedSandboxEdit) {
        scope.launch {
            val snap = engine.writeFileDirect(edit.relativePath, edit.newContent)
            _pendingProposedEdits.value = _pendingProposedEdits.value.filterNot { it == edit }
            if (snap != null) {
                logAction("SANDBOX_AGENT_EDIT", snap.description, true)
                appendEntry(TerminalLineKind.SUCCESS, "Applied AI edit to ${snap.relativePath} (use `undo` to revert)")
                refreshWorkspace()
                openFile(snap.relativePath)
                onToast("Applied edit to ${snap.relativePath}")
            } else {
                appendEntry(TerminalLineKind.ERROR, "Blocked unsafe path: ${edit.relativePath}")
            }
        }
    }

    fun dismissProposedEdit(edit: ProposedSandboxEdit) {
        _pendingProposedEdits.value = _pendingProposedEdits.value.filterNot { it == edit }
    }

    fun dismissAllProposedEdits() {
        _pendingProposedEdits.value = emptyList()
    }

    fun sendToCodingAgent(prompt: String) {
        scope.launch {
            appendEntry(TerminalLineKind.COMMAND, "agent > $prompt")
            val activeModel = getActiveModel()
            if (activeModel == null || activeModel.isDownloadedFile || activeModel.providerConfigId == null) {
                appendEntry(
                    TerminalLineKind.ERROR,
                    "No active inference endpoint selected. Tap the model pill above or configure a BYOK key / local server in Settings."
                )
                return@launch
            }
            val provider = container.dao.getProvider(activeModel.providerConfigId)
            if (provider == null) {
                appendEntry(TerminalLineKind.ERROR, "Selected provider could not be loaded.")
                return@launch
            }

            _isAgentBusy.value = true
            try {
                val contextSummary = engine.buildContextSummary(_selectedFilePath.value)
                val systemPrompt = buildString {
                    append("You are Kelvin Code, a concise coding agent working inside an isolated on-device sandbox (~/kelvin_sandbox). ")
                    append("When proposing file creations or edits, format each file inside a fenced block starting with ```file:relative/path.ext and ending with ``` containing the full updated file text. ")
                    append("Keep explanations brief and practical.\n\n")
                    append(contextSummary)
                }
                val history = listOf(
                    ChatMessageEntity(
                        id = "sb_${UUID.randomUUID().toString().take(8)}",
                        conversationId = "sandbox",
                        role = MessageRole.USER.name,
                        content = prompt,
                        modelLabel = "You"
                    )
                )
                when (val res = container.inferenceRouter.generateReply(
                    provider = provider,
                    modelName = activeModel.apiModelName ?: provider.defaultModelId,
                    history = history,
                    systemPrompt = systemPrompt
                )) {
                    is InferenceResult.Success -> {
                        appendEntry(TerminalLineKind.AGENT, "${activeModel.label}:\n${res.text}")
                        val edits = engine.parseProposedEdits(res.text)
                        if (edits.isNotEmpty()) {
                            _pendingProposedEdits.value = _pendingProposedEdits.value + edits
                            appendEntry(
                                TerminalLineKind.OUTPUT,
                                "Proposed ${edits.size} file ${if (edits.size == 1) "edit" else "edits"}. Review and tap Apply above."
                            )
                        }
                        logAction("SANDBOX_AGENT", "Coding agent replied via ${activeModel.label}", false)
                    }
                    is InferenceResult.OutageOrError -> {
                        appendEntry(TerminalLineKind.ERROR, "${activeModel.label} paused: ${res.message}")
                    }
                }
            } finally {
                _isAgentBusy.value = false
            }
        }
    }

    private fun appendEntry(kind: TerminalLineKind, text: String) {
        _entries.value = _entries.value + TerminalEntry(kind = kind, text = text)
    }
}
