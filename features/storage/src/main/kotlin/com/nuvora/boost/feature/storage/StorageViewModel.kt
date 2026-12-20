package com.nuvora.boost.feature.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.model.CleanupOutcome
import com.nuvora.boost.domain.model.HistoryEventType
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import com.nuvora.boost.domain.model.StorageScanResult
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.HistoryRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import com.nuvora.boost.domain.repository.StorageCleanerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StorageFilterTab(val label: String, val category: StorageFileCategory?) {
    ALL("All Candidates", null),
    LARGE("Large Files", StorageFileCategory.LARGE_FILE),
    DOWNLOADS("Downloads", StorageFileCategory.DOWNLOAD),
    DUPLICATES("Duplicates", StorageFileCategory.DUPLICATE),
    TEMPORARY("Temporary", StorageFileCategory.TEMPORARY)
}

data class StorageUiState(
    val storageSnapshot: StorageSnapshot? = null,
    val safTreeUriString: String? = null,
    val largeFileThresholdMb: Int = 50,
    val isScanning: Boolean = false,
    val scanProgressCount: Int = 0,
    val scanCurrentFileName: String = "",
    val scanResult: StorageScanResult? = null,
    val appOwnTempFiles: List<ScannableFileItem> = emptyList(),
    val selectedUris: Set<String> = emptySet(),
    val activeFilter: StorageFilterTab = StorageFilterTab.ALL,
    val showConfirmationScreen: Boolean = false,
    val isDeleting: Boolean = false,
    val lastCleanupOutcome: CleanupOutcome? = null,
    val errorMessage: String? = null
) {
    val allDisplayItems: List<ScannableFileItem>
        get() {
            val safItems = scanResult?.items.orEmpty()
            val combined = appOwnTempFiles + safItems
            val cat = activeFilter.category
            return if (cat == null) combined else combined.filter { cat in it.categories }
        }

    val selectedItems: List<ScannableFileItem>
        get() {
            val all = appOwnTempFiles + scanResult?.items.orEmpty()
            return all.filter { it.uriString in selectedUris }
        }

    val selectedTotalBytes: Long
        get() = selectedItems.sumOf { it.sizeBytes }
}

