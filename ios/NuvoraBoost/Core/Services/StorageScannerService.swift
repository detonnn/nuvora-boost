import Foundation
import CryptoKit

/// Honest iOS sandbox & security-scoped folder scanner.
/// Never scans photos/videos for deletion. Includes audio files and streaming SHA-256 duplicates.
actor StorageScannerService {
    private static let imageExtensions: Set<String> = ["jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "tiff", "svg"]
    private static let videoExtensions: Set<String> = ["mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v", "mpeg"]
    private static let audioExtensions: Set<String> = ["mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma", "amr", "midi", "mid"]
    private static let tempExtensions: Set<String> = ["tmp", "temp", "bak", "old", "log", "part", "cache"]
    private static let archiveExtensions: Set<String> = ["zip", "rar", "7z", "tar", "gz"]
    private static let documentExtensions: Set<String> = ["pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md"]

    private static let maxFiles = 5_000
    private static let hashCapBytes: Int64 = 64 * 1024 * 1024

    func scanAppSandbox(largeFileThresholdBytes: Int64 = 50 * 1024 * 1024) async -> StorageScanSummary {
        let cachesURL = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSTemporaryDirectory())
        return await scanDirectory(rootURL: cachesURL, rootName: "App Caches", largeFileThresholdBytes: largeFileThresholdBytes, requiresSecurityScope: false)
    }

    func scanDirectory(
        rootURL: URL,
        rootName: String? = nil,
        largeFileThresholdBytes: Int64 = 50 * 1024 * 1024,
        requiresSecurityScope: Bool = true
    ) async -> StorageScanSummary {
        let start = Date()
        let accessed = requiresSecurityScope ? rootURL.startAccessingSecurityScopedResource() : false
        defer {
            if accessed { rootURL.stopAccessingSecurityScopedResource() }
        }

        let fm = FileManager.default
        let resourceKeys: Set<URLResourceKey> = [.isDirectoryKey, .isSymbolicLinkKey, .fileSizeKey, .contentModificationDateKey]
        var items: [ScannableFileItem] = []
        var totalBytes: Int64 = 0
        var excludedMedia = 0
        var emptyDirs = 0

        if let enumerator = fm.enumerator(at: rootURL, includingPropertiesForKeys: Array(resourceKeys), options: []) {
            for case let fileURL as URL in enumerator {
                if Task.isCancelled || items.count >= Self.maxFiles { break }
                guard let vals = try? fileURL.resourceValues(forKeys: resourceKeys) else { continue }
                if vals.isSymbolicLink == true { continue }

                let relPath = fileURL.path.replacingOccurrences(of: rootURL.path, with: "").trimmingCharacters(in: CharacterSet(charactersIn: "/"))
                let name = fileURL.lastPathComponent
                let isDir = vals.isDirectory == true

                if isDir {
                    let contents = (try? fm.contentsOfDirectory(atPath: fileURL.path)) ?? []
                    if contents.isEmpty {
                        emptyDirs += 1
                        items.append(
                            ScannableFileItem(
                                id: stableId(fileURL.path),
                                url: fileURL,
                                name: name,
                                relativePath: relPath,
                                sizeBytes: 0,
                                lastModified: vals.contentModificationDate,
                                fileExtension: "",
                                isDirectory: true,
                                categories: [.emptyDirectory],
                                duplicateGroupHash: nil,
                                classificationReason: "Verified empty folder"
                            )
                        )
                    }
                    continue
                }

                let ext = fileURL.pathExtension.lowercased()
                if Self.imageExtensions.contains(ext) || Self.videoExtensions.contains(ext) {
                    excludedMedia += 1
                    continue
                }

                let size = Int64(vals.fileSize ?? 0)
                totalBytes += size
                var cats: Set<StorageFileCategory> = []
                if size >= largeFileThresholdBytes { cats.insert(.largeFile) }
                if Self.tempExtensions.contains(ext) { cats.insert(.temporary) }
                if Self.archiveExtensions.contains(ext) { cats.insert(.archive) }
                if Self.documentExtensions.contains(ext) { cats.insert(.document) }
                if Self.audioExtensions.contains(ext) { cats.insert(.audio) }
                if cats.isEmpty { cats.insert(.other) }

                items.append(
                    ScannableFileItem(
                        id: stableId(fileURL.path),
                        url: fileURL,
                        name: name,
                        relativePath: relPath,
                        sizeBytes: size,
                        lastModified: vals.contentModificationDate,
                        fileExtension: ext,
                        isDirectory: false,
                        categories: cats,
                        duplicateGroupHash: nil,
                        classificationReason: cats.map(\.rawValue).joined(separator: " • ")
                    )
                )
            }
        }

        let (withDuplicates, redundantBytes) = attachDuplicates(items: items)
        let sorted = withDuplicates.sorted { $0.sizeBytes > $1.sizeBytes }
        return StorageScanSummary(
            scannedAt: Date(),
            rootName: rootName ?? rootURL.lastPathComponent,
            totalFilesInspected: sorted.filter { !$0.isDirectory }.count,
            totalScannedBytes: totalBytes,
            excludedMediaCount: excludedMedia,
            emptyFoldersCount: emptyDirs,
            duplicateRedundantBytes: redundantBytes,
            durationSeconds: Date().timeIntervalSince(start),
            items: sorted
        )
    }

    func deleteItems(
        _ items: [ScannableFileItem],
        rootURL: URL? = nil,
        requiresSecurityScope: Bool = false
    ) -> (deleted: Int, failed: Int, freedBytes: Int64) {
        let accessed = (requiresSecurityScope && rootURL != nil) ? rootURL!.startAccessingSecurityScopedResource() : false
        defer {
            if accessed, let rootURL { rootURL.stopAccessingSecurityScopedResource() }
        }
        let fm = FileManager.default
        let coordinator = NSFileCoordinator()
        var deleted = 0
        var failed = 0
        var freed: Int64 = 0
        for item in items {
            let ext = item.fileExtension.lowercased()
            if Self.imageExtensions.contains(ext) || Self.videoExtensions.contains(ext) {
                failed += 1
                continue
            }
            if let rootURL {
                guard Self.isStrictlyInside(url: item.url, rootURL: rootURL),
                      !Self.isSymbolicLink(url: item.url) else {
                    failed += 1
                    continue
                }
            } else if Self.isSymbolicLink(url: item.url) {
                failed += 1
                continue
            }
            var coordError: NSError?
            var didDelete = false
            coordinator.coordinate(writingItemAt: item.url, options: .forDeleting, error: &coordError) { url in
                do {
                    try fm.removeItem(at: url)
                    didDelete = !fm.fileExists(atPath: url.path)
                } catch {
                    didDelete = false
                }
            }
            if didDelete {
                deleted += 1
                freed += item.sizeBytes
            } else {
                failed += 1
            }
        }
        return (deleted, failed, freed)
    }

    private func attachDuplicates(items: [ScannableFileItem]) -> ([ScannableFileItem], Int64) {
        let buckets = Dictionary(grouping: items.filter { !$0.isDirectory && $0.sizeBytes >= 4096 }, by: \.sizeBytes)
            .filter { $0.value.count > 1 }
        var dupMap: [String: String] = [:]
        var redundant: Int64 = 0

        for (_, candidates) in buckets {
            var byHash: [String: [ScannableFileItem]] = [:]
            for item in candidates {
                if let hash = streamSha256(url: item.url) {
                    byHash[hash, default: []].append(item)
                }
            }
            for (hash, group) in byHash where group.count > 1 {
                redundant += group[0].sizeBytes * Int64(group.count - 1)
                let short = String(hash.prefix(12))
                for dup in group {
                    dupMap[dup.id] = short
                }
            }
        }

        let updated = items.map { item -> ScannableFileItem in
            guard let hash = dupMap[item.id] else { return item }
            var copy = item
            copy.categories.insert(.duplicate)
            copy.duplicateGroupHash = hash
            copy.classificationReason = "SHA-256 duplicate #\(hash.prefix(6))"
            return copy
        }
        return (updated, redundant)
    }

    private func streamSha256(url: URL) -> String? {
        guard let stream = InputStream(url: url) else { return nil }
        stream.open()
        defer { stream.close() }
        var hasher = SHA256()
        var buffer = [UInt8](repeating: 0, count: 32 * 1024)
        var readTotal: Int64 = 0
        while stream.hasBytesAvailable && readTotal < Self.hashCapBytes {
            let n = stream.read(&buffer, maxLength: buffer.count)
            if n <= 0 { break }
            hasher.update(data: Data(buffer[0..<n]))
            readTotal += Int64(n)
        }
        let digest = hasher.finalize()
        return digest.map { String(format: "%02x", $0) }.joined()
    }

    private func stableId(_ path: String) -> String {
        let digest = SHA256.hash(data: Data(path.utf8))
        return "f_" + digest.prefix(6).map { String(format: "%02x", $0) }.joined()
    }

    /// Component-aware containment check protecting against prefix confusion (e.g. /root vs /root2)
    /// and symbolic-link escapes outside the authorized directory.
    static func isStrictlyInside(url: URL, rootURL: URL) -> Bool {
        let rootComponents = rootURL.resolvingSymlinksInPath().standardizedFileURL.pathComponents
        let targetComponents = url.resolvingSymlinksInPath().standardizedFileURL.pathComponents
        guard targetComponents.count >= rootComponents.count else { return false }
        return Array(targetComponents.prefix(rootComponents.count)) == rootComponents
    }

    static func isSymbolicLink(url: URL) -> Bool {
        let vals = try? url.resourceValues(forKeys: [.isSymbolicLinkKey])
        return vals?.isSymbolicLink == true
    }
}
