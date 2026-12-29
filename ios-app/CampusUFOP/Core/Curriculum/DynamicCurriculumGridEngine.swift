import Foundation

#if canImport(CampusCoreFFI)
import CampusCoreFFI
#endif

// MARK: - Dynamic Curriculum Matrix Resolution & Engine (Delegação UniFFI -> CampusCoreFFI)

private enum DynamicGridSingleMatrixCache {
    private static let lock = NSLock()
    private static var cache: [String: DynamicCurriculumMatrix] = [:]

    static func matrix(for course: UfopCourseCurriculum) -> DynamicCurriculumMatrix? {
        let untilKey = course.effectiveUntilYear.map(String.init) ?? "open"
        let key = "\(course.code.uppercased())|\(course.curriculumVersion)|\(course.effectiveFromYear)/\(course.effectiveFromSemester)|\(untilKey)|\(course.subjects.count)|\(course.chTotal)"
        lock.lock()
        if let hit = cache[key] {
            lock.unlock()
            return hit
        }
        lock.unlock()

        guard let built = DynamicCurriculumCatalog.fromCourseCurriculum(course) else {
            return nil
        }

        lock.lock()
        if cache.count > 256 {
            cache.removeAll(keepingCapacity: true)
        }
        cache[key] = built
        lock.unlock()
        return built
    }
}

#if canImport(CampusCoreFFI)
private extension DynamicSemesterTerm {
    func toFfi() -> CampusCoreFFI.CurriculumSemesterTerm {
        CampusCoreFFI.CurriculumSemesterTerm(
            year: UInt32(max(0, year)),
            semester: UInt32(max(0, semester))
        )
    }
}

private extension CampusCoreFFI.CurriculumSemesterTerm {
    func toSwiftModel() -> DynamicSemesterTerm {
        DynamicSemesterTerm(year: Int(year), semester: Int(semester))
    }
}

private extension DynamicCourseNode {
    func toFfi() -> CampusCoreFFI.CurriculumCourseNode {
        CampusCoreFFI.CurriculumCourseNode(
            code: code,
            name: name,
            workloadHours: UInt32(max(0, workloadHours)),
            period: UInt32(max(0, period)),
            prerequisites: prerequisites,
            minHoursRequired: UInt32(max(0, minHoursRequired)),
            isElective: isElective
        )
    }
}

private extension DynamicCurriculumMatrix {
    func toFfi() -> CampusCoreFFI.CurriculumMatrixSpec {
        CampusCoreFFI.CurriculumMatrixSpec(
            id: id,
            courseName: courseName,
            curriculumLabel: curriculumLabel,
            totalPeriods: UInt32(max(0, totalPeriods)),
            requiredActivitiesHours: UInt32(max(0, requiredActivitiesHours)),
            totalCourseHours: UInt32(max(0, totalCourseHours)),
            courses: courses.map { $0.toFfi() },
            courseCode: courseCode,
            courseAliases: courseAliases,
            effectiveFrom: effectiveFrom.toFfi(),
            effectiveUntil: effectiveUntil?.toFfi(),
            legacyIds: legacyIds,
            campus: campus
        )
    }
}

private extension CampusCoreFFI.CurriculumCourseStatus {
    func toSwiftModel() -> DynamicCourseStatus {
        switch self {
        case .completed: return .completed
        case .available: return .available
        case .locked: return .locked
        }
    }
}

private extension CampusCoreFFI.CurriculumToggleAction {
    func toSwiftModel() -> DynamicGridToggleAction {
        switch self {
        case .markedCompleted: return .markedCompleted
        case .unmarkedWithCascade: return .unmarkedWithCascade
        case .blockedByPrerequisites: return .blockedByPrerequisites
        case .noChange: return .noChange
        }
    }
}

private extension DynamicCourseRoleOverride {
    func toFfi() -> CampusCoreFFI.CurriculumCourseRoleOverride {
        switch self {
        case .matrixDefault: return .matrixDefault
        case .mandatory: return .mandatory
        case .elective: return .elective
        case .facultative: return .facultative
        case .waived: return .waived
        }
    }
}

private extension CampusCoreFFI.CurriculumCourseRoleOverride {
    func toSwiftModel() -> DynamicCourseRoleOverride {
        switch self {
        case .matrixDefault: return .matrixDefault
        case .mandatory: return .mandatory
        case .elective: return .elective
        case .facultative: return .facultative
        case .waived: return .waived
        }
    }
}

private extension DynamicCourseOverride {
    func toFfi() -> CampusCoreFFI.CurriculumCourseException {
        CampusCoreFFI.CurriculumCourseException(
            code: code,
            prerequisiteWaived: prerequisiteWaived,
            consecutivePeriodWaived: consecutivePeriodWaived,
            roleOverride: roleOverride.toFfi(),
            countsAsPrereqWhenWaived: countsAsPrereqWhenWaived
        )
    }
}

private extension DynamicGridRuleSettings {
    func toFfiOptions(overrides: [String: DynamicCourseOverride]) -> CampusCoreFFI.CurriculumEvaluationOptions {
        let exceptions = overrides.values
            .filter { $0.prerequisiteWaived || $0.consecutivePeriodWaived || $0.roleOverride != .matrixDefault }
            .map { $0.toFfi() }
        return CampusCoreFFI.CurriculumEvaluationOptions(
            exceptions: exceptions,
            consecutivePeriodWindow: UInt32(max(0, consecutivePeriodWindow))
        )
    }
}
#endif

public extension DynamicCurriculumCatalog {

    static func find(
        byId id: String?,
        in matrices: [DynamicCurriculumMatrix] = allMatrices
    ) -> DynamicCurriculumMatrix? {
        guard let clean = id?.trimmingCharacters(in: .whitespacesAndNewlines), !clean.isEmpty else {
            return nil
        }
        return matrices.first { matrix in
            matrix.id.caseInsensitiveCompare(clean) == .orderedSame ||
                matrix.legacyIds.contains { $0.caseInsensitiveCompare(clean) == .orderedSame }
        }
    }

