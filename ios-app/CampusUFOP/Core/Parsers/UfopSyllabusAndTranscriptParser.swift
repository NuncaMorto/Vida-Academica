import Foundation

#if canImport(CampusCoreFFI)
import CampusCoreFFI
#endif

// MARK: - Parsers de Plano de Ensino, Histórico Escolar, CRE e Calendário UFOP (Delegação UniFFI)

#if canImport(CampusCoreFFI)
private extension CampusCoreFFI.ParsedSyllabusReport {
    func toSwiftModel() -> SyllabusImportReport {
        SyllabusImportReport(
            matchedCourse: matchedCourse,
            matchedCourseId: matchedCourseId,
            matchedCourseCode: detectedCode,
            matchedCourseTitle: detectedTitle,
            extractedProfessor: extractedProfessor,
            hasGradeDistribution: hasGradeDistribution,
            hasAssessmentDates: hasAssessmentDates,
            parsedAssessments: assessments.map { item in
                LocalParsedSyllabusAssessment(
                    title: item.title,
                    kind: item.kind,
                    dueDate: item.dueDate,
                    dueTime: item.dueTime
                )
            },
            warningMessage: warningMessage,
            errorMessage: errorMessage
        )
    }
}

private extension CampusCoreFFI.ParsedTranscriptEntry {
    func toSwiftModel() -> TranscriptCourseEntry {
        TranscriptCourseEntry(
            id: id,
            semester: semester,
            code: code,
            name: name,
            workloadHours: Int(workloadHours),
            grade: grade,
            absences: Int(absences),
            totalClasses: Int(totalClasses),
            status: status,
            professor: professor
        )
    }
}

private extension TranscriptCourseEntry {
    func toFfi() -> CampusCoreFFI.ParsedTranscriptEntry {
        CampusCoreFFI.ParsedTranscriptEntry(
            id: id,
            semester: semester,
            code: code,
            name: name,
            workloadHours: UInt32(max(0, workloadHours)),
            grade: grade,
            absences: UInt32(max(0, absences)),
            totalClasses: UInt32(max(0, totalClasses)),
            status: status,
            professor: professor
        )
    }
}
#endif

public extension UfopPdfParsers {

    static func parseSyllabus(
        text: String,
        targetCourseCode: String,
        targetCourseName: String,
        semester: String = "2026.2"
    ) -> SyllabusImportReport {
        #if canImport(CampusCoreFFI)
        return CampusCoreFFI.parseSyllabusText(
            rawText: text,
            targetCourseCode: targetCourseCode,
            targetCourseName: targetCourseName,
            targetCourseNotes: "",
            semester: semester
        ).toSwiftModel()
        #else
        return fallbackParseSyllabus(
            text: text,
            targetCourseCode: targetCourseCode,
            targetCourseName: targetCourseName,
            semester: semester
        )
        #endif
    }

