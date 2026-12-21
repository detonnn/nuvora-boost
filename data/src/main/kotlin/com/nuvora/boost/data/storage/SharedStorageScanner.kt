package com.nuvora.boost.data.storage

import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import com.nuvora.boost.domain.analyzer.StorageFileClassifier
import com.nuvora.boost.domain.model.InaccessibleLocationInfo
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import com.nuvora.boost.domain.model.StorageScanMode
import com.nuvora.boost.domain.model.StorageScanResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Locale

/**
 * Genuine, low-resource shared-storage scanner designed for Android 10–15
 * and calibrated for low-end devices (Realme C15 / Helio G35 / 4 GB RAM / eMMC 5.1).
 *
 * Guarantees:
 * - Never follows symbolic links or escapes shared-storage root canonical path.
 * - Never scans or reads contents of photos, images, videos, or thumbnails.
 * - Never accesses Android/data, Android/obb, or protected system directories.
 * - Bounded concurrency (2 parallel hashers) with streaming 32 KB buffer.
 * - Cooperative pause & cancellation support.
 */
class SharedStorageScanner(
    private val metadataCache: FileMetadataCache,
    private val maxScannedFiles: Int = MAX_SCANNED_FILES,
    private val maxConcurrentHashes: Int = MAX_CONCURRENT_HASHES
) {
    companion object {
        const val MAX_SCANNED_FILES = 10_000
        const val MAX_HASH_BYTES_PER_FILE = 64L * 1024L * 1024L
        private const val HASH_BUFFER_SIZE = 32 * 1024
        private const val MAX_CONCURRENT_HASHES = 2
        private const val PAUSE_POLL_INTERVAL_MS = 150L
    }

    suspend fun scanSharedStorage(
        rootDir: File = Environment.getExternalStorageDirectory(),
        largeFileThresholdBytes: Long,
        isPaused: () -> Boolean,
        onProgress: (scannedCount: Int, currentName: String) -> Unit
    ): StorageScanResult {
        val startMillis = System.currentTimeMillis()
        val canonicalRoot = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        val rootPrefix = if (canonicalRoot.endsWith(File.separator)) canonicalRoot else "$canonicalRoot${File.separator}"

        val discoveredFiles = ArrayList<ScannableFileItem>(512)
        val emptyDirectories = ArrayList<ScannableFileItem>(64)
        val inaccessible = mutableListOf<InaccessibleLocationInfo>()
        val scanErrors = mutableListOf<String>()

        // Explicitly document Android-protected directories upfront
        inaccessible += InaccessibleLocationInfo(
            path = "Android/data",
            reason = "Protected by Android Scoped Storage (other apps' private data)."
        )
        inaccessible += InaccessibleLocationInfo(
            path = "Android/obb",
            reason = "Protected by Android Scoped Storage (game expansion files)."
        )

        var totalScannedFiles = 0
        var totalScannedBytes = 0L
        var excludedMediaCount = 0
        var excludedSystemCount = 0
        var directoriesInspected = 0
        var directoriesSkipped = 2 // Android/data and Android/obb
        var scanLimitReached = false

        val queue = ArrayDeque<Pair<File, String>>()
        queue.add(rootDir to "")

        while (queue.isNotEmpty()) {
            awaitIfPaused(isPaused)
            currentCoroutineContext().ensureActive()

            if (totalScannedFiles >= maxScannedFiles) {
                scanLimitReached = true
                break
            }

            val (currentDir, prefix) = queue.removeFirst()
            directoriesInspected++
            val children = try {
                currentDir.listFiles()
            } catch (sec: SecurityException) {
                val loc = prefix.ifEmpty { currentDir.name }
                inaccessible += InaccessibleLocationInfo(
                    path = loc,
                    reason = "Permission denied by Android security policy."
                )
                scanErrors += "$loc: ${sec.message ?: "SecurityException"}"
                excludedSystemCount++
                directoriesSkipped++
                continue
            } catch (ex: Exception) {
                val loc = prefix.ifEmpty { currentDir.name }
                scanErrors += "$loc: ${ex.message ?: ex.javaClass.simpleName}"
                directoriesSkipped++
                continue
            }

            if (children == null) {
                if (prefix.isNotEmpty()) {
                    inaccessible += InaccessibleLocationInfo(
                        path = prefix,
                        reason = "Directory is unreadable or restricted."
                    )
                    excludedSystemCount++
                    directoriesSkipped++
                }
                continue
            }

            if (children.isEmpty() && prefix.isNotEmpty()) {
                if (!StorageFileClassifier.isExcludedThumbnailDirectory(currentDir.name) &&
                    !StorageFileClassifier.isProtectedPath(prefix)
                ) {
                    val categories = setOf(StorageFileCategory.EMPTY_DIRECTORY)
                    val dirUri = Uri.fromFile(currentDir).toString()
                    emptyDirectories += ScannableFileItem(
                        uriString = dirUri,
                        name = currentDir.name,
                        relativePath = prefix,
                        sizeBytes = 0L,
                        lastModifiedMillis = currentDir.lastModified(),
                        mimeType = "inode/directory",
                        categories = categories,
                        isDirectory = true,
                        classificationReason = StorageFileClassifier.buildClassificationReason(
                            categories = categories,
                            largeFileThresholdBytes = largeFileThresholdBytes,
                            lastModifiedMillis = currentDir.lastModified(),
                            nowMillis = startMillis,
                            duplicateGroupHash = null,
                            isDirectory = true
                        ),
                        fileId = StorageFileClassifier.stableFileId(dirUri),
                        parentPath = StorageFileClassifier.extractParentPath(prefix)
                    )
                }
                continue
            }

            for (child in children) {
                awaitIfPaused(isPaused)
                currentCoroutineContext().ensureActive()

                if (totalScannedFiles >= MAX_SCANNED_FILES) {
                    scanLimitReached = true
                    break
                }

                // Never follow symbolic links
                val isSymlink = runCatching { Files.isSymbolicLink(child.toPath()) }.getOrDefault(false)
                if (isSymlink) {
                    excludedSystemCount++
                    if (child.isDirectory) directoriesSkipped++
                    continue
                }

                // Stay strictly inside shared-storage root boundary
                val childCanonical = runCatching { child.canonicalPath }.getOrNull() ?: continue
                if (childCanonical != canonicalRoot && !childCanonical.startsWith(rootPrefix)) {
                    excludedSystemCount++
                    if (child.isDirectory) directoriesSkipped++
                    continue
                }

                val name = child.name
                val relPath = if (prefix.isEmpty()) name else "$prefix/$name"

                if (StorageFileClassifier.isProtectedPath(relPath)) {
                    excludedSystemCount++
                    if (child.isDirectory) directoriesSkipped++
                    continue
                }

                if (child.isDirectory) {
                    // Only skip thumbnail/trashed dirs. Traverse mixed dirs (DCIM, Pictures, Movies, Android/media)
                    // so eligible non-media files inside them are still found without touching photos/videos.
                    if (StorageFileClassifier.isExcludedThumbnailDirectory(name)) {
                        excludedMediaCount++
                        directoriesSkipped++
                        inaccessible += InaccessibleLocationInfo(
                            path = relPath,
                            reason = "Excluded thumbnail/trash metadata folder."
                        )
                        continue
                    }
                    queue.add(child to relPath)
                } else if (child.isFile) {
                    val ext = StorageFileClassifier.extractExtension(name)
                    val mime = guessMimeType(ext)
                    if (StorageFileClassifier.isExcludedImageOrVideo(name, mime)) {
                        excludedMediaCount++
                        continue
                    }

                    totalScannedFiles++
                    val size = child.length().coerceAtLeast(0L)
                    val lastMod = child.lastModified()
                    totalScannedBytes += size

                    if (totalScannedFiles % 25 == 1) {
                        onProgress(totalScannedFiles, name)
                    }

                    val categories = StorageFileClassifier.classifyFile(
                        rootName = rootDir.name,
                        relativePath = relPath,
                        fileName = name,
                        sizeBytes = size,
                        lastModifiedMillis = lastMod,
                        largeFileThresholdBytes = largeFileThresholdBytes,
                        nowMillis = startMillis,
                        mimeType = mime
                    )

                    val reason = StorageFileClassifier.buildClassificationReason(
                        categories = categories,
                        largeFileThresholdBytes = largeFileThresholdBytes,
                        lastModifiedMillis = lastMod,
                        nowMillis = startMillis,
                        duplicateGroupHash = null,
                        isDirectory = false
                    )

                    val fileUri = Uri.fromFile(child).toString()
                    discoveredFiles += ScannableFileItem(
                        uriString = fileUri,
                        name = name,
                        relativePath = relPath,
                        sizeBytes = size,
                        lastModifiedMillis = lastMod,
                        mimeType = mime,
                        categories = categories,
                        isDirectory = false,
                        classificationReason = reason,
                        fileExtension = ext,
                        fileId = StorageFileClassifier.stableFileId(fileUri),
                        parentPath = StorageFileClassifier.extractParentPath(relPath)
                    )
                }
            }
        }

        // Bounded-concurrency streaming SHA-256 ONLY for same-size candidate files >= 4 KB
        val (enrichedWithHashes, duplicateRedundantBytes) = computeDuplicatesWithBoundedConcurrency(
            items = discoveredFiles,
            largeFileThresholdBytes = largeFileThresholdBytes,
            nowMillis = startMillis,
            isPaused = isPaused,
            onProgress = onProgress
        )

        val allItems = (enrichedWithHashes + emptyDirectories)
            .sortedWith(compareByDescending<ScannableFileItem> { it.sizeBytes }.thenBy { it.name.lowercase(Locale.US) })

        val durationMillis = (System.currentTimeMillis() - startMillis).coerceAtLeast(0L)

        return StorageScanResult(
            rootName = "Shared Storage",
            rootUriString = Uri.fromFile(rootDir).toString(),
            totalScannedFiles = totalScannedFiles,
            totalScannedBytes = totalScannedBytes,
            items = allItems,
            largeFilesBytes = allItems.filter { StorageFileCategory.LARGE_FILE in it.categories }.sumOf { it.sizeBytes },
            downloadsBytes = allItems.filter { StorageFileCategory.DOWNLOAD in it.categories }.sumOf { it.sizeBytes },
            duplicateRedundantBytes = duplicateRedundantBytes,
            temporaryBytes = allItems.filter { StorageFileCategory.TEMPORARY in it.categories }.sumOf { it.sizeBytes },
            scannedAtMillis = System.currentTimeMillis(),
            scanDurationMillis = durationMillis,
            scanMode = StorageScanMode.FULL_SHARED_STORAGE,
            excludedMediaCount = excludedMediaCount,
            excludedSystemCount = excludedSystemCount,
            emptyDirectoriesCount = emptyDirectories.size,
            apkBytes = allItems.filter { StorageFileCategory.APK_INSTALLER in it.categories }.sumOf { it.sizeBytes },
            archiveBytes = allItems.filter { StorageFileCategory.ARCHIVE in it.categories }.sumOf { it.sizeBytes },
            documentsBytes = allItems.filter { StorageFileCategory.DOCUMENT in it.categories }.sumOf { it.sizeBytes },
            residualBytes = allItems.filter { StorageFileCategory.APP_RESIDUAL in it.categories }.sumOf { it.sizeBytes },
            audioBytes = allItems.filter { StorageFileClassifier.isAudioItem(it) }.sumOf { it.sizeBytes },
            audioCount = allItems.count { StorageFileClassifier.isAudioItem(it) },
            inaccessibleLocations = inaccessible,
            wasCancelled = false,
            scanLimitReached = scanLimitReached,
            directoriesInspected = directoriesInspected,
            directoriesSkipped = directoriesSkipped,
            scanErrors = scanErrors
        )
    }

    private suspend fun computeDuplicatesWithBoundedConcurrency(
        items: List<ScannableFileItem>,
        largeFileThresholdBytes: Long,
        nowMillis: Long,
        isPaused: () -> Boolean,
        onProgress: (Int, String) -> Unit
    ): Pair<List<ScannableFileItem>, Long> {
        val candidateUris = items
            .filter { !it.isDirectory && it.sizeBytes >= 4096L && !StorageFileClassifier.isExcludedImageOrVideo(it.name, it.mimeType) }
            .groupBy { it.sizeBytes }
            .filterValues { it.size > 1 }
            .values
            .flatten()

        if (candidateUris.isEmpty()) {
            return items to 0L
        }

        val semaphore = Semaphore(maxConcurrentHashes.coerceAtLeast(1))
        val hashesByUri = HashMap<String, String>(candidateUris.size)

        coroutineScope {
            val jobs = candidateUris.mapIndexed { index, item ->
                async {
                    semaphore.withPermit {
                        awaitIfPaused(isPaused)
                        currentCoroutineContext().ensureActive()
                        if (index % 10 == 0) {
                            onProgress(items.size, "Hashing: ${item.name}")
                        }
                        val hash = computeStreamingSha256(item)
                        if (hash != null) {
                            item.uriString to hash
                        } else {
                            null
                        }
                    }
                }
            }
            jobs.awaitAll().filterNotNull().forEach { (uri, hash) ->
                hashesByUri[uri] = hash
            }
        }

        val (enriched, redundantBytes) = StorageFileClassifier.attachDuplicates(
            rawItems = items,
            hashProvider = { hashesByUri[it.uriString] }
        )

        val withReasons = enriched.map { item ->
            if (StorageFileCategory.DUPLICATE in item.categories) {
                item.copy(
                    classificationReason = StorageFileClassifier.buildClassificationReason(
                        categories = item.categories,
                        largeFileThresholdBytes = largeFileThresholdBytes,
                        lastModifiedMillis = item.lastModifiedMillis,
                        nowMillis = nowMillis,
                        duplicateGroupHash = item.duplicateGroupHash,
                        isDirectory = item.isDirectory
                    )
                )
            } else {
                item
            }
        }

        return withReasons to redundantBytes
    }

    private suspend fun computeStreamingSha256(item: ScannableFileItem): String? {
        val path = Uri.parse(item.uriString).path ?: return null
        val file = File(path)
        if (!file.exists() || !file.canRead()) return null

        val canonical = runCatching { file.canonicalPath }.getOrDefault(path)
        metadataCache.getIfValid(canonical, item.sizeBytes, item.lastModifiedMillis)?.let { cached ->
            return cached
        }

        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(item.sizeBytes.toString().toByteArray())
            FileInputStream(file).use { stream ->
                val buffer = ByteArray(HASH_BUFFER_SIZE)
                var totalRead = 0L
                while (totalRead < MAX_HASH_BYTES_PER_FILE) {
                    currentCoroutineContext().ensureActive()
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                    totalRead += read
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            metadataCache.put(canonical, item.sizeBytes, item.lastModifiedMillis, hex)
            hex
        }.getOrNull()
    }

    private suspend fun awaitIfPaused(isPaused: () -> Boolean) {
        while (isPaused()) {
            currentCoroutineContext().ensureActive()
            delay(PAUSE_POLL_INTERVAL_MS)
        }
    }

    private fun guessMimeType(ext: String): String? {
        if (ext.isEmpty()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }
}
