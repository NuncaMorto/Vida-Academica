import SwiftUI

// MARK: - Busca, Seletor de Campus e Filtros Rápidos do Mapa

internal struct CampusMapSearchAndFiltersView: View {
    @Bindable var bridge: CampusMapBridge
    let accentColor: Color
    let minTouch: CGFloat
    let highContrast: Bool
    @Binding var isResultsExpanded: Bool
    var onOpenBusSchedules: () -> Void = {}

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @FocusState private var isSearchFieldFocused: Bool
    @State private var isPoiFiltersSheetPresented: Bool = false

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var reduceMotion: Bool {
        appearance?.accessibility.reduceMotion ?? false
    }

    private var onPrimaryColor: Color {
        activePalette.onPrimary(for: colorScheme)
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
        VStack(alignment: .leading, spacing: 8) {
            searchAndCampusRow

            filterChipsRow

            if isResultsExpanded && hasActiveQueryOrFilter {
                searchResultsCard
            }
        }
        .sheet(isPresented: $isPoiFiltersSheetPresented) {
            poiFiltersSheet
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
    }

    // MARK: - Barra de Busca + Seletor de Campus

    private var searchAndCampusRow: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))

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
            .font(CampusTheme.font(size: 14, weight: .medium))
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
                    Image(systemName: "xmark.circle.fill")
                        .font(CampusTheme.iconFont(size: 16))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                }
                .buttonStyle(.plain)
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
                        .font(CampusTheme.font(size: 11, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))
                        .lineLimit(1)

                    Image(systemName: "chevron.down")
                        .font(CampusTheme.iconFont(size: 9, weight: .bold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .background(
                    Capsule(style: .continuous)
                        .fill(activePalette.surface2(for: colorScheme))
                )
                .contentShape(Capsule(style: .continuous))
            }
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Selecionar campus: \(activeCampusDisplayName)")
        }
        .padding(.leading, 14)
        .padding(.trailing, 10)
        .frame(minHeight: max(48, minTouch))
        .liquidGlassCapsule(selected: false, accent: accentColor, interactive: false, highContrast: highContrast)
    }

    // MARK: - 3 Chips Primários (Salas Livres, Ônibus, Filtros ▾) + Sheet de 6 POIs

    private var filterChipsRow: some View {
        let freeCount = bridge.floorOccupancySummary.freeCount
        let activePoiCount = bridge.activePoiFilter == nil ? 0 : 1
        let filterTitle = activePoiCount > 0 ? "Filtros (\(activePoiCount)) ▾" : "Filtros ▾"

        return CampusFilterBar(spacing: CampusSpacing.sm) {
            CampusFilterChip(
                title: freeCount > 0 ? "Salas livres (\(freeCount))" : "Salas livres",
                isSelected: bridge.isFreeRoomsModeEnabled,
                systemImage: bridge.isFreeRoomsModeEnabled ? "checkmark.circle.fill" : "door.left.hand.open"
            ) {
                if !bridge.isFreeRoomsModeEnabled {
                    bridge.clearSearchAndFilters()
                    bridge.clearSelection()
                    isResultsExpanded = false
                    isSearchFieldFocused = false
                }
                bridge.toggleFreeRoomsMode()
            }
            .accessibilityLabel("Alternar modo salas livres no andar atual")

            CampusFilterChip(
                title: "Ônibus",
                isSelected: false,
                systemImage: "bus.fill"
            ) {
                isSearchFieldFocused = false
                onOpenBusSchedules()
            }
            .accessibilityLabel("Consultar horários de ônibus")

            CampusFilterChip(
                title: filterTitle,
                isSelected: activePoiCount > 0,
                systemImage: "line.3.horizontal.decrease.circle"
            ) {
                isSearchFieldFocused = false
                isPoiFiltersSheetPresented = true
            }
            .accessibilityLabel(
                activePoiCount > 0
                    ? "Filtros do mapa, \(activePoiCount) categoria ativa: \(bridge.activePoiFilter?.title ?? "")"
                    : "Abrir filtros de pontos de interesse do mapa"
            )
        }
    }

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
                            .foregroundStyle(activePalette.highlight(for: colorScheme))
                            .minimumTouchTarget(minTouch)
                    }
                    .buttonStyle(.plain)
                }

                Spacer()

                LiquidGlassPrimaryButton(
                    tint: activePalette.primary(for: colorScheme),
                    foreground: onPrimaryColor,
                    minHeight: minTouch
                ) {
                    isPoiFiltersSheetPresented = false
                } label: {
                    Text("Concluir")
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .padding(.horizontal, CampusSpacing.xl)
                }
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

    // MARK: - Resultados Clicáveis

    private var searchResultsCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(
                    bridge.searchResults.isEmpty
                        ? "Nenhum resultado"
                        : (bridge.searchResults.count == 1
                            ? "1 resultado no mapa"
                            : "\(bridge.searchResults.count) resultados no mapa")
                )
                .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                Spacer()

                Button {
                    isResultsExpanded = false
                    isSearchFieldFocused = false
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(CampusTheme.iconFont(size: 16))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Recolher resultados")
            }

            if bridge.searchResults.isEmpty {
                Text("Tente buscar pelo código do prédio (ex.: ICEB, BSA, EM), número da sala ou categoria.")
                    .font(CampusTheme.font(size: 12, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            } else {
                ScrollView(.vertical, showsIndicators: true) {
                    LazyVStack(spacing: 6) {
                        ForEach(bridge.searchResults) { result in
                            Button {
                                bridge.selectSearchResult(result)
                                isResultsExpanded = false
                                isSearchFieldFocused = false
                            } label: {
                                searchResultRow(result)
                            }
                            .buttonStyle(.plain)
                            .campusHoverLift()
                        }
                    }
                }
                .frame(maxHeight: 230)
            }
        }
        .padding(12)
        .liquidGlassCard(cornerRadius: 18, tint: accentColor, interactive: false, highContrast: highContrast)
    }

    private func searchResultRow(_ result: CampusSearchResult) -> some View {
        let feat = result.feature
        let iconName: String = {
            if let poi = feat.poiType { return poi.systemImage }
            switch feat.layer {
            case .room: return "door.left.hand.closed"
            case .building: return "building.2.fill"
            case .campusZone: return "map.fill"
            case .parking: return "parkingsign.circle.fill"
            case .busRoute: return "bus.fill"
            default: return "mappin.circle.fill"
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

        return HStack(spacing: 10) {
            Image(systemName: iconName)
                .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                .foregroundStyle(accentColor)
                .frame(width: 28, height: 28)
                .background(
                    Circle()
                        .fill(accentColor.opacity(colorScheme == .dark ? 0.22 : 0.12))
                )

            VStack(alignment: .leading, spacing: 2) {
                Text(feat.name)
                    .font(CampusTheme.font(size: 14, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(1)

                if !subtitleParts.isEmpty {
                    Text(subtitleParts.joined(separator: " · "))
                        .font(CampusTheme.font(size: 11, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(1)
                }
            }

            Spacer(minLength: 6)

            if feat.isMock {
                Text("Esquemático")
                    .font(CampusTheme.font(size: 10, weight: .semibold))
                    .foregroundStyle(CampusTheme.weatherBadgeText(for: colorScheme))
                    .padding(.horizontal, 6)
                    .padding(.vertical, 3)
                    .background(Capsule().fill(CampusTheme.weatherBadgeBackground(for: colorScheme)))
            }

            Image(systemName: "chevron.right")
                .font(CampusTheme.iconFont(size: 11, weight: .bold))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .frame(minHeight: minTouch)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast).opacity(0.65))
        )
    }

    private func localizedCategory(_ raw: String) -> String {
        CampusMapPresentationHelpers.localizeCategory(raw) ?? raw.capitalized
    }
}
