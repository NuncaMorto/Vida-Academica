package br.ufop.campus

import android.content.SharedPreferences
import br.ufop.campus.core.curriculum.DynamicCourseNode
import br.ufop.campus.core.curriculum.DynamicCourseOverride
import br.ufop.campus.core.curriculum.DynamicCourseRoleOverride
import br.ufop.campus.core.curriculum.DynamicCourseStatus
import br.ufop.campus.core.curriculum.DynamicCurriculumCatalog
import br.ufop.campus.core.curriculum.DynamicCurriculumMatrix
import br.ufop.campus.core.curriculum.DynamicEnrollmentRequestStatus
import br.ufop.campus.core.curriculum.DynamicGridEngine
import br.ufop.campus.core.curriculum.DynamicGridRuleSettings
import br.ufop.campus.core.curriculum.DynamicGridSummary
import br.ufop.campus.core.curriculum.DynamicGridToggleAction
import br.ufop.campus.core.curriculum.DynamicSeatRequestType
import br.ufop.campus.core.curriculum.DynamicSemesterTerm
import br.ufop.campus.core.curriculum.UfopCourseCurriculum
import br.ufop.campus.core.curriculum.UfopCurriculumCatalog
import br.ufop.campus.core.curriculum.UfopCurriculumSubject
import br.ufop.campus.core.ffi.CampusEngineBridgeRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import br.ufop.campus.core.security.CampusCryptoEngine
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.spec.SecretKeySpec

class DynamicCurriculumGridTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setUpCryptoKey() {
        UfopCurriculumCatalog.setCachedCoursesForTesting(null)
        UfopCurriculumCatalog.setCachedLegacyCatalogForTesting(null)
        DynamicCurriculumCatalog.clearCachesForTesting()
        val syntheticKeyBytes = ByteArray(32) { idx -> (0x5A xor (idx * 13 + 5)).toByte() }
        CampusCryptoEngine.setTestKeyOverrideForJvm(SecretKeySpec(syntheticKeyBytes, "AES"))
    }

    @After
    fun tearDownCryptoKey() {
        CampusCryptoEngine.setTestKeyOverrideForJvm(null)
        UfopCurriculumCatalog.setCachedCoursesForTesting(null)
        UfopCurriculumCatalog.setCachedLegacyCatalogForTesting(null)
        DynamicCurriculumCatalog.clearCachesForTesting()
    }

    @Test
    fun catalog_engControleAutomacao2023_hasExactTotalsPrerequisitesAndNoCycles() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2024_1
        assertEquals("eng_controle_automacao_2024_1", matrix.id)
        assertEquals("Eng. de Controle e Automação", matrix.courseName)
        assertEquals("2024/1 · Currículo 2", matrix.curriculumLabel)
        assertEquals(listOf("eng_controle_automacao_2023"), matrix.legacyIds)
        assertEquals(10, matrix.totalPeriods)
        assertEquals(640, matrix.requiredActivitiesHours)
        assertEquals(3610, matrix.totalCourseHours)
        assertEquals(54, matrix.courses.size)

        val mandatory = matrix.courses.filter { !it.isElective }
        val electives = matrix.courses.filter { it.isElective }
        assertEquals(49, mandatory.size)
        assertEquals(5, electives.size)
        assertEquals(2670, mandatory.sumOf { it.workloadHours })
        assertEquals(300, electives.sumOf { it.workloadHours })
        assertEquals(2970, matrix.totalGridHours)
        assertEquals(matrix.totalCourseHours, matrix.totalGridHours + matrix.requiredActivitiesHours)

        val byCode = matrix.courses.associateBy { it.code }
        assertEquals(54, byCode.size)
        assertTrue(matrix.courses.all { it.period in 1..10 })

        // Todos os pré-requisitos existem na própria matriz e aparecem em períodos anteriores
        matrix.courses.forEach { course ->
            course.prerequisites.forEach { prereqCode ->
                val prereqNode = byCode[prereqCode]
                assertNotNull("Pré-requisito inexistente: $prereqCode em ${course.code}", prereqNode)
                assertTrue(
                    "Pré-requisito $prereqCode deveria estar em período anterior ao de ${course.code}",
                    prereqNode!!.period < course.period
                )
            }
        }

        // Verificação explícita de ausência de ciclos via busca em profundidade
        val visitState = mutableMapOf<String, Int>() // 0=unvisited, 1=visiting, 2=visited
        fun hasCycle(code: String): Boolean {
            when (visitState[code] ?: 0) {
                1 -> return true
                2 -> return false
            }
            visitState[code] = 1
            val node = byCode[code] ?: return false
            for (prereq in node.prerequisites) {
                if (hasCycle(prereq)) return true
            }
            visitState[code] = 2
            return false
        }
        assertFalse(matrix.courses.any { hasCycle(it.code) })

        assertEquals(matrix, DynamicCurriculumCatalog.defaultMatrix)
        assertEquals(matrix, DynamicCurriculumCatalog.findById("eng_controle_automacao_2023"))
        assertEquals(matrix, DynamicCurriculumCatalog.findById("eng_controle_automacao_2024_1"))
    }

    @Test
    fun catalog_engControleAutomacao2026_1_hasExactTotalsPrerequisitesAndNoCycles() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2026_1
        assertEquals("eng_controle_automacao_2026_1", matrix.id)
        assertEquals("Eng. de Controle e Automação", matrix.courseName)
        assertEquals("2026/1 · Currículo 3", matrix.curriculumLabel)
        assertEquals(DynamicSemesterTerm(2026, 1), matrix.effectiveFrom)
        assertEquals(10, matrix.totalPeriods)
        assertEquals(510, matrix.requiredActivitiesHours)
        assertEquals(3390, matrix.totalCourseHours)
        assertEquals(55, matrix.courses.size)

        val mandatory = matrix.courses.filter { !it.isElective }
        val electives = matrix.courses.filter { it.isElective }
        assertEquals(52, mandatory.size)
        assertEquals(3, electives.size)
        assertEquals(2700, mandatory.sumOf { it.workloadHours })
        assertEquals(180, electives.sumOf { it.workloadHours })
        assertEquals(2880, matrix.totalGridHours)
        assertEquals(matrix.totalCourseHours, matrix.totalGridHours + matrix.requiredActivitiesHours)

        val byCode = matrix.courses.associateBy { it.code }
        assertEquals(55, byCode.size)
        matrix.courses.forEach { course ->
            course.prerequisites.forEach { prereq ->
                assertTrue("Prerequisite $prereq of ${course.code} must exist in matrix", byCode.containsKey(prereq))
                val prereqNode = byCode.getValue(prereq)
                assertTrue(
                    "Prerequisite $prereq (${prereqNode.period}) must precede ${course.code} (${course.period})",
                    prereqNode.period < course.period
                )
            }
        }

        val cat425 = byCode.getValue("CAT425")
        assertEquals(2000, cat425.minHoursRequired)
        val cat491 = byCode.getValue("CAT491")
        assertEquals(listOf("CAT425"), cat491.prerequisites)

        val visited = HashMap<String, Int>()
        fun hasCycle(code: String): Boolean {
            when (visited[code]) {
                1 -> return true
                2 -> return false
            }
            visited[code] = 1
            val node = byCode.getValue(code)
            if (node.prerequisites.any { hasCycle(it) }) return true
            visited[code] = 2
            return false
        }
        assertFalse(matrix.courses.any { hasCycle(it.code) })
        assertEquals(matrix, DynamicCurriculumCatalog.findById("eng_controle_automacao_2026_1"))
    }

    @Test
    fun resolveMatrixForStudent_selectsApplicableVersionByEntrySemester() {
        val r24 = DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = "Engenharia de Controle e Automação",
            registrationNumber = "24.1.4001",
            earliestTranscriptSemester = null
        )
        assertEquals("eng_controle_automacao_2024_1", r24.matrix.id)
        assertTrue(r24.isCourseMatched)
        assertTrue(r24.isExactVersionMatch)

        val r25 = DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = "AUT",
            registrationNumber = "25.2.9999",
            earliestTranscriptSemester = null
        )
        assertEquals("eng_controle_automacao_2024_1", r25.matrix.id)
        assertTrue(r25.isExactVersionMatch)

        val r26 = DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = "Eng. de Controle e Automação",
            registrationNumber = "26.1.1234",
            earliestTranscriptSemester = null
        )
        assertEquals("eng_controle_automacao_2026_1", r26.matrix.id)
        assertTrue(r26.isCourseMatched)
        assertTrue(r26.isExactVersionMatch)

        val rTx24 = DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = "Engenharia de Controle e Automação",
            registrationNumber = "",
            earliestTranscriptSemester = "2024.1"
        )
        assertEquals("eng_controle_automacao_2024_1", rTx24.matrix.id)
        assertTrue(rTx24.isExactVersionMatch)

        val rLegacy = DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = "Engenharia de Controle e Automação",
            registrationNumber = "22.2.1000",
            earliestTranscriptSemester = null
        )
        assertEquals("eng_controle_automacao_2024_1", rLegacy.matrix.id)
        assertTrue(rLegacy.isCourseMatched)
        assertFalse(rLegacy.isExactVersionMatch)
        assertNotNull(rLegacy.note)
    }

    @Test
    fun loadCompletedCodesWithLegacyFallback_migratesProgressFrom2023Key() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2024_1
        val legacyOnlyStore = mapOf(
            "eng_controle_automacao_2023" to setOf("BCC701", "MTM122")
        )
        assertEquals(
            setOf("BCC701", "MTM122"),
            DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(matrix) { legacyOnlyStore[it] ?: emptySet() }
        )

        val migratedStore = mapOf(
            "eng_controle_automacao_2024_1" to setOf("BCC701", "BCC702"),
            "eng_controle_automacao_2023" to setOf("MTM122")
        )
        assertEquals(
            setOf("BCC701", "BCC702"),
            DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(matrix) { migratedStore[it] ?: emptySet() }
        )
    }

    @Test
    fun progressionFlow_unlocksPeriodsAndTccSequentially() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2023
        var completed = emptySet<String>()

        // Estado inicial: BCC702 bloqueada, BCC701 e CAT490 disponíveis, CAT491 bloqueada
        assertEquals(DynamicCourseStatus.AVAILABLE, DynamicGridEngine.statusOf(matrix, "BCC701", completed))
        assertEquals(DynamicCourseStatus.LOCKED, DynamicGridEngine.statusOf(matrix, "BCC702", completed))
        assertEquals(DynamicCourseStatus.AVAILABLE, DynamicGridEngine.statusOf(matrix, "CAT490", completed))
        assertEquals(DynamicCourseStatus.LOCKED, DynamicGridEngine.statusOf(matrix, "CAT491", completed))

        // BCC701 -> libera BCC702
        val bcc701Toggle = DynamicGridEngine.toggleCourse(matrix, "BCC701", completed)
        assertEquals(DynamicGridToggleAction.MARKED_COMPLETED, bcc701Toggle.action)
        completed = bcc701Toggle.updatedCompletedCodes
        assertEquals(DynamicCourseStatus.COMPLETED, DynamicGridEngine.statusOf(matrix, "BCC701", completed))
        assertEquals(DynamicCourseStatus.AVAILABLE, DynamicGridEngine.statusOf(matrix, "BCC702", completed))

        // Conclui restante do 1º período -> 300h, 10%, libera FIS106 e MTM123
        listOf("CSO117", "MTM122", "MTM730", "QUI701").forEach { code ->
            val res = DynamicGridEngine.toggleCourse(matrix, code, completed)
            assertEquals(DynamicGridToggleAction.MARKED_COMPLETED, res.action)
            completed = res.updatedCompletedCodes
        }
        val summaryP1 = DynamicGridEngine.summarize(matrix, completed)
        assertEquals(300, summaryP1.completedHours)
        assertEquals(2970, summaryP1.totalGridHours)
        assertEquals(10, summaryP1.completionPercent)
        assertEquals(5, summaryP1.completedCount)
        assertEquals(DynamicCourseStatus.AVAILABLE, DynamicGridEngine.statusOf(matrix, "FIS106", completed))
        assertEquals(DynamicCourseStatus.AVAILABLE, DynamicGridEngine.statusOf(matrix, "MTM123", completed))

        // Conclui 2º período -> 600h, 20%, libera FIS107, FIS108, FIS109, MTM124, MTM125, BCC720, BCC740
        listOf("ARQ205", "BCC702", "EST202", "FIS106", "MTM123").forEach { code ->
            val res = DynamicGridEngine.toggleCourse(matrix, code, completed)
            assertEquals(DynamicGridToggleAction.MARKED_COMPLETED, res.action)
            completed = res.updatedCompletedCodes
        }
        val summaryP1P2 = DynamicGridEngine.summarize(matrix, completed)
        assertEquals(600, summaryP1P2.completedHours)
        assertEquals(20, summaryP1P2.completionPercent)
        assertEquals(10, summaryP1P2.completedCount)
        listOf("FIS107", "FIS108", "FIS109", "MTM124", "MTM125", "BCC720", "BCC740").forEach { unlocked ->
            assertEquals(
                "$unlocked deveria estar disponível após 1º e 2º períodos",
                DynamicCourseStatus.AVAILABLE,
                DynamicGridEngine.statusOf(matrix, unlocked, completed)
            )
        }

        // CAT490 -> libera CAT491
        val cat490Toggle = DynamicGridEngine.toggleCourse(matrix, "CAT490", completed)
        assertEquals(DynamicGridToggleAction.MARKED_COMPLETED, cat490Toggle.action)
        completed = cat490Toggle.updatedCompletedCodes
        assertEquals(DynamicCourseStatus.AVAILABLE, DynamicGridEngine.statusOf(matrix, "CAT491", completed))
    }

    @Test
    fun clickingBlockedCourse_returnsExactMissingPrerequisitesAndLeavesSetUnchanged() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2023

        // BCC702 sem BCC701
        val blockedBcc702 = DynamicGridEngine.toggleCourse(matrix, "BCC702", emptySet())
        assertEquals(DynamicGridToggleAction.BLOCKED_BY_PREREQUISITES, blockedBcc702.action)
        assertEquals("BCC702", blockedBcc702.affectedCode)
        assertEquals(listOf("BCC701"), blockedBcc702.missingPrerequisites)
        assertEquals(emptySet<String>(), blockedBcc702.updatedCompletedCodes)

        // FIS106 com MTM122 concluída, mas sem MTM730
        val currentWithMtm122 = setOf("MTM122")
        val blockedFis106 = DynamicGridEngine.toggleCourse(matrix, "FIS106", currentWithMtm122)
        assertEquals(DynamicGridToggleAction.BLOCKED_BY_PREREQUISITES, blockedFis106.action)
        assertEquals("FIS106", blockedFis106.affectedCode)
        assertEquals(listOf("MTM730"), blockedFis106.missingPrerequisites)
        assertEquals(currentWithMtm122, blockedFis106.updatedCompletedCodes)
    }

    @Test
    fun unmarkingRootCourse_cascadesTransitivelyWithoutRemovingIndependentCourses() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2023
        var completed = emptySet<String>()

        // Marca cadeia BCC701 -> BCC702 -> BCC720 -> BCC721 -> BCC425 -> BCC722 + BCC740 + BCC760 + BCC342
        listOf("BCC701", "BCC702", "BCC720", "BCC721", "BCC425", "BCC722", "BCC740", "BCC760", "BCC342").forEach { code ->
            val step = DynamicGridEngine.toggleCourse(matrix, code, completed)
            assertEquals("Falha ao marcar $code", DynamicGridToggleAction.MARKED_COMPLETED, step.action)
            completed = step.updatedCompletedCodes
        }
        assertEquals(9, completed.size)

        // Desmarca BCC701: deve remover BCC701 + 7 dependentes transitivos e preservar BCC760
        val unmarkResult = DynamicGridEngine.toggleCourse(matrix, "BCC701", completed)
        assertEquals(DynamicGridToggleAction.UNMARKED_WITH_CASCADE, unmarkResult.action)
        assertEquals("BCC701", unmarkResult.affectedCode)
        assertEquals(
            listOf("BCC342", "BCC425", "BCC702", "BCC720", "BCC721", "BCC722", "BCC740"),
            unmarkResult.cascadeRemovedCodes
        )
        assertEquals(setOf("BCC760"), unmarkResult.updatedCompletedCodes)
    }

    @Test
    fun sanitizeCompleted_respectsMinHoursRequiredWithoutSelfBootstrap() {
        val customMatrix = DynamicCurriculumMatrix(
            id = "custom_min_hours",
            courseName = "Teste Horas Mínimas",
            curriculumLabel = "Teste",
            totalPeriods = 2,
            requiredActivitiesHours = 0,
            totalCourseHours = 120,
            courses = listOf(
                DynamicCourseNode("BAS101", "Base", 60, 1),
                DynamicCourseNode("ADV201", "Avançada", 60, 2, minHoursRequired = 60)
            )
        )

        // Sem BAS101, ADV201 (60h) não pode satisfazer seu próprio requisito de 60h
        assertEquals(emptySet<String>(), DynamicGridEngine.sanitizeCompleted(customMatrix, setOf("ADV201")))
        val blocked = DynamicGridEngine.toggleCourse(customMatrix, "ADV201", emptySet())
        assertEquals(DynamicGridToggleAction.BLOCKED_BY_PREREQUISITES, blocked.action)
        assertEquals(60, blocked.missingHours)

        // Com BAS101 concluída (60h), ADV201 desbloqueia
        assertEquals(
            setOf("BAS101", "ADV201"),
            DynamicGridEngine.sanitizeCompleted(customMatrix, setOf("BAS101", "ADV201"))
        )
    }

    @Test
    fun repositoryPersistenceBackupCompatSnapshotAndLogoutWipe_workEndToEnd() {
        val stateFile = File(tempFolder.root, "dynamic_grid_state.json")
        val matrixId = DynamicCurriculumCatalog.engControleAutomacao2023.id
        val savedCodes = setOf("bcc701", "mtm122", "cat490")

        val repo1 = InMemoryCampusRepository(stateFile = stateFile)
        repo1.saveDynamicGridCompletedCodes(matrixId, savedCodes)
        assertEquals(setOf("BCC701", "MTM122", "CAT490"), repo1.getDynamicGridCompletedCodes(matrixId))
        assertEquals(mapOf(matrixId to setOf("BCC701", "MTM122", "CAT490")), repo1.getDynamicGridAllCompleted())

        // Arquivo criptografado no disco (UFOPENC1:) e preservado após cold restart
        val rawPersisted = stateFile.readText(Charsets.UTF_8)
        assertTrue(rawPersisted.startsWith(CampusCryptoEngine.STATE_PREFIX))
        val repo2 = InMemoryCampusRepository(stateFile = stateFile)
        assertEquals(setOf("BCC701", "MTM122", "CAT490"), repo2.getDynamicGridCompletedCodes(matrixId))

        // Export & Restore de snapshot completo preserva a grade dinâmica
        val snapshotJson = repo2.exportFullAccountSnapshotJson()
        val parsedSnapshot = JSONObject(snapshotJson)
        assertTrue(parsedSnapshot.has("dynamicGridCompletedByMatrix"))

        val repoFromSnapshot = InMemoryCampusRepository()
        assertTrue(repoFromSnapshot.restoreFullAccountSnapshotJson(snapshotJson))
        assertEquals(setOf("BCC701", "MTM122", "CAT490"), repoFromSnapshot.getDynamicGridCompletedCodes(matrixId))

        // Retrocompatibilidade com backup legado v1.9.7 sem a chave "dynamicGridCompletedByMatrix"
        val legacyFile = File(tempFolder.root, "legacy_v197_state.json")
        legacyFile.writeText(
            """
            {
              "schemaVersion": 5,
              "activeCampusId": "op_cruzeiro",
              "studentProfile": {
                "fullName": "Estudante Legado",
                "activeSemester": "2026.2",
                "onboardingCompleted": true
              },
              "courses": []
            }
            """.trimIndent(),
            Charsets.UTF_8
        )
        val legacyRepo = InMemoryCampusRepository(stateFile = legacyFile)
        assertEquals(emptySet<String>(), legacyRepo.getDynamicGridCompletedCodes(matrixId))
        assertTrue(legacyRepo.getDynamicGridAllCompleted().isEmpty())

        // Bridge repository delega e persiste corretamente
        val bridgeStateFile = File(tempFolder.root, "bridge_dynamic_grid_state.json")
        val bridge = CampusEngineBridgeRepository(dbPath = null, stateFile = bridgeStateFile)
        bridge.saveDynamicGridCompletedCodes(matrixId, setOf("BCC701", "BCC702"))
        assertEquals(setOf("BCC701", "BCC702"), bridge.getDynamicGridCompletedCodes(matrixId))
        assertEquals(mapOf(matrixId to setOf("BCC701", "BCC702")), bridge.getDynamicGridAllCompleted())

        // wipeAllUserDataForLogout limpa a grade dinâmica
        repo2.wipeAllUserDataForLogout()
        assertTrue(repo2.getDynamicGridCompletedCodes(matrixId).isEmpty())
        assertTrue(repo2.getDynamicGridAllCompleted().isEmpty())
    }

    @Test
    fun orientationPreferences_persistHorizontalDefaultAndClearOnLogout() {
        val prefs = InMemorySharedPreferences()

        assertTrue(CampusRepositoryHolder.loadDynamicGridIsHorizontalFromPrefs(null))
        assertTrue(CampusRepositoryHolder.loadDynamicGridIsHorizontalFromPrefs(prefs))

        assertFalse(CampusRepositoryHolder.saveDynamicGridIsHorizontalToPrefs(prefs, isHorizontal = false))
        assertFalse(CampusRepositoryHolder.loadDynamicGridIsHorizontalFromPrefs(prefs))
        assertEquals("VERTICAL", prefs.getString(CampusRepositoryHolder.KEY_DYNAMIC_GRID_ORIENTATION, null))

        assertTrue(CampusRepositoryHolder.saveDynamicGridIsHorizontalToPrefs(prefs, isHorizontal = true))
        assertTrue(CampusRepositoryHolder.loadDynamicGridIsHorizontalFromPrefs(prefs))
        assertEquals("HORIZONTAL", prefs.getString(CampusRepositoryHolder.KEY_DYNAMIC_GRID_ORIENTATION, null))

        CampusRepositoryHolder.clearAllLocalPreferencesFromPrefs(prefs)
        assertTrue(CampusRepositoryHolder.loadDynamicGridIsHorizontalFromPrefs(prefs))
    }

    private fun locateCurriculumAssetJsonFile(): File {
        val userDir = System.getProperty("user.dir").orEmpty()
        val relativePaths = listOf(
            "src/main/assets/ufop_matrizes_2026_2.json",
            "app/src/main/assets/ufop_matrizes_2026_2.json",
            "android-app/app/src/main/assets/ufop_matrizes_2026_2.json"
        )
        val candidates = buildList {
            relativePaths.forEach { add(File(it)) }
            if (userDir.isNotBlank()) {
                val baseDir = File(userDir)
                relativePaths.forEach { add(File(baseDir, it)) }
            }
        }
        return candidates.firstOrNull { it.isFile }
            ?: throw IllegalStateException(
                "Could not locate ufop_matrizes_2026_2.json from user.dir='$userDir' / cwd='${File(".").absolutePath}'"
            )
    }

    private fun loadAllCatalogCoursesFromAsset(): List<UfopCourseCurriculum> {
        val jsonText = locateCurriculumAssetJsonFile().readText(Charsets.UTF_8)
        return UfopCurriculumCatalog.loadFromJsonString(jsonText)
    }

    private fun hasCycleInMatrix(matrix: DynamicCurriculumMatrix): Boolean {
        val byCode = matrix.courses.associateBy { it.code.uppercase() }
        val visitState = HashMap<String, Int>(matrix.courses.size)
        fun dfs(code: String): Boolean {
            when (visitState[code]) {
                1 -> return true
                2 -> return false
            }
            visitState[code] = 1
            val node = byCode[code] ?: return false
            for (prereq in node.prerequisites) {
                if (dfs(prereq.uppercase())) return true
            }
            visitState[code] = 2
            return false
        }
        return matrix.courses.any { dfs(it.code.uppercase()) }
    }

    @Test
    fun catalogJson_convertsAll48DetailedCoursesToValidAcyclicMatrices() {
        val courses = loadAllCatalogCoursesFromAsset()
        assertEquals(54, courses.size)

        val detailedCourses = courses.filter { it.subjects.isNotEmpty() }
        val pendingCourses = courses.filter { it.subjects.isEmpty() }
        assertEquals(48, detailedCourses.size)
        assertEquals(6, pendingCourses.size)

        pendingCourses.forEach { pending ->
            assertNull(
                "Curso sem detalhamento ${pending.code} deveria retornar null",
                DynamicCurriculumCatalog.fromCourseCurriculum(pending)
            )
        }

        val converted = detailedCourses.map { course ->
            val matrix = DynamicCurriculumCatalog.fromCourseCurriculum(course)
            assertNotNull("Curso detalhado ${course.code} deveria converter", matrix)
            matrix!!
        }
        assertEquals(48, converted.size)
        assertEquals(48, converted.map { it.id }.distinct().size)

        converted.forEach { matrix ->
            assertTrue("Matriz ${matrix.id} deve ter totalPeriods >= 1", matrix.totalPeriods >= 1)
            assertTrue("Matriz ${matrix.id} deve possuir disciplinas", matrix.courses.isNotEmpty())
            val byCode = matrix.courses.associateBy { it.code.uppercase() }
            assertEquals("Códigos únicos esperados em ${matrix.id}", matrix.courses.size, byCode.size)
            assertTrue(
                "Períodos inválidos em ${matrix.id}",
                matrix.courses.all { it.period in 1..matrix.totalPeriods }
            )
            assertEquals(
                "Fechamento de horas divergente em ${matrix.id}",
                matrix.totalCourseHours,
                matrix.totalGridHours + matrix.requiredActivitiesHours
            )
            matrix.courses.forEach { node ->
                node.prerequisites.forEach { prereq ->
                    assertTrue(
                        "Pré-requisito inexistente '$prereq' em ${matrix.id}:${node.code}",
                        byCode.containsKey(prereq.uppercase())
                    )
                    assertFalse(
                        "Auto-referência proibida em ${matrix.id}:${node.code}",
                        prereq.equals(node.code, ignoreCase = true)
                    )
                }
            }
            assertFalse("Ciclo detectado em ${matrix.id}", hasCycleInMatrix(matrix))
        }

        // buildAllMatrices preserva as 2 matrizes curadas de AUT e adiciona os outros 47 cursos sem duplicar AUT
        val allMerged = DynamicCurriculumCatalog.buildAllMatrices(courses)
        assertEquals(49, allMerged.size)
        assertEquals(2, allMerged.count { it.courseCode.equals("AUT", ignoreCase = true) })
        assertTrue(allMerged.all { !hasCycleInMatrix(it) })
        assertNotNull(DynamicCurriculumCatalog.findById("ufop_far_2026_2", courses))
        assertNotNull(DynamicCurriculumCatalog.findById("eng_controle_automacao_2023", courses))
    }

    @Test
    fun fromCourseCurriculum_preventsCyclesHandlesPeriodZeroAndParsesMinHours() {
        val syntheticCourse = UfopCourseCurriculum(
            code = "TST",
            name = "Curso Teste DAG",
            degree = "Bacharelado",
            campus = "Ouro Preto",
            curriculumVersion = "2026/2 (currículo 1)",
            chMandatory = 180,
            chOptional = 90,
            chElective = 60,
            chExtension = 0,
            chActivities = 100,
            chTotal = 430,
            status = "Coletada",
            subjects = listOf(
                UfopCurriculumSubject(
                    code = "TST101",
                    name = "Disciplina A",
                    departmentId = "detst",
                    departmentCode = "DETST",
                    period = 1,
                    type = "Obrigatória",
                    chs = 60,
                    che = 0,
                    cha = 72,
                    weeklyTheory = 4,
                    weeklyPractice = 0,
                    prerequisites = listOf("TST102", "TST101", "EXT999")
                ),
                UfopCurriculumSubject(
                    code = "TST102",
                    name = "Disciplina B",
                    departmentId = "detst",
                    departmentCode = "DETST",
                    period = 2,
                    type = "Obrigatória",
                    chs = 60,
                    che = 0,
                    cha = 72,
                    weeklyTheory = 4,
                    weeklyPractice = 0,
                    prerequisites = listOf("TST101", "2000h")
                ),
                UfopCurriculumSubject(
                    code = "TST999",
                    name = "Disciplina Obrigatória Sem Período",
                    departmentId = "detst",
                    departmentCode = "DETST",
                    period = 0,
                    type = "Obrigatória",
                    chs = 60,
                    che = 0,
                    cha = 72,
                    weeklyTheory = 4,
                    weeklyPractice = 0,
                    prerequisites = listOf("1500 horas")
                ),
                UfopCurriculumSubject(
                    code = "ATV100",
                    name = "Atividade Complementar",
                    departmentId = "detst",
                    departmentCode = "DETST",
                    period = 2,
                    type = "Atividade",
                    chs = 100,
                    che = 0,
                    cha = 120,
                    weeklyTheory = 0,
                    weeklyPractice = 0,
                    prerequisites = emptyList()
                )
            )
        )

        val matrix = DynamicCurriculumCatalog.fromCourseCurriculum(syntheticCourse)!!
        assertEquals("ufop_tst_2026_2_c1", matrix.id)
        assertEquals(listOf("ufop_tst_2026_2"), matrix.legacyIds)
        assertEquals("2026/2 · Currículo 1", matrix.curriculumLabel)
        assertEquals(2, matrix.totalPeriods)
        assertEquals(100, matrix.requiredActivitiesHours)
        assertEquals(430, matrix.totalCourseHours)
        assertEquals(330, matrix.totalGridHours)
        assertFalse("Grafo convertido precisa ser acíclico", hasCycleInMatrix(matrix))

        val byCode = matrix.courses.associateBy { it.code }
        assertFalse(byCode.containsKey("ATV100"))
        assertEquals(2, byCode.getValue("TST999").period)
        assertEquals(1500, byCode.getValue("TST999").minHoursRequired)
        assertEquals(2000, byCode.getValue("TST102").minHoursRequired)
        assertFalse(byCode.getValue("TST101").prerequisites.contains("TST101"))
        assertFalse(byCode.getValue("TST101").prerequisites.contains("EXT999"))

        assertEquals(listOf("OPT001", "OPT002", "ELT001"), matrix.courses.filter { it.isElective }.map { it.code })
        assertEquals(60, byCode.getValue("OPT001").workloadHours)
        assertEquals(30, byCode.getValue("OPT002").workloadHours)
        assertEquals(60, byCode.getValue("ELT001").workloadHours)
    }

    @Test
    fun resolveMatrixForStudent_resolvesFarmaciaCampusDisambiguationAndPendingCourses() {
        val courses = loadAllCatalogCoursesFromAsset()

        // 1. Farmácia: com acento, sem acento e por código FAR
        listOf("Farmácia", "Farmacia", "FAR").forEach { query ->
            val res = DynamicCurriculumCatalog.resolveMatrixForStudent(
                courseName = query,
                registrationNumber = "25.1.1000",
                earliestTranscriptSemester = null,
                catalogCourses = courses,
                campusHint = "Ouro Preto"
            )
            assertTrue("Query '$query' deveria resolver curso", res.isCourseMatched)
            assertEquals("ufop_far_2026_2_c5", res.matrix.id)
            assertEquals(listOf("ufop_far_2026_2"), res.matrix.legacyIds)
            assertEquals("FAR", res.matrix.courseCode)
            assertEquals("Farmácia", res.matrix.courseName)
            assertEquals("2026/2 · Currículo 5", res.matrix.curriculumLabel)
            assertEquals(9, res.matrix.totalPeriods)
            assertEquals(3750, res.matrix.totalGridHours)
            assertEquals(135, res.matrix.requiredActivitiesHours)
            assertEquals(3885, res.matrix.totalCourseHours)
            assertEquals(66, res.matrix.courses.size)
            assertEquals(60, res.matrix.courses.count { !it.isElective })
            assertEquals(6, res.matrix.courses.count { it.isElective })
        }

        // Simula progressão em Farmácia: CBI114 -> CBI107
        val farMatrix = DynamicCurriculumCatalog.findById("ufop_far_2026_2", courses)!!
        assertEquals(DynamicCourseStatus.AVAILABLE, DynamicGridEngine.statusOf(farMatrix, "CBI114", emptySet()))
        val toggleCbi114 = DynamicGridEngine.toggleCourse(farMatrix, "CBI114", emptySet())
        assertEquals(DynamicGridToggleAction.MARKED_COMPLETED, toggleCbi114.action)
        val cbi107Node = farMatrix.courses.firstOrNull { "CBI114" in it.prerequisites }
        if (cbi107Node != null) {
            assertEquals(DynamicCourseStatus.LOCKED, DynamicGridEngine.statusOf(farMatrix, cbi107Node.code, emptySet()))
        }

        // 2. Desambiguação por campus: Engenharia de Produção (Ouro Preto vs João Monlevade)
        val prodJm = DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = "Engenharia de Produção",
            registrationNumber = "25.1.2000",
            catalogCourses = courses,
            campusHint = "João Monlevade"
        )
        assertTrue(prodJm.isCourseMatched)
        assertEquals("PJM", prodJm.matrix.courseCode)

        val prodOp = DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = "Engenharia de Produção",
            registrationNumber = "25.1.2000",
            catalogCourses = courses,
            campusHint = "Ouro Preto"
        )
        assertTrue(prodOp.isCourseMatched)
        assertEquals("PRO", prodOp.matrix.courseCode)

        // 3. Automação continua selecionando 2024/1 vs 2026/1 e preservando legado mesmo com catalogCourses
        val aut24 = DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = "Eng. de Controle e Automação",
            registrationNumber = "24.1.4001",
            catalogCourses = courses
        )
        assertEquals("eng_controle_automacao_2024_1", aut24.matrix.id)
        assertTrue(aut24.isCourseMatched)
        assertTrue(aut24.isExactVersionMatch)

        val aut26 = DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = "Engenharia de Controle e Automação",
            registrationNumber = "26.1.4001",
            catalogCourses = courses
        )
        assertEquals("eng_controle_automacao_2026_1", aut26.matrix.id)
        assertTrue(aut26.isCourseMatched)
        assertTrue(aut26.isExactVersionMatch)

        assertEquals(
            DynamicCurriculumCatalog.engControleAutomacao2024_1,
            DynamicCurriculumCatalog.findById("eng_controle_automacao_2023", courses)
        )

        // 4. Cursos sem subjects no JSON retornam fallback com nota clara
        listOf("Estatística", "Inteligência Artificial").forEach { pendingName ->
            val pendingRes = DynamicCurriculumCatalog.resolveMatrixForStudent(
                courseName = pendingName,
                registrationNumber = "26.1.9999",
                catalogCourses = courses
            )
            assertFalse(pendingRes.isCourseMatched)
            assertNotNull(pendingRes.note)
            assertTrue(pendingRes.note!!.contains("pendente", ignoreCase = true))
        }
    }

    @Test
    fun clearDynamicGrid_atomicallyRemovesExactAndCaseInsensitiveLegacyKeysAndNotifiesMutations() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2024_1
        assertEquals(listOf("eng_controle_automacao_2023"), matrix.legacyIds)

        val stateFile = File(tempFolder.root, "legacy_clear_regression_state.json")
        var mutationCallbackCount = 0
        val repo = InMemoryCampusRepository(
            stateFile = stateFile,
            onMutation = { mutationCallbackCount += 1 }
        )

        // Simula dados gravados exclusivamente em chave legada com caixa divergente (sem chave canônica)
        repo.saveDynamicGridCompletedCodes("ENG_CONTROLE_AUTOMACAO_2023", setOf("BCC701", "MTM122"))
        assertTrue(repo.getDynamicGridCompletedCodes(matrix.id).isEmpty())
        assertEquals(
            setOf("BCC701", "MTM122"),
            DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(matrix) { id ->
                repo.getDynamicGridCompletedCodes(id)
            }
        )

        val versionBeforeClear = repo.mutationVersion.value
        val callbacksBeforeClear = mutationCallbackCount

        // Limpa usando o ID canônico + legacyIds: mesmo com previous == null na chave canônica,
        // precisa remover a chave legada case-insensitively, persistir e incrementar mutationVersion.
        repo.saveDynamicGridCompletedCodes(
            matrixId = matrix.id,
            completedCodes = emptySet(),
            legacyIdsToClear = matrix.legacyIds
        )

        assertTrue(repo.mutationVersion.value > versionBeforeClear)
        assertEquals(callbacksBeforeClear + 1, mutationCallbackCount)
        assertTrue(repo.getDynamicGridCompletedCodes(matrix.id).isEmpty())
        assertTrue(repo.getDynamicGridCompletedCodes("eng_controle_automacao_2023").isEmpty())
        assertTrue(repo.getDynamicGridAllCompleted().isEmpty())
        assertTrue(
            DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(matrix) { id ->
                repo.getDynamicGridCompletedCodes(id)
            }.isEmpty()
        )

        // Segunda limpeza sem dados é no-op (não dispara nova mutação nem callback)
        val versionAfterClear = repo.mutationVersion.value
        val callbacksAfterClear = mutationCallbackCount
        repo.saveDynamicGridCompletedCodes(
            matrixId = matrix.id,
            completedCodes = emptySet(),
            legacyIdsToClear = matrix.legacyIds
        )
        assertEquals(versionAfterClear, repo.mutationVersion.value)
        assertEquals(callbacksAfterClear, mutationCallbackCount)

        // Cold restart confirma persistência atômica da limpeza no disco
        val reloaded = InMemoryCampusRepository(stateFile = stateFile)
        assertTrue(reloaded.getDynamicGridAllCompleted().isEmpty())
        assertTrue(
            DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(matrix) { id ->
                reloaded.getDynamicGridCompletedCodes(id)
            }.isEmpty()
        )
    }

    @Test
    fun saveDynamicGridNonEmpty_atomicallyCleansLegacyKeysEvenWhenPrimaryUnchanged() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2024_1
        val stateFile = File(tempFolder.root, "legacy_save_cleanup_state.json")
        var mutationCallbackCount = 0
        val repo = InMemoryCampusRepository(
            stateFile = stateFile,
            onMutation = { mutationCallbackCount += 1 }
        )

        // Popula tanto a chave canônica quanto a legada (em caixa mista)
        repo.saveDynamicGridCompletedCodes(matrix.id, setOf("BCC701"))
        repo.saveDynamicGridCompletedCodes("Eng_Controle_Automacao_2023", setOf("MTM122"))
        assertEquals(2, repo.getDynamicGridAllCompleted().size)

        val versionBefore = repo.mutationVersion.value
        val callbacksBefore = mutationCallbackCount

        // Salvar o mesmo conjunto na chave canônica com legacyIdsToClear deve limpar a legada e notificar
        repo.saveDynamicGridCompletedCodes(
            matrixId = matrix.id,
            completedCodes = setOf("BCC701"),
            legacyIdsToClear = matrix.legacyIds
        )

        assertTrue(repo.mutationVersion.value > versionBefore)
        assertEquals(callbacksBefore + 1, mutationCallbackCount)
        assertEquals(mapOf(matrix.id to setOf("BCC701")), repo.getDynamicGridAllCompleted())

        // Bridge repository delega legacyIdsToClear corretamente (com e sem argumento padrão)
        val bridge = CampusEngineBridgeRepository(dbPath = null, stateFile = File(tempFolder.root, "bridge_legacy.json"))
        bridge.saveDynamicGridCompletedCodes("ENG_CONTROLE_AUTOMACAO_2023", setOf("BCC701"))
        bridge.saveDynamicGridCompletedCodes(matrix.id, emptySet(), legacyIdsToClear = matrix.legacyIds)
        assertTrue(bridge.getDynamicGridAllCompleted().isEmpty())
    }

    @Test
    fun completePeriod_completesFullFirstPeriodAndReportsAlreadyCompleted() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2024_1

        // 1º período completo (todas as 5 disciplinas são disponíveis sem pré-requisitos)
        val p1 = DynamicGridEngine.completePeriod(matrix, period = 1, currentCompleted = emptySet())
        assertEquals(1, p1.period)
        assertEquals(listOf("BCC701", "CSO117", "MTM122", "MTM730", "QUI701"), p1.newlyCompletedCodes)
        assertTrue(p1.alreadyCompletedCodes.isEmpty())
        assertTrue(p1.blockedCodes.isEmpty())
        assertEquals(setOf("BCC701", "CSO117", "MTM122", "MTM730", "QUI701"), p1.updatedCompletedCodes)

        // Segunda chamada no mesmo período já concluído: nenhuma nova, nenhuma bloqueada
        val p1Again = DynamicGridEngine.completePeriod(matrix, period = 1, currentCompleted = p1.updatedCompletedCodes)
        assertTrue(p1Again.newlyCompletedCodes.isEmpty())
        assertTrue(p1Again.blockedCodes.isEmpty())
        assertEquals(listOf("BCC701", "CSO117", "MTM122", "MTM730", "QUI701"), p1Again.alreadyCompletedCodes)
        assertEquals(p1.updatedCompletedCodes, p1Again.updatedCompletedCodes)
    }

    @Test
    fun completePeriod_partialPeriodMarksOnlyAvailableAndKeepsBlockedUntouched() {
        val matrix = DynamicCurriculumCatalog.engControleAutomacao2024_1

        // No 2º período sem o 1º concluído: ARQ205 e EST202 estão disponíveis; BCC702, FIS106 e MTM123 bloqueadas
        val p2Partial = DynamicGridEngine.completePeriod(matrix, period = 2, currentCompleted = emptySet())
        assertEquals(2, p2Partial.period)
        assertEquals(listOf("ARQ205", "EST202"), p2Partial.newlyCompletedCodes)
        assertTrue(p2Partial.alreadyCompletedCodes.isEmpty())
        assertEquals(listOf("BCC702", "FIS106", "MTM123"), p2Partial.blockedCodes)
        assertEquals(setOf("ARQ205", "EST202"), p2Partial.updatedCompletedCodes)

        // Tentar concluir o 2º período novamente agora: 0 disponíveis, 3 bloqueadas, 2 já concluídas
        val p2NoAvailable = DynamicGridEngine.completePeriod(matrix, period = 2, currentCompleted = p2Partial.updatedCompletedCodes)
        assertTrue(p2NoAvailable.newlyCompletedCodes.isEmpty())
        assertEquals(listOf("ARQ205", "EST202"), p2NoAvailable.alreadyCompletedCodes)
        assertEquals(listOf("BCC702", "FIS106", "MTM123"), p2NoAvailable.blockedCodes)
        assertEquals(p2Partial.updatedCompletedCodes, p2NoAvailable.updatedCompletedCodes)
    }

    @Test
    fun completePeriod_zeroAvailableCoursesLeavesCompletedUnchanged() {
        val customMatrix = DynamicCurriculumMatrix(
            id = "zero_available_period_test",
            courseName = "Teste Período Bloqueado",
            curriculumLabel = "Teste",
            totalPeriods = 2,
            requiredActivitiesHours = 0,
            totalCourseHours = 180,
            courses = listOf(
                DynamicCourseNode("P1A", "Base", 60, 1),
                DynamicCourseNode("P2A", "Dependente Prereq", 60, 2, prerequisites = listOf("P1A")),
                DynamicCourseNode("P2B", "Dependente Horas", 60, 2, minHoursRequired = 60)
            )
        )

        val result = DynamicGridEngine.completePeriod(customMatrix, period = 2, currentCompleted = emptySet())
        assertEquals(2, result.period)
        assertTrue(result.newlyCompletedCodes.isEmpty())
        assertTrue(result.alreadyCompletedCodes.isEmpty())
        assertEquals(listOf("P2A", "P2B"), result.blockedCodes)
        assertTrue(result.updatedCompletedCodes.isEmpty())
    }

    @Test
    fun completePeriod_performsIntraPeriodFixedPointUnlockForPrereqsAndMinHours() {
        // Coloca dependentes ANTES das bases na lista do mesmo período para garantir convergência de ponto fixo
        val customMatrix = DynamicCurriculumMatrix(
            id = "fixed_point_period_test",
            courseName = "Teste Ponto Fixo",
            curriculumLabel = "Teste",
            totalPeriods = 2,
            requiredActivitiesHours = 0,
            totalCourseHours = 360,
            courses = listOf(
                DynamicCourseNode("EXT100", "Externa Bloqueadora", 60, 1),
                // Período 2:
                // - FP_FINAL depende de FP_MID (prereq) e 120h mínimas (satisfeitas após FP_BASE + FP_MID)
                // - FP_MID depende de FP_BASE (prereq) e 60h mínimas (satisfeitas após FP_BASE)
                // - FP_BASE disponível imediatamente (60h)
                // - FP_LOCKED depende de EXT100 (permanece bloqueada)
                // - FP_HIGH_HOURS exige 300h (permanece bloqueada pois o período só soma 180h)
                DynamicCourseNode("FP_FINAL", "Etapa Final", 60, 2, prerequisites = listOf("FP_MID"), minHoursRequired = 120),
                DynamicCourseNode("FP_MID", "Etapa Intermediária", 60, 2, prerequisites = listOf("FP_BASE"), minHoursRequired = 60),
                DynamicCourseNode("FP_BASE", "Etapa Base", 60, 2),
                DynamicCourseNode("FP_LOCKED", "Exige Período Anterior", 60, 2, prerequisites = listOf("EXT100")),
                DynamicCourseNode("FP_HIGH_HOURS", "Exige 300h", 60, 2, minHoursRequired = 300)
            )
        )

        // Inclui entrada suja ("FP_LOCKED") para verificar sanitização prévia
        val result = DynamicGridEngine.completePeriod(
            matrix = customMatrix,
            period = 2,
            currentCompleted = setOf("FP_LOCKED")
        )

        assertEquals(2, result.period)
        assertTrue(result.alreadyCompletedCodes.isEmpty())
        assertEquals(listOf("FP_FINAL", "FP_MID", "FP_BASE"), result.newlyCompletedCodes)
        assertEquals(listOf("FP_LOCKED", "FP_HIGH_HOURS"), result.blockedCodes)
        assertEquals(setOf("FP_BASE", "FP_MID", "FP_FINAL"), result.updatedCompletedCodes)
        assertEquals(
            result.updatedCompletedCodes,
            DynamicGridEngine.sanitizeCompleted(customMatrix, result.updatedCompletedCodes)
        )
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private val removals = linkedSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = values?.toSet()
            }
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) removals.add(key)
            }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }

            private fun flush() {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                pending.forEach { (k, v) ->
                    if (v == null) data.remove(k) else data[k] = v
                }
            }

            override fun commit(): Boolean {
                flush()
                return true
            }

            override fun apply() {
                flush()
            }
        }
    }

    @Test
    fun persistence_loadsStateFileContainingOnlyDynamicGridCompletedByMatrix() {
        val stateFile = File(tempFolder.root, "only_dynamic_grid_state.json")
        stateFile.writeText(
            """{"dynamicGridCompletedByMatrix":{"eng_controle_automacao_2024_1":["BCC701","MTM122"]}}""",
            Charsets.UTF_8
        )

        val repo = InMemoryCampusRepository(stateFile = stateFile, asyncPersistence = false)
        assertFalse(repo.persistenceLoadError.value.hasError)
        assertEquals(
            setOf("BCC701", "MTM122"),
            repo.getDynamicGridCompletedCodes("eng_controle_automacao_2024_1")
        )
    }

    @Test
    fun exceptions_minHoursWaiver_dir751_unlocksAndSurvivesSanitizeAndCascade() {
        val matrix = DynamicCurriculumMatrix(
            id = "dir_test_2026_1",
            courseName = "Direito",
            curriculumLabel = "2026/1",
            totalPeriods = 10,
            requiredActivitiesHours = 200,
            totalCourseHours = 3700,
            courseCode = "DIR",
            courses = listOf(
                DynamicCourseNode("DIR101", "Introdução ao Direito", 60, 1),
                DynamicCourseNode("DIR102", "Direito Constitucional I", 60, 1, prerequisites = listOf("DIR101")),
                DynamicCourseNode("DIR201", "Base Prática", 855, 2),
                DynamicCourseNode("DIR751", "Estágio Supervisionado I", 60, 7, minHoursRequired = 1500),
                DynamicCourseNode("DIR752", "Estágio Supervisionado II", 60, 8, prerequisites = listOf("DIR751"))
            )
        )
        val completedBefore = setOf("DIR101", "DIR201") // 915h concluídas

        val lockedEval = DynamicGridEngine.evaluateAll(matrix, completedBefore)["DIR751"]
        assertNotNull(lockedEval)
        assertEquals(DynamicCourseStatus.LOCKED, lockedEval!!.status)
        assertEquals(585, lockedEval.missingHours)
        assertFalse(lockedEval.unlockedByWaiver)

        val waiver = mapOf(
            "DIR751" to DynamicCourseOverride(
                code = "DIR751",
                prerequisiteWaived = true,
                requestStatus = DynamicEnrollmentRequestStatus.SUBMITTED
            )
        )

        val unlockedEval = DynamicGridEngine.evaluateAll(matrix, completedBefore, waiver)["DIR751"]
        assertNotNull(unlockedEval)
        assertEquals(DynamicCourseStatus.AVAILABLE, unlockedEval!!.status)
        assertTrue(unlockedEval.unlockedByWaiver)
        assertEquals(585, unlockedEval.missingHours)

        val marked = DynamicGridEngine.toggleCourse(matrix, "DIR751", completedBefore, waiver)
        assertEquals(DynamicGridToggleAction.MARKED_COMPLETED, marked.action)
        assertTrue("DIR751" in marked.updatedCompletedCodes)

        val sanitized = DynamicGridEngine.sanitizeCompleted(matrix, marked.updatedCompletedCodes, waiver)
        assertTrue("DIR751" in sanitized)

        // Desmarcar DIR201 (que reduz CH total) não deve remover DIR751 em cascata pois está com quebra ativa
        val cascade = DynamicGridEngine.toggleCourse(matrix, "DIR201", sanitized, waiver)
        assertEquals(DynamicGridToggleAction.UNMARKED_WITH_CASCADE, cascade.action)
        assertTrue("DIR751" in cascade.updatedCompletedCodes)
        assertFalse("DIR751" in cascade.cascadeRemovedCodes)
    }

    @Test
    fun exceptions_roleReclassification_waivedCountsAsPrereqAndExcludedFromTotals() {
        val matrix = DynamicCurriculumMatrix(
            id = "role_test_2026_1",
            courseName = "Ciência da Computação",
            curriculumLabel = "2026/1",
            totalPeriods = 8,
            requiredActivitiesHours = 200,
            totalCourseHours = 3200,
            courseCode = "BCC",
            courses = listOf(
                DynamicCourseNode("BCC101", "Algoritmos I", 60, 1),
                DynamicCourseNode("BCC102", "Algoritmos II", 60, 2, prerequisites = listOf("BCC101")),
                DynamicCourseNode("BCC103", "Tópico Extra", 60, 3)
            )
        )
        val overrides = mapOf(
            "BCC101" to DynamicCourseOverride(
                code = "BCC101",
                roleOverride = DynamicCourseRoleOverride.WAIVED,
                countsAsPrereqWhenWaived = true
            ),
            "BCC103" to DynamicCourseOverride(
                code = "BCC103",
                roleOverride = DynamicCourseRoleOverride.FACULTATIVE
            )
        )

        val evals = DynamicGridEngine.evaluateAll(matrix, emptySet(), overrides)
        assertEquals(DynamicCourseRoleOverride.WAIVED, evals["BCC101"]?.effectiveRole)
        assertEquals(DynamicCourseStatus.AVAILABLE, evals["BCC102"]?.status)
        assertEquals(DynamicCourseRoleOverride.FACULTATIVE, evals["BCC103"]?.effectiveRole)

        val summary = DynamicGridEngine.summarize(matrix, emptySet(), overrides)
        assertEquals(1, summary.totalCount)
        assertEquals(60, summary.totalGridHours)
    }

    @Test
    fun exceptions_consecutiveWindowAndUfopWeeklyHoursLimits() {
        val matrix = DynamicCurriculumMatrix(
            id = "pc_test_2026_1",
            courseName = "Engenharia Civil",
            curriculumLabel = "2026/1",
            totalPeriods = 10,
            requiredActivitiesHours = 200,
            totalCourseHours = 3600,
            courseCode = "CIV",
            courses = listOf(
                DynamicCourseNode("CIV101", "Base 1", 60, 1),
                DynamicCourseNode("CIV401", "Meio 4", 60, 4),
                DynamicCourseNode("CIV501", "Avançada 5", 60, 5),
                DynamicCourseNode("CIV601", "Avançada 6", 60, 6)
            )
        )
        val rules = DynamicGridRuleSettings(consecutivePeriodsWindow = 4, showConsecutivePeriodsAlert = true)
        val window = DynamicGridEngine.consecutiveWindowInfo(matrix, emptySet(), emptyMap(), rules)
        assertEquals(1, window.earliestPendingMandatoryPeriod)
        assertEquals(4, window.maxRegularPeriod)

        val overrides = mapOf(
            "CIV601" to DynamicCourseOverride(code = "CIV601", consecutivePeriodWaived = true)
        )
        val evals = DynamicGridEngine.evaluateAll(matrix, emptySet(), overrides, rules)
        assertFalse(evals["CIV401"]!!.exceedsConsecutivePeriods)
        assertTrue(evals["CIV501"]!!.exceedsConsecutivePeriods)
        assertFalse(evals["CIV601"]!!.exceedsConsecutivePeriods)
        assertTrue(evals["CIV601"]!!.consecutivePeriodWaived)

        assertEquals(32, DynamicGridEngine.ufopDefaultWeeklyHoursLimit("CIV", "Engenharia Civil"))
        assertEquals(32, DynamicGridEngine.ufopDefaultWeeklyHoursLimit("DIR", "Direito"))
        assertEquals(24, DynamicGridEngine.ufopDefaultWeeklyHoursLimit("AUT", "Engenharia de Controle e Automação"))
        assertEquals(24, DynamicGridEngine.ufopDefaultWeeklyHoursLimit("PRO", "Engenharia de Produção"))
        assertEquals(32, DynamicGridEngine.ufopDefaultWeeklyHoursLimit("PJM", "Engenharia de Produção Monlevade"))
        assertEquals(34, DynamicGridEngine.ufopDefaultWeeklyHoursLimit("MED", "Medicina"))
    }

    @Test
    fun persistence_overridesAndRuleSettings_roundTripBackupAndWipe() {
        val stateFile = File(tempFolder.root, "overrides_state.json")
        val repo = InMemoryCampusRepository(stateFile = stateFile, asyncPersistence = false)
        val matrixId = "eng_controle_automacao_2024_1"
        val override = DynamicCourseOverride(
            code = "dir751",
            prerequisiteWaived = true,
            consecutivePeriodWaived = true,
            seatOrClassRequest = DynamicSeatRequestType.CLASS_OPENING,
            requestStatus = DynamicEnrollmentRequestStatus.SUBMITTED,
            roleOverride = DynamicCourseRoleOverride.ELECTIVE,
            countsAsPrereqWhenWaived = false,
            note = "Protocolado no 1º ajuste"
        )
        val rules = DynamicGridRuleSettings(
            weeklyHoursLimitOverride = 36,
            weeklyHoursIncreaseRequested = true,
            consecutivePeriodsWindow = 5,
            showConsecutivePeriodsAlert = false
        )

        repo.saveDynamicGridCourseOverride(matrixId, override)
        repo.saveDynamicGridRuleSettings(rules)

        val reloaded = InMemoryCampusRepository(stateFile = stateFile, asyncPersistence = false)
        val saved = reloaded.getDynamicGridCourseOverrides(matrixId)["DIR751"]
        assertNotNull(saved)
        assertEquals(override.copy(code = "DIR751"), saved)
        assertEquals(rules, reloaded.getDynamicGridRuleSettings())

        // Salvar override padrão remove a entrada
        reloaded.saveDynamicGridCourseOverride(matrixId, DynamicCourseOverride(code = "DIR751"))
        assertTrue(reloaded.getDynamicGridCourseOverrides(matrixId).isEmpty())

        // Re-insere e testa export/restore snapshot JSON
        reloaded.saveDynamicGridCourseOverride(matrixId, override)
        val snapshotJson = reloaded.exportFullAccountSnapshotJson()
        reloaded.wipeAllUserDataForLogout()
        assertTrue(reloaded.getDynamicGridCourseOverrides(matrixId).isEmpty())
        assertEquals(DynamicGridRuleSettings(), reloaded.getDynamicGridRuleSettings())

        assertTrue(reloaded.restoreFullAccountSnapshotJson(snapshotJson))
        assertEquals(override.copy(code = "DIR751"), reloaded.getDynamicGridCourseOverrides(matrixId)["DIR751"])
        assertEquals(rules, reloaded.getDynamicGridRuleSettings())

        reloaded.clearDynamicGridCourseOverrides(matrixId)
        assertTrue(reloaded.getDynamicGridCourseOverrides(matrixId).isEmpty())
    }

    @Test
    fun weeklyHoursLimitByCourse_isolatesCoursesAndPersistsRetrocompatibly() {
        val stateFile = File(tempFolder.root, "weekly_limit_by_course.json")
        val repo = InMemoryCampusRepository(stateFile = stateFile, asyncPersistence = false)

        // Aumentar QUI para 36h não pode vazar para AUT (24h) nem para ADM (32h)
        val quiRules = DynamicGridRuleSettings().withWeeklyLimitFor(
            courseCode = " qui ",
            limit = 36,
            defaultLimit = 32
        )
        assertEquals(mapOf("QUI" to 36), quiRules.weeklyHoursLimitByCourse)
        assertEquals(null, quiRules.weeklyHoursLimitOverride)
        assertEquals(36, quiRules.effectiveWeeklyLimitFor("QUI", 32))
        assertEquals(36, quiRules.effectiveWeeklyLimitFor("qui", 32))
        assertEquals(24, quiRules.effectiveWeeklyLimitFor("AUT", 24))
        assertEquals(32, quiRules.effectiveWeeklyLimitFor("ADM", 32))

        repo.saveDynamicGridRuleSettings(quiRules)
        val reloaded = InMemoryCampusRepository(stateFile = stateFile, asyncPersistence = false)
        val loadedRules = reloaded.getDynamicGridRuleSettings()
        assertEquals(36, loadedRules.effectiveWeeklyLimitFor("QUI", 32))
        assertEquals(24, loadedRules.effectiveWeeklyLimitFor("AUT", 24))
        assertEquals(32, loadedRules.effectiveWeeklyLimitFor("ADM", 32))

        // Configurar AUT independentemente e restaurar QUI não pode afetar AUT
        val bothCourses = loadedRules.withWeeklyLimitFor("AUT", 30, 24)
        assertEquals(36, bothCourses.effectiveWeeklyLimitFor("QUI", 32))
        assertEquals(30, bothCourses.effectiveWeeklyLimitFor("AUT", 24))
        assertEquals(32, bothCourses.effectiveWeeklyLimitFor("ADM", 32))

        val onlyAut = bothCourses.withWeeklyLimitFor("QUI", 32, 32)
        assertEquals(32, onlyAut.effectiveWeeklyLimitFor("QUI", 32))
        assertEquals(30, onlyAut.effectiveWeeklyLimitFor("AUT", 24))
        assertEquals(32, onlyAut.effectiveWeeklyLimitFor("ADM", 32))

        // Snapshot backup / restore mantém o mapa por curso intacto
        reloaded.saveDynamicGridRuleSettings(bothCourses)
        val snapshotJson = reloaded.exportFullAccountSnapshotJson()
        reloaded.wipeAllUserDataForLogout()
        assertTrue(reloaded.getDynamicGridRuleSettings().weeklyHoursLimitByCourse.isEmpty())
        assertTrue(reloaded.restoreFullAccountSnapshotJson(snapshotJson))
        val restored = reloaded.getDynamicGridRuleSettings()
        assertEquals(36, restored.effectiveWeeklyLimitFor("QUI", 32))
        assertEquals(30, restored.effectiveWeeklyLimitFor("AUT", 24))
        assertEquals(32, restored.effectiveWeeklyLimitFor("ADM", 32))

        // Fallback legado funciona enquanto weeklyHoursLimitByCourse estiver vazio,
        // mas withWeeklyLimitFor limpa o campo legado e isola o curso alterado.
        val legacyRules = DynamicGridRuleSettings(
            weeklyHoursLimitOverride = 38,
            weeklyHoursIncreaseRequested = true
        )
        assertEquals(38, legacyRules.effectiveWeeklyLimitFor("QUI", 32))
        assertEquals(38, legacyRules.effectiveWeeklyLimitFor("AUT", 24))
        val migrated = legacyRules.withWeeklyLimitFor("QUI", 36, 32)
        assertEquals(null, migrated.weeklyHoursLimitOverride)
        assertEquals(36, migrated.effectiveWeeklyLimitFor("QUI", 32))
        assertEquals(24, migrated.effectiveWeeklyLimitFor("AUT", 24))
        assertEquals(32, migrated.effectiveWeeklyLimitFor("ADM", 32))
    }
}
