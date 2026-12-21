import Foundation

enum NuvoraFormatters {
    private static let formatter: ByteCountFormatter = {
        let f = ByteCountFormatter()
        f.countStyle = .binary
        f.allowedUnits = [.useBytes, .useKB, .useMB, .useGB]
        return f
    }()

    static func formatBytes(_ bytes: Int64) -> String {
        formatter.string(fromByteCount: max(0, bytes))
    }

    static func formatPercent(_ value: Double) -> String {
        String(format: "%.0f%%", min(100, max(0, value)))
    }

    static func formatTimestamp(_ date: Date) -> String {
        let df = DateFormatter()
        df.dateStyle = .medium
        df.timeStyle = .short
        return df.string(from: date)
    }
}
