package com.nuvora.boost.feature.storage

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.MetricProgressBar
import com.nuvora.boost.core.ui.components.NuvoraAnimatedSection
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.agent.AgentActionType
import com.nuvora.boost.domain.agent.AgentRiskLevel
import com.nuvora.boost.domain.agent.FolderOrganizerEngine
import com.nuvora.boost.domain.analyzer.StorageFileClassifier
import com.nuvora.boost.domain.model.CleanupOutcome
import com.nuvora.boost.domain.model.InstalledAppItem
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import com.nuvora.boost.domain.model.StoragePermissionStatus
import com.nuvora.boost.domain.model.StorageScanResult
import com.nuvora.boost.domain.model.StorageScanStatus
import com.nuvora.boost.domain.model.StorageSortOption
import com.nuvora.boost.domain.model.SystemStorageOverview

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageScreen(
    viewModel: StorageViewModel,
    onBack: () -> Unit,
    onOpenAllFilesAccessSettings: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = NuvoraTheme.colors
    val accentText = if (colors.isDark) colors.primaryAccent else colors.success

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResumePermissionCheck()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            viewModel.onFolderSelected(uri.toString())
        }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onResumePermissionCheck()
        if (it.values.all { granted -> granted }) {
            viewModel.startFullDeviceScan()
        }
    }

    if (state.showPermissionRationaleDialog) {
        PermissionRationaleDialog(
            permissionStatus = state.permissionStatus,
            onDismiss = viewModel::dismissPermissionRationale,
            onUseSafFallback = {
                viewModel.dismissPermissionRationale()
                folderPicker.launch(null)
            },
            onOpenSettings = {
                viewModel.onConfirmOpenPermissionSettings()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    onOpenAllFilesAccessSettings()
                } else {
                    legacyPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        )
                    )
                }
            }
        )
    }

    if (state.showConfirmationScreen) {
        CleanupConfirmationScreen(
            selectedItems = state.selectedItems,
            totalBytes = state.selectedTotalBytes,
            isDeleting = state.isDeleting,
            onCancel = viewModel::cancelCleanupConfirmation,
            onConfirmDelete = viewModel::confirmAndDeleteSelected
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        NuvoraTopBar(
            title = "Storage Intelligence",
            subtitle = "Full scanner • App & System • Optional Groq AI",
            onBack = onBack
        )

        // Section tabs: Scanner | Apps | System | AI Assistant
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StorageSectionTab.entries.forEach { tab ->
                val selected = state.activeSection == tab
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.selectSection(tab) },
                    label = { Text(tab.label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = if (colors.isDark) colors.primaryAccent else colors.primaryText,
                        labelColor = colors.secondaryText
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = colors.divider,
                        selectedBorderColor = colors.primaryAccent
                    )
                )
            }
        }

        when (state.activeSection) {
            StorageSectionTab.SCANNER -> {
                ScannerTabContent(
                    state = state,
                    accentText = accentText,
                    viewModel = viewModel,
                    onPickSafFolder = { folderPicker.launch(null) }
                )
            }
            StorageSectionTab.AUDIO -> {
                AudioCleanerTabContent(
                    state = state,
                    accentText = accentText,
                    viewModel = viewModel
                )
            }
            StorageSectionTab.AI -> {
                AiAssistantTabContent(
                    state = state,
                    accentText = accentText,
                    viewModel = viewModel
                )
            }
            StorageSectionTab.APPS -> {
                AppStorageTabContent(
                    state = state,
                    accentText = accentText,
                    onRefresh = { viewModel.loadAppStorageInventory(forceRefresh = true) },
                    onToggleSystem = viewModel::toggleIncludeSystemApps
                )
            }
            StorageSectionTab.SYSTEM -> {
                SystemStorageTabContent(
                    overview = state.systemStorageOverview,
                    onRefresh = viewModel::refreshSystemStorageOverview
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ScannerTabContent(
    state: StorageUiState,
    accentText: Color,
    viewModel: StorageViewModel,
    onPickSafFolder: () -> Unit
) {
    val colors = NuvoraTheme.colors
    LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.storageSnapshot?.let { storage ->
            val barColor = if (storage.usagePercent >= 88f) colors.danger else colors.success
            item(key = "storage_overview") {
                NuvoraAnimatedSection(visible = true, delayMillis = 30) {
                NuvoraCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Internal Storage Overview", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                        StatusPill(text = "${Formatters.formatPercent(storage.usagePercent)} Used", color = barColor)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    MetricProgressBar(progressPercent = storage.usagePercent, color = barColor)
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StorageStat("Total", Formatters.formatBytes(storage.totalBytes))
                        StorageStat("Used", Formatters.formatBytes(storage.usedBytes))
                        StorageStat("Available", Formatters.formatBytes(storage.availableBytes))
                    }
                }
                }
            }
        }

        item(key = "scan_controls") {
            val permGranted = state.permissionStatus == StoragePermissionStatus.GRANTED
            NuvoraCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = NuvoraIcons.Shield,
                            contentDescription = null,
                            tint = if (permGranted) colors.success else colors.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Shared Storage Access", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                    }
                    StatusPill(
                        text = if (permGranted) "Granted" else "Not Granted",
                        color = if (permGranted) colors.success else colors.warning
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (permGranted) {
                        "Scans all accessible shared storage including Downloads, Documents, Android/media, and non-media files inside mixed folders. Photos, videos, Android/data, and Android/obb are excluded."
                    } else {
                        "Grant All Files Access once for automatic shared-storage scanning, or choose a single folder via SAF fallback."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = viewModel::requestFullDeviceScanOrRationale,
                    enabled = !state.isScanning,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent, contentColor = colors.onPrimary)
                ) {
                    Icon(NuvoraIcons.Scan, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            state.isScanning -> "Scanning Shared Storage..."
                            permGranted -> "Full Device Scan"
                            else -> "Enable Full Device Scan"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onPickSafFolder,
                        enabled = !state.isScanning,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.divider)
                    ) {
                        Icon(NuvoraIcons.Folder, contentDescription = null, tint = colors.primaryText, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.safTreeUriString == null) "SAF Folder" else "Change SAF", color = colors.primaryText, style = MaterialTheme.typography.labelMedium)
                    }
                    if (state.safTreeUriString != null) {
                        OutlinedButton(
                            onClick = viewModel::scanAuthorizedFolder,
                            enabled = !state.isScanning,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.divider)
                        ) {
                            Text("Scan SAF Folder", color = colors.primaryText, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if (state.isScanning) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = if (state.isPaused) colors.warning else colors.primaryAccent,
                        trackColor = colors.trackBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = (if (state.isPaused) "Paused • " else "Inspecting • ") + "${state.scanProgressCount} files • ${state.scanCurrentFileName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = viewModel::togglePauseScan, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.divider)) {
                            Icon(if (state.isPaused) NuvoraIcons.Play else NuvoraIcons.Pause, contentDescription = null, tint = colors.primaryText, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.isPaused) "Resume" else "Pause", color = colors.primaryText)
                        }
                        OutlinedButton(onClick = viewModel::cancelScan, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f))) {
                            Icon(NuvoraIcons.Stop, contentDescription = null, tint = colors.danger, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cancel", color = colors.danger)
                        }
                    }
                } else if (state.scanStatus == StorageScanStatus.CANCELLED) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Scan was cancelled. No files were modified.", style = MaterialTheme.typography.labelSmall, color = colors.warning)
                }
            }
        }

        state.errorMessage?.let { err ->
            item(key = "error_card") {
                NuvoraCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = colors.warning, modifier = Modifier.weight(1f))
                        TextButton(onClick = viewModel::dismissError) { Text("OK", color = accentText) }
                    }
                }
            }
        }

        state.lastCleanupOutcome?.let { outcome ->
            item(key = "cleanup_outcome") { CleanupOutcomeCard(outcome = outcome) }
        }

        state.scanResult?.let { res ->
            item(key = "scan_summary") {
                ScanDashboardCard(
                    res = res,
                    candidateBytes = state.candidateTotalBytes,
                    selectedBytes = state.selectedTotalBytes,
                    showCoverageDetails = state.showCoverageDetails,
                    onToggleCoverage = viewModel::toggleCoverageDetails
                )
            }
        }

        item(key = "filter_sort_bar") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StorageFilterTab.entries.forEach { tab ->
                        val selected = state.activeFilter == tab
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setFilter(tab) },
                            label = { Text(tab.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primaryContainer,
                                selectedLabelColor = if (colors.isDark) colors.primaryAccent else colors.primaryText,
                                labelColor = colors.secondaryText
                            ),
                            border = FilterChipDefaults.filterChipBorder(true, selected, colors.divider, colors.primaryAccent)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sort:", style = MaterialTheme.typography.labelSmall, color = colors.mutedText)
                    StorageSortOption.entries.forEach { option ->
                        val active = state.sortOption == option
                        FilterChip(
                            selected = active,
                            onClick = { viewModel.setSortOption(option) },
                            label = { Text(option.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.surface,
                                selectedLabelColor = accentText,
                                labelColor = colors.secondaryText
                            ),
                            border = FilterChipDefaults.filterChipBorder(true, active, colors.divider, colors.primaryAccent)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = viewModel::selectTemporaryFilesOnly) { Text("Select Safe Temporary Only", color = accentText) }
                    if (state.selectedUris.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearSelection) { Text("Clear Selection", color = colors.secondaryText) }
                    }
                }
            }
        }

        val allCount = state.allDisplayItems.size
        val pagedItems = state.pagedDisplayItems
        if (pagedItems.isEmpty() && !state.isScanning) {
            item(key = "empty_files") {
                NuvoraCard {
                    Text(
                        text = if (state.scanResult == null) {
                            "No scan performed yet. Tap 'Full Device Scan' (or 'SAF Folder') to inspect accessible shared storage."
                        } else {
                            "No files matched '${state.activeFilter.label}'."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                }
            }
        } else {
            items(items = pagedItems, key = { it.uriString }) { fileItem ->
                ScannableFileRow(
                    item = fileItem,
                    selected = fileItem.uriString in state.selectedUris,
                    onToggle = { viewModel.toggleFileSelection(fileItem.uriString) }
                )
            }
            if (state.hasMoreItems) {
                item(key = "load_more") {
                    OutlinedButton(
                        onClick = viewModel::loadMoreItems,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.divider)
                    ) {
                        Text("Show More (${pagedItems.size} of $allCount)", color = accentText)
                    }
                }
            }
        }

        if (state.recentCleanupHistory.isNotEmpty()) {
            item(key = "cleanup_history") {
                NuvoraCard {
                    Text("Recent Cleanup History", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                    Spacer(modifier = Modifier.height(6.dp))
                    state.recentCleanupHistory.forEachIndexed { idx, record ->
                        if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = colors.divider.copy(alpha = 0.5f))
                        Text(record.summary, style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                        Text(Formatters.formatTimestamp(record.timestampMillis), style = MaterialTheme.typography.labelSmall, color = colors.mutedText)
                    }
                }
            }
        }
    }

    if (state.selectedUris.isNotEmpty()) {
        NuvoraCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), highlighted = true) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${state.selectedItems.size} item(s) selected", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                    Text("Selected: ${Formatters.formatBytes(state.selectedTotalBytes)}", style = MaterialTheme.typography.labelSmall, color = accentText)
                }
                Button(
                    onClick = viewModel::requestCleanupConfirmation,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger, contentColor = Color.White)
                ) {
                    Icon(NuvoraIcons.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Review & Clean", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.AppStorageTabContent(
    state: StorageUiState,
    accentText: Color,
    onRefresh: () -> Unit,
    onToggleSystem: () -> Unit
) {
    val colors = NuvoraTheme.colors
    LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "app_header") {
            NuvoraCard {
                Text("Application Storage Inventory", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (state.hasUsageStatsAccess) {
                        "Usage Access granted: showing measured app, data, and cache sizes from StorageStatsManager."
                    } else {
                        "Showing APK installation size only. Grant Usage Access in Apps/Settings for measured data & cache sizes."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onToggleSystem) {
                        Text(if (state.includeSystemApps) "Hide System Apps" else "Show System Apps", color = accentText)
                    }
                    OutlinedButton(onClick = onRefresh, enabled = !state.isLoadingApps, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.divider)) {
                        Text(if (state.isLoadingApps) "Loading..." else "Refresh", color = colors.primaryText)
                    }
                }
            }
        }

        if (state.isLoadingApps) {
            item(key = "loading_apps") {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.primaryAccent, trackColor = colors.trackBackground)
            }
        } else if (state.installedApps.isEmpty()) {
            item(key = "empty_apps") {
                NuvoraCard {
                    Text("No app inventory loaded yet. Tap Refresh above.", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                }
            }
        } else {
            items(items = state.installedApps, key = { it.packageName }) { app ->
                AppStorageRow(app = app)
            }
        }
    }
}

