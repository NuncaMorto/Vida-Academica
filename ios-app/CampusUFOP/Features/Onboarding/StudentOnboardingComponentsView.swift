import SwiftUI
import UniformTypeIdentifiers

// MARK: - Shared Reusable Accessibility Controls Panel

public struct AccessibilityControlsSection: View {
    @Bindable public var appearance: CampusAppearanceController
    @Environment(\.colorScheme) private var colorScheme

    public init(appearance: CampusAppearanceController) {
        self.appearance = appearance
    }

    private let fontScaleSteps: [(scale: Double, label: String)] = [
        (1.00, "100% · Padrão"),
        (1.15, "115% · Grande"),
        (1.30, "130% · Extra"),
        (1.45, "145% · Máximo")
    ]

    public var body: some View {
        let accent = appearance.accentColor.primary(for: colorScheme)
        let onAccent = appearance.accentColor.onPrimary(for: colorScheme)
        let accessibleAccent = CampusTheme.accessibleTextColor(accent, scheme: colorScheme, accent: appearance.accentColor)
        let hc = appearance.accessibility.highContrastMode
        let boldBoost = appearance.accessibility.boldTextBoost
        let minTouch = appearance.accessibility.minTouchHeight

        VStack(alignment: .leading, spacing: 14) {
            Button {
                appearance.applyVoiceOverQuickPreset()
            } label: {
                HStack(spacing: 12) {
                    CampusLeadingIcon(
                        systemImage: "accessibility",
                        size: 20,
                        tint: accessibleAccent
                    )

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Perfil rápido para VoiceOver")
                            .font(CampusTheme.font(size: 14.5, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                        Text("Combina descrições claras, alto contraste, fonte ampliada e alvos táteis de 56pt.")
                            .font(CampusTheme.font(size: 12, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .fixedSize(horizontal: false, vertical: true)
                    }

                    Spacer()
                }
                .padding(14)
                .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)

            // Tamanho de Texto: prévia ao vivo + grade 100% / 115% / 130% / 145% (radius 12)
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Text("Tamanho de Texto")
                        .font(CampusTheme.font(size: 15, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                    Spacer()
                    Text("\(Int(round(appearance.accessibility.fontScaleMultiplier * 100)))%")
                        .font(CampusTheme.tabularFont(size: 13, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(accessibleAccent)
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("Prévia de Legibilidade:")
                        .font(CampusTheme.font(size: 11, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(accessibleAccent)
                    Text("Campus Morro do Cruzeiro · Sala 204")
                        .font(CampusTheme.font(size: 16 * appearance.accessibility.fontScaleMultiplier, weight: boldBoost ? .bold : .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                    Text("Aulas e horários com alta legibilidade no aplicativo.")
                        .font(CampusTheme.font(size: 13.5 * appearance.accessibility.fontScaleMultiplier))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                }
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc))
                )

                LazyVGrid(
                    columns: [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)],
                    spacing: 8
                ) {
                    ForEach(fontScaleSteps, id: \.scale) { step in
                        let isSelected = abs(appearance.accessibility.fontScaleMultiplier - step.scale) < 0.05
                        Button {
                            appearance.accessibility.fontScaleMultiplier = step.scale
                        } label: {
                            HStack(spacing: 5) {
                                if isSelected {
                                    Image(systemName: "checkmark")
                                        .font(CampusTheme.iconFont(size: 11, weight: .bold))
                                }
                                Text(step.label)
                                    .font(CampusTheme.tabularFont(size: 12, weight: isSelected ? .bold : .medium, boldBoost: boldBoost))
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.85)
                            }
                            .foregroundStyle(isSelected ? onAccent : CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(isSelected ? accent : CampusTheme.secondarySurface(for: colorScheme, highContrast: hc))
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .strokeBorder(
                                        isSelected ? Color.clear : CampusTheme.cardBorder(for: colorScheme, highContrast: hc),
                                        lineWidth: hc ? 1.5 : 1
                                    )
                            )
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                    }
                }
            }
            .padding(16)
            .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)

            // 4 toggles WCAG em lista agrupada limpa (zero divisórias 1px)
            CampusGroupedList(spacing: CampusSpacing.md) {
                toggleRow(
                    title: "Alto contraste (WCAG AAA)",
                    subtitle: "Bordas nítidas e texto em contraste máximo",
                    isOn: Binding(
                        get: { appearance.accessibility.highContrastMode },
                        set: { appearance.accessibility.highContrastMode = $0 }
                    ),
                    accent: accent,
                    highContrast: hc,
                    minTouch: minTouch
                )

                toggleRow(
                    title: "Texto em negrito reforçado",
                    subtitle: "Melhora legibilidade em leitura rápida pelo campus",
                    isOn: Binding(
                        get: { appearance.accessibility.boldTextBoost },
                        set: { appearance.accessibility.boldTextBoost = $0 }
                    ),
                    accent: accent,
                    highContrast: hc,
                    minTouch: minTouch
                )

                toggleRow(
                    title: "Reduzir animações e movimento",
                    subtitle: "Substitui transições expansivas por trocas suaves",
                    isOn: Binding(
                        get: { appearance.accessibility.reduceMotion },
                        set: { appearance.accessibility.reduceMotion = $0 }
                    ),
                    accent: accent,
                    highContrast: hc,
                    minTouch: minTouch
                )

                toggleRow(
                    title: "Alvos táteis ampliados (56pt)",
                    subtitle: "Aumenta botões e controles interativos para toque confortável",
                    isOn: Binding(
                        get: { appearance.accessibility.largeTouchTargets },
                        set: { appearance.accessibility.largeTouchTargets = $0 }
                    ),
                    accent: accent,
                    highContrast: hc,
                    minTouch: minTouch
                )
            }
        }
    }

    private func toggleRow(
        title: String,
        subtitle: String,
        isOn: Binding<Bool>,
        accent: Color,
        highContrast: Bool,
        minTouch: CGFloat
    ) -> some View {
        Toggle(isOn: isOn) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(CampusTheme.font(size: 14, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                Text(subtitle)
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .tint(accent)
        .frame(minHeight: minTouch)
    }
}

// MARK: - Onboarding Header Bar (#03 — sem pílula INDEPENDENTE)

internal struct OnboardingStepHeaderBar: View {
    let step: Int
    let accent: Color
    let highContrast: Bool
    var minTouchHeight: CGFloat = 48
    let onBack: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("\(step)/4 · Configuração inicial")
                    .font(CampusTheme.tabularFont(size: 13, weight: .semibold))
                    .foregroundStyle(accent)

                Spacer()

                if step >= 1 {
                    Button {
                        onBack()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "chevron.left")
                                .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                            Text("Voltar")
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                        }
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .padding(.horizontal, 8)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouchHeight)
                    .accessibilityLabel("Voltar para etapa anterior")
                }
            }

            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule(style: .continuous)
                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                    Capsule(style: .continuous)
                        .fill(accent)
                        .frame(width: geo.size.width * CGFloat(max(1, min(4, step))) / 4.0)
                }
            }
            .frame(height: 4)
            .accessibilityHidden(true)
        }
    }
}

