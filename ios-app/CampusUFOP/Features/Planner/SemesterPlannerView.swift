import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

// MARK: - Planejador de Semestre (Tela Cheia Adaptativa · Paridade Android ↔ iOS)

private enum PlannerCompactTab: String, CaseIterable, Identifiable {
    case grid
    case catalog

    var id: String { rawValue }

    var title: String {
        switch self {
        case .grid: return "Grade"
        case .catalog: return "Catálogo"
        }
    }

    var systemImage: String {
        switch self {
        case .grid: return "calendar"
        case .catalog: return "books.vertical"
        }
    }
}

private enum PlannerSheetRoute: Identifiable {
    case turmaDetail(code: String, turmaId: String)
    case conflict(day: String, time: String)
    case options
    case updateOfferings
    case importJson

    var id: String {
        switch self {
        case .turmaDetail(let code, let turmaId): return "turma_\(code)_\(turmaId)"
        case .conflict(let day, let time): return "conflict_\(day)_\(time)"
        case .options: return "options"
        case .updateOfferings: return "update_offerings"
        case .importJson: return "import_json"
        }
    }
}

private enum PendingOptionsAction {
    case applyToStudies
    case updateOfferings
    case importJson
    case clearPlan
}

public struct SemesterPlannerView: View {
    public let store: CampusStore
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.verticalSizeClass) private var verticalSizeClass

    // Catálogo & Dados
    @State private var catalogData: UfopOfferingsCatalogData = UfopOfferingsCatalogData()
    @State private var isCatalogFromCache: Bool = false
    @State private var customOfferings: [UfopOfferingCourse] = []
    @State private var curriculumMap: [String: PlannerCourseCurriculumInfo] = [:]

    // Cenários persistidos
    @State private var scenarios: [PlannerScenario] = []
    @State private var activeScenarioId: String = "plan-principal"

    // Estado de UI & Filtros
    @State private var compactTab: PlannerCompactTab = .grid
    @State private var headerCollapsed: Bool = false
    @State private var turnoFilter: PlannerTurnoFilter = .all
    @State private var catalogFilter: PlannerCatalogFilter = .available
    @State private var showOnlyMatrixPending: Bool = true
    @State private var departmentFilter: String = "ALL"
    @State private var searchQuery: String = ""
    @State private var slotFilter: PlannerSlotFilter? = nil
    @State private var expandedCourseCode: String? = nil
    @State private var highlightLegend: PlannerHighlightFilter? = nil

    // Sheets, alertas e atualização online
    @State private var activeSheet: PlannerSheetRoute? = nil
    @State private var pendingPostOptionsAction: PendingOptionsAction? = nil
    @State private var showApplyConfirmation: Bool = false
    @State private var showClearPlanConfirmation: Bool = false
    @State private var pendingApplyPreview: [PlannerApplyPreviewItem] = []

    @State private var isRefreshingConsolidated: Bool = false
    @State private var isRefreshingDepartment: Bool = false
    @State private var refreshStatusMessage: String? = nil
    @State private var refreshErrorMessage: String? = nil

    @State private var toastMessage: String? = nil
    @State private var toastTask: Task<Void, Never>? = nil
    @State private var hasLoadedInitialData: Bool = false

    public init(store: CampusStore, onClose: @escaping () -> Void) {
        self.store = store
        self.onClose = onClose
    }

    private var hc: Bool { appearance.accessibility.highContrastMode }
    private var boldBoost: Bool { appearance.accessibility.boldTextBoost }
    private var reduceMotion: Bool { appearance.accessibility.reduceMotion }
    private var minTouch: CGFloat { appearance.accessibility.minTouchHeight }
    private var primaryAccent: Color { appearance.accentColor.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { appearance.accentColor.onPrimary(for: colorScheme) }

    private var mergedOfferings: [UfopOfferingCourse] {
        SemesterPlannerEngine.mergeOfferings(
            catalog: catalogData.offerings,
            custom: customOfferings,
            store: store
        )
    }

    private var offeringsByCode: [String: UfopOfferingCourse] {
        Dictionary(
            mergedOfferings.map { ($0.code.uppercased(), $0) },
            uniquingKeysWith: { first, _ in first }
        )
    }

    private var defaultWeeklyLimit: Int {
        SemesterPlannerEngine.defaultWeeklyHoursLimit(for: store)
    }

    private var effectiveWeeklyLimit: Int {
        SemesterPlannerEngine.effectiveWeeklyHoursLimit(for: store)
    }

    private var extraWeeklyHoursDelta: Int {
        max(0, effectiveWeeklyLimit - defaultWeeklyLimit)
    }

    private var activeScenario: PlannerScenario {
        if let found = scenarios.first(where: { $0.id == activeScenarioId }) {
            return found
        }
        return scenarios.first ?? PlannerScenario(
            id: "plan-principal",
            name: "Plano \(catalogData.semester) · Principal",
            maxHours: effectiveWeeklyLimit,
            items: [],
            blockedSlots: []
        )
    }

    public var body: some View {
        let scenario = activeScenario
        let byCode = offeringsByCode
        let occupancy = SemesterPlannerEngine.planOccupancy(scenario: scenario, offeringsByCode: byCode)
        let conflicts = SemesterPlannerEngine.conflicts(from: occupancy)
        let validCombos = SemesterPlannerEngine.computeValidCombinations(scenario: scenario, offeringsByCode: byCode)
        let currentSig = SemesterPlannerEngine.scenarioSignature(scenario)
        let activeComboIdx = validCombos.firstIndex { SemesterPlannerEngine.combinationSignature($0) == currentSig }
        let totalHours = SemesterPlannerEngine.totalPlannedHours(scenario: scenario, offeringsByCode: byCode)
        let enrolledCount = scenario.items.filter { $0.status == .enrolled }.count
        let plannedCount = scenario.items.filter { $0.status == .planned }.count

        GeometryReader { geo in
            let isSplitLayout = geo.size.width >= 760 && (verticalSizeClass == .regular || geo.size.height >= 500)

            ZStack(alignment: .bottom) {
                LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

                VStack(spacing: CampusSpacing.sm) {
                    topNavigationBar(
                        scenario: scenario,
                        totalHours: totalHours,
                        plannedCount: plannedCount,
                        enrolledCount: enrolledCount,
                        conflictCount: conflicts.count,
                        isSplitLayout: isSplitLayout
                    )

                    if !isSplitLayout {
                        compactHeaderControls(
                            scenario: scenario,
                            totalHours: totalHours,
                            plannedCount: plannedCount,
                            enrolledCount: enrolledCount,
                            conflictCount: conflicts.count
                        )
                    }

                    if let firstConflict = conflicts.first {
                        conflictAlertBanner(firstConflict)
                    }

                    if isSplitLayout {
                        HStack(alignment: .top, spacing: CampusSpacing.md) {
                            SemesterPlannerGridView(
                                scenario: scenario,
                                occupancy: occupancy,
                                turnoFilter: turnoFilter,
                                highlightLegend: highlightLegend,
                                validCombinationsCount: validCombos.count,
                                activeCombinationIndex: activeComboIdx,
                                isLandscapeLayout: true,
                                onChangeTurno: { turnoFilter = $0 },
                                onStepCombination: { stepCombination(delta: $0, combos: validCombos) },
                                onTapOccupied: { code, turmaId in
                                    activeSheet = .turmaDetail(code: code, turmaId: turmaId)
                                },
                                onTapConflict: { day, time in
                                    activeSheet = .conflict(day: day, time: time)
                                },
                                onTapEmpty: { day, time in
                                    slotFilter = PlannerSlotFilter(day: day, time: time)
                                    catalogFilter = .all
                                    showOnlyMatrixPending = false
                                },
                                onToggleBlocked: { day, time in
                                    toggleBlockedSlot(day: day, time: time)
                                }
                            )
                            .frame(maxWidth: .infinity, maxHeight: .infinity)

                            SemesterPlannerCatalogPaneView(
                                offerings: mergedOfferings,
                                departments: catalogData.departments,
                                scenario: scenario,
                                occupancy: occupancy,
                                curriculumMap: curriculumMap,
                                searchQuery: $searchQuery,
                                catalogFilter: $catalogFilter,
                                showOnlyMatrixPending: $showOnlyMatrixPending,
                                departmentFilter: $departmentFilter,
                                slotFilter: $slotFilter,
                                expandedCourseCode: $expandedCourseCode,
                                onToggleTurma: { code, turmaId in
                                    toggleTurmaInPlan(code: code, turmaId: turmaId)
                                },
                                onOpenImportJson: { activeSheet = .importJson },
                                onOpenUpdateOfferings: { openUpdateOfferingsSheet() }
                            )
                            .frame(width: min(380, max(280, geo.size.width * 0.38)))
                            .frame(maxHeight: .infinity)
                        }
                        .padding(.horizontal, CampusSpacing.lg)
                        .padding(.bottom, CampusSpacing.md)
                    } else {
                        Group {
                            if compactTab == .grid {
                                SemesterPlannerGridView(
                                    scenario: scenario,
                                    occupancy: occupancy,
                                    turnoFilter: turnoFilter,
                                    highlightLegend: highlightLegend,
                                    validCombinationsCount: validCombos.count,
                                    activeCombinationIndex: activeComboIdx,
                                    isLandscapeLayout: false,
                                    onChangeTurno: { turnoFilter = $0 },
                                    onStepCombination: { stepCombination(delta: $0, combos: validCombos) },
                                    onTapOccupied: { code, turmaId in
                                        activeSheet = .turmaDetail(code: code, turmaId: turmaId)
                                    },
                                    onTapConflict: { day, time in
                                        activeSheet = .conflict(day: day, time: time)
                                    },
                                    onTapEmpty: { day, time in
                                        slotFilter = PlannerSlotFilter(day: day, time: time)
                                        catalogFilter = .all
                                        showOnlyMatrixPending = false
                                        compactTab = .catalog
                                    },
                                    onToggleBlocked: { day, time in
                                        toggleBlockedSlot(day: day, time: time)
                                    }
                                )
                            } else {
                                SemesterPlannerCatalogPaneView(
                                    offerings: mergedOfferings,
                                    departments: catalogData.departments,
                                    scenario: scenario,
                                    occupancy: occupancy,
                                    curriculumMap: curriculumMap,
                                    searchQuery: $searchQuery,
                                    catalogFilter: $catalogFilter,
                                    showOnlyMatrixPending: $showOnlyMatrixPending,
                                    departmentFilter: $departmentFilter,
                                    slotFilter: $slotFilter,
                                    expandedCourseCode: $expandedCourseCode,
                                    onToggleTurma: { code, turmaId in
                                        toggleTurmaInPlan(code: code, turmaId: turmaId)
                                    },
                                    onOpenImportJson: { activeSheet = .importJson },
                                    onOpenUpdateOfferings: { openUpdateOfferingsSheet() }
                                )
                            }
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .padding(.horizontal, CampusSpacing.lg)
                        .padding(.bottom, CampusSpacing.sm)
                        .animation(CampusMotion.spatialSnappy(reduceMotion), value: compactTab)
                    }
                }

                if let toastMessage, !toastMessage.isEmpty {
                    toastPill(toastMessage)
                        .padding(.bottom, CampusSpacing.lg)
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                }
            }
        }
        .task {
            if !hasLoadedInitialData {
                loadInitialPlannerState()
                hasLoadedInitialData = true
            }
        }
        .onAppear {
            if hasLoadedInitialData {
                curriculumMap = SemesterPlannerEngine.buildCurriculumInfoMap(for: store)
            }
        }
        .sheet(item: $activeSheet, onDismiss: {
            guard let action = pendingPostOptionsAction else { return }
            pendingPostOptionsAction = nil
            switch action {
            case .applyToStudies:
                requestApplyPlannedToStudies()
            case .updateOfferings:
                openUpdateOfferingsSheet()
            case .importJson:
                activeSheet = .importJson
            case .clearPlan:
                showClearPlanConfirmation = true
            }
        }) { route in
            sheetContent(for: route, scenario: scenario, byCode: byCode, occupancy: occupancy)
                .presentationCornerRadius(CampusRadius.sheet)
        }
        .alert("Aplicar inclusões nas minhas matérias", isPresented: $showApplyConfirmation) {
            let newCount = pendingApplyPreview.filter { !$0.alreadyEnrolledInStore }.count
            if newCount > 0 {
                Button("Cadastrar \(newCount) \(newCount == 1 ? "matéria" : "matérias")") {
                    confirmApplyPlannedToStudies()
                }
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text(buildApplyConfirmationMessage())
        }
        .alert("Limpar turmas deste plano?", isPresented: $showClearPlanConfirmation) {
            Button("Limpar plano", role: .destructive) {
                clearActiveScenario()
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Todas as turmas e horários bloqueados do cenário \"\(scenario.name)\" serão removidos.")
        }
    }

    // MARK: - Cabeçalho Principal

    private func topNavigationBar(
        scenario: PlannerScenario,
        totalHours: Int,
        plannedCount: Int,
        enrolledCount: Int,
        conflictCount: Int,
        isSplitLayout: Bool
    ) -> some View {
        HStack(spacing: CampusSpacing.sm) {
            Button(action: onClose) {
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 15, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    .frame(width: 40, height: 40)
                    .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel("Fechar Planejador de Semestre")

            VStack(alignment: .leading, spacing: 2) {
                Text("Planejador")
                    .font(CampusTypography.titleLarge(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    .accessibilityAddTraits(.isHeader)

                if isSplitLayout {
                    scenarioMenuPill(scenario: scenario)
                }
            }

            if isSplitLayout {
                Spacer(minLength: CampusSpacing.sm)
                inlineStatsBar(
                    totalHours: totalHours,
                    maxHours: effectiveWeeklyLimit,
                    extraHoursDelta: extraWeeklyHoursDelta,
                    totalItems: scenario.items.count,
                    plannedCount: plannedCount,
                    enrolledCount: enrolledCount,
                    conflictCount: conflictCount
                )
            }

            Spacer(minLength: CampusSpacing.xs)

            if plannedCount > 0 && isSplitLayout {
                Button {
                    requestApplyPlannedToStudies()
                } label: {
                    Label("Aplicar (\(plannedCount))", systemImage: "checkmark.circle.fill")
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .foregroundStyle(onPrimaryAccent)
                        .padding(.horizontal, CampusSpacing.md)
                        .frame(minHeight: 40)
                        .liquidGlassCapsule(selected: true, accent: CampusSemanticColors.success(for: colorScheme), interactive: true, highContrast: hc)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Aplicar \(plannedCount) inclusões nas minhas matérias")
            }

            Button {
                openUpdateOfferingsSheet()
            } label: {
                HStack(spacing: 5) {
                    if isRefreshingConsolidated || isRefreshingDepartment {
                        ProgressView()
                            .scaleEffect(0.8)
                    } else {
                        Image(systemName: "arrow.clockwise")
                            .font(CampusTheme.iconFont(size: 13, weight: .bold))
                    }
                    Text(isSplitLayout ? "Atualizar ofertas" : "Ofertas")
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .lineLimit(1)
                }
                .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor))
                .padding(.horizontal, CampusSpacing.md)
                .frame(minHeight: 40)
                .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel("Atualizar ofertas da UFOP")

            Button {
                activeSheet = .options
            } label: {
                Image(systemName: "ellipsis")
                    .font(CampusTheme.iconFont(size: 15, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    .frame(width: 40, height: 40)
                    .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel("Opções do Planejador")
        }
        .padding(.horizontal, CampusSpacing.lg)
        .padding(.top, CampusSpacing.md)
    }

    private func scenarioMenuPill(scenario: PlannerScenario) -> some View {
        Menu {
            ForEach(scenarios) { candidate in
                Button {
                    activeScenarioId = candidate.id
                    highlightLegend = nil
                    persistPlannerState()
                } label: {
                    if candidate.id == scenario.id {
                        Label(candidate.name, systemImage: "checkmark")
                    } else {
                        Text(candidate.name)
                    }
                }
            }

            Divider()

            Button {
                createNewScenario()
            } label: {
                Label("Novo cenário de grade", systemImage: "plus")
            }
        } label: {
            HStack(spacing: 4) {
                Text(scenario.name)
                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .lineLimit(1)
                Image(systemName: "chevron.down")
                    .font(CampusTheme.iconFont(size: 10, weight: .bold))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
            }
        }
        .buttonStyle(.plain)
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("Selecionar cenário, atual \(scenario.name)")
    }

    // MARK: - Controles Compactos (Portrait)

    private func compactHeaderControls(
        scenario: PlannerScenario,
        totalHours: Int,
        plannedCount: Int,
        enrolledCount: Int,
        conflictCount: Int
    ) -> some View {
        VStack(spacing: CampusSpacing.xs + 2) {
            HStack(spacing: CampusSpacing.sm) {
                Menu {
                    ForEach(scenarios) { candidate in
                        Button {
                            activeScenarioId = candidate.id
                            highlightLegend = nil
                            persistPlannerState()
                        } label: {
                            if candidate.id == scenario.id {
                                Label(candidate.name, systemImage: "checkmark")
                            } else {
                                Text(candidate.name)
                            }
                        }
                    }
                    Divider()
                    Button {
                        createNewScenario()
                    } label: {
                        Label("Criar novo cenário", systemImage: "plus")
                    }
                } label: {
                    HStack(spacing: 6) {
                        Text(scenario.name)
                            .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                            .lineLimit(1)
                        Spacer(minLength: 4)
                        Image(systemName: "chevron.down")
                            .font(CampusTheme.iconFont(size: 11, weight: .bold))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                    }
                    .padding(.horizontal, CampusSpacing.md)
                    .frame(maxWidth: .infinity, minHeight: 40)
                    .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: hc)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)

                Button {
                    withAnimation(reduceMotion ? nil : .snappy(duration: 0.2)) {
                        headerCollapsed.toggle()
                    }
                } label: {
                    Image(systemName: headerCollapsed ? "chevron.down" : "chevron.up")
                        .font(CampusTheme.iconFont(size: 13, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                        .frame(width: 40, height: 40)
                        .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: hc)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel(headerCollapsed ? "Expandir resumo de carga horária" : "Recolher resumo de carga horária")
            }

            if !headerCollapsed {
                CampusSurfaceCard(cornerRadius: CampusRadius.control, padding: CampusSpacing.md) {
                    VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                        workloadBar(
                            totalHours: totalHours,
                            maxHours: effectiveWeeklyLimit,
                            extraHoursDelta: extraWeeklyHoursDelta,
                            totalItems: scenario.items.count
                        )

                        HStack(spacing: CampusSpacing.xs + 2) {
                            legendStatPill(
                                label: "Inclusões",
                                count: plannedCount,
                                tone: CampusSemanticColors.success(for: colorScheme),
                                filter: .planned
                            )
                            legendStatPill(
                                label: "Matric.",
                                count: enrolledCount,
                                tone: CampusSemanticColors.info(for: colorScheme),
                                filter: .enrolled
                            )
                            legendStatPill(
                                label: "Conflitos",
                                count: conflictCount,
                                tone: CampusSemanticColors.danger(for: colorScheme),
                                filter: .conflict
                            )
                        }

                        if plannedCount > 0 {
                            Button {
                                requestApplyPlannedToStudies()
                            } label: {
                                HStack(spacing: CampusSpacing.xs + 2) {
                                    Image(systemName: "checkmark.circle.fill")
                                        .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                                    Text("Aplicar inclusões nas minhas matérias (\(plannedCount))")
                                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.85)
                                }
                                .foregroundStyle(onPrimaryAccent)
                                .frame(maxWidth: .infinity, minHeight: 40)
                                .liquidGlassCapsule(selected: true, accent: CampusSemanticColors.success(for: colorScheme), interactive: true, highContrast: hc)
                            }
                            .buttonStyle(.plain)
                            .minimumTouchTarget(minTouch)
                        }
                    }
                }
            }

            // Tabs Grade | Catálogo com destaque e animação de deslize
            let tabs = PlannerCompactTab.allCases
            let activeIndex = CGFloat(tabs.firstIndex(of: compactTab) ?? 0)
            let tabSpacing = CampusSpacing.xs
            HStack(spacing: tabSpacing) {
                ForEach(tabs) { tab in
                    let selected = compactTab == tab
                    Button {
                        withAnimation(reduceMotion ? nil : .spring(response: 0.30, dampingFraction: 0.80)) {
                            compactTab = tab
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: tab.systemImage)
                                .font(CampusTheme.iconFont(size: 13, weight: selected ? .bold : .semibold))
                                .accessibilityHidden(true)
                            Text(tab.title)
                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        }
                        .foregroundStyle(
                            selected
                                ? onPrimaryAccent
                                : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor)
                        )
                        .frame(maxWidth: .infinity, minHeight: max(40, minTouch - 4))
                        .contentShape(Capsule(style: .continuous))
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityAddTraits(selected ? .isSelected : [])
                }
            }
            .background {
                GeometryReader { geo in
                    let count = max(tabs.count, 1)
                    let totalSpacing = tabSpacing * CGFloat(max(count - 1, 0))
                    let slotWidth = max(1, (geo.size.width - totalSpacing) / CGFloat(count))
                    let centerX = slotWidth / 2 + activeIndex * (slotWidth + tabSpacing)

                    Capsule(style: .continuous)
                        .fill(primaryAccent)
                        .frame(width: slotWidth, height: geo.size.height)
                        .position(x: centerX, y: geo.size.height / 2)
                        .animation(reduceMotion ? nil : .spring(response: 0.30, dampingFraction: 0.80), value: compactTab)
                }
                .allowsHitTesting(false)
            }
            .padding(4)
            .background(
                Capsule(style: .continuous)
                    .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
            )
            .overlay(
                Capsule(style: .continuous)
                    .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: hc), lineWidth: hc ? 2 : 1)
            )
        }
        .padding(.horizontal, CampusSpacing.lg)
    }

    private func inlineStatsBar(
        totalHours: Int,
        maxHours: Int,
        extraHoursDelta: Int,
        totalItems: Int,
        plannedCount: Int,
        enrolledCount: Int,
        conflictCount: Int
    ) -> some View {
        let pct = maxHours > 0 ? min(1.0, Double(totalHours) / Double(maxHours)) : 0
        let warningTone = CampusSemanticColors.warning(for: colorScheme)
        let barTone: Color = {
            if totalHours > maxHours { return CampusSemanticColors.danger(for: colorScheme) }
            if pct >= 0.90 { return warningTone }
            return CampusSemanticColors.success(for: colorScheme)
        }()

        return HStack(spacing: CampusSpacing.sm) {
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 5) {
                    Text("\(totalHours)/\(maxHours)h")
                        .font(CampusTheme.tabularFont(size: 12, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    if extraHoursDelta > 0 {
                        Text("+\(extraHoursDelta)h Aumento")
                            .font(CampusTheme.tabularFont(size: 9.5, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.accessibleTextColor(warningTone, scheme: colorScheme))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(Capsule(style: .continuous).fill(warningTone.opacity(colorScheme == .dark ? 0.22 : 0.14)))
                    }
                    Text("· \(totalItems) \(totalItems == 1 ? "turma" : "turmas")")
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                }
                GeometryReader { proxy in
                    ZStack(alignment: .leading) {
                        Capsule().fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                        Capsule().fill(barTone).frame(width: max(totalHours > 0 ? 6 : 0, proxy.size.width * pct))
                    }
                }
                .frame(width: 110, height: 5)
            }

            legendStatPill(label: "Inc.", count: plannedCount, tone: CampusSemanticColors.success(for: colorScheme), filter: .planned)
            legendStatPill(label: "Mat.", count: enrolledCount, tone: CampusSemanticColors.info(for: colorScheme), filter: .enrolled)
            legendStatPill(label: "Conf.", count: conflictCount, tone: CampusSemanticColors.danger(for: colorScheme), filter: .conflict)
        }
    }

    private func workloadBar(totalHours: Int, maxHours: Int, extraHoursDelta: Int, totalItems: Int) -> some View {
        let pctInt = maxHours > 0 ? Int((Double(totalHours) * 100.0 / Double(maxHours)).rounded()) : 0
        let clampedFraction = min(1.0, max(0.0, Double(totalHours) / Double(max(1, maxHours))))
        let warningTone = CampusSemanticColors.warning(for: colorScheme)
        let barTone: Color = {
            if totalHours > maxHours { return CampusSemanticColors.danger(for: colorScheme) }
            if pctInt >= 90 { return warningTone }
            return CampusSemanticColors.success(for: colorScheme)
        }()

        return VStack(alignment: .leading, spacing: 5) {
            HStack(spacing: 6) {
                Text("\(totalHours)/\(maxHours)h semanais (\(pctInt)%) · \(totalItems) \(totalItems == 1 ? "turma" : "turmas")")
                    .font(CampusTheme.tabularFont(size: 12, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    .lineLimit(1)

                Spacer(minLength: 4)

                if extraHoursDelta > 0 {
                    Text("+\(extraHoursDelta)h Aumento")
                        .font(CampusTheme.tabularFont(size: 10, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.accessibleTextColor(warningTone, scheme: colorScheme))
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background(Capsule(style: .continuous).fill(warningTone.opacity(colorScheme == .dark ? 0.22 : 0.14)))
                }
            }

            GeometryReader { proxy in
                ZStack(alignment: .leading) {
                    Capsule(style: .continuous)
                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    Capsule(style: .continuous)
                        .fill(barTone)
                        .frame(width: max(totalHours > 0 ? 8 : 0, proxy.size.width * clampedFraction))
                }
            }
            .frame(height: 6)
            .accessibilityHidden(true)
        }
    }

    private func legendStatPill(
        label: String,
        count: Int,
        tone: Color,
        filter: PlannerHighlightFilter
    ) -> some View {
        let isSelected = highlightLegend == filter
        return Button {
            highlightLegend = isSelected ? nil : filter
            compactTab = .grid
        } label: {
            HStack(spacing: 4) {
                Circle()
                    .fill(tone)
                    .frame(width: 7, height: 7)
                    .accessibilityHidden(true)
                Text("\(label) \(count)")
                    .font(CampusTheme.tabularFont(size: 11, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(
                        isSelected
                            ? tone
                            : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor)
                    )
                    .lineLimit(1)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .frame(maxWidth: .infinity)
            .background(
                Capsule(style: .continuous)
                    .fill(
                        isSelected
                            ? tone.opacity(colorScheme == .dark ? 0.24 : 0.16)
                            : CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor)
                    )
            )
            .overlay(
                Capsule(style: .continuous)
                    .strokeBorder(isSelected ? tone : Color.clear, lineWidth: 1.2)
            )
        }
        .buttonStyle(.plain)
        .minimumTouchTarget(minTouch)
        .accessibilityLabel("\(label): \(count)")
        .accessibilityHint("Toque para destacar na grade")
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private func conflictAlertBanner(_ conflict: PlannerConflict) -> some View {
        CampusBannerHost(
            items: [
                CampusBannerItem(
                    id: "planner-conflict-\(conflict.key)",
                    priority: .error,
                    title: conflict.summaryDescription,
                    message: "Toque em Resolver para trocar a turma ou remover uma das disciplinas.",
                    systemImage: "exclamationmark.triangle.fill",
                    actionTitle: "Resolver",
                    dismissible: false
                )
            ],
            onAction: { _ in
                activeSheet = .conflict(day: conflict.day, time: conflict.time)
            }
        )
        .padding(.horizontal, CampusSpacing.lg)
    }

    private func toastPill(_ message: String) -> some View {
        Text(message)
            .font(CampusTypography.labelMedium(boldBoost: boldBoost))
            .foregroundStyle(onPrimaryAccent)
            .padding(.horizontal, CampusSpacing.lg)
            .padding(.vertical, CampusSpacing.sm + 2)
            .background(
                Capsule(style: .continuous)
                    .fill(primaryAccent)
                    .shadow(color: Color.black.opacity(0.25), radius: 8, x: 0, y: 4)
            )
            .accessibilityLabel(message)
    }

    // MARK: - Roteamento de Sheets

    @ViewBuilder
    private func sheetContent(
        for route: PlannerSheetRoute,
        scenario: PlannerScenario,
        byCode: [String: UfopOfferingCourse],
        occupancy: [String: [PlannerOccupancyEntry]]
    ) -> some View {
        switch route {
        case .turmaDetail(let code, let turmaId):
            if let course = byCode[code.uppercased()],
               let turma = course.turmas.first(where: { $0.id == turmaId }),
               let item = scenario.items.first(where: { $0.code.uppercased() == code.uppercased() }) {
                PlannerTurmaDetailSheetView(
                    course: course,
                    turma: turma,
                    item: item,
                    scenario: scenario,
                    occupancy: occupancy,
                    onSwitchTurma: { newTurmaId in
                        toggleTurmaInPlan(code: code, turmaId: newTurmaId)
                        activeSheet = nil
                    },
                    onToggleStatus: {
                        toggleItemStatus(code: code)
                        activeSheet = nil
                    },
                    onRemove: {
                        removeCourseFromPlan(code: code)
                        activeSheet = nil
                    },
                    onClose: { activeSheet = nil }
                )
            } else {
                CampusSheetScaffold(title: "Turma indisponível", onClose: { activeSheet = nil }) {
                    CampusEmptyState(
                        systemImage: "exclamationmark.circle",
                        title: "Turma não encontrada",
                        description: "Os dados desta turma não estão mais no plano atual."
                    )
                }
            }

        case .conflict(let day, let time):
            let key = SemesterPlannerEngine.slotKey(day: day, time: time)
            let entries = occupancy[key] ?? []
            if entries.isEmpty {
                CampusSheetScaffold(title: "Conflito resolvido", onClose: { activeSheet = nil }) {
                    CampusEmptyState(
                        systemImage: "checkmark.circle",
                        title: "Sem conflito neste horário",
                        description: "As turmas deste horário já não estão em conflito."
                    )
                }
                .onAppear {
                    activeSheet = nil
                }
            } else {
                PlannerConflictResolutionSheetView(
                    dayCode: day,
                    time: time,
                    entries: entries,
                    scenario: scenario,
                    occupancy: occupancy,
                    onSwitchTurma: { code, newTurmaId in
                        toggleTurmaInPlan(code: code, turmaId: newTurmaId)
                        activeSheet = nil
                    },
                    onRemoveCourse: { code in
                        removeCourseFromPlan(code: code)
                        activeSheet = nil
                    },
                    onClose: { activeSheet = nil }
                )
            }

        case .options:
            let plannedCount = scenario.items.filter { $0.status == .planned }.count
            let activeCourseCode = SemesterPlannerEngine.resolveStudentMatrix(for: store).matrix.courseCode
            PlannerOptionsSheetView(
                scenarioName: scenario.name,
                plannedCount: plannedCount,
                canDeleteScenario: scenarios.count > 1,
                defaultWeeklyLimit: defaultWeeklyLimit,
                effectiveWeeklyLimit: effectiveWeeklyLimit,
                courseCode: activeCourseCode,
                onUpdateWeeklyHoursLimit: { newLimit in
                    let sanitizedLimit = DynamicGridRuleSettings.sanitizeWeeklyLimit(newLimit)
                    let updatedSettings = store.dynamicGridRuleSettings.updatingWeeklyLimit(
                        sanitizedLimit,
                        forCourseCode: activeCourseCode,
                        defaultLimit: defaultWeeklyLimit
                    )
                    store.updateDynamicGridRuleSettings(updatedSettings)
                    mutateActiveScenario { plan in
                        plan.maxHours = sanitizedLimit
                    }
                    let delta = max(0, sanitizedLimit - defaultWeeklyLimit)
                    showToast(
                        delta > 0
                            ? "Limite semanal: \(sanitizedLimit)h (+\(delta)h aumento)"
                            : "Limite semanal restaurado (\(defaultWeeklyLimit)h)"
                    )
                },
                onApplyToStudies: {
                    pendingPostOptionsAction = .applyToStudies
                    activeSheet = nil
                },
                onOpenUpdateOfferings: {
                    pendingPostOptionsAction = .updateOfferings
                    activeSheet = nil
                },
                onCreateScenario: {
                    pendingPostOptionsAction = nil
                    createNewScenario()
                    activeSheet = nil
                },
                onOpenImportJson: {
                    pendingPostOptionsAction = .importJson
                    activeSheet = nil
                },
                onClearPlan: {
                    pendingPostOptionsAction = .clearPlan
                    activeSheet = nil
                },
                onDeleteScenario: {
                    pendingPostOptionsAction = nil
                    deleteActiveScenario()
                    activeSheet = nil
                },
                onClose: {
                    pendingPostOptionsAction = nil
                    activeSheet = nil
                }
            )

        case .updateOfferings:
            PlannerUpdateOfferingsSheetView(
                catalog: catalogData,
                isFromCache: isCatalogFromCache,
                isRefreshingConsolidated: isRefreshingConsolidated,
                isRefreshingDepartment: isRefreshingDepartment,
                statusMessage: refreshStatusMessage,
                errorMessage: refreshErrorMessage,
                onRefreshConsolidated: { performConsolidatedRefresh() },
                onRefreshDepartment: { deptCode in performLiveDepartmentRefresh(deptCode) },
                onClose: { activeSheet = nil }
            )

        case .importJson:
            PlannerImportJsonSheetView(
                onImport: { imported in
                    handleCustomOfferingsImport(imported)
                    activeSheet = nil
                },
                onClose: { activeSheet = nil }
            )
        }
    }

    // MARK: - Carga Inicial e Persistência

    private func loadInitialPlannerState() {
        let loaded = UfopOfferingsCatalog.loadCatalog()
        catalogData = loaded.catalog
        isCatalogFromCache = loaded.isFromCache
        curriculumMap = SemesterPlannerEngine.buildCurriculumInfoMap(for: store)

        if let saved = SemesterPlannerStore.load() {
            customOfferings = saved.customOfferings
            scenarios = saved.scenarios
            activeScenarioId = saved.scenarios.contains(where: { $0.id == saved.activeScenarioId })
                ? saved.activeScenarioId
                : (saved.scenarios.first?.id ?? "plan-principal")
        } else {
            let offerings = SemesterPlannerEngine.mergeOfferings(
                catalog: loaded.catalog.offerings,
                custom: [],
                store: store
            )
            let initial = SemesterPlannerEngine.buildInitialScenario(
                store: store,
                offerings: offerings,
                semesterLabel: loaded.catalog.semester.isEmpty ? "2026/2" : loaded.catalog.semester
            )
            scenarios = [initial]
            activeScenarioId = initial.id
            persistPlannerState()
        }
    }

    private func persistPlannerState() {
        let state = PlannerPersistedState(
            schemaVersion: 1,
            activeScenarioId: activeScenarioId,
            scenarios: scenarios,
            customOfferings: customOfferings
        )
        _ = SemesterPlannerStore.save(state)
    }

    private func mutateActiveScenario(_ transform: (inout PlannerScenario) -> Void) {
        if let idx = scenarios.firstIndex(where: { $0.id == activeScenarioId }) {
            transform(&scenarios[idx])
        } else if !scenarios.isEmpty {
            transform(&scenarios[0])
            activeScenarioId = scenarios[0].id
        } else {
            var created = PlannerScenario(
                id: "plan-principal",
                name: "Plano \(catalogData.semester) · Principal"
            )
            transform(&created)
            scenarios = [created]
            activeScenarioId = created.id
        }
        persistPlannerState()
    }

    // MARK: - Mutações do Plano

    private func toggleTurmaInPlan(code: String, turmaId: String) {
        let upper = code.uppercased()
        var feedback = ""
        mutateActiveScenario { plan in
            if let idx = plan.items.firstIndex(where: { $0.code.uppercased() == upper }) {
                if plan.items[idx].turmaId == turmaId {
                    plan.items.remove(at: idx)
                    feedback = "\(upper) removida do plano"
                } else {
                    plan.items[idx].turmaId = turmaId
                    plan.items[idx].status = .planned
                    feedback = "\(upper) alterada para turma \(turmaId)"
                }
            } else {
                plan.items.append(PlannerItem(code: upper, turmaId: turmaId, status: .planned))
                feedback = "\(upper)-\(turmaId) incluída no plano"
            }
        }
        showToast(feedback)
    }

    private func toggleItemStatus(code: String) {
        let upper = code.uppercased()
        mutateActiveScenario { plan in
            if let idx = plan.items.firstIndex(where: { $0.code.uppercased() == upper }) {
                plan.items[idx].status = (plan.items[idx].status == .enrolled) ? .planned : .enrolled
            }
        }
        showToast("Situação de \(upper) atualizada")
    }

    private func removeCourseFromPlan(code: String) {
        let upper = code.uppercased()
        mutateActiveScenario { plan in
            plan.items.removeAll { $0.code.uppercased() == upper }
        }
        showToast("\(upper) removida do plano")
    }

    private func toggleBlockedSlot(day: PlannerDay, time: String) {
        let key = SemesterPlannerEngine.slotKey(day: day, time: time)
        var wasBlocked = false
        mutateActiveScenario { plan in
            if let idx = plan.blockedSlots.firstIndex(of: key) {
                plan.blockedSlots.remove(at: idx)
                wasBlocked = true
            } else {
                plan.blockedSlots.append(key)
                wasBlocked = false
            }
        }
        showToast(wasBlocked ? "Horário \(day.shortLabel) \(time) liberado" : "Horário \(day.shortLabel) \(time) bloqueado")
    }

    private func stepCombination(delta: Int, combos: [[PlannerCombinationChoice]]) {
        guard !combos.isEmpty else {
            showToast("Sem combinação livre — revise conflitos ou bloqueios")
            return
        }
        let currentSig = SemesterPlannerEngine.scenarioSignature(activeScenario)
        let curIdx = combos.firstIndex { SemesterPlannerEngine.combinationSignature($0) == currentSig }
        let nextIdx: Int
        if let curIdx {
            nextIdx = (curIdx + delta + combos.count) % combos.count
        } else {
            nextIdx = 0
        }
        let chosen = combos[nextIdx]
        mutateActiveScenario { plan in
            for choice in chosen {
                if let idx = plan.items.firstIndex(where: { $0.code.uppercased() == choice.code.uppercased() }) {
                    plan.items[idx].turmaId = choice.turmaId
                }
            }
        }
        #if canImport(UIKit)
        UISelectionFeedbackGenerator().selectionChanged()
        #endif
        showToast("Combinação \(nextIdx + 1) de \(combos.count) aplicada")
    }

    private func createNewScenario() {
        let nextNum = scenarios.count + 1
        let sem = catalogData.semester.isEmpty ? "2026/2" : catalogData.semester
        let created = PlannerScenario(
            id: "plan-\(UUID().uuidString.prefix(8).lowercased())",
            name: "Plano \(sem) · Opção \(nextNum)",
            maxHours: effectiveWeeklyLimit,
            items: activeScenario.items.filter { $0.status == .enrolled },
            blockedSlots: activeScenario.blockedSlots
        )
        scenarios.append(created)
        activeScenarioId = created.id
        highlightLegend = nil
        persistPlannerState()
        showToast("Novo cenário criado")
    }

    private func clearActiveScenario() {
        mutateActiveScenario { plan in
            plan.items = []
            plan.blockedSlots = []
        }
        highlightLegend = nil
        showToast("Plano limpo")
    }

    private func deleteActiveScenario() {
        guard scenarios.count > 1 else { return }
        scenarios.removeAll { $0.id == activeScenarioId }
        activeScenarioId = scenarios.first?.id ?? "plan-principal"
        highlightLegend = nil
        persistPlannerState()
        showToast("Cenário excluído")
    }

    private func handleCustomOfferingsImport(_ imported: [UfopOfferingCourse]) {
        for course in imported {
            if let idx = customOfferings.firstIndex(where: { $0.code.uppercased() == course.code.uppercased() }) {
                customOfferings[idx] = course
            } else {
                customOfferings.insert(course, at: 0)
            }
        }
        persistPlannerState()
        compactTab = .catalog
        catalogFilter = .all
        showOnlyMatrixPending = false
        departmentFilter = "ALL"
        expandedCourseCode = imported.first?.code
        showToast("\(imported.count) \(imported.count == 1 ? "disciplina importada" : "disciplinas importadas")")
    }

    // MARK: - Aplicar Inclusões nas Minhas Matérias (Aba Estudos)

    private func requestApplyPlannedToStudies() {
        let preview = SemesterPlannerEngine.previewPlannedItemsToApply(
            scenario: activeScenario,
            offeringsByCode: offeringsByCode,
            store: store
        )
        guard !preview.isEmpty else {
            showToast("Nenhuma inclusão planejada para aplicar")
            return
        }
        pendingApplyPreview = preview
        showApplyConfirmation = true
    }

    private func buildApplyConfirmationMessage() -> String {
        let toAdd = pendingApplyPreview.filter { !$0.alreadyEnrolledInStore }
        let duplicates = pendingApplyPreview.filter { $0.alreadyEnrolledInStore }
        var lines: [String] = []

        if !toAdd.isEmpty {
            lines.append("Serão adicionadas na aba Estudos:")
            for item in toAdd {
                lines.append("• \(item.code) (T\(item.turmaLabel)) — \(item.name) [\(item.slotsSummary)]")
            }
        } else {
            lines.append("Todas as turmas planejadas já estão cadastradas nas suas matérias.")
        }

        if !duplicates.isEmpty {
            let dupCodes = duplicates.map(\.code).joined(separator: ", ")
            lines.append("Já cadastradas (não serão duplicadas): \(dupCodes).")
        }

        return lines.joined(separator: "\n")
    }

    private func confirmApplyPlannedToStudies() {
        let result = SemesterPlannerEngine.applyPlannedItemsToStore(
            scenario: activeScenario,
            offeringsByCode: offeringsByCode,
            store: store
        )
        if result.addedCount > 0 {
            let addedSet = Set(result.addedCodes.map { $0.uppercased() })
            mutateActiveScenario { plan in
                for idx in plan.items.indices where addedSet.contains(plan.items[idx].code.uppercased()) {
                    plan.items[idx].status = .enrolled
                }
            }
            let suffix = result.skippedDuplicatesCount > 0
                ? " (\(result.skippedDuplicatesCount) já cadastrada(s))"
                : ""
            showToast("\(result.addedCount) \(result.addedCount == 1 ? "matéria cadastrada" : "matérias cadastradas") em Estudos\(suffix)")
        } else if result.skippedDuplicatesCount > 0 {
            showToast("As turmas selecionadas já estavam em suas matérias")
        } else {
            showToast("Nenhuma turma foi adicionada")
        }
    }

    // MARK: - Atualização Online de Ofertas (Camada 1 + Camada 2 Ao Vivo)

    private func openUpdateOfferingsSheet() {
        refreshStatusMessage = nil
        refreshErrorMessage = nil
        activeSheet = .updateOfferings
    }

    private func performConsolidatedRefresh() {
        guard !isRefreshingConsolidated && !isRefreshingDepartment else { return }
        isRefreshingConsolidated = true
        refreshStatusMessage = nil
        refreshErrorMessage = nil

        Task {
            let outcome = await UfopOfferingsCatalog.refreshConsolidatedFromRemote()
            await MainActor.run {
                isRefreshingConsolidated = false
                switch outcome {
                case .updated(let updatedCatalog, let message):
                    catalogData = updatedCatalog
                    isCatalogFromCache = true
                    refreshStatusMessage = message
                    showToast("Catálogo atualizado")
                case .alreadyUpToDate(let current, let message):
                    catalogData = current
                    isCatalogFromCache = true
                    refreshStatusMessage = message
                case .failed(let message):
                    refreshErrorMessage = message
                }
            }
        }
    }

    private func performLiveDepartmentRefresh(_ departmentCode: String) {
        guard !isRefreshingConsolidated && !isRefreshingDepartment else { return }
        isRefreshingDepartment = true
        refreshStatusMessage = nil
        refreshErrorMessage = nil
        let snapshot = catalogData

        Task {
            let outcome = await UfopOfferingsCatalog.refreshDepartmentLive(
                departmentCode: departmentCode,
                currentCatalog: snapshot
            )
            await MainActor.run {
                isRefreshingDepartment = false
                switch outcome {
                case .updated(let mergedCatalog, let message):
                    catalogData = mergedCatalog
                    isCatalogFromCache = true
                    refreshStatusMessage = message
                    showToast("\(departmentCode) atualizado ao vivo")
                case .alreadyUpToDate(let current, let message):
                    catalogData = current
                    isCatalogFromCache = true
                    refreshStatusMessage = message
                case .failed(let message):
                    refreshErrorMessage = message
                }
            }
        }
    }

    // MARK: - Toast + VoiceOver

    private func showToast(_ message: String) {
        toastTask?.cancel()
        withAnimation(reduceMotion ? nil : .snappy(duration: 0.2)) {
            toastMessage = message
        }
        #if canImport(UIKit)
        UIAccessibility.post(notification: .announcement, argument: message)
        #endif
        toastTask = Task {
            try? await Task.sleep(nanoseconds: 2_400_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run {
                withAnimation(reduceMotion ? nil : .easeOut(duration: 0.2)) {
                    toastMessage = nil
                }
            }
        }
    }
}
