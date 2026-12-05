import SwiftUI

// MARK: - Paleta e Componentes HUD do Mapa 2D Offline

internal typealias MapCanvasPalette = CampusMapPaletteTokens

internal struct MapHudOverlayView: View {
    let floors: [CampusFloorLabel]
    let activeFloor: Int32
    let selectedFeature: CampusFeatureInfo?
    let selectedOccupancy: CampusOccupancyStatus?
    let isNativeAvailable: Bool
    let errorMessage: String?
    let accentColor: Color
    let minTouch: CGFloat
    let highContrast: Bool
    let onSelectFloor: (Int32) -> Void
    let onClearSelection: () -> Void

    var body: some View {
        VStack(spacing: 10) {
            HStack(alignment: .top) {
                if !floors.isEmpty {
                    MapFloorSelectorBar(
                        floors: floors,
                        activeFloor: activeFloor,
                        accentColor: accentColor,
                        minTouch: minTouch,
                        highContrast: highContrast,
                        onSelectFloor: onSelectFloor
                    )
                }
                Spacer()
            }
            .padding(.horizontal, 12)

            Spacer()

            if let selected = selectedFeature {
                HStack {
                    MapSelectedFeatureCard(
                        feature: selected,
                        occupancy: selectedOccupancy,
                        accentColor: accentColor,
                        minTouch: minTouch,
                        highContrast: highContrast,
                        onDismiss: onClearSelection
                    )
                    .frame(maxWidth: 460)
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 12)
                .padding(.bottom, 12)
            } else if !isNativeAvailable {
                HStack {
                    MapUnavailablePlaceholderCard(
                        errorMessage: errorMessage,
                        highContrast: highContrast
                    )
                    .frame(maxWidth: 460)
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 12)
                .padding(.bottom, 12)
            }
        }
        .padding(.top, 12)
    }
}

internal struct MapFloorSelectorBar: View {
    let floors: [CampusFloorLabel]
    let activeFloor: Int32
    let accentColor: Color
    let minTouch: CGFloat
    let highContrast: Bool
    let onSelectFloor: (Int32) -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var onPrimaryColor: Color {
        (appearance?.accentColor ?? .red).onPrimary(for: colorScheme)
    }

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(floors) { item in
                    let isSelected = item.floor == activeFloor
                    Button {
                        onSelectFloor(item.floor)
                    } label: {
                        Text(item.label)
                            .font(CampusTheme.font(size: 13, weight: isSelected ? .bold : .medium))
                            .foregroundStyle(
                                isSelected
                                    ? onPrimaryColor
                                    : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: appearance?.accentColor ?? .red)
                            )
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .minimumTouchTarget(minTouch)
                            .liquidGlassCapsule(
                                selected: isSelected,
                                accent: accentColor,
                                interactive: true,
                                highContrast: highContrast
                            )
                    }
                    .buttonStyle(.plain)
                    .campusHoverLift()
                }
            }
        }
    }
}

internal struct MapSelectedFeatureCard: View {
    let feature: CampusFeatureInfo
    let occupancy: CampusOccupancyStatus?
    let accentColor: Color
    let minTouch: CGFloat
    let highContrast: Bool
    let onDismiss: () -> Void

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .center, spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(feature.name)
                        .font(CampusTheme.font(size: 15, weight: .bold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast))
                    if let floor = feature.floor {
                        Text("Andar: \(floor == 0 ? "Térreo / 1º Pav" : "\(floor + 1)º Pav")")
                            .font(CampusTheme.font(size: 12, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    }
                }
                Spacer()
                if feature.isMock {
                    MapSchematicBadge()
                }
                Button {
                    onDismiss()
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(CampusTheme.iconFont(size: 18))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .campusHoverLift()
                .accessibilityLabel("Fechar detalhes do local")
            }

            if let occupancy {
                Text(occupancy.displayTitle)
                    .font(CampusTheme.font(size: 13, weight: .semibold))
                    .foregroundStyle(accentColor)
            } else if let notes = feature.notes, !notes.isEmpty {
                Text(notes)
                    .font(CampusTheme.font(size: 12))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }
        }
        .padding(14)
        .liquidGlassCard(cornerRadius: 18, tint: accentColor, interactive: false, highContrast: highContrast)
    }
}

internal struct MapSchematicBadge: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Text("Layout esquemático")
            .font(CampusTheme.font(size: 11, weight: .semibold))
            .foregroundStyle(CampusTheme.weatherBadgeText(for: colorScheme))
            .padding(.horizontal, 8)
            .padding(.vertical, 4)
            .background(
                Capsule(style: .continuous)
                    .fill(CampusTheme.weatherBadgeBackground(for: colorScheme))
            )
    }
}

internal struct MapUnavailablePlaceholderCard: View {
    let errorMessage: String?
    let highContrast: Bool

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Text(errorMessage ?? "Motor vetorial offline pronto para integração nativa (XCFramework).")
            .font(CampusTheme.font(size: 12, weight: .medium))
            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .liquidGlassCard(cornerRadius: 16, interactive: false, highContrast: highContrast)
    }
}
