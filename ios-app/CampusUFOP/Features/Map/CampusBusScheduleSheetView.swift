import SwiftUI

// MARK: - Sheet de Consulta Offline-First de Horários de Ônibus

internal struct CampusBusScheduleSheetView: View {
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL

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

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? 48
    }

    private var accentColor: Color {
        activePalette.primary(for: colorScheme)
    }

    private var onPrimaryColor: Color {
        activePalette.onPrimary(for: colorScheme)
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

    var body: some View {
        ZStack {
            LiquidGlassBackdrop(accent: activePalette, highContrast: hc)

            Group {
                if let line = selectedLine {
                    lineDetailView(for: line)
                } else {
                    linesListView
                }
            }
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
        VStack(alignment: .leading, spacing: 12) {
            listHeader

            if let feedback = refreshFeedback {
                refreshFeedbackBanner(message: feedback.message, isError: feedback.isError)
            }

            searchBar

            categoryFilterStrip

            if isLoadingCatalog {
                Spacer(minLength: 24)
                ProgressView("Carregando horários...")
                    .frame(maxWidth: .infinity)
                Spacer(minLength: 24)
            } else if catalog == nil {
                emptyStateCard(
                    icon: "bus.fill",
                    title: "Horários indisponíveis no momento",
                    description: "Não foi possível carregar os horários salvos no dispositivo. Tente atualizar quando estiver conectado.",
                    showClearFilter: false
                )
                Spacer(minLength: 0)
            } else if filteredLines.isEmpty {
                emptyStateCard(
                    icon: categoryFilter == .favorites ? "star.slash" : "magnifyingglass",
                    title: categoryFilter == .favorites ? "Nenhuma linha favorita" : "Nenhuma linha encontrada",
                    description: categoryFilter == .favorites
                        ? "Toque na estrela de uma linha para fixar suas rotas mais usadas no topo."
                        : "Tente buscar pelo número da linha, bairro ou parada (ex.: Campus, Mariana, 26).",
                    showClearFilter: !searchQuery.isEmpty || categoryFilter != .all
                )
                Spacer(minLength: 0)
            } else {
                ScrollView(.vertical, showsIndicators: true) {
                    LazyVStack(spacing: 10) {
                        ForEach(filteredLines) { line in
                            busLineCard(line)
                        }
                    }
                    .padding(.bottom, 20)
                }
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 16)
    }

    private var listHeader: some View {
        HStack(alignment: .top, spacing: 10) {
            VStack(alignment: .leading, spacing: 4) {
                Text("Horários de Ônibus")
                    .font(CampusTheme.font(size: 22, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))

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
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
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

    private func refreshFeedbackBanner(message: String, isError: Bool) -> some View {
        let bannerTint = isError
            ? CampusSemanticColors.warningAmber(for: colorScheme)
            : accentColor

        return HStack(spacing: 8) {
            Image(systemName: isError ? "wifi.slash" : "checkmark.circle.fill")
                .font(CampusTheme.iconFont(size: 13, weight: .bold))
                .foregroundStyle(bannerTint)

            Text(message)
                .font(CampusTheme.font(size: 12, weight: .semibold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                .fixedSize(horizontal: false, vertical: true)

            Spacer(minLength: 4)

            Button {
                refreshFeedback = nil
            } label: {
                Image(systemName: "xmark.circle.fill")
                    .font(CampusTheme.iconFont(size: 15))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Fechar aviso de atualização")
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .liquidGlassCard(cornerRadius: 14, tint: bannerTint, interactive: false, highContrast: hc)
    }

    private var searchBar: some View {
        HStack(spacing: 8) {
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
        }
        .padding(.horizontal, 14)
        .frame(minHeight: max(48, minTouch))
        .liquidGlassCapsule(selected: false, accent: accentColor, interactive: false, highContrast: hc)
    }

    private var categoryFilterStrip: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(BusLineCategoryFilter.allCases) { filter in
                    let isSelected = categoryFilter == filter
                    Button {
                        categoryFilter = filter
                    } label: {
                        Text(filter.title)
                            .font(CampusTheme.font(size: 12.5, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                            .foregroundStyle(
                                isSelected
                                    ? onPrimaryColor
                                    : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
                            )
                            .padding(.horizontal, 14)
                            .padding(.vertical, 8)
                            .minimumTouchTarget(minTouch)
                            .liquidGlassCapsule(selected: isSelected, accent: accentColor, interactive: true, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                    .campusHoverLift()
                    .accessibilityAddTraits(isSelected ? .isSelected : [])
                }
            }
            .padding(.vertical, 2)
        }
    }

    private func busLineCard(_ line: BusLine) -> some View {
        let isFav = favoriteIds.contains(line.id)
        let preview = UfopBusScheduleCatalog.previewNextDeparture(for: line, date: referenceDate)

        return HStack(alignment: .center, spacing: 10) {
            Button {
                openLine(line)
            } label: {
                HStack(alignment: .center, spacing: 12) {
                    Text(line.code)
                        .font(CampusTheme.tabularFont(size: 16, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(onPrimaryColor)
                        .frame(width: 44, height: 44)
                        .background(
                            RoundedRectangle(cornerRadius: 13, style: .continuous)
                                .fill(accentColor)
                        )

                    VStack(alignment: .leading, spacing: 4) {
                        HStack(spacing: 6) {
                            Text(line.name)
                                .font(CampusTheme.font(size: 15, weight: .bold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)

                            if line.campusHighlight {
                                campusBadge
                            }
                        }

                        Text(line.operatorName)
                            .font(CampusTheme.font(size: 11.5, weight: .medium, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                        if let preview {
                            let countdown = UfopBusScheduleCatalog.formatCountdown(
                                minutes: preview.lookup.minutesUntil,
                                isTomorrow: preview.lookup.isTomorrow
                            )
                            HStack(spacing: 5) {
                                Image(systemName: "clock.fill")
                                    .font(CampusTheme.iconFont(size: 10.5, weight: .semibold))
                                    .foregroundStyle(accentColor)
                                Text("Próximo: \(preview.lookup.adjustedTime) (\(countdown)) · \(preview.directionLabel)")
                                    .font(CampusTheme.tabularFont(size: 11.5, weight: .semibold, boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                                    .lineLimit(1)
                            }
                        } else {
                            Text("Sem atendimento hoje")
                                .font(CampusTheme.font(size: 11.5, weight: .semibold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                        }
                    }

                    Spacer(minLength: 4)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .frame(minHeight: minTouch)
            .accessibilityLabel("Linha \(line.code) \(line.name)")
            .accessibilityHint("Toque para ver horários, paradas e estimativas")

            Button {
                toggleFavorite(line.id)
            } label: {
                Image(systemName: isFav ? "star.fill" : "star")
                    .font(CampusTheme.iconFont(size: 17, weight: .semibold))
                    .foregroundStyle(
                        isFav
                            ? CampusSemanticColors.warningAmber(for: colorScheme)
                            : CampusTheme.mutedText(for: colorScheme, highContrast: hc)
                    )
                    .frame(width: 40, height: 40)
                    .minimumTouchTarget(minTouch)
            }
            .buttonStyle(.plain)
            .campusHoverLift()
            .accessibilityLabel(isFav ? "Remover linha \(line.code) dos favoritos" : "Favoritar linha \(line.code)")
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .liquidGlassCard(cornerRadius: 20, tint: accentColor, interactive: true, highContrast: hc)
    }

    private var campusBadge: some View {
        HStack(spacing: 3) {
            Image(systemName: "building.columns.fill")
                .font(CampusTheme.iconFont(size: 9.5, weight: .bold))
            Text("Campus")
                .font(CampusTheme.font(size: 10, weight: .bold, boldBoost: boldBoost))
        }
        .foregroundStyle(CampusTheme.accessibleTextColor(accentColor, scheme: colorScheme, accent: activePalette))
        .padding(.horizontal, 7)
        .padding(.vertical, 3)
        .background(
            Capsule(style: .continuous)
                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: activePalette))
        )
    }

    private func emptyStateCard(
        icon: String,
        title: String,
        description: String,
        showClearFilter: Bool
    ) -> some View {
        VStack(spacing: 10) {
            Image(systemName: icon)
                .font(CampusTheme.iconFont(size: 28, weight: .semibold))
                .foregroundStyle(accentColor)

            Text(title)
                .font(CampusTheme.font(size: 16, weight: .bold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))

            Text(description)
                .font(CampusTheme.font(size: 13, weight: .medium, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .multilineTextAlignment(.center)

            if showClearFilter {
                Button {
                    searchQuery = ""
                    categoryFilter = .all
                } label: {
                    Text("Limpar filtros")
                        .font(CampusTheme.font(size: 13, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(onPrimaryColor)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 9)
                        .minimumTouchTarget(minTouch)
                        .liquidGlassCapsule(selected: true, accent: accentColor, interactive: true, highContrast: hc)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(24)
        .frame(maxWidth: .infinity)
        .liquidGlassCard(cornerRadius: 22, tint: accentColor, interactive: false, highContrast: hc)
    }

    // MARK: - Visão 2: Detalhe da Linha

    private func lineDetailView(for line: BusLine) -> some View {
        let isFav = favoriteIds.contains(line.id)
        let daySchedule = line.dayGroups.schedule(for: selectedDayType)
        let safeDirIdx = daySchedule.directions.indices.contains(selectedDirectionIndex) ? selectedDirectionIndex : 0
        let activeDirection = daySchedule.directions.isEmpty ? nil : daySchedule.directions[safeDirIdx]
        let stops = activeDirection?.stops ?? []
        let safeStopIdx = stops.indices.contains(selectedStopIndex) ? selectedStopIndex : 0
        let activeStop = stops.isEmpty ? nil : stops[safeStopIdx]
        let activeOffset = activeStop?.offsetMinutes ?? 0

        return VStack(alignment: .leading, spacing: 12) {
            detailTopBar(line: line, isFav: isFav)

            ScrollView(.vertical, showsIndicators: true) {
                VStack(alignment: .leading, spacing: 14) {
                    detailLineHeader(line: line)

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

                        departuresGridSection(
                            direction: direction,
                            offsetMinutes: activeOffset
                        )

                        legendAndNotesSection(line: line, direction: direction, offsetMinutes: activeOffset)
                    }

                    if !line.notices.isEmpty && (!daySchedule.available || activeDirection == nil) {
                        lineNoticesCard(notices: line.notices)
                    }
                }
                .padding(.bottom, 24)
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 16)
    }

    private func detailTopBar(line: BusLine, isFav: Bool) -> some View {
        HStack(spacing: 8) {
            Button {
                selectedLine = nil
            } label: {
                HStack(spacing: 5) {
                    Image(systemName: "chevron.left")
                        .font(CampusTheme.iconFont(size: 13, weight: .bold))
                    Text("Linhas")
                        .font(CampusTheme.font(size: 13, weight: .bold, boldBoost: boldBoost))
                }
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .minimumTouchTarget(minTouch)
                .liquidGlassCapsule(selected: false, accent: accentColor, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .campusHoverLift()
            .accessibilityLabel("Voltar para a lista de linhas")

            Spacer(minLength: 4)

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
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .minimumTouchTarget(minTouch)
                    .liquidGlassCapsule(selected: false, accent: accentColor, interactive: true, highContrast: hc)
                }
                .buttonStyle(.plain)
                .campusHoverLift()
                .accessibilityLabel("Abrir fonte oficial da linha \(line.code)")
            }

            Button {
                toggleFavorite(line.id)
            } label: {
                Image(systemName: isFav ? "star.fill" : "star")
                    .font(CampusTheme.iconFont(size: 16, weight: .bold))
                    .foregroundStyle(
                        isFav
                            ? CampusSemanticColors.warningAmber(for: colorScheme)
                            : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
                    )
                    .frame(width: 40, height: 40)
                    .minimumTouchTarget(minTouch)
                    .liquidGlassCapsule(selected: false, accent: accentColor, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .campusHoverLift()
            .accessibilityLabel(isFav ? "Remover linha dos favoritos" : "Favoritar linha")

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

    private func detailLineHeader(line: BusLine) -> some View {
        HStack(alignment: .center, spacing: 12) {
            Text(line.code)
                .font(CampusTheme.tabularFont(size: 18, weight: .bold, boldBoost: boldBoost))
                .foregroundStyle(onPrimaryColor)
                .frame(width: 48, height: 48)
                .background(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(accentColor)
                )

            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(line.name)
                        .font(CampusTheme.font(size: 18, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                        .fixedSize(horizontal: false, vertical: true)

                    if line.campusHighlight {
                        campusBadge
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
        HStack(spacing: 8) {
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
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "calendar.badge.exclamationmark")
                .font(CampusTheme.iconFont(size: 18, weight: .bold))
                .foregroundStyle(accentColor)

            VStack(alignment: .leading, spacing: 4) {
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
        .padding(14)
        .liquidGlassCard(cornerRadius: 18, tint: accentColor, interactive: false, highContrast: hc)
    }

    private func directionSelectorCard(directions: [BusDirectionSchedule], activeIndex: Int) -> some View {
        let current = directions[activeIndex]
        return VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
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
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .minimumTouchTarget(minTouch)
                        .liquidGlassCapsule(selected: true, accent: accentColor, interactive: true, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                    .campusHoverLift()
                    .accessibilityLabel("Inverter sentido da linha")
                }
            }

            if directions.count > 1 {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(Array(directions.enumerated()), id: \.element.id) { index, dir in
                            let isSelected = index == activeIndex
                            Button {
                                selectedDirectionIndex = index
                                selectedStopIndex = 0
                            } label: {
                                Text(dir.label)
                                    .font(CampusTheme.font(size: 12, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                                    .foregroundStyle(
                                        isSelected
                                            ? onPrimaryColor
                                            : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
                                    )
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 7)
                                    .minimumTouchTarget(minTouch)
                                    .liquidGlassCapsule(selected: isSelected, accent: accentColor, interactive: true, highContrast: hc)
                            }
                            .buttonStyle(.plain)
                            .campusHoverLift()
                        }
                    }
                }
            }
        }
        .padding(14)
        .liquidGlassCard(cornerRadius: 18, tint: accentColor, interactive: false, highContrast: hc)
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

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(Array(stops.enumerated()), id: \.element.id) { index, stop in
                        let isSelected = index == activeIndex
                        let chipTitle = stop.offsetMinutes == 0
                            ? "\(stop.name) (Saída)"
                            : "\(stop.name) (+\(stop.offsetMinutes) min)"
                        Button {
                            selectedStopIndex = index
                        } label: {
                            Text(chipTitle)
                                .font(CampusTheme.tabularFont(size: 12, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                                .foregroundStyle(
                                    isSelected
                                        ? onPrimaryColor
                                        : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
                                )
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .minimumTouchTarget(minTouch)
                                .liquidGlassCapsule(selected: isSelected, accent: accentColor, interactive: true, highContrast: hc)
                        }
                        .buttonStyle(.plain)
                        .campusHoverLift()
                        .accessibilityAddTraits(isSelected ? .isSelected : [])
                    }
                }
                .padding(.vertical, 2)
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
                    HStack(alignment: .center, spacing: 8) {
                        Text("Próximo horário")
                            .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.accessibleTextColor(accentColor, scheme: colorScheme, accent: activePalette))

                        Spacer()

                        Text(countdown)
                            .font(CampusTheme.tabularFont(size: 11.5, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(onPrimaryColor)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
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
        return HStack(alignment: .top, spacing: 8) {
            Image(systemName: "clock.badge.questionmark")
                .font(CampusTheme.iconFont(size: 14, weight: .bold))
                .foregroundStyle(infoTint)

            Text("Horários com ~ são estimados para \(stop.name) (+\(stop.offsetMinutes) min após a saída no terminal) e variam conforme trânsito e paradas.")
                .font(CampusTheme.font(size: 12, weight: .medium, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .liquidGlassCard(cornerRadius: 14, tint: infoTint, interactive: false, highContrast: hc)
    }

    private func departuresGridSection(
        direction: BusDirectionSchedule,
        offsetMinutes: Int
    ) -> some View {
        let nowMins = UfopBusScheduleCatalog.currentMinutesOfDay(date: referenceDate)
        let nextLookup = UfopBusScheduleCatalog.findNextDeparture(
            departures: direction.departures,
            nowMinutes: nowMins,
            offsetMinutes: offsetMinutes
        )
        let rows = stride(from: 0, to: direction.departures.count, by: 4).map { startIndex in
            Array(direction.departures[startIndex..<min(startIndex + 4, direction.departures.count)])
        }

        return VStack(alignment: .leading, spacing: 8) {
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

            LazyVStack(spacing: 8) {
                ForEach(Array(rows.enumerated()), id: \.offset) { _, rowItems in
                    HStack(spacing: 8) {
                        ForEach(rowItems) { dep in
                            departureGridCell(
                                departure: dep,
                                offsetMinutes: offsetMinutes,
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
        offsetMinutes: Int,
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
        .padding(.horizontal, 4)
        .padding(.vertical, 6)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(cellBackground)
        )
        .overlay {
            if hc || isNext {
                RoundedRectangle(cornerRadius: 12, style: .continuous)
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
    private func legendAndNotesSection(
        line: BusLine,
        direction: BusDirectionSchedule,
        offsetMinutes: Int
    ) -> some View {
        let hasInTransit = direction.departures.contains { $0.inTransit }
        let notedGroups = groupedDepartureNotes(for: direction.departures, offsetMinutes: offsetMinutes)

        if !line.notices.isEmpty {
            lineNoticesCard(notices: line.notices)
        }

        if hasInTransit || !notedGroups.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                Text("Legenda e observações")
                    .font(CampusTheme.font(size: 13.5, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))

                if hasInTransit {
                    HStack(alignment: .top, spacing: 6) {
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
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .liquidGlassCard(cornerRadius: 18, tint: accentColor, interactive: false, highContrast: hc)
        }
    }

    private func lineNoticesCard(notices: [String]) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Avisos da linha")
                .font(CampusTheme.font(size: 13.5, weight: .bold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))

            ForEach(notices, id: \.self) { notice in
                HStack(alignment: .top, spacing: 6) {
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
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .liquidGlassCard(cornerRadius: 18, tint: accentColor, interactive: false, highContrast: hc)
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
