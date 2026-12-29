package br.ufop.campus

import br.ufop.campus.core.ffi.AttendanceStatus
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.ffi.ThemeAndPrefsState
import br.ufop.campus.ui.agenda.AgendaViewModel
import br.ufop.campus.ui.theme.CampusAccessibilitySettings
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicInteger

class AgendaViewModelTest {

    private class CountingAgendaRepository(
        private val delegate: InMemoryCampusRepository
    ) : CampusCoreRepository by delegate {
        val getAgendaDayCalls = AtomicInteger(0)
        val getStudentProfileCalls = AtomicInteger(0)

        override fun getAgendaDay(isoDate: String) =
            delegate.getAgendaDay(isoDate).also { getAgendaDayCalls.incrementAndGet() }

        override fun getStudentProfile(): StudentProfile =
            delegate.getStudentProfile().also { getStudentProfileCalls.incrementAndGet() }
    }

    @Test
    fun init_skipsDuplicateReloadViaDrop1_andRefreshesOnSubsequentMutation() {
        val backing = InMemoryCampusRepository()
        backing.saveStudentProfile(
            StudentProfile(
                fullName = "Ana Silva",
                activeSemester = "2026.2",
                semesterStartDate = "2026-08-24",
                semesterEndDate = "2026-12-23",
                onboardingCompleted = true
            )
        )
        val counting = CountingAgendaRepository(backing)

        val vm = AgendaViewModel(
            repository = counting,
            observerDispatcher = Dispatchers.Unconfined,
            enableWeatherLoop = false
        )

        val profileCallsAfterInit = counting.getStudentProfileCalls.get()
        // init lê getStudentProfile() exatamente 1 vez; com drop(1), refreshDayOverview() não dispara no init
        assertEquals(1, profileCallsAfterInit)
        assertEquals("Ana Silva", vm.uiState.value.studentProfile.fullName)

        // Mutação externa deve disparar coleta de mutationVersion e atualizar o estado
        backing.saveStudentProfile(
            backing.getStudentProfile().copy(fullName = "Ana Paula Silva")
        )
        assertTrue(counting.getStudentProfileCalls.get() > profileCallsAfterInit)
        assertEquals("Ana Paula Silva", vm.uiState.value.studentProfile.fullName)
    }

    @Test
    fun selectDay_andMonthNavigation_updateDisplayedStateAndIndicators() {
        val repo = InMemoryCampusRepository()
        repo.saveStudentProfile(
            StudentProfile(
                fullName = "Bruno Costa",
                activeSemester = "2026.2",
                semesterStartDate = "2026-08-24",
                semesterEndDate = "2026-12-23",
                onboardingCompleted = true
            )
        )
        val vm = AgendaViewModel(
            repository = repo,
            observerDispatcher = Dispatchers.Unconfined,
            enableWeatherLoop = false
        )

        vm.selectDay("2026-09-14")
        assertEquals("2026-09-14", vm.uiState.value.selectedIsoDate)
        assertEquals(YearMonth.of(2026, 9), vm.uiState.value.displayedYearMonth)

        vm.toggleMonthCalendar()
        assertTrue(vm.uiState.value.isMonthCalendarExpanded)

        vm.nextMonth()
        assertEquals(YearMonth.of(2026, 10), vm.uiState.value.displayedYearMonth)

        vm.previousMonth()
        assertEquals(YearMonth.of(2026, 9), vm.uiState.value.displayedYearMonth)

        vm.selectMonthInDisplayedYear(11)
        assertEquals(YearMonth.of(2026, 11), vm.uiState.value.displayedYearMonth)
    }

