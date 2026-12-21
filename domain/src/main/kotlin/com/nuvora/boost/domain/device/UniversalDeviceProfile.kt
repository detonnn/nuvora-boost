package com.nuvora.boost.domain.device

import java.util.Locale

enum class OemSkinFamily(val displayName: String) {
    SAMSUNG_ONE_UI("Samsung One UI"),
    XIAOMI_HYPEROS_MIUI("Xiaomi HyperOS / MIUI"),
    OPPO_COLOROS("OPPO ColorOS"),
    REALME_UI("realme UI"),
    VIVO_FUNTOUCH_ORIGIN("vivo Funtouch / OriginOS"),
    ONEPLUS_OXYGENOS("OnePlus OxygenOS"),
    GOOGLE_PIXEL("Google Pixel"),
    GENERIC_AOSP("Android (AOSP / OEM)")
}

enum class DeviceMemoryTier(
    val label: String,
    val recommendedMaxScanFiles: Int,
    val recommendedHashConcurrency: Int,
    val recommendedCacheEntries: Int
) {
    LOW_RAM("Low-RAM (<= 3.5 GB)", 6_000, 1, 1_000),
    ENTRY("Entry (4 GB class)", 10_000, 2, 2_000),
    MID_RANGE("Mid-Range (6–8 GB class)", 20_000, 3, 4_000),
    FLAGSHIP("Flagship (12+ GB class)", 35_000, 4, 8_000)
}

enum class ScreenFormFactor(val label: String) {
    COMPACT_PHONE("Compact Phone"),
    STANDARD_PHONE("Standard Phone"),
    LARGE_PHONE("Large Phone"),
    TABLET_OR_FOLDABLE("Tablet / Foldable")
}

enum class FeatureSupportStatus(val label: String) {
    SUPPORTED("Supported"),
    PARTIALLY_SUPPORTED("Partially Supported"),
    PERMISSION_REQUIRED("Permission Required"),
    UNSUPPORTED("Unsupported")
}

enum class NuvoraFeatureKey(val label: String) {
    FULL_SHARED_STORAGE_SCAN("Full Shared-Storage Scan"),
    SAF_FOLDER_SCAN("SAF Folder Scan"),
    APP_STORAGE_STATS("Per-App Storage Stats"),
    APP_USAGE_STATS("App Usage Duration"),
    THERMAL_HAL("Hardware Thermal HAL"),
    BATTERY_TEMPERATURE("Battery Thermistor"),
    GROQ_AI_ASSISTANT("Optional Groq AI Assistant")
}

data class FeatureCapability(
    val feature: NuvoraFeatureKey,
    val status: FeatureSupportStatus,
    val reason: String
)

data class UniversalDeviceProfile(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val deviceName: String,
    val androidVersion: String,
    val sdkInt: Int,
    val oemFamily: OemSkinFamily,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val totalStorageBytes: Long,
    val availableStorageBytes: Long,
    val primaryAbi: String,
    val processorInfo: String,
    val cpuCoreCount: Int,
    val batteryCapacityMah: Int?,
    val screenWidthDp: Int,
    val screenHeightDp: Int,
    val smallestWidthDp: Int,
    val densityDpi: Int,
    val memoryTier: DeviceMemoryTier,
    val formFactor: ScreenFormFactor,
    val capabilities: List<FeatureCapability>
) {
    val displayTitle: String
        get() = listOf(manufacturer.trim(), model.trim()).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "Android Device" }
}

object DeviceProfileClassifier {

    private const val GB = 1024L * 1024L * 1024L

    fun detectOemFamily(manufacturer: String, brand: String): OemSkinFamily {
        val m = manufacturer.lowercase(Locale.US)
        val b = brand.lowercase(Locale.US)
        return when {
            m.contains("samsung") || b.contains("samsung") -> OemSkinFamily.SAMSUNG_ONE_UI
            m.contains("xiaomi") || b.contains("xiaomi") || b.contains("redmi") || b.contains("poco") -> OemSkinFamily.XIAOMI_HYPEROS_MIUI
            m.contains("realme") || b.contains("realme") -> OemSkinFamily.REALME_UI
            m.contains("oneplus") || b.contains("oneplus") -> OemSkinFamily.ONEPLUS_OXYGENOS
            m.contains("oppo") || b.contains("oppo") -> OemSkinFamily.OPPO_COLOROS
            m.contains("vivo") || b.contains("vivo") || b.contains("iqoo") -> OemSkinFamily.VIVO_FUNTOUCH_ORIGIN
            m.contains("google") || b.contains("google") -> OemSkinFamily.GOOGLE_PIXEL
            else -> OemSkinFamily.GENERIC_AOSP
        }
    }

