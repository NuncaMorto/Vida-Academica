import SwiftUI

/// Sub-seção de Pesquisas da Comunidade dentro de Perfil (paridade com Android `ProfileSurveysSubView.kt`).
internal struct ProfileSurveysSectionView: View {
    let studentProfile: StudentProfile
    let accentColor: CampusAccentColor
    let primaryAccent: Color
    let onPrimaryAccent: Color
    let highContrast: Bool
    let minTouch: CGFloat
    let onEditProfileForRa: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @State private var controller = CommunitySurveyController.shared
    @State private var selectedSurveyId: String? = nil

    private var hasValidRa: Bool {
        SurveyRaIdentity.isValidRa(studentProfile.registrationNumber)
    }

    private var activeUnanswered: [CommunitySurvey] {
        controller.surveys.filter { $0.isActive && !$0.hasVoted }
    }

    private var answeredOrClosed: [CommunitySurvey] {
        controller.surveys.filter { $0.hasVoted || $0.isClosed }
    }

    private var selectedSurveyBinding: Binding<CommunitySurvey?> {
        Binding(
            get: {
                guard let id = selectedSurveyId else { return nil }
                return controller.surveys.first { $0.id == id }
            },
            set: { next in
                if next == nil {
                    selectedSurveyId = nil
                }
            }
        )
    }