    @Test
    fun saveClassCheckIn_updatesAbsencesAndBannerForAllStatuses() {
        val repo = InMemoryCampusRepository()
        repo.saveStudentProfile(
            StudentProfile(
                fullName = "Carla Mendes",
                activeSemester = "2026.2",
                semesterStartDate = "2026-08-24",
                semesterEndDate = "2026-12-23",
                onboardingCompleted = true
            )
        )
        val course = repo.createCourse("2026.2", "decom", "Algoritmos", "Prof. João", 60)
        // 2026-08-24 é segunda-feira (dayOfWeek = 1)
        val slot = repo.addScheduleSlot(course.courseId, 1, "08:00", "09:40", "ICEB (III)", "Sala 201", "ICEB-201")

        val vm = AgendaViewModel(
            repository = repo,
            observerDispatcher = Dispatchers.Unconfined,
            enableWeatherLoop = false
        )
        vm.selectDay("2026-08-24")
        vm.openClassCheckIn(slot.slotId)
        assertNotNull(vm.uiState.value.activeCheckIn)

        vm.saveClassCheckIn(slot.slotId, AttendanceStatus.ABSENT)
        assertNull(vm.uiState.value.activeCheckIn)
        assertTrue(vm.uiState.value.statusBannerMessage.orEmpty().contains("falta registrada"))
        assertEquals(2, repo.getDisciplineDetail(course.courseId).summary.currentAbsences)

        vm.saveClassCheckIn(slot.slotId, AttendanceStatus.CANCELLED)
        assertTrue(vm.uiState.value.statusBannerMessage.orEmpty().contains("aula cancelada"))
        assertEquals(0, repo.getDisciplineDetail(course.courseId).summary.currentAbsences)
        assertEquals(1, repo.getDisciplineDetail(course.courseId).summary.cancelledClasses)

        vm.saveClassCheckIn(slot.slotId, AttendanceStatus.ATTENDING)
        assertTrue(vm.uiState.value.statusBannerMessage.orEmpty().contains("presença confirmada"))
    }

    @Test
    fun saveCommitment_validatesTimeRange_createsEditsAndDeletes() {
        val repo = InMemoryCampusRepository()
        repo.saveStudentProfile(
            StudentProfile(
                fullName = "Diego Rocha",
                activeSemester = "2026.2",
                semesterStartDate = "2026-08-24",
                semesterEndDate = "2026-12-23",
                onboardingCompleted = true
            )
        )
        val vm = AgendaViewModel(
            repository = repo,
            observerDispatcher = Dispatchers.Unconfined,
            enableWeatherLoop = false
        )
        vm.selectDay("2026-08-25")

        // Horário inválido (término antes do início) mantém o sheet aberto com erro inline
        vm.openAddCommitmentSheet()
        vm.saveCommitment(
            title = "Reunião inválida",
            description = "Teste",
            commitmentDate = "2026-08-25",
            startTime = "16:00",
            endTime = "14:00",
            location = "ICEB"
        )
        assertTrue("Sheet deve permanecer aberto em erro de validação", vm.uiState.value.isAddCommitmentSheetOpen)
        assertNotNull(vm.uiState.value.commitmentSaveError)
        vm.clearCommitmentSaveError()
        assertNull(vm.uiState.value.commitmentSaveError)

        // Criação válida atualiza lista do dia e weekDaysWithEvents
        vm.saveCommitment(
            title = "Monitoria de Cálculo",
            description = "Sala de estudos",
            commitmentDate = "2026-08-25",
            startTime = "14:00",
            endTime = "15:30",
            location = "ICEB"
        )
        assertFalse(vm.uiState.value.isAddCommitmentSheetOpen)
        assertNull(vm.uiState.value.commitmentSaveError)
        val created = vm.uiState.value.dayOverview.items.firstOrNull { it.title == "Monitoria de Cálculo" }
        assertNotNull(created)
        assertTrue("weekDaysWithEvents deve incluir o dia do compromisso criado", "2026-08-25" in vm.uiState.value.weekDaysWithEvents)

        // Erro em modo edição preserva sheet aberto e editingCommitment
        vm.openEditCommitmentSheet(created!!)
        vm.saveCommitment(
            title = "Monitoria com horário inválido",
            description = "Biblioteca",
            commitmentDate = "2026-08-25",
            startTime = "18:00",
            endTime = "17:00",
            location = "Biblioteca"
        )
        assertTrue("Sheet de edição deve permanecer aberto em falha", vm.uiState.value.isAddCommitmentSheetOpen)
        assertEquals("editingCommitment não deve ser zerado em falha", created.id, vm.uiState.value.editingCommitment?.id)
        assertNotNull(vm.uiState.value.commitmentSaveError)

        // Edição válida
        vm.saveCommitment(
            title = "Monitoria de Cálculo II",
            description = "Biblioteca",
            commitmentDate = "2026-08-25",
            startTime = "15:00",
            endTime = "16:30",
            location = "Biblioteca"
        )
        assertFalse(vm.uiState.value.isAddCommitmentSheetOpen)
        assertNull(vm.uiState.value.editingCommitment)
        val edited = vm.uiState.value.dayOverview.items.firstOrNull { it.id == created.id }
        assertEquals("Monitoria de Cálculo II", edited?.title)

        // Exclusão atualiza lista e remove o dia vazio de weekDaysWithEvents
        vm.deleteCommitment(created.id, "Monitoria de Cálculo II")
        assertFalse(vm.uiState.value.dayOverview.items.any { it.id == created.id })
        assertFalse("weekDaysWithEvents deve remover o dia quando não restam eventos", "2026-08-25" in vm.uiState.value.weekDaysWithEvents)
    }

