import Foundation

// MARK: - Modelos e Motor do Planejador de Semestre (Paridade Android ↔ iOS)

public enum PlannerDay: String, CaseIterable, Codable, Hashable, Identifiable, Sendable {
    case seg = "SEG"
    case ter = "TER"
    case qua = "QUA"
    case qui = "QUI"
    case sex = "SEX"

    public var id: String { rawValue }

    public var shortLabel: String {
        switch self {
        case .seg: return "Seg"
        case .ter: return "Ter"
        case .qua: return "Qua"
        case .qui: return "Qui"
        case .sex: return "Sex"
        }
    }

    public var fullLabel: String {
        switch self {
        case .seg: return "Segunda-feira"
        case .ter: return "Terça-feira"
        case .qua: return "Quarta-feira"
        case .qui: return "Quinta-feira"
        case .sex: return "Sexta-feira"
        }
    }

    public var dayOfWeek: Int {
        switch self {
        case .seg: return 1
        case .ter: return 2
        case .qua: return 3
        case .qui: return 4
        case .sex: return 5
        }
    }

    public static func from(dayOfWeek: Int) -> PlannerDay? {
        switch dayOfWeek {
        case 1: return .seg
        case 2: return .ter
        case 3: return .qua
        case 4: return .qui
        case 5: return .sex
        default: return nil
        }
    }

    public static func from(code: String) -> PlannerDay? {
        PlannerDay(rawValue: UfopOfferingsCatalog.normalizeDayCode(code))
    }
}

public enum PlannerTurno: String, CaseIterable, Codable, Hashable, Identifiable, Sendable {
    case manha = "manha"
    case tarde = "tarde"
    case noite = "noite"

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .manha: return "Manhã"
        case .tarde: return "Tarde"
        case .noite: return "Noite"
        }
    }
}

public enum PlannerTurnoFilter: String, CaseIterable, Identifiable, Sendable {
    case all = "all"
    case manha = "manha"
    case tarde = "tarde"
    case noite = "noite"

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .all: return "Todos"
        case .manha: return "Manhã"
        case .tarde: return "Tarde"
        case .noite: return "Noite"
        }
    }
}

public enum PlannerCatalogFilter: String, CaseIterable, Identifiable, Sendable {
    case available = "available"
    case noConflict = "no_conflict"
    case selected = "selected"
    case all = "all"

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .available: return "Disponíveis"
        case .noConflict: return "Sem conflito"
        case .selected: return "No plano"
        case .all: return "Todas"
        }
    }
}

public enum PlannerHighlightFilter: String, Hashable, Sendable {
    case planned
    case enrolled
    case conflict
}

public struct PlannerTimeSlot: Hashable, Identifiable, Sendable {
    public let time: String
    public let end: String
    public let turno: PlannerTurno

    public var id: String { time }

    public init(time: String, end: String, turno: PlannerTurno) {
        self.time = time
        self.end = end
        self.turno = turno
    }

    public static let allSlots: [PlannerTimeSlot] = UfopOfferingsCatalog.canonicalTimeSlots.map {
        PlannerTimeSlot(
            time: $0.time,
            end: $0.end,
            turno: PlannerTurno(rawValue: $0.turno) ?? .manha
        )
    }

    public static func slots(for filter: PlannerTurnoFilter) -> [PlannerTimeSlot] {
        switch filter {
        case .all: return allSlots
        case .manha: return allSlots.filter { $0.turno == .manha }
        case .tarde: return allSlots.filter { $0.turno == .tarde }
        case .noite: return allSlots.filter { $0.turno == .noite }
        }
    }
}

public enum PlannerItemStatus: String, Codable, Hashable, Sendable {
    case enrolled = "ENROLLED"
    case planned = "PLANNED"
}

public struct PlannerItem: Codable, Hashable, Identifiable, Sendable {
    public let code: String
    public var turmaId: String
    public var status: PlannerItemStatus

    public var id: String { code }

    public init(code: String, turmaId: String, status: PlannerItemStatus) {
        self.code = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        self.turmaId = turmaId.trimmingCharacters(in: .whitespacesAndNewlines)
        self.status = status
    }
}

public struct PlannerScenario: Codable, Hashable, Identifiable, Sendable {
    public let id: String
    public var name: String
    public var maxHours: Int
    public var items: [PlannerItem]
    public var blockedSlots: [String]

    public init(
        id: String,
        name: String,
        maxHours: Int = 24,
        items: [PlannerItem] = [],
        blockedSlots: [String] = []
    ) {
        self.id = id
        self.name = name
        self.maxHours = max(4, maxHours)
        self.items = items
        self.blockedSlots = blockedSlots
    }
}

public struct PlannerPersistedState: Codable, Hashable, Sendable {
    public let schemaVersion: Int
    public var activeScenarioId: String
    public var scenarios: [PlannerScenario]
    public var customOfferings: [UfopOfferingCourse]

    public init(
        schemaVersion: Int = 1,
        activeScenarioId: String,
        scenarios: [PlannerScenario],
        customOfferings: [UfopOfferingCourse] = []
    ) {
        self.schemaVersion = schemaVersion
        self.activeScenarioId = activeScenarioId
        self.scenarios = scenarios
        self.customOfferings = customOfferings
    }
}

