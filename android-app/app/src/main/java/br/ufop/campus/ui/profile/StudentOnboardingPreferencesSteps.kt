package br.ufop.campus.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.CampusAccentColor
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnboardingStep3PersonalizationAndA11y(
    isDark: Boolean,
    selectedAccent: CampusAccentColor,
    onSelectDarkMode: (Boolean) -> Unit,
    onSelectAccent: (CampusAccentColor) -> Unit,
    onConfigureAccessibility: () -> Unit,
    onFinishWithoutAccessibility: () -> Unit,
    onBack: () -> Unit,
    buttonMinHeight: androidx.compose.ui.unit.Dp
) {
    // Card 1: Modo Claro / Escuro
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CampusSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            Text(
                text = "Aparência do aplicativo",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThemeModeChoiceCard(
                    title = "Modo Claro",
                    icon = Icons.Outlined.WbSunny,
                    selected = !isDark,
                    selectedIconRotationDeg = 24f,
                    onClick = { onSelectDarkMode(false) },
                    modifier = Modifier.weight(1f)
                )
                ThemeModeChoiceCard(
                    title = "Modo Escuro",
                    icon = Icons.Outlined.DarkMode,
                    selected = isDark,
                    selectedIconRotationDeg = -16f,
                    onClick = { onSelectDarkMode(true) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // Card 2: Mini-Preview ao vivo + Paleta 3x3 de Esferas Cromáticas
    CampusAccentPalettePreviewAndGrid(
        isDark = isDark,
        selectedAccent = selectedAccent,
        onSelectAccent = onSelectAccent
    )

    // Card 3: Pergunta explícita de Acessibilidade
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccessibilityNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = "Você precisa configurar opções de acessibilidade?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
            }

            Text(
                text = "Disponibilizamos otimização para leitor de tela (TalkBack), fonte ampliada, alto contraste WCAG, texto em negrito, redução de movimento e áreas de toque ampliadas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FilledTonalButton(
                onClick = onConfigureAccessibility,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = buttonMinHeight),
                shape = RoundedCornerShape(18.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccessibilityNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                Text(
                    text = "Sim, configurar acessibilidade",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            Button(
                onClick = onFinishWithoutAccessibility,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = buttonMinHeight),
                shape = RoundedCornerShape(18.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                Text(
                    text = "Não, finalizar e iniciar tour",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    TextButton(
        onClick = onBack,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "Voltar para Planos de Ensino",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
@Composable
private fun ThemeModeChoiceCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    selectedIconRotationDeg: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val a11y = LocalCampusAccessibility.current.settings
    val reduceMotion = a11y.reduceMotion

    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = CampusMotion.emphasizedTween(reduceMotion),
        label = "ThemeChoiceContainer"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else if (a11y.highContrastMode) {
            MaterialTheme.colorScheme.outline
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
        },
        animationSpec = CampusMotion.emphasizedTween(reduceMotion),
        label = "ThemeChoiceBorderColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 2.dp else if (a11y.highContrastMode) 1.5.dp else 1.dp,
        animationSpec = CampusMotion.standardTween(reduceMotion),
        label = "ThemeChoiceBorderWidth"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = CampusMotion.emphasizedTween(reduceMotion),
        label = "ThemeChoiceIconTint"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = CampusMotion.emphasizedTween(reduceMotion),
        label = "ThemeChoiceTextColor"
    )
    val iconRotation by animateFloatAsState(
        targetValue = if (selected) selectedIconRotationDeg else 0f,
        animationSpec = CampusMotion.snappySpring(reduceMotion),
        label = "ThemeChoiceIconRotation"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = CampusMotion.snappySpring(reduceMotion),
        label = "ThemeChoiceIconScale"
    )

    Surface(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = if (reduceMotion) {
                    androidx.compose.animation.EnterTransition.None
                } else {
                    fadeIn(CampusMotion.fastTween(false)) + scaleIn(CampusMotion.snappySpring(false), initialScale = 0.6f)
                },
                exit = if (reduceMotion) {
                    androidx.compose.animation.ExitTransition.None
                } else {
                    fadeOut(CampusMotion.fastTween(false)) + scaleOut(CampusMotion.fastTween(false), targetScale = 0.6f)
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp, horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer {
                            rotationZ = iconRotation
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = textColor
                )
            }
        }
    }
}
@Composable
internal fun OnboardingStep4AccessibilitySetup(
    onBack: () -> Unit,
    onFinish: () -> Unit,
    buttonMinHeight: androidx.compose.ui.unit.Dp
) {
    val accessibilityController = LocalCampusAccessibility.current

    AccessibilitySettingsPanel(
        settings = accessibilityController.settings,
        onUpdateSettings = accessibilityController.updateSettings,
        modifier = Modifier.fillMaxWidth()
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .weight(0.9f)
                .defaultMinSize(minHeight = buttonMinHeight),
            shape = RoundedCornerShape(20.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Voltar",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        Button(
            onClick = onFinish,
            modifier = Modifier
                .weight(1.4f)
                .defaultMinSize(minHeight = buttonMinHeight),
            shape = RoundedCornerShape(20.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Concluir e iniciar tour",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
