import Foundation

// MARK: - CampusStore EAD State, Academic Imports (Certificate/Syllabus/Transcript), CRE & Room Allocations

public extension CampusStore {

    func isCourseEad(_ courseId: String) -> Bool {
        if let flag = isEadByCourseId[courseId], flag { return true }
        if let disc = disciplines.first(where: { $0.id == courseId }) {
            let loc = disc.location.lowercased()
            return loc.contains("ead") || loc.contains("distância") || loc.contains("distancia")
        }
        return false
    }

    func setCourseEad(_ courseId: String, isEad: Bool) {
        isEadByCourseId[courseId] = isEad
        if isEad, let idx = disciplines.firstIndex(where: { $0.id == courseId }) {
            disciplines[idx].location = "A distância (EAD)"
        }
        persistEncryptedState()
    }

    func updateAssessment(
        id: String,
        title: String,
        kind: String,
        dueDate: String,
        dueTime: String
    ) {
        let iso = Self.normalizeIsoDateInput(dueDate)
        let (dayNum, monthShort) = Self.dayAndMonthBadge(fromIso: iso)
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanKind = kind.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanTime = dueTime.trimmingCharacters(in: .whitespacesAndNewlines)

        for (courseId, var items) in assessmentsByDiscipline {
            if let idx = items.firstIndex(where: { $0.id == id }) {
                let updated = AssessmentItem(
                    id: items[idx].id,
                    courseId: courseId,
                    dayNumber: dayNum,
                    monthShort: monthShort,
                    title: cleanTitle.isEmpty ? items[idx].title : cleanTitle,
                    subtitle: "\(cleanKind.isEmpty ? items[idx].kind : cleanKind) · \(cleanTime.isEmpty ? items[idx].dueTime : cleanTime)",
                    kind: cleanKind.isEmpty ? items[idx].kind : cleanKind,
                    dueDate: iso,
                    dueTime: cleanTime.isEmpty ? items[idx].dueTime : cleanTime,
                    completed: items[idx].completed
                )
                items[idx] = updated
                assessmentsByDiscipline[courseId] = items
                rebuildAcademicActivitiesFromAssessments()
                persistEncryptedState()
                return
            }
        }
    }

    func completeManualOnboarding(
        fullName: String,
        registrationNumber: String,
        courseName: String,
        campusName: String,
        semester: String = "2026.2"
    ) {
        let cleanSem = semester.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "2026.2" : semester
        studentProfile = StudentProfile(
            fullName: fullName.trimmingCharacters(in: .whitespacesAndNewlines),
            registrationNumber: registrationNumber.trimmingCharacters(in: .whitespacesAndNewlines),
            courseName: courseName.trimmingCharacters(in: .whitespacesAndNewlines),
            campusName: campusName.trimmingCharacters(in: .whitespacesAndNewlines),
            activeSemester: cleanSem,
            onboardingCompleted: true
        )
        _ = setActiveCampus(campusId: campusName)
        persistEncryptedState()
    }

