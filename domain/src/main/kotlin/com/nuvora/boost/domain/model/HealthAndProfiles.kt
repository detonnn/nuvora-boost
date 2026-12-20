package com.nuvora.boost.domain.model

enum class PerformanceProfile(
    val displayName: String,
    val shortTag: String,
    val monitoringIntervalMillis: Long,
    val ramWarningPercent: Float,
    val thermalWarningCelsius: Float,
    val description: String
) {
    DAILY(
        displayName = "Daily Mode",
        shortTag = "Ultra Light",
        monitoringIntervalMillis = 15_000L,
        ramWarningPercent = 85f,
        thermalWarningCelsius = 41.0f,
        description = "Lowest app overhead: strictly event-driven, no live polling, cached readings with age label, 5-min app metadata cache, and minimal history writes."
    ),
    BALANCED(
        displayName = "Balanced Mode",
        shortTag = "Standard",
        monitoringIntervalMillis = 3_500L,
        ramWarningPercent = 80f,
        thermalWarningCelsius = 39.5f,
        description = "Moderate event-driven refresh (3.5s min gap while open), optional RAM live sampling, and balanced storage/memory guidance for 4 GB devices."
    ),
    GAMING(
        displayName = "Gaming Mode",
        shortTag = "Pre-Game Readiness",
        monitoringIntervalMillis = 2_500L,
        ramWarningPercent = 74f,
        thermalWarningCelsius = 38.5f,
        description = "Stricter pre-session RAM and thermal checks (2.5s min gap while open). Does not overclock CPU/GPU, bypass thermals, or kill other apps."
    );

    val policy: MonitoringPolicy
        get() = MonitoringPolicy.forProfile(this)
}

enum class RecommendationCategory(val label: String) {
    MEMORY("Memory"),
    STORAGE("Storage"),
    THERMAL("Thermal"),
    BATTERY("Battery"),
    WORKLOAD("Background Workload"),
    GAMING("Gaming Readiness")
}

enum class RecommendationSeverity {
    INFO,
    ADVISORY,
    IMPORTANT,
    CRITICAL
}

enum class RecommendationActionType {
    OPEN_RAM_MONITOR,
    OPEN_STORAGE_CLEANER,
    OPEN_BATTERY_MONITOR,
    OPEN_APP_MANAGER,
    OPEN_GAMING_MODE,
    OPEN_SYSTEM_BATTERY_SAVER
}

data class Recommendation(
    val id: String,
    val title: String,
    val explanation: String,
    val expectedImpact: String,
    val category: RecommendationCategory,
    val severity: RecommendationSeverity,
    val actionType: RecommendationActionType? = null
)

data class HealthComponentScores(
    val ramAvailabilityScore: Int,
    val storageHeadroomScore: Int,
    val thermalStatusScore: Int,
    val backgroundWorkloadScore: Int,
    val ramExplanation: String,
    val storageExplanation: String,
    val thermalExplanation: String,
    val workloadExplanation: String
)

data class DeviceHealthReport(
    val overallScore: Int,
    val gradeLabel: String,
    val components: HealthComponentScores,
    val recommendations: List<Recommendation>,
    val activeProfile: PerformanceProfile,
    val analyzedAtMillis: Long
)

data class SystemSnapshot(
    val hardware: DeviceHardwareInfo,
    val ram: RamSnapshot,
    val storage: StorageSnapshot,
    val batteryThermal: BatteryThermalSnapshot,
    val healthReport: DeviceHealthReport
)
