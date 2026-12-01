import XCTest
@testable import VidaAcademica

final class CampusStoreTests: XCTestCase {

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

    func testCalculateMaxAbsencesFormula() {
        XCTAssertEqual(CampusStore.calculateMaxAbsences(workloadHours: 30), 9)
        XCTAssertEqual(CampusStore.calculateMaxAbsences(workloadHours: 60), 18)
        XCTAssertEqual(CampusStore.calculateMaxAbsences(workloadHours: 90), 27)
    }

    func testCreateAndDeleteCourseLifecycle() {
        let store = CampusStore()
        let initialCount = store.disciplines.count

        let created = store.createCourse(
            semester: "2026.2",
            departmentId: "comp",
            name: "Sistemas Operacionais",
            professor: "Prof. Silva",
            workloadHours: 60
        )

        XCTAssertEqual(store.disciplines.count, initialCount + 1)
        XCTAssertEqual(created.maxAbsences, 18)
        XCTAssertEqual(created.department, "Computação")
        XCTAssertEqual(created.colorKey, .compPurple)

        store.deleteCourse(courseId: created.id)
        store.flush()
        XCTAssertEqual(store.disciplines.count, initialCount)
        XCTAssertFalse(store.disciplines.contains(where: { $0.id == created.id }))
    }

    func testAddScheduleSlotAndConflictDetection() throws {
        let store = CampusStore()
        let courseA = store.createCourse(
            semester: "2026.2",
            departmentId: "comp",
            name: "Compiladores",
            professor: "Prof. Ana",
            workloadHours: 60
        )
        let courseB = store.createCourse(
            semester: "2026.2",
            departmentId: "math",
            name: "Álgebra Linear",
            professor: "Prof. Bruno",
            workloadHours: 60
        )

        let slot = try store.addScheduleSlot(
            courseId: courseA.id,
            dayOfWeek: 6,
            startTime: "19:00",
            endTime: "20:40",
            building: "ICEB",
            room: "Sala 201",
            shortLocation: "ICEB · 201"
        )
        XCTAssertEqual(slot.dayOfWeek, 6)
        XCTAssertEqual(store.listCourseSlots(courseId: courseA.id).count, 1)

        XCTAssertThrowsError(
            try store.addScheduleSlot(
                courseId: courseB.id,
                dayOfWeek: 6,
                startTime: "19:30",
                endTime: "21:10",
                building: "ICEB",
                room: "Sala 202",
                shortLocation: "ICEB · 202"
            )
        )
        store.flush()
    }

    func testCreateUpdateAndToggleAssessment() {
        let store = CampusStore()
        let course = store.createCourse(
            semester: "2026.2",
            departmentId: "comp",
            name: "Engenharia de Software",
            professor: "Prof. Carla",
            workloadHours: 60
        )

        let created = store.createAssessment(
            courseId: course.id,
            title: "Prova 1",
            kind: "Prova",
            dueDate: "2026-10-15",
            dueTime: "10:00"
        )
        XCTAssertFalse(created.completed)

        store.updateAssessment(
            id: created.id,
            title: "Prova 1 Atualizada",
            kind: "Prova",
            dueDate: "2026-10-20",
            dueTime: "14:00"
        )
        let updatedItem = store.assessmentsByDiscipline[course.id]?.first(where: { $0.id == created.id })
        XCTAssertEqual(updatedItem?.title, "Prova 1 Atualizada")
        XCTAssertEqual(updatedItem?.dueDate, "2026-10-20")

        let toggled = store.toggleAssessmentCompleted(assessmentId: created.id)
        XCTAssertEqual(toggled?.completed, true)
        store.flush()
    }

