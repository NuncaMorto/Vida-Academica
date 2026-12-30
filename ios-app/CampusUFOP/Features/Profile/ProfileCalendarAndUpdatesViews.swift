import SwiftUI

// MARK: - 2. Calendário Oficial (2026.2, 2027.1, 2027.2)

internal struct ProfileCalendarSectionView: View {
    let calendarEvents: [AcademicCalendarEvent]
    let accentColor: CampusAccentColor
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    var defaultSemester: String = "2026.2"
    @Binding var selectedSemester: String
    @Binding var selectedCategory: String

    @Environment(\.colorScheme) private var colorScheme
    @State private var isFiltersSheetPresented: Bool = false
    @State private var expandedEventIds: Set<String> = []

    internal static func countActiveFilters(
        selectedSemester: String,
        defaultSemester: String,
        selectedCategory: String
    ) -> Int {
        var count = 0
        if !defaultSemester.isEmpty && selectedSemester != defaultSemester { count += 1 }
        if selectedCategory != "Todos" { count += 1 }
        return count
    }

    private func officialReferenceLabel(for semester: String) -> String {
        switch semester {
        case "2026.2":
            return "Resolução CUNI 2945 (ref. pública)"
        case "2027.1", "2027.2":
            return "Calendário Presencial 2027 (ref. UFOP)"
        default:
            return "Calendário Acadêmico (ref. UFOP)"
        }
    }

