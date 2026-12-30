import SwiftUI

// MARK: - Assessments & Deadlines Section

internal struct DisciplineAssessmentsSection: View {
    let courseName: String
    let colorKey: DepartmentColorKey
    let assessments: [AssessmentItem]
    let deptColor: Color
    let highContrast: Bool
    let minTouch: CGFloat
    @Binding var isAddingAssessment: Bool
    @Binding var newAssessmentTitle: String
    @Binding var newAssessmentKind: String
    @Binding var newAssessmentDueDate: Date
    @Binding var newAssessmentDueTime: String
    let onSubmitAssessment: () -> Void
    let onToggleAssessment: (String) -> Void
    let onDeleteAssessment: (String) -> Void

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
                        isAddingAssessment.toggle()
                    } else {
                        withAnimation(CampusMotion.standard(false)) {
                            isAddingAssessment.toggle()
                        }
                    }
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: isAddingAssessment ? "xmark" : "plus")
                            .font(CampusTheme.iconFont(size: 11, weight: .semibold))
                        Text(isAddingAssessment ? "Fechar" : "Novo prazo")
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
                .accessibilityLabel("Adicionar avaliação")
            }

            if isAddingAssessment {
                DisciplineAddAssessmentCard(
                    courseName: courseName,
                    deptColor: deptColor,
                    highContrast: highContrast,
                    newAssessmentTitle: $newAssessmentTitle,
                    newAssessmentKind: $newAssessmentKind,
                    newAssessmentDueDate: $newAssessmentDueDate,
                    newAssessmentDueTime: $newAssessmentDueTime,
                    onSubmit: onSubmitAssessment
                )
            }

            if assessments.isEmpty {
                Text("Nenhuma avaliação registrada. Use \"Novo prazo\" ou importe o Plano de Ensino.")
                    .font(CampusTheme.font(size: 13))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.vertical, CampusSpacing.sm)
            } else {
                VStack(spacing: CampusSpacing.sm) {
                    ForEach(assessments) { item in
                        DisciplineAssessmentRow(
                            item: item,
                            colorKey: colorKey,
                            deptColor: deptColor,
                            highContrast: highContrast,
                            minTouch: minTouch,
                            onToggle: { onToggleAssessment(item.id) },
                            onDelete: { onDeleteAssessment(item.id) }
                        )
                    }
                }
            }
        }
    }
}

private struct DisciplineAddAssessmentCard: View {
    let courseName: String
    let deptColor: Color
    let highContrast: Bool
    @Binding var newAssessmentTitle: String
    @Binding var newAssessmentKind: String
    @Binding var newAssessmentDueDate: Date
    @Binding var newAssessmentDueTime: String
    let onSubmit: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    private let assessmentKinds = ["Trabalho", "Seminário", "Prova"]

    var body: some View {
        let activeAccent = appearance?.accentColor ?? .red
        let primary = activeAccent.primary(for: colorScheme)
        let onPrimary = activeAccent.onPrimary(for: colorScheme)

        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            HStack(spacing: 6) {
                Circle()
                    .fill(deptColor)
                    .frame(width: 6, height: 6)
                    .accessibilityHidden(true)

                Text("Nova avaliação · \(courseName)")
                    .font(CampusTheme.font(size: 13, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                    .lineLimit(1)
            }

            CampusSegmentedControl(
                items: assessmentKinds,
                selectedItem: newAssessmentKind,
                label: { $0 },
                onSelect: { newAssessmentKind = $0 }
            )

            DisciplineDetailTextField(placeholder: "Título (ex.: Prova 1, Seminário)", text: $newAssessmentTitle, highContrast: highContrast)

            HStack(spacing: 10) {
                DatePicker("Data", selection: $newAssessmentDueDate, displayedComponents: .date)
                    .labelsHidden()
                    .tint(primary)
                    .environment(\.locale, Locale(identifier: "pt_BR"))

                DisciplineDetailTextField(placeholder: "Horário (18:00)", text: $newAssessmentDueTime, highContrast: highContrast)
            }

            LiquidGlassPrimaryButton(tint: primary, foreground: onPrimary, minHeight: 48) {
                onSubmit()
            } label: {
                Text("Salvar avaliação")
                    .font(CampusTheme.font(size: 14, weight: .bold))
            }
        }
        .padding(CampusSpacing.lg)
        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: highContrast)
    }
}

private struct DisciplineAssessmentRow: View {
    let item: AssessmentItem
    let colorKey: DepartmentColorKey
    let deptColor: Color
    let highContrast: Bool
    let minTouch: CGFloat
    let onToggle: () -> Void
    let onDelete: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    var body: some View {
        let activeAccent = appearance?.accentColor ?? .red
        let primary = activeAccent.primary(for: colorScheme)
        let reduceMotion = systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)

        HStack(spacing: CampusSpacing.md) {
            VStack(spacing: 1) {
                Text(item.dayNumber)
                    .font(CampusTheme.tabularFont(size: 16, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))

                Text(item.monthShort)
                    .font(CampusTheme.font(size: 10, weight: .semibold))
                    .tracking(0.6)
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }
            .frame(width: 40)

            VStack(alignment: .leading, spacing: 2) {
                Text(formatAcademicAssessmentTitle(item.title))
                    .font(CampusTheme.font(size: 14, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                    .strikethrough(item.completed, color: CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))

                Text(item.subtitle.isEmpty ? item.kind : "\(item.kind) · \(item.subtitle)")
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(1)
            }

            Spacer()

            Button {
                if reduceMotion {
                    onToggle()
                } else {
                    withAnimation(CampusMotion.fast(false)) {
                        onToggle()
                    }
                }
            } label: {
                Image(systemName: item.completed ? "checkmark.circle.fill" : "circle")
                    .font(CampusTheme.iconFont(size: 21, weight: .regular))
                    .foregroundStyle(item.completed ? primary : CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel(item.completed ? "Desmarcar conclusão" : "Marcar avaliação como concluída")
        }
        .padding(.vertical, 6)
        .contextMenu {
            Button {
                onToggle()
            } label: {
                Label(
                    item.completed ? "Marcar como pendente" : "Marcar como concluída",
                    systemImage: item.completed ? "arrow.uturn.backward.circle" : "checkmark.circle"
                )
            }

            Button(role: .destructive) {
                onDelete()
            } label: {
                Label("Excluir avaliação", systemImage: "trash")
            }
        }
    }
}
