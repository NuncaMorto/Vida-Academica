package br.ufop.campus

import br.ufop.campus.core.ffi.AttendanceStatus
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import br.ufop.campus.core.ffi.NotificationPreferences
import br.ufop.campus.core.notifications.CampusNotificationPlanner
import br.ufop.campus.core.notifications.CampusNotificationPlanner.LiveCardEventKind
import br.ufop.campus.core.notifications.CampusNotificationPlanner.NotificationAssessmentSnapshot
import br.ufop.campus.core.notifications.CampusNotificationPlanner.NotificationCourseSnapshot
import br.ufop.campus.core.notifications.CampusNotificationPlanner.NotificationPlanningInput
import br.ufop.campus.core.notifications.CampusNotificationPlanner.NotificationSlotSnapshot
import br.ufop.campus.core.notifications.CampusNotificationScheduler
import br.ufop.campus.core.security.CampusCryptoEngine
import br.ufop.campus.ui.agenda.AgendaViewModel
import br.ufop.campus.ui.disciplines.DisciplinesViewModel
import br.ufop.campus.ui.profile.FeedbackPayload
import br.ufop.campus.ui.profile.QueuedPayloadReadResult
import br.ufop.campus.ui.profile.readQueuedPayload
import br.ufop.campus.ui.profile.retryPendingFeedbackInDir
import br.ufop.campus.widget.VidaAcademicaWidgetProvider
import br.ufop.campus.widget.WidgetScheduleLoader
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import javax.crypto.spec.SecretKeySpec

/**
 * Testes de regressão da Slice 1 — Estabilidade FFI, Persistência & Notificações:
 * BUG-01, BUG-06, BUG-07, BUG-09, BUG-26, BUG-28 e BUG-35.
 */
class Slice1StabilityPersistenceNotificationsTest {

    private var tempDir: File? = null
    private lateinit var testKey: SecretKeySpec

    @Before
    fun setUp() {
        val syntheticKeyBytes = ByteArray(32) { idx -> (0x5C xor (idx * 13 + 7)).toByte() }
        testKey = SecretKeySpec(syntheticKeyBytes, "AES")
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest(null)
        CampusCryptoEngine.setTestKeyOverrideForJvm(testKey)
    }

    @After
    fun tearDown() {
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest(null)
        CampusCryptoEngine.setTestKeyOverrideForJvm(null)
        tempDir?.deleteRecursively()
        tempDir = null
    }

    private fun newTempDir(prefix: String = "ufop_slice1_"): File {
        val root = tempDir ?: kotlin.io.path.createTempDirectory("ufop_slice1_root_").toFile().also {
            tempDir = it
        }
        return File(root, "${prefix}${System.nanoTime()}").apply { mkdirs() }
    }

    private fun newTempFile(name: String): File = File(newTempDir(), name)

    // ── BUG-01 (P0): Remover fallbacks perigosos com .first() / .firstOrNull() ──────────────

