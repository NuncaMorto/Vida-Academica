import SwiftUI

/// Folha interativa de participação e resultados das Pesquisas da Comunidade.
/// Espelha a paridade completa do Android (`SurveyParticipationSheet.kt`).
public struct SurveyParticipationSheetView: View {
    public let survey: CommunitySurvey
    public let studentProfile: StudentProfile
    public let accentColor: CampusAccentColor
    public let highContrast: Bool
    public let minTouch: CGFloat
    public let onDismiss: () -> Void
    public let onRequestCompleteRa: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    @State private var drafts: [String: SurveyAnswerDraft] = [:]
    @State private var includeCampusCourse: Bool = true
    @State private var isSubmitting: Bool = false
    @State private var errorMessage: String? = nil
    @State private var statusNotice: String? = nil
    @State private var localHasVoted: Bool
    @State private var activeResults: SurveyResultsSummary?

    public init(
        survey: CommunitySurvey,
        studentProfile: StudentProfile,
        accentColor: CampusAccentColor,
        highContrast: Bool,
        minTouch: CGFloat,
        onDismiss: @escaping () -> Void,
        onRequestCompleteRa: @escaping () -> Void
    ) {
        self.survey = survey
        self.studentProfile = studentProfile
        self.accentColor = accentColor
        self.highContrast = highContrast
        self.minTouch = minTouch
        self.onDismiss = onDismiss
        self.onRequestCompleteRa = onRequestCompleteRa
        self._localHasVoted = State(initialValue: survey.hasVoted)
        self._activeResults = State(initialValue: survey.results)
    }

    private var primaryAccent: Color {
        accentColor.primary(for: colorScheme)
    }

    private var onPrimaryAccent: Color {
        accentColor.onPrimary(for: colorScheme)
    }

    private var hasValidRa: Bool {
        SurveyRaIdentity.isValidRa(studentProfile.registrationNumber)
    }

    private var showResultsMode: Bool {
        localHasVoted || survey.isClosed
    }

    private var allRequiredAnswered: Bool {
        survey.questions.allSatisfy { q in
            guard q.required else { return true }
            guard let draft = drafts[q.id] else { return false }
            switch draft {
            case .singleChoice(let optionId):
                return !optionId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            case .multipleChoice(let optionIds):
                return !optionIds.isEmpty
            case .rating:
                return true
            case .openText(let text):
                return !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            }
        }
    }

