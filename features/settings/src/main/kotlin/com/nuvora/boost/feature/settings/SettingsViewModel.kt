package com.nuvora.boost.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.ThemeMode
import com.nuvora.boost.domain.model.UserSettings
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.HistoryRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val hardwareInfo: DeviceHardwareInfo? = null,
    val statusNote: String? = null
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository,
    monitorRepository: DeviceMonitorRepository
) : ViewModel() {

    private val hardware = monitorRepository.getHardwareInfo()
    private val noteFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settingsFlow,
        noteFlow
    ) { settings, note ->
        SettingsUiState(
            settings = settings,
            hardwareInfo = hardware,
            statusNote = note
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(hardwareInfo = hardware)
    )

    fun setActiveProfile(profile: PerformanceProfile) {
        viewModelScope.launch {
            settingsRepository.setActiveProfile(profile)
            noteFlow.value = "Default profile updated to ${profile.displayName}."
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
            noteFlow.value = "Appearance updated to ${mode.label} theme."
        }
    }

    fun setLargeFileThresholdMb(mb: Int) {
        viewModelScope.launch {
            settingsRepository.setLargeFileThresholdMb(mb)
            noteFlow.value = "Large-file threshold set to $mb MB."
        }
    }

    fun setThermalAlertCelsius(celsius: Float) {
        viewModelScope.launch {
            settingsRepository.setThermalAlertCelsius(celsius)
            noteFlow.value = "Thermal warning threshold set to ${celsius}°C."
        }
    }

    fun setShowSystemApps(show: Boolean) {
        viewModelScope.launch {
            settingsRepository.setShowSystemAppsByDefault(show)
        }
    }

    fun clearSavedSafFolder() {
        viewModelScope.launch {
            settingsRepository.setSafTreeUri(null)
            noteFlow.value = "Cleared saved Storage Access Framework folder reference."
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyRepository.clearAllHistory()
            noteFlow.value = "All local diagnostic & cleanup history deleted."
        }
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val historyRepository: HistoryRepository,
        private val monitorRepository: DeviceMonitorRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(settingsRepository, historyRepository, monitorRepository) as T
        }
    }
}
