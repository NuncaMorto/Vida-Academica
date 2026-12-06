import SwiftUI

// MARK: - Filter Bar & Filter Chip Components

public struct CampusFilterBar<Content: View>: View {
    public let spacing: CGFloat
    public let content: Content

    public init(
        spacing: CGFloat = CampusSpacing.sm,
        @ViewBuilder content: () -> Content
    ) {
        self.spacing = spacing
        self.content = content()
    }

    public var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: spacing) {
                content
            }
            .padding(.vertical, CampusSpacing.xs)
        }
    }
}

public struct CampusFilterChip: View {
    public let title: String
    public let isSelected: Bool
    public let systemImage: String?
    public let accentColor: Color?
    public let action: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    public init(
        title: String,
        isSelected: Bool,
        systemImage: String? = nil,
        accentColor: Color? = nil,
        action: @escaping () -> Void
    ) {
        self.title = title
        self.isSelected = isSelected
        self.systemImage = systemImage
        self.accentColor = accentColor
        self.action = action
    }

    private var activeAccent: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    private var resolvedAccent: Color {
        accentColor ?? activeAccent.primary(for: colorScheme)
    }

    private var foregroundColor: Color {
        if isSelected {
            return activeAccent.onPrimary(for: colorScheme)
        }
        return CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent)
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: CampusSpacing.xs + 2) {
                if let systemImage, !systemImage.isEmpty {
                    Image(systemName: systemImage)
                        .font(CampusTheme.iconFont(size: 12, weight: isSelected ? .bold : .semibold))
                }
                Text(title)
                    .font(CampusTheme.font(size: 13, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                    .lineLimit(1)
            }
            .foregroundStyle(foregroundColor)
            .padding(.horizontal, CampusSpacing.md)
            .padding(.vertical, CampusSpacing.sm)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.chip, style: .continuous)
                    .fill(isSelected ? resolvedAccent : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: activeAccent))
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.chip, style: .continuous)
                    .strokeBorder(
                        isSelected
                            ? (highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : resolvedAccent.opacity(0.6))
                            : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                        lineWidth: highContrast ? 2 : 1
                    )
            )
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
        }
        .buttonStyle(.plain)
        .animation(CampusMotion.fast(reduceMotion), value: isSelected)
        .accessibilityLabel(title)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}
