import Foundation

#if canImport(CampusCoreFFI)
import CampusCoreFFI
#endif

// MARK: - .ufopgrade (ufopgrade-v1) & Compact QR Codec (UFOPG1:)

public struct IncomingGradePreview: Identifiable, Equatable, Sendable {
    public let id: UUID
    public let friendName: String
    public let courseName: String
    public let semester: String
    public let campusId: String
    public let courseCount: Int
    public let slotCount: Int
    public let avatarBase64: String?
    public let rawJsonPayload: String
    public let sourceLabel: String

    public init(
        id: UUID = UUID(),
        friendName: String,
        courseName: String,
        semester: String,
        campusId: String,
        courseCount: Int,
        slotCount: Int,
        avatarBase64: String? = nil,
        rawJsonPayload: String,
        sourceLabel: String
    ) {
        self.id = id
        self.friendName = friendName
        self.courseName = courseName
        self.semester = semester
        self.campusId = campusId
        self.courseCount = courseCount
        self.slotCount = slotCount
        self.avatarBase64 = avatarBase64
        self.rawJsonPayload = rawJsonPayload
        self.sourceLabel = sourceLabel
    }
}

public enum UfopGradeCodecError: LocalizedError, Equatable, Sendable {
    case emptyPayload
    case payloadTooLarge
    case invalidEncoding
    case invalidFormat
    case missingCoursesAndSlots
    case compressionFailed
    case decompressionFailed

    public var errorDescription: String? {
        switch self {
        case .emptyPayload:
            return "O conteúdo da grade está vazio."
        case .payloadTooLarge:
            return "O arquivo ou código excede o limite máximo de 5 MB."
        case .invalidEncoding:
            return "Não foi possível decodificar o texto UTF-8 do arquivo."
        case .invalidFormat:
            return "Formato inválido. Selecione um arquivo .ufopgrade, JSON ou QR Code UFOPG1."
        case .missingCoursesAndSlots:
            return "Nenhuma disciplina ou horário válido encontrado nesta grade."
        case .compressionFailed:
            return "Não foi possível compactar os dados da grade para QR Code."
        case .decompressionFailed:
            return "Não foi possível ler o QR Code compacto (UFOPG1)."
        }
    }
}

public struct ParsedScheduleCourse: Equatable, Sendable {
    public let courseId: String
    public let code: String
    public let name: String
    public let departmentId: String
    public let departmentName: String
    public let colorHex: String
    public let workloadHours: Int
    public let maxAbsences: Int
    public let professor: String
    public let buildingAndRoom: String
    public let shortLocation: String
}

public struct ParsedScheduleSlot: Equatable, Sendable {
    public let slotId: String
    public let courseId: String
    public let dayOfWeek: Int
    public let startTime: String
    public let endTime: String
    public let building: String
    public let room: String
    public let shortLocation: String
    public let classWeight: Int
}

public struct ParsedScheduleBundle: Equatable, Sendable {
    public let friendName: String
    public let courseName: String
    public let semester: String
    public let campusId: String
    public let avatarBase64: String?
    public let courses: [ParsedScheduleCourse]
    public let slots: [ParsedScheduleSlot]
    public let canonicalJson: String
}

public enum UfopGradeCodec {
    public static let formatV1 = "ufopgrade-v1"
    public static let qrPrefix = "UFOPG1:"
    public static let maxPayloadBytes = 5 * 1024 * 1024

    public static func readFileSafely(from url: URL) throws -> String {
        let accessed = url.startAccessingSecurityScopedResource()
        defer {
            if accessed {
                url.stopAccessingSecurityScopedResource()
            }
        }

        if let values = try? url.resourceValues(forKeys: [.fileSizeKey]),
           let fileSize = values.fileSize,
           fileSize > maxPayloadBytes {
            throw UfopGradeCodecError.payloadTooLarge
        }

        let data = try Data(contentsOf: url, options: .mappedIfSafe)
        guard data.count <= maxPayloadBytes else {
            throw UfopGradeCodecError.payloadTooLarge
        }
        guard !data.isEmpty else {
            throw UfopGradeCodecError.emptyPayload
        }
        guard let text = String(data: data, encoding: .utf8) else {
            throw UfopGradeCodecError.invalidEncoding
        }
        return text
    }

