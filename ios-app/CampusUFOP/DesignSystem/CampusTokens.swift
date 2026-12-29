import SwiftUI

// MARK: - Design System Tokens (SSOT: design-tokens/tokens.json)

public enum CampusSpacing {
    public static let xs: CGFloat = 4
    public static let sm: CGFloat = 8
    public static let md: CGFloat = 12
    public static let lg: CGFloat = 16
    public static let xl: CGFloat = 20
    public static let xxl: CGFloat = 24
    public static let section: CGFloat = 28
}

public enum CampusRadius {
    public static let chip: CGFloat = 999
    public static let iconTile: CGFloat = 12
    public static let input: CGFloat = 12
    public static let control: CGFloat = 12
    public static let card: CGFloat = 20
    public static let grouped: CGFloat = 20
    public static let sheet: CGFloat = 28
}

public enum CampusLimits {
    public static let maxSimultaneousBanners: Int = 1
    public static let maxVisibleToolbarActions: Int = 3
    public static let maxPillsPerScreen: Int = 3
    public static let minTouchTarget: CGFloat = 48
    public static let largeTouchTarget: CGFloat = 56
    public static let compactControlHeight: CGFloat = 36
    public static let maxPageHeaderTrailingActions: Int = 1
}

// MARK: - Semantic Typography Scale (Onest + Tabular Figures)

public enum CampusTypography {
    public static func displayLarge(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 34, weight: .heavy, boldBoost: boldBoost)
    }

    public static func headlineLarge(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 28, weight: .bold, boldBoost: boldBoost)
    }

    public static func headlineMedium(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 24, weight: .bold, boldBoost: boldBoost)
    }

    public static func headlineSmall(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 20, weight: .semibold, boldBoost: boldBoost)
    }

    public static func titleLarge(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 18, weight: .bold, boldBoost: boldBoost)
    }

    public static func titleMedium(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 16, weight: .semibold, boldBoost: boldBoost)
    }

    public static func titleSmall(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 14, weight: .medium, boldBoost: boldBoost)
    }

    public static func bodyLarge(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 15, weight: .regular, boldBoost: boldBoost)
    }

    public static func bodyMedium(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 14, weight: .regular, boldBoost: boldBoost)
    }

    public static func bodySmall(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 12, weight: .regular, boldBoost: boldBoost)
    }

    public static func labelLarge(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 14, weight: .semibold, boldBoost: boldBoost)
    }

    public static func labelMedium(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 12, weight: .semibold, boldBoost: boldBoost)
    }

    public static func labelSmall(boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: 11, weight: .bold, boldBoost: boldBoost)
    }

    public static func metricDisplay(boldBoost: Bool = false) -> Font {
        CampusTheme.tabularFont(size: 28, weight: .bold, boldBoost: boldBoost)
    }

    public static func metricCompact(boldBoost: Bool = false) -> Font {
        CampusTheme.tabularFont(size: 20, weight: .semibold, boldBoost: boldBoost)
    }

    public static func font(size: CGFloat, weight: Font.Weight = .regular, boldBoost: Bool = false) -> Font {
        CampusTheme.font(size: size, weight: weight, boldBoost: boldBoost)
    }

    public static func tabular(size: CGFloat, weight: Font.Weight = .semibold, boldBoost: Bool = false) -> Font {
        CampusTheme.tabularFont(size: size, weight: weight, boldBoost: boldBoost)
    }
}

// MARK: - Centralized SF Symbol Icon Font Helper

public extension CampusTheme {
    /// Centraliza o dimensionamento óptico de ícones SF Symbols para evitar `.font(.system(...))` nas Views de Features.
    static func iconFont(size: CGFloat, weight: Font.Weight = .regular, design: Font.Design = .default) -> Font {
        .system(size: size, weight: weight, design: design)
    }
}

// MARK: - Adaptive Semantic Status & Risk Colors

public enum CampusSemanticColors {
    public static func success(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0x81C784) : Color(hex: 0x2E7D32)
    }

    public static func successEmphasis(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0x34D399) : Color(hex: 0x166534)
    }

    public static func successStrong(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0x4ADE80) : Color(hex: 0x15803D)
    }

    public static func warning(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0xFFB74D) : Color(hex: 0xEF6C00)
    }

    public static func warningAmber(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0xFBBF24) : Color(hex: 0xB45309)
    }

    public static func warningVivid(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0xF59E0B) : Color(hex: 0xD97706)
    }

    public static func danger(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0xEF9A9A) : Color(hex: 0xC62828)
    }

    public static func destructive(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0xF87171) : Color(hex: 0xDC2626)
    }

    public static func critical(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0xF87171) : Color(hex: 0xEF4444)
    }

    public static func overdue(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0xFB7185) : Color(hex: 0xBE123C)
    }

    public static func locked(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0xFB7185) : Color(hex: 0xC2410C)
    }

    public static func info(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0x60A5FA) : Color(hex: 0x1D4ED8)
    }

    public static func neutral(for scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(hex: 0x94A3B8) : Color(hex: 0x475569)
    }

    public static func riskHigh(for scheme: ColorScheme) -> Color {
        danger(for: scheme)
    }

    public static func riskMedium(for scheme: ColorScheme) -> Color {
        warning(for: scheme)
    }

    public static func riskLow(for scheme: ColorScheme) -> Color {
        success(for: scheme)
    }
}

// MARK: - 2D Offline Map Cartography Palette Tokens

