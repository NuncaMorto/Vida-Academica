import SwiftUI
import UniformTypeIdentifiers

// MARK: - Pilar 5: Perfil (Navegação Hierárquica: Overview -> Destino -> Sub-seção)

public enum ProfileDestination: String, CaseIterable, Identifiable, Hashable, Sendable {
    case settings = "Ajustes e Aparência"
    case surveys = "Pesquisas da Comunidade"
    case feedback = "Feedback e Suporte"
    case updates = "Atualizações"
    case faq = "FAQ e Sobre"

    public var id: String { rawValue }

    public var subtitle: String {
        switch self {
        case .settings: return "Tema, notificações, acessibilidade, segurança, campus e backup"
        case .surveys: return "Enquetes e consultas anônimas da comunidade UFOP com 1 voto por RA"
        case .feedback: return "Enviar sugestão, relatar problema ou abrir issue no GitHub"
        case .updates: return "Verificar novas versões no GitHub e histórico de melhorias"
        case .faq: return "Dúvidas frequentes, privacidade e projeto aberto"
        }
    }

    public var systemImage: String {
        switch self {
        case .settings: return "slider.horizontal.3"
        case .surveys: return "checkmark.bubble"
        case .feedback: return "bubble.left.and.exclamationmark.bubble.right"
        case .updates: return "arrow.down.app"
        case .faq: return "questionmark.circle"
        }
    }
}

public enum SettingsSubSection: String, CaseIterable, Identifiable, Hashable, Sendable {
    case personalization = "Personalização e Tema"
    case notifications = "Notificações"
    case accessibility = "Acessibilidade"
    case security = "Segurança e Privacidade"
    case campus = "Campus e Clima"
    case backupStorage = "Backup e Armazenamento"
    case tourAndMaintenance = "Tour Guiado e Manutenção"

    public var id: String { rawValue }

    public var subtitle: String {
        switch self {
        case .personalization: return "Modo claro/escuro, 9 cores e estilo da Agenda"
        case .notifications: return "Lembretes de aulas, prazos e faltas (100% offline)"
        case .accessibility: return "Tamanho de texto, alto contraste e movimento"
        case .security: return "Senha local, Face ID e criptografia AES-256-GCM"
        case .campus: return "Unidade padrão e previsão do tempo do campus"
        case .backupStorage: return "Exportar ou restaurar arquivo criptografado (.ufopbackup)"
        case .tourAndMaintenance: return "Refazer tour guiado ou restaurar grade padrão"
        }
    }

    public var systemImage: String {
        switch self {
        case .personalization: return "paintpalette.fill"
        case .notifications: return "bell.badge.fill"
        case .accessibility: return "accessibility"
        case .security: return "lock.shield.fill"
        case .campus: return "mappin.and.ellipse"
        case .backupStorage: return "externaldrive.badge.checkmark"
        case .tourAndMaintenance: return "map.fill"
        }
    }
}

public enum ProfileRoute: Hashable, Sendable {
    case destination(ProfileDestination)
    case settingsSection(SettingsSubSection)
}

public struct ProfileView: View {
    @Environment(CampusStore.self) private var store
    @Environment(CampusAppearanceController.self) private var appearance
    @Environment(AppLockManager.self) private var lockManager
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private var externalNavigationPath: Binding<[ProfileRoute]>?
    private var externalScrollAnchor: Binding<String?>?
    @State private var fallbackNavigationPath: [ProfileRoute] = []
    @State private var fallbackScrollAnchor: String? = nil
    @State private var selectedDestination: ProfileDestination? = nil
    @State private var selectedSettingsSection: SettingsSubSection? = nil

    // Edição de Perfil
    @State private var isEditProfilePresented: Bool = false
    @State private var surveyController = CommunitySurveyController.shared
    @State private var updateManager = AppUpdateManager.shared

    // Segurança & Backup (.ufopbackup)
    @State private var newPinPassword: String = ""
    @State private var disablePinPassword: String = ""
    @State private var lockFeedback: String?
    @State private var backupPassword: String = ""
    @State private var backupDocument: UfopTextDocument?
    @State private var showBackupExporter: Bool = false
    @State private var showBackupImporter: Bool = false
    @State private var backupFeedback: String?
    @State private var backupError: String?

    // Manutenção & Logout
    @State private var showResetSeedConfirmation: Bool = false
    @State private var showSignOutFirstAlert: Bool = false
    @State private var showSignOutSecondAlert: Bool = false
    @State private var expandedFaqIds: Set<String> = []

