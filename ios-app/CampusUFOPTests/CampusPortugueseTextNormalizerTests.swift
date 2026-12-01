import XCTest
@testable import VidaAcademica

final class CampusPortugueseTextNormalizerTests: XCTestCase {

    func testNormalizeUfopPortugueseTextRestoresAccentsAndPreservesRomans() {
        let normalized = CampusPortugueseTextNormalizer.normalizeUfopPortugueseText("CIENCIA DA COMPUTACAO II")
        XCTAssertTrue(normalized.contains("Ciência"))
        XCTAssertTrue(normalized.contains("Computação"))
        XCTAssertTrue(normalized.hasSuffix("II"))
    }

    func testStripDiacriticsLowerFoldsPortugueseAccents() {
        XCTAssertEqual(
            CampusPortugueseTextNormalizer.stripDiacriticsLower("Cálculo Numérico e Álgebra"),
            "calculo numerico e algebra"
        )
        XCTAssertEqual(
            CampusPortugueseTextNormalizer.stripDiacriticsLower("  Cálculo  "),
            "  calculo  "
        )
    }

    func testFormatAcademicAssessmentTitlePreservesAcronymsAndCodes() {
        let formatted = CampusPortugueseTextNormalizer.formatAcademicAssessmentTitle("PROVA P1 DE EDO E BCC202")
        XCTAssertTrue(formatted.contains("P1"))
        XCTAssertTrue(formatted.contains("EDO"))
        XCTAssertTrue(formatted.contains("BCC202"))
    }

    func testExtractDepartmentAcronymSplitsSeparators() {
        XCTAssertEqual(
            CampusPortugueseTextNormalizer.extractDepartmentAcronym("DECOM · Ciência da Computação"),
            "DECOM"
        )
        XCTAssertEqual(
            CampusPortugueseTextNormalizer.extractDepartmentAcronym("DEMAT - Matemática"),
            "DEMAT"
        )
        XCTAssertEqual(
            CampusStore.departmentAcronym(from: "DECAT / Controle e Automação"),
            "DECAT"
        )
    }

    func testDeriveCourseCodeFallbackPrefersExplicitOrExtractsPattern() {
        XCTAssertEqual(
            CampusPortugueseTextNormalizer.deriveCourseCodeFallback(
                explicitCode: "bcc202",
                notes: "",
                courseId: "id_1",
                courseName: "Estruturas"
            ),
            "BCC202"
        )
        XCTAssertEqual(
            CampusPortugueseTextNormalizer.deriveCourseCodeFallback(
                explicitCode: nil,
                notes: "Turma 11 · Código: MTM122",
                courseId: "id_2",
                courseName: "Cálculo I"
            ),
            "MTM122"
        )
        XCTAssertEqual(
            CampusPortugueseTextNormalizer.deriveCourseCodeFallback(
                explicitCode: nil,
                notes: "",
                courseId: "id_3",
                courseName: "Cálculo I"
            ),
            "CALCI"
        )
    }
}
