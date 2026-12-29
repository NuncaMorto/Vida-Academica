package br.ufop.campus.ui.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusControlRadius
import br.ufop.campus.ui.theme.CampusGroupedRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.CampusSheetRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility

/**
 * Tokens oficiais de espaçamento alinhados a `design-tokens/tokens.json`.
 */
object CampusSpacing {
    val Xs: Dp = 4.dp
    val Sm: Dp = 8.dp
    val Md: Dp = 12.dp
    val Lg: Dp = 16.dp
    val Xl: Dp = 20.dp
    val Xxl: Dp = 24.dp
    val Section: Dp = 28.dp
}

/**
 * Tokens oficiais de raio e formas alinhados a `design-tokens/tokens.json` (Rodada 3 · Opção A).
 * Família concêntrica: `20.dp` cards/listas, `12.dp` controles/inputs/segmentados/botões,
 * `28.dp` sheets, `999.dp` apenas nav flutuante, botão `+` e chips raros.
 */
object CampusRadius {
    val Chip: Dp = CampusPillRadius
    val IconTile: Dp = CampusControlRadius
    val Tile: Dp = CampusControlRadius
    val Input: Dp = CampusControlRadius
    val Control: Dp = CampusControlRadius
    val Card: Dp = CampusCardRadius
    val Grouped: Dp = CampusGroupedRadius
    val Sheet: Dp = CampusSheetRadius

    val ChipShape: RoundedCornerShape = RoundedCornerShape(Chip)
    val IconTileShape: RoundedCornerShape = RoundedCornerShape(IconTile)
    val TileShape: RoundedCornerShape = RoundedCornerShape(Tile)
    val InputShape: RoundedCornerShape = RoundedCornerShape(Input)
    val ControlShape: RoundedCornerShape = RoundedCornerShape(Control)
    val CardShape: RoundedCornerShape = RoundedCornerShape(Card)
    val GroupedShape: RoundedCornerShape = RoundedCornerShape(Grouped)
    val SheetShape: RoundedCornerShape = RoundedCornerShape(Sheet)
    val SheetTopShape: RoundedCornerShape = RoundedCornerShape(topStart = Sheet, topEnd = Sheet)
}

/**
 * Limites estruturais de ergonomia e densidade alinhados a `design-tokens/tokens.json`.
 */
object CampusLimits {
    const val MaxSimultaneousBanners: Int = 1
    const val MaxVisibleToolbarActions: Int = 3
    const val MaxPillsPerScreen: Int = 3
    val MinTouchTarget: Dp = 48.dp
    val LargeTouchTarget: Dp = 56.dp
    val CompactControlHeight: Dp = 36.dp
    const val MaxPageHeaderTrailingActions: Int = 1
}

/**
 * Retorna o alvo tátil mínimo ativo respeitando a preferência de acessibilidade `largeTouchTargets`.
 */
@Composable
fun campusTouchTargetSize(): Dp {
    val largeTouchTargets = LocalCampusAccessibility.current.settings.largeTouchTargets
    return if (largeTouchTargets) CampusLimits.LargeTouchTarget else CampusLimits.MinTouchTarget
}