public enum PlannerAvailabilityStatus: String, Hashable, Sendable {
    case available
    case blocked
    case completed
    case enrolled
    case planned
}

public struct PlannerCourseCurriculumInfo: Hashable, Sendable {
    public let gradeStatus: PlannerAvailabilityStatus
    public let periodLabel: String?
    public let prereqNote: String?
    public let missingPrerequisites: [String]
    public let workloadHours: Int?
    public let unlockedByWaiver: Bool
    public let exceedsConsecutivePeriods: Bool
    public let consecutivePeriodWaived: Bool
    public let seatRequest: DynamicSeatRequestType
    public let effectiveRole: DynamicCourseRoleOverride

    public init(
        gradeStatus: PlannerAvailabilityStatus,
        periodLabel: String? = nil,
        prereqNote: String? = nil,
        missingPrerequisites: [String] = [],
        workloadHours: Int? = nil,
        unlockedByWaiver: Bool = false,
        exceedsConsecutivePeriods: Bool = false,
        consecutivePeriodWaived: Bool = false,
        seatRequest: DynamicSeatRequestType = .none,
        effectiveRole: DynamicCourseRoleOverride = .matrixDefault
    ) {
        self.gradeStatus = gradeStatus
        self.periodLabel = periodLabel
        self.prereqNote = prereqNote
        self.missingPrerequisites = missingPrerequisites
        self.workloadHours = workloadHours
        self.unlockedByWaiver = unlockedByWaiver
        self.exceedsConsecutivePeriods = exceedsConsecutivePeriods
        self.consecutivePeriodWaived = consecutivePeriodWaived
        self.seatRequest = seatRequest
        self.effectiveRole = effectiveRole
    }
}

public struct PlannerSlotFilter: Equatable, Hashable, Sendable {
    public let day: PlannerDay
    public let time: String

    public var label: String {
        "Livres em \(day.shortLabel) · \(time)"
    }

    public init(day: PlannerDay, time: String) {
        self.day = day
        self.time = time
    }
}

public struct PlannerOccupancyEntry: Hashable, Identifiable, Sendable {
    public let item: PlannerItem
    public let course: UfopOfferingCourse
    public let turma: UfopOfferingTurma

    public var id: String { "\(item.code)_\(item.turmaId)" }

    public init(item: PlannerItem, course: UfopOfferingCourse, turma: UfopOfferingTurma) {
        self.item = item
        self.course = course
        self.turma = turma
    }
}

public struct PlannerConflict: Hashable, Identifiable, Sendable {
    public let key: String
    public let day: String
    public let time: String
    public let entries: [PlannerOccupancyEntry]

    public var id: String { key }

    public var dayShortLabel: String {
        PlannerDay.from(code: day)?.shortLabel ?? day
    }

    public var summaryDescription: String {
        let codes = entries.map { $0.item.code }.joined(separator: " × ")
        return "Conflito: \(codes) (\(dayShortLabel) \(time))"
    }

    public init(key: String, day: String, time: String, entries: [PlannerOccupancyEntry]) {
        self.key = key
        self.day = day
        self.time = time
        self.entries = entries
    }
}

public struct PlannerCombinationChoice: Hashable, Sendable {
    public let code: String
    public let turmaId: String

    public init(code: String, turmaId: String) {
        self.code = code
        self.turmaId = turmaId
    }
}

public struct PlannerApplyPreviewItem: Hashable, Identifiable, Sendable {
    public let code: String
    public let name: String
    public let department: String
    public let turmaId: String
    public let turmaLabel: String
    public let professors: String
    public let location: String
    public let hoursWeek: Int
    public let workloadHours: Int
    public let slotsSummary: String
    public let alreadyEnrolledInStore: Bool
    public let isEad: Bool

    public var id: String { "\(code)_\(turmaId)" }

    public init(
        code: String,
        name: String,
        department: String,
        turmaId: String,
        turmaLabel: String,
        professors: String,
        location: String,
        hoursWeek: Int,
        workloadHours: Int,
        slotsSummary: String,
        alreadyEnrolledInStore: Bool,
        isEad: Bool
    ) {
        self.code = code
        self.name = name
        self.department = department
        self.turmaId = turmaId
        self.turmaLabel = turmaLabel
        self.professors = professors
        self.location = location
        self.hoursWeek = hoursWeek
        self.workloadHours = workloadHours
        self.slotsSummary = slotsSummary
        self.alreadyEnrolledInStore = alreadyEnrolledInStore
        self.isEad = isEad
    }
}

public struct PlannerApplyResult: Equatable, Sendable {
    public let addedCount: Int
    public let skippedDuplicatesCount: Int
    public let addedCodes: [String]

    public init(addedCount: Int, skippedDuplicatesCount: Int, addedCodes: [String]) {
        self.addedCount = addedCount
        self.skippedDuplicatesCount = skippedDuplicatesCount
        self.addedCodes = addedCodes
    }
}

// MARK: - Motor Puro do Planejador de Semestre

public enum SemesterPlannerEngine {

    public static func slotKey(day: String, time: String) -> String {
        "\(UfopOfferingsCatalog.normalizeDayCode(day))_\(UfopOfferingsCatalog.normalizeHHMM(time))"
    }

