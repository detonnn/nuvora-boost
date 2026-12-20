package com.nuvora.boost.domain.model

enum class StorageFileCategory(val label: String) {
    LARGE_FILE("Large File"),
    DOWNLOAD("Downloads"),
    DUPLICATE("Duplicate"),
    TEMPORARY("Temporary / Residual")
}

data class ScannableFileItem(
    val uriString: String,
    val name: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val mimeType: String?,
    val categories: Set<StorageFileCategory>,
    val duplicateGroupHash: String? = null
)

data class StorageScanResult(
    val rootName: String,
    val rootUriString: String,
    val totalScannedFiles: Int,
    val totalScannedBytes: Long,
    val items: List<ScannableFileItem>,
    val largeFilesBytes: Long,
    val downloadsBytes: Long,
    val duplicateRedundantBytes: Long,
    val temporaryBytes: Long,
    val scannedAtMillis: Long
)

data class CleanupOutcome(
    val deletedCount: Int,
    val failedCount: Int,
    val freedBytes: Long,
    val storageBeforeAvailableBytes: Long,
    val storageAfterAvailableBytes: Long,
    val timestampMillis: Long
)

data class InstalledAppItem(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val isSystemApp: Boolean,
    val apkSizeBytes: Long,
    val totalAuthorizedSizeBytes: Long?,
    val cacheSizeBytes: Long?,
    val lastTimeUsedMillis: Long?,
    val foregroundTimeLast7DaysMillis: Long?,
    val firstInstallTimeMillis: Long,
    val lastUpdateTimeMillis: Long
)

enum class HistoryEventType(val label: String) {
    DEVICE_SCAN("Diagnostic Scan"),
    SAFE_OPTIMIZE("Safe Optimization"),
    STORAGE_CLEANUP("Storage Cleanup"),
    PROFILE_CHANGE("Profile Switch")
}

data class HistoryRecord(
    val id: Long = 0L,
    val timestampMillis: Long,
    val eventType: HistoryEventType,
    val healthScore: Int,
    val availableRamBytes: Long,
    val availableStorageBytes: Long,
    val storageDeltaBytes: Long,
    val batteryTempCelsius: Float,
    val summary: String,
    val recommendationsSnapshot: List<String>
)

data class UserSettings(
    val activeProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val lastScanTimestampMillis: Long? = null,
    val lastOptimizeTimestampMillis: Long? = null,
    val safTreeUriString: String? = null,
    val largeFileThresholdMb: Int = 50,
    val thermalAlertCelsius: Float = 40.0f,
    val showSystemAppsByDefault: Boolean = false
)

data class SafeOptimizationResult(
    val reportAfter: DeviceHealthReport,
    val ownCacheTrimmedBytes: Long,
    val availableRamBeforeBytes: Long,
    val availableRamAfterBytes: Long,
    val availableStorageBeforeBytes: Long,
    val availableStorageAfterBytes: Long,
    val prioritizedActions: List<Recommendation>,
    val timestampMillis: Long
)
