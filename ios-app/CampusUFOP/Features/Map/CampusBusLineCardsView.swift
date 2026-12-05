import SwiftUI

// MARK: - Cartões, Selos e Estado Vazio da Lista de Linhas de Ônibus

internal struct CampusBusLineCardView: View {
    let line: BusLine
    let isFavorite: Bool
    let referenceDate: Date
    let onSelect: () -> Void
    let onToggleFavorite: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    private var accentColor: Color {
        activePalette.primary(for: colorScheme)
    }

    private var onPrimaryColor: Color {
        activePalette.onPrimary(for: colorScheme)
    }

    var body: some View {
        let preview = UfopBusScheduleCatalog.previewNextDeparture(for: line, date: referenceDate)

        HStack(alignment: .center, spacing: CampusSpacing.md - 2) {
            Button(action: onSelect) {
                HStack(alignment: .center, spacing: CampusSpacing.md) {
                    Text(line.code)
                        .font(CampusTheme.tabularFont(size: 16, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(onPrimaryColor)
                        .frame(width: 44, height: 44)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control - 3, style: .continuous)
                                .fill(accentColor)
                        )

                    VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                        HStack(spacing: CampusSpacing.xs + 2) {
                            Text(line.name)
                                .font(CampusTheme.font(size: 15, weight: .bold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)

                            if line.campusHighlight {
                                CampusBusCampusBadge()
                            }
                        }

                        Text(line.operatorName)
                            .font(CampusTheme.font(size: 11.5, weight: .medium, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                        if let preview {
                            let countdown = UfopBusScheduleCatalog.formatCountdown(
                                minutes: preview.lookup.minutesUntil,
                                isTomorrow: preview.lookup.isTomorrow
                            )
                            HStack(spacing: CampusSpacing.xs + 1) {
                                Image(systemName: "clock.fill")
                                    .font(CampusTheme.iconFont(size: 10.5, weight: .semibold))
                                    .foregroundStyle(accentColor)
                                Text("Próximo: \(preview.lookup.adjustedTime) (\(countdown)) · \(preview.directionLabel)")
                                    .font(CampusTheme.tabularFont(size: 11.5, weight: .semibold, boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                                    .lineLimit(1)
                            }
                        } else {
                            Text("Sem atendimento hoje")
                                .font(CampusTheme.font(size: 11.5, weight: .semibold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                        }
                    }

                    Spacer(minLength: CampusSpacing.xs)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .frame(minHeight: minTouch)
            .accessibilityLabel("Linha \(line.code) \(line.name)")
            .accessibilityHint("Toque para ver horários, paradas e estimativas")

            Button(action: onToggleFavorite) {
                Image(systemName: isFavorite ? "star.fill" : "star")
                    .font(CampusTheme.iconFont(size: 17, weight: .semibold))
                    .foregroundStyle(
                        isFavorite
                            ? CampusSemanticColors.warningAmber(for: colorScheme)
                            : CampusTheme.mutedText(for: colorScheme, highContrast: hc)
                    )
                    .frame(width: 40, height: 40)
                    .minimumTouchTarget(minTouch)
            }
            .buttonStyle(.plain)
            .campusHoverLift()
            .accessibilityLabel(isFavorite ? "Remover linha \(line.code) dos favoritos" : "Favoritar linha \(line.code)")
        }
        .padding(.horizontal, CampusSpacing.md + 2)
        .padding(.vertical, CampusSpacing.md)
        .liquidGlassCard(cornerRadius: CampusRadius.card - 4, tint: accentColor, interactive: true, highContrast: hc)
    }
}

internal struct CampusBusCampusBadge: View {
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var accentColor: Color {
        activePalette.primary(for: colorScheme)
    }

    var body: some View {
        HStack(spacing: 3) {
            Image(systemName: "building.columns.fill")
                .font(CampusTheme.iconFont(size: 9.5, weight: .bold))
            Text("Campus")
                .font(CampusTheme.font(size: 10, weight: .bold, boldBoost: boldBoost))
        }
        .foregroundStyle(CampusTheme.accessibleTextColor(accentColor, scheme: colorScheme, accent: activePalette))
        .padding(.horizontal, 7)
        .padding(.vertical, 3)
        .background(
            Capsule(style: .continuous)
                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: activePalette))
        )
    }
}

internal struct CampusBusEmptyStateCard: View {
    let icon: String
    let title: String
    let description: String
    let showClearFilter: Bool
    let onClearFilters: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var accentColor: Color {
        (appearance?.accentColor ?? .red).primary(for: colorScheme)
    }

    var body: some View {
        CampusSurfaceCard(
            cornerRadius: CampusRadius.card,
            tint: accentColor,
            interactive: false,
            padding: 0
        ) {
            CampusEmptyState(
                systemImage: icon,
                title: title,
                description: description,
                actionTitle: showClearFilter ? "Limpar filtros" : nil,
                onAction: showClearFilter ? onClearFilters : nil
            )
        }
    }
}
