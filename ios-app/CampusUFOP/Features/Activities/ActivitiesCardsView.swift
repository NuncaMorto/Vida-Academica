import SwiftUI

// MARK: - Cartões de Avaliações, Agrupamento por Horizonte e Estado Vazio

internal struct ActivitiesListSectionView: View {
    let filteredItems: [AcademicActivityItem]
    let completedItems: [AcademicActivityItem]
    let horizons: [(horizon: ActivityHorizon, items: [AcademicActivityItem])]
    let onlyCompleted: Bool
    let isRegular: Bool
    let today: Date
    let calendar: Calendar
    @Binding var isCompletedExpanded: Bool
    let onAddAssessment: () -> Void
    let onSelectActivity: (AcademicActivityItem) -> Void
    let onToggleCompleted: (String) -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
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
        let hasAnyToShow = onlyCompleted ? !filteredItems.isEmpty : (!filteredItems.isEmpty || !completedItems.isEmpty)

        if !hasAnyToShow {
            CampusSurfaceCard(
                cornerRadius: CampusRadius.card,
                interactive: false,
                padding: 0
            ) {
                CampusEmptyState(
                    systemImage: "checkmark.seal.fill",
                    title: "Tudo em dia",
                    description: "Nenhuma atividade encontrada nos filtros selecionados.",
                    actionTitle: "Cadastrar Trabalho, Seminário ou Prova",
                    actionSystemImage: "plus.circle.fill",
                    onAction: onAddAssessment
                )
            }
        } else if onlyCompleted {
            ActivitiesCollectionView(
                items: filteredItems,
                isRegular: isRegular,
                today: today,
                calendar: calendar,
                onSelectActivity: onSelectActivity,
                onToggleCompleted: onToggleCompleted
            )
        } else {
            LazyVStack(alignment: .leading, spacing: CampusSpacing.md + 2) {
                ForEach(horizons, id: \.horizon.rawValue) { group in
                    LazyVStack(alignment: .leading, spacing: CampusSpacing.sm + 2) {
                        ActivityHorizonHeaderView(horizon: group.horizon, count: group.items.count)
                        ActivitiesCollectionView(
                            items: group.items,
                            isRegular: isRegular,
                            today: today,
                            calendar: calendar,
                            onSelectActivity: onSelectActivity,
                            onToggleCompleted: onToggleCompleted
                        )
                    }
                }

                if !completedItems.isEmpty {
                    Button {
                        withAnimation(.snappy) {
                            isCompletedExpanded.toggle()
                        }
                    } label: {
                        HStack(spacing: CampusSpacing.sm) {
                            Image(systemName: "checkmark.circle")
                                .font(CampusTheme.iconFont(size: 16, weight: .regular))
                                .foregroundStyle(CampusSemanticColors.successEmphasis(for: colorScheme))

                            Text("Concluídas")
                                .font(CampusTheme.font(size: 14, weight: .semibold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))

                            Text("\(completedItems.count)")
                                .font(CampusTheme.tabularFont(size: 12, weight: .medium, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                            Spacer()

                            CampusAccordionChevronCapsule(
                                isExpanded: isCompletedExpanded,
                                reduceMotion: appearance?.accessibility.reduceMotion ?? false
                            )
                        }
                        .padding(.horizontal, CampusSpacing.lg)
                        .padding(.vertical, CampusSpacing.sm + 2)
                        .frame(maxWidth: .infinity, minHeight: minTouch)
                        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)
                    }
                    .buttonStyle(ChevronCapsuleAccordionButtonStyle())
                    .accessibilityElement(children: .combine)
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityLabel("Atividades concluídas, \(completedItems.count)")
                    .accessibilityValue(isCompletedExpanded ? "Expandido" : "Recolhido")
                    .accessibilityHint(isCompletedExpanded ? "Toque para recolher" : "Toque para expandir")

                    if isCompletedExpanded {
                        ActivitiesCollectionView(
                            items: completedItems,
                            isRegular: isRegular,
                            today: today,
                            calendar: calendar,
                            onSelectActivity: onSelectActivity,
                            onToggleCompleted: onToggleCompleted
                        )
                    }
                }
            }
        }
    }
}

internal struct ActivitiesCollectionView: View {
    let items: [AcademicActivityItem]
    let isRegular: Bool
    let today: Date
    let calendar: Calendar
    let onSelectActivity: (AcademicActivityItem) -> Void
    let onToggleCompleted: (String) -> Void

    private var regularGridColumns: [GridItem] {
        [GridItem(.adaptive(minimum: 320), spacing: CampusSpacing.md + 2)]
    }

