package br.ufop.campus.ui.map

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.transit.BusDaySchedule
import br.ufop.campus.core.transit.BusDayType
import br.ufop.campus.core.transit.BusDirectionSchedule
import br.ufop.campus.core.transit.BusLine
import br.ufop.campus.core.transit.NextBusLookup
import br.ufop.campus.core.transit.UfopBusScheduleCatalog
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums

internal fun resolveInitialBusDirectionIndex(
    line: BusLine,
    dayType: BusDayType,
    nowMinutes: Int,
    preferredDirectionId: String? = null
): Int {
    val directions = line.daySchedule(dayType).directions
    if (directions.isEmpty()) return 0
    if (!preferredDirectionId.isNullOrBlank()) {
        val preferredIdx = directions.indexOfFirst { it.id == preferredDirectionId }
        if (preferredIdx >= 0) return preferredIdx
    }
    val previewDirectionId = UfopBusScheduleCatalog.findLinePreviewNextDeparture(
        line = line,
        dayType = dayType,
        nowMinutes = nowMinutes
    )?.first?.id
    if (!previewDirectionId.isNullOrBlank()) {
        val previewIdx = directions.indexOfFirst { it.id == previewDirectionId }
        if (previewIdx >= 0) return previewIdx
    }
    return 0
}

