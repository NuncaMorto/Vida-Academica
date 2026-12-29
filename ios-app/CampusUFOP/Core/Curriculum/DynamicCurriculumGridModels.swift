import Foundation

// MARK: - Dynamic Interactive Curriculum Grid Models

public struct DynamicSemesterTerm: Comparable, Equatable, Codable, Sendable {
    public let year: Int
    public let semester: Int

    public init(year: Int, semester: Int) {
        self.year = year
        self.semester = semester
    }

    public static func < (lhs: DynamicSemesterTerm, rhs: DynamicSemesterTerm) -> Bool {
        if lhs.year != rhs.year { return lhs.year < rhs.year }
        return lhs.semester < rhs.semester
    }

    public func formatLabel() -> String {
        "\(year)/\(semester)"
    }
}

public struct DynamicCourseNode: Identifiable, Equatable, Codable, Sendable {
    public let code: String
    public let name: String
    public let workloadHours: Int
    public let period: Int
    public let prerequisites: [String]
    public let minHoursRequired: Int
    public let isElective: Bool

    public var id: String { code }

    public init(
        code: String,
        name: String,
        workloadHours: Int,
        period: Int,
        prerequisites: [String] = [],
        minHoursRequired: Int = 0,
        isElective: Bool = false
    ) {
        self.code = code
        self.name = name
        self.workloadHours = workloadHours
        self.period = period
        self.prerequisites = prerequisites
        self.minHoursRequired = minHoursRequired
        self.isElective = isElective
    }
}

public struct DynamicCurriculumMatrix: Identifiable, Equatable, Codable, Sendable {
    public let id: String
    public let courseName: String
    public let curriculumLabel: String
    public let totalPeriods: Int
    public let requiredActivitiesHours: Int
    public let totalCourseHours: Int
    public let courses: [DynamicCourseNode]
    public let courseCode: String
    public let courseAliases: [String]
    public let effectiveFrom: DynamicSemesterTerm
    public let effectiveUntil: DynamicSemesterTerm?
    public let legacyIds: [String]
    public let campus: String

    public var totalGridHours: Int {
        courses.reduce(0) { $0 + $1.workloadHours }
    }

    public func validityLabel() -> String {
        if let effectiveUntil {
            return "\(effectiveFrom.formatLabel())–\(effectiveUntil.formatLabel())"
        }
        return "\(effectiveFrom.formatLabel())+"
    }

    public init(
        id: String,
        courseName: String,
        curriculumLabel: String,
        totalPeriods: Int,
        requiredActivitiesHours: Int,
        totalCourseHours: Int,
        courses: [DynamicCourseNode],
        courseCode: String = "",
        courseAliases: [String] = [],
        effectiveFrom: DynamicSemesterTerm = DynamicSemesterTerm(year: 2024, semester: 1),
        effectiveUntil: DynamicSemesterTerm? = nil,
        legacyIds: [String] = [],
        campus: String = ""
    ) {
        self.id = id
        self.courseName = courseName
        self.curriculumLabel = curriculumLabel
        self.totalPeriods = totalPeriods
        self.requiredActivitiesHours = requiredActivitiesHours
        self.totalCourseHours = totalCourseHours
        self.courses = courses
        self.courseCode = courseCode
        self.courseAliases = courseAliases
        self.effectiveFrom = effectiveFrom
        self.effectiveUntil = effectiveUntil
        self.legacyIds = legacyIds
        self.campus = campus
    }

    public func course(forCode code: String) -> DynamicCourseNode? {
        let normalized = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return courses.first { $0.code.uppercased() == normalized }
    }

    public func courses(inPeriod period: Int) -> [DynamicCourseNode] {
        courses.filter { $0.period == period }
    }
}

public struct DynamicMatrixResolution: Equatable, Sendable {
    public let matrix: DynamicCurriculumMatrix
    public let studentEntryTerm: DynamicSemesterTerm?
    public let isCourseMatched: Bool
    public let isExactVersionMatch: Bool
    public let note: String?

    public init(
        matrix: DynamicCurriculumMatrix,
        studentEntryTerm: DynamicSemesterTerm?,
        isCourseMatched: Bool,
        isExactVersionMatch: Bool,
        note: String?
    ) {
        self.matrix = matrix
        self.studentEntryTerm = studentEntryTerm
        self.isCourseMatched = isCourseMatched
        self.isExactVersionMatch = isExactVersionMatch
        self.note = note
    }
}

public enum DynamicCourseStatus: String, Codable, Equatable, Sendable {
    case completed
    case available
    case locked
}

