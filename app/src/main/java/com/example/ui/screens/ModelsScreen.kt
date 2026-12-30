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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.device.DeviceTelemetry
import com.example.data.device.formatBytes
import com.example.data.localai.LocalModelEngine
import com.example.data.localai.LocalModelState
import com.example.data.localai.LocalRuntimeRegistry
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadedModelEntity
import com.example.data.model.HfModelCategory
import com.example.data.model.HfSortOption
import com.example.data.remote.HfModelSummary
import com.example.data.remote.NetworkModule
import com.example.ui.HfBrowserState
import com.example.ui.KelvinModelsViewModel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKelvinColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
    viewModel: KelvinModelsViewModel,
    onOpenSettings: () -> Unit
) {
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedSort by viewModel.selectedSort.collectAsStateWithLifecycle()
    val browserState by viewModel.browserState.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val pendingWarning by viewModel.pendingWarning.collectAsStateWithLifecycle()
    val resolvingId by viewModel.resolvingDownloadId.collectAsStateWithLifecycle()
    val downloaded by viewModel.downloadedModels.collectAsStateWithLifecycle()
    val localModelState by LocalModelEngine.state.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val storageThreshold by viewModel.storageThreshold.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    val extra = LocalKelvinColors.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp
        val isTwoCol = maxWidth >= 680.dp

        Row(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Discover · Live HF") },
                        modifier = Modifier.testTag("models_tab_discover")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Downloaded (${downloaded.size})") },
                        modifier = Modifier.testTag("models_tab_downloaded")
                    )
                }

                // Compact live device headroom bar
                DeviceHeadroomStrip(telemetry = telemetry, thresholdPercent = storageThreshold)

                if (selectedTab == 0) {
                    DiscoverModelsTab(
                        searchQuery = searchQuery,
                        selectedCategory = selectedCategory,
                        selectedSort = selectedSort,
                        browserState = browserState,
                        resolvingId = resolvingId,
                        downloaded = downloaded,
                        twoColumn = isTwoCol && !(isExpanded && detailState != null),
                        viewModel = viewModel,
                        onOpenSettings = onOpenSettings
                    )
                } else {
                    DownloadedModelsTab(
                        downloaded = downloaded,
                        externalAvailable = telemetry.externalAvailable,
                        twoColumn = isTwoCol && !(isExpanded && detailState != null),
                        localState = localModelState,
                        onRunOnDevice = viewModel::runOnDevice,
                        onStopLocal = viewModel::stopLocalModel,
                        onCancel = viewModel::cancelDownload,
                        onDelete = viewModel::deleteDownloadedModel,
                        onMoveTier = viewModel::moveStorageTier,
                        onToggleAutoUpdate = viewModel::toggleAutoUpdate,
                        onBrowseClick = { selectedTab = 0 }
                    )
                }
            }

            if (isExpanded && detailState != null) {
                VerticalDivider(color = extra.hairline)
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.width(360.dp).fillMaxSize()
                ) {
                    ModelDetailPaneContent(
                        ds = detailState!!,
                        viewModel = viewModel,
                        onOpenSettings = onOpenSettings,
                        onClose = viewModel::closeModelDetail
                    )
                }
            }
        }

        // Modal bottom sheet for phone / medium width screens
        if (!isExpanded) {
            detailState?.let { ds ->
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = viewModel::closeModelDetail,
                    sheetState = sheetState,
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    ModelDetailPaneContent(
                        ds = ds,
                        viewModel = viewModel,
                        onOpenSettings = onOpenSettings,
                        onClose = viewModel::closeModelDetail
                    )
                }
            }
        }
    }

    // Non-blocking warning sheet (Q12, Q87, Q95)
    pendingWarning?.let { warning ->
        AlertDialog(
            onDismissRequest = viewModel::dismissWarning,
            icon = {
                Icon(
                    Icons.Outlined.WarningAmber,
                    contentDescription = "Compatibility warning",
                    tint = extra.warning
                )
            },
            title = { Text(warning.assessment.badgeLabel) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(warning.assessment.explanation, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Selected file: ${warning.sibling.rfilename} (${formatBytes(warning.sibling.effectiveSizeBytes)})",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    warning.smallerAlternative?.let { smaller ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = extra.sageContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Smaller option: ${smaller.rfilename} (${formatBytes(smaller.effectiveSizeBytes)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.onSageContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmWarningDownload(useSmaller = false) },
                    modifier = Modifier.testTag("download_anyway_button")
                ) {
                    Text("Download Anyway")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (warning.smallerAlternative != null) {
                        OutlinedButton(onClick = { viewModel.confirmWarningDownload(useSmaller = true) }) {
                            Text("Smaller")
                        }
                    }
                    TextButton(onClick = viewModel::dismissWarning) { Text("Cancel") }
                }
            }
        )
    }

}