    @Test
    fun bug01_missingIdsFailExplicitlyWithoutNoSuchElementOrSilentMutation() {
        val emptyRepo = InMemoryCampusRepository(stateFile = null)

        // Em repositório vazio, nenhum método deve lançar NoSuchElementException
        assertThrowsIllegalArgument {
            emptyRepo.createAssessment("inexistente", "Prova 1", "Prova", "2026-10-10", "08:00")
        }
        assertThrowsIllegalArgument {
            emptyRepo.toggleAssessmentCompleted("assess_inexistente", true)
        }
        assertThrowsIllegalArgument {
            emptyRepo.getDisciplineDetail("course_inexistente")
        }
        assertThrowsIllegalArgument {
            emptyRepo.getClassCheckIn("slot_inexistente", "2026-10-10")
        }

        // Em repositório populado, IDs obsoletos não devem abrir nem mutar outro item arbitrário
        val repo = InMemoryCampusRepository(stateFile = null)
        val course = repo.createCourse("2026.2", "decom", "BCC202 - Estruturas de Dados", "Prof. João", 60, null)
        val slot = repo.addScheduleSlot(course.courseId, 1, "08:00", "09:40", "ICEB", "Sala 10", "ICEB 10")
        val assessment = repo.createAssessment(course.courseId, "Prova 1", "Prova", "2026-10-15", "08:00")
        val versionBeforeInvalidCalls = repo.mutationVersion.value

        assertThrowsIllegalArgument {
            repo.createAssessment("course_deletado", "Prova fantasma", "Prova", "2026-10-20", "10:00")
        }
        assertEquals(1, repo.getDisciplineDetail(course.courseId).assessments.size)

        assertThrowsIllegalArgument {
            repo.toggleAssessmentCompleted("assess_deletado_de_notificacao", true)
        }
        // A avaliação existente não pode ter sido marcada como concluída silenciosamente
        val unchangedAssessment = repo.getDisciplineDetail(course.courseId).assessments.single()
        assertEquals(assessment.id, unchangedAssessment.id)
        assertFalse(unchangedAssessment.completed)
        assertEquals(versionBeforeInvalidCalls, repo.mutationVersion.value)

        assertThrowsIllegalArgument {
            repo.getDisciplineDetail("course_deletado")
        }
        assertThrowsIllegalArgument {
            repo.getClassCheckIn("slot_deletado", "2026-10-12")
        }

        // ViewModels devem ignorar IDs obsoletos sem lançar exceção nem abrir item errado
        val disciplinesVm = DisciplinesViewModel(
            repository = repo,
            observerDispatcher = Dispatchers.Unconfined
        )
        disciplinesVm.openDisciplineDetail("course_deletado")
        assertNull(disciplinesVm.uiState.value.activeDetail)

        val agendaVm = AgendaViewModel(
            repository = repo,
            observerDispatcher = Dispatchers.Unconfined,
            enableWeatherLoop = false
        )
        agendaVm.openClassCheckIn("slot_deletado")
        assertNull(agendaVm.uiState.value.activeCheckIn)

        // IDs válidos continuam funcionando normalmente
        assertEquals(course.courseId, repo.getDisciplineDetail(course.courseId).summary.courseId)
        assertEquals(slot.slotId, repo.getClassCheckIn(slot.slotId, "2026-10-12").slotId)
    }

    // ── BUG-06 (P1): Proteger dados do semestre ao reimportar Atestado de Matrícula ─────────

