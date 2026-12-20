package com.nuvora.boost.feature.storage

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.MetricProgressBar
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraColors
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.ScannableFileItem

@Composable
fun StorageScreen(
    viewModel: StorageViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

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

    Column(modifier = Modifier.fillMaxSize()) {
        NuvoraTopBar(
            title = "Smart Storage Cleaner",
            subtitle = "Storage Access Framework • Zero auto-deletion",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Storage usage overview
            state.storageSnapshot?.let { storage ->
                item(key = "storage_overview") {
                    NuvoraCard(highlighted = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Internal Storage Overview",
                                style = MaterialTheme.typography.titleMedium,
                                color = NuvoraColors.TextPrimary
                            )
                            StatusPill(
                                text = "${Formatters.formatPercent(storage.usagePercent)} Used",
                                color = if (storage.usagePercent >= 88f) NuvoraColors.CriticalCoral else NuvoraColors.CyanAccent
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        MetricProgressBar(
                            progressPercent = storage.usagePercent,
                            color = if (storage.usagePercent >= 88f) NuvoraColors.CriticalCoral else NuvoraColors.BlueAccent
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StorageStat("Total", Formatters.formatBytes(storage.totalBytes))
                            StorageStat("Used", Formatters.formatBytes(storage.usedBytes))
                            StorageStat("Available", Formatters.formatBytes(storage.availableBytes))
                        }
                    }
                }
            }

            // SAF Folder Authorization & Scan Controls
            item(key = "saf_controls") {
                NuvoraCard {
                    Text(
                        text = "Accessible Folder Inspection (SAF)",
                        style = MaterialTheme.typography.titleSmall,
                        color = NuvoraColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Select a folder (e.g., Downloads) to scan for large files (>=${state.largeFileThresholdMb} MB), duplicate files (SHA-256 content match), and temporary residuals. Nuvora Boost never promises universal third-party app cache clearing and never deletes files without your confirmation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvoraColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { folderPicker.launch(null) },
                            enabled = !state.isScanning,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NuvoraColors.CyanAccent)
                        ) {
                            Icon(NuvoraIcons.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.safTreeUriString == null) "Choose Folder" else "Change Folder")
                        }

                        Button(
                            onClick = viewModel::scanAuthorizedFolder,
                            enabled = !state.isScanning && state.safTreeUriString != null,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NuvoraColors.CyanAccent,
                                contentColor = Color(0xFF002029)
                            )
                        ) {
                            Icon(NuvoraIcons.Scan, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.isScanning) "Scanning..." else "Scan Folder", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (state.isScanning) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = NuvoraColors.CyanAccent,
                            trackColor = NuvoraColors.DeepNavyBg
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Scanned ${state.scanProgressCount} files • ${state.scanCurrentFileName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NuvoraColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            state.errorMessage?.let { err ->
                item(key = "error_card") {
                    NuvoraCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = NuvoraColors.CautionAmber,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::dismissError) {
                                Text("OK", color = NuvoraColors.CyanAccent)
                            }
                        }
                    }
                }
            }

            state.lastCleanupOutcome?.let { outcome ->
                item(key = "cleanup_outcome") {
                    NuvoraCard(highlighted = true) {
                        Text(
                            text = "Cleanup Complete: Reclaimed ${Formatters.formatBytes(outcome.freedBytes)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = NuvoraColors.HealthyGreen
                        )
                        Text(
                            text = "Deleted ${outcome.deletedCount} file(s)" +
                                if (outcome.failedCount > 0) " (${outcome.failedCount} skipped/protected)." else ".",
                            style = MaterialTheme.typography.bodySmall,
                            color = NuvoraColors.TextSecondary
                        )
                    }
                }
            }

            // Scan Summary & Filter Chips
            state.scanResult?.let { res ->
                item(key = "scan_summary") {
                    NuvoraCard {
                        Text(
                            text = "Folder: ${res.rootName} (${res.totalScannedFiles} files inspected)",
                            style = MaterialTheme.typography.titleSmall,
                            color = NuvoraColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StorageStat("Large", Formatters.formatBytes(res.largeFilesBytes))
                            StorageStat("Downloads", Formatters.formatBytes(res.downloadsBytes))
                            StorageStat("Duplicates", Formatters.formatBytes(res.duplicateRedundantBytes))
                            StorageStat("Temp", Formatters.formatBytes(res.temporaryBytes))
                        }
                    }
                }
            }

            item(key = "filter_bar") {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StorageFilterTab.entries.forEach { tab ->
                            FilterChip(
                                selected = state.activeFilter == tab,
                                onClick = { viewModel.setFilter(tab) },
                                label = { Text(tab.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NuvoraColors.CyanMuted,
                                    selectedLabelColor = NuvoraColors.CyanAccent
                                )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = viewModel::selectTemporaryFilesOnly) {
                            Text("Select Safe Temporary Only", color = NuvoraColors.CyanAccent)
                        }
                        if (state.selectedUris.isNotEmpty()) {
                            TextButton(onClick = viewModel::clearSelection) {
                                Text("Clear Selection", color = NuvoraColors.TextSecondary)
                            }
                        }
                    }
                }
            }

            val items = state.allDisplayItems
            if (items.isEmpty() && !state.isScanning) {
                item(key = "empty_files") {
                    NuvoraCard {
                        Text(
                            text = if (state.scanResult == null) {
                                "No folder scanned yet. Tap 'Choose Folder' above to inspect Downloads or shared directories."
                            } else {
                                "No candidate files matched '${state.activeFilter.label}'."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = NuvoraColors.TextSecondary
                        )
                    }
                }
            } else {
                items(items = items, key = { it.uriString }) { fileItem ->
                    ScannableFileRow(
                        item = fileItem,
                        selected = fileItem.uriString in state.selectedUris,
                        onToggle = { viewModel.toggleFileSelection(fileItem.uriString) }
                    )
                }
            }
        }

        // Sticky bottom action bar when user has selected files
        if (state.selectedUris.isNotEmpty()) {
            NuvoraCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                highlighted = true
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${state.selectedItems.size} file(s) selected",
                            style = MaterialTheme.typography.titleSmall,
                            color = NuvoraColors.TextPrimary
                        )
                        Text(
                            text = "Reclaim ${Formatters.formatBytes(state.selectedTotalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NuvoraColors.CyanAccent
                        )
                    }
                    Button(
                        onClick = viewModel::requestCleanupConfirmation,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NuvoraColors.CriticalCoral,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(NuvoraIcons.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Review & Clean", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannableFileRow(
    item: ScannableFileItem,
    selected: Boolean,
    onToggle: () -> Unit
) {
    NuvoraCard(onClick = onToggle, highlighted = selected) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = NuvoraColors.CyanAccent,
                    checkmarkColor = Color(0xFF002029)
                )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = NuvoraColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.relativePath,
                    style = MaterialTheme.typography.labelSmall,
                    color = NuvoraColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val dupHash = item.duplicateGroupHash
                    item.categories.forEach { cat ->
                        val label = if (cat.name == "DUPLICATE" && dupHash != null) {
                            "Duplicate #${dupHash.take(6)}"
                        } else {
                            cat.label
                        }
                        StatusPill(text = label, color = NuvoraColors.CyanAccent)
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = Formatters.formatBytes(item.sizeBytes),
                style = MaterialTheme.typography.titleSmall,
                color = NuvoraColors.TextPrimary
            )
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
    Column(modifier = Modifier.fillMaxSize()) {
        NuvoraTopBar(
            title = "Confirm File Deletion",
            subtitle = "Permanent Storage Access Framework deletion",
            onBack = onCancel
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "warning_box") {
                NuvoraCard(highlighted = true) {
                    Text(
                        text = "Verify Selected Files (${selectedItems.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = NuvoraColors.CriticalCoral
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Total space to reclaim: ${Formatters.formatBytes(totalBytes)}. Files deleted via Android Storage Access Framework bypass Recycle Bin and cannot be recovered. Please review every file below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvoraColors.TextSecondary
                    )
                }
            }

            items(items = selectedItems, key = { it.uriString }) { item ->
                NuvoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = NuvoraColors.TextPrimary
                            )
                            Text(
                                text = item.relativePath,
                                style = MaterialTheme.typography.labelSmall,
                                color = NuvoraColors.TextMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Formatters.formatBytes(item.sizeBytes),
                            style = MaterialTheme.typography.labelMedium,
                            color = NuvoraColors.CautionAmber
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                enabled = !isDeleting,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Cancel", color = NuvoraColors.TextPrimary)
            }
            Button(
                onClick = onConfirmDelete,
                enabled = !isDeleting,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NuvoraColors.CriticalCoral,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = if (isDeleting) "Deleting..." else "Delete Permanently",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun StorageStat(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = NuvoraColors.TextMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = NuvoraColors.TextPrimary)
    }
}
