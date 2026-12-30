package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.device.DeviceTelemetry
import com.example.data.device.formatBytes
import com.example.data.model.AdaptationProfileEntity
import com.example.data.model.LayoutDensity
import com.example.data.model.OptimizationGoal
import com.example.data.model.ThemePosture
import com.example.data.model.safeEnum
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKelvinColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeviceAdaptationSheet(
    profile: AdaptationProfileEntity,
    telemetry: DeviceTelemetry,
    onSave: (AdaptationProfileEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        DeviceAdaptationPanelContent(
            profile = profile,
            telemetry = telemetry,
            onSave = {
                onSave(it)
                onDismiss()
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceAdaptationPanelContent(
    profile: AdaptationProfileEntity,
    telemetry: DeviceTelemetry,
    onSave: (AdaptationProfileEntity) -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val extra = LocalKelvinColors.current
    var phoneModel by remember(profile.phoneModelLabel) {
        mutableStateOf(profile.phoneModelLabel.ifBlank { "${telemetry.manufacturer} ${telemetry.model}" })
    }
    var goal by remember(profile.optimizationGoal) {
        mutableStateOf(safeEnum(profile.optimizationGoal, OptimizationGoal.BALANCED))
    }
    var density by remember(profile.layoutDensity) {
        mutableStateOf(safeEnum(profile.layoutDensity, LayoutDensity.AIRY))
    }
    var themePosture by remember(profile.themePosture) {
        mutableStateOf(safeEnum(profile.themePosture, ThemePosture.SYSTEM))
    }
    var notes by remember(profile.notes) { mutableStateOf(profile.notes) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Device Adaptation",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            if (onClose != null) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close Device Adaptation panel")
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Tune Kelvin around your phone or tablet's real hardware. Safe layout improvements apply right away; major redesigns ask first.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = extra.surfaceSoft,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, extra.hairline, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Detected Hardware",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "${telemetry.manufacturer} ${telemetry.model} · Android API ${telemetry.sdkInt} · ${telemetry.cpuCores} cores",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                )
                Text(
                    text = "RAM: ${formatBytes(telemetry.availableRamBytes)} free / ${formatBytes(telemetry.totalRamBytes)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Storage: ${formatBytes(telemetry.internalFreeBytes)} free (${telemetry.internalUsedPercent}% used)",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = phoneModel,
            onValueChange = { phoneModel = it },
            label = { Text("Exact device model") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("adaptation_phone_input")
        )

        Spacer(modifier = Modifier.height(16.dp))
        Text("Optimization focus", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OptimizationGoal.entries.forEach { option ->
                FilterChip(
                    selected = goal == option,
                    onClick = { goal = option },
                    label = { Text(option.label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("Appearance", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemePosture.entries.forEach { option ->
                FilterChip(
                    selected = themePosture == option,
                    onClick = { themePosture = option },
                    label = { Text(option.label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("Layout rhythm", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LayoutDensity.entries.forEach { option ->
                FilterChip(
                    selected = density == option,
                    onClick = { density = option },
                    label = { Text(option.label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("UI & performance preferences") },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = extra.hairline)
        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                onSave(
                    profile.copy(
                        phoneModelLabel = phoneModel.trim(),
                        optimizationGoal = goal.name,
                        layoutDensity = density.name,
                        themePosture = themePosture.name,
                        notes = notes.trim()
                    )
                )
            },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("adaptation_save_button")
        ) {
            Text("Apply adaptation")
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}
