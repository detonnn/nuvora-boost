package com.nuvora.boost.data.ai

import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.core.util.Formatters
import com.nuvora.boost.domain.ai.AiAnalysisResult
import com.nuvora.boost.domain.ai.AiAssistantCapability
import com.nuvora.boost.domain.ai.AiCleanupRecommendation
import com.nuvora.boost.domain.ai.AiConsentState
import com.nuvora.boost.domain.ai.AiFileExplanation
import com.nuvora.boost.domain.ai.AiOrganizationSuggestion
import com.nuvora.boost.domain.ai.AiStorageAssistant
import com.nuvora.boost.domain.analyzer.StorageFileClassifier
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import com.nuvora.boost.domain.model.StorageScanResult
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional Groq AI Storage Assistant using official Groq OpenAI-compatible Chat Completions API.
 *
 * SECURITY & PRIVACY:
 * - Zero hardcoded API keys. Reads user-provided key from Android Keystore-backed [SecureAiKeyStore]
 *   (or future HTTPS proxy URL).
 * - Never logs, prints, or exposes the API key in error messages.
 * - Requires explicit user consent before transmitting sanitized metadata.
 * - Never transmits photos, videos, file contents, passwords, or private app databases.
 * - Never deletes or modifies files autonomously.
 */
class GroqAiStorageAssistant(
    private val keyStore: SecureAiKeyStore,
    private val dispatchers: DispatcherProvider
) : AiStorageAssistant {

    companion object {
        private const val GROQ_CHAT_ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 25_000
        private const val MAX_METADATA_ITEMS = 40
    }

    override fun getCapability(): AiAssistantCapability {
        val hasKey = keyStore.hasApiKey()
        val model = keyStore.getSelectedModel()
        return AiAssistantCapability(
            isAvailable = hasKey,
            providerName = "Groq AI",
            statusMessage = if (hasKey) {
                "Groq AI configured ($model). Metadata is sent only after you tap Analyze with consent checked."
            } else {
                "Add your Groq API key (stored encrypted in Android Keystore) to analyze real scan metadata."
            },
            isKeyConfigured = hasKey,
            selectedModel = model
        )
    }

    override fun isKeyConfigured(): Boolean = keyStore.hasApiKey()

    override fun setUserApiKey(apiKey: String?) {
        keyStore.saveApiKey(apiKey)
    }

    override fun getSelectedModel(): String = keyStore.getSelectedModel()

    override fun setSelectedModel(model: String) {
        keyStore.setSelectedModel(model)
    }

    override suspend fun analyzeScanResults(
        scanResult: StorageScanResult,
        consent: AiConsentState,
        userQuestion: String?
    ): Result<AiAnalysisResult> = withContext(dispatchers.io) {
        if (!consent.isEnabledByUser || !consent.allowMetadataSharing) {
            return@withContext Result.failure(
                IllegalStateException("Enable AI and confirm metadata sharing consent before sending scan summary.")
            )
        }
        val apiKey = keyStore.readApiKey()
        if (apiKey.isNullOrBlank()) {
            return@withContext Result.failure(
                IllegalStateException("No Groq API key configured. Enter your key in AI settings first.")
            )
        }

        val model = keyStore.getSelectedModel()
        val sanitizedContext = buildSanitizedContext(scanResult, consent.includeSanitizedPaths)
        val systemPrompt = buildString {
            append("You are Nuvora Boost's Android storage assistant. ")
            append("Analyze ONLY the provided real non-media storage scan metadata. ")
            append("Never invent files or sizes not present in the context. ")
            append("Never recommend deleting photos, videos, personal documents, or Android/data. ")
            append("Respond concisely in plain text with practical, safe recommendations. ")
            append("Remind the user that every deletion requires manual review.")
        }
        val userPrompt = buildString {
            append("Storage Scan Metadata:\n")
            append(sanitizedContext)
            if (!userQuestion.isNullOrBlank()) {
                append("\n\nUser Question: ")
                append(userQuestion.trim().take(500))
            } else {
                append("\n\nProvide:\n1. A short summary of what is using space.\n2. Top safe cleanup candidates to review.\n3. Folder organization tips.\n4. Files that must NOT be removed.")
            }
        }

        callGroqApi(apiKey, model, systemPrompt, userPrompt).map { text ->
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val recs = lines
                .filter { it.startsWith("-") || it.startsWith("•") || it.matches(Regex("^\\d+[.)].+")) }
                .take(8)
            AiAnalysisResult(
                summary = text.trim(),
                recommendations = recs,
                safetyNotes = "AI suggestions are advisory only. Nuvora Boost never deletes files automatically.",
                modelUsed = model,
                generatedAtMillis = System.currentTimeMillis()
            )
        }
    }

    override suspend fun explainFile(
        item: ScannableFileItem,
        consent: AiConsentState
    ): Result<AiFileExplanation> = withContext(dispatchers.io) {
        if (!consent.isEnabledByUser || !consent.allowMetadataSharing) {
            return@withContext Result.failure(IllegalStateException("AI consent is required."))
        }
        if (StorageFileClassifier.isExcludedImageOrVideo(item.name, item.mimeType)) {
            return@withContext Result.failure(IllegalArgumentException("Photos and videos are never sent to AI."))
        }
        val apiKey = keyStore.readApiKey()
            ?: return@withContext Result.failure(IllegalStateException("No Groq API key configured."))

        val model = keyStore.getSelectedModel()
        val ext = item.fileExtension.ifBlank { "unknown" }
        val cats = item.categories.joinToString(", ") { it.label }
        val safePath = if (consent.includeSanitizedPaths) item.relativePath.take(120) else "hidden"
        val prompt = "Explain this Android shared-storage file metadata briefly (do not guess contents): " +
            "extension=.$ext, size=${Formatters.formatBytes(item.sizeBytes)}, " +
            "categories=[$cats], relativePath=$safePath, reason=${item.classificationReason}."

        callGroqApi(
            apiKey = apiKey,
            model = model,
            systemPrompt = "Explain Android file types and cleanup safety concisely. Never tell the user to auto-delete without checking.",
            userPrompt = prompt
        ).map { reply ->
            AiFileExplanation(
                uriString = item.uriString,
                fileName = item.name,
                summary = reply.trim(),
                safetyAssessment = "Review manually before deleting.",
                isLikelySafeToReviewForDeletion = StorageFileCategory.TEMPORARY in item.categories ||
                    StorageFileCategory.APP_RESIDUAL in item.categories
            )
        }
    }

    override suspend fun suggestOrganization(
        items: List<ScannableFileItem>,
        consent: AiConsentState
    ): Result<List<AiOrganizationSuggestion>> = withContext(dispatchers.io) {
        Result.failure(UnsupportedOperationException("Use analyzeScanResults for combined organization recommendations."))
    }

    override suspend fun recommendCleanupCandidates(
        items: List<ScannableFileItem>,
        consent: AiConsentState
    ): Result<List<AiCleanupRecommendation>> = withContext(dispatchers.io) {
        Result.failure(UnsupportedOperationException("Use analyzeScanResults for combined cleanup recommendations."))
    }

    /**
     * Strictly minimal metadata serializer. Never includes media, file contents, or sensitive identifiers.
     */
    internal fun buildSanitizedContext(
        scanResult: StorageScanResult,
        includeSanitizedPaths: Boolean
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Scan Mode: ${scanResult.scanMode.label}")
        sb.appendLine("Directories Inspected: ${scanResult.directoriesInspected}, Skipped: ${scanResult.directoriesSkipped}")
        sb.appendLine("Non-Media Files Inspected: ${scanResult.totalScannedFiles} (${Formatters.formatBytes(scanResult.totalScannedBytes)})")
        sb.appendLine("Excluded Photos/Videos/Thumbnails Count: ${scanResult.excludedMediaCount}")
        sb.appendLine("Protected/Inaccessible Skipped: ${scanResult.excludedSystemCount}")
        sb.appendLine("Category Totals:")
        sb.appendLine("- Large files: ${Formatters.formatBytes(scanResult.largeFilesBytes)}")
        sb.appendLine("- Duplicate redundant bytes: ${Formatters.formatBytes(scanResult.duplicateRedundantBytes)}")
        sb.appendLine("- Temporary files: ${Formatters.formatBytes(scanResult.temporaryBytes)}")
        sb.appendLine("- APK installers: ${Formatters.formatBytes(scanResult.apkBytes)}")
        sb.appendLine("- Archives: ${Formatters.formatBytes(scanResult.archiveBytes)}")
        sb.appendLine("- Documents: ${Formatters.formatBytes(scanResult.documentsBytes)}")
        sb.appendLine("- App residuals: ${Formatters.formatBytes(scanResult.residualBytes)}")
        sb.appendLine("- Empty directories: ${scanResult.emptyDirectoriesCount}")

        val eligibleItems = scanResult.items
            .filterNot { StorageFileClassifier.isExcludedImageOrVideo(it.name, it.mimeType) }
            .sortedByDescending { it.sizeBytes }
            .take(MAX_METADATA_ITEMS)

        if (eligibleItems.isNotEmpty()) {
            sb.appendLine("Top Non-Media Items (metadata only):")
            eligibleItems.forEach { item ->
                val ext = if (item.isDirectory) "DIR" else ".${item.fileExtension.ifBlank { "none" }}"
                val cats = item.categories.joinToString("/") { it.label }
                val date = Formatters.formatTimestamp(item.lastModifiedMillis)
                val pathPart = if (includeSanitizedPaths) " path=${item.relativePath.take(80)}" else ""
                sb.appendLine("- ext=$ext size=${Formatters.formatBytes(item.sizeBytes)} modified=$date cats=[$cats]$pathPart")
            }
        }
        return sb.toString()
    }

    private fun callGroqApi(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String
    ): Result<String> = runCatching {
        val endpoint = keyStore.getProxyEndpoint() ?: GROQ_CHAT_ENDPOINT
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }

        try {
            val payload = JSONObject().apply {
                put("model", model)
                put("temperature", 0.2)
                put("max_tokens", 700)
                put(
                    "messages",
                    JSONArray()
                        .put(JSONObject().put("role", "system").put("content", systemPrompt))
                        .put(JSONObject().put("role", "user").put("content", userPrompt))
                )
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader -> reader.readText() }
            }.orEmpty()

            if (code !in 200..299) {
                val safeMsg = when (code) {
                    401 -> "Invalid or revoked Groq API key (HTTP 401)."
                    429 -> "Groq rate limit reached (HTTP 429). Please retry shortly."
                    else -> "Groq API error (HTTP $code)."
                }
                throw IllegalStateException(safeMsg)
            }

            val json = JSONObject(body)
            val content = json
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")

            content.ifBlank { throw IllegalStateException("Groq returned an empty response.") }
        } finally {
            conn.disconnect()
        }
    }
}
