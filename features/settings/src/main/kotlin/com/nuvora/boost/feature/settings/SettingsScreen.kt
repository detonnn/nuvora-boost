package com.nuvora.boost.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.SectionHeader
import com.nuvora.boost.core.ui.theme.NuvoraColors
import com.nuvora.boost.domain.model.PerformanceProfile

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings

    Column(modifier = Modifier.fillMaxSize()) {
        NuvoraTopBar(
            title = "Settings & Privacy",
            subtitle = "DataStore local preferences • Zero network access",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.statusNote?.let { note ->
                item(key = "status_note") {
                    NuvoraCard(highlighted = true) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = NuvoraColors.HealthyGreen
                        )
                    }
                }
            }

            item(key = "profile_pref") {
                NuvoraCard {
                    Text(
                        text = "Active Monitoring Profile",
                        style = MaterialTheme.typography.titleSmall,
                        color = NuvoraColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PerformanceProfile.entries.forEach { profile ->
                            FilterChip(
                                selected = settings.activeProfile == profile,
                                onClick = { viewModel.setActiveProfile(profile) },
                                label = { Text(profile.displayName.removeSuffix(" Mode")) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NuvoraColors.CyanMuted,
                                    selectedLabelColor = NuvoraColors.CyanAccent
                                )
                            )
                        }
                    }
                }
            }

            item(key = "large_file_threshold") {
                NuvoraCard {
                    Text(
                        text = "Large-File Detection Threshold",
                        style = MaterialTheme.typography.titleSmall,
                        color = NuvoraColors.TextPrimary
                    )
                    Text(
                        text = "Files at or above this size are flagged in Smart Storage Cleaner.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvoraColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(25, 50, 100, 250).forEach { mb ->
                            FilterChip(
                                selected = settings.largeFileThresholdMb == mb,
                                onClick = { viewModel.setLargeFileThresholdMb(mb) },
                                label = { Text("$mb MB") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NuvoraColors.CyanMuted,
                                    selectedLabelColor = NuvoraColors.CyanAccent
                                )
                            )
                        }
                    }
                }
            }

            item(key = "thermal_threshold") {
                NuvoraCard {
                    Text(
                        text = "Thermal Warning Threshold",
                        style = MaterialTheme.typography.titleSmall,
                        color = NuvoraColors.TextPrimary
                    )
                    Text(
                        text = "Triggers thermal alerts on Dashboard and Battery Monitor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvoraColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(38.0f, 40.0f, 42.0f, 44.0f).forEach { temp ->
                            FilterChip(
                                selected = kotlin.math.abs(settings.thermalAlertCelsius - temp) < 0.2f,
                                onClick = { viewModel.setThermalAlertCelsius(temp) },
                                label = { Text("${temp.toInt()}°C") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NuvoraColors.CyanMuted,
                                    selectedLabelColor = NuvoraColors.CyanAccent
                                )
                            )
                        }
                    }
                }
            }

            item(key = "app_manager_toggle") {
                NuvoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Show System Apps by Default",
                                style = MaterialTheme.typography.titleSmall,
                                color = NuvoraColors.TextPrimary
                            )
                            Text(
                                text = "Include pre-installed Android/OEM packages in App Manager.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NuvoraColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = settings.showSystemAppsByDefault,
                            onCheckedChange = viewModel::setShowSystemApps,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NuvoraColors.CyanAccent,
                                checkedTrackColor = NuvoraColors.CyanMuted
                            )
                        )
                    }
                }
            }

            item(key = "permissions_and_data") {
                SectionHeader(title = "Permissions & Local Data")
                Spacer(modifier = Modifier.height(4.dp))
                NuvoraCard {
                    OutlinedButton(
                        onClick = onOpenUsageAccessSettings,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NuvoraColors.CyanAccent)
                    ) {
                        Text("Manage Android Usage Access Permission")
                    }
                    if (settings.safTreeUriString != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = viewModel::clearSavedSafFolder,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NuvoraColors.CautionAmber)
                        ) {
                            Text("Forget Saved Storage Folder Access")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = viewModel::clearAllHistory,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NuvoraColors.CriticalCoral)
                    ) {
                        Text("Delete All Local History Records")
                    }
                }
            }

            item(key = "privacy_about") {
                NuvoraCard {
                    Text(
                        text = "Nuvora Boost v1.0.0 • Privacy & Engineering Guarantee",
                        style = MaterialTheme.typography.titleSmall,
                        color = NuvoraColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• Zero Internet permission declared in AndroidManifest.xml.\n" +
                            "• Zero background polling services, wake locks, ads, or analytics SDKs.\n" +
                            "• Designed for Android 10+ and tuned for Realme C15 (4 GB RAM / 64 GB / MediaTek Helio G35).\n" +
                            (state.hardwareInfo?.let { "• Running on: ${it.displayName} (API ${it.sdkInt}, ${it.processorInfo})" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvoraColors.TextSecondary
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
