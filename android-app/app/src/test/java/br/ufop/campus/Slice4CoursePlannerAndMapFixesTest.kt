package br.ufop.campus

import br.ufop.campus.core.curriculum.DynamicCurriculumCatalog
import br.ufop.campus.core.curriculum.DynamicGridEngine
import br.ufop.campus.core.curriculum.UfopCourseCurriculum
import br.ufop.campus.core.curriculum.UfopCurriculumCatalog
import br.ufop.campus.core.curriculum.UfopCurriculumSubject
import br.ufop.campus.core.ffi.DemoSeedBootstrap
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import br.ufop.campus.core.planner.PlannerOffering
import br.ufop.campus.core.planner.PlannerTurma
import br.ufop.campus.core.planner.SemesterPlannerEngine
import br.ufop.campus.core.planner.UfopOfferingsCatalog
import br.ufop.campus.core.storage.GradeExportStorage
import br.ufop.campus.core.uniffi.IndoorStatus
import br.ufop.campus.core.uniffi.MapLayer
import br.ufop.campus.core.uniffi.Rect2D
import br.ufop.campus.core.uniffi.RenderBatch
import br.ufop.campus.core.uniffi.RenderFeature
import br.ufop.campus.core.uniffi.RenderGeomKind
import br.ufop.campus.core.uniffi.RenderOccupancyKind
import br.ufop.campus.ui.map.computeCampusCoreBounds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class Slice4CoursePlannerAndMapFixesTest {

    @Before
    fun setUp() {
        UfopCurriculumCatalog.setCachedCoursesForTesting(null)
        DynamicCurriculumCatalog.clearCachesForTesting()
    }

    @After
    fun tearDown() {
        UfopCurriculumCatalog.setCachedCoursesForTesting(null)
        DynamicCurriculumCatalog.clearCachesForTesting()
    }

    @Test
    fun demoSeed_syncsApprovedTranscriptCoursesIntoDynamicGridImmediately() {
        val repo = InMemoryCampusRepository()
        DemoSeedBootstrap.seedDemoShowcase(repo, today = LocalDate.of(2026, 12, 22))

        val matrix = DynamicCurriculumCatalog.engControleAutomacao2026_1
        val completed = repo.getDynamicGridCompletedCodes(matrix.id)
        val expectedApproved = setOf("ARQ700", "BCC703", "CAT410", "MTM122", "MTM730")

        assertEquals(expectedApproved, completed)

        val summary = DynamicGridEngine.summarize(matrix, completed)
        assertEquals(5, summary.completedCount)
        assertEquals(300, summary.completedHours)
        assertEquals(2880, summary.totalGridHours)
        assertTrue(summary.completionPercent >= 10)
    }

    @Test
    fun transcriptImport_syncsRealCatalogCourseAndRespectsSubsequentManualClear() {
        val comCourse = UfopCourseCurriculum(
            code = "COM",
            name = "Ciência da Computação",
            degree = "Bacharelado",
            campus = "Ouro Preto",
            curriculumVersion = "2026/2 (currículo 5)",
            chMandatory = 2640,
            chOptional = 0,
            chElective = 360,
            chExtension = 0,
            chActivities = 300,
            chTotal = 3300,
            status = "active",
            effectiveFromYear = 2026,
            effectiveFromSemester = 2,
            subjects = listOf(
                UfopCurriculumSubject(
                    code = "BCC201",
                    name = "Introdução à Programação",
                    departmentId = "decom",
                    departmentCode = "DECOM",
                    period = 1,
                    type = "Obrigatória",
                    chs = 60,
                    che = 0,
                    cha = 72,
                    weeklyTheory = 2,
                    weeklyPractice = 2,
                    prerequisites = emptyList()
                ),
                UfopCurriculumSubject(
                    code = "BCC202",
                    name = "Estruturas de Dados I",
                    departmentId = "decom",
                    departmentCode = "DECOM",
                    period = 2,
                    type = "Obrigatória",
                    chs = 60,
                    che = 0,
                    cha = 72,
                    weeklyTheory = 2,
                    weeklyPractice = 2,
                    prerequisites = listOf("BCC201")
                ),
                UfopCurriculumSubject(
                    code = "MTM122",
                    name = "Cálculo Diferencial e Integral I",
                    departmentId = "demat",
                    departmentCode = "DEMAT",
                    period = 1,
                    type = "Obrigatória",
                    chs = 90,
                    che = 0,
                    cha = 108,
                    weeklyTheory = 6,
                    weeklyPractice = 0,
                    prerequisites = emptyList()
                )
            )
        )

        val repo = InMemoryCampusRepository()
        val transcriptText = """
            UNIVERSIDADE FEDERAL DE OURO PRETO
            HISTÓRICO ESCOLAR
            Aluno: Ana Clara   Matrícula: 26.2.1234
            Curso: Ciência da Computação
            2026/2 BCC201 - Introdução à Programação 60/72 8,5 0/72 AP
            2026/2 MTM122 - Cálculo Diferencial e Integral I 90/108 7,8 0/108 AP
        """.trimIndent()

        // Importa antes de o catálogo JSON estar em cache (cenário real de startup)
        val creReport = repo.importAcademicTranscriptText(transcriptText)
        val resolution = DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = repo.getStudentProfile().courseName,
            registrationNumber = repo.getStudentProfile().registrationNumber,
            earliestTranscriptSemester = "2026.2",
            catalogCourses = listOf(comCourse),
            campusHint = "Ouro Preto"
        )
        assertTrue(resolution.isCourseMatched)

        val synced = DynamicCurriculumCatalog.syncTranscriptApprovedCodesIfNeeded(
            repository = repo,
            resolution = resolution,
            creReport = creReport
        )
        assertEquals(setOf("BCC201", "MTM122"), synced)
        assertEquals(setOf("BCC201", "MTM122"), repo.getDynamicGridCompletedCodes(resolution.matrix.id))

        // Se o estudante limpar manualmente a Grade Dinâmica, não deve repopular automaticamente com o mesmo histórico
        repo.saveDynamicGridCompletedCodes(resolution.matrix.id, emptySet())
        val afterManualClear = DynamicCurriculumCatalog.syncTranscriptApprovedCodesIfNeeded(
            repository = repo,
            resolution = resolution,
            creReport = creReport
        )
        assertTrue(afterManualClear.isEmpty())
    }

    @Test
    fun demoSeed_enrolledSlotsMatchOfficialPlannerTurmasWithoutConflicts() {
        val repo = InMemoryCampusRepository()
        DemoSeedBootstrap.seedDemoShowcase(repo, today = LocalDate.of(2026, 12, 22))
        val enrolled = repo.listDisciplines("2026.2", null)
        val slotsByCourseId = enrolled.associate { it.courseId to repo.listCourseSlots(it.courseId) }

        val officialOfferings = listOf(
            PlannerOffering(
                code = "BCC704",
                name = "Algoritmos e Estruturas de Dados",
                department = "DECOM",
                hoursWeek = 4,
                turmas = listOf(
                    PlannerTurma("21", "21T+P", "T+P", emptyList(), "BLOCO DE SALAS DE AULA", slots = UfopOfferingsCatalog.parseZeppelinScheduleString("SEG 21:00-22:40(T) / QUA 21:00-22:40(P)"))
                )
            ),
            PlannerOffering(
                code = "CAT411",
                name = "Introdução à Aquisição de Dados e Controle",
                department = "DECAT",
                hoursWeek = 2,
                turmas = listOf(
                    PlannerTurma("11", "11T+P", "T+P", emptyList(), "ESCOLA DE MINAS", slots = UfopOfferingsCatalog.parseZeppelinScheduleString("TER 19:00-20:40(T+P)"))
                )
            ),
            PlannerOffering(
                code = "FIS106",
                name = "Fundamentos de Mecânica",
                department = "DEFIS",
                hoursWeek = 4,
                turmas = listOf(
                    PlannerTurma("89", "89T", "T", emptyList(), "ICEB", slots = UfopOfferingsCatalog.parseZeppelinScheduleString("SEG 17:10-18:50(T) / QUA 17:10-18:50(T)")),
                    PlannerTurma("90", "90T", "T", emptyList(), "ICEB", slots = UfopOfferingsCatalog.parseZeppelinScheduleString("SEG 10:10-12:00(T) / QUA 10:10-12:00(T)"))
                )
            ),
            PlannerOffering(
                code = "MTM123",
                name = "Cálculo Diferencial e Integral II",
                department = "DEMAT",
                hoursWeek = 4,
                turmas = listOf(
                    PlannerTurma("1", "1T", "T", emptyList(), "ICEB", slots = UfopOfferingsCatalog.parseZeppelinScheduleString("TER 17:10-18:50(T) / QUI 17:10-18:50(T)")),
                    PlannerTurma("4", "4T", "T", emptyList(), "ICEB", slots = UfopOfferingsCatalog.parseZeppelinScheduleString("TER 08:20-10:10(T) / QUI 08:20-10:10(T)"))
                )
            ),
            PlannerOffering(
                code = "QUI075",
                name = "Química Geral B",
                department = "DEQUI",
                hoursWeek = 2,
                turmas = listOf(
                    PlannerTurma("11", "11T", "T", emptyList(), "ICEB", slots = UfopOfferingsCatalog.parseZeppelinScheduleString("TER 10:10-12:00(T)"))
                )
            ),
            PlannerOffering(
                code = "QUI022",
                name = "Química Geral Experimental AB",
                department = "DEQUI",
                hoursWeek = 2,
                turmas = listOf(
                    PlannerTurma("1", "1P", "P", emptyList(), "ICEB", slots = UfopOfferingsCatalog.parseZeppelinScheduleString("QUI 10:10-12:00(P)")),
                    PlannerTurma("5", "5P", "P", emptyList(), "ICEB", slots = UfopOfferingsCatalog.parseZeppelinScheduleString("SEX 08:20-10:10(P)"))
                )
            )
        )

        val scenario = SemesterPlannerEngine.buildInitialScenarioFromEnrolled(
            semester = "2026.2",
            enrolledDisciplines = enrolled,
            slotsByCourseId = slotsByCourseId,
            offerings = officialOfferings
        )

        val byCode = scenario.items.associateBy { it.code }
        assertEquals(6, byCode.size)
        assertEquals("21", byCode["BCC704"]?.turmaId)
        assertEquals("11", byCode["CAT411"]?.turmaId)
        assertEquals("90", byCode["FIS106"]?.turmaId)
        assertEquals("4", byCode["MTM123"]?.turmaId)
        assertEquals("11", byCode["QUI075"]?.turmaId)
        assertEquals("5", byCode["QUI022"]?.turmaId)

        val occupancy = SemesterPlannerEngine.getPlanOccupancy(scenario, officialOfferings)
        assertTrue(SemesterPlannerEngine.getConflicts(occupancy).isEmpty())
    }

    @Test
    fun gradeExportStorage_buildsExactRelativePathFilterWithoutLikePrefixLeak() {
        val (selection, args) = GradeExportStorage.buildExactMediaStoreQuery(
            relativePath = "Documents/VidaAcademica/Grades/",
            displayName = "minha_grade.ufopgrade"
        )

        assertFalse("Selection não deve usar LIKE com prefixo aberto", selection.contains("LIKE", ignoreCase = true))
        assertTrue(selection.contains("= ? OR"))
        assertEquals(3, args.size)
        assertEquals("Documents/VidaAcademica/Grades", args[0])
        assertEquals("Documents/VidaAcademica/Grades/", args[1])
        assertEquals("minha_grade.ufopgrade", args[2])
    }

    @Test
    fun computeCampusCoreBounds_ignoresDistantBusRoutesForTighterInitialFraming() {
        val building = RenderFeature(
            id = "b_iceb",
            layer = MapLayer.BUILDING,
            geomKind = RenderGeomKind.POLYGON,
            ringStartIdx = 0u,
            ringCount = 0u,
            pointX = 0f,
            pointY = 0f,
            labelX = 10f,
            labelY = 10f,
            bboxMinX = -40f,
            bboxMinY = -20f,
            bboxMaxX = 60f,
            bboxMaxY = 50f,
            minZoom = 0f,
            primaryLabel = "ICEB",
            secondaryLabel = "",
            category = "academic",
            poiType = null,
            indoorStatus = IndoorStatus.EXTERIOR_ONLY,
            occupancy = RenderOccupancyKind.NONE,
            occupancyLabel = null,
            isMock = false
        )
        val distantBusRoute = RenderFeature(
            id = "bus_01",
            layer = MapLayer.BUS_ROUTE,
            geomKind = RenderGeomKind.POLYLINE,
            ringStartIdx = 0u,
            ringCount = 0u,
            pointX = 0f,
            pointY = 0f,
            labelX = 500f,
            labelY = 400f,
            bboxMinX = -300f,
            bboxMinY = -250f,
            bboxMaxX = 700f,
            bboxMaxY = 600f,
            minZoom = 0f,
            primaryLabel = "Linha 01",
            secondaryLabel = "",
            category = "bus_route",
            poiType = null,
            indoorStatus = IndoorStatus.EXTERIOR_ONLY,
            occupancy = RenderOccupancyKind.NONE,
            occupancyLabel = null,
            isMock = false
        )
        val batch = RenderBatch(
            campusId = "OP_MC",
            campusName = "Morro do Cruzeiro",
            activeFloor = 0,
            availableFloors = listOf(0),
            bounds = Rect2D(-300f, -250f, 700f, 600f),
            coords = emptyList(),
            ringStarts = emptyList(),
            ringCounts = emptyList(),
            items = listOf(building, distantBusRoute),
            floorLabels = emptyList(),
            attribution = "OSM"
        )

        val coreBounds = computeCampusCoreBounds(batch)
        assertEquals(-40f, coreBounds.minX, 0.01f)
        assertEquals(-20f, coreBounds.minY, 0.01f)
        assertEquals(60f, coreBounds.maxX, 0.01f)
        assertEquals(50f, coreBounds.maxY, 0.01f)
    }
}
