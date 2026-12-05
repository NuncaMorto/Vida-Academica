import SwiftUI

internal enum OnboardingSetupMethod: String, CaseIterable {
    case certificate = "Atestado (PDF)"
    case manual = "Manual"
    case backup = "Backup"
}

// MARK: - Step 1: Identidade, Atestado e Backup

internal struct OnboardingStep1View: View {
    @Bindable var store: CampusStore
    @Bindable var appearance: CampusAppearanceController
    @Binding var setupMethod: OnboardingSetupMethod
    @Binding var manualName: String
    @Binding var manualRegistration: String
    @Binding var manualCourseName: String
    @Binding var manualCampus: String
    let importedCourses: [DisciplineSummaryCard]
    let certificateStatusText: String?
    let step1Error: String?
    let accent: Color
    let highContrast: Bool
    let onSelectCertificate: () -> Void
    let onContinueToSyllabi: () -> Void
    let onSaveManualAndContinue: () -> Void
    let onSelectBackup: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            VStack(alignment: .leading, spacing: 6) {
                Text("Bem-vindo ao Vida Acadêmica")
                    .font(CampusTheme.font(size: 26, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                Text("Importe seu Atestado de Matrícula (PDF), configure manualmente ou restaure um backup criptografado.")
                    .font(CampusTheme.font(size: 14))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                Text("Aplicativo independente para estudantes, sem vínculo oficial ou afiliação com a UFOP.")
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
            }

            Picker("Método de cadastro", selection: $setupMethod) {
                ForEach(OnboardingSetupMethod.allCases, id: \.self) { method in
                    Text(method.rawValue).tag(method)
                }
            }
            .pickerStyle(.segmented)

            if let step1Error {
                let errorTone = CampusSemanticColors.critical(for: colorScheme)
                Text(step1Error)
                    .font(CampusTheme.font(size: 13, weight: .semibold))
                    .foregroundStyle(errorTone)
                    .padding(12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: 12).fill(errorTone.opacity(0.14)))
            }

            switch setupMethod {
            case .certificate:
                VStack(alignment: .leading, spacing: 14) {
                    HStack(spacing: 10) {
                        Image(systemName: "doc.text.magnifyingglass")
                            .font(CampusTheme.iconFont(size: 22))
                            .foregroundStyle(accent)

                        VStack(alignment: .leading, spacing: 3) {
                            Text("Atestado de Matrícula (PDF)")
                                .font(CampusTheme.font(size: 15, weight: .bold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            Text("O PDF é lido localmente em memória e descartado logo em seguida. Disciplinas EAD e salas do ICEB / Bloco de Salas são detectadas automaticamente.")
                                .font(CampusTheme.font(size: 12))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        }
                    }

                    LiquidGlassPrimaryButton(
                        tint: accent,
                        foreground: appearance.accentColor.onPrimary(for: colorScheme),
                        minHeight: appearance.accessibility.minTouchHeight
                    ) {
                        onSelectCertificate()
                    } label: {
                        Label("Selecionar Atestado (PDF)", systemImage: "arrow.up.doc.fill")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                    }

                    if let certificateStatusText {
                        Text(certificateStatusText)
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                            .foregroundStyle(accent)
                    }

                    if !importedCourses.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            ForEach(importedCourses) { disc in
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text("\(disc.code) · \(disc.name)")
                                            .font(CampusTheme.font(size: 13, weight: .bold))
                                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                        Text(store.isCourseEad(disc.id) ? "A distância (EAD) · \(disc.workloadHours)h" : "\(disc.location) · \(disc.workloadHours)h")
                                            .font(CampusTheme.tabularFont(size: 11, weight: .regular))
                                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                    }
                                    Spacer()
                                    if store.isCourseEad(disc.id) {
                                        Text("EAD")
                                            .font(CampusTheme.font(size: 10, weight: .bold))
                                            .foregroundStyle(CampusTheme.mathBlue)
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 3)
                                            .background(Capsule().fill(CampusTheme.selectedPillBackground(for: colorScheme)))
                                    }
                                }
                                .padding(10)
                                .background(RoundedRectangle(cornerRadius: 12).fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast)))
                            }
                        }

                        LiquidGlassPrimaryButton(
                            tint: accent,
                            foreground: appearance.accentColor.onPrimary(for: colorScheme),
                            minHeight: appearance.accessibility.minTouchHeight
                        ) {
                            onContinueToSyllabi()
                        } label: {
                            Label("Continuar para Planos de Ensino", systemImage: "arrow.right")
                                .font(CampusTheme.font(size: 15, weight: .bold))
                        }
                    }
                }
                .padding(18)
                .liquidGlassCard(tint: accent, highContrast: highContrast)

            case .manual:
                VStack(alignment: .leading, spacing: 14) {
                    Text("Configure seu perfil e adicione suas disciplinas depois (com nome de professor opcional).")
                        .font(CampusTheme.font(size: 13))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                    OnboardingTextField(title: "Nome completo", placeholder: "Ex.: Lucas Almeida", text: $manualName, highContrast: highContrast)
                    OnboardingTextField(title: "Matrícula (opcional)", placeholder: "Ex.: 24.2.1165", text: $manualRegistration, highContrast: highContrast)

                    if !UfopCurriculumCatalog.allCourses.isEmpty {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Curso")
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                            Picker("Curso", selection: $manualCourseName) {
                                ForEach(UfopCurriculumCatalog.allCourses) { course in
                                    Text("\(course.name) (\(course.campus))").tag(course.name)
                                }
                            }
                            .pickerStyle(.menu)
                            .tint(accent)
                        }
                    } else {
                        OnboardingTextField(title: "Curso", placeholder: "Ex.: Ciência da Computação", text: $manualCourseName, highContrast: highContrast)
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        Text("Campus")
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        Picker("Campus", selection: $manualCampus) {
                            Text("Ouro Preto").tag("Ouro Preto")
                            Text("Mariana").tag("Mariana")
                            Text("João Monlevade").tag("João Monlevade")
                        }
                        .pickerStyle(.segmented)
                    }

                    LiquidGlassPrimaryButton(
                        tint: accent,
                        foreground: appearance.accentColor.onPrimary(for: colorScheme),
                        minHeight: appearance.accessibility.minTouchHeight
                    ) {
                        onSaveManualAndContinue()
                    } label: {
                        Label("Continuar para Personalização", systemImage: "arrow.right")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                    }
                }
                .padding(18)
                .liquidGlassCard(tint: accent, highContrast: highContrast)

            case .backup:
                VStack(alignment: .leading, spacing: 14) {
                    Text("Importe um arquivo `.ufopbackup` criptografado gerado anteriormente neste aparelho ou no Android.")
                        .font(CampusTheme.font(size: 13))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                    LiquidGlassPrimaryButton(
                        tint: accent,
                        foreground: appearance.accentColor.onPrimary(for: colorScheme),
                        minHeight: appearance.accessibility.minTouchHeight
                    ) {
                        onSelectBackup()
                    } label: {
                        Label("Selecionar arquivo .ufopbackup", systemImage: "key.fill")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                    }
                }
                .padding(18)
                .liquidGlassCard(tint: accent, highContrast: highContrast)
            }
        }
    }
}

