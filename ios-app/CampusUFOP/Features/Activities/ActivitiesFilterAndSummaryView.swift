import SwiftUI

// MARK: - Cabeçalho, Barra de Filtros e Horizontes de Atividades

internal enum ActivityHorizon: String, CaseIterable {
    case overdue = "Em atraso"
    case thisWeek = "Esta semana"
    case upcoming = "Próximos prazos"
}

internal struct ActivitiesHeaderView: View {
    let semesterFilter: String
    let pendingCount: Int
    let completedCount: Int
    let onAddAssessment: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var accent: Color {
        activePalette.primary(for: colorScheme)
    }

    private var onPrimary: Color {
        activePalette.onPrimary(for: colorScheme)
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    var body: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.xs) {
            Text("SEMESTRE \(semesterFilter)")
                .font(CampusTheme.tabularFont(size: 11, weight: .bold, boldBoost: boldBoost))
                .tracking(1.5)
                .foregroundStyle(CampusTheme.accessibleTextColor(accent, scheme: colorScheme, accent: activePalette))

            CampusPageHeader(
                title: "Atividades",
                subtitle: "\(pendingCount) pendentes · \(completedCount) concluídas"
            ) {
                Button(action: onAddAssessment) {
                    HStack(spacing: 5) {
                        Image(systemName: "plus")
                            .font(CampusTheme.iconFont(size: 11, weight: .bold))
                        Text("Novo prazo")
                            .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                    }
                    .foregroundStyle(onPrimary)
                    .padding(.horizontal, CampusSpacing.md)
                    .padding(.vertical, 7)
                    .liquidGlassCapsule(selected: true, accent: accent, highContrast: hc)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .campusHoverLift()
                .accessibilityLabel("Adicionar avaliação ou prazo")
            }
        }
    }
}

internal struct ActivitiesFilterBarView: View {
    let activityTypes: [String]
    let availableDisciplineNames: [String]
    let typeFilterButtonLabel: String
    @Binding var selectedTypes: Set<String>
    @Binding var onlyCompleted: Bool
    @Binding var selectedDisciplineFilter: String

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var accent: Color {
        activePalette.primary(for: colorScheme)
    }

