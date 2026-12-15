import SwiftUI

// MARK: - Horizontal Overflow Row, Filter Bar & Filter Chip Components

private struct CampusHorizontalOverflowMaxXKey: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = nextValue()
    }
}

/// Faixa horizontal rolável edge-to-edge com padding interno (os chips sangram até a borda do card)
/// e gradiente tonal matching a superfície do card + chevron sutil quando há rolagem restante.
/// Compatível com iOS 17.0+ (`GeometryReader` + `PreferenceKey` no iOS 17; `onScrollGeometryChange` no iOS 18+).
public struct CampusHorizontalOverflowRow<Content: View>: View {
    public let spacing: CGFloat
    public let horizontalPadding: CGFloat
    public let verticalPadding: CGFloat
    public let fadeColor: Color?
    public let showTrailingChevron: Bool
    public let content: Content

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    @State private var canScrollForward: Bool = false
    @State private var viewportWidth: CGFloat = 0
    @State private var contentMaxX: CGFloat = 0
    @State private var coordinateSpaceId: UUID = UUID()

    public init(
        spacing: CGFloat = CampusSpacing.sm,
        horizontalPadding: CGFloat = 0,
        verticalPadding: CGFloat = 0,
        fadeColor: Color? = nil,
        showTrailingChevron: Bool = true,
        @ViewBuilder content: () -> Content
    ) {
        self.spacing = spacing
        self.horizontalPadding = horizontalPadding
        self.verticalPadding = verticalPadding
        self.fadeColor = fadeColor
        self.showTrailingChevron = showTrailingChevron
        self.content = content()
    }

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var resolvedFadeColor: Color {
        if let fadeColor {
            return fadeColor
        }
        if highContrast {
            return CampusTheme.cardBackground(for: colorScheme, highContrast: true, accent: activePalette)
        }
        return activePalette.surface1(for: colorScheme)
    }

    private var spaceName: String {
        "CampusHorizontalOverflow_\(coordinateSpaceId.uuidString)"
    }

    public var body: some View {
        ZStack(alignment: .trailing) {
            scrollViewContent

            if canScrollForward {
                HStack(spacing: 0) {
                    Spacer(minLength: 0)
                    if showTrailingChevron {
                        Image(systemName: "chevron.right")
                            .font(CampusTheme.iconFont(size: 11, weight: .bold))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast))
                            .padding(.trailing, 4)
                    }
                }
                .frame(width: 42)
                .frame(maxHeight: .infinity)
                .background(
                    LinearGradient(
                        colors: [
                            resolvedFadeColor.opacity(0),
                            resolvedFadeColor.opacity(0.86),
                            resolvedFadeColor
                        ],
                        startPoint: .leading,
                        endPoint: .trailing
                    )
                )
                .allowsHitTesting(false)
                .accessibilityHidden(true)
                .transition(.opacity)
            }
        }
        .animation(CampusMotion.fast(reduceMotion), value: canScrollForward)
    }

    @ViewBuilder
    private var scrollViewContent: some View {
        if #available(iOS 18.0, *) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: spacing) {
                    content
                }
                .padding(.horizontal, horizontalPadding)
                .padding(.vertical, verticalPadding)
            }
            .onScrollGeometryChange(for: Bool.self) { geo in
                (geo.contentSize.width - (geo.contentOffset.x + geo.containerSize.width)) > 2
            } action: { _, next in
                if canScrollForward != next {
                    canScrollForward = next
                }
            }
        } else {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: spacing) {
                    content
                }
                .padding(.horizontal, horizontalPadding)
                .padding(.vertical, verticalPadding)
                .background(
                    GeometryReader { contentGeo in
                        Color.clear.preference(
                            key: CampusHorizontalOverflowMaxXKey.self,
                            value: contentGeo.frame(in: .named(spaceName)).maxX
                        )
                    }
                )
            }
            .coordinateSpace(name: spaceName)
            .background(
                GeometryReader { viewportGeo in
                    Color.clear
                        .onAppear {
                            viewportWidth = viewportGeo.size.width
                            updateLegacyOverflow()
                        }
                        .onChange(of: viewportGeo.size.width) { _, newWidth in
                            viewportWidth = newWidth
                            updateLegacyOverflow()
                        }
                }
            )
            .onPreferenceChange(CampusHorizontalOverflowMaxXKey.self) { nextMaxX in
                contentMaxX = nextMaxX
                updateLegacyOverflow()
            }
        }
    }

    private func updateLegacyOverflow() {
        let next = viewportWidth > 0 && (contentMaxX - viewportWidth) > 2
        if canScrollForward != next {
            canScrollForward = next
        }
    }
}

