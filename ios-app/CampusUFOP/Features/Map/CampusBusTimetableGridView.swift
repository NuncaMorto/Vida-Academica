import SwiftUI

// MARK: - Grade Completa de Horários (`LazyVGrid` 4 colunas), Legenda e Avisos (Rodada 3 · Opção A)

internal struct CampusBusTimetableGridView: View {
    let line: BusLine
    let direction: BusDirectionSchedule
    let offsetMinutes: Int
    let referenceDate: Date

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

    private var highlightColor: Color {
        activePalette.highlight(for: colorScheme)
    }

    private var onPrimaryColor: Color {
        activePalette.onPrimary(for: colorScheme)
    }

    private var gridColumns: [GridItem] {
        Array(repeating: GridItem(.flexible(), spacing: CampusSpacing.sm), count: 4)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.lg) {
            departuresGridSection
            legendAndNotesSection
        }
    }

    private var departuresGridSection: some View {
        let nowMins = UfopBusScheduleCatalog.currentMinutesOfDay(date: referenceDate)
        let nextLookup = UfopBusScheduleCatalog.findNextDeparture(
            departures: direction.departures,
            nowMinutes: nowMins,
            offsetMinutes: offsetMinutes
        )
        let sectionTitle = offsetMinutes > 0
            ? "Horários estimados (\(direction.departures.count))"
            : "Partidas do terminal (\(direction.departures.count))"

        return VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            HStack {
                Text(sectionTitle)
                    .font(CampusTypography.tabular(size: 14, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    .accessibilityAddTraits(.isHeader)
                Spacer()
                if offsetMinutes > 0 {
                    Text("+\(offsetMinutes) min")
                        .font(CampusTypography.tabular(size: 12, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(highlightColor)
                }
            }

            LazyVGrid(columns: gridColumns, spacing: CampusSpacing.sm) {
                ForEach(direction.departures) { dep in
                    departureGridCell(
                        departure: dep,
                        nowMinutes: nowMins,
                        isNext: nextLookup?.isTomorrow == false && nextLookup?.departure.id == dep.id
                    )
                }
            }
        }
    }

    private func departureGridCell(
        departure: BusDeparture,
        nowMinutes: Int,
        isNext: Bool
    ) -> some View {
        let adjusted = UfopBusScheduleCatalog.applyStopOffset(
            timeHHMM: departure.time,
            offsetMinutes: offsetMinutes
        )
        let displayTime = offsetMinutes > 0 ? "~\(adjusted)" : adjusted
        let hasAnnotation = departure.inTransit || !(departure.note ?? "").isEmpty
        let rawAdjusted = (UfopBusScheduleCatalog.parseMinutes(from: departure.time) ?? 0) + offsetMinutes
        let isPast = !isNext && rawAdjusted < nowMinutes

        let surface1 = CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: activePalette)
        let surface2 = hc
            ? CampusTheme.secondarySurface(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface2(for: colorScheme)
        let subtleBorder = CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activePalette)

        let cellBackground: Color = {
            if isNext { return accentColor }
            if hasAnnotation { return surface2 }
            if isPast { return surface1.opacity(0.60) }
            return surface1
        }()

        let textColor: Color = {
            if isNext { return onPrimaryColor }
            if isPast { return CampusTheme.mutedText(for: colorScheme, highContrast: hc) }
            return CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
        }()

        let borderColor: Color = {
            if isNext { return accentColor }
            if hasAnnotation { return hc ? subtleBorder : accentColor.opacity(0.32) }
            return subtleBorder
        }()

        return VStack(spacing: 2) {
            Text(hasAnnotation ? "\(displayTime)*" : displayTime)
                .font(CampusTypography.tabular(size: 13.5, weight: isNext ? .bold : .semibold, boldBoost: boldBoost))
                .foregroundStyle(textColor)
                .lineLimit(1)
                .minimumScaleFactor(0.85)

            if hasAnnotation {
                Text(departure.inTransit ? "Trânsito" : "Obs.")
                    .font(CampusTypography.font(size: 9.5, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(isNext ? onPrimaryColor.opacity(0.92) : highlightColor)
                    .lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, minHeight: 46)
        .padding(.horizontal, CampusSpacing.xs)
        .padding(.vertical, 6)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                .fill(cellBackground)
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                .strokeBorder(borderColor, lineWidth: (hc || isNext) ? 1.5 : 1)
        )
        .accessibilityElement(children: .combine)
        .accessibilityLabel(departureAccessibilityLabel(displayTime: displayTime, departure: departure, isNext: isNext))
    }

    private func departureAccessibilityLabel(
        displayTime: String,
        departure: BusDeparture,
        isNext: Bool
    ) -> String {
        var parts = [displayTime]
        if isNext { parts.append("próximo horário") }
        if departure.inTransit { parts.append("em trânsito") }
        if let note = departure.note, !note.isEmpty { parts.append(note) }
        return parts.joined(separator: ", ")
    }

    @ViewBuilder
    private var legendAndNotesSection: some View {
        let hasInTransit = direction.departures.contains { $0.inTransit }
        let notedGroups = groupedDepartureNotes(for: direction.departures, offsetMinutes: offsetMinutes)

        if !line.notices.isEmpty {
            CampusBusLineNoticesCard(notices: line.notices)
        }

        if hasInTransit || !notedGroups.isEmpty {
            CampusSurfaceCard(
                cornerRadius: CampusRadius.card,
                interactive: false,
                padding: CampusSpacing.lg
            ) {
                VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                    Text("Legenda e observações")
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                        .accessibilityAddTraits(.isHeader)

                    if hasInTransit {
                        HStack(alignment: .top, spacing: CampusSpacing.xs + 2) {
                            Text("Trânsito:")
                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                .foregroundStyle(highlightColor)
                            Text("Horário em que o ônibus já iniciou a viagem e passa em trânsito pela região.")
                                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }

                    ForEach(notedGroups, id: \.note) { group in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(group.note)
                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                            Text("Horários: \(group.times.joined(separator: ", "))")
                                .font(CampusTypography.tabular(size: 11.5, weight: .medium, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }
                }
            }
        }
    }

    private func groupedDepartureNotes(
        for departures: [BusDeparture],
        offsetMinutes: Int
    ) -> [(note: String, times: [String])] {
        var order: [String] = []
        var byNote: [String: [String]] = [:]
        for dep in departures {
            guard let rawNote = dep.note?.trimmingCharacters(in: .whitespacesAndNewlines),
                  !rawNote.isEmpty else {
                continue
            }
            let adjusted = UfopBusScheduleCatalog.applyStopOffset(
                timeHHMM: dep.time,
                offsetMinutes: offsetMinutes
            )
            let formatted = offsetMinutes > 0 ? "~\(adjusted)" : adjusted
            if byNote[rawNote] == nil {
                order.append(rawNote)
                byNote[rawNote] = []
            }
            byNote[rawNote]?.append(formatted)
        }
        return order.compactMap { note in
            guard let times = byNote[note] else { return nil }
            return (note: note, times: times)
        }
    }
}

internal struct CampusBusLineNoticesCard: View {
    let notices: [String]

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

    private var highlightColor: Color {
        activePalette.highlight(for: colorScheme)
    }

    var body: some View {
        CampusSurfaceCard(
            cornerRadius: CampusRadius.card,
            interactive: false,
            padding: CampusSpacing.lg
        ) {
            VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                Text("Avisos da linha")
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    .accessibilityAddTraits(.isHeader)

                ForEach(notices, id: \.self) { notice in
                    HStack(alignment: .top, spacing: CampusSpacing.sm) {
                        Image(systemName: "info.circle")
                            .font(CampusTheme.iconFont(size: 14, weight: .regular))
                            .foregroundStyle(highlightColor)
                            .padding(.top, 1)
                            .accessibilityHidden(true)
                        Text(notice)
                            .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
        }
    }
}
