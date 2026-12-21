import SwiftUI

struct RamView: View {
    @Environment(\.nuvoraPalette) private var colors
    @State private var snapshot: DeviceTelemetrySnapshot?
    private let telemetry = DeviceTelemetryService()

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    if let s = snapshot {
                        NuvoraCard(highlighted: true) {
                            Text("Physical Memory")
                                .font(.headline)
                                .foregroundColor(colors.primaryText)
                            Text(NuvoraFormatters.formatBytes(s.physicalMemoryBytes))
                                .font(.title.weight(.bold))
                                .foregroundColor(colors.primaryAccent)
                            if let avail = s.availableMemoryBytes {
                                Text("App-available headroom: \(NuvoraFormatters.formatBytes(avail))")
                                    .font(.caption)
                                    .foregroundColor(colors.secondaryText)
                            }
                            Text("iOS manages system memory automatically; Nuvora Boost never uses fake RAM boosters.")
                                .font(.caption2)
                                .foregroundColor(colors.mutedText)
                        }
                        .nuvoraEntrance(delay: 0.04)
                    }
                }
                .padding(16)
            }
            .background(colors.background)
            .navigationTitle("RAM")
            .onAppear { snapshot = telemetry.captureSnapshot() }
        }
    }
}
