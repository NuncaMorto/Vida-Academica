import XCTest
@testable import VidaAcademica

final class UfopPdfParsersTests: XCTestCase {

    func testParseEnrollmentCertificateExtractsStudentAndCourses() throws {
        let sampleText = """
        UNIVERSIDADE FEDERAL DE OURO PRETO
        ATESTADO DE MATRÍCULA 2026/2
        Atestamos que MARIA CLARA SANTOS matrícula nº 24.1.4022 está regularmente matriculada no curso de CIÊNCIA DA COMPUTAÇÃO, cuja oferta ocorre no campus Ouro Preto.
        Início das Aulas: 24 de agosto de 2026
        Término das Aulas: 23 de dezembro de 2026
        BCC202 11 ESTRUTURAS DE DADOS I ICEB PORTUGUÊS
        MTM122 21 CÁLCULO DIFERENCIAL E INTEGRAL I BLOCO DE SALAS PORTUGUÊS
        """

        let result = try UfopPdfParsers.parseEnrollmentCertificate(
            text: sampleText,
            roomIndex: UfopRoomAllocationIndex(entries: [])
        )
        XCTAssertEqual(result.semester, "2026.2")
        XCTAssertEqual(result.registrationNumber, "24.1.4022")
        XCTAssertEqual(result.campusId, "op_cruzeiro")
        XCTAssertEqual(result.courses.count, 2)
        XCTAssertEqual(result.courses.first?.code, "BCC202")
    }

    func testParseEnrollmentCertificateDetectsEadCourse() throws {
        let sampleText = """
        ATESTADO DE MATRÍCULA 2026/2
        Atestamos que PEDRO SOUZA matrícula nº 25.1.1001 está matriculado no curso de SISTEMAS DE INFORMAÇÃO, cuja oferta ocorre no campus João Monlevade.
        CSI105 11 INTRODUÇÃO À COMPUTAÇÃO EAD PORTUGUÊS
        """

        let result = try UfopPdfParsers.parseEnrollmentCertificate(
            text: sampleText,
            roomIndex: UfopRoomAllocationIndex(entries: [])
        )
        XCTAssertEqual(result.campusId, "jm_icea")
        XCTAssertEqual(result.courses.count, 1)
        XCTAssertEqual(result.courses.first?.isEad, true)
    }

    func testParseSyllabusExtractsProfessorAndAssessments() {
        let syllabusText = """
        UNIVERSIDADE FEDERAL DE OURO PRETO
        PLANO DE ENSINO - 2026.2
        Disciplina: BCC202 - Estruturas de Dados I
        Docente: Prof. Dr. Carlos Eduardo
        Avaliação:
        Prova 1 - 15/10/2026 - 30 pontos
        Trabalho Prático - 12/11/2026 - 40 pontos
        """

        let report = UfopPdfParsers.parseSyllabus(
            text: syllabusText,
            targetCourseCode: "BCC202",
            targetCourseName: "Estruturas de Dados I",
            semester: "2026.2"
        )
        XCTAssertTrue(report.matchedCourse)
        XCTAssertEqual(report.matchedCourseCode, "BCC202")
        XCTAssertTrue(report.extractedProfessor.contains("Carlos Eduardo"))
        XCTAssertGreaterThanOrEqual(report.parsedAssessments.count, 2)
    }

    func testParseSyllabusEmptyTextReturnsUnmatchedReport() {
        let report = UfopPdfParsers.parseSyllabus(
            text: "   ",
            targetCourseCode: "BCC202",
            targetCourseName: "Estruturas de Dados I"
        )
        XCTAssertFalse(report.matchedCourse)
        XCTAssertNotNil(report.errorMessage)
    }

    func testParseTranscriptExtractsApprovedAndFailedEntries() throws {
        let transcriptText = """
        HISTÓRICO ESCOLAR
        Nome: LUCAS FERREIRA
        Matrícula: 22.2.4010
        CURSO: CIÊNCIA DA COMPUTAÇÃO
        2025/1 BCC201 - INTRODUÇÃO À PROGRAMAÇÃO 60/60 8,5 2/60 AP
        2025/1 MTM122 - CÁLCULO I 90/90 4,0 6/90 RN
        """

        let parsed = try UfopPdfParsers.parseTranscript(text: transcriptText)
        XCTAssertEqual(parsed.entries.count, 2)
        XCTAssertEqual(parsed.entries[0].code, "BCC201")
        XCTAssertEqual(parsed.entries[0].status, "AP")
        XCTAssertEqual(parsed.entries[1].code, "MTM122")
        XCTAssertEqual(parsed.entries[1].status, "RN")
    }

    func testComputeCreReportCalculatesWeightedAverageAndProgress() {
        let entries = [
            TranscriptCourseEntry(
                id: "2025.1-BCC201",
                semester: "2025.1",
                code: "BCC201",
                name: "Prog I",
                workloadHours: 60,
                grade: 8.0,
                absences: 0,
                totalClasses: 60,
                status: "AP"
            ),
            TranscriptCourseEntry(
                id: "2025.1-MTM122",
                semester: "2025.1",
                code: "MTM122",
                name: "Cálculo I",
                workloadHours: 60,
                grade: 6.0,
                absences: 2,
                totalClasses: 60,
                status: "AP"
            )
        ]

        let report = UfopPdfParsers.computeCreReport(entries: entries, totalRequiredHours: 1200)
        XCTAssertEqual(report.overallCre, 7.0, accuracy: 0.001)
        XCTAssertEqual(report.completedHours, 120)
        XCTAssertEqual(report.totalApproved, 2)
        XCTAssertEqual(report.totalFailedByGrade, 0)
    }

    func testComputeCreReportWithExtraCoursesSimulatesProjection() {
        let entries = [
            TranscriptCourseEntry(
                id: "2025.1-BCC201",
                semester: "2025.1",
                code: "BCC201",
                name: "Prog I",
                workloadHours: 60,
                grade: 6.0,
                absences: 0,
                totalClasses: 60,
                status: "AP"
            )
        ]

        let report = UfopPdfParsers.computeCreReport(
            entries: entries,
            totalRequiredHours: 3610,
            extraCourses: [(workloadHours: 60, grade: 10.0)]
        )
        XCTAssertEqual(report.overallCre, 8.0, accuracy: 0.001)
    }

    func testParseAcademicCalendarExtractsEventsWhenAvailable() {
        let calendarText = """
        CALENDÁRIO ACADÊMICO 2026/2
        24/08/2026 - Início das aulas do semestre 2026/2
        23/12/2026 - Término das aulas
        """
        let events = UfopPdfParsers.parseAcademicCalendar(
            text: calendarText,
            semester: "2026.2",
            defaultYear: 2026
        )
        #if canImport(CampusCoreFFI)
        XCTAssertGreaterThanOrEqual(events.count, 1)
        #else
        XCTAssertNotNil(events)
        #endif
    }
}
