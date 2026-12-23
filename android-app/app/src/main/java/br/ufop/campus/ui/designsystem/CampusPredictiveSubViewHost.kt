package br.ufop.campus.ui.designsystem

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.map.CampusUiBreadcrumbs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal const val PREDICTIVE_GESTURE_ACTIVATION_THRESHOLD: Float = 0.01f
internal const val PREDICTIVE_HANDOFF_SAFETY_TIMEOUT_MS: Long = 180L

internal enum class PredictiveBackPhase {
    IDLE,
    DRAGGING,
    SETTLING_CANCEL,
    SETTLING_COMMIT,
    AWAITING_COMMIT_HANDOFF
}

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
 * Limiar único para ativação do preview interativo e do *settle* contínuo, evitando zona morta
 * onde a camada inferior monta mas não anima a saída.
 */
internal fun shouldActivatePredictivePreview(
    progress: Float,
    reduceMotion: Boolean,
    hasParentState: Boolean
): Boolean = !reduceMotion && hasParentState && progress >= PREDICTIVE_GESTURE_ACTIVATION_THRESHOLD

/**
 * Determina se o `AnimatedContent` deve suprimir a transição animada porque o gesto preditivo
 * já concluiu visualmente a transição entre [initialState] e [targetState] (ou `reduceMotion`).
 */
internal fun <T> shouldSuppressSubViewTransition(
    reduceMotion: Boolean,
    suppressedFrom: T?,
    suppressedTo: T?,
    initialState: T,
    targetState: T
): Boolean {
    if (reduceMotion) return true
    return suppressedFrom != null &&
        suppressedTo != null &&
        initialState == suppressedFrom &&
        targetState == suppressedTo
}

/**
 * Garante que, em uma troca instantânea (gesto preditivo concluído ou `reduceMotion`), o conteúdo
 * de destino fique sempre acima do conteúdo saindo no primeiro frame da composição.
 */
internal fun resolveInstantTransitionTargetZIndex(
    initialDepth: Int,
    targetDepth: Int
): Float = maxOf(initialDepth, targetDepth).toFloat() + 1f

/**
 * Indica quando o `AnimatedContent` concluiu 100% a troca para o novo estado após um commit
 * preditivo, permitindo remover o underlay da tela pai sem qualquer piscada.
 */
internal fun <T> isPredictiveBackHandoffReady(
    phase: PredictiveBackPhase,
    awaitingFromState: T?,
    currentState: T,
    transitionCurrentState: T,
    transitionTargetState: T,
    transitionIsRunning: Boolean
): Boolean {
    if (phase != PredictiveBackPhase.AWAITING_COMMIT_HANDOFF) return false
    if (awaitingFromState != null && currentState == awaitingFromState) return false
    return transitionCurrentState == currentState &&
        transitionTargetState == currentState &&
        !transitionIsRunning
}

/**
 * Indica se o fechamento externo de um overlay (`visible == false`) deve abortar e limpar
 * qualquer gesto preditivo em andamento, incluindo `SETTLING_COMMIT`.
 */
internal fun shouldResetPredictiveOverlayOnExternalHide(
    visible: Boolean,
    phase: PredictiveBackPhase
): Boolean = !visible && (
    phase == PredictiveBackPhase.DRAGGING ||
        phase == PredictiveBackPhase.SETTLING_CANCEL ||
        phase == PredictiveBackPhase.SETTLING_COMMIT
)

/**
 * Indica se uma troca externa de `currentState` deve abortar e limpar um gesto preditivo
 * ativo em sub-tela, incluindo `SETTLING_COMMIT`.
 */
internal fun shouldResetPredictiveSubViewOnExternalChange(
    phase: PredictiveBackPhase,
    gestureSourceState: Any?,
    currentState: Any?
): Boolean = (
    phase == PredictiveBackPhase.DRAGGING ||
        phase == PredictiveBackPhase.SETTLING_CANCEL ||
        phase == PredictiveBackPhase.SETTLING_COMMIT
) && gestureSourceState != null && currentState != gestureSourceState

/**
 * Decide se o `catch (CancellationException)` deve animar a mola de retorno para `0f`.
 * Bloqueia a animação quando o overlay/sub-tela já mudou externamente ou um novo gesto assumiu.
 */
internal fun shouldAnimatePredictiveCancelSettle(
    activatedPreview: Boolean,
    reduceMotion: Boolean,
    gestureProgress: Float,
    stillOnSource: Boolean,
    isCurrentGestureToken: Boolean
): Boolean = activatedPreview &&
    !reduceMotion &&
    gestureProgress > 0.001f &&
    stillOnSource &&
    isCurrentGestureToken

/**
 * Protege o bloco `finally` de `cancelSettleJob` contra sobrescrever um novo gesto `DRAGGING`
 * iniciado antes do término da mola do gesto anterior.
 */
