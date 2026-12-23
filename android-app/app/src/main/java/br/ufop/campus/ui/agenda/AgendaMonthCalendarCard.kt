package br.ufop.campus.ui.agenda

import androidx.compose.animation.animateColorAsState
import br.ufop.campus.ui.designsystem.CampusMotion
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.DayActivityIndicator
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.CommitmentNeutralGray
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.parseHexColor
import br.ufop.campus.ui.theme.tabularNums
import java.time.LocalDate
import java.time.YearMonth

private data class PrecomputedCalendarCell(
    val dayNumber: Int,
    val isoDate: String,
    val isToday: Boolean,
    val indicator: DayActivityIndicator?
)

private data class PrecomputedCalendarMonthGrid(
    val halfStartMonth: Int,
    val weeks: List<List<PrecomputedCalendarCell?>>
)

@Composable
internal fun ExpandableSemesterCalendarCard(
    displayedYearMonth: YearMonth,
    selectedIsoDate: String,
    monthIndicators: Map<Int, DayActivityIndicator>,
    reduceMotion: Boolean,
    largeTouchTargets: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (YearMonth) -> Unit,
    onSelectDay: (String) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    val today = rememberCurrentLocalDate()
    val density = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val needsScrollFallback = density.fontScale >= 1.3f
    val maxExpandedCardHeightDp = (screenHeightDp * 0.72f).coerceAtLeast(480f).dp
    val selectedBg = MaterialTheme.colorScheme.primaryContainer
    val selectedText = MaterialTheme.colorScheme.onPrimaryContainer

    val precomputedGrid = remember(displayedYearMonth, monthIndicators, today) {
        val halfStart = if (displayedYearMonth.monthValue in 1..6) 1 else 7
        val firstDayOfMonth = displayedYearMonth.atDay(1)
        val leadingEmpty = firstDayOfMonth.dayOfWeek.value % 7
        val daysInMonth = displayedYearMonth.lengthOfMonth()
        val totalWeeks = ((leadingEmpty + daysInMonth + 6) / 7).coerceAtLeast(1)
        val weeks = List(totalWeeks) { weekIdx ->
            List(7) { colIdx ->
                val cellIndex = weekIdx * 7 + colIdx
                val dayNumber = cellIndex - leadingEmpty + 1
                if (dayNumber !in 1..daysInMonth) {
                    null
                } else {
                    val cellDate = displayedYearMonth.atDay(dayNumber)
                    PrecomputedCalendarCell(
                        dayNumber = dayNumber,
                        isoDate = cellDate.toString(),
                        isToday = cellDate == today,
                        indicator = monthIndicators[dayNumber]
                    )
                }
            }
        }
        PrecomputedCalendarMonthGrid(
            halfStartMonth = halfStart,
            weeks = weeks
        )
    }

    val weekLettersWithFullNames = remember {
        listOf(
            "D" to "Domingo",
            "S" to "Segunda-feira",
            "T" to "Terça-feira",
            "Q" to "Quarta-feira",
            "Q" to "Quinta-feira",
            "S" to "Sexta-feira",
            "S" to "Sábado"
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { paneTitle = "Calendário mensal" }
            .then(
                if (focusRequester != null) {
                    Modifier
                        .focusRequester(focusRequester)
                        .focusable()
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(CampusCardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(6.dp),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (needsScrollFallback) {
                        Modifier
                            .heightIn(max = maxExpandedCardHeightDp)
                            .verticalScroll(rememberScrollState())
                    } else {
                        Modifier
                    }
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Navegação < Mês Ano > (alvos >= 48.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPreviousMonth,
                    modifier = Modifier
                        .size(if (largeTouchTargets) 56.dp else 48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "Mês anterior",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Text(
                    text = formatYearMonthTitle(displayedYearMonth),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )

                IconButton(
                    onClick = onNextMonth,
                    modifier = Modifier
                        .size(if (largeTouchTargets) 56.dp else 48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Próximo mês",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Pílulas 6/6 do semestre: Jan..Jun (meses 1..6) ou Jul..Dez (meses 7..12),
            // sempre preservando o ano atualmente exibido (displayedYearMonth.year).
            val halfStartMonth = precomputedGrid.halfStartMonth
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (monthValue in halfStartMonth until halfStartMonth + 6) {
                    val isCurrentMonth = monthValue == displayedYearMonth.monthValue
                    val pillBg by animateColorAsState(
                        targetValue = if (isCurrentMonth) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                        },
                        animationSpec = CampusMotion.fastTween(reduceMotion),
                        label = "SemesterMonthPillBg"
                    )

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = if (largeTouchTargets) 56.dp else 48.dp)
                            .clip(RoundedCornerShape(CampusPillRadius))
                            .clickable(role = Role.Button) {
                                onSelectMonth(YearMonth.of(displayedYearMonth.year, monthValue))
                            },
                        shape = RoundedCornerShape(CampusPillRadius),
                        color = pillBg,
                        border = campusCardBorder(if (isCurrentMonth) 1.5.dp else 1.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = shortMonthPt(monthValue),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCurrentMonth) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (isCurrentMonth) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Cabeçalho dos dias da semana, domingo primeiro (D S T Q Q S S) com descrição TalkBack completa
            Row(modifier = Modifier.fillMaxWidth()) {
                weekLettersWithFullNames.forEach { (letter, fullName) ->
                    Text(
                        text = letter,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = fullName }
                    )
                }
            }

            // Grade pré-computada de 7 colunas do mês com indicadores coloridos por dia
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                precomputedGrid.weeks.forEach { weekCells ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekCells.forEach { cell ->
                            if (cell == null) {
                                Spacer(modifier = Modifier.weight(1f))
                            } else {
                                CalendarDayCell(
                                    dayNumber = cell.dayNumber,
                                    isSelected = cell.isoDate == selectedIsoDate,
                                    isToday = cell.isToday,
                                    indicator = cell.indicator,
                                    selectedBg = selectedBg,
                                    selectedText = selectedText,
                                    reduceMotion = reduceMotion,
                                    largeTouchTargets = largeTouchTargets,
                                    onClick = { onSelectDay(cell.isoDate) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    isSelected: Boolean,
    isToday: Boolean,
    indicator: DayActivityIndicator?,
    selectedBg: Color,
    selectedText: Color,
    reduceMotion: Boolean,
    largeTouchTargets: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cellBg by animateColorAsState(
        targetValue = if (isSelected) selectedBg else Color.Transparent,
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "CalendarDayBg"
    )
    val cellTextColor = when {
        isSelected -> selectedText
        isToday -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    val dotColors = buildList {
        if (indicator != null) {
            indicator.colorsHex.forEach { hex ->
                add(parseHexColor(hex))
            }
            if (isEmpty()) {
                if (indicator.hasClasses || indicator.hasAssessments) {
                    add(MaterialTheme.colorScheme.primary)
                }
                if (indicator.hasCommitments) {
                    add(CommitmentNeutralGray)
                }
            }
        }
    }.take(3)

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = if (largeTouchTargets) 56.dp else 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .semantics(mergeDescendants = true) {
                selected = isSelected
                contentDescription = buildString {
                    append("Dia $dayNumber")
                    if (isToday) append(", hoje")
                    if (isSelected) append(", selecionado")
                    if (indicator?.hasClasses == true) append(", tem aulas")
                    if (indicator?.hasAssessments == true) append(", tem avaliações")
                    if (indicator?.hasCommitments == true) append(", tem compromissos")
                }
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 32.dp, minHeight = 32.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(cellBg)
                .then(
                    if (isToday && !isSelected) {
                        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(999.dp))
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = dayNumber.toString(),
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = cellTextColor,
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Pontos/barras indicadoras abaixo do número do dia
        Row(
            modifier = Modifier.heightIn(min = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            dotColors.forEach { dotColor ->
                Box(
                    modifier = Modifier
                        .size(if (indicator?.hasAssessments == true && dotColors.size == 1) 6.dp else 4.5.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

private fun shortMonthPt(month: Int): String = when (month) {
    1 -> "Jan"
    2 -> "Fev"
    3 -> "Mar"
    4 -> "Abr"
    5 -> "Mai"
    6 -> "Jun"
    7 -> "Jul"
    8 -> "Ago"
    9 -> "Set"
    10 -> "Out"
    11 -> "Nov"
    12 -> "Dez"
    else -> "Mês"
}

internal fun formatYearMonthTitle(yearMonth: YearMonth): String {
    val monthName = when (yearMonth.monthValue) {
        1 -> "Janeiro"
        2 -> "Fevereiro"
        3 -> "Março"
        4 -> "Abril"
        5 -> "Maio"
        6 -> "Junho"
        7 -> "Julho"
        8 -> "Agosto"
        9 -> "Setembro"
        10 -> "Outubro"
        11 -> "Novembro"
        12 -> "Dezembro"
        else -> "Mês"
    }
    return "$monthName ${yearMonth.year}"
}
