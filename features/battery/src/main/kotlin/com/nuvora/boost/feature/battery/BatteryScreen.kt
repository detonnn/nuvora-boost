package com.nuvora.boost.feature.battery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.nuvora.boost.core.ui.components.SectionHeader
import com.nuvora.boost.core.ui.components.SparklineChart
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.theme.NuvoraColors
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.ThermalCondition

@Composable
fun BatteryScreen(
    viewModel: BatteryViewModel,
    onBack: () -> Unit,
    onOpenBatterySaverSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        NuvoraTopBar(
            title = "Battery & Thermal",
            subtitle = "BatteryManager & PowerManager • On-demand only",
            onBack = onBack,
            trailing = {
                TextButton(onClick = viewModel::refreshNow) {
                    Text("Refresh", color = NuvoraColors.CyanAccent)
                }
            }
        )

        val bt = state.current
        if (state.isLoading || bt == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NuvoraColors.CyanAccent)
            }
            return@Column
        }

        val thermalColor = when {
            state.isThermalWarningActive -> NuvoraColors.CriticalCoral
            bt.thermalCondition == ThermalCondition.LIGHT -> NuvoraColors.CautionAmber
            else -> NuvoraColors.HealthyGreen
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.isThermalWarningActive) {
                item(key = "thermal_warning_banner") {
                    NuvoraCard(highlighted = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Thermal Warning Active",
                                style = MaterialTheme.typography.titleMedium,
                                color = NuvoraColors.CriticalCoral
                            )
                            StatusPill(
                                text = Formatters.formatTemperature(bt.temperatureCelsius),
                                color = NuvoraColors.CriticalCoral
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Device temperature exceeds your ${Formatters.formatTemperature(state.thermalAlertThresholdCelsius)} alert threshold or system thermal HAL reported '${bt.thermalCondition.label}'. Allow passive cooling to prevent CPU/GPU throttling and battery wear.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NuvoraColors.TextPrimary
                        )
                    }
                }
            }

            item(key = "battery_charge_card") {
                NuvoraCard(highlighted = !state.isThermalWarningActive) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Battery Charge & State",
                                style = MaterialTheme.typography.titleMedium,
                                color = NuvoraColors.TextPrimary
                            )
                            Text(
                                text = bt.chargingState.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = NuvoraColors.TextSecondary
                            )
                        }
                        StatusPill(
                            text = "${bt.levelPercent}%",
                            color = if (bt.levelPercent <= 20 && !bt.isCharging) {
                                NuvoraColors.CautionAmber
                            } else {
                                NuvoraColors.HealthyGreen
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    MetricProgressBar(
                        progressPercent = bt.levelPercent.toFloat(),
                        color = if (bt.levelPercent <= 20) NuvoraColors.CautionAmber else NuvoraColors.HealthyGreen
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        BatteryStat(
                            label = "Battery Health",
                            value = if (bt.batteryHealth == BatteryHealthStatus.UNKNOWN) {
                                "Not reported"
                            } else {
                                bt.batteryHealth.label
                            }
                        )
                        BatteryStat(
                            label = "Voltage",
                            value = bt.voltageMillivolts?.let { "${it} mV" } ?: "Not reported"
                        )
                        BatteryStat(
                            label = "Battery Saver",
                            value = if (bt.isPowerSaveMode) "Enabled" else "Off"
                        )
                    }
                }
            }

            item(key = "thermal_sensor_card") {
                NuvoraCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Thermal Condition",
                                style = MaterialTheme.typography.titleSmall,
                                color = NuvoraColors.TextPrimary
                            )
                            Text(
                                text = if (bt.isThermalApiSupported) {
                                    "PowerManager.currentThermalStatus supported"
                                } else {
                                    "Derived from BatteryManager temperature sensor"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = NuvoraColors.TextMuted
                            )
                        }
                        StatusPill(text = bt.thermalCondition.label, color = thermalColor)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        BatteryStat("Battery Temp", Formatters.formatTemperature(bt.temperatureCelsius))
                        BatteryStat("Warning Limit", Formatters.formatTemperature(state.thermalAlertThresholdCelsius))
                        BatteryStat("Thermal HAL", if (bt.isThermalApiSupported) "Active" else "Fallback")
                    }

                    if (state.temperatureHistoryCelsius.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Session Temperature Trend (20°C – 50°C scale)",
                            style = MaterialTheme.typography.labelSmall,
                            color = NuvoraColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        SparklineChart(
                            points = state.temperatureHistoryCelsius,
                            minY = 20f,
                            maxY = 50f,
                            lineColor = thermalColor
                        )
                    }
                }
            }

            item(key = "battery_recommendations_header") {
                SectionHeader(title = "Battery & Thermal Recommendations")
            }

            itemsIndexed(state.recommendations) { _, item ->
                NuvoraCard(highlighted = item.isWarning) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (item.isWarning) NuvoraColors.CriticalCoral else NuvoraColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvoraColors.TextSecondary
                    )
                }
            }

            item(key = "system_battery_button") {
                OutlinedButton(
                    onClick = onOpenBatterySaverSettings,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NuvoraColors.CyanAccent)
                ) {
                    Text("Open Android Battery Saver Settings")
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun BatteryStat(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = NuvoraColors.TextMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = NuvoraColors.TextPrimary)
    }
}
