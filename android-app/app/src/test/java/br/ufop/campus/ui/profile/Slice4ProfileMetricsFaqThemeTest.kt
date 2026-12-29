package br.ufop.campus.ui.profile

import androidx.compose.ui.graphics.Color
import br.ufop.campus.BuildConfig
import br.ufop.campus.core.ffi.SemesterCreSummary
import br.ufop.campus.ui.theme.CampusAccentColor
import br.ufop.campus.ui.theme.HighContrastLightBackground
import br.ufop.campus.ui.theme.campusColorSchemeFor
import br.ufop.campus.ui.theme.contrastRatio
import br.ufop.campus.ui.update.formatBytes
import br.ufop.campus.widget.WidgetAccentThemeHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class Slice4ProfileMetricsFaqThemeTest {

    @Test
    fun feedbackPayload_whenIncludeAppVersionFalse_omitsVersionInPayloadAndUserAgent() {
        val payload = FeedbackPayload(
            category = "Visual",
            message = "Teste de privacidade da versão",
            senderName = "",
            campusLabel = "Ouro Preto · Morro do Cruzeiro",
            device = "TestDevice (Android 15)",
            screenshots = emptyList(),
            includeAppVersion = false
        )

        val body = buildMultipartBody(payload, "TestBoundary").toString(Charsets.UTF_8)
        assertTrue(body.contains("name=\"versao_app\""))
        assertTrue(body.contains("Omitida"))
        assertFalse(
            "versao_app must not leak BuildConfig.VERSION_NAME when includeAppVersion=false",
            body.contains(BuildConfig.VERSION_NAME)
        )

        val userAgent = resolveFeedbackUserAgent(includeAppVersion = false)
        assertEquals("VidaAcademica-Android", userAgent)
        assertFalse(userAgent.contains(BuildConfig.VERSION_NAME))
    }

    @Test
    fun feedbackPayload_whenIncludeAppVersionTrue_includesVersionInPayloadAndUserAgent() {
        val payload = FeedbackPayload(
            category = "Outro",
            message = "Envio padrão com versão",
            senderName = "Estudante",
            campusLabel = "Mariana · ICHS",
            device = "TestDevice (Android 15)",
            screenshots = emptyList(),
            includeAppVersion = true
        )

        val body = buildMultipartBody(payload, "TestBoundary").toString(Charsets.UTF_8)
        assertTrue(body.contains("name=\"versao_app\""))
        assertTrue(body.contains(BuildConfig.VERSION_NAME))
        assertEquals(
            "VidaAcademica-Android/${BuildConfig.VERSION_NAME}",
            resolveFeedbackUserAgent(includeAppVersion = true)
        )
    }

    @Test
    fun feedbackQueue_preservesIncludeAppVersionFalseAcrossRoundTrip() {
        val tempRoot = Files.createTempDirectory("ufop_fb_queue_test").toFile()
        try {
            val payload = FeedbackPayload(
                category = "Visual",
                message = "Mensagem offline",
                senderName = "",
                campusLabel = "Ouro Preto",
                device = "Device",
                screenshots = emptyList(),
                includeAppVersion = false
            )
            assertTrue(enqueuePayloadToDir(tempRoot, payload))
            val queuedDir = tempRoot.listFiles()?.firstOrNull { it.isDirectory }
            assertNotNull(queuedDir)

            val readResult = readQueuedPayload(queuedDir!!)
            assertTrue(readResult is QueuedPayloadReadResult.Loaded)
            val loaded = (readResult as QueuedPayloadReadResult.Loaded).payload
            assertFalse(loaded.includeAppVersion)
            assertEquals("Visual", loaded.category)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun creDeltaSummary_classifiesPositiveNeutralAndNegativeDeltas() {
        val base = SemesterCreSummary(
            semester = "2025.2",
            cre = 8.00,
            totalWorkloadHours = 240,
            approvedCount = 4,
            failedCount = 0,
            inProgressCount = 0,
            courses = emptyList()
        )
        assertNull(computeCreDeltaSummary(listOf(base)))

        val up = base.copy(semester = "2026.1", cre = 8.45)
        val upDelta = computeCreDeltaSummary(listOf(base, up))
        assertNotNull(upDelta)
        assertEquals(CreDeltaDirection.POSITIVE, upDelta!!.direction)
        assertEquals("+0,45 vs. 2025/2", upDelta.label)

        val same = base.copy(semester = "2026.1", cre = 8.00)
        val sameDelta = computeCreDeltaSummary(listOf(base, same))
        assertNotNull(sameDelta)
        assertEquals(CreDeltaDirection.NEUTRAL, sameDelta!!.direction)
        assertEquals("0,00 vs. 2025/2", sameDelta.label)

        val down = base.copy(semester = "2026.1", cre = 7.35)
        val downDelta = computeCreDeltaSummary(listOf(base, down))
        assertNotNull(downDelta)
        assertEquals(CreDeltaDirection.NEGATIVE, downDelta!!.direction)
        assertEquals("-0,65 vs. 2025/2", downDelta.label)
    }

    @Test
    fun metricsSemesterMatchAndGradePrivacyMask_followStrictRules() {
        assertTrue(isMatchingActiveSemester("2026.2", "2026/2"))
        assertTrue(isMatchingActiveSemester("2026/2", "2026.2"))
        assertFalse(isMatchingActiveSemester("2025.2", "2026/2"))
        assertFalse(isMatchingActiveSemester("", "2026/2"))

        assertEquals("••", formatTranscriptCourseGrade(grade = 9.2, isCreHidden = true))
        assertEquals("••", formatTranscriptCourseGrade(grade = null, isCreHidden = true))
        assertEquals("9.2", formatTranscriptCourseGrade(grade = 9.2, isCreHidden = false))
        assertEquals("--", formatTranscriptCourseGrade(grade = null, isCreHidden = false))

        val sparklineDesc = buildSparklineContentDescription(
            listOf(
                SemesterCreSummary("2025.2", 7.8, 180, 3, 0, 0, emptyList()),
                SemesterCreSummary("2026.1", 8.25, 240, 4, 0, 0, emptyList())
            )
        )
        assertTrue(sparklineDesc.contains("2025/2"))
        assertTrue(sparklineDesc.contains("7,80"))
        assertTrue(sparklineDesc.contains("2026/1"))
        assertTrue(sparklineDesc.contains("8,25"))
    }

    @Test
    fun faqSearch_normalizesDiacriticsAndRemovesNonexistentCalendarSearchCopy() {
        assertEquals("calendario academico", normalizeFaqSearchText("  Calendário Acadêmico  "))

        val calendarResults = filterProfileFaqItems(query = "calendario")
        assertTrue(calendarResults.any { it.id == "official_calendar_2026_2027" })

        val calendarAccentedResults = filterProfileFaqItems(query = "Cálendário")
        assertTrue(calendarAccentedResults.any { it.id == "official_calendar_2026_2027" })

        val calendarItem = calendarResults.first { it.id == "official_calendar_2026_2027" }
        assertFalse(
            "Calendar FAQ should not mention nonexistent search bar",
            calendarItem.answer.contains("ou a busca", ignoreCase = true)
        )

        val freqResults = filterProfileFaqItems(query = "frequencia")
        assertTrue(freqResults.any { it.id == "ufop_absences_25" })

        val securityResults = filterProfileFaqItems(query = "seguranca", topic = FaqTopicCategory.BACKUP)
        assertTrue(securityResults.any { it.id == "app_lock" })
    }

    @Test
    fun updateOverlayFormatBytes_usesPtBrLocale() {
        assertEquals("0 MB", formatBytes(0L))
        val fifteenPointFiveMb = (15.5 * 1024 * 1024).toLong()
        assertEquals("15,5 MB", formatBytes(fifteenPointFiveMb))
    }

    @Test
    fun paperLightAndOnyxDark_haveCorrectedTokensAndWidgetParity() {
        val paperLight = CampusAccentColor.PAPER.palette(isDark = false)
        assertEquals(Color(0xFFF6F4EF), paperLight.canvas)
        assertEquals(Color(0xFFFFFFFF), paperLight.surface1)

        val onyxDark = CampusAccentColor.ONYX.palette(isDark = true)
        assertEquals(Color(0xFF111110), onyxDark.canvas)
        assertEquals(Color(0xFF1B1A18), onyxDark.surface1)
        assertEquals(Color(0xFFECEAE4), onyxDark.ink)

        val widgetPaperLight = WidgetAccentThemeHelper.resolvePalette("PAPER", isDark = false)
        assertEquals(0xFFF6F4EF.toInt(), widgetPaperLight.canvas)
        assertEquals(0xFFFFFFFF.toInt(), widgetPaperLight.surface1)

        val widgetOnyxDark = WidgetAccentThemeHelper.resolvePalette("ONYX", isDark = true)
        assertEquals(0xFF111110.toInt(), widgetOnyxDark.canvas)
        assertEquals(0xFF1B1A18.toInt(), widgetOnyxDark.surface1)
        assertEquals(0xFFECEAE4.toInt(), widgetOnyxDark.ink)
    }

    @Test
    fun highContrastLight_allElevenPalettesAchieveWcagAaaSevenToOne() {
        CampusAccentColor.entries.forEach { accent ->
            val scheme = campusColorSchemeFor(
                darkTheme = false,
                accentColor = accent,
                highContrast = true
            )
            val primaryOnBg = contrastRatio(scheme.primary, HighContrastLightBackground)
            assertTrue(
                "${accent.name} High Contrast Light primary ($primaryOnBg) must be >= 7.0:1 on white",
                primaryOnBg >= 7.0
            )
            val onPrimaryOnPrimary = contrastRatio(scheme.onPrimary, scheme.primary)
            assertTrue(
                "${accent.name} High Contrast Light onPrimary ($onPrimaryOnPrimary) must be >= 7.0:1 on primary",
                onPrimaryOnPrimary >= 7.0
            )
        }
    }
}
