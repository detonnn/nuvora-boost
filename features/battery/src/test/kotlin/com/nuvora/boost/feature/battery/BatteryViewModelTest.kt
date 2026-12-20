package com.nuvora.boost.feature.battery

import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.ChargingState
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.SafeOptimizationResult
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.SystemSnapshot
import com.nuvora.boost.domain.model.ThermalCondition
import com.nuvora.boost.domain.model.UserSettings
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BatteryViewModelTest {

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
    fun `triggers thermal warning when battery temperature exceeds configured threshold`() = runTest {
        val hotBattery = BatteryThermalSnapshot(
            levelPercent = 65,
            chargingState = ChargingState.CHARGING_AC,
            temperatureCelsius = 42.3f,
            voltageMillivolts = 4180,
            batteryHealth = BatteryHealthStatus.GOOD,
            thermalCondition = ThermalCondition.MODERATE,
            isThermalApiSupported = true,
            isPowerSaveMode = false,
            timestampMillis = 1000L
        )

        val monitor = object : DeviceMonitorRepository {
            override fun getHardwareInfo() = DeviceHardwareInfo("Realme", "RMX2180", "RMX2180", "10", 29, null, "Helio G35", 8, 2300, emptyList())
            override suspend fun captureRamSnapshot() = RamSnapshot(0, 0, 0, false, 0)
            override suspend fun captureStorageSnapshot() = StorageSnapshot(0, 0, 0)
            override suspend fun captureBatteryThermalSnapshot() = hotBattery
            override suspend fun captureSystemSnapshot(profile: PerformanceProfile): SystemSnapshot = throw UnsupportedOperationException()
            override fun observeLiveSystemSnapshot(intervalMillis: Long, profile: PerformanceProfile): Flow<SystemSnapshot> = flowOf()
            override fun observeLiveRam(intervalMillis: Long): Flow<RamSnapshot> = flowOf()
            override fun observeLiveBatteryThermal(intervalMillis: Long): Flow<BatteryThermalSnapshot> = flowOf(hotBattery)
            override suspend fun runSafeOptimization(profile: PerformanceProfile): SafeOptimizationResult = throw UnsupportedOperationException()
        }

        val settings = object : SettingsRepository {
            private val state = MutableStateFlow(UserSettings(thermalAlertCelsius = 40.0f))
            override val settingsFlow: Flow<UserSettings> = state
            override suspend fun getSettings(): UserSettings = state.value
            override suspend fun setActiveProfile(profile: PerformanceProfile) {}
            override suspend fun recordLastScanTimestamp(timestampMillis: Long) {}
            override suspend fun recordLastOptimizeTimestamp(timestampMillis: Long) {}
            override suspend fun setSafTreeUri(uriString: String?) {}
            override suspend fun setLargeFileThresholdMb(megabytes: Int) {}
            override suspend fun setThermalAlertCelsius(celsius: Float) {}
            override suspend fun setShowSystemAppsByDefault(show: Boolean) {}
        }

        val vm = BatteryViewModel(monitor, settings)
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        val ui = vm.uiState.first { !it.isLoading }
        assertTrue(ui.isThermalWarningActive)
        assertTrue(ui.recommendations.any { it.isWarning })

        job.cancel()
    }
}
