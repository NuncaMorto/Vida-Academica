import SwiftUI

/// Pop-up flutuante estilo notificação heads-up no topo da tela quando há nova versão disponível.
public struct AppUpdateTopNotificationPopupView: View {
    public let state: AppUpdateUiState
    public let visible: Bool
    public let accentColor: CampusAccentColor
    public let highContrast: Bool
    public let reduceMotion: Bool
    public let minTouch: CGFloat
    public let onOpenDetails: () -> Void
    public let onDismiss: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @State private var armed: Bool = false
    @State private var dragOffsetY: CGFloat = 0

    public init(
        state: AppUpdateUiState,
        visible: Bool,
        accentColor: CampusAccentColor,
        highContrast: Bool,
        reduceMotion: Bool,
        minTouch: CGFloat,
        onOpenDetails: @escaping () -> Void,
        onDismiss: @escaping () -> Void
    ) {
        self.state = state
        self.visible = visible
        self.accentColor = accentColor
        self.highContrast = highContrast
        self.reduceMotion = reduceMotion
        self.minTouch = minTouch
        self.onOpenDetails = onOpenDetails
        self.onDismiss = onDismiss
    }

    private var activeInfo: AppUpdateReleaseInfo? {
        if case .available(let info, let dismissed) = state, !dismissed {
            return info
        }
        return nil
    }

    private var shouldShow: Bool {
        visible && armed && activeInfo != nil
    }

