import SwiftUI

// MARK: - Weekly Timetable Grid Matrix, Legend & Friend Footer Card

internal struct TimetableGridMatrixView: View {
    let store: CampusStore
    let weekdays: [String]
    let timeRanges: [String]
    let slots: [TimetableSlotCell]
    let selectedCellId: String?
    let isHorizontalOrientation: Bool
    let isReducedMode: Bool
    let isRegular: Bool
    let isFriendMode: Bool
    let todayWeekdayShort: String?
    let resolvedAccent: CampusAccentColor
    let highContrast: Bool
    let onSelectCell: (TimetableSlotCell) -> Void
    let onSelectFriendCell: (TimetableSlotCell) -> Void

    init(
        store: CampusStore,
        weekdays: [String],
        timeRanges: [String],
        slots: [TimetableSlotCell],
        selectedCellId: String? = nil,
        isHorizontalOrientation: Bool,
        isReducedMode: Bool,
        isRegular: Bool,
        isFriendMode: Bool,
        todayWeekdayShort: String?,
        resolvedAccent: CampusAccentColor,
        highContrast: Bool,
        onSelectCell: @escaping (TimetableSlotCell) -> Void,
        onSelectFriendCell: @escaping (TimetableSlotCell) -> Void
    ) {
        self.store = store
        self.weekdays = weekdays
        self.timeRanges = timeRanges
        self.slots = slots
        self.selectedCellId = selectedCellId
        self.isHorizontalOrientation = isHorizontalOrientation
        self.isReducedMode = isReducedMode
        self.isRegular = isRegular
        self.isFriendMode = isFriendMode
        self.todayWeekdayShort = todayWeekdayShort
        self.resolvedAccent = resolvedAccent
        self.highContrast = highContrast
        self.onSelectCell = onSelectCell
        self.onSelectFriendCell = onSelectFriendCell
    }

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    private var reduceMotion: Bool {
        (appearance?.accessibility.reduceMotion ?? false) || systemReduceMotion
    }

    private var verticalColWidth: CGFloat {
        if isReducedMode { return isRegular ? 112 : 92 }
        return isRegular ? 136 : 112
    }

    private var horizontalColWidth: CGFloat {
        if isReducedMode { return isRegular ? 120 : 102 }
        return isRegular ? 144 : 124
    }

    private var verticalCellHeight: CGFloat { isReducedMode ? 58 : 74 }
    private var cellSpacing: CGFloat { isReducedMode ? 6 : (isRegular ? 10 : 8) }

    var body: some View {
        if slots.isEmpty {
            emptyTimetableCard
        } else if isHorizontalOrientation {
            horizontalGridCard
        } else {
            verticalGridCard
        }
    }

    // MARK: - Vertical Grid (Option A: clean surface, subtle horizontal time lines, zero gray empty boxes)

