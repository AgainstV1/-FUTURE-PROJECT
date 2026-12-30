package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.device.formatBytes
import com.example.ui.KelvinMainViewModel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKelvinColors

@Composable
fun OrchestratorScreen(viewModel: KelvinMainViewModel) {
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val avoidList by viewModel.avoidList.collectAsStateWithLifecycle()
    val selectableModels by viewModel.selectableModels.collectAsStateWithLifecycle()
    val extra = LocalKelvinColors.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 700.dp
        val contentMax = if (isTablet) 980.dp else 640.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = if (isTablet) 24.dp else 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = contentMax),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Orchestrator", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "You lead → Orchestrator coordinates → Agents execute. If unavailable, work pauses and asks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = viewModel::refreshTelemetry) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh telemetry")
                }
            }
        }

        // Real Hardware Telemetry + Orchestrator Model (side-by-side on tablets!)
        item {
            val telemetryCard: @Composable (Modifier) -> Unit = { mod ->
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = extra.elevatedCard,
                    modifier = mod.border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TelemetryGauge(
                            icon = { Icon(Icons.Outlined.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            label = "Memory (RAM)",
                            detail = "${formatBytes(telemetry.availableRamBytes)} free / ${formatBytes(telemetry.totalRamBytes)}",
                            fraction = telemetry.ramUsedFraction,
                            isWarning = telemetry.lowMemory || telemetry.ramUsedFraction > 0.85f
                        )
                        TelemetryGauge(
                            icon = { Icon(Icons.Outlined.Storage, contentDescription = null, tint = extra.sage) },
                            label = "Internal Storage (${prefs.storageThresholdPercent}% cutoff)",
                            detail = "${telemetry.internalUsedPercent}% used · ${formatBytes(telemetry.internalFreeBytes)} free",
                            fraction = telemetry.internalUsedFraction,
                            isWarning = telemetry.internalUsedPercent >= prefs.storageThresholdPercent
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extra.surfaceSoft,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, tint = extra.sage)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text("${telemetry.batteryPercent}%", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            if (telemetry.batteryCharging) "Charging · ${telemetry.batteryHealthLabel}" else telemetry.batteryHealthLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extra.surfaceSoft,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Outlined.Thermostat,
                                        contentDescription = null,
                                        tint = if (telemetry.batteryTempCelsius >= 40f) extra.warning else extra.sage
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text("${telemetry.batteryTempCelsius} °C", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            if (telemetry.batteryTempCelsius >= 40f) "Warm" else "Nominal",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val headModelCard: @Composable (Modifier) -> Unit = { mod ->
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = extra.elevatedCard,
                    modifier = mod.border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Head Orchestrator model (Q43)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "One Head Orchestrator keeps headroom healthy. Choosing a cloud Orchestrator does not authorize other agents to use the cloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        selectableModels.take(5).forEach { model ->
                            FilterChip(
                                selected = prefs.orchestratorModelId == model.id,
                                onClick = { viewModel.setOrchestratorModelId(model.id) },
                                label = { Text(model.label) }
                            )
                        }
                    }
                }
            }

            if (isTablet) {
                Row(
                    modifier = Modifier.fillMaxWidth().widthIn(max = contentMax),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    telemetryCard(Modifier.weight(1f))
                    headModelCard(Modifier.weight(1f))
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = contentMax),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    telemetryCard(Modifier.fillMaxWidth())
                    headModelCard(Modifier.fillMaxWidth())
                }
            }
        }

        // Parallel Agent Tasks & Overrides (Q48, Q54)
        item {
            Text(
                "Tasks & checkpoints (${tasks.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().widthIn(max = contentMax)
            )
        }
        if (tasks.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = extra.surfaceSoft,
                    modifier = Modifier.fillMaxWidth().widthIn(max = contentMax)
                ) {
                    Text(
                        "No active /goal tasks yet. Start one from Chat using /goal to watch checkpoints and priority overrides here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(tasks, key = { it.id }) { task ->
                val pLabel = when (task.priority) {
                    1 -> "P1 High"
                    2 -> "P2 Normal"
                    else -> "P3 Low"
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = extra.elevatedCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = contentMax)
                        .border(1.dp, extra.hairline, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(task.goal, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TagBadge(task.status, emphasized = task.status == "ACTIVE")
                            TagBadge(pLabel)
                            if (task.cloudTask || task.protectedFlag) TagBadge("Protected")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { viewModel.cycleTaskPriority(task) }) { Text("Priority") }
                            OutlinedButton(onClick = { viewModel.toggleTaskProtection(task) }) {
                                Text(if (task.protectedFlag) "Unprotect" else "Protect")
                            }
                            if (task.status == "ACTIVE") {
                                OutlinedButton(onClick = { viewModel.terminateTask(task) }) { Text("Pause") }
                            }
                        }
                    }
                }
            }
        }

        // Accountability Avoid List (Q108)
        item {
            Text(
                "Avoid List · Accountability (Q108)",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().widthIn(max = contentMax)
            )
        }
        if (avoidList.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = extra.sageContainer,
                    modifier = Modifier.fillMaxWidth().widthIn(max = contentMax)
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = extra.sage)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "No recorded mistakes yet. When an Agent or provider fails, the Orchestrator logs the cause and mitigation here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.onSageContainer
                        )
                    }
                }
            }
        } else {
            items(avoidList, key = { it.id }) { entry ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = extra.elevatedCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = contentMax)
                        .border(1.dp, extra.hairline, RoundedCornerShape(18.dp))
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(entry.mistakeSummary, style = MaterialTheme.typography.titleSmall)
                            Text("Cause: ${entry.cause}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Plan: ${entry.resolution}", style = MaterialTheme.typography.bodySmall, color = extra.sage)
                        }
                        IconButton(onClick = { viewModel.deleteAvoidEntry(entry.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove Avoid List entry")
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
fun DiagnosticsScreen(viewModel: KelvinMainViewModel) {
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val extra = LocalKelvinColors.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val contentMax = if (maxWidth >= 700.dp) 760.dp else 640.dp
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = contentMax)) {
                    Text("Diagnostics", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "On-demand thermal, battery, and storage health check within Android's real OS security boundaries.",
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
                        .widthIn(max = contentMax)
                        .border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.HealthAndSafety, contentDescription = null, tint = extra.sage)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Live Health Snapshot", style = MaterialTheme.typography.titleMedium)
                        }
                        HorizontalDivider(color = extra.hairline)
                        DiagRow("Device", "${telemetry.manufacturer} ${telemetry.model} (API ${telemetry.sdkInt})")
                        DiagRow("ABIs", telemetry.cpuAbis.joinToString(", "))
                        DiagRow("CPU cores", telemetry.cpuCores.toString())
                        DiagRow("Thermal reading", "${telemetry.batteryTempCelsius} °C (${if (telemetry.batteryTempCelsius >= 40f) "Elevated" else "Normal"})")
                        DiagRow("Battery health", "${telemetry.batteryPercent}% · ${telemetry.batteryHealthLabel}")
                        DiagRow("RAM headroom", "${formatBytes(telemetry.availableRamBytes)} free / ${formatBytes(telemetry.totalRamBytes)}")
                        DiagRow("Storage used", "${telemetry.internalUsedPercent}% (cutoff ${prefs.storageThresholdPercent}%)")
                        DiagRow("External storage", if (telemetry.externalAvailable) "${formatBytes(telemetry.externalFreeBytes)} free" else "Not mounted")
                        Button(
                            onClick = {
                                viewModel.refreshTelemetry()
                                viewModel.emitToast("Diagnostics refreshed")
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Run fresh check")
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = extra.warningContainer,
                    modifier = Modifier.fillMaxWidth().widthIn(max = contentMax)
                ) {
                    Text(
                        "Honest limit (Q86): Standard Android apps cannot inspect other apps' private memory or guarantee detection of every virus or malware. If heat spikes without an obvious cause, Kelvin reduces background workload and pauses heavy tasks at safe checkpoints.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryGauge(
    icon: @Composable () -> Unit,
    label: String,
    detail: String,
    fraction: Float,
    isWarning: Boolean
) {
    val extra = LocalKelvinColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                detail,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = if (isWarning) extra.warning else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            color = if (isWarning) extra.warning else MaterialTheme.colorScheme.primary,
            trackColor = extra.surfaceSoft,
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily))
    }
}
