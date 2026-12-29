package br.ufop.campus.ui.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums

/**
 * Cartão de superfície padronizado com degrau tonal opcional (`Surface 1` vs `Surface 2`),
 * borda automática em alto contraste e elevação sutil no modo claro.
 */
@Composable
fun CampusSurfaceCard(
    modifier: Modifier = Modifier,
    useSurface2: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(CampusSpacing.Lg),
    content: @Composable ColumnScope.() -> Unit
) {
    val containerColor = if (useSurface2) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = campusCardBorder()
    val elevation = campusCardElevation()

    if (onClick != null) {
        val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressScaleState = animateFloatAsState(
            targetValue = if (isPressed && !reduceMotion) 0.975f else 1f,
            animationSpec = CampusMotion.pressSpring(reduceMotion),
            label = "CampusSurfaceCardPressScale"
        )
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val scale = pressScaleState.value
                    scaleX = scale
                    scaleY = scale
                },
            shape = CampusRadius.CardShape,
            color = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = border,
            shadowElevation = elevation
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = CampusRadius.CardShape,
            color = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = border,
            shadowElevation = elevation
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

/**
 * Container agrupado (`CampusRadius.Grouped`, `20.dp`) sobre superfície limpa (`surface1`)
 * com borda externa ultra-sutil e **zero linhas divisórias por padrão** (Rodada 3 · Opção A).
 * Itens são separados por respiro vertical limpo (`itemSpacing`); passe `showDividers = true`
 * somente para divisórias estruturais explícitas.
 */
@Composable
fun CampusGroupedList(
    itemCount: Int,
    modifier: Modifier = Modifier,
    showDividers: Boolean = false,
    useSurface2: Boolean = false,
    itemSpacing: Dp = 2.dp,
    contentPadding: PaddingValues = PaddingValues(vertical = CampusSpacing.Xs),
    itemContent: @Composable (index: Int) -> Unit
) {
    val containerColor = if (useSurface2) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CampusRadius.GroupedShape,
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(if (showDividers) 0.dp else itemSpacing)
        ) {
            for (index in 0 until itemCount) {
                itemContent(index)
                if (showDividers && index < itemCount - 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = CampusSpacing.Lg),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                }
            }
        }
    }
}

/**
 * Sobrecarga de `CampusGroupedList` orientada a coleções tipadas.
 */
@Composable
fun <T> CampusGroupedList(
    items: List<T>,
    modifier: Modifier = Modifier,
    showDividers: Boolean = false,
    useSurface2: Boolean = false,
    itemSpacing: Dp = 2.dp,
    contentPadding: PaddingValues = PaddingValues(vertical = CampusSpacing.Xs),
    itemContent: @Composable (index: Int, item: T) -> Unit
) {
    CampusGroupedList(
        itemCount = items.size,
        modifier = modifier,
        showDividers = showDividers,
        useSurface2 = useSurface2,
        itemSpacing = itemSpacing,
        contentPadding = contentPadding
    ) { index ->
        itemContent(index, items[index])
    }
}

/**
 * Bloco de KPI com valor em numerais tabulares (`tabularNums()`), rótulo e legenda opcional.
 */
@Composable
fun CampusMetricTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    accentColor: Color? = null,
    useSurface2: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val resolvedAccent = accentColor ?: campusAccentTextColor()

    CampusSurfaceCard(
        modifier = modifier.semantics(mergeDescendants = true) {},
        useSurface2 = useSurface2,
        onClick = onClick,
        contentPadding = PaddingValues(CampusSpacing.Lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineMedium.tabularNums(),
                    fontWeight = FontWeight.Bold,
                    color = resolvedAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onClick != null) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!caption.isNullOrBlank()) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Cápsula circular de largura fixa (`32.dp`) para setas de acordeões e dropdowns.
 * Recebe exclusivamente o ripple de toque (via [interactionSource] compartilhado com a linha clicável)
 * e o realce `primaryContainer` quando expandido, evitando piscar texto ou deslocamento lateral.
 */
@Composable
fun CampusAccordionChevronCapsule(
    expanded: Boolean,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = LocalCampusAccessibility.current.settings.reduceMotion
) {
    val isPressed by interactionSource.collectIsPressedAsState()
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "CampusAccordionChevronRotation"
    )
    val capsuleColor by animateColorAsState(
        targetValue = when {
            expanded -> MaterialTheme.colorScheme.primaryContainer
            isPressed -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            else -> Color.Transparent
        },
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "CampusAccordionChevronBg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (expanded || isPressed) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "CampusAccordionChevronTint"
    )

    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(capsuleColor, CircleShape)
            .indication(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, radius = 16.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { rotationZ = chevronRotation }
        )
    }
}

/**
 * Ícone editorial solto (Rodada 3 · Opção A — estilo Lucide limpo, sem quadradinho colorido de fundo)
 * para linhas agrupadas, configurações, curso e ações secundárias.
 */
@Composable
fun CampusLeadingIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = campusAccentTextColor(),
    contentDescription: String? = null
) {
    Box(
        modifier = modifier.size(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

/**
 * Ícone de linha agrupada (mantém assinatura legada de `CampusSquircleIconTile`, mas segue
 * por padrão a Rodada 3 · Opção A: ícone solto sem quadradinho colorido quando `showContainer == false`).
 */
@Composable
fun CampusSquircleIconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    iconSize: Dp = 20.dp,
    selected: Boolean = false,
    showContainer: Boolean = false,
    containerColor: Color = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primaryContainer
    },
    contentColor: Color = if (showContainer && selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        campusAccentTextColor()
    }
) {
    if (!showContainer) {
        val resolvedTint = if (selected) campusAccentTextColor() else contentColor
        Box(
            modifier = modifier.size(size.coerceAtLeast(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(iconSize)
            )
        }
    } else {
        Surface(
            modifier = modifier.size(size),
            shape = CampusRadius.IconTileShape,
            color = containerColor,
            contentColor = contentColor
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}
