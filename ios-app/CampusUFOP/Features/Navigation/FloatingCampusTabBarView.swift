import SwiftUI
#if os(iOS)
import UIKit
#endif

// MARK: - Barra de Navegação Flutuante Tonal/Liquid Glass (5 Abas com Mapa Integrado + Scrub Contínuo)

public struct FloatingCampusTabBarView: View {
    @Binding public var selectedTab: CampusTab
    public let accent: Color
    public let onPrimary: Color
    public let studentName: String
    public let highContrast: Bool
    public let reduceMotion: Bool
    public let minTouch: CGFloat
    public let axis: Axis
    public let hasProfileUpdateBadge: Bool
    public let hasProfileSurveysBadge: Bool
    public let onBeforeSelectMap: (() -> Void)?

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    @State private var isDragging = false
    @State private var dragFractionIndex: CGFloat?
    @State private var hoveredTab: CampusTab?
    @State private var trackSize: CGSize = .zero

    private let horizontalItemSpacing: CGFloat = 2
    private let verticalItemSpacing: CGFloat = 4

    public init(
        selectedTab: Binding<CampusTab>,
        accent: Color,
        onPrimary: Color = .white,
        studentName: String = "",
        highContrast: Bool = false,
        reduceMotion: Bool = false,
        minTouch: CGFloat = 48,
        axis: Axis = .horizontal,
        hasProfileUpdateBadge: Bool = false,
        hasProfileSurveysBadge: Bool = false,
        onBeforeSelectMap: (() -> Void)? = nil
    ) {
        self._selectedTab = selectedTab
        self.accent = accent
        self.onPrimary = onPrimary
        self.studentName = studentName
        self.highContrast = highContrast
        self.reduceMotion = reduceMotion
        self.minTouch = minTouch
        self.axis = axis
        self.hasProfileUpdateBadge = hasProfileUpdateBadge
        self.hasProfileSurveysBadge = hasProfileSurveysBadge
        self.onBeforeSelectMap = onBeforeSelectMap
    }

    private var activeAccentColor: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    private var tabs: [CampusTab] {
        CampusTab.primaryTabs
    }

    private var displayedTab: CampusTab {
        isDragging ? (hoveredTab ?? selectedTab) : selectedTab
    }

    private var selectedIndex: Int {
        tabs.firstIndex(of: selectedTab) ?? 0
    }

    private var activeFractionalIndex: CGFloat {
        if isDragging, let dragFractionIndex {
            return dragFractionIndex
        }
        return CGFloat(selectedIndex)
    }

    public var body: some View {
        Group {
            if axis == .vertical {
                verticalPrimaryTabsCapsule
            } else {
                primaryTabsCapsule
            }
        }
        .accessibilityElement(children: .contain)
    }

    // MARK: - Cápsula Principal (Hoje, Estudos, Campus, Curso, Perfil)

    private var primaryTabsCapsule: some View {
        HStack(spacing: horizontalItemSpacing) {
            ForEach(tabs, id: \.self) { tab in
                tabItemButton(for: tab)
            }
        }
        .background {
            horizontalSelectionPill
        }
        .simultaneousGesture(scrubGesture)
        .padding(.horizontal, 5)
        .padding(.vertical, 6)
        .frame(height: max(64, minTouch + 12))
        .frame(maxWidth: .infinity)
        .modifier(FloatingBarGlassSurface(shape: Capsule(style: .continuous), highContrast: highContrast))
    }

    private var verticalPrimaryTabsCapsule: some View {
        VStack(spacing: verticalItemSpacing) {
            ForEach(tabs, id: \.self) { tab in
                tabItemButton(for: tab)
                    .frame(height: max(56, minTouch))
            }
        }
        .background {
            verticalSelectionPill
        }
        .simultaneousGesture(scrubGesture)
        .padding(.vertical, 8)
        .padding(.horizontal, 6)
        .frame(width: 72)
        .modifier(FloatingBarGlassSurface(shape: Capsule(style: .continuous), highContrast: highContrast))
    }

    // MARK: - Pílula Contínua de Seleção

