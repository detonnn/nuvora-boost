import SwiftUI

struct NuvoraCard<Content: View>: View {
    @Environment(\.nuvoraPalette) private var colors
    let highlighted: Bool
    let content: () -> Content

    init(highlighted: Bool = false, @ViewBuilder content: @escaping () -> Content) {
        self.highlighted = highlighted
        self.content = content
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .background(
            highlighted
                ? (colors.isDark ? colors.elevatedSurface : colors.primaryContainer.opacity(0.6))
                : colors.surface
        )
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 24, style: .continuous)
                .stroke(
                    highlighted ? colors.primaryAccent.opacity(colors.isDark ? 0.55 : 0.28) : colors.divider.opacity(colors.isDark ? 0.55 : 0.7),
                    lineWidth: highlighted ? 1.5 : 1
                )
        )
        .shadow(color: colors.isDark ? .clear : NuvoraBrand.forestGreen.opacity(0.05), radius: 4, x: 0, y: 2)
    }
}

/// Interactive press-scale feedback for clickable cards, honoring accessibilityReduceMotion.
struct NuvoraCardButtonStyle: ButtonStyle {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.985 : 1.0)
            .animation(reduceMotion ? nil : .easeInOut(duration: 0.12), value: configuration.isPressed)
    }
}

/// Animated circular health score gauge matching Android's HealthScoreGauge.
struct HealthScoreGaugeView: View {
    @Environment(\.nuvoraPalette) private var colors
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let score: Int
    let label: String
    var size: CGFloat = 124

    @State private var animatedFraction: CGFloat = 0

    private var clamped: Int { min(100, max(0, score)) }
    private var gaugeColor: Color {
        switch clamped {
        case 80...: return colors.isDark ? colors.limeAccent : colors.success
        case 55...: return colors.secondaryAccent
        case 40...: return colors.warning
        default: return colors.danger
        }
    }

    var body: some View {
        ZStack {
            Circle()
                .trim(from: 0, to: 0.75)
                .stroke(colors.trackBackground, style: StrokeStyle(lineWidth: 11, lineCap: .round))
                .rotationEffect(.degrees(135))
            Circle()
                .trim(from: 0, to: 0.75 * animatedFraction)
                .stroke(gaugeColor, style: StrokeStyle(lineWidth: 11, lineCap: .round))
                .rotationEffect(.degrees(135))
            VStack(spacing: 2) {
                if #available(iOS 17.0, *) {
                    Text("\(Int((animatedFraction * 100).rounded()))")
                        .font(.title.weight(.bold))
                        .foregroundColor(colors.primaryText)
                        .contentTransition(.numericText())
                } else {
                    Text("\(Int((animatedFraction * 100).rounded()))")
                        .font(.title.weight(.bold))
                        .foregroundColor(colors.primaryText)
                }
                Text(label)
                    .font(.caption2.weight(.semibold))
                    .foregroundColor(!colors.isDark && gaugeColor == colors.limeAccent ? colors.primaryText : gaugeColor)
            }
        }
        .frame(width: size, height: size)
        .onAppear {
            if reduceMotion {
                animatedFraction = CGFloat(clamped) / 100.0
            } else {
                withAnimation(.easeInOut(duration: 0.65)) {
                    animatedFraction = CGFloat(clamped) / 100.0
                }
            }
        }
        .onChange(of: score) { newVal in
            let next = CGFloat(min(100, max(0, newVal))) / 100.0
            if reduceMotion {
                animatedFraction = next
            } else {
                withAnimation(.easeInOut(duration: 0.5)) {
                    animatedFraction = next
                }
            }
        }
    }
}

/// Subtle fade + slide-up entrance modifier for staggered sections, honoring accessibilityReduceMotion.
struct NuvoraSectionEntrance: ViewModifier {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let delay: Double
    @State private var appeared = false

    func body(content: Content) -> some View {
        content
            .opacity(reduceMotion || appeared ? 1 : 0)
            .offset(y: reduceMotion || appeared ? 0 : 12)
            .onAppear {
                if reduceMotion {
                    appeared = true
                } else {
                    withAnimation(.easeOut(duration: 0.28).delay(delay)) {
                        appeared = true
                    }
                }
            }
    }
}

extension View {
    func nuvoraEntrance(delay: Double = 0) -> some View {
        modifier(NuvoraSectionEntrance(delay: delay))
    }
}

struct StatusPill: View {
    @Environment(\.nuvoraPalette) private var colors
    let text: String
    let color: Color

    var body: some View {
        Text(text)
            .font(.caption2.weight(.semibold))
            .foregroundColor(!colors.isDark && color == colors.limeAccent ? colors.primaryText : color)
            .padding(.horizontal, 10)
            .padding(.vertical, 4)
            .background(color.opacity(colors.isDark ? 0.18 : 0.14))
            .clipShape(Capsule())
    }
}

struct MetricProgressBar: View {
    @Environment(\.nuvoraPalette) private var colors
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let percent: Double
    let color: Color

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule()
                    .fill(colors.trackBackground)
                    .frame(height: 9)
                Capsule()
                    .fill(color)
                    .frame(width: max(0, min(1, percent / 100.0)) * geo.size.width, height: 9)
                    .animation(reduceMotion ? nil : .easeInOut(duration: 0.45), value: percent)
            }
        }
        .frame(height: 9)
    }
}

struct MetricStatColumn: View {
    @Environment(\.nuvoraPalette) private var colors
    let label: String
    let value: String

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(.caption2)
                .foregroundColor(colors.secondaryText)
            Text(value)
                .font(.subheadline.weight(.semibold))
                .foregroundColor(colors.primaryText)
        }
    }
}
