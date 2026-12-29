import SwiftUI

// MARK: - Busca, Seletor de Campus e Filtros Rápidos do Mapa (Rodada 3 · Opção A)

internal struct CampusMapSearchAndFiltersView: View {
    @Bindable var bridge: CampusMapBridge
    let accentColor: Color
    let minTouch: CGFloat
    let highContrast: Bool
    @Binding var isResultsExpanded: Bool
    var onOpenBusSchedules: () -> Void = {}

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion
    @FocusState private var isSearchFieldFocused: Bool
    @State private var isPoiFiltersSheetPresented: Bool = false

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

    private var highlightColor: Color {
        activePalette.highlight(for: colorScheme)
    }

    private var surface1Fill: Color {
        highContrast
            ? CampusTheme.cardBackground(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface1(for: colorScheme).opacity(0.97)
    }

    private var surface2Fill: Color {
        highContrast
            ? CampusTheme.secondarySurface(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface2(for: colorScheme)
    }

    private var subtleBorderColor: Color {
        CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: activePalette)
    }

    private var compactCampusLabel: String {
        switch bridge.activeCampusId {
        case "OP_MC": return "Ouro Preto"
        case "JM_ICEA": return "ICEA"
        case "MA_ICHS": return "ICHS"
        case "MA_ICSA": return "ICSA"
        default: return activeCampusDisplayName
        }
    }

    private var hasActiveQueryOrFilter: Bool {
        !bridge.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            || bridge.activePoiFilter != nil
    }

    private var activeCampusDisplayName: String {
        if let found = bridge.campuses.first(where: { $0.campusId == bridge.activeCampusId }) {
            return found.shortDisplayName
        }
        switch bridge.activeCampusId {
        case "JM_ICEA": return "ICEA"
        case "MA_ICHS": return "ICHS"
        case "MA_ICSA": return "ICSA"
        default: return "Morro do Cruzeiro"
        }
    }

    private var campusOptions: [(id: String, title: String)] {
        if !bridge.campuses.isEmpty {
            return bridge.campuses.map { ($0.campusId, $0.shortDisplayName) }
        }
        return [
            ("OP_MC", "Morro do Cruzeiro"),
            ("JM_ICEA", "ICEA"),
            ("MA_ICHS", "ICHS"),
            ("MA_ICSA", "ICSA")
        ]
    }

    var body: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            searchAndCampusRow

            filterChipsRow

            if isResultsExpanded && hasActiveQueryOrFilter {
                searchResultsCard
            }
        }
        .sheet(isPresented: $isPoiFiltersSheetPresented) {
            poiFiltersSheet
                .presentationDetents([.medium, .large])
                .presentationCornerRadius(CampusRadius.sheet)
                .presentationDragIndicator(.visible)
        }
    }

    // MARK: - Barra de Busca (`14pt`) + Pílula Integrada de Campus (`10pt`)

    private var searchAndCampusRow: some View {
        HStack(spacing: CampusSpacing.sm) {
            Image(systemName: "magnifyingglass")
                .font(CampusTheme.iconFont(size: 15, weight: .regular))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                .accessibilityHidden(true)

            TextField(
                "Buscar local ou sala...",
                text: Binding(
                    get: { bridge.searchQuery },
                    set: { newText in
                        bridge.updateSearchQuery(newText)
                        let hasText = !newText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                        if hasText && bridge.isFreeRoomsModeEnabled {
                            bridge.setFreeRoomsMode(false)
                        }
                        isResultsExpanded = hasText || bridge.activePoiFilter != nil
                    }
                )
            )
            .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .submitLabel(.search)
            .focused($isSearchFieldFocused)
            .onSubmit {
                if !bridge.searchResults.isEmpty {
                    isResultsExpanded = true
                }
            }

            if hasActiveQueryOrFilter {
                Button {
                    bridge.clearSearchAndFilters()
                    isResultsExpanded = false
                    isSearchFieldFocused = false
                } label: {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 13, weight: .medium))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        .frame(width: 28, height: 28)
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Limpar busca e filtros")
            }

            Menu {
                ForEach(campusOptions, id: \.id) { campus in
                    Button {
                        bridge.selectCampus(campus.id)
                        isSearchFieldFocused = false
                    } label: {
                        if campus.id == bridge.activeCampusId {
                            Label(campus.title, systemImage: "checkmark")
                        } else {
                            Text(campus.title)
                        }
                    }
                }
            } label: {
                HStack(spacing: 4) {
                    Text(compactCampusLabel)
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .foregroundStyle(highlightColor)
                        .lineLimit(1)

                    Image(systemName: "chevron.down")
                        .font(CampusTheme.iconFont(size: 10, weight: .semibold))
                        .foregroundStyle(highlightColor)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 7)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(surface2Fill)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .strokeBorder(
                            highContrast ? subtleBorderColor : Color.clear,
                            lineWidth: highContrast ? 1.5 : 0
                        )
                )
                .contentShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            }
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Selecionar campus: \(activeCampusDisplayName)")
        }
        .padding(.leading, 14)
        .padding(.trailing, 8)
        .frame(minHeight: max(48, minTouch))
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(surface1Fill)
                .shadow(
                    color: highContrast ? .clear : CampusTheme.cardShadow(for: colorScheme),
                    radius: 8,
                    x: 0,
                    y: 3
                )
        )
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(subtleBorderColor, lineWidth: highContrast ? 1.5 : 1)
        )
    }

    // MARK: - 3 Chips Flutuantes (`12pt`: Salas livres, Ônibus, Filtros ▾)

    private var filterChipsRow: some View {
        let freeCount = bridge.floorOccupancySummary.freeCount
        let activePoiCount = bridge.activePoiFilter == nil ? 0 : 1
        let filterTitle = activePoiCount > 0 ? "Filtros (\(activePoiCount)) ▾" : "Filtros ▾"

        return CampusHorizontalOverflowRow(spacing: CampusSpacing.sm, showTrailingChevron: false) {
            mapFloatingChip(
                title: freeCount > 0 ? "Salas livres (\(freeCount))" : "Salas livres",
                systemImage: bridge.isFreeRoomsModeEnabled ? "checkmark.circle" : "door.left.hand.open",
                isSelected: bridge.isFreeRoomsModeEnabled,
                accessibilityLabel: "Alternar modo salas livres no andar atual"
            ) {
                if !bridge.isFreeRoomsModeEnabled {
                    bridge.clearSearchAndFilters()
                    bridge.clearSelection()
                    isResultsExpanded = false
                    isSearchFieldFocused = false
                }
                bridge.toggleFreeRoomsMode()
            }

            mapFloatingChip(
                title: "Ônibus",
                systemImage: "bus",
                isSelected: false,
                accessibilityLabel: "Consultar horários de ônibus"
            ) {
                isSearchFieldFocused = false
                onOpenBusSchedules()
            }

            mapFloatingChip(
                title: filterTitle,
                systemImage: "slider.horizontal.3",
                isSelected: activePoiCount > 0,
                accessibilityLabel: activePoiCount > 0
                    ? "Filtros do mapa, \(activePoiCount) categoria ativa: \(bridge.activePoiFilter?.title ?? "")"
                    : "Abrir filtros de pontos de interesse do mapa"
            ) {
                isSearchFieldFocused = false
                isPoiFiltersSheetPresented = true
            }
        }
    }

    private func mapFloatingChip(
        title: String,
        systemImage: String,
        isSelected: Bool,
        accessibilityLabel: String,
        action: @escaping () -> Void
    ) -> some View {
        let chipFill: Color = {
            if isSelected {
                return highContrast ? accentColor : surface2Fill
            }
            return surface1Fill
        }()
        let chipForeground: Color = {
            if isSelected {
                return highContrast ? onPrimaryColor : highlightColor
            }
            return CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette)
        }()
        let chipBorder: Color = isSelected ? accentColor : subtleBorderColor
        let chipBorderWidth: CGFloat = isSelected ? (highContrast ? 2 : 1.5) : (highContrast ? 1.5 : 1)

        return Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: systemImage)
                    .font(CampusTheme.iconFont(size: 13, weight: isSelected ? .semibold : .regular))
                    .accessibilityHidden(true)
                Text(title)
                    .font(CampusTypography.font(size: 13, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                    .lineLimit(1)
            }
            .foregroundStyle(chipForeground)
            .padding(.horizontal, CampusSpacing.md)
            .padding(.vertical, 9)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .fill(chipFill)
                    .shadow(
                        color: highContrast ? .clear : CampusTheme.cardShadow(for: colorScheme),
                        radius: 4,
                        x: 0,
                        y: 2
                    )
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .strokeBorder(chipBorder, lineWidth: chipBorderWidth)
            )
            .minimumTouchTarget(minTouch)
            .contentShape(RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous))
        }
        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
        .campusHoverLift()
        .animation(CampusMotion.fast(reduceMotion), value: isSelected)
        .accessibilityLabel(accessibilityLabel)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    // MARK: - Sheet de Filtros de Pontos de Interesse

    private var poiFiltersSheet: some View {
        let serviceCategories: [CampusPoiType] = [.toilet, .dining, .library]
        let campusCategories: [CampusPoiType] = [.facultyOffice, .entrance, .busStop]

        return CampusSheetScaffold(
            title: "Filtros do mapa",
            subtitle: "Escolha uma categoria de ponto de interesse",
            onClose: { isPoiFiltersSheetPresented = false }
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.xl) {
                    poiFilterGroup(title: "Serviços e estrutura", categories: serviceCategories)
                    poiFilterGroup(title: "Acadêmico e mobilidade", categories: campusCategories)
                }
                .padding(CampusSpacing.lg)
            }
        } footer: {
            HStack(spacing: CampusSpacing.md) {
                if let currentPoi = bridge.activePoiFilter {
                    Button {
                        bridge.togglePoiFilter(currentPoi)
                        isResultsExpanded = !bridge.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                        isPoiFiltersSheetPresented = false
                    } label: {
                        Text("Limpar filtro")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(highlightColor)
                            .minimumTouchTarget(minTouch)
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                }

                Spacer()

                Button {
                    isPoiFiltersSheetPresented = false
                } label: {
                    Text("Concluir")
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .foregroundStyle(onPrimaryColor)
                        .padding(.horizontal, CampusSpacing.xl)
                        .frame(minHeight: minTouch)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(accentColor)
                        )
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
            }
        }
    }

    private func poiFilterGroup(title: String, categories: [CampusPoiType]) -> some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            Text(title)
                .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))
                .accessibilityAddTraits(.isHeader)

            CampusFilterBar(spacing: CampusSpacing.sm) {
                ForEach(categories) { poiType in
                    let selected = bridge.activePoiFilter == poiType
                    CampusFilterChip(
                        title: poiType.title,
                        isSelected: selected,
                        systemImage: poiType.systemImage
                    ) {
                        let willActivate = bridge.activePoiFilter != poiType
                        if willActivate && bridge.isFreeRoomsModeEnabled {
                            bridge.setFreeRoomsMode(false)
                        }
                        bridge.togglePoiFilter(poiType)
                        isSearchFieldFocused = false
                        isResultsExpanded = willActivate || !bridge.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                        isPoiFiltersSheetPresented = false
                    }
                }
            }
        }
    }

    // MARK: - Resultados Clicáveis (`20pt`, zero Divider, ícones soltos)

    private var searchResultsCard: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            HStack {
                Text(
                    bridge.searchResults.isEmpty
                        ? "Nenhum resultado"
                        : (bridge.searchResults.count == 1
                            ? "1 resultado no mapa"
                            : "\(bridge.searchResults.count) resultados no mapa")
                )
                .font(CampusTypography.tabular(size: 12, weight: .semibold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                Spacer()

                Button {
                    isResultsExpanded = false
                    isSearchFieldFocused = false
                } label: {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 13, weight: .medium))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        .frame(width: 28, height: 28)
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Recolher resultados")
            }

            if bridge.searchResults.isEmpty {
                Text("Tente buscar pelo código do prédio (ex.: ICEB, BSA, EM), número da sala ou categoria.")
                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            } else {
                ScrollView(.vertical, showsIndicators: true) {
                    LazyVStack(spacing: CampusSpacing.xs) {
                        ForEach(bridge.searchResults) { result in
                            Button {
                                bridge.selectSearchResult(result)
                                isResultsExpanded = false
                                isSearchFieldFocused = false
                            } label: {
                                searchResultRow(result)
                            }
                            .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                            .campusHoverLift()
                        }
                    }
                }
                .frame(maxHeight: 230)
            }
        }
        .padding(CampusSpacing.lg)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .fill(surface1Fill)
                .shadow(
                    color: highContrast ? .clear : CampusTheme.cardShadow(for: colorScheme),
                    radius: 10,
                    x: 0,
                    y: 4
                )
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .strokeBorder(subtleBorderColor, lineWidth: highContrast ? 1.5 : 1)
        )
    }

    private func searchResultRow(_ result: CampusSearchResult) -> some View {
        let feat = result.feature
        let iconName: String = {
            if let poi = feat.poiType { return poi.systemImage }
            switch feat.layer {
            case .room: return "door.left.hand.closed"
            case .building: return "building.2"
            case .campusZone: return "map"
            case .parking: return "parkingsign.circle"
            case .busRoute: return "bus"
            default: return "mappin.and.ellipse"
            }
        }()

        let subtitleParts: [String] = {
            var parts: [String] = []
            if let floor = feat.floor {
                parts.append(floor == 0 ? "Térreo" : "\(floor + 1)º Pav")
            }
            if let bId = feat.buildingId, !bId.isEmpty, bId != feat.id {
                parts.append(bId)
            }
            if let cat = feat.category, !cat.isEmpty {
                parts.append(localizedCategory(cat))
            }
            return parts
        }()

        return HStack(spacing: CampusSpacing.md) {
            CampusLeadingIcon(systemImage: iconName, size: 17, tint: highlightColor)

            VStack(alignment: .leading, spacing: 2) {
                Text(feat.name)
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))
                    .lineLimit(1)

                if !subtitleParts.isEmpty {
                    Text(subtitleParts.joined(separator: " · "))
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(1)
                }
            }

            Spacer(minLength: 6)

            if feat.isMock {
                Text("Esquemático")
                    .font(CampusTypography.font(size: 10, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(
                        Capsule(style: .continuous)
                            .fill(surface2Fill)
                    )
            }

            Image(systemName: "chevron.right")
                .font(CampusTheme.iconFont(size: 12, weight: .medium))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                .accessibilityHidden(true)
        }
        .padding(.horizontal, CampusSpacing.xs)
        .padding(.vertical, CampusSpacing.xs + 2)
        .frame(minHeight: minTouch)
        .contentShape(Rectangle())
    }

    private func localizedCategory(_ raw: String) -> String {
        CampusMapPresentationHelpers.localizeCategory(raw) ?? raw.capitalized
    }
}
