import Foundation

/// Persists user-authorized folder bookmarks across app launches using iOS security-scoped bookmarks.
/// Handles stale bookmarks and revoked access gracefully — never accesses unauthorized folders silently.
final class SecurityScopedBookmarkStore {
    private let defaultsKey = "nuvora_ios_folder_bookmark_v1"
    private let nameKey = "nuvora_ios_folder_name_v1"

    enum RestoreResult {
        case none
        case restored(url: URL, name: String, wasRefreshed: Bool)
        case revoked(reason: String)
    }

    func save(url: URL) -> Bool {
        let accessed = url.startAccessingSecurityScopedResource()
        defer { if accessed { url.stopAccessingSecurityScopedResource() } }
        do {
            let data = try url.bookmarkData(
                options: .minimalBookmark,
                includingResourceValuesForKeys: nil,
                relativeTo: nil
            )
            UserDefaults.standard.set(data, forKey: defaultsKey)
            UserDefaults.standard.set(url.lastPathComponent, forKey: nameKey)
            return true
        } catch {
            return false
        }
    }

    func restore() -> RestoreResult {
        guard let data = UserDefaults.standard.data(forKey: defaultsKey) else {
            return .none
        }
        let savedName = UserDefaults.standard.string(forKey: nameKey) ?? "Authorized Folder"
        do {
            var isStale = false
            let url = try URL(
                resolvingBookmarkData: data,
                options: [],
                relativeTo: nil,
                bookmarkDataIsStale: &isStale
            )
            let accessed = url.startAccessingSecurityScopedResource()
            defer { if accessed { url.stopAccessingSecurityScopedResource() } }

            // Verify folder is still readable
            guard FileManager.default.isReadableFile(atPath: url.path) else {
                clear()
                return .revoked(reason: "Permission to '\(savedName)' was revoked. Please reselect the folder.")
            }

            if isStale {
                let refreshed = save(url: url)
                return .restored(url: url, name: savedName, wasRefreshed: refreshed)
            }
            return .restored(url: url, name: savedName, wasRefreshed: false)
        } catch {
            clear()
            return .revoked(reason: "Saved folder bookmark is invalid or expired. Please reselect '\(savedName)'.")
        }
    }

    func clear() {
        UserDefaults.standard.removeObject(forKey: defaultsKey)
        UserDefaults.standard.removeObject(forKey: nameKey)
    }
}
