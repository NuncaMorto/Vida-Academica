import SwiftUI

// MARK: - Catálogo de Ofertas do Planejador

public struct SemesterPlannerCatalogPaneView: View {
    public let offerings: [UfopOfferingCourse]
    public let departments: [UfopOfferingDepartment]
    public let scenario: PlannerScenario
    public let occupancy: [String: [PlannerOccupancyEntry]]
    public let curriculumMap: [String: PlannerCourseCurriculumInfo]
    @Binding public var searchQuery: String
    @Binding public var catalogFilter: PlannerCatalogFilter
    @Binding public var showOnlyMatrixPending: Bool
    @Binding public var departmentFilter: String
    @Binding public var slotFilter: PlannerSlotFilter?
    @Binding public var expandedCourseCode: String?
    public let onToggleTurma: (String, String) -> Void
    public let onOpenImportJson: () -> Void
    public let onOpenUpdateOfferings: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme

    public init(
        offerings: [UfopOfferingCourse],
        departments: [UfopOfferingDepartment],
        scenario: PlannerScenario,
        occupancy: [String: [PlannerOccupancyEntry]],
        curriculumMap: [String: PlannerCourseCurriculumInfo],
        searchQuery: Binding<String>,
        catalogFilter: Binding<PlannerCatalogFilter>,
        showOnlyMatrixPending: Binding<Bool> = .constant(false),
        departmentFilter: Binding<String>,
        slotFilter: Binding<PlannerSlotFilter?>,
        expandedCourseCode: Binding<String?>,
        onToggleTurma: @escaping (String, String) -> Void,
        onOpenImportJson: @escaping () -> Void,
        onOpenUpdateOfferings: @escaping () -> Void
    ) {
        self.offerings = offerings
        self.departments = departments
        self.scenario = scenario
        self.occupancy = occupancy
        self.curriculumMap = curriculumMap
        self._searchQuery = searchQuery
        self._catalogFilter = catalogFilter
        self._showOnlyMatrixPending = showOnlyMatrixPending
        self._departmentFilter = departmentFilter
        self._slotFilter = slotFilter
        self._expandedCourseCode = expandedCourseCode
        self.onToggleTurma = onToggleTurma
        self.onOpenImportJson = onOpenImportJson
        self.onOpenUpdateOfferings = onOpenUpdateOfferings
    }

