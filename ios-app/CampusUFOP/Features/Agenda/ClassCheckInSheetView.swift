import SwiftUI

public struct ClassCheckInSheetView: View {
    public let detail: ClassCheckInDetail
    public let courseCode: String?
    public let currentAbsences: Int?
    public let maxAbsences: Int?
    public let onSave: (AttendanceStatus, DepartmentColorKey) -> Void
    public let onCancel: () -> Void
    public let onOpenLocationInMap: (() -> Void)?

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    @State private var selectedStatus: AttendanceStatus
    @State private var selectedColorKey: DepartmentColorKey
    @State private var noteText: String = ""

    public init(
        detail: ClassCheckInDetail,
        courseCode: String? = nil,
        currentAbsences: Int? = nil,
        maxAbsences: Int? = nil,
        onSave: @escaping (AttendanceStatus, DepartmentColorKey) -> Void,
        onCancel: @escaping () -> Void,
        onOpenLocationInMap: (() -> Void)? = nil
    ) {
        self.detail = detail
        self.courseCode = courseCode
        self.currentAbsences = currentAbsences
        self.maxAbsences = maxAbsences
        self.onSave = onSave
        self.onCancel = onCancel
        self.onOpenLocationInMap = onOpenLocationInMap
        self._selectedStatus = State(initialValue: detail.selectedStatus)
        self._selectedColorKey = State(initialValue: detail.selectedColorKey)
    }

    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var boldBoost: Bool { appearance?.accessibility.boldTextBoost ?? false }
    private var largeTouchTargets: Bool { appearance?.accessibility.largeTouchTargets ?? false }
    private var minTouch: CGFloat { appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget }
    private var reduceMotion: Bool { (appearance?.accessibility.reduceMotion ?? false) || systemReduceMotion }
    private var accentColorObj: CampusAccentColor { appearance?.accentColor ?? .red }

    public var body: some View {
        let surfaceBg = CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: accentColorObj)

