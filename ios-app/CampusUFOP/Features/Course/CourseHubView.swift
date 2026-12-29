import SwiftUI
import UniformTypeIdentifiers

// MARK: - Pilar 4: Curso (Progresso & CRE, Planejador, Grade Dinâmica, Matriz, Documentos PDF & Calendário)

public enum CourseHubRoute: Hashable, Sendable {
    case calendar
    case documentsPdf
}

public struct CourseHubCacheKey: Equatable, Sendable {
    public let courseName: String
    public let registrationNumber: String
    public let campusName: String
    public let transcriptEntries: [TranscriptCourseEntry]
    public let dynamicGridCompletedByMatrix: [String: [String]]

    public init(
        courseName: String,
        registrationNumber: String,
        campusName: String,
        transcriptEntries: [TranscriptCourseEntry],
        dynamicGridCompletedByMatrix: [String: [String]]
    ) {
        self.courseName = courseName
        self.registrationNumber = registrationNumber
        self.campusName = campusName
        self.transcriptEntries = transcriptEntries
        self.dynamicGridCompletedByMatrix = dynamicGridCompletedByMatrix
    }
}

public struct CourseHubPrewarmedSnapshot: Sendable {
    public let key: CourseHubCacheKey
    public let creReport: AcademicCreReport
    public let resolution: DynamicMatrixResolution
    public let gridSummary: DynamicGridSummary

    public init(
        key: CourseHubCacheKey,
        creReport: AcademicCreReport,
        resolution: DynamicMatrixResolution,
        gridSummary: DynamicGridSummary
    ) {
        self.key = key
        self.creReport = creReport
        self.resolution = resolution
        self.gridSummary = gridSummary
    }
}

public struct CourseHubView: View {
    @Environment(CampusStore.self) private var store
    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private var externalNavigationPath: Binding<[CourseHubRoute]>?
    private var externalScrollAnchor: Binding<String?>?
    private var prewarmedSnapshot: CourseHubPrewarmedSnapshot?
    private var onUpdatePrewarmedSnapshot: ((CourseHubPrewarmedSnapshot) -> Void)?

    @State private var fallbackNavigationPath: [CourseHubRoute] = []
    @State private var fallbackScrollAnchor: String? = nil
    @State private var isSemesterPlannerPresented: Bool = false
    @State private var isDynamicGridPresented: Bool = false
    @State private var isMatrixPresented: Bool = false

    @State private var selectedCalendarSemester: String = "2026.2"
    @State private var selectedCalendarCategory: String = "Todos"
    @AppStorage("cre_privacy_hidden") private var isCrePrivacyHidden: Bool = false

    @State private var cachedCreReport: AcademicCreReport = AcademicCreReport(
        overallCre: 0,
        totalRequiredHours: 3610,
        completedHours: 0,
        totalApproved: 0,
        totalFailedByGrade: 0,
        totalFailedByAbsence: 0,
        semesters: []
    )
    @State private var cachedResolution: DynamicMatrixResolution = DynamicMatrixResolution(
        matrix: DynamicCurriculumCatalog.defaultMatrix,
        studentEntryTerm: nil,
        isCourseMatched: false,
        isExactVersionMatch: false,
        note: nil
    )
    @State private var cachedGridSummary: DynamicGridSummary = DynamicGridSummary(
        completedHours: 0,
        totalGridHours: DynamicCurriculumCatalog.defaultMatrix.totalGridHours,
        completionPercent: 0,
        completedCount: 0,
        totalCount: DynamicCurriculumCatalog.defaultMatrix.courses.count
    )

    public init(
        navigationPath: Binding<[CourseHubRoute]>? = nil,
        scrollAnchor: Binding<String?>? = nil,
        prewarmedSnapshot: CourseHubPrewarmedSnapshot? = nil,
        onUpdatePrewarmedSnapshot: ((CourseHubPrewarmedSnapshot) -> Void)? = nil
    ) {
        self.externalNavigationPath = navigationPath
        self.externalScrollAnchor = scrollAnchor
        self.prewarmedSnapshot = prewarmedSnapshot
        self.onUpdatePrewarmedSnapshot = onUpdatePrewarmedSnapshot
        if let prewarmedSnapshot {
            _cachedCreReport = State(initialValue: prewarmedSnapshot.creReport)
            _cachedResolution = State(initialValue: prewarmedSnapshot.resolution)
            _cachedGridSummary = State(initialValue: prewarmedSnapshot.gridSummary)
        }
    }

