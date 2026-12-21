import Foundation

enum IosAgentActionType: String, CaseIterable {
    case createFolder = "Create Folder"
    case moveFile = "Move File"
    case renameFile = "Rename File"
    case deleteFile = "Delete File"
    case deleteEmptyFolder = "Delete Empty Folder"
}

enum IosAgentRiskLevel: String {
    case low = "Low Risk"
    case medium = "Review Carefully"
    case high = "Destructive"
}

struct IosAgentProposedAction: Identifiable, Hashable {
    let id: String
    let type: IosAgentActionType
    let fileId: String?
    let originalRelativePath: String
    let targetName: String?
    let destinationRelativeFolder: String?
    let collisionResolvedName: String?
    let sizeBytes: Int64
    let lastModified: Date?
    let reason: String
    let riskLevel: IosAgentRiskLevel
}

struct IosAgentActionPlan: Identifiable {
    let id: String
    let title: String
    let summary: String
    let actions: [IosAgentProposedAction]
    let rejectedReasons: [String]

    var totalAffectedFiles: Int {
        actions.filter { $0.type != .createFolder }.count
    }

    var totalBytes: Int64 {
        actions.filter { $0.type != .createFolder && $0.type != .deleteEmptyFolder }
            .reduce(0) { $0 + $1.sizeBytes }
    }
}

struct IosRollbackRecord: Hashable {
    let originalURL: URL
    let newURL: URL
    let type: IosAgentActionType
}

struct IosBatchExecutionReport {
    let planTitle: String
    let succeededCount: Int
    let failedCount: Int
    let freedBytes: Int64
    let failures: [String]
    let rollbackRecords: [IosRollbackRecord]
}