    var body: some View {
        let semesters = ["2026.2", "2027.1", "2027.2"]
        let normalizedSelected = selectedSemester.replacingOccurrences(of: "/", with: ".")
        let semEvents = calendarEvents.filter { $0.semester.replacingOccurrences(of: "/", with: ".") == normalizedSelected }
        let categories = ["Todos"] + Array(Set(semEvents.map(\.category))).sorted()
        let filtered = semEvents.filter {
            selectedCategory == "Todos" || $0.category == selectedCategory
        }
        let activeFilterCount = Self.countActiveFilters(
            selectedSemester: normalizedSelected,
            defaultSemester: defaultSemester,
            selectedCategory: selectedCategory
        )
        let filterLabel = activeFilterCount > 0 ? "Filtros (\(activeFilterCount))" : "Filtros"
        let accessibleAccent = CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)

        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .center, spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Semestre \(normalizedSelected) · \(filtered.count)/\(semEvents.count) marcos")
                        .font(CampusTheme.tabularFont(size: 15, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .accessibilityAddTraits(.isHeader)

                    if selectedCategory != "Todos" {
                        Text("\(selectedCategory) · \(officialReferenceLabel(for: normalizedSelected))")
                            .font(CampusTheme.font(size: 12, weight: .semibold))
                            .foregroundStyle(accessibleAccent)
                    } else {
                        Text(officialReferenceLabel(for: normalizedSelected))
                            .font(CampusTheme.font(size: 12, weight: .semibold))
                            .foregroundStyle(accessibleAccent)
                    }
                }

                Spacer(minLength: 8)

                Button {
                    isFiltersSheetPresented = true
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "slider.horizontal.3")
                            .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                        Text(filterLabel)
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                    }
                    .foregroundStyle(
                        activeFilterCount > 0
                            ? accessibleAccent
                            : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast)
                    )
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .fill(
                                activeFilterCount > 0
                                    ? accentColor.surface2(for: colorScheme)
                                    : CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast, accent: accentColor)
                            )
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .strokeBorder(
                                activeFilterCount > 0
                                    ? primaryAccent.opacity(0.28)
                                    : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: accentColor),
                                lineWidth: highContrast ? 1.5 : 1
                            )
                    )
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel(
                    activeFilterCount > 0
                        ? "Abrir filtros do calendário (\(activeFilterCount) ativos)"
                        : "Abrir filtros do calendário"
                )
            }

            if filtered.isEmpty {
                CampusSurfaceCard {
                    Text("Nenhum marco encontrado para o filtro selecionado.")
                        .font(CampusTheme.font(size: 13))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
            } else {
                CampusGroupedList(spacing: 10) {
                    ForEach(filtered) { ev in
                        let isExpanded = expandedEventIds.contains(ev.id)
                        VStack(alignment: .leading, spacing: 6) {
                            Button {
                                if isExpanded {
                                    expandedEventIds.remove(ev.id)
                                } else {
                                    expandedEventIds.insert(ev.id)
                                }
                            } label: {
                                HStack(spacing: 12) {
                                    VStack(spacing: 1) {
                                        Text(ev.dayNumber)
                                            .font(CampusTheme.tabularFont(size: 16, weight: .bold))
                                            .foregroundStyle(accessibleAccent)
                                        Text(ev.monthShort.uppercased())
                                            .font(CampusTheme.font(size: 10, weight: .semibold))
                                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                    }
                                    .frame(width: 44)

                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(ev.title)
                                            .font(CampusTheme.font(size: 14, weight: .semibold))
                                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                            .multilineTextAlignment(.leading)
                                        Text("\(ev.category) · \(ev.dayNumber) \(ev.monthShort)")
                                            .font(CampusTheme.font(size: 12, weight: .regular))
                                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                    }
                                    Spacer(minLength: 4)
                                    CampusAccordionChevronCapsule(isExpanded: isExpanded)
                                }
                                .padding(.vertical, 2)
                            }
                            .buttonStyle(ChevronCapsuleAccordionButtonStyle())
                            .minimumTouchTarget(minTouch)

                            if isExpanded {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Data: \(ev.dayNumber) \(ev.monthShort)")
                                        .font(CampusTheme.font(size: 12, weight: .semibold))
                                        .foregroundStyle(accessibleAccent)
                                    Text("Categoria: \(ev.category) · Semestre \(ev.semester.replacingOccurrences(of: "/", with: "."))")
                                        .font(CampusTheme.font(size: 12))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                }
                                .padding(.leading, 56)
                                .padding(.bottom, 4)
                            }
                        }
                    }
                }
            }
        }
        .sheet(isPresented: $isFiltersSheetPresented) {
            CampusSheetScaffold(
                title: "Filtros do calendário",
                subtitle: "Escolha o semestre e a categoria",
                onClose: { isFiltersSheetPresented = false }
            ) {
                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: CampusSpacing.xl) {
                        if activeFilterCount > 0 {
                            HStack {
                                Spacer()
                                Button {
                                    selectedSemester = defaultSemester
                                    selectedCategory = "Todos"
                                } label: {
                                    Text("Limpar filtros")
                                        .font(CampusTheme.font(size: 13, weight: .bold))
                                        .foregroundStyle(accentColor.highlight(for: colorScheme))
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                            }
                        }

                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            Text("Semestre")
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                            HStack(spacing: CampusSpacing.sm) {
                                ForEach(semesters, id: \.self) { sem in
                                    let count = calendarEvents.filter { $0.semester == sem }.count
                                    CampusFilterChip(
                                        title: "\(sem) (\(count))",
                                        isSelected: selectedSemester == sem
                                    ) {
                                        selectedSemester = sem
                                        selectedCategory = "Todos"
                                    }
                                }
                            }
                        }

                        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                            Text("Categoria")
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                            LazyVGrid(columns: [GridItem(.adaptive(minimum: 120), spacing: CampusSpacing.sm)], alignment: .leading, spacing: CampusSpacing.sm) {
                                ForEach(categories, id: \.self) { cat in
                                    CampusFilterChip(
                                        title: cat,
                                        isSelected: selectedCategory == cat
                                    ) {
                                        selectedCategory = cat
                                    }
                                }
                            }
                        }
                    }
                    .padding(CampusSpacing.lg)
                }
            } footer: {
                Button {
                    isFiltersSheetPresented = false
                } label: {
                    Text("Concluir")
                        .font(CampusTheme.font(size: 15, weight: .bold))
                        .foregroundStyle(onPrimaryAccent)
                        .frame(maxWidth: .infinity, minHeight: max(46, minTouch))
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(primaryAccent)
                        )
                }
                .buttonStyle(.plain)
            }
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
        }
    }
}

// MARK: - 4. Atualizações & Histórico de Patches

internal struct ProfileUpdatesSectionView: View {
    let accentColor: CampusAccentColor
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat

    @Environment(\.colorScheme) private var colorScheme
    @State private var updateManager = AppUpdateManager.shared

