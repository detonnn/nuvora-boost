package com.nuvora.boost.feature.ram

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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RamViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Monitor : DeviceMonitorRepository {
        var oneShotCalls = 0
        var liveSubscriptions = 0

        override fun getHardwareInfo() = DeviceHardwareInfo("Realme", "RMX2180", "RMX2180", "10", 29, null, "Helio G35", 8, 2300, emptyList())
        override suspend fun captureRamSnapshot(): RamSnapshot {
            oneShotCalls++
            return RamSnapshot(4_000_000_000L, 400_000_000L, 450_000_000L, true, 2000L + oneShotCalls)
        }
        override suspend fun captureStorageSnapshot() = StorageSnapshot(0, 0, 0)
        override suspend fun captureBatteryThermalSnapshot() = BatteryThermalSnapshot(50, ChargingState.DISCHARGING, 30f, null, BatteryHealthStatus.GOOD, ThermalCondition.NOMINAL, true, false, 0)
        override suspend fun captureSystemSnapshot(profile: PerformanceProfile): SystemSnapshot = throw UnsupportedOperationException()
        override fun observeLiveSystemSnapshot(intervalMillis: Long, profile: PerformanceProfile): Flow<SystemSnapshot> = flowOf()
        override fun observeLiveRam(intervalMillis: Long): Flow<RamSnapshot> {
            liveSubscriptions++
            return flowOf(RamSnapshot(4_000_000_000L, 1_200_000_000L, 300_000_000L, false, 9_000L))
        }
        override fun observeLiveBatteryThermal(intervalMillis: Long): Flow<BatteryThermalSnapshot> = flowOf()
        override suspend fun runSafeOptimization(profile: PerformanceProfile): SafeOptimizationResult = throw UnsupportedOperationException()
    }

    private fun settingsRepo(initial: PerformanceProfile = PerformanceProfile.BALANCED) = object : SettingsRepository {
        private val state = MutableStateFlow(UserSettings(activeProfile = initial))
        override val settingsFlow: Flow<UserSettings> = state
        override suspend fun getSettings(): UserSettings = state.value
        override suspend fun setActiveProfile(profile: PerformanceProfile) {
            state.value = state.value.copy(activeProfile = profile)
        }
        override suspend fun recordLastScanTimestamp(timestampMillis: Long) {}
        override suspend fun recordLastOptimizeTimestamp(timestampMillis: Long) {}
        override suspend fun setSafTreeUri(uriString: String?) {}
        override suspend fun setLargeFileThresholdMb(megabytes: Int) {}
        override suspend fun setThermalAlertCelsius(celsius: Float) {}
        override suspend fun setShowSystemAppsByDefault(show: Boolean) {}
    }

    @Test
    fun `opening screen takes one sample and does not start periodic polling`() = runTest {
        val monitor = Monitor()
        val vm = RamViewModel(monitor, settingsRepo())
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        val first = vm.uiState.first { !it.isLoading }
        assertTrue(first.current?.isLowMemory == true)
        assertEquals(1, first.usageHistoryPercent.size)
        assertEquals(1, monitor.oneShotCalls)
        assertEquals(0, monitor.liveSubscriptions)
        assertFalse(first.liveSamplingEnabled)

        vm.refreshNow()
        assertEquals(2, vm.uiState.value.usageHistoryPercent.size)
        assertTrue(vm.uiState.value.peakUsagePercent >= 89f)

        job.cancel()
    }

    @Test
    fun `live sampling only subscribes to periodic flow after user enables it`() = runTest {
        val monitor = Monitor()
        val vm = RamViewModel(monitor, settingsRepo())
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        vm.uiState.first { !it.isLoading }
        assertEquals(0, monitor.liveSubscriptions)

        vm.setLiveSampling(true)
        val live = vm.uiState.first { it.current?.timestampMillis == 9_000L }
        assertTrue(live.liveSamplingEnabled)
        assertEquals(1, monitor.liveSubscriptions)

        job.cancel()
    }

    @Test
    fun `daily mode suppresses periodic live sampling even when toggle requested`() = runTest {
        val monitor = Monitor()
        val settings = settingsRepo(PerformanceProfile.DAILY)
        val vm = RamViewModel(monitor, settings)
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        vm.uiState.first { !it.isLoading }

        vm.setLiveSampling(true)
        assertEquals(0, monitor.liveSubscriptions)
        assertFalse(vm.uiState.value.liveSamplingEnabled)

        // Switching profile to Balanced enables live sampling immediately
        settings.setActiveProfile(PerformanceProfile.BALANCED)
        val live = vm.uiState.first { it.liveSamplingEnabled }
        assertTrue(live.liveSamplingEnabled)
        assertEquals(1, monitor.liveSubscriptions)

        job.cancel()
    }
}
