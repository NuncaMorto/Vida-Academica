package br.ufop.campus.ui.designsystem

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.map.CampusUiBreadcrumbs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Indica quando o `AnimatedVisibility` de um overlay full-screen concluiu o desmonte após um
 * commit preditivo, liberando o reset de estado visual sem piscar o conteúdo saindo.
 */
internal fun isPredictiveOverlayHandoffReady(
    phase: PredictiveBackPhase,
    visible: Boolean,
    transitionCurrentState: Boolean,
    transitionTargetState: Boolean,
    transitionIsIdle: Boolean
): Boolean {
    if (phase != PredictiveBackPhase.AWAITING_COMMIT_HANDOFF) return false
    return !visible && !transitionCurrentState && !transitionTargetState && transitionIsIdle
}

/**
 * Host para overlays full-screen (`Grade Dinâmica`, `Planejador de Semestre`, `Matriz Curricular`):
 * - Mantém a entrada e saída animadas (`CampusMotion.fullScreenOverlayEnter` / `Exit`) ao abrir ou
 *   fechar pelo botão voltar do cabeçalho ou no Android 8–13.
 * - No Android 14+ (gesto preditivo de voltar): acompanha o arraste contínuo do dedo revelando
 *   progressivamente a tela de fundo já montada (com scrim, elevação e cantos arredondados),
 *   anima o *settle* ao confirmar e mantém o overlay em `alpha = 0f` até o `AnimatedVisibility`
 *   desmontá-lo completamente (handoff atômico sem piscada nem saída dupla).
 */
