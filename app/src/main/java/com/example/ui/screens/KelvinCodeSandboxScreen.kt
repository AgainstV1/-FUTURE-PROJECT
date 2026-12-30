package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.device.formatBytes
import com.example.data.sandbox.ProposedSandboxEdit
import com.example.data.sandbox.SandboxFileItem
import com.example.data.sandbox.TerminalEntry
import com.example.data.sandbox.TerminalLineKind
import com.example.ui.KelvinMainViewModel
import com.example.ui.theme.CreamParchment
import com.example.ui.theme.DeepClayContainer
import com.example.ui.theme.EspressoBg
import com.example.ui.theme.HairlineDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKelvinColors
import com.example.ui.theme.SoftAmber
import com.example.ui.theme.SoftRose
import com.example.ui.theme.SoftSage
import com.example.ui.theme.SoftTerracotta
import com.example.ui.theme.SoftTerracottaContainer
import com.example.ui.theme.SoftTerracottaOnContainer
import com.example.ui.theme.WalnutSurface
import com.example.ui.theme.WarmStone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KelvinCodeSandboxScreen(
    viewModel: KelvinMainViewModel,
    onOpenSettings: () -> Unit
) {
    val sandbox = viewModel.sandboxViewModel
    val entries by sandbox.entries.collectAsStateWithLifecycle()
    val files by sandbox.files.collectAsStateWithLifecycle()
    val cwd by sandbox.cwd.collectAsStateWithLifecycle()
    val undoCount by sandbox.undoCount.collectAsStateWithLifecycle()
    val totalSize by sandbox.totalSizeBytes.collectAsStateWithLifecycle()
    val selectedFilePath by sandbox.selectedFilePath.collectAsStateWithLifecycle()
    val editorContent by sandbox.editorContent.collectAsStateWithLifecycle()
    val editorDirty by sandbox.editorDirty.collectAsStateWithLifecycle()
    val agentMode by sandbox.agentMode.collectAsStateWithLifecycle()
    val isAgentBusy by sandbox.isAgentBusy.collectAsStateWithLifecycle()
    val pendingRm by sandbox.pendingRmPath.collectAsStateWithLifecycle()
    val proposedEdits by sandbox.pendingProposedEdits.collectAsStateWithLifecycle()

    val selectableModels by viewModel.selectableModels.collectAsStateWithLifecycle()
    val selectedModelId by viewModel.selectedModelId.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val activeModelLabel = selectableModels.firstOrNull { it.id == selectedModelId }?.label ?: "Choose model"

    var inputText by remember { mutableStateOf("") }
    var compactTab by remember { mutableIntStateOf(0) } // 0 = Terminal, 1 = Files & Editor
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showModelPickerSheet by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("") }

    val extra = LocalKelvinColors.current

    Column(modifier = Modifier.fillMaxSize()) {
        // Sandbox Context Header
        Surface(
            color = extra.surfaceSoft,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Mode toggle: Shell vs Agent
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (!agentMode) MaterialTheme.colorScheme.primaryContainer else extra.elevatedCard,
                        onClick = { sandbox.setAgentMode(false) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .border(1.dp, extra.hairline, RoundedCornerShape(14.dp))
                            .testTag("sandbox_mode_shell")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Shell", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (agentMode) MaterialTheme.colorScheme.primaryContainer else extra.elevatedCard,
                        onClick = { sandbox.setAgentMode(true) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .border(1.dp, extra.hairline, RoundedCornerShape(14.dp))
                            .testTag("sandbox_mode_agent")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Agent", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Model pill for Agent coding replies
                    Surface(
                        onClick = { showModelPickerSheet = true },
                        shape = RoundedCornerShape(14.dp),
                        color = extra.elevatedCard,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .border(1.dp, extra.hairline, RoundedCornerShape(14.dp))
                            .testTag("sandbox_model_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = activeModelLabel,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(min = 64.dp, max = 180.dp)
                            )
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Switch model", modifier = Modifier.size(16.dp))
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("sandbox_open_settings")
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Open Settings for keys and endpoints")
                    }
                }
                HorizontalDivider(color = extra.hairline)
            }
        }

        // Responsive Split-Pane on Expanded Tablets (>= 840dp), Tabbed on Phone/Medium
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isSplitPane = maxWidth >= 840.dp

            if (isSplitPane) {
                Row(modifier = Modifier.fillMaxSize()) {
                    TerminalPane(
                        entries = entries,
                        cwd = cwd,
                        undoCount = undoCount,
                        totalSize = totalSize,
                        executionModeLabel = prefs.defaultExecutionMode.label,
                        agentMode = agentMode,
                        isAgentBusy = isAgentBusy,
                        proposedEdits = proposedEdits,
                        inputText = inputText,
                        onInputChange = { inputText = it },
                        onSubmit = {
                            sandbox.submitInput(inputText)
                            inputText = ""
                        },
                        onQuickCommand = { cmd -> sandbox.runShellCommand(cmd) },
                        onUndo = sandbox::runUndo,
                        onApplyEdit = sandbox::applyProposedEdit,
                        onDismissEdit = sandbox::dismissProposedEdit,
                        onDismissAllEdits = sandbox::dismissAllProposedEdits,
                        modifier = Modifier.weight(1.25f).fillMaxHeight()
                    )
                    VerticalDivider(color = extra.hairline)
                    FileExplorerEditorPane(
                        files = files,
                        selectedPath = selectedFilePath,
                        editorContent = editorContent,
                        editorDirty = editorDirty,
                        onSelectFile = { sandbox.openFile(it) },
                        onEditorChange = sandbox::onEditorTextChange,
                        onSave = sandbox::saveCurrentFile,
                        onNewFile = { showNewFileDialog = true },
                        modifier = Modifier.weight(0.95f).fillMaxHeight()
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    PrimaryTabRow(
                        selectedTabIndex = compactTab,
                        containerColor = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        Tab(
                            selected = compactTab == 0,
                            onClick = { compactTab = 0 },
                            text = { Text("Terminal") },
                            modifier = Modifier.testTag("sandbox_tab_terminal")
                        )
                        Tab(
                            selected = compactTab == 1,
                            onClick = { compactTab = 1 },
                            text = { Text("Files (${files.count { !it.isDirectory }})") },
                            modifier = Modifier.testTag("sandbox_tab_files")
                        )
                    }

                    if (compactTab == 0) {
                        TerminalPane(
                            entries = entries,
                            cwd = cwd,
                            undoCount = undoCount,
                            totalSize = totalSize,
                            executionModeLabel = prefs.defaultExecutionMode.label,
                            agentMode = agentMode,
                            isAgentBusy = isAgentBusy,
                            proposedEdits = proposedEdits,
                            inputText = inputText,
                            onInputChange = { inputText = it },
                            onSubmit = {
                                sandbox.submitInput(inputText)
                                inputText = ""
                            },
                            onQuickCommand = { cmd -> sandbox.runShellCommand(cmd) },
                            onUndo = sandbox::runUndo,
                            onApplyEdit = sandbox::applyProposedEdit,
                            onDismissEdit = sandbox::dismissProposedEdit,
                            onDismissAllEdits = sandbox::dismissAllProposedEdits,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    } else {
                        FileExplorerEditorPane(
                            files = files,
                            selectedPath = selectedFilePath,
                            editorContent = editorContent,
                            editorDirty = editorDirty,
                            onSelectFile = { sandbox.openFile(it) },
                            onEditorChange = sandbox::onEditorTextChange,
                            onSave = sandbox::saveCurrentFile,
                            onNewFile = { showNewFileDialog = true },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    // Safe/Common Mode Delete Confirmation
    pendingRm?.let { path ->
        AlertDialog(
            onDismissRequest = sandbox::dismissPendingRm,
            icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = extra.warning) },
            title = { Text("Delete \"$path\"?") },
            text = {
                Text("Kelvin is in ${prefs.defaultExecutionMode.label} mode and asks before deleting files inside ~/kelvin_sandbox.")
            },
            confirmButton = {
                Button(
                    onClick = sandbox::confirmPendingRm,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = sandbox::dismissPendingRm) { Text("Cancel") }
            }
        )
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("New sandbox file") },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    label = { Text("Relative path (e.g. app/script.py)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sandbox_new_file_input")
                )
            },
            confirmButton = {
                Button(onClick = {
                    sandbox.createNewFile(newFileName)
                    newFileName = ""
                    showNewFileDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showModelPickerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val localModels = selectableModels.filter { it.isDownloadedFile }
        val apiProviders = selectableModels.filter { it.isApiProvider }
        var showApiProviders by remember { mutableStateOf(false) }
        ModalBottomSheet(
            onDismissRequest = { showModelPickerSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text("Model", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Downloaded models run on this device. APIs are optional.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item { Text("On this device", style = MaterialTheme.typography.labelLarge) }
                    if (localModels.isEmpty()) {
                        item {
                            Text(
                                "No model downloaded yet. Download one from Models first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(localModels, key = { it.id }) { m ->
                        val selected = m.id == selectedModelId
                        Surface(
                            onClick = {
                                viewModel.selectModel(m.id)
                                showModelPickerSheet = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else extra.elevatedCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, extra.hairline, RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.label, style = MaterialTheme.typography.titleSmall)
                                    Text(m.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TagBadge(text = if (selected) "Active" else m.runtimeStatus, emphasized = selected)
                            }
                        }
                    }
                    if (apiProviders.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { showApiProviders = !showApiProviders },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("API providers (${apiProviders.size})", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                Icon(
                                    imageVector = if (showApiProviders) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = if (showApiProviders) "Hide API providers" else "Show API providers"
                                )
                            }
                        }
                        if (showApiProviders) {
                            items(apiProviders, key = { it.id }) { m ->
                                val selected = m.id == selectedModelId
                                Surface(
                                    onClick = {
                                        viewModel.selectModel(m.id)
                                        showModelPickerSheet = false
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else extra.elevatedCard,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, extra.hairline, RoundedCornerShape(16.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(m.label, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = m.baseUrl.ifBlank { m.subtitle },
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = (if (m.isProxy) "Proxy / router" else "Direct"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TagBadge(
                                            text = if (selected) "Active" else m.runtimeStatus,
                                            emphasized = selected,
                                            isWarning = !selected && m.runtimeStatus.contains("Needs")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        showModelPickerSheet = false
                        onOpenSettings()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("API keys & endpoints in Settings") }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun TerminalPane(
    entries: List<TerminalEntry>,
    cwd: String,
    undoCount: Int,
    totalSize: Long,
    executionModeLabel: String,
    agentMode: Boolean,
    isAgentBusy: Boolean,
    proposedEdits: List<ProposedSandboxEdit>,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onQuickCommand: (String) -> Unit,
    onUndo: () -> Unit,
    onApplyEdit: (ProposedSandboxEdit) -> Unit,
    onDismissEdit: (ProposedSandboxEdit) -> Unit,
    onDismissAllEdits: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(entries.size, proposedEdits.size) {
        if (entries.isNotEmpty()) {
            listState.animateScrollToItem(entries.lastIndex)
        }
    }

    Column(modifier = modifier.background(EspressoBg)) {
        // Warm espresso terminal status bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(WalnutSurface)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(SoftSage))
                Text(
                    text = "$cwd · ${formatBytes(totalSize)} · $executionModeLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = WarmStone
                )
            }
            Surface(
                onClick = onUndo,
                enabled = undoCount > 0,
                shape = RoundedCornerShape(10.dp),
                color = if (undoCount > 0) DeepClayContainer else WalnutSurface,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sandbox_undo_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Outlined.Undo,
                        contentDescription = "Undo last sandbox edit",
                        tint = if (undoCount > 0) CreamParchment else WarmStone.copy(alpha = 0.5f),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Undo ($undoCount)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = if (undoCount > 0) CreamParchment else WarmStone.copy(alpha = 0.5f)
                    )
                }
            }
        }
        HorizontalDivider(color = HairlineDark)

        // Proposed AI edits approval cards
        AnimatedVisibility(visible = proposedEdits.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SoftTerracottaContainer.copy(alpha = 0.65f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Proposed edits (${proposedEdits.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = SoftTerracottaOnContainer
                    )
                    TextButton(onClick = onDismissAllEdits) {
                        Text("Dismiss all", color = SoftTerracottaOnContainer)
                    }
                }
                proposedEdits.take(3).forEach { edit ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = WalnutSurface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, HairlineDark, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = edit.summary,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = SoftTerracotta
                            )
                            Text(
                                text = edit.newContent.lines().take(5).joinToString("\n"),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp),
                                color = CreamParchment,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onApplyEdit(edit) },
                                    modifier = Modifier.testTag("sandbox_apply_edit_button")
                                ) { Text("Apply edit") }
                                OutlinedButton(onClick = { onDismissEdit(edit) }) {
                                    Text("Dismiss", color = CreamParchment)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Scrollable terminal output
        SelectionContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(entries, key = { it.id }) { entry ->
                    val color = when (entry.kind) {
                        TerminalLineKind.COMMAND -> SoftTerracotta
                        TerminalLineKind.OUTPUT -> CreamParchment
                        TerminalLineKind.ERROR -> SoftRose
                        TerminalLineKind.SUCCESS -> SoftSage
                        TerminalLineKind.AGENT -> SoftAmber
                        TerminalLineKind.DIFF -> SoftSage
                    }
                    val prefix = when (entry.kind) {
                        TerminalLineKind.AGENT -> "✦ "
                        TerminalLineKind.SUCCESS -> "✓ "
                        TerminalLineKind.ERROR -> "✗ "
                        else -> ""
                    }
                    Text(
                        text = "$prefix${entry.text}",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = if (entry.kind == TerminalLineKind.COMMAND) FontWeight.Medium else FontWeight.Normal,
                            color = color
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (isAgentBusy) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = SoftAmber,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Agent inspecting ~/kelvin_sandbox…",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = SoftAmber
                            )
                        }
                    }
                }
            }
        }

        // Quick command chip bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(WalnutSurface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ls", "tree", "status", "diff", "cat hello.py", "undo", "help", "clear").forEach { cmd ->
                Surface(
                    onClick = { onQuickCommand(cmd) },
                    shape = RoundedCornerShape(10.dp),
                    color = DeepClayContainer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .border(1.dp, HairlineDark, RoundedCornerShape(10.dp))
                ) {
                    Text(
                        text = cmd,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = CreamParchment,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = HairlineDark)

        // Prompt composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(WalnutSurface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (agentMode) "✦" else "$",
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (agentMode) SoftAmber else SoftTerracotta
                )
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(EspressoBg, RoundedCornerShape(12.dp))
                    .border(1.dp, HairlineDark, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (inputText.isEmpty()) {
                    Text(
                        text = if (agentMode) "Ask coding agent to inspect or edit…" else "Enter command (e.g. ls, grep, cat, write)…",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = WarmStone.copy(alpha = 0.65f)
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        color = CreamParchment
                    ),
                    cursorBrush = SolidColor(SoftTerracotta),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSubmit() }),
                    modifier = Modifier.fillMaxWidth().testTag("sandbox_command_input")
                )
            }
            Surface(
                onClick = onSubmit,
                enabled = inputText.isNotBlank() && !isAgentBusy,
                shape = CircleShape,
                color = if (inputText.isNotBlank() && !isAgentBusy) SoftTerracotta else DeepClayContainer,
                modifier = Modifier.size(48.dp).testTag("sandbox_run_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Run command or ask agent",
                        tint = if (inputText.isNotBlank() && !isAgentBusy) EspressoBg else WarmStone,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FileExplorerEditorPane(
    files: List<SandboxFileItem>,
    selectedPath: String?,
    editorContent: String,
    editorDirty: Boolean,
    onSelectFile: (String) -> Unit,
    onEditorChange: (String) -> Unit,
    onSave: () -> Unit,
    onNewFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalKelvinColors.current
    Column(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        // Explorer strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(extra.surfaceSoft)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Workspace Files · ~/kelvin_sandbox",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            IconButton(
                onClick = onNewFile,
                modifier = Modifier.testTag("sandbox_new_file_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Create new sandbox file")
            }
        }
        HorizontalDivider(color = extra.hairline)

        // File selector chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            files.forEach { item ->
                if (!item.isDirectory) {
                    FilterChip(
                        selected = item.relativePath == selectedPath,
                        onClick = { onSelectFile(item.relativePath) },
                        leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = {
                            Text(
                                item.relativePath,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                        }
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extra.surfaceSoft
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text(item.relativePath + "/", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = extra.hairline)

        // Active File Editor
        if (selectedPath == null) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Select a file or tap + to create one inside Kelvin's private sandbox.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (editorDirty) "$selectedPath •" else selectedPath,
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.primary
                )
                Button(
                    onClick = onSave,
                    enabled = editorDirty,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("sandbox_save_file_button")
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save")
                }
            }
            OutlinedTextField(
                value = editorContent,
                onValueChange = onEditorChange,
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .testTag("sandbox_editor_input")
            )
        }

        Surface(
            color = extra.surfaceSoft,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
        ) {
            Text(
                text = "App-private sandbox · Commands stay strictly inside ~/kelvin_sandbox (no unrestricted root shell).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}
