package br.ufop.campus.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
            targetValue = if (isPressed && !reduceMotion) 0.985f else 1f,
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
 * Container agrupado (`CampusRadius.Grouped`) com divisores opcionais entre os itens.
 */
@Composable
fun CampusGroupedList(
    itemCount: Int,
    modifier: Modifier = Modifier,
    showDividers: Boolean = true,
    useSurface2: Boolean = false,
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
        Column(modifier = Modifier.fillMaxWidth()) {
            for (index in 0 until itemCount) {
                itemContent(index)
                if (showDividers && index < itemCount - 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = CampusSpacing.Lg),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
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
    showDividers: Boolean = true,
    useSurface2: Boolean = false,
    itemContent: @Composable (index: Int, item: T) -> Unit
) {
    CampusGroupedList(
        itemCount = items.size,
        modifier = modifier,
        showDividers = showDividers,
        useSurface2 = useSurface2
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
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.tabularNums(),
                fontWeight = FontWeight.Bold,
                color = resolvedAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
