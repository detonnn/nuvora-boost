package com.nuvora.boost.feature.dashboard

import com.nuvora.boost.domain.analyzer.DeviceHealthAnalyzer
import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.ChargingState
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.HistoryEventType
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.SafeOptimizationResult
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.SystemSnapshot
import com.nuvora.boost.domain.model.ThermalCondition
import com.nuvora.boost.domain.model.UserSettings
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.HistoryRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val analyzer = DeviceHealthAnalyzer()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `scanDevice updates lastScanTimestamp and records history entry`() = runTest {
        val fakeMonitor = FakeMonitorRepo(analyzer)
        val fakeSettings = FakeSettingsRepo()
        val fakeHistory = FakeHistoryRepo()

        val vm = DashboardViewModel(fakeMonitor, fakeSettings, fakeHistory)
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        val stateInitial = vm.uiState.first { !it.isLoading }
        assertNotNull(stateInitial.snapshot)
        assertEquals("Realme RMX2180", stateInitial.snapshot?.hardware?.displayName)

        vm.scanDevice()

        val updatedSettings = fakeSettings.getSettings()
        assertNotNull(updatedSettings.lastScanTimestampMillis)
        assertEquals(1, fakeHistory.records.size)
        assertEquals(HistoryEventType.DEVICE_SCAN, fakeHistory.records.first().eventType)

        vm.runSafeOptimize()
        assertEquals(2, fakeHistory.records.size)
        assertEquals(HistoryEventType.SAFE_OPTIMIZE, fakeHistory.records.last().eventType)
        assertTrue(vm.uiState.value.statusBannerMessage?.isNotBlank() == true)

        collectJob.cancel()
    }

    private open class FakeMonitorRepo(private val analyzer: DeviceHealthAnalyzer) : DeviceMonitorRepository {
        private val hw = DeviceHardwareInfo(
            manufacturer = "Realme",
            model = "RMX2180",
            deviceCode = "RMX2180",
            androidRelease = "10",
            sdkInt = 29,
            securityPatch = "2022-05-05",
            processorInfo = "MediaTek Helio G35 (MT6765G)",
            cpuCores = 8,
            maxCpuFreqMhz = 2300,
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a")
        )

        override fun getHardwareInfo(): DeviceHardwareInfo = hw

        override suspend fun captureRamSnapshot(): RamSnapshot = RamSnapshot(
            totalBytes = 4_000_000_000L,
            availableBytes = 1_350_000_000L,
            thresholdBytes = 320_000_000L,
            isLowMemory = false,
            timestampMillis = 10_000L
        )

        override suspend fun captureStorageSnapshot(): StorageSnapshot = StorageSnapshot(
            totalBytes = 64_000_000_000L,
            availableBytes = 18_000_000_000L,
            timestampMillis = 10_000L
        )

        override suspend fun captureBatteryThermalSnapshot(): BatteryThermalSnapshot = BatteryThermalSnapshot(
            levelPercent = 82,
            chargingState = ChargingState.DISCHARGING,
            temperatureCelsius = 33.4f,
            voltageMillivolts = 4080,
            batteryHealth = BatteryHealthStatus.GOOD,
            thermalCondition = ThermalCondition.NOMINAL,
            isThermalApiSupported = true,
            isPowerSaveMode = false,
            timestampMillis = 10_000L
        )

        override suspend fun captureSystemSnapshot(profile: PerformanceProfile): SystemSnapshot {
            val ram = captureRamSnapshot()
            val storage = captureStorageSnapshot()
            val bt = captureBatteryThermalSnapshot()
            return SystemSnapshot(
                hardware = hw,
                ram = ram,
                storage = storage,
                batteryThermal = bt,
                healthReport = analyzer.analyze(ram, storage, bt, profile, analyzedAtMillis = 12_345L)
            )
        }

        override fun observeLiveSystemSnapshot(
            intervalMillis: Long,
            profile: PerformanceProfile
        ): Flow<SystemSnapshot> {
            val ram = RamSnapshot(4_000_000_000L, 1_350_000_000L, 320_000_000L, false, 10_000L)
            val storage = StorageSnapshot(64_000_000_000L, 18_000_000_000L, 10_000L)
            val bt = BatteryThermalSnapshot(
                82, ChargingState.DISCHARGING, 33.4f, 4080,
                BatteryHealthStatus.GOOD, ThermalCondition.NOMINAL, true, false, 10_000L
            )
            return flowOf(
                SystemSnapshot(hw, ram, storage, bt, analyzer.analyze(ram, storage, bt, profile, analyzedAtMillis = 10_000L))
            )
        }

        override fun observeLiveRam(intervalMillis: Long): Flow<RamSnapshot> = flowOf()
        override fun observeLiveBatteryThermal(intervalMillis: Long): Flow<BatteryThermalSnapshot> = flowOf()

        override suspend fun runSafeOptimization(profile: PerformanceProfile): SafeOptimizationResult {
            val snap = captureSystemSnapshot(profile)
            return SafeOptimizationResult(
                reportAfter = snap.healthReport,
                ownCacheTrimmedBytes = 4096L,
                availableRamBeforeBytes = snap.ram.availableBytes,
                availableRamAfterBytes = snap.ram.availableBytes,
                availableStorageBeforeBytes = snap.storage.availableBytes,
                availableStorageAfterBytes = snap.storage.availableBytes + 4096L,
                prioritizedActions = snap.healthReport.recommendations,
                timestampMillis = 15_000L
            )
        }
    }

    @Test
    fun `telemetry failure surfaces error state instead of crashing and retry recovers`() = runTest {
        var failing = true
        val monitor = object : FakeMonitorRepo(analyzer) {
            override fun observeLiveSystemSnapshot(
                intervalMillis: Long,
                profile: PerformanceProfile
            ): Flow<SystemSnapshot> =
                if (failing) flow { throw IllegalStateException("sensor unavailable") }
                else super.observeLiveSystemSnapshot(intervalMillis, profile)
        }
        val vm = DashboardViewModel(monitor, FakeSettingsRepo(), FakeHistoryRepo())
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        val failed = vm.uiState.first { !it.isLoading }
        assertEquals(null, failed.snapshot)
        assertEquals("sensor unavailable", failed.errorMessage)

        failing = false
        vm.retry()
        val recovered = vm.uiState.first { it.snapshot != null }
        assertNotNull(recovered.snapshot)
        assertEquals(null, recovered.errorMessage)

        job.cancel()
    }

    private class FakeSettingsRepo : SettingsRepository {
        private val state = MutableStateFlow(UserSettings())
        override val settingsFlow: Flow<UserSettings> = state
        override suspend fun getSettings(): UserSettings = state.value
        override suspend fun setActiveProfile(profile: PerformanceProfile) {
            state.value = state.value.copy(activeProfile = profile)
        }
        override suspend fun recordLastScanTimestamp(timestampMillis: Long) {
            state.value = state.value.copy(lastScanTimestampMillis = timestampMillis)
        }
        override suspend fun recordLastOptimizeTimestamp(timestampMillis: Long) {
            state.value = state.value.copy(lastOptimizeTimestampMillis = timestampMillis)
        }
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

    private class FakeHistoryRepo : HistoryRepository {
        val records = mutableListOf<HistoryRecord>()
        override fun observeHistory(): Flow<List<HistoryRecord>> = flowOf(records)
        override suspend fun addRecord(record: HistoryRecord) {
            records += record
        }
        override suspend fun deleteRecord(id: Long) {
            records.removeAll { it.id == id }
        }
        override suspend fun clearAllHistory() {
            records.clear()
        }
    }
}