    func applyCertificateImport(_ parsed: ParsedCertificateResult, completeOnboarding: Bool = true) -> [DisciplineSummaryCard] {
        let targetSem = parsed.semester.isEmpty ? "2026.2" : parsed.semester
        selectedSemesterFilter = targetSem
        studentProfile = StudentProfile(
            fullName: parsed.studentName,
            registrationNumber: parsed.registrationNumber,
            courseName: parsed.courseName,
            campusName: parsed.campusName,
            activeSemester: targetSem,
            semesterStartDate: parsed.semesterStartDate,
            semesterEndDate: parsed.semesterEndDate,
            onboardingCompleted: completeOnboarding
        )
        _ = setActiveCampus(campusId: parsed.campusId)

        let existingIds = disciplines.filter { $0.semester == targetSem }.map(\.id)
        for existingId in existingIds {
            deleteCourse(courseId: existingId)
        }

        var createdCards: [DisciplineSummaryCard] = []
        for item in parsed.courses {
            let colorKey: DepartmentColorKey = {
                switch item.departmentId {
                case "comp": return .compPurple
                case "phys": return .physicsAmber
                default: return .mathBlue
                }
            }()
            let courseId = "\(item.code.lowercased())_\(targetSem.replacingOccurrences(of: ".", with: "_"))"
            let maxAbs = Self.calculateMaxAbsences(workloadHours: item.workloadHours)
            let defaultLocation: String = {
                if item.isEad { return "A distância (EAD)" }
                if let firstSlot = item.slots.first {
                    return firstSlot.room.isEmpty ? firstSlot.building : "\(firstSlot.building) · \(firstSlot.room)"
                }
                return item.building
            }()

            let deptLabel: String = {
                switch item.departmentId {
                case "comp": return "Computação"
                case "phys": return "Física"
                default: return "Matemática"
                }
            }()

            let card = DisciplineSummaryCard(
                id: courseId,
                code: item.code,
                name: item.name,
                department: deptLabel,
                semester: targetSem,
                workloadHours: item.workloadHours,
                currentAbsences: 0,
                maxAbsences: maxAbs,
                cancelledClasses: 0,
                colorKey: colorKey,
                professor: item.professor, // Vazio até o aluno informar ou subir Plano de Ensino
                location: defaultLocation
            )

            disciplines.append(card)
            createdCards.append(card)
            assessmentsByDiscipline[courseId] = []
            notesByDiscipline[courseId] = "Código: \(item.code)" + (item.turma.isEmpty ? "" : " · Turma \(item.turma)")
            isEadByCourseId[courseId] = item.isEad
            if !item.turma.isEmpty {
                turmaByCourseId[courseId] = item.turma
            }

            for slot in item.slots {
                let shortLoc: String
                if slot.isEad {
                    shortLoc = "EAD"
                } else if slot.room.isEmpty {
                    shortLoc = slot.building
                } else {
                    shortLoc = "\(slot.building) · \(slot.room.replacingOccurrences(of: "Sala ", with: ""))"
                }
                _ = try? addScheduleSlot(
                    courseId: courseId,
                    dayOfWeek: slot.dayOfWeek,
                    startTime: slot.startTime,
                    endTime: slot.endTime,
                    building: slot.building,
                    room: slot.room,
                    shortLocation: shortLoc
                )
            }
        }

        _ = applyRoomAllocationCatalog()
        rebuildAcademicActivitiesFromAssessments()
        persistEncryptedState()
        return createdCards
    }

    @discardableResult
    func importSyllabusAutoDetectCourse(text: String, semester: String? = nil) -> (report: SyllabusImportReport, importedCount: Int) {
        let targetSem = (semester?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty == false)
            ? semester!.trimmingCharacters(in: .whitespacesAndNewlines)
            : selectedSemesterFilter
        let candidates = disciplines.filter {
            targetSem.isEmpty || $0.semester.caseInsensitiveCompare(targetSem) == .orderedSame
        }
        let report = UfopPdfParsers.parseSyllabusAutoDetect(
            text: text,
            courses: candidates,
            semester: targetSem
        )
        guard report.matchedCourse, let courseId = report.matchedCourseId else {
            return (report, 0)
        }
        let added = applySyllabusImport(report, forCourseId: courseId)
        return (report, added)
    }

    @discardableResult
    func applySyllabusImport(_ report: SyllabusImportReport, forCourseId courseId: String) -> Int {
        guard report.matchedCourse else { return 0 }
        if !report.extractedProfessor.isEmpty,
           let idx = disciplines.firstIndex(where: { $0.id == courseId }) {
            let old = disciplines[idx]
            disciplines[idx] = DisciplineSummaryCard(
                id: old.id,
                code: old.code,
                name: old.name,
                department: old.department,
                semester: old.semester,
                workloadHours: old.workloadHours,
                currentAbsences: old.currentAbsences,
                maxAbsences: old.maxAbsences,
                cancelledClasses: old.cancelledClasses,
                colorKey: old.colorKey,
                professor: report.extractedProfessor,
                location: old.location
            )
        }
        var added = 0
        let existing = assessmentsByDiscipline[courseId] ?? []
        for parsedItem in report.parsedAssessments {
            let dup = existing.contains {
                $0.dueDate == parsedItem.dueDate &&
                $0.title.localizedCaseInsensitiveCompare(parsedItem.title) == .orderedSame
            }
            if !dup {
                _ = createAssessment(
                    courseId: courseId,
                    title: parsedItem.title,
                    kind: parsedItem.kind,
                    dueDate: parsedItem.dueDate,
                    dueTime: parsedItem.dueTime
                )
                added += 1
            }
        }
        persistEncryptedState()
        return added
    }

