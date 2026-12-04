import XCTest
@testable import VidaAcademica

final class DynamicCurriculumGridEngineTests: XCTestCase {

    override func setUp() {
        super.setUp()
        cleanupPersistedStateFiles()
    }

    override func tearDown() {
        cleanupPersistedStateFiles()
        super.tearDown()
    }

    private func cleanupPersistedStateFiles() {
        let fm = FileManager.default
        try? fm.removeItem(at: CampusStore.encryptedStateFileUrl)
        try? fm.removeItem(at: CampusStore.encryptedStateBackupFileUrl)
    }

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

    func testClearDynamicGridAtomicallyRemovesCaseInsensitiveLegacyKeys() {
        let matrix = DynamicCurriculumCatalog.engControleAutomacao2024_1
        let store = CampusStore()

        // Progresso gravado exclusivamente sob chave legada com caixa divergente e persistido em disco
        store.dynamicGridCompletedByMatrix["ENG_CONTROLE_AUTOMACAO_2023"] = ["BCC701", "MTM122"]
        store.persistEncryptedState()
        store.flush()
        XCTAssertEqual(store.dynamicGridCompletedSet(for: matrix.id), ["BCC701", "MTM122"])

        store.clearDynamicGrid(matrixId: matrix.id)
        store.flush()
        XCTAssertTrue(store.dynamicGridCompletedSet(for: matrix.id).isEmpty)
        XCTAssertTrue(store.dynamicGridCompletedByMatrix.isEmpty)

        // Recarrega do estado criptografado persistido em disco
        let reloaded = CampusStore()
        XCTAssertTrue(reloaded.dynamicGridCompletedSet(for: matrix.id).isEmpty)
        XCTAssertTrue(reloaded.dynamicGridCompletedByMatrix.isEmpty)
    }

    func testToggleAndCompletePeriodCleanCaseInsensitiveLegacyKeysAtomically() {
        let matrix = DynamicCurriculumCatalog.engControleAutomacao2024_1
        let store = CampusStore()

        store.dynamicGridCompletedByMatrix["Eng_Controle_Automacao_2023"] = ["BCC701"]
        let toggleResult = store.toggleDynamicGridCourse(matrixId: matrix.id, courseCode: "MTM122")
        XCTAssertEqual(toggleResult.action, .markedCompleted)
        XCTAssertEqual(Set(store.dynamicGridCompletedByMatrix.keys), [matrix.id])
        XCTAssertEqual(store.dynamicGridCompletedSet(for: matrix.id), ["BCC701", "MTM122"])

        // Injeta novamente chave legada em maiúsculas e conclui o 1º período
        store.dynamicGridCompletedByMatrix["ENG_CONTROLE_AUTOMACAO_2023"] = ["BCC701"]
        let periodResult = store.completeDynamicGridPeriod(matrixId: matrix.id, period: 1)
        XCTAssertEqual(periodResult.period, 1)
        XCTAssertEqual(periodResult.alreadyCompletedCodes, ["BCC701", "MTM122"])
        XCTAssertEqual(periodResult.newlyCompletedCodes, ["CSO117", "MTM730", "QUI701"])
        XCTAssertTrue(periodResult.blockedCodes.isEmpty)
        XCTAssertEqual(Set(store.dynamicGridCompletedByMatrix.keys), [matrix.id])
        XCTAssertEqual(
            store.dynamicGridCompletedSet(for: matrix.id),
            ["BCC701", "CSO117", "MTM122", "MTM730", "QUI701"]
        )
    }

    func testCompletePeriodFullFirstPeriodAndAlreadyCompleted() {
        let matrix = DynamicCurriculumCatalog.engControleAutomacao2024_1
        let first = DynamicGridEngine.completePeriod(matrix: matrix, period: 1, currentCompleted: [])
        XCTAssertEqual(first.period, 1)
        XCTAssertEqual(first.newlyCompletedCodes, ["BCC701", "CSO117", "MTM122", "MTM730", "QUI701"])
        XCTAssertTrue(first.alreadyCompletedCodes.isEmpty)
        XCTAssertTrue(first.blockedCodes.isEmpty)
        XCTAssertEqual(first.updatedCompletedCodes, ["BCC701", "CSO117", "MTM122", "MTM730", "QUI701"])

        let second = DynamicGridEngine.completePeriod(
            matrix: matrix,
            period: 1,
            currentCompleted: first.updatedCompletedCodes
        )
        XCTAssertTrue(second.newlyCompletedCodes.isEmpty)
        XCTAssertTrue(second.blockedCodes.isEmpty)
        XCTAssertEqual(second.alreadyCompletedCodes, ["BCC701", "CSO117", "MTM122", "MTM730", "QUI701"])
        XCTAssertEqual(second.updatedCompletedCodes, first.updatedCompletedCodes)
    }

