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

/// Botão circular tonal suave de ação rápida no cabeçalho (Rodada 3 · Opção A):
/// círculo `40pt` visual (`surface2`) com ícone `primary`/`highlight` em traço fino estilo Lucide
/// e área tátil garantida `>= 48pt` (`56pt` quando `largeTouchTargets == true`).
public struct CampusHeaderIconAction: View {
    public let systemImage: String
    public let accessibilityLabelText: String
    public let action: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    public init(
        systemImage: String,
        accessibilityLabel: String,
        action: @escaping () -> Void
    ) {
        self.systemImage = systemImage
        self.accessibilityLabelText = accessibilityLabel
        self.action = action
    }

    private var activeAccent: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var largeTouchTargets: Bool {
        appearance?.accessibility.largeTouchTargets ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    public var body: some View {
        let visualSize: CGFloat = largeTouchTargets ? 48 : 40
        Button(action: action) {
            Image(systemName: systemImage)
                .font(CampusTheme.iconFont(size: 17, weight: .medium))
                .foregroundStyle(activeAccent.highlight(for: colorScheme))
                .frame(width: visualSize, height: visualSize)
                .background(
                    Circle()
                        .fill(activeAccent.surface2(for: colorScheme))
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
        .accessibilityLabel(accessibilityLabelText)
    }
}
