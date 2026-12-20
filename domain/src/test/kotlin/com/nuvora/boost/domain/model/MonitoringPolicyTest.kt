package com.nuvora.boost.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitoringPolicyTest {

    @Test
    fun `daily mode is strictly lighter than balanced and gaming modes`() {
        val daily = PerformanceProfile.DAILY.policy
        val balanced = PerformanceProfile.BALANCED.policy
        val gaming = PerformanceProfile.GAMING.policy

        assertFalse(daily.allowLivePolling)
        assertFalse(daily.autoStorageScan)
        assertFalse(daily.proactiveCalculations)
        assertFalse(daily.continuousGraphUpdates)
        assertTrue(daily.minimizeHistoryWrites)
        assertTrue(daily.useCachedReadings)

        assertTrue(balanced.allowLivePolling)
        assertTrue(gaming.allowLivePolling)
        assertFalse(gaming.useCachedReadings)

        assertTrue(daily.minRefreshGapMillis >= balanced.minRefreshGapMillis * 4)
        assertTrue(daily.appListCacheTtlMillis > balanced.appListCacheTtlMillis)
        assertTrue(balanced.appListCacheTtlMillis > gaming.appListCacheTtlMillis)
        assertTrue(daily.maxRamHistoryPoints < balanced.maxRamHistoryPoints)
        assertTrue(daily.maxTempHistoryPoints < balanced.maxTempHistoryPoints)
    }
}
