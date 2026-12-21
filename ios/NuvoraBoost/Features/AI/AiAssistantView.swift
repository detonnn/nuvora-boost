import SwiftUI

struct AiAssistantView: View {
    @Environment(\.nuvoraPalette) private var colors
    @EnvironmentObject private var historyStore: HistoryStore
    @ObservedObject var storageVM: StorageViewModel

    @State private var promptInput = ""
    @State private var agentReply: String?
    @State private var pendingPlan: IosAgentActionPlan?
    @State private var isExecuting = false
    @State private var lastReport: IosBatchExecutionReport?
    @State private var lastRollbacks: [IosRollbackRecord] = []

    @State private var showGroqSettings = false
    @State private var consent = AiConsentState()
    @State private var apiKeyInput = ""
    @State private var modelInput = GroqAiService.defaultModel
    @State private var questionInput = ""
    @State private var isAnalyzing = false
    @State private var analysisResult: AiAnalysisResponse?
    @State private var errorMessage: String?
    @State private var hasKey = false

    private let aiService = GroqAiService()

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    // 1. AI Action Center Overview
                    NuvoraCard(highlighted: true) {
                        HStack {
                            Text("AI Action Center")
                                .font(.headline)
                                .foregroundColor(colors.primaryText)
                            Spacer()
                            StatusPill(text: NuvoraFormatters.formatBytes(storageVM.scanSummary?.candidateBytes ?? 0), color: colors.primaryAccent)
                        }
                        HStack {
                            MetricStatColumn(label: "Files", value: "\(storageVM.scanSummary?.totalFilesInspected ?? 0)")
                            Spacer()
                            MetricStatColumn(label: "Empty Dirs", value: "\(storageVM.scanSummary?.emptyFoldersCount ?? 0)")
                            Spacer()
                            MetricStatColumn(label: "Rollback", value: "\(lastRollbacks.count)")
                        }
                    }
                    .nuvoraEntrance(delay: 0.04)

