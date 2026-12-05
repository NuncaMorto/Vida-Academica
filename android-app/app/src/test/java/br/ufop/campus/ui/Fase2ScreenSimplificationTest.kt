package br.ufop.campus.ui

import br.ufop.campus.core.uniffi.PoiType
import br.ufop.campus.ui.agenda.AGENDA_BANNER_ERROR_ID
import br.ufop.campus.ui.agenda.AGENDA_BANNER_SEMESTER_ID
import br.ufop.campus.ui.agenda.AGENDA_BANNER_STATUS_ID
import br.ufop.campus.ui.agenda.buildAgendaBannerItems
import br.ufop.campus.ui.curriculum.buildDynamicGridOverflowActions
import br.ufop.campus.ui.designsystem.CampusBannerPriority
import br.ufop.campus.ui.designsystem.selectActiveCampusBanner
import br.ufop.campus.ui.disciplines.countActiveDisciplineFilters
import br.ufop.campus.ui.disciplines.formatDisciplineFiltersChipLabel
import br.ufop.campus.ui.map.countActiveMapPoiFilters
import br.ufop.campus.ui.map.formatMapFiltersChipLabel
import br.ufop.campus.ui.timetable.buildTimetableOverflowActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Fase2ScreenSimplificationTest {

    @Test
    fun agendaBanners_mapPrioritiesCorrectly_andShowAtMostOneSimultaneously() {
        assertNull(
            selectActiveCampusBanner(
                buildAgendaBannerItems(
                    actionErrorMessage = null,
                    semesterRangeNotice = null,
                    statusBannerMessage = null
                )
            )
        )

        val allThree = buildAgendaBannerItems(
            actionErrorMessage = "Falha ao salvar aula",
            semesterRangeNotice = "Fora do período letivo",
            statusBannerMessage = "Check-in salvo"
        )
        assertEquals(3, allThree.size)

        val activeFirst = selectActiveCampusBanner(allThree)
        assertEquals(AGENDA_BANNER_ERROR_ID, activeFirst?.id)
        assertEquals(CampusBannerPriority.ERROR, activeFirst?.priority)

        val warningAndInfo = buildAgendaBannerItems(
            actionErrorMessage = null,
            semesterRangeNotice = "Fora do período letivo",
            statusBannerMessage = "Check-in salvo"
        )
        val activeSecond = selectActiveCampusBanner(warningAndInfo)
        assertEquals(AGENDA_BANNER_SEMESTER_ID, activeSecond?.id)
        assertEquals(CampusBannerPriority.WARNING, activeSecond?.priority)

        val infoOnly = buildAgendaBannerItems(
            actionErrorMessage = null,
            semesterRangeNotice = null,
            statusBannerMessage = "Check-in salvo"
        )
        val activeThird = selectActiveCampusBanner(infoOnly)
        assertEquals(AGENDA_BANNER_STATUS_ID, activeThird?.id)
        assertEquals(CampusBannerPriority.INFO, activeThird?.priority)
    }

    @Test
    fun disciplinesFilters_countAndFormatActiveFilters() {
        assertEquals(0, countActiveDisciplineFilters(null, "2026.2", "2026.2"))
        assertEquals("Filtros", formatDisciplineFiltersChipLabel(0))

        assertEquals(1, countActiveDisciplineFilters("DECOM", "2026.2", "2026.2"))
        assertEquals("Filtros (1)", formatDisciplineFiltersChipLabel(1))

        assertEquals(1, countActiveDisciplineFilters(null, "2026.1", "2026.2"))
        assertEquals(2, countActiveDisciplineFilters("DECOM", "2026.1", "2026.2"))
        assertEquals("Filtros (2)", formatDisciplineFiltersChipLabel(2))
    }

    @Test
    fun mapFilters_countAndFormatActivePoiFilter() {
        assertEquals(0, countActiveMapPoiFilters(null))
        assertEquals("Filtros ▾", formatMapFiltersChipLabel(null))

        assertEquals(1, countActiveMapPoiFilters(PoiType.LIBRARY))
        assertEquals("Filtros (1) ▾", formatMapFiltersChipLabel(PoiType.LIBRARY))
    }

    @Test
    fun timetableOverflowActions_includeSecondaryControlsAndConditionalSemesterAction() {
        val singleSemesterActions = buildTimetableOverflowActions(
            effectiveSemester = "2026.2",
            availableSemesters = listOf("2026.2"),
            isLandscape = false,
            isReducedMode = false,
            showFullDayGrid = false,
            onToggleLandscape = {},
            onToggleReducedMode = {},
            onToggleFullDayGrid = {},
            onOpenSemesterSheet = {}
        )
        assertEquals(
            listOf("timetable_orientation", "timetable_density", "timetable_hours"),
            singleSemesterActions.map { it.id }
        )

        val multiSemesterActions = buildTimetableOverflowActions(
            effectiveSemester = "2026.2",
            availableSemesters = listOf("2026.2", "2026.1"),
            isLandscape = true,
            isReducedMode = true,
            showFullDayGrid = true,
            onToggleLandscape = {},
            onToggleReducedMode = {},
            onToggleFullDayGrid = {},
            onOpenSemesterSheet = {}
        )
        assertEquals(4, multiSemesterActions.size)
        assertEquals("Orientação vertical", multiSemesterActions[0].label)
        assertEquals("Densidade normal", multiSemesterActions[1].label)
        assertEquals("Mostrar só meus horários", multiSemesterActions[2].label)
        assertEquals("Semestre (2026.2)", multiSemesterActions[3].label)
    }

    @Test
    fun dynamicGridOverflowActions_toggleOrientationAndRespectCompletedCount() {
        var selectedHorizontal: Boolean? = null
        val emptyCompletedActions = buildDynamicGridOverflowActions(
            isHorizontal = true,
            completedCount = 0,
            onSelectOrientation = { selectedHorizontal = it },
            onRequestClear = {}
        )
        assertEquals(2, emptyCompletedActions.size)
        assertEquals("Exibição vertical", emptyCompletedActions[0].label)
        assertFalse(emptyCompletedActions[1].enabled)
        assertTrue(emptyCompletedActions[1].isDestructive)

        emptyCompletedActions[0].onClick()
        assertEquals(false, selectedHorizontal)

        val withCompletedActions = buildDynamicGridOverflowActions(
            isHorizontal = false,
            completedCount = 3,
            onSelectOrientation = { selectedHorizontal = it },
            onRequestClear = {}
        )
        assertEquals("Exibição horizontal", withCompletedActions[0].label)
        assertTrue(withCompletedActions[1].enabled)
        withCompletedActions[0].onClick()
        assertEquals(true, selectedHorizontal)
    }
}
