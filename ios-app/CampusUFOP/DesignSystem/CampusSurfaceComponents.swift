import SwiftUI

// MARK: - Surface Cards, Grouped Lists & Tabular Metric Tiles

public struct CampusSurfaceCard<Content: View>: View {
    public let cornerRadius: CGFloat
    public let tint: Color?
    public let interactive: Bool
    public let floating: Bool
    public let useSurface2: Bool
    public let padding: CGFloat
    public let content: Content

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    public init(
        cornerRadius: CGFloat = CampusRadius.card,
        tint: Color? = nil,
        interactive: Bool = false,
        floating: Bool = false,
        useSurface2: Bool = false,
        padding: CGFloat = CampusSpacing.lg,
        @ViewBuilder content: () -> Content
    ) {
        self.cornerRadius = cornerRadius
        self.tint = tint
        self.interactive = interactive
        self.floating = floating
        self.useSurface2 = useSurface2
        self.padding = padding
        self.content = content()
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    public var body: some View {
        content
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .liquidGlassCard(
                cornerRadius: cornerRadius,
                tint: tint,
                interactive: interactive,
                highContrast: highContrast,
                floating: floating,
                useSurface2: useSurface2
            )
    }
}

public struct CampusGroupedList<Content: View>: View {
    public let spacing: CGFloat
    public let cornerRadius: CGFloat
    public let padding: CGFloat
    public let content: Content

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    public init(
        spacing: CGFloat = CampusSpacing.md,
        cornerRadius: CGFloat = CampusRadius.grouped,
        padding: CGFloat = CampusSpacing.lg,
        @ViewBuilder content: () -> Content
    ) {
        self.spacing = spacing
        self.cornerRadius = cornerRadius
        self.padding = padding
        self.content = content()
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: spacing) {
            content
        }
        .padding(padding)
        .frame(maxWidth: .infinity, alignment: .leading)
        .liquidGlassCard(
            cornerRadius: cornerRadius,
            interactive: false,
            highContrast: highContrast
        )
    }
}

public struct CampusMetricTile: View {
    public let value: String
    public let label: String
    public let caption: String?
    public let accent: Color?
    public let systemImage: String?

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    public init(
        value: String,
        label: String,
        caption: String? = nil,
        accent: Color? = nil,
        systemImage: String? = nil
    ) {
        self.value = value
        self.label = label
        self.caption = caption
        self.accent = accent
        self.systemImage = systemImage
    }

    private var activeAccent: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    public var body: some View {
        let resolvedAccent = accent ?? activeAccent.highlight(for: colorScheme)

        VStack(alignment: .leading, spacing: CampusSpacing.xs) {
            HStack(spacing: CampusSpacing.xs + 2) {
                if let systemImage, !systemImage.isEmpty {
                    Image(systemName: systemImage)
                        .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                        .foregroundStyle(resolvedAccent)
                        .accessibilityHidden(true)
                }
                Text(value)
                    .font(CampusTypography.metricCompact(boldBoost: boldBoost))
                    .foregroundStyle(resolvedAccent)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }

            Text(label)
                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                .lineLimit(2)

            if let caption, !caption.isEmpty {
                Text(caption)
                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(2)
            }
        }
        .padding(CampusSpacing.md)
        .frame(maxWidth: .infinity, alignment: .leading)
        .liquidGlassCard(
            cornerRadius: CampusRadius.card,
            tint: accent,
            interactive: false,
            highContrast: highContrast
        )
        .accessibilityElement(children: .combine)
    }
}
