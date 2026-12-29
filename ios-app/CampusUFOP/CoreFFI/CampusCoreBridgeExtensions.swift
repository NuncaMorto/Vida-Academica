import Foundation
#if canImport(WidgetKit)
import WidgetKit
#endif

// MARK: - Persistent Encrypted State & Agenda Intelligence Models

internal struct PersistedCampusState: Codable {
    var schemaVersion: Int = 7
    var studentProfile: StudentProfile
    var selectedSemesterFilter: String
    var activeCampusId: String
    var disciplines: [DisciplineSummaryCard]
    var courseScheduleSlots: [CourseScheduleSlotItem]
    var timetableSlots: [TimetableSlotCell]
    var assessmentsByDiscipline: [String: [AssessmentItem]]
    var notesByDiscipline: [String: String]
    var agendaItemsByDate: [String: [AgendaTimelineItem]]
    var recordedStatusByAgendaItem: [String: AttendanceStatus]
    var absenceHistoryBySession: [String: AbsenceHistoryEntry]
    var transcriptEntries: [TranscriptCourseEntry]
    var isEadByCourseId: [String: Bool]
    var turmaByCourseId: [String: String]
    var dynamicGridCompletedByMatrix: [String: [String]]?
    var dynamicGridOverridesByMatrix: [String: [String: DynamicCourseOverride]]?
    var dynamicGridRuleSettings: DynamicGridRuleSettings?
    var friendSchedules: [FriendSchedule]?
    var attendanceIndicatorStyle: String?
    var selectedCurriculumVersionsByCourse: [String: String]?
    var notificationPreferences: NotificationPreferences?

    enum CodingKeys: String, CodingKey {
        case schemaVersion
        case studentProfile
        case selectedSemesterFilter
        case activeCampusId
        case disciplines
        case courseScheduleSlots
        case timetableSlots
        case assessmentsByDiscipline
        case notesByDiscipline
        case agendaItemsByDate
        case recordedStatusByAgendaItem
        case absenceHistoryBySession
        case transcriptEntries
        case isEadByCourseId
        case turmaByCourseId
        case dynamicGridCompletedByMatrix
        case dynamicGridOverridesByMatrix
        case dynamicGridRuleSettings
        case friendSchedules
        case attendanceIndicatorStyle
        case selectedCurriculumVersionsByCourse
        case notificationPreferences
    }

