import SwiftUI

// MARK: - Step 1: Cadastro & Atestado (#01, #02, #05, #06, #07, #08, #09)

internal struct OnboardingStep1View: View {
    @Bindable var store: CampusStore
    @Bindable var appearance: CampusAppearanceController
    @Binding var manualName: String
    @Binding var manualRegistration: String
    @Binding var manualCourseName: String
    @Binding var manualCampus: String
    let importedCourses: [DisciplineSummaryCard]
    let accent: Color
    let highContrast: Bool
    let onSelectCertificate: () -> Void
    let onContinueToSyllabi: () -> Void
    let onSaveManualAndContinue: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @State private var showCertificateInfoAlert: Bool = false

    private let campusOptions: [String] = ["Ouro Preto", "Mariana", "João Monlevade"]

    var body: some View {
        let minTouch = appearance.accessibility.minTouchHeight
        let accessibleAccent = CampusTheme.accessibleTextColor(
            accent,
            scheme: colorScheme,
            accent: appearance.accentColor
        )

        VStack(alignment: .leading, spacing: 18) {
            // #08: Título direto e limpo, sem subtítulo longo abaixo
            Text("Bem-vindo ao Vida Acadêmica")
                .font(CampusTheme.font(size: 26, weight: .bold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                .accessibilityAddTraits(.isHeader)

            // #06: Bloco enxuto do Atestado de Matrícula (botão limpo + ícone 'i' no canto)
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 10) {
                    Image(systemName: "doc.text.magnifyingglass")
                        .font(CampusTheme.iconFont(size: 19, weight: .semibold))
                        .foregroundStyle(accessibleAccent)
                        .accessibilityHidden(true)

                    Text("Atestado de Matrícula (PDF)")
                        .font(CampusTheme.font(size: 15, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))

                    Spacer(minLength: 4)

                    Button {
                        showCertificateInfoAlert = true
                    } label: {
                        Image(systemName: "info.circle")
                            .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                            .foregroundStyle(accessibleAccent)
                            .frame(width: 36, height: 36)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityLabel("Informações sobre o Atestado de Matrícula")
                }

                LiquidGlassPrimaryButton(
                    tint: accent,
                    foreground: appearance.accentColor.onPrimary(for: colorScheme),
                    minHeight: minTouch
                ) {
                    onSelectCertificate()
                } label: {
                    Label("Importar Atestado (PDF)", systemImage: "arrow.up.doc.fill")
                        .font(CampusTheme.font(size: 15, weight: .bold))
                        .lineLimit(1)
                        .minimumScaleFactor(0.9)
                }

                if !importedCourses.isEmpty {
                    VStack(alignment: .leading, spacing: 10) {
                        ForEach(importedCourses) { disc in
                            HStack(spacing: 10) {
                                Circle()
                                    .fill(accessibleAccent)
                                    .frame(width: 6, height: 6)
                                    .accessibilityHidden(true)

                                VStack(alignment: .leading, spacing: 2) {
                                    Text("\(disc.code) · \(disc.name)")
                                        .font(CampusTheme.font(size: 13.5, weight: .semibold))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                                    Text(
                                        store.isCourseEad(disc.id)
                                            ? "EAD · \(disc.workloadHours)h"
                                            : "\(disc.location) · \(disc.workloadHours)h"
                                    )
                                        .font(CampusTheme.tabularFont(size: 11.5, weight: .regular))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                }
                                Spacer(minLength: 4)
                            }
                            .padding(.vertical, 2)
                        }
                    }
                    .padding(.top, 4)
                }
            }
            .padding(CampusSpacing.lg)
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, highContrast: highContrast)

            // Formulário de perfil acadêmico (#01, #02, #05 sem card de backup, #09 sem "Pular foto")
            VStack(alignment: .leading, spacing: 14) {
                Text("Seus dados acadêmicos")
                    .font(CampusTheme.font(size: 15, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))

                OnboardingTextField(
                    title: "Nome completo",
                    placeholder: "Ex.: Lucas Almeida",
                    text: $manualName,
                    highContrast: highContrast,
                    accentColor: appearance.accentColor,
                    minTouchHeight: minTouch
                )

                OnboardingTextField(
                    title: "Matrícula (opcional)",
                    placeholder: "Ex.: 24.2.1165",
                    text: $manualRegistration,
                    highContrast: highContrast,
                    accentColor: appearance.accentColor,
                    minTouchHeight: minTouch
                )

                // #01: Campo de Curso + Matriz identificada + Selecionar dos 54 cursos em largura total
                OnboardingCourseSelectorBlock(
                    courseName: $manualCourseName,
                    campusName: $manualCampus,
                    accentColor: appearance.accentColor,
                    highContrast: highContrast,
                    minTouchHeight: minTouch
                )

                // #02: Seletor de Campus universitário em dropdown arredondado
                VStack(alignment: .leading, spacing: 6) {
                    Text("Campus universitário")
                        .font(CampusTheme.font(size: 13, weight: .semibold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                    Menu {
                        ForEach(campusOptions, id: \.self) { campus in
                            Button {
                                manualCampus = campus
                            } label: {
                                if manualCampus == campus {
                                    Label(campus, systemImage: "checkmark")
                                } else {
                                    Text(campus)
                                }
                            }
                        }
                    } label: {
                        HStack(spacing: 10) {
                            Image(systemName: "mappin.and.ellipse")
                                .font(CampusTheme.iconFont(size: 15, weight: .semibold))
                                .foregroundStyle(accessibleAccent)
                                .accessibilityHidden(true)

                            Text(manualCampus.isEmpty ? "Ouro Preto" : manualCampus)
                                .font(CampusTheme.font(size: 15, weight: .medium))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))

                            Spacer(minLength: 8)

                            Image(systemName: "chevron.up.chevron.down")
                                .font(CampusTheme.iconFont(size: 12, weight: .bold))
                                .foregroundStyle(accessibleAccent)
                                .accessibilityHidden(true)
                        }
                        .padding(.horizontal, 14)
                        .frame(maxWidth: .infinity, minHeight: minTouch)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: appearance.accentColor))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                                .strokeBorder(
                                    CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                                    lineWidth: highContrast ? 1.5 : 1
                                )
                        )
                    }
                    .accessibilityLabel("Campus universitário: \(manualCampus)")
                }

