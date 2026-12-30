import SwiftUI
import UniformTypeIdentifiers

// MARK: - Pilar 4: Curso (Progresso & CRE, Planejador, Grade Dinâmica, Matriz, Documentos PDF & Calendário)

public enum CourseHubRoute: Hashable, Sendable {
    case metricsCre
    case calendar
    case documentsPdf
}

private func formatScorePtBr(_ value: Double, decimals: Int = 2) -> String {
    String(format: "%.\(decimals)f", value).replacingOccurrences(of: ".", with: ",")
}

private func normalizeSemesterDot(_ raw: String) -> String {
    let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
    return (trimmed.isEmpty ? "2026.2" : trimmed).replacingOccurrences(of: "/", with: ".")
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

    private var displaySemester: String {
        normalizeSemesterDot(store.studentProfile.activeSemester)
    }

    private var courseSubtitle: String {
        let course = store.studentProfile.courseName.trimmingCharacters(in: .whitespacesAndNewlines)
        if !course.isEmpty {
            return "\(course) · Período \(displaySemester)"
        }
        return "Jornada acadêmica · Período \(displaySemester)"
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

                        creHeroCard
                            .id("course_kpi_tiles")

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
                case .metricsCre:
                    CourseMetricsDestinationView(
                        store: store,
                        creReport: cachedCreReport,
                        displaySemester: displaySemester,
                        accentColor: appearance.accentColor,
                        primaryAccent: primaryAccent,
                        onPrimaryAccent: onPrimaryAccent,
                        highContrast: hc,
                        minTouch: minTouch,
                        boldBoost: boldBoost,
                        reduceMotion: reduceMotion,
                        isRegular: isRegular,
                        isCrePrivacyHidden: $isCrePrivacyHidden,
                        onOpenCurriculumMatrix: { isMatrixPresented = true },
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

    // MARK: - Hero Card Unificado: CRE (PT-BR 5,46) + Integralização (Rodada 3 · Opção A)

    private var creHeroCard: some View {
        let isCreInProgressOnly = cachedCreReport.overallCre == 0
            && !cachedCreReport.semesters.isEmpty
            && cachedCreReport.semesters.allSatisfy { $0.approvedCount == 0 && $0.failedCount == 0 && $0.inProgressCount > 0 }
        let creValue = isCreInProgressOnly ? "Em curso" : formatScorePtBr(cachedCreReport.overallCre, decimals: 2)
        let completedHrs = cachedCreReport.completedHours > 0 ? cachedCreReport.completedHours : cachedGridSummary.completedHours
        let requiredHrs = cachedCreReport.completedHours > 0 ? max(1, cachedCreReport.totalRequiredHours) : max(1, cachedGridSummary.totalGridHours)
        let progressFraction = min(1.0, max(0.0, Double(completedHrs) / Double(requiredHrs)))
        let integralPercent = Int((progressFraction * 100.0).rounded())
        let approvedLabel = cachedCreReport.totalApproved == 1 ? "1 aprovada" : "\(cachedCreReport.totalApproved) aprovadas"
        let accessibleAccent = CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor)

        return Button {
            activeNavigationPath.wrappedValue.append(.metricsCre)
        } label: {
            CampusSurfaceCard {
                VStack(alignment: .leading, spacing: CampusSpacing.md) {
                    HStack(alignment: .top, spacing: CampusSpacing.sm) {
                        VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                            Text("CRE ATUAL")
                                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                            HStack(spacing: CampusSpacing.sm) {
                                Group {
                                    if isCrePrivacyHidden {
                                        HStack(spacing: 6) {
                                            ForEach(0..<4, id: \.self) { _ in
                                                Circle()
                                                    .fill(CampusTheme.secondaryText(for: colorScheme, highContrast: hc).opacity(0.72))
                                                    .frame(width: 8, height: 8)
                                            }
                                        }
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 10)
                                        .background(
                                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                        )
                                    } else {
                                        Text(creValue)
                                            .font(CampusTypography.metricDisplay(boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                            .contentTransition(.numericText())
                                    }
                                }
                                .animation(CampusMotion.fast(reduceMotion), value: isCrePrivacyHidden)

                                Button {
                                    isCrePrivacyHidden.toggle()
                                } label: {
                                    Image(systemName: isCrePrivacyHidden ? "eye.slash" : "eye")
                                        .font(CampusTheme.iconFont(size: 16, weight: .regular))
                                        .foregroundStyle(isCrePrivacyHidden ? accessibleAccent : CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                        .frame(width: 34, height: 34)
                                        .background(
                                            Circle()
                                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                        )
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                                .accessibilityLabel(isCrePrivacyHidden ? "Exibir CRE" : "Ocultar CRE")
                            }
                        }

                        Spacer(minLength: CampusSpacing.xs)

                        Button {
                            isDynamicGridPresented = true
                        } label: {
                            Text(
                                isCrePrivacyHidden
                                    ? "\(integralPercent)% integralizado · CRE oculto"
                                    : "\(integralPercent)% integralizado · \(approvedLabel)"
                            )
                            .font(CampusTheme.tabularFont(size: 12, weight: .semibold, boldBoost: boldBoost))
                            .foregroundStyle(accessibleAccent)
                            .multilineTextAlignment(.trailing)
                            .lineLimit(2)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel("\(integralPercent)% integralizado, \(isCrePrivacyHidden ? "CRE oculto" : approvedLabel)")
                        .accessibilityHint("Abrir Grade Dinâmica")
                    }

                    GeometryReader { proxy in
                        ZStack(alignment: .leading) {
                            Capsule(style: .continuous)
                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                            Capsule(style: .continuous)
                                .fill(primaryAccent)
                                .frame(width: max(completedHrs > 0 ? 8 : 0, proxy.size.width * progressFraction))
                                .animation(CampusMotion.spatialGentle(reduceMotion), value: progressFraction)
                        }
                    }
                    .frame(height: 6)
                    .accessibilityHidden(true)

                    VStack(alignment: .leading, spacing: 2) {
                        Text("\(completedHrs)h concluídas de \(requiredHrs)h")
                            .font(CampusTheme.tabularFont(size: 14, weight: .semibold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))

                        Text("Semestre \(displaySemester) · Total do curso: \(requiredHrs)h")
                            .font(CampusTheme.tabularFont(size: 12, weight: .regular, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    }
                }
            }
        }
        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
        .accessibilityElement(children: .contain)
    }

    // MARK: - Canonical Academic Entries (Sem divisórias 1px, ícones soltos estilo Lucide)

    private var canonicalEntriesSection: some View {
        let matrix = cachedResolution.matrix
        let trimmedCourse = store.studentProfile.courseName.trimmingCharacters(in: .whitespacesAndNewlines)
        let dynamicGridSubtitle: String = {
            if cachedResolution.isCourseMatched {
                return "\(matrix.courseName) · \(matrix.curriculumLabel) · \(cachedGridSummary.completedHours)/\(cachedGridSummary.totalGridHours)h (\(cachedGridSummary.completionPercent)%)"
            }
            if !trimmedCourse.isEmpty {
                return "Mapa visual de pré-requisitos · \(trimmedCourse)"
            }
            return "Mapa visual de pré-requisitos em paisagem"
        }()

        return VStack(alignment: .leading, spacing: CampusSpacing.md) {
            Text("EXPLORAR CURSO")
                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .padding(.horizontal, 4)
                .accessibilityAddTraits(.isHeader)

            CampusGroupedList(spacing: CampusSpacing.sm) {
                courseActionRow(
                    icon: "chart.xyaxis.line",
                    title: "Métricas & CRE",
                    subtitle: "Evolução semestral, médias e aprovações"
                ) {
                    activeNavigationPath.wrappedValue.append(.metricsCre)
                }

                courseActionRow(
                    icon: "books.vertical",
                    title: "Matriz Curricular",
                    subtitle: "Obrigatórias, optativas e carga · \(UfopCurriculumCatalog.allCourses.count) cursos UFOP"
                ) {
                    isMatrixPresented = true
                }

                courseActionRow(
                    icon: "square.grid.2x2",
                    title: "Grade Dinâmica",
                    subtitle: dynamicGridSubtitle
                ) {
                    isDynamicGridPresented = true
                }

                courseActionRow(
                    icon: "calendar.badge.plus",
                    title: "Planejador de Semestre",
                    subtitle: "Monte combinações de horários \(displaySemester) sem conflitos"
                ) {
                    isSemesterPlannerPresented = true
                }
            }

            Text("DOCUMENTOS E CALENDÁRIO")
                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .padding(.horizontal, 4)
                .padding(.top, CampusSpacing.xs)
                .accessibilityAddTraits(.isHeader)

            CampusGroupedList(spacing: CampusSpacing.sm) {
                courseActionRow(
                    icon: "calendar",
                    title: "Calendário Acadêmico",
                    subtitle: "Datas letivas e marcos · \(store.calendarEvents.count) eventos"
                ) {
                    activeNavigationPath.wrappedValue.append(.calendar)
                }

                courseActionRow(
                    icon: "doc.text",
                    title: "Importar Documentos (PDF)",
                    subtitle: "Atestado de matrícula e histórico escolar"
                ) {
                    activeNavigationPath.wrappedValue.append(.documentsPdf)
                }
            }
        }
    }

    private func courseActionRow(
        icon: String,
        title: String,
        subtitle: String,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: CampusSpacing.md) {
                CampusLeadingIcon(
                    systemImage: icon,
                    size: 19,
                    tint: CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor)
                )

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
                    .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                    .accessibilityHidden(true)
            }
            .padding(.vertical, 4)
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
                statusMessage = "Histórico processado! CRE: \(formatScorePtBr(report.overallCre, decimals: 2)) · \(report.totalApproved) aprovadas."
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

// MARK: - Métricas & CRE Destination View (Paridade Android + Rodada 3 · Opção A)

private struct CourseMetricsDestinationView: View {
    let store: CampusStore
    let creReport: AcademicCreReport
    let displaySemester: String
    let accentColor: CampusAccentColor
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    let boldBoost: Bool
    let reduceMotion: Bool
    let isRegular: Bool
    @Binding var isCrePrivacyHidden: Bool
    let onOpenCurriculumMatrix: () -> Void
    let onMetricsUpdated: () -> Void
    let onBack: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @State private var expandedSemesters: Set<String> = []
    @State private var sparklineProgress: CGFloat = 0
    @State private var showFormulaAlert: Bool = false
    @State private var showTranscriptPicker: Bool = false
    @State private var feedbackMessage: String? = nil
    @State private var feedbackIsError: Bool = false

    private var gradedSemesters: [SemesterCreSummary] {
        Array(
            creReport.semesters
                .filter { $0.approvedCount > 0 || $0.failedCount > 0 || $0.cre > 0 }
                .sorted { $0.semester < $1.semester }
                .suffix(4)
        )
    }

    private var creDeltaInfo: (label: String, isPositive: Bool, isNegative: Bool)? {
        guard gradedSemesters.count >= 2 else { return nil }
        let prev = gradedSemesters[gradedSemesters.count - 2]
        let curr = gradedSemesters[gradedSemesters.count - 1]
        let diff = curr.cre - prev.cre
        let formatted = formatScorePtBr(abs(diff), decimals: 2)
        let prefix = diff > 0 ? "+" : (diff < 0 ? "-" : "")
        let semText = normalizeSemesterDot(prev.semester)
        return ("\(prefix)\(formatted) vs. \(semText)", diff > 0, diff < 0)
    }

    var body: some View {
        let profileSummary = store.getAcademicProfileSummary(semester: displaySemester)
        let accessibleAccent = CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)
        let completedHrs = creReport.completedHours
        let requiredHrs = max(1, creReport.totalRequiredHours)
        let progressFraction = min(1.0, max(0.0, Double(completedHrs) / Double(requiredHrs)))
        let totalDeadlines = profileSummary.pendingAssessments + profileSummary.completedAssessments
        let riskLabel: String = profileSummary.coursesAtRisk > 0 ? "Crítica" : "Controlada"
        let hasInProgressOnly = creReport.overallCre == 0
            && !creReport.semesters.isEmpty
            && creReport.semesters.allSatisfy { $0.approvedCount == 0 && $0.failedCount == 0 && $0.inProgressCount > 0 }

        ZStack {
            LiquidGlassBackdrop(accent: accentColor, highContrast: highContrast)

            VStack(spacing: 0) {
                HStack(spacing: CampusSpacing.md) {
                    Button(action: onBack) {
                        Image(systemName: "arrow.left")
                            .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                            .frame(width: 40, height: 40)
                            .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: highContrast)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Voltar para Curso")

                    Text("Métricas & CRE")
                        .font(CampusTypography.titleLarge(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                        .accessibilityAddTraits(.isHeader)

                    Spacer(minLength: 0)

                    Text(displaySemester)
                        .font(CampusTheme.tabularFont(size: 13, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.md)
                .padding(.bottom, CampusSpacing.sm)
                .campusReadableWidth(isRegular ? 960 : .infinity)

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: CampusSpacing.md) {
                        // 1. Hero CRE + Sparkline (coeficientes acima das bolinhas + semestres abaixo)
                        CampusSurfaceCard {
                            VStack(alignment: .leading, spacing: CampusSpacing.md) {
                                HStack(alignment: .center, spacing: CampusSpacing.sm) {
                                    Text("Coeficiente (CRE)")
                                        .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                                    Button {
                                        showFormulaAlert = true
                                    } label: {
                                        HStack(spacing: 3) {
                                            Image(systemName: "info.circle")
                                                .font(CampusTheme.iconFont(size: 13, weight: .regular))
                                            Text("Cálculo")
                                                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                        }
                                        .foregroundStyle(accessibleAccent)
                                    }
                                    .buttonStyle(.plain)
                                    .minimumTouchTarget(minTouch)
                                    .accessibilityLabel("Ver fórmula do cálculo do CRE")

                                    Spacer(minLength: 0)

                                    if let delta = creDeltaInfo, !isCrePrivacyHidden {
                                        let deltaColor: Color = delta.isPositive
                                            ? CampusSemanticColors.success(for: colorScheme)
                                            : (delta.isNegative ? CampusSemanticColors.danger(for: colorScheme) : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                        Text(delta.label)
                                            .font(CampusTheme.tabularFont(size: 12, weight: .semibold, boldBoost: boldBoost))
                                            .foregroundStyle(deltaColor)
                                            .lineLimit(1)
                                    }
                                }

                                HStack(spacing: CampusSpacing.sm) {
                                    if isCrePrivacyHidden {
                                        HStack(spacing: 6) {
                                            ForEach(0..<4, id: \.self) { _ in
                                                Circle()
                                                    .fill(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast).opacity(0.72))
                                                    .frame(width: 8, height: 8)
                                            }
                                        }
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 10)
                                        .background(
                                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: accentColor))
                                        )
                                    } else {
                                        Text(hasInProgressOnly ? "Em curso" : formatScorePtBr(creReport.overallCre, decimals: 2))
                                            .font(CampusTypography.metricDisplay(boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                                            .contentTransition(.numericText())
                                    }

                                    Button {
                                        isCrePrivacyHidden.toggle()
                                    } label: {
                                        Image(systemName: isCrePrivacyHidden ? "eye.slash" : "eye")
                                            .font(CampusTheme.iconFont(size: 16, weight: .regular))
                                            .foregroundStyle(accessibleAccent)
                                            .frame(width: 34, height: 34)
                                            .background(Circle().fill(accentColor.surface2(for: colorScheme)))
                                    }
                                    .buttonStyle(.plain)
                                    .minimumTouchTarget(minTouch)
                                    .accessibilityLabel(isCrePrivacyHidden ? "Exibir CRE" : "Ocultar CRE")
                                }

                                // Sparkline com coeficientes acima de cada bolinha + apenas semestres abaixo
                                if !gradedSemesters.isEmpty && !isCrePrivacyHidden {
                                    creSparklineChart(
                                        semesters: gradedSemesters,
                                        accent: accessibleAccent
                                    )
                                }

                                VStack(alignment: .leading, spacing: 6) {
                                    HStack {
                                        Text("Carga horária integralizada")
                                            .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                        Spacer()
                                        Text("\(completedHrs) / \(requiredHrs) h")
                                            .font(CampusTheme.tabularFont(size: 12, weight: .bold, boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                                    }

                                    GeometryReader { proxy in
                                        ZStack(alignment: .leading) {
                                            Capsule(style: .continuous)
                                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: accentColor))
                                            Capsule(style: .continuous)
                                                .fill(primaryAccent)
                                                .frame(width: max(completedHrs > 0 ? 8 : 0, proxy.size.width * progressFraction))
                                                .animation(CampusMotion.spatialGentle(reduceMotion), value: progressFraction)
                                        }
                                    }
                                    .frame(height: 6)

                                    let approvedText = creReport.totalApproved == 1 ? "1 aprovada" : "\(creReport.totalApproved) aprovadas"
                                    let failedText = creReport.totalFailedByGrade == 1 ? "1 reprovada" : "\(creReport.totalFailedByGrade) reprovadas"
                                    Text("\(approvedText) · \(failedText)")
                                        .font(CampusTheme.tabularFont(size: 12, weight: .regular, boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                }
                            }
                        }

                        // 2. Faixa 3-colunas (Faltas | Disciplinas | Prazos) com separadores verticais estruturais
                        CampusSurfaceCard(padding: CampusSpacing.md) {
                            HStack(spacing: 0) {
                                kpiStripColumn(
                                    label: "Faltas",
                                    value: "\(profileSummary.totalAbsences)/\(profileSummary.totalMaxAbsences)",
                                    caption: riskLabel
                                )
                                Rectangle()
                                    .fill(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast))
                                    .frame(width: 1, height: 46)
                                kpiStripColumn(
                                    label: "Disciplinas",
                                    value: "\(profileSummary.totalCourses)",
                                    caption: "em \(displaySemester)"
                                )
                                Rectangle()
                                    .fill(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast))
                                    .frame(width: 1, height: 46)
                                kpiStripColumn(
                                    label: "Prazos",
                                    value: "\(totalDeadlines)",
                                    caption: profileSummary.completedAssessments == 1 ? "1 concluído" : "\(profileSummary.completedAssessments) concluídos"
                                )
                            }
                        }

                        // 3. Histórico por semestre (agrupado sem divisórias 1px nem pílulas rosa)
                        Text("HISTÓRICO POR SEMESTRE")
                            .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .padding(.horizontal, 4)
                            .accessibilityAddTraits(.isHeader)

                        if creReport.semesters.isEmpty {
                            CampusSurfaceCard {
                                VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                                    Text("Nenhum histórico semestral carregado")
                                        .font(CampusTypography.titleSmall(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                                    Text("Importe seu Histórico Escolar (PDF) abaixo para visualizar os semestres cursados.")
                                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                }
                            }
                        } else {
                            CampusGroupedList(spacing: CampusSpacing.sm) {
                                ForEach(creReport.semesters) { sem in
                                    semesterHistoryRow(sem: sem, accessibleAccent: accessibleAccent)
                                }
                            }
                        }

                        if let feedbackMessage {
                            CampusBannerHost(
                                items: [
                                    CampusBannerItem(
                                        id: "metrics-pdf-feedback",
                                        priority: feedbackIsError ? .error : .info,
                                        title: feedbackMessage,
                                        dismissible: true
                                    )
                                ],
                                onDismiss: { _ in self.feedbackMessage = nil }
                            )
                        }

                        // 4. CTA sólido primary (radius 12) + Matriz
                        CampusSurfaceCard(padding: CampusSpacing.md) {
                            VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                                Text("ATUALIZAR DADOS & CURRÍCULO")
                                    .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                                Button {
                                    showTranscriptPicker = true
                                } label: {
                                    HStack(spacing: CampusSpacing.sm) {
                                        Image(systemName: "doc.badge.plus")
                                            .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                                        Text("Importar Histórico Escolar (PDF)")
                                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                    }
                                    .foregroundStyle(onPrimaryAccent)
                                    .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                                    .background(
                                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                            .fill(primaryAccent)
                                    )
                                }
                                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))

                                Button(action: onOpenCurriculumMatrix) {
                                    HStack(spacing: CampusSpacing.sm) {
                                        Image(systemName: "books.vertical")
                                            .font(CampusTheme.iconFont(size: 16, weight: .regular))
                                        Text("Abrir Matriz Curricular (\(displaySemester))")
                                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                    }
                                    .foregroundStyle(accessibleAccent)
                                    .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                                    .background(
                                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                            .fill(accentColor.surface2(for: colorScheme))
                                    )
                                }
                                .buttonStyle(.plain)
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
        .onAppear {
            if reduceMotion {
                sparklineProgress = 1
            } else {
                sparklineProgress = 0
                withAnimation(CampusMotion.dataReveal(false)) {
                    sparklineProgress = 1
                }
            }
        }
        .alert("Fórmula do CRE", isPresented: $showFormulaAlert) {
            Button("Entendi", role: .cancel) {}
        } message: {
            Text("CRE = Σ(Nota × CH) / Σ(CH)\nMédia ponderada das notas pela carga horária em horas-relógio de cada disciplina cursada.")
        }
        .fileImporter(
            isPresented: $showTranscriptPicker,
            allowedContentTypes: [.pdf],
            allowsMultipleSelection: false
        ) { result in
            switch result {
            case .failure(let err):
                feedbackMessage = err.localizedDescription
                feedbackIsError = true
            case .success(let urls):
                guard let url = urls.first else { return }
                do {
                    let text = try SecurePdfProcessor.extractTextAndDeleteTemp(from: url)
                    let parsed = try UfopPdfParsers.parseTranscript(text: text)
                    let report = store.applyTranscriptImport(parsed)
                    feedbackMessage = "Histórico processado! CRE: \(formatScorePtBr(report.overallCre, decimals: 2)) · \(report.totalApproved) aprovadas."
                    feedbackIsError = false
                    onMetricsUpdated()
                } catch {
                    feedbackMessage = error.localizedDescription
                    feedbackIsError = true
                }
            }
        }
    }

    @ViewBuilder
    private func creSparklineChart(semesters: [SemesterCreSummary], accent: Color) -> some View {
        let minVal = max(0.0, (semesters.map(\.cre).min() ?? 0.0) - 0.5)
        let maxVal = min(10.0, (semesters.map(\.cre).max() ?? 10.0) + 0.4)
        let span = max(0.8, maxVal - minVal)

        VStack(spacing: 6) {
            GeometryReader { geo in
                let width = geo.size.width
                let height = geo.size.height
                let padTop: CGFloat = 24
                let padBottom: CGFloat = 10
                let usableH = max(1, height - padTop - padBottom)
                let count = semesters.count
                let points: [CGPoint] = semesters.enumerated().map { idx, sem in
                    let x = ((CGFloat(idx) + 0.5) / CGFloat(count)) * width
                    let normY = CGFloat(min(1.0, max(0.0, (sem.cre - minVal) / span)))
                    let y = height - padBottom - normY * usableH
                    return CGPoint(x: x, y: y)
                }

                ZStack {
                    if points.count >= 2 {
                        Path { path in
                            path.move(to: points[0])
                            for i in 1..<points.count {
                                path.addLine(to: points[i])
                            }
                        }
                        .trimmedPath(from: 0, to: sparklineProgress)
                        .stroke(accent, style: StrokeStyle(lineWidth: 2.5, lineCap: .round, lineJoin: .round))
                    }

                    ForEach(Array(points.enumerated()), id: \.offset) { idx, pt in
                        let isLatest = idx == points.count - 1
                        let coeffText = formatScorePtBr(semesters[idx].cre, decimals: 2)

                        if isLatest {
                            Circle()
                                .fill(accent.opacity(0.22))
                                .frame(width: 14, height: 14)
                                .position(pt)
                                .opacity(sparklineProgress)
                        }

                        Circle()
                            .fill(accent)
                            .frame(width: isLatest ? 9 : 7, height: isLatest ? 9 : 7)
                            .position(pt)
                            .opacity(sparklineProgress)

                        Text(coeffText)
                            .font(CampusTheme.tabularFont(size: 11, weight: isLatest ? .bold : .semibold, boldBoost: boldBoost))
                            .foregroundStyle(isLatest ? accent : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                            .position(x: pt.x, y: max(10, pt.y - 16))
                            .opacity(sparklineProgress)
                    }
                }
            }
            .frame(height: 74)

            HStack(spacing: 0) {
                ForEach(Array(semesters.enumerated()), id: \.offset) { idx, sem in
                    let isLatest = idx == semesters.count - 1
                    Text(normalizeSemesterDot(sem.semester))
                        .font(CampusTheme.tabularFont(size: 11, weight: isLatest ? .bold : .regular, boldBoost: boldBoost))
                        .foregroundStyle(isLatest ? accent : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .frame(maxWidth: .infinity)
                }
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel(
            "Evolução do CRE: " + semesters.map { "\(normalizeSemesterDot($0.semester)) \(formatScorePtBr($0.cre, decimals: 2))" }.joined(separator: ", ")
        )
    }

    private func kpiStripColumn(label: String, value: String, caption: String) -> some View {
        VStack(spacing: 3) {
            Text(label)
                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            Text(value)
                .font(CampusTheme.tabularFont(size: 18, weight: .bold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                .lineLimit(1)
            Text(caption)
                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .combine)
    }

    private func semesterHistoryRow(sem: SemesterCreSummary, accessibleAccent: Color) -> some View {
        let semLabel = normalizeSemesterDot(sem.semester)
        let isCurrent = semLabel == displaySemester
        let isExpanded = expandedSemesters.contains(sem.semester)
        let isAllInProgress = !sem.courses.isEmpty && sem.courses.allSatisfy { $0.status.uppercased() == "CS" && $0.grade == nil }
        let summaryText = isAllInProgress
            ? "Em curso · \(sem.courses.count) disciplinas · \(sem.totalWorkloadHours)h"
            : "\(sem.approvedCount) aprovadas · \(sem.totalWorkloadHours)h concluídas"
        let scoreText = isCrePrivacyHidden ? "••" : (isAllInProgress ? "—" : formatScorePtBr(sem.cre, decimals: 2))

        return VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            Button {
                if isExpanded {
                    expandedSemesters.remove(sem.semester)
                } else {
                    expandedSemesters.insert(sem.semester)
                }
            } label: {
                HStack(spacing: 10) {
                    HStack(spacing: 6) {
                        if isCurrent {
                            Circle()
                                .fill(accessibleAccent)
                                .frame(width: 6, height: 6)
                        }
                        Text(semLabel)
                            .font(CampusTheme.tabularFont(size: 14, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(isCurrent ? accessibleAccent : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                    }

                    Text(summaryText)
                        .font(CampusTheme.tabularFont(size: 12, weight: isCurrent ? .semibold : .regular, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, alignment: .leading)

                    Text(scoreText)
                        .font(CampusTheme.tabularFont(size: 14, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(isCurrent ? accessibleAccent : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))

                    CampusAccordionChevronCapsule(isExpanded: isExpanded, reduceMotion: reduceMotion)
                }
                .padding(.vertical, 4)
            }
            .buttonStyle(ChevronCapsuleAccordionButtonStyle())
            .minimumTouchTarget(minTouch)

            if isExpanded {
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(sem.courses) { course in
                        HStack(spacing: 10) {
                            VStack(alignment: .leading, spacing: 2) {
                                HStack(spacing: 5) {
                                    Circle()
                                        .fill(statusDotColor(for: course.status, accessibleAccent: accessibleAccent))
                                        .frame(width: 6, height: 6)
                                    Text("\(course.code) · \(course.status) · \(course.workloadHours)h")
                                        .font(CampusTheme.tabularFont(size: 11, weight: .semibold, boldBoost: boldBoost))
                                        .foregroundStyle(statusDotColor(for: course.status, accessibleAccent: accessibleAccent))
                                }
                                Text(course.name)
                                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                                    .lineLimit(2)
                            }
                            Spacer(minLength: 8)
                            Text(
                                isCrePrivacyHidden
                                    ? "••"
                                    : (course.grade.map { formatScorePtBr($0, decimals: 1) } ?? "--")
                            )
                            .font(CampusTheme.tabularFont(size: 14, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: accentColor).opacity(0.65))
                        )
                    }
                }
                .padding(.bottom, 4)
                .transition(CampusMotion.expandFadeTransition(reduceMotion))
            }
        }
        .animation(CampusMotion.fast(reduceMotion), value: isExpanded)
    }

    private func statusDotColor(for status: String, accessibleAccent: Color) -> Color {
        switch status.uppercased() {
        case "AP", "AE", "DE", "DJ":
            return CampusSemanticColors.success(for: colorScheme)
        case "CS":
            return accessibleAccent
        case "RN", "RF", "NF":
            return CampusSemanticColors.danger(for: colorScheme)
        default:
            return CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast)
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