enum IosAiActionValidator {
    private static let imageExtensions: Set<String> = ["jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "tiff", "svg"]
    private static let videoExtensions: Set<String> = ["mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v", "mpeg"]
    private static let invalidNameChars = CharacterSet(charactersIn: "/\\:*?\"<>|\0")

    static func validate(plan: IosAgentActionPlan, against scan: StorageScanSummary) -> IosAgentActionPlan {
        let byId = Dictionary(uniqueKeysWithValues: scan.items.map { ($0.id, $0) })
        var existingLower = Set(scan.items.map { $0.relativePath.lowercased() })
        var accepted: [IosAgentProposedAction] = []
        var rejected = plan.rejectedReasons

        for action in plan.actions {
            switch action.type {
            case .createFolder:
                guard let dest = sanitizeRelativeFolder(action.destinationRelativeFolder) else {
                    rejected.append("Rejected folder creation: invalid path '\(action.destinationRelativeFolder ?? "")'.")
                    continue
                }
                accepted.append(
                    IosAgentProposedAction(
                        id: action.id, type: .createFolder, fileId: nil,
                        originalRelativePath: action.originalRelativePath, targetName: nil,
                        destinationRelativeFolder: dest, collisionResolvedName: nil,
                        sizeBytes: 0, lastModified: nil, reason: action.reason, riskLevel: .low
                    )
                )

            case .deleteFile:
                guard let record = lookupValidRecord(action, byId: byId, rejected: &rejected) else { continue }
                guard !record.isDirectory else {
                    rejected.append("Rejected delete for '\(record.name)': directory must use Delete Empty Folder.")
                    continue
                }
                guard !isMediaExtension(record.fileExtension) else {
                    rejected.append("Rejected delete for '\(record.name)': photos and videos are strictly excluded.")
                    continue
                }
                accepted.append(
                    IosAgentProposedAction(
                        id: action.id, type: .deleteFile, fileId: record.id,
                        originalRelativePath: record.relativePath, targetName: nil,
                        destinationRelativeFolder: nil, collisionResolvedName: nil,
                        sizeBytes: record.sizeBytes, lastModified: record.lastModified,
                        reason: action.reason, riskLevel: action.riskLevel
                    )
                )

            case .deleteEmptyFolder:
                guard let record = lookupValidRecord(action, byId: byId, rejected: &rejected) else { continue }
                guard record.isDirectory else {
                    rejected.append("Rejected empty-folder delete: '\(record.name)' is not a folder.")
                    continue
                }
                accepted.append(
                    IosAgentProposedAction(
                        id: action.id, type: .deleteEmptyFolder, fileId: record.id,
                        originalRelativePath: record.relativePath, targetName: nil,
                        destinationRelativeFolder: nil, collisionResolvedName: nil,
                        sizeBytes: 0, lastModified: record.lastModified,
                        reason: action.reason, riskLevel: .low
                    )
                )

            case .moveFile:
                guard let record = lookupValidRecord(action, byId: byId, rejected: &rejected) else { continue }
                guard !record.isDirectory, !isMediaExtension(record.fileExtension) else {
                    rejected.append("Rejected move for '\(record.name)': media files and folders are protected.")
                    continue
                }
                guard let dest = sanitizeRelativeFolder(action.destinationRelativeFolder) else {
                    rejected.append("Rejected move for '\(record.name)': invalid destination folder.")
                    continue
                }
                let desiredName = action.targetName.flatMap { isValidFileName($0) ? $0 : nil } ?? record.name
                let candidate = "\(dest)/\(desiredName)".lowercased()
                let resolved = (candidate != record.relativePath.lowercased() && existingLower.contains(candidate))
                    ? uniqueName(in: dest, desired: desiredName, existingLower: existingLower)
                    : desiredName
                existingLower.insert("\(dest)/\(resolved)".lowercased())
                accepted.append(
                    IosAgentProposedAction(
                        id: action.id, type: .moveFile, fileId: record.id,
                        originalRelativePath: record.relativePath, targetName: desiredName,
                        destinationRelativeFolder: dest,
                        collisionResolvedName: resolved != desiredName ? resolved : nil,
                        sizeBytes: record.sizeBytes, lastModified: record.lastModified,
                        reason: action.reason, riskLevel: .medium
                    )
                )

            case .renameFile:
                guard let record = lookupValidRecord(action, byId: byId, rejected: &rejected) else { continue }
                guard !isMediaExtension(record.fileExtension), let target = action.targetName, isValidFileName(target) else {
                    rejected.append("Rejected rename for '\(record.name)': invalid target name or protected media.")
                    continue
                }
                let parent = (record.relativePath as NSString).deletingLastPathComponent
                let candidate = (parent.isEmpty ? target : "\(parent)/\(target)").lowercased()
                let resolved = (candidate != record.relativePath.lowercased() && existingLower.contains(candidate))
                    ? uniqueName(in: parent, desired: target, existingLower: existingLower)
                    : target
                existingLower.insert((parent.isEmpty ? resolved : "\(parent)/\(resolved)").lowercased())
                accepted.append(
                    IosAgentProposedAction(
                        id: action.id, type: .renameFile, fileId: record.id,
                        originalRelativePath: record.relativePath, targetName: target,
                        destinationRelativeFolder: nil,
                        collisionResolvedName: resolved != target ? resolved : nil,
                        sizeBytes: record.sizeBytes, lastModified: record.lastModified,
                        reason: action.reason, riskLevel: .medium
                    )
                )
            }
        }

        return IosAgentActionPlan(id: plan.id, title: plan.title, summary: plan.summary, actions: accepted, rejectedReasons: rejected)
    }

    static func sanitizeRelativeFolder(_ raw: String?) -> String? {
        guard let raw = raw?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty else { return nil }
        if raw.hasPrefix("/") || raw.hasPrefix("\\") || raw.contains(":") { return nil }
        let parts = raw.replacingOccurrences(of: "\\", with: "/").split(separator: "/").map(String.init)
        guard !parts.isEmpty else { return nil }
        for seg in parts {
            if seg.isEmpty || seg == "." || seg == ".." || seg.rangeOfCharacter(from: invalidNameChars) != nil {
                return nil
            }
        }
        return parts.joined(separator: "/")
    }

    static func isValidFileName(_ name: String) -> Bool {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, trimmed != ".", trimmed != ".." else { return false }
        return trimmed.rangeOfCharacter(from: invalidNameChars) == nil
    }

    private static func lookupValidRecord(
        _ action: IosAgentProposedAction,
        byId: [String: ScannableFileItem],
        rejected: inout [String]
    ) -> ScannableFileItem? {
        guard let fid = action.fileId, let record = byId[fid] else {
            rejected.append("Rejected \(action.type.rawValue): unknown or invented fileId '\(action.fileId ?? "")'.")
            return nil
        }
        if !record.isDirectory && action.sizeBytes > 0 && action.sizeBytes != record.sizeBytes {
            rejected.append("Rejected \(action.type.rawValue) for '\(record.name)': stale file size mismatch.")
            return nil
        }
        return record
    }

    private static func isMediaExtension(_ ext: String) -> Bool {
        let lower = ext.lowercased()
        return imageExtensions.contains(lower) || videoExtensions.contains(lower)
    }

    private static func uniqueName(in folder: String, desired: String, existingLower: Set<String>) -> String {
        let ns = desired as NSString
        let ext = ns.pathExtension
        let base = ns.deletingPathExtension
        for i in 1...999 {
            let candidate = ext.isEmpty ? "\(base) (\(i))" : "\(base) (\(i)).\(ext)"
            let full = (folder.isEmpty ? candidate : "\(folder)/\(candidate)").lowercased()
            if !existingLower.contains(full) { return candidate }
        }
        return "\(base)_\(Int(Date().timeIntervalSince1970))" + (ext.isEmpty ? "" : ".\(ext)")
    }
}

enum IosFolderOrganizerEngine {
    static func buildPlan(for prompt: String, scan: StorageScanSummary) -> IosAgentActionPlan {
        let lower = prompt.lowercased()
        let raw: IosAgentActionPlan
        if lower.contains("kosong") || lower.contains("empty") {
            raw = emptyFoldersPlan(scan)
        } else if lower.contains("mp3") || lower.contains("audio") || lower.contains("lagu") {
            raw = audioPlan(scan)
        } else if lower.contains("rapih") || lower.contains("rapi") || lower.contains("organis") || lower.contains("kelompok") {
            raw = organizePlan(scan)
        } else if lower.contains("duplikat") || lower.contains("duplicate") {
            raw = duplicatesPlan(scan)
        } else {
            raw = tempCleanupPlan(scan)
        }
        return IosAiActionValidator.validate(plan: raw, against: scan)
    }