@Composable
private fun AppStorageRow(app: InstalledAppItem) {
    val colors = NuvoraTheme.colors
    val displaySize = app.totalAuthorizedSizeBytes ?: app.apkSizeBytes
    val badgeText = when {
        app.totalAuthorizedSizeBytes != null -> "Measured"
        app.apkSizeBytes > 0L -> "APK Only"
        else -> "Unavailable"
    }
    NuvoraCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(app.appName, style = MaterialTheme.typography.titleSmall, color = colors.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(text = if (app.isSystemApp) "System" else "User", color = if (app.isSystemApp) colors.secondaryText else colors.primaryAccent)
                    StatusPill(text = badgeText, color = if (app.totalAuthorizedSizeBytes != null) colors.success else colors.warning)
                }
                Text(
                    text = "APK: ${Formatters.formatBytes(app.apkSizeBytes)} • Cache: ${app.cacheSizeBytes?.let(Formatters::formatBytes) ?: "Unavailable"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryText
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(Formatters.formatBytes(displaySize), style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SystemStorageTabContent(
    overview: SystemStorageOverview?,
    onRefresh: () -> Unit
) {
    val colors = NuvoraTheme.colors
    LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "sys_overview_card") {
            NuvoraCard(highlighted = true) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("System Storage Overview", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                    TextButton(onClick = onRefresh) { Text("Refresh", color = if (colors.isDark) colors.primaryAccent else colors.success) }
                }
                if (overview != null) {
                    val pct = if (overview.totalBytes > 0L) (overview.usedBytes.toFloat() / overview.totalBytes.toFloat() * 100f) else 0f
                    MetricProgressBar(progressPercent = pct, color = if (pct >= 88f) colors.danger else colors.success)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StorageStat("Total", Formatters.formatBytes(overview.totalBytes))
                        StorageStat("Used", Formatters.formatBytes(overview.usedBytes))
                        StorageStat("Available", Formatters.formatBytes(overview.availableBytes))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Nuvora Boost Own Cache: ${Formatters.formatBytes(overview.ownCacheBytes)}", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(overview.readOnlyNote, style = MaterialTheme.typography.labelSmall, color = colors.mutedText)
                } else {
                    Text("Tap Refresh to read supported Android storage statistics.", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                }
            }
        }

        if (overview != null && overview.volumes.isNotEmpty()) {
            items(items = overview.volumes, key = { "${it.description}_${it.isPrimary}" }) { vol ->
                NuvoraCard {
                    Text(vol.description, style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(text = vol.state, color = colors.success)
                        StatusPill(text = if (vol.isPrimary) "Primary" else "Secondary", color = colors.primaryAccent)
                        if (vol.isRemovable) StatusPill(text = "Removable", color = colors.warning)
                    }
                    val volTotal = vol.totalBytes
                    val volAvail = vol.availableBytes
                    if (volTotal != null && volAvail != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Capacity: ${Formatters.formatBytes(volTotal)} • Available: ${Formatters.formatBytes(volAvail)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.secondaryText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.AudioCleanerTabContent(
    state: StorageUiState,
    accentText: Color,
    viewModel: StorageViewModel
) {
    val colors = NuvoraTheme.colors
    val audioItems = state.audioDisplayItems
    LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "audio_header") {
            NuvoraCard(highlighted = true) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Intelligent Audio Cleaner", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                    StatusPill(text = "${audioItems.size} file(s)", color = colors.primaryAccent)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Supports MP3, M4A, AAC, WAV, FLAC, OGG, OPUS, WMA, AMR, MIDI. Personal Music, Recordings, Voice Notes, Ringtones, and Podcasts are protected from auto-selection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioFilterTab.entries.forEach { tab ->
                        val active = state.audioFilter == tab
                        FilterChip(
                            selected = active,
                            onClick = { viewModel.setAudioFilter(tab) },
                            label = { Text(tab.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primaryContainer,
                                selectedLabelColor = if (colors.isDark) colors.primaryAccent else colors.primaryText,
                                labelColor = colors.secondaryText
                            ),
                            border = FilterChipDefaults.filterChipBorder(true, active, colors.divider, colors.primaryAccent)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = viewModel::selectDuplicateAudioOnly) { Text("Select Duplicates", color = accentText) }
                    TextButton(onClick = viewModel::selectTemporaryAudioOnly) { Text("Select Temp", color = accentText) }
                    if (state.selectedUris.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearSelection) { Text("Clear", color = colors.secondaryText) }
                    }
                }
            }
        }

        if (audioItems.isEmpty()) {
            item(key = "empty_audio") {
                NuvoraCard {
                    Text(
                        text = if (state.scanResult == null) "Run a Full Device Scan in the Scanner tab to inspect audio files."
                        else "No audio files matched '${state.audioFilter.label}'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                }
            }
        } else {
            items(items = audioItems.take(80), key = { it.uriString }) { item ->
                val isPersonal = StorageFileClassifier.isPersonalAudioPath(item.relativePath)
                ScannableFileRow(
                    item = if (isPersonal && !item.classificationReason.contains("Protected")) {
                        item.copy(classificationReason = "Personal folder • ${item.classificationReason}")
                    } else item,
                    selected = item.uriString in state.selectedUris,
                    onToggle = { viewModel.toggleFileSelection(item.uriString) }
                )
            }
        }
    }

    if (state.selectedUris.isNotEmpty()) {
        NuvoraCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), highlighted = true) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${state.selectedItems.size} item(s) selected", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                    Text("Selected: ${Formatters.formatBytes(state.selectedTotalBytes)}", style = MaterialTheme.typography.labelSmall, color = accentText)
                }
                Button(
                    onClick = viewModel::requestCleanupConfirmation,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger, contentColor = Color.White)
                ) {
                    Text("Review & Clean", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.AiAssistantTabContent(
    state: StorageUiState,
    accentText: Color,
    viewModel: StorageViewModel
) {
    val colors = NuvoraTheme.colors
    var promptInput by remember { mutableStateOf("") }
    var showGroqSettings by remember { mutableStateOf(false) }
    var keyInput by remember { mutableStateOf("") }
    var modelInput by remember(state.aiCapability.selectedModel) { mutableStateOf(state.aiCapability.selectedModel) }
    var questionInput by remember { mutableStateOf("") }
    val overview = state.aiOverview

    LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. AI Overview Metrics (straight from authoritative scanner database)
        item(key = "ai_overview_card") {
            NuvoraCard(highlighted = true) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("AI Action Center", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                    StatusPill(text = Formatters.formatBytes(overview.recoverableBytes), color = colors.primaryAccent)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StorageStat("Analyzed", "${overview.totalFilesAnalyzed}")
                    StorageStat("Candidates", "${overview.cleanupCandidatesCount}")
                    StorageStat("Duplicates", "${overview.duplicateFilesCount}")
                    StorageStat("Empty Dirs", "${overview.emptyFoldersCount}")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StorageStat("Audio Cand.", "${overview.audioCandidatesCount}")
                    StorageStat("Organizable", "${overview.organizationOpportunitiesCount}")
                    StorageStat("Rollback", "${state.lastRollbackRecords.size}")
                }
            }
        }

        // 2. Quick Actions & Smart Folder Organizer
        item(key = "ai_quick_actions") {
            NuvoraCard {
                Text("AI File Actions", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.proposeQuickAction(FolderOrganizerEngine::buildAudioCleanupPlan) }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.divider)) {
                        Text("Audio Sampah", color = colors.primaryText)
                    }
                    OutlinedButton(onClick = { viewModel.proposeQuickAction(FolderOrganizerEngine::buildEmptyFoldersPlan) }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.divider)) {
                        Text("Folder Kosong", color = colors.primaryText)
                    }
                    OutlinedButton(onClick = { viewModel.proposeQuickAction(FolderOrganizerEngine::buildDownloadsOrganizationPlan) }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.divider)) {
                        Text("Rapihin Downloads", color = colors.primaryText)
                    }
                    OutlinedButton(onClick = { viewModel.proposeQuickAction(FolderOrganizerEngine::buildApkCleanupPlan) }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.divider)) {
                        Text("APK Lama", color = colors.primaryText)
                    }
                    OutlinedButton(onClick = { viewModel.proposeQuickAction(FolderOrganizerEngine::buildDuplicatesPlan) }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.divider)) {
                        Text("File Duplikat", color = colors.primaryText)
                    }
                }
                if (state.lastRollbackRecords.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = viewModel::undoLastAgentBatch,
                        enabled = !state.isExecutingAgentPlan,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.warning)
                    ) {
                        Text("Undo Organisasi Terakhir (${state.lastRollbackRecords.size} file)", color = colors.warning)
                    }
                }
            }
        }

        // 3. Natural Indonesian Conversation
        item(key = "ai_conversation") {
            NuvoraCard {
                Text("Perintah AI (Bahasa Indonesia)", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Contoh: \"Cari MP3 yang kemungkinan sampah\", \"Cari folder kosong\", \"Rapihin folder Downloads\", \"Tampilkan file duplikat\".",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Tulis perintah untuk AI Agent...") },
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (promptInput.isNotBlank()) {
                            viewModel.submitAgentPrompt(promptInput)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent, contentColor = colors.onPrimary)
                ) {
                    Text("Buat Rencana Aksi", fontWeight = FontWeight.Bold)
                }
                state.agentConversationReply?.let { reply ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(reply, style = MaterialTheme.typography.bodySmall, color = colors.primaryText)
                }
            }
        }

        // 4. Pending Action Plan Review & Confirm
        state.pendingAgentPlan?.let { plan ->
            item(key = "pending_plan") {
                NuvoraCard(highlighted = true) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(plan.title, style = MaterialTheme.typography.titleSmall, color = accentText)
                        StatusPill(text = "${plan.actions.size} action(s)", color = colors.warning)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "${plan.totalAffectedFiles} file/folder • ${Formatters.formatBytes(plan.totalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    plan.actions.take(15).forEach { act ->
                        val riskColor = when (act.riskLevel) {
                            AgentRiskLevel.LOW -> colors.success
                            AgentRiskLevel.MEDIUM -> colors.warning
                            AgentRiskLevel.HIGH -> colors.danger
                        }
                        val destText = when (act.type) {
                            AgentActionType.MOVE_FILE -> " → ${act.destinationFolderRelativePath}/${act.collisionResolvedName ?: act.targetName}"
                            AgentActionType.CREATE_FOLDER -> " → ${act.destinationFolderRelativePath}"
                            AgentActionType.RENAME_FILE -> " → ${act.collisionResolvedName ?: act.targetName}"
                            else -> ""
                        }
                        Text(
                            text = "• [${act.type.label}] ${act.originalPath}$destText (${if (act.sizeBytes > 0L) Formatters.formatBytes(act.sizeBytes) else act.riskLevel.label})",
                            style = MaterialTheme.typography.labelSmall,
                            color = riskColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (plan.actions.size > 15) {
                        Text("...dan ${plan.actions.size - 15} aksi lainnya.", style = MaterialTheme.typography.labelSmall, color = colors.mutedText)
                    }
                    if (plan.rejectedReasons.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Ditolak oleh validator: ${plan.rejectedReasons.size}", style = MaterialTheme.typography.labelSmall, color = colors.danger)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = viewModel::dismissPendingAgentPlan, enabled = !state.isExecutingAgentPlan, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.divider)) {
                            Text("Batal", color = colors.primaryText)
                        }
                        Button(
                            onClick = viewModel::approveAndExecutePendingPlan,
                            enabled = !state.isExecutingAgentPlan,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.danger, contentColor = Color.White)
                        ) {
                            Text(if (state.isExecutingAgentPlan) "Menjalankan..." else "Konfirmasi & Eksekusi", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 5. Last Execution Report
        state.lastAgentReport?.let { report ->
            item(key = "agent_report") {
                NuvoraCard {
                    Text("Laporan Eksekusi: ${report.planTitle}", style = MaterialTheme.typography.titleSmall, color = colors.success)
                    Text(
                        "Berhasil: ${report.succeededCount} • Gagal: ${report.failedCount} • Dibebaskan: ${Formatters.formatBytes(report.freedBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                    report.results.filter { !it.success }.take(5).forEach { fail ->
                        Text("• ${fail.action.originalPath}: ${fail.message}", style = MaterialTheme.typography.labelSmall, color = colors.warning)
                    }
                }
            }
        }

        // 6. Collapsible Groq AI Cloud Settings (Encrypted Keystore)
        item(key = "groq_settings_toggle") {
            NuvoraCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Groq AI Reasoning (Opsional)", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                    TextButton(onClick = { showGroqSettings = !showGroqSettings }) {
                        Text(if (showGroqSettings) "Tutup" else "Atur Key", color = accentText)
                    }
                }
                if (showGroqSettings) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Enable Groq AI", style = MaterialTheme.typography.bodySmall, color = colors.primaryText)
                        Switch(checked = state.aiConsent.isEnabledByUser, onCheckedChange = viewModel::setAiEnabled)
                    }
                    Text(
                        "Key dienkripsi dengan Android Keystore AES-256-GCM dan tidak pernah di-hardcode di APK.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(if (state.aiCapability.isKeyConfigured) "Replace Groq API Key" else "Paste Groq API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = modelInput,
                        onValueChange = { modelInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Model ID") },
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (keyInput.isNotBlank()) {
                                    viewModel.saveGroqApiKey(keyInput)
                                    keyInput = ""
                                }
                                viewModel.setGroqModel(modelInput)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent, contentColor = colors.onPrimary)
                        ) { Text("Save", fontWeight = FontWeight.Bold) }
                        if (state.aiCapability.isKeyConfigured) {
                            OutlinedButton(onClick = viewModel::removeGroqApiKey, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f))) {
                                Text("Remove Key", color = colors.danger)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = state.aiConsent.allowMetadataSharing, onCheckedChange = viewModel::setAiMetadataConsent)
                        Text("Izin kirim metadata non-media ter-sanitasi", style = MaterialTheme.typography.labelSmall, color = colors.primaryText)
                    }
                    OutlinedTextField(
                        value = questionInput,
                        onValueChange = { questionInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Tanya Groq tentang hasil scan") },
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { viewModel.analyzeScanWithAi(questionInput) },
                        enabled = !state.aiIsAnalyzing && state.aiConsent.isEnabledByUser && state.aiConsent.allowMetadataSharing && state.aiCapability.isKeyConfigured,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent, contentColor = colors.onPrimary)
                    ) { Text(if (state.aiIsAnalyzing) "Menganalisis..." else "Analisis dengan Groq AI", fontWeight = FontWeight.Bold) }
                    state.aiErrorMessage?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = colors.warning) }
                    state.aiAnalysisResult?.let { analysis ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(analysis.summary, style = MaterialTheme.typography.bodySmall, color = colors.primaryText)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRationaleDialog(
    permissionStatus: StoragePermissionStatus,
    onDismiss: () -> Unit,
    onUseSafFallback: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = NuvoraTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text("All Files Access Explained", style = MaterialTheme.typography.titleMedium, color = colors.primaryText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (permissionStatus == StoragePermissionStatus.LEGACY_REQUIRED) {
                        "On Android 10 (API 29), storage access lets Nuvora Boost scan accessible shared storage automatically."
                    } else {
                        "Granting All Files Access allows Nuvora Boost to scan Downloads, Documents, Android/media, archives, APKs, temporary files, and duplicate files automatically."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText
                )
                Text(
                    text = "Privacy guarantees:\n• Photos and videos are NEVER scanned or deleted\n• Android/data, Android/obb, and system files remain protected\n• Mixed folders are inspected only for non-media files\n• You can decline and use SAF single-folder scan instead",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.primaryText
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent, contentColor = colors.onPrimary)
            ) {
                Text(if (permissionStatus == StoragePermissionStatus.LEGACY_REQUIRED) "Allow" else "Open Settings", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onUseSafFallback) { Text("Use SAF Folder", color = colors.secondaryText) }
                TextButton(onClick = onDismiss) { Text("Not Now", color = colors.mutedText) }
            }
        }
    )
}

