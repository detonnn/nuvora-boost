package com.nuvora.boost.feature.ram

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.MetricProgressBar
import com.nuvora.boost.core.ui.components.NuvoraAnimatedSection
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.SparklineChart
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import com.nuvora.boost.core.util.Formatters

@Composable
fun RamScreen(
    viewModel: RamViewModel,
    onBack: () -> Unit,
    onNavigateToApps: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NuvoraTheme.colors
    val accentText = if (colors.isDark) colors.primaryAccent else colors.success

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        NuvoraTopBar(
            title = "RAM Monitor",
            subtitle = "ActivityManager.MemoryInfo • Live while open",
            onBack = onBack,
            trailing = {
                TextButton(onClick = viewModel::refreshNow) {
                    Text("Sample", color = accentText, fontWeight = FontWeight.SemiBold)
                }
            }
        )

        val ram = state.current
        if (state.isLoading || ram == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primaryAccent)
            }
            return@Column
        }

        val statusColor = when {
            ram.isLowMemory -> colors.danger
            ram.usagePercent >= state.activeProfile.ramWarningPercent -> colors.warning
            else -> colors.success
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "live_toggle") {
                NuvoraAnimatedSection(visible = true, delayMillis = 30) {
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
                                color = colors.primaryText
                            )
                            Text(
                                text = "Off by default: one sample when this screen opens. Turn on to sample every ${state.activeProfile.monitoringIntervalMillis / 1000f}s while visible.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.secondaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = state.liveSamplingEnabled,
                            onCheckedChange = viewModel::setLiveSampling,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.surface,
                                checkedTrackColor = colors.primaryAccent,
                                uncheckedThumbColor = colors.secondaryText,
                                uncheckedTrackColor = colors.trackBackground
                            )
                        )
                    }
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
                                color = colors.primaryText
                            )
                            Text(
                                text = "${Formatters.formatBytes(ram.usedBytes)} of ${Formatters.formatBytes(ram.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryText
                            )
                        }
                        StatusPill(
                            text = Formatters.formatPercent(ram.usagePercent),
                            color = statusColor
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    MetricProgressBar(
                        progressPercent = ram.usagePercent,
                        color = statusColor
                    )
                    Spacer(modifier = Modifier.height(14.dp))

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
                            color = colors.primaryText
                        )
                        StatusPill(
                            text = if (ram.isLowMemory) "Low Memory" else "Normal",
                            color = if (ram.isLowMemory) colors.danger else colors.success
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active Session Memory History",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.primaryText
                            )
                            Text(
                                text = if (state.liveSamplingEnabled) "${state.usageHistoryPercent.size} samples (every ${state.activeProfile.monitoringIntervalMillis / 1000f}s)" else "${state.usageHistoryPercent.size} on-demand samples (live sampling off)",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.secondaryText
                            )
                        }
                        Text(
                            text = "Peak ${Formatters.formatPercent(state.peakUsagePercent)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = accentText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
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
                        color = colors.secondaryText
                    )
                }
            }

            item(key = "ram_transparency_guidance") {
                NuvoraCard {
                    Text(
                        text = "How Android 10+ Manages 4 GB RAM",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primaryText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Android intentionally keeps recently opened apps cached in unused RAM for faster switching. Force-killing background processes in a loop wastes battery and CPU cycles when services immediately respawn. Also, Android restricts third-party apps from inspecting individual per-process memory RSS for privacy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Practical step: If your Safe Buffer drops near 0 MB, uninstall or disable unused heavy apps in App Manager rather than running fake RAM boosters.",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onNavigateToApps,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.divider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primaryText)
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
    val colors = NuvoraTheme.colors
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
    }
}
