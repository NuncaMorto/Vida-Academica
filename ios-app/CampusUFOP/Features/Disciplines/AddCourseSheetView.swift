import SwiftUI

public struct AddCourseSheetView: View {
    public let semester: String
    public let onSave: (
        _ departmentId: String,
        _ name: String,
        _ professor: String,
        _ workloadHours: Int,
        _ colorOverrideHex: String,
        _ isEad: Bool,
        _ initialSlot: InitialScheduleSlotInput?
    ) throws -> Void
    public let onCancel: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    @State private var name: String = ""
    @State private var professor: String = ""
    @State private var selectedDepartmentId: String = "comp"
    @State private var selectedColorKey: DepartmentColorKey = .compPurple
    @State private var hasCustomColorSelection: Bool = false
    @State private var workloadHours: Int = 60
    @State private var isEad: Bool = false

    @State private var includeInitialSlot: Bool = true
    @State private var dayOfWeek: Int = 5
    @State private var startTime: String = "08:00"
    @State private var endTime: String = "09:40"
    @State private var building: String = ""
    @State private var room: String = ""
    @State private var shortLocation: String = ""
    @State private var inlineErrorMessage: String?

    private let departmentOptions: [(id: String, label: String, defaultColor: DepartmentColorKey)] = [
        ("math", "DEMAT", .mathBlue),
        ("comp", "DECOM", .compPurple),
        ("phys", "DEFIS", .physicsAmber)
    ]

    private let workloadOptions: [Int] = [30, 45, 60, 75, 90]

    private let weekdayOptions: [(day: Int, label: String)] = [
        (1, "SEG"), (2, "TER"), (3, "QUA"), (4, "QUI"), (5, "SEX"), (6, "SÁB")
    ]

    private let timeRangePresets: [(start: String, end: String)] = [
        ("08:00", "09:40"), ("10:00", "11:40"), ("14:00", "15:00"), ("16:00", "17:40")
    ]

    public init(
        semester: String = "2026.2",
        onSave: @escaping (
            _ departmentId: String,
            _ name: String,
            _ professor: String,
            _ workloadHours: Int,
            _ colorOverrideHex: String,
            _ isEad: Bool,
            _ initialSlot: InitialScheduleSlotInput?
        ) throws -> Void,
        onCancel: @escaping () -> Void
    ) {
        self.semester = semester
        self.onSave = onSave
        self.onCancel = onCancel
    }

    public init(
        semester: String = "2026.2",
        onSave: @escaping (
            _ departmentId: String,
            _ name: String,
            _ professor: String,
            _ workloadHours: Int,
            _ colorOverrideHex: String,
            _ initialSlot: InitialScheduleSlotInput?
        ) throws -> Void,
        onCancel: @escaping () -> Void
    ) {
        self.semester = semester
        self.onSave = { dept, name, prof, ch, color, _, slot in
            try onSave(dept, name, prof, ch, color, slot)
        }
        self.onCancel = onCancel
    }

    private var activeAccent: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var primaryAccent: Color {
        activeAccent.primary(for: colorScheme)
    }

    private var onPrimaryAccent: Color {
        activeAccent.onPrimary(for: colorScheme)
    }

