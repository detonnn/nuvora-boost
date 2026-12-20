package com.nuvora.boost.feature.ram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.MetricProgressBar
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.SparklineChart
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraColors
import com.nuvora.boost.core.util.Formatters

@Composable
fun RamScreen(
    viewModel: RamViewModel,
    onBack: () -> Unit,
    onNavigateToApps: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        NuvoraTopBar(
            title = "RAM Intelligence",
            subtitle = "ActivityManager.MemoryInfo • Live while open",
            onBack = onBack,
            trailing = {
                TextButton(onClick = viewModel::refreshNow) {
                    Text("Sample", color = NuvoraColors.CyanAccent)
                }
            }
        )

        val ram = state.current
        if (state.isLoading || ram == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NuvoraColors.CyanAccent)
            }
            return@Column
        }

        val statusColor = when {
            ram.isLowMemory -> NuvoraColors.CriticalCoral
            ram.usagePercent >= state.activeProfile.ramWarningPercent -> NuvoraColors.CautionAmber
            else -> NuvoraColors.HealthyGreen
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "live_toggle") {
                NuvoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live sampling",
                                style = MaterialTheme.typography.titleSmall,
                                color = NuvoraColors.TextPrimary
                            )
                            Text(
                                text = "Off by default: one sample when this screen opens. Turn on to sample every ${state.activeProfile.monitoringIntervalMillis / 1000f}s while this screen is visible.",
                                style = MaterialTheme.typography.labelSmall,
                                color = NuvoraColors.TextMuted
                            )
                        }
                        Switch(
                            checked = state.liveSamplingEnabled,
                            onCheckedChange = viewModel::setLiveSampling,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NuvoraColors.CyanAccent,
                                checkedTrackColor = NuvoraColors.CyanMuted
                            )
                        )
                    }
                }
            }

            item(key = "ram_overview") {
                NuvoraCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Physical Memory Usage",
                                style = MaterialTheme.typography.titleMedium,
                                color = NuvoraColors.TextPrimary
                            )
                            Text(
                                text = "${Formatters.formatBytes(ram.usedBytes)} of ${Formatters.formatBytes(ram.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NuvoraColors.TextSecondary
                            )
                        }
                        StatusPill(
                            text = Formatters.formatPercent(ram.usagePercent),
                            color = statusColor
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    MetricProgressBar(
                        progressPercent = ram.usagePercent,
                        color = statusColor
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        RamStatItem("Total Physical", Formatters.formatBytes(ram.totalBytes))
                        RamStatItem("Available", Formatters.formatBytes(ram.availableBytes))
                        RamStatItem("Used", Formatters.formatBytes(ram.usedBytes))
                    }
                }
            }

            item(key = "low_memory_condition") {
                val headroomAboveThreshold = (ram.availableBytes - ram.thresholdBytes).coerceAtLeast(0L)
                NuvoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Kernel Low-Memory Condition",
                            style = MaterialTheme.typography.titleSmall,
                            color = NuvoraColors.TextPrimary
                        )
                        StatusPill(
                            text = if (ram.isLowMemory) "LOW MEMORY ACTIVE" else "Normal Headroom",
                            color = if (ram.isLowMemory) NuvoraColors.CriticalCoral else NuvoraColors.HealthyGreen
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        RamStatItem("LMK Threshold", Formatters.formatBytes(ram.thresholdBytes))
                        RamStatItem("Safe Buffer", Formatters.formatBytes(headroomAboveThreshold))
                        RamStatItem("Low-Mem Flag", if (ram.isLowMemory) "True" else "False")
                    }
                }
            }

            item(key = "ram_history_graph") {
                NuvoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Active Session Memory History",
                                style = MaterialTheme.typography.titleSmall,
                                color = NuvoraColors.TextPrimary
                            )
                            Text(
                                text = if (state.liveSamplingEnabled) "${state.usageHistoryPercent.size} samples (every ${state.activeProfile.monitoringIntervalMillis / 1000f}s, stops when this screen closes)" else "${state.usageHistoryPercent.size} on-demand samples (live sampling off)",
                                style = MaterialTheme.typography.labelSmall,
                                color = NuvoraColors.TextMuted
                            )
                        }
                        Text(
                            text = "Peak ${Formatters.formatPercent(state.peakUsagePercent)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NuvoraColors.CyanAccent
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SparklineChart(
                        points = state.usageHistoryPercent,
                        minY = 0f,
                        maxY = 100f,
                        lineColor = statusColor
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Session minimum available RAM: ${Formatters.formatBytes(state.minAvailableBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NuvoraColors.TextSecondary
                    )
                }
            }

            item(key = "ram_transparency_guidance") {
                NuvoraCard {
                    Text(
                        text = "How Android 10+ Manages 4 GB RAM",
                        style = MaterialTheme.typography.titleSmall,
                        color = NuvoraColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Android intentionally keeps recently opened apps cached in unused RAM for faster switching. Force-killing background processes in a loop wastes battery and CPU cycles when services immediately respawn. Also, Android restricts third-party apps from inspecting individual per-process memory RSS for privacy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvoraColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Practical step: If your Safe Buffer drops near 0 MB, uninstall or disable unused heavy apps in App Manager rather than running fake RAM boosters.",
                        style = MaterialTheme.typography.labelSmall,
                        color = NuvoraColors.CyanAccent
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onNavigateToApps,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NuvoraColors.CyanAccent)
                    ) {
                        Icon(
                            imageVector = NuvoraIcons.Apps,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Review Installed Apps")
                    }
                }
            }

            item(key = "spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun RamStatItem(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = NuvoraColors.TextMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = NuvoraColors.TextPrimary)
    }
}
