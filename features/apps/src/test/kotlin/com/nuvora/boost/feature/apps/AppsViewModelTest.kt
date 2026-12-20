package com.nuvora.boost.feature.apps

import com.nuvora.boost.domain.model.CacheCleanCategory
import com.nuvora.boost.domain.model.InstalledAppItem
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.UserSettings
import com.nuvora.boost.domain.repository.AppManagerRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppsViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `handles denied usage permission gracefully and supports search and sort`() = runTest {
        val sampleApps = listOf(
            InstalledAppItem("Alpha Browser", "com.alpha.browser", "2.0", false, 80_000_000L, null, null, null, null, 1L, 2L),
            InstalledAppItem("Heavy Game", "com.heavy.game", "1.4", false, 450_000_000L, null, null, null, null, 1L, 2L)
        )

        val appRepo = object : AppManagerRepository {
            override fun hasUsageStatsPermission(): Boolean = false
            override suspend fun getInstalledApps(
                includeSystemApps: Boolean,
                forceRefresh: Boolean,
                maxCacheAgeMillis: Long
            ): List<InstalledAppItem> = sampleApps
        }
        val settingsRepo = fakeSettings(PerformanceProfile.BALANCED)

        val vm = AppsViewModel(appRepo, settingsRepo)
        assertFalse(vm.uiState.value.hasUsagePermission)
        assertEquals("Heavy Game", vm.uiState.value.filteredApps.first().appName)

        vm.setSortOrder(AppSortOrder.NAME_ASC)
        assertEquals("Alpha Browser", vm.uiState.value.filteredApps.first().appName)

        vm.onSearchQueryChange("heavy")
        assertEquals(1, vm.uiState.value.filteredApps.size)
        assertEquals("com.heavy.game", vm.uiState.value.filteredApps.first().packageName)
    }

    @Test
    fun `quick clean reports exact direct reclaimed bytes separately from guided third-party caches`() = runTest {
        val appA = InstalledAppItem("Social App", "com.social.app", "1.0", false, 100_000_000L, 200_000_000L, 45_000_000L, 1000L, 5000L, 1L, 2L)
        val appB = InstalledAppItem("Video App", "com.video.app", "1.0", false, 120_000_000L, 300_000_000L, 80_000_000L, 2000L, 6000L, 1L, 2L)
        var ownCache = 2_048_000L
        var fetchCalls = 0

        val appRepo = object : AppManagerRepository {
            override fun hasUsageStatsPermission(): Boolean = true
            override suspend fun getInstalledApps(
                includeSystemApps: Boolean,
                forceRefresh: Boolean,
                maxCacheAgeMillis: Long
            ): List<InstalledAppItem> {
                fetchCalls++
                return listOf(appA, appB)
            }
            override suspend fun getOwnCacheSizeBytes(): Long = ownCache
            override suspend fun clearOwnCache(): Long {
                val freed = ownCache
                ownCache = 0L
                return freed
            }
        }
        val settingsRepo = fakeSettings(PerformanceProfile.DAILY)

        val vm = AppsViewModel(appRepo, settingsRepo)
        assertEquals(1, fetchCalls)

        // Daily mode TTL cache avoids re-querying 230+ apps on quick resume
        vm.onResumeScreen()
        assertEquals(1, fetchCalls)

        // Sort by largest cache
        vm.setSortOrder(AppSortOrder.CACHE_DESC)
        assertEquals("com.video.app", vm.uiState.value.filteredApps.first().packageName)

        // Select Video App and run Quick Clean review + execute
        vm.toggleAppCacheSelection("com.video.app")
        vm.openQuickCleanReview()
        assertTrue(vm.uiState.value.showQuickCleanReview)
        assertTrue(CacheCleanCategory.OWN_APP_CACHE in vm.uiState.value.selectedQuickCleanCategories)

        vm.executeQuickClean()
        val result = vm.uiState.value.lastQuickCleanResult
        assertNotNull(result)
        assertEquals(1, result?.cleanedDirectlyCount)
        assertEquals(2_048_000L, result?.reclaimedBytes)
        assertEquals(1, result?.guidedExternallyCount)
        assertEquals(80_000_000L, result?.guidedEstimatedBytes)
        assertEquals("com.video.app", vm.uiState.value.pendingGuidedPackageToOpen)
        assertFalse(vm.uiState.value.showQuickCleanReview)
    }

    private fun fakeSettings(profile: PerformanceProfile) = object : SettingsRepository {
        private val s = MutableStateFlow(UserSettings(activeProfile = profile))
        override val settingsFlow: Flow<UserSettings> = s
        override suspend fun getSettings(): UserSettings = s.value
        override suspend fun setActiveProfile(profile: PerformanceProfile) {
            s.value = s.value.copy(activeProfile = profile)
        }
        override suspend fun recordLastScanTimestamp(timestampMillis: Long) {}
        override suspend fun recordLastOptimizeTimestamp(timestampMillis: Long) {}
        override suspend fun setSafTreeUri(uriString: String?) {}
        override suspend fun setLargeFileThresholdMb(megabytes: Int) {}
        override suspend fun setThermalAlertCelsius(celsius: Float) {}
        override suspend fun setShowSystemAppsByDefault(show: Boolean) {}
    }
}