    private var highlightAccent: Color {
        activeAccent.highlight(for: colorScheme)
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    public var body: some View {
        CampusSheetScaffold(
            title: "Cadastrar disciplina",
            subtitle: "Nova disciplina · \(semester)",
            onClose: onCancel
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    if let inlineErrorMessage {
                        let errorTone = CampusSemanticColors.critical(for: colorScheme)
                        Text(inlineErrorMessage)
                            .font(CampusTheme.font(size: 13, weight: .semibold, boldBoost: boldBoost))
                            .foregroundStyle(errorTone)
                            .padding(CampusSpacing.md)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(errorTone.opacity(0.14))
                            )
                    }

                    VStack(alignment: .leading, spacing: CampusSpacing.md) {
                        inputField(label: "Nome da disciplina", text: $name, placeholder: "Ex.: Estruturas de Dados I")
                        inputField(label: "Professor(a) (opcional)", text: $professor, placeholder: "Deixe vazio se ainda não souber")

                        Toggle("Disciplina a distância (EAD)", isOn: reduceMotion ? $isEad : $isEad.animation(CampusMotion.fast(false)))
                            .font(CampusTheme.font(size: 14, weight: .medium, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                            .tint(primaryAccent)
                            .padding(.horizontal, CampusSpacing.md)
                            .padding(.vertical, 10)
                            .frame(minHeight: minTouch)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(activeAccent.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.55 : 0.45))
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .strokeBorder(
                                        hc ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activeAccent) : activeAccent.outlineVariant(for: colorScheme).opacity(0.5),
                                        lineWidth: hc ? 1.5 : 1
                                    )
                            )
                    }
                    .onChange(of: name) { _, _ in inlineErrorMessage = nil }

                    departmentAndColorSection

                    workloadSection

                    initialSlotSection
                }
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.sm)
                .padding(.bottom, CampusSpacing.xl)
            }
        } footer: {
            LiquidGlassPrimaryButton(
                tint: primaryAccent,
                foreground: onPrimaryAccent,
                minHeight: minTouch
            ) {
                submitCourse()
            } label: {
                Text("Salvar disciplina")
                    .font(CampusTheme.font(size: 15, weight: .bold, boldBoost: boldBoost))
            }
        }
    }

    private var departmentAndColorSection: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            Text("Área e cor")
                .font(CampusTheme.font(size: 13, weight: .semibold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

            HStack(spacing: CampusSpacing.sm) {
                ForEach(departmentOptions, id: \.id) { option in
                    let isSelected = selectedDepartmentId == option.id
                    let dotColor = CampusTheme.departmentColor(for: option.defaultColor)
                    Button {
                        selectedDepartmentId = option.id
                        if !hasCustomColorSelection { selectedColorKey = option.defaultColor }
                    } label: {
                        HStack(spacing: 6) {
                            Circle()
                                .fill(dotColor)
                                .frame(width: 7, height: 7)
                                .accessibilityHidden(true)
                            Text(option.label)
                                .font(CampusTheme.font(size: 13, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                                .foregroundStyle(
                                    isSelected
                                        ? highlightAccent
                                        : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent)
                                )
                        }
                        .frame(maxWidth: .infinity, minHeight: max(40, minTouch - 8))
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(
                                    isSelected
                                        ? activeAccent.surface2(for: colorScheme)
                                        : CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: activeAccent)
                                )
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .strokeBorder(
                                    isSelected
                                        ? primaryAccent
                                        : CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activeAccent),
                                    lineWidth: isSelected ? 1.5 : 1
                                )
                        )
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityAddTraits(isSelected ? .isSelected : [])
                }
            }

            HStack(spacing: 14) {
                ForEach(DepartmentColorKey.allCases) { key in
                    let isSelected = key == selectedColorKey
                    let swatch = CampusTheme.departmentColor(for: key)
                    Button {
                        selectedColorKey = key
                        hasCustomColorSelection = true
                    } label: {
                        Circle()
                            .fill(swatch)
                            .frame(width: 28, height: 28)
                            .overlay(
                                Image(systemName: isSelected ? "checkmark" : "")
                                    .font(CampusTheme.iconFont(size: 11, weight: .bold))
                                    .foregroundStyle(.white)
                            )
                            .padding(3)
                            .overlay(Circle().strokeBorder(isSelected ? primaryAccent : .clear, lineWidth: 2))
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Cor de identificação \(key.rawValue)")
                    .accessibilityAddTraits(isSelected ? .isSelected : [])
                }
            }
        }
    }

    private var workloadSection: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm + 2) {
            Text("Carga horária semestral")
                .font(CampusTheme.font(size: 13, weight: .semibold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

            HStack(spacing: CampusSpacing.sm) {
                ForEach(workloadOptions, id: \.self) { hours in
                    let isSelected = workloadHours == hours
                    Button {
                        workloadHours = hours
                    } label: {
                        Text("\(hours)h")
                            .font(CampusTheme.tabularFont(size: 14, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                            .foregroundStyle(
                                isSelected
                                    ? onPrimaryAccent
                                    : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent)
                            )
                            .frame(maxWidth: .infinity, minHeight: max(40, minTouch - 8))
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(
                                        isSelected
                                            ? primaryAccent
                                            : CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: activeAccent)
                                    )
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .strokeBorder(
                                        isSelected
                                            ? primaryAccent
                                            : CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activeAccent),
                                        lineWidth: hc ? 1.5 : 1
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

    private var initialSlotSection: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            Toggle(
                "Horário semanal inicial",
                isOn: reduceMotion ? $includeInitialSlot : $includeInitialSlot.animation(CampusMotion.fast(false))
            )
            .font(CampusTheme.font(size: 14, weight: .semibold, boldBoost: boldBoost))
            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
            .tint(primaryAccent)

            if includeInitialSlot {
                VStack(alignment: .leading, spacing: CampusSpacing.md) {
                    HStack(spacing: 6) {
                        ForEach(weekdayOptions, id: \.day) { item in
                            let isSelected = dayOfWeek == item.day
                            Button {
                                dayOfWeek = item.day
                                inlineErrorMessage = nil
                            } label: {
                                Text(item.label)
                                    .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                                    .foregroundStyle(
                                        isSelected
                                            ? onPrimaryAccent
                                            : CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
                                    )
                                    .frame(maxWidth: .infinity, minHeight: 38)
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

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: CampusSpacing.sm) {
                            ForEach(timeRangePresets, id: \.start) { preset in
                                let isSelected = startTime == preset.start && endTime == preset.end
                                Button {
                                    startTime = preset.start
                                    endTime = preset.end
                                } label: {
                                    Text("\(preset.start)–\(preset.end)")
                                        .font(CampusTheme.tabularFont(size: 12, weight: .semibold, boldBoost: boldBoost))
                                        .foregroundStyle(
                                            isSelected
                                                ? onPrimaryAccent
                                                : CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
                                        )
                                        .padding(.horizontal, CampusSpacing.md)
                                        .frame(minHeight: 36)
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

                    HStack(spacing: CampusSpacing.sm + 2) {
                        inputField(label: "Início", text: $startTime, placeholder: "08:00")
                        inputField(label: "Término", text: $endTime, placeholder: "09:40")
                    }

                    if !isEad {
                        HStack(spacing: CampusSpacing.sm + 2) {
                            inputField(label: "Prédio", text: $building, placeholder: "Ex.: ICEB")
                            inputField(label: "Sala (opcional)", text: $room, placeholder: "Deixe vazio se sem sala")
                        }
                    }
                }
                .padding(CampusSpacing.lg)
                .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)
            }
        }
    }

    private func submitCourse() {
        inlineErrorMessage = nil
        let slotInput: InitialScheduleSlotInput? = includeInitialSlot
            ? InitialScheduleSlotInput(
                dayOfWeek: dayOfWeek,
                startTime: startTime,
                endTime: endTime,
                building: isEad ? "A distância (EAD)" : building,
                room: isEad ? "" : room,
                shortLocation: isEad ? "EAD" : shortLocation
            )
            : nil

        do {
            try onSave(
                selectedDepartmentId,
                name,
                professor,
                workloadHours,
                selectedColorKey.hexString,
                isEad,
                slotInput
            )
        } catch {
            inlineErrorMessage = error.localizedDescription
        }
    }

    private func inputField(label: String, text: Binding<String>, placeholder: String) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(label)
                .font(CampusTheme.font(size: 12, weight: .semibold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
            TextField(placeholder, text: text)
                .font(CampusTheme.font(size: 14, weight: .regular, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activeAccent))
                .padding(.horizontal, CampusSpacing.md)
                .padding(.vertical, 11)
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                        .fill(activeAccent.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.55 : 0.45))
                )
                .overlay(
                    RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                        .strokeBorder(
                            hc ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activeAccent) : activeAccent.outlineVariant(for: colorScheme).opacity(0.55),
                            lineWidth: hc ? 1.5 : 1
                        )
                )
        }
    }
}
