package com.nuvora.boost.domain.analyzer

import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.DeviceHealthReport
import com.nuvora.boost.domain.model.HealthComponentScores
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.Recommendation
import com.nuvora.boost.domain.model.RecommendationActionType
import com.nuvora.boost.domain.model.RecommendationCategory
import com.nuvora.boost.domain.model.RecommendationSeverity
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.ThermalCondition
import kotlin.math.roundToInt

/**
 * Transparent, deterministic diagnostic analyzer calibrated for 4 GB RAM / 64 GB eMMC devices
 * such as the Realme C15 (MediaTek Helio G35).
 *
 * NOTE: Scores represent practical operating headroom (0-100), NOT a hardware benchmark.
 */
class DeviceHealthAnalyzer {

    fun analyze(
        ram: RamSnapshot,
        storage: StorageSnapshot,
        batteryThermal: BatteryThermalSnapshot,
        profile: PerformanceProfile = PerformanceProfile.BALANCED,
        recentActiveAppsCount: Int? = null,
        analyzedAtMillis: Long = System.currentTimeMillis()
    ): DeviceHealthReport {
        val ramScore = computeRamScore(ram, profile)
        val storageScore = computeStorageScore(storage)
        val thermalScore = computeThermalScore(batteryThermal, profile)
        val workloadScore = computeWorkloadScore(ram, batteryThermal, recentActiveAppsCount)

        // Weighted practical usability index:
        // 30% RAM availability + 30% Storage headroom + 25% Thermal status + 15% Background workload
        val weighted = (ramScore * 0.30) +
            (storageScore * 0.30) +
            (thermalScore * 0.25) +
            (workloadScore * 0.15)
        val overallScore = weighted.roundToInt().coerceIn(0, 100)

        val gradeLabel = when {
            overallScore >= 85 -> "Optimal Headroom"
            overallScore >= 70 -> "Good Condition"
            overallScore >= 52 -> "Moderate Pressure"
            else -> "Action Recommended"
        }

        val components = HealthComponentScores(
            ramAvailabilityScore = ramScore,
            storageHeadroomScore = storageScore,
            thermalStatusScore = thermalScore,
            backgroundWorkloadScore = workloadScore,
            ramExplanation = buildRamExplanation(ram),
            storageExplanation = buildStorageExplanation(storage),
            thermalExplanation = buildThermalExplanation(batteryThermal),
            workloadExplanation = buildWorkloadExplanation(ram, recentActiveAppsCount)
        )

        val recommendations = buildRecommendations(
            ram = ram,
            storage = storage,
            batteryThermal = batteryThermal,
            profile = profile,
            ramScore = ramScore,
            storageScore = storageScore,
            thermalScore = thermalScore
        )

        return DeviceHealthReport(
            overallScore = overallScore,
            gradeLabel = gradeLabel,
            components = components,
            recommendations = recommendations,
            activeProfile = profile,
            analyzedAtMillis = analyzedAtMillis
        )
    }

    private fun computeRamScore(ram: RamSnapshot, profile: PerformanceProfile): Int {
        if (ram.totalBytes <= 0L) return 50
        if (ram.isLowMemory) return 22

        val availPercent = ram.availablePercent
        val availMb = ram.availableBytes / (1024L * 1024L)
        // On a 4 GB device (~3.7-3.9 GB kernel-visible RAM), >= 1.2 GB free is very healthy,
        // 750 MB - 1.2 GB is normal Android caching, < 550 MB triggers frequent LMK swaps.
        val baseScore = when {
            availMb >= 1400L || availPercent >= 38f -> 95
            availMb >= 1050L || availPercent >= 28f -> 84
            availMb >= 750L || availPercent >= 20f -> 72
            availMb >= 550L || availPercent >= 15f -> 56
            availMb >= 400L -> 40
            else -> 28
        }
        val profilePenalty = if (ram.usagePercent >= profile.ramWarningPercent) 8 else 0
        return (baseScore - profilePenalty).coerceIn(10, 100)
    }

    private fun computeStorageScore(storage: StorageSnapshot): Int {
        if (storage.totalBytes <= 0L) return 50
        val freePercent = storage.availablePercent
        val freeGb = storage.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)

