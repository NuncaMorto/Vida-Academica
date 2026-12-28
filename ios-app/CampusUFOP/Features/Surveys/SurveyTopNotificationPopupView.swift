import SwiftUI

/// Pop-up flutuante estilo notificação heads-up que desliza do topo da tela quando há
/// pesquisa ativa pendente. Aceita toque para responder, botão fechar ou arrastar para cima.
public struct SurveyTopNotificationPopupView: View {
    public let survey: CommunitySurvey?
    public let pendingCount: Int
    public let visible: Bool
    public let accentColor: CampusAccentColor
    public let highContrast: Bool
    public let reduceMotion: Bool
    public let minTouch: CGFloat
    public let onRespond: (CommunitySurvey) -> Void
    public let onDismiss: (CommunitySurvey) -> Void

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion
    @State private var armed: Bool = false
    @State private var dragOffsetY: CGFloat = 0
    @State private var isDraggingBanner: Bool = false
    @State private var autoDismissedSurveyIds: Set<String> = []

    private static let autoDismissDelayNanoseconds: UInt64 = 7_000_000_000

    public init(
        survey: CommunitySurvey?,
        pendingCount: Int,
        visible: Bool,
        accentColor: CampusAccentColor,
        highContrast: Bool,
        reduceMotion: Bool,
        minTouch: CGFloat,
        onRespond: @escaping (CommunitySurvey) -> Void,
        onDismiss: @escaping (CommunitySurvey) -> Void
    ) {
        self.survey = survey
        self.pendingCount = pendingCount
        self.visible = visible
        self.accentColor = accentColor
        self.highContrast = highContrast
        self.reduceMotion = reduceMotion
        self.minTouch = minTouch
        self.onRespond = onRespond
        self.onDismiss = onDismiss
    }

    private var effectiveReduceMotion: Bool {
        reduceMotion || systemReduceMotion
    }

    private var shouldShow: Bool {
        guard visible, armed, let activeSurvey = survey else { return false }
        return !autoDismissedSurveyIds.contains(activeSurvey.id)
    }

    public var body: some View {
        let primaryAccent = accentColor.primary(for: colorScheme)
        let onPrimary = accentColor.onPrimary(for: colorScheme)

        Group {
            if shouldShow, let activeSurvey = survey {
                popupCard(
                    survey: activeSurvey,
                    primaryAccent: primaryAccent,
                    onPrimary: onPrimary
                )
                .offset(y: min(dragOffsetY, 0))
                .gesture(
                    DragGesture(minimumDistance: 8)
                        .onChanged { value in
                            isDraggingBanner = true
                            if value.translation.height < 0 {
                                dragOffsetY = max(value.translation.height, -96)
                            } else {
                                dragOffsetY = 0
                            }
                        }
                        .onEnded { value in
                            isDraggingBanner = false
                            if value.translation.height < -32 {
                                dragOffsetY = 0
                                onDismiss(activeSurvey)
                            } else {
                                if effectiveReduceMotion {
                                    dragOffsetY = 0
                                } else {
                                    withAnimation(.spring(response: 0.28, dampingFraction: 0.82)) {
                                        dragOffsetY = 0
                                    }
                                }
                            }
                        }
                )
                .transition(
                    effectiveReduceMotion
                        ? .opacity
                        : .move(edge: .top).combined(with: .opacity)
                )
            }
        }
        .animation(
            effectiveReduceMotion ? nil : .spring(response: 0.38, dampingFraction: 0.82),
            value: shouldShow
        )
        .task(id: "\(survey?.id ?? "")_\(visible)_\(isDraggingBanner)") {
            guard let activeSurvey = survey, visible else {
                armed = false
                return
            }
            guard !autoDismissedSurveyIds.contains(activeSurvey.id) else {
                armed = false
                return
            }
            if !armed {
                if !effectiveReduceMotion {
                    try? await Task.sleep(nanoseconds: 380_000_000)
                }
                guard !Task.isCancelled else { return }
                armed = true
            }
            // #16: Recolhe automaticamente após ~7s sem ocultar a pesquisa de Perfil -> Pesquisas
            guard !isDraggingBanner else { return }
            try? await Task.sleep(nanoseconds: Self.autoDismissDelayNanoseconds)
            guard !Task.isCancelled else { return }
            autoDismissedSurveyIds.insert(activeSurvey.id)
        }
    }

    private func popupCard(
        survey activeSurvey: CommunitySurvey,
        primaryAccent: Color,
        onPrimary: Color
    ) -> some View {
        let questionsLabel = activeSurvey.questions.count == 1
            ? "1 pergunta"
            : "\(activeSurvey.questions.count) perguntas"
        let extraCount = pendingCount - 1
        let extraLabel = extraCount > 0
            ? (extraCount == 1 ? " · +1 ativa" : " · +\(extraCount) ativas")
            : ""
        let surfaceBg = CampusTheme.cardBackground(
            for: colorScheme,
            highContrast: highContrast,
            accent: accentColor
        )

        return VStack(spacing: 8) {
            HStack(spacing: 12) {
                ZStack {
                    Circle()
                        .fill(accentColor.softTint(for: colorScheme))
                        .frame(width: 40, height: 40)
                    Image(systemName: "checkmark.bubble.fill")
                        .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                        .foregroundStyle(
                            CampusTheme.accessibleTextColor(
                                primaryAccent,
                                scheme: colorScheme,
                                accent: accentColor
                            )
                        )
                }
                .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 2) {
                    Text("Pesquisa da Comunidade · \(questionsLabel)\(extraLabel)")
                        .font(CampusTheme.font(size: 11, weight: .semibold))
                        .foregroundStyle(
                            CampusTheme.accessibleTextColor(
                                primaryAccent,
                                scheme: colorScheme,
                                accent: accentColor
                            )
                        )
                        .lineLimit(1)

                    Text(activeSurvey.title)
                        .font(CampusTheme.font(size: 14, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(1)

                    Text("Toque para responder anonimamente com seu RA")
                        .font(CampusTheme.font(size: 12))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                Button {
                    onDismiss(activeSurvey)
                } label: {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 13, weight: .bold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .frame(width: max(36, minTouch - 8), height: max(36, minTouch - 8))
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Dispensar notificação de pesquisa")
            }

            HStack(alignment: .center) {
                Capsule(style: .continuous)
                    .fill(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast).opacity(0.45))
                    .frame(width: 34, height: 3.5)
                    .padding(.leading, 52)
                    .accessibilityHidden(true)

                Spacer(minLength: 8)

                Button {
                    onRespond(activeSurvey)
                } label: {
                    Text("Responder")
                        .font(CampusTheme.font(size: 12.5, weight: .bold))
                        .foregroundStyle(onPrimary)
                        .padding(.horizontal, 14)
                        .frame(minHeight: 36)
                        .background(Capsule(style: .continuous).fill(primaryAccent))
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Responder pesquisa \(activeSurvey.title)")
            }
        }
        .padding(.leading, 14)
        .padding(.trailing, 10)
        .padding(.top, 12)
        .padding(.bottom, 10)
        .frame(maxWidth: 560)
        .background(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .fill(surfaceBg)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .strokeBorder(
                    highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : primaryAccent.opacity(0.4),
                    lineWidth: highContrast ? 2 : 1
                )
        )
        .shadow(
            color: Color.black.opacity(colorScheme == .dark ? 0.42 : 0.16),
            radius: 14,
            x: 0,
            y: 6
        )
        .contentShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        .onTapGesture {
            onRespond(activeSurvey)
        }
        .accessibilityElement(children: .contain)
    }
}
