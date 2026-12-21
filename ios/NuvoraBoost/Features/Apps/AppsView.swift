import SwiftUI

struct AppsView: View {
    @Environment(\.nuvoraPalette) private var colors

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                NuvoraCard {
                    Text("Installed Apps & Caches")
                        .font(.headline)
                        .foregroundColor(colors.primaryText)
                    Text("iOS does not allow third-party apps to list installed apps, read other apps' storage sizes, or clear their caches. To inspect per-app storage on iPhone, open Settings → General → iPhone Storage.")
                        .font(.subheadline)
                        .foregroundColor(colors.secondaryText)
                    Button("Open iOS Settings") {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(colors.primaryAccent)
                    .foregroundColor(colors.onPrimary)
                }
                .nuvoraEntrance(delay: 0.04)
            }
            .padding(16)
        }
        .background(colors.background)
        .navigationTitle("Apps")
    }
}
