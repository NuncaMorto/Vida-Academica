import SwiftUI

public struct DynamicCurriculumGridView: View {
    @Bindable public var store: CampusStore
    public let isFullScreenModal: Bool

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.verticalSizeClass) private var verticalSizeClass

    @State private var selectedMatrixId: String = DynamicCurriculumCatalog.defaultMatrix.id
    @State private var didAutoResolveMatrix: Bool = false
    @State private var autoResolution: DynamicMatrixResolution?
    @State private var feedbackBanner: DynamicGridFeedbackBanner?
    @State private var showClearConfirmation: Bool = false
    @State private var showMatrixPicker: Bool = false
    @State private var pendingPeriodCompletion: DynamicGridPeriodCompletionResult?
    @State private var isHeaderCollapsed: Bool = false
    @State private var selectedCourseForExceptions: DynamicCourseNode?
    @State private var pendingCourseForExceptions: DynamicCourseNode?
    @State private var showRulesSheet: Bool = false

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var cardWidth: CGFloat { isRegular ? 156 : 138 }
    private var cardHeight: CGFloat { isRegular ? 132 : 124 }
    private var gridSpacing: CGFloat { isRegular ? 12 : 8 }

    public init(store: CampusStore, isFullScreenModal: Bool = false) {
        self.store = store
        self.isFullScreenModal = isFullScreenModal
    }

    private var resolvedAccent: CampusAccentColor { appearance?.accentColor ?? .green }
    private var primaryAccent: Color { resolvedAccent.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { resolvedAccent.onPrimary(for: colorScheme) }
    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var reduceMotion: Bool { appearance?.accessibility.reduceMotion ?? false }
    private var minTouch: CGFloat { appearance?.accessibility.minTouchHeight ?? 48 }
    private var isVerticalOrientation: Bool { store.dynamicGridOrientation == "vertical" }

    private var activeMatrix: DynamicCurriculumMatrix {
        DynamicCurriculumCatalog.find(byId: selectedMatrixId) ?? DynamicCurriculumCatalog.defaultMatrix
    }

    public var body: some View {
        let matrix = activeMatrix
        let overrides = store.dynamicGridCourseOverrides(for: matrix.id)
        let ruleSettings = store.dynamicGridRuleSettings
        let completedSet = store.dynamicGridCompletedSet(for: matrix.id)
        let summary = DynamicGridEngine.summarize(
            matrix: matrix,
            completedCodes: completedSet,
            overrides: overrides,
            ruleSettings: ruleSettings
        )
        let evaluations = DynamicGridEngine.evaluateAll(
            matrix: matrix,
            completedCodes: completedSet,
            overrides: overrides,
            ruleSettings: ruleSettings
        )
        let windowInfo = DynamicGridEngine.consecutiveWindowInfo(
            matrix: matrix,
            completedCodes: completedSet,
            overrides: overrides,
            ruleSettings: ruleSettings
        )
        let defaultWeeklyLimit = DynamicGridEngine.ufopDefaultWeeklyHoursLimit(
            courseCode: matrix.courseCode,
            courseName: matrix.courseName
        )
        let effectiveWeeklyLimit = ruleSettings.effectiveWeeklyLimit(
            forCourseCode: matrix.courseCode,
            defaultLimit: defaultWeeklyLimit
        )
        let extraWeeklyHours = max(0, effectiveWeeklyLimit - defaultWeeklyLimit)
        let courseRequestsCount = overrides.values.filter { $0.hasProtocolRequest || $0.isRoleCustomized }.count
        let totalRequestsCount = courseRequestsCount + (extraWeeklyHours > 0 ? 1 : 0)
        let palette = DynamicGridSemanticPalette.resolve(for: colorScheme)

        VStack(alignment: .leading, spacing: verticalSizeClass == .compact ? 6 : 10) {
            DynamicGridHeaderCard(
                matrix: matrix,
                summary: summary,
                autoResolution: autoResolution,
                windowInfo: windowInfo,
                effectiveWeeklyLimit: effectiveWeeklyLimit,
                extraWeeklyHours: extraWeeklyHours,
                requestsCount: totalRequestsCount,
                isCollapsed: isHeaderCollapsed,
                isVerticalOrientation: isVerticalOrientation,
                primaryAccent: primaryAccent,
                palette: palette,
                highContrast: hc,
                reduceMotion: reduceMotion,
                minTouch: minTouch,
                onOpenMatrixPicker: { showMatrixPicker = true },
                onOpenRulesSheet: {
                    pendingCourseForExceptions = nil
                    showRulesSheet = true
                },
                onToggleCollapsed: {
                    applyGridChange {
                        isHeaderCollapsed.toggle()
                    }
                },
                onSelectOrientation: { key in
                    applyGridChange {
                        store.dynamicGridOrientation = key
                    }
                },
                onRequestClear: { showClearConfirmation = true }
            )
            .padding(.horizontal, CampusSpacing.lg)
            .campusReadableWidth(isRegular ? 1040 : .infinity)

            CampusBannerHost(
                items: bannerItems(for: feedbackBanner),
                onDismiss: { _ in
                    applyGridChange {
                        self.feedbackBanner = nil
                    }
                }
            )
            .padding(.horizontal, CampusSpacing.lg)
            .campusReadableWidth(isRegular ? 1040 : .infinity)

            ScrollView([.horizontal, .vertical], showsIndicators: true) {
                DynamicGridContentView(
                    matrix: matrix,
                    completedSet: completedSet,
                    evaluations: evaluations,
                    overrides: overrides,
                    windowInfo: windowInfo,
                    isVerticalOrientation: isVerticalOrientation,
                    isRegular: isRegular,
                    cardWidth: cardWidth,
                    cardHeight: cardHeight,
                    gridSpacing: gridSpacing,
                    primaryAccent: primaryAccent,
                    palette: palette,
                    highContrast: hc,
                    minTouch: minTouch,
                    onTapCourse: { course in
                        handleCourseTap(
                            course: course,
                            matrix: matrix,
                            evaluation: evaluations[course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()]
                        )
                    },
                    onLongPressCourse: { course in
                        selectedCourseForExceptions = course
                    },
                    onTapPeriod: { period in
                        handlePeriodTap(period: period, matrix: matrix, completedSet: completedSet)
                    }
                )
                .padding(.horizontal, 20)
                .padding(.top, 2)
                .padding(.bottom, isFullScreenModal ? 24 : 88)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .onAppear {
            if !didAutoResolveMatrix {
                didAutoResolveMatrix = true
                let earliestSemester = store.transcriptEntries
                    .map { $0.semester.trimmingCharacters(in: .whitespacesAndNewlines) }
                    .filter { !$0.isEmpty }
                    .min { lhs, rhs in
                        let l = DynamicCurriculumCatalog.parseSemesterTerm(lhs)
                        let r = DynamicCurriculumCatalog.parseSemesterTerm(rhs)
                        switch (l, r) {
                        case let (.some(a), .some(b)): return (a.year, a.semester) < (b.year, b.semester)
                        case (.some, .none): return true
                        case (.none, .some): return false
                        case (.none, .none): return lhs < rhs
                        }
                    }
                let resolution = DynamicCurriculumCatalog.resolveMatrixForStudent(
                    courseName: store.studentProfile.courseName,
                    registrationNumber: store.studentProfile.registrationNumber,
                    earliestTranscriptSemester: earliestSemester,
                    campusHint: store.studentProfile.campusName
                )
                selectedMatrixId = resolution.matrix.id
                autoResolution = resolution
            }
        }
        .sheet(isPresented: $showMatrixPicker) {
            DynamicMatrixPickerSheet(
                availableMatrices: DynamicCurriculumCatalog.allMatrices,
                selectedMatrixId: activeMatrix.id,
                autoMatchedMatrixId: (autoResolution?.isCourseMatched == true) ? autoResolution?.matrix.id : nil,
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent
            ) { chosen in
                applyGridChange {
                    selectedMatrixId = chosen.id
                    pendingPeriodCompletion = nil
                    feedbackBanner = nil
                }
                showMatrixPicker = false
            }
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .sheet(item: $selectedCourseForExceptions) { course in
            let codeKey = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            let currentOverrides = store.dynamicGridCourseOverrides(for: matrix.id)
            let currentCompleted = store.dynamicGridCompletedSet(for: matrix.id)
            let currentEvals = DynamicGridEngine.evaluateAll(
                matrix: matrix,
                completedCodes: currentCompleted,
                overrides: currentOverrides,
                ruleSettings: store.dynamicGridRuleSettings
            )
            let currentWindow = DynamicGridEngine.consecutiveWindowInfo(
                matrix: matrix,
                completedCodes: currentCompleted,
                overrides: currentOverrides,
                ruleSettings: store.dynamicGridRuleSettings
            )
            DynamicCourseExceptionsSheet(
                course: course,
                matrix: matrix,
                evaluation: currentEvals[codeKey],
                existingOverride: currentOverrides[codeKey],
                windowInfo: currentWindow,
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent,
                onSave: { updatedOverride in
                    applyGridChange {
                        let cascadeRemoved = store.saveDynamicGridCourseOverride(updatedOverride, for: matrix.id)
                        if !cascadeRemoved.isEmpty {
                            let count = cascadeRemoved.count
                            let label = count == 1 ? "1 concluída removida" : "\(count) concluídas removidas"
                            feedbackBanner = DynamicGridFeedbackBanner(
                                kind: .cascade,
                                title: "Exceções atualizadas em \(course.code) · \(label) em cascata",
                                detail: "Desmarcadas por pré-requisito: \(cascadeRemoved.joined(separator: ", "))"
                            )
                        } else if updatedOverride.isEmpty {
                            feedbackBanner = nil
                        } else {
                            feedbackBanner = DynamicGridFeedbackBanner(
                                kind: .info,
                                title: "Exceções atualizadas em \(course.code)",
                                detail: "As regras e o checklist de ajuste foram salvos."
                            )
                        }
                    }
                    selectedCourseForExceptions = nil
                },
                onClear: {
                    applyGridChange {
                        let cascadeRemoved = store.saveDynamicGridCourseOverride(
                            DynamicCourseOverride(code: course.code),
                            for: matrix.id
                        )
                        if !cascadeRemoved.isEmpty {
                            let count = cascadeRemoved.count
                            let label = count == 1 ? "1 concluída removida" : "\(count) concluídas removidas"
                            feedbackBanner = DynamicGridFeedbackBanner(
                                kind: .cascade,
                                title: "Exceções removidas de \(course.code) · \(label) em cascata",
                                detail: "Desmarcadas por pré-requisito: \(cascadeRemoved.joined(separator: ", "))"
                            )
                        } else {
                            feedbackBanner = DynamicGridFeedbackBanner(
                                kind: .info,
                                title: "Exceções removidas de \(course.code)",
                                detail: nil
                            )
                        }
                    }
                    selectedCourseForExceptions = nil
                }
            )
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .sheet(isPresented: $showRulesSheet, onDismiss: {
            guard let pending = pendingCourseForExceptions else { return }
            pendingCourseForExceptions = nil
            selectedCourseForExceptions = pending
        }) {
            let currentOverrides = store.dynamicGridCourseOverrides(for: matrix.id)
            let currentCompleted = store.dynamicGridCompletedSet(for: matrix.id)
            DynamicSemesterRulesSheet(
                matrix: matrix,
                completedCodes: currentCompleted,
                overrides: currentOverrides,
                settings: store.dynamicGridRuleSettings,
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent,
                onSaveSettings: { updated in
                    applyGridChange {
                        store.updateDynamicGridRuleSettings(updated)
                        let codeLabel = matrix.courseCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                        feedbackBanner = DynamicGridFeedbackBanner(
                            kind: .info,
                            title: "Regras de ajuste atualizadas",
                            detail: codeLabel.isEmpty
                                ? "Limite semanal sincronizado com o Planejador."
                                : "Limite semanal de \(codeLabel) sincronizado com o Planejador."
                        )
                    }
                },
                onOpenCourseExceptions: { course in
                    pendingCourseForExceptions = course
                    showRulesSheet = false
                }
            )
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .confirmationDialog(
            "Limpar progresso da grade?",
            isPresented: $showClearConfirmation,
            titleVisibility: .visible
        ) {
            Button("Zerar todas as disciplinas", role: .destructive) {
                applyGridChange {
                    store.clearDynamicGrid(matrixId: matrix.id)
                    pendingPeriodCompletion = nil
                    feedbackBanner = nil
                }
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Todas as disciplinas marcadas em \(matrix.courseName) serão desmarcadas.")
        }
        .alert(
            pendingPeriodCompletion.map { "Concluir o \($0.period)º Período?" } ?? "",
            isPresented: Binding(
                get: { pendingPeriodCompletion != nil },
                set: { isPresented in
                    if !isPresented {
                        pendingPeriodCompletion = nil
                    }
                }
            )
        ) {
            if let preview = pendingPeriodCompletion {
                Button("Concluir") {
                    confirmCompletePeriod(preview: preview, matrix: matrix)
                }
            }
            Button("Cancelar", role: .cancel) {
                pendingPeriodCompletion = nil
            }
        } message: {
            if let preview = pendingPeriodCompletion {
                Text(periodCompletionConfirmationMessage(for: preview))
            }
        }
    }

    // MARK: - Actions

    private func handlePeriodTap(
        period: Int,
        matrix: DynamicCurriculumMatrix,
        completedSet: Set<String>
    ) {
        let preview = DynamicGridEngine.completePeriod(
            matrix: matrix,
            period: period,
            currentCompleted: completedSet,
            overrides: store.dynamicGridCourseOverrides(for: matrix.id),
            ruleSettings: store.dynamicGridRuleSettings
        )
        if !preview.newlyCompletedCodes.isEmpty {
            pendingPeriodCompletion = preview
        } else if !preview.blockedCodes.isEmpty {
            let blockedCount = preview.blockedCodes.count
            let blockedLabel = blockedCount == 1 ? "disciplina bloqueada" : "disciplinas bloqueadas"
            applyGridChange {
                pendingPeriodCompletion = nil
                feedbackBanner = DynamicGridFeedbackBanner(
                    kind: .blocked,
                    title: "\(period)º Período sem disciplinas disponíveis",
                    detail: "\(blockedCount) \(blockedLabel) por pré-requisitos ou carga horária mínima."
                )
            }
        } else if preview.alreadyCompletedCodes.isEmpty {
            applyGridChange {
                pendingPeriodCompletion = nil
                feedbackBanner = DynamicGridFeedbackBanner(
                    kind: .info,
                    title: "Nenhuma disciplina cadastrada no \(period)º Período.",
                    detail: nil
                )
            }
        } else {
            applyGridChange {
                pendingPeriodCompletion = nil
                feedbackBanner = DynamicGridFeedbackBanner(
                    kind: .info,
                    title: "Todas as disciplinas do \(period)º Período já estão concluídas.",
                    detail: nil
                )
            }
        }
    }

    private func confirmCompletePeriod(
        preview: DynamicGridPeriodCompletionResult,
        matrix: DynamicCurriculumMatrix
    ) {
        applyGridChange {
            let applied = store.completeDynamicGridPeriod(
                matrixId: matrix.id,
                period: preview.period
            )
            pendingPeriodCompletion = nil
            let newlyCount = applied.newlyCompletedCodes.count
            let newlyLabel = newlyCount == 1 ? "disciplina concluída" : "disciplinas concluídas"
            let blockedCount = applied.blockedCodes.count
            if blockedCount > 0 {
                let blockedLabel = blockedCount == 1 ? "permanece bloqueada" : "permanecem bloqueadas"
                feedbackBanner = DynamicGridFeedbackBanner(
                    kind: .info,
                    title: "\(applied.period)º Período: \(newlyCount) \(newlyLabel)",
                    detail: "\(blockedCount) \(blockedLabel) por pré-requisitos ou carga horária mínima."
                )
            } else if newlyCount > 0 {
                feedbackBanner = DynamicGridFeedbackBanner(
                    kind: .info,
                    title: "\(applied.period)º Período concluído (\(newlyCount) \(newlyLabel)).",
                    detail: nil
                )
            }
        }
    }

    private func periodCompletionConfirmationMessage(
        for preview: DynamicGridPeriodCompletionResult
    ) -> String {
        let newlyCount = preview.newlyCompletedCodes.count
        let newlyLine = newlyCount == 1
            ? "1 disciplina disponível será marcada como concluída."
            : "\(newlyCount) disciplinas disponíveis serão marcadas como concluídas."
        if preview.blockedCodes.isEmpty {
            return newlyLine
        }
        let blockedCount = preview.blockedCodes.count
        let blockedLine = blockedCount == 1
            ? "1 disciplina permanecerá bloqueada por pré-requisitos ou carga horária mínima."
            : "\(blockedCount) disciplinas permanecerão bloqueadas por pré-requisitos ou carga horária mínima."
        return "\(newlyLine) \(blockedLine)"
    }

    private func handleCourseTap(
        course: DynamicCourseNode,
        matrix: DynamicCurriculumMatrix,
        evaluation: DynamicCourseEvaluation?
    ) {
        if evaluation?.status == .locked {
            selectedCourseForExceptions = course
            return
        }
        applyGridChange {
            let result = store.toggleDynamicGridCourse(matrixId: matrix.id, courseCode: course.code)
            switch result.action {
            case .blockedByPrerequisites:
                var parts: [String] = []
                if !result.missingPrerequisites.isEmpty {
                    parts.append(result.missingPrerequisites.joined(separator: ", "))
                }
                if result.missingHours > 0 {
                    parts.append("+\(result.missingHours)h")
                }
                let missingList = parts.joined(separator: " · ")
                let missingNames = result.missingPrerequisites.compactMap { code in
                    matrix.course(forCode: code).map { "\($0.code): \($0.name)" }
                }
                feedbackBanner = DynamicGridFeedbackBanner(
                    kind: .blocked,
                    title: "Bloqueada · Conclua primeiro: \(missingList)",
                    detail: missingNames.isEmpty ? nil : missingNames.joined(separator: " • ")
                )
            case .unmarkedWithCascade:
                if !result.cascadeRemovedCodes.isEmpty {
                    let depCount = result.cascadeRemovedCodes.count
                    let depLabel = depCount == 1 ? "1 dependente removida" : "\(depCount) dependentes removidas"
                    feedbackBanner = DynamicGridFeedbackBanner(
                        kind: .cascade,
                        title: "\(result.affectedCode) desmarcada · \(depLabel) em cascata",
                        detail: "Também desmarcadas: \(result.cascadeRemovedCodes.joined(separator: ", "))"
                    )
                } else {
                    feedbackBanner = nil
                }
            case .markedCompleted, .noChange:
                feedbackBanner = nil
            }
        }
    }

    private func bannerItems(for banner: DynamicGridFeedbackBanner?) -> [CampusBannerItem] {
        guard let banner else { return [] }
        let priority: CampusBannerPriority
        let iconName: String
        switch banner.kind {
        case .blocked:
            priority = .error
            iconName = "lock.fill"
        case .cascade:
            priority = .warning
            iconName = "arrow.uturn.backward.circle.fill"
        case .info:
            priority = .info
            iconName = "checkmark.circle.fill"
        }
        return [
            CampusBannerItem(
                id: "dynamic-grid-\(banner.title)",
                priority: priority,
                title: banner.title,
                message: banner.detail,
                systemImage: iconName,
                dismissible: true
            )
        ]
    }

    private func applyGridChange(_ updates: () -> Void) {
        if reduceMotion {
            updates()
        } else {
            withAnimation(.spring(response: 0.25, dampingFraction: 0.86)) {
                updates()
            }
        }
    }
}

#Preview("DynamicCurriculumGridView - Light") {
    ZStack {
        LiquidGlassBackdrop(accent: .red, highContrast: false)
        DynamicCurriculumGridView(store: CampusStore())
    }
    .environment(CampusAppearanceController())
    .preferredColorScheme(.light)
}

#Preview("DynamicCurriculumGridView - Dark") {
    ZStack {
        LiquidGlassBackdrop(accent: .red, highContrast: false)
        DynamicCurriculumGridView(store: CampusStore())
    }
    .environment(CampusAppearanceController())
    .preferredColorScheme(.dark)
}
