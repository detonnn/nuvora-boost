package com.nuvora.boost.feature.battery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.ThermalCondition
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BatteryAdviceItem(
    val title: String,
    val detail: String,
    val isWarning: Boolean
)

data class BatteryUiState(
    val isLoading: Boolean = true,
    val current: BatteryThermalSnapshot? = null,
    val temperatureHistoryCelsius: List<Float> = emptyList(),
    val thermalAlertThresholdCelsius: Float = 40.0f,
    val isThermalWarningActive: Boolean = false,
    val recommendations: List<BatteryAdviceItem> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class BatteryViewModel(
    private val monitorRepository: DeviceMonitorRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    companion object {
        private const val MAX_TEMP_HISTORY = 24
    }

    private val tempHistoryBuffer = ArrayDeque<Float>(MAX_TEMP_HISTORY)
    private val tempHistoryFlow = MutableStateFlow<List<Float>>(emptyList())
    private val manualSample = MutableStateFlow<BatteryThermalSnapshot?>(null)

    private val liveFlow = settingsRepository.settingsFlow
        .map { it.activeProfile }
        .distinctUntilChanged()
        .flatMapLatest { profile ->
            // Lifecycle-aware stream: stops automatically when screen closes (no background drain)
            monitorRepository.observeLiveBatteryThermal(
                intervalMillis = profile.policy.minRefreshGapMillis.coerceAtLeast(3_000L)
            ).onEach { sample ->
                recordTempSample(sample.temperatureCelsius, profile.policy.maxTempHistoryPoints)
            }
        }

    val uiState: StateFlow<BatteryUiState> = combine(
        liveFlow,
        manualSample,
        tempHistoryFlow,
        settingsRepository.settingsFlow
    ) { live, manual, history, settings ->
        val effective = if (manual != null && manual.timestampMillis > live.timestampMillis) {
            manual
        } else {
            live
        }
        val threshold = settings.thermalAlertCelsius
        val isWarning = effective.temperatureCelsius >= threshold ||
            effective.thermalCondition.severityLevel >= ThermalCondition.MODERATE.severityLevel

        BatteryUiState(
            isLoading = false,
            current = effective,
            temperatureHistoryCelsius = history,
            thermalAlertThresholdCelsius = threshold,
            isThermalWarningActive = isWarning,
            recommendations = buildBatteryRecommendations(effective, threshold)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BatteryUiState(isLoading = true)
    )

    fun refreshNow() {
        viewModelScope.launch {
            val snap = monitorRepository.captureBatteryThermalSnapshot()
            recordTempSample(snap.temperatureCelsius)
            manualSample.value = snap
        }
    }

    private fun recordTempSample(tempCelsius: Float, maxPoints: Int = MAX_TEMP_HISTORY) {
        if (tempCelsius <= 0f) return
        synchronized(tempHistoryBuffer) {
            while (tempHistoryBuffer.size >= maxPoints.coerceAtLeast(1)) {
                tempHistoryBuffer.removeFirst()
            }
            tempHistoryBuffer.addLast(tempCelsius)
            tempHistoryFlow.value = tempHistoryBuffer.toList()
        }
    }

    private fun buildBatteryRecommendations(
        bt: BatteryThermalSnapshot,
        thresholdCelsius: Float
    ): List<BatteryAdviceItem> {
        val list = mutableListOf<BatteryAdviceItem>()

        if (bt.temperatureCelsius >= thresholdCelsius ||
            bt.thermalCondition.severityLevel >= ThermalCondition.MODERATE.severityLevel
        ) {
            list += BatteryAdviceItem(
                title = "Thermal Warning Active (${String.format(java.util.Locale.US, "%.1f°C", bt.temperatureCelsius)})",
                detail = if (bt.isCharging) {
                    "Charging generates internal PMIC heat. Avoid heavy workloads or 3D games until charging completes and temperature drops below 37°C."
                } else {
                    "Reduce display brightness, remove thick phone cases temporarily, and pause CPU/GPU-intensive apps for 3-5 minutes."
                },
                isWarning = true
            )
        }

        if (bt.batteryHealth != BatteryHealthStatus.GOOD &&
            bt.batteryHealth != BatteryHealthStatus.UNKNOWN
        ) {
            list += BatteryAdviceItem(
                title = "Non-Nominal Battery Health (${bt.batteryHealth.label})",
                detail = "Android BatteryManager reported '${bt.batteryHealth.label}'. Keep charge between 20% and 85% where practical and avoid warm environments.",
                isWarning = true
            )
        }

        if (bt.levelPercent <= 20 && !bt.isCharging && !bt.isPowerSaveMode) {
            list += BatteryAdviceItem(
                title = "Enable Android Battery Saver",
                detail = "Battery is at ${bt.levelPercent}% with Battery Saver off. Native Battery Saver defers background jobs cleanly without background booster apps.",
                isWarning = false
            )
        }

        list += BatteryAdviceItem(
            title = "Zero Background Polling Guarantee",
            detail = "Nuvora Boost runs zero background services or wake locks. Battery & thermal sensors are sampled only while this screen is visible.",
            isWarning = false
        )

        return list
    }

    class Factory(
        private val monitorRepository: DeviceMonitorRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BatteryViewModel(monitorRepository, settingsRepository) as T
        }
    }
}
