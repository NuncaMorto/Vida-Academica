package br.ufop.campus.ui.designsystem

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith

/**
 * Tokens centralizados de movimento do Vida Acadêmica.
 *
 * Todas as especificações respeitam automaticamente `reduceMotion`, retornando transições
 * instantâneas (`snap()` / `EnterTransition.None` / `ExitTransition.None`) quando o usuário
 * ativa "Reduzir movimento".
 */
object CampusMotion {
    const val DurationFastMs: Int = 130
    const val DurationStandardMs: Int = 190
    const val DurationEmphasizedMs: Int = 240
    const val DurationCameraMs: Int = 260

    /** Curva Emphasized Decelerate (M3): arranca imediatamente no 1º frame e desacelera suave. */
    val DecelerateEasing: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    /** Curva Emphasized Accelerate (M3): saída ágil sem sensação de arrasto. */
    val AccelerateEasing: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    fun <T> fastTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationFastMs, easing = DecelerateEasing)

    fun <T> standardTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationStandardMs, easing = DecelerateEasing)

    fun <T> emphasizedTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationEmphasizedMs, easing = DecelerateEasing)

    fun <T> cameraTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationCameraMs, easing = DecelerateEasing)

    fun <T> snappySpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)

    fun <T> pressSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(dampingRatio = 0.75f, stiffness = 600f)

    fun expandFadeEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) {
            EnterTransition.None
        } else {
            expandVertically(tween(DurationStandardMs, easing = DecelerateEasing)) +
                fadeIn(tween(DurationFastMs, easing = LinearOutSlowInEasing))
        }

    fun shrinkFadeExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) {
            ExitTransition.None
        } else {
            shrinkVertically(tween(140, easing = AccelerateEasing)) +
                fadeOut(tween(100))
        }

    fun topHudEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) {
            EnterTransition.None
        } else {
            slideInVertically(tween(DurationStandardMs, easing = DecelerateEasing)) { -it / 3 } +
                fadeIn(tween(DurationFastMs, easing = LinearOutSlowInEasing))
        }

    fun topHudExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) {
            ExitTransition.None
        } else {
            slideOutVertically(tween(140, easing = AccelerateEasing)) { -it / 3 } +
                fadeOut(tween(100))
        }

    fun bottomSheetEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) {
            EnterTransition.None
        } else {
            slideInVertically(tween(DurationStandardMs, easing = DecelerateEasing)) { it / 3 } +
                fadeIn(tween(DurationFastMs, easing = LinearOutSlowInEasing))
        }

    fun bottomSheetExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) {
            ExitTransition.None
        } else {
            slideOutVertically(tween(140, easing = AccelerateEasing)) { it / 3 } +
                fadeOut(tween(100))
        }

    fun crossfadeTransform(reduceMotion: Boolean): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            fadeIn(tween(110, easing = LinearOutSlowInEasing)) togetherWith fadeOut(tween(80))
        }

    fun directionalTabTransform(reduceMotion: Boolean, forward: Boolean): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            val dir = if (forward) 1 else -1
            (fadeIn(tween(DurationFastMs, easing = LinearOutSlowInEasing)) +
                slideInHorizontally(tween(DurationStandardMs, easing = DecelerateEasing)) { dir * it / 12 }) togetherWith
                (fadeOut(tween(100)) +
                    slideOutHorizontally(tween(140, easing = FastOutSlowInEasing)) { -dir * it / 16 })
        }

    /**
     * Transição hierárquica pai ↔ filho para sub-telas (`Perfil → Configurações → Seção`, `Curso → Subtela`).
     *
     * Mantém a tela mais profunda acima (`targetZIndex`) tanto na entrada quanto na saída, com
     * desaceleração suave (`DecelerateEasing`) e `fadeOut` estendido no pop para evitar corte brusco.
     */
    fun hierarchicalSubViewTransform(
        reduceMotion: Boolean,
        forward: Boolean,
        targetZIndex: Float = if (forward) 1f else 0f
    ): ContentTransform =
        if (reduceMotion) {
            ContentTransform(
                targetContentEnter = EnterTransition.None,
                initialContentExit = ExitTransition.None,
                targetContentZIndex = targetZIndex
            )
        } else if (forward) {
            ContentTransform(
                targetContentEnter = slideInHorizontally(
                    tween(220, easing = DecelerateEasing)
                ) { it / 5 } + fadeIn(tween(170, easing = LinearOutSlowInEasing)),
                initialContentExit = slideOutHorizontally(
                    tween(220, easing = DecelerateEasing)
                ) { -it / 16 } +
                    scaleOut(tween(220, easing = DecelerateEasing), targetScale = 0.97f) +
                    fadeOut(tween(180, easing = LinearOutSlowInEasing)),
                targetContentZIndex = targetZIndex
            )
        } else {
            ContentTransform(
                targetContentEnter = slideInHorizontally(
                    tween(230, easing = DecelerateEasing)
                ) { -it / 16 } +
                    scaleIn(tween(230, easing = DecelerateEasing), initialScale = 0.97f) +
                    fadeIn(tween(190, easing = LinearOutSlowInEasing)),
                initialContentExit = slideOutHorizontally(
                    tween(230, easing = DecelerateEasing)
                ) { it / 4 } + fadeOut(tween(200, easing = LinearOutSlowInEasing)),
                targetContentZIndex = targetZIndex
            )
        }

    fun iconPopTransform(reduceMotion: Boolean): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            (fadeIn(tween(130, easing = LinearOutSlowInEasing)) + scaleIn(tween(150, easing = DecelerateEasing), initialScale = 0.84f)) togetherWith
                (fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.88f))
        }

    /**
     * Entrada de telas full-screen sobrepostas (Planejador de Semestre, Grade Dinâmica e Matriz Curricular).
     */
    fun fullScreenOverlayEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) {
            EnterTransition.None
        } else {
            slideInHorizontally(tween(DurationEmphasizedMs, easing = DecelerateEasing)) { it / 6 } +
                fadeIn(tween(180, easing = LinearOutSlowInEasing)) +
                scaleIn(tween(DurationEmphasizedMs, easing = DecelerateEasing), initialScale = 0.985f)
        }

    /**
     * Saída de telas full-screen sobrepostas (Planejador de Semestre, Grade Dinâmica e Matriz Curricular).
     */
    fun fullScreenOverlayExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) {
            ExitTransition.None
        } else {
            slideOutHorizontally(tween(200, easing = AccelerateEasing)) { it / 5 } +
                fadeOut(tween(160, easing = LinearOutSlowInEasing)) +
                scaleOut(tween(200, easing = AccelerateEasing), targetScale = 0.985f)
        }
}
