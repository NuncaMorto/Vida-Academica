package br.ufop.campus.ui.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation

/**
 * Controle segmentado elevado da Rodada 3 (Opção A):
 * - Trilho externo em `surfaceVariant` (`12.dp`, padding interno `4.dp`)
 * - Segmento ativo elevado em `surface` (`surface1`) com raio concêntrico `8.dp` e texto `primary`/`highlight`
 * - Segmentos inativos transparentes com texto `onSurfaceVariant`
 * - Alvo tátil `>= 48.dp` (`minimumInteractiveComponentSize()`) e respeito integral a `reduceMotion`.
 */
@Composable
fun <T> CampusSegmentedControl(
    items: List<T>,
    selectedItem: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier
) {
    val a11y = LocalCampusAccessibility.current.settings
    val isDark = LocalCampusThemeController.current.isDark
    val activeTextColor = campusAccentTextColor()
    val trackColor = if (a11y.highContrastMode) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.82f else 0.72f)
    }
    val innerRadius = RoundedCornerShape(8.dp)
    val segmentVisualHeight = if (a11y.largeTouchTargets) 46.dp else 36.dp

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CampusRadius.ControlShape,
        color = trackColor,
        border = if (a11y.highContrastMode) {
            campusCardBorder(1.5.dp)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CampusSpacing.Xs),
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = item == selectedItem
                val segmentLabel = label(item)
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    animationSpec = CampusMotion.fastTween(a11y.reduceMotion),
                    label = "CampusSegmentedItemBg"
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) activeTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = CampusMotion.fastTween(a11y.reduceMotion),
                    label = "CampusSegmentedItemText"
                )

                Surface(
                    selected = isSelected,
                    onClick = { onSelect(item) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                            contentDescription = segmentLabel
                        },
                    shape = innerRadius,
                    color = bgColor,
                    contentColor = textColor,
                    shadowElevation = if (isSelected) campusCardElevation(1.dp) else 0.dp,
                    border = if (isSelected && a11y.highContrastMode) {
                        campusCardBorder(1.5.dp)
                    } else if (isSelected && isDark) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    } else {
                        null
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = segmentVisualHeight)
                            .padding(horizontal = CampusSpacing.Sm, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = segmentLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Faixa horizontal rolável edge-to-edge com `contentPadding` interno (os chips sangram até a
 * borda do container/card) e fade em gradiente tonal + chevron sutil à direita sempre que
 * `scrollState.canScrollForward` for verdadeiro.
 */
@Composable
fun CampusHorizontalOverflowRow(
    modifier: Modifier = Modifier,
    fadeColor: Color = MaterialTheme.colorScheme.surface,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(CampusSpacing.Sm),
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    showTrailingChevron: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val scrollState = rememberScrollState()
    val canScrollForward by remember(scrollState) {
        derivedStateOf { scrollState.canScrollForward }
    }
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val cueAlpha by animateFloatAsState(
        targetValue = if (canScrollForward) 1f else 0f,
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "HorizontalOverflowCueAlpha"
    )

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(contentPadding),
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment,
            content = content
        )

        if (cueAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = cueAlpha },
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(44.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    fadeColor.copy(alpha = 0f),
                                    fadeColor.copy(alpha = 0.86f),
                                    fadeColor
                                )
                            )
                        ),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (showTrailingChevron) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Barra horizontal rolável de filtros com espaçamento `CampusSpacing.Sm`,
 * indicador de overflow horizontal à direita e slot opcional fixo à direita.
 */
@Composable
fun CampusFilterBar(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    fadeColor: Color = MaterialTheme.colorScheme.surface,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CampusHorizontalOverflowRow(
            modifier = Modifier.weight(1f),
            fadeColor = fadeColor,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
        if (trailingAction != null) {
            Spacer(modifier = Modifier.width(CampusSpacing.Sm))
            Box(contentAlignment = Alignment.CenterEnd) {
                trailingAction()
            }
        }
    }
}

/**
 * Chip de filtro unificado em pílula (`CampusRadius.Chip`).
 *
 * Mantém altura visual compacta (`CampusLimits.CompactControlHeight`) com área tátil `>= 48.dp`
 * via `minimumInteractiveComponentSize()` quando `largeTouchTargets == false`, e amplia o alvo
 * tátil e altura mínima para `56.dp` quando `largeTouchTargets == true`.
 */
