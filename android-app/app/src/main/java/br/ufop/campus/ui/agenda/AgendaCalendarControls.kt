package br.ufop.campus.ui.agenda

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.DayPillItem
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums

@Composable
internal fun MonthAndWeekSelectorRow(
    monthYearLabel: String,
    isCalendarExpanded: Boolean,
    showTodayButton: Boolean,
    reduceMotion: Boolean,
    largeTouchTargets: Boolean,
    onToggleCalendar: () -> Unit,
    onJumpToToday: () -> Unit
) {
    val toggleInteractionSource = remember { MutableInteractionSource() }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isCalendarExpanded) 180f else 0f,
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "MonthSelectorChevronRotation"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .minimumInteractiveComponentSize()
                .defaultMinSize(minHeight = if (largeTouchTargets) 52.dp else 48.dp)
                .semantics(mergeDescendants = true) {
                    heading()
                    stateDescription = if (isCalendarExpanded) "Expandido" else "Recolhido"
                }
                .clickable(
                    interactionSource = toggleInteractionSource,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = if (isCalendarExpanded) "Recolher calendário mensal" else "Expandir calendário mensal",
                    onClick = onToggleCalendar
                )
                .padding(
                    horizontal = 2.dp,
                    vertical = if (largeTouchTargets) 10.dp else 6.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = monthYearLabel,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = if (isCalendarExpanded) campusAccentTextColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = chevronRotation }
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        AnimatedVisibility(
            visible = showTodayButton,
            enter = if (reduceMotion) EnterTransition.None else fadeIn() + scaleIn(),
            exit = if (reduceMotion) ExitTransition.None else fadeOut() + scaleOut()
        ) {
            TodayFloatingPill(
                largeTouchTargets = largeTouchTargets,
                onClick = onJumpToToday
            )
        }
    }
}

/** Atalho compacto "Hoje" para voltar ao dia atual com um toque. */
@Composable
private fun TodayFloatingPill(
    largeTouchTargets: Boolean,
    onClick: () -> Unit
) {
    val accent = campusAccentTextColor()
    val highContrast = LocalCampusAccessibility.current.settings.highContrastMode
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = if (largeTouchTargets) 50.dp else 34.dp)
            .clip(CampusRadius.ControlShape)
            .clickable(
                role = Role.Button,
                onClickLabel = "Ir para o dia de hoje",
                onClick = onClick
            ),
        shape = CampusRadius.ControlShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = accent,
        border = if (highContrast) campusCardBorder(1.5.dp) else null
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (largeTouchTargets) 14.dp else 10.dp,
                vertical = if (largeTouchTargets) 12.dp else 6.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Today,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "Hoje",
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private fun fullWeekdayNameFromShort(dayShort: String): String = when (dayShort.trim().uppercase()) {
    "DOM" -> "Domingo"
    "SEG" -> "Segunda-feira"
    "TER" -> "Terça-feira"
    "QUA" -> "Quarta-feira"
    "QUI" -> "Quinta-feira"
    "SEX" -> "Sexta-feira"
    "SÁB", "SAB" -> "Sábado"
    else -> dayShort
}

@Composable
internal fun WeekDayPillsRow(
    days: List<DayPillItem>,
    selectedIsoDate: String,
    isDark: Boolean,
    largeTouchTargets: Boolean,
    daysWithEvents: Set<String> = emptySet(),
    onSelectDay: (String) -> Unit
) {
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val accentText = campusAccentTextColor()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        days.forEach { day ->
            val isSelected = day.isoDate == selectedIsoDate
            val hasEvents = day.isoDate in daysWithEvents
            val interactionSource = remember(day.isoDate) { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue = when {
                    reduceMotion -> 1f
                    isPressed -> 0.92f
                    else -> 1f
                },
                animationSpec = CampusMotion.pressSpring(reduceMotion),
                label = "WeekDayPillPressScale"
            )
            val circleColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Transparent
                },
                animationSpec = CampusMotion.fastTween(reduceMotion),
                label = "WeekDayCircleBg"
            )
            val dayNumberColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                animationSpec = CampusMotion.fastTween(reduceMotion),
                label = "WeekDayNumberFg"
            )
            val weekdayColor by animateColorAsState(
                targetValue = if (isSelected) {
                    accentText
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = CampusMotion.fastTween(reduceMotion),
                label = "WeekDayLabelFg"
            )
            val dotColor by animateColorAsState(
                targetValue = when {
                    isSelected && hasEvents -> MaterialTheme.colorScheme.primary
                    hasEvents -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDark) 0.55f else 0.45f)
                    else -> Color.Transparent
                },
                animationSpec = CampusMotion.fastTween(reduceMotion),
                label = "WeekDayEventDot"
            )
            val fullDayName = fullWeekdayNameFromShort(day.dayShort)
            val circleSize = if (largeTouchTargets) 42.dp else 38.dp

            Column(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .defaultMinSize(minHeight = if (largeTouchTargets) 68.dp else 60.dp)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .clip(CampusRadius.ControlShape)
                    .semantics(mergeDescendants = true) {
                        selected = isSelected
                        role = Role.Tab
                        contentDescription = "$fullDayName, dia ${day.dayNumber}" +
                            (if (hasEvents) ", com atividades" else "") +
                            if (isSelected) ", selecionado" else ""
                    }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(bounded = true),
                        onClick = { onSelectDay(day.isoDate) }
                    )
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = day.dayShort,
                    style = MaterialTheme.typography.labelSmall,
                    color = weekdayColor,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(circleSize)
                        .clip(CircleShape)
                        .background(circleColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = day.dayNumber.toString(),
                        style = MaterialTheme.typography.titleSmall.tabularNums(),
                        color = dayNumberColor,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}
