package br.ufop.campus.ui.designsystem

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Tokens centralizados de movimento do Vida Acadêmica.
 *
 * Separação estrita entre **Spatial Springs** (posição, escala, layout — mola orgânica leve) e
 * **Effects Curves** (opacidade, cor, borda — amortecimento crítico sem overshoot).
 *
 * Calibrado para telas 60Hz e 120Hz. Todas as especificações respeitam automaticamente
 * `reduceMotion`, retornando transições instantâneas (`snap()` / `EnterTransition.None` /
 * `ExitTransition.None`) quando o usuário ativa "Reduzir movimento".
 */
object CampusMotion {
    const val DurationFastMs: Int = 160
    const val DurationStandardMs: Int = 240
    const val DurationEmphasizedMs: Int = 320
    const val DurationCameraMs: Int = 300
    const val DurationDataRevealMs: Int = 620

    /** Curva Emphasized Decelerate (M3): arranca imediatamente no 1º frame e desacelera suave. */
    val DecelerateEasing: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    /** Curva Emphasized Accelerate (M3): saída ágil sem sensação de arrasto. */
    val AccelerateEasing: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    /** Curva Emphasized Standard para revelação progressiva de dados (Sparkline, arcos editoriais). */
    val DataRevealEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    fun <T> fastTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationFastMs, easing = DecelerateEasing)

    fun <T> standardTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationStandardMs, easing = DecelerateEasing)

    fun <T> emphasizedTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationEmphasizedMs, easing = DecelerateEasing)

    fun <T> cameraTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationCameraMs, easing = DecelerateEasing)

    fun <T> dataRevealTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DurationDataRevealMs, easing = DataRevealEasing)

    fun <T> snappySpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium)

    /** Spatial spring ágil para seletores, chips, check-in e retorno elástico de swipe. */
    fun <T> spatialSnappy(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(dampingRatio = 0.76f, stiffness = 420f)

    /** Spatial spring suave para onboarding, barras de progresso e revelações em cascata. */
    fun <T> spatialGentle(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(dampingRatio = 0.82f, stiffness = 310f)

    fun <T> pressSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(dampingRatio = 0.62f, stiffness = 480f)

    fun bottomBarEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) {
            EnterTransition.None
        } else {
            slideInVertically(
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 360f)
            ) { it + it / 4 } + fadeIn(tween(220, easing = LinearOutSlowInEasing))
        }

    fun bottomBarExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) {
            ExitTransition.None
        } else {
            slideOutVertically(
                animationSpec = tween(230, easing = AccelerateEasing)
            ) { it + it / 4 } + fadeOut(tween(180))
        }

    fun badgePopEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) {
            EnterTransition.None
        } else {
            scaleIn(
                animationSpec = spring(dampingRatio = 0.64f, stiffness = 460f),
                initialScale = 0.25f
            ) + fadeIn(tween(DurationFastMs, easing = LinearOutSlowInEasing))
        }

    fun badgePopExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) {
            ExitTransition.None
        } else {
            scaleOut(tween(140, easing = AccelerateEasing), targetScale = 0.25f) +
                fadeOut(tween(110))
        }

    /** Transição limpa para alternância de métricas/CRE (ex.: toggle de privacidade). */
    fun numericCrossfadeTransform(reduceMotion: Boolean): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            (fadeIn(tween(220, easing = LinearOutSlowInEasing)) +
                slideInVertically(tween(260, easing = DecelerateEasing)) { it / 3 } +
                scaleIn(tween(260, easing = DecelerateEasing), initialScale = 0.94f)) togetherWith
                (fadeOut(tween(140)) +
                    slideOutVertically(tween(180, easing = AccelerateEasing)) { -it / 3 })
        }

    /** Transição espacial direcional para troca entre abas raiz (Hoje ↔ Estudos ↔ Curso ↔ Perfil). */
    fun mainTabTransform(reduceMotion: Boolean, forward: Boolean): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            val dir = if (forward) 1 else -1
            (fadeIn(tween(240, easing = LinearOutSlowInEasing)) +
                slideInHorizontally(tween(300, easing = DecelerateEasing)) { dir * it / 7 } +
                scaleIn(tween(300, easing = DecelerateEasing), initialScale = 0.965f)) togetherWith
                (fadeOut(tween(170)) +
                    slideOutHorizontally(tween(220, easing = AccelerateEasing)) { -dir * it / 10 } +
                    scaleOut(tween(220, easing = AccelerateEasing), targetScale = 0.98f))
        }

    /** Transição direcional para passos do Onboarding (avançar/voltar). */
    fun onboardingStepTransform(reduceMotion: Boolean, forward: Boolean): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            val dir = if (forward) 1 else -1
            (fadeIn(tween(220, easing = LinearOutSlowInEasing)) +
                slideInHorizontally(tween(300, easing = DecelerateEasing)) { dir * it / 4 }) togetherWith
                (fadeOut(tween(150)) +
                    slideOutHorizontally(tween(220, easing = AccelerateEasing)) { -dir * it / 6 })
        }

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
            (fadeIn(tween(220, easing = LinearOutSlowInEasing)) +
                slideInHorizontally(tween(280, easing = DecelerateEasing)) { dir * it / 5 }) togetherWith
                (fadeOut(tween(150)) +
                    slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -dir * it / 7 })
        }

    /**
     * Transição hierárquica pai ↔ filho para sub-telas (`Perfil → Configurações → Seção`, `Curso → Subtela`).
     *
     * Mantém a tela mais profunda acima (`targetZIndex`) tanto na entrada quanto na saída, com
     * desaceleração suave (`DecelerateEasing`) e parallax perceptível em telas 60Hz e 120Hz.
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
                    tween(320, easing = DecelerateEasing)
                ) { (it * 0.42f).toInt() } + fadeIn(tween(220, easing = LinearOutSlowInEasing)),
                initialContentExit = slideOutHorizontally(
                    tween(320, easing = DecelerateEasing)
                ) { -(it * 0.14f).toInt() } +
                    scaleOut(tween(320, easing = DecelerateEasing), targetScale = 0.945f) +
                    fadeOut(tween(240, easing = LinearOutSlowInEasing)),
                targetContentZIndex = targetZIndex
            )
        } else {
            ContentTransform(
                targetContentEnter = slideInHorizontally(
                    tween(310, easing = DecelerateEasing)
                ) { -(it * 0.14f).toInt() } +
                    scaleIn(tween(310, easing = DecelerateEasing), initialScale = 0.945f) +
                    fadeIn(tween(240, easing = LinearOutSlowInEasing)),
                initialContentExit = slideOutHorizontally(
                    tween(310, easing = DecelerateEasing)
                ) { (it * 0.45f).toInt() } + fadeOut(tween(240, easing = LinearOutSlowInEasing)),
                targetContentZIndex = targetZIndex
            )
        }

    fun iconPopTransform(reduceMotion: Boolean): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            (fadeIn(tween(180, easing = LinearOutSlowInEasing)) +
                scaleIn(spring(dampingRatio = 0.65f, stiffness = 480f), initialScale = 0.65f)) togetherWith
                (fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.72f))
        }

    /**
     * Entrada de telas full-screen sobrepostas (Planejador de Semestre, Grade Dinâmica e Matriz Curricular).
     */
    fun fullScreenOverlayEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) {
            EnterTransition.None
        } else {
            slideInHorizontally(tween(340, easing = DecelerateEasing)) { (it * 0.35f).toInt() } +
                fadeIn(tween(240, easing = LinearOutSlowInEasing)) +
                scaleIn(tween(340, easing = DecelerateEasing), initialScale = 0.96f)
        }

    /**
     * Saída de telas full-screen sobrepostas (Planejador de Semestre, Grade Dinâmica e Matriz Curricular).
     */
    fun fullScreenOverlayExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) {
            ExitTransition.None
        } else {
            slideOutHorizontally(tween(260, easing = AccelerateEasing)) { (it * 0.38f).toInt() } +
                fadeOut(tween(210, easing = LinearOutSlowInEasing)) +
                scaleOut(tween(260, easing = AccelerateEasing), targetScale = 0.96f)
        }
}

