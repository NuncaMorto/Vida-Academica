package br.ufop.campus.ui.designsystem

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.map.CampusUiBreadcrumbs
import kotlinx.coroutines.CancellationException

/**
 * Resolve se o `PredictiveBackHandler` de sub-tela hierárquica deve estar ativo.
 *
 * - Nunca intercepta quando há modal/sheet/dialog aberto (`hasModalOverlay == true`).
 * - Em single-pane (`useTwoPaneLayout == false`), intercepta sempre que houver estado pai (`hasParentState`).
 * - Em two-pane (`useTwoPaneLayout == true`), intercepta exclusivamente quando `allowInTwoPane == true`
 *   (ex.: sub-seção de `Configurações` no Perfil), nunca revertendo destinos raiz do painel direito.
 */
internal fun shouldEnablePredictiveSubViewBack(
    hasParentState: Boolean,
    useTwoPaneLayout: Boolean,
    allowInTwoPane: Boolean,
    hasModalOverlay: Boolean
): Boolean {
    if (!hasParentState || hasModalOverlay) return false
    return !useTwoPaneLayout || allowInTwoPane
}

/**
 * Container compartilhado em duas camadas para sub-telas hierárquicas (`Curso` e `Perfil`):
 * - No Android 14+ (gesto preditivo de voltar): renderiza o nível pai por baixo (com leve escala
 *   `0.96f -> 1.0f`, paralaxe e scrim tonal) enquanto a sub-tela ativa acompanha o `progress`
 *   (`0f..1f`) do dedo via `graphicsLayer`, tratando `CancellationException` sem efeitos colaterais.
 * - No Android 8–13 (API 26–33) ou clique no botão voltar do cabeçalho: executa transição
 *   direcional push/pop (`CampusMotion.directionalTabTransform`).
 */
@Composable
fun <T> CampusPredictiveSubViewHost(
    currentState: T,
    parentStateOf: (T) -> T?,
    depthOf: (T) -> Int,
    hasModalOverlay: Boolean,
    reduceMotion: Boolean,
    onBackCommit: () -> Unit,
    modifier: Modifier = Modifier,
    useTwoPaneLayout: Boolean = false,
    allowInTwoPane: Boolean = false,
    label: String = "CampusPredictiveSubViewHost",
    content: @Composable (state: T) -> Unit
) {
    val parentState = parentStateOf(currentState)
    val backEnabled = shouldEnablePredictiveSubViewBack(
        hasParentState = parentState != null,
        useTwoPaneLayout = useTwoPaneLayout,
        allowInTwoPane = allowInTwoPane,
        hasModalOverlay = hasModalOverlay
    )

    val currentOnBackCommit by rememberUpdatedState(onBackCommit)
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dirSign = if (isRtl) -1f else 1f

    var isSwipingBack by remember { mutableStateOf(false) }
    var swipeProgress by remember { mutableFloatStateOf(0f) }
    var skipNextPopTransition by remember { mutableStateOf(false) }

    SideEffect {
        if (skipNextPopTransition) {
            skipNextPopTransition = false
        }
    }

    PredictiveBackHandler(enabled = backEnabled) { progressFlow ->
        var maxObservedProgress = 0f
        try {
            isSwipingBack = true
            swipeProgress = 0f
            progressFlow.collect { backEvent: BackEventCompat ->
                val p = backEvent.progress.coerceIn(0f, 1f)
                if (p > maxObservedProgress) {
                    maxObservedProgress = p
                }
                swipeProgress = p
            }
            val usedInteractivePreview = !reduceMotion && maxObservedProgress > 0.02f
            isSwipingBack = false
            swipeProgress = 0f
            if (usedInteractivePreview) {
                skipNextPopTransition = true
            }
            CampusUiBreadcrumbs.record("predictive_back", "commit")
            currentOnBackCommit()
        } catch (_: CancellationException) {
            isSwipingBack = false
            swipeProgress = 0f
            CampusUiBreadcrumbs.record("predictive_back", "cancel")
        }
    }

    val showDualLayerPreview =
        isSwipingBack && !reduceMotion && parentState != null && swipeProgress > 0.001f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (showDualLayerPreview) {
            val parallaxMaxPx = with(density) { 28.dp.toPx() }
            val minChildSlidePx = with(density) { 56.dp.toPx() }

            // Camada inferior: preview vivo da tela pai
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusProperties { canFocus = false }
                    .clearAndSetSemantics {}
                    .graphicsLayer {
                        val p = swipeProgress
                        val s = 0.96f + 0.04f * p
                        scaleX = s
                        scaleY = s
                        translationX = -dirSign * (1f - p) * parallaxMaxPx
                    }
            ) {
                content(parentState)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.16f * (1f - swipeProgress)))
                )
            }

            // Camada superior: sub-tela ativa acompanhando o gesto
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = swipeProgress
                        val s = 1f - 0.05f * p
                        scaleX = s
                        scaleY = s
                        translationX = dirSign * ((size.width * 0.42f + minChildSlidePx) * p)
                        alpha = (1f - 0.12f * p).coerceIn(0.82f, 1f)
                        shape = RoundedCornerShape((24f * p).dp)
                        clip = p > 0.01f
                        shadowElevation = with(density) { (12f * (1f - 0.3f * p)).dp.toPx() }
                    }
                    .background(MaterialTheme.colorScheme.background)
            ) {
                content(currentState)
            }
        } else {
            AnimatedContent(
                targetState = currentState,
                transitionSpec = {
                    if (reduceMotion || skipNextPopTransition) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val forward = depthOf(targetState) >= depthOf(initialState)
                        CampusMotion.directionalTabTransform(
                            reduceMotion = false,
                            forward = forward
                        )
                    }
                },
                label = label,
                modifier = Modifier.fillMaxSize()
            ) { target ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    content(target)
                }
            }
        }
    }
}
