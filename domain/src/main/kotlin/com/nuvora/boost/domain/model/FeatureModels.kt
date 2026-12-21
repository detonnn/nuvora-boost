package com.nuvora.boost.domain.model

enum class StorageFileCategory(val label: String) {
    LARGE_FILE("Large File"),
    DOWNLOAD("Downloads"),
    OLD_DOWNLOAD("Old Download"),
    DUPLICATE("Duplicate"),
    TEMPORARY("Temporary"),
    APK_INSTALLER("APK Installer"),
    ARCHIVE("Archive"),
    DOCUMENT("Document"),
    EMPTY_DIRECTORY("Empty Folder"),
    APP_RESIDUAL("App Residual"),
    AUDIO_DOWNLOADED("Downloaded Audio"),
    AUDIO_DUPLICATE("Duplicate Audio"),
    AUDIO_OLD_DOWNLOAD("Old Audio"),
    AUDIO_TEMPORARY("Temp Audio"),
    AUDIO_UNKNOWN("Unknown Audio"),
    AUDIO_OTHER("Audio"),
    OTHER("Other")
}

enum class StoragePermissionStatus(val label: String) {
    GRANTED("All Files Access Granted"),
    DENIED("Access Required"),
    LIMITED_FALLBACK("SAF Folder Fallback"),
    LEGACY_REQUIRED("Storage Permission Required (Android 10)")
}

enum class StorageScanMode(val label: String) {
    FULL_SHARED_STORAGE("Full Shared Storage"),
    SAF_FOLDER("Selected Folder (SAF)"),
    APP_CACHE_ONLY("App Cache Only")
}

enum class StorageSortOption(val label: String) {
    SIZE_DESC("Largest First"),
    SIZE_ASC("Smallest First"),
    DATE_DESC("Newest First"),
    DATE_ASC("Oldest First"),
    TYPE("File Type")
}

enum class StorageScanStatus {
    IDLE,
    SCANNING,
    PAUSED,
    COMPLETED,
    CANCELLED,
    ERROR
}

data class InaccessibleLocationInfo(
    val path: String,
    val reason: String
)

data class ScannableFileItem(
    val uriString: String,
    val name: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val mimeType: String?,
    val categories: Set<StorageFileCategory>,
    val duplicateGroupHash: String? = null,
    val isDirectory: Boolean = false,
    val classificationReason: String = "",
    val fileExtension: String = "",
    val sha256Hash: String? = null,
    val fileId: String = "",
    val parentPath: String = ""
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
    val scannedAtMillis: Long,
    val scanDurationMillis: Long = 0L,
    val scanMode: StorageScanMode = StorageScanMode.SAF_FOLDER,
    val excludedMediaCount: Int = 0,
    val excludedSystemCount: Int = 0,
    val emptyDirectoriesCount: Int = 0,
    val apkBytes: Long = 0L,
    val archiveBytes: Long = 0L,
    val documentsBytes: Long = 0L,
    val residualBytes: Long = 0L,
    val audioBytes: Long = 0L,
    val audioCount: Int = 0,
    val inaccessibleLocations: List<InaccessibleLocationInfo> = emptyList(),
    val wasCancelled: Boolean = false,
    val scanLimitReached: Boolean = false,
    val directoriesInspected: Int = 0,
    val directoriesSkipped: Int = 0,
    val scanErrors: List<String> = emptyList()
)

data class StorageVolumeInfo(
    val description: String,
    val state: String,
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val totalBytes: Long?,
    val availableBytes: Long?
)

data class SystemStorageOverview(
    val totalBytes: Long,
    val usedBytes: Long,
    val availableBytes: Long,
    val ownCacheBytes: Long,
    val volumes: List<StorageVolumeInfo>,
    val readOnlyNote: String = "System partitions, Android/data, and Android/obb are read-only and never modified."
)

data class CleanupItemResult(
    val uriString: String,
    val name: String,
    val sizeBytes: Long,
    val deleted: Boolean,
    val errorReason: String? = null
)

data class CleanupOutcome(
    val deletedCount: Int,
    val failedCount: Int,
    val freedBytes: Long,
    val storageBeforeAvailableBytes: Long,
    val storageAfterAvailableBytes: Long,
    val timestampMillis: Long,
    val itemResults: List<CleanupItemResult> = emptyList()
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

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class UserSettings(
    val activeProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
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
