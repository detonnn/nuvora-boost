package com.nuvora.boost.domain.agent

import com.nuvora.boost.domain.analyzer.StorageFileClassifier
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import com.nuvora.boost.domain.model.StorageScanResult
import java.util.Locale
import java.util.UUID

/**
 * Pure local intelligence engine that derives real, validated action plans and overview metrics
 * straight from the authoritative [StorageScanResult]. Never invents files or sizes.
 */
object FolderOrganizerEngine {

    fun computeOverview(scanResult: StorageScanResult?): AiOverviewMetrics {
        if (scanResult == null) {
            return AiOverviewMetrics(0, 0, 0, 0, 0, 0, 0L)
        }
        val items = scanResult.items
        val candidates = items.filter { StorageFileClassifier.isCleanupCandidate(it) }
        val duplicates = items.filter {
            StorageFileCategory.DUPLICATE in it.categories || StorageFileCategory.AUDIO_DUPLICATE in it.categories
        }
        val emptyDirs = items.filter { StorageFileCategory.EMPTY_DIRECTORY in it.categories }
        val audioCandidates = items.filter {
            StorageFileClassifier.isAudioItem(it) && (
                StorageFileCategory.AUDIO_DUPLICATE in it.categories ||
                    StorageFileCategory.AUDIO_OLD_DOWNLOAD in it.categories ||
                    StorageFileCategory.AUDIO_TEMPORARY in it.categories
                )
        }
        val orgProposals = buildDownloadsOrganizationProposals(scanResult)
        val recoverable = candidates.filterNot { it.isDirectory }.sumOf { it.sizeBytes }

        return AiOverviewMetrics(
            totalFilesAnalyzed = scanResult.totalScannedFiles,
            cleanupCandidatesCount = candidates.size,
            duplicateFilesCount = duplicates.size,
            emptyFoldersCount = emptyDirs.size,
            audioCandidatesCount = audioCandidates.size,
            organizationOpportunitiesCount = orgProposals.sumOf { it.fileCount },
            recoverableBytes = recoverable
        )
    }

    fun buildDownloadsOrganizationProposals(scanResult: StorageScanResult): List<FolderOrganizationProposal> {
        val downloadRootFiles = scanResult.items.filter { item ->
            !item.isDirectory &&
                !StorageFileClassifier.isExcludedImageOrVideo(item.name, item.mimeType) &&
                !StorageFileClassifier.isProtectedPath(item.relativePath) &&
                isDirectChildOfDownload(item.relativePath)
        }
        if (downloadRootFiles.isEmpty()) return emptyList()

        val groups = linkedMapOf<String, MutableList<ScannableFileItem>>()
        downloadRootFiles.forEach { item ->
            val targetFolder = when {
                StorageFileCategory.APK_INSTALLER in item.categories -> "Download/Installers"
                StorageFileCategory.ARCHIVE in item.categories -> "Download/Archives"
                StorageFileCategory.DOCUMENT in item.categories -> "Download/Documents"
                StorageFileClassifier.isAudioItem(item) -> "Download/Audio"
                else -> null
            }
            if (targetFolder != null) {
                groups.getOrPut(targetFolder) { mutableListOf() } += item
            }
        }

        return groups.map { (dest, files) ->
            val label = dest.substringAfterLast('/')
            FolderOrganizationProposal(
                title = "Move $label (${files.size} files)",
                currentLocation = "Download/",
                proposedDestination = "$dest/",
                fileIds = files.map { it.fileId },
                fileCount = files.size,
                totalBytes = files.sumOf { it.sizeBytes },
                reason = "Groups loose $label files currently sitting in Download/ root."
            )
        }
    }

    fun buildPlanForIntent(
        prompt: String,
        scanResult: StorageScanResult
    ): AgentActionPlan {
        val lower = prompt.lowercase(Locale.US)
        val rawPlan = when {
            lower.contains("kosong") || lower.contains("empty") -> buildEmptyFoldersPlan(scanResult)
            lower.contains("mp3") || lower.contains("audio") || lower.contains("lagu") || lower.contains("suara") ->
                buildAudioCleanupPlan(scanResult)
            lower.contains("rapih") || lower.contains("rapi") || lower.contains("organis") || lower.contains("kelompok") ->
                buildDownloadsOrganizationPlan(scanResult)
            lower.contains("apk") || lower.contains("installer") -> buildApkCleanupPlan(scanResult)
            lower.contains("duplikat") || lower.contains("duplicate") || lower.contains("sama") ->
                buildDuplicatesPlan(scanResult)
            else -> buildSafeTempCleanupPlan(scanResult)
        }
        return AiActionValidator.validatePlan(rawPlan, scanResult)
    }

