import SwiftUI
import UniformTypeIdentifiers

// MARK: - Welcome (Step 0) + 4-Step Student Onboarding Overlay

public struct StudentOnboardingView: View {
    @Bindable public var store: CampusStore
    @Bindable public var appearance: CampusAppearanceController
    @Bindable public var lockManager: AppLockManager
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    // Etapa 0 = Tela Inicial Minimalista (#04); Etapas 1..4 = Configuração Inicial
    @State private var step: Int = 0

    // Passo 1: PDF Atestado & Feedback flutuante (#07)
    @State private var showCertificatePicker: Bool = false
    @State private var importedCourses: [DisciplineSummaryCard] = []
    @State private var toastMessage: OnboardingToastMessage?

    // Passo 1: Dados acadêmicos
    @State private var manualName: String = ""
    @State private var manualRegistration: String = ""
    @State private var manualCourseName: String = ""
    @State private var manualCampus: String = "Ouro Preto"

    // Backup (.ufopbackup) acionado na Tela Inicial (#04)
    @State private var showBackupPicker: Bool = false
    @State private var pendingBackupBundle: String?
    @State private var backupPassword: String = ""
    @State private var showBackupPasswordPrompt: Bool = false

    // Passo 2: Planos de ensino por disciplina
    @State private var showSyllabusPicker: Bool = false
    @State private var syllabusTargetCourse: DisciplineSummaryCard?
    @State private var syllabusReportsByCourseId: [String: SyllabusImportReport] = [:]

    public init(store: CampusStore, appearance: CampusAppearanceController, lockManager: AppLockManager) {
        self.store = store
        self.appearance = appearance
        self.lockManager = lockManager
    }

    private var effectiveReduceMotion: Bool {
        systemReduceMotion || appearance.accessibility.reduceMotion
    }

