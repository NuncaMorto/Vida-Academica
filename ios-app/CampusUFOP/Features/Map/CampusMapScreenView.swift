import SwiftUI

// MARK: - Tela Completa do Mapa 2D Offline (HUD Modular sem Bloquear Pan/Zoom)

public struct CampusMapScreenView: View {
    @Bindable public var bridge: CampusMapBridge
    public let isActive: Bool

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var isSearchResultsExpanded: Bool = false
    @State private var isCreditsAlertPresented: Bool = false
    @State private var isBusSchedulesPresented: Bool = false

    public init(bridge: CampusMapBridge, isActive: Bool = true) {
        self.bridge = bridge
        self.isActive = isActive
    }

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var activePalette: CampusAccentColor { appearance?.accentColor ?? .red }
    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var boldBoost: Bool { appearance?.accessibility.boldTextBoost ?? false }
    private var reduceMotion: Bool { appearance?.accessibility.reduceMotion ?? false }
    private var minTouch: CGFloat { appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget }
    private var accentColor: Color { activePalette.primary(for: colorScheme) }
    private var bottomBarInset: CGFloat { isRegular ? 16 : 82 }
    private var leadingBarInset: CGFloat { isRegular ? 96 : 12 }
    private var isDetailOpen: Bool { bridge.selectedFeature != nil }

    private var activeFloorDisplayLabel: String {
        let floors = bridge.availableFloorsForUi()
        if let match = floors.first(where: { $0.floor == bridge.activeFloor }) {
            return match.label
        }
        return bridge.activeFloor == 0 ? "Térreo" : "\(bridge.activeFloor)º Pav"
    }

    public var body: some View {
        ZStack {
            CampusMapCanvasView(
                bridge: bridge,
                showBuiltInHud: false,
                topHudInsetPt: isDetailOpen ? 16 : 112,
                bottomHudInsetPt: bottomBarInset + 52,
                leadingHudInsetPt: isRegular ? leadingBarInset : 0,
                isActive: isActive
            )
            .ignoresSafeArea()

            if !isDetailOpen {
                VStack(alignment: .leading, spacing: 0) {
                    topHud
                        .frame(maxWidth: isRegular ? 520 : .infinity, alignment: .leading)
                    Spacer(minLength: 0)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.leading, leadingBarInset)
                .padding(.trailing, CampusSpacing.md)
                .padding(.top, CampusSpacing.sm)
                .transition(reduceMotion ? .identity : .move(edge: .top).combined(with: .opacity))
            }

            VStack(alignment: .leading, spacing: 0) {
                Spacer(minLength: 0)
                bottomHud
                    .frame(maxWidth: isRegular ? 520 : .infinity, alignment: .leading)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.leading, leadingBarInset)
            .padding(.trailing, CampusSpacing.md)
            .padding(.bottom, bottomBarInset)
        }
        .animation(CampusMotion.snappySpring(reduceMotion), value: isDetailOpen)
        .onChange(of: isActive) { _, active in
            if !active {
                bridge.cancelPendingBackgroundWork()
            }
        }
        .onDisappear {
            bridge.cancelPendingBackgroundWork()
        }
        .sheet(isPresented: $isBusSchedulesPresented) {
            CampusBusScheduleSheetView()
                .presentationDetents([.large, .fraction(0.88)])
                .presentationCornerRadius(CampusRadius.sheet)
                .presentationDragIndicator(.visible)
        }
    }

    // MARK: - HUD Superior (Busca, Campus, Filtros, Resultados & Aviso de Resolução)

    private var topHud: some View {
        VStack(alignment: .leading, spacing: 8) {
            CampusMapSearchAndFiltersView(
                bridge: bridge,
                accentColor: accentColor,
                minTouch: minTouch,
                highContrast: hc,
                isResultsExpanded: $isSearchResultsExpanded,
                onOpenBusSchedules: {
                    isSearchResultsExpanded = false
                    isBusSchedulesPresented = true
                }
            )

            if bridge.isFreeRoomsModeEnabled && bridge.isNativeAvailable && !isSearchResultsExpanded {
                CampusMapFreeRoomsSummaryView(
                    floorLabel: activeFloorDisplayLabel,
                    summary: bridge.floorOccupancySummary,
                    freeRooms: bridge.freeRoomsOnActiveFloor,
                    accentColor: accentColor,
                    minTouch: minTouch,
                    highContrast: hc,
                    onSelectRoom: { bridge.focusFeature($0) },
                    onDismiss: { bridge.setFreeRoomsMode(false) }
                )
            }

            if let notice = bridge.resolutionNotice, !notice.isEmpty {
                CampusBannerHost(
                    items: [
                        CampusBannerItem(
                            id: "map-resolution-notice",
                            priority: .info,
                            title: notice,
                            systemImage: "info.circle.fill",
                            dismissible: true
                        )
                    ],
                    onDismiss: { _ in
                        bridge.clearResolutionNotice()
                    }
                )
            }
        }
    }

