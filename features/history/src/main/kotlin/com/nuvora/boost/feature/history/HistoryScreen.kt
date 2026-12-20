package com.nuvora.boost.feature.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvora.boost.core.ui.components.NuvoraCard
import com.nuvora.boost.core.ui.components.NuvoraTopBar
import com.nuvora.boost.core.ui.components.StatusPill
import com.nuvora.boost.core.ui.components.scoreColor
import com.nuvora.boost.core.ui.icons.NuvoraIcons
import com.nuvora.boost.core.ui.theme.NuvoraColors
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.HistoryRecord

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (state.showClearConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::cancelClearAll,
            containerColor = NuvoraColors.SurfaceNavy,
            titleContentColor = NuvoraColors.TextPrimary,
            textContentColor = NuvoraColors.TextSecondary,
            title = { Text("Delete All Diagnostic History?") },
            text = {
                Text("This permanently deletes all local scan logs, cleanup records, and recommendation snapshots stored on this device.")
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmClearAll) {
                    Text("Delete All", color = NuvoraColors.CriticalCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelClearAll) {
                    Text("Cancel", color = NuvoraColors.TextSecondary)
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        NuvoraTopBar(
            title = "Diagnostic & Cleanup History",
            subtitle = "100% stored locally via Room SQLite",
            onBack = onBack,
            trailing = {
                if (state.records.isNotEmpty()) {
                    IconButton(onClick = viewModel::requestClearAll) {
                        Icon(
                            imageVector = NuvoraIcons.Delete,
                            contentDescription = "Clear History",
                            tint = NuvoraColors.CriticalCoral
                        )
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "history_summary") {
                NuvoraCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Cumulative Reclaimed Storage",
                                style = MaterialTheme.typography.labelMedium,
                                color = NuvoraColors.TextSecondary
                            )
                            Text(
                                text = Formatters.formatBytes(state.totalReclaimedBytes),
                                style = MaterialTheme.typography.titleLarge,
                                color = NuvoraColors.HealthyGreen
                            )
                        }
                        StatusPill(
                            text = "${state.records.size} Entries",
                            color = NuvoraColors.CyanAccent
                        )
                    }
                }
            }

            item(key = "filter_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HistoryFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = state.activeFilter == filter,
                            onClick = { viewModel.setFilter(filter) },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NuvoraColors.CyanMuted,
                                selectedLabelColor = NuvoraColors.CyanAccent
                            )
                        )
                    }
                }
            }

            if (state.records.isEmpty()) {
                item(key = "empty_history") {
                    NuvoraCard {
                        Text(
                            text = "No diagnostic or cleanup records found yet. Run 'Scan Device' on the Dashboard or perform a confirmed storage cleanup to log local history.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NuvoraColors.TextSecondary
                        )
                    }
                }
            } else {
                items(
                    items = state.records,
                    key = { rec -> "${rec.id}_${rec.timestampMillis}" }
                ) { record ->
                    HistoryRecordCard(
                        record = record,
                        onDelete = { viewModel.deleteRecord(record.id) }
                    )
                }
            }

            item(key = "spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun HistoryRecordCard(
    record: HistoryRecord,
    onDelete: () -> Unit
) {
    NuvoraCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                text = record.eventType.label,
                color = NuvoraColors.CyanAccent
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(
                    text = "Score ${record.healthScore}",
                    color = scoreColor(record.healthScore)
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = NuvoraIcons.Delete,
                        contentDescription = "Delete record",
                        tint = NuvoraColors.TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Text(
            text = Formatters.formatTimestamp(record.timestampMillis),
            style = MaterialTheme.typography.labelSmall,
            color = NuvoraColors.TextMuted
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = record.summary,
            style = MaterialTheme.typography.bodySmall,
            color = NuvoraColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            HistoryMetric("Free RAM", Formatters.formatBytes(record.availableRamBytes))
            HistoryMetric("Free Storage", Formatters.formatBytes(record.availableStorageBytes))
            HistoryMetric(
                label = "Storage Delta",
                value = Formatters.formatSignedBytes(record.storageDeltaBytes)
            )
            HistoryMetric("Temp", Formatters.formatTemperature(record.batteryTempCelsius))
        }

        if (record.recommendationsSnapshot.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Recommendations logged: " + record.recommendationsSnapshot.take(3).joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = NuvoraColors.TextSecondary
            )
        }
    }
}

@Composable
private fun HistoryMetric(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = NuvoraColors.TextMuted)
        Text(text = value, style = MaterialTheme.typography.labelMedium, color = NuvoraColors.TextPrimary)
    }
}
