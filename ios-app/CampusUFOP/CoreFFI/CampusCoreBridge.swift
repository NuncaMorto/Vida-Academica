import Foundation

// MARK: - Reactive CampusStore (@Observable UniFFI Bridge + UFOP 2026.2+ Engine)

public struct MapInactivityResetPrefs: Codable, Equatable, Sendable {
    public var resetSelectionAndFilters: Bool
    public var resetCameraAndFloor: Bool
    public var resetToDefaultCampus: Bool

    public init(
        resetSelectionAndFilters: Bool = true,
        resetCameraAndFloor: Bool = true,
        resetToDefaultCampus: Bool = false
    ) {
        self.resetSelectionAndFilters = resetSelectionAndFilters
        self.resetCameraAndFloor = resetCameraAndFloor
        self.resetToDefaultCampus = resetToDefaultCampus
    }

    public var hasAnyResetEnabled: Bool {
        resetSelectionAndFilters || resetCameraAndFloor || resetToDefaultCampus
    }
}

public enum CampusUiBreadcrumbs {
    private static let maxEntries = 32
    private static let lock = NSLock()
    private nonisolated(unsafe) static var entries: [String] = []

    public static func record(_ category: String, _ action: String) {
        let cleanCategory = String(category.trimmingCharacters(in: .whitespacesAndNewlines).prefix(32))
        let cleanAction = String(action.trimmingCharacters(in: .whitespacesAndNewlines).prefix(64))
        guard !cleanCategory.isEmpty, !cleanAction.isEmpty else { return }
        lock.lock()
        defer { lock.unlock() }
        if entries.count >= maxEntries {
            entries.removeFirst()
        }
        entries.append("\(cleanCategory):\(cleanAction)")
    }

    public static func snapshot() -> [String] {
        lock.lock()
        defer { lock.unlock() }
        return entries
    }

    public static func clear() {
        lock.lock()
        defer { lock.unlock() }
        entries.removeAll()
    }
}

@Observable
public final class CampusStore {
    // Estado global compartilhado entre as abas Agenda, Disciplinas, Atividades e Perfil
    public var selectedDateIso: String = "2026-11-17"
    public var selectedDepartmentFilter: String = "Todos os departamentos"
    public var selectedSemesterFilter: String = "2026.2"
    public var selectedTimetableFilter: String = "Minha grade"

    public var studentProfile: StudentProfile = StudentProfile()
    public var transcriptEntries: [TranscriptCourseEntry] = []
    public var isEadByCourseId: [String: Bool] = [:]
    public var turmaByCourseId: [String: String] = [:]
    public var dynamicGridCompletedByMatrix: [String: [String]] = [:]
    public var dynamicGridOverridesByMatrix: [String: [String: DynamicCourseOverride]] = [:]
    public var dynamicGridRuleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    public var selectedCurriculumVersionsByCourse: [String: String] = [:]
    public var attendanceIndicatorStyle: String = "BADGE"
    public var notificationPreferences: NotificationPreferences = NotificationPreferences()

    public var disciplinesLayoutMode: String {
        didSet { UserDefaults.standard.set(disciplinesLayoutMode, forKey: "campus.ufop.disciplinesLayoutMode") }
    }

    public var timetableOrientation: String {
        didSet { UserDefaults.standard.set(timetableOrientation, forKey: "campus.ufop.timetableOrientation") }
    }

    public var timetableReducedMode: Bool {
        didSet { UserDefaults.standard.set(timetableReducedMode, forKey: "campus.ufop.timetableReducedMode") }
    }

    public var timetableFullDayGrid: Bool {
        didSet { UserDefaults.standard.set(timetableFullDayGrid, forKey: "campus.ufop.timetableFullDayGrid") }
    }

    public var timetableModalHorizontal: Bool {
        didSet { UserDefaults.standard.set(timetableModalHorizontal, forKey: "campus.ufop.timetableModalHorizontal") }
    }

    public var timetableEmbeddedHorizontal: Bool {
        didSet {
            UserDefaults.standard.set(timetableEmbeddedHorizontal, forKey: "campus.ufop.timetableEmbeddedHorizontal")
            UserDefaults.standard.set(timetableEmbeddedHorizontal ? "horizontal" : "vertical", forKey: "campus.ufop.timetableOrientation")
        }
    }

    public var mapInactivityResetPrefs: MapInactivityResetPrefs {
        didSet {
            if let encoded = try? JSONEncoder().encode(mapInactivityResetPrefs) {
                UserDefaults.standard.set(encoded, forKey: "campus.ufop.mapInactivityResetPrefs")
            }
        }
    }

