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

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .center) {
                Spacer()

                Button {
                    withAnimation(.spring(response: 0.28, dampingFraction: 0.84)) {
                        isAddingSlot.toggle()
                        slotConflictError = nil
                    }
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: isAddingSlot ? "xmark" : "plus")
                            .font(CampusTheme.iconFont(size: 11, weight: .bold))
                        Text(isAddingSlot ? "Fechar" : "Adicionar horário")
                            .font(CampusTheme.font(size: 12, weight: .bold))
                    }
                    .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))
                    .padding(.horizontal, 12)
                    .padding(.vertical, 7)
                    .background(
                        Capsule(style: .continuous)
                            .fill(CampusTheme.departmentSoftTint(for: colorKey, scheme: colorScheme))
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
                    .font(CampusTheme.font(size: 13, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(14)
                    .liquidGlassCard(cornerRadius: 16, highContrast: highContrast)
            } else {
                VStack(spacing: 10) {
                    ForEach(slots) { slot in
                        DisciplineScheduleSlotRow(
                            slot: slot,
                            colorKey: colorKey,
                            isEadCourse: isEadCourse,
                            deptColor: deptColor,
                            highContrast: highContrast,
                            minTouch: minTouch,
                            onDelete: {
                                withAnimation(.spring(response: 0.25, dampingFraction: 0.8)) {
                                    onDeleteSlot(slot.slotId)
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

    @Environment(\.colorScheme) private var colorScheme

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
            Text("Novo horário (\(courseName))")
                .font(CampusTheme.font(size: 13, weight: .bold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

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
                                .foregroundStyle(isSelected ? .white : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                .frame(maxWidth: .infinity, minHeight: 36)
                                .liquidGlassCapsule(selected: isSelected, accent: deptColor, interactive: true, highContrast: highContrast)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel("\(option.fullName)\(isSelected ? ", selecionado" : "")")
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
                            .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                        Text("Adicionar outro bloco (intervalo)")
                            .font(CampusTheme.font(size: 12, weight: .semibold))
                    }
                    .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))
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

            LiquidGlassPrimaryButton(tint: deptColor, foreground: .white, minHeight: max(44, minTouch)) {
                submitAll()
            } label: {
                let buttonLabel = totalCombinations == 1
                    ? "Salvar horário na grade"
                    : "Salvar \(totalCombinations) horários na grade"
                Label(buttonLabel, systemImage: "calendar.badge.plus")
                    .font(CampusTheme.font(size: 13, weight: .bold))
            }
        }
        .padding(14)
        .liquidGlassCard(cornerRadius: 16, tint: deptColor, highContrast: highContrast)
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
                        .tint(deptColor)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 10)
                .padding(.vertical, 8)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                )

                VStack(alignment: .leading, spacing: 4) {
                    Text("Término")
                        .font(CampusTheme.font(size: 11, weight: .semibold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    DatePicker("", selection: endBinding, displayedComponents: .hourAndMinute)
                        .labelsHidden()
                        .tint(deptColor)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 10)
                .padding(.vertical, 8)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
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
                            .foregroundStyle(isSelected ? .white : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 6)
                            .liquidGlassCapsule(selected: isSelected, accent: deptColor, interactive: true, highContrast: highContrast)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                }
            }
        }
    }

    private func menuRowLabel(title: String, value: String, systemImage: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: systemImage)
                .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))

            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(CampusTheme.font(size: 10, weight: .semibold))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                Text(value)
                    .font(CampusTheme.font(size: 13, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(1)
            }

            Spacer(minLength: 6)

            Image(systemName: "chevron.up.chevron.down")
                .font(CampusTheme.iconFont(size: 11, weight: .bold))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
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

        HStack(spacing: 12) {
            Text(slot.dayLabel)
                .font(CampusTheme.font(size: 12, weight: .bold))
                .foregroundStyle(CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))
                .frame(width: 46, height: 38)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(CampusTheme.departmentSoftTint(for: colorKey, scheme: colorScheme))
                )

            VStack(alignment: .leading, spacing: 2) {
                Text(slot.timeRange)
                    .font(CampusTheme.tabularFont(size: 14, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                Text(locationLabel)
                    .font(CampusTheme.font(size: 12, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(1)
            }

            Spacer()

            Button(role: .destructive) {
                onDelete()
            } label: {
                let destructiveTone = CampusSemanticColors.destructive(for: colorScheme)
                Image(systemName: "trash")
                    .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                    .foregroundStyle(destructiveTone)
                    .frame(width: 34, height: 34)
                    .background(
                        Circle()
                            .fill(destructiveTone.opacity(colorScheme == .dark ? 0.18 : 0.10))
                    )
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Remover horário \(slot.dayLabel) \(slot.startTime)")
        }
        .padding(12)
        .liquidGlassCard(cornerRadius: 16, highContrast: highContrast)
    }
}