// MARK: - Floating Toast Feedback (#07)

internal struct OnboardingToastMessage: Equatable, Identifiable {
    let id: UUID
    let text: String
    let isError: Bool

    init(id: UUID = UUID(), text: String, isError: Bool) {
        self.id = id
        self.text = text
        self.isError = isError
    }
}

internal struct OnboardingFloatingToastView: View {
    let toast: OnboardingToastMessage
    let accentColor: CampusAccentColor
    let highContrast: Bool
    let minTouchHeight: CGFloat
    let onDismiss: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let tone = toast.isError
            ? CampusSemanticColors.critical(for: colorScheme)
            : CampusSemanticColors.success(for: colorScheme)
        let surface = CampusTheme.cardBackground(
            for: colorScheme,
            highContrast: highContrast,
            accent: accentColor
        )

        HStack(spacing: 10) {
            Image(systemName: toast.isError ? "exclamationmark.triangle.fill" : "checkmark.circle.fill")
                .font(CampusTheme.iconFont(size: 17, weight: .bold))
                .foregroundStyle(tone)
                .accessibilityHidden(true)

            Text(toast.text)
                .font(CampusTheme.font(size: 13, weight: .semibold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, alignment: .leading)

            Button {
                onDismiss()
            } label: {
                Image(systemName: "xmark")
                    .font(CampusTheme.iconFont(size: 12, weight: .bold))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(width: 32, height: 32)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouchHeight)
            .accessibilityLabel("Fechar aviso")
        }
        .padding(.leading, 14)
        .padding(.trailing, 8)
        .padding(.vertical, 8)
        .frame(maxWidth: 520)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .fill(surface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .strokeBorder(
                    highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : tone.opacity(0.42),
                    lineWidth: highContrast ? 2 : 1
                )
        )
        .shadow(
            color: Color.black.opacity(colorScheme == .dark ? 0.36 : 0.10),
            radius: 10,
            x: 0,
            y: 4
        )
        .accessibilityElement(children: .contain)
    }
}

