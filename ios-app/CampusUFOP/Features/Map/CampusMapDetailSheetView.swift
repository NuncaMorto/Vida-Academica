import SwiftUI

// MARK: - Painel de Detalhes de Feição e Resumo de Salas Livres (Rodada 3 · Opção A)

internal struct CampusMapDetailSheetView: View {
    let feature: CampusFeatureInfo
    let occupancy: CampusOccupancyStatus?
    let buildingOccupancy: [CampusRoomOccupancyItem]
    let activeFloor: Int32
    let accentColor: Color
    let minTouch: CGFloat
    let highContrast: Bool
    let onFocusRoom: (String) -> Void
    let onSelectFloor: (Int32) -> Void
    let onOpenBusSchedules: () -> Void
    let onDismiss: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var onPrimaryColor: Color {
        activePalette.onPrimary(for: colorScheme)
    }

    private var surface1Fill: Color {
        highContrast
            ? CampusTheme.cardBackground(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface1(for: colorScheme).opacity(0.98)
    }

    private var surface2Fill: Color {
        highContrast
            ? CampusTheme.secondarySurface(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface2(for: colorScheme)
    }

    private var subtleBorderColor: Color {
        CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: activePalette)
    }

    private var freeBuildingRooms: [CampusRoomOccupancyItem] {
        buildingOccupancy.filter { $0.status.isFree }
    }

    private var occupiedBuildingRooms: [CampusRoomOccupancyItem] {
        buildingOccupancy.filter { $0.status.isOccupied }
    }

    private var outOfTermBuildingRooms: [CampusRoomOccupancyItem] {
        buildingOccupancy.filter { $0.status == .outOfTerm }
    }

    private var noDataBuildingRooms: [CampusRoomOccupancyItem] {
        buildingOccupancy.filter { $0.status == .noData }
    }

    private var layerTitle: String {
        if let poi = feature.poiType { return poi.title }
        switch feature.layer {
        case .busRoute: return "Trajeto de ônibus"
        case .room: return "Sala"
        case .building: return "Bloco acadêmico"
        case .campusZone: return "Setor do Campus"
        case .parking: return "Estacionamento"
        case .sports: return "Esportes"
        case .greenArea: return "Área Verde"
        case .poi: return "Ponto de Interesse"
        default: return "Local do Campus"
        }
    }

    private var isBusTransitFeature: Bool {
        feature.poiType == .busStop
            || feature.category?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == "bus_stop"
            || feature.layer == .busRoute
    }

    var body: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            headerSection

            if let occupancy {
                roomOccupancySection(occupancy)
            } else if !buildingOccupancy.isEmpty {
                buildingOccupancySection
            } else if feature.layer == .building || feature.layer == .campusZone {
                Text("Sem grade cadastrada para este dia/prédio")
                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }

            if feature.availableFloors.count > 1 && (feature.layer == .building || feature.layer == .campusZone) {
                floorQuickSwitchRow
            }

            if let notes = feature.notes, !notes.isEmpty {
                Text(notes)
                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .fixedSize(horizontal: false, vertical: true)
            }

            if isBusTransitFeature {
                Button {
                    onOpenBusSchedules()
                } label: {
                    HStack(spacing: CampusSpacing.sm) {
                        Image(systemName: "bus")
                            .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                        Text("Ver horários de ônibus")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        Spacer(minLength: 4)
                        Image(systemName: "chevron.right")
                            .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                    }
                    .foregroundStyle(onPrimaryColor)
                    .padding(.horizontal, CampusSpacing.lg)
                    .padding(.vertical, CampusSpacing.md)
                    .frame(maxWidth: .infinity, minHeight: max(48, minTouch), alignment: .leading)
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .fill(accentColor)
                    )
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .minimumTouchTarget(max(48, minTouch))
                .campusHoverLift()
                .accessibilityLabel("Ver horários de ônibus")
                .accessibilityHint("Abre a consulta de linhas, horários e pontos de ônibus")
            }
        }
        .padding(CampusSpacing.lg)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .fill(surface1Fill)
                .shadow(
                    color: highContrast ? .clear : CampusTheme.cardShadow(for: colorScheme),
                    radius: 12,
                    x: 0,
                    y: 4
                )
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .strokeBorder(subtleBorderColor, lineWidth: highContrast ? 1.5 : 1)
        )
    }

    private var headerSection: some View {
        HStack(alignment: .top, spacing: CampusSpacing.sm) {
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: CampusSpacing.sm) {
                    Text(feature.name)
                        .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))
                        .accessibilityAddTraits(.isHeader)

                    if feature.isMock {
                        MapSchematicBadge()
                    }
                }

                if let subtitle = subtitleText, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
            }

            Spacer(minLength: 4)

            Button(action: onDismiss) {
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 13, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(width: 34, height: 34)
                    .background(
                        Circle()
                            .fill(surface2Fill)
                    )
            }
            .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel("Fechar detalhes do local")
        }
    }

    private var subtitleText: String? {
        var parts: [String] = []
        if let code = feature.code, !code.isEmpty, code != feature.name {
            parts.append(code)
        }
        if let category = CampusMapPresentationHelpers.localizeCategory(feature.category) {
            parts.append(category)
        } else {
            parts.append(layerTitle)
        }
        if let floor = feature.floor {
            parts.append(floor == 0 ? "Térreo" : "\(floor + 1)º Pav")
        }
        if !feature.departments.isEmpty {
            parts.append(feature.departments.joined(separator: " · "))
        }
        return parts.isEmpty ? nil : parts.joined(separator: " · ")
    }

    @ViewBuilder
    private func roomOccupancySection(_ status: CampusOccupancyStatus) -> some View {
        switch status {
        case .occupied(let slot):
            let tint = CampusSemanticColors.destructive(for: colorScheme)
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Circle()
                        .fill(tint)
                        .frame(width: 6, height: 6)
                        .accessibilityHidden(true)
                    Text("Ocupada agora")
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .foregroundStyle(tint)
                    Spacer()
                    Text("\(slot.startTime)–\(slot.endTime)")
                        .font(CampusTypography.tabular(size: 12, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }

                Text(slot.label)
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))

                if let title = slot.title, !title.isEmpty, title != slot.label {
                    Text(title)
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
            }
            .padding(CampusSpacing.md)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .fill(surface2Fill)
            )

        case .noRegularClass:
            let freeColor = CampusSemanticColors.successStrong(for: colorScheme)
            HStack(spacing: CampusSpacing.sm) {
                Circle()
                    .fill(freeColor)
                    .frame(width: 6, height: 6)
                    .accessibilityHidden(true)
                Text("Sem aula regular agora")
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                    .foregroundStyle(freeColor)
            }
            .padding(CampusSpacing.md)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .fill(surface2Fill)
            )

        case .noData:
            HStack(spacing: CampusSpacing.sm) {
                Image(systemName: "calendar.badge.exclamationmark")
                    .font(CampusTheme.iconFont(size: 14, weight: .regular))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                Text("Sem grade cadastrada para este dia/prédio")
                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }

        case .outOfTerm:
            HStack(spacing: CampusSpacing.sm) {
                Image(systemName: "sun.max")
                    .font(CampusTheme.iconFont(size: 14, weight: .regular))
                    .foregroundStyle(CampusSemanticColors.warningAmber(for: colorScheme))
                Text("Fora do período letivo / feriado")
                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }
        }
    }

    private var buildingOccupancySection: some View {
        let freeColor = CampusSemanticColors.successStrong(for: colorScheme)
        let occColor = CampusSemanticColors.destructive(for: colorScheme)

        return VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            HStack(spacing: CampusSpacing.md) {
                HStack(spacing: 5) {
                    Circle().fill(freeColor).frame(width: 6, height: 6)
                    Text("\(freeBuildingRooms.count) livre(s)")
                        .font(CampusTypography.tabular(size: 12, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(freeColor)
                }

                HStack(spacing: 5) {
                    Circle().fill(occColor).frame(width: 6, height: 6)
                    Text("\(occupiedBuildingRooms.count) ocupada(s)")
                        .font(CampusTypography.tabular(size: 12, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(occColor)
                }

                if outOfTermBuildingRooms.count == buildingOccupancy.count {
                    Text("Fora do período")
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                } else if noDataBuildingRooms.count == buildingOccupancy.count {
                    Text("Sem grade")
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
            }

            CampusHorizontalOverflowRow(spacing: CampusSpacing.sm, fadeColor: surface1Fill) {
                ForEach(buildingOccupancy) { item in
                    let dotColor: Color = {
                        if item.status.isFree { return freeColor }
                        if item.status.isOccupied { return occColor }
                        return CampusTheme.mutedText(for: colorScheme, highContrast: highContrast)
                    }()
                    Button {
                        onFocusRoom(item.roomId)
                    } label: {
                        HStack(spacing: 5) {
                            Circle()
                                .fill(dotColor)
                                .frame(width: 6, height: 6)
                            Text(item.roomCode)
                                .font(CampusTypography.tabular(size: 12, weight: .semibold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))
                            Text(item.floor == 0 ? "T" : "\(item.floor + 1)º")
                                .font(CampusTypography.tabular(size: 10, weight: .medium, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 8)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(surface2Fill)
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .strokeBorder(
                                    highContrast ? subtleBorderColor : Color.clear,
                                    lineWidth: highContrast ? 1.5 : 0
                                )
                        )
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .minimumTouchTarget(minTouch)
                    .campusHoverLift()
                    .accessibilityLabel(
                        "Sala \(item.roomCode), \(item.floor == 0 ? "Térreo" : "\(item.floor + 1)º pavimento"), \(item.status.isFree ? "livre" : (item.status.isOccupied ? "ocupada" : "sem status"))"
                    )
                }
            }
        }
    }

    private var floorQuickSwitchRow: some View {
        let labelsByFloor = Dictionary(uniqueKeysWithValues: feature.floorLabels.map { ($0.floor, $0.label) })
        return CampusHorizontalOverflowRow(spacing: CampusSpacing.sm, fadeColor: surface1Fill, showTrailingChevron: false) {
            ForEach(feature.availableFloors, id: \.self) { floor in
                let isSelected = floor == activeFloor
                let text = labelsByFloor[floor] ?? (floor == 0 ? "Térreo" : "\(floor)º Pav")
                Button {
                    onSelectFloor(floor)
                } label: {
                    Text(text)
                        .font(CampusTypography.font(size: 12, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                        .foregroundStyle(
                            isSelected
                                ? onPrimaryColor
                                : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette)
                        )
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(isSelected ? accentColor : surface2Fill)
                        )
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .minimumTouchTarget(minTouch)
                .accessibilityAddTraits(isSelected ? .isSelected : [])
            }
        }
    }
}

// MARK: - Resumo Flutuante de Salas Livres do Andar Ativo (`20pt`)

internal struct CampusMapFreeRoomsSummaryView: View {
    let floorLabel: String
    let summary: CampusFloorOccupancySummary
    let freeRooms: [CampusRenderFeature]
    let accentColor: Color
    let minTouch: CGFloat
    let highContrast: Bool
    let onSelectRoom: (String) -> Void
    let onDismiss: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    var body: some View {
        let freeColor = CampusSemanticColors.successStrong(for: colorScheme)
        let cardSurfaceColor: Color = highContrast
            ? CampusTheme.cardBackground(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface1(for: colorScheme).opacity(0.98)
        let chipFill = highContrast
            ? CampusTheme.secondarySurface(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface2(for: colorScheme)
        let borderColor = CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: activePalette)

        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            HStack(alignment: .top, spacing: CampusSpacing.sm) {
                Image(systemName: "door.left.hand.open")
                    .font(CampusTheme.iconFont(size: 16, weight: .regular))
                    .foregroundStyle(freeColor)
                    .padding(.top, 2)
                    .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 2) {
                    Text("Salas livres · \(floorLabel)")
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))

                    Text("\(summary.freeCount) sem aula regular agora · \(summary.noDataCount) sem grade · \(summary.outOfTermCount) fora do período")
                        .font(CampusTypography.tabular(size: 11.5, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .fixedSize(horizontal: false, vertical: true)
                }

                Spacer(minLength: 4)

                Button(action: onDismiss) {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 13, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .frame(width: 32, height: 32)
                        .background(
                            Circle()
                                .fill(chipFill)
                        )
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Desativar filtro de salas livres")
            }
            .padding(.horizontal, CampusSpacing.lg)

            if freeRooms.isEmpty {
                let emptyMessage: String = {
                    if summary.outOfTermCount > 0 && summary.occupiedCount == 0 {
                        return "Fora do período letivo / feriado"
                    }
                    if summary.occupiedCount > 0 {
                        return "Todas as salas mapeadas deste andar têm aula agora."
                    }
                    return "Sem grade cadastrada para este dia/prédio"
                }()
                Text(emptyMessage)
                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .padding(.horizontal, CampusSpacing.lg)
            } else {
                CampusHorizontalOverflowRow(
                    spacing: CampusSpacing.sm,
                    horizontalPadding: CampusSpacing.lg,
                    fadeColor: cardSurfaceColor
                ) {
                    ForEach(freeRooms) { room in
                        Button {
                            onSelectRoom(room.id)
                        } label: {
                            HStack(spacing: 5) {
                                Circle()
                                    .fill(freeColor)
                                    .frame(width: 6, height: 6)
                                Text(room.primaryLabel)
                                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))
                            }
                            .padding(.horizontal, 10)
                            .padding(.vertical, 8)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(chipFill)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .strokeBorder(
                                        highContrast ? borderColor : Color.clear,
                                        lineWidth: highContrast ? 1.5 : 0
                                    )
                            )
                        }
                        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                        .minimumTouchTarget(minTouch)
                        .campusHoverLift()
                        .accessibilityLabel("Focar sala livre \(room.primaryLabel)")
                    }
                }
            }
        }
        .padding(.vertical, CampusSpacing.lg)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .fill(cardSurfaceColor)
                .shadow(
                    color: highContrast ? .clear : CampusTheme.cardShadow(for: colorScheme),
                    radius: 10,
                    x: 0,
                    y: 4
                )
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .strokeBorder(borderColor, lineWidth: highContrast ? 1.5 : 1)
        )
    }
}
