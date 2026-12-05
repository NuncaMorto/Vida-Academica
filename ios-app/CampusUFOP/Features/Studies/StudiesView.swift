import SwiftUI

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

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var selectedSegment: StudiesSegment = .subjects
    @State private var isAddAssessmentSheetPresented: Bool = false

    public init(
        disciplinesViewModel: DisciplinesViewModel,
        onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)? = nil
    ) {
        self.disciplinesViewModel = disciplinesViewModel
        self.onOpenLocationInMap = onOpenLocationInMap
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
            return "Grade semanal · Semestre \(store.selectedSemesterFilter)"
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
        HStack(spacing: CampusSpacing.xs) {
            ForEach(StudiesSegment.allCases) { segment in
                let isSelected = selectedSegment == segment
                Button {
                    applySegmentChange {
                        selectedSegment = segment
                    }
                } label: {
                    HStack(spacing: CampusSpacing.xs + 2) {
                        Image(systemName: segment.systemImage)
                            .font(CampusTheme.iconFont(size: 12, weight: isSelected ? .bold : .semibold))
                        Text(segment.rawValue)
                            .font(CampusTheme.font(size: 13, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                            .lineLimit(1)
                    }
                    .foregroundStyle(
                        isSelected
                            ? onPrimaryAccent
                            : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: resolvedAccent)
                    )
                    .frame(maxWidth: .infinity, minHeight: max(40, minTouch - 4))
                    .liquidGlassCapsule(
                        selected: isSelected,
                        accent: primaryAccent,
                        interactive: true,
                        highContrast: hc
                    )
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .campusHoverLift()
                .accessibilityLabel(segment.rawValue)
                .accessibilityAddTraits(isSelected ? [.isSelected] : [])
            }
        }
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
    }

    // MARK: - Segment Content

    @ViewBuilder
    private var segmentContentView: some View {
        switch selectedSegment {
        case .subjects:
            DisciplinesView(
                viewModel: disciplinesViewModel,
                onOpenLocationInMap: onOpenLocationInMap,
                isEmbeddedInStudies: true
            )
        case .activities:
            ActivitiesView(
                isEmbeddedInStudies: true,
                externalAddAssessmentPresented: $isAddAssessmentSheetPresented
            )
        case .timetable:
            TimetableGridView(
                store: store,
                onOpenLocationInMap: onOpenLocationInMap,
                isEmbeddedInStudies: true,
                onClose: {}
            )
        }
    }

    // MARK: - Helpers

    private func consumeNavigationRequests() {
        if let requestedSegment = store.requestedStudiesSegment {
            store.requestedStudiesSegment = nil
            applySegmentChange {
                selectedSegment = requestedSegment
            }
        }
        if store.requestedTimetablePresentation {
            store.requestedTimetablePresentation = false
            applySegmentChange {
                selectedSegment = .timetable
            }
        }
    }

    private func applySegmentChange(_ updates: () -> Void) {
        if reduceMotion {
            updates()
        } else {
            withAnimation(.spring(response: 0.28, dampingFraction: 0.85)) {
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
