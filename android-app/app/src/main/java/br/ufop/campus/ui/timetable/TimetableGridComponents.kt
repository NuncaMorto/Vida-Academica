package br.ufop.campus.ui.timetable

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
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
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.parseHexColor
import br.ufop.campus.ui.theme.tabularNums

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

    val timeLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.50f else 0.45f)
    val rowVerticalPad = if (isReducedMode) 3.dp else 4.dp

    // Matriz da Grade (Opção A): superfície limpa com linhas horizontais estruturais sutis de horário,
    // sem caixas cinzas em horários livres.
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
                .padding(gridPadding)
        ) {
            if (fitAllDaysInWidth) {
                // Header row (HORA + SEG..SEX)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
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
                                    campusAccentTextColor()
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Bandas (linhas horizontais sutis de horário + faixas vazias colapsadas)
                displayBands.forEach { band ->
                    when (band) {
                        is TimetableGridBand.CollapsedEmptyGap -> {
                            HorizontalDivider(
                                color = timeLineColor,
                                thickness = 0.75.dp
                            )
                            Box(modifier = Modifier.padding(vertical = 6.dp)) {
                                CollapsedAfternoonGapBar(
                                    gap = band,
                                    isDark = isDark,
                                    minTouchTarget = if (largeTouchTargets) 56.dp else 40.dp,
                                    onExpand = onToggleGapExpanded
                                )
                            }
                        }
                        is TimetableGridBand.SlotRow -> {
                            val row = band.row
                            HorizontalDivider(
                                color = timeLineColor,
                                thickness = 0.75.dp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = rowVerticalPad),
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
                                            style = MaterialTheme.typography.labelSmall.tabularNums().copy(
                                                fontSize = if (compactFiveDayFit) 10.sp else 11.sp,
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
                                                style = MaterialTheme.typography.labelSmall.tabularNums().copy(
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
                                            val cellKey = buildTimetableCellSelectionKey(
                                                dayOfWeek = dayNumber,
                                                rowStartTime = row.startTime,
                                                cell = cell
                                            )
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
                                            Spacer(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(cellRowHeight)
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
                                color = campusAccentTextColor()
                            )
                        }
                    }
                }
            } else {
                // Layout rolável horizontalmente (quando há sábado em retrato)
                val slotRows = displayBands.filterIsInstance<TimetableGridBand.SlotRow>().map { it.row }
                val hairlineModifier = Modifier.drawBehind {
                    drawLine(
                        color = timeLineColor,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = 0.75.dp.toPx()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(colSpacing)
                ) {
                    Column(
                        modifier = Modifier.width(timeColWidth)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp)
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
                                    .then(hairlineModifier)
                                    .padding(vertical = rowVerticalPad)
                                    .height(cellRowHeight),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Column {
                                    Text(
                                        text = row.startTime,
                                        style = MaterialTheme.typography.labelLarge.tabularNums(),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = row.endTime,
                                        style = MaterialTheme.typography.bodySmall.tabularNums(),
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
                            val isSelectedDay = selectedCellKey?.startsWith("${dayNumber}_") == true
                            Column(
                                modifier = Modifier.width(portraitDayColWidth)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp)
                                        .height(headerRowHeight)
                                        .semantics { contentDescription = fullDayName },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dayShort,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = if (isReducedMode) 11.sp else 12.sp
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelectedDay) {
                                            campusAccentTextColor()
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1
                                    )
                                }
                                slotRows.forEach { row ->
                                    val cell = row.cellsByDay[dayNumber]
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(hairlineModifier)
                                            .padding(vertical = rowVerticalPad)
                                    ) {
                                        if (cell != null) {
                                            val cellKey = buildTimetableCellSelectionKey(
                                                dayOfWeek = dayNumber,
                                                rowStartTime = row.startTime,
                                                cell = cell
                                            )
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
                                            Spacer(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(cellRowHeight)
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
}

@Composable
private fun CollapsedAfternoonGapBar(
    gap: TimetableGridBand.CollapsedEmptyGap,
    isDark: Boolean,
    minTouchTarget: Dp,
    onExpand: () -> Unit
) {
    val actionColor = campusAccentTextColor()
    Surface(
        onClick = onExpand,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minTouchTarget),
        shape = CampusRadius.ControlShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.45f),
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
internal fun SelectedTimetableInspectorCard(
    detailInfo: SelectedTimetableCellDetail,
    isDark: Boolean,
    minTouchTarget: Dp,
    onOpenDetailsDialog: () -> Unit,
    canOpenCourse: Boolean = true,
    actionLabel: String = "Abrir matéria",
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null
) {
    val a11y = LocalCampusAccessibility.current.settings
    val accentColor = remember(detailInfo.cell.colorHex) { parseHexColor(detailInfo.cell.colorHex) }
    val themeAccent = campusAccentTextColor()
    val canOpenInMap = onOpenLocationInMap != null && !detailInfo.isEad && detailInfo.fullLocation.isNotBlank()
    val scheduleText = detailInfo.scheduleDaysSummary.ifBlank {
        "${detailInfo.dayFullName} · ${detailInfo.startTime}–${detailInfo.endTime}"
    }
    val metaParts = buildList {
        if (detailInfo.fullLocation.isNotBlank()) add(detailInfo.fullLocation)
        if (detailInfo.professor.isNotBlank()) add(detailInfo.professor)
        if (detailInfo.currentAbsences != null && detailInfo.maxAbsences != null) {
            add("${detailInfo.currentAbsences} de ${detailInfo.maxAbsences} faltas")
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && canOpenCourse && !a11y.reduceMotion) 0.975f else 1f,
        animationSpec = CampusMotion.pressSpring(a11y.reduceMotion),
        label = "SelectedTimetableInspectorPressScale"
    )

    Surface(
        onClick = onOpenDetailsDialog,
        enabled = canOpenCourse,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .semantics {
                if (canOpenCourse) {
                    onClick(label = actionLabel, action = null)
                }
            },
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (detailInfo.cell.code.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = detailInfo.cell.code.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 0.5.sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = detailInfo.cell.courseName,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        lineHeight = 20.sp
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = scheduleText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (canOpenInMap) {
                val mapButtonVisualSize = if (minTouchTarget > 48.dp) 44.dp else 40.dp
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
                        .minimumInteractiveComponentSize()
                        .size(mapButtonVisualSize),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.85f else 0.78f),
                    border = if (a11y.highContrastMode) {
                        campusCardBorder(1.5.dp)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = "Ver sala no mapa",
                            tint = themeAccent,
                            modifier = Modifier.size(19.dp)
                        )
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
    val themeAccent = campusAccentTextColor()
    val canOpenInMap = onOpenLocationInMap != null &&
        !detailInfo.isEad &&
        detailInfo.fullLocation.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CampusRadius.CardShape,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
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
                        shape = CampusRadius.ControlShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.72f else 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = themeAccent,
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
                                color = themeAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = themeAccent,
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
    val cellShape = RoundedCornerShape(if (isCompactFiveDayFit) 10.dp else 12.dp)
    val containerColor by animateColorAsState(
        targetValue = accentColor.copy(
            alpha = when {
                isSelected -> if (isDark) 0.22f else 0.14f
                isPressed -> if (isDark) 0.20f else 0.13f
                else -> if (isDark) 0.14f else 0.08f
            }
        ),
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "OccupiedTimetableCellBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primary
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else -> accentColor.copy(alpha = if (isDark) 0.28f else 0.18f)
        },
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "OccupiedTimetableCellBorderColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = when {
            isSelected -> 1.5.dp
            isPressed -> 1.25.dp
            else -> 0.75.dp
        },
        animationSpec = CampusMotion.spatialSnappy(reduceMotion),
        label = "OccupiedTimetableCellBorderWidth"
    )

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
        color = containerColor,
        border = BorderStroke(width = borderWidth, color = borderColor)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Barra lateral de 3.dp na cor do departamento/matéria (Opção A)
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )

            if (isCompactFiveDayFit) {
                val shortCode = cell.code.ifBlank { cell.courseName.take(8) }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 3.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = shortCode,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 11.5.sp,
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
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else if (isReducedMode) {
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