@Composable
fun CampusFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    contentDescription: String? = null
) {
    val largeTouchTargets = LocalCampusAccessibility.current.settings.largeTouchTargets
    val visualMinHeight = if (largeTouchTargets) {
        CampusLimits.LargeTouchTarget
    } else {
        CampusLimits.CompactControlHeight
    }

    val touchModifier = if (largeTouchTargets) {
        modifier.defaultMinSize(
            minWidth = CampusLimits.LargeTouchTarget,
            minHeight = CampusLimits.LargeTouchTarget
        )
    } else {
        modifier.minimumInteractiveComponentSize()
    }

    val a11y = LocalCampusAccessibility.current.settings
    val reduceMotion = a11y.reduceMotion
    val accentText = campusAccentTextColor()
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "CampusFilterChipBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            accentText
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "CampusFilterChipContent"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f)
        },
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "CampusFilterChipBorder"
    )
    val border = if (a11y.highContrastMode) {
        campusCardBorder(if (selected) 2.dp else 1.5.dp)
    } else {
        BorderStroke(width = 1.dp, color = borderColor)
    }

    Surface(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = touchModifier.semantics {
            this.selected = selected
            if (!contentDescription.isNullOrBlank()) {
                this.contentDescription = contentDescription
            }
        },
        shape = CampusRadius.ChipShape,
        color = containerColor,
        contentColor = contentColor,
        border = border
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = visualMinHeight)
                .padding(
                    horizontal = if (largeTouchTargets) CampusSpacing.Lg else CampusSpacing.Md,
                    vertical = if (largeTouchTargets) 10.dp else 6.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)
        ) {
            if (leadingIcon != null) {
                leadingIcon()
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingIcon != null) {
                trailingIcon()
            }
        }
    }
}

/**
 * Barra de busca unificada com pílula `Filtros` / `Filtros (N)` embutida na extremidade direita
 * (padrão visual consistente com o seletor de campus na busca do mapa).
 * Colapsa a pílula de filtros para ícone + badge `(N)` quando `fontScale >= 1.3f`
 * ou quando o botão limpar `X` estiver visível em telas estreitas.
 */
@Composable
fun CampusSearchWithFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    activeFilterCount: Int,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier,
    searchContentDescription: String = placeholder,
    filterContentDescription: String? = null
) {
    val a11y = LocalCampusAccessibility.current.settings
    val config = LocalConfiguration.current
    val minTouchTarget = if (a11y.largeTouchTargets) {
        CampusLimits.LargeTouchTarget
    } else {
        CampusLimits.MinTouchTarget
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val hasActiveFilters = activeFilterCount > 0
    val collapseFilterLabel = config.fontScale >= 1.3f ||
        (query.isNotEmpty() && config.screenWidthDp < 400)

    val filterPillContainerColor by animateColorAsState(
        targetValue = if (hasActiveFilters) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = CampusMotion.fastTween(a11y.reduceMotion),
        label = "SearchEmbeddedFilterPillBg"
    )
    val filterPillContentColor by animateColorAsState(
        targetValue = campusAccentTextColor(),
        animationSpec = CampusMotion.fastTween(a11y.reduceMotion),
        label = "SearchEmbeddedFilterPillContent"
    )
    val fieldBgColor by animateColorAsState(
        targetValue = if (isFocused || a11y.highContrastMode) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)
        },
        animationSpec = CampusMotion.fastTween(a11y.reduceMotion),
        label = "SearchFieldContainerBg"
    )

    val resolvedFilterDescription = filterContentDescription ?: if (hasActiveFilters) {
        "Abrir filtros, $activeFilterCount ativos"
    } else {
        "Abrir filtros"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minTouchTarget),
        shape = CampusRadius.InputShape,
        color = fieldBgColor,
        border = BorderStroke(
            width = if (isFocused || a11y.highContrastMode) 1.5.dp else 1.dp,
            color = when {
                isFocused -> MaterialTheme.colorScheme.primary
                a11y.highContrastMode -> MaterialTheme.colorScheme.outline
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minTouchTarget)
                .padding(start = CampusSpacing.Md, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(CampusSpacing.Sm))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = searchContentDescription },
                    singleLine = true,
                    interactionSource = interactionSource,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(if (a11y.largeTouchTargets) 48.dp else 36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Limpar busca",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(4.dp))
            }

            Surface(
                onClick = onOpenFilters,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics {
                        role = Role.Button
                        selected = hasActiveFilters
                        contentDescription = resolvedFilterDescription
                    },
                shape = if (hasActiveFilters) CampusRadius.ChipShape else CampusRadius.ControlShape,
                color = filterPillContainerColor,
                contentColor = filterPillContentColor,
                border = if (a11y.highContrastMode) {
                    campusCardBorder(1.5.dp)
                } else if (hasActiveFilters) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                } else {
                    null
                }
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = if (a11y.largeTouchTargets) 44.dp else 34.dp)
                        .padding(
                            horizontal = if (!hasActiveFilters || collapseFilterLabel) 9.dp else 10.dp,
                            vertical = 6.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    if (hasActiveFilters) {
                        Text(
                            text = if (collapseFilterLabel) "($activeFilterCount)" else "$activeFilterCount",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
