import SwiftUI
import CoreImage
import CoreImage.CIFilterBuiltins
import AVFoundation
import UIKit

// MARK: - QR Code Generator & Camera Scanner Sheet (UFOPG1:)

public enum GradeQrMode: String, CaseIterable, Identifiable, Hashable, Sendable {
    case myQr = "Enviar minha grade"
    case scanQr = "Importar de amigo"

    public var id: String { rawValue }
}

public struct GradeQrCodeSheetView: View {
    public let myBundleJson: String
    public let studentDisplayName: String
    public let semesterLabel: String
    public let initialMode: GradeQrMode
    public let mySuggestedFilename: String?
    public let myShareTitle: String?
    public let onImportFile: (() -> Void)?
    public let onScannedPreview: (IncomingGradePreview) -> Void
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.openURL) private var openURL
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    @State private var mode: GradeQrMode
    @State private var isTransitionForward: Bool = true
    @State private var copiedFeedback: Bool = false
    @State private var cameraAuthStatus: AVAuthorizationStatus = AVCaptureDevice.authorizationStatus(for: .video)
    @State private var isCameraUnavailable: Bool = false
    @State private var scanErrorMessage: String?

    private static let sharedCiContext = CIContext()

    public init(
        myBundleJson: String,
        studentDisplayName: String,
        semesterLabel: String,
        initialMode: GradeQrMode = .myQr,
        mySuggestedFilename: String? = nil,
        myShareTitle: String? = nil,
        onImportFile: (() -> Void)? = nil,
        onScannedPreview: @escaping (IncomingGradePreview) -> Void,
        onClose: @escaping () -> Void
    ) {
        self.myBundleJson = myBundleJson
        self.studentDisplayName = studentDisplayName
        self.semesterLabel = semesterLabel
        self.initialMode = initialMode
        self.mySuggestedFilename = mySuggestedFilename
        self.myShareTitle = myShareTitle
        self.onImportFile = onImportFile
        self.onScannedPreview = onScannedPreview
        self.onClose = onClose
        self._mode = State(initialValue: initialMode)
    }

    private var reduceMotion: Bool {
        systemReduceMotion || (appearance?.accessibility.reduceMotion ?? false)
    }

    private var resolvedFilename: String {
        if let mySuggestedFilename, !mySuggestedFilename.isEmpty {
            return mySuggestedFilename
        }
        return UfopGradeCodec.suggestedFilename(forStudentName: studentDisplayName)
    }

    private var resolvedShareTitle: String {
        if let myShareTitle, !myShareTitle.isEmpty {
            return myShareTitle
        }
        return "Grade de \(studentDisplayName) · \(semesterLabel)"
    }

    public var body: some View {
        let accent = appearance?.accentColor ?? .red
        let primary = accent.primary(for: colorScheme)
        let hc = appearance?.accessibility.highContrastMode ?? false
        let minTouch = max(CampusLimits.minTouchTarget, appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget)
        let segmentTransition = CampusMotion.directionalSegmentTransition(
            forward: isTransitionForward,
            reduceMotion: reduceMotion
        )

        CampusSheetScaffold(
            title: "Compartilhar grade",
            subtitle: "\(studentDisplayName) · \(semesterLabel)",
            onClose: onClose
        ) {
            VStack(spacing: 0) {
                CampusSegmentedControl(
                    items: GradeQrMode.allCases,
                    selectedItem: mode,
                    label: { $0.rawValue },
                    onSelect: { next in
                        guard next != mode else { return }
                        isTransitionForward = next == .scanQr
                        if reduceMotion {
                            mode = next
                        } else {
                            withAnimation(CampusMotion.standard(false)) {
                                mode = next
                            }
                        }
                    }
                )
                .padding(.horizontal, CampusSpacing.xl)
                .padding(.top, CampusSpacing.xs)
                .padding(.bottom, CampusSpacing.md)

                ScrollView(.vertical, showsIndicators: false) {
                    ZStack(alignment: .top) {
                        if mode == .myQr {
                            myQrSection(accent: accent, primary: primary, hc: hc, minTouch: minTouch)
                                .id(GradeQrMode.myQr)
                                .transition(segmentTransition)
                        } else {
                            scannerSection(accent: accent, primary: primary, hc: hc, minTouch: minTouch)
                                .id(GradeQrMode.scanQr)
                                .transition(segmentTransition)
                        }
                    }
                    .clipped()
                    .padding(.horizontal, CampusSpacing.xl)
                    .padding(.top, CampusSpacing.xs)
                    .padding(.bottom, CampusSpacing.xxl)
                }
            }
        }
        .preferredColorScheme(appearance?.resolvedColorScheme)
        .onAppear {
            refreshCameraStatusIfNeeded()
        }
        .onChange(of: mode) { _, newMode in
            if newMode == .scanQr {
                scanErrorMessage = nil
                refreshCameraStatusIfNeeded()
            }
        }
        .task(id: copiedFeedback) {
            guard copiedFeedback else { return }
            try? await Task.sleep(nanoseconds: 2_200_000_000)
            copiedFeedback = false
        }
    }

    // MARK: - My QR Code Section (Live QR Code + Copiar código + Exportar arquivo in radius 12)

    private func computeCompactQrState() -> (payload: String?, errorMessage: String?) {
        do {
            let encoded = try UfopGradeCodec.encodeCompactQr(from: myBundleJson)
            return (encoded, nil)
        } catch {
            return (nil, error.localizedDescription)
        }
    }

    @ViewBuilder
    private func myQrSection(accent: CampusAccentColor, primary: Color, hc: Bool, minTouch: CGFloat) -> some View {
        let state = computeCompactQrState()
        let onPrimary = accent.onPrimary(for: colorScheme)

        if let qrPayload = state.payload {
            if let qrImage = generateQrImage(from: qrPayload) {
                VStack(spacing: CampusSpacing.lg) {
                    VStack(spacing: CampusSpacing.md) {
                        Image(uiImage: qrImage)
                            .interpolation(.none)
                            .resizable()
                            .scaledToFit()
                            .frame(maxWidth: 232, maxHeight: 232)
                            .accessibilityLabel("QR Code da grade horária de \(studentDisplayName)")
                    }
                    .padding(CampusSpacing.xl)
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                            .fill(Color.white)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                            .strokeBorder(
                                hc
                                    ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: accent)
                                    : accent.outlineVariant(for: colorScheme).opacity(0.6),
                                lineWidth: hc ? 1.5 : 1
                            )
                    )

                    VStack(spacing: 4) {
                        Text(studentDisplayName)
                            .font(CampusTheme.font(size: 16, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))

                        Text("\(semesterLabel) · 100% offline · Android ↔ iOS")
                            .font(CampusTheme.tabularFont(size: 12, weight: .medium))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    }

                    HStack(spacing: CampusSpacing.sm + 2) {
                        Button {
                            UIPasteboard.general.string = qrPayload
                            if reduceMotion {
                                copiedFeedback = true
                            } else {
                                withAnimation(CampusMotion.fast(false)) {
                                    copiedFeedback = true
                                }
                            }
                        } label: {
                            Label(
                                copiedFeedback ? "Copiado" : "Copiar código",
                                systemImage: copiedFeedback ? "checkmark" : "doc.on.doc"
                            )
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                            .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))
                            .frame(maxWidth: .infinity, minHeight: minTouch)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(accent.surface2(for: colorScheme))
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .strokeBorder(
                                        hc
                                            ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: accent)
                                            : accent.outlineVariant(for: colorScheme).opacity(0.55),
                                        lineWidth: hc ? 1.5 : 1
                                    )
                            )
                        }
                        .buttonStyle(.plain)

                        ShareLink(
                            item: UfopGradeTransferable(
                                jsonPayload: myBundleJson,
                                suggestedFilename: resolvedFilename,
                                displayTitle: resolvedShareTitle
                            ),
                            preview: SharePreview(
                                resolvedFilename,
                                icon: Image(systemName: "calendar.badge.plus")
                            )
                        ) {
                            Label("Exportar arquivo", systemImage: "square.and.arrow.up")
                                .font(CampusTheme.font(size: 13, weight: .semibold))
                                .foregroundStyle(onPrimary)
                                .frame(maxWidth: .infinity, minHeight: minTouch)
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .fill(primary)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(CampusSpacing.lg)
                .frame(maxWidth: .infinity)
                .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)
            } else {
                errorFallbackCard(
                    title: "QR Code muito denso",
                    message: "Sua grade excedeu o limite visual do QR Code. Use o compartilhamento por arquivo .ufopgrade.",
                    hc: hc
                )
            }
        } else {
            errorFallbackCard(
                title: "Não foi possível gerar o QR Code",
                message: state.errorMessage ?? "Adicione disciplinas antes de gerar o QR Code.",
                hc: hc
            )
        }
    }

    // MARK: - Scanner Section

    @ViewBuilder
    private func scannerSection(accent: CampusAccentColor, primary: Color, hc: Bool, minTouch: CGFloat) -> some View {
        VStack(spacing: CampusSpacing.md + 2) {
            if cameraAuthStatus == .authorized && !isCameraUnavailable {
                ZStack {
                    QrScannerViewControllerRepresentable(
                        onDetectString: { rawCode in
                            handleScannedCode(rawCode)
                        },
                        onCameraUnavailable: {
                            isCameraUnavailable = true
                        }
                    )
                    .frame(height: 310)
                    .clipShape(RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous))

                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .strokeBorder(Color.white.opacity(0.85), lineWidth: 2)
                        .frame(width: 200, height: 200)
                        .shadow(color: Color.black.opacity(0.35), radius: 6)
                }
                .overlay(
                    RoundedRectangle(cornerRadius: CampusRadius.card, style: .continuous)
                        .strokeBorder(CampusTheme.cardBorder(for: colorScheme, highContrast: hc, accent: accent), lineWidth: 1)
                )

                Text("Aponte a câmera para o QR Code da grade de um colega.")
                    .font(CampusTheme.font(size: 13, weight: .regular))
                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                    .multilineTextAlignment(.center)
            } else if cameraAuthStatus == .denied || cameraAuthStatus == .restricted {
                VStack(spacing: 12) {
                    Image(systemName: "camera")
                        .font(CampusTheme.iconFont(size: 30, weight: .light))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))

                    Text("Permissão de câmera necessária")
                        .font(CampusTheme.font(size: 16, weight: .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))

                    Text("Autorize o acesso à câmera nos Ajustes para ler o QR Code da grade de seus colegas.")
                        .font(CampusTheme.font(size: 13))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .multilineTextAlignment(.center)

                    Button {
                        if let settingsUrl = URL(string: UIApplication.openSettingsURLString) {
                            openURL(settingsUrl)
                        }
                    } label: {
                        Label("Abrir Ajustes", systemImage: "gear")
                            .font(CampusTheme.font(size: 14, weight: .semibold))
                            .foregroundStyle(accent.onPrimary(for: colorScheme))
                            .frame(maxWidth: .infinity, minHeight: minTouch)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(primary)
                            )
                    }
                    .buttonStyle(.plain)
                }
                .padding(CampusSpacing.xl)
                .frame(maxWidth: .infinity)
                .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)
            } else if cameraAuthStatus == .notDetermined {
                VStack(spacing: 12) {
                    ProgressView()
                    Text("Solicitando acesso à câmera...")
                        .font(CampusTheme.font(size: 14, weight: .medium))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                }
                .padding(28)
                .frame(maxWidth: .infinity)
                .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)
            } else {
                VStack(spacing: 10) {
                    Image(systemName: "video.slash")
                        .font(CampusTheme.iconFont(size: 28, weight: .light))
                        .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))

                    Text("Câmera indisponível neste aparelho")
                        .font(CampusTheme.font(size: 16, weight: .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))

                    Text("Você pode colar um código copiado ou importar um arquivo de grade abaixo.")
                        .font(CampusTheme.font(size: 13))
                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                        .multilineTextAlignment(.center)
                }
                .padding(CampusSpacing.xl)
                .frame(maxWidth: .infinity)
                .liquidGlassCard(cornerRadius: CampusRadius.card, highContrast: hc)
            }

            if let scanErrorMessage {
                let errorTone = CampusSemanticColors.destructive(for: colorScheme)
                Text(scanErrorMessage)
                    .font(CampusTheme.font(size: 12, weight: .semibold))
                    .foregroundStyle(errorTone)
                    .padding(CampusSpacing.md)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(
                        RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                            .fill(errorTone.opacity(0.12))
                    )
            }

            HStack(spacing: CampusSpacing.sm + 2) {
                Button {
                    pasteClipboardCode()
                } label: {
                    Label("Colar código", systemImage: "doc.on.clipboard")
                        .font(CampusTheme.font(size: 13, weight: .semibold))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accent))
                        .frame(maxWidth: .infinity, minHeight: minTouch)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                .fill(accent.surface2(for: colorScheme))
                        )
                }
                .buttonStyle(.plain)

                if let onImportFile {
                    Button {
                        onImportFile()
                    } label: {
                        Label("Importar arquivo", systemImage: "doc.badge.plus")
                            .font(CampusTheme.font(size: 13, weight: .semibold))
                            .foregroundStyle(accent.highlight(for: colorScheme))
                            .frame(maxWidth: .infinity, minHeight: minTouch)
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(accent.surface2(for: colorScheme))
                            )
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private func errorFallbackCard(title: String, message: String, hc: Bool) -> some View {
        VStack(spacing: 8) {
            Image(systemName: "qrcode")
                .font(CampusTheme.iconFont(size: 32, weight: .light))
                .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))

            Text(title)
                .font(CampusTheme.font(size: 16, weight: .bold))
                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))

            Text(message)
                .font(CampusTheme.font(size: 13))
                .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                .multilineTextAlignment(.center)
        }
        .padding(22)
        .frame(maxWidth: .infinity)
        .liquidGlassCard(cornerRadius: 22, highContrast: hc)
    }

    // MARK: - Helpers

    private func generateQrImage(from payload: String) -> UIImage? {
        guard !payload.isEmpty else { return nil }
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(payload.utf8)
        filter.correctionLevel = "M"
        guard let outputImage = filter.outputImage else { return nil }
        let transformed = outputImage.transformed(by: CGAffineTransform(scaleX: 10, y: 10))
        guard let cgImage = Self.sharedCiContext.createCGImage(transformed, from: transformed.extent) else {
            return nil
        }
        let targetSize = CGSize(width: cgImage.width, height: cgImage.height)
        let renderer = UIGraphicsImageRenderer(size: targetSize)
        return renderer.image { context in
            context.cgContext.interpolationQuality = .none
            UIImage(cgImage: cgImage).draw(in: CGRect(origin: .zero, size: targetSize))
        }
    }

    private func refreshCameraStatusIfNeeded() {
        let status = AVCaptureDevice.authorizationStatus(for: .video)
        cameraAuthStatus = status
        if mode == .scanQr && status == .notDetermined {
            AVCaptureDevice.requestAccess(for: .video) { granted in
                DispatchQueue.main.async {
                    cameraAuthStatus = granted ? .authorized : .denied
                }
            }
        }
        if status == .authorized {
            let hasDevice = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back) != nil
                || AVCaptureDevice.default(for: .video) != nil
            isCameraUnavailable = !hasDevice
        }
    }

    private func handleScannedCode(_ rawCode: String) {
        do {
            let preview = try UfopGradeCodec.parseAndValidatePreview(rawCode, sourceLabel: "QR Code")
            scanErrorMessage = nil
            onClose()
            onScannedPreview(preview)
        } catch {
            scanErrorMessage = "QR Code não reconhecido como grade do Vida Acadêmica."
        }
    }

    private func pasteClipboardCode() {
        guard let text = UIPasteboard.general.string?.trimmingCharacters(in: .whitespacesAndNewlines),
              !text.isEmpty else {
            scanErrorMessage = "Nenhum código encontrado na área de transferência."
            return
        }
        do {
            let preview = try UfopGradeCodec.parseAndValidatePreview(text, sourceLabel: "Código colado")
            scanErrorMessage = nil
            onClose()
            onScannedPreview(preview)
        } catch {
            scanErrorMessage = error.localizedDescription
        }
    }
}

