import SwiftUI

// MARK: - Detalhe da Linha, Seletor de Sentido/Ponto e Próxima Saída

internal struct CampusBusStopDetailView: View {
    let line: BusLine
    @Binding var selectedDayType: BusDayType
    @Binding var selectedDirectionIndex: Int
    @Binding var selectedStopIndex: Int
    let referenceDate: Date
    let isFavorite: Bool
    let onBack: () -> Void
    let onToggleFavorite: () -> Void
    let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.openURL) private var openURL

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
        let daySchedule = line.dayGroups.schedule(for: selectedDayType)
        let safeDirIdx = daySchedule.directions.indices.contains(selectedDirectionIndex) ? selectedDirectionIndex : 0
        let activeDirection = daySchedule.directions.isEmpty ? nil : daySchedule.directions[safeDirIdx]
        let stops = activeDirection?.stops ?? []
        let safeStopIdx = stops.indices.contains(selectedStopIndex) ? selectedStopIndex : 0
        let activeStop = stops.isEmpty ? nil : stops[safeStopIdx]
        let activeOffset = activeStop?.offsetMinutes ?? 0

        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            detailTopBar

            ScrollView(.vertical, showsIndicators: true) {
                VStack(alignment: .leading, spacing: CampusSpacing.md + 2) {
                    detailLineHeader

                    daySelectorRow

                    if !daySchedule.available || activeDirection == nil {
                        dayUnavailableCard(
                            notice: daySchedule.unavailableNotice ?? "Não há funcionamento programado neste dia."
                        )
                    } else if let direction = activeDirection {
                        directionSelectorCard(directions: daySchedule.directions, activeIndex: safeDirIdx)

                        if !direction.stops.isEmpty {
                            stopSelectorSection(stops: direction.stops, activeIndex: safeStopIdx)
                        }

                        nextDepartureCard(
                            direction: direction,
                            activeStopName: activeStop?.name ?? direction.origin,
                            offsetMinutes: activeOffset
                        )

                        if activeOffset > 0, let stop = activeStop {
                            estimateTransparencyBanner(stop: stop)
                        }

                        CampusBusTimetableGridView(
                            line: line,
                            direction: direction,
                            offsetMinutes: activeOffset,
                            referenceDate: referenceDate
                        )
                    }

                    if !line.notices.isEmpty && (!daySchedule.available || activeDirection == nil) {
                        CampusBusLineNoticesCard(notices: line.notices)
                    }
                }
                .padding(.bottom, CampusSpacing.xxl)
            }
        }
        .padding(.horizontal, CampusSpacing.lg)
        .padding(.top, CampusSpacing.lg)
    }

    private var detailTopBar: some View {
        HStack(spacing: CampusSpacing.sm) {
            Button(action: onBack) {
                HStack(spacing: 5) {
                    Image(systemName: "chevron.left")
                        .font(CampusTheme.iconFont(size: 13, weight: .bold))
                    Text("Linhas")
                        .font(CampusTheme.font(size: 13, weight: .bold, boldBoost: boldBoost))
                }
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                .padding(.horizontal, CampusSpacing.md)
                .padding(.vertical, CampusSpacing.sm)
                .minimumTouchTarget(minTouch)
                .liquidGlassCapsule(selected: false, accent: accentColor, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .campusHoverLift()
            .accessibilityLabel("Voltar para a lista de linhas")

            Spacer(minLength: CampusSpacing.xs)

            if let sourceURL = URL(string: line.sourceUrl) {
                Button {
                    openURL(sourceURL)
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: "safari")
                            .font(CampusTheme.iconFont(size: 12, weight: .bold))
                        Text("Fonte oficial")
                            .font(CampusTheme.font(size: 12, weight: .semibold, boldBoost: boldBoost))
                    }
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    .padding(.horizontal, CampusSpacing.md)
                    .padding(.vertical, CampusSpacing.sm)
                    .minimumTouchTarget(minTouch)
                    .liquidGlassCapsule(selected: false, accent: accentColor, interactive: true, highContrast: hc)
                }
                .buttonStyle(.plain)
                .campusHoverLift()
                .accessibilityLabel("Abrir fonte oficial da linha \(line.code)")
            }

            Button(action: onToggleFavorite) {
                Image(systemName: isFavorite ? "star.fill" : "star")
                    .font(CampusTheme.iconFont(size: 16, weight: .bold))
                    .foregroundStyle(
                        isFavorite
                            ? CampusSemanticColors.warningAmber(for: colorScheme)
                            : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
                    )
                    .frame(width: 40, height: 40)
                    .minimumTouchTarget(minTouch)
                    .liquidGlassCapsule(selected: false, accent: accentColor, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .campusHoverLift()
            .accessibilityLabel(isFavorite ? "Remover linha dos favoritos" : "Favoritar linha")

            Button(action: onClose) {
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 14, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    .frame(width: 38, height: 38)
                    .minimumTouchTarget(minTouch)
                    .liquidGlassCapsule(selected: false, accent: accentColor, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .campusHoverLift()
            .accessibilityLabel("Fechar horários de ônibus")
        }
    }

    private var detailLineHeader: some View {
        HStack(alignment: .center, spacing: CampusSpacing.md) {
            Text(line.code)
                .font(CampusTheme.tabularFont(size: 18, weight: .bold, boldBoost: boldBoost))
                .foregroundStyle(onPrimaryColor)
                .frame(width: 48, height: 48)
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.control - 2, style: .continuous)
                        .fill(accentColor)
                )

            VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                HStack(spacing: CampusSpacing.xs + 2) {
                    Text(line.name)
                        .font(CampusTheme.font(size: 18, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                        .fixedSize(horizontal: false, vertical: true)

                    if line.campusHighlight {
                        CampusBusCampusBadge()
                    }
                }

                Text(line.operatorName)
                    .font(CampusTheme.font(size: 12.5, weight: .medium, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
            }

            Spacer(minLength: 0)
        }
    }

    private var daySelectorRow: some View {
        HStack(spacing: CampusSpacing.sm) {
            ForEach(BusDayType.allCases) { day in
                let isSelected = selectedDayType == day
                Button {
                    selectedDayType = day
                    selectedDirectionIndex = 0
                    selectedStopIndex = 0
                } label: {
                    Text(day.shortTitle)
                        .font(CampusTheme.font(size: 13, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                        .foregroundStyle(
                            isSelected
                                ? onPrimaryColor
                                : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
                        )
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .minimumTouchTarget(minTouch)
                        .liquidGlassCapsule(selected: isSelected, accent: accentColor, interactive: true, highContrast: hc)
                }
                .buttonStyle(.plain)
                .campusHoverLift()
                .accessibilityLabel(day.fullTitle)
                .accessibilityAddTraits(isSelected ? .isSelected : [])
            }
        }
    }

    private func dayUnavailableCard(notice: String) -> some View {
        CampusSurfaceCard(
            cornerRadius: CampusRadius.control + 2,
            tint: accentColor,
            interactive: false,
            padding: CampusSpacing.md + 2
        ) {
            HStack(alignment: .top, spacing: CampusSpacing.md - 2) {
                Image(systemName: "calendar.badge.exclamationmark")
                    .font(CampusTheme.iconFont(size: 18, weight: .bold))
                    .foregroundStyle(accentColor)

                VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                    Text(selectedDayType.fullTitle)
                        .font(CampusTheme.font(size: 14, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    Text(notice)
                        .font(CampusTheme.font(size: 13, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 0)
            }
        }
    }

    private func directionSelectorCard(directions: [BusDirectionSchedule], activeIndex: Int) -> some View {
        let current = directions[activeIndex]
        return CampusSurfaceCard(
            cornerRadius: CampusRadius.control + 2,
            tint: accentColor,
            interactive: false,
            padding: CampusSpacing.md + 2
        ) {
            VStack(alignment: .leading, spacing: CampusSpacing.md - 2) {
                HStack(spacing: CampusSpacing.sm) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Sentido")
                            .font(CampusTheme.font(size: 11, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        Text(current.label)
                            .font(CampusTheme.font(size: 15, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                            .fixedSize(horizontal: false, vertical: true)
                    }

                    Spacer(minLength: 6)

                    if directions.count > 1 {
                        Button {
                            selectedDirectionIndex = (activeIndex + 1) % directions.count
                            selectedStopIndex = 0
                        } label: {
                            HStack(spacing: 5) {
                                Image(systemName: "arrow.left.arrow.right")
                                    .font(CampusTheme.iconFont(size: 11.5, weight: .bold))
                                Text("Inverter")
                                    .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                            }
                            .foregroundStyle(onPrimaryColor)
                            .padding(.horizontal, CampusSpacing.md)
                            .padding(.vertical, CampusSpacing.sm)
                            .minimumTouchTarget(minTouch)
                            .liquidGlassCapsule(selected: true, accent: accentColor, interactive: true, highContrast: hc)
                        }
                        .buttonStyle(.plain)
                        .campusHoverLift()
                        .accessibilityLabel("Inverter sentido da linha")
                    }
                }

                if directions.count > 1 {
                    CampusFilterBar {
                        ForEach(Array(directions.enumerated()), id: \.element.id) { index, dir in
                            CampusFilterChip(
                                title: dir.label,
                                isSelected: index == activeIndex,
                                accentColor: accentColor
                            ) {
                                selectedDirectionIndex = index
                                selectedStopIndex = 0
                            }
                        }
                    }
                }
            }
        }
    }

    private func stopSelectorSection(stops: [BusStopEstimate], activeIndex: Int) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text("Seu ponto")
                    .font(CampusTheme.font(size: 14, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                Spacer()
                Text("Toque para estimar passagem")
                    .font(CampusTheme.font(size: 11.5, weight: .medium, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
            }

            CampusFilterBar {
                ForEach(Array(stops.enumerated()), id: \.element.id) { index, stop in
                    let chipTitle = stop.offsetMinutes == 0
                        ? "\(stop.name) (Saída)"
                        : "\(stop.name) (+\(stop.offsetMinutes) min)"
                    CampusFilterChip(
                        title: chipTitle,
                        isSelected: index == activeIndex,
                        accentColor: accentColor
                    ) {
                        selectedStopIndex = index
                    }
                }
            }
        }
    }

    private func nextDepartureCard(
        direction: BusDirectionSchedule,
        activeStopName: String,
        offsetMinutes: Int
    ) -> some View {
        let nowMins = UfopBusScheduleCatalog.currentMinutesOfDay(date: referenceDate)
        let lookup = UfopBusScheduleCatalog.findNextDeparture(
            departures: direction.departures,
            nowMinutes: nowMins,
            offsetMinutes: offsetMinutes
        )

        return AccentBarCardContainer(accentColor: accentColor, highContrast: hc, useSurface2: true) {
            if let lookup {
                let displayTime = offsetMinutes > 0 ? "~\(lookup.adjustedTime)" : lookup.adjustedTime
                let countdown = UfopBusScheduleCatalog.formatCountdown(
                    minutes: lookup.minutesUntil,
                    isTomorrow: lookup.isTomorrow
                )

                VStack(alignment: .leading, spacing: 6) {
                    HStack(alignment: .center, spacing: CampusSpacing.sm) {
                        Text("Próximo horário")
                            .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.accessibleTextColor(accentColor, scheme: colorScheme, accent: activePalette))

                        Spacer()

                        Text(countdown)
                            .font(CampusTheme.tabularFont(size: 11.5, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(onPrimaryColor)
                            .padding(.horizontal, 9)
                            .padding(.vertical, CampusSpacing.xs)
                            .background(Capsule(style: .continuous).fill(accentColor))
                    }

                    Text(displayTime)
                        .font(CampusTheme.tabularFont(size: 28, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))

                    Text("Em \(activeStopName)")
                        .font(CampusTheme.font(size: 12.5, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                    if offsetMinutes > 0 {
                        Text("Saída no terminal: \(lookup.departure.time)")
                            .font(CampusTheme.tabularFont(size: 11.5, weight: .medium, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                    }

                    if lookup.departure.inTransit || !(lookup.departure.note ?? "").isEmpty {
                        HStack(spacing: 6) {
                            Image(systemName: "info.circle.fill")
                                .font(CampusTheme.iconFont(size: 11.5, weight: .semibold))
                                .foregroundStyle(accentColor)
                            Text([
                                lookup.departure.inTransit ? "Em trânsito" : nil,
                                lookup.departure.note
                            ].compactMap { $0 }.joined(separator: " · "))
                                .font(CampusTheme.font(size: 12, weight: .medium, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        }
                    }
                }
            } else {
                Text("Sem horários cadastrados para este sentido.")
                    .font(CampusTheme.font(size: 13, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
            }
        }
    }

    private func estimateTransparencyBanner(stop: BusStopEstimate) -> some View {
        let infoTint = CampusSemanticColors.warningAmber(for: colorScheme)
        return CampusSurfaceCard(
            cornerRadius: CampusRadius.control - 2,
            tint: infoTint,
            interactive: false,
            padding: CampusSpacing.md
        ) {
            HStack(alignment: .top, spacing: CampusSpacing.sm) {
                Image(systemName: "clock.badge.questionmark")
                    .font(CampusTheme.iconFont(size: 14, weight: .bold))
                    .foregroundStyle(infoTint)

                Text("Horários com ~ são estimados para \(stop.name) (+\(stop.offsetMinutes) min após a saída no terminal) e variam conforme trânsito e paradas.")
                    .font(CampusTheme.font(size: 12, weight: .medium, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }
}
