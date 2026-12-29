package br.ufop.campus.ui.curriculum

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.designsystem.CampusBannerHost
import br.ufop.campus.ui.designsystem.CampusBannerItem
import br.ufop.campus.ui.designsystem.CampusBannerPriority
import br.ufop.campus.ui.designsystem.CampusLimits
import br.ufop.campus.ui.designsystem.CampusOverflowAction
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.theme.DarkStatusAbsentRed
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.campusCardBorder

internal fun buildDynamicGridOverflowActions(
    isHorizontal: Boolean,
    completedCount: Int,
    onSelectOrientation: (Boolean) -> Unit,
    onRequestClear: () -> Unit
): List<CampusOverflowAction> = listOf(
    CampusOverflowAction(
        id = "dynamic_grid_orientation",
        label = if (isHorizontal) "Exibição vertical" else "Exibição horizontal",
        icon = Icons.Outlined.ScreenRotation,
        contentDescription = if (isHorizontal) {
            "Alternar grade dinâmica para exibição vertical"
        } else {
            "Alternar grade dinâmica para exibição horizontal"
        },
        onClick = { onSelectOrientation(!isHorizontal) }
    ),
    CampusOverflowAction(
        id = "dynamic_grid_clear",
        label = "Limpar concluídas",
        icon = Icons.Outlined.DeleteSweep,
        enabled = completedCount > 0,
        isDestructive = true,
        contentDescription = "Limpar disciplinas concluídas na grade dinâmica",
        onClick = onRequestClear
    )
)

@Composable
internal fun DynamicGridOverflowMenu(
    isHorizontal: Boolean,
    completedCount: Int,
    onSelectOrientation: (Boolean) -> Unit,
    onRequestClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val actions = remember(isHorizontal, completedCount) {
        buildDynamicGridOverflowActions(
            isHorizontal = isHorizontal,
            completedCount = completedCount,
            onSelectOrientation = onSelectOrientation,
            onRequestClear = onRequestClear
        )
    }
    var expanded by remember { mutableStateOf(false) }
    val touchTarget = campusTouchTargetSize()
    val isDark = LocalCampusThemeController.current.isDark
    val destructiveColor = if (isDark) DarkStatusAbsentRed else StatusAbsentRed

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.defaultMinSize(
                minWidth = touchTarget,
                minHeight = touchTarget
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "Mais opções da grade dinâmica",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            border = campusCardBorder()
        ) {
            actions.forEach { action ->
                val itemColor = when {
                    !action.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    action.isDestructive -> destructiveColor
                    else -> MaterialTheme.colorScheme.onSurface
                }

                DropdownMenuItem(
                    text = {
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = itemColor
                        )
                    },
                    leadingIcon = action.icon?.let { icon ->
                        {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = itemColor
                            )
                        }
                    },
                    enabled = action.enabled,
                    modifier = Modifier
                        .heightIn(min = touchTarget)
                        .semantics {
                            this.contentDescription = action.contentDescription
                        },
                    onClick = {
                        expanded = false
                        action.onClick()
                    }
                )
            }
        }
    }
}

@Composable
internal fun MatrixSelectorDropdownChip(
    height: Dp,
    compactLabel: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = CampusLimits.MinTouchTarget)
            .clip(CampusRadius.ChipShape)
            .clickable(
                onClickLabel = "Selecionar matriz curricular",
                onClick = onClick
            )
            .semantics {
                role = Role.Button
                contentDescription = "Selecionar curso e matriz curricular. Atual: $compactLabel"
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            modifier = Modifier.height(height),
            shape = CampusRadius.ChipShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = compactLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun CollapseArrowIconButton(
    isCollapsed: Boolean,
    size: Dp,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .defaultMinSize(
                minWidth = CampusLimits.MinTouchTarget,
                minHeight = CampusLimits.MinTouchTarget
            )
            .clip(CircleShape)
            .clickable(
                onClickLabel = if (isCollapsed) "Expandir cabeçalho da grade" else "Recolher cabeçalho da grade",
                onClick = onClick
            )
            .semantics {
                role = Role.Button
                contentDescription = if (isCollapsed) {
                    "Expandir cabeçalho e controles da grade dinâmica"
                } else {
                    "Recolher controles para ampliar espaço da grade dinâmica"
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(size),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isCollapsed) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
internal fun DynamicGridFeedbackBanner(
    state: DynamicGridFeedbackState,
    isDark: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    @Suppress("UNUSED_VARIABLE")
    val unusedDark = isDark
    val priority = if (state.isBlockedWarning) {
        CampusBannerPriority.WARNING
    } else {
        CampusBannerPriority.INFO
    }
    val title = if (state.isBlockedWarning) "Pré-requisito pendente" else "Atualização"

    CampusBannerHost(
        banners = listOf(
            CampusBannerItem(
                id = "dynamic_grid_feedback",
                priority = priority,
                title = title,
                message = state.message,
                dismissible = true
            )
        ),
        onDismiss = { onDismiss() },
        modifier = modifier
    )
}