    func testCompletePeriodPartialWithBlockedAndZeroAvailable() {
        let matrix = DynamicCurriculumCatalog.engControleAutomacao2024_1

        let partial = DynamicGridEngine.completePeriod(matrix: matrix, period: 2, currentCompleted: [])
        XCTAssertEqual(partial.period, 2)
        XCTAssertEqual(partial.newlyCompletedCodes, ["ARQ205", "EST202"])
        XCTAssertTrue(partial.alreadyCompletedCodes.isEmpty)
        XCTAssertEqual(partial.blockedCodes, ["BCC702", "FIS106", "MTM123"])
        XCTAssertEqual(partial.updatedCompletedCodes, ["ARQ205", "EST202"])

        let noneAvailable = DynamicGridEngine.completePeriod(
            matrix: matrix,
            period: 2,
            currentCompleted: partial.updatedCompletedCodes
        )
        XCTAssertTrue(noneAvailable.newlyCompletedCodes.isEmpty)
        XCTAssertEqual(noneAvailable.alreadyCompletedCodes, ["ARQ205", "EST202"])
        XCTAssertEqual(noneAvailable.blockedCodes, ["BCC702", "FIS106", "MTM123"])
        XCTAssertEqual(noneAvailable.updatedCompletedCodes, partial.updatedCompletedCodes)
    }

    func testCompletePeriodIntraPeriodFixedPointUnlockForPrereqsAndMinHours() {
        let customMatrix = DynamicCurriculumMatrix(
            id: "fixed_point_period_test",
            courseName: "Teste Ponto Fixo",
            curriculumLabel: "Teste",
            totalPeriods: 2,
            requiredActivitiesHours: 0,
            totalCourseHours: 360,
            courses: [
                DynamicCourseNode(code: "EXT100", name: "Externa Bloqueadora", workloadHours: 60, period: 1),
                DynamicCourseNode(code: "FP_FINAL", name: "Etapa Final", workloadHours: 60, period: 2, prerequisites: ["FP_MID"], minHoursRequired: 120),
                DynamicCourseNode(code: "FP_MID", name: "Etapa Intermediária", workloadHours: 60, period: 2, prerequisites: ["FP_BASE"], minHoursRequired: 60),
                DynamicCourseNode(code: "FP_BASE", name: "Etapa Base", workloadHours: 60, period: 2),
                DynamicCourseNode(code: "FP_LOCKED", name: "Exige Período Anterior", workloadHours: 60, period: 2, prerequisites: ["EXT100"]),
                DynamicCourseNode(code: "FP_HIGH_HOURS", name: "Exige 300h", workloadHours: 60, period: 2, minHoursRequired: 300)
            ]
        )

        let result = DynamicGridEngine.completePeriod(
            matrix: customMatrix,
            period: 2,
            currentCompleted: ["FP_LOCKED"]
        )
        XCTAssertEqual(result.period, 2)
        XCTAssertTrue(result.alreadyCompletedCodes.isEmpty)
        XCTAssertEqual(result.newlyCompletedCodes, ["FP_FINAL", "FP_MID", "FP_BASE"])
        XCTAssertEqual(result.blockedCodes, ["FP_LOCKED", "FP_HIGH_HOURS"])
        XCTAssertEqual(result.updatedCompletedCodes, ["FP_BASE", "FP_MID", "FP_FINAL"])
        XCTAssertEqual(
            result.updatedCompletedCodes,
            DynamicGridEngine.sanitizeCompleted(matrix: customMatrix, completedCodes: result.updatedCompletedCodes)
        )
    }
}
