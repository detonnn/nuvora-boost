package com.nuvora.boost.feature.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.SectionHeader
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.ThemeMode

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val colors = NuvoraTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        NuvoraTopBar(
            title = "Settings & Privacy",
            subtitle = "Local preferences • Zero network access",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.statusNote?.let { note ->
                item(key = "status_note") {
                    NuvoraCard(highlighted = true, padding = 14.dp) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.success,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Theme selector: System / Light / Dark
            item(key = "appearance_theme") {
                NuvoraCard {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primaryText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Switch between Light, Dark, or match your device setting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.trackBackground)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            val icon = when (mode) {
                                ThemeMode.LIGHT -> NuvoraIcons.Sun
                                ThemeMode.DARK -> NuvoraIcons.Moon
                                ThemeMode.SYSTEM -> NuvoraIcons.Smartphone
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (selected) colors.primaryAccent else Color.Transparent)
                                    .clickable { viewModel.setThemeMode(mode) }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = mode.label,
                                    tint = if (selected) colors.onPrimary else colors.secondaryText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) colors.onPrimary else colors.secondaryText
                                )
                            }
                        }
                    }
                }
            }

            item(key = "profile_pref") {
                NuvoraCard {
                    Text(
                        text = "Active Monitoring Profile",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primaryText
                    )
                    Spacer(modifier = Modifier.height(8.dp))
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
                                    selectedContainerColor = colors.primaryContainer,
                                    selectedLabelColor = if (colors.isDark) colors.primaryAccent else colors.primaryText,
                                    labelColor = colors.secondaryText
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = settings.activeProfile == profile,
                                    borderColor = colors.divider,
                                    selectedBorderColor = colors.primaryAccent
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
                        color = colors.primaryText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Files at or above this size are flagged in Smart Storage Cleaner.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(25, 50, 100, 250).forEach { mb ->
                            val selected = settings.largeFileThresholdMb == mb
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setLargeFileThresholdMb(mb) },
                                label = { Text("$mb MB") },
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
                }
            }

            item(key = "thermal_threshold") {
                NuvoraCard {
                    Text(
                        text = "Thermal Warning Threshold",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primaryText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Triggers thermal alerts on Dashboard and Battery Monitor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(38.0f, 40.0f, 42.0f, 44.0f).forEach { temp ->
                            val selected = kotlin.math.abs(settings.thermalAlertCelsius - temp) < 0.2f
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setThermalAlertCelsius(temp) },
                                label = { Text("${temp.toInt()}°C") },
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
                                color = colors.primaryText
                            )
                            Text(
                                text = "Include pre-installed Android/OEM packages in App Manager.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = settings.showSystemAppsByDefault,
                            onCheckedChange = viewModel::setShowSystemApps,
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

            item(key = "permissions_and_data") {
                SectionHeader(title = "Permissions & Local Data")
                Spacer(modifier = Modifier.height(6.dp))
                NuvoraCard {
                    OutlinedButton(
                        onClick = onOpenUsageAccessSettings,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.divider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primaryText)
                    ) {
                        Text("Manage Android Usage Access Permission")
                    }
                    if (settings.safTreeUriString != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = viewModel::clearSavedSafFolder,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.warning)
                        ) {
                            Text("Forget Saved Storage Folder Access")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = viewModel::clearAllHistory,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.danger)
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
                        color = colors.primaryText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• Zero Internet permission declared in AndroidManifest.xml.\n" +
                            "• Zero background polling services, wake locks, ads, or analytics SDKs.\n" +
                            "• Designed for Android 10+ (API 29–35) with adaptive profiles across manufacturers, RAM tiers, and screen sizes.\n" +
                            (state.hardwareInfo?.let { "• Running on: ${it.displayName} (API ${it.sdkInt}, ${it.processorInfo})" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