    private var activeNavigationPath: Binding<[CourseHubRoute]> {
        externalNavigationPath ?? $fallbackNavigationPath
    }

    private var activeScrollAnchor: Binding<String?> {
        externalScrollAnchor ?? $fallbackScrollAnchor
    }

    private var hc: Bool { appearance.accessibility.highContrastMode }
    private var boldBoost: Bool { appearance.accessibility.boldTextBoost }
    private var reduceMotion: Bool { appearance.accessibility.reduceMotion }
    private var minTouch: CGFloat { appearance.accessibility.minTouchHeight }
    private var primaryAccent: Color { appearance.accentColor.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { appearance.accentColor.onPrimary(for: colorScheme) }
    private var isRegular: Bool { horizontalSizeClass == .regular }

    private var cacheKey: CourseHubCacheKey {
        CourseHubCacheKey(
            courseName: store.studentProfile.courseName,
            registrationNumber: store.studentProfile.registrationNumber,
            campusName: store.studentProfile.campusName,
            transcriptEntries: store.transcriptEntries,
            dynamicGridCompletedByMatrix: store.dynamicGridCompletedByMatrix
        )
    }

    private var courseSubtitle: String {
        let course = store.studentProfile.courseName.trimmingCharacters(in: .whitespacesAndNewlines)
        if !course.isEmpty {
            return course
        }
        return "Jornada acadêmica · UFOP"
    }

    public var body: some View {
        NavigationStack(path: activeNavigationPath) {
            ZStack {
                LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                        CampusPageHeader(
                            title: "Curso",
                            subtitle: courseSubtitle
                        )
                        .guidedTourTarget(.courseHeader)
                        .id("course_header")

                        kpiTilesRow
                            .id("course_kpi_tiles")

                        creAndTranscriptCard
                            .id("course_progress_card")

                        canonicalEntriesSection
                            .id("course_canonical_entries")
                    }
                    .scrollTargetLayout()
                    .padding(.horizontal, CampusSpacing.xl)
                    .padding(.top, CampusSpacing.lg)
                    .padding(.bottom, isRegular ? 32 : 108)
                    .campusReadableWidth(isRegular ? 960 : .infinity)
                }
                .scrollPosition(id: activeScrollAnchor)
            }
            .background(
                InteractivePopGestureEnabler()
                    .frame(width: 0, height: 0)
            )
            #if os(iOS)
            .navigationBarHidden(true)
            #endif
            .navigationDestination(for: CourseHubRoute.self) { route in
                switch route {
                case .calendar:
                    CourseCalendarDestinationView(
                        calendarEvents: store.calendarEvents,
                        accentColor: appearance.accentColor,
                        primaryAccent: primaryAccent,
                        onPrimaryAccent: onPrimaryAccent,
                        highContrast: hc,
                        minTouch: minTouch,
                        boldBoost: boldBoost,
                        isRegular: isRegular,
                        selectedSemester: $selectedCalendarSemester,
                        selectedCategory: $selectedCalendarCategory,
                        onBack: {
                            if !activeNavigationPath.wrappedValue.isEmpty {
                                activeNavigationPath.wrappedValue.removeLast()
                            }
                        }
                    )
                    .background(
                        InteractivePopGestureEnabler()
                            .frame(width: 0, height: 0)
                    )
                    #if os(iOS)
                    .navigationBarHidden(true)
                    #endif
                case .documentsPdf:
                    CourseDocumentsDestinationView(
                        store: store,
                        accentColor: appearance.accentColor,
                        primaryAccent: primaryAccent,
                        onPrimaryAccent: onPrimaryAccent,
                        highContrast: hc,
                        minTouch: minTouch,
                        boldBoost: boldBoost,
                        isRegular: isRegular,
                        onMetricsUpdated: { recomputeCachedMetrics(force: true) },
                        onBack: {
                            if !activeNavigationPath.wrappedValue.isEmpty {
                                activeNavigationPath.wrappedValue.removeLast()
                            }
                        }
                    )
                    .background(
                        InteractivePopGestureEnabler()
                            .frame(width: 0, height: 0)
                    )
                    #if os(iOS)
                    .navigationBarHidden(true)
                    #endif
                }
            }
        }
        .task(id: cacheKey) {
            recomputeCachedMetrics(force: false)
        }
        .fullScreenCover(isPresented: $isSemesterPlannerPresented) {
            SemesterPlannerView(store: store) {
                isSemesterPlannerPresented = false
            }
        }
        .fullScreenCover(isPresented: $isDynamicGridPresented) {
            fullScreenDynamicGridView
        }
        .sheet(isPresented: $isMatrixPresented) {
            CurriculumMatrixView(
                store: store,
                allowCourseSelection: true
            ) {
                isMatrixPresented = false
            }
            .presentationCornerRadius(CampusRadius.sheet)
        }
    }

    // MARK: - KPI Tiles (CRE + Integralização)

    private var kpiTilesRow: some View {
        let isCreInProgressOnly = cachedCreReport.overallCre == 0
            && !cachedCreReport.semesters.isEmpty
            && cachedCreReport.semesters.allSatisfy { $0.approvedCount == 0 && $0.failedCount == 0 && $0.inProgressCount > 0 }
        let creValue = isCreInProgressOnly ? "Em curso" : String(format: "%.2f", cachedCreReport.overallCre)
        let integralPercent: Int = {
            if cachedCreReport.completedHours > 0 {
                return min(100, max(0, (cachedCreReport.completedHours * 100) / max(1, cachedCreReport.totalRequiredHours)))
            }
            return cachedGridSummary.completionPercent
        }()
        let integralHours = cachedCreReport.completedHours > 0
            ? "\(cachedCreReport.completedHours)/\(cachedCreReport.totalRequiredHours)h"
            : "\(cachedGridSummary.completedHours)/\(cachedGridSummary.totalGridHours)h"

        let creDisplay = isCrePrivacyHidden ? "••••" : creValue
        let creCaption = isCrePrivacyHidden
            ? "CRE oculto"
            : "\(cachedCreReport.totalApproved) aprovadas"
        let accessibleAccent = CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor)

        return HStack(spacing: CampusSpacing.md) {
            CampusSurfaceCard(tint: primaryAccent) {
                VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                    HStack(spacing: CampusSpacing.xs) {
                        Button {
                            isMatrixPresented = true
                        } label: {
                            HStack(spacing: CampusSpacing.xs + 2) {
                                Text(creDisplay)
                                    .font(CampusTypography.metricCompact(boldBoost: boldBoost))
                                    .foregroundStyle(accessibleAccent)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.8)
                                Spacer(minLength: 0)
                            }
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("CRE Geral: \(isCrePrivacyHidden ? "oculto" : creValue)")
                        .accessibilityHint("Abrir Matriz Curricular e simulador de CRE")

                        Button {
                            isCrePrivacyHidden.toggle()
                        } label: {
                            Image(systemName: isCrePrivacyHidden ? "eye.slash" : "eye")
                                .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .frame(minWidth: 36, minHeight: 36)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel(isCrePrivacyHidden ? "Exibir CRE Geral" : "Ocultar CRE Geral")
                    }

                    Button {
                        isMatrixPresented = true
                    } label: {
                        VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                            HStack(spacing: CampusSpacing.xs) {
                                Text("CRE Geral")
                                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                    .lineLimit(2)
                                Spacer(minLength: CampusSpacing.xs)
                                Image(systemName: "chevron.right")
                                    .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                    .accessibilityHidden(true)
                            }
                            Text(creCaption)
                                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .lineLimit(2)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("CRE Geral, \(creCaption)")
                    .accessibilityHint("Abrir Matriz Curricular e simulador de CRE")
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            }

            CampusMetricTile(
                value: "\(integralPercent)%",
                label: "Integralização",
                caption: integralHours,
                accent: CampusSemanticColors.info(for: colorScheme),
                systemImage: "graduationcap.fill",
                onClick: { isDynamicGridPresented = true }
            )
        }
    }

    // MARK: - Resumo Enxuto de Progresso (Primeira Dobra Limpa)

    private var creAndTranscriptCard: some View {
        let isAllInProgressWithoutGrades = cachedCreReport.overallCre == 0
            && !cachedCreReport.semesters.isEmpty
            && cachedCreReport.semesters.allSatisfy { $0.approvedCount == 0 && $0.failedCount == 0 && $0.inProgressCount > 0 }
        let completedHrs = cachedCreReport.completedHours > 0 ? cachedCreReport.completedHours : cachedGridSummary.completedHours
        let requiredHrs = cachedCreReport.completedHours > 0 ? max(1, cachedCreReport.totalRequiredHours) : max(1, cachedGridSummary.totalGridHours)
        let progressFraction = min(1.0, max(0.0, Double(completedHrs) / Double(requiredHrs)))

        return CampusSurfaceCard(tint: primaryAccent) {
            VStack(alignment: .leading, spacing: CampusSpacing.sm + 2) {
                HStack(alignment: .firstTextBaseline) {
                    Text("Progresso do Curso")
                        .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                        .accessibilityAddTraits(.isHeader)

                    Spacer(minLength: CampusSpacing.xs)

                    Text("\(Int((progressFraction * 100.0).rounded()))%")
                        .font(CampusTheme.tabularFont(size: 13, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor))
                }

                GeometryReader { proxy in
                    ZStack(alignment: .leading) {
                        Capsule(style: .continuous)
                            .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                        Capsule(style: .continuous)
                            .fill(primaryAccent)
                            .frame(width: max(completedHrs > 0 ? 8 : 0, proxy.size.width * progressFraction))
                            .animation(CampusMotion.spatialGentle(appearance.accessibility.reduceMotion), value: progressFraction)
                    }
                }
                .frame(height: 7)
                .accessibilityHidden(true)

                Text("Integralizado: \(completedHrs)h / \(requiredHrs)h · Aprovadas: \(cachedCreReport.totalApproved)")
                    .font(CampusTheme.tabularFont(size: 12, weight: .medium, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .fixedSize(horizontal: false, vertical: true)

                if isAllInProgressWithoutGrades {
                    Text("Semestre atual sem notas lançadas. Use a Matriz Curricular para simular seu CRE.")
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                }
            }
        }
    }

    // MARK: - Canonical Academic Entries (Planejador, Grade Dinâmica, Matriz Curricular, Documentos PDF & Calendário)

    private var canonicalEntriesSection: some View {
        let matrix = cachedResolution.matrix
        let trimmedCourse = store.studentProfile.courseName.trimmingCharacters(in: .whitespacesAndNewlines)
        let dynamicGridSubtitle: String = {
            if cachedResolution.isCourseMatched {
                return "\(matrix.courseName) · \(matrix.curriculumLabel) · \(cachedGridSummary.completedHours)/\(cachedGridSummary.totalGridHours)h (\(cachedGridSummary.completionPercent)%)"
            }
            if !trimmedCourse.isEmpty {
                return "Detalhamento pendente para \(trimmedCourse) · Toque para explorar"
            }
            return "\(matrix.courseName) · \(cachedGridSummary.completedHours)/\(cachedGridSummary.totalGridHours)h (\(cachedGridSummary.completionPercent)%)"
        }()

        return CampusGroupedList(spacing: CampusSpacing.md) {
            courseActionRow(
                icon: "calendar.badge.plus",
                title: "Planejador de Semestre",
                subtitle: "Monte sua grade 2026/2, resolva conflitos e aplique nas matérias"
            ) {
                isSemesterPlannerPresented = true
            }

            Divider()
                .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))

            courseActionRow(
                icon: "square.grid.3x3.topleft.filled",
                title: "Grade Dinâmica",
                subtitle: dynamicGridSubtitle,
                progressFraction: cachedGridSummary.progressFraction,
                hasProgress: cachedGridSummary.completedHours > 0
            ) {
                isDynamicGridPresented = true
            }

            Divider()
                .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))

            courseActionRow(
                icon: "books.vertical.fill",
                title: "Matriz Curricular",
                subtitle: "\(UfopCurriculumCatalog.allCourses.count) cursos da UFOP · Simulador de CRE"
            ) {
                isMatrixPresented = true
            }

            Divider()
                .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))

            courseActionRow(
                icon: "doc.badge.plus",
                title: "Importar Documentos (PDF)",
                subtitle: "Histórico Escolar e Atestado de Matrícula · leitura local em memória"
            ) {
                activeNavigationPath.wrappedValue.append(.documentsPdf)
            }

            Divider()
                .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))

            courseActionRow(
                icon: "calendar",
                title: "Calendário Acadêmico",
                subtitle: "Eventos oficiais 2026.2, 2027.1 e 2027.2"
            ) {
                activeNavigationPath.wrappedValue.append(.calendar)
            }
        }
    }

    private func courseActionRow(
        icon: String,
        title: String,
        subtitle: String,
        progressFraction: Double? = nil,
        hasProgress: Bool = false,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                HStack(spacing: CampusSpacing.md) {
                    Image(systemName: icon)
                        .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor))
                        .frame(width: 28, alignment: .center)
                        .accessibilityHidden(true)

                    VStack(alignment: .leading, spacing: 2) {
                        Text(title)
                            .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                        Text(subtitle)
                            .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                    }

                    Spacer(minLength: CampusSpacing.xs)

                    Image(systemName: "chevron.right")
                        .font(CampusTheme.iconFont(size: 12, weight: .bold))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                        .accessibilityHidden(true)
                }

                if let progressFraction {
                    GeometryReader { proxy in
                        ZStack(alignment: .leading) {
                            Capsule(style: .continuous)
                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc))
                            Capsule(style: .continuous)
                                .fill(primaryAccent)
                                .frame(width: max(hasProgress ? 8 : 0, proxy.size.width * progressFraction))
                        }
                    }
                    .frame(height: 6)
                    .accessibilityHidden(true)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .minimumTouchTarget(minTouch)
        .campusHoverLift()
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(title), \(subtitle)")
    }

    // MARK: - Full-Screen Grade Dinâmica

    private var fullScreenDynamicGridView: some View {
        ZStack {
            LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

            VStack(spacing: 0) {
                HStack(spacing: CampusSpacing.md) {
                    CampusPageHeader(
                        title: "Grade Dinâmica",
                        subtitle: cachedResolution.matrix.courseName
                    ) {
                        Button {
                            isDynamicGridPresented = false
                        } label: {
                            Image(systemName: "xmark")
                                .font(CampusTheme.iconFont(size: 15, weight: .bold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                .frame(width: 40, height: 40)
                                .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: hc)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .campusHoverLift()
                        .accessibilityLabel("Fechar grade dinâmica")
                    }
                }
                .padding(.horizontal, CampusSpacing.lg)
                .padding(.top, CampusSpacing.md)
                .padding(.bottom, CampusSpacing.sm)
                .campusReadableWidth(isRegular ? 1040 : .infinity)

                DynamicCurriculumGridView(store: store, isFullScreenModal: true)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            }
        }
    }

    // MARK: - Helpers

    public static func computeMetricsSnapshot(
        key: CourseHubCacheKey,
        creReport: AcademicCreReport,
        completedCodesProvider: (String) -> Set<String>
    ) -> CourseHubPrewarmedSnapshot {
        let earliestSemester = key.transcriptEntries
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
            courseName: key.courseName,
            registrationNumber: key.registrationNumber,
            earliestTranscriptSemester: earliestSemester,
            campusHint: key.campusName
        )
        let completed = completedCodesProvider(resolution.matrix.id)
        let gridSummary = DynamicGridEngine.summarize(
            matrix: resolution.matrix,
            completedCodes: completed,
            alreadySanitized: true
        )
        return CourseHubPrewarmedSnapshot(
            key: key,
            creReport: creReport,
            resolution: resolution,
            gridSummary: gridSummary
        )
    }

    private func recomputeCachedMetrics(force: Bool) {
        let currentKey = cacheKey
        if !force, let prewarmedSnapshot, prewarmedSnapshot.key == currentKey {
            cachedCreReport = prewarmedSnapshot.creReport
            cachedResolution = prewarmedSnapshot.resolution
            cachedGridSummary = prewarmedSnapshot.gridSummary
            return
        }
        let creReport = store.getAcademicCreReport()
        let snapshot = Self.computeMetricsSnapshot(
            key: currentKey,
            creReport: creReport,
            completedCodesProvider: { store.dynamicGridCompletedSet(for: $0) }
        )
        cachedCreReport = snapshot.creReport
        cachedResolution = snapshot.resolution
        cachedGridSummary = snapshot.gridSummary
        onUpdatePrewarmedSnapshot?(snapshot)
    }
}

