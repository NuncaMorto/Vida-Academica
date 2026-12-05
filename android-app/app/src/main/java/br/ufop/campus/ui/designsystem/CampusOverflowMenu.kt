package br.ufop.campus.ui.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import br.ufop.campus.ui.theme.DarkStatusAbsentRed
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed

data class CampusOverflowAction(
    val id: String,
    val label: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val isDestructive: Boolean = false,
    val contentDescription: String = label,
    val onClick: () -> Unit
)

/**
 * Divide ações de barra de ferramentas respeitando o teto de ações visíveis (`maxVisible`).
 * Retorna `(visíveis, overflow)`.
 */
fun <T> partitionToolbarActions(
    actions: List<T>,
    maxVisible: Int = CampusLimits.MaxVisibleToolbarActions
): Pair<List<T>, List<T>> {
    val safeLimit = maxVisible.coerceAtLeast(0)
    if (actions.size <= safeLimit) {
        return actions to emptyList()
    }
    return actions.take(safeLimit) to actions.drop(safeLimit)
}

/**
 * Botão `⋯` padronizado (`>= 48.dp`) com menu suspenso acessível para ações secundárias.
 */
@Composable
fun CampusOverflowMenu(
    actions: List<CampusOverflowAction>,
    modifier: Modifier = Modifier,
    contentDescription: String = "Mais opções"
) {
    if (actions.isEmpty()) return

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
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = CampusRadius.CardShape,
            containerColor = MaterialTheme.colorScheme.surface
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