    private var horizontalSelectionPill: some View {
        GeometryReader { geo in
            let count = max(tabs.count, 1)
            let totalSpacing = horizontalItemSpacing * CGFloat(max(count - 1, 0))
            let slotWidth = max(1, (geo.size.width - totalSpacing) / CGFloat(count))
            let step = slotWidth + horizontalItemSpacing
            let visualIndex = layoutDirection == .rightToLeft
                ? (CGFloat(count - 1) - activeFractionalIndex)
                : activeFractionalIndex
            let centerX = slotWidth / 2 + visualIndex * step

            Capsule(style: .continuous)
                .fill(highlightFillColor)
                .frame(width: slotWidth, height: geo.size.height)
                .scaleEffect(isDragging && !reduceMotion ? 1.04 : 1.0)
                .position(x: centerX, y: geo.size.height / 2)
                .animation(
                    isDragging || reduceMotion
                        ? nil
                        : .spring(response: 0.30, dampingFraction: 0.80),
                    value: activeFractionalIndex
                )
                .animation(
                    reduceMotion ? nil : .spring(response: 0.22, dampingFraction: 0.78),
                    value: isDragging
                )
                .onAppear {
                    trackSize = geo.size
                }
                .onChange(of: geo.size) { _, newSize in
                    trackSize = newSize
                }
        }
        .allowsHitTesting(false)
    }

    private var verticalSelectionPill: some View {
        GeometryReader { geo in
            let count = max(tabs.count, 1)
            let totalSpacing = verticalItemSpacing * CGFloat(max(count - 1, 0))
            let slotHeight = max(1, (geo.size.height - totalSpacing) / CGFloat(count))
            let step = slotHeight + verticalItemSpacing
            let centerY = slotHeight / 2 + activeFractionalIndex * step

            Capsule(style: .continuous)
                .fill(highlightFillColor)
                .frame(width: geo.size.width, height: slotHeight)
                .scaleEffect(isDragging && !reduceMotion ? 1.04 : 1.0)
                .position(x: geo.size.width / 2, y: centerY)
                .animation(
                    isDragging || reduceMotion
                        ? nil
                        : .spring(response: 0.30, dampingFraction: 0.80),
                    value: activeFractionalIndex
                )
                .animation(
                    reduceMotion ? nil : .spring(response: 0.22, dampingFraction: 0.78),
                    value: isDragging
                )
                .onAppear {
                    trackSize = geo.size
                }
                .onChange(of: geo.size) { _, newSize in
                    trackSize = newSize
                }
        }
        .allowsHitTesting(false)
    }

    // MARK: - Gesto de Arraste Contínuo (Drag-to-Scrub)

    private var scrubGesture: some Gesture {
        DragGesture(minimumDistance: 6, coordinateSpace: .local)
            .onChanged { value in
                guard let fraction = fractionalIndex(for: value.location) else { return }
                let targetTab = tab(forFraction: fraction)

                if !isDragging {
                    isDragging = true
                }
                dragFractionIndex = fraction

                if hoveredTab != targetTab {
                    let shouldFireHaptic = hoveredTab != nil || targetTab != selectedTab
                    hoveredTab = targetTab
                    if shouldFireHaptic {
                        triggerSelectionHaptic()
                    }
                }
            }
            .onEnded { value in
                let targetTab: CampusTab
                if let fraction = fractionalIndex(for: value.location) {
                    targetTab = tab(forFraction: fraction)
                } else {
                    targetTab = hoveredTab ?? selectedTab
                }

                isDragging = false
                dragFractionIndex = nil
                hoveredTab = nil
                selectTab(targetTab)
            }
    }