    @Test
    fun bug06_reimportingEnrollmentCertificatePreservesSemesterDataForKeptCoursesAndRemovesDropped() {
        val repo = InMemoryCampusRepository(stateFile = null)

        // Semestre anterior deve permanecer intocado
        val oldSemCourse = repo.createCourse("2026.1", "demat", "MTM120 - Pré-Cálculo", "Prof. Antigo", 60, null)

        val initialCertificate = """
            UNIVERSIDADE FEDERAL DE OURO PRETO
            ATESTADO DE MATRÍCULA 2026/2
            Atestamos que MARIA ESTUDANTE UFOP matrícula nº 25.1.4001 está regularmente matriculada no curso de CIENCIA DA COMPUTACAO, cuja situação é regular no campus Ouro Preto.
            Início das Aulas: 24 de agosto de 2026
            Término das Aulas: 18 de dezembro de 2026

            BCC202 11 ESTRUTURAS DE DADOS I ICEB PORTUGUES
            MTM122 11 CALCULO DIFERENCIAL ICEB PORTUGUES
            FIS106 11 FISICA GERAL I ICEB PORTUGUES

            Horário          Segunda        Terça          Quarta         Quinta         Sexta
            08:00 - 08:50    BCC202-11T     MTM122-11T     BCC202-11T     MTM122-11T     FIS106-11T
            08:50 - 09:40    BCC202-11T     MTM122-11T     BCC202-11T     MTM122-11T     FIS106-11T
        """.trimIndent()

        val initialCount = repo.importEnrollmentCertificateText(initialCertificate, completeOnboarding = true)
        assertEquals(3, initialCount)

        val bccId = "bcc202_2026_2"
        val mtmId = "mtm122_2026_2"
        val fisId = "fis106_2026_2"

        // Popula dados do aluno em BCC202 (mantida com mesmo horário)
        val bccExam = repo.createAssessment(bccId, "Prova 1 — Árvores", "Prova", "2026-10-15", "08:00")
        repo.toggleAssessmentCompleted(bccExam.id, true)
        repo.updateDisciplineNotes(bccId, "Minhas anotações de estudo: revisar AVL e Rubro-Negra")
        repo.updateCourse(bccId, "Estruturas de Dados I", "Prof. Carlos Silva", "decom", 60)
        repo.updateCourseAbsences(bccId, 2) // baseAbsences = 2
        val bccMondaySlot = repo.listCourseSlots(bccId).first { it.dayOfWeek == 1 }
        val bccWedSlot = repo.listCourseSlots(bccId).first { it.dayOfWeek == 3 }
        repo.saveClassCheckIn(bccMondaySlot.slotId, "2026-09-07", AttendanceStatus.ABSENT, null) // +2 faltas -> 4
        repo.saveClassCheckIn(bccWedSlot.slotId, "2026-09-09", AttendanceStatus.CANCELLED, null) // +1 cancelada

        // Popula dados do aluno em MTM122 (mantida, mas troca de turma/horário na reimportação)
        repo.createAssessment(mtmId, "Lista 1 — Derivadas", "Trabalho", "2026-10-18", "23:59")
        repo.updateDisciplineNotes(mtmId, "Anotação importante de Cálculo")
        repo.updateCourseAbsences(mtmId, 1) // baseAbsences = 1
        val mtmTuesdaySlot = repo.listCourseSlots(mtmId).first { it.dayOfWeek == 2 }
        repo.saveClassCheckIn(mtmTuesdaySlot.slotId, "2026-09-08", AttendanceStatus.ABSENT, null) // +2 -> 3 faltas

        // Popula dados em FIS106 (será removida no novo atestado)
        repo.createAssessment(fisId, "Prova Física", "Prova", "2026-10-20", "08:00")

        // Novo atestado: mantém BCC202 (mesmo horário), mantém MTM122 (novo horário Qui/Sex 10:00),
        // remove FIS106 e adiciona CAT410.
        val updatedCertificate = """
            UNIVERSIDADE FEDERAL DE OURO PRETO
            ATESTADO DE MATRÍCULA 2026/2
            Atestamos que MARIA ESTUDANTE UFOP matrícula nº 25.1.4001 está regularmente matriculada no curso de CIENCIA DA COMPUTACAO, cuja situação é regular no campus Ouro Preto.
            Início das Aulas: 24 de agosto de 2026
            Término das Aulas: 18 de dezembro de 2026

            BCC202 11 ESTRUTURAS DE DADOS I ICEB PORTUGUES
            MTM122 22 CALCULO DIFERENCIAL ICEB PORTUGUES
            CAT410 11 FUNDAMENTOS DE REDES ICEB PORTUGUES

            Horário          Segunda        Terça          Quarta         Quinta         Sexta
            08:00 - 08:50    BCC202-11T                    BCC202-11T                    CAT410-11T
            08:50 - 09:40    BCC202-11T                    BCC202-11T                    CAT410-11T
            10:00 - 10:50                                                 MTM122-22T     MTM122-22T
            10:50 - 11:40                                                 MTM122-22T     MTM122-22T
        """.trimIndent()

        val updatedCount = repo.importEnrollmentCertificateText(updatedCertificate, completeOnboarding = true)
        assertEquals(3, updatedCount)

        // 1) BCC202 preservou avaliações, anotações, professor, faltas base e check-ins de sessão
        val bccDetail = repo.getDisciplineDetail(bccId)
        assertEquals(1, bccDetail.assessments.size)
        assertEquals("Prova 1 — Árvores", bccDetail.assessments.single().title)
        assertTrue(bccDetail.assessments.single().completed)
        assertEquals("Minhas anotações de estudo: revisar AVL e Rubro-Negra", bccDetail.notes)
        assertEquals("Prof. Carlos Silva", bccDetail.professor)
        assertEquals(4, bccDetail.summary.currentAbsences)
        assertEquals(1, bccDetail.summary.cancelledClasses)
        val bccHistory = repo.listAbsenceHistory(bccId)
        assertEquals(2, bccHistory.size)
        assertTrue(bccHistory.any { it.sessionDate == "2026-09-07" && it.status == AttendanceStatus.ABSENT })
        assertTrue(bccHistory.any { it.sessionDate == "2026-09-09" && it.status == AttendanceStatus.CANCELLED })

        // 2) MTM122 atualizou os horários para Qui/Sex 10:00 e preservou avaliações, anotações e total de faltas (3)
        val mtmDetail = repo.getDisciplineDetail(mtmId)
        assertEquals(1, mtmDetail.assessments.size)
        assertEquals("Lista 1 — Derivadas", mtmDetail.assessments.single().title)
        assertEquals("Anotação importante de Cálculo", mtmDetail.notes)
        assertEquals(3, mtmDetail.summary.currentAbsences)
        val mtmNewSlots = repo.listCourseSlots(mtmId)
        assertEquals(listOf(4, 5), mtmNewSlots.map { it.dayOfWeek })
        assertTrue(mtmNewSlots.all { it.startTime == "10:00" })

        // 3) FIS106 foi realmente removida (saiu do atestado)
        assertThrowsIllegalArgument { repo.getDisciplineDetail(fisId) }
        assertTrue(repo.listCourseSlots(fisId).isEmpty())
        assertFalse(repo.listAllAssessments("2026.2", null).any { it.assessment.courseId == fisId })

        // 4) CAT410 foi adicionada e semestre 2026.1 permaneceu intacto
        assertEquals("CAT410", repo.getDisciplineDetail("cat410_2026_2").code)
        assertEquals(oldSemCourse.courseId, repo.getDisciplineDetail(oldSemCourse.courseId).summary.courseId)
    }

