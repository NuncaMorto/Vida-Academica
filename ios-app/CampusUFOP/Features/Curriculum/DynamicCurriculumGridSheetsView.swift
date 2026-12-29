import SwiftUI

internal struct DynamicMatrixPickerSheet: View {
    let availableMatrices: [DynamicCurriculumMatrix]
    let selectedMatrixId: String
    let autoMatchedMatrixId: String?
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let onSelect: (DynamicCurriculumMatrix) -> Void

    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.verticalSizeClass) private var verticalSizeClass
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    @State private var searchQuery: String = ""

    internal init(
        availableMatrices: [DynamicCurriculumMatrix],
        selectedMatrixId: String,
        autoMatchedMatrixId: String?,
        primaryAccent: Color,
        onPrimaryAccent: Color,
        onSelect: @escaping (DynamicCurriculumMatrix) -> Void
    ) {
        self.availableMatrices = availableMatrices
        self.selectedMatrixId = selectedMatrixId
        self.autoMatchedMatrixId = autoMatchedMatrixId
        self.primaryAccent = primaryAccent
        self.onPrimaryAccent = onPrimaryAccent
        self.onSelect = onSelect
    }

    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var minTouch: CGFloat { appearance?.accessibility.minTouchHeight ?? 48 }

    private var filteredMatrices: [DynamicCurriculumMatrix] {
        DynamicCurriculumCatalog.searchMatrices(availableMatrices, query: searchQuery)
    }

    private var versionCountByCode: [String: Int] {
        var counts: [String: Int] = [:]
        for item in availableMatrices where !item.courseCode.isEmpty {
            counts[item.courseCode.uppercased(), default: 0] += 1
        }
        return counts
    }

    var body: some View {
        NavigationStack {
            List {
                if filteredMatrices.isEmpty {
                    ContentUnavailableView(
                        "Nenhum curso encontrado",
                        systemImage: "magnifyingglass",
                        description: Text("Tente buscar pelo nome, código ou campus do curso.")
                    )
                } else {
                    ForEach(filteredMatrices) { item in
                        let isSelected = item.id == selectedMatrixId
                        let isStudentCourse = item.id == autoMatchedMatrixId
                        let showValidity = (versionCountByCode[item.courseCode.uppercased()] ?? 0) > 1
                        let titleText = item.courseCode.isEmpty ? item.courseName : "\(item.courseCode) · \(item.courseName)"
                        let metaParts = [
                            item.campus.isEmpty ? nil : item.campus,
                            item.curriculumLabel,
                            showValidity ? "Vigência \(item.validityLabel())" : nil
                        ].compactMap { $0 }.joined(separator: " · ")

                        Button {
                            onSelect(item)
                        } label: {
                            HStack(spacing: 12) {
                                VStack(alignment: .leading, spacing: 4) {
                                    HStack(spacing: 6) {
                                        Text(titleText)
                                            .font(CampusTheme.font(size: 14.5, weight: .bold))
                                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                            .lineLimit(2)

                                        if isStudentCourse {
                                            Text("Seu curso")
                                                .font(CampusTheme.font(size: 10, weight: .bold))
                                                .foregroundStyle(onPrimaryAccent)
                                                .padding(.horizontal, 7)
                                                .padding(.vertical, 2)
                                                .background(Capsule(style: .continuous).fill(primaryAccent))
                                        }
                                    }

                                    Text(metaParts)
                                        .font(CampusTheme.font(size: 12, weight: .medium))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                        .lineLimit(2)

                                    Text("\(item.courses.count) disciplinas · \(item.totalGridHours)h na grade · \(item.totalCourseHours)h totais")
                                        .font(CampusTheme.tabularFont(size: 11, weight: .semibold))
                                        .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme))
                                }

                                Spacer(minLength: 8)

                                if isSelected {
                                    Image(systemName: "checkmark.circle.fill")
                                        .font(CampusTheme.iconFont(size: 18, weight: .bold))
                                        .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme))
                                }
                            }
                            .padding(.vertical, 4)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                    }
                }
            }
            .listStyle(.insetGrouped)
            .navigationTitle("Cursos (\(availableMatrices.count))")
            .navigationBarTitleDisplayMode(.inline)
            .searchable(
                text: $searchQuery,
                placement: verticalSizeClass == .compact
                    ? .automatic
                    : .navigationBarDrawer(displayMode: .always),
                prompt: "Buscar curso, código ou campus..."
            )
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Fechar") {
                        dismiss()
                    }
                }
            }
        }
        .campusReadableWidth(760)
    }
}