    private func fractionalIndex(for location: CGPoint) -> CGFloat? {
        let count = tabs.count
        guard count > 0 else { return nil }
        let maxIndex = CGFloat(count - 1)

        if axis == .vertical {
            let height = trackSize.height
            guard height > 0 else { return nil }
            let totalSpacing = verticalItemSpacing * maxIndex
            let slotHeight = max(1, (height - totalSpacing) / CGFloat(count))
            let step = slotHeight + verticalItemSpacing
            let raw = (location.y - slotHeight / 2) / step
            return min(max(raw, 0), maxIndex)
        } else {
            let width = trackSize.width
            guard width > 0 else { return nil }
            let totalSpacing = horizontalItemSpacing * maxIndex
            let slotWidth = max(1, (width - totalSpacing) / CGFloat(count))
            let step = slotWidth + horizontalItemSpacing
            let rawFromLeft = (location.x - slotWidth / 2) / step
            let clampedFromLeft = min(max(rawFromLeft, 0), maxIndex)
            return layoutDirection == .rightToLeft
                ? (maxIndex - clampedFromLeft)
                : clampedFromLeft
        }
    }

    private func tab(forFraction fraction: CGFloat) -> CampusTab {
        let index = min(max(Int(fraction.rounded()), 0), max(tabs.count - 1, 0))
        return tabs[index]
    }

    private func triggerSelectionHaptic() {
        #if os(iOS)
        UISelectionFeedbackGenerator().selectionChanged()
        #endif
    }

    // MARK: - Item de Aba

    private func tabItemButton(for tab: CampusTab) -> some View {
        let isDisplayed = displayedTab == tab
        let isSelected = selectedTab == tab
        return Button {
            selectTab(tab)
        } label: {
            VStack(spacing: 2) {
                if tab == .profile {
                    profileAvatarBadge(isSelected: isDisplayed)
                } else {
                    Image(systemName: isDisplayed ? tab.selectedSystemImage : tab.systemImage)
                        .font(CampusTheme.iconFont(size: 17, weight: isDisplayed ? .semibold : .medium))
                        .scaleEffect(isDisplayed && !reduceMotion ? 1.08 : 1.0)
                        .animation(reduceMotion ? nil : .spring(response: 0.30, dampingFraction: 0.80), value: isDisplayed)
                }

                Text(tab.title)
                    .font(CampusTheme.font(size: 10, weight: isDisplayed ? .bold : .medium))
                    .lineLimit(1)
                    .minimumScaleFactor(0.70)
                    .allowsTightening(true)
                    .padding(.horizontal, 2)
            }
            .foregroundStyle(foregroundColor(isSelected: isDisplayed))
            .frame(maxWidth: .infinity, minHeight: minTouch, maxHeight: .infinity)
            .contentShape(Capsule(style: .continuous))
        }
        .buttonStyle(.plain)
        .campusHoverLift()
        .guidedTourTarget(.tab(tab))
        .accessibilityLabel(accessibilityLabel(for: tab))
        .accessibilityAddTraits(isSelected ? [.isSelected] : [])
    }

    private func accessibilityLabel(for tab: CampusTab) -> String {
        guard tab == .profile else { return tab.title }
        if hasProfileUpdateBadge {
            return "\(tab.title), nova atualização disponível"
        }
        if hasProfileSurveysBadge {
            return "\(tab.title), pesquisa da comunidade pendente"
        }
        return tab.title
    }

    @ViewBuilder
    private func profileAvatarBadge(isSelected: Bool) -> some View {
        let initials = Self.extractInitials(from: studentName)
        let fg = foregroundColor(isSelected: isSelected)
        let showBadgeDot = hasProfileUpdateBadge || hasProfileSurveysBadge
        let dotColor = hasProfileUpdateBadge ? accent : CampusSemanticColors.success(for: colorScheme)

        ZStack(alignment: .topTrailing) {
            if initials.isEmpty {
                Image(systemName: isSelected ? "person.crop.circle.fill" : "person.crop.circle")
                    .font(CampusTheme.iconFont(size: 18, weight: isSelected ? .semibold : .medium))
            } else {
                ZStack {
                    Circle()
                        .fill(
                            isSelected
                                ? activeAccentColor.primary(for: colorScheme).opacity(0.18)
                                : activeAccentColor.surface2(for: colorScheme)
                        )
                    Circle()
                        .strokeBorder(
                            isSelected
                                ? fg
                                : CampusTheme.mutedText(for: colorScheme, highContrast: highContrast).opacity(0.45),
                            lineWidth: isSelected ? 1.8 : 1.0
                        )
                    Text(initials)
                        .font(CampusTheme.font(size: 9.5, weight: .bold))
                        .foregroundStyle(fg)
                }
                .frame(width: 22, height: 22)
            }

            if showBadgeDot {
                Circle()
                    .fill(dotColor)
                    .frame(width: 8, height: 8)
                    .overlay(
                        Circle()
                            .strokeBorder(
                                activeAccentColor.surface1(for: colorScheme),
                                lineWidth: 1.5
                            )
                    )
                    .offset(x: 3, y: -2)
                    .accessibilityHidden(true)
            }
        }
    }

