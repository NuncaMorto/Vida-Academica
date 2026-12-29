package br.ufop.campus.ui.map

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wc
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.map.localizeCampusMapCategory
import br.ufop.campus.core.uniffi.CampusMapSummary
import br.ufop.campus.core.uniffi.FloorLabel
import br.ufop.campus.core.uniffi.MapLayer
import br.ufop.campus.core.uniffi.PoiType
import br.ufop.campus.core.uniffi.SearchResult
import br.ufop.campus.ui.designsystem.CampusFilterBar
import br.ufop.campus.ui.designsystem.CampusLeadingIcon
import br.ufop.campus.ui.designsystem.CampusLimits
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSheetScaffold
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation

private data class MapPoiFilterChipSpec(
    val poiType: PoiType,
    val label: String,
    val icon: ImageVector
)

private data class MapPoiFilterGroup(
    val title: String,
    val items: List<MapPoiFilterChipSpec>
)

internal fun poiIconFor(poiType: PoiType): ImageVector = when (poiType) {
    PoiType.TOILET -> Icons.Outlined.Wc
    PoiType.FACULTY_OFFICE -> Icons.Outlined.Badge
    PoiType.ENTRANCE -> Icons.AutoMirrored.Outlined.Login
    PoiType.DINING -> Icons.Outlined.Restaurant
    PoiType.LIBRARY -> Icons.Outlined.LocalLibrary
    PoiType.BUS_STOP -> Icons.Outlined.DirectionsBus
    PoiType.PARKING -> Icons.Outlined.LocalParking
    PoiType.ACADEMIC -> Icons.Outlined.AccountBalance
}

private val MAP_POI_FILTER_GROUPS = listOf(
    MapPoiFilterGroup(
        title = "Serviços e espaços",
        items = listOf(
            MapPoiFilterChipSpec(PoiType.TOILET, "Banheiros", poiIconFor(PoiType.TOILET)),
            MapPoiFilterChipSpec(PoiType.DINING, "Alimentação", poiIconFor(PoiType.DINING)),
            MapPoiFilterChipSpec(PoiType.LIBRARY, "Biblioteca", poiIconFor(PoiType.LIBRARY))
        )
    ),
    MapPoiFilterGroup(
        title = "Circulação e atendimento",
        items = listOf(
            MapPoiFilterChipSpec(PoiType.BUS_STOP, "Pontos de ônibus", poiIconFor(PoiType.BUS_STOP)),
            MapPoiFilterChipSpec(PoiType.ENTRANCE, "Acessos", poiIconFor(PoiType.ENTRANCE)),
            MapPoiFilterChipSpec(PoiType.FACULTY_OFFICE, "Professores/Secretarias", poiIconFor(PoiType.FACULTY_OFFICE))
        )
    )
)

internal fun countActiveMapPoiFilters(activePoiFilter: PoiType?): Int =
    if (activePoiFilter != null) 1 else 0

internal fun formatMapFiltersChipLabel(activePoiFilter: PoiType?): String {
    val activeCount = countActiveMapPoiFilters(activePoiFilter)
    return if (activeCount > 0) "Filtros ($activeCount) ▾" else "Filtros ▾"
}

