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

            bodyContent
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)

            if FooterContent.self != EmptyView.self {
                footerContent
                    .padding(.horizontal, CampusSpacing.xl)
                    .padding(.vertical, CampusSpacing.md)
            }
        }
        .background(CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast, accent: activeAccent))
        .clipShape(RoundedRectangle(cornerRadius: CampusRadius.sheet, style: .continuous))
        .presentationCornerRadius(CampusRadius.sheet)
    }

    private var headerView: some View {
        let closeVisualSize: CGFloat = (appearance?.accessibility.largeTouchTargets ?? false) ? 44 : 36
        return HStack(alignment: .center, spacing: CampusSpacing.md) {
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
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 14, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(width: closeVisualSize, height: closeVisualSize)
                    .background(
                        Circle()
                            .fill(activeAccent.surface2(for: colorScheme).opacity(0.78))
                    )
                    .overlay {
                        if highContrast {
                            Circle()
                                .strokeBorder(
                                    CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activeAccent),
                                    lineWidth: 1.5
                                )
                        }
                    }
                    .frame(minWidth: minTouch, minHeight: minTouch)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .campusHoverLift()
            .accessibilityLabel("Fechar")
        }
        .padding(.leading, CampusSpacing.xl)
        .padding(.trailing, CampusSpacing.lg)
        .padding(.top, CampusSpacing.md)
        .padding(.bottom, CampusSpacing.sm)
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
