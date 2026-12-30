package br.ufop.campus.ui.planner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.planner.PlannerItemStatus
import br.ufop.campus.core.planner.PlannerLegendHighlight
import br.ufop.campus.core.planner.PlannerOccupiedEntry
import br.ufop.campus.core.planner.PlannerScenario
import br.ufop.campus.core.planner.PlannerTimeSlotDef
import br.ufop.campus.core.planner.PlannerTurnoFilter
import br.ufop.campus.core.planner.SemesterPlannerEngine
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.theme.DarkDepartmentBlueText
import br.ufop.campus.ui.theme.DarkStatusAbsentRed
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.DepartmentMathBlue
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums

private sealed interface GridColumnSegment {
    val spanRows: Int

    data class Conflict(
        val day: String,
        val time: String,
        val entries: List<PlannerOccupiedEntry>
    ) : GridColumnSegment {
        override val spanRows: Int = 1
    }

    data class Occupied(
        val entry: PlannerOccupiedEntry,
        val startTime: String,
        val endTime: String,
        override val spanRows: Int
    ) : GridColumnSegment

    data class Blocked(
        val day: String,
        val time: String
    ) : GridColumnSegment {
        override val spanRows: Int = 1
    }

    data class Empty(
        val day: String,
        val time: String
    ) : GridColumnSegment {
        override val spanRows: Int = 1
    }
}

internal fun plannerEnrolledColor(isDark: Boolean): Color =
    if (isDark) DarkDepartmentBlueText else DepartmentMathBlue

internal fun plannerPlannedColor(isDark: Boolean): Color =
    if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen

internal fun plannerConflictColor(isDark: Boolean): Color =
    if (isDark) DarkStatusAbsentRed else StatusAbsentRed