// MARK: - Form Text Field & Full-Width Course / Matrix Selector (#01)

internal struct OnboardingTextField: View {
    let title: String
    let placeholder: String
    @Binding var text: String
    let highContrast: Bool
    var accentColor: CampusAccentColor = .red
    var minTouchHeight: CGFloat = 48

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(CampusTheme.font(size: 13, weight: .semibold))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

            TextField(placeholder, text: $text)
                .font(CampusTheme.font(size: 15, weight: .regular))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                .padding(.horizontal, 14)
                .frame(maxWidth: .infinity, minHeight: minTouchHeight)
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: accentColor))
                )
                .overlay(
                    RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                        .strokeBorder(
                            CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                            lineWidth: highContrast ? 1.5 : 1
                        )
                )
        }
    }
}

/// Bloco de Curso com campo de texto, status de matriz identificada e seletor dos 54 cursos UFOP
/// dimensionados em largura total para harmonizar com os demais inputs (#01).
internal struct OnboardingCourseSelectorBlock: View {
    @Binding var courseName: String
    @Binding var campusName: String
    let accentColor: CampusAccentColor
    let highContrast: Bool
    let minTouchHeight: CGFloat

    @Environment(\.colorScheme) private var colorScheme
    @State private var showCourseCatalogSheet: Bool = false

    private var catalogCourses: [UfopCourseCurriculum] {
        UfopCurriculumCatalog.allCourses
    }

    private var matchedCourse: UfopCourseCurriculum? {
        UfopCurriculumCatalog.findCourseExactOrBest(
            in: catalogCourses,
            query: courseName,
            campusHint: campusName
        )
    }

