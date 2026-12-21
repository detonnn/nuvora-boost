import SwiftUI
import UniformTypeIdentifiers

@MainActor
final class StorageViewModel: ObservableObject {
    @Published var scanSummary: StorageScanSummary?
    @Published var authorizedRootURL: URL?
    @Published var authorizedRequiresScope: Bool = false
    @Published var bookmarkStatusMessage: String?
    @Published var isScanning = false
    @Published var selectedIDs: Set<String> = []
    @Published var activeFilter: StorageFileCategory? = nil
    @Published var showConfirmDelete = false
    @Published var lastOutcomeMessage: String?

    private let scanner = StorageScannerService()
    private let organizer = IosFileOrganizerExecutor()
    private let bookmarkStore = SecurityScopedBookmarkStore()

    init() {
        restoreSavedFolderIfAvailable()
    }

    func restoreSavedFolderIfAvailable() {
        switch bookmarkStore.restore() {
        case .none:
            break
        case .restored(let url, let name, let refreshed):
            authorizedRootURL = url
            authorizedRequiresScope = true
            bookmarkStatusMessage = refreshed ? "Restored folder '\(name)' (bookmark refreshed)." : "Restored authorized folder '\(name)'."
        case .revoked(let reason):
            authorizedRootURL = nil
            authorizedRequiresScope = false
            bookmarkStatusMessage = reason
        }
    }

    func forgetSavedFolder() {
        bookmarkStore.clear()
        authorizedRootURL = nil
        authorizedRequiresScope = false
        bookmarkStatusMessage = "Cleared saved folder authorization."
    }

    var filteredItems: [ScannableFileItem] {
        let all = scanSummary?.items ?? []
        guard let filter = activeFilter else { return all }
        return all.filter { $0.categories.contains(filter) }
    }

    var selectedItems: [ScannableFileItem] {
        scanSummary?.items.filter { selectedIDs.contains($0.id) } ?? []
    }

    var selectedBytes: Int64 {
        selectedItems.reduce(0) { $0 + $1.sizeBytes }
    }

    func scanAppSandbox() {
        guard !isScanning else { return }
        isScanning = true
        let root = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSTemporaryDirectory())
        authorizedRootURL = root
        authorizedRequiresScope = false
        Task {
            let result = await scanner.scanAppSandbox()
            self.scanSummary = result
            self.selectedIDs = []
            self.isScanning = false
        }
    }

    func scanPickedFolder(url: URL) {
        guard !isScanning else { return }
        isScanning = true
        authorizedRootURL = url
        authorizedRequiresScope = true
        _ = bookmarkStore.save(url: url)
        bookmarkStatusMessage = "Saved access for '\(url.lastPathComponent)'."
        Task {
            let result = await scanner.scanDirectory(rootURL: url, requiresSecurityScope: true)
            self.scanSummary = result
            self.selectedIDs = []
            self.isScanning = false
        }
    }

    func executeAgentPlan(_ plan: IosAgentActionPlan) async -> IosBatchExecutionReport? {
        guard let scan = scanSummary, let root = authorizedRootURL else { return nil }
        let report = await organizer.execute(plan: plan, scan: scan, rootURL: root, requiresSecurityScope: authorizedRequiresScope)
        // Refresh scan summary after file mutations
        let refreshed = await scanner.scanDirectory(rootURL: root, rootName: scan.rootName, requiresSecurityScope: authorizedRequiresScope)
        self.scanSummary = refreshed
        return report
    }

    func undoRollback(_ records: [IosRollbackRecord]) async -> (restored: Int, failed: Int) {
        let result = await organizer.undo(
            records,
            rootURL: authorizedRootURL,
            requiresSecurityScope: authorizedRequiresScope
        )
        if let root = authorizedRootURL, let scan = scanSummary {
            self.scanSummary = await scanner.scanDirectory(rootURL: root, rootName: scan.rootName, requiresSecurityScope: authorizedRequiresScope)
        }
        return result
    }

    func toggleSelection(id: String) {
        if selectedIDs.contains(id) {
            selectedIDs.remove(id)
        } else {
            selectedIDs.insert(id)
        }
    }

    func confirmAndDelete(history: HistoryStore) {
        let toDelete = selectedItems
        guard !toDelete.isEmpty else { return }
        Task {
            let result = await scanner.deleteItems(
                toDelete,
                rootURL: authorizedRootURL,
                requiresSecurityScope: authorizedRequiresScope
            )
            let msg = "Deleted \(result.deleted) item(s), freed \(NuvoraFormatters.formatBytes(result.freedBytes))" + (result.failed > 0 ? " (\(result.failed) failed)." : ".")
            self.lastOutcomeMessage = msg
            history.add(HistoryRecord(eventType: .cleanup, summary: msg, reclaimedBytes: result.freedBytes))
            let deletedSet = Set(toDelete.map(\.id))
            if let current = scanSummary {
                scanSummary = StorageScanSummary(
                    scannedAt: current.scannedAt,
                    rootName: current.rootName,
                    totalFilesInspected: current.totalFilesInspected,
                    totalScannedBytes: current.totalScannedBytes,
                    excludedMediaCount: current.excludedMediaCount,
                    emptyFoldersCount: current.emptyFoldersCount,
                    duplicateRedundantBytes: current.duplicateRedundantBytes,
                    durationSeconds: current.durationSeconds,
                    items: current.items.filter { !deletedSet.contains($0.id) }
                )
            }
            self.selectedIDs = []
            self.showConfirmDelete = false
        }
    }
}

