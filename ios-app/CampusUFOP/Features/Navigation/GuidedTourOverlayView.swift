import SwiftUI

private struct GuidedTourStepItem {
    let tab: CampusTab
    let studiesSegment: StudiesSegment?
    let icon: String
    let title: String
    let description: String
}

private let guidedTourSteps: [GuidedTourStepItem] = [
    GuidedTourStepItem(
        tab: .today,
        studiesSegment: nil,
        icon: "calendar",
        title: "Hoje · Sua Agenda do Dia",
        description: "Acompanhe suas aulas de hoje, horários, salas, clima do campus, radar de prazos urgentes e faça check-in rápido de presença, falta ou aula cancelada."
    ),
    GuidedTourStepItem(
        tab: .studies,
        studiesSegment: .subjects,
        icon: "books.vertical.fill",
        title: "Estudos · Matérias & Faltas",
        description: "Gerencie suas disciplinas matriculadas no semestre, acompanhe o limite de 25% de faltas, registre notas e consulte os planos de ensino."
    ),
    GuidedTourStepItem(
        tab: .studies,
        studiesSegment: .activities,
        icon: "checklist",
        title: "Estudos · Atividades e Prazos",
        description: "Centralize provas, trabalhos e entregas com datas de vencimento, filtros rápidos e lembretes automáticos antes dos prazos."
    ),
    GuidedTourStepItem(
        tab: .studies,
        studiesSegment: .timetable,
        icon: "tablecells.fill",
        title: "Estudos · Grade Semanal & QR Code",
        description: "Visualize sua grade semanal completa, compare horários com colegas e compartilhe sua turma por QR Code ou arquivo .ufopgrade."
    ),
    GuidedTourStepItem(
        tab: .campus,
        studiesSegment: nil,
        icon: "map.fill",
        title: "Campus · Mapa 2D, Salas & Ônibus",
        description: "Explore o mapa vetorial 2D offline da UFOP, consulte salas livres em tempo real, filtre pontos de interesse e confira os horários de ônibus."
    ),
    GuidedTourStepItem(
        tab: .course,
        studiesSegment: nil,
        icon: "graduationcap.fill",
        title: "Curso · Progresso & Documentos PDF",
        description: "Acompanhe seu CRE e integralização de horas e importe o Histórico Escolar e o Atestado de Matrícula em PDF na seção Importar Documentos."
    ),
    GuidedTourStepItem(
        tab: .course,
        studiesSegment: nil,
        icon: "square.grid.3x3.fill",
        title: "Curso · Grade Dinâmica & Matriz",
        description: "Visualize toda a cadeia de pré-requisitos na Grade Dinâmica interativa e consulte as 54 matrizes curriculares oficiais da UFOP."
    ),
    GuidedTourStepItem(
        tab: .course,
        studiesSegment: nil,
        icon: "calendar.badge.plus",
        title: "Curso · Planejador de Semestre",
        description: "Monte cenários com as ofertas reais de disciplinas, resolva choques de horário, gere combinações sem conflito e aplique tudo nas suas matérias."
    ),
    GuidedTourStepItem(
        tab: .course,
        studiesSegment: nil,
        icon: "calendar.badge.clock",
        title: "Curso · Calendário Acadêmico",
        description: "Consulte datas oficiais do semestre letivo, recessos, feriados, períodos de matrícula e prazos acadêmicos sempre offline."
    ),
    GuidedTourStepItem(
        tab: .profile,
        studiesSegment: nil,
        icon: "person.crop.circle.fill",
        title: "Perfil · Configurações, Backup & Feedback",
        description: "Personalize tema e cores, configure campus padrão, notificações, acessibilidade, bloqueio, backup criptografado (.ufopbackup) e envie sugestões em Feedback."
    )
]

public struct GuidedTourOverlayView: View {
    @Binding public var selectedTab: CampusTab
    public let onSelectStudiesSegment: ((StudiesSegment) -> Void)?
    public let onFinish: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme
    @State private var stepIndex: Int = 0

    public init(
        selectedTab: Binding<CampusTab>,
        onSelectStudiesSegment: ((StudiesSegment) -> Void)? = nil,
        onFinish: @escaping () -> Void
    ) {
        self._selectedTab = selectedTab
        self.onSelectStudiesSegment = onSelectStudiesSegment
        self.onFinish = onFinish
    }

    public var body: some View {
        let current = guidedTourSteps[stepIndex]
        let accent = appearance.accentColor.primary(for: colorScheme)
        let hc = appearance.accessibility.highContrastMode
        let isLast = stepIndex == guidedTourSteps.count - 1

        ZStack {
            Color.black.opacity(0.45)
                .ignoresSafeArea()

            VStack {
                Spacer()

                VStack(alignment: .leading, spacing: 16) {
                    HStack {
                        HStack(spacing: 8) {
                            Image(systemName: current.icon)
                                .font(CampusTheme.iconFont(size: 16, weight: .bold))
                                .foregroundStyle(appearance.accentColor.onPrimary(for: colorScheme))
                                .frame(width: 34, height: 34)
                                .background(Circle().fill(accent))
                                .accessibilityHidden(true)

                            Text("TOUR GUIADO · \(stepIndex + 1)/\(guidedTourSteps.count)")
                                .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                                .tracking(1.1)
                                .foregroundStyle(accent)
                        }

                        Spacer()

                        Button {
                            onFinish()
                        } label: {
                            Text("Pular")
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(appearance.accessibility.minTouchHeight)
                        .accessibilityLabel("Pular tour guiado")
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text(current.title)
                            .font(CampusTheme.font(size: 20, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            .accessibilityAddTraits(.isHeader)

                        Text(current.description)
                            .font(CampusTheme.font(size: 14, weight: .regular))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .id(stepIndex)
                    .transition(appearance.accessibility.reduceMotion ? .opacity : .asymmetric(insertion: .move(edge: .trailing).combined(with: .opacity), removal: .opacity))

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
                                            : CampusTheme.secondarySurface(for: colorScheme, highContrast: hc)
                                )
                                .frame(
                                    minWidth: isActive ? 22 : 6,
                                    maxWidth: isActive ? 28 : .infinity,
                                    minHeight: 5,
                                    maxHeight: 5
                                )
                        }
                    }
                    .accessibilityHidden(true)

                    HStack(spacing: 10) {
                        if stepIndex > 0 {
                            Button {
                                changeStep(to: stepIndex - 1)
                            } label: {
                                Text("Anterior")
                                    .font(CampusTheme.font(size: 14, weight: .semibold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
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
                            Text(isLast ? "Concluir tour" : "Próximo")
                                .font(CampusTheme.font(size: 15, weight: .bold))
                        }
                        .accessibilityLabel(isLast ? "Concluir tour guiado" : "Avançar para a próxima etapa do tour")
                    }
                }
                .padding(20)
                .liquidGlassCard(cornerRadius: 26, tint: accent, interactive: false, highContrast: hc)
                .padding(.horizontal, 18)
                .padding(.bottom, 86)
            }
        }
        .onAppear {
            applyStepNavigation(for: stepIndex)
        }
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
        if appearance.accessibility.reduceMotion {
            stepIndex = clamped
            applyStepNavigation(for: clamped)
        } else {
            withAnimation(.spring(response: 0.34, dampingFraction: 0.84)) {
                stepIndex = clamped
                applyStepNavigation(for: clamped)
            }
        }
    }
}
