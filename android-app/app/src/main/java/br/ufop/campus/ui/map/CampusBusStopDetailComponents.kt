package br.ufop.campus.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.transit.BusDeparture
import br.ufop.campus.core.transit.BusDirectionSchedule
import br.ufop.campus.core.transit.NextBusLookup
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.DarkStatusAbsentRed
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums

@Composable
internal fun BusDirectionSelectorCard(
    directions: List<BusDirectionSchedule>,
    activeIndex: Int,
    isDark: Boolean,
    onSelectIndex: (Int) -> Unit
) {
    val active = directions.getOrNull(activeIndex) ?: return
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
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SENTIDO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = active.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (directions.size == 2) {
                    val nextIndex = if (activeIndex == 0) 1 else 0
                    BusCompactPill(
                        label = "Inverter",
                        icon = Icons.Outlined.SwapHoriz,
                        isSelected = false,
                        isDark = isDark,
                        onClick = { onSelectIndex(nextIndex) }
                    )
                }
            }

            if (directions.size > 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    directions.forEachIndexed { idx, dir ->
                        BusCompactPill(
                            label = dir.label,
                            isSelected = idx == activeIndex,
                            isDark = isDark,
                            onClick = { onSelectIndex(idx) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun NextBusHighlightCard(
    lookup: NextBusLookup,
    stopName: String,
    isDark: Boolean
) {
    val displayTime = if (lookup.offsetMinutes > 0) {
        "~${lookup.adjustedTime}"
    } else {
        lookup.adjustedTime
    }
    val countdownLabel = if (lookup.isTomorrow) {
        "Amanhã"
    } else {
        formatCountdownPtBr(lookup.minutesUntil)
    }

    val highContrast = LocalCampusAccessibility.current.settings.highContrastMode
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.78f else 0.88f),
        border = if (highContrast) {
            campusCardBorder(1.5.dp)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.35f else 0.22f))
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CampusSpacing.Lg, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "PRÓXIMO HORÁRIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                )
                Text(
                    text = stopName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val extraNote = buildDepartureNoteCallout(lookup.departure)
                if (extraNote != null) {
                    Text(
                        text = extraNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = displayTime,
                    style = MaterialTheme.typography.headlineSmall.tabularNums(),
                    fontWeight = FontWeight.Bold,
                    color = campusAccentTextColor()
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = countdownLabel,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
internal fun BusDepartureGridCell(
    departure: BusDeparture,
    displayTime: String,
    isNext: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val hasNote = !departure.note.isNullOrBlank()
    val hasDetail = hasNote || departure.inTransit
    val highContrast = LocalCampusAccessibility.current.settings.highContrastMode
    val accentText = campusAccentTextColor()
    val transitColor = accessibleTextColor(
        baseColor = if (isDark) DarkStatusAbsentRed else StatusAbsentRed,
        isDarkSurface = isDark,
        surfaceColor = MaterialTheme.colorScheme.surface
    )

    val containerColor = when {
        isNext -> MaterialTheme.colorScheme.primary
        departure.inTransit -> transitColor.copy(alpha = 0.14f)
        hasNote -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when {
        isNext -> MaterialTheme.colorScheme.onPrimary
        departure.inTransit -> transitColor
        hasNote -> accentText
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        isNext && highContrast -> BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
        isNext -> null
        departure.inTransit -> BorderStroke(1.dp, transitColor.copy(alpha = 0.45f))
        hasNote -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.48f else 0.35f))
        else -> campusCardBorder()
    }

    val cellModifier = modifier
        .minimumInteractiveComponentSize()
        .clip(CampusRadius.ControlShape)
        .let { base ->
            if (hasDetail) {
                base.clickable(role = Role.Button, onClick = onClick)
            } else {
                base
            }
        }
        .semantics {
            val detailDesc = buildDepartureNoteCallout(departure)
            contentDescription = buildString {
                append(displayTime)
                if (isNext) append(", próximo horário")
                if (detailDesc != null) append(", $detailDesc")
            }
        }

    Surface(
        modifier = cellModifier.defaultMinSize(minHeight = 42.dp),
        shape = CampusRadius.ControlShape,
        color = containerColor,
        border = border
    ) {
        Box(
            modifier = Modifier.padding(horizontal = CampusSpacing.Xs, vertical = CampusSpacing.Sm),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (hasNote) "$displayTime*" else displayTime,
                style = MaterialTheme.typography.bodyMedium.tabularNums(),
                fontWeight = if (isNext || departure.inTransit || hasNote) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun BusNoticesAndLegendCard(
    hasInTransit: Boolean,
    noteLegendItems: List<Pair<List<String>, String>>,
    lineNotices: List<String>,
    isDark: Boolean
) {
    val transitColor = accessibleTextColor(
        baseColor = if (isDark) DarkStatusAbsentRed else StatusAbsentRed,
        isDarkSurface = isDark,
        surfaceColor = MaterialTheme.colorScheme.surface
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Observações e legenda",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (hasInTransit) {
                Text(
                    text = "• Horários destacados em vermelho são previstos em trânsito (sujeitos a atrasos).",
                    style = MaterialTheme.typography.bodySmall,
                    color = transitColor
                )
            }
            noteLegendItems.forEach { (times, note) ->
                Text(
                    text = "• * ${times.joinToString(", ")}: $note",
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            lineNotices.forEach { notice ->
                Text(
                    text = "• $notice",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun BusCompactPill(
    label: String,
    isSelected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null
) {
    val a11y = LocalCampusAccessibility.current.settings
    val visualHeight = if (a11y.largeTouchTargets) 48.dp else 34.dp
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.94f else 1f)
    }
    val contentColor = if (isSelected) {
        campusAccentTextColor()
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CampusRadius.ControlShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                role = Role.Button
                selected = isSelected
                contentDescription = label
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.heightIn(min = visualHeight),
            shape = CampusRadius.ControlShape,
            color = containerColor,
            border = if (isSelected) {
                BorderStroke(if (a11y.highContrastMode) 2.dp else 1.5.dp, MaterialTheme.colorScheme.primary)
            } else {
                campusCardBorder()
            }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = CampusSpacing.Md, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (leadingContent != null) {
                    leadingContent()
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
