package com.nuvora.boost.data.storage

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.data.agent.AndroidFileAgentExecutor
import com.nuvora.boost.data.device.AndroidDeviceProfileProvider
import com.nuvora.boost.domain.agent.AgentActionPlan
import com.nuvora.boost.domain.agent.AgentBatchExecutionReport
import com.nuvora.boost.domain.agent.AgentRollbackRecord
import com.nuvora.boost.domain.analyzer.StorageFileClassifier
import com.nuvora.boost.domain.model.CleanupItemResult
import com.nuvora.boost.domain.model.CleanupOutcome
import com.nuvora.boost.domain.model.InaccessibleLocationInfo
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import com.nuvora.boost.domain.model.StoragePermissionStatus
import com.nuvora.boost.domain.model.StorageScanMode
import com.nuvora.boost.domain.model.StorageScanResult
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.StorageCleanerRepository
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

class SafStorageCleanerRepository(
    private val appContext: Context,
    private val monitorRepository: DeviceMonitorRepository,
    private val dispatchers: DispatcherProvider,
    private val deviceProfileProvider: AndroidDeviceProfileProvider = AndroidDeviceProfileProvider(appContext)
) : StorageCleanerRepository {

    companion object {
        // Bound SAF traversal so huge folder trees never exhaust heap on low-RAM devices
        private const val MAX_SCANNED_FILES = 3_500
        private const val MAX_HASH_BYTES_PER_FILE = 64L * 1024L * 1024L
    }

    private val memoryTier by lazy { deviceProfileProvider.capture().memoryTier }
    private val metadataCache by lazy { FileMetadataCache(maxEntries = memoryTier.recommendedCacheEntries) }
    private val sharedStorageScanner by lazy {
        SharedStorageScanner(
            metadataCache = metadataCache,
            maxScannedFiles = memoryTier.recommendedMaxScanFiles,
            maxConcurrentHashes = memoryTier.recommendedHashConcurrency
        )
    }
    private val systemStorageInspector = SystemStorageInspector(appContext, dispatchers)
    private val agentExecutor = AndroidFileAgentExecutor(dispatchers)

    override fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val readGranted = ContextCompat.checkSelfPermission(
                appContext, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            val writeGranted = ContextCompat.checkSelfPermission(
                appContext, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            readGranted && writeGranted
        }
    }

    override fun getStoragePermissionStatus(): StoragePermissionStatus {
        return if (hasAllFilesAccess()) {
            StoragePermissionStatus.GRANTED
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            StoragePermissionStatus.DENIED
        } else {
            StoragePermissionStatus.LEGACY_REQUIRED
        }
    }

    override suspend fun scanFullSharedStorage(
        largeFileThresholdBytes: Long,
        isPaused: () -> Boolean,
        onProgress: (scannedCount: Int, currentName: String) -> Unit
    ): Result<StorageScanResult> = withContext(dispatchers.io) {
        if (!hasAllFilesAccess()) {
            return@withContext Result.failure(
                SecurityException("All files access permission is required for a full shared-storage scan.")
            )
        }
        runCatching {
            sharedStorageScanner.scanSharedStorage(
                rootDir = Environment.getExternalStorageDirectory(),
                largeFileThresholdBytes = largeFileThresholdBytes,
                isPaused = isPaused,
                onProgress = onProgress
            )
        }
    }

    override suspend fun scanSafDirectory(
        treeUriString: String,
        largeFileThresholdBytes: Long,
        onProgress: (scannedCount: Int, currentName: String) -> Unit
    ): Result<StorageScanResult> = withContext(dispatchers.io) {
        runCatching {
            val startMillis = System.currentTimeMillis()
            val treeUri = Uri.parse(treeUriString)
            val rootDoc = DocumentFile.fromTreeUri(appContext, treeUri)
                ?: throw IllegalStateException("Selected folder is no longer accessible. Please re-select folder.")

            if (!rootDoc.exists() || !rootDoc.canRead()) {
                throw SecurityException("Folder access permission was revoked. Please grant folder access again.")
            }

            val rootName = rootDoc.name ?: "Selected Folder"
            val discovered = ArrayList<ScannableFileItem>(256)
            var totalScannedFiles = 0
            var totalScannedBytes = 0L
            var excludedMediaCount = 0
            var excludedSystemCount = 0
            var scanLimitReached = false

            val queue = ArrayDeque<Pair<DocumentFile, String>>()
            queue.add(rootDoc to "")

            while (queue.isNotEmpty() && totalScannedFiles < MAX_SCANNED_FILES) {
                currentCoroutineContext().ensureActive()
                val (currentDir, prefix) = queue.removeFirst()
                val children = runCatching { currentDir.listFiles() }.getOrDefault(emptyArray())

                for (child in children) {
                    currentCoroutineContext().ensureActive()
                    val name = child.name ?: continue
                    val relPath = if (prefix.isEmpty()) name else "$prefix/$name"

                    if (StorageFileClassifier.isProtectedPath(relPath)) {
                        excludedSystemCount++
                        continue
                    }

                    if (child.isDirectory) {
                        if (StorageFileClassifier.isExcludedMediaDirectory(name, isTopLevel = prefix.isEmpty())) {
                            excludedMediaCount++
                        } else {
                            queue.add(child to relPath)
                        }
                    } else if (child.isFile) {
                        val mime = child.type
                        if (StorageFileClassifier.isExcludedImageOrVideo(name, mime)) {
                            excludedMediaCount++
                            continue
                        }

                        totalScannedFiles++
                        val size = child.length().coerceAtLeast(0L)
                        val lastMod = child.lastModified()
                        totalScannedBytes += size

                        if (totalScannedFiles % 20 == 1) {
                            onProgress(totalScannedFiles, name)
                        }

                        val categories = StorageFileClassifier.classifyFile(
                            rootName = rootName,
                            relativePath = relPath,
                            fileName = name,
                            sizeBytes = size,
                            lastModifiedMillis = lastMod,
                            largeFileThresholdBytes = largeFileThresholdBytes,
                            nowMillis = startMillis
                        )
                        val reason = StorageFileClassifier.buildClassificationReason(
                            categories = categories,
                            largeFileThresholdBytes = largeFileThresholdBytes,
                            lastModifiedMillis = lastMod,
                            nowMillis = startMillis,
                            duplicateGroupHash = null,
                            isDirectory = false
                        )

                        val docUri = child.uri.toString()
                        discovered += ScannableFileItem(
                            uriString = docUri,
                            name = name,
                            relativePath = relPath,
                            sizeBytes = size,
                            lastModifiedMillis = lastMod,
                            mimeType = mime,
                            categories = categories,
                            classificationReason = reason,
                            fileExtension = StorageFileClassifier.extractExtension(name),
                            fileId = StorageFileClassifier.stableFileId(docUri),
                            parentPath = StorageFileClassifier.extractParentPath(relPath)
                        )
                    }

                    if (totalScannedFiles >= MAX_SCANNED_FILES) {
                        scanLimitReached = true
                        break
                    }
                }
            }

            // Two-stage duplicate check: hashes ONLY non-media files sharing identical byte size
            val (withDuplicates, duplicateRedundantBytes) = StorageFileClassifier.attachDuplicates(
                rawItems = discovered,
                hashProvider = { candidate ->
                    computeContentFingerprint(Uri.parse(candidate.uriString), candidate.sizeBytes)
                }
            )

            val sortedItems = withDuplicates
                .map { item ->
                    if (StorageFileCategory.DUPLICATE in item.categories) {
                        item.copy(
                            classificationReason = StorageFileClassifier.buildClassificationReason(
                                categories = item.categories,
                                largeFileThresholdBytes = largeFileThresholdBytes,
                                lastModifiedMillis = item.lastModifiedMillis,
                                nowMillis = startMillis,
                                duplicateGroupHash = item.duplicateGroupHash,
                                isDirectory = false
                            )
                        )
                    } else {
                        item
                    }
                }
                .sortedByDescending { it.sizeBytes }

            val durationMillis = (System.currentTimeMillis() - startMillis).coerceAtLeast(0L)

            StorageScanResult(
                rootName = rootName,
                rootUriString = treeUriString,
                totalScannedFiles = totalScannedFiles,
                totalScannedBytes = totalScannedBytes,
                items = sortedItems,
                largeFilesBytes = sortedItems.filter { StorageFileCategory.LARGE_FILE in it.categories }.sumOf { it.sizeBytes },
                downloadsBytes = sortedItems.filter { StorageFileCategory.DOWNLOAD in it.categories }.sumOf { it.sizeBytes },
                duplicateRedundantBytes = duplicateRedundantBytes,
                temporaryBytes = sortedItems.filter { StorageFileCategory.TEMPORARY in it.categories }.sumOf { it.sizeBytes },
                scannedAtMillis = System.currentTimeMillis(),
                scanDurationMillis = durationMillis,
                scanMode = StorageScanMode.SAF_FOLDER,
                excludedMediaCount = excludedMediaCount,
                excludedSystemCount = excludedSystemCount,
                apkBytes = sortedItems.filter { StorageFileCategory.APK_INSTALLER in it.categories }.sumOf { it.sizeBytes },
                archiveBytes = sortedItems.filter { StorageFileCategory.ARCHIVE in it.categories }.sumOf { it.sizeBytes },
                documentsBytes = sortedItems.filter { StorageFileCategory.DOCUMENT in it.categories }.sumOf { it.sizeBytes },
                residualBytes = sortedItems.filter { StorageFileCategory.APP_RESIDUAL in it.categories }.sumOf { it.sizeBytes },
                inaccessibleLocations = listOf(
                    InaccessibleLocationInfo("Outside Selected Folder", "SAF mode only inspects the single folder you chose.")
                ),
                scanLimitReached = scanLimitReached
            )
        }
    }

    override suspend fun scanAppOwnTemporaryFiles(): List<ScannableFileItem> = withContext(dispatchers.io) {
        val results = mutableListOf<ScannableFileItem>()
        val roots = listOfNotNull(appContext.cacheDir, appContext.externalCacheDir)
        roots.forEach { dir ->
            dir.walkTopDown().maxDepth(4).forEach { file ->
                if (file.isFile && file.length() > 0L) {
                    results += ScannableFileItem(
                        uriString = Uri.fromFile(file).toString(),
                        name = file.name,
                        relativePath = "NuvoraCache/${file.name}",
                        sizeBytes = file.length(),
                        lastModifiedMillis = file.lastModified(),
                        mimeType = "application/octet-stream",
                        categories = setOf(StorageFileCategory.TEMPORARY),
                        classificationReason = "Nuvora Boost internal cache file (safe to clear)",
                        fileExtension = StorageFileClassifier.extractExtension(file.name)
                    )
                }
            }
        }
        results
    }

    override suspend fun deleteSelectedFiles(items: List<ScannableFileItem>): CleanupOutcome =
        withContext(dispatchers.io) {
            val storageBefore = monitorRepository.captureStorageSnapshot().availableBytes
            var deletedCount = 0
            var failedCount = 0
            var freedBytes = 0L
            val itemResults = mutableListOf<CleanupItemResult>()

            for (item in items) {
                currentCoroutineContext().ensureActive()

                // Hard safety invariants — refuse regardless of caller state
                if (StorageFileClassifier.isProtectedPath(item.relativePath)) {
                    failedCount++
                    itemResults += CleanupItemResult(item.uriString, item.name, item.sizeBytes, false, "Protected system path")
                    continue
                }
                if (!item.isDirectory && StorageFileClassifier.isExcludedImageOrVideo(item.name, item.mimeType)) {
                    failedCount++
                    itemResults += CleanupItemResult(item.uriString, item.name, item.sizeBytes, false, "Images and videos are never deleted")
                    continue
                }

                val uri = runCatching { Uri.parse(item.uriString) }.getOrNull()
                var errorReason: String? = null
                val deleted = if (uri == null) {
                    errorReason = "Invalid file reference"
                    false
                } else if (uri.scheme == "file") {
                    val file = uri.path?.let(::File)
                    if (file == null || !file.exists()) {
                        errorReason = "File no longer exists"
                        false
                    } else if (item.isDirectory) {
                        val isEmpty = file.isDirectory && (file.list()?.isEmpty() == true)
                        if (!isEmpty) {
                            errorReason = "Directory is no longer empty"
                            false
                        } else {
                            runCatching { file.delete() }.getOrDefault(false)
                                .also { if (!it) errorReason = "Permission denied or locked" }
                        }
                    } else {
                        runCatching { file.delete() }.getOrDefault(false)
                            .also { if (!it) errorReason = "Permission denied or file in use" }
                    }
                } else {
                    val doc = DocumentFile.fromSingleUri(appContext, uri)
                    if (doc == null || !doc.exists()) {
                        errorReason = "Document no longer exists"
                        false
                    } else {
                        runCatching { doc.delete() }.getOrDefault(false)
                            .also { if (!it) errorReason = "SAF provider denied deletion" }
                    }
                }

                if (deleted) {
                    deletedCount++
                    freedBytes += item.sizeBytes
                    itemResults += CleanupItemResult(item.uriString, item.name, item.sizeBytes, true, null)
                } else {
                    failedCount++
                    itemResults += CleanupItemResult(item.uriString, item.name, item.sizeBytes, false, errorReason ?: "Deletion failed")
                }
            }

            val storageAfter = monitorRepository.captureStorageSnapshot().availableBytes
            CleanupOutcome(
                deletedCount = deletedCount,
                failedCount = failedCount,
                freedBytes = freedBytes,
                storageBeforeAvailableBytes = storageBefore,
                storageAfterAvailableBytes = storageAfter,
                timestampMillis = System.currentTimeMillis(),
                itemResults = itemResults
            )
        }

    override suspend fun inspectSystemStorage() = systemStorageInspector.inspect()

    override suspend fun executeAgentPlan(
        plan: AgentActionPlan,
        authoritativeScan: StorageScanResult
    ): AgentBatchExecutionReport = agentExecutor.executeApprovedPlan(plan, authoritativeScan)

    override suspend fun undoAgentRollback(records: List<AgentRollbackRecord>): Pair<Int, Int> =
        agentExecutor.undoRollbackRecords(records)

    override fun clearMetadataCache() {
        metadataCache.clear()
    }

    private fun computeContentFingerprint(uri: Uri, sizeBytes: Long): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(sizeBytes.toString().toByteArray())
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            val buffer = ByteArray(32 * 1024)
            var totalRead = 0L
            while (totalRead < MAX_HASH_BYTES_PER_FILE) {
                val read = stream.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                totalRead += read
            }
        } ?: return@runCatching null

        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()
}