@Composable
private fun ModelDetailPaneContent(
    ds: com.example.ui.ModelDetailState,
    viewModel: KelvinModelsViewModel,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit
) {
    val extra = LocalKelvinColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(ds.model.displayName, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = ds.model.id,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.Close, contentDescription = "Close model details")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TagBadge(ds.model.primaryFormat, emphasized = true)
            ds.model.pipelineTag?.let { TagBadge(it.replace("-", " ")) }
            ds.model.paramLabel?.let { TagBadge(it) }
            if (ds.model.isGatedRepo) TagBadge("Gated · Token", isWarning = true)
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (ds.model.isGatedRepo && !viewModel.hasHuggingFaceToken()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = extra.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = extra.warning, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "This repository is gated. Add your Hugging Face token in Settings to download.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        onClose()
                        onOpenSettings()
                    }) { Text("Add") }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (ds.isLoadingFiles) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Loading exact file sizes from Hugging Face…", style = MaterialTheme.typography.bodySmall)
            }
        } else {
            ds.errorMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.height(8.dp))
            }
            val best = NetworkModule.pickBestOneTapFile(ds.model.siblings)
            val bundlePlan = viewModel.planBundle(ds.model)
            val sortedFiles = ds.model.siblings
                .sortedWith(compareByDescending<com.example.data.remote.HfSibling> { it == best }
                    .thenByDescending { it.isModelWeight })
                .take(30)

            if (bundlePlan.files.size > 1) {
                val bundleSize = if (bundlePlan.totalSizeBytes > 0L) formatBytes(bundlePlan.totalSizeBytes) else "size varies"
                val mmprojNote = if (bundlePlan.hasMmproj) " + vision mmproj" else ""
                Button(
                    onClick = {
                        onClose()
                        viewModel.triggerBundleDownload(ds.model)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("download_bundle_button")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Download bundle (${bundlePlan.files.size} files$mmprojNote · $bundleSize)")
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            Text("Repository files (${ds.model.siblings.size})", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sortedFiles, key = { it.rfilename }) { file ->
                    val isBest = file == best
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isBest) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else extra.elevatedCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, extra.hairline, RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = file.rfilename,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isBest) TagBadge("Best 1-tap", emphasized = true)
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                val sizeText = if (file.effectiveSizeBytes > 0) formatBytes(file.effectiveSizeBytes) else "Size unknown"
                                Text(
                                    text = "${file.formatLabel} · $sizeText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    onClose()
                                    viewModel.triggerOneTapDownload(ds.model, file)
                                }
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = "Download ${file.rfilename}")
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun DeviceHeadroomStrip(telemetry: DeviceTelemetry, thresholdPercent: Int) {
    val extra = LocalKelvinColors.current
    val overThreshold = telemetry.internalUsedPercent >= thresholdPercent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (overThreshold) extra.warningContainer else extra.surfaceSoft)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "RAM ${formatBytes(telemetry.availableRamBytes)} free",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Storage ${telemetry.internalUsedPercent}% / $thresholdPercent% cutoff · ${formatBytes(telemetry.internalFreeBytes)} free",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = if (overThreshold) extra.warning else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverModelsTab(
    searchQuery: String,
    selectedCategory: HfModelCategory,
    selectedSort: HfSortOption,
    browserState: HfBrowserState,
    resolvingId: String?,
    downloaded: List<DownloadedModelEntity>,
    twoColumn: Boolean,
    viewModel: KelvinModelsViewModel,
    onOpenSettings: () -> Unit
) {
    val extra = LocalKelvinColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = viewModel::onQueryChanged,
                placeholder = { Text("Search any Hugging Face model…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    Row {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.onQueryChanged("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                            }
                        }
                        IconButton(onClick = viewModel::refreshModels) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh live Hugging Face feed")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().testTag("hf_search_input")
            )
        }

        // Sort strip (Latest Release first by default!)
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val onnxActive = searchQuery.equals("onnx-community", ignoreCase = true)
                FilterChip(
                    selected = onnxActive,
                    onClick = {
                        viewModel.onCategorySelected(HfModelCategory.ALL)
                        viewModel.onQueryChanged(if (onnxActive) "" else "onnx-community")
                    },
                    label = { Text("ONNX Community") },
                    modifier = Modifier.testTag("hf_quick_onnx")
                )
                HfSortOption.entries.forEach { sort ->
                    FilterChip(
                        selected = selectedSort == sort,
                        onClick = { viewModel.onSortSelected(sort) },
                        label = { Text(sort.label) },
                        modifier = Modifier.testTag("hf_sort_${sort.apiValue}")
                    )
                }
            }
        }

        // All-types category strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HfModelCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { viewModel.onCategorySelected(cat) },
                        label = { Text(cat.label) },
                        modifier = Modifier.testTag("hf_cat_${cat.name.lowercase()}")
                    )
                }
            }
        }

        when (val state = browserState) {
            is HfBrowserState.Loading -> {
                items(4) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = extra.surfaceSoft,
                        modifier = Modifier.fillMaxWidth().height(126.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    }
                }
            }
            is HfBrowserState.Error -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Couldn't load live Hugging Face catalog", style = MaterialTheme.typography.titleMedium)
                            Text(state.message, style = MaterialTheme.typography.bodySmall)
                            Button(onClick = viewModel::refreshModels) { Text("Retry") }
                        }
                    }
                }
            }
            is HfBrowserState.Empty -> {
                item {
                    EmptyModelsCard(
                        title = "No models matched \"${state.query}\"",
                        subtitle = "Try clearing the category chip or searching a broader name like Qwen, Gemma, Whisper, or Flux.",
                        actionLabel = "Show Latest",
                        onAction = {
                            viewModel.onCategorySelected(HfModelCategory.ALL)
                            viewModel.onQueryChanged("")
                        }
                    )
                }
            }
            is HfBrowserState.Success -> {
                if (twoColumn) {
                    items(state.models.chunked(2)) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { model ->
                                val existing = downloaded.firstOrNull { it.repoId == model.id }
                                val assessment = viewModel.estimateCompat(model)
                                HfModelCard(
                                    model = model,
                                    compatLabel = assessment.badgeLabel,
                                    compatWarning = assessment.isWarning,
                                    existing = existing,
                                    isResolving = resolvingId == model.id,
                                    onOneTapDownload = { viewModel.triggerOneTapDownload(model) },
                                    onOpenDetail = { viewModel.openModelDetail(model) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                } else {
                    items(state.models, key = { it.id }) { model ->
                        val existing = downloaded.firstOrNull { it.repoId == model.id }
                        val assessment = viewModel.estimateCompat(model)
                        HfModelCard(
                            model = model,
                            compatLabel = assessment.badgeLabel,
                            compatWarning = assessment.isWarning,
                            existing = existing,
                            isResolving = resolvingId == model.id,
                            onOneTapDownload = { viewModel.triggerOneTapDownload(model) },
                            onOpenDetail = { viewModel.openModelDetail(model) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HfModelCard(
    model: HfModelSummary,
    compatLabel: String,
    compatWarning: Boolean,
    existing: DownloadedModelEntity?,
    isResolving: Boolean,
    onOneTapDownload: () -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    val extra = LocalKelvinColors.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = extra.elevatedCard,
        modifier = modifier
            .border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("hf_model_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.displayAuthor,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = model.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                when {
                    existing?.status == DownloadStatus.COMPLETED.name -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = extra.sageContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = extra.sage, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Saved", style = MaterialTheme.typography.labelSmall, color = extra.onSageContainer)
                            }
                        }
                    }
                    existing?.status == DownloadStatus.DOWNLOADING.name -> {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    }
                    else -> {
                        Button(
                            onClick = onOneTapDownload,
                            enabled = !isResolving,
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("one_tap_download_button")
                        ) {
                            if (isResolving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Outlined.Download, contentDescription = "Download", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Download")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TagBadge(model.primaryFormat, emphasized = true)
                model.pipelineTag?.let { TagBadge(it.replace("-", " ")) }
                model.paramLabel?.let { TagBadge(it) }
                TagBadge(compatLabel, isWarning = compatWarning)
                if (model.isGatedRepo) TagBadge("Gated", isWarning = true)
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val updatedShort = model.lastModified?.take(10) ?: "Recent"
                Text(
                    text = "↓ ${formatCount(model.downloads)}  ·  ♥ ${formatCount(model.likes)}  ·  Updated $updatedShort",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Files →",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(visible = existing?.status == DownloadStatus.DOWNLOADING.name) {
                val progress = if ((existing?.sizeBytes ?: 0L) > 0L) {
                    (existing!!.progressBytes.toFloat() / existing.sizeBytes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = "${formatBytes(existing?.progressBytes ?: 0L)} / ${formatBytes(existing?.sizeBytes ?: 0L)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadedModelsTab(
    downloaded: List<DownloadedModelEntity>,
    externalAvailable: Boolean,
    twoColumn: Boolean,
    localState: LocalModelState,
    onRunOnDevice: (String) -> Unit,
    onStopLocal: () -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
    onMoveTier: (String, String) -> Unit,
    onToggleAutoUpdate: (DownloadedModelEntity) -> Unit,
    onBrowseClick: () -> Unit
) {
    val extra = LocalKelvinColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (downloaded.isEmpty()) {
            item {
                EmptyModelsCard(
                    title = "No local models downloaded yet",
                    subtitle = "Explore live Hugging Face releases and tap Download once. Kelvin keeps files on-device until you delete them.",
                    actionLabel = "Browse Hugging Face",
                    onAction = onBrowseClick
                )
            }
        } else if (twoColumn) {
            items(downloaded.chunked(2)) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { model ->
                        DownloadedModelCard(
                            model = model,
                            externalAvailable = externalAvailable,
                            localState = localState,
                            onRunOnDevice = onRunOnDevice,
                            onStopLocal = onStopLocal,
                            onCancel = onCancel,
                            onDelete = onDelete,
                            onMoveTier = onMoveTier,
                            onToggleAutoUpdate = onToggleAutoUpdate,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        } else {
            items(downloaded, key = { it.modelKey }) { model ->
                DownloadedModelCard(
                    model = model,
                    externalAvailable = externalAvailable,
                    localState = localState,
                    onRunOnDevice = onRunOnDevice,
                    onStopLocal = onStopLocal,
                    onCancel = onCancel,
                    onDelete = onDelete,
                    onMoveTier = onMoveTier,
                    onToggleAutoUpdate = onToggleAutoUpdate,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun LocalModelRunRow(
    model: DownloadedModelEntity,
    localState: LocalModelState,
    onRunOnDevice: (String) -> Unit,
    onStopLocal: () -> Unit
) {
    val runnable = LocalRuntimeRegistry.isRunnable(model.format, model.localPath)
    val ready = localState as? LocalModelState.Ready
    val loading = localState as? LocalModelState.Loading
    val failed = localState as? LocalModelState.Failed

    when {
        ready != null && ready.modelKey == model.modelKey -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Running on device · ${ready.info.runtimeId} · 127.0.0.1:${ready.port}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.primary
                )
                if (ready.info.isMixtureOfExperts) {
                    Text(
                        text = "MoE: ${ready.info.expertCount} experts, ${ready.info.activeExpertsPerToken} active per token — only routed experts are in RAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (ready.info.notes.isNotBlank()) {
                    Text(
                        text = ready.info.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onStopLocal) { Text("Stop local model") }
            }
        }
        loading != null && loading.modelKey == model.modelKey -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Loading ${loading.label} on device…", style = MaterialTheme.typography.bodySmall)
            }
        }
        runnable -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = { onRunOnDevice(model.modelKey) }) { Text("Run on device") }
                if (failed != null && failed.modelKey == model.modelKey) {
                    Text(failed.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        else -> {
            Text(
                text = LocalRuntimeRegistry.unsupportedReason(model.format),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DownloadedModelCard(
    model: DownloadedModelEntity,
    externalAvailable: Boolean,
    localState: LocalModelState,
    onRunOnDevice: (String) -> Unit,
    onStopLocal: () -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
    onMoveTier: (String, String) -> Unit,
    onToggleAutoUpdate: (DownloadedModelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalKelvinColors.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = extra.elevatedCard,
        modifier = modifier.border(1.dp, extra.hairline, RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(model.repoId.substringAfter("/"), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = model.fileName,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TagBadge(model.format, emphasized = true)
            }

            if (model.status == DownloadStatus.DOWNLOADING.name) {
                val progress = if (model.sizeBytes > 0L) (model.progressBytes.toFloat() / model.sizeBytes).coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${formatBytes(model.progressBytes)} / ${formatBytes(model.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                    )
                    TextButton(onClick = { onCancel(model.modelKey) }) { Text("Pause") }
                }
            } else {
                Text(
                    text = "${model.status} · ${formatBytes(model.sizeBytes)} · ${model.storageTier} storage",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = if (model.status == DownloadStatus.FAILED.name) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (model.errorMessage.isNotBlank()) {
                    Text(model.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (model.sha256.isNotBlank()) {
                    Text(
                        text = "SHA-256: ${model.sha256.take(20)}…",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (model.runtimeNote.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extra.surfaceSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = model.runtimeNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (model.status == DownloadStatus.COMPLETED.name) {
                    LocalModelRunRow(
                        model = model,
                        localState = localState,
                        onRunOnDevice = onRunOnDevice,
                        onStopLocal = onStopLocal
                    )
                }
                HorizontalDivider(color = extra.hairline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = model.autoUpdate,
                            onCheckedChange = { onToggleAutoUpdate(model) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Auto-update", style = MaterialTheme.typography.bodySmall)
                    }
                    Row {
                        if (externalAvailable) {
                            val nextTier = if (model.storageTier == "INTERNAL") "EXTERNAL" else "INTERNAL"
                            IconButton(onClick = { onMoveTier(model.modelKey, nextTier) }) {
                                Icon(Icons.Outlined.SwapHoriz, contentDescription = "Move storage location")
                            }
                        }
                        IconButton(onClick = { onDelete(model.modelKey) }) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete model file",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyModelsCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val extra = LocalKelvinColors.current
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_models) else null
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = extra.elevatedCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, extra.hairline, RoundedCornerShape(24.dp))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = R.drawable.img_empty_models,
                contentDescription = "Curated local model library illustration",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onAction, shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun TagBadge(text: String, emphasized: Boolean = false, isWarning: Boolean = false) {
    val extra = LocalKelvinColors.current
    val bg = when {
        isWarning -> extra.warningContainer
        emphasized -> MaterialTheme.colorScheme.primaryContainer
        else -> extra.surfaceSoft
    }
    val fg = when {
        isWarning -> extra.warning
        emphasized -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(shape = RoundedCornerShape(10.dp), color = bg) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun formatCount(n: Long): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format("%.1fK", n / 1_000.0)
    else -> n.toString()
}
