import SwiftUI
import UniformTypeIdentifiers

private struct SimulatedExtraSubject: Identifiable {
    let id = UUID()
    let name: String
    let ch: Int
    let grade: Double
}

private enum MatrixGroupMode: String, CaseIterable, Hashable {
    case byPeriod = "Por Período"
    case byDepartment = "Por Departamento"
}

public struct CurriculumMatrixView: View {
    @Bindable public var store: CampusStore
    public let allowCourseSelection: Bool
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.openURL) private var openURL

    @State private var selectedCourseCode: String = ""
    @State private var selectedCurriculumVersion: String = ""
    @State private var searchQuery: String = ""
    @State private var groupMode: MatrixGroupMode = .byPeriod
    @State private var expandedGroups: Set<String> = []
    @State private var isSummaryExpanded: Bool = false
    @State private var showCoursePickerSheet: Bool = false
    @State private var showTranscriptPicker: Bool = false
    @State private var showLegacyReferencesExpanded: Bool = false
    @State private var importError: String?
    @State private var simulatedExtras: [SimulatedExtraSubject] = []
    @State private var newSimCh: Int = 60
    @State private var newSimGrade: Double = 8.0

    public init(store: CampusStore, allowCourseSelection: Bool = false, onClose: @escaping () -> Void) {
        self.store = store
        self.allowCourseSelection = allowCourseSelection
        self.onClose = onClose
    }

    private var isRegular: Bool {
        horizontalSizeClass == .regular
    }

    private var earliestTranscriptSemester: String? {
        store.transcriptEntries
            .map { $0.semester.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .min { lhs, rhs in
                let l = DynamicCurriculumCatalog.parseSemesterTerm(lhs)
                let r = DynamicCurriculumCatalog.parseSemesterTerm(rhs)
                switch (l, r) {
                case let (.some(a), .some(b)):
                    return (a.year, a.semester) < (b.year, b.semester)
                case (.some, .none):
                    return true
                case (.none, .some):
                    return false
                case (.none, .none):
                    return lhs < rhs
                }
            }
    }

    private var baseCourse: UfopCourseCurriculum? {
        let courses = UfopCurriculumCatalog.allCourses
        if let exact = courses.first(where: { $0.code == selectedCourseCode }) {
            return exact
        }
        return UfopCurriculumCatalog.findCourse(matching: store.studentProfile.courseName) ?? courses.first
    }

    private var availableVersions: [UfopCourseCurriculum] {
        guard let baseCourse else { return [] }
        return UfopCurriculumCatalog.courseVersions(for: baseCourse)
    }

    private var selectedCourse: UfopCourseCurriculum? {
        guard let baseCourse else { return nil }
        if !selectedCurriculumVersion.isEmpty,
           let matched = availableVersions.first(where: { $0.curriculumVersion == selectedCurriculumVersion }) {
            return matched
        }
        if let saved = store.selectedCurriculumVersion(for: baseCourse.code),
           let matched = availableVersions.first(where: { $0.curriculumVersion == saved }) {
            return matched
        }
        return UfopCurriculumCatalog.resolveCourseForStudent(
            baseCourse: baseCourse,
            registrationNumber: store.studentProfile.registrationNumber,
            earliestTranscriptSemester: earliestTranscriptSemester
        )
    }

    private func resolveInitialVersion(for course: UfopCourseCurriculum?) {
        guard let course else {
            selectedCurriculumVersion = ""
            return
        }
        let versions = UfopCurriculumCatalog.courseVersions(for: course)
        if let saved = store.selectedCurriculumVersion(for: course.code),
           versions.contains(where: { $0.curriculumVersion == saved }) {
            selectedCurriculumVersion = saved
            return
        }
        let resolved = UfopCurriculumCatalog.resolveCourseForStudent(
            baseCourse: course,
            registrationNumber: store.studentProfile.registrationNumber,
            earliestTranscriptSemester: earliestTranscriptSemester
        )
        selectedCurriculumVersion = resolved.curriculumVersion
    }

    private static func formatCurriculumVersionLabel(_ version: UfopCourseCurriculum) -> String {
        let trimmed = version.curriculumVersion.trimmingCharacters(in: .whitespacesAndNewlines)
        let base = trimmed.isEmpty ? "\(version.effectiveFromYear)/\(version.effectiveFromSemester)" : trimmed
        let fixedCurriculo = base.replacingOccurrences(
            of: "\\bcurr[ií]culo\\b",
            with: "Currículo",
            options: [.regularExpression, .caseInsensitive]
        )
        return fixedCurriculo.replacingOccurrences(
            of: "\\bvers[aã]o\\b",
            with: "Versão",
            options: [.regularExpression, .caseInsensitive]
        )
    }

    private var studentEntryTerm: (year: Int, semester: Int)? {
        let regEntry = UfopCurriculumCatalog.parseEnrollmentYearSemester(store.studentProfile.registrationNumber)
        let txEntry = earliestTranscriptSemester.flatMap { DynamicCurriculumCatalog.parseSemesterTerm($0) }
        switch (regEntry, txEntry) {
        case let (.some(a), .some(b)):
            return (a.year, a.semester) <= (b.year, b.semester) ? a : b
        case let (.some(a), .none):
            return a
        case let (.none, .some(b)):
            return b
        case (.none, .none):
            return nil
        }
    }

    private func compatibilityStatus(for course: UfopCourseCurriculum) -> CurriculumCompatibilityStatus {
        let earliestTx = earliestTranscriptSemester
        let txCodes = Set(store.transcriptEntries.map(\.code))
        return UfopCurriculumCatalog.checkCompatibility(
            registrationNumber: store.studentProfile.registrationNumber,
            earliestTranscriptSemester: earliestTx,
            transcriptCourseCodes: txCodes,
            course: course
        )
    }

    private func openExternalUrl(_ rawUrl: String) {
        let trimmed = rawUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty,
              let url = URL(string: trimmed),
              let scheme = url.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else {
            return
        }
        openURL(url)
    }

    public var body: some View {
        let accent = appearance.accentColor.primary(for: colorScheme)
        let hc = appearance.accessibility.highContrastMode
        let course = selectedCourse
        let creReport = store.getAcademicCreReport(
            extraCourses: simulatedExtras.map { ($0.ch, $0.grade) }
        )

        ZStack {
            LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

            VStack(spacing: 0) {
                topBar(accent: accent, highContrast: hc)
                    .padding(.horizontal, 20)
                    .padding(.top, 18)
                    .padding(.bottom, 10)
                    .campusReadableWidth(isRegular ? 960 : .infinity)

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 16) {
                        if let importError {
                            let errorTone = CampusSemanticColors.critical(for: colorScheme)
                            Text(importError)
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                                .foregroundStyle(errorTone)
                                .padding(12)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(RoundedRectangle(cornerRadius: 12).fill(errorTone.opacity(0.14)))
                        }

                        compactHeaderSummaryCard(course: course, report: creReport, accent: accent, highContrast: hc)

                        if let course {
                            let status = compatibilityStatus(for: course)
                            if status.isLegacyMatrixMismatch {
                                legacyCompatibilityBanner(status: status, for: course, highContrast: hc)
                            }
                            if isSummaryExpanded && !course.subjects.isEmpty {
                                legacyReferencesSection(
                                    for: course,
                                    isLegacyMismatch: status.isLegacyMatrixMismatch,
                                    accent: accent,
                                    highContrast: hc
                                )
                            }
                        }

                        if isSummaryExpanded {
                            creAndSimulatorCard(report: creReport, accent: accent, highContrast: hc)
                        }

                        if let course {
                            subjectsListSection(course: course, accent: accent, highContrast: hc)
                        }
                    }
                    .padding(.horizontal, 20)
                    .padding(.bottom, 30)
                    .campusReadableWidth(isRegular ? 960 : .infinity)
                }
            }
        }
        .onAppear {
            if selectedCourseCode.isEmpty {
                let matched = UfopCurriculumCatalog.findCourse(matching: store.studentProfile.courseName)
                    ?? UfopCurriculumCatalog.allCourses.first
                selectedCourseCode = matched?.code ?? ""
                resolveInitialVersion(for: matched)
            } else if selectedCurriculumVersion.isEmpty {
                resolveInitialVersion(for: baseCourse)
            }
        }
        .onChange(of: selectedCourseCode) { _, newCode in
            let matched = UfopCurriculumCatalog.allCourses.first(where: { $0.code == newCode })
            showLegacyReferencesExpanded = false
            if let matched {
                let versions = UfopCurriculumCatalog.courseVersions(for: matched)
                if !versions.contains(where: { $0.curriculumVersion == selectedCurriculumVersion }) {
                    resolveInitialVersion(for: matched)
                }
            } else {
                selectedCurriculumVersion = ""
            }
        }
        .sheet(isPresented: $showCoursePickerSheet) {
            CurriculumCoursePickerSheet(
                selectedCourseCode: selectedCourseCode,
                selectedCurriculumVersion: selectedCurriculumVersion,
                registrationNumber: store.studentProfile.registrationNumber,
                earliestTranscriptSemester: earliestTranscriptSemester,
                primaryAccent: accent,
                onPrimaryAccent: appearance.accentColor.onPrimary(for: colorScheme),
                highContrast: hc,
                minTouch: appearance.accessibility.minTouchHeight,
                onSelect: { chosenCourse, chosenVersion in
                    selectedCourseCode = chosenCourse.code
                    selectedCurriculumVersion = chosenVersion.curriculumVersion
                    store.setSelectedCurriculumVersion(chosenVersion.curriculumVersion, for: chosenCourse.code)
                    showLegacyReferencesExpanded = false
                    showCoursePickerSheet = false
                },
                onClose: {
                    showCoursePickerSheet = false
                }
            )
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .fileImporter(
            isPresented: $showTranscriptPicker,
            allowedContentTypes: [.pdf],
            allowsMultipleSelection: false
        ) { result in
            importError = nil
            do {
                guard let url = try result.get().first else { return }
                let text = try SecurePdfProcessor.extractTextAndDeleteTemp(from: url)
                let parsed = try UfopPdfParsers.parseTranscript(text: text)
                _ = store.applyTranscriptImport(parsed)
                resolveInitialVersion(for: baseCourse)
            } catch {
                importError = error.localizedDescription
            }
        }
    }

    private func topBar(accent: Color, highContrast: Bool) -> some View {
        let accessibleAccent = CampusTheme.accessibleTextColor(accent, scheme: colorScheme, accent: appearance.accentColor)
        let subtitle: String? = selectedCourse.map { course in
            "\(course.code) · \(Self.formatCurriculumVersionLabel(course))"
        }

        return HStack(spacing: 12) {
            Button(action: onClose) {
                Image(systemName: "arrow.left")
                    .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                    .frame(width: 40, height: 40)
                    .background(
                        Circle()
                            .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                    )
                    .overlay(
                        Circle()
                            .strokeBorder(highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : .clear, lineWidth: 1.5)
                    )
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(appearance.accessibility.minTouchHeight)
            .accessibilityLabel("Voltar")

            VStack(alignment: .leading, spacing: 2) {
                Text("Matriz Curricular")
                    .font(CampusTypography.titleLarge(boldBoost: appearance.accessibility.boldTextBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                    .lineLimit(1)
                    .accessibilityAddTraits(.isHeader)
                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(1)
                }
            }

            Spacer(minLength: 4)

            if allowCourseSelection {
                Button {
                    showCoursePickerSheet = true
                } label: {
                    Text("Trocar curso")
                        .font(CampusTheme.font(size: 13.5, weight: .semibold))
                        .foregroundStyle(accessibleAccent)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(appearance.accessibility.minTouchHeight)
                .accessibilityLabel("Trocar curso de graduação")
            }
        }
    }

    private func compactHeaderSummaryCard(
        course: UfopCourseCurriculum?,
        report: AcademicCreReport,
        accent: Color,
        highContrast: Bool
    ) -> some View {
        let reduceMotion = appearance.accessibility.reduceMotion
        let minTouch = appearance.accessibility.minTouchHeight
        let accessibleAccent = CampusTheme.accessibleTextColor(accent, scheme: colorScheme, accent: appearance.accentColor)

        return VStack(alignment: .leading, spacing: 10) {
            Button {
                if reduceMotion {
                    isSummaryExpanded.toggle()
                } else {
                    withAnimation(.snappy) {
                        isSummaryExpanded.toggle()
                    }
                }
            } label: {
                HStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(course?.name ?? "Matriz Curricular")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)

                        Text("\(course?.campus ?? "UFOP") · \(course?.chTotal ?? 0)h totais")
                            .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .lineLimit(1)
                    }

                    Spacer(minLength: 4)

                    CampusAccordionChevronCapsule(
                        isExpanded: isSummaryExpanded,
                        reduceMotion: reduceMotion
                    )
                }
                .frame(minHeight: minTouch)
            }
            .buttonStyle(ChevronCapsuleAccordionButtonStyle())
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isHeader)
            .accessibilityLabel("\(course?.name ?? "Matriz Curricular"), detalhes do curso")
            .accessibilityValue(isSummaryExpanded ? "Expandido" : "Recolhido")
            .accessibilityHint(isSummaryExpanded ? "Toque para recolher" : "Toque para expandir")

            if isSummaryExpanded {
                if availableVersions.count > 1 {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("Versão da matriz curricular")
                            .font(CampusTheme.font(size: 11, weight: .semibold))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                        let activeLabel = course.map { Self.formatCurriculumVersionLabel($0) }
                            ?? (availableVersions.first.map { Self.formatCurriculumVersionLabel($0) } ?? "")

                        Menu {
                            ForEach(availableVersions, id: \.curriculumVersion) { version in
                                let isSelected = course?.curriculumVersion == version.curriculumVersion
                                Button {
                                    if reduceMotion {
                                        selectedCurriculumVersion = version.curriculumVersion
                                    } else {
                                        withAnimation(.snappy) {
                                            selectedCurriculumVersion = version.curriculumVersion
                                        }
                                    }
                                    if let code = baseCourse?.code {
                                        store.setSelectedCurriculumVersion(version.curriculumVersion, for: code)
                                    }
                                } label: {
                                    HStack {
                                        Text(Self.formatCurriculumVersionLabel(version))
                                        if isSelected {
                                            Image(systemName: "checkmark")
                                        }
                                    }
                                }
                            }
                        } label: {
                            HStack(spacing: 8) {
                                Text(activeLabel)
                                    .font(CampusTheme.tabularFont(size: 13, weight: .semibold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                                    .lineLimit(1)
                                Spacer()
                                Image(systemName: "chevron.up.chevron.down")
                                    .font(CampusTheme.iconFont(size: 12, weight: .bold))
                                    .foregroundStyle(accessibleAccent)
                            }
                            .padding(.horizontal, 14)
                            .frame(maxWidth: .infinity, minHeight: minTouch)
                            .background(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                            )
                            .overlay {
                                if highContrast {
                                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                                        .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                                }
                            }
                        }
                        .accessibilityLabel("Versão da matriz curricular: \(activeLabel)")
                    }
                }

                if let course {
                    let versionText = Self.formatCurriculumVersionLabel(course)
                    Text("\(course.degree) · \(versionText) · \(course.chTotal)h totais")
                        .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }

                if !allowCourseSelection {
                    Text("Para consultar outro curso do catálogo UFOP, abra Matriz Curricular na aba Curso.")
                        .font(CampusTheme.font(size: 11, weight: .medium))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                }
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .liquidGlassCard(cornerRadius: CampusTheme.cardCornerRadius, tint: accent, highContrast: highContrast)
    }

    private func legacyCompatibilityBanner(
        status: CurriculumCompatibilityStatus,
        for course: UfopCourseCurriculum,
        highContrast: Bool
    ) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "exclamationmark.triangle.fill")
                .font(CampusTheme.iconFont(size: 16))
                .foregroundStyle(CampusSemanticColors.warningVivid(for: colorScheme))
                .padding(.top, 2)

            VStack(alignment: .leading, spacing: 3) {
                Text("Atenção: Matriz Curricular Legada (< \(course.effectiveFromYear).\(course.effectiveFromSemester))")
                    .font(CampusTheme.tabularFont(size: 13, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                Text("Ingresso detectado (\(status.studentEntryLabel ?? "anterior")) pode seguir PPC anterior ao currículo de referência \(status.matrixVersionLabel). Algumas disciplinas e pré-requisitos podem divergir.")
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }
        }
        .padding(14)
        .background(RoundedRectangle(cornerRadius: 16).fill(CampusSemanticColors.warningVivid(for: colorScheme).opacity(0.14)))
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(CampusSemanticColors.warningVivid(for: colorScheme).opacity(0.4), lineWidth: 1))
    }

    @ViewBuilder
    private func legacyReferencesSection(
        for course: UfopCourseCurriculum,
        isLegacyMismatch: Bool,
        accent: Color,
        highContrast: Bool
    ) -> some View {
        let allRefs = UfopCurriculumCatalog.legacyReferences(for: course.code)
        let entryRefs: [UfopLegacyReference] = {
            if isLegacyMismatch, let entry = studentEntryTerm {
                let filtered = UfopCurriculumCatalog.legacyReferences(
                    for: course.code,
                    entryYear: entry.year,
                    entrySemester: entry.semester
                )
                return filtered.isEmpty ? allRefs : filtered
            }
            return allRefs
        }()
        let officialLinks = UfopCurriculumCatalog.officialLinks(for: course.code)
        let hasOfficialUrl = !(officialLinks?.officialMatrixUrl ?? "").isEmpty || !(officialLinks?.drivePdfUrl ?? "").isEmpty

        if !entryRefs.isEmpty || (isLegacyMismatch && hasOfficialUrl) {
            let expanded = isLegacyMismatch || showLegacyReferencesExpanded
            VStack(alignment: .leading, spacing: 10) {
                Button {
                    if !isLegacyMismatch {
                        withAnimation(.snappy) {
                            showLegacyReferencesExpanded.toggle()
                        }
                    }
                } label: {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Matrizes anteriores e PPCs oficiais")
                                .font(CampusTheme.font(size: 14, weight: .bold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            Text(
                                entryRefs.isEmpty
                                    ? "Links oficiais do curso na UFOP"
                                    : (entryRefs.count == 1
                                        ? "1 referência oficial para consulta"
                                        : "\(entryRefs.count) referências oficiais para consulta")
                            )
                            .font(CampusTheme.font(size: 11, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        }
                        Spacer()
                        if !isLegacyMismatch {
                            CampusAccordionChevronCapsule(
                                isExpanded: expanded,
                                reduceMotion: appearance.accessibility.reduceMotion
                            )
                        }
                    }
                    .frame(minHeight: appearance.accessibility.minTouchHeight)
                }
                .buttonStyle(ChevronCapsuleAccordionButtonStyle())
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(.isHeader)
                .accessibilityValue(expanded ? "Expandido" : "Recolhido")

                if expanded {
                    let matrixUrl = officialLinks?.officialMatrixUrl?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                    let driveUrl = officialLinks?.drivePdfUrl?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                    let minTouch = appearance.accessibility.minTouchHeight
                    let accessibleAccent = CampusTheme.accessibleTextColor(accent, scheme: colorScheme, accent: appearance.accentColor)

                    VStack(alignment: .leading, spacing: 8) {
                        ForEach(entryRefs) { ref in
                            legacyReferenceRow(ref, accent: accent, highContrast: highContrast)
                        }

                        if !matrixUrl.isEmpty || !driveUrl.isEmpty {
                            HStack(spacing: 8) {
                                if !matrixUrl.isEmpty {
                                    Button {
                                        openExternalUrl(matrixUrl)
                                    } label: {
                                        Label("Portal oficial UFOP", systemImage: "safari")
                                            .font(CampusTheme.font(size: 12, weight: .bold))
                                            .lineLimit(1)
                                            .foregroundStyle(accessibleAccent)
                                            .padding(.horizontal, 10)
                                            .frame(maxWidth: .infinity, minHeight: minTouch)
                                            .liquidGlassCapsule(selected: false, accent: accent, interactive: true, highContrast: highContrast)
                                    }
                                    .buttonStyle(.plain)
                                    .minimumTouchTarget(minTouch)
                                }

                                if !driveUrl.isEmpty {
                                    Button {
                                        openExternalUrl(driveUrl)
                                    } label: {
                                        Label("PDF matriz 2026.2", systemImage: "doc.text")
                                            .font(CampusTheme.font(size: 12, weight: .bold))
                                            .lineLimit(1)
                                            .foregroundStyle(accessibleAccent)
                                            .padding(.horizontal, 10)
                                            .frame(maxWidth: .infinity, minHeight: minTouch)
                                            .liquidGlassCapsule(selected: false, accent: accent, interactive: true, highContrast: highContrast)
                                    }
                                    .buttonStyle(.plain)
                                    .minimumTouchTarget(minTouch)
                                }
                            }
                        }
                    }
                }
            }
            .padding(14)
            .liquidGlassCard(cornerRadius: CampusTheme.cardCornerRadius, tint: isLegacyMismatch ? CampusSemanticColors.warningVivid(for: colorScheme) : accent, highContrast: highContrast)
        }
    }

    private func legacyReferenceRow(
        _ ref: UfopLegacyReference,
        accent: Color,
        highContrast: Bool
    ) -> some View {
        let minTouch = appearance.accessibility.minTouchHeight
        let accessibleAccent = CampusTheme.accessibleTextColor(accent, scheme: colorScheme, accent: appearance.accentColor)

        return VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top, spacing: 8) {
                Text(ref.versionTitle)
                    .font(CampusTheme.font(size: 13, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                Spacer(minLength: 6)
                if !ref.accessType.isEmpty {
                    Text(ref.accessType)
                        .font(CampusTheme.font(size: 10, weight: .bold))
                        .foregroundStyle(accessibleAccent)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(Capsule().fill(accent.opacity(0.14)))
                }
            }

            if !ref.entryRuleSummary.isEmpty {
                Text(ref.entryRuleSummary)
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }

            Button {
                openExternalUrl(ref.url)
            } label: {
                Label("Abrir oficial", systemImage: "arrow.up.right.square")
                    .font(CampusTheme.font(size: 12, weight: .bold))
                    .foregroundStyle(accessibleAccent)
                    .padding(.horizontal, 12)
                    .frame(maxWidth: .infinity, minHeight: minTouch)
                    .background(
                        Capsule(style: .continuous)
                            .fill(CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                    )
                    .overlay {
                        if highContrast {
                            Capsule(style: .continuous)
                                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                        }
                    }
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
        }
        .padding(12)
        .background(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
        )
        .overlay {
            if highContrast {
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
            }
        }
    }

    private func creAndSimulatorCard(report: AcademicCreReport, accent: Color, highContrast: Bool) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Rendimento (CRE)")
                        .font(CampusTheme.font(size: 16, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    Text("\(report.completedHours)h / \(report.totalRequiredHours)h integralizadas · \(report.totalApproved) aprov.")
                        .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }

                Spacer()

                Text(String(format: "%.2f", report.overallCre).replacingOccurrences(of: ".", with: ","))
                    .font(CampusTheme.tabularFont(size: 26, weight: .bold))
                    .foregroundStyle(accent)
            }

            HStack(spacing: 10) {
                Button {
                    showTranscriptPicker = true
                } label: {
                    Label("Importar Histórico (PDF)", systemImage: "doc.text")
                        .font(CampusTheme.font(size: 13, weight: .semibold))
                        .foregroundStyle(accent)
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(appearance.accentColor.surface2(for: colorScheme))
                        )
                }
                .buttonStyle(.plain)

                Button {
                    simulatedExtras.append(
                        SimulatedExtraSubject(
                            name: "Simulada \(simulatedExtras.count + 1)",
                            ch: newSimCh,
                            grade: newSimGrade
                        )
                    )
                } label: {
                    Label("+ Simular nota", systemImage: "slider.horizontal.3")
                        .font(CampusTheme.font(size: 13, weight: .semibold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(accent, scheme: colorScheme))
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(appearance.accentColor.surface2(for: colorScheme))
                        )
                }
                .buttonStyle(.plain)
            }

            if !simulatedExtras.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(simulatedExtras) { sim in
                        HStack {
                            Text("\(sim.name) · \(sim.ch)h · Nota \(String(format: "%.1f", sim.grade).replacingOccurrences(of: ".", with: ","))")
                                .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                            Spacer()
                            Button(role: .destructive) {
                                simulatedExtras.removeAll { $0.id == sim.id }
                            } label: {
                                Image(systemName: "trash")
                                    .font(CampusTheme.iconFont(size: 11))
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(RoundedRectangle(cornerRadius: 8).fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast)))
                    }
                }
            }
        }
        .padding(16)
        .liquidGlassCard(tint: accent, highContrast: highContrast)
    }

    private func subjectsListSection(course: UfopCourseCurriculum, accent: Color, highContrast: Bool) -> some View {
        let needle = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let filtered = course.subjects.filter {
            needle.isEmpty || $0.code.lowercased().contains(needle) || $0.name.lowercased().contains(needle)
        }
        let periods = Array(Set(filtered.map(\.period))).sorted { lhs, rhs in
            if lhs == 0 { return false }
            if rhs == 0 { return true }
            return lhs < rhs
        }

        let enrolledCodes = Set(store.filteredDisciplines.map { $0.code.uppercased() })
        let approvedCodes = Set(store.transcriptEntries.filter { ["AP", "AE", "DE", "DJ"].contains($0.status) }.map { $0.code.uppercased() })
        let officialLinks = UfopCurriculumCatalog.officialLinks(for: course.code)
        let courseLegacyRefs = UfopCurriculumCatalog.legacyReferences(for: course.code)

        return VStack(alignment: .leading, spacing: 12) {
            if course.subjects.isEmpty {
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 8) {
                        Image(systemName: "info.circle.fill")
                            .foregroundStyle(CampusSemanticColors.warningVivid(for: colorScheme))
                        Text("Resumo 2026.2 · Detalhamento PDF pendente na fonte pública")
                            .font(CampusTheme.font(size: 14, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    }

                    Text("As cargas horárias totais de \(course.name) já estão sincronizadas (\(course.chTotal)h totais). Você pode consultar a matriz completa diretamente nas páginas oficiais da UFOP.")
                        .font(CampusTheme.font(size: 12))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                    if let matrixUrl = officialLinks?.officialMatrixUrl, !matrixUrl.isEmpty {
                        Button {
                            openExternalUrl(matrixUrl)
                        } label: {
                            Label("Abrir matriz oficial no navegador", systemImage: "safari")
                                .font(CampusTheme.font(size: 13, weight: .bold))
                                .foregroundStyle(appearance.accentColor.onPrimary(for: colorScheme))
                                .frame(maxWidth: .infinity, minHeight: 44)
                                .liquidGlassCapsule(selected: true, accent: accent, interactive: true, highContrast: highContrast)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(appearance.accessibility.minTouchHeight)
                    }

                    if let driveUrl = officialLinks?.drivePdfUrl, !driveUrl.isEmpty {
                        Button {
                            openExternalUrl(driveUrl)
                        } label: {
                            Label("Abrir PDF oficial", systemImage: "doc.text")
                                .font(CampusTheme.font(size: 13, weight: .bold))
                                .foregroundStyle(accent)
                                .frame(maxWidth: .infinity, minHeight: 44)
                                .liquidGlassCapsule(selected: false, accent: accent, highContrast: highContrast)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(appearance.accessibility.minTouchHeight)
                    }

                    ForEach(courseLegacyRefs) { ref in
                        legacyReferenceRow(ref, accent: accent, highContrast: highContrast)
                    }
                }
                .padding(16)
                .liquidGlassCard(tint: accent, highContrast: highContrast)
            } else {
                let reduceMotion = appearance.accessibility.reduceMotion
                let minTouch = appearance.accessibility.minTouchHeight
                let isSearching = !needle.isEmpty

                VStack(spacing: 10) {
                    HStack(spacing: 8) {
                        Image(systemName: "magnifyingglass")
                            .font(CampusTheme.iconFont(size: 15, weight: .regular))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        TextField("Buscar código, nome ou departamento...", text: $searchQuery)
                            .font(CampusTheme.font(size: 14))
                        if !searchQuery.isEmpty {
                            Button {
                                searchQuery = ""
                            } label: {
                                Image(systemName: "xmark")
                                    .font(CampusTheme.iconFont(size: 13, weight: .medium))
                                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                            }
                            .buttonStyle(.plain)
                            .minimumTouchTarget(minTouch)
                        }
                    }
                    .padding(.horizontal, 12)
                    .frame(minHeight: max(46, minTouch))
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                            .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor).opacity(0.65))
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                            .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor), lineWidth: highContrast ? 1.5 : 1)
                    )

                    CampusSegmentedControl(
                        items: MatrixGroupMode.allCases,
                        selectedItem: groupMode,
                        label: { $0.rawValue },
                        onSelect: { groupMode = $0 }
                    )
                }

                let groups: [(key: String, title: String, items: [UfopCurriculumSubject])] = {
                    switch groupMode {
                    case .byPeriod:
                        return periods.map { period in
                            let title = period == 0 ? "Atividades Curriculares" : "\(period)º Período"
                            let items = filtered.filter { $0.period == period }
                            return ("period_\(period)", title, items)
                        }
                    case .byDepartment:
                        let grouped = Dictionary(grouping: filtered) {
                            let dept = $0.departmentCode.trimmingCharacters(in: .whitespacesAndNewlines)
                            return dept.isEmpty ? "UFOP" : dept
                        }
                        return grouped.keys.sorted().map { dept in
                            ("dept_\(dept)", dept, grouped[dept] ?? [])
                        }
                    }
                }()

                ForEach(groups, id: \.key) { group in
                    let defaultOpen = isSearching || group.title.hasPrefix("1º") || group.title.hasPrefix("2º")
                    let isExpanded = expandedGroups.contains(group.key) ? !defaultOpen : defaultOpen
                    let totalHours = group.items.reduce(0) { $0 + $1.chs }

                    CampusGroupedList(spacing: 8) {
                        Button {
                            if expandedGroups.contains(group.key) {
                                expandedGroups.remove(group.key)
                            } else {
                                expandedGroups.insert(group.key)
                            }
                        } label: {
                            HStack(spacing: 10) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(group.title)
                                        .font(CampusTheme.font(size: 15, weight: .bold))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                                    Text("\(group.items.count) componentes · \(totalHours)h")
                                        .font(CampusTheme.tabularFont(size: 12, weight: .regular))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                }
                                Spacer(minLength: 4)
                                CampusAccordionChevronCapsule(isExpanded: isExpanded, reduceMotion: reduceMotion)
                            }
                            .frame(minHeight: minTouch)
                        }
                        .buttonStyle(ChevronCapsuleAccordionButtonStyle())

                        if isExpanded {
                            VStack(alignment: .leading, spacing: 10) {
                                ForEach(group.items) { subject in
                                    let codeUpper = subject.code.uppercased()
                                    let statusInfo: (String, Color) = {
                                        if approvedCodes.contains(codeUpper) {
                                            return ("✓ Aprovada", CampusSemanticColors.success(for: colorScheme))
                                        }
                                        if enrolledCodes.contains(codeUpper) {
                                            return ("● Cursando", CampusSemanticColors.info(for: colorScheme))
                                        }
                                        return ("Pendente", CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                    }()
                                    let deptKey = CampusStore.departmentColorKey(for: subject.departmentId.isEmpty ? subject.departmentCode : subject.departmentId)
                                    let deptDotColor = CampusTheme.departmentColor(for: deptKey)

                                    HStack(alignment: .center, spacing: 10) {
                                        VStack(alignment: .leading, spacing: 2) {
                                            HStack(spacing: 6) {
                                                Circle()
                                                    .fill(deptDotColor)
                                                    .frame(width: 6, height: 6)
                                                Text("\(subject.code) · \(subject.chs)h")
                                                    .font(CampusTheme.tabularFont(size: 11.5, weight: .semibold))
                                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                            }
                                            Text(subject.name)
                                                .font(CampusTheme.font(size: 14, weight: .semibold))
                                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                                .lineLimit(2)
                                            if !subject.prerequisites.isEmpty {
                                                Text("Pré-req.: \(subject.prerequisites.joined(separator: ", "))")
                                                    .font(CampusTheme.font(size: 11))
                                                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                                            }
                                        }

                                        Spacer(minLength: 6)

                                        Text(statusInfo.0)
                                            .font(CampusTheme.font(size: 12, weight: .semibold))
                                            .foregroundStyle(statusInfo.1)
                                            .lineLimit(1)
                                    }
                                    .padding(.vertical, 3)
                                }
                            }
                            .padding(.top, 2)
                        }
                    }
                }
            }
        }
    }
}

