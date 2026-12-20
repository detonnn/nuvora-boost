package com.nuvora.boost.feature.storage

import com.nuvora.boost.domain.analyzer.DeviceHealthAnalyzer
import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.ChargingState
import com.nuvora.boost.domain.model.CleanupOutcome
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.HistoryEventType
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.SafeOptimizationResult
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StorageViewModelTest {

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
    fun `never preselects scanned files and requires confirmation screen before deletion`() = runTest {
        val photoLarge = ScannableFileItem(
            uriString = "content://saf/photo1",
            name = "vacation_video.mp4",
            relativePath = "Download/vacation_video.mp4",
            sizeBytes = 120_000_000L,
            lastModifiedMillis = 100L,
            mimeType = "video/mp4",
            categories = setOf(StorageFileCategory.LARGE_FILE, StorageFileCategory.DOWNLOAD)
        )
        val tempResidual = ScannableFileItem(
            uriString = "content://saf/temp1",
            name = "unfinished.crdownload",
            relativePath = "Download/unfinished.crdownload",
            sizeBytes = 15_000_000L,
            lastModifiedMillis = 200L,
            mimeType = "application/octet-stream",
            categories = setOf(StorageFileCategory.TEMPORARY, StorageFileCategory.DOWNLOAD)
        )

        val cleanerRepo = object : StorageCleanerRepository {
            val deleted = mutableListOf<ScannableFileItem>()
            override suspend fun scanSafDirectory(
                treeUriString: String,
                largeFileThresholdBytes: Long,
                onProgress: (Int, String) -> Unit
            ): Result<StorageScanResult> = Result.success(
                StorageScanResult(
                    rootName = "Download",
                    rootUriString = treeUriString,
                    totalScannedFiles = 2,
                    totalScannedBytes = 135_000_000L,
                    items = listOf(photoLarge, tempResidual),
                    largeFilesBytes = 120_000_000L,
                    downloadsBytes = 135_000_000L,
                    duplicateRedundantBytes = 0L,
                    temporaryBytes = 15_000_000L,
                    scannedAtMillis = 500L
                )
            )
            override suspend fun scanAppOwnTemporaryFiles(): List<ScannableFileItem> = emptyList()
            override suspend fun deleteSelectedFiles(items: List<ScannableFileItem>): CleanupOutcome {
                deleted += items
                val bytes = items.sumOf { it.sizeBytes }
                return CleanupOutcome(items.size, 0, bytes, 10_000_000_000L, 10_000_000_000L + bytes, 900L)
            }
        }

        val monitor = object : DeviceMonitorRepository {
            override fun getHardwareInfo() = DeviceHardwareInfo("Realme", "RMX2180", "RMX2180", "10", 29, null, "Helio G35", 8, 2300, emptyList())
            override suspend fun captureRamSnapshot() = RamSnapshot(4_000_000_000L, 1_200_000_000L, 300_000_000L, false, 1L)
            override suspend fun captureStorageSnapshot() = StorageSnapshot(64_000_000_000L, 10_000_000_000L, 1L)
            override suspend fun captureBatteryThermalSnapshot() = BatteryThermalSnapshot(80, ChargingState.DISCHARGING, 32f, null, BatteryHealthStatus.GOOD, ThermalCondition.NOMINAL, true, false, 1L)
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
            private val state = MutableStateFlow(UserSettings())
            override val settingsFlow: Flow<UserSettings> = state
            override suspend fun getSettings(): UserSettings = state.value
            override suspend fun setActiveProfile(profile: PerformanceProfile) {}
            override suspend fun recordLastScanTimestamp(timestampMillis: Long) {}
            override suspend fun recordLastOptimizeTimestamp(timestampMillis: Long) {}
            override suspend fun setSafTreeUri(uriString: String?) {
                state.value = state.value.copy(safTreeUriString = uriString)
            }
            override suspend fun setLargeFileThresholdMb(megabytes: Int) {}
            override suspend fun setThermalAlertCelsius(celsius: Float) {}
            override suspend fun setShowSystemAppsByDefault(show: Boolean) {}
        }

        val historyRecords = mutableListOf<HistoryRecord>()
        val history = object : HistoryRepository {
            override fun observeHistory(): Flow<List<HistoryRecord>> = flowOf(historyRecords)
            override suspend fun addRecord(record: HistoryRecord) { historyRecords += record }
            override suspend fun deleteRecord(id: Long) {}
            override suspend fun clearAllHistory() {}
        }

        val vm = StorageViewModel(monitor, cleanerRepo, settings, history)
        vm.onFolderSelected("content://tree/downloads")

        // Verify zero auto-selection after scan
        assertTrue(vm.uiState.value.selectedUris.isEmpty())
        assertEquals(2, vm.uiState.value.allDisplayItems.size)

        // Safe temporary helper selects ONLY non-media temp file, never video/photo
        vm.selectTemporaryFilesOnly()
        assertEquals(setOf("content://saf/temp1"), vm.uiState.value.selectedUris)

        // Request confirmation screen
        vm.requestCleanupConfirmation()
        assertTrue(vm.uiState.value.showConfirmationScreen)
        assertTrue(cleanerRepo.deleted.isEmpty())

        // Confirm permanent deletion
        vm.confirmAndDeleteSelected()
        assertFalse(vm.uiState.value.showConfirmationScreen)
        assertEquals(1, cleanerRepo.deleted.size)
        assertEquals("unfinished.crdownload", cleanerRepo.deleted.first().name)
        assertEquals(1, historyRecords.size)
        assertEquals(HistoryEventType.STORAGE_CLEANUP, historyRecords.first().eventType)
    }
}
