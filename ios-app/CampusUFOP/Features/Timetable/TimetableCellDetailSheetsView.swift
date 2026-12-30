import SwiftUI

// MARK: - Cell Detail Modal Sheets (Student & Read-Only Friend)

internal struct TimetableCellDetailSheet: View {
    let cell: TimetableSlotCell
    let store: CampusStore
    let onOpenDiscipline: () -> Void
    let onQuickCheckIn: () -> Void
    let onOpenLocationInMap: (() -> Void)?
    let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let accent = appearance?.accentColor ?? .green
        let hc = appearance?.accessibility.highContrastMode ?? false
        let minTouch = appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
        let deptColor = CampusTheme.departmentColor(for: cell.colorKey)
        let detail = store.getDisciplineDetail(disciplineId: cell.disciplineId)
        let isEad = store.isCourseEad(cell.disciplineId)
        let slotMeta = store.courseScheduleSlots.first { $0.slotId == cell.id }
        let prof = detail?.summary.professor.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let roomDesc: String = {
            if isEad { return "A distância (EAD)" }
            if let slotMeta {
                let r = slotMeta.room.trimmingCharacters(in: .whitespacesAndNewlines)
                if r.isEmpty { return slotMeta.building.isEmpty ? "Local não informado" : slotMeta.building }
                return slotMeta.building.isEmpty ? r : "\(slotMeta.building) · \(r)"
            }
            return cell.roomLabel.isEmpty ? "Local não informado" : cell.roomLabel
        }()

        CampusSheetScaffold(
            title: detail?.summary.name ?? cell.disciplineShortName,
            subtitle: "\(detail?.summary.code ?? cell.weekdayShort) · \(cell.weekdayShort) \(cell.timeRange)",
            onClose: onClose
        ) {
            VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                HStack(alignment: .center, spacing: CampusSpacing.md) {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 6) {
                            Circle()
                                .fill(deptColor)
                                .frame(width: 6, height: 6)
                                .accessibilityHidden(true)

                            Text(roomDesc)
                                .font(CampusTheme.font(size: 14, weight: .semibold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))
                                .lineLimit(2)
                        }

                        if let summary = detail?.summary {
                            Text("\(summary.currentAbsences)/\(summary.maxAbsences) faltas")
                                .font(CampusTheme.tabularFont(size: 13, weight: .medium))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        }

                        if !prof.isEmpty {
                            Text(prof)
                                .font(CampusTheme.font(size: 13, weight: .regular))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        }
                    }

                    Spacer(minLength: 6)

                    if !isEad, let onOpenLocationInMap {
                        Button {
                            onOpenLocationInMap()
                        } label: {
                            Image(systemName: "map")
                                .font(CampusTheme.iconFont(size: 16, weight: .medium))
                                .foregroundStyle(accent.highlight(for: colorScheme))
                                .frame(width: 42, height: 42)
                                .background(Circle().fill(accent.surface2(for: colorScheme)))
                                .overlay {
                                    if hc {
                                        Circle()
                                            .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: accent), lineWidth: 1.5)
                                    }
                                }
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .campusHoverLift()
                        .accessibilityLabel("Ver \(roomDesc) no mapa")
                    }
                }
                .padding(CampusSpacing.lg)
                .frame(maxWidth: .infinity, alignment: .leading)
                .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)

                Spacer()
            }
            .padding(.horizontal, CampusSpacing.xl)
            .padding(.top, CampusSpacing.sm)
        } footer: {
            VStack(spacing: CampusSpacing.sm + 2) {
                LiquidGlassPrimaryButton(
                    tint: accent.primary(for: colorScheme),
                    foreground: accent.onPrimary(for: colorScheme),
                    minHeight: max(48, minTouch)
                ) {
                    onQuickCheckIn()
                } label: {
                    Text("Fazer check-in desta aula")
                        .font(CampusTheme.font(size: 15, weight: .bold))
                }

                Button {
                    onOpenDiscipline()
                } label: {
                    Text("Abrir matéria")
                        .font(CampusTheme.font(size: 14, weight: .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))
                        .frame(maxWidth: .infinity, minHeight: max(46, minTouch))
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(accent.surface2(for: colorScheme))
                        )
                }
                .buttonStyle(.plain)
            }
        }
    }
}

internal struct FriendTimetableCellDetailSheet: View {
    let cell: TimetableSlotCell
    let friend: FriendSchedule
    let course: FriendCourseEntry?
    let onOpenLocationInMap: (() -> Void)?
    let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let accent = appearance?.accentColor ?? .green
        let hc = appearance?.accessibility.highContrastMode ?? false
        let minTouch = appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
        let deptColor = CampusTheme.departmentColor(for: cell.colorKey)
        let isEad = CampusStore.isEadText(cell.roomLabel)
        let roomDesc = isEad ? "A distância (EAD)" : (cell.roomLabel.isEmpty ? "Local não informado" : cell.roomLabel)
        let badgeText = (course?.code.isEmpty == false) ? (course?.code ?? cell.weekdayShort) : cell.weekdayShort

        CampusSheetScaffold(
            title: course?.name ?? cell.disciplineShortName,
            subtitle: "\(badgeText) · Grade de \(friend.friendName)",
            onClose: onClose
        ) {
            VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                HStack(alignment: .center, spacing: CampusSpacing.md) {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 6) {
                            Circle()
                                .fill(deptColor)
                                .frame(width: 6, height: 6)
                                .accessibilityHidden(true)

                            Text("\(cell.weekdayShort) · \(cell.timeRange)")
                                .font(CampusTheme.tabularFont(size: 13, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        }

                        Text(roomDesc)
                            .font(CampusTheme.font(size: 14, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))
                            .lineLimit(2)

                        Text("Modo somente leitura (grade de amigo)")
                            .font(CampusTheme.font(size: 12, weight: .regular))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                    }

                    Spacer(minLength: 6)

                    if !isEad, let onOpenLocationInMap {
                        Button {
                            onOpenLocationInMap()
                        } label: {
                            Image(systemName: "map")
                                .font(CampusTheme.iconFont(size: 16, weight: .medium))
                                .foregroundStyle(accent.highlight(for: colorScheme))
                                .frame(width: 42, height: 42)
                                .background(Circle().fill(accent.surface2(for: colorScheme)))
                                .overlay {
                                    if hc {
                                        Circle()
                                            .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: accent), lineWidth: 1.5)
                                    }
                                }
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .campusHoverLift()
                        .accessibilityLabel("Ver \(roomDesc) no mapa")
                    }
                }
                .padding(CampusSpacing.lg)
                .frame(maxWidth: .infinity, alignment: .leading)
                .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)

                Spacer()
            }
            .padding(.horizontal, CampusSpacing.xl)
            .padding(.top, CampusSpacing.sm)
        } footer: {
            Button {
                onClose()
            } label: {
                Text("Fechar")
                    .font(CampusTheme.font(size: 14, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))
                    .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .fill(accent.surface2(for: colorScheme))
                    )
            }
            .buttonStyle(.plain)
        }
    }
}
