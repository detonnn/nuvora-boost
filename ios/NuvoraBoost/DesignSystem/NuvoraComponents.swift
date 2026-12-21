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
        .background(highlighted && colors.isDark ? colors.elevatedSurface : colors.surface)
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(
                    highlighted ? colors.primaryAccent.opacity(colors.isDark ? 0.55 : 0.65) : (colors.isDark ? colors.divider.opacity(0.55) : .clear),
                    lineWidth: highlighted ? 1.5 : 1
                )
        )
        .shadow(color: colors.isDark ? .clear : Color.black.opacity(0.04), radius: 3, x: 0, y: 1)
    }
}

struct StatusPill: View {
    let text: String
    let color: Color

    var body: some View {
        Text(text)
            .font(.caption2.weight(.semibold))
            .foregroundColor(color)
            .padding(.horizontal, 8)
            .padding(.vertical, 4)
            .background(color.opacity(0.14))
            .clipShape(Capsule())
    }
}

struct MetricProgressBar: View {
    @Environment(\.nuvoraPalette) private var colors
    let percent: Double
    let color: Color

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule()
                    .fill(colors.trackBackground)
                    .frame(height: 8)
                Capsule()
                    .fill(color)
                    .frame(width: max(0, min(1, percent / 100.0)) * geo.size.width, height: 8)
            }
        }
        .frame(height: 8)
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
