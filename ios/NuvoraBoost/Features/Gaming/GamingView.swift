import SwiftUI

struct GamingView: View {
    @Environment(\.nuvoraPalette) private var colors
    @State private var snapshot: DeviceTelemetrySnapshot?
    private let telemetry = DeviceTelemetryService()

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                if let s = snapshot {
                    NuvoraCard(highlighted: true) {
                        Text("Gaming Readiness Check")
                            .font(.headline)
                            .foregroundColor(colors.primaryText)
                        HStack {
                            MetricStatColumn(label: "Thermal", value: s.thermalStateLabel)
                            Spacer()
                            MetricStatColumn(label: "Low Power", value: s.isLowPowerMode ? "On" : "Off")
                            Spacer()
                            MetricStatColumn(label: "Battery", value: s.batteryLevelPercent.map(NuvoraFormatters.formatPercent) ?? "N/A")
                        }
                        Text("Tip: Turn off Low Power Mode and enable a Gaming Focus profile in iOS Control Center for steady frame pacing.")
                            .font(.caption)
                            .foregroundColor(colors.secondaryText)
                    }
                    .nuvoraEntrance(delay: 0.04)
                }
            }
            .padding(16)
        }
        .background(colors.background)
        .navigationTitle("Gaming")
        .onAppear { snapshot = telemetry.captureSnapshot() }
    }
}