    private var statusText: String {
        switch updateManager.state {
        case .checking:
            return "Consultando o GitHub Releases para verificar novas versões..."
        case .available(let info, _):
            return "Nova versão \(info.tagName) disponível! Toque abaixo para baixar e ver as novidades."
        case .upToDate:
            return "Você já está na versão mais recente disponível (v\(CampusReleaseNotesData.currentVersionString))."
        case .error(let message):
            return message
        case .idle:
            return "Versão instalada: v\(CampusReleaseNotesData.currentVersionString) (build \(AppUpdateManager.bundleVersionCode()))."
        }
    }

    private var actionLabel: String {
        switch updateManager.state {
        case .checking:
            return "Verificando atualizações..."
        case .available(let info, _):
            return "Atualizar para \(info.tagName)"
        case .upToDate:
            return "Verificar novamente (v\(CampusReleaseNotesData.currentVersionString))"
        default:
            return "Verificar atualizações (GitHub)"
        }
    }

    var body: some View {
        let greenCheckTint = CampusSemanticColors.success(for: colorScheme)
        let hasUpdate = updateManager.hasActionableUpdate

        VStack(alignment: .leading, spacing: 12) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(hasUpdate ? "Atualização Disponível" : "Versão Atual")
                        .font(CampusTheme.font(size: 16, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    Text("Vida Acadêmica v\(CampusReleaseNotesData.currentVersionString)")
                        .font(CampusTheme.tabularFont(size: 12.5, weight: .semibold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }

                Spacer()

                Text(updateManager.availableTagName.map { "Nova · \($0)" } ?? "v\(CampusReleaseNotesData.currentVersionString)")
                    .font(CampusTheme.tabularFont(size: 12, weight: .bold))
                    .foregroundStyle(onPrimaryAccent)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(Capsule(style: .continuous).fill(primaryAccent))
            }

            Text(statusText)
                .font(CampusTheme.font(size: 12.5))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                .fixedSize(horizontal: false, vertical: true)

            Button {
                if hasUpdate {
                    updateManager.openUpdateDetails()
                } else {
                    Task {
                        await updateManager.checkForUpdates(force: true)
                    }
                }
            } label: {
                HStack(spacing: 8) {
                    if case .checking = updateManager.state {
                        ProgressView()
                            .tint(onPrimaryAccent)
                            .controlSize(.small)
                    } else {
                        Image(systemName: hasUpdate ? "arrow.down.circle.fill" : "arrow.clockwise")
                            .font(CampusTheme.iconFont(size: 15, weight: .bold))
                    }
                    Text(actionLabel)
                        .font(CampusTheme.font(size: 14, weight: .bold))
                }
                .foregroundStyle(onPrimaryAccent)
                .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .fill(primaryAccent)
                )
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
        }
        .padding(16)
        .liquidGlassCard(cornerRadius: CampusRadius.card, tint: hasUpdate ? primaryAccent : nil, highContrast: highContrast)

        Text("HISTÓRICO DE PATCHES & NOTAS DE VERSÃO")
            .font(CampusTheme.font(size: 11, weight: .bold))
            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
            .padding(.horizontal, 4)

        VStack(spacing: 10) {
            ForEach(CampusReleaseNotesData.versions) { entry in
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text("\(entry.version) · \(entry.title)")
                            .font(CampusTheme.tabularFont(size: 14, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                        Spacer()

                        if entry.isLatest {
                            Text(entry.badge)
                                .font(CampusTheme.font(size: 10, weight: .bold))
                                .foregroundStyle(primaryAccent)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(
                                    Capsule(style: .continuous).fill(
                                        primaryAccent.opacity(colorScheme == .dark ? 0.22 : 0.14)
                                    )
                                )
                        } else {
                            Text(entry.badge)
                                .font(CampusTheme.font(size: 10, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        }
                    }

                    ForEach(entry.items, id: \.self) { item in
                        HStack(alignment: .top, spacing: 8) {
                            Image(systemName: "checkmark.circle.fill")
                                .font(CampusTheme.iconFont(size: 12))
                                .foregroundStyle(greenCheckTint)
                                .padding(.top, 2)

                            Text(item)
                                .font(CampusTheme.font(size: 12.5))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }
                }
                .padding(16)
                .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, highContrast: highContrast)
            }
        }
    }
}
