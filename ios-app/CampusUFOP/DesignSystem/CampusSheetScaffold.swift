import SwiftUI

// MARK: - Standardized Bottom Sheet Scaffold

public struct CampusSheetScaffold<BodyContent: View, FooterContent: View>: View {
    public let title: String
    public let subtitle: String?
    public let onClose: () -> Void
    public let bodyContent: BodyContent
    public let footerContent: FooterContent

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    public init(
        title: String,
        subtitle: String? = nil,
        onClose: @escaping () -> Void,
        @ViewBuilder body: () -> BodyContent,
        @ViewBuilder footer: () -> FooterContent
    ) {
        self.title = title
        self.subtitle = subtitle
        self.onClose = onClose
        self.bodyContent = body()
        self.footerContent = footer()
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
        VStack(spacing: 0) {
            headerView
            Divider()
                .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast))

            bodyContent
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)

            if FooterContent.self != EmptyView.self {
                Divider()
                    .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast))
                footerContent
                    .padding(.horizontal, CampusSpacing.lg)
                    .padding(.vertical, CampusSpacing.md)
            }
        }
        .background(CampusTheme.appBackground(for: colorScheme, highContrast: highContrast, accent: activeAccent))
        .clipShape(RoundedRectangle(cornerRadius: CampusRadius.sheet, style: .continuous))
        .presentationCornerRadius(CampusRadius.sheet)
    }

    private var headerView: some View {
        HStack(alignment: .center, spacing: CampusSpacing.md) {
            VStack(alignment: .leading, spacing: CampusSpacing.xs / 2) {
                Text(title)
                    .font(CampusTypography.titleLarge(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                    .accessibilityAddTraits(.isHeader)

                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            Button(action: onClose) {
                Text("Fechar")
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                    .foregroundStyle(activeAccent.highlight(for: colorScheme))
                    .padding(.horizontal, CampusSpacing.sm)
                    .minimumTouchTarget(minTouch)
            }
            .buttonStyle(.plain)
            .campusHoverLift()
            .accessibilityLabel("Fechar")
        }
        .padding(.horizontal, CampusSpacing.lg)
        .padding(.vertical, CampusSpacing.md)
    }
}

public extension CampusSheetScaffold where FooterContent == EmptyView {
    init(
        title: String,
        subtitle: String? = nil,
        onClose: @escaping () -> Void,
        @ViewBuilder body: () -> BodyContent
    ) {
        self.init(title: title, subtitle: subtitle, onClose: onClose, body: body) {
            EmptyView()
        }
    }
}
