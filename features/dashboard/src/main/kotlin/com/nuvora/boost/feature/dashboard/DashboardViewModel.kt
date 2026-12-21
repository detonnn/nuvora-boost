package com.nuvora.boost.feature.dashboard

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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val isLoading: Boolean = true,
    val isScanning: Boolean = false,
    val isOptimizing: Boolean = false,
    val snapshot: SystemSnapshot? = null,
    val activeProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val lastScanTimestampMillis: Long? = null,
    val lastOptimizationResult: SafeOptimizationResult? = null,
    val statusBannerMessage: String? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val monitorRepository: DeviceMonitorRepository,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository
) : ViewModel() {

    private val isScanningFlow = MutableStateFlow(false)
    private val isOptimizingFlow = MutableStateFlow(false)
    private val lastOptResultFlow = MutableStateFlow<SafeOptimizationResult?>(null)
    private val bannerMessageFlow = MutableStateFlow<String?>(null)
    private val manualOverrideSnapshot = MutableStateFlow<SystemSnapshot?>(null)

    private val retryTrigger = MutableStateFlow(0)

    // Event-driven (battery/thermal/memory-pressure) with a throttle; errors become a Result, not a crash.
    private val liveSnapshotFlow: Flow<Result<SystemSnapshot>> = combine(
        settingsRepository.settingsFlow.map { it.activeProfile }.distinctUntilChanged(),
        retryTrigger
    ) { profile, _ -> profile }.flatMapLatest { profile ->
        monitorRepository.observeLiveSystemSnapshot(
            intervalMillis = profile.monitoringIntervalMillis,
            profile = profile
        )
            .map { Result.success(it) }
            .catch { emit(Result.failure(it)) }
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        liveSnapshotFlow,
        manualOverrideSnapshot,
        settingsRepository.settingsFlow,
        combine(isScanningFlow, isOptimizingFlow, lastOptResultFlow, bannerMessageFlow) { s, o, r, b ->
            ActionState(s, o, r, b)
        }
    ) { live, manual, settings, action ->
        val liveSnap = live.getOrNull()
        val effectiveSnapshot = when {
            liveSnap == null -> manual
            manual != null && manual.healthReport.analyzedAtMillis > liveSnap.healthReport.analyzedAtMillis -> manual
            else -> liveSnap
        }
        val error = if (effectiveSnapshot == null) {
            live.exceptionOrNull()?.message ?: "Unable to read system telemetry on this device."
        } else {
            null
        }
        DashboardUiState(
            isLoading = false,
            isScanning = action.isScanning,
            isOptimizing = action.isOptimizing,
            snapshot = effectiveSnapshot,
            activeProfile = settings.activeProfile,
            lastScanTimestampMillis = settings.lastScanTimestampMillis,
            lastOptimizationResult = action.lastResult,
            statusBannerMessage = action.banner,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState(isLoading = true)
    )

    fun scanDevice() {
        if (isScanningFlow.value) return
        viewModelScope.launch {
            isScanningFlow.value = true
            try {
                val settings = settingsRepository.getSettings()
                val fresh = monitorRepository.captureSystemSnapshot(settings.activeProfile)
                val now = fresh.healthReport.analyzedAtMillis
                manualOverrideSnapshot.value = fresh
                settingsRepository.recordLastScanTimestamp(now)

                historyRepository.addRecord(
                    HistoryRecord(
                        timestampMillis = now,
                        eventType = HistoryEventType.DEVICE_SCAN,
                        healthScore = fresh.healthReport.overallScore,
                        availableRamBytes = fresh.ram.availableBytes,
                        availableStorageBytes = fresh.storage.availableBytes,
                        storageDeltaBytes = 0L,
                        batteryTempCelsius = fresh.batteryThermal.temperatureCelsius,
                        summary = "Full diagnostic scan completed (${fresh.healthReport.gradeLabel}, ${fresh.healthReport.overallScore}/100).",
                        recommendationsSnapshot = fresh.healthReport.recommendations.map { it.title }
                    )
                )
                bannerMessageFlow.value =
                    "Diagnostic scan complete: Score ${fresh.healthReport.overallScore}/100 (${fresh.healthReport.gradeLabel})."
            } finally {
                isScanningFlow.value = false
            }
        }
    }

    fun runSafeOptimize() {
        if (isOptimizingFlow.value) return
        viewModelScope.launch {
            isOptimizingFlow.value = true
            try {
                val settings = settingsRepository.getSettings()
                val result = monitorRepository.runSafeOptimization(settings.activeProfile)
                val refreshed = monitorRepository.captureSystemSnapshot(settings.activeProfile)
                manualOverrideSnapshot.value = refreshed
                lastOptResultFlow.value = result
                settingsRepository.recordLastOptimizeTimestamp(result.timestampMillis)
                settingsRepository.recordLastScanTimestamp(result.timestampMillis)

                val storageDelta =
                    (result.availableStorageAfterBytes - result.availableStorageBeforeBytes)
                        .coerceAtLeast(result.ownCacheTrimmedBytes)

                val trimmedText = if (result.ownCacheTrimmedBytes > 0L) {
                    "Trimmed ${Formatters.formatBytes(result.ownCacheTrimmedBytes)} internal temporary cache"
                } else {
                    "Verified zero internal cache bloat"
                }

                historyRepository.addRecord(
                    HistoryRecord(
                        timestampMillis = result.timestampMillis,
                        eventType = HistoryEventType.SAFE_OPTIMIZE,
                        healthScore = result.reportAfter.overallScore,
                        availableRamBytes = result.availableRamAfterBytes,
                        availableStorageBytes = result.availableStorageAfterBytes,
                        storageDeltaBytes = storageDelta,
                        batteryTempCelsius = refreshed.batteryThermal.temperatureCelsius,
                        summary = "$trimmedText; refreshed ${result.prioritizedActions.size} actionable recommendations.",
                        recommendationsSnapshot = result.prioritizedActions.map { it.title }
                    )
                )

                bannerMessageFlow.value =
                    "$trimmedText. Review ${result.prioritizedActions.size} safe recommendations below."
            } finally {
                isOptimizingFlow.value = false
            }
        }
    }

    fun retry() {
        retryTrigger.value = retryTrigger.value + 1
    }

    fun selectProfile(profile: PerformanceProfile) {
        viewModelScope.launch {
            settingsRepository.setActiveProfile(profile)
            val refreshed = monitorRepository.captureSystemSnapshot(profile)
            manualOverrideSnapshot.value = refreshed
            bannerMessageFlow.value = "Switched to ${profile.displayName} profile."
        }
    }

    fun dismissBanner() {
        bannerMessageFlow.value = null
    }

    private data class ActionState(
        val isScanning: Boolean,
        val isOptimizing: Boolean,
        val lastResult: SafeOptimizationResult?,
        val banner: String?
    )

    class Factory(
        private val monitorRepository: DeviceMonitorRepository,
        private val settingsRepository: SettingsRepository,
        private val historyRepository: HistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(monitorRepository, settingsRepository, historyRepository) as T
        }
    }
}
