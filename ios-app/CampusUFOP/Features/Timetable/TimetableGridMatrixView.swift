import SwiftUI

// MARK: - Weekly Timetable Grid Matrix, Legend & Friend Footer Card

internal struct TimetableGridMatrixView: View {
    let store: CampusStore
    let weekdays: [String]
    let timeRanges: [String]
    let slots: [TimetableSlotCell]
    let isHorizontalOrientation: Bool
    let isReducedMode: Bool
    let isRegular: Bool
    let isFriendMode: Bool
    let todayWeekdayShort: String?
    let resolvedAccent: CampusAccentColor
    let highContrast: Bool
    let onSelectCell: (TimetableSlotCell) -> Void
    let onSelectFriendCell: (TimetableSlotCell) -> Void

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

    // MARK: - Vertical Grid (Time rows x Weekday columns)

    private var verticalGridCard: some View {
        let primary = resolvedAccent.primary(for: colorScheme)

        return ScrollView(.horizontal, showsIndicators: false) {
            VStack(spacing: cellSpacing) {
                HStack(spacing: cellSpacing) {
                    Text("HORÁRIO")
                        .font(CampusTheme.font(size: 10, weight: .bold))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        .frame(width: 72, alignment: .leading)

                    ForEach(weekdays, id: \.self) { day in
                        let isToday = day == todayWeekdayShort
                        Text(isToday ? "\(day) •" : day)
                            .font(CampusTheme.font(size: 12, weight: .bold))
                            .foregroundStyle(isToday ? resolvedAccent.onPrimary(for: colorScheme) : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .frame(width: verticalColWidth, height: 32)
                            .liquidGlassCapsule(selected: isToday, accent: primary, interactive: false, highContrast: highContrast)
                    }
                }

                ForEach(timeRanges, id: \.self) { range in
                    HStack(spacing: cellSpacing) {
                        Text(range.replacingOccurrences(of: "–", with: "\n"))
                            .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .frame(width: 72, alignment: .leading)

                        ForEach(weekdays, id: \.self) { day in
                            let match = slots.first { $0.weekdayShort == day && $0.timeRange == range }
                            gridCellView(cell: match, isTodayColumn: day == todayWeekdayShort)
                                .frame(width: verticalColWidth, height: verticalCellHeight)
                        }
                    }
                }
            }
            .padding(14)
        }
        .liquidGlassCard(cornerRadius: CampusTheme.cardCornerRadius, tint: primary, highContrast: highContrast)
    }

    // MARK: - Horizontal Grid (Weekday rows x Time columns)

    private var horizontalGridCard: some View {
        let primary = resolvedAccent.primary(for: colorScheme)

        return ScrollView(.horizontal, showsIndicators: false) {
            VStack(spacing: cellSpacing) {
                HStack(spacing: cellSpacing) {
                    Text("DIA")
                        .font(CampusTheme.font(size: 10, weight: .bold))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        .frame(width: 58, alignment: .leading)

                    ForEach(timeRanges, id: \.self) { range in
                        Text(range)
                            .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .frame(width: horizontalColWidth, height: 32)
                            .liquidGlassCapsule(selected: false, accent: primary, interactive: false, highContrast: highContrast)
                    }
                }

                ForEach(weekdays, id: \.self) { day in
                    let isToday = day == todayWeekdayShort
                    HStack(spacing: cellSpacing) {
                        Text(isToday ? "\(day)\nHOJE" : day)
                            .font(CampusTheme.font(size: 11, weight: .bold))
                            .multilineTextAlignment(.center)
                            .foregroundStyle(isToday ? resolvedAccent.onPrimary(for: colorScheme) : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .frame(width: 58, height: verticalCellHeight)
                            .background(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .fill(isToday ? primary : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: resolvedAccent))
                            )

                        ForEach(timeRanges, id: \.self) { range in
                            let match = slots.first { $0.weekdayShort == day && $0.timeRange == range }
                            gridCellView(cell: match, isTodayColumn: isToday)
                                .frame(width: horizontalColWidth, height: verticalCellHeight)
                        }
                    }
                }
            }
            .padding(14)
        }
        .liquidGlassCard(cornerRadius: CampusTheme.cardCornerRadius, tint: primary, highContrast: highContrast)
    }

    @ViewBuilder
    private func gridCellView(cell: TimetableSlotCell?, isTodayColumn: Bool) -> some View {
        if let cell {
            let deptColor = CampusTheme.departmentColor(for: cell.colorKey)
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
                VStack(alignment: .leading, spacing: 4) {
                    Text(cell.disciplineShortName)
                        .font(CampusTheme.font(size: 12, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)

                    Spacer(minLength: 0)

                    Text(roomSub)
                        .font(CampusTheme.font(size: 10, weight: .semibold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))
                        .lineLimit(1)
                }
                .padding(8)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                .background(
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .fill(CampusTheme.departmentSoftTint(for: cell.colorKey, scheme: colorScheme))
                )
            }
            .buttonStyle(
                TimetableOccupiedCellButtonStyle(
                    accentColor: deptColor,
                    isTodayColumn: isTodayColumn,
                    reduceMotion: reduceMotion
                )
            )
            .campusHoverLift()
            .accessibilityLabel("\(cell.disciplineShortName), \(cell.weekdayShort) \(cell.timeRange), \(roomSub)")
        } else {
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(
                    isTodayColumn
                        ? resolvedAccent.primary(for: colorScheme).opacity(colorScheme == .dark ? 0.08 : 0.05)
                        : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: resolvedAccent).opacity(0.45)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .strokeBorder(highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : .clear, lineWidth: highContrast ? 1 : 0)
                )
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
    let accentColor: Color
    let isTodayColumn: Bool
    let reduceMotion: Bool

    func makeBody(configuration: Configuration) -> some View {
        let borderOpacity = configuration.isPressed ? 0.88 : (isTodayColumn ? 0.85 : 0.52)
        let borderWidth: CGFloat = configuration.isPressed ? 1.75 : (isTodayColumn ? 1.5 : 1.25)

        configuration.label
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .strokeBorder(accentColor.opacity(borderOpacity), lineWidth: borderWidth)
            )
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.97 : 1.0)
            .animation(reduceMotion ? nil : .spring(response: 0.2, dampingFraction: 0.78), value: configuration.isPressed)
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
        VStack(alignment: .leading, spacing: 10) {
            Text("Legenda das disciplinas")
                .font(CampusTheme.font(size: 15, weight: .bold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

            VStack(spacing: 8) {
                ForEach(entries) { entry in
                    HStack(spacing: 10) {
                        Circle()
                            .fill(CampusTheme.departmentColor(for: entry.colorKey))
                            .frame(width: 10, height: 10)

                        Text(entry.title)
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                        Spacer()

                        Text(entry.subtitle)
                            .font(CampusTheme.font(size: 11, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .liquidGlassCard(cornerRadius: 14, highContrast: highContrast)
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
                        .frame(maxWidth: .infinity, minHeight: 42)
                        .liquidGlassCapsule(selected: true, accent: primary, interactive: true, highContrast: highContrast)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)

                Button(role: .destructive) {
                    onRequestRemoveFriend()
                } label: {
                    let destructiveTint = CampusSemanticColors.destructive(for: colorScheme)
                    Label("Remover", systemImage: "trash")
                        .font(CampusTheme.font(size: 13, weight: .bold))
                        .foregroundStyle(destructiveTint)
                        .frame(maxWidth: .infinity, minHeight: 42)
                        .liquidGlassCapsule(selected: false, accent: destructiveTint, interactive: true, highContrast: highContrast)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
            }
        }
        .padding(16)
        .liquidGlassCard(cornerRadius: 20, tint: primary, highContrast: highContrast)
    }
}