    static func parseSyllabusAutoDetect(
        text: String,
        courses: [DisciplineSummaryCard],
        semester: String = "2026.2"
    ) -> SyllabusImportReport {
        #if canImport(CampusCoreFFI)
        let candidates = courses.map { course in
            CampusCoreFFI.SyllabusCourseCandidate(
                courseId: course.id,
                code: course.code,
                name: course.name,
                notes: "",
                semester: course.semester
            )
        }
        return CampusCoreFFI.parseSyllabusAutoDetectText(
            rawText: text,
            candidates: candidates,
            semester: semester
        ).toSwiftModel()
        #else
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            return SyllabusImportReport(
                matchedCourse: false,
                matchedCourseCode: nil,
                matchedCourseTitle: nil,
                extractedProfessor: "",
                hasGradeDistribution: false,
                hasAssessmentDates: false,
                parsedAssessments: [],
                warningMessage: nil,
                errorMessage: "O PDF do plano de ensino está vazio ou ilegível."
            )
        }
        let targetSem = semester.trimmingCharacters(in: .whitespacesAndNewlines)
        let activeCandidates = courses.filter {
            targetSem.isEmpty || $0.semester.caseInsensitiveCompare(targetSem) == .orderedSame
        }
        guard !activeCandidates.isEmpty else {
            return SyllabusImportReport(
                matchedCourse: false,
                matchedCourseCode: nil,
                matchedCourseTitle: nil,
                extractedProfessor: "",
                hasGradeDistribution: false,
                hasAssessmentDates: false,
                parsedAssessments: [],
                warningMessage: nil,
                errorMessage: "Nenhuma disciplina matriculada neste semestre para vincular o plano."
            )
        }
        let matched = activeCandidates.compactMap { course -> (DisciplineSummaryCard, SyllabusImportReport)? in
            let rep = fallbackParseSyllabus(text: trimmed, targetCourseCode: course.code, targetCourseName: course.name, semester: targetSem)
            return rep.matchedCourse ? (course, rep) : nil
        }
        guard let winner = matched.first, matched.count == 1 else {
            return SyllabusImportReport(
                matchedCourse: false,
                matchedCourseCode: nil,
                matchedCourseTitle: nil,
                extractedProfessor: "",
                hasGradeDistribution: false,
                hasAssessmentDates: false,
                parsedAssessments: [],
                warningMessage: nil,
                errorMessage: matched.isEmpty
                    ? "Não foi possível vincular este Plano de Ensino a nenhuma disciplina matriculada."
                    : "Mais de uma disciplina matriculada corresponde a este plano."
            )
        }
        return SyllabusImportReport(
            matchedCourse: true,
            matchedCourseId: winner.0.id,
            matchedCourseCode: winner.1.matchedCourseCode,
            matchedCourseTitle: winner.0.name,
            extractedProfessor: winner.1.extractedProfessor,
            hasGradeDistribution: winner.1.hasGradeDistribution,
            hasAssessmentDates: winner.1.hasAssessmentDates,
            parsedAssessments: winner.1.parsedAssessments,
            warningMessage: winner.1.warningMessage,
            errorMessage: nil
        )
        #endif
    }

    static func parseTranscript(text: String) throws -> ParsedTranscriptResult {
        #if canImport(CampusCoreFFI)
        let doc: CampusCoreFFI.ParsedTranscriptDocument
        do {
            doc = try CampusCoreFFI.parseAcademicTranscriptText(rawText: text)
        } catch {
            throw UfopPdfParserError.transcriptNoCourses
        }
        return ParsedTranscriptResult(
            fullName: doc.fullName,
            registrationNumber: doc.registrationNumber,
            courseName: doc.courseName,
            totalRequiredHours: doc.totalRequiredHours.map(Int.init),
            completedHours: doc.completedHours.map(Int.init),
            entries: doc.entries.map { $0.toSwiftModel() }
        )
        #else
        return try fallbackParseTranscript(text: text)
        #endif
    }

    static func computeCreReport(
        entries: [TranscriptCourseEntry],
        totalRequiredHours: Int = 3610,
        extraCourses: [(workloadHours: Int, grade: Double)] = []
    ) -> AcademicCreReport {
        #if canImport(CampusCoreFFI)
        let ffiEntries = entries.map { $0.toFfi() }
        let ffiExtras = extraCourses.map { extra in
            CampusCoreFFI.TranscriptSimulationCourse(
                workloadHours: UInt32(max(0, extra.workloadHours)),
                grade: extra.grade
            )
        }
        let report = CampusCoreFFI.computeTranscriptCreReport(
            entries: ffiEntries,
            totalRequiredHours: UInt32(max(0, totalRequiredHours)),
            extraCourses: ffiExtras
        )
        return AcademicCreReport(
            overallCre: report.overallCre,
            totalRequiredHours: Int(report.totalRequiredHours),
            completedHours: Int(report.completedHours),
            totalApproved: Int(report.totalApproved),
            totalFailedByGrade: Int(report.totalFailedByGrade),
            totalFailedByAbsence: Int(report.totalFailedByAbsence),
            semesters: report.semesters.map { sem in
                SemesterCreSummary(
                    semester: sem.semester,
                    cre: sem.cre,
                    totalWorkloadHours: Int(sem.totalWorkloadHours),
                    approvedCount: Int(sem.approvedCount),
                    failedCount: Int(sem.failedCount),
                    inProgressCount: Int(sem.inProgressCount),
                    courses: sem.courses.map { $0.toSwiftModel() }
                )
            }
        )
        #else
        return fallbackComputeCreReport(
            entries: entries,
            totalRequiredHours: totalRequiredHours,
            extraCourses: extraCourses
        )
        #endif
    }

    static func parseAcademicCalendar(
        text: String,
        semester: String = "2026.2",
        defaultYear: Int = 2026
    ) -> [AcademicCalendarEvent] {
        #if canImport(CampusCoreFFI)
        return CampusCoreFFI.parseAcademicCalendarText(
            rawText: text,
            semester: semester,
            defaultYear: UInt32(max(0, defaultYear))
        ).map { item in
            AcademicCalendarEvent(
                id: item.id,
                semester: item.semester,
                eventDate: item.eventDate,
                dayNumber: item.dayNumber,
                monthShort: item.monthShort,
                title: item.title,
                category: item.category
            )
        }
        #else
        return []
        #endif
    }

    // MARK: - Enxuto Fallback Swift (quando CampusCoreFFI não está linkado)

    #if !canImport(CampusCoreFFI)
    private static func fallbackParseSyllabus(
        text: String,
        targetCourseCode: String,
        targetCourseName: String,
        semester: String
    ) -> SyllabusImportReport {
        let lines = text.components(separatedBy: .newlines)
            .map { $0.replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression).trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        guard !lines.isEmpty else {
            return SyllabusImportReport(
                matchedCourse: false,
                matchedCourseCode: nil,
                matchedCourseTitle: nil,
                extractedProfessor: "",
                hasGradeDistribution: false,
                hasAssessmentDates: false,
                parsedAssessments: [],
                warningMessage: nil,
                errorMessage: "O PDF do plano de ensino está vazio ou ilegível."
            )
        }
        let targetCode = targetCourseCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let fullText = lines.joined(separator: "\n")
        let matched = !targetCode.isEmpty && fullText.uppercased().contains(targetCode)
        guard matched else {
            return SyllabusImportReport(
                matchedCourse: false,
                matchedCourseCode: nil,
                matchedCourseTitle: lines.first,
                extractedProfessor: "",
                hasGradeDistribution: false,
                hasAssessmentDates: false,
                parsedAssessments: [],
                warningMessage: nil,
                errorMessage: "Este plano de ensino não corresponde a \(targetCourseName)."
            )
        }
        let prof = firstCapture(#"(?:professor|docente|ministrante)\s*[:\-–]\s*(.+)$"#, in: fullText) ?? ""
        let yearPrefix = semester.split(separator: ".").first.map(String.init) ?? "2026"
        var assessments: [LocalParsedSyllabusAssessment] = []
        for line in lines {
            let norm = normalizeSearch(line)
            let kind: String? = norm.contains("prova") ? "Prova" : (norm.contains("trabalho") ? "Trabalho" : nil)
            if let kind, let caps = extractRegexGroups(#"\b(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?\b"#, in: line),
               caps.count >= 3, let day = Int(caps[1]), let month = Int(caps[2]) {
                let yr = (caps.count >= 4 && !caps[3].isEmpty) ? caps[3] : yearPrefix
                assessments.append(
                    LocalParsedSyllabusAssessment(
                        title: String(line.prefix(64)),
                        kind: kind,
                        dueDate: String(format: "%@-%02d-%02d", yr, month, day),
                        dueTime: "18:00"
                    )
                )
            }
        }
        return SyllabusImportReport(
            matchedCourse: true,
            matchedCourseCode: targetCode,
            matchedCourseTitle: targetCourseName,
            extractedProfessor: ufopTitleCase(prof),
            hasGradeDistribution: true,
            hasAssessmentDates: !assessments.isEmpty,
            parsedAssessments: assessments,
            warningMessage: nil,
            errorMessage: nil
        )
    }

    private static func fallbackParseTranscript(text: String) throws -> ParsedTranscriptResult {
        let lines = text.components(separatedBy: .newlines)
            .map { $0.replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression).trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        let rowPattern = #"^(\d{4})[/.-]([1234])\s+([A-Z]{2,4}\d{3,4}[A-Z]?)\s*-\s*(.+?)\s+(\d+)/\d+(?:\s+(?:(\d+(?:[.,]\d+)?)(?!/)|--|-))?(?:\s+(\d+)/(\d+))?\s+(AP|RN|RF|NF|CS|TR|DP|AE|DE|DJ|EA|PF|X)\b"#
        var entries: [TranscriptCourseEntry] = []
        for (idx, line) in lines.enumerated() {
            guard let caps = extractRegexGroups(rowPattern, in: line), caps.count >= 10 else { continue }
            let sem = "\(caps[1]).\(caps[2])"
            let code = caps[3].uppercased()
            let workload = max(1, Int(caps[5]) ?? 60)
            let grade = Double(caps[6].replacingOccurrences(of: ",", with: "."))
            entries.append(
                TranscriptCourseEntry(
                    id: "tx_\(idx)_\(code.lowercased())",
                    semester: sem,
                    code: code,
                    name: ufopTitleCase(caps[4]),
                    workloadHours: workload,
                    grade: grade,
                    absences: max(0, Int(caps[7]) ?? 0),
                    totalClasses: Int(caps[8]) ?? ((workload * 12) / 10),
                    status: caps[9].uppercased()
                )
            )
        }
        guard !entries.isEmpty else { throw UfopPdfParserError.transcriptNoCourses }
        return ParsedTranscriptResult(
            fullName: nil,
            registrationNumber: nil,
            courseName: nil,
            totalRequiredHours: nil,
            completedHours: nil,
            entries: entries
        )
    }

    private static func fallbackComputeCreReport(
        entries: [TranscriptCourseEntry],
        totalRequiredHours: Int,
        extraCourses: [(workloadHours: Int, grade: Double)]
    ) -> AcademicCreReport {
        var weightedSum = 0.0
        var weightedHours = 0
        var completed = 0
        var approved = 0
        var failedGrade = 0
        var failedAbs = 0
        for e in entries {
            if ["AP", "AE", "DP"].contains(e.status) { completed += e.workloadHours; approved += 1 }
            else if ["RN", "NF"].contains(e.status) { failedGrade += 1 }
            else if e.status == "RF" { failedAbs += 1 }
            if let g = e.grade, !["CS", "TR", "AE"].contains(e.status) {
                weightedSum += g * Double(e.workloadHours)
                weightedHours += e.workloadHours
            }
        }
        for extra in extraCourses where extra.workloadHours > 0 {
            weightedSum += min(10.0, max(0.0, extra.grade)) * Double(extra.workloadHours)
            weightedHours += extra.workloadHours
        }
        let cre = weightedHours > 0 ? weightedSum / Double(weightedHours) : 0.0
        return AcademicCreReport(
            overallCre: cre,
            totalRequiredHours: totalRequiredHours > 0 ? totalRequiredHours : 3610,
            completedHours: completed,
            totalApproved: approved,
            totalFailedByGrade: failedGrade,
            totalFailedByAbsence: failedAbs,
            semesters: []
        )
    }
    #endif
}