    fun buildEmptyFoldersPlan(scanResult: StorageScanResult): AgentActionPlan {
        val empties = scanResult.items.filter { it.isDirectory && StorageFileCategory.EMPTY_DIRECTORY in it.categories }
        return AgentActionPlan(
            planId = "plan_${UUID.randomUUID().toString().take(8)}",
            title = "Remove Verified Empty Folders",
            summary = if (empties.isEmpty()) "No empty folders were found in accessible shared storage."
            else "Found ${empties.size} verified empty folder(s). Review before removing.",
            actions = empties.mapIndexed { idx, dir ->
                AgentProposedAction(
                    actionId = "act_empty_$idx",
                    type = AgentActionType.DELETE_EMPTY_FOLDER,
                    fileId = dir.fileId,
                    originalPath = dir.relativePath,
                    sizeBytes = 0L,
                    lastModifiedMillis = dir.lastModifiedMillis,
                    reason = "Verified empty folder (no files or child folders).",
                    riskLevel = AgentRiskLevel.LOW
                )
            }
        )
    }

    fun buildAudioCleanupPlan(scanResult: StorageScanResult): AgentActionPlan {
        val candidates = scanResult.items.filter { item ->
            StorageFileClassifier.isAudioItem(item) &&
                !StorageFileClassifier.isPersonalAudioPath(item.relativePath) && (
                StorageFileCategory.AUDIO_DUPLICATE in item.categories ||
                    StorageFileCategory.AUDIO_TEMPORARY in item.categories ||
                    StorageFileCategory.AUDIO_OLD_DOWNLOAD in item.categories
                )
        }
        return AgentActionPlan(
            planId = "plan_${UUID.randomUUID().toString().take(8)}",
            title = "Review Unnecessary Audio Candidates",
            summary = if (candidates.isEmpty()) "No duplicate, temporary, or old downloaded audio candidates found."
            else "Found ${candidates.size} audio candidate(s). Personal Music, Recordings, Voice Notes, and Podcasts are excluded.",
            actions = candidates.mapIndexed { idx, item ->
                AgentProposedAction(
                    actionId = "act_audio_$idx",
                    type = AgentActionType.DELETE_FILE,
                    fileId = item.fileId,
                    originalPath = item.relativePath,
                    sizeBytes = item.sizeBytes,
                    lastModifiedMillis = item.lastModifiedMillis,
                    reason = item.classificationReason.ifBlank { "Audio cleanup candidate (manual review)." },
                    riskLevel = if (StorageFileCategory.AUDIO_TEMPORARY in item.categories) AgentRiskLevel.LOW else AgentRiskLevel.MEDIUM
                )
            }
        )
    }

    fun buildApkCleanupPlan(scanResult: StorageScanResult): AgentActionPlan {
        val apks = scanResult.items.filter { !it.isDirectory && StorageFileCategory.APK_INSTALLER in it.categories }
        return AgentActionPlan(
            planId = "plan_${UUID.randomUUID().toString().take(8)}",
            title = "Review APK Installer Packages",
            summary = if (apks.isEmpty()) "No APK installer packages found."
            else "Found ${apks.size} APK installer(s). Remove only installers you no longer need.",
            actions = apks.mapIndexed { idx, item ->
                AgentProposedAction(
                    actionId = "act_apk_$idx",
                    type = AgentActionType.DELETE_FILE,
                    fileId = item.fileId,
                    originalPath = item.relativePath,
                    sizeBytes = item.sizeBytes,
                    lastModifiedMillis = item.lastModifiedMillis,
                    reason = item.classificationReason.ifBlank { "Installer package in shared storage." },
                    riskLevel = AgentRiskLevel.MEDIUM
                )
            }
        )
    }

