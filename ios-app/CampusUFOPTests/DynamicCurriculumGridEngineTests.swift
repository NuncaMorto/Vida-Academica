import XCTest
@testable import VidaAcademica

final class DynamicCurriculumGridEngineTests: XCTestCase {

    private func makeSampleMatrix() -> DynamicCurriculumMatrix {
        let courses: [DynamicCourseNode] = [
            DynamicCourseNode(code: "BCC201", name: "Introdução à Programação", workloadHours: 60, period: 1),
            DynamicCourseNode(code: "BCC202", name: "Estruturas de Dados I", workloadHours: 60, period: 2, prerequisites: ["BCC201"]),
            DynamicCourseNode(code: "BCC203", name: "Estruturas de Dados II", workloadHours: 60, period: 3, prerequisites: ["BCC202"]),
            DynamicCourseNode(code: "BCC390", name: "Estágio Supervisionado", workloadHours: 120, period: 6, prerequisites: [], minHoursRequired: 120)
        ]
        return DynamicCurriculumMatrix(
            id: "bcc_test_matrix",
            courseName: "Ciência da Computação",
            curriculumLabel: "2024/1",
            totalPeriods: 8,
            requiredActivitiesHours: 200,
            totalCourseHours: 3200,
            courses: courses,
            courseCode: "BCC"
        )
    }

    func testStatusAvailableWhenNoPrerequisites() {
        let matrix = makeSampleMatrix()
        let bcc201 = matrix.course(forCode: "BCC201")!
        let status = DynamicGridEngine.status(for: bcc201, matrix: matrix, completedCodes: [])
        XCTAssertEqual(status, .available)
    }

    func testStatusLockedWhenPrerequisiteMissing() {
        let matrix = makeSampleMatrix()
        let bcc202 = matrix.course(forCode: "BCC202")!
        let status = DynamicGridEngine.status(for: bcc202, matrix: matrix, completedCodes: [])
        XCTAssertEqual(status, .locked)
    }

    func testToggleCourseMarksCompletedAndUnlocksDependent() {
        let matrix = makeSampleMatrix()
        let result = DynamicGridEngine.toggleCourse(matrix: matrix, courseCode: "BCC201", completedCodes: [])
        XCTAssertEqual(result.action, .markedCompleted)
        XCTAssertTrue(result.updatedCompletedCodes.contains("BCC201"))

        let bcc202 = matrix.course(forCode: "BCC202")!
        let nextStatus = DynamicGridEngine.status(for: bcc202, matrix: matrix, completedCodes: result.updatedCompletedCodes)
        XCTAssertEqual(nextStatus, .available)
    }

    func testToggleCourseBlockedByPrerequisitesReturnsMissingList() {
        let matrix = makeSampleMatrix()
        let result = DynamicGridEngine.toggleCourse(matrix: matrix, courseCode: "BCC202", completedCodes: [])
        XCTAssertEqual(result.action, .blockedByPrerequisites)
        XCTAssertEqual(result.missingPrerequisites, ["BCC201"])
        XCTAssertTrue(result.updatedCompletedCodes.isEmpty)
    }

    func testToggleCourseUnmarksWithCascade() {
        let matrix = makeSampleMatrix()
        let initial: Set<String> = ["BCC201", "BCC202", "BCC203"]
        let result = DynamicGridEngine.toggleCourse(matrix: matrix, courseCode: "BCC201", completedCodes: initial)
        XCTAssertEqual(result.action, .unmarkedWithCascade)
        XCTAssertTrue(result.updatedCompletedCodes.isEmpty)
        XCTAssertEqual(result.cascadeRemovedCodes, ["BCC202", "BCC203"])
    }

    func testToggleCourseBlockedByMinimumHours() {
        let matrix = makeSampleMatrix()
        let result = DynamicGridEngine.toggleCourse(matrix: matrix, courseCode: "BCC390", completedCodes: ["BCC201"])
        XCTAssertEqual(result.action, .blockedByPrerequisites)
        XCTAssertEqual(result.missingHours, 60)

        let allowed = DynamicGridEngine.toggleCourse(matrix: matrix, courseCode: "BCC390", completedCodes: ["BCC201", "BCC202"])
        XCTAssertEqual(allowed.action, .markedCompleted)
        XCTAssertTrue(allowed.updatedCompletedCodes.contains("BCC390"))
    }

    func testSummarizeComputesHoursCountAndPercentage() {
        let matrix = makeSampleMatrix()
        let summary = DynamicGridEngine.summarize(matrix: matrix, completedCodes: ["BCC201", "BCC202"])
        XCTAssertEqual(summary.completedHours, 120)
        XCTAssertEqual(summary.totalGridHours, 300)
        XCTAssertEqual(summary.completedCount, 2)
        XCTAssertEqual(summary.totalCount, 4)
        XCTAssertEqual(summary.completionPercent, 40)
    }

    func testEvaluateAllStatusesMatchesIndividualStatuses() {
        let matrix = makeSampleMatrix()
        let statuses = DynamicGridEngine.evaluateAllStatuses(matrix: matrix, completedCodes: ["BCC201"])
        XCTAssertEqual(statuses["BCC201"], .completed)
        XCTAssertEqual(statuses["BCC202"], .available)
        XCTAssertEqual(statuses["BCC203"], .locked)
        XCTAssertEqual(statuses["BCC390"], .locked)
    }

    func testSearchMatricesAndParseSemesterTerm() {
        let matrix = makeSampleMatrix()
        let found = DynamicCurriculumCatalog.searchMatrices([matrix], query: "computacao")
        XCTAssertEqual(found.map(\.id), ["bcc_test_matrix"])

        let parsed = DynamicCurriculumCatalog.parseSemesterTerm("2026/2")
        XCTAssertEqual(parsed?.year, 2026)
        XCTAssertEqual(parsed?.semester, 2)
    }
}
