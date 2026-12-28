import SwiftUI

// MARK: - Guided Tour Spotlight Anchor Registry (#13 & #14)

public enum GuidedTourTargetId: Hashable, Sendable {
    case tab(CampusTab)
    case todayHeader
    case studiesHeader
    case courseHeader
    case profileHeader
}

public struct GuidedTourTargetBoundsKey: PreferenceKey {
    public static var defaultValue: [GuidedTourTargetId: Anchor<CGRect>] = [:]

    public static func reduce(
        value: inout [GuidedTourTargetId: Anchor<CGRect>],
        nextValue: () -> [GuidedTourTargetId: Anchor<CGRect>]
    ) {
        value.merge(nextValue(), uniquingKeysWith: { _, new in new })
    }
}

public extension View {
    func guidedTourTarget(_ id: GuidedTourTargetId) -> some View {
        anchorPreference(key: GuidedTourTargetBoundsKey.self, value: .bounds) { anchor in
            [id: anchor]
        }
    }
}

// MARK: - Animatable Spotlight Cutout & Ring Shapes (#13)

private struct AnimatableSpotlightCutoutShape: Shape {
    var rect: CGRect
    var cornerRadius: CGFloat

    var animatableData: AnimatablePair<
        AnimatablePair<CGFloat, CGFloat>,
        AnimatablePair<AnimatablePair<CGFloat, CGFloat>, CGFloat>
    > {
        get {
            AnimatablePair(
                AnimatablePair(rect.origin.x, rect.origin.y),
                AnimatablePair(
                    AnimatablePair(rect.size.width, rect.size.height),
                    cornerRadius
                )
            )
        }
        set {
            rect = CGRect(
                x: newValue.first.first,
                y: newValue.first.second,
                width: max(0, newValue.second.first.first),
                height: max(0, newValue.second.first.second)
            )
            cornerRadius = max(0, newValue.second.second)
        }
    }

    func path(in bounds: CGRect) -> Path {
        var path = Path()
        path.addRect(bounds)
        if rect.width > 1 && rect.height > 1 {
            let clampedRadius = min(cornerRadius, min(rect.width, rect.height) * 0.5)
            path.addPath(
                RoundedRectangle(cornerRadius: clampedRadius, style: .continuous)
                    .path(in: rect)
            )
        }
        return path
    }
}

private struct AnimatableSpotlightRingShape: Shape {
    var rect: CGRect
    var cornerRadius: CGFloat

    var animatableData: AnimatablePair<
        AnimatablePair<CGFloat, CGFloat>,
        AnimatablePair<AnimatablePair<CGFloat, CGFloat>, CGFloat>
    > {
        get {
            AnimatablePair(
                AnimatablePair(rect.origin.x, rect.origin.y),
                AnimatablePair(
                    AnimatablePair(rect.size.width, rect.size.height),
                    cornerRadius
                )
            )
        }
        set {
            rect = CGRect(
                x: newValue.first.first,
                y: newValue.first.second,
                width: max(0, newValue.second.first.first),
                height: max(0, newValue.second.first.second)
            )
            cornerRadius = max(0, newValue.second.second)
        }
    }

    func path(in bounds: CGRect) -> Path {
        guard rect.width > 1 && rect.height > 1 else { return Path() }
        let clampedRadius = min(cornerRadius, min(rect.width, rect.height) * 0.5)
        return RoundedRectangle(cornerRadius: clampedRadius, style: .continuous)
            .path(in: rect)
    }
}

// MARK: - Guided Tour Steps

private struct GuidedTourStepItem {
    let tab: CampusTab
    let studiesSegment: StudiesSegment?
    let targetId: GuidedTourTargetId
    let spotlightCornerRadius: CGFloat
    let icon: String
    let title: String
    let description: String
}

