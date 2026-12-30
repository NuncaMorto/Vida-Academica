import SwiftUI

// MARK: - Shared Components

internal struct DisciplineDetailFeedbackBanner: View {
    let text: String
    let color: Color
    let icon: String
    let highContrast: Bool

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            Image(systemName: icon)
                .font(CampusTheme.iconFont(size: 13, weight: .bold))
                .foregroundStyle(color)
                .padding(.top, 2)

            Text(text)
                .font(CampusTheme.font(size: 12, weight: .semibold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(10)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(color.opacity(colorScheme == .dark ? 0.20 : 0.12))
        )
    }
}

internal struct DisciplineDetailTextField: View {
    let placeholder: String
    @Binding var text: String
    let highContrast: Bool

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let activeAccent = appearance?.accentColor ?? .red
        TextField(placeholder, text: $text)
            .font(CampusTheme.font(size: 14, weight: .regular))
            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
            .padding(.horizontal, CampusSpacing.md)
            .padding(.vertical, 11)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                    .fill(activeAccent.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.55 : 0.45))
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                    .strokeBorder(
                        highContrast
                            ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activeAccent)
                            : activeAccent.outlineVariant(for: colorScheme).opacity(0.55),
                        lineWidth: highContrast ? 1.5 : 1
                    )
            )
    }
}

// MARK: - Top Bar & Header

internal struct DisciplineDetailTopBar: View {
    let summary: DisciplineSummaryCard
    let deptColor: Color
    let primaryAccent: Color
    let isEadCourse: Bool
    let highContrast: Bool
    let minTouch: CGFloat
    let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let activeAccent = appearance?.accentColor ?? .red
        let deptAcronym = CampusStore.departmentAcronym(from: summary.department)
        let metaLine: String = {
            var parts: [String] = []
            if !summary.code.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                parts.append(summary.code.trimmingCharacters(in: .whitespacesAndNewlines))
            } else if !deptAcronym.isEmpty {
                parts.append(deptAcronym)
            }
            if !summary.semester.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                parts.append(summary.semester)
            }
            if isEadCourse {
                parts.append("EAD")
            }
            return parts.joined(separator: " · ")
        }()

        HStack(spacing: CampusSpacing.sm) {
            HStack(spacing: 6) {
                Circle()
                    .fill(deptColor)
                    .frame(width: 6, height: 6)
                    .accessibilityHidden(true)

                Text(metaLine)
                    .font(CampusTheme.tabularFont(size: 13, weight: .semibold))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(1)
            }

            Spacer()

            Button {
                onClose()
            } label: {
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 14, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(width: 36, height: 36)
                    .background(
                        Circle()
                            .fill(activeAccent.surface2(for: colorScheme).opacity(0.78))
                    )
                    .overlay {
                        if highContrast {
                            Circle()
                                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activeAccent), lineWidth: 1.5)
                        }
                    }
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Fechar")
        }
    }
}

internal struct DisciplineDetailHeaderSection: View {
    let summary: DisciplineSummaryCard
    let highContrast: Bool

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let cleanProfessor = summary.professor.trimmingCharacters(in: .whitespacesAndNewlines)

        VStack(alignment: .leading, spacing: 6) {
            Text(summary.name)
                .font(CampusTheme.font(size: 27, weight: .bold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

            if !cleanProfessor.isEmpty {
                Label(cleanProfessor, systemImage: "person.fill")
                    .font(CampusTheme.font(size: 14, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }

            Text("\(summary.workloadHours)h · Limite \(summary.maxAbsences) faltas")
                .font(CampusTheme.tabularFont(size: 13, weight: .medium))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
        }
    }
}

internal struct DisciplineDetailLocationShortcutRow: View {
    let locationText: String
    let scheduleLabel: String?
    let deptColor: Color
    let primaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    let onTap: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    var body: some View {
        let activeAccent = appearance?.accentColor ?? .red
        let highlight = activeAccent.highlight(for: colorScheme)
        let reduceMotion = systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)

        Button {
            onTap()
        } label: {
            HStack(spacing: CampusSpacing.md) {
                CampusLeadingIcon(systemImage: "mappin.and.ellipse", size: 18, tint: highlight)

                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text("Prédio / Sala")
                            .font(CampusTheme.font(size: 11, weight: .semibold))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))

                        if let scheduleLabel, !scheduleLabel.isEmpty {
                            Text("· \(scheduleLabel)")
                                .font(CampusTheme.tabularFont(size: 11, weight: .medium))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        }
                    }

                    Text(locationText)
                        .font(CampusTheme.font(size: 14, weight: .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                }

                Spacer(minLength: 6)

                HStack(spacing: 4) {
                    Text("Mapa")
                        .font(CampusTheme.font(size: 12, weight: .semibold))
                    Image(systemName: "chevron.right")
                        .font(CampusTheme.iconFont(size: 11, weight: .semibold))
                }
                .foregroundStyle(highlight)
            }
            .padding(CampusSpacing.lg)
            .frame(maxWidth: .infinity, alignment: .leading)
            .liquidGlassCard(cornerRadius: CampusRadius.card, interactive: true, highContrast: highContrast)
        }
        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
        .minimumTouchTarget(minTouch)
        .campusHoverLift()
        .accessibilityLabel("Prédio / Sala: \(locationText). Ver no mapa")
    }
}

