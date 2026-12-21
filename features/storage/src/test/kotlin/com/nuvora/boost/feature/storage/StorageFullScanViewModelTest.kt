package com.nuvora.boost.feature.storage

import com.nuvora.boost.domain.analyzer.DeviceHealthAnalyzer
import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.ChargingState
import com.nuvora.boost.domain.model.CleanupItemResult
import com.nuvora.boost.domain.model.CleanupOutcome
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.SafeOptimizationResult
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import com.nuvora.boost.domain.model.StoragePermissionStatus
import com.nuvora.boost.domain.model.StorageScanMode
import com.nuvora.boost.domain.model.StorageScanResult
import com.nuvora.boost.domain.model.StorageScanStatus
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.StorageSortOption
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
class StorageFullScanViewModelTest {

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

    private fun fakeMonitor() = object : DeviceMonitorRepository {
        override fun getHardwareInfo() = DeviceHardwareInfo("Realme", "RMX2180", "RMX2180", "10", 29, null, "Helio G35", 8, 2300, emptyList())
        override suspend fun captureRamSnapshot() = RamSnapshot(4_000_000_000L, 1_200_000_000L, 300_000_000L, false, 1L)
        override suspend fun captureStorageSnapshot() = StorageSnapshot(64_000_000_000L, 12_000_000_000L, 1L)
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

    private fun fakeSettings() = object : SettingsRepository {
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

    private fun fakeHistory() = object : HistoryRepository {
        private val items = MutableStateFlow<List<HistoryRecord>>(emptyList())
        override fun observeHistory(): Flow<List<HistoryRecord>> = items
        override suspend fun addRecord(record: HistoryRecord) { items.value = items.value + record }
        override suspend fun deleteRecord(id: Long) {}
        override suspend fun clearAllHistory() { items.value = emptyList() }
    }

    @Test
    fun `denied permission shows rationale dialog and sets fallback on dismiss`() = runTest {
        val repo = object : StorageCleanerRepository {
            override fun hasAllFilesAccess(): Boolean = false
            override fun getStoragePermissionStatus() = StoragePermissionStatus.DENIED
            override suspend fun scanSafDirectory(treeUriString: String, largeFileThresholdBytes: Long, onProgress: (Int, String) -> Unit) =
                Result.failure<StorageScanResult>(IllegalStateException("unused"))
            override suspend fun scanAppOwnTemporaryFiles(): List<ScannableFileItem> = emptyList()
            override suspend fun deleteSelectedFiles(items: List<ScannableFileItem>) = CleanupOutcome(0, 0, 0, 0, 0, 0)
        }

        val vm = StorageViewModel(fakeMonitor(), repo, fakeSettings(), fakeHistory())
        vm.requestFullDeviceScanOrRationale()

        assertTrue(vm.uiState.value.showPermissionRationaleDialog)
        assertEquals(StorageScanStatus.IDLE, vm.uiState.value.scanStatus)

        vm.dismissPermissionRationale()
        assertFalse(vm.uiState.value.showPermissionRationaleDialog)
        assertTrue(vm.uiState.value.usingLimitedFallback)
    }

    @Test
    fun `full scan supports sorting pagination and partial deletion failures`() = runTest {
        val sampleItems = (1..60).map { i ->
            ScannableFileItem(
                uriString = "file:///storage/emulated/0/Download/file_$i.apk",
                name = "file_$i.apk",
                relativePath = "Download/file_$i.apk",
                sizeBytes = i * 1_000_000L,
                lastModifiedMillis = (100 - i) * 1000L,
                mimeType = "application/vnd.android.package-archive",
                categories = setOf(StorageFileCategory.APK_INSTALLER, StorageFileCategory.DOWNLOAD),
                fileExtension = "apk"
            )
        }

        val repo = object : StorageCleanerRepository {
            override fun hasAllFilesAccess(): Boolean = true
            override fun getStoragePermissionStatus() = StoragePermissionStatus.GRANTED
            override suspend fun scanFullSharedStorage(
                largeFileThresholdBytes: Long,
                isPaused: () -> Boolean,
                onProgress: (Int, String) -> Unit
            ): Result<StorageScanResult> = Result.success(
                StorageScanResult(
                    rootName = "Shared Storage",
                    rootUriString = "file:///storage/emulated/0",
                    totalScannedFiles = 60,
                    totalScannedBytes = sampleItems.sumOf { it.sizeBytes },
                    items = sampleItems,
                    largeFilesBytes = 0L,
                    downloadsBytes = sampleItems.sumOf { it.sizeBytes },
                    duplicateRedundantBytes = 0L,
                    temporaryBytes = 0L,
                    scannedAtMillis = 1000L,
                    scanDurationMillis = 250L,
                    scanMode = StorageScanMode.FULL_SHARED_STORAGE,
                    apkBytes = sampleItems.sumOf { it.sizeBytes }
                )
            )
            override suspend fun scanSafDirectory(treeUriString: String, largeFileThresholdBytes: Long, onProgress: (Int, String) -> Unit) =
                Result.failure<StorageScanResult>(IllegalStateException("unused"))
            override suspend fun scanAppOwnTemporaryFiles(): List<ScannableFileItem> = emptyList()
            override suspend fun deleteSelectedFiles(items: List<ScannableFileItem>): CleanupOutcome {
                val results = items.mapIndexed { idx, item ->
                    CleanupItemResult(item.uriString, item.name, item.sizeBytes, deleted = idx == 0, errorReason = if (idx == 0) null else "Locked")
                }
                return CleanupOutcome(
                    deletedCount = 1,
                    failedCount = items.size - 1,
                    freedBytes = items.first().sizeBytes,
                    storageBeforeAvailableBytes = 10_000L,
                    storageAfterAvailableBytes = 10_000L + items.first().sizeBytes,
                    timestampMillis = 2000L,
                    itemResults = results
                )
            }
        }

        val vm = StorageViewModel(fakeMonitor(), repo, fakeSettings(), fakeHistory())
        vm.requestFullDeviceScanOrRationale()

        assertEquals(StorageScanStatus.COMPLETED, vm.uiState.value.scanStatus)
        assertEquals(50, vm.uiState.value.pagedDisplayItems.size)
        assertTrue(vm.uiState.value.hasMoreItems)

        vm.loadMoreItems()
        assertEquals(60, vm.uiState.value.pagedDisplayItems.size)
        assertFalse(vm.uiState.value.hasMoreItems)

        vm.setSortOption(StorageSortOption.SIZE_ASC)
        assertEquals("file_1.apk", vm.uiState.value.pagedDisplayItems.first().name)

        vm.toggleFileSelection("file:///storage/emulated/0/Download/file_1.apk")
        vm.toggleFileSelection("file:///storage/emulated/0/Download/file_2.apk")
        vm.requestCleanupConfirmation()
        vm.confirmAndDeleteSelected()

        assertEquals(1, vm.uiState.value.lastCleanupOutcome?.deletedCount)
        assertEquals(1, vm.uiState.value.lastCleanupOutcome?.failedCount)
        // Only the deleted item is removed; the failed item stays visible
        assertEquals(59, vm.uiState.value.scanResult?.items?.size)
        assertTrue(vm.uiState.value.scanResult?.items?.any { it.name == "file_2.apk" } == true)
    }

    @Test
    fun `cancelScan transitions status cleanly to CANCELLED`() = runTest {
        val repo = object : StorageCleanerRepository {
            override fun hasAllFilesAccess(): Boolean = true
            override fun getStoragePermissionStatus() = StoragePermissionStatus.GRANTED
            override suspend fun scanFullSharedStorage(
                largeFileThresholdBytes: Long,
                isPaused: () -> Boolean,
                onProgress: (Int, String) -> Unit
            ): Result<StorageScanResult> {
                delay(10_000L)
                return Result.failure(IllegalStateException("should be cancelled"))
            }
            override suspend fun scanSafDirectory(treeUriString: String, largeFileThresholdBytes: Long, onProgress: (Int, String) -> Unit) =
                Result.failure<StorageScanResult>(IllegalStateException("unused"))
            override suspend fun scanAppOwnTemporaryFiles(): List<ScannableFileItem> = emptyList()
            override suspend fun deleteSelectedFiles(items: List<ScannableFileItem>) = CleanupOutcome(0, 0, 0, 0, 0, 0)
        }

        val vm = StorageViewModel(fakeMonitor(), repo, fakeSettings(), fakeHistory())
        vm.startFullDeviceScan()
        assertEquals(StorageScanStatus.SCANNING, vm.uiState.value.scanStatus)

        vm.togglePauseScan()
        assertTrue(vm.uiState.value.isPaused)
        assertEquals(StorageScanStatus.PAUSED, vm.uiState.value.scanStatus)

        vm.cancelScan()
        assertEquals(StorageScanStatus.CANCELLED, vm.uiState.value.scanStatus)
        assertFalse(vm.uiState.value.isPaused)
    }
}