private let guidedTourSteps: [GuidedTourStepItem] = [
    GuidedTourStepItem(
        tab: .today,
        studiesSegment: nil,
        targetId: .todayHeader,
        spotlightCornerRadius: 22,
        icon: "calendar",
        title: "Hoje · Sua Agenda do Dia",
        description: "Acompanhe suas aulas de hoje, horários, salas, clima do campus, radar de prazos urgentes e faça check-in rápido de presença, falta ou aula cancelada."
    ),
    GuidedTourStepItem(
        tab: .studies,
        studiesSegment: .subjects,
        targetId: .studiesHeader,
        spotlightCornerRadius: 22,
        icon: "books.vertical.fill",
        title: "Estudos · Matérias & Faltas",
        description: "Gerencie suas disciplinas matriculadas no semestre, acompanhe o limite de 25% de faltas, registre notas e consulte os planos de ensino."
    ),
    GuidedTourStepItem(
        tab: .studies,
        studiesSegment: .activities,
        targetId: .studiesHeader,
        spotlightCornerRadius: 22,
        icon: "checklist",
        title: "Estudos · Atividades e Prazos",
        description: "Centralize provas, trabalhos e entregas com datas de vencimento, filtros rápidos e lembretes automáticos antes dos prazos."
    ),
    GuidedTourStepItem(
        tab: .studies,
        studiesSegment: .timetable,
        targetId: .studiesHeader,
        spotlightCornerRadius: 22,
        icon: "tablecells.fill",
        title: "Estudos · Grade Semanal & QR Code",
        description: "Visualize sua grade semanal completa, compare horários com colegas e compartilhe sua turma por QR Code ou arquivo .ufopgrade."
    ),
    GuidedTourStepItem(
        tab: .campus,
        studiesSegment: nil,
        targetId: .tab(.campus),
        spotlightCornerRadius: 26,
        icon: "map.fill",
        title: "Campus · Mapa 2D, Salas & Ônibus",
        description: "Explore o mapa vetorial 2D offline da UFOP, consulte salas livres em tempo real, filtre pontos de interesse e confira os horários de ônibus."
    ),
    GuidedTourStepItem(
        tab: .course,
        studiesSegment: nil,
        targetId: .courseHeader,
        spotlightCornerRadius: 22,
        icon: "graduationcap.fill",
        title: "Curso · Progresso & Documentos PDF",
        description: "Acompanhe seu CRE e integralização de horas e importe o Histórico Escolar e o Atestado de Matrícula em PDF na seção Importar Documentos."
    ),
    GuidedTourStepItem(
        tab: .course,
        studiesSegment: nil,
        targetId: .courseHeader,
        spotlightCornerRadius: 22,
        icon: "square.grid.3x3.fill",
        title: "Curso · Grade Dinâmica & Matriz",
        description: "Visualize toda a cadeia de pré-requisitos na Grade Dinâmica interativa e consulte as 54 matrizes curriculares oficiais da UFOP."
    ),
    GuidedTourStepItem(
        tab: .course,
        studiesSegment: nil,
        targetId: .tab(.course),
        spotlightCornerRadius: 26,
        icon: "calendar.badge.plus",
        title: "Curso · Planejador de Semestre",
        description: "Monte cenários com as ofertas reais de disciplinas, resolva choques de horário, gere combinações sem conflito e aplique tudo nas suas matérias."
    ),
    GuidedTourStepItem(
        tab: .course,
        studiesSegment: nil,
        targetId: .courseHeader,
        spotlightCornerRadius: 22,
        icon: "calendar.badge.clock",
        title: "Curso · Calendário Acadêmico",
        description: "Consulte datas oficiais do semestre letivo, recessos, feriados, períodos de matrícula e prazos acadêmicos sempre offline."
    ),
    GuidedTourStepItem(
        tab: .profile,
        studiesSegment: nil,
        targetId: .profileHeader,
        spotlightCornerRadius: 22,
        icon: "person.crop.circle.fill",
        title: "Perfil · Configurações, Backup & Feedback",
        description: "Personalize tema e cores, configure campus padrão, notificações, acessibilidade, bloqueio, backup criptografado (.ufopbackup) e envie sugestões em Feedback."
    )
]

// MARK: - Fluid Guided Tour Spotlight Overlay (#13 & #14)

public struct GuidedTourOverlayView: View {
    @Binding public var selectedTab: CampusTab
    public let targetAnchors: [GuidedTourTargetId: Anchor<CGRect>]
    public let onSelectStudiesSegment: ((StudiesSegment) -> Void)?
    public let onFinish: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion
    @State private var stepIndex: Int = 0

    public init(
        selectedTab: Binding<CampusTab>,
        targetAnchors: [GuidedTourTargetId: Anchor<CGRect>] = [:],
        onSelectStudiesSegment: ((StudiesSegment) -> Void)? = nil,
        onFinish: @escaping () -> Void
    ) {
        self._selectedTab = selectedTab
        self.targetAnchors = targetAnchors
        self.onSelectStudiesSegment = onSelectStudiesSegment
        self.onFinish = onFinish
    }

    private var effectiveReduceMotion: Bool {
        systemReduceMotion || appearance.accessibility.reduceMotion
    }

    private var spotlightSpring: Animation? {
        effectiveReduceMotion ? nil : .spring(response: 0.42, dampingFraction: 0.84)
    }

