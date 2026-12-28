package br.ufop.campus.ui.timetable

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.ffi.DepartmentColorOption
import br.ufop.campus.core.ffi.TimetableCell
import br.ufop.campus.core.ffi.TimetableRow
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.parseHexColor

@Composable
internal fun TimetableWeeklyGrid(
    displayDays: List<Pair<Int, String>>,
    displayBands: List<TimetableGridBand>,
    isReducedMode: Boolean,
    largeTouchTargets: Boolean,
    isLandscape: Boolean,
    isDark: Boolean,
    horizontalGridScrollState: ScrollState,
    selectedCellKey: String? = null,
    hasExpandableGap: Boolean = false,
    isGapExpanded: Boolean = false,
    onToggleGapExpanded: () -> Unit = {},
    onCellClick: (cell: TimetableCell, dayOfWeek: Int, startTime: String, endTime: String) -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    val fitAllDaysInWidth = isLandscape || displayDays.size <= 5
    val compactFiveDayFit = !isLandscape && displayDays.size <= 5
    val rowSpacing = if (isReducedMode) 4.dp else 6.dp
    val colSpacing = if (compactFiveDayFit || isReducedMode) 3.dp else 8.dp
    val gridPadding = if (compactFiveDayFit || isReducedMode) 6.dp else 12.dp
    val headerRowHeight = scaledTimetableMetric(
        base = if (isReducedMode || compactFiveDayFit) 26.dp else HEADER_ROW_HEIGHT,
        fontScale = fontScale,
        maxScale = 1.35f
    )
    val baseCellRowHeight = when {
        isReducedMode -> if (largeTouchTargets) 56.dp else REDUCED_CELL_ROW_HEIGHT
        compactFiveDayFit -> if (largeTouchTargets) 74.dp else 64.dp
        else -> if (largeTouchTargets) 84.dp else CELL_ROW_HEIGHT
    }
    val cellRowHeight = scaledTimetableMetric(base = baseCellRowHeight, fontScale = fontScale, maxScale = 1.4f)
    val timeColWidth = scaledTimetableMetric(
        base = when {
            compactFiveDayFit -> 35.dp
            isReducedMode -> REDUCED_TIME_COLUMN_WIDTH
            else -> TIME_COLUMN_WIDTH
        },
        fontScale = fontScale,
        maxScale = 1.25f
    )
    val portraitDayColWidth = scaledTimetableMetric(
        base = if (isReducedMode) 82.dp else 112.dp,
        fontScale = fontScale,
        maxScale = 1.4f
    )

    // Matriz da Grade: em 5 dias (SEG..SEX) ou Paisagem distribui igualmente sem cortar QUA; com Sáb em Retrato permite rolagem suave
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isReducedMode) 18.dp else CampusCardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(gridPadding),
            verticalArrangement = Arrangement.spacedBy(rowSpacing)
        ) {
            if (fitAllDaysInWidth) {
                // Header row (HORA + SEG..SEX)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(colSpacing),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(timeColWidth)
                            .height(headerRowHeight),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (!compactFiveDayFit) {
                            Text(
                                text = if (isReducedMode) "HORA" else "HORÁRIO",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    displayDays.forEach { (dayNumber, dayShort) ->
                        val fullDayName = fullDayNamePt(dayNumber)
                        val isSelectedDay = selectedCellKey?.startsWith("${dayNumber}_") == true
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(headerRowHeight)
                                .semantics { contentDescription = fullDayName },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dayShort,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = if (compactFiveDayFit || isReducedMode) 11.sp else 12.sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = if (isSelectedDay) {
                                    accessibleTextColor(MaterialTheme.colorScheme.primary, isDark)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Bandas (linhas de horário + faixas vazias colapsadas)
                displayBands.forEach { band ->
                    when (band) {
                        is TimetableGridBand.CollapsedEmptyGap -> {
                            CollapsedAfternoonGapBar(
                                gap = band,
                                isDark = isDark,
                                minTouchTarget = if (largeTouchTargets) 56.dp else 40.dp,
                                onExpand = onToggleGapExpanded
                            )
                        }
                        is TimetableGridBand.SlotRow -> {
                            val row = band.row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(colSpacing),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(timeColWidth)
                                        .height(cellRowHeight),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Column(verticalArrangement = Arrangement.Center) {
                                        Text(
                                            text = row.startTime,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = if (compactFiveDayFit) 9.5.sp else 11.sp,
                                                lineHeight = 12.sp
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        if (!compactFiveDayFit) {
                                            Text(
                                                text = row.endTime,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.5.sp,
                                                    lineHeight = 13.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                displayDays.forEach { (dayNumber, _) ->
                                    val cell = row.cellsByDay[dayNumber]
                                    val fullDayName = fullDayNamePt(dayNumber)
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (cell != null) {
                                            val cellKey = "${dayNumber}_${row.startTime}_${cell.slotId.ifBlank { cell.courseId }}"
                                            OccupiedTimetableCellCard(
                                                cell = cell,
                                                dayFullName = fullDayName,
                                                startTime = row.startTime,
                                                endTime = row.endTime,
                                                cellHeight = cellRowHeight,
                                                isReducedMode = isReducedMode,
                                                isCompactFiveDayFit = compactFiveDayFit,
                                                isSelected = selectedCellKey == cellKey,
                                                isDark = isDark,
                                                onClick = {
                                                    onCellClick(cell, dayNumber, row.startTime, row.endTime)
                                                }
                                            )
                                        } else {
                                            EmptyTimetableCellCard(
                                                cellHeight = cellRowHeight,
                                                isReducedMode = isReducedMode || compactFiveDayFit
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (hasExpandableGap && isGapExpanded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onToggleGapExpanded,
                            modifier = Modifier.defaultMinSize(minHeight = if (largeTouchTargets) 56.dp else 40.dp)
                        ) {
                            Text(
                                text = "Recolher horários vagos",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = accessibleTextColor(MaterialTheme.colorScheme.primary, isDark)
                            )
                        }
                    }
                }
            } else {
                // Layout rolável horizontalmente (quando há sábado em retrato)
                val slotRows = displayBands.filterIsInstance<TimetableGridBand.SlotRow>().map { it.row }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(colSpacing)
                ) {
                    Column(
                        modifier = Modifier.width(timeColWidth),
                        verticalArrangement = Arrangement.spacedBy(rowSpacing)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(headerRowHeight),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = if (isReducedMode) "HORA" else "HORÁRIO",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        slotRows.forEach { row ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(cellRowHeight),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Column {
                                    Text(
                                        text = row.startTime,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = row.endTime,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(horizontalGridScrollState),
                        horizontalArrangement = Arrangement.spacedBy(colSpacing)
                    ) {
                        displayDays.forEach { (dayNumber, dayShort) ->
                            val fullDayName = fullDayNamePt(dayNumber)
                            Column(
                                modifier = Modifier.width(portraitDayColWidth),
                                verticalArrangement = Arrangement.spacedBy(rowSpacing)
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(headerRowHeight)
                                        .semantics { contentDescription = fullDayName },
                                    shape = RoundedCornerShape(if (isReducedMode) 8.dp else 12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = dayShort,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = if (isReducedMode) 11.sp else 12.sp
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                                slotRows.forEach { row ->
                                    val cell = row.cellsByDay[dayNumber]
                                    if (cell != null) {
                                        val cellKey = "${dayNumber}_${row.startTime}_${cell.slotId.ifBlank { cell.courseId }}"
                                        OccupiedTimetableCellCard(
                                            cell = cell,
                                            dayFullName = fullDayName,
                                            startTime = row.startTime,
                                            endTime = row.endTime,
                                            cellHeight = cellRowHeight,
                                            isReducedMode = isReducedMode,
                                            isCompactFiveDayFit = false,
                                            isSelected = selectedCellKey == cellKey,
                                            isDark = isDark,
                                            onClick = {
                                                onCellClick(cell, dayNumber, row.startTime, row.endTime)
                                            }
                                        )
                                    } else {
                                        EmptyTimetableCellCard(
                                            cellHeight = cellRowHeight,
                                            isReducedMode = isReducedMode
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsedAfternoonGapBar(
    gap: TimetableGridBand.CollapsedEmptyGap,
    isDark: Boolean,
    minTouchTarget: Dp,
    onExpand: () -> Unit
) {
    val actionColor = accessibleTextColor(MaterialTheme.colorScheme.primary, isDark)
    Surface(
        onClick = onExpand,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minTouchTarget),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.7f else 0.65f),
        border = campusCardBorder(1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${gap.startTime} – ${gap.endTime} · ${gap.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Expandir",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = actionColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun TimetableSelectedBelowHintPill(
    courseCode: String,
    isDark: Boolean,
    minTouchTarget: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentText = accessibleTextColor(MaterialTheme.colorScheme.primary, isDark)
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.92f else 0.95f),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.45f else 0.25f)
        ),
        shadowElevation = campusCardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = if (minTouchTarget > 48.dp) 12.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            val prefix = if (courseCode.isNotBlank()) "$courseCode selecionada" else "Aula selecionada"
            Text(
                text = "$prefix · Deslize para sala e mapa",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else accentText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Rolar para ver aula selecionada",
                tint = if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else accentText,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun SelectedTimetableInspectorCard(
    detailInfo: SelectedTimetableCellDetail,
    isDark: Boolean,
    minTouchTarget: Dp,
    onOpenDetailsDialog: () -> Unit,
    canOpenCourse: Boolean = true,
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null
) {
    val accentColor = remember(detailInfo.cell.colorHex) { parseHexColor(detailInfo.cell.colorHex) }
    val readableAccent = remember(accentColor, isDark) { accessibleTextColor(accentColor, isDark) }
    val canOpenInMap = onOpenLocationInMap != null && !detailInfo.isEad && detailInfo.fullLocation.isNotBlank()

    Surface(
        onClick = onOpenDetailsDialog,
        enabled = canOpenCourse,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CampusCardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.25.dp, accentColor.copy(alpha = if (isDark) 0.55f else 0.45f)),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (detailInfo.cell.code.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accentColor.copy(alpha = if (isDark) 0.22f else 0.14f)
                        ) {
                            Text(
                                text = detailInfo.cell.code,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = readableAccent,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = detailInfo.scheduleDaysSummary.ifBlank {
                            "${detailInfo.dayFullName} · ${detailInfo.startTime}–${detailInfo.endTime}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (canOpenInMap) {
                    Spacer(modifier = Modifier.width(8.dp))
                    CompositionLocalProvider(
                        LocalMinimumInteractiveComponentSize provides if (minTouchTarget > 48.dp) minTouchTarget else Dp.Unspecified
                    ) {
                        Surface(
                            onClick = {
                                onOpenLocationInMap?.invoke(
                                    MapMeetingFocusRequest(
                                        courseCode = detailInfo.cell.code,
                                        section = detailInfo.section,
                                        weekday = detailInfo.dayOfWeek,
                                        startTime = detailInfo.startTime,
                                        fallbackBuildingRaw = detailInfo.rawLocationForMap
                                    )
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = accentColor.copy(alpha = if (isDark) 0.22f else 0.13f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = if (isDark) 0.42f else 0.26f))
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = 10.dp,
                                    vertical = if (minTouchTarget > 48.dp) 8.dp else 5.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = "Ver sala no mapa",
                                    tint = readableAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Mapa",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = readableAccent,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = detailInfo.cell.courseName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

            val metaParts = buildList {
                if (detailInfo.fullLocation.isNotBlank()) add(detailInfo.fullLocation)
                if (detailInfo.currentAbsences != null && detailInfo.maxAbsences != null) {
                    add("${detailInfo.currentAbsences} de ${detailInfo.maxAbsences} faltas")
                }
            }
            if (metaParts.isNotEmpty() || canOpenCourse) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    if (canOpenCourse) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Abrir matéria",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimetableDepartmentLegend(
    legend: List<DepartmentColorOption>,
    semester: String,
    isReducedMode: Boolean
) {
    // Legenda de departamentos sempre visível (inclusive no modo compacto/reduzido)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            legend.forEach { dept: DepartmentColorOption ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(parseHexColor(dept.colorHex))
                    )
                    Text(
                        text = dept.name,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = if (isReducedMode) 11.sp else 12.sp
                        ),
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = "Semestre $semester",
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = if (isReducedMode) 11.sp else 12.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun TimetableCellDetailDialog(
    detailInfo: SelectedTimetableCellDetail,
    isDark: Boolean,
    minTouchTarget: Dp,
    onDismiss: () -> Unit,
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null
) {
    // IHC-05: Diálogo de detalhes completos ao tocar em uma célula ocupada da grade
    val accentColor = parseHexColor(detailInfo.cell.colorHex)
    val readableAccent = accessibleTextColor(accentColor, isDark)
    val canOpenInMap = onOpenLocationInMap != null &&
        !detailInfo.isEad &&
        detailInfo.fullLocation.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = buildString {
                            append(detailInfo.cell.departmentName.ifBlank { "UFOP" })
                            if (detailInfo.cell.code.isNotBlank()) {
                                append(" · ${detailInfo.cell.code}")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = readableAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = detailInfo.cell.courseName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${detailInfo.dayFullName} · ${detailInfo.startTime} às ${detailInfo.endTime}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (canOpenInMap) {
                    Surface(
                        onClick = {
                            onOpenLocationInMap?.invoke(
                                MapMeetingFocusRequest(
                                    courseCode = detailInfo.cell.code,
                                    section = detailInfo.section,
                                    weekday = detailInfo.dayOfWeek,
                                    startTime = detailInfo.startTime,
                                    fallbackBuildingRaw = detailInfo.rawLocationForMap
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = minTouchTarget),
                        shape = RoundedCornerShape(12.dp),
                        color = accentColor.copy(alpha = if (isDark) 0.14f else 0.08f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = readableAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Local: ${detailInfo.fullLocation}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Ver no mapa",
                                style = MaterialTheme.typography.labelMedium,
                                color = readableAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = readableAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Local: ${detailInfo.fullLocation}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (detailInfo.professor.isNotBlank()) {
                    Text(
                        text = "Professor(a): ${detailInfo.professor}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = minTouchTarget)
            ) {
                Text(
                    text = "Fechar",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}

@Composable
private fun OccupiedTimetableCellCard(
    cell: TimetableCell,
    dayFullName: String,
    startTime: String,
    endTime: String,
    cellHeight: Dp,
    isReducedMode: Boolean,
    isCompactFiveDayFit: Boolean = false,
    isSelected: Boolean = false,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val accentColor = remember(cell.colorHex) { parseHexColor(cell.colorHex) }
    val readableAccent = remember(accentColor, isDark) { accessibleTextColor(accentColor, isDark) }
    val cleanLocation = remember(cell.shortLocation) { formatTimetableShortLocation(cell.shortLocation) }
    val compactLocation = remember(cell.shortLocation) { formatTimetableCompactCellLocation(cell.shortLocation) }
    val classCountBadge = remember(startTime, endTime) {
        if (startTime.isNotBlank() && endTime.isNotBlank()) {
            formatBlockClassCountBadge(startTime, endTime)
        } else {
            null
        }
    }
    val cellDescription = remember(cell, dayFullName, startTime, endTime, cleanLocation) {
        buildString {
            append(cell.courseName)
            if (cell.code.isNotBlank()) append(", código ${cell.code}")
            append(", $dayFullName, $startTime às $endTime")
            append(", local $cleanLocation")
            append(". Toque para ver detalhes")
        }
    }

    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.97f else 1f,
        animationSpec = CampusMotion.pressSpring(reduceMotion),
        label = "OccupiedTimetableCellPressScale"
    )
    val cellShape = RoundedCornerShape(if (isReducedMode || isCompactFiveDayFit) 12.dp else 14.dp)

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .height(cellHeight)
            .graphicsLayer {
                val scale = pressScaleState.value
                scaleX = scale
                scaleY = scale
            }
            .semantics(mergeDescendants = true) {
                contentDescription = cellDescription
                role = Role.Button
            },
        shape = cellShape,
        color = accentColor.copy(
            alpha = when {
                isSelected -> if (isDark) 0.28f else 0.18f
                isPressed -> if (isDark) 0.25f else 0.18f
                else -> if (isDark) 0.18f else 0.12f
            }
        ),
        border = BorderStroke(
            width = when {
                isSelected -> 2.dp
                isPressed -> 1.5.dp
                else -> 1.dp
            },
            color = accentColor.copy(
                alpha = when {
                    isSelected -> 0.95f
                    isPressed -> 0.82f
                    isDark -> 0.56f
                    else -> 0.42f
                }
            )
        )
    ) {
        if (isCompactFiveDayFit) {
            val shortCode = cell.code.ifBlank { cell.courseName.take(8) }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = shortCode,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        lineHeight = 11.sp,
                        letterSpacing = (-0.2).sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = readableAccent,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = compactLocation,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.8.sp,
                        lineHeight = 10.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                // Barra lateral na cor padronizada do departamento
                Box(
                    modifier = Modifier
                        .width(if (isReducedMode) 4.dp else 5.dp)
                        .fillMaxHeight()
                        .background(accentColor)
                )

                if (isReducedMode) {
                    val shortCode = cell.code.ifBlank { cell.courseName.take(10) }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = shortCode,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 13.sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = compactLocation,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                lineHeight = 12.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = cell.courseName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = compactLocation,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (classCountBadge != null) {
                                Text(
                                    text = classCountBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = readableAccent,
                                    maxLines = 1,
                                    softWrap = false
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
private fun EmptyTimetableCellCard(
    cellHeight: Dp,
    isReducedMode: Boolean = false
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(cellHeight),
        shape = RoundedCornerShape(if (isReducedMode) 10.dp else 14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.32f),
        border = campusCardBorder(1.dp)
    ) {}
}