// MARK: - Sheet: Requerimentos e Exceções da Disciplina

internal struct DynamicCourseExceptionsSheet: View {
    let course: DynamicCourseNode
    let matrix: DynamicCurriculumMatrix
    let evaluation: DynamicCourseEvaluation?
    let existingOverride: DynamicCourseOverride?
    let windowInfo: DynamicConsecutiveWindowInfo
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let onSave: (DynamicCourseOverride) -> Void
    let onClear: () -> Void

    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    @State private var prerequisiteWaived: Bool
    @State private var consecutivePeriodWaived: Bool
    @State private var roleOverride: DynamicCourseRoleOverride
    @State private var countsAsPrereqWhenWaived: Bool
    @State private var seatRequest: DynamicSeatRequestType
    @State private var status: DynamicEnrollmentRequestStatus
    @State private var note: String

    internal init(
        course: DynamicCourseNode,
        matrix: DynamicCurriculumMatrix,
        evaluation: DynamicCourseEvaluation?,
        existingOverride: DynamicCourseOverride?,
        windowInfo: DynamicConsecutiveWindowInfo,
        primaryAccent: Color,
        onPrimaryAccent: Color,
        onSave: @escaping (DynamicCourseOverride) -> Void,
        onClear: @escaping () -> Void
    ) {
        self.course = course
        self.matrix = matrix
        self.evaluation = evaluation
        self.existingOverride = existingOverride
        self.windowInfo = windowInfo
        self.primaryAccent = primaryAccent
        self.onPrimaryAccent = onPrimaryAccent
        self.onSave = onSave
        self.onClear = onClear
        _prerequisiteWaived = State(initialValue: existingOverride?.prerequisiteWaived ?? false)
        _consecutivePeriodWaived = State(initialValue: existingOverride?.consecutivePeriodWaived ?? false)
        _roleOverride = State(initialValue: existingOverride?.roleOverride ?? .matrixDefault)
        _countsAsPrereqWhenWaived = State(initialValue: existingOverride?.countsAsPrereqWhenWaived ?? true)
        _seatRequest = State(initialValue: existingOverride?.seatRequest ?? .none)
        _status = State(initialValue: existingOverride?.status ?? .draft)
        _note = State(initialValue: existingOverride?.note ?? "")
    }

    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var boldBoost: Bool { appearance?.accessibility.boldTextBoost ?? false }
    private var minTouch: CGFloat { appearance?.accessibility.minTouchHeight ?? 48 }

    private var hasProtocolRequest: Bool {
        prerequisiteWaived || consecutivePeriodWaived || seatRequest != .none
    }

    private var courseExceedsWindow: Bool {
        guard windowInfo.windowSize > 0, let maxPeriod = windowInfo.maxRegularPeriod else { return false }
        return course.period > maxPeriod
    }

