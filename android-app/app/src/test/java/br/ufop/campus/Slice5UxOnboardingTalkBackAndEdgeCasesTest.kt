package br.ufop.campus

import android.os.Build
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.ffi.parseDueDateParts
import br.ufop.campus.core.ffi.resolveYearFromSemesterLabel
import br.ufop.campus.core.notifications.CampusNotificationScheduler
import br.ufop.campus.core.security.AppLockManager
import br.ufop.campus.core.storage.GradeExportStorage
import br.ufop.campus.core.transit.BusDaySchedule
import br.ufop.campus.core.transit.BusDayType
import br.ufop.campus.core.transit.BusDeparture
import br.ufop.campus.core.transit.BusDirectionSchedule
import br.ufop.campus.core.transit.BusLine
import br.ufop.campus.core.update.AppUpdateManager
import br.ufop.campus.core.update.AppUpdateReleaseInfo
import br.ufop.campus.core.update.AppUpdateUiState
import br.ufop.campus.ui.agenda.AgendaViewModel
import br.ufop.campus.ui.components.formatDatePickerHeadlinePtBr
import br.ufop.campus.ui.components.isoDateToUtcMillis
import br.ufop.campus.ui.curriculum.formatLegacyReferencesCountPtBr
import br.ufop.campus.ui.curriculum.formatWeeklyHoursPtBr
import br.ufop.campus.ui.map.resolveInitialBusDirectionIndex
import br.ufop.campus.ui.profile.buildAccessibilitySwitchContentDescription
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class Slice5UxOnboardingTalkBackAndEdgeCasesTest {

    @After
    fun tearDown() {
        AppUpdateManager.setStateForTest(AppUpdateUiState.Idle, dialogOpen = false)
    }

    // ── BUG-23: Atomicidade / rollback em AgendaViewModel.saveEditedClassDetails ────────────────

    @Test
    fun saveEditedClassDetails_whenSlotConflicts_doesNotPersistCourseChanges() {
        val repo = InMemoryCampusRepository()
        repo.saveStudentProfile(
            StudentProfile(
                fullName = "Aluno QA",
                activeSemester = "2026.2",
                semesterStartDate = "2026-08-24",
                semesterEndDate = "2026-12-23",
                onboardingCompleted = true
            )
        )
        val courseA = repo.createCourse("2026.2", "decom", "Algoritmos I", "Prof. Original", 60)
        val slotA = repo.addScheduleSlot(courseA.courseId, 1, "08:00", "09:40", "ICEB", "Sala 101", "ICEB · 101")

        val courseB = repo.createCourse("2026.2", "demat", "Cálculo I", "Prof. Outro", 90)
        repo.addScheduleSlot(courseB.courseId, 1, "10:00", "11:40", "ICEB", "Sala 202", "ICEB · 202")

        val vm = AgendaViewModel(
            repository = repo,
            observerDispatcher = Dispatchers.Unconfined,
            enableWeatherLoop = false
        )
        vm.selectDay("2026-08-24")

        // Tenta mover slotA para colidir com courseB (10:00-11:40) enquanto altera nome/professor/CH
        val saved = vm.saveEditedClassDetails(
            courseId = courseA.courseId,
            slotId = slotA.slotId,
            courseName = "Nome Que Não Deve Persistir",
            professor = "Prof. Incorreto",
            departmentId = "demat",
            workloadHours = 90,
            dayOfWeek = 1,
            startTime = "10:15",
            endTime = "11:30",
            building = "EM",
            room = "Sala 305"
        )

        assertFalse("Edição com conflito de horário deve retornar false", saved)
        assertNotNull("Erro deve ser reportado no checkInEditError", vm.uiState.value.checkInEditError)

        val detailAfter = repo.getDisciplineDetail(courseA.courseId)
        assertEquals("Algoritmos I", detailAfter.summary.name)
        assertEquals("Prof. Original", detailAfter.professor)
        assertEquals("decom", detailAfter.summary.departmentId)
        assertEquals(60, detailAfter.summary.workloadHours)

        val slotAfter = repo.listCourseSlots(courseA.courseId).single { it.slotId == slotA.slotId }
        assertEquals("08:00", slotAfter.startTime)
        assertEquals("09:40", slotAfter.endTime)
        assertEquals("ICEB", slotAfter.building)
    }

    @Test
    fun saveEditedClassDetails_whenCourseUpdateFails_rollsBackScheduleSlot() {
        val backing = InMemoryCampusRepository()
        backing.saveStudentProfile(
            StudentProfile(
                fullName = "Aluno Rollback",
                activeSemester = "2026.2",
                semesterStartDate = "2026-08-24",
                semesterEndDate = "2026-12-23",
                onboardingCompleted = true
            )
        )
        val course = backing.createCourse("2026.2", "decom", "Estruturas de Dados", "Prof. Ana", 60)
        val slot = backing.addScheduleSlot(course.courseId, 2, "08:00", "09:40", "ICEB", "Sala 104", "ICEB · 104")

        val failingCourseRepo = object : CampusCoreRepository by backing {
            override fun updateCourse(
                courseId: String,
                name: String,
                professor: String,
                departmentId: String,
                workloadHours: Int
            ): DisciplineSummaryCard {
                throw IllegalStateException("Falha simulada ao gravar disciplina")
            }
        }

        val vm = AgendaViewModel(
            repository = failingCourseRepo,
            observerDispatcher = Dispatchers.Unconfined,
            enableWeatherLoop = false
        )
        vm.selectDay("2026-08-25")

        val saved = vm.saveEditedClassDetails(
            courseId = course.courseId,
            slotId = slot.slotId,
            courseName = "Estruturas II",
            professor = "Prof. Novo",
            departmentId = "decom",
            workloadHours = 60,
            dayOfWeek = 2,
            startTime = "13:30",
            endTime = "15:10",
            building = "EM",
            room = "Sala 208"
        )

        assertFalse(saved)
        assertTrue(vm.uiState.value.checkInEditError.orEmpty().contains("Falha simulada"))

        val slotAfter = backing.listCourseSlots(course.courseId).single { it.slotId == slot.slotId }
        assertEquals("08:00", slotAfter.startTime)
        assertEquals("09:40", slotAfter.endTime)
        assertEquals("ICEB", slotAfter.building)
        assertEquals("Sala 104", slotAfter.room)
    }

    // ── BUG-25: Fallback de biometria na API 28 ─────────────────────────────────────────────────

    @Test
    fun legacyApi28BiometricAvailability_returnsFalseOnSecurityExceptionAndHardwareErrors() {
        assertFalse(
            "SecurityException na consulta legada de biometria deve retornar false",
            AppLockManager.evaluateLegacyApi28BiometricAvailability(hasBiometricFeature = true) {
                throw SecurityException("Missing USE_FINGERPRINT permission")
            }
        )
        assertFalse(
            "Erro inesperado de hardware deve retornar false",
            AppLockManager.evaluateLegacyApi28BiometricAvailability(hasBiometricFeature = true) {
                throw IllegalStateException("Hardware unavailable")
            }
        )
        assertFalse(
            "Dispositivo sem feature biométrica deve retornar false",
            AppLockManager.evaluateLegacyApi28BiometricAvailability(hasBiometricFeature = false) {
                true
            }
        )
        assertFalse(
            "Hardware sem digitais cadastradas deve retornar false",
            AppLockManager.evaluateLegacyApi28BiometricAvailability(hasBiometricFeature = true) {
                false
            }
        )
        assertTrue(
            "Hardware presente e com biometria cadastrada deve retornar true",
            AppLockManager.evaluateLegacyApi28BiometricAvailability(hasBiometricFeature = true) {
                true
            }
        )
    }

    // ── BUG-27: AppUpdateManager em background (STATUS_PENDING_USER_ACTION) ─────────────────────

    @Test
    fun appUpdateManager_deferPendingUserActionInBackground_transitionsToReadyToInstall() {
        val sampleInfo = AppUpdateReleaseInfo(
            tagName = "v1.9.36",
            versionName = "1.9.36",
            versionCode = 53,
            title = "Vida Acadêmica v1.9.36",
            releaseNotes = "Correções de estabilidade",
            publishedAt = "2026-12-22T20:00:00Z",
            htmlUrl = "https://github.com/NuncaMorto/Vida-Academica/releases/tag/v1.9.36",
            apkName = "Vida-Academica-v1.9.36.apk",
            apkDownloadUrl = "https://github.com/NuncaMorto/Vida-Academica/releases/download/v1.9.36/Vida-Academica-v1.9.36.apk",
            apkSizeBytes = 24_000_000L,
            expectedSha256 = null,
            checksumAssetUrl = null,
            isPrerelease = true
        )

        AppUpdateManager.setStateForTest(AppUpdateUiState.Installing(sampleInfo), dialogOpen = false)
        assertTrue(AppUpdateManager.state.value is AppUpdateUiState.Installing)

        AppUpdateManager.deferPendingUserActionForBackground(
            currentInfo = sampleInfo,
            pendingApkPath = "/cache/app_updates/Vida-Academica-v1.9.36.apk",
            confirmIntent = null
        )

        val nextState = AppUpdateManager.state.value
        assertTrue("Não deve permanecer preso em Installing", nextState is AppUpdateUiState.ReadyToInstall)
        val ready = nextState as AppUpdateUiState.ReadyToInstall
        assertEquals(sampleInfo, ready.info)
        assertEquals("/cache/app_updates/Vida-Academica-v1.9.36.apk", ready.apkFilePath)
        assertFalse("installerOpened deve ser false para reabrir no onActivityResumed", ready.installerOpened)
        assertTrue(AppUpdateManager.isDialogOpen.value)
        assertFalse(AppUpdateManager.hasDeferredConfirmIntentForTest())
        assertNull(AppUpdateManager.consumeDeferredConfirmIntentForTest())
    }

    // ── BUG-36: parseDueDateParts com defaultYear dinâmico & extensão .ufopbackup ───────────────

    @Test
    fun parseDueDateParts_usesDynamicDefaultYearAndSupportsAllMonths() {
        val (iso2027, day1, month1) = parseDueDateParts("15/04", defaultYear = 2027)
        assertEquals("2027-04-15", iso2027)
        assertEquals("15", day1)
        assertEquals("ABR", month1)

        val (isoWord, day2, month2) = parseDueDateParts("09 MAI", defaultYear = 2028)
        assertEquals("2028-05-09", isoWord)
        assertEquals("09", day2)
        assertEquals("MAI", month2)

        val (isoExplicitYear, day3, month3) = parseDueDateParts("22/08/2029", defaultYear = 2027)
        assertEquals("2029-08-22", isoExplicitYear)
        assertEquals("22", day3)
        assertEquals("AGO", month3)

        val (isoFallback, _, _) = parseDueDateParts("invalido", defaultYear = 2027)
        assertEquals("2027-11-28", isoFallback)

        assertEquals(2027, resolveYearFromSemesterLabel("2027.1", fallbackYear = 2026))

        // createAssessment herda o ano do semestre da disciplina (ex.: 2027.1)
        val repo = InMemoryCampusRepository()
        val course2027 = repo.createCourse("2027.1", "decom", "Compiladores", "Prof. Silva", 60)
        val assessment = repo.createAssessment(course2027.courseId, "Prova 1", "Prova", "14/05", "10:00")
        assertEquals("2027-05-14", assessment.dueDate)
        assertEquals("14", assessment.dayNumber)
        assertEquals("MAI", assessment.monthShort)
    }

    @Test
    fun gradeExportStorage_usesUfopbackupExtensionConsistently() {
        assertTrue(
            "Fallback filename deve usar extensão .ufopbackup",
            GradeExportStorage.DEFAULT_BACKUP_FALLBACK_FILENAME.endsWith(".ufopbackup")
        )
        assertFalse(
            GradeExportStorage.DEFAULT_BACKUP_FALLBACK_FILENAME.endsWith(".ufopbak")
        )
    }

    // ── BUG-30, BUG-33, BUG-36: TalkBack, DatePicker PT-BR, Pluralização e Ônibus ───────────────

    @Test
    fun talkBackAndCopyHelpers_avoidDoublePeriodsAndUseCorrectPtBrPluralization() {
        val descOff = buildAccessibilitySwitchContentDescription(
            title = "Alto contraste WCAG",
            subtitle = "Reforça bordas nítidas e contraste preto/branco para proporção de até 7:1.",
            checked = false
        )
        assertFalse("Descrição TalkBack não pode conter '..'", descOff.contains(".."))
        assertEquals(
            "Alto contraste WCAG. Reforça bordas nítidas e contraste preto/branco para proporção de até 7:1. Desativado.",
            descOff
        )

        assertEquals("1 teórica · 1 prática/sem.", formatWeeklyHoursPtBr(1, 1))
        assertEquals("2 teóricas · 1 prática/sem.", formatWeeklyHoursPtBr(2, 1))
        assertEquals("4 teóricas · 2 práticas/sem.", formatWeeklyHoursPtBr(4, 2))

        assertEquals("1 referência oficial para consulta", formatLegacyReferencesCountPtBr(1))
        assertEquals("3 referências oficiais para consulta", formatLegacyReferencesCountPtBr(3))
    }

    @Test
    fun datePickerHeadlinePtBr_formatsInPortugueseRegardlessOfDeviceLocale() {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val millis = isoDateToUtcMillis("2026-12-16")
            assertEquals("16 de dez. de 2026", formatDatePickerHeadlinePtBr(millis))
            assertEquals("Selecione uma data", formatDatePickerHeadlinePtBr(null))
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    @Test
    fun busLineDetailInitialDirection_matchesCardPreviewDirection() {
        val dirRodoviariaToBauxita = BusDirectionSchedule(
            id = "rod_baux",
            origin = "Rodoviária",
            destination = "Bauxita",
            label = "Rodoviária → Bauxita",
            stops = emptyList(),
            departures = listOf(BusDeparture("12:00"))
        )
        val dirBauxitaToRodoviaria = BusDirectionSchedule(
            id = "baux_rod",
            origin = "Bauxita",
            destination = "Rodoviária",
            label = "Bauxita → Rodoviária",
            stops = emptyList(),
            departures = listOf(BusDeparture("11:20"))
        )
        val line = BusLine(
            id = "linha_01",
            code = "01",
            name = "Bauxita / Rodoviária",
            operatorId = "rota_real",
            operatorName = "Rota Real",
            category = "urbana_op",
            sourceUrl = "",
            campusHighlight = true,
            notices = emptyList(),
            dayGroups = mapOf(
                BusDayType.WEEKDAY to BusDaySchedule(
                    available = true,
                    unavailableNotice = null,
                    directions = listOf(dirRodoviariaToBauxita, dirBauxitaToRodoviaria)
                )
            )
        )

        // Às 11:00, o card exibe "Bauxita → Rodoviária (11:20)" (índice 1) e o detalhe deve abrir no índice 1
        val idx = resolveInitialBusDirectionIndex(
            line = line,
            dayType = BusDayType.WEEKDAY,
            nowMinutes = 11 * 60
        )
        assertEquals(1, idx)
    }

    // ── BUG-37: Higiene de segurança (sem PIN hardcoded) e política de alarmes ──────────────────

    @Test
    fun unlockAdminMode_rejectsHardcodedLegacyPinsAndRequiresConfiguredPin() {
        val unconfiguredRepo = InMemoryCampusRepository(configuredAdminPin = "")
        assertFalse(unconfiguredRepo.unlockAdminMode(""))
        assertFalse(unconfiguredRepo.unlockAdminMode("UFOP2026"))
        assertFalse(unconfiguredRepo.unlockAdminMode("2421165"))
        assertFalse(unconfiguredRepo.isAdminUnlocked())

        val configuredRepo = InMemoryCampusRepository(configuredAdminPin = "LOCAL-SECRET-99")
        assertFalse(configuredRepo.unlockAdminMode("UFOP2026"))
        assertFalse(configuredRepo.unlockAdminMode("2421165"))
        assertTrue(configuredRepo.unlockAdminMode("LOCAL-SECRET-99"))
        assertTrue(configuredRepo.isAdminUnlocked())
    }

    @Test
    fun notificationScheduler_fallsBackToInexactAlarmsOnApi31PlusWithoutPermission() {
        assertTrue(
            "API 30 deve usar alarme exato sem permissão especial",
            CampusNotificationScheduler.shouldUseExactAlarm(Build.VERSION_CODES.R) { false }
        )
        assertFalse(
            "API 31+ sem SCHEDULE_EXACT_ALARM deve cair para fallback inexato",
            CampusNotificationScheduler.shouldUseExactAlarm(Build.VERSION_CODES.S) { false }
        )
        assertFalse(
            "API 31+ com exceção em canScheduleExactAlarms() deve cair para fallback inexato",
            CampusNotificationScheduler.shouldUseExactAlarm(Build.VERSION_CODES.S) {
                throw SecurityException("Not allowed")
            }
        )
        assertTrue(
            "API 31+ com permissão concedida pode usar alarme exato",
            CampusNotificationScheduler.shouldUseExactAlarm(Build.VERSION_CODES.S) { true }
        )
    }
}
