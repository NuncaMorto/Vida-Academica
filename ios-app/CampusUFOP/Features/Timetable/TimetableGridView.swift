import SwiftUI
import UniformTypeIdentifiers

private struct TimetableBundleCacheKey: Equatable {
    let semester: String
    let studentName: String
    let courseName: String
    let campusId: String
    let disciplines: [DisciplineSummaryCard]
    let slots: [CourseScheduleSlotItem]
    let isFriendMode: Bool
}

public struct TimetableGridView: View {
    @Bindable public var store: CampusStore
    public let onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)?
    public let isEmbeddedInStudies: Bool
    public let onClose: () -> Void

    @Environment(CampusAppearanceController.self) private var appearance: CampusAppearanceController?
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var selectedFilter: String = "Todas"
    @State private var pendingTemplateConfirm: UfopCurriculumTemplate?
    @State private var selectedCell: TimetableSlotCell?
    @State private var selectedFriendCell: TimetableSlotCell?
    @State private var activeCheckInDetail: ClassCheckInDetail?
    @State private var openedDisciplineDetail: DisciplineDetail?
    @State private var qrSheetMode: GradeQrMode?
    @State private var pendingIncomingGrade: IncomingGradePreview?
    @State private var showFileImporter: Bool = false
    @State private var importErrorMessage: String?
    @State private var pendingRemoveFriend: FriendSchedule?
    @State private var cachedMyBundleJson: String = ""

    public init(
        store: CampusStore,
        onOpenLocationInMap: ((CampusMapMeetingRequest) -> Void)? = nil,
        isEmbeddedInStudies: Bool = false,
        onClose: @escaping () -> Void = {}
    ) {
        self.store = store
        self.onOpenLocationInMap = onOpenLocationInMap
        self.isEmbeddedInStudies = isEmbeddedInStudies
        self.onClose = onClose
    }

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var resolvedAccent: CampusAccentColor { appearance?.accentColor ?? .red }
    private var hc: Bool { appearance?.accessibility.highContrastMode ?? false }
    private var minTouch: CGFloat { appearance?.accessibility.minTouchHeight ?? 48 }
    private var isHorizontalOrientation: Bool {
        isEmbeddedInStudies ? store.timetableEmbeddedHorizontal : store.timetableModalHorizontal
    }
    private var hideEmptyHoursBinding: Binding<Bool> {
        Binding(
            get: { !store.timetableFullDayGrid },
            set: { store.timetableFullDayGrid = !$0 }
        )
    }
    private var isReducedModeBinding: Binding<Bool> {
        Binding(
            get: { store.timetableReducedMode },
            set: { store.timetableReducedMode = $0 }
        )
    }

    private var activeFriend: FriendSchedule? {
        guard let selectedId = store.selectedFriendScheduleId else { return nil }
        return store.friendSchedules.first { $0.id == selectedId }
    }

    private var studentDisplayName: String {
        let trimmed = store.studentProfile.fullName.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? "Estudante UFOP" : trimmed
    }

    private var mySuggestedFilename: String {
        UfopGradeCodec.suggestedFilename(forStudentName: studentDisplayName)
    }

    private var myShareTitle: String {
        "Grade de \(studentDisplayName) · \(store.selectedSemesterFilter)"
    }

    private var bundleCacheKey: TimetableBundleCacheKey {
        TimetableBundleCacheKey(
            semester: store.selectedSemesterFilter,
            studentName: store.studentProfile.fullName,
            courseName: store.studentProfile.courseName,
            campusId: store.activeCampus.id,
            disciplines: store.disciplines,
            slots: store.courseScheduleSlots,
            isFriendMode: activeFriend != nil
        )
    }

    private var todayWeekdayShort: String? {
        let wd = Calendar.current.component(.weekday, from: Date())
        switch wd {
        case 2: return "SEG"
        case 3: return "TER"
        case 4: return "QUA"
        case 5: return "QUI"
        case 6: return "SEX"
        case 7: return "SÁB"
        default: return nil
        }
    }

    public var body: some View {
        let friend = activeFriend
        let timetable = friend.map { store.weeklyTimetable(for: $0) } ?? store.currentWeeklyTimetable
        let filteredSlots: [TimetableSlotCell] = {
            guard friend == nil, selectedFilter != "Todas", selectedFilter != "Minha grade" else {
                return timetable.slots
            }
            let matchingIds = Set(
                store.disciplines
                    .filter { $0.semester == store.selectedSemesterFilter && $0.department == selectedFilter }
                    .map(\.id)
            )
            return timetable.slots.filter { matchingIds.contains($0.disciplineId) }
        }()
        let displayedTimeRanges: [String] = {
            guard hideEmptyHoursBinding.wrappedValue else { return timetable.timeRanges }
            let nonEmpty = timetable.timeRanges.filter { timeRange in
                filteredSlots.contains { $0.timeRange == timeRange }
            }
            return nonEmpty.isEmpty ? timetable.timeRanges : nonEmpty
        }()
        let legendEntries: [TimetableLegendEntry] = {
            if let friend {
                return store.timetableLegendEntries(for: friend, slots: filteredSlots)
            }
            return store.timetableLegendEntries(for: filteredSlots)
        }()

        ZStack {
            if !isEmbeddedInStudies {
                LiquidGlassBackdrop(accent: resolvedAccent, highContrast: hc)
            }

            VStack(spacing: 0) {
                if !isEmbeddedInStudies {
                    TimetableTopBarView(
                        timetable: timetable,
                        activeFriend: friend,
                        resolvedAccent: resolvedAccent,
                        highContrast: hc,
                        minTouch: minTouch,
                        onClose: onClose
                    )
                    .padding(.horizontal, 20)
                    .padding(.top, 16)
                    .padding(.bottom, 10)
                }

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 16) {
                        TimetableControlsBarView(
                            store: store,
                            timetable: timetable,
                            activeFriend: friend,
                            resolvedAccent: resolvedAccent,
                            highContrast: hc,
                            minTouch: minTouch,
                            isEmbeddedInStudies: isEmbeddedInStudies,
                            selectedFilter: $selectedFilter,
                            hideEmptyHours: hideEmptyHoursBinding,
                            isReducedMode: isReducedModeBinding,
                            myBundleJson: cachedMyBundleJson,
                            mySuggestedFilename: mySuggestedFilename,
                            myShareTitle: myShareTitle,
                            onSelectTemplate: { pendingTemplateConfirm = $0 },
                            onShowFileImporter: { showFileImporter = true },
                            onOpenQr: { qrSheetMode = $0 }
                        )

                        TimetableGridMatrixView(
                            store: store,
                            weekdays: timetable.weekdays,
                            timeRanges: displayedTimeRanges,
                            slots: filteredSlots,
                            isHorizontalOrientation: isHorizontalOrientation,
                            isReducedMode: store.timetableReducedMode,
                            isRegular: isRegular,
                            isFriendMode: friend != nil,
                            todayWeekdayShort: todayWeekdayShort,
                            resolvedAccent: resolvedAccent,
                            highContrast: hc,
                            onSelectCell: { selectedCell = $0 },
                            onSelectFriendCell: { selectedFriendCell = $0 }
                        )

                        if !legendEntries.isEmpty {
                            TimetableLegendSectionView(
                                entries: legendEntries,
                                highContrast: hc
                            )
                        }

                        if let friend {
                            TimetableFriendBottomCardView(
                                friend: friend,
                                resolvedAccent: resolvedAccent,
                                highContrast: hc,
                                minTouch: minTouch,
                                onSelectMySchedule: { store.selectedFriendScheduleId = nil },
                                onRequestRemoveFriend: { pendingRemoveFriend = friend }
                            )
                        }
                    }
                    .padding(.horizontal, 20)
                    .padding(.top, 4)
                    .padding(.bottom, isEmbeddedInStudies ? (isRegular ? 32 : 108) : 32)
                }
            }
        }
        .task(id: bundleCacheKey) {
            guard !bundleCacheKey.isFriendMode else { return }
            cachedMyBundleJson = store.exportMyGradeBundleJson(semester: store.selectedSemesterFilter)
        }
        .onAppear {
            store.selectedFriendScheduleId = nil
            let activeSem = store.studentProfile.activeSemester.trimmingCharacters(in: .whitespacesAndNewlines)
            if !activeSem.isEmpty, store.selectedSemesterFilter != activeSem {
                store.selectedSemesterFilter = activeSem
            }
        }
        .onChange(of: store.studentProfile.activeSemester) { _, nextSemester in
            let trimmed = nextSemester.trimmingCharacters(in: .whitespacesAndNewlines)
            if !trimmed.isEmpty, store.selectedSemesterFilter != trimmed {
                store.selectedSemesterFilter = trimmed
            }
        }
        .background(
            AirDropProximityBridge(
                isActive: friend == nil,
                jsonPayload: cachedMyBundleJson,
                filename: mySuggestedFilename,
                shareTitle: myShareTitle
            )
            .frame(width: 0, height: 0)
            .allowsHitTesting(false)
        )
        .preferredColorScheme(appearance?.resolvedColorScheme)
        .sheet(item: $selectedCell) { cell in
            let isEad = store.isCourseEad(cell.disciplineId) || CampusStore.isEadText(cell.roomLabel)
            TimetableCellDetailSheet(
                cell: cell,
                store: store,
                onOpenDiscipline: {
                    let discId = cell.disciplineId
                    selectedCell = nil
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                        openedDisciplineDetail = store.getDisciplineDetail(disciplineId: discId)
                    }
                },
                onQuickCheckIn: {
                    if let detail = quickCheckInDetail(for: cell) {
                        selectedCell = nil
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                            activeCheckInDetail = detail
                        }
                    }
                },
                onOpenLocationInMap: (!isEad && onOpenLocationInMap != nil) ? {
                    let req = meetingRequest(for: cell)
                    selectedCell = nil
                    if !isEmbeddedInStudies {
                        onClose()
                    }
                    onOpenLocationInMap?(req)
                } : nil,
                onClose: {
                    selectedCell = nil
                }
            )
            .presentationDetents([.medium])
        }
        .sheet(item: $selectedFriendCell) { cell in
            if let friend = activeFriend {
                let isEad = CampusStore.isEadText(cell.roomLabel)
                let matchedCourse = friend.courses.first { $0.courseId == cell.disciplineId }
                FriendTimetableCellDetailSheet(
                    cell: cell,
                    friend: friend,
                    course: matchedCourse,
                    onOpenLocationInMap: (!isEad && onOpenLocationInMap != nil) ? {
                        let req = friendMeetingRequest(for: cell, course: matchedCourse)
                        selectedFriendCell = nil
                        if !isEmbeddedInStudies {
                            onClose()
                        }
                        onOpenLocationInMap?(req)
                    } : nil,
                    onClose: {
                        selectedFriendCell = nil
                    }
                )
                .presentationDetents([.medium])
            }
        }
        .sheet(item: $activeCheckInDetail) { detail in
            let isEad = store.isCourseEad(detail.disciplineId) || CampusStore.isEadText(detail.location)
            ClassCheckInSheetView(
                detail: detail,
                onSave: { status, colorKey in
                    store.saveClassCheckIn(agendaItemId: detail.agendaItemId, status: status, colorKey: colorKey)
                    activeCheckInDetail = nil
                },
                onCancel: {
                    activeCheckInDetail = nil
                },
                onOpenLocationInMap: (!isEad && onOpenLocationInMap != nil) ? {
                    let req = meetingRequest(for: detail)
                    activeCheckInDetail = nil
                    if !isEmbeddedInStudies {
                        onClose()
                    }
                    onOpenLocationInMap?(req)
                } : nil
            )
        }
        .sheet(item: $openedDisciplineDetail) { detail in
            DisciplineDetailSheetView(
                detail: detail,
                store: store,
                onUpdateNotes: { notes in
                    store.updateDisciplineNotes(disciplineId: detail.summary.id, notes: notes)
                },
                onDeleteCourse: {
                    store.deleteCourse(courseId: detail.summary.id)
                },
                onOpenLocationInMap: onOpenLocationInMap.map { handler in
                    { req in
                        openedDisciplineDetail = nil
                        if !isEmbeddedInStudies {
                            onClose()
                        }
                        handler(req)
                    }
                },
                onClose: {
                    openedDisciplineDetail = nil
                }
            )
        }
        .sheet(item: $qrSheetMode) { mode in
            let resolvedBundleJson = cachedMyBundleJson.isEmpty
                ? store.exportMyGradeBundleJson(semester: store.selectedSemesterFilter)
                : cachedMyBundleJson
            GradeQrCodeSheetView(
                myBundleJson: resolvedBundleJson,
                studentDisplayName: studentDisplayName,
                semesterLabel: store.selectedSemesterFilter,
                initialMode: mode,
                onScannedPreview: { preview in
                    qrSheetMode = nil
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                        pendingIncomingGrade = preview
                    }
                },
                onClose: {
                    qrSheetMode = nil
                }
            )
        }
        .sheet(item: $pendingIncomingGrade) { preview in
            IncomingGradeConfirmSheetView(
                preview: preview,
                onConfirm: {
                    let imported = store.importFriendSchedule(from: preview)
                    store.selectedFriendScheduleId = imported.id
                    pendingIncomingGrade = nil
                },
                onCancel: {
                    pendingIncomingGrade = nil
                }
            )
        }
        .fileImporter(
            isPresented: $showFileImporter,
            allowedContentTypes: [.ufopGrade, .json, .plainText, .data],
            allowsMultipleSelection: false
        ) { result in
            handleFileImportResult(result)
        }
        .confirmationDialog(
            "Aplicar modelo de grade?",
            isPresented: Binding(
                get: { pendingTemplateConfirm != nil },
                set: { if !$0 { pendingTemplateConfirm = nil } }
            ),
            titleVisibility: .visible
        ) {
            if let template = pendingTemplateConfirm {
                Button("Aplicar \(template.code) · \(template.name)", role: .destructive) {
                    _ = store.applyUfopTemplate(templateId: template.id, semester: store.selectedSemesterFilter)
                    pendingTemplateConfirm = nil
                }
            }
            Button("Cancelar", role: .cancel) {
                pendingTemplateConfirm = nil
            }
        } message: {
            Text("Isso substituirá as disciplinas do semestre \(store.selectedSemesterFilter) pelo modelo de grade escolhido.")
        }
        .confirmationDialog(
            "Remover grade de amigo?",
            isPresented: Binding(
                get: { pendingRemoveFriend != nil },
                set: { if !$0 { pendingRemoveFriend = nil } }
            ),
            titleVisibility: .visible
        ) {
            if let friendToDelete = pendingRemoveFriend {
                Button("Remover \(friendToDelete.friendName)", role: .destructive) {
                    store.removeFriendSchedule(id: friendToDelete.id)
                    pendingRemoveFriend = nil
                }
            }
            Button("Cancelar", role: .cancel) {
                pendingRemoveFriend = nil
            }
        } message: {
            Text("A grade salva deste colega será removida do aplicativo.")
        }
        .alert(
            "Não foi possível importar",
            isPresented: Binding(
                get: { importErrorMessage != nil },
                set: { if !$0 { importErrorMessage = nil } }
            )
        ) {
            Button("OK", role: .cancel) {
                importErrorMessage = nil
            }
        } message: {
            Text(importErrorMessage ?? "Arquivo .ufopgrade inválido.")
        }
    }

    // MARK: - Import & Navigation Helpers

    private func handleFileImportResult(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let error):
            importErrorMessage = error.localizedDescription
        case .success(let urls):
            guard let url = urls.first else { return }
            do {
                let rawText = try UfopGradeCodec.readFileSafely(from: url)
                let label = url.lastPathComponent.isEmpty ? "Arquivo .ufopgrade" : url.lastPathComponent
                let preview = try UfopGradeCodec.parseAndValidatePreview(rawText, sourceLabel: label)
                pendingIncomingGrade = preview
            } catch {
                importErrorMessage = error.localizedDescription
            }
        }
    }

    private func friendMeetingRequest(for cell: TimetableSlotCell, course: FriendCourseEntry?) -> CampusMapMeetingRequest {
        let weekdayMap: [String: UInt32] = ["SEG": 1, "TER": 2, "QUA": 3, "QUI": 4, "SEX": 5, "SÁB": 6, "DOM": 7]
        let weekday = weekdayMap[cell.weekdayShort] ?? 1
        let startTime = CampusStore.normalizeTimeString(
            cell.timeRange.components(separatedBy: "–").first ?? ""
        )
        return CampusMapMeetingRequest(
            courseCode: course?.code ?? "",
            section: "",
            weekday: weekday,
            startTime: startTime,
            fallbackBuildingRaw: cell.roomLabel
        )
    }

    private func quickCheckInDetail(for cell: TimetableSlotCell) -> ClassCheckInDetail? {
        let dayMap = ["SEG": 0, "TER": 1, "QUA": 2, "QUI": 3, "SEX": 4, "SÁB": 5]
        let offset = dayMap[cell.weekdayShort] ?? 0
        let weekDates = CampusStore.mondayToSundayDates(containing: Date())
        let targetIso = offset < weekDates.count ? CampusStore.isoString(from: weekDates[offset]) : CampusStore.todayIsoDateString()
        store.selectAgendaDate(targetIso)
        return store.getClassCheckInDetail(agendaItemId: "lecture-\(cell.id)@\(targetIso)")
            ?? store.getClassCheckInDetail(agendaItemId: "lecture-\(cell.id)")
    }

    private func meetingRequest(for cell: TimetableSlotCell) -> CampusMapMeetingRequest {
        let detail = store.getDisciplineDetail(disciplineId: cell.disciplineId)
        let slotMeta = store.courseScheduleSlots.first { $0.slotId == cell.id }
        let weekdayMap: [String: UInt32] = ["SEG": 1, "TER": 2, "QUA": 3, "QUI": 4, "SEX": 5, "SÁB": 6, "DOM": 7]
        let weekday = UInt32(slotMeta?.dayOfWeek ?? Int(weekdayMap[cell.weekdayShort] ?? 1))
        let startTime = CampusStore.normalizeTimeString(
            slotMeta?.startTime ?? cell.timeRange.components(separatedBy: "–").first ?? ""
        )
        let fallback: String = {
            if let slotMeta {
                let r = slotMeta.room.trimmingCharacters(in: .whitespacesAndNewlines)
                if r.isEmpty { return slotMeta.building }
                return slotMeta.building.isEmpty ? r : "\(slotMeta.building) · \(r)"
            }
            return cell.roomLabel
        }()
        return CampusMapMeetingRequest(
            courseCode: detail?.summary.code ?? "",
            section: store.turmaByCourseId[cell.disciplineId] ?? "",
            weekday: weekday,
            startTime: startTime,
            fallbackBuildingRaw: fallback
        )
    }

    private func meetingRequest(for detail: ClassCheckInDetail) -> CampusMapMeetingRequest {
        let disc = store.disciplines.first(where: { $0.id == detail.disciplineId })
        let parsedDate = CampusStore.parseIsoDate(store.selectedDateIso) ?? Date()
        let weekday = UInt32(CampusStore.isoWeekdayIndex(from: parsedDate))
        let startTime = CampusStore.normalizeTimeString(
            detail.timeRange.components(separatedBy: "–").first ?? detail.timeRange
        )
        return CampusMapMeetingRequest(
            courseCode: disc?.code ?? "",
            section: store.turmaByCourseId[detail.disciplineId] ?? "",
            weekday: weekday,
            startTime: startTime,
            fallbackBuildingRaw: detail.location
        )
    }
}

#Preview("TimetableGridView") {
    TimetableGridView(store: CampusStore(), onClose: {})
}
