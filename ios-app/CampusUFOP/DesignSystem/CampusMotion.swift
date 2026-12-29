import SwiftUI

/// Tokens centralizados de movimento do Vida Acadêmica (iOS — paridade com `CampusMotion.kt` e Figma Motion System).
///
/// Separação estrita entre **Spatial Springs** (posição, escala, layout) e **Effects Curves**
/// (opacidade, cor, borda — sem overshoot). Todas as especificações respeitam automaticamente
/// `reduceMotion` (`accessibilityReduceMotion`), retornando `nil` ou `.identity` quando
/// "Reduzir Movimento" estiver ativo.
public enum CampusMotion {
    public static let durationFast: Double = 0.13
    public static let durationStandard: Double = 0.19
    public static let durationEmphasized: Double = 0.24
    public static let durationCamera: Double = 0.26
    public static let durationDataReveal: Double = 0.42

    public static func fast(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .timingCurve(0.05, 0.7, 0.1, 1.0, duration: durationFast)
    }

    public static func standard(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .timingCurve(0.05, 0.7, 0.1, 1.0, duration: durationStandard)
    }

    public static func emphasized(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .timingCurve(0.05, 0.7, 0.1, 1.0, duration: durationEmphasized)
    }

    public static func camera(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .timingCurve(0.05, 0.7, 0.1, 1.0, duration: durationCamera)
    }

    public static func dataReveal(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .timingCurve(0.2, 0.0, 0.0, 1.0, duration: durationDataReveal)
    }

    public static func snappySpring(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .spring(response: 0.24, dampingFraction: 0.88)
    }

    /// Spatial spring ágil para seletores, chips, check-in e retorno elástico.
    public static func spatialSnappy(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .spring(duration: 0.28, bounce: 0.14)
    }

    /// Spatial spring suave para onboarding, barras de progresso e sub-fluxos.
    public static func spatialGentle(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .spring(duration: 0.34, bounce: 0.08)
    }

    /// Spatial spring tátil rápido para *press scale* em cards e CTAs.
    public static func pressTactile(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .spring(duration: 0.18, bounce: 0.18)
    }

    public static func bottomSheetTransition(_ reduceMotion: Bool) -> AnyTransition {
        reduceMotion ? .identity : .move(edge: .bottom).combined(with: .opacity)
    }

    public static func expandFadeTransition(_ reduceMotion: Bool) -> AnyTransition {
        reduceMotion ? .identity : .opacity.combined(with: .move(edge: .top))
    }

    public static func directionalSegmentTransition(forward: Bool, reduceMotion: Bool) -> AnyTransition {
        guard !reduceMotion else { return .identity }
        let insertionEdge: Edge = forward ? .trailing : .leading
        let removalEdge: Edge = forward ? .leading : .trailing
        return .asymmetric(
            insertion: .move(edge: insertionEdge).combined(with: .opacity),
            removal: .move(edge: removalEdge).combined(with: .opacity)
        )
    }

    public static func hierarchicalPushTransition(_ reduceMotion: Bool) -> AnyTransition {
        guard !reduceMotion else { return .identity }
        return .asymmetric(
            insertion: .move(edge: .trailing).combined(with: .opacity),
            removal: .move(edge: .leading).combined(with: .opacity)
        )
    }
}

/// Estilo de botão com *press scale* tátil (`0.975x`) que respeita `reduceMotion`.
public struct CampusPressScaleButtonStyle: ButtonStyle {
    public let reduceMotion: Bool
    public let targetScale: CGFloat

    public init(reduceMotion: Bool, targetScale: CGFloat = 0.975) {
        self.reduceMotion = reduceMotion
        self.targetScale = targetScale
    }

    public func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed && !reduceMotion ? targetScale : 1.0)
            .animation(CampusMotion.pressTactile(reduceMotion), value: configuration.isPressed)
    }
}