public struct CampusFilterBar<Content: View>: View {
    public let spacing: CGFloat
    public let horizontalPadding: CGFloat
    public let fadeColor: Color?
    public let content: Content

    public init(
        spacing: CGFloat = CampusSpacing.sm,
        horizontalPadding: CGFloat = 0,
        fadeColor: Color? = nil,
        @ViewBuilder content: () -> Content
    ) {
        self.spacing = spacing
        self.horizontalPadding = horizontalPadding
        self.fadeColor = fadeColor
        self.content = content()
    }

    public var body: some View {
        CampusHorizontalOverflowRow(
            spacing: spacing,
            horizontalPadding: horizontalPadding,
            verticalPadding: CampusSpacing.xs,
            fadeColor: fadeColor
        ) {
            content
        }
    }
}

public struct CampusFilterChip: View {
    public let title: String
    public let isSelected: Bool
    public let systemImage: String?
    public let accentColor: Color?
    public let action: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    public init(
        title: String,
        isSelected: Bool,
        systemImage: String? = nil,
        accentColor: Color? = nil,
        action: @escaping () -> Void
    ) {
        self.title = title
        self.isSelected = isSelected
        self.systemImage = systemImage
        self.accentColor = accentColor
        self.action = action
    }

    private var activeAccent: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    private var resolvedAccent: Color {
        accentColor ?? activeAccent.primary(for: colorScheme)
    }

    private var foregroundColor: Color {
        if isSelected {
            return activeAccent.onPrimary(for: colorScheme)
        }
        return CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activeAccent)
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: CampusSpacing.xs + 2) {
                if let systemImage, !systemImage.isEmpty {
                    Image(systemName: systemImage)
                        .font(CampusTheme.iconFont(size: 12, weight: isSelected ? .bold : .semibold))
                }
                Text(title)
                    .font(CampusTheme.font(size: 13, weight: isSelected ? .bold : .semibold, boldBoost: boldBoost))
                    .lineLimit(1)
            }
            .foregroundStyle(foregroundColor)
            .padding(.horizontal, CampusSpacing.md)
            .padding(.vertical, CampusSpacing.sm)
            .background(
                RoundedRectangle(cornerRadius: CampusRadius.chip, style: .continuous)
                    .fill(isSelected ? resolvedAccent : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast, accent: activeAccent))
            )
            .overlay(
                RoundedRectangle(cornerRadius: CampusRadius.chip, style: .continuous)
                    .strokeBorder(
                        isSelected
                            ? (highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : resolvedAccent.opacity(0.6))
                            : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                        lineWidth: highContrast ? 2 : 1
                    )
            )
            .minimumTouchTarget(minTouch)
            .campusHoverLift()
        }
        .buttonStyle(.plain)
        .animation(CampusMotion.fast(reduceMotion), value: isSelected)
        .accessibilityLabel(title)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

/// Barra de busca unificada com pílula `Filtros` / `Filtros (N)` embutida na extremidade direita.
/// Colapsa a pílula de filtros para ícone + `(N)` quando Dynamic Type de acessibilidade está ativo
/// ou quando o botão limpar `X` está visível em telas compactas.
public struct CampusSearchWithFilterBar: View {
    @Binding public var query: String
    public let placeholder: String
    public let activeFilterCount: Int
    public let onOpenFilters: () -> Void
    public let searchAccessibilityLabel: String?
    public let filterAccessibilityLabel: String?

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    public init(
        query: Binding<String>,
        placeholder: String,
        activeFilterCount: Int,
        onOpenFilters: @escaping () -> Void,
        searchAccessibilityLabel: String? = nil,
        filterAccessibilityLabel: String? = nil
    ) {
        self._query = query
        self.placeholder = placeholder
        self.activeFilterCount = activeFilterCount
        self.onOpenFilters = onOpenFilters
        self.searchAccessibilityLabel = searchAccessibilityLabel
        self.filterAccessibilityLabel = filterAccessibilityLabel
    }

