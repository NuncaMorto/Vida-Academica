import SwiftUI

public enum CampusTab: Hashable, CaseIterable, Sendable {
    case today
    case studies
    case campus
    case course
    case profile

    public static let primaryTabs: [CampusTab] = [.today, .studies, .campus, .course, .profile]

    public var title: String {
        switch self {
        case .today: return "Hoje"
        case .studies: return "Estudos"
        case .campus: return "Campus"
        case .course: return "Curso"
        case .profile: return "Perfil"
        }
    }

    public var systemImage: String {
        switch self {
        case .today: return "calendar"
        case .studies: return "books.vertical"
        case .campus: return "map"
        case .course: return "graduationcap"
        case .profile: return "person.crop.circle"
        }
    }

    public var selectedSystemImage: String {
        switch self {
        case .today: return "calendar"
        case .studies: return "books.vertical.fill"
        case .campus: return "map.fill"
        case .course: return "graduationcap.fill"
        case .profile: return "person.crop.circle.fill"
        }
    }
}

@MainActor
@Observable
public final class TabSessionState {
    public var agendaScrollAnchor: String? = nil
    public var studiesSelectedSegment: StudiesSegment = .subjects
    public var disciplinesSearchQuery: String = ""
    public var disciplinesScrollAnchor: String? = nil
    public var activitiesSelectedTypes: Set<String> = []
    public var activitiesOnlyCompleted: Bool = false
    public var activitiesSelectedDiscipline: String = "Todas as disciplinas"
    public var activitiesScrollAnchor: String? = nil
    public var courseRoutes: [CourseHubRoute] = []
    public var courseScrollAnchor: String? = nil
    public var prewarmedCourseSnapshot: CourseHubPrewarmedSnapshot? = nil
    public var profileRoutes: [ProfileRoute] = []
    public var profileScrollAnchor: String? = nil

    @ObservationIgnored
    private var cachedStoreId: ObjectIdentifier?
    @ObservationIgnored
    private var cachedAgendaVm: AgendaViewModel?
    @ObservationIgnored
    private var cachedDisciplinesVm: DisciplinesViewModel?

    public init() {}

    public func agendaViewModel(for store: CampusStore) -> AgendaViewModel {
        let storeId = ObjectIdentifier(store)
        if cachedStoreId == storeId, let existing = cachedAgendaVm {
            return existing
        }
        cachedStoreId = storeId
        let created = AgendaViewModel(store: store)
        cachedAgendaVm = created
        cachedDisciplinesVm = DisciplinesViewModel(store: store)
        return created
    }

    public func disciplinesViewModel(for store: CampusStore) -> DisciplinesViewModel {
        let storeId = ObjectIdentifier(store)
        if cachedStoreId == storeId, let existing = cachedDisciplinesVm {
            return existing
        }
        cachedStoreId = storeId
        cachedAgendaVm = AgendaViewModel(store: store)
        let created = DisciplinesViewModel(store: store)
        cachedDisciplinesVm = created
        return created
    }

    public func resetSessionState() {
        agendaScrollAnchor = nil
        studiesSelectedSegment = .subjects
        disciplinesSearchQuery = ""
        disciplinesScrollAnchor = nil
        activitiesSelectedTypes = []
        activitiesOnlyCompleted = false
        activitiesSelectedDiscipline = "Todas as disciplinas"
        activitiesScrollAnchor = nil
        courseRoutes = []
        courseScrollAnchor = nil
        prewarmedCourseSnapshot = nil
        profileRoutes = []
        profileScrollAnchor = nil
    }
}

