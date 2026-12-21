package com.nuvora.boost.domain.agent

import com.nuvora.boost.domain.analyzer.StorageFileClassifier
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageScanResult
import java.util.Locale

/**
 * Pure domain authority that validates every AI-proposed action against the real scanner database.
 *
 * SECURITY INVARIANTS:
 * - AI is NEVER the authority for file paths, sizes, or permissions.
 * - Rejects unknown/invented fileIds.
 * - Rejects stale size or modification timestamp mismatches.
 * - Rejects path traversal (".."), absolute paths, and invalid filenames.
 * - Rejects protected paths (Android/data, Android/obb, /system/, /data/).
 * - Rejects photos and videos from deletion, move, or rename.
 * - Detects filename collisions and proposes unique safe alternatives.
 */
object AiActionValidator {

    private val invalidNameChars = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\u0000')

    fun validatePlan(
        rawPlan: AgentActionPlan,
        scanResult: StorageScanResult
    ): AgentActionPlan {
        val byFileId = scanResult.items
            .filter { it.fileId.isNotBlank() }
            .associateBy { it.fileId }
        val existingRelPathsLower = scanResult.items
            .map { it.relativePath.replace('\\', '/').lowercase(Locale.US) }
            .toMutableSet()

        val accepted = mutableListOf<AgentProposedAction>()
        val rejected = mutableListOf<String>()

        for (action in rawPlan.actions) {
            when (action.type) {
                AgentActionType.CREATE_FOLDER -> {
                    val dest = sanitizeRelativeFolder(action.destinationFolderRelativePath)
                    if (dest == null) {
                        rejected += "Rejected folder creation: invalid or unsafe path '${action.destinationFolderRelativePath}'."
                    } else if (StorageFileClassifier.isProtectedPath(dest)) {
                        rejected += "Rejected folder creation: '$dest' is a protected system path."
                    } else {
                        accepted += action.copy(destinationFolderRelativePath = dest, riskLevel = AgentRiskLevel.LOW)
                    }
                }

                AgentActionType.DELETE_FILE -> {
                    val record = lookupAndValidateRecord(action, byFileId, rejected) ?: continue
                    if (record.isDirectory) {
                        rejected += "Rejected delete for '${record.name}': use DELETE_EMPTY_FOLDER for directories."
                        continue
                    }
                    if (StorageFileClassifier.isExcludedImageOrVideo(record.name, record.mimeType)) {
                        rejected += "Rejected delete for '${record.name}': photos and videos are strictly protected."
                        continue
                    }
                    accepted += action.copy(
                        originalPath = record.relativePath,
                        sizeBytes = record.sizeBytes,
                        lastModifiedMillis = record.lastModifiedMillis,
                        riskLevel = if (StorageFileClassifier.isPersonalAudioPath(record.relativePath)) {
                            AgentRiskLevel.HIGH
                        } else {
                            action.riskLevel
                        }
                    )
                }

                AgentActionType.DELETE_EMPTY_FOLDER -> {
                    val record = lookupAndValidateRecord(action, byFileId, rejected) ?: continue
                    if (!record.isDirectory) {
                        rejected += "Rejected empty-folder delete: '${record.name}' is not a directory."
                        continue
                    }
                    accepted += action.copy(
                        originalPath = record.relativePath,
                        sizeBytes = 0L,
                        lastModifiedMillis = record.lastModifiedMillis,
                        riskLevel = AgentRiskLevel.LOW
                    )
                }

                AgentActionType.MOVE_FILE -> {
                    val record = lookupAndValidateRecord(action, byFileId, rejected) ?: continue
                    if (record.isDirectory) {
                        rejected += "Rejected move for '${record.name}': moving whole folders is disabled for safety."
                        continue
                    }
                    if (StorageFileClassifier.isExcludedImageOrVideo(record.name, record.mimeType)) {
                        rejected += "Rejected move for '${record.name}': photos and videos are never moved by AI."
                        continue
                    }
                    val destFolder = sanitizeRelativeFolder(action.destinationFolderRelativePath)
                    if (destFolder == null || StorageFileClassifier.isProtectedPath(destFolder)) {
                        rejected += "Rejected move for '${record.name}': invalid or protected destination '$destFolder'."
                        continue
                    }
                    val desiredName = action.targetName?.takeIf { isValidFileName(it) } ?: record.name
                    val candidatePath = "$destFolder/$desiredName".lowercase(Locale.US)
                    val resolvedName = if (candidatePath in existingRelPathsLower &&
                        candidatePath != record.relativePath.replace('\\', '/').lowercase(Locale.US)
                    ) {
                        proposeUniqueFileName(destFolder, desiredName, existingRelPathsLower)
                    } else {
                        desiredName
                    }
                    existingRelPathsLower.add("$destFolder/$resolvedName".lowercase(Locale.US))
                    accepted += action.copy(
                        originalPath = record.relativePath,
                        destinationFolderRelativePath = destFolder,
                        targetName = desiredName,
                        collisionResolvedName = if (resolvedName != desiredName) resolvedName else null,
                        sizeBytes = record.sizeBytes,
                        lastModifiedMillis = record.lastModifiedMillis,
                        riskLevel = AgentRiskLevel.MEDIUM
                    )
                }

                AgentActionType.RENAME_FILE -> {
                    val record = lookupAndValidateRecord(action, byFileId, rejected) ?: continue
                    if (!record.isDirectory && StorageFileClassifier.isExcludedImageOrVideo(record.name, record.mimeType)) {
                        rejected += "Rejected rename for '${record.name}': photos and videos are never renamed by AI."
                        continue
                    }
                    val newName = action.targetName
                    if (newName == null || !isValidFileName(newName)) {
                        rejected += "Rejected rename for '${record.name}': invalid target filename '$newName'."
                        continue
                    }
                    val parent = StorageFileClassifier.extractParentPath(record.relativePath).trim('/')
                    val candidatePath = (if (parent.isEmpty()) newName else "$parent/$newName").lowercase(Locale.US)
                    val resolvedName = if (candidatePath in existingRelPathsLower &&
                        candidatePath != record.relativePath.replace('\\', '/').lowercase(Locale.US)
                    ) {
                        proposeUniqueFileName(parent, newName, existingRelPathsLower)
                    } else {
                        newName
                    }
                    existingRelPathsLower.add((if (parent.isEmpty()) resolvedName else "$parent/$resolvedName").lowercase(Locale.US))
                    accepted += action.copy(
                        originalPath = record.relativePath,
                        targetName = newName,
                        collisionResolvedName = if (resolvedName != newName) resolvedName else null,
                        sizeBytes = record.sizeBytes,
                        lastModifiedMillis = record.lastModifiedMillis,
                        riskLevel = AgentRiskLevel.MEDIUM
                    )
                }
            }
        }

        return rawPlan.copy(
            actions = accepted,
            rejectedReasons = rawPlan.rejectedReasons + rejected
        )
    }

