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
    public let onOpenDiscipline: ((String) -> Void)?
    public let onRequestDelete: (AcademicActivityItem) -> Void
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    @State private var isEditing: Bool = false
    @State private var editTitle: String = ""
    @State private var editKind: String = "Prova"
    @State private var editDate: Date = Date()

    private let kinds = ["Prova", "Trabalho", "Seminário"]

    public init(
        activity: AcademicActivityItem,
        store: CampusStore,
        onOpenDiscipline: ((String) -> Void)? = nil,
        onRequestDelete: @escaping (AcademicActivityItem) -> Void,
        onClose: @escaping () -> Void
    ) {
        self.activity = activity
        self.store = store
        self.onOpenDiscipline = onOpenDiscipline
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
                        cornerRadius: CampusRadius.card,
                        interactive: false,
                        padding: CampusSpacing.lg
                    ) {
                        VStack(alignment: .leading, spacing: CampusSpacing.md) {
                            HStack(spacing: 6) {
                                Circle()
                                    .fill(courseColor)
                                    .frame(width: 6, height: 6)
                                    .accessibilityHidden(true)

                                Text("\(current.kind) · \(current.isCompleted ? "Concluída" : "Pendente")")
                                    .font(CampusTheme.font(size: 12, weight: .semibold, boldBoost: boldBoost))
                                    .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                            }

                            VStack(alignment: .leading, spacing: CampusSpacing.sm) {
                                HStack(spacing: CampusSpacing.sm) {
                                    Image(systemName: "calendar")
                                        .font(CampusTheme.iconFont(size: 15, weight: .regular))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                        .accessibilityHidden(true)
                                    Text("Data: \(formattedDisplayDate(current.dueDate))")
                                        .font(CampusTheme.tabularFont(size: 14, weight: .semibold, boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accentObj))
                                }

                                HStack(spacing: CampusSpacing.sm) {
                                    Image(systemName: "clock")
                                        .font(CampusTheme.iconFont(size: 15, weight: .regular))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                        .accessibilityHidden(true)
                                    Text("Horário: \(current.dueTime)")
                                        .font(CampusTheme.tabularFont(size: 13, weight: .regular, boldBoost: boldBoost))
                                        .foregroundStyle(CampusTheme.secondaryText(for: colorScheme, highContrast: hc))
                                }
                            }

                            if let onOpenDiscipline {
                                Button {
                                    onOpenDiscipline(current.disciplineId)
                                } label: {
                                    HStack(spacing: 4) {
                                        Text("Ver disciplina")
                                            .font(CampusTheme.font(size: 13, weight: .semibold, boldBoost: boldBoost))
                                        Image(systemName: "chevron.right")
                                            .font(CampusTheme.iconFont(size: 11, weight: .semibold))
                                    }
                                    .foregroundStyle(accentObj.highlight(for: colorScheme))
                                    .frame(minHeight: minTouch)
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("Ver disciplina \(current.disciplineName)")
                            }
                        }
                    }

                    if isEditing {
                        CampusSurfaceCard(
                            cornerRadius: CampusRadius.card,
                            interactive: false,
                            padding: CampusSpacing.lg
                        ) {
                            VStack(alignment: .leading, spacing: CampusSpacing.md) {
                                TextField("Título", text: $editTitle)
                                    .font(CampusTheme.font(size: 14, weight: .regular, boldBoost: boldBoost))
                                    .padding(.horizontal, CampusSpacing.md)
                                    .padding(.vertical, 11)
                                    .background(
                                        RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                                            .fill(accentObj.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.55 : 0.45))
                                    )

                                CampusSegmentedControl(
                                    items: kinds,
                                    selectedItem: editKind,
                                    label: { $0 },
                                    onSelect: { editKind = $0 }
                                )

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
                            Label(isEditing ? "Cancelar" : "Editar", systemImage: "pencil")
                                .font(CampusTheme.font(size: 14, weight: .semibold, boldBoost: boldBoost))
                                .foregroundStyle(CampusTheme.primaryText(for: colorScheme, highContrast: hc, accent: accentObj))
                                .frame(maxWidth: .infinity, minHeight: minTouch)
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .fill(accentObj.surface2(for: colorScheme))
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .strokeBorder(
                                            hc ? CampusTheme.cardBorder(for: colorScheme, highContrast: true, accent: accentObj) : accentObj.outlineVariant(for: colorScheme).opacity(0.6),
                                            lineWidth: hc ? 1.5 : 1
                                        )
                                )
                        }
                        .buttonStyle(.plain)

                        Button(role: .destructive) {
                            onRequestDelete(current)
                        } label: {
                            let destructive = CampusSemanticColors.overdue(for: colorScheme)
                            Label("Excluir", systemImage: "trash")
                                .font(CampusTheme.font(size: 14, weight: .semibold, boldBoost: boldBoost))
                                .foregroundStyle(destructive)
                                .frame(maxWidth: .infinity, minHeight: minTouch)
                                .background(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .fill(destructive.opacity(colorScheme == .dark ? 0.16 : 0.08))
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                        .strokeBorder(destructive.opacity(0.28), lineWidth: 1)
                                )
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
    public let onSyllabusImportedWithIds: ((String, Bool, [String]) -> Void)?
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
        onSyllabusImportedWithIds: ((String, Bool, [String]) -> Void)? = nil,
        onSave: @escaping (String, String, String, String, String) -> Void,
        onCancel: @escaping () -> Void
    ) {
        self.store = store
        self.disciplines = disciplines
        self.onSyllabusImported = onSyllabusImported
        self.onSyllabusImportedWithIds = onSyllabusImportedWithIds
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

                    CampusSegmentedControl(
                        items: kinds,
                        selectedItem: selectedKind,
                        label: { $0 },
                        onSelect: { selectedKind = $0 }
                    )

                    TextField("Título (ex.: Prova 1, Trabalho Prático)", text: $title)
                        .font(CampusTheme.font(size: 14, weight: .regular, boldBoost: boldBoost))
                        .padding(.horizontal, CampusSpacing.md)
                        .padding(.vertical, 11)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                                .fill(accentObj.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.55 : 0.45))
                        )

                    DatePicker("Data e hora de entrega", selection: $dueDateTime)
                        .tint(accent)
                        .padding(CampusSpacing.md)
                        .background(
                            RoundedRectangle(cornerRadius: CampusRadius.input, style: .continuous)
                                .fill(accentObj.surface2(for: colorScheme).opacity(colorScheme == .dark ? 0.55 : 0.45))
                        )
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
                            .background(
                                RoundedRectangle(cornerRadius: CampusRadius.control, style: .continuous)
                                    .fill(accent)
                            )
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
            let existingIds = Set(store.academicActivities.map(\.id))
            let (report, importedCount) = store.importSyllabusAutoDetectCourse(text: text, semester: store.selectedSemesterFilter)
            let newIds = store.academicActivities.map(\.id).filter { !existingIds.contains($0) }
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
                if importedCount > 0, let onSyllabusImportedWithIds {
                    onSyllabusImportedWithIds(msg, hasWarning, newIds)
                } else if importedCount > 0, let onSyllabusImported {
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
