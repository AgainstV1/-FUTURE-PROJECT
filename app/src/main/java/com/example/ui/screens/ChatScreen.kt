package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.localai.LocalModelEngine
import com.example.data.localai.LocalModelState
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ExecutionMode
import com.example.data.model.MessageRole
import com.example.data.model.MessageStatus
import com.example.data.model.ProgressVerbosity
import com.example.data.model.SelectableModel
import com.example.data.model.WorkspaceMode
import com.example.data.model.safeEnum
import com.example.ui.KelvinMainViewModel
import com.example.ui.components.rememberDeviceCredentialLauncher
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKelvinColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    viewModel: KelvinMainViewModel,
    showModelPicker: Boolean,
    onDismissModelPicker: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    onShowModelPicker: () -> Unit
) {
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConvId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val selectableModels by viewModel.selectableModels.collectAsStateWithLifecycle()
    val selectedModelId by viewModel.selectedModelId.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val pendingSafe by viewModel.pendingSafeApproval.collectAsStateWithLifecycle()
    val pendingOutage by viewModel.pendingOutage.collectAsStateWithLifecycle()
    val activityLogs by viewModel.activityLogs.collectAsStateWithLifecycle()

    var composerText by remember { mutableStateOf("") }
    var showActivitySheet by remember { mutableStateOf(false) }
    var showUnrestrictedDialog by remember { mutableStateOf(false) }
    var dontAskUnrestricted by remember { mutableStateOf(false) }
    var persistentCheckStep by remember { mutableIntStateOf(0) }

    val launchCredentialCheck = rememberDeviceCredentialLauncher(
        onSuccess = {
            if (persistentCheckStep == 1) {
                persistentCheckStep = 2
                viewModel.emitToast("First confirmation passed — confirm once more to enable Persistent Mode.")
            } else if (persistentCheckStep == 2) {
                persistentCheckStep = 0
                viewModel.setPersistentMode(true)
            }
        },
        onUnavailable = { reason ->
            persistentCheckStep = 0
            viewModel.emitToast(reason)
        }
    )

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val extra = LocalKelvinColors.current

    Column(modifier = Modifier.fillMaxSize()) {
        // Conversation tabs strip when multiple conversations exist
        if (conversations.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                conversations.forEach { conv ->
                    FilterChip(
                        selected = conv.id == activeConvId,
                        onClick = { viewModel.selectConversation(conv.id) },
                        label = {
                            Text(
                                conv.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 140.dp)
                            )
                        }
                    )
                }
                IconButton(onClick = { viewModel.openNewConversation(WorkspaceMode.CHAT, separateTab = true) }) {
                    Icon(Icons.Outlined.Add, contentDescription = "New conversation")
                }
            }
        }

        // Message stream or Calm Welcome Screen
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                WelcomeHomeCard(
                    selectedMode = prefs.defaultExecutionMode,
                    onboardingChosen = prefs.onboardingModeChosen,
                    onPickMode = { mode ->
                        if (mode == ExecutionMode.UNRESTRICTED && !prefs.skipUnrestrictedConfirm) {
                            showUnrestrictedDialog = true
                        } else {
                            viewModel.setExecutionMode(mode)
                        }
                    },
                    onOpenModels = onOpenModels,
                    onOpenSettings = onOpenSettings
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().widthIn(max = 780.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            MessageBubble(msg)
                        }
                    if (isSending) {
                        item {
                            Row(
                                modifier = Modifier.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Waiting for selected model…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                }
            }
        }

        // Outage Pause Card (Q63: Never silently switch)
        AnimatedVisibility(visible = pendingOutage != null) {
            pendingOutage?.let { outage ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = extra.warningContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "${outage.modelLabel} paused (no silent switch)",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(outage.message, style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = viewModel::retryOutagePrompt) { Text("Retry") }
                            OutlinedButton(onClick = onShowModelPicker) { Text("Switch model") }
                            TextButton(onClick = viewModel::dismissOutage) { Text("Dismiss") }
                        }
                    }
                }
            }
        }

        // Execution mode + Agent controls + Composer
        Surface(
            color = extra.surfaceSoft,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 780.dp)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExecutionMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.defaultExecutionMode == mode,
                            onClick = {
                                if (mode == ExecutionMode.UNRESTRICTED && !prefs.skipUnrestrictedConfirm) {
                                    showUnrestrictedDialog = true
                                } else {
                                    viewModel.setExecutionMode(mode)
                                }
                            },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}")
                        )
                    }
                    FilterChip(
                        selected = prefs.agentEnabled,
                        onClick = { viewModel.setAgentEnabled(!prefs.agentEnabled) },
                        label = { Text(if (prefs.agentEnabled) "Agent On" else "Chat Only") }
                    )
                    if (prefs.defaultExecutionMode == ExecutionMode.UNRESTRICTED) {
                        FilterChip(
                            selected = prefs.persistentModeEnabled,
                            onClick = {
                                if (prefs.persistentModeEnabled) {
                                    viewModel.setPersistentMode(false)
                                } else {
                                    persistentCheckStep = 1
                                    launchCredentialCheck(
                                        "Persistent Mode (1 of 2)",
                                        "Confirm lock screen to authorize background checkpointed tasks."
                                    )
                                }
                            },
                            leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Persistent") }
                        )
                    }
                    IconButton(
                        onClick = { showActivitySheet = true },
                        modifier = Modifier.testTag("activity_history_button")
                    ) {
                        Icon(Icons.Outlined.History, contentDescription = "Open Agent activity history & rollback")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = composerText,
                        onValueChange = { composerText = it },
                        placeholder = {
                            Text(if (prefs.agentEnabled) "Message Kelvin or type /goal…" else "Message Kelvin…")
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        leadingIcon = if (prefs.agentEnabled) {
                            {
                                TextButton(
                                    onClick = {
                                        if (!composerText.startsWith("/goal ")) {
                                            composerText = "/goal $composerText"
                                        }
                                    },
                                    modifier = Modifier.testTag("goal_chip_button")
                                ) {
                                    Text("/goal", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_composer_input")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        onClick = {
                            if (composerText.isNotBlank() && !isSending) {
                                val toSend = composerText
                                composerText = ""
                                viewModel.sendPrompt(toSend)
                            }
                        },
                        shape = CircleShape,
                        color = if (composerText.isNotBlank() && !isSending) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.size(48.dp).testTag("chat_send_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send message",
                                tint = if (composerText.isNotBlank() && !isSending) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                }
            }
        }
    }

    // Safe Mode Approval Dialog for /goal (Q33)
    pendingSafe?.let { approval ->
        AlertDialog(
            onDismissRequest = viewModel::dismissSafePrompt,
            icon = { Icon(Icons.Outlined.Shield, contentDescription = null) },
            title = { Text("Approve /goal task?") },
            text = { Text("${approval.explanation}\n\nTask: \"${approval.promptText.removePrefix("/goal").trim()}\"") },
            confirmButton = {
                Button(onClick = viewModel::approveSafePrompt) { Text("Allow & Run") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissSafePrompt) { Text("Cancel") }
            }
        )
    }

    // Unrestricted Confirmation Dialog (Q34: Don't show me again)
    if (showUnrestrictedDialog) {
        AlertDialog(
            onDismissRequest = { showUnrestrictedDialog = false },
            icon = { Icon(Icons.Outlined.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Switch to Unrestricted?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Unrestricted mode grants maximum autonomy inside Android's actual OS security boundaries. Persistent Mode still requires double lock-screen confirmation.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = dontAskUnrestricted, onCheckedChange = { dontAskUnrestricted = it })
                        Text("Don't show me again", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (dontAskUnrestricted) viewModel.setSkipUnrestrictedConfirm(true)
                    viewModel.setExecutionMode(ExecutionMode.UNRESTRICTED)
                    showUnrestrictedDialog = false
                }) { Text("Enable Unrestricted") }
            },
            dismissButton = {
                TextButton(onClick = { showUnrestrictedDialog = false }) { Text("Stay Safe") }
            }
        )
    }

    // Second confirmation step for Persistent Mode (Q33)
    if (persistentCheckStep == 2) {
        LaunchedEffect(persistentCheckStep) {
            launchCredentialCheck(
                "Persistent Mode (2 of 2)",
                "Final lock-screen confirmation to keep checkpoints active across restarts."
            )
        }
    }

    // Model picker: downloaded models first; API providers folded underneath.
    if (showModelPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val localModels = selectableModels.filter { it.isDownloadedFile }
        val apiProviders = selectableModels.filter { it.isApiProvider }
        var showApiProviders by remember { mutableStateOf(false) }
        val localModelState by LocalModelEngine.state.collectAsStateWithLifecycle()

        ModalBottomSheet(
            onDismissRequest = onDismissModelPicker,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Text("Model", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Downloaded models run on this device. APIs are optional.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Text("On this device", style = MaterialTheme.typography.labelLarge)
                    }
                    if (localModels.isEmpty()) {
                        item {
                            Text(
                                "No model downloaded yet. Download one from Models, then pick it here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(localModels, key = { it.id }) { m ->
                        val selected = m.id == selectedModelId
                        val ready = localModelState as? LocalModelState.Ready
                        val running = ready != null && "downloaded:${ready.modelKey}" == m.id
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else extra.elevatedCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, extra.hairline, RoundedCornerShape(18.dp))
                                .clickable {
                                    viewModel.selectModel(m.id)
                                    onDismissModelPicker()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.label, style = MaterialTheme.typography.titleSmall)
                                    Text(m.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (selected) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                } else if (running) {
                                    TagBadge("Running", emphasized = true)
                                }
                            }
                        }
                    }

                    if (apiProviders.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { showApiProviders = !showApiProviders },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("API providers (${apiProviders.size})", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "Bring your own key — OpenAI, Gemini, Anthropic, Hugging Face, OpenRouter",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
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
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else extra.elevatedCard,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, extra.hairline, RoundedCornerShape(18.dp))
                                        .clickable {
                                            viewModel.selectModel(m.id)
                                            onDismissModelPicker()
                                        }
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
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = (if (m.isProxy) "Proxy / router · " else "Direct · ") + m.apiModelName.orEmpty(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        if (selected) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                        } else {
                                            TagBadge(m.runtimeStatus, isWarning = m.runtimeStatus.contains("Needs"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onDismissModelPicker()
                            onOpenModels()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Download a model") }
                    OutlinedButton(
                        onClick = {
                            onDismissModelPicker()
                            onOpenSettings()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("API keys") }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Activity History & Rollback Drawer (Q37, Q39, Q40)
    if (showActivitySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showActivitySheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Activity & Rollback", style = MaterialTheme.typography.headlineSmall)
                    FilterChip(
                        selected = prefs.progressVerbosity == ProgressVerbosity.DETAILED,
                        onClick = {
                            val next = if (prefs.progressVerbosity == ProgressVerbosity.DETAILED) ProgressVerbosity.MINIMAL else ProgressVerbosity.DETAILED
                            viewModel.setProgressVerbosity(next)
                        },
                        label = { Text(prefs.progressVerbosity.label) }
                    )
                }
                Text(
                    "Full history of model switches, mode changes, and checkpoints.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(activityLogs, key = { it.id }) { log ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = extra.elevatedCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, extra.hairline, RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        log.actionType,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (log.reverted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        log.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (log.reverted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (log.reversible && !log.reverted) {
                                    IconButton(onClick = { viewModel.revertActivityLog(log) }) {
                                        Icon(Icons.Outlined.Restore, contentDescription = "Undo this step")
                                    }
                                } else if (log.reverted) {
                                    TagBadge("Reverted")
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun WelcomeHomeCard(
    selectedMode: ExecutionMode,
    onboardingChosen: Boolean,
    onPickMode: (ExecutionMode) -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val extra = LocalKelvinColors.current
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_kelvin_welcome) else null
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 680.dp)) {
                AsyncImage(
                    model = R.drawable.img_kelvin_welcome,
                    contentDescription = "Kelvin warm studio welcome artwork",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 300.dp)
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(24.dp))
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Calm intelligence, on your terms",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Download any model from Hugging Face in one tap, or connect your own API key and local server. Nothing switches behind your back.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onOpenModels,
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.weight(1f).testTag("welcome_browse_hf_button")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Outlined.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Hugging Face", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("One-tap latest models", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                    }
                }
                Surface(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(20.dp),
                    color = extra.elevatedCard,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, extra.hairline, RoundedCornerShape(20.dp))
                        .testTag("welcome_byok_button")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, tint = extra.sage)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Settings & Keys", style = MaterialTheme.typography.titleSmall)
                        Text("BYOK or Ollama / local", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (!onboardingChosen) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = extra.elevatedCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pick how cautious Kelvin should be", style = MaterialTheme.typography.titleSmall)
                        ExecutionMode.entries.forEach { mode ->
                            val isSelected = selectedMode == mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) extra.sageContainer else extra.surfaceSoft)
                                    .clickable { onPickMode(mode) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mode.label, style = MaterialTheme.typography.labelLarge)
                                    Text(mode.plainSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (isSelected) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = extra.sage)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: ChatMessageEntity) {
    val extra = LocalKelvinColors.current
    val role = safeEnum(msg.role, MessageRole.USER)
    val isUser = role == MessageRole.USER
    val isError = msg.status == MessageStatus.ERROR.name
    val isPaused = msg.status == MessageStatus.PAUSED.name

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Text(
            text = if (isUser) "You" else "${msg.modelLabel} · ${msg.executionMode.lowercase().replaceFirstChar { it.uppercase() }}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            color = when {
                isUser -> MaterialTheme.colorScheme.primary
                isError -> MaterialTheme.colorScheme.errorContainer
                isPaused -> extra.warningContainer
                else -> extra.elevatedCard
            },
            modifier = Modifier
                .widthIn(max = 520.dp)
                .then(
                    if (!isUser && !isError && !isPaused) Modifier.border(1.dp, extra.hairline, RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp))
                    else Modifier
                )
        ) {
            Text(
                text = msg.content,
                style = MaterialTheme.typography.bodyLarge,
                color = when {
                    isUser -> MaterialTheme.colorScheme.onPrimary
                    isError -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}
