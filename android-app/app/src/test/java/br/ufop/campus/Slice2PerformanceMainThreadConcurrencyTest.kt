package br.ufop.campus

import br.ufop.campus.core.curriculum.DynamicCourseStatus
import br.ufop.campus.core.curriculum.DynamicCurriculumCatalog
import br.ufop.campus.core.curriculum.DynamicGridEngine
import br.ufop.campus.core.ffi.AbsenceHistoryEntry
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.core.ffi.DisciplineDetail
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.planner.PlannerItem
import br.ufop.campus.core.planner.PlannerItemStatus
import br.ufop.campus.core.planner.PlannerOffering
import br.ufop.campus.core.planner.PlannerScenario
import br.ufop.campus.core.planner.PlannerSlot
import br.ufop.campus.core.planner.PlannerTurma
import br.ufop.campus.core.planner.SemesterPlannerEngine
import br.ufop.campus.core.security.SecurePdfProcessor
import br.ufop.campus.ui.disciplines.DisciplinesViewModel
import br.ufop.campus.ui.profile.MAX_PROFILE_AVATAR_SIDE_PX
import br.ufop.campus.ui.profile.computeProfileAvatarSampleSize
import br.ufop.campus.ui.timetable.FRIEND_AVATAR_MAX_SIDE_PX
import br.ufop.campus.ui.timetable.MAX_FRIEND_AVATAR_BASE64_CHARS
import br.ufop.campus.ui.timetable.MAX_FRIEND_AVATAR_DECODED_BYTES
import br.ufop.campus.ui.timetable.computeAvatarSampleSize
import br.ufop.campus.ui.timetable.decodeAvatarBase64
import br.ufop.campus.ui.timetable.decodeFriendAvatarBase64Bytes
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Testes de regressão da Slice 2 — Performance Main Thread & Concorrência:
 * BUG-02, BUG-10, BUG-11, BUG-12, BUG-13 e BUG-24.
 */
class Slice2PerformanceMainThreadConcurrencyTest {

    private fun mainSourceFile(relativePath: String): File {
        val candidates = listOf(
            File("app/src/main/java/br/ufop/campus/$relativePath"),
            File("android-app/app/src/main/java/br/ufop/campus/$relativePath"),
            File("src/main/java/br/ufop/campus/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Arquivo fonte não encontrado: $relativePath (cwd=${File(".").absolutePath})")
    }

    // ── BUG-02 (P1): Avaliação em batch único na Grade Dinâmica ───────────────────────────────

    @Test
    fun bug02_evaluateAllMatchesSingleCourseEvaluationAcrossEntireMatrix() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2026_1
        val scenarios = listOf(
            emptySet(),
            setOf("arQ700", " bcc703 ", "MTM122", "MTM730"),
            matrix.courses.filter { it.period <= 4 }.map { it.code }.toSet()
        )

        for (completed in scenarios) {
            val batch = DynamicGridEngine.evaluateAll(matrix, completed)
            assertEquals(matrix.courses.size, batch.size)

            for (course in matrix.courses) {
                val normalizedCode = course.code.trim().uppercase()
                val evaluation = batch[normalizedCode]
                assertNotNull("Código $normalizedCode deve existir no mapa em batch", evaluation)

                val expectedStatus = DynamicGridEngine.statusOf(matrix, course.code, completed)
                assertEquals(
                    "Status divergente para ${course.code} (completed=${completed.size})",
                    expectedStatus,
                    evaluation!!.status
                )
                if (expectedStatus == DynamicCourseStatus.LOCKED) {
                    val expectedMissing = DynamicGridEngine.missingPrerequisites(matrix, course.code, completed)
                    assertEquals(
                        "Pré-requisitos faltantes divergentes para ${course.code}",
                        expectedMissing,
                        evaluation.missingPrerequisites
                    )
                }
            }
        }
    }

