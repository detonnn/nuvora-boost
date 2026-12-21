package com.nuvora.boost.feature.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.agent.AgentActionPlan
import com.nuvora.boost.domain.agent.AgentActionType
import com.nuvora.boost.domain.agent.AgentBatchExecutionReport
import com.nuvora.boost.domain.agent.AgentRollbackRecord
import com.nuvora.boost.domain.agent.AiOverviewMetrics
import com.nuvora.boost.domain.agent.FolderOrganizerEngine
import com.nuvora.boost.domain.ai.AiAnalysisResult
import com.nuvora.boost.domain.ai.AiAssistantCapability
import com.nuvora.boost.domain.ai.AiConsentState
import com.nuvora.boost.domain.ai.AiStorageAssistant
import com.nuvora.boost.domain.ai.LocalOfflineAiStorageAssistant
import com.nuvora.boost.domain.analyzer.StorageFileClassifier
import com.nuvora.boost.domain.model.CleanupOutcome
import com.nuvora.boost.domain.model.HistoryEventType
import com.nuvora.boost.domain.model.HistoryRecord
import com.nuvora.boost.domain.model.InstalledAppItem
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import com.nuvora.boost.domain.model.StoragePermissionStatus
import com.nuvora.boost.domain.model.StorageScanResult
import com.nuvora.boost.domain.model.StorageScanStatus
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.StorageSortOption
import com.nuvora.boost.domain.model.SystemStorageOverview
import com.nuvora.boost.domain.repository.AppManagerRepository
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.HistoryRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import com.nuvora.boost.domain.repository.StorageCleanerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class StorageSectionTab(val label: String) {
    SCANNER("Scanner"),
    AUDIO("Audio"),
    AI("AI Agent"),
    APPS("Apps"),
    SYSTEM("System")
}

enum class AudioFilterTab(val label: String) {
    ALL("All Audio"),
    DUPLICATES("Duplicates"),
    OLD_DOWNLOADS("Old Downloads"),
    TEMPORARY("Temporary"),
    LARGE("Large"),
    UNKNOWN("Unknown")
}

enum class StorageFilterTab(val label: String, val category: StorageFileCategory?) {
    ALL("All", null),
    LARGE("Large Files", StorageFileCategory.LARGE_FILE),
    DUPLICATES("Duplicates", StorageFileCategory.DUPLICATE),
    OLD_DOWNLOADS("Old Downloads", StorageFileCategory.OLD_DOWNLOAD),
    TEMPORARY("Temporary", StorageFileCategory.TEMPORARY),
    APK("APKs", StorageFileCategory.APK_INSTALLER),
    ARCHIVES("Archives", StorageFileCategory.ARCHIVE),
    DOCUMENTS("Documents", StorageFileCategory.DOCUMENT),
    EMPTY_DIRS("Empty Folders", StorageFileCategory.EMPTY_DIRECTORY),
    RESIDUALS("Residuals", StorageFileCategory.APP_RESIDUAL),
    OTHER("Other", StorageFileCategory.OTHER)
}

