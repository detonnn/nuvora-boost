import Foundation

final class GroqAiService {
    static let defaultModel = "llama-3.3-70b-versatile"
    private let endpoint = URL(string: "https://api.groq.com/openai/v1/chat/completions")!
    private let keyStore: KeychainSecretStore

    init(keyStore: KeychainSecretStore = KeychainSecretStore()) {
        self.keyStore = keyStore
    }

    var isKeyConfigured: Bool { keyStore.hasApiKey }

    func saveKey(_ key: String) -> Bool { keyStore.saveApiKey(key) }
    func removeKey() { keyStore.removeApiKey() }

    func analyze(
        scan: StorageScanSummary,
        consent: AiConsentState,
        model: String = defaultModel,
        question: String? = nil
    ) async throws -> AiAnalysisResponse {
        guard consent.isEnabled, consent.allowMetadataSharing else {
            throw NSError(domain: "NuvoraAI", code: 1, userInfo: [NSLocalizedDescriptionKey: "Enable AI and accept metadata consent first."])
        }
        guard let apiKey = keyStore.readApiKey(), !apiKey.isEmpty else {
            throw NSError(domain: "NuvoraAI", code: 2, userInfo: [NSLocalizedDescriptionKey: "No Groq API key saved in iOS Keychain."])
        }

        let contextText = buildSanitizedContext(scan: scan, includePaths: consent.includeSanitizedPaths)
        let prompt = question?.isEmpty == false
            ? "\(contextText)\n\nUser Question: \(question!)"
            : "\(contextText)\n\nSummarize space usage, safe cleanup candidates, and organization tips. Never suggest deleting photos or videos."

        let payload: [String: Any] = [
            "model": model.isEmpty ? Self.defaultModel : model,
            "temperature": 0.2,
            "max_tokens": 600,
            "messages": [
                ["role": "system", "content": "You are Nuvora Boost's iOS storage assistant. Analyze ONLY real non-media metadata. Never invent files or advise auto-deletion."],
                ["role": "user", "content": prompt]
            ]
        ]

        var request = URLRequest(url: endpoint)
        request.httpMethod = "POST"
        request.timeoutInterval = 25
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("Bearer \(apiKey)", forHTTPHeaderField: "Authorization")
        request.httpBody = try JSONSerialization.data(withJSONObject: payload)

        let (data, response) = try await URLSession.shared.data(for: request)
        guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
            let code = (response as? HTTPURLResponse)?.statusCode ?? -1
            throw NSError(domain: "NuvoraAI", code: code, userInfo: [NSLocalizedDescriptionKey: "Groq API error (HTTP \(code))."])
        }

        guard
            let json = try JSONSerialization.jsonObject(with: data) as? [String: Any],
            let choices = json["choices"] as? [[String: Any]],
            let message = choices.first?["message"] as? [String: Any],
            let content = message["content"] as? String
        else {
            throw NSError(domain: "NuvoraAI", code: -2, userInfo: [NSLocalizedDescriptionKey: "Unexpected Groq API response."])
        }