    @Test
    fun saveEditedClassDetails_refreshesWeekDaysWithEventsAndMonthIndicatorsWhenWeekdayChanges() {
        val repo = InMemoryCampusRepository()
        repo.saveStudentProfile(
            StudentProfile(
                fullName = "Elena Torres",
                activeSemester = "2026.2",
                semesterStartDate = "2026-08-24",
                semesterEndDate = "2026-12-23",
                onboardingCompleted = true
            )
        )
        val course = repo.createCourse("2026.2", "decom", "Estruturas de Dados", "Prof. Lucas", 60)
        // 2026-08-25 é terça (dayOfWeek = 2); 2026-08-26 é quarta (dayOfWeek = 3)
        val slot = repo.addScheduleSlot(course.courseId, 2, "08:00", "09:40", "ICEB", "Sala 101", "ICEB-101")

        val vm = AgendaViewModel(
            repository = repo,
            observerDispatcher = Dispatchers.Unconfined,
            enableWeatherLoop = false
        )
        vm.selectDay("2026-08-25")
        assertTrue("2026-08-25" in vm.uiState.value.weekDaysWithEvents)
        assertFalse("2026-08-26" in vm.uiState.value.weekDaysWithEvents)
        assertTrue(vm.uiState.value.monthIndicators[25]?.hasClasses == true)
        assertFalse(vm.uiState.value.monthIndicators[26]?.hasClasses == true)

        val saved = vm.saveEditedClassDetails(
            courseId = course.courseId,
            slotId = slot.slotId,
            courseName = "Estruturas de Dados",
            professor = "Prof. Lucas",
            departmentId = "decom",
            workloadHours = 60,
            dayOfWeek = 3,
            startTime = "10:00",
            endTime = "11:40",
            building = "ICEB",
            room = "Sala 205"
        )
        assertTrue(saved)
        assertFalse("Terça sem aulas deve sair de weekDaysWithEvents", "2026-08-25" in vm.uiState.value.weekDaysWithEvents)
        assertTrue("Quarta com aula movida deve entrar em weekDaysWithEvents", "2026-08-26" in vm.uiState.value.weekDaysWithEvents)
        assertFalse("Indicador mensal de terça deve atualizar", vm.uiState.value.monthIndicators[25]?.hasClasses == true)
        assertTrue("Indicador mensal de quarta deve atualizar", vm.uiState.value.monthIndicators[26]?.hasClasses == true)
    }