    public var body: some View {
        let accent = appearance.accentColor.primary(for: colorScheme)
        let hc = appearance.accessibility.highContrastMode
        let minTouch = appearance.accessibility.minTouchHeight

        ZStack {
            if step == 0 {
                WelcomeStepView(
                    accentColor: appearance.accentColor,
                    highContrast: hc,
                    boldBoost: appearance.accessibility.boldTextBoost,
                    minTouchHeight: minTouch,
                    onStartRegistration: {
                        transitionStep(to: 1)
                    },
                    onImportBackup: {
                        toastMessage = nil
                        showBackupPicker = true
                    }
                )
                .transition(effectiveReduceMotion ? .opacity : .opacity.combined(with: .scale(scale: 0.98)))
            } else {
                ZStack {
                    LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

                    VStack(spacing: 0) {
                        OnboardingStepHeaderBar(
                            step: step,
                            accent: accent,
                            highContrast: hc,
                            minTouchHeight: minTouch,
                            onBack: {
                                transitionStep(to: max(0, step - 1))
                            }
                        )
                        .padding(.horizontal, 20)
                        .padding(.top, 12)
                        .padding(.bottom, 8)

                        ScrollView(.vertical, showsIndicators: false) {
                            VStack(alignment: .leading, spacing: 18) {
                                switch step {
                                case 1:
                                    OnboardingStep1View(
                                        store: store,
                                        appearance: appearance,
                                        manualName: $manualName,
                                        manualRegistration: $manualRegistration,
                                        manualCourseName: $manualCourseName,
                                        manualCampus: $manualCampus,
                                        importedCourses: importedCourses,
                                        accent: accent,
                                        highContrast: hc,
                                        onSelectCertificate: {
                                            toastMessage = nil
                                            showCertificatePicker = true
                                        },
                                        onContinueToSyllabi: {
                                            applyManualProfileFields()
                                            transitionStep(to: 2)
                                        },
                                        onSaveManualAndContinue: {
                                            applyManualProfileFields()
                                            importedCourses = []
                                            transitionStep(to: 3)
                                        }
                                    )
                                case 2:
                                    OnboardingStep2View(
                                        courses: importedCourses.isEmpty ? store.filteredDisciplines : importedCourses,
                                        syllabusReportsByCourseId: syllabusReportsByCourseId,
                                        minTouchHeight: minTouch,
                                        accent: accent,
                                        onPrimaryAccent: appearance.accentColor.onPrimary(for: colorScheme),
                                        highContrast: hc,
                                        onSendSyllabus: { disc in
                                            syllabusTargetCourse = disc
                                            showSyllabusPicker = true
                                        },
                                        onContinue: {
                                            transitionStep(to: 3)
                                        }
                                    )
                                case 3:
                                    OnboardingStep3View(
                                        appearance: appearance,
                                        accent: accent,
                                        highContrast: hc,
                                        onConfigureAccessibility: {
                                            transitionStep(to: 4)
                                        },
                                        onFinish: {
                                            finishOnboarding()
                                        }
                                    )
                                default:
                                    OnboardingStep4View(
                                        appearance: appearance,
                                        accent: accent,
                                        highContrast: hc,
                                        onFinish: {
                                            finishOnboarding()
                                        }
                                    )
                                }
                            }
                            .padding(.horizontal, 20)
                            .padding(.top, 8)
                            .padding(.bottom, 32)
                        }
                    }
                }
                .transition(effectiveReduceMotion ? .opacity : .move(edge: .trailing).combined(with: .opacity))
            }
        }
        .overlay(alignment: .top) {
            // #07: Pop-up/toast flutuante rápido (sem deslocar o formulário)
            if let toast = toastMessage {
                OnboardingFloatingToastView(
                    toast: toast,
                    accentColor: appearance.accentColor,
                    highContrast: hc,
                    minTouchHeight: minTouch,
                    onDismiss: {
                        dismissToast()
                    }
                )
                .padding(.horizontal, 16)
                .padding(.top, 10)
                .transition(
                    effectiveReduceMotion
                        ? .opacity
                        : .move(edge: .top).combined(with: .opacity)
                )
            }
        }
        .animation(effectiveReduceMotion ? nil : .spring(response: 0.34, dampingFraction: 0.86), value: toastMessage?.id)
        .task(id: toastMessage?.id) {
            guard let currentId = toastMessage?.id else { return }
            try? await Task.sleep(nanoseconds: 4_000_000_000)
            guard !Task.isCancelled else { return }
            if toastMessage?.id == currentId {
                dismissToast()
            }
        }
        .fileImporter(
            isPresented: $showCertificatePicker,
            allowedContentTypes: [.pdf],
            allowsMultipleSelection: false
        ) { result in
            handleCertificateSelection(result)
        }
        .fileImporter(
            isPresented: $showSyllabusPicker,
            allowedContentTypes: [.pdf],
            allowsMultipleSelection: false
        ) { result in
            handleSyllabusSelection(result)
        }
        .fileImporter(
            isPresented: $showBackupPicker,
            allowedContentTypes: [.plainText, .data],
            allowsMultipleSelection: false
        ) { result in
            handleBackupFileSelection(result)
        }
        .alert("Senha do backup criptografado", isPresented: $showBackupPasswordPrompt) {
            SecureField("Senha do arquivo .ufopbackup", text: $backupPassword)
            Button("Restaurar") {
                restorePendingBackup()
            }
            Button("Cancelar", role: .cancel) {
                pendingBackupBundle = nil
                backupPassword = ""
            }
        } message: {
            Text("Informe a senha usada quando o backup foi criado.")
        }
    }

    // MARK: Navigation & Toast Helpers

    private func transitionStep(to next: Int) {
        if effectiveReduceMotion {
            step = next
        } else {
            withAnimation(.snappy) {
                step = next
            }
        }
    }

    private func showToast(text: String, isError: Bool) {
        let next = OnboardingToastMessage(text: text, isError: isError)
        if effectiveReduceMotion {
            toastMessage = next
        } else {
            withAnimation(.spring(response: 0.34, dampingFraction: 0.86)) {
                toastMessage = next
            }
        }
    }

    private func dismissToast() {
        if effectiveReduceMotion {
            toastMessage = nil
        } else {
            withAnimation(.easeOut(duration: 0.20)) {
                toastMessage = nil
            }
        }
    }

