package br.ufop.campus.ui.designsystem

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.SnapSpec
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusControlRadius
import br.ufop.campus.ui.theme.CampusGroupedRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.CampusSheetRadius
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusDesignSystemTest {

    @Test
    fun spacingRadiusAndLimits_matchSsotTokenContract() {
        assertEquals(4.dp, CampusSpacing.Xs)
        assertEquals(8.dp, CampusSpacing.Sm)
        assertEquals(12.dp, CampusSpacing.Md)
        assertEquals(16.dp, CampusSpacing.Lg)
        assertEquals(20.dp, CampusSpacing.Xl)
        assertEquals(24.dp, CampusSpacing.Xxl)
        assertEquals(28.dp, CampusSpacing.Section)

        assertEquals(999.dp, CampusRadius.Chip)
        assertEquals(12.dp, CampusRadius.IconTile)
        assertEquals(12.dp, CampusRadius.Input)
        assertEquals(12.dp, CampusRadius.Control)
        assertEquals(20.dp, CampusRadius.Card)
        assertEquals(20.dp, CampusRadius.Grouped)
        assertEquals(28.dp, CampusRadius.Sheet)

        assertEquals(CampusPillRadius, CampusRadius.Chip)
        assertEquals(CampusControlRadius, CampusRadius.Control)
        assertEquals(CampusCardRadius, CampusRadius.Card)
        assertEquals(CampusGroupedRadius, CampusRadius.Grouped)
        assertEquals(CampusSheetRadius, CampusRadius.Sheet)

        assertEquals(RoundedCornerShape(999.dp), CampusRadius.ChipShape)
        assertEquals(RoundedCornerShape(12.dp), CampusRadius.IconTileShape)
        assertEquals(RoundedCornerShape(12.dp), CampusRadius.InputShape)
        assertEquals(RoundedCornerShape(12.dp), CampusRadius.ControlShape)
        assertEquals(RoundedCornerShape(20.dp), CampusRadius.CardShape)
        assertEquals(RoundedCornerShape(20.dp), CampusRadius.GroupedShape)
        assertEquals(RoundedCornerShape(28.dp), CampusRadius.SheetShape)
        assertEquals(
            RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            CampusRadius.SheetTopShape
        )

        assertEquals(1, CampusLimits.MaxSimultaneousBanners)
        assertEquals(3, CampusLimits.MaxVisibleToolbarActions)
        assertEquals(3, CampusLimits.MaxPillsPerScreen)
        assertEquals(48.dp, CampusLimits.MinTouchTarget)
        assertEquals(56.dp, CampusLimits.LargeTouchTarget)
        assertEquals(36.dp, CampusLimits.CompactControlHeight)
        assertEquals(1, CampusLimits.MaxPageHeaderTrailingActions)
    }

    @Test
    fun selectActiveCampusBanner_returnsNullWhenEmptyAndSingleItemWhenSingleton() {
        assertNull(selectActiveCampusBanner(emptyList()))

        val info = CampusBannerItem(
            id = "info-1",
            priority = CampusBannerPriority.INFO,
            title = "Calendário atualizado"
        )
        assertEquals(info, selectActiveCampusBanner(listOf(info)))
    }

    @Test
    fun selectActiveCampusBanner_prioritizesErrorOverWarningOverInfoRegardlessOfOrder() {
        assertTrue(CampusBannerPriority.ERROR.rank > CampusBannerPriority.WARNING.rank)
        assertTrue(CampusBannerPriority.WARNING.rank > CampusBannerPriority.INFO.rank)

        val info = CampusBannerItem(
            id = "info",
            priority = CampusBannerPriority.INFO,
            title = "Informação"
        )
        val warning = CampusBannerItem(
            id = "warning",
            priority = CampusBannerPriority.WARNING,
            title = "Aviso"
        )
        val error = CampusBannerItem(
            id = "error",
            priority = CampusBannerPriority.ERROR,
            title = "Erro"
        )

        assertEquals(error, selectActiveCampusBanner(listOf(info, warning, error)))
        assertEquals(error, selectActiveCampusBanner(listOf(warning, error, info)))
        assertEquals(warning, selectActiveCampusBanner(listOf(info, warning)))
    }

    @Test
    fun selectActiveCampusBanner_breaksTiesByFirstSeenAndPromotesNextOnRemoval() {
        val infoFirst = CampusBannerItem(
            id = "info-1",
            priority = CampusBannerPriority.INFO,
            title = "Primeiro aviso informativo"
        )
        val warningFirst = CampusBannerItem(
            id = "warn-1",
            priority = CampusBannerPriority.WARNING,
            title = "Primeiro alerta"
        )
        val warningSecond = CampusBannerItem(
            id = "warn-2",
            priority = CampusBannerPriority.WARNING,
            title = "Segundo alerta"
        )
        val errorFirst = CampusBannerItem(
            id = "err-1",
            priority = CampusBannerPriority.ERROR,
            title = "Erro crítico"
        )

        val queue = mutableListOf(infoFirst, warningFirst, warningSecond, errorFirst)

        // Erro vence primeiro
        val active1 = selectActiveCampusBanner(queue)
        assertEquals("err-1", active1?.id)

        // Ao remover erro, o primeiro WARNING vence o empate
        queue.removeAll { it.id == active1?.id }
        val active2 = selectActiveCampusBanner(queue)
        assertEquals("warn-1", active2?.id)

        // Ao remover o primeiro WARNING, o segundo WARNING assume
        queue.removeAll { it.id == active2?.id }
        val active3 = selectActiveCampusBanner(queue)
        assertEquals("warn-2", active3?.id)

        // Ao remover o segundo WARNING, o INFO restante assume
        queue.removeAll { it.id == active3?.id }
        val active4 = selectActiveCampusBanner(queue)
        assertEquals("info-1", active4?.id)

        // Ao remover o último item, nenhum banner fica ativo
        queue.removeAll { it.id == active4?.id }
        assertNull(selectActiveCampusBanner(queue))
    }

    @Test
    fun partitionToolbarActions_keepsAtMostMaxVisibleAndMovesRemainderToOverflow() {
        val empty = partitionToolbarActions(emptyList<String>())
        assertEquals(emptyList<String>(), empty.first)
        assertEquals(emptyList<String>(), empty.second)

        val two = listOf("Compartilhar", "Exportar")
        val withinLimit = partitionToolbarActions(two)
        assertEquals(listOf("Compartilhar", "Exportar"), withinLimit.first)
        assertEquals(emptyList<String>(), withinLimit.second)

        val three = listOf("Compartilhar", "Exportar", "QR Code")
        val exactLimit = partitionToolbarActions(three)
        assertEquals(listOf("Compartilhar", "Exportar", "QR Code"), exactLimit.first)
        assertEquals(emptyList<String>(), exactLimit.second)

        val five = listOf("Compartilhar", "Exportar", "QR Code", "Densidade", "Orientação")
        val overLimit = partitionToolbarActions(five)
        assertEquals(listOf("Compartilhar", "Exportar", "QR Code"), overLimit.first)
        assertEquals(listOf("Densidade", "Orientação"), overLimit.second)

        val zeroLimit = partitionToolbarActions(five, maxVisible = 0)
        assertEquals(emptyList<String>(), zeroLimit.first)
        assertEquals(five, zeroLimit.second)
    }

    @Test
    fun campusMotion_respectsReduceMotionAcrossAllNewSpatialAndEffectsTokens() {
        assertTrue(CampusMotion.spatialSnappy<Float>(reduceMotion = true) is SnapSpec)
        assertTrue(CampusMotion.spatialGentle<Float>(reduceMotion = true) is SnapSpec)
        assertTrue(CampusMotion.pressSpring<Float>(reduceMotion = true) is SnapSpec)
        assertTrue(CampusMotion.dataRevealTween<Float>(reduceMotion = true) is SnapSpec)

        assertFalse(CampusMotion.spatialSnappy<Float>(reduceMotion = false) is SnapSpec)
        assertFalse(CampusMotion.spatialGentle<Float>(reduceMotion = false) is SnapSpec)
        assertFalse(CampusMotion.dataRevealTween<Float>(reduceMotion = false) is SnapSpec)

        assertEquals(EnterTransition.None, CampusMotion.bottomBarEnter(reduceMotion = true))
        assertEquals(ExitTransition.None, CampusMotion.bottomBarExit(reduceMotion = true))
        assertEquals(EnterTransition.None, CampusMotion.badgePopEnter(reduceMotion = true))
        assertEquals(ExitTransition.None, CampusMotion.badgePopExit(reduceMotion = true))

        val reducedNumeric = CampusMotion.numericCrossfadeTransform(reduceMotion = true)
        assertEquals(EnterTransition.None, reducedNumeric.targetContentEnter)
        assertEquals(ExitTransition.None, reducedNumeric.initialContentExit)

        val reducedOnboarding = CampusMotion.onboardingStepTransform(reduceMotion = true, forward = true)
        assertEquals(EnterTransition.None, reducedOnboarding.targetContentEnter)
        assertEquals(ExitTransition.None, reducedOnboarding.initialContentExit)

        val reducedMainTab = CampusMotion.mainTabTransform(reduceMotion = true, forward = true)
        assertEquals(EnterTransition.None, reducedMainTab.targetContentEnter)
        assertEquals(ExitTransition.None, reducedMainTab.initialContentExit)
    }
}