    public var dynamicGridOrientation: String {
        didSet { UserDefaults.standard.set(dynamicGridOrientation, forKey: "campus.ufop.dynamicGridOrientation") }
    }

    public var guidedTourCompleted: Bool {
        didSet { UserDefaults.standard.set(guidedTourCompleted, forKey: "campus.ufop.guidedTourCompleted") }
    }

    public var lastSeenReleaseVersion: String {
        didSet { UserDefaults.standard.set(lastSeenReleaseVersion, forKey: "campus.ufop.lastSeenReleaseVersion") }
    }

    public internal(set) var disciplines: [DisciplineSummaryCard] = []
    public internal(set) var assessmentsByDiscipline: [String: [AssessmentItem]] = [:]
    public internal(set) var notesByDiscipline: [String: String] = [:]
    public internal(set) var agendaItemsByDate: [String: [AgendaTimelineItem]] = [:]
    public internal(set) var timetableSlots: [TimetableSlotCell] = []
    public internal(set) var courseScheduleSlots: [CourseScheduleSlotItem] = []
    public internal(set) var activeTemplateId: String? = nil
    public internal(set) var academicActivities: [AcademicActivityItem] = []
    public internal(set) var campuses: [UfopCampusInfo] = []
    public internal(set) var calendarEvents: [AcademicCalendarEvent] = []
    public internal(set) var friendSchedules: [FriendSchedule] = []
    public var selectedFriendScheduleId: String? = nil
    public var requestedTimetablePresentation: Bool = false
    public var requestedStudiesSegment: StudiesSegment? = nil

    /// Rastreia o status anteriormente salvo por item de agenda para garantir idempotência
    /// na transição entre `.attending`, `.absent` e `.cancelled`.
    internal var recordedStatusByAgendaItem: [String: AttendanceStatus] = [:]

    /// Sprint 4: Histórico de marcações (`.absent` / `.cancelled`) por sessão (`agendaItemId`).
    public internal(set) var absenceHistoryBySession: [String: AbsenceHistoryEntry] = [:]

    /// Trava de persistência ativada quando arquivos locais existentes não puderam ser carregados/descriptografados.
    public internal(set) var persistenceBlockedDueToLoadError: Bool = false
    public internal(set) var persistenceLoadErrorMessage: String? = nil
    public internal(set) var quarantinedStateFilenames: [String] = []

    internal var hasCompletedInit: Bool = false

    @ObservationIgnored
    internal let persistenceQueue = DispatchQueue(
        label: "io.github.nuncamorto.vidaacademica.persistence",
        qos: .utility
    )
    @ObservationIgnored
    internal let pendingPersistenceLock = NSLock()
    @ObservationIgnored
    internal var pendingPersistenceSnapshot: PersistedCampusState? = nil
    @ObservationIgnored
    internal var isPersistenceDrainScheduled: Bool = false