public enum DynamicGridToggleAction: String, Codable, Equatable, Sendable {
    case markedCompleted
    case unmarkedWithCascade
    case blockedByPrerequisites
    case noChange
}

public struct DynamicGridToggleResult: Equatable, Sendable {
    public let updatedCompletedCodes: Set<String>
    public let action: DynamicGridToggleAction
    public let affectedCode: String
    public let cascadeRemovedCodes: [String]
    public let missingPrerequisites: [String]
    public let missingHours: Int

    public init(
        updatedCompletedCodes: Set<String>,
        action: DynamicGridToggleAction,
        affectedCode: String,
        cascadeRemovedCodes: [String],
        missingPrerequisites: [String],
        missingHours: Int
    ) {
        self.updatedCompletedCodes = updatedCompletedCodes
        self.action = action
        self.affectedCode = affectedCode
        self.cascadeRemovedCodes = cascadeRemovedCodes
        self.missingPrerequisites = missingPrerequisites
        self.missingHours = missingHours
    }
}

public struct DynamicGridSummary: Equatable, Sendable {
    public let completedHours: Int
    public let totalGridHours: Int
    public let completionPercent: Int
    public let completedCount: Int
    public let totalCount: Int

    public var progressFraction: Double {
        guard totalGridHours > 0 else { return 0 }
        return min(1.0, max(0.0, Double(completedHours) / Double(totalGridHours)))
    }

    public init(
        completedHours: Int,
        totalGridHours: Int,
        completionPercent: Int,
        completedCount: Int,
        totalCount: Int
    ) {
        self.completedHours = completedHours
        self.totalGridHours = totalGridHours
        self.completionPercent = completionPercent
        self.completedCount = completedCount
        self.totalCount = totalCount
    }
}

// MARK: - Requerimentos, Quebras e Regras de Ajuste (Paridade Android / Rust Core)

public enum DynamicCourseRoleOverride: String, CaseIterable, Codable, Hashable, Sendable {
    case matrixDefault = "MATRIX_DEFAULT"
    case mandatory = "MANDATORY"
    case elective = "ELECTIVE"
    case facultative = "FACULTATIVE"
    case waived = "WAIVED"

    public var label: String {
        switch self {
        case .matrixDefault: return "Padrão da matriz"
        case .mandatory: return "Obrigatória"
        case .elective: return "Eletiva"
        case .facultative: return "Facultativa"
        case .waived: return "Dispensada"
        }
    }

    public var shortBadge: String? {
        switch self {
        case .matrixDefault: return nil
        case .mandatory: return "Obrig*"
        case .elective: return "Eletiva*"
        case .facultative: return "Facultativa"
        case .waived: return "Dispensada"
        }
    }
}

public enum DynamicSeatRequestType: String, CaseIterable, Codable, Hashable, Sendable {
    case none = "NONE"
    case openSeats = "OPEN_SEATS"
    case newClass = "NEW_CLASS"

    public var label: String {
        switch self {
        case .none: return "Nenhum"
        case .openSeats: return "Abertura de vaga"
        case .newClass: return "Abertura de turma"
        }
    }

    public var shortBadge: String? {
        switch self {
        case .none: return nil
        case .openSeats: return "Vaga"
        case .newClass: return "Turma"
        }
    }
}

public enum DynamicEnrollmentRequestStatus: String, CaseIterable, Codable, Hashable, Sendable {
    case draft = "DRAFT"
    case requested = "REQUESTED"
    case approved = "APPROVED"
    case denied = "DENIED"

    public var label: String {
        switch self {
        case .draft: return "Planejado"
        case .requested: return "Solicitado"
        case .approved: return "Aprovado"
        case .denied: return "Negado"
        }
    }
}

public struct DynamicCourseOverride: Codable, Hashable, Identifiable, Sendable {
    public var code: String
    public var prerequisiteWaived: Bool
    public var consecutivePeriodWaived: Bool
    public var roleOverride: DynamicCourseRoleOverride
    public var countsAsPrereqWhenWaived: Bool
    public var seatRequest: DynamicSeatRequestType
    public var status: DynamicEnrollmentRequestStatus
    public var note: String

    public var id: String { code }

