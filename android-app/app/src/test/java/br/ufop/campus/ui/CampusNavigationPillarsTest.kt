package br.ufop.campus.ui

import br.ufop.campus.MainActivity
import br.ufop.campus.core.ffi.AssessmentItem
import br.ufop.campus.core.ffi.AssessmentWithCourse
import br.ufop.campus.ui.agenda.filterUrgentDeadlines
import br.ufop.campus.ui.navigation.CampusTab
import br.ufop.campus.ui.navigation.resolveIncomingGradeDestination
import br.ufop.campus.ui.navigation.resolveWidgetTargetDestination
import br.ufop.campus.ui.studies.StudiesSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CampusNavigationPillarsTest {

    @Test
    fun primaryTabs_haveFiveCanonicalPillarsInExactOrder() {
        assertEquals(
            listOf(
                CampusTab.TODAY,
                CampusTab.STUDIES,
                CampusTab.CAMPUS,
                CampusTab.COURSE,
                CampusTab.PROFILE
            ),
            CampusTab.primaryTabs
        )
        assertEquals(
            listOf("Hoje", "Estudos", "Campus", "Curso", "Perfil"),
            CampusTab.primaryTabs.map { it.label }
        )
    }

    @Test
    fun studiesSegment_andWidgetOrDeepLinkRouting_resolveCanonically() {
        assertEquals(
            listOf("Matérias", "Atividades", "Grade"),
            StudiesSegment.entries.map { it.label }
        )

        val agendaDest = resolveWidgetTargetDestination(MainActivity.WIDGET_TARGET_AGENDA)
        assertEquals(CampusTab.TODAY, agendaDest.tab)
        assertNull(agendaDest.studiesSegment)

        val disciplinesDest = resolveWidgetTargetDestination(MainActivity.WIDGET_TARGET_DISCIPLINES)
        assertEquals(CampusTab.STUDIES, disciplinesDest.tab)
        assertEquals(StudiesSegment.SUBJECTS, disciplinesDest.studiesSegment)

        val activitiesDest = resolveWidgetTargetDestination(MainActivity.WIDGET_TARGET_ACTIVITIES)
        assertEquals(CampusTab.STUDIES, activitiesDest.tab)
        assertEquals(StudiesSegment.ACTIVITIES, activitiesDest.studiesSegment)

        val mapDest = resolveWidgetTargetDestination(MainActivity.WIDGET_TARGET_MAP)
        assertEquals(CampusTab.CAMPUS, mapDest.tab)
        assertNull(mapDest.studiesSegment)

        val fallbackDest = resolveWidgetTargetDestination("unknown")
        assertEquals(CampusTab.TODAY, fallbackDest.tab)
        assertNull(fallbackDest.studiesSegment)

        val ufopGradeDest = resolveIncomingGradeDestination()
        assertEquals(CampusTab.STUDIES, ufopGradeDest.tab)
        assertEquals(StudiesSegment.TIMETABLE, ufopGradeDest.studiesSegment)
    }

    @Test
    fun urgentDeadlineRadar_includesOnlyPendingTodayAndTomorrowAssessments() {
        val today = LocalDate.of(2026, 11, 10)
        val entries = listOf(
            sampleAssessment(id = "past", title = "Lista Antiga", dueDate = "2026-11-09", dueTime = "23:59", completed = false),
            sampleAssessment(id = "today_late", title = "Entrega TP1", dueDate = "2026-11-10", dueTime = "23:59", completed = false),
            sampleAssessment(id = "today_early", title = "Prova P1", dueDate = "2026-11-10", dueTime = "09:00", completed = false),
            sampleAssessment(id = "tomorrow", title = "Seminário", dueDate = "2026-11-11", dueTime = "14:00", completed = false),
            sampleAssessment(id = "done_today", title = "Quiz Concluído", dueDate = "2026-11-10", dueTime = "18:00", completed = true),
            sampleAssessment(id = "distant", title = "Prova Final", dueDate = "2026-11-12", dueTime = "10:00", completed = false),
            sampleAssessment(id = "invalid", title = "Sem data", dueDate = "", dueTime = "10:00", completed = false)
        )

        val urgent = filterUrgentDeadlines(assessments = entries, today = today)

        assertEquals(listOf("today_early", "today_late", "tomorrow"), urgent.map { it.id })
        assertTrue(urgent[0].isDueToday)
        assertTrue(urgent[1].isDueToday)
        assertFalse(urgent[2].isDueToday)
    }

    private fun sampleAssessment(
        id: String,
        title: String,
        dueDate: String,
        dueTime: String,
        completed: Boolean
    ): AssessmentWithCourse = AssessmentWithCourse(
        assessment = AssessmentItem(
            id = id,
            courseId = "bcc202",
            dayNumber = "10",
            monthShort = "NOV",
            title = title,
            kind = "Prova",
            dueTime = dueTime,
            dueDate = dueDate,
            completed = completed
        ),
        courseName = "Estrutura de Dados",
        departmentName = "DECOM",
        colorHex = "#6E56CF"
    )
}