    public var body: some View {
        let primaryAccent = accentColor.primary(for: colorScheme)
        let onPrimary = accentColor.onPrimary(for: colorScheme)

        Group {
            if shouldShow, let info = activeInfo {
                popupCard(info: info, primaryAccent: primaryAccent, onPrimary: onPrimary)
                    .offset(y: min(dragOffsetY, 0))
                    .gesture(
                        DragGesture(minimumDistance: 8)
                            .onChanged { value in
                                if value.translation.height < 0 {
                                    dragOffsetY = max(value.translation.height, -96)
                                } else {
                                    dragOffsetY = 0
                                }
                            }
                            .onEnded { value in
                                if value.translation.height < -32 {
                                    dragOffsetY = 0
                                    onDismiss()
                                } else {
                                    if reduceMotion {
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
                        reduceMotion
                            ? .opacity
                            : .move(edge: .top).combined(with: .opacity)
                    )
            }
        }
        .animation(
            reduceMotion ? nil : .spring(response: 0.36, dampingFraction: 0.80),
            value: shouldShow
        )
        .task(id: "\(activeInfo?.tagName ?? "")_\(visible)") {
            if activeInfo != nil && visible {
                if !reduceMotion {
                    try? await Task.sleep(nanoseconds: 280_000_000)
                }
                if !Task.isCancelled {
                    armed = true
                }
            } else {
                armed = false
            }
        }
    }

    private func popupCard(
        info: AppUpdateReleaseInfo,
        primaryAccent: Color,
        onPrimary: Color
    ) -> some View {
        let currentVersion = AppUpdateManager.bundleVersionName()
        let surfaceBg = CampusTheme.cardBackground(
            for: colorScheme,
            highContrast: highContrast,
            accent: accentColor
        )
        let pillTitle = info.isPrerelease
            ? "NOVA ATUALIZAÇÃO BETA · \(info.tagName)"
            : "NOVA VERSÃO · \(info.tagName)"

        return VStack(spacing: 10) {
            HStack(alignment: .center, spacing: 12) {
                ZStack {
                    Circle()
                        .fill(primaryAccent)
                        .frame(width: 42, height: 42)
                    Image(systemName: "arrow.down.app.fill")
                        .font(CampusTheme.iconFont(size: 19, weight: .bold))
                        .foregroundStyle(onPrimary)
                }
                .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 3) {
                    Text(pillTitle)
                        .font(CampusTheme.font(size: 10.5, weight: .bold))
                        .foregroundStyle(
                            CampusTheme.accessibleTextColor(
                                primaryAccent,
                                scheme: colorScheme,
                                accent: accentColor
                            )
                        )
                        .lineLimit(1)

                    Text("Atualização \(info.tagName) disponível")
                        .font(CampusTheme.font(size: 14.5, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(1)

                    Text("v\(currentVersion) → \(info.tagName) · Toque para baixar e ver novidades")
                        .font(CampusTheme.font(size: 12))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                Button {
                    onDismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 13, weight: .bold))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .frame(width: max(36, minTouch - 8), height: max(36, minTouch - 8))
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Dispensar aviso de atualização")
            }

            HStack(alignment: .center) {
                Capsule(style: .continuous)
                    .fill(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast).opacity(0.45))
                    .frame(width: 34, height: 3.5)
                    .padding(.leading, 54)
                    .accessibilityHidden(true)

                Spacer(minLength: 8)

                Button {
                    onOpenDetails()
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: "arrow.down.circle.fill")
                            .font(CampusTheme.iconFont(size: 13, weight: .bold))
                        Text("Atualizar agora")
                            .font(CampusTheme.font(size: 12.5, weight: .bold))
                    }
                    .foregroundStyle(onPrimary)
                    .padding(.horizontal, 14)
                    .frame(minHeight: 38)
                    .background(Capsule(style: .continuous).fill(primaryAccent))
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Ver detalhes e baixar atualização \(info.tagName)")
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
                    highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : primaryAccent.opacity(0.65),
                    lineWidth: highContrast ? 2 : 1.5
                )
        )
        .shadow(
            color: Color.black.opacity(colorScheme == .dark ? 0.45 : 0.18),
            radius: 16,
            x: 0,
            y: 7
        )
        .contentShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        .onTapGesture {
            onOpenDetails()
        }
        .accessibilityElement(children: .contain)
    }
}

/// Folha com detalhes da atualização disponível e links diretos confiáveis do GitHub.
public struct AppUpdateDetailsSheetView: View {
    public let state: AppUpdateUiState
    public let accentColor: CampusAccentColor
    public let highContrast: Bool
    public let minTouch: CGFloat
    public let onDismiss: () -> Void
    public let onDismissForRelease: () -> Void
    public let onRetryCheck: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.openURL) private var openURL

    public init(
        state: AppUpdateUiState,
        accentColor: CampusAccentColor,
        highContrast: Bool,
        minTouch: CGFloat,
        onDismiss: @escaping () -> Void,
        onDismissForRelease: @escaping () -> Void,
        onRetryCheck: @escaping () -> Void
    ) {
        self.state = state
        self.accentColor = accentColor
        self.highContrast = highContrast
        self.minTouch = minTouch
        self.onDismiss = onDismiss
        self.onDismissForRelease = onDismissForRelease
        self.onRetryCheck = onRetryCheck
    }

    public var body: some View {
        let primaryAccent = accentColor.primary(for: colorScheme)
        let onPrimary = accentColor.onPrimary(for: colorScheme)
        let currentVersion = AppUpdateManager.bundleVersionName()

        NavigationStack {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    switch state {
                    case .checking:
                        VStack(spacing: 12) {
                            ProgressView()
                                .controlSize(.regular)
                            Text("Consultando lançamentos no GitHub...")
                                .font(CampusTheme.font(size: 14))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 24)

                    case .upToDate:
                        HStack(spacing: 10) {
                            Image(systemName: "checkmark.shield.fill")
                                .font(CampusTheme.iconFont(size: 22, weight: .semibold))
                                .foregroundStyle(CampusSemanticColors.success(for: colorScheme))
                            Text("Você já está na versão mais recente disponível (v\(currentVersion)).")
                                .font(CampusTheme.font(size: 14.5))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                        }
                        .padding(14)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .liquidGlassCard(cornerRadius: 16, tint: nil, highContrast: highContrast)

                        Button {
                            onDismiss()
                        } label: {
                            Text("Fechar")
                                .font(CampusTheme.font(size: 15, weight: .bold))
                                .foregroundStyle(onPrimary)
                                .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .fill(primaryAccent)
                                )
                        }
                        .buttonStyle(.plain)

                    case .available(let info, _):
                        HStack(alignment: .center, spacing: 8) {
                            Text(info.title)
                                .font(CampusTheme.font(size: 17, weight: .bold))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                                .frame(maxWidth: .infinity, alignment: .leading)

                            Text(info.isPrerelease ? "BETA · \(info.tagName)" : info.tagName)
                                .font(CampusTheme.tabularFont(size: 11, weight: .bold))
                                .foregroundStyle(onPrimary)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(Capsule(style: .continuous).fill(primaryAccent))
                        }

                        Text("Versão instalada: v\(currentVersion) → Nova: \(info.tagName)")
                            .font(CampusTheme.tabularFont(size: 12.5, weight: .semibold))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))

                        if !info.releaseNotes.isEmpty {
                            Text(info.releaseNotes)
                                .font(CampusTheme.font(size: 13))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                .fixedSize(horizontal: false, vertical: true)
                                .padding(14)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .liquidGlassCard(cornerRadius: 16, tint: nil, highContrast: highContrast)
                        }

                        HStack(alignment: .top, spacing: 8) {
                            Image(systemName: "lock.shield.fill")
                                .font(CampusTheme.iconFont(size: 16, weight: .semibold))
                                .foregroundStyle(primaryAccent)
                                .padding(.top, 2)
                            Text("Seus dados locais criptografados (disciplinas, faltas, notas e histórico) são preservados ao atualizar o aplicativo via IPA/AltStore/SideStore.")
                                .font(CampusTheme.font(size: 12.5))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        }
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .liquidGlassCard(cornerRadius: 14, tint: primaryAccent, highContrast: highContrast)

                        if let ipaUrlString = info.ipaDownloadUrl, let ipaUrl = URL(string: ipaUrlString) {
                            Button {
                                openURL(ipaUrl)
                            } label: {
                                Label(
                                    "Baixar pacote iOS (.ipa)",
                                    systemImage: "arrow.down.circle.fill"
                                )
                                .font(CampusTheme.font(size: 15, weight: .bold))
                                .foregroundStyle(onPrimary)
                                .frame(maxWidth: .infinity, minHeight: max(50, minTouch))
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .fill(primaryAccent)
                                )
                            }
                            .buttonStyle(.plain)
                        }

