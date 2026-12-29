package br.ufop.campus.core.planner

import br.ufop.campus.core.curriculum.DynamicCourseNode
import br.ufop.campus.core.curriculum.DynamicCourseOverride
import br.ufop.campus.core.curriculum.DynamicCourseRoleOverride
import br.ufop.campus.core.curriculum.DynamicCurriculumMatrix
import br.ufop.campus.core.curriculum.DynamicGridRuleSettings
import br.ufop.campus.core.curriculum.DynamicSeatRequestType
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SemesterPlannerEngineTest {

    private fun sampleOfferings(): List<PlannerOffering> = listOf(
        PlannerOffering(
            code = "CAT141",
            name = "Teoria de Controle I",
            department = "DECAT",
            departmentName = "Departamento de Engenharia de Controle e Automação",
            modality = "PRESENCIAL",
            hoursWeek = 4,
            turmas = listOf(
                PlannerTurma(
                    id = "11",
                    label = "11T",
                    type = "T",
                    professors = listOf("Prof. Rodrigo M."),
                    building = "Escola de Minas",
                    vacanciesTotal = 40,
                    vacanciesRemaining = 12,
                    enrolledCount = 28,
                    rawSchedule = "TER 13:30-15:10(T) / QUI 13:30-15:10(T)",
                    slots = UfopOfferingsCatalog.parseZeppelinScheduleString(
                        "TER 13:30-15:10(T) / QUI 13:30-15:10(T)"
                    )
                ),
                PlannerTurma(
                    id = "12",
                    label = "12T",
                    type = "T",
                    professors = listOf("Prof. Paulo H."),
                    building = "Escola de Minas",
                    vacanciesTotal = 40,
                    vacanciesRemaining = 8,
                    enrolledCount = 32,
                    rawSchedule = "SEG 15:20-17:00(T) / QUA 15:20-17:00(T)",
                    slots = UfopOfferingsCatalog.parseZeppelinScheduleString(
                        "SEG 15:20-17:00(T) / QUA 15:20-17:00(T)"
                    )
                )
            )
        ),
        PlannerOffering(
            code = "BCC342",
            name = "Introdução à Otimização",
            department = "DECOM",
            departmentName = "Departamento de Computação",
            modality = "PRESENCIAL",
            hoursWeek = 4,
            turmas = listOf(
                PlannerTurma(
                    id = "11",
                    label = "11T",
                    type = "T",
                    professors = listOf("Prof. Marcone J."),
                    building = "ICEB",
                    rawSchedule = "SEG 10:10-12:00(T) / QUA 10:10-12:00(T)",
                    slots = UfopOfferingsCatalog.parseZeppelinScheduleString(
                        "SEG 10:10-12:00(T) / QUA 10:10-12:00(T)"
                    )
                ),
                PlannerTurma(
                    id = "12",
                    label = "12T",
                    type = "T",
                    professors = listOf("Prof. Haroldo G."),
                    building = "ICEB",
                    rawSchedule = "TER 19:00-20:40(T) / QUI 19:00-20:40(T)",
                    slots = UfopOfferingsCatalog.parseZeppelinScheduleString(
                        "TER 19:00-20:40(T) / QUI 19:00-20:40(T)"
                    )
                )
            )
        ),
        PlannerOffering(
            code = "BCC425",
            name = "Sistemas Embutidos",
            department = "DECOM",
            departmentName = "Departamento de Computação",
            modality = "PRESENCIAL",
            hoursWeek = 4,
            turmas = listOf(
                PlannerTurma(
                    id = "11",
                    label = "11T",
                    type = "T",
                    professors = listOf("Prof. Ricardo R."),
                    building = "ICEB",
                    rawSchedule = "TER 13:30-15:10(T) / QUI 13:30-15:10(T)",
                    slots = UfopOfferingsCatalog.parseZeppelinScheduleString(
                        "TER 13:30-15:10(T) / QUI 13:30-15:10(T)"
                    )
                ),
                PlannerTurma(
                    id = "21",
                    label = "21T",
                    type = "T",
                    professors = listOf("Prof. Ricardo R."),
                    building = "ICEB",
                    rawSchedule = "SEG 13:30-15:10(T) / SEX 13:30-15:10(T)",
                    slots = UfopOfferingsCatalog.parseZeppelinScheduleString(
                        "SEG 13:30-15:10(T) / SEX 13:30-15:10(T)"
                    )
                )
            )
        ),
        PlannerOffering(
            code = "BCC722",
            name = "Programação de Sistemas em Tempo Real",
            department = "DECOM",
            departmentName = "Departamento de Computação",
            modality = "PRESENCIAL",
            hoursWeek = 4,
            turmas = listOf(
                PlannerTurma(
                    id = "11",
                    label = "11T",
                    type = "T",
                    professors = listOf("Prof. Gustavo M."),
                    building = "ICEB",
                    rawSchedule = "SEG 19:00-20:40(T) / QUA 19:00-20:40(T)",
                    slots = UfopOfferingsCatalog.parseZeppelinScheduleString(
                        "SEG 19:00-20:40(T) / QUA 19:00-20:40(T)"
                    )
                )
            )
        )
    )

    @Test
    fun parseZeppelinScheduleString_normalizesStandardRangesAndBreaks() {
        val afternoon = UfopOfferingsCatalog.parseZeppelinScheduleString(
            "SEG 15:20-17:00(T) / QUA 15:20-17:00(T)"
        )
        assertEquals(4, afternoon.size)
        assertEquals(
            listOf("SEG_15:20", "SEG_16:10", "QUA_15:20", "QUA_16:10"),
            afternoon.map { it.key }
        )
        assertTrue(afternoon.all { it.turno == "tarde" && it.kind == "T" })

        val morningWithBreak = UfopOfferingsCatalog.parseZeppelinScheduleString(
            "TER 08:20-10:10(T) / QUI 08:20-10:10(P)"
        )
        assertEquals(4, morningWithBreak.size)
        assertEquals(
            listOf("TER_08:20", "TER_09:20", "QUI_08:20", "QUI_09:20"),
            morningWithBreak.map { it.key }
        )
        assertEquals("T", morningWithBreak[0].kind)
        assertEquals("P", morningWithBreak[2].kind)
        assertTrue(morningWithBreak.all { it.turno == "manha" })

        val spaceSeparated = UfopOfferingsCatalog.parseZeppelinScheduleString(
            "SEG 17:10 18:00, QUA 17:10 18:00"
        )
        assertEquals(
            listOf("SEG_17:10", "SEG_18:00", "QUA_17:10", "QUA_18:00"),
            spaceSeparated.map { it.key }
        )

        val theoryAndPractice = UfopOfferingsCatalog.parseZeppelinScheduleString(
            "SEX 13:30-15:10(T+P)"
        )
        assertEquals(listOf("SEX_13:30", "SEX_14:20"), theoryAndPractice.map { it.key })
        assertTrue(theoryAndPractice.all { it.kind == "T+P" })
    }

    @Test
    fun parseZeppelinDepartmentHtml_mergesSameTurmaRowsAndNormalizesProfessors() {
        val html = """
            <table id="formPrincipal:tabela">
              <tr class="impar">
                <td><span id="formPrincipal:tabela:0:disciplina">Teoria de Controle I</span></td>
                <td><span id="formPrincipal:tabela:0:codigo">CAT141</span></td>
                <td><span id="formPrincipal:tabela:0:modalidade"></span></td>
                <td><span id="formPrincipal:tabela:0:turma">11</span></td>
                <td><span id="formPrincipal:tabela:0:horario">TER 13:30-15:10(T)</span></td>
                <td><span id="formPrincipal:tabela:0:oferta">PRESENCIAL</span></td>
                <td><span id="formPrincipal:tabela:0:vagas">12</span></td>
                <td><span id="formPrincipal:tabela:0:matriculados">28</span></td>
                <td><span id="formPrincipal:tabela:0:professores">RODRIGO M. (T) / PAULO H. (T+P)</span></td>
                <td><span id="formPrincipal:tabela:0:predio">ESCOLA DE MINAS</span></td>
                <td><span id="formPrincipal:tabela:0:idioma">PORTUGUES</span></td>
                <td><span id="formPrincipal:tabela:0:reserva">AUT</span></td>
              </tr>
              <tr class="par">
                <td><span id="formPrincipal:tabela:1:disciplina">Teoria de Controle I</span></td>
                <td><span id="formPrincipal:tabela:1:codigo">CAT141</span></td>
                <td><span id="formPrincipal:tabela:1:modalidade"></span></td>
                <td><span id="formPrincipal:tabela:1:turma">11</span></td>
                <td><span id="formPrincipal:tabela:1:horario">QUI 13:30-15:10(P)</span></td>
                <td><span id="formPrincipal:tabela:1:oferta">PRESENCIAL</span></td>
                <td><span id="formPrincipal:tabela:1:vagas">10</span></td>
                <td><span id="formPrincipal:tabela:1:matriculados">30</span></td>
                <td><span id="formPrincipal:tabela:1:professores">rodrigo m. (P) / ANA C. (P)</span></td>
                <td><span id="formPrincipal:tabela:1:predio">LAB CONTROLE</span></td>
                <td><span id="formPrincipal:tabela:1:idioma">PORTUGUES</span></td>
                <td><span id="formPrincipal:tabela:1:reserva">AUT</span></td>
              </tr>
            </table>
        """.trimIndent()

        val dept = PlannerDepartment(code = "DECAT", name = "Controle e Automação", rowIndex = 5)
        val parsed = UfopOfferingsCatalog.parseZeppelinDepartmentHtml(html, dept)

        assertEquals(1, parsed.size)
        val off = parsed.first()
        assertEquals("CAT141", off.code)
        assertEquals("PRESENCIAL", off.modality)
        assertEquals(4, off.hoursWeek)
        assertEquals(1, off.turmas.size)
        val t = off.turmas.first()
        assertEquals("11", t.id)
        assertEquals("T+P", t.type)
        assertEquals("11T+P", t.label)
        assertEquals(12, t.vacanciesRemaining)
        assertEquals(30, t.enrolledCount)
        assertEquals(42, t.vacanciesTotal)
        assertEquals(listOf("RODRIGO M.", "PAULO H.", "ANA C."), t.professors)
        assertEquals(listOf("TER_13:30", "TER_14:20", "QUI_13:30", "QUI_14:20"), t.slots.map { it.key })
        assertTrue(t.building.contains("ESCOLA DE MINAS") && t.building.contains("LAB CONTROLE"))
    }

    @Test
    fun catalogSchemaParsing_cacheSelection_andStrictUrlAllowlist() {
        val offeringsJson = """
            {
              "schemaVersion": 1,
              "semester": "2026/2",
              "sourceUrl": "https://zeppelin10.ufop.br/HorarioAulas/",
              "generatedAt": "2026-08-20T10:00:00Z",
              "departmentCount": 1,
              "courseCount": 1,
              "sectionCount": 1,
              "departments": [{"code": "DECOM", "name": "Computação", "rowIndex": 0}],
              "offerings": [{
                "code": "BCC342",
                "name": "Introdução à Otimização",
                "department": "DECOM",
                "departmentName": "Computação",
                "modality": "PRESENCIAL",
                "hoursWeek": 4,
                "turmas": [{
                  "id": "11",
                  "label": "11T",
                  "type": "T",
                  "professors": ["Marcone J."],
                  "building": "ICEB",
                  "language": "PORTUGUES",
                  "reservation": "BCC",
                  "vacanciesTotal": 40,
                  "vacanciesRemaining": 5,
                  "enrolledCount": 35,
                  "rawSchedule": "SEG 10:10-12:00(T) / QUA 10:10-12:00(T)",
                  "slots": [
                    {"day": "SEG", "time": "10:10", "end": "11:00", "turno": "manha", "kind": "T"},
                    {"day": "SEG", "time": "11:10", "end": "12:00", "turno": "manha", "kind": "T"}
                  ]
                }]
              }]
            }
        """.trimIndent()

        // Resiliente quando asset está ausente
        val tempDir = Files.createTempDirectory("planner_catalog_test").toFile()
        try {
            val emptyResult = UfopOfferingsCatalog.loadCatalogFromFiles(tempDir, "")
            assertTrue(emptyResult.offerings.isEmpty())

            // Salva cache mais recente e valida preferência sobre bundled mais antigo
            val newerJson = offeringsJson.replace("2026-08-20T10:00:00Z", "2026-08-25T12:00:00Z")
            val persistResult = UfopOfferingsCatalog.validateAndPersistRemoteJson(
                filesDir = tempDir,
                rawJson = newerJson,
                currentCatalog = UfopOfferingsCatalog.parseCatalogJson(offeringsJson)
            )
            assertTrue(persistResult is OfferingsRefreshResult.Success && persistResult.updatedFromNetwork)

            val loaded = UfopOfferingsCatalog.loadCatalogFromFiles(tempDir, offeringsJson)
            assertTrue(loaded.isFromRemoteCache)
            assertEquals("2026-08-25T12:00:00Z", loaded.generatedAt)
            assertEquals(1, loaded.offerings.size)
        } finally {
            tempDir.deleteRecursively()
        }

        // Allowlists estritas
        assertTrue(UfopOfferingsCatalog.isTrustedRemoteCatalogUrl(UfopOfferingsCatalog.REMOTE_CATALOG_URL))
        assertFalse(UfopOfferingsCatalog.isTrustedRemoteCatalogUrl("http://nuncamorto.github.io/Vida-Academica/data/ufop_ofertas_2026_2.json"))
        assertFalse(UfopOfferingsCatalog.isTrustedRemoteCatalogUrl("https://evil.example.com/ufop_ofertas_2026_2.json"))
        assertTrue(UfopOfferingsCatalog.isTrustedZeppelinUrl("https://zeppelin10.ufop.br/HorarioAulas/index.xhtml"))
        assertFalse(UfopOfferingsCatalog.isTrustedZeppelinUrl("https://zeppelin10.ufop.br.evil.com/HorarioAulas/"))
    }

    @Test
    fun conflictsAndPersonalBlockedSlots_detectedAccurately() {
        val offerings = sampleOfferings()
        // CAT141-11 e BCC425-11 ambas são TER/QUI 13:30-15:10 -> conflito nos 4 slots
        val scenario = PlannerScenario(
            id = "s1",
            name = "Teste Conflito",
            items = listOf(
                PlannerItem("CAT141", "11", PlannerItemStatus.PLANNED),
                PlannerItem("BCC425", "11", PlannerItemStatus.PLANNED)
            ),
            blockedSlots = setOf("SEG_15:20")
        )

        val occupancy = SemesterPlannerEngine.getPlanOccupancy(scenario, offerings)
        val conflicts = SemesterPlannerEngine.getConflicts(occupancy)

        assertEquals(4, conflicts.size)
        assertTrue(SemesterPlannerEngine.isDisciplineInConflict("CAT141", occupancy))
        assertTrue(SemesterPlannerEngine.isDisciplineInConflict("BCC425", occupancy))
        assertFalse(SemesterPlannerEngine.isDisciplineInConflict("BCC342", occupancy))

        // CAT141-12 usa SEG_15:20 -> conflita com horário bloqueado pessoal
        val cat12 = offerings.first { it.code == "CAT141" }.turmas.first { it.id == "12" }
        val hits = SemesterPlannerEngine.getTurmaConflictsWithPlan(
            code = "CAT141",
            turma = cat12,
            occupancy = occupancy,
            blockedSlots = scenario.blockedSlots
        )
        assertTrue("Bloqueado" in hits)
    }

    @Test
    fun curriculumEvaluation_detectsCompletedBlockedPrereqsAndMinHours() {
        val matrix = DynamicCurriculumMatrix(
            id = "test_matrix",
            courseName = "Engenharia Teste",
            curriculumLabel = "2026/1",
            totalPeriods = 8,
            requiredActivitiesHours = 200,
            totalCourseHours = 3000,
            courses = listOf(
                DynamicCourseNode("BCC701", "Programação I", 60, 1),
                DynamicCourseNode("BCC425", "Sistemas Embutidos", 60, 5, prerequisites = listOf("BCC701")),
                DynamicCourseNode("BCC722", "Tempo Real", 60, 7, prerequisites = listOf("BCC425")),
                DynamicCourseNode("CAT490", "TCC I", 30, 8, minHoursRequired = 120)
            )
        )
        val completed = setOf("BCC701")

        val doneEval = SemesterPlannerEngine.evaluateCurriculumStatus("BCC701", matrix, completed, emptyList())
        assertEquals(PlannerAvailabilityStatus.COMPLETED, doneEval.status)

        val availEval = SemesterPlannerEngine.evaluateCurriculumStatus("BCC425", matrix, completed, emptyList())
        assertEquals(PlannerAvailabilityStatus.AVAILABLE, availEval.status)

        val blockedPrereq = SemesterPlannerEngine.evaluateCurriculumStatus("BCC722", matrix, completed, emptyList())
        assertEquals(PlannerAvailabilityStatus.BLOCKED, blockedPrereq.status)
        assertEquals(listOf("BCC425"), blockedPrereq.missingPrerequisites)
        assertTrue(blockedPrereq.note.orEmpty().contains("BCC425"))

        val blockedHours = SemesterPlannerEngine.evaluateCurriculumStatus("CAT490", matrix, completed, emptyList())
        assertEquals(PlannerAvailabilityStatus.BLOCKED, blockedHours.status)
        assertEquals(60, blockedHours.missingHours)
        assertTrue(blockedHours.note.orEmpty().contains("120h"))

        // Batch O(N) deve produzir resultados idênticos à avaliação individual
        val testOfferings = listOf("BCC701", "BCC425", "BCC722", "CAT490").map { code ->
            PlannerOffering(
                code = code,
                name = code,
                department = code.take(3),
                departmentName = "",
                modality = "PRESENCIAL",
                hoursWeek = 4,
                turmas = emptyList()
            )
        }
        val batch = SemesterPlannerEngine.evaluateCurriculumStatusesBatch(
            offerings = testOfferings,
            matrix = matrix,
            completedCodes = completed,
            planItems = listOf(PlannerItem("BCC425", "11", PlannerItemStatus.PLANNED))
        )
        assertEquals(PlannerAvailabilityStatus.COMPLETED, batch["BCC701"]?.status)
        assertEquals(PlannerAvailabilityStatus.PLANNED, batch["BCC425"]?.status)
        assertEquals(blockedPrereq, batch["BCC722"])
        assertEquals(blockedHours, batch["CAT490"])
    }

    @Test
    fun computeValidCombinations_keepsEnrolledLockedAndRespectsBlockedSlots() {
        val offerings = sampleOfferings()
        // BCC342 está ENROLLED na turma 11 (nunca pode trocar para 12)
        // CAT141 (11 ou 12) e BCC425 (11 ou 21) são PLANNED; CAT141-11 x BCC425-11 conflitam
        val scenario = PlannerScenario(
            id = "combo",
            name = "Combinações",
            items = listOf(
                PlannerItem("BCC342", "11", PlannerItemStatus.ENROLLED),
                PlannerItem("CAT141", "11", PlannerItemStatus.PLANNED),
                PlannerItem("BCC425", "11", PlannerItemStatus.PLANNED)
            ),
            blockedSlots = emptySet()
        )

        val combos = SemesterPlannerEngine.computeValidCombinations(scenario, offerings)
        // 3 pares válidos: (CAT141-11, BCC425-21), (CAT141-12, BCC425-11), (CAT141-12, BCC425-21)
        assertEquals(3, combos.size)
        assertTrue(combos.all { combo -> combo.first { it.code == "BCC342" }.turmaId == "11" })

        // Agora bloqueando SEG_15:20 (usado por CAT141-12), só deve sobrar 1 combinação: CAT141-11 + BCC425-21
        val blockedScenario = scenario.copy(blockedSlots = setOf("SEG_15:20"))
        val filteredCombos = SemesterPlannerEngine.computeValidCombinations(blockedScenario, offerings)
        assertEquals(1, filteredCombos.size)
        val only = filteredCombos.first()
        assertEquals("11", only.first { it.code == "CAT141" }.turmaId)
        assertEquals("21", only.first { it.code == "BCC425" }.turmaId)

        val applied = SemesterPlannerEngine.applyCombination(blockedScenario, only)
        assertEquals(0, SemesterPlannerEngine.getConflicts(SemesterPlannerEngine.getPlanOccupancy(applied, offerings)).size)
        assertEquals(0, SemesterPlannerEngine.currentCombinationIndex(applied, filteredCombos))
    }

    @Test
    fun applyPlannedToStudies_deduplicatesEnrolledAndRegistersCoursesWithMergedSlots() {
        val offerings = sampleOfferings()
        val repo = InMemoryCampusRepository()
        val semester = "2026.2"

        // Já existe BCC342 matriculada em Estudos
        val existingCourse = repo.createCourse(
            semester = semester,
            departmentId = "decom",
            name = "BCC342 - Introdução à Otimização",
            professor = "Prof. Marcone J.",
            workloadHours = 60
        )
        repo.addScheduleSlot(
            courseId = existingCourse.courseId,
            dayOfWeek = 1,
            startTime = "10:10",
            endTime = "12:00",
            building = "ICEB",
            room = "Sala 101",
            shortLocation = "ICEB"
        )

        // Cenário tem:
        // - BCC342 marcada como PLANNED (mas já existe em Estudos -> deve ser deduplicada!)
        // - CAT141 marcada como PLANNED (nova -> deve ser cadastrada com 2 blocos mesclados TER/QUI 13:30-15:10!)
        // - BCC425 marcada como ENROLLED (não é inclusão -> ignorada)
        val scenario = PlannerScenario(
            id = "apply-test",
            name = "Aplicar",
            items = listOf(
                PlannerItem("BCC342", "11", PlannerItemStatus.PLANNED),
                PlannerItem("CAT141", "11", PlannerItemStatus.PLANNED),
                PlannerItem("BCC425", "21", PlannerItemStatus.ENROLLED)
            )
        )

        val existingInStudies = repo.listDisciplines(semester, null)
        val preview = SemesterPlannerEngine.buildApplyToStudiesPreview(
            scenario = scenario,
            offerings = offerings,
            existingDisciplines = existingInStudies
        )

        assertEquals(listOf("BCC342"), preview.skippedAlreadyEnrolledCodes)
        assertEquals(1, preview.toAdd.size)
        val catDraft = preview.toAdd.first()
        assertEquals("CAT141", catDraft.code)
        assertEquals(2, catDraft.mergedSlots.size)
        assertEquals("13:30", catDraft.mergedSlots[0].startTime)
        assertEquals("15:10", catDraft.mergedSlots[0].endTime)

        val result = SemesterPlannerEngine.applyPlannedDraftsToRepository(
            repository = repo,
            semester = semester,
            preview = preview
        )
        assertEquals(1, result.addedCoursesCount)
        assertEquals(2, result.addedSlotsCount)
        assertEquals(1, result.skippedDuplicatesCount)
        assertTrue(result.slotConflictWarnings.isEmpty())

        val afterDisciplines = repo.listDisciplines(semester, null)
        assertEquals(2, afterDisciplines.size)
        val addedCat = afterDisciplines.firstOrNull { it.name.contains("CAT141") }
        assertNotNull(addedCat)
        val addedSlots = repo.listCourseSlots(addedCat!!.courseId)
        assertEquals(2, addedSlots.size)
        assertEquals(2, addedSlots[0].dayOfWeek)
        assertEquals("13:30", addedSlots[0].startTime)
        assertEquals("15:10", addedSlots[0].endTime)
    }

    @Test
    fun buildInitialScenarioFromEnrolled_matchesBestTurmaBySlots() {
        val offerings = sampleOfferings()
        val repo = InMemoryCampusRepository()
        val course = repo.createCourse(
            semester = "2026.2",
            departmentId = "decom",
            name = "BCC342 - Introdução à Otimização",
            professor = "Prof. Haroldo G.",
            workloadHours = 60
        )
        val slot = CourseScheduleSlotItem(
            slotId = "s1",
            courseId = course.courseId,
            dayOfWeek = 2,
            dayLabel = "TER",
            startTime = "19:00",
            endTime = "20:40",
            building = "ICEB",
            room = "",
            shortLocation = "ICEB"
        )

        val initial = SemesterPlannerEngine.buildInitialScenarioFromEnrolled(
            semester = "2026.2",
            enrolledDisciplines = listOf(course),
            slotsByCourseId = mapOf(course.courseId to listOf(slot)),
            offerings = offerings
        )

        assertEquals(1, initial.items.size)
        assertEquals("BCC342", initial.items.first().code)
        assertEquals("12", initial.items.first().turmaId)
        assertEquals(PlannerItemStatus.ENROLLED, initial.items.first().status)
    }

    @Test
    fun storeRoundTrip_andCustomImportJson() {
        val customJson = """
            [
              {
                "semestre": "2026/2",
                "departamento_sigla": "DECAT",
                "codigo": "CAT190",
                "disciplina": "Robótica Industrial",
                "turma": "11",
                "horario": "SEG 17:10 18:00, QUA 17:10 18:00",
                "local": "Escola de Minas",
                "professor": "Prof. Felipe R."
              }
            ]
        """.trimIndent()
        val imported = UfopOfferingsCatalog.parseCustomImportJson(customJson).getOrThrow()
        assertEquals(1, imported.size)
        assertEquals("CAT190", imported.first().code)
        assertEquals(4, imported.first().turmas.first().slots.size)

        val state = SemesterPlannerPersistedState(
            activeScenarioId = "plan-2",
            scenarios = listOf(
                PlannerScenario(
                    id = "plan-1",
                    name = "Plano 2026/2 · Principal",
                    items = listOf(PlannerItem("BCC342", "11", PlannerItemStatus.ENROLLED))
                ),
                PlannerScenario(
                    id = "plan-2",
                    name = "Plano 2026/2 · Alternativo",
                    items = listOf(PlannerItem("CAT190", "11", PlannerItemStatus.PLANNED)),
                    blockedSlots = setOf("SEX_19:00", "SEX_19:50")
                )
            ),
            customOfferings = imported
        )

        val tempDir = Files.createTempDirectory("planner_store_test").toFile()
        try {
            val file = File(tempDir, SemesterPlannerStore.STORE_FILE_NAME)
            assertTrue(SemesterPlannerStore.saveToFile(file, state))
            val loaded = SemesterPlannerStore.loadFromFile(file)
            assertNotNull(loaded)
            assertEquals("plan-2", loaded!!.activeScenarioId)
            assertEquals(2, loaded.scenarios.size)
            assertEquals(setOf("SEX_19:00", "SEX_19:50"), loaded.scenarios[1].blockedSlots)
            assertEquals(1, loaded.customOfferings.size)
            assertEquals("CAT190", loaded.customOfferings.first().code)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun buildApplyToStudiesPreview_avoidsFalseDuplicateOnHyphenatedTitles_andSignaturesAreOrderIndependent() {
        val repo = InMemoryCampusRepository()
        val semester = "2026.2"
        repo.createCourse(
            semester = semester,
            departmentId = "decom",
            name = "Introdução - Parte I",
            professor = "Prof. A",
            workloadHours = 60
        )

        val hyphenOffering = PlannerOffering(
            code = "BCC888",
            name = "Projeto - Parte I",
            department = "DECOM",
            departmentName = "Computação",
            modality = "PRESENCIAL",
            hoursWeek = 4,
            turmas = listOf(
                PlannerTurma(
                    id = "11",
                    label = "11T",
                    type = "T",
                    professors = listOf("Prof. B"),
                    building = "ICEB",
                    rawSchedule = "SEG 15:20-17:00(T)",
                    slots = UfopOfferingsCatalog.parseZeppelinScheduleString("SEG 15:20-17:00(T)")
                )
            )
        )
        val scenario = PlannerScenario(
            id = "hyphen-test",
            name = "Teste",
            items = listOf(PlannerItem("BCC888", "11", PlannerItemStatus.PLANNED))
        )
        val preview = SemesterPlannerEngine.buildApplyToStudiesPreview(
            scenario = scenario,
            offerings = listOf(hyphenOffering),
            existingDisciplines = repo.listDisciplines(semester, null)
        )
        assertEquals(1, preview.toAdd.size)
        assertTrue(preview.skippedAlreadyEnrolledCodes.isEmpty())

        // Assinaturas devem ser independentes da ordem dos itens
        val sigA = SemesterPlannerEngine.combinationSignature(
            listOf(
                PlannerCombinationAssignment("CAT141", "11"),
                PlannerCombinationAssignment("BCC342", "12")
            )
        )
        val sigB = SemesterPlannerEngine.combinationSignature(
            listOf(
                PlannerCombinationAssignment("BCC342", "12"),
                PlannerCombinationAssignment("CAT141", "11")
            )
        )
        assertEquals(sigA, sigB)

        val scen = PlannerScenario(
            id = "order-test",
            name = "Ordem",
            items = listOf(
                PlannerItem("CAT141", "11", PlannerItemStatus.PLANNED),
                PlannerItem("BCC342", "12", PlannerItemStatus.ENROLLED)
            )
        )
        assertEquals(sigB, SemesterPlannerEngine.scenarioSignature(scen))
        assertEquals(
            0,
            SemesterPlannerEngine.currentCombinationIndex(
                scen,
                listOf(
                    listOf(
                        PlannerCombinationAssignment("BCC342", "12"),
                        PlannerCombinationAssignment("CAT141", "11")
                    )
                )
            )
        )
    }

    @Test
    fun evaluateCurriculumStatus_unlocksWaivedPrereqFlagsConsecutivePeriodsAndPropagatesSeatRequest() {
        val matrix = DynamicCurriculumMatrix(
            id = "planner_waiver_2026_1",
            courseName = "Direito",
            curriculumLabel = "2026/1",
            totalPeriods = 10,
            requiredActivitiesHours = 200,
            totalCourseHours = 3600,
            courseCode = "DIR",
            courses = listOf(
                DynamicCourseNode("DIR101", "Base", 60, 1),
                DynamicCourseNode("DIR102", "Intermediária", 60, 2, prerequisites = listOf("DIR101")),
                DynamicCourseNode("DIR751", "Estágio I", 60, 7, minHoursRequired = 1500),
                DynamicCourseNode("DIR752", "Estágio II", 60, 8, prerequisites = listOf("DIR751"))
            )
        )
        val overrides = mapOf(
            "DIR101" to DynamicCourseOverride(
                code = "DIR101",
                roleOverride = DynamicCourseRoleOverride.WAIVED,
                countsAsPrereqWhenWaived = true
            ),
            "DIR751" to DynamicCourseOverride(
                code = "DIR751",
                prerequisiteWaived = true,
                seatOrClassRequest = DynamicSeatRequestType.SEAT_OPENING
            ),
            "DIR752" to DynamicCourseOverride(
                code = "DIR752",
                consecutivePeriodWaived = true
            )
        )
        val rules = DynamicGridRuleSettings(consecutivePeriodsWindow = 4, showConsecutivePeriodsAlert = true)

        val waived = SemesterPlannerEngine.evaluateCurriculumStatus("DIR101", matrix, emptySet(), emptyList(), overrides, rules)
        assertEquals(PlannerAvailabilityStatus.COMPLETED, waived.status)

        val dependent = SemesterPlannerEngine.evaluateCurriculumStatus("DIR102", matrix, emptySet(), emptyList(), overrides, rules)
        assertEquals(PlannerAvailabilityStatus.AVAILABLE, dependent.status)
        assertFalse(dependent.exceedsConsecutivePeriods)

        val unlocked = SemesterPlannerEngine.evaluateCurriculumStatus("DIR751", matrix, emptySet(), emptyList(), overrides, rules)
        assertEquals(PlannerAvailabilityStatus.AVAILABLE, unlocked.status)
        assertTrue(unlocked.unlockedByWaiver)
        assertEquals(1500, unlocked.missingHours)
        assertTrue(unlocked.exceedsConsecutivePeriods)
        assertEquals(DynamicSeatRequestType.SEAT_OPENING, unlocked.seatOrClassRequest)

        val pcWaived = SemesterPlannerEngine.evaluateCurriculumStatus("DIR752", matrix, emptySet(), emptyList(), overrides, rules)
        assertEquals(PlannerAvailabilityStatus.BLOCKED, pcWaived.status)
        assertFalse(pcWaived.exceedsConsecutivePeriods)
        assertTrue(pcWaived.consecutivePeriodWaived)
    }
}
