package com.nuvora.boost.feature.ram

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RamUiState(
    val isLoading: Boolean = true,
    val current: RamSnapshot? = null,
    val usageHistoryPercent: List<Float> = emptyList(),
    val peakUsagePercent: Float = 0f,
    val minAvailableBytes: Long = 0L,
    val liveSamplingEnabled: Boolean = false,
    val activeProfile: PerformanceProfile = PerformanceProfile.BALANCED
)

@OptIn(ExperimentalCoroutinesApi::class)
class RamViewModel(
    private val monitorRepository: DeviceMonitorRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    companion object {
        private const val MAX_HISTORY_POINTS = 30
    }

    private val historyBuffer = ArrayDeque<Float>(MAX_HISTORY_POINTS)
    private val historyState = MutableStateFlow<List<Float>>(emptyList())
    private val peakUsageState = MutableStateFlow(0f)
    private val minAvailState = MutableStateFlow(Long.MAX_VALUE)
    private val manualSample = MutableStateFlow<RamSnapshot?>(null)
    private val liveSampling = MutableStateFlow(false)

    private val activeProfileFlow = settingsRepository.settingsFlow
        .map { it.activeProfile }
        .distinctUntilChanged()

    // Default: ONE sample when the screen opens. Periodic sampling only if allowed by profile AND user enabled Live.
    private val liveRamFlow = combine(liveSampling, activeProfileFlow) { live, profile ->
        live to profile
    }.flatMapLatest { (live, profile) ->
        val policy = profile.policy
        if (live && policy.allowLivePolling) {
            monitorRepository.observeLiveRam(
                intervalMillis = policy.minRefreshGapMillis.coerceAtLeast(2_000L)
            ).onEach { sample ->
                recordSample(sample, policy.maxRamHistoryPoints)
            }
        } else {
            flow { emit(monitorRepository.captureRamSnapshot()) }
                .onEach { sample -> recordSample(sample, policy.maxRamHistoryPoints) }
        }
    }

    val uiState: StateFlow<RamUiState> = combine(
        liveRamFlow,
        manualSample,
        historyState,
        activeProfileFlow,
        liveSampling
    ) { live, manual, history, profile, liveOn ->
        val effective = if (manual != null && manual.timestampMillis > live.timestampMillis) {
            manual
        } else {
            live
        }
        val minAvail = if (minAvailState.value == Long.MAX_VALUE) {
            effective.availableBytes
        } else {
            minOf(minAvailState.value, effective.availableBytes)
        }
        RamUiState(
            isLoading = false,
            current = effective,
            usageHistoryPercent = history,
            peakUsagePercent = maxOf(peakUsageState.value, effective.usagePercent),
            minAvailableBytes = minAvail,
            liveSamplingEnabled = liveOn && profile.policy.allowLivePolling,
            activeProfile = profile
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RamUiState(isLoading = true)
    )

    fun setLiveSampling(enabled: Boolean) {
        liveSampling.value = enabled
    }

    fun refreshNow() {
        viewModelScope.launch {
            val profile = settingsRepository.getSettings().activeProfile
            val snap = monitorRepository.captureRamSnapshot()
            recordSample(snap, profile.policy.maxRamHistoryPoints)
            manualSample.value = snap
        }
    }

    private fun recordSample(sample: RamSnapshot, maxPoints: Int = MAX_HISTORY_POINTS) {
        synchronized(historyBuffer) {
            while (historyBuffer.size >= maxPoints.coerceAtLeast(1)) {
                historyBuffer.removeFirst()
            }
            historyBuffer.addLast(sample.usagePercent)
            historyState.value = historyBuffer.toList()
        }
        if (sample.usagePercent > peakUsageState.value) {
            peakUsageState.value = sample.usagePercent
        }
        if (sample.availableBytes < minAvailState.value) {
            minAvailState.value = sample.availableBytes
        }
    }

    class Factory(
        private val monitorRepository: DeviceMonitorRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RamViewModel(monitorRepository, settingsRepository) as T
        }
    }
}