    static func searchMatrices(
        _ matrices: [DynamicCurriculumMatrix],
        query: String
    ) -> [DynamicCurriculumMatrix] {
        #if canImport(CampusCoreFFI)
        let orderedIds = CampusCoreFFI.curriculumSearchMatrices(
            matrices: matrices.map { $0.toFfi() },
            query: query
        )
        let byId = Dictionary(uniqueKeysWithValues: matrices.map { ($0.id, $0) })
        return orderedIds.compactMap { byId[$0] }
        #else
        let normQuery = normalizeLookupText(query)
        guard !normQuery.isEmpty else { return matrices }
        let tokens = normQuery.split(separator: " ").map(String.init).filter { !$0.isEmpty }
        return matrices.compactMap { matrix -> (matrix: DynamicCurriculumMatrix, score: Int)? in
            let normCode = normalizeLookupText(matrix.courseCode)
            let normName = normalizeLookupText(matrix.courseName)
            let normCampus = normalizeLookupText(matrix.campus)
            let normLabel = normalizeLookupText(matrix.curriculumLabel)
            let normAliases = matrix.courseAliases.map { normalizeLookupText($0) }.joined(separator: " ")
            let haystack = "\(normName) \(normCode) \(normCampus) \(normLabel) \(normAliases)"
            let score: Int
            if normCode == normQuery { score = 1000 }
            else if normName.hasPrefix(normQuery) { score = 800 }
            else if normCode.hasPrefix(normQuery) { score = 750 }
            else if normName.contains(normQuery) { score = 600 }
            else if normCampus.contains(normQuery) { score = 450 }
            else if !tokens.isEmpty && tokens.allSatisfy({ haystack.contains($0) }) { score = 350 }
            else { score = 0 }
            return score > 0 ? (matrix, score) : nil
        }
        .sorted { lhs, rhs in
            if lhs.score != rhs.score { return lhs.score > rhs.score }
            let lName = normalizeLookupText(lhs.matrix.courseName)
            let rName = normalizeLookupText(rhs.matrix.courseName)
            if lName != rName { return lName < rName }
            return lhs.matrix.effectiveFrom < rhs.matrix.effectiveFrom
        }
        .map(\.matrix)
        #endif
    }

    static func loadCompletedCodesWithLegacyFallback(
        matrix: DynamicCurriculumMatrix,
        reader: (String) -> Set<String>
    ) -> Set<String> {
        let primary = reader(matrix.id)
        if !primary.isEmpty { return primary }
        for legacyId in matrix.legacyIds {
            let legacy = reader(legacyId)
            if !legacy.isEmpty { return legacy }
        }
        return []
    }

    static func resolveMatrixForStudent(
        courseName: String,
        registrationNumber: String,
        earliestTranscriptSemester: String? = nil,
        catalogCourses: [UfopCourseCurriculum] = UfopCurriculumCatalog.allCourses,
        campusHint: String? = nil
    ) -> DynamicMatrixResolution {
        let regTuple = UfopCurriculumCatalog.parseEnrollmentYearSemester(registrationNumber)
        let txTuple = earliestTranscriptSemester.flatMap { parseSemesterTerm($0) }
        let entryTerm: DynamicSemesterTerm? = {
            switch (regTuple, txTuple) {
            case let (.some(a), .some(b)):
                let best = (a.year, a.semester) <= (b.year, b.semester) ? a : b
                return DynamicSemesterTerm(year: best.year, semester: best.semester)
            case let (.some(a), .none):
                return DynamicSemesterTerm(year: a.year, semester: a.semester)
            case let (.none, .some(b)):
                return DynamicSemesterTerm(year: b.year, semester: b.semester)
            case (.none, .none):
                return nil
            }
        }()

        let trimmedCourseName = courseName.trimmingCharacters(in: .whitespacesAndNewlines)
        let matchedCatalog: UfopCourseCurriculum? = (!catalogCourses.isEmpty && !trimmedCourseName.isEmpty)
            ? UfopCurriculumCatalog.findCourseExactOrBest(in: catalogCourses, query: trimmedCourseName, campusHint: campusHint)
            : nil

        let courseMatrices: [DynamicCurriculumMatrix]
        if let matchedCatalog {
            let curatedMatches = curatedMatrices.filter {
                $0.courseCode.caseInsensitiveCompare(matchedCatalog.code) == .orderedSame
            }
            if !curatedMatches.isEmpty {
                courseMatrices = curatedMatches
            } else {
                var seenIds: Set<String> = []
                var expanded: [DynamicCurriculumMatrix] = []
                for version in UfopCurriculumCatalog.courseVersions(for: matchedCatalog) {
                    if let matrix = DynamicGridSingleMatrixCache.matrix(for: version),
                       seenIds.insert(matrix.id).inserted {
                        expanded.append(matrix)
                    }
                }
                for course in catalogCourses where course.code.caseInsensitiveCompare(matchedCatalog.code) == .orderedSame {
                    for version in UfopCurriculumCatalog.courseVersions(for: course) {
                        if let matrix = DynamicGridSingleMatrixCache.matrix(for: version),
                           seenIds.insert(matrix.id).inserted {
                            expanded.append(matrix)
                        }
                    }
                }
                if expanded.isEmpty {
                    return DynamicMatrixResolution(
                        matrix: defaultMatrix,
                        studentEntryTerm: entryTerm,
                        isCourseMatched: false,
                        isExactVersionMatch: false,
                        note: "O detalhamento curricular de \(matchedCatalog.name) ainda está pendente no catálogo. Escolha outro curso no seletor acima para explorar."
                    )
                }
                courseMatrices = expanded
            }
        } else if trimmedCourseName.isEmpty {
            courseMatrices = []
        } else {
            let defaultCatalog = UfopCurriculumCatalog.allCourses
            let usesDefaultCatalog = catalogCourses.count == defaultCatalog.count
                && catalogCourses.first?.code == defaultCatalog.first?.code
                && catalogCourses.last?.code == defaultCatalog.last?.code
            let pool = catalogCourses.isEmpty ? curatedMatrices : (usesDefaultCatalog ? Self.allMatrices : buildAllMatrices(from: catalogCourses))
            courseMatrices = pool
        }

        guard !courseMatrices.isEmpty else {
            return DynamicMatrixResolution(
                matrix: defaultMatrix,
                studentEntryTerm: entryTerm,
                isCourseMatched: false,
                isExactVersionMatch: false,
                note: trimmedCourseName.isEmpty ? nil : "Matriz de \(trimmedCourseName) ainda não cadastrada na Grade Dinâmica"
            )
        }

        #if canImport(CampusCoreFFI)
        let queryName = matchedCatalog?.name ?? trimmedCourseName
        if let match = CampusCoreFFI.curriculumResolveMatrixVersion(
            matrices: courseMatrices.map { $0.toFfi() },
            courseName: queryName,
            registrationNumber: registrationNumber,
            earliestTranscriptSemester: earliestTranscriptSemester
        ), let resolved = courseMatrices.first(where: { $0.id == match.matrixId }) {
            return DynamicMatrixResolution(
                matrix: resolved,
                studentEntryTerm: match.studentEntryTerm?.toSwiftModel() ?? entryTerm,
                isCourseMatched: match.isCourseMatched,
                isExactVersionMatch: match.isExactVersionMatch,
                note: match.note
            )
        }
        #endif

        // Fallback de seleção de vigência quando FFI não está linkado ou não houve correspondência exata
        if let entryTerm {
            let exact = courseMatrices.filter { m in
                m.effectiveFrom <= entryTerm && (m.effectiveUntil.map { entryTerm <= $0 } ?? true)
            }
            if let best = exact.max(by: { $0.effectiveFrom < $1.effectiveFrom }) {
                return DynamicMatrixResolution(
                    matrix: best,
                    studentEntryTerm: entryTerm,
                    isCourseMatched: true,
                    isExactVersionMatch: true,
                    note: "Ingresso \(entryTerm.formatLabel()) · Selecionada automaticamente"
                )
            }
            if let oldest = courseMatrices.min(by: { $0.effectiveFrom < $1.effectiveFrom }),
               entryTerm < oldest.effectiveFrom {
                return DynamicMatrixResolution(
                    matrix: oldest,
                    studentEntryTerm: entryTerm,
                    isCourseMatched: true,
                    isExactVersionMatch: false,
                    note: "Ingresso \(entryTerm.formatLabel()) · Matriz antiga não cadastrada; exibindo \(oldest.curriculumLabel)"
                )
            }
        }

        let latest = courseMatrices.filter { $0.effectiveUntil == nil }.max(by: { $0.effectiveFrom < $1.effectiveFrom })
            ?? courseMatrices.max(by: { $0.effectiveFrom < $1.effectiveFrom })
            ?? defaultMatrix
        return DynamicMatrixResolution(
            matrix: latest,
            studentEntryTerm: entryTerm,
            isCourseMatched: matchedCatalog != nil,
            isExactVersionMatch: entryTerm != nil && matchedCatalog != nil,
            note: entryTerm.map { "Ingresso \($0.formatLabel()) · \(latest.curriculumLabel)" }
        )
    }