                LiquidGlassPrimaryButton(
                    tint: accent,
                    foreground: appearance.accentColor.onPrimary(for: colorScheme),
                    minHeight: minTouch
                ) {
                    if importedCourses.isEmpty {
                        onSaveManualAndContinue()
                    } else {
                        onContinueToSyllabi()
                    }
                } label: {
                    Label(
                        importedCourses.isEmpty ? "Continuar para Personalização" : "Continuar para Planos de Ensino",
                        systemImage: "arrow.right"
                    )
                    .font(CampusTheme.font(size: 15, weight: .bold))
                }
                .padding(.top, 4)
            }
            .padding(CampusSpacing.lg)
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, highContrast: highContrast)
        }
        .alert("Atestado de Matrícula (PDF)", isPresented: $showCertificateInfoAlert) {
            Button("Entendi", role: .cancel) {}
        } message: {
            Text("O PDF é processado localmente em memória no seu aparelho e descartado logo em seguida. Disciplinas presenciais, EAD, horários e salas do ICEB / Bloco de Salas são preenchidos automaticamente.")
        }
    }
}

// MARK: - Step 2: Planos de Ensino (#11)

internal struct OnboardingStep2View: View {
    let courses: [DisciplineSummaryCard]
    let syllabusReportsByCourseId: [String: SyllabusImportReport]
    let minTouchHeight: CGFloat
    let accent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let onSendSyllabus: (DisciplineSummaryCard) -> Void
    let onContinue: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            VStack(alignment: .leading, spacing: 6) {
                Text("Planos de Ensino (Opcional)")
                    .font(CampusTheme.font(size: 24, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .accessibilityAddTraits(.isHeader)

                // #11: Subtítulo único conciso (sem caixa separada de contagem de disciplinas)
                Text("Envie os planos em PDF para importar docente, critérios e datas. Se faltar alguma disciplina, você pode cadastrá-la e enviar os planos depois.")
                    .font(CampusTheme.font(size: 14))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .fixedSize(horizontal: false, vertical: true)
            }

            ForEach(courses) { disc in
                let report = syllabusReportsByCourseId[disc.id]
                VStack(alignment: .leading, spacing: 10) {
                    HStack(alignment: .top) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(disc.code)
                                .font(CampusTheme.font(size: 11, weight: .bold))
                                .foregroundStyle(accent)
                            Text(disc.name)
                                .font(CampusTheme.font(size: 15, weight: .bold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            if !disc.professor.isEmpty {
                                Text("Prof.: \(disc.professor)")
                                    .font(CampusTheme.font(size: 12))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            }
                        }

                        Spacer()

                        Button {
                            onSendSyllabus(disc)
                        } label: {
                            Label(report?.matchedCourse == true ? "Reenviar" : "Enviar PDF", systemImage: "doc.badge.plus")
                                .font(CampusTheme.font(size: 12.5, weight: .semibold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast), lineWidth: highContrast ? 1.5 : 1)
                                )
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouchHeight)
                    }

                    if let report {
                        if let err = report.errorMessage {
                            Text(err)
                                .font(CampusTheme.font(size: 12, weight: .semibold))
                                .foregroundStyle(CampusSemanticColors.critical(for: colorScheme))
                        } else if let warn = report.warningMessage {
                            let warnTone = CampusSemanticColors.warningVivid(for: colorScheme)
                            HStack(alignment: .top, spacing: 8) {
                                Image(systemName: "exclamationmark.triangle")
                                    .foregroundStyle(warnTone)
                                Text(warn)
                                    .font(CampusTheme.font(size: 12, weight: .medium))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            }
                            .padding(10)
                            .background(RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous).fill(warnTone.opacity(0.12)))
                        } else {
                            HStack(spacing: 6) {
                                Image(systemName: "checkmark.circle")
                                    .foregroundStyle(CampusTheme.algebraGreen)
                                Text("Plano validado · \(report.parsedAssessments.count) avaliação(ões) importada(s)")
                                    .font(CampusTheme.tabularFont(size: 12, weight: .semibold))
                                    .foregroundStyle(CampusTheme.algebraGreen)
                            }
                        }
                    }
                }
                .padding(CampusSpacing.lg)
                .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, highContrast: highContrast)
            }

            HStack(spacing: 12) {
                Button {
                    onContinue()
                } label: {
                    Text("Pular por enquanto")
                        .font(CampusTheme.font(size: 14, weight: .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .frame(maxWidth: .infinity, minHeight: minTouchHeight)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast), lineWidth: highContrast ? 1.5 : 1)
                        )
                }
                .buttonStyle(.plain)

                LiquidGlassPrimaryButton(
                    tint: accent,
                    foreground: onPrimaryAccent,
                    minHeight: minTouchHeight
                ) {
                    onContinue()
                } label: {
                    Text("Continuar")
                        .font(CampusTheme.font(size: 15, weight: .bold))
                }
            }
        }
    }
}

