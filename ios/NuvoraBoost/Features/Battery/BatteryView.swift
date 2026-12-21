import SwiftUI

struct BatteryView: View {
    @Environment(\.nuvoraPalette) private var colors
    @State private var snapshot: DeviceTelemetrySnapshot?
    private let telemetry = DeviceTelemetryService()

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    if let s = snapshot {
                        NuvoraCard(highlighted: true) {
                            HStack {
                                Text("Battery & Thermal")
                                    .font(.headline)
                                    .foregroundColor(colors.primaryText)
                                Spacer()
                                StatusPill(text: s.batteryStateLabel, color: colors.success)
                            }
                            Text(s.batteryLevelPercent.map(NuvoraFormatters.formatPercent) ?? "Unavailable")
                                .font(.largeTitle.weight(.bold))
                                .foregroundColor(colors.primaryAccent)
                            HStack {
                                MetricStatColumn(label: "Thermal State", value: s.thermalStateLabel)
                                Spacer()
                                MetricStatColumn(label: "Low Power", value: s.isLowPowerMode ? "On" : "Off")
                            }
                            Text("Exact battery temperature (°C) and cycle count are not exposed by public iOS APIs.")
                                .font(.caption2)
                                .foregroundColor(colors.mutedText)
                        }
                        .nuvoraEntrance(delay: 0.04)
                    }
                }
                .padding(16)
            }
            .background(colors.background)
            .navigationTitle("Battery")
            .onAppear { snapshot = telemetry.captureSnapshot() }
        }
    }
}
