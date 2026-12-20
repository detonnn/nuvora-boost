package com.nuvora.boost.feature.analyzer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.HistoryEventType
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.SafeOptimizationResult
import com.nuvora.boost.domain.model.SystemSnapshot
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.HistoryRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AnalyzerUiState(
    val isLoading: Boolean = true,
    val isRunningScan: Boolean = false,
    val isRunningOptimize: Boolean = false,
    val snapshot: SystemSnapshot? = null,
    val activeProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val lastOptimizationResult: SafeOptimizationResult? = null,
    val statusMessage: String? = null
)

class AnalyzerViewModel(
    private val monitorRepository: DeviceMonitorRepository,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyzerUiState())
    val uiState: StateFlow<AnalyzerUiState> = _uiState.asStateFlow()

    init {
        runAnalysis(recordToHistory = false)
    }

    fun runAnalysis(recordToHistory: Boolean = true) {
        if (_uiState.value.isRunningScan) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningScan = true, statusMessage = null) }
            try {
                val settings = settingsRepository.getSettings()
                val snap = monitorRepository.captureSystemSnapshot(settings.activeProfile)
                if (recordToHistory) {
                    val ts = snap.healthReport.analyzedAtMillis
                    settingsRepository.recordLastScanTimestamp(ts)
                    historyRepository.addRecord(
                        HistoryRecord(
                            timestampMillis = ts,
                            eventType = HistoryEventType.DEVICE_SCAN,
                            healthScore = snap.healthReport.overallScore,
                            availableRamBytes = snap.ram.availableBytes,
                            availableStorageBytes = snap.storage.availableBytes,
                            storageDeltaBytes = 0L,
                            batteryTempCelsius = snap.batteryThermal.temperatureCelsius,
                            summary = "Health Analyzer breakdown: RAM ${snap.healthReport.components.ramAvailabilityScore}, Storage ${snap.healthReport.components.storageHeadroomScore}, Thermal ${snap.healthReport.components.thermalStatusScore}, Workload ${snap.healthReport.components.backgroundWorkloadScore}.",
                            recommendationsSnapshot = snap.healthReport.recommendations.map { it.title }
                        )
                    )
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRunningScan = false,
                        snapshot = snap,
                        activeProfile = settings.activeProfile,
                        statusMessage = if (recordToHistory) {
                            "Diagnostic analysis recorded (${snap.healthReport.overallScore}/100)."
                        } else {
                            null
                        }
                    )
                }
            } finally {
                _uiState.update { it.copy(isRunningScan = false, isLoading = false) }
            }
        }
    }

    fun executeSafeOptimization() {
        if (_uiState.value.isRunningOptimize) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningOptimize = true, statusMessage = null) }
            try {
                val settings = settingsRepository.getSettings()
                val optResult = monitorRepository.runSafeOptimization(settings.activeProfile)
                val snapAfter = monitorRepository.captureSystemSnapshot(settings.activeProfile)
                settingsRepository.recordLastOptimizeTimestamp(optResult.timestampMillis)
                settingsRepository.recordLastScanTimestamp(optResult.timestampMillis)

                val deltaStorage = (optResult.availableStorageAfterBytes - optResult.availableStorageBeforeBytes)
                    .coerceAtLeast(optResult.ownCacheTrimmedBytes)

                historyRepository.addRecord(
                    HistoryRecord(
                        timestampMillis = optResult.timestampMillis,
                        eventType = HistoryEventType.SAFE_OPTIMIZE,
                        healthScore = optResult.reportAfter.overallScore,
                        availableRamBytes = optResult.availableRamAfterBytes,
                        availableStorageBytes = optResult.availableStorageAfterBytes,
                        storageDeltaBytes = deltaStorage,
                        batteryTempCelsius = snapAfter.batteryThermal.temperatureCelsius,
                        summary = "Safe optimization trimmed ${Formatters.formatBytes(optResult.ownCacheTrimmedBytes)} internal cache and refreshed diagnostic triage.",
                        recommendationsSnapshot = optResult.prioritizedActions.map { it.title }
                    )
                )

                _uiState.update {
                    it.copy(
                        isRunningOptimize = false,
                        snapshot = snapAfter,
                        lastOptimizationResult = optResult,
                        statusMessage = "Safe optimization complete: trimmed ${Formatters.formatBytes(optResult.ownCacheTrimmedBytes)} app cache, zero forced app kills."
                    )
                }
            } finally {
                _uiState.update { it.copy(isRunningOptimize = false) }
            }
        }
    }

    class Factory(
        private val monitorRepository: DeviceMonitorRepository,
        private val settingsRepository: SettingsRepository,
        private val historyRepository: HistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AnalyzerViewModel(monitorRepository, settingsRepository, historyRepository) as T
        }
    }
}
