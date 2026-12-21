import SwiftUI

struct AnalyzerView: View {
    @Environment(\.nuvoraPalette) private var colors
    @State private var snapshot: DeviceTelemetrySnapshot?
    private let telemetry = DeviceTelemetryService()

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                if let s = snapshot {
                    let score = computeHealthScore(for: s)
                    NuvoraCard(highlighted: true) {
                        HStack {
                            Spacer()
                            HealthScoreGaugeView(
                                score: score,
                                label: score >= 75 ? "Healthy" : "Review"
                            )
                            Spacer()
                        }
                        Text("Derived honestly from iOS storage headroom, thermal state, and Low Power Mode.")
                            .font(.caption2)
                            .foregroundColor(colors.mutedText)
                    }
                    .nuvoraEntrance(delay: 0.04)
                }
            }
            .padding(16)
        }
        .background(colors.background)
        .navigationTitle("Analyzer")
        .onAppear { snapshot = telemetry.captureSnapshot() }
    }

    private func computeHealthScore(for s: DeviceTelemetrySnapshot) -> Int {
        var score = 100
        if s.storageUsagePercent >= 90 { score -= 25 }
        else if s.storageUsagePercent >= 80 { score -= 12 }
        if s.thermalStateLabel == "Serious" { score -= 20 }
        else if s.thermalStateLabel == "Critical" { score -= 35 }
        else if s.thermalStateLabel == "Fair" { score -= 8 }
        if s.isLowPowerMode { score -= 5 }
        return max(10, min(100, score))
    }
}