    var body: some View {
        let missingPrereqs = evaluation?.missingPrerequisites ?? []
        let missingHours = evaluation?.missingHours ?? 0
        let warningTone = CampusSemanticColors.warning(for: colorScheme)
        let infoTone = CampusSemanticColors.info(for: colorScheme)

        CampusSheetScaffold(
            title: course.code,
            subtitle: "\(course.name) · \(course.period)º Período · \(course.workloadHours)h",
            onClose: { dismiss() }
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.md) {
                    if !missingPrereqs.isEmpty || missingHours > 0 {
                        let reqParts: [String] = {
                            var parts: [String] = []
                            if !missingPrereqs.isEmpty {
                                let formatted = missingPrereqs.map { code in
                                    matrix.course(forCode: code).map { "\($0.code) (\($0.name))" } ?? code
                                }
                                parts.append("Pré-requisitos pendentes: \(formatted.joined(separator: ", "))")
                            }
                            if missingHours > 0 {
                                parts.append("Carga horária mínima pendente: +\(missingHours)h")
                            }
                            return parts
                        }()
                        CampusSurfaceCard(cornerRadius: CampusRadius.control, tint: warningTone, padding: CampusSpacing.md) {
                            HStack(alignment: .top, spacing: CampusSpacing.sm) {
                                Image(systemName: "lock.fill")
                                    .font(CampusTheme.iconFont(size: 14, weight: .bold))
                                    .foregroundStyle(CampusTheme.accessibleTextColor(warningTone, scheme: colorScheme))
                                    .padding(.top, 2)
                                    .accessibilityHidden(true)
                                VStack(alignment: .leading, spacing: 3) {
                                    Text("Requisitos pendentes")
                                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                    Text(reqParts.joined(separator: "\n"))
                                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                        .fixedSize(horizontal: false, vertical: true)
                                }
                            }
                        }
                    }

                    CampusSurfaceCard(cornerRadius: CampusRadius.control, padding: CampusSpacing.md) {
                        VStack(alignment: .leading, spacing: CampusSpacing.md) {
                            Text("QUEBRAS DE REQUISITOS")
                                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                .accessibilityAddTraits(.isHeader)

                            Toggle(isOn: $prerequisiteWaived) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Quebra de pré-requisito / carga horária")
                                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                    Text("Libera a disciplina na Grade e no Planejador mediante pedido ao departamento.")
                                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                }
                            }
                            .tint(warningTone)

                            if courseExceedsWindow || consecutivePeriodWaived {
                                Divider()
                                    .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))

                                Toggle(isOn: $consecutivePeriodWaived) {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text("Quebra de períodos consecutivos")
                                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                        Text(
                                            windowInfo.rangeLabel.map {
                                                "Fora da janela regular (\($0)). Exige pedido ao Colegiado."
                                            } ?? "Registra autorização do Colegiado para cursar fora da janela regular."
                                        )
                                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                    }
                                }
                                .tint(warningTone)
                            }
                        }
                    }

                    CampusSurfaceCard(cornerRadius: CampusRadius.control, padding: CampusSpacing.md) {
                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            Text("PAPEL NA MATRIZ (ADAPTAÇÃO)")
                                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                .accessibilityAddTraits(.isHeader)

                            Picker("Papel na matriz", selection: $roleOverride) {
                                ForEach(DynamicCourseRoleOverride.allCases, id: \.self) { role in
                                    Text(role.label).tag(role)
                                }
                            }
                            .pickerStyle(.menu)
                            .frame(maxWidth: .infinity, alignment: .leading)

                            if roleOverride == .facultative {
                                Text("Facultativa: não entra no total obrigatório de horas da grade.")
                                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            } else if roleOverride == .waived {
                                Text("Dispensada: sai do total da grade e exibe borda tracejada.")
                                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                                Toggle(isOn: $countsAsPrereqWhenWaived) {
                                    Text("Conta como pré-requisito cumprido")
                                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                }
                                .tint(infoTone)
                            }
                        }
                    }

                    CampusSurfaceCard(cornerRadius: CampusRadius.control, padding: CampusSpacing.md) {
                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            Text("PEDIDO DE VAGA OU TURMA")
                                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                .accessibilityAddTraits(.isHeader)

                            Picker("Tipo de solicitação", selection: $seatRequest) {
                                ForEach(DynamicSeatRequestType.allCases, id: \.self) { req in
                                    Text(req.label).tag(req)
                                }
                            }
                            .pickerStyle(.segmented)

                            if hasProtocolRequest || roleOverride != .matrixDefault {
                                Divider()
                                    .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))

                                Text("Situação do requerimento")
                                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                                Picker("Situação", selection: $status) {
                                    ForEach(DynamicEnrollmentRequestStatus.allCases, id: \.self) { st in
                                        Text(st.label).tag(st)
                                    }
                                }
                                .pickerStyle(.segmented)
                            }

                            VStack(alignment: .leading, spacing: 4) {
                                Text("Observação (opcional)")
                                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                                TextField("Ex.: protocolo, docente ou justificativa do pedido", text: $note, axis: .vertical)
                                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                                    .lineLimit(2...4)
                                    .padding(CampusSpacing.sm)
                                    .background(
                                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                                            .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc))
                                    )
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                                            .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: hc), lineWidth: 1)
                                    )
                            }
                        }
                    }

                    if existingOverride != nil {
                        Button(role: .destructive) {
                            onClear()
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "trash")
                                    .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                                Text("Limpar exceções desta disciplina")
                                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            }
                            .foregroundStyle(CampusSemanticColors.danger(for: colorScheme))
                            .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                            .background(
                                Capsule(style: .continuous)
                                    .fill(CampusSemanticColors.danger(for: colorScheme).opacity(colorScheme == .dark ? 0.18 : 0.10))
                            )
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                    }
                }
                .padding(CampusSpacing.lg)
            }
        } footer: {
            LiquidGlassPrimaryButton(
                tint: primaryAccent,
                foreground: onPrimaryAccent,
                minHeight: minTouch
            ) {
                let updated = DynamicCourseOverride(
                    code: course.code,
                    prerequisiteWaived: prerequisiteWaived,
                    consecutivePeriodWaived: consecutivePeriodWaived,
                    roleOverride: roleOverride,
                    countsAsPrereqWhenWaived: countsAsPrereqWhenWaived,
                    seatRequest: seatRequest,
                    status: status,
                    note: note.trimmingCharacters(in: .whitespacesAndNewlines)
                )
                onSave(updated)
            } label: {
                Text("Salvar requerimentos")
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
            }
        }
        .campusReadableWidth(680)
    }
}

