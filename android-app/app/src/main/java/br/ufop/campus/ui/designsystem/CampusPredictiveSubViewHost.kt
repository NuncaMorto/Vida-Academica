package br.ufop.campus.ui.designsystem

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
 * Calcula a duração (ms) da animação de conclusão (*settle*) ao confirmar um gesto preditivo,
 * proporcional à distância restante até a saída completa, mantendo o encerramento contínuo.
 */
internal fun computePredictiveBackSettleDurationMs(releaseProgress: Float): Int {
    val remaining = (1f - releaseProgress.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    return (110 + (remaining * 90f).roundToInt()).coerceIn(110, 200)
}

/**
 * Container compartilhado em duas camadas estáveis para sub-telas hierárquicas (`Curso` e `Perfil`):
 * - Mantém `AnimatedContent` sempre montado na camada superior (sem remontagem/perda de scroll ao
 *   iniciar ou cancelar o gesto).
 * - No Android 14+ (gesto preditivo de voltar): exibe o nível pai por baixo enquanto a sub-tela
 *   ativa acompanha o `progress` (`0f..1f`) do dedo via `graphicsLayer`, animando suavemente o
 *   *settle* ao confirmar (evitando corte seco) e o retorno elástico ao cancelar (`CancellationException`).
 * - No Android 8–13 (API 26–33) ou clique no botão voltar do cabeçalho: executa transição
 *   hierárquica suave (`CampusMotion.hierarchicalSubViewTransform`).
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
    val animScope = rememberCoroutineScope()

    val gestureProgress = remember { Animatable(0f) }
    val commitSettleProgress = remember { Animatable(0f) }
    var isGestureOverlayActive by remember { mutableStateOf(false) }
    var previewParentState by remember { mutableStateOf<T?>(null) }
    var cancelSettleJob by remember { mutableStateOf<Job?>(null) }
    var skipNextPopTransition by remember { mutableStateOf(false) }

    SideEffect {
        if (skipNextPopTransition) {
            skipNextPopTransition = false
        }
    }

    PredictiveBackHandler(enabled = backEnabled) { progressFlow ->
        cancelSettleJob?.cancel()
        cancelSettleJob = null

        var maxObservedProgress = 0f
        val snapshotParent = parentState
        try {
            gestureProgress.snapTo(0f)
            commitSettleProgress.snapTo(0f)
            if (!reduceMotion && snapshotParent != null) {
                previewParentState = snapshotParent
            }
            progressFlow.collect { backEvent: BackEventCompat ->
                val p = backEvent.progress.coerceIn(0f, 1f)
                if (p > maxObservedProgress) {
                    maxObservedProgress = p
                }
                if (!reduceMotion && snapshotParent != null && p > 0.001f) {
                    isGestureOverlayActive = true
                    gestureProgress.snapTo(p)
                }
            }

            val usedInteractivePreview =
                !reduceMotion && snapshotParent != null && isGestureOverlayActive && maxObservedProgress > 0.02f
            if (usedInteractivePreview) {
                val settleMs = computePredictiveBackSettleDurationMs(gestureProgress.value)
                commitSettleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = settleMs, easing = CampusMotion.DecelerateEasing)
                )
                skipNextPopTransition = true
            }
            isGestureOverlayActive = false
            previewParentState = null
            gestureProgress.snapTo(0f)
            commitSettleProgress.snapTo(0f)
            CampusUiBreadcrumbs.record("predictive_back", "commit")
            currentOnBackCommit()
        } catch (_: CancellationException) {
            CampusUiBreadcrumbs.record("predictive_back", "cancel")
            if (isGestureOverlayActive && !reduceMotion && gestureProgress.value > 0.001f) {
                cancelSettleJob = animScope.launch {
                    try {
                        commitSettleProgress.snapTo(0f)
                        gestureProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = CampusMotion.snappySpring(reduceMotion = false)
                        )
                    } finally {
                        isGestureOverlayActive = false
                        previewParentState = null
                    }
                }
            } else {
                isGestureOverlayActive = false
                previewParentState = null
                animScope.launch {
                    gestureProgress.snapTo(0f)
                    commitSettleProgress.snapTo(0f)
                }
            }
        }
    }

    val activePreviewParent = previewParentState
    val showParentUnderlay = isGestureOverlayActive && !reduceMotion && activePreviewParent != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (showParentUnderlay) {
            val previewParent = requireNotNull(activePreviewParent)
            val parallaxMaxPx = with(density) { 28.dp.toPx() }

            // Camada inferior: preview vivo da tela pai durante gesto e settle
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusProperties { canFocus = false }
                    .clearAndSetSemantics {}
                    .graphicsLayer {
                        val p = gestureProgress.value
                        val c = commitSettleProgress.value
                        val effectiveP = (p + (1f - p) * c).coerceIn(0f, 1f)
                        val s = 0.96f + 0.04f * effectiveP
                        scaleX = s
                        scaleY = s
                        translationX = -dirSign * (1f - effectiveP) * parallaxMaxPx
                    }
            ) {
                content(previewParent)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = gestureProgress.value
                            val c = commitSettleProgress.value
                            val effectiveP = (p + (1f - p) * c).coerceIn(0f, 1f)
                            alpha = 1f - effectiveP
                        }
                        .background(Color.Black.copy(alpha = 0.16f))
                )
            }
        }

        val minChildSlidePx = with(density) { 52.dp.toPx() }

        // Camada superior estável: nunca é desmontada ao iniciar/cancelar o gesto preditivo
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (showParentUnderlay) {
                        val p = gestureProgress.value
                        val c = commitSettleProgress.value
                        val dragSlidePx = (size.width * 0.36f + minChildSlidePx) * p
                        val targetExitSlidePx = (size.width * 0.65f).coerceAtLeast(dragSlidePx + minChildSlidePx)
                        val s = (1f - 0.05f * p) * (1f - 0.02f * c)
                        scaleX = s
                        scaleY = s
                        translationX = dirSign * (dragSlidePx + (targetExitSlidePx - dragSlidePx) * c)
                        val dragAlpha = (1f - 0.08f * p).coerceIn(0.86f, 1f)
                        alpha = (dragAlpha * (1f - c)).coerceIn(0f, 1f)
                        shape = RoundedCornerShape((24f * p).dp)
                        clip = p > 0.01f
                        shadowElevation = with(density) { (12f * (1f - c)).dp.toPx() }
                    }
                }
        ) {
            AnimatedContent(
                targetState = currentState,
                transitionSpec = {
                    val targetZ = depthOf(targetState).toFloat()
                    if (reduceMotion || skipNextPopTransition) {
                        ContentTransform(
                            targetContentEnter = EnterTransition.None,
                            initialContentExit = ExitTransition.None,
                            targetContentZIndex = targetZ
                        )
                    } else {
                        val forward = depthOf(targetState) >= depthOf(initialState)
                        CampusMotion.hierarchicalSubViewTransform(
                            reduceMotion = false,
                            forward = forward,
                            targetZIndex = targetZ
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