    private func applyManualProfileFields() {
        let trimmedName = manualName.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedReg = manualRegistration.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedCourse = manualCourseName.trimmingCharacters(in: .whitespacesAndNewlines)
        if !trimmedName.isEmpty {
            store.studentProfile.fullName = trimmedName
        }
        if !trimmedReg.isEmpty {
            store.studentProfile.registrationNumber = trimmedReg
        }
        if !trimmedCourse.isEmpty {
            store.studentProfile.courseName = trimmedCourse
        }
        store.studentProfile.campusName = manualCampus
        _ = store.setActiveCampus(campusId: manualCampus)
    }

    // MARK: Handlers

    private func finishOnboarding() {
        store.studentProfile.onboardingCompleted = true
        store.guidedTourCompleted = false
        store.persistEncryptedState()
    }

    private func handleCertificateSelection(_ result: Result<[URL], Error>) {
        do {
            guard let url = try result.get().first else { return }
            let rawText = try SecurePdfProcessor.extractTextAndDeleteTemp(from: url)
            let parsed = try UfopPdfParsers.parseEnrollmentCertificate(text: rawText)
            let created = store.applyCertificateImport(parsed, completeOnboarding: false)
            importedCourses = created
            if !parsed.studentName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                manualName = parsed.studentName
            }
            if !parsed.registrationNumber.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                manualRegistration = parsed.registrationNumber
            }
            if !parsed.courseName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                manualCourseName = parsed.courseName
            }
            if !parsed.campusName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                manualCampus = normalizedCampusOption(from: parsed.campusName)
            }
            showToast(
                text: "Atestado importado: \(created.count) disciplina(s) de \(parsed.semester).",
                isError: false
            )
        } catch {
            showToast(text: error.localizedDescription, isError: true)
        }
    }

    private func handleSyllabusSelection(_ result: Result<[URL], Error>) {
        guard let target = syllabusTargetCourse else { return }
        do {
            guard let url = try result.get().first else { return }
            let rawText = try SecurePdfProcessor.extractTextAndDeleteTemp(from: url)
            let report = UfopPdfParsers.parseSyllabus(
                text: rawText,
                targetCourseCode: target.code,
                targetCourseName: target.name,
                semester: target.semester
            )
            if report.matchedCourse {
                _ = store.applySyllabusImport(report, forCourseId: target.id)
                if let refreshed = store.disciplines.first(where: { $0.id == target.id }),
                   let idx = importedCourses.firstIndex(where: { $0.id == target.id }) {
                    importedCourses[idx] = refreshed
                }
            }
            syllabusReportsByCourseId[target.id] = report
        } catch {
            syllabusReportsByCourseId[target.id] = SyllabusImportReport(
                matchedCourse: false,
                matchedCourseCode: nil,
                matchedCourseTitle: nil,
                extractedProfessor: "",
                hasGradeDistribution: false,
                hasAssessmentDates: false,
                parsedAssessments: [],
                warningMessage: nil,
                errorMessage: error.localizedDescription
            )
        }
    }

    private func handleBackupFileSelection(_ result: Result<[URL], Error>) {
        do {
            guard let url = try result.get().first else { return }
            let accessed = url.startAccessingSecurityScopedResource()
            defer { if accessed { url.stopAccessingSecurityScopedResource() } }
            pendingBackupBundle = try String(contentsOf: url, encoding: .utf8)
            showBackupPasswordPrompt = true
        } catch {
            showToast(text: "Não foi possível ler o arquivo de backup.", isError: true)
        }
    }

    private func restorePendingBackup() {
        guard let bundle = pendingBackupBundle else { return }
        do {
            _ = try store.importEncryptedBackup(bundle, password: backupPassword)
            appearance.attendanceIndicatorStyle = store.attendanceIndicatorStyle
            pendingBackupBundle = nil
            backupPassword = ""
        } catch {
            showToast(text: error.localizedDescription, isError: true)
        }
    }

    private func normalizedCampusOption(from rawCampus: String) -> String {
        let lower = rawCampus.lowercased()
        if lower.contains("monlevade") || lower.contains("icea") {
            return "João Monlevade"
        }
        if lower.contains("mariana") || lower.contains("ichs") || lower.contains("icsa") {
            return "Mariana"
        }
        return "Ouro Preto"
    }
}
