import SwiftUI
import UserNotifications

// MARK: - Ajustes & Sub-seções (Personalização, Notificações, Segurança, Backup, Tour/Manutenção)

internal struct ProfilePersonalizationSectionView: View {
    @Bindable var store: CampusStore
    @Bindable var appearance: CampusAppearanceController
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let modes: [(key: String, label: String)] = [("system", "Sistema"), ("light", "Claro"), ("dark", "Escuro")]
        let boldBoost = appearance.accessibility.boldTextBoost

        VStack(alignment: .leading, spacing: 14) {
            Text("Personalização & Tema")
                .font(CampusTheme.font(size: 16, weight: .bold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

            HStack(spacing: 8) {
                ForEach(modes, id: \.key) { mode in
                    let isSelected = appearance.appearanceModeRaw == mode.key
                    Button {
                        withAnimation(.snappy) {
                            appearance.appearanceModeRaw = mode.key
                        }
                    } label: {
                        Text(mode.label)
                            .font(CampusTheme.font(size: 13, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(isSelected ? onPrimaryAccent : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .frame(maxWidth: .infinity, minHeight: 38)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(isSelected ? primaryAccent : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .strokeBorder(
                                        isSelected ? Color.clear : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                                        lineWidth: highContrast ? 1.5 : 1
                                    )
                            )
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                }
            }

            Text("Cor de destaque e pré-visualização")
                .font(CampusTheme.font(size: 13, weight: .semibold, boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

            CampusAccentPalettePreviewGrid(appearance: appearance)

            VStack(alignment: .leading, spacing: 8) {
                Text("Indicador de presença na Agenda")
                    .font(CampusTheme.font(size: 13, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                let indicatorOptions: [(key: String, label: String, icon: String)] = [
                    ("BADGE", "Badge no card", "tag"),
                    ("CARD_BORDER", "Borda colorida", "square")
                ]

                HStack(spacing: 8) {
                    ForEach(indicatorOptions, id: \.key) { option in
                        let isSelected = appearance.attendanceIndicatorStyle == option.key
                        Button {
                            withAnimation(.snappy) {
                                appearance.attendanceIndicatorStyle = option.key
                                store.setAttendanceIndicatorStyle(option.key)
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: option.icon)
                                    .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                                Text(option.label)
                                    .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                                    .lineLimit(1)
                            }
                            .foregroundStyle(isSelected ? onPrimaryAccent : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .frame(maxWidth: .infinity, minHeight: max(42, minTouch))
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(isSelected ? primaryAccent : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .strokeBorder(
                                        isSelected ? Color.clear : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                                        lineWidth: highContrast ? 1.5 : 1
                                    )
                            )
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                        .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                    }
                }

                Text(
                    appearance.attendanceIndicatorStyle == "CARD_BORDER"
                        ? "Remove a pílula interna e contorna o card na cor semântica do status (verde, âmbar ou vermelho)."
                        : "Padrão: exibe a pílula colorida de status (Vou à aula, Cancelada ou Vou faltar) dentro do card."
                )
                .font(CampusTheme.font(size: 11))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                .fixedSize(horizontal: false, vertical: true)
            }
            .padding(.top, 4)
        }
        .padding(16)
        .liquidGlassCard(cornerRadius: CampusRadius.card, tint: primaryAccent, highContrast: highContrast)
    }
}

internal struct ProfileSecurityAndBackupSectionView: View {
    @Bindable var store: CampusStore
    @Bindable var lockManager: AppLockManager
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    @Binding var newPinPassword: String
    @Binding var disablePinPassword: String
    @Binding var lockFeedback: String?
    @Binding var backupPassword: String
    @Binding var backupDocument: UfopTextDocument?
    @Binding var showBackupExporter: Bool
    @Binding var showBackupImporter: Bool
    @Binding var backupFeedback: String?
    @Binding var backupError: String?

    var body: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.lg) {
            ProfileSecuritySectionView(
                lockManager: lockManager,
                primaryAccent: primaryAccent,
                highContrast: highContrast,
                minTouch: minTouch,
                newPinPassword: $newPinPassword,
                disablePinPassword: $disablePinPassword,
                lockFeedback: $lockFeedback
            )

            ProfileBackupSectionView(
                store: store,
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent,
                highContrast: highContrast,
                minTouch: minTouch,
                backupPassword: $backupPassword,
                backupDocument: $backupDocument,
                showBackupExporter: $showBackupExporter,
                showBackupImporter: $showBackupImporter,
                backupFeedback: $backupFeedback,
                backupError: $backupError
            )
        }
    }
}

internal struct ProfileSecuritySectionView: View {
    @Bindable var lockManager: AppLockManager
    let primaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    @Binding var newPinPassword: String
    @Binding var disablePinPassword: String
    @Binding var lockFeedback: String?

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let successTint = CampusSemanticColors.success(for: colorScheme)

        VStack(alignment: .leading, spacing: CampusSpacing.lg) {
            // Card verde suave: Proteção local ativa (paridade Android / Figma P13 2.3)
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: "checkmark.shield")
                        .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                        .foregroundStyle(successTint)
                    Text("Proteção local ativa")
                        .font(CampusTheme.font(size: 15, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                }
                HStack(alignment: .top, spacing: 8) {
                    Image(systemName: "checkmark")
                        .font(CampusTheme.iconFont(size: 12, weight: .bold))
                        .foregroundStyle(successTint)
                        .padding(.top, 2)
                    Text("Seus dados acadêmicos ficam salvos e protegidos apenas neste aparelho")
                        .font(CampusTheme.font(size: 12))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                }
                HStack(alignment: .top, spacing: 8) {
                    Image(systemName: "checkmark")
                        .font(CampusTheme.iconFont(size: 12, weight: .bold))
                        .foregroundStyle(successTint)
                        .padding(.top, 2)
                    Text("PDFs importados são apagados automaticamente logo após a leitura")
                        .font(CampusTheme.font(size: 12))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                    .fill(successTint.opacity(colorScheme == .dark ? 0.14 : 0.08))
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                    .strokeBorder(successTint.opacity(0.35), lineWidth: 1)
            )

            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 8) {
                    Image(systemName: "lock.shield")
                        .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme))
                    Text("Bloqueio do App por Senha e Biometria")
                        .font(CampusTheme.font(size: 15.5, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                }

                Text("AES-256-GCM ativo para dados locais · Pede sua senha ou biometria ao abrir o aplicativo.")
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                if lockManager.isLockEnabled {
                    Label("Bloqueio do aplicativo ativado", systemImage: "checkmark.seal.fill")
                        .font(CampusTheme.font(size: 13, weight: .bold))
                        .foregroundStyle(successTint)

                    if lockManager.biometricAvailable {
                        Toggle(
                            "Usar \(lockManager.biometricLabel)",
                            isOn: Binding(
                                get: { lockManager.isBiometricEnabled },
                                set: { newVal in
                                    lockFeedback = lockManager.setBiometricEnabled(newVal)
                                }
                            )
                        )
                        .tint(primaryAccent)
                    }

                    HStack(spacing: 8) {
                        SecureField("Senha atual para desativar", text: $disablePinPassword)
                            .textFieldStyle(.roundedBorder)
                        Button("Desativar") {
                            if let err = lockManager.disableLock(currentPassword: disablePinPassword) {
                                lockFeedback = err
                            } else {
                                disablePinPassword = ""
                                lockFeedback = "Bloqueio desativado."
                            }
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(CampusSemanticColors.destructive(for: colorScheme))
                        .minimumTouchTarget(minTouch)
                    }
                } else {
                    HStack(spacing: 8) {
                        SecureField("Definir senha (mín. 4 dígitos)", text: $newPinPassword)
                            .textFieldStyle(.roundedBorder)
                        Button("Ativar") {
                            if let err = lockManager.enableLock(password: newPinPassword, allowBiometric: lockManager.biometricAvailable) {
                                lockFeedback = err
                            } else {
                                newPinPassword = ""
                                lockFeedback = "Bloqueio ativado com sucesso."
                            }
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(primaryAccent)
                        .minimumTouchTarget(minTouch)
                    }
                }

                if let lockFeedback {
                    Text(lockFeedback)
                        .font(CampusTheme.font(size: 12, weight: .semibold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme))
                }
            }
            .padding(16)
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: primaryAccent, highContrast: highContrast)
        }
    }
}

internal struct ProfileBackupSectionView: View {
    @Bindable var store: CampusStore
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    @Binding var backupPassword: String
    @Binding var backupDocument: UfopTextDocument?
    @Binding var showBackupExporter: Bool
    @Binding var showBackupImporter: Bool
    @Binding var backupFeedback: String?
    @Binding var backupError: String?

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Backup Portátil (.ufopbackup)")
                .font(CampusTheme.font(size: 16, weight: .bold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

            Text("Exporte ou restaure disciplinas, horários, faltas, notas e avaliações usando criptografia PBKDF2 + AES-GCM.")
                .font(CampusTheme.font(size: 12))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

            SecureField("Senha do backup", text: $backupPassword)
                .textFieldStyle(.roundedBorder)

            HStack(spacing: 10) {
                Button {
                    do {
                        let content = try store.exportEncryptedBackup(password: backupPassword)
                        backupDocument = UfopTextDocument(text: content)
                        showBackupExporter = true
                    } catch {
                        backupError = error.localizedDescription
                        backupFeedback = nil
                    }
                } label: {
                    Label("Exportar", systemImage: "square.and.arrow.up")
                        .font(CampusTheme.font(size: 13, weight: .bold))
                        .foregroundStyle(onPrimaryAccent)
                        .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(primaryAccent)
                        )
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)

                Button {
                    backupError = nil
                    showBackupImporter = true
                } label: {
                    Label("Restaurar", systemImage: "arrow.down.doc")
                        .font(CampusTheme.font(size: 13, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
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
                .minimumTouchTarget(minTouch)
            }

            if let backupFeedback {
                Text(backupFeedback)
                    .font(CampusTheme.font(size: 12, weight: .semibold))
                    .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme))
            }
            if let backupError {
                Text(backupError)
                    .font(CampusTheme.font(size: 12, weight: .semibold))
                    .foregroundStyle(CampusSemanticColors.destructive(for: colorScheme))
            }
        }
        .padding(16)
        .liquidGlassCard(cornerRadius: 20, tint: primaryAccent, highContrast: highContrast)
    }
}

internal struct ProfileTourAndMaintenanceSectionView: View {
    @Bindable var store: CampusStore
    let primaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    @Binding var showResetSeedConfirmation: Bool

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 10) {
                Text("Guia Interativo")
                    .font(CampusTheme.font(size: 16, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                Text("Reveja a apresentação rápida em 4 etapas do Vida Acadêmica.")
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                Button {
                    store.guidedTourCompleted = false
                } label: {
                    Label("Refazer Tour Guiado do App", systemImage: "map")
                        .font(CampusTheme.font(size: 13, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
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
                .minimumTouchTarget(minTouch)
            }
            .padding(16)
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: primaryAccent, highContrast: highContrast)

            Button {
                showResetSeedConfirmation = true
            } label: {
                Label("Restaurar grade de demonstração 2026.2", systemImage: "arrow.counterclockwise")
                    .font(CampusTheme.font(size: 13, weight: .bold))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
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
            .minimumTouchTarget(minTouch)
        }
    }
}

// MARK: - 5. Feedback e Suporte & FAQ e Sobre (Sign Out vive no rodapé raiz do Perfil)

private enum FeedbackIntentMode: String, CaseIterable, Identifiable {
    case reportBug = "Reportar problema"
    case suggestImprovement = "Sugerir melhoria"

    var id: String { rawValue }

    var systemImage: String {
        switch self {
        case .reportBug: return "exclamationmark.bubble.fill"
        case .suggestImprovement: return "lightbulb.fill"
        }
    }

    var githubLabel: String {
        switch self {
        case .reportBug: return "bug"
        case .suggestImprovement: return "enhancement"
        }
    }

    var actionTitle: String {
        switch self {
        case .reportBug: return "Reportar problema no GitHub"
        case .suggestImprovement: return "Enviar sugestão no GitHub"
        }
    }
}

internal struct ProfileFeedbackSectionView: View {
    let campusLabel: String
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.openURL) private var openURL
    @State private var selectedMode: FeedbackIntentMode = .reportBug

    var body: some View {
        let accessibleAccent = CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme)

        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 10) {
                Image(systemName: "bubble.left.and.exclamationmark.bubble.right.fill")
                    .font(CampusTheme.iconFont(size: 18, weight: .bold))
                    .foregroundStyle(accessibleAccent)
                    .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 2) {
                    Text("Feedback e Suporte")
                        .font(CampusTheme.font(size: 16, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .accessibilityAddTraits(.isHeader)

                    Text("Escolha o tipo de envio abaixo para abrir diretamente no repositório aberto.")
                        .font(CampusTheme.font(size: 12))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .fixedSize(horizontal: false, vertical: true)
                }
            }

            HStack(spacing: 8) {
                ForEach(FeedbackIntentMode.allCases) { mode in
                    let isSelected = selectedMode == mode
                    Button {
                        withAnimation(.snappy) {
                            selectedMode = mode
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: mode.systemImage)
                                .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                                .accessibilityHidden(true)
                            Text(mode.rawValue)
                                .font(CampusTheme.font(size: 12.5, weight: .bold))
                                .lineLimit(1)
                                .minimumScaleFactor(0.85)
                        }
                        .foregroundStyle(
                            isSelected
                                ? onPrimaryAccent
                                : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast)
                        )
                        .frame(maxWidth: .infinity, minHeight: max(42, minTouch - 4))
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(isSelected ? primaryAccent : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .strokeBorder(
                                    isSelected ? Color.clear : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                                    lineWidth: highContrast ? 1.5 : 1
                                )
                        )
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                }
            }

            HStack(spacing: 8) {
                Image(systemName: "mappin.and.ellipse")
                    .font(CampusTheme.iconFont(size: 13, weight: .semibold))
                    .foregroundStyle(accessibleAccent)
                    .accessibilityHidden(true)

                Text(campusLabel)
                    .font(CampusTheme.font(size: 12, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .fixedSize(horizontal: false, vertical: true)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .frame(maxWidth: .infinity, alignment: .leading)
            .liquidGlassCard(cornerRadius: CampusRadius.control, highContrast: highContrast, useSurface2: true)

            Button {
                let rawUrl = "https://github.com/NuncaMorto/Vida-Academica/issues/new?labels=\(selectedMode.githubLabel)"
                if let url = URL(string: rawUrl) {
                    openURL(url)
                }
            } label: {
                Label(selectedMode.actionTitle, systemImage: "arrow.up.right.square")
                    .font(CampusTheme.font(size: 13, weight: .bold))
                    .foregroundStyle(onPrimaryAccent)
                    .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .fill(primaryAccent)
                    )
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel(selectedMode.actionTitle)

            Button {
                if let url = URL(string: "https://github.com/NuncaMorto/Vida-Academica/issues") {
                    openURL(url)
                }
            } label: {
                HStack(spacing: 8) {
                    GitHubOctocatShape()
                        .fill(accessibleAccent)
                        .frame(width: 16, height: 16)
                        .accessibilityHidden(true)
                    Text("Acompanhar issues e sugestões")
                        .font(CampusTheme.font(size: 13, weight: .bold))
                        .foregroundStyle(accessibleAccent)
                }
                .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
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
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Acompanhar issues e sugestões no GitHub")
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .liquidGlassCard(cornerRadius: CampusRadius.card, tint: primaryAccent, highContrast: highContrast)
    }
}

private struct ProfileFaqEntry: Identifiable {
    let id: String
    let category: String
    let question: String
    let answer: String
}

internal struct ProfileFaqSectionView: View {
    let primaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    @Binding var expandedFaqIds: Set<String>

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.openURL) private var openURL

    private let faqEntries: [ProfileFaqEntry] = [
        ProfileFaqEntry(
            id: "offline",
            category: "Privacidade",
            question: "Meus dados ficam salvos apenas no celular?",
            answer: "Sim. Tudo funciona offline-first com criptografia AES-256-GCM usando chave protegida no Keychain do iOS."
        ),
        ProfileFaqEntry(
            id: "pdfs",
            category: "PDF & dados",
            question: "O aplicativo guarda os PDFs que eu importo?",
            answer: "Não. O texto do Atestado de Matrícula, Plano de Ensino e Histórico Escolar é extraído em memória e qualquer cópia temporária é removida imediatamente."
        ),
        ProfileFaqEntry(
            id: "absences",
            category: "Faltas & frequência",
            question: "Como funciona o cálculo de faltas e aulas canceladas?",
            answer: "A referência de 25% da carga horária corresponde ao limite padrão (ex.: 60h = 18 faltas). Marcar uma aula como cancelada na aba Hoje nunca adiciona falta."
        ),
        ProfileFaqEntry(
            id: "cre",
            category: "Matriz & CRE",
            question: "Como calcular meu CRE e verificar a matriz?",
            answer: "Na aba Curso, abra Matriz Curricular ou importe seu Histórico Escolar em PDF para calcular seu CRE e simular notas futuras."
        ),
        ProfileFaqEntry(
            id: "backup",
            category: "Segurança",
            question: "Como transferir meus dados para outro aparelho?",
            answer: "Vá em Perfil → Configurações → Segurança & Backup, defina uma senha forte e exporte o arquivo criptografado (.ufopbackup)."
        )
    ]

    var body: some View {
        let accessibleAccent = CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme)

        // Accordions agrupados sem linhas divisórias 1px (Rodada 3 · Opção A)
        CampusGroupedList(spacing: CampusSpacing.md) {
            ForEach(faqEntries) { entry in
                let isExpanded = expandedFaqIds.contains(entry.id)
                VStack(alignment: .leading, spacing: 6) {
                    Button {
                        if isExpanded {
                            expandedFaqIds.remove(entry.id)
                        } else {
                            expandedFaqIds.insert(entry.id)
                        }
                    } label: {
                        HStack(spacing: 10) {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(entry.category)
                                    .font(CampusTheme.font(size: 11.5, weight: .semibold))
                                    .foregroundStyle(accessibleAccent)
                                Text(entry.question)
                                    .font(CampusTheme.font(size: 14, weight: .semibold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                    .multilineTextAlignment(.leading)
                            }
                            Spacer(minLength: 4)
                            CampusAccordionChevronCapsule(isExpanded: isExpanded)
                        }
                        .padding(.vertical, 2)
                    }
                    .buttonStyle(ChevronCapsuleAccordionButtonStyle())
                    .minimumTouchTarget(minTouch)

                    if isExpanded {
                        Text(entry.answer)
                            .font(CampusTheme.font(size: 13))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.top, 2)
                    }
                }
            }
        }

        // Card vertical "Projeto estudantil independente" fiel ao original (sem pílulas de stack)
        VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 4) {
                Text("Projeto estudantil independente")
                    .font(CampusTheme.font(size: 15, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                Text("Sem vínculo oficial com a UFOP · Código aberto, gratuito e 100% offline.")
                    .font(CampusTheme.font(size: 12.5))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .fixedSize(horizontal: false, vertical: true)
            }

            Button {
                if let url = URL(string: "https://github.com/NuncaMorto/Vida-Academica") {
                    openURL(url)
                }
            } label: {
                HStack(spacing: 8) {
                    GitHubOctocatShape()
                        .fill(accessibleAccent)
                        .frame(width: 16, height: 16)
                        .accessibilityHidden(true)
                    Text("Ver código no GitHub")
                        .font(CampusTheme.font(size: 13.5, weight: .bold))
                        .foregroundStyle(accessibleAccent)
                    Image(systemName: "arrow.up.right")
                        .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                        .foregroundStyle(accessibleAccent)
                        .accessibilityHidden(true)
                }
                .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                )
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .accessibilityLabel("Ver código no GitHub")
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, highContrast: highContrast)
    }
}

private struct GitHubOctocatShape: Shape {
    func path(in rect: CGRect) -> Path {
        let sx = rect.width / 24.0
        let sy = rect.height / 24.0
        func pt(_ x: CGFloat, _ y: CGFloat) -> CGPoint {
            CGPoint(x: rect.minX + x * sx, y: rect.minY + y * sy)
        }

        var path = Path()
        path.move(to: pt(12.0, 0.3))
        path.addCurve(to: pt(0.0, 12.3), control1: pt(5.37, 0.3), control2: pt(0.0, 5.67))
        path.addCurve(to: pt(8.21, 23.69), control1: pt(0.0, 17.6), control2: pt(3.44, 22.1))
        path.addCurve(to: pt(9.03, 23.11), control1: pt(8.81, 23.8), control2: pt(9.03, 23.43))
        path.addCurve(to: pt(9.01, 21.05), control1: pt(9.03, 22.82), control2: pt(9.02, 22.06))
        path.addCurve(to: pt(4.97, 19.44), control1: pt(5.67, 21.78), control2: pt(4.97, 19.44))
        path.addCurve(to: pt(3.64, 17.68), control1: pt(4.42, 18.05), control2: pt(3.64, 17.68))
        path.addCurve(to: pt(3.72, 16.95), control1: pt(2.55, 16.93), control2: pt(3.72, 16.95))
        path.addCurve(to: pt(5.56, 18.19), control1: pt(4.92, 17.03), control2: pt(5.56, 18.19))
        path.addCurve(to: pt(9.05, 19.19), control1: pt(6.63, 20.02), control2: pt(8.37, 19.49))
        path.addCurve(to: pt(9.81, 17.59), control1: pt(9.16, 18.41), control2: pt(9.47, 17.89))
        path.addCurve(to: pt(4.34, 11.66), control1: pt(7.14, 17.29), control2: pt(4.34, 16.26))
        path.addCurve(to: pt(5.58, 8.44), control1: pt(4.34, 10.35), control2: pt(4.81, 9.28))
        path.addCurve(to: pt(5.70, 5.26), control1: pt(5.46, 8.14), control2: pt(5.04, 6.92))
        path.addCurve(to: pt(9.00, 6.49), control1: pt(5.70, 5.26), control2: pt(6.71, 4.94))
        path.addCurve(to: pt(12.0, 6.09), control1: pt(9.96, 6.22), control2: pt(10.98, 6.09))
        path.addCurve(to: pt(15.0, 6.49), control1: pt(13.02, 6.09), control2: pt(14.04, 6.23))
        path.addCurve(to: pt(18.30, 5.26), control1: pt(17.29, 4.94), control2: pt(18.30, 5.26))
        path.addCurve(to: pt(18.42, 8.44), control1: pt(18.95, 6.91), control2: pt(18.54, 8.13))
        path.addCurve(to: pt(19.66, 11.66), control1: pt(19.19, 9.28), control2: pt(19.66, 10.35))
        path.addCurve(to: pt(14.18, 17.58), control1: pt(19.66, 16.27), control2: pt(16.85, 17.28))
        path.addCurve(to: pt(14.99, 19.80), control1: pt(14.61, 17.95), control2: pt(14.99, 18.68))
        path.addCurve(to: pt(14.98, 23.09), control1: pt(14.99, 21.40), control2: pt(14.98, 22.70))
        path.addCurve(to: pt(15.81, 23.67), control1: pt(14.98, 23.41), control2: pt(15.20, 23.79))
        path.addCurve(to: pt(24.0, 12.3), control1: pt(20.56, 22.1), control2: pt(24.0, 17.6))
        path.addCurve(to: pt(12.0, 0.3), control1: pt(24.0, 5.67), control2: pt(18.63, 0.3))
        path.closeSubpath()
        return path
    }
}

// MARK: - 4. Notificações 100% Offline

internal struct ProfileNotificationsSettingsCard: View {
    @Bindable var store: CampusStore
    @Bindable var appearance: CampusAppearanceController
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.openURL) private var openURL
    @State private var scheduler = CampusNotificationScheduler.shared

    private var boldBoost: Bool {
        appearance.accessibility.boldTextBoost
    }

    private var prefs: NotificationPreferences {
        store.notificationPreferences
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 8) {
                Image(systemName: "bell.badge.fill")
                    .font(CampusTheme.iconFont(size: 16, weight: .bold))
                    .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme))
                Text("Notificações")
                    .font(CampusTheme.font(size: 16, weight: .bold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
            }
            .accessibilityAddTraits(.isHeader)

            if scheduler.authorizationStatus == .notDetermined || scheduler.authorizationStatus == .denied {
                permissionBannerCard
            }

            // Grupo 1 — Lembretes de aula
            VStack(alignment: .leading, spacing: 12) {
                Text("LEMBRETES DE AULA")
                    .font(CampusTheme.font(size: 11, weight: .bold, boldBoost: boldBoost))
                    .tracking(0.8)
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .accessibilityAddTraits(.isHeader)

                notificationToggleRow(
                    title: "Aviso antes da aula",
                    subtitle: "Com sala e botões rápidos de presença",
                    isOn: Binding(
                        get: { prefs.classReminderEnabled },
                        set: { next in
                            var updated = prefs
                            updated.classReminderEnabled = next
                            store.setNotificationPreferences(updated)
                        }
                    )
                )

                VStack(alignment: .leading, spacing: 8) {
                    Text("Antecedência")
                        .font(CampusTheme.font(size: 13, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                    HStack(spacing: 8) {
                        ForEach(NotificationPreferences.allowedLeadMinutes, id: \.self) { minutes in
                            let isSelected = prefs.classLeadMinutes == minutes
                            Button {
                                withAnimation(.snappy) {
                                    var updated = prefs
                                    updated.classLeadMinutes = minutes
                                    store.setNotificationPreferences(updated)
                                }
                            } label: {
                                Text("\(minutes) min")
                                    .font(CampusTheme.tabularFont(size: 13, weight: .bold, boldBoost: boldBoost))
                                    .foregroundStyle(isSelected ? onPrimaryAccent : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                    .frame(maxWidth: .infinity, minHeight: max(40, minTouch - 4))
                                    .background(
                                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                            .fill(isSelected ? primaryAccent : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                                    )
                                    .overlay(
                                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                            .strokeBorder(
                                                isSelected ? Color.clear : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                                                lineWidth: highContrast ? 1.5 : 1
                                            )
                                    )
                            }
                            .buttonStyle(.plain)
                            .minimumTouchTarget(minTouch)
                            .accessibilityLabel("Avisar \(minutes) minutos antes da aula")
                            .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                        }
                    }
                }

                notificationToggleRow(
                    title: "Cartão ao vivo (Live Activity)",
                    subtitle: "Contagem regressiva na tela de bloqueio",
                    isOn: Binding(
                        get: { prefs.liveActivityEnabled },
                        set: { next in
                            var updated = prefs
                            updated.liveActivityEnabled = next
                            store.setNotificationPreferences(updated)
                        }
                    )
                )
            }
            .padding(16)
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: primaryAccent, highContrast: highContrast)

            // Grupo 2 — Prazos e acompanhamento
            VStack(alignment: .leading, spacing: 14) {
                Text("PRAZOS E ACOMPANHAMENTO")
                    .font(CampusTheme.font(size: 11, weight: .bold, boldBoost: boldBoost))
                    .tracking(0.8)
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .accessibilityAddTraits(.isHeader)

                notificationToggleRow(
                    title: "Provas e entregas",
                    subtitle: "Avisar 3 dias e 1 dia antes às 09:00",
                    isOn: Binding(
                        get: { prefs.deadlineReminderEnabled },
                        set: { next in
                            var updated = prefs
                            updated.deadlineReminderEnabled = next
                            store.setNotificationPreferences(updated)
                        }
                    )
                )

                notificationToggleRow(
                    title: "Alerta de limite de faltas",
                    subtitle: "Somente ao passar de 65% ou 85%",
                    isOn: Binding(
                        get: { prefs.absenceAlertEnabled },
                        set: { next in
                            var updated = prefs
                            updated.absenceAlertEnabled = next
                            store.setNotificationPreferences(updated)
                        }
                    )
                )

                notificationToggleRow(
                    title: "Resumo matinal",
                    subtitle: "Dias com aula às 07:30 · silêncio no fim de semana",
                    isOn: Binding(
                        get: { prefs.morningSummaryEnabled },
                        set: { next in
                            var updated = prefs
                            updated.morningSummaryEnabled = next
                            store.setNotificationPreferences(updated)
                        }
                    )
                )
            }
            .padding(16)
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: primaryAccent, highContrast: highContrast)

            // Card informativo offline (Surface 2, 20pt)
            HStack(alignment: .top, spacing: 10) {
                Image(systemName: "icloud.slash.fill")
                    .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                    .foregroundStyle(CampusSemanticColors.success(for: colorScheme))
                    .accessibilityHidden(true)

                Text("100% offline no aparelho: todos os lembretes são agendados localmente a partir do seu SQLite — sem servidor, sem push externo e sem rastreamento.")
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .fixedSize(horizontal: false, vertical: true)
            }
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .liquidGlassCard(cornerRadius: 20, highContrast: highContrast, useSurface2: true)
        }
        .onAppear {
            scheduler.refreshAuthorizationStatus()
        }
    }

    @ViewBuilder
    private var permissionBannerCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(
                scheduler.authorizationStatus == .denied
                    ? "Permissão de notificações bloqueada"
                    : "Ativar notificações no iOS"
            )
            .font(CampusTheme.font(size: 14, weight: .bold, boldBoost: boldBoost))
            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

            Text("Permita notificações para receber lembretes antes das aulas, prazos e alertas de falta.")
                .font(CampusTheme.font(size: 12))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                .fixedSize(horizontal: false, vertical: true)

            if scheduler.authorizationStatus == .notDetermined {
                Button {
                    scheduler.requestPermissionIfNeeded()
                } label: {
                    Label("Permitir notificações", systemImage: "bell.badge")
                        .font(CampusTheme.font(size: 13, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(onPrimaryAccent)
                        .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(primaryAccent)
                        )
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Permitir notificações")
            } else {
                #if os(iOS)
                Button {
                    if let settingsUrl = URL(string: UIApplication.openSettingsURLString) {
                        openURL(settingsUrl)
                    }
                } label: {
                    Label("Abrir ajustes do sistema", systemImage: "gearshape")
                        .font(CampusTheme.font(size: 13, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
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
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Abrir ajustes do sistema")
                #endif
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .liquidGlassCard(cornerRadius: 20, tint: CampusSemanticColors.warningVivid(for: colorScheme), highContrast: highContrast)
    }

    private func notificationToggleRow(
        title: String,
        subtitle: String,
        isOn: Binding<Bool>
    ) -> some View {
        Toggle(isOn: isOn) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(CampusTheme.font(size: 14, weight: .semibold, boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                Text(subtitle)
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .tint(primaryAccent)
        .minimumTouchTarget(minTouch)
        .accessibilityLabel(title)
        .accessibilityHint(subtitle)
    }
}
