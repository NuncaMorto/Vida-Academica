import SwiftUI

// MARK: - Banner Priority & Single-Banner Queue Contract

public enum CampusBannerPriority: Int, Comparable, CaseIterable, Sendable {
    case info = 0
    case warning = 1
    case error = 2

    public static func < (lhs: CampusBannerPriority, rhs: CampusBannerPriority) -> Bool {
        lhs.rawValue < rhs.rawValue
    }
}

public struct CampusBannerItem: Identifiable, Equatable, Sendable {
    public let id: String
    public let priority: CampusBannerPriority
    public let title: String
    public let message: String?
    public let systemImage: String?
    public let actionTitle: String?
    public let dismissible: Bool

    public init(
        id: String,
        priority: CampusBannerPriority,
        title: String,
        message: String? = nil,
        systemImage: String? = nil,
        actionTitle: String? = nil,
        dismissible: Bool = true
    ) {
        self.id = id
        self.priority = priority
        self.title = title
        self.message = message
        self.systemImage = systemImage
        self.actionTitle = actionTitle
        self.dismissible = dismissible
    }
}

public enum CampusBannerQueue {
    /// Seleciona no máximo 1 banner simultâneo (`CampusLimits.maxSimultaneousBanners`),
    /// priorizando `error > warning > info` com desempate determinístico pela ordem de entrada.
    public static func selectActive(from items: [CampusBannerItem]) -> CampusBannerItem? {
        guard CampusLimits.maxSimultaneousBanners > 0 else { return nil }
        var best: CampusBannerItem? = nil
        for item in items {
            if let current = best {
                if item.priority > current.priority {
                    best = item
                }
            } else {
                best = item
            }
        }
        return best
    }
}

public struct CampusBannerHost: View {
    public let items: [CampusBannerItem]
    public let onAction: ((CampusBannerItem) -> Void)?
    public let onDismiss: ((CampusBannerItem) -> Void)?

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    public init(
        items: [CampusBannerItem],
        onAction: ((CampusBannerItem) -> Void)? = nil,
        onDismiss: ((CampusBannerItem) -> Void)? = nil
    ) {
        self.items = items
        self.onAction = onAction
        self.onDismiss = onDismiss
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

    public var body: some View {
        let active = CampusBannerQueue.selectActive(from: items)
        Group {
            if let active {
                bannerView(for: active)
                    .transition(CampusMotion.expandFadeTransition(reduceMotion))
            }
        }
        .animation(CampusMotion.standard(reduceMotion), value: active?.id)
    }

    @ViewBuilder
    private func bannerView(for item: CampusBannerItem) -> some View {
        let tone = bannerColor(for: item.priority)
        let iconName = item.systemImage ?? defaultIcon(for: item.priority)

        HStack(alignment: .center, spacing: CampusSpacing.md) {
            Image(systemName: iconName)
                .font(CampusTheme.iconFont(size: 18, weight: .medium))
                .foregroundStyle(tone)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: CampusSpacing.xs / 2) {
                Text(item.title)
                    .font(CampusTheme.font(size: 13, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                    .fixedSize(horizontal: false, vertical: true)

                if let message = item.message, !message.isEmpty {
                    Text(message)
                        .font(CampusTheme.font(size: 12, weight: .regular, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            if let actionTitle = item.actionTitle, !actionTitle.isEmpty, let onAction {
                Button {
                    onAction(item)
                } label: {
                    Text(actionTitle)
                        .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(tone)
                        .padding(.horizontal, CampusSpacing.sm)
                        .minimumTouchTarget(minTouch)
                }
                .buttonStyle(.plain)
                .campusHoverLift()
            }

            if item.dismissible, let onDismiss {
                Button {
                    onDismiss(item)
                } label: {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 13, weight: .medium))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        .frame(minWidth: minTouch, minHeight: minTouch)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .campusHoverLift()
                .accessibilityLabel("Fechar aviso")
            }
        }
        .padding(.horizontal, CampusSpacing.lg)
        .padding(.vertical, CampusSpacing.md)
        .background(
            ZStack {
                RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                    .fill(CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                    .fill(tone.opacity(colorScheme == .dark ? 0.15 : 0.08))
            }
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .strokeBorder(
                    highContrast
                        ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activeAccent)
                        : tone.opacity(colorScheme == .dark ? 0.30 : 0.24),
                    lineWidth: highContrast ? 2 : 1
                )
        )
        .accessibilityElement(children: .contain)
    }

    private func bannerColor(for priority: CampusBannerPriority) -> Color {
        switch priority {
        case .error:
            return CampusSemanticColors.danger(for: colorScheme)
        case .warning:
            return CampusSemanticColors.warning(for: colorScheme)
        case .info:
            return CampusSemanticColors.info(for: colorScheme)
        }
    }

    private func defaultIcon(for priority: CampusBannerPriority) -> String {
        switch priority {
        case .error:
            return "exclamationmark.octagon.fill"
        case .warning:
            return "exclamationmark.triangle.fill"
        case .info:
            return "info.circle.fill"
        }
    }
}
