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
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    @State private var commitmentToDelete: AgendaTimelineItem?
    @State private var isMonthCalendarExpanded: Bool = false
    @State private var isTimetableSheetPresented: Bool = false
    @State private var showAllUpcomingEvents: Bool = false
    @State private var vacationBlocksVisible: Bool = false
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

    private var activeAccent: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var accent: Color {
        activeAccent.primary(for: colorScheme)
    }

    private var highlightColor: Color {
        activeAccent.highlight(for: colorScheme)
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var reduceMotion: Bool {
        (appearance?.accessibility.reduceMotion ?? false) || systemReduceMotion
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
        let isVacationEmptyDay = termBanner.isRecessOrBreak && overview.timelineItems.isEmpty

        NavigationStack {
            ZStack(alignment: .top) {
                LiquidGlassBackdrop(accent: activeAccent, highContrast: hc)

                ScrollView(.vertical, showsIndicators: false) {
                    if isRegular {
                        HStack(alignment: .top, spacing: 22) {
                            VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                                headerSection(activeCampus: activeCampus, overview: overview)
                                    .guidedTourTarget(.todayHeader)
                                    .id("agenda_header")

                                weekStripSection(overview: overview)
                                    .id("agenda_week_strip")

                                if !isVacationEmptyDay {
                                    agendaBannerHost(overview: overview, spotlight: spotlight, termBanner: termBanner)
                                        .id("agenda_banners")
                                }

                                urgentDeadlinesRadarSection
                                    .id("agenda_urgent_deadlines")
                            }
                            .frame(width: 380)

                            VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                                if isVacationEmptyDay {
                                    vacationTwoZoneContent(overview: overview, termBanner: termBanner)
                                } else {
                                    dayHeaderSection(overview: overview)
                                        .id("agenda_day_summary")

                                    timelineSection(
                                        items: overview.timelineItems,
                                        spotlight: spotlight,
                                        selectedDateIso: overview.selectedDateIso
                                    )
                                    .id("agenda_timeline")
                                }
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
                            headerSection(activeCampus: activeCampus, overview: overview)
                                .guidedTourTarget(.todayHeader)
                                .id("agenda_header")

                            weekStripSection(overview: overview)
                                .id("agenda_week_strip")

                            if isVacationEmptyDay {
                                urgentDeadlinesRadarSection
                                    .id("agenda_urgent_deadlines")

                                vacationTwoZoneContent(overview: overview, termBanner: termBanner)
                            } else {
                                agendaBannerHost(overview: overview, spotlight: spotlight, termBanner: termBanner)
                                    .id("agenda_banners")

                                urgentDeadlinesRadarSection
                                    .id("agenda_urgent_deadlines")

                                dayHeaderSection(overview: overview)
                                    .id("agenda_day_summary")

                                timelineSection(
                                    items: overview.timelineItems,
                                    spotlight: spotlight,
                                    selectedDateIso: overview.selectedDateIso
                                )
                                .id("agenda_timeline")
                            }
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
                if reduceMotion {
                    vacationBlocksVisible = true
                } else if !vacationBlocksVisible {
                    withAnimation(CampusMotion.spatialGentle(false)) {
                        vacationBlocksVisible = true
                    }
                }
            }
            .onChange(of: overview.selectedDateIso) { _, newIso in
                refreshCachedMonthCellsIfNeeded(for: newIso)
            }
            #if os(iOS)
            .navigationBarHidden(true)
            #endif
            .sheet(item: $viewModel.activeCheckInDetail) { detail in
                let isEad = viewModel.store.isCourseEad(detail.disciplineId) || CampusStore.isEadText(detail.location)
                let matchedDiscipline = viewModel.store.disciplines.first(where: { $0.id == detail.disciplineId })
                ClassCheckInSheetView(
                    detail: detail,
                    courseCode: matchedDiscipline?.code,
                    currentAbsences: matchedDiscipline?.currentAbsences,
                    maxAbsences: matchedDiscipline?.maxAbsences,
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
                .presentationCornerRadius(CampusRadius.sheet)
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
                .presentationDetents([.large, .fraction(0.88)])
                .presentationDragIndicator(.visible)
                .presentationCornerRadius(CampusRadius.sheet)
            }
            .sheet(isPresented: $isTimetableSheetPresented) {
                TimetableGridView(
                    store: viewModel.store,
                    onOpenLocationInMap: onOpenLocationInMap,
                    onClose: { isTimetableSheetPresented = false }
                )
                .presentationCornerRadius(CampusRadius.sheet)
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

    // MARK: Header (Opção A: Hoje + quiet day-status & weather subtitle + circular tonal "+")

    private func quietDayStatusSubtitle(activeCampus: UfopCampusInfo, overview: AgendaDayOverview) -> String {
        let classesCount = overview.timelineItems.filter { !$0.isCustomCommitment }.count
        let commitmentsCount = overview.timelineItems.filter { $0.isCustomCommitment }.count
        let summary = Self.buildCompactDaySummary(
            selectedIsoDate: overview.selectedDateIso,
            fullDateHeader: overview.fullDateHeader,
            classesCount: classesCount,
            commitmentsCount: commitmentsCount
        )
        return "\(summary.countsToken) · \(activeCampus.city), \(activeCampus.weatherTempC) °C"
    }

    private func headerSection(
        activeCampus: UfopCampusInfo,
        overview: AgendaDayOverview
    ) -> some View {
        let subtitleLine = quietDayStatusSubtitle(activeCampus: activeCampus, overview: overview)

        return HStack(alignment: .center, spacing: CampusSpacing.md) {
            VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                Text("Hoje")
                    .font(CampusTypography.headlineLarge(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                    .accessibilityAddTraits(.isHeader)

                Menu {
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
                    Text(subtitleLine)
                        .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .lineLimit(1)
                        .minimumScaleFactor(0.88)
                        .frame(minHeight: 28, alignment: .leading)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Resumo do dia e campus: \(subtitleLine)")
                .accessibilityHint("Toque para trocar o campus")
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            CampusHeaderIconAction(
                systemImage: "plus",
                accessibilityLabel: "Adicionar compromisso",
                action: {
                    viewModel.openAddCommitmentSheet()
                }
            )
        }
    }

    // MARK: Month Selector & Clean Borderless Week Strip

    private func weekStripSection(overview: AgendaDayOverview) -> some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            HStack(alignment: .center, spacing: CampusSpacing.sm) {
                Button {
                    applyAgendaAnimation {
                        isMonthCalendarExpanded.toggle()
                    }
                } label: {
                    HStack(spacing: CampusSpacing.xs + 2) {
                        Text(overview.monthLabel)
                            .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                            .lineLimit(1)

                        Image(systemName: "chevron.down")
                            .font(CampusTheme.iconFont(size: 11, weight: .semibold))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .rotationEffect(.degrees(isMonthCalendarExpanded ? 180 : 0))
                            .animation(CampusMotion.fast(reduceMotion), value: isMonthCalendarExpanded)
                    }
                    .frame(minHeight: minTouch)
                    .contentShape(Rectangle())
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(.isHeader)
                .accessibilityLabel("Calendário mensal de \(overview.monthLabel)")
                .accessibilityValue(isMonthCalendarExpanded ? "Expandido" : "Recolhido")
                .accessibilityHint(isMonthCalendarExpanded ? "Toque para recolher" : "Toque para expandir")

                Spacer(minLength: CampusSpacing.xs)

                HStack(spacing: CampusSpacing.xs) {
                    Button {
                        applyAgendaAnimation { viewModel.store.shiftAgendaWeek(by: -1) }
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(CampusTheme.iconFont(size: 13, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .frame(width: 32, height: 32)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Semana anterior")

                    Button {
                        applyAgendaAnimation { viewModel.store.shiftAgendaWeek(by: 1) }
                    } label: {
                        Image(systemName: "chevron.right")
                            .font(CampusTheme.iconFont(size: 13, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .frame(width: 32, height: 32)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Próxima semana")

                    if overview.selectedDateIso != CampusStore.todayIsoDateString() {
                        Button {
                            applyAgendaAnimation {
                                viewModel.store.jumpAgendaToToday()
                            }
                        } label: {
                            Text("Hoje")
                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                .foregroundStyle(highlightColor)
                                .padding(.horizontal, CampusSpacing.xs)
                                .frame(minHeight: minTouch)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                        .accessibilityLabel("Ir para o dia de hoje")
                    }
                }
            }

            HStack(spacing: CampusSpacing.xs) {
                ForEach(overview.weekDays) { chip in
                    dayChipButton(chip: chip)
                }
            }
        }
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

    private func dayChipButton(chip: AgendaDayChip) -> some View {
        let onPrimary = activeAccent.onPrimary(for: colorScheme)

        return Button {
            applyAgendaAnimation {
                viewModel.selectDay(chip)
            }
        } label: {
            VStack(spacing: CampusSpacing.xs + 1) {
                Text(chip.weekdayShort.prefix(3).capitalized)
                    .font(CampusTypography.font(size: 11, weight: chip.isSelected ? .semibold : .medium, boldBoost: boldBoost))
                    .foregroundStyle(
                        chip.isSelected
                            ? highlightColor
                            : CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
                    )
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)

                Text(chip.dayNumber)
                    .font(CampusTypography.tabular(size: 15, weight: chip.isSelected ? .bold : .medium, boldBoost: boldBoost))
                    .foregroundStyle(
                        chip.isSelected
                            ? onPrimary
                            : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent)
                    )
                    .frame(width: 38, height: 38)
                    .background(
                        Circle()
                            .fill(chip.isSelected ? accent : Color.clear)
                    )
                    .overlay {
                        if hc && chip.isSelected {
                            Circle()
                                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activeAccent), lineWidth: 1.5)
                        }
                    }

                Circle()
                    .fill(
                        chip.hasEvents
                            ? (chip.isSelected ? highlightColor : CampusTheme.mutedText(for: colorScheme, highContrast: hc).opacity(0.6))
                            : .clear
                    )
                    .frame(width: 4, height: 4)
            }
            .frame(maxWidth: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("\(chip.weekdayShort) \(chip.dayNumber)\(chip.isSelected ? ", selecionado" : "")\(chip.hasEvents ? ", com eventos" : "")")
        .accessibilityAddTraits(chip.isSelected ? [.isSelected] : [])
    }

    // MARK: Expandable Month Calendar Overlay (Clean 20pt Card, Circular Highlight, Zero 1px Dividers)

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

            CampusSurfaceCard(cornerRadius: CampusRadius.card, padding: CampusSpacing.lg) {
                if dynamicTypeSize.isAccessibilitySize {
                    ScrollView(.vertical, showsIndicators: true) {
                        monthCalendarGrid(overview: overview, termBanner: termBanner)
                    }
                    .frame(maxHeight: 420)
                } else {
                    monthCalendarGrid(overview: overview, termBanner: termBanner)
                }
            }
            .frame(maxWidth: isRegular ? 380 : .infinity, alignment: .leading)
            .padding(.leading, isRegular ? CampusSpacing.xxl : CampusSpacing.lg)
            .padding(.trailing, isRegular ? 0 : CampusSpacing.lg)
            .padding(.top, max(76, weekStripBottomY + 8))
            .scaleEffect(x: 1.0, y: isMonthCalendarExpanded ? 1.0 : 0.92, anchor: .top)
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
        let weekdayHeaders = ["Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"]

        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            LazyVGrid(
                columns: Array(repeating: GridItem(.flexible(), spacing: CampusSpacing.xs), count: 7),
                spacing: CampusSpacing.xs
            ) {
                ForEach(weekdayHeaders, id: \.self) { label in
                    Text(label)
                        .font(CampusTypography.font(size: 11, weight: .medium, boldBoost: boldBoost))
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
                                isMonthCalendarExpanded = false
                            }
                        } label: {
                            Text("\(day)")
                                .font(CampusTypography.tabular(size: 13, weight: isSelected || isToday ? .bold : .medium, boldBoost: boldBoost))
                                .foregroundStyle(
                                    isSelected
                                        ? activeAccent.onPrimary(for: colorScheme)
                                        : (isToday ? highlightColor : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                                )
                                .frame(width: 36, height: 36)
                                .background(
                                    Circle()
                                        .fill(
                                            isSelected
                                                ? accent
                                                : (isToday ? activeAccent.surface2(for: colorScheme) : Color.clear)
                                        )
                                )
                        }
                        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel("Dia \(day)\(isSelected ? ", selecionado" : "")")
                    } else {
                        Color.clear
                            .frame(maxWidth: .infinity, minHeight: 36)
                    }
                }
            }

            Text("\(termBanner.title) · \(termBanner.detail)")
                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .lineLimit(2)
        }
    }

    // MARK: Calm 2-Zone Composition during Vacation / Recess

    @ViewBuilder
    private func vacationTwoZoneContent(
        overview: AgendaDayOverview,
        termBanner: AcademicTermBannerInfo
    ) -> some View {
        let returnInfo = resolveVacationReturnInfo(selectedDateIso: overview.selectedDateIso, semesterTag: overview.semesterTag)

        VStack(alignment: .leading, spacing: CampusSpacing.xl) {
            // Block 0 — Compact Vacation Card
            vacationSummaryCard(overview: overview, termBanner: termBanner, returnInfo: returnInfo)
                .id("agenda_vacation_card")
                .opacity(vacationBlocksVisible ? 1 : 0)
                .offset(y: vacationBlocksVisible || reduceMotion ? 0 : 12)
                .animation(CampusMotion.spatialGentle(reduceMotion), value: vacationBlocksVisible)

            // Block 1 — Próximos no calendário
            upcomingCalendarEventsSection(selectedDateIso: overview.selectedDateIso)
                .id("agenda_upcoming_calendar")
                .opacity(vacationBlocksVisible ? 1 : 0)
                .offset(y: vacationBlocksVisible || reduceMotion ? 0 : 16)
                .animation(
                    reduceMotion ? nil : CampusMotion.spatialGentle(false)?.delay(0.06),
                    value: vacationBlocksVisible
                )
        }
    }

    private struct VacationReturnInfo {
        let dateShort: String
        let daysLabel: String?
        let targetSemester: String
    }

    private func resolveVacationReturnInfo(selectedDateIso: String, semesterTag: String) -> VacationReturnInfo {
        let shortMonths = ["jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"]
        let cal = Calendar(identifier: .gregorian)
        let selectedDate = CampusStore.parseIsoDate(selectedDateIso) ?? Date()

        let nextStartEvent = viewModel.store.calendarEvents
            .sorted { $0.eventDate < $1.eventDate }
            .first { event in
                event.eventDate > selectedDateIso &&
                event.title.lowercased().contains("início") &&
                (event.title.lowercased().contains("aula") || event.title.lowercased().contains("período"))
            }

        let targetIso = nextStartEvent?.eventDate ?? (selectedDateIso >= "2026-12-24" && selectedDateIso <= "2027-02-21" ? "2027-02-22" : nil)
        let targetSemester = nextStartEvent?.semester ?? (selectedDateIso >= "2026-12-24" && selectedDateIso <= "2027-02-21" ? "2027.1" : semesterTag)

        if let targetIso, let targetDate = CampusStore.parseIsoDate(targetIso) {
            let day = cal.component(.day, from: targetDate)
            let monthIdx = cal.component(.month, from: targetDate) - 1
            let monthStr = (0..<shortMonths.count).contains(monthIdx) ? shortMonths[monthIdx] : ""
            let days = max(0, cal.dateComponents([.day], from: cal.startOfDay(for: selectedDate), to: cal.startOfDay(for: targetDate)).day ?? 0)
            let daysLabel: String? = days > 0 ? (days == 1 ? "1 dia" : "\(days) dias") : nil
            return VacationReturnInfo(
                dateShort: "\(day) \(monthStr)".trimmingCharacters(in: .whitespaces),
                daysLabel: daysLabel,
                targetSemester: targetSemester
            )
        }

        return VacationReturnInfo(
            dateShort: "breve",
            daysLabel: nil,
            targetSemester: semesterTag
        )
    }

    private func vacationSummaryCard(
        overview: AgendaDayOverview,
        termBanner: AcademicTermBannerInfo,
        returnInfo: VacationReturnInfo
    ) -> some View {
        let isRecess = termBanner.badge.uppercased().contains("RECESSO") || termBanner.title.lowercased().contains("recesso")
        let eyebrowText = isRecess
            ? "Férias · volta em \(returnInfo.dateShort)"
            : "\(termBanner.badge.capitalized) · \(returnInfo.dateShort)"
        let titleText = isRecess
            ? "Semestre \(overview.semesterTag) encerrado"
            : termBanner.title

        return CampusSurfaceCard(cornerRadius: CampusRadius.card, padding: CampusSpacing.lg) {
            VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                HStack(alignment: .firstTextBaseline, spacing: CampusSpacing.sm) {
                    Text(eyebrowText)
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .foregroundStyle(highlightColor)
                        .lineLimit(1)

                    Spacer(minLength: CampusSpacing.xs)

                    if let daysLabel = returnInfo.daysLabel {
                        Text(daysLabel)
                            .font(CampusTypography.tabular(size: 12, weight: .medium, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .lineLimit(1)
                    }
                }

                Text(titleText)
                    .font(CampusTypography.titleLarge(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                    .fixedSize(horizontal: false, vertical: true)

                Text("Nenhum compromisso hoje. Seus avisos e lembretes seguem ativos.")
                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .fixedSize(horizontal: false, vertical: true)

                Divider()
                    .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activeAccent))
                    .padding(.vertical, CampusSpacing.xs)

                Button {
                    isTimetableSheetPresented = true
                } label: {
                    HStack(spacing: CampusSpacing.sm) {
                        Text("Ver grade de \(returnInfo.targetSemester)")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(highlightColor)

                        Spacer()

                        Image(systemName: "chevron.right")
                            .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                            .foregroundStyle(highlightColor)
                            .accessibilityHidden(true)
                    }
                    .frame(minHeight: minTouch)
                    .contentShape(Rectangle())
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .accessibilityLabel("Ver grade de \(returnInfo.targetSemester)")
            }
        }
    }

    @ViewBuilder
    private func upcomingCalendarEventsSection(selectedDateIso: String) -> some View {
        let sortedAll = viewModel.store.calendarEvents.sorted { $0.eventDate < $1.eventDate }
        let upcoming = sortedAll.filter { $0.eventDate >= selectedDateIso }
        let sourceEvents = upcoming.isEmpty ? sortedAll : upcoming
        let visibleEvents = showAllUpcomingEvents ? Array(sourceEvents.prefix(12)) : Array(sourceEvents.prefix(4))

        if !visibleEvents.isEmpty {
            VStack(alignment: .leading, spacing: CampusSpacing.md) {
                HStack(alignment: .center, spacing: CampusSpacing.sm) {
                    Text("Próximos no calendário")
                        .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                        .accessibilityAddTraits(.isHeader)

                    Spacer(minLength: CampusSpacing.xs)

                    if sourceEvents.count > 4 {
                        Button {
                            applyAgendaAnimation {
                                showAllUpcomingEvents.toggle()
                            }
                        } label: {
                            Text(showAllUpcomingEvents ? "Mostrar menos" : "Ver tudo")
                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                .foregroundStyle(highlightColor)
                                .frame(minHeight: minTouch)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                        .accessibilityLabel(showAllUpcomingEvents ? "Mostrar menos eventos do calendário" : "Ver todos os próximos eventos do calendário")
                    }
                }

                CampusGroupedList(
                    spacing: 14,
                    cornerRadius: CampusRadius.grouped,
                    padding: CampusSpacing.lg,
                    showDividers: false
                ) {
                    ForEach(visibleEvents) { event in
                        upcomingCalendarEventRow(event: event)
                    }
                }
            }
        }
    }

    private func upcomingCalendarEventRow(event: AcademicCalendarEvent) -> some View {
        let monthLower = event.monthShort.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()

        return Button {
            applyAgendaAnimation {
                viewModel.store.selectAgendaDate(event.eventDate)
            }
        } label: {
            HStack(alignment: .top, spacing: CampusSpacing.md) {
                VStack(alignment: .center, spacing: 1) {
                    Text(event.dayNumber)
                        .font(CampusTypography.tabular(size: 16, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(highlightColor)

                    Text(monthLower)
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                }
                .frame(width: 36)

                VStack(alignment: .leading, spacing: 2) {
                    Text(event.title)
                        .font(CampusTypography.font(size: 14, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)

                    Text(event.category)
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .frame(minHeight: minTouch - 8, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(event.dayNumber) de \(monthLower): \(event.title), \(event.category)")
        .accessibilityHint("Toque para ver este dia na agenda")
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
                        systemImage: spotlight.isOngoing ? "bolt" : "clock",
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

            let itemCountLabel = urgent.count == 1 ? "1 item" : "\(urgent.count) itens"

            Button {
                onOpenUrgentDeadlines?()
            } label: {
                CampusSurfaceCard(
                    cornerRadius: CampusRadius.card,
                    tint: toneColor,
                    interactive: true,
                    useSurface2: true,
                    padding: CampusSpacing.md + 2
                ) {
                    HStack(spacing: CampusSpacing.md) {
                        Image(systemName: "clock.badge.exclamationmark")
                            .font(CampusTheme.iconFont(size: 18, weight: .regular))
                            .foregroundStyle(toneColor)
                            .accessibilityHidden(true)

                        VStack(alignment: .leading, spacing: 2) {
                            Text("Radar de prazos urgentes (\(urgent.count))")
                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                                .lineLimit(1)

                            Text(summaryLine)
                                .font(CampusTypography.tabular(size: 12, weight: .medium, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .lineLimit(1)
                        }

                        Spacer(minLength: CampusSpacing.xs)

                        Image(systemName: "chevron.right")
                            .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                            .accessibilityHidden(true)
                    }
                }
            }
            .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
            .minimumTouchTarget(minTouch)
            .accessibilityElement(children: .combine)
            .accessibilityLabel("Radar de prazos urgentes: \(itemCountLabel). \(summaryLine)")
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
            countsToken = "\(classesLabel) · \(commitmentsFull)"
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

        (
            Text(summary.dateToken)
                .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
            + Text(" · \(summary.countsToken)")
                .font(CampusTypography.tabular(size: 14, weight: .medium, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
        )
        .lineLimit(allowWrap ? 2 : 1)
        .minimumScaleFactor(allowWrap ? 0.92 : 0.85)
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(summary.spokenDescription)
        .accessibilityAddTraits(.isHeader)
    }

    // MARK: Timeline Items (Opção A: 20pt Cards, 3pt Subject Bar, Zero 1px Dividers)

    @ViewBuilder
    private func timelineSection(items: [AgendaTimelineItem], spotlight: AgendaClassSpotlight?, selectedDateIso: String) -> some View {
        if items.isEmpty {
            CampusSurfaceCard(cornerRadius: CampusRadius.card, padding: CampusSpacing.sm) {
                CampusEmptyState(
                    systemImage: "sun.max",
                    title: "Dia livre no campus",
                    description: "Nenhuma aula ou compromisso agendado para este dia.",
                    actionTitle: "Agendar compromisso",
                    actionSystemImage: "plus",
                    onAction: {
                        viewModel.openAddCommitmentSheet()
                    }
                )
            }
        } else {
            LazyVStack(spacing: CampusSpacing.md) {
                ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                    let previousItem = index > 0 ? items[index - 1] : nil
                    if let freeGap = Self.freeWindowMinutesBetween(previous: previousItem, current: item) {
                        freeWindowIndicator(gapMinutes: freeGap)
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

    private func freeWindowIndicator(gapMinutes: Int) -> some View {
        HStack(spacing: CampusSpacing.xs + 2) {
            Image(systemName: "clock")
                .font(CampusTheme.iconFont(size: 11, weight: .regular))
                .accessibilityHidden(true)
            Text("Janela livre · \(Self.formatFreeWindowDuration(gapMinutes))")
                .font(CampusTypography.tabular(size: 11, weight: .medium, boldBoost: boldBoost))
        }
        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
        .padding(.leading, 54)
        .padding(.vertical, 2)
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func timelineRow(item: AgendaTimelineItem, inlineSpotlightBadge: String?) -> some View {
        let rawDeptColor = CampusTheme.departmentColor(for: item.colorKey)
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

        return HStack(alignment: .top, spacing: CampusSpacing.md) {
            VStack(alignment: .trailing, spacing: 2) {
                Text(item.startTime)
                    .font(CampusTypography.tabular(size: 14, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                Text(item.endTime)
                    .font(CampusTypography.tabular(size: 12, weight: .medium, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
            }
            .frame(width: 44, alignment: .trailing)
            .padding(.top, CampusSpacing.md + 2)

            Button {
                if item.isClassCheckInEnabled {
                    viewModel.openCheckInSheet(for: item)
                }
            } label: {
                CampusSurfaceCard(
                    cornerRadius: CampusRadius.card,
                    tint: cardBorderColor,
                    interactive: item.isClassCheckInEnabled,
                    useSurface2: isHighlightedClass,
                    padding: CampusSpacing.md + 2
                ) {
                    HStack(alignment: .top, spacing: CampusSpacing.md) {
                        Capsule(style: .continuous)
                            .fill(rawDeptColor)
                            .frame(width: 3)
                            .padding(.vertical, 2)
                            .accessibilityHidden(true)

                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            VStack(alignment: .leading, spacing: 3) {
                                HStack(spacing: CampusSpacing.xs + 2) {
                                    Text(item.department)
                                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                        .lineLimit(1)

                                    if let inlineSpotlightBadge {
                                        Text("· \(inlineSpotlightBadge)")
                                            .font(CampusTypography.tabular(size: 11, weight: .bold, boldBoost: boldBoost))
                                            .foregroundStyle(highlightColor)
                                            .lineLimit(1)
                                    }

                                    if isEad {
                                        Text("· EAD")
                                            .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.mathBlue)
                                            .lineLimit(1)
                                    }
                                }

                                Text(item.title)
                                    .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                                    .lineLimit(2)
                                    .multilineTextAlignment(.leading)
                            }

                            HStack(spacing: CampusSpacing.sm) {
                                HStack(spacing: 5) {
                                    Image(systemName: isEad ? "laptopcomputer" : "mappin.and.ellipse")
                                        .font(CampusTheme.iconFont(size: 12, weight: .regular))
                                        .accessibilityHidden(true)
                                    Text(isEad ? "A distância (EAD)" : (item.location.isEmpty ? "Local não definido" : item.location))
                                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                        .lineLimit(1)
                                }
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                                Spacer(minLength: CampusSpacing.xs)

                                Text(item.timeRangeLabel)
                                    .font(CampusTypography.tabular(size: 12, weight: .medium, boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                            }

                            let cleanProfessor = item.professor.trimmingCharacters(in: .whitespacesAndNewlines)
                            if !cleanProfessor.isEmpty || item.isCustomCommitment || !useBorderIndicator {
                                HStack(spacing: CampusSpacing.sm) {
                                    if !cleanProfessor.isEmpty {
                                        Text(cleanProfessor)
                                            .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                            .lineLimit(1)
                                    }

                                    Spacer(minLength: CampusSpacing.xs)

                                    if item.isCustomCommitment {
                                        Button(role: .destructive) {
                                            commitmentToDelete = item
                                        } label: {
                                            HStack(spacing: 4) {
                                                Image(systemName: "trash")
                                                    .font(CampusTheme.iconFont(size: 12, weight: .regular))
                                                Text("Excluir")
                                                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                            }
                                            .foregroundStyle(CampusSemanticColors.critical(for: colorScheme))
                                            .padding(.horizontal, CampusSpacing.sm)
                                            .padding(.vertical, 4)
                                            .contentShape(Rectangle())
                                        }
                                        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                                        .minimumTouchTarget(minTouch)
                                        .accessibilityLabel("Excluir compromisso \(item.title)")
                                    } else if !useBorderIndicator {
                                        statusInlineIndicator(for: item.attendanceStatus)
                                    }
                                }
                            }
                        }
                    }
                }
                .overlay {
                    if let cardBorderColor {
                        RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                            .strokeBorder(cardBorderColor, lineWidth: 1.5)
                    }
                }
            }
            .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
            .accessibilityElement(children: .combine)
            .accessibilityLabel(a11yDescription)
            .accessibilityActions {
                if item.isCustomCommitment {
                    Button("Excluir compromisso", role: .destructive) {
                        commitmentToDelete = item
                    }
                }
            }
        }
    }

    private func statusInlineIndicator(for status: AttendanceStatus) -> some View {
        let color = attendanceSemanticColor(for: status)
        let shortLabel: String = {
            switch status {
            case .attending: return "Presente"
            case .absent: return "Falta"
            case .cancelled: return "Cancelada"
            }
        }()

        return HStack(spacing: 5) {
            Circle()
                .fill(color)
                .frame(width: 6, height: 6)
                .accessibilityHidden(true)
            Text(shortLabel)
                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                .foregroundStyle(color)
        }
    }

    private func applyAgendaAnimation(_ updates: () -> Void) {
        if reduceMotion {
            updates()
        } else {
            withAnimation(CampusMotion.spatialSnappy(false)) {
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

// MARK: - Add Commitment Sheet (Opção A · 28pt Sheet, 12pt Controls & Inputs)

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
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    @State private var selectedCategory: String = "Grupo de estudos"
    @State private var title: String = "Grupo de estudos · Cálculo II"
    @State private var descriptionText: String = "Estudo colaborativo"
    @State private var startDate: Date = Calendar.current.date(bySettingHour: 16, minute: 0, second: 0, of: Date()) ?? Date()
    @State private var endDate: Date = Calendar.current.date(bySettingHour: 17, minute: 30, second: 0, of: Date()) ?? Date()
    @State private var location: String = "Biblioteca Central · Sala 03"

    private let categoryPresets: [(label: String, title: String, location: String, desc: String)] = [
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

    private var activeAccent: CampusAccentColor { appearance?.accentColor ?? .red }
    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var boldBoost: Bool { appearance?.accessibility.boldTextBoost ?? false }
    private var largeTouchTargets: Bool { appearance?.accessibility.largeTouchTargets ?? false }
    private var minTouch: CGFloat { appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget }
    private var reduceMotion: Bool { (appearance?.accessibility.reduceMotion ?? false) || systemReduceMotion }

    public var body: some View {
        let primary = activeAccent.primary(for: colorScheme)
        let highlight = activeAccent.highlight(for: colorScheme)
        let surfaceBg = CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: activeAccent)
        let closeVisualSize: CGFloat = largeTouchTargets ? 44 : 36

        VStack(spacing: 0) {
            // Header
            HStack(alignment: .top, spacing: CampusSpacing.md) {
                VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                    HStack(spacing: 6) {
                        Circle()
                            .fill(primary)
                            .frame(width: 7, height: 7)
                            .accessibilityHidden(true)

                        Text("AGENDA · \(activeCampus.city.uppercased())")
                            .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                            .tracking(0.8)
                            .foregroundStyle(highlight)
                    }

                    Text("Novo compromisso")
                        .font(CampusTypography.headlineMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                        .accessibilityAddTraits(.isHeader)

                    Text(selectedDateLabel)
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                Button(action: onCancel) {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 14, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .frame(width: closeVisualSize, height: closeVisualSize)
                        .background(
                            Circle()
                                .fill(activeAccent.surface2(for: colorScheme).opacity(0.85))
                        )
                        .overlay {
                            if hc {
                                Circle()
                                    .strokeBorder(
                                        CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activeAccent),
                                        lineWidth: 1.5
                                    )
                            }
                        }
                        .frame(minWidth: minTouch, minHeight: minTouch)
                        .contentShape(Rectangle())
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .accessibilityLabel("Fechar")
            }
            .padding(.horizontal, CampusSpacing.xl)
            .padding(.top, CampusSpacing.lg)
            .padding(.bottom, CampusSpacing.md)

            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    // Categoria chips
                    VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                        Text("Categoria")
                            .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: CampusSpacing.sm) {
                                ForEach(categoryPresets, id: \.label) { preset in
                                    let isSelected = selectedCategory == preset.label
                                    let chipShape = RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)

                                    Button {
                                        if reduceMotion {
                                            selectedCategory = preset.label
                                            title = preset.title
                                            location = preset.location
                                            descriptionText = preset.desc
                                        } else {
                                            withAnimation(CampusMotion.spatialSnappy(false)) {
                                                selectedCategory = preset.label
                                                title = preset.title
                                                location = preset.location
                                                descriptionText = preset.desc
                                            }
                                        }
                                    } label: {
                                        Text(preset.label)
                                            .font(CampusTypography.font(size: 13, weight: isSelected ? .semibold : .medium, boldBoost: boldBoost))
                                            .foregroundStyle(
                                                isSelected
                                                    ? highlight
                                                    : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent)
                                            )
                                            .padding(.horizontal, CampusSpacing.md)
                                            .frame(minHeight: 38)
                                            .background(
                                                chipShape.fill(
                                                    isSelected
                                                        ? activeAccent.surface2(for: colorScheme)
                                                        : surfaceBg
                                                )
                                            )
                                            .overlay(
                                                chipShape.strokeBorder(
                                                    isSelected
                                                        ? primary
                                                        : CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activeAccent),
                                                    lineWidth: isSelected ? 1.5 : (hc ? 1.5 : 1)
                                                )
                                            )
                                    }
                                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                                    .minimumTouchTarget(minTouch)
                                    .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                                }
                            }
                        }
                    }

                    // Inputs
                    VStack(alignment: .leading, spacing: CampusSpacing.md) {
                        inputField(
                            label: "Título",
                            systemImage: "pencil",
                            text: $title,
                            placeholder: "Ex.: Grupo de estudos"
                        )

                        // Data
                        VStack(alignment: .leading, spacing: CampusSpacing.xs + 2) {
                            Text("Data")
                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                            HStack(spacing: CampusSpacing.sm) {
                                Image(systemName: "calendar")
                                    .font(CampusTheme.iconFont(size: 15, weight: .regular))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                    .accessibilityHidden(true)

                                Text(selectedDateLabel)
                                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                                    .lineLimit(1)

                                Spacer()
                            }
                            .padding(.horizontal, CampusSpacing.md)
                            .frame(minHeight: minTouch)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                                    .fill(activeAccent.surface2(for: colorScheme).opacity(0.6))
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                                    .strokeBorder(
                                        CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activeAccent),
                                        lineWidth: hc ? 1.5 : 1
                                    )
                            )
                        }

                        // Side-by-side Horário início / Horário fim
                        HStack(spacing: CampusSpacing.md) {
                            timePickerBox(label: "Horário início", selection: $startDate, tint: primary)
                            timePickerBox(label: "Horário fim", selection: $endDate, tint: primary)
                        }

                        inputField(
                            label: "Local",
                            systemImage: "mappin.and.ellipse",
                            text: $location,
                            placeholder: "Ex.: Biblioteca Central"
                        )

                        inputField(
                            label: "Descrição",
                            systemImage: "text.alignleft",
                            text: $descriptionText,
                            placeholder: "Ex.: Monitoria ou observações"
                        )
                    }
                }
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.bottom, CampusSpacing.xl)
            }

            // Footer: Cancelar + Salvar
            HStack(spacing: CampusSpacing.md) {
                let btnShape = RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)

                Button(action: onCancel) {
                    Text("Cancelar")
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                        .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                        .background(btnShape.fill(surfaceBg))
                        .overlay(
                            btnShape.strokeBorder(
                                CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activeAccent),
                                lineWidth: hc ? 1.5 : 1
                            )
                        )
                        .contentShape(btnShape)
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))

                Button {
                    onSave(
                        title,
                        descriptionText,
                        Self.timeFormatter.string(from: startDate),
                        Self.timeFormatter.string(from: endDate),
                        location
                    )
                } label: {
                    Text("Salvar")
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .foregroundStyle(activeAccent.onPrimary(for: colorScheme))
                        .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                        .background(btnShape.fill(primary))
                        .contentShape(btnShape)
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .disabled(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                .opacity(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? 0.5 : 1.0)
            }
            .padding(.horizontal, CampusSpacing.xl)
            .padding(.top, CampusSpacing.md)
            .padding(.bottom, CampusSpacing.xl)
        }
        .background(surfaceBg.ignoresSafeArea())
        .presentationCornerRadius(CampusRadius.sheet)
        .preferredColorScheme(appearance?.resolvedColorScheme)
    }

    private func inputField(
        label: String,
        systemImage: String,
        text: Binding<String>,
        placeholder: String
    ) -> some View {
        let shape = RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
        return VStack(alignment: .leading, spacing: CampusSpacing.xs + 2) {
            Text(label)
                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

            HStack(spacing: CampusSpacing.sm) {
                Image(systemName: systemImage)
                    .font(CampusTheme.iconFont(size: 15, weight: .regular))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .frame(width: 20)
                    .accessibilityHidden(true)

                TextField(placeholder, text: text)
                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
            }
            .padding(.horizontal, CampusSpacing.md)
            .frame(minHeight: minTouch)
            .background(
                shape.fill(CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: activeAccent))
            )
            .overlay(
                shape.strokeBorder(
                    CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activeAccent),
                    lineWidth: hc ? 1.5 : 1
                )
            )
        }
    }

    private func timePickerBox(label: String, selection: Binding<Date>, tint: Color) -> some View {
        let shape = RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
        return VStack(alignment: .leading, spacing: CampusSpacing.xs + 2) {
            Text(label)
                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

            HStack(spacing: CampusSpacing.xs + 2) {
                Image(systemName: "clock")
                    .font(CampusTheme.iconFont(size: 14, weight: .regular))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .accessibilityHidden(true)

                DatePicker("", selection: selection, displayedComponents: .hourAndMinute)
                    .labelsHidden()
                    .tint(tint)

                Spacer(minLength: 0)
            }
            .padding(.horizontal, CampusSpacing.md)
            .frame(maxWidth: .infinity, minHeight: minTouch, alignment: .leading)
            .background(
                shape.fill(CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: activeAccent))
            )
            .overlay(
                shape.strokeBorder(
                    CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activeAccent),
                    lineWidth: hc ? 1.5 : 1
                )
            )
        }
    }
}
