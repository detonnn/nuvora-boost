package com.nuvora.boost.domain.analyzer

import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import java.security.MessageDigest
import java.util.Locale

/**
 * Pure domain classifier and two-pass duplicate grouper for Nuvora Boost Storage Scanner.
 *
 * SAFETY INVARIANTS:
 * - Only PHOTOS and VIDEOS are excluded from scanning/cleanup.
 * - AUDIO files (MP3, M4A, AAC, WAV, FLAC, OGG, OPUS, WMA, AMR, MIDI) ARE INCLUDED with
 *   dedicated categories and personal-audio protection.
 * - Never targets Android/data, Android/obb, or protected system paths.
 * - Never auto-deletes user files; only tags candidates with transparent reasons for user review.
 */
object StorageFileClassifier {

    const val OLD_DOWNLOAD_THRESHOLD_DAYS = 30L
    private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

    private val imageExtensions = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "svg",
        "ico", "tiff", "tif", "raw", "dng", "cr2", "nef", "arw", "avif", "jxl"
    )

    private val videoExtensions = setOf(
        "mp4", "mkv", "mov", "avi", "webm", "flv", "wmv", "m4v", "3gp", "3g2",
        "ts", "mts", "m2ts", "vob", "ogv", "mpg", "mpeg", "f4v", "asf"
    )

    val audioExtensions = setOf(
        "mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma", "amr", "midi", "mid"
    )

    private val audioCategorySet = setOf(
        StorageFileCategory.AUDIO_DOWNLOADED,
        StorageFileCategory.AUDIO_DUPLICATE,
        StorageFileCategory.AUDIO_OLD_DOWNLOAD,
        StorageFileCategory.AUDIO_TEMPORARY,
        StorageFileCategory.AUDIO_UNKNOWN,
        StorageFileCategory.AUDIO_OTHER
    )

    private val personalAudioDirMarkers = setOf(
        "music", "recordings", "voicenotes", "voice notes", "voice recorder",
        "ringtones", "notifications", "alarms", "podcasts", "audiobooks", "callrecord"
    )

    private val excludedMediaRootDirs = setOf(
        "dcim", "pictures", "movies", "screenshots", "camera"
    )

    private val excludedThumbnailDirs = setOf(
        ".thumbnails", ".trashed", ".gallery", ".albumthumbs"
    )

    private val tempExtensions = setOf(
        "tmp", "temp", "bak", "old", "log", "crdownload", "part", "partial", "cache", "exo", "dmp"
    )

    private val apkExtensions = setOf("apk", "xapk", "apks", "apkm")

    private val archiveExtensions = setOf(
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz", "tbz2", "zst"
    )

    private val documentExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "txt", "rtf", "odt", "ods", "odp", "csv", "md", "epub"
    )

    private val residualDirMarkers = listOf(
        "cache", "caches", "temp", "tmp", "logs", "crash", "analytics", "backup", ".cache"
    )

    /**
     * Generates a stable, deterministic file identifier from canonical URI/path.
     * AI agents must reference this exact ID; invented IDs are rejected by [AiActionValidator].
     */
    fun stableFileId(uriOrPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(uriOrPath.toByteArray(Charsets.UTF_8))
        return "f_" + digest.take(6).joinToString("") { "%02x".format(it) }
    }

    fun extractParentPath(relativePath: String): String {
        val normalized = relativePath.replace('\\', '/').trim('/')
        val idx = normalized.lastIndexOf('/')
        return if (idx <= 0) "/" else normalized.substring(0, idx)
    }

    fun extractExtension(fileName: String): String {
        val lastDot = fileName.lastIndexOf('.')
        if (lastDot <= 0 || lastDot == fileName.length - 1) return ""
        return fileName.substring(lastDot + 1).lowercase(Locale.US)
    }

    /**
     * Returns true ONLY for images, photos, videos, or movie files.
     * Audio files MUST return false so they are included in scanning and Audio Cleaner.
     */
    fun isExcludedImageOrVideo(fileName: String, mimeType: String? = null): Boolean {
        val normalizedMime = mimeType?.lowercase(Locale.US).orEmpty()
        if (normalizedMime.startsWith("audio/")) return false
        if (normalizedMime.startsWith("image/") || normalizedMime.startsWith("video/")) {
            return true
        }
        val ext = extractExtension(fileName)
        if (ext in audioExtensions) return false
        return ext in imageExtensions || ext in videoExtensions
    }

    fun isAudioFile(fileName: String, mimeType: String? = null): Boolean {
        val normalizedMime = mimeType?.lowercase(Locale.US).orEmpty()
        if (normalizedMime.startsWith("audio/")) return true
        return extractExtension(fileName) in audioExtensions
    }

    fun isAudioItem(item: ScannableFileItem): Boolean {
        return !item.isDirectory && (
            item.categories.any { it in audioCategorySet } ||
                isAudioFile(item.name, item.mimeType)
            )
    }

    fun isPersonalAudioPath(relativePath: String): Boolean {
        val segments = relativePath.replace('\\', '/').lowercase(Locale.US).split('/')
        return segments.any { seg -> seg in personalAudioDirMarkers }
    }

    fun isExcludedThumbnailDirectory(dirName: String): Boolean {
        val lower = dirName.lowercase(Locale.US)
        return lower.startsWith(".trashed") || lower in excludedThumbnailDirs
    }

    fun isExcludedMediaDirectory(dirName: String, isTopLevel: Boolean = false): Boolean {
        val lower = dirName.lowercase(Locale.US)
        if (lower.startsWith(".trashed") || lower in excludedThumbnailDirs) return true
        return isTopLevel && lower in excludedMediaRootDirs
    }

    fun isProtectedPath(relativeOrAbsolutePath: String): Boolean {
        val normalized = relativeOrAbsolutePath.replace('\\', '/').lowercase(Locale.US)
        val segments = normalized.split('/').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return false

        for (i in 0 until segments.size - 1) {
            if (segments[i] == "android" && (segments[i + 1] == "data" || segments[i + 1] == "obb")) {
                return true
            }
        }
        if (normalized.startsWith("/data/") ||
            normalized.startsWith("/system/") ||
            normalized.startsWith("/vendor/") ||
            normalized.startsWith("/proc/") ||
            normalized.startsWith("/sys/") ||
            normalized.startsWith("/dev/") ||
            normalized.startsWith("/product/")
        ) {
            return true
        }
        return false
    }

    fun isTemporaryFileName(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.US)
        if (lower == "thumbs.db" || lower == ".ds_store" || lower.endsWith("~")) return true
        val ext = extractExtension(lower)
        return ext in tempExtensions
    }

    fun isApkInstaller(fileName: String): Boolean = extractExtension(fileName) in apkExtensions

    fun isArchiveFile(fileName: String): Boolean = extractExtension(fileName) in archiveExtensions

    fun isDocumentFile(fileName: String): Boolean = extractExtension(fileName) in documentExtensions

    fun isInDownloadsPath(rootName: String, relativePath: String): Boolean {
        val combined = "$rootName/$relativePath".lowercase(Locale.US).replace('\\', '/')
        return combined.contains("/download/") ||
            combined.contains("/downloads/") ||
            combined.startsWith("download/") ||
            combined.startsWith("downloads/") ||
            rootName.equals("Download", ignoreCase = true) ||
            rootName.equals("Downloads", ignoreCase = true)
    }

    fun isOldDownload(
        rootName: String,
        relativePath: String,
        lastModifiedMillis: Long,
        nowMillis: Long,
        thresholdDays: Long = OLD_DOWNLOAD_THRESHOLD_DAYS
    ): Boolean {
        if (!isInDownloadsPath(rootName, relativePath)) return false
        if (lastModifiedMillis <= 0L || nowMillis <= lastModifiedMillis) return false
        val ageMillis = nowMillis - lastModifiedMillis
        return ageMillis >= thresholdDays * MILLIS_PER_DAY
    }

    fun isAppResidualFile(relativePath: String, fileName: String): Boolean {
        val lowerName = fileName.lowercase(Locale.US)
        if (lowerName == ".nomedia" || lowerName == ".cuid" || lowerName.endsWith(".tmp")) return false
        val lowerPath = relativePath.replace('\\', '/').lowercase(Locale.US)
        val dirSegments = lowerPath.split('/').dropLast(1)
        val inResidualDir = dirSegments.any { seg -> seg in residualDirMarkers }
        val ext = extractExtension(lowerName)
        return inResidualDir && (ext == "log" || ext == "bak" || ext == "old" || ext == "cache" || ext == "dmp" || ext == "tmp")
    }

    /**
     * Authoritative definition of whether an item counts toward cleanup candidate totals.
     * Used consistently across Scanner, Dashboard, Audio Cleaner, and AI context builder.
     */
    fun isCleanupCandidate(item: ScannableFileItem): Boolean {
        if (isExcludedImageOrVideo(item.name, item.mimeType)) return false
        if (isProtectedPath(item.relativePath)) return false
        val cats = item.categories
        return StorageFileCategory.TEMPORARY in cats ||
            StorageFileCategory.DUPLICATE in cats ||
            StorageFileCategory.OLD_DOWNLOAD in cats ||
            StorageFileCategory.APK_INSTALLER in cats ||
            StorageFileCategory.APP_RESIDUAL in cats ||
            StorageFileCategory.LARGE_FILE in cats ||
            StorageFileCategory.EMPTY_DIRECTORY in cats ||
            StorageFileCategory.AUDIO_DUPLICATE in cats ||
            StorageFileCategory.AUDIO_OLD_DOWNLOAD in cats ||
            StorageFileCategory.AUDIO_TEMPORARY in cats
    }

    fun classifyFile(
        rootName: String,
        relativePath: String,
        fileName: String,
        sizeBytes: Long,
        lastModifiedMillis: Long,
        largeFileThresholdBytes: Long,
        nowMillis: Long,
        mimeType: String? = null
    ): Set<StorageFileCategory> {
        val categories = mutableSetOf<StorageFileCategory>()
        val inDownloads = isInDownloadsPath(rootName, relativePath)
        val isOld = isOldDownload(rootName, relativePath, lastModifiedMillis, nowMillis)
        val isTemp = isTemporaryFileName(fileName)
        val isAudio = isAudioFile(fileName, mimeType)

        if (sizeBytes >= largeFileThresholdBytes) {
            categories += StorageFileCategory.LARGE_FILE
        }
        if (inDownloads) {
            categories += StorageFileCategory.DOWNLOAD
            if (isOld) {
                categories += StorageFileCategory.OLD_DOWNLOAD
            }
        }
        if (isTemp) {
            categories += StorageFileCategory.TEMPORARY
        }
        if (isApkInstaller(fileName)) {
            categories += StorageFileCategory.APK_INSTALLER
        }
        if (isArchiveFile(fileName)) {
            categories += StorageFileCategory.ARCHIVE
        }
        if (isDocumentFile(fileName)) {
            categories += StorageFileCategory.DOCUMENT
        }
        if (isAppResidualFile(relativePath, fileName)) {
            categories += StorageFileCategory.APP_RESIDUAL
        }

        if (isAudio) {
            when {
                isTemp -> categories += StorageFileCategory.AUDIO_TEMPORARY
                inDownloads && isOld -> {
                    categories += StorageFileCategory.AUDIO_DOWNLOADED
                    categories += StorageFileCategory.AUDIO_OLD_DOWNLOAD
                }
                inDownloads -> categories += StorageFileCategory.AUDIO_DOWNLOADED
                isPersonalAudioPath(relativePath) -> categories += StorageFileCategory.AUDIO_OTHER
                else -> categories += StorageFileCategory.AUDIO_UNKNOWN
            }
        }

        if (categories.isEmpty()) {
            categories += StorageFileCategory.OTHER
        }
        return categories
    }

    fun buildClassificationReason(
        categories: Set<StorageFileCategory>,
        largeFileThresholdBytes: Long,
        lastModifiedMillis: Long,
        nowMillis: Long,
        duplicateGroupHash: String?,
        isDirectory: Boolean
    ): String {
        if (isDirectory || StorageFileCategory.EMPTY_DIRECTORY in categories) {
            return "Empty folder containing no files or subfolders."
        }
        val reasons = mutableListOf<String>()
        if (StorageFileCategory.AUDIO_DUPLICATE in categories) {
            val tag = duplicateGroupHash?.take(6)?.let { "#$it" }.orEmpty()
            reasons += "Duplicate audio (SHA-256 $tag)"
        } else if (StorageFileCategory.DUPLICATE in categories) {
            val tag = duplicateGroupHash?.take(6)?.let { "#$it" }.orEmpty()
            reasons += "Identical SHA-256 content match $tag"
        }
        if (StorageFileCategory.AUDIO_TEMPORARY in categories) {
            reasons += "Temporary audio file"
        } else if (StorageFileCategory.AUDIO_OLD_DOWNLOAD in categories) {
            reasons += "Old audio in Downloads (review before removing)"
        } else if (StorageFileCategory.AUDIO_DOWNLOADED in categories) {
            reasons += "Downloaded audio (not auto-deleted)"
        } else if (StorageFileCategory.AUDIO_OTHER in categories) {
            reasons += "Personal/system audio folder (protected from auto-select)"
        } else if (StorageFileCategory.AUDIO_UNKNOWN in categories) {
            reasons += "Audio file outside standard folders"
        }
        if (StorageFileCategory.TEMPORARY in categories) {
            reasons += "Temporary/incomplete file extension"
        }
        if (StorageFileCategory.APP_RESIDUAL in categories) {
            reasons += "Residual log/cache file in app folder"
        }
        if (StorageFileCategory.APK_INSTALLER in categories) {
            reasons += "Android installer package (review before deleting)"
        }
        if (StorageFileCategory.ARCHIVE in categories) {
            reasons += "Compressed archive file (verify extracted copy exists)"
        }
        if (StorageFileCategory.OLD_DOWNLOAD in categories && lastModifiedMillis > 0L && nowMillis > lastModifiedMillis) {
            val days = ((nowMillis - lastModifiedMillis) / MILLIS_PER_DAY).coerceAtLeast(1L)
            reasons += "In Downloads for $days+ days"
        } else if (StorageFileCategory.DOWNLOAD in categories && StorageFileCategory.AUDIO_DOWNLOADED !in categories) {
            reasons += "Located in Downloads folder"
        }
        if (StorageFileCategory.LARGE_FILE in categories) {
            val mb = (largeFileThresholdBytes / (1024L * 1024L)).coerceAtLeast(1L)
            reasons += "Exceeds ${mb} MB large-file threshold"
        }
        if (StorageFileCategory.DOCUMENT in categories && reasons.isEmpty()) {
            reasons += "Document file (protected from auto-selection)"
        }
        if (reasons.isEmpty()) {
            reasons += "Non-media file found in shared storage"
        }
        return reasons.joinToString(" • ")
    }

    /**
     * Marks duplicate groups using precomputed content hashes for same-size files (>= 4 KB).
     * Never hashes images or videos. Includes audio files for duplicate MP3/audio detection!
     */
    fun attachDuplicates(
        rawItems: List<ScannableFileItem>,
        hashProvider: (ScannableFileItem) -> String?
    ): Pair<List<ScannableFileItem>, Long> {
        val sameSizeBuckets = rawItems
            .filter { !it.isDirectory && it.sizeBytes >= 4096L && !isExcludedImageOrVideo(it.name, it.mimeType) }
            .groupBy { it.sizeBytes }
            .filterValues { it.size > 1 }

        if (sameSizeBuckets.isEmpty()) {
            return rawItems to 0L
        }

        val duplicateHashByUri = mutableMapOf<String, String>()
        val fullHashByUri = mutableMapOf<String, String>()
        var redundantBytes = 0L

        sameSizeBuckets.values.forEach { candidates ->
            val byHash = candidates
                .mapNotNull { item ->
                    val hash = hashProvider(item)
                    if (!hash.isNullOrBlank()) {
                        fullHashByUri[item.uriString] = hash
                        hash to item
                    } else {
                        null
                    }
                }
                .groupBy({ it.first }, { it.second })
                .filterValues { it.size > 1 }

            byHash.forEach { (hash, group) ->
                val shortHash = hash.take(12)
                redundantBytes += group.first().sizeBytes * (group.size - 1).toLong()
                group.forEach { dup ->
                    duplicateHashByUri[dup.uriString] = shortHash
                }
            }
        }

        val enriched = rawItems.map { item ->
            val dupHash = duplicateHashByUri[item.uriString]
            val fullHash = fullHashByUri[item.uriString]
            if (dupHash != null) {
                val extraCats = if (isAudioItem(item)) {
                    setOf(StorageFileCategory.DUPLICATE, StorageFileCategory.AUDIO_DUPLICATE)
                } else {
                    setOf(StorageFileCategory.DUPLICATE)
                }
                item.copy(
                    categories = item.categories + extraCats,
                    duplicateGroupHash = dupHash,
                    sha256Hash = fullHash
                )
            } else if (fullHash != null) {
                item.copy(sha256Hash = fullHash)
            } else {
                item
            }
        }

        return enriched to redundantBytes
    }
}