// MARK: - Sheet: Regras de Ajuste & Checklist do 1º Ajuste

internal struct DynamicSemesterRulesSheet: View {
    let matrix: DynamicCurriculumMatrix
    let completedCodes: Set<String>
    let overrides: [String: DynamicCourseOverride]
    let settings: DynamicGridRuleSettings
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let onSaveSettings: (DynamicGridRuleSettings) -> Void
    let onOpenCourseExceptions: (DynamicCourseNode) -> Void

    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    @State private var consecutiveWindow: Int
    @State private var weeklyLimit: Int
    @State private var extraHoursStatus: DynamicEnrollmentRequestStatus
    @State private var extraHoursNote: String

    private let defaultLimit: Int
    private let courseCode: String

    internal init(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: [String: DynamicCourseOverride],
        settings: DynamicGridRuleSettings,
        primaryAccent: Color,
        onPrimaryAccent: Color,
        onSaveSettings: @escaping (DynamicGridRuleSettings) -> Void,
        onOpenCourseExceptions: @escaping (DynamicCourseNode) -> Void
    ) {
        self.matrix = matrix
        self.completedCodes = completedCodes
        self.overrides = overrides
        self.settings = settings
        self.primaryAccent = primaryAccent
        self.onPrimaryAccent = onPrimaryAccent
        self.onSaveSettings = onSaveSettings
        self.onOpenCourseExceptions = onOpenCourseExceptions
        let courseDefault = DynamicGridEngine.ufopDefaultWeeklyHoursLimit(
            courseCode: matrix.courseCode,
            courseName: matrix.courseName
        )
        self.defaultLimit = courseDefault
        self.courseCode = matrix.courseCode
        _consecutiveWindow = State(initialValue: settings.consecutivePeriodWindow)
        _weeklyLimit = State(
            initialValue: settings.effectiveWeeklyLimit(
                forCourseCode: matrix.courseCode,
                defaultLimit: courseDefault
            )
        )
        _extraHoursStatus = State(initialValue: settings.extraWeeklyHoursRequestStatus)
        _extraHoursNote = State(initialValue: settings.extraWeeklyHoursNote)
    }

    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var boldBoost: Bool { appearance?.accessibility.boldTextBoost ?? false }
    private var minTouch: CGFloat { appearance?.accessibility.minTouchHeight ?? 48 }

