package com.nuvora.boost.data.agent

import android.net.Uri
import android.os.Environment
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.domain.agent.AgentActionExecutionResult
import com.nuvora.boost.domain.agent.AgentActionPlan
import com.nuvora.boost.domain.agent.AgentActionType
import com.nuvora.boost.domain.agent.AgentBatchExecutionReport
import com.nuvora.boost.domain.agent.AgentRollbackRecord
import com.nuvora.boost.domain.agent.AiActionValidator
import com.nuvora.boost.domain.analyzer.StorageFileClassifier
import com.nuvora.boost.domain.model.StorageScanResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

/**
 * Controlled Android application-side executor for approved [AgentActionPlan] batches.
 *
 * SECURITY INVARIANTS:
 * - Never executes shell commands or arbitrary raw AI-provided paths.
 * - Revalidates every action against the authoritative [StorageScanResult] and live filesystem.
 * - Stays strictly inside shared storage canonical root boundary and never follows symlinks.
 * - Never modifies photos, videos, Android/data, Android/obb, or protected system files.
 * - Records rollback metadata for reversible MOVE_FILE and RENAME_FILE operations.
 */
class AndroidFileAgentExecutor(
    private val dispatchers: DispatcherProvider,
    private val sharedStorageRootProvider: () -> File = { Environment.getExternalStorageDirectory() }
) {

    suspend fun executeApprovedPlan(
        plan: AgentActionPlan,
        authoritativeScan: StorageScanResult
    ): AgentBatchExecutionReport = withContext(dispatchers.io) {
        val validated = AiActionValidator.validatePlan(plan, authoritativeScan)
        val byFileId = authoritativeScan.items.filter { it.fileId.isNotBlank() }.associateBy { it.fileId }
        val rootDir = sharedStorageRootProvider()
        val canonicalRoot = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        val rootPrefix = if (canonicalRoot.endsWith(File.separator)) canonicalRoot else "$canonicalRoot${File.separator}"

        val results = mutableListOf<AgentActionExecutionResult>()
        val rollbacks = mutableListOf<AgentRollbackRecord>()
        var succeeded = 0
        var failed = 0
        var freedBytes = 0L

        for (action in validated.actions) {
            currentCoroutineContext().ensureActive()
            val res = when (action.type) {
                AgentActionType.CREATE_FOLDER -> {
                    val rel = action.destinationFolderRelativePath
                    if (rel.isNullOrBlank()) {
                        AgentActionExecutionResult(action, false, false, "Missing folder path")
                    } else {
                        val target = File(rootDir, rel)
                        if (!isInsideRoot(target, canonicalRoot, rootPrefix)) {
                            AgentActionExecutionResult(action, false, false, "Path outside shared storage root")
                        } else if (target.exists() && target.isDirectory) {
                            AgentActionExecutionResult(action, true, true, "Folder already exists: $rel")
                        } else {
                            val created = runCatching { target.mkdirs() }.getOrDefault(false)
                            val verified = created && target.exists() && target.isDirectory
                            AgentActionExecutionResult(action, verified, verified, if (verified) "Created $rel" else "Could not create folder $rel")
                        }
                    }
                }

                AgentActionType.DELETE_FILE -> {
                    val record = action.fileId?.let { byFileId[it] }
                    val file = record?.let { resolveFile(it.uriString, rootDir, it.relativePath) }
                    when {
                        record == null || file == null || !file.exists() ->
                            AgentActionExecutionResult(action, false, false, "File no longer exists or is invalid")
                        isSymlink(file) || !isInsideRoot(file, canonicalRoot, rootPrefix) ->
                            AgentActionExecutionResult(action, false, false, "Blocked symlink or out-of-bounds path")
                        StorageFileClassifier.isExcludedImageOrVideo(file.name, record.mimeType) ->
                            AgentActionExecutionResult(action, false, false, "Photos and videos cannot be deleted")
                        file.length() != record.sizeBytes ->
                            AgentActionExecutionResult(action, false, false, "File size changed since scan (stale record)")
                        else -> {
                            val deleted = runCatching { file.delete() }.getOrDefault(false)
                            val verified = deleted && !file.exists()
                            if (verified) freedBytes += record.sizeBytes
                            AgentActionExecutionResult(
                                action = action,
                                success = verified,
                                verifiedOnDisk = verified,
                                message = if (verified) "Deleted ${record.name}" else "Permission denied or file locked"
                            )
                        }
                    }
                }

                AgentActionType.DELETE_EMPTY_FOLDER -> {
                    val record = action.fileId?.let { byFileId[it] }
                    val dir = record?.let { resolveFile(it.uriString, rootDir, it.relativePath) }
                    when {
                        record == null || dir == null || !dir.exists() || !dir.isDirectory ->
                            AgentActionExecutionResult(action, false, false, "Folder no longer exists")
                        isSymlink(dir) || !isInsideRoot(dir, canonicalRoot, rootPrefix) ->
                            AgentActionExecutionResult(action, false, false, "Blocked symlink or out-of-bounds path")
                        dir.list()?.isNotEmpty() == true ->
                            AgentActionExecutionResult(action, false, false, "Folder is no longer empty")
                        else -> {
                            val deleted = runCatching { dir.delete() }.getOrDefault(false)
                            val verified = deleted && !dir.exists()
                            AgentActionExecutionResult(action, verified, verified, if (verified) "Removed empty folder ${record.name}" else "Failed to remove folder")
                        }
                    }
                }

                AgentActionType.MOVE_FILE -> {
                    val record = action.fileId?.let { byFileId[it] }
                    val src = record?.let { resolveFile(it.uriString, rootDir, it.relativePath) }
                    val destRel = action.destinationFolderRelativePath
                    val targetName = action.collisionResolvedName ?: action.targetName ?: record?.name
                    when {
                        record == null || src == null || !src.exists() || destRel.isNullOrBlank() || targetName.isNullOrBlank() ->
                            AgentActionExecutionResult(action, false, false, "Source or destination invalid")
                        isSymlink(src) || !isInsideRoot(src, canonicalRoot, rootPrefix) ->
                            AgentActionExecutionResult(action, false, false, "Blocked symlink or out-of-bounds source")
                        else -> {
                            val destDir = File(rootDir, destRel)
                            if (!isInsideRoot(destDir, canonicalRoot, rootPrefix)) {
                                AgentActionExecutionResult(action, false, false, "Destination outside shared storage")
                            } else {
                                if (!destDir.exists()) runCatching { destDir.mkdirs() }
                                val destFile = File(destDir, targetName)
                                if (destFile.exists()) {
                                    AgentActionExecutionResult(action, false, false, "Collision: ${destFile.name} already exists")
                                } else {
                                    val moved = moveFileSafely(src, destFile)
                                    val verified = moved && destFile.exists() && !src.exists()
                                    val rollback = if (verified) {
                                        AgentRollbackRecord(
                                            type = AgentActionType.MOVE_FILE,
                                            originalAbsolutePath = src.absolutePath,
                                            newAbsolutePath = destFile.absolutePath,
                                            originalName = src.name,
                                            newName = destFile.name
                                        )
                                    } else null
                                    AgentActionExecutionResult(
                                        action = action,
                                        success = verified,
                                        verifiedOnDisk = verified,
                                        message = if (verified) "Moved to $destRel/$targetName" else "Failed to move file",
                                        rollbackRecord = rollback
                                    )
                                }
                            }
                        }
                    }
                }

                AgentActionType.RENAME_FILE -> {
                    val record = action.fileId?.let { byFileId[it] }
                    val src = record?.let { resolveFile(it.uriString, rootDir, it.relativePath) }
                    val targetName = action.collisionResolvedName ?: action.targetName
                    val parent = src?.parentFile
                    when {
                        record == null || src == null || parent == null || !src.exists() || targetName.isNullOrBlank() ->
                            AgentActionExecutionResult(action, false, false, "Source or new name invalid")
                        isSymlink(src) || !isInsideRoot(src, canonicalRoot, rootPrefix) ->
                            AgentActionExecutionResult(action, false, false, "Blocked symlink or out-of-bounds source")
                        else -> {
                            val destFile = File(parent, targetName)
                            if (destFile.exists()) {
                                AgentActionExecutionResult(action, false, false, "Collision: $targetName already exists")
                            } else {
                                val renamed = runCatching { src.renameTo(destFile) }.getOrDefault(false)
                                val verified = renamed && destFile.exists() && !src.exists()
                                val rollback = if (verified) {
                                    AgentRollbackRecord(
                                        type = AgentActionType.RENAME_FILE,
                                        originalAbsolutePath = src.absolutePath,
                                        newAbsolutePath = destFile.absolutePath,
                                        originalName = src.name,
                                        newName = destFile.name
                                    )
                                } else null
                                AgentActionExecutionResult(
                                    action = action,
                                    success = verified,
                                    verifiedOnDisk = verified,
                                    message = if (verified) "Renamed to $targetName" else "Failed to rename",
                                    rollbackRecord = rollback
                                )
                            }
                        }
                    }
                }
            }

            results += res
            if (res.success) {
                succeeded++
                res.rollbackRecord?.let { rollbacks += it }
            } else {
                failed++
            }
        }

        AgentBatchExecutionReport(
            planId = validated.planId,
            planTitle = validated.title,
            succeededCount = succeeded,
            failedCount = failed,
            freedBytes = freedBytes,
            results = results,
            rollbackRecords = rollbacks,
            executedAtMillis = System.currentTimeMillis()
        )
    }

    suspend fun undoRollbackRecords(records: List<AgentRollbackRecord>): Pair<Int, Int> =
        withContext(dispatchers.io) {
            val rootDir = sharedStorageRootProvider()
            val canonicalRoot = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
            val rootPrefix = if (canonicalRoot.endsWith(File.separator)) canonicalRoot else "$canonicalRoot${File.separator}"
            var restored = 0
            var failed = 0

            records.reversed().forEach { rec ->
                val current = File(rec.newAbsolutePath)
                val original = File(rec.originalAbsolutePath)
                if (!current.exists() || original.exists() ||
                    !isInsideRoot(current, canonicalRoot, rootPrefix) ||
                    !isInsideRoot(original, canonicalRoot, rootPrefix)
                ) {
                    failed++
                    return@forEach
                }
                val ok = moveFileSafely(current, original)
                if (ok && original.exists() && !current.exists()) restored++ else failed++
            }
            restored to failed
        }

    private fun resolveFile(uriString: String, rootDir: File, relativePath: String): File? {
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull()
        if (parsed != null && parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
            return File(parsed.path!!)
        }
        return File(rootDir, relativePath)
    }

    private fun isSymlink(file: File): Boolean =
        runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

    private fun isInsideRoot(file: File, canonicalRoot: String, rootPrefix: String): Boolean {
        val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return canonical == canonicalRoot || canonical.startsWith(rootPrefix)
    }

    private fun moveFileSafely(src: File, dest: File): Boolean {
        if (runCatching { src.renameTo(dest) }.getOrDefault(false)) return true
        // Cross-directory fallback: copy + verify length + delete source
        return runCatching {
            src.inputStream().use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            if (dest.exists() && dest.length() == src.length()) {
                src.delete()
            } else {
                dest.delete()
                false
            }
        }.getOrDefault(false)
    }
}