    public static func slotKey(day: PlannerDay, time: String) -> String {
        "\(day.rawValue)_\(UfopOfferingsCatalog.normalizeHHMM(time))"
    }

    // MARK: - Fusão de Catálogo + Importações + Matérias Matriculadas

    public static func mergeOfferings(
        catalog: [UfopOfferingCourse],
        custom: [UfopOfferingCourse],
        store: CampusStore
    ) -> [UfopOfferingCourse] {
        var byCode: [String: UfopOfferingCourse] = [:]
        var orderedCodes: [String] = []

        func upsert(_ course: UfopOfferingCourse, prepend: Bool = false) {
            let key = course.code.uppercased()
            guard !key.isEmpty else { return }
            if let existing = byCode[key] {
                var mergedTurmas = existing.turmas
                for t in course.turmas where !mergedTurmas.contains(where: { $0.id == t.id }) {
                    mergedTurmas.append(t)
                }
                byCode[key] = UfopOfferingCourse(
                    code: existing.code,
                    name: existing.name.isEmpty ? course.name : existing.name,
                    department: existing.department.isEmpty ? course.department : existing.department,
                    departmentName: existing.departmentName.isEmpty ? course.departmentName : existing.departmentName,
                    modality: existing.modality.isEmpty ? course.modality : existing.modality,
                    hoursWeek: max(existing.hoursWeek, course.hoursWeek),
                    turmas: mergedTurmas
                )
            } else {
                byCode[key] = course
                if prepend {
                    orderedCodes.insert(key, at: 0)
                } else {
                    orderedCodes.append(key)
                }
            }
        }

        for c in catalog {
            upsert(c)
        }
        for c in custom {
            upsert(c, prepend: true)
        }

        // Garante que disciplinas já matriculadas no semestre ativo existam no catálogo
        let activeSem = store.selectedSemesterFilter
        let enrolledDisciplines = store.disciplines.filter {
            activeSem.isEmpty || $0.semester.caseInsensitiveCompare(activeSem) == .orderedSame
        }

        for disc in enrolledDisciplines {
            let code = disc.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            guard !code.isEmpty else { continue }
            if byCode[code] != nil { continue }

            let storeSlots = store.listCourseSlots(courseId: disc.id)
            let convertedSlots = convertStoreSlotsToOfferingSlots(storeSlots)
            let turmaId = store.turmaByCourseId[disc.id]?.trimmingCharacters(in: .whitespacesAndNewlines)
            let resolvedTurmaId = (turmaId?.isEmpty == false) ? turmaId! : "11"
            let turmaLabel = resolvedTurmaId.uppercased().hasSuffix("T") ? resolvedTurmaId.uppercased() : "\(resolvedTurmaId)T"
            let rawSchedule = formatSlotsCompact(convertedSlots)
            let profs = disc.professor.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? [] : [disc.professor]
            let turma = UfopOfferingTurma(
                id: resolvedTurmaId,
                label: turmaLabel,
                type: store.isCourseEad(disc.id) ? "A Distância" : "Presencial",
                professors: profs,
                building: disc.location,
                rawSchedule: rawSchedule,
                slots: convertedSlots
            )
            let deptCode = CampusStore.departmentAcronym(from: disc.department).uppercased()
            let hoursWeek = max(2, convertedSlots.isEmpty ? max(2, disc.workloadHours / 15) : convertedSlots.count)
            let synthetic = UfopOfferingCourse(
                code: code,
                name: disc.name,
                department: deptCode.isEmpty ? "UFOP" : deptCode,
                departmentName: disc.department,
                modality: store.isCourseEad(disc.id) ? "A Distância" : "Presencial",
                hoursWeek: hoursWeek,
                turmas: [turma]
            )
            upsert(synthetic, prepend: true)
        }

        return orderedCodes.compactMap { byCode[$0] }
    }

    // MARK: - Cruzamento com Grade Dinâmica, Regras UFOP e Histórico Escolar

    public static func resolveStudentMatrix(for store: CampusStore) -> DynamicMatrixResolution {
        let earliestSemester = store.transcriptEntries
            .map { $0.semester.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .min { lhs, rhs in
                let l = DynamicCurriculumCatalog.parseSemesterTerm(lhs)
                let r = DynamicCurriculumCatalog.parseSemesterTerm(rhs)
                switch (l, r) {
                case let (.some(a), .some(b)): return (a.year, a.semester) < (b.year, b.semester)
                case (.some, .none): return true
                case (.none, .some): return false
                case (.none, .none): return lhs < rhs
                }
            }

        return DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName: store.studentProfile.courseName,
            registrationNumber: store.studentProfile.registrationNumber,
            earliestTranscriptSemester: earliestSemester,
            campusHint: store.studentProfile.campusName
        )
    }

    public static func defaultWeeklyHoursLimit(for store: CampusStore) -> Int {
        let matrix = resolveStudentMatrix(for: store).matrix
        let courseName = store.studentProfile.courseName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? matrix.courseName
            : store.studentProfile.courseName
        return DynamicGridEngine.ufopDefaultWeeklyHoursLimit(
            courseCode: matrix.courseCode,
            courseName: courseName
        )
    }

