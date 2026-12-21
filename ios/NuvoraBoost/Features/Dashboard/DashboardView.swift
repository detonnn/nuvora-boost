import SwiftUI

struct DashboardView: View {
    @Environment(\.nuvoraPalette) private var colors
    @ObservedObject var storageVM: StorageViewModel
    @State private var snapshot: DeviceTelemetrySnapshot?
    private let telemetry = DeviceTelemetryService()

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    if let s = snapshot {
                        NuvoraCard(highlighted: true) {
                            HStack {
                                VStack(alignment: .leading) {
                                    Text(s.deviceName)
                                        .font(.headline)
                                        .foregroundColor(colors.primaryText)
                                    Text(s.systemVersion)
                                        .font(.caption)
                                        .foregroundColor(colors.secondaryText)
                                }
                                Spacer()
                                StatusPill(text: s.thermalStateLabel, color: s.thermalStateLabel == "Nominal" ? colors.success : colors.warning)
                            }
                            MetricProgressBar(percent: s.storageUsagePercent, color: s.storageUsagePercent >= 88 ? colors.danger : colors.success)
                            HStack {
                                MetricStatColumn(label: "Total", value: NuvoraFormatters.formatBytes(s.totalStorageBytes))
                                Spacer()
                                MetricStatColumn(label: "Used", value: NuvoraFormatters.formatBytes(s.usedStorageBytes))
                                Spacer()
                                MetricStatColumn(label: "Free", value: NuvoraFormatters.formatBytes(s.availableStorageBytes))
                            }
                        }
                        .nuvoraEntrance(delay: 0.04)

                        HStack(spacing: 12) {
                            NuvoraCard {
                                Text("Memory")
                                    .font(.caption)
                                    .foregroundColor(colors.secondaryText)
                                Text(NuvoraFormatters.formatBytes(s.physicalMemoryBytes))
                                    .font(.subheadline.weight(.bold))
                                    .foregroundColor(colors.primaryText)
                            }
                            NuvoraCard {
                                Text("Battery")
                                    .font(.caption)
                                    .foregroundColor(colors.secondaryText)
                                Text(s.batteryLevelPercent.map(NuvoraFormatters.formatPercent) ?? "N/A")
                                    .font(.subheadline.weight(.bold))
                                    .foregroundColor(colors.primaryText)
                            }
                        }
                    }

                    // Quick Links to Secondary Screens
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                        NavigationLink(destination: AnalyzerView()) {
                            QuickNavCard(title: "Analyzer", icon: "waveform.path.ecg")
                        }
                        NavigationLink(destination: GamingView()) {
                            QuickNavCard(title: "Gaming", icon: "gamecontroller")
                        }
                        NavigationLink(destination: AppsView()) {
                            QuickNavCard(title: "Apps", icon: "square.stack.3d.up")
                        }
                        NavigationLink(destination: HistoryView()) {
                            QuickNavCard(title: "History", icon: "clock.arrow.circlepath")
                        }
                        NavigationLink(destination: SettingsView()) {
                            QuickNavCard(title: "Settings", icon: "gearshape")
                        }
                    }
                }
                .padding(16)
            }
            .background(colors.background)
            .navigationTitle("Nuvora Boost")
            .onAppear { snapshot = telemetry.captureSnapshot() }
        }
    }
}

private struct QuickNavCard: View {
    @Environment(\.nuvoraPalette) private var colors
    let title: String
    let icon: String

    var body: some View {
        NuvoraCard {
            HStack {
                Image(systemName: icon)
                    .foregroundColor(colors.primaryAccent)
                Text(title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundColor(colors.primaryText)
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.caption)
                    .foregroundColor(colors.mutedText)
            }
        }
    }
}