// MARK: - Importar Documentos (PDF) Destination View

private struct CourseDocumentsDestinationView: View {
    let store: CampusStore
    let accentColor: CampusAccentColor
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    let boldBoost: Bool
    let isRegular: Bool
    let onMetricsUpdated: () -> Void
    let onBack: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @State private var showTranscriptPicker: Bool = false
    @State private var showCertificatePicker: Bool = false
    @State private var statusMessage: String? = nil
    @State private var errorMessage: String? = nil

    private var bannerItems: [CampusBannerItem] {
        var items: [CampusBannerItem] = []
        if let errorMessage, !errorMessage.isEmpty {
            items.append(
                CampusBannerItem(
                    id: "docs-pdf-error",
                    priority: .error,
                    title: "Erro ao importar documento",
                    message: errorMessage,
                    dismissible: true
                )
            )
        }
        if let statusMessage, !statusMessage.isEmpty {
            items.append(
                CampusBannerItem(
                    id: "docs-pdf-success",
                    priority: .info,
                    title: statusMessage,
                    systemImage: "checkmark.seal.fill",
                    dismissible: true
                )
            )
        }
        return items
    }

    var body: some View {
        ZStack {
            LiquidGlassBackdrop(accent: accentColor, highContrast: highContrast)

            VStack(spacing: 0) {
                HStack(spacing: CampusSpacing.md) {
                    Button(action: onBack) {
                        Image(systemName: "arrow.left")
                            .font(CampusTheme.iconFont(size: 16, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                            .frame(width: 40, height: 40)
                            .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: highContrast)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .campusHoverLift()
                    .accessibilityLabel("Voltar para Curso")

                    Text("Importar Documentos (PDF)")
                        .font(CampusTypography.titleLarge(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                        .accessibilityAddTraits(.isHeader)

                    Spacer(minLength: 0)
                }
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.md)
                .padding(.bottom, CampusSpacing.sm)
                .campusReadableWidth(isRegular ? 960 : .infinity)

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                        CampusBannerHost(
                            items: bannerItems,
                            onDismiss: { _ in
                                statusMessage = nil
                                errorMessage = nil
                            }
                        )

                        CampusSurfaceCard(tint: primaryAccent) {
                            VStack(alignment: .leading, spacing: CampusSpacing.sm + 2) {
                                HStack(spacing: CampusSpacing.sm) {
                                    Image(systemName: "doc.text.fill")
                                        .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                                        .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor))
                                        .accessibilityHidden(true)
                                    Text("Histórico Escolar (PDF)")
                                        .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                                        .accessibilityAddTraits(.isHeader)
                                }

                                Text("Atualiza seu CRE geral, carga horária integralizada e disciplinas aprovadas na Grade Dinâmica e no Planejador de Semestre.")
                                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                                LiquidGlassPrimaryButton(
                                    tint: primaryAccent,
                                    foreground: onPrimaryAccent,
                                    minHeight: minTouch
                                ) {
                                    errorMessage = nil
                                    showTranscriptPicker = true
                                } label: {
                                    Label("Importar Histórico Escolar (PDF)", systemImage: "doc.badge.plus")
                                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                }
                                .accessibilityLabel("Selecionar arquivo PDF do Histórico Escolar")
                            }
                        }

                        CampusSurfaceCard(tint: CampusSemanticColors.info(for: colorScheme)) {
                            VStack(alignment: .leading, spacing: CampusSpacing.sm + 2) {
                                HStack(spacing: CampusSpacing.sm) {
                                    Image(systemName: "person.text.rectangle.fill")
                                        .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                                        .foregroundStyle(CampusSemanticColors.info(for: colorScheme))
                                        .accessibilityHidden(true)
                                    Text("Atestado de Matrícula (PDF)")
                                        .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                                        .accessibilityAddTraits(.isHeader)
                                }

                                Text("Importa automaticamente suas disciplinas matriculadas, horários semanais, salas e dados do semestre ativo na aba Estudos.")
                                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                                Button {
                                    errorMessage = nil
                                    showCertificatePicker = true
                                } label: {
                                    Label("Importar Atestado de Matrícula (PDF)", systemImage: "arrow.down.doc.fill")
                                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor))
                                        .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                                        .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: highContrast)
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                                .campusHoverLift()
                                .accessibilityLabel("Selecionar arquivo PDF do Atestado de Matrícula")
                            }
                        }

                        CampusSurfaceCard(useSurface2: true) {
                            HStack(alignment: .top, spacing: CampusSpacing.md) {
                                Image(systemName: "lock.shield.fill")
                                    .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                                    .foregroundStyle(CampusSemanticColors.success(for: colorScheme))
                                    .accessibilityHidden(true)

                                VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                                    Text("Privacidade em memória")
                                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                                    Text("Os documentos PDF são lidos exclusivamente no seu dispositivo em memória, com remoção imediata dos dados temporários. Nenhum arquivo é enviado para servidores externos.")
                                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                        .fixedSize(horizontal: false, vertical: true)
                                }
                            }
                        }
                    }
                    .padding(.horizontal, CampusSpacing.xl)
                    .padding(.top, CampusSpacing.sm)
                    .padding(.bottom, 32)
                    .campusReadableWidth(isRegular ? 960 : .infinity)
                }
            }
        }
        .fileImporter(
            isPresented: $showTranscriptPicker,
            allowedContentTypes: [.pdf],
            allowsMultipleSelection: false
        ) { result in
            handleTranscriptImport(result)
        }
        .fileImporter(
            isPresented: $showCertificatePicker,
            allowedContentTypes: [.pdf],
            allowsMultipleSelection: false
        ) { result in
            handleCertificateImport(result)
        }
    }

    private func handleTranscriptImport(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let err):
            errorMessage = err.localizedDescription
        case .success(let urls):
            guard let url = urls.first else { return }
            do {
                let text = try SecurePdfProcessor.extractTextAndDeleteTemp(from: url)
                let parsed = try UfopPdfParsers.parseTranscript(text: text)
                let report = store.applyTranscriptImport(parsed)
                statusMessage = "Histórico processado! CRE: \(String(format: "%.2f", report.overallCre)) · \(report.totalApproved) aprovadas."
                errorMessage = nil
                onMetricsUpdated()
            } catch {
                errorMessage = error.localizedDescription
            }
        }
    }

    private func handleCertificateImport(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let err):
            errorMessage = err.localizedDescription
        case .success(let urls):
            guard let url = urls.first else { return }
            do {
                let text = try SecurePdfProcessor.extractTextAndDeleteTemp(from: url)
                let parsed = try UfopPdfParsers.parseEnrollmentCertificate(text: text)
                let created = store.applyCertificateImport(parsed, completeOnboarding: store.studentProfile.onboardingCompleted)
                statusMessage = "Atestado importado! \(created.count) \(created.count == 1 ? "disciplina carregada" : "disciplinas carregadas") em \(parsed.semester)."
                errorMessage = nil
                onMetricsUpdated()
            } catch {
                errorMessage = error.localizedDescription
            }
        }
    }
}