    @Test
    fun refreshDayOverview_updatesActiveCheckInSlotOnExternalMutation() {
        val repo = InMemoryCampusRepository()
        repo.saveStudentProfile(
            StudentProfile(
                fullName = "Felipe Lima",
                activeSemester = "2026.2",
                semesterStartDate = "2026-08-24",
                semesterEndDate = "2026-12-23",
                onboardingCompleted = true
            )
        )
        val course = repo.createCourse("2026.2", "decom", "Redes", "Prof. André", 60)
        val slot = repo.addScheduleSlot(course.courseId, 2, "08:00", "09:40", "ICEB", "Sala 104", "ICEB-104")

        val vm = AgendaViewModel(
            repository = repo,
            observerDispatcher = Dispatchers.Unconfined,
            enableWeatherLoop = false
        )
        vm.selectDay("2026-08-25")
        vm.openClassCheckIn(slot.slotId)
        assertEquals("Sala 104", vm.uiState.value.activeCheckInSlot?.room)

        // Mutação externa no horário enquanto o sheet de check-in está aberto
        repo.updateScheduleSlot(
            slotId = slot.slotId,
            dayOfWeek = 2,
            startTime = "10:00",
            endTime = "11:40",
            building = "ICEB",
            room = "Sala 309",
            shortLocation = "ICEB-309"
        )
        assertEquals("Sala 309", vm.uiState.value.activeCheckInSlot?.room)
        assertEquals("10:00", vm.uiState.value.activeCheckInSlot?.startTime)
    }

    @Test
    fun themeAndPrefsState_doesNotChangeOnAcademicMutations_butChangesOnVisualPrefs() {
        val repo = InMemoryCampusRepository()
        val initial: ThemeAndPrefsState = repo.themeAndPrefsState.value

        // Mutações acadêmicas comuns não devem alterar ThemeAndPrefsState
        val course = repo.createCourse("2026.2", "decom", "Sistemas Operacionais", "Prof. Marcos", 60)
        val slot = repo.addScheduleSlot(course.courseId, 2, "10:00", "11:40", "ICEB", "105", "ICEB-105")
        repo.saveClassCheckIn(slot.slotId, "2026-08-25", AttendanceStatus.ABSENT, null)
        repo.createCommitment("Estudo", "Grupo", "2026-08-25", "14:00", "15:00", "ICEB")
        repo.createAssessment(course.courseId, "Prova 1", "Prova", "2026-09-20", "10:00")
        assertEquals(initial, repo.themeAndPrefsState.value)

        // Alterações de tema, cor, acessibilidade e indicador devem atualizar ThemeAndPrefsState
        repo.setDarkThemePreference("DARK")
        assertEquals("DARK", repo.themeAndPrefsState.value.darkThemePreference)

        repo.setAccentColorPreference("BLUE")
        assertEquals("BLUE", repo.themeAndPrefsState.value.accentColorPreference)

        repo.setAttendanceIndicatorStyle("CARD_BORDER")
        assertEquals("CARD_BORDER", repo.themeAndPrefsState.value.attendanceIndicatorStyle)

        val customA11y = CampusAccessibilitySettings(highContrastMode = true, reduceMotion = true)
        repo.setAccessibilitySettings(customA11y)
        assertEquals(customA11y, repo.themeAndPrefsState.value.accessibilitySettings)

        repo.setGuidedTourCompleted(true)
        assertTrue(repo.themeAndPrefsState.value.guidedTourCompleted)
    }

    @Test
    fun saveClassCheckIn_andDismiss_neverReopenSheetAfterConcurrentMutation() {
        val repo = InMemoryCampusRepository()
        val course = repo.createCourse("2026.2", "decom", "Cálculo III", "Prof. Ana", 60)
        // 2026-08-25 é terça-feira (dayOfWeek = 2)
        val slot = repo.addScheduleSlot(course.courseId, 2, "08:00", "09:40", "ICEB", "201", "ICEB-201")
        val vm = AgendaViewModel(
            repository = repo,
            observerDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
            enableWeatherLoop = false
        )
        vm.selectDay("2026-08-25")

        // 1. Abrir check-in e salvar falta -> sheet fecha e não pode reabrir com mutação externa
        vm.openClassCheckIn(slot.slotId)
        assertNotNull(vm.uiState.value.activeCheckIn)
        vm.saveClassCheckIn(slot.slotId, AttendanceStatus.ABSENT)
        assertNull("Check-in deve permanecer fechado após salvar", vm.uiState.value.activeCheckIn)

        // Dispara mutação externa no repositório para acionar refreshDayOverview()
        repo.createCommitment("Evento paralelo", "", "2026-08-25", "14:00", "15:00", "ICEB")
        assertNull("Check-in não deve reabrir após mutação externa", vm.uiState.value.activeCheckIn)

        // 2. Abrir check-in e fechar pelo botão X -> não pode reabrir com mutação externa
        vm.openClassCheckIn(slot.slotId)
        assertNotNull(vm.uiState.value.activeCheckIn)
        vm.dismissClassCheckIn()
        assertNull(vm.uiState.value.activeCheckIn)

        repo.createCommitment("Outro evento", "", "2026-08-25", "16:00", "17:00", "ICEB")
        assertNull("Check-in fechado pelo X não deve reabrir", vm.uiState.value.activeCheckIn)
    }

