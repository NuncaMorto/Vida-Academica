import SwiftUI

// MARK: - Paleta e Componentes HUD do Mapa 2D Offline (Rodada 3 · Opção A)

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
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var onPrimaryColor: Color {
        activePalette.onPrimary(for: colorScheme)
    }

    var body: some View {
        let inactiveFill = highContrast
            ? CampusTheme.cardBackground(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface1(for: colorScheme).opacity(0.96)
        let borderColor = CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: activePalette)

        CampusHorizontalOverflowRow(spacing: CampusSpacing.sm, showTrailingChevron: false) {
            ForEach(floors) { item in
                let isSelected = item.floor == activeFloor
                Button {
                    onSelectFloor(item.floor)
                } label: {
                    Text(item.label)
                        .font(CampusTypography.font(size: 13, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                        .foregroundStyle(
                            isSelected
                                ? onPrimaryColor
                                : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette)
                        )
                        .padding(.horizontal, CampusSpacing.md)
                        .padding(.vertical, 9)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(isSelected ? accentColor : inactiveFill)
                                .shadow(
                                    color: highContrast ? .clear : CampusTheme.cardShadow(for: colorScheme),
                                    radius: 4,
                                    x: 0,
                                    y: 2
                                )
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .strokeBorder(
                                    isSelected ? (highContrast ? borderColor : Color.clear) : borderColor,
                                    lineWidth: highContrast ? 1.5 : 1
                                )
                        )
                        .minimumTouchTarget(minTouch)
                        .contentShape(RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous))
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .campusHoverLift()
                .animation(CampusMotion.fast(reduceMotion), value: isSelected)
                .accessibilityLabel(item.label)
                .accessibilityAddTraits(isSelected ? .isSelected : [])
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

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    var body: some View {
        let cardFill = highContrast
            ? CampusTheme.cardBackground(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface1(for: colorScheme).opacity(0.98)

        VStack(alignment: .leading, spacing: CampusSpacing.sm) {
            HStack(alignment: .center, spacing: CampusSpacing.sm) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(feature.name)
                        .font(CampusTypography.titleMedium(boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))
                    if let floor = feature.floor {
                        Text("Andar: \(floor == 0 ? "Térreo / 1º Pav" : "\(floor + 1)º Pav")")
                            .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                    }
                }
                Spacer()
                if feature.isMock {
                    MapSchematicBadge()
                }
                Button(action: onDismiss) {
                    Image(systemName: "xmark")
                        .font(CampusTheme.iconFont(size: 13, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                        .frame(width: 32, height: 32)
                        .background(
                            Circle()
                                .fill(activePalette.surface2(for: colorScheme))
                        )
                }
                .buttonStyle(CampusPressScaleButtonStyle(reduceMotion: reduceMotion))
                .minimumTouchTarget(minTouch)
                .campusHoverLift()
                .accessibilityLabel("Fechar detalhes do local")
            }

            if let occupancy {
                Text(occupancy.displayTitle)
                    .font(CampusTypography.labelLarge(boldBoost: boldBoost))
                    .foregroundStyle(activePalette.highlight(for: colorScheme))
            } else if let notes = feature.notes, !notes.isEmpty {
                Text(notes)
                    .font(CampusTypography.bodySmall(boldBoost: boldBoost))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            }
        }
        .padding(CampusSpacing.lg)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .fill(cardFill)
                .shadow(
                    color: highContrast ? .clear : CampusTheme.cardShadow(for: colorScheme),
                    radius: 10,
                    x: 0,
                    y: 4
                )
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                .strokeBorder(
                    CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: activePalette),
                    lineWidth: highContrast ? 1.5 : 1
                )
        )
    }
}

internal struct MapSchematicBadge: View {
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    var body: some View {
        Text("Esquemático")
            .font(CampusTypography.font(size: 11, weight: .semibold, boldBoost: boldBoost))
            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            .padding(.horizontal, 8)
            .padding(.vertical, 4)
            .background(
                Capsule(style: .continuous)
                    .fill(activePalette.surface2(for: colorScheme))
            )
    }
}

internal struct MapUnavailablePlaceholderCard: View {
    let errorMessage: String?
    let highContrast: Bool

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    var body: some View {
        let cardFill = highContrast
            ? CampusTheme.cardBackground(for: colorScheme, highContrast: true, accent: activePalette)
            : activePalette.surface1(for: colorScheme).opacity(0.96)

        Text(errorMessage ?? "Motor vetorial offline pronto para integração nativa (XCFramework).")
            .font(CampusTypography.bodySmall(boldBoost: boldBoost))
            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
            .padding(CampusSpacing.md)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                    .fill(cardFill)
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                    .strokeBorder(
                        CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast, accent: activePalette),
                        lineWidth: highContrast ? 1.5 : 1
                    )
            )
    }
}