// MARK: - Step 3: Personalização & Acessibilidade Prompt (#12)

internal struct OnboardingStep3View: View {
    @Bindable var appearance: CampusAppearanceController
    let accent: Color
    let highContrast: Bool
    let onConfigureAccessibility: () -> Void
    let onFinish: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    private var effectiveReduceMotion: Bool {
        systemReduceMotion || appearance.accessibility.reduceMotion
    }

    var body: some View {
        let minTouch = appearance.accessibility.minTouchHeight

        VStack(alignment: .leading, spacing: 18) {
            VStack(alignment: .leading, spacing: 6) {
                Text("Personalização")
                    .font(CampusTheme.font(size: 24, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .accessibilityAddTraits(.isHeader)

                Text("Escolha tema claro ou escuro e uma das \(CampusAccentColor.allCases.count) cores de destaque. Você poderá alterar tudo em Perfil → Configurações.")
                    .font(CampusTheme.font(size: 14))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }

            VStack(alignment: .leading, spacing: 12) {
                Text("Aparência")
                    .font(CampusTheme.font(size: 14, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                // #12: Cards animados de Modo Claro / Escuro / Sistema respeitando reduceMotion
                HStack(spacing: 10) {
                    OnboardingThemeModeCard(
                        title: "Claro",
                        systemImage: "sun.max.fill",
                        isSelected: appearance.appearanceModeRaw == "light",
                        accentColor: appearance.accentColor,
                        highContrast: highContrast,
                        reduceMotion: effectiveReduceMotion,
                        minTouchHeight: minTouch
                    ) {
                        selectAppearanceMode("light")
                    }

                    OnboardingThemeModeCard(
                        title: "Escuro",
                        systemImage: "moon.stars.fill",
                        isSelected: appearance.appearanceModeRaw == "dark",
                        accentColor: appearance.accentColor,
                        highContrast: highContrast,
                        reduceMotion: effectiveReduceMotion,
                        minTouchHeight: minTouch
                    ) {
                        selectAppearanceMode("dark")
                    }

                    OnboardingThemeModeCard(
                        title: "Sistema",
                        systemImage: "circle.lefthalf.filled",
                        isSelected: appearance.appearanceModeRaw == "system",
                        accentColor: appearance.accentColor,
                        highContrast: highContrast,
                        reduceMotion: effectiveReduceMotion,
                        minTouchHeight: minTouch
                    ) {
                        selectAppearanceMode("system")
                    }
                }
                .animation(effectiveReduceMotion ? nil : .snappy(duration: 0.28), value: appearance.appearanceModeRaw)

                Text("Cor principal")
                    .font(CampusTheme.font(size: 14, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .padding(.top, 4)

                CampusAccentPalettePreviewGrid(appearance: appearance)
            }
            .padding(CampusSpacing.lg)
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, highContrast: highContrast)

            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 10) {
                    Image(systemName: "accessibility")
                        .font(CampusTheme.iconFont(size: 20, weight: .regular))
                        .foregroundStyle(
                            CampusTheme.accessibleTextColor(accent, scheme: colorScheme, accent: appearance.accentColor)
                        )

                    VStack(alignment: .leading, spacing: 3) {
                        Text("Precisa configurar acessibilidade?")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                        Text("Oferecemos ajustes para leitor de tela (VoiceOver), fonte ampliada, alto contraste, negrito e alvos táteis de 56pt.")
                            .font(CampusTheme.font(size: 12))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    }
                }

                HStack(spacing: 10) {
                    Button {
                        onConfigureAccessibility()
                    } label: {
                        Text("Sim, configurar agora")
                            .font(CampusTheme.font(size: 13.5, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .frame(maxWidth: .infinity, minHeight: minTouch)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast))
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast), lineWidth: highContrast ? 1.5 : 1)
                            )
                    }
                    .buttonStyle(.plain)

                    LiquidGlassPrimaryButton(
                        tint: accent,
                        foreground: appearance.accentColor.onPrimary(for: colorScheme),
                        minHeight: minTouch
                    ) {
                        onFinish()
                    } label: {
                        Text("Não · Concluir")
                            .font(CampusTheme.font(size: 14, weight: .bold))
                    }
                }
            }
            .padding(CampusSpacing.lg)
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, highContrast: highContrast)
        }
    }

    private func selectAppearanceMode(_ mode: String) {
        if effectiveReduceMotion {
            appearance.appearanceModeRaw = mode
        } else {
            withAnimation(.snappy(duration: 0.28)) {
                appearance.appearanceModeRaw = mode
            }
        }
    }
}

// MARK: - Step 4: Acessibilidade

internal struct OnboardingStep4View: View {
    @Bindable var appearance: CampusAppearanceController
    let accent: Color
    let highContrast: Bool
    let onFinish: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            VStack(alignment: .leading, spacing: 6) {
                Text("Acessibilidade")
                    .font(CampusTheme.font(size: 24, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .accessibilityAddTraits(.isHeader)

                Text("Ajuste conforme sua preferência visual e motora.")
                    .font(CampusTheme.font(size: 14))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }

            AccessibilityControlsSection(appearance: appearance)

            LiquidGlassPrimaryButton(
                tint: accent,
                foreground: appearance.accentColor.onPrimary(for: colorScheme),
                minHeight: appearance.accessibility.minTouchHeight
            ) {
                onFinish()
            } label: {
                Label("Concluir e iniciar Tour Guiado", systemImage: "checkmark.circle.fill")
                    .font(CampusTheme.font(size: 15, weight: .bold))
            }
        }
    }
}