    init(
        schemaVersion: Int = 7,
        studentProfile: StudentProfile,
        selectedSemesterFilter: String,
        activeCampusId: String,
        disciplines: [DisciplineSummaryCard],
        courseScheduleSlots: [CourseScheduleSlotItem],
        timetableSlots: [TimetableSlotCell],
        assessmentsByDiscipline: [String: [AssessmentItem]],
        notesByDiscipline: [String: String],
        agendaItemsByDate: [String: [AgendaTimelineItem]],
        recordedStatusByAgendaItem: [String: AttendanceStatus],
        absenceHistoryBySession: [String: AbsenceHistoryEntry],
        transcriptEntries: [TranscriptCourseEntry],
        isEadByCourseId: [String: Bool],
        turmaByCourseId: [String: String],
        dynamicGridCompletedByMatrix: [String: [String]]?,
        dynamicGridOverridesByMatrix: [String: [String: DynamicCourseOverride]]? = nil,
        dynamicGridRuleSettings: DynamicGridRuleSettings? = nil,
        friendSchedules: [FriendSchedule]?,
        attendanceIndicatorStyle: String? = "BADGE",
        selectedCurriculumVersionsByCourse: [String: String]? = nil,
        notificationPreferences: NotificationPreferences? = NotificationPreferences()
    ) {
        self.schemaVersion = schemaVersion
        self.studentProfile = studentProfile
        self.selectedSemesterFilter = selectedSemesterFilter
        self.activeCampusId = activeCampusId
        self.disciplines = disciplines
        self.courseScheduleSlots = courseScheduleSlots
        self.timetableSlots = timetableSlots
        self.assessmentsByDiscipline = assessmentsByDiscipline
        self.notesByDiscipline = notesByDiscipline
        self.agendaItemsByDate = agendaItemsByDate
        self.recordedStatusByAgendaItem = recordedStatusByAgendaItem
        self.absenceHistoryBySession = absenceHistoryBySession
        self.transcriptEntries = transcriptEntries
        self.isEadByCourseId = isEadByCourseId
        self.turmaByCourseId = turmaByCourseId
        self.dynamicGridCompletedByMatrix = dynamicGridCompletedByMatrix
        self.dynamicGridOverridesByMatrix = dynamicGridOverridesByMatrix
        self.dynamicGridRuleSettings = dynamicGridRuleSettings
        self.friendSchedules = friendSchedules
        self.attendanceIndicatorStyle = attendanceIndicatorStyle
        self.selectedCurriculumVersionsByCourse = selectedCurriculumVersionsByCourse
        self.notificationPreferences = notificationPreferences
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        self.schemaVersion = try container.decodeIfPresent(Int.self, forKey: .schemaVersion) ?? 1
        self.studentProfile = try container.decode(StudentProfile.self, forKey: .studentProfile)
        self.selectedSemesterFilter = try container.decodeIfPresent(String.self, forKey: .selectedSemesterFilter) ?? "2026.2"
        self.activeCampusId = try container.decodeIfPresent(String.self, forKey: .activeCampusId) ?? "op_cruzeiro"
        self.disciplines = try container.decodeIfPresent([DisciplineSummaryCard].self, forKey: .disciplines) ?? []
        self.courseScheduleSlots = try container.decodeIfPresent([CourseScheduleSlotItem].self, forKey: .courseScheduleSlots) ?? []
        self.timetableSlots = try container.decodeIfPresent([TimetableSlotCell].self, forKey: .timetableSlots) ?? []
        self.assessmentsByDiscipline = try container.decodeIfPresent([String: [AssessmentItem]].self, forKey: .assessmentsByDiscipline) ?? [:]
        self.notesByDiscipline = try container.decodeIfPresent([String: String].self, forKey: .notesByDiscipline) ?? [:]
        self.agendaItemsByDate = try container.decodeIfPresent([String: [AgendaTimelineItem]].self, forKey: .agendaItemsByDate) ?? [:]
        self.recordedStatusByAgendaItem = try container.decodeIfPresent([String: AttendanceStatus].self, forKey: .recordedStatusByAgendaItem) ?? [:]
        self.absenceHistoryBySession = try container.decodeIfPresent([String: AbsenceHistoryEntry].self, forKey: .absenceHistoryBySession) ?? [:]
        self.transcriptEntries = try container.decodeIfPresent([TranscriptCourseEntry].self, forKey: .transcriptEntries) ?? []
        self.isEadByCourseId = try container.decodeIfPresent([String: Bool].self, forKey: .isEadByCourseId) ?? [:]
        self.turmaByCourseId = try container.decodeIfPresent([String: String].self, forKey: .turmaByCourseId) ?? [:]
        self.dynamicGridCompletedByMatrix = try container.decodeIfPresent([String: [String]].self, forKey: .dynamicGridCompletedByMatrix)
        self.dynamicGridOverridesByMatrix = try container.decodeIfPresent([String: [String: DynamicCourseOverride]].self, forKey: .dynamicGridOverridesByMatrix)
        self.dynamicGridRuleSettings = try container.decodeIfPresent(DynamicGridRuleSettings.self, forKey: .dynamicGridRuleSettings)
        self.friendSchedules = try container.decodeIfPresent([FriendSchedule].self, forKey: .friendSchedules)
        self.attendanceIndicatorStyle = try container.decodeIfPresent(String.self, forKey: .attendanceIndicatorStyle)
        self.selectedCurriculumVersionsByCourse = try container.decodeIfPresent([String: String].self, forKey: .selectedCurriculumVersionsByCourse)
        self.notificationPreferences = try container.decodeIfPresent(NotificationPreferences.self, forKey: .notificationPreferences)
    }
}

public struct AgendaClassSpotlight: Equatable, Sendable {
    public let item: AgendaTimelineItem
    public let dateIso: String
    public let dayLabel: String
    public let isOngoing: Bool
}

public struct AcademicTermBannerInfo: Equatable, Sendable {
    public let badge: String
    public let title: String
    public let detail: String
    public let isRecessOrBreak: Bool
}

// MARK: - CampusStore Async Serial Persistence & Widget Snapshot Sync

public extension CampusStore {

    internal static var encryptedStateFileUrl: URL {
        let fm = FileManager.default
        let appSupport = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first ?? fm.temporaryDirectory
        let dir = appSupport.appendingPathComponent("VidaAcademicaUFOP", isDirectory: true)
        if !fm.fileExists(atPath: dir.path) {
            try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        }
        return dir.appendingPathComponent("campus_ufop_state.enc")
    }

