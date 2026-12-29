import SwiftUI
import UniformTypeIdentifiers

// MARK: - Assessment Detail & Edit Sheet

public struct AssessmentDetailSheetView: View {
    private static let isoDateFormatter: DateFormatter = {
        let df = DateFormatter()
        df.locale = Locale(identifier: "en_US_POSIX")
        df.dateFormat = "yyyy-MM-dd"
        return df
    }()

    private static let timeFormatter: DateFormatter = {
        let tf = DateFormatter()
        tf.locale = Locale(identifier: "en_US_POSIX")
        tf.dateFormat = "HH:mm"
        return tf
    }()

    private static let isoDateTimeFormatter: DateFormatter = {
        let df = DateFormatter()
        df.locale = Locale(identifier: "en_US_POSIX")
        df.dateFormat = "yyyy-MM-dd HH:mm"
        return df
    }()

    public let activity: AcademicActivityItem
    @Bindable public var store: CampusStore
    public let onRequestDelete: (AcademicActivityItem) -> Void
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    @State private var isEditing: Bool = false
    @State private var editTitle: String = ""
    @State private var editKind: String = "Prova"
    @State private var editDate: Date = Date()

    private let kinds = ["Prova", "Trabalho", "Seminário"]

    public init(
        activity: AcademicActivityItem,
        store: CampusStore,
        onRequestDelete: @escaping (AcademicActivityItem) -> Void,
        onClose: @escaping () -> Void
    ) {
        self.activity = activity
        self.store = store
        self.onRequestDelete = onRequestDelete
        self.onClose = onClose
    }

    private var liveActivity: AcademicActivityItem {
        store.academicActivities.first(where: { $0.id == activity.id }) ?? activity
    }

