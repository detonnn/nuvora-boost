package com.nuvora.boost.domain.analyzer

import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.ChargingState
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.RecommendationCategory
import com.nuvora.boost.domain.model.RecommendationSeverity
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.ThermalCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceHealthAnalyzerTest {

    private val analyzer = DeviceHealthAnalyzer()
    private val gb = 1024L * 1024L * 1024L
    private val mb = 1024L * 1024L

    @Test
    fun `healthy 4GB RAM and 64GB storage yields high score above 85`() {
        val ram = RamSnapshot(
            totalBytes = 4L * gb,
            availableBytes = 1500L * mb,
            thresholdBytes = 300L * mb,
            isLowMemory = false,
            timestampMillis = 1000L
        )
        val storage = StorageSnapshot(
            totalBytes = 64L * gb,
            availableBytes = 24L * gb,
            timestampMillis = 1000L
        )
        val battery = BatteryThermalSnapshot(
            levelPercent = 78,
            chargingState = ChargingState.DISCHARGING,
            temperatureCelsius = 32.5f,
            voltageMillivolts = 4050,
            batteryHealth = BatteryHealthStatus.GOOD,
            thermalCondition = ThermalCondition.NOMINAL,
            isThermalApiSupported = true,
            isPowerSaveMode = false,
            timestampMillis = 1000L
        )

        val report = analyzer.analyze(ram, storage, battery, PerformanceProfile.BALANCED)

        assertTrue("Expected score >= 85 but was ${report.overallScore}", report.overallScore >= 85)
        assertEquals("Optimal Headroom", report.gradeLabel)
        assertTrue(report.recommendations.isNotEmpty())
        assertTrue(report.recommendations.all { it.explanation.isNotBlank() })
    }

    @Test
    fun `low RAM and low storage and high heat produces critical recommendations and low score`() {
        val ram = RamSnapshot(
            totalBytes = 4L * gb,
            availableBytes = 260L * mb,
            thresholdBytes = 300L * mb,
            isLowMemory = true,
            timestampMillis = 2000L
        )
        val storage = StorageSnapshot(
            totalBytes = 64L * gb,
            availableBytes = 2L * gb, // ~3.1% free
            timestampMillis = 2000L
        )
        val battery = BatteryThermalSnapshot(
            levelPercent = 45,
            chargingState = ChargingState.CHARGING_AC,
            temperatureCelsius = 43.8f,
            voltageMillivolts = 4150,
            batteryHealth = BatteryHealthStatus.GOOD,
            thermalCondition = ThermalCondition.SEVERE,
            isThermalApiSupported = true,
            isPowerSaveMode = false,
            timestampMillis = 2000L
        )

        val report = analyzer.analyze(ram, storage, battery, PerformanceProfile.GAMING)

        assertTrue("Expected score < 40 but was ${report.overallScore}", report.overallScore < 40)
        assertEquals("Action Recommended", report.gradeLabel)
        val categories = report.recommendations.map { it.category }.toSet()
        assertTrue(categories.contains(RecommendationCategory.MEMORY))
        assertTrue(categories.contains(RecommendationCategory.STORAGE))
        assertTrue(categories.contains(RecommendationCategory.THERMAL))
        assertEquals(RecommendationSeverity.CRITICAL, report.recommendations.first().severity)
    }
}