public struct CampusMapPaletteTokens: Sendable {
    public let background: Color
    public let campusGroundFill: Color
    public let campusGroundStroke: Color
    public let campusZoneFill: Color
    public let campusZoneStroke: Color
    public let greenAreaFill: Color
    public let parkingFill: Color
    public let sportsFill: Color
    public let walkwayStroke: Color
    public let busRouteStroke: Color
    public let busRouteHighlightStroke: Color
    public let buildingFill: Color
    public let buildingStroke: Color
    public let roomOccupiedFill: Color
    public let roomFreeFill: Color
    public let roomFreeHighlightFill: Color
    public let roomFreeHighlightStroke: Color
    public let roomNoDataFill: Color
    public let roomOutOfTermFill: Color
    public let selectedFill: Color
    public let roomStroke: Color
    public let selectedStroke: Color
    public let poiFill: Color
    public let poiBadgeBackground: Color
    public let poiBadgeBorder: Color
    public let poiIconTint: Color
    public let labelColor: Color
    public let secondaryLabelColor: Color

    public static func resolve(for scheme: ColorScheme, highContrast: Bool) -> CampusMapPaletteTokens {
        if scheme == .dark {
            return CampusMapPaletteTokens(
                background: highContrast ? Color(hex: 0x050607) : Color(hex: 0x0E1218),
                campusGroundFill: Color(hex: 0x151A22),
                campusGroundStroke: Color(hex: 0x2F3846),
                campusZoneFill: Color(hex: 0x1B2330),
                campusZoneStroke: Color(hex: 0x3E4C63),
                greenAreaFill: Color(hex: 0x163122),
                parkingFill: Color(hex: 0x242A35),
                sportsFill: Color(hex: 0x1A2E38),
                walkwayStroke: Color(hex: 0x3A4352),
                busRouteStroke: highContrast ? Color(hex: 0x38BDF8, alpha: 0.85) : Color(hex: 0x38BDF8, alpha: 0.50),
                busRouteHighlightStroke: highContrast ? Color(hex: 0x7DD3FC) : Color(hex: 0x38BDF8),
                buildingFill: highContrast ? Color(hex: 0x202630) : Color(hex: 0x252C37),
                buildingStroke: highContrast ? Color.white.opacity(0.85) : Color(hex: 0x526075),
                roomOccupiedFill: Color(hex: 0x7A2727, alpha: 0.72),
                roomFreeFill: Color(hex: 0x1F5C3A, alpha: 0.65),
                roomFreeHighlightFill: Color(hex: 0x16A34A, alpha: 0.80),
                roomFreeHighlightStroke: Color(hex: 0x4ADE80),
                roomNoDataFill: Color(hex: 0x353E4D, alpha: 0.75),
                roomOutOfTermFill: Color(hex: 0x2A303B, alpha: 0.72),
                selectedFill: Color(hex: 0x1E3A5F, alpha: 0.72),
                roomStroke: highContrast ? Color.white : Color(hex: 0x94A3B8),
                selectedStroke: Color(hex: 0x60A5FA),
                poiFill: Color(hex: 0xF59E0B),
                poiBadgeBackground: highContrast ? Color(hex: 0x0F172A) : Color(hex: 0x1E2633),
                poiBadgeBorder: highContrast ? .white : Color(hex: 0x64748B),
                poiIconTint: highContrast ? .white : Color(hex: 0xF1F5F9),
                labelColor: highContrast ? .white : Color(hex: 0xF1F5F9),
                secondaryLabelColor: highContrast ? Color(hex: 0xE2E8F0) : Color(hex: 0xCBD5E1)
            )
        }
        return CampusMapPaletteTokens(
            background: highContrast ? .white : Color(hex: 0xF5F3EE),
            campusGroundFill: Color(hex: 0xECEAE2),
            campusGroundStroke: Color(hex: 0xC8C3B8),
            campusZoneFill: Color(hex: 0xE4E8EE),
            campusZoneStroke: Color(hex: 0x9AA5B4),
            greenAreaFill: Color(hex: 0xD3E6CE),
            parkingFill: Color(hex: 0xDCDFE4),
            sportsFill: Color(hex: 0xCEE3EB),
            walkwayStroke: Color(hex: 0xB8B5AA),
            busRouteStroke: highContrast ? Color(hex: 0x0369A1, alpha: 0.85) : Color(hex: 0x0284C7, alpha: 0.52),
            busRouteHighlightStroke: highContrast ? Color(hex: 0x075985) : Color(hex: 0x0284C7),
            buildingFill: highContrast ? Color(hex: 0xEFEFEF) : Color(hex: 0xFFFFFF),
            buildingStroke: highContrast ? .black : Color(hex: 0x64748B),
            roomOccupiedFill: Color(hex: 0xFAD2CF),
            roomFreeFill: Color(hex: 0xCBEAD3),
            roomFreeHighlightFill: Color(hex: 0x86EFAC, alpha: 0.92),
            roomFreeHighlightStroke: Color(hex: 0x15803D),
            roomNoDataFill: Color(hex: 0xE2E8F0),
            roomOutOfTermFill: Color(hex: 0xECEFF3),
            selectedFill: Color(hex: 0xD6E4FF),
            roomStroke: highContrast ? .black : Color(hex: 0x475569),
            selectedStroke: Color(hex: 0x1D4ED8),
            poiFill: Color(hex: 0xD97706),
            poiBadgeBackground: .white,
            poiBadgeBorder: highContrast ? .black : Color(hex: 0x475569),
            poiIconTint: highContrast ? .black : Color(hex: 0x0F172A),
            labelColor: highContrast ? .black : Color(hex: 0x0F172A),
            secondaryLabelColor: highContrast ? Color(hex: 0x1F2937) : Color(hex: 0x475569)
        )
    }
}