    private var onPrimary: Color {
        activePalette.onPrimary(for: colorScheme)
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    var body: some View {
        let hasActiveTypeFilter = !selectedTypes.isEmpty || onlyCompleted
        let hasActiveCourseFilter = selectedDisciplineFilter != "Todas as disciplinas"

        LiquidGlassGroup(spacing: CampusSpacing.sm) {
            HStack(spacing: CampusSpacing.sm) {
                Menu {
                    Section("Tipos (selecione um ou mais)") {
                        ForEach(activityTypes, id: \.self) { type in
                            Button {
                                if selectedTypes.contains(type) {
                                    selectedTypes.remove(type)
                                } else {
                                    selectedTypes.insert(type)
                                }
                            } label: {
                                Label(
                                    type == "Prova" ? "Provas" : (type == "Trabalho" ? "Trabalhos" : "Seminários"),
                                    systemImage: selectedTypes.contains(type) ? "checkmark.square.fill" : "square"
                                )
                            }
                        }
                    }

                    Section("Estado") {
                        Button {
                            onlyCompleted.toggle()
                        } label: {
                            Label("Concluídas", systemImage: onlyCompleted ? "checkmark.square.fill" : "square")
                        }
                    }

                    if hasActiveTypeFilter {
                        Button(role: .destructive) {
                            selectedTypes.removeAll()
                            onlyCompleted = false
                        } label: {
                            Label("Mostrar todos os tipos", systemImage: "arrow.counterclockwise")
                        }
                    }
                } label: {
                    HStack(spacing: 6) {
                        Text(typeFilterButtonLabel)
                            .font(CampusTheme.font(size: 12, weight: .semibold, boldBoost: boldBoost))
                            .foregroundStyle(
                                hasActiveTypeFilter
                                    ? onPrimary
                                    : CampusTheme.primaryText(for: colorScheme, highContrast: hc)
                            )
                            .lineLimit(1)
                        Image(systemName: "chevron.down")
                            .font(CampusTheme.iconFont(size: 10, weight: .bold))
                            .foregroundStyle(
                                hasActiveTypeFilter
                                    ? onPrimary
                                    : CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
                            )
                    }
                    .padding(.horizontal, CampusSpacing.md)
                    .padding(.vertical, CampusSpacing.sm)
                    .liquidGlassCapsule(selected: hasActiveTypeFilter, accent: accent, highContrast: hc)
                }
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Filtrar por tipo de atividade: \(typeFilterButtonLabel)")

                Menu {
                    ForEach(availableDisciplineNames, id: \.self) { name in
                        Button {
                            selectedDisciplineFilter = name
                        } label: {
                            HStack {
                                Text(name)
                                if selectedDisciplineFilter == name {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }
                    }
                } label: {
                    HStack(spacing: 6) {
                        Text(selectedDisciplineFilter)
                            .font(CampusTheme.font(size: 12, weight: .semibold, boldBoost: boldBoost))
                            .foregroundStyle(
                                hasActiveCourseFilter
                                    ? onPrimary
                                    : CampusTheme.primaryText(for: colorScheme, highContrast: hc)
                            )
                            .lineLimit(1)
                        Image(systemName: "chevron.down")
                            .font(CampusTheme.iconFont(size: 10, weight: .bold))
                            .foregroundStyle(
                                hasActiveCourseFilter
                                    ? onPrimary
                                    : CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
                            )
                    }
                    .padding(.horizontal, CampusSpacing.md)
                    .padding(.vertical, CampusSpacing.sm)
                    .liquidGlassCapsule(selected: hasActiveCourseFilter, accent: accent, highContrast: hc)
                }
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Filtrar por disciplina: \(selectedDisciplineFilter)")

                Spacer(minLength: 0)
            }
        }
    }
}

internal struct ActivitiesFilterSheetView: View {
    let activityTypes: [String]
    let availableDisciplineNames: [String]
    @Binding var selectedTypes: Set<String>
    @Binding var onlyCompleted: Bool
    @Binding var selectedDisciplineFilter: String
    let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    private var activeCount: Int {
        ActivitiesView.countActiveFilters(
            selectedTypes: selectedTypes,
            onlyCompleted: onlyCompleted,
            selectedDiscipline: selectedDisciplineFilter
        )
    }

    var body: some View {
        CampusSheetScaffold(
            title: "Filtros de atividades",
            subtitle: "Refine por tipo, status e disciplina",
            onClose: onClose
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.xl) {
                    if activeCount > 0 {
                        HStack {
                            Spacer()
                            Button {
                                selectedTypes.removeAll()
                                onlyCompleted = false
                                selectedDisciplineFilter = "Todas as disciplinas"
                            } label: {
                                Text("Limpar filtros")
                                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                    .foregroundStyle(activePalette.highlight(for: colorScheme))
                            }
                            .buttonStyle(.plain)
                            .minimumTouchTarget(minTouch)
                        }
                    }

                    VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                        Text("Tipo de atividade")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme))

                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 110), spacing: CampusSpacing.sm)], alignment: .leading, spacing: CampusSpacing.sm) {
                            ForEach(activityTypes, id: \.self) { type in
                                let label = type == "Prova" ? "Provas" : (type == "Trabalho" ? "Trabalhos" : "Seminários")
                                CampusFilterChip(
                                    title: label,
                                    isSelected: selectedTypes.contains(type)
                                ) {
                                    if selectedTypes.contains(type) {
                                        selectedTypes.remove(type)
                                    } else {
                                        selectedTypes.insert(type)
                                    }
                                }
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                        Text("Status")
                            .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme))

                        CampusFilterChip(
                            title: "Somente concluídas",
                            isSelected: onlyCompleted
                        ) {
                            onlyCompleted.toggle()
                        }
                    }

                    if availableDisciplineNames.count > 1 {
                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            Text("Disciplina")
                                .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme))

                            VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                                ForEach(availableDisciplineNames, id: \.self) { name in
                                    CampusFilterChip(
                                        title: name,
                                        isSelected: selectedDisciplineFilter == name
                                    ) {
                                        selectedDisciplineFilter = name
                                    }
                                }
                            }
                        }
                    }
                }
                .padding(CampusSpacing.lg)
            }
        } footer: {
            Button(action: onClose) {
                Text("Concluir")
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                    .foregroundStyle(activePalette.onPrimary(for: colorScheme))
                    .frame(maxWidth: .infinity, minHeight: max(46, minTouch))
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.chip, style: .continuous)
                            .fill(activePalette.primary(for: colorScheme))
                    )
            }
            .buttonStyle(.plain)
        }
    }
}
