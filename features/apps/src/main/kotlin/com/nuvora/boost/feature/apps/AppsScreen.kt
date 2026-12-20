package com.nuvora.boost.feature.apps

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.AsyncAppIcon
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.theme.NuvoraColors
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.InstalledAppItem

@Composable
fun AppsScreen(
    viewModel: AppsViewModel,
    onBack: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenAppSettings: (String) -> Unit,
    onRequestUninstall: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh automatically when returning from Android Usage Access Settings or Uninstall confirmation
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.reloadApps()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        NuvoraTopBar(
            title = "App Manager",
            subtitle = "${state.filteredApps.size} visible apps • Package visibility compliant",
            onBack = onBack
        )

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = { Text("Search app or package name...", color = NuvoraColors.TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NuvoraColors.CyanAccent,
                    unfocusedBorderColor = NuvoraColors.CardBorder,
                    focusedTextColor = NuvoraColors.TextPrimary,
                    unfocusedTextColor = NuvoraColors.TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppSortOrder.entries.forEach { sort ->
                    FilterChip(
                        selected = state.sortOrder == sort,
                        onClick = { viewModel.setSortOrder(sort) },
                        label = { Text(sort.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NuvoraColors.CyanMuted,
                            selectedLabelColor = NuvoraColors.CyanAccent
                        )
                    )
                }
                FilterChip(
                    selected = state.includeSystemApps,
                    onClick = viewModel::toggleIncludeSystemApps,
                    label = { Text("System Apps") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NuvoraColors.CyanMuted,
                        selectedLabelColor = NuvoraColors.CyanAccent
                    )
                )
            }
        }

        if (state.isLoading && state.allApps.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NuvoraColors.CyanAccent)
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!state.hasUsagePermission) {
                item(key = "usage_permission_card") {
                    NuvoraCard(highlighted = true) {
                        Text(
                            text = "Optional: Authorize Usage & Full Size Stats",
                            style = MaterialTheme.typography.titleSmall,
                            color = NuvoraColors.CyanAccent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Without Usage Access, Nuvora Boost shows accessible base APK sizes only. Granting Android Usage Access unlocks full app+data+cache sizes and 7-day screen-time stats to spot unused heavy apps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NuvoraColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onOpenUsageAccessSettings,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NuvoraColors.CyanAccent)
                        ) {
                            Text("Grant Usage Access in Android Settings")
                        }
                    }
                }
            }

            state.errorMessage?.let { err ->
                item(key = "error") {
                    NuvoraCard {
                        Text(text = err, style = MaterialTheme.typography.bodySmall, color = NuvoraColors.CautionAmber)
                    }
                }
            }

            items(items = state.filteredApps, key = { it.packageName }) { app ->
                AppListRow(
                    app = app,
                    onOpenSettings = { onOpenAppSettings(app.packageName) },
                    onUninstall = { onRequestUninstall(app.packageName) }
                )
            }

            item(key = "spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AppListRow(
    app: InstalledAppItem,
    onOpenSettings: () -> Unit,
    onUninstall: () -> Unit
) {
    val displaySize = app.totalAuthorizedSizeBytes ?: app.apkSizeBytes
    val sizePrefix = if (app.totalAuthorizedSizeBytes != null) "Total" else "APK"

    NuvoraCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncAppIcon(
                packageName = app.packageName,
                contentDescription = app.appName
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color = NuvoraColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = NuvoraColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        text = "$sizePrefix: ${Formatters.formatBytes(displaySize)}",
                        color = NuvoraColors.CyanAccent
                    )
                    app.cacheSizeBytes?.takeIf { it > 1024L * 1024L }?.let { cache ->
                        StatusPill(
                            text = "Cache ${Formatters.formatBytes(cache)}",
                            color = NuvoraColors.CautionAmber
                        )
                    }
                    if (app.isSystemApp) {
                        StatusPill(text = "System", color = NuvoraColors.TextMuted)
                    }
                }
            }
        }

        val lastUsed = app.lastTimeUsedMillis
        val fg7d = app.foregroundTimeLast7DaysMillis
        if (lastUsed != null || fg7d != null) {
            Spacer(modifier = Modifier.height(6.dp))
            val usedText = buildString {
                if (fg7d != null) append("7-day usage: ${Formatters.formatDurationShort(fg7d)}")
                if (lastUsed != null) {
                    if (isNotEmpty()) append(" • ")
                    append("Last opened: ${Formatters.formatTimestamp(lastUsed)}")
                }
            }
            Text(
                text = usedText,
                style = MaterialTheme.typography.labelSmall,
                color = NuvoraColors.TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onOpenSettings) {
                Text("App Info / Cache", color = NuvoraColors.CyanAccent)
            }
            if (!app.isSystemApp) {
                TextButton(onClick = onUninstall) {
                    Text("Uninstall", color = NuvoraColors.CriticalCoral)
                }
            }
        }
    }
}