    public static func effectiveWeeklyHoursLimit(for store: CampusStore) -> Int {
        let matrix = resolveStudentMatrix(for: store).matrix
        let defaultLimit = defaultWeeklyHoursLimit(for: store)
        return store.dynamicGridRuleSettings.effectiveWeeklyLimit(
            forCourseCode: matrix.courseCode,
            defaultLimit: defaultLimit
        )
    }

    public static func buildCurriculumInfoMap(for store: CampusStore) -> [String: PlannerCourseCurriculumInfo] {
        let resolution = resolveStudentMatrix(for: store)
        let matrix = resolution.matrix
        let overrides = store.dynamicGridCourseOverrides(for: matrix.id)
        let ruleSettings = store.dynamicGridRuleSettings
        var completed = store.dynamicGridCompletedSet(for: matrix.id)

        // Une aprovações do Histórico Escolar importado
        let approvedStatuses: Set<String> = ["AP", "AE", "DP", "APROVADO", "DISPENSADO"]
        for entry in store.transcriptEntries {
            let statusUpper = entry.status.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            if approvedStatuses.contains(statusUpper) {
                let codeUpper = entry.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                if !codeUpper.isEmpty {
                    completed.insert(codeUpper)
                }
            }
        }

        let evaluations = DynamicGridEngine.evaluateAll(
            matrix: matrix,
            completedCodes: completed,
            overrides: overrides,
            ruleSettings: ruleSettings
        )
        let courseByCode = Dictionary(
            matrix.courses.map { ($0.code.uppercased(), $0) },
            uniquingKeysWith: { first, _ in first }
        )

        var map: [String: PlannerCourseCurriculumInfo] = [:]

        for course in matrix.courses {
            let codeUpper = course.code.uppercased()
            let evaluation = evaluations[codeUpper]
            let courseOverride = overrides[codeUpper]
            let dynStatus = evaluation?.status ?? .available
            let missing = evaluation?.missingPrerequisites ?? []
            let missingHours = evaluation?.missingHours ?? 0
            let unlockedByWaiver = evaluation?.unlockedByWaiver ?? false
            let exceedsPc = evaluation?.exceedsConsecutivePeriods ?? false
            let pcWaived = evaluation?.consecutivePeriodWaived ?? false
            let seatRequest = courseOverride?.seatRequest ?? .none
            let effectiveRole = evaluation?.effectiveRole ?? (course.isElective ? .elective : .mandatory)
            let periodLabel = course.period > 0 ? "\(course.period)º Período" : (course.isElective ? "Eletiva" : nil)

            switch dynStatus {
            case .completed:
                map[codeUpper] = PlannerCourseCurriculumInfo(
                    gradeStatus: .completed,
                    periodLabel: periodLabel,
                    prereqNote: "Disciplina já concluída na Grade Dinâmica",
                    missingPrerequisites: [],
                    workloadHours: course.workloadHours,
                    unlockedByWaiver: unlockedByWaiver,
                    exceedsConsecutivePeriods: false,
                    consecutivePeriodWaived: pcWaived,
                    seatRequest: seatRequest,
                    effectiveRole: effectiveRole
                )
            case .available:
                var notes: [String] = []
                if unlockedByWaiver {
                    notes.append("Liberada por quebra de pré-requisito / carga horária (requer pedido ao departamento).")
                }
                if exceedsPc {
                    notes.append("Excede a janela de períodos consecutivos (pode exigir quebra de PC no Colegiado).")
                } else if pcWaived {
                    notes.append("Quebra de períodos consecutivos registrada.")
                }
                if seatRequest != .none {
                    notes.append("Requerimento registrado: \(seatRequest.label).")
                }
                if effectiveRole == .waived {
                    notes.append("Dispensada na adaptação de matriz.")
                }
                map[codeUpper] = PlannerCourseCurriculumInfo(
                    gradeStatus: .available,
                    periodLabel: periodLabel,
                    prereqNote: notes.isEmpty ? nil : notes.joined(separator: " "),
                    missingPrerequisites: missing,
                    workloadHours: course.workloadHours,
                    unlockedByWaiver: unlockedByWaiver,
                    exceedsConsecutivePeriods: exceedsPc,
                    consecutivePeriodWaived: pcWaived,
                    seatRequest: seatRequest,
                    effectiveRole: effectiveRole
                )
            case .locked:
                let noteParts: [String] = {
                    var parts: [String] = []
                    if !missing.isEmpty {
                        let detailed = missing.map { prereqCode -> String in
                            if let node = courseByCode[prereqCode.uppercased()] {
                                return "\(node.code) (\(node.name))"
                            }
                            return prereqCode
                        }
                        parts.append("Requer \(detailed.joined(separator: ", "))")
                    }
                    if missingHours > 0 {
                        parts.append("Faltam \(missingHours)h integralizadas")
                    }
                    if exceedsPc {
                        parts.append("Excede períodos consecutivos")
                    }
                    if seatRequest != .none {
                        parts.append(seatRequest.label)
                    }
                    return parts
                }()
                let note = noteParts.isEmpty ? "Pré-requisito pendente na Grade Dinâmica." : noteParts.joined(separator: " · ")
                map[codeUpper] = PlannerCourseCurriculumInfo(
                    gradeStatus: .blocked,
                    periodLabel: periodLabel,
                    prereqNote: note,
                    missingPrerequisites: missing,
                    workloadHours: course.workloadHours,
                    unlockedByWaiver: false,
                    exceedsConsecutivePeriods: exceedsPc,
                    consecutivePeriodWaived: pcWaived,
                    seatRequest: seatRequest,
                    effectiveRole: effectiveRole
                )
            }
        }

        // Também marca como concluídas disciplinas aprovadas no histórico que estejam fora da matriz
        for code in completed where map[code] == nil {
            map[code] = PlannerCourseCurriculumInfo(
                gradeStatus: .completed,
                periodLabel: nil,
                prereqNote: "Disciplina já concluída no Histórico Escolar",
                missingPrerequisites: [],
                workloadHours: nil
            )
        }

        return map
    }

