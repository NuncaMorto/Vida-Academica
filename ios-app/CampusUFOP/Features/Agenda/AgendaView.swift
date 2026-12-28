import SwiftUI

public struct AgendaView: View {
    @Bindable public var viewModel: AgendaViewModel
    public let onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)?
    public let onOpenUrgentDeadlines: (() -> Void)?
    private var externalScrollAnchor: Binding<String?>?

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    @State private var commitmentToDelete: AgendaTimelineItem?
    @State private var isMonthCalendarExpanded: Bool = false
    @State private var dismissedBannerIds: Set<String> = []
    @State private var fallbackScrollAnchor: String? = nil
    @State private var weekStripBottomY: CGFloat = 148
    @State private var cachedMonthKey: String = ""
    @State private var cachedMonthCells: [AgendaMonthGridCell] = []

    public init(
        viewModel: AgendaViewModel,
        onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)? = nil,
        onOpenUrgentDeadlines: (() -> Void)? = nil,
        scrollAnchor: Binding<String?>? = nil
    ) {
        self.viewModel = viewModel
        self.onOpenLocationInMap = onOpenLocationInMap
        self.onOpenUrgentDeadlines = onOpenUrgentDeadlines
        self.externalScrollAnchor = scrollAnchor
    }

    private var activeScrollAnchorBinding: Binding<String?> {
        externalScrollAnchor ?? $fallbackScrollAnchor
    }

    private var isRegular: Bool {
        horizontalSizeClass == .regular
    }

    private var accent: Color {
        (appearance?.accentColor ?? .red).primary(for: colorScheme)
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

    public var body: some View {
        let overview = viewModel.overview
        let activeCampus = viewModel.activeCampus
        let spotlight = viewModel.store.currentOrNextClassInfo()
        let termBanner = viewModel.store.academicTermBanner(for: overview.selectedDateIso)

        NavigationStack {
            ZStack(alignment: .top) {
                LiquidGlassBackdrop(accent: appearance?.accentColor ?? .red, highContrast: hc)

                ScrollView(.vertical, showsIndicators: false) {
                    if isRegular {
                        HStack(alignment: .top, spacing: 22) {
                            VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                                headerSection(activeCampus: activeCampus, overview: overview, termBanner: termBanner)
                                    .guidedTourTarget(.todayHeader)
                                    .id("agenda_header")

                                weekStripCard(overview: overview, termBanner: termBanner)
                                    .id("agenda_week_strip")

                                agendaBannerHost(overview: overview, spotlight: spotlight, termBanner: termBanner)
                                    .id("agenda_banners")

                                urgentDeadlinesRadarSection
                                    .id("agenda_urgent_deadlines")
                            }
                            .frame(width: 380)

                            VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                                dayHeaderSection(overview: overview)
                                    .id("agenda_day_summary")

                                timelineSection(items: overview.timelineItems, spotlight: spotlight, selectedDateIso: overview.selectedDateIso)
                                    .id("agenda_timeline")
                            }
                            .frame(maxWidth: .infinity, alignment: .topLeading)
                        }
                        .scrollTargetLayout()
                        .padding(.horizontal, CampusSpacing.xxl)
                        .padding(.top, CampusSpacing.lg)
                        .padding(.bottom, 32)
                        .campusReadableWidth(1160)
                    } else {
                        LazyVStack(alignment: .leading, spacing: CampusSpacing.lg) {
                            headerSection(activeCampus: activeCampus, overview: overview, termBanner: termBanner)
                                .guidedTourTarget(.todayHeader)
                                .id("agenda_header")

                            weekStripCard(overview: overview, termBanner: termBanner)
                                .id("agenda_week_strip")

                            agendaBannerHost(overview: overview, spotlight: spotlight, termBanner: termBanner)
                                .id("agenda_banners")

                            urgentDeadlinesRadarSection
                                .id("agenda_urgent_deadlines")

                            dayHeaderSection(overview: overview)
                                .id("agenda_day_summary")

                            timelineSection(items: overview.timelineItems, spotlight: spotlight, selectedDateIso: overview.selectedDateIso)
                        }
                        .scrollTargetLayout()
                        .padding(.horizontal, CampusSpacing.lg)
                        .padding(.top, CampusSpacing.md)
                        .padding(.bottom, 108)
                    }
                }
                .scrollPosition(id: activeScrollAnchorBinding)

                monthCalendarOverlayLayer(overview: overview, termBanner: termBanner)
            }
            .coordinateSpace(name: "agendaRoot")
            .onAppear {
                refreshCachedMonthCellsIfNeeded(for: overview.selectedDateIso)
            }
            .onChange(of: overview.selectedDateIso) { _, newIso in
                refreshCachedMonthCellsIfNeeded(for: newIso)
            }
            #if os(iOS)
            .navigationBarHidden(true)
            #endif
            .sheet(item: $viewModel.activeCheckInDetail) { detail in
                let isEad = viewModel.store.isCourseEad(detail.disciplineId) || CampusStore.isEadText(detail.location)
                ClassCheckInSheetView(
                    detail: detail,
                    onSave: { status, colorKey in
                        viewModel.saveCheckIn(
                            agendaItemId: detail.agendaItemId,
                            status: status,
                            colorKey: colorKey
                        )
                    },
                    onCancel: {
                        viewModel.dismissCheckInSheet()
                    },
                    onOpenLocationInMap: (!isEad && onOpenLocationInMap != nil) ? {
                        let req = meetingRequest(for: detail)
                        viewModel.dismissCheckInSheet()
                        onOpenLocationInMap?(req)
                    } : nil
                )
                .presentationDetents([.large, .fraction(0.88)])
                .presentationDragIndicator(.visible)
                .presentationCornerRadius(30)
            }
            .sheet(isPresented: $viewModel.isAddCommitmentPresented) {
                AddCommitmentSheetView(
                    selectedDateLabel: overview.fullDateHeader,
                    activeCampus: activeCampus,
                    onSave: { title, description, startTime, endTime, location in
                        applyAgendaAnimation {
                            viewModel.addCommitment(
                                title: title,
                                description: description,
                                startTime: startTime,
                                endTime: endTime,
                                location: location,
                                weatherTempC: activeCampus.weatherTempC
                            )
                        }
                    },
                    onCancel: {
                        viewModel.dismissAddCommitmentSheet()
                    }
                )
                .presentationDetents([.large, .fraction(0.86)])
                .presentationDragIndicator(.visible)
                .presentationCornerRadius(30)
            }
            .confirmationDialog(
                "Excluir compromisso?",
                isPresented: Binding(
                    get: { commitmentToDelete != nil },
                    set: { if !$0 { commitmentToDelete = nil } }
                ),
                titleVisibility: .visible,
                presenting: commitmentToDelete
            ) { item in
                Button("Excluir compromisso", role: .destructive) {
                    applyAgendaAnimation {
                        viewModel.deleteCommitment(id: item.id)
                    }
                    commitmentToDelete = nil
                }
                Button("Cancelar", role: .cancel) {
                    commitmentToDelete = nil
                }
            } message: { item in
                Text("Deseja remover '\(item.title)' da sua agenda?")
            }
        }
    }

    // MARK: Header

    private func agendaSubtitle(overview: AgendaDayOverview, termBanner: AcademicTermBannerInfo) -> String {
        if termBanner.title.lowercased().hasPrefix("semestre") {
            return termBanner.title
        }
        return "\(overview.semesterTag) · \(termBanner.title)"
    }

    private func headerSection(
        activeCampus: UfopCampusInfo,
        overview: AgendaDayOverview,
        termBanner: AcademicTermBannerInfo
    ) -> some View {
        CampusPageHeader(
            title: "Hoje",
            subtitle: agendaSubtitle(overview: overview, termBanner: termBanner)
        ) {
            campusWeatherPill(activeCampus: activeCampus)
        }
    }

    private func campusWeatherPill(activeCampus: UfopCampusInfo) -> some View {
        let accentObj = appearance?.accentColor ?? .red
        return Menu {
            ForEach(viewModel.campuses) { campus in
                Button {
                    applyAgendaAnimation {
                        viewModel.setActiveCampus(campus.id)
                    }
                } label: {
                    HStack {
                        Text("\(campus.fullLabel) · \(campus.weatherTempC) °C")
                        if campus.id == activeCampus.id {
                            Image(systemName: "checkmark")
                        }
                    }
                }
            }
        } label: {
            HStack(spacing: CampusSpacing.xs + 1) {
                Image(systemName: "mappin.and.ellipse")
                    .font(CampusTheme.iconFont(size: 11, weight: .bold))
                    .foregroundStyle(CampusTheme.weatherBadgeText(for: colorScheme, accent: accentObj))

                Text("\(activeCampus.city) · \(activeCampus.weatherTempC)°C")
                    .font(CampusTheme.tabularFont(size: 12, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.weatherBadgeText(for: colorScheme, accent: accentObj))
                    .lineLimit(1)
            }
            .padding(.horizontal, CampusSpacing.md)
            .padding(.vertical, CampusSpacing.xs + 2)
            .background(
                Capsule(style: .continuous)
                    .fill(CampusTheme.weatherBadgeBackground(for: colorScheme, accent: accentObj))
            )
            .overlay {
                if hc {
                    Capsule(style: .continuous)
                        .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                }
            }
        }
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("Campus ativo: \(activeCampus.fullLabel), \(activeCampus.weatherTempC) graus")
    }

    // MARK: 7-Day Full-Width Week Strip + Expandable Month Calendar

    private func weekStripCard(overview: AgendaDayOverview, termBanner: AcademicTermBannerInfo) -> some View {
        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            HStack(alignment: .center, spacing: CampusSpacing.sm) {
                Button {
                    applyAgendaAnimation {
                        isMonthCalendarExpanded.toggle()
                    }
                } label: {
                    HStack(spacing: CampusSpacing.xs + 2) {
                        Text(overview.monthLabel)
                            .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .lineLimit(1)

                        CampusAccordionChevronCapsule(
                            isExpanded: isMonthCalendarExpanded,
                            reduceMotion: reduceMotion
                        )
                    }
                    .frame(minHeight: minTouch)
                }
                .buttonStyle(ChevronCapsuleAccordionButtonStyle())
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(.isHeader)
                .accessibilityLabel("Calendário mensal de \(overview.monthLabel)")
                .accessibilityValue(isMonthCalendarExpanded ? "Expandido" : "Recolhido")
                .accessibilityHint(isMonthCalendarExpanded ? "Toque para recolher" : "Toque para expandir")

                LiquidGlassGroup(spacing: CampusSpacing.xs) {
                    HStack(spacing: CampusSpacing.xs) {
                        Button {
                            applyAgendaAnimation { viewModel.store.shiftAgendaWeek(by: -1) }
                        } label: {
                            Image(systemName: "chevron.left")
                                .font(CampusTheme.iconFont(size: 12, weight: .bold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                .frame(width: 32, height: 32)
                                .liquidGlassCapsule(selected: false, accent: accent, highContrast: hc)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel("Semana anterior")

                        Button {
                            applyAgendaAnimation { viewModel.store.shiftAgendaWeek(by: 1) }
                        } label: {
                            Image(systemName: "chevron.right")
                                .font(CampusTheme.iconFont(size: 12, weight: .bold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                .frame(width: 32, height: 32)
                                .liquidGlassCapsule(selected: false, accent: accent, highContrast: hc)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel("Próxima semana")
                    }
                }

                Spacer()

                Button {
                    applyAgendaAnimation {
                        viewModel.store.jumpAgendaToToday()
                    }
                } label: {
                    Text("Hoje")
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.accessibleTextColor(accent, scheme: colorScheme, accent: appearance?.accentColor ?? .red))
                        .padding(.horizontal, CampusSpacing.md)
                        .padding(.vertical, CampusSpacing.xs + 2)
                        .liquidGlassCapsule(selected: false, accent: accent, highContrast: hc)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Ir para o dia de hoje")
            }

            HStack(spacing: CampusSpacing.xs) {
                ForEach(overview.weekDays) { chip in
                    dayChipButton(chip: chip)
                }
            }
        }
        .padding(CampusSpacing.md + 2)
        .liquidGlassCard(cornerRadius: CampusRadius.card, tint: accent, highContrast: hc)
        .background(
            GeometryReader { geo in
                let maxY = geo.frame(in: .named("agendaRoot")).maxY
                Color.clear
                    .onAppear {
                        if maxY > 40 {
                            weekStripBottomY = maxY
                        }
                    }
                    .onChange(of: maxY) { _, nextY in
                        if nextY > 40, abs(nextY - weekStripBottomY) > 1 {
                            weekStripBottomY = nextY
                        }
                    }
            }
        )
    }

    @ViewBuilder
    private func monthCalendarOverlayLayer(overview: AgendaDayOverview, termBanner: AcademicTermBannerInfo) -> some View {
        ZStack(alignment: .topLeading) {
            Color.black
                .opacity(isMonthCalendarExpanded ? 0.22 : 0)
                .ignoresSafeArea()
                .allowsHitTesting(isMonthCalendarExpanded)
                .onTapGesture {
                    applyAgendaAnimation {
                        isMonthCalendarExpanded = false
                    }
                }
                .accessibilityHidden(!isMonthCalendarExpanded)

            Group {
                if dynamicTypeSize.isAccessibilitySize {
                    ScrollView(.vertical, showsIndicators: true) {
                        monthCalendarGrid(overview: overview, termBanner: termBanner)
                            .padding(CampusSpacing.md + 2)
                    }
                    .frame(maxHeight: 420)
                } else {
                    monthCalendarGrid(overview: overview, termBanner: termBanner)
                        .padding(CampusSpacing.md + 2)
                }
            }
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: accent, highContrast: hc)
            .frame(maxWidth: isRegular ? 380 : .infinity, alignment: .leading)
            .padding(.leading, isRegular ? CampusSpacing.xxl : CampusSpacing.lg)
            .padding(.trailing, isRegular ? 0 : CampusSpacing.lg)
            .padding(.top, max(76, weekStripBottomY + 8))
            .scaleEffect(x: 1.0, y: isMonthCalendarExpanded ? 1.0 : 0.90, anchor: .top)
            .opacity(isMonthCalendarExpanded ? 1.0 : 0.0)
            .offset(y: isMonthCalendarExpanded ? 0 : -10)
            .allowsHitTesting(isMonthCalendarExpanded)
            .accessibilityHidden(!isMonthCalendarExpanded)
        }
    }

    private func refreshCachedMonthCellsIfNeeded(for selectedDateIso: String) {
        let key = String(selectedDateIso.prefix(7))
        guard key != cachedMonthKey || cachedMonthCells.isEmpty else { return }
        cachedMonthKey = key
        cachedMonthCells = Self.buildMonthGridCells(for: selectedDateIso)
    }

    @ViewBuilder
    private func monthCalendarGrid(overview: AgendaDayOverview, termBanner: AcademicTermBannerInfo) -> some View {
        let cells = cachedMonthCells.isEmpty ? Self.buildMonthGridCells(for: overview.selectedDateIso) : cachedMonthCells
        let todayIso = CampusStore.todayIsoDateString()
        let weekdayHeaders = ["SEG", "TER", "QUA", "QUI", "SEX", "SÁB", "DOM"]

        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            LazyVGrid(
                columns: Array(repeating: GridItem(.flexible(), spacing: CampusSpacing.xs), count: 7),
                spacing: CampusSpacing.xs
            ) {
                ForEach(weekdayHeaders, id: \.self) { label in
                    Text(label)
                        .font(CampusTheme.font(size: 10, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .frame(maxWidth: .infinity)
                }

                ForEach(cells) { cell in
                    if let day = cell.dayNumber, let iso = cell.dateIso {
                        let isSelected = iso == overview.selectedDateIso
                        let isToday = iso == todayIso
                        Button {
                            applyAgendaAnimation {
                                viewModel.store.selectAgendaDate(iso)
                            }
                        } label: {
                            Text("\(day)")
                                .font(CampusTheme.tabularFont(size: 13, weight: isSelected || isToday ? .bold : .medium, boldBoost: boldBoost))
                                .foregroundStyle(
                                    isSelected
                                        ? (appearance?.accentColor ?? .red).onPrimary(for: colorScheme)
                                        : (isToday ? accent : CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                )
                                .frame(maxWidth: .infinity, minHeight: 34)
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control / 2, style: .continuous)
                                        .fill(
                                            isSelected
                                                ? accent
                                                : (isToday ? (appearance?.accentColor ?? .red).surface2(for: colorScheme) : Color.clear)
                                        )
                                )
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel("Dia \(day)\(isSelected ? ", selecionado" : "")")
                    } else {
                        Color.clear
                            .frame(maxWidth: .infinity, minHeight: minTouch)
                    }
                }
            }

            Divider()
                .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))

            Text("\(termBanner.badge) · \(termBanner.detail)")
                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .lineLimit(2)
        }
    }

    private func dayChipButton(chip: AgendaDayChip) -> some View {
        Button {
            applyAgendaAnimation {
                viewModel.selectDay(chip)
            }
        } label: {
            VStack(spacing: CampusSpacing.xs) {
                Text(chip.weekdayShort)
                    .font(CampusTheme.font(size: 10, weight: .bold))
                    .foregroundStyle(chip.isSelected ? accent : CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)

                Text(chip.dayNumber)
                    .font(CampusTheme.tabularFont(size: 15, weight: .bold))
                    .foregroundStyle(chip.isSelected ? accent : CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                Circle()
                    .fill(
                        chip.isSelected
                            ? accent
                            : (chip.hasEvents ? CampusTheme.mutedText(for: colorScheme).opacity(0.55) : .clear)
                    )
                    .frame(width: 4, height: 4)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, CampusSpacing.sm)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .fill(chip.isSelected ? (appearance?.accentColor ?? .red).surface2(for: colorScheme) : Color.clear)
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .strokeBorder(hc ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : .clear, lineWidth: chip.isSelected ? 1.5 : 1)
            )
        }
        .buttonStyle(.plain)
        .campusHoverLift()
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("\(chip.weekdayShort) \(chip.dayNumber)\(chip.isSelected ? ", selecionado" : "")")
    }

    // MARK: Single-Slot Banner Host (error > warning > info)

    private func agendaBannerHost(
        overview: AgendaDayOverview,
        spotlight: AgendaClassSpotlight?,
        termBanner: AcademicTermBannerInfo
    ) -> some View {
        var items: [CampusBannerItem] = []

        if termBanner.isRecessOrBreak {
            let termId = "term-\(overview.selectedDateIso)-\(termBanner.badge)"
            if !dismissedBannerIds.contains(termId) {
                items.append(
                    CampusBannerItem(
                        id: termId,
                        priority: .warning,
                        title: termBanner.title,
                        message: termBanner.detail,
                        systemImage: "calendar.badge.exclamationmark",
                        dismissible: true
                    )
                )
            }
        }

        if let spotlight, spotlight.dateIso != overview.selectedDateIso {
            let spotId = "next-class-\(spotlight.dateIso)-\(spotlight.item.id)"
            if !dismissedBannerIds.contains(spotId) {
                items.append(
                    CampusBannerItem(
                        id: spotId,
                        priority: .info,
                        title: "\(spotlight.isOngoing ? "Agora" : "Próxima aula · \(spotlight.dayLabel)"): \(spotlight.item.title)",
                        message: "\(spotlight.item.startTime)–\(spotlight.item.endTime) · \(spotlight.item.location)",
                        systemImage: spotlight.isOngoing ? "bolt.fill" : "clock.fill",
                        actionTitle: "Ver",
                        dismissible: true
                    )
                )
            }
        }

        return CampusBannerHost(
            items: items,
            onAction: { item in
                if item.id.hasPrefix("next-class-"), let spotlight {
                    applyAgendaAnimation {
                        viewModel.store.selectAgendaDate(spotlight.dateIso)
                    }
                }
            },
            onDismiss: { item in
                applyAgendaAnimation {
                    dismissedBannerIds.insert(item.id)
                }
            }
        )
    }

    // MARK: Discrete Urgent Deadlines Radar (Due Today or Tomorrow)

    @ViewBuilder
    private var urgentDeadlinesRadarSection: some View {
        let cal = Calendar(identifier: .gregorian)
        let now = Date()
        let todayStart = cal.startOfDay(for: now)
        let tomorrowStart = cal.date(byAdding: .day, value: 1, to: todayStart) ?? todayStart
        let todayIso = CampusStore.isoString(from: todayStart)
        let tomorrowIso = CampusStore.isoString(from: tomorrowStart)
        let urgent = Self.urgentDeadlines(
            from: viewModel.store.academicActivities,
            todayIso: todayIso,
            tomorrowIso: tomorrowIso
        )

        if let first = urgent.first {
            let isDueToday = first.dueDate.trimmingCharacters(in: .whitespacesAndNewlines) == todayIso
            let toneColor = isDueToday
                ? CampusSemanticColors.danger(for: colorScheme)
                : CampusSemanticColors.warning(for: colorScheme)
            let duePrefix = isDueToday ? "Hoje" : "Amanhã"
            let cleanTitle = formatAcademicAssessmentTitle(first.title)
            let extraSuffix = urgent.count > 1 ? " · +\(urgent.count - 1)" : ""
            let summaryLine = "\(duePrefix) \(first.dueTime) · \(cleanTitle)\(extraSuffix)"

            Button {
                onOpenUrgentDeadlines?()
            } label: {
                CampusSurfaceCard(
                    cornerRadius: CampusRadius.control,
                    tint: toneColor,
                    interactive: true,
                    useSurface2: true,
                    padding: CampusSpacing.md
                ) {
                    HStack(spacing: CampusSpacing.md) {
                        Image(systemName: "clock.badge.exclamationmark.fill")
                            .font(CampusTheme.iconFont(size: 16, weight: .bold))
                            .foregroundStyle(toneColor)
                            .accessibilityHidden(true)

                        VStack(alignment: .leading, spacing: 2) {
                            Text("Radar de prazos urgentes (\(urgent.count))")
                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                .lineLimit(1)

                            Text(summaryLine)
                                .font(CampusTheme.tabularFont(size: 12, weight: .medium, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .lineLimit(1)
                        }

                        Spacer(minLength: CampusSpacing.xs)

                        Image(systemName: "chevron.right")
                            .font(CampusTheme.iconFont(size: 11, weight: .bold))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                            .accessibilityHidden(true)
                    }
                }
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityElement(children: .combine)
            .accessibilityLabel("Radar de prazos urgentes: \(urgent.count) item(ns). \(summaryLine)")
            .accessibilityHint("Toque para abrir Atividades em Estudos")
        }
    }

    internal static func urgentDeadlines(
        from activities: [AcademicActivityItem],
        todayIso: String,
        tomorrowIso: String
    ) -> [AcademicActivityItem] {
        activities
            .filter { item in
                guard !item.isCompleted else { return false }
                let due = item.dueDate.trimmingCharacters(in: .whitespacesAndNewlines)
                return due == todayIso || due == tomorrowIso
            }
            .sorted { lhs, rhs in
                if lhs.dueDate != rhs.dueDate {
                    return lhs.dueDate < rhs.dueDate
                }
                if lhs.dueTime != rhs.dueTime {
                    return lhs.dueTime < rhs.dueTime
                }
                return lhs.title < rhs.title
            }
    }

    // MARK: Day Summary Header

    internal struct CompactDaySummary: Equatable {
        let dateToken: String
        let countsToken: String
        let compactLine: String
        let spokenDescription: String
    }

    internal static func buildCompactDaySummary(
        selectedIsoDate: String,
        fullDateHeader: String,
        classesCount: Int,
        commitmentsCount: Int,
        todayIsoDate: String = CampusStore.todayIsoDateString()
    ) -> CompactDaySummary {
        let shortMonths = ["jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"]
        let shortWeekdays = [1: "Dom", 2: "Seg", 3: "Ter", 4: "Qua", 5: "Qui", 6: "Sex", 7: "Sáb"]
        var cal = Calendar(identifier: .gregorian)
        cal.firstWeekday = 2 // Segunda-feira (padrão ISO/UFOP)

        let parseIso: (String) -> Date? = { raw in
            let parts = raw.trimmingCharacters(in: .whitespacesAndNewlines).split(separator: "-")
            guard parts.count == 3,
                  let y = Int(parts[0]),
                  let m = Int(parts[1]),
                  let d = Int(parts[2]) else { return nil }
            var comps = DateComponents()
            comps.year = y
            comps.month = m
            comps.day = d
            return cal.date(from: comps)
        }

        let selectedDate = parseIso(selectedIsoDate)
        let todayDate = parseIso(todayIsoDate)

        let dateToken: String
        if let selectedDate {
            if let todayDate, cal.isDate(selectedDate, inSameDayAs: todayDate) {
                dateToken = "Hoje"
            } else if let todayDate,
                      cal.dateInterval(of: .weekOfYear, for: selectedDate)?.start ==
                      cal.dateInterval(of: .weekOfYear, for: todayDate)?.start {
                let wd = cal.component(.weekday, from: selectedDate)
                let day = cal.component(.day, from: selectedDate)
                dateToken = "\(shortWeekdays[wd] ?? ""), \(day)"
            } else {
                let day = cal.component(.day, from: selectedDate)
                let monthIdx = cal.component(.month, from: selectedDate) - 1
                let monthShort = (0..<shortMonths.count).contains(monthIdx) ? shortMonths[monthIdx] : ""
                dateToken = "\(day) \(monthShort)".trimmingCharacters(in: .whitespaces)
            }
        } else {
            dateToken = Self.formatDateHeaderNoOrphan(fullDateHeader)
        }

        let safeClasses = max(0, classesCount)
        let safeCommitments = max(0, commitmentsCount)
        let classesLabel = safeClasses == 1 ? "1 aula" : "\(safeClasses) aulas"
        let commitmentsFull = safeCommitments == 1 ? "1 compromisso" : "\(safeCommitments) compromissos"

        let countsToken: String
        if safeClasses > 0 && safeCommitments > 0 {
            countsToken = "\(classesLabel) • \(commitmentsFull)"
        } else if safeClasses > 0 {
            countsToken = classesLabel
        } else if safeCommitments > 0 {
            countsToken = commitmentsFull
        } else {
            countsToken = "Dia livre"
        }

        let spokenCounts: String
        if safeClasses > 0 && safeCommitments > 0 {
            spokenCounts = "\(classesLabel) e \(commitmentsFull)"
        } else if safeClasses > 0 {
            spokenCounts = classesLabel
        } else if safeCommitments > 0 {
            spokenCounts = commitmentsFull
        } else {
            spokenCounts = "nenhuma aula nem compromisso"
        }

        let trimmedFull = fullDateHeader.trimmingCharacters(in: .whitespacesAndNewlines)
        let spokenDate = trimmedFull.isEmpty ? dateToken : trimmedFull

        return CompactDaySummary(
            dateToken: dateToken,
            countsToken: countsToken,
            compactLine: "\(dateToken) · \(countsToken)",
            spokenDescription: "\(spokenDate), \(spokenCounts)"
        )
    }

    @ViewBuilder
    private func dayHeaderSection(overview: AgendaDayOverview) -> some View {
        let classesCount = overview.timelineItems.filter { !$0.isCustomCommitment }.count
        let commitmentsCount = overview.timelineItems.filter { $0.isCustomCommitment }.count
        let summary = Self.buildCompactDaySummary(
            selectedIsoDate: overview.selectedDateIso,
            fullDateHeader: overview.fullDateHeader,
            classesCount: classesCount,
            commitmentsCount: commitmentsCount
        )
        let allowWrap = dynamicTypeSize.isAccessibilitySize

        let summaryText = (
            Text(summary.dateToken)
                .font(CampusTheme.font(size: 15, weight: .bold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
            + Text(" · \(summary.countsToken)")
                .font(CampusTheme.tabularFont(size: 14, weight: .medium, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
        )
        .lineLimit(allowWrap ? 2 : 1)
        .minimumScaleFactor(allowWrap ? 0.92 : 0.85)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(summary.spokenDescription)
        .accessibilityAddTraits(.isHeader)

        let addButton = Button {
            viewModel.openAddCommitmentSheet()
        } label: {
            HStack(spacing: 5) {
                Image(systemName: "plus")
                    .font(CampusTheme.iconFont(size: 11, weight: .bold))
                Text("Compromisso")
                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                    .lineLimit(1)
            }
            .foregroundStyle((appearance?.accentColor ?? .red).textOnHighlightSurface(for: colorScheme))
            .padding(.horizontal, CampusSpacing.md)
            .padding(.vertical, CampusSpacing.sm)
            .liquidGlassCapsule(selected: false, accent: accent, highContrast: hc)
        }
        .buttonStyle(.plain)
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("Adicionar compromisso")

        if allowWrap {
            ViewThatFits(in: .horizontal) {
                HStack(alignment: .center, spacing: 10) {
                    summaryText
                    Spacer(minLength: 8)
                    addButton
                }
                VStack(alignment: .leading, spacing: 8) {
                    summaryText
                    addButton
                }
            }
        } else {
            HStack(alignment: .center, spacing: 10) {
                summaryText
                    .frame(maxWidth: .infinity, alignment: .leading)
                addButton
            }
        }
    }

    // MARK: Timeline Items

    @ViewBuilder
    private func timelineSection(items: [AgendaTimelineItem], spotlight: AgendaClassSpotlight?, selectedDateIso: String) -> some View {
        if items.isEmpty {
            CampusSurfaceCard(padding: CampusSpacing.sm) {
                CampusEmptyState(
                    systemImage: "sun.max.fill",
                    title: "Dia livre no campus",
                    description: "Nenhuma aula ou compromisso agendado para este dia.",
                    actionTitle: "Agendar compromisso",
                    actionSystemImage: "plus.circle.fill",
                    onAction: {
                        viewModel.openAddCommitmentSheet()
                    }
                )
            }
        } else {
            LazyVStack(spacing: 12) {
                ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                    let previousItem = index > 0 ? items[index - 1] : nil
                    if let freeGap = Self.freeWindowMinutesBetween(previous: previousItem, current: item) {
                        freeWindowDivider(gapMinutes: freeGap)
                    }
                    let highlightLabel = Self.resolveTodayHighlightLabel(
                        item: item,
                        spotlight: spotlight,
                        selectedDateIso: selectedDateIso
                    )
                    timelineRow(item: item, inlineSpotlightBadge: highlightLabel)
                }
            }
        }
    }

    private func freeWindowDivider(gapMinutes: Int) -> some View {
        HStack(spacing: 10) {
            Rectangle()
                .fill(CampusTheme.mutedText(for: colorScheme, highContrast: hc).opacity(0.28))
                .frame(height: 1)

            HStack(spacing: 4) {
                Image(systemName: "clock")
                    .font(CampusTheme.iconFont(size: 10, weight: .semibold))
                Text("Janela livre · \(Self.formatFreeWindowDuration(gapMinutes))")
                    .font(CampusTheme.tabularFont(size: 11, weight: .medium))
            }
            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
            .fixedSize(horizontal: true, vertical: false)

            Rectangle()
                .fill(CampusTheme.mutedText(for: colorScheme, highContrast: hc).opacity(0.28))
                .frame(height: 1)
        }
        .padding(.vertical, 2)
    }

    private func timelineRow(item: AgendaTimelineItem, inlineSpotlightBadge: String?) -> some View {
        let deptColor = CampusTheme.accessibleTextColor(
            CampusTheme.departmentColor(for: item.colorKey),
            scheme: colorScheme
        )
        let isHighlightedClass = inlineSpotlightBadge != nil
        let isEad = (item.disciplineId.map { viewModel.store.isCourseEad($0) } ?? false)
            || item.location.lowercased().contains("ead")
            || item.location.lowercased().contains("distância")

        let indicatorStyle = appearance?.attendanceIndicatorStyle ?? viewModel.store.attendanceIndicatorStyle
        let useBorderIndicator = !item.isCustomCommitment && indicatorStyle == "CARD_BORDER"
        let cardBorderColor: Color? = useBorderIndicator ? attendanceSemanticColor(for: item.attendanceStatus) : nil
        let a11yDescription: String = {
            var parts = [
                item.isCustomCommitment ? "Compromisso: \(item.title)" : "Aula: \(item.title)",
                "Horário: \(item.timeRangeLabel)"
            ]
            if !item.isCustomCommitment {
                parts.append("Status: \(item.attendanceStatus.buttonTitle)")
            }
            if !item.location.isEmpty {
                parts.append("Local: \(isEad ? "A distância (EAD)" : item.location)")
            }
            return parts.joined(separator: ". ")
        }()

        return HStack(alignment: .top, spacing: 10) {
            VStack(alignment: .trailing, spacing: 3) {
                Text(item.startTime)
                    .font(CampusTheme.tabularFont(size: 14, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                Text(item.endTime)
                    .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
            }
            .frame(width: 44, alignment: .trailing)
            .padding(.top, 14)

            Button {
                if item.isClassCheckInEnabled {
                    viewModel.openCheckInSheet(for: item)
                }
            } label: {
                AccentBarCardContainer(
                    accentColor: CampusTheme.departmentColor(for: item.colorKey),
                    highContrast: hc,
                    useSurface2: isHighlightedClass,
                    borderOverrideColor: cardBorderColor
                ) {
                    VStack(alignment: .leading, spacing: 8) {
                        VStack(alignment: .leading, spacing: 3) {
                            HStack(spacing: 6) {
                                Text(item.department)
                                    .font(CampusTheme.font(size: 12, weight: .semibold))
                                    .foregroundStyle(deptColor)

                                if let inlineSpotlightBadge {
                                    let isNow = inlineSpotlightBadge == "AGORA"
                                    Text(inlineSpotlightBadge)
                                        .font(CampusTheme.tabularFont(size: 9, weight: .bold))
                                        .foregroundStyle(isNow ? (appearance?.accentColor ?? .red).onPrimary(for: colorScheme) : (appearance?.accentColor ?? .red).textOnHighlightSurface(for: colorScheme))
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 2)
                                        .background(
                                            Capsule().fill(
                                                isNow ? accent : (appearance?.accentColor ?? .red).highlight(for: colorScheme).opacity(colorScheme == .dark ? 0.22 : 0.35)
                                            )
                                        )
                                }

                                if isEad {
                                    Text("EAD")
                                        .font(CampusTheme.font(size: 9, weight: .bold))
                                        .foregroundStyle(CampusTheme.mathBlue)
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 2)
                                        .background(Capsule().fill(CampusTheme.selectedPillBackground(for: colorScheme)))
                                }
                            }

                            Text(item.title)
                                .font(CampusTheme.font(size: 16, weight: .bold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
                        }

                        HStack(spacing: 8) {
                            Label(
                                isEad ? "A distância (EAD)" : (item.location.isEmpty ? "Local não definido" : item.location),
                                systemImage: isEad ? "laptopcomputer" : "mappin.and.ellipse"
                            )
                            .font(CampusTheme.font(size: 13, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                            Spacer()

                            Text(item.timeRangeLabel)
                                .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                        }

                        let cleanProfessor = item.professor.trimmingCharacters(in: .whitespacesAndNewlines)
                        if !cleanProfessor.isEmpty || item.isCustomCommitment || !useBorderIndicator {
                            HStack(spacing: 8) {
                                if !cleanProfessor.isEmpty {
                                    Text(cleanProfessor)
                                        .font(CampusTheme.font(size: 12, weight: .regular))
                                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                }

                                Spacer()

                                if item.isCustomCommitment {
                                    Button(role: .destructive) {
                                        commitmentToDelete = item
                                    } label: {
                                        HStack(spacing: 4) {
                                            Image(systemName: "trash")
                                                .font(CampusTheme.iconFont(size: 11, weight: .semibold))
                                            Text("Excluir")
                                                .font(CampusTheme.font(size: 11, weight: .semibold))
                                        }
                                        .foregroundStyle(CampusSemanticColors.critical(for: colorScheme))
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 5)
                                        .background(Capsule().fill(CampusSemanticColors.critical(for: colorScheme).opacity(0.12)))
                                    }
                                    .buttonStyle(.plain)
                                    .minimumTouchTarget(minTouch)
                                    .accessibilityLabel("Excluir compromisso \(item.title)")
                                } else if !useBorderIndicator {
                                    statusBadge(for: item.attendanceStatus)
                                }
                            }
                        }
                    }
                }
            }
            .buttonStyle(.plain)
            .accessibilityElement(children: .combine)
            .accessibilityLabel(a11yDescription)
            .accessibilityActions {
                if item.isCustomCommitment {
                    Button("Excluir compromisso", role: .destructive) {
                        commitmentToDelete = item
                    }
                }
            }
            .campusHoverLift()
        }
    }

    private func applyAgendaAnimation(_ updates: () -> Void) {
        if reduceMotion {
            updates()
        } else {
            withAnimation(.spring(response: 0.28, dampingFraction: 0.84)) {
                updates()
            }
        }
    }

    private struct AgendaMonthGridCell: Identifiable {
        let id: String
        let dayNumber: Int?
        let dateIso: String?
    }

    private static func buildMonthGridCells(for selectedDateIso: String) -> [AgendaMonthGridCell] {
        let cal = Calendar(identifier: .gregorian)
        let selected = CampusStore.parseIsoDate(selectedDateIso) ?? Date()
        let comps = cal.dateComponents([.year, .month], from: selected)
        guard let year = comps.year,
              let month = comps.month,
              let firstOfMonth = cal.date(from: DateComponents(year: year, month: month, day: 1)),
              let dayRange = cal.range(of: .day, in: .month, for: firstOfMonth) else {
            return []
        }

        let leadingEmpty = max(0, CampusStore.isoWeekdayIndex(from: firstOfMonth) - 1)
        var cells: [AgendaMonthGridCell] = []
        cells.reserveCapacity(leadingEmpty + dayRange.count)

        for idx in 0..<leadingEmpty {
            cells.append(AgendaMonthGridCell(id: "empty-\(year)-\(month)-\(idx)", dayNumber: nil, dateIso: nil))
        }

        for day in dayRange {
            if let dayDate = cal.date(from: DateComponents(year: year, month: month, day: day)) {
                let iso = CampusStore.isoString(from: dayDate)
                cells.append(AgendaMonthGridCell(id: iso, dayNumber: day, dateIso: iso))
            }
        }

        return cells
    }

    private static func formatDateHeaderNoOrphan(_ raw: String) -> String {
        guard let range = raw.range(of: " de ", options: .backwards) else {
            return raw
        }
        return raw.replacingCharacters(in: range, with: " de\u{00A0}")
    }

    private static func parseMinutes(_ hhmm: String) -> Int? {
        let parts = hhmm.trimmingCharacters(in: .whitespacesAndNewlines).split(separator: ":")
        guard parts.count >= 2, let h = Int(parts[0]), let m = Int(parts[1]) else { return nil }
        return h * 60 + m
    }

    private static func freeWindowMinutesBetween(previous: AgendaTimelineItem?, current: AgendaTimelineItem) -> Int? {
        guard let previous,
              previous.kind == .lecture,
              current.kind == .lecture,
              previous.attendanceStatus != .cancelled,
              current.attendanceStatus != .cancelled,
              let prevEnd = parseMinutes(previous.endTime),
              let currStart = parseMinutes(current.startTime) else {
            return nil
        }
        let gap = currStart - prevEnd
        return gap >= 50 ? gap : nil
    }

    private static func formatFreeWindowDuration(_ gapMinutes: Int) -> String {
        let hours = gapMinutes / 60
        let mins = gapMinutes % 60
        if hours == 0 { return "\(mins)min" }
        if mins == 0 { return "\(hours)h" }
        return String(format: "%dh%02d", hours, mins)
    }

    private static func resolveTodayHighlightLabel(
        item: AgendaTimelineItem,
        spotlight: AgendaClassSpotlight?,
        selectedDateIso: String
    ) -> String? {
        guard let spotlight,
              spotlight.dateIso == selectedDateIso,
              item.kind == .lecture,
              item.attendanceStatus != .cancelled,
              spotlight.item.disciplineId == item.disciplineId,
              spotlight.item.startTime == item.startTime else {
            return nil
        }
        if spotlight.isOngoing {
            return "AGORA"
        }
        let now = Calendar.current.dateComponents([.hour, .minute], from: Date())
        let nowMin = (now.hour ?? 0) * 60 + (now.minute ?? 0)
        guard let startMin = parseMinutes(item.startTime) else {
            return "PRÓXIMA"
        }
        let diff = startMin - nowMin
        if diff <= 0 { return "AGORA" }
        if diff < 60 { return "EM \(diff) MIN" }
        if diff < 360 {
            let h = diff / 60
            let m = diff % 60
            return m == 0 ? "EM \(h)H" : String(format: "EM %dH%02d", h, m)
        }
        return "PRÓXIMA"
    }

    private func attendanceSemanticColor(for status: AttendanceStatus) -> Color {
        switch status {
        case .attending:
            return CampusSemanticColors.success(for: colorScheme)
        case .absent:
            return CampusSemanticColors.danger(for: colorScheme)
        case .cancelled:
            return CampusSemanticColors.warningVivid(for: colorScheme)
        }
    }

    private func statusBadge(for status: AttendanceStatus) -> some View {
        let color = attendanceSemanticColor(for: status)

        return HStack(spacing: 4) {
            Image(systemName: status.systemImage)
                .font(CampusTheme.iconFont(size: 11, weight: .semibold))
            Text(status.buttonTitle)
                .font(CampusTheme.font(size: 11, weight: .semibold))
        }
        .foregroundStyle(color)
        .padding(.horizontal, 9)
        .padding(.vertical, 4)
        .background(Capsule().fill(color.opacity(colorScheme == .dark ? 0.20 : 0.12)))
    }

    private func meetingRequest(for detail: ClassCheckInDetail) -> CampusMapMeetingRequest {
        let disc = viewModel.store.disciplines.first(where: { $0.id == detail.disciplineId })
        let courseCode = disc?.code ?? ""
        let section = viewModel.store.turmaByCourseId[detail.disciplineId] ?? ""
        let parsedDate = CampusStore.parseIsoDate(viewModel.overview.selectedDateIso) ?? Date()
        let weekday = UInt32(CampusStore.isoWeekdayIndex(from: parsedDate))
        let startTime = CampusStore.normalizeTimeString(
            detail.timeRange.components(separatedBy: "–").first ?? detail.timeRange
        )
        let matchingSlot = viewModel.store.courseScheduleSlots.first {
            $0.courseId == detail.disciplineId && $0.dayOfWeek == Int(weekday) && $0.startTime == startTime
        }
        let trimmedLocation = detail.location.trimmingCharacters(in: .whitespacesAndNewlines)
        let fallback = trimmedLocation.isEmpty ? (matchingSlot?.building ?? "") : trimmedLocation
        return CampusMapMeetingRequest(
            courseCode: courseCode,
            section: section,
            weekday: weekday,
            startTime: startTime,
            fallbackBuildingRaw: fallback
        )
    }
}

// MARK: - Add Commitment Sheet (Native Date/Time Pickers + Liquid Glass)

public struct AddCommitmentSheetView: View {
    private static let timeFormatter: DateFormatter = {
        let fmt = DateFormatter()
        fmt.locale = Locale(identifier: "en_US_POSIX")
        fmt.dateFormat = "HH:mm"
        return fmt
    }()

    public let selectedDateLabel: String
    public let activeCampus: UfopCampusInfo
    public let onSave: (String, String, String, String, String) -> Void
    public let onCancel: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    @State private var title: String = "Grupo de estudos · Cálculo II"
    @State private var descriptionText: String = "Monitoria / Estudo em grupo"
    @State private var startDate: Date = Calendar.current.date(bySettingHour: 16, minute: 0, second: 0, of: Date()) ?? Date()
    @State private var endDate: Date = Calendar.current.date(bySettingHour: 17, minute: 30, second: 0, of: Date()) ?? Date()
    @State private var location: String = "Biblioteca Central · Sala 03"

    private let quickPresets: [(label: String, title: String, location: String, desc: String)] = [
        ("Grupo de estudos", "Grupo de estudos · Cálculo II", "Biblioteca Central · Sala 03", "Estudo colaborativo"),
        ("Monitoria", "Monitoria · Algoritmos", "ICEB · Lab 302", "Atendimento com monitor"),
        ("Laboratório", "Prática extra · Física I", "Bauxita · Pavilhão 105", "Experimento de laboratório"),
        ("IC / Reunião", "Reunião de Iniciação Científica", "DECOM · Sala de Seminários", "Orientação acadêmica")
    ]

    public init(
        selectedDateLabel: String,
        activeCampus: UfopCampusInfo,
        onSave: @escaping (String, String, String, String, String) -> Void,
        onCancel: @escaping () -> Void
    ) {
        self.selectedDateLabel = selectedDateLabel
        self.activeCampus = activeCampus
        self.onSave = onSave
        self.onCancel = onCancel
    }

    public var body: some View {
        let accentObj = appearance?.accentColor ?? .red
        let accent = accentObj.primary(for: colorScheme)
        let hc = appearance?.accessibility.highContrastMode ?? false

        ZStack {
            LiquidGlassBackdrop(accent: accentObj, highContrast: hc)

            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: 18) {
                    HStack {
                        Text("NOVO COMPROMISSO")
                            .font(CampusTheme.font(size: 11, weight: .bold))
                            .tracking(1.4)
                            .foregroundStyle(accent)

                        Spacer()

                        Button(action: onCancel) {
                            Image(systemName: "xmark")
                                .font(CampusTheme.iconFont(size: 13, weight: .bold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .frame(width: 34, height: 34)
                                .liquidGlassCapsule(selected: false, accent: accent, highContrast: hc)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget)
                        .accessibilityLabel("Fechar")
                    }

                    VStack(alignment: .leading, spacing: 4) {
                        Text("Agendar no campus")
                            .font(CampusTheme.font(size: 24, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                        Text("\(selectedDateLabel) · \(activeCampus.city)")
                            .font(CampusTheme.tabularFont(size: 13, weight: .regular))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    }

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(quickPresets, id: \.label) { preset in
                                Button {
                                    title = preset.title
                                    location = preset.location
                                    descriptionText = preset.desc
                                } label: {
                                    Text(preset.label)
                                        .font(CampusTheme.font(size: 12, weight: .semibold))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 8)
                                        .liquidGlassCapsule(selected: false, accent: accent, highContrast: hc)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: 12) {
                        fieldGroup(label: "Título do compromisso", text: $title, placeholder: "Ex.: Grupo de estudos", highContrast: hc)

                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Início")
                                    .font(CampusTheme.font(size: 12, weight: .semibold))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                DatePicker("", selection: $startDate, displayedComponents: .hourAndMinute)
                                    .labelsHidden()
                                    .tint(accent)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(10)
                            .liquidGlassCard(cornerRadius: 12, highContrast: hc)

                            VStack(alignment: .leading, spacing: 4) {
                                Text("Término")
                                    .font(CampusTheme.font(size: 12, weight: .semibold))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                DatePicker("", selection: $endDate, displayedComponents: .hourAndMinute)
                                    .labelsHidden()
                                    .tint(accent)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(10)
                            .liquidGlassCard(cornerRadius: 12, highContrast: hc)
                        }

                        fieldGroup(label: "Local no campus", text: $location, placeholder: "Ex.: Biblioteca Central", highContrast: hc)
                        fieldGroup(label: "Observação", text: $descriptionText, placeholder: "Ex.: Monitoria", highContrast: hc)
                    }

                    LiquidGlassPrimaryButton(
                        tint: accent,
                        foreground: accentObj.onPrimary(for: colorScheme),
                        minHeight: appearance?.accessibility.minTouchHeight ?? 48
                    ) {
                        onSave(
                            title,
                            descriptionText,
                            Self.timeFormatter.string(from: startDate),
                            Self.timeFormatter.string(from: endDate),
                            location
                        )
                    } label: {
                        Text("Salvar compromisso")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                    }
                }
                .padding(20)
            }
        }
    }

    private func fieldGroup(label: String, text: Binding<String>, placeholder: String, highContrast: Bool) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(label)
                .font(CampusTheme.font(size: 12, weight: .semibold))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            TextField(placeholder, text: text)
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .liquidGlassCard(cornerRadius: 12, highContrast: highContrast)
        }
    }
}
