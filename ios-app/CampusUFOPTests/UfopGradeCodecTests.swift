import XCTest
@testable import VidaAcademica

final class UfopGradeCodecTests: XCTestCase {

    private var sampleBundleJson: String {
        """
        {
          "format": "ufopgrade-v1",
          "friendName": "João Silva",
          "courseName": "Ciência da Computação",
          "semester": "2026.2",
          "campusId": "op_cruzeiro",
          "courses": [
            {
              "courseId": "bcc202",
              "code": "BCC202",
              "name": "Estruturas de Dados I",
              "departmentId": "comp",
              "workloadHours": 60
            }
          ],
          "slots": [
            {
              "slotId": "seg_0800",
              "courseId": "bcc202",
              "dayOfWeek": 1,
              "startTime": "08:00",
              "endTime": "09:40",
              "building": "ICEB",
              "room": "Sala 104",
              "shortLocation": "ICEB · 104"
            }
          ]
        }
        """
    }

    func testSanitizedFilenameTokenAndSuggestedFilename() {
        XCTAssertEqual(UfopGradeCodec.sanitizedFilenameToken("João André da Silva"), "joao_andre_da_silva")
        XCTAssertEqual(UfopGradeCodec.sanitizedFilenameToken("   "), "estudante_ufop")
        XCTAssertEqual(UfopGradeCodec.suggestedFilename(forStudentName: "Ana Clara"), "grade_ana_clara.ufopgrade")
    }

    func testParseScheduleBundleCanonicalV1() throws {
        let parsed = try UfopGradeCodec.parseScheduleBundle(sampleBundleJson)
        XCTAssertEqual(parsed.friendName, "João Silva")
        XCTAssertEqual(parsed.semester, "2026.2")
        XCTAssertEqual(parsed.campusId, "op_cruzeiro")
        XCTAssertEqual(parsed.courses.count, 1)
        XCTAssertEqual(parsed.courses.first?.code, "BCC202")
        XCTAssertEqual(parsed.slots.count, 1)
        XCTAssertEqual(parsed.slots.first?.startTime, "08:00")
    }

    func testEncodeAndDecodeCompactQrRoundTrip() throws {
        let qr = try UfopGradeCodec.encodeCompactQr(from: sampleBundleJson)
        XCTAssertTrue(qr.hasPrefix(UfopGradeCodec.qrPrefix))

        let decodedJson = try UfopGradeCodec.decodeCompactQr(qr)
        let reparsed = try UfopGradeCodec.parseScheduleBundle(decodedJson)
        XCTAssertEqual(reparsed.friendName, "João Silva")
        XCTAssertEqual(reparsed.courses.first?.code, "BCC202")
        XCTAssertEqual(reparsed.slots.first?.dayOfWeek, 1)
    }

    func testParseAndValidatePreviewFromCompactQr() throws {
        let qr = try UfopGradeCodec.encodeCompactQr(from: sampleBundleJson)
        let preview = try UfopGradeCodec.parseAndValidatePreview(qr, sourceLabel: "QR Code")
        XCTAssertEqual(preview.friendName, "João Silva")
        XCTAssertEqual(preview.courseCount, 1)
        XCTAssertEqual(preview.slotCount, 1)
        XCTAssertEqual(preview.sourceLabel, "QR Code")
    }

    func testParseEmptyPayloadThrowsEmptyPayloadError() {
        XCTAssertThrowsError(try UfopGradeCodec.parseScheduleBundle("   \n\t  ")) { error in
            XCTAssertEqual(error as? UfopGradeCodecError, .emptyPayload)
        }
    }

    func testParseInvalidJsonThrowsInvalidFormatError() {
        XCTAssertThrowsError(try UfopGradeCodec.parseScheduleBundle("not valid json")) { error in
            XCTAssertEqual(error as? UfopGradeCodecError, .invalidFormat)
        }
    }

    func testParseBundleWithoutCoursesOrSlotsThrowsMissingError() {
        let emptySchedule = #"{"format":"ufopgrade-v1","friendName":"Teste","courses":[],"slots":[]}"#
        XCTAssertThrowsError(try UfopGradeCodec.parseScheduleBundle(emptySchedule)) { error in
            XCTAssertEqual(error as? UfopGradeCodecError, .missingCoursesAndSlots)
        }
    }

    func testDecodeInvalidQrPrefixThrowsInvalidFormatError() {
        XCTAssertThrowsError(try UfopGradeCodec.decodeCompactQr("INVALID:abc123")) { error in
            XCTAssertEqual(error as? UfopGradeCodecError, .invalidFormat)
        }
    }
}
