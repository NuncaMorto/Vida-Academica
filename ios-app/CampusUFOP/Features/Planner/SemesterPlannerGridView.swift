import SwiftUI

// MARK: - Paleta Sóbria por Departamento (Paridade com o Protótipo + Light/Dark Adaptativo)

public struct PlannerDepartmentStyle: Sendable {
    public let stripe: Color
    public let pillBackground: Color
    public let pillForeground: Color

    public static func resolve(for department: String, scheme: ColorScheme) -> PlannerDepartmentStyle {
        let code = department.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let baseHex: UInt32 = {
            switch code {
            case "DECOM", "DECSI": return 0x8E6CEF
            case "DECAT", "DEAMB": return 0x489B5B
            case "DEMAT", "DEEST": return 0x4D7CFF
            case "DEFIS", "DEGEO": return 0xE59A3C
            case "DEQUI", "DECBI": return 0x26A69A
            case "DECIV", "DEMIN": return 0x7E8CE0
            case "DEPRO", "DEENP": return 0xD97757
            case "DEELT", "DECEA": return 0xC06C84
            default:
                let palette: [UInt32] = [
                    0x8E6CEF, 0x489B5B, 0x4D7CFF, 0xE59A3C,
                    0x26A69A, 0xD97757, 0x7E8CE0, 0xC06C84
                ]
                var hash = 0
                for scalar in code.unicodeScalars {
                    hash = (hash &* 31) &+ Int(scalar.value)
                }
                return palette[abs(hash) % palette.count]
            }
        }()

        let stripeColor = Color(hex: baseHex)
        if scheme == .dark {
            return PlannerDepartmentStyle(
                stripe: stripeColor,
                pillBackground: stripeColor.opacity(0.22),
                pillForeground: stripeColor.opacity(0.95)
            )
        } else {
            return PlannerDepartmentStyle(
                stripe: stripeColor,
                pillBackground: stripeColor.opacity(0.14),
                pillForeground: CampusTheme.accessibleTextColor(stripeColor, scheme: scheme)
            )
        }
    }
}

// MARK: - Grade Semanal do Planejador (Mesclagem de Blocos Consecutivos, Turnos, Conflitos e Bloqueios)

public struct SemesterPlannerGridView: View {
    public let scenario: PlannerScenario
    public let occupancy: [String: [PlannerOccupancyEntry]]
    public let turnoFilter: PlannerTurnoFilter
    public let highlightLegend: PlannerHighlightFilter?
    public let validCombinationsCount: Int
    public let activeCombinationIndex: Int?
    public let isLandscapeLayout: Bool
    public let onChangeTurno: (PlannerTurnoFilter) -> Void
    public let onStepCombination: (Int) -> Void
    public let onTapOccupied: (String, String) -> Void
    public let onTapConflict: (String, String) -> Void
    public let onTapEmpty: (PlannerDay, String) -> Void
    public let onToggleBlocked: (PlannerDay, String) -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme

    public init(
        scenario: PlannerScenario,
        occupancy: [String: [PlannerOccupancyEntry]],
        turnoFilter: PlannerTurnoFilter,
        highlightLegend: PlannerHighlightFilter?,
        validCombinationsCount: Int,
        activeCombinationIndex: Int?,
        isLandscapeLayout: Bool,
        onChangeTurno: @escaping (PlannerTurnoFilter) -> Void,
        onStepCombination: @escaping (Int) -> Void,
        onTapOccupied: @escaping (String, String) -> Void,
        onTapConflict: @escaping (String, String) -> Void,
        onTapEmpty: @escaping (PlannerDay, String) -> Void,
        onToggleBlocked: @escaping (PlannerDay, String) -> Void
    ) {
        self.scenario = scenario
        self.occupancy = occupancy
        self.turnoFilter = turnoFilter
        self.highlightLegend = highlightLegend
        self.validCombinationsCount = validCombinationsCount
        self.activeCombinationIndex = activeCombinationIndex
        self.isLandscapeLayout = isLandscapeLayout
        self.onChangeTurno = onChangeTurno
        self.onStepCombination = onStepCombination
        self.onTapOccupied = onTapOccupied
        self.onTapConflict = onTapConflict
        self.onTapEmpty = onTapEmpty
        self.onToggleBlocked = onToggleBlocked
    }

