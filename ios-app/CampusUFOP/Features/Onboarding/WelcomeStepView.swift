import SwiftUI

// MARK: - Step 0: Minimalist Editorial Welcome Screen (#04 — Opção A)

internal struct WelcomeStepView: View {
    let accentColor: CampusAccentColor
    let highContrast: Bool
    let boldBoost: Bool
    let minTouchHeight: CGFloat
    let onStartRegistration: () -> Void
    let onImportBackup: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    @State private var archReveal: CGFloat = 0.0
    @State private var medallionRevealed: Bool = false
    @State private var copyRevealed: Bool = false
    @State private var ctaRevealed: Bool = false

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    var body: some View {
        let primaryAccent = accentColor.primary(for: colorScheme)
        let onPrimary = accentColor.onPrimary(for: colorScheme)
        let accessibleAccent = CampusTheme.accessibleTextColor(
            primaryAccent,
            scheme: colorScheme,
            accent: accentColor
        )
        let ctaHeight = max(54, minTouchHeight)
        let secondaryCtaHeight = max(52, minTouchHeight)
        let controlRadius = CampusRadius.control

        ZStack {
            CampusArchBackdropView(
                accent: accentColor,
                highContrast: highContrast,
                revealProgress: reduceMotion ? 1.0 : archReveal
            )

            VStack(spacing: 0) {
                Spacer(minLength: 28)

                VStack(spacing: 18) {
                    CampusBrandEmblemMark(
                        size: 86,
                        accent: accentColor,
                        highContrast: highContrast
                    )
                    .scaleEffect(medallionRevealed || reduceMotion ? 1.0 : 0.92)
                    .opacity(medallionRevealed || reduceMotion ? 1.0 : 0.0)
                    .animation(CampusMotion.spatialGentle(reduceMotion), value: medallionRevealed)

                    VStack(spacing: 16) {
                        VStack(spacing: 10) {
                            Text("Vida Acadêmica")
                                .font(CampusTheme.font(size: 30, weight: .bold, boldBoost: boldBoost))
                                .foregroundStyle(
                                    CampusTheme.primaryText(
                                        for: colorScheme,
                                        highContrast: highContrast,
                                        accent: accentColor
                                    )
                                )
                                .multilineTextAlignment(.center)
                                .accessibilityAddTraits(.isHeader)

                            Text("Sua rotina na universidade, organizada no seu ritmo e sempre offline.")
                                .font(CampusTheme.font(size: 15, weight: .regular, boldBoost: boldBoost))
                                .foregroundStyle(
                                    CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast)
                                )
                                .multilineTextAlignment(.center)
                                .lineSpacing(3)
                                .frame(maxWidth: 300)
                        }

                        Capsule(style: .continuous)
                            .fill(
                                highContrast
                                    ? CampusTheme.cardBorder(for: colorScheme, highContrast: true)
                                    : primaryAccent.opacity(colorScheme == .dark ? 0.55 : 0.36)
                            )
                            .frame(width: 28, height: 1.5)
                            .padding(.vertical, 2)
                            .accessibilityHidden(true)

                        VStack(spacing: 6) {
                            HStack(spacing: 6) {
                                Image(systemName: "checkmark.shield")
                                    .font(CampusTheme.iconFont(size: 13, weight: .regular))
                                    .foregroundStyle(accessibleAccent)
                                    .accessibilityHidden(true)

                                Text("Aplicativo independente")
                                    .font(CampusTheme.font(size: 13.5, weight: .semibold, boldBoost: boldBoost))
                                    .foregroundStyle(
                                        CampusTheme.primaryText(
                                            for: colorScheme,
                                            highContrast: highContrast,
                                            accent: accentColor
                                        )
                                    )
                            }

                            Text("Feito para estudantes, sem vínculo oficial ou afiliação com a UFOP.")
                                .font(CampusTheme.font(size: 12.5, weight: .regular, boldBoost: boldBoost))
                                .foregroundStyle(
                                    CampusTheme.mutedText(for: colorScheme, highContrast: highContrast)
                                )
                                .multilineTextAlignment(.center)
                                .lineSpacing(2)
                                .frame(maxWidth: 280)
                        }
                        .accessibilityElement(children: .combine)
                    }
                    .opacity(copyRevealed || reduceMotion ? 1.0 : 0.0)
                    .offset(y: copyRevealed || reduceMotion ? 0 : 12)
                    .animation(CampusMotion.spatialGentle(reduceMotion), value: copyRevealed)
                }
                .padding(.horizontal, 24)

                Spacer(minLength: 28)

                VStack(spacing: 12) {
                    Button {
                        onStartRegistration()
                    } label: {
                        HStack(spacing: 8) {
                            Text("Fazer cadastro")
                                .font(CampusTheme.font(size: 15.5, weight: .bold, boldBoost: boldBoost))
                            Image(systemName: "arrow.right")
                                .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                        }
                        .foregroundStyle(onPrimary)
                        .frame(maxWidth: .infinity, minHeight: ctaHeight)
                        .background(
                            RoundedRectangle(cornerRadius: controlRadius, style: .continuous)
                                .fill(primaryAccent)
                        )
                        .overlay {
                            if highContrast {
                                RoundedRectangle(cornerRadius: controlRadius, style: .continuous)
                                    .strokeBorder(
                                        CampusTheme.cardBorder(for: colorScheme, highContrast: true),
                                        lineWidth: 2
                                    )
                            }
                        }
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .campusHoverLift()
                    .accessibilityLabel("Fazer cadastro")
                    .accessibilityHint("Inicia a configuração do seu perfil acadêmico")

                    Button {
                        onImportBackup()
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "clock.arrow.circlepath")
                                .font(CampusTheme.iconFont(size: 15, weight: .regular))
                                .foregroundStyle(accessibleAccent)
                            Text("Importar um backup")
                                .font(CampusTheme.font(size: 15, weight: .semibold, boldBoost: boldBoost))
                                .foregroundStyle(
                                    CampusTheme.primaryText(
                                        for: colorScheme,
                                        highContrast: highContrast,
                                        accent: accentColor
                                    )
                                )
                        }
                        .frame(maxWidth: .infinity, minHeight: secondaryCtaHeight)
                        .background(
                            RoundedRectangle(cornerRadius: controlRadius, style: .continuous)
                                .fill(
                                    CampusTheme.cardBackground(
                                        for: colorScheme,
                                        highContrast: highContrast,
                                        accent: accentColor
                                    )
                                )
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: controlRadius, style: .continuous)
                                .strokeBorder(
                                    CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                                    lineWidth: highContrast ? 2 : 1
                                )
                        )
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .campusHoverLift()
                    .accessibilityLabel("Importar um backup")
                    .accessibilityHint("Seleciona um arquivo .ufopbackup salvo no aparelho")

                    Text("Aceita arquivos .ufopbackup salvos no aparelho")
                        .font(CampusTheme.font(size: 11.5, weight: .regular, boldBoost: boldBoost))
                        .foregroundStyle(
                            CampusTheme.mutedText(for: colorScheme, highContrast: highContrast)
                        )
                        .multilineTextAlignment(.center)
                        .padding(.top, 2)
                }
                .opacity(ctaRevealed || reduceMotion ? 1.0 : 0.0)
                .offset(y: ctaRevealed || reduceMotion ? 0 : 12)
                .animation(CampusMotion.spatialGentle(reduceMotion), value: ctaRevealed)
                .frame(maxWidth: 460)
                .padding(.horizontal, 24)
                .padding(.bottom, 24)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .onAppear {
            if reduceMotion {
                archReveal = 1.0
                medallionRevealed = true
                copyRevealed = true
                ctaRevealed = true
            } else {
                withAnimation(CampusMotion.dataReveal(false)) {
                    archReveal = 1.0
                }
                withAnimation(CampusMotion.spatialGentle(false)?.delay(0.06)) {
                    medallionRevealed = true
                }
                withAnimation(CampusMotion.spatialGentle(false)?.delay(0.12)) {
                    copyRevealed = true
                }
                withAnimation(CampusMotion.spatialGentle(false)?.delay(0.18)) {
                    ctaRevealed = true
                }
            }
        }
    }
}
