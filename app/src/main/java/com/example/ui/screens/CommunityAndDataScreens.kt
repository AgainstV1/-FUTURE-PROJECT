package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.GitHubRepoItem
import com.example.data.sync.currentFirebaseUserOrNull
import com.example.data.sync.isFirebaseInitialized
import com.example.data.sync.onGoogleSignInClicked
import com.example.data.sync.signOutGoogle
import com.example.ui.KelvinMainViewModel
import com.example.ui.components.rememberDeviceCredentialLauncher
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKelvinColors
import kotlinx.coroutines.launch

@Composable
fun GenerativeScreen(
    viewModel: KelvinMainViewModel,
    onOpenModels: () -> Unit,
    onOpenChat: () -> Unit
) {
    val extra = LocalKelvinColors.current
    var prompt by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
                Text("Generative Studio", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Discover image, audio, and video models on Hugging Face, or send creative prompts through your chosen workspace model.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = extra.elevatedCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Quick Creative Prompt", style = MaterialTheme.typography.titleSmall)
                    }
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Describe a concept, storyboard, or image prompt…") },
                        minLines = 3,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (prompt.isNotBlank()) {
                                    viewModel.sendPrompt("Creative studio request: $prompt")
                                    prompt = ""
                                    onOpenChat()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Send to Chat") }
                        OutlinedButton(
                            onClick = onOpenModels,
                            modifier = Modifier.weight(1f)
                        ) { Text("Image Models") }
                    }
                }
            }
        }
    }
}

@Composable
fun CommunityScreen(viewModel: KelvinMainViewModel) {
    val state by viewModel.communityState.collectAsStateWithLifecycle()
    val extra = LocalKelvinColors.current
    val context = LocalContext.current

    var query by remember { mutableStateOf("gguf llm android") }
    var pendingRepo by remember { mutableStateOf<GitHubRepoItem?>(null) }

    val launchCredentialCheck = rememberDeviceCredentialLauncher(
        onSuccess = {
            pendingRepo?.let { repo ->
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(repo.htmlUrl))
                runCatching { context.startActivity(intent) }
                viewModel.emitToast("Lock-screen confirmed. Opening ${repo.fullName}.")
            }
            pendingRepo = null
        },
        onUnavailable = { reason ->
            viewModel.emitToast(reason)
            pendingRepo = null
        }
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 700.dp
        val contentMax = if (isTablet) 960.dp else 640.dp
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = if (isTablet) 24.dp else 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = contentMax)) {
                    Text("Community Hub", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Backed directly by GitHub—no custom central hosting or profiles. Security warnings cannot be disabled (Q24).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Persistent, non-disableable warning banner (Q24)
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = extra.warningContainer,
                    modifier = Modifier.fillMaxWidth().widthIn(max = contentMax)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = extra.warning)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Automated warning active: third-party forks, LoRAs, and runtimes are community-maintained and unverified unless signed by the project owner.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().widthIn(max = contentMax),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Search GitHub forks, skills, LoRAs…") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { viewModel.refreshCommunityHub(query) }) { Text("Go") }
                }
            }

            if (state.loading) {
                item {
                    Row(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                }
            }
            state.error?.let { err ->
                item {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }

            if (isTablet) {
                items(state.repos.chunked(2)) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth().widthIn(max = contentMax),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { repo ->
                            CommunityRepoCard(
                                repo = repo,
                                onOpen = { pendingRepo = repo },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            } else {
                items(state.repos, key = { it.id }) { repo ->
                    CommunityRepoCard(
                        repo = repo,
                        onOpen = { pendingRepo = repo },
                        modifier = Modifier.fillMaxWidth().widthIn(max = contentMax)
                    )
                }
            }
        }
    }

    // Security Gate (Q14: Delete/Cancel or Download Anyway behind lock-screen confirmation)
    pendingRepo?.let { repo ->
        AlertDialog(
            onDismissRequest = { pendingRepo = null },
            icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = extra.warning) },
            title = { Text("Community Security Check") },
            text = {
                Text("Proceeding opens ${repo.fullName} outside Kelvin's sandbox. Automated checks cannot guarantee safety. Proceeding requires Android lock-screen confirmation.")
            },
            confirmButton = {
                Button(onClick = {
                    launchCredentialCheck(
                        "Confirm external community item",
                        "Verify identity to proceed to ${repo.fullName}."
                    )
                }) { Text("Open Anyway") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRepo = null }) { Text("Delete / Cancel") }
            }
        )
    }
}

@Composable
private fun CommunityRepoCard(
    repo: GitHubRepoItem,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalKelvinColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = extra.elevatedCard,
        modifier = modifier.border(1.dp, extra.hairline, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(repo.fullName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        repo.description ?: "No description provided.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
                IconButton(onClick = onOpen) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = "Inspect repository with security check")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TagBadge("★ ${repo.stars}")
                repo.language?.let { TagBadge(it) }
                TagBadge("Unverified community", isWarning = true)
            }
        }
    }
}

