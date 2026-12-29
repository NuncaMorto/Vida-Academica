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
    public let showDividers: Bool
    public let useSurface2: Bool
    public let content: Content

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    /// Container agrupado (Rodada 3 · Opção A): raio `20pt`, superfície limpa (`surface1`)
    /// e zero linhas divisórias por padrão (`showDividers = false`), separando itens por respiro vertical.
    public init(
        spacing: CGFloat = CampusSpacing.md,
        cornerRadius: CGFloat = CampusRadius.grouped,
        padding: CGFloat = CampusSpacing.lg,
        showDividers: Bool = false,
        useSurface2: Bool = false,
        @ViewBuilder content: () -> Content
    ) {
        self.spacing = spacing
        self.cornerRadius = cornerRadius
        self.padding = padding
        self.showDividers = showDividers
        self.useSurface2 = useSurface2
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
            highContrast: highContrast,
            useSurface2: useSurface2
        )
    }
}

/// Ícone editorial solto (Rodada 3 · Opção A — traço fino estilo Lucide, sem quadradinho colorido)
/// para linhas agrupadas, configurações, curso e ações secundárias.
public struct CampusLeadingIcon: View {
    public let systemImage: String
    public let size: CGFloat
    public let tint: Color?

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    public init(
        systemImage: String,
        size: CGFloat = 19,
        tint: Color? = nil
    ) {
        self.systemImage = systemImage
        self.size = size
        self.tint = tint
    }

    private var activeAccent: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    public var body: some View {
        let resolvedTint = tint ?? activeAccent.highlight(for: colorScheme)
        Image(systemName: systemImage)
            .font(CampusTheme.iconFont(size: size, weight: .regular))
            .foregroundStyle(resolvedTint)
            .frame(width: 28, height: 28)
            .accessibilityHidden(true)
    }
}

public struct CampusMetricTile: View {
    public let value: String
    public let label: String
    public let caption: String?
    public let accent: Color?
    public let systemImage: String?
    public let onClick: (() -> Void)?

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    public init(
        value: String,
        label: String,
        caption: String? = nil,
        accent: Color? = nil,
        systemImage: String? = nil,
        onClick: (() -> Void)? = nil
    ) {
        self.value = value
        self.label = label
        self.caption = caption
        self.accent = accent
        self.systemImage = systemImage
        self.onClick = onClick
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
        let cardContent = VStack(alignment: .leading, spacing: CampusSpacing.xs) {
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

                if onClick != nil {
                    Spacer(minLength: CampusSpacing.xs)
                    Image(systemName: "chevron.right")
                        .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .accessibilityHidden(true)
                }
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
            interactive: onClick != nil,
            highContrast: highContrast
        )

        if let onClick {
            Button(action: onClick) {
                cardContent
            }
            .buttonStyle(.plain)
            .campusHoverLift()
            .accessibilityElement(children: .combine)
        } else {
            cardContent
                .accessibilityElement(children: .combine)
        }
    }
}

private struct CampusAccordionPressedKey: EnvironmentKey {
    static let defaultValue: Bool = false
}

public extension EnvironmentValues {
    var campusAccordionPressed: Bool {
        get { self[CampusAccordionPressedKey.self] }
        set { self[CampusAccordionPressedKey.self] = newValue }
    }
}

/// ButtonStyle que mantém a linha inteira (>= 48pt) clicável sem piscar o texto,
/// propagando `isPressed` exclusivamente para `CampusAccordionChevronCapsule`.
public struct ChevronCapsuleAccordionButtonStyle: ButtonStyle {
    public init() {}

    public func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .contentShape(Rectangle())
            .environment(\.campusAccordionPressed, configuration.isPressed)
    }
}

/// Cápsula circular de largura fixa (`32pt`) para a seta de acordeões e dropdowns.
/// Ilumina apenas a cápsula da seta no toque e no estado expandido, sem deslocamento lateral.
public struct CampusAccordionChevronCapsule: View {
    public let isExpanded: Bool
    public let reduceMotion: Bool

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion
    @Environment(\.campusAccordionPressed) private var isPressed

    public init(isExpanded: Bool, reduceMotion: Bool = false) {
        self.isExpanded = isExpanded
        self.reduceMotion = reduceMotion
    }

    private var activeAccent: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var effectiveReduceMotion: Bool {
        reduceMotion || (appearance?.accessibility.reduceMotion ?? false) || systemReduceMotion
    }

    public var body: some View {
        let primary = activeAccent.primary(for: colorScheme)
        let expandedOrPressed = isExpanded || isPressed
        let capsuleBg: Color = {
            if isExpanded {
                return activeAccent.surface2(for: colorScheme)
            }
            if isPressed {
                return activeAccent.surface2(for: colorScheme).opacity(0.85)
            }
            return .clear
        }()
        let iconColor: Color = expandedOrPressed
            ? CampusTheme.accessibleTextColor(primary, scheme: colorScheme, accent: activeAccent)
            : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast)

        Image(systemName: "chevron.down")
            .font(CampusTheme.iconFont(size: 12, weight: .bold))
            .foregroundStyle(iconColor)
            .rotationEffect(.degrees(isExpanded ? 180 : 0))
            .frame(width: 32, height: 32)
            .background(
                Circle()
                    .fill(capsuleBg)
            )
            .overlay {
                if highContrast && expandedOrPressed {
                    Circle()
                        .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                }
            }
            .scaleEffect(isPressed && !effectiveReduceMotion ? 0.92 : 1.0)
            .animation(effectiveReduceMotion ? nil : .easeOut(duration: 0.16), value: isExpanded)
            .animation(effectiveReduceMotion ? nil : .easeOut(duration: 0.12), value: isPressed)
            .accessibilityHidden(true)
    }
}