    public var body: some View {
        let current = guidedTourSteps[stepIndex]
        let accent = appearance.accentColor.primary(for: colorScheme)
        let hc = appearance.accessibility.highContrastMode
        let isLast = stepIndex == guidedTourSteps.count - 1
        let isBottomTabTarget: Bool = {
            if case .tab = current.targetId { return true }
            return false
        }()

        ZStack {
            GeometryReader { proxy in
                let spotlight = resolvedSpotlight(for: current, in: proxy)

                ZStack {
                    // #13: Máscara even-odd animada com morph fluido entre alvos (mesmo espaço de coordenadas do GeometryReader)
                    AnimatableSpotlightCutoutShape(
                        rect: spotlight.rect,
                        cornerRadius: spotlight.cornerRadius
                    )
                    .fill(Color.black.opacity(hc ? 0.68 : 0.54), style: FillStyle(eoFill: true))
                    .animation(spotlightSpring, value: spotlight.rect)
                    .animation(spotlightSpring, value: spotlight.cornerRadius)

                    if spotlight.rect.width > 1 && spotlight.rect.height > 1 {
                        if !hc {
                            AnimatableSpotlightRingShape(
                                rect: spotlight.rect,
                                cornerRadius: spotlight.cornerRadius
                            )
                            .stroke(accent.opacity(0.24), lineWidth: 6)
                            .allowsHitTesting(false)
                            .animation(spotlightSpring, value: spotlight.rect)
                            .animation(spotlightSpring, value: spotlight.cornerRadius)
                        }

                        AnimatableSpotlightRingShape(
                            rect: spotlight.rect,
                            cornerRadius: spotlight.cornerRadius
                        )
                        .stroke(
                            hc ? Color.white : accent,
                            lineWidth: hc ? 3 : 2.5
                        )
                        .allowsHitTesting(false)
                        .animation(spotlightSpring, value: spotlight.rect)
                        .animation(spotlightSpring, value: spotlight.cornerRadius)
                    }
                }
            }
            .ignoresSafeArea()

            VStack {
                Spacer()

                tourCardView(
                    current: current,
                    accent: accent,
                    hc: hc,
                    isLast: isLast
                )
                .padding(.horizontal, 18)
                .padding(.bottom, isBottomTabTarget ? 104 : 88)
            }
            .animation(spotlightSpring, value: isBottomTabTarget)
        }
        .onAppear {
            applyStepNavigation(for: stepIndex)
        }
    }

