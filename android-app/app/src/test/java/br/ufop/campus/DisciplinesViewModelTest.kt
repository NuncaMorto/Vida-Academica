package br.ufop.campus

import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusSearchResults
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.security.CampusCryptoEngine
import br.ufop.campus.ui.disciplines.DisciplinesViewModel
import br.ufop.campus.ui.disciplines.InitialCourseSlotInput
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DisciplinesViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class CountingDisciplinesRepository(
        private val delegate: InMemoryCampusRepository
    ) : CampusCoreRepository by delegate {
        val listDisciplinesCalls = AtomicInteger(0)
        val searchCampusItemsCalls = AtomicInteger(0)
        val listCourseSlotsCalls = AtomicInteger(0)

        override fun listDisciplines(semester: String, departmentId: String?): List<DisciplineSummaryCard> =
            delegate.listDisciplines(semester, departmentId).also { listDisciplinesCalls.incrementAndGet() }

        override fun searchCampusItems(semester: String, query: String): CampusSearchResults =
            delegate.searchCampusItems(semester, query).also { searchCampusItemsCalls.incrementAndGet() }

        override fun listCourseSlots(courseId: String): List<CourseScheduleSlotItem> =
            delegate.listCourseSlots(courseId).also { listCourseSlotsCalls.incrementAndGet() }
    }

    @Test
    fun init_skipsDuplicateReloadViaDrop1_andRefreshesOnExternalMutation() {
        val backing = InMemoryCampusRepository()
        backing.saveStudentProfile(StudentProfile(activeSemester = "2026.2", onboardingCompleted = true))
        backing.createCourse("2026.2", "decom", "Estrutura de Dados I", "Prof. Pedro", 60)

        val counting = CountingDisciplinesRepository(backing)
        val vm = DisciplinesViewModel(
            repository = counting,
            observerDispatcher = Dispatchers.Unconfined
        )

        // Com drop(1), init chama listDisciplines exatamente 1 vez (sem reload duplicado imediato)
        assertEquals(1, counting.listDisciplinesCalls.get())
        assertEquals(1, vm.uiState.value.disciplines.size)

        // Mutação externa aciona mutationVersion e atualiza o ViewModel
        backing.createCourse("2026.2", "demat", "Cálculo Diferencial I", "Profa. Maria", 90)
        assertEquals(2, vm.uiState.value.disciplines.size)
        assertTrue(counting.listDisciplinesCalls.get() >= 2)
    }

    @Test
    fun onSearchQueryChange_filtersInMemoryWithoutHittingRepository() {
        val backing = InMemoryCampusRepository()
        backing.saveStudentProfile(StudentProfile(activeSemester = "2026.2", onboardingCompleted = true))
        val c1 = backing.createCourse("2026.2", "demat", "Cálculo Numérico", "Prof. José", 60)
        val c2 = backing.createCourse("2026.2", "decom", "Programação Funcional", "Profa. Lúcia", 60)
        backing.addScheduleSlot(c1.courseId, 1, "08:00", "09:40", "ICEB", "101", "ICEB-101")
        backing.addScheduleSlot(c2.courseId, 2, "10:00", "11:40", "ICEB", "202", "ICEB-202")

        val counting = CountingDisciplinesRepository(backing)
        val vm = DisciplinesViewModel(
            repository = counting,
            observerDispatcher = Dispatchers.Unconfined
        )

        val listCallsBefore = counting.listDisciplinesCalls.get()
        val slotCallsBefore = counting.listCourseSlotsCalls.get()

        // Busca sem acento deve casar "Cálculo Numérico" puramente em memória
        vm.onSearchQueryChange("calculo")
        assertEquals(1, vm.uiState.value.disciplines.size)
        assertEquals("Cálculo Numérico", vm.uiState.value.disciplines.first().name)
        assertEquals(1, vm.uiState.value.slotsByCourseId[c1.courseId]?.size)

        // Busca por departamento/sigla
        vm.onSearchQueryChange("decom")
        assertEquals(1, vm.uiState.value.disciplines.size)
        assertEquals("Programação Funcional", vm.uiState.value.disciplines.first().name)

        // Limpa busca
        vm.onSearchQueryChange("")
        assertEquals(2, vm.uiState.value.disciplines.size)

        // Zero chamadas extras ao repositório durante todas as digitações
        assertEquals(0, counting.searchCampusItemsCalls.get())
        assertEquals(listCallsBefore, counting.listDisciplinesCalls.get())
        assertEquals(slotCallsBefore, counting.listCourseSlotsCalls.get())
    }

    @Test
    fun createCourseWithConflictingInitialSlot_rollsBackCourseCreation() {
        val repo = InMemoryCampusRepository()
        repo.saveStudentProfile(StudentProfile(activeSemester = "2026.2", onboardingCompleted = true))
        val vm = DisciplinesViewModel(
            repository = repo,
            observerDispatcher = Dispatchers.Unconfined
        )

        val first = vm.createCourse(
            departmentId = "decom",
            name = "Compiladores",
            professor = "Prof. Carlos",
            workloadHours = 60,
            initialSlot = InitialCourseSlotInput(
                dayOfWeek = 1,
                startTime = "08:00",
                endTime = "09:40",
                building = "ICEB",
                room = "204",
                shortLocation = "ICEB-204"
            )
        )
        assertTrue(first.isSuccess)
        assertEquals(1, vm.uiState.value.disciplines.size)

        // Segundo curso no mesmo horário deve falhar e fazer rollback da disciplina criada
        val conflict = vm.createCourse(
            departmentId = "demat",
            name = "Álgebra Linear",
            professor = "Prof. André",
            workloadHours = 60,
            initialSlot = InitialCourseSlotInput(
                dayOfWeek = 1,
                startTime = "08:30",
                endTime = "10:00",
                building = "ICEB",
                room = "102",
                shortLocation = "ICEB-102"
            )
        )
        assertTrue(conflict.isFailure)
        assertEquals(1, vm.uiState.value.disciplines.size)
        assertEquals(1, repo.listDisciplines("2026.2", null).size)
    }

    @Test
    fun asyncCoalescingPersistence_coalescesBurstMutationsAndFlushesLatestState() {
        val stateFile = File(tempFolder.root, "async_coalesce_state.json")
        val persistCount = AtomicInteger(0)
        val firstWriteStarted = CountDownLatch(1)
        val releaseFirstWrite = CountDownLatch(1)

        val repo = InMemoryCampusRepository(
            stateFile = stateFile,
            asyncPersistence = true,
            onStatePersisted = {
                val count = persistCount.incrementAndGet()
                if (count == 1) {
                    firstWriteStarted.countDown()
                    releaseFirstWrite.await(3, TimeUnit.SECONDS)
                }
            }
        )

        // Primeira mutação dispara a gravação #1 em IO
        repo.saveStudentProfile(
            StudentProfile(fullName = "Estudante 0", activeSemester = "2026.2", onboardingCompleted = true)
        )
        assertTrue("Gravação inicial deveria iniciar em IO", firstWriteStarted.await(3, TimeUnit.SECONDS))

        // Rajada de 15 mutações enquanto a gravação #1 ainda está bloqueada no callback
        for (i in 1..15) {
            repo.createCourse("2026.2", "decom", "Disciplina $i", "Docente $i", 60)
        }
        releaseFirstWrite.countDown()

        // flush() drena de forma síncrona o último snapshot coalescido
        repo.flush()

        assertTrue(stateFile.exists())
        assertTrue(stateFile.readText(Charsets.UTF_8).startsWith(CampusCryptoEngine.STATE_PREFIX))
        // 16 mutações totais devem ter sido coalescidas em muito menos que 16 gravações em disco
        assertTrue(
            "Esperava coalescência (< 10 gravações para 16 mutações), mas teve ${persistCount.get()}",
            persistCount.get() < 10
        )

        // Recarrega do disco e verifica que TODAS as 15 disciplinas estão intactas
        val reloaded = InMemoryCampusRepository(stateFile = stateFile)
        assertEquals(15, reloaded.listDisciplines("2026.2", null).size)
        assertEquals("Estudante 0", reloaded.getStudentProfile().fullName)
    }

    @Test
    fun asyncPersistence_logoutWipeDiscardsPendingWritesAndDoesNotResurrectFile() {
        val stateFile = File(tempFolder.root, "async_logout_state.json")
        val repo = InMemoryCampusRepository(
            stateFile = stateFile,
            asyncPersistence = true
        )
        for (i in 1..5) {
            repo.createCourse("2026.2", "decom", "Curso $i", "Prof $i", 60)
        }

        // Export deve drenar via flush()
        val snapshotJson = repo.exportFullAccountSnapshotJson()
        assertTrue(snapshotJson.contains("Curso 5"))
        assertTrue(stateFile.exists())

        // Logout limpa tudo e descarta pendências sem recriar stateFile
        repo.wipeAllUserDataForLogout()
        repo.flush()
        assertFalse(stateFile.exists())
        assertNotNull(repo.getStudentProfile())
        assertFalse(repo.getStudentProfile().onboardingCompleted)
    }

    @Test
    fun dismissDisciplineDetail_andSearchQuery_arePreservedAcrossExternalMutations() {
        val repo = InMemoryCampusRepository()
        val c1 = repo.createCourse("2026.2", "decom", "Estrutura de Dados", "Prof. Carlos", 60)
        repo.createCourse("2026.2", "decom", "Álgebra Linear", "Prof. Maria", 60)

        val vm = DisciplinesViewModel(
            repository = repo,
            observerDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )

        vm.openDisciplineDetail(c1.courseId)
        assertNotNull(vm.uiState.value.activeDetail)
        vm.dismissDisciplineDetail()
        assertNull(vm.uiState.value.activeDetail)

        vm.onSearchQueryChange("Estrutura")
        assertEquals("Estrutura", vm.uiState.value.searchQuery)

        // Mutação externa dispara refreshDisciplinesAndDetail()
        repo.createCommitment("Reunião", "", "2026-08-25", "10:00", "11:00", "ICEB")

        assertNull("Detalhe fechado não deve reabrir após mutação externa", vm.uiState.value.activeDetail)
        assertEquals("Busca ativa deve ser preservada", "Estrutura", vm.uiState.value.searchQuery)
        assertEquals(1, vm.uiState.value.disciplines.size)
    }
}
