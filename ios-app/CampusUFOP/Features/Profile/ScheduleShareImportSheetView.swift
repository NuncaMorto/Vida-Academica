import SwiftUI
import UniformTypeIdentifiers

// MARK: - Schedule Share & Import Sheet (.ufopgrade / QR UFOPG1)

public struct ScheduleShareImportSheetView: View {
    @Bindable public var store: CampusStore
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    @State private var exportedJson: String = ""
    @State private var importJson: String = ""
    @State private var showManualPasteBox: Bool = false
    @State private var statusBanner: String?
    @State private var errorBanner: String?
    @State private var showFileImporter: Bool = false
    @State private var showFileExporter: Bool = false
    @State private var qrSheetMode: GradeQrMode?
    @State private var pendingIncomingPreview: IncomingGradePreview?

    public init(store: CampusStore, onClose: @escaping () -> Void) {
        self.store = store
        self.onClose = onClose
    }

    private var studentDisplayName: String {
        let trimmed = store.studentProfile.fullName.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? "Estudante UFOP" : trimmed
    }

    private var suggestedFilename: String {
        UfopGradeCodec.suggestedFilename(forStudentName: studentDisplayName)
    }

    private var currentBundleJson: String {
        store.exportMyGradeBundleJson(semester: store.selectedSemesterFilter)
    }