    // ── BUG-07 (P1): Limite de 500 alarmes do Android & encadeamento do Cartão ao Vivo ──────

    @Test
    fun bug07_heavyWeeklyScheduleStaysWellUnder500AlarmsAndChainsSingleLiveTick() {
        val courses = (1..5).map { idx ->
            NotificationCourseSnapshot(
                courseId = "c_$idx",
                code = "BCC20$idx",
                name = "Disciplina $idx",
                professor = "Prof. $idx",
                buildingAndRoom = "ICEB · Sala 1$idx",
                shortLocation = "ICEB 1$idx",
                currentAbsences = 0,
                maxAbsences = 18
            )
        }
        // 25 blocos semanais (5 dias × 5 blocos de 100 min): antes gerava >650 alarmes de 5 min!
        val times = listOf(
            "08:00" to "09:40",
            "10:00" to "11:40",
            "13:30" to "15:10",
            "15:20" to "17:00",
            "19:00" to "20:40"
        )
        val slots = buildList {
            for (day in 1..5) {
                times.forEachIndexed { idx, (start, end) ->
                    add(
                        NotificationSlotSnapshot(
                            slotId = "slot_d${day}_$idx",
                            courseId = "c_${idx + 1}",
                            dayOfWeek = day,
                            startTime = start,
                            endTime = end,
                            building = "ICEB",
                            room = "1${idx + 1}",
                            shortLocation = "ICEB 1${idx + 1}",
                            classWeight = 2
                        )
                    )
                }
            }
        }
        val assessments = (1..10).map { idx ->
            NotificationAssessmentSnapshot(
                id = "a_$idx",
                courseId = "c_${(idx % 5) + 1}",
                courseCode = "BCC20${(idx % 5) + 1}",
                courseName = "Disciplina ${(idx % 5) + 1}",
                title = "Avaliação $idx",
                kind = "Prova",
                dueDate = LocalDate.of(2026, 12, 3).plusDays((idx % 5).toLong()).toString(),
                dueTime = "13:30",
                completed = false
            )
        }

        val input = NotificationPlanningInput(
            activeSemester = "2026.2",
            courses = courses,
            slots = slots,
            assessments = assessments
        )
        val prefs = NotificationPreferences(
            classReminderEnabled = true,
            classLeadMinutes = 15,
            liveActivityEnabled = true,
            deadlineReminderEnabled = true,
            absenceAlertEnabled = true,
            morningSummaryEnabled = true
        )
        val mondayEarly = LocalDateTime.of(2026, 11, 30, 6, 0)
        val plan = CampusNotificationPlanner.planAll(
            input = input,
            now = mondayEarly,
            prefs = prefs,
            horizonDays = 7
        )

        // Nenhum tick UPDATE pré-agendado em lote; apenas fronteiras START/END
        assertTrue(
            "planAll não deve pré-agendar ticks UPDATE de 5 min em lote",
            plan.liveCardEvents.none { it.kind == LiveCardEventKind.UPDATE }
        )
        assertEquals(25, plan.classReminders.size)
        assertEquals(5, plan.morningSummaries.size)
        assertTrue(plan.deadlineReminders.isNotEmpty())
        assertTrue(plan.widgetBoundaries.isNotEmpty())
        assertEquals(50, plan.liveCardEvents.size) // 25 START + 25 END
        assertTrue(
            "Total de alarmes (${plan.totalAlarmCount}) deve ficar bem abaixo de 500 e do orçamento (${CampusNotificationScheduler.MAX_TOTAL_SCHEDULED_ALARMS})",
            plan.totalAlarmCount < 200 && plan.totalAlarmCount <= CampusNotificationScheduler.MAX_TOTAL_SCHEDULED_ALARMS
        )

        // Encadeamento unitário de ticks do Cartão ao Vivo
        // 1) Fora da janela -> nenhum tick
        assertNull(CampusNotificationPlanner.planNextLiveCardTick(input, mondayEarly, prefs))

        // 2) No início da janela pré-aula (07:45 para aula 08:00–09:40) -> próximo tick em +5 min (07:50)
        val preStartTick = CampusNotificationPlanner.planNextLiveCardTick(
            input = input,
            now = LocalDateTime.of(2026, 11, 30, 7, 45),
            prefs = prefs
        )
        assertNotNull(preStartTick)
        assertEquals(LiveCardEventKind.UPDATE, preStartTick?.kind)
        assertEquals(CampusNotificationPlanner.LIVE_CARD_NEXT_TICK_EVENT_ID, preStartTick?.id)
        assertEquals(LocalDateTime.of(2026, 11, 30, 7, 50), preStartTick?.triggerAt)

        // 3) 3 minutos antes da aula (07:57) -> alinha no início exato (08:00) para virar "AGORA"
        val exactStartTick = CampusNotificationPlanner.planNextLiveCardTick(
            input = input,
            now = LocalDateTime.of(2026, 11, 30, 7, 57),
            prefs = prefs
        )
        assertEquals(LocalDateTime.of(2026, 11, 30, 8, 0), exactStartTick?.triggerAt)
        assertTrue(exactStartTick?.isOngoing == true)

        // 4) Durante a aula (08:30) -> próximo tick em 08:35
        val midClassTick = CampusNotificationPlanner.planNextLiveCardTick(
            input = input,
            now = LocalDateTime.of(2026, 11, 30, 8, 30),
            prefs = prefs
        )
        assertEquals(LocalDateTime.of(2026, 11, 30, 8, 35), midClassTick?.triggerAt)

        // 5) Últimos minutos antes do fim (09:36 para fim 09:40) -> null (alarme END já cuida do encerramento)
        assertNull(
            CampusNotificationPlanner.planNextLiveCardTick(
                input = input,
                now = LocalDateTime.of(2026, 11, 30, 9, 36),
                prefs = prefs
            )
        )

        // 6) Aula encadeada logo em seguida (15:10 fim da 3ª aula, 4ª aula 15:20 já na janela de 15 min):
        // passando excludeSlotId da 3ª aula, resolve e encadeia a 4ª aula imediatamente
        val backToBackNow = LocalDateTime.of(2026, 11, 30, 15, 9, 55)
        val backToBackLive = CampusNotificationPlanner.resolveCurrentLiveCard(
            input = input,
            now = backToBackNow,
            prefs = prefs,
            excludeSlotId = "slot_d1_2"
        )
        assertEquals("slot_d1_3", backToBackLive?.slotId)
        val backToBackTick = CampusNotificationPlanner.planNextLiveCardTick(
            input = input,
            now = backToBackNow,
            prefs = prefs,
            excludeSlotId = "slot_d1_2"
        )
        assertEquals("slot_d1_3", backToBackTick?.slotId)
    }

