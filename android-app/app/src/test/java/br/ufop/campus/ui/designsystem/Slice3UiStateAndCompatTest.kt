package br.ufop.campus.ui.designsystem

import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.timetable.resolveAvatarBadgeSize
import br.ufop.campus.ui.timetable.resolveTimetableSemesterAfterProfileUpdate
import br.ufop.campus.ui.timetable.scaledTimetableMetric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Slice3UiStateAndCompatTest {

    @Test
    fun systemBarAppearanceEnforcesLightIconsOnDarkThemeAcrossAllApis() {
        for (sdk in listOf(Build.VERSION_CODES.O, Build.VERSION_CODES.O_MR1, Build.VERSION_CODES.Q, Build.VERSION_CODES.UPSIDE_DOWN_CAKE)) {
            val darkSpec = resolveSystemBarAppearanceSpec(isDark = true, sdkInt = sdk)
            assertFalse("API $sdk dark status bar must use light icons", darkSpec.lightStatusBars)
            assertFalse("API $sdk dark nav bar must use light icons", darkSpec.lightNavigationBars)
            assertEquals(AndroidColor.TRANSPARENT, darkSpec.statusBarColorArgb)
            assertEquals(AndroidColor.TRANSPARENT, darkSpec.navigationBarColorArgb)
            assertEquals(sdk >= Build.VERSION_CODES.Q, darkSpec.disableContrastEnforcement)
        }
    }

    @Test
    fun systemBarAppearanceHandlesApi26LightNavigationScrimAndApi27PlusLightNavIcons() {
        val api26Light = resolveSystemBarAppearanceSpec(isDark = false, sdkInt = Build.VERSION_CODES.O)
        assertTrue(api26Light.lightStatusBars)
        assertFalse(api26Light.lightNavigationBars)
        assertTrue(api26Light.navigationBarColorArgb != AndroidColor.TRANSPARENT)
        assertFalse(api26Light.disableContrastEnforcement)

        val api29Light = resolveSystemBarAppearanceSpec(isDark = false, sdkInt = Build.VERSION_CODES.Q)
        assertTrue(api29Light.lightStatusBars)
        assertTrue(api29Light.lightNavigationBars)
        assertEquals(AndroidColor.TRANSPARENT, api29Light.navigationBarColorArgb)
        assertTrue(api29Light.disableContrastEnforcement)
    }

    @Test
    fun timetableSemesterPreservesManualSelectionAcrossResumeAndUpdatesOnlyOnProfileChange() {
        val semesters = listOf("2026.2", "2026.1", "2025.2")

        // Retorno de bloqueio / mudança de tema ou fontScale (semestre do perfil não mudou): mantém escolha manual
        assertEquals(
            "2026.1",
            resolveTimetableSemesterAfterProfileUpdate(
                currentSelectedSemester = "2026.1",
                previousProfileSemester = "2026.2",
                newProfileSemester = "2026.2",
                availableSemesters = semesters
            )
        )

        // Usuário trocou semestre ativo no perfil: sincroniza para o novo semestre do perfil
        assertEquals(
            "2025.2",
            resolveTimetableSemesterAfterProfileUpdate(
                currentSelectedSemester = "2026.1",
                previousProfileSemester = "2026.2",
                newProfileSemester = "2025.2",
                availableSemesters = semesters
            )
        )

        // Semestre salvo não existe mais na lista disponível: faz fallback seguro para o semestre ativo do perfil
        assertEquals(
            "2026.2",
            resolveTimetableSemesterAfterProfileUpdate(
                currentSelectedSemester = "2024.1",
                previousProfileSemester = "2026.2",
                newProfileSemester = "2026.2",
                availableSemesters = semesters
            )
        )
    }

    @Test
    fun timetableAndAvatarFontScalingMetricsGrowSmoothlyWithoutShrinkingBelowBase() {
        val baseCell = 48.dp
        assertEquals(baseCell, scaledTimetableMetric(baseCell, fontScale = 0.85f))
        assertEquals(baseCell, scaledTimetableMetric(baseCell, fontScale = 1.0f))

        val scaled13 = scaledTimetableMetric(baseCell, fontScale = 1.3f)
        val scaled195 = scaledTimetableMetric(baseCell, fontScale = 1.95f)
        assertTrue(scaled13 > baseCell)
        assertTrue(scaled195 >= scaled13)
        assertEquals(48f * 1.55f, scaled195.value, 0.01f)

        val baseAvatar = 24.dp
        assertEquals(baseAvatar, resolveAvatarBadgeSize(baseAvatar, fontScale = 1.0f))
        assertTrue(resolveAvatarBadgeSize(baseAvatar, fontScale = 1.3f) > baseAvatar)
        assertEquals(24f * 1.35f, resolveAvatarBadgeSize(baseAvatar, fontScale = 1.95f).value, 0.01f)
    }
}
