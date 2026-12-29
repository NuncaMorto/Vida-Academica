import SwiftUI

internal struct DynamicGridFeedbackBanner: Equatable {
    enum Kind: Equatable {
        case blocked
        case cascade
        case info
    }

    let kind: Kind
    let title: String
    let detail: String?
}

internal struct DynamicGridSemanticPalette {
    let completed: Color
    let available: Color
    let locked: Color

    static func resolve(for scheme: ColorScheme) -> DynamicGridSemanticPalette {
        DynamicGridSemanticPalette(
            completed: CampusSemanticColors.successEmphasis(for: scheme),
            available: CampusSemanticColors.info(for: scheme),
            locked: CampusSemanticColors.locked(for: scheme)
        )
    }
}

// MARK: - Compact Liquid Glass Header Card

internal struct DynamicGridHeaderCard: View {
    let matrix: DynamicCurriculumMatrix
    let summary: DynamicGridSummary
    let autoResolution: DynamicMatrixResolution?
    let windowInfo: DynamicConsecutiveWindowInfo
    let effectiveWeeklyLimit: Int
    let extraWeeklyHours: Int
    let requestsCount: Int
    let isCollapsed: Bool
    let isVerticalOrientation: Bool
    let primaryAccent: Color
    let palette: DynamicGridSemanticPalette
    let highContrast: Bool
    let reduceMotion: Bool
    let minTouch: CGFloat
    let onOpenMatrixPicker: () -> Void
    let onOpenRulesSheet: () -> Void
    let onToggleCollapsed: () -> Void
    let onSelectOrientation: (String) -> Void
    let onRequestClear: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let rulesPillLabel = requestsCount > 0
            ? "Requerimentos · \(requestsCount)"
            : "Regras · \(effectiveWeeklyLimit)h"
        let overflowActions: [CampusOverflowAction] = [
            CampusOverflowAction(
                id: "rules",
                title: "Regras e requerimentos",
                systemImage: "slider.horizontal.3"
            ) {
                onOpenRulesSheet()
            },
            CampusOverflowAction(
                id: "orientation",
                title: isVerticalOrientation ? "Orientação horizontal" : "Orientação vertical",
                systemImage: isVerticalOrientation ? "rectangle.split.3x1" : "rectangle.split.1x2"
            ) {
                onSelectOrientation(isVerticalOrientation ? "horizontal" : "vertical")
            },
            CampusOverflowAction(
                id: "clear-grid",
                title: "Limpar disciplinas marcadas",
                systemImage: "trash",
                role: .destructive,
                isDisabled: summary.completedCount == 0
            ) {
                onRequestClear()
            }
        ]

        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            if isCollapsed {
                HStack(spacing: CampusSpacing.sm) {
                    VStack(alignment: .leading, spacing: CampusSpacing.xs) {
                        Text("\(summary.completedHours)/\(summary.totalGridHours)h (\(summary.completionPercent)%) · \(summary.completedCount)/\(summary.totalCount)")
                            .font(CampusTheme.tabularFont(size: 12, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .lineLimit(1)

                        GeometryReader { proxy in
                            ZStack(alignment: .leading) {
                                Capsule(style: .continuous)
                                    .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))

                                Capsule(style: .continuous)
                                    .fill(primaryAccent)
                                    .frame(
                                        width: max(
                                            summary.completedHours > 0 ? 6 : 0,
                                            proxy.size.width * summary.progressFraction
                                        )
                                    )
                            }
                        }
                        .frame(height: 5)
                        .accessibilityHidden(true)
                    }

                    Button {
                        onToggleCollapsed()
                    } label: {
                        Image(systemName: "chevron.down")
                            .font(CampusTheme.iconFont(size: 13, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .frame(width: 40, height: 40)
                            .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: highContrast)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Expandir controles da grade dinâmica")

                    CampusOverflowMenu(actions: overflowActions)
                }
            } else {
                // Toolbar superior: máximo 3 ações visíveis (Seletor de matriz, Recolher, Overflow ⋯)
                HStack(spacing: CampusSpacing.sm) {
                    Button {
                        onOpenMatrixPicker()
                    } label: {
                        HStack(spacing: 6) {
                            VStack(alignment: .leading, spacing: 1) {
                                Text(matrix.courseName)
                                    .font(CampusTheme.font(size: 14, weight: .bold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                    .lineLimit(1)

                                Text(matrix.curriculumLabel)
                                    .font(CampusTheme.font(size: 11, weight: .semibold))
                                    .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme))
                                    .lineLimit(1)
                            }

                            Spacer(minLength: 4)

                            Image(systemName: "chevron.down")
                                .font(CampusTheme.iconFont(size: 11, weight: .bold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        }
                        .padding(.horizontal, CampusSpacing.md)
                        .padding(.vertical, 6)
                        .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: highContrast)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Selecionar matriz curricular, atual: \(matrix.courseName), \(matrix.curriculumLabel)")

                    Button {
                        onToggleCollapsed()
                    } label: {
                        Image(systemName: "chevron.up")
                            .font(CampusTheme.iconFont(size: 13, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .frame(width: 40, height: 40)
                            .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: highContrast)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Recolher controles da grade dinâmica")

                    CampusOverflowMenu(actions: overflowActions)
                }

                VStack(alignment: .leading, spacing: 5) {
                    HStack(alignment: .center, spacing: CampusSpacing.xs) {
                        Text("\(summary.completedHours)/\(summary.totalGridHours)h (\(summary.completionPercent)%) · \(summary.completedCount)/\(summary.totalCount)")
                            .font(CampusTheme.tabularFont(size: 12, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .lineLimit(1)

                        Spacer(minLength: 4)

                        Button {
                            onOpenRulesSheet()
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: requestsCount > 0 ? "doc.text.fill" : "slider.horizontal.3")
                                    .font(CampusTheme.iconFont(size: 10.5, weight: .bold))
                                    .accessibilityHidden(true)
                                Text(rulesPillLabel)
                                    .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                                    .lineLimit(1)
                            }
                            .foregroundStyle(
                                requestsCount > 0
                                    ? CampusTheme.accessibleTextColor(CampusSemanticColors.warning(for: colorScheme), scheme: colorScheme)
                                    : CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme)
                            )
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(
                                Capsule(style: .continuous)
                                    .fill(
                                        (requestsCount > 0
                                            ? CampusSemanticColors.warning(for: colorScheme)
                                            : primaryAccent)
                                        .opacity(colorScheme == .dark ? 0.20 : 0.12)
                                    )
                            )
                            .overlay(
                                Capsule(style: .continuous)
                                    .strokeBorder(
                                        (requestsCount > 0
                                            ? CampusSemanticColors.warning(for: colorScheme)
                                            : primaryAccent)
                                        .opacity(0.45),
                                        lineWidth: 1
                                    )
                            )
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel(
                            {
                                let codeTag = matrix.courseCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                                let courseContext = codeTag.isEmpty ? "" : " de \(codeTag)"
                                return requestsCount > 0
                                    ? "\(requestsCount) requerimentos ativos\(courseContext). Abrir regras e checklist do ajuste."
                                    : "Regras da grade\(courseContext), limite semanal de \(effectiveWeeklyLimit) horas. Abrir regras e requerimentos."
                            }()
                        )
                    }

                    GeometryReader { proxy in
                        ZStack(alignment: .leading) {
                            Capsule(style: .continuous)
                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))

                            Capsule(style: .continuous)
                                .fill(primaryAccent)
                                .frame(
                                    width: max(
                                        summary.completedHours > 0 ? 8 : 0,
                                        proxy.size.width * summary.progressFraction
                                    )
                                )
                                .animation(
                                    reduceMotion ? nil : .spring(response: 0.3, dampingFraction: 0.85),
                                    value: summary.completedHours
                                )
                        }
                    }
                    .frame(height: 8)
                    .accessibilityHidden(true)

                    Text("Grade: \(summary.completedHours)/\(summary.totalGridHours)h · Compl./TCC: \(matrix.requiredActivitiesHours)h · Total: \(matrix.totalCourseHours)h")
                        .font(CampusTheme.tabularFont(size: 11, weight: .medium))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(2)

                    if let rangeLabel = windowInfo.rangeLabel {
                        Text("Janela regular: \(rangeLabel)\(extraWeeklyHours > 0 ? " · +\(extraWeeklyHours)h aumento semanal" : "")")
                            .font(CampusTheme.tabularFont(size: 10.5, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .lineLimit(1)
                    } else if extraWeeklyHours > 0 {
                        let codeTag = matrix.courseCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                        let prefix = codeTag.isEmpty ? "Limite semanal" : "Limite semanal (\(codeTag))"
                        Text("\(prefix): \(effectiveWeeklyLimit)h (+\(extraWeeklyHours)h aumento)")
                            .font(CampusTheme.tabularFont(size: 10.5, weight: .medium))
                            .foregroundStyle(CampusTheme.accessibleTextColor(CampusSemanticColors.warning(for: colorScheme), scheme: colorScheme))
                            .lineLimit(1)
                    }

                    if let resolution = autoResolution, resolution.matrix.id == matrix.id, let note = resolution.note {
                        Text(note)
                            .font(CampusTheme.font(size: 10.5, weight: .semibold))
                            .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme))
                            .lineLimit(resolution.isCourseMatched ? 2 : 3)
                    }
                }

                HStack(spacing: CampusSpacing.md) {
                    legendDot(label: "Concluída", color: palette.completed, icon: "checkmark.circle.fill")
                    legendDot(label: "Disponível", color: palette.available, icon: "circle")
                    legendDot(label: "Bloqueada", color: palette.locked, icon: "lock.fill")
                    Spacer(minLength: 0)
                }
            }
        }
        .padding(isCollapsed ? CampusSpacing.md : CampusSpacing.lg)
        .liquidGlassCard(cornerRadius: isCollapsed ? CampusRadius.control : CampusRadius.card, tint: primaryAccent, highContrast: highContrast)
    }

    private func legendDot(label: String, color: Color, icon: String) -> some View {
        let accessible = CampusTheme.accessibleTextColor(color, scheme: colorScheme)
        return HStack(spacing: CampusSpacing.xs) {
            Image(systemName: icon)
                .font(CampusTheme.iconFont(size: 10.5, weight: .bold))
                .foregroundStyle(accessible)
            Text(label)
                .font(CampusTheme.font(size: 11, weight: .semibold))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
        }
    }
}

// MARK: - 2D Scrollable Grid (Horizontal & Vertical Modes)

internal struct DynamicGridContentView: View {
    let matrix: DynamicCurriculumMatrix
    let completedSet: Set<String>
    let evaluations: [String: DynamicCourseEvaluation]
    let overrides: [String: DynamicCourseOverride]
    let windowInfo: DynamicConsecutiveWindowInfo
    let isVerticalOrientation: Bool
    let isRegular: Bool
    let cardWidth: CGFloat
    let cardHeight: CGFloat
    let gridSpacing: CGFloat
    let primaryAccent: Color
    let palette: DynamicGridSemanticPalette
    let highContrast: Bool
    let minTouch: CGFloat
    let onTapCourse: (DynamicCourseNode) -> Void
    let onLongPressCourse: (DynamicCourseNode) -> Void
    let onTapPeriod: (Int) -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let touchTarget = max(48, minTouch)
        if isVerticalOrientation {
            VStack(alignment: .leading, spacing: 12) {
                ForEach(1...max(1, matrix.totalPeriods), id: \.self) { period in
                    let periodCourses = matrix.courses(inPeriod: period)
                    let doneCount = periodCourses.filter { completedSet.contains($0.code) }.count
                    let periodHours = periodCourses.reduce(0) { $0 + $1.workloadHours }
                    let allDone = !periodCourses.isEmpty && doneCount == periodCourses.count
                    let exceedsWindow = windowInfo.maxRegularPeriod.map { period > $0 } ?? false
                    let counterColor = allDone
                        ? CampusTheme.accessibleTextColor(palette.completed, scheme: colorScheme)
                        : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast)

                    VStack(alignment: .leading, spacing: 8) {
                        Button {
                            onTapPeriod(period)
                        } label: {
                            HStack(spacing: 8) {
                                Text("\(period)º Período")
                                    .font(CampusTheme.font(size: 12, weight: .bold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                                Text("\(doneCount)/\(periodCourses.count) · \(periodHours)h")
                                    .font(CampusTheme.tabularFont(size: 11, weight: .semibold))
                                    .foregroundStyle(counterColor)

                                if exceedsWindow {
                                    Text("Fora da janela")
                                        .font(CampusTheme.font(size: 9.5, weight: .bold))
                                        .foregroundStyle(CampusTheme.accessibleTextColor(CampusSemanticColors.warning(for: colorScheme), scheme: colorScheme))
                                }
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .liquidGlassCapsule(selected: false, accent: allDone ? palette.completed : (exceedsWindow ? CampusSemanticColors.warning(for: colorScheme) : primaryAccent), interactive: true, highContrast: highContrast)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(touchTarget)
                        .accessibilityLabel("\(period)º Período, \(doneCount) de \(periodCourses.count) disciplinas concluídas, \(periodHours) horas\(exceedsWindow ? ", fora da janela de períodos consecutivos" : "")")
                        .accessibilityHint(
                            allDone
                                ? "Todas as disciplinas deste período já estão concluídas."
                                : "Toque para concluir as disciplinas disponíveis deste período."
                        )

                        HStack(alignment: .top, spacing: gridSpacing) {
                            ForEach(periodCourses) { course in
                                let key = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                                DynamicGridCourseCard(
                                    course: course,
                                    evaluation: evaluations[key],
                                    courseOverride: overrides[key],
                                    cardWidth: cardWidth,
                                    cardHeight: cardHeight,
                                    palette: palette,
                                    highContrast: highContrast,
                                    onTap: { onTapCourse(course) },
                                    onLongPress: { onLongPressCourse(course) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            HStack(alignment: .top, spacing: isRegular ? 14 : 10) {
                ForEach(1...max(1, matrix.totalPeriods), id: \.self) { period in
                    let periodCourses = matrix.courses(inPeriod: period)
                    let doneCount = periodCourses.filter { completedSet.contains($0.code) }.count
                    let allDone = !periodCourses.isEmpty && doneCount == periodCourses.count
                    let exceedsWindow = windowInfo.maxRegularPeriod.map { period > $0 } ?? false
                    let counterColor = allDone
                        ? CampusTheme.accessibleTextColor(palette.completed, scheme: colorScheme)
                        : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast)

                    VStack(alignment: .leading, spacing: gridSpacing) {
                        Button {
                            onTapPeriod(period)
                        } label: {
                            HStack(spacing: 4) {
                                Text("\(period)º Per.")
                                    .font(CampusTheme.font(size: 12, weight: .bold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                if exceedsWindow {
                                    Image(systemName: "exclamationmark.triangle.fill")
                                        .font(CampusTheme.iconFont(size: 9.5, weight: .bold))
                                        .foregroundStyle(CampusTheme.accessibleTextColor(CampusSemanticColors.warning(for: colorScheme), scheme: colorScheme))
                                        .accessibilityHidden(true)
                                }
                                Spacer(minLength: 4)
                                Text("\(doneCount)/\(periodCourses.count)")
                                    .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                                    .foregroundStyle(counterColor)
                            }
                            .padding(.horizontal, 12)
                            .frame(width: cardWidth, height: 34)
                            .liquidGlassCapsule(selected: false, accent: allDone ? palette.completed : (exceedsWindow ? CampusSemanticColors.warning(for: colorScheme) : primaryAccent), interactive: true, highContrast: highContrast)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(touchTarget)
                        .accessibilityLabel("\(period)º Período, \(doneCount) de \(periodCourses.count) disciplinas concluídas\(exceedsWindow ? ", fora da janela de períodos consecutivos" : "")")
                        .accessibilityHint(
                            allDone
                                ? "Todas as disciplinas deste período já estão concluídas."
                                : "Toque para concluir as disciplinas disponíveis deste período."
                        )

                        VStack(spacing: gridSpacing) {
                            ForEach(periodCourses) { course in
                                let key = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                                DynamicGridCourseCard(
                                    course: course,
                                    evaluation: evaluations[key],
                                    courseOverride: overrides[key],
                                    cardWidth: cardWidth,
                                    cardHeight: cardHeight,
                                    palette: palette,
                                    highContrast: highContrast,
                                    onTap: { onTapCourse(course) },
                                    onLongPress: { onLongPressCourse(course) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// MARK: - Course Node Card

internal struct DynamicGridCourseCard: View {
    let course: DynamicCourseNode
    let evaluation: DynamicCourseEvaluation?
    let courseOverride: DynamicCourseOverride?
    let cardWidth: CGFloat
    let cardHeight: CGFloat
    let palette: DynamicGridSemanticPalette
    let highContrast: Bool
    let onTap: () -> Void
    let onLongPress: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let status = evaluation?.status ?? .available
        let missing = evaluation?.missingPrerequisites ?? []
        let isWaived = evaluation?.isWaived ?? false
        let isFacultative = evaluation?.isFacultative ?? false
        let unlockedByWaiver = evaluation?.unlockedByWaiver ?? false
        let exceedsPc = evaluation?.exceedsConsecutivePeriods ?? false
        let pcWaived = evaluation?.consecutivePeriodWaived ?? false
        let seatRequest = courseOverride?.seatRequest ?? .none
        let customRoleBadge = courseOverride?.roleOverride.shortBadge

        let stateColor: Color = {
            if isWaived { return CampusSemanticColors.neutral(for: colorScheme) }
            switch status {
            case .completed: return palette.completed
            case .available: return unlockedByWaiver ? CampusSemanticColors.warning(for: colorScheme) : palette.available
            case .locked: return palette.locked
            }
        }()

        let accessibleStateColor = CampusTheme.accessibleTextColor(stateColor, scheme: colorScheme)
        let warningColor = CampusSemanticColors.warning(for: colorScheme)
        let accessibleWarningColor = CampusTheme.accessibleTextColor(warningColor, scheme: colorScheme)
        let infoColor = CampusSemanticColors.info(for: colorScheme)
        let accessibleInfoColor = CampusTheme.accessibleTextColor(infoColor, scheme: colorScheme)

        let statusIcon: String = {
            if isWaived { return "checkmark.seal" }
            switch status {
            case .completed: return "checkmark.circle.fill"
            case .available: return unlockedByWaiver ? "key.fill" : "circle"
            case .locked: return "lock.fill"
            }
        }()

        let statusLabel: String = {
            if isWaived { return "Dispensada" }
            if unlockedByWaiver && status != .completed { return "Liberada por quebra" }
            switch status {
            case .completed: return "Concluída"
            case .available: return "Disponível"
            case .locked: return "Bloqueada"
            }
        }()

        let cardSurface: Color = {
            if highContrast {
                return CampusTheme.cardBackground(for: colorScheme, highContrast: true)
            }
            if isWaived {
                return CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast).opacity(colorScheme == .dark ? 0.55 : 0.72)
            }
            switch status {
            case .completed:
                return stateColor.opacity(colorScheme == .dark ? 0.22 : 0.13)
            case .available:
                return unlockedByWaiver
                    ? warningColor.opacity(colorScheme == .dark ? 0.14 : 0.08)
                    : CampusTheme.cardBackground(for: colorScheme).opacity(colorScheme == .dark ? 0.85 : 0.92)
            case .locked:
                return stateColor.opacity(colorScheme == .dark ? 0.14 : 0.08)
            }
        }()

        let borderStroke: Color = {
            if highContrast {
                return stateColor
            }
            if isWaived {
                return CampusSemanticColors.neutral(for: colorScheme).opacity(0.65)
            }
            switch status {
            case .completed:
                return stateColor.opacity(colorScheme == .dark ? 0.78 : 0.65)
            case .available:
                return stateColor.opacity(colorScheme == .dark ? 0.54 : 0.42)
            case .locked:
                return stateColor.opacity(colorScheme == .dark ? 0.44 : 0.34)
            }
        }()

        let waiverBadgeText: String? = {
            guard unlockedByWaiver else { return nil }
            let lacksHours = course.minHoursRequired > 0 && (evaluation?.missingHours ?? 0) > 0
            return lacksHours ? "Quebra CH" : "Quebra"
        }()

        let pcBadgeText: String? = {
            if exceedsPc { return "Quebra PC" }
            if pcWaived { return "PC lib." }
            return nil
        }()

        let seatBadgeText: String? = seatRequest.shortBadge

        let a11yTags: [String] = [
            isFacultative ? "facultativa" : nil,
            isWaived ? "dispensada" : nil,
            (customRoleBadge != nil && !isWaived && !isFacultative) ? courseOverride?.roleOverride.label.lowercased() : nil,
            (customRoleBadge == nil && course.isElective) ? "eletiva" : nil,
            waiverBadgeText != nil ? "quebra de pré-requisito ou carga horária" : nil,
            exceedsPc ? "excede períodos consecutivos" : nil,
            pcWaived ? "quebra de períodos consecutivos aprovada" : nil,
            seatRequest != .none ? seatRequest.label.lowercased() : nil
        ].compactMap { $0 }

        Button {
            onTap()
        } label: {
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 4) {
                    Text(course.code)
                        .font(CampusTheme.font(size: 11, weight: .bold))
                        .foregroundStyle(accessibleStateColor)
                        .lineLimit(1)

                    Spacer(minLength: 2)

                    Image(systemName: statusIcon)
                        .font(CampusTheme.iconFont(size: 12.5, weight: .semibold))
                        .foregroundStyle(accessibleStateColor)
                }

                Text(course.name)
                    .font(CampusTheme.font(size: 11, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(3)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)

                Spacer(minLength: 0)

                if waiverBadgeText != nil || pcBadgeText != nil || seatBadgeText != nil {
                    HStack(spacing: 3) {
                        if let waiverBadgeText {
                            microBadge(text: waiverBadgeText, fg: accessibleWarningColor, bg: warningColor.opacity(colorScheme == .dark ? 0.24 : 0.14))
                        }
                        if let pcBadgeText {
                            let fg = exceedsPc ? accessibleWarningColor : accessibleInfoColor
                            let bg = (exceedsPc ? warningColor : infoColor).opacity(colorScheme == .dark ? 0.24 : 0.14)
                            microBadge(text: pcBadgeText, fg: fg, bg: bg)
                        }
                        if let seatBadgeText {
                            microBadge(text: seatBadgeText, fg: accessibleInfoColor, bg: infoColor.opacity(colorScheme == .dark ? 0.24 : 0.14))
                        }
                        Spacer(minLength: 0)
                    }
                }

                HStack(spacing: 4) {
                    Text("\(course.workloadHours)h")
                        .font(CampusTheme.tabularFont(size: 10.5, weight: .bold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                    Spacer(minLength: 2)

                    if let customRoleBadge {
                        microBadge(text: customRoleBadge, fg: accessibleStateColor, bg: stateColor.opacity(colorScheme == .dark ? 0.22 : 0.14))
                    } else if course.isElective {
                        microBadge(text: "Eletiva", fg: accessibleStateColor, bg: stateColor.opacity(colorScheme == .dark ? 0.24 : 0.14))
                    } else if status == .locked && !missing.isEmpty {
                        Text("\(missing.count) pré")
                            .font(CampusTheme.tabularFont(size: 9.5, weight: .bold))
                            .foregroundStyle(accessibleStateColor)
                    }
                }
            }
            .padding(9)
            .frame(width: cardWidth, height: cardHeight, alignment: .topLeading)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(cardSurface)
            )
            .overlay(
                Group {
                    if isWaived {
                        RoundedRectangle(cornerRadius: 16, style: .continuous)
                            .strokeBorder(
                                borderStroke,
                                style: StrokeStyle(lineWidth: highContrast ? 2 : 1.4, dash: [5, 3])
                            )
                    } else {
                        RoundedRectangle(cornerRadius: 16, style: .continuous)
                            .strokeBorder(
                                borderStroke,
                                lineWidth: highContrast ? 2 : (status == .completed ? 1.5 : 1)
                            )
                    }
                }
            )
        }
        .buttonStyle(.plain)
        .campusHoverLift()
        .contextMenu {
            Button {
                onLongPress()
            } label: {
                Label("Requerimentos e exceções", systemImage: "slider.horizontal.3")
            }

            if status != .locked {
                Button {
                    onTap()
                } label: {
                    Label(
                        status == .completed ? "Desmarcar concluída" : "Marcar como concluída",
                        systemImage: status == .completed ? "arrow.uturn.backward.circle" : "checkmark.circle"
                    )
                }
            }
        }
        .accessibilityLabel(
            "\(course.code), \(course.name), \(course.period)º período, \(course.workloadHours) horas\(a11yTags.isEmpty ? "" : ", \(a11yTags.joined(separator: ", "))"), \(statusLabel)"
        )
        .accessibilityHint(
            status == .locked
                ? "Bloqueada\(missing.isEmpty ? "" : ". Conclua primeiro: \(missing.joined(separator: ", "))"). Toque para abrir requerimentos e exceções."
                : (status == .completed ? "Toque para desmarcar ou mantenha pressionado para exceções." : "Toque para marcar como concluída ou mantenha pressionado para exceções.")
        )
        .accessibilityAction(named: "Requerimentos e exceções") {
            onLongPress()
        }
    }

    private func microBadge(text: String, fg: Color, bg: Color) -> some View {
        Text(text)
            .font(CampusTheme.font(size: 8.8, weight: .bold))
            .foregroundStyle(fg)
            .lineLimit(1)
            .padding(.horizontal, 5)
            .padding(.vertical, 2)
            .background(Capsule(style: .continuous).fill(bg))
    }
}