    public var body: some View {
        let successTint = CampusSemanticColors.success(for: colorScheme)
        let destructiveTint = CampusSemanticColors.destructive(for: colorScheme)

        NavigationStack {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(showResultsMode ? "Resultados da Pesquisa" : "Pesquisa da Comunidade")
                            .font(CampusTheme.font(size: 12, weight: .semibold))
                            .foregroundStyle(
                                CampusTheme.accessibleTextColor(
                                    primaryAccent,
                                    scheme: colorScheme,
                                    accent: accentColor
                                )
                            )

                        Text(survey.title)
                            .font(CampusTheme.font(size: 21, weight: .bold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .accessibilityAddTraits(.isHeader)

                        if !survey.description.isEmpty {
                            Text(survey.description)
                                .font(CampusTheme.font(size: 14))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                .fixedSize(horizontal: false, vertical: true)
                                .padding(.top, 2)
                        }
                    }

                    if let statusNotice {
                        HStack(alignment: .top, spacing: 10) {
                            Image(systemName: "checkmark.circle.fill")
                                .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                                .foregroundStyle(successTint)
                            Text(statusNotice)
                                .font(CampusTheme.font(size: 13, weight: .medium))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .fill(successTint.opacity(0.14))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .strokeBorder(successTint.opacity(0.35), lineWidth: 1)
                        )
                    }

                    if let errorMessage {
                        Text(errorMessage)
                            .font(CampusTheme.font(size: 13, weight: .medium))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                            .fixedSize(horizontal: false, vertical: true)
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .fill(destructiveTint.opacity(0.12))
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .strokeBorder(destructiveTint.opacity(0.35), lineWidth: 1)
                            )
                    }

                    if showResultsMode {
                        resultsSection(successTint: successTint)
                    } else if !hasValidRa {
                        missingRaGuardCard
                    } else {
                        interactiveFormSection
                    }
                }
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.md)
                .padding(.bottom, 32)
            }
            .background(
                CampusTheme.appBackground(for: colorScheme, highContrast: highContrast, accent: accentColor)
                    .ignoresSafeArea()
            )
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        if !isSubmitting {
                            onDismiss()
                        }
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(CampusTheme.iconFont(size: 22, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    }
                    .disabled(isSubmitting)
                    .accessibilityLabel("Fechar pesquisa")
                }
            }
        }
        .interactiveDismissDisabled(isSubmitting)
    }

    // MARK: - Results Section

    @ViewBuilder
    private func resultsSection(successTint: Color) -> some View {
        if let results = activeResults {
            SurveyResultsContentView(
                results: results,
                accentColor: accentColor,
                highContrast: highContrast
            )
        } else {
            VStack(spacing: 10) {
                Image(systemName: "checkmark.circle.fill")
                    .font(CampusTheme.iconFont(size: 32, weight: .semibold))
                    .foregroundStyle(successTint)

                Text(localHasVoted ? "Sua resposta já foi registrada!" : "Pesquisa encerrada")
                    .font(CampusTheme.font(size: 16, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    .multilineTextAlignment(.center)

                Text("Obrigado por participar. Os resultados consolidados desta pesquisa serão divulgados pela equipe do app.")
                    .font(CampusTheme.font(size: 13))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .multilineTextAlignment(.center)
            }
            .padding(CampusSpacing.lg)
            .frame(maxWidth: .infinity)
            .liquidGlassCard(cornerRadius: 18, tint: nil, highContrast: highContrast)
        }

        Button {
            onDismiss()
        } label: {
            Text("Concluir")
                .font(CampusTheme.font(size: 15, weight: .bold))
                .foregroundStyle(onPrimaryAccent)
                .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .fill(primaryAccent)
                )
        }
        .buttonStyle(.plain)
        .minimumTouchTarget(minTouch)
    }

    // MARK: - Missing RA Guard

    private var missingRaGuardCard: some View {
        VStack(spacing: 12) {
            Image(systemName: "person.text.rectangle")
                .font(CampusTheme.iconFont(size: 32, weight: .semibold))
                .foregroundStyle(
                    CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)
                )

            Text("Informe seu RA UFOP para participar")
                .font(CampusTheme.font(size: 16, weight: .bold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                .multilineTextAlignment(.center)

            Text("Para garantir que cada estudante vote apenas uma vez, precisamos de um RA válido (ex.: 26.1.4018) no seu Perfil. O número nunca sai do celular — ele é convertido localmente em um código anônimo.")
                .font(CampusTheme.font(size: 13))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                .multilineTextAlignment(.center)

            Button {
                onDismiss()
                onRequestCompleteRa()
            } label: {
                Text("Completar RA no Perfil")
                    .font(CampusTheme.font(size: 14, weight: .bold))
                    .foregroundStyle(onPrimaryAccent)
                    .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .fill(primaryAccent)
                    )
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
        }
        .padding(CampusSpacing.lg)
        .frame(maxWidth: .infinity)
        .liquidGlassCard(cornerRadius: 18, tint: primaryAccent, highContrast: highContrast)
    }

    // MARK: - Interactive Form

    private var interactiveFormSection: some View {
        VStack(alignment: .leading, spacing: CampusSpacing.lg) {
            ForEach(Array(survey.questions.enumerated()), id: \.element.id) { idx, question in
                questionBlock(index: idx + 1, question: question)

                if idx < survey.questions.count - 1 {
                    Divider()
                        .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast))
                }
            }

            // Aviso de privacidade + opt-out de metadados agregados
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: "lock.shield.fill")
                        .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                        .foregroundStyle(
                            CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)
                        )
                    Text("Voto anônimo protegido por RA único")
                        .font(CampusTheme.font(size: 13, weight: .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                }

                Text("Seu RA é convertido em um código irreversível no próprio aparelho apenas para garantir 1 voto por estudante. Seu nome e sua matrícula nunca são enviados.")
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    .fixedSize(horizontal: false, vertical: true)

                Toggle(isOn: $includeCampusCourse) {
                    Text("Incluir campus e curso nas estatísticas agregadas")
                        .font(CampusTheme.font(size: 13))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                }
                .tint(primaryAccent)
                .frame(minHeight: minTouch)
            }
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .liquidGlassCard(cornerRadius: 16, tint: nil, highContrast: highContrast)

            Button {
                submitCurrentDrafts()
            } label: {
                HStack(spacing: 10) {
                    if isSubmitting {
                        ProgressView()
                            .tint(onPrimaryAccent)
                        Text("Enviando resposta...")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                    } else {
                        Text("Enviar resposta anônima")
                            .font(CampusTheme.font(size: 15, weight: .bold))
                    }
                }
                .foregroundStyle(onPrimaryAccent)
                .frame(maxWidth: .infinity, minHeight: max(50, minTouch))
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .fill(isSubmitting ? primaryAccent.opacity(0.7) : primaryAccent)
                )
            }
            .buttonStyle(.plain)
            .disabled(isSubmitting)
            .minimumTouchTarget(minTouch)
        }
    }

    @ViewBuilder
    private func questionBlock(index: Int, question: SurveyQuestion) -> some View {
        let promptLabel = question.required ? "\(index). \(question.prompt) *" : "\(index). \(question.prompt)"

        VStack(alignment: .leading, spacing: 10) {
            Text(promptLabel)
                .font(CampusTheme.font(size: 15, weight: .semibold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                .fixedSize(horizontal: false, vertical: true)

            switch question.kind {
            case .singleChoice:
                let selectedId: String? = {
                    if case .singleChoice(let id) = drafts[question.id] { return id }
                    return nil
                }()
                VStack(spacing: 8) {
                    ForEach(question.options) { option in
                        let isSelected = selectedId == option.id
                        Button {
                            drafts[question.id] = .singleChoice(option.id)
                            errorMessage = nil
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: isSelected ? "largecircle.fill.circle" : "circle")
                                    .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                                    .foregroundStyle(
                                        isSelected
                                            ? primaryAccent
                                            : CampusTheme.mutedText(for: colorScheme, highContrast: highContrast)
                                    )
                                Text(option.label)
                                    .font(CampusTheme.font(size: 14, weight: isSelected ? .semibold : .regular))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                    .multilineTextAlignment(.leading)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 10)
                            .frame(minHeight: minTouch)
                            .background(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .fill(
                                        isSelected
                                            ? accentColor.softTint(for: colorScheme)
                                            : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast)
                                    )
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .strokeBorder(
                                        isSelected ? primaryAccent : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                                        lineWidth: isSelected ? 1.5 : 1
                                    )
                            )
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                    }
                }

            case .multipleChoice:
                let selectedIds: Set<String> = {
                    if case .multipleChoice(let ids) = drafts[question.id] { return ids }
                    return []
                }()
                Text("Você pode marcar mais de uma opção")
                    .font(CampusTheme.font(size: 11.5))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                VStack(spacing: 8) {
                    ForEach(question.options) { option in
                        let isChecked = selectedIds.contains(option.id)
                        Button {
                            var next = selectedIds
                            if isChecked {
                                next.remove(option.id)
                            } else {
                                next.insert(option.id)
                            }
                            drafts[question.id] = .multipleChoice(next)
                            errorMessage = nil
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: isChecked ? "checkmark.square.fill" : "square")
                                    .font(CampusTheme.iconFont(size: 18, weight: .semibold))
                                    .foregroundStyle(
                                        isChecked
                                            ? primaryAccent
                                            : CampusTheme.mutedText(for: colorScheme, highContrast: highContrast)
                                    )
                                Text(option.label)
                                    .font(CampusTheme.font(size: 14, weight: isChecked ? .semibold : .regular))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                    .multilineTextAlignment(.leading)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 10)
                            .frame(minHeight: minTouch)
                            .background(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .fill(
                                        isChecked
                                            ? accentColor.softTint(for: colorScheme)
                                            : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast)
                                    )
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .strokeBorder(
                                        isChecked ? primaryAccent : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                                        lineWidth: isChecked ? 1.5 : 1
                                    )
                            )
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(isChecked ? [.isSelected] : [])
                    }
                }

            case .rating:
                let cfg = question.rating ?? SurveyRatingConfig()
                let minScore = min(cfg.min, cfg.max)
                let maxScore = max(cfg.min, cfg.max)
                let selectedScore: Int? = {
                    if case .rating(let val) = drafts[question.id] { return val }
                    return nil
                }()

                HStack(spacing: 8) {
                    ForEach(minScore...maxScore, id: \.self) { score in
                        let isSelected = selectedScore == score
                        Button {
                            drafts[question.id] = .rating(score)
                            errorMessage = nil
                        } label: {
                            Text("\(score)")
                                .font(CampusTheme.tabularFont(size: 15, weight: .bold))
                                .foregroundStyle(
                                    isSelected
                                        ? onPrimaryAccent
                                        : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast)
                                )
                                .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                                .background(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .fill(
                                            isSelected
                                                ? primaryAccent
                                                : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast)
                                        )
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .strokeBorder(
                                            isSelected ? primaryAccent : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                                            lineWidth: isSelected ? 1.5 : 1
                                        )
                                )
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("Nota \(score) de \(maxScore)")
                        .accessibilityAddTraits(isSelected ? [.isSelected] : [])
                    }
                }

                if (cfg.minLabel?.isEmpty == false) || (cfg.maxLabel?.isEmpty == false) {
                    HStack {
                        Text(cfg.minLabel ?? "")
                            .font(CampusTheme.font(size: 11.5))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        Spacer()
                        Text(cfg.maxLabel ?? "")
                            .font(CampusTheme.font(size: 11.5))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    }
                }

            case .openText:
                let currentText: String = {
                    if case .openText(let text) = drafts[question.id] { return text }
                    return ""
                }()
                let binding = Binding<String>(
                    get: { currentText },
                    set: { next in
                        let limited = next.count <= question.maxLength
                            ? next
                            : String(next.prefix(question.maxLength))
                        drafts[question.id] = .openText(limited)
                        errorMessage = nil
                    }
                )

                VStack(alignment: .trailing, spacing: 4) {
                    ZStack(alignment: .topLeading) {
                        TextEditor(text: binding)
                            .font(CampusTheme.font(size: 14))
                            .scrollContentBackground(.hidden)
                            .frame(minHeight: 96, maxHeight: 160)
                            .padding(8)

                        if currentText.isEmpty {
                            Text("Escreva sua resposta aqui...")
                                .font(CampusTheme.font(size: 14))
                                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                                .padding(.horizontal, 13)
                                .padding(.vertical, 16)
                                .allowsHitTesting(false)
                        }
                    }
                    .background(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast), lineWidth: 1)
                    )

                    Text("\(currentText.count)/\(question.maxLength)")
                        .font(CampusTheme.tabularFont(size: 11))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }
            }
        }
    }

    private func submitCurrentDrafts() {
        guard allRequiredAnswered else {
            errorMessage = "Responda todas as perguntas obrigatórias (*) antes de enviar."
            return
        }
        isSubmitting = true
        errorMessage = nil

        let currentDrafts = drafts
        let includeMeta = includeCampusCourse
        Task {
            let outcome = await CommunitySurveyController.shared.submitVote(
                profile: studentProfile,
                surveyId: survey.id,
                answers: currentDrafts,
                includeCampusAndCourseMetadata: includeMeta
            )
            isSubmitting = false
            switch outcome {
            case .recorded(_, let results):
                localHasVoted = true
                activeResults = results
                statusNotice = "Voto registrado com sucesso! Obrigado por contribuir."
            case .alreadyVoted(_, let results, let message):
                localHasVoted = true
                activeResults = results
                statusNotice = message
            case .surveyClosed(let message):
                errorMessage = message
            case .validationFailed(let message):
                errorMessage = message
            case .networkError(let message):
                errorMessage = message
            }
        }
    }
}

