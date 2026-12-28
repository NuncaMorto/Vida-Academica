package br.ufop.campus.ui

import br.ufop.campus.core.ffi.AssessmentItem
import br.ufop.campus.core.ffi.AssessmentWithCourse
import br.ufop.campus.ui.activities.countActiveActivityFilters
import br.ufop.campus.ui.activities.filterActivityEntries
import br.ufop.campus.ui.agenda.buildCompactDaySummary
import br.ufop.campus.ui.profile.countActiveCalendarFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Slice3UiAndFilterBehaviorTest {

    // -------------------------------------------------------------------------
    // 1. DaySummaryHeader compact formatting & spoken accessibility description
    // -------------------------------------------------------------------------

    @Test
    fun daySummaryHeader_todayWithClassesAndCommitments_usesCompactSingleLineAndFullSpokenDate() {
        val summary = buildCompactDaySummary(
            selectedIsoDate = "2026-12-15",
            formattedDate = "Terça-feira, 15 de dezembro",
            classesCount = 3,
            commitmentsCount = 1,
            todayIsoDate = "2026-12-15"
        )

        assertEquals("Hoje", summary.dateToken)
        assertEquals("3 aulas • 1 compromisso", summary.countsToken)
        assertEquals("Hoje · 3 aulas • 1 compromisso", summary.compactLine)
        assertEquals(
            "Terça-feira, 15 de dezembro, 3 aulas e 1 compromisso",
            summary.spokenDescription
        )
    }

    @Test
    fun daySummaryHeader_sameWeekDay_usesShortWeekdayAndDayNumber() {
        // 2026-12-15 é terça-feira; 2026-12-14 é segunda-feira da mesma semana
        val summary = buildCompactDaySummary(
            selectedIsoDate = "2026-12-14",
            formattedDate = "Segunda-feira, 14 de dezembro",
            classesCount = 2,
            commitmentsCount = 0,
            todayIsoDate = "2026-12-15"
        )

        assertEquals("Seg, 14", summary.dateToken)
        assertEquals("2 aulas", summary.countsToken)
        assertEquals("Seg, 14 · 2 aulas", summary.compactLine)
        assertEquals("Segunda-feira, 14 de dezembro, 2 aulas", summary.spokenDescription)
    }

    @Test
    fun daySummaryHeader_outsideCurrentWeek_includesShortMonth() {
        val summary = buildCompactDaySummary(
            selectedIsoDate = "2026-10-14",
            formattedDate = "Quarta-feira, 14 de outubro",
            classesCount = 2,
            commitmentsCount = 0,
            todayIsoDate = "2026-12-15"
        )

        assertEquals("14 out", summary.dateToken)
        assertEquals("14 out · 2 aulas", summary.compactLine)
        assertEquals("Quarta-feira, 14 de outubro, 2 aulas", summary.spokenDescription)
    }

    @Test
    fun daySummaryHeader_freeDayAndOnlyCommitments_formatsCleanly() {
        val freeDay = buildCompactDaySummary(
            selectedIsoDate = "2026-12-15",
            formattedDate = "Terça-feira, 15 de dezembro",
            classesCount = 0,
            commitmentsCount = 0,
            todayIsoDate = "2026-12-15"
        )
        assertEquals("Hoje · Dia livre", freeDay.compactLine)
        assertEquals(
            "Terça-feira, 15 de dezembro, nenhuma aula nem compromisso",
            freeDay.spokenDescription
        )

        val onlyCommitments = buildCompactDaySummary(
            selectedIsoDate = "2026-12-15",
            formattedDate = "Terça-feira, 15 de dezembro",
            classesCount = 0,
            commitmentsCount = 2,
            todayIsoDate = "2026-12-15"
        )
        assertEquals("Hoje · 2 compromissos", onlyCommitments.compactLine)
        assertEquals("Terça-feira, 15 de dezembro, 2 compromissos", onlyCommitments.spokenDescription)
    }

    // -------------------------------------------------------------------------
    // 2. Activities combined filtering (text + filters + active filter count N)
    // -------------------------------------------------------------------------

    private fun sampleActivities(): List<AssessmentWithCourse> = listOf(
        AssessmentWithCourse(
            assessment = AssessmentItem(
                id = "a1",
                courseId = "c_mtm",
                dayNumber = "18",
                monthShort = "DEZ",
                title = "Prova 1 de Derivadas",
                kind = "Prova",
                dueTime = "10:00",
                dueDate = "2026-12-18",
                completed = false
            ),
            courseName = "Cálculo Diferencial e Integral I",
            departmentName = "DEMAT",
            colorHex = "#2563EB"
        ),
        AssessmentWithCourse(
            assessment = AssessmentItem(
                id = "a2",
                courseId = "c_bcc",
                dayNumber = "20",
                monthShort = "DEZ",
                title = "Entrega Trabalho Prático",
                kind = "Trabalho",
                dueTime = "23:59",
                dueDate = "2026-12-20",
                completed = true
            ),
            courseName = "Algoritmos e Estruturas de Dados",
            departmentName = "DECOM",
            colorHex = "#16A34A"
        ),
        AssessmentWithCourse(
            assessment = AssessmentItem(
                id = "a3",
                courseId = "c_his",
                dayNumber = "22",
                monthShort = "DEZ",
                title = "Apresentação Ouro Preto",
                kind = "Seminário",
                dueTime = "14:00",
                dueDate = "2026-12-22",
                completed = false
            ),
            courseName = "História do Brasil Colonial",
            departmentName = "DEHIS",
            colorHex = "#D97706"
        )
    )

    private val sampleCourseCodes = mapOf(
        "c_mtm" to "MTM122",
        "c_bcc" to "BCC202",
        "c_his" to "HIS104"
    )

    @Test
    fun activitiesFilter_matchesTitleCourseNameCourseCodeAndKindAccentInsensitively() {
        val entries = sampleActivities()

        // Busca por título
        assertEquals(
            listOf("a1"),
            filterActivityEntries(entries, emptySet(), false, null, "derivadas", sampleCourseCodes)
                .map { it.assessment.id }
        )

        // Busca por nome de disciplina sem acento ("calculo" -> "Cálculo...")
        assertEquals(
            listOf("a1"),
            filterActivityEntries(entries, emptySet(), false, null, "calculo", sampleCourseCodes)
                .map { it.assessment.id }
        )

        // Busca por código de disciplina ("bcc202")
        assertEquals(
            listOf("a2"),
            filterActivityEntries(entries, emptySet(), false, null, "bcc202", sampleCourseCodes)
                .map { it.assessment.id }
        )

        // Busca por tipo sem acento ("seminario" -> "Seminário")
        assertEquals(
            listOf("a3"),
            filterActivityEntries(entries, emptySet(), false, null, "seminario", sampleCourseCodes)
                .map { it.assessment.id }
        )
    }

    @Test
    fun activitiesFilter_combinesSearchQueryWithTypeCompletedAndDisciplineFilters() {
        val entries = sampleActivities()

        val matched = filterActivityEntries(
            entries = entries,
            selectedTypes = setOf("Trabalho", "Prova"),
            onlyCompleted = true,
            selectedCourseId = "c_bcc",
            searchQuery = "pratico",
            courseCodeById = sampleCourseCodes
        )
        assertEquals(listOf("a2"), matched.map { it.assessment.id })

        val excluded = filterActivityEntries(
            entries = entries,
            selectedTypes = setOf("Prova"),
            onlyCompleted = true,
            selectedCourseId = null,
            searchQuery = "derivadas",
            courseCodeById = sampleCourseCodes
        )
        assertTrue(excluded.isEmpty())
    }

    @Test
    fun activitiesActiveFilterCount_countsTypesCompletedAndDiscipline() {
        assertEquals(0, countActiveActivityFilters(emptySet(), false, null))
        assertEquals(1, countActiveActivityFilters(setOf("Prova"), false, null))
        assertEquals(2, countActiveActivityFilters(setOf("Prova", "Trabalho"), false, null))
        assertEquals(3, countActiveActivityFilters(setOf("Prova", "Trabalho"), true, null))
        assertEquals(4, countActiveActivityFilters(setOf("Prova", "Trabalho"), true, "c_bcc"))
        assertEquals(1, countActiveActivityFilters(emptySet(), false, "c_mtm"))
    }

    // -------------------------------------------------------------------------
    // 3. Calendar active filter count N
    // -------------------------------------------------------------------------

    @Test
    fun calendarActiveFilterCount_countsNonDefaultSemesterAndCategory() {
        assertEquals(
            0,
            countActiveCalendarFilters(
                selectedSemester = "2026.2",
                defaultSemester = "2026.2",
                selectedCategory = "Todos"
            )
        )
        assertEquals(
            1,
            countActiveCalendarFilters(
                selectedSemester = "2027.1",
                defaultSemester = "2026.2",
                selectedCategory = "Todos"
            )
        )
        assertEquals(
            1,
            countActiveCalendarFilters(
                selectedSemester = "2026.2",
                defaultSemester = "2026.2",
                selectedCategory = "Feriados & Recessos"
            )
        )
        assertEquals(
            2,
            countActiveCalendarFilters(
                selectedSemester = "2027.2",
                defaultSemester = "2026.2",
                selectedCategory = "Avaliações"
            )
        )
    }
}
