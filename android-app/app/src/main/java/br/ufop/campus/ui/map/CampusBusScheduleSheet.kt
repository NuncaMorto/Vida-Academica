package br.ufop.campus.ui.map

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.transit.BusCategoryFilter
import br.ufop.campus.core.transit.BusDaySchedule
import br.ufop.campus.core.transit.BusDayType
import br.ufop.campus.core.transit.BusDeparture
import br.ufop.campus.core.transit.BusDirectionSchedule
import br.ufop.campus.core.transit.BusLine
import br.ufop.campus.core.transit.BusRefreshResult
import br.ufop.campus.core.transit.BusScheduleCatalog
import br.ufop.campus.core.transit.NextBusLookup
import br.ufop.campus.core.transit.UfopBusScheduleCatalog
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.DarkStatusAbsentRed
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CampusBusScheduleSheet(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalCampusThemeController.current.isDark
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var catalog by remember { mutableStateOf(BusScheduleCatalog.empty()) }
    var isCatalogLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var refreshFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    var favoriteIds by remember {
        mutableStateOf(UfopBusScheduleCatalog.loadFavoriteLineIds(context))
    }
    var searchQuery by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf(BusCategoryFilter.ALL) }
    var selectedLineId by remember { mutableStateOf<String?>(null) }
    var nowMinutes by remember { mutableIntStateOf(UfopBusScheduleCatalog.currentMinutesOfDay()) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            UfopBusScheduleCatalog.loadCatalog(context)
        }
        catalog = loaded
        isCatalogLoading = false
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMinutes = UfopBusScheduleCatalog.currentMinutesOfDay()
        }
    }

    val selectedLine = remember(catalog.lines, selectedLineId) {
        selectedLineId?.let { id -> catalog.lines.firstOrNull { it.id == id } }
    }

    val todayType = remember { UfopBusScheduleCatalog.resolveDefaultDayType() }

    val filteredLines = remember(catalog.lines, searchQuery, categoryFilter, favoriteIds) {
        UfopBusScheduleCatalog.filterLines(
            lines = catalog.lines,
            query = searchQuery,
            categoryFilter = categoryFilter,
            favoriteIds = favoriteIds
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            if (selectedLine == null) {
                BusLinesListView(
                    catalog = catalog,
                    lines = filteredLines,
                    isCatalogLoading = isCatalogLoading,
                    isRefreshing = isRefreshing,
                    refreshFeedback = refreshFeedback,
                    searchQuery = searchQuery,
                    categoryFilter = categoryFilter,
                    favoriteIds = favoriteIds,
                    todayType = todayType,
                    nowMinutes = nowMinutes,
                    isDark = isDark,
                    onSearchQueryChange = { searchQuery = it },
                    onCategorySelect = { categoryFilter = it },
                    onToggleFavorite = { lineId ->
                        favoriteIds = UfopBusScheduleCatalog.toggleFavoriteLineId(context, lineId)
                    },
                    onSelectLine = { line ->
                        refreshFeedback = null
                        selectedLineId = line.id
                    },
                    onRefresh = {
                        if (!isRefreshing) {
                            scope.launch {
                                isRefreshing = true
                                refreshFeedback = null
                                when (val res = UfopBusScheduleCatalog.refreshFromRemote(context)) {
                                    is BusRefreshResult.Success -> {
                                        catalog = res.catalog
                                        refreshFeedback = if (res.updatedFromNetwork) {
                                            "Horários atualizados com sucesso." to false
                                        } else {
                                            "Você já está com a versão mais recente." to false
                                        }
                                    }
                                    is BusRefreshResult.Failure -> {
                                        refreshFeedback = "${res.message} Exibindo horários salvos." to true
                                    }
                                }
                                isRefreshing = false
                            }
                        }
                    },
                    onDismiss = onDismiss
                )
            } else {
                BusLineDetailView(
                    line = selectedLine,
                    isFavorite = selectedLine.id in favoriteIds,
                    initialDayType = todayType,
                    nowMinutes = nowMinutes,
                    isDark = isDark,
                    onBack = { selectedLineId = null },
                    onToggleFavorite = {
                        favoriteIds = UfopBusScheduleCatalog.toggleFavoriteLineId(context, selectedLine.id)
                    },
                    onOpenOfficialSource = {
                        openBusOfficialUrl(context, selectedLine.sourceUrl)
                    },
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@Composable
private fun BusLinesListView(
    catalog: BusScheduleCatalog,
    lines: List<BusLine>,
    isCatalogLoading: Boolean,
    isRefreshing: Boolean,
    refreshFeedback: Pair<String, Boolean>?,
    searchQuery: String,
    categoryFilter: BusCategoryFilter,
    favoriteIds: Set<String>,
    todayType: BusDayType,
    nowMinutes: Int,
    isDark: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelect: (BusCategoryFilter) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSelectLine: (BusLine) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val updatedLabel = remember(catalog.generatedAt) {
        UfopBusScheduleCatalog.formatUpdatedTimestampPtBr(catalog.generatedAt)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "OURO PRETO E MARIANA",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Horários de ônibus",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = updatedLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            BusCompactPill(
                label = if (isRefreshing) "Atualizando" else "Atualizar",
                icon = if (isRefreshing) null else Icons.Outlined.Refresh,
                isSelected = false,
                isDark = isDark,
                enabled = !isRefreshing,
                leadingContent = if (isRefreshing) {
                    {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    }
                } else null,
                onClick = onRefresh
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Fechar horários de ônibus"
                )
            }
        }

        if (refreshFeedback != null) {
            val (msg, isError) = refreshFeedback
            val container = if (isError) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
            }
            val contentColor = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = container
            ) {
                Text(
                    text = msg,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = contentColor
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = campusCardBorder()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Buscar linha, bairro ou ponto...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Buscar linha ou parada de ônibus" },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Limpar busca",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BusCategoryFilter.entries.forEach { filter ->
                BusCompactPill(
                    label = filter.label,
                    isSelected = categoryFilter == filter,
                    isDark = isDark,
                    onClick = { onCategorySelect(filter) }
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    when {
        isCatalogLoading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
        }
        lines.isEmpty() -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DirectionsBus,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = if (categoryFilter == BusCategoryFilter.FAVORITES && favoriteIds.isEmpty()) {
                        "Você ainda não favoritou nenhuma linha."
                    } else {
                        "Nenhuma linha encontrada para os filtros atuais."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (searchQuery.isNotEmpty() || categoryFilter != BusCategoryFilter.ALL) {
                    TextButton(
                        onClick = {
                            onSearchQueryChange("")
                            onCategorySelect(BusCategoryFilter.ALL)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Mostrar todas as linhas")
                    }
                }
            }
        }
        else -> {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = lines,
                    key = { it.id }
                ) { line ->
                    BusLineListCard(
                        line = line,
                        isFavorite = line.id in favoriteIds,
                        todayType = todayType,
                        nowMinutes = nowMinutes,
                        isDark = isDark,
                        onToggleFavorite = { onToggleFavorite(line.id) },
                        onClick = { onSelectLine(line) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BusLineListCard(
    line: BusLine,
    isFavorite: Boolean,
    todayType: BusDayType,
    nowMinutes: Int,
    isDark: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val preview = remember(line.id, todayType, nowMinutes) {
        UfopBusScheduleCatalog.findLinePreviewNextDeparture(
            line = line,
            dayType = todayType,
            nowMinutes = nowMinutes
        )
    }
    val campusColor = accessibleTextColor(
        baseColor = if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen,
        isDarkSurface = isDark,
        surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    )
    val categoryLabel = if (line.category == "intermunicipal") "Intermunicipal" else "Urbano OP"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(CampusCardRadius))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(CampusCardRadius),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = line.code,
                        style = MaterialTheme.typography.titleMedium.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = line.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (line.campusHighlight) {
                        Surface(
                            shape = CircleShape,
                            color = campusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Campus",
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = campusColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Text(
                    text = "${line.operatorName} · $categoryLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val previewText = when {
                    preview == null -> "Sem operação prevista para ${todayType.label.lowercase()}"
                    preview.second.isTomorrow ->
                        "Amanhã às ${preview.second.adjustedTime} · ${preview.first.label}"
                    else -> {
                        val countdown = formatCountdownPtBr(preview.second.minutesUntil)
                        "Próx: ${preview.second.adjustedTime} ($countdown) · ${preview.first.label}"
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = if (preview != null && !preview.second.isTomorrow) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        color = if (preview != null && !preview.second.isTomorrow) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (isFavorite) {
                        "Remover linha ${line.code} das favoritas"
                    } else {
                        "Adicionar linha ${line.code} às favoritas"
                    },
                    tint = if (isFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun BusLineDetailView(
    line: BusLine,
    isFavorite: Boolean,
    initialDayType: BusDayType,
    nowMinutes: Int,
    isDark: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenOfficialSource: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedDayType by remember(line.id) { mutableStateOf(initialDayType) }
    var selectedDirectionIndex by remember(line.id, selectedDayType) { mutableIntStateOf(0) }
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
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                        MaterialTheme.colorScheme.primary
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
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "day_selector") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BusDayType.entries.forEach { dayType ->
                        BusCompactPill(
                            label = dayType.label,
                            isSelected = selectedDayType == dayType,
                            isDark = isDark,
                            onClick = { selectedDayType = dayType }
                        )
                    }
                }
            }

            if (!daySchedule.available || activeDirection == null) {
                item(key = "unavailable_notice") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(CampusCardRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = campusCardBorder()
                    ) {
                        Text(
                            text = daySchedule.unavailableNotice
                                ?: "Não há horários disponíveis para ${selectedDayType.label}.",
                            modifier = Modifier.padding(16.dp),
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            border = campusCardBorder()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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

@Composable
private fun BusDirectionSelectorCard(
    directions: List<BusDirectionSchedule>,
    activeIndex: Int,
    isDark: Boolean,
    onSelectIndex: (Int) -> Unit
) {
    val active = directions.getOrNull(activeIndex) ?: return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = campusCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
private fun NextBusHighlightCard(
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

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CampusCardRadius),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.85f else 0.9f),
        border = campusCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "PRÓXIMO HORÁRIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
                Text(
                    text = stopName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val extraNote = buildDepartureNoteCallout(lookup.departure)
                if (extraNote != null) {
                    Text(
                        text = extraNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = displayTime,
                    style = MaterialTheme.typography.headlineSmall.tabularNums(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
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
private fun BusDepartureGridCell(
    departure: BusDeparture,
    displayTime: String,
    isNext: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val hasNote = !departure.note.isNullOrBlank()
    val hasDetail = hasNote || departure.inTransit
    val transitColor = accessibleTextColor(
        baseColor = if (isDark) DarkStatusAbsentRed else StatusAbsentRed,
        isDarkSurface = isDark,
        surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    )

    val containerColor = when {
        isNext -> MaterialTheme.colorScheme.primaryContainer
        departure.inTransit -> transitColor.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val textColor = when {
        isNext -> MaterialTheme.colorScheme.onPrimaryContainer
        departure.inTransit -> transitColor
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        isNext -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        departure.inTransit -> BorderStroke(1.dp, transitColor.copy(alpha = 0.45f))
        else -> campusCardBorder()
    }

    val cellModifier = modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(12.dp))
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
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = border
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (hasNote) "$displayTime*" else displayTime,
                style = MaterialTheme.typography.bodyMedium.tabularNums(),
                fontWeight = if (isNext || departure.inTransit) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun BusNoticesAndLegendCard(
    hasInTransit: Boolean,
    noteLegendItems: List<Pair<List<String>, String>>,
    lineNotices: List<String>,
    isDark: Boolean
) {
    val transitColor = accessibleTextColor(
        baseColor = if (isDark) DarkStatusAbsentRed else StatusAbsentRed,
        isDarkSurface = isDark,
        surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = campusCardBorder()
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
private fun BusCompactPill(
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
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (isDark) 0.92f else 1f)
    }
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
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
            shape = CircleShape,
            color = containerColor,
            border = if (isSelected && a11y.highContrastMode) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            } else if (isSelected) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            } else {
                campusCardBorder()
            }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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

private fun formatDepartureDisplayTime(timeHHMM: String, offsetMinutes: Int): String =
    if (offsetMinutes > 0) {
        "~${UfopBusScheduleCatalog.applyStopOffset(timeHHMM, offsetMinutes)}"
    } else {
        timeHHMM
    }

private fun buildDepartureNoteCallout(departure: BusDeparture): String? =
    buildList {
        departure.note?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (departure.inTransit) add("Horário em trânsito (sujeito a atrasos)")
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")

private fun formatCountdownPtBr(minutesUntil: Int): String {
    if (minutesUntil <= 0) return "agora"
    if (minutesUntil < 60) return "em $minutesUntil min"
    val hours = minutesUntil / 60
    val mins = minutesUntil % 60
    return if (mins == 0) "em ${hours}h" else "em ${hours}h ${mins}min"
}

private fun openBusOfficialUrl(context: Context, rawUrl: String) {
    val cleanUrl = rawUrl.trim()
    if (cleanUrl.isEmpty()) return
    val parsed = runCatching { Uri.parse(cleanUrl) }.getOrNull() ?: return
    val scheme = parsed.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return
    val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