    static func parseSemesterTerm(_ raw: String) -> (year: Int, semester: Int)? {
        #if canImport(CampusCoreFFI)
        guard let term = CampusCoreFFI.curriculumParseSemesterTerm(raw: raw) else { return nil }
        return (Int(term.year), Int(term.semester))
        #else
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty,
              let regex = try? NSRegularExpression(pattern: #"(?:^|\D)(\d{4}|\d{2})\s*[./-]\s*([12])(?:\D|$)"#),
              let match = regex.firstMatch(in: trimmed, range: NSRange(trimmed.startIndex..., in: trimmed)),
              let r1 = Range(match.range(at: 1), in: trimmed),
              let r2 = Range(match.range(at: 2), in: trimmed),
              let rawYearInt = Int(trimmed[r1]),
              let sem = Int(trimmed[r2]), (sem == 1 || sem == 2) else {
            return nil
        }
        let yearStr = String(trimmed[r1])
        let fullYear = yearStr.count == 4 ? rawYearInt : (rawYearInt >= 69 ? 1900 + rawYearInt : 2000 + rawYearInt)
        guard (1969...2099).contains(fullYear) else { return nil }
        return (fullYear, sem)
        #endif
    }

    internal static func normalizeLookupText(_ raw: String) -> String {
        let folded = CampusPortugueseTextNormalizer.stripDiacriticsLower(raw)
            .replacingOccurrences(of: "eng.", with: "engenharia")
        let parts = folded
            .components(separatedBy: CharacterSet.alphanumerics.inverted)
            .filter { !$0.isEmpty }
        return parts.joined(separator: " ")
    }
}

// MARK: - Dynamic Grid Period Completion Result

public struct DynamicGridPeriodCompletionResult: Equatable, Sendable {
    public let period: Int
    public let updatedCompletedCodes: Set<String>
    public let newlyCompletedCodes: [String]
    public let alreadyCompletedCodes: [String]
    public let blockedCodes: [String]

    public init(
        period: Int,
        updatedCompletedCodes: Set<String>,
        newlyCompletedCodes: [String] = [],
        alreadyCompletedCodes: [String] = [],
        blockedCodes: [String] = []
    ) {
        self.period = period
        self.updatedCompletedCodes = updatedCompletedCodes
        self.newlyCompletedCodes = newlyCompletedCodes
        self.alreadyCompletedCodes = alreadyCompletedCodes
        self.blockedCodes = blockedCodes
    }
}

// MARK: - Dynamic Grid Engine (Delegação UniFFI -> CampusCoreFFI)

public struct DynamicCourseEvaluation: Hashable, Sendable {
    public let code: String
    public let status: DynamicCourseStatus
    public let missingPrerequisites: [String]
    public let missingHours: Int
    public let unlockedByWaiver: Bool
    public let exceedsConsecutivePeriods: Bool
    public let consecutivePeriodWaived: Bool
    public let effectiveRole: DynamicCourseRoleOverride

    public var isWaived: Bool { effectiveRole == .waived }
    public var isFacultative: Bool { effectiveRole == .facultative }

    public init(
        code: String,
        status: DynamicCourseStatus,
        missingPrerequisites: [String] = [],
        missingHours: Int = 0,
        unlockedByWaiver: Bool = false,
        exceedsConsecutivePeriods: Bool = false,
        consecutivePeriodWaived: Bool = false,
        effectiveRole: DynamicCourseRoleOverride = .matrixDefault
    ) {
        self.code = code
        self.status = status
        self.missingPrerequisites = missingPrerequisites
        self.missingHours = missingHours
        self.unlockedByWaiver = unlockedByWaiver
        self.exceedsConsecutivePeriods = exceedsConsecutivePeriods
        self.consecutivePeriodWaived = consecutivePeriodWaived
        self.effectiveRole = effectiveRole
    }
}

public enum DynamicGridEngine {
    private static func normalizedSet(_ codes: Set<String>) -> Set<String> {
        Set(
            codes
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() }
                .filter { !$0.isEmpty }
        )
    }

    public static func completedHours(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>
    ) -> Int {
        let normalized = normalizedSet(completedCodes)
        return matrix.courses.reduce(0) { sum, course in
            normalized.contains(course.code.uppercased()) ? sum + course.workloadHours : sum
        }
    }