    // ── BUG-09 (P1): Carregar/descriptografar estado 1x por lote de widgets ─────────────────

    @Test
    fun bug09_widgetBatchLoadsEncryptedStateExactlyOncePerBatchAndSkipsWhenEmpty() {
        val sampleSnapshot = WidgetScheduleLoader.buildWidgetSnapshot(
            root = null,
            today = LocalDate.of(2026, 11, 30),
            now = LocalTime.of(8, 0)
        )
        val sampleRoot = JSONObject().put("accentColorPreference", "RED")

        // Lote vazio -> 0 leituras de disco/Keystore
        var emptyLoadCount = 0
        var emptyUpdateCount = 0
        VidaAcademicaWidgetProvider.executeWidgetBatchUpdate(
            standardIds = intArrayOf(),
            compactIds = intArrayOf(),
            loadState = {
                emptyLoadCount += 1
                sampleSnapshot to sampleRoot
            },
            onUpdateWidget = { _, _, _, _ -> emptyUpdateCount += 1 }
        )
        assertEquals(0, emptyLoadCount)
        assertEquals(0, emptyUpdateCount)

        // Lote com 3 widgets padrão + 2 compactos -> exatamente 1 leitura e 5 atualizações
        var batchLoadCount = 0
        val updatedWidgets = mutableListOf<Pair<Int, Boolean>>()
        VidaAcademicaWidgetProvider.executeWidgetBatchUpdate(
            standardIds = intArrayOf(10, 11, 12),
            compactIds = intArrayOf(20, 21),
            loadState = {
                batchLoadCount += 1
                sampleSnapshot to sampleRoot
            },
            onUpdateWidget = { id, forceCompact, snap, root ->
                assertEquals(sampleSnapshot, snap)
                assertEquals(sampleRoot, root)
                updatedWidgets.add(id to forceCompact)
            }
        )
        assertEquals(1, batchLoadCount)
        assertEquals(
            listOf(10 to false, 11 to false, 12 to false, 20 to true, 21 to true),
            updatedWidgets
        )
    }

