import SwiftUI

enum NuvoraThemeMode: String, CaseIterable, Identifiable {
    case system = "System"
    case light = "Light"
    case dark = "Dark"

    var id: String { rawValue }

    var colorScheme: ColorScheme? {
        switch self {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }
}

struct NuvoraPalette {
    let isDark: Bool
    let background: Color
    let surface: Color
    let elevatedSurface: Color
    let primaryAccent: Color
    let secondaryAccent: Color
    let primaryContainer: Color
    let onPrimary: Color
    let primaryText: Color
    let secondaryText: Color
    let mutedText: Color
    let divider: Color
    let trackBackground: Color
    let success: Color
    let warning: Color
    let danger: Color

    static let light = NuvoraPalette(
        isDark: false,
        background: Color(hex: 0xF5F6F3),
        surface: Color(hex: 0xFFFFFF),
        elevatedSurface: Color(hex: 0xFFFFFF),
        primaryAccent: Color(hex: 0x8BCF35),
        secondaryAccent: Color(hex: 0xA7DC55),
        primaryContainer: Color(hex: 0xEAF5D7),
        onPrimary: Color(hex: 0x17211B),
        primaryText: Color(hex: 0x17211B),
        secondaryText: Color(hex: 0x788078),
        mutedText: Color(hex: 0x8E968E),
        divider: Color(hex: 0xE8ECE5),
        trackBackground: Color(hex: 0xEBEEE8),
        success: Color(hex: 0x26A269),
        warning: Color(hex: 0xE5A72E),
        danger: Color(hex: 0xE35D5D)
    )

    static let dark = NuvoraPalette(
        isDark: true,
        background: Color(hex: 0x101410),
        surface: Color(hex: 0x1A211B),
        elevatedSurface: Color(hex: 0x222B23),
        primaryAccent: Color(hex: 0xA1D94A),
        secondaryAccent: Color(hex: 0x83BB36),
        primaryContainer: Color(hex: 0x26381D),
        onPrimary: Color(hex: 0x101410),
        primaryText: Color(hex: 0xF1F5EF),
        secondaryText: Color(hex: 0xA2ADA0),
        mutedText: Color(hex: 0x7E8A7D),
        divider: Color(hex: 0x303A30),
        trackBackground: Color(hex: 0x131814),
        success: Color(hex: 0x42C77A),
        warning: Color(hex: 0xF0B84C),
        danger: Color(hex: 0xF07878)
    )

    static func forScheme(_ scheme: ColorScheme) -> NuvoraPalette {
        scheme == .dark ? .dark : .light
    }
}

private struct NuvoraPaletteKey: EnvironmentKey {
    static let defaultValue: NuvoraPalette = .light
}

extension EnvironmentValues {
    var nuvoraPalette: NuvoraPalette {
        get { self[NuvoraPaletteKey.self] }
        set { self[NuvoraPaletteKey.self] = newValue }
    }
}

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }
}
