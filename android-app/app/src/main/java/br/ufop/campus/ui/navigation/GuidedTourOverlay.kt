package br.ufop.campus.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.WindowInsetsController
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.applyCampusSystemBarAppearance
import br.ufop.campus.ui.studies.StudiesSegment
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums

enum class TourSpotlightMode {
    TAB,
    TOP_BANNER
}

private data class GuidedTourStep(
    val targetTab: CampusTab,
    val targetStudiesSegment: StudiesSegment? = null,
    val title: String,
    val description: String,
    val spotlightMode: TourSpotlightMode = TourSpotlightMode.TAB
)

private val GUIDED_TOUR_STEPS = listOf(
    GuidedTourStep(
        targetTab = CampusTab.TODAY,
        title = "Acompanhe sua rotina",
        description = "Veja suas aulas do dia, registre presença e confira os próximos prazos.",
        spotlightMode = TourSpotlightMode.TAB
    ),
    GuidedTourStep(
        targetTab = CampusTab.STUDIES,
        targetStudiesSegment = StudiesSegment.SUBJECTS,
        title = "Matérias, atividades e grade",
        description = "Organize faltas, notas, entregas e compartilhe sua grade semanal por QR Code.",
        spotlightMode = TourSpotlightMode.TOP_BANNER
    ),
    GuidedTourStep(
        targetTab = CampusTab.CAMPUS,
        title = "Mapa 2D e horários de ônibus",
        description = "Localize prédios, consulte salas livres no campus e confira os ônibus offline.",
        spotlightMode = TourSpotlightMode.TAB
    ),
    GuidedTourStep(
        targetTab = CampusTab.COURSE,
        title = "Seu curso, matriz e ajustes",
        description = "Acompanhe seu CRE, planeje semestres na Grade Dinâmica e personalize o app em Perfil.",
        spotlightMode = TourSpotlightMode.TAB
    )
)

/**
 * Expande simetricamente o retângulo alvo do spotlight com respiro generoso e o limita
 * dentro das margens seguras da tela para nunca cortar títulos ou bordas de botões.
 */