    var body: some View {
        let primaryAccent = accentColor.primary(for: colorScheme)
        let accessibleAccent = CampusTheme.accessibleTextColor(
            primaryAccent,
            scheme: colorScheme,
            accent: accentColor
        )
        let successTone = CampusSemanticColors.success(for: colorScheme)

        VStack(alignment: .leading, spacing: 10) {
            OnboardingTextField(
                title: "Curso",
                placeholder: "Ex.: Ciência da Computação",
                text: $courseName,
                highContrast: highContrast,
                accentColor: accentColor,
                minTouchHeight: minTouchHeight
            )

            if let matched = matchedCourse {
                HStack(spacing: 10) {
                    Image(systemName: "checkmark.circle.fill")
                        .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                        .foregroundStyle(successTone)
                        .accessibilityHidden(true)

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Matriz identificada: \(matched.code) (\(matched.chTotal)h)")
                            .font(CampusTheme.tabularFont(size: 13.5, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                            .lineLimit(2)

                        Text("\(matched.name) · \(matched.campus)")
                            .font(CampusTheme.font(size: 12))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .lineLimit(1)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .frame(maxWidth: .infinity, minHeight: minTouchHeight, alignment: .leading)
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .fill(successTone.opacity(colorScheme == .dark ? 0.16 : 0.10))
                )
                .overlay(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .strokeBorder(
                            highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : successTone.opacity(0.32),
                            lineWidth: highContrast ? 1.5 : 1
                        )
                )
                .accessibilityElement(children: .combine)
                .accessibilityLabel("Matriz curricular identificada: \(matched.code), \(matched.chTotal) horas, \(matched.name), campus \(matched.campus)")
            }

            if !catalogCourses.isEmpty {
                Button {
                    showCourseCatalogSheet = true
                } label: {
                    HStack(spacing: 10) {
                        Image(systemName: "graduationcap.fill")
                            .font(CampusTheme.iconFont(size: 15, weight: .semibold))
                            .foregroundStyle(accessibleAccent)
                            .accessibilityHidden(true)

                        Text("Selecionar dos \(catalogCourses.count) cursos (ref. UFOP)")
                            .font(CampusTheme.font(size: 14, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                            .lineLimit(1)
                            .minimumScaleFactor(0.88)

                        Spacer(minLength: 6)

                        Image(systemName: "chevron.up.chevron.down")
                            .font(CampusTheme.iconFont(size: 12, weight: .bold))
                            .foregroundStyle(accessibleAccent)
                            .accessibilityHidden(true)
                    }
                    .padding(.horizontal, 14)
                    .frame(maxWidth: .infinity, minHeight: minTouchHeight)
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: accentColor))
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .strokeBorder(
                                CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                                lineWidth: highContrast ? 1.5 : 1
                            )
                    )
                }
                .buttonStyle(.plain)
                .campusHoverLift()
                .accessibilityLabel("Selecionar entre os \(catalogCourses.count) cursos de referência da UFOP")
                .sheet(isPresented: $showCourseCatalogSheet) {
                    OnboardingCourseCatalogPickerSheet(
                        courses: catalogCourses,
                        selectedCourseName: courseName,
                        accentColor: accentColor,
                        highContrast: highContrast,
                        minTouchHeight: minTouchHeight,
                        onSelect: { selected in
                            courseName = selected.name
                            campusName = Self.resolvedCampusOption(from: selected.campus, fallback: campusName)
                            showCourseCatalogSheet = false
                        },
                        onDismiss: {
                            showCourseCatalogSheet = false
                        }
                    )
                    .presentationDetents([.medium, .large])
                    .presentationCornerRadius(CampusRadius.sheet)
                }
            }
        }
    }

    private static func resolvedCampusOption(from rawCampus: String, fallback: String) -> String {
        let lower = rawCampus.lowercased()
        if lower.contains("monlevade") || lower.contains("icea") {
            return "João Monlevade"
        }
        if lower.contains("mariana") || lower.contains("ichs") || lower.contains("icsa") {
            return "Mariana"
        }
        if lower.contains("ouro preto") || lower.contains("morro") {
            return "Ouro Preto"
        }
        return fallback
    }
}

private struct OnboardingCourseCatalogPickerSheet: View {
    let courses: [UfopCourseCurriculum]
    let selectedCourseName: String
    let accentColor: CampusAccentColor
    let highContrast: Bool
    let minTouchHeight: CGFloat
    let onSelect: (UfopCourseCurriculum) -> Void
    let onDismiss: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @State private var searchQuery: String = ""

    private var filteredCourses: [UfopCourseCurriculum] {
        let trimmed = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return courses }
        let lower = trimmed.lowercased()
        return courses.filter { course in
            course.name.lowercased().contains(lower) ||
                course.code.lowercased().contains(lower) ||
                course.campus.lowercased().contains(lower)
        }
    }

    var body: some View {
        let primaryAccent = accentColor.primary(for: colorScheme)
        let accessibleAccent = CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)

        NavigationStack {
            ZStack {
                LiquidGlassBackdrop(accent: accentColor, highContrast: highContrast)

                VStack(spacing: 12) {
                    HStack(spacing: 10) {
                        Image(systemName: "magnifyingglass")
                            .font(CampusTheme.iconFont(size: 15, weight: .semibold))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                            .accessibilityHidden(true)

                        TextField("Buscar curso ou código...", text: $searchQuery)
                            .font(CampusTheme.font(size: 14.5))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))

                        if !searchQuery.isEmpty {
                            Button {
                                searchQuery = ""
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .font(CampusTheme.iconFont(size: 16))
                                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("Limpar busca de curso")
                        }
                    }
                    .padding(.horizontal, 14)
                    .frame(minHeight: minTouchHeight)
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                            .fill(CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast, accent: accentColor))
                    )
                    .padding(.horizontal, 16)
                    .padding(.top, 8)

