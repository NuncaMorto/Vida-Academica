package br.ufop.campus.ui.disciplines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.UfopBuildingOption
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.theme.LocalCampusRepository
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder

@Composable
internal fun DetailScheduleSlotEditorFields(
    draft: ScheduleSlotDraft,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    chipMinHeight: Dp,
    onDraftChange: (ScheduleSlotDraft) -> Unit,
    ufopBuildings: List<UfopBuildingOption>? = null,
    allowMultiDay: Boolean = true,
    allowMultiBlock: Boolean = true
) {
    val localRepository = LocalCampusRepository.current
    val themeAccent = campusAccentTextColor()
    val density = LocalDensity.current

    val resolvedBuildings = remember(ufopBuildings, localRepository) {
        val base = (ufopBuildings ?: localRepository?.listUfopBuildings())
            .orEmpty()
            .ifEmpty { DEFAULT_UFOP_BUILDINGS }
        if (base.any { isEadBuildingLabel(it.shortName) }) {
            base
        } else {
            base + UfopBuildingOption(
                id = "ufop_ead",
                campusId = "ead",
                campusName = "EAD",
                shortName = "Ensino a Distância (EAD)",
                fullName = "Ensino a Distância (AVA / Moodle / Remoto)"
            )
        }
    }

    val matchedBuilding = remember(resolvedBuildings, draft.building) {
        resolvedBuildings.find {
            it.shortName.equals(draft.building.trim(), ignoreCase = true) ||
                it.fullName.equals(draft.building.trim(), ignoreCase = true)
        }
    }

    val campusOptions = listOf("Todos", "Ouro Preto", "Mariana", "João Monlevade", "EAD")
    var selectedCampusFilter by remember {
        mutableStateOf(matchedBuilding?.campusName?.takeIf { it in campusOptions } ?: "Todos")
    }
    var campusMenuExpanded by remember { mutableStateOf(false) }
    var campusAnchorWidthPx by remember { mutableIntStateOf(0) }
    var buildingMenuExpanded by remember { mutableStateOf(false) }
    var buildingAnchorWidthPx by remember { mutableIntStateOf(0) }

    val applySelectedBuilding: (UfopBuildingOption) -> Unit = { chosen ->
        val nextRoom = when {
            isEadBuildingLabel(chosen.shortName) && draft.room.isBlank() -> "Online"
            !isEadBuildingLabel(chosen.shortName) && draft.room == "Online" -> ""
            else -> draft.room
        }
        onDraftChange(draft.copy(building = chosen.shortName, room = nextRoom))
    }

    val filteredBuildings = remember(resolvedBuildings, selectedCampusFilter) {
        if (selectedCampusFilter == "Todos") {
            resolvedBuildings
        } else {
            resolvedBuildings.filter { it.campusName.equals(selectedCampusFilter, ignoreCase = true) }
        }
    }

    val activeDays = remember(draft.selectedDays, draft.dayOfWeek) {
        draft.selectedDays.ifEmpty { setOf(draft.dayOfWeek) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Dia(s) da semana
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (allowMultiDay) "Dias da semana" else "Dia da semana",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WEEK_DAY_OPTIONS.forEach { (dayNum, label) ->
                    val isSelected = if (allowMultiDay) dayNum in activeDays else draft.dayOfWeek == dayNum
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            if (allowMultiDay) {
                                val nextDays = if (dayNum in activeDays) {
                                    if (activeDays.size > 1) activeDays - dayNum else activeDays
                                } else {
                                    activeDays + dayNum
                                }
                                onDraftChange(
                                    draft.copy(
                                        dayOfWeek = nextDays.min(),
                                        selectedDays = nextDays
                                    )
                                )
                            } else {
                                onDraftChange(
                                    draft.copy(
                                        dayOfWeek = dayNum,
                                        selectedDays = setOf(dayNum)
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = chipMinHeight),
                        label = { Text(label) },
                        shape = CampusRadius.ControlShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = themeAccent
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f),
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        )
                    )
                }
            }
        }

        // 2. Horário flexível (Início / Término + atalhos de duração + blocos extras com intervalo)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Horário",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            TimeBlockRowEditor(
                startTime = draft.startTime,
                endTime = draft.endTime,
                themeAccent = themeAccent,
                chipMinHeight = chipMinHeight,
                onStartChange = { nextStart ->
                    val currentDuration = computeDurationMinutes(draft.startTime, draft.endTime)
                    val nextEnd = if (currentDuration != null && parseMinutesFromHHmm(nextStart) != null) {
                        computeEndTimeFromStart(nextStart, currentDuration)
                    } else {
                        draft.endTime
                    }
                    onDraftChange(draft.copy(startTime = nextStart, endTime = nextEnd))
                },
                onEndChange = { nextEnd ->
                    onDraftChange(draft.copy(endTime = nextEnd))
                },
                onSelectDuration = { minutes ->
                    val nextEnd = computeEndTimeFromStart(draft.startTime, minutes)
                    onDraftChange(draft.copy(endTime = nextEnd))
                }
            )

            draft.extraBlocks.forEachIndexed { idx, block ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.ControlShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                    border = campusCardBorder()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Bloco ${idx + 2} (após intervalo)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    val updated = draft.extraBlocks.toMutableList().apply { removeAt(idx) }
                                    onDraftChange(draft.copy(extraBlocks = updated))
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remover bloco de horário",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        TimeBlockRowEditor(
                            startTime = block.startTime,
                            endTime = block.endTime,
                            themeAccent = themeAccent,
                            chipMinHeight = chipMinHeight,
                            onStartChange = { nextStart ->
                                val currentDuration = computeDurationMinutes(block.startTime, block.endTime)
                                val nextEnd = if (currentDuration != null && parseMinutesFromHHmm(nextStart) != null) {
                                    computeEndTimeFromStart(nextStart, currentDuration)
                                } else {
                                    block.endTime
                                }
                                val updated = draft.extraBlocks.toMutableList().apply {
                                    this[idx] = block.copy(startTime = nextStart, endTime = nextEnd)
                                }
                                onDraftChange(draft.copy(extraBlocks = updated))
                            },
                            onEndChange = { nextEnd ->
                                val updated = draft.extraBlocks.toMutableList().apply {
                                    this[idx] = block.copy(endTime = nextEnd)
                                }
                                onDraftChange(draft.copy(extraBlocks = updated))
                            },
                            onSelectDuration = { minutes ->
                                val nextEnd = computeEndTimeFromStart(block.startTime, minutes)
                                val updated = draft.extraBlocks.toMutableList().apply {
                                    this[idx] = block.copy(endTime = nextEnd)
                                }
                                onDraftChange(draft.copy(extraBlocks = updated))
                            }
                        )
                    }
                }
            }

            if (allowMultiBlock) {
                TextButton(
                    onClick = {
                        val lastEnd = draft.extraBlocks.lastOrNull()?.endTime ?: draft.endTime
                        val lastEndMin = parseMinutesFromHHmm(lastEnd) ?: (9 * 60 + 40)
                        val suggestedStart = formatMinutesToHHmm(lastEndMin + 60)
                        val suggestedEnd = computeEndTimeFromStart(suggestedStart, 100)
                        onDraftChange(
                            draft.copy(
                                extraBlocks = draft.extraBlocks + ScheduleTimeBlock(
                                    startTime = suggestedStart,
                                    endTime = suggestedEnd
                                )
                            )
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = themeAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Adicionar outro horário (intervalo)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = themeAccent
                    )
                }
            }
        }

        // 3. Campus (dropdown arredondado)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Campus",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { campusMenuExpanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            campusAnchorWidthPx = coords.size.width
                        },
                    shape = CampusRadius.ControlShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = campusCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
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
                            text = selectedCampusFilter,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "Selecionar campus",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = campusMenuExpanded,
                    onDismissRequest = { campusMenuExpanded = false },
                    modifier = if (campusAnchorWidthPx > 0) {
                        Modifier.width(with(density) { campusAnchorWidthPx.toDp() })
                    } else {
                        Modifier
                    },
                    shape = CampusRadius.CardShape,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    campusOptions.forEach { campusLabel ->
                        val isSelected = selectedCampusFilter == campusLabel
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = campusLabel,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) themeAccent else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = themeAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                selectedCampusFilter = campusLabel
                                campusMenuExpanded = false
                                val matchingInCampus = if (campusLabel == "Todos") {
                                    resolvedBuildings
                                } else {
                                    resolvedBuildings.filter { it.campusName.equals(campusLabel, ignoreCase = true) }
                                }
                                if (matchingInCampus.isNotEmpty() &&
                                    matchingInCampus.none { it.shortName.equals(draft.building.trim(), ignoreCase = true) }
                                ) {
                                    applySelectedBuilding(matchingInCampus.first())
                                }
                            }
                        )
                    }
                }
            }
        }

        // 4. Prédio / Unidade (APENAS seletor dropdown arredondado — sem carrossel de chips e sem campo duplicado)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Prédio / Unidade",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { buildingMenuExpanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            buildingAnchorWidthPx = coords.size.width
                        },
                    shape = CampusRadius.ControlShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = campusCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Apartment,
                            contentDescription = null,
                            tint = themeAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = matchedBuilding?.shortName
                                    ?: draft.building.ifBlank { "Selecionar prédio ou unidade" },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            matchedBuilding?.let { b ->
                                Text(
                                    text = "${b.fullName} (${b.campusName})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "Escolher prédio",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = buildingMenuExpanded,
                    onDismissRequest = { buildingMenuExpanded = false },
                    modifier = (if (buildingAnchorWidthPx > 0) {
                        Modifier.width(with(density) { buildingAnchorWidthPx.toDp() })
                    } else {
                        Modifier
                    }).heightIn(max = 320.dp),
                    shape = CampusRadius.CardShape,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    filteredBuildings.forEach { buildingOption ->
                        val isSelected = draft.building.trim().equals(buildingOption.shortName, ignoreCase = true)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = buildingOption.shortName,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isSelected) themeAccent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${buildingOption.fullName} · ${buildingOption.campusName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = themeAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                applySelectedBuilding(buildingOption)
                                buildingMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // 5. Sala (campo digitável único)
        OutlinedTextField(
            value = draft.room,
            onValueChange = { onDraftChange(draft.copy(room = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (isEadBuildingLabel(draft.building)) "Ambiente" else "Sala") },
            placeholder = {
                Text(
                    text = if (isEadBuildingLabel(draft.building)) {
                        "AVA / Moodle (opcional)"
                    } else {
                        "Ex.: Sala 205"
                    }
                )
            },
            singleLine = true,
            shape = CampusRadius.InputShape
        )
    }
}

@Composable
private fun TimeBlockRowEditor(
    startTime: String,
    endTime: String,
    themeAccent: Color,
    chipMinHeight: Dp,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit,
    onSelectDuration: (Int) -> Unit
) {
    val activeDuration = remember(startTime, endTime) {
        computeDurationMinutes(startTime, endTime)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = startTime,
                onValueChange = onStartChange,
                modifier = Modifier.weight(1f),
                label = { Text("Início") },
                placeholder = { Text("08:00") },
                singleLine = true,
                shape = CampusRadius.InputShape
            )
            OutlinedTextField(
                value = endTime,
                onValueChange = onEndChange,
                modifier = Modifier.weight(1f),
                label = { Text("Término") },
                placeholder = { Text("09:40") },
                singleLine = true,
                shape = CampusRadius.InputShape
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DURATION_QUICK_PRESETS.forEach { (label, durationMinutes) ->
                val isSelected = activeDuration == durationMinutes
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectDuration(durationMinutes) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = chipMinHeight),
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    shape = CampusRadius.ControlShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = themeAccent
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f),
                        selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    )
                )
            }
        }
    }
}

@Composable
internal fun DetailUfopBuildingPickerDialog(
    buildings: List<UfopBuildingOption>,
    selectedBuildingShortName: String,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    onSelectBuilding: (UfopBuildingOption) -> Unit,
    onDismiss: () -> Unit
) {
    val themeAccent = campusAccentTextColor()
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(buildings, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            buildings
        } else {
            buildings.filter {
                it.shortName.contains(q, ignoreCase = true) ||
                    it.fullName.contains(q, ignoreCase = true) ||
                    it.campusName.contains(q, ignoreCase = true)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CampusRadius.CardShape,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Prédios e Unidades",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Ouro Preto · Mariana · João Monlevade",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Buscar prédio (ex.: ICEB, Escola de Minas, ICEA)...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Buscar prédio",
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    shape = CampusRadius.InputShape
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(
                        items = filtered,
                        key = { it.id }
                    ) { b ->
                        val isSelected = b.shortName.equals(selectedBuildingShortName.trim(), ignoreCase = true)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectBuilding(b) },
                            shape = CampusRadius.ControlShape,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = if (isSelected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            } else {
                                campusCardBorder()
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${b.shortName} · ${b.campusName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) themeAccent else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = b.fullName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selecionado",
                                        tint = themeAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Fechar",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}
