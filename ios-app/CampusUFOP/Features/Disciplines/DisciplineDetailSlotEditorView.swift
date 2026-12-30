import SwiftUI

// MARK: - Weekly Schedule Slots Editor

internal struct DisciplineSlotBatchEntry: Equatable {
    let dayOfWeek: Int
    let startTime: String
    let endTime: String
    let building: String
    let room: String
}

internal struct DisciplineWeeklySlotsSection: View {
    let courseName: String
    let colorKey: DepartmentColorKey
    let slots: [CourseScheduleSlotItem]
    let isEadCourse: Bool
    let deptColor: Color
    let highContrast: Bool
    let minTouch: CGFloat
    @Binding var isAddingSlot: Bool
    @Binding var slotConflictError: String?
    let onSubmitSlots: ([DisciplineSlotBatchEntry]) -> Void
    let onDeleteSlot: (String) -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    private var activeAccent: CampusAccentColor { appearance?.accentColor ?? .red }
    private var reduceMotion: Bool { systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false) }

    var body: some View {
        let highlight = activeAccent.highlight(for: colorScheme)

        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            HStack(alignment: .center) {
                Spacer()

                Button {
                    if reduceMotion {
                        isAddingSlot.toggle()
                        slotConflictError = nil
                    } else {
                        withAnimation(CampusMotion.standard(false)) {
                            isAddingSlot.toggle()
                            slotConflictError = nil
                        }
                    }
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: isAddingSlot ? "xmark" : "plus")
                            .font(CampusTheme.iconFont(size: 11, weight: .semibold))
                        Text(isAddingSlot ? "Fechar" : "Adicionar horário")
                            .font(CampusTheme.font(size: 12, weight: .semibold))
                    }
                    .foregroundStyle(highlight)
                    .padding(.horizontal, CampusSpacing.md)
                    .padding(.vertical, 8)
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .fill(activeAccent.surface2(for: colorScheme))
                    )
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel(isAddingSlot ? "Fechar editor de horário semanal" : "Adicionar horário semanal")
            }

            if isAddingSlot {
                DisciplineAddSlotCard(
                    courseName: courseName,
                    isEadCourse: isEadCourse,
                    deptColor: deptColor,
                    highContrast: highContrast,
                    minTouch: minTouch,
                    slotConflictError: $slotConflictError,
                    onSubmitSlots: onSubmitSlots
                )
            }

            if slots.isEmpty {
                Text("Nenhum horário semanal cadastrado para esta disciplina.")
                    .font(CampusTheme.font(size: 13, weight: .regular))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.vertical, CampusSpacing.sm)
            } else {
                VStack(spacing: CampusSpacing.sm) {
                    ForEach(slots) { slot in
                        DisciplineScheduleSlotRow(
                            slot: slot,
                            colorKey: colorKey,
                            isEadCourse: isEadCourse,
                            deptColor: deptColor,
                            highContrast: highContrast,
                            minTouch: minTouch,
                            onDelete: {
                                if reduceMotion {
                                    onDeleteSlot(slot.slotId)
                                } else {
                                    withAnimation(CampusMotion.fast(false)) {
                                        onDeleteSlot(slot.slotId)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

private struct SlotTimeBlockDraft: Identifiable, Equatable {
    let id: UUID
    var startDate: Date
    var endDate: Date

    init(id: UUID = UUID(), startHour: Int, startMinute: Int, durationMinutes: Int) {
        self.id = id
        let base = Calendar.current.date(bySettingHour: startHour, minute: startMinute, second: 0, of: Date()) ?? Date()
        self.startDate = base
        self.endDate = Calendar.current.date(byAdding: .minute, value: durationMinutes, to: base) ?? base
    }

    init(id: UUID = UUID(), startDate: Date, endDate: Date) {
        self.id = id
        self.startDate = startDate
        self.endDate = endDate
    }

    var durationMinutes: Int {
        Int(round(endDate.timeIntervalSince(startDate) / 60.0))
    }
}

private struct DisciplineAddSlotCard: View {
    private static let timeFormatter: DateFormatter = {
        let fmt = DateFormatter()
        fmt.locale = Locale(identifier: "en_US_POSIX")
        fmt.dateFormat = "HH:mm"
        return fmt
    }()

    let courseName: String
    let isEadCourse: Bool
    let deptColor: Color
    let highContrast: Bool
    let minTouch: CGFloat
    @Binding var slotConflictError: String?
    let onSubmitSlots: ([DisciplineSlotBatchEntry]) -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var activeAccent: CampusAccentColor { appearance?.accentColor ?? .red }
    private var primaryAccent: Color { activeAccent.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { activeAccent.onPrimary(for: colorScheme) }
    private var highlightAccent: Color { activeAccent.highlight(for: colorScheme) }

    @State private var selectedDays: Set<Int> = [1]
    @State private var timeBlocks: [SlotTimeBlockDraft] = [
        SlotTimeBlockDraft(startHour: 8, startMinute: 0, durationMinutes: 100)
    ]
    @State private var selectedCampusId: String = "OP_MC"
    @State private var selectedBuilding: String = ""
    @State private var roomText: String = ""

    private let weekdayOptions: [(day: Int, label: String, fullName: String)] = [
        (1, "SEG", "Segunda-feira"),
        (2, "TER", "Terça-feira"),
        (3, "QUA", "Quarta-feira"),
        (4, "QUI", "Quinta-feira"),
        (5, "SEX", "Sexta-feira"),
        (6, "SÁB", "Sábado")
    ]

    private let durationShortcuts: [(label: String, minutes: Int)] = [
        ("50 min", 50),
        ("1h40", 100),
        ("2h30", 150),
        ("3h20", 200)
    ]

    private let campusOptions: [(id: String, label: String, buildings: [String])] = [
        (
            "OP_MC",
            "Ouro Preto · Morro do Cruzeiro",
            [
                "ICEB",
                "Pavilhão de Aulas",
                "Escola de Minas",
                "Escola de Farmácia",
                "Escola de Direito",
                "Escola de Nutrição",
                "Centro de Convergência",
                "DECOM",
                "DEPRO",
                "CEDUFOP",
                "Biblioteca Central"
            ]
        ),
        (
            "JM_ICEA",
            "João Monlevade · ICEA",
            [
                "ICEA · Bloco A",
                "ICEA · Bloco B",
                "ICEA · Bloco C",
                "ICEA · Bloco D",
                "ICEA · Bloco E",
                "ICEA · Laboratórios"
            ]
        ),
        (
            "MA_ICHS",
            "Mariana · ICHS",
            [
                "ICHS · Prédio Principal",
                "ICHS · Anexo"
            ]
        ),
        (
            "MA_ICSA",
            "Mariana · ICSA",
            [
                "ICSA · Prédio Principal",
                "ICSA · Anexo"
            ]
        )
    ]

    private var activeCampus: (id: String, label: String, buildings: [String]) {
        campusOptions.first(where: { $0.id == selectedCampusId }) ?? campusOptions[0]
    }

    private var totalCombinations: Int {
        selectedDays.count * timeBlocks.count
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 6) {
                Circle()
                    .fill(deptColor)
                    .frame(width: 6, height: 6)
                    .accessibilityHidden(true)

                Text("Novo horário · \(courseName)")
                    .font(CampusTheme.font(size: 13, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                    .lineLimit(1)
            }

            if let slotConflictError {
                DisciplineDetailFeedbackBanner(
                    text: slotConflictError,
                    color: CampusSemanticColors.destructive(for: colorScheme),
                    icon: "exclamationmark.triangle.fill",
                    highContrast: highContrast
                )
            }

            VStack(alignment: .leading, spacing: 6) {
                Text("Dias da semana")
                    .font(CampusTheme.font(size: 12, weight: .semibold))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                HStack(spacing: 6) {
                    ForEach(weekdayOptions, id: \.day) { option in
                        let isSelected = selectedDays.contains(option.day)
                        Button {
                            if isSelected {
                                if selectedDays.count > 1 {
                                    selectedDays.remove(option.day)
                                }
                            } else {
                                selectedDays.insert(option.day)
                            }
                            slotConflictError = nil
                        } label: {
                            Text(option.label)
                                .font(CampusTheme.font(size: 11, weight: .bold))
                                .foregroundStyle(isSelected ? onPrimaryAccent : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                .frame(maxWidth: .infinity, minHeight: 36)
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .fill(
                                            isSelected
                                                ? primaryAccent
                                                : activeAccent.surface2(for: colorScheme).opacity(0.65)
                                        )
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .strokeBorder(
                                            highContrast
                                                ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activeAccent)
                                                : Color.clear,
                                            lineWidth: highContrast ? 1.5 : 0
                                        )
                                )
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel("\(option.fullName)\(isSelected ? ", selecionado" : "")")
                        .accessibilityAddTraits(isSelected ? .isSelected : [])
                    }
                }
            }

            VStack(alignment: .leading, spacing: 10) {
                ForEach(Array(timeBlocks.enumerated()), id: \.element.id) { index, block in
                    timeBlockEditor(index: index, block: block)
                }

                Button {
                    addAnotherBlock()
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "plus.circle")
                            .font(CampusTheme.iconFont(size: 13, weight: .medium))
                        Text("Adicionar outro bloco (intervalo)")
                            .font(CampusTheme.font(size: 12, weight: .semibold))
                    }
                    .foregroundStyle(highlightAccent)
                    .padding(.vertical, 6)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
            }

            if !isEadCourse {
                VStack(alignment: .leading, spacing: 10) {
                    Menu {
                        ForEach(campusOptions, id: \.id) { campus in
                            Button {
                                selectedCampusId = campus.id
                                if !campus.buildings.contains(selectedBuilding) {
                                    selectedBuilding = ""
                                }
                                slotConflictError = nil
                            } label: {
                                if campus.id == selectedCampusId {
                                    Label(campus.label, systemImage: "checkmark")
                                } else {
                                    Text(campus.label)
                                }
                            }
                        }
                    } label: {
                        menuRowLabel(
                            title: "Campus",
                            value: activeCampus.label,
                            systemImage: "building.columns"
                        )
                    }
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Campus: \(activeCampus.label)")

                    Menu {
                        Button {
                            selectedBuilding = ""
                            slotConflictError = nil
                        } label: {
                            if selectedBuilding.isEmpty {
                                Label("Sem prédio definido", systemImage: "checkmark")
                            } else {
                                Text("Sem prédio definido")
                            }
                        }

                        ForEach(activeCampus.buildings, id: \.self) { building in
                            Button {
                                selectedBuilding = building
                                slotConflictError = nil
                            } label: {
                                if selectedBuilding == building {
                                    Label(building, systemImage: "checkmark")
                                } else {
                                    Text(building)
                                }
                            }
                        }
                    } label: {
                        menuRowLabel(
                            title: "Prédio",
                            value: selectedBuilding.isEmpty ? "Selecionar prédio" : selectedBuilding,
                            systemImage: "building.2"
                        )
                    }
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Prédio: \(selectedBuilding.isEmpty ? "não selecionado" : selectedBuilding)")

                    DisciplineDetailTextField(
                        placeholder: "Sala (opcional)",
                        text: $roomText,
                        highContrast: highContrast
                    )
                }
            }

            LiquidGlassPrimaryButton(tint: primaryAccent, foreground: onPrimaryAccent, minHeight: max(48, minTouch)) {
                submitAll()
            } label: {
                let buttonLabel = totalCombinations == 1
                    ? "Salvar alterações"
                    : "Salvar \(totalCombinations) horários"
                Text(buttonLabel)
                    .font(CampusTheme.font(size: 14, weight: .bold))
            }
        }
        .padding(CampusSpacing.lg)
        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: highContrast)
    }

    @ViewBuilder
    private func timeBlockEditor(index: Int, block: SlotTimeBlockDraft) -> some View {
        let startBinding = Binding<Date>(
            get: { timeBlocks[safe: index]?.startDate ?? block.startDate },
            set: { newStart in
                guard timeBlocks.indices.contains(index) else { return }
                let prevDuration = max(50, timeBlocks[index].durationMinutes)
                timeBlocks[index].startDate = newStart
                if timeBlocks[index].endDate <= newStart {
                    timeBlocks[index].endDate = Calendar.current.date(byAdding: .minute, value: prevDuration, to: newStart) ?? newStart
                }
                slotConflictError = nil
            }
        )

        let endBinding = Binding<Date>(
            get: { timeBlocks[safe: index]?.endDate ?? block.endDate },
            set: { newEnd in
                guard timeBlocks.indices.contains(index) else { return }
                timeBlocks[index].endDate = newEnd
                slotConflictError = nil
            }
        )

        VStack(alignment: .leading, spacing: 8) {
            if timeBlocks.count > 1 {
                HStack {
                    Text("Bloco \(index + 1)")
                        .font(CampusTheme.font(size: 11, weight: .bold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                    Spacer()

                    Button {
                        if timeBlocks.indices.contains(index), timeBlocks.count > 1 {
                            timeBlocks.remove(at: index)
                            slotConflictError = nil
                        }
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(CampusTheme.iconFont(size: 15))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Remover bloco \(index + 1)")
                }
            }

            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Início")
                        .font(CampusTheme.font(size: 11, weight: .semibold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    DatePicker("", selection: startBinding, displayedComponents: .hourAndMinute)
                        .labelsHidden()
                        .tint(primaryAccent)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 10)
                .padding(.vertical, 8)
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                        .fill(activeAccent.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.55 : 0.45))
                )

                VStack(alignment: .leading, spacing: 4) {
                    Text("Término")
                        .font(CampusTheme.font(size: 11, weight: .semibold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    DatePicker("", selection: endBinding, displayedComponents: .hourAndMinute)
                        .labelsHidden()
                        .tint(primaryAccent)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 10)
                .padding(.vertical, 8)
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                        .fill(activeAccent.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.55 : 0.45))
                )
            }

            HStack(spacing: 6) {
                ForEach(durationShortcuts, id: \.minutes) { shortcut in
                    let isSelected = block.durationMinutes == shortcut.minutes
                    Button {
                        if timeBlocks.indices.contains(index) {
                            let start = timeBlocks[index].startDate
                            timeBlocks[index].endDate = Calendar.current.date(byAdding: .minute, value: shortcut.minutes, to: start) ?? start
                            slotConflictError = nil
                        }
                    } label: {
                        Text(shortcut.label)
                            .font(CampusTheme.tabularFont(size: 11, weight: .semibold))
                            .foregroundStyle(isSelected ? onPrimaryAccent : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .frame(maxWidth: .infinity, minHeight: 34)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(
                                        isSelected
                                            ? primaryAccent
                                            : activeAccent.surface2(for: colorScheme).opacity(0.65)
                                    )
                            )
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityAddTraits(isSelected ? .isSelected : [])
                }
            }
        }
    }

    private func menuRowLabel(title: String, value: String, systemImage: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: systemImage)
                .font(CampusTheme.iconFont(size: 14, weight: .regular))
                .foregroundStyle(highlightAccent)

            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(CampusTheme.font(size: 10, weight: .semibold))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                Text(value)
                    .font(CampusTheme.font(size: 13, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                    .lineLimit(1)
            }

            Spacer(minLength: 6)

            Image(systemName: "chevron.up.chevron.down")
                .font(CampusTheme.iconFont(size: 11, weight: .semibold))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
        }
        .padding(.horizontal, CampusSpacing.md)
        .padding(.vertical, 10)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                .fill(activeAccent.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.55 : 0.45))
        )
    }

    private func addAnotherBlock() {
        let lastEnd = timeBlocks.last?.endDate ?? (Calendar.current.date(bySettingHour: 9, minute: 40, second: 0, of: Date()) ?? Date())
        let nextStart = Calendar.current.date(byAdding: .minute, value: 20, to: lastEnd) ?? lastEnd
        let nextEnd = Calendar.current.date(byAdding: .minute, value: 100, to: nextStart) ?? nextStart
        timeBlocks.append(SlotTimeBlockDraft(startDate: nextStart, endDate: nextEnd))
        slotConflictError = nil
    }

    private func submitAll() {
        let sortedDays = selectedDays.sorted()
        var entries: [DisciplineSlotBatchEntry] = []
        let cleanBuilding = isEadCourse ? "A distância (EAD)" : selectedBuilding.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanRoom = isEadCourse ? "" : roomText.trimmingCharacters(in: .whitespacesAndNewlines)

        for day in sortedDays {
            for block in timeBlocks {
                let start = Self.timeFormatter.string(from: block.startDate)
                let end = Self.timeFormatter.string(from: block.endDate)
                entries.append(
                    DisciplineSlotBatchEntry(
                        dayOfWeek: day,
                        startTime: start,
                        endTime: end,
                        building: cleanBuilding,
                        room: cleanRoom
                    )
                )
            }
        }
        onSubmitSlots(entries)
    }
}

private extension Array {
    subscript(safe index: Int) -> Element? {
        indices.contains(index) ? self[index] : nil
    }
}

private struct DisciplineScheduleSlotRow: View {
    let slot: CourseScheduleSlotItem
    let colorKey: DepartmentColorKey
    let isEadCourse: Bool
    let deptColor: Color
    let highContrast: Bool
    let minTouch: CGFloat
    let onDelete: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let cleanRoom = slot.room.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanBuilding = slot.building.trimmingCharacters(in: .whitespacesAndNewlines)
        let locationLabel: String = {
            if isEadCourse { return "A distância (EAD)" }
            if cleanBuilding.isEmpty && cleanRoom.isEmpty { return "Sala não informada" }
            if cleanRoom.isEmpty { return cleanBuilding }
            if cleanBuilding.isEmpty { return cleanRoom }
            return "\(cleanBuilding) · \(cleanRoom)"
        }()

        HStack(spacing: CampusSpacing.md) {
            Circle()
                .fill(deptColor)
                .frame(width: 6, height: 6)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 2) {
                Text("\(slot.dayLabel) · \(slot.timeRange)")
                    .font(CampusTheme.tabularFont(size: 14, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                Text(locationLabel)
                    .font(CampusTheme.font(size: 12, weight: .regular))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(1)
            }

            Spacer()

            Button(role: .destructive) {
                onDelete()
            } label: {
                let destructiveTone = CampusSemanticColors.destructive(for: colorScheme)
                Image(systemName: "trash")
                    .font(CampusTheme.iconFont(size: 14, weight: .regular))
                    .foregroundStyle(destructiveTone)
                    .frame(width: 36, height: 36)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Remover horário \(slot.dayLabel) \(slot.startTime)")
        }
        .padding(.vertical, 6)
    }
}