    private var hc: Bool { appearance.accessibility.highContrastMode }
    private var boldBoost: Bool { appearance.accessibility.boldTextBoost }
    private var minTouch: CGFloat { appearance.accessibility.minTouchHeight }
    private var primaryAccent: Color { appearance.accentColor.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { appearance.accentColor.onPrimary(for: colorScheme) }

    private var rowHeight: CGFloat { isLandscapeLayout ? 40 : 42 }
    private var cellGap: CGFloat { 4 }

    private var visibleSlots: [PlannerTimeSlot] {
        PlannerTimeSlot.slots(for: turnoFilter)
    }

    private var blockedSet: Set<String> {
        Set(scenario.blockedSlots)
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            gridToolbar

            CampusSurfaceCard(cornerRadius: CampusRadius.card, padding: CampusSpacing.md) {
                VStack(alignment: .leading, spacing: CampusSpacing.xs + 2) {
                    dayHeaderRow

                    ScrollView(.vertical, showsIndicators: false) {
                        HStack(alignment: .top, spacing: cellGap) {
                            timeLabelsColumn

                            ForEach(PlannerDay.allCases) { day in
                                dayColumn(for: day)
                                    .frame(maxWidth: .infinity)
                            }
                        }
                        .padding(.bottom, CampusSpacing.xs)
                    }

                    gridFootnote
                }
            }
        }
    }

    // MARK: - Barra Superior da Grade (Filtro de Turno + Stepper de Combinações)

    private var toolbarControlHeight: CGFloat {
        max(40, appearance.accessibility.compactControlHeight)
    }