@Composable
internal fun SemesterPlannerGridPane(
    scenario: PlannerScenario,
    occupancy: Map<String, List<PlannerOccupiedEntry>>,
    turnoFilter: PlannerTurnoFilter,
    onSelectTurno: (PlannerTurnoFilter) -> Unit,
    highlightLegend: PlannerLegendHighlight?,
    combinationsCount: Int,
    currentCombinationIndex: Int,
    onStepCombination: (Int) -> Unit,
    isLandscapePane: Boolean,
    onClickOccupied: (code: String, turmaId: String) -> Unit,
    onClickConflict: (day: String, time: String) -> Unit,
    onClickEmptyCell: (day: String, time: String) -> Unit,
    onToggleBlockSlot: (day: String, time: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalCampusThemeController.current.isDark
    val visibleSlots = remember(turnoFilter) { SemesterPlannerEngine.visibleSlots(turnoFilter) }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
    ) {
        // Barra de turno (dropdown) + stepper de combinações sem conflito com mesma altura e largura equilibrada
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
        ) {
            TurnoDropdownPill(
                selectedTurno = turnoFilter,
                onSelectTurno = onSelectTurno,
                modifier = Modifier.weight(1f)
            )

            CombinationStepper(
                combinationsCount = combinationsCount,
                currentIndex = currentCombinationIndex,
                compact = !isLandscapePane,
                onPrevious = { onStepCombination(-1) },
                onNext = { onStepCombination(1) },
                modifier = Modifier.weight(1f)
            )
        }

        // Grade semanal Seg–Sex com mesclagem automática de blocos consecutivos
        CampusSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                horizontal = if (isLandscapePane) 10.dp else 8.dp,
                vertical = 10.dp
            )
        ) {
            val timeColumnWidth = if (isLandscapePane) 44.dp else 38.dp
            val rowHeight = 48.dp
            val rowGap = 4.dp
            val colGap = 4.dp

            // Cabeçalho de dias (Hora | Seg | Ter | Qua | Qui | Sex)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(colGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hora",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(timeColumnWidth)
                )
                SemesterPlannerEngine.DAYS.forEach { day ->
                    Text(
                        text = day.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val segmentsByDay = remember(visibleSlots, occupancy, scenario.blockedSlots) {
                SemesterPlannerEngine.DAYS.associate { day ->
                    day.key to buildDaySegments(
                        dayKey = day.key,
                        visibleSlots = visibleSlots,
                        occupancy = occupancy,
                        blockedSlots = scenario.blockedSlots
                    )
                }
            }

            // Corpo rolável com colunas sincronizadas por altura fixa de slot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(colGap),
                verticalAlignment = Alignment.Top
            ) {
                // Coluna 0: horários
                Column(
                    modifier = Modifier.width(timeColumnWidth),
                    verticalArrangement = Arrangement.spacedBy(rowGap)
                ) {
                    visibleSlots.forEach { slot ->
                        val isTurnoBoundary = turnoFilter == PlannerTurnoFilter.ALL &&
                            (slot.time == "13:30" || slot.time == "19:00")
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = slot.time,
                                style = MaterialTheme.typography.labelSmall.tabularNums().copy(
                                    fontSize = 10.sp
                                ),
                                fontWeight = if (isTurnoBoundary) FontWeight.Bold else FontWeight.Normal,
                                color = if (isTurnoBoundary) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    }
                }

                // Colunas 1..5: Seg..Sex
                SemesterPlannerEngine.DAYS.forEach { day ->
                    val segments = segmentsByDay[day.key].orEmpty()
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(rowGap)
                    ) {
                        segments.forEach { seg ->
                            val blockHeight: Dp = (rowHeight * seg.spanRows) + (rowGap * (seg.spanRows - 1))
                            when (seg) {
                                is GridColumnSegment.Conflict -> {
                                    val dimmed = highlightLegend != null &&
                                        highlightLegend != PlannerLegendHighlight.CONFLICT
                                    ConflictGridCell(
                                        segment = seg,
                                        height = blockHeight,
                                        dimmed = dimmed,
                                        isDark = isDark,
                                        onClick = { onClickConflict(seg.day, seg.time) }
                                    )
                                }

                                is GridColumnSegment.Occupied -> {
                                    val isEnrolled = seg.entry.item.status == PlannerItemStatus.ENROLLED
                                    val dimmed = when (highlightLegend) {
                                        PlannerLegendHighlight.ENROLLED -> !isEnrolled
                                        PlannerLegendHighlight.PLANNED -> isEnrolled
                                        PlannerLegendHighlight.CONFLICT -> true
                                        null -> false
                                    }
                                    OccupiedGridCell(
                                        segment = seg,
                                        height = blockHeight,
                                        dimmed = dimmed,
                                        isDark = isDark,
                                        isLandscapePane = isLandscapePane,
                                        onClick = {
                                            onClickOccupied(seg.entry.item.code, seg.entry.item.turmaId)
                                        }
                                    )
                                }

                                is GridColumnSegment.Blocked -> {
                                    BlockedGridCell(
                                        day = seg.day,
                                        time = seg.time,
                                        height = blockHeight,
                                        onRelease = { onToggleBlockSlot(seg.day, seg.time) }
                                    )
                                }

                                is GridColumnSegment.Empty -> {
                                    EmptyGridCell(
                                        day = seg.day,
                                        time = seg.time,
                                        height = blockHeight,
                                        onClick = { onClickEmptyCell(seg.day, seg.time) },
                                        onLongPress = { onToggleBlockSlot(seg.day, seg.time) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Toque em um horário vazio para filtrar turmas livres · Pressione e segure para bloquear",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun buildDaySegments(
    dayKey: String,
    visibleSlots: List<PlannerTimeSlotDef>,
    occupancy: Map<String, List<PlannerOccupiedEntry>>,
    blockedSlots: Set<String>
): List<GridColumnSegment> {
    val segments = mutableListOf<GridColumnSegment>()
    var idx = 0
    while (idx < visibleSlots.size) {
        val slot = visibleSlots[idx]
        val key = "${dayKey}_${slot.time}"
        val entries = occupancy[key].orEmpty()

        if (entries.size > 1) {
            segments.add(GridColumnSegment.Conflict(day = dayKey, time = slot.time, entries = entries))
            idx += 1
            continue
        }

        if (entries.size == 1) {
            val item = entries.first()
            var span = 1
            while (idx + span < visibleSlots.size) {
                val nextSlot = visibleSlots[idx + span]
                val nextEntries = occupancy["${dayKey}_${nextSlot.time}"].orEmpty()
                if (nextEntries.size == 1 &&
                    nextEntries.first().item.code.equals(item.item.code, ignoreCase = true) &&
                    nextEntries.first().item.turmaId.equals(item.item.turmaId, ignoreCase = true)
                ) {
                    span += 1
                } else {
                    break
                }
            }
            val endSlot = visibleSlots[idx + span - 1]
            segments.add(
                GridColumnSegment.Occupied(
                    entry = item,
                    startTime = slot.time,
                    endTime = endSlot.end,
                    spanRows = span
                )
            )
            idx += span
            continue
        }

        if (key in blockedSlots) {
            segments.add(GridColumnSegment.Blocked(day = dayKey, time = slot.time))
        } else {
            segments.add(GridColumnSegment.Empty(day = dayKey, time = slot.time))
        }
        idx += 1
    }
    return segments
}

private val GRID_TOOLBAR_PILL_HEIGHT = 40.dp

@Composable
private fun TurnoDropdownPill(
    selectedTurno: PlannerTurnoFilter,
    onSelectTurno: (PlannerTurnoFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val minTouch = campusTouchTargetSize()
    var expanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .heightIn(min = minTouch)
            .minimumInteractiveComponentSize()
            .clip(CampusRadius.ControlShape)
            .clickable(role = Role.Button, onClick = { expanded = true })
            .semantics {
                contentDescription = "Filtrar turno da grade, atual ${selectedTurno.label}"
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CampusRadius.ControlShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = campusCardBorder() ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(GRID_TOOLBAR_PILL_HEIGHT)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Turno: ${selectedTurno.label}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            border = campusCardBorder()
        ) {
            PlannerTurnoFilter.entries.forEach { turno ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = turno.label,
                            fontWeight = if (turno == selectedTurno) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        onSelectTurno(turno)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun CombinationStepper(
    combinationsCount: Int,
    currentIndex: Int,
    compact: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val minTouch = campusTouchTargetSize()
    val label = when {
        combinationsCount <= 0 -> "0 comb."
        compact -> "${if (currentIndex >= 0) currentIndex + 1 else "–"}/$combinationsCount"
        else -> "Comb. ${if (currentIndex >= 0) currentIndex + 1 else "–"}/$combinationsCount"
    }

    Box(
        modifier = modifier.heightIn(min = minTouch),
        contentAlignment = Alignment.Center
    ) {
        // Fundo visual compacto da pílula (40.dp) sem inflar altura visual,
        // mantendo os alvos táteis das setas < e > >= 48.dp (ou 56.dp em alvos grandes).
        Surface(
            shape = CampusRadius.ControlShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = campusCardBorder() ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(GRID_TOOLBAR_PILL_HEIGHT)
        ) {}

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minTouch),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .defaultMinSize(minWidth = minTouch, minHeight = minTouch)
                    .clip(CampusRadius.ChipShape)
                    .clickable(
                        enabled = combinationsCount > 0,
                        role = Role.Button,
                        onClick = onPrevious
                    )
                    .semantics { contentDescription = "Combinação anterior" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (combinationsCount > 0) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    }
                )
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.tabularNums(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .defaultMinSize(minWidth = minTouch, minHeight = minTouch)
                    .clip(CampusRadius.ChipShape)
                    .clickable(
                        enabled = combinationsCount > 0,
                        role = Role.Button,
                        onClick = onNext
                    )
                    .semantics { contentDescription = "Próxima combinação" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (combinationsCount > 0) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    }
                )
            }
        }
    }
}

@Composable
private fun OccupiedGridCell(
    segment: GridColumnSegment.Occupied,
    height: Dp,
    dimmed: Boolean,
    isDark: Boolean,
    isLandscapePane: Boolean,
    onClick: () -> Unit
) {
    val isEnrolled = segment.entry.item.status == PlannerItemStatus.ENROLLED
    val accent = if (isEnrolled) plannerEnrolledColor(isDark) else plannerPlannedColor(isDark)
    val bgColor = accent.copy(alpha = if (isDark) 0.16f else 0.10f)
    val borderColor = accent.copy(alpha = if (isDark) 0.78f else 0.65f)
    val shape = RoundedCornerShape(10.dp)

    val statusText = if (isEnrolled) "matriculada" else "inclusão planejada"
    Surface(
        onClick = onClick,
        shape = shape,
        color = bgColor,
        border = BorderStroke(1.3.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (dimmed) 0.28f else 1f)
            .semantics {
                contentDescription = "${segment.entry.item.code} turma ${segment.entry.turma.displayLabel}, $statusText, ${segment.startTime} às ${segment.endTime}"
            }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            val useStackedTimeRange = !isLandscapePane || maxWidth < 78.dp
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = segment.entry.item.code,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (isLandscapePane) 11.sp else 10.sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val secondLine = if (segment.spanRows > 1 && isLandscapePane && segment.entry.turma.shortBuilding.isNotBlank()) {
                    "${segment.entry.turma.displayLabel} · ${segment.entry.turma.shortBuilding}"
                } else {
                    segment.entry.turma.displayLabel
                }
                Text(
                    text = secondLine,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (segment.spanRows > 1) {
                    if (useStackedTimeRange) {
                        Text(
                            text = "${segment.startTime}–\n${segment.endTime}",
                            style = MaterialTheme.typography.labelSmall.tabularNums().copy(
                                fontSize = 8.5.sp,
                                lineHeight = 9.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            softWrap = false
                        )
                    } else {
                        Text(
                            text = "${segment.startTime}–${segment.endTime}",
                            style = MaterialTheme.typography.labelSmall.tabularNums().copy(
                                fontSize = 8.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConflictGridCell(
    segment: GridColumnSegment.Conflict,
    height: Dp,
    dimmed: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val conflictColor = plannerConflictColor(isDark)
    val first = segment.entries.getOrNull(0)?.item?.code.orEmpty()
    val second = segment.entries.getOrNull(1)?.item?.code.orEmpty()

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = conflictColor.copy(alpha = if (isDark) 0.24f else 0.15f),
        border = BorderStroke(1.4.dp, conflictColor),
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (dimmed) 0.28f else 1f)
            .semantics {
                contentDescription = "Conflito entre $first e $second em ${SemesterPlannerEngine.dayLabel(segment.day)} às ${segment.time}"
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = first,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                fontWeight = FontWeight.ExtraBold,
                color = conflictColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "× $second",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                fontWeight = FontWeight.Bold,
                color = conflictColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BlockedGridCell(
    day: String,
    time: String,
    height: Dp,
    onRelease: () -> Unit
) {
    val label = if (time == "12:00") "Almoço" else "Bloq."
    Surface(
        onClick = onRelease,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                contentDescription = "Horário bloqueado em ${SemesterPlannerEngine.dayLabel(day)} às $time. Toque para liberar."
            }
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EmptyGridCell(
    day: String,
    time: String,
    height: Dp,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                shape = shape
            )
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Buscar turmas livres em ${SemesterPlannerEngine.dayLabel(day)} às $time",
                onLongClickLabel = "Bloquear horário ${SemesterPlannerEngine.dayLabel(day)} às $time",
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            )
            .semantics {
                contentDescription = "Horário livre em ${SemesterPlannerEngine.dayLabel(day)} às $time. Toque para buscar turmas ou pressione e segure para bloquear."
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "+",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        )
    }
}