    internal static var encryptedStateBackupFileUrl: URL {
        let primary = encryptedStateFileUrl
        return primary.deletingLastPathComponent().appendingPathComponent("campus_ufop_state.enc.bak")
    }

    internal func capturePersistedState() -> PersistedCampusState {
        PersistedCampusState(
            studentProfile: studentProfile,
            selectedSemesterFilter: selectedSemesterFilter,
            activeCampusId: activeCampus.id,
            disciplines: disciplines,
            courseScheduleSlots: courseScheduleSlots,
            timetableSlots: timetableSlots,
            assessmentsByDiscipline: assessmentsByDiscipline,
            notesByDiscipline: notesByDiscipline,
            agendaItemsByDate: agendaItemsByDate,
            recordedStatusByAgendaItem: recordedStatusByAgendaItem,
            absenceHistoryBySession: absenceHistoryBySession,
            transcriptEntries: transcriptEntries,
            isEadByCourseId: isEadByCourseId,
            turmaByCourseId: turmaByCourseId,
            dynamicGridCompletedByMatrix: dynamicGridCompletedByMatrix,
            dynamicGridOverridesByMatrix: dynamicGridOverridesByMatrix,
            dynamicGridRuleSettings: dynamicGridRuleSettings,
            friendSchedules: friendSchedules,
            attendanceIndicatorStyle: attendanceIndicatorStyle,
            selectedCurriculumVersionsByCourse: selectedCurriculumVersionsByCourse,
            notificationPreferences: notificationPreferences
        )
    }

    func persistEncryptedState() {
        guard hasCompletedInit, !persistenceBlockedDueToLoadError else { return }
        let snapshot = capturePersistedState()
        enqueuePersistence(snapshot)
        CampusNotificationScheduler.shared.scheduleDebouncedReschedule(for: self)
    }

    /// Drena sincronamente a fila serial de persistência, garantindo que o estado mais recente
    /// foi gravado em disco e sincronizado com o snapshot do widget antes de background/backup/reset.
    func flush() {
        persistenceQueue.sync {
            self.drainPendingPersistenceOnQueue()
        }
    }

    func syncSharedWidgetSnapshot() {
        let snapshot = capturePersistedState()
        persistenceQueue.async {
            Self.writeSharedWidgetSnapshot(from: snapshot)
        }
    }

    internal func clearPendingPersistence() {
        pendingPersistenceLock.lock()
        pendingPersistenceSnapshot = nil
        pendingPersistenceLock.unlock()
        persistenceQueue.sync {}
    }

    private func enqueuePersistence(_ snapshot: PersistedCampusState) {
        var shouldSchedule = false
        pendingPersistenceLock.lock()
        pendingPersistenceSnapshot = snapshot
        if !isPersistenceDrainScheduled {
            isPersistenceDrainScheduled = true
            shouldSchedule = true
        }
        pendingPersistenceLock.unlock()

        if shouldSchedule {
            persistenceQueue.async { [weak self] in
                guard let self else { return }
                self.drainPendingPersistenceOnQueue()
            }
        }
    }

    private func drainPendingPersistenceOnQueue() {
        while true {
            pendingPersistenceLock.lock()
            guard let snapshot = pendingPersistenceSnapshot else {
                isPersistenceDrainScheduled = false
                pendingPersistenceLock.unlock()
                return
            }
            pendingPersistenceSnapshot = nil
            pendingPersistenceLock.unlock()

            Self.writeEncryptedState(snapshot)
            Self.writeSharedWidgetSnapshot(from: snapshot)
        }
    }

    private static func writeEncryptedState(_ snapshot: PersistedCampusState) {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys]
        guard let data = try? encoder.encode(snapshot),
              let json = String(data: data, encoding: .utf8),
              let encrypted = try? CampusCryptoEngine.encryptStatePayload(json) else {
            return
        }

        let fm = FileManager.default
        let primaryUrl = encryptedStateFileUrl
        let backupUrl = encryptedStateBackupFileUrl
        if fm.fileExists(atPath: primaryUrl.path),
           let attrs = try? fm.attributesOfItem(atPath: primaryUrl.path),
           let size = (attrs[.size] as? NSNumber)?.int64Value,
           size > 2,
           let existingPayload = try? String(contentsOf: primaryUrl, encoding: .utf8) {
            try? existingPayload.write(to: backupUrl, atomically: true, encoding: .utf8)
            #if os(iOS)
            try? (backupUrl as NSURL).setResourceValue(
                URLFileProtection.completeUntilFirstUserAuthentication,
                forKey: .fileProtectionKey
            )
            #endif
        }

