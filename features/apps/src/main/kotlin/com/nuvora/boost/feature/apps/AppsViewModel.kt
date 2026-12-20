package com.nuvora.boost.feature.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.CacheCleanCategory
import com.nuvora.boost.domain.model.InstalledAppItem
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.QuickCleanResult
import com.nuvora.boost.domain.repository.AppManagerRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppSortOrder(val label: String) {
    SIZE_DESC("Largest Size"),
    CACHE_DESC("Largest Cache"),
    LEAST_USED("Least Used"),
    NAME_ASC("Name (A–Z)")
}

data class AppsUiState(
    val isLoading: Boolean = true,
    val hasUsagePermission: Boolean = false,
    val includeSystemApps: Boolean = false,
    val activeProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val searchQuery: String = "",
    val sortOrder: AppSortOrder = AppSortOrder.SIZE_DESC,
    val allApps: List<InstalledAppItem> = emptyList(),
    val filteredApps: List<InstalledAppItem> = emptyList(),
    val lastLoadedTimestampMillis: Long? = null,
    val ownCacheBytes: Long = 0L,
    val selectedCachePackages: Set<String> = emptySet(),
    val selectedQuickCleanCategories: Set<CacheCleanCategory> = setOf(
        CacheCleanCategory.OWN_APP_CACHE,
        CacheCleanCategory.THIRD_PARTY_APP_CACHE
    ),
    val showQuickCleanReview: Boolean = false,
    val isCleaning: Boolean = false,
    val lastQuickCleanResult: QuickCleanResult? = null,
    val pendingGuidedPackageToOpen: String? = null,
    val guidedCacheNotice: String? = null,
    val errorMessage: String? = null
) {
    val appsWithCache: List<InstalledAppItem>
        get() = allApps.filter { (it.cacheSizeBytes ?: 0L) > 0L }
            .sortedByDescending { it.cacheSizeBytes ?: 0L }

    val totalEstimatedThirdPartyCacheBytes: Long
        get() = appsWithCache.sumOf { it.cacheSizeBytes ?: 0L }

    val selectedThirdPartyCacheBytes: Long
        get() = allApps
            .filter { it.packageName in selectedCachePackages }
            .sumOf { it.cacheSizeBytes ?: 0L }
}

