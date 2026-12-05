import SwiftUI

// MARK: - Calm Empty State Component

public struct CampusEmptyState: View {
    public let systemImage: String
    public let title: String
    public let description: String
    public let actionTitle: String?
    public let actionSystemImage: String?
    public let onAction: (() -> Void)?

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    public init(
        systemImage: String,
        title: String,
        description: String,
        actionTitle: String? = nil,
        actionSystemImage: String? = nil,
        onAction: (() -> Void)? = nil
    ) {
        self.systemImage = systemImage
        self.title = title
        self.description = description
        self.actionTitle = actionTitle
        self.actionSystemImage = actionSystemImage
        self.onAction = onAction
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

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    public var body: some View {
        VStack(spacing: CampusSpacing.md) {
            Image(systemName: systemImage)
                .font(CampusTheme.iconFont(size: 32, weight: .light))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                .accessibilityHidden(true)

            VStack(spacing: CampusSpacing.xs) {
                Text(title)
                    .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                    .multilineTextAlignment(.center)

                Text(description)
                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }

            if let actionTitle, !actionTitle.isEmpty, let onAction {
                LiquidGlassPrimaryButton(
                    tint: activeAccent.primary(for: colorScheme),
                    foreground: activeAccent.onPrimary(for: colorScheme),
                    minHeight: minTouch,
                    action: onAction
                ) {
                    HStack(spacing: CampusSpacing.sm) {
                        if let actionSystemImage, !actionSystemImage.isEmpty {
                            Image(systemName: actionSystemImage)
                                .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                        }
                        Text(actionTitle)
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                    }
                    .padding(.horizontal, CampusSpacing.lg)
                }
                .padding(.top, CampusSpacing.xs)
            }
        }
        .padding(CampusSpacing.xxl)
        .frame(maxWidth: .infinity)
    }
}
