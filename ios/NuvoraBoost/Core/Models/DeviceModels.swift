import Foundation

enum StorageFileCategory: String, CaseIterable, Codable, Identifiable {
    case largeFile = "Large File"
    case duplicate = "Duplicate"
    case temporary = "Temporary"
    case apkOrInstaller = "Installer"
    case archive = "Archive"
    case document = "Document"
    case audio = "Audio"
    case emptyDirectory = "Empty Folder"
    case other = "Other"

    var id: String { rawValue }
}

struct ScannableFileItem: Identifiable, Hashable, Codable {
    let id: String
    let url: URL
    let name: String
    let relativePath: String
    let sizeBytes: Int64
    let lastModified: Date?
    let fileExtension: String
    let isDirectory: Bool
    var categories: Set<StorageFileCategory>
    var duplicateGroupHash: String?
    var classificationReason: String
}

struct StorageScanSummary: Identifiable {
    let id = UUID()
    let scannedAt: Date
    let rootName: String
    let totalFilesInspected: Int
    let totalScannedBytes: Int64
    let excludedMediaCount: Int
    let emptyFoldersCount: Int
    let duplicateRedundantBytes: Int64
    let durationSeconds: Double
    let items: [ScannableFileItem]

    var candidateBytes: Int64 {
        items.filter { !$0.isDirectory && isCandidate($0) }.reduce(0) { $0 + $1.sizeBytes }
    }

    private func isCandidate(_ item: ScannableFileItem) -> Bool {
        item.categories.contains(.temporary) ||
            item.categories.contains(.duplicate) ||
            item.categories.contains(.largeFile) ||
            item.categories.contains(.archive)
    }
}

struct DeviceTelemetrySnapshot {
    let deviceName: String
    let systemVersion: String
    let physicalMemoryBytes: Int64
    let availableMemoryBytes: Int64?
    let totalStorageBytes: Int64
    let availableStorageBytes: Int64
    let batteryLevelPercent: Double?
    let batteryStateLabel: String
    let isLowPowerMode: Bool
    let thermalStateLabel: String
    let capturedAt: Date

    var usedStorageBytes: Int64 { max(0, totalStorageBytes - availableStorageBytes) }
    var storageUsagePercent: Double {
        guard totalStorageBytes > 0 else { return 0 }
        return Double(usedStorageBytes) / Double(totalStorageBytes) * 100.0
    }
}

enum HistoryEventType: String, Codable {
    case scan = "Storage Scan"
    case cleanup = "Cleanup"
    case aiAnalysis = "AI Analysis"
}

struct HistoryRecord: Identifiable, Codable {
    let id: UUID
    let timestamp: Date
    let eventType: HistoryEventType
    let summary: String
    let reclaimedBytes: Int64

    init(id: UUID = UUID(), timestamp: Date = Date(), eventType: HistoryEventType, summary: String, reclaimedBytes: Int64 = 0) {
        self.id = id
        self.timestamp = timestamp
        self.eventType = eventType
        self.summary = summary
        self.reclaimedBytes = reclaimedBytes
    }
}

struct AiConsentState: Equatable {
    var isEnabled: Bool = false
    var allowMetadataSharing: Bool = false
    var includeSanitizedPaths: Bool = false
}

struct AiAnalysisResponse: Identifiable {
    let id = UUID()
    let summary: String
    let modelUsed: String
    let generatedAt: Date
}
