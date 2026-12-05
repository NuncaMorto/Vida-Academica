import SwiftUI

// MARK: - Grade Completa de Horários, Legenda e Avisos da Linha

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

    private var onPrimaryColor: Color {
        activePalette.onPrimary(for: colorScheme)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.md + 2) {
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
        let rows = stride(from: 0, to: direction.departures.count, by: 4).map { startIndex in
            Array(direction.departures[startIndex..<min(startIndex + 4, direction.departures.count)])
        }

        return VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            HStack {
                Text("Todos os horários (\(direction.departures.count))")
                    .font(CampusTheme.tabularFont(size: 14, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                Spacer()
                if offsetMinutes > 0 {
                    Text("+\(offsetMinutes) min")
                        .font(CampusTheme.tabularFont(size: 11.5, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.accessibleTextColor(accentColor, scheme: colorScheme, accent: activePalette))
                }
            }

            LazyVStack(spacing: CampusSpacing.sm) {
                ForEach(Array(rows.enumerated()), id: \.offset) { _, rowItems in
                    HStack(spacing: CampusSpacing.sm) {
                        ForEach(rowItems) { dep in
                            departureGridCell(
                                departure: dep,
                                nowMinutes: nowMins,
                                isNext: nextLookup?.isTomorrow == false && nextLookup?.departure.id == dep.id
                            )
                        }
                        if rowItems.count < 4 {
                            ForEach(0..<(4 - rowItems.count), id: \.self) { _ in
                                Color.clear
                                    .frame(maxWidth: .infinity, minHeight: 46)
                            }
                        }
                    }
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

        let cellBackground: Color = {
            if isNext { return accentColor }
            if isPast { return CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: activePalette).opacity(0.65) }
            return CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: activePalette)
        }()

        let textColor: Color = {
            if isNext { return onPrimaryColor }
            if isPast { return CampusTheme.mutedText(for: colorScheme, highContrast: hc) }
            return CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
        }()

        return VStack(spacing: 2) {
            Text(displayTime)
                .font(CampusTheme.tabularFont(size: 13.5, weight: isNext ? .bold : .semibold, boldBoost: boldBoost))
                .foregroundStyle(textColor)
                .lineLimit(1)
                .minimumScaleFactor(0.85)

            if hasAnnotation {
                Text(departure.inTransit ? "Trânsito" : "Obs.")
                    .font(CampusTheme.font(size: 9.5, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(isNext ? onPrimaryColor.opacity(0.92) : accentColor)
                    .lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, minHeight: 46)
        .padding(.horizontal, CampusSpacing.xs)
        .padding(.vertical, 6)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.control - 4, style: .continuous)
                .fill(cellBackground)
        )
        .overlay {
            if hc || isNext {
                RoundedRectangle(cornerRadius: CampusRadius.control - 4, style: .continuous)
                    .strokeBorder(
                        isNext ? accentColor : CampusTheme.cardBorder(for: colorScheme, highContrast: hc),
                        lineWidth: isNext ? 1.5 : 1
                    )
            }
        }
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
                cornerRadius: CampusRadius.control + 2,
                tint: accentColor,
                interactive: false,
                padding: CampusSpacing.md + 2
            ) {
                VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                    Text("Legenda e observações")
                        .font(CampusTheme.font(size: 13.5, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))

                    if hasInTransit {
                        HStack(alignment: .top, spacing: CampusSpacing.xs + 2) {
                            Text("Trânsito:")
                                .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                                .foregroundStyle(accentColor)
                            Text("Horário em que o ônibus já iniciou a viagem e passa em trânsito pela região.")
                                .font(CampusTheme.font(size: 12, weight: .medium, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }

                    ForEach(notedGroups, id: \.note) { group in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(group.note)
                                .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                            Text("Horários: \(group.times.joined(separator: ", "))")
                                .font(CampusTheme.tabularFont(size: 11.5, weight: .medium, boldBoost: boldBoost))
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

    private var accentColor: Color {
        activePalette.primary(for: colorScheme)
    }

    var body: some View {
        CampusSurfaceCard(
            cornerRadius: CampusRadius.control + 2,
            tint: accentColor,
            interactive: false,
            padding: CampusSpacing.md + 2
        ) {
            VStack(alignment: .leading, spacing: CampusSpacing.xs + 2) {
                Text("Avisos da linha")
                    .font(CampusTheme.font(size: 13.5, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))

                ForEach(notices, id: \.self) { notice in
                    HStack(alignment: .top, spacing: CampusSpacing.xs + 2) {
                        Image(systemName: "info.circle.fill")
                            .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                            .foregroundStyle(accentColor)
                            .padding(.top, 2)
                        Text(notice)
                            .font(CampusTheme.font(size: 12.5, weight: .medium, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
        }
    }
}
