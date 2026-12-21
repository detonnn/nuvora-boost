package com.nuvora.boost.domain.ai

import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import com.nuvora.boost.domain.model.StorageScanResult

/**
 * Optional Groq AI Storage Assistant contract.
 *
 * SECURITY & PRIVACY CONSTRAINTS:
 * - Never hardcode API keys in Kotlin source code, BuildConfig, APK assets, or Git.
 * - Never log or display the raw API key.
 * - AI must NEVER autonomously delete, move, or modify files.
 * - Only minimal sanitized metadata (extensions, sizes, dates, categories, scanner stats)
 *   is transmitted, and ONLY after explicit user consent.
 * - Photos, videos, file contents, passwords, and private app DBs are NEVER sent.
 */
data class AiConsentState(
    val isEnabledByUser: Boolean = false,
    val allowMetadataSharing: Boolean = false,
    val includeSanitizedPaths: Boolean = false,
    val lastConsentTimestampMillis: Long? = null
)

data class AiAssistantCapability(
    val isAvailable: Boolean,
    val providerName: String,
    val statusMessage: String,
    val isKeyConfigured: Boolean = false,
    val selectedModel: String = DEFAULT_GROQ_MODEL
) {
    companion object {
        const val DEFAULT_GROQ_MODEL = "llama-3.3-70b-versatile"
    }
}

data class AiAnalysisResult(
    val summary: String,
    val recommendations: List<String>,
    val safetyNotes: String,
    val modelUsed: String,
    val generatedAtMillis: Long
)

data class AiFileExplanation(
    val uriString: String,
    val fileName: String,
    val summary: String,
    val safetyAssessment: String,
    val isLikelySafeToReviewForDeletion: Boolean
)

data class AiOrganizationSuggestion(
    val currentPath: String,
    val suggestedFolder: String,
    val reason: String,
    val suggestedCategory: StorageFileCategory
)

data class AiCleanupRecommendation(
    val uriString: String,
    val reason: String,
    val confidenceLabel: String,
    val requiresManualReview: Boolean = true
)

interface AiStorageAssistant {
    fun getCapability(): AiAssistantCapability

    fun isKeyConfigured(): Boolean = false

    fun setUserApiKey(apiKey: String?) {}

    fun getSelectedModel(): String = AiAssistantCapability.DEFAULT_GROQ_MODEL

    fun setSelectedModel(model: String) {}

    suspend fun analyzeScanResults(
        scanResult: StorageScanResult,
        consent: AiConsentState,
        userQuestion: String? = null
    ): Result<AiAnalysisResult> = Result.failure(
        UnsupportedOperationException("AI analysis is not configured.")
    )

    suspend fun explainFile(
        item: ScannableFileItem,
        consent: AiConsentState
    ): Result<AiFileExplanation>

    suspend fun suggestOrganization(
        items: List<ScannableFileItem>,
        consent: AiConsentState
    ): Result<List<AiOrganizationSuggestion>>

    suspend fun recommendCleanupCandidates(
        items: List<ScannableFileItem>,
        consent: AiConsentState
    ): Result<List<AiCleanupRecommendation>>
}

/**
 * Default offline-only stub used in unit tests or when AI is disabled.
 */
class LocalOfflineAiStorageAssistant : AiStorageAssistant {
    override fun getCapability(): AiAssistantCapability = AiAssistantCapability(
        isAvailable = false,
        providerName = "Offline Mode",
        statusMessage = "AI Storage Assistant is disabled. Enable it and add a Groq API key (or proxy) to analyze scan metadata.",
        isKeyConfigured = false
    )

    override suspend fun explainFile(
        item: ScannableFileItem,
        consent: AiConsentState
    ): Result<AiFileExplanation> = Result.failure(
        UnsupportedOperationException("AI Storage Assistant is not enabled in offline mode.")
    )

    override suspend fun suggestOrganization(
        items: List<ScannableFileItem>,
        consent: AiConsentState
    ): Result<List<AiOrganizationSuggestion>> = Result.failure(
        UnsupportedOperationException("AI Storage Assistant is not enabled in offline mode.")
    )

    override suspend fun recommendCleanupCandidates(
        items: List<ScannableFileItem>,
        consent: AiConsentState
    ): Result<List<AiCleanupRecommendation>> = Result.failure(
        UnsupportedOperationException("AI Storage Assistant is not enabled in offline mode.")
    )
}