// MARK: - AVCaptureSession QR Scanner UIViewControllerRepresentable

private struct QrScannerViewControllerRepresentable: UIViewControllerRepresentable {
    let onDetectString: (String) -> Void
    let onCameraUnavailable: () -> Void

    func makeUIViewController(context: Context) -> QrScannerViewController {
        let controller = QrScannerViewController()
        controller.onDetectString = onDetectString
        controller.onCameraUnavailable = onCameraUnavailable
        return controller
    }

    func updateUIViewController(_ uiViewController: QrScannerViewController, context: Context) {
        uiViewController.onDetectString = onDetectString
        uiViewController.onCameraUnavailable = onCameraUnavailable
    }

    static func dismantleUIViewController(_ uiViewController: QrScannerViewController, coordinator: ()) {
        uiViewController.stopCaptureSession()
    }
}

private final class QrScannerViewController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    var onDetectString: ((String) -> Void)?
    var onCameraUnavailable: (() -> Void)?

    private let session = AVCaptureSession()
    private let sessionQueue = DispatchQueue(label: "io.github.nuncamorto.vidaacademica.qrscanner")
    private var previewLayer: AVCaptureVideoPreviewLayer?
    private var isConfigured = false
    private var isVisible = false
    private var didConsumeValidCode = false
    private var lastRejectedTimestamp: Date = .distantPast

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black

        let layer = AVCaptureVideoPreviewLayer(session: session)
        layer.videoGravity = .resizeAspectFill
        layer.frame = view.bounds
        view.layer.addSublayer(layer)
        previewLayer = layer

        configureCaptureSession()
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        isVisible = true
        sessionQueue.async { [weak self] in
            guard let self, self.isConfigured, !self.session.isRunning else { return }
            self.session.startRunning()
        }
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        isVisible = false
        stopCaptureSession()
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer?.frame = view.bounds
    }

    func stopCaptureSession() {
        sessionQueue.async { [weak self] in
            guard let self, self.session.isRunning else { return }
            self.session.stopRunning()
        }
    }

    private func configureCaptureSession() {
        sessionQueue.async { [weak self] in
            guard let self, !self.isConfigured else { return }

            let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back)
                ?? AVCaptureDevice.default(for: .video)

            guard let videoDevice = device,
                  let input = try? AVCaptureDeviceInput(device: videoDevice) else {
                DispatchQueue.main.async {
                    self.onCameraUnavailable?()
                }
                return
            }

            let output = AVCaptureMetadataOutput()
            self.session.beginConfiguration()

            if self.session.canAddInput(input) {
                self.session.addInput(input)
            } else {
                self.session.commitConfiguration()
                DispatchQueue.main.async {
                    self.onCameraUnavailable?()
                }
                return
            }

            if self.session.canAddOutput(output) {
                self.session.addOutput(output)
                output.setMetadataObjectsDelegate(self, queue: DispatchQueue.main)
                if output.availableMetadataObjectTypes.contains(.qr) {
                    output.metadataObjectTypes = [.qr]
                }
            } else {
                self.session.commitConfiguration()
                DispatchQueue.main.async {
                    self.onCameraUnavailable?()
                }
                return
            }

            self.session.commitConfiguration()
            self.isConfigured = true

            DispatchQueue.main.async { [weak self] in
                guard let self, self.isVisible else { return }
                self.sessionQueue.async { [weak self] in
                    guard let self, !self.session.isRunning else { return }
                    self.session.startRunning()
                }
            }
        }
    }

    func metadataOutput(
        _ output: AVCaptureMetadataOutput,
        didOutput metadataObjects: [AVMetadataObject],
        from connection: AVCaptureConnection
    ) {
        guard !didConsumeValidCode,
              let codeObject = metadataObjects.first as? AVMetadataMachineReadableCodeObject,
              let rawValue = codeObject.stringValue?.trimmingCharacters(in: .whitespacesAndNewlines),
              !rawValue.isEmpty else {
            return
        }

        if let _ = try? UfopGradeCodec.parseAndValidatePreview(rawValue, sourceLabel: "QR Code") {
            didConsumeValidCode = true
            stopCaptureSession()
            onDetectString?(rawValue)
        } else if Date().timeIntervalSince(lastRejectedTimestamp) >= 1.5 {
            lastRejectedTimestamp = Date()
            onDetectString?(rawValue)
        }
    }
}
