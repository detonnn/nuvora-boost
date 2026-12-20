package com.nuvora.boost.domain.analyzer

import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import java.util.Locale

/**
 * Pure domain classifier and two-pass duplicate grouper for Smart Storage Cleaner.
 * Never auto-deletes user files; only tags candidates for explicit user review.
 */
object StorageFileClassifier {

    private val tempExtensions = setOf(
        "tmp", "temp", "bak", "old", "log", "crdownload", "part", "partial", "cache", "exo"
    )

    fun isTemporaryFileName(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.US)
        if (lower == "thumbs.db" || lower == ".ds_store" || lower.endsWith("~")) return true
        val ext = lower.substringAfterLast('.', "")
        return ext in tempExtensions
    }

    fun isInDownloadsPath(rootName: String, relativePath: String): Boolean {
        val combined = "$rootName/$relativePath".lowercase(Locale.US)
        return combined.contains("download/") ||
            combined.contains("downloads/") ||
            rootName.equals("Download", ignoreCase = true) ||
            rootName.equals("Downloads", ignoreCase = true)
    }

    /**
     * Marks duplicate groups using precomputed content hashes for same-size files (> 0 bytes).
     * Returns updated items and total redundant bytes (sum of (groupSize - 1) * fileSize).
     */
    fun attachDuplicates(
        rawItems: List<ScannableFileItem>,
        hashProvider: (ScannableFileItem) -> String?
    ): Pair<List<ScannableFileItem>, Long> {
        val sameSizeBuckets = rawItems
            .filter { it.sizeBytes >= 4096L } // Skip tiny <4KB metadata files to avoid noise
            .groupBy { it.sizeBytes }
            .filterValues { it.size > 1 }

        if (sameSizeBuckets.isEmpty()) {
            return rawItems to 0L
        }

        val duplicateHashByUri = mutableMapOf<String, String>()
        var redundantBytes = 0L

        sameSizeBuckets.values.forEach { candidates ->
            val byHash = candidates
                .mapNotNull { item ->
                    val hash = hashProvider(item)
                    if (!hash.isNullOrBlank()) hash to item else null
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
            if (dupHash != null) {
                item.copy(
                    categories = item.categories + StorageFileCategory.DUPLICATE,
                    duplicateGroupHash = dupHash
                )
            } else {
                item
            }
        }

        return enriched to redundantBytes
    }
}
