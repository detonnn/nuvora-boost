import SwiftUI

/// Branded in-app introduction matching the official Nuvora Forest Green (#003320) & Warm Ivory (#FDF9E6) logo.
/// Respects system Reduce Motion preferences and avoids delaying access to the dashboard.
struct NuvoraSplashView: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let onFinished: () -> Void

    @State private var scale: CGFloat = 0.86
    @State private var opacity: Double = 0.0

    var body: some View {
        ZStack {
            NuvoraBrand.forestGreen
                .ignoresSafeArea()
            VStack(spacing: 16) {
                Image("NuvoraLogo")
                    .resizable()
                    .scaledToFit()
                    .frame(width: 96, height: 96)
                    .clipShape(RoundedRectangle(cornerRadius: 28, style: .continuous))
                Text("Nuvora Boost")
                    .font(.largeTitle.weight(.bold))
                    .foregroundColor(NuvoraBrand.warmIvory)
                Text("Device Health • Safe Cleanup • AI Agent")
                    .font(.caption)
                    .foregroundColor(NuvoraBrand.sage.opacity(0.82))
            }
            .scaleEffect(reduceMotion ? 1.0 : scale)
            .opacity(reduceMotion ? 1.0 : opacity)
        }
        .task {
            if !reduceMotion {
                withAnimation(.easeOut(duration: 0.28)) {
                    opacity = 1.0
                    scale = 1.0
                }
                try? await Task.sleep(nanoseconds: 420_000_000)
            } else {
                try? await Task.sleep(nanoseconds: 120_000_000)
            }
            onFinished()
        }
    }
}