    public static func missingPrerequisites(
        for course: DynamicCourseNode,
        completedCodes: Set<String>
    ) -> [String] {
        let normalized = normalizedSet(completedCodes)
        return course.prerequisites.filter { !normalized.contains($0.uppercased()) }
    }

    public static func status(
        for course: DynamicCourseNode,
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>
    ) -> DynamicCourseStatus {
        #if canImport(CampusCoreFFI)
        return CampusCoreFFI.curriculumCourseStatus(
            matrix: matrix.toFfi(),
            courseCode: course.code,
            completedCodes: Array(completedCodes)
        ).toSwiftModel()
        #else
        let sanitized = sanitizeCompleted(matrix: matrix, completedCodes: completedCodes)
        if sanitized.contains(course.code) { return .completed }
        let missingPrereqs = missingPrerequisites(for: course, completedCodes: sanitized)
        let currentHours = completedHours(matrix: matrix, completedCodes: sanitized)
        return (missingPrereqs.isEmpty && currentHours >= course.minHoursRequired) ? .available : .locked
        #endif
    }

    public static func evaluateAll(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>
    ) -> [String: DynamicCourseEvaluation] {
        #if canImport(CampusCoreFFI)
        let states = CampusCoreFFI.curriculumEvaluateAllStatuses(
            matrix: matrix.toFfi(),
            completedCodes: Array(completedCodes)
        )
        var indexed: [String: DynamicCourseEvaluation] = [:]
        indexed.reserveCapacity(states.count)
        for state in states {
            let key = state.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            indexed[key] = DynamicCourseEvaluation(
                code: state.code,
                status: state.status.toSwiftModel(),
                missingPrerequisites: state.missingPrerequisites,
                missingHours: Int(state.missingHours)
            )
        }
        return indexed
        #else
        let sanitized = sanitizeCompleted(matrix: matrix, completedCodes: completedCodes)
        let currentHours = completedHours(matrix: matrix, completedCodes: sanitized)
        var indexed: [String: DynamicCourseEvaluation] = [:]
        indexed.reserveCapacity(matrix.courses.count)
        for course in matrix.courses {
            let key = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            if sanitized.contains(course.code) {
                indexed[key] = DynamicCourseEvaluation(code: course.code, status: .completed)
            } else {
                let missing = missingPrerequisites(for: course, completedCodes: sanitized)
                let missingHours = max(0, course.minHoursRequired - currentHours)
                let status: DynamicCourseStatus = (missing.isEmpty && missingHours == 0) ? .available : .locked
                indexed[key] = DynamicCourseEvaluation(
                    code: course.code,
                    status: status,
                    missingPrerequisites: missing,
                    missingHours: missingHours
                )
            }
        }
        return indexed
        #endif
    }

    public static func evaluateAllStatuses(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>
    ) -> [String: DynamicCourseStatus] {
        #if canImport(CampusCoreFFI)
        let states = CampusCoreFFI.curriculumEvaluateAllStatuses(
            matrix: matrix.toFfi(),
            completedCodes: Array(completedCodes)
        )
        return Dictionary(uniqueKeysWithValues: states.map { ($0.code, $0.status.toSwiftModel()) })
        #else
        let sanitized = sanitizeCompleted(matrix: matrix, completedCodes: completedCodes)
        let currentHours = completedHours(matrix: matrix, completedCodes: sanitized)
        var result: [String: DynamicCourseStatus] = [:]
        for course in matrix.courses {
            if sanitized.contains(course.code) {
                result[course.code] = .completed
            } else {
                let missing = missingPrerequisites(for: course, completedCodes: sanitized)
                result[course.code] = (missing.isEmpty && currentHours >= course.minHoursRequired) ? .available : .locked
            }
        }
        return result
        #endif
    }

    public static func sanitizeCompleted(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>
    ) -> Set<String> {
        #if canImport(CampusCoreFFI)
        return Set(
            CampusCoreFFI.curriculumSanitizeCompleted(
                matrix: matrix.toFfi(),
                completedCodes: Array(completedCodes)
            )
        )
        #else
        let normalizedInput = normalizedSet(completedCodes)
        var validSet = Set(
            matrix.courses
                .filter { normalizedInput.contains($0.code.uppercased()) }
                .map(\.code)
        )
        var didPrune = true
        while didPrune {
            didPrune = false
            let currentHours = completedHours(matrix: matrix, completedCodes: validSet)
            for course in matrix.courses where validSet.contains(course.code) {
                let hasMissingPrereq = course.prerequisites.contains { !validSet.contains($0) }
                let hoursExcludingSelf = max(0, currentHours - course.workloadHours)
                if hasMissingPrereq || course.minHoursRequired > hoursExcludingSelf {
                    validSet.remove(course.code)
                    didPrune = true
                }
            }
        }
        return validSet
        #endif
    }

    public static func toggleCourse(
        matrix: DynamicCurriculumMatrix,
        courseCode: String,
        completedCodes: Set<String>
    ) -> DynamicGridToggleResult {
        #if canImport(CampusCoreFFI)
        let res = CampusCoreFFI.curriculumToggleCourse(
            matrix: matrix.toFfi(),
            courseCode: courseCode,
            completedCodes: Array(completedCodes)
        )
        return DynamicGridToggleResult(
            updatedCompletedCodes: Set(res.updatedCompletedCodes),
            action: res.action.toSwiftModel(),
            affectedCode: res.affectedCode,
            cascadeRemovedCodes: res.cascadeRemovedCodes,
            missingPrerequisites: res.missingPrerequisites,
            missingHours: Int(res.missingHours)
        )
        #else
        let cleanCode = courseCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let sanitized = sanitizeCompleted(matrix: matrix, completedCodes: completedCodes)
        guard let course = matrix.course(forCode: cleanCode) else {
            return DynamicGridToggleResult(
                updatedCompletedCodes: sanitized,
                action: .noChange,
                affectedCode: cleanCode,
                cascadeRemovedCodes: [],
                missingPrerequisites: [],
                missingHours: 0
            )
        }
        if sanitized.contains(course.code) {
            var remaining = sanitized
            remaining.remove(course.code)
            var cascadeSet: Set<String> = []
            var didRemove = true
            while didRemove {
                didRemove = false
                let currentHours = completedHours(matrix: matrix, completedCodes: remaining)
                for candidate in matrix.courses where remaining.contains(candidate.code) {
                    let missingPrereq = candidate.prerequisites.contains { !remaining.contains($0) }
                    let hoursExcludingSelf = max(0, currentHours - candidate.workloadHours)
                    if missingPrereq || candidate.minHoursRequired > hoursExcludingSelf {
                        remaining.remove(candidate.code)
                        cascadeSet.insert(candidate.code)
                        didRemove = true
                    }
                }
            }
            let orderedCascade = matrix.courses.map(\.code).filter { cascadeSet.contains($0) }
            return DynamicGridToggleResult(
                updatedCompletedCodes: remaining,
                action: .unmarkedWithCascade,
                affectedCode: course.code,
                cascadeRemovedCodes: orderedCascade,
                missingPrerequisites: [],
                missingHours: 0
            )
        }
        let missingPrereqs = missingPrerequisites(for: course, completedCodes: sanitized)
        let currentHours = completedHours(matrix: matrix, completedCodes: sanitized)
        let missingHours = max(0, course.minHoursRequired - currentHours)
        if !missingPrereqs.isEmpty || missingHours > 0 {
            return DynamicGridToggleResult(
                updatedCompletedCodes: sanitized,
                action: .blockedByPrerequisites,
                affectedCode: course.code,
                cascadeRemovedCodes: [],
                missingPrerequisites: missingPrereqs,
                missingHours: missingHours
            )
        }
        var updated = sanitized
        updated.insert(course.code)
        return DynamicGridToggleResult(
            updatedCompletedCodes: updated,
            action: .markedCompleted,
            affectedCode: course.code,
            cascadeRemovedCodes: [],
            missingPrerequisites: [],
            missingHours: 0
        )
        #endif
    }