// MARK: - Step 2: Planos de Ensino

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

                Text("Envie o PDF do plano de ensino em cada disciplina correspondente. O app valida se é o plano correto e verifica divisão de notas e datas.")
                    .font(CampusTheme.font(size: 14))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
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
                                .font(CampusTheme.font(size: 12, weight: .bold))
                                .foregroundStyle(accent)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .liquidGlassCapsule(selected: false, accent: accent, highContrast: highContrast)
                        }
                        .buttonStyle(.plain)
                    }

                    if let report {
                        if let err = report.errorMessage {
                            Text(err)
                                .font(CampusTheme.font(size: 12, weight: .semibold))
                                .foregroundStyle(CampusSemanticColors.critical(for: colorScheme))
                        } else if let warn = report.warningMessage {
                            let warnTone = CampusSemanticColors.warningVivid(for: colorScheme)
                            HStack(alignment: .top, spacing: 8) {
                                Image(systemName: "exclamationmark.triangle.fill")
                                    .foregroundStyle(warnTone)
                                Text(warn)
                                    .font(CampusTheme.font(size: 12, weight: .medium))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            }
                            .padding(10)
                            .background(RoundedRectangle(cornerRadius: 10).fill(warnTone.opacity(0.14)))
                        } else {
                            HStack(spacing: 6) {
                                Image(systemName: "checkmark.circle.fill")
                                    .foregroundStyle(CampusTheme.algebraGreen)
                                Text("Plano validado · \(report.parsedAssessments.count) avaliação(ões) importada(s)")
                                    .font(CampusTheme.tabularFont(size: 12, weight: .semibold))
                                    .foregroundStyle(CampusTheme.algebraGreen)
                            }
                        }
                    }
                }
                .padding(14)
                .liquidGlassCard(cornerRadius: 18, tint: accent, highContrast: highContrast)
            }

            HStack(spacing: 12) {
                Button {
                    onContinue()
                } label: {
                    Text("Pular por enquanto")
                        .font(CampusTheme.font(size: 14, weight: .semibold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .frame(maxWidth: .infinity, minHeight: minTouchHeight)
                        .liquidGlassCapsule(selected: false, accent: accent, highContrast: highContrast)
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

// MARK: - Step 3: Personalização & Acessibilidade Prompt

internal struct OnboardingStep3View: View {
    @Bindable var appearance: CampusAppearanceController
    let accent: Color
    let highContrast: Bool
    let onConfigureAccessibility: () -> Void
    let onFinish: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            VStack(alignment: .leading, spacing: 6) {
                Text("Personalização")
                    .font(CampusTheme.font(size: 24, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                Text("Escolha tema claro ou escuro e uma das 9 cores de destaque. Você poderá alterar tudo em Perfil → Configurações.")
                    .font(CampusTheme.font(size: 14))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }

            VStack(alignment: .leading, spacing: 12) {
                Text("Aparência")
                    .font(CampusTheme.font(size: 14, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                Picker("Modo", selection: $appearance.appearanceModeRaw) {
                    Text("Sistema").tag("system")
                    Text("Claro").tag("light")
                    Text("Escuro").tag("dark")
                }
                .pickerStyle(.segmented)

                Text("Cor principal")
                    .font(CampusTheme.font(size: 14, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .padding(.top, 4)

                CampusAccentPalettePreviewGrid(appearance: appearance)
            }
            .padding(16)
            .liquidGlassCard(cornerRadius: 24, tint: accent, highContrast: highContrast)

            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 10) {
                    Image(systemName: "accessibility")
                        .font(CampusTheme.iconFont(size: 20, weight: .semibold))
                        .foregroundStyle(accent)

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
                            .font(CampusTheme.font(size: 13, weight: .bold))
                            .foregroundStyle(accent)
                            .frame(maxWidth: .infinity, minHeight: appearance.accessibility.minTouchHeight)
                            .liquidGlassCapsule(selected: false, accent: accent, highContrast: highContrast)
                    }
                    .buttonStyle(.plain)

                    LiquidGlassPrimaryButton(
                        tint: accent,
                        foreground: appearance.accentColor.onPrimary(for: colorScheme),
                        minHeight: appearance.accessibility.minTouchHeight
                    ) {
                        onFinish()
                    } label: {
                        Text("Não · Concluir")
                            .font(CampusTheme.font(size: 14, weight: .bold))
                    }
                }
            }
            .padding(16)
            .liquidGlassCard(tint: accent, highContrast: highContrast)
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