    // MARK: - Pré-População com Matérias Matriculadas

    public static func buildInitialScenario(
        store: CampusStore,
        offerings: [UfopOfferingCourse],
        semesterLabel: String = "2026/2"
    ) -> PlannerScenario {
        let offeringsByCode = Dictionary(
            offerings.map { ($0.code.uppercased(), $0) },
            uniquingKeysWith: { first, _ in first }
        )
        let activeSem = store.selectedSemesterFilter
        let enrolledDisciplines = store.disciplines.filter {
            activeSem.isEmpty || $0.semester.caseInsensitiveCompare(activeSem) == .orderedSame
        }

        var items: [PlannerItem] = []
        var addedCodes: Set<String> = []

        for disc in enrolledDisciplines {
            let code = disc.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            guard !code.isEmpty,
                  addedCodes.insert(code).inserted,
                  let offering = offeringsByCode[code],
                  !offering.turmas.isEmpty else {
                continue
            }

            let preferredTurmaId = store.turmaByCourseId[disc.id]?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            let matchedTurma: UfopOfferingTurma
            if !preferredTurmaId.isEmpty,
               let exact = offering.turmas.first(where: {
                   $0.id.caseInsensitiveCompare(preferredTurmaId) == .orderedSame
                       || $0.label.caseInsensitiveCompare(preferredTurmaId) == .orderedSame
               }) {
                matchedTurma = exact
            } else {
                let storeSlots = Set(convertStoreSlotsToOfferingSlots(store.listCourseSlots(courseId: disc.id)).map(\.slotKey))
                if !storeSlots.isEmpty,
                   let bestOverlap = offering.turmas.max(by: { lhs, rhs in
                       let lScore = Set(lhs.slots.map(\.slotKey)).intersection(storeSlots).count
                       let rScore = Set(rhs.slots.map(\.slotKey)).intersection(storeSlots).count
                       return lScore < rScore
                   }) {
                    matchedTurma = bestOverlap
                } else {
                    matchedTurma = offering.turmas[0]
                }
            }

            items.append(PlannerItem(code: code, turmaId: matchedTurma.id, status: .enrolled))
        }

        return PlannerScenario(
            id: "plan-principal",
            name: "Plano \(semesterLabel) · Principal",
            maxHours: effectiveWeeklyHoursLimit(for: store),
            items: items,
            blockedSlots: []
        )
    }

    // MARK: - Ocupação e Conflitos

    public static func planOccupancy(
        scenario: PlannerScenario,
        offeringsByCode: [String: UfopOfferingCourse]
    ) -> [String: [PlannerOccupancyEntry]] {
        var map: [String: [PlannerOccupancyEntry]] = [:]
        for item in scenario.items {
            guard let course = offeringsByCode[item.code.uppercased()],
                  let turma = course.turmas.first(where: { $0.id == item.turmaId }) else {
                continue
            }
            let entry = PlannerOccupancyEntry(item: item, course: course, turma: turma)
            for slot in turma.slots {
                let key = slot.slotKey
                map[key, default: []].append(entry)
            }
        }
        return map
    }

    public static func conflicts(from occupancy: [String: [PlannerOccupancyEntry]]) -> [PlannerConflict] {
        let dayRank: [String: Int] = ["SEG": 1, "TER": 2, "QUA": 3, "QUI": 4, "SEX": 5, "SAB": 6]
        var list: [PlannerConflict] = []
        for (key, entries) in occupancy where entries.count > 1 {
            let parts = key.split(separator: "_", maxSplits: 1).map(String.init)
            let day = parts.first ?? "SEG"
            let time = parts.count > 1 ? parts[1] : ""
            list.append(PlannerConflict(key: key, day: day, time: time, entries: entries))
        }
        return list.sorted { lhs, rhs in
            let ld = dayRank[lhs.day] ?? 9
            let rd = dayRank[rhs.day] ?? 9
            if ld != rd { return ld < rd }
            return lhs.time < rhs.time
        }
    }

    public static func isCourseInConflict(
        code: String,
        occupancy: [String: [PlannerOccupancyEntry]]
    ) -> Bool {
        let upper = code.uppercased()
        return occupancy.values.contains { list in
            list.count > 1 && list.contains(where: { $0.item.code.uppercased() == upper })
        }
    }