@Composable
internal fun CampusMapSearchBar(
    query: String,
    hasActiveFilters: Boolean,
    isDark: Boolean,
    onQueryChange: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
    isInteractive: Boolean = true,
    campuses: List<CampusMapSummary> = emptyList(),
    activeCampusId: String = "",
    onSelectCampus: (String) -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val a11y = LocalCampusAccessibility.current.settings
    val barHeight = if (a11y.largeTouchTargets) 54.dp else 48.dp
    var campusMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(isInteractive) {
        if (!isInteractive) {
            campusMenuExpanded = false
            focusManager.clearFocus(force = true)
        }
    }
    val activeCampus = campuses.firstOrNull { it.campusId == activeCampusId } ?: campuses.firstOrNull()
    val activeCampusShortLabel = when (activeCampus?.campusId) {
        "OP_MC" -> "Ouro Preto"
        "JM_ICEA" -> "ICEA"
        "MA_ICHS" -> "ICHS"
        "MA_ICSA" -> "ICSA"
        else -> activeCampus?.name ?: "Campus"
    }

    val accentText = campusAccentTextColor()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = barHeight),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.96f else 0.98f),
        border = when {
            isFocused -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            else -> campusCardBorder()
        },
        shadowElevation = campusCardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = barHeight)
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Buscar local ou sala...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Buscar no mapa do campus" },
                    singleLine = true,
                    interactionSource = interactionSource,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                )
            }
            if (query.isNotEmpty() || hasActiveFilters) {
                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        onClearAll()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = when {
                            query.isNotEmpty() && hasActiveFilters -> "Limpar busca e filtros"
                            hasActiveFilters -> "Limpar filtros"
                            else -> "Limpar busca"
                        },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (campuses.isNotEmpty()) {
                Box {
                    Surface(
                        onClick = {
                            if (isInteractive) {
                                campusMenuExpanded = true
                            }
                        },
                        enabled = isInteractive,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = if (a11y.highContrastMode) campusCardBorder(1.5.dp) else null
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = activeCampusShortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accentText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Filled.ArrowDropDown,
                                contentDescription = "Alternar campus",
                                tint = accentText,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = campusMenuExpanded,
                        onDismissRequest = { campusMenuExpanded = false },
                        shape = CampusRadius.CardShape,
                        containerColor = MaterialTheme.colorScheme.surface,
                        border = campusCardBorder()
                    ) {
                        campuses.forEach { campus ->
                            val isSelected = campus.campusId == activeCampusId
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = campusDisplayLabel(campus),
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    campusMenuExpanded = false
                                    onSelectCampus(campus.campusId)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CampusSelectorChipsRow(
    campuses: List<CampusMapSummary>,
    activeCampusId: String,
    isDark: Boolean,
    onSelectCampus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        campuses.forEach { campus ->
            val selectedCampus = campus.campusId == activeCampusId
            val displayLabel = campusDisplayLabel(campus)
            MapCompactPillChip(
                label = displayLabel,
                isSelected = selectedCampus,
                isDark = isDark,
                onClick = { onSelectCampus(campus.campusId) }
            )
        }
    }
}

@Composable
internal fun CampusMapFilterChipsRow(
    isFreeRoomsEnabled: Boolean,
    activePoiFilter: PoiType?,
    isDark: Boolean,
    onToggleFreeRooms: () -> Unit,
    onTogglePoiFilter: (PoiType) -> Unit,
    modifier: Modifier = Modifier,
    isBusScheduleOpen: Boolean = false,
    onOpenBusSchedules: () -> Unit = {}
) {
    var showPoiFilterSheet by rememberSaveable { mutableStateOf(false) }

    CampusFilterBar(
        modifier = modifier,
        fadeColor = Color.Transparent
    ) {
        MapFloatingFilterChip(
            label = "Salas livres",
            selected = isFreeRoomsEnabled,
            isDark = isDark,
            icon = Icons.Outlined.MeetingRoom,
            onClick = onToggleFreeRooms
        )

        MapFloatingFilterChip(
            label = "Ônibus",
            selected = isBusScheduleOpen,
            isDark = isDark,
            icon = Icons.Outlined.DirectionsBus,
            onClick = onOpenBusSchedules
        )

        MapFloatingFilterChip(
            label = formatMapFiltersChipLabel(activePoiFilter),
            selected = activePoiFilter != null,
            isDark = isDark,
            icon = Icons.Outlined.Tune,
            onClick = { showPoiFilterSheet = true },
            contentDescription = if (activePoiFilter != null) {
                "Filtros do mapa (1 categoria ativa)"
            } else {
                "Abrir filtros de categorias do mapa"
            }
        )
    }

    if (showPoiFilterSheet) {
        CampusMapPoiFiltersSheet(
            activePoiFilter = activePoiFilter,
            isDark = isDark,
            onSelectPoiFilter = { poiType ->
                onTogglePoiFilter(poiType)
                showPoiFilterSheet = false
            },
            onClearPoiFilter = {
                activePoiFilter?.let(onTogglePoiFilter)
                showPoiFilterSheet = false
            },
            onDismiss = { showPoiFilterSheet = false }
        )
    }
}

@Composable
private fun MapFloatingFilterChip(
    label: String,
    selected: Boolean,
    isDark: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val a11y = LocalCampusAccessibility.current.settings
    val accentText = campusAccentTextColor()
    val visualMinHeight = if (a11y.largeTouchTargets) {
        CampusLimits.LargeTouchTarget
    } else {
        CampusLimits.CompactControlHeight
    }
    val touchModifier = if (a11y.largeTouchTargets) {
        modifier.defaultMinSize(
            minWidth = CampusLimits.LargeTouchTarget,
            minHeight = CampusLimits.LargeTouchTarget
        )
    } else {
        modifier.minimumInteractiveComponentSize()
    }
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.94f else 0.98f)
        },
        animationSpec = CampusMotion.fastTween(a11y.reduceMotion),
        label = "MapFloatingChipBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) accentText else MaterialTheme.colorScheme.onSurface,
        animationSpec = CampusMotion.fastTween(a11y.reduceMotion),
        label = "MapFloatingChipContent"
    )
    val border = when {
        selected -> BorderStroke(
            width = if (a11y.highContrastMode) 2.dp else 1.5.dp,
            color = MaterialTheme.colorScheme.primary
        )
        else -> campusCardBorder()
    }

    Surface(
        selected = selected,
        onClick = onClick,
        modifier = touchModifier.semantics {
            this.selected = selected
            if (!contentDescription.isNullOrBlank()) {
                this.contentDescription = contentDescription
            }
        },
        shape = CampusRadius.ControlShape,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = visualMinHeight)
                .padding(
                    horizontal = if (a11y.largeTouchTargets) CampusSpacing.Lg else CampusSpacing.Md,
                    vertical = if (a11y.largeTouchTargets) 10.dp else 6.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CampusMapPoiFiltersSheet(
    activePoiFilter: PoiType?,
    isDark: Boolean,
    onSelectPoiFilter: (PoiType) -> Unit,
    onClearPoiFilter: () -> Unit,
    onDismiss: () -> Unit
) {
    CampusSheetScaffold(
        title = "Filtros do mapa",
        subtitle = "Destaque uma categoria de ponto de interesse",
        onDismiss = onDismiss,
        primaryActionLabel = if (activePoiFilter != null) "Limpar filtro" else "Fechar",
        onPrimaryAction = if (activePoiFilter != null) onClearPoiFilter else onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Lg)
        ) {
            MAP_POI_FILTER_GROUPS.forEach { group ->
                Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                    ) {
                        group.items.forEach { spec ->
                            MapFloatingFilterChip(
                                label = spec.label,
                                selected = activePoiFilter == spec.poiType,
                                isDark = isDark,
                                icon = spec.icon,
                                onClick = { onSelectPoiFilter(spec.poiType) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CampusMapSearchResultsCard(
    results: List<SearchResult>,
    searchQuery: String,
    activeFloor: Int,
    floorLabels: List<FloorLabel>,
    isDark: Boolean,
    onSelectResult: (SearchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.96f else 0.98f),
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(2.dp)
    ) {
        if (results.isEmpty()) {
            Text(
                text = "Nenhum local encontrado neste campus para \"$searchQuery\".",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp),
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(
                    items = results,
                    key = { index, item -> "${item.feature.id}_${item.matchedField}_$index" }
                ) { _, result ->
                    val feat = result.feature
                    val floorText = feat.floor?.let { fl ->
                        floorLabels.firstOrNull { it.floor == fl }?.label
                            ?: if (fl == 0) "Térreo" else "${fl + 1}º Pav"
                    }
                    val subtitleParts = buildList {
                        feat.code?.takeIf { it.isNotBlank() }?.let { add(it) }
                        localizeCampusMapCategory(feat.category)?.let { add(it) }
                        floorText?.let { add(it) }
                    }
                    val switchesFloor = feat.floor != null && feat.floor != activeFloor
                    val resultIcon = feat.poiType?.let(::poiIconFor) ?: when (feat.layer) {
                        MapLayer.ROOM -> Icons.Outlined.MeetingRoom
                        MapLayer.BUILDING, MapLayer.CAMPUS_ZONE -> Icons.Outlined.AccountBalance
                        else -> Icons.Outlined.Place
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(role = Role.Button) { onSelectResult(result) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CampusLeadingIcon(
                            icon = resultIcon,
                            size = 18.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = feat.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (subtitleParts.isNotEmpty()) {
                                Text(
                                    text = subtitleParts.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (switchesFloor && floorText != null) {
                            Surface(
                                shape = CampusRadius.ControlShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                            ) {
                                Text(
                                    text = floorText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = campusAccentTextColor(),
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
internal fun MapCompactPillChip(
    label: String,
    isSelected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedBorderColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = campusAccentTextColor()
) {
    val a11y = LocalCampusAccessibility.current.settings
    val visualHeight = if (a11y.largeTouchTargets) 48.dp else 34.dp
    val containerColor = if (isSelected) {
        selectedContainerColor
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.92f else 0.98f)
    }
    val contentColor = if (isSelected) {
        selectedContentColor
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (isSelected) {
        selectedBorderColor
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CampusRadius.ControlShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                role = Role.Tab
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
                BorderStroke(if (a11y.highContrastMode) 2.dp else 1.5.dp, borderColor)
            } else {
                campusCardBorder()
            },
            shadowElevation = campusCardElevation(1.dp)
        ) {
            Row(
                modifier = Modifier
                    .background(Color.Transparent)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (icon != null) {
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

internal fun campusDisplayLabel(campus: CampusMapSummary): String = when (campus.campusId) {
    "OP_MC" -> "Morro do Cruzeiro"
    "JM_ICEA" -> "ICEA"
    "MA_ICHS" -> "ICHS"
    "MA_ICSA" -> "ICSA"
    else -> campus.name
}
