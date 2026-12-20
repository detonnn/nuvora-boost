package com.nuvora.boost.feature.storage

import com.nuvora.boost.domain.analyzer.DeviceHealthAnalyzer
import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.ChargingState
import com.nuvora.boost.domain.model.CleanupOutcome
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.SafeOptimizationResult
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageScanResult
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.SystemSnapshot
import com.nuvora.boost.domain.model.ThermalCondition
import com.nuvora.boost.domain.model.UserSettings
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.HistoryRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import com.nuvora.boost.domain.repository.StorageCleanerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PermissionAndLifecycleVerificationTest {

    private val unconfined = UnconfinedTestDispatcher()
    private val analyzer = DeviceHealthAnalyzer()

    @Before
    fun setUp() {
        Dispatchers.setMain(unconfined)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `revoked SAF folder permission surfaces clear error without crashing`() = runTest {
        val revokedRepo = object : StorageCleanerRepository {
            override suspend fun scanSafDirectory(
                treeUriString: String,
                largeFileThresholdBytes: Long,
                onProgress: (Int, String) -> Unit
            ): Result<StorageScanResult> {
                return Result.failure(SecurityException("Folder access permission was revoked."))
            }
            override suspend fun scanAppOwnTemporaryFiles(): List<ScannableFileItem> = emptyList()
            override suspend fun deleteSelectedFiles(items: List<ScannableFileItem>): CleanupOutcome =
                CleanupOutcome(0, 0, 0, 0, 0, 0)
        }

        val monitor = object : DeviceMonitorRepository {
            override fun getHardwareInfo() = DeviceHardwareInfo("Realme", "RMX2180", "RMX2180", "10", 29, null, "Helio G35", 8, 2300, emptyList())
            override suspend fun captureRamSnapshot() = RamSnapshot(4_000_000_000L, 1_000_000_000L, 300_000_000L, false, 1L)
            override suspend fun captureStorageSnapshot() = StorageSnapshot(64_000_000_000L, 4_000_000_000L, 1L)
            override suspend fun captureBatteryThermalSnapshot() = BatteryThermalSnapshot(50, ChargingState.DISCHARGING, 34f, null, BatteryHealthStatus.GOOD, ThermalCondition.NOMINAL, true, false, 1L)
            override suspend fun captureSystemSnapshot(profile: PerformanceProfile) = SystemSnapshot(
                getHardwareInfo(), captureRamSnapshot(), captureStorageSnapshot(), captureBatteryThermalSnapshot(),
                analyzer.analyze(captureRamSnapshot(), captureStorageSnapshot(), captureBatteryThermalSnapshot(), profile)
            )
            override fun observeLiveSystemSnapshot(intervalMillis: Long, profile: PerformanceProfile): Flow<SystemSnapshot> = flowOf()
            override fun observeLiveRam(intervalMillis: Long): Flow<RamSnapshot> = flowOf()
            override fun observeLiveBatteryThermal(intervalMillis: Long): Flow<BatteryThermalSnapshot> = flowOf()
            override suspend fun runSafeOptimization(profile: PerformanceProfile): SafeOptimizationResult = throw UnsupportedOperationException()
        }

        val settings = object : SettingsRepository {
            private val s = MutableStateFlow(UserSettings(safTreeUriString = "content://revoked/tree"))
            override val settingsFlow: Flow<UserSettings> = s
            override suspend fun getSettings(): UserSettings = s.value
            override suspend fun setActiveProfile(profile: PerformanceProfile) {}
            override suspend fun recordLastScanTimestamp(timestampMillis: Long) {}
            override suspend fun recordLastOptimizeTimestamp(timestampMillis: Long) {}
            override suspend fun setSafTreeUri(uriString: String?) {}
            override suspend fun setLargeFileThresholdMb(megabytes: Int) {}
            override suspend fun setThermalAlertCelsius(celsius: Float) {}
            override suspend fun setShowSystemAppsByDefault(show: Boolean) {}
        }

        val history = object : HistoryRepository {
            override fun observeHistory(): Flow<List<HistoryRecord>> = flowOf(emptyList())
            override suspend fun addRecord(record: HistoryRecord) {}
            override suspend fun deleteRecord(id: Long) {}
            override suspend fun clearAllHistory() {}
        }

        val vm = StorageViewModel(monitor, revokedRepo, settings, history)
        vm.scanAuthorizedFolder()

        assertFalse(vm.uiState.value.isScanning)
        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.errorMessage!!.contains("revoked", ignoreCase = true))
    }

    @Test
    fun `WhileSubscribed stops upstream monitoring after UI collector leaves background`() = runTest(StandardTestDispatcher()) {
        var upstreamActive = false
        var emissions = 0
        val upstream = flow {
            upstreamActive = true
            try {
                while (true) {
                    emissions++
                    emit(emissions)
                    delay(3_000L)
                }
            } finally {
                upstreamActive = false
            }
        }

        val shared = upstream.stateIn(
            scope = backgroundScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0
        )

        val collectorJob = launch { shared.collect {} }
        advanceTimeBy(3_500L)
        assertTrue(upstreamActive)

        // Simulate user closing screen / moving app to background
        collectorJob.cancel()
        advanceTimeBy(6_000L)
        assertFalse("Expected upstream polling to stop after 5s timeout in background", upstreamActive)
    }
}
