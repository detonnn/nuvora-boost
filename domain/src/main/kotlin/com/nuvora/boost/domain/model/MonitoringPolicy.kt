package com.nuvora.boost.domain.model

/**
 * Centralized monitoring policy governing every repository and ViewModel so no module runs
 * duplicate timers or ignores the user's selected performance profile.
 */
data class MonitoringPolicy(
    val profile: PerformanceProfile,
    val minRefreshGapMillis: Long,
    val snapshotCacheTtlMillis: Long,
    val appListCacheTtlMillis: Long,
    val allowLivePolling: Boolean,
    val autoStorageScan: Boolean,
    val proactiveCalculations: Boolean,
    val continuousGraphUpdates: Boolean,
    val minimizeHistoryWrites: Boolean,
    val useCachedReadings: Boolean,
    val maxRamHistoryPoints: Int,
    val maxTempHistoryPoints: Int
) {
    companion object {
        fun forProfile(profile: PerformanceProfile): MonitoringPolicy = when (profile) {
            PerformanceProfile.DAILY -> MonitoringPolicy(
                profile = profile,
                minRefreshGapMillis = 15_000L,
                snapshotCacheTtlMillis = 120_000L,
                appListCacheTtlMillis = 300_000L,
                allowLivePolling = false,
                autoStorageScan = false,
                proactiveCalculations = false,
                continuousGraphUpdates = false,
                minimizeHistoryWrites = true,
                useCachedReadings = true,
                maxRamHistoryPoints = 12,
                maxTempHistoryPoints = 10
            )

            PerformanceProfile.BALANCED -> MonitoringPolicy(
                profile = profile,
                minRefreshGapMillis = 3_500L,
                snapshotCacheTtlMillis = 30_000L,
                appListCacheTtlMillis = 60_000L,
                allowLivePolling = true,
                autoStorageScan = false,
                proactiveCalculations = true,
                continuousGraphUpdates = true,
                minimizeHistoryWrites = false,
                useCachedReadings = true,
                maxRamHistoryPoints = 30,
                maxTempHistoryPoints = 24
            )

            PerformanceProfile.GAMING -> MonitoringPolicy(
                profile = profile,
                minRefreshGapMillis = 2_500L,
                snapshotCacheTtlMillis = 10_000L,
                appListCacheTtlMillis = 30_000L,
                allowLivePolling = true,
                autoStorageScan = false,
                proactiveCalculations = true,
                continuousGraphUpdates = true,
                minimizeHistoryWrites = false,
                useCachedReadings = false,
                maxRamHistoryPoints = 30,
                maxTempHistoryPoints = 24
            )
        }
    }
}
