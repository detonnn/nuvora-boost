package com.nuvora.boost.feature.gaming

import com.nuvora.boost.domain.analyzer.DeviceHealthAnalyzer
import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.ChargingState
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.HistoryEventType
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.InstalledAppItem
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.SafeOptimizationResult
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.SystemSnapshot
import com.nuvora.boost.domain.model.ThermalCondition
import com.nuvora.boost.domain.model.UserSettings
import com.nuvora.boost.domain.repository.AppManagerRepository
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
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GamingViewModelTest {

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
    fun `activateGamingPrep switches profile to GAMING and flags hot charging state`() = runTest {
        val monitor = object : DeviceMonitorRepository {
            override fun getHardwareInfo() = DeviceHardwareInfo("Realme", "RMX2180", "RMX2180", "10", 29, null, "Helio G35", 8, 2300, emptyList())
            override suspend fun captureRamSnapshot() = RamSnapshot(4_000_000_000L, 1_300_000_000L, 300_000_000L, false, 1L)
            override suspend fun captureStorageSnapshot() = StorageSnapshot(64_000_000_000L, 12_000_000_000L, 1L)
            override suspend fun captureBatteryThermalSnapshot() = BatteryThermalSnapshot(60, ChargingState.CHARGING_AC, 40.5f, null, BatteryHealthStatus.GOOD, ThermalCondition.MODERATE, true, false, 1L)
            override suspend fun captureSystemSnapshot(profile: PerformanceProfile) = SystemSnapshot(
                getHardwareInfo(), captureRamSnapshot(), captureStorageSnapshot(), captureBatteryThermalSnapshot(),
                analyzer.analyze(captureRamSnapshot(), captureStorageSnapshot(), captureBatteryThermalSnapshot(), profile)
            )
            override fun observeLiveSystemSnapshot(intervalMillis: Long, profile: PerformanceProfile): Flow<SystemSnapshot> = flowOf()
            override fun observeLiveRam(intervalMillis: Long): Flow<RamSnapshot> = flowOf()
            override fun observeLiveBatteryThermal(intervalMillis: Long): Flow<BatteryThermalSnapshot> = flowOf()
            override suspend fun runSafeOptimization(profile: PerformanceProfile): SafeOptimizationResult {
                val snap = captureSystemSnapshot(profile)
                return SafeOptimizationResult(snap.healthReport, 2048L, snap.ram.availableBytes, snap.ram.availableBytes, snap.storage.availableBytes, snap.storage.availableBytes, snap.healthReport.recommendations, 500L)
            }
        }
        val appRepo = object : AppManagerRepository {
            override fun hasUsageStatsPermission(): Boolean = false
            override suspend fun getInstalledApps(
                includeSystemApps: Boolean,
                forceRefresh: Boolean,
                maxCacheAgeMillis: Long
            ): List<InstalledAppItem> = emptyList()
        }
        val settings = object : SettingsRepository {
            private val s = MutableStateFlow(UserSettings())
            override val settingsFlow: Flow<UserSettings> = s
            override suspend fun getSettings(): UserSettings = s.value
            override suspend fun setActiveProfile(profile: PerformanceProfile) {
                s.value = s.value.copy(activeProfile = profile)
            }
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

        val vm = GamingViewModel(monitor, appRepo, settings, history)
        vm.activateGamingPrep()

        assertEquals(PerformanceProfile.GAMING, vm.uiState.value.activeProfile)
        assertEquals(HistoryEventType.PROFILE_CHANGE, records.last().eventType)
        // Thermal & Charger checks should fail because temp is 40.5°C while charging
        val thermalCheck = vm.uiState.value.readinessChecks.first { it.label.startsWith("Thermal") }
        assertFalse(thermalCheck.passed)
    }
}