internal fun computePaddedSpotlightRect(
    rawRect: Rect,
    containerSize: IntSize,
    horizontalPadPx: Float,
    verticalPadPx: Float,
    edgeMarginPx: Float,
    minTopPx: Float = edgeMarginPx
): Rect {
    if (rawRect.width <= 1f || rawRect.height <= 1f || containerSize.width <= 0 || containerSize.height <= 0) {
        return Rect.Zero
    }
    val maxWidth = containerSize.width.toFloat()
    val maxHeight = containerSize.height.toFloat()
    val safeMarginX = edgeMarginPx.coerceIn(0f, maxWidth / 4f)
    val safeMarginBottom = edgeMarginPx.coerceIn(0f, maxHeight / 4f)
    val safeMinTop = minTopPx.coerceIn(0f, maxHeight / 2f)

    val left = (rawRect.left - horizontalPadPx).coerceIn(safeMarginX, maxWidth - safeMarginX)
    val top = (rawRect.top - verticalPadPx).coerceIn(safeMinTop, maxHeight - safeMarginBottom)
    val right = (rawRect.right + horizontalPadPx).coerceIn(left, maxWidth - safeMarginX)
    val bottom = (rawRect.bottom + verticalPadPx).coerceIn(top, maxHeight - safeMarginBottom)
    return Rect(left = left, top = top, right = right, bottom = bottom)
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@Composable
fun GuidedTourOverlay(
    tabBounds: Map<CampusTab, Rect>,
    onSelectTabWithSegment: (CampusTab, StudiesSegment?) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    topBannerBounds: Rect? = null
) {
    val a11y = LocalCampusAccessibility.current.settings
    val isDark = LocalCampusThemeController.current.isDark
    val density = LocalDensity.current
    val view = LocalView.current
    val context = LocalContext.current

    val applyDarkScrimStatusBar = {
        context.findHostActivity()?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.insetsController?.setSystemBarsAppearance(
                    0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                )
            }
        }
    }

    // Garante ícones claros na status bar enquanto o scrim escuro do tour estiver ativo,
    // mesmo após recomposições de troca de aba que reexecutam o tema.
    SideEffect {
        applyDarkScrimStatusBar()
    }

    DisposableEffect(view, context, isDark) {
        applyDarkScrimStatusBar()
        val posted = Runnable { applyDarkScrimStatusBar() }
        view.post(posted)
        onDispose {
            view.removeCallbacks(posted)
            context.findHostActivity()?.window?.let { window ->
                applyCampusSystemBarAppearance(window, isDark)
            }
        }
    }
    var currentStepIndex by rememberSaveable { mutableIntStateOf(0) }
    var overlayRootOffset by remember { mutableStateOf(Offset.Zero) }
    var rootCanvasSize by remember { mutableStateOf(IntSize.Zero) }
    var hasInitialRect by remember { mutableStateOf(false) }

    val safeStepIndex = currentStepIndex.coerceIn(0, GUIDED_TOUR_STEPS.lastIndex)
    val currentStep = GUIDED_TOUR_STEPS[safeStepIndex]
    val totalSteps = GUIDED_TOUR_STEPS.size
    val isLastStep = safeStepIndex == GUIDED_TOUR_STEPS.lastIndex

    LaunchedEffect(safeStepIndex) {
        onSelectTabWithSegment(currentStep.targetTab, currentStep.targetStudiesSegment)
    }

    BackHandler(enabled = true) {
        if (safeStepIndex > 0) {
            currentStepIndex = safeStepIndex - 1
        } else {
            onFinish()
        }
    }

    val statusBarPx = with(density) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() }
    val rawTabRect = tabBounds[currentStep.targetTab]

    val targetCutoutRect = remember(
        currentStep.spotlightMode,
        rawTabRect,
        topBannerBounds,
        overlayRootOffset,
        rootCanvasSize,
        statusBarPx,
        density
    ) {
        val edgeMarginPx = with(density) { 6.dp.toPx() }
        when (currentStep.spotlightMode) {
            TourSpotlightMode.TAB -> {
                val localRaw = rawTabRect?.translate(-overlayRootOffset.x, -overlayRootOffset.y) ?: Rect.Zero
                computePaddedSpotlightRect(
                    rawRect = localRaw,
                    containerSize = rootCanvasSize,
                    horizontalPadPx = with(density) { 10.dp.toPx() },
                    verticalPadPx = with(density) { 8.dp.toPx() },
                    edgeMarginPx = edgeMarginPx,
                    minTopPx = edgeMarginPx
                )
            }
            TourSpotlightMode.TOP_BANNER -> {
                val measuredLocal = topBannerBounds
                    ?.takeIf { it.width > 1f && it.height > 1f }
                    ?.translate(-overlayRootOffset.x, -overlayRootOffset.y)

                val fallbackLocal = if (rootCanvasSize.width > 0) {
                    val sideInsetPx = with(density) { 20.dp.toPx() }
                    val topPx = statusBarPx + with(density) { 10.dp.toPx() }
                    val bottomPx = statusBarPx + with(density) { 138.dp.toPx() }
                    Rect(
                        left = sideInsetPx,
                        top = topPx,
                        right = (rootCanvasSize.width.toFloat() - sideInsetPx).coerceAtLeast(sideInsetPx),
                        bottom = bottomPx
                    )
                } else {
                    Rect.Zero
                }

                computePaddedSpotlightRect(
                    rawRect = measuredLocal ?: fallbackLocal,
                    containerSize = rootCanvasSize,
                    horizontalPadPx = with(density) { 12.dp.toPx() },
                    verticalPadPx = with(density) { 10.dp.toPx() },
                    edgeMarginPx = edgeMarginPx,
                    minTopPx = maxOf(statusBarPx * 0.25f, edgeMarginPx)
                )
            }
        }
    }

    LaunchedEffect(targetCutoutRect) {
        if (targetCutoutRect.width > 1f && !hasInitialRect) {
            hasInitialRect = true
        }
    }

    val spotlightSpringRect = remember {
        spring<Rect>(dampingRatio = 0.82f, stiffness = 320f)
    }
    val spotlightSpringDp = remember {
        spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.82f, stiffness = 320f)
    }

    val animatedSpotlightRect by animateRectAsState(
        targetValue = targetCutoutRect,
        animationSpec = if (a11y.reduceMotion || !hasInitialRect) {
            snap()
        } else {
            spotlightSpringRect
        },
        label = "GuidedTourSpotlightRect"
    )

    val targetCornerRadiusDp = if (currentStep.spotlightMode == TourSpotlightMode.TOP_BANNER) {
        22.dp
    } else {
        27.dp
    }
    val animatedCornerRadiusDp by animateDpAsState(
        targetValue = targetCornerRadiusDp,
        animationSpec = if (a11y.reduceMotion || !hasInitialRect) {
            snap()
        } else {
            spotlightSpringDp
        },
        label = "GuidedTourSpotlightCorner"
    )

    val tabArrowAlpha by animateFloatAsState(
        targetValue = if (currentStep.spotlightMode == TourSpotlightMode.TAB) 1f else 0f,
        animationSpec = CampusMotion.standardTween(a11y.reduceMotion),
        label = "GuidedTourTabArrowAlpha"
    )

    val pulseAlpha = if (a11y.reduceMotion) {
        0.22f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "GuidedTourRingPulse")
        val animatedPulse by infiniteTransition.animateFloat(
            initialValue = 0.14f,
            targetValue = 0.34f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "GuidedTourRingPulseAlpha"
        )
        animatedPulse
    }

    val spotlightRingColor = MaterialTheme.colorScheme.primary
    val arrowFillColor = MaterialTheme.colorScheme.surface
    val buttonMinHeight = if (a11y.largeTouchTargets) 56.dp else 48.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                overlayRootOffset = coords.positionInRoot()
                rootCanvasSize = coords.size
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { /* Intercepta toques fora do cartão durante o tour */ }
            )
    ) {
        // Spotlight fluido com CompositingStrategy.Offscreen + BlendMode.Clear
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                }
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.74f))

            if (animatedSpotlightRect.width > 1f && animatedSpotlightRect.height > 1f) {
                val left = animatedSpotlightRect.left.coerceIn(0f, size.width)
                val top = animatedSpotlightRect.top.coerceIn(0f, size.height)
                val width = animatedSpotlightRect.width.coerceIn(0f, size.width - left)
                val height = animatedSpotlightRect.height.coerceIn(0f, size.height - top)
                val maxCornerPx = minOf(width, height) / 2f
                val cornerPx = animatedCornerRadiusDp.toPx().coerceAtMost(maxCornerPx)
                val cornerRadius = CornerRadius(cornerPx, cornerPx)

                // Recorte transparente
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = cornerRadius,
                    blendMode = BlendMode.Clear
                )

                // Halo pulsante suave ao redor da moldura vinho
                val haloExpandPx = 2.dp.toPx()
                drawRoundRect(
                    color = spotlightRingColor.copy(alpha = pulseAlpha),
                    topLeft = Offset(
                        (left - haloExpandPx).coerceAtLeast(0f),
                        (top - haloExpandPx).coerceAtLeast(0f)
                    ),
                    size = Size(
                        (width + haloExpandPx * 2f).coerceAtMost(size.width),
                        (height + haloExpandPx * 2f).coerceAtMost(size.height)
                    ),
                    cornerRadius = CornerRadius(cornerPx + haloExpandPx, cornerPx + haloExpandPx),
                    style = Stroke(width = 5.dp.toPx())
                )

                // Anel vinho principal sincronizado no mesmo spring espacial
                drawRoundRect(
                    color = spotlightRingColor,
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = cornerRadius,
                    style = Stroke(width = 2.5.dp.toPx())
                )

                // Seta apontando suavemente para a barra inferior apenas no modo TAB
                if (tabArrowAlpha > 0.02f) {
                    val arrowTipX = (left + width / 2f).coerceIn(36.dp.toPx(), size.width - 36.dp.toPx())
                    val arrowTipY = (top - 8.dp.toPx()).coerceAtLeast(0f)
                    val arrowHalfWidth = 10.dp.toPx()
                    val arrowHeight = 10.dp.toPx()
                    val triangle = Path().apply {
                        moveTo(arrowTipX, arrowTipY)
                        lineTo(arrowTipX - arrowHalfWidth, arrowTipY - arrowHeight)
                        lineTo(arrowTipX + arrowHalfWidth, arrowTipY - arrowHeight)
                        close()
                    }
                    drawPath(
                        path = triangle,
                        color = arrowFillColor.copy(alpha = tabArrowAlpha)
                    )
                }
            }
        }

        // Cartão explicativo enxuto (Rodada 3 · Opção A — Página 11)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 104.dp)
                .fillMaxWidth()
                .widthIn(max = 440.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = "Tour guiado, etapa ${safeStepIndex + 1} de $totalSteps: ${currentStep.title}. ${currentStep.description}"
                    },
                shape = CampusRadius.CardShape,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = if (a11y.highContrastMode) 0.dp else 12.dp,
                border = campusCardBorder(strokeWidth = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(CampusSpacing.Xl),
                    verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
                ) {
                    // Conteúdo animado da etapa: contador simples "2/4" + título direto + 1 frase objetiva
                    AnimatedContent(
                        targetState = safeStepIndex,
                        transitionSpec = {
                            if (a11y.reduceMotion) {
                                fadeIn(tween(140)) togetherWith fadeOut(tween(120))
                            } else {
                                val direction = if (targetState >= initialState) 1 else -1
                                (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { it / 6 * direction })
                                    .togetherWith(
                                        fadeOut(tween(180)) + slideOutHorizontally(tween(200)) { -it / 6 * direction }
                                    )
                            }
                        },
                        label = "GuidedTourStepContent"
                    ) { stepIdx ->
                        val step = GUIDED_TOUR_STEPS[stepIdx]
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${stepIdx + 1}/$totalSteps",
                                style = MaterialTheme.typography.labelLarge.tabularNums(),
                                fontWeight = FontWeight.SemiBold,
                                color = campusAccentTextColor()
                            )
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = step.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Ações enxutas: Pular (neutro) à esquerda e Próximo / Concluir (primary, 12dp) à direita
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = CampusSpacing.Xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onFinish,
                            shape = CampusRadius.ControlShape,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = buttonMinHeight)
                                .semantics {
                                    contentDescription = "Pular tour guiado"
                                }
                        ) {
                            Text(
                                text = "Pular",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = {
                                if (isLastStep) {
                                    onFinish()
                                } else {
                                    currentStepIndex = safeStepIndex + 1
                                }
                            },
                            shape = CampusRadius.ControlShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = buttonMinHeight)
                                .semantics {
                                    contentDescription = if (isLastStep) {
                                        "Concluir tour guiado"
                                    } else {
                                        "Avançar para a próxima etapa do tour"
                                    }
                                }
                        ) {
                            Text(
                                text = if (isLastStep) "Concluir" else "Próximo",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
