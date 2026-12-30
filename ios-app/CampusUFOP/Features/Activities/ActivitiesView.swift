import SwiftUI

public struct ActivitiesView: View {
    public let isEmbeddedInStudies: Bool
    private var externalAddAssessmentPresented: Binding<Bool>?

    @Environment(CampusStore.self) private var store
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    private var externalSelectedTypes: Binding<Set<String>>?
    private var externalOnlyCompleted: Binding<Bool>?
    private var externalSelectedDiscipline: Binding<String>?
    private var externalScrollAnchor: Binding<String?>?
    private var externalSearchQuery: Binding<String>?

    @State private var fallbackSelectedTypes: Set<String> = []
    @State private var fallbackOnlyCompleted: Bool = false
    @State private var fallbackSelectedDisciplineFilter: String = "Todas as disciplinas"
    @State private var fallbackScrollAnchor: String? = nil
    @State private var fallbackSearchQuery: String = ""
    @State private var isFiltersSheetPresented: Bool = false
    @State private var isCompletedExpanded: Bool = false
    @State private var isAddAssessmentSheetPresented: Bool = false
    @State private var syllabusBannerMessage: String? = nil
    @State private var lastImportedAssessmentIds: [String] = []
    @State private var activeAssessmentDetail: AcademicActivityItem?
    @State private var openedDisciplineDetail: DisciplineDetail?
    @State private var assessmentPendingDelete: AcademicActivityItem?

    private let activityTypes = ["Prova", "Trabalho", "Seminário"]

    public init(
        isEmbeddedInStudies: Bool = false,
        externalAddAssessmentPresented: Binding<Bool>? = nil,
        selectedTypes: Binding<Set<String>>? = nil,
        onlyCompleted: Binding<Bool>? = nil,
        selectedDisciplineFilter: Binding<String>? = nil,
        scrollAnchor: Binding<String?>? = nil,
        searchQuery: Binding<String>? = nil
    ) {
        self.isEmbeddedInStudies = isEmbeddedInStudies
        self.externalAddAssessmentPresented = externalAddAssessmentPresented
        self.externalSelectedTypes = selectedTypes
        self.externalOnlyCompleted = onlyCompleted
        self.externalSelectedDiscipline = selectedDisciplineFilter
        self.externalScrollAnchor = scrollAnchor
        self.externalSearchQuery = searchQuery
    }

    private var selectedTypesBinding: Binding<Set<String>> {
        externalSelectedTypes ?? $fallbackSelectedTypes
    }

    private var onlyCompletedBinding: Binding<Bool> {
        externalOnlyCompleted ?? $fallbackOnlyCompleted
    }

    private var selectedDisciplineBinding: Binding<String> {
        externalSelectedDiscipline ?? $fallbackSelectedDisciplineFilter
    }

    private var scrollAnchorBinding: Binding<String?> {
        externalScrollAnchor ?? $fallbackScrollAnchor
    }

    private var searchQueryBinding: Binding<String> {
        externalSearchQuery ?? $fallbackSearchQuery
    }

    private var addAssessmentPresentedBinding: Binding<Bool> {
        externalAddAssessmentPresented ?? $isAddAssessmentSheetPresented
    }