    // MARK: - HUD Inferior (Andares, Resumo/Detalhes e Atribuição Discreta)

    private var bottomHud: some View {
        let floorItems = bridge.availableFloorsForUi()
        let hasAttribution = !(bridge.renderBatch?.attribution ?? "").isEmpty

        return VStack(alignment: .leading, spacing: 8) {
            if let selected = bridge.selectedFeature {
                CampusMapDetailSheetView(
                    feature: selected,
                    occupancy: bridge.selectedOccupancy,
                    buildingOccupancy: bridge.selectedBuildingOccupancy,
                    activeFloor: bridge.activeFloor,
                    accentColor: accentColor,
                    minTouch: minTouch,
                    highContrast: hc,
                    onFocusRoom: { bridge.focusFeature($0) },
                    onSelectFloor: { bridge.selectFloor($0) },
                    onOpenBusSchedules: {
                        isSearchResultsExpanded = false
                        isBusSchedulesPresented = true
                    },
                    onDismiss: { bridge.clearSelection() }
                )
                .transition(CampusMotion.bottomSheetTransition(reduceMotion))
            } else if !bridge.isNativeAvailable && !bridge.isLoading {
                MapUnavailablePlaceholderCard(
                    errorMessage: bridge.errorMessage,
                    highContrast: hc
                )
            }

            if !floorItems.isEmpty || hasAttribution {
                HStack(alignment: .center, spacing: 8) {
                    if !floorItems.isEmpty {
                        MapFloorSelectorBar(
                            floors: floorItems,
                            activeFloor: bridge.activeFloor,
                            accentColor: accentColor,
                            minTouch: minTouch,
                            highContrast: hc,
                            onSelectFloor: { bridge.selectFloor($0) }
                        )
                    } else {
                        Spacer(minLength: 0)
                    }

                    if hasAttribution {
                        let chipFill = hc
                            ? CampusTheme.cardBackground(for: colorScheme, highContrast: true, accent: activePalette)
                            : activePalette.surface1(for: colorScheme).opacity(0.96)

                        Button {
                            isCreditsAlertPresented = true
                        } label: {
                            HStack(spacing: 4) {
                                Text("© OSM · UFOP")
                                    .font(CampusTypography.font(size: 11, weight: .semibold, boldBoost: boldBoost))
                                Image(systemName: "info.circle")
                                    .font(CampusTheme.iconFont(size: 11, weight: .regular))
                            }
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(
                                Capsule(style: .continuous)
                                    .fill(chipFill)
                                    .shadow(
                                        color: hc ? .clear : CampusTheme.cardShadow(for: colorScheme),
                                        radius: 4,
                                        x: 0,
                                        y: 2
                                    )
                            )
                            .overlay(
                                Capsule(style: .continuous)
                                    .strokeBorder(
                                        CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: activePalette),
                                        lineWidth: hc ? 1.5 : 1
                                    )
                            )
                        }
                        .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel("Créditos cartográficos")
                    }
                }
            }
        }
        .animation(CampusMotion.standard(reduceMotion), value: bridge.selectedFeature?.id)
        .alert("Créditos Cartográficos", isPresented: $isCreditsAlertPresented) {
            Button("Fechar", role: .cancel) {}
        } message: {
            Text(
                "\(CampusMapPresentationHelpers.sanitizeAttribution(bridge.renderBatch?.attribution))\n\nMapa vetorial 100% offline. Layouts de salas são representações esquemáticas para orientação estudantil."
            )
        }
    }
}

#Preview("CampusMapScreenView") {
    CampusMapScreenView(bridge: CampusMapBridge())
        .environment(CampusAppearanceController())
}
