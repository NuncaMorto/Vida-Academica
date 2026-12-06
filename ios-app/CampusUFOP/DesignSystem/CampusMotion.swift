import SwiftUI

/// Tokens centralizados de movimento do Vida Acadêmica (iOS — paridade com `CampusMotion.kt`).
///
/// Todas as especificações respeitam automaticamente `reduceMotion` (`accessibilityReduceMotion`),
/// retornando `nil` ou `.identity` quando "Reduzir Movimento" estiver ativo.
public enum CampusMotion {
    public static let durationFast: Double = 0.15
    public static let durationStandard: Double = 0.22
    public static let durationEmphasized: Double = 0.28
    public static let durationCamera: Double = 0.32

    public static func fast(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .easeOut(duration: durationFast)
    }

    public static func standard(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .easeInOut(duration: durationStandard)
    }

    public static func emphasized(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .easeInOut(duration: durationEmphasized)
    }

    public static func camera(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .easeInOut(duration: durationCamera)
    }

    public static func snappySpring(_ reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .spring(response: 0.28, dampingFraction: 0.78)
    }

    public static func bottomSheetTransition(_ reduceMotion: Bool) -> AnyTransition {
        reduceMotion ? .identity : .move(edge: .bottom).combined(with: .opacity)
    }

    public static func expandFadeTransition(_ reduceMotion: Bool) -> AnyTransition {
        reduceMotion ? .identity : .opacity.combined(with: .move(edge: .top))
    }
}
