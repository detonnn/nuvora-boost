import SwiftUI

@main
struct NuvoraBoostApp: App {
    @AppStorage("nuvora_theme_mode") private var themeModeRaw: String = NuvoraThemeMode.system.rawValue
    @StateObject private var historyStore = HistoryStore()
    @State private var showSplash = true
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var systemColorScheme

    private var selectedTheme: NuvoraThemeMode {
        NuvoraThemeMode(rawValue: themeModeRaw) ?? .system
    }

    private var effectivePalette: NuvoraPalette {
        switch selectedTheme {
        case .light: return .light
        case .dark: return .dark
        case .system: return .forScheme(systemColorScheme)
        }
    }

    var body: some Scene {
        WindowGroup {
            Group {
                if showSplash {
                    NuvoraSplashView {
                        if reduceMotion {
                            showSplash = false
                        } else {
                            withAnimation(.easeInOut(duration: 0.24)) {
                                showSplash = false
                            }
                        }
                    }
                } else {
                    RootTabView()
                        .environmentObject(historyStore)
                }
            }
            .environment(\.nuvoraPalette, effectivePalette)
            .preferredColorScheme(selectedTheme.colorScheme)
        }
    }
}
