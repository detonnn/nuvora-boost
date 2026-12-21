package com.nuvora.boost.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.HealthScoreGauge
import com.nuvora.boost.core.ui.components.MetricProgressBar
import com.nuvora.boost.core.ui.components.NuvoraAnimatedSection
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraSkeletonCard
import com.nuvora.boost.core.ui.components.RecommendationCard
import com.nuvora.boost.core.ui.components.SectionHeader
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.components.scoreColor
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RecommendationActionType
import com.nuvora.boost.domain.model.ThermalCondition
import java.util.Calendar

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigateToRam: () -> Unit,
    onNavigateToStorage: () -> Unit,
    onNavigateToBattery: () -> Unit,
    onNavigateToApps: () -> Unit,
    onNavigateToGaming: () -> Unit,
    onNavigateToAnalyzer: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenSystemBatterySaver: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NuvoraTheme.colors

    val snapshot = state.snapshot

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // 1. Header: Greeting + device name + compact History/Settings shortcuts
        DashboardHeader(
            deviceName = snapshot?.hardware?.displayName ?: "Nuvora Boost",
            onNavigateToHistory = onNavigateToHistory,
            onNavigateToSettings = onNavigateToSettings
        )

        if (snapshot == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (state.errorMessage != null) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Couldn't read device telemetry",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.danger
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondaryText
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = viewModel::retry,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryAccent,
                                contentColor = colors.onPrimary
                            )
                        ) {
                            Text("Retry", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NuvoraSkeletonCard(height = 148.dp)
                        NuvoraSkeletonCard(height = 96.dp)
                        NuvoraSkeletonCard(height = 96.dp)
                    }
                }
            }
            return@Column
        }

        val bt = snapshot.batteryThermal
        val thermalColor = when (bt.thermalCondition) {
            ThermalCondition.NOMINAL, ThermalCondition.UNKNOWN -> colors.success
            ThermalCondition.LIGHT, ThermalCondition.MODERATE -> colors.warning
            else -> colors.danger
        }
        val ramColor = when {
            snapshot.ram.isLowMemory -> colors.danger
            snapshot.ram.usagePercent >= state.activeProfile.ramWarningPercent -> colors.warning
            else -> colors.primaryAccent
        }
        val storageColor = when {
            snapshot.storage.usagePercent >= 88f -> colors.danger
            snapshot.storage.usagePercent >= 78f -> colors.warning
            else -> colors.success
        }
        val batteryColor = when {
            bt.levelPercent <= 20 && !bt.isCharging -> colors.warning
            else -> colors.success
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            state.statusBannerMessage?.let { msg ->
                item(key = "banner") {
                    NuvoraAnimatedSection(visible = true, delayMillis = 40) {
                    NuvoraCard(highlighted = true, padding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::dismissBanner) {
                                Text(
                                    text = "OK",
                                    color = if (colors.isDark) colors.primaryAccent else colors.success,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    }
                }
            }

            // 2. Main Device Health Card
            item(key = "hero_health") {
                val score = snapshot.healthReport.overallScore
                val overallColor = scoreColor(score)

                NuvoraCard(padding = 18.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HealthScoreGauge(
                            score = score,
                            label = snapshot.healthReport.gradeLabel,
                            size = 114.dp
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            StatusPill(
                                text = state.activeProfile.displayName,
                                color = overallColor
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Device Health",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryText
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Android ${snapshot.hardware.androidRelease} • ${snapshot.hardware.cpuCores} cores",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Last scan: ${Formatters.formatTimestamp(state.lastScanTimestampMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.mutedText
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    MetricProgressBar(
                        progressPercent = score.toFloat(),
                        color = overallColor,
                        height = 8.dp
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = viewModel::scanDevice,
                            enabled = !state.isScanning && !state.isOptimizing,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.divider),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = colors.primaryText
                            )
                        ) {
                            Icon(
                                imageVector = NuvoraIcons.Scan,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isScanning) "Scanning..." else "Scan",
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = viewModel::runSafeOptimize,
                            enabled = !state.isScanning && !state.isOptimizing,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryAccent,
                                contentColor = colors.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = NuvoraIcons.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isOptimizing) "Optimizing..." else "Optimize",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 3. Quick Statistics (2x2 compact grid)
            item(key = "quick_stats") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickStatTile(
                            title = "RAM",
                            value = Formatters.formatPercent(snapshot.ram.usagePercent),
                            subtitle = "${Formatters.formatBytes(snapshot.ram.availableBytes)} free",
                            progress = snapshot.ram.usagePercent,
                            accent = ramColor,
                            icon = NuvoraIcons.Ram,
                            onClick = onNavigateToRam,
                            modifier = Modifier.weight(1f)
                        )
                        QuickStatTile(
                            title = "Storage",
                            value = Formatters.formatPercent(snapshot.storage.usagePercent),
                            subtitle = "${Formatters.formatBytes(snapshot.storage.availableBytes)} free",
                            progress = snapshot.storage.usagePercent,
                            accent = storageColor,
                            icon = NuvoraIcons.Storage,
                            onClick = onNavigateToStorage,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickStatTile(
                            title = "Battery",
                            value = "${bt.levelPercent}%",
                            subtitle = bt.chargingState.label,
                            progress = bt.levelPercent.toFloat(),
                            accent = batteryColor,
                            icon = NuvoraIcons.Battery,
                            onClick = onNavigateToBattery,
                            modifier = Modifier.weight(1f)
                        )
                        QuickStatTile(
                            title = "Temperature",
                            value = Formatters.formatTemperature(bt.temperatureCelsius),
                            subtitle = bt.thermalCondition.label,
                            progress = ((bt.temperatureCelsius - 20f) / 30f * 100f).coerceIn(0f, 100f),
                            accent = thermalColor,
                            icon = NuvoraIcons.Thermometer,
                            onClick = onNavigateToBattery,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Performance Profile Selector (Daily / Balanced / Gaming)
            item(key = "performance_profile") {
                NuvoraCard(padding = 14.dp) {
                    Text(
                        text = "Performance Profile",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primaryText
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.trackBackground)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PerformanceProfile.entries.forEach { profile ->
                            val active = state.activeProfile == profile
                            val label = when (profile) {
                                PerformanceProfile.DAILY -> "Daily"
                                PerformanceProfile.BALANCED -> "Balanced"
                                PerformanceProfile.GAMING -> "Gaming"
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (active) colors.primaryAccent else Color.Transparent)
                                    .clickable { viewModel.selectProfile(profile) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) colors.onPrimary else colors.secondaryText
                                )
                            }
                        }
                    }
                }
            }

            // 5. Quick Actions
            item(key = "quick_actions") {
                SectionHeader(
                    title = "Quick Actions",
                    actionLabel = "Full Analysis",
                    onAction = onNavigateToAnalyzer
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        title = "Quick Clean",
                        subtitle = "Caches & apps",
                        icon = NuvoraIcons.Bolt,
                        onClick = onNavigateToApps,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        title = "RAM Monitor",
                        subtitle = "Live memory",
                        icon = NuvoraIcons.Ram,
                        onClick = onNavigateToRam,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        title = "Storage Analyzer",
                        subtitle = "SAF safe clean",
                        icon = NuvoraIcons.Folder,
                        onClick = onNavigateToStorage,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        title = "Gaming Profile",
                        subtitle = "Readiness check",
                        icon = NuvoraIcons.Gaming,
                        onClick = onNavigateToGaming,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 6. Recommendations
            if (snapshot.healthReport.recommendations.isNotEmpty()) {
                item(key = "recommendations_header") {
                    SectionHeader(
                        title = "Recommendations (${snapshot.healthReport.recommendations.size})",
                        actionLabel = "See All",
                        onAction = onNavigateToAnalyzer
                    )
                }

                items(
                    items = snapshot.healthReport.recommendations,
                    key = { it.id }
                ) { rec ->
                    val (label, callback) = when (rec.actionType) {
                        RecommendationActionType.OPEN_RAM_MONITOR -> "Inspect RAM" to onNavigateToRam
                        RecommendationActionType.OPEN_STORAGE_CLEANER -> "Open Storage" to onNavigateToStorage
                        RecommendationActionType.OPEN_BATTERY_MONITOR -> "Inspect Battery" to onNavigateToBattery
                        RecommendationActionType.OPEN_APP_MANAGER -> "Review Apps" to onNavigateToApps
                        RecommendationActionType.OPEN_GAMING_MODE -> "Gaming Checklist" to onNavigateToGaming
                        RecommendationActionType.OPEN_SYSTEM_BATTERY_SAVER -> "Battery Saver" to onOpenSystemBatterySaver
                        null -> null to null
                    }
                    RecommendationCard(
                        recommendation = rec,
                        actionLabel = label,
                        onActionClick = callback
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun DashboardHeader(
    deviceName: String,
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val colors = NuvoraTheme.colors
    val greeting = greetingForCurrentHour()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = NuvoraIcons.Smartphone,
                contentDescription = deviceName,
                tint = if (colors.isDark) colors.primaryAccent else colors.primaryText,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.labelMedium,
                color = colors.secondaryText
            )
            Text(
                text = deviceName,
                style = MaterialTheme.typography.titleLarge,
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = CircleShape,
            color = colors.surface,
            border = if (colors.isDark) BorderStroke(1.dp, colors.divider) else null,
            modifier = Modifier.size(40.dp)
        ) {
            IconButton(onClick = onNavigateToHistory) {
                Icon(
                    imageVector = NuvoraIcons.History,
                    contentDescription = "History",
                    tint = colors.primaryText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = CircleShape,
            color = colors.surface,
            border = if (colors.isDark) BorderStroke(1.dp, colors.divider) else null,
            modifier = Modifier.size(40.dp)
        ) {
            IconButton(onClick = onNavigateToSettings) {
                Icon(
                    imageVector = NuvoraIcons.Settings,
                    contentDescription = "Settings",
                    tint = colors.primaryText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickStatTile(
    title: String,
    value: String,
    subtitle: String,
    progress: Float,
    accent: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NuvoraTheme.colors
    NuvoraCard(modifier = modifier, onClick = onClick, padding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = colors.secondaryText
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accent.copy(alpha = if (colors.isDark) 0.18f else 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = colors.primaryText,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = colors.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(10.dp))
        MetricProgressBar(
            progressPercent = progress,
            color = accent,
            height = 6.dp
        )
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NuvoraTheme.colors
    NuvoraCard(modifier = modifier, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (colors.isDark) colors.primaryAccent else colors.primaryText,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun greetingForCurrentHour(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
}