    public init(
        navigationPath: Binding<[ProfileRoute]>? = nil,
        scrollAnchor: Binding<String?>? = nil
    ) {
        self.externalNavigationPath = navigationPath
        self.externalScrollAnchor = scrollAnchor
    }

    private var activeProfileRoutes: Binding<[ProfileRoute]> {
        externalNavigationPath ?? $fallbackNavigationPath
    }

    private var activeScrollAnchor: Binding<String?> {
        externalScrollAnchor ?? $fallbackScrollAnchor
    }

    public static func routes(
        for destination: ProfileDestination?,
        settingsSection: SettingsSubSection?
    ) -> [ProfileRoute] {
        guard let destination else { return [] }
        if destination == .settings, let settingsSection {
            return [.destination(.settings), .settingsSection(settingsSection)]
        }
        return [.destination(destination)]
    }

    public static func resolveSelection(
        from routes: [ProfileRoute]
    ) -> (destination: ProfileDestination?, settingsSection: SettingsSubSection?) {
        guard let last = routes.last else { return (nil, nil) }
        switch last {
        case .destination(let dest):
            return (dest, nil)
        case .settingsSection(let section):
            return (.settings, section)
        }
    }

    private var hc: Bool { appearance.accessibility.highContrastMode }
    private var boldBoost: Bool { appearance.accessibility.boldTextBoost }
    private var reduceMotion: Bool { appearance.accessibility.reduceMotion }
    private var minTouch: CGFloat { appearance.accessibility.minTouchHeight }
    private var primaryAccent: Color { appearance.accentColor.primary(for: colorScheme) }
    private var onPrimaryAccent: Color { appearance.accentColor.onPrimary(for: colorScheme) }
    private var isRegular: Bool { horizontalSizeClass == .regular }