    private var activePalette: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var primaryAccent: Color {
        activePalette.primary(for: colorScheme)
    }

    private var highContrast: Bool {
        appearance?.accessibility.highContrastMode ?? false
    }

    private var boldBoost: Bool {
        appearance?.accessibility.boldTextBoost ?? false
    }

    private var minTouch: CGFloat {
        appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    public var body: some View {
        let hasActiveFilters = activeFilterCount > 0
        let collapseFilterLabel = dynamicTypeSize.isAccessibilitySize ||
            (!query.isEmpty && horizontalSizeClass == .compact)
        let resolvedFilterLabel = filterAccessibilityLabel ?? (
            hasActiveFilters ? "Abrir filtros, \(activeFilterCount) ativos" : "Abrir filtros"
        )

        HStack(spacing: CampusSpacing.sm) {
            Image(systemName: "magnifyingglass")
                .font(CampusTheme.iconFont(size: 14, weight: .medium))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                .accessibilityHidden(true)

            TextField(placeholder, text: $query)
                .font(CampusTypography.bodyMedium(boldBoost: boldBoost))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette))
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .accessibilityLabel(searchAccessibilityLabel ?? placeholder)

            if !query.isEmpty {
                Button {
                    query = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(CampusTheme.iconFont(size: 15))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: highContrast))
                }
                .buttonStyle(.plain)
                .minimumTouchTarget(minTouch)
                .accessibilityLabel("Limpar busca")
            }

            Button(action: onOpenFilters) {
                HStack(spacing: 4) {
                    Image(systemName: "line.3.horizontal.decrease.circle")
                        .font(CampusTheme.iconFont(size: 13, weight: hasActiveFilters ? .bold : .semibold))

                    if !collapseFilterLabel {
                        Text(hasActiveFilters ? "Filtros (\(activeFilterCount))" : "Filtros")
                            .font(CampusTheme.font(size: 12, weight: hasActiveFilters ? .bold : .semibold, boldBoost: boldBoost))
                            .lineLimit(1)
                    } else if hasActiveFilters {
                        Text("(\(activeFilterCount))")
                            .font(CampusTheme.tabularFont(size: 12, weight: .bold, boldBoost: boldBoost))
                            .lineLimit(1)
                    }
                }
                .foregroundStyle(
                    hasActiveFilters
                        ? activePalette.onPrimary(for: colorScheme)
                        : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast, accent: activePalette)
                )
                .padding(.horizontal, (collapseFilterLabel && !hasActiveFilters) ? 9 : 11)
                .padding(.vertical, 6)
                .background(
                    Capsule(style: .continuous)
                        .fill(
                            hasActiveFilters
                                ? primaryAccent
                                : activePalette.surface2(for: colorScheme)
                        )
                )
                .overlay(
                    Capsule(style: .continuous)
                        .strokeBorder(
                            highContrast ? CampusTheme.cardBorder(for: colorScheme, highContrast: true) : .clear,
                            lineWidth: highContrast ? 1.5 : 0
                        )
                )
            }
            .buttonStyle(.plain)
            .minimumTouchTarget(minTouch)
            .animation(CampusMotion.fast(reduceMotion), value: hasActiveFilters)
            .accessibilityLabel(resolvedFilterLabel)
            .accessibilityAddTraits(hasActiveFilters ? .isSelected : [])
        }
        .padding(.leading, 14)
        .padding(.trailing, 8)
        .frame(minHeight: max(48, minTouch))
        .liquidGlassCapsule(selected: false, accent: primaryAccent, interactive: false, highContrast: highContrast)
    }
}