    fun buildDuplicatesPlan(scanResult: StorageScanResult): AgentActionPlan {
        // Group by duplicateGroupHash and propose keeping the oldest/first copy, reviewing redundant copies
        val grouped = scanResult.items
            .filter { !it.isDirectory && !it.duplicateGroupHash.isNullOrBlank() }
            .groupBy { it.duplicateGroupHash!! }
            .values
            .filter { it.size > 1 }

        val redundant = grouped.flatMap { group ->
            group.sortedBy { it.lastModifiedMillis }.drop(1)
        }
        return AgentActionPlan(
            planId = "plan_${UUID.randomUUID().toString().take(8)}",
            title = "Review Verified Duplicate Copies",
            summary = if (redundant.isEmpty()) "No verified SHA-256 duplicate copies found."
            else "Found ${redundant.size} redundant copy/copies (keeps the oldest copy in each group).",
            actions = redundant.mapIndexed { idx, item ->
                AgentProposedAction(
                    actionId = "act_dup_$idx",
                    type = AgentActionType.DELETE_FILE,
                    fileId = item.fileId,
                    originalPath = item.relativePath,
                    sizeBytes = item.sizeBytes,
                    lastModifiedMillis = item.lastModifiedMillis,
                    reason = "Verified SHA-256 duplicate copy #${item.duplicateGroupHash?.take(6)}.",
                    riskLevel = AgentRiskLevel.MEDIUM
                )
            }
        )
    }

    fun buildSafeTempCleanupPlan(scanResult: StorageScanResult): AgentActionPlan {
        val temps = scanResult.items.filter {
            !it.isDirectory && (StorageFileCategory.TEMPORARY in it.categories || StorageFileCategory.APP_RESIDUAL in it.categories)
        }
        return AgentActionPlan(
            planId = "plan_${UUID.randomUUID().toString().take(8)}",
            title = "Clean Temporary & Residual Files",
            summary = if (temps.isEmpty()) "No temporary or residual files found."
            else "Found ${temps.size} temporary/residual file(s) ready for review.",
            actions = temps.mapIndexed { idx, item ->
                AgentProposedAction(
                    actionId = "act_tmp_$idx",
                    type = AgentActionType.DELETE_FILE,
                    fileId = item.fileId,
                    originalPath = item.relativePath,
                    sizeBytes = item.sizeBytes,
                    lastModifiedMillis = item.lastModifiedMillis,
                    reason = item.classificationReason.ifBlank { "Temporary or residual file." },
                    riskLevel = AgentRiskLevel.LOW
                )
            }
        )
    }

    fun buildDownloadsOrganizationPlan(scanResult: StorageScanResult): AgentActionPlan {
        val proposals = buildDownloadsOrganizationProposals(scanResult)
        val byId = scanResult.items.associateBy { it.fileId }
        val actions = mutableListOf<AgentProposedAction>()
        var idx = 0
        proposals.forEach { prop ->
            val destFolder = prop.proposedDestination.trim('/')
            actions += AgentProposedAction(
                actionId = "act_mkdir_${idx++}",
                type = AgentActionType.CREATE_FOLDER,
                fileId = null,
                originalPath = prop.currentLocation,
                destinationFolderRelativePath = destFolder,
                reason = "Create destination folder for ${prop.fileCount} file(s).",
                riskLevel = AgentRiskLevel.LOW
            )
            prop.fileIds.forEach { fid ->
                val item = byId[fid] ?: return@forEach
                actions += AgentProposedAction(
                    actionId = "act_move_${idx++}",
                    type = AgentActionType.MOVE_FILE,
                    fileId = item.fileId,
                    originalPath = item.relativePath,
                    targetName = item.name,
                    destinationFolderRelativePath = destFolder,
                    sizeBytes = item.sizeBytes,
                    lastModifiedMillis = item.lastModifiedMillis,
                    reason = "Organize into $destFolder/",
                    riskLevel = AgentRiskLevel.MEDIUM
                )
            }
        }
        return AgentActionPlan(
            planId = "plan_${UUID.randomUUID().toString().take(8)}",
            title = "Organize Download/ Folder",
            summary = if (proposals.isEmpty()) "No loose APK, Archive, Document, or Audio files found in Download/ root."
            else "Proposes creating ${proposals.size} folder(s) and moving ${proposals.sumOf { it.fileCount }} file(s). Rollback supported.",
            actions = actions
        )
    }

    private fun isDirectChildOfDownload(relativePath: String): Boolean {
        val norm = relativePath.replace('\\', '/').trim('/')
        val parts = norm.split('/')
        return parts.size == 2 && (parts[0].equals("Download", ignoreCase = true) || parts[0].equals("Downloads", ignoreCase = true))
    }
}