                        if let releaseUrl = URL(string: info.htmlUrl) {
                            Button {
                                openURL(releaseUrl)
                            } label: {
                                Label(
                                    info.ipaDownloadUrl == nil ? "Abrir página da versão no GitHub" : "Ver notas completas no GitHub",
                                    systemImage: "safari"
                                )
                                .font(CampusTheme.font(size: 14, weight: .semibold))
                                .foregroundStyle(
                                    info.ipaDownloadUrl == nil
                                        ? onPrimary
                                        : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast)
                                )
                                .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .fill(
                                            info.ipaDownloadUrl == nil
                                                ? primaryAccent
                                                : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast)
                                        )
                                )
                            }
                            .buttonStyle(.plain)
                        }

                        Button {
                            onDismissForRelease()
                        } label: {
                            Text("Mais tarde")
                                .font(CampusTheme.font(size: 14, weight: .semibold))
                                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                                .frame(maxWidth: .infinity, minHeight: max(44, minTouch))
                        }
                        .buttonStyle(.plain)

                    case .error(let message):
                        Text(message)
                            .font(CampusTheme.font(size: 14))
                            .foregroundStyle(CampusSemanticColors.destructive(for: colorScheme))
                            .padding(14)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .liquidGlassCard(cornerRadius: 16, tint: nil, highContrast: highContrast)

                        Button {
                            onRetryCheck()
                        } label: {
                            Text("Tentar novamente")
                                .font(CampusTheme.font(size: 15, weight: .bold))
                                .foregroundStyle(onPrimary)
                                .frame(maxWidth: .infinity, minHeight: max(48, minTouch))
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .fill(primaryAccent)
                                )
                        }
                        .buttonStyle(.plain)

                    case .idle:
                        EmptyView()
                    }
                }
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.md)
                .padding(.bottom, 32)
            }
            .navigationTitle("Atualização do App")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        onDismiss()
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(CampusTheme.iconFont(size: 22, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    }
                    .accessibilityLabel("Fechar janela de atualização")
                }
            }
        }
    }
}