    public static func turmaConflictsWithPlan(
        code: String,
        turma: UfopOfferingTurma,
        scenario: PlannerScenario,
        occupancy: [String: [PlannerOccupancyEntry]]
    ) -> [String] {
        let upperCode = code.uppercased()
        let blocked = Set(scenario.blockedSlots)
        var hits: [String] = []
        var seen: Set<String> = []

        for slot in turma.slots {
            let key = slot.slotKey
            if blocked.contains(key), seen.insert("Bloqueado").inserted {
                hits.append("Bloqueado")
            }
            if let existing = occupancy[key] {
                for entry in existing where entry.item.code.uppercased() != upperCode {
                    if seen.insert(entry.item.code).inserted {
                        hits.append(entry.item.code)
                    }
                }
            }
        }
        return hits
    }

    public static func totalPlannedHours(
        scenario: PlannerScenario,
        offeringsByCode: [String: UfopOfferingCourse]
    ) -> Int {
        scenario.items.reduce(0) { sum, item in
            let course = offeringsByCode[item.code.uppercased()]
            let turma = course?.turmas.first(where: { $0.id == item.turmaId })
            let hours = turma?.slots.isEmpty == false ? turma!.slots.count : (course?.hoursWeek ?? 4)
            return sum + max(1, hours)
        }
    }

    // MARK: - Gerador de Combinações Sem Conflito (Backtracking MRV com teto de nós)

    public static let defaultMaxBacktrackNodes: Int = 50_000

    public static func computeValidCombinations(
        scenario: PlannerScenario,
        offeringsByCode: [String: UfopOfferingCourse],
        maxResults: Int = 24,
        maxNodesVisited: Int = defaultMaxBacktrackNodes,
        isCancelled: () -> Bool = { false }
    ) -> [[PlannerCombinationChoice]] {
        guard !scenario.items.isEmpty, maxResults > 0, maxNodesVisited > 0, !isCancelled() else {
            return []
        }
        let blocked = Set(scenario.blockedSlots)

        struct CandidateOption {
            let code: String
            let turmaId: String
            let slotKeys: [String]
        }

        var optionsPerItem: [[CandidateOption]] = []
        optionsPerItem.reserveCapacity(scenario.items.count)
        for item in scenario.items {
            guard let course = offeringsByCode[item.code.uppercased()] else {
                return []
            }
            let rawOptions: [CandidateOption]
            if item.status == .enrolled {
                guard let lockedTurma = course.turmas.first(where: { $0.id == item.turmaId }) else {
                    return []
                }
                rawOptions = [
                    CandidateOption(
                        code: item.code,
                        turmaId: lockedTurma.id,
                        slotKeys: lockedTurma.slots.map(\.slotKey)
                    )
                ]
            } else {
                rawOptions = course.turmas.map { turma in
                    CandidateOption(
                        code: item.code,
                        turmaId: turma.id,
                        slotKeys: turma.slots.map(\.slotKey)
                    )
                }
            }
            let filtered = blocked.isEmpty
                ? rawOptions
                : rawOptions.filter { opt in opt.slotKeys.allSatisfy { !blocked.contains($0) } }
            guard !filtered.isEmpty else { return [] }
            optionsPerItem.append(filtered)
        }

        // Heurística MRV (Minimum Remaining Values): avalia primeiro disciplinas com menos opções válidas
        let searchOrder = optionsPerItem.indices.sorted { lhs, rhs in
            if optionsPerItem[lhs].count != optionsPerItem[rhs].count {
                return optionsPerItem[lhs].count < optionsPerItem[rhs].count
            }
            return lhs < rhs
        }

        var results: [[PlannerCombinationChoice]] = []
        var usedSlots: Set<String> = []
        var chosenByOriginalIndex: [PlannerCombinationChoice?] = Array(repeating: nil, count: optionsPerItem.count)
        var visitedNodes = 0

        func backtrack(_ depth: Int) {
            if results.count >= maxResults || visitedNodes >= maxNodesVisited || isCancelled() { return }
            visitedNodes += 1
            if depth == searchOrder.count {
                let ordered = chosenByOriginalIndex.compactMap { $0 }
                if ordered.count == optionsPerItem.count {
                    results.append(ordered)
                }
                return
            }

            let itemIndex = searchOrder[depth]
            for opt in optionsPerItem[itemIndex] {
                if results.count >= maxResults || visitedNodes >= maxNodesVisited || isCancelled() { return }
                var ok = true
                for key in opt.slotKeys {
                    if usedSlots.contains(key) {
                        ok = false
                        break
                    }
                }
                if !ok { continue }

                for key in opt.slotKeys {
                    usedSlots.insert(key)
                }
                chosenByOriginalIndex[itemIndex] = PlannerCombinationChoice(code: opt.code, turmaId: opt.turmaId)
                backtrack(depth + 1)
                chosenByOriginalIndex[itemIndex] = nil
                for key in opt.slotKeys {
                    usedSlots.remove(key)
                }
            }
        }

        backtrack(0)
        return results
    }

    public static func combinationSignature(_ choices: [PlannerCombinationChoice]) -> String {
        choices.map { "\($0.code):\($0.turmaId)" }.joined(separator: "|")
    }

