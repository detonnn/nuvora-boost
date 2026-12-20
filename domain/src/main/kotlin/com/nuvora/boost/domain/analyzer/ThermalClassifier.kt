package com.nuvora.boost.domain.analyzer

import com.nuvora.boost.domain.model.ThermalCondition

/** Pure, unit-testable thermal mapping. Status ints mirror PowerManager.THERMAL_STATUS_*. */
object ThermalClassifier {
    const val STATUS_NONE = 0
    const val STATUS_LIGHT = 1
    const val STATUS_MODERATE = 2
    const val STATUS_SEVERE = 3
    const val STATUS_CRITICAL = 4
    const val STATUS_EMERGENCY = 5
    const val STATUS_SHUTDOWN = 6

    fun fromTemperature(tempCelsius: Float): ThermalCondition = when {
        tempCelsius <= 0f -> ThermalCondition.UNKNOWN
        tempCelsius < 37.5f -> ThermalCondition.NOMINAL
        tempCelsius < 40.0f -> ThermalCondition.LIGHT
        tempCelsius < 42.5f -> ThermalCondition.MODERATE
        tempCelsius < 45.0f -> ThermalCondition.SEVERE
        else -> ThermalCondition.CRITICAL
    }

    /**
     * Some OEM HALs always report NONE. If the battery sensor says the device is hot (>= 42C),
     * trust the sensor rather than hiding the heat.
     */
    fun fromSystemStatus(status: Int, batteryTempCelsius: Float): ThermalCondition = when (status) {
        STATUS_NONE ->
            if (batteryTempCelsius >= 42.0f) fromTemperature(batteryTempCelsius) else ThermalCondition.NOMINAL
        STATUS_LIGHT -> ThermalCondition.LIGHT
        STATUS_MODERATE -> ThermalCondition.MODERATE
        STATUS_SEVERE -> ThermalCondition.SEVERE
        STATUS_CRITICAL -> ThermalCondition.CRITICAL
        STATUS_EMERGENCY, STATUS_SHUTDOWN -> ThermalCondition.EMERGENCY
        else -> fromTemperature(batteryTempCelsius)
    }
}
