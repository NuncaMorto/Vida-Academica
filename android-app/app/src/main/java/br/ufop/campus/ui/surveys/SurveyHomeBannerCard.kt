package br.ufop.campus.ui.surveys

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.surveys.CommunitySurvey
import kotlinx.coroutines.delay

/**
 * Pop-up flutuante estilo notificação heads-up que desliza do topo da tela quando há
 * pesquisa ativa pendente. Aceita toque para responder, botão fechar ou arrastar para cima.
 */
@Composable
fun SurveyTopNotificationPopup(
    survey: CommunitySurvey?,
    pendingCount: Int,
    visible: Boolean,
    largeTouchTargets: Boolean,
    reduceMotion: Boolean,
    onRespond: (CommunitySurvey) -> Unit,
    onDismiss: (CommunitySurvey) -> Unit,
    modifier: Modifier = Modifier
) {
    var armed by remember(survey?.id) { mutableStateOf(false) }
    LaunchedEffect(survey?.id, visible) {
        if (survey != null && visible) {
            if (!reduceMotion) {
                delay(380L)
            }
            armed = true
        } else {
            armed = false
        }
    }

    val displayedSurvey = remember(survey) { survey }
    val showPopup = visible && armed && displayedSurvey != null

    val enterTransition = if (reduceMotion) {
        EnterTransition.None
    } else {
        slideInVertically(
            initialOffsetY = { -it - (it / 3) },
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow
            )
        ) + fadeIn(animationSpec = tween(220))
    }

    val exitTransition = if (reduceMotion) {
        ExitTransition.None
    } else {
        slideOutVertically(
            targetOffsetY = { -it - (it / 3) },
            animationSpec = tween(190)
        ) + fadeOut(animationSpec = tween(160))
    }

    val minTouch = if (largeTouchTargets) 56.dp else 48.dp
    val dismissThresholdPx = with(LocalDensity.current) { 32.dp.toPx() }
    var dragOffsetY by remember(survey?.id) { mutableFloatStateOf(0f) }

    AnimatedVisibility(
        visible = showPopup,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier
    ) {
        val activeSurvey = displayedSurvey ?: return@AnimatedVisibility
        val questionsLabel = if (activeSurvey.questions.size == 1) {
            "1 pergunta"
        } else {
            "${activeSurvey.questions.size} perguntas"
        }
        val extraLabel = if (pendingCount > 1) " · +${pendingCount - 1} ativa(s)" else ""

        Surface(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = dragOffsetY.coerceAtMost(0f)
                }
                .pointerInput(activeSurvey.id) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetY < -dismissThresholdPx) {
                                dragOffsetY = 0f
                                onDismiss(activeSurvey)
                            } else {
                                dragOffsetY = 0f
                            }
                        },
                        onDragCancel = { dragOffsetY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            val next = dragOffsetY + dragAmount
                            dragOffsetY = next.coerceIn(-dismissThresholdPx * 3f, 0f)
                        }
                    )
                }
                .clip(RoundedCornerShape(22.dp))
                .clickable(
                    onClickLabel = "Responder pesquisa ${activeSurvey.title}",
                    onClick = { onRespond(activeSurvey) }
                ),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            ),
            shadowElevation = 10.dp,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HowToVote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Pesquisa da Comunidade · $questionsLabel$extraLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeSurvey.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Toque para responder anonimamente com seu RA",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { onDismiss(activeSurvey) },
                        modifier = Modifier
                            .defaultMinSize(minWidth = minTouch, minHeight = minTouch)
                            .semantics { contentDescription = "Dispensar notificação de pesquisa" }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Fechar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Indicador discreto de arrastar para cima (pílula de notificação)
                    Box(
                        modifier = Modifier
                            .padding(start = 52.dp)
                            .width(34.dp)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    )

                    FilledTonalButton(
                        onClick = { onRespond(activeSurvey) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 38.dp)
                    ) {
                        Text(
                            text = "Responder",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