    public var body: some View {
        let current = liveActivity
        let accentObj = appearance?.accentColor ?? .red
        let accent = accentObj.primary(for: colorScheme)
        let hc = appearance?.accessibility.highContrastMode ?? false
        let boldBoost = appearance?.accessibility.boldTextBoost ?? false
        let minTouch = appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
        let courseColor = CampusTheme.departmentColor(for: current.colorKey)
        let deptAcronym = CampusStore.departmentAcronym(from: current.department)
        let headerLabel = deptAcronym.isEmpty
            ? current.disciplineName
            : "\(current.disciplineName) · \(deptAcronym)"

        CampusSheetScaffold(
            title: formatAcademicAssessmentTitle(current.title),
            subtitle: headerLabel,
            onClose: onClose
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    CampusSurfaceCard(
                        cornerRadius: CampusRadius.card - 6,
                        tint: courseColor,
                        interactive: false,
                        padding: CampusSpacing.lg
                    ) {
                        VStack(alignment: .leading, spacing: CampusSpacing.md + 2) {
                            HStack(spacing: CampusSpacing.md) {
                                VStack(spacing: 1) {
                                    Text(current.dueDay)
                                        .font(CampusTheme.tabularFont(size: 16, weight: .bold, boldBoost: boldBoost))
                                        .foregroundStyle(courseColor)
                                    Text(current.dueMonth)
                                        .font(CampusTheme.font(size: 10, weight: .bold, boldBoost: boldBoost))
                                        .foregroundStyle(courseColor)
                                }
                                .frame(width: 48, height: 48)
                                .background(RoundedRectangle(cornerRadius: CampusRadius.control - 4).fill(courseColor.opacity(0.16)))

                                VStack(alignment: .leading, spacing: 3) {
                                    Label("Data: \(formattedDisplayDate(current.dueDate))", systemImage: "calendar")
                                        .font(CampusTheme.tabularFont(size: 14, weight: .semibold, boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                    Label("Horário: \(current.dueTime)", systemImage: "clock")
                                        .font(CampusTheme.tabularFont(size: 13, weight: .regular, boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                }
                            }

                            Divider()

                            HStack(alignment: .center, spacing: CampusSpacing.sm) {
                                Text(current.kind)
                                    .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                                    .foregroundStyle(courseColor)
                                    .padding(.horizontal, CampusSpacing.md)
                                    .padding(.vertical, 6)
                                    .background(Capsule().fill(courseColor.opacity(0.16)))

                                HStack(spacing: 5) {
                                    Image(systemName: current.isCompleted ? "checkmark.circle.fill" : "circle")
                                        .font(CampusTheme.iconFont(size: 12, weight: .semibold))
                                    Text(current.isCompleted ? "Concluída" : "Pendente")
                                        .font(CampusTheme.font(size: 12, weight: .semibold, boldBoost: boldBoost))
                                }
                                .foregroundStyle(
                                    current.isCompleted
                                        ? accentObj.onPrimary(for: colorScheme)
                                        : CampusTheme.secondaryText(for: colorScheme, highContrast: hc)
                                )
                                .padding(.horizontal, CampusSpacing.md)
                                .padding(.vertical, 6)
                                .liquidGlassCapsule(selected: current.isCompleted, accent: accent, interactive: false, highContrast: hc)
                            }
                        }
                    }

                    if isEditing {
                        CampusSurfaceCard(
                            cornerRadius: CampusRadius.control,
                            interactive: false,
                            padding: CampusSpacing.md + 2
                        ) {
                            VStack(alignment: .leading, spacing: CampusSpacing.md) {
                                TextField("Título", text: $editTitle)
                                    .padding(.horizontal, CampusSpacing.md)
                                    .padding(.vertical, 10)
                                    .liquidGlassCard(cornerRadius: CampusRadius.control - 4, highContrast: hc)

                                Picker("Tipo", selection: $editKind) {
                                    ForEach(kinds, id: \.self) { Text($0).tag($0) }
                                }
                                .pickerStyle(.segmented)

                                DatePicker("Data e horário", selection: $editDate)
                                    .tint(accent)

                                LiquidGlassPrimaryButton(
                                    tint: accent,
                                    foreground: accentObj.onPrimary(for: colorScheme),
                                    minHeight: minTouch
                                ) {
                                    store.updateAssessment(
                                        id: current.id,
                                        title: editTitle,
                                        kind: editKind,
                                        dueDate: Self.isoDateFormatter.string(from: editDate),
                                        dueTime: Self.timeFormatter.string(from: editDate)
                                    )
                                    isEditing = false
                                } label: {
                                    Text("Salvar alterações")
                                        .font(CampusTheme.font(size: 14, weight: .bold, boldBoost: boldBoost))
                                }
                            }
                        }
                    }

                    HStack(spacing: CampusSpacing.md - 2) {
                        Button {
                            if !isEditing {
                                editTitle = current.title
                                editKind = current.kind
                                editDate = parsedDate(iso: current.dueDate, hhmm: current.dueTime)
                            }
                            isEditing.toggle()
                        } label: {
                            Label(isEditing ? "Cancelar edição" : "Editar", systemImage: "pencil")
                                .font(CampusTheme.font(size: 14, weight: .bold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                .frame(maxWidth: .infinity, minHeight: minTouch)
                                .liquidGlassCapsule(selected: false, accent: accent, highContrast: hc)
                        }
                        .buttonStyle(.plain)

                        Button(role: .destructive) {
                            onRequestDelete(current)
                        } label: {
                            Label("Excluir", systemImage: "trash")
                                .font(CampusTheme.font(size: 14, weight: .semibold, boldBoost: boldBoost))
                                .foregroundStyle(CampusSemanticColors.overdue(for: colorScheme))
                                .frame(maxWidth: .infinity, minHeight: minTouch)
                                .liquidGlassCapsule(selected: false, accent: accent, highContrast: hc)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(CampusSpacing.xl)
            }
        } footer: {
            LiquidGlassPrimaryButton(
                tint: accent,
                foreground: accentObj.onPrimary(for: colorScheme),
                minHeight: minTouch
            ) {
                _ = store.toggleAssessmentCompleted(assessmentId: current.id)
                onClose()
            } label: {
                Text(current.isCompleted ? "Reabrir atividade" : "Marcar como concluída")
                    .font(CampusTheme.font(size: 15, weight: .bold, boldBoost: boldBoost))
            }
        }
    }

    private func formattedDisplayDate(_ iso: String) -> String {
        let p = iso.split(separator: "-")
        guard p.count == 3 else { return iso }
        return "\(p[2])/\(p[1])/\(p[0])"
    }

    private func parsedDate(iso: String, hhmm: String) -> Date {
        Self.isoDateTimeFormatter.date(from: "\(iso) \(hhmm)") ?? Date()
    }
}

// MARK: - Add Assessment Sheet (Auto-Detect Syllabus Top + Manual Section Below)

public struct AddAssessmentSheetView: View {
    private static let isoDateFormatter: DateFormatter = {
        let df = DateFormatter()
        df.locale = Locale(identifier: "en_US_POSIX")
        df.dateFormat = "yyyy-MM-dd"
        return df
    }()

    private static let timeFormatter: DateFormatter = {
        let tf = DateFormatter()
        tf.locale = Locale(identifier: "en_US_POSIX")
        tf.dateFormat = "HH:mm"
        return tf
    }()

    public let store: CampusStore?
    public let disciplines: [DisciplineSummaryCard]
    public let onSyllabusImported: ((String, Bool) -> Void)?
    public let onSave: (String, String, String, String, String) -> Void
    public let onCancel: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme

    @State private var selectedCourseId: String
    @State private var selectedKind: String = "Trabalho"
    @State private var title: String = ""
    @State private var dueDateTime: Date = Calendar.current.date(bySettingHour: 18, minute: 0, second: 0, of: Date()) ?? Date()
    @State private var showSyllabusPicker: Bool = false
    @State private var syllabusFeedbackMessage: String? = nil
    @State private var syllabusFeedbackIsError: Bool = false

    private let kinds = ["Trabalho", "Seminário", "Prova"]

    public init(
        store: CampusStore? = nil,
        disciplines: [DisciplineSummaryCard],
        onSyllabusImported: ((String, Bool) -> Void)? = nil,
        onSave: @escaping (String, String, String, String, String) -> Void,
        onCancel: @escaping () -> Void
    ) {
        self.store = store
        self.disciplines = disciplines
        self.onSyllabusImported = onSyllabusImported
        self.onSave = onSave
        self.onCancel = onCancel
        self._selectedCourseId = State(initialValue: disciplines.first?.id ?? "calc-ii")
    }

    public var body: some View {
        let accentObj = appearance?.accentColor ?? .red
        let accent = accentObj.primary(for: colorScheme)
        let hc = appearance?.accessibility.highContrastMode ?? false
        let boldBoost = appearance?.accessibility.boldTextBoost ?? false
        let minTouch = appearance?.accessibility.minTouchHeight ?? CampusLimits.minTouchTarget
        let semesterLabel = store?.selectedSemesterFilter ?? "2026.2"

        CampusSheetScaffold(
            title: "Adicionar avaliação",
            subtitle: "NOVO PRAZO · \(semesterLabel)",
            onClose: onCancel
        ) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: CampusSpacing.lg) {
                    syllabusImportCard(
                        accentObj: accentObj,
                        accent: accent,
                        hc: hc,
                        boldBoost: boldBoost,
                        minTouch: minTouch
                    )

                    HStack(spacing: CampusSpacing.md - 2) {
                        Rectangle()
                            .fill(CampusTheme.mutedText(for: colorScheme, highContrast: hc).opacity(0.25))
                            .frame(height: 1)
                        Text("ou cadastre manualmente")
                            .font(CampusTheme.font(size: 11, weight: .semibold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.mutedText(for: colorScheme, highContrast: hc))
                            .fixedSize()
                        Rectangle()
                            .fill(CampusTheme.mutedText(for: colorScheme, highContrast: hc).opacity(0.25))
                            .frame(height: 1)
                    }

                    VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                        Text("Disciplina")
                            .font(CampusTheme.font(size: 13, weight: .semibold, boldBoost: boldBoost))
                            .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))

                        let selectedDisc = disciplines.first(where: { $0.id == selectedCourseId }) ?? disciplines.first
                        Menu {
                            ForEach(disciplines) { disc in
                                Button {
                                    selectedCourseId = disc.id
                                } label: {
                                    if selectedCourseId == disc.id {
                                        Label("\(disc.code) · \(disc.name)", systemImage: "checkmark")
                                    } else {
                                        Text("\(disc.code) · \(disc.name)")
                                    }
                                }
                            }
                        } label: {
                            HStack(spacing: CampusSpacing.sm) {
                                if let selectedDisc {
                                    Circle()
                                        .fill(CampusTheme.departmentColor(for: selectedDisc.colorKey))
                                        .frame(width: 8, height: 8)
                                }
                                Text(selectedDisc.map { "\($0.code) · \($0.name)" } ?? "Selecionar disciplina")
                                    .font(CampusTheme.font(size: 14, weight: .semibold, boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))
                                    .lineLimit(1)
                                Spacer(minLength: CampusSpacing.sm)
                                Image(systemName: "chevron.up.chevron.down")
                                    .font(CampusTheme.iconFont(size: 11, weight: .bold))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            }
                            .padding(.horizontal, CampusSpacing.md)
                            .padding(.vertical, CampusSpacing.sm + 4)
                            .liquidGlassCard(cornerRadius: CampusRadius.control - 2, highContrast: hc)
                        }
                        .minimumTouchTarget(minTouch)
                        .accessibilityLabel("Disciplina: \(selectedDisc?.name ?? "nenhuma selecionada")")
                    }

                    Picker("Categoria", selection: $selectedKind) {
                        ForEach(kinds, id: \.self) { Text($0).tag($0) }
                    }
                    .pickerStyle(.segmented)

                    TextField("Título (ex.: Prova 1, Trabalho Prático)", text: $title)
                        .padding(.horizontal, CampusSpacing.md)
                        .padding(.vertical, 10)
                        .liquidGlassCard(cornerRadius: CampusRadius.control - 2, highContrast: hc)

                    DatePicker("Data e hora de entrega", selection: $dueDateTime)
                        .tint(accent)
                        .padding(CampusSpacing.md)
                        .liquidGlassCard(cornerRadius: CampusRadius.control - 2, highContrast: hc)
                }
                .padding(CampusSpacing.xl)
            }
        } footer: {
            LiquidGlassPrimaryButton(
                tint: accent,
                foreground: accentObj.onPrimary(for: colorScheme),
                minHeight: minTouch
            ) {
                let finalTitle = title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                    ? "\(selectedKind) avaliativo"
                    : title
                onSave(
                    selectedCourseId,
                    finalTitle,
                    selectedKind,
                    Self.isoDateFormatter.string(from: dueDateTime),
                    Self.timeFormatter.string(from: dueDateTime)
                )
            } label: {
                Text("Salvar avaliação")
                    .font(CampusTheme.font(size: 15, weight: .bold, boldBoost: boldBoost))
            }
        }
        .fileImporter(
            isPresented: $showSyllabusPicker,
            allowedContentTypes: [.pdf],
            allowsMultipleSelection: false
        ) { result in
            handleSyllabusImportResult(result)
        }
    }

    private func syllabusImportCard(
        accentObj: CampusAccentColor,
        accent: Color,
        hc: Bool,
        boldBoost: Bool,
        minTouch: CGFloat
    ) -> some View {
        CampusSurfaceCard(
            cornerRadius: CampusRadius.card,
            tint: accent,
            interactive: false,
            useSurface2: true,
            padding: CampusSpacing.md + 2
        ) {
            VStack(alignment: .leading, spacing: CampusSpacing.md - 2) {
                HStack(spacing: CampusSpacing.md - 2) {
                    Image(systemName: "doc.text.magnifyingglass")
                        .font(CampusTheme.iconFont(size: 18, weight: .bold))
                        .foregroundStyle(CampusTheme.accessibleTextColor(accent, scheme: colorScheme, accent: accentObj))

                    Text("Importar Plano de Ensino")
                        .font(CampusTheme.font(size: 14, weight: .bold, boldBoost: boldBoost))
                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc))

                    Spacer(minLength: CampusSpacing.xs)

                    Button {
                        showSyllabusPicker = true
                    } label: {
                        Text("Importar")
                            .font(CampusTheme.font(size: 12, weight: .bold, boldBoost: boldBoost))
                            .foregroundStyle(accentObj.onPrimary(for: colorScheme))
                            .padding(.horizontal, CampusSpacing.md + 2)
                            .padding(.vertical, 9)
                            .liquidGlassCapsule(selected: true, accent: accent, highContrast: hc)
                    }
                    .buttonStyle(.plain)
                    .minimumTouchTarget(minTouch)
                    .disabled(store == nil)
                }

                if let syllabusFeedbackMessage {
                    let tone = syllabusFeedbackIsError
                        ? CampusSemanticColors.destructive(for: colorScheme)
                        : CampusSemanticColors.warningVivid(for: colorScheme)
                    Text(syllabusFeedbackMessage)
                        .font(CampusTheme.font(size: 12, weight: .semibold, boldBoost: boldBoost))
                        .foregroundStyle(tone)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(CampusSpacing.md - 2)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: CampusRadius.control - 4).fill(tone.opacity(0.12)))
                }
            }
        }
    }

    private func handleSyllabusImportResult(_ result: Result<[URL], Error>) {
        guard let store else { return }
        syllabusFeedbackMessage = nil
        syllabusFeedbackIsError = false
        do {
            guard let url = try result.get().first else { return }
            let text = try SecurePdfProcessor.extractTextAndDeleteTemp(from: url)
            let (report, importedCount) = store.importSyllabusAutoDetectCourse(text: text, semester: store.selectedSemesterFilter)
            if !report.matchedCourse {
                syllabusFeedbackIsError = true
                syllabusFeedbackMessage = report.errorMessage
                    ?? "Não foi possível vincular este Plano de Ensino a nenhuma disciplina matriculada."
            } else {
                if let cid = report.matchedCourseId {
                    selectedCourseId = cid
                }
                let courseName = report.matchedCourseTitle ?? "disciplina identificada"
                var bannerParts: [String] = []
                if importedCount > 0 {
                    let countLabel = importedCount == 1
                        ? "1 avaliação importada"
                        : "\(importedCount) avaliações importadas"
                    bannerParts.append("\(countLabel) do Plano de Ensino de \(courseName).")
                } else {
                    bannerParts.append("Plano de Ensino de \(courseName) analisado (nenhuma nova data pendente).")
                }
                if !report.extractedProfessor.isEmpty {
                    bannerParts.append("Docente: \(report.extractedProfessor).")
                }
                if let warn = report.warningMessage, !warn.isEmpty {
                    bannerParts.append(warn)
                }
                let msg = bannerParts.joined(separator: " ")
                let hasWarning = report.warningMessage != nil || !report.hasGradeDistribution || !report.hasAssessmentDates
                if importedCount > 0, let onSyllabusImported {
                    onSyllabusImported(msg, hasWarning)
                } else {
                    syllabusFeedbackIsError = false
                    syllabusFeedbackMessage = msg
                }
            }
        } catch {
            syllabusFeedbackIsError = true
            syllabusFeedbackMessage = error.localizedDescription
        }
    }
}