    public var isEmpty: Bool {
        !prerequisiteWaived
            && !consecutivePeriodWaived
            && roleOverride == .matrixDefault
            && seatRequest == .none
            && note.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    public var hasProtocolRequest: Bool {
        prerequisiteWaived || consecutivePeriodWaived || seatRequest != .none
    }

    public var isRoleCustomized: Bool {
        roleOverride != .matrixDefault
    }

    public init(
        code: String,
        prerequisiteWaived: Bool = false,
        consecutivePeriodWaived: Bool = false,
        roleOverride: DynamicCourseRoleOverride = .matrixDefault,
        countsAsPrereqWhenWaived: Bool = true,
        seatRequest: DynamicSeatRequestType = .none,
        status: DynamicEnrollmentRequestStatus = .draft,
        note: String = ""
    ) {
        self.code = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        self.prerequisiteWaived = prerequisiteWaived
        self.consecutivePeriodWaived = consecutivePeriodWaived
        self.roleOverride = roleOverride
        self.countsAsPrereqWhenWaived = countsAsPrereqWhenWaived
        self.seatRequest = seatRequest
        self.status = status
        self.note = note
    }

    private enum CodingKeys: String, CodingKey {
        case code
        case prerequisiteWaived
        case consecutivePeriodWaived
        case roleOverride
        case countsAsPrereqWhenWaived
        case seatRequest
        case status
        case note
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let rawCode = try container.decodeIfPresent(String.self, forKey: .code) ?? ""
        self.code = rawCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        self.prerequisiteWaived = try container.decodeIfPresent(Bool.self, forKey: .prerequisiteWaived) ?? false
        self.consecutivePeriodWaived = try container.decodeIfPresent(Bool.self, forKey: .consecutivePeriodWaived) ?? false
        self.roleOverride = try container.decodeIfPresent(DynamicCourseRoleOverride.self, forKey: .roleOverride) ?? .matrixDefault
        self.countsAsPrereqWhenWaived = try container.decodeIfPresent(Bool.self, forKey: .countsAsPrereqWhenWaived) ?? true
        self.seatRequest = try container.decodeIfPresent(DynamicSeatRequestType.self, forKey: .seatRequest) ?? .none
        self.status = try container.decodeIfPresent(DynamicEnrollmentRequestStatus.self, forKey: .status) ?? .draft
        self.note = try container.decodeIfPresent(String.self, forKey: .note) ?? ""
    }
}

public struct DynamicGridRuleSettings: Codable, Equatable, Sendable {
    public var consecutivePeriodWindow: Int
    public var weeklyHoursLimitOverride: Int?
    public var weeklyHoursLimitByCourse: [String: Int]
    public var extraWeeklyHoursRequestStatus: DynamicEnrollmentRequestStatus
    public var extraWeeklyHoursNote: String

    public init(
        consecutivePeriodWindow: Int = 4,
        weeklyHoursLimitOverride: Int? = nil,
        weeklyHoursLimitByCourse: [String: Int] = [:],
        extraWeeklyHoursRequestStatus: DynamicEnrollmentRequestStatus = .draft,
        extraWeeklyHoursNote: String = ""
    ) {
        self.consecutivePeriodWindow = Self.sanitizeWindow(consecutivePeriodWindow)
        self.weeklyHoursLimitOverride = weeklyHoursLimitOverride.map { Self.sanitizeWeeklyLimit($0) }
        self.weeklyHoursLimitByCourse = Self.sanitizeByCourse(weeklyHoursLimitByCourse)
        self.extraWeeklyHoursRequestStatus = extraWeeklyHoursRequestStatus
        self.extraWeeklyHoursNote = extraWeeklyHoursNote
    }

    private enum CodingKeys: String, CodingKey {
        case consecutivePeriodWindow
        case weeklyHoursLimitOverride
        case weeklyHoursLimitByCourse
        case extraWeeklyHoursRequestStatus
        case extraWeeklyHoursNote
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let rawWindow = try container.decodeIfPresent(Int.self, forKey: .consecutivePeriodWindow) ?? 4
        self.consecutivePeriodWindow = Self.sanitizeWindow(rawWindow)
        let rawLimit = try container.decodeIfPresent(Int.self, forKey: .weeklyHoursLimitOverride)
        self.weeklyHoursLimitOverride = rawLimit.map { Self.sanitizeWeeklyLimit($0) }
        let rawByCourse = try container.decodeIfPresent([String: Int].self, forKey: .weeklyHoursLimitByCourse) ?? [:]
        self.weeklyHoursLimitByCourse = Self.sanitizeByCourse(rawByCourse)
        self.extraWeeklyHoursRequestStatus = try container.decodeIfPresent(DynamicEnrollmentRequestStatus.self, forKey: .extraWeeklyHoursRequestStatus) ?? .draft
        self.extraWeeklyHoursNote = try container.decodeIfPresent(String.self, forKey: .extraWeeklyHoursNote) ?? ""
    }

    public static func sanitizeWindow(_ raw: Int) -> Int {
        if raw <= 0 { return 0 }
        return min(6, max(3, raw))
    }

