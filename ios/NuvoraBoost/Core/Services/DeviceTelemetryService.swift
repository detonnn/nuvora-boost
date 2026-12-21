import Foundation
import UIKit
import os

@MainActor
final class DeviceTelemetryService {
    func captureSnapshot() -> DeviceTelemetrySnapshot {
        UIDevice.current.isBatteryMonitoringEnabled = true
        let device = UIDevice.current
        let process = ProcessInfo.processInfo

        let batteryPct: Double? = device.batteryLevel >= 0 ? Double(device.batteryLevel * 100) : nil
        let batteryState: String
        switch device.batteryState {
        case .charging: batteryState = "Charging"
        case .full: batteryState = "Full"
        case .unplugged: batteryState = "Discharging"
        default: batteryState = "Unknown"
        }

        let thermalLabel: String
        switch process.thermalState {
        case .nominal: thermalLabel = "Nominal"
        case .fair: thermalLabel = "Fair"
        case .serious: thermalLabel = "Serious"
        case .critical: thermalLabel = "Critical"
        @unknown default: thermalLabel = "Unknown"
        }

        let storage = readStorageCapacity()
        let physicalMemory = Int64(process.physicalMemory)
        let procAvailable = Int64(os_proc_available_memory())

        return DeviceTelemetrySnapshot(
            deviceName: device.model,
            systemVersion: "iOS \(device.systemVersion)",
            physicalMemoryBytes: physicalMemory,
            availableMemoryBytes: procAvailable > 0 ? procAvailable : nil,
            totalStorageBytes: storage.total,
            availableStorageBytes: storage.available,
            batteryLevelPercent: batteryPct,
            batteryStateLabel: batteryState,
            isLowPowerMode: process.isLowPowerModeEnabled,
            thermalStateLabel: thermalLabel,
            capturedAt: Date()
        )
    }

    private func readStorageCapacity() -> (total: Int64, available: Int64) {
        let homeURL = URL(fileURLWithPath: NSHomeDirectory())
        do {
            let values = try homeURL.resourceValues(forKeys: [
                .volumeTotalCapacityKey,
                .volumeAvailableCapacityForImportantUsageKey,
                .volumeAvailableCapacityKey
            ])
            let total = Int64(values.volumeTotalCapacity ?? 0)
            let availImportant = values.volumeAvailableCapacityForImportantUsage ?? 0
            let availBasic = Int64(values.volumeAvailableCapacity ?? 0)
            return (total, availImportant > 0 ? availImportant : availBasic)
        } catch {
            return (0, 0)
        }
    }
}
