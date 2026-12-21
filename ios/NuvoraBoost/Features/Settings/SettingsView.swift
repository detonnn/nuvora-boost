import SwiftUI

struct SettingsView: View {
    @Environment(\.nuvoraPalette) private var colors
    @AppStorage("nuvora_theme_mode") private var themeModeRaw: String = NuvoraThemeMode.system.rawValue

    var body: some View {
        Form {
            Section("Appearance") {
                Picker("Theme", selection: $themeModeRaw) {
                    ForEach(NuvoraThemeMode.allCases) { mode in
                        Text(mode.rawValue).tag(mode.rawValue)
                    }
                }
                .pickerStyle(.segmented)
            }
            Section("About") {
                HStack {
                    Text("Bundle ID")
                    Spacer()
                    Text("com.nuvora.boost.ios").foregroundColor(.secondary)
                }
                HStack {
                    Text("Version")
                    Spacer()
                    Text("1.0.2 (3)").foregroundColor(.secondary)
                }
            }
        }
        .scrollContentBackground(.hidden)
        .background(colors.background)
        .navigationTitle("Settings")
    }
}
