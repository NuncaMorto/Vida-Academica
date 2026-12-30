import SwiftUI

public struct DisciplinesView: View {
    @Bindable public var viewModel: DisciplinesViewModel
    public let onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)?
    public let isEmbeddedInStudies: Bool

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    private var externalSearchQuery: Binding<String>?
    private var externalScrollAnchor: Binding<String?>?
    @State private var fallbackSearchQuery: String = ""
    @State private var fallbackScrollAnchor: String? = nil
    @State private var isFiltersSheetPresented: Bool = false

    private var searchQueryBinding: Binding<String> {
        externalSearchQuery ?? $fallbackSearchQuery
    }

    private var scrollAnchorBinding: Binding<String?> {
        externalScrollAnchor ?? $fallbackScrollAnchor
    }

    private var isRegular: Bool {
        horizontalSizeClass == .regular
    }

    private var gridColumns: [GridItem] {
        [GridItem(.adaptive(minimum: isRegular ? 200 : 140), spacing: 12)]
    }

    public init(
        viewModel: DisciplinesViewModel,
        onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)? = nil,
        isEmbeddedInStudies: Bool = false,
        searchQuery: Binding<String>? = nil,
        scrollAnchor: Binding<String?>? = nil
    ) {
        self.viewModel = viewModel
        self.onOpenLocationInMap = onOpenLocationInMap
        self.isEmbeddedInStudies = isEmbeddedInStudies
        self.externalSearchQuery = searchQuery
        self.externalScrollAnchor = scrollAnchor
    }

    private var resolvedAccent: CampusAccentColor { appearance?.accentColor ?? .red }
    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var reduceMotion: Bool { systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false) }
    private var boldBoost: Bool { appearance?.accessibility.boldTextBoost ?? false }
    private var largeTouchTargets: Bool { appearance?.accessibility.largeTouchTargets ?? false }
    private var minTouch: CGFloat { appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget }
    private var isBarsMode: Bool { viewModel.store.disciplinesLayoutMode == "bars" }

    private var activeFiltersCount: Int {
        var count = 0
        if viewModel.departmentFilter != "Todos os departamentos" {
            count += 1
        }
        if let defaultSemester = viewModel.availableSemesters.first,
           viewModel.semesterFilter != defaultSemester {
            count += 1
        }
        return count
    }

    private var displayedDisciplines: [DisciplineSummaryCard] {
        let needle = searchQueryBinding.wrappedValue.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let base = viewModel.disciplines
        guard !needle.isEmpty else { return base }
        return base.filter { card in
            card.name.lowercased().contains(needle)
                || card.code.lowercased().contains(needle)
                || card.professor.lowercased().contains(needle)
                || card.department.lowercased().contains(needle)
        }
    }

    public var body: some View {
        ZStack {
            if !isEmbeddedInStudies {
                LiquidGlassBackdrop(accent: resolvedAccent, highContrast: hc)
            }

            HStack(alignment: .top, spacing: 0) {
                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                        if !isEmbeddedInStudies {
                            headerSection
                                .id("disciplines_header")
                        }
                        searchAndControlsRow
                            .id("disciplines_search")
                        disciplinesCollectionSection
                            .id("disciplines_collection")
                        footerLegendSection
                            .id("disciplines_footer")
                    }
                    .scrollTargetLayout()
                    .padding(.horizontal, CampusSpacing.xl)
                    .padding(.top, isEmbeddedInStudies ? CampusSpacing.xs : CampusSpacing.lg)
                    .padding(.bottom, isRegular ? 32 : 108)
                    .frame(maxWidth: .infinity, alignment: .topLeading)
                }
                .scrollPosition(id: scrollAnchorBinding)

                if isRegular, let detail = viewModel.activeDisciplineDetail {
                    Divider()
                        .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))

                    DisciplineDetailSheetView(
                        detail: detail,
                        store: viewModel.store,
                        onUpdateNotes: { updatedNotes in
                            viewModel.saveDisciplineNotes(disciplineId: detail.summary.id, notes: updatedNotes)
                        },
                        onDeleteCourse: {
                            viewModel.deleteCourse(courseId: detail.summary.id)
                        },
                        onOpenLocationInMap: onOpenLocationInMap.map { handler in
                            { request in
                                viewModel.dismissDisciplineDetail()
                                handler(request)
                            }
                        },
                        onClose: {
                            viewModel.dismissDisciplineDetail()
                        }
                    )
                    .frame(width: 420)
                    .transition(.move(edge: .trailing).combined(with: .opacity))
                }
            }
        }
        .sheet(item: selectedDisciplineBinding) { detail in
            DisciplineDetailSheetView(
                detail: detail,
                store: viewModel.store,
                onUpdateNotes: { updatedNotes in
                    viewModel.saveDisciplineNotes(disciplineId: detail.summary.id, notes: updatedNotes)
                },
                onDeleteCourse: {
                    viewModel.deleteCourse(courseId: detail.summary.id)
                },
                onOpenLocationInMap: onOpenLocationInMap.map { handler in
                    { request in
                        viewModel.dismissDisciplineDetail()
                        handler(request)
                    }
                },
                onClose: {
                    viewModel.dismissDisciplineDetail()
                }
            )
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .sheet(isPresented: $viewModel.isTimetablePresented) {
            TimetableGridView(
                store: viewModel.store,
                onOpenLocationInMap: onOpenLocationInMap.map { handler in
                    { request in
                        viewModel.dismissTimetable()
                        handler(request)
                    }
                },
                onClose: {
                    viewModel.dismissTimetable()
                }
            )
        }
        .sheet(isPresented: $isFiltersSheetPresented) {
            filtersSheetContent
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
                .presentationCornerRadius(CampusRadius.sheet)
        }
        .sheet(isPresented: $viewModel.isAddCoursePresented) {
            AddCourseSheetView(
                semester: viewModel.semesterFilter,
                onSave: { departmentId, name, professor, workloadHours, colorHex, isEad, initialSlot in
                    _ = try viewModel.createCourse(
                        semester: viewModel.semesterFilter,
                        departmentId: departmentId,
                        name: name,
                        professor: professor,
                        workloadHours: workloadHours,
                        colorOverrideHex: colorHex,
                        isEad: isEad,
                        initialSlot: initialSlot
                    )
                },
                onCancel: {
                    viewModel.dismissAddCourseSheet()
                }
            )
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .onAppear {
            consumePendingTimetableRequest()
        }
        .onChange(of: viewModel.store.requestedTimetablePresentation) { _, requested in
            if requested {
                consumePendingTimetableRequest()
            }
        }
    }

    private func consumePendingTimetableRequest() {
        guard viewModel.store.requestedTimetablePresentation else { return }
        viewModel.store.requestedTimetablePresentation = false
        viewModel.openTimetable()
    }

    private var selectedDisciplineBinding: Binding<DisciplineDetail?> {
        Binding(
            get: { isRegular ? nil : viewModel.activeDisciplineDetail },
            set: { newValue in
                if newValue == nil {
                    viewModel.dismissDisciplineDetail()
                }
            }
        )
    }

    // MARK: - Header

    private var headerSection: some View {
        let count = viewModel.disciplines.count
        let sem = viewModel.semesterFilter.isEmpty ? "2026.2" : viewModel.semesterFilter
        let subtitle = count == 1 ? "\(sem) · 1 matéria" : "\(sem) · \(count) matérias"
        return CampusPageHeader(
            title: "Disciplinas",
            subtitle: subtitle
        ) {
            CampusHeaderIconAction(
                systemImage: "plus",
                accessibilityLabel: "Adicionar disciplina"
            ) {
                viewModel.openAddCourseSheet()
            }
        }
    }

    // MARK: - Compact Search + Filters + Quick Overflow (Grade / Matriz)

    private var searchAndControlsRow: some View {
        CampusSearchWithFilterBar(
            query: searchQueryBinding,
            placeholder: "Buscar disciplina...",
            activeFilterCount: activeFiltersCount,
            onOpenFilters: {
                isFiltersSheetPresented = true
            },
            searchAccessibilityLabel: "Buscar disciplina ou professor",
            filterAccessibilityLabel: activeFiltersCount > 0
                ? "Abrir filtros (\(activeFiltersCount) ativos)"
                : "Abrir filtros e visualização"
        )
    }

    private var filtersSheetContent: some View {
        CampusSheetScaffold(
            title: "Filtros e visualização",
            subtitle: "Semestre \(viewModel.semesterFilter)",
            onClose: { isFiltersSheetPresented = false }
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.xl) {
                    VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                        Text("Departamento")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .accessibilityAddTraits(.isHeader)

                        CampusFilterBar {
                            ForEach(viewModel.availableDepartments, id: \.self) { department in
                                let shortLabel: String = {
                                    if department == "Todos os departamentos" { return "Todos" }
                                    let acronym = CampusStore.departmentAcronym(from: department)
                                    return acronym.isEmpty ? department : acronym
                                }()
                                CampusFilterChip(
                                    title: shortLabel,
                                    isSelected: viewModel.departmentFilter == department
                                ) {
                                    applyDisciplinesAnimation {
                                        viewModel.departmentFilter = department
                                    }
                                }
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                        Text("Semestre")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .accessibilityAddTraits(.isHeader)

                        CampusFilterBar {
                            ForEach(viewModel.availableSemesters, id: \.self) { semester in
                                CampusFilterChip(
                                    title: semester,
                                    isSelected: viewModel.semesterFilter == semester
                                ) {
                                    applyDisciplinesAnimation {
                                        viewModel.semesterFilter = semester
                                    }
                                }
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                        Text("Modo de exibição")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .accessibilityAddTraits(.isHeader)

                        CampusFilterBar {
                            CampusFilterChip(
                                title: "Grade",
                                isSelected: !isBarsMode,
                                systemImage: "square.grid.2x2.fill"
                            ) {
                                applyDisciplinesAnimation {
                                    viewModel.store.disciplinesLayoutMode = "grid"
                                }
                            }

                            CampusFilterChip(
                                title: "Barras",
                                isSelected: isBarsMode,
                                systemImage: "list.bullet"
                            ) {
                                applyDisciplinesAnimation {
                                    viewModel.store.disciplinesLayoutMode = "bars"
                                }
                            }
                        }
                    }
                }
                .padding(CampusSpacing.lg)
            }
        } footer: {
            HStack(spacing: CampusSpacing.md) {
                Spacer()

                if activeFiltersCount > 0 {
                    Button {
                        applyDisciplinesAnimation {
                            viewModel.departmentFilter = "Todos os departamentos"
                            if let defaultSemester = viewModel.availableSemesters.first {
                                viewModel.semesterFilter = defaultSemester
                            }
                        }
                    } label: {
                        Text("Limpar")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(resolvedAccent.highlight(for: colorScheme))
                            .padding(.horizontal, CampusSpacing.md)
                            .minimumTouchTarget(minTouch)
                    }
                    .buttonStyle(.plain)
                }

                LiquidGlassPrimaryButton(
                    tint: resolvedAccent.primary(for: colorScheme),
                    foreground: resolvedAccent.onPrimary(for: colorScheme),
                    minHeight: minTouch
                ) {
                    isFiltersSheetPresented = false
                } label: {
                    Text("Concluir")
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .padding(.horizontal, CampusSpacing.xl)
                }
            }
        }
    }

    private func applyDisciplinesAnimation(_ updates: () -> Void) {
        if reduceMotion {
            updates()
        } else {
            withAnimation(.spring(response: 0.25, dampingFraction: 0.85)) {
                updates()
            }
        }
    }

    // MARK: - Disciplines Collection (Grouped List vs Grid, Option A without 1px dividers)

    @ViewBuilder
    private var disciplinesCollectionSection: some View {
        let items = displayedDisciplines
        if items.isEmpty {
            CampusSurfaceCard(padding: CampusSpacing.sm) {
                CampusEmptyState(
                    systemImage: "books.vertical",
                    title: "Nenhuma disciplina encontrada",
                    description: "Ajuste os filtros ou toque em + para adicionar.",
                    actionTitle: "Adicionar disciplina",
                    actionSystemImage: "plus",
                    onAction: {
                        viewModel.openAddCourseSheet()
                    }
                )
            }
        } else if isBarsMode {
            CampusGroupedList(
                spacing: CampusSpacing.xs,
                cornerRadius: CampusRadius.grouped,
                padding: CampusSpacing.sm,
                showDividers: false
            ) {
                ForEach(items) { card in
                    Button {
                        viewModel.openDisciplineDetail(card)
                    } label: {
                        disciplineGroupedListRow(card)
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .campusHoverLift()
                    .id("bars-\(card.id)")
                }
            }
        } else {
            LazyVGrid(columns: gridColumns, spacing: 12) {
                ForEach(items) { card in
                    Button {
                        viewModel.openDisciplineDetail(card)
                    } label: {
                        disciplineGridCard(card)
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .campusHoverLift()
                    .id("grid-\(card.id)")
                }
            }
        }
    }

    private func disciplineCodeDotLine(_ card: DisciplineSummaryCard, isEad: Bool) -> some View {
        let deptColor = CampusTheme.departmentColor(for: card.colorKey)
        let metaText: String = {
            var parts: [String] = []
            if !card.code.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                parts.append(card.code.trimmingCharacters(in: .whitespacesAndNewlines))
            }
            if card.workloadHours > 0 {
                parts.append("\(card.workloadHours)h")
            }
            if isEad {
                parts.append("EAD")
            }
            return parts.joined(separator: " · ")
        }()

        return HStack(spacing: 6) {
            Circle()
                .fill(deptColor)
                .frame(width: 6, height: 6)
                .accessibilityHidden(true)

            Text(metaText)
                .font(CampusTheme.tabularFont(size: 11, weight: .medium, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .lineLimit(1)
        }
    }

    private func disciplineScheduleSubtitle(_ card: DisciplineSummaryCard, isEad: Bool) -> String {
        if isEad {
            return "EAD · Ensino a distância"
        }
        let slots = viewModel.store.listCourseSlots(courseId: card.id)
        if !slots.isEmpty {
            let sorted = slots.sorted {
                if $0.dayOfWeek != $1.dayOfWeek { return $0.dayOfWeek < $1.dayOfWeek }
                return $0.startTime < $1.startTime
            }
            var seenDays: [String] = []
            for slot in sorted {
                let d = String(slot.dayLabel.trimmingCharacters(in: .whitespacesAndNewlines).prefix(3)).capitalized
                if !d.isEmpty && !seenDays.contains(d) {
                    seenDays.append(d)
                }
            }
            let daysJoined = seenDays.joined(separator: "/")
            let primarySlot = sorted[0]
            let cleanRoom = primarySlot.room.trimmingCharacters(in: .whitespacesAndNewlines)
            let cleanBuilding = primarySlot.building.trimmingCharacters(in: .whitespacesAndNewlines)
            let loc: String = {
                if !cleanBuilding.isEmpty && !cleanRoom.isEmpty {
                    return "\(cleanBuilding) · \(cleanRoom)"
                }
                return cleanBuilding.isEmpty ? cleanRoom : cleanBuilding
            }()
            if !loc.isEmpty {
                return "\(daysJoined) \(primarySlot.startTime) · \(loc)"
            }
            return "\(daysJoined) \(primarySlot.startTime)"
        }
        let cleanLoc = card.location.trimmingCharacters(in: .whitespacesAndNewlines)
        return cleanLoc.isEmpty ? "Horário a definir" : cleanLoc
    }

    // MARK: - Grid Card (Option A: clean surface, 6pt dot metadata, tabular absences)

    private func disciplineGridCard(_ card: DisciplineSummaryCard) -> some View {
        let riskLevel = CampusTheme.semanticAbsenceRiskLevel(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences)
        let riskColor = CampusTheme.semanticAbsenceRiskColor(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences, scheme: colorScheme)
        let riskLabel = CampusTheme.semanticAbsenceRiskLabel(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences)
        let progress = card.maxAbsences > 0 ? min(1.0, max(0.0, Double(card.currentAbsences) / Double(card.maxAbsences))) : 0
        let absencePct = card.maxAbsences > 0 ? max(0, Int((Double(card.currentAbsences) * 100.0) / Double(card.maxAbsences))) : 0
        let isEad = viewModel.store.isCourseEad(card.id)

        return VStack(alignment: .leading, spacing: 10) {
            VStack(alignment: .leading, spacing: 4) {
                disciplineCodeDotLine(card, isEad: isEad)

                Text(card.name)
                    .font(CampusTheme.font(size: 14, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: resolvedAccent))
                    .lineLimit(3)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .topLeading)
            }

            Spacer(minLength: 4)

            VStack(alignment: .leading, spacing: 6) {
                HStack(alignment: .firstTextBaseline, spacing: 4) {
                    Text("\(card.currentAbsences)/\(card.maxAbsences)")
                        .font(CampusTheme.tabularFont(size: 16, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(riskLevel > 0 ? riskColor : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: resolvedAccent))
                        .lineLimit(1)

                    Spacer(minLength: 2)

                    Text(riskLevel >= 1 ? riskLabel : "\(absencePct)% faltas")
                        .font(CampusTheme.tabularFont(size: 11, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(riskLevel > 0 ? riskColor : CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .lineLimit(1)
                }

                GeometryReader { proxy in
                    ZStack(alignment: .leading) {
                        Capsule(style: .continuous)
                            .fill(resolvedAccent.outlineVariant(for: colorScheme).opacity(0.45))
                            .frame(height: 3)

                        if progress > 0 {
                            Capsule(style: .continuous)
                                .fill(riskColor)
                                .frame(width: max(6, proxy.size.width * progress), height: 3)
                        }
                    }
                }
                .frame(height: 3)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .frame(maxWidth: .infinity, minHeight: 124, alignment: .topLeading)
        .liquidGlassCard(cornerRadius: CampusRadius.card, interactive: true, highContrast: hc)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(card.name), \(card.code), \(card.currentAbsences) de \(card.maxAbsences) faltas, situação \(riskLabel)")
    }

    // MARK: - Grouped List Row (Option A: zero 1px dividers, 6pt dot, tabular absences on right)

    private func disciplineGroupedListRow(_ card: DisciplineSummaryCard) -> some View {
        let riskLevel = CampusTheme.semanticAbsenceRiskLevel(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences)
        let riskColor = CampusTheme.semanticAbsenceRiskColor(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences, scheme: colorScheme)
        let riskLabel = CampusTheme.semanticAbsenceRiskLabel(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences)
        let absencePct = card.maxAbsences > 0 ? max(0, Int((Double(card.currentAbsences) * 100.0) / Double(card.maxAbsences))) : 0
        let isEad = viewModel.store.isCourseEad(card.id)
        let scheduleSubtitle = disciplineScheduleSubtitle(card, isEad: isEad)
        let minRowHeight: CGFloat = largeTouchTargets ? 64 : 56

        return HStack(alignment: .center, spacing: CampusSpacing.md) {
            VStack(alignment: .leading, spacing: 2) {
                disciplineCodeDotLine(card, isEad: isEad)

                Text(card.name)
                    .font(CampusTheme.font(size: 15, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: resolvedAccent))
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)

                Text(scheduleSubtitle)
                    .font(CampusTheme.font(size: 12, weight: .regular, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            VStack(alignment: .trailing, spacing: 2) {
                Text("\(card.currentAbsences)/\(card.maxAbsences)")
                    .font(CampusTheme.tabularFont(size: 15, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(riskLevel > 0 ? riskColor : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: resolvedAccent))
                    .lineLimit(1)

                Text(riskLevel >= 1 ? riskLabel : "\(absencePct)% faltas")
                    .font(CampusTheme.tabularFont(size: 11, weight: .medium, boldBoost: boldBoost))
                    .foregroundStyle(riskLevel > 0 ? riskColor : CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .lineLimit(1)
            }
        }
        .padding(.horizontal, CampusSpacing.md)
        .padding(.vertical, 10)
        .frame(maxWidth: .infinity, minHeight: minRowHeight, alignment: .leading)
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(card.name), \(card.code), \(scheduleSubtitle), \(card.currentAbsences) de \(card.maxAbsences) faltas, situação \(riskLabel)")
    }

    // MARK: - Footer

    private var footerLegendSection: some View {
        let totalCancelled = viewModel.disciplines.reduce(0) { $0 + $1.cancelledClasses }

        return Text(
            totalCancelled > 0
                ? "Aulas canceladas (\(totalCancelled)) não somam faltas. Marcações na Agenda atualizam estes números."
                : "Aulas canceladas não somam faltas. Marcações na Agenda atualizam estes números."
        )
        .font(CampusTheme.tabularFont(size: 12, weight: .regular, boldBoost: boldBoost))
        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
        .padding(.top, 4)
    }
}

#Preview("DisciplinesView - Light") {
    let store = CampusStore()
    DisciplinesView(viewModel: DisciplinesViewModel(store: store))
        .preferredColorScheme(.light)
}

#Preview("DisciplinesView - Dark") {
    let store = CampusStore()
    DisciplinesView(viewModel: DisciplinesViewModel(store: store))
        .preferredColorScheme(.dark)
}
