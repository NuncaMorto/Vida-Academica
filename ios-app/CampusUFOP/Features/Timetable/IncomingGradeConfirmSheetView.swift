import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

// MARK: - Friend Avatar Helper & Incoming .ufopgrade Confirmation Sheet

internal struct FriendAvatarCircleView: View {
    let name: String
    let avatarBase64: String?
    let size: CGFloat
    let accent: Color
    let onAccent: Color

    private var initials: String {
        let parts = name
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .split(separator: " ")
            .prefix(2)
            .compactMap(\.first)
            .map { String($0).uppercased() }
            .joined()
        return parts.isEmpty ? "UF" : parts
    }

    #if canImport(UIKit)
    private var decodedImage: UIImage? {
        guard let raw = avatarBase64?.trimmingCharacters(in: .whitespacesAndNewlines),
              !raw.isEmpty else {
            return nil
        }
        let cleanBase64: String
        if let range = raw.range(of: "base64,") {
            cleanBase64 = String(raw[range.upperBound...])
        } else {
            cleanBase64 = raw
        }
        guard let data = Data(base64Encoded: cleanBase64, options: .ignoreUnknownCharacters) else {
            return nil
        }
        return UIImage(data: data)
    }
    #endif

    var body: some View {
        ZStack {
            #if canImport(UIKit)
            if let uiImage = decodedImage {
                Image(uiImage: uiImage)
                    .resizable()
                    .scaledToFill()
                    .frame(width: size, height: size)
                    .clipShape(Circle())
            } else {
                fallbackCircle
            }
            #else
            fallbackCircle
            #endif
        }
        .frame(width: size, height: size)
        .overlay(
            Circle()
                .strokeBorder(accent.opacity(0.35), lineWidth: 1.5)
        )
        .accessibilityHidden(true)
    }

    private var fallbackCircle: some View {
        Circle()
            .fill(accent)
            .frame(width: size, height: size)
            .overlay {
                Text(initials)
                    .font(CampusTheme.font(size: max(12, size * 0.36), weight: .bold))
                    .foregroundStyle(onAccent)
            }
    }
}

public struct IncomingGradeConfirmSheetView: View {
    public let preview: IncomingGradePreview
    public let confirmButtonTitle: String
    public let onConfirm: () -> Void
    public let onCancel: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    public init(
        preview: IncomingGradePreview,
        confirmButtonTitle: String = "Importar grade de amigo",
        onConfirm: @escaping () -> Void,
        onCancel: @escaping () -> Void
    ) {
        self.preview = preview
        self.confirmButtonTitle = confirmButtonTitle
        self.onConfirm = onConfirm
        self.onCancel = onCancel
    }

    public var body: some View {
        let accent = appearance?.accentColor ?? .red
        let primary = accent.primary(for: colorScheme)
        let onPrimary = accent.onPrimary(for: colorScheme)
        let hc = appearance?.accessibility.highContrastMode ?? false
        let minTouch = max(CampusLimits.minTouchTarget, appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget)

        CampusSheetScaffold(
            title: "Confirmar importação",
            subtitle: "Grade compartilhada · \(preview.semester)",
            onClose: onCancel
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    friendIdentityCard(accent: accent, primary: primary, onPrimary: onPrimary, hc: hc)
                    metricsRow(accent: accent, primary: primary, hc: hc)
                    infoNoticeCard(accent: accent, primary: primary, hc: hc)
                }
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.sm)
                .padding(.bottom, CampusSpacing.lg)
            }
        } footer: {
            VStack(spacing: CampusSpacing.sm + 2) {
                LiquidGlassPrimaryButton(
                    tint: primary,
                    foreground: onPrimary,
                    minHeight: minTouch
                ) {
                    onConfirm()
                } label: {
                    Text(confirmButtonTitle)
                        .font(CampusTheme.font(size: 15, weight: .bold))
                }

                Button {
                    onCancel()
                } label: {
                    Text("Cancelar")
                        .font(CampusTheme.font(size: 14, weight: .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))
                        .frame(maxWidth: .infinity, minHeight: minTouch)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(accent.surface2(for: colorScheme))
                        )
                }
                .buttonStyle(.plain)
            }
        }
        .preferredColorScheme(appearance?.resolvedColorScheme)
    }

    private func friendIdentityCard(accent: CampusAccentColor, primary: Color, onPrimary: Color, hc: Bool) -> some View {
        HStack(spacing: 14) {
            FriendAvatarCircleView(
                name: preview.friendName,
                avatarBase64: preview.avatarBase64,
                size: 56,
                accent: primary,
                onAccent: onPrimary
            )

            VStack(alignment: .leading, spacing: 4) {
                Text(preview.friendName)
                    .font(CampusTheme.font(size: 18, weight: .semibold))
                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))
                    .lineLimit(2)

                if !preview.courseName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    Text(preview.courseName)
                        .font(CampusTheme.font(size: 13, weight: .medium))
                        .foregroundStyle(accent.highlight(for: colorScheme))
                        .lineLimit(2)
                }

                Text("\(preview.semester) · \(preview.sourceLabel)")
                    .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .lineLimit(1)
            }

            Spacer(minLength: 0)
        }
        .padding(CampusSpacing.lg)
        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)
    }

    private func metricsRow(accent: CampusAccentColor, primary: Color, hc: Bool) -> some View {
        HStack(spacing: CampusSpacing.md) {
            statTile(
                value: "\(preview.courseCount)",
                label: preview.courseCount == 1 ? "Disciplina" : "Disciplinas",
                icon: "book.closed",
                accent: accent,
                hc: hc
            )
            statTile(
                value: "\(preview.slotCount)",
                label: preview.slotCount == 1 ? "Horário" : "Horários",
                icon: "clock",
                accent: accent,
                hc: hc
            )
        }
    }

    private func statTile(value: String, label: String, icon: String, accent: CampusAccentColor, hc: Bool) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                Image(systemName: icon)
                    .font(CampusTheme.iconFont(size: 13, weight: .regular))
                    .foregroundStyle(accent.highlight(for: colorScheme))
                    .accessibilityHidden(true)
                Text(label)
                    .font(CampusTheme.font(size: 12, weight: .medium))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
            }

            Text(value)
                .font(CampusTheme.tabularFont(size: 24, weight: .bold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(CampusSpacing.lg)
        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)
    }

    private func infoNoticeCard(accent: CampusAccentColor, primary: Color, hc: Bool) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "checkmark.shield")
                .font(CampusTheme.iconFont(size: 16, weight: .regular))
                .foregroundStyle(accent.highlight(for: colorScheme))
                .padding(.top, 1)
                .accessibilityHidden(true)

            Text("A grade deste amigo ficará salva de forma independente no seu aparelho, sem alterar suas próprias disciplinas, faltas ou agenda.")
                .font(CampusTheme.font(size: 13))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(CampusSpacing.lg)
        .frame(maxWidth: .infinity, alignment: .leading)
        .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)
    }
}