    @Test
    fun examDay_unifiesCourseSlotsIntoSingleCard_andSubstitutivaDoesNotCountAbsence() {
        val repo = InMemoryCampusRepository()
        val course = repo.createCourse("2026.2", "decom", "Física II", "Prof. Bruno", 60)
        // 2026-08-25 é terça-feira (dayOfWeek = 2): dois horários na mesma matéria
        val slot1 = repo.addScheduleSlot(course.courseId, 2, "08:00", "09:40", "ICEB", "102", "ICEB-102")
        val slot2 = repo.addScheduleSlot(course.courseId, 2, "09:50", "11:30", "ICEB", "102", "ICEB-102")

        // Sem prova: devem aparecer 2 cards separados
        val normalDay = repo.getAgendaDay("2026-08-25")
        val normalCourseCards = normalDay.items.filter { it.courseId == course.courseId }
        assertEquals(2, normalCourseCards.size)
        assertNull(normalCourseCards.first().examTitle)

        // Cadastra Prova 1 para 2026-08-25
        repo.createAssessment(course.courseId, "Prova 1", "Prova", "2026-08-25", "08:00")

        // Com prova: os 2 horários da disciplina são unificados em 1 único card (08:00–11:30)
        val examDay = repo.getAgendaDay("2026-08-25")
        val examCourseCards = examDay.items.filter { it.courseId == course.courseId }
        assertEquals(1, examCourseCards.size)
        val unifiedCard = examCourseCards.first()
        assertEquals("08:00", unifiedCard.startTime)
        assertEquals("11:30", unifiedCard.endTime)
        assertEquals(listOf(slot1.slotId, slot2.slotId), unifiedCard.mergedSlotIds)
        assertNotNull(unifiedCard.examTitle)

        // Escolher Substitutiva (AttendanceStatus.ABSENT em dia de prova) NÃO soma falta
        val vm = AgendaViewModel(
            repository = repo,
            observerDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
            enableWeatherLoop = false
        )
        vm.selectDay("2026-08-25")
        vm.openClassCheckIn(unifiedCard.slotId!!)
        assertNotNull(vm.uiState.value.activeCheckIn?.examTitle)
        vm.saveClassCheckIn(unifiedCard.slotId!!, AttendanceStatus.ABSENT)
        assertNull(vm.uiState.value.activeCheckIn)

        val summaryAfterExamSkip = repo.getDisciplineDetail(course.courseId).summary
        assertEquals("Substitutiva em dia de prova não deve somar falta", 0, summaryAfterExamSkip.currentAbsences)
        assertTrue(vm.uiState.value.statusBannerMessage.orEmpty().contains("substitutiva", ignoreCase = true))

        // Já em um dia normal (terça seguinte, 2026-09-01, sem prova), faltar soma falta normalmente
        repo.saveClassCheckIn(slot1.slotId, "2026-09-01", AttendanceStatus.ABSENT, null)
        val summaryAfterNormalAbsence = repo.getDisciplineDetail(course.courseId).summary
        assertTrue("Falta em dia comum deve somar falta", summaryAfterNormalAbsence.currentAbsences > 0)
    }
}