/**
 * Entrada escalonada 100% GPU (`graphicsLayer`) para cards e seções de telas principais.
 * Anima `alpha` + `translationY` + `scale` em cascata calma; instantâneo se `reduceMotion = true`.
 */
@Composable
fun CampusStaggeredReveal(
    index: Int,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    key: Any = Unit,
    offsetY: Dp = 20.dp,
    staggerStepMs: Long = 45L,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val shiftPx = with(density) { offsetY.toPx() }
    val progress = remember(key, reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(key, reduceMotion) {
        if (reduceMotion) {
            progress.snapTo(1f)
        } else {
            val clampedIdx = index.coerceIn(0, 6)
            if (clampedIdx > 0) {
                delay(clampedIdx * staggerStepMs)
            }
            progress.animateTo(1f, CampusMotion.spatialGentle(false))
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * shiftPx
            val s = 0.965f + 0.035f * p
            scaleX = s
            scaleY = s
        }
    ) {
        content()
    }
}

/**
 * Anima barras de progresso a partir de `0f → target` na primeira entrada em tela
 * (e acompanha suavemente mudanças subsequentes), respeitando `reduceMotion`.
 */
@Composable
fun rememberFillOnEnterProgress(
    target: Float,
    reduceMotion: Boolean,
    key: Any = Unit
): Float {
    val clamped = target.coerceIn(0f, 1f)
    val anim = remember(key, reduceMotion) { Animatable(if (reduceMotion) clamped else 0f) }
    LaunchedEffect(clamped, reduceMotion) {
        if (reduceMotion) {
            anim.snapTo(clamped)
        } else {
            anim.animateTo(clamped, CampusMotion.dataRevealTween(false))
        }
    }
    return anim.value
}