public struct MainTabView: View {
    @Environment(CampusStore.self) private var store
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.scenePhase) private var scenePhase

    @Binding private var externalSelectedTab: CampusTab
    @State private var fallbackSelectedTab: CampusTab = .today
    private let usesExternalBinding: Bool

    @State private var tabSession = TabSessionState()
    @State private var mapBridge: CampusMapBridge?
    @State private var notificationScheduler = CampusNotificationScheduler.shared
    @State private var updateManager = AppUpdateManager.shared
    @State private var surveyController = CommunitySurveyController.shared

    public init() {
        self._externalSelectedTab = .constant(.today)
        self.usesExternalBinding = false
    }

    public init(selectedTab: Binding<CampusTab>) {
        self._externalSelectedTab = selectedTab
        self.usesExternalBinding = true
    }

    private var activeTabBinding: Binding<CampusTab> {
        usesExternalBinding ? $externalSelectedTab : $fallbackSelectedTab
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var reduceMotion: Bool {
        appearance?.accessibility.reduceMotion ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? 48
    }

    public var body: some View {
        let accentObj = appearance?.accentColor ?? .red
        let accent = accentObj.primary(for: colorScheme)
        let onPrimary = accentObj.onPrimary(for: colorScheme)
        let studentName = store.studentProfile.fullName

        let activeTab = activeTabBinding.wrappedValue
        let isCampusActive = activeTab == .campus
        let isCompactSubViewStacked = horizontalSizeClass != .regular && (
            (activeTab == .course && !tabSession.courseRoutes.isEmpty) ||
            (activeTab == .profile && !tabSession.profileRoutes.isEmpty)
        )

        Group {
            if horizontalSizeClass == .regular {
                ZStack(alignment: .leading) {
                    warmMapLayer(isActive: isCampusActive, accentObj: accentObj)

                    if !isCampusActive {
                        ZStack(alignment: .leading) {
                            LiquidGlassBackdrop(accent: accentObj, highContrast: hc)
                            nonCampusTabContent(for: activeTab)
                                .frame(maxWidth: .infinity, maxHeight: .infinity)
                                .padding(.leading, 96)
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .transition(reduceMotion ? .identity : .opacity)
                        .animation(CampusMotion.fast(reduceMotion), value: activeTab)
                    }

                    FloatingCampusTabBarView(
                        selectedTab: activeTabBinding,
                        accent: accent,
                        onPrimary: onPrimary,
                        studentName: studentName,
                        highContrast: hc,
                        reduceMotion: reduceMotion,
                        minTouch: minTouch,
                        axis: .vertical,
                        hasProfileUpdateBadge: updateManager.hasActionableUpdate,
                        hasProfileSurveysBadge: !surveyController.activeUnansweredSurveys.isEmpty,
                        onBeforeSelectMap: {
                            _ = ensureMapBridge()
                        }
                    )
                    .padding(.leading, 12)
                }
            } else {
                ZStack(alignment: .bottom) {
                    warmMapLayer(isActive: isCampusActive, accentObj: accentObj)

                    if !isCampusActive {
                        ZStack(alignment: .bottom) {
                            CampusTheme.appBackground(for: colorScheme, highContrast: hc, accent: accentObj)
                                .ignoresSafeArea()

                            nonCampusTabContent(for: activeTab)
                                .frame(maxWidth: .infinity, maxHeight: .infinity)

                            LinearGradient(
                                colors: [
                                    .clear,
                                    CampusTheme.appBackground(for: colorScheme, highContrast: hc, accent: accentObj).opacity(0.88),
                                    CampusTheme.appBackground(for: colorScheme, highContrast: hc, accent: accentObj)
                                ],
                                startPoint: .top,
                                endPoint: .bottom
                            )
                            .frame(height: 112)
                            .opacity(isCompactSubViewStacked ? 0 : 1)
                            .allowsHitTesting(false)
                            .ignoresSafeArea(edges: .bottom)
                            .animation(
                                reduceMotion ? nil : .spring(response: 0.28, dampingFraction: 0.86),
                                value: isCompactSubViewStacked
                            )
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .transition(reduceMotion ? .identity : .opacity)
                        .animation(CampusMotion.fast(reduceMotion), value: activeTab)
                    }

                    FloatingCampusTabBarView(
                        selectedTab: activeTabBinding,
                        accent: accent,
                        onPrimary: onPrimary,
                        studentName: studentName,
                        highContrast: hc,
                        reduceMotion: reduceMotion,
                        minTouch: minTouch,
                        hasProfileUpdateBadge: updateManager.hasActionableUpdate,
                        hasProfileSurveysBadge: !surveyController.activeUnansweredSurveys.isEmpty,
                        onBeforeSelectMap: {
                            _ = ensureMapBridge()
                        }
                    )
                    .padding(.horizontal, 16)
                    .padding(.bottom, 8)
                    .opacity(isCompactSubViewStacked ? 0 : 1)
                    .offset(y: isCompactSubViewStacked ? 96 : 0)
                    .allowsHitTesting(!isCompactSubViewStacked)
                    .accessibilityHidden(isCompactSubViewStacked)
                    .animation(
                        reduceMotion ? nil : .spring(response: 0.28, dampingFraction: 0.86),
                        value: isCompactSubViewStacked
                    )
                }
                .ignoresSafeArea(.keyboard, edges: .bottom)
            }
        }
        .tint(accent)
        .background(keyboardShortcutsLayer)
        .onAppear {
            _ = tabSession.agendaViewModel(for: store)
            _ = tabSession.disciplinesViewModel(for: store)
            if activeTabBinding.wrappedValue == .campus {
                let bridge = ensureMapBridge()
                bridge.onMapTabActiveChanged(
                    isActive: true,
                    resetPrefs: store.mapInactivityResetPrefs,
                    defaultCampusId: mappedCampusEngineId(from: store.activeCampus)
                )
            }
            if let pendingMap = notificationScheduler.pendingMapFocusRequest {
                openMeetingInMap(pendingMap)
                notificationScheduler.pendingMapFocusRequest = .none
            }
            applyPendingNotificationTab()
        }
        .task(id: store.studentProfile.onboardingCompleted) {
            guard store.studentProfile.onboardingCompleted else {
                tabSession.resetSessionState()
                return
            }
            await Task.yield()
            prewarmCourseHubSnapshotAsync()
        }
        .onChange(of: activeTabBinding.wrappedValue) { _, newTab in
            let isCampus = newTab == .campus
            if isCampus {
                _ = ensureMapBridge()
            }
            mapBridge?.onMapTabActiveChanged(
                isActive: isCampus,
                resetPrefs: store.mapInactivityResetPrefs,
                defaultCampusId: mappedCampusEngineId(from: store.activeCampus)
            )
        }
        .onChange(of: scenePhase) { _, newPhase in
            switch newPhase {
            case .active:
                mapBridge?.onAppForegroundChanged(
                    isForeground: true,
                    resetPrefs: store.mapInactivityResetPrefs,
                    defaultCampusId: mappedCampusEngineId(from: store.activeCampus)
                )
            case .background:
                mapBridge?.onAppForegroundChanged(
                    isForeground: false,
                    resetPrefs: store.mapInactivityResetPrefs,
                    defaultCampusId: mappedCampusEngineId(from: store.activeCampus)
                )
            case .inactive:
                break
            @unknown default:
                break
            }
        }
        .onChange(of: notificationScheduler.pendingMapFocusNonce) { _, _ in
            if let pendingMap = notificationScheduler.pendingMapFocusRequest {
                openMeetingInMap(pendingMap)
                notificationScheduler.pendingMapFocusRequest = .none
            }
        }
        .onChange(of: notificationScheduler.pendingTargetTabNonce) { _, _ in
            applyPendingNotificationTab()
        }
    }

    private func prewarmCourseHubSnapshotAsync() {
        let key = CourseHubCacheKey(
            courseName: store.studentProfile.courseName,
            registrationNumber: store.studentProfile.registrationNumber,
            campusName: store.studentProfile.campusName,
            transcriptEntries: store.transcriptEntries,
            dynamicGridCompletedByMatrix: store.dynamicGridCompletedByMatrix
        )
        if tabSession.prewarmedCourseSnapshot?.key == key {
            return
        }
        let creReport = store.getAcademicCreReport()
        let completedSnapshot = store.dynamicGridCompletedByMatrix
        Task.detached(priority: .utility) {
            let snapshot = CourseHubView.computeMetricsSnapshot(
                key: key,
                creReport: creReport,
                completedCodesProvider: { matrixId in
                    Set((completedSnapshot[matrixId] ?? []).map { $0.uppercased() })
                }
            )
            await MainActor.run {
                tabSession.prewarmedCourseSnapshot = snapshot
            }
        }
    }

    private func applyPendingNotificationTab() {
        if let tab = notificationScheduler.pendingTargetTab {
            if let segment = notificationScheduler.pendingTargetStudiesSegment {
                store.requestedStudiesSegment = segment
                notificationScheduler.pendingTargetStudiesSegment = .none
            }
            if tab == .campus {
                _ = ensureMapBridge()
            }
            activeTabBinding.wrappedValue = tab
            notificationScheduler.pendingTargetTab = .none
        }
    }

    @ViewBuilder
    private func warmMapLayer(isActive: Bool, accentObj: CampusAccentColor) -> some View {
        if let mapBridge {
            CampusMapScreenView(bridge: mapBridge, isActive: isActive)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .opacity(isActive ? 1 : 0)
                .allowsHitTesting(isActive)
                .accessibilityHidden(!isActive)
        } else if isActive {
            LiquidGlassBackdrop(accent: accentObj, highContrast: hc)
        }
    }

    @ViewBuilder
    private func nonCampusTabContent(for tab: CampusTab) -> some View {
        @Bindable var session = tabSession
        switch tab {
        case .today:
            AgendaView(
                viewModel: tabSession.agendaViewModel(for: store),
                onOpenLocationInMap: openMeetingInMap,
                onOpenUrgentDeadlines: openUrgentDeadlinesInStudies,
                scrollAnchor: $session.agendaScrollAnchor
            )
        case .studies:
            StudiesView(
                disciplinesViewModel: tabSession.disciplinesViewModel(for: store),
                onOpenLocationInMap: openMeetingInMap,
                selectedSegment: $session.studiesSelectedSegment,
                disciplinesSearchQuery: $session.disciplinesSearchQuery,
                disciplinesScrollAnchor: $session.disciplinesScrollAnchor,
                activitiesSelectedTypes: $session.activitiesSelectedTypes,
                activitiesOnlyCompleted: $session.activitiesOnlyCompleted,
                activitiesSelectedDiscipline: $session.activitiesSelectedDiscipline,
                activitiesScrollAnchor: $session.activitiesScrollAnchor
            )
        case .course:
            CourseHubView(
                navigationPath: $session.courseRoutes,
                scrollAnchor: $session.courseScrollAnchor,
                prewarmedSnapshot: tabSession.prewarmedCourseSnapshot,
                onUpdatePrewarmedSnapshot: { tabSession.prewarmedCourseSnapshot = $0 }
            )
        case .profile:
            ProfileView(
                navigationPath: $session.profileRoutes,
                scrollAnchor: $session.profileScrollAnchor
            )
        case .campus:
            EmptyView()
        }
    }

    @ViewBuilder
    private var keyboardShortcutsLayer: some View {
        #if os(iOS)
        VStack(spacing: 0) {
            Button("") { activeTabBinding.wrappedValue = .today }
                .keyboardShortcut("1", modifiers: .command)
            Button("") { activeTabBinding.wrappedValue = .studies }
                .keyboardShortcut("2", modifiers: .command)
            Button("") {
                _ = ensureMapBridge()
                activeTabBinding.wrappedValue = .campus
            }
            .keyboardShortcut("3", modifiers: .command)
            Button("") { activeTabBinding.wrappedValue = .course }
                .keyboardShortcut("4", modifiers: .command)
            Button("") { activeTabBinding.wrappedValue = .profile }
                .keyboardShortcut("5", modifiers: .command)
        }
        .frame(width: 0, height: 0)
        .opacity(0)
        .accessibilityHidden(true)
        #else
        EmptyView()
        #endif
    }

    @discardableResult
    private func ensureMapBridge() -> CampusMapBridge {
        if let existing = mapBridge {
            return existing
        }
        let initialCampusId = mappedCampusEngineId(from: store.activeCampus)
        let bridge = CampusMapBridge(initialCampusId: initialCampusId)
        mapBridge = bridge
        return bridge
    }

    private func mappedCampusEngineId(from campus: UfopCampusInfo) -> String {
        let joined = "\(campus.id) \(campus.name) \(campus.city)".lowercased()
        if joined.contains("icea") || joined.contains("monlevade") {
            return "JM_ICEA"
        }
        if joined.contains("icsa") {
            return "MA_ICSA"
        }
        if joined.contains("ichs") || joined.contains("mariana") {
            return "MA_ICHS"
        }
        return "OP_MC"
    }

    public func openUrgentDeadlinesInStudies() {
        store.requestedStudiesSegment = .activities
        if reduceMotion {
            activeTabBinding.wrappedValue = .studies
        } else {
            withAnimation(.spring(response: 0.30, dampingFraction: 0.84)) {
                activeTabBinding.wrappedValue = .studies
            }
        }
    }

    public func openMeetingInMap(_ request: CampusMapMeetingRequest) {
        let bridge = ensureMapBridge()
        bridge.resolveMeetingAsync(
            courseCode: request.courseCode,
            section: request.section,
            weekday: request.weekday,
            startTime: request.startTime,
            fallbackBuildingRaw: request.fallbackBuildingRaw
        )
        if reduceMotion {
            activeTabBinding.wrappedValue = .campus
        } else {
            withAnimation(.spring(response: 0.30, dampingFraction: 0.84)) {
                activeTabBinding.wrappedValue = .campus
            }
        }
    }
}

#Preview("MainTabView") {
    MainTabView()
        .environment(CampusStore())
        .environment(CampusAppearanceController())
        .environment(AppLockManager())
}
