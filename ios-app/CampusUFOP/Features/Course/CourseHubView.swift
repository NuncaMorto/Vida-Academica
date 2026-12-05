import SwiftUI
import UniformTypeIdentifiers

// MARK: - Pilar 4: Curso (Progresso & CRE, Grade Dinâmica em Tela Cheia, Matriz Curricular & Calendário)

private enum CourseHubRoute: Hashable {
    case calendar
}

private struct CourseHubCacheKey: Equatable {
    let courseName: String
    let registrationNumber: String
    let campusName: String
    let transcriptEntries: [TranscriptCourseEntry]
    let dynamicGridCompletedByMatrix: [String: [String]]
}

public struct CourseHubView: View {
    @Environment(CampusStore.self) private var store
    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var navigationPath: [CourseHubRoute] = []
    @State private var isDynamicGridPresented: Bool = false
    @State private var isMatrixPresented: Bool = false
    @State private var showTranscriptPicker: Bool = false
    @State private var transcriptMessage: String?
    @State private var transcriptError: String?

    @State private var selectedCalendarSemester: String = "2026.2"
    @State private var selectedCalendarCategory: String = "Todos"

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

    public init() {}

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
        NavigationStack(path: $navigationPath) {
            ZStack {
                LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                        CampusPageHeader(
                            title: "Curso",
                            subtitle: courseSubtitle
                        )

                        kpiTilesRow

                        creAndTranscriptCard

                        canonicalEntriesSection
                    }
                    .padding(.horizontal, CampusSpacing.xl)
                    .padding(.top, CampusSpacing.lg)
                    .padding(.bottom, isRegular ? 32 : 108)
                    .campusReadableWidth(isRegular ? 960 : .infinity)
                }
            }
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
                        onBack: { navigationPath.removeAll() }
                    )
                    #if os(iOS)
                    .navigationBarHidden(true)
                    #endif
                }
            }
        }
        .task(id: cacheKey) {
            recomputeCachedMetrics()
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
        .fileImporter(
            isPresented: $showTranscriptPicker,
            allowedContentTypes: [.pdf],
            allowsMultipleSelection: false
        ) { result in
            handleTranscriptImport(result)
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

        return HStack(spacing: CampusSpacing.md) {
            CampusMetricTile(
                value: creValue,
                label: "CRE Geral",
                caption: "\(cachedCreReport.totalApproved) aprovadas",
                accent: primaryAccent,
                systemImage: "chart.line.uptrend.xyaxis"
            )

            CampusMetricTile(
                value: "\(integralPercent)%",
                label: "Integralização",
                caption: integralHours,
                accent: CampusSemanticColors.info(for: colorScheme),
                systemImage: "graduationcap.fill"
            )
        }
    }

    // MARK: - Progresso, CRE & Histórico PDF

    private var creAndTranscriptCard: some View {
        let isAllInProgressWithoutGrades = cachedCreReport.overallCre == 0
            && !cachedCreReport.semesters.isEmpty
            && cachedCreReport.semesters.allSatisfy { $0.approvedCount == 0 && $0.failedCount == 0 && $0.inProgressCount > 0 }

        return CampusSurfaceCard(tint: primaryAccent) {
            VStack(alignment: .leading, spacing: CampusSpacing.md) {
                VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                    Text("Progresso e Histórico Escolar")
                        .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                        .accessibilityAddTraits(.isHeader)

                    Text("Integralizado: \(cachedCreReport.completedHours)h / \(cachedCreReport.totalRequiredHours)h · Aprovadas: \(cachedCreReport.totalApproved)")
                        .font(CampusTheme.tabularFont(size: 12, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                }

                if isAllInProgressWithoutGrades {
                    Text("Semestre atual sem notas lançadas. Abra o simulador para projetar seu CRE.")
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                }

                CampusBannerHost(
                    items: transcriptBannerItems,
                    onDismiss: { _ in
                        transcriptMessage = nil
                        transcriptError = nil
                    }
                )

                HStack(spacing: CampusSpacing.sm + 2) {
                    Button {
                        transcriptError = nil
                        showTranscriptPicker = true
                    } label: {
                        Label("Histórico PDF", systemImage: "doc.badge.plus")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor))
                            .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                            .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .campusHoverLift()
                    .accessibilityLabel("Importar Histórico Escolar em PDF")

                    Button {
                        isMatrixPresented = true
                    } label: {
                        Label("Simular CRE", systemImage: "slider.horizontal.3")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(onPrimaryAccent)
                            .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                            .liquidGlassCapsule(selected: true, accent: primaryAccent, interactive: true, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .campusHoverLift()
                    .accessibilityLabel("Abrir Matriz Curricular e Simulador de CRE")
                }
            }
        }
    }

    private var transcriptBannerItems: [CampusBannerItem] {
        var items: [CampusBannerItem] = []
        if let transcriptError, !transcriptError.isEmpty {
            items.append(
                CampusBannerItem(
                    id: "transcript-error",
                    priority: .error,
                    title: "Erro ao importar histórico",
                    message: transcriptError,
                    dismissible: true
                )
            )
        }
        if let transcriptMessage, !transcriptMessage.isEmpty {
            items.append(
                CampusBannerItem(
                    id: "transcript-success",
                    priority: .info,
                    title: transcriptMessage,
                    systemImage: "checkmark.seal.fill",
                    dismissible: true
                )
            )
        }
        return items
    }

    // MARK: - Canonical Academic Entries (Grade Dinâmica, Matriz Curricular, Calendário Acadêmico)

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
                icon: "calendar",
                title: "Calendário Acadêmico",
                subtitle: "Eventos oficiais 2026.2, 2027.1 e 2027.2"
            ) {
                navigationPath.append(.calendar)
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
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.md)
                .padding(.bottom, CampusSpacing.sm)

                DynamicCurriculumGridView(store: store, isFullScreenModal: true)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            }
        }
    }

    // MARK: - Helpers

    private func recomputeCachedMetrics() {
        cachedCreReport = store.getAcademicCreReport()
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
        let completed = store.dynamicGridCompletedSet(for: resolution.matrix.id)
        cachedResolution = resolution
        cachedGridSummary = DynamicGridEngine.summarize(
            matrix: resolution.matrix,
            completedCodes: completed,
            alreadySanitized: true
        )
    }

    private func handleTranscriptImport(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let err):
            transcriptError = err.localizedDescription
        case .success(let urls):
            guard let url = urls.first else { return }
            do {
                let text = try SecurePdfProcessor.extractTextAndDeleteTemp(from: url)
                let parsed = try UfopPdfParsers.parseTranscript(text: text)
                let report = store.applyTranscriptImport(parsed)
                transcriptMessage = "Histórico processado! CRE: \(String(format: "%.2f", report.overallCre)) · \(report.totalApproved) aprovadas."
                transcriptError = nil
                recomputeCachedMetrics()
            } catch {
                transcriptError = error.localizedDescription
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
                    .padding(.bottom, isRegular ? 32 : 108)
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