// MARK: - Absence Report Card

internal struct DisciplineAbsenceReportCard: View {
    let summary: DisciplineSummaryCard
    let deptColor: Color
    let highContrast: Bool
    var onUpdateAbsences: ((Int) -> Void)? = nil

    @Environment(\.colorScheme) private var colorScheme
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @State private var showManualAlert: Bool = false
    @State private var manualDraft: String = ""

    var body: some View {
        let riskLevel = CampusTheme.semanticAbsenceRiskLevel(currentAbsences: summary.currentAbsences, maxAbsences: summary.maxAbsences)
        let riskColor = CampusTheme.semanticAbsenceRiskColor(currentAbsences: summary.currentAbsences, maxAbsences: summary.maxAbsences, scheme: colorScheme)
        let barColor = riskLevel > 0 ? riskColor : deptColor
        let progress = summary.maxAbsences > 0 ? min(1.0, max(0.0, Double(summary.currentAbsences) / Double(summary.maxAbsences))) : 0
        let remaining = max(0, summary.maxAbsences - summary.currentAbsences)
        let accentObj = appearance?.accentColor ?? .red

        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .center, spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Controle de Faltas")
                        .font(CampusTheme.font(size: 13, weight: .semibold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                    Button {
                        manualDraft = "\(summary.currentAbsences)"
                        showManualAlert = true
                    } label: {
                        HStack(alignment: .firstTextBaseline, spacing: 3) {
                            Text("\(summary.currentAbsences)")
                                .font(CampusTheme.tabularFont(size: 30, weight: .bold))
                                .foregroundStyle(riskLevel > 0 ? riskColor : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            Text("/ \(summary.maxAbsences) faltas")
                                .font(CampusTheme.tabularFont(size: 15, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            if onUpdateAbsences != nil {
                                Image(systemName: "pencil")
                                    .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                                    .foregroundStyle(accentObj.primary(for: colorScheme))
                                    .padding(.leading, 3)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                    .disabled(onUpdateAbsences == nil)
                    .accessibilityLabel("Editar total de faltas manualmente: \(summary.currentAbsences) de \(summary.maxAbsences)")
                }

                Spacer()

                if let onUpdateAbsences {
                    HStack(spacing: 8) {
                        Button {
                            onUpdateAbsences(max(0, summary.currentAbsences - 1))
                        } label: {
                            Image(systemName: "minus")
                                .font(CampusTheme.iconFont(size: 14, weight: .bold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                .frame(width: 40, height: 40)
                                .background(Circle().fill(accentObj.surface1(for: colorScheme)))
                        }
                        .buttonStyle(.plain)
                        .disabled(summary.currentAbsences <= 0)
                        .opacity(summary.currentAbsences <= 0 ? 0.45 : 1)
                        .minimumTouchTarget(48)
                        .accessibilityLabel("Diminuir falta")

                        Button {
                            onUpdateAbsences(summary.currentAbsences + 1)
                        } label: {
                            Image(systemName: "plus")
                                .font(CampusTheme.iconFont(size: 14, weight: .bold))
                                .foregroundStyle(accentObj.textOnHighlightSurface(for: colorScheme))
                                .frame(width: 40, height: 40)
                                .background(Circle().fill(accentObj.surface2(for: colorScheme)))
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(48)
                        .accessibilityLabel("Adicionar falta")
                    }
                } else {
                    HStack(spacing: 5) {
                        Image(systemName: riskLevel > 0
                            ? CampusTheme.semanticAbsenceRiskIcon(currentAbsences: summary.currentAbsences, maxAbsences: summary.maxAbsences)
                            : "checkmark.shield.fill")
                            .font(CampusTheme.iconFont(size: 12, weight: .bold))
                        Text(riskLevel > 0
                            ? CampusTheme.semanticAbsenceRiskLabel(currentAbsences: summary.currentAbsences, maxAbsences: summary.maxAbsences)
                            : "Em dia")
                            .font(CampusTheme.font(size: 12, weight: .bold))
                    }
                    .foregroundStyle(riskLevel > 0 ? riskColor : CampusTheme.accessibleTextColor(deptColor, scheme: colorScheme))
                    .padding(.horizontal, 11)
                    .padding(.vertical, 6)
                    .background(
                        Capsule(style: .continuous)
                            .fill((riskLevel > 0 ? riskColor : deptColor).opacity(colorScheme == .dark ? 0.22 : 0.14))
                    )
                }
            }

            GeometryReader { proxy in
                ZStack(alignment: .leading) {
                    Capsule(style: .continuous)
                        .fill(accentObj.outlineVariant(for: colorScheme).opacity(0.45))
                        .frame(height: 5)

                    if progress > 0 {
                        Capsule(style: .continuous)
                            .fill(barColor)
                            .frame(width: max(8, proxy.size.width * progress), height: 5)
                    }
                }
            }
            .frame(height: 5)

            HStack {
                Text(remaining == 1 ? "Margem restante: 1 falta" : "Margem restante: \(remaining) faltas")
                    .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                Spacer()

                Text("Canceladas: \(summary.cancelledClasses)")
                    .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
            }
        }
        .padding(CampusSpacing.lg)
        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: highContrast)
        .alert("Editar faltas", isPresented: $showManualAlert) {
            TextField("Quantidade de faltas", text: $manualDraft)
                #if os(iOS)
                .keyboardType(.numberPad)
                #endif
            Button("Salvar") {
                if let parsed = Int(manualDraft.trimmingCharacters(in: .whitespacesAndNewlines)) {
                    onUpdateAbsences?(max(0, parsed))
                }
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Informe o total de faltas acumuladas em \(summary.name).")
        }
    }
}

// MARK: - EAD Modalidade & Plano de Ensino (PDF)

internal struct DisciplineEadAndSyllabusCard: View {
    @Binding var isEadBinding: Bool
    let isStoreAvailable: Bool
    let primaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    let syllabusErrorMessage: String?
    let syllabusWarningMessage: String?
    let syllabusReportMessage: String?
    let onImportSyllabus: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let activeAccent = appearance?.accentColor ?? .red
        let highlight = activeAccent.highlight(for: colorScheme)

        VStack(alignment: .leading, spacing: CampusSpacing.lg) {
            Toggle(isOn: $isEadBinding) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Disciplina a distância (EAD)")
                        .font(CampusTheme.font(size: 14, weight: .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))

                    Text("Exibe \"A distância (EAD)\" em vez de prédio e sala.")
                        .font(CampusTheme.font(size: 12))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
            }
            .tint(primaryAccent)
            .disabled(!isStoreAvailable)

            VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                Text("Plano de Ensino (PDF)")
                    .font(CampusTheme.font(size: 14, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))

                Text("Importe o PDF do plano de ensino para cadastrar provas, seminários e trabalhos automaticamente. O arquivo é processado em memória e excluído.")
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                Button {
                    onImportSyllabus()
                } label: {
                    HStack(spacing: CampusSpacing.sm) {
                        Image(systemName: "doc.text.magnifyingglass")
                            .font(CampusTheme.iconFont(size: 14, weight: .medium))
                        Text("Importar Plano de Ensino (PDF)")
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                    }
                    .foregroundStyle(highlight)
                    .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .fill(activeAccent.surface2(for: colorScheme))
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .strokeBorder(
                                highContrast
                                    ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: activeAccent)
                                    : activeAccent.outlineVariant(for: colorScheme).opacity(0.6),
                                lineWidth: highContrast ? 1.5 : 1
                            )
                    )
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .disabled(!isStoreAvailable)
            }

            if let syllabusErrorMessage {
                DisciplineDetailFeedbackBanner(text: syllabusErrorMessage, color: CampusSemanticColors.destructive(for: colorScheme), icon: "xmark.octagon.fill", highContrast: highContrast)
            }

            if let syllabusWarningMessage {
                DisciplineDetailFeedbackBanner(text: syllabusWarningMessage, color: CampusSemanticColors.warningVivid(for: colorScheme), icon: "exclamationmark.triangle.fill", highContrast: highContrast)
            }

            if let syllabusReportMessage {
                DisciplineDetailFeedbackBanner(text: syllabusReportMessage, color: primaryAccent, icon: "checkmark.seal.fill", highContrast: highContrast)
            }
        }
        .padding(CampusSpacing.lg)
        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: highContrast)
    }
}

// MARK: - Absence History

internal struct DisciplineAbsenceHistorySection: View {
    let courseName: String
    let history: [AbsenceHistoryEntry]
    let highContrast: Bool

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Histórico de faltas e cancelamentos")
                .font(CampusTheme.font(size: 17, weight: .bold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

            if history.isEmpty {
                Text("As marcações salvas no check-in da Agenda para \(courseName) aparecem aqui.")
                    .font(CampusTheme.font(size: 13))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(14)
                    .liquidGlassCard(cornerRadius: 16, highContrast: highContrast)
            } else {
                VStack(spacing: 8) {
                    ForEach(history) { entry in
                        DisciplineAbsenceHistoryRow(entry: entry, highContrast: highContrast)
                    }
                }
            }
        }
    }
}

private struct DisciplineAbsenceHistoryRow: View {
    let entry: AbsenceHistoryEntry
    let highContrast: Bool

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let isAbsent = entry.status == .absent
        let destructiveTone = CampusSemanticColors.destructive(for: colorScheme)
        let badgeForeground = isAbsent ? destructiveTone : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast)
        let badgeBackground = isAbsent
            ? destructiveTone.opacity(colorScheme == .dark ? 0.22 : 0.12)
            : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast)

        HStack(spacing: 12) {
            Image(systemName: isAbsent ? "xmark.circle.fill" : "slash.circle.fill")
                .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                .foregroundStyle(badgeForeground)

            VStack(alignment: .leading, spacing: 2) {
                Text(entry.formattedDate)
                    .font(CampusTheme.tabularFont(size: 14, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                Text(entry.timeRangeLabel)
                    .font(CampusTheme.tabularFont(size: 12, weight: .regular))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }

            Spacer(minLength: 6)

            Text(entry.badgeTitle)
                .font(CampusTheme.font(size: 11, weight: .bold))
                .foregroundStyle(badgeForeground)
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .background(Capsule(style: .continuous).fill(badgeBackground))
                .lineLimit(1)
        }
        .padding(12)
        .liquidGlassCard(cornerRadius: 16, highContrast: highContrast)
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Editable Notes & Destructive Course Removal

internal struct DisciplineNotesSection: View {
    @Binding var notesText: String
    let highContrast: Bool

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Anotações")
                    .font(CampusTheme.font(size: 17, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                Spacer()

                Text("Salvo automaticamente")
                    .font(CampusTheme.font(size: 11, weight: .medium))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
            }

            TextEditor(text: $notesText)
                .font(CampusTheme.font(size: 15))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                .scrollContentBackground(.hidden)
                .frame(minHeight: 96)
                .padding(12)
                .liquidGlassCard(cornerRadius: 16, highContrast: highContrast)
        }
    }
}

internal struct DisciplineDeleteCourseButton: View {
    let courseName: String
    let minTouch: CGFloat
    let onRequestDelete: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Button(role: .destructive) {
            onRequestDelete()
        } label: {
            let destructiveTone = CampusSemanticColors.destructive(for: colorScheme)
            HStack(spacing: 8) {
                Image(systemName: "trash")
                    .font(CampusTheme.iconFont(size: 14, weight: .medium))
                Text("Remover disciplina")
                    .font(CampusTheme.font(size: 15, weight: .semibold))
            }
            .foregroundStyle(destructiveTone)
            .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .fill(destructiveTone.opacity(colorScheme == .dark ? 0.16 : 0.08))
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .strokeBorder(destructiveTone.opacity(0.28), lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Remover disciplina \(courseName)")
    }
}