    public static func scenarioSignature(_ scenario: PlannerScenario) -> String {
        scenario.items.map { "\($0.code):\($0.turmaId)" }.joined(separator: "|")
    }

    // MARK: - Formatação de Horários e Conversão para Estudos (`CampusStore`)

    public static func formatSlotsCompact(_ slots: [UfopOfferingSlot]) -> String {
        guard !slots.isEmpty else { return "Horário a definir" }
        let merged = mergeConsecutiveSlotsForStore(slots)
        guard !merged.isEmpty else { return "Horário a definir" }

        let parts: [String] = merged.map { block in
            let dayLabel = PlannerDay.from(dayOfWeek: block.dayOfWeek)?.shortLabel ?? "Dia \(block.dayOfWeek)"
            return "\(dayLabel) \(block.startTime)–\(block.endTime)"
        }
        return parts.joined(separator: " · ")
    }

    public static func mergeConsecutiveSlotsForStore(
        _ slots: [UfopOfferingSlot]
    ) -> [(dayOfWeek: Int, startTime: String, endTime: String)] {
        let dayMap: [String: Int] = ["SEG": 1, "TER": 2, "QUA": 3, "QUI": 4, "SEX": 5, "SAB": 6]
        let grouped = Dictionary(grouping: slots) { dayMap[$0.day.uppercased()] ?? 0 }
        var result: [(dayOfWeek: Int, startTime: String, endTime: String)] = []

        for dayOfWeek in grouped.keys.sorted() where dayOfWeek >= 1 && dayOfWeek <= 6 {
            let daySlots = (grouped[dayOfWeek] ?? []).sorted { $0.time < $1.time }
            var currentStart: String? = nil
            var currentEnd: String? = nil
            var currentEndMin: Int = -1

            for slot in daySlots {
                let startMin = parseMinutes(slot.time) ?? 0
                let endMin = parseMinutes(slot.end) ?? (startMin + 50)
                if let cStart = currentStart, let cEnd = currentEnd {
                    let gap = startMin - currentEndMin
                    if gap >= 0 && gap <= 10 {
                        currentEnd = slot.end
                        currentEndMin = max(currentEndMin, endMin)
                    } else {
                        result.append((dayOfWeek: dayOfWeek, startTime: cStart, endTime: cEnd))
                        currentStart = slot.time
                        currentEnd = slot.end
                        currentEndMin = endMin
                    }
                } else {
                    currentStart = slot.time
                    currentEnd = slot.end
                    currentEndMin = endMin
                }
            }
            if let cStart = currentStart, let cEnd = currentEnd {
                result.append((dayOfWeek: dayOfWeek, startTime: cStart, endTime: cEnd))
            }
        }
        return result
    }

    public static func previewPlannedItemsToApply(
        scenario: PlannerScenario,
        offeringsByCode: [String: UfopOfferingCourse],
        store: CampusStore
    ) -> [PlannerApplyPreviewItem] {
        let activeSem = store.selectedSemesterFilter
        let existingCodes = Set(
            store.disciplines
                .filter { activeSem.isEmpty || $0.semester.caseInsensitiveCompare(activeSem) == .orderedSame }
                .map { $0.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() }
        )

        return scenario.items
            .filter { $0.status == .planned }
            .compactMap { item in
                guard let course = offeringsByCode[item.code.uppercased()],
                      let turma = course.turmas.first(where: { $0.id == item.turmaId }) else {
                    return nil
                }
                let hoursWeek = max(1, turma.slots.isEmpty ? course.hoursWeek : turma.slots.count)
                let workload = max(30, hoursWeek * 15)
                let summary = turma.slots.isEmpty
                    ? (turma.rawSchedule.isEmpty ? "Horário a definir" : turma.rawSchedule)
                    : formatSlotsCompact(turma.slots)
                return PlannerApplyPreviewItem(
                    code: course.code,
                    name: course.name,
                    department: course.department,
                    turmaId: turma.id,
                    turmaLabel: turma.label,
                    professors: turma.professorsDisplay,
                    location: turma.compactLocation,
                    hoursWeek: hoursWeek,
                    workloadHours: workload,
                    slotsSummary: summary,
                    alreadyEnrolledInStore: existingCodes.contains(course.code.uppercased()),
                    isEad: turma.isEad
                )
            }
    }