internal fun shouldFinalizePredictiveCancelSettle(
    currentGestureToken: Long,
    settleGestureToken: Long
): Boolean = currentGestureToken == settleGestureToken

/**
 * Container compartilhado em duas camadas estáveis para sub-telas hierárquicas (`Curso` e `Perfil`):
 * - Mantém `AnimatedContent` sempre montado na camada superior (sem remontagem/perda de scroll ao
 *   iniciar ou cancelar o gesto).
 * - No Android 14+ (gesto preditivo de voltar): exibe o nível pai por baixo enquanto a sub-tela
 *   ativa acompanha o `progress` (`0f..1f`) do dedo via `graphicsLayer`, animando suavemente o
 *   *settle* ao confirmar e mantendo o underlay até o `Transition` do `AnimatedContent` assentar
 *   no estado pai (handoff atômico sem piscada da tela anterior).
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

    val currentStateRef by rememberUpdatedState(currentState)
    val parentStateRef by rememberUpdatedState(parentState)
    val reduceMotionRef by rememberUpdatedState(reduceMotion)
    val currentOnBackCommit by rememberUpdatedState(onBackCommit)
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dirSign = if (isRtl) -1f else 1f
    val animScope = rememberCoroutineScope()

    val gestureProgress = remember { Animatable(0f) }
    val commitSettleProgress = remember { Animatable(0f) }
    var phase by remember { mutableStateOf(PredictiveBackPhase.IDLE) }
    var previewParentState by remember { mutableStateOf<T?>(null) }
    var gestureSourceState by remember { mutableStateOf<T?>(null) }
    var awaitingCommitFromState by remember { mutableStateOf<T?>(null) }
    var suppressedTransitionFrom by remember { mutableStateOf<T?>(null) }
    var suppressedTransitionTo by remember { mutableStateOf<T?>(null) }
    var cancelSettleJob by remember { mutableStateOf<Job?>(null) }
    var gestureToken by remember { mutableLongStateOf(0L) }

    val contentTransition = updateTransition(targetState = currentState, label = label)

    // Handoff atômico: só remove o underlay da tela pai quando o AnimatedContent já está assentado no pai.
    LaunchedEffect(
        phase,
        currentState,
        contentTransition.currentState,
        contentTransition.targetState,
        contentTransition.isRunning
    ) {
        if (isPredictiveBackHandoffReady(
                phase = phase,
                awaitingFromState = awaitingCommitFromState,
                currentState = currentState,
                transitionCurrentState = contentTransition.currentState,
                transitionTargetState = contentTransition.targetState,
                transitionIsRunning = contentTransition.isRunning
            )
        ) {
            phase = PredictiveBackPhase.IDLE
            previewParentState = null
            gestureSourceState = null
            awaitingCommitFromState = null
            suppressedTransitionFrom = null
            suppressedTransitionTo = null
            gestureProgress.snapTo(0f)
            commitSettleProgress.snapTo(0f)
        }
    }

    // Timeout de segurança caso onBackCommit não altere currentState (evita ficar preso em handoff).
    LaunchedEffect(phase) {
        if (phase == PredictiveBackPhase.AWAITING_COMMIT_HANDOFF) {
            delay(PREDICTIVE_HANDOFF_SAFETY_TIMEOUT_MS)
            if (phase == PredictiveBackPhase.AWAITING_COMMIT_HANDOFF) {
                phase = PredictiveBackPhase.IDLE
                previewParentState = null
                gestureSourceState = null
                awaitingCommitFromState = null
                suppressedTransitionFrom = null
                suppressedTransitionTo = null
                gestureProgress.snapTo(0f)
                commitSettleProgress.snapTo(0f)
            }
        }
    }

    // Se a rota mudar externamente durante arraste/cancelamento/commit (ex.: deep link ou troca externa), limpa o gesto.
    LaunchedEffect(currentState) {
        if (shouldResetPredictiveSubViewOnExternalChange(
                phase = phase,
                gestureSourceState = gestureSourceState,
                currentState = currentState
            )
        ) {
            gestureToken += 1L
            cancelSettleJob?.cancel()
            cancelSettleJob = null
            phase = PredictiveBackPhase.IDLE
            previewParentState = null
            gestureSourceState = null
            awaitingCommitFromState = null
            suppressedTransitionFrom = null
            suppressedTransitionTo = null
            gestureProgress.snapTo(0f)
            commitSettleProgress.snapTo(0f)
        }
    }

    PredictiveBackHandler(enabled = backEnabled) { progressFlow ->
        val myToken = gestureToken + 1L
        gestureToken = myToken
        cancelSettleJob?.cancel()
        cancelSettleJob = null

        val sourceState = currentStateRef
        val snapshotParent = parentStateRef
        val isReduceMotion = reduceMotionRef

        if (phase == PredictiveBackPhase.AWAITING_COMMIT_HANDOFF) {
            phase = PredictiveBackPhase.IDLE
            previewParentState = null
            awaitingCommitFromState = null
            suppressedTransitionFrom = null
            suppressedTransitionTo = null
        }

        var activatedPreview = false
        try {
            gestureProgress.snapTo(0f)
            commitSettleProgress.snapTo(0f)
            if (!isReduceMotion && snapshotParent != null) {
                previewParentState = snapshotParent
                gestureSourceState = sourceState
            }
            progressFlow.collect { backEvent: BackEventCompat ->
                val p = backEvent.progress.coerceIn(0f, 1f)
                if (shouldActivatePredictivePreview(p, isReduceMotion, snapshotParent != null)) {
                    activatedPreview = true
                    phase = PredictiveBackPhase.DRAGGING
                    gestureProgress.snapTo(p)
                } else if (activatedPreview) {
                    gestureProgress.snapTo(p)
                }
            }

            if (activatedPreview && !isReduceMotion && snapshotParent != null) {
                phase = PredictiveBackPhase.SETTLING_COMMIT
                val settleMs = computePredictiveBackSettleDurationMs(gestureProgress.value)
                commitSettleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = settleMs, easing = CampusMotion.DecelerateEasing)
                )
                awaitingCommitFromState = sourceState
                suppressedTransitionFrom = sourceState
                suppressedTransitionTo = snapshotParent
                phase = PredictiveBackPhase.AWAITING_COMMIT_HANDOFF
                CampusUiBreadcrumbs.record("predictive_back", "commit")
                currentOnBackCommit()
            } else {
                phase = PredictiveBackPhase.IDLE
                previewParentState = null
                gestureSourceState = null
                gestureProgress.snapTo(0f)
                commitSettleProgress.snapTo(0f)
                CampusUiBreadcrumbs.record("predictive_back", "commit")
                currentOnBackCommit()
            }
        } catch (_: CancellationException) {
            CampusUiBreadcrumbs.record("predictive_back", "cancel")
            if (shouldAnimatePredictiveCancelSettle(
                    activatedPreview = activatedPreview,
                    reduceMotion = isReduceMotion,
                    gestureProgress = gestureProgress.value,
                    stillOnSource = currentStateRef == sourceState,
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
                            previewParentState = null
                            gestureSourceState = null
                            cancelSettleJob = null
                        }
                    }
                }
            } else if (shouldFinalizePredictiveCancelSettle(gestureToken, myToken)) {
                phase = PredictiveBackPhase.IDLE
                previewParentState = null
                gestureSourceState = null
                animScope.launch {
                    if (shouldFinalizePredictiveCancelSettle(gestureToken, myToken)) {
                        gestureProgress.snapTo(0f)
                        commitSettleProgress.snapTo(0f)
                    }
                }
            }
        }
    }

    val activePreviewParent = previewParentState
    val showParentUnderlay = phase != PredictiveBackPhase.IDLE && !reduceMotion && activePreviewParent != null
    val blockTopLayerInteraction =
        phase == PredictiveBackPhase.SETTLING_COMMIT || phase == PredictiveBackPhase.AWAITING_COMMIT_HANDOFF

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (showParentUnderlay) {
            val previewParent = requireNotNull(activePreviewParent)
            val parallaxMaxPx = with(density) { 28.dp.toPx() }

            // Camada inferior: preview vivo da tela pai durante gesto, settle e handoff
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
                .focusProperties { canFocus = !blockTopLayerInteraction }
                .then(
                    if (blockTopLayerInteraction) {
                        Modifier.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                )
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
            contentTransition.AnimatedContent(
                transitionSpec = {
                    val initialDepth = depthOf(initialState)
                    val targetDepth = depthOf(targetState)
                    if (shouldSuppressSubViewTransition(
                            reduceMotion = reduceMotion,
                            suppressedFrom = suppressedTransitionFrom,
                            suppressedTo = suppressedTransitionTo,
                            initialState = initialState,
                            targetState = targetState
                        )
                    ) {
                        ContentTransform(
                            targetContentEnter = EnterTransition.None,
                            initialContentExit = fadeOut(animationSpec = snap()),
                            targetContentZIndex = resolveInstantTransitionTargetZIndex(
                                initialDepth = initialDepth,
                                targetDepth = targetDepth
                            )
                        )
                    } else {
                        val forward = targetDepth >= initialDepth
                        CampusMotion.hierarchicalSubViewTransform(
                            reduceMotion = false,
                            forward = forward,
                            targetZIndex = targetDepth.toFloat()
                        )
                    }
                },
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
