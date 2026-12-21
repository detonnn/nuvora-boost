package com.nuvora.boost.feature.apps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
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
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.CacheCleanCategory
import com.nuvora.boost.domain.model.InstalledAppItem

@Composable
fun AppsScreen(
    viewModel: AppsViewModel,
    onBack: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenAppSettings: (String) -> Unit,
    onRequestUninstall: (String) -> Unit,
    onNavigateToStorage: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = NuvoraTheme.colors
    val accentText = if (colors.isDark) colors.primaryAccent else colors.success

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResumeScreen()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pendingPkg = state.pendingGuidedPackageToOpen
    LaunchedEffect(pendingPkg) {
        if (pendingPkg != null) {
            viewModel.consumePendingGuidedPackage()
            onOpenAppSettings(pendingPkg)
        }
    }

    if (state.showQuickCleanReview) {
        QuickCleanReviewScreen(
            state = state,
            onToggleCategory = viewModel::toggleQuickCleanCategory,
            onCancel = viewModel::closeQuickCleanReview,
            onExecute = viewModel::executeQuickClean,
            onOpenStorageCleaner = {
                viewModel.closeQuickCleanReview()
                onNavigateToStorage()
            }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        NuvoraTopBar(
            title = "App Manager",
            subtitle = "${state.filteredApps.size} visible apps • ${state.activeProfile.displayName}",
            onBack = onBack,
            trailing = {
                TextButton(onClick = { viewModel.reloadApps(forceRefresh = true) }) {
                    Text("Refresh", color = accentText, fontWeight = FontWeight.SemiBold)
                }
            }
        )

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = { Text("Search app or package name...", color = colors.mutedText) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.primaryAccent,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.primaryText,
                    unfocusedTextColor = colors.primaryText
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppSortOrder.entries.forEach { sort ->
                    val selected = state.sortOrder == sort
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.setSortOrder(sort) },
                        label = { Text(sort.label) },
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
                FilterChip(
                    selected = state.includeSystemApps,
                    onClick = viewModel::toggleIncludeSystemApps,
                    label = { Text("System Apps") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = if (colors.isDark) colors.primaryAccent else colors.primaryText,
                        labelColor = colors.secondaryText
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = state.includeSystemApps,
                        borderColor = colors.divider,
                        selectedBorderColor = colors.primaryAccent
                    )
                )
            }
        }

        if (state.isLoading && state.allApps.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primaryAccent)
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "quick_clean_card") {
                val estimated = state.ownCacheBytes +
                    if (state.selectedCachePackages.isNotEmpty()) {
                        state.selectedThirdPartyCacheBytes
                    } else {
                        state.totalEstimatedThirdPartyCacheBytes
                    }
                NuvoraCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Quick Clean",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryText
                            )
                            Text(
                                text = "Own cache: ${Formatters.formatBytes(state.ownCacheBytes)} • " +
                                    if (state.hasUsagePermission) {
                                        "${state.appsWithCache.size} app(s) with cache"
                                    } else {
                                        "Grant Usage Access to estimate app caches"
                                    },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryText
                            )
                        }
                        StatusPill(
                            text = Formatters.formatBytes(estimated),
                            color = colors.primaryAccent
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Honest scope: Direct cleanup covers Nuvora Boost's own cache; third-party caches open safely in Android App Info.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = viewModel::openQuickCleanReview,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryAccent,
                                contentColor = colors.onPrimary
                            )
                        ) {
                            Icon(NuvoraIcons.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Review Clean", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onNavigateToStorage,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.divider),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primaryText)
                        ) {
                            Text("Storage")
                        }
                    }
                }
            }

            state.lastQuickCleanResult?.let { res ->
                item(key = "quick_clean_result") {
                    NuvoraCard {
                        Text(
                            text = "Last Quick Clean Summary",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.success
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = res.summaryNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondaryText
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MiniStat("Scanned", "${res.scannedCount}")
                            MiniStat("Attempted", "${res.attemptedCount}")
                            MiniStat("Direct", "${res.cleanedDirectlyCount}")
                            MiniStat("Guided", "${res.guidedExternallyCount}")
                            MiniStat("Freed", Formatters.formatBytes(res.reclaimedBytes))
                        }
                    }
                }
            }

            state.guidedCacheNotice?.let { notice ->
                item(key = "guided_notice") {
                    NuvoraCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::dismissNotice) {
                                Text("OK", color = accentText)
                            }
                        }
                    }
                }
            }

            if (!state.hasUsagePermission) {
                item(key = "usage_permission_card") {
                    NuvoraCard {
                        Text(
                            text = "Optional: Authorize Usage & Cache Stats",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Without Usage Access, Nuvora Boost shows accessible APK sizes only. Granting Usage Access unlocks app+data+cache sizes and 7-day usage stats.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondaryText
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onOpenUsageAccessSettings,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.divider),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primaryText)
                        ) {
                            Text("Grant Usage Access")
                        }
                    }
                }
            }

            state.errorMessage?.let { err ->
                item(key = "error") {
                    NuvoraCard {
                        Text(text = err, style = MaterialTheme.typography.bodySmall, color = colors.warning)
                    }
                }
            }

            items(items = state.filteredApps, key = { it.packageName }) { app ->
                AppListRow(
                    app = app,
                    selectedForCache = app.packageName in state.selectedCachePackages,
                    onToggleSelect = { viewModel.toggleAppCacheSelection(app.packageName) },
                    onClearCache = { viewModel.requestIndividualClearCache(app) },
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
    selectedForCache: Boolean,
    onToggleSelect: () -> Unit,
    onClearCache: () -> Unit,
    onOpenSettings: () -> Unit,
    onUninstall: () -> Unit
) {
    val colors = NuvoraTheme.colors
    val accentText = if (colors.isDark) colors.primaryAccent else colors.success
    val displaySize = app.totalAuthorizedSizeBytes ?: app.apkSizeBytes
    val sizePrefix = if (app.totalAuthorizedSizeBytes != null) "Total" else "APK"

    NuvoraCard(highlighted = selectedForCache, padding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selectedForCache,
                onCheckedChange = { onToggleSelect() },
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.primaryAccent,
                    checkmarkColor = colors.onPrimary,
                    uncheckedColor = colors.secondaryText
                )
            )
            AsyncAppIcon(
                packageName = app.packageName,
                contentDescription = app.appName
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        text = "$sizePrefix: ${Formatters.formatBytes(displaySize)}",
                        color = colors.primaryAccent
                    )
                    app.cacheSizeBytes?.let { cache ->
                        StatusPill(
                            text = "Cache: ${Formatters.formatBytes(cache)}",
                            color = if (cache > 10L * 1024L * 1024L) {
                                colors.warning
                            } else {
                                colors.success
                            }
                        )
                    }
                    if (app.isSystemApp) {
                        StatusPill(text = "System", color = colors.mutedText)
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
                color = colors.secondaryText
            )
        }

        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onClearCache) {
                Text("Clear Cache", color = accentText)
            }
            TextButton(onClick = onOpenSettings) {
                Text("App Info", color = colors.primaryText)
            }
            if (!app.isSystemApp) {
                TextButton(onClick = onUninstall) {
                    Text("Uninstall", color = colors.danger)
                }
            }
        }
    }
}

