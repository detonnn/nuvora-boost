package com.nuvora.boost.data.device

import android.Manifest
import android.app.ActivityManager
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import androidx.core.content.ContextCompat
import com.nuvora.boost.domain.device.DeviceProfileClassifier
import com.nuvora.boost.domain.device.UniversalDeviceProfile

/**
 * Centralized universal Android device profile reader using only documented Android APIs.
 * Works across Samsung, Xiaomi/Redmi/POCO, OPPO, realme, vivo/iQOO, OnePlus, Pixel, and AOSP.
 */
class AndroidDeviceProfileProvider(
    private val appContext: Context
) {
    fun capture(): UniversalDeviceProfile {
        val sdkInt = Build.VERSION.SDK_INT
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val model = Build.MODEL.orEmpty()
        val deviceName = Build.DEVICE.orEmpty()
        val oemFamily = DeviceProfileClassifier.detectOemFamily(manufacturer, brand)

        val memInfo = ActivityManager.MemoryInfo()
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.getMemoryInfo(memInfo)

        val stat = runCatching { StatFs(Environment.getDataDirectory().absolutePath) }.getOrNull()
        val totalStorage = stat?.totalBytes?.coerceAtLeast(0L) ?: 0L
        val availStorage = stat?.availableBytes?.coerceAtLeast(0L) ?: 0L

        val config = appContext.resources.configuration
        val metrics = appContext.resources.displayMetrics
        val memoryTier = DeviceProfileClassifier.classifyMemoryTier(memInfo.totalMem.coerceAtLeast(0L))
        val formFactor = DeviceProfileClassifier.classifyScreenFormFactor(
            smallestWidthDp = config.smallestScreenWidthDp,
            widthDp = config.screenWidthDp
        )

        val hasAllFiles = if (sdkInt >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else false
        val hasLegacyStorage = ContextCompat.checkSelfPermission(
            appContext, Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                appContext, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED

        val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        val hasUsageStats = appOps?.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName
        ) == AppOpsManager.MODE_ALLOWED

        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val hasThermalHal = runCatching { pm?.currentThermalStatus != null }.getOrDefault(false)

        val batteryIntent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val hasBatteryTemp = rawTemp != Int.MIN_VALUE && rawTemp > 0

        val capabilities = DeviceProfileClassifier.evaluateCapabilities(
            sdkInt = sdkInt,
            hasAllFilesAccess = hasAllFiles,
            hasLegacyStoragePermission = hasLegacyStorage,
            hasUsageStatsPermission = hasUsageStats,
            hasThermalHal = hasThermalHal,
            hasBatteryTempSensor = hasBatteryTemp
        )

        val processorLabel = if (sdkInt >= Build.VERSION_CODES.S && !Build.SOC_MODEL.isNullOrBlank()) {
            Build.SOC_MODEL
        } else {
            Build.HARDWARE.orEmpty().ifBlank { "Unknown SoC" }
        }

        return UniversalDeviceProfile(
            manufacturer = manufacturer,
            brand = brand,
            model = model,
            deviceName = deviceName,
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = sdkInt,
            oemFamily = oemFamily,
            totalRamBytes = memInfo.totalMem.coerceAtLeast(0L),
            availableRamBytes = memInfo.availMem.coerceAtLeast(0L),
            totalStorageBytes = totalStorage,
            availableStorageBytes = availStorage,
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" },
            processorInfo = processorLabel,
            cpuCoreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            batteryCapacityMah = null, // Not exposed by standard Android public APIs
            screenWidthDp = config.screenWidthDp,
            screenHeightDp = config.screenHeightDp,
            smallestWidthDp = config.smallestScreenWidthDp,
            densityDpi = metrics.densityDpi,
            memoryTier = memoryTier,
            formFactor = formFactor,
            capabilities = capabilities
        )
    }
}