    // ── BUG-26 (P2): Não apagar fila offline de feedback em falha transitória do Keystore ───

    @Test
    fun bug26_feedbackQueuePreservesEntriesOnTransientKeystoreErrorAndPrunesOnlyCorrupt() {
        val queueRoot = newTempDir("feedback_queue_")

        // 1) Item válido criptografado (com 1 print)
        val validDir = File(queueRoot, "fb_valid").apply { mkdirs() }
        val expectedShot = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0xFF.toByte(), 0xD9.toByte())
        val metaJson = JSONObject()
            .put("category", "Bug")
            .put("message", "Erro ao abrir mapa")
            .put("sender", "Aluno UFOP")
            .put("campus", "Ouro Preto")
            .put("device", "Pixel 9")
            .put("screenshots", 1)
        File(validDir, "img0.jpg").writeBytes(CampusCryptoEngine.encryptBytes(expectedShot))
        File(validDir, "meta.json").writeBytes(
            CampusCryptoEngine.encryptBytes(metaJson.toString().toByteArray(Charsets.UTF_8))
        )

        // 2) Item com corrupção estrutural permanente: meta.json ausente
        val missingMetaDir = File(queueRoot, "fb_missing_meta").apply { mkdirs() }
        File(missingMetaDir, "img0.jpg").writeBytes(byteArrayOf(1, 2, 3))

        // 3) Item com corrupção estrutural permanente: meta.json em texto puro inválido (não JSON)
        val brokenJsonDir = File(queueRoot, "fb_broken_json").apply { mkdirs() }
        File(brokenJsonDir, "meta.json").writeText("{json quebrado", Charsets.UTF_8)

        // Simula falha transitória do AndroidKeyStore
        CampusCryptoEngine.setTestKeyOverrideForJvm(null)
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest {
            throw SecurityException("AndroidKeyStore temporariamente indisponível")
        }

        assertEquals(QueuedPayloadReadResult.TransientFailure, readQueuedPayload(validDir))
        assertEquals(QueuedPayloadReadResult.PermanentlyCorrupt, readQueuedPayload(missingMetaDir))
        assertEquals(QueuedPayloadReadResult.PermanentlyCorrupt, readQueuedPayload(brokenJsonDir))

        val sentDuringFailure = mutableListOf<FeedbackPayload>()
        val resultDuringFailure = retryPendingFeedbackInDir(queueRoot) { payload ->
            sentDuringFailure.add(payload)
        }