                    ScrollView(.vertical, showsIndicators: false) {
                        LazyVStack(spacing: 8) {
                            ForEach(filteredCourses) { course in
                                let isSelected = course.name.caseInsensitiveCompare(selectedCourseName) == .orderedSame
                                Button {
                                    onSelect(course)
                                } label: {
                                    HStack(spacing: 12) {
                                        VStack(alignment: .leading, spacing: 3) {
                                            Text(course.name)
                                                .font(CampusTheme.font(size: 14.5, weight: .semibold))
                                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                                                .multilineTextAlignment(.leading)

                                            Text("\(course.code) · \(course.campus) · \(course.chTotal)h")
                                                .font(CampusTheme.tabularFont(size: 12, weight: .regular))
                                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                        }
                                        .frame(maxWidth: .infinity, alignment: .leading)

                                        if isSelected {
                                            Image(systemName: "checkmark.circle.fill")
                                                .font(CampusTheme.iconFont(size: 18, weight: .bold))
                                                .foregroundStyle(accessibleAccent)
                                        }
                                    }
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 10)
                                    .frame(minHeight: minTouchHeight)
                                    .liquidGlassCard(
                                        cornerRadius: CampusRadius.control,
                                        tint: isSelected ? primaryAccent : nil,
                                        interactive: true,
                                        highContrast: highContrast
                                    )
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.bottom, 24)
                    }
                }
            }
            .navigationTitle("Cursos da UFOP (\(courses.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Fechar", action: onDismiss)
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
            }
        }
    }
}

// MARK: - Animated Light / Dark Theme Mode Cards (#12)

internal struct OnboardingThemeModeCard: View {
    let title: String
    let systemImage: String
    let isSelected: Bool
    let accentColor: CampusAccentColor
    let highContrast: Bool
    let reduceMotion: Bool
    let minTouchHeight: CGFloat
    let action: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let primaryAccent = accentColor.primary(for: colorScheme)
        let accessibleAccent = CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)
        let selectedFill = accentColor.surface2(for: colorScheme)
        let unselectedFill = CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast, accent: accentColor)

        Button(action: action) {
            VStack(spacing: 8) {
                Image(systemName: systemImage)
                    .font(CampusTheme.iconFont(size: 20, weight: isSelected ? .semibold : .regular))
                    .foregroundStyle(isSelected ? accessibleAccent : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .rotationEffect(.degrees(isSelected || reduceMotion ? 0 : -14))
                    .scaleEffect(isSelected && !reduceMotion ? 1.08 : 0.96)

                HStack(spacing: 4) {
                    Text(title)
                        .font(CampusTheme.font(size: 13, weight: isSelected ? .bold : .semibold))
                        .foregroundStyle(
                            isSelected
                                ? CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor)
                                : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast)
                        )
                        .lineLimit(1)
                        .minimumScaleFactor(0.85)

                    if isSelected {
                        Image(systemName: "checkmark.circle.fill")
                            .font(CampusTheme.iconFont(size: 12, weight: .bold))
                            .foregroundStyle(accessibleAccent)
                            .transition(reduceMotion ? .opacity : .scale.combined(with: .opacity))
                    }
                }
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 12)
            .frame(maxWidth: .infinity, minHeight: max(76, minTouchHeight))
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .fill(isSelected ? selectedFill : unselectedFill)
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                    .strokeBorder(
                        isSelected
                            ? (highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : primaryAccent)
                            : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                        lineWidth: isSelected ? 2 : 1
                    )
            )
            .scaleEffect(isSelected && !reduceMotion ? 1.015 : 1.0)
            .animation(reduceMotion ? nil : .snappy(duration: 0.28), value: isSelected)
        }
        .buttonStyle(.plain)
        .campusHoverLift()
        .accessibilityLabel("Tema \(title)")
        .accessibilityAddTraits(isSelected ? [.isSelected] : [])
    }
}

// MARK: - Shared Live Mini-Preview & Color Sphere Grid

