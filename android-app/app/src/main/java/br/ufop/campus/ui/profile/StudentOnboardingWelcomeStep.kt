package br.ufop.campus.ui.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.designsystem.CampusArchBackdrop
import br.ufop.campus.ui.designsystem.CampusBrandMedallion
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.campusAccentTextColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Etapa 0 — Tela Inicial Minimalista de Boas-Vindas (Opção A: Editorial Claro / Escuro).
 */
@Composable
internal fun OnboardingWelcomeStep(
    onStartRegistration: () -> Unit,
    onImportBackup: () -> Unit,
    buttonMinHeight: Dp,
    modifier: Modifier = Modifier
) {
    val isDark = LocalCampusThemeController.current.isDark
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val accentText = campusAccentTextColor()
    val ctaHeight = maxOf(buttonMinHeight, 54.dp)
    val density = LocalDensity.current

    val archReveal = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }
    val medallionProgress = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }
    val copyProgress = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }
    val ctaProgress = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            archReveal.snapTo(1f)
            medallionProgress.snapTo(1f)
            copyProgress.snapTo(1f)
            ctaProgress.snapTo(1f)
        } else {
            launch {
                archReveal.animateTo(1f, CampusMotion.dataRevealTween(false))
            }
            launch {
                delay(60L)
                medallionProgress.animateTo(1f, CampusMotion.spatialGentle(false))
            }
            launch {
                delay(120L)
                copyProgress.animateTo(1f, CampusMotion.spatialGentle(false))
            }
            launch {
                delay(180L)
                ctaProgress.animateTo(1f, CampusMotion.spatialGentle(false))
            }
        }
    }

    val primaryInteraction = remember { MutableInteractionSource() }
    val secondaryInteraction = remember { MutableInteractionSource() }
    val isPrimaryPressed by primaryInteraction.collectIsPressedAsState()
    val isSecondaryPressed by secondaryInteraction.collectIsPressedAsState()
    val primaryScale by animateFloatAsState(
        targetValue = if (isPrimaryPressed && !reduceMotion) 0.975f else 1f,
        animationSpec = CampusMotion.pressSpring(reduceMotion),
        label = "WelcomePrimaryCtaScale"
    )
    val secondaryScale by animateFloatAsState(
        targetValue = if (isSecondaryPressed && !reduceMotion) 0.975f else 1f,
        animationSpec = CampusMotion.pressSpring(reduceMotion),
        label = "WelcomeSecondaryCtaScale"
    )
    val shiftPx = with(density) { 14.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CampusArchBackdrop(
            isDark = isDark,
            accentColor = MaterialTheme.colorScheme.primary,
            revealProgress = archReveal.value,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = CampusSpacing.Xxl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CampusBrandMedallion(
                    isDark = isDark,
                    size = 80.dp,
                    modifier = Modifier.graphicsLayer {
                        val p = medallionProgress.value
                        val s = 0.92f + 0.08f * p
                        scaleX = s
                        scaleY = s
                        alpha = p.coerceIn(0f, 1f)
                    }
                )

                Spacer(modifier = Modifier.height(CampusSpacing.Xxl))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        val p = copyProgress.value
                        alpha = p.coerceIn(0f, 1f)
                        translationY = (1f - p) * shiftPx
                    }
                ) {
                    Text(
                        text = "Vida Acadêmica",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Sua rotina na universidade, organizada no seu ritmo e sempre offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 300.dp)
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(1.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.42f))
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = accentText,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Aplicativo independente",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Feito para estudantes, sem vínculo oficial ou afiliação com a UFOP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 290.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .padding(bottom = CampusSpacing.Lg)
                    .graphicsLayer {
                        val p = ctaProgress.value
                        alpha = p.coerceIn(0f, 1f)
                        translationY = (1f - p) * shiftPx
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartRegistration,
                    interactionSource = primaryInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = ctaHeight)
                        .graphicsLayer {
                            scaleX = primaryScale
                            scaleY = primaryScale
                        },
                    shape = CampusRadius.ControlShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = "Fazer cadastro",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }

                OutlinedButton(
                    onClick = onImportBackup,
                    interactionSource = secondaryInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = ctaHeight)
                        .graphicsLayer {
                            scaleX = secondaryScale
                            scaleY = secondaryScale
                        },
                    shape = CampusRadius.ControlShape,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(
                            alpha = if (isDark) 0.42f else 0.72f
                        ),
                        contentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = accentText,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                    Text(
                        text = "Importar um backup",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = "Aceita arquivos .ufopbackup salvos no aparelho",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = CampusSpacing.Xs)
                )
            }
        }
    }
}