    public static func completePeriod(
        matrix: DynamicCurriculumMatrix,
        period: Int,
        currentCompleted: Set<String>
    ) -> DynamicGridPeriodCompletionResult {
        let sanitizedInitial = sanitizeCompleted(matrix: matrix, completedCodes: currentCompleted)
        let periodCourses = matrix.courses(inPeriod: period)
        guard !periodCourses.isEmpty else {
            return DynamicGridPeriodCompletionResult(
                period: period,
                updatedCompletedCodes: sanitizedInitial,
                newlyCompletedCodes: [],
                alreadyCompletedCodes: [],
                blockedCodes: []
            )
        }

        let initialNormalized = normalizedSet(sanitizedInitial)
        var workingCompleted = sanitizedInitial
        var workingNormalized = initialNormalized
        var newlyCompletedNormalized: Set<String> = []

        var progressed = true
        while progressed {
            progressed = false
            let currentHours = completedHours(matrix: matrix, completedCodes: workingCompleted)
            for course in periodCourses {
                let normalizedCode = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                if workingNormalized.contains(normalizedCode) { continue }
                let prereqsSatisfied = course.prerequisites.allSatisfy {
                    workingNormalized.contains($0.trimmingCharacters(in: .whitespacesAndNewlines).uppercased())
                }
                let hoursSatisfied = currentHours >= course.minHoursRequired
                if prereqsSatisfied && hoursSatisfied {
                    workingCompleted.insert(course.code)
                    workingNormalized.insert(normalizedCode)
                    newlyCompletedNormalized.insert(normalizedCode)
                    progressed = true
                }
            }
        }

        let alreadyCompletedCodes = periodCourses
            .filter { initialNormalized.contains($0.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()) }
            .map(\.code)
        let newlyCompletedCodes = periodCourses
            .filter { newlyCompletedNormalized.contains($0.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()) }
            .map(\.code)
        let blockedCodes = periodCourses
            .filter { !workingNormalized.contains($0.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()) }
            .map(\.code)

        return DynamicGridPeriodCompletionResult(
            period: period,
            updatedCompletedCodes: workingCompleted,
            newlyCompletedCodes: newlyCompletedCodes,
            alreadyCompletedCodes: alreadyCompletedCodes,
            blockedCodes: blockedCodes
        )
    }

    public static func summarize(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        alreadySanitized: Bool = false
    ) -> DynamicGridSummary {
        #if canImport(CampusCoreFFI)
        let summary = CampusCoreFFI.curriculumSummarizeProgress(
            matrix: matrix.toFfi(),
            completedCodes: Array(completedCodes),
            alreadySanitized: alreadySanitized
        )
        return DynamicGridSummary(
            completedHours: Int(summary.completedHours),
            totalGridHours: Int(summary.totalGridHours),
            completionPercent: Int(summary.completionPercent),
            completedCount: Int(summary.completedCount),
            totalCount: Int(summary.totalCount)
        )
        #else
        let sanitized = alreadySanitized
            ? completedCodes
            : sanitizeCompleted(matrix: matrix, completedCodes: completedCodes)
        let completedHrs = completedHours(matrix: matrix, completedCodes: sanitized)
        let totalHrs = matrix.totalGridHours
        let percent: Int = {
            guard totalHrs > 0 else { return 0 }
            let raw = (Double(completedHrs) * 100.0 / Double(totalHrs)).rounded()
            return min(100, max(0, Int(raw)))
        }()
        return DynamicGridSummary(
            completedHours: completedHrs,
            totalGridHours: totalHrs,
            completionPercent: percent,
            completedCount: sanitized.count,
            totalCount: matrix.courses.count
        )
        #endif
    }

    // MARK: - Regras de Ajuste UFOP, Quebras e Exceções (Paridade Rust Core)

    public static func ufopDefaultWeeklyHoursLimit(
        courseCode: String,
        courseName: String
    ) -> Int {
        #if canImport(CampusCoreFFI)
        return Int(
            CampusCoreFFI.curriculumUfopDefaultWeeklyHoursLimit(
                courseCode: courseCode,
                courseName: courseName
            )
        )
        #else
        let code = courseCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let normName = DynamicCurriculumCatalog.normalizeLookupText(courseName)
        if code == "MED" || normName == "medicina" {
            return 34
        }
        if code == "AUT"
            || code == "PRO"
            || normName.contains("controle e automacao")
            || (normName.contains("engenharia de producao")
                && !normName.contains("monlevade")
                && !normName.contains("jm")) {
            return 24
        }
        return 32
        #endif
    }

    private static func normalizedOverrides(
        _ overrides: [String: DynamicCourseOverride]
    ) -> [String: DynamicCourseOverride] {
        var map: [String: DynamicCourseOverride] = [:]
        map.reserveCapacity(overrides.count)
        for (rawKey, rawValue) in overrides {
            let key = rawKey.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            let valKey = rawValue.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            let finalKey = valKey.isEmpty ? key : valKey
            guard !finalKey.isEmpty else { continue }
            var normalized = rawValue
            normalized.code = finalKey
            map[finalKey] = normalized
        }
        return map
    }

