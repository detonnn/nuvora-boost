package com.nuvora.boost.feature.dashboard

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.HealthScoreGauge
import com.nuvora.boost.core.ui.components.MetricProgressBar
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.RecommendationCard
import com.nuvora.boost.core.ui.components.SectionHeader
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraColors
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.RecommendationActionType
import com.nuvora.boost.domain.model.ThermalCondition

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

    Column(modifier = Modifier.fillMaxSize()) {
        NuvoraTopBar(
            title = "Nuvora Boost",
            subtitle = "Personal Device Diagnostics • ${state.activeProfile.displayName}",
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onNavigateToHistory) {
                        Icon(
                            imageVector = NuvoraIcons.History,
                            contentDescription = "History",
                            tint = NuvoraColors.TextSecondary
                        )
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(
                            imageVector = NuvoraIcons.Settings,
                            contentDescription = "Settings",
                            tint = NuvoraColors.TextSecondary
                        )
                    }
                }
            }
        )

        val snapshot = state.snapshot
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
                            color = NuvoraColors.CriticalCoral
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = NuvoraColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = viewModel::retry) { Text("Retry") }
                    }
                } else {
                    CircularProgressIndicator(color = NuvoraColors.CyanAccent)
                }
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.statusBannerMessage?.let { msg ->
                item(key = "banner") {
                    NuvoraCard(highlighted = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = NuvoraColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::dismissBanner) {
                                Text("Dismiss", color = NuvoraColors.CyanAccent)
                            }
                        }
                    }
                }
            }

            // Hero Health Score + Scan Device & Optimize Actions
            item(key = "hero_health") {
                NuvoraCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HealthScoreGauge(
                            score = snapshot.healthReport.overallScore,
                            label = snapshot.healthReport.gradeLabel
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            StatusPill(
                                text = state.activeProfile.displayName,
                                color = NuvoraColors.CyanAccent
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = snapshot.hardware.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = NuvoraColors.TextPrimary
                            )
                            Text(
                                text = "Android ${snapshot.hardware.androidRelease} (API ${snapshot.hardware.sdkInt})",
                                style = MaterialTheme.typography.bodySmall,
                                color = NuvoraColors.TextSecondary
                            )
                            Text(
                                text = buildProcessorLine(
                                    snapshot.hardware.processorInfo,
                                    snapshot.hardware.cpuCores,
                                    snapshot.hardware.maxCpuFreqMhz
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = NuvoraColors.TextMuted
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Last scan: ${Formatters.formatTimestamp(state.lastScanTimestampMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NuvoraColors.TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = viewModel::scanDevice,
                            enabled = !state.isScanning && !state.isOptimizing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = NuvoraColors.CyanAccent
                            )
                        ) {
                            Icon(
                                imageVector = NuvoraIcons.Scan,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.isScanning) "Scanning..." else "Scan Device")
                        }

                        Button(
                            onClick = viewModel::runSafeOptimize,
                            enabled = !state.isScanning && !state.isOptimizing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NuvoraColors.CyanAccent,
                                contentColor = Color(0xFF002029)
                            )
                        ) {
                            Icon(
                                imageVector = NuvoraIcons.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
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

            // Real-time RAM & Storage Telemetry Cards
            item(key = "ram_card") {
                NuvoraCard(onClick = onNavigateToRam) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = NuvoraIcons.Ram,
                                contentDescription = null,
                                tint = NuvoraColors.CyanAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "RAM Intelligence",
                                style = MaterialTheme.typography.titleSmall,
                                color = NuvoraColors.TextPrimary
                            )
                        }
                        StatusPill(
                            text = if (snapshot.ram.isLowMemory) {
                                "Low Memory"
                            } else {
                                Formatters.formatPercent(snapshot.ram.usagePercent) + " Used"
                            },
                            color = if (snapshot.ram.isLowMemory || snapshot.ram.usagePercent >= 85f) {
                                NuvoraColors.CautionAmber
                            } else {
                                NuvoraColors.CyanAccent
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    MetricProgressBar(
                        progressPercent = snapshot.ram.usagePercent,
                        color = if (snapshot.ram.isLowMemory) NuvoraColors.CriticalCoral else NuvoraColors.CyanAccent
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricKeyValue("Total RAM", Formatters.formatBytes(snapshot.ram.totalBytes))
                        MetricKeyValue("Used RAM", Formatters.formatBytes(snapshot.ram.usedBytes))
                        MetricKeyValue("Available", Formatters.formatBytes(snapshot.ram.availableBytes))
                    }
                }
            }

            item(key = "storage_card") {
                NuvoraCard(onClick = onNavigateToStorage) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = NuvoraIcons.Storage,
                                contentDescription = null,
                                tint = NuvoraColors.BlueAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Internal Storage",
                                style = MaterialTheme.typography.titleSmall,
                                color = NuvoraColors.TextPrimary
                            )
                        }
                        StatusPill(
                            text = "${Formatters.formatPercent(snapshot.storage.usagePercent)} Used",
                            color = if (snapshot.storage.usagePercent >= 88f) {
                                NuvoraColors.CriticalCoral
                            } else {
                                NuvoraColors.HealthyGreen
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    MetricProgressBar(
                        progressPercent = snapshot.storage.usagePercent,
                        color = if (snapshot.storage.usagePercent >= 88f) {
                            NuvoraColors.CriticalCoral
                        } else {
                            NuvoraColors.BlueAccent
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricKeyValue("Total Storage", Formatters.formatBytes(snapshot.storage.totalBytes))
                        MetricKeyValue("Available", Formatters.formatBytes(snapshot.storage.availableBytes))
                        MetricKeyValue("Usage", Formatters.formatPercent(snapshot.storage.usagePercent))
                    }
                }
            }

            // Battery & Thermal Card
            item(key = "battery_thermal_card") {
                val bt = snapshot.batteryThermal
                val thermalColor = when (bt.thermalCondition) {
                    ThermalCondition.NOMINAL, ThermalCondition.UNKNOWN -> NuvoraColors.HealthyGreen
                    ThermalCondition.LIGHT, ThermalCondition.MODERATE -> NuvoraColors.CautionAmber
                    else -> NuvoraColors.CriticalCoral
                }

                NuvoraCard(onClick = onNavigateToBattery) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = NuvoraIcons.Battery,
                                contentDescription = null,
                                tint = NuvoraColors.HealthyGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Battery & Thermal",
                                style = MaterialTheme.typography.titleSmall,
                                color = NuvoraColors.TextPrimary
                            )
                        }
                        StatusPill(text = bt.thermalCondition.label, color = thermalColor)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricKeyValue("Battery Level", "${bt.levelPercent}% (${bt.chargingState.label})")
                        MetricKeyValue("Temperature", Formatters.formatTemperature(bt.temperatureCelsius))
                        MetricKeyValue("Thermal State", bt.thermalCondition.label)
                    }
                }
            }

            // Quick Diagnostic Tools Grid
            item(key = "quick_tools") {
                SectionHeader(title = "Optimization Modules")
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickModuleTile(
                        title = "Health Analyzer",
                        subtitle = "Component scores",
                        icon = NuvoraIcons.Analyzer,
                        onClick = onNavigateToAnalyzer,
                        modifier = Modifier.weight(1f)
                    )
                    QuickModuleTile(
                        title = "Gaming Mode",
                        subtitle = state.activeProfile.shortTag,
                        icon = NuvoraIcons.Gaming,
                        onClick = onNavigateToGaming,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickModuleTile(
                        title = "App Manager",
                        subtitle = "Sizes & usage",
                        icon = NuvoraIcons.Apps,
                        onClick = onNavigateToApps,
                        modifier = Modifier.weight(1f)
                    )
                    QuickModuleTile(
                        title = "Storage Cleaner",
                        subtitle = "SAF safe cleanup",
                        icon = NuvoraIcons.Folder,
                        onClick = onNavigateToStorage,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Recommendations Section
            item(key = "recommendations_header") {
                SectionHeader(
                    title = "Intelligent Recommendations (${snapshot.healthReport.recommendations.size})",
                    actionLabel = "Full Analysis",
                    onAction = onNavigateToAnalyzer
                )
            }

            items(
                items = snapshot.healthReport.recommendations,
                key = { it.id }
            ) { rec ->
                val (label, callback) = when (rec.actionType) {
                    RecommendationActionType.OPEN_RAM_MONITOR -> "Inspect RAM" to onNavigateToRam
                    RecommendationActionType.OPEN_STORAGE_CLEANER -> "Open Storage Cleaner" to onNavigateToStorage
                    RecommendationActionType.OPEN_BATTERY_MONITOR -> "Inspect Thermals" to onNavigateToBattery
                    RecommendationActionType.OPEN_APP_MANAGER -> "Review Apps" to onNavigateToApps
                    RecommendationActionType.OPEN_GAMING_MODE -> "Gaming Checklist" to onNavigateToGaming
                    RecommendationActionType.OPEN_SYSTEM_BATTERY_SAVER -> "Battery Saver Settings" to onOpenSystemBatterySaver
                    null -> null to null
                }
                RecommendationCard(
                    recommendation = rec,
                    actionLabel = label,
                    onActionClick = callback
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun MetricKeyValue(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NuvoraColors.TextMuted
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = NuvoraColors.TextPrimary
        )
    }
}

@Composable
private fun QuickModuleTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NuvoraCard(modifier = modifier, onClick = onClick) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = NuvoraColors.CyanAccent,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = NuvoraColors.TextPrimary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = NuvoraColors.TextSecondary
        )
    }
}

private fun buildProcessorLine(processor: String, cores: Int, maxFreqMhz: Int?): String {
    val freqPart = if (maxFreqMhz != null && maxFreqMhz > 0) {
        String.format(java.util.Locale.US, " • %.2f GHz max", maxFreqMhz / 1000.0)
    } else {
        ""
    }
    return "$processor • ${cores}-core$freqPart"
}