    /// Aplica as inclusões planejadas diretamente às matérias da aba Estudos (`CampusStore`),
    /// evitando duplicar disciplinas já matriculadas no semestre ativo.
    @discardableResult
    public static func applyPlannedItemsToStore(
        scenario: PlannerScenario,
        offeringsByCode: [String: UfopOfferingCourse],
        store: CampusStore
    ) -> PlannerApplyResult {
        let targetSemester = store.selectedSemesterFilter.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? "2026.2"
            : store.selectedSemesterFilter
        let existingCodes = Set(
            store.disciplines
                .filter { $0.semester.caseInsensitiveCompare(targetSemester) == .orderedSame }
                .map { $0.code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() }
        )

        var addedCodes: [String] = []
        var skippedDuplicates = 0

        for item in scenario.items where item.status == .planned {
            let codeUpper = item.code.uppercased()
            if existingCodes.contains(codeUpper) || addedCodes.contains(codeUpper) {
                skippedDuplicates += 1
                continue
            }
            guard let course = offeringsByCode[codeUpper],
                  let turma = course.turmas.first(where: { $0.id == item.turmaId }) else {
                continue
            }

            let hoursWeek = max(1, turma.slots.isEmpty ? course.hoursWeek : turma.slots.count)
            let workloadHours = max(30, hoursWeek * 15)
            let maxAbsences = CampusStore.calculateMaxAbsences(workloadHours: workloadHours)
            let colorKey = CampusStore.departmentColorKey(for: course.department)
            let semSlug = targetSemester.replacingOccurrences(of: ".", with: "_")
            let baseId = "\(codeUpper.lowercased())_\(semSlug)"
            let courseId = store.disciplines.contains(where: { $0.id == baseId })
                ? "\(baseId)_\(UUID().uuidString.prefix(5).lowercased())"
                : baseId

            let profClean = turma.professors
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
                .joined(separator: ", ")
            let deptDisplay = course.departmentName.isEmpty ? course.department : course.department
            let courseIsEad = turma.isEad || UfopPdfParsers.isEadIndicator(course.modality)
            let location = courseIsEad ? "A distância (EAD)" : turma.compactLocation

            let card = DisciplineSummaryCard(
                id: courseId,
                code: codeUpper,
                name: course.name,
                department: deptDisplay,
                semester: targetSemester,
                workloadHours: workloadHours,
                currentAbsences: 0,
                maxAbsences: maxAbsences,
                cancelledClasses: 0,
                colorKey: colorKey,
                professor: profClean,
                location: location
            )

            store.disciplines.append(card)
            store.assessmentsByDiscipline[courseId] = []
            store.notesByDiscipline[courseId] = "Código: \(codeUpper) · Turma \(turma.label)"
            store.turmaByCourseId[courseId] = turma.id
            store.isEadByCourseId[courseId] = courseIsEad

            let mergedBlocks = mergeConsecutiveSlotsForStore(turma.slots)
            for block in mergedBlocks {
                let shortLoc = courseIsEad ? "EAD" : turma.shortCampusLabel
                _ = try? store.addScheduleSlot(
                    courseId: courseId,
                    dayOfWeek: block.dayOfWeek,
                    startTime: block.startTime,
                    endTime: block.endTime,
                    building: location,
                    room: "",
                    shortLocation: shortLoc
                )
            }

            addedCodes.append(codeUpper)
        }

        if !addedCodes.isEmpty {
            _ = store.applyRoomAllocationCatalog()
            store.rebuildAcademicActivitiesFromAssessments()
            store.persistEncryptedState()
        }

        return PlannerApplyResult(
            addedCount: addedCodes.count,
            skippedDuplicatesCount: skippedDuplicates,
            addedCodes: addedCodes
        )
    }

    // MARK: - Helpers Internos

    private static func convertStoreSlotsToOfferingSlots(_ slots: [CourseScheduleSlotItem]) -> [UfopOfferingSlot] {
        var result: [UfopOfferingSlot] = []
        var seen: Set<String> = []
        for slot in slots {
            guard let day = PlannerDay.from(dayOfWeek: slot.dayOfWeek) else { continue }
            let raw = "\(day.rawValue) \(slot.startTime)-\(slot.endTime)"
            for parsed in UfopOfferingsCatalog.parseUfopScheduleString(raw) where seen.insert(parsed.slotKey).inserted {
                result.append(parsed)
            }
        }
        return result
    }

    private static func parseMinutes(_ hhmm: String) -> Int? {
        let parts = hhmm.split(separator: ":")
        guard parts.count == 2,
              let h = Int(parts[0]),
              let m = Int(parts[1]) else {
            return nil
        }
        return h * 60 + m
    }
}

// MARK: - Persistência Local de Cenários (`semester_planner_scenarios.json`)

public enum SemesterPlannerStore {
    public static let fileName = "semester_planner_scenarios.json"

    public static func fileURL(fileManager: FileManager = .default) -> URL? {
        let baseDir = fileManager.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? fileManager.urls(for: .documentDirectory, in: .userDomainMask).first
        return baseDir?.appendingPathComponent(fileName, isDirectory: false)
    }

    public static func load(fileManager: FileManager = .default) -> PlannerPersistedState? {
        guard let url = fileURL(fileManager: fileManager),
              fileManager.fileExists(atPath: url.path),
              let data = try? Data(contentsOf: url),
              let state = try? JSONDecoder().decode(PlannerPersistedState.self, from: data),
              !state.scenarios.isEmpty else {
            return nil
        }
        return state
    }

    @discardableResult
    public static func save(
        _ state: PlannerPersistedState,
        fileManager: FileManager = .default
    ) -> Bool {
        guard let url = fileURL(fileManager: fileManager) else { return false }
        do {
            let dirURL = url.deletingLastPathComponent()
            if !fileManager.fileExists(atPath: dirURL.path) {
                try fileManager.createDirectory(at: dirURL, withIntermediateDirectories: true)
            }
            let encoder = JSONEncoder()
            encoder.outputFormatting = [.withoutEscapingSlashes]
            let data = try encoder.encode(state)
            try data.write(to: url, options: .atomic)
            return true
        } catch {
            return false
        }
    }
}
