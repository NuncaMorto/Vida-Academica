import SwiftUI

// MARK: - Sheet de Consulta Offline-First de Horários de Ônibus (Rodada 3 · Opção A)

internal struct CampusBusScheduleSheetView: View {
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion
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
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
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

    private var filteredLines: [BusLine] {
        guard let catalog else { return [] }
        return UfopBusScheduleCatalog.filterLines(
            lines: catalog.lines,
            query: searchQuery,
            categoryFilter: categoryFilter,
            favoriteIds: favoriteIds
        )
    }

    private var favoriteLines: [BusLine] {
        filteredLines.filter { favoriteIds.contains($0.id) }
    }

    private var regularLines: [BusLine] {
        filteredLines.filter { !favoriteIds.contains($0.id) }
    }

    private var refreshBannerItems: [CampusBannerItem] {
        guard let feedback = refreshFeedback else { return [] }
        return [
            CampusBannerItem(
                id: "bus-schedule-refresh-feedback",
                priority: feedback.isError ? .warning : .info,
                title: feedback.message,
                systemImage: feedback.isError ? "wifi.slash" : "checkmark.circle",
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
        .presentationCornerRadius(CampusRadius.sheet)
        .presentationDragIndicator(.visible)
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
        selectedDirectionIndex = 0
        selectedStopIndex = 0
        selectedLine = line
    }

    private func dayTypeSegmentTitle(_ day: BusDayType) -> String {
        switch day {
        case .weekday: return "Dias úteis"
        case .saturday: return "Sábado"
        case .sunday: return "Domingo"
        }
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

            CampusSegmentedControl(
                items: BusDayType.allCases,
                selectedItem: selectedDayType,
                label: dayTypeSegmentTitle,
                onSelect: { day in
                    selectedDayType = day
                }
            )

            if isLoadingCatalog {
                Spacer(minLength: CampusSpacing.xxl)
                ProgressView("Carregando horários...")
                    .frame(maxWidth: .infinity)
                Spacer(minLength: CampusSpacing.xxl)
            } else if catalog == nil {
                CampusBusEmptyStateCard(
                    icon: "bus",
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
                        ? "Abra uma linha e toque na estrela para fixar suas rotas mais usadas no topo."
                        : "Tente buscar pelo número da linha, bairro ou parada (ex.: Campus, Mariana, 100).",
                    showClearFilter: !searchQuery.isEmpty || categoryFilter != .all,
                    onClearFilters: {
                        searchQuery = ""
                        categoryFilter = .all
                    }
                )
                Spacer(minLength: 0)
            } else {
                ScrollView(.vertical, showsIndicators: true) {
                    VStack(alignment: .leading, spacing: CampusSpacing.xl) {
                        if !favoriteLines.isEmpty {
                            busLinesSection(title: "Favoritas", lines: favoriteLines)
                        }

                        if !regularLines.isEmpty && categoryFilter != .favorites {
                            busLinesSection(title: "Todas as linhas", lines: regularLines)
                        }
                    }
                    .padding(.top, CampusSpacing.xs)
                    .padding(.bottom, CampusSpacing.xxl)
                }
            }
        }
        .padding(.horizontal, CampusSpacing.lg)
        .padding(.top, CampusSpacing.md)
    }

    private func busLinesSection(title: String, lines: [BusLine]) -> some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            Text(title)
                .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .padding(.horizontal, CampusSpacing.xs)
                .accessibilityAddTraits(.isHeader)

            CampusGroupedList(spacing: CampusSpacing.md, showDividers: false) {
                ForEach(lines) { line in
                    CampusBusLineCardView(
                        line: line,
                        isFavorite: favoriteIds.contains(line.id),
                        selectedDayType: selectedDayType,
                        referenceDate: referenceDate,
                        onSelect: { openLine(line) }
                    )
                }
            }
        }
    }

    private var listHeader: some View {
        let closeVisualSize: CGFloat = largeTouchTargets ? 46 : 40
        return HStack(alignment: .center, spacing: CampusSpacing.sm) {
            Button {
                dismiss()
            } label: {
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 15, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .frame(width: closeVisualSize, height: closeVisualSize)
                    .background(
                        Circle()
                            .fill(activePalette.surface2(for: colorScheme))
                    )
                    .overlay {
                        if hc {
                            Circle()
                                .strokeBorder(
                                    CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activePalette),
                                    lineWidth: 1.5
                                )
                        }
                    }
                    .frame(minWidth: minTouch, minHeight: minTouch)
                    .contentShape(Rectangle())
            }
            .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
            .campusHoverLift()
            .accessibilityLabel("Fechar horários de ônibus")

            VStack(alignment: .leading, spacing: 2) {
                Text("Horários de ônibus")
                    .font(CampusTypography.titleLarge(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                    .lineLimit(1)
                    .accessibilityAddTraits(.isHeader)

                if let catalog {
                    Text("Atualizado em \(UfopBusScheduleCatalog.formatGeneratedAt(catalog.generatedAt))")
                        .font(CampusTypography.tabular(size: 12, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .lineLimit(1)
                } else {
                    Text("Ouro Preto · UFOP · Mariana")
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .lineLimit(1)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            if isRefreshing {
                ProgressView()
                    .controlSize(.small)
                    .frame(width: closeVisualSize, height: closeVisualSize)
                    .background(
                        Circle()
                            .fill(activePalette.surface2(for: colorScheme))
                    )
                    .frame(minWidth: minTouch, minHeight: minTouch)
                    .accessibilityLabel("Atualizando horários de ônibus")
            } else {
                CampusHeaderIconAction(
                    systemImage: "arrow.clockwise",
                    accessibilityLabel: "Atualizar horários de ônibus",
                    action: triggerRemoteRefresh
                )
            }
        }
    }

    private var searchBar: some View {
        let isFiltered = categoryFilter != .all
        let fieldFill = hc
            ? CampusTheme.cardBackground(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.65 : 0.58)
        let filterTint = activePalette.highlight(for: colorScheme)

        return HStack(spacing: CampusSpacing.sm) {
            Image(systemName: "magnifyingglass")
                .font(CampusTheme.iconFont(size: 15, weight: .regular))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                .accessibilityHidden(true)

            TextField("Buscar linha, bairro ou ponto", text: $searchQuery)
                .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .submitLabel(.search)

            if !searchQuery.isEmpty {
                Button {
                    searchQuery = ""
                } label: {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 13, weight: .medium))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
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
                    Image(systemName: "slider.horizontal.3")
                        .font(CampusTheme.iconFont(size: 15, weight: isFiltered ? .semibold : .regular))
                    if isFiltered {
                        Text(categoryFilter.title)
                            .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                            .lineLimit(1)
                    }
                }
                .foregroundStyle(filterTint)
                .padding(.horizontal, isFiltered ? 10 : 8)
                .padding(.vertical, 6)
                .background(
                    Group {
                        if isFiltered {
                            Capsule(style: .continuous)
                                .fill(activePalette.surface2(for: colorScheme))
                        } else {
                            Color.clear
                        }
                    }
                )
                .overlay(
                    Group {
                        if hc {
                            Capsule(style: .continuous)
                                .strokeBorder(
                                    CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activePalette),
                                    lineWidth: 1.5
                                )
                        } else if isFiltered {
                            Capsule(style: .continuous)
                                .strokeBorder(accentColor.opacity(0.30), lineWidth: 1)
                        }
                    }
                )
            }
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Filtrar linhas: \(categoryFilter.title)")
        }
        .padding(.leading, CampusSpacing.md)
        .padding(.trailing, 6)
        .frame(minHeight: max(CampusLimits.minTouchTarget, minTouch))
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                .fill(fieldFill)
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                .strokeBorder(
                    hc
                        ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activePalette)
                        : activePalette.outlineVariant(for: colorScheme).opacity(0.55),
                    lineWidth: hc ? 1.5 : 1
                )
        )
    }
}
