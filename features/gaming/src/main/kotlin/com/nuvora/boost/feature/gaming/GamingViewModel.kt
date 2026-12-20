package com.nuvora.boost.feature.gaming

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.HistoryEventType
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.InstalledAppItem
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.SystemSnapshot
import com.nuvora.boost.domain.repository.AppManagerRepository
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.HistoryRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReadinessCheckItem(
    val label: String,
    val detail: String,
    val passed: Boolean
)

data class GamingUiState(
    val isLoading: Boolean = true,
    val isPreparing: Boolean = false,
    val activeProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val snapshot: SystemSnapshot? = null,
    val readinessChecks: List<ReadinessCheckItem> = emptyList(),
    val launchableUserApps: List<InstalledAppItem> = emptyList(),
    val statusMessage: String? = null
)

class GamingViewModel(
    private val monitorRepository: DeviceMonitorRepository,
    private val appManagerRepository: AppManagerRepository,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(GamingUiState())
    val uiState: StateFlow<GamingUiState> = _uiState.asStateFlow()

    init {
        refreshState()
    }

    fun refreshState() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val settings = settingsRepository.getSettings()
            val snap = monitorRepository.captureSystemSnapshot(settings.activeProfile)
            val apps = runCatching {
                appManagerRepository.getInstalledApps(includeSystemApps = false)
                    .sortedByDescending { it.totalAuthorizedSizeBytes ?: it.apkSizeBytes }
                    .take(15)
            }.getOrDefault(emptyList())

            _uiState.update {
                it.copy(
                    isLoading = false,
                    activeProfile = settings.activeProfile,
                    snapshot = snap,
                    readinessChecks = buildReadinessChecks(snap),
                    launchableUserApps = apps
                )
            }
        }
    }

    fun selectProfile(profile: PerformanceProfile) {
        viewModelScope.launch {
            settingsRepository.setActiveProfile(profile)
            val snap = monitorRepository.captureSystemSnapshot(profile)
            historyRepository.addRecord(
                HistoryRecord(
                    timestampMillis = System.currentTimeMillis(),
                    eventType = HistoryEventType.PROFILE_CHANGE,
                    healthScore = snap.healthReport.overallScore,
                    availableRamBytes = snap.ram.availableBytes,
                    availableStorageBytes = snap.storage.availableBytes,
                    storageDeltaBytes = 0L,
                    batteryTempCelsius = snap.batteryThermal.temperatureCelsius,
                    summary = "Switched Nuvora Boost profile to ${profile.displayName} (${profile.shortTag}).",
                    recommendationsSnapshot = snap.healthReport.recommendations.map { it.title }
                )
            )
            _uiState.update {
                it.copy(
                    activeProfile = profile,
                    snapshot = snap,
                    readinessChecks = buildReadinessChecks(snap),
                    statusMessage = "Active profile set to ${profile.displayName}."
                )
            }
        }
    }

    fun activateGamingPrep() {
        if (_uiState.value.isPreparing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPreparing = true, statusMessage = null) }
            try {
                settingsRepository.setActiveProfile(PerformanceProfile.GAMING)
                val opt = monitorRepository.runSafeOptimization(PerformanceProfile.GAMING)
                val snap = monitorRepository.captureSystemSnapshot(PerformanceProfile.GAMING)
                historyRepository.addRecord(
                    HistoryRecord(
                        timestampMillis = opt.timestampMillis,
                        eventType = HistoryEventType.PROFILE_CHANGE,
                        healthScore = snap.healthReport.overallScore,
                        availableRamBytes = snap.ram.availableBytes,
                        availableStorageBytes = snap.storage.availableBytes,
                        storageDeltaBytes = opt.ownCacheTrimmedBytes,
                        batteryTempCelsius = snap.batteryThermal.temperatureCelsius,
                        summary = "Gaming Mode prep completed: trimmed ${Formatters.formatBytes(opt.ownCacheTrimmedBytes)} internal cache and verified pre-session checks.",
                        recommendationsSnapshot = snap.healthReport.recommendations.map { it.title }
                    )
                )
                _uiState.update {
                    it.copy(
                        isPreparing = false,
                        activeProfile = PerformanceProfile.GAMING,
                        snapshot = snap,
                        readinessChecks = buildReadinessChecks(snap),
                        statusMessage = "Gaming Mode active. Internal cache trimmed; zero unauthorized CPU/GPU modifications."
                    )
                }
            } finally {
                _uiState.update { it.copy(isPreparing = false) }
            }
        }
    }

    private fun buildReadinessChecks(snap: SystemSnapshot): List<ReadinessCheckItem> {
        val availMb = snap.ram.availableBytes / (1024L * 1024L)
        val ramOk = !snap.ram.isLowMemory && availMb >= 950L

        val temp = snap.batteryThermal.temperatureCelsius
        val tempOk = temp < 38.5f

        val notChargingHot = !(snap.batteryThermal.isCharging && temp >= 37.5f)
        val freeStorageGb = snap.storage.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val storageOk = freeStorageGb >= 4.0

        return listOf(
            ReadinessCheckItem(
                label = "RAM Headroom (${Formatters.formatBytes(snap.ram.availableBytes)} free)",
                detail = if (ramOk) {
                    "Sufficient free memory above threshold for 4 GB RAM gaming."
                } else {
                    "Below 950 MB free. Close heavy browser/social tabs from Android Recents before launching a game."
                },
                passed = ramOk
            ),
            ReadinessCheckItem(
                label = "Thermal Headroom (${Formatters.formatTemperature(temp)})",
                detail = if (tempOk) {
                    "Cool starting temperature (< 38.5°C) delays Helio G35 / PowerVR GE8320 thermal throttling."
                } else {
                    "Device is already warm (>= 38.5°C). Let it cool passively for 3–5 minutes before gaming."
                },
                passed = tempOk
            ),
            ReadinessCheckItem(
                label = "Charger Heat Check (${snap.batteryThermal.chargingState.label})",
                detail = if (notChargingHot) {
                    "No combined charging + heat load detected."
                } else {
                    "Unplug charger during 3D gaming when warm to prevent combined PMIC + SoC overheating."
                },
                passed = notChargingHot
            ),
            ReadinessCheckItem(
                label = "Shader & Asset Storage (${Formatters.formatBytes(snap.storage.availableBytes)} free)",
                detail = if (storageOk) {
                    "Adequate eMMC flash headroom (>= 4 GB free) for asset streaming."
                } else {
                    "Low free storage (< 4 GB) causes asset loading hitches. Run Smart Storage Cleaner first."
                },
                passed = storageOk
            )
        )
    }

    class Factory(
        private val monitorRepository: DeviceMonitorRepository,
        private val appManagerRepository: AppManagerRepository,
        private val settingsRepository: SettingsRepository,
        private val historyRepository: HistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GamingViewModel(
                monitorRepository,
                appManagerRepository,
                settingsRepository,
                historyRepository
            ) as T
        }
    }
}