    public var body: some View {
        let summary = store.academicProfileSummary

        ZStack {
            LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

            if isRegular {
                twoPaneRegularLayout(summary: summary)
            } else {
                compactHierarchicalLayout(summary: summary)
            }
        }
        .sheet(isPresented: $isEditProfilePresented) {
            ProfileEditSheetView(
                store: store,
                appearance: appearance
            ) {
                isEditProfilePresented = false
            }
            .presentationCornerRadius(CampusRadius.sheet)
        }
        .fileExporter(
            isPresented: $showBackupExporter,
            document: backupDocument,
            contentType: .plainText,
            defaultFilename: "ufop-backup-\(CampusStore.todayIsoDateString()).ufopbackup"
        ) { result in
            switch result {
            case .success:
                backupFeedback = "Backup criptografado (.ufopbackup) salvo com sucesso."
                backupError = nil
            case .failure(let err):
                backupError = err.localizedDescription
            }
        }
        .fileImporter(
            isPresented: $showBackupImporter,
            allowedContentTypes: [.data, .plainText, .json],
            allowsMultipleSelection: false
        ) { result in
            handleBackupRestore(result)
        }
        .confirmationDialog(
            "Restaurar grade padrão 2026.2?",
            isPresented: $showResetSeedConfirmation,
            titleVisibility: .visible
        ) {
            Button("Restaurar disciplinas padrão", role: .destructive) {
                _ = store.resetSemesterToDefaultSeed(semester: store.selectedSemesterFilter)
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Substitui as disciplinas atuais do semestre pelo conjunto padrão de demonstração 2026.2.")
        }
        .alert("Deseja baixar backup antes de sair?", isPresented: $showSignOutFirstAlert) {
            Button("Fazer backup antes") {
                if isRegular {
                    applyProfileTransition {
                        selectedDestination = .settings
                        selectedSettingsSection = .backupStorage
                        backupFeedback = "Defina uma senha na seção Backup (.ufopbackup) e toque em Exportar antes de sair."
                    }
                } else {
                    selectedDestination = .settings
                    selectedSettingsSection = .backupStorage
                    backupFeedback = "Defina uma senha na seção Backup (.ufopbackup) e toque em Exportar antes de sair."
                    activeProfileRoutes.wrappedValue = [.destination(.settings), .settingsSection(.backupStorage)]
                }
            }
            Button("Sair sem backup", role: .destructive) {
                showSignOutSecondAlert = true
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Todos os dados salvos localmente neste aparelho serão removidos após a confirmação.")
        }
        .alert("Confirmar saída da conta?", isPresented: $showSignOutSecondAlert) {
            Button("Apagar dados locais e sair", role: .destructive) {
                store.signOutAndResetAllData(lockManager: lockManager, appearance: appearance)
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("O aplicativo voltará para a tela de boas-vindas e os arquivos locais criptografados serão apagados.")
        }
        .onAppear {
            if isRegular, !activeProfileRoutes.wrappedValue.isEmpty {
                let resolved = Self.resolveSelection(from: activeProfileRoutes.wrappedValue)
                selectedDestination = resolved.destination
                selectedSettingsSection = resolved.settingsSection
            }
        }
        .onChange(of: horizontalSizeClass) { _, nextSizeClass in
            if nextSizeClass == .regular {
                let resolved = Self.resolveSelection(from: activeProfileRoutes.wrappedValue)
                selectedDestination = resolved.destination
                selectedSettingsSection = resolved.settingsSection
            } else {
                let targetRoutes = Self.routes(
                    for: selectedDestination,
                    settingsSection: selectedSettingsSection
                )
                if activeProfileRoutes.wrappedValue != targetRoutes {
                    activeProfileRoutes.wrappedValue = targetRoutes
                }
            }
        }
        .onChange(of: activeProfileRoutes.wrappedValue) { _, updatedRoutes in
            if !isRegular {
                let resolved = Self.resolveSelection(from: updatedRoutes)
                selectedDestination = resolved.destination
                selectedSettingsSection = resolved.settingsSection
            }
        }
    }

    // MARK: - iPad Regular 2-Column Master / Detail

    private func twoPaneRegularLayout(summary: AcademicProfileSummary) -> some View {
        let activeDestination = selectedDestination ?? .settings

        return HStack(alignment: .top, spacing: CampusSpacing.xl) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    headerSection
                        .guidedTourTarget(.profileHeader)
                        .id("profile_header")

                    ProfileStudentIdentityCard(
                        profile: store.studentProfile,
                        summary: summary,
                        primaryAccent: primaryAccent,
                        onPrimaryAccent: onPrimaryAccent,
                        highContrast: hc,
                        minTouch: minTouch,
                        onEditProfile: {
                            isEditProfilePresented = true
                        }
                    )
                    .id("profile_identity_card")

                    destinationsGroupedList(selected: activeDestination)
                        .id("profile_destinations")

                    signOutRootFooterButton
                        .id("profile_sign_out")
                }
                .scrollTargetLayout()
                .padding(.leading, CampusSpacing.xl)
                .padding(.top, CampusSpacing.lg)
                .padding(.bottom, 40)
            }
            .scrollPosition(id: activeScrollAnchor)
            .frame(width: 340)

            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    if activeDestination == .settings, let subSection = selectedSettingsSection {
                        hierarchicalBackBar(
                            title: subSection.rawValue,
                            backLabel: "Voltar para Ajustes e Aparência"
                        ) {
                            selectedSettingsSection = nil
                        }
                        settingsSubSectionContent(subSection, summary: summary)
                    } else {
                        CampusPageHeader(
                            title: activeDestination.rawValue,
                            subtitle: activeDestination.subtitle
                        )
                        destinationContent(activeDestination, summary: summary)
                    }
                }
                .padding(.trailing, CampusSpacing.xl)
                .padding(.top, CampusSpacing.lg)
                .padding(.bottom, 32)
                .campusReadableWidth(860)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
    }

    // MARK: - iPhone Compact Hierarchical Layout (NavigationStack(path:) com [ProfileRoute])

    private func popCompactRoute() {
        if !activeProfileRoutes.wrappedValue.isEmpty {
            activeProfileRoutes.wrappedValue.removeLast()
        }
    }