@Composable
internal fun BusLineDetailView(
    line: BusLine,
    isFavorite: Boolean,
    selectedDayType: BusDayType,
    initialDirectionId: String? = null,
    nowMinutes: Int,
    isDark: Boolean,
    onDayTypeSelect: (BusDayType) -> Unit,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenOfficialSource: () -> Unit,
    onDismiss: () -> Unit
) {
    val initialEntryDayType = remember(line.id) { selectedDayType }
    val starAmber = if (isDark) DarkStatusCancelledAmber else Color(0xFFB37400)
    var selectedDirectionIndex by remember(line.id, selectedDayType) {
        val preferredId = if (selectedDayType == initialEntryDayType) initialDirectionId else null
        mutableIntStateOf(
            resolveInitialBusDirectionIndex(
                line = line,
                dayType = selectedDayType,
                nowMinutes = nowMinutes,
                preferredDirectionId = preferredId
            )
        )
    }
    val daySchedule: BusDaySchedule = remember(line, selectedDayType) {
        line.daySchedule(selectedDayType)
    }
    val safeDirectionIndex = if (daySchedule.directions.isEmpty()) {
        0
    } else {
        selectedDirectionIndex.coerceIn(0, daySchedule.directions.lastIndex)
    }
    val activeDirection: BusDirectionSchedule? = daySchedule.directions.getOrNull(safeDirectionIndex)

    var selectedStopId by remember(line.id, selectedDayType, safeDirectionIndex) {
        mutableStateOf(activeDirection?.stops?.firstOrNull()?.id)
    }
    val selectedStop = activeDirection?.stops?.firstOrNull { it.id == selectedStopId }
        ?: activeDirection?.stops?.firstOrNull()
    val offsetMinutes = selectedStop?.offsetMinutes ?: 0

    var inspectedNote by remember(line.id, selectedDayType, safeDirectionIndex, offsetMinutes) {
        mutableStateOf<Pair<String, String>?>(null)
    }

    val nextLookup: NextBusLookup? = remember(activeDirection, nowMinutes, offsetMinutes) {
        activeDirection?.let {
            UfopBusScheduleCatalog.findNextDeparture(
                departures = it.departures,
                nowMinutes = nowMinutes,
                offsetMinutes = offsetMinutes
            )
        }
    }

    val departureRows = remember(activeDirection) {
        activeDirection?.departures?.chunked(4).orEmpty()
    }

    val noteLegendItems = remember(activeDirection, offsetMinutes) {
        if (activeDirection == null) {
            emptyList()
        } else {
            val grouped = LinkedHashMap<String, MutableList<String>>()
            for (dep in activeDirection.departures) {
                val cleanNote = dep.note?.trim().orEmpty()
                if (cleanNote.isNotEmpty()) {
                    val displayTime = formatDepartureDisplayTime(dep.time, offsetMinutes)
                    grouped.getOrPut(cleanNote) { mutableListOf() }.add(displayTime)
                }
            }
            grouped.entries.map { (note, times) -> times to note }
        }
    }
    val hasInTransitDepartures = remember(activeDirection) {
        activeDirection?.departures?.any { it.inTransit } == true
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CampusSpacing.Md, vertical = CampusSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Voltar para lista de linhas"
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Linha ${line.code} · ${line.operatorName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = line.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                    tint = if (isFavorite) {
                        starAmber
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (line.sourceUrl.isNotBlank()) {
                IconButton(
                    onClick = onOpenOfficialSource,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = "Abrir página oficial da linha"
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Fechar"
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
            contentPadding = PaddingValues(horizontal = CampusSpacing.Xl, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            item(key = "day_selector") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BusDayType.entries.forEach { dayType ->
                        BusCompactPill(
                            label = dayType.label,
                            isSelected = selectedDayType == dayType,
                            isDark = isDark,
                            onClick = { onDayTypeSelect(dayType) }
                        )
                    }
                }
            }

            if (!daySchedule.available || activeDirection == null) {
                item(key = "unavailable_notice") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CampusRadius.CardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = campusCardBorder()
                    ) {
                        Text(
                            text = daySchedule.unavailableNotice
                                ?: "Não há horários disponíveis para ${selectedDayType.label}.",
                            modifier = Modifier.padding(CampusSpacing.Lg),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                item(key = "direction_selector") {
                    BusDirectionSelectorCard(
                        directions = daySchedule.directions,
                        activeIndex = safeDirectionIndex,
                        isDark = isDark,
                        onSelectIndex = { selectedDirectionIndex = it }
                    )
                }

                if (activeDirection.stops.isNotEmpty()) {
                    item(key = "stop_selector") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Seu ponto",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (offsetMinutes > 0) {
                                    Text(
                                        text = "+$offsetMinutes min estimados",
                                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                activeDirection.stops.forEach { stop ->
                                    val stopLabel = if (stop.offsetMinutes == 0) {
                                        stop.name
                                    } else {
                                        "${stop.name} (+${stop.offsetMinutes} min)"
                                    }
                                    BusCompactPill(
                                        label = stopLabel,
                                        isSelected = stop.id == selectedStop?.id,
                                        isDark = isDark,
                                        onClick = { selectedStopId = stop.id }
                                    )
                                }
                            }
                        }
                    }
                }

                if (nextLookup != null) {
                    item(key = "next_bus_card") {
                        NextBusHighlightCard(
                            lookup = nextLookup,
                            stopName = selectedStop?.name ?: activeDirection.origin,
                            isDark = isDark
                        )
                    }
                }

                if (offsetMinutes > 0) {
                    item(key = "estimate_banner") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = CampusRadius.ControlShape,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            border = campusCardBorder()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = CampusSpacing.Md, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(16.dp)
                                )
                                Text(
                                    text = "Horários com (~) são estimativas para este ponto (+$offsetMinutes min após a saída do terminal) e podem variar com o trânsito.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                item(key = "grid_title") {
                    Text(
                        text = if (offsetMinutes > 0) {
                            "Passagens estimadas (${activeDirection.departures.size})"
                        } else {
                            "Partidas do terminal (${activeDirection.departures.size})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                itemsIndexed(
                    items = departureRows,
                    key = { rowIdx, row ->
                        "row_${safeDirectionIndex}_${rowIdx}_${row.firstOrNull()?.time.orEmpty()}"
                    }
                ) { _, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                    ) {
                        for (col in 0 until 4) {
                            val dep = row.getOrNull(col)
                            if (dep == null) {
                                Spacer(modifier = Modifier.weight(1f))
                            } else {
                                val displayTime = formatDepartureDisplayTime(dep.time, offsetMinutes)
                                val isNext = nextLookup != null &&
                                    !nextLookup.isTomorrow &&
                                    nextLookup.departure == dep
                                BusDepartureGridCell(
                                    departure = dep,
                                    displayTime = displayTime,
                                    isNext = isNext,
                                    isDark = isDark,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val noteMsg = buildDepartureNoteCallout(dep)
                                        if (noteMsg != null) {
                                            inspectedNote = displayTime to noteMsg
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                if (inspectedNote != null) {
                    val (timeLabel, noteText) = inspectedNote!!
                    item(key = "inspected_note") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            border = campusCardBorder()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = CampusSpacing.Md, top = 6.dp, bottom = 6.dp, end = CampusSpacing.Xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                            ) {
                                Text(
                                    text = "$timeLabel · $noteText",
                                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { inspectedNote = null },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Fechar observação",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (hasInTransitDepartures || noteLegendItems.isNotEmpty() || line.notices.isNotEmpty()) {
                item(key = "notices_and_legend") {
                    BusNoticesAndLegendCard(
                        hasInTransit = hasInTransitDepartures,
                        noteLegendItems = noteLegendItems,
                        lineNotices = line.notices,
                        isDark = isDark
                    )
                }
            }
        }
    }
}