internal struct CampusAccentPalettePreviewGrid: View {
    @Bindable var appearance: CampusAppearanceController
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    var body: some View {
        let selected = appearance.accentColor
        let hc = appearance.accessibility.highContrastMode
        let boldBoost = appearance.accessibility.boldTextBoost
        let minTouch = appearance.accessibility.minTouchHeight
        let effectiveReduceMotion = systemReduceMotion || appearance.accessibility.reduceMotion
        let primarySwatch = selected.primary(for: colorScheme)
        let previewHighlight = selected.highlight(for: colorScheme)

        VStack(alignment: .leading, spacing: 14) {
            // Live Mini-Preview
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Label(
                        "PRÉ-VISUALIZAÇÃO · \(selected.displayName.uppercased())",
                        systemImage: "paintpalette"
                    )
                    .font(CampusTheme.font(size: 11, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                    Spacer()

                    Text(colorScheme == .dark ? "Escuro" : "Claro")
                        .font(CampusTheme.font(size: 11, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(selected.onPrimary(for: colorScheme))
                        .padding(.horizontal, 9)
                        .padding(.vertical, 3)
                        .background(Capsule(style: .continuous).fill(primarySwatch))
                }

                HStack(spacing: 10) {
                    Text("14:00")
                        .font(CampusTheme.tabularFont(size: 12, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(previewHighlight)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(selected.surface2(for: colorScheme))
                        )

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Cálculo I · ICEB")
                            .font(CampusTheme.font(size: 13, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(selected.ink(for: colorScheme))
                            .lineLimit(1)
                        Text("Em andamento · 92% freq.")
                            .font(CampusTheme.tabularFont(size: 11, weight: .medium, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .lineLimit(1)
                    }

                    Spacer(minLength: 4)

                    Text("AGORA")
                        .font(CampusTheme.font(size: 10, weight: .heavy, boldBoost: boldBoost))
                        .foregroundStyle(previewHighlight)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Capsule(style: .continuous).fill(selected.surface2(for: colorScheme)))
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .fill(selected.surface1(for: colorScheme))
                        .shadow(
                            color: colorScheme == .dark ? .clear : Color.black.opacity(0.05),
                            radius: 4,
                            x: 0,
                            y: 2
                        )
                )
            }
            .padding(14)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                    .fill(selected.canvas(for: colorScheme))
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                    .strokeBorder(
                        hc ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : primarySwatch.opacity(0.22),
                        lineWidth: hc ? 1.5 : 1
                    )
            )
            .animation(effectiveReduceMotion ? nil : .easeInOut(duration: 0.22), value: colorScheme)
            .animation(effectiveReduceMotion ? nil : .snappy(duration: 0.24), value: selected)

            // Color Sphere Grid
            let columns = Array(repeating: GridItem(.flexible(), spacing: 10), count: 3)
            LazyVGrid(columns: columns, spacing: 12) {
                ForEach(CampusAccentColor.allCases) { option in
                    let isSelected = selected == option
                    let swatch = option.primary(for: colorScheme)
                    let ringColor = colorScheme == .dark ? option.highlight(for: colorScheme) : swatch

                    Button {
                        if effectiveReduceMotion {
                            appearance.accentColor = option
                        } else {
                            withAnimation(.snappy) {
                                appearance.accentColor = option
                            }
                        }
                    } label: {
                        VStack(spacing: 6) {
                            ZStack {
                                Circle()
                                    .strokeBorder(isSelected ? ringColor : .clear, lineWidth: 2)
                                    .frame(width: 48, height: 48)
                                Circle()
                                    .fill(swatch)
                                    .frame(width: 38, height: 38)
                                    .overlay(
                                        Image(systemName: isSelected ? "checkmark" : "")
                                            .font(CampusTheme.iconFont(size: 14, weight: .bold))
                                            .foregroundStyle(option.onPrimary(for: colorScheme))
                                    )
                            }
                            Text(option.displayName)
                                .font(CampusTheme.font(size: 11.5, weight: isSelected ? .bold : .medium, boldBoost: boldBoost))
                                .foregroundStyle(
                                    isSelected
                                        ? CampusTheme.primaryText(for: colorScheme, highContrast: hc)
                                        : CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
                                )
                                .lineLimit(1)
                                .minimumScaleFactor(0.85)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 6)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("\(option.displayName)\(isSelected ? ", selecionada" : "")")
                }
            }
        }
    }
}
