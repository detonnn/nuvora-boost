package com.nuvora.boost.domain.model

enum class CacheCleanCategory(
    val label: String,
    val description: String,
    val canCleanDirectly: Boolean
) {
    OWN_APP_CACHE(
        label = "Nuvora Boost Cache",
        description = "Temporary cache and downsampled icon memory owned by Nuvora Boost. Cleared directly and verified.",
        canCleanDirectly = true
    ),
    THIRD_PARTY_APP_CACHE(
        label = "Installed App Caches (Guided)",
        description = "Android sandboxes other apps' private caches. Non-system apps cannot delete them directly; Quick Clean opens each selected app's official App Info screen so you can tap Storage → Clear Cache safely without touching account data.",
        canCleanDirectly = false
    ),
    SAF_TEMPORARY_FILES(
        label = "SAF Folder Temporary Files",
        description = "Opens Smart Storage Cleaner so you can review and confirm deletion of .tmp/.part/.crdownload residual files in your authorized folder. Personal media and documents are never auto-deleted.",
        canCleanDirectly = false
    )
}

enum class CacheCleanCapability {
    DIRECT_OWN_CACHE_ONLY,
    GUIDED_SYSTEM_SETTINGS_REQUIRED
}

data class QuickCleanCandidate(
    val id: String,
    val title: String,
    val subtitle: String,
    val packageName: String? = null,
    val category: CacheCleanCategory,
    val estimatedBytes: Long,
    val isDirectlyCleanable: Boolean
)

data class QuickCleanResult(
    val scannedCount: Int,
    val attemptedCount: Int,
    val cleanedDirectlyCount: Int,
    val guidedExternallyCount: Int,
    val failedOrSkippedCount: Int,
    val reclaimedBytes: Long,
    val guidedEstimatedBytes: Long,
    val summaryNote: String,
    val timestampMillis: Long
)