    public var body: some View {
        let accent = appearance?.accentColor ?? .green
        let hc = appearance?.accessibility.highContrastMode ?? false
        let primary = accent.primary(for: colorScheme)
        let onPrimary = accent.onPrimary(for: colorScheme)
        let minTouch = max(48, appearance?.accessibility.minTouchHeight ?? 48)
        let bundleJson = currentBundleJson

        ZStack {
            LiquidGlassBackdrop(accent: accent, highContrast: hc)

            VStack(spacing: 0) {
                HStack {
                    Text("Compartilhar Grade")
                        .font(CampusTheme.font(size: 22, weight: .bold))
                    Spacer()
                    Button {
                        onClose()
                    } label: {
                        Image(systemName: "xmark")
                            .font(CampusTheme.iconFont(size: 14, weight: .bold))
                            .frame(width: 38, height: 38)
                            .liquidGlassCapsule(selected: false, accent: primary, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                }
                .padding(.horizontal, 20)
                .padding(.top, 16)
                .padding(.bottom, 10)

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 14) {
                        if let statusBanner {
                            Text(statusBanner)
                                .font(CampusTheme.font(size: 12, weight: .bold))
                                .foregroundStyle(CampusTheme.accessibleTextColor(primary, scheme: colorScheme))
                                .padding(12)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .liquidGlassCard(cornerRadius: 12, tint: primary, highContrast: hc)
                        }

                        if let errorBanner {
                            let errorTone = CampusSemanticColors.destructive(for: colorScheme)
                            Text(errorBanner)
                                .font(CampusTheme.font(size: 12, weight: .bold))
                                .foregroundStyle(errorTone)
                                .padding(12)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .liquidGlassCard(cornerRadius: 12, tint: errorTone, highContrast: hc)
                        }

                        VStack(alignment: .leading, spacing: 12) {
                            VStack(alignment: .leading, spacing: 3) {
                                Text("Enviar minha grade")
                                    .font(CampusTheme.font(size: 15, weight: .bold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                Text("Semestre \(store.selectedSemesterFilter) · compatível com iOS e Android")
                                    .font(CampusTheme.font(size: 12))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            }

                            HStack(spacing: 10) {
                                Button {
                                    qrSheetMode = .myQr
                                } label: {
                                    shareActionTile(
                                        icon: "qrcode",
                                        title: "QR Code",
                                        accent: primary,
                                        highContrast: hc,
                                        emphasized: true,
                                        onPrimary: onPrimary
                                    )
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                                .accessibilityLabel("Mostrar QR Code da minha grade")

                                ShareLink(
                                    item: UfopGradeTransferable(
                                        jsonPayload: bundleJson,
                                        suggestedFilename: suggestedFilename,
                                        displayTitle: "Grade de \(studentDisplayName) · \(store.selectedSemesterFilter)"
                                    ),
                                    preview: SharePreview(
                                        suggestedFilename,
                                        icon: Image(systemName: "calendar.badge.plus")
                                    )
                                ) {
                                    shareActionTile(
                                        icon: "square.and.arrow.up",
                                        title: "Arquivo",
                                        accent: primary,
                                        highContrast: hc,
                                        emphasized: false,
                                        onPrimary: onPrimary
                                    )
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                                .accessibilityLabel("Enviar arquivo da grade")

                                Button {
                                    exportedJson = bundleJson
                                    UIPasteboard.general.string = exportedJson
                                    errorBanner = nil
                                    statusBanner = "Código da grade copiado para a área de transferência!"
                                } label: {
                                    shareActionTile(
                                        icon: "doc.on.doc",
                                        title: "Copiar",
                                        accent: primary,
                                        highContrast: hc,
                                        emphasized: false,
                                        onPrimary: onPrimary
                                    )
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                                .accessibilityLabel("Copiar código da grade")
                            }
                        }
                        .padding(14)
                        .liquidGlassCard(cornerRadius: CampusRadius.card, tint: primary, highContrast: hc)

                        VStack(alignment: .leading, spacing: 12) {
                            VStack(alignment: .leading, spacing: 3) {
                                Text("Importar de amigo")
                                    .font(CampusTheme.font(size: 15, weight: .bold))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                Text("Leia um QR Code, selecione um arquivo ou cole o código recebido.")
                                    .font(CampusTheme.font(size: 12))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            }

                            HStack(spacing: 10) {
                                Button {
                                    qrSheetMode = .scanQr
                                } label: {
                                    shareActionTile(
                                        icon: "qrcode.viewfinder",
                                        title: "Ler QR",
                                        accent: primary,
                                        highContrast: hc,
                                        emphasized: true,
                                        onPrimary: onPrimary
                                    )
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                                .accessibilityLabel("Ler QR Code de amigo")

                                Button {
                                    showFileImporter = true
                                } label: {
                                    shareActionTile(
                                        icon: "folder",
                                        title: "Arquivo",
                                        accent: primary,
                                        highContrast: hc,
                                        emphasized: false,
                                        onPrimary: onPrimary
                                    )
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                                .accessibilityLabel("Importar arquivo de grade")

                                Button {
                                    let pasted = UIPasteboard.general.string?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                                    if !pasted.isEmpty {
                                        importJson = pasted
                                        handlePreviewFromInput(pasted, sourceLabel: "Área de transferência")
                                    } else {
                                        withAnimation(.snappy) {
                                            showManualPasteBox = true
                                        }
                                        statusBanner = nil
                                        errorBanner = "Área de transferência vazia. Cole o código manualmente abaixo."
                                    }
                                } label: {
                                    shareActionTile(
                                        icon: "doc.on.clipboard",
                                        title: "Colar",
                                        accent: primary,
                                        highContrast: hc,
                                        emphasized: false,
                                        onPrimary: onPrimary
                                    )
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                                .accessibilityLabel("Colar código da grade da área de transferência")
                            }

                            if showManualPasteBox {
                                VStack(alignment: .leading, spacing: 8) {
                                    TextEditor(text: $importJson)
                                        .font(CampusTheme.tabularFont(size: 12, weight: .regular))
                                        .scrollContentBackground(.hidden)
                                        .frame(minHeight: 96)
                                        .padding(10)
                                        .background(
                                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                                .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc))
                                        )
                                        .accessibilityLabel("Código da grade para importar")

                                    HStack(spacing: 8) {
                                        Button {
                                            handlePreviewFromInput(importJson, sourceLabel: "Texto colado")
                                        } label: {
                                            Label("Importar amigo", systemImage: "person.badge.plus")
                                                .font(CampusTheme.font(size: 12.5, weight: .bold))
                                                .foregroundStyle(onPrimary)
                                                .frame(maxWidth: .infinity, minHeight: 40)
                                                .background(
                                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                                        .fill(primary)
                                                )
                                        }
                                        .buttonStyle(.plain)
                                        .minimumTouchTarget(minTouch)

                                        Button {
                                            let count = store.importSchedulePayload(json: importJson)
                                            if count > 0 {
                                                errorBanner = nil
                                                statusBanner = count == 1
                                                    ? "1 disciplina importada na sua grade!"
                                                    : "\(count) disciplinas importadas na sua grade!"
                                            } else {
                                                statusBanner = nil
                                                errorBanner = "Conteúdo inválido ou vazio."
                                            }
                                        } label: {
                                            Text("Mesclar na minha")
                                                .font(CampusTheme.font(size: 12.5, weight: .bold))
                                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                                .frame(maxWidth: .infinity, minHeight: 40)
                                                .background(
                                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                                        .fill(CampusTheme.secondarySurface(for: colorScheme, highContrast: hc))
                                                )
                                                .overlay(
                                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                                        .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: hc), lineWidth: hc ? 1.5 : 1)
                                                )
                                        }
                                        .buttonStyle(.plain)
                                        .minimumTouchTarget(minTouch)
                                    }
                                }
                            } else {
                                Button {
                                    withAnimation(.snappy) {
                                        showManualPasteBox = true
                                    }
                                } label: {
                                    Text("Colar código manualmente ou mesclar na minha grade")
                                        .font(CampusTheme.font(size: 12, weight: .semibold))
                                        .foregroundStyle(CampusTheme.accessibleTextColor(primary, scheme: colorScheme))
                                        .frame(maxWidth: .infinity, minHeight: 34)
                                }
                                .buttonStyle(.plain)
                                .minimumTouchTarget(minTouch)
                            }
                        }
                        .padding(14)
                        .liquidGlassCard(cornerRadius: CampusRadius.card, tint: primary, highContrast: hc)
                    }
                    .padding(.horizontal, 20)
                    .padding(.bottom, 28)
                }
            }
        }
        .fileExporter(
            isPresented: $showFileExporter,
            document: UfopTextDocument(text: exportedJson),
            contentType: .ufopGrade,
            defaultFilename: suggestedFilename
        ) { result in
            if case .success = result {
                errorBanner = nil
                statusBanner = "Arquivo \(suggestedFilename) exportado!"
            }
        }
        .fileImporter(
            isPresented: $showFileImporter,
            allowedContentTypes: [.ufopGrade, .json, .plainText, .data],
            allowsMultipleSelection: false
        ) { result in
            handleFileImport(result)
        }
        .sheet(item: $qrSheetMode) { mode in
            GradeQrCodeSheetView(
                myBundleJson: bundleJson,
                studentDisplayName: studentDisplayName,
                semesterLabel: store.selectedSemesterFilter,
                initialMode: mode,
                onScannedPreview: { preview in
                    qrSheetMode = nil
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                        pendingIncomingPreview = preview
                    }
                },
                onClose: {
                    qrSheetMode = nil
                }
            )
        }
        .sheet(item: $pendingIncomingPreview) { preview in
            IncomingGradeConfirmSheetView(
                preview: preview,
                onConfirm: {
                    let imported = store.importFriendSchedule(from: preview)
                    store.selectedFriendScheduleId = imported.id
                    pendingIncomingPreview = nil
                    errorBanner = nil
                    statusBanner = "Grade de \(imported.friendName) salva! Acesse Disciplinas → Grade para visualizar."
                },
                onCancel: {
                    pendingIncomingPreview = nil
                }
            )
        }
    }

    private func shareActionTile(
        icon: String,
        title: String,
        accent: Color,
        highContrast: Bool,
        emphasized: Bool,
        onPrimary: Color
    ) -> some View {
        let fgColor = emphasized
            ? onPrimary
            : CampusTheme.primaryText(for: colorScheme, highContrast: highContrast)
        let iconColor = emphasized
            ? onPrimary
            : CampusTheme.accessibleTextColor(accent, scheme: colorScheme)

        return VStack(spacing: 8) {
            Image(systemName: icon)
                .font(CampusTheme.iconFont(size: 20, weight: .semibold))
                .foregroundStyle(iconColor)
                .accessibilityHidden(true)

            Text(title)
                .font(CampusTheme.font(size: 12.5, weight: .bold))
                .foregroundStyle(fgColor)
                .lineLimit(1)
                .minimumScaleFactor(0.85)
        }
        .frame(maxWidth: .infinity, minHeight: 82)
        .padding(.horizontal, 6)
        .padding(.vertical, 10)
        .background(
            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                .fill(
                    emphasized
                        ? accent
                        : CampusTheme.secondarySurface(for: colorScheme, highContrast: highContrast)
                )
        )
        .overlay(
            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                .strokeBorder(
                    emphasized
                        ? accent.opacity(0.6)
                        : CampusTheme.cardBorder(for: colorScheme, highContrast: highContrast),
                    lineWidth: highContrast ? 2 : 1
                )
        )
        .contentShape(RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous))
    }

    private func handlePreviewFromInput(_ rawText: String, sourceLabel: String) {
        do {
            let preview = try UfopGradeCodec.parseAndValidatePreview(rawText, sourceLabel: sourceLabel)
            errorBanner = nil
            pendingIncomingPreview = preview
        } catch {
            statusBanner = nil
            errorBanner = error.localizedDescription
        }
    }

    private func handleFileImport(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let error):
            statusBanner = nil
            errorBanner = error.localizedDescription
        case .success(let urls):
            guard let url = urls.first else { return }
            do {
                let rawText = try UfopGradeCodec.readFileSafely(from: url)
                importJson = rawText
                let label = url.lastPathComponent.isEmpty ? "Arquivo .ufopgrade" : url.lastPathComponent
                handlePreviewFromInput(rawText, sourceLabel: label)
            } catch {
                statusBanner = nil
                errorBanner = error.localizedDescription
            }
        }
    }
}
