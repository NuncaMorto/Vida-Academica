package br.ufop.campus.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.R
import br.ufop.campus.ui.theme.DarkBackground
import br.ufop.campus.ui.theme.DarkPrimaryRed
import br.ufop.campus.ui.theme.LightBackground
import br.ufop.campus.ui.theme.LightPrimaryRed

/**
 * Fundo arquitetônico minimalista com arcos concêntricos sutis em fio fino
 * que esmaecem suavemente antes da zona de ação inferior.
 */
@Composable
fun CampusArchBackdrop(
    isDark: Boolean,
    accentColor: Color = if (isDark) DarkPrimaryRed else LightPrimaryRed,
    modifier: Modifier = Modifier
) {
    val innerStrokeColor = accentColor.copy(alpha = if (isDark) 0.16f else 0.12f)
    val outerStrokeColor = accentColor.copy(alpha = if (isDark) 0.10f else 0.08f)
    val subtleGuideColor = accentColor.copy(alpha = if (isDark) 0.07f else 0.055f)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val strokePx = 1.dp.toPx()
        val centerX = w / 2f
        val archBottomY = h * 0.80f

        // Arco externo concêntrico (enquadra toda a composição editorial)
        val outerRadius = (w * 0.455f).coerceAtMost(240.dp.toPx())
        val outerSpringY = (h * 0.35f).coerceAtLeast(outerRadius + 24.dp.toPx())
        val outerPath = Path().apply {
            moveTo(centerX - outerRadius, archBottomY)
            lineTo(centerX - outerRadius, outerSpringY)
            arcTo(
                rect = Rect(
                    left = centerX - outerRadius,
                    top = outerSpringY - outerRadius,
                    right = centerX + outerRadius,
                    bottom = outerSpringY + outerRadius
                ),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false
            )
            lineTo(centerX + outerRadius, archBottomY)
        }

        // Arco interno concêntrico (enquadra medalhão, título e nota)
        val innerRadius = outerRadius * 0.84f
        val innerSpringY = outerSpringY + (outerRadius - innerRadius) * 0.15f
        val innerPath = Path().apply {
            moveTo(centerX - innerRadius, archBottomY)
            lineTo(centerX - innerRadius, innerSpringY)
            arcTo(
                rect = Rect(
                    left = centerX - innerRadius,
                    top = innerSpringY - innerRadius,
                    right = centerX + innerRadius,
                    bottom = innerSpringY + innerRadius
                ),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false
            )
            lineTo(centerX + innerRadius, archBottomY)
        }

        drawPath(
            path = outerPath,
            color = outerStrokeColor,
            style = Stroke(width = strokePx)
        )
        drawPath(
            path = innerPath,
            color = innerStrokeColor,
            style = Stroke(width = strokePx)
        )

        // Guias horizontais sutis na linha de imposta (acabamento editorial)
        val leftGuideEnd = centerX - outerRadius
        val rightGuideStart = centerX + outerRadius
        if (leftGuideEnd > 0f) {
            drawLine(
                color = subtleGuideColor,
                start = Offset(0f, outerSpringY),
                end = Offset(leftGuideEnd, outerSpringY),
                strokeWidth = strokePx
            )
            drawLine(
                color = subtleGuideColor,
                start = Offset(rightGuideStart, outerSpringY),
                end = Offset(w, outerSpringY),
                strokeWidth = strokePx
            )
        }

        // Máscara vertical suave para dissolver os arcos acima dos botões inferiores
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to Color.White,
                0.56f to Color.White,
                0.76f to Color.White.copy(alpha = 0.25f),
                0.86f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }
}

/**
 * Medalhão vinho oficial com o arco vetorial do Vida Acadêmica centralizado
 * e halo translúcido editorial (Opção A Claro / Escuro).
 */
@Composable
fun CampusBrandMedallion(
    isDark: Boolean,
    size: Dp = 80.dp,
    modifier: Modifier = Modifier
) {
    val outerHaloSize = size + 12.dp
    val outerCorner = (size.value * 0.34f).dp
    val innerCorner = (size.value * 0.28f).dp

    val medallionGradient = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF9E253D), Color(0xFF6D1428))
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF8C1D35), Color(0xFF6D1428))
        )
    }

    val haloFill = if (isDark) {
        Color(0xFFA82E42).copy(alpha = 0.14f)
    } else {
        Color(0xFF8C1D35).copy(alpha = 0.08f)
    }
    val haloBorder = if (isDark) {
        Color(0xFFF2B8C1).copy(alpha = 0.14f)
    } else {
        Color(0xFF8C1D35).copy(alpha = 0.12f)
    }

    Box(
        modifier = modifier.size(outerHaloSize),
        contentAlignment = Alignment.Center
    ) {
        // Halo editorial suave ao redor do medalhão
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(outerCorner))
                .background(haloFill)
                .border(
                    border = BorderStroke(1.dp, haloBorder),
                    shape = RoundedCornerShape(outerCorner)
                )
        )

        // Medalhão principal em vinho com o arco oficial branco
        Box(
            modifier = Modifier
                .size(size)
                .shadow(
                    elevation = if (isDark) 10.dp else 12.dp,
                    shape = RoundedCornerShape(innerCorner),
                    ambientColor = Color(0xFF6D1428),
                    spotColor = Color(0xFF6D1428)
                )
                .clip(RoundedCornerShape(innerCorner))
                .background(medallionGradient)
                .border(
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(innerCorner)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_launcher_monochrome),
                contentDescription = "Vida Acadêmica",
                tint = Color.White,
                modifier = Modifier.size(size * 0.92f)
            )
        }
    }
}

/**
 * Camada rápida de abertura (cold start / reabertura) mantendo continuidade visual
 * com a tela inicial editorial: fundo quente + arcos concêntricos + medalhão central.
 */
@Composable
fun CampusLaunchSplashOverlay(
    visible: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    backgroundColor: Color = if (isDark) DarkBackground else LightBackground,
    accentColor: Color = if (isDark) DarkPrimaryRed else LightPrimaryRed,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = if (reduceMotion) {
            ExitTransition.None
        } else {
            fadeOut(animationSpec = tween(durationMillis = 300, easing = CampusMotion.DecelerateEasing))
        },
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor),
            contentAlignment = Alignment.Center
        ) {
            CampusArchBackdrop(
                isDark = isDark,
                accentColor = accentColor,
                modifier = Modifier.fillMaxSize()
            )
            CampusBrandMedallion(
                isDark = isDark,
                size = 84.dp
            )
        }
    }
}
