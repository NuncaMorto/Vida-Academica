import SwiftUI

// MARK: - Editorial Page Header (Max 1 Trailing Action Slot)

public struct CampusPageHeader<TrailingAction: View>: View {
    public let title: String
    public let subtitle: String?
    public let trailingAction: TrailingAction

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    public init(
        title: String,
        subtitle: String? = nil,
        @ViewBuilder trailingAction: () -> TrailingAction
    ) {
        self.title = title
        self.subtitle = subtitle
        self.trailingAction = trailingAction()
    }

    private var accentColor: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    public var body: some View {
        HStack(alignment: .center, spacing: CampusSpacing.md) {
            VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                Text(title)
                    .font(CampusTypography.headlineLarge(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                    .accessibilityAddTraits(.isHeader)

                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            trailingAction
        }
    }
}

public extension CampusPageHeader where TrailingAction == EmptyView {
    init(title: String, subtitle: String? = nil) {
        self.init(title: title, subtitle: subtitle) {
            EmptyView()
        }
    }
}
