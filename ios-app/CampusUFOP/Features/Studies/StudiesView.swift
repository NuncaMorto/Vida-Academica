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

    @State private var fallbackSelectedSegment: StudiesSegment = .subjects
    @State private var isAddAssessmentSheetPresented: Bool = false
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
    private var reduceMotion: Bool { appearance?.accessibility.reduceMotion ?? false }
    private var boldBoost: Bool { appearance?.accessibility.boldTextBoost ?? false }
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

    private var headerSubtitle: String {
        switch selectedSegment {
        case .subjects:
            return "Semestre \(disciplinesViewModel.semesterFilter)"
        case .activities:
            return "\(store.pendingAssessmentsCount) pendentes · \(store.completedAssessmentsCount) concluídas"
        case .timetable:
            if let friendId = store.selectedFriendScheduleId,
               let friend = store.friendSchedules.first(where: { $0.id == friendId }) {
                return "Grade de \(friend.friendName) · \(friend.semester)"
            }
            return "Semestre \(store.selectedSemesterFilter)"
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
            Button {
                disciplinesViewModel.openAddCourseSheet()
            } label: {
                Image(systemName: "plus")
                    .font(CampusTheme.iconFont(size: 18, weight: .bold))
                    .foregroundStyle(resolvedAccent.textOnHighlightSurface(for: colorScheme))
                    .frame(width: 44, height: 44)
                    .background(Circle().fill(resolvedAccent.surface2(for: colorScheme)))
                    .overlay(Circle().strokeBorder(hc ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : .clear, lineWidth: 1.5))
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel("Adicionar nova disciplina")

        case .activities:
            Button {
                isAddAssessmentSheetPresented = true
            } label: {
                Image(systemName: "plus")
                    .font(CampusTheme.iconFont(size: 18, weight: .bold))
                    .foregroundStyle(resolvedAccent.textOnHighlightSurface(for: colorScheme))
                    .frame(width: 44, height: 44)
                    .background(Circle().fill(resolvedAccent.surface2(for: colorScheme)))
                    .overlay(Circle().strokeBorder(hc ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : .clear, lineWidth: 1.5))
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel("Adicionar avaliação ou prazo")

        case .timetable:
            EmptyView()
        }
    }

    private var segmentPickerBar: some View {
        let itemHeight = max(48, minTouch)
        return HStack(spacing: segmentSpacing) {
            ForEach(segments) { segment in
                let isDisplayed = displayedSegment == segment
                let isSelected = selectedSegment == segment
                Button {
                    selectSegment(segment)
                } label: {
                    HStack(spacing: CampusSpacing.xs + 2) {
                        Image(systemName: segment.systemImage)
                            .font(CampusTheme.iconFont(size: 12, weight: isDisplayed ? .bold : .semibold))
                            .scaleEffect(isDisplayed && !reduceMotion ? 1.06 : 1.0)
                            .animation(reduceMotion ? nil : .spring(response: 0.30, dampingFraction: 0.80), value: isDisplayed)
                        Text(segment.rawValue)
                            .font(CampusTheme.font(size: 13, weight: isDisplayed ? .bold : .semibold, boldBoost: boldBoost))
                            .lineLimit(1)
                    }
                    .foregroundStyle(
                        isDisplayed
                            ? onPrimaryAccent
                            : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: resolvedAccent)
                    )
                    .frame(maxWidth: .infinity, minHeight: itemHeight)
                    .contentShape(Capsule(style: .continuous))
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .campusHoverLift()
                .accessibilityLabel("Seção \(segment.rawValue)")
                .accessibilityAddTraits(isSelected ? [.isSelected] : [])
            }
        }
        .background {
            segmentSelectionPill
        }
        .simultaneousGesture(segmentScrubGesture)
        .padding(CampusSpacing.xs)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.chip, style: .continuous)
                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: resolvedAccent))
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.chip, style: .continuous)
                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: hc), lineWidth: hc ? 2 : 1)
        )
        .frame(maxWidth: isRegular ? 520 : .infinity, alignment: .leading)
        .accessibilityElement(children: .contain)
    }

    private var segmentSelectionPill: some View {
        GeometryReader { geo in
            let count = max(segments.count, 1)
            let totalSpacing = segmentSpacing * CGFloat(max(count - 1, 0))
            let slotWidth = max(1, (geo.size.width - totalSpacing) / CGFloat(count))
            let step = slotWidth + segmentSpacing
            let visualIndex = layoutDirection == .rightToLeft
                ? (CGFloat(count - 1) - activeFractionalIndex)
                : activeFractionalIndex
            let centerX = slotWidth / 2 + visualIndex * step

            Capsule(style: .continuous)
                .fill(primaryAccent)
                .frame(width: slotWidth, height: geo.size.height)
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
