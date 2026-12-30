import SwiftUI
#if os(iOS)
import UIKit
#endif

// MARK: - Pilar 2: Estudos (Matérias + Atividades + Grade Semanal)

public enum StudiesSegment: String, CaseIterable, Identifiable, Hashable, Sendable {
    case subjects = "Matérias"
    case activities = "Atividades"
    case timetable = "Grade"

    public var id: String { rawValue }

    public var systemImage: String {
        switch self {
        case .subjects: return "books.vertical"
        case .activities: return "checklist"
        case .timetable: return "tablecells"
        }
    }
}

public struct StudiesView: View {
    @Bindable public var disciplinesViewModel: DisciplinesViewModel
    public let onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)?

    private var externalSelectedSegment: Binding<StudiesSegment>?
    private var disciplinesSearchQuery: Binding<String>?
    private var disciplinesScrollAnchor: Binding<String?>?
    private var activitiesSelectedTypes: Binding<Set<String>>?
    private var activitiesOnlyCompleted: Binding<Bool>?
    private var activitiesSelectedDiscipline: Binding<String>?
    private var activitiesScrollAnchor: Binding<String?>?

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    @State private var fallbackSelectedSegment: StudiesSegment = .subjects
    @State private var isAddAssessmentSheetPresented: Bool = false
    @State private var isShareTimetableSheetPresented: Bool = false
    @State private var isDraggingSegment: Bool = false
    @State private var dragFractionIndex: CGFloat?
    @State private var hoveredSegment: StudiesSegment?
    @State private var segmentTrackSize: CGSize = .zero
    @State private var isSegmentTransitionForward: Bool = true

    private let segmentSpacing: CGFloat = CampusSpacing.xs

    public init(
        disciplinesViewModel: DisciplinesViewModel,
        onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)? = nil,
        selectedSegment: Binding<StudiesSegment>? = nil,
        disciplinesSearchQuery: Binding<String>? = nil,
        disciplinesScrollAnchor: Binding<String?>? = nil,
        activitiesSelectedTypes: Binding<Set<String>>? = nil,
        activitiesOnlyCompleted: Binding<Bool>? = nil,
        activitiesSelectedDiscipline: Binding<String>? = nil,
        activitiesScrollAnchor: Binding<String?>? = nil
    ) {
        self.disciplinesViewModel = disciplinesViewModel
        self.onOpenLocationInMap = onOpenLocationInMap
        self.externalSelectedSegment = selectedSegment
        self.disciplinesSearchQuery = disciplinesSearchQuery
        self.disciplinesScrollAnchor = disciplinesScrollAnchor
        self.activitiesSelectedTypes = activitiesSelectedTypes
        self.activitiesOnlyCompleted = activitiesOnlyCompleted
        self.activitiesSelectedDiscipline = activitiesSelectedDiscipline
        self.activitiesScrollAnchor = activitiesScrollAnchor
    }

    private var selectedSegmentBinding: Binding<StudiesSegment> {
        externalSelectedSegment ?? $fallbackSelectedSegment
    }

    private var selectedSegment: StudiesSegment {
        selectedSegmentBinding.wrappedValue
    }

    private var store: CampusStore { disciplinesViewModel.store }
    private var resolvedAccent: CampusAccentColor { appearance?.accentColor ?? .red }
    private var primaryAccent: Color { resolvedAccent.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { resolvedAccent.onPrimary(for: colorScheme) }
    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var reduceMotion: Bool { systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false) }
    private var boldBoost: Bool { appearance?.accessibility.boldTextBoost ?? false }
    private var largeTouchTargets: Bool { appearance?.accessibility.largeTouchTargets ?? false }
    private var minTouch: CGFloat { appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget }
    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var segments: [StudiesSegment] { StudiesSegment.allCases }
    private var displayedSegment: StudiesSegment {
        isDraggingSegment ? (hoveredSegment ?? selectedSegment) : selectedSegment
    }
    private var selectedSegmentIndex: Int {
        segments.firstIndex(of: selectedSegment) ?? 0
    }
    private var activeFractionalIndex: CGFloat {
        if isDraggingSegment, let dragFractionIndex {
            return dragFractionIndex
        }
        return CGFloat(selectedSegmentIndex)
    }

    private var activeSemesterLabel: String {
        let sem = store.selectedSemesterFilter.trimmingCharacters(in: .whitespacesAndNewlines)
        return sem.isEmpty ? "2026.2" : sem
    }

    private var headerSubtitle: String {
        switch selectedSegment {
        case .subjects:
            let sem = disciplinesViewModel.semesterFilter.trimmingCharacters(in: .whitespacesAndNewlines)
            let resolvedSem = sem.isEmpty ? "2026.2" : sem
            let count = disciplinesViewModel.disciplines.count
            switch count {
            case 0: return "\(resolvedSem) · Matérias"
            case 1: return "\(resolvedSem) · 1 matéria"
            default: return "\(resolvedSem) · \(count) matérias"
            }
        case .activities:
            let pending = store.pendingAssessmentsCount
            return pending == 1
                ? "\(activeSemesterLabel) · 1 prazo pendente"
                : "\(activeSemesterLabel) · \(pending) prazos pendentes"
        case .timetable:
            if let friendId = store.selectedFriendScheduleId,
               let friend = store.friendSchedules.first(where: { $0.id == friendId }) {
                return "Grade de \(friend.friendName) · \(friend.semester)"
            }
            let count = disciplinesViewModel.disciplines.count
            switch count {
            case 0: return "\(activeSemesterLabel) · Grade semanal"
            case 1: return "\(activeSemesterLabel) · 1 matéria"
            default: return "\(activeSemesterLabel) · \(count) matérias"
            }
        }
    }

    public var body: some View {
        ZStack {
            LiquidGlassBackdrop(accent: resolvedAccent, highContrast: hc)

            VStack(alignment: .leading, spacing: CampusSpacing.md) {
                VStack(alignment: .leading, spacing: CampusSpacing.md) {
                    headerSection
                    segmentPickerBar
                }
                .guidedTourTarget(.studiesHeader)
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.lg)

                segmentContentView
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
        .onAppear {
            consumeNavigationRequests()
        }
        .onChange(of: store.requestedStudiesSegment) { _, _ in
            consumeNavigationRequests()
        }
        .onChange(of: store.requestedTimetablePresentation) { _, _ in
            consumeNavigationRequests()
        }
    }

    // MARK: - Header & Segmented Selector

    private var headerSection: some View {
        CampusPageHeader(
            title: "Estudos",
            subtitle: headerSubtitle
        ) {
            headerTrailingAction
        }
    }

    @ViewBuilder
    private var headerTrailingAction: some View {
        switch selectedSegment {
        case .subjects:
            CampusHeaderIconAction(
                systemImage: "plus",
                accessibilityLabel: "Adicionar disciplina"
            ) {
                disciplinesViewModel.openAddCourseSheet()
            }

        case .activities:
            CampusHeaderIconAction(
                systemImage: "plus",
                accessibilityLabel: "Novo prazo"
            ) {
                isAddAssessmentSheetPresented = true
            }

        case .timetable:
            CampusHeaderIconAction(
                systemImage: "square.and.arrow.up",
                accessibilityLabel: "Compartilhar grade"
            ) {
                isShareTimetableSheetPresented = true
            }
        }
    }

    private var segmentPickerBar: some View {
        let visualPillHeight: CGFloat = largeTouchTargets ? max(48, minTouch) : 38
        let trackFill = hc
            ? CampusTheme.secondarySurface(for: colorScheme, highContrast: true, accent: resolvedAccent)
            : resolvedAccent.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.82 : 0.72)
        let activeText = resolvedAccent.highlight(for: colorScheme)
        let inactiveText = CampusTheme.secondaryText(for: colorScheme, highContrast: hc)

        return HStack(spacing: segmentSpacing) {
            ForEach(segments) { segment in
                let isDisplayed = displayedSegment == segment
                let isSelected = selectedSegment == segment
                Button {
                    selectSegment(segment)
                } label: {
                    Text(segment.rawValue)
                        .font(CampusTheme.font(size: 14, weight: isDisplayed ? .semibold : .medium, boldBoost: boldBoost))
                        .foregroundStyle(isDisplayed ? activeText : inactiveText)
                        .lineLimit(1)
                        .minimumScaleFactor(0.85)
                        .frame(maxWidth: .infinity, minHeight: visualPillHeight)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .campusHoverLift()
                .accessibilityLabel("Seção \(segment.rawValue)")
                .accessibilityAddTraits(isSelected ? [.isButton, .isSelected] : .isButton)
            }
        }
        .background {
            segmentSelectionPill(visualHeight: visualPillHeight)
        }
        .simultaneousGesture(segmentScrubGesture)
        .padding(CampusSpacing.xs)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                .fill(trackFill)
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                .strokeBorder(
                    hc
                        ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: resolvedAccent)
                        : resolvedAccent.outlineVariant(for: colorScheme).opacity(0.45),
                    lineWidth: hc ? 1.5 : 1
                )
        )
        .frame(maxWidth: isRegular ? 520 : .infinity, alignment: .leading)
        .accessibilityElement(children: .contain)
    }

    private func segmentSelectionPill(visualHeight: CGFloat) -> some View {
        let pillFill = CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: resolvedAccent)
        let innerRadius: CGFloat = 8

        return GeometryReader { geo in
            let count = max(segments.count, 1)
            let totalSpacing = segmentSpacing * CGFloat(max(count - 1, 0))
            let slotWidth = max(1, (geo.size.width - totalSpacing) / CGFloat(count))
            let step = slotWidth + segmentSpacing
            let visualIndex = layoutDirection == .rightToLeft
                ? (CGFloat(count - 1) - activeFractionalIndex)
                : activeFractionalIndex
            let centerX = slotWidth / 2 + visualIndex * step

            RoundedRectangle(cornerRadius: innerRadius, style: .continuous)
                .fill(pillFill)
                .overlay(
                    RoundedRectangle(cornerRadius: innerRadius, style: .continuous)
                        .strokeBorder(
                            hc
                                ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: resolvedAccent)
                                : (colorScheme == .dark
                                    ? resolvedAccent.outlineVariant(for: colorScheme).opacity(0.65)
                                    : Color.clear),
                            lineWidth: hc ? 1.5 : 1
                        )
                )
                .shadow(
                    color: (colorScheme != .dark && !hc) ? CampusTheme.cardShadow(for: colorScheme) : .clear,
                    radius: 2,
                    x: 0,
                    y: 1
                )
                .frame(width: slotWidth, height: min(visualHeight, geo.size.height))
                .scaleEffect(isDraggingSegment && !reduceMotion ? 1.04 : 1.0)
                .position(x: centerX, y: geo.size.height / 2)
                .animation(
                    isDraggingSegment || reduceMotion
                        ? nil
                        : .spring(response: 0.30, dampingFraction: 0.80),
                    value: activeFractionalIndex
                )
                .animation(
                    reduceMotion ? nil : .spring(response: 0.22, dampingFraction: 0.78),
                    value: isDraggingSegment
                )
                .onAppear {
                    segmentTrackSize = geo.size
                }
                .onChange(of: geo.size) { _, newSize in
                    segmentTrackSize = newSize
                }
        }
        .allowsHitTesting(false)
    }

    private var segmentScrubGesture: some Gesture {
        DragGesture(minimumDistance: 6, coordinateSpace: .local)
            .onChanged { value in
                guard let fraction = fractionalSegmentIndex(for: value.location) else { return }
                let targetSegment = segment(forFraction: fraction)

                if !isDraggingSegment {
                    isDraggingSegment = true
                }
                dragFractionIndex = fraction

                if hoveredSegment != targetSegment {
                    let shouldFireHaptic = hoveredSegment != nil || targetSegment != selectedSegment
                    hoveredSegment = targetSegment
                    if shouldFireHaptic {
                        triggerSegmentSelectionHaptic()
                    }
                }
            }
            .onEnded { value in
                let targetSegment: StudiesSegment
                if let fraction = fractionalSegmentIndex(for: value.location) {
                    targetSegment = segment(forFraction: fraction)
                } else {
                    targetSegment = hoveredSegment ?? selectedSegment
                }

                isDraggingSegment = false
                dragFractionIndex = nil
                hoveredSegment = nil
                selectSegment(targetSegment)
            }
    }

    private func fractionalSegmentIndex(for location: CGPoint) -> CGFloat? {
        let count = segments.count
        guard count > 0 else { return nil }
        let maxIndex = CGFloat(count - 1)
        let width = segmentTrackSize.width
        guard width > 0 else { return nil }
        let totalSpacing = segmentSpacing * maxIndex
        let slotWidth = max(1, (width - totalSpacing) / CGFloat(count))
        let step = slotWidth + segmentSpacing
        let rawFromLeft = (location.x - slotWidth / 2) / step
        let clampedFromLeft = min(max(rawFromLeft, 0), maxIndex)
        return layoutDirection == .rightToLeft
            ? (maxIndex - clampedFromLeft)
            : clampedFromLeft
    }

    private func segment(forFraction fraction: CGFloat) -> StudiesSegment {
        let index = min(max(Int(fraction.rounded()), 0), max(segments.count - 1, 0))
        return segments[index]
    }

    private func triggerSegmentSelectionHaptic() {
        #if os(iOS)
        UISelectionFeedbackGenerator().selectionChanged()
        #endif
    }

    private func selectSegment(_ segment: StudiesSegment) {
        let currentIdx = segments.firstIndex(of: selectedSegment) ?? 0
        let targetIdx = segments.firstIndex(of: segment) ?? 0
        isSegmentTransitionForward = targetIdx >= currentIdx
        isShareTimetableSheetPresented = false
        applySegmentChange {
            selectedSegmentBinding.wrappedValue = segment
        }
    }

    // MARK: - Segment Content

    @ViewBuilder
    private var segmentContentView: some View {
        let segmentTransition = CampusMotion.directionalSegmentTransition(
            forward: isSegmentTransitionForward,
            reduceMotion: reduceMotion
        )
        ZStack(alignment: .topLeading) {
            switch selectedSegment {
            case .subjects:
                DisciplinesView(
                    viewModel: disciplinesViewModel,
                    onOpenLocationInMap: onOpenLocationInMap,
                    isEmbeddedInStudies: true,
                    searchQuery: disciplinesSearchQuery,
                    scrollAnchor: disciplinesScrollAnchor
                )
                .id(StudiesSegment.subjects)
                .transition(segmentTransition)
            case .activities:
                ActivitiesView(
                    isEmbeddedInStudies: true,
                    externalAddAssessmentPresented: $isAddAssessmentSheetPresented,
                    selectedTypes: activitiesSelectedTypes,
                    onlyCompleted: activitiesOnlyCompleted,
                    selectedDisciplineFilter: activitiesSelectedDiscipline,
                    scrollAnchor: activitiesScrollAnchor
                )
                .id(StudiesSegment.activities)
                .transition(segmentTransition)
            case .timetable:
                TimetableGridView(
                    store: store,
                    onOpenLocationInMap: onOpenLocationInMap,
                    isEmbeddedInStudies: true,
                    externalSharePresented: $isShareTimetableSheetPresented,
                    onClose: {}
                )
                .id(StudiesSegment.timetable)
                .transition(segmentTransition)
            }
        }
        .clipped()
    }

    // MARK: - Helpers

    private func consumeNavigationRequests() {
        if let requestedSegment = store.requestedStudiesSegment {
            store.requestedStudiesSegment = nil
            applySegmentChange {
                selectedSegmentBinding.wrappedValue = requestedSegment
            }
        }
        if store.requestedTimetablePresentation {
            store.requestedTimetablePresentation = false
            applySegmentChange {
                selectedSegmentBinding.wrappedValue = .timetable
            }
        }
    }

    private func applySegmentChange(_ updates: () -> Void) {
        if reduceMotion {
            updates()
        } else {
            withAnimation(.spring(response: 0.30, dampingFraction: 0.80)) {
                updates()
            }
        }
    }
}

#Preview("StudiesView") {
    let store = CampusStore()
    StudiesView(disciplinesViewModel: DisciplinesViewModel(store: store))
        .environment(store)
        .environment(CampusAppearanceController())
}