    @discardableResult
    func applyTranscriptImport(_ parsed: ParsedTranscriptResult) -> AcademicCreReport {
        if let name = parsed.fullName, !name.isEmpty, studentProfile.fullName.isEmpty {
            studentProfile.fullName = name
        }
        if let reg = parsed.registrationNumber, !reg.isEmpty, studentProfile.registrationNumber.isEmpty {
            studentProfile.registrationNumber = reg
        }
        if let course = parsed.courseName, !course.isEmpty, studentProfile.courseName.isEmpty {
            studentProfile.courseName = course
        }
        transcriptEntries = parsed.entries
        persistEncryptedState()
        return getAcademicCreReport(extraCourses: [])
    }

    func getAcademicCreReport(extraCourses: [(workloadHours: Int, grade: Double)] = []) -> AcademicCreReport {
        let matchedCourse = UfopCurriculumCatalog.findCourse(matching: studentProfile.courseName)
        let reqHours = matchedCourse?.chTotal ?? 3610
        return UfopPdfParsers.computeCreReport(
            entries: transcriptEntries,
            totalRequiredHours: reqHours > 0 ? reqHours : 3610,
            extraCourses: extraCourses
        )
    }

    // MARK: UFOP Room Allocations Enrichment (ICEB & Bloco de Salas 2026.2)

    @discardableResult
    func applyRoomAllocationCatalog() -> Int {
        let index = UfopRoomAllocationCatalog.shared
        guard !index.entries.isEmpty else { return 0 }
        var updatedCount = 0

        for idx in courseScheduleSlots.indices {
            let slot = courseScheduleSlots[idx]
            guard let discIdx = disciplines.firstIndex(where: { $0.id == slot.courseId }) else { continue }
            let disc = disciplines[discIdx]
            if isCourseEad(disc.id) || slot.building.lowercased().contains("ead") || slot.building.lowercased().contains("distância") {
                continue
            }
            let turma = turmaByCourseId[disc.id]
            if let hit = index.lookup(courseCode: disc.code, turma: turma, dayOfWeek: slot.dayOfWeek, startTime: slot.startTime) {
                let shortLoc = "\(hit.building) · \(hit.room.replacingOccurrences(of: "Sala ", with: ""))"
                let fullLoc = hit.room.isEmpty ? hit.building : "\(hit.building) · \(hit.room)"
                courseScheduleSlots[idx] = CourseScheduleSlotItem(
                    slotId: slot.slotId,
                    courseId: slot.courseId,
                    dayOfWeek: slot.dayOfWeek,
                    dayLabel: slot.dayLabel,
                    startTime: slot.startTime,
                    endTime: slot.endTime,
                    building: hit.building,
                    room: hit.room,
                    shortLocation: shortLoc
                )
                if let ttIdx = timetableSlots.firstIndex(where: { $0.id == slot.slotId }) {
                    timetableSlots[ttIdx] = TimetableSlotCell(
                        id: timetableSlots[ttIdx].id,
                        weekdayShort: timetableSlots[ttIdx].weekdayShort,
                        timeRange: timetableSlots[ttIdx].timeRange,
                        disciplineId: disc.id,
                        disciplineShortName: disc.name,
                        roomLabel: shortLoc,
                        colorKey: disc.colorKey
                    )
                }
                disciplines[discIdx].location = fullLoc
                updatedCount += 1
            }
        }

        var friendUpdatedCount = 0
        for idx in friendSchedules.indices {
            let friend = friendSchedules[idx]
            guard friend.semester == index.semester else { continue }
            let (enrichedFriend, enrichedSlots) = Self.enrichFriendSchedule(friend, with: index)
            if enrichedSlots > 0 {
                friendSchedules[idx] = enrichedFriend
                friendUpdatedCount += enrichedSlots
                updatedCount += enrichedSlots
            }
        }
        if friendUpdatedCount > 0 {
            persistEncryptedState()
        }
        return updatedCount
    }

