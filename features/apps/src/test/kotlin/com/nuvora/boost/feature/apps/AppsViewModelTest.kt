package com.nuvora.boost.feature.apps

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
            override suspend fun getInstalledApps(includeSystemApps: Boolean): List<InstalledAppItem> = sampleApps
        }
        val settingsRepo = object : SettingsRepository {
            private val s = MutableStateFlow(UserSettings())
            override val settingsFlow: Flow<UserSettings> = s
            override suspend fun getSettings(): UserSettings = s.value
            override suspend fun setActiveProfile(profile: PerformanceProfile) {}
            override suspend fun recordLastScanTimestamp(timestampMillis: Long) {}
            override suspend fun recordLastOptimizeTimestamp(timestampMillis: Long) {}
            override suspend fun setSafTreeUri(uriString: String?) {}
            override suspend fun setLargeFileThresholdMb(megabytes: Int) {}
            override suspend fun setThermalAlertCelsius(celsius: Float) {}
            override suspend fun setShowSystemAppsByDefault(show: Boolean) {}
        }

        val vm = AppsViewModel(appRepo, settingsRepo)
        assertFalse(vm.uiState.value.hasUsagePermission)
        assertEquals("Heavy Game", vm.uiState.value.filteredApps.first().appName)

        vm.setSortOrder(AppSortOrder.NAME_ASC)
        assertEquals("Alpha Browser", vm.uiState.value.filteredApps.first().appName)

        vm.onSearchQueryChange("heavy")
        assertEquals(1, vm.uiState.value.filteredApps.size)
        assertEquals("com.heavy.game", vm.uiState.value.filteredApps.first().packageName)
    }
}
