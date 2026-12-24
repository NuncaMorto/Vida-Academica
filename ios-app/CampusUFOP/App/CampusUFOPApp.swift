import SwiftUI

@main
public struct CampusUFOPApp: App {
    @State private var store = CampusStore()
    @State private var appearance = CampusAppearanceController()
    @State private var lockManager = AppLockManager()

    public init() {}

    public var body: some Scene {
        WindowGroup {
            CampusRootCoordinatorView(
                store: store,
                appearance: appearance,
                lockManager: lockManager
            )
            .environment(store)
            .environment(appearance)
            .environment(lockManager)
            .preferredColorScheme(appearance.resolvedColorScheme)
        }
    }
}

private struct CampusRootCoordinatorView: View {
    @Bindable var store: CampusStore
    @Bindable var appearance: CampusAppearanceController
    @Bindable var lockManager: AppLockManager

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.scenePhase) private var scenePhase

    @State private var selectedTab: CampusTab = .today
    @State private var isReleaseNotesPresented: Bool = false
    @State private var pendingIncomingGrade: IncomingGradePreview?
    @State private var incomingGradeError: String?
    @State private var surveyController = CommunitySurveyController.shared
    @State private var updateManager = AppUpdateManager.shared
    @State private var activeSurveySheetId: String? = nil

    private var canPresentIncomingGrade: Bool {
        (!lockManager.isLockEnabled || lockManager.isUnlocked) && store.studentProfile.onboardingCompleted
    }

    private var activeSurveySheetBinding: Binding<CommunitySurvey?> {
        Binding(
            get: {
                guard let id = activeSurveySheetId else { return nil }
                return surveyController.surveys.first { $0.id == id }
            },
            set: { next in
                if next == nil {
                    activeSurveySheetId = nil
                }
            }
        )
    }

    private var hasBlockingModalOverlay: Bool {
        !canPresentIncomingGrade ||
            !store.guidedTourCompleted ||
            isReleaseNotesPresented ||
            updateManager.isDetailsSheetPresented ||
            pendingIncomingGrade != nil ||
            incomingGradeError != nil ||
            activeSurveySheetId != nil
    }

    private var incomingGradeSheetBinding: Binding<IncomingGradePreview?> {
        Binding(
            get: { canPresentIncomingGrade ? pendingIncomingGrade : nil },
            set: { newValue in
                if newValue == nil {
                    pendingIncomingGrade = nil
                }
            }
        )
    }

    private var incomingGradeErrorBinding: Binding<Bool> {
        Binding(
            get: { canPresentIncomingGrade && incomingGradeError != nil },
            set: { isPresented in
                if !isPresented {
                    incomingGradeError = nil
                }
            }
        )
    }

    var body: some View {
        let accent = appearance.accentColor.primary(for: colorScheme)

        ZStack {
            if lockManager.isLockEnabled && !lockManager.isUnlocked {
                AppLockOverlayView(lockManager: lockManager)
            } else if !store.studentProfile.onboardingCompleted {
                StudentOnboardingView(
                    store: store,
                    appearance: appearance,
                    lockManager: lockManager
                )
            } else {
                MainTabView(selectedTab: $selectedTab)
                    .overlay {
                        if !store.guidedTourCompleted {
                            GuidedTourOverlayView(
                                selectedTab: $selectedTab,
                                onSelectStudiesSegment: { segment in
                                    store.requestedStudiesSegment = segment
                                }
                            ) {
                                store.guidedTourCompleted = true
                            }
                        }
                    }
                    .onAppear {
                        if store.guidedTourCompleted && store.lastSeenReleaseVersion != CampusReleaseNotesData.currentVersionString {
                            isReleaseNotesPresented = true
                        }
                    }
                    .onChange(of: store.guidedTourCompleted) { _, completed in
                        if completed && store.lastSeenReleaseVersion != CampusReleaseNotesData.currentVersionString {
                            isReleaseNotesPresented = true
                        }
                    }
            }

            if lockManager.isLockEnabled && scenePhase != .active && lockManager.isUnlocked {
                PrivacyBlurOverlayView()
            }
        }
        .overlay(alignment: .top) {
            VStack(spacing: 8) {
                AppUpdateTopNotificationPopupView(
                    state: updateManager.state,
                    visible: !hasBlockingModalOverlay,
                    accentColor: appearance.accentColor,
                    highContrast: appearance.accessibility.highContrastMode,
                    reduceMotion: appearance.accessibility.reduceMotion,
                    minTouch: appearance.accessibility.minTouchHeight,
                    onOpenDetails: {
                        updateManager.openUpdateDetails()
                    },
                    onDismiss: {
                        updateManager.dismissBannerForCurrentRelease()
                    }
                )

                SurveyTopNotificationPopupView(
                    survey: surveyController.homeBannerSurvey,
                    pendingCount: surveyController.activeUnansweredSurveys.count,
                    visible: !hasBlockingModalOverlay && !updateManager.state.isTopBannerVisible,
                    accentColor: appearance.accentColor,
                    highContrast: appearance.accessibility.highContrastMode,
                    reduceMotion: appearance.accessibility.reduceMotion,
                    minTouch: appearance.accessibility.minTouchHeight,
                    onRespond: { survey in
                        activeSurveySheetId = survey.id
                    },
                    onDismiss: { survey in
                        surveyController.dismissHomeBanner(surveyId: survey.id)
                    }
                )
            }
            .padding(.horizontal, 14)
            .padding(.top, 8)
        }
        .tint(accent)
        .modifier(AccessibilityRootModifier(accessibility: appearance.accessibility))
        .onAppear {
            if appearance.attendanceIndicatorStyle != store.attendanceIndicatorStyle {
                appearance.attendanceIndicatorStyle = store.attendanceIndicatorStyle
            }
            CampusNotificationScheduler.shared.attach(store: store)
            CampusNotificationScheduler.shared.rescheduleAll(from: store)
        }
        .task(priority: .utility) {
            await Task.detached(priority: .utility) {
                _ = UfopCurriculumCatalog.allCourses
                _ = UfopRoomAllocationCatalog.shared
            }.value
            _ = store.applyRoomAllocationCatalog()
            store.syncSharedWidgetSnapshot()
            try? await Task.sleep(nanoseconds: 1_400_000_000)
            await updateManager.checkForUpdates(force: false)
        }
        .task(id: "\(store.studentProfile.onboardingCompleted)_\(store.studentProfile.registrationNumber)_\(store.studentProfile.campusName)") {
            guard store.studentProfile.onboardingCompleted else { return }
            await surveyController.refreshIfNeeded(profile: store.studentProfile, force: false)
        }
        .onOpenURL { url in
            handleIncomingUrl(url)
        }
        .onChange(of: scenePhase) { _, newPhase in
            if newPhase == .active {
                Task {
                    await updateManager.checkForUpdates(force: false)
                    if store.studentProfile.onboardingCompleted {
                        await surveyController.refreshIfNeeded(profile: store.studentProfile, force: false)
                    }
                }
            } else if newPhase == .background {
                store.persistEncryptedState()
                store.flush()
                appearance.reloadWidgetTimelines()
                lockManager.lockNowIfEnabled()
            }
        }
        .sheet(isPresented: $updateManager.isDetailsSheetPresented) {
            AppUpdateDetailsSheetView(
                state: updateManager.state,
                accentColor: appearance.accentColor,
                highContrast: appearance.accessibility.highContrastMode,
                minTouch: appearance.accessibility.minTouchHeight,
                onDismiss: {
                    updateManager.closeUpdateDetails()
                },
                onDismissForRelease: {
                    updateManager.dismissBannerForCurrentRelease()
                },
                onRetryCheck: {
                    Task {
                        await updateManager.checkForUpdates(force: true)
                    }
                }
            )
            .presentationDetents([.medium, .large])
            .presentationCornerRadius(28)
        }
        .sheet(item: activeSurveySheetBinding) { activeSurvey in
            SurveyParticipationSheetView(
                survey: activeSurvey,
                studentProfile: store.studentProfile,
                accentColor: appearance.accentColor,
                highContrast: appearance.accessibility.highContrastMode,
                minTouch: appearance.accessibility.minTouchHeight,
                onDismiss: {
                    activeSurveySheetId = nil
                },
                onRequestCompleteRa: {
                    activeSurveySheetId = nil
                    selectedTab = .profile
                }
            )
            .presentationDetents([.large])
            .presentationCornerRadius(28)
        }
        .sheet(isPresented: $isReleaseNotesPresented, onDismiss: {
            store.lastSeenReleaseVersion = CampusReleaseNotesData.currentVersionString
        }) {
            ReleaseNotesSheetView {
                store.lastSeenReleaseVersion = CampusReleaseNotesData.currentVersionString
                isReleaseNotesPresented = false
            }
            .presentationDetents([.large])
            .presentationCornerRadius(28)
        }
        .sheet(item: incomingGradeSheetBinding) { preview in
            IncomingGradeConfirmSheetView(
                preview: preview,
                onConfirm: {
                    let imported = store.importFriendSchedule(from: preview)
                    store.selectedFriendScheduleId = imported.id
                    pendingIncomingGrade = nil
                    store.requestedStudiesSegment = .timetable
                    store.requestedTimetablePresentation = true
                    selectedTab = .studies
                },
                onCancel: {
                    pendingIncomingGrade = nil
                }
            )
        }
        .alert("Não foi possível ler a grade", isPresented: incomingGradeErrorBinding) {
            Button("OK", role: .cancel) {
                incomingGradeError = nil
            }
        } message: {
            Text(incomingGradeError ?? "Arquivo .ufopgrade inválido.")
        }
    }

    private func handleIncomingUrl(_ url: URL) {
        let scheme = url.scheme?.lowercased()
        if scheme == "vidaacademica" || scheme == "ufop" {
            let route = (url.host ?? url.path.replacingOccurrences(of: "/", with: ""))
                .trimmingCharacters(in: .whitespacesAndNewlines)
                .lowercased()
            switch route {
            case "agenda", "aulas", "today", "hoje":
                selectedTab = .today
                return
            case "activities", "atividades", "prazos":
                store.requestedStudiesSegment = .activities
                selectedTab = .studies
                return
            case "disciplines", "disciplinas", "studies", "estudos", "subjects", "materias":
                store.requestedStudiesSegment = .subjects
                selectedTab = .studies
                return
            case "timetable", "grade":
                store.requestedStudiesSegment = .timetable
                store.requestedTimetablePresentation = true
                selectedTab = .studies
                return
            case "map", "mapa", "campus":
                if let comps = URLComponents(url: url, resolvingAgainstBaseURL: false),
                   let items = comps.queryItems {
                    let courseCode = items.first(where: { $0.name == "courseCode" })?.value ?? ""
                    let section = items.first(where: { $0.name == "section" })?.value ?? ""
                    let weekday = UInt32(Int(items.first(where: { $0.name == "weekday" })?.value ?? "1") ?? 1)
                    let startTime = items.first(where: { $0.name == "startTime" })?.value ?? ""
                    let building = items.first(where: { $0.name == "building" })?.value ?? ""
                    if !courseCode.isEmpty || !building.isEmpty {
                        CampusNotificationScheduler.shared.pendingMapFocusRequest = CampusMapMeetingRequest(
                            courseCode: courseCode,
                            section: section,
                            weekday: weekday,
                            startTime: startTime,
                            fallbackBuildingRaw: building
                        )
                        CampusNotificationScheduler.shared.pendingMapFocusNonce += 1
                        return
                    }
                }
                selectedTab = .campus
                return
            case "course", "curso":
                selectedTab = .course
                return
            case "profile", "perfil":
                selectedTab = .profile
                return
            default:
                break
            }
        }
        do {
            let rawText: String
            if url.isFileURL {
                rawText = try UfopGradeCodec.readFileSafely(from: url)
            } else {
                rawText = url.absoluteString
            }
            let label = url.lastPathComponent.isEmpty ? "Arquivo .ufopgrade" : url.lastPathComponent
            let preview = try UfopGradeCodec.parseAndValidatePreview(rawText, sourceLabel: label)
            pendingIncomingGrade = preview
            incomingGradeError = nil
        } catch {
            incomingGradeError = error.localizedDescription
        }
    }
}

private struct AccessibilityRootModifier: ViewModifier {
    let accessibility: CampusAccessibilitySettings

    @ViewBuilder
    func body(content: Content) -> some View {
        let base = content
            .environment(\.legibilityWeight, accessibility.boldTextBoost ? .bold : nil)
        if let overrideSize = accessibility.dynamicTypeOverride {
            base.dynamicTypeSize(overrideSize)
        } else {
            base
        }
    }
}