@Composable
private fun ScanDashboardCard(
    res: StorageScanResult,
    candidateBytes: Long,
    selectedBytes: Long,
    showCoverageDetails: Boolean,
    onToggleCoverage: () -> Unit
) {
    val colors = NuvoraTheme.colors
    val durationSec = "%.1fs".format(res.scanDurationMillis / 1000.0)
    NuvoraCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${res.scanMode.label} • ${res.totalScannedFiles} files", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
            StatusPill(text = durationSec, color = colors.primaryAccent)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            StorageStat("Scanned", Formatters.formatBytes(res.totalScannedBytes))
            StorageStat("Candidates", Formatters.formatBytes(candidateBytes))
            StorageStat("Selected", Formatters.formatBytes(selectedBytes))
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            StorageStat("Large", Formatters.formatBytes(res.largeFilesBytes))
            StorageStat("Duplicates", Formatters.formatBytes(res.duplicateRedundantBytes))
            StorageStat("Temp", Formatters.formatBytes(res.temporaryBytes))
            StorageStat("APKs", Formatters.formatBytes(res.apkBytes))
        }
        if (res.scanLimitReached) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Scan stopped at safety limit (${res.totalScannedFiles} files) to protect low-end device memory.", style = MaterialTheme.typography.labelSmall, color = colors.warning)
        }
        Spacer(modifier = Modifier.height(6.dp))
        TextButton(onClick = onToggleCoverage, contentPadding = PaddingValues(0.dp)) {
            Text(
                text = if (showCoverageDetails) "Hide Coverage Report" else "Show Coverage Report (${res.directoriesInspected} dirs, ${res.excludedMediaCount} media excluded)",
                style = MaterialTheme.typography.labelSmall,
                color = if (colors.isDark) colors.primaryAccent else colors.success
            )
        }
        if (showCoverageDetails) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Directories inspected: ${res.directoriesInspected} • Skipped: ${res.directoriesSkipped}", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
                Text("Excluded media files: ${res.excludedMediaCount} (photos, videos, thumbnails)", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
                Text("Protected/skipped system paths: ${res.excludedSystemCount}", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
                if (res.emptyDirectoriesCount > 0) {
                    Text("Empty folders detected: ${res.emptyDirectoriesCount}", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
                }
                res.inaccessibleLocations.take(6).forEach { loc ->
                    Text("• ${loc.path}: ${loc.reason}", style = MaterialTheme.typography.labelSmall, color = colors.mutedText)
                }
                res.scanErrors.take(4).forEach { err ->
                    Text("! $err", style = MaterialTheme.typography.labelSmall, color = colors.warning)
                }
            }
        }
    }
}