    private static func effectiveRoleFor(
        course: DynamicCourseNode,
        overrides: [String: DynamicCourseOverride]
    ) -> DynamicCourseRoleOverride {
        let key = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard let role = overrides[key]?.roleOverride, role != .matrixDefault else {
            return course.isElective ? .elective : .mandatory
        }
        return role
    }

    private static func isCountedInGridTotals(_ role: DynamicCourseRoleOverride) -> Bool {
        role != .facultative && role != .waived
    }

    private static func satisfiedPrereqCodes(
        matrix: DynamicCurriculumMatrix,
        completedUpper: Set<String>,
        overrides: [String: DynamicCourseOverride]
    ) -> Set<String> {
        var satisfied = completedUpper
        for course in matrix.courses {
            let codeUpper = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            if let ov = overrides[codeUpper], ov.roleOverride == .waived, ov.countsAsPrereqWhenWaived {
                satisfied.insert(codeUpper)
            }
        }
        return satisfied
    }

    private static func earliestPendingMandatoryPeriod(
        matrix: DynamicCurriculumMatrix,
        completedUpper: Set<String>,
        overrides: [String: DynamicCourseOverride]
    ) -> Int? {
        matrix.courses
            .filter { $0.period > 0 }
            .filter { course in
                let codeUpper = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                return !completedUpper.contains(codeUpper)
                    && effectiveRoleFor(course: course, overrides: overrides) == .mandatory
            }
            .map(\.period)
            .min()
    }

    public static func sanitizeCompleted(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: [String: DynamicCourseOverride],
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ) -> Set<String> {
        let normOverrides = normalizedOverrides(overrides)
        if normOverrides.isEmpty {
            return sanitizeCompleted(matrix: matrix, completedCodes: completedCodes)
        }
        #if canImport(CampusCoreFFI)
        return Set(
            CampusCoreFFI.curriculumSanitizeCompletedWithOptions(
                matrix: matrix.toFfi(),
                completedCodes: Array(completedCodes),
                options: ruleSettings.toFfiOptions(overrides: normOverrides)
            )
        )
        #else
        let normalizedInput = normalizedSet(completedCodes)
        var validUpper = Set(
            matrix.courses
                .map { $0.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() }
                .filter { normalizedInput.contains($0) }
        )
        var didPrune = true
        while didPrune {
            didPrune = false
            let currentHours = matrix.courses.reduce(0) { sum, course in
                validUpper.contains(course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased())
                    ? sum + course.workloadHours
                    : sum
            }
            let satisfied = satisfiedPrereqCodes(matrix: matrix, completedUpper: validUpper, overrides: normOverrides)
            for course in matrix.courses {
                let codeUpper = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                if !validUpper.contains(codeUpper) { continue }
                if normOverrides[codeUpper]?.prerequisiteWaived == true { continue }
                let hasMissingPrereq = course.prerequisites.contains {
                    !satisfied.contains($0.trimmingCharacters(in: .whitespacesAndNewlines).uppercased())
                }
                let hoursExcludingSelf = max(0, currentHours - course.workloadHours)
                if hasMissingPrereq || course.minHoursRequired > hoursExcludingSelf {
                    validUpper.remove(codeUpper)
                    didPrune = true
                }
            }
        }
        return Set(
            matrix.courses
                .filter { validUpper.contains($0.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()) }
                .map(\.code)
        )
        #endif
    }

    public static func consecutiveWindowInfo(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: [String: DynamicCourseOverride] = [:],
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ) -> DynamicConsecutiveWindowInfo {
        let normOverrides = normalizedOverrides(overrides)
        #if canImport(CampusCoreFFI)
        let info = CampusCoreFFI.curriculumConsecutiveWindowInfo(
            matrix: matrix.toFfi(),
            completedCodes: Array(completedCodes),
            options: ruleSettings.toFfiOptions(overrides: normOverrides)
        )
        return DynamicConsecutiveWindowInfo(
            earliestPendingMandatoryPeriod: info.earliestPendingMandatoryPeriod.map(Int.init),
            maxRegularPeriod: info.maxRegularPeriod.map(Int.init),
            windowSize: Int(info.windowSize)
        )
        #else
        let sanitized = sanitizeCompleted(
            matrix: matrix,
            completedCodes: completedCodes,
            overrides: normOverrides,
            ruleSettings: ruleSettings
        )
        let sanitizedUpper = normalizedSet(sanitized)
        let earliest = earliestPendingMandatoryPeriod(
            matrix: matrix,
            completedUpper: sanitizedUpper,
            overrides: normOverrides
        )
        let maxRegular: Int? = ruleSettings.consecutivePeriodWindow <= 0
            ? nil
            : earliest.map { $0 + max(0, ruleSettings.consecutivePeriodWindow - 1) }
        return DynamicConsecutiveWindowInfo(
            earliestPendingMandatoryPeriod: earliest,
            maxRegularPeriod: maxRegular,
            windowSize: ruleSettings.consecutivePeriodWindow
        )
        #endif
    }

