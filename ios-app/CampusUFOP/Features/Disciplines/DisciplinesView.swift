import SwiftUI

public struct DisciplinesView: View {
    @Bindable public var viewModel: DisciplinesViewModel
    public let onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)?

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var searchQuery: String = ""
    @State private var isMatrixPresented: Bool = false
    @State private var isFiltersSheetPresented: Bool = false

    private var isRegular: Bool {
        horizontalSizeClass == .regular
    }

    private var gridColumns: [GridItem] {
        [GridItem(.adaptive(minimum: isRegular ? 200 : 140), spacing: 12)]
    }

    public init(
        viewModel: DisciplinesViewModel,
        onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)? = nil
    ) {
        self.viewModel = viewModel
        self.onOpenLocationInMap = onOpenLocationInMap
    }

    private var resolvedAccent: CampusAccentColor { appearance?.accentColor ?? .red }
    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var reduceMotion: Bool { appearance?.accessibility.reduceMotion ?? false }
    private var boldBoost: Bool { appearance?.accessibility.boldTextBoost ?? false }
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
        let needle = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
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
            LiquidGlassBackdrop(accent: resolvedAccent, highContrast: hc)

            HStack(alignment: .top, spacing: 0) {
                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                        headerSection
                        searchAndControlsRow
                        disciplinesCollectionSection
                        footerLegendSection
                    }
                    .padding(.horizontal, CampusSpacing.xl)
                    .padding(.top, CampusSpacing.lg)
                    .padding(.bottom, isRegular ? 32 : 108)
                    .frame(maxWidth: .infinity, alignment: .topLeading)
                }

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
            .presentationCornerRadius(30)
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
        .sheet(isPresented: $isMatrixPresented) {
            CurriculumMatrixView(
                store: viewModel.store,
                allowCourseSelection: false,
                onClose: {
                    isMatrixPresented = false
                }
            )
            .presentationCornerRadius(30)
        }
        .sheet(isPresented: $isFiltersSheetPresented) {
            filtersSheetContent
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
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
            .presentationCornerRadius(30)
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
        CampusPageHeader(
            title: "Disciplinas",
            subtitle: "Semestre \(viewModel.semesterFilter)"
        ) {
            Button {
                viewModel.openAddCourseSheet()
            } label: {
                Image(systemName: "plus")
                    .font(CampusTheme.iconFont(size: 18, weight: .bold))
                    .foregroundStyle(resolvedAccent.textOnHighlightSurface(for: colorScheme))
                    .frame(width: 44, height: 44)
                    .background(Circle().fill(resolvedAccent.surface2(for: colorScheme)))
                    .overlay(Circle().strokeBorder(hc ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : .clear, lineWidth: 1.5))
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel("Adicionar nova disciplina")
        }
    }

    // MARK: - Compact Search + Filters + Quick Overflow (Grade / Matriz)

    private var searchAndControlsRow: some View {
        let primary = resolvedAccent.primary(for: colorScheme)
        let filterLabel = activeFiltersCount > 0 ? "Filtros (\(activeFiltersCount))" : "Filtros"

        return HStack(spacing: CampusSpacing.sm) {
            HStack(spacing: CampusSpacing.sm) {
                Image(systemName: "magnifyingglass")
                    .font(CampusTheme.iconFont(size: 14, weight: .medium))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))

                TextField("Buscar disciplina...", text: $searchQuery)
                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()

                if !searchQuery.isEmpty {
                    Button {
                        searchQuery = ""
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(CampusTheme.iconFont(size: 15))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Limpar busca")
                }
            }
            .padding(.horizontal, CampusSpacing.md)
            .frame(minHeight: max(46, minTouch))
            .liquidGlassCapsule(selected: false, accent: primary, interactive: false, highContrast: hc)
            .layoutPriority(1)

            CampusFilterChip(
                title: filterLabel,
                isSelected: activeFiltersCount > 0,
                systemImage: "line.3.horizontal.decrease.circle"
            ) {
                isFiltersSheetPresented = true
            }

            CampusOverflowMenu(actions: [
                CampusOverflowAction(
                    id: "timetable",
                    title: "Grade horária",
                    systemImage: "tablecells.fill"
                ) {
                    viewModel.openTimetable()
                },
                CampusOverflowAction(
                    id: "matrix",
                    title: "Matriz curricular",
                    systemImage: "book.pages.fill"
                ) {
                    isMatrixPresented = true
                }
            ])
        }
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
                                CampusFilterChip(
                                    title: department,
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
                if activeFiltersCount > 0 {
                    Button {
                        applyDisciplinesAnimation {
                            viewModel.departmentFilter = "Todos os departamentos"
                            if let defaultSemester = viewModel.availableSemesters.first {
                                viewModel.semesterFilter = defaultSemester
                            }
                        }
                    } label: {
                        Text("Limpar filtros")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(resolvedAccent.highlight(for: colorScheme))
                            .minimumTouchTarget(minTouch)
                    }
                    .buttonStyle(.plain)
                }

                Spacer()

                LiquidGlassPrimaryButton(
                    tint: resolvedAccent.primary(for: colorScheme),
                    foreground: resolvedAccent.onPrimary(for: colorScheme),
                    minHeight: minTouch
                ) {
                    isFiltersSheetPresented = false
                } label: {
                    Text("Aplicar")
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

    // MARK: - Disciplines Collection (Grid vs Bars with distinct keys)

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
            LazyVStack(spacing: 12) {
                ForEach(items) { card in
                    Button {
                        viewModel.openDisciplineDetail(card)
                    } label: {
                        disciplineBarCard(card)
                    }
                    .buttonStyle(.plain)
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
                    .buttonStyle(.plain)
                    .campusHoverLift()
                    .id("grid-\(card.id)")
                }
            }
        }
    }

    // MARK: - Grid Card (2 columns, compact, no "f..." clipping or "Controlada" clutter)

    private static func absenceSlackLabel(currentAbsences: Int, maxAbsences: Int) -> String {
        let remaining = maxAbsences - currentAbsences
        if remaining > 1 { return "restam \(remaining) aulas" }
        if remaining == 1 { return "resta 1 aula" }
        if remaining == 0 { return "no limite" }
        return "limite excedido"
    }

    private func disciplineGridCard(_ card: DisciplineSummaryCard) -> some View {
        let deptColor = CampusTheme.departmentColor(for: card.colorKey)
        let riskLevel = CampusTheme.semanticAbsenceRiskLevel(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences)
        let riskColor = CampusTheme.semanticAbsenceRiskColor(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences, scheme: colorScheme)
        let barColor = riskLevel > 0 ? riskColor : deptColor
        let progress = card.maxAbsences > 0 ? min(1.0, max(0.0, Double(card.currentAbsences) / Double(card.maxAbsences))) : 0
        let isEad = viewModel.store.isCourseEad(card.id)
        let slack = Self.absenceSlackLabel(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences)
        let cardTint: Color = riskLevel >= 2
            ? CampusSemanticColors.overdue(for: colorScheme)
            : (riskLevel == 1 ? CampusSemanticColors.warningVivid(for: colorScheme) : deptColor)

        return HStack(spacing: 0) {
            RoundedRectangle(cornerRadius: 3, style: .continuous)
                .fill(deptColor)
                .frame(width: 4)
                .padding(.vertical, 10)
                .padding(.leading, 4)

            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 5) {
                    Text(card.code)
                        .font(CampusTheme.font(size: 11, weight: .bold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(
                            Capsule(style: .continuous)
                                .fill(CampusTheme.departmentSoftTint(for: card.colorKey, scheme: colorScheme))
                        )

                    if isEad {
                        Text("EAD")
                            .font(CampusTheme.font(size: 10, weight: .bold))
                            .foregroundStyle(CampusTheme.mathBlue)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 3)
                            .background(
                                Capsule(style: .continuous)
                                    .fill(CampusTheme.mathBlue.opacity(colorScheme == .dark ? 0.22 : 0.14))
                            )
                    }

                    Spacer(minLength: 0)
                }

                Text(card.name)
                    .font(CampusTheme.font(size: 16, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
                    .minimumScaleFactor(0.9)
                    .frame(maxWidth: .infinity, minHeight: 40, alignment: .topLeading)

                VStack(alignment: .leading, spacing: 6) {
                    HStack(alignment: .firstTextBaseline, spacing: 2) {
                        Text("\(card.currentAbsences)")
                            .font(CampusTheme.tabularFont(size: 21, weight: .bold))
                            .foregroundStyle(riskLevel > 0 ? riskColor : CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                        Text("/\(card.maxAbsences)")
                            .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .lineLimit(1)

                        Spacer(minLength: 2)
                    }

                    Text(slack)
                        .font(CampusTheme.tabularFont(size: 11, weight: riskLevel > 0 ? .semibold : .regular))
                        .foregroundStyle(riskLevel > 0 ? riskColor : CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .lineLimit(1)

                    if riskLevel > 0 {
                        HStack(spacing: 4) {
                            Image(systemName: CampusTheme.semanticAbsenceRiskIcon(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences))
                                .font(CampusTheme.iconFont(size: 10, weight: .bold))
                            Text(CampusTheme.semanticAbsenceRiskLabel(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences))
                                .font(CampusTheme.font(size: 10, weight: .bold))
                        }
                        .foregroundStyle(riskColor)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(
                            Capsule(style: .continuous)
                                .fill(riskColor.opacity(colorScheme == .dark ? 0.22 : 0.14))
                        )
                    }

                    GeometryReader { proxy in
                        ZStack(alignment: .leading) {
                            Capsule(style: .continuous)
                                .fill(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))
                                .frame(height: 5)

                            if progress > 0 {
                                Capsule(style: .continuous)
                                    .fill(barColor)
                                    .frame(width: max(8, proxy.size.width * progress), height: 5)
                            }
                        }
                    }
                    .frame(height: 5)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 14)
        }
        .frame(maxWidth: .infinity, minHeight: 162, alignment: .topLeading)
        .liquidGlassCard(cornerRadius: CampusTheme.cardCornerRadius, tint: cardTint, interactive: true, highContrast: hc)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(card.name), código \(card.code), \(card.currentAbsences) de \(card.maxAbsences) faltas, \(slack)")
    }

    // MARK: - Bar Card (Full width)

    private func disciplineBarCard(_ card: DisciplineSummaryCard) -> some View {
        let deptColor = CampusTheme.departmentColor(for: card.colorKey)
        let riskLevel = CampusTheme.semanticAbsenceRiskLevel(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences)
        let riskColor = CampusTheme.semanticAbsenceRiskColor(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences, scheme: colorScheme)
        let barColor = riskLevel > 0 ? riskColor : deptColor
        let progress = card.maxAbsences > 0 ? min(1.0, max(0.0, Double(card.currentAbsences) / Double(card.maxAbsences))) : 0
        let isEad = viewModel.store.isCourseEad(card.id)
        let cleanProf = card.professor.trimmingCharacters(in: .whitespacesAndNewlines)
        let slack = Self.absenceSlackLabel(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences)
        let cardTint: Color = riskLevel >= 2
            ? CampusSemanticColors.overdue(for: colorScheme)
            : (riskLevel == 1 ? CampusSemanticColors.warningVivid(for: colorScheme) : deptColor)

        return HStack(spacing: 0) {
            RoundedRectangle(cornerRadius: 3, style: .continuous)
                .fill(deptColor)
                .frame(width: 4)
                .padding(.vertical, 10)
                .padding(.leading, 4)

            VStack(alignment: .leading, spacing: 10) {
                HStack(alignment: .top, spacing: 12) {
                    VStack(alignment: .leading, spacing: 5) {
                        HStack(spacing: 6) {
                            Text(card.code)
                                .font(CampusTheme.font(size: 11, weight: .bold))
                                .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(
                                    Capsule(style: .continuous)
                                        .fill(CampusTheme.departmentSoftTint(for: card.colorKey, scheme: colorScheme))
                                )

                            if isEad {
                                Text("A distância (EAD)")
                                    .font(CampusTheme.font(size: 10, weight: .bold))
                                    .foregroundStyle(CampusTheme.mathBlue)
                                    .padding(.horizontal, 7)
                                    .padding(.vertical, 3)
                                    .background(
                                        Capsule(style: .continuous)
                                            .fill(CampusTheme.mathBlue.opacity(colorScheme == .dark ? 0.22 : 0.14))
                                    )
                            }
                        }

                        Text(card.name)
                            .font(CampusTheme.font(size: 17, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)

                        if !card.location.isEmpty || !cleanProf.isEmpty {
                            HStack(spacing: 6) {
                                Image(systemName: isEad ? "laptopcomputer" : "clock")
                                    .font(CampusTheme.iconFont(size: 11))
                                Text(cleanProf.isEmpty ? card.location : "\(card.location) · \(cleanProf)")
                                    .font(CampusTheme.font(size: 12, weight: .medium))
                                    .lineLimit(1)
                            }
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        }
                    }

                    Spacer(minLength: 6)

                    VStack(alignment: .trailing, spacing: 4) {
                        HStack(alignment: .firstTextBaseline, spacing: 1) {
                            Text("\(card.currentAbsences)")
                                .font(CampusTheme.tabularFont(size: 22, weight: .bold))
                                .foregroundStyle(riskLevel > 0 ? riskColor : CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            Text("/\(card.maxAbsences)")
                                .font(CampusTheme.tabularFont(size: 13, weight: .medium))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        }
                        Text(slack)
                            .font(CampusTheme.tabularFont(size: 11, weight: riskLevel > 0 ? .semibold : .regular))
                            .foregroundStyle(riskLevel > 0 ? riskColor : CampusTheme.mutedText(for: colorScheme, highContrast: hc))

                        if riskLevel > 0 {
                            HStack(spacing: 4) {
                                Image(systemName: CampusTheme.semanticAbsenceRiskIcon(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences))
                                    .font(CampusTheme.iconFont(size: 10, weight: .bold))
                                Text(CampusTheme.semanticAbsenceRiskLabel(currentAbsences: card.currentAbsences, maxAbsences: card.maxAbsences))
                                    .font(CampusTheme.font(size: 10, weight: .bold))
                            }
                            .foregroundStyle(riskColor)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(
                                Capsule(style: .continuous)
                                    .fill(riskColor.opacity(colorScheme == .dark ? 0.22 : 0.14))
                            )
                        }
                    }
                }

                GeometryReader { proxy in
                    ZStack(alignment: .leading) {
                        Capsule(style: .continuous)
                            .fill(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))
                            .frame(height: 5)

                        if progress > 0 {
                            Capsule(style: .continuous)
                                .fill(barColor)
                                .frame(width: max(8, proxy.size.width * progress), height: 5)
                        }
                    }
                }
                .frame(height: 5)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 14)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .liquidGlassCard(cornerRadius: CampusTheme.cardCornerRadius, tint: cardTint, interactive: true, highContrast: hc)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(card.name), \(card.currentAbsences) de \(card.maxAbsences) faltas, \(slack)")
    }

    // MARK: - Footer

    private var footerLegendSection: some View {
        let totalCancelled = viewModel.disciplines.reduce(0) { $0 + $1.cancelledClasses }

        return VStack(alignment: .leading, spacing: 6) {
            Text("Aulas canceladas (\(totalCancelled)) não somam faltas. As marcações salvas na Agenda atualizam estes relatórios.")
                .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

            Text("Cores por departamento · semáforo acessível de faltas.")
                .font(CampusTheme.font(size: 11, weight: .regular))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
        }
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