        VStack(spacing: 0) {
            headerSection
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.lg)
                .padding(.bottom, CampusSpacing.md)

            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    locationAndProfessorRow
                    statusSelectorSection
                    absenceBalanceBar
                    noteFieldSection
                    colorPickerSection
                }
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.xs)
                .padding(.bottom, CampusSpacing.xl)
            }

            primaryCtaFooter
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.md)
                .padding(.bottom, CampusSpacing.xl)
        }
        .background(surfaceBg.ignoresSafeArea())
        .presentationCornerRadius(CampusRadius.sheet)
        .preferredColorScheme(appearance?.resolvedColorScheme)
    }

    // MARK: - Compact Header

    private var headerSection: some View {
        let deptColor = CampusTheme.departmentColor(for: selectedColorKey)
        let closeVisualSize: CGFloat = largeTouchTargets ? 44 : 36
        let codeOrDept = (courseCode?.trimmingCharacters(in: .whitespacesAndNewlines)).flatMap { $0.isEmpty ? nil : $0 }
            ?? CampusStore.departmentAcronym(from: detail.department)
        let trimmedLocation = detail.location.trimmingCharacters(in: .whitespacesAndNewlines)
        let captionParts: [String] = [
            codeOrDept,
            compactDateCaption(detail.fullDateLabel),
            detail.timeRange,
            trimmedLocation.isEmpty ? nil : trimmedLocation
        ].compactMap { $0 }

        return HStack(alignment: .top, spacing: CampusSpacing.md) {
            VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                HStack(spacing: 6) {
                    Circle()
                        .fill(deptColor)
                        .frame(width: 8, height: 8)
                        .accessibilityHidden(true)

                    Text(captionParts.joined(separator: " · "))
                        .font(CampusTypography.tabular(size: 12, weight: .medium, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .lineLimit(2)
                }

                Text(detail.disciplineName)
                    .font(CampusTypography.headlineSmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accentColorObj))
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityAddTraits(.isHeader)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            Button(action: onCancel) {
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 14, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .frame(width: closeVisualSize, height: closeVisualSize)
                    .background(
                        Circle()
                            .fill(accentColorObj.surface2(for: colorScheme).opacity(0.85))
                    )
                    .overlay {
                        if hc {
                            Circle()
                                .strokeBorder(
                                    CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: accentColorObj),
                                    lineWidth: 1.5
                                )
                        }
                    }
                    .frame(minWidth: minTouch, minHeight: minTouch)
                    .contentShape(Rectangle())
            }
            .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
            .accessibilityLabel("Fechar")
        }
    }

    // MARK: - Inline Map / Professor Metadata (Calm, No Extra Card Box)

    @ViewBuilder
    private var locationAndProfessorRow: some View {
        let cleanProfessor = detail.professor.trimmingCharacters(in: .whitespacesAndNewlines)
        let isEad = CampusStore.isEadText(detail.location)
        let hasMapAction = !isEad && onOpenLocationInMap != nil

        if !cleanProfessor.isEmpty || hasMapAction {
            HStack(spacing: CampusSpacing.md) {
                if !cleanProfessor.isEmpty {
                    HStack(spacing: 6) {
                        Image(systemName: "person")
                            .font(CampusTheme.iconFont(size: 13, weight: .regular))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .accessibilityHidden(true)

                        Text(cleanProfessor)
                            .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .lineLimit(1)
                    }
                }

                Spacer(minLength: CampusSpacing.xs)

                if hasMapAction, let onOpenLocationInMap {
                    Button(action: onOpenLocationInMap) {
                        HStack(spacing: 4) {
                            Image(systemName: "mappin.and.ellipse")
                                .font(CampusTheme.iconFont(size: 12, weight: .medium))
                            Text("Ver no mapa")
                                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                            Image(systemName: "chevron.right")
                                .font(CampusTheme.iconFont(size: 11, weight: .semibold))
                        }
                        .foregroundStyle(accentColorObj.highlight(for: colorScheme))
                        .frame(minHeight: minTouch)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .accessibilityLabel("Ver \(detail.location) no mapa")
                }
            }
        }
    }

    // MARK: - 3 Equal-Width Status Cards ("Situação desta aula")

    private var statusSelectorSection: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            Text("Situação desta aula")
                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

            HStack(spacing: CampusSpacing.sm) {
                ForEach(AttendanceStatus.allCases) { status in
                    statusOptionCard(for: status)
                }
            }
        }
    }

    private func statusOptionCard(for status: AttendanceStatus) -> some View {
        let isSelected = selectedStatus == status
        let primary = accentColorObj.primary(for: colorScheme)
        let highlight = accentColorObj.highlight(for: colorScheme)
        let shape = RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)

        let dotColor: Color = {
            switch status {
            case .attending:
                return CampusSemanticColors.successEmphasis(for: colorScheme)
            case .absent:
                return CampusSemanticColors.danger(for: colorScheme)
            case .cancelled:
                return CampusSemanticColors.warningAmber(for: colorScheme)
            }
        }()

        let shortLabel: String = {
            switch status {
            case .attending: return "Presente"
            case .absent: return "Falta"
            case .cancelled: return "Cancelada"
            }
        }()

        let fillColor = isSelected
            ? accentColorObj.surface2(for: colorScheme)
            : CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: accentColorObj)

        let borderColor = isSelected
            ? primary
            : CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: accentColorObj)

        return Button {
            if reduceMotion {
                selectedStatus = status
            } else {
                withAnimation(CampusMotion.spatialSnappy(false)) {
                    selectedStatus = status
                }
            }
        } label: {
            VStack(spacing: CampusSpacing.sm) {
                Circle()
                    .fill(dotColor)
                    .frame(width: 9, height: 9)
                    .accessibilityHidden(true)

                Text(shortLabel)
                    .font(CampusTypography.font(size: 13, weight: isSelected ? .bold : .medium, boldBoost: boldBoost))
                    .foregroundStyle(
                        isSelected
                            ? highlight
                            : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accentColorObj)
                    )
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)
            }
            .padding(.horizontal, CampusSpacing.sm)
            .padding(.vertical, CampusSpacing.md)
            .frame(maxWidth: .infinity, minHeight: max(68, minTouch + 16))
            .background(shape.fill(fillColor))
            .overlay(
                shape.strokeBorder(borderColor, lineWidth: isSelected ? 1.5 : (hc ? 1.5 : 1))
            )
            .contentShape(shape)
        }
        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
        .accessibilityLabel(shortLabel)
        .accessibilityAddTraits(isSelected ? [.isSelected] : [])
    }

    // MARK: - Compact Horizontal "Saldo após salvar" Bar

    private var absenceBalanceBar: some View {
        let shape = RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
        let balanceInfo = projectedAbsenceSummary

        return HStack(spacing: CampusSpacing.sm) {
            Text("Saldo após salvar")
                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

            Spacer(minLength: CampusSpacing.xs)

            HStack(spacing: 6) {
                Circle()
                    .fill(balanceInfo.dotColor)
                    .frame(width: 7, height: 7)
                    .accessibilityHidden(true)

                Text(balanceInfo.summaryText)
                    .font(CampusTypography.tabular(size: 12, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accentColorObj))
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)
            }
        }
        .padding(.horizontal, CampusSpacing.md)
        .padding(.vertical, CampusSpacing.md)
        .frame(maxWidth: .infinity)
        .background(shape.fill(accentColorObj.surface2(for: colorScheme)))
        .overlay {
            if hc {
                shape.strokeBorder(
                    CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: accentColorObj),
                    lineWidth: 1.5
                )
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Saldo após salvar: \(balanceInfo.summaryText)")
    }

    private var projectedAbsenceSummary: (summaryText: String, dotColor: Color) {
        if let current = currentAbsences, let maxVal = maxAbsences, maxVal > 0 {
            let delta = (selectedStatus == .absent ? 1 : 0) - (detail.selectedStatus == .absent ? 1 : 0)
            let projected = max(0, current + delta)
            let ratio = Double(projected) / Double(maxVal)
            let statusText: String
            let dotColor: Color
            if projected >= maxVal {
                statusText = "Limite atingido"
                dotColor = CampusSemanticColors.danger(for: colorScheme)
            } else if ratio >= 0.75 {
                statusText = "Atenção"
                dotColor = CampusSemanticColors.warningAmber(for: colorScheme)
            } else {
                statusText = "Seguro"
                dotColor = CampusSemanticColors.successEmphasis(for: colorScheme)
            }
            return ("\(projected)/\(maxVal) faltas · \(statusText)", dotColor)
        }

        switch selectedStatus {
        case .attending:
            return ("Sem falta registrada", CampusSemanticColors.successEmphasis(for: colorScheme))
        case .absent:
            return ("+1 falta na disciplina", CampusSemanticColors.danger(for: colorScheme))
        case .cancelled:
            return ("Não conta como falta", CampusSemanticColors.warningAmber(for: colorScheme))
        }
    }

    // MARK: - Optional Note Field

    private var noteFieldSection: some View {
        let shape = RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
        return VStack(alignment: .leading, spacing: CampusSpacing.xs + 2) {
            Text("Observação (opcional)")
                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

            TextField("Ex.: entrega de lista, atestado, revisão", text: $noteText)
                .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accentColorObj))
                .padding(.horizontal, CampusSpacing.md)
                .frame(minHeight: minTouch)
                .background(shape.fill(CampusTheme.cardBackground(for: colorScheme, highContrast: hc, accent: accentColorObj)))
                .overlay(
                    shape.strokeBorder(
                        CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: accentColorObj),
                        lineWidth: hc ? 1.5 : 1
                    )
                )
                .accessibilityLabel("Observação opcional sobre esta aula")
        }
    }

    // MARK: - Department Color Swatches

    private var colorPickerSection: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            Text("Cor da disciplina")
                .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

            HStack(spacing: CampusSpacing.md) {
                ForEach(DepartmentColorKey.allCases) { key in
                    let isSelected = key == selectedColorKey
                    let swatchColor = CampusTheme.departmentColor(for: key)

                    Button {
                        if reduceMotion {
                            selectedColorKey = key
                        } else {
                            withAnimation(CampusMotion.spatialSnappy(false)) {
                                selectedColorKey = key
                            }
                        }
                    } label: {
                        ZStack {
                            Circle()
                                .fill(swatchColor)
                                .frame(width: 28, height: 28)

                            if isSelected {
                                Circle()
                                    .strokeBorder(Color.white, lineWidth: 2)
                                    .frame(width: 22, height: 22)

                                Image(systemName: "checkmark")
                                    .font(CampusTheme.iconFont(size: 10, weight: .bold))
                                    .foregroundStyle(.white)
                            }
                        }
                        .padding(3)
                        .overlay(
                            Circle()
                                .strokeBorder(isSelected ? swatchColor : Color.clear, lineWidth: 1.5)
                        )
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel(key.accessibilityLabel)
                    .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                }

                Spacer()
            }
        }
    }

    // MARK: - Primary CTA Footer

    private var primaryCtaLabel: String {
        switch selectedStatus {
        case .attending: return "Confirmar presença"
        case .absent: return "Registrar falta"
        case .cancelled: return "Marcar cancelada"
        }
    }

    private var primaryCtaFooter: some View {
        let primary = accentColorObj.primary(for: colorScheme)
        let onPrimary = accentColorObj.onPrimary(for: colorScheme)
        let shape = RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)

        return Button {
            onSave(selectedStatus, selectedColorKey)
        } label: {
            HStack(spacing: CampusSpacing.sm) {
                Image(systemName: "checkmark")
                    .font(CampusTheme.iconFont(size: 15, weight: .semibold))
                    .accessibilityHidden(true)

                Text(primaryCtaLabel)
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
            }
            .foregroundStyle(onPrimary)
            .frame(maxWidth: .infinity, minHeight: max(50, minTouch))
            .background(shape.fill(primary))
            .contentShape(shape)
        }
        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
        .accessibilityLabel(primaryCtaLabel)
    }

    // MARK: - Helpers

    private func compactDateCaption(_ fullLabel: String) -> String {
        let trimmed = fullLabel.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty { return "Hoje" }
        if let commaIdx = trimmed.firstIndex(of: ",") {
            return String(trimmed[..<commaIdx]).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return trimmed
    }
}

#Preview("ClassCheckInSheetView - Light") {
    let store = CampusStore()
    if let detail = store.getClassCheckInDetail(agendaItemId: "ter-17-calc-ii") {
        ClassCheckInSheetView(
            detail: detail,
            courseCode: "MTM123",
            currentAbsences: 2,
            maxAbsences: 15,
            onSave: { _, _ in },
            onCancel: {}
        )
        .preferredColorScheme(.light)
    }
}

#Preview("ClassCheckInSheetView - Dark") {
    let store = CampusStore()
    if let detail = store.getClassCheckInDetail(agendaItemId: "ter-17-calc-ii") {
        ClassCheckInSheetView(
            detail: detail,
            courseCode: "MTM123",
            currentAbsences: 2,
            maxAbsences: 15,
            onSave: { _, _ in },
            onCancel: {}
        )
        .preferredColorScheme(.dark)
    }
}