class StorageViewModel(
    private val monitorRepository: DeviceMonitorRepository,
    private val storageCleanerRepository: StorageCleanerRepository,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(StorageUiState())
    val uiState: StateFlow<StorageUiState> = _uiState.asStateFlow()

    init {
        refreshOverview()
    }

    fun refreshOverview() {
        viewModelScope.launch {
            val snapshot = monitorRepository.captureStorageSnapshot()
            val settings = settingsRepository.getSettings()
            val ownTemps = storageCleanerRepository.scanAppOwnTemporaryFiles()
            _uiState.update {
                it.copy(
                    storageSnapshot = snapshot,
                    safTreeUriString = settings.safTreeUriString,
                    largeFileThresholdMb = settings.largeFileThresholdMb,
                    appOwnTempFiles = ownTemps
                )
            }
        }
    }

    fun onFolderSelected(uriString: String) {
        viewModelScope.launch {
            settingsRepository.setSafTreeUri(uriString)
            _uiState.update {
                it.copy(
                    safTreeUriString = uriString,
                    errorMessage = null,
                    selectedUris = emptySet(),
                    lastCleanupOutcome = null
                )
            }
            scanAuthorizedFolder()
        }
    }

    fun scanAuthorizedFolder() {
        val uriString = _uiState.value.safTreeUriString
        if (uriString.isNullOrBlank()) {
            _uiState.update {
                it.copy(errorMessage = "Select a folder (such as Downloads) via Android Storage Access Framework to begin scanning.")
            }
            return
        }
        if (_uiState.value.isScanning) return

        viewModelScope.launch {
            val settings = settingsRepository.getSettings()
            val thresholdBytes = settings.largeFileThresholdMb.toLong() * 1024L * 1024L
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanProgressCount = 0,
                    scanCurrentFileName = "",
                    errorMessage = null,
                    selectedUris = emptySet(),
                    showConfirmationScreen = false
                )
            }

            val ownTemps = storageCleanerRepository.scanAppOwnTemporaryFiles()
            val result = storageCleanerRepository.scanSafDirectory(
                treeUriString = uriString,
                largeFileThresholdBytes = thresholdBytes,
                onProgress = { count, current ->
                    _uiState.update { state ->
                        state.copy(scanProgressCount = count, scanCurrentFileName = current)
                    }
                }
            )

            val freshStorage = monitorRepository.captureStorageSnapshot()

            result.fold(
                onSuccess = { scanRes ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            storageSnapshot = freshStorage,
                            appOwnTempFiles = ownTemps,
                            scanResult = scanRes,
                            selectedUris = emptySet() // Never pre-select user files automatically
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            storageSnapshot = freshStorage,
                            appOwnTempFiles = ownTemps,
                            errorMessage = err.message ?: "Unable to scan selected folder."
                        )
                    }
                }
            )
        }
    }

    fun setFilter(tab: StorageFilterTab) {
        _uiState.update { it.copy(activeFilter = tab) }
    }

    fun toggleFileSelection(uriString: String) {
        _uiState.update { state ->
            val updated = state.selectedUris.toMutableSet()
            if (!updated.add(uriString)) {
                updated.remove(uriString)
            }
            state.copy(selectedUris = updated)
        }
    }

    fun selectTemporaryFilesOnly() {
        _uiState.update { state ->
            val all = state.appOwnTempFiles + state.scanResult?.items.orEmpty()
            val tempOnly = all
                .filter { item ->
                    StorageFileCategory.TEMPORARY in item.categories &&
                        !(item.mimeType.orEmpty().startsWith("image/")) &&
                        !(item.mimeType.orEmpty().startsWith("video/"))
                }
                .map { it.uriString }
                .toSet()
            state.copy(selectedUris = tempOnly)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedUris = emptySet(), showConfirmationScreen = false) }
    }

    fun requestCleanupConfirmation() {
        if (_uiState.value.selectedItems.isEmpty()) return
        _uiState.update { it.copy(showConfirmationScreen = true) }
    }

    fun cancelCleanupConfirmation() {
        _uiState.update { it.copy(showConfirmationScreen = false) }
    }

    fun confirmAndDeleteSelected() {
        val toDelete = _uiState.value.selectedItems
        if (toDelete.isEmpty() || _uiState.value.isDeleting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isDeleting = true, errorMessage = null) }
            val outcome = storageCleanerRepository.deleteSelectedFiles(toDelete)
            val freshStorage = monitorRepository.captureStorageSnapshot()
            val settings = settingsRepository.getSettings()
            val freshSys = monitorRepository.captureSystemSnapshot(settings.activeProfile)

            if (outcome.deletedCount > 0) {
                historyRepository.addRecord(
                    HistoryRecord(
                        timestampMillis = outcome.timestampMillis,
                        eventType = HistoryEventType.STORAGE_CLEANUP,
                        healthScore = freshSys.healthReport.overallScore,
                        availableRamBytes = freshSys.ram.availableBytes,
                        availableStorageBytes = freshStorage.availableBytes,
                        storageDeltaBytes = outcome.freedBytes,
                        batteryTempCelsius = freshSys.batteryThermal.temperatureCelsius,
                        summary = "User-confirmed cleanup deleted ${outcome.deletedCount} file(s), reclaiming ${Formatters.formatBytes(outcome.freedBytes)}.",
                        recommendationsSnapshot = freshSys.healthReport.recommendations.map { it.title }
                    )
                )
            }

            // Remove deleted items from current scan result without forcing an immediate slow rescan
            val deletedSet = toDelete.map { it.uriString }.toSet()
            val currentScan = _uiState.value.scanResult
            val prunedScan = currentScan?.copy(
                items = currentScan.items.filterNot { it.uriString in deletedSet }
            )
            val ownTemps = storageCleanerRepository.scanAppOwnTemporaryFiles()

            _uiState.update {
                it.copy(
                    isDeleting = false,
                    showConfirmationScreen = false,
                    storageSnapshot = freshStorage,
                    scanResult = prunedScan,
                    appOwnTempFiles = ownTemps,
                    selectedUris = emptySet(),
                    lastCleanupOutcome = outcome
                )
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    class Factory(
        private val monitorRepository: DeviceMonitorRepository,
        private val storageCleanerRepository: StorageCleanerRepository,
        private val settingsRepository: SettingsRepository,
        private val historyRepository: HistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StorageViewModel(
                monitorRepository,
                storageCleanerRepository,
                settingsRepository,
                historyRepository
            ) as T
        }
    }
}
