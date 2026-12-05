import SwiftUI

private struct GuidedTourStepItem {
    let tab: CampusTab
    let icon: String
    let title: String
    let description: String
}

private let guidedTourSteps: [GuidedTourStepItem] = [
    GuidedTourStepItem(
        tab: .today,
        icon: "calendar",
        title: "Hoje · Sua Agenda do Dia",
        description: "Acompanhe as aulas de hoje, horários, salas previstas ou marcação EAD, clima do campus, radar de prazos urgentes e faça check-in de presença, falta ou aula cancelada."
    ),
    GuidedTourStepItem(
        tab: .studies,
        icon: "books.vertical.fill",
        title: "Estudos · Matérias, Atividades & Grade",
        description: "Alterne entre Matérias, Atividades e Grade Semanal no mesmo lugar: controle faltas (25%), gerencie provas e trabalhos e compartilhe sua grade via QR Code ou .ufopgrade."
    ),
    GuidedTourStepItem(
        tab: .campus,
        icon: "map.fill",
        title: "Campus · Mapa 2D, Salas & Ônibus",
        description: "Explore os mapas offline dos campi, localize salas livres em tempo real, filtre pontos de interesse e consulte horários dos ônibus."
    ),
    GuidedTourStepItem(
        tab: .course,
        icon: "graduationcap.fill",
        title: "Curso · Jornada Acadêmica",
        description: "Acompanhe seu CRE e integralização importando o Histórico PDF, explore a Grade Dinâmica em tela cheia, consulte as 54 matrizes e veja o Calendário Acadêmico."
    ),
    GuidedTourStepItem(
        tab: .profile,
        icon: "person.crop.circle.fill",
        title: "Perfil · Aparência, Backup & Segurança",
        description: "Em Perfil você personaliza tema e cores, ativa Face ID / senha, ajusta acessibilidade, exporta backup criptografado (.ufopbackup) e pode rever este tour a qualquer hora!"
    )
]

public struct GuidedTourOverlayView: View {
    @Binding public var selectedTab: CampusTab
    public let onFinish: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(\.colorScheme) private var colorScheme
    @State private var stepIndex: Int = 0

    public init(selectedTab: Binding<CampusTab>, onFinish: @escaping () -> Void) {
        self._selectedTab = selectedTab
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
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text(current.title)
                            .font(CampusTheme.font(size: 20, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                        Text(current.description)
                            .font(CampusTheme.font(size: 14, weight: .regular))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .id(stepIndex)
                    .transition(appearance.accessibility.reduceMotion ? .opacity : .asymmetric(insertion: .move(edge: .trailing).combined(with: .opacity), removal: .opacity))

                    HStack(spacing: 6) {
                        ForEach(guidedTourSteps.indices, id: \.self) { idx in
                            Capsule(style: .continuous)
                                .fill(idx == stepIndex ? accent : CampusTheme.secondarySurface(for: colorScheme, highContrast: hc))
                                .frame(width: idx == stepIndex ? 24 : 8, height: 6)
                        }
                    }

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
                    }
                }
                .padding(20)
                .liquidGlassCard(cornerRadius: 26, tint: accent, interactive: false, highContrast: hc)
                .padding(.horizontal, 18)
                .padding(.bottom, 86)
            }
        }
        .onAppear {
            selectedTab = guidedTourSteps[stepIndex].tab
        }
    }

    private func changeStep(to next: Int) {
        let clamped = max(0, min(guidedTourSteps.count - 1, next))
        if appearance.accessibility.reduceMotion {
            stepIndex = clamped
            selectedTab = guidedTourSteps[clamped].tab
        } else {
            withAnimation(.spring(response: 0.34, dampingFraction: 0.84)) {
                stepIndex = clamped
                selectedTab = guidedTourSteps[clamped].tab
            }
        }
    }
}