    fun classifyMemoryTier(totalRamBytes: Long): DeviceMemoryTier = when {
        totalRamBytes <= 0L -> DeviceMemoryTier.ENTRY
        totalRamBytes < (3.4 * GB).toLong() -> DeviceMemoryTier.LOW_RAM
        totalRamBytes < (5.0 * GB).toLong() -> DeviceMemoryTier.ENTRY
        totalRamBytes < (9.0 * GB).toLong() -> DeviceMemoryTier.MID_RANGE
        else -> DeviceMemoryTier.FLAGSHIP
    }

    fun classifyScreenFormFactor(smallestWidthDp: Int, widthDp: Int): ScreenFormFactor = when {
        smallestWidthDp >= 600 -> ScreenFormFactor.TABLET_OR_FOLDABLE
        widthDp >= 430 -> ScreenFormFactor.LARGE_PHONE
        widthDp in 1..349 -> ScreenFormFactor.COMPACT_PHONE
        else -> ScreenFormFactor.STANDARD_PHONE
    }

    /**
     * Computes an honest capability matrix for the current Android API level & permissions.
     * Never relies on undocumented OEM APIs.
     */
    fun evaluateCapabilities(
        sdkInt: Int,
        hasAllFilesAccess: Boolean,
        hasLegacyStoragePermission: Boolean,
        hasUsageStatsPermission: Boolean,
        hasThermalHal: Boolean,
        hasBatteryTempSensor: Boolean
    ): List<FeatureCapability> {
        val sharedStorageCap = when {
            sdkInt >= 30 && hasAllFilesAccess -> FeatureCapability(
                NuvoraFeatureKey.FULL_SHARED_STORAGE_SCAN,
                FeatureSupportStatus.SUPPORTED,
                "All Files Access granted (Android 11+). Android/data and Android/obb remain OS-protected."
            )
            sdkInt >= 30 -> FeatureCapability(
                NuvoraFeatureKey.FULL_SHARED_STORAGE_SCAN,
                FeatureSupportStatus.PERMISSION_REQUIRED,
                "Grant All Files Access in Settings or use SAF folder fallback."
            )
            sdkInt == 29 && hasLegacyStoragePermission -> FeatureCapability(
                NuvoraFeatureKey.FULL_SHARED_STORAGE_SCAN,
                FeatureSupportStatus.PARTIALLY_SUPPORTED,
                "Legacy shared-storage access granted (Android 10 / API 29)."
            )
            sdkInt == 29 -> FeatureCapability(
                NuvoraFeatureKey.FULL_SHARED_STORAGE_SCAN,
                FeatureSupportStatus.PERMISSION_REQUIRED,
                "Storage permission required on Android 10 (API 29)."
            )
            else -> FeatureCapability(
                NuvoraFeatureKey.FULL_SHARED_STORAGE_SCAN,
                FeatureSupportStatus.UNSUPPORTED,
                "API level below minimum supported (API 29)."
            )
        }

        val appStatsCap = if (hasUsageStatsPermission) {
            FeatureCapability(
                NuvoraFeatureKey.APP_STORAGE_STATS,
                FeatureSupportStatus.SUPPORTED,
                "StorageStatsManager authorized via Usage Access."
            )
        } else {
            FeatureCapability(
                NuvoraFeatureKey.APP_STORAGE_STATS,
                FeatureSupportStatus.PERMISSION_REQUIRED,
                "Grant Usage Access for measured app/data/cache sizes; APK size remains available."
            )
        }

        val usageCap = if (hasUsageStatsPermission) {
            FeatureCapability(NuvoraFeatureKey.APP_USAGE_STATS, FeatureSupportStatus.SUPPORTED, "Usage Access granted.")
        } else {
            FeatureCapability(NuvoraFeatureKey.APP_USAGE_STATS, FeatureSupportStatus.PERMISSION_REQUIRED, "Optional Usage Access required.")
        }

        return listOf(
            sharedStorageCap,
            FeatureCapability(NuvoraFeatureKey.SAF_FOLDER_SCAN, FeatureSupportStatus.SUPPORTED, "Standard Android Storage Access Framework."),
            appStatsCap,
            usageCap,
            FeatureCapability(
                NuvoraFeatureKey.THERMAL_HAL,
                if (hasThermalHal) FeatureSupportStatus.SUPPORTED else FeatureSupportStatus.PARTIALLY_SUPPORTED,
                if (hasThermalHal) "PowerManager thermal status available." else "Fallback to battery temperature sensor."
            ),
            FeatureCapability(
                NuvoraFeatureKey.BATTERY_TEMPERATURE,
                if (hasBatteryTempSensor) FeatureSupportStatus.SUPPORTED else FeatureSupportStatus.UNSUPPORTED,
                if (hasBatteryTempSensor) "BatteryManager thermistor reported." else "Sensor not reported by OEM firmware."
            ),
            FeatureCapability(
                NuvoraFeatureKey.GROQ_AI_ASSISTANT,
                FeatureSupportStatus.SUPPORTED,
                "Optional opt-in AI using Keystore-encrypted API key and sanitized metadata."
            )
        )
    }
}
