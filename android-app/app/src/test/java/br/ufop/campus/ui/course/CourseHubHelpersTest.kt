package br.ufop.campus.ui.course

import org.junit.Assert.assertEquals
import org.junit.Test

class CourseHubHelpersTest {

    @Test
    fun courseDocumentKind_neverAllowsDeadEndSyllabusAndHasExplicitCtaLabels() {
        assertEquals("ENROLLMENT", normalizeCourseDocumentKind("ENROLLMENT"))
        assertEquals("TRANSCRIPT", normalizeCourseDocumentKind("TRANSCRIPT"))
        assertEquals("ENROLLMENT", normalizeCourseDocumentKind("SYLLABUS"))
        assertEquals("ENROLLMENT", normalizeCourseDocumentKind("UNKNOWN"))

        assertEquals(
            "Selecionar Atestado de Matrícula (PDF)",
            formatCourseDocumentsCtaLabel("ENROLLMENT")
        )
        assertEquals(
            "Selecionar Histórico Escolar (PDF)",
            formatCourseDocumentsCtaLabel("TRANSCRIPT")
        )
        assertEquals(
            "Selecionar Atestado de Matrícula (PDF)",
            formatCourseDocumentsCtaLabel("SYLLABUS")
        )
    }

    @Test
    fun courseHeroAbsenceTone_reflectsRealAbsenceRiskAndNeutralWhenHiddenOrZero() {
        assertEquals(
            CourseHeroAbsenceTone.NEUTRAL,
            resolveCourseHeroAbsenceTone(
                isCreHidden = true,
                totalAbsences = 20,
                totalMaxAbsences = 20,
                coursesAtRisk = 2,
                hasDisciplineInAttention = true
            )
        )
        assertEquals(
            CourseHeroAbsenceTone.NEUTRAL,
            resolveCourseHeroAbsenceTone(
                isCreHidden = false,
                totalAbsences = 0,
                totalMaxAbsences = 0,
                coursesAtRisk = 0,
                hasDisciplineInAttention = false
            )
        )
        assertEquals(
            CourseHeroAbsenceTone.NEUTRAL,
            resolveCourseHeroAbsenceTone(
                isCreHidden = false,
                totalAbsences = 0,
                totalMaxAbsences = 60,
                coursesAtRisk = 0,
                hasDisciplineInAttention = false
            )
        )
        assertEquals(
            CourseHeroAbsenceTone.SAFE_GREEN,
            resolveCourseHeroAbsenceTone(
                isCreHidden = false,
                totalAbsences = 6,
                totalMaxAbsences = 60,
                coursesAtRisk = 0,
                hasDisciplineInAttention = false
            )
        )
        assertEquals(
            CourseHeroAbsenceTone.WARNING_AMBER,
            resolveCourseHeroAbsenceTone(
                isCreHidden = false,
                totalAbsences = 32,
                totalMaxAbsences = 60,
                coursesAtRisk = 0,
                hasDisciplineInAttention = false
            )
        )
        assertEquals(
            CourseHeroAbsenceTone.WARNING_AMBER,
            resolveCourseHeroAbsenceTone(
                isCreHidden = false,
                totalAbsences = 10,
                totalMaxAbsences = 60,
                coursesAtRisk = 0,
                hasDisciplineInAttention = true
            )
        )
        assertEquals(
            CourseHeroAbsenceTone.DANGER_RED,
            resolveCourseHeroAbsenceTone(
                isCreHidden = false,
                totalAbsences = 48,
                totalMaxAbsences = 60,
                coursesAtRisk = 0,
                hasDisciplineInAttention = false
            )
        )
        assertEquals(
            CourseHeroAbsenceTone.DANGER_RED,
            resolveCourseHeroAbsenceTone(
                isCreHidden = false,
                totalAbsences = 12,
                totalMaxAbsences = 60,
                coursesAtRisk = 1,
                hasDisciplineInAttention = false
            )
        )
    }
}