    private var hc: Bool { appearance.accessibility.highContrastMode }
    private var boldBoost: Bool { appearance.accessibility.boldTextBoost }
    private var minTouch: CGFloat { appearance.accessibility.minTouchHeight }
    private var primaryAccent: Color { appearance.accentColor.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { appearance.accentColor.onPrimary(for: colorScheme) }

    private var availableDepartmentCodes: [String] {
        var codes = Set(offerings.map { $0.department.uppercased() })
        for d in departments {
            codes.insert(d.code.uppercased())
        }
        return Array(codes).filter { !$0.isEmpty }.sorted()
    }

    private var filteredOfferings: [UfopOfferingCourse] {
        let query = searchQuery
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
            .lowercased()
        let selectedByCode = Dictionary(
            scenario.items.map { ($0.code.uppercased(), $0) },
            uniquingKeysWith: { first, _ in first }
        )

        return offerings.filter { course in
            if departmentFilter != "ALL" && course.department.uppercased() != departmentFilter.uppercased() {
                return false
            }

            if !query.isEmpty {
                let turmaText = course.turmas.map { "\($0.label) \($0.professorsDisplay) \($0.building)" }.joined(separator: " ")
                let haystack = "\(course.code) \(course.name) \(course.department) \(course.departmentName) \(turmaText)"
                    .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
                    .lowercased()
                if !haystack.contains(query) {
                    return false
                }
            }

            let info = curriculumMap[course.code.uppercased()]
            let isBlocked = info?.gradeStatus == .blocked
            let isCompleted = info?.gradeStatus == .completed
            let selectedItem = selectedByCode[course.code.uppercased()]
            let isMatrixPendingScope = showOnlyMatrixPending && !curriculumMap.isEmpty

            switch catalogFilter {
            case .available:
                if isMatrixPendingScope {
                    guard info != nil, !isCompleted else { return false }
                } else {
                    if isBlocked || isCompleted { return false }
                }
            case .selected:
                if selectedItem == nil { return false }
            case .noConflict:
                if isMatrixPendingScope && info == nil { return false }
                if isBlocked || isCompleted { return false }
                let hasFreeTurma = course.turmas.contains { turma in
                    SemesterPlannerEngine.turmaConflictsWithPlan(
                        code: course.code,
                        turma: turma,
                        scenario: scenario,
                        occupancy: occupancy
                    ).isEmpty
                }
                if !hasFreeTurma { return false }
            case .all:
                break
            }

            if let slotFilter {
                let targetKey = SemesterPlannerEngine.slotKey(day: slotFilter.day, time: slotFilter.time)
                let matchesSlot = course.turmas.contains { turma in
                    turma.slots.contains { $0.slotKey == targetKey }
                }
                if !matchesSlot { return false }
            }

            return true
        }
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            searchBar

            filterControlsRow

            let results = filteredOfferings
            HStack {
                Text("\(results.count) \(results.count == 1 ? "disciplina" : "disciplinas")")
                    .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                Spacer()
                let defaultScopeActive = catalogFilter == .available && (curriculumMap.isEmpty || showOnlyMatrixPending)
                if departmentFilter != "ALL" || !searchQuery.isEmpty || slotFilter != nil || !defaultScopeActive {
                    Button {
                        searchQuery = ""
                        departmentFilter = "ALL"
                        slotFilter = nil
                        catalogFilter = .available
                        showOnlyMatrixPending = !curriculumMap.isEmpty
                    } label: {
                        Text("Limpar filtros")
                            .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Limpar filtros do catálogo")
                }
            }

            if results.isEmpty {
                emptyCatalogState
            } else {
                ScrollView(.vertical, showsIndicators: false) {
                    LazyVStack(spacing: CampusSpacing.sm) {
                        ForEach(results) { course in
                            courseCatalogCard(for: course)
                        }
                    }
                    .padding(.bottom, CampusSpacing.lg)
                }
            }
        }
    }

    private var searchBar: some View {
        HStack(spacing: CampusSpacing.sm) {
            Image(systemName: "magnifyingglass")
                .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                .accessibilityHidden(true)

            if let activeSlot = slotFilter {
                Button {
                    slotFilter = nil
                } label: {
                    HStack(spacing: 4) {
                        Text("\(activeSlot.day.shortLabel) · \(activeSlot.time)")
                            .font(CampusTheme.tabularFont(size: 11, weight: .bold, boldBoost: boldBoost))
                            .lineLimit(1)
                        Image(systemName: "xmark")
                            .font(CampusTheme.iconFont(size: 9.5, weight: .bold))
                            .accessibilityHidden(true)
                    }
                    .foregroundStyle(onPrimaryAccent)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 5)
                    .background(Capsule(style: .continuous).fill(primaryAccent))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Remover filtro de horário livre \(activeSlot.day.shortLabel) às \(activeSlot.time)")
            }

            TextField(slotFilter != nil ? "Filtrar..." : "Buscar código, disciplina ou docente", text: $searchQuery)
                .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .accessibilityLabel("Buscar disciplinas no catálogo")

            if !searchQuery.isEmpty {
                Button {
                    searchQuery = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(CampusTheme.iconFont(size: 15, weight: .semibold))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                        .frame(minWidth: 32, minHeight: 32)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Limpar busca")
            }
        }
        .padding(.horizontal, CampusSpacing.md)
        .frame(minHeight: max(44, appearance.accessibility.compactControlHeight))
        .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: false, highContrast: hc)
    }

    private var activeScopeLabel: String {
        if catalogFilter == .available && showOnlyMatrixPending && !curriculumMap.isEmpty {
            return "Pendentes da matriz"
        }
        if catalogFilter == .all {
            return "Todas as disciplinas"
        }
        return catalogFilter.title
    }

    private var filterControlsRow: some View {
        HStack(spacing: CampusSpacing.sm) {
            Menu {
                if !curriculumMap.isEmpty {
                    Button {
                        catalogFilter = .available
                        showOnlyMatrixPending = true
                    } label: {
                        if catalogFilter == .available && showOnlyMatrixPending {
                            Label("Pendentes da matriz", systemImage: "checkmark")
                        } else {
                            Text("Pendentes da matriz")
                        }
                    }
                }

                Button {
                    catalogFilter = .all
                    showOnlyMatrixPending = false
                } label: {
                    if catalogFilter == .all {
                        Label("Todas as disciplinas", systemImage: "checkmark")
                    } else {
                        Text("Todas as disciplinas")
                    }
                }

                Divider()

                Button {
                    catalogFilter = .available
                    showOnlyMatrixPending = false
                } label: {
                    if catalogFilter == .available && !showOnlyMatrixPending {
                        Label("Disponíveis (geral)", systemImage: "checkmark")
                    } else {
                        Text("Disponíveis (geral)")
                    }
                }

                Button {
                    catalogFilter = .noConflict
                } label: {
                    if catalogFilter == .noConflict {
                        Label("Sem conflito", systemImage: "checkmark")
                    } else {
                        Text("Sem conflito")
                    }
                }

                Button {
                    catalogFilter = .selected
                    showOnlyMatrixPending = false
                } label: {
                    if catalogFilter == .selected {
                        Label("No plano", systemImage: "checkmark")
                    } else {
                        Text("No plano")
                    }
                }
            } label: {
                HStack(spacing: 4) {
                    Text(activeScopeLabel)
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .lineLimit(1)
                    Image(systemName: "chevron.down")
                        .font(CampusTheme.iconFont(size: 10, weight: .bold))
                }
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                .padding(.horizontal, CampusSpacing.md)
                .frame(maxWidth: .infinity, minHeight: max(36, appearance.accessibility.compactControlHeight))
                .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Filtro do catálogo, atual \(activeScopeLabel)")

            Menu {
                Button {
                    departmentFilter = "ALL"
                } label: {
                    if departmentFilter == "ALL" {
                        Label("Todos os deptos.", systemImage: "checkmark")
                    } else {
                        Text("Todos os deptos.")
                    }
                }

                ForEach(availableDepartmentCodes, id: \.self) { dept in
                    Button {
                        departmentFilter = dept
                    } label: {
                        if departmentFilter == dept {
                            Label(dept, systemImage: "checkmark")
                        } else {
                            Text(dept)
                        }
                    }
                }
            } label: {
                HStack(spacing: 4) {
                    Text(departmentFilter == "ALL" ? "Depto: Todos" : departmentFilter)
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .lineLimit(1)
                    Image(systemName: "chevron.down")
                        .font(CampusTheme.iconFont(size: 10, weight: .bold))
                }
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                .padding(.horizontal, CampusSpacing.md)
                .frame(maxWidth: .infinity, minHeight: max(36, appearance.accessibility.compactControlHeight))
                .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Filtrar por departamento, atual \(departmentFilter == "ALL" ? "Todos" : departmentFilter)")
        }
    }

    private func courseCatalogCard(for course: UfopOfferingCourse) -> some View {
        let deptStyle = PlannerDepartmentStyle.resolve(for: course.department, scheme: colorScheme)
        let selectedItem = scenario.items.first { $0.code.uppercased() == course.code.uppercased() }
        let curriculumInfo = curriculumMap[course.code.uppercased()]
        let isBlocked = curriculumInfo?.gradeStatus == .blocked
        let isCompleted = curriculumInfo?.gradeStatus == .completed
        let unlockedByWaiver = curriculumInfo?.unlockedByWaiver ?? false
        let exceedsPc = curriculumInfo?.exceedsConsecutivePeriods ?? false
        let pcWaived = curriculumInfo?.consecutivePeriodWaived ?? false
        let seatRequest = curriculumInfo?.seatRequest ?? .none
        let effectiveRole = curriculumInfo?.effectiveRole ?? .matrixDefault
        let inConflict = selectedItem != nil && SemesterPlannerEngine.isCourseInConflict(code: course.code, occupancy: occupancy)
        let isExpanded = expandedCourseCode == course.code || slotFilter != nil

        let warningTone = CampusSemanticColors.warning(for: colorScheme)
        let infoTone = CampusSemanticColors.info(for: colorScheme)
        let accessibleWarning = CampusTheme.accessibleTextColor(warningTone, scheme: colorScheme)
        let accessibleInfo = CampusTheme.accessibleTextColor(infoTone, scheme: colorScheme)

        let badgeInfo: (text: String, fg: Color, bg: Color, icon: String?) = {
            if isBlocked {
                let tone = CampusSemanticColors.danger(for: colorScheme)
                return ("Bloqueada", tone, tone.opacity(colorScheme == .dark ? 0.24 : 0.14), "lock.fill")
            }
            if isCompleted {
                let tone = CampusSemanticColors.neutral(for: colorScheme)
                return ("Concluída", tone, tone.opacity(colorScheme == .dark ? 0.24 : 0.14), "checkmark.seal.fill")
            }
            if inConflict {
                let tone = CampusSemanticColors.danger(for: colorScheme)
                return ("Conflito", tone, tone.opacity(colorScheme == .dark ? 0.24 : 0.14), "exclamationmark.triangle.fill")
            }
            if let selectedItem {
                if selectedItem.status == .enrolled {
                    return ("Na grade · T\(selectedItem.turmaId)", infoTone, infoTone.opacity(colorScheme == .dark ? 0.24 : 0.14), nil)
                } else {
                    let tone = CampusSemanticColors.success(for: colorScheme)
                    return ("Inclusão · T\(selectedItem.turmaId)", tone, tone.opacity(colorScheme == .dark ? 0.24 : 0.14), nil)
                }
            }
            if unlockedByWaiver {
                return ("Liberada · Quebra", accessibleWarning, warningTone.opacity(colorScheme == .dark ? 0.24 : 0.14), "key.fill")
            }
            if effectiveRole == .waived {
                let tone = CampusSemanticColors.neutral(for: colorScheme)
                return ("Dispensada", tone, tone.opacity(colorScheme == .dark ? 0.24 : 0.14), "checkmark.seal")
            }
            let neutral = CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
            return ("Disponível", neutral, CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor), nil)
        }()

        let borderOverride: Color? = {
            if inConflict || isBlocked { return CampusSemanticColors.danger(for: colorScheme).opacity(0.65) }
            if let selectedItem {
                return (selectedItem.status == .enrolled ? infoTone : CampusSemanticColors.success(for: colorScheme)).opacity(0.65)
            }
            if unlockedByWaiver || exceedsPc { return warningTone.opacity(0.55) }
            return nil
        }()

        let hasExtraTag = exceedsPc || pcWaived || seatRequest != .none || effectiveRole == .facultative

        return AccentBarCardContainer(
            accentColor: deptStyle.stripe,
            highContrast: hc,
            borderOverrideColor: borderOverride
        ) {
            VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                Button {
                    withAnimation(appearance.accessibility.reduceMotion ? nil : .snappy(duration: 0.22)) {
                        expandedCourseCode = (expandedCourseCode == course.code) ? nil : course.code
                    }
                } label: {
                    HStack(alignment: .top, spacing: CampusSpacing.sm) {
                        VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                            HStack(spacing: CampusSpacing.xs + 2) {
                                Text(course.code)
                                    .font(CampusTheme.font(size: 11, weight: .heavy, boldBoost: boldBoost))
                                    .foregroundStyle(deptStyle.pillForeground)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3)
                                    .background(Capsule().fill(deptStyle.pillBackground))

                                Text("\(course.hoursWeek)h/sem")
                                    .font(CampusTheme.tabularFont(size: 11, weight: .medium, boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))

                                Spacer(minLength: 4)

                                HStack(spacing: 3) {
                                    if let icon = badgeInfo.icon {
                                        Image(systemName: icon)
                                            .font(CampusTheme.iconFont(size: 9.5, weight: .bold))
                                            .accessibilityHidden(true)
                                    }
                                    Text(badgeInfo.text)
                                        .font(CampusTheme.font(size: 10, weight: .bold, boldBoost: boldBoost))
                                }
                                .foregroundStyle(badgeInfo.fg)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(Capsule().fill(badgeInfo.bg))
                            }

                            Text(course.name)
                                .font(CampusTypography.titleSmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                .multilineTextAlignment(.leading)

                            if hasExtraTag {
                                HStack(spacing: 4) {
                                    if exceedsPc {
                                        plannerTagPill(text: "Quebra PC", fg: accessibleWarning, bg: warningTone.opacity(colorScheme == .dark ? 0.22 : 0.14))
                                    } else if pcWaived {
                                        plannerTagPill(text: "PC lib.", fg: accessibleInfo, bg: infoTone.opacity(colorScheme == .dark ? 0.22 : 0.14))
                                    }
                                    if seatRequest != .none {
                                        plannerTagPill(text: seatRequest.label, fg: accessibleInfo, bg: infoTone.opacity(colorScheme == .dark ? 0.22 : 0.14))
                                    }
                                    if effectiveRole == .facultative {
                                        plannerTagPill(text: "Facultativa", fg: CampusTheme.secondaryText(for: colorScheme, highContrast: hc), bg: CampusTheme.secondarySurface(for: colorScheme, highContrast: hc))
                                    }
                                }
                            }
                        }

                        Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
                            .font(CampusTheme.iconFont(size: 12, weight: .bold))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                            .padding(.top, 4)
                            .accessibilityHidden(true)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("\(course.code), \(course.name), \(course.hoursWeek) horas semanais, \(badgeInfo.text)\(exceedsPc ? ", quebra de períodos consecutivos" : "")\(seatRequest != .none ? ", \(seatRequest.label)" : "")")
                .accessibilityHint(isExpanded ? "Toque para recolher turmas" : "Toque para expandir turmas")

                if isExpanded {
                    Divider()
                        .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))

                    if let note = curriculumInfo?.prereqNote,
                       isBlocked || isCompleted || unlockedByWaiver || exceedsPc || pcWaived || seatRequest != .none || effectiveRole == .waived {
                        let noteColor: Color = {
                            if isBlocked { return CampusSemanticColors.danger(for: colorScheme) }
                            if unlockedByWaiver || exceedsPc { return accessibleWarning }
                            if seatRequest != .none || pcWaived { return accessibleInfo }
                            return CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
                        }()
                        let noteIcon: String = {
                            if isBlocked { return "lock.fill" }
                            if isCompleted { return "checkmark.seal.fill" }
                            if unlockedByWaiver { return "key.fill" }
                            if exceedsPc { return "exclamationmark.triangle.fill" }
                            return "info.circle.fill"
                        }()
                        HStack(alignment: .top, spacing: 6) {
                            Image(systemName: noteIcon)
                                .font(CampusTheme.iconFont(size: 11, weight: .bold))
                                .foregroundStyle(noteColor)
                                .padding(.top, 2)
                                .accessibilityHidden(true)
                            Text(note)
                                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                .foregroundStyle(noteColor)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }

                    VStack(spacing: CampusSpacing.xs + 2) {
                        ForEach(course.turmas) { turma in
                            turmaOptionRow(
                                course: course,
                                turma: turma,
                                selectedItem: selectedItem,
                                isBlocked: isBlocked
                            )
                        }
                    }
                }
            }
        }
    }

    private func plannerTagPill(text: String, fg: Color, bg: Color) -> some View {
        Text(text)
            .font(CampusTheme.font(size: 9.5, weight: .bold, boldBoost: boldBoost))
            .foregroundStyle(fg)
            .lineLimit(1)
            .padding(.horizontal, 7)
            .padding(.vertical, 2)
            .background(Capsule(style: .continuous).fill(bg))
    }

    private func turmaOptionRow(
        course: UfopOfferingCourse,
        turma: UfopOfferingTurma,
        selectedItem: PlannerItem?,
        isBlocked: Bool
    ) -> some View {
        let isPicked = selectedItem?.turmaId == turma.id
        let conflicts = SemesterPlannerEngine.turmaConflictsWithPlan(
            code: course.code,
            turma: turma,
            scenario: scenario,
            occupancy: occupancy
        )
        let hasConflict = !conflicts.isEmpty
        let slotsText = turma.slots.isEmpty
            ? (turma.rawSchedule.isEmpty ? "Horário a definir" : turma.rawSchedule)
            : SemesterPlannerEngine.formatSlotsCompact(turma.slots)

        let borderCol: Color = {
            if isPicked { return CampusSemanticColors.success(for: colorScheme) }
            if hasConflict { return CampusSemanticColors.danger(for: colorScheme).opacity(0.75) }
            return CampusTheme.cardBorder(for: colorScheme, highContrast: hc)
        }()

        let buttonLabel: String = {
            if isBlocked { return "Bloq." }
            if isPicked { return "Remover" }
            if hasConflict { return "Incluir (!)" }
            return "Incluir"
        }()

        let buttonTone: Color = {
            if isBlocked { return CampusTheme.mutedText(for: colorScheme, highContrast: hc) }
            if isPicked { return CampusSemanticColors.danger(for: colorScheme) }
            if hasConflict { return CampusSemanticColors.warning(for: colorScheme) }
            return CampusSemanticColors.success(for: colorScheme)
        }()

        return HStack(alignment: .center, spacing: CampusSpacing.sm) {
            VStack(alignment: .leading, spacing: 2) {
                Text("Turma \(turma.label)")
                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    .lineLimit(1)

                Text(slotsText)
                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor).opacity(0.88))
                    .fixedSize(horizontal: false, vertical: true)

                if !turma.professors.isEmpty {
                    Text(turma.professorsDisplay)
                        .font(CampusTheme.font(size: 11, weight: .regular, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                        .lineLimit(1)
                }

                if hasConflict {
                    Text("Conflita com \(conflicts.joined(separator: ", "))")
                        .font(CampusTheme.font(size: 11, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(CampusSemanticColors.danger(for: colorScheme))
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            Button {
                onToggleTurma(course.code, turma.id)
            } label: {
                Text(buttonLabel)
                    .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                    .foregroundStyle(buttonTone)
                    .padding(.horizontal, 12)
                    .frame(minHeight: 36)
                    .background(
                        Capsule(style: .continuous)
                            .fill(buttonTone.opacity(colorScheme == .dark ? 0.22 : 0.14))
                    )
                    .overlay(
                        Capsule(style: .continuous)
                            .strokeBorder(buttonTone.opacity(0.45), lineWidth: 1)
                    )
            }
            .buttonStyle(.plain)
            .disabled(isBlocked)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("\(buttonLabel) \(course.code) turma \(turma.label)")
        }
        .padding(CampusSpacing.sm + 2)
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(CampusTheme.appBackground(for: colorScheme, highContrast: hc, accent: appearance.accentColor).opacity(colorScheme == .dark ? 0.65 : 0.85))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(borderCol, lineWidth: isPicked || hc ? 1.5 : 1)
        )
    }

    private var emptyCatalogState: some View {
        let isMatrixFiltered = !offerings.isEmpty && showOnlyMatrixPending && !curriculumMap.isEmpty
        return CampusSurfaceCard(cornerRadius: CampusRadius.card, padding: CampusSpacing.md) {
            CampusEmptyState(
                systemImage: "books.vertical",
                title: offerings.isEmpty
                    ? "Catálogo sem ofertas carregadas"
                    : (isMatrixFiltered ? "Nenhuma pendente da matriz encontrada" : "Nenhuma turma encontrada"),
                description: offerings.isEmpty
                    ? "Atualize as ofertas online ou importe um arquivo JSON para montar sua grade."
                    : (isMatrixFiltered
                        ? "Nenhuma disciplina pendente da sua matriz corresponde aos filtros atuais. Você pode alternar para todas as disciplinas da UFOP."
                        : "Limpe os filtros ativos ou atualize o catálogo de ofertas da UFOP."),
                actionTitle: offerings.isEmpty
                    ? "Atualizar ofertas"
                    : (isMatrixFiltered ? "Ver todas as disciplinas" : "Importar ofertas JSON"),
                actionSystemImage: offerings.isEmpty
                    ? "arrow.clockwise"
                    : (isMatrixFiltered ? "books.vertical" : "square.and.arrow.down"),
                onAction: {
                    if offerings.isEmpty {
                        onOpenUpdateOfferings()
                    } else if isMatrixFiltered {
                        catalogFilter = .all
                        showOnlyMatrixPending = false
                    } else {
                        onOpenImportJson()
                    }
                }
            )
        }
    }
}

// MARK: - Sheet: Detalhes e Troca de Turma

public struct PlannerTurmaDetailSheetView: View {
    public let course: UfopOfferingCourse
    public let turma: UfopOfferingTurma
    public let item: PlannerItem
    public let scenario: PlannerScenario
    public let occupancy: [String: [PlannerOccupancyEntry]]
    public let onSwitchTurma: (String) -> Void
    public let onToggleStatus: () -> Void
    public let onRemove: () -> Void
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme

    private var hc: Bool { appearance.accessibility.highContrastMode }
    private var boldBoost: Bool { appearance.accessibility.boldTextBoost }
    private var minTouch: CGFloat { appearance.accessibility.minTouchHeight }
    private var primaryAccent: Color { appearance.accentColor.primary(for: colorScheme) }

    public init(
        course: UfopOfferingCourse,
        turma: UfopOfferingTurma,
        item: PlannerItem,
        scenario: PlannerScenario,
        occupancy: [String: [PlannerOccupancyEntry]],
        onSwitchTurma: @escaping (String) -> Void,
        onToggleStatus: @escaping () -> Void,
        onRemove: @escaping () -> Void,
        onClose: @escaping () -> Void
    ) {
        self.course = course
        self.turma = turma
        self.item = item
        self.scenario = scenario
        self.occupancy = occupancy
        self.onSwitchTurma = onSwitchTurma
        self.onToggleStatus = onToggleStatus
        self.onRemove = onRemove
        self.onClose = onClose
    }

    public var body: some View {
        let otherTurmas = course.turmas.filter { $0.id != turma.id }
        let slotsLabel = turma.slots.isEmpty
            ? (turma.rawSchedule.isEmpty ? "Horário a definir" : turma.rawSchedule)
            : SemesterPlannerEngine.formatSlotsCompact(turma.slots)

        CampusSheetScaffold(
            title: "\(course.code) · Turma \(turma.label)",
            subtitle: course.name,
            onClose: onClose
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.md) {
                    CampusSurfaceCard(cornerRadius: CampusRadius.control, padding: CampusSpacing.md) {
                        VStack(alignment: .leading, spacing: CampusSpacing.xs + 2) {
                            detailRow(label: "Horários", value: slotsLabel)
                            detailRow(label: "Docente", value: turma.professorsDisplay)
                            detailRow(label: "Local", value: turma.compactLocation)
                            detailRow(label: "Carga", value: "\(course.hoursWeek)h/sem (\(course.estimatedWorkloadHours)h)")
                            if !course.modality.isEmpty {
                                detailRow(label: "Modalidade", value: course.modality)
                            }
                            if turma.vacanciesTotal > 0 {
                                detailRow(label: "Vagas", value: "\(turma.vacanciesRemaining) livres de \(turma.vacanciesTotal) (\(turma.enrolledCount) matriculados)")
                            }
                            if !turma.reservation.isEmpty {
                                detailRow(label: "Reserva", value: turma.reservation)
                            }
                        }
                    }

                    if !otherTurmas.isEmpty {
                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            Text("TROCAR PARA OUTRA TURMA")
                                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                .accessibilityAddTraits(.isHeader)

                            ForEach(otherTurmas) { other in
                                let conf = SemesterPlannerEngine.turmaConflictsWithPlan(
                                    code: course.code,
                                    turma: other,
                                    scenario: scenario,
                                    occupancy: occupancy
                                )
                                Button {
                                    onSwitchTurma(other.id)
                                } label: {
                                    HStack(spacing: CampusSpacing.sm) {
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text("Turma \(other.label) · \(SemesterPlannerEngine.formatSlotsCompact(other.slots))")
                                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                                .multilineTextAlignment(.leading)
                                            if conf.isEmpty {
                                                Text("Sem conflitos")
                                                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                                    .foregroundStyle(CampusSemanticColors.success(for: colorScheme))
                                            } else {
                                                Text("Conflita com \(conf.joined(separator: ", "))")
                                                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                                    .foregroundStyle(CampusSemanticColors.danger(for: colorScheme))
                                            }
                                        }
                                        Spacer()
                                        Text("Trocar")
                                            .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                            .foregroundStyle(CampusSemanticColors.info(for: colorScheme))
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 6)
                                            .background(Capsule().fill(CampusSemanticColors.info(for: colorScheme).opacity(0.16)))
                                    }
                                    .padding(CampusSpacing.md)
                                    .liquidGlassCard(cornerRadius: CampusRadius.control, highContrast: hc)
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                            }
                        }
                    }
                }
                .padding(CampusSpacing.lg)
            }
        } footer: {
            HStack(spacing: CampusSpacing.sm) {
                Button(action: onToggleStatus) {
                    Text(item.status == .enrolled ? "Marcar como Inclusão" : "Marcar como Matriculada")
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusSemanticColors.info(for: colorScheme))
                        .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                        .background(
                            Capsule(style: .continuous)
                                .fill(CampusSemanticColors.info(for: colorScheme).opacity(colorScheme == .dark ? 0.22 : 0.14))
                        )
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)

                Button(action: onRemove) {
                    Text("Remover")
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusSemanticColors.danger(for: colorScheme))
                        .padding(.horizontal, CampusSpacing.lg)
                        .frame(minHeight: max(44, minTouch))
                        .background(
                            Capsule(style: .continuous)
                                .fill(CampusSemanticColors.danger(for: colorScheme).opacity(colorScheme == .dark ? 0.22 : 0.14))
                        )
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
            }
        }
    }

    private func detailRow(label: String, value: String) -> some View {
        HStack(alignment: .top, spacing: CampusSpacing.sm) {
            Text(label)
                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                .frame(width: 82, alignment: .leading)
            Text(value)
                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

// MARK: - Sheet: Resolução de Conflito

public struct PlannerConflictResolutionSheetView: View {
    public let dayCode: String
    public let time: String
    public let entries: [PlannerOccupancyEntry]
    public let scenario: PlannerScenario
    public let occupancy: [String: [PlannerOccupancyEntry]]
    public let onSwitchTurma: (String, String) -> Void
    public let onRemoveCourse: (String) -> Void
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme

    private var hc: Bool { appearance.accessibility.highContrastMode }
    private var boldBoost: Bool { appearance.accessibility.boldTextBoost }
    private var minTouch: CGFloat { appearance.accessibility.minTouchHeight }

    public init(
        dayCode: String,
        time: String,
        entries: [PlannerOccupancyEntry],
        scenario: PlannerScenario,
        occupancy: [String: [PlannerOccupancyEntry]],
        onSwitchTurma: @escaping (String, String) -> Void,
        onRemoveCourse: @escaping (String) -> Void,
        onClose: @escaping () -> Void
    ) {
        self.dayCode = dayCode
        self.time = time
        self.entries = entries
        self.scenario = scenario
        self.occupancy = occupancy
        self.onSwitchTurma = onSwitchTurma
        self.onRemoveCourse = onRemoveCourse
        self.onClose = onClose
    }

    public var body: some View {
        let dayLabel = PlannerDay.from(code: dayCode)?.fullLabel ?? dayCode

        CampusSheetScaffold(
            title: "Resolver conflito",
            subtitle: "\(dayLabel) · \(time) — escolha qual disciplina mover ou remover",
            onClose: onClose
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(spacing: CampusSpacing.md) {
                    ForEach(entries) { entry in
                        let deptStyle = PlannerDepartmentStyle.resolve(for: entry.course.department, scheme: colorScheme)
                        let altTurma = entry.course.turmas.first { candidate in
                            candidate.id != entry.item.turmaId
                                && SemesterPlannerEngine.turmaConflictsWithPlan(
                                    code: entry.course.code,
                                    turma: candidate,
                                    scenario: scenario,
                                    occupancy: occupancy
                                ).isEmpty
                        }

                        AccentBarCardContainer(accentColor: deptStyle.stripe, highContrast: hc) {
                            VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                                HStack(spacing: CampusSpacing.xs) {
                                    Text("\(entry.item.code) · T\(entry.turma.label)")
                                        .font(CampusTheme.font(size: 11, weight: .heavy, boldBoost: boldBoost))
                                        .foregroundStyle(deptStyle.pillForeground)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 3)
                                        .background(Capsule().fill(deptStyle.pillBackground))

                                    Text(entry.item.status == .enrolled ? "Matriculada" : "Inclusão")
                                        .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                }

                                Text(entry.course.name)
                                    .font(CampusTypography.titleSmall(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))

                                HStack(spacing: CampusSpacing.sm) {
                                    if let altTurma {
                                        Button {
                                            onSwitchTurma(entry.course.code, altTurma.id)
                                        } label: {
                                            Text("Mover p/ T\(altTurma.label) (\(SemesterPlannerEngine.formatSlotsCompact(altTurma.slots)))")
                                                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                                .foregroundStyle(CampusSemanticColors.success(for: colorScheme))
                                                .padding(.horizontal, 12)
                                                .padding(.vertical, 8)
                                                .background(
                                                    Capsule().fill(CampusSemanticColors.success(for: colorScheme).opacity(colorScheme == .dark ? 0.22 : 0.14))
                                                )
                                        }
                                        .buttonStyle(.plain)
                                        .minimumTouchTarget(minTouch)
                                    }

                                    Button {
                                        onRemoveCourse(entry.course.code)
                                    } label: {
                                        Text("Remover \(entry.course.code)")
                                            .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                            .foregroundStyle(CampusSemanticColors.danger(for: colorScheme))
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 8)
                                            .background(
                                                Capsule().fill(CampusSemanticColors.danger(for: colorScheme).opacity(colorScheme == .dark ? 0.22 : 0.14))
                                            )
                                    }
                                    .buttonStyle(.plain)
                                    .minimumTouchTarget(minTouch)
                                }
                            }
                        }
                    }
                }
                .padding(CampusSpacing.lg)
            }
        }
    }
}

