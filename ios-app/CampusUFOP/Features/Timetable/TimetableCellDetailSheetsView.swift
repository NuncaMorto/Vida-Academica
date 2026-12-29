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

        ZStack {
            LiquidGlassBackdrop(accent: accent, highContrast: hc)

            VStack(alignment: .leading, spacing: 14) {
                HStack(alignment: .top, spacing: 12) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text((detail?.summary.code ?? cell.weekdayShort).uppercased())
                            .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                            .tracking(0.8)
                            .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))

                        Text(detail?.summary.name ?? cell.disciplineShortName)
                            .font(CampusTheme.font(size: 20, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .lineLimit(2)

                        Label("\(cell.weekdayShort) · \(cell.timeRange)", systemImage: "clock.fill")
                            .font(CampusTheme.tabularFont(size: 13, weight: .semibold))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .padding(.top, 2)
                    }

                    Spacer(minLength: 4)

                    Button {
                        onClose()
                    } label: {
                        Image(systemName: "xmark")
                            .font(CampusTheme.iconFont(size: 14, weight: .bold))
                            .frame(width: 38, height: 38)
                            .liquidGlassCapsule(selected: false, accent: deptColor, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Fechar")
                }

                VStack(alignment: .leading, spacing: 10) {
                    HStack(alignment: .center, spacing: 10) {
                        VStack(alignment: .leading, spacing: 6) {
                            Label(roomDesc, systemImage: isEad ? "laptopcomputer" : "mappin.and.ellipse")
                                .font(CampusTheme.font(size: 14, weight: .medium))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                .lineLimit(2)

                            if let summary = detail?.summary {
                                Label(
                                    "\(summary.currentAbsences)/\(summary.maxAbsences) faltas",
                                    systemImage: "exclamationmark.circle"
                                )
                                .font(CampusTheme.tabularFont(size: 13, weight: .medium))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            }

                            if !prof.isEmpty {
                                Label(prof, systemImage: "person.fill")
                                    .font(CampusTheme.font(size: 13, weight: .medium))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            }
                        }

                        Spacer(minLength: 6)

                        if !isEad, let onOpenLocationInMap {
                            Button {
                                onOpenLocationInMap()
                            } label: {
                                Image(systemName: "map.fill")
                                    .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                                    .foregroundStyle(accent.textOnHighlightSurface(for: colorScheme))
                                    .frame(width: 42, height: 42)
                                    .background(Circle().fill(accent.surface2(for: colorScheme)))
                                    .overlay {
                                        if hc {
                                            Circle()
                                                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                                        }
                                    }
                            }
                            .buttonStyle(.plain)
                            .minimumTouchTarget(minTouch)
                            .campusHoverLift()
                            .accessibilityLabel("Ver \(roomDesc) no mapa")
                        }
                    }
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .liquidGlassCard(cornerRadius: 18, tint: deptColor, highContrast: hc)

                Spacer()

                VStack(spacing: 10) {
                    LiquidGlassPrimaryButton(tint: accent.primary(for: colorScheme), foreground: accent.onPrimary(for: colorScheme), minHeight: max(48, minTouch)) {
                        onQuickCheckIn()
                    } label: {
                        Label("Fazer check-in desta aula", systemImage: "checkmark.circle.fill")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                    }

                    Button {
                        onOpenDiscipline()
                    } label: {
                        HStack(spacing: 6) {
                            Text("Abrir matéria")
                                .font(CampusTheme.font(size: 14, weight: .bold))
                            Image(systemName: "chevron.right")
                                .font(CampusTheme.iconFont(size: 12, weight: .bold))
                        }
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                        .frame(maxWidth: .infinity, minHeight: max(46, minTouch))
                        .liquidGlassCapsule(selected: false, accent: deptColor, interactive: true, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(20)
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

        ZStack {
            LiquidGlassBackdrop(accent: accent, highContrast: hc)

            VStack(alignment: .leading, spacing: 14) {
                HStack(alignment: .top, spacing: 12) {
                    VStack(alignment: .leading, spacing: 4) {
                        HStack(spacing: 8) {
                            Text(badgeText.uppercased())
                                .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                                .tracking(0.8)
                                .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))

                            Text("· Grade de \(friend.friendName)")
                                .font(CampusTheme.font(size: 11, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        }

                        Text(course?.name ?? cell.disciplineShortName)
                            .font(CampusTheme.font(size: 20, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .lineLimit(2)

                        Label("\(cell.weekdayShort) · \(cell.timeRange)", systemImage: "clock.fill")
                            .font(CampusTheme.tabularFont(size: 13, weight: .semibold))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .padding(.top, 2)
                    }

                    Spacer(minLength: 4)

                    Button {
                        onClose()
                    } label: {
                        Image(systemName: "xmark")
                            .font(CampusTheme.iconFont(size: 14, weight: .bold))
                            .frame(width: 38, height: 38)
                            .liquidGlassCapsule(selected: false, accent: deptColor, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Fechar")
                }

                VStack(alignment: .leading, spacing: 10) {
                    HStack(alignment: .center, spacing: 10) {
                        VStack(alignment: .leading, spacing: 6) {
                            Label(roomDesc, systemImage: isEad ? "laptopcomputer" : "mappin.and.ellipse")
                                .font(CampusTheme.font(size: 14, weight: .medium))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                .lineLimit(2)

                            Label("Modo somente leitura (grade de amigo)", systemImage: "eye")
                                .font(CampusTheme.font(size: 12, weight: .medium))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                        }

                        Spacer(minLength: 6)

                        if !isEad, let onOpenLocationInMap {
                            Button {
                                onOpenLocationInMap()
                            } label: {
                                Image(systemName: "map.fill")
                                    .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                                    .foregroundStyle(accent.textOnHighlightSurface(for: colorScheme))
                                    .frame(width: 42, height: 42)
                                    .background(Circle().fill(accent.surface2(for: colorScheme)))
                                    .overlay {
                                        if hc {
                                            Circle()
                                                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                                        }
                                    }
                            }
                            .buttonStyle(.plain)
                            .minimumTouchTarget(minTouch)
                            .campusHoverLift()
                            .accessibilityLabel("Ver \(roomDesc) no mapa")
                        }
                    }
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .liquidGlassCard(cornerRadius: 16, tint: deptColor, highContrast: hc)

                Spacer()

                Button {
                    onClose()
                } label: {
                    Text("Fechar")
                        .font(CampusTheme.font(size: 14, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                        .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                        .liquidGlassCapsule(selected: false, accent: deptColor, interactive: true, highContrast: hc)
                }
                .buttonStyle(.plain)
            }
            .padding(20)
        }
    }
}