        // eMMC 5.1 flash write performance drops noticeably when free space falls under 10-12% (< 6 GB on 64 GB)
        return when {
            freePercent >= 30f && freeGb >= 12.0 -> 96
            freePercent >= 20f && freeGb >= 8.0 -> 86
            freePercent >= 15f && freeGb >= 5.5 -> 74
            freePercent >= 10f && freeGb >= 3.5 -> 55
            freePercent >= 6f && freeGb >= 2.0 -> 36
            else -> 18
        }
    }

    private fun computeThermalScore(bt: BatteryThermalSnapshot, profile: PerformanceProfile): Int {
        val temp = bt.temperatureCelsius
        val tempScore = when {
            temp <= 34.0f -> 96
            temp <= 37.0f -> 88
            temp <= profile.thermalWarningCelsius -> 76
            temp <= 41.5f -> 58
            temp <= 44.0f -> 36
            else -> 18
        }

        val halScore = when (bt.thermalCondition) {
            ThermalCondition.NOMINAL, ThermalCondition.UNKNOWN -> 96
            ThermalCondition.LIGHT -> 82
            ThermalCondition.MODERATE -> 62
            ThermalCondition.SEVERE -> 35
            ThermalCondition.CRITICAL, ThermalCondition.EMERGENCY -> 15
        }

        return minOf(tempScore, halScore)
    }

    private fun computeWorkloadScore(
        ram: RamSnapshot,
        bt: BatteryThermalSnapshot,
        recentActiveAppsCount: Int?
    ): Int {
        // Measure safe margin above Android's low-memory killer threshold without invasive process scraping
        val marginBytes = (ram.availableBytes - ram.thresholdBytes).coerceAtLeast(0L)
        val marginMb = marginBytes / (1024L * 1024L)

        var score = when {
            ram.isLowMemory -> 25
            marginMb >= 900L -> 94
            marginMb >= 600L -> 82
            marginMb >= 350L -> 68
            marginMb >= 180L -> 50
            else -> 34
        }

        if (bt.isCharging && bt.temperatureCelsius >= 39.5f) {
            score -= 10
        }
        if (recentActiveAppsCount != null && recentActiveAppsCount > 18) {
            score -= ((recentActiveAppsCount - 18).coerceAtMost(12))
        }
        return score.coerceIn(15, 100)
    }

    private fun buildRamExplanation(ram: RamSnapshot): String {
        val availMb = ram.availableBytes / (1024L * 1024L)
        val threshMb = ram.thresholdBytes / (1024L * 1024L)
        return if (ram.isLowMemory) {
            "Android reports an active low-memory state (${availMb} MB free vs ${threshMb} MB system threshold). App reloads are likely."
        } else {
            "${availMb} MB physically available (${String.format("%.0f", ram.availablePercent)}%), keeping ${
                (availMb - threshMb).coerceAtLeast(0L)
            } MB headroom above Android's ${threshMb} MB low-memory threshold."
        }
    }

    private fun buildStorageExplanation(storage: StorageSnapshot): String {
        val freeGb = storage.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        return String.format(
            "%.1f GB free (%.0f%% used). Maintaining at least 15%% free space prevents flash storage write slowdowns and app update failures.",
            freeGb,
            storage.usagePercent
        )
    }

    private fun buildThermalExplanation(bt: BatteryThermalSnapshot): String {
        val apiText = if (bt.isThermalApiSupported) {
            "System thermal state: ${bt.thermalCondition.label}"
        } else {
            "Derived from battery sensor"
        }
        return String.format("Battery sensor at %.1f°C (%s).", bt.temperatureCelsius, apiText)
    }

    private fun buildWorkloadExplanation(ram: RamSnapshot, recentActiveAppsCount: Int?): String {
        val marginMb = ((ram.availableBytes - ram.thresholdBytes).coerceAtLeast(0L)) / (1024L * 1024L)
        val appsNote = if (recentActiveAppsCount != null) {
            " $recentActiveAppsCount user apps active over the past 24 hours."
        } else {
            " Estimated via kernel memory threshold margin ($marginMb MB buffer)."
        }
        return "Measures headroom above Android's background eviction threshold.$appsNote"
    }

    private fun buildRecommendations(
        ram: RamSnapshot,
        storage: StorageSnapshot,
        batteryThermal: BatteryThermalSnapshot,
        profile: PerformanceProfile,
        ramScore: Int,
        storageScore: Int,
        thermalScore: Int
    ): List<Recommendation> {
        val list = mutableListOf<Recommendation>()

        if (ram.isLowMemory || ram.usagePercent >= profile.ramWarningPercent || ramScore < 65) {
            list += Recommendation(
                id = "ram_pressure",
                title = if (ram.isLowMemory) "System Low-Memory Flag Active" else "Elevated Memory Pressure (${ram.usagePercent.roundToInt()}%)",
                explanation = "Android automatically caches apps in RAM, but when free memory nears the system threshold on a 4 GB device, foreground apps and games experience UI stutters during page reclamation. Avoid fake RAM killers, which cause CPU spikes when services restart.",
                expectedImpact = "Closing unused heavy apps or uninstalling rarely used background apps reduces background restarts.",
                category = RecommendationCategory.MEMORY,
                severity = if (ram.isLowMemory) RecommendationSeverity.CRITICAL else RecommendationSeverity.IMPORTANT,
                actionType = RecommendationActionType.OPEN_APP_MANAGER
            )
        }

        if (storage.availablePercent < 15f || storageScore < 70) {
            val severity = if (storage.availablePercent < 8f) {
                RecommendationSeverity.CRITICAL
            } else {
                RecommendationSeverity.IMPORTANT
            }
            list += Recommendation(
                id = "storage_headroom",
                title = "Low Internal Storage Headroom (${storage.availablePercent.roundToInt()}% free)",
                explanation = "64 GB eMMC storage slows down during random reads/writes when free space drops below 10-15%. Reviewing large downloads, duplicate files, and unused apps restores flash controller headroom.",
                expectedImpact = "Faster app launches, smoother SQLite/cache writes, and reliable system updates.",
                category = RecommendationCategory.STORAGE,
                severity = severity,
                actionType = RecommendationActionType.OPEN_STORAGE_CLEANER
            )
        } else {
            list += Recommendation(
                id = "storage_periodic_review",
                title = "Inspect Downloads & Duplicate Files",
                explanation = "Storage headroom is currently healthy, but old APK installers, duplicate downloads, and temporary files accumulate silently over time.",
                expectedImpact = "Reclaims wasted storage safely with user confirmation before any deletion.",
                category = RecommendationCategory.STORAGE,
                severity = RecommendationSeverity.INFO,
                actionType = RecommendationActionType.OPEN_STORAGE_CLEANER
            )
        }

        if (batteryThermal.temperatureCelsius >= profile.thermalWarningCelsius || thermalScore < 70) {
            val chargingNote = if (batteryThermal.isCharging) {
                " Device is currently charging, which adds PMIC heat; pause gaming while charging."
            } else {
                " Lower screen brightness and allow passive cooling for 3-5 minutes."
            }
            list += Recommendation(
                id = "thermal_elevated",
                title = String.format("Elevated Device Temperature (%.1f°C)", batteryThermal.temperatureCelsius),
                explanation = "Sustained temperatures above ${profile.thermalWarningCelsius}°C trigger SoC thermal throttling on the Helio G35 and accelerate lithium-ion aging.$chargingNote",
                expectedImpact = "Prevents thermal clock drops and preserves long-term battery capacity.",
                category = RecommendationCategory.THERMAL,
                severity = if (batteryThermal.temperatureCelsius >= 42.5f) RecommendationSeverity.CRITICAL else RecommendationSeverity.IMPORTANT,
                actionType = RecommendationActionType.OPEN_BATTERY_MONITOR
            )
        }

        if (batteryThermal.batteryHealth != BatteryHealthStatus.GOOD &&
            batteryThermal.batteryHealth != BatteryHealthStatus.UNKNOWN
        ) {
            list += Recommendation(
                id = "battery_health_alert",
                title = "Battery Health Reported: ${batteryThermal.batteryHealth.label}",
                explanation = "Android's BatteryManager reported a non-nominal battery condition (${batteryThermal.batteryHealth.label}). Avoid deep discharges and high-heat charging.",
                expectedImpact = "Reduces unexpected shutdowns under peak CPU/GPU load.",
                category = RecommendationCategory.BATTERY,
                severity = RecommendationSeverity.IMPORTANT,
                actionType = RecommendationActionType.OPEN_BATTERY_MONITOR
            )
        }

        if (batteryThermal.levelPercent in 1..20 && !batteryThermal.isCharging && !batteryThermal.isPowerSaveMode) {
            list += Recommendation(
                id = "battery_saver_prompt",
                title = "Low Battery (${batteryThermal.levelPercent}%) Without Battery Saver",
                explanation = "Enabling Android's native Battery Saver restricts deferred background sync jobs without requiring third-party background services.",
                expectedImpact = "Extends remaining standby and screen-on runtime cleanly.",
                category = RecommendationCategory.BATTERY,
                severity = RecommendationSeverity.ADVISORY,
                actionType = RecommendationActionType.OPEN_SYSTEM_BATTERY_SAVER
            )
        }

        if (profile == PerformanceProfile.GAMING) {
            list += Recommendation(
                id = "gaming_profile_checklist",
                title = "Gaming Mode Active: Pre-Session Checklist Ready",
                explanation = "Before launching a game on 4 GB RAM, verify battery temperature is below 38.5°C, unplug fast chargers if warm, and close heavy browser tabs via Android Recents.",
                expectedImpact = "More consistent frame pacing on PowerVR GE8320 without background memory thrashing.",
                category = RecommendationCategory.GAMING,
                severity = RecommendationSeverity.INFO,
                actionType = RecommendationActionType.OPEN_GAMING_MODE
            )
        }

        if (list.isEmpty()) {
            list += Recommendation(
                id = "system_healthy",
                title = "System Operating Within Healthy Parameters",
                explanation = "Memory headroom, internal storage free space, and thermal sensors are all within optimal thresholds for your active profile.",
                expectedImpact = "No corrective action needed right now.",
                category = RecommendationCategory.WORKLOAD,
                severity = RecommendationSeverity.INFO,
                actionType = null
            )
        }

        return list.sortedByDescending { it.severity.ordinal }
    }
}
