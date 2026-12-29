package br.ufop.campus.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import br.ufop.campus.core.surveys.CommunitySurvey
import br.ufop.campus.core.surveys.CommunitySurveyUiState
import br.ufop.campus.core.surveys.SurveyStatus
import br.ufop.campus.ui.navigation.computePaddedSpotlightRect
import br.ufop.campus.ui.profile.OnboardingStep
import br.ufop.campus.ui.surveys.DEFAULT_SURVEY_POPUP_AUTO_DISMISS_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OnboardingTourAndSurveyRefinementTest {

    private fun mainSourceFile(relativePath: String): File {
        val candidates = listOf(
            File("src/main/$relativePath"),
            File("app/src/main/$relativePath"),
            File("android-app/app/src/main/$relativePath")
        )
        return candidates.first { it.isFile }
    }

    @Test
    fun onboardingSteps_startWithWelcomeAndMatchRefinedCopy() {
        assertEquals(OnboardingStep.WELCOME, OnboardingStep.entries.first())
        assertEquals(0, OnboardingStep.WELCOME.stepNumber)
        assertEquals(1, OnboardingStep.PROFILE_AND_ATTESTATION.stepNumber)
        assertTrue(
            "Etapa 1 não deve exibir subtítulo longo abaixo de 'Bem-vindo ao Vida Acadêmica'",
            OnboardingStep.PROFILE_AND_ATTESTATION.subtitle.isBlank()
        )
        assertTrue(
            "Etapa 2 deve unificar a orientação sobre disciplinas faltantes e envio posterior",
            OnboardingStep.SYLLABUS_UPLOAD.subtitle.contains("faltar alguma disciplina", ignoreCase = true) &&
                OnboardingStep.SYLLABUS_UPLOAD.subtitle.contains("depois", ignoreCase = true)
        )
    }

    @Test
    fun computePaddedSpotlightRect_expandsSymmetricallyAndClampsToSafeMargins() {
        val container = IntSize(width = 1080, height = 2400)
        val raw = Rect(left = 60f, top = 120f, right = 1020f, bottom = 360f)

        val padded = computePaddedSpotlightRect(
            rawRect = raw,
            containerSize = container,
            horizontalPadPx = 36f,
            verticalPadPx = 30f,
            edgeMarginPx = 18f,
            minTopPx = 24f
        )

        assertEquals(24f, padded.left, 0.01f)
        assertEquals(90f, padded.top, 0.01f)
        assertEquals(1056f, padded.right, 0.01f)
        assertEquals(390f, padded.bottom, 0.01f)

        // Quando muito perto da borda, respeita margem mínima sem vazar
        val edgeRaw = Rect(left = 10f, top = 20f, right = 1075f, bottom = 2395f)
        val clamped = computePaddedSpotlightRect(
            rawRect = edgeRaw,
            containerSize = container,
            horizontalPadPx = 36f,
            verticalPadPx = 30f,
            edgeMarginPx = 18f,
            minTopPx = 24f
        )
        assertEquals(18f, clamped.left, 0.01f)
        assertEquals(24f, clamped.top, 0.01f)
        assertEquals(1062f, clamped.right, 0.01f)
        assertEquals(2382f, clamped.bottom, 0.01f)

        assertEquals(
            Rect.Zero,
            computePaddedSpotlightRect(Rect.Zero, container, 24f, 24f, 12f)
        )
    }

    @Test
    fun surveySessionAutoDismiss_hidesHomePopupWithoutHidingFromProfileList() {
        val survey = CommunitySurvey(
            id = "survey_beta_01",
            title = "Avaliação Beta",
            description = "Sua opinião ajuda o app.",
            status = SurveyStatus.ACTIVE,
            targetCampus = null,
            showResultsAfterVote = true,
            startsAt = null,
            endsAt = null,
            questions = emptyList(),
            hasVoted = false,
            totalVotes = 12,
            results = null
        )

        val initial = CommunitySurveyUiState(
            isConfigured = true,
            surveys = listOf(survey)
        )
        assertNotNull(initial.homeBannerSurvey)
        assertEquals(1, initial.activeUnansweredSurveys.size)

        val afterAutoDismiss = initial.copy(
            sessionDismissedBannerIds = setOf(survey.id)
        )
        assertNull("Auto-dismiss de sessão deve ocultar o pop-up flutuante", afterAutoDismiss.homeBannerSurvey)
        assertEquals(
            "Pesquisa deve continuar disponível em Perfil → Pesquisas da Comunidade",
            1,
            afterAutoDismiss.activeUnansweredSurveys.size
        )
        assertTrue(DEFAULT_SURVEY_POPUP_AUTO_DISMISS_MS in 6_000L..8_000L)
    }

    @Test
    fun refinedOnboardingSplashAndTourContracts_arePreservedInSources() {
        val overlaySrc = mainSourceFile("java/br/ufop/campus/ui/profile/StudentOnboardingOverlay.kt").readText(Charsets.UTF_8)
        assertFalse("Badge INDEPENDENTE deve ser removida do cabeçalho", overlaySrc.contains("\"INDEPENDENTE\""))
        assertTrue("Onboarding deve iniciar na etapa WELCOME", overlaySrc.contains("OnboardingStep.WELCOME"))

        val step1Src = mainSourceFile("java/br/ufop/campus/ui/profile/StudentOnboardingSteps.kt").readText(Charsets.UTF_8)
        assertFalse("Botão 'Pular foto' deve ser removido", step1Src.contains("Pular foto"))
        assertFalse("Card de backup criptografado não deve permanecer na Etapa 1", step1Src.contains("Restaurar backup criptografado"))
        assertTrue("Seletor de campus deve usar DropdownMenu", step1Src.contains("DropdownMenu("))

        val welcomeSrc = mainSourceFile("java/br/ufop/campus/ui/profile/StudentOnboardingWelcomeStep.kt").readText(Charsets.UTF_8)
        assertTrue(welcomeSrc.contains("Fazer cadastro"))
        assertTrue(welcomeSrc.contains("Importar um backup"))
        assertTrue(welcomeSrc.contains("CampusArchBackdrop"))
        assertTrue(welcomeSrc.contains("CampusBrandMedallion"))

        val tourSrc = mainSourceFile("java/br/ufop/campus/ui/navigation/GuidedTourOverlay.kt").readText(Charsets.UTF_8)
        assertFalse("Tour guiado enxuto não deve exibir pílula 'Etapa X de Y'", tourSrc.contains("Etapa \${safeStepIndex + 1} de"))
        assertTrue("Tour guiado enxuto deve exibir contador simples 'X/4'", tourSrc.contains("\${stepIdx + 1}/\$totalSteps"))
        assertTrue("Tour guiado deve preservar botão Pular e Próximo", tourSrc.contains("\"Pular\"") && tourSrc.contains("\"Próximo\""))

        val lockSrc = mainSourceFile("java/br/ufop/campus/ui/security/AppLockOverlay.kt").readText(Charsets.UTF_8)
        assertTrue("Bloqueio do App deve usar medalhão oficial real", lockSrc.contains("CampusBrandMedallion"))
        assertTrue("Bloqueio do App deve usar arcos sutis", lockSrc.contains("CampusArchBackdrop"))
        assertTrue("Bloqueio do App deve suportar teclado PIN e teclado completo", lockSrc.contains("Digite seu PIN") && lockSrc.contains("Usar teclado completo"))

        val lightColors = mainSourceFile("res/values/colors.xml").readText(Charsets.UTF_8)
        val darkColors = mainSourceFile("res/values-night/colors.xml").readText(Charsets.UTF_8)
        assertTrue(lightColors.contains("#F8F4F5"))
        assertTrue(darkColors.contains("#151112"))

        val navSrc = mainSourceFile("java/br/ufop/campus/ui/navigation/CampusNavigation.kt").readText(Charsets.UTF_8)
        assertTrue(
            "Fim do tour deve voltar para a aba Hoje",
            navSrc.contains("onFinishGuidedTour") && navSrc.contains("selectedTab = CampusTab.TODAY")
        )
    }
}
