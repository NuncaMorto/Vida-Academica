import SwiftUI

// MARK: - Toolbar Action Partitioning & Overflow Menu

public struct CampusOverflowAction: Identifiable {
    public let id: String
    public let title: String
    public let systemImage: String
    public let role: ButtonRole?
    public let isDisabled: Bool
    public let handler: () -> Void

    public init(
        id: String,
        title: String,
        systemImage: String,
        role: ButtonRole? = nil,
        isDisabled: Bool = false,
        handler: @escaping () -> Void
    ) {
        self.id = id
        self.title = title
        self.systemImage = systemImage
        self.role = role
        self.isDisabled = isDisabled
        self.handler = handler
    }
}

public enum CampusToolbarLayout {
    /// Particiona ações de toolbar respeitando `CampusLimits.maxVisibleToolbarActions` (máximo 3 visíveis,
    /// reservando 1 vaga para o botão de overflow quando houver excedente).
    public static func partition<T>(
        _ actions: [T],
        maxVisible: Int = CampusLimits.maxVisibleToolbarActions
    ) -> (visible: [T], overflow: [T]) {
        let clampedLimit = max(0, min(maxVisible, CampusLimits.maxVisibleToolbarActions))
        guard clampedLimit > 0 else {
            return (visible: [], overflow: actions)
        }
        if actions.count <= clampedLimit {
            return (visible: actions, overflow: [])
        }
        let directCount = max(0, clampedLimit - 1)
        return (
            visible: Array(actions.prefix(directCount)),
            overflow: Array(actions.dropFirst(directCount))
        )
    }
}

public struct CampusOverflowMenu: View {
    public let actions: [CampusOverflowAction]

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    public init(actions: [CampusOverflowAction]) {
        self.actions = actions
    }

    private var activeAccent: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    public var body: some View {
        if !actions.isEmpty {
            Menu {
                ForEach(actions) { action in
                    Button(role: action.role) {
                        action.handler()
                    } label: {
                        Label(action.title, systemImage: action.systemImage)
                    }
                    .disabled(action.isDisabled)
                }
            } label: {
                Image(systemName: "ellipsis")
                    .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent))
                    .frame(minWidth: minTouch, minHeight: minTouch)
                    .contentShape(Rectangle())
            }
            .campusHoverLift()
            .accessibilityLabel("Mais opções")
        }
    }
}
