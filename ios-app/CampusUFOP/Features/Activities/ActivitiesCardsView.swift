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
                            Image(systemName: "checkmark.circle.fill")
                                .font(CampusTheme.iconFont(size: 15, weight: .semibold))
                                .foregroundStyle(CampusSemanticColors.successEmphasis(for: colorScheme))

                            Text("Concluídas")
                                .font(CampusTheme.font(size: 14, weight: .bold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                            Text("\(completedItems.count)")
                                .font(CampusTheme.tabularFont(size: 11, weight: .bold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .padding(.horizontal, CampusSpacing.sm)
                                .padding(.vertical, 2)
                                .background(Capsule().fill(activePalette.surface1(for: colorScheme)))

                            Spacer()

                            CampusAccordionChevronCapsule(
                                isExpanded: isCompletedExpanded,
                                reduceMotion: appearance?.accessibility.reduceMotion ?? false
                            )
                        }
                        .padding(.horizontal, CampusSpacing.md + 2)
                        .padding(.vertical, CampusSpacing.sm + 2)
                        .frame(maxWidth: .infinity, minHeight: minTouch)
                        .liquidGlassCard(highContrast: hc, useSurface2: true)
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
            LazyVGrid(columns: regularGridColumns, spacing: CampusSpacing.md + 2) {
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
        } else {
            LazyVStack(spacing: CampusSpacing.md) {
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
                .frame(width: 8, height: 8)

            Text(horizon.rawValue)
                .font(CampusTheme.font(size: 14, weight: .bold, boldBoost: boldBoost))
                .foregroundStyle(isOverdue ? overdueTint : CampusTheme.primaryText(for: colorScheme, highContrast: hc))

            Text("\(count)")
                .font(CampusTheme.tabularFont(size: 11, weight: .bold, boldBoost: boldBoost))
                .foregroundStyle(isOverdue ? overdueTint : CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .padding(.horizontal, CampusSpacing.sm)
                .padding(.vertical, 2)
                .background(
                    Capsule().fill(
                        isOverdue
                            ? overdueTint.opacity(colorScheme == .dark ? 0.22 : 0.14)
                            : activePalette.surface2(for: colorScheme)
                    )
                )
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

    private var accent: Color {
        (appearance?.accentColor ?? .red).primary(for: colorScheme)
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

    private var overdueDaysCount: Int? {
        guard !item.isCompleted, let due = CampusStore.parseIsoDate(item.dueDate) else { return nil }
        let dueStart = calendar.startOfDay(for: due)
        guard dueStart < today else { return nil }
        let diff = calendar.dateComponents([.day], from: dueStart, to: today).day ?? 0
        return diff > 0 ? diff : nil
    }

    var body: some View {
        let itemColor = CampusTheme.departmentColor(for: item.colorKey)
        let overdueCount = overdueDaysCount
        let isOverdue = overdueCount != nil
        let overdueRed = CampusSemanticColors.overdue(for: colorScheme)
        let badgeTint = isOverdue ? overdueRed : itemColor
        let displayTitle = formatAcademicAssessmentTitle(item.title)

        Button(action: onSelect) {
            AccentBarCardContainer(
                accentColor: badgeTint,
                highContrast: hc,
                useSurface2: false,
                borderOverrideColor: isOverdue ? overdueRed.opacity(colorScheme == .dark ? 0.45 : 0.30) : nil
            ) {
                HStack(spacing: CampusSpacing.md) {
                    VStack(spacing: 1) {
                        Text(item.dueDay)
                            .font(CampusTheme.tabularFont(size: 16, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(badgeTint)
                        Text(item.dueMonth)
                            .font(CampusTheme.font(size: 10, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(badgeTint)
                    }
                    .frame(width: 46, height: 46)
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.control - 2, style: .continuous)
                            .fill(isOverdue ? overdueRed.opacity(0.14) : CampusTheme.departmentSoftTint(for: item.colorKey, scheme: colorScheme))
                    )

                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 6) {
                            Text(item.disciplineName)
                                .font(CampusTheme.font(size: 12, weight: .semibold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.accessibleTextColor(itemColor, scheme: colorScheme))
                                .lineLimit(1)

                            Text("•")
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))

                            Text(item.kind)
                                .font(CampusTheme.font(size: 11, weight: .bold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                            if let overdueCount {
                                Text("Há \(overdueCount)d")
                                    .font(CampusTheme.tabularFont(size: 10, weight: .bold, boldBoost: boldBoost))
                                    .foregroundStyle(overdueRed)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 1)
                                    .background(Capsule().fill(overdueRed.opacity(0.14)))
                            }
                        }

                        Text(displayTitle)
                            .font(CampusTheme.font(size: 15, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .strikethrough(item.isCompleted)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)

                        Text(item.categoryLabel)
                            .font(CampusTheme.tabularFont(size: 12, weight: .regular, boldBoost: boldBoost))
                            .foregroundStyle(isOverdue ? overdueRed : CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    }

                    Spacer()

                    Button(action: onToggleCompleted) {
                        Image(systemName: item.isCompleted ? "checkmark.circle.fill" : "circle")
                            .font(CampusTheme.iconFont(size: 22, weight: .semibold))
                            .foregroundStyle(item.isCompleted ? accent : CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel(item.isCompleted ? "Marcar como pendente" : "Marcar como concluída")
                }
            }
        }
        .buttonStyle(.plain)
        .campusHoverLift()
    }
}
