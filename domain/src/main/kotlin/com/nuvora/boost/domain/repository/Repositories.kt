package com.nuvora.boost.domain.repository

import com.nuvora.boost.domain.agent.AgentActionPlan
import com.nuvora.boost.domain.agent.AgentBatchExecutionReport
import com.nuvora.boost.domain.agent.AgentRollbackRecord
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.CleanupOutcome
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.InstalledAppItem
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.SafeOptimizationResult
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StoragePermissionStatus
import com.nuvora.boost.domain.model.StorageScanResult
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.SystemSnapshot
import com.nuvora.boost.domain.model.SystemStorageOverview
import com.nuvora.boost.domain.model.ThemeMode
import com.nuvora.boost.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow

interface DeviceMonitorRepository {
    fun getHardwareInfo(): DeviceHardwareInfo
    suspend fun captureRamSnapshot(): RamSnapshot
    suspend fun captureStorageSnapshot(): StorageSnapshot
    suspend fun captureBatteryThermalSnapshot(): BatteryThermalSnapshot
    suspend fun captureSystemSnapshot(profile: PerformanceProfile): SystemSnapshot
    fun observeLiveSystemSnapshot(intervalMillis: Long, profile: PerformanceProfile): Flow<SystemSnapshot>
    fun observeLiveRam(intervalMillis: Long): Flow<RamSnapshot>
    fun observeLiveBatteryThermal(intervalMillis: Long): Flow<BatteryThermalSnapshot>
    suspend fun runSafeOptimization(profile: PerformanceProfile): SafeOptimizationResult
}

interface SettingsRepository {
    val settingsFlow: Flow<UserSettings>
    suspend fun getSettings(): UserSettings
    suspend fun setActiveProfile(profile: PerformanceProfile)
    suspend fun setThemeMode(mode: ThemeMode) {}
    suspend fun recordLastScanTimestamp(timestampMillis: Long)
    suspend fun recordLastOptimizeTimestamp(timestampMillis: Long)
    suspend fun setSafTreeUri(uriString: String?)
    suspend fun setLargeFileThresholdMb(megabytes: Int)
    suspend fun setThermalAlertCelsius(celsius: Float)
    suspend fun setShowSystemAppsByDefault(show: Boolean)
}

interface StorageCleanerRepository {
    fun hasAllFilesAccess(): Boolean = false

    fun getStoragePermissionStatus(): StoragePermissionStatus = StoragePermissionStatus.LIMITED_FALLBACK

    suspend fun scanFullSharedStorage(
        largeFileThresholdBytes: Long,
        isPaused: () -> Boolean = { false },
        onProgress: (scannedCount: Int, currentName: String) -> Unit = { _, _ -> }
    ): Result<StorageScanResult> = Result.failure(
        UnsupportedOperationException("Full shared-storage scan is not supported by this repository.")
    )

    suspend fun scanSafDirectory(
        treeUriString: String,
        largeFileThresholdBytes: Long,
        onProgress: (scannedCount: Int, currentName: String) -> Unit = { _, _ -> }
    ): Result<StorageScanResult>

    suspend fun scanAppOwnTemporaryFiles(): List<ScannableFileItem>

    suspend fun deleteSelectedFiles(items: List<ScannableFileItem>): CleanupOutcome

    suspend fun inspectSystemStorage(): SystemStorageOverview? = null

    suspend fun executeAgentPlan(
        plan: AgentActionPlan,
        authoritativeScan: StorageScanResult
    ): AgentBatchExecutionReport = AgentBatchExecutionReport(
        planId = plan.planId,
        planTitle = plan.title,
        succeededCount = 0,
        failedCount = plan.actions.size,
        freedBytes = 0L,
        results = emptyList(),
        rollbackRecords = emptyList(),
        executedAtMillis = System.currentTimeMillis()
    )

    suspend fun undoAgentRollback(records: List<AgentRollbackRecord>): Pair<Int, Int> = 0 to records.size

    fun clearMetadataCache() {}
}

interface AppManagerRepository {
    fun hasUsageStatsPermission(): Boolean
    suspend fun getInstalledApps(
        includeSystemApps: Boolean,
        forceRefresh: Boolean = false,
        maxCacheAgeMillis: Long = 60_000L
    ): List<InstalledAppItem>
    suspend fun getOwnCacheSizeBytes(): Long = 0L
    suspend fun clearOwnCache(): Long = 0L
    fun invalidateCache() {}
}

interface HistoryRepository {
    fun observeHistory(): Flow<List<HistoryRecord>>
    suspend fun addRecord(record: HistoryRecord)
    suspend fun deleteRecord(id: Long)
    suspend fun clearAllHistory()
}