    static func isGenericFriendShortLocation(_ shortLocation: String) -> Bool {
        let trimmed = shortLocation.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty { return true }
        let lower = trimmed.lowercased()
        if lower == "ead" || lower.contains("distância") || lower.contains("distancia") {
            return false
        }
        if trimmed.count <= 1 { return true }
        let genericValues: Set<String> = [
            "t", "p", "f",
            "teórica", "teorica",
            "prática", "pratica",
            "aula teórica", "aula teorica",
            "aula prática", "aula pratica",
            "ufop", "campus ufop",
            "sala a definir", "a definir", "sem sala"
        ]
        return genericValues.contains(lower)
    }

    static func friendSlotKindHint(for shortLocation: String) -> String? {
        switch shortLocation.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() {
        case "p", "prática", "pratica", "aula prática", "aula pratica":
            return "P"
        case "t", "teórica", "teorica", "aula teórica", "aula teorica":
            return "T"
        default:
            return nil
        }
    }

    static func enrichFriendSlots(
        courses: [FriendCourseEntry],
        slots: [FriendSlotEntry],
        semester: String,
        with index: UfopRoomAllocationIndex
    ) -> ([FriendSlotEntry], Int) {
        guard semester == index.semester, !slots.isEmpty, !index.entries.isEmpty else {
            return (slots, 0)
        }
        let courseById = Dictionary(uniqueKeysWithValues: courses.map { ($0.courseId, $0) })
        var enrichedCount = 0
        let updatedSlots: [FriendSlotEntry] = slots.map { slot in
            guard isGenericFriendShortLocation(slot.shortLocation) else {
                return slot
            }
            let courseCode = courseById[slot.courseId]?.code
                .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            guard !courseCode.isEmpty else { return slot }
            guard let hit = index.lookup(
                courseCode: courseCode,
                turma: nil,
                dayOfWeek: slot.dayOfWeek,
                startTime: slot.startTime,
                kind: friendSlotKindHint(for: slot.shortLocation)
            ) else {
                return slot
            }
            let shortLoc = "\(hit.building) · \(hit.room.replacingOccurrences(of: "Sala ", with: ""))"
            guard !shortLoc.isEmpty, shortLoc != slot.shortLocation else {
                return slot
            }
            enrichedCount += 1
            return FriendSlotEntry(
                slotId: slot.slotId,
                courseId: slot.courseId,
                dayOfWeek: slot.dayOfWeek,
                startTime: slot.startTime,
                endTime: slot.endTime,
                shortLocation: shortLoc
            )
        }
        return (enrichedCount > 0 ? updatedSlots : slots, enrichedCount)
    }

    static func enrichFriendSchedule(
        _ friend: FriendSchedule,
        with index: UfopRoomAllocationIndex
    ) -> (FriendSchedule, Int) {
        let (updatedSlots, enrichedCount) = enrichFriendSlots(
            courses: friend.courses,
            slots: friend.slots,
            semester: friend.semester,
            with: index
        )
        guard enrichedCount > 0 else { return (friend, 0) }
        let updated = FriendSchedule(
            id: friend.id,
            friendName: friend.friendName,
            courseName: friend.courseName,
            semester: friend.semester,
            avatarBase64: friend.avatarBase64,
            courses: friend.courses,
            slots: updatedSlots
        )
        return (updated, enrichedCount)
    }

    // MARK: Date Input Helpers

    private static func normalizeIsoDateInput(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if parseIsoDate(trimmed) != nil { return trimmed }
        let slashParts = trimmed.split(separator: "/").map(String.init)
        if slashParts.count >= 2, let d = Int(slashParts[0]), let m = Int(slashParts[1]) {
            let y = slashParts.count >= 3 ? (Int(slashParts[2]) ?? 2026) : 2026
            let fullY = y < 100 ? 2000 + y : y
            return String(format: "%04d-%02d-%02d", fullY, m, d)
        }
        return "2026-11-25"
    }

    private static func dayAndMonthBadge(fromIso iso: String) -> (String, String) {
        let months = ["01": "JAN", "02": "FEV", "03": "MAR", "04": "ABR", "05": "MAI", "06": "JUN",
                      "07": "JUL", "08": "AGO", "09": "SET", "10": "OUT", "11": "NOV", "12": "DEZ"]
        let parts = iso.split(separator: "-").map(String.init)
        guard parts.count == 3 else { return ("25", "NOV") }
        return (parts[2], months[parts[1]] ?? "NOV")
    }
}