// MARK: - Sheet: Opções do Planejador (SEM "Copiar resumo das turmas", COM "Aplicar inclusões nas minhas matérias")

public struct PlannerOptionsSheetView: View {
    public let scenarioName: String
    public let plannedCount: Int
    public let canDeleteScenario: Bool
    public let defaultWeeklyLimit: Int
    public let effectiveWeeklyLimit: Int
    public let courseCode: String
    public let onUpdateWeeklyHoursLimit: ((Int) -> Void)?
    public let onApplyToStudies: () -> Void
    public let onOpenUpdateOfferings: () -> Void
    public let onCreateScenario: () -> Void
    public let onOpenImportJson: () -> Void
    public let onClearPlan: () -> Void
    public let onDeleteScenario: () -> Void
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme

    private var hc: Bool { appearance.accessibility.highContrastMode }
    private var boldBoost: Bool { appearance.accessibility.boldTextBoost }
    private var minTouch: CGFloat { appearance.accessibility.minTouchHeight }
    private var primaryAccent: Color { appearance.accentColor.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { appearance.accentColor.onPrimary(for: colorScheme) }

    public init(
        scenarioName: String,
        plannedCount: Int,
        canDeleteScenario: Bool,
        defaultWeeklyLimit: Int = 32,
        effectiveWeeklyLimit: Int = 32,
        courseCode: String = "",
        onUpdateWeeklyHoursLimit: ((Int) -> Void)? = nil,
        onApplyToStudies: @escaping () -> Void,
        onOpenUpdateOfferings: @escaping () -> Void,
        onCreateScenario: @escaping () -> Void,
        onOpenImportJson: @escaping () -> Void,
        onClearPlan: @escaping () -> Void,
        onDeleteScenario: @escaping () -> Void,
        onClose: @escaping () -> Void
    ) {
        self.scenarioName = scenarioName
        self.plannedCount = plannedCount
        self.canDeleteScenario = canDeleteScenario
        self.defaultWeeklyLimit = defaultWeeklyLimit
        self.effectiveWeeklyLimit = effectiveWeeklyLimit
        self.courseCode = courseCode
        self.onUpdateWeeklyHoursLimit = onUpdateWeeklyHoursLimit
        self.onApplyToStudies = onApplyToStudies
        self.onOpenUpdateOfferings = onOpenUpdateOfferings
        self.onCreateScenario = onCreateScenario
        self.onOpenImportJson = onOpenImportJson
        self.onClearPlan = onClearPlan
        self.onDeleteScenario = onDeleteScenario
        self.onClose = onClose
    }

    public var body: some View {
        let extraHours = max(0, effectiveWeeklyLimit - defaultWeeklyLimit)
        let warningTone = CampusSemanticColors.warning(for: colorScheme)

        CampusSheetScaffold(
            title: "Opções do Planejador",
            subtitle: scenarioName,
            onClose: onClose
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(spacing: CampusSpacing.sm) {
                    if let onUpdateWeeklyHoursLimit {
                        CampusSurfaceCard(cornerRadius: CampusRadius.control, padding: CampusSpacing.md) {
                            VStack(alignment: .leading, spacing: CampusSpacing.xs + 2) {
                                HStack(spacing: CampusSpacing.xs) {
                                    Text("LIMITE SEMANAL DE CARGA HORÁRIA")
                                        .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                        .accessibilityAddTraits(.isHeader)

                                    Spacer(minLength: 4)

                                    if extraHours > 0 {
                                        Text("+\(extraHours)h Aumento")
                                            .font(CampusTheme.tabularFont(size: 10, weight: .bold, boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.accessibleTextColor(warningTone, scheme: colorScheme))
                                            .padding(.horizontal, 7)
                                            .padding(.vertical, 2)
                                            .background(Capsule(style: .continuous).fill(warningTone.opacity(colorScheme == .dark ? 0.22 : 0.14)))
                                    }
                                }

                                Stepper(
                                    value: Binding(
                                        get: { effectiveWeeklyLimit },
                                        set: { onUpdateWeeklyHoursLimit($0) }
                                    ),
                                    in: 4...60,
                                    step: 2
                                ) {
                                    VStack(alignment: .leading, spacing: 2) {
                                        let cleanCode = courseCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                                        Text("\(effectiveWeeklyLimit)h semanais")
                                            .font(CampusTheme.tabularFont(size: 15, weight: .bold, boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                        Text("Padrão UFOP\(cleanCode.isEmpty ? " do curso" : " (\(cleanCode))"): \(defaultWeeklyLimit)h/sem · sincronizado com a Grade Dinâmica.")
                                            .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                    }
                                }

                                let limitOptions = DynamicGridRuleSettings.weeklyLimitChipOptions(
                                    defaultLimit: defaultWeeklyLimit,
                                    currentLimit: effectiveWeeklyLimit
                                )
                                ScrollView(.horizontal, showsIndicators: false) {
                                    HStack(spacing: 6) {
                                        ForEach(limitOptions, id: \.self) { hours in
                                            let isSelected = effectiveWeeklyLimit == hours
                                            let chipLabel = hours == defaultWeeklyLimit ? "\(hours)h (padrão)" : "\(hours)h"
                                            Button {
                                                onUpdateWeeklyHoursLimit(hours)
                                            } label: {
                                                Text(chipLabel)
                                                    .font(CampusTheme.tabularFont(size: 11.5, weight: .bold, boldBoost: boldBoost))
                                                    .foregroundStyle(
                                                        isSelected
                                                            ? onPrimaryAccent
                                                            : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor)
                                                    )
                                                    .padding(.horizontal, 12)
                                                    .padding(.vertical, 6)
                                                    .background(
                                                        Capsule(style: .continuous)
                                                            .fill(
                                                                isSelected
                                                                    ? primaryAccent
                                                                    : CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor)
                                                            )
                                                    )
                                                    .overlay(
                                                        Capsule(style: .continuous)
                                                            .strokeBorder(
                                                                isSelected ? primaryAccent : CampusTheme.cardBorder(for: colorScheme, highContrast: hc),
                                                                lineWidth: 1
                                                            )
                                                    )
                                            }
                                            .buttonStyle(.plain)
                                            .minimumTouchTarget(minTouch)
                                            .accessibilityLabel("Definir limite semanal para \(hours) horas\(hours == defaultWeeklyLimit ? ", padrão do curso" : "")")
                                            .accessibilityAddTraits(isSelected ? .isSelected : [])
                                        }
                                    }
                                }

                                if effectiveWeeklyLimit != defaultWeeklyLimit {
                                    Button {
                                        onUpdateWeeklyHoursLimit(defaultWeeklyLimit)
                                    } label: {
                                        Text("Restaurar padrão (\(defaultWeeklyLimit)h)")
                                            .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme))
                                    }
                                    .buttonStyle(.plain)
                                    .minimumTouchTarget(minTouch)
                                    .accessibilityLabel("Restaurar limite padrão de \(defaultWeeklyLimit) horas semanais")
                                }
                            }
                        }
                    }

                    optionButton(
                        icon: "checkmark.circle.badge.plus",
                        iconColor: CampusSemanticColors.success(for: colorScheme),
                        title: "Aplicar inclusões nas minhas matérias",
                        subtitle: plannedCount > 0
                            ? "Cadastrar \(plannedCount) \(plannedCount == 1 ? "turma planejada" : "turmas planejadas") direto na aba Estudos"
                            : "Inclua novas turmas no plano para aplicar na aba Estudos",
                        disabled: plannedCount == 0,
                        action: onApplyToStudies
                    )

                    optionButton(
                        icon: "arrow.clockwise.circle.fill",
                        iconColor: CampusSemanticColors.info(for: colorScheme),
                        title: "Atualizar ofertas",
                        subtitle: "Baixar catálogo consolidado ou atualizar um departamento ao vivo da UFOP",
                        action: onOpenUpdateOfferings
                    )

                    optionButton(
                        icon: "plus.rectangle.on.rectangle",
                        iconColor: primaryAccent,
                        title: "Criar novo cenário de grade",
                        subtitle: "Comparar alternativas de horários mantendo seus outros cenários salvos",
                        action: onCreateScenario
                    )

                    optionButton(
                        icon: "doc.text.magnifyingglass",
                        iconColor: CampusSemanticColors.info(for: colorScheme),
                        title: "Importar ofertas em JSON",
                        subtitle: "Adicionar turmas extras colando uma lista JSON de horários da UFOP",
                        action: onOpenImportJson
                    )

                    optionButton(
                        icon: "trash",
                        iconColor: CampusSemanticColors.danger(for: colorScheme),
                        title: "Limpar turmas deste plano",
                        subtitle: "Remove todas as turmas e bloqueios pessoais do cenário atual",
                        isDestructive: true,
                        action: onClearPlan
                    )

                    if canDeleteScenario {
                        optionButton(
                            icon: "minus.circle",
                            iconColor: CampusSemanticColors.danger(for: colorScheme),
                            title: "Excluir este cenário",
                            subtitle: "Remove permanentemente o cenário selecionado",
                            isDestructive: true,
                            action: onDeleteScenario
                        )
                    }
                }
                .padding(CampusSpacing.lg)
            }
        }
    }

    private func optionButton(
        icon: String,
        iconColor: Color,
        title: String,
        subtitle: String,
        disabled: Bool = false,
        isDestructive: Bool = false,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: CampusSpacing.md) {
                Image(systemName: icon)
                    .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                    .foregroundStyle(disabled ? CampusTheme.mutedText(for: colorScheme, highContrast: hc) : iconColor)
                    .frame(width: 28)
                    .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .foregroundStyle(
                            disabled
                                ? CampusTheme.mutedText(for: colorScheme, highContrast: hc)
                                : (isDestructive
                                    ? CampusSemanticColors.danger(for: colorScheme)
                                    : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                        )
                    Text(subtitle)
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .multilineTextAlignment(.leading)
                }

                Spacer(minLength: 4)

                Image(systemName: "chevron.right")
                    .font(CampusTheme.iconFont(size: 12, weight: .bold))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                    .accessibilityHidden(true)
            }
            .padding(CampusSpacing.md)
            .frame(maxWidth: .infinity, alignment: .leading)
            .liquidGlassCard(
                cornerRadius: CampusRadius.control,
                tint: isDestructive ? CampusSemanticColors.danger(for: colorScheme) : nil,
                highContrast: hc
            )
            .opacity(disabled ? 0.6 : 1.0)
        }
        .buttonStyle(.plain)
        .disabled(disabled)
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("\(title), \(subtitle)")
    }
}