    static func emptyFoldersPlan(_ scan: StorageScanSummary) -> IosAgentActionPlan {
        let dirs = scan.items.filter { $0.isDirectory && $0.categories.contains(.emptyDirectory) }
        return IosAgentActionPlan(
            id: UUID().uuidString,
            title: "Remove Verified Empty Folders",
            summary: dirs.isEmpty ? "No empty folders found." : "Found \(dirs.count) verified empty folder(s).",
            actions: dirs.enumerated().map { idx, d in
                IosAgentProposedAction(id: "empty_\(idx)", type: .deleteEmptyFolder, fileId: d.id, originalRelativePath: d.relativePath, targetName: nil, destinationRelativeFolder: nil, collisionResolvedName: nil, sizeBytes: 0, lastModified: d.lastModified, reason: "Verified empty directory", riskLevel: .low)
            },
            rejectedReasons: []
        )
    }

    static func audioPlan(_ scan: StorageScanSummary) -> IosAgentActionPlan {
        let audio = scan.items.filter { !$0.isDirectory && $0.categories.contains(.audio) && ($0.categories.contains(.duplicate) || $0.categories.contains(.temporary)) }
        return IosAgentActionPlan(
            id: UUID().uuidString,
            title: "Review Duplicate / Temp Audio",
            summary: audio.isEmpty ? "No duplicate or temporary audio candidates found." : "Found \(audio.count) audio candidate(s) for review.",
            actions: audio.enumerated().map { idx, f in
                IosAgentProposedAction(id: "audio_\(idx)", type: .deleteFile, fileId: f.id, originalRelativePath: f.relativePath, targetName: nil, destinationRelativeFolder: nil, collisionResolvedName: nil, sizeBytes: f.sizeBytes, lastModified: f.lastModified, reason: f.classificationReason, riskLevel: .medium)
            },
            rejectedReasons: []
        )
    }

    static func duplicatesPlan(_ scan: StorageScanSummary) -> IosAgentActionPlan {
        let grouped = Dictionary(grouping: scan.items.filter { !$0.isDirectory && $0.duplicateGroupHash != nil }, by: { $0.duplicateGroupHash! })
            .values.filter { $0.count > 1 }
        let redundant = grouped.flatMap { group in
            group.sorted { ($0.lastModified ?? .distantPast) < ($1.lastModified ?? .distantPast) }.dropFirst()
        }
        return IosAgentActionPlan(
            id: UUID().uuidString,
            title: "Review Verified Duplicates",
            summary: redundant.isEmpty ? "No SHA-256 duplicate copies found." : "Found \(redundant.count) redundant copy/copies.",
            actions: redundant.enumerated().map { idx, f in
                IosAgentProposedAction(id: "dup_\(idx)", type: .deleteFile, fileId: f.id, originalRelativePath: f.relativePath, targetName: nil, destinationRelativeFolder: nil, collisionResolvedName: nil, sizeBytes: f.sizeBytes, lastModified: f.lastModified, reason: "Verified SHA-256 duplicate", riskLevel: .medium)
            },
            rejectedReasons: []
        )
    }