@Composable
fun DataSyncScreen(viewModel: KelvinMainViewModel) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val syncBusy by viewModel.syncBusy.collectAsStateWithLifecycle()
    val pendingDelete by viewModel.pendingDeleteConvMemories.collectAsStateWithLifecycle()
    val extra = LocalKelvinColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val cloudSyncConfigured = remember(context) { isFirebaseInitialized(context) }
    var currentUser by remember { mutableStateOf(currentFirebaseUserOrNull(context)) }
    var isSigningIn by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 780.dp)) {
                Text("Data & Cloud Sync", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "All data stays local on this device by default. Sign in with Google only if you want optional encrypted cloud backup of chats, memories, and settings (API keys and weight files never leave your device).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Optional Google Sign-In Cloud Sync Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = extra.elevatedCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 780.dp)
                    .border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Optional Google Cloud Sync", style = MaterialTheme.typography.titleSmall)
                            Text(
                                when {
                                    currentUser != null -> currentUser?.email ?: "Connected"
                                    !cloudSyncConfigured -> "Local-only build · Firebase not configured"
                                    else -> "Off · Strictly local storage"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TagBadge(
                            text = if (currentUser != null) "Connected" else "Local",
                            emphasized = currentUser != null
                        )
                    }

                    if (!cloudSyncConfigured && currentUser == null) {
                        Text(
                            "This build was compiled without google-services.json, so optional Google Cloud Sync is disabled. All chats, memories, and settings work offline on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (currentUser == null) {
                        Button(
                            onClick = {
                                isSigningIn = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        currentUser = currentFirebaseUserOrNull(context)
                                        viewModel.emitToast("Signed in with Google for optional sync")
                                    },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        viewModel.emitToast(msg)
                                    },
                                    onAuthCancelled = { isSigningIn = false }
                                )
                            },
                            enabled = !isSigningIn && cloudSyncConfigured,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().testTag("google_sign_in_button")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                            } else {
                                Text(if (cloudSyncConfigured) "Sign in with Google" else "Cloud Sync unavailable (local-only build)")
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = viewModel::syncUpToCloud,
                                enabled = !syncBusy,
                                modifier = Modifier.weight(1f).testTag("cloud_push_button")
                            ) { Text(if (syncBusy) "Syncing…" else "Back up") }
                            OutlinedButton(
                                onClick = viewModel::syncDownFromCloud,
                                enabled = !syncBusy,
                                modifier = Modifier.weight(1f).testTag("cloud_pull_button")
                            ) { Text("Restore") }
                        }
                        TextButton(
                            onClick = {
                                signOutGoogle(credentialManager, scope) {
                                    currentUser = null
                                    viewModel.emitToast("Signed out · Local data retained")
                                }
                            }
                        ) { Text("Sign out (keep local data)") }
                    }
                }
            }
        }

        // Global Pooled / Isolated Context Toggle (Q6) + Export (Q65)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = extra.elevatedCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 780.dp)
                    .border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Share context across modes (Q6)", style = MaterialTheme.typography.titleSmall)
                            Text("Turn off to isolate Chat, Generative, and Kelvin Code.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = prefs.contextPooled, onCheckedChange = viewModel::setContextPooled)
                    }
                    HorizontalDivider(color = extra.hairline)
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val json = viewModel.buildExportJson()
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    putExtra(Intent.EXTRA_TEXT, json)
                                    type = "application/json"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Export Kelvin data"))
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("export_data_button")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export conversations & memories (JSON)")
                    }
                }
            }
        }

        // Conversations Manager (Q66 selective memory deletion!)
        item {
            Text(
                "Local Conversations (${conversations.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().widthIn(max = 780.dp)
            )
        }
        items(conversations, key = { it.id }) { conv ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = extra.elevatedCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 780.dp)
                    .border(1.dp, extra.hairline, RoundedCornerShape(18.dp))
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(conv.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${conv.mode} · ${if (conv.separateTab) "Separate tab" else "Unified"}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { viewModel.requestDeleteConversation(conv) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete conversation", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // Memories list
        item {
            Text(
                "Agent Long-Term Memories (${memories.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().widthIn(max = 780.dp)
            )
        }
        items(memories, key = { it.id }) { mem ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = extra.surfaceSoft,
                modifier = Modifier.fillMaxWidth().widthIn(max = 780.dp)
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(mem.summary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete memory")
                    }
                }
            }
        }
    }

    // Q66: Ask whether derived memories should also be deleted
    pendingDelete?.let { (conv, memCount) ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteConversationDialog,
            title = { Text("Delete derived memories too?") },
            text = {
                Text("\"${conv.title}\" contributed $memCount memory ${if (memCount == 1) "note" else "notes"}. Should Kelvin keep those memories or delete them with the chat?")
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmDeleteConversation(deleteDerivedMemories = true) }) {
                    Text("Delete both")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.confirmDeleteConversation(deleteDerivedMemories = false) }) {
                    Text("Keep memories")
                }
            }
        )
    }
}