// MARK: - Sheet: Atualizar Ofertas (Consolidado + Ao Vivo Zeppelin10 por Departamento)

public struct PlannerUpdateOfferingsSheetView: View {
    public let catalog: UfopOfferingsCatalogData
    public let isFromCache: Bool
    public let isRefreshingConsolidated: Bool
    public let isRefreshingDepartment: Bool
    public let statusMessage: String?
    public let errorMessage: String?
    public let onRefreshConsolidated: () -> Void
    public let onRefreshDepartment: (String) -> Void
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme

    @State private var selectedDepartmentCode: String = "DECOM"

    private var hc: Bool { appearance.accessibility.highContrastMode }
    private var boldBoost: Bool { appearance.accessibility.boldTextBoost }
    private var minTouch: CGFloat { appearance.accessibility.minTouchHeight }
    private var primaryAccent: Color { appearance.accentColor.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { appearance.accentColor.onPrimary(for: colorScheme) }

    public init(
        catalog: UfopOfferingsCatalogData,
        isFromCache: Bool,
        isRefreshingConsolidated: Bool,
        isRefreshingDepartment: Bool,
        statusMessage: String?,
        errorMessage: String?,
        onRefreshConsolidated: @escaping () -> Void,
        onRefreshDepartment: @escaping (String) -> Void,
        onClose: @escaping () -> Void
    ) {
        self.catalog = catalog
        self.isFromCache = isFromCache
        self.isRefreshingConsolidated = isRefreshingConsolidated
        self.isRefreshingDepartment = isRefreshingDepartment
        self.statusMessage = statusMessage
        self.errorMessage = errorMessage
        self.onRefreshConsolidated = onRefreshConsolidated
        self.onRefreshDepartment = onRefreshDepartment
        self.onClose = onClose
    }

    private var departmentList: [UfopOfferingDepartment] {
        if !catalog.departments.isEmpty {
            return catalog.departments.sorted { $0.code < $1.code }
        }
        let fallbackCodes = ["DECOM", "DECAT", "DEMAT", "DEFIS", "DEQUI", "DECSI", "DECIV", "DEPRO", "DEELT"]
        return fallbackCodes.enumerated().map { idx, code in
            UfopOfferingDepartment(code: code, name: code, rowIndex: idx)
        }
    }

    private var bannerItems: [CampusBannerItem] {
        var items: [CampusBannerItem] = []
        if let errorMessage, !errorMessage.isEmpty {
            items.append(
                CampusBannerItem(
                    id: "offerings-err",
                    priority: .error,
                    title: "Falha na atualização",
                    message: errorMessage,
                    dismissible: false
                )
            )
        }
        if let statusMessage, !statusMessage.isEmpty {
            items.append(
                CampusBannerItem(
                    id: "offerings-ok",
                    priority: .info,
                    title: statusMessage,
                    systemImage: "checkmark.seal.fill",
                    dismissible: false
                )
            )
        }
        return items
    }

    public var body: some View {
        let isBusy = isRefreshingConsolidated || isRefreshingDepartment
        let resolvedDept = departmentList.first { $0.code == selectedDepartmentCode } ?? departmentList.first

        CampusSheetScaffold(
            title: "Atualizar ofertas",
            subtitle: "Semestre \(catalog.semester) · \(catalog.courseCount) disciplinas · \(catalog.sectionCount) turmas",
            onClose: onClose
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.md) {
                    CampusBannerHost(items: bannerItems)

                    CampusSurfaceCard(cornerRadius: CampusRadius.control, padding: CampusSpacing.md) {
                        VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                            Text("Estado atual dos dados")
                                .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                            Text("Origem: \(isFromCache ? "Atualizado no dispositivo" : "Catálogo embutido no app")")
                                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            Text("Última atualização: \(UfopOfferingsCatalog.formatGeneratedAt(catalog.generatedAt))")
                                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        }
                    }

                    // Camada 1: Catálogo consolidado
                    CampusSurfaceCard(cornerRadius: CampusRadius.card, tint: primaryAccent, padding: CampusSpacing.lg) {
                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            Text("Catálogo consolidado (todos os departamentos)")
                                .font(CampusTypography.titleSmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                            Text("Baixa rapidamente todas as ofertas atualizadas de \(catalog.semester) em uma única consulta leve.")
                                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                            LiquidGlassPrimaryButton(
                                tint: primaryAccent,
                                foreground: onPrimaryAccent,
                                minHeight: minTouch,
                                action: onRefreshConsolidated
                            ) {
                                HStack(spacing: CampusSpacing.sm) {
                                    if isRefreshingConsolidated {
                                        ProgressView()
                                            .tint(onPrimaryAccent)
                                    } else {
                                        Image(systemName: "arrow.down.circle.fill")
                                            .font(CampusTheme.iconFont(size: 15, weight: .semibold))
                                    }
                                    Text(isRefreshingConsolidated ? "Atualizando catálogo..." : "Atualizar catálogo consolidado")
                                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                }
                            }
                            .disabled(isBusy)
                        }
                    }

                    // Camada 2: Consulta ao vivo por departamento direto na UFOP
                    CampusSurfaceCard(cornerRadius: CampusRadius.card, tint: CampusSemanticColors.info(for: colorScheme), padding: CampusSpacing.lg) {
                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            Text("Atualizar departamento ao vivo (UFOP)")
                                .font(CampusTypography.titleSmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                            Text("Consulta em tempo real o quadro de horários oficial da UFOP para conferir vagas e salas de um departamento específico.")
                                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                            Menu {
                                ForEach(departmentList) { dept in
                                    Button {
                                        selectedDepartmentCode = dept.code
                                    } label: {
                                        let label = dept.name == dept.code ? dept.code : "\(dept.code) · \(dept.name)"
                                        if dept.code == resolvedDept?.code {
                                            Label(label, systemImage: "checkmark")
                                        } else {
                                            Text(label)
                                        }
                                    }
                                }
                            } label: {
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text("Departamento selecionado")
                                            .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                        Text(resolvedDept.map { $0.name == $0.code ? $0.code : "\($0.code) · \($0.name)" } ?? selectedDepartmentCode)
                                            .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                            .lineLimit(1)
                                    }
                                    Spacer()
                                    Image(systemName: "chevron.up.chevron.down")
                                        .font(CampusTheme.iconFont(size: 12, weight: .bold))
                                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                }
                                .padding(CampusSpacing.md)
                                .liquidGlassCard(cornerRadius: CampusRadius.control, highContrast: hc, useSurface2: true)
                            }
                            .buttonStyle(.plain)
                            .disabled(isBusy)
                            .minimumTouchTarget(minTouch)
                            .accessibilityLabel("Selecionar departamento para atualização ao vivo")

                            Button {
                                if let code = resolvedDept?.code {
                                    onRefreshDepartment(code)
                                }
                            } label: {
                                HStack(spacing: CampusSpacing.sm) {
                                    if isRefreshingDepartment {
                                        ProgressView()
                                    } else {
                                        Image(systemName: "antenna.radiowaves.left.and.right")
                                            .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                                    }
                                    Text(isRefreshingDepartment ? "Consultando \(resolvedDept?.code ?? selectedDepartmentCode)..." : "Atualizar \(resolvedDept?.code ?? selectedDepartmentCode) ao vivo")
                                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                }
                                .foregroundStyle(CampusSemanticColors.info(for: colorScheme))
                                .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                                .background(
                                    Capsule(style: .continuous)
                                        .fill(CampusSemanticColors.info(for: colorScheme).opacity(colorScheme == .dark ? 0.22 : 0.14))
                                )
                            }
                            .buttonStyle(.plain)
                            .disabled(isBusy)
                            .minimumTouchTarget(minTouch)
                        }
                    }
                }
                .padding(CampusSpacing.lg)
            }
        }
        .onAppear {
            if !departmentList.contains(where: { $0.code == selectedDepartmentCode }),
               let first = departmentList.first {
                selectedDepartmentCode = first.code
            }
        }
    }
}