    public init() {
        let defaults = UserDefaults.standard
        let legacyOrientation = defaults.string(forKey: "campus.ufop.timetableOrientation") ?? "vertical"
        self.disciplinesLayoutMode = defaults.string(forKey: "campus.ufop.disciplinesLayoutMode") ?? "grid"
        self.timetableOrientation = legacyOrientation
        self.timetableReducedMode = defaults.bool(forKey: "campus.ufop.timetableReducedMode")
        self.timetableFullDayGrid = defaults.bool(forKey: "campus.ufop.timetableFullDayGrid")
        if defaults.object(forKey: "campus.ufop.timetableModalHorizontal") != nil {
            self.timetableModalHorizontal = defaults.bool(forKey: "campus.ufop.timetableModalHorizontal")
        } else {
            self.timetableModalHorizontal = true
        }
        if defaults.object(forKey: "campus.ufop.timetableEmbeddedHorizontal") != nil {
            self.timetableEmbeddedHorizontal = defaults.bool(forKey: "campus.ufop.timetableEmbeddedHorizontal")
        } else {
            self.timetableEmbeddedHorizontal = (legacyOrientation == "horizontal")
        }
        if let mapResetData = defaults.data(forKey: "campus.ufop.mapInactivityResetPrefs"),
           let decodedMapReset = try? JSONDecoder().decode(MapInactivityResetPrefs.self, from: mapResetData) {
            self.mapInactivityResetPrefs = decodedMapReset
        } else {
            self.mapInactivityResetPrefs = MapInactivityResetPrefs()
        }
        self.dynamicGridOrientation = defaults.string(forKey: "campus.ufop.dynamicGridOrientation") ?? "horizontal"
        self.guidedTourCompleted = defaults.bool(forKey: "campus.ufop.guidedTourCompleted")
        self.lastSeenReleaseVersion = defaults.string(forKey: "campus.ufop.lastSeenReleaseVersion") ?? ""
        self.attendanceIndicatorStyle = Self.normalizeAttendanceIndicatorStyle(
            defaults.string(forKey: "campus.ufop.attendanceIndicatorStyle")
        )
        if let notifData = defaults.data(forKey: "campus.ufop.notificationPreferences"),
           let decodedNotif = try? JSONDecoder().decode(NotificationPreferences.self, from: notifData) {
            self.notificationPreferences = decodedNotif.normalized()
        } else {
            self.notificationPreferences = NotificationPreferences()
        }
        if let savedVersions = defaults.dictionary(forKey: "campus.ufop.selectedCurriculumVersionsByCourse") as? [String: String] {
            var normalized: [String: String] = [:]
            for (k, v) in savedVersions {
                let cleanKey = k.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                let cleanVal = v.trimmingCharacters(in: .whitespacesAndNewlines)
                if !cleanKey.isEmpty && !cleanVal.isEmpty {
                    normalized[cleanKey] = cleanVal
                }
            }
            self.selectedCurriculumVersionsByCourse = normalized
        }

        seedUFOP2026_2Data()
        loadPersistedEncryptedStateIfAvailable()
        ensureOfficialCalendarEventsLoaded()
        self.selectedDateIso = Self.todayIsoDateString()
        self.hasCompletedInit = true
    }


    internal static func resolveDepartmentMetadata(from rawDepartment: String) -> (id: String, label: String, codePrefix: String, defaultColorKey: DepartmentColorKey) {
        let normalized = CampusPortugueseTextNormalizer.stripDiacriticsLower(rawDepartment)

        if normalized == "comp" || normalized.contains("comput") || normalized.contains("decom") || normalized.contains("decsi") {
            return ("comp", "Computação", "BCC", .compPurple)
        }
        if normalized == "phys" || normalized.contains("fis") || normalized.contains("phys") {
            return ("phys", "Física", "FIS", .physicsAmber)
        }
        return ("math", "Matemática", "MAT", .mathBlue)
    }

    internal static let weekMetadata: [(iso: String, short: String, num: String, fullHeader: String)] = [
        ("2026-11-16", "SEG", "16", "Segunda-feira, 16 de novembro"),
        ("2026-11-17", "TER", "17", "Terça-feira, 17 de novembro"),
        ("2026-11-18", "QUA", "18", "Quarta-feira, 18 de novembro"),
        ("2026-11-19", "QUI", "19", "Quinta-feira, 19 de novembro"),
        ("2026-11-20", "SEX", "20", "Sexta-feira, 20 de novembro"),
        ("2026-11-21", "SÁB", "21", "Sábado, 21 de novembro"),
        ("2026-11-22", "DOM", "22", "Domingo, 22 de novembro")
    ]

    public static func normalizeAttendanceIndicatorStyle(_ raw: String?) -> String {
        let cleaned = raw?.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() ?? ""
        return cleaned == "CARD_BORDER" ? "CARD_BORDER" : "BADGE"
    }

    /// Extrai somente a sigla do departamento antes de separadores (`·`, `-`, `–`, `—` ou `/`).
    /// Exemplo: `"DECOM · Ciência da Computação"` -> `"DECOM"`.
    public static func departmentAcronym(from raw: String) -> String {
        CampusPortugueseTextNormalizer.extractDepartmentAcronym(raw)
    }

    public func setAttendanceIndicatorStyle(_ style: String) {
        let normalized = Self.normalizeAttendanceIndicatorStyle(style)
        guard attendanceIndicatorStyle != normalized else { return }
        attendanceIndicatorStyle = normalized
        UserDefaults.standard.set(normalized, forKey: "campus.ufop.attendanceIndicatorStyle")
        persistEncryptedState()
    }

    public func setNotificationPreferences(_ prefs: NotificationPreferences) {
        let normalized = prefs.normalized()
        guard notificationPreferences != normalized else { return }
        notificationPreferences = normalized
        if let encoded = try? JSONEncoder().encode(normalized) {
            UserDefaults.standard.set(encoded, forKey: "campus.ufop.notificationPreferences")
        }
        persistEncryptedState()
        CampusNotificationScheduler.shared.rescheduleAll(from: self)
    }

