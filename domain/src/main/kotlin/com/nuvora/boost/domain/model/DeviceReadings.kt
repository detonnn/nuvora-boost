package com.nuvora.boost.domain.model

/**
 * Raw battery reading from BatteryManager / ACTION_BATTERY_CHANGED.
 * temperatureCelsius == 0f means "not reported by this device".
 */
data class BatteryReading(
    val levelPercent: Int,
    val chargingState: ChargingState,
    val temperatureCelsius: Float,
    val voltageMillivolts: Int?,
    val health: BatteryHealthStatus,
    val isPowerSaveMode: Boolean,
    val timestampMillis: Long
)

/** Thermal state; isApiSupported=false means the value was derived from the battery sensor. */
data class ThermalReading(
    val condition: ThermalCondition,
    val isApiSupported: Boolean
)
