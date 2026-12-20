package com.nuvora.boost.data.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.domain.analyzer.StorageFileClassifier
import com.nuvora.boost.domain.model.CleanupOutcome
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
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
    private val dispatchers: DispatcherProvider
) : StorageCleanerRepository {

    companion object {
        // Bound traversal so huge SD/folder trees never exhaust heap on a 4 GB RAM device
        private const val MAX_SCANNED_FILES = 3_500
        private const val MAX_HASH_BYTES_PER_FILE = 64L * 1024L * 1024L // Full SHA-256 up to 64 MB; sampled digest above
    }

    override suspend fun scanSafDirectory(
        treeUriString: String,
        largeFileThresholdBytes: Long,
        onProgress: (scannedCount: Int, currentName: String) -> Unit
    ): Result<StorageScanResult> = withContext(dispatchers.io) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val rootDoc = DocumentFile.fromTreeUri(appContext, treeUri)
                ?: throw IllegalStateException("Selected folder is no longer accessible. Please re-select folder.")

            if (!rootDoc.exists() || !rootDoc.canRead()) {
                throw SecurityException("Folder access permission was revoked. Please grant folder access again.")
            }

            val rootName = rootDoc.name ?: "Selected Folder"
            val discovered = ArrayList<RawDocItem>(256)
            var totalScannedFiles = 0
            var totalScannedBytes = 0L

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

                    if (child.isDirectory) {
                        // Skip hidden system/thumbnail metadata directories unless clearly temporary
                        if (!name.startsWith(".trashed", ignoreCase = true)) {
                            queue.add(child to relPath)
                        }
                    } else if (child.isFile) {
                        totalScannedFiles++
                        val size = child.length().coerceAtLeast(0L)
                        totalScannedBytes += size

                        if (totalScannedFiles % 20 == 1) {
                            onProgress(totalScannedFiles, name)
                        }

                        val categories = mutableSetOf<StorageFileCategory>()
                        if (size >= largeFileThresholdBytes) {
                            categories += StorageFileCategory.LARGE_FILE
                        }
                        if (StorageFileClassifier.isInDownloadsPath(rootName, relPath)) {
                            categories += StorageFileCategory.DOWNLOAD
                        }
                        if (StorageFileClassifier.isTemporaryFileName(name)) {
                            categories += StorageFileCategory.TEMPORARY
                        }

                        discovered += RawDocItem(
                            item = ScannableFileItem(
                                uriString = child.uri.toString(),
                                name = name,
                                relativePath = relPath,
                                sizeBytes = size,
                                lastModifiedMillis = child.lastModified(),
                                mimeType = child.type,
                                categories = categories
                            )
                        )
                    }

                    if (totalScannedFiles >= MAX_SCANNED_FILES) break
                }
            }

            // Two-stage duplicate check: hashes ONLY files sharing identical byte size
            val allRawItems = discovered.map { it.item }
            val (withDuplicates, duplicateRedundantBytes) = StorageFileClassifier.attachDuplicates(
                rawItems = allRawItems,
                hashProvider = { candidate ->
                    computeContentFingerprint(Uri.parse(candidate.uriString), candidate.sizeBytes)
                }
            )

            // Keep only actionable items (Large, Downloads, Duplicate, Temporary) sorted by size desc
            val actionableItems = withDuplicates
                .filter { it.categories.isNotEmpty() }
                .sortedByDescending { it.sizeBytes }

            val largeBytes = actionableItems
                .filter { StorageFileCategory.LARGE_FILE in it.categories }
                .sumOf { it.sizeBytes }
            val downloadsBytes = actionableItems
                .filter { StorageFileCategory.DOWNLOAD in it.categories }
                .sumOf { it.sizeBytes }
            val tempBytes = actionableItems
                .filter { StorageFileCategory.TEMPORARY in it.categories }
                .sumOf { it.sizeBytes }

            StorageScanResult(
                rootName = rootName,
                rootUriString = treeUriString,
                totalScannedFiles = totalScannedFiles,
                totalScannedBytes = totalScannedBytes,
                items = actionableItems,
                largeFilesBytes = largeBytes,
                downloadsBytes = downloadsBytes,
                duplicateRedundantBytes = duplicateRedundantBytes,
                temporaryBytes = tempBytes,
                scannedAtMillis = System.currentTimeMillis()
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
                        categories = setOf(StorageFileCategory.TEMPORARY)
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

            for (item in items) {
                currentCoroutineContext().ensureActive()
                val uri = runCatching { Uri.parse(item.uriString) }.getOrNull()
                val deleted = if (uri == null) {
                    false
                } else if (uri.scheme == "file") {
                    val file = uri.path?.let(::File)
                    file != null && file.exists() && runCatching { file.delete() }.getOrDefault(false)
                } else {
                    val doc = DocumentFile.fromSingleUri(appContext, uri)
                    doc != null && doc.exists() && runCatching { doc.delete() }.getOrDefault(false)
                }

                if (deleted) {
                    deletedCount++
                    freedBytes += item.sizeBytes
                } else {
                    failedCount++
                }
            }

            val storageAfter = monitorRepository.captureStorageSnapshot().availableBytes
            CleanupOutcome(
                deletedCount = deletedCount,
                failedCount = failedCount,
                freedBytes = freedBytes,
                storageBeforeAvailableBytes = storageBefore,
                storageAfterAvailableBytes = storageAfter,
                timestampMillis = System.currentTimeMillis()
            )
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

    private data class RawDocItem(val item: ScannableFileItem)
}
