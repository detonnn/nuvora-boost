package com.nuvora.boost.domain.model

enum class ThermalCondition(val label: String, val severityLevel: Int) {
    NOMINAL("Nominal", 0),
    LIGHT("Light Warmth", 1),
    MODERATE("Moderate", 2),
    SEVERE("Severe Heat", 3),
    CRITICAL("Critical", 4),
    EMERGENCY("Emergency", 5),
    UNKNOWN("Unavailable", 0)
}

enum class ChargingState(val label: String) {
    CHARGING_AC("Charging (AC)"),
    CHARGING_USB("Charging (USB)"),
    CHARGING_WIRELESS("Charging (Wireless)"),
    DISCHARGING("Discharging"),
    FULL("Full"),
    NOT_CHARGING("Not Charging"),
    UNKNOWN("Unknown")
}

enum class BatteryHealthStatus(val label: String) {
    GOOD("Good"),
    OVERHEAT("Overheat"),
    DEAD("Degraded / Dead"),
    OVER_VOLTAGE("Over Voltage"),
    COLD("Cold"),
    UNSPECIFIED_FAILURE("Failure Reported"),
    UNKNOWN("Unavailable")
}

data class DeviceHardwareInfo(
    val manufacturer: String,
    val model: String,
    val deviceCode: String,
    val androidRelease: String,
    val sdkInt: Int,
    val securityPatch: String?,
    val processorInfo: String,
    val cpuCores: Int,
    val maxCpuFreqMhz: Int?,
    val supportedAbis: List<String>
) {
    val displayName: String
        get() = if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model".trim()
        }
}

data class RamSnapshot(
    val totalBytes: Long,
    val availableBytes: Long,
    val thresholdBytes: Long,
    val isLowMemory: Boolean,
    val timestampMillis: Long
) {
    val usedBytes: Long
        get() = (totalBytes - availableBytes).coerceAtLeast(0L)

    val usagePercent: Float
        get() = if (totalBytes > 0L) {
            ((usedBytes.toDouble() / totalBytes.toDouble()) * 100.0).toFloat().coerceIn(0f, 100f)
        } else {
            0f
        }

    val availablePercent: Float
        get() = (100f - usagePercent).coerceIn(0f, 100f)
}

data class StorageSnapshot(
    val totalBytes: Long,
    val availableBytes: Long,
    val timestampMillis: Long
) {
    val usedBytes: Long
        get() = (totalBytes - availableBytes).coerceAtLeast(0L)

    val usagePercent: Float
        get() = if (totalBytes > 0L) {
            ((usedBytes.toDouble() / totalBytes.toDouble()) * 100.0).toFloat().coerceIn(0f, 100f)
        } else {
            0f
        }

    val availablePercent: Float
        get() = (100f - usagePercent).coerceIn(0f, 100f)
}

data class BatteryThermalSnapshot(
    val levelPercent: Int,
    val chargingState: ChargingState,
    val temperatureCelsius: Float,
    val voltageMillivolts: Int?,
    val batteryHealth: BatteryHealthStatus,
    val thermalCondition: ThermalCondition,
    val isThermalApiSupported: Boolean,
    val isPowerSaveMode: Boolean,
    val timestampMillis: Long
) {
    val isCharging: Boolean
        get() = chargingState == ChargingState.CHARGING_AC ||
            chargingState == ChargingState.CHARGING_USB ||
            chargingState == ChargingState.CHARGING_WIRELESS
}