// MARK: - Seletor de Curso em 2 Etapas (Curso -> Currículo se houver mais de 1)

private struct CurriculumCoursePickerSheet: View {
    let selectedCourseCode: String
    let selectedCurriculumVersion: String
    let registrationNumber: String
    let earliestTranscriptSemester: String?
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    let onSelect: (UfopCourseCurriculum, UfopCourseCurriculum) -> Void
    let onClose: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @Environment(CampusAppearanceController.self) private var appearance

    @State private var searchQuery: String = ""
    @State private var pendingCourseForVersionStep: UfopCourseCurriculum? = nil

    private var filteredCourses: [UfopCourseCurriculum] {
        let needle = searchQuery
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
            .lowercased()
        let courses = UfopCurriculumCatalog.allCourses
        guard !needle.isEmpty else { return courses }
        return courses.filter { course in
            let haystack = "\(course.code) \(course.name) \(course.campus) \(course.degree)"
                .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
                .lowercased()
            return haystack.contains(needle)
        }
    }

    private func formatVersionLabel(_ version: UfopCourseCurriculum) -> String {
        let trimmed = version.curriculumVersion.trimmingCharacters(in: .whitespacesAndNewlines)
        let base = trimmed.isEmpty ? "\(version.effectiveFromYear)/\(version.effectiveFromSemester)" : trimmed
        return base
            .replacingOccurrences(of: "\\bcurr[ií]culo\\b", with: "Currículo", options: [.regularExpression, .caseInsensitive])
            .replacingOccurrences(of: "\\bvers[aã]o\\b", with: "Versão", options: [.regularExpression, .caseInsensitive])
    }