    private var isRegular: Bool {
        horizontalSizeClass == .regular
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var availableDisciplineNames: [String] {
        let names = Array(Set(store.academicActivities.map(\.disciplineName))).sorted()
        return ["Todas as disciplinas"] + names
    }

    private var typeFilterButtonLabel: String {
        let currentTypes = selectedTypesBinding.wrappedValue
        let currentOnlyCompleted = onlyCompletedBinding.wrappedValue
        var parts: [String] = activityTypes.filter { currentTypes.contains($0) }.map {
            switch $0 {
            case "Prova": return "Provas"
            case "Trabalho": return "Trabalhos"
            default: return "Seminários"
            }
        }
        if currentOnlyCompleted {
            parts.append("Concluídas")
        }
        if parts.isEmpty { return "Todos os tipos" }
        if parts.count == 1 { return parts[0] }
        return "\(parts.count) filtros"
    }

    internal static func countActiveFilters(
        selectedTypes: Set<String>,
        onlyCompleted: Bool,
        selectedDiscipline: String
    ) -> Int {
        var count = selectedTypes.count
        if onlyCompleted { count += 1 }
        if selectedDiscipline != "Todas as disciplinas" { count += 1 }
        return count
    }

    internal static func filterActivities(
        _ items: [AcademicActivityItem],
        selectedTypes: Set<String>,
        onlyCompleted: Bool,
        selectedDiscipline: String,
        searchQuery: String,
        courseCodeById: [String: String]
    ) -> [AcademicActivityItem] {
        let normalizedQuery = searchQuery
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)

        return items.filter { item in
            let matchesType = selectedTypes.isEmpty
                || selectedTypes.contains(where: { $0.caseInsensitiveCompare(item.kind) == .orderedSame })
            let matchesCourse = selectedDiscipline == "Todas as disciplinas"
                || item.disciplineName == selectedDiscipline
            let matchesCompleted = !onlyCompleted || item.isCompleted
            let matchesQuery: Bool
            if normalizedQuery.isEmpty {
                matchesQuery = true
            } else {
                let code = courseCodeById[item.disciplineId] ?? ""
                let haystack = [item.title, item.disciplineName, code, item.kind]
                    .map { $0.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current) }
                matchesQuery = haystack.contains { $0.contains(normalizedQuery) }
            }
            return matchesType && matchesCourse && matchesCompleted && matchesQuery
        }
    }

    private var courseCodeById: [String: String] {
        Dictionary(uniqueKeysWithValues: store.disciplines.map { ($0.id, $0.code) })
    }

    private var activeFiltersCount: Int {
        Self.countActiveFilters(
            selectedTypes: selectedTypesBinding.wrappedValue,
            onlyCompleted: onlyCompletedBinding.wrappedValue,
            selectedDiscipline: selectedDisciplineBinding.wrappedValue
        )
    }

    private var baseFilteredActivities: [AcademicActivityItem] {
        Self.filterActivities(
            store.academicActivities,
            selectedTypes: selectedTypesBinding.wrappedValue,
            onlyCompleted: false,
            selectedDiscipline: selectedDisciplineBinding.wrappedValue,
            searchQuery: searchQueryBinding.wrappedValue,
            courseCodeById: courseCodeById
        )
    }

    private func groupedPendingHorizons(
        for pendingItems: [AcademicActivityItem],
        today: Date,
        calendar: Calendar
    ) -> [(horizon: ActivityHorizon, items: [AcademicActivityItem])] {
        let weekCutoff = calendar.date(byAdding: .day, value: 7, to: today) ?? today
        var overdue: [AcademicActivityItem] = []
        var thisWeek: [AcademicActivityItem] = []
        var upcoming: [AcademicActivityItem] = []

        for item in pendingItems {
            if let due = CampusStore.parseIsoDate(item.dueDate) {
                let dueStart = calendar.startOfDay(for: due)
                if dueStart < today {
                    overdue.append(item)
                } else if dueStart <= weekCutoff {
                    thisWeek.append(item)
                } else {
                    upcoming.append(item)
                }
            } else {
                upcoming.append(item)
            }
        }

        var result: [(horizon: ActivityHorizon, items: [AcademicActivityItem])] = []
        if !overdue.isEmpty { result.append((.overdue, overdue)) }
        if !thisWeek.isEmpty { result.append((.thisWeek, thisWeek)) }
        if !upcoming.isEmpty { result.append((.upcoming, upcoming)) }
        return result
    }

    public var body: some View {
        Group {
            if isEmbeddedInStudies {
                activitiesBodyContent
            } else {
                NavigationStack {
                    activitiesBodyContent
                        #if os(iOS)
                        .navigationBarHidden(true)
                        #endif
                }
            }
        }
    }

    private var activitiesBodyContent: some View {
        let currentOnlyCompleted = onlyCompletedBinding.wrappedValue
        let base = baseFilteredActivities
        let filtered = base.filter { currentOnlyCompleted ? $0.isCompleted : !$0.isCompleted }
        let completed = base.filter(\.isCompleted)
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: Date())
        let horizons = groupedPendingHorizons(for: filtered, today: today, calendar: calendar)

        return ZStack {
            if !isEmbeddedInStudies {
                LiquidGlassBackdrop(accent: appearance?.accentColor ?? .red, highContrast: hc)
            }

            ScrollView(.vertical, showsIndicators: false) {
                LazyVStack(alignment: .leading, spacing: CampusSpacing.lg + 2) {
                    if !isEmbeddedInStudies {
                        ActivitiesHeaderView(
                            semesterFilter: store.selectedSemesterFilter,
                            pendingCount: store.pendingAssessmentsCount,
                            completedCount: store.completedAssessmentsCount,
                            onAddAssessment: { isAddAssessmentSheetPresented = true }
                        )
                        .id("activities_header")
                    }

                    CampusSearchWithFilterBar(
                        query: searchQueryBinding,
                        placeholder: "Buscar atividade, disciplina ou tipo...",
                        activeFilterCount: activeFiltersCount,
                        onOpenFilters: { isFiltersSheetPresented = true },
                        searchAccessibilityLabel: "Buscar atividade, disciplina ou tipo"
                    )
                    .id("activities_filter_bar")

                    ActivitiesListSectionView(
                        filteredItems: filtered,
                        completedItems: completed,
                        horizons: horizons,
                        onlyCompleted: currentOnlyCompleted,
                        isRegular: isRegular,
                        today: today,
                        calendar: calendar,
                        isCompletedExpanded: $isCompletedExpanded,
                        onAddAssessment: { addAssessmentPresentedBinding.wrappedValue = true },
                        onSelectActivity: { item in activeAssessmentDetail = item },
                        onToggleCompleted: { assessmentId in
                            withAnimation(.spring(response: 0.25, dampingFraction: 0.8)) {
                                _ = store.toggleAssessmentCompleted(assessmentId: assessmentId)
                            }
                        }
                    )
                    .id("activities_list")
                }
                .scrollTargetLayout()
                .padding(.horizontal, isRegular ? CampusSpacing.xxl : CampusSpacing.lg + 2)
                .padding(.top, isEmbeddedInStudies ? CampusSpacing.xs : CampusSpacing.md)
                .padding(.bottom, isRegular ? 32 : 108)
                .campusReadableWidth(isRegular ? 1040 : .infinity)
            }
            .scrollPosition(id: scrollAnchorBinding)

            if let message = syllabusBannerMessage {
                VStack {
                    Spacer()
                    syllabusImportDarkSnackbar(message: message)
                        .padding(.horizontal, isRegular ? CampusSpacing.xxl : CampusSpacing.lg)
                        .padding(.bottom, isRegular ? 24 : 96)
                        .campusReadableWidth(isRegular ? 680 : .infinity)
                }
                .transition(CampusMotion.bottomSheetTransition(reduceMotion))
                .zIndex(20)
            }
        }
        .sheet(isPresented: $isFiltersSheetPresented) {
            ActivitiesFilterSheetView(
                activityTypes: activityTypes,
                availableDisciplineNames: availableDisciplineNames,
                selectedTypes: selectedTypesBinding,
                onlyCompleted: onlyCompletedBinding,
                selectedDisciplineFilter: selectedDisciplineBinding,
                onClose: { isFiltersSheetPresented = false }
            )
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .sheet(isPresented: addAssessmentPresentedBinding) {
            AddAssessmentSheetView(
                store: store,
                disciplines: store.disciplines,
                onSyllabusImported: { message, _ in
                    syllabusBannerMessage = message
                    addAssessmentPresentedBinding.wrappedValue = false
                },
                onSyllabusImportedWithIds: { message, _, importedIds in
                    syllabusBannerMessage = message
                    lastImportedAssessmentIds = importedIds
                    addAssessmentPresentedBinding.wrappedValue = false
                },
                onSave: { courseId, title, kind, dueDate, dueTime in
                    if reduceMotion {
                        _ = store.createAssessment(
                            courseId: courseId,
                            title: title,
                            kind: kind,
                            dueDate: dueDate,
                            dueTime: dueTime
                        )
                    } else {
                        withAnimation(CampusMotion.standard(false)) {
                            _ = store.createAssessment(
                                courseId: courseId,
                                title: title,
                                kind: kind,
                                dueDate: dueDate,
                                dueTime: dueTime
                            )
                        }
                    }
                    addAssessmentPresentedBinding.wrappedValue = false
                },
                onCancel: {
                    addAssessmentPresentedBinding.wrappedValue = false
                }
            )
            .presentationDetents([.large, .fraction(0.88)])
            .presentationDragIndicator(.visible)
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .sheet(item: $activeAssessmentDetail) { item in
            AssessmentDetailSheetView(
                activity: item,
                store: store,
                onOpenDiscipline: { disciplineId in
                    activeAssessmentDetail = nil
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                        openedDisciplineDetail = store.getDisciplineDetail(disciplineId: disciplineId)
                    }
                },
                onRequestDelete: { target in
                    activeAssessmentDetail = nil
                    assessmentPendingDelete = target
                },
                onClose: {
                    activeAssessmentDetail = nil
                }
            )
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .sheet(item: $openedDisciplineDetail) { detail in
            DisciplineDetailSheetView(
                detail: detail,
                store: store,
                onUpdateNotes: { updatedNotes in
                    store.updateDisciplineNotes(disciplineId: detail.summary.id, notes: updatedNotes)
                },
                onDeleteCourse: {
                    store.deleteCourse(courseId: detail.summary.id)
                },
                onClose: {
                    openedDisciplineDetail = nil
                }
            )
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .confirmationDialog(
            "Excluir avaliação?",
            isPresented: Binding(
                get: { assessmentPendingDelete != nil },
                set: { if !$0 { assessmentPendingDelete = nil } }
            ),
            titleVisibility: .visible,
            presenting: assessmentPendingDelete
        ) { item in
            Button("Excluir avaliação", role: .destructive) {
                withAnimation(.snappy) {
                    store.deleteAssessment(assessmentId: item.id)
                }
                assessmentPendingDelete = nil
            }
            Button("Cancelar", role: .cancel) {
                assessmentPendingDelete = nil
            }
        } message: { item in
            Text("Deseja remover '\(item.title)' de \(item.disciplineName)?")
        }
    }

    private func syllabusImportDarkSnackbar(message: String) -> some View {
        let activePalette = appearance?.accentColor ?? .red
        let snackbarBg = colorScheme == .dark ? Color(hex: 0x2B272A) : Color(hex: 0x1C191B)
        let undoColor = activePalette.highlight(for: .dark)

        return HStack(spacing: CampusSpacing.md) {
            Text(message)
                .font(CampusTheme.font(size: 13, weight: .medium, boldBoost: boldBoost))
                .foregroundStyle(Color.white)
                .lineLimit(3)
                .frame(maxWidth: .infinity, alignment: .leading)

            if !lastImportedAssessmentIds.isEmpty {
                Button {
                    let idsToUndo = lastImportedAssessmentIds
                    lastImportedAssessmentIds = []
                    for id in idsToUndo {
                        store.deleteAssessment(assessmentId: id)
                    }
                    if reduceMotion {
                        syllabusBannerMessage = nil
                    } else {
                        withAnimation(CampusMotion.fast(false)) {
                            syllabusBannerMessage = nil
                        }
                    }
                } label: {
                    Text("Desfazer")
                        .font(CampusTheme.font(size: 13, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(undoColor)
                        .padding(.horizontal, CampusSpacing.sm)
                        .minimumTouchTarget(minTouch)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Desfazer importação do plano de ensino")
            }

            Button {
                if reduceMotion {
                    syllabusBannerMessage = nil
                    lastImportedAssessmentIds = []
                } else {
                    withAnimation(CampusMotion.fast(false)) {
                        syllabusBannerMessage = nil
                        lastImportedAssessmentIds = []
                    }
                }
            } label: {
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                    .foregroundStyle(Color.white.opacity(0.75))
                    .frame(minWidth: minTouch, minHeight: minTouch)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Fechar aviso")
        }
        .padding(.leading, CampusSpacing.lg)
        .padding(.trailing, CampusSpacing.xs)
        .padding(.vertical, CampusSpacing.sm)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                .fill(snackbarBg)
                .shadow(color: Color.black.opacity(0.22), radius: 10, x: 0, y: 4)
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                .strokeBorder(hc ? Color.white.opacity(0.6) : Color.white.opacity(0.08), lineWidth: hc ? 1.5 : 1)
        )
    }
}