    func testSaveClassCheckInUpdatesAbsencesAndCancellations() throws {
        let store = CampusStore()
        let course = store.createCourse(
            semester: "2026.2",
            departmentId: "phys",
            name: "Física Experimental",
            professor: "Prof. Marcos",
            workloadHours: 60
        )
        let slot = try store.addScheduleSlot(
            courseId: course.id,
            dayOfWeek: 1,
            startTime: "08:00",
            endTime: "09:40",
            building: "ICEB",
            room: "Lab 1",
            shortLocation: "ICEB · Lab 1"
        )
        let agendaItemId = "lecture-\(slot.slotId)@2026-11-16"

        store.saveClassCheckIn(agendaItemId: agendaItemId, status: .absent, colorKey: .physicsAmber)
        let afterAbsent = store.disciplines.first(where: { $0.id == course.id })
        XCTAssertEqual(afterAbsent?.currentAbsences, 1)
        XCTAssertEqual(afterAbsent?.cancelledClasses, 0)

        store.saveClassCheckIn(agendaItemId: agendaItemId, status: .cancelled, colorKey: .physicsAmber)
        let afterCancelled = store.disciplines.first(where: { $0.id == course.id })
        XCTAssertEqual(afterCancelled?.currentAbsences, 0)
        XCTAssertEqual(afterCancelled?.cancelledClasses, 1)

        store.saveClassCheckIn(agendaItemId: agendaItemId, status: .attending, colorKey: .physicsAmber)
        let afterAttending = store.disciplines.first(where: { $0.id == course.id })
        XCTAssertEqual(afterAttending?.currentAbsences, 0)
        XCTAssertEqual(afterAttending?.cancelledClasses, 0)
        store.flush()
    }

    func testPersistenceFlushAndReloadRoundTrip() {
        let store = CampusStore()
        store.completeManualOnboarding(
            fullName: "Estudante Teste UFOP",
            registrationNumber: "24.1.4001",
            courseName: "Ciência da Computação",
            campusName: "Ouro Preto",
            semester: "2026.2"
        )
        store.flush()

        XCTAssertTrue(FileManager.default.fileExists(atPath: CampusStore.encryptedStateFileUrl.path))

        let reloadedStore = CampusStore()
        XCTAssertEqual(reloadedStore.studentProfile.fullName, "Estudante Teste UFOP")
        XCTAssertEqual(reloadedStore.studentProfile.registrationNumber, "24.1.4001")
        XCTAssertTrue(reloadedStore.studentProfile.onboardingCompleted)
    }

    func testExportAndImportEncryptedBackupRoundTrip() throws {
        let store = CampusStore()
        store.completeManualOnboarding(
            fullName: "Maria Oliveira",
            registrationNumber: "23.2.4110",
            courseName: "Sistemas de Informação",
            campusName: "João Monlevade",
            semester: "2026.2"
        )

        let bundle = try store.exportEncryptedBackup(password: "ufop-secret-2026")
        XCTAssertTrue(bundle.hasPrefix(CampusCryptoEngine.backupPrefix))

        XCTAssertThrowsError(try store.importEncryptedBackup(bundle, password: "wrong-password"))

        let targetStore = CampusStore()
        let restoredProfile = try targetStore.importEncryptedBackup(bundle, password: "ufop-secret-2026")
        XCTAssertEqual(restoredProfile.fullName, "Maria Oliveira")
        XCTAssertEqual(restoredProfile.registrationNumber, "23.2.4110")
        XCTAssertEqual(targetStore.studentProfile.courseName, "Sistemas de Informação")
    }

    func testOfficialCalendarEventsSeedCountAndSemesters() {
        let events = CampusStore.officialCalendarEventsSeed()
        XCTAssertEqual(events.count, 69)
        XCTAssertTrue(events.contains(where: { $0.semester == "2026.2" }))
        XCTAssertTrue(events.contains(where: { $0.semester == "2027.1" }))
        XCTAssertTrue(events.contains(where: { $0.semester == "2027.2" }))
    }

    func testAcademicTermBannerActiveAndRecessDates() {
        let store = CampusStore()
        let activeBanner = store.academicTermBanner(for: "2026-10-05")
        XCTAssertFalse(activeBanner.isRecessOrBreak)
        XCTAssertEqual(activeBanner.badge, "PERÍODO LETIVO")

        let recessBanner = store.academicTermBanner(for: "2027-01-15")
        XCTAssertTrue(recessBanner.isRecessOrBreak)
        XCTAssertEqual(recessBanner.badge, "RECESSO")
    }

    func testDepartmentAcronymAndAttendanceIndicatorNormalization() {
        XCTAssertEqual(CampusStore.departmentAcronym(from: "DECOM · Ciência da Computação"), "DECOM")
        XCTAssertEqual(CampusStore.departmentAcronym(from: "DEMAT / Matemática"), "DEMAT")
        XCTAssertEqual(CampusStore.normalizeAttendanceIndicatorStyle("card_border"), "CARD_BORDER")
        XCTAssertEqual(CampusStore.normalizeAttendanceIndicatorStyle("unknown"), "BADGE")
    }
}
