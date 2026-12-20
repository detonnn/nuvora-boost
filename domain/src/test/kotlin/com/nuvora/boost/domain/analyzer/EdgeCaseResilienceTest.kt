package com.nuvora.boost.domain.analyzer

import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.ChargingState
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.RecommendationActionType
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.ThermalCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeCaseResilienceTest {

    private val analyzer = DeviceHealthAnalyzer()
    private val mb = 1024L * 1024L
    private val gb = 1024L * mb

    @Test
    fun `realme C15 4GB 64GB typical operating state scores predictably across profiles`() {
        // Realme C15 kernel typically exposes ~3,820 MB totalMem after modem/GPU carveout
        // and ~51.5 GB user data partition on 64 GB eMMC
        val ram = RamSnapshot(
            totalBytes = 3_820L * mb,
            availableBytes = 1_120L * mb,
            thresholdBytes = 280L * mb,
            isLowMemory = false,
            timestampMillis = 10_000L
        )
        val storage = StorageSnapshot(
            totalBytes = 51_500L * mb,
            availableBytes = 12_400L * mb,
            timestampMillis = 10_000L
        )
        val battery = BatteryThermalSnapshot(
            levelPercent = 64,
            chargingState = ChargingState.DISCHARGING,
            temperatureCelsius = 35.8f,
            voltageMillivolts = 3960,
            batteryHealth = BatteryHealthStatus.GOOD,
            thermalCondition = ThermalCondition.NOMINAL,
            isThermalApiSupported = true,
            isPowerSaveMode = false,
            timestampMillis = 10_000L
        )

        val dailyReport = analyzer.analyze(ram, storage, battery, PerformanceProfile.DAILY)
        val gamingReport = analyzer.analyze(ram, storage, battery, PerformanceProfile.GAMING)

        assertTrue(dailyReport.overallScore in 75..95)
        assertTrue(gamingReport.overallScore in 70..95)
        // Gaming mode adds pre-session gaming readiness checklist
        assertTrue(gamingReport.recommendations.any { it.actionType == RecommendationActionType.OPEN_GAMING_MODE })
    }

    @Test
    fun `zero-byte or unavailable system sensor values never divide by zero or crash`() {
        val zeroRam = RamSnapshot(0L, 0L, 0L, false, 0L)
        val zeroStorage = StorageSnapshot(0L, 0L, 0L)
        val unknownBattery = BatteryThermalSnapshot(
            levelPercent = 0,
            chargingState = ChargingState.UNKNOWN,
            temperatureCelsius = 0f,
            voltageMillivolts = null,
            batteryHealth = BatteryHealthStatus.UNKNOWN,
            thermalCondition = ThermalCondition.UNKNOWN,
            isThermalApiSupported = false,
            isPowerSaveMode = false,
            timestampMillis = 0L
        )

        val report = analyzer.analyze(zeroRam, zeroStorage, unknownBattery)
        assertEquals(0f, zeroRam.usagePercent, 0.01f)
        assertEquals(0f, zeroStorage.usagePercent, 0.01f)
        assertTrue(report.overallScore in 0..100)
    }

    @Test
    fun `low battery without power save recommends native Android Battery Saver`() {
        val ram = RamSnapshot(4L * gb, 1_500L * mb, 300L * mb, false, 1L)
        val storage = StorageSnapshot(64L * gb, 20L * gb, 1L)
        val lowBattery = BatteryThermalSnapshot(
            levelPercent = 14,
            chargingState = ChargingState.DISCHARGING,
            temperatureCelsius = 33.0f,
            voltageMillivolts = 3680,
            batteryHealth = BatteryHealthStatus.DEAD,
            thermalCondition = ThermalCondition.NOMINAL,
            isThermalApiSupported = false,
            isPowerSaveMode = false,
            timestampMillis = 1L
        )

        val report = analyzer.analyze(ram, storage, lowBattery)
        assertTrue(report.recommendations.any { it.id == "battery_saver_prompt" })
        assertTrue(report.recommendations.any { it.id == "battery_health_alert" })
    }
}