    private var liveSettings: DynamicGridRuleSettings {
        var updated = settings.updatingWeeklyLimit(
            weeklyLimit,
            forCourseCode: courseCode,
            defaultLimit: defaultLimit
        )
        updated.consecutivePeriodWindow = DynamicGridRuleSettings.sanitizeWindow(consecutiveWindow)
        updated.extraWeeklyHoursRequestStatus = extraHoursStatus
        updated.extraWeeklyHoursNote = extraHoursNote.trimmingCharacters(in: .whitespacesAndNewlines)
        return updated
    }

    private var extraDelta: Int {
        max(0, weeklyLimit - defaultLimit)
    }

    var body: some View {
        let previewWindow = DynamicGridEngine.consecutiveWindowInfo(
            matrix: matrix,
            completedCodes: completedCodes,
            overrides: overrides,
            ruleSettings: liveSettings
        )
        let warningTone = CampusSemanticColors.warning(for: colorScheme)
        let infoTone = CampusSemanticColors.info(for: colorScheme)
        let sortedOverrides = overrides.values
            .filter { !$0.isEmpty }
            .sorted { $0.code < $1.code }

        let collegiateItems = sortedOverrides.filter { $0.consecutivePeriodWaived }
        let departmentItems = sortedOverrides.filter { $0.prerequisiteWaived || $0.seatRequest != .none }
        let matrixAdaptations = sortedOverrides.filter { $0.isRoleCustomized }
        let hasChecklistItems = extraDelta > 0 || !collegiateItems.isEmpty || !departmentItems.isEmpty || !matrixAdaptations.isEmpty

        CampusSheetScaffold(
            title: "Regras e 1º Ajuste",
            subtitle: "\(matrix.courseName) · limite padrão UFOP \(defaultLimit)h/sem",
            onClose: { dismiss() }
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.md) {
                    // Teto semanal + aumento de hora-aula
                    CampusSurfaceCard(cornerRadius: CampusRadius.control, padding: CampusSpacing.md) {
                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            HStack(spacing: CampusSpacing.xs) {
                                Text("LIMITE DE CARGA HORÁRIA SEMANAL")
                                    .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                    .accessibilityAddTraits(.isHeader)

                                Spacer(minLength: 4)

                                if extraDelta > 0 {
                                    Text("+\(extraDelta)h Aumento")
                                        .font(CampusTheme.tabularFont(size: 10.5, weight: .bold))
                                        .foregroundStyle(CampusTheme.accessibleTextColor(warningTone, scheme: colorScheme))
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 3)
                                        .background(Capsule(style: .continuous).fill(warningTone.opacity(colorScheme == .dark ? 0.22 : 0.14)))
                                }
                            }

                            Stepper(value: $weeklyLimit, in: 4...60, step: 2) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("\(weeklyLimit) horas semanais")
                                        .font(CampusTheme.tabularFont(size: 15, weight: .bold))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                    Text("Padrão UFOP\(courseCode.isEmpty ? " do curso" : " (\(courseCode))"): \(defaultLimit)h/sem · sincronizado com o Planejador.")
                                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                }
                            }