    private var gridToolbar: some View {
        HStack(spacing: CampusSpacing.sm) {
            Menu {
                ForEach(PlannerTurnoFilter.allCases) { option in
                    Button {
                        onChangeTurno(option)
                    } label: {
                        if option == turnoFilter {
                            Label(option.title, systemImage: "checkmark")
                        } else {
                            Text(option.title)
                        }
                    }
                }
            } label: {
                HStack(spacing: CampusSpacing.xs + 2) {
                    Text("Turno: \(turnoFilter.title)")
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .lineLimit(1)
                    Spacer(minLength: 4)
                    Image(systemName: "chevron.down")
                        .font(CampusTheme.iconFont(size: 10, weight: .bold))
                        .accessibilityHidden(true)
                }
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                .padding(.horizontal, CampusSpacing.md)
                .frame(maxWidth: .infinity, minHeight: toolbarControlHeight, maxHeight: toolbarControlHeight)
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor).opacity(0.65))
                )
                .overlay(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: appearance.accentColor), lineWidth: hc ? 1.5 : 1)
                )
            }
            .buttonStyle(.plain)
            .frame(maxWidth: .infinity)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Filtrar turno da grade, atual \(turnoFilter.title)")

            combinationStepper
                .frame(maxWidth: .infinity)
        }
    }

    private var combinationStepper: some View {
        let hasCombos = validCombinationsCount > 0
        let labelText: String = {
            if !hasCombos {
                return "0 comb."
            }
            let currentText = activeCombinationIndex.map { "\($0 + 1)" } ?? "–"
            return isLandscapeLayout ? "Comb. \(currentText)/\(validCombinationsCount)" : "\(currentText)/\(validCombinationsCount)"
        }()

        return HStack(spacing: 2) {
            Button {
                onStepCombination(-1)
            } label: {
                Image(systemName: "chevron.left")
                    .font(CampusTheme.iconFont(size: 12, weight: .bold))
                    .foregroundStyle(
                        hasCombos
                            ? CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor)
                            : CampusTheme.mutedText(for: colorScheme, highContrast: hc)
                    )
                    .frame(width: 36, height: toolbarControlHeight)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .disabled(!hasCombos)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Combinação anterior sem conflito")

            Spacer(minLength: 2)

            Text(labelText)
                .font(CampusTheme.tabularFont(size: 12, weight: .semibold, boldBoost: boldBoost))
                .foregroundStyle(
                    hasCombos
                        ? CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor)
                        : CampusTheme.mutedText(for: colorScheme, highContrast: hc)
                )
                .padding(.horizontal, CampusSpacing.xs)
                .lineLimit(1)
                .accessibilityLabel(
                    hasCombos
                        ? "Combinação \(activeCombinationIndex.map { "\($0 + 1)" } ?? "atual") de \(validCombinationsCount) sem conflito"
                        : "Nenhuma combinação sem conflito disponível"
                )

            Spacer(minLength: 2)

            Button {
                onStepCombination(1)
            } label: {
                Image(systemName: "chevron.right")
                    .font(CampusTheme.iconFont(size: 12, weight: .bold))
                    .foregroundStyle(
                        hasCombos
                            ? CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor)
                            : CampusTheme.mutedText(for: colorScheme, highContrast: hc)
                    )
                    .frame(width: 36, height: toolbarControlHeight)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .disabled(!hasCombos)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Próxima combinação sem conflito")
        }
        .padding(.horizontal, 4)
        .frame(maxWidth: .infinity, minHeight: toolbarControlHeight, maxHeight: toolbarControlHeight)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor).opacity(0.65))
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: appearance.accentColor), lineWidth: hc ? 1.5 : 1)
        )
    }

    // MARK: - Cabeçalho dos Dias

    private var dayHeaderRow: some View {
        HStack(spacing: cellGap) {
            Text("Hora")
                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                .frame(width: isLandscapeLayout ? 44 : 40, alignment: .center)

            ForEach(PlannerDay.allCases) { day in
                Text(day.shortLabel)
                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    .frame(maxWidth: .infinity)
                    .accessibilityLabel(day.fullLabel)
            }
        }
        .padding(.bottom, 2)
    }

    // MARK: - Coluna de Horários

    private var timeLabelsColumn: some View {
        VStack(spacing: cellGap) {
            ForEach(visibleSlots) { slot in
                let isTurnoStart = turnoFilter == .all && (slot.time == "13:30" || slot.time == "19:00")
                Text(slot.time)
                    .font(CampusTheme.tabularFont(size: 10, weight: isTurnoStart ? .bold : .medium, boldBoost: boldBoost))
                    .foregroundStyle(
                        isTurnoStart
                            ? CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor)
                            : CampusTheme.mutedText(for: colorScheme, highContrast: hc)
                    )
                    .frame(width: isLandscapeLayout ? 44 : 40, height: rowHeight, alignment: .center)
            }
        }
        .accessibilityHidden(true)
    }

    // MARK: - Coluna de Dia com Mesclagem Inteligente de Blocos Consecutivos

    private enum DayCellBlock: Identifiable {
        case conflict(id: String, time: String, entries: [PlannerOccupancyEntry])
        case occupied(id: String, startSlot: PlannerTimeSlot, endSlot: PlannerTimeSlot, span: Int, entry: PlannerOccupancyEntry)
        case blocked(id: String, slot: PlannerTimeSlot)
        case empty(id: String, slot: PlannerTimeSlot)

        var id: String {
            switch self {
            case .conflict(let id, _, _): return id
            case .occupied(let id, _, _, _, _): return id
            case .blocked(let id, _): return id
            case .empty(let id, _): return id
            }
        }
    }

    private func buildDayBlocks(for day: PlannerDay) -> [DayCellBlock] {
        var blocks: [DayCellBlock] = []
        let slots = visibleSlots
        var index = 0

        while index < slots.count {
            let slot = slots[index]
            let key = SemesterPlannerEngine.slotKey(day: day, time: slot.time)
            let entries = occupancy[key] ?? []

            if entries.count > 1 {
                blocks.append(.conflict(id: "conf_\(key)", time: slot.time, entries: entries))
                index += 1
                continue
            }

            if entries.count == 1 {
                let first = entries[0]
                var span = 1
                while index + span < slots.count {
                    let nextSlot = slots[index + span]
                    let nextKey = SemesterPlannerEngine.slotKey(day: day, time: nextSlot.time)
                    let nextEntries = occupancy[nextKey] ?? []
                    if nextEntries.count == 1,
                       nextEntries[0].item.code == first.item.code,
                       nextEntries[0].item.turmaId == first.item.turmaId {
                        span += 1
                    } else {
                        break
                    }
                }
                let endSlot = slots[index + span - 1]
                blocks.append(
                    .occupied(
                        id: "occ_\(key)_\(span)",
                        startSlot: slot,
                        endSlot: endSlot,
                        span: span,
                        entry: first
                    )
                )
                index += span
                continue
            }

            if blockedSet.contains(key) {
                blocks.append(.blocked(id: "blk_\(key)", slot: slot))
            } else {
                blocks.append(.empty(id: "emp_\(key)", slot: slot))
            }
            index += 1
        }

        return blocks
    }

    private func dayColumn(for day: PlannerDay) -> some View {
        let blocks = buildDayBlocks(for: day)
        return VStack(spacing: cellGap) {
            ForEach(blocks) { block in
                switch block {
                case .conflict(_, let time, let entries):
                    conflictCell(day: day, time: time, entries: entries)
                case .occupied(_, let startSlot, let endSlot, let span, let entry):
                    occupiedCell(day: day, startSlot: startSlot, endSlot: endSlot, span: span, entry: entry)
                case .blocked(_, let slot):
                    blockedCell(day: day, slot: slot)
                case .empty(_, let slot):
                    emptyCell(day: day, slot: slot)
                }
            }
        }
    }

    private func conflictCell(day: PlannerDay, time: String, entries: [PlannerOccupancyEntry]) -> some View {
        let danger = CampusSemanticColors.danger(for: colorScheme)
        let isDimmed = highlightLegend != nil && highlightLegend != .conflict
        let firstCode = entries.first?.item.code ?? ""
        let secondCode = entries.count > 1 ? entries[1].item.code : ""

        return Button {
            onTapConflict(day.rawValue, time)
        } label: {
            VStack(spacing: 1) {
                Text(firstCode)
                    .font(CampusTheme.font(size: 9.5, weight: .heavy, boldBoost: boldBoost))
                    .foregroundStyle(danger)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                Text("× \(secondCode)")
                    .font(CampusTheme.font(size: 8.5, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(danger.opacity(0.9))
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
            }
            .padding(.horizontal, 3)
            .frame(maxWidth: .infinity)
            .frame(height: rowHeight)
            .background(
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .fill(danger.opacity(colorScheme == .dark ? 0.24 : 0.14))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .strokeBorder(danger, lineWidth: hc ? 2 : 1.35)
            )
            .opacity(isDimmed ? 0.30 : 1.0)
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Conflito em \(day.fullLabel) às \(time) entre \(entries.map { $0.item.code }.joined(separator: " e "))")
        .accessibilityHint("Toque para resolver o conflito")
    }

    private func occupiedCell(
        day: PlannerDay,
        startSlot: PlannerTimeSlot,
        endSlot: PlannerTimeSlot,
        span: Int,
        entry: PlannerOccupancyEntry
    ) -> some View {
        let isEnrolled = entry.item.status == .enrolled
        let statusTone = isEnrolled
            ? CampusSemanticColors.info(for: colorScheme)
            : CampusSemanticColors.success(for: colorScheme)
        let matchesLegend: Bool = {
            guard let highlightLegend else { return true }
            switch highlightLegend {
            case .enrolled: return isEnrolled
            case .planned: return !isEnrolled
            case .conflict: return false
            }
        }()
        let totalHeight = CGFloat(span) * rowHeight + CGFloat(max(0, span - 1)) * cellGap
        let subtitle: String = {
            if span > 1 && isLandscapeLayout {
                return "\(entry.turma.label) · \(entry.turma.shortCampusLabel)"
            }
            return entry.turma.label
        }()

        return Button {
            onTapOccupied(entry.item.code, entry.item.turmaId)
        } label: {
            VStack(spacing: 1) {
                Text(entry.item.code)
                    .font(CampusTheme.font(size: isLandscapeLayout ? 11 : 9.5, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)

                Text(subtitle)
                    .font(CampusTheme.font(size: 8.5, weight: .medium, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)

                if span > 1 {
                    Text("\(startSlot.time)–\(endSlot.end)")
                        .font(CampusTheme.tabularFont(size: 8, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                }
            }
            .padding(.horizontal, 3)
            .frame(maxWidth: .infinity)
            .frame(height: totalHeight)
            .background(
                RoundedRectangle(cornerRadius: 11, style: .continuous)
                    .fill(statusTone.opacity(colorScheme == .dark ? 0.16 : 0.10))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 11, style: .continuous)
                    .strokeBorder(statusTone.opacity(hc ? 1.0 : 0.78), lineWidth: hc ? 2 : 1.35)
            )
            .opacity(matchesLegend ? 1.0 : 0.30)
        }
        .buttonStyle(.plain)
        .accessibilityLabel("\(entry.item.code), \(entry.course.name), turma \(entry.turma.label), \(day.fullLabel) de \(startSlot.time) às \(endSlot.end), \(isEnrolled ? "matriculada" : "inclusão planejada")")
        .accessibilityHint("Toque para ver detalhes, trocar de turma ou remover")
    }

    private func blockedCell(day: PlannerDay, slot: PlannerTimeSlot) -> some View {
        let label = slot.time == "12:00" ? "Almoço" : "Bloq."
        return Button {
            onToggleBlocked(day, slot.time)
        } label: {
            Text(label)
                .font(CampusTheme.font(size: 9, weight: .semibold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                .lineLimit(1)
                .frame(maxWidth: .infinity)
                .frame(height: rowHeight)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor).opacity(0.65))
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .strokeBorder(
                            CampusTheme.cardBorder(for: colorScheme, highContrast: hc),
                            style: StrokeStyle(lineWidth: 1, dash: [4, 3])
                        )
                )
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Horário bloqueado em \(day.fullLabel) às \(slot.time)")
        .accessibilityHint("Toque para liberar este horário")
    }

    private func emptyCell(day: PlannerDay, slot: PlannerTimeSlot) -> some View {
        Button {
            onTapEmpty(day, slot.time)
        } label: {
            Text("+")
                .font(CampusTheme.font(size: 11, weight: .medium))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc).opacity(0.45))
                .frame(maxWidth: .infinity)
                .frame(height: rowHeight)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(CampusTheme.appBackground(for: colorScheme, highContrast: hc, accent: appearance.accentColor).opacity(colorScheme == .dark ? 0.55 : 0.7))
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: hc), lineWidth: hc ? 1.2 : 0.8)
                )
        }
        .buttonStyle(.plain)
        .simultaneousGesture(
            LongPressGesture(minimumDuration: 0.45).onEnded { _ in
                #if canImport(UIKit)
                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                #endif
                onToggleBlocked(day, slot.time)
            }
        )
        .contextMenu {
            Button {
                onTapEmpty(day, slot.time)
            } label: {
                Label("Buscar turmas livres neste horário", systemImage: "magnifyingglass")
            }

            Button {
                onToggleBlocked(day, slot.time)
            } label: {
                Label("Bloquear horário pessoal", systemImage: "nosign")
            }
        }
        .accessibilityLabel("Horário livre em \(day.fullLabel) às \(slot.time)")
        .accessibilityHint("Toque para buscar turmas livres neste horário ou mantenha pressionado para bloquear")
    }

    private var gridFootnote: some View {
        HStack(spacing: CampusSpacing.sm) {
            Image(systemName: "hand.tap")
                .font(CampusTheme.iconFont(size: 11, weight: .medium))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                .accessibilityHidden(true)
            Text("Toque em um horário livre para buscar turmas · Toque longo para bloquear horário pessoal.")
                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
        }
        .padding(.top, 2)
    }
}
