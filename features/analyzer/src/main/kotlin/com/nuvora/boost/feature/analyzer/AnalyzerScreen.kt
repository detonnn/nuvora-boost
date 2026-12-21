package com.nuvora.boost.feature.analyzer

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.HealthScoreGauge
import com.nuvora.boost.core.ui.components.MetricProgressBar
import com.nuvora.boost.core.ui.components.NuvoraAnimatedSection
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.RecommendationCard
import com.nuvora.boost.core.ui.components.SectionHeader
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.components.scoreColor
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import com.nuvora.boost.domain.model.RecommendationActionType

@Composable
fun AnalyzerScreen(
    viewModel: AnalyzerViewModel,
    onBack: () -> Unit,
    onNavigateToRam: () -> Unit,
    onNavigateToStorage: () -> Unit,
    onNavigateToBattery: () -> Unit,
    onNavigateToApps: () -> Unit,
    onNavigateToGaming: () -> Unit,
    onOpenBatterySaverSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NuvoraTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        NuvoraTopBar(
            title = "Health Analyzer",
            subtitle = "Transparent 0–100 diagnostic breakdown",
            onBack = onBack
        )

        val snap = state.snapshot
        if (state.isLoading || snap == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primaryAccent)
            }
            return@Column
        }

        val report = snap.healthReport
        val comp = report.components

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "score_header") {
                NuvoraAnimatedSection(visible = true, delayMillis = 30) {
                    NuvoraCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HealthScoreGauge(
                            score = report.overallScore,
                            label = report.gradeLabel
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            StatusPill(
                                text = state.activeProfile.displayName,
                                color = scoreColor(report.overallScore)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Diagnostic Usability Index",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryText
                            )
                            Text(
                                text = "Weighted from live RAM (30%), storage (30%), thermal state (25%), and background margin (15%).",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Practical headroom indicator — not a hardware benchmark.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.mutedText
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.runAnalysis(recordToHistory = true) },
                            enabled = !state.isRunningScan && !state.isRunningOptimize,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.divider),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primaryText)
                        ) {
                            Icon(NuvoraIcons.Scan, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.isRunningScan) "Analyzing..." else "Re-Analyze")
                        }
                        Button(
                            onClick = viewModel::executeSafeOptimization,
                            enabled = !state.isRunningScan && !state.isRunningOptimize,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryAccent,
                                contentColor = colors.onPrimary
                            )
                        ) {
                            Icon(NuvoraIcons.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isRunningOptimize) "Running..." else "Safe Optimize",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    state.statusMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.success,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                }
            }

            item(key = "component_header") {
                SectionHeader(title = "Component Score Breakdown")
            }

            item(key = "comp_ram") {
                ComponentScoreCard(
                    title = "RAM Availability (30% weight)",
                    score = comp.ramAvailabilityScore,
                    explanation = comp.ramExplanation
                )
            }
            item(key = "comp_storage") {
                ComponentScoreCard(
                    title = "Storage Headroom (30% weight)",
                    score = comp.storageHeadroomScore,
                    explanation = comp.storageExplanation
                )
            }
            item(key = "comp_thermal") {
                ComponentScoreCard(
                    title = "Thermal Status (25% weight)",
                    score = comp.thermalStatusScore,
                    explanation = comp.thermalExplanation
                )
            }
            item(key = "comp_workload") {
                ComponentScoreCard(
                    title = "Background Workload Margin (15% weight)",
                    score = comp.backgroundWorkloadScore,
                    explanation = comp.workloadExplanation
                )
            }

            item(key = "rec_header") {
                SectionHeader(title = "Recommendations (${report.recommendations.size})")
            }

            items(items = report.recommendations, key = { it.id }) { rec ->
                val (label, action) = when (rec.actionType) {
                    RecommendationActionType.OPEN_RAM_MONITOR -> "Open RAM Monitor" to onNavigateToRam
                    RecommendationActionType.OPEN_STORAGE_CLEANER -> "Open Storage Cleaner" to onNavigateToStorage
                    RecommendationActionType.OPEN_BATTERY_MONITOR -> "Open Battery Monitor" to onNavigateToBattery
                    RecommendationActionType.OPEN_APP_MANAGER -> "Open App Manager" to onNavigateToApps
                    RecommendationActionType.OPEN_GAMING_MODE -> "Open Gaming Mode" to onNavigateToGaming
                    RecommendationActionType.OPEN_SYSTEM_BATTERY_SAVER -> "Open Battery Saver" to onOpenBatterySaverSettings
                    null -> null to null
                }
                RecommendationCard(
                    recommendation = rec,
                    actionLabel = label,
                    onActionClick = action
                )
            }

            item(key = "spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ComponentScoreCard(
    title: String,
    score: Int,
    explanation: String
) {
    val colors = NuvoraTheme.colors
    val color = scoreColor(score)
    NuvoraCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.primaryText
            )
            StatusPill(text = "$score / 100", color = color)
        }
        Spacer(modifier = Modifier.height(10.dp))
        MetricProgressBar(progressPercent = score.toFloat(), color = color)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = explanation,
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondaryText
        )
    }
}
