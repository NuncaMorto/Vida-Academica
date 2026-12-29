package br.ufop.campus.core.agenda

import br.ufop.campus.core.ffi.AcademicCalendarEvent
import br.ufop.campus.core.ffi.DemoSeedBootstrap
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.notifications.CampusNotificationScheduler
import br.ufop.campus.ui.agenda.resolveAcademicTermBannerCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AcademicTermStatusTest {

    private val profile2026_2 = StudentProfile(
        fullName = "Estudante Teste",
        registrationNumber = "24.2.1000",
        courseName = "Ciência da Computação",
        campusName = "Ouro Preto",
        activeSemester = "2026.2",
        semesterStartDate = "2026-08-24",
        semesterEndDate = "2026-12-23"
    )

    private val events2026_2 = listOf(
        AcademicCalendarEvent(
            id = "e_start",
            semester = "2026.2",
            eventDate = "2026-08-24",
            dayNumber = "24",
            monthShort = "AGO",
            title = "Início das Aulas e do Período Letivo 2026.2",
            category = "Semestre"
        ),
        AcademicCalendarEvent(
            id = "e_recesso_range",
            semester = "2026.2",
            eventDate = "2026-10-28",
            dayNumber = "28",
            monthShort = "OUT",
            title = "Recesso Acadêmico e Dia do Servidor Público (28/10 a 01/11)",
            category = "Recesso"
        ),
        AcademicCalendarEvent(
            id = "e_feriado_jm",
            semester = "2026.2",
            eventDate = "2026-09-15",
            dayNumber = "15",
            monthShort = "SET",
            title = "Feriado Municipal em João Monlevade e Ipatinga (sem aulas nesses campi)",
            category = "Feriado"
        ),
        AcademicCalendarEvent(
            id = "e_exames",
            semester = "2026.2",
            eventDate = "2026-12-17",
            dayNumber = "17",
            monthShort = "DEZ",
            title = "Período de Exames Especiais (17 a 23/12)",
            category = "Avaliação"
        )
    )

    private val events2027_1 = listOf(
        AcademicCalendarEvent(
            id = "e_start_2027_1",
            semester = "2027.1",
            eventDate = "2027-02-22",
            dayNumber = "22",
            monthShort = "FEV",
            title = "Início das Aulas e do Período Letivo 2027.1 (3º Atestado)",
            category = "Semestre"
        )
    )

    @Test
    fun resolvesRegularInTermFinalsStretchSpecialExamsAndVacation() {
        val inTerm = resolveAcademicTermStatus(
            date = LocalDate.of(2026, 10, 15),
            profile = profile2026_2,
            calendarEvents = events2026_2,
            nextSemesterEvents = events2027_1
        )
        assertEquals(AcademicTermPhase.IN_TERM, inTerm.phase)
        assertFalse(inTerm.shouldSuppressRegularClasses)

        val finalsStretch = resolveAcademicTermStatus(
            date = LocalDate.of(2026, 12, 10),
            profile = profile2026_2,
            calendarEvents = events2026_2,
            nextSemesterEvents = events2027_1
        )
        assertEquals(AcademicTermPhase.FINALS_STRETCH, finalsStretch.phase)
        assertEquals(6, finalsStretch.daysRemainingInTerm)
        assertFalse(finalsStretch.shouldSuppressRegularClasses)

        val specialExams = resolveAcademicTermStatus(
            date = LocalDate.of(2026, 12, 18),
            profile = profile2026_2,
            calendarEvents = events2026_2,
            nextSemesterEvents = events2027_1
        )
        assertEquals(AcademicTermPhase.SPECIAL_EXAMS, specialExams.phase)
        assertTrue(specialExams.shouldSuppressRegularClasses)

        val vacation = resolveAcademicTermStatus(
            date = LocalDate.of(2027, 1, 10),
            profile = profile2026_2,
            calendarEvents = events2026_2,
            nextSemesterEvents = events2027_1
        )
        assertEquals(AcademicTermPhase.VACATION_AFTER_TERM, vacation.phase)
        assertTrue(vacation.shouldSuppressRegularClasses)
        assertEquals("2027.1", vacation.nextSemesterLabel)
        assertEquals("2027-02-22", vacation.nextSemesterStartIso)
        assertEquals(43, vacation.daysUntilNextSemester)

        val preTerm = resolveAcademicTermStatus(
            date = LocalDate.of(2026, 8, 10),
            profile = profile2026_2,
            calendarEvents = events2026_2,
            nextSemesterEvents = events2027_1
        )
        assertEquals(AcademicTermPhase.PRE_TERM_BREAK, preTerm.phase)
        assertTrue(preTerm.shouldSuppressRegularClasses)
        assertEquals(14, preTerm.daysUntilNextSemester)
    }

    @Test
    fun respectsMultiDayRecessAndMunicipalHolidayCampusScope() {
        val midRecess = resolveAcademicTermStatus(
            date = LocalDate.of(2026, 10, 30),
            profile = profile2026_2,
            calendarEvents = events2026_2
        )
        assertEquals(AcademicTermPhase.HOLIDAY_OR_RECESS, midRecess.phase)
        assertTrue(midRecess.shouldSuppressRegularClasses)

        // Feriado municipal de João Monlevade não suspende aulas em Ouro Preto
        val opDay = resolveAcademicTermStatus(
            date = LocalDate.of(2026, 9, 15),
            profile = profile2026_2,
            calendarEvents = events2026_2
        )
        assertEquals(AcademicTermPhase.IN_TERM, opDay.phase)
        assertFalse(opDay.shouldSuppressRegularClasses)

        val jmDay = resolveAcademicTermStatus(
            date = LocalDate.of(2026, 9, 15),
            profile = profile2026_2.copy(campusName = "João Monlevade"),
            calendarEvents = events2026_2
        )
        assertEquals(AcademicTermPhase.HOLIDAY_OR_RECESS, jmDay.phase)
        assertTrue(jmDay.shouldSuppressRegularClasses)
    }

    @Test
    fun repositorySuppressesRegularClassesOnVacationAndSpecialExamsButKeepsPersonalCommitments() {
        val repo = InMemoryCampusRepository()
        val deptId = repo.listDepartments().first().id
        val course = repo.createCourse(
            semester = "2026.2",
            departmentId = deptId,
            name = "BCC202 - Estrutura de Dados I",
            professor = "Prof. Teste",
            workloadHours = 60
        )
        repo.addScheduleSlot(
            courseId = course.courseId,
            dayOfWeek = 1,
            startTime = "08:00",
            endTime = "09:40",
            building = "ICEB",
            room = "Sala H104",
            shortLocation = "ICEB-H104"
        )
        repo.addScheduleSlot(
            courseId = course.courseId,
            dayOfWeek = 5,
            startTime = "08:00",
            endTime = "09:40",
            building = "ICEB",
            room = "Sala H104",
            shortLocation = "ICEB-H104"
        )

        // Dia letivo regular (segunda-feira em 2026.2) tem aulas
        val regularMonday = repo.getAgendaDay("2026-08-24")
        assertTrue(regularMonday.classesCount > 0)

        // Cria compromisso pessoal (IC) nas férias e durante exames especiais
        repo.createCommitment(
            title = "Reunião de IC",
            description = "Laboratório de Pesquisa",
            commitmentDate = "2027-01-11",
            startTime = "14:00",
            endTime = "15:30",
            location = "ICEB"
        )
        val vacationMonday = repo.getAgendaDay("2027-01-11")
        assertEquals(0, vacationMonday.classesCount)
        assertEquals(1, vacationMonday.commitmentsCount)
        assertTrue(vacationMonday.items.any { it.title == "Reunião de IC" })

        val specialExamFriday = repo.getAgendaDay("2026-12-18")
        assertEquals(0, specialExamFriday.classesCount)

        // Notificações de aula são suprimidas nas férias
        val planningInput = CampusNotificationScheduler.extractPlanningInput(
            repository = repo,
            today = LocalDate.of(2027, 1, 11),
            horizonDays = 3
        )
        val mondaySlots = planningInput.slots.filter { it.dayOfWeek == 1 }
        assertTrue(mondaySlots.isNotEmpty())
        assertTrue(
            mondaySlots.all { slot ->
                "${slot.slotId}@2027-01-11" in planningInput.cancelledSlotDateKeys
            }
        )
    }

    @Test
    fun bannerCopyHighlightsVacationReturnDateAndDemoSeedPopulatesTranscript() {
        val vacation = resolveAcademicTermStatus(
            date = LocalDate.of(2026, 12, 24),
            profile = profile2026_2,
            calendarEvents = events2026_2,
            nextSemesterEvents = events2027_1
        )
        val copy = requireNotNull(resolveAcademicTermBannerCopy(vacation))
        assertEquals("FÉRIAS", copy.badge)
        assertEquals("Semestre 2026.2 encerrado. Boas férias!", copy.title)
        assertFalse(copy.title.contains("\n"))
        assertTrue(copy.subtitle.contains("22/02/2027"))
        assertTrue(copy.subtitle.contains("2027.1"))
        assertTrue(copy.subtitle.contains("Seus compromissos seguem ativos."))
        assertFalse(copy.subtitle.contains("\n"))

        val demoRepo = InMemoryCampusRepository()
        DemoSeedBootstrap.seedDemoShowcase(demoRepo, today = LocalDate.of(2026, 12, 22))
        val cre = demoRepo.getAcademicCreReport()
        assertEquals(5, cre.totalApproved)
        assertTrue(cre.overallCre > 8.0)
        assertEquals("2026-12-23", demoRepo.getStudentProfile().semesterEndDate)
    }
}
