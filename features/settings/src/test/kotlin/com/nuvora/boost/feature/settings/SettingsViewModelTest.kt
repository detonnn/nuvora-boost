package com.nuvora.boost.feature.settings

import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.ChargingState
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.SafeOptimizationResult
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.SystemSnapshot
import com.nuvora.boost.domain.model.ThemeMode
import com.nuvora.boost.domain.model.ThermalCondition
import com.nuvora.boost.domain.model.UserSettings
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.HistoryRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `updates profile large file threshold and thermal threshold in repository`() = runTest {
        val settingsRepo = object : SettingsRepository {
            val state = MutableStateFlow(UserSettings())
            override val settingsFlow: Flow<UserSettings> = state
            override suspend fun getSettings(): UserSettings = state.value
            override suspend fun setActiveProfile(profile: PerformanceProfile) {
                state.value = state.value.copy(activeProfile = profile)
            }
            override suspend fun setThemeMode(mode: ThemeMode) {
                state.value = state.value.copy(themeMode = mode)
            }
            override suspend fun recordLastScanTimestamp(timestampMillis: Long) {}
            override suspend fun recordLastOptimizeTimestamp(timestampMillis: Long) {}
            override suspend fun setSafTreeUri(uriString: String?) {
                state.value = state.value.copy(safTreeUriString = uriString)
            }
            override suspend fun setLargeFileThresholdMb(megabytes: Int) {
                state.value = state.value.copy(largeFileThresholdMb = megabytes)
            }
            override suspend fun setThermalAlertCelsius(celsius: Float) {
                state.value = state.value.copy(thermalAlertCelsius = celsius)
            }
            override suspend fun setShowSystemAppsByDefault(show: Boolean) {
                state.value = state.value.copy(showSystemAppsByDefault = show)
            }
        }

        val historyRepo = object : HistoryRepository {
            var cleared = false
            override fun observeHistory(): Flow<List<HistoryRecord>> = flowOf(emptyList())
            override suspend fun addRecord(record: HistoryRecord) {}
            override suspend fun deleteRecord(id: Long) {}
            override suspend fun clearAllHistory() { cleared = true }
        }

        val monitor = object : DeviceMonitorRepository {
            override fun getHardwareInfo() = DeviceHardwareInfo("Realme", "RMX2180", "RMX2180", "10", 29, null, "Helio G35", 8, 2300, emptyList())
            override suspend fun captureRamSnapshot() = RamSnapshot(0, 0, 0, false, 0)
            override suspend fun captureStorageSnapshot() = StorageSnapshot(0, 0, 0)
            override suspend fun captureBatteryThermalSnapshot() = BatteryThermalSnapshot(0, ChargingState.UNKNOWN, 0f, null, BatteryHealthStatus.UNKNOWN, ThermalCondition.UNKNOWN, false, false, 0)
            override suspend fun captureSystemSnapshot(profile: PerformanceProfile): SystemSnapshot = throw UnsupportedOperationException()
            override fun observeLiveSystemSnapshot(intervalMillis: Long, profile: PerformanceProfile): Flow<SystemSnapshot> = flowOf()
            override fun observeLiveRam(intervalMillis: Long): Flow<RamSnapshot> = flowOf()
            override fun observeLiveBatteryThermal(intervalMillis: Long): Flow<BatteryThermalSnapshot> = flowOf()
            override suspend fun runSafeOptimization(profile: PerformanceProfile): SafeOptimizationResult = throw UnsupportedOperationException()
        }

        val vm = SettingsViewModel(settingsRepo, historyRepo, monitor)
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        vm.setActiveProfile(PerformanceProfile.DAILY)
        vm.setThemeMode(ThemeMode.DARK)
        vm.setLargeFileThresholdMb(100)
        vm.setThermalAlertCelsius(42f)

        assertEquals(PerformanceProfile.DAILY, vm.uiState.value.settings.activeProfile)
        assertEquals(ThemeMode.DARK, vm.uiState.value.settings.themeMode)
        assertEquals(100, vm.uiState.value.settings.largeFileThresholdMb)
        assertEquals(42f, vm.uiState.value.settings.thermalAlertCelsius)

        vm.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, vm.uiState.value.settings.themeMode)

        job.cancel()
    }
}