    public static func evaluateAll(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: [String: DynamicCourseOverride],
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ) -> [String: DynamicCourseEvaluation] {
        let normOverrides = normalizedOverrides(overrides)
        #if canImport(CampusCoreFFI)
        let states = CampusCoreFFI.curriculumEvaluateAllStatusesWithOptions(
            matrix: matrix.toFfi(),
            completedCodes: Array(completedCodes),
            options: ruleSettings.toFfiOptions(overrides: normOverrides)
        )
        var indexed: [String: DynamicCourseEvaluation] = [:]
        indexed.reserveCapacity(states.count)
        for state in states {
            let key = state.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            indexed[key] = DynamicCourseEvaluation(
                code: state.code,
                status: state.status.toSwiftModel(),
                missingPrerequisites: state.missingPrerequisites,
                missingHours: Int(state.missingHours),
                unlockedByWaiver: state.unlockedByWaiver,
                exceedsConsecutivePeriods: state.exceedsConsecutivePeriods,
                consecutivePeriodWaived: state.consecutivePeriodWaived,
                effectiveRole: state.effectiveRole.toSwiftModel()
            )
        }
        return indexed
        #else
        let sanitized = sanitizeCompleted(
            matrix: matrix,
            completedCodes: completedCodes,
            overrides: normOverrides,
            ruleSettings: ruleSettings
        )
        let sanitizedUpper = normalizedSet(sanitized)
        let currentHours = matrix.courses.reduce(0) { sum, course in
            sanitizedUpper.contains(course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased())
                ? sum + course.workloadHours
                : sum
        }
        let satisfied = satisfiedPrereqCodes(matrix: matrix, completedUpper: sanitizedUpper, overrides: normOverrides)
        let earliest = earliestPendingMandatoryPeriod(matrix: matrix, completedUpper: sanitizedUpper, overrides: normOverrides)
        var indexed: [String: DynamicCourseEvaluation] = [:]
        indexed.reserveCapacity(matrix.courses.count)
        for course in matrix.courses {
            let key = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            let role = effectiveRoleFor(course: course, overrides: normOverrides)
            let prereqWaived = normOverrides[key]?.prerequisiteWaived == true
            let pcWaived = normOverrides[key]?.consecutivePeriodWaived == true
            let isCompleted = sanitizedUpper.contains(key)
            let missingPrereqs = course.prerequisites.filter {
                !satisfied.contains($0.trimmingCharacters(in: .whitespacesAndNewlines).uppercased())
            }
            let hoursForCheck = isCompleted ? max(0, currentHours - course.workloadHours) : currentHours
            let missingHours = max(0, course.minHoursRequired - hoursForCheck)
            let hasUnmet = !missingPrereqs.isEmpty || missingHours > 0
            let exceedsPc = ruleSettings.consecutivePeriodWindow > 0
                && course.period > 0
                && !isCompleted
                && role != .waived
                && !pcWaived
                && (earliest.map { course.period >= $0 + ruleSettings.consecutivePeriodWindow } ?? false)
            if isCompleted {
                indexed[key] = DynamicCourseEvaluation(
                    code: course.code,
                    status: .completed,
                    missingPrerequisites: missingPrereqs,
                    missingHours: missingHours,
                    unlockedByWaiver: prereqWaived && hasUnmet,
                    exceedsConsecutivePeriods: false,
                    consecutivePeriodWaived: pcWaived,
                    effectiveRole: role
                )
            } else if role == .waived {
                indexed[key] = DynamicCourseEvaluation(
                    code: course.code,
                    status: .available,
                    missingPrerequisites: missingPrereqs,
                    missingHours: missingHours,
                    unlockedByWaiver: false,
                    exceedsConsecutivePeriods: false,
                    consecutivePeriodWaived: pcWaived,
                    effectiveRole: role
                )
            } else {
                let st: DynamicCourseStatus = (!hasUnmet || prereqWaived) ? .available : .locked
                indexed[key] = DynamicCourseEvaluation(
                    code: course.code,
                    status: st,
                    missingPrerequisites: missingPrereqs,
                    missingHours: missingHours,
                    unlockedByWaiver: prereqWaived && hasUnmet,
                    exceedsConsecutivePeriods: exceedsPc,
                    consecutivePeriodWaived: pcWaived,
                    effectiveRole: role
                )
            }
        }
        return indexed
        #endif
    }

    public static func evaluateAllStatuses(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: [String: DynamicCourseOverride],
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ) -> [String: DynamicCourseStatus] {
        let evaluated = evaluateAll(
            matrix: matrix,
            completedCodes: completedCodes,
            overrides: overrides,
            ruleSettings: ruleSettings
        )
        var result: [String: DynamicCourseStatus] = [:]
        result.reserveCapacity(evaluated.count)
        for (_, ev) in evaluated {
            result[ev.code] = ev.status
        }
        return result
    }

    public static func toggleCourse(
        matrix: DynamicCurriculumMatrix,
        courseCode: String,
        completedCodes: Set<String>,
        overrides: [String: DynamicCourseOverride],
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ) -> DynamicGridToggleResult {
        let normOverrides = normalizedOverrides(overrides)
        if normOverrides.isEmpty {
            return toggleCourse(matrix: matrix, courseCode: courseCode, completedCodes: completedCodes)
        }
        #if canImport(CampusCoreFFI)
        let res = CampusCoreFFI.curriculumToggleCourseWithOptions(
            matrix: matrix.toFfi(),
            courseCode: courseCode,
            completedCodes: Array(completedCodes),
            options: ruleSettings.toFfiOptions(overrides: normOverrides)
        )
        return DynamicGridToggleResult(
            updatedCompletedCodes: Set(res.updatedCompletedCodes),
            action: res.action.toSwiftModel(),
            affectedCode: res.affectedCode,
            cascadeRemovedCodes: res.cascadeRemovedCodes,
            missingPrerequisites: res.missingPrerequisites,
            missingHours: Int(res.missingHours)
        )
        #else
        let cleanCode = courseCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let sanitized = sanitizeCompleted(
            matrix: matrix,
            completedCodes: completedCodes,
            overrides: normOverrides,
            ruleSettings: ruleSettings
        )
        guard let course = matrix.course(forCode: cleanCode) else {
            return DynamicGridToggleResult(
                updatedCompletedCodes: sanitized,
                action: .noChange,
                affectedCode: cleanCode,
                cascadeRemovedCodes: [],
                missingPrerequisites: [],
                missingHours: 0
            )
        }
        let courseUpper = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        if sanitized.contains(course.code) {
            var remaining = sanitized
            remaining.remove(course.code)
            var cascadeSet: Set<String> = []
            var didRemove = true
            while didRemove {
                didRemove = false
                let remainingUpper = normalizedSet(remaining)
                let currentHours = completedHours(matrix: matrix, completedCodes: remaining)
                let satisfied = satisfiedPrereqCodes(matrix: matrix, completedUpper: remainingUpper, overrides: normOverrides)
                for candidate in matrix.courses where remaining.contains(candidate.code) {
                    let candUpper = candidate.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                    if normOverrides[candUpper]?.prerequisiteWaived == true { continue }
                    let missingPrereq = candidate.prerequisites.contains {
                        !satisfied.contains($0.trimmingCharacters(in: .whitespacesAndNewlines).uppercased())
                    }
                    let hoursExcludingSelf = max(0, currentHours - candidate.workloadHours)
                    if missingPrereq || candidate.minHoursRequired > hoursExcludingSelf {
                        remaining.remove(candidate.code)
                        cascadeSet.insert(candidate.code)
                        didRemove = true
                    }
                }
            }
            let orderedCascade = matrix.courses.map(\.code).filter { cascadeSet.contains($0) }.sorted()
            return DynamicGridToggleResult(
                updatedCompletedCodes: remaining,
                action: .unmarkedWithCascade,
                affectedCode: course.code,
                cascadeRemovedCodes: orderedCascade,
                missingPrerequisites: [],
                missingHours: 0
            )
        }
        let satisfied = satisfiedPrereqCodes(matrix: matrix, completedUpper: normalizedSet(sanitized), overrides: normOverrides)
        let missingPrereqs = course.prerequisites.filter {
            !satisfied.contains($0.trimmingCharacters(in: .whitespacesAndNewlines).uppercased())
        }
        let currentHours = completedHours(matrix: matrix, completedCodes: sanitized)
        let missingHours = max(0, course.minHoursRequired - currentHours)
        let waived = normOverrides[courseUpper]?.prerequisiteWaived == true
        if (!missingPrereqs.isEmpty || missingHours > 0) && !waived {
            return DynamicGridToggleResult(
                updatedCompletedCodes: sanitized,
                action: .blockedByPrerequisites,
                affectedCode: course.code,
                cascadeRemovedCodes: [],
                missingPrerequisites: missingPrereqs,
                missingHours: missingHours
            )
        }
        var updated = sanitized
        updated.insert(course.code)
        return DynamicGridToggleResult(
            updatedCompletedCodes: updated,
            action: .markedCompleted,
            affectedCode: course.code,
            cascadeRemovedCodes: [],
            missingPrerequisites: [],
            missingHours: 0
        )
        #endif
    }

