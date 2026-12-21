import SwiftUI

struct HistoryView: View {
    @Environment(\.nuvoraPalette) private var colors
    @EnvironmentObject private var historyStore: HistoryStore

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                if historyStore.records.isEmpty {
                    NuvoraCard {
                        Text("No history records yet.")
                            .font(.subheadline)
                            .foregroundColor(colors.secondaryText)
                    }
                    .nuvoraEntrance(delay: 0.04)
                } else {
                    ForEach(historyStore.records) { rec in
                        NuvoraCard {
                            HStack {
                                StatusPill(text: rec.eventType.rawValue, color: colors.primaryAccent)
                                Spacer()
                                Text(NuvoraFormatters.formatTimestamp(rec.timestamp))
                                    .font(.caption2)
                                    .foregroundColor(colors.mutedText)
                            }
                            Text(rec.summary)
                                .font(.subheadline)
                                .foregroundColor(colors.primaryText)
                        }
                    }
                }
            }
            .padding(16)
        }
        .background(colors.background)
        .navigationTitle("History")
        .toolbar {
            if !historyStore.records.isEmpty {
                Button("Clear") { historyStore.clear() }
            }
        }
    }
}