// MARK: - Results Breakdown View

internal struct SurveyResultsContentView: View {
    let results: SurveyResultsSummary
    let accentColor: CampusAccentColor
    let highContrast: Bool

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let primaryAccent = accentColor.primary(for: colorScheme)

        VStack(alignment: .leading, spacing: CampusSpacing.md) {
            HStack(spacing: 8) {
                Image(systemName: "chart.bar.fill")
                    .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                    .foregroundStyle(
                        CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)
                    )
                Text(
                    results.totalVotes == 1
                        ? "1 estudante participou"
                        : "\(results.totalVotes) estudantes participaram"
                )
                .font(CampusTheme.font(size: 14, weight: .semibold))
                .foregroundStyle(
                    CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)
                )
            }

            ForEach(results.questions) { question in
                questionResultCard(question, primaryAccent: primaryAccent)
            }
        }
    }

    private func questionResultCard(_ question: QuestionResultSummary, primaryAccent: Color) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(question.prompt)
                .font(CampusTheme.font(size: 14, weight: .semibold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))

            switch question.kind {
            case .singleChoice, .multipleChoice:
                ForEach(question.options) { opt in
                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Text(opt.label)
                                .font(CampusTheme.font(size: 12.5))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                .frame(maxWidth: .infinity, alignment: .leading)
                            Text(String(format: "%.1f%% (%d)", opt.percentage, opt.count))
                                .font(CampusTheme.tabularFont(size: 11.5, weight: .semibold))
                                .foregroundStyle(
                                    CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)
                                )
                        }
                        GeometryReader { geo in
                            let ratio = CGFloat(min(max(opt.percentage / 100.0, 0.0), 1.0))
                            ZStack(alignment: .leading) {
                                Capsule(style: .continuous)
                                    .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                                Capsule(style: .continuous)
                                    .fill(primaryAccent)
                                    .frame(width: max(ratio > 0 ? 4 : 0, geo.size.width * ratio))
                            }
                        }
                        .frame(height: 7)
                    }
                }

            case .rating:
                let avgText = question.average.map { String(format: "%.2f", $0) } ?? "—"
                HStack(spacing: 8) {
                    Text("Média: \(avgText)")
                        .font(CampusTheme.tabularFont(size: 15, weight: .bold))
                        .foregroundStyle(
                            CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: accentColor)
                        )
                    Text("(\(question.count) avaliação(ões))")
                        .font(CampusTheme.font(size: 12))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                }

                if !question.distribution.isEmpty {
                    let maxCount = max(question.distribution.values.max() ?? 1, 1)
                    let sortedKeys = question.distribution.keys.sorted()
                    VStack(spacing: 6) {
                        ForEach(sortedKeys, id: \.self) { score in
                            let cnt = question.distribution[score] ?? 0
                            HStack(spacing: 8) {
                                Text("Nota \(score)")
                                    .font(CampusTheme.tabularFont(size: 11.5, weight: .semibold))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                    .frame(width: 48, alignment: .leading)
                                GeometryReader { geo in
                                    let ratio = CGFloat(cnt) / CGFloat(maxCount)
                                    ZStack(alignment: .leading) {
                                        Capsule(style: .continuous)
                                            .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast))
                                        Capsule(style: .continuous)
                                            .fill(primaryAccent)
                                            .frame(width: max(cnt > 0 ? 4 : 0, geo.size.width * ratio))
                                    }
                                }
                                .frame(height: 6)
                                Text("\(cnt)")
                                    .font(CampusTheme.tabularFont(size: 11.5, weight: .semibold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                    .frame(width: 28, alignment: .trailing)
                            }
                        }
                    }
                }

            case .openText:
                Text("\(question.count) resposta(s) textual(is) registrada(s) anonimamente.")
                    .font(CampusTheme.font(size: 12.5))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .liquidGlassCard(cornerRadius: 16, tint: nil, highContrast: highContrast)
    }
}
