package com.nuvora.boost.feature.gaming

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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.AsyncAppIcon
import com.nuvora.boost.core.ui.components.NuvoraAnimatedSection
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.SectionHeader
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.PerformanceProfile

@Composable
fun GamingScreen(
    viewModel: GamingViewModel,
    onBack: () -> Unit,
    onOpenDoNotDisturbSettings: () -> Unit,
    onLaunchPackage: (String) -> Unit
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
            title = "Gaming & Profiles",
            subtitle = "Safe pre-session readiness • No fake overclocking",
            onBack = onBack,
            trailing = {
                TextButton(onClick = viewModel::refreshState) {
                    Text("Recheck", color = accentText, fontWeight = FontWeight.SemiBold)
                }
            }
        )

        if (state.isLoading && state.snapshot == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primaryAccent)
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "profiles_header") {
                NuvoraAnimatedSection(visible = true, delayMillis = 30) {
                    SectionHeader(title = "Select Performance Profile")
                }
            }

            items(items = PerformanceProfile.entries, key = { it.name }) { profile ->
                val selected = state.activeProfile == profile
                NuvoraCard(
                    highlighted = selected,
                    onClick = { viewModel.selectProfile(profile) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { viewModel.selectProfile(profile) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = colors.primaryAccent,
                                unselectedColor = colors.secondaryText
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = profile.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.primaryText
                                )
                                StatusPill(
                                    text = profile.shortTag,
                                    color = if (selected) colors.primaryAccent else colors.mutedText
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = profile.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryText
                            )
                        }
                    }
                }
            }

            item(key = "gaming_prep_card") {
                NuvoraCard(highlighted = state.activeProfile == PerformanceProfile.GAMING) {
                    Text(
                        text = "Pre-Game Readiness Check",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.primaryText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Nuvora Boost never attempts privileged CPU/GPU clock overrides or thermal protection bypasses. Verify physical memory, thermal headroom, and Do Not Disturb before launching your game — then close Nuvora Boost so resources stay with your game.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = viewModel::activateGamingPrep,
                            enabled = !state.isPreparing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryAccent,
                                contentColor = colors.onPrimary
                            )
                        ) {
                            Icon(NuvoraIcons.Gaming, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isPreparing) "Preparing..." else "Apply Gaming",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenDoNotDisturbSettings,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.divider),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primaryText)
                        ) {
                            Text("DND Settings")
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

            items(items = state.readinessChecks, key = { it.label }) { check ->
                NuvoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = check.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primaryText,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            text = if (check.passed) "Ready" else "Review",
                            color = if (check.passed) colors.success else colors.warning
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = check.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText
                    )
                }
            }

            if (state.launchableUserApps.isNotEmpty()) {
                item(key = "quick_launch_header") {
                    SectionHeader(title = "Quick Launch Apps & Games")
                }

                items(items = state.launchableUserApps, key = { it.packageName }) { app ->
                    NuvoraCard(onClick = { onLaunchPackage(app.packageName) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncAppIcon(packageName = app.packageName, contentDescription = app.appName, size = 40.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.formatBytes(app.totalAuthorizedSizeBytes ?: app.apkSizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.secondaryText
                                )
                            }
                            Text(
                                text = "Launch",
                                style = MaterialTheme.typography.labelMedium,
                                color = accentText,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            item(key = "spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
