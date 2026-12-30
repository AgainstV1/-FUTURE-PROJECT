package com.example.ui.components

import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ExecutionMode
import com.example.data.model.KelvinDestination
import com.example.ui.theme.LocalKelvinColors

@Composable
fun rememberDeviceCredentialLauncher(
    onSuccess: () -> Unit,
    onUnavailable: (String) -> Unit
): (title: String, description: String) -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            onSuccess()
        } else {
            onUnavailable("Lock-screen confirmation cancelled.")
        }
    }
    return remember(context, launcher) {
        { title, description ->
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            @Suppress("DEPRECATION")
            val intent = km.createConfirmDeviceCredentialIntent(title, description)
            if (intent != null) {
                launcher.launch(intent)
            } else {
                onUnavailable("No device screen lock set. Configure a PIN or biometric in Android Settings to use this authorization.")
            }
        }
    }
}

@Composable
fun KelvinTopBar(
    title: String,
    activeModelLabel: String?,
    executionMode: ExecutionMode?,
    showModelPill: Boolean,
    showMenuButton: Boolean = true,
    onMenuClick: () -> Unit,
    onModelPillClick: () -> Unit,
    onAdaptationClick: () -> Unit
) {
    val extra = LocalKelvinColors.current
    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showMenuButton) {
                    IconButton(
                        onClick = onMenuClick,
                        modifier = Modifier.testTag("sidebar_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Menu,
                            contentDescription = "Open navigation sidebar",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                if (showModelPill && activeModelLabel != null) {
                    Surface(
                        onClick = onModelPillClick,
                        shape = RoundedCornerShape(24.dp),
                        color = extra.elevatedCard,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                            .border(1.dp, extra.hairline, RoundedCornerShape(24.dp))
                            .testTag("model_selector_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (executionMode) {
                                            ExecutionMode.SAFE -> extra.sage
                                            ExecutionMode.COMMON -> extra.warning
                                            ExecutionMode.UNRESTRICTED -> MaterialTheme.colorScheme.primary
                                            null -> extra.sage
                                        }
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = activeModelLabel,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Switch model",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                    )
                }

                // Right-panel Device Adaptation button (Q91)
                IconButton(
                    onClick = onAdaptationClick,
                    modifier = Modifier.testTag("device_adaptation_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Open Device Adaptation panel",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            HorizontalDivider(color = extra.hairline, thickness = 1.dp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KelvinSidebarContent(
    current: KelvinDestination,
    contextPooled: Boolean,
    downloadedCount: Int,
    signedInEmail: String?,
    onNavigate: (KelvinDestination) -> Unit,
    onLongPressSeparateConversation: (KelvinDestination) -> Unit
) {
    val extra = LocalKelvinColors.current
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(max = 304.dp)
            .background(extra.surfaceSoft)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        Text(
            text = "Kelvin",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Calm local-first workstation",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(20.dp))

        SidebarItem(
            destination = KelvinDestination.CHAT,
            icon = Icons.Outlined.ChatBubbleOutline,
            selected = current == KelvinDestination.CHAT,
            onClick = { onNavigate(KelvinDestination.CHAT) }
        )
        SidebarItem(
            destination = KelvinDestination.MODELS,
            icon = Icons.Outlined.Hub,
            badge = if (downloadedCount > 0) "$downloadedCount" else "Live HF",
            selected = current == KelvinDestination.MODELS,
            onClick = { onNavigate(KelvinDestination.MODELS) }
        )
        SidebarItem(
            destination = KelvinDestination.GENERATIVE,
            icon = Icons.Outlined.AutoAwesome,
            helper = "Hold for separate tab",
            selected = current == KelvinDestination.GENERATIVE,
            onClick = { onNavigate(KelvinDestination.GENERATIVE) },
            onLongClick = { onLongPressSeparateConversation(KelvinDestination.GENERATIVE) }
        )
        SidebarItem(
            destination = KelvinDestination.KELVIN_CODE,
            icon = Icons.Outlined.Terminal,
            helper = "Terminal sandbox · Hold for tab",
            selected = current == KelvinDestination.KELVIN_CODE,
            onClick = { onNavigate(KelvinDestination.KELVIN_CODE) },
            onLongClick = { onLongPressSeparateConversation(KelvinDestination.KELVIN_CODE) }
        )

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = extra.hairline)
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "SYSTEM & COMMUNITY",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
        SidebarItem(
            destination = KelvinDestination.ORCHESTRATOR,
            icon = Icons.Outlined.Memory,
            selected = current == KelvinDestination.ORCHESTRATOR,
            onClick = { onNavigate(KelvinDestination.ORCHESTRATOR) }
        )
        SidebarItem(
            destination = KelvinDestination.DIAGNOSTICS,
            icon = Icons.Outlined.HealthAndSafety,
            selected = current == KelvinDestination.DIAGNOSTICS,
            onClick = { onNavigate(KelvinDestination.DIAGNOSTICS) }
        )
        SidebarItem(
            destination = KelvinDestination.COMMUNITY,
            icon = Icons.Outlined.Explore,
            selected = current == KelvinDestination.COMMUNITY,
            onClick = { onNavigate(KelvinDestination.COMMUNITY) }
        )
        SidebarItem(
            destination = KelvinDestination.DATA_SYNC,
            icon = Icons.Outlined.CloudSync,
            badge = if (signedInEmail != null) "Synced" else "Local",
            selected = current == KelvinDestination.DATA_SYNC,
            onClick = { onNavigate(KelvinDestination.DATA_SYNC) }
        )
        SidebarItem(
            destination = KelvinDestination.SETTINGS,
            icon = Icons.Outlined.Settings,
            helper = "Keys, endpoints & limits",
            selected = current == KelvinDestination.SETTINGS,
            onClick = { onNavigate(KelvinDestination.SETTINGS) }
        )

        Spacer(modifier = Modifier.height(20.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = extra.elevatedCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, extra.hairline, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (contextPooled) "Context pooled" else "Context isolated",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (contextPooled) extra.sage else MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (signedInEmail != null) signedInEmail else "On-device only · no account required",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SidebarItem(
    destination: KelvinDestination,
    icon: ImageVector,
    badge: String? = null,
    helper: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 13.dp)
            .testTag("nav_${destination.route}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = destination.label,
            tint = fg,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = destination.label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = fg
            )
            if (helper != null) {
                Text(
                    text = helper,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (badge != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
fun KelvinNavigationRail(
    current: KelvinDestination,
    onNavigate: (KelvinDestination) -> Unit
) {
    val extra = LocalKelvinColors.current
    val items = remember {
        listOf(
            KelvinDestination.CHAT to Icons.Outlined.ChatBubbleOutline,
            KelvinDestination.MODELS to Icons.Outlined.Hub,
            KelvinDestination.GENERATIVE to Icons.Outlined.AutoAwesome,
            KelvinDestination.KELVIN_CODE to Icons.Outlined.Terminal,
            KelvinDestination.ORCHESTRATOR to Icons.Outlined.Memory,
            KelvinDestination.DIAGNOSTICS to Icons.Outlined.HealthAndSafety,
            KelvinDestination.COMMUNITY to Icons.Outlined.Explore,
            KelvinDestination.DATA_SYNC to Icons.Outlined.CloudSync,
            KelvinDestination.SETTINGS to Icons.Outlined.Settings
        )
    }
    NavigationRail(
        containerColor = extra.surfaceSoft,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items.forEach { (dest, icon) ->
                NavigationRailItem(
                    selected = current == dest,
                    onClick = { onNavigate(dest) },
                    icon = { Icon(icon, contentDescription = dest.label) },
                    label = {
                        Text(
                            text = when (dest) {
                                KelvinDestination.KELVIN_CODE -> "Code"
                                KelvinDestination.ORCHESTRATOR -> "Orch"
                                KelvinDestination.DIAGNOSTICS -> "Diag"
                                KelvinDestination.DATA_SYNC -> "Sync"
                                else -> dest.label
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier.testTag("rail_${dest.route}")
                )
            }
        }
    }
}