        return AiAnalysisResponse(summary: content.trimmingCharacters(in: .whitespacesAndNewlines), modelUsed: model, generatedAt: Date())
    }

    /// Requests a structured JSON action plan from Groq AI and validates every single action
    /// against the authoritative [StorageScanSummary] using [IosAiActionValidator].
    func proposeStructuredActionPlan(
        scan: StorageScanSummary,
        consent: AiConsentState,
        model: String = defaultModel,
        instruction: String
    ) async throws -> IosAgentActionPlan {
        guard consent.isEnabled, consent.allowMetadataSharing else {
            throw NSError(domain: "NuvoraAI", code: 1, userInfo: [NSLocalizedDescriptionKey: "Enable AI and accept metadata consent first."])
        }
        guard let apiKey = keyStore.readApiKey(), !apiKey.isEmpty else {
            throw NSError(domain: "NuvoraAI", code: 2, userInfo: [NSLocalizedDescriptionKey: "No Groq API key saved in iOS Keychain."])
        }

        let contextText = buildSanitizedContext(scan: scan, includePaths: consent.includeSanitizedPaths)
        let systemPrompt = """
        You are Nuvora Boost's iOS file agent. Respond ONLY with a valid JSON object matching:
        {"title":"string","summary":"string","actions":[{"type":"CREATE_FOLDER|MOVE_FILE|RENAME_FILE|DELETE_FILE|DELETE_EMPTY_FOLDER","fileId":"exact_id_or_null","destinationFolder":"relative_or_null","targetName":"name_or_null","reason":"string"}]}
        Rules: Only reference exact fileId values from context. Never invent IDs, paths, or sizes. Never touch photos or videos.
        """
        let userPrompt = "\(contextText)\n\nUser request: \(instruction)"

        let payload: [String: Any] = [
            "model": model.isEmpty ? Self.defaultModel : model,
            "temperature": 0.1,
            "max_tokens": 800,
            "response_format": ["type": "json_object"],
            "messages": [
                ["role": "system", "content": systemPrompt],
                ["role": "user", "content": userPrompt]
            ]
        ]

        var request = URLRequest(url: endpoint)
        request.httpMethod = "POST"
        request.timeoutInterval = 25
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("Bearer \(apiKey)", forHTTPHeaderField: "Authorization")
        request.httpBody = try JSONSerialization.data(withJSONObject: payload)

        let (data, response) = try await URLSession.shared.data(for: request)
        guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
            let code = (response as? HTTPURLResponse)?.statusCode ?? -1
            throw NSError(domain: "NuvoraAI", code: code, userInfo: [NSLocalizedDescriptionKey: "Groq API error (HTTP \(code))."])
        }

        guard
            let json = try JSONSerialization.jsonObject(with: data) as? [String: Any],
            let choices = json["choices"] as? [[String: Any]],
            let message = choices.first?["message"] as? [String: Any],
            let content = message["content"] as? String
        else {
            throw NSError(domain: "NuvoraAI", code: -2, userInfo: [NSLocalizedDescriptionKey: "Unexpected Groq API response."])
        }

        return try Self.parseStructuredActionPlan(jsonText: content, against: scan)
    }

    /// Strict parser rejecting malformed JSON or unknown action types, then passing through [IosAiActionValidator].
    static func parseStructuredActionPlan(jsonText: String, against scan: StorageScanSummary) throws -> IosAgentActionPlan {
        guard let data = jsonText.data(using: .utf8),
              let root = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              let rawActions = root["actions"] as? [[String: Any]] else {
            throw NSError(domain: "NuvoraAI", code: -3, userInfo: [NSLocalizedDescriptionKey: "Malformed AI action JSON."])
        }

        let title = (root["title"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
            .isEmpty == false ? (root["title"] as! String) : "AI Proposed Plan"
        let summary = (root["summary"] as? String) ?? "Review every validated action before confirming."

        var parsed: [IosAgentProposedAction] = []
        var rejected: [String] = []

        for (idx, obj) in rawActions.enumerated() {
            guard let rawType = (obj["type"] as? String)?.uppercased() else {
                rejected.append("Rejected action #\(idx + 1): missing type.")
                continue
            }
            let type: IosAgentActionType
            switch rawType {
            case "CREATE_FOLDER": type = .createFolder
            case "MOVE_FILE": type = .moveFile
            case "RENAME_FILE": type = .renameFile
            case "DELETE_FILE": type = .deleteFile
            case "DELETE_EMPTY_FOLDER": type = .deleteEmptyFolder
            default:
                rejected.append("Rejected action #\(idx + 1): unknown type '\(rawType)'.")
                continue
            }
            let fileId = obj["fileId"] as? String
            let dest = obj["destinationFolder"] as? String
            let targetName = obj["targetName"] as? String
            let reason = (obj["reason"] as? String) ?? "Proposed by Groq AI"
            let risk: IosAgentRiskLevel = (type == .deleteFile) ? .high : (type == .moveFile || type == .renameFile ? .medium : .low)

            // Never trust AI-supplied sizeBytes or originalPath — validator fills them from real scan records.
            parsed.append(
                IosAgentProposedAction(
                    id: "ai_\(idx)_\(rawType)",
                    type: type,
                    fileId: fileId,
                    originalRelativePath: fileId ?? dest ?? "",
                    targetName: targetName,
                    destinationRelativeFolder: dest,
                    collisionResolvedName: nil,
                    sizeBytes: 0,
                    lastModified: nil,
                    reason: reason,
                    riskLevel: risk
                )
            )
        }

        let rawPlan = IosAgentActionPlan(id: UUID().uuidString, title: title, summary: summary, actions: parsed, rejectedReasons: rejected)
        return IosAiActionValidator.validate(plan: rawPlan, against: scan)
    }

    private func buildSanitizedContext(scan: StorageScanSummary, includePaths: Bool) -> String {
        var lines = [
            "Root: \(scan.rootName)",
            "Non-media files inspected: \(scan.totalFilesInspected) (\(NuvoraFormatters.formatBytes(scan.totalScannedBytes)))",
            "Excluded media count: \(scan.excludedMediaCount)",
            "Empty folders: \(scan.emptyFoldersCount)",
            "Duplicate redundant bytes: \(NuvoraFormatters.formatBytes(scan.duplicateRedundantBytes))",
            "Top items:"
        ]
        let mediaExts: Set<String> = ["jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "tiff", "svg", "mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v", "mpeg"]
        let safeItems = scan.items.filter { !mediaExts.contains($0.fileExtension.lowercased()) }
        for item in safeItems.prefix(30) {
            let ext = item.isDirectory ? "DIR" : ".\(item.fileExtension.isEmpty ? "none" : item.fileExtension)"
            let pathPart = includePaths ? " path=\(item.relativePath.prefix(80))" : ""
            lines.append("- fileId=\(item.id) ext=\(ext) size=\(NuvoraFormatters.formatBytes(item.sizeBytes)) cats=[\(item.categories.map(\.rawValue).joined(separator: "/"))]\(pathPart)")
        }
        return lines.joined(separator: "\n")
    }
}