    var body: some View {
        let successTint = CampusSemanticColors.success(for: colorScheme)
        let destructiveTint = CampusSemanticColors.destructive(for: colorScheme)

        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            // Cartão de status do RA anônimo + botão atualizar
            VStack(alignment: .leading, spacing: 12) {
                HStack(alignment: .top, spacing: 10) {
                    Image(systemName: hasValidRa ? "checkmark.shield.fill" : "person.text.rectangle")
                        .font(CampusTheme.iconFont(size: 20, weight: .semibold))
                        .foregroundStyle(
                            hasValidRa
                                ? successTint
                                : CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)
                        )
                        .padding(.top, 2)

                    VStack(alignment: .leading, spacing: 3) {
                        Text(hasValidRa ? "RA pronto para votar anonimamente" : "Complete seu RA para participar")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

                        Text(
                            hasValidRa
                                ? "Seu RA é transformado em um código anônimo no aparelho para garantir 1 voto único por pesquisa."
                                : "Adicione sua matrícula UFOP (ex.: 26.1.4018) no Perfil para liberar o envio de votos."
                        )
                        .font(CampusTheme.font(size: 12.5))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .fixedSize(horizontal: false, vertical: true)
                    }
                }

                HStack(spacing: 8) {
                    if !hasValidRa {
                        Button {
                            onEditProfileForRa()
                        } label: {
                            Text("Informar RA")
                                .font(CampusTheme.font(size: 13.5, weight: .bold))
                                .foregroundStyle(onPrimaryAccent)
                                .frame(maxWidth: .infinity, minHeight: max(46, minTouch))
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .fill(primaryAccent)
                                )
                        }
                        .buttonStyle(.plain)
                        .minimumTouchTarget(minTouch)
                    }

                    Button {
                        Task {
                            await controller.refreshIfNeeded(profile: studentProfile, force: true)
                        }
                    } label: {
                        HStack(spacing: 6) {
                            if controller.isLoading {
                                ProgressView()
                                    .controlSize(.small)
                                Text("Atualizando...")
                                    .font(CampusTheme.font(size: 13.5, weight: .semibold))
                            } else {
                                Image(systemName: "arrow.clockwise")
                                    .font(CampusTheme.iconFont(size: 14, weight: .semibold))
                                Text("Atualizar pesquisas")
                                    .font(CampusTheme.font(size: 13.5, weight: .semibold))
                            }
                        }
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .frame(maxWidth: .infinity, minHeight: max(46, minTouch))
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast), lineWidth: highContrast ? 1.5 : 1)
                        )
                    }
                    .buttonStyle(.plain)
                    .disabled(controller.isLoading || !controller.isConfigured)
                    .minimumTouchTarget(minTouch)
                }
            }
            .padding(16)
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, highContrast: highContrast)

            if !controller.isConfigured {
                HStack(alignment: .top, spacing: 12) {
                    Image(systemName: "icloud.slash")
                        .font(CampusTheme.iconFont(size: 20, weight: .semibold))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Serviço de pesquisas indisponível nesta compilação")
                            .font(CampusTheme.font(size: 14, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        Text("Esta versão do aplicativo foi compilada sem o endereço do servidor de pesquisas da comunidade.")
                            .font(CampusTheme.font(size: 12.5))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    }
                }
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .liquidGlassCard(cornerRadius: 20, tint: nil, highContrast: highContrast)
            } else {
                if let err = controller.errorMessage {
                    Text(err)
                        .font(CampusTheme.font(size: 12.5, weight: .medium))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .fill(destructiveTint.opacity(0.14))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .strokeBorder(destructiveTint.opacity(0.35), lineWidth: 1)
                        )
                }

                if !activeUnanswered.isEmpty {
                    Text("Abertas para resposta (\(activeUnanswered.count))")
                        .font(CampusTheme.font(size: 14, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .accessibilityAddTraits(.isHeader)
                        .padding(.horizontal, 4)

                    ForEach(activeUnanswered) { survey in
                        surveyListItemCard(survey, successTint: successTint)
                    }
                }

                if !answeredOrClosed.isEmpty {
                    Text("Respondidas e encerradas (\(answeredOrClosed.count))")
                        .font(CampusTheme.font(size: 14, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .accessibilityAddTraits(.isHeader)
                        .padding(.horizontal, 4)

                    ForEach(answeredOrClosed) { survey in
                        surveyListItemCard(survey, successTint: successTint)
                    }
                }

                if !controller.isLoading && controller.surveys.isEmpty && controller.errorMessage == nil {
                    VStack(spacing: 8) {
                        Image(systemName: "checkmark.bubble")
                            .font(CampusTheme.iconFont(size: 28, weight: .medium))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                        Text("Nenhuma pesquisa ativa no momento")
                            .font(CampusTheme.font(size: 14.5, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        Text("Quando novas consultas da comunidade UFOP forem abertas, elas aparecerão aqui.")
                            .font(CampusTheme.font(size: 12.5))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .multilineTextAlignment(.center)
                    }
                    .padding(CampusSpacing.lg)
                    .frame(maxWidth: .infinity)
                    .liquidGlassCard(cornerRadius: 20, tint: nil, highContrast: highContrast)
                }
            }
        }
        .task(id: "\(studentProfile.registrationNumber)_\(studentProfile.campusName)") {
            await controller.refreshIfNeeded(profile: studentProfile, force: false)
        }
        .sheet(item: selectedSurveyBinding) { activeSurvey in
            SurveyParticipationSheetView(
                survey: activeSurvey,
                studentProfile: studentProfile,
                accentColor: accentColor,
                highContrast: highContrast,
                minTouch: minTouch,
                onDismiss: {
                    selectedSurveyId = nil
                },
                onRequestCompleteRa: {
                    selectedSurveyId = nil
                    onEditProfileForRa()
                }
            )
            .presentationDetents([.large])
            .presentationCornerRadius(CampusRadius.sheet)
        }
    }

    private func surveyListItemCard(_ survey: CommunitySurvey, successTint: Color) -> some View {
        let badgeText: String = {
            if survey.hasVoted { return "Respondida" }
            if survey.isClosed { return "Encerrada" }
            return "Aberta"
        }()
        let badgeColor: Color = {
            if survey.hasVoted { return successTint }
            if survey.isClosed { return CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast) }
            return primaryAccent
        }()

        return Button {
            selectedSurveyId = survey.id
        } label: {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    HStack(spacing: 5) {
                        Image(systemName: survey.hasVoted ? "checkmark.circle.fill" : "chart.bar.fill")
                            .font(CampusTheme.iconFont(size: 11, weight: .semibold))
                        Text(badgeText)
                            .font(CampusTheme.font(size: 11, weight: .semibold))
                    }
                    .foregroundStyle(badgeColor)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background(Capsule(style: .continuous).fill(badgeColor.opacity(0.12)))

                    Spacer()

                    Text("\(survey.totalVotes) voto(s)")
                        .font(CampusTheme.tabularFont(size: 11.5))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }

                Text(survey.title)
                    .font(CampusTheme.font(size: 15.5, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)

                if !survey.description.isEmpty {
                    Text(survey.description)
                        .font(CampusTheme.font(size: 12.5))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                }

                HStack {
                    Spacer()
                    let isReadOnly = survey.hasVoted || survey.isClosed
                    Text(isReadOnly ? "Ver resultados" : "Responder")
                        .font(CampusTheme.font(size: 13, weight: .bold))
                        .foregroundStyle(isReadOnly ? CampusTheme.primaryText(for: colorScheme, highContrast: highContrast) : onPrimaryAccent)
                        .padding(.horizontal, 16)
                        .frame(minHeight: 40)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(isReadOnly ? CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast) : primaryAccent)
                        )
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .liquidGlassCard(cornerRadius: CampusRadius.card, tint: nil, highContrast: highContrast)
        }
        .buttonStyle(.plain)
        .minimumTouchTarget(minTouch)
    }
}