        try? encrypted.write(to: primaryUrl, atomically: true, encoding: .utf8)
        #if os(iOS)
        try? (primaryUrl as NSURL).setResourceValue(
            URLFileProtection.completeUntilFirstUserAuthentication,
            forKey: .fileProtectionKey
        )
        #endif
    }

    private static func writeSharedWidgetSnapshot(from snapshot: PersistedCampusState) {
        let activeSem = snapshot.selectedSemesterFilter.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? "2026.2"
            : snapshot.selectedSemesterFilter
        let semDisciplines = snapshot.disciplines.filter { $0.semester == activeSem }
        let discById = Dictionary(semDisciplines.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        let semCourseIds = Set(discById.keys)

        let sharedSlots: [WidgetSharedCourseSlot] = snapshot.courseScheduleSlots.compactMap { slot in
            guard semCourseIds.contains(slot.courseId), let disc = discById[slot.courseId] else { return nil }
            let isEad: Bool = {
                if let flag = snapshot.isEadByCourseId[disc.id], flag { return true }
                let loc = disc.location.lowercased()
                return loc.contains("ead") || loc.contains("distância") || loc.contains("distancia")
            }()
            return WidgetSharedCourseSlot(
                slotId: slot.slotId,
                courseId: slot.courseId,
                courseName: disc.name,
                dayOfWeek: slot.dayOfWeek,
                startTime: slot.startTime,
                endTime: slot.endTime,
                building: slot.building,
                room: slot.room,
                shortLocation: slot.shortLocation,
                fallbackLocation: disc.location,
                isEad: isEad
            )
        }

        var statuses: [WidgetSharedSessionStatus] = []
        var seenStatusKeys = Set<String>()
        for (dateIso, items) in snapshot.agendaItemsByDate {
            for item in items where item.kind == .lecture {
                let status = snapshot.recordedStatusByAgendaItem[item.id] ?? item.attendanceStatus
                let cid = item.disciplineId ?? ""
                let key = "\(dateIso)|\(item.id)|\(cid)|\(item.startTime)"
                if !seenStatusKeys.contains(key) {
                    seenStatusKeys.insert(key)
                    statuses.append(
                        WidgetSharedSessionStatus(
                            dateIso: dateIso,
                            slotId: item.id,
                            courseId: cid,
                            startTime: item.startTime,
                            statusRaw: status.rawValue
                        )
                    )
                }
            }
        }
        for (agendaKey, status) in snapshot.recordedStatusByAgendaItem where agendaKey.hasPrefix("lecture-") {
            let trimmed = String(agendaKey.dropFirst("lecture-".count))
            let parts = trimmed.components(separatedBy: "@")
            guard parts.count == 2 else { continue }
            let slotId = parts[0]
            let dateIso = parts[1]
            let matchedSlot = snapshot.courseScheduleSlots.first { $0.slotId == slotId }
            let cid = matchedSlot?.courseId ?? ""
            let start = matchedSlot?.startTime ?? ""
            let dedupKey = "\(dateIso)|\(slotId)|\(cid)|\(start)"
            if !seenStatusKeys.contains(dedupKey) {
                seenStatusKeys.insert(dedupKey)
                statuses.append(
                    WidgetSharedSessionStatus(
                        dateIso: dateIso,
                        slotId: slotId,
                        courseId: cid,
                        startTime: start,
                        statusRaw: status.rawValue
                    )
                )
            }
        }

        let allDiscById = Dictionary(snapshot.disciplines.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        let sharedAssessments: [WidgetSharedAssessment] = snapshot.assessmentsByDiscipline.values
            .flatMap { $0 }
            .map { item in
                let disc = allDiscById[item.courseId]
                return WidgetSharedAssessment(
                    id: item.id,
                    courseId: item.courseId,
                    courseCode: disc?.code ?? "",
                    courseName: disc?.name ?? "",
                    title: item.title,
                    kind: item.kind,
                    dueDate: item.dueDate,
                    dueTime: item.dueTime,
                    completed: item.completed
                )
            }

        let payload = WidgetSharedSnapshotPayload(
            activeSemester: activeSem,
            slots: sharedSlots,
            sessionStatuses: statuses,
            assessments: sharedAssessments
        )
        CampusWidgetSnapshotStore.save(payload)
        #if canImport(WidgetKit)
        WidgetCenter.shared.reloadAllTimelines()
        #endif
    }
}