    private func tourCardView(
        current: GuidedTourStepItem,
        accent: Color,
        hc: Bool,
        isLast: Bool
    ) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack {
                HStack(spacing: 8) {
                    Image(systemName: current.icon)
                        .font(CampusTheme.iconFont(size: 16, weight: .bold))
                        .foregroundStyle(appearance.accentColor.onPrimary(for: colorScheme))
                        .frame(width: 34, height: 34)
                        .background(Circle().fill(accent))
                        .accessibilityHidden(true)

                    Text("ETAPA \(stepIndex + 1) DE \(guidedTourSteps.count)")
                        .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                        .tracking(1.1)
                        .foregroundStyle(
                            CampusTheme.accessibleTextColor(
                                accent,
                                scheme: colorScheme,
                                accent: appearance.accentColor
                            )
                        )
                }

                Spacer()

                Button {
                    onFinish()
                } label: {
                    Text("Pular")
                        .font(CampusTheme.font(size: 13, weight: .semibold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .padding(.horizontal, 8)
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(appearance.accessibility.minTouchHeight)
                .accessibilityLabel("Pular tour guiado")
            }

            VStack(alignment: .leading, spacing: 8) {
                Text(current.title)
                    .font(CampusTheme.font(size: 19, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    .accessibilityAddTraits(.isHeader)

                Text(current.description)
                    .font(CampusTheme.font(size: 14, weight: .regular))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .fixedSize(horizontal: false, vertical: true)
            }
            .id(stepIndex)
            .transition(
                effectiveReduceMotion
                    ? .opacity
                    : .asymmetric(
                        insertion: .move(edge: .trailing).combined(with: .opacity),
                        removal: .opacity
                    )
            )

            HStack(spacing: 4) {
                ForEach(guidedTourSteps.indices, id: \.self) { idx in
                    let isActive = idx == stepIndex
                    let isCompleted = idx < stepIndex
                    Capsule(style: .continuous)
                        .fill(
                            isActive
                                ? accent
                                : isCompleted
                                    ? accent.opacity(0.45)
                                    : CampusTheme.secondarySurface(for: colorScheme, highContrast: hc, accent: appearance.accentColor)
                        )
                        .frame(
                            minWidth: isActive ? 22 : 6,
                            maxWidth: isActive ? 28 : .infinity,
                            minHeight: 5,
                            maxHeight: 5
                        )
                }
            }
            .animation(spotlightSpring, value: stepIndex)
            .accessibilityHidden(true)

            HStack(spacing: 10) {
                if stepIndex > 0 {
                    Button {
                        changeStep(to: stepIndex - 1)
                    } label: {
                        HStack(spacing: 5) {
                            Image(systemName: "arrow.left")
                                .font(CampusTheme.iconFont(size: 12, weight: .bold))
                            Text("Anterior")
                                .font(CampusTheme.font(size: 14, weight: .semibold))
                        }
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                        .frame(maxWidth: .infinity, minHeight: appearance.accessibility.minTouchHeight)
                        .liquidGlassCapsule(selected: false, accent: accent, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Voltar para etapa anterior do tour")
                }

                LiquidGlassPrimaryButton(
                    tint: accent,
                    foreground: appearance.accentColor.onPrimary(for: colorScheme),
                    minHeight: appearance.accessibility.minTouchHeight
                ) {
                    if isLast {
                        onFinish()
                    } else {
                        changeStep(to: stepIndex + 1)
                    }
                } label: {
                    HStack(spacing: 6) {
                        Text(isLast ? "Concluir" : "Próximo")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                        Image(systemName: isLast ? "checkmark" : "arrow.right")
                            .font(CampusTheme.iconFont(size: 13, weight: .bold))
                    }
                }
                .accessibilityLabel(isLast ? "Concluir tour guiado e voltar para Hoje" : "Avançar para a próxima etapa do tour")
            }
        }
        .padding(20)
        .frame(maxWidth: 480)
        .liquidGlassCard(cornerRadius: 26, tint: accent, interactive: false, highContrast: hc)
    }

    // MARK: - Spotlight Geometry & Generous Padding (#14)

    private func resolvedSpotlight(
        for step: GuidedTourStepItem,
        in proxy: GeometryProxy
    ) -> (rect: CGRect, cornerRadius: CGFloat) {
        let size = proxy.size
        guard size.width > 40, size.height > 80 else {
            return (.zero, step.spotlightCornerRadius)
        }

        if let anchor = targetAnchors[step.targetId] {
            let raw = proxy[anchor]
            if raw.width > 12 && raw.height > 12 {
                let isTabTarget: Bool = {
                    if case .tab = step.targetId { return true }
                    return false
                }()
                let padX: CGFloat = isTabTarget ? 10 : 12
                let padY: CGFloat = isTabTarget ? 8 : 11
                return (
                    clampedSpotlightRect(rawRect: raw, in: size, paddingX: padX, paddingY: padY),
                    step.spotlightCornerRadius
                )
            }
        }

        if let tabAnchor = targetAnchors[.tab(step.tab)] {
            let raw = proxy[tabAnchor]
            if raw.width > 12 && raw.height > 12 {
                return (
                    clampedSpotlightRect(rawRect: raw, in: size, paddingX: 10, paddingY: 8),
                    26
                )
            }
        }

        // Fallback seguro no topo para manter morph contínuo mesmo durante troca de aba
        let topFallback = CGRect(
            x: 12,
            y: max(56, proxy.safeAreaInsets.top + 12),
            width: max(80, size.width - 24),
            height: 92
        )
        return (topFallback, 22)
    }

    private func clampedSpotlightRect(
        rawRect: CGRect,
        in containerSize: CGSize,
        paddingX: CGFloat,
        paddingY: CGFloat
    ) -> CGRect {
        let expanded = rawRect.insetBy(dx: -paddingX, dy: -paddingY)
        let safeEdge: CGFloat = 8
        let minX = max(safeEdge, expanded.minX)
        let minY = max(safeEdge, expanded.minY)
        let maxX = min(containerSize.width - safeEdge, expanded.maxX)
        let maxY = min(containerSize.height - safeEdge, expanded.maxY)
        return CGRect(
            x: minX,
            y: minY,
            width: max(48, maxX - minX),
            height: max(44, maxY - minY)
        )
    }

    private func applyStepNavigation(for index: Int) {
        let clamped = max(0, min(guidedTourSteps.count - 1, index))
        let step = guidedTourSteps[clamped]
        selectedTab = step.tab
        if let segment = step.studiesSegment {
            onSelectStudiesSegment?(segment)
        }
    }

    private func changeStep(to next: Int) {
        let clamped = max(0, min(guidedTourSteps.count - 1, next))
        if effectiveReduceMotion {
            stepIndex = clamped
            applyStepNavigation(for: clamped)
        } else {
            withAnimation(.spring(response: 0.42, dampingFraction: 0.84)) {
                stepIndex = clamped
                applyStepNavigation(for: clamped)
            }
        }
    }
}