    public func selectedCurriculumVersion(for courseCode: String) -> String? {
        let key = courseCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard !key.isEmpty else { return nil }
        return selectedCurriculumVersionsByCourse[key]
    }

    public func setSelectedCurriculumVersion(_ version: String, for courseCode: String) {
        let key = courseCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let cleanVersion = version.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !key.isEmpty else { return }
        if cleanVersion.isEmpty {
            guard selectedCurriculumVersionsByCourse[key] != nil else { return }
            selectedCurriculumVersionsByCourse.removeValue(forKey: key)
        } else {
            guard selectedCurriculumVersionsByCourse[key] != cleanVersion else { return }
            selectedCurriculumVersionsByCourse[key] = cleanVersion
        }
        UserDefaults.standard.set(selectedCurriculumVersionsByCourse, forKey: "campus.ufop.selectedCurriculumVersionsByCourse")
        persistEncryptedState()
    }

    private static let isoDateParser: DateFormatter = {
        let parser = DateFormatter()
        parser.locale = Locale(identifier: "en_US_POSIX")
        parser.dateFormat = "yyyy-MM-dd"
        return parser
    }()

    private static let ptBrFullDateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "pt_BR")
        formatter.dateFormat = "EEEE, dd 'de' MMMM"
        return formatter
    }()

    internal static func fullPortugueseDateLabel(for dateIso: String) -> String {
        if let match = weekMetadata.first(where: { $0.iso == dateIso }) {
            return match.fullHeader
        }
        if let parsed = isoDateParser.date(from: dateIso) {
            let raw = ptBrFullDateFormatter.string(from: parsed)
            return raw.prefix(1).uppercased() + raw.dropFirst()
        }
        return dateIso.isEmpty ? "Terça-feira, 17 de novembro" : dateIso
    }

    internal static func weekdayMetadata(for dayOfWeek: Int) -> (shortLabel: String, slug: String, isoDate: String) {
        switch dayOfWeek {
        case 1:
            return ("SEG", "seg", "2026-11-16")
        case 2:
            return ("TER", "ter", "2026-11-17")
        case 3:
            return ("QUA", "qua", "2026-11-18")
        case 4:
            return ("QUI", "qui", "2026-11-19")
        case 5:
            return ("SEX", "sex", "2026-11-20")
        case 6:
            return ("SÁB", "sab", "2026-11-21")
        default:
            return ("DOM", "dom", "2026-11-22")
        }
    }

    internal static func normalizeTimeString(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "" }
        let parts = trimmed.split(separator: ":")
        if parts.count == 2,
           let hour = Int(parts[0]),
           let minute = Int(parts[1]),
           (0...23).contains(hour),
           (0...59).contains(minute) {
            return String(format: "%02d:%02d", hour, minute)
        }
        return trimmed
    }

    internal static func minutesFromTime(_ time: String) -> Int? {
        let parts = time.split(separator: ":")
        guard parts.count == 2,
              let hour = Int(parts[0]),
              let minute = Int(parts[1]),
              (0...23).contains(hour),
              (0...59).contains(minute) else {
            return nil
        }
        return hour * 60 + minute
    }

    internal static func minutesFromTimeRangeStart(_ timeRange: String) -> Int {
        let start = timeRange.components(separatedBy: "–").first ?? timeRange
        return minutesFromTime(normalizeTimeString(start)) ?? 9999
    }

    internal static func timeRangesOverlap(startA: String, endA: String, startB: String, endB: String) -> Bool {
        guard let aStart = minutesFromTime(startA),
              let aEnd = minutesFromTime(endA),
              let bStart = minutesFromTime(startB),
              let bEnd = minutesFromTime(endB) else {
            return startA == startB
        }
        return aStart < bEnd && bStart < aEnd
    }

    internal static func buildShortLocation(building: String, room: String) -> String {
        if isEadText(building) {
            return "EAD"
        }
        let cleanRoom = room.replacingOccurrences(of: "Sala ", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanBuilding = building
            .replacingOccurrences(of: "Prédio ", with: "")
            .replacingOccurrences(of: "Escola de Minas", with: "EM")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if cleanRoom.isEmpty {
            return cleanBuilding
        }
        if cleanBuilding.count <= 8 {
            return "\(cleanBuilding) · \(cleanRoom)"
        }
        return cleanRoom
    }

    internal static func isEadText(_ text: String) -> Bool {
        let lower = text.lowercased()
        return lower.contains("ead") || lower.contains("distância") || lower.contains("distancia") || lower.contains("remoto")
    }

}
