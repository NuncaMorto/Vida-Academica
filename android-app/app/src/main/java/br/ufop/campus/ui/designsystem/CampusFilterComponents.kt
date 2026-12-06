package br.ufop.campus.ui.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusCardBorder

/**
 * Barra horizontal rolável de filtros com espaçamento `CampusSpacing.Sm`
 * e slot opcional fixo à direita para ação complementar.
 */
@Composable
fun CampusFilterBar(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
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

    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "CampusFilterChipBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "CampusFilterChipContent"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "CampusFilterChipBorder"
    )
    val border = campusCardBorder() ?: BorderStroke(
        width = 1.dp,
        color = borderColor
    )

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
