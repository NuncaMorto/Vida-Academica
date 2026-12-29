import SwiftUI

// MARK: - Detalhe da Linha, Seletor de Sentido/Ponto e Próxima Saída (Rodada 3 · Opção A)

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
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion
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

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    private var largeTouchTargets: Bool {
        appearance?.accessibility.largeTouchTargets ?? false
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

    private var surface1Fill: Color {
        CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: activePalette)
    }

    private var surface2Fill: Color {
        hc
            ? CampusTheme.secondarySurface(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface2(for: colorScheme)
    }

    private var subtleBorderColor: Color {
        CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activePalette)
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
            detailHeader

            ScrollView(.vertical, showsIndicators: true) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    CampusSegmentedControl(
                        items: BusDayType.allCases,
                        selectedItem: selectedDayType,
                        label: { $0.shortTitle },
                        onSelect: { day in
                            selectedDayType = day
                            selectedDirectionIndex = 0
                            selectedStopIndex = 0
                        }
                    )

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
        .padding(.top, CampusSpacing.md)
    }

    // MARK: - Cabeçalho (Voltar + Linha/Operadora + Título + Favorito/Fonte/Fechar)

    private var detailHeader: some View {
        let iconCircleSize: CGFloat = largeTouchTargets ? 44 : 38

        return HStack(alignment: .center, spacing: CampusSpacing.sm) {
            Button(action: onBack) {
                Image(systemName: "arrow.left")
                    .font(CampusTheme.iconFont(size: 15, weight: .medium))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    .frame(width: iconCircleSize, height: iconCircleSize)
                    .background(
                        Circle()
                            .fill(surface2Fill)
                    )
                    .overlay {
                        if hc {
                            Circle().strokeBorder(subtleBorderColor, lineWidth: 1.5)
                        }
                    }
                    .frame(minWidth: minTouch, minHeight: minTouch)
                    .contentShape(Rectangle())
            }
            .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
            .campusHoverLift()
            .accessibilityLabel("Voltar para a lista de linhas")

            VStack(alignment: .leading, spacing: 2) {
                Text("Linha \(line.code) · \(line.operatorName)")
                    .font(CampusTypography.tabular(size: 11.5, weight: .medium, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .lineLimit(1)

                Text(line.name)
                    .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    .lineLimit(2)
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityAddTraits(.isHeader)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            HStack(spacing: 0) {
                Button(action: onToggleFavorite) {
                    Image(systemName: isFavorite ? "star.fill" : "star")
                        .font(CampusTheme.iconFont(size: 16, weight: .regular))
                        .foregroundStyle(
                            isFavorite
                                ? CampusSemanticColors.warningAmber(for: colorScheme)
                                : CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
                        )
                        .frame(width: iconCircleSize, height: iconCircleSize)
                        .frame(minWidth: minTouch, minHeight: minTouch)
                        .contentShape(Rectangle())
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .campusHoverLift()
                .accessibilityLabel(isFavorite ? "Remover linha dos favoritos" : "Favoritar linha")

                if let sourceURL = URL(string: line.sourceUrl) {
                    Button {
                        openURL(sourceURL)
                    } label: {
                        Image(systemName: "arrow.up.right.square")
                            .font(CampusTheme.iconFont(size: 16, weight: .regular))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .frame(width: iconCircleSize, height: iconCircleSize)
                            .frame(minWidth: minTouch, minHeight: minTouch)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .campusHoverLift()
                    .accessibilityLabel("Abrir fonte oficial da linha \(line.code)")
                }

                Button(action: onClose) {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 15, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .frame(width: iconCircleSize, height: iconCircleSize)
                        .background(
                            Circle()
                                .fill(surface2Fill)
                        )
                        .overlay {
                            if hc {
                                Circle().strokeBorder(subtleBorderColor, lineWidth: 1.5)
                            }
                        }
                        .frame(minWidth: minTouch, minHeight: minTouch)
                        .contentShape(Rectangle())
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .campusHoverLift()
                .accessibilityLabel("Fechar horários de ônibus")
            }
        }
    }

    // MARK: - Sem Funcionamento no Dia

    private func dayUnavailableCard(notice: String) -> some View {
        CampusSurfaceCard(
            cornerRadius: CampusRadius.card,
            interactive: false,
            padding: CampusSpacing.lg
        ) {
            HStack(alignment: .top, spacing: CampusSpacing.md) {
                CampusLeadingIcon(systemImage: "calendar.badge.exclamationmark", size: 19, tint: highlightColor)

                VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                    Text(selectedDayType.fullTitle)
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    Text(notice)
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 0)
            }
        }
    }

    // MARK: - Card SENTIDO (`20pt`) + Botão Inverter (`12pt`)

    private func directionSelectorCard(directions: [BusDirectionSchedule], activeIndex: Int) -> some View {
        let current = directions[activeIndex]
        return CampusSurfaceCard(
            cornerRadius: CampusRadius.card,
            interactive: false,
            padding: CampusSpacing.lg
        ) {
            HStack(alignment: .center, spacing: CampusSpacing.md) {
                VStack(alignment: .leading, spacing: 3) {
                    Text("SENTIDO")
                        .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                        .tracking(0.6)
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))

                    Text(current.label)
                        .font(CampusTypography.titleSmall(boldBoost: boldBoost))
                        .fontWeight(.bold)
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                        .fixedSize(horizontal: false, vertical: true)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                if directions.count > 1 {
                    Button {
                        withAnimation(CampusMotion.fast(reduceMotion)) {
                            selectedDirectionIndex = (activeIndex + 1) % directions.count
                            selectedStopIndex = 0
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "arrow.left.arrow.right")
                                .font(CampusTheme.iconFont(size: 12, weight: .medium))
                            Text("Inverter")
                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        }
                        .foregroundStyle(highlightColor)
                        .padding(.horizontal, CampusSpacing.md)
                        .padding(.vertical, 9)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(surface1Fill)
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .strokeBorder(subtleBorderColor, lineWidth: hc ? 1.5 : 1)
                        )
                        .minimumTouchTarget(minTouch)
                        .contentShape(RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous))
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .campusHoverLift()
                    .accessibilityLabel("Inverter sentido da linha")
                }
            }
        }
    }

    // MARK: - Seção Seu Ponto (Chips `12pt`)

    private func stopSelectorSection(stops: [BusStopEstimate], activeIndex: Int) -> some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            HStack {
                Text("Seu ponto")
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    .accessibilityAddTraits(.isHeader)
                Spacer()
                Text("Toque para estimar passagem")
                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
            }

            CampusHorizontalOverflowRow(spacing: CampusSpacing.sm) {
                ForEach(Array(stops.enumerated()), id: \.element.id) { index, stop in
                    let isSelected = index == activeIndex
                    let chipTitle = stop.offsetMinutes == 0
                        ? "\(stop.name) (Saída)"
                        : "\(stop.name) (+\(stop.offsetMinutes) min)"
                    let chipFill: Color = {
                        if isSelected {
                            return hc ? accentColor : surface2Fill
                        }
                        return surface1Fill
                    }()
                    let chipText: Color = {
                        if isSelected {
                            return hc ? onPrimaryColor : highlightColor
                        }
                        return CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
                    }()

                    Button {
                        withAnimation(CampusMotion.fast(reduceMotion)) {
                            selectedStopIndex = index
                        }
                    } label: {
                        Text(chipTitle)
                            .font(CampusTypography.font(size: 13, weight: isSelected ? .bold : .medium, boldBoost: boldBoost))
                            .foregroundStyle(chipText)
                            .lineLimit(1)
                            .padding(.horizontal, CampusSpacing.md)
                            .padding(.vertical, 9)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(chipFill)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .strokeBorder(
                                        isSelected ? accentColor : subtleBorderColor,
                                        lineWidth: isSelected ? (hc ? 2 : 1.5) : (hc ? 1.5 : 1)
                                    )
                            )
                            .minimumTouchTarget(minTouch)
                            .contentShape(RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous))
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .campusHoverLift()
                    .accessibilityLabel(chipTitle)
                    .accessibilityAddTraits(isSelected ? .isSelected : [])
                }
            }
        }
    }

    // MARK: - Card Destaque PRÓXIMO HORÁRIO (`20pt`, tonal `surface2`)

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

        return CampusSurfaceCard(
            cornerRadius: CampusRadius.card,
            interactive: false,
            useSurface2: true,
            padding: CampusSpacing.lg
        ) {
            if let lookup {
                let displayTime = offsetMinutes > 0 ? "~\(lookup.adjustedTime)" : lookup.adjustedTime
                let countdown = UfopBusScheduleCatalog.formatCountdown(
                    minutes: lookup.minutesUntil,
                    isTomorrow: lookup.isTomorrow
                )

                VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                    HStack(alignment: .center, spacing: CampusSpacing.md) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("PRÓXIMO HORÁRIO")
                                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                .tracking(0.6)
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))

                            Text(activeStopName)
                                .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                                .lineLimit(2)

                            if offsetMinutes > 0 {
                                Text("Saída no terminal: \(lookup.departure.time)")
                                    .font(CampusTypography.tabular(size: 11.5, weight: .medium, boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)

                        VStack(alignment: .trailing, spacing: 4) {
                            Text(displayTime)
                                .font(CampusTypography.metricDisplay(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                                .lineLimit(1)

                            Text(countdown)
                                .font(CampusTypography.tabular(size: 11.5, weight: .bold, boldBoost: boldBoost))
                                .foregroundStyle(onPrimaryColor)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(
                                    Capsule(style: .continuous)
                                        .fill(accentColor)
                                )
                        }
                    }

                    if lookup.departure.inTransit || !(lookup.departure.note ?? "").isEmpty {
                        HStack(spacing: 6) {
                            Image(systemName: "info.circle")
                                .font(CampusTheme.iconFont(size: 12, weight: .regular))
                                .foregroundStyle(highlightColor)
                            Text([
                                lookup.departure.inTransit ? "Em trânsito" : nil,
                                lookup.departure.note
                            ].compactMap { $0 }.joined(separator: " · "))
                                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        }
                    }
                }
            } else {
                Text("Sem horários cadastrados para este sentido.")
                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
            }
        }
    }

    private func estimateTransparencyBanner(stop: BusStopEstimate) -> some View {
        let infoTint = CampusSemanticColors.warningAmber(for: colorScheme)
        return CampusSurfaceCard(
            cornerRadius: CampusRadius.card,
            interactive: false,
            padding: CampusSpacing.md
        ) {
            HStack(alignment: .top, spacing: CampusSpacing.sm) {
                Image(systemName: "clock")
                    .font(CampusTheme.iconFont(size: 15, weight: .regular))
                    .foregroundStyle(infoTint)
                    .padding(.top, 1)

                Text("Horários com ~ são estimados para \(stop.name) (+\(stop.offsetMinutes) min após a saída no terminal) e variam conforme trânsito e paradas.")
                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }
}