    private var verticalGridCard: some View {
        let primary = resolvedAccent.primary(for: colorScheme)
        let highlight = resolvedAccent.highlight(for: colorScheme)
        let lineColor = resolvedAccent.outlineVariant(for: colorScheme).opacity(highContrast ? 0.85 : 0.45)

        return ScrollView(.horizontal, showsIndicators: false) {
            VStack(spacing: 0) {
                HStack(spacing: cellSpacing) {
                    Text("HORA")
                        .font(CampusTheme.font(size: 10, weight: .semibold))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        .frame(width: 58, alignment: .leading)

                    ForEach(weekdays, id: \.self) { day in
                        let isToday = day == todayWeekdayShort
                        VStack(spacing: 3) {
                            Text(day)
                                .font(CampusTheme.font(size: 12, weight: isToday ? .bold : .semibold))
                                .foregroundStyle(
                                    isToday
                                        ? highlight
                                        : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast)
                                )
                            Circle()
                                .fill(isToday ? primary : Color.clear)
                                .frame(width: 4, height: 4)
                                .accessibilityHidden(true)
                        }
                        .frame(width: verticalColWidth, height: 30)
                    }
                }
                .padding(.bottom, 6)

                ForEach(Array(timeRanges.enumerated()), id: \.element) { idx, range in
                    VStack(spacing: 0) {
                        if idx > 0 {
                            Rectangle()
                                .fill(lineColor)
                                .frame(height: highContrast ? 1 : 0.5)
                        }

                        HStack(spacing: cellSpacing) {
                            Text(range.replacingOccurrences(of: "–", with: "\n"))
                                .font(CampusTheme.tabularFont(size: 11, weight: .medium))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                                .frame(width: 58, alignment: .leading)

                            ForEach(weekdays, id: \.self) { day in
                                let match = slots.first { $0.weekdayShort == day && $0.timeRange == range }
                                gridCellView(cell: match, isTodayColumn: day == todayWeekdayShort)
                                    .frame(width: verticalColWidth, height: verticalCellHeight)
                            }
                        }
                        .padding(.vertical, 4)
                    }
                }
            }
            .padding(CampusSpacing.md)
        }
        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: highContrast)
    }

    // MARK: - Horizontal Grid (Weekday rows x Time columns, Option A)

    private var horizontalGridCard: some View {
        let primary = resolvedAccent.primary(for: colorScheme)
        let highlight = resolvedAccent.highlight(for: colorScheme)
        let lineColor = resolvedAccent.outlineVariant(for: colorScheme).opacity(highContrast ? 0.85 : 0.45)

        return ScrollView(.horizontal, showsIndicators: false) {
            VStack(spacing: 0) {
                HStack(spacing: cellSpacing) {
                    Text("DIA")
                        .font(CampusTheme.font(size: 10, weight: .semibold))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        .frame(width: 52, alignment: .leading)

                    ForEach(timeRanges, id: \.self) { range in
                        Text(range)
                            .font(CampusTheme.tabularFont(size: 11, weight: .semibold))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .frame(width: horizontalColWidth, height: 28)
                    }
                }
                .padding(.bottom, 6)

                ForEach(Array(weekdays.enumerated()), id: \.element) { idx, day in
                    let isToday = day == todayWeekdayShort
                    VStack(spacing: 0) {
                        if idx > 0 {
                            Rectangle()
                                .fill(lineColor)
                                .frame(height: highContrast ? 1 : 0.5)
                        }

                        HStack(spacing: cellSpacing) {
                            VStack(spacing: 2) {
                                Text(day)
                                    .font(CampusTheme.font(size: 12, weight: isToday ? .bold : .semibold))
                                    .foregroundStyle(isToday ? highlight : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                if isToday {
                                    Circle()
                                        .fill(primary)
                                        .frame(width: 4, height: 4)
                                        .accessibilityHidden(true)
                                }
                            }
                            .frame(width: 52, height: verticalCellHeight)

                            ForEach(timeRanges, id: \.self) { range in
                                let match = slots.first { $0.weekdayShort == day && $0.timeRange == range }
                                gridCellView(cell: match, isTodayColumn: isToday)
                                    .frame(width: horizontalColWidth, height: verticalCellHeight)
                            }
                        }
                        .padding(.vertical, 4)
                    }
                }
            }
            .padding(CampusSpacing.md)
        }
        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: highContrast)
    }

    @ViewBuilder
    private func gridCellView(cell: TimetableSlotCell?, isTodayColumn: Bool) -> some View {
        if let cell {
            let deptColor = CampusTheme.departmentColor(for: cell.colorKey)
            let primary = resolvedAccent.primary(for: colorScheme)
            let isSelected = cell.id == selectedCellId
            let isEad = isFriendMode
                ? CampusStore.isEadText(cell.roomLabel)
                : store.isCourseEad(cell.disciplineId)
            let roomSub = isEad ? "EAD" : (cell.roomLabel.isEmpty ? "Sem sala" : cell.roomLabel)

            Button {
                if isFriendMode {
                    onSelectFriendCell(cell)
                } else {
                    onSelectCell(cell)
                }
            } label: {
                HStack(spacing: 0) {
                    RoundedRectangle(cornerRadius: 1.5, style: .continuous)
                        .fill(deptColor)
                        .frame(width: 3)
                        .padding(.vertical, 6)
                        .padding(.leading, 5)

                    VStack(alignment: .leading, spacing: 3) {
                        Text(cell.disciplineShortName)
                            .font(CampusTheme.font(size: 12, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: resolvedAccent))
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)

                        Spacer(minLength: 0)

                        Text(roomSub)
                            .font(CampusTheme.font(size: 10, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .lineLimit(1)
                    }
                    .padding(.horizontal, 6)
                    .padding(.vertical, 6)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                }
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(CampusTheme.departmentSoftTint(for: cell.colorKey, scheme: colorScheme).opacity(colorScheme == .dark ? 0.78 : 0.72))
                )
            }
            .buttonStyle(
                TimetableOccupiedCellButtonStyle(
                    primaryColor: primary,
                    isSelected: isSelected,
                    highContrast: highContrast,
                    reduceMotion: reduceMotion
                )
            )
            .campusHoverLift()
            .accessibilityLabel("\(cell.disciplineShortName), \(cell.weekdayShort) \(cell.timeRange), \(roomSub)")
            .accessibilityAddTraits(isSelected ? .isSelected : [])
        } else {
            Color.clear
                .accessibilityHidden(true)
        }
    }

    private var emptyTimetableCard: some View {
        VStack(spacing: 8) {
            Image(systemName: "calendar.badge.exclamationmark")
                .font(CampusTheme.iconFont(size: 28, weight: .light))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))

            Text(isFriendMode ? "Sem horários nesta grade compartilhada" : "Sem horários cadastrados neste filtro")
                .font(CampusTheme.font(size: 15, weight: .bold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

            Text(
                isFriendMode
                    ? "O arquivo importado não possui horários cadastrados para este semestre."
                    : "Adicione horários nas disciplinas ou escolha um modelo de grade acima."
            )
            .font(CampusTheme.font(size: 13))
            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(24)
        .liquidGlassCard(cornerRadius: 20, highContrast: highContrast)
    }
}

