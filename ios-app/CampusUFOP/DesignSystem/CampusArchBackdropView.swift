import SwiftUI

// MARK: - Editorial Concentric Architectural Arch Backdrop & Brand Medallion (#04 & #10)

/// Fundo editorial minimalista com arcos arquitetônicos concêntricos sutis que
/// desaparecem suavemente acima dos botões inferiores.
public struct CampusArchBackdropView: View, Animatable {
    public let accent: CampusAccentColor
    public let highContrast: Bool
    public var revealProgress: CGFloat

    public var animatableData: CGFloat {
        get { revealProgress }
        set { revealProgress = newValue }
    }

    @Environment(\.colorScheme) private var colorScheme

    public init(
        accent: CampusAccentColor = .red,
        highContrast: Bool = false,
        revealProgress: CGFloat = 1.0
    ) {
        self.accent = accent
        self.highContrast = highContrast
        self.revealProgress = revealProgress
    }

    public var body: some View {
        let baseBackground = CampusTheme.appBackground(
            for: colorScheme,
            highContrast: highContrast,
            accent: accent
        )
        let strokeBase = colorScheme == .dark
            ? accent.highlight(for: .dark)
            : accent.primary(for: .light)

        ZStack {
            baseBackground
                .ignoresSafeArea()

            if !highContrast {
                RadialGradient(
                    colors: [
                        accent.primary(for: colorScheme).opacity(colorScheme == .dark ? 0.14 : 0.055),
                        Color.clear
                    ],
                    center: UnitPoint(x: 0.5, y: 0.34),
                    startRadius: 12,
                    endRadius: 280
                )
                .ignoresSafeArea()

                Canvas { context, size in
                    let centerX = size.width * 0.5
                    let archSpringY = size.height * 0.34
                    let baseHalfWidth = min(size.width * 0.44, 210)
                    let bottomY = size.height * 0.80

                    let rings: [(scale: CGFloat, lineWidth: CGFloat, opacity: Double)] = [
                        (1.00, 1.0, colorScheme == .dark ? 0.13 : 0.095),
                        (0.84, 0.9, colorScheme == .dark ? 0.10 : 0.075),
                        (0.68, 0.75, colorScheme == .dark ? 0.07 : 0.05)
                    ]

                    let clampedReveal = min(max(revealProgress, 0.0), 1.0)
                    for (idx, ring) in rings.enumerated() {
                        let ringDelay = CGFloat(idx) * 0.08
                        let ringProgress = min(max((clampedReveal - ringDelay) / max(0.01, 1.0 - ringDelay), 0.0), 1.0)
                        guard ringProgress > 0.001 else { continue }
                        let radius = baseHalfWidth * ring.scale
                        var archPath = Path()
                        archPath.move(to: CGPoint(x: centerX - radius, y: bottomY))
                        archPath.addLine(to: CGPoint(x: centerX - radius, y: archSpringY))
                        archPath.addArc(
                            center: CGPoint(x: centerX, y: archSpringY),
                            radius: radius,
                            startAngle: .degrees(180),
                            endAngle: .degrees(0),
                            clockwise: false
                        )
                        archPath.addLine(to: CGPoint(x: centerX + radius, y: bottomY))

                        let drawnPath = ringProgress >= 0.999 ? archPath : archPath.trimmedPath(from: 0, to: ringProgress)
                        context.stroke(
                            drawnPath,
                            with: .color(strokeBase.opacity(ring.opacity)),
                            style: StrokeStyle(lineWidth: ring.lineWidth, lineCap: .round)
                        )
                    }

                    // Pilares sutis nas laterais do arco externo para moldura editorial
                    let outerRadius = baseHalfWidth
                    let sideY = archSpringY + 26
                    var leftTick = Path()
                    leftTick.move(to: CGPoint(x: centerX - outerRadius - 14, y: sideY))
                    leftTick.addLine(to: CGPoint(x: centerX - outerRadius, y: sideY))

                    var rightTick = Path()
                    rightTick.move(to: CGPoint(x: centerX + outerRadius, y: sideY))
                    rightTick.addLine(to: CGPoint(x: centerX + outerRadius + 14, y: sideY))

                    let tickColor = strokeBase.opacity(colorScheme == .dark ? 0.09 : 0.065)
                    context.stroke(leftTick, with: .color(tickColor), lineWidth: 0.8)
                    context.stroke(rightTick, with: .color(tickColor), lineWidth: 0.8)
                }
                .mask(
                    LinearGradient(
                        stops: [
                            .init(color: .white.opacity(0.65), location: 0.0),
                            .init(color: .white, location: 0.18),
                            .init(color: .white, location: 0.56),
                            .init(color: .clear, location: 0.78),
                            .init(color: .clear, location: 1.0)
                        ],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )
                .ignoresSafeArea()
            }
        }
        .accessibilityHidden(true)
    }
}

/// Medalhão vinho arredondado com o emblema vetorial em arco do Vida Acadêmica.
public struct CampusBrandEmblemMark: View {
    public let size: CGFloat
    public let accent: CampusAccentColor
    public let highContrast: Bool

    @Environment(\.colorScheme) private var colorScheme

    public init(
        size: CGFloat = 86,
        accent: CampusAccentColor = .red,
        highContrast: Bool = false
    ) {
        self.size = size
        self.accent = accent
        self.highContrast = highContrast
    }