                            let limitOptions = DynamicGridRuleSettings.weeklyLimitChipOptions(
                                defaultLimit: defaultLimit,
                                currentLimit: weeklyLimit
                            )
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 6) {
                                    ForEach(limitOptions, id: \.self) { hours in
                                        let isSelected = weeklyLimit == hours
                                        let chipLabel = hours == defaultLimit ? "\(hours)h (padrão)" : "\(hours)h"
                                        Button {
                                            weeklyLimit = hours
                                        } label: {
                                            Text(chipLabel)
                                                .font(CampusTheme.tabularFont(size: 11.5, weight: .bold))
                                                .foregroundStyle(
                                                    isSelected
                                                        ? onPrimaryAccent
                                                        : CampusTheme.primaryText(for: colorScheme, highContrast: hc)
                                                )
                                                .padding(.horizontal, 12)
                                                .padding(.vertical, 6)
                                                .background(
                                                    Capsule(style: .continuous)
                                                        .fill(
                                                            isSelected
                                                                ? primaryAccent
                                                                : CampusTheme.secondarySurface(for: colorScheme, highContrast: hc)
                                                        )
                                                )
                                                .overlay(
                                                    Capsule(style: .continuous)
                                                        .strokeBorder(
                                                            isSelected ? primaryAccent : CampusTheme.cardBorder(for: colorScheme, highContrast: hc),
                                                            lineWidth: 1
                                                        )
                                                )
                                        }
                                        .buttonStyle(.plain)
                                        .minimumTouchTarget(minTouch)
                                        .accessibilityLabel("Definir limite semanal para \(hours) horas\(hours == defaultLimit ? ", padrão do curso" : "")")
                                        .accessibilityAddTraits(isSelected ? .isSelected : [])
                                    }
                                }
                            }

                            if weeklyLimit != defaultLimit {
                                Button {
                                    weeklyLimit = defaultLimit
                                } label: {
                                    Text("Restaurar padrão (\(defaultLimit)h)")
                                        .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme))
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                                .accessibilityLabel("Restaurar limite padrão de \(defaultLimit) horas semanais")
                            }

                            if extraDelta > 0 {
                                Divider()
                                    .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))

                                Text("Situação do pedido de aumento de hora-aula")
                                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                                Picker("Situação", selection: $extraHoursStatus) {
                                    ForEach(DynamicEnrollmentRequestStatus.allCases, id: \.self) { st in
                                        Text(st.label).tag(st)
                                    }
                                }
                                .pickerStyle(.segmented)

                                TextField("Observação do pedido (opcional)", text: $extraHoursNote, axis: .vertical)
                                    .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                                    .lineLimit(2...3)
                                    .padding(CampusSpacing.sm)
                                    .background(
                                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                                            .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc))
                                    )
                            }
                        }
                    }

                    // Janela de períodos consecutivos
                    CampusSurfaceCard(cornerRadius: CampusRadius.control, padding: CampusSpacing.md) {
                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            Text("PERÍODOS CONSECUTIVOS")
                                .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                                .accessibilityAddTraits(.isHeader)

                            Picker("Janela de períodos consecutivos", selection: $consecutiveWindow) {
                                Text("Off").tag(0)
                                Text("3").tag(3)
                                Text("4").tag(4)
                                Text("5").tag(5)
                                Text("6").tag(6)
                            }
                            .pickerStyle(.segmented)

                            if let rangeLabel = previewWindow.rangeLabel {
                                Text("Faixa regular atual: \(rangeLabel).")
                                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.accessibleTextColor(infoTone, scheme: colorScheme))
                            } else if consecutiveWindow == 0 {
                                Text("Alertas de períodos consecutivos desativados.")
                                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            } else {
                                Text("Nenhuma obrigatória pendente encontrada para calcular a janela.")
                                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            }
                        }
                    }

                    // Checklist do 1º Ajuste
                    VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                        Text("CHECKLIST DO 1º AJUSTE")
                            .font(CampusTypography.labelSmall(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                            .padding(.horizontal, 4)
                            .accessibilityAddTraits(.isHeader)

                        if !hasChecklistItems {
                            CampusSurfaceCard(cornerRadius: CampusRadius.control, padding: CampusSpacing.md) {
                                Text("Nenhum requerimento ativo ainda. Toque em uma disciplina bloqueada ou mantenha pressionado qualquer card para registrar quebras, vagas ou adaptações.")
                                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                        } else {
                            if extraDelta > 0 || !collegiateItems.isEmpty {
                                checklistSection(
                                    title: "Colegiado",
                                    systemImage: "building.columns.fill",
                                    accent: warningTone
                                ) {
                                    if extraDelta > 0 {
                                        HStack(spacing: CampusSpacing.sm) {
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text("Aumento de hora-aula (+\(extraDelta)h)")
                                                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                                Text("De \(defaultLimit)h para \(weeklyLimit)h semanais")
                                                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                            }
                                            Spacer()
                                            statusChip(extraHoursStatus)
                                        }
                                    }

                                    ForEach(collegiateItems) { item in
                                        checklistCourseRow(
                                            overrideItem: item,
                                            detail: "Quebra de períodos consecutivos"
                                        )
                                    }
                                }
                            }

                            if !departmentItems.isEmpty {
                                checklistSection(
                                    title: "Departamentos",
                                    systemImage: "person.2.fill",
                                    accent: infoTone
                                ) {
                                    ForEach(departmentItems) { item in
                                        let details: [String] = [
                                            item.prerequisiteWaived ? "Quebra de pré-requisito / CH" : nil,
                                            item.seatRequest != .none ? item.seatRequest.label : nil
                                        ].compactMap { $0 }
                                        checklistCourseRow(
                                            overrideItem: item,
                                            detail: details.joined(separator: " · ")
                                        )
                                    }
                                }
                            }

                            if !matrixAdaptations.isEmpty {
                                checklistSection(
                                    title: "Adaptações da matriz",
                                    systemImage: "arrow.triangle.branch",
                                    accent: primaryAccent
                                ) {
                                    ForEach(matrixAdaptations) { item in
                                        let suffix = item.roleOverride == .waived && !item.countsAsPrereqWhenWaived
                                            ? " (não conta como pré-req.)"
                                            : ""
                                        checklistCourseRow(
                                            overrideItem: item,
                                            detail: "Reclassificada como \(item.roleOverride.label)\(suffix)"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                .padding(CampusSpacing.lg)
            }
        } footer: {
            LiquidGlassPrimaryButton(
                tint: primaryAccent,
                foreground: onPrimaryAccent,
                minHeight: minTouch
            ) {
                onSaveSettings(liveSettings)
                dismiss()
            } label: {
                Text("Salvar regras")
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
            }
        }
        .campusReadableWidth(700)
    }

    private func checklistSection<Content: View>(
        title: String,
        systemImage: String,
        accent: Color,
        @ViewBuilder content: () -> Content
    ) -> some View {
        CampusSurfaceCard(cornerRadius: CampusRadius.control, tint: accent, padding: CampusSpacing.md) {
            VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                HStack(spacing: 6) {
                    Image(systemName: systemImage)
                        .font(CampusTheme.iconFont(size: 12, weight: .bold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(accent, scheme: colorScheme))
                        .accessibilityHidden(true)
                    Text(title)
                        .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                }
                content()
            }
        }
    }

    @ViewBuilder
    private func checklistCourseRow(overrideItem: DynamicCourseOverride, detail: String) -> some View {
        let course = matrix.course(forCode: overrideItem.code)
        let rowContent = HStack(spacing: CampusSpacing.sm) {
            VStack(alignment: .leading, spacing: 2) {
                Text(course.map { "\($0.code) · \($0.name)" } ?? "\(overrideItem.code) (fora da matriz atual)")
                    .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                    .foregroundStyle(
                        course == nil
                            ? CampusTheme.mutedText(for: colorScheme, highContrast: hc)
                            : CampusTheme.primaryText(for: colorScheme, highContrast: hc)
                    )
                    .lineLimit(1)
                Text(detail)
                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .lineLimit(2)
            }
            Spacer(minLength: 4)
            statusChip(overrideItem.status)
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())

        if let course {
            Button {
                onOpenCourseExceptions(course)
            } label: {
                rowContent
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("\(course.code), \(detail), status \(overrideItem.status.label)")
        } else {
            rowContent
                .opacity(0.65)
                .accessibilityElement(children: .combine)
                .accessibilityLabel("\(overrideItem.code), fora da matriz atual, \(detail), status \(overrideItem.status.label)")
        }
    }

    private func statusChip(_ status: DynamicEnrollmentRequestStatus) -> some View {
        let tone: Color = {
            switch status {
            case .draft: return CampusSemanticColors.neutral(for: colorScheme)
            case .requested: return CampusSemanticColors.info(for: colorScheme)
            case .approved: return CampusSemanticColors.success(for: colorScheme)
            case .denied: return CampusSemanticColors.danger(for: colorScheme)
            }
        }()
        return Text(status.label)
            .font(CampusTheme.font(size: 10, weight: .bold))
            .foregroundStyle(CampusTheme.accessibleTextColor(tone, scheme: colorScheme))
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(Capsule(style: .continuous).fill(tone.opacity(colorScheme == .dark ? 0.22 : 0.14)))
    }
}