                    // 2. Quick File Actions
                    NuvoraCard {
                        Text("Quick Actions").font(.subheadline.weight(.semibold)).foregroundColor(colors.primaryText)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                Button("Audio Sampah") { propose { IosFolderOrganizerEngine.audioPlan($0) } }.buttonStyle(.bordered)
                                Button("Folder Kosong") { propose { IosFolderOrganizerEngine.emptyFoldersPlan($0) } }.buttonStyle(.bordered)
                                Button("Rapihin Folder") { propose { IosFolderOrganizerEngine.organizePlan($0) } }.buttonStyle(.bordered)
                                Button("File Duplikat") { propose { IosFolderOrganizerEngine.duplicatesPlan($0) } }.buttonStyle(.bordered)
                            }
                        }
                        if !lastRollbacks.isEmpty {
                            Button("Undo Organisasi Terakhir (\(lastRollbacks.count))") {
                                runUndo()
                            }
                            .buttonStyle(.bordered)
                            .tint(colors.warning)
                            .disabled(isExecuting)
                        }
                    }

                    // 3. Natural Indonesian Conversation
                    NuvoraCard {
                        Text("Perintah AI (Bahasa Indonesia)").font(.subheadline.weight(.semibold)).foregroundColor(colors.primaryText)
                        TextField("Contoh: Cari folder kosong / Rapihin folder", text: $promptInput)
                            .textFieldStyle(.roundedBorder)
                        Button {
                            guard let scan = storageVM.scanSummary else {
                                agentReply = "Jalankan scan dulu di tab Storage."
                                return
                            }
                            let plan = IosFolderOrganizerEngine.buildPlan(for: promptInput, scan: scan)
                            pendingPlan = plan.actions.isEmpty ? nil : plan
                            agentReply = plan.summary
                        } label: {
                            Text("Buat Rencana Aksi").frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(colors.primaryAccent)
                        .foregroundColor(colors.onPrimary)
                        .disabled(promptInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)

                        if let reply = agentReply {
                            Text(reply).font(.caption).foregroundColor(colors.primaryText)
                        }
                    }

                    // 4. Pending Plan Review & Confirm
                    if let plan = pendingPlan {
                        NuvoraCard(highlighted: true) {
                            HStack {
                                Text(plan.title).font(.subheadline.weight(.semibold)).foregroundColor(colors.primaryAccent)
                                Spacer()
                                StatusPill(text: "\(plan.actions.count) action(s)", color: colors.warning)
                            }
                            Text("\(plan.totalAffectedFiles) item(s) • \(NuvoraFormatters.formatBytes(plan.totalBytes))")
                                .font(.caption)
                                .foregroundColor(colors.secondaryText)
                            ForEach(plan.actions.prefix(12)) { act in
                                Text("• [\(act.type.rawValue)] \(act.originalRelativePath)")
                                    .font(.caption2)
                                    .foregroundColor(act.riskLevel == .low ? colors.success : colors.warning)
                            }
                            if !plan.rejectedReasons.isEmpty {
                                Text("Rejected by validator: \(plan.rejectedReasons.count)")
                                    .font(.caption2)
                                    .foregroundColor(colors.danger)
                            }
                            HStack {
                                Button("Batal") { pendingPlan = nil }.buttonStyle(.bordered)
                                Button(isExecuting ? "Menjalankan..." : "Konfirmasi & Eksekusi", role: .destructive) {
                                    executePlan(plan)
                                }
                                .buttonStyle(.borderedProminent)
                                .tint(colors.danger)
                                .disabled(isExecuting)
                            }
                        }
                    }

                    // 5. Execution Report
                    if let report = lastReport {
                        NuvoraCard {
                            Text("Laporan: \(report.planTitle)").font(.subheadline.weight(.semibold)).foregroundColor(colors.success)
                            Text("Berhasil: \(report.succeededCount) • Gagal: \(report.failedCount) • Dibebaskan: \(NuvoraFormatters.formatBytes(report.freedBytes))")
                                .font(.caption)
                                .foregroundColor(colors.secondaryText)
                        }
                    }

                    // 6. Optional Groq Cloud Reasoning (Keychain-backed)
                    NuvoraCard {
                        DisclosureGroup("Groq AI Reasoning (Opsional)", isExpanded: $showGroqSettings) {
                            VStack(alignment: .leading, spacing: 8) {
                                Toggle("Enable Groq AI", isOn: $consent.isEnabled).tint(colors.primaryAccent)
                                SecureField(hasKey ? "Replace Groq API Key" : "Paste Groq API Key", text: $apiKeyInput)
                                    .textFieldStyle(.roundedBorder)
                                TextField("Model ID", text: $modelInput)
                                    .textFieldStyle(.roundedBorder)
                                HStack {
                                    Button("Save Key") {
                                        if aiService.saveKey(apiKeyInput) {
                                            apiKeyInput = ""
                                            hasKey = aiService.isKeyConfigured
                                        }
                                    }
                                    .buttonStyle(.borderedProminent)
                                    .tint(colors.primaryAccent)
                                    .foregroundColor(colors.onPrimary)
                                    .disabled(apiKeyInput.isEmpty)

                                    if hasKey {
                                        Button("Remove Key", role: .destructive) {
                                            aiService.removeKey()
                                            hasKey = aiService.isKeyConfigured
                                            analysisResult = nil
                                        }
                                        .buttonStyle(.bordered)
                                    }
                                }
                                Toggle("Consent to share sanitized metadata", isOn: $consent.allowMetadataSharing).font(.caption)
                                TextField("Optional question about scan results", text: $questionInput).textFieldStyle(.roundedBorder)
                                Button(isAnalyzing ? "Analyzing..." : "Propose Plan (Groq AI)") { runStructuredPlan() }
                                    .buttonStyle(.borderedProminent)
                                    .tint(colors.primaryAccent)
                                    .foregroundColor(colors.onPrimary)
                                    .disabled(isAnalyzing || !hasKey || !consent.isEnabled || !consent.allowMetadataSharing || storageVM.scanSummary == nil)
                                Button("Summary Only") { runAnalysis() }
                                    .buttonStyle(.bordered)
                                    .disabled(isAnalyzing || !hasKey || !consent.isEnabled || !consent.allowMetadataSharing || storageVM.scanSummary == nil)
                                if let err = errorMessage { Text(err).font(.caption).foregroundColor(colors.warning) }
                                if let res = analysisResult { Text(res.summary).font(.caption).foregroundColor(colors.primaryText) }
                            }
                            .padding(.top, 8)
                        }
                    }
                }
                .padding(16)
            }
            .background(colors.background)
            .navigationTitle("AI Agent")
            .onAppear { hasKey = aiService.isKeyConfigured }
        }
    }

    private func propose(_ builder: (StorageScanSummary) -> IosAgentActionPlan) {
        guard let scan = storageVM.scanSummary else {
            agentReply = "Jalankan scan dulu di tab Storage."
            return
        }
        let validated = IosAiActionValidator.validate(plan: builder(scan), against: scan)
        pendingPlan = validated.actions.isEmpty ? nil : validated
        agentReply = validated.summary
    }

    private func executePlan(_ plan: IosAgentActionPlan) {
        isExecuting = true
        Task {
            if let report = await storageVM.executeAgentPlan(plan) {
                self.lastReport = report
                if !report.rollbackRecords.isEmpty { self.lastRollbacks = report.rollbackRecords }
                self.agentReply = "Selesai: \(report.succeededCount) berhasil, \(report.failedCount) gagal."
                historyStore.add(HistoryRecord(eventType: .cleanup, summary: "AI Agent '\(report.planTitle)': \(report.succeededCount) ok, \(report.failedCount) failed", reclaimedBytes: report.freedBytes))
            }
            self.pendingPlan = nil
            self.isExecuting = false
        }
    }

    private func runUndo() {
        isExecuting = true
        Task {
            let res = await storageVM.undoRollback(lastRollbacks)
            self.agentReply = "Rollback selesai: \(res.restored) dikembalikan, \(res.failed) gagal."
            if res.failed == 0 { self.lastRollbacks = [] }
            self.isExecuting = false
        }
    }

    private func runStructuredPlan() {
        guard let scan = storageVM.scanSummary else { return }
        isAnalyzing = true
        errorMessage = nil
        Task {
            do {
                let instruction = questionInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                    ? "Propose safe cleanup and folder organization actions using only exact fileIds."
                    : questionInput
                let plan = try await aiService.proposeStructuredActionPlan(scan: scan, consent: consent, model: modelInput, instruction: instruction)
                self.pendingPlan = plan.actions.isEmpty ? nil : plan
                self.agentReply = plan.summary
                historyStore.add(HistoryRecord(eventType: .aiAnalysis, summary: "Groq proposed \(plan.actions.count) validated action(s)."))
            } catch {
                self.errorMessage = error.localizedDescription
            }
            self.isAnalyzing = false
        }
    }

    private func runAnalysis() {
        guard let scan = storageVM.scanSummary else { return }
        isAnalyzing = true
        errorMessage = nil
        Task {
            do {
                let res = try await aiService.analyze(scan: scan, consent: consent, model: modelInput, question: questionInput)
                self.analysisResult = res
                historyStore.add(HistoryRecord(eventType: .aiAnalysis, summary: "Analyzed \(scan.totalFilesInspected) items via \(res.modelUsed)."))
            } catch {
                self.errorMessage = error.localizedDescription
            }
            self.isAnalyzing = false
        }
    }
}