    static func tempCleanupPlan(_ scan: StorageScanSummary) -> IosAgentActionPlan {
        let temps = scan.items.filter { !$0.isDirectory && $0.categories.contains(.temporary) }
        return IosAgentActionPlan(
            id: UUID().uuidString,
            title: "Clean Temporary Files",
            summary: temps.isEmpty ? "No temporary files found." : "Found \(temps.count) temporary file(s) ready for review.",
            actions: temps.enumerated().map { idx, f in
                IosAgentProposedAction(id: "tmp_\(idx)", type: .deleteFile, fileId: f.id, originalRelativePath: f.relativePath, targetName: nil, destinationRelativeFolder: nil, collisionResolvedName: nil, sizeBytes: f.sizeBytes, lastModified: f.lastModified, reason: "Temporary file", riskLevel: .low)
            },
            rejectedReasons: []
        )
    }

    static func organizePlan(_ scan: StorageScanSummary) -> IosAgentActionPlan {
        let rootFiles = scan.items.filter { !$0.isDirectory && !$0.relativePath.contains("/") }
        var actions: [IosAgentProposedAction] = []
        var createdFolders = Set<String>()
        for (idx, file) in rootFiles.enumerated() {
            let folder: String?
            if file.categories.contains(.archive) { folder = "Archives" }
            else if file.categories.contains(.document) { folder = "Documents" }
            else if file.categories.contains(.audio) { folder = "Audio" }
            else { folder = nil }
            guard let dest = folder else { continue }
            if !createdFolders.contains(dest) {
                createdFolders.insert(dest)
                actions.append(IosAgentProposedAction(id: "mkdir_\(dest)", type: .createFolder, fileId: nil, originalRelativePath: "/", targetName: nil, destinationRelativeFolder: dest, collisionResolvedName: nil, sizeBytes: 0, lastModified: nil, reason: "Create \(dest)/ folder", riskLevel: .low))
            }
            actions.append(IosAgentProposedAction(id: "move_\(idx)", type: .moveFile, fileId: file.id, originalRelativePath: file.relativePath, targetName: file.name, destinationRelativeFolder: dest, collisionResolvedName: nil, sizeBytes: file.sizeBytes, lastModified: file.lastModified, reason: "Organize into \(dest)/", riskLevel: .medium))
        }
        return IosAgentActionPlan(
            id: UUID().uuidString,
            title: "Organize Folder by Type",
            summary: actions.isEmpty ? "No loose archives, documents, or audio files at folder root." : "Ready to organize files into Archives, Documents, and Audio.",
            actions: actions,
            rejectedReasons: []
        )
    }
}

/// Real NSFileCoordinator-backed executor strictly scoped to the authorized root URL.
actor IosFileOrganizerExecutor {
    func execute(plan: IosAgentActionPlan, scan: StorageScanSummary, rootURL: URL, requiresSecurityScope: Bool) -> IosBatchExecutionReport {
        let accessed = requiresSecurityScope ? rootURL.startAccessingSecurityScopedResource() : false
        defer { if accessed { rootURL.stopAccessingSecurityScopedResource() } }

        let validated = IosAiActionValidator.validate(plan: plan, against: scan)
        let byId = Dictionary(uniqueKeysWithValues: scan.items.map { ($0.id, $0) })
        let fm = FileManager.default
        let coordinator = NSFileCoordinator()

        var succeeded = 0
        var failed = 0
        var freed: Int64 = 0
        var failures: [String] = []
        var rollbacks: [IosRollbackRecord] = []

        for action in validated.actions {
            switch action.type {
            case .createFolder:
                guard let rel = action.destinationRelativeFolder else { failed += 1; continue }
                let destURL = rootURL.appendingPathComponent(rel, isDirectory: true)
                do {
                    try fm.createDirectory(at: destURL, withIntermediateDirectories: true)
                    succeeded += 1
                } catch {
                    failed += 1
                    failures.append("Create \(rel): \(error.localizedDescription)")
                }

            case .deleteFile:
                guard let rec = action.fileId.flatMap({ byId[$0] }) else { failed += 1; continue }
                guard StorageScannerService.isStrictlyInside(url: rec.url, rootURL: rootURL),
                      !StorageScannerService.isSymbolicLink(url: rec.url) else {
                    failed += 1
                    failures.append("Blocked symlink or out-of-bounds path: \(rec.name)")
                    continue
                }
                var coordError: NSError?
                var didDelete = false
                coordinator.coordinate(writingItemAt: rec.url, options: .forDeleting, error: &coordError) { url in
                    do {
                        try fm.removeItem(at: url)
                        didDelete = !fm.fileExists(atPath: url.path)
                    } catch {
                        failures.append("Delete \(rec.name): \(error.localizedDescription)")
                    }
                }
                if didDelete { succeeded += 1; freed += rec.sizeBytes } else { failed += 1 }

            case .deleteEmptyFolder:
                guard let rec = action.fileId.flatMap({ byId[$0] }) else { failed += 1; continue }
                guard StorageScannerService.isStrictlyInside(url: rec.url, rootURL: rootURL),
                      !StorageScannerService.isSymbolicLink(url: rec.url) else {
                    failed += 1
                    failures.append("Blocked symlink or out-of-bounds folder: \(rec.name)")
                    continue
                }
                let contents = (try? fm.contentsOfDirectory(atPath: rec.url.path)) ?? ["non-empty"]
                guard contents.isEmpty else {
                    failed += 1
                    failures.append("Folder \(rec.name) is no longer empty")
                    continue
                }
                do {
                    try fm.removeItem(at: rec.url)
                    succeeded += 1
                } catch {
                    failed += 1
                    failures.append("Remove \(rec.name): \(error.localizedDescription)")
                }

            case .moveFile:
                guard let rec = action.fileId.flatMap({ byId[$0] }), let destRel = action.destinationRelativeFolder else {
                    failed += 1; continue
                }
                let targetName = action.collisionResolvedName ?? action.targetName ?? rec.name
                let destDir = rootURL.appendingPathComponent(destRel, isDirectory: true)
                try? fm.createDirectory(at: destDir, withIntermediateDirectories: true)
                let destURL = destDir.appendingPathComponent(targetName)
                guard !fm.fileExists(atPath: destURL.path) else {
                    failed += 1
                    failures.append("Collision: \(targetName) already exists")
                    continue
                }
                do {
                    try fm.moveItem(at: rec.url, to: destURL)
                    succeeded += 1
                    rollbacks.append(IosRollbackRecord(originalURL: rec.url, newURL: destURL, type: .moveFile))
                } catch {
                    failed += 1
                    failures.append("Move \(rec.name): \(error.localizedDescription)")
                }

            case .renameFile:
                guard let rec = action.fileId.flatMap({ byId[$0] }), let newName = action.collisionResolvedName ?? action.targetName else {
                    failed += 1; continue
                }
                let destURL = rec.url.deletingLastPathComponent().appendingPathComponent(newName)
                guard !fm.fileExists(atPath: destURL.path) else {
                    failed += 1
                    failures.append("Collision: \(newName) already exists")
                    continue
                }
                do {
                    try fm.moveItem(at: rec.url, to: destURL)
                    succeeded += 1
                    rollbacks.append(IosRollbackRecord(originalURL: rec.url, newURL: destURL, type: .renameFile))
                } catch {
                    failed += 1
                    failures.append("Rename \(rec.name): \(error.localizedDescription)")
                }
            }
        }

        return IosBatchExecutionReport(planTitle: validated.title, succeededCount: succeeded, failedCount: failed, freedBytes: freed, failures: failures, rollbackRecords: rollbacks)
    }

    func undo(_ records: [IosRollbackRecord], rootURL: URL? = nil, requiresSecurityScope: Bool = false) -> (restored: Int, failed: Int) {
        let accessed = (requiresSecurityScope && rootURL != nil) ? rootURL!.startAccessingSecurityScopedResource() : false
        defer {
            if accessed, let rootURL { rootURL.stopAccessingSecurityScopedResource() }
        }
        let fm = FileManager.default
        let coordinator = NSFileCoordinator()
        var restored = 0
        var failed = 0
        for rec in records.reversed() {
            if let rootURL {
                guard StorageScannerService.isStrictlyInside(url: rec.newURL, rootURL: rootURL),
                      StorageScannerService.isStrictlyInside(url: rec.originalURL, rootURL: rootURL) else {
                    failed += 1
                    continue
                }
            }
            guard !StorageScannerService.isSymbolicLink(url: rec.newURL),
                  fm.fileExists(atPath: rec.newURL.path),
                  !fm.fileExists(atPath: rec.originalURL.path) else {
                failed += 1
                continue
            }
            var coordError: NSError?
            var didMove = false
            coordinator.coordinate(writingItemAt: rec.newURL, options: .forMoving, writingItemAt: rec.originalURL, options: .forReplacing, error: &coordError) { src, dst in
                do {
                    try fm.moveItem(at: src, to: dst)
                    didMove = fm.fileExists(atPath: dst.path) && !fm.fileExists(atPath: src.path)
                } catch {
                    didMove = false
                }
            }
            if didMove { restored += 1 } else { failed += 1 }
        }
        return (restored, failed)
    }
}