    public var body: some View {
        let cornerRadius = size * 0.27
        let haloSize = size + 14
        let haloRadius = cornerRadius + 6
        let topColor: Color = {
            if accent == .red {
                return colorScheme == .dark ? Color(hex: 0xA82E42) : Color(hex: 0x921E36)
            }
            return accent.primary(for: colorScheme)
        }()
        let bottomColor: Color = {
            if accent == .red {
                return colorScheme == .dark ? Color(hex: 0x741728) : Color(hex: 0x671123)
            }
            return accent.primary(for: colorScheme).opacity(0.86)
        }()
        let emblemForeground: Color = accent == .red
            ? Color(hex: 0xFAF9F7)
            : accent.onPrimary(for: colorScheme)

        ZStack {
            if !highContrast {
                RoundedRectangle(cornerRadius: haloRadius, style: .continuous)
                    .fill(
                        accent.primary(for: colorScheme).opacity(colorScheme == .dark ? 0.14 : 0.08)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: haloRadius, style: .continuous)
                            .strokeBorder(
                                accent.primary(for: colorScheme).opacity(colorScheme == .dark ? 0.22 : 0.12),
                                lineWidth: 1
                            )
                    )
                    .frame(width: haloSize, height: haloSize)
            }

            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                .fill(
                    LinearGradient(
                        colors: [topColor, bottomColor],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
                .overlay(
                    RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                        .strokeBorder(
                            highContrast
                                ? CampusTheme.cardBorder(for: colorScheme, highContrast: true)
                                : Color.white.opacity(colorScheme == .dark ? 0.14 : 0.20),
                            lineWidth: highContrast ? 2 : 1
                        )
                )
                .frame(width: size, height: size)
                .shadow(
                    color: highContrast
                        ? .clear
                        : topColor.opacity(colorScheme == .dark ? 0.36 : 0.26),
                    radius: 16,
                    x: 0,
                    y: 8
                )

            CampusArchEmblemGlyph(foreground: emblemForeground)
                .frame(width: size * 0.50, height: size * 0.56)
        }
        .accessibilityHidden(true)
    }
}

private struct CampusArchEmblemGlyph: View {
    let foreground: Color

    var body: some View {
        Canvas { context, size in
            let w = size.width
            let h = size.height
            let legWidth = w * 0.31
            let innerTopY = h * 0.32
            let archStartY = h * 0.42
            let outerBottomCut = h * 0.09

            // Trave superior interna (dobra em profundidade do arco)
            var bridgePath = Path()
            bridgePath.move(to: CGPoint(x: legWidth * 0.85, y: h * 0.06))
            bridgePath.addLine(to: CGPoint(x: w * 0.62, y: h * 0.06))
            bridgePath.addLine(to: CGPoint(x: w - legWidth * 0.72, y: innerTopY))
            bridgePath.addLine(to: CGPoint(x: legWidth * 0.85, y: innerTopY))
            bridgePath.closeSubpath()
            context.fill(bridgePath, with: .color(foreground.opacity(0.76)))

            // Pilar direito + curvatura superior
            var rightPath = Path()
            rightPath.move(to: CGPoint(x: w * 0.48, y: 0))
            rightPath.addCurve(
                to: CGPoint(x: w, y: archStartY),
                control1: CGPoint(x: w * 0.80, y: 0),
                control2: CGPoint(x: w, y: h * 0.17)
            )
            rightPath.addLine(to: CGPoint(x: w, y: h - 2))
            rightPath.addQuadCurve(
                to: CGPoint(x: w - legWidth * 0.22, y: h - outerBottomCut * 0.15),
                control: CGPoint(x: w, y: h)
            )
            rightPath.addLine(to: CGPoint(x: w - legWidth, y: h - outerBottomCut * 1.45))
            rightPath.addLine(to: CGPoint(x: w - legWidth, y: innerTopY))
            rightPath.addCurve(
                to: CGPoint(x: w * 0.46, y: h * 0.14),
                control1: CGPoint(x: w - legWidth, y: h * 0.20),
                control2: CGPoint(x: w * 0.64, y: h * 0.14)
            )
            rightPath.closeSubpath()
            context.fill(rightPath, with: .color(foreground.opacity(0.92)))

            // Pilar esquerdo frontal em destaque
            var leftPath = Path()
            leftPath.move(to: CGPoint(x: w * 0.50, y: 0))
            leftPath.addCurve(
                to: CGPoint(x: 0, y: archStartY),
                control1: CGPoint(x: w * 0.18, y: 0),
                control2: CGPoint(x: 0, y: h * 0.17)
            )
            leftPath.addLine(to: CGPoint(x: 0, y: h - 2))
            leftPath.addQuadCurve(
                to: CGPoint(x: legWidth * 0.22, y: h - outerBottomCut * 0.15),
                control: CGPoint(x: 0, y: h)
            )
            leftPath.addLine(to: CGPoint(x: legWidth, y: h - outerBottomCut * 1.45))
            leftPath.addLine(to: CGPoint(x: legWidth, y: innerTopY))
            leftPath.addCurve(
                to: CGPoint(x: w * 0.50, y: 0),
                control1: CGPoint(x: legWidth, y: h * 0.14),
                control2: CGPoint(x: w * 0.34, y: 0)
            )
            leftPath.closeSubpath()
            context.fill(leftPath, with: .color(foreground))
        }
    }
}

/// Camada rápida e não bloqueante de transição de abertura (Cold Start — #10).
public struct CampusBrandedLaunchOverlayView: View {
    public let accent: CampusAccentColor
    public let highContrast: Bool

    public init(accent: CampusAccentColor = .red, highContrast: Bool = false) {
        self.accent = accent
        self.highContrast = highContrast
    }

    public var body: some View {
        ZStack {
            CampusArchBackdropView(accent: accent, highContrast: highContrast)
            CampusBrandEmblemMark(size: 92, accent: accent, highContrast: highContrast)
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}
