package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ProviderConfigEntity
import com.example.data.model.ProviderType
import com.example.data.model.safeEnum
import com.example.data.remote.ConnectionTestResult
import com.example.ui.KelvinMainViewModel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKelvinColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: KelvinMainViewModel) {
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val testingProviderId by viewModel.testingProviderId.collectAsStateWithLifecycle()
    val testResults by viewModel.providerTestResults.collectAsStateWithLifecycle()
    val extra = LocalKelvinColors.current

    var editingProvider by remember { mutableStateOf<ProviderConfigEntity?>(null) }
    var showAddCustomDialog by remember { mutableStateOf(false) }
    var hfTokenInput by remember { mutableStateOf("") }
    var thresholdSlider by remember(prefs.storageThresholdPercent) {
        mutableFloatStateOf(prefs.storageThresholdPercent.toFloat())
    }
    var concurrencySlider by remember(prefs.maxConcurrentAgents) {
        mutableFloatStateOf(prefs.maxConcurrentAgents.toFloat())
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 700.dp
        val contentMaxWidth = if (isTablet) 960.dp else 640.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = if (isTablet) 24.dp else 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth)) {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Manage API keys, local server endpoints, per-model history privacy, and resource safety limits. All secrets stay encrypted on-device with Android Keystore AES-256-GCM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Hugging Face Token + Safety Controls (side-by-side on tablet!)
            item {
                val hasHf = viewModel.modelsViewModel.hasHuggingFaceToken()
                val hfCard: @Composable (Modifier) -> Unit = { mod ->
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = extra.elevatedCard,
                        modifier = mod.border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Hugging Face Token", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Optional · Unlocks gated repos & HF Router inference",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TagBadge(if (hasHf) "Saved" else "Optional", emphasized = hasHf)
                            }
                            OutlinedTextField(
                                value = hfTokenInput,
                                onValueChange = { hfTokenInput = it },
                                label = { Text(if (hasHf) "Replace HF token (hf_…)" else "Enter HF token (hf_…)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().testTag("hf_token_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        viewModel.modelsViewModel.saveHuggingFaceToken(hfTokenInput)
                                        hfTokenInput = ""
                                    },
                                    modifier = Modifier.testTag("save_hf_token_button")
                                ) { Text("Save encrypted") }
                                if (hasHf) {
                                    OutlinedButton(onClick = { viewModel.modelsViewModel.saveHuggingFaceToken("") }) {
                                        Text("Clear")
                                    }
                                }
                            }
                        }
                    }
                }

                val safetyCard: @Composable (Modifier) -> Unit = { mod ->
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = extra.elevatedCard,
                        modifier = mod.border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Tune, contentDescription = null, tint = extra.sage)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Safety & Resource Limits", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                "Storage cutoff (Q87): ${thresholdSlider.toInt()}%",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                            Slider(
                                value = thresholdSlider,
                                onValueChange = { thresholdSlider = it },
                                valueRange = 25f..98f,
                                onValueChangeFinished = { viewModel.setStorageThreshold(thresholdSlider.toInt()) }
                            )
                            Text(
                                "Max concurrent agents (Q50): ${concurrencySlider.toInt()}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                            Slider(
                                value = concurrencySlider,
                                onValueChange = { concurrencySlider = it },
                                valueRange = 1f..6f,
                                steps = 4,
                                onValueChangeFinished = { viewModel.setMaxConcurrentAgents(concurrencySlider.toInt()) }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Adaptive Orchestrator learning", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = prefs.adaptiveLearningEnabled, onCheckedChange = viewModel::setAdaptiveLearning)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Auto-update models (Q98)", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = prefs.autoModelUpdates, onCheckedChange = viewModel::setAutoModelUpdates)
                            }
                        }
                    }
                }

                if (isTablet) {
                    Row(
                        modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        hfCard(Modifier.weight(1f))
                        safetyCard(Modifier.weight(1f))
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        hfCard(Modifier.fillMaxWidth())
                        safetyCard(Modifier.fillMaxWidth())
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Inference Providers & Local Servers",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { showAddCustomDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_custom_provider_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Custom")
                    }
                }
            }

            // Two-column provider cards on tablets!
            if (isTablet) {
                items(providers.chunked(2)) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        pair.forEach { provider ->
                            ProviderConfigCard(
                                provider = provider,
                                hasKey = viewModel.hasProviderSecret(provider.id) ||
                                    (safeEnum(provider.providerType, ProviderType.LOCAL_OPENAI) == ProviderType.HUGGINGFACE &&
                                        viewModel.modelsViewModel.hasHuggingFaceToken()),
                                isTesting = testingProviderId == provider.id,
                                testResult = testResults[provider.id],
                                onTest = { viewModel.testProviderConnection(provider) },
                                onDelete = if (provider.id.startsWith("custom_")) {
                                    { viewModel.deleteCustomProvider(provider) }
                                } else null,
                                onToggleHistory = { viewModel.toggleProviderHistory(provider) },
                                onToggleNetworkWarning = { viewModel.toggleProviderNetworkWarning(provider) },
                                onConfigure = { editingProvider = provider },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            } else {
                items(providers, key = { it.id }) { provider ->
                    ProviderConfigCard(
                        provider = provider,
                        hasKey = viewModel.hasProviderSecret(provider.id) ||
                            (safeEnum(provider.providerType, ProviderType.LOCAL_OPENAI) == ProviderType.HUGGINGFACE &&
                                viewModel.modelsViewModel.hasHuggingFaceToken()),
                        isTesting = testingProviderId == provider.id,
                        testResult = testResults[provider.id],
                        onTest = { viewModel.testProviderConnection(provider) },
                        onDelete = if (provider.id.startsWith("custom_")) {
                            { viewModel.deleteCustomProvider(provider) }
                        } else null,
                        onToggleHistory = { viewModel.toggleProviderHistory(provider) },
                        onToggleNetworkWarning = { viewModel.toggleProviderNetworkWarning(provider) },
                        onConfigure = { editingProvider = provider },
                        modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth)
                    )
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = extra.surfaceSoft,
                    modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth)
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = extra.sage)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "Security boundary: Local HTTP is permitted only for loopback addresses (127.0.0.1, localhost, 10.0.2.2) so Ollama or Termux llama.cpp works safely; external providers strictly require HTTPS.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAddCustomDialog) {
        var displayName by remember { mutableStateOf("") }
        var selectedType by remember { mutableStateOf(ProviderType.OPENAI) }
        var baseUrl by remember { mutableStateOf(ProviderType.OPENAI.defaultBaseUrl) }
        var modelId by remember { mutableStateOf("") }
        var apiKey by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCustomDialog = false },
            title = { Text("Add Custom Provider") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("API format", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            ProviderType.OPENAI to "OpenAI",
                            ProviderType.LOCAL_OPENAI to "Local",
                            ProviderType.GEMINI to "Gemini",
                            ProviderType.ANTHROPIC to "Anthropic",
                            ProviderType.OPENROUTER to "OpenRouter"
                        ).forEach { (type, label) ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = {
                                    selectedType = type
                                    baseUrl = type.defaultBaseUrl
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Display name (e.g. Groq, LM Studio)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_provider_name_input")
                    )
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_provider_url_input")
                    )
                    OutlinedTextField(
                        value = modelId,
                        onValueChange = { modelId = it },
                        label = { Text("Default model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_provider_model_input")
                    )
                    if (selectedType.requiresApiKey) {
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("API Key (encrypted on-device)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("custom_provider_key_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addCustomProvider(
                            displayName = displayName,
                            providerType = selectedType,
                            baseUrl = baseUrl,
                            defaultModelId = modelId,
                            apiKey = apiKey.takeIf { it.isNotBlank() }
                        )
                        showAddCustomDialog = false
                    },
                    enabled = baseUrl.isNotBlank()
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCustomDialog = false }) { Text("Cancel") }
            }
        )
    }

    editingProvider?.let { p ->
        var baseUrl by remember(p.id) { mutableStateOf(p.baseUrl) }
        var modelId by remember(p.id) { mutableStateOf(p.defaultModelId) }
        var apiKey by remember(p.id) { mutableStateOf("") }
        val type = safeEnum(p.providerType, ProviderType.LOCAL_OPENAI)
        AlertDialog(
            onDismissRequest = { editingProvider = null },
            title = { Text(p.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = modelId,
                        onValueChange = { modelId = it },
                        label = { Text("Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (type.requiresApiKey) {
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("API Key (leave blank to keep current)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("provider_api_key_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveProvider(
                        p.copy(baseUrl = baseUrl.trim(), defaultModelId = modelId.trim()),
                        apiKeyInput = apiKey.takeIf { it.isNotBlank() }
                    )
                    editingProvider = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingProvider = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProviderConfigCard(
    provider: ProviderConfigEntity,
    hasKey: Boolean,
    isTesting: Boolean,
    testResult: ConnectionTestResult?,
    onTest: () -> Unit,
    onDelete: (() -> Unit)?,
    onToggleHistory: () -> Unit,
    onToggleNetworkWarning: () -> Unit,
    onConfigure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalKelvinColors.current
    val type = safeEnum(provider.providerType, ProviderType.LOCAL_OPENAI)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = extra.elevatedCard,
        modifier = modifier.border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(provider.displayName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${provider.defaultModelId} · ${provider.baseUrl}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TagBadge(
                    text = when {
                        !type.requiresApiKey -> "Local"
                        hasKey -> "Key set"
                        else -> "No key"
                    },
                    emphasized = hasKey || !type.requiresApiKey,
                    isWarning = type.requiresApiKey && !hasKey
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete custom provider",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            if (testResult != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (testResult.ok) extra.sageContainer else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = testResult.message,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = if (testResult.ok) extra.onSageContainer else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            HorizontalDivider(color = extra.hairline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Share full chat history (Q9)", style = MaterialTheme.typography.bodySmall)
                Switch(checked = provider.historySharingEnabled, onCheckedChange = { onToggleHistory() })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Network privacy warnings (Q101)", style = MaterialTheme.typography.bodySmall)
                Switch(checked = provider.networkWarningsEnabled, onCheckedChange = { onToggleNetworkWarning() })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onConfigure,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("configure_provider_${provider.id}")
                ) {
                    Text(if (type.requiresApiKey) "Configure & key" else "Configure")
                }
                OutlinedButton(
                    onClick = onTest,
                    enabled = !isTesting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("test_provider_${provider.id}")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Test")
                    }
                }
            }
        }
    }
}
