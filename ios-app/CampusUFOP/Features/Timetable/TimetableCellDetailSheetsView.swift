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

            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Text(detail?.summary.code ?? cell.weekdayShort)
                        .font(CampusTheme.tabularFont(size: 12, weight: .bold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(CampusTheme.departmentSoftTint(for: cell.colorKey, scheme: colorScheme)))

                    Spacer()

                    Button {
                        onClose()
                    } label: {
                        Image(systemName: "xmark")
                            .font(CampusTheme.iconFont(size: 14, weight: .bold))
                            .frame(width: 38, height: 38)
                            .liquidGlassCapsule(selected: false, accent: deptColor, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                }

                Text(detail?.summary.name ?? cell.disciplineShortName)
                    .font(CampusTheme.font(size: 23, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                VStack(alignment: .leading, spacing: 8) {
                    Label("\(cell.weekdayShort) · \(cell.timeRange)", systemImage: "clock.fill")
                        .font(CampusTheme.tabularFont(size: 14, weight: .semibold))

                    if !isEad, let onOpenLocationInMap {
                        Button {
                            onOpenLocationInMap()
                        } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "mappin.and.ellipse")
                                    .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                                    .foregroundStyle(accent.primary(for: colorScheme))

                                Text(roomDesc)
                                    .font(CampusTheme.font(size: 14, weight: .medium))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                    .lineLimit(2)
                                    .multilineTextAlignment(.leading)

                                Spacer(minLength: 6)

                                HStack(spacing: 4) {
                                    Text("Ver no mapa")
                                        .font(CampusTheme.font(size: 12, weight: .bold))
                                    Image(systemName: "chevron.right")
                                        .font(CampusTheme.iconFont(size: 11, weight: .bold))
                                }
                                .foregroundStyle(accent.primary(for: colorScheme))
                            }
                            .frame(minHeight: 36)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .campusHoverLift()
                        .accessibilityLabel("Ver \(roomDesc) no mapa")
                    } else {
                        Label(roomDesc, systemImage: isEad ? "laptopcomputer" : "building.2.fill")
                            .font(CampusTheme.font(size: 14, weight: .medium))
                    }

                    if !prof.isEmpty {
                        Label(prof, systemImage: "person.fill")
                            .font(CampusTheme.font(size: 14, weight: .medium))
                    }
                }
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .liquidGlassCard(cornerRadius: 18, tint: deptColor, highContrast: hc)

                Spacer()

                VStack(spacing: 10) {
                    LiquidGlassPrimaryButton(tint: accent.primary(for: colorScheme), foreground: accent.onPrimary(for: colorScheme), minHeight: 48) {
                        onQuickCheckIn()
                    } label: {
                        Label("Fazer check-in desta aula", systemImage: "checkmark.circle.fill")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                    }

                    Button {
                        onOpenDiscipline()
                    } label: {
                        Text("Abrir detalhes da disciplina")
                            .font(CampusTheme.font(size: 14, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .frame(maxWidth: .infinity, minHeight: 46)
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
        let deptColor = CampusTheme.departmentColor(for: cell.colorKey)
        let isEad = CampusStore.isEadText(cell.roomLabel)
        let roomDesc = isEad ? "A distância (EAD)" : (cell.roomLabel.isEmpty ? "Local não informado" : cell.roomLabel)
        let badgeText = (course?.code.isEmpty == false) ? (course?.code ?? cell.weekdayShort) : cell.weekdayShort

        ZStack {
            LiquidGlassBackdrop(accent: accent, highContrast: hc)

            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Text(badgeText)
                        .font(CampusTheme.tabularFont(size: 12, weight: .bold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(CampusTheme.departmentSoftTint(for: cell.colorKey, scheme: colorScheme)))

                    Text("Grade de \(friend.friendName)")
                        .font(CampusTheme.font(size: 11, weight: .semibold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .liquidGlassCapsule(selected: false, accent: deptColor, interactive: false, highContrast: hc)

                    Spacer()

                    Button {
                        onClose()
                    } label: {
                        Image(systemName: "xmark")
                            .font(CampusTheme.iconFont(size: 14, weight: .bold))
                            .frame(width: 38, height: 38)
                            .liquidGlassCapsule(selected: false, accent: deptColor, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                }

                Text(course?.name ?? cell.disciplineShortName)
                    .font(CampusTheme.font(size: 22, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                VStack(alignment: .leading, spacing: 10) {
                    Label("\(cell.weekdayShort) · \(cell.timeRange)", systemImage: "clock.fill")
                        .font(CampusTheme.tabularFont(size: 14, weight: .semibold))

                    if !isEad, let onOpenLocationInMap {
                        Button {
                            onOpenLocationInMap()
                        } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "mappin.and.ellipse")
                                    .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                                    .foregroundStyle(accent.primary(for: colorScheme))

                                Text(roomDesc)
                                    .font(CampusTheme.font(size: 14, weight: .medium))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                    .lineLimit(2)
                                    .multilineTextAlignment(.leading)

                                Spacer(minLength: 6)

                                HStack(spacing: 4) {
                                    Text("Ver no mapa")
                                        .font(CampusTheme.font(size: 12, weight: .bold))
                                    Image(systemName: "chevron.right")
                                        .font(CampusTheme.iconFont(size: 11, weight: .bold))
                                }
                                .foregroundStyle(accent.primary(for: colorScheme))
                            }
                            .frame(minHeight: 36)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .campusHoverLift()
                    } else {
                        Label(roomDesc, systemImage: isEad ? "laptopcomputer" : "building.2.fill")
                            .font(CampusTheme.font(size: 14, weight: .medium))
                    }

                    Label("Modo somente leitura (grade de amigo)", systemImage: "eye")
                        .font(CampusTheme.font(size: 12, weight: .medium))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                }
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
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
                        .frame(maxWidth: .infinity, minHeight: 48)
                        .liquidGlassCapsule(selected: false, accent: deptColor, interactive: true, highContrast: hc)
                }
                .buttonStyle(.plain)
            }
            .padding(20)
        }
    }
}