    @Test
    fun bug02_dynamicGridBoardUsesBatchEvaluateAllInsteadOfPerCourseFfiLoop() {
        val boardSource = mainSourceFile("ui/curriculum/DynamicGridSemesterColumns.kt").readText(Charsets.UTF_8)
        val screenSource = mainSourceFile("ui/curriculum/DynamicCurriculumGridScreen.kt").readText(Charsets.UTF_8)
        assertTrue(
            "DynamicCurriculumGridScreen deve calcular DynamicGridEngine.evaluateAll em batch fora da Main Thread",
            screenSource.contains("DynamicGridEngine.evaluateAll(") &&
                screenSource.contains("withContext(Dispatchers.Default)")
        )
        assertTrue(
            "DynamicGridSemesterColumns deve consumir courseEvaluations pré-calculado em lote",
            boardSource.contains("courseEvaluations: Map<String, DynamicCourseEvaluation>")
        )
        assertFalse(
            "DynamicGridSemesterColumns não pode chamar DynamicGridEngine.statusOf por disciplina",
            boardSource.contains("DynamicGridEngine.statusOf(")
        )
        assertFalse(
            "DynamicGridSemesterColumns não pode chamar DynamicGridEngine.missingPrerequisites por disciplina",
            boardSource.contains("DynamicGridEngine.missingPrerequisites(")
        )
    }

    // ── BUG-10 (P1): PBKDF2 fora da Main Thread com proteção contra reenvio ───────────────────

    @Test
    fun bug10_appLockUiDispatchesPbkdf2OffMainThreadWithProgressGuards() {
        val managerSource = mainSourceFile("core/security/AppLockManager.kt").readText(Charsets.UTF_8)
        assertTrue(managerSource.contains("suspend fun verifyPasswordAsync("))
        assertTrue(managerSource.contains("suspend fun enableLockAsync("))
        assertTrue(managerSource.contains("suspend fun disableLockAsync("))
        assertTrue(managerSource.contains("withContext(Dispatchers.Default)"))

        val overlaySource = mainSourceFile("ui/security/AppLockOverlay.kt").readText(Charsets.UTF_8)
        assertTrue(overlaySource.contains("isVerifying"))
        assertTrue(overlaySource.contains("AppLockManager.verifyPasswordAsync("))
        assertFalse(
            "AppLockOverlay não deve chamar verifyPassword síncrono na Main Thread",
            overlaySource.contains("AppLockManager.verifyPassword(")
        )

        val profileSecuritySource = mainSourceFile("ui/profile/ProfileSecuritySubView.kt").readText(Charsets.UTF_8)
        assertTrue(profileSecuritySource.contains("isUpdatingLock"))
        assertTrue(profileSecuritySource.contains("AppLockManager.enableLockAsync("))
        assertTrue(profileSecuritySource.contains("AppLockManager.disableLockAsync("))
        assertFalse(
            "ProfileSecuritySubView não deve chamar enableLock síncrono na Main Thread",
            profileSecuritySource.contains("AppLockManager.enableLock(")
        )
        assertFalse(
            "ProfileSecuritySubView não deve chamar disableLock síncrono na Main Thread",
            profileSecuritySource.contains("AppLockManager.disableLock(")
        )
    }

    // ── BUG-11 (P1): Limites contra OOM e IO em background (PDF + Avatar + Base64) ────────────

    @Test
    fun bug11_decodeFriendAvatarBase64BytesEnforcesLimitsAndSupportsDataUriWithJavaBase64() {
        val payloadBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x10, 0x20)
        val encoded = Base64.getEncoder().encodeToString(payloadBytes)
        val dataUri = "data:image/jpeg;base64,$encoded"

        assertArrayEquals(payloadBytes, decodeFriendAvatarBase64Bytes(encoded))
        assertArrayEquals(payloadBytes, decodeFriendAvatarBase64Bytes(dataUri))
        assertNull(decodeFriendAvatarBase64Bytes(null))
        assertNull(decodeFriendAvatarBase64Bytes("   "))
        assertNull(decodeFriendAvatarBase64Bytes("%%%invalid-base64%%%"))

        // Rejeita payload acima do limite de caracteres Base64
        val oversizedChars = "A".repeat(MAX_FRIEND_AVATAR_BASE64_CHARS + 16)
        assertNull(decodeFriendAvatarBase64Bytes(oversizedChars))
        assertNull(decodeAvatarBase64(oversizedChars))