// MARK: - Sheet: Importar JSON de Ofertas UFOP

public struct PlannerImportJsonSheetView: View {
    public let onImport: ([UfopOfferingCourse]) -> Void
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme

    @State private var rawJsonText: String = """
    [
      {
        "semestre": "2026/2",
        "departamento_sigla": "DECAT",
        "codigo": "CAT190",
        "disciplina": "Robótica Industrial",
        "turma": "11",
        "horario": "SEG 17:10-18:50(T) / QUA 17:10-18:50(T)",
        "local": "EM/OP",
        "professor": "Docente UFOP"
      }
    ]
    """
    @State private var errorMessage: String?

    private var hc: Bool { appearance.accessibility.highContrastMode }
    private var boldBoost: Bool { appearance.accessibility.boldTextBoost }
    private var minTouch: CGFloat { appearance.accessibility.minTouchHeight }
    private var primaryAccent: Color { appearance.accentColor.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { appearance.accentColor.onPrimary(for: colorScheme) }

    public init(
        onImport: @escaping ([UfopOfferingCourse]) -> Void,
        onClose: @escaping () -> Void
    ) {
        self.onImport = onImport
        self.onClose = onClose
    }

    public var body: some View {
        CampusSheetScaffold(
            title: "Importar ofertas em JSON",
            subtitle: "Cole a lista de turmas para adicionar ao catálogo local",
            onClose: onClose
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.md) {
                    if let errorMessage, !errorMessage.isEmpty {
                        CampusBannerHost(
                            items: [
                                CampusBannerItem(
                                    id: "json-err",
                                    priority: .error,
                                    title: "Erro ao importar",
                                    message: errorMessage,
                                    dismissible: true
                                )
                            ],
                            onDismiss: { _ in self.errorMessage = nil }
                        )
                    }

                    TextEditor(text: $rawJsonText)
                        .font(CampusTheme.iconFont(size: 12, weight: .regular, design: .monospaced))
                        .frame(minHeight: 200)
                        .padding(CampusSpacing.sm)
                        .scrollContentBackground(.hidden)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: hc), lineWidth: 1)
                        )
                        .accessibilityLabel("Campo de texto JSON para importar ofertas")
                }
                .padding(CampusSpacing.lg)
            }
        } footer: {
            LiquidGlassPrimaryButton(
                tint: primaryAccent,
                foreground: onPrimaryAccent,
                minHeight: minTouch
            ) {
                do {
                    let imported = try UfopOfferingsCatalog.parseCustomImportJson(rawJsonText)
                    errorMessage = nil
                    onImport(imported)
                } catch {
                    errorMessage = error.localizedDescription
                }
            } label: {
                Text("Importar para o Catálogo")
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
            }
        }
    }
}