        // Item criptografado DEVE sobreviver à falha transitória; apenas pastas estruturalmente corrompidas somem
        assertTrue("Pasta válida não pode ser apagada em falha transitória do Keystore", validDir.exists())
        assertFalse("Pasta sem meta.json deve ser limpa", missingMetaDir.exists())
        assertFalse("Pasta com meta.json inválido deve ser limpa", brokenJsonDir.exists())
        assertTrue(sentDuringFailure.isEmpty())
        assertFalse(resultDuringFailure.sentImmediately)
        assertTrue(resultDuringFailure.queuedOffline)

        // Quando o Keystore volta a responder, o item preservado é enviado e removido com sucesso
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest(null)
        CampusCryptoEngine.setTestKeyOverrideForJvm(testKey)

        val sentAfterRecovery = mutableListOf<FeedbackPayload>()
        val resultAfterRecovery = retryPendingFeedbackInDir(queueRoot) { payload ->
            sentAfterRecovery.add(payload)
        }
        assertTrue(resultAfterRecovery.sentImmediately)
        assertFalse(resultAfterRecovery.queuedOffline)
        assertEquals(1, sentAfterRecovery.size)
        assertEquals("Erro ao abrir mapa", sentAfterRecovery.single().message)
        assertEquals(1, sentAfterRecovery.single().screenshots.size)
        assertArrayEquals(expectedShot, sentAfterRecovery.single().screenshots.single())
        assertFalse("Pasta deve ser removida após envio bem-sucedido", validDir.exists())
    }

    // ── BUG-28 (P2): restoreFullAccountSnapshotJson retorna false + rollback se disco falhar ─

    @Test
    fun bug28_restoreFullAccountSnapshotFailsAndRollsBackWhenDiskPersistenceFails() {
        val stateFile = newTempFile("campus_restore_fail_state.json")
        val repo = InMemoryCampusRepository(stateFile = stateFile)
        val originalCourse = repo.createCourse("2026.2", "demat", "MTM122 - Cálculo I", "Prof. Original", 60, null)

        // Prepara snapshot válido com outro estado (de outro repositório)
        val donorRepo = InMemoryCampusRepository(stateFile = null)
        donorRepo.createCourse("2026.2", "defis", "FIS106 - Física II", "Prof. Backup", 60, null)
        val backupJson = donorRepo.exportFullAccountSnapshotJson()

        val versionBeforeFailure = repo.mutationVersion.value
        assertFalse(repo.isPersistenceBlockedDueToLoadError())

        // Força falha de persistência em disco simulando falha do Keystore na criptografia
        CampusCryptoEngine.setTestKeyOverrideForJvm(null)
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest {
            throw SecurityException("Falha simulada ao gravar snapshot criptografado")
        }

        val restoredResult = repo.restoreFullAccountSnapshotJson(backupJson)
        assertFalse("restoreFullAccountSnapshotJson deve retornar false se escrita em disco falhar", restoredResult)
        assertFalse(repo.isPersistenceBlockedDueToLoadError())
        assertEquals(versionBeforeFailure, repo.mutationVersion.value)

        // Estado em memória deve ter sofrido rollback para o estado original (sem FIS106)
        val disciplinesAfterRollback = repo.listDisciplines("2026.2", null)
        assertEquals(1, disciplinesAfterRollback.size)
        assertEquals(originalCourse.courseId, disciplinesAfterRollback.single().courseId)
        assertEquals("MTM122 - Cálculo I", disciplinesAfterRollback.single().name)

        // Restaurando a chave, a restauração passa a gravar em disco e retorna true (+1 em mutationVersion)
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest(null)
        CampusCryptoEngine.setTestKeyOverrideForJvm(testKey)

        assertTrue(repo.restoreFullAccountSnapshotJson(backupJson))
        assertEquals(versionBeforeFailure + 1L, repo.mutationVersion.value)
        assertEquals("FIS106 - Física II", repo.listDisciplines("2026.2", null).single().name)

        // Confirma persistência real em disco recarregando um novo repositório
        val reloaded = InMemoryCampusRepository(stateFile = stateFile)
        assertEquals("FIS106 - Física II", reloaded.listDisciplines("2026.2", null).single().name)
    }

    // ── BUG-35 (P3): Cada escrita incrementa mutationVersion exatamente 1 vez ───────────────

    @Test
    fun bug35_eachRepositoryWriteIncrementsMutationVersionExactlyOnce() {
        listOf<File?>(null, newTempFile("campus_mutation_version_state.json")).forEach { file ->
            val repo = InMemoryCampusRepository(stateFile = file)
            var expectedVersion = repo.mutationVersion.value

            fun assertBumpedOnce(label: String, action: () -> Unit) {
                action()
                expectedVersion += 1L
                assertEquals(
                    "Operação '$label' (stateFile=${file != null}) deve incrementar mutationVersion exatamente 1 vez",
                    expectedVersion,
                    repo.mutationVersion.value
                )
            }

            lateinit var courseId: String
            assertBumpedOnce("createCourse") {
                courseId = repo.createCourse("2026.2", "decom", "BCC202 - AED", "Prof. A", 60, null).courseId
            }
            assertBumpedOnce("updateCourse") {
                repo.updateCourse(courseId, "BCC202 - AED I", "Prof. B", "decom", 60)
            }
            assertBumpedOnce("updateDisciplineNotes") {
                repo.updateDisciplineNotes(courseId, "Revisar pilhas e filas")
            }
            assertBumpedOnce("updateCourseAbsences") {
                repo.updateCourseAbsences(courseId, 2)
            }
            lateinit var slotId: String
            assertBumpedOnce("addScheduleSlot") {
                slotId = repo.addScheduleSlot(courseId, 1, "08:00", "09:40", "ICEB", "Sala 12", "ICEB 12").slotId
            }
            assertBumpedOnce("updateScheduleSlot") {
                repo.updateScheduleSlot(slotId, 1, "08:00", "09:40", "ICEB", "Sala 14", "ICEB 14")
            }
            assertBumpedOnce("saveClassCheckIn") {
                repo.saveClassCheckIn(slotId, "2026-09-14", AttendanceStatus.ABSENT, null)
            }
            lateinit var assessId: String
            assertBumpedOnce("createAssessment") {
                assessId = repo.createAssessment(courseId, "Prova 1", "Prova", "2026-10-10", "08:00").id
            }
            assertBumpedOnce("updateAssessment") {
                repo.updateAssessment(assessId, courseId, "Prova 1 Atualizada", "Prova", "2026-10-12", "08:00", false)
            }
            assertBumpedOnce("toggleAssessmentCompleted") {
                repo.toggleAssessmentCompleted(assessId, true)
            }
            assertBumpedOnce("deleteAssessment") {
                repo.deleteAssessment(assessId)
            }
            lateinit var commId: String
            assertBumpedOnce("createCommitment") {
                commId = repo.createCommitment("Reunião PET", "Sala 2", "2026-09-15", "14:00", "15:00", "ICEB", 22).id
            }
            assertBumpedOnce("updateCommitment") {
                repo.updateCommitment(commId, "Reunião PET Atualizada", "Sala 3", "2026-09-15", "14:00", "15:00", "ICEB")
            }
            assertBumpedOnce("deleteCommitment") {
                repo.deleteCommitment(commId)
            }
            assertBumpedOnce("setDarkThemePreference") {
                repo.setDarkThemePreference("DARK")
            }
            assertBumpedOnce("setAccentColorPreference") {
                repo.setAccentColorPreference("BLUE")
            }
            assertBumpedOnce("setNotificationPreferences") {
                repo.setNotificationPreferences(NotificationPreferences(classLeadMinutes = 30))
            }
            assertBumpedOnce("saveStudentProfile") {
                repo.saveStudentProfile(repo.getStudentProfile().copy(fullName = "Aluno Teste"))
            }
            val snapshotJson = repo.exportFullAccountSnapshotJson()
            assertBumpedOnce("restoreFullAccountSnapshotJson") {
                assertTrue(repo.restoreFullAccountSnapshotJson(snapshotJson))
            }
            assertBumpedOnce("deleteScheduleSlot") {
                repo.deleteScheduleSlot(slotId)
            }
            assertBumpedOnce("deleteCourse") {
                repo.deleteCourse(courseId)
            }
        }
    }

    private fun assertThrowsIllegalArgument(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        } catch (err: Throwable) {
            throw AssertionError(
                "Esperava IllegalArgumentException, mas lançou ${err::class.java.name}: ${err.message}",
                err
            )
        }
        throw AssertionError("Esperava IllegalArgumentException, mas nenhuma exceção foi lançada.")
    }
}