    public static func parseAndValidatePreview(
        _ rawText: String,
        sourceLabel: String = "Arquivo .ufopgrade"
    ) throws -> IncomingGradePreview {
        #if canImport(CampusCoreFFI)
        do {
            let preview = try CampusCoreFFI.parseUfopGradePreview(
                rawText: rawText,
                sourceLabel: sourceLabel
            )
            return IncomingGradePreview(
                friendName: preview.friendName,
                courseName: preview.courseName,
                semester: preview.semester,
                campusId: preview.campusId,
                courseCount: Int(preview.courseCount),
                slotCount: Int(preview.slotCount),
                avatarBase64: preview.avatarBase64,
                rawJsonPayload: preview.canonicalJson,
                sourceLabel: preview.sourceLabel
            )
        } catch {
            throw mapFfiError(error, defaultError: .invalidFormat)
        }
        #else
        let bundle = try fallbackParseScheduleBundle(rawText)
        return IncomingGradePreview(
            friendName: bundle.friendName,
            courseName: bundle.courseName,
            semester: bundle.semester,
            campusId: bundle.campusId,
            courseCount: bundle.courses.count,
            slotCount: bundle.slots.count,
            avatarBase64: bundle.avatarBase64,
            rawJsonPayload: bundle.canonicalJson,
            sourceLabel: sourceLabel
        )
        #endif
    }

    public static func encodeCompactQr(from bundleJson: String) throws -> String {
        #if canImport(CampusCoreFFI)
        do {
            return try CampusCoreFFI.encodeUfopGradeQr(bundleJson: bundleJson)
        } catch {
            throw mapFfiError(error, defaultError: .compressionFailed)
        }
        #else
        return try fallbackEncodeCompactQr(from: bundleJson)
        #endif
    }

    public static func decodeCompactQr(_ qrText: String) throws -> String {
        #if canImport(CampusCoreFFI)
        do {
            return try CampusCoreFFI.decodeUfopGradeQr(qrText: qrText)
        } catch {
            throw mapFfiError(error, defaultError: .decompressionFailed)
        }
        #else
        return try fallbackDecodeCompactQr(qrText)
        #endif
    }

    public static func sanitizedFilenameToken(_ raw: String) -> String {
        #if canImport(CampusCoreFFI)
        return CampusCoreFFI.sanitizeGradeFilenameToken(raw: raw)
        #else
        let folded = CampusPortugueseTextNormalizer.stripDiacriticsLower(raw)
        var tokens: [Character] = []
        var lastWasUnderscore = false
        for scalar in folded.unicodeScalars {
            if (scalar.value >= 97 && scalar.value <= 122) || (scalar.value >= 48 && scalar.value <= 57) {
                tokens.append(Character(scalar))
                lastWasUnderscore = false
            } else if !lastWasUnderscore && !tokens.isEmpty {
                tokens.append("_")
                lastWasUnderscore = true
            }
        }
        while tokens.last == "_" {
            tokens.removeLast()
        }
        let result = String(tokens)
        return result.isEmpty ? "estudante_ufop" : result
        #endif
    }

    public static func suggestedFilename(forStudentName name: String) -> String {
        #if canImport(CampusCoreFFI)
        return CampusCoreFFI.suggestedGradeFilename(studentName: name)
        #else
        return "grade_\(sanitizedFilenameToken(name)).ufopgrade"
        #endif
    }