    private static func extractInitials(from rawName: String) -> String {
        let parts = rawName
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .split(whereSeparator: { $0.isWhitespace })
        guard let first = parts.first else { return "" }
        if parts.count == 1 {
            return String(first.prefix(2)).uppercased()
        }
        guard let last = parts.last, let f = first.first, let l = last.first else {
            return String(first.prefix(2)).uppercased()
        }
        return "\(f)\(l)".uppercased()
    }

    private var highlightFillColor: Color {
        if highContrast {
            return accent
        }
        return activeAccentColor.surface2(for: colorScheme)
    }

    private func foregroundColor(isSelected: Bool) -> Color {
        if isSelected {
            if highContrast {
                return onPrimary
            }
            return colorScheme == .dark ? activeAccentColor.highlight(for: .dark) : accent
        }
        return CampusTheme.secondaryText(for: colorScheme, highContrast: highContrast)
    }

    private func selectTab(_ tab: CampusTab) {
        if tab == .campus {
            onBeforeSelectMap?()
        }
        if reduceMotion {
            selectedTab = tab
        } else {
            withAnimation(.spring(response: 0.30, dampingFraction: 0.80)) {
                selectedTab = tab
            }
        }
    }
}

private struct FloatingBarGlassSurface<S: InsettableShape>: ViewModifier {
    let shape: S
    let highContrast: Bool

    @Environment(\.colorScheme) private var colorScheme
    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?

    private var activeAccentColor: CampusAccentColor {
        appearance?.accentColor ?? .red
    }

    @ViewBuilder
    func body(content: Content) -> some View {
        if highContrast {
            content
                .background(shape.fill(CampusTheme.cardBackground(for: colorScheme, highContrast: true, accent: activeAccentColor)))
                .overlay(shape.strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: true), lineWidth: 2))
        } else {
            #if compiler(>=6.2)
            if #available(iOS 26.0, *) {
                content
                    .background(
                        shape.fill(activeAccentColor.surface1(for: colorScheme).opacity(0.92))
                    )
                    .glassEffect(.regular.interactive(), in: shape)
            } else {
                fallbackSurface(content: content)
            }
            #else
            fallbackSurface(content: content)
            #endif
        }
    }

    private func fallbackSurface(content: Content) -> some View {
        content
            .background(
                shape.fill(activeAccentColor.surface1(for: colorScheme).opacity(0.96))
            )
            .overlay(
                shape.strokeBorder(
                    CampusTheme.cardBorder(for: colorScheme, highContrast: false),
                    lineWidth: 1
                )
            )
            .shadow(color: CampusTheme.cardShadow(for: colorScheme), radius: 10, x: 0, y: 4)
    }
}

#Preview("FloatingCampusTabBarView - Horizontal") {
    ZStack(alignment: .bottom) {
        LiquidGlassBackdrop(accent: .red, highContrast: false)
        FloatingCampusTabBarView(
            selectedTab: .constant(.today),
            accent: CampusAccentColor.red.primary(for: .light),
            studentName: "Ana Carolina"
        )
        .padding(.horizontal, 16)
        .padding(.bottom, 8)
    }
}

#Preview("FloatingCampusTabBarView - Vertical") {
    ZStack(alignment: .leading) {
        LiquidGlassBackdrop(accent: .red, highContrast: false)
        FloatingCampusTabBarView(
            selectedTab: .constant(.today),
            accent: CampusAccentColor.red.primary(for: .light),
            studentName: "Ana Carolina",
            axis: .vertical
        )
        .padding(.leading, 12)
    }
}
