package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.DownloadStatus
import com.example.data.model.KelvinDestination
import com.example.data.model.ThemePosture
import com.example.data.model.WorkspaceMode
import com.example.data.model.safeEnum
import com.example.data.sync.currentFirebaseEmailOrNull
import com.example.ui.KelvinAppContainer
import com.example.ui.KelvinMainViewModel
import com.example.ui.components.DeviceAdaptationPanelContent
import com.example.ui.components.DeviceAdaptationSheet
import com.example.ui.components.KelvinNavigationRail
import com.example.ui.components.KelvinSidebarContent
import com.example.ui.components.KelvinTopBar
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CommunityScreen
import com.example.ui.screens.DataSyncScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.GenerativeScreen
import com.example.ui.screens.KelvinCodeSandboxScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.OrchestratorScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.KelvinTheme
import com.example.ui.theme.LocalKelvinColors
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 13+: let the local-model foreground service show its notification.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 9001)
        }
        enableEdgeToEdge()
        setContent {
            val viewModel: KelvinMainViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { KelvinMainViewModel(KelvinAppContainer(applicationContext)) }
                }
            )
            KelvinAppRoot(viewModel = viewModel)
        }
    }
}

@Composable
private fun KelvinAppRoot(viewModel: KelvinMainViewModel) {
    val adaptation by viewModel.adaptationProfile.collectAsStateWithLifecycle()
    val themePosture = safeEnum(adaptation.themePosture, ThemePosture.SYSTEM)
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val selectableModels by viewModel.selectableModels.collectAsStateWithLifecycle()
    val selectedModelId by viewModel.selectedModelId.collectAsStateWithLifecycle()
    val downloaded by viewModel.modelsViewModel.downloadedModels.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val toast by viewModel.toastMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var currentDestination by rememberSaveable { mutableStateOf(KelvinDestination.CHAT) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showAdaptationSheet by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val activeModelLabel = selectableModels.firstOrNull { it.id == selectedModelId }?.label ?: "Choose a model"
    val completedCount = downloaded.count { it.status == DownloadStatus.COMPLETED.name }
    val signedInEmail = remember(context, currentDestination, toast) { currentFirebaseEmailOrNull(context) }

    LaunchedEffect(toast) {
        toast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    // Back from secondary workspaces returns straight to Chat (Q29)
    if (currentDestination != KelvinDestination.CHAT) {
        BackHandler {
            currentDestination = KelvinDestination.CHAT
        }
    }

    KelvinTheme(themePosture = themePosture) {
        val extra = LocalKelvinColors.current
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 840.dp
            val isMedium = !isExpanded && maxWidth >= 600.dp

            val contentScaffold: @Composable (Modifier) -> Unit = { mod ->
                Scaffold(
                    modifier = mod,
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        KelvinTopBar(
                            title = currentDestination.label,
                            activeModelLabel = activeModelLabel,
                            executionMode = prefs.defaultExecutionMode,
                            showModelPill = currentDestination == KelvinDestination.CHAT,
                            showMenuButton = !isExpanded && !isMedium,
                            onMenuClick = { scope.launch { drawerState.open() } },
                            onModelPillClick = { showModelPicker = true },
                            onAdaptationClick = {
                                viewModel.refreshTelemetry()
                                showAdaptationSheet = !showAdaptationSheet
                            }
                        )
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        when (currentDestination) {
                            KelvinDestination.CHAT -> ChatScreen(
                                viewModel = viewModel,
                                showModelPicker = showModelPicker,
                                onDismissModelPicker = { showModelPicker = false },
                                onOpenModels = { currentDestination = KelvinDestination.MODELS },
                                onOpenSettings = { currentDestination = KelvinDestination.SETTINGS },
                                onShowModelPicker = { showModelPicker = true }
                            )
                            KelvinDestination.MODELS -> ModelsScreen(
                                viewModel = viewModel.modelsViewModel,
                                onOpenSettings = { currentDestination = KelvinDestination.SETTINGS }
                            )
                            KelvinDestination.GENERATIVE -> GenerativeScreen(
                                viewModel = viewModel,
                                onOpenModels = { currentDestination = KelvinDestination.MODELS },
                                onOpenChat = { currentDestination = KelvinDestination.CHAT }
                            )
                            KelvinDestination.KELVIN_CODE -> KelvinCodeSandboxScreen(
                                viewModel = viewModel,
                                onOpenSettings = { currentDestination = KelvinDestination.SETTINGS }
                            )
                            KelvinDestination.ORCHESTRATOR -> OrchestratorScreen(viewModel = viewModel)
                            KelvinDestination.DIAGNOSTICS -> DiagnosticsScreen(viewModel = viewModel)
                            KelvinDestination.COMMUNITY -> CommunityScreen(viewModel = viewModel)
                            KelvinDestination.DATA_SYNC -> DataSyncScreen(viewModel = viewModel)
                            KelvinDestination.SETTINGS -> SettingsScreen(viewModel = viewModel)
                        }
                    }
                }
            }

            if (isExpanded) {
                Row(modifier = Modifier.fillMaxSize()) {
                    KelvinSidebarContent(
                        current = currentDestination,
                        contextPooled = prefs.contextPooled,
                        downloadedCount = completedCount,
                        signedInEmail = signedInEmail,
                        onNavigate = { currentDestination = it },
                        onLongPressSeparateConversation = { dest ->
                            val mode = if (dest == KelvinDestination.GENERATIVE) WorkspaceMode.GENERATIVE else WorkspaceMode.CODING
                            viewModel.openNewConversation(mode, separateTab = true)
                            currentDestination = KelvinDestination.CHAT
                        }
                    )
                    VerticalDivider(color = extra.hairline)
                    contentScaffold(Modifier.weight(1f))
                    if (showAdaptationSheet) {
                        VerticalDivider(color = extra.hairline)
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier.width(340.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                            ) {
                                DeviceAdaptationPanelContent(
                                    profile = adaptation,
                                    telemetry = telemetry,
                                    onSave = {
                                        viewModel.saveAdaptation(it)
                                        showAdaptationSheet = false
                                    },
                                    onClose = { showAdaptationSheet = false }
                                )
                            }
                        }
                    }
                }
            } else if (isMedium) {
                Row(modifier = Modifier.fillMaxSize()) {
                    KelvinNavigationRail(
                        current = currentDestination,
                        onNavigate = { currentDestination = it }
                    )
                    VerticalDivider(color = extra.hairline)
                    contentScaffold(Modifier.weight(1f))
                }

                if (showAdaptationSheet) {
                    DeviceAdaptationSheet(
                        profile = adaptation,
                        telemetry = telemetry,
                        onSave = viewModel::saveAdaptation,
                        onDismiss = { showAdaptationSheet = false }
                    )
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(drawerContainerColor = extra.surfaceSoft) {
                            KelvinSidebarContent(
                                current = currentDestination,
                                contextPooled = prefs.contextPooled,
                                downloadedCount = completedCount,
                                signedInEmail = signedInEmail,
                                onNavigate = { dest ->
                                    currentDestination = dest
                                    scope.launch { drawerState.close() }
                                },
                                onLongPressSeparateConversation = { dest ->
                                    val mode = if (dest == KelvinDestination.GENERATIVE) WorkspaceMode.GENERATIVE else WorkspaceMode.CODING
                                    viewModel.openNewConversation(mode, separateTab = true)
                                    currentDestination = KelvinDestination.CHAT
                                    scope.launch { drawerState.close() }
                                }
                            )
                        }
                    }
                ) {
                    contentScaffold(Modifier.fillMaxSize())
                }

                if (showAdaptationSheet) {
                    DeviceAdaptationSheet(
                        profile = adaptation,
                        telemetry = telemetry,
                        onSave = viewModel::saveAdaptation,
                        onDismiss = { showAdaptationSheet = false }
                    )
                }
            }
        }
    }
}