data class StorageUiState(
    val activeSection: StorageSectionTab = StorageSectionTab.SCANNER,
    val storageSnapshot: StorageSnapshot? = null,
    val systemStorageOverview: SystemStorageOverview? = null,
    val permissionStatus: StoragePermissionStatus = StoragePermissionStatus.DENIED,
    val showPermissionRationaleDialog: Boolean = false,
    val usingLimitedFallback: Boolean = false,
    val safTreeUriString: String? = null,
    val largeFileThresholdMb: Int = 50,
    val scanStatus: StorageScanStatus = StorageScanStatus.IDLE,
    val isPaused: Boolean = false,
    val scanProgressCount: Int = 0,
    val scanCurrentFileName: String = "",
    val scanResult: StorageScanResult? = null,
    val appOwnTempFiles: List<ScannableFileItem> = emptyList(),
    val selectedUris: Set<String> = emptySet(),
    val activeFilter: StorageFilterTab = StorageFilterTab.ALL,
    val sortOption: StorageSortOption = StorageSortOption.SIZE_DESC,
    val visiblePageSize: Int = PAGE_SIZE,
    val showConfirmationScreen: Boolean = false,
    val showCoverageDetails: Boolean = false,
    val isDeleting: Boolean = false,
    val lastCleanupOutcome: CleanupOutcome? = null,
    val recentCleanupHistory: List<HistoryRecord> = emptyList(),
    // Application Storage Scanner state
    val installedApps: List<InstalledAppItem> = emptyList(),
    val isLoadingApps: Boolean = false,
    val hasUsageStatsAccess: Boolean = false,
    val includeSystemApps: Boolean = false,
    // Audio Cleaner state
    val audioFilter: AudioFilterTab = AudioFilterTab.ALL,
    // AI File Management Agent state
    val pendingAgentPlan: AgentActionPlan? = null,
    val isExecutingAgentPlan: Boolean = false,
    val lastAgentReport: AgentBatchExecutionReport? = null,
    val lastRollbackRecords: List<AgentRollbackRecord> = emptyList(),
    val agentConversationReply: String? = null,
    // Groq AI Storage Assistant state (never stores raw API key in UI state)
    val aiCapability: AiAssistantCapability = AiAssistantCapability(false, "Offline", "", false),
    val aiConsent: AiConsentState = AiConsentState(),
    val aiIsAnalyzing: Boolean = false,
    val aiAnalysisResult: AiAnalysisResult? = null,
    val aiErrorMessage: String? = null,
    val aiStatusMessage: String = "",
    val errorMessage: String? = null
) {
    companion object {
        const val PAGE_SIZE = 50
    }

    val isScanning: Boolean
        get() = scanStatus == StorageScanStatus.SCANNING || scanStatus == StorageScanStatus.PAUSED

    val allDisplayItems: List<ScannableFileItem>
        get() {
            val safItems = scanResult?.items.orEmpty()
            val combined = appOwnTempFiles + safItems
            val cat = activeFilter.category
            val filtered = if (cat == null) combined else combined.filter { cat in it.categories }
            return when (sortOption) {
                StorageSortOption.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
                StorageSortOption.SIZE_ASC -> filtered.sortedBy { it.sizeBytes }
                StorageSortOption.DATE_DESC -> filtered.sortedByDescending { it.lastModifiedMillis }
                StorageSortOption.DATE_ASC -> filtered.sortedBy { it.lastModifiedMillis }
                StorageSortOption.TYPE -> filtered.sortedBy {
                    it.fileExtension.ifEmpty { if (it.isDirectory) "dir" else "zzz" }.lowercase(Locale.US)
                }
            }
        }

    val pagedDisplayItems: List<ScannableFileItem>
        get() = allDisplayItems.take(visiblePageSize)

    val hasMoreItems: Boolean
        get() = allDisplayItems.size > visiblePageSize

    val candidateTotalBytes: Long
        get() = (appOwnTempFiles + scanResult?.items.orEmpty())
            .filter { StorageFileClassifier.isCleanupCandidate(it) }
            .filterNot { it.isDirectory }
            .sumOf { it.sizeBytes }

    val aiOverview: AiOverviewMetrics
        get() = FolderOrganizerEngine.computeOverview(scanResult)

    val audioDisplayItems: List<ScannableFileItem>
        get() {
            val allAudio = scanResult?.items.orEmpty().filter { StorageFileClassifier.isAudioItem(it) }
            val filtered = when (audioFilter) {
                AudioFilterTab.ALL -> allAudio
                AudioFilterTab.DUPLICATES -> allAudio.filter { StorageFileCategory.AUDIO_DUPLICATE in it.categories || StorageFileCategory.DUPLICATE in it.categories }
                AudioFilterTab.OLD_DOWNLOADS -> allAudio.filter { StorageFileCategory.AUDIO_OLD_DOWNLOAD in it.categories }
                AudioFilterTab.TEMPORARY -> allAudio.filter { StorageFileCategory.AUDIO_TEMPORARY in it.categories || StorageFileCategory.TEMPORARY in it.categories }
                AudioFilterTab.LARGE -> allAudio.filter { StorageFileCategory.LARGE_FILE in it.categories }
                AudioFilterTab.UNKNOWN -> allAudio.filter { StorageFileCategory.AUDIO_UNKNOWN in it.categories }
            }
            return when (sortOption) {
                StorageSortOption.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
                StorageSortOption.SIZE_ASC -> filtered.sortedBy { it.sizeBytes }
                StorageSortOption.DATE_DESC -> filtered.sortedByDescending { it.lastModifiedMillis }
                StorageSortOption.DATE_ASC -> filtered.sortedBy { it.lastModifiedMillis }
                StorageSortOption.TYPE -> filtered.sortedBy { it.fileExtension.lowercase(Locale.US) }
            }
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
    private val historyRepository: HistoryRepository,
    private val aiAssistant: AiStorageAssistant = LocalOfflineAiStorageAssistant(),
    private val appManagerRepository: AppManagerRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        StorageUiState(
            permissionStatus = storageCleanerRepository.getStoragePermissionStatus(),
            aiCapability = aiAssistant.getCapability(),
            aiStatusMessage = aiAssistant.getCapability().statusMessage,
            hasUsageStatsAccess = appManagerRepository?.hasUsageStatsPermission() ?: false
        )
    )
    val uiState: StateFlow<StorageUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    @Volatile
    private var pausedFlag: Boolean = false

    init {
        refreshOverview()
        observeCleanupHistory()
    }

    private fun observeCleanupHistory() {
        viewModelScope.launch {
            historyRepository.observeHistory().collect { records ->
                val cleanups = records
                    .filter { it.eventType == HistoryEventType.STORAGE_CLEANUP }
                    .take(5)
                _uiState.update { it.copy(recentCleanupHistory = cleanups) }
            }
        }
    }

    fun selectSection(section: StorageSectionTab) {
        _uiState.update { it.copy(activeSection = section) }
        when (section) {
            StorageSectionTab.APPS -> if (_uiState.value.installedApps.isEmpty()) loadAppStorageInventory()
            StorageSectionTab.SYSTEM -> refreshSystemStorageOverview()
            StorageSectionTab.AI -> refreshAiCapability()
            StorageSectionTab.AUDIO, StorageSectionTab.SCANNER -> Unit
        }
    }

    fun refreshOverview() {
        viewModelScope.launch {
            val snapshot = monitorRepository.captureStorageSnapshot()
            val settings = settingsRepository.getSettings()
            val ownTemps = storageCleanerRepository.scanAppOwnTemporaryFiles()
            val permStatus = storageCleanerRepository.getStoragePermissionStatus()
            val sysOverview = storageCleanerRepository.inspectSystemStorage()
            val cap = aiAssistant.getCapability()
            _uiState.update {
                it.copy(
                    storageSnapshot = snapshot,
                    systemStorageOverview = sysOverview,
                    permissionStatus = permStatus,
                    safTreeUriString = settings.safTreeUriString,
                    largeFileThresholdMb = settings.largeFileThresholdMb,
                    appOwnTempFiles = ownTemps,
                    hasUsageStatsAccess = appManagerRepository?.hasUsageStatsPermission() ?: false,
                    aiCapability = cap,
                    aiStatusMessage = cap.statusMessage
                )
            }
        }
    }

    fun refreshSystemStorageOverview() {
        viewModelScope.launch {
            val overview = storageCleanerRepository.inspectSystemStorage()
            val snapshot = monitorRepository.captureStorageSnapshot()
            _uiState.update { it.copy(systemStorageOverview = overview, storageSnapshot = snapshot) }
        }
    }

    fun loadAppStorageInventory(forceRefresh: Boolean = false) {
        val repo = appManagerRepository ?: return
        if (_uiState.value.isLoadingApps) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true, hasUsageStatsAccess = repo.hasUsageStatsPermission()) }
            val apps = runCatching {
                repo.getInstalledApps(
                    includeSystemApps = _uiState.value.includeSystemApps,
                    forceRefresh = forceRefresh
                )
            }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    isLoadingApps = false,
                    installedApps = apps,
                    hasUsageStatsAccess = repo.hasUsageStatsPermission()
                )
            }
        }
    }

    fun toggleIncludeSystemApps() {
        _uiState.update { it.copy(includeSystemApps = !it.includeSystemApps) }
        loadAppStorageInventory(forceRefresh = true)
    }

    // --- Groq AI Storage Assistant actions ---

    fun refreshAiCapability() {
        val cap = aiAssistant.getCapability()
        _uiState.update { it.copy(aiCapability = cap, aiStatusMessage = cap.statusMessage) }
    }

    fun setAiEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                aiConsent = it.aiConsent.copy(isEnabledByUser = enabled),
                aiErrorMessage = null
            )
        }
    }

    fun setAiMetadataConsent(allowed: Boolean) {
        _uiState.update {
            it.copy(
                aiConsent = it.aiConsent.copy(
                    allowMetadataSharing = allowed,
                    lastConsentTimestampMillis = if (allowed) System.currentTimeMillis() else it.aiConsent.lastConsentTimestampMillis
                )
            )
        }
    }

    fun setAiIncludeSanitizedPaths(include: Boolean) {
        _uiState.update {
            it.copy(aiConsent = it.aiConsent.copy(includeSanitizedPaths = include))
        }
    }

    fun saveGroqApiKey(rawKey: String) {
        aiAssistant.setUserApiKey(rawKey)
        refreshAiCapability()
        _uiState.update { it.copy(aiErrorMessage = null) }
    }

    fun removeGroqApiKey() {
        aiAssistant.setUserApiKey(null)
        refreshAiCapability()
        _uiState.update { it.copy(aiAnalysisResult = null, aiErrorMessage = null) }
    }

    fun setGroqModel(model: String) {
        aiAssistant.setSelectedModel(model)
        refreshAiCapability()
    }

    fun analyzeScanWithAi(userQuestion: String? = null) {
        val scan = _uiState.value.scanResult
        if (scan == null) {
            _uiState.update { it.copy(aiErrorMessage = "Run a storage scan first so AI analyzes real results.") }
            return
        }
        val consent = _uiState.value.aiConsent
        if (!consent.isEnabledByUser || !consent.allowMetadataSharing) {
            _uiState.update { it.copy(aiErrorMessage = "Enable AI Assistant and check the metadata sharing consent box first.") }
            return
        }
        if (_uiState.value.aiIsAnalyzing) return

        viewModelScope.launch {
            _uiState.update { it.copy(aiIsAnalyzing = true, aiErrorMessage = null) }
            val result = aiAssistant.analyzeScanResults(
                scanResult = scan,
                consent = consent,
                userQuestion = userQuestion?.takeIf { it.isNotBlank() }
            )
            result.fold(
                onSuccess = { analysis ->
                    _uiState.update {
                        it.copy(
                            aiIsAnalyzing = false,
                            aiAnalysisResult = analysis,
                            aiErrorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            aiIsAnalyzing = false,
                            aiErrorMessage = err.message ?: "AI analysis failed."
                        )
                    }
                }
            )
        }
    }

    fun onResumePermissionCheck() {
        val freshStatus = storageCleanerRepository.getStoragePermissionStatus()
        val hasUsage = appManagerRepository?.hasUsageStatsPermission() ?: false
        _uiState.update { state ->
            state.copy(
                permissionStatus = freshStatus,
                hasUsageStatsAccess = hasUsage,
                usingLimitedFallback = if (freshStatus == StoragePermissionStatus.GRANTED) false else state.usingLimitedFallback
            )
        }
    }

    fun requestFullDeviceScanOrRationale() {
        val status = storageCleanerRepository.getStoragePermissionStatus()
        _uiState.update { it.copy(permissionStatus = status) }
        if (status == StoragePermissionStatus.GRANTED) {
            startFullDeviceScan()
        } else {
            _uiState.update { it.copy(showPermissionRationaleDialog = true) }
        }
    }

    fun dismissPermissionRationale() {
        _uiState.update {
            it.copy(
                showPermissionRationaleDialog = false,
                usingLimitedFallback = true
            )
        }
    }

    fun onConfirmOpenPermissionSettings() {
        _uiState.update { it.copy(showPermissionRationaleDialog = false) }
    }

    fun startFullDeviceScan() {
        if (_uiState.value.isScanning) return
        val status = storageCleanerRepository.getStoragePermissionStatus()
        if (status != StoragePermissionStatus.GRANTED) {
            _uiState.update {
                it.copy(
                    permissionStatus = status,
                    showPermissionRationaleDialog = true
                )
            }
            return
        }

        pausedFlag = false
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val settings = settingsRepository.getSettings()
            val thresholdBytes = settings.largeFileThresholdMb.toLong() * 1024L * 1024L

            _uiState.update {
                it.copy(
                    scanStatus = StorageScanStatus.SCANNING,
                    isPaused = false,
                    scanProgressCount = 0,
                    scanCurrentFileName = "Preparing shared storage scan...",
                    errorMessage = null,
                    selectedUris = emptySet(),
                    showConfirmationScreen = false,
                    visiblePageSize = StorageUiState.PAGE_SIZE
                )
            }

            try {
                val ownTemps = storageCleanerRepository.scanAppOwnTemporaryFiles()
                val result = storageCleanerRepository.scanFullSharedStorage(
                    largeFileThresholdBytes = thresholdBytes,
                    isPaused = { pausedFlag },
                    onProgress = { count, current ->
                        _uiState.update { state ->
                            if (state.scanStatus == StorageScanStatus.CANCELLED) state
                            else state.copy(scanProgressCount = count, scanCurrentFileName = current)
                        }
                    }
                )
                val freshStorage = monitorRepository.captureStorageSnapshot()

                result.fold(
                    onSuccess = { scanRes ->
                        _uiState.update {
                            it.copy(
                                scanStatus = StorageScanStatus.COMPLETED,
                                isPaused = false,
                                storageSnapshot = freshStorage,
                                appOwnTempFiles = ownTemps,
                                scanResult = scanRes,
                                selectedUris = emptySet()
                            )
                        }
                    },
                    onFailure = { err ->
                        if (err is CancellationException) throw err
                        _uiState.update {
                            it.copy(
                                scanStatus = StorageScanStatus.ERROR,
                                isPaused = false,
                                storageSnapshot = freshStorage,
                                appOwnTempFiles = ownTemps,
                                permissionStatus = storageCleanerRepository.getStoragePermissionStatus(),
                                errorMessage = err.message ?: "Unable to complete full shared-storage scan."
                            )
                        }
                    }
                )
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        scanStatus = StorageScanStatus.CANCELLED,
                        isPaused = false,
                        scanCurrentFileName = "Scan cancelled"
                    )
                }
            }
        }
    }

    fun togglePauseScan() {
        val current = _uiState.value.scanStatus
        if (current == StorageScanStatus.SCANNING) {
            pausedFlag = true
            _uiState.update { it.copy(scanStatus = StorageScanStatus.PAUSED, isPaused = true) }
        } else if (current == StorageScanStatus.PAUSED) {
            pausedFlag = false
            _uiState.update { it.copy(scanStatus = StorageScanStatus.SCANNING, isPaused = false) }
        }
    }

    fun cancelScan() {
        pausedFlag = false
        scanJob?.cancel()
        scanJob = null
        _uiState.update {
            it.copy(
                scanStatus = StorageScanStatus.CANCELLED,
                isPaused = false,
                scanCurrentFileName = "Scan cancelled"
            )
        }
    }

    fun onFolderSelected(uriString: String) {
        viewModelScope.launch {
            settingsRepository.setSafTreeUri(uriString)
            _uiState.update {
                it.copy(
                    safTreeUriString = uriString,
                    usingLimitedFallback = true,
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

        pausedFlag = false
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val settings = settingsRepository.getSettings()
            val thresholdBytes = settings.largeFileThresholdMb.toLong() * 1024L * 1024L
            _uiState.update {
                it.copy(
                    scanStatus = StorageScanStatus.SCANNING,
                    isPaused = false,
                    scanProgressCount = 0,
                    scanCurrentFileName = "",
                    errorMessage = null,
                    selectedUris = emptySet(),
                    showConfirmationScreen = false,
                    visiblePageSize = StorageUiState.PAGE_SIZE
                )
            }

            try {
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
                                scanStatus = StorageScanStatus.COMPLETED,
                                isPaused = false,
                                storageSnapshot = freshStorage,
                                appOwnTempFiles = ownTemps,
                                scanResult = scanRes,
                                selectedUris = emptySet()
                            )
                        }
                    },
                    onFailure = { err ->
                        if (err is CancellationException) throw err
                        _uiState.update {
                            it.copy(
                                scanStatus = StorageScanStatus.ERROR,
                                isPaused = false,
                                storageSnapshot = freshStorage,
                                appOwnTempFiles = ownTemps,
                                errorMessage = err.message ?: "Unable to scan selected folder."
                            )
                        }
                    }
                )
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        scanStatus = StorageScanStatus.CANCELLED,
                        isPaused = false,
                        scanCurrentFileName = "Scan cancelled"
                    )
                }
            }
        }
    }

    fun setFilter(tab: StorageFilterTab) {
        _uiState.update { it.copy(activeFilter = tab, visiblePageSize = StorageUiState.PAGE_SIZE) }
    }

    fun setSortOption(option: StorageSortOption) {
        _uiState.update { it.copy(sortOption = option) }
    }

    fun loadMoreItems() {
        _uiState.update { it.copy(visiblePageSize = it.visiblePageSize + StorageUiState.PAGE_SIZE) }
    }

    fun toggleCoverageDetails() {
        _uiState.update { it.copy(showCoverageDetails = !it.showCoverageDetails) }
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
                    !item.isDirectory &&
                        StorageFileCategory.TEMPORARY in item.categories &&
                        !StorageFileClassifier.isExcludedImageOrVideo(item.name, item.mimeType) &&
                        !StorageFileClassifier.isProtectedPath(item.relativePath)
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
                        summary = "User-confirmed cleanup deleted ${outcome.deletedCount} item(s), reclaiming ${Formatters.formatBytes(outcome.freedBytes)}" +
                            if (outcome.failedCount > 0) " (${outcome.failedCount} failed)." else ".",
                        recommendationsSnapshot = freshSys.healthReport.recommendations.map { it.title }
                    )
                )
            }

            val actuallyDeleted = outcome.itemResults
                .filter { it.deleted }
                .map { it.uriString }
                .toSet()
                .ifEmpty {
                    if (outcome.failedCount == 0) toDelete.map { it.uriString }.toSet() else emptySet()
                }
            val currentScan = _uiState.value.scanResult
            val prunedScan = currentScan?.copy(
                items = currentScan.items.filterNot { it.uriString in actuallyDeleted }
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

    // --- Audio Cleaner actions ---

    fun setAudioFilter(filter: AudioFilterTab) {
        _uiState.update { it.copy(audioFilter = filter) }
    }

    fun selectDuplicateAudioOnly() {
        _uiState.update { state ->
            val dups = state.scanResult?.items.orEmpty()
                .filter { item ->
                    StorageFileClassifier.isAudioItem(item) &&
                        !StorageFileClassifier.isPersonalAudioPath(item.relativePath) &&
                        (StorageFileCategory.AUDIO_DUPLICATE in item.categories || StorageFileCategory.DUPLICATE in item.categories)
                }
                .map { it.uriString }
                .toSet()
            state.copy(selectedUris = dups)
        }
    }

    fun selectTemporaryAudioOnly() {
        _uiState.update { state ->
            val temps = state.scanResult?.items.orEmpty()
                .filter { item ->
                    StorageFileClassifier.isAudioItem(item) &&
                        (StorageFileCategory.AUDIO_TEMPORARY in item.categories || StorageFileCategory.TEMPORARY in item.categories)
                }
                .map { it.uriString }
                .toSet()
            state.copy(selectedUris = temps)
        }
    }

    // --- AI File Management Agent actions ---

    fun submitAgentPrompt(prompt: String) {
        val scan = _uiState.value.scanResult
        if (scan == null) {
            _uiState.update {
                it.copy(agentConversationReply = "Jalankan Full Device Scan terlebih dahulu agar AI menganalisis file asli Anda.")
            }
            return
        }
        val plan = FolderOrganizerEngine.buildPlanForIntent(prompt, scan)
        _uiState.update {
            it.copy(
                pendingAgentPlan = plan.takeIf { p -> p.actions.isNotEmpty() },
                agentConversationReply = plan.summary,
                aiErrorMessage = null
            )
        }
    }

    fun proposeQuickAction(planBuilder: (StorageScanResult) -> AgentActionPlan) {
        val scan = _uiState.value.scanResult
        if (scan == null) {
            _uiState.update { it.copy(agentConversationReply = "Jalankan scan terlebih dahulu di tab Scanner.") }
            return
        }
        val validated = com.nuvora.boost.domain.agent.AiActionValidator.validatePlan(planBuilder(scan), scan)
        _uiState.update {
            it.copy(
                pendingAgentPlan = validated.takeIf { p -> p.actions.isNotEmpty() },
                agentConversationReply = validated.summary,
                lastAgentReport = null
            )
        }
    }

    fun dismissPendingAgentPlan() {
        _uiState.update { it.copy(pendingAgentPlan = null) }
    }

    fun approveAndExecutePendingPlan() {
        val plan = _uiState.value.pendingAgentPlan ?: return
        val scan = _uiState.value.scanResult ?: return
        if (_uiState.value.isExecutingAgentPlan) return

        viewModelScope.launch {
            _uiState.update { it.copy(isExecutingAgentPlan = true, aiErrorMessage = null) }
            val report = storageCleanerRepository.executeAgentPlan(plan, scan)
            val freshStorage = monitorRepository.captureStorageSnapshot()

            val deletedFileIds = report.results
                .filter { it.success && (it.action.type == AgentActionType.DELETE_FILE || it.action.type == AgentActionType.DELETE_EMPTY_FOLDER) }
                .mapNotNull { it.action.fileId }
                .toSet()

            val updatedScan = scan.copy(
                items = scan.items.filterNot { it.fileId in deletedFileIds }
            )

            if (report.succeededCount > 0) {
                val settings = settingsRepository.getSettings()
                val freshSys = monitorRepository.captureSystemSnapshot(settings.activeProfile)
                historyRepository.addRecord(
                    HistoryRecord(
                        timestampMillis = report.executedAtMillis,
                        eventType = HistoryEventType.STORAGE_CLEANUP,
                        healthScore = freshSys.healthReport.overallScore,
                        availableRamBytes = freshSys.ram.availableBytes,
                        availableStorageBytes = freshStorage.availableBytes,
                        storageDeltaBytes = report.freedBytes,
                        batteryTempCelsius = freshSys.batteryThermal.temperatureCelsius,
                        summary = "AI Agent '${report.planTitle}': ${report.succeededCount} succeeded, ${report.failedCount} failed (freed ${Formatters.formatBytes(report.freedBytes)}).",
                        recommendationsSnapshot = freshSys.healthReport.recommendations.map { it.title }
                    )
                )
            }

            _uiState.update {
                it.copy(
                    isExecutingAgentPlan = false,
                    pendingAgentPlan = null,
                    lastAgentReport = report,
                    lastRollbackRecords = report.rollbackRecords.ifEmpty { it.lastRollbackRecords },
                    scanResult = updatedScan,
                    storageSnapshot = freshStorage,
                    agentConversationReply = "Selesai: ${report.succeededCount} berhasil, ${report.failedCount} gagal" +
                        if (report.freedBytes > 0L) " (dibebaskan ${Formatters.formatBytes(report.freedBytes)})." else "."
                )
            }
        }
    }

    fun undoLastAgentBatch() {
        val records = _uiState.value.lastRollbackRecords
        if (records.isEmpty() || _uiState.value.isExecutingAgentPlan) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExecutingAgentPlan = true) }
            val (restored, failed) = storageCleanerRepository.undoAgentRollback(records)
            _uiState.update {
                it.copy(
                    isExecutingAgentPlan = false,
                    lastRollbackRecords = if (failed == 0) emptyList() else records,
                    agentConversationReply = "Rollback selesai: $restored file dikembalikan, $failed gagal."
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        scanJob?.cancel()
    }

    class Factory(
        private val monitorRepository: DeviceMonitorRepository,
        private val storageCleanerRepository: StorageCleanerRepository,
        private val settingsRepository: SettingsRepository,
        private val historyRepository: HistoryRepository,
        private val appManagerRepository: AppManagerRepository? = null,
        private val aiAssistant: AiStorageAssistant = LocalOfflineAiStorageAssistant()
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StorageViewModel(
                monitorRepository = monitorRepository,
                storageCleanerRepository = storageCleanerRepository,
                settingsRepository = settingsRepository,
                historyRepository = historyRepository,
                aiAssistant = aiAssistant,
                appManagerRepository = appManagerRepository
            ) as T
        }
    }
}