    public static func completePeriod(
        matrix: DynamicCurriculumMatrix,
        period: Int,
        currentCompleted: Set<String>,
        overrides: [String: DynamicCourseOverride],
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ) -> DynamicGridPeriodCompletionResult {
        let normOverrides = normalizedOverrides(overrides)
        if normOverrides.isEmpty {
            return completePeriod(matrix: matrix, period: period, currentCompleted: currentCompleted)
        }
        let sanitizedInitial = sanitizeCompleted(
            matrix: matrix,
            completedCodes: currentCompleted,
            overrides: normOverrides,
            ruleSettings: ruleSettings
        )
        let periodCourses = matrix.courses(inPeriod: period)
        guard !periodCourses.isEmpty else {
            return DynamicGridPeriodCompletionResult(
                period: period,
                updatedCompletedCodes: sanitizedInitial,
                newlyCompletedCodes: [],
                alreadyCompletedCodes: [],
                blockedCodes: []
            )
        }

        let initialNormalized = normalizedSet(sanitizedInitial)
        var workingCompleted = sanitizedInitial
        var workingNormalized = initialNormalized
        var newlyCompletedNormalized: Set<String> = []

        var progressed = true
        while progressed {
            progressed = false
            let currentHours = completedHours(matrix: matrix, completedCodes: workingCompleted)
            let satisfied = satisfiedPrereqCodes(matrix: matrix, completedUpper: workingNormalized, overrides: normOverrides)
            for course in periodCourses {
                let normalizedCode = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                if workingNormalized.contains(normalizedCode) { continue }
                let prereqWaived = normOverrides[normalizedCode]?.prerequisiteWaived == true
                let prereqsSatisfied = course.prerequisites.allSatisfy {
                    satisfied.contains($0.trimmingCharacters(in: .whitespacesAndNewlines).uppercased())
                }
                let hoursSatisfied = currentHours >= course.minHoursRequired
                if (prereqsSatisfied && hoursSatisfied) || prereqWaived {
                    workingCompleted.insert(course.code)
                    workingNormalized.insert(normalizedCode)
                    newlyCompletedNormalized.insert(normalizedCode)
                    progressed = true
                }
            }
        }

        let alreadyCompletedCodes = periodCourses
            .filter { initialNormalized.contains($0.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()) }
            .map(\.code)
        let newlyCompletedCodes = periodCourses
            .filter { newlyCompletedNormalized.contains($0.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()) }
            .map(\.code)
        let blockedCodes = periodCourses
            .filter { !workingNormalized.contains($0.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()) }
            .map(\.code)

        return DynamicGridPeriodCompletionResult(
            period: period,
            updatedCompletedCodes: workingCompleted,
            newlyCompletedCodes: newlyCompletedCodes,
            alreadyCompletedCodes: alreadyCompletedCodes,
            blockedCodes: blockedCodes
        )
    }

    public static func summarize(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: [String: DynamicCourseOverride],
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings(),
        alreadySanitized: Bool = false
    ) -> DynamicGridSummary {
        let normOverrides = normalizedOverrides(overrides)
        if normOverrides.isEmpty {
            return summarize(matrix: matrix, completedCodes: completedCodes, alreadySanitized: alreadySanitized)
        }
        #if canImport(CampusCoreFFI)
        let summary = CampusCoreFFI.curriculumSummarizeProgressWithOptions(
            matrix: matrix.toFfi(),
            completedCodes: Array(completedCodes),
            options: ruleSettings.toFfiOptions(overrides: normOverrides),
            alreadySanitized: alreadySanitized
        )
        return DynamicGridSummary(
            completedHours: Int(summary.completedHours),
            totalGridHours: Int(summary.totalGridHours),
            completionPercent: Int(summary.completionPercent),
            completedCount: Int(summary.completedCount),
            totalCount: Int(summary.totalCount)
        )
        #else
        let sanitized = alreadySanitized
            ? completedCodes
            : sanitizeCompleted(
                matrix: matrix,
                completedCodes: completedCodes,
                overrides: normOverrides,
                ruleSettings: ruleSettings
            )
        let validUpper = normalizedSet(sanitized)
        var completedHrs = 0
        var totalHrs = 0
        var completedCnt = 0
        var totalCnt = 0
        for course in matrix.courses {
            let codeUpper = course.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            let role = effectiveRoleFor(course: course, overrides: normOverrides)
            guard isCountedInGridTotals(role) else { continue }
            totalHrs += course.workloadHours
            totalCnt += 1
            if validUpper.contains(codeUpper) {
                completedHrs += course.workloadHours
                completedCnt += 1
            }
        }
        let percent: Int = {
            guard totalHrs > 0 else { return 0 }
            let raw = (Double(completedHrs) * 100.0 / Double(totalHrs)).rounded()
            return min(100, max(0, Int(raw)))
        }()
        return DynamicGridSummary(
            completedHours: completedHrs,
            totalGridHours: totalHrs,
            completionPercent: percent,
            completedCount: completedCnt,
            totalCount: totalCnt
        )
        #endif
    }
}
