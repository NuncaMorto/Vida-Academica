import SwiftUI
#if os(iOS)
import UIKit
#endif

private let defaultPinLength = 4

public struct AppLockOverlayView: View {
    @Bindable public var lockManager: AppLockManager
    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    @State private var pinInput: String = ""
    @State private var useFullKeyboard: Bool = false
    @State private var passwordInput: String = ""
    @State private var errorMessage: String?
    @State private var didAttemptAutoBiometric: Bool = false
    @State private var archReveal: CGFloat = 0.25

    public init(lockManager: AppLockManager) {
        self.lockManager = lockManager
    }

    private var reduceMotion: Bool {
        systemReduceMotion || appearance.accessibility.reduceMotion
    }

    private var isLockedOut: Bool {
        lockManager.lockoutRemainingSeconds > 0
    }

    private var canUseBiometric: Bool {
        lockManager.isBiometricEnabled && lockManager.biometricAvailable
    }

    public var body: some View {
        let accentColor = appearance.accentColor
        let primaryAccent = accentColor.primary(for: colorScheme)
        let accessibleAccent = CampusTheme.accessibleTextColor(
            primaryAccent,
            scheme: colorScheme,
            accent: accentColor
        )
        let highContrast = appearance.accessibility.highContrastMode
        let minTouch = appearance.accessibility.minTouchHeight
        let feedbackText: String? = {
            if isLockedOut {
                return "Bloqueio temporário: aguarde \(lockManager.lockoutRemainingSeconds)s."
            }
            return errorMessage
        }()

        ZStack {
            CampusArchBackdropView(
                accent: accentColor,
                highContrast: highContrast,
                revealProgress: reduceMotion ? 1.0 : archReveal
            )

            TimelineView(.periodic(from: .now, by: 1.0)) { _ in
                EmptyView()
            }
            .frame(height: 0)
            .onChange(of: Date()) { _, _ in
                lockManager.refreshLockoutCountdown()
            }

            ScrollView(.vertical, showsIndicators: false) {
                VStack(spacing: 28) {
                    Spacer(minLength: 24)

                    // Cabeçalho editorial: medalhão oficial real + título + subtítulo + pontos PIN
                    VStack(spacing: 12) {
                        CampusBrandEmblemMark(
                            size: 76,
                            accent: accentColor,
                            highContrast: highContrast
                        )

                        Text(useFullKeyboard ? "Digite sua senha" : "Digite seu PIN")
                            .font(CampusTheme.font(size: 24, weight: .bold))
                            .foregroundStyle(
                                CampusTheme.primaryText(
                                    for: colorScheme,
                                    highContrast: highContrast,
                                    accent: accentColor
                                )
                            )
                            .multilineTextAlignment(.center)
                            .padding(.top, 6)
                            .accessibilityAddTraits(.isHeader)

                        Text(
                            feedbackText ?? (canUseBiometric
                                ? "Use a senha ou biometria para continuar"
                                : "Use sua senha para continuar")
                        )
                        .font(CampusTheme.font(size: 14, weight: .regular))
                        .foregroundStyle(
                            feedbackText != nil
                                ? CampusSemanticColors.critical(for: colorScheme)
                                : CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast)
                        )
                        .multilineTextAlignment(.center)
                        .frame(maxWidth: 320)

                        if !useFullKeyboard {
                            pinDotsView(
                                accent: primaryAccent,
                                isError: feedbackText != nil,
                                highContrast: highContrast
                            )
                            .padding(.top, 10)
                        }
                    }

                    if !useFullKeyboard {
                        pinKeypadView(
                            accentColor: accentColor,
                            accessibleAccent: accessibleAccent,
                            highContrast: highContrast,
                            minTouch: minTouch
                        )
                    } else {
                        fullKeyboardCardView(
                            accentColor: accentColor,
                            primaryAccent: primaryAccent,
                            accessibleAccent: accessibleAccent,
                            highContrast: highContrast,
                            minTouch: minTouch
                        )
                    }

                    Spacer(minLength: 16)
                }
                .padding(.horizontal, 24)
                .frame(maxWidth: .infinity)
            }
        }
        .onAppear {
            if reduceMotion {
                archReveal = 1.0
            } else {
                withAnimation(CampusMotion.dataReveal(false)) {
                    archReveal = 1.0
                }
            }
            if !didAttemptAutoBiometric && canUseBiometric && !isLockedOut {
                didAttemptAutoBiometric = true
                triggerBiometricUnlock()
            }
        }
    }

    // MARK: - 4 Pontos PIN

    private func pinDotsView(
        accent: Color,
        isError: Bool,
        highContrast: Bool
    ) -> some View {
        let activeColor = isError ? CampusSemanticColors.critical(for: colorScheme) : accent
        let emptyStroke = CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast)

        return HStack(spacing: 16) {
            ForEach(0..<defaultPinLength, id: \.self) { index in
                let filled = index < pinInput.count
                Circle()
                    .fill(filled ? activeColor : Color.clear)
                    .overlay(
                        Circle()
                            .strokeBorder(filled ? activeColor : emptyStroke, lineWidth: 1.5)
                    )
                    .frame(width: 12, height: 12)
                    .scaleEffect(filled && !reduceMotion ? 1.12 : 1.0)
                    .animation(CampusMotion.snappySpring(reduceMotion), value: filled)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(pinInput.count) de \(defaultPinLength) dígitos inseridos")
    }

    // MARK: - Teclado Numérico Minimalista (Página 12)

    private func pinKeypadView(
        accentColor: CampusAccentColor,
        accessibleAccent: Color,
        highContrast: Bool,
        minTouch: CGFloat
    ) -> some View {
        let rows: [[String]] = [
            ["1", "2", "3"],
            ["4", "5", "6"],
            ["7", "8", "9"]
        ]

        return VStack(spacing: 16) {
            ForEach(rows, id: \.self) { row in
                HStack(spacing: 22) {
                    ForEach(row, id: \.self) { digit in
                        pinDigitButton(
                            digit: digit,
                            accentColor: accentColor,
                            highContrast: highContrast
                        )
                    }
                }
            }

            // Linha inferior: Biometria · 0 · Apagar
            HStack(spacing: 22) {
                if canUseBiometric {
                    Button {
                        triggerBiometricUnlock()
                    } label: {
                        Image(systemName: lockManager.biometricLabel == "Face ID" ? "faceid" : "touchid")
                            .font(CampusTheme.iconFont(size: 25, weight: .regular))
                            .foregroundStyle(accessibleAccent)
                            .frame(width: 72, height: 72)
                            .background(
                                Circle()
                                    .fill(accentColor.surface2(for: colorScheme))
                            )
                            .overlay {
                                if highContrast {
                                    Circle()
                                        .strokeBorder(
                                            CampusTheme.cardBorder(for: colorScheme, highContrast: true),
                                            lineWidth: 2
                                        )
                                }
                            }
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                    .accessibilityLabel("Desbloquear com \(lockManager.biometricLabel)")
                } else {
                    Color.clear
                        .frame(width: 72, height: 72)
                        .accessibilityHidden(true)
                }

                pinDigitButton(
                    digit: "0",
                    accentColor: accentColor,
                    highContrast: highContrast
                )

                Button {
                    removeLastPinDigit()
                } label: {
                    Image(systemName: "delete.left")
                        .font(CampusTheme.iconFont(size: 22, weight: .regular))
                        .foregroundStyle(
                            CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast)
                                .opacity(pinInput.isEmpty ? 0.4 : 1.0)
                        )
                        .frame(width: 72, height: 72)
                        .contentShape(Circle())
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .disabled(isLockedOut || pinInput.isEmpty)
                .accessibilityLabel("Apagar último dígito")
            }

            Button {
                pinInput = ""
                errorMessage = nil
                if reduceMotion {
                    useFullKeyboard = true
                } else {
                    withAnimation(CampusMotion.standardAnimation(false)) {
                        useFullKeyboard = true
                    }
                }
            } label: {
                Text("Usar teclado completo")
                    .font(CampusTheme.font(size: 13.5, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .padding(.horizontal, 12)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .padding(.top, 4)
        }
        .frame(maxWidth: 320)
    }

    private func pinDigitButton(
        digit: String,
        accentColor: CampusAccentColor,
        highContrast: Bool
    ) -> some View {
        Button {
            appendPinDigit(digit)
        } label: {
            Text(digit)
                .font(CampusTheme.tabularFont(size: 24, weight: .medium))
                .foregroundStyle(
                    CampusTheme.primaryText(
                        for: colorScheme,
                        highContrast: highContrast,
                        accent: accentColor
                    )
                )
                .frame(width: 72, height: 72)
                .background(
                    Circle()
                        .fill(
                            CampusTheme.cardBackground(
                                for: colorScheme,
                                highContrast: highContrast,
                                accent: accentColor
                            )
                        )
                )
                .overlay(
                    Circle()
                        .strokeBorder(
                            CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                            lineWidth: highContrast ? 2 : 1
                        )
                )
        }
        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
        .disabled(isLockedOut)
        .accessibilityLabel("Dígito \(digit)")
    }

    // MARK: - Modo Teclado Completo (senhas alfanuméricas ou > 4 caracteres)

    private func fullKeyboardCardView(
        accentColor: CampusAccentColor,
        primaryAccent: Color,
        accessibleAccent: Color,
        highContrast: Bool,
        minTouch: CGFloat
    ) -> some View {
        VStack(spacing: 12) {
            VStack(spacing: 14) {
                SecureField("Senha de acesso", text: $passwordInput)
                    .textContentType(.password)
                    .disabled(isLockedOut)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 12)
                    .frame(minHeight: minTouch)
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                            .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: accentColor))
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                            .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast), lineWidth: highContrast ? 1.5 : 1)
                    )
                    .onSubmit {
                        attemptCredentialUnlock(passwordInput, fromPinPad: false)
                    }

                LiquidGlassPrimaryButton(
                    tint: primaryAccent,
                    foreground: accentColor.onPrimary(for: colorScheme),
                    minHeight: max(52, minTouch)
                ) {
                    attemptCredentialUnlock(passwordInput, fromPinPad: false)
                } label: {
                    Text(isLockedOut ? "Aguarde \(lockManager.lockoutRemainingSeconds)s" : "Desbloquear")
                        .font(CampusTheme.font(size: 15, weight: .bold))
                }
                .disabled(isLockedOut || passwordInput.isEmpty)

                if canUseBiometric {
                    Button {
                        triggerBiometricUnlock()
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: lockManager.biometricLabel == "Face ID" ? "faceid" : "touchid")
                                .font(CampusTheme.iconFont(size: 17, weight: .regular))
                                .foregroundStyle(accessibleAccent)
                            Text("Usar \(lockManager.biometricLabel)")
                                .font(CampusTheme.font(size: 14, weight: .semibold))
                                .foregroundStyle(
                                    CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor)
                                )
                        }
                        .frame(maxWidth: .infinity, minHeight: max(50, minTouch))
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(CampusTheme.cardBackground(for: colorScheme, highContrast: highContrast, accent: accentColor))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast), lineWidth: highContrast ? 1.5 : 1)
                        )
                    }
                    .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                }
            }
            .padding(CampusSpacing.lg)
            .liquidGlassCard(
                cornerRadius: CampusRadius.card,
                tint: nil,
                interactive: false,
                highContrast: highContrast
            )

            Button {
                passwordInput = ""
                errorMessage = nil
                if reduceMotion {
                    useFullKeyboard = false
                } else {
                    withAnimation(CampusMotion.standardAnimation(false)) {
                        useFullKeyboard = false
                    }
                }
            } label: {
                Text("Voltar para teclado PIN")
                    .font(CampusTheme.font(size: 13.5, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .padding(.horizontal, 12)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
        }
        .frame(maxWidth: 400)
    }

    // MARK: - Helpers

    private func appendPinDigit(_ digit: String) {
        guard !isLockedOut, pinInput.count < defaultPinLength else { return }
        #if os(iOS)
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        #endif
        errorMessage = nil
        pinInput.append(digit)
        if pinInput.count == defaultPinLength {
            attemptCredentialUnlock(pinInput, fromPinPad: true)
        }
    }

    private func removeLastPinDigit() {
        guard !isLockedOut, !pinInput.isEmpty else { return }
        #if os(iOS)
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        #endif
        pinInput.removeLast()
    }

    private func attemptCredentialUnlock(_ candidate: String, fromPinPad: Bool) {
        if let err = lockManager.verifyPassword(candidate) {
            errorMessage = err
            if fromPinPad {
                pinInput = ""
            } else {
                passwordInput = ""
            }
            #if os(iOS)
            UINotificationFeedbackGenerator().notificationOccurred(.error)
            #endif
        } else {
            pinInput = ""
            passwordInput = ""
            errorMessage = nil
        }
    }

    private func triggerBiometricUnlock() {
        errorMessage = nil
        lockManager.authenticateWithBiometrics { success, msg in
            if !success, let msg, !msg.lowercased().contains("cancel") {
                errorMessage = msg
            }
        }
    }
}

public struct PrivacyBlurOverlayView: View {
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    public init() {}

    public var body: some View {
        let activeAccent = appearance?.accentColor ?? .red
        let highContrast = appearance?.accessibility.highContrastMode ?? false

        ZStack {
            Rectangle()
                .fill(.ultraThinMaterial)
                .ignoresSafeArea()

            VStack(spacing: 14) {
                CampusBrandEmblemMark(size: 72, accent: activeAccent, highContrast: highContrast)
                Text("Vida Acadêmica")
                    .font(CampusTheme.font(size: 17, weight: .semibold))
                    .foregroundStyle(.secondary)
            }
        }
    }
}
