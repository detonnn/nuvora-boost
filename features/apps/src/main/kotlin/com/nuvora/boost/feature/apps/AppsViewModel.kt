package com.nuvora.boost.feature.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nuvora.boost.domain.model.InstalledAppItem
import com.nuvora.boost.domain.repository.AppManagerRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppSortOrder(val label: String) {
    SIZE_DESC("Largest Size"),
    LEAST_USED("Least Used"),
    NAME_ASC("Name (A–Z)")
}

data class AppsUiState(
    val isLoading: Boolean = true,
    val hasUsagePermission: Boolean = false,
    val includeSystemApps: Boolean = false,
    val searchQuery: String = "",
    val sortOrder: AppSortOrder = AppSortOrder.SIZE_DESC,
    val allApps: List<InstalledAppItem> = emptyList(),
    val filteredApps: List<InstalledAppItem> = emptyList(),
    val errorMessage: String? = null
)

class AppsViewModel(
    private val appManagerRepository: AppManagerRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppsUiState())
    val uiState: StateFlow<AppsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val settings = settingsRepository.getSettings()
            _uiState.update { it.copy(includeSystemApps = settings.showSystemAppsByDefault) }
            reloadApps()
        }
    }

    fun reloadApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val hasPerm = appManagerRepository.hasUsageStatsPermission()
                val apps = appManagerRepository.getInstalledApps(_uiState.value.includeSystemApps)
                _uiState.update { current ->
                    val next = current.copy(
                        isLoading = false,
                        hasUsagePermission = hasPerm,
                        allApps = apps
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
        reloadApps()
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
