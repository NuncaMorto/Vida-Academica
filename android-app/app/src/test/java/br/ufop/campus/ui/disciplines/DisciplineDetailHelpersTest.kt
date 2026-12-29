package br.ufop.campus.ui.disciplines

import br.ufop.campus.core.ffi.AbsenceHistoryEntry
import br.ufop.campus.core.ffi.AssessmentItem
import br.ufop.campus.core.ffi.AttendanceStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisciplineDetailHelpersTest {

    private fun entry(
        id: String = "s1",
        date: String = "2026-09-14",
        status: AttendanceStatus,
        weight: Int,
        isExamDay: Boolean = false
    ) = AbsenceHistoryEntry(
        sessionId = id,
        slotId = "slot-1",
        courseId = "course-1",
        sessionDate = date,
        formattedDate = "14/09/2026",
        startTime = "08:00",
        endTime = "09:40",
        status = status,
        classWeight = weight,
        isExamDay = isExamDay,
        examTitle = if (isExamDay) "Prova 1" else null
    )

    @Test
    fun formatAbsenceHistoryPreview_distinguishesCancelledExamAndAbsencesWithoutZeroAulas() {
        assertEquals("Nenhuma falta registrada", formatAbsenceHistoryPreview(emptyList()))

        val cancelledPreview = formatAbsenceHistoryPreview(
            listOf(entry(status = AttendanceStatus.CANCELLED, weight = 0, isExamDay = false))
        )
        assertEquals("Última: 14/09 (cancelada)", cancelledPreview)
        assertFalse(cancelledPreview.contains("0 aulas"))

        val examSubstPreview = formatAbsenceHistoryPreview(
            listOf(entry(status = AttendanceStatus.ABSENT, weight = 0, isExamDay = true))
        )
        assertEquals("Última: 14/09 (prova)", examSubstPreview)
        assertFalse(examSubstPreview.contains("0 aulas"))

        val examPostponedPreview = formatAbsenceHistoryPreview(
            listOf(entry(status = AttendanceStatus.CANCELLED, weight = 0, isExamDay = true))
        )
        assertEquals("Última: 14/09 (prova adiada)", examPostponedPreview)
        assertFalse(examPostponedPreview.contains("0 aulas"))

        assertEquals(
            "Última: 14/09 (1 aula)",
            formatAbsenceHistoryPreview(listOf(entry(status = AttendanceStatus.ABSENT, weight = 1)))
        )
        assertEquals(
            "Última: 14/09 (2 aulas)",
            formatAbsenceHistoryPreview(listOf(entry(status = AttendanceStatus.ABSENT, weight = 2)))
        )
    }

    @Test
    fun formatAbsenceHistoryHeaderAndExpandedSummary_countsEachCategoryAccurately() {
        assertEquals("0 reg.", formatAbsenceHistoryHeaderSummary(emptyList()))
        assertEquals(
            "Nenhuma sessão marcada como falta ou cancelada",
            formatAbsenceHistoryExpandedSummary(emptyList())
        )

        val onlyCancelled = listOf(entry(status = AttendanceStatus.CANCELLED, weight = 0))
        assertEquals("1 canc.", formatAbsenceHistoryHeaderSummary(onlyCancelled))
        assertEquals(
            "1 aula cancelada em sessões de aula",
            formatAbsenceHistoryExpandedSummary(onlyCancelled)
        )

        val onlyExam = listOf(entry(status = AttendanceStatus.ABSENT, weight = 0, isExamDay = true))
        assertEquals("1 prova", formatAbsenceHistoryHeaderSummary(onlyExam))
        assertEquals(
            "1 prova em sessões de aula",
            formatAbsenceHistoryExpandedSummary(onlyExam)
        )

        val mixed = listOf(
            entry(id = "s1", status = AttendanceStatus.ABSENT, weight = 2),
            entry(id = "s2", status = AttendanceStatus.CANCELLED, weight = 0),
            entry(id = "s3", status = AttendanceStatus.ABSENT, weight = 0, isExamDay = true)
        )
        assertEquals("2f · 1 canc. · 1 prova", formatAbsenceHistoryHeaderSummary(mixed))
        assertEquals(
            "2 faltas · 1 aula cancelada · 1 prova em sessões de aula",
            formatAbsenceHistoryExpandedSummary(mixed)
        )
    }

    @Test
    fun formatDisciplineAssessmentsPreview_sortsPendingByDueDateAndIgnoresCompleted() {
        val later = AssessmentItem(
            id = "a1",
            courseId = "c1",
            title = "Prova 2",
            kind = "Prova",
            dueDate = "2026-11-20",
            dueTime = "10:00",
            dayNumber = "20",
            monthShort = "Nov",
            completed = false
        )
        val earlierDone = AssessmentItem(
            id = "a2",
            courseId = "c1",
            title = "Lista 1",
            kind = "Trabalho",
            dueDate = "2026-09-01",
            dueTime = "23:59",
            dayNumber = "01",
            monthShort = "Set",
            completed = true
        )
        val earliestPending = AssessmentItem(
            id = "a3",
            courseId = "c1",
            title = "Prova 1",
            kind = "Prova",
            dueDate = "2026-10-05",
            dueTime = "08:00",
            dayNumber = "05",
            monthShort = "Out",
            completed = false
        )

        val preview = formatDisciplineAssessmentsPreview(
            assessments = listOf(later, earlierDone, earliestPending),
            completedCount = 1
        )
        assertEquals("Próx: Prova 1 · 05/10", preview)

        assertEquals(
            "1 de 1 concluídas",
            formatDisciplineAssessmentsPreview(listOf(earlierDone), completedCount = 1)
        )
        assertEquals(
            "Nenhuma avaliação cadastrada",
            formatDisciplineAssessmentsPreview(emptyList(), completedCount = 0)
        )
        assertTrue(preview.contains("05/10"))
    }
}