    public static func sanitizeWeeklyLimit(_ raw: Int) -> Int {
        min(60, max(4, raw))
    }

    private static func sanitizeCourseKey(_ raw: String) -> String {
        raw.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
    }

    private static func sanitizeByCourse(_ raw: [String: Int]) -> [String: Int] {
        var result: [String: Int] = [:]
        for (key, value) in raw {
            let cleanKey = sanitizeCourseKey(key)
            guard !cleanKey.isEmpty else { continue }
            result[cleanKey] = sanitizeWeeklyLimit(value)
        }
        return result
    }

    public static func weeklyLimitChipOptions(defaultLimit: Int, currentLimit: Int) -> [Int] {
        let clampedDefault = sanitizeWeeklyLimit(defaultLimit)
        let clampedCurrent = sanitizeWeeklyLimit(currentLimit)
        var options = Set<Int>([clampedDefault])
        for extra in [2, 4, 6, 8, 12] {
            let candidate = clampedDefault + extra
            if candidate <= 60 {
                options.insert(candidate)
            }
        }
        if clampedDefault < 32 {
            for candidate in [32, 34, 36, 38, 40] {
                options.insert(candidate)
            }
        }
        var sorted = Array(options.sorted().prefix(6))
        if !sorted.contains(clampedCurrent) {
            sorted.append(clampedCurrent)
            sorted.sort()
        }
        return sorted
    }

    public func effectiveWeeklyLimit(forCourseCode courseCode: String, defaultLimit: Int) -> Int {
        let cleanKey = Self.sanitizeCourseKey(courseCode)
        if !cleanKey.isEmpty, let courseLimit = weeklyHoursLimitByCourse[cleanKey] {
            return Self.sanitizeWeeklyLimit(courseLimit)
        }
        if let legacyOverride = weeklyHoursLimitOverride {
            return Self.sanitizeWeeklyLimit(legacyOverride)
        }
        return defaultLimit
    }

    public func updatingWeeklyLimit(
        _ newLimit: Int?,
        forCourseCode courseCode: String,
        defaultLimit: Int
    ) -> DynamicGridRuleSettings {
        let cleanKey = Self.sanitizeCourseKey(courseCode)
        var updatedMap = weeklyHoursLimitByCourse
        var updatedLegacy: Int? = nil
        let normalized = newLimit.map { Self.sanitizeWeeklyLimit($0) }

        if let normalized, normalized != defaultLimit {
            if !cleanKey.isEmpty {
                updatedMap[cleanKey] = normalized
            } else {
                updatedLegacy = normalized
            }
        } else if !cleanKey.isEmpty {
            updatedMap.removeValue(forKey: cleanKey)
        }

        return DynamicGridRuleSettings(
            consecutivePeriodWindow: consecutivePeriodWindow,
            weeklyHoursLimitOverride: updatedLegacy,
            weeklyHoursLimitByCourse: updatedMap,
            extraWeeklyHoursRequestStatus: extraWeeklyHoursRequestStatus,
            extraWeeklyHoursNote: extraWeeklyHoursNote
        )
    }

    public func effectiveWeeklyHoursLimit(courseCode: String, courseName: String) -> Int {
        let defaultLimit = DynamicGridEngine.ufopDefaultWeeklyHoursLimit(
            courseCode: courseCode,
            courseName: courseName
        )
        return effectiveWeeklyLimit(forCourseCode: courseCode, defaultLimit: defaultLimit)
    }

    public func extraWeeklyHoursDelta(courseCode: String, courseName: String) -> Int {
        let defaultLimit = DynamicGridEngine.ufopDefaultWeeklyHoursLimit(
            courseCode: courseCode,
            courseName: courseName
        )
        let effective = effectiveWeeklyLimit(forCourseCode: courseCode, defaultLimit: defaultLimit)
        return max(0, effective - defaultLimit)
    }
}

public struct DynamicConsecutiveWindowInfo: Equatable, Sendable {
    public let earliestPendingMandatoryPeriod: Int?
    public let maxRegularPeriod: Int?
    public let windowSize: Int

    public init(
        earliestPendingMandatoryPeriod: Int?,
        maxRegularPeriod: Int?,
        windowSize: Int
    ) {
        self.earliestPendingMandatoryPeriod = earliestPendingMandatoryPeriod
        self.maxRegularPeriod = maxRegularPeriod
        self.windowSize = windowSize
    }

    public var rangeLabel: String? {
        guard windowSize > 0, let earliest = earliestPendingMandatoryPeriod, let maxP = maxRegularPeriod else {
            return nil
        }
        return "\(earliest)º ao \(maxP)º período"
    }
}