// MARK: - Calendário Acadêmico Destination View

private struct CourseCalendarDestinationView: View {
    let calendarEvents: [AcademicCalendarEvent]
    let accentColor: CampusAccentColor
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    let boldBoost: Bool
    let isRegular: Bool
    @Binding var selectedSemester: String
    @Binding var selectedCategory: String
    let onBack: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        ZStack {
            LiquidGlassBackdrop(accent: accentColor, highContrast: highContrast)

            VStack(spacing: 0) {
                HStack(spacing: CampusSpacing.md) {
                    Button(action: onBack) {
                        Image(systemName: "arrow.left")
                            .font(CampusTheme.iconFont(size: 16, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                            .frame(width: 40, height: 40)
                            .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: highContrast)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .campusHoverLift()
                    .accessibilityLabel("Voltar para Curso")

                    Text("Calendário Acadêmico")
                        .font(CampusTypography.titleLarge(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                        .accessibilityAddTraits(.isHeader)

                    Spacer(minLength: 0)
                }
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.md)
                .padding(.bottom, CampusSpacing.sm)
                .campusReadableWidth(isRegular ? 960 : .infinity)

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                        ProfileCalendarSectionView(
                            calendarEvents: calendarEvents,
                            accentColor: accentColor,
                            primaryAccent: primaryAccent,
                            onPrimaryAccent: onPrimaryAccent,
                            highContrast: highContrast,
                            minTouch: minTouch,
                            selectedSemester: $selectedSemester,
                            selectedCategory: $selectedCategory
                        )
                    }
                    .padding(.horizontal, CampusSpacing.xl)
                    .padding(.top, CampusSpacing.sm)
                    .padding(.bottom, 32)
                    .campusReadableWidth(isRegular ? 960 : .infinity)
                }
            }
        }
    }
}

#Preview("CourseHubView") {
    CourseHubView()
        .environment(CampusStore())
        .environment(CampusAppearanceController())
}
