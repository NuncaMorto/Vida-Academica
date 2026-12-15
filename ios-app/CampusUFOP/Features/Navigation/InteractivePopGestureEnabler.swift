import SwiftUI
#if os(iOS)
import UIKit

/// Restaura com segurança o gesto interativo de voltar pela borda (`interactivePopGestureRecognizer`)
/// em `NavigationStack` que oculta a barra nativa (`.navigationBarHidden(true)`).
///
/// Nunca atribui `delegate = nil` (o que congelaria o `UINavigationController` ao arrastar na raiz):
/// utiliza um `UIGestureRecognizerDelegate` dedicado que só autoriza o gesto quando
/// `navigationController.viewControllers.count > 1` e não há transição simultânea em andamento.
public struct InteractivePopGestureEnabler: UIViewControllerRepresentable {
    public init() {}

    public func makeCoordinator() -> Coordinator {
        Coordinator()
    }

    public func makeUIViewController(context: Context) -> ProbeViewController {
        let controller = ProbeViewController()
        controller.coordinator = context.coordinator
        return controller
    }

    public func updateUIViewController(_ uiViewController: ProbeViewController, context: Context) {
        uiViewController.coordinator = context.coordinator
        uiViewController.attachSafePopDelegateIfNeeded()
    }

    public static func dismantleUIViewController(_ uiViewController: ProbeViewController, coordinator: Coordinator) {
        coordinator.restoreOriginalDelegateIfOwned()
    }

    @MainActor
    public final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        weak var navigationController: UINavigationController?
        weak var originalDelegate: UIGestureRecognizerDelegate?
        var hasCapturedOriginalDelegate: Bool = false

        func bind(to navController: UINavigationController) {
            guard let popRecognizer = navController.interactivePopGestureRecognizer else { return }
            if navigationController !== navController {
                restoreOriginalDelegateIfOwned()
                navigationController = navController
                originalDelegate = popRecognizer.delegate
                hasCapturedOriginalDelegate = true
            }
            popRecognizer.isEnabled = true
            if popRecognizer.delegate !== self {
                popRecognizer.delegate = self
            }
        }

        func restoreOriginalDelegateIfOwned() {
            guard hasCapturedOriginalDelegate,
                  let nav = navigationController,
                  let popRecognizer = nav.interactivePopGestureRecognizer else {
                return
            }
            if popRecognizer.delegate === self {
                popRecognizer.delegate = originalDelegate
            }
            hasCapturedOriginalDelegate = false
            navigationController = nil
            originalDelegate = nil
        }

        public func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
            guard let nav = navigationController else { return false }
            return nav.viewControllers.count > 1 && nav.transitionCoordinator == nil
        }

        public func gestureRecognizer(
            _ gestureRecognizer: UIGestureRecognizer,
            shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer
        ) -> Bool {
            false
        }
    }

    @MainActor
    public final class ProbeViewController: UIViewController {
        weak var coordinator: Coordinator?

        public override func viewDidLoad() {
            super.viewDidLoad()
            view.backgroundColor = .clear
            view.isUserInteractionEnabled = false
        }

        public override func didMove(toParent parent: UIViewController?) {
            super.didMove(toParent: parent)
            attachSafePopDelegateIfNeeded()
        }

        public override func viewDidAppear(_ animated: Bool) {
            super.viewDidAppear(animated)
            attachSafePopDelegateIfNeeded()
        }

        func attachSafePopDelegateIfNeeded() {
            guard let nav = resolveNavigationController() else { return }
            coordinator?.bind(to: nav)
        }

        private func resolveNavigationController() -> UINavigationController? {
            if let direct = navigationController {
                return direct
            }
            var cursor: UIViewController? = parent
            while let current = cursor {
                if let nav = current as? UINavigationController {
                    return nav
                }
                if let nav = current.navigationController {
                    return nav
                }
                cursor = current.parent
            }
            return nil
        }
    }
}
#else
public struct InteractivePopGestureEnabler: View {
    public init() {}
    public var body: some View { EmptyView() }
}
#endif