@Composable
fun CampusPredictiveOverlayHost(
    visible: Boolean,
    reduceMotion: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    backEnabled: Boolean = visible,
    label: String = "CampusPredictiveOverlayHost",
    content: @Composable () -> Unit
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val visibleRef by rememberUpdatedState(visible)
    val reduceMotionRef by rememberUpdatedState(reduceMotion)
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dirSign = if (isRtl) -1f else 1f
    val animScope = rememberCoroutineScope()

    val visibilityState = remember { MutableTransitionState(false) }
    visibilityState.targetState = visible

    val gestureProgress = remember { Animatable(0f) }
    val commitSettleProgress = remember { Animatable(0f) }
    var phase by remember { mutableStateOf(PredictiveBackPhase.IDLE) }
    var suppressExitAnimation by remember { mutableStateOf(false) }
    var cancelSettleJob by remember { mutableStateOf<Job?>(null) }
    var gestureToken by remember { mutableLongStateOf(0L) }

    LaunchedEffect(
        phase,
        visible,
        visibilityState.currentState,
        visibilityState.targetState,
        visibilityState.isIdle
    ) {
        if (isPredictiveOverlayHandoffReady(
                phase = phase,
                visible = visible,
                transitionCurrentState = visibilityState.currentState,
                transitionTargetState = visibilityState.targetState,
                transitionIsIdle = visibilityState.isIdle
            )
        ) {
            phase = PredictiveBackPhase.IDLE
            suppressExitAnimation = false
            gestureProgress.snapTo(0f)
            commitSettleProgress.snapTo(0f)
        }
    }

    LaunchedEffect(visible) {
        if (visible && phase == PredictiveBackPhase.AWAITING_COMMIT_HANDOFF) {
            gestureToken += 1L
            phase = PredictiveBackPhase.IDLE
            suppressExitAnimation = false
            gestureProgress.snapTo(0f)
            commitSettleProgress.snapTo(0f)
        } else if (shouldResetPredictiveOverlayOnExternalHide(visible = visible, phase = phase)) {
            gestureToken += 1L
            cancelSettleJob?.cancel()
            cancelSettleJob = null
            phase = PredictiveBackPhase.IDLE
            suppressExitAnimation = false
            gestureProgress.snapTo(0f)
            commitSettleProgress.snapTo(0f)
        }
    }

    LaunchedEffect(phase) {
        if (phase == PredictiveBackPhase.AWAITING_COMMIT_HANDOFF) {
            delay(PREDICTIVE_HANDOFF_SAFETY_TIMEOUT_MS)
            if (phase == PredictiveBackPhase.AWAITING_COMMIT_HANDOFF) {
                phase = PredictiveBackPhase.IDLE
                suppressExitAnimation = false
                gestureProgress.snapTo(0f)
                commitSettleProgress.snapTo(0f)
            }
        }
    }

    PredictiveBackHandler(enabled = visible && backEnabled) { progressFlow ->
        val myToken = gestureToken + 1L
        gestureToken = myToken
        cancelSettleJob?.cancel()
        cancelSettleJob = null

        val isReduceMotion = reduceMotionRef
        var activatedPreview = false
        try {
            gestureProgress.snapTo(0f)
            commitSettleProgress.snapTo(0f)
            progressFlow.collect { backEvent: BackEventCompat ->
                val p = backEvent.progress.coerceIn(0f, 1f)
                if (shouldActivatePredictivePreview(p, isReduceMotion, hasParentState = true)) {
                    activatedPreview = true
                    phase = PredictiveBackPhase.DRAGGING
                    gestureProgress.snapTo(p)
                } else if (activatedPreview) {
                    gestureProgress.snapTo(p)
                }
            }

            if (activatedPreview && !isReduceMotion) {
                phase = PredictiveBackPhase.SETTLING_COMMIT
                val settleMs = computePredictiveBackSettleDurationMs(gestureProgress.value)
                commitSettleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = settleMs, easing = CampusMotion.DecelerateEasing)
                )
                suppressExitAnimation = true
                phase = PredictiveBackPhase.AWAITING_COMMIT_HANDOFF
                CampusUiBreadcrumbs.record("predictive_back_overlay", "commit")
                currentOnDismiss()
            } else {
                phase = PredictiveBackPhase.IDLE
                suppressExitAnimation = false
                gestureProgress.snapTo(0f)
                commitSettleProgress.snapTo(0f)
                CampusUiBreadcrumbs.record("predictive_back_overlay", "commit")
                currentOnDismiss()
            }
        } catch (_: CancellationException) {
            CampusUiBreadcrumbs.record("predictive_back_overlay", "cancel")
            if (shouldAnimatePredictiveCancelSettle(
                    activatedPreview = activatedPreview,
                    reduceMotion = isReduceMotion,
                    gestureProgress = gestureProgress.value,
                    stillOnSource = visibleRef,
                    isCurrentGestureToken = shouldFinalizePredictiveCancelSettle(gestureToken, myToken)
                )
            ) {
                phase = PredictiveBackPhase.SETTLING_CANCEL
                cancelSettleJob = animScope.launch {
                    try {
                        commitSettleProgress.snapTo(0f)
                        gestureProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = CampusMotion.snappySpring(reduceMotion = false)
                        )
                    } finally {
                        if (shouldFinalizePredictiveCancelSettle(gestureToken, myToken)) {
                            phase = PredictiveBackPhase.IDLE
                            cancelSettleJob = null
                        }
                    }
                }
            } else if (shouldFinalizePredictiveCancelSettle(gestureToken, myToken)) {
                phase = PredictiveBackPhase.IDLE
                suppressExitAnimation = false
                animScope.launch {
                    if (shouldFinalizePredictiveCancelSettle(gestureToken, myToken)) {
                        gestureProgress.snapTo(0f)
                        commitSettleProgress.snapTo(0f)
                    }
                }
            }
        }
    }

    val isGestureVisualActive = phase != PredictiveBackPhase.IDLE && !reduceMotion
    val blockInteraction =
        phase == PredictiveBackPhase.SETTLING_COMMIT || phase == PredictiveBackPhase.AWAITING_COMMIT_HANDOFF
    val minSlidePx = with(density) { 52.dp.toPx() }

    AnimatedVisibility(
        visibleState = visibilityState,
        enter = CampusMotion.fullScreenOverlayEnter(reduceMotion),
        exit = if (suppressExitAnimation) ExitTransition.None else CampusMotion.fullScreenOverlayExit(reduceMotion),
        modifier = modifier.fillMaxSize(),
        label = label
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (isGestureVisualActive) {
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

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusProperties { canFocus = !blockInteraction }
                    .graphicsLayer {
                        if (isGestureVisualActive) {
                            val p = gestureProgress.value
                            val c = commitSettleProgress.value
                            val dragSlidePx = (size.width * 0.36f + minSlidePx) * p
                            val targetExitSlidePx = (size.width * 0.65f).coerceAtLeast(dragSlidePx + minSlidePx)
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
                    .background(MaterialTheme.colorScheme.background)
                    .pointerInput(blockInteraction) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(
                                    if (blockInteraction) PointerEventPass.Initial else PointerEventPass.Main
                                )
                                if (blockInteraction) {
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
            ) {
                content()
            }
        }
    }
}
