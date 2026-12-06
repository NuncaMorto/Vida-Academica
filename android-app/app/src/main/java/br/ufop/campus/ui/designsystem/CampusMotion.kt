package br.ufop.campus.ui.designsystem

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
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
    const val DurationFastMs: Int = 150
    const val DurationStandardMs: Int = 220
    const val DurationEmphasizedMs: Int = 280
    const val DurationCameraMs: Int = 320

    fun <T> fastTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationFastMs, easing = FastOutSlowInEasing)

    fun <T> standardTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationStandardMs, easing = FastOutSlowInEasing)

    fun <T> emphasizedTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationEmphasizedMs, easing = FastOutSlowInEasing)

    fun <T> snappySpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)

    fun <T> pressSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(dampingRatio = 0.75f, stiffness = 600f)

    fun expandFadeEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) {
            EnterTransition.None
        } else {
            expandVertically(tween(DurationStandardMs, easing = FastOutSlowInEasing)) +
                fadeIn(tween(DurationFastMs))
        }

    fun shrinkFadeExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) {
            ExitTransition.None
        } else {
            shrinkVertically(tween(180, easing = FastOutSlowInEasing)) +
                fadeOut(tween(130))
        }

    fun bottomSheetEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) {
            EnterTransition.None
        } else {
            slideInVertically(tween(DurationStandardMs, easing = FastOutSlowInEasing)) { it / 2 } +
                fadeIn(tween(DurationFastMs))
        }

    fun bottomSheetExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) {
            ExitTransition.None
        } else {
            slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it / 2 } +
                fadeOut(tween(130))
        }

    fun crossfadeTransform(reduceMotion: Boolean): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            fadeIn(tween(DurationFastMs)) togetherWith fadeOut(tween(110))
        }

    fun directionalTabTransform(reduceMotion: Boolean, forward: Boolean): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            val dir = if (forward) 1 else -1
            (fadeIn(tween(DurationFastMs)) +
                slideInHorizontally(tween(DurationStandardMs, easing = FastOutSlowInEasing)) { dir * it / 12 }) togetherWith
                (fadeOut(tween(120)) +
                    slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { -dir * it / 16 })
        }

    fun iconPopTransform(reduceMotion: Boolean): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            (fadeIn(tween(160)) + scaleIn(tween(180, easing = FastOutSlowInEasing), initialScale = 0.82f)) togetherWith
                (fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.86f))
        }
}