    private fun lookupAndValidateRecord(
        action: AgentProposedAction,
        byFileId: Map<String, ScannableFileItem>,
        rejected: MutableList<String>
    ): ScannableFileItem? {
        val fid = action.fileId
        if (fid.isNullOrBlank()) {
            rejected += "Rejected ${action.type.label}: missing fileId."
            return null
        }
        val record = byFileId[fid]
        if (record == null) {
            rejected += "Rejected ${action.type.label}: unknown or invented fileId '$fid'."
            return null
        }
        if (StorageFileClassifier.isProtectedPath(record.relativePath)) {
            rejected += "Rejected ${action.type.label} for '${record.name}': protected system path."
            return null
        }
        // Check stale size/timestamp if caller provided non-zero values
        if (!record.isDirectory && action.sizeBytes > 0L && action.sizeBytes != record.sizeBytes) {
            rejected += "Rejected ${action.type.label} for '${record.name}': stale file size mismatch."
            return null
        }
        if (action.lastModifiedMillis > 0L && record.lastModifiedMillis > 0L &&
            action.lastModifiedMillis != record.lastModifiedMillis
        ) {
            rejected += "Rejected ${action.type.label} for '${record.name}': stale modification timestamp."
            return null
        }
        return record
    }

    fun sanitizeRelativeFolder(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val normalized = raw.replace('\\', '/').trim().trim('/')
        if (normalized.isEmpty()) return null
        if (raw.trim().startsWith("/") || raw.trim().startsWith("\\")) return null
        if (normalized.contains(':')) return null
        val segments = normalized.split('/')
        if (segments.any { it.isBlank() || it == "." || it == ".." || it.any { ch -> ch in invalidNameChars } }) {
            return null
        }
        return segments.joinToString("/")
    }

    fun isValidFileName(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed == "." || trimmed == "..") return false
        return trimmed.none { it in invalidNameChars }
    }

    private fun proposeUniqueFileName(
        folder: String,
        desiredName: String,
        existingPathsLower: Set<String>
    ): String {
        val dotIdx = desiredName.lastIndexOf('.')
        val base = if (dotIdx > 0) desiredName.substring(0, dotIdx) else desiredName
        val ext = if (dotIdx > 0) desiredName.substring(dotIdx) else ""
        var counter = 1
        while (counter <= 999) {
            val candidate = "$base ($counter)$ext"
            val full = (if (folder.isEmpty()) candidate else "$folder/$candidate").lowercase(Locale.US)
            if (full !in existingPathsLower) return candidate
            counter++
        }
        return "${base}_${System.currentTimeMillis()}$ext"
    }
}
