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

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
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

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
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
                                    withAnimation(CampusMotion.spatialSnappy(false)) {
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
            effectiveReduceMotion ? nil : CampusMotion.spatialGentle(false),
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
        let cardShape = RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
        let ctaShape = RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
        let highlight = accentColor.highlight(for: colorScheme)

        return VStack(spacing: CampusSpacing.sm) {
            HStack(alignment: .top, spacing: CampusSpacing.md) {
                Image(systemName: "checkmark.bubble")
                    .font(CampusTheme.iconFont(size: 20, weight: .regular))
                    .foregroundStyle(highlight)
                    .frame(width: 28, height: 28)
                    .padding(.top, 2)
                    .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 2) {
                    Text("Pesquisa da Comunidade · \(questionsLabel)\(extraLabel)")
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .foregroundStyle(highlight)
                        .lineLimit(1)

                    Text(activeSurvey.title)
                        .font(CampusTypography.titleSmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: accentColor))
                        .lineLimit(1)

                    Text("Toque para responder anonimamente com seu RA")
                        .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                Button {
                    onDismiss(activeSurvey)
                } label: {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 13, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: effectiveReduceMotion))
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Dispensar notificação de pesquisa")
            }

            HStack(alignment: .center) {
                Capsule(style: .continuous)
                    .fill(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast).opacity(0.38))
                    .frame(width: 32, height: 3.5)
                    .padding(.leading, 40)
                    .accessibilityHidden(true)

                Spacer(minLength: CampusSpacing.sm)

                Button {
                    onRespond(activeSurvey)
                } label: {
                    Text("Responder")
                        .font(CampusTypography.labelMedium(boldBoost: boldBoost))
                        .foregroundStyle(onPrimary)
                        .padding(.horizontal, CampusSpacing.lg)
                        .frame(minHeight: 38)
                        .background(ctaShape.fill(primaryAccent))
                        .contentShape(ctaShape)
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: effectiveReduceMotion))
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Responder pesquisa \(activeSurvey.title)")
            }
        }
        .padding(.horizontal, CampusSpacing.lg)
        .padding(.top, CampusSpacing.md + 2)
        .padding(.bottom, CampusSpacing.md)
        .frame(maxWidth: 560)
        .background(cardShape.fill(surfaceBg))
        .overlay(
            cardShape.strokeBorder(
                CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: accentColor),
                lineWidth: highContrast ? 2 : 1
            )
        )
        .shadow(
            color: Color.black.opacity(colorScheme == .dark ? 0.36 : 0.12),
            radius: 12,
            x: 0,
            y: 4
        )
        .contentShape(cardShape)
        .onTapGesture {
            onRespond(activeSurvey)
        }
        .accessibilityElement(children: .contain)
    }
}
