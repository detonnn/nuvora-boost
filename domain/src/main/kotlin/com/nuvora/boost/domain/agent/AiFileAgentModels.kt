package com.nuvora.boost.domain.agent

enum class AgentActionType(val label: String) {
    CREATE_FOLDER("Create Folder"),
    MOVE_FILE("Move File"),
    RENAME_FILE("Rename File"),
    DELETE_FILE("Delete File"),
    DELETE_EMPTY_FOLDER("Delete Empty Folder")
}

enum class AgentRiskLevel(val label: String) {
    LOW("Low Risk"),
    MEDIUM("Review Carefully"),
    HIGH("Destructive")
}

/**
 * Structured action proposed by the local engine or Groq AI.
 * Must pass [AiActionValidator] against authoritative scanner records before execution.
 */
data class AgentProposedAction(
    val actionId: String,
    val type: AgentActionType,
    val fileId: String?,
    val originalPath: String,
    val targetName: String? = null,
    val destinationFolderRelativePath: String? = null,
    val sizeBytes: Long = 0L,
    val lastModifiedMillis: Long = 0L,
    val reason: String,
    val riskLevel: AgentRiskLevel,
    val collisionResolvedName: String? = null
)

data class AgentActionPlan(
    val planId: String,
    val title: String,
    val summary: String,
    val actions: List<AgentProposedAction>,
    val rejectedReasons: List<String> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val totalAffectedFiles: Int
        get() = actions.count { it.type != AgentActionType.CREATE_FOLDER }

    val totalBytes: Long
        get() = actions
            .filter { it.type != AgentActionType.CREATE_FOLDER && it.type != AgentActionType.DELETE_EMPTY_FOLDER }
            .sumOf { it.sizeBytes }
}

data class AgentRollbackRecord(
    val type: AgentActionType,
    val originalAbsolutePath: String,
    val newAbsolutePath: String,
    val originalName: String,
    val newName: String
)

data class AgentActionExecutionResult(
    val action: AgentProposedAction,
    val success: Boolean,
    val verifiedOnDisk: Boolean,
    val message: String,
    val rollbackRecord: AgentRollbackRecord? = null
)

data class AgentBatchExecutionReport(
    val planId: String,
    val planTitle: String,
    val succeededCount: Int,
    val failedCount: Int,
    val freedBytes: Long,
    val results: List<AgentActionExecutionResult>,
    val rollbackRecords: List<AgentRollbackRecord>,
    val executedAtMillis: Long
)

data class AiOverviewMetrics(
    val totalFilesAnalyzed: Int,
    val cleanupCandidatesCount: Int,
    val duplicateFilesCount: Int,
    val emptyFoldersCount: Int,
    val audioCandidatesCount: Int,
    val organizationOpportunitiesCount: Int,
    val recoverableBytes: Long
)

data class FolderOrganizationProposal(
    val title: String,
    val currentLocation: String,
    val proposedDestination: String,
    val fileIds: List<String>,
    val fileCount: Int,
    val totalBytes: Long,
    val reason: String
)
