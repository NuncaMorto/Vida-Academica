import SwiftUI

// MARK: - Profile Summary, Identity & Campus Cards

internal struct ProfileStudentIdentityCard: View {
    let profile: StudentProfile
    let summary: AcademicProfileSummary
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    var minTouch: CGFloat = 48
    var onEditProfile: (() -> Void)? = nil

    @Environment(\.colorScheme) private var colorScheme
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    var body: some View {
        let activePalette = appearance?.accentColor ?? .red
        let displayName = profile.fullName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? "Estudante"
            : profile.fullName
        let courseLabel = profile.courseName.trimmingCharacters(in: .whitespacesAndNewlines)
        let regLabel = profile.registrationNumber.trimmingCharacters(in: .whitespacesAndNewlines)
        let initials = displayName
            .split(separator: " ")
            .prefix(2)
            .compactMap(\.first)
            .map { String($0).uppercased() }
            .joined()

        HStack(spacing: 14) {
            ZStack {
                Circle()
                    .fill(primaryAccent.opacity(colorScheme == .dark ? 0.28 : 0.16))
                    .frame(width: 58, height: 58)
                    .overlay(
                        Circle()
                            .strokeBorder(primaryAccent.opacity(0.35), lineWidth: 1.5)
                    )
                Text(initials.isEmpty ? "VA" : initials)
                    .font(CampusTheme.font(size: 19, weight: .bold))
                    .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: activePalette))
            }

