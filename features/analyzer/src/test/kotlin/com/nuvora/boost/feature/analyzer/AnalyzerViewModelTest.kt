package com.nuvora.boost.feature.analyzer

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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyzerViewModelTest {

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
    fun `initial load computes component breakdown without spurious history write and safe optimize logs entry`() = runTest {
        val monitor = object : DeviceMonitorRepository {
            override fun getHardwareInfo() = DeviceHardwareInfo("Realme", "RMX2180", "RMX2180", "10", 29, null, "Helio G35", 8, 2300, emptyList())
            override suspend fun captureRamSnapshot() = RamSnapshot(4_000_000_000L, 1_400_000_000L, 300_000_000L, false, 100L)
            override suspend fun captureStorageSnapshot() = StorageSnapshot(64_000_000_000L, 20_000_000_000L, 100L)
            override suspend fun captureBatteryThermalSnapshot() = BatteryThermalSnapshot(75, ChargingState.DISCHARGING, 33f, null, BatteryHealthStatus.GOOD, ThermalCondition.NOMINAL, true, false, 100L)
            override suspend fun captureSystemSnapshot(profile: PerformanceProfile) = SystemSnapshot(
                getHardwareInfo(), captureRamSnapshot(), captureStorageSnapshot(), captureBatteryThermalSnapshot(),
                analyzer.analyze(captureRamSnapshot(), captureStorageSnapshot(), captureBatteryThermalSnapshot(), profile, analyzedAtMillis = 500L)
            )
            override fun observeLiveSystemSnapshot(intervalMillis: Long, profile: PerformanceProfile): Flow<SystemSnapshot> = flowOf()
            override fun observeLiveRam(intervalMillis: Long): Flow<RamSnapshot> = flowOf()
            override fun observeLiveBatteryThermal(intervalMillis: Long): Flow<BatteryThermalSnapshot> = flowOf()
            override suspend fun runSafeOptimization(profile: PerformanceProfile): SafeOptimizationResult {
                val snap = captureSystemSnapshot(profile)
                return SafeOptimizationResult(
                    reportAfter = snap.healthReport,
                    ownCacheTrimmedBytes = 16_384L,
                    availableRamBeforeBytes = snap.ram.availableBytes,
                    availableRamAfterBytes = snap.ram.availableBytes,
                    availableStorageBeforeBytes = snap.storage.availableBytes,
                    availableStorageAfterBytes = snap.storage.availableBytes + 16_384L,
                    prioritizedActions = snap.healthReport.recommendations,
                    timestampMillis = 900L
                )
            }
        }

        val settings = object : SettingsRepository {
            private val state = MutableStateFlow(UserSettings())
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

        val records = mutableListOf<HistoryRecord>()
        val history = object : HistoryRepository {
            override fun observeHistory(): Flow<List<HistoryRecord>> = flowOf(records)
            override suspend fun addRecord(record: HistoryRecord) { records += record }
            override suspend fun deleteRecord(id: Long) {}
            override suspend fun clearAllHistory() {}
        }

        val vm = AnalyzerViewModel(monitor, settings, history)
        assertNotNull(vm.uiState.value.snapshot)
        assertEquals(0, records.size)

        vm.executeSafeOptimization()
        assertEquals(1, records.size)
        assertEquals(HistoryEventType.SAFE_OPTIMIZE, records.first().eventType)
    }
}