@Composable
private fun CleanupOutcomeCard(outcome: CleanupOutcome) {
    val colors = NuvoraTheme.colors
    NuvoraCard(highlighted = true) {
        Text("Cleanup Report: Freed ${Formatters.formatBytes(outcome.freedBytes)}", style = MaterialTheme.typography.titleSmall, color = colors.success)
        Text("Deleted: ${outcome.deletedCount} • Failed/Skipped: ${outcome.failedCount}", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
        val failures = outcome.itemResults.filter { !it.deleted }
        if (failures.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            failures.take(5).forEach { f ->
                Text("• ${f.name}: ${f.errorReason ?: "Failed"}", style = MaterialTheme.typography.labelSmall, color = colors.warning)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScannableFileRow(
    item: ScannableFileItem,
    selected: Boolean,
    onToggle: () -> Unit
) {
    val colors = NuvoraTheme.colors
    NuvoraCard(onClick = onToggle, highlighted = selected) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(checkedColor = colors.primaryAccent, checkmarkColor = colors.onPrimary, uncheckedColor = colors.secondaryText)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall, color = colors.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.relativePath, style = MaterialTheme.typography.labelSmall, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.classificationReason.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(item.classificationReason, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val dupHash = item.duplicateGroupHash
                    item.categories.take(3).forEach { cat ->
                        val label = if (cat == StorageFileCategory.DUPLICATE && dupHash != null) "Duplicate #${dupHash.take(6)}" else cat.label
                        StatusPill(text = label, color = colors.primaryAccent)
                    }
                    if (item.lastModifiedMillis > 0L) {
                        Text(Formatters.formatTimestamp(item.lastModifiedMillis), style = MaterialTheme.typography.labelSmall, color = colors.mutedText, modifier = Modifier.align(Alignment.CenterVertically))
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(if (item.isDirectory) "Folder" else Formatters.formatBytes(item.sizeBytes), style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                if (item.fileExtension.isNotBlank()) {
                    Text(item.fileExtension.uppercase(), style = MaterialTheme.typography.labelSmall, color = colors.mutedText)
                }
            }
        }
    }
}

@Composable
private fun CleanupConfirmationScreen(
    selectedItems: List<ScannableFileItem>,
    totalBytes: Long,
    isDeleting: Boolean,
    onCancel: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val colors = NuvoraTheme.colors
    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        NuvoraTopBar(title = "Confirm Deletion", subtitle = "Permanent deletion • Review carefully", onBack = onCancel)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "warning_box") {
                NuvoraCard(highlighted = true) {
                    Text("Verify ${selectedItems.size} Selected Item(s)", style = MaterialTheme.typography.titleMedium, color = colors.danger)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Total selected size: ${Formatters.formatBytes(totalBytes)}. Deleted files bypass the Recycle Bin and cannot be recovered. Only the exact items listed below will be deleted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                }
            }
            items(items = selectedItems, key = { it.uriString }) { item ->
                NuvoraCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                            Text(item.relativePath, style = MaterialTheme.typography.labelSmall, color = colors.mutedText)
                            if (item.classificationReason.isNotBlank()) {
                                Text(item.classificationReason, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (item.isDirectory) "Empty Dir" else Formatters.formatBytes(item.sizeBytes), style = MaterialTheme.typography.labelMedium, color = colors.warning)
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel, enabled = !isDeleting, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, colors.divider)) {
                Text("Cancel", color = colors.primaryText)
            }
            Button(
                onClick = onConfirmDelete,
                enabled = !isDeleting,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.danger, contentColor = Color.White)
            ) {
                Text(if (isDeleting) "Deleting..." else "Delete Permanently", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StorageStat(label: String, value: String) {
    val colors = NuvoraTheme.colors
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
    }
}