    public static func parseScheduleBundle(_ rawText: String) throws -> ParsedScheduleBundle {
        #if canImport(CampusCoreFFI)
        do {
            let preview = try CampusCoreFFI.parseUfopGradePreview(
                rawText: rawText,
                sourceLabel: "Arquivo .ufopgrade"
            )
            let courses = preview.courses.map { course in
                ParsedScheduleCourse(
                    courseId: course.courseId,
                    code: course.code,
                    name: course.name,
                    departmentId: course.departmentId,
                    departmentName: course.departmentName,
                    colorHex: course.colorHex,
                    workloadHours: Int(course.workloadHours),
                    maxAbsences: Int(course.maxAbsences),
                    professor: course.professor,
                    buildingAndRoom: course.buildingAndRoom,
                    shortLocation: course.shortLocation
                )
            }
            let slots = preview.slots.map { slot in
                ParsedScheduleSlot(
                    slotId: slot.slotId,
                    courseId: slot.courseId,
                    dayOfWeek: Int(slot.dayOfWeek),
                    startTime: slot.startTime,
                    endTime: slot.endTime,
                    building: slot.building,
                    room: slot.room,
                    shortLocation: slot.shortLocation,
                    classWeight: Int(slot.classWeight)
                )
            }
            return ParsedScheduleBundle(
                friendName: preview.friendName,
                courseName: preview.courseName,
                semester: preview.semester,
                campusId: preview.campusId,
                avatarBase64: preview.avatarBase64,
                courses: courses,
                slots: slots,
                canonicalJson: preview.canonicalJson
            )
        } catch {
            throw mapFfiError(error, defaultError: .invalidFormat)
        }
        #else
        return try fallbackParseScheduleBundle(rawText)
        #endif
    }

    // MARK: - Error Mapping (FFI -> UfopGradeCodecError)

    #if canImport(CampusCoreFFI)
    private static func mapFfiError(
        _ error: Error,
        defaultError: UfopGradeCodecError
    ) -> UfopGradeCodecError {
        if let codecError = error as? UfopGradeCodecError {
            return codecError
        }
        let message = "\(error.localizedDescription) \(String(describing: error))".lowercased()
        if message.contains("vazio") || message.contains("empty") {
            return .emptyPayload
        }
        if message.contains("5 mb") || message.contains("limite") {
            return .payloadTooLarge
        }
        if message.contains("utf-8") {
            return .invalidEncoding
        }
        if message.contains("nenhuma disciplina") || message.contains("disciplina ou horário") {
            return .missingCoursesAndSlots
        }
        if message.contains("prefixo") || message.contains("formato inválido") || message.contains("não é um json") {
            return .invalidFormat
        }
        if message.contains("comprimir") || message.contains("serializar qr") {
            return .compressionFailed
        }
        if message.contains("base64") || message.contains("truncado") || message.contains("corrompido") {
            return .decompressionFailed
        }
        return defaultError
    }
    #endif

    // MARK: - Enxuto Fallback Swift (quando CampusCoreFFI não está linkado)

    #if !canImport(CampusCoreFFI)
    private static func fallbackEncodeCompactQr(from bundleJson: String) throws -> String {
        let bundle = try fallbackParseScheduleBundle(bundleJson)
        let compactPayload: [String: Any] = [
            "v": 1,
            "n": bundle.friendName,
            "c": bundle.courseName,
            "s": bundle.semester,
            "m": bundle.campusId,
            "d": bundle.courses.map { ["i": $0.courseId, "k": $0.code, "t": $0.name, "p": $0.departmentId] },
            "h": bundle.slots.map { ["c": $0.courseId, "w": $0.dayOfWeek, "a": $0.startTime, "b": $0.endTime, "l": $0.shortLocation] }
        ]
        guard let jsonData = try? JSONSerialization.data(withJSONObject: compactPayload, options: [.withoutEscapingSlashes]),
              jsonData.count <= maxPayloadBytes,
              let compressed = try? (jsonData as NSData).compressed(using: .zlib) as Data else {
            throw UfopGradeCodecError.compressionFailed
        }
        let base64Url = compressed.base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
        return qrPrefix + base64Url
    }

