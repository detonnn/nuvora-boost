import SwiftUI

struct RootTabView: View {
    @Environment(\.nuvoraPalette) private var colors
    @StateObject private var storageVM = StorageViewModel()

    var body: some View {
        TabView {
            DashboardView(storageVM: storageVM)
                .tabItem {
                    Label("Home", systemImage: "square.grid.2x2")
                }

            RamView()
                .tabItem {
                    Label("RAM", systemImage: "memorychip")
                }

            StorageView(viewModel: storageVM)
                .tabItem {
                    Label("Storage", systemImage: "internaldrive")
                }

            BatteryView()
                .tabItem {
                    Label("Battery", systemImage: "battery.75")
                }

            AiAssistantView(storageVM: storageVM)
                .tabItem {
                    Label("AI Agent", systemImage: "sparkles")
                }
        }
        .tint(colors.primaryAccent)
    }
}
