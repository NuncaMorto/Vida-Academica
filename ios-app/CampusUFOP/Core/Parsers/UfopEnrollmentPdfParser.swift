import Foundation

#if canImport(CampusCoreFFI)
import CampusCoreFFI
#endif

// MARK: - Parser de Atestado de Matrícula UFOP (Delegação UniFFI -> CampusCoreFFI)

public extension UfopPdfParsers {

    static func parseEnrollmentCertificate(
        text: String,
        roomIndex: UfopRoomAllocationIndex = UfopRoomAllocationCatalog.shared
    ) throws -> ParsedCertificateResult {
        #if canImport(CampusCoreFFI)
        let ffiCert: CampusCoreFFI.ParsedEnrollmentCertificate
        do {
            ffiCert = try CampusCoreFFI.parseEnrollmentCertificateText(rawText: text)
        } catch {
            throw UfopPdfParserError.certificateNoCourses
        }

        let catalogCourses = UfopCurriculumCatalog.allCourses
        let courses: [ParsedCertificateCourse] = ffiCert.courses.map { row in
            let rowTokens = ffiCert.gridTokens.filter { $0.courseCode == row.code }
            let slots: [ParsedCertificateSlot] = rowTokens.map { token in
                let slotIsEad = row.isEad || token.hasEadMarker
                let effectiveTurma = row.turma.isEmpty ? token.turma : row.turma
                let day = Int(token.dayOfWeek)
                let buildingName: String
                let roomName: String
                if slotIsEad {
                    buildingName = "A distância (EAD)"
                    roomName = ""
                } else if let alloc = roomIndex.lookup(
                    courseCode: row.code,
                    turma: effectiveTurma,
                    dayOfWeek: day,
                    startTime: token.startTime,
                    kind: token.kind
                ) {
                    buildingName = alloc.building
                    roomName = alloc.room
                } else {
                    buildingName = row.building
                    roomName = ""
                }
                return ParsedCertificateSlot(
                    courseCode: row.code,
                    turma: effectiveTurma,
                    kind: token.kind,
                    dayOfWeek: day,
                    startTime: token.startTime,
                    endTime: token.endTime,
                    building: buildingName,
                    room: roomName,
                    isEad: slotIsEad
                )
            }

            let catalogSubject = catalogCourses.lazy.flatMap(\.subjects).first(where: { $0.code.uppercased() == row.code })
            let workload = catalogSubject?.chs ?? 60

            return ParsedCertificateCourse(
                code: row.code,
                turma: row.turma,
                name: row.name,
                building: row.building,
                isEad: row.isEad,
                departmentId: row.departmentId,
                workloadHours: workload > 0 ? workload : 60,
                professor: "",
                slots: slots
            )
        }

        guard !courses.isEmpty else {
            throw UfopPdfParserError.certificateNoCourses
        }

        return ParsedCertificateResult(
            studentName: ffiCert.studentName ?? "",
            registrationNumber: ffiCert.registrationNumber ?? "",
            courseName: ffiCert.courseName ?? "",
            campusId: ffiCert.campusId ?? "op_cruzeiro",
            campusName: ffiCert.campusName ?? "Ouro Preto",
            semester: ffiCert.semester,
            semesterStartDate: ffiCert.semesterStartDate ?? "2026-08-24",
            semesterEndDate: ffiCert.semesterEndDate ?? "2026-12-23",
            courses: courses
        )
        #else
        return try fallbackParseEnrollmentCertificate(text: text, roomIndex: roomIndex)
        #endif
    }

    #if !canImport(CampusCoreFFI)
    private static func fallbackParseEnrollmentCertificate(
        text: String,
        roomIndex: UfopRoomAllocationIndex
    ) throws -> ParsedCertificateResult {
        let lines = text.components(separatedBy: .newlines)
            .map { $0.replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression).trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        let collapsed = lines.joined(separator: " ")

        let semester = extractCapture(#"ATESTADO\s+DE\s+MATR[IÍ]CULA\s+(\d{4})[/.](\d)"#, in: collapsed, groups: [1, 2])
            .map { "\($0[0]).\($0[1])" } ?? "2026.2"
        let fullName = firstCapture(#"Atestamos\s+que\s+(.+?)\s+matr[ií]cula\b"#, in: collapsed)
            .map { ufopTitleCase($0) } ?? ""
        let registrationNumber = firstCapture(#"matr[ií]cula\s+n[º°o.]+\s*([\d.\-/]+)"#, in: collapsed)
            ?? firstCapture(#"\b(\d{2}\.\d\.\d{3,5})\b"#, in: collapsed)
            ?? ""
        let courseName = firstCapture(#"no\s+curso\s+de\s+(.+?),\s*cuja\b"#, in: collapsed)
            .map { ufopTitleCase($0) } ?? ""
        let rawCampus = firstCapture(#"no\s+campus\s+([A-Za-zÀ-ú\s]+?)(?:\.|,|\s+Hor[aá]rio|$)"#, in: collapsed) ?? "Ouro Preto"
        let (campusId, campusCity) = resolveCampus(from: rawCampus)
        let startDate = parseLongDate(after: #"In[ií]cio\s+das\s+Aulas:\s*"#, in: text) ?? "2026-08-24"
        let endDate = parseLongDate(after: #"T[eé]rmino\s+das\s+Aulas:\s*"#, in: text) ?? "2026-12-23"

        let rowPattern = #"^([A-Z]{3}\d{3}[A-Z]?)\s+(\d{1,3})\s+(.+?)\s+([A-ZÀ-Ú0-9.\s]{2,28}?)\s+(PORTUGU[EÊ]S|INGL[EÊ]S|ESPANHOL)\b"#
        var courses: [ParsedCertificateCourse] = []
        var seenCodes: Set<String> = []
        let catalogCourses = UfopCurriculumCatalog.allCourses

        for line in lines {
            guard let caps = extractRegexGroups(rowPattern, in: line), caps.count >= 5 else { continue }
            let code = caps[1].uppercased()
            guard seenCodes.insert(code).inserted else { continue }
            let turma = caps[2].trimmingCharacters(in: .whitespacesAndNewlines)
            let rawTitle = caps[3].trimmingCharacters(in: .whitespacesAndNewlines)
            let rawBuilding = caps[4].trimmingCharacters(in: .whitespacesAndNewlines)
            let ead = isEadIndicator(rawBuilding) || isEadIndicator(rawTitle) || isEadIndicator(line)
            let resolvedBuilding = ead ? "A distância (EAD)" : normalizeBuildingName(rawBuilding)
            let catalogSubject = catalogCourses.lazy.flatMap(\.subjects).first(where: { $0.code.uppercased() == code })
            let workload = catalogSubject?.chs ?? 60
            _ = roomIndex
            courses.append(
                ParsedCertificateCourse(
                    code: code,
                    turma: turma,
                    name: ufopTitleCase(rawTitle),
                    building: resolvedBuilding,
                    isEad: ead,
                    departmentId: departmentIdFromCode(code),
                    workloadHours: workload > 0 ? workload : 60,
                    professor: "",
                    slots: []
                )
            )
        }

        guard !courses.isEmpty else {
            throw UfopPdfParserError.certificateNoCourses
        }

        return ParsedCertificateResult(
            studentName: fullName,
            registrationNumber: registrationNumber,
            courseName: courseName,
            campusId: campusId,
            campusName: campusCity,
            semester: semester,
            semesterStartDate: startDate,
            semesterEndDate: endDate,
            courses: courses
        )
    }
    #endif
}