    var body: some View {
        if isRegular {
            LazyVGrid(columns: regularGridColumns, spacing: CampusSpacing.md) {
                ForEach(items) { item in
                    CampusSurfaceCard(
                        cornerRadius: CampusRadius.card,
                        interactive: true,
                        padding: CampusSpacing.xs
                    ) {
                        ActivityRowCardView(
                            item: item,
                            today: today,
                            calendar: calendar,
                            onSelect: { onSelectActivity(item) },
                            onToggleCompleted: { onToggleCompleted(item.id) }
                        )
                    }
                }
            }
        } else {
            CampusGroupedList(
                spacing: CampusSpacing.xs,
                cornerRadius: CampusRadius.grouped,
                padding: CampusSpacing.sm,
                showDividers: false
            ) {
                ForEach(items) { item in
                    ActivityRowCardView(
                        item: item,
                        today: today,
                        calendar: calendar,
                        onSelect: { onSelectActivity(item) },
                        onToggleCompleted: { onToggleCompleted(item.id) }
                    )
                }
            }
        }
    }
}

internal struct ActivityHorizonHeaderView: View {
    let horizon: ActivityHorizon
    let count: Int

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var accent: Color {
        activePalette.primary(for: colorScheme)
    }

    private var hc: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    var body: some View {
        let isOverdue = horizon == .overdue
        let overdueTint = CampusSemanticColors.overdue(for: colorScheme)
        let dotColor: Color = {
            switch horizon {
            case .overdue: return overdueTint
            case .thisWeek: return accent
            case .upcoming: return CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
            }
        }()

        HStack(spacing: CampusSpacing.sm) {
            Circle()
                .fill(dotColor)
                .frame(width: 6, height: 6)
                .accessibilityHidden(true)

            Text(horizon.rawValue)
                .font(CampusTheme.font(size: 14, weight: .semibold, boldBoost: boldBoost))
                .foregroundStyle(isOverdue ? overdueTint : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))

            Text("\(count)")
                .font(CampusTheme.tabularFont(size: 12, weight: .medium, boldBoost: boldBoost))
                .foregroundStyle(isOverdue ? overdueTint : CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
        }
        .padding(.top, CampusSpacing.xs)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }
}

internal struct ActivityRowCardView: View {
    let item: AcademicActivityItem
    let today: Date
    let calendar: Calendar
    let onSelect: () -> Void
    let onToggleCompleted: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var accent: Color {
        activePalette.primary(for: colorScheme)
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

    private var isOverdueItem: Bool {
        guard !item.isCompleted, let due = CampusStore.parseIsoDate(item.dueDate) else { return false }
        let dueStart = calendar.startOfDay(for: due)
        return dueStart < today
    }

    var body: some View {
        let itemColor = CampusTheme.departmentColor(for: item.colorKey)
        let isOverdue = isOverdueItem
        let overdueRed = CampusSemanticColors.overdue(for: colorScheme)
        let datePrimaryColor = isOverdue
            ? overdueRed
            : CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette)
        let dateSecondaryColor = isOverdue
            ? overdueRed
            : CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
        let displayTitle = formatAcademicAssessmentTitle(item.title)

        HStack(spacing: CampusSpacing.md) {
            Button(action: onSelect) {
                HStack(spacing: CampusSpacing.md) {
                    VStack(spacing: 1) {
                        Text(item.dueDay)
                            .font(CampusTheme.tabularFont(size: 16, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(datePrimaryColor)
                        Text(item.dueMonth)
                            .font(CampusTheme.font(size: 10, weight: .semibold, boldBoost: boldBoost))
                            .foregroundStyle(dateSecondaryColor)
                    }
                    .frame(width: 40)

                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 6) {
                            Circle()
                                .fill(itemColor)
                                .frame(width: 6, height: 6)
                                .accessibilityHidden(true)

                            Text("\(item.disciplineName) · \(item.kind)")
                                .font(CampusTheme.font(size: 12, weight: .medium, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .lineLimit(1)
                        }

                        Text(displayTitle)
                            .font(CampusTheme.font(size: 15, weight: .semibold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: activePalette))
                            .strikethrough(item.isCompleted)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)

                        Text(item.dueTime)
                            .font(CampusTheme.tabularFont(size: 12, weight: .regular, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
            .accessibilityElement(children: .combine)
            .accessibilityLabel("\(displayTitle), \(item.disciplineName), \(item.kind), entrega \(item.dueDay) \(item.dueMonth) às \(item.dueTime)\(isOverdue ? ", em atraso" : "")")

            Button(action: onToggleCompleted) {
                Image(systemName: item.isCompleted ? "checkmark.circle.fill" : "circle")
                    .font(CampusTheme.iconFont(size: 21, weight: .regular))
                    .foregroundStyle(item.isCompleted ? accent : CampusTheme.mutedText(for: colorScheme, highContrast: hc))
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel(item.isCompleted ? "Marcar como pendente" : "Marcar como concluída")
        }
        .padding(.horizontal, CampusSpacing.sm)
        .padding(.vertical, 8)
    }
}
