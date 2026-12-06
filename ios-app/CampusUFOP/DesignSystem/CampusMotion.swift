import SwiftUI

/// Tokens centralizados de movimento do Vida Acadêmica (iOS — paridade com `CampusMotion.kt`).
///
/// Todas as especificações respeitam automaticamente `reduceMotion` (`accessibilityReduceMotion`),
/// retornando `nil` ou `.identity` quando "Reduzir Movimento" estiver ativo.
public enum CampusMotion {
    public static let durationFast: Double = 0.13
    public static let durationStandard: Double = 0.19
    public static let durationEmphasized: Double = 0.24
    public static let durationCamera: Double = 0.26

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

    public static func snappySpring(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .spring(response: 0.24, dampingFraction: 0.88)
    }

    public static func bottomSheetTransition(_ reduceMotion: Bool) -> AnyTransition {
        reduceMotion ? .identity : .move(edge: .bottom).combined(with: .opacity)
    }

    public static func expandFadeTransition(_ reduceMotion: Bool) -> AnyTransition {
        reduceMotion ? .identity : .opacity.combined(with: .move(edge: .top))
    }
}
