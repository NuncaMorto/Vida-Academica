import SwiftUI

// MARK: - Sheet de Consulta Offline-First de Horários de Ônibus

internal struct CampusBusScheduleSheetView: View {
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.dismiss) private var dismiss

    @State private var catalog: BusScheduleCatalog?
    @State private var isLoadingCatalog: Bool = true
    @State private var isRefreshing: Bool = false
    @State private var refreshFeedback: (message: String, isError: Bool)?
    @State private var searchQuery: String = ""
    @State private var categoryFilter: BusLineCategoryFilter = .all
    @State private var favoriteIds: Set<String> = UfopBusScheduleCatalog.loadFavoriteLineIds()

    @State private var selectedLine: BusLine?
    @State private var selectedDayType: BusDayType = UfopBusScheduleCatalog.resolveDefaultDayType()
    @State private var selectedDirectionIndex: Int = 0
    @State private var selectedStopIndex: Int = 0
    @State private var referenceDate: Date = Date()

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var reduceMotion: Bool {
        appearance?.accessibility.reduceMotion ?? false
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

    private var filteredLines: [BusLine] {
        guard let catalog else { return [] }
        return UfopBusScheduleCatalog.filterLines(
            lines: catalog.lines,
            query: searchQuery,
            categoryFilter: categoryFilter,
            favoriteIds: favoriteIds
        )
    }

    private var refreshBannerItems: [CampusBannerItem] {
        guard let feedback = refreshFeedback else { return [] }
        return [
            CampusBannerItem(
                id: "bus-schedule-refresh-feedback",
                priority: feedback.isError ? .warning : .info,
                title: feedback.message,
                systemImage: feedback.isError ? "wifi.slash" : "checkmark.circle.fill",
                dismissible: true
            )
        ]
    }

    var body: some View {
        ZStack {
            LiquidGlassBackdrop(accent: activePalette, highContrast: hc)

            ZStack {
                if let line = selectedLine {
                    CampusBusStopDetailView(
                        line: line,
                        selectedDayType: $selectedDayType,
                        selectedDirectionIndex: $selectedDirectionIndex,
                        selectedStopIndex: $selectedStopIndex,
                        referenceDate: referenceDate,
                        isFavorite: favoriteIds.contains(line.id),
                        onBack: {
                            withAnimation(CampusMotion.spatialGentle(reduceMotion)) {
                                selectedLine = nil
                            }
                        },
                        onToggleFavorite: { toggleFavorite(line.id) },
                        onClose: { dismiss() }
                    )
                    .transition(CampusMotion.hierarchicalPushTransition(reduceMotion))
                } else {
                    linesListView
                        .transition(reduceMotion ? .identity : .opacity)
                }
            }
            .animation(CampusMotion.spatialGentle(reduceMotion), value: selectedLine?.id)
            .campusReadableWidth(860)
        }
        .task {
            loadInitialCatalog()
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(30))
                if !Task.isCancelled {
                    referenceDate = Date()
                }
            }
        }
    }

    // MARK: - Ações de Dados

    private func loadInitialCatalog() {
        isLoadingCatalog = true
        favoriteIds = UfopBusScheduleCatalog.loadFavoriteLineIds()
        if let loaded = UfopBusScheduleCatalog.loadCatalog() {
            catalog = loaded.catalog
        }
        isLoadingCatalog = false
    }

    private func triggerRemoteRefresh() {
        guard !isRefreshing else { return }
        isRefreshing = true
        refreshFeedback = nil

        Task {
            let result = await UfopBusScheduleCatalog.refreshFromRemote()
            await MainActor.run {
                isRefreshing = false
                referenceDate = Date()
                switch result {
                case .updated(let updatedCatalog):
                    catalog = updatedCatalog
                    syncSelectedLine(from: updatedCatalog)
                    refreshFeedback = ("Horários atualizados com sucesso.", false)
                case .alreadyUpToDate(let currentCatalog):
                    catalog = currentCatalog
                    syncSelectedLine(from: currentCatalog)
                    refreshFeedback = ("Você já está com os horários mais recentes.", false)
                case .failed(let message):
                    refreshFeedback = (message, true)
                }
            }
        }
    }

    private func syncSelectedLine(from updatedCatalog: BusScheduleCatalog) {
        guard let current = selectedLine else { return }
        if let matched = updatedCatalog.lines.first(where: { $0.id == current.id }) {
            selectedLine = matched
        }
    }

    private func toggleFavorite(_ lineId: String) {
        favoriteIds = UfopBusScheduleCatalog.toggleFavorite(lineId: lineId)
    }

    private func openLine(_ line: BusLine) {
        selectedDayType = UfopBusScheduleCatalog.resolveDefaultDayType(date: referenceDate)
        selectedDirectionIndex = 0
        selectedStopIndex = 0
        selectedLine = line
    }

    // MARK: - Visão 1: Lista de Linhas

    private var linesListView: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            listHeader

            if !refreshBannerItems.isEmpty {
                CampusBannerHost(
                    items: refreshBannerItems,
                    onDismiss: { _ in refreshFeedback = nil }
                )
            }

            searchBar

            if isLoadingCatalog {
                Spacer(minLength: CampusSpacing.xxl)
                ProgressView("Carregando horários...")
                    .frame(maxWidth: .infinity)
                Spacer(minLength: CampusSpacing.xxl)
            } else if catalog == nil {
                CampusBusEmptyStateCard(
                    icon: "bus.fill",
                    title: "Horários indisponíveis no momento",
                    description: "Não foi possível carregar os horários salvos no dispositivo. Tente atualizar quando estiver conectado.",
                    showClearFilter: false,
                    onClearFilters: {}
                )
                Spacer(minLength: 0)
            } else if filteredLines.isEmpty {
                CampusBusEmptyStateCard(
                    icon: categoryFilter == .favorites ? "star.slash" : "magnifyingglass",
                    title: categoryFilter == .favorites ? "Nenhuma linha favorita" : "Nenhuma linha encontrada",
                    description: categoryFilter == .favorites
                        ? "Toque na estrela de uma linha para fixar suas rotas mais usadas no topo."
                        : "Tente buscar pelo número da linha, bairro ou parada (ex.: Campus, Mariana, 26).",
                    showClearFilter: !searchQuery.isEmpty || categoryFilter != .all,
                    onClearFilters: {
                        searchQuery = ""
                        categoryFilter = .all
                    }
                )
                Spacer(minLength: 0)
            } else {
                ScrollView(.vertical, showsIndicators: true) {
                    LazyVStack(spacing: CampusSpacing.sm + 2) {
                        ForEach(filteredLines) { line in
                            CampusBusLineCardView(
                                line: line,
                                isFavorite: favoriteIds.contains(line.id),
                                referenceDate: referenceDate,
                                onSelect: { openLine(line) },
                                onToggleFavorite: { toggleFavorite(line.id) }
                            )
                        }
                    }
                    .padding(.bottom, CampusSpacing.xl)
                }
            }
        }
        .padding(.horizontal, CampusSpacing.lg)
        .padding(.top, CampusSpacing.lg)
    }

    private var listHeader: some View {
        HStack(alignment: .top, spacing: CampusSpacing.md - 2) {
            VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                Text("Horários de Ônibus")
                    .font(CampusTheme.font(size: 22, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    .accessibilityAddTraits(.isHeader)

                if let catalog {
                    Text("Ouro Preto · UFOP · Mariana · Atualizado em \(UfopBusScheduleCatalog.formatGeneratedAt(catalog.generatedAt))")
                        .font(CampusTheme.tabularFont(size: 12, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .fixedSize(horizontal: false, vertical: true)
                } else {
                    Text("Ouro Preto · UFOP · Mariana")
                        .font(CampusTheme.font(size: 12, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                }
            }

            Spacer(minLength: 6)

            Button {
                triggerRemoteRefresh()
            } label: {
                HStack(spacing: 5) {
                    if isRefreshing {
                        ProgressView()
                            .controlSize(.mini)
                    } else {
                        Image(systemName: "arrow.clockwise")
                            .font(CampusTheme.iconFont(size: 12, weight: .bold))
                    }
                    Text(isRefreshing ? "Atualizando" : "Atualizar")
                        .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                }
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                .padding(.horizontal, CampusSpacing.md)
                .padding(.vertical, CampusSpacing.sm)
                .minimumTouchTarget(minTouch)
                .liquidGlassCapsule(selected: false, accent: accentColor, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .disabled(isRefreshing)
            .campusHoverLift()
            .accessibilityLabel("Atualizar horários de ônibus")

            Button {
                dismiss()
            } label: {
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

    private var searchBar: some View {
        let isFiltered = categoryFilter != .all
        return HStack(spacing: CampusSpacing.sm) {
            Image(systemName: "magnifyingglass")
                .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))

            TextField("Buscar linha, bairro ou ponto (ex.: Campus, 26)", text: $searchQuery)
                .font(CampusTheme.font(size: 14, weight: .medium, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .submitLabel(.search)

            if !searchQuery.isEmpty {
                Button {
                    searchQuery = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(CampusTheme.iconFont(size: 16))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Limpar busca de linhas")
            }

            Menu {
                ForEach(BusLineCategoryFilter.allCases) { filter in
                    Button {
                        categoryFilter = filter
                    } label: {
                        if categoryFilter == filter {
                            Label(filter.title, systemImage: "checkmark")
                        } else {
                            Text(filter.title)
                        }
                    }
                }
            } label: {
                HStack(spacing: 4) {
                    Image(systemName: isFiltered ? "line.3.horizontal.decrease.circle.fill" : "line.3.horizontal.decrease.circle")
                        .font(CampusTheme.iconFont(size: 12, weight: .bold))
                    Text(isFiltered ? categoryFilter.title : "Filtrar")
                        .font(CampusTheme.font(size: 11, weight: .bold, boldBoost: boldBoost))
                        .lineLimit(1)
                    Image(systemName: "chevron.down")
                        .font(CampusTheme.iconFont(size: 9, weight: .bold))
                }
                .foregroundStyle(
                    isFiltered
                        ? activePalette.onPrimary(for: colorScheme)
                        : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
                )
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .background(
                    Capsule(style: .continuous)
                        .fill(isFiltered ? accentColor : activePalette.surface2(for: colorScheme))
                )
                .contentShape(Capsule(style: .continuous))
            }
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Filtrar linhas: \(categoryFilter.title)")
        }
        .padding(.leading, CampusSpacing.md + 2)
        .padding(.trailing, CampusSpacing.sm)
        .frame(minHeight: max(CampusLimits.minTouchTarget, minTouch))
        .liquidGlassCapsule(selected: false, accent: accentColor, interactive: false, highContrast: hc)
    }
}