private struct TimetableOccupiedCellButtonStyle: ButtonStyle {
    let primaryColor: Color
    let isSelected: Bool
    let highContrast: Bool
    let reduceMotion: Bool

    func makeBody(configuration: Configuration) -> some View {
        let showFocusBorder = isSelected || configuration.isPressed || highContrast
        let borderWidth: CGFloat = isSelected ? 1.5 : (configuration.isPressed ? 1.5 : (highContrast ? 1.25 : 0))

        configuration.label
            .overlay(
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .strokeBorder(showFocusBorder ? primaryColor : Color.clear, lineWidth: borderWidth)
            )
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.975 : 1.0)
            .animation(CampusMotion.pressTactile(reduceMotion), value: configuration.isPressed)
    }
}

internal struct TimetableLegendSectionView: View {
    let entries: [TimetableLegendEntry]
    let highContrast: Bool

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    private var reduceMotion: Bool {
        (appearance?.accessibility.reduceMotion ?? false) || systemReduceMotion
    }

    var body: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            Text("Legenda das disciplinas")
                .font(CampusTheme.font(size: 14, weight: .semibold))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

            CampusGroupedList(
                spacing: CampusSpacing.sm,
                cornerRadius: CampusRadius.grouped,
                padding: CampusSpacing.md,
                showDividers: false
            ) {
                ForEach(entries) { entry in
                    HStack(spacing: 10) {
                        Circle()
                            .fill(CampusTheme.departmentColor(for: entry.colorKey))
                            .frame(width: 6, height: 6)
                            .accessibilityHidden(true)

                        Text(entry.title)
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                        Spacer()

                        Text(entry.subtitle)
                            .font(CampusTheme.font(size: 11, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    }
                    .padding(.vertical, 4)
                }
            }
        }
    }
}

internal struct TimetableFriendBottomCardView: View {
    let friend: FriendSchedule
    let resolvedAccent: CampusAccentColor
    let highContrast: Bool
    let minTouch: CGFloat
    let onSelectMySchedule: () -> Void
    let onRequestRemoveFriend: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    private var reduceMotion: Bool {
        (appearance?.accessibility.reduceMotion ?? false) || systemReduceMotion
    }

    var body: some View {
        let primary = resolvedAccent.primary(for: colorScheme)
        let onPrimary = resolvedAccent.onPrimary(for: colorScheme)
        let cleanCourse = friend.courseName.trimmingCharacters(in: .whitespacesAndNewlines)

        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                FriendAvatarCircleView(
                    name: friend.friendName,
                    avatarBase64: friend.avatarBase64,
                    size: 46,
                    accent: primary,
                    onAccent: onPrimary
                )

                VStack(alignment: .leading, spacing: 3) {
                    Text(friend.friendName)
                        .font(CampusTheme.font(size: 16, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                    if !cleanCourse.isEmpty {
                        Text(cleanCourse)
                            .font(CampusTheme.font(size: 12, weight: .semibold))
                            .foregroundStyle(CampusTheme.accessibleTextColor(primary, scheme: colorScheme))
                            .lineLimit(1)
                    }

                    let coursesLabel = friend.courses.count == 1 ? "1 disciplina" : "\(friend.courses.count) disciplinas"
                    let slotsLabel = friend.slots.count == 1 ? "1 horário" : "\(friend.slots.count) horários"
                    Text("\(friend.semester) · \(coursesLabel) · \(slotsLabel)")
                        .font(CampusTheme.tabularFont(size: 11, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }

                Spacer(minLength: 0)
            }

            HStack(spacing: 10) {
                Button {
                    onSelectMySchedule()
                } label: {
                    Label("Minha grade", systemImage: "person.fill")
                        .font(CampusTheme.font(size: 13, weight: .bold))
                        .foregroundStyle(onPrimary)
                        .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(primary)
                        )
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)

                Button(role: .destructive) {
                    onRequestRemoveFriend()
                } label: {
                    let destructiveTint = CampusSemanticColors.destructive(for: colorScheme)
                    Label("Remover", systemImage: "trash")
                        .font(CampusTheme.font(size: 13, weight: .semibold))
                        .foregroundStyle(destructiveTint)
                        .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(destructiveTint.opacity(colorScheme == .dark ? 0.16 : 0.08))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .strokeBorder(destructiveTint.opacity(0.28), lineWidth: 1)
                        )
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
            }
        }
        .padding(CampusSpacing.lg)
        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: highContrast)
    }
}