    private func compactHierarchicalLayout(summary: AcademicProfileSummary) -> some View {
        NavigationStack(path: activeProfileRoutes) {
            ZStack {
                LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                        headerSection
                            .guidedTourTarget(.profileHeader)
                            .id("profile_header")

                        ProfileStudentIdentityCard(
                            profile: store.studentProfile,
                            summary: summary,
                            primaryAccent: primaryAccent,
                            onPrimaryAccent: onPrimaryAccent,
                            highContrast: hc,
                            minTouch: minTouch,
                            onEditProfile: {
                                isEditProfilePresented = true
                            }
                        )
                        .id("profile_identity_card")

                        destinationsGroupedList(selected: nil)
                            .id("profile_destinations")

                        signOutRootFooterButton
                            .id("profile_sign_out")
                    }
                    .scrollTargetLayout()
                    .padding(.horizontal, CampusSpacing.xl)
                    .padding(.top, CampusSpacing.lg)
                    .padding(.bottom, 108)
                }
                .scrollPosition(id: activeScrollAnchor)
            }
            .background(
                InteractivePopGestureEnabler()
                    .frame(width: 0, height: 0)
            )
            #if os(iOS)
            .navigationBarHidden(true)
            #endif
            .navigationDestination(for: ProfileRoute.self) { route in
                ZStack {
                    LiquidGlassBackdrop(accent: appearance.accentColor, highContrast: hc)

                    ScrollView(.vertical, showsIndicators: false) {
                        VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                            switch route {
                            case .destination(let destination):
                                hierarchicalBackBar(
                                    title: destination.rawValue,
                                    backLabel: "Voltar para Perfil"
                                ) {
                                    popCompactRoute()
                                }
                                destinationContent(destination, summary: summary)

                            case .settingsSection(let subSection):
                                hierarchicalBackBar(
                                    title: subSection.rawValue,
                                    backLabel: "Voltar para Ajustes e Aparência"
                                ) {
                                    popCompactRoute()
                                }
                                settingsSubSectionContent(subSection, summary: summary)
                            }
                        }
                        .padding(.horizontal, CampusSpacing.xl)
                        .padding(.top, CampusSpacing.lg)
                        .padding(.bottom, 32)
                    }
                }
                .background(
                    InteractivePopGestureEnabler()
                        .frame(width: 0, height: 0)
                )
                #if os(iOS)
                .navigationBarHidden(true)
                #endif
            }
        }
    }

    // MARK: - Root Components

    private var headerSection: some View {
        CampusPageHeader(
            title: "Perfil",
            subtitle: "Identidade Acadêmica · Semestre \(store.selectedSemesterFilter)"
        )
    }

    private func destinationsGroupedList(selected: ProfileDestination?) -> some View {
        CampusGroupedList(spacing: CampusSpacing.sm) {
            ForEach(Array(ProfileDestination.allCases.enumerated()), id: \.element.id) { index, destination in
                let isSelected = selected == destination
                if index > 0 {
                    Divider()
                        .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))
                }
                Button {
                    if isRegular {
                        applyProfileTransition {
                            if selectedDestination != destination {
                                selectedSettingsSection = nil
                            }
                            selectedDestination = destination
                        }
                    } else {
                        selectedDestination = destination
                        selectedSettingsSection = nil
                        activeProfileRoutes.wrappedValue = [.destination(destination)]
                    }
                } label: {
                    HStack(spacing: CampusSpacing.md) {
                        Image(systemName: destination.systemImage)
                            .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                            .foregroundStyle(
                                isSelected
                                    ? onPrimaryAccent
                                    : CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor)
                            )
                            .frame(width: 28, height: 28)
                            .background(
                                Circle()
                                    .fill(isSelected ? primaryAccent : appearance.accentColor.softTint(for: colorScheme))
                            )
                            .accessibilityHidden(true)

                        VStack(alignment: .leading, spacing: 2) {
                            Text(destination.rawValue)
                                .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            Text(resolvedSubtitle(for: destination))
                                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
                        }

                        Spacer(minLength: CampusSpacing.xs)

                        if let badgeText = resolvedBadgeText(for: destination) {
                            Text(badgeText)
                                .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                                .foregroundStyle(onPrimaryAccent)
                                .padding(.horizontal, 9)
                                .padding(.vertical, 4)
                                .background(Capsule(style: .continuous).fill(primaryAccent))
                        }

                        Image(systemName: "chevron.right")
                            .font(CampusTheme.iconFont(size: 12, weight: .bold))
                            .foregroundStyle(isSelected ? primaryAccent : CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                            .accessibilityHidden(true)
                    }
                    .padding(.vertical, CampusSpacing.xs)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .campusHoverLift()
                .accessibilityElement(children: .combine)
                .accessibilityLabel("\(destination.rawValue), \(resolvedSubtitle(for: destination))")
                .accessibilityAddTraits(isSelected ? [.isSelected] : [])
            }
        }
    }

    private func resolvedSubtitle(for destination: ProfileDestination) -> String {
        switch destination {
        case .surveys:
            let pendingCount = surveyController.activeUnansweredSurveys.count
            if pendingCount > 0 {
                return pendingCount == 1
                    ? "1 pesquisa aberta aguardando sua opinião (voto anônimo por RA)"
                    : "\(pendingCount) pesquisas abertas aguardando sua opinião (voto anônimo por RA)"
            }
            return destination.subtitle
        case .updates:
            if let tag = updateManager.availableTagName {
                return "Nova versão \(tag) disponível! Toque para baixar e ver novidades."
            }
            return destination.subtitle
        default:
            return destination.subtitle
        }
    }

    private func resolvedBadgeText(for destination: ProfileDestination) -> String? {
        switch destination {
        case .surveys:
            let pendingCount = surveyController.activeUnansweredSurveys.count
            guard pendingCount > 0 else { return nil }
            return pendingCount == 1 ? "1 aberta" : "\(pendingCount) abertas"
        case .updates:
            if let tag = updateManager.availableTagName {
                return "Nova · \(tag)"
            }
            return nil
        default:
            return nil
        }
    }

    private var signOutRootFooterButton: some View {
        let destructiveTone = CampusSemanticColors.destructive(for: colorScheme)

        return Button(role: .destructive) {
            showSignOutFirstAlert = true
        } label: {
            Label("Sair da conta", systemImage: "rectangle.portrait.and.arrow.right")
                .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                .foregroundStyle(destructiveTone)
                .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                .background(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .fill(destructiveTone.opacity(colorScheme == .dark ? 0.18 : 0.10))
                )
                .overlay(
                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                        .strokeBorder(
                            destructiveTone.opacity(hc ? 0.75 : 0.25),
                            lineWidth: hc ? 2 : 1
                        )
                )
        }
        .buttonStyle(.plain)
        .minimumTouchTarget(minTouch)
        .campusHoverLift()
        .accessibilityLabel("Sair da conta e apagar dados locais")
    }

    // MARK: - Hierarchical Back Bar & Destinations

    private func hierarchicalBackBar(
        title: String,
        backLabel: String,
        onBack: @escaping () -> Void
    ) -> some View {
        HStack(spacing: CampusSpacing.md) {
            Button {
                applyProfileTransition {
                    onBack()
                }
            } label: {
                Image(systemName: "arrow.left")
                    .font(CampusTheme.iconFont(size: 16, weight: .bold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                    .frame(width: 40, height: 40)
                    .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: true, highContrast: hc)
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
            .accessibilityLabel(backLabel)

            Text(title)
                .font(CampusTypography.titleLarge(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: appearance.accentColor))
                .lineLimit(1)
                .accessibilityAddTraits(.isHeader)

            Spacer(minLength: 0)
        }
    }

    @ViewBuilder
    private func destinationContent(_ destination: ProfileDestination, summary: AcademicProfileSummary) -> some View {
        switch destination {
        case .settings:
            settingsMenuList
        case .surveys:
            ProfileSurveysSectionView(
                studentProfile: store.studentProfile,
                accentColor: appearance.accentColor,
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent,
                highContrast: hc,
                minTouch: minTouch,
                onEditProfileForRa: {
                    isEditProfilePresented = true
                }
            )
        case .feedback:
            ProfileFeedbackSectionView(
                campusLabel: "\(summary.activeCampus.city) · \(summary.activeCampus.name) · Semestre \(store.selectedSemesterFilter)",
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent,
                highContrast: hc,
                minTouch: minTouch
            )
        case .updates:
            ProfileUpdatesSectionView(
                accentColor: appearance.accentColor,
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent,
                highContrast: hc,
                minTouch: minTouch
            )
        case .faq:
            ProfileFaqSectionView(
                primaryAccent: primaryAccent,
                highContrast: hc,
                minTouch: minTouch,
                expandedFaqIds: $expandedFaqIds
            )
        }
    }

    private var settingsMenuList: some View {
        CampusGroupedList(spacing: CampusSpacing.sm) {
            ForEach(Array(SettingsSubSection.allCases.enumerated()), id: \.element.id) { index, section in
                if index > 0 {
                    Divider()
                        .overlay(CampusTheme.cardBorder(for: colorScheme, highContrast: hc))
                }
                Button {
                    if isRegular {
                        applyProfileTransition {
                            selectedSettingsSection = section
                        }
                    } else {
                        selectedDestination = .settings
                        selectedSettingsSection = section
                        if activeProfileRoutes.wrappedValue.isEmpty {
                            activeProfileRoutes.wrappedValue = [.destination(.settings), .settingsSection(section)]
                        } else if activeProfileRoutes.wrappedValue.last != .settingsSection(section) {
                            activeProfileRoutes.wrappedValue.append(.settingsSection(section))
                        }
                    }
                } label: {
                    HStack(spacing: CampusSpacing.md) {
                        Image(systemName: section.systemImage)
                            .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                            .foregroundStyle(CampusTheme.accessibleTextColor(primaryAccent, scheme: colorScheme, accent: appearance.accentColor))
                            .frame(width: 28, height: 28)
                            .background(Circle().fill(appearance.accentColor.softTint(for: colorScheme)))
                            .accessibilityHidden(true)

                        VStack(alignment: .leading, spacing: 2) {
                            Text(section.rawValue)
                                .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                            Text(section.subtitle)
                                .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
                        }

                        Spacer(minLength: CampusSpacing.xs)

                        Image(systemName: "chevron.right")
                            .font(CampusTheme.iconFont(size: 12, weight: .bold))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                            .accessibilityHidden(true)
                    }
                    .padding(.vertical, CampusSpacing.xs)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .campusHoverLift()
                .accessibilityElement(children: .combine)
                .accessibilityLabel("\(section.rawValue), \(section.subtitle)")
            }
        }
    }

    @ViewBuilder
    private func settingsSubSectionContent(_ subSection: SettingsSubSection, summary: AcademicProfileSummary) -> some View {
        switch subSection {
        case .personalization:
            ProfilePersonalizationSectionView(
                store: store,
                appearance: appearance,
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent,
                highContrast: hc,
                minTouch: minTouch
            )
        case .notifications:
            ProfileNotificationsSettingsCard(
                store: store,
                appearance: appearance,
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent,
                highContrast: hc,
                minTouch: minTouch
            )
        case .accessibility:
            AccessibilityControlsSection(appearance: appearance)
        case .security:
            ProfileSecuritySectionView(
                lockManager: lockManager,
                primaryAccent: primaryAccent,
                highContrast: hc,
                minTouch: minTouch,
                newPinPassword: $newPinPassword,
                disablePinPassword: $disablePinPassword,
                lockFeedback: $lockFeedback
            )
        case .campus:
            ProfileCampusSelectorCard(
                store: store,
                summary: summary,
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent,
                highContrast: hc,
                minTouch: minTouch
            )
        case .backupStorage:
            ProfileBackupSectionView(
                store: store,
                primaryAccent: primaryAccent,
                onPrimaryAccent: onPrimaryAccent,
                highContrast: hc,
                minTouch: minTouch,
                backupPassword: $backupPassword,
                backupDocument: $backupDocument,
                showBackupExporter: $showBackupExporter,
                showBackupImporter: $showBackupImporter,
                backupFeedback: $backupFeedback,
                backupError: $backupError
            )
        case .tourAndMaintenance:
            ProfileTourAndMaintenanceSectionView(
                store: store,
                primaryAccent: primaryAccent,
                highContrast: hc,
                minTouch: minTouch,
                showResetSeedConfirmation: $showResetSeedConfirmation
            )
        }
    }

    // MARK: - Helpers

    private func applyProfileTransition(_ updates: () -> Void) {
        if reduceMotion {
            updates()
        } else {
            withAnimation(.spring(response: 0.28, dampingFraction: 0.86)) {
                updates()
            }
        }
    }

    private func handleBackupRestore(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let err):
            backupError = err.localizedDescription
        case .success(let urls):
            guard let url = urls.first else { return }
            let accessed = url.startAccessingSecurityScopedResource()
            defer { if accessed { url.stopAccessingSecurityScopedResource() } }
            do {
                let text = try String(contentsOf: url, encoding: .utf8)
                _ = try store.importEncryptedBackup(text, password: backupPassword)
                appearance.attendanceIndicatorStyle = store.attendanceIndicatorStyle
                backupFeedback = "Backup restaurado com sucesso!"
                backupError = nil
            } catch {
                backupError = error.localizedDescription
                backupFeedback = nil
            }
        }
    }
}

#Preview("ProfileView - Light") {
    ProfileView()
        .environment(CampusStore())
        .environment(CampusAppearanceController())
        .environment(AppLockManager())
        .preferredColorScheme(.light)
}

#Preview("ProfileView - Dark") {
    ProfileView()
        .environment(CampusStore())
        .environment(CampusAppearanceController())
        .environment(AppLockManager())
        .preferredColorScheme(.dark)
}