@Composable
private fun QuickCleanReviewScreen(
    state: AppsUiState,
    onToggleCategory: (CacheCleanCategory) -> Unit,
    onCancel: () -> Unit,
    onExecute: () -> Unit,
    onOpenStorageCleaner: () -> Unit
) {
    val colors = NuvoraTheme.colors
    val accentText = if (colors.isDark) colors.primaryAccent else colors.success
    val hasDirect = CacheCleanCategory.OWN_APP_CACHE in state.selectedQuickCleanCategories
    val hasGuided = CacheCleanCategory.THIRD_PARTY_APP_CACHE in state.selectedQuickCleanCategories
    val guidedCount = if (state.selectedCachePackages.isNotEmpty()) {
        state.selectedCachePackages.size
    } else {
        state.appsWithCache.take(5).size
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        NuvoraTopBar(
            title = "Review Quick Clean",
            subtitle = "Account data, logins, and personal files are never cleared",
            onBack = onCancel
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "explanation") {
                NuvoraCard(highlighted = true) {
                    Text(
                        text = "Android Cache Security Boundaries",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primaryText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Nuvora Boost clears its own temporary cache directly. For other apps, Android requires either system privileges or MANAGE_EXTERNAL_STORAGE, which we do not request. Quick Clean guides you directly to Android's official App Info screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                }
            }

            items(items = listOf(CacheCleanCategory.OWN_APP_CACHE, CacheCleanCategory.THIRD_PARTY_APP_CACHE)) { cat ->
                val checked = cat in state.selectedQuickCleanCategories
                NuvoraCard(onClick = { onToggleCategory(cat) }, highlighted = checked) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleCategory(cat) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = colors.primaryAccent,
                                checkmarkColor = colors.onPrimary,
                                uncheckedColor = colors.secondaryText
                            )
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.primaryText
                                )
                                StatusPill(
                                    text = if (cat.canCleanDirectly) "Direct" else "Guided ($guidedCount)",
                                    color = if (cat.canCleanDirectly) colors.success else colors.warning
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = cat.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryText
                            )
                        }
                    }
                }
            }

            item(key = "saf_link") {
                NuvoraCard(onClick = onOpenStorageCleaner) {
                    Text(
                        text = CacheCleanCategory.SAF_TEMPORARY_FILES.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primaryText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = CacheCleanCategory.SAF_TEMPORARY_FILES.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Open Smart Storage Cleaner →",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentText,
                        fontWeight = FontWeight.SemiBold
                    )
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
                enabled = !state.isCleaning,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.divider)
            ) {
                Text("Cancel", color = colors.primaryText)
            }
            Button(
                onClick = onExecute,
                enabled = !state.isCleaning && (hasDirect || hasGuided),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryAccent,
                    contentColor = colors.onPrimary
                )
            ) {
                Text(
                    text = if (state.isCleaning) "Cleaning..." else "Run Quick Clean",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    val colors = NuvoraTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
        Text(text = value, style = MaterialTheme.typography.labelMedium, color = colors.primaryText)
    }
}
