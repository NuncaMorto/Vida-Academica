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

public struct MainTabView: View {
    @Environment(CampusStore.self) private var store
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @Binding private var externalSelectedTab: CampusTab
    @State private var fallbackSelectedTab: CampusTab = .today
    private let usesExternalBinding: Bool

    @State private var agendaViewModel: AgendaViewModel?
    @State private var disciplinesViewModel: DisciplinesViewModel?
    @State private var mapBridge: CampusMapBridge?
    @State private var notificationScheduler = CampusNotificationScheduler.shared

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
                            .allowsHitTesting(false)
                            .ignoresSafeArea(edges: .bottom)
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    }

                    FloatingCampusTabBarView(
                        selectedTab: activeTabBinding,
                        accent: accent,
                        onPrimary: onPrimary,
                        studentName: studentName,
                        highContrast: hc,
                        reduceMotion: reduceMotion,
                        minTouch: minTouch,
                        onBeforeSelectMap: {
                            _ = ensureMapBridge()
                        }
                    )
                    .padding(.horizontal, 16)
                    .padding(.bottom, 8)
                }
                .ignoresSafeArea(.keyboard, edges: .bottom)
            }
        }
        .tint(accent)
        .background(keyboardShortcutsLayer)
        .onAppear {
            ensureCoreViewModels()
            if activeTabBinding.wrappedValue == .campus {
                _ = ensureMapBridge()
            }
            if let pendingMap = notificationScheduler.pendingMapFocusRequest {
                openMeetingInMap(pendingMap)
                notificationScheduler.pendingMapFocusRequest = .none
            }
            applyPendingNotificationTab()
        }
        .onChange(of: activeTabBinding.wrappedValue) { _, newTab in
            if newTab == .campus {
                _ = ensureMapBridge()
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
        switch tab {
        case .today:
            AgendaView(
                viewModel: agendaViewModel ?? AgendaViewModel(store: store),
                onOpenLocationInMap: openMeetingInMap,
                onOpenUrgentDeadlines: openUrgentDeadlinesInStudies
            )
        case .studies:
            StudiesView(
                disciplinesViewModel: disciplinesViewModel ?? DisciplinesViewModel(store: store),
                onOpenLocationInMap: openMeetingInMap
            )
        case .course:
            CourseHubView()
        case .profile:
            ProfileView()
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

    private func ensureCoreViewModels() {
        if agendaViewModel == nil {
            agendaViewModel = AgendaViewModel(store: store)
        }
        if disciplinesViewModel == nil {
            disciplinesViewModel = DisciplinesViewModel(store: store)
        }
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
