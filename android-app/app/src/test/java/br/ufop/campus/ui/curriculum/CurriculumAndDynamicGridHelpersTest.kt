package br.ufop.campus.ui.curriculum

import br.ufop.campus.core.curriculum.DynamicCourseStatus
import br.ufop.campus.core.curriculum.UfopCourseCurriculum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurriculumAndDynamicGridHelpersTest {

    @Test
    fun matrixClockHoursConversion_prefersChsAndRoundsChaCorrectly() {
        assertEquals(60, resolveMatrixSubjectClockHours(chs = 60, cha = 72))
        assertEquals(60, resolveMatrixSubjectClockHours(chs = 0, cha = 72))
        assertEquals(30, resolveMatrixSubjectClockHours(chs = 0, cha = 36))
        assertEquals(45, resolveMatrixSubjectClockHours(chs = 0, cha = 54))
        assertEquals(15, resolveMatrixSubjectClockHours(chs = 0, cha = 18))
        // Rounding check: 50 * 50 / 60 = 41.666... -> rounds to 42 instead of truncating to 41
        assertEquals(42, convertClassHoursToClockHours(50))
        assertEquals(42, resolveMatrixSubjectClockHours(chs = 0, cha = 50))
        assertEquals(42, resolveMatrixSubjectDisplayClockHours(chs = 0, cha = 50))

        // Zero fallback: createCourse defaults to 60h, display stays 0h
        assertEquals(60, resolveMatrixSubjectClockHours(chs = 0, cha = 0))
        assertEquals(0, resolveMatrixSubjectDisplayClockHours(chs = 0, cha = 0))
        assertEquals(0, convertClassHoursToClockHours(0))
        assertEquals(0, convertClassHoursToClockHours(-10))
    }

    @Test
    fun curriculumTopBarSubtitle_formatsCodeAndVersionCleanly() {
        assertNull(formatCurriculumTopBarSubtitle(null))
        val eco = UfopCourseCurriculum(
            code = "ECO",
            name = "Ciências Econômicas",
            degree = "Bacharelado",
            campus = "Mariana",
            curriculumVersion = "currículo 3",
            chMandatory = 2400,
            chOptional = 0,
            chElective = 300,
            chExtension = 200,
            chActivities = 100,
            chTotal = 3000,
            status = "ativo",
            subjects = emptyList(),
            effectiveFromYear = 2022,
            effectiveFromSemester = 1
        )
        assertEquals("ECO · Currículo 3", formatCurriculumTopBarSubtitle(eco))
    }

    @Test
    fun dynamicCourseCardHelpers_coverElectiveLabelSystemFontScaleAndEnrolledLockedA11y() {
        assertEquals("60h", formatDynamicCourseWorkloadLabel(60, isElective = false))
        assertEquals("60h · Eletiva", formatDynamicCourseWorkloadLabel(60, isElective = true))

        assertFalse(shouldRelaxDynamicCardHeight(fontScaleMultiplier = 1.0f, systemFontScale = 1.0f))
        assertFalse(shouldRelaxDynamicCardHeight(fontScaleMultiplier = 1.05f, systemFontScale = 1.05f))
        assertTrue(shouldRelaxDynamicCardHeight(fontScaleMultiplier = 1.15f, systemFontScale = 1.0f))
        assertTrue(shouldRelaxDynamicCardHeight(fontScaleMultiplier = 1.0f, systemFontScale = 1.15f))

        val enrolledLocked = resolveDynamicCourseA11yCopy(
            code = "BCC222",
            status = DynamicCourseStatus.LOCKED,
            isEnrolled = true,
            missingPrerequisitesText = "BCC201"
        )
        assertEquals("Ver pré-requisitos de BCC222", enrolledLocked.clickActionLabel)
        assertTrue(enrolledLocked.statusDescription.contains("Cursando"))
        assertTrue(enrolledLocked.statusDescription.contains("BCC201"))
        assertFalse(enrolledLocked.statusDescription.contains("marcar como concluída"))

        val enrolledAvailable = resolveDynamicCourseA11yCopy(
            code = "BCC202",
            status = DynamicCourseStatus.AVAILABLE,
            isEnrolled = true,
            missingPrerequisitesText = ""
        )
        assertEquals("Marcar BCC202 como concluída", enrolledAvailable.clickActionLabel)
        assertTrue(enrolledAvailable.statusDescription.contains("Cursando"))
    }
}
