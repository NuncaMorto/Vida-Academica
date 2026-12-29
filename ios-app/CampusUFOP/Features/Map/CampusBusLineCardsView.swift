import SwiftUI

// MARK: - Linhas de Ônibus, Selos e Estado Vazio (Rodada 3 · Opção A)

internal struct CampusBusLineCardView: View {
    let line: BusLine
    let isFavorite: Bool
    let selectedDayType: BusDayType
    let referenceDate: Date
    let onSelect: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    init(
        line: BusLine,
        isFavorite: Bool,
        selectedDayType: BusDayType = UfopBusScheduleCatalog.resolveDefaultDayType(),
        referenceDate: Date,
        onSelect: @escaping () -> Void
    ) {
        self.line = line
        self.isFavorite = isFavorite
        self.selectedDayType = selectedDayType
        self.referenceDate = referenceDate
        self.onSelect = onSelect
    }

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    private var primaryTextColor: Color {
        CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
    }

    private var secondaryTextColor: Color {
        CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
    }

    private var mutedTextColor: Color {
        CampusTheme.mutedText(for: colorScheme, highContrast: hc)
    }

    private func previewForSelectedDay() -> (directionLabel: String, lookup: NextBusLookup)? {
        let schedule = line.dayGroups.schedule(for: selectedDayType)
        guard schedule.available, !schedule.directions.isEmpty else {
            return nil
        }

        let nowMins = UfopBusScheduleCatalog.currentMinutesOfDay(date: referenceDate)
        var bestMatch: (directionLabel: String, lookup: NextBusLookup)?
        for direction in schedule.directions {
            guard let lookup = UfopBusScheduleCatalog.findNextDeparture(
                departures: direction.departures,
                nowMinutes: nowMins,
                offsetMinutes: 0
            ) else {
                continue
            }
            if let currentBest = bestMatch {
                if !lookup.isTomorrow && currentBest.lookup.isTomorrow {
                    bestMatch = (direction.label, lookup)
                } else if lookup.isTomorrow == currentBest.lookup.isTomorrow
                    && lookup.minutesUntil < currentBest.lookup.minutesUntil {
                    bestMatch = (direction.label, lookup)
                }
            } else {
                bestMatch = (direction.label, lookup)
            }
        }
        return bestMatch
    }

    private func subtitleText(for preview: (directionLabel: String, lookup: NextBusLookup)?) -> String {
        let prefix = line.campusHighlight ? "Campus" : line.operatorName
        guard let preview else {
            return "\(prefix) · sem atendimento"
        }
        if preview.lookup.isTomorrow {
            return "\(prefix) · amanhã às \(preview.lookup.adjustedTime)"
        }
        return "\(prefix) · sai às \(preview.lookup.adjustedTime)"
    }

    var body: some View {
        let preview = previewForSelectedDay()
        let countdownColor: Color = isFavorite ? activePalette.highlight(for: colorScheme) : primaryTextColor

        Button(action: onSelect) {
            HStack(alignment: .center, spacing: CampusSpacing.md) {
                Text(line.code)
                    .font(CampusTypography.tabular(size: 16, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(primaryTextColor)
                    .frame(minWidth: 52, alignment: .leading)
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)

                VStack(alignment: .leading, spacing: 2) {
                    Text(line.name)
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .foregroundStyle(primaryTextColor)
                        .lineLimit(1)

                    Text(subtitleText(for: preview))
                        .font(CampusTypography.tabular(size: 12, weight: .regular, boldBoost: boldBoost))
                        .foregroundStyle(secondaryTextColor)
                        .lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                countdownColumn(preview: preview, color: countdownColor)
            }
            .frame(minHeight: minTouch)
            .contentShape(Rectangle())
        }
        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
        .campusHoverLift()
        .accessibilityElement(children: .combine)
        .accessibilityLabel(rowAccessibilityLabel(preview: preview))
        .accessibilityHint("Toque para ver horários, paradas e estimativas")
    }

    @ViewBuilder
    private func countdownColumn(
        preview: (directionLabel: String, lookup: NextBusLookup)?,
        color: Color
    ) -> some View {
        if let preview {
            if preview.lookup.isTomorrow {
                Text("Amanhã")
                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                    .foregroundStyle(mutedTextColor)
                    .lineLimit(1)
            } else if preview.lookup.minutesUntil <= 0 {
                Text("Agora")
                    .font(CampusTypography.tabular(size: 15, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(color)
                    .lineLimit(1)
            } else if preview.lookup.minutesUntil < 60 {
                VStack(alignment: .trailing, spacing: 0) {
                    Text("\(preview.lookup.minutesUntil)")
                        .font(CampusTypography.tabular(size: 18, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(color)
                        .lineLimit(1)
                    Text("min")
                        .font(CampusTypography.font(size: 11, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(mutedTextColor)
                        .lineLimit(1)
                }
                .frame(minWidth: 38, alignment: .trailing)
            } else {
                let hours = preview.lookup.minutesUntil / 60
                let mins = preview.lookup.minutesUntil % 60
                let formatted = mins > 0 ? "\(hours)h \(mins)m" : "\(hours)h"
                VStack(alignment: .trailing, spacing: 0) {
                    Text(formatted)
                        .font(CampusTypography.tabular(size: 15, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(color)
                        .lineLimit(1)
                    Text("próximo")
                        .font(CampusTypography.font(size: 10.5, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(mutedTextColor)
                        .lineLimit(1)
                }
            }
        } else {
            Text("—")
                .font(CampusTypography.tabular(size: 15, weight: .semibold, boldBoost: boldBoost))
                .foregroundStyle(mutedTextColor)
        }
    }

    private func rowAccessibilityLabel(preview: (directionLabel: String, lookup: NextBusLookup)?) -> String {
        var parts = ["Linha \(line.code)", line.name]
        if isFavorite { parts.append("favorita") }
        if line.campusHighlight { parts.append("atende o campus") }
        if let preview {
            let countdown = UfopBusScheduleCatalog.formatCountdown(
                minutes: preview.lookup.minutesUntil,
                isTomorrow: preview.lookup.isTomorrow
            )
            parts.append("próxima saída às \(preview.lookup.adjustedTime), \(countdown)")
        } else {
            parts.append("sem atendimento neste dia")
        }
        return parts.joined(separator: ", ")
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

    var body: some View {
        HStack(spacing: 3) {
            Image(systemName: "building.columns")
                .font(CampusTheme.iconFont(size: 9.5, weight: .regular))
            Text("Campus")
                .font(CampusTypography.font(size: 10, weight: .semibold, boldBoost: boldBoost))
        }
        .foregroundStyle(activePalette.highlight(for: colorScheme))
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