struct StorageView: View {
    @Environment(\.nuvoraPalette) private var colors
    @EnvironmentObject private var historyStore: HistoryStore
    @ObservedObject var viewModel: StorageViewModel
    @State private var showFolderPicker = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    NuvoraCard(highlighted: true) {
                        Text("Sandboxed Storage Scanner")
                            .font(.headline)
                            .foregroundColor(colors.primaryText)
                        Text("iOS protects other apps and system directories. Scan Nuvora's own cache or pick any folder from the Files app. Photos and videos are never deleted.")
                            .font(.caption)
                            .foregroundColor(colors.secondaryText)
                        HStack(spacing: 10) {
                            Button {
                                viewModel.scanAppSandbox()
                            } label: {
                                Text(viewModel.isScanning ? "Scanning..." : "Scan Sandbox")
                                    .font(.subheadline.weight(.semibold))
                                    .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(colors.primaryAccent)
                            .foregroundColor(colors.onPrimary)
                            .disabled(viewModel.isScanning)

                            Button {
                                showFolderPicker = true
                            } label: {
                                Text("Choose Folder")
                                    .font(.subheadline.weight(.semibold))
                                    .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.bordered)
                            .disabled(viewModel.isScanning)
                        }
                    }
                    .nuvoraEntrance(delay: 0.04)

                    if let msg = viewModel.lastOutcomeMessage {
                        NuvoraCard {
                            Text(msg).font(.caption).foregroundColor(colors.success)
                        }
                    }

                    if let res = viewModel.scanSummary {
                        NuvoraCard {
                            HStack {
                                Text("\(res.rootName) • \(res.totalFilesInspected) files")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundColor(colors.primaryText)
                                Spacer()
                                StatusPill(text: String(format: "%.1fs", res.durationSeconds), color: colors.primaryAccent)
                            }
                            HStack {
                                MetricStatColumn(label: "Scanned", value: NuvoraFormatters.formatBytes(res.totalScannedBytes))
                                Spacer()
                                MetricStatColumn(label: "Candidates", value: NuvoraFormatters.formatBytes(res.candidateBytes))
                                Spacer()
                                MetricStatColumn(label: "Empty Dirs", value: "\(res.emptyFoldersCount)")
                            }
                        }

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                Button("All") { viewModel.activeFilter = nil }
                                    .buttonStyle(.borderedProminent)
                                    .tint(viewModel.activeFilter == nil ? colors.primaryAccent : colors.trackBackground)
                                    .foregroundColor(viewModel.activeFilter == nil ? colors.onPrimary : colors.primaryText)
                                ForEach(StorageFileCategory.allCases) { cat in
                                    Button(cat.rawValue) { viewModel.activeFilter = cat }
                                        .buttonStyle(.borderedProminent)
                                        .tint(viewModel.activeFilter == cat ? colors.primaryAccent : colors.trackBackground)
                                        .foregroundColor(viewModel.activeFilter == cat ? colors.onPrimary : colors.primaryText)
                                }
                            }
                        }

                        ForEach(viewModel.filteredItems.prefix(80)) { item in
                            NuvoraCard(highlighted: viewModel.selectedIDs.contains(item.id)) {
                                HStack {
                                    Image(systemName: viewModel.selectedIDs.contains(item.id) ? "checkmark.circle.fill" : "circle")
                                        .foregroundColor(colors.primaryAccent)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(item.name).font(.subheadline.weight(.medium)).foregroundColor(colors.primaryText).lineLimit(1)
                                        Text(item.classificationReason).font(.caption2).foregroundColor(colors.secondaryText).lineLimit(1)
                                    }
                                    Spacer()
                                    Text(item.isDirectory ? "Folder" : NuvoraFormatters.formatBytes(item.sizeBytes))
                                        .font(.caption.weight(.semibold))
                                        .foregroundColor(colors.primaryText)
                                }
                                .contentShape(Rectangle())
                                .onTapGesture { viewModel.toggleSelection(id: item.id) }
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(colors.background)
            .navigationTitle("Storage")
            .safeAreaInset(edge: .bottom) {
                if !viewModel.selectedIDs.isEmpty {
                    NuvoraCard(highlighted: true) {
                        HStack {
                            VStack(alignment: .leading) {
                                Text("\(viewModel.selectedIDs.count) selected").font(.subheadline.weight(.semibold))
                                Text(NuvoraFormatters.formatBytes(viewModel.selectedBytes)).font(.caption).foregroundColor(colors.primaryAccent)
                            }
                            Spacer()
                            Button("Review & Clean") {
                                viewModel.showConfirmDelete = true
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(colors.danger)
                        }
                    }
                    .padding(16)
                }
            }
            .fileImporter(isPresented: $showFolderPicker, allowedContentTypes: [.folder]) { result in
                if case .success(let url) = result {
                    viewModel.scanPickedFolder(url: url)
                }
            }
            .alert("Confirm Permanent Deletion", isPresented: $viewModel.showConfirmDelete) {
                Button("Cancel", role: .cancel) {}
                Button("Delete \(viewModel.selectedIDs.count) Item(s)", role: .destructive) {
                    viewModel.confirmAndDelete(history: historyStore)
                }
            } message: {
                Text("This permanently deletes \(NuvoraFormatters.formatBytes(viewModel.selectedBytes)) of selected non-media files.")
            }
        }
    }
}
