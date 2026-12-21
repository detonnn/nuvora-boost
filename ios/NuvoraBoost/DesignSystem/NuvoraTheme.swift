import SwiftUI

enum NuvoraBrand {
    static let forestGreen = Color(hex: 0x003320)
    static let warmIvory = Color(hex: 0xFDF9E6)
    static let sage = Color(hex: 0xE8EBDD)
    static let limeAccent = Color(hex: 0xA1D94A)
}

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
    let limeAccent: Color = NuvoraBrand.limeAccent

    static let light = NuvoraPalette(
        isDark: false,
        background: NuvoraBrand.warmIvory,       // #FDF9E6
        surface: Color.white,
        elevatedSurface: Color(hex: 0xF3F5EC),
        primaryAccent: NuvoraBrand.forestGreen,  // #003320
        secondaryAccent: NuvoraBrand.limeAccent, // #A1D94A
        primaryContainer: NuvoraBrand.sage,      // #E8EBDD
        onPrimary: NuvoraBrand.warmIvory,
        primaryText: NuvoraBrand.forestGreen,
        secondaryText: Color(hex: 0x4A5D52),
        mutedText: Color(hex: 0x6E7F74),
        divider: Color(hex: 0xDCE2D3),
        trackBackground: NuvoraBrand.sage,
        success: Color(hex: 0x1F8A5B),
        warning: Color(hex: 0xD18F1B),
        danger: Color(hex: 0xC94A4A)
    )

    static let dark = NuvoraPalette(
        isDark: true,
        background: Color(hex: 0x071A12),        // Deep Forest Night
        surface: Color(hex: 0x0E291E),           // Rich Forest Card
        elevatedSurface: Color(hex: 0x143627),
        primaryAccent: NuvoraBrand.limeAccent,   // #A1D94A
        secondaryAccent: Color(hex: 0x84B838),
        primaryContainer: Color(hex: 0x193D2D),
        onPrimary: NuvoraBrand.forestGreen,
        primaryText: NuvoraBrand.warmIvory,
        secondaryText: Color(hex: 0xB6C6B9),
        mutedText: Color(hex: 0x859989),
        divider: Color(hex: 0x234736),
        trackBackground: Color(hex: 0x0A2017),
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