    private static func fallbackDecodeCompactQr(_ qrText: String) throws -> String {
        let trimmed = qrText.replacingOccurrences(of: "\u{FEFF}", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw UfopGradeCodecError.emptyPayload }
        guard trimmed.utf8.count <= maxPayloadBytes else { throw UfopGradeCodecError.payloadTooLarge }
        guard trimmed.hasPrefix(qrPrefix) else { throw UfopGradeCodecError.invalidFormat }
        var b64 = String(trimmed.dropFirst(qrPrefix.count))
            .components(separatedBy: .whitespacesAndNewlines).joined()
            .replacingOccurrences(of: "-", with: "+")
            .replacingOccurrences(of: "_", with: "/")
        let rem = b64.count % 4
        if rem == 1 { throw UfopGradeCodecError.decompressionFailed }
        if rem > 0 { b64 += String(repeating: "=", count: 4 - rem) }
        guard let raw = Data(base64Encoded: b64),
              let data = try? (raw as NSData).decompressed(using: .zlib) as Data,
              let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            throw UfopGradeCodecError.decompressionFailed
        }
        let courses = (root["d"] as? [[String: Any]] ?? []).compactMap { item -> [String: Any]? in
            guard let cid = nonEmpty(item["i"]) ?? nonEmpty(item["k"]) else { return nil }
            let code = nonEmpty(item["k"]) ?? cid.uppercased()
            return [
                "courseId": cid,
                "code": code,
                "name": nonEmpty(item["t"]) ?? cid,
                "departmentId": nonEmpty(item["p"]) ?? "math",
                "workloadHours": 60
            ]
        }
        let slots = (root["h"] as? [[String: Any]] ?? []).enumerated().compactMap { idx, item -> [String: Any]? in
            guard let cid = nonEmpty(item["c"]) else { return nil }
            return [
                "slotId": "qr_\(idx + 1)",
                "courseId": cid,
                "dayOfWeek": intVal(item["w"]) ?? 1,
                "startTime": nonEmpty(item["a"]) ?? "08:00",
                "endTime": nonEmpty(item["b"]) ?? "09:40",
                "shortLocation": nonEmpty(item["l"]) ?? "UFOP"
            ]
        }
        guard !courses.isEmpty || !slots.isEmpty else { throw UfopGradeCodecError.missingCoursesAndSlots }
        let canonical: [String: Any] = [
            "format": formatV1,
            "friendName": nonEmpty(root["n"]) ?? "Amigo UFOP",
            "courseName": (root["c"] as? String) ?? "",
            "semester": nonEmpty(root["s"]) ?? "2026.2",
            "campusId": nonEmpty(root["m"]) ?? "op_cruzeiro",
            "courses": courses,
            "slots": slots
        ]
        let out = try JSONSerialization.data(withJSONObject: canonical, options: [.sortedKeys, .withoutEscapingSlashes])
        guard let str = String(data: out, encoding: .utf8) else { throw UfopGradeCodecError.invalidEncoding }
        return str
    }

    private static func fallbackParseScheduleBundle(_ rawText: String) throws -> ParsedScheduleBundle {
        guard rawText.utf8.count <= maxPayloadBytes else { throw UfopGradeCodecError.payloadTooLarge }
        let trimmed = rawText.replacingOccurrences(of: "\u{FEFF}", with: "").trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw UfopGradeCodecError.emptyPayload }
        let jsonText = trimmed.hasPrefix(qrPrefix) ? try fallbackDecodeCompactQr(trimmed) : trimmed
        guard let data = jsonText.data(using: .utf8),
              let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            throw UfopGradeCodecError.invalidFormat
        }
        if let declared = nonEmpty(root["format"]), declared != formatV1 {
            throw UfopGradeCodecError.invalidFormat
        }
        let friendName = nonEmpty(root["friendName"]) ?? nonEmpty(root["studentName"]) ?? "Amigo UFOP"
        let courseName = nonEmpty(root["courseName"]) ?? ""
        let semester = nonEmpty(root["semester"]) ?? "2026.2"
        let campusId = nonEmpty(root["campusId"]) ?? "op_cruzeiro"
        let avatarBase64 = nonEmpty(root["avatarBase64"])
        let rawCourses = (root["courses"] as? [[String: Any]]) ?? (root["disciplines"] as? [[String: Any]]) ?? []
        let courses: [ParsedScheduleCourse] = rawCourses.compactMap { item in
            guard let cid = nonEmpty(item["courseId"]) ?? nonEmpty(item["id"]) ?? nonEmpty(item["code"]) else { return nil }
            let name = nonEmpty(item["name"]) ?? nonEmpty(item["title"]) ?? cid
            let code = CampusPortugueseTextNormalizer.deriveCourseCodeFallback(explicitCode: nonEmpty(item["code"]), courseId: cid, courseName: name)
            let deptId = nonEmpty(item["departmentId"]) ?? "math"
            let key = CampusStore.departmentColorKey(for: deptId)
            let hours = max(1, intVal(item["workloadHours"]) ?? 60)
            return ParsedScheduleCourse(
                courseId: cid,
                code: code,
                name: name,
                departmentId: deptId,
                departmentName: nonEmpty(item["departmentName"]) ?? key.departmentLabel,
                colorHex: nonEmpty(item["colorHex"]) ?? key.hexString,
                workloadHours: hours,
                maxAbsences: intVal(item["maxAbsences"]) ?? CampusStore.calculateMaxAbsences(workloadHours: hours),
                professor: (item["professor"] as? String) ?? "",
                buildingAndRoom: nonEmpty(item["buildingAndRoom"]) ?? "Campus UFOP",
                shortLocation: nonEmpty(item["shortLocation"]) ?? "UFOP"
            )
        }
        let rawSlots = (root["slots"] as? [[String: Any]]) ?? (root["courseScheduleSlots"] as? [[String: Any]]) ?? []
        let slots: [ParsedScheduleSlot] = rawSlots.enumerated().compactMap { idx, item in
            guard let cid = nonEmpty(item["courseId"]) ?? nonEmpty(item["disciplineId"]) else { return nil }
            return ParsedScheduleSlot(
                slotId: nonEmpty(item["slotId"]) ?? nonEmpty(item["id"]) ?? "fs_\(idx + 1)",
                courseId: cid,
                dayOfWeek: min(7, max(1, intVal(item["dayOfWeek"]) ?? 1)),
                startTime: nonEmpty(item["startTime"]) ?? "08:00",
                endTime: nonEmpty(item["endTime"]) ?? "09:40",
                building: nonEmpty(item["building"]) ?? "Campus UFOP",
                room: (item["room"] as? String) ?? "",
                shortLocation: nonEmpty(item["shortLocation"]) ?? "UFOP",
                classWeight: max(1, intVal(item["classWeight"]) ?? 1)
            )
        }
        guard !courses.isEmpty || !slots.isEmpty else { throw UfopGradeCodecError.missingCoursesAndSlots }
        return ParsedScheduleBundle(
            friendName: friendName,
            courseName: courseName,
            semester: semester,
            campusId: campusId,
            avatarBase64: avatarBase64,
            courses: courses,
            slots: slots,
            canonicalJson: jsonText
        )
    }

    private static func nonEmpty(_ raw: Any?) -> String? {
        guard let str = raw as? String else { return nil }
        let trimmed = str.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }

    private static func intVal(_ raw: Any?) -> Int? {
        if let v = raw as? Int { return v }
        if let n = raw as? NSNumber { return n.intValue }
        if let s = raw as? String { return Int(s.trimmingCharacters(in: .whitespacesAndNewlines)) }
        return nil
    }
    #endif
}