        // Rejeita payload cujo resultado decodificado excede maxDecodedBytes
        val mediumPayload = Base64.getEncoder().encodeToString(ByteArray(2048) { 0x2A })
        assertNotNull(decodeFriendAvatarBase64Bytes(mediumPayload, maxDecodedBytes = 4096))
        assertNull(decodeFriendAvatarBase64Bytes(mediumPayload, maxDecodedBytes = 1024))
        assertTrue(MAX_FRIEND_AVATAR_DECODED_BYTES <= 1024 * 1024)
    }

    @Test
    fun bug11_avatarDownsampleGuaranteesMaxSideBounds() {
        // Amigo (<= 192px)
        assertEquals(1, computeAvatarSampleSize(128, 128, FRIEND_AVATAR_MAX_SIDE_PX))
        assertEquals(1, computeAvatarSampleSize(192, 192, FRIEND_AVATAR_MAX_SIDE_PX))
        assertEquals(2, computeAvatarSampleSize(384, 256, FRIEND_AVATAR_MAX_SIDE_PX))
        assertEquals(4, computeAvatarSampleSize(400, 300, FRIEND_AVATAR_MAX_SIDE_PX))
        assertEquals(1, computeAvatarSampleSize(0, -10, FRIEND_AVATAR_MAX_SIDE_PX))

        val hugeSample = computeAvatarSampleSize(4000, 3000, FRIEND_AVATAR_MAX_SIDE_PX)
        assertTrue("Downsample 4000x3000 deve resultar em lado <= 192px", 4000 / hugeSample <= FRIEND_AVATAR_MAX_SIDE_PX)

        // Avatar de perfil (<= 720px)
        assertEquals(1, computeProfileAvatarSampleSize(640, 480, MAX_PROFILE_AVATAR_SIDE_PX))
        val profileHugeSample = computeProfileAvatarSampleSize(4032, 3024, MAX_PROFILE_AVATAR_SIDE_PX)
        assertTrue(
            "Downsample 4032x3024 do perfil deve resultar em lado <= 720px",
            4032 / profileHugeSample <= MAX_PROFILE_AVATAR_SIDE_PX
        )
    }

    @Test
    fun bug11_readPdfStreamBoundedReadsValidBytesAndRejectsOversizedOrEmptyStreams() {
        val sample = "%PDF-1.4\nconteudo de teste".toByteArray(Charsets.UTF_8)
        val read = SecurePdfProcessor.readPdfStreamBounded(ByteArrayInputStream(sample), maxBytes = 1024)
        assertArrayEquals(sample, read)

        var emptyRejected = false
        try {
            SecurePdfProcessor.readPdfStreamBounded(ByteArrayInputStream(ByteArray(0)), maxBytes = 1024)
        } catch (_: IllegalArgumentException) {
            emptyRejected = true
        }
        assertTrue("Stream vazio deve ser rejeitado", emptyRejected)

        var oversizedRejected = false
        try {
            SecurePdfProcessor.readPdfStreamBounded(ByteArrayInputStream(ByteArray(2048) { 1 }), maxBytes = 1024)
        } catch (_: IllegalArgumentException) {
            oversizedRejected = true
        }
        assertTrue("Stream acima do limite deve ser rejeitado antes de causar OOM", oversizedRejected)
    }

    @Test
    fun bug11_avatarAndSyllabusSourcesRunInIoAndNeverPersistUnvalidatedRawBytes() {
        val helpersSource = mainSourceFile("ui/profile/StudentOnboardingHelpers.kt").readText(Charsets.UTF_8)
        assertFalse(
            "copyUriToProfileAvatarFile não pode gravar bytes brutos não validados",
            helpersSource.contains("avatarFile.writeBytes(rawBytes)")
        )
        assertTrue(helpersSource.contains("BitmapFactory.decodeStream("))

        val launchersSource = mainSourceFile("ui/profile/ProfileDocumentLaunchers.kt").readText(Charsets.UTF_8)
        assertTrue(launchersSource.contains("withContext(Dispatchers.IO)"))

        val onboardingSource = mainSourceFile("ui/profile/StudentOnboardingOverlay.kt").readText(Charsets.UTF_8)
        assertTrue(onboardingSource.contains("copyUriToProfileAvatarFile(context, uri)"))

        val detailSource = mainSourceFile("ui/disciplines/DisciplineDetailBottomSheet.kt").readText(Charsets.UTF_8)
        assertTrue(detailSource.contains("SecurePdfProcessor.readPdfStreamBounded("))
        assertTrue(detailSource.contains("isImportingSyllabus"))

        val timetableSource = mainSourceFile("ui/timetable/TimetableHelpers.kt").readText(Charsets.UTF_8)
        assertFalse(
            "TimetableHelpers deve usar java.util.Base64 em vez de android.util.Base64",
            timetableSource.contains("android.util.Base64")
        )
        assertTrue(timetableSource.contains("override fun sizeOf("))
    }

    // ── BUG-12 (P1): CameraX sem unbindAll() global no leitor de QR Code ──────────────────────

    @Test
    fun bug12_qrCameraPreviewUsesScopedUnbindAndThrottledInvalidCallback() {
        val qrSource = mainSourceFile("ui/timetable/GradeQrCodeSheets.kt").readText(Charsets.UTF_8)
        assertFalse(
            "GradeQrCodeSheets não deve usar unbindAll() global",
            qrSource.contains("unbindAll()")
        )
        assertTrue(qrSource.contains("provider.unbind(*useCases)"))
        assertTrue(qrSource.contains("QrFrameScratchBuffers"))
        assertTrue(qrSource.contains("INVALID_QR_THROTTLE_NANOS"))
    }

    // ── BUG-13 (P1): Teto de nós, cancelamento e MRV no Planejador Semestral ──────────────────

    private fun slot(day: String, time: String): PlannerSlot = PlannerSlot(
        day = day,
        time = time,
        end = time,
        turno = "manha",
        kind = "T"
    )

    @Test
    fun bug13_computeValidCombinationsRespectsNodeBudgetAndCancellationOnExponentialUnsolvableCase() {
        // 10 disciplinas x 4 turmas = 4^10 = 1.048.576 combinações possíveis;
        // porém existem apenas 9 slots distintos, então por Princípio da Casa dos Pombos NÃO existe solução!
        val distinctSlots = listOf(
            slot("SEG", "08:20"),
            slot("SEG", "10:10"),
            slot("TER", "08:20"),
            slot("TER", "10:10"),
            slot("QUA", "08:20"),
            slot("QUA", "10:10"),
            slot("QUI", "08:20"),
            slot("QUI", "10:10"),
            slot("SEX", "08:20")
        )
        val offerings = (1..10).map { idx ->
            val code = "TST${100 + idx}"
            val turmas = (0 until 4).map { t ->
                val chosenSlot = distinctSlots[(idx + t) % distinctSlots.size]
                PlannerTurma(
                    id = "1${t + 1}",
                    label = "1${t + 1}T",
                    type = "T",
                    rawSchedule = "${chosenSlot.day} ${chosenSlot.time}",
                    slots = listOf(chosenSlot)
                )
            }
            PlannerOffering(
                code = code,
                name = "Teste $idx",
                department = "DECOM",
                turmas = turmas
            )
        }
        val scenario = PlannerScenario(
            id = "exp-unsolvable",
            name = "Exponencial sem solução",
            items = offerings.map { PlannerItem(code = it.code, turmaId = "11", status = PlannerItemStatus.PLANNED) }
        )

        val startNanos = System.nanoTime()
        val bounded = SemesterPlannerEngine.computeValidCombinations(
            scenario = scenario,
            offerings = offerings,
            maxResults = 24,
            maxNodesVisited = 2_500
        )
        val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
        assertTrue("Cenário insolúvel deve retornar vazio", bounded.isEmpty())
        assertTrue(
            "Teto de nós deve concluir rapidamente (< 1500ms), mas levou ${elapsedMs}ms",
            elapsedMs < 1_500L
        )

        // Cancelamento cooperativo deve interromper imediatamente
        val cancelChecks = AtomicInteger(0)
        val cancelled = SemesterPlannerEngine.computeValidCombinations(
            scenario = scenario,
            offerings = offerings,
            maxResults = 24,
            maxNodesVisited = 50_000,
            isCancelled = { cancelChecks.incrementAndGet() >= 25 }
        )
        assertTrue(cancelled.isEmpty())
        assertTrue(
            "Cancelamento deve parar perto do limite de 25 checagens, mas fez ${cancelChecks.get()}",
            cancelChecks.get() <= 40
        )
    }

    @Test
    fun bug13_mrvOrderingFailsFastAndPreservesOriginalScenarioItemOrderInResults() {
        // Disciplina A tem 5 turmas, Disciplina B tem 1 turma, Disciplina C tem 2 turmas.
        // MRV explora B (1) -> C (2) -> A (5), mas cada resultado deve manter a ordem [A, B, C].
        val offeringA = PlannerOffering(
            code = "AAA101",
            name = "Matéria A",
            department = "DECOM",
            turmas = listOf(
                PlannerTurma(id = "11", label = "11T", slots = listOf(slot("SEG", "08:20"))),
                PlannerTurma(id = "12", label = "12T", slots = listOf(slot("SEG", "10:10"))),
                PlannerTurma(id = "13", label = "13T", slots = listOf(slot("TER", "08:20"))),
                PlannerTurma(id = "14", label = "14T", slots = listOf(slot("TER", "10:10"))),
                PlannerTurma(id = "15", label = "15T", slots = listOf(slot("QUA", "08:20")))
            )
        )
        val offeringB = PlannerOffering(
            code = "BBB102",
            name = "Matéria B",
            department = "DECOM",
            turmas = listOf(
                PlannerTurma(id = "21", label = "21T", slots = listOf(slot("SEG", "08:20")))
            )
        )
        val offeringC = PlannerOffering(
            code = "CCC103",
            name = "Matéria C",
            department = "DECOM",
            turmas = listOf(
                PlannerTurma(id = "31", label = "31T", slots = listOf(slot("SEG", "10:10"))),
                PlannerTurma(id = "32", label = "32T", slots = listOf(slot("QUI", "08:20")))
            )
        )
        val offerings = listOf(offeringA, offeringB, offeringC)
        val scenario = PlannerScenario(
            id = "mrv-order",
            name = "Ordem MRV",
            items = listOf(
                PlannerItem(code = "AAA101", turmaId = "12", status = PlannerItemStatus.PLANNED),
                PlannerItem(code = "BBB102", turmaId = "21", status = PlannerItemStatus.PLANNED),
                PlannerItem(code = "CCC103", turmaId = "32", status = PlannerItemStatus.PLANNED)
            )
        )

        val combos = SemesterPlannerEngine.computeValidCombinations(scenario, offerings)
        assertTrue(combos.isNotEmpty())
        // Todos os resultados preservam a ordem original [AAA101, BBB102, CCC103]
        assertTrue(combos.all { combo -> combo.map { it.code } == listOf("AAA101", "BBB102", "CCC103") })
        // Combinação atual deve ser reconhecida por currentCombinationIndex
        val currentIdx = SemesterPlannerEngine.currentCombinationIndex(scenario, combos)
        assertTrue("currentCombinationIndex deve encontrar combinação atual preservando ordem", currentIdx >= 0)
    }

    // ── BUG-24 (P2): Debounce + IO nas Anotações da Disciplina sem 3 re-queries por tecla ─────

    private class NotesCountingRepository(
        private val delegate: InMemoryCampusRepository
    ) : CampusCoreRepository by delegate {
        val updateNotesCalls = AtomicInteger(0)
        val getDetailCalls = AtomicInteger(0)
        val listSlotsCalls = AtomicInteger(0)
        val listHistoryCalls = AtomicInteger(0)
        val listDisciplinesCalls = AtomicInteger(0)
        @Volatile
        var lastWriteLatch: CountDownLatch? = null

        override fun updateDisciplineNotes(courseId: String, notes: String) {
            delegate.updateDisciplineNotes(courseId, notes)
            updateNotesCalls.incrementAndGet()
            lastWriteLatch?.countDown()
        }

        override fun getDisciplineDetail(courseId: String): DisciplineDetail =
            delegate.getDisciplineDetail(courseId).also { getDetailCalls.incrementAndGet() }

        override fun listCourseSlots(courseId: String): List<CourseScheduleSlotItem> =
            delegate.listCourseSlots(courseId).also { listSlotsCalls.incrementAndGet() }

        override fun listAbsenceHistory(courseId: String): List<AbsenceHistoryEntry> =
            delegate.listAbsenceHistory(courseId).also { listHistoryCalls.incrementAndGet() }

        override fun listDisciplines(semester: String, departmentId: String?): List<DisciplineSummaryCard> =
            delegate.listDisciplines(semester, departmentId).also { listDisciplinesCalls.incrementAndGet() }
    }

    @Test
    fun bug24_saveDisciplineNotesAvoidsRedundantQueriesAndDebouncesBurstEdits() {
        val backing = InMemoryCampusRepository()
        backing.saveStudentProfile(StudentProfile(activeSemester = "2026.2", onboardingCompleted = true))
        val created = backing.createCourse("2026.2", "decom", "Sistemas Operacionais", "Prof. Paulo", 60)

        val counting = NotesCountingRepository(backing)
        val vm = DisciplinesViewModel(
            repository = counting,
            observerDispatcher = Dispatchers.Unconfined
        )
        vm.openDisciplineDetail(created.courseId)

        val detailCallsBefore = counting.getDetailCalls.get()
        val slotsCallsBefore = counting.listSlotsCalls.get()
        val historyCallsBefore = counting.listHistoryCalls.get()
        val listCallsBefore = counting.listDisciplinesCalls.get()

        // 1) Rajada rápida de edições debounced (80ms) deve coalescer em 1 única escrita
        val debouncedLatch = CountDownLatch(1)
        counting.lastWriteLatch = debouncedLatch
        for (step in 1..8) {
            vm.scheduleDisciplineNotesSave(created.courseId, "Rascunho $step", debounceMs = 80L)
        }
        assertEquals("Rascunho 8", vm.uiState.value.activeDetail?.notes)
        assertTrue("Escrita debounced deveria completar em até 2s", debouncedLatch.await(2, TimeUnit.SECONDS))
        assertEquals(1, counting.updateNotesCalls.get())
        assertEquals("Rascunho 8", backing.getDisciplineDetail(created.courseId).notes)

        // 2) Flush explícito antes do debounce expirar persiste imediatamente e não duplica
        val flushLatch = CountDownLatch(1)
        counting.lastWriteLatch = flushLatch
        vm.scheduleDisciplineNotesSave(created.courseId, "Antes de fechar", debounceMs = 5_000L)
        vm.flushPendingDisciplineNotes()
        assertTrue("Flush imediato deveria persistir sem esperar 5s", flushLatch.await(2, TimeUnit.SECONDS))
        assertEquals(2, counting.updateNotesCalls.get())
        assertEquals("Antes de fechar", backing.getDisciplineDetail(created.courseId).notes)

        // 3) saveDisciplineNotes direto não pode disparar re-queries redundantes (getDetail/slots/history/list)
        vm.saveDisciplineNotes(created.courseId, "Nota final salva")
        assertEquals(3, counting.updateNotesCalls.get())
        assertEquals("Nota final salva", vm.uiState.value.activeDetail?.notes)
        assertEquals(detailCallsBefore, counting.getDetailCalls.get())
        assertEquals(slotsCallsBefore, counting.listSlotsCalls.get())
        assertEquals(historyCallsBefore, counting.listHistoryCalls.get())
        assertEquals(listCallsBefore, counting.listDisciplinesCalls.get())
    }

    @Test
    fun campusNavigationNonMapLayerNeverConsumesPointerEventsInMainPass() {
        val navSource = mainSourceFile("ui/navigation/CampusNavigation.kt").readText(Charsets.UTF_8)
        assertTrue(
            "CampusNavigation deve manter awaitPointerEvent(PointerEventPass.Main) para isolar hit-test do Mapa",
            navSource.contains("awaitPointerEvent(PointerEventPass.Main)")
        )
        assertFalse(
            "CampusNavigation NUNCA pode chamar .consume() dentro do pointerInput das abas (cancela cliques em telas 120Hz - regressão v1.9.33/v1.9.38)",
            navSource.contains("event.changes.forEach { it.consume() }") ||
                navSource.contains(".consume()")
        )
    }
}
