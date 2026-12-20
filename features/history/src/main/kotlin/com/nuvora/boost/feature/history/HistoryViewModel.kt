package com.nuvora.boost.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nuvora.boost.domain.model.HistoryEventType
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.repository.HistoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HistoryFilter(val label: String, val type: HistoryEventType?) {
    ALL("All Records", null),
    SCANS("Scans", HistoryEventType.DEVICE_SCAN),
    CLEANUPS("Cleanups", HistoryEventType.STORAGE_CLEANUP),
    OPTIMIZATIONS("Optimizations", HistoryEventType.SAFE_OPTIMIZE)
}

data class HistoryUiState(
    val records: List<HistoryRecord> = emptyList(),
    val activeFilter: HistoryFilter = HistoryFilter.ALL,
    val totalReclaimedBytes: Long = 0L,
    val showClearConfirmation: Boolean = false
)

class HistoryViewModel(
    private val historyRepository: HistoryRepository
) : ViewModel() {

    private val filterFlow = MutableStateFlow(HistoryFilter.ALL)
    private val showClearDialogFlow = MutableStateFlow(false)

    val uiState: StateFlow<HistoryUiState> = combine(
        historyRepository.observeHistory(),
        filterFlow,
        showClearDialogFlow
    ) { allRecords, filter, showDialog ->
        val filtered = if (filter.type == null) {
            allRecords
        } else {
            allRecords.filter { it.eventType == filter.type }
        }
        val totalReclaimed = allRecords
            .filter { it.storageDeltaBytes > 0L }
            .sumOf { it.storageDeltaBytes }

        HistoryUiState(
            records = filtered,
            activeFilter = filter,
            totalReclaimedBytes = totalReclaimed,
            showClearConfirmation = showDialog
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState()
    )

    fun setFilter(filter: HistoryFilter) {
        filterFlow.value = filter
    }

    fun deleteRecord(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteRecord(id)
        }
    }

    fun requestClearAll() {
        showClearDialogFlow.value = true
    }

    fun cancelClearAll() {
        showClearDialogFlow.value = false
    }

    fun confirmClearAll() {
        viewModelScope.launch {
            historyRepository.clearAllHistory()
            showClearDialogFlow.value = false
        }
    }

    class Factory(
        private val historyRepository: HistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(historyRepository) as T
        }
    }
}