    var body: some View {
        let accessibleAccent = CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor)

        NavigationStack {
            Group {
                if let chosenCourse = pendingCourseForVersionStep {
                    let versions = UfopCurriculumCatalog.courseVersions(for: chosenCourse)
                    let recommended = UfopCurriculumCatalog.resolveCourseForStudent(
                        baseCourse: chosenCourse,
                        registrationNumber: registrationNumber,
                        earliestTranscriptSemester: earliestTranscriptSemester
                    )

                    ScrollView(.vertical, showsIndicators: false) {
                        VStack(alignment: .leading, spacing: 12) {
                            VStack(alignment: .leading, spacing: 4) {
                                Text("ETAPA 2 DE 2 · SELECIONE O CURRÍCULO")
                                    .font(CampusTheme.font(size: 10.5, weight: .bold))
                                    .tracking(0.8)
                                    .foregroundStyle(accessibleAccent)

                                Text(chosenCourse.name)
                                    .font(CampusTheme.font(size: 17, weight: .bold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                                Text("\(chosenCourse.campus) · \(chosenCourse.degree) · \(versions.count) currículos disponíveis")
                                    .font(CampusTheme.font(size: 12, weight: .medium))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            }
                            .padding(.bottom, 4)

                            ForEach(versions, id: \.curriculumVersion) { version in
                                let isCurrent = chosenCourse.code == selectedCourseCode
                                    && version.curriculumVersion == selectedCurriculumVersion
                                let isRecommended = version.curriculumVersion == recommended.curriculumVersion

                                Button {
                                    onSelect(chosenCourse, version)
                                } label: {
                                    HStack(spacing: 12) {
                                        VStack(alignment: .leading, spacing: 4) {
                                            HStack(spacing: 6) {
                                                Text(formatVersionLabel(version))
                                                    .font(CampusTheme.tabularFont(size: 14.5, weight: .bold))
                                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                                                if isRecommended {
                                                    Text("Recomendado")
                                                        .font(CampusTheme.font(size: 10, weight: .bold))
                                                        .foregroundStyle(onPrimaryAccent)
                                                        .padding(.horizontal, 7)
                                                        .padding(.vertical, 2)
                                                        .background(Capsule(style: .continuous).fill(primaryAccent))
                                                }
                                            }

                                            Text("Vigência a partir de \(version.effectiveFromYear).\(version.effectiveFromSemester) · \(version.chTotal)h totais")
                                                .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                        }

                                        Spacer(minLength: 8)

                                        Image(systemName: isCurrent ? "checkmark.circle.fill" : "chevron.right")
                                            .font(CampusTheme.iconFont(size: isCurrent ? 18 : 13, weight: .bold))
                                            .foregroundStyle(isCurrent ? accessibleAccent : CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                                            .accessibilityHidden(true)
                                    }
                                    .padding(14)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .liquidGlassCard(cornerRadius: 16, tint: isCurrent ? primaryAccent : nil, highContrast: highContrast)
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                            }
                        }
                        .padding(20)
                        .campusReadableWidth(720)
                    }
                    .navigationTitle("Selecionar currículo")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Cursos") {
                                withAnimation(.snappy) {
                                    pendingCourseForVersionStep = nil
                                }
                            }
                        }
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Fechar", action: onClose)
                        }
                    }
                } else {
                    List {
                        if filteredCourses.isEmpty {
                            ContentUnavailableView(
                                "Nenhum curso encontrado",
                                systemImage: "magnifyingglass",
                                description: Text("Busque pelo nome, sigla ou campus do curso.")
                            )
                        } else {
                            ForEach(filteredCourses) { course in
                                let versions = UfopCurriculumCatalog.courseVersions(for: course)
                                let isSelected = course.code == selectedCourseCode

                                Button {
                                    if versions.count > 1 {
                                        withAnimation(.snappy) {
                                            pendingCourseForVersionStep = course
                                        }
                                    } else {
                                        let single = versions.first ?? course
                                        onSelect(course, single)
                                    }
                                } label: {
                                    HStack(spacing: 12) {
                                        VStack(alignment: .leading, spacing: 3) {
                                            Text(course.name)
                                                .font(CampusTheme.font(size: 14.5, weight: .bold))
                                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                                .lineLimit(2)

                                            HStack(spacing: 6) {
                                                Text("\(course.campus) · \(course.chTotal)h")
                                                    .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                                                if versions.count > 1 {
                                                    Text("\(versions.count) currículos")
                                                        .font(CampusTheme.tabularFont(size: 10.5, weight: .bold))
                                                        .foregroundStyle(accessibleAccent)
                                                        .padding(.horizontal, 7)
                                                        .padding(.vertical, 2)
                                                        .background(Capsule(style: .continuous).fill(primaryAccent.opacity(0.14)))
                                                }
                                            }
                                        }

                                        Spacer(minLength: 8)

                                        if versions.count > 1 {
                                            Image(systemName: "chevron.right")
                                                .font(CampusTheme.iconFont(size: 12, weight: .bold))
                                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                                                .accessibilityHidden(true)
                                        } else if isSelected {
                                            Image(systemName: "checkmark.circle.fill")
                                                .font(CampusTheme.iconFont(size: 18, weight: .bold))
                                                .foregroundStyle(accessibleAccent)
                                                .accessibilityHidden(true)
                                        }
                                    }
                                    .padding(.vertical, 4)
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                            }
                        }
                    }
                    .navigationTitle("Trocar curso (\(UfopCurriculumCatalog.allCourses.count))")
                    .navigationBarTitleDisplayMode(.inline)
                    .searchable(
                        text: $searchQuery,
                        placement: .navigationBarDrawer(displayMode: .always),
                        prompt: "Buscar curso ou campus..."
                    )
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Fechar", action: onClose)
                        }
                    }
                }
            }
        }
    }
}