            VStack(alignment: .leading, spacing: 4) {
                Text(displayName)
                    .font(CampusTheme.font(size: 17, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(2)

                if !courseLabel.isEmpty {
                    Text(courseLabel)
                        .font(CampusTheme.font(size: 13, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(2)
                }

                if !regLabel.isEmpty {
                    Text(regLabel)
                        .font(CampusTheme.tabularFont(size: 12, weight: .semibold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: activePalette))
                        .lineLimit(1)
                }
            }

            Spacer(minLength: 4)

            if let onEditProfile {
                Button {
                    onEditProfile()
                } label: {
                    Image(systemName: "pencil")
                        .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .frame(width: minTouch, height: minTouch)
                        .background(
                            Circle()
                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: activePalette))
                        )
                        .overlay {
                            if highContrast {
                                Circle()
                                    .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                            }
                        }
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Editar perfil")
            }
        }
        .padding(16)
        .liquidGlassCard(cornerRadius: CampusRadius.card, tint: primaryAccent, highContrast: highContrast)
    }
}

internal struct ProfileCampusSelectorCard: View {
    @Bindable var store: CampusStore
    let summary: AcademicProfileSummary
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Campus")
                    .font(CampusTheme.font(size: 15, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                Spacer()
                WeatherPillBadge(label: summary.activeCampus.weatherBadgeLabel)
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(summary.campuses) { campus in
                        let isSelected = campus.id == summary.activeCampus.id
                        Button {
                            withAnimation(.snappy) {
                                _ = store.setActiveCampus(campusId: campus.id)
                            }
                        } label: {
                            Text(campus.city)
                                .font(CampusTheme.font(size: 12, weight: .bold))
                                .foregroundStyle(isSelected ? onPrimaryAccent : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                .padding(.horizontal, 14)
                                .frame(minHeight: 38)
                                .liquidGlassCapsule(selected: isSelected, accent: primaryAccent, interactive: true, highContrast: highContrast)
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                    }
                }
            }

            Text(summary.activeCampus.fullLabel)
                .font(CampusTheme.font(size: 12, weight: .medium))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

            Divider()
                .opacity(0.35)
                .padding(.vertical, 4)

            VStack(alignment: .leading, spacing: 10) {
                Text("Retorno automático do Mapa (após 5 min fora)")
                    .font(CampusTheme.font(size: 13, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .accessibilityAddTraits(.isHeader)

                Toggle(
                    isOn: Binding(
                        get: { store.mapInactivityResetPrefs.resetSelectionAndFilters },
                        set: { next in
                            var updated = store.mapInactivityResetPrefs
                            updated.resetSelectionAndFilters = next
                            store.mapInactivityResetPrefs = updated
                        }
                    )
                ) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Limpar seleção, busca e filtros")
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        Text("Fecha detalhes de prédio/ponto e limpa busca ou salas livres após 5 min inativo")
                            .font(CampusTheme.font(size: 11))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .tint(primaryAccent)
                .minimumTouchTarget(minTouch)

                Toggle(
                    isOn: Binding(
                        get: { store.mapInactivityResetPrefs.resetCameraAndFloor },
                        set: { next in
                            var updated = store.mapInactivityResetPrefs
                            updated.resetCameraAndFloor = next
                            store.mapInactivityResetPrefs = updated
                        }
                    )
                ) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Restaurar zoom e andar padrão")
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        Text("Reenquadra a visão geral do campus e volta ao pavimento inicial")
                            .font(CampusTheme.font(size: 11))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .tint(primaryAccent)
                .minimumTouchTarget(minTouch)

                Toggle(
                    isOn: Binding(
                        get: { store.mapInactivityResetPrefs.resetToDefaultCampus },
                        set: { next in
                            var updated = store.mapInactivityResetPrefs
                            updated.resetToDefaultCampus = next
                            store.mapInactivityResetPrefs = updated
                        }
                    )
                ) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Voltar ao campus padrão do perfil")
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        Text("Retorna automaticamente para \(summary.activeCampus.city) caso tenha explorado outra unidade")
                            .font(CampusTheme.font(size: 11))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .tint(primaryAccent)
                .minimumTouchTarget(minTouch)
            }
        }
        .padding(16)
        .liquidGlassCard(cornerRadius: 20, tint: primaryAccent, highContrast: highContrast)
    }
}

// MARK: - Edit Profile Modal Sheet (iOS)

internal struct ProfileEditSheetView: View {
    @Bindable var store: CampusStore
    @Bindable var appearance: CampusAppearanceController
    let onDismiss: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    @State private var fullName: String
    @State private var registrationNumber: String
    @State private var courseName: String
    @State private var activeSemester: String
    @State private var selectedCampus: String

    init(
        store: CampusStore,
        appearance: CampusAppearanceController,
        onDismiss: @escaping () -> Void
    ) {
        self.store = store
        self.appearance = appearance
        self.onDismiss = onDismiss
        _fullName = State(initialValue: store.studentProfile.fullName)
        _registrationNumber = State(initialValue: store.studentProfile.registrationNumber)
        _courseName = State(initialValue: store.studentProfile.courseName)
        _activeSemester = State(initialValue: store.studentProfile.activeSemester.isEmpty ? "2026.2" : store.studentProfile.activeSemester)
        let savedCampus = store.studentProfile.campusName.trimmingCharacters(in: .whitespacesAndNewlines)
        _selectedCampus = State(initialValue: savedCampus.isEmpty ? store.activeCampus.city : savedCampus)
    }

    var body: some View {
        let hc = appearance.accessibility.highContrastMode
        let accent = appearance.accentColor.primary(for: colorScheme)
        let onPrimary = appearance.accentColor.onPrimary(for: colorScheme)
        let minTouch = appearance.accessibility.minTouchHeight

        NavigationStack {
            ZStack {
                LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 14) {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Nome completo")
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            TextField("Ex.: Lucas Almeida", text: $fullName)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 10)
                                .background(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                )
                        }

                        VStack(alignment: .leading, spacing: 6) {
                            Text("Matrícula")
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            TextField("Ex.: 24.2.1165", text: $registrationNumber)
                                .font(CampusTheme.tabularFont(size: 14, weight: .medium))
                                .padding(.horizontal, 12)
                                .padding(.vertical, 10)
                                .background(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                )
                        }

                        if !UfopCurriculumCatalog.allCourses.isEmpty {
                            VStack(alignment: .leading, spacing: 6) {
                                Text("Curso")
                                    .font(CampusTheme.font(size: 13, weight: .semibold))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                Picker("Curso", selection: $courseName) {
                                    if !courseName.isEmpty && !UfopCurriculumCatalog.allCourses.contains(where: { $0.name == courseName }) {
                                        Text(courseName).tag(courseName)
                                    }
                                    ForEach(UfopCurriculumCatalog.allCourses) { course in
                                        Text("\(course.name) (\(course.campus))").tag(course.name)
                                    }
                                }
                                .pickerStyle(.menu)
                                .tint(accent)
                            }
                        } else {
                            VStack(alignment: .leading, spacing: 6) {
                                Text("Curso")
                                    .font(CampusTheme.font(size: 13, weight: .semibold))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                TextField("Ex.: Ciência da Computação", text: $courseName)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 10)
                                    .background(
                                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                                            .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                    )
                            }
                        }

                        VStack(alignment: .leading, spacing: 6) {
                            Text("Semestre letivo")
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            Picker("Semestre", selection: $activeSemester) {
                                Text("2026.2").tag("2026.2")
                                Text("2027.1").tag("2027.1")
                                Text("2027.2").tag("2027.2")
                            }
                            .pickerStyle(.segmented)
                        }

                        VStack(alignment: .leading, spacing: 6) {
                            Text("Campus universitário")
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                            let campusOptions = ["Ouro Preto", "Mariana", "João Monlevade"]
                            Menu {
                                ForEach(campusOptions, id: \.self) { campus in
                                    Button {
                                        selectedCampus = campus
                                    } label: {
                                        if selectedCampus == campus {
                                            Label(campus, systemImage: "checkmark")
                                        } else {
                                            Text(campus)
                                        }
                                    }
                                }
                            } label: {
                                HStack {
                                    Text(selectedCampus.isEmpty ? "Ouro Preto" : selectedCampus)
                                        .font(CampusTheme.font(size: 15, weight: .medium))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                    Spacer()
                                    Image(systemName: "chevron.up.chevron.down")
                                        .font(CampusTheme.iconFont(size: 12, weight: .bold))
                                        .foregroundStyle(CampusTheme.accessibleTextColor(accent, scheme: colorScheme, accent: appearance.accentColor))
                                }
                                .padding(.horizontal, 12)
                                .frame(maxWidth: .infinity, minHeight: minTouch)
                                .background(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                                )
                                .overlay {
                                    if hc {
                                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                                            .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 1.5)
                                    }
                                }
                            }
                            .accessibilityLabel("Campus universitário: \(selectedCampus)")
                        }

                        LiquidGlassPrimaryButton(
                            tint: accent,
                            foreground: onPrimary,
                            minHeight: minTouch
                        ) {
                            let cleanName = fullName.trimmingCharacters(in: .whitespacesAndNewlines)
                            if !cleanName.isEmpty {
                                store.studentProfile.fullName = cleanName
                            }
                            store.studentProfile.registrationNumber = registrationNumber.trimmingCharacters(in: .whitespacesAndNewlines)
                            store.studentProfile.courseName = courseName.trimmingCharacters(in: .whitespacesAndNewlines)
                            store.studentProfile.activeSemester = activeSemester
                            store.studentProfile.campusName = selectedCampus
                            _ = store.setActiveCampus(campusId: selectedCampus)
                            store.persistEncryptedState()
                            onDismiss()
                        } label: {
                            Label("Salvar alterações", systemImage: "checkmark.circle.fill")
                                .font(CampusTheme.font(size: 15, weight: .bold))
                        }
                        .padding(.top, 8)
                    }
                    .padding(18)
                    .liquidGlassCard(cornerRadius: CampusRadius.card, tint: accent, highContrast: hc)
                    .padding(20)
                }
            }
            .navigationTitle("Editar perfil")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar", action: onDismiss)
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                }
            }
        }
    }
}