class AppsViewModel(
    private val appManagerRepository: AppManagerRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppsUiState())
    val uiState: StateFlow<AppsUiState> = _uiState.asStateFlow()

    private var reloadJob: Job? = null

    init {
        viewModelScope.launch {
            val settings = settingsRepository.getSettings()
            _uiState.update {
                it.copy(
                    includeSystemApps = settings.showSystemAppsByDefault,
                    activeProfile = settings.activeProfile
                )
            }
            reloadApps(forceRefresh = false)
        }
    }

    fun onResumeScreen() {
        val current = _uiState.value
        val hasPermNow = appManagerRepository.hasUsageStatsPermission()
        val permChanged = hasPermNow != current.hasUsagePermission
        if (permChanged) {
            appManagerRepository.invalidateCache()
            reloadApps(forceRefresh = true)
        } else {
            // Respects profile TTL cache (e.g. 5 min in Daily Mode) so returning doesn't re-IPC 230+ apps
            reloadApps(forceRefresh = false)
        }
    }

    fun reloadApps(forceRefresh: Boolean = true) {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            val settings = settingsRepository.getSettings()
            val policy = settings.activeProfile.policy
            val prev = _uiState.value
            val now = System.currentTimeMillis()
            val cacheFresh = !forceRefresh &&
                prev.allApps.isNotEmpty() &&
                prev.lastLoadedTimestampMillis != null &&
                (now - prev.lastLoadedTimestampMillis) <= policy.appListCacheTtlMillis

            if (cacheFresh) {
                val ownCache = appManagerRepository.getOwnCacheSizeBytes()
                _uiState.update {
                    it.copy(
                        activeProfile = settings.activeProfile,
                        ownCacheBytes = ownCache,
                        isLoading = false
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isLoading = it.allApps.isEmpty(),
                    activeProfile = settings.activeProfile,
                    errorMessage = null
                )
            }
            runCatching {
                val hasPerm = appManagerRepository.hasUsageStatsPermission()
                val ownCache = appManagerRepository.getOwnCacheSizeBytes()
                val apps = appManagerRepository.getInstalledApps(
                    includeSystemApps = _uiState.value.includeSystemApps,
                    forceRefresh = forceRefresh,
                    maxCacheAgeMillis = policy.appListCacheTtlMillis
                )
                _uiState.update { current ->
                    val next = current.copy(
                        isLoading = false,
                        hasUsagePermission = hasPerm,
                        allApps = apps,
                        ownCacheBytes = ownCache,
                        lastLoadedTimestampMillis = System.currentTimeMillis()
                    )
                    next.copy(filteredApps = applyFilterAndSort(next))
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Unable to query installed applications."
                    )
                }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { current ->
            val next = current.copy(searchQuery = query)
            next.copy(filteredApps = applyFilterAndSort(next))
        }
    }

    fun setSortOrder(order: AppSortOrder) {
        _uiState.update { current ->
            val next = current.copy(sortOrder = order)
            next.copy(filteredApps = applyFilterAndSort(next))
        }
    }

    fun toggleIncludeSystemApps() {
        val nextValue = !_uiState.value.includeSystemApps
        _uiState.update { it.copy(includeSystemApps = nextValue) }
        reloadApps(forceRefresh = true)
    }

    fun toggleAppCacheSelection(packageName: String) {
        _uiState.update { state ->
            val updated = state.selectedCachePackages.toMutableSet()
            if (!updated.add(packageName)) updated.remove(packageName)
            state.copy(selectedCachePackages = updated)
        }
    }

    fun toggleQuickCleanCategory(category: CacheCleanCategory) {
        _uiState.update { state ->
            val updated = state.selectedQuickCleanCategories.toMutableSet()
            if (!updated.add(category)) updated.remove(category)
            state.copy(selectedQuickCleanCategories = updated)
        }
    }

    fun openQuickCleanReview() {
        _uiState.update { it.copy(showQuickCleanReview = true, guidedCacheNotice = null) }
    }

    fun closeQuickCleanReview() {
        _uiState.update { it.copy(showQuickCleanReview = false) }
    }

    fun requestIndividualClearCache(app: InstalledAppItem) {
        val cacheLabel = app.cacheSizeBytes?.let { Formatters.formatBytes(it) } ?: "unknown size"
        _uiState.update {
            it.copy(
                pendingGuidedPackageToOpen = app.packageName,
                guidedCacheNotice = "Opened Android App Info for ${app.appName} (cache: $cacheLabel). Tap Storage → Clear Cache there. Nuvora Boost cannot wipe another app's private cache directly on unrooted Android, and never clears account data."
            )
        }
    }

    fun consumePendingGuidedPackage() {
        _uiState.update { it.copy(pendingGuidedPackageToOpen = null) }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(guidedCacheNotice = null) }
    }

    /**
     * Executes Quick Clean honestly:
     * - Directly clears Nuvora Boost's own cache and measures exact reclaimed bytes.
     * - For third-party apps, NEVER falsely reports deleted cache bytes; instead counts them as
     *   "guided externally" and queues the largest selected app's official App Info screen.
     */
    fun executeQuickClean() {
        val state = _uiState.value
        if (state.isCleaning) return

        viewModelScope.launch {
            _uiState.update { it.copy(isCleaning = true) }
            try {
                val categories = state.selectedQuickCleanCategories
                val cleanOwn = CacheCleanCategory.OWN_APP_CACHE in categories
                val guideThirdParty = CacheCleanCategory.THIRD_PARTY_APP_CACHE in categories

                val targetThirdPartyApps = if (guideThirdParty) {
                    if (state.selectedCachePackages.isNotEmpty()) {
                        state.allApps.filter { it.packageName in state.selectedCachePackages }
                    } else {
                        state.appsWithCache.take(5)
                    }
                } else {
                    emptyList()
                }

                val scannedCount = (if (cleanOwn) 1 else 0) + state.appsWithCache.size
                var attemptedCount = 0
                var cleanedDirectlyCount = 0
                var reclaimedBytes = 0L
                var guidedCount = 0
                var guidedEstimatedBytes = 0L
                var skippedCount = 0
                var guidedPackageToOpen: String? = null

                if (cleanOwn) {
                    attemptedCount++
                    val freed = appManagerRepository.clearOwnCache()
                    reclaimedBytes += freed
                    cleanedDirectlyCount++
                }

                if (guideThirdParty) {
                    if (targetThirdPartyApps.isNotEmpty()) {
                        attemptedCount += targetThirdPartyApps.size
                        guidedCount = targetThirdPartyApps.size
                        guidedEstimatedBytes = targetThirdPartyApps.sumOf { it.cacheSizeBytes ?: 0L }
                        guidedPackageToOpen = targetThirdPartyApps.first().packageName
                    } else {
                        skippedCount++
                    }
                }

                val ownAfter = appManagerRepository.getOwnCacheSizeBytes()
                val note = buildString {
                    if (cleanOwn) {
                        append("Cleaned ${Formatters.formatBytes(reclaimedBytes)} directly from Nuvora Boost's own cache.")
                    }
                    if (guidedCount > 0) {
                        if (isNotEmpty()) append(" ")
                        append("$guidedCount third-party app(s) queued for manual clearing in Android App Info (direct third-party cache wipe is restricted by Android OS).")
                    }
                    if (isEmpty()) {
                        append("No cleanup categories were selected.")
                    }
                }

                val result = QuickCleanResult(
                    scannedCount = scannedCount,
                    attemptedCount = attemptedCount,
                    cleanedDirectlyCount = cleanedDirectlyCount,
                    guidedExternallyCount = guidedCount,
                    failedOrSkippedCount = skippedCount,
                    reclaimedBytes = reclaimedBytes,
                    guidedEstimatedBytes = guidedEstimatedBytes,
                    summaryNote = note,
                    timestampMillis = System.currentTimeMillis()
                )

                _uiState.update {
                    it.copy(
                        isCleaning = false,
                        showQuickCleanReview = false,
                        ownCacheBytes = ownAfter,
                        lastQuickCleanResult = result,
                        pendingGuidedPackageToOpen = guidedPackageToOpen,
                        guidedCacheNotice = if (guidedPackageToOpen != null) {
                            "Opened App Info for the largest selected cached app. Tap Storage → Clear Cache; repeat for other queued apps without affecting account data."
                        } else {
                            null
                        }
                    )
                }
            } finally {
                _uiState.update { it.copy(isCleaning = false) }
            }
        }
    }

    private fun applyFilterAndSort(state: AppsUiState): List<InstalledAppItem> {
        val q = state.searchQuery.trim()
        val filtered = if (q.isEmpty()) {
            state.allApps
        } else {
            state.allApps.filter {
                it.appName.contains(q, ignoreCase = true) ||
                    it.packageName.contains(q, ignoreCase = true)
            }
        }

        return when (state.sortOrder) {
            AppSortOrder.SIZE_DESC -> filtered.sortedByDescending {
                it.totalAuthorizedSizeBytes ?: it.apkSizeBytes
            }
            AppSortOrder.CACHE_DESC -> filtered.sortedByDescending {
                it.cacheSizeBytes ?: -1L
            }
            AppSortOrder.LEAST_USED -> filtered.sortedWith(
                compareBy<InstalledAppItem> { it.lastTimeUsedMillis ?: 0L }
                    .thenByDescending { it.totalAuthorizedSizeBytes ?: it.apkSizeBytes }
            )
            AppSortOrder.NAME_ASC -> filtered.sortedBy { it.appName.lowercase() }
        }
    }

    class Factory(
        private val appManagerRepository: AppManagerRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AppsViewModel(appManagerRepository, settingsRepository) as T
        }
    }
}
