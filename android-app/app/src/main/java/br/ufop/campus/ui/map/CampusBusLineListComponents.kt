package br.ufop.campus.ui.map

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.transit.BusCategoryFilter
import br.ufop.campus.core.transit.BusDayType
import br.ufop.campus.core.transit.BusDirectionSchedule
import br.ufop.campus.core.transit.BusLine
import br.ufop.campus.core.transit.BusScheduleCatalog
import br.ufop.campus.core.transit.NextBusLookup
import br.ufop.campus.core.transit.UfopBusScheduleCatalog
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusHeaderIconAction
import br.ufop.campus.ui.designsystem.CampusLimits
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSegmentedControl
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums

internal fun formatBusLinePreviewPillText(
    preview: Pair<BusDirectionSchedule, NextBusLookup>?,
    selectedDayType: BusDayType,
    actualTodayType: BusDayType
): String {
    if (preview == null) {
        return if (selectedDayType == actualTodayType) {
            "Sem operação hoje"
        } else {
            "Sem operação (${selectedDayType.label.lowercase()})"
        }
    }
    val lookup = preview.second
    return if (lookup.isTomorrow) {
        "Amanhã ${lookup.adjustedTime}"
    } else {
        "Próx. ${lookup.adjustedTime} · ${formatCompactCountdownPtBr(lookup.minutesUntil)}"
    }
}

internal fun resolveBusLineDirectionLabel(
    line: BusLine,
    dayType: BusDayType,
    preview: Pair<BusDirectionSchedule, NextBusLookup>?
): String? =
    preview?.first?.label?.trim()?.takeIf { it.isNotEmpty() }
        ?: line.daySchedule(dayType).directions.firstOrNull()?.label?.trim()?.takeIf { it.isNotEmpty() }

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun BusLinesListView(
    catalog: BusScheduleCatalog,
    lines: List<BusLine>,
    isCatalogLoading: Boolean,
    isRefreshing: Boolean,
    refreshFeedback: Pair<String, Boolean>?,
    searchQuery: String,
    categoryFilter: BusCategoryFilter,
    favoriteIds: Set<String>,
    selectedDayType: BusDayType,
    actualTodayType: BusDayType = UfopBusScheduleCatalog.resolveDefaultDayType(),
    nowMinutes: Int,
    isDark: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelect: (BusCategoryFilter) -> Unit,
    onDayTypeSelect: (BusDayType) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSelectLine: (BusLine, String?) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val a11y = LocalCampusAccessibility.current.settings
    val updatedLabel = remember(catalog.generatedAt) {
        UfopBusScheduleCatalog.formatUpdatedTimestampPtBr(catalog.generatedAt)
    }
    val starAmber = if (isDark) DarkStatusCancelledAmber else Color(0xFFB37400)
    var filterMenuExpanded by remember { mutableStateOf(false) }

    val favoriteLines = remember(lines, favoriteIds) {
        lines.filter { it.id in favoriteIds }
    }
    val regularLines = remember(lines, favoriteIds) {
        lines.filterNot { it.id in favoriteIds }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CampusSpacing.Xl),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Opção A: fechar circular + título/subtítulo + botão circular tonal Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val closeSize = if (a11y.largeTouchTargets) 48.dp else 40.dp
            Surface(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(closeSize)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Fechar horários de ônibus"
                    },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = campusCardBorder()
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Horários de ônibus",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = updatedLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isRefreshing) {
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(if (a11y.largeTouchTargets) 48.dp else 40.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = campusAccentTextColor()
                        )
                    }
                }
            } else {
                CampusHeaderIconAction(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Atualizar horários de ônibus",
                    onClick = onRefresh
                )
            }
        }

        if (refreshFeedback != null) {
            val (msg, isError) = refreshFeedback
            val container = if (isError) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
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
                shape = CampusRadius.InputShape,
                color = container
            ) {
                Text(
                    text = msg,
                    modifier = Modifier.padding(horizontal = CampusSpacing.Md, vertical = CampusSpacing.Sm),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = contentColor
                )
            }
        }

        // Busca Opção A (radius 12dp, surfaceVariant 0.58f + borda sutil + ícone filtro)
        val hasActiveCategoryFilter = categoryFilter != BusCategoryFilter.ALL
        val interactionSource = remember { MutableInteractionSource() }
        val isFocused by interactionSource.collectIsFocusedAsState()
        val fieldBgColor by animateColorAsState(
            targetValue = if (isFocused || a11y.highContrastMode) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)
            },
            animationSpec = CampusMotion.fastTween(a11y.reduceMotion),
            label = "BusSearchFieldBg"
        )
        val minTouchHeight = if (a11y.largeTouchTargets) {
            CampusLimits.LargeTouchTarget
        } else {
            CampusLimits.MinTouchTarget
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minTouchHeight),
            shape = CampusRadius.InputShape,
            color = fieldBgColor,
            border = BorderStroke(
                width = if (isFocused || a11y.highContrastMode) 1.5.dp else 1.dp,
                color = when {
                    isFocused -> MaterialTheme.colorScheme.primary
                    a11y.highContrastMode -> MaterialTheme.colorScheme.outline
                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                }
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minTouchHeight)
                    .padding(start = CampusSpacing.Md, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Buscar linha, bairro ou ponto",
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
                            .semantics { contentDescription = "Buscar linha, bairro ou ponto" },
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
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Limpar busca",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Box {
                    val activeAccent = campusAccentTextColor()
                    Surface(
                        onClick = { filterMenuExpanded = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .semantics {
                                role = Role.Button
                                selected = hasActiveCategoryFilter
                                contentDescription = "Filtrar linhas de ônibus. Atual: ${categoryFilter.label}"
                            },
                        shape = CampusRadius.ControlShape,
                        color = if (hasActiveCategoryFilter) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        border = if (a11y.highContrastMode) {
                            campusCardBorder(1.5.dp)
                        } else if (hasActiveCategoryFilter) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                        } else {
                            null
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = if (a11y.largeTouchTargets) 44.dp else 34.dp)
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (categoryFilter == BusCategoryFilter.FAVORITES) {
                                    Icons.Filled.Star
                                } else {
                                    Icons.Outlined.Tune
                                },
                                contentDescription = null,
                                tint = when {
                                    categoryFilter == BusCategoryFilter.FAVORITES -> starAmber
                                    hasActiveCategoryFilter -> activeAccent
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = filterMenuExpanded,
                        onDismissRequest = { filterMenuExpanded = false },
                        shape = CampusRadius.CardShape,
                        containerColor = MaterialTheme.colorScheme.surface,
                        border = campusCardBorder()
                    ) {
                        BusCategoryFilter.entries.forEach { filter ->
                            val isSelected = categoryFilter == filter
                            DropdownMenuItem(
                                leadingIcon = if (filter == BusCategoryFilter.FAVORITES) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = null,
                                            tint = starAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                text = {
                                    Text(
                                        text = filter.label,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selecionado",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    filterMenuExpanded = false
                                    onCategorySelect(filter)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Seletor de dia unificado (CampusSegmentedControl · radius 12dp)
        CampusSegmentedControl(
            items = listOf(BusDayType.WEEKDAY, BusDayType.SATURDAY, BusDayType.SUNDAY),
            selectedItem = selectedDayType,
            onSelect = onDayTypeSelect,
            label = { dayType ->
                when (dayType) {
                    BusDayType.WEEKDAY -> "Dias úteis"
                    BusDayType.SATURDAY -> "Sábado"
                    BusDayType.SUNDAY -> "Domingo"
                }
            }
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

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
                    .padding(horizontal = CampusSpacing.Xxl, vertical = CampusSpacing.Section),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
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
                contentPadding = PaddingValues(
                    start = CampusSpacing.Xl,
                    end = CampusSpacing.Xl,
                    bottom = CampusSpacing.Xxl
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (favoriteLines.isNotEmpty()) {
                    item(key = "section_favorites_header") {
                        Text(
                            text = "Favoritas",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .semantics { heading() }
                        )
                    }
                    item(key = "section_favorites_list") {
                        CampusGroupedList(
                            items = favoriteLines,
                            showDividers = false,
                            itemSpacing = 12.dp,
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) { _, line ->
                            BusLineCleanRow(
                                line = line,
                                isFavorite = true,
                                selectedDayType = selectedDayType,
                                nowMinutes = nowMinutes,
                                onClick = { previewDirectionId ->
                                    onSelectLine(line, previewDirectionId)
                                }
                            )
                        }
                    }
                }

                if (regularLines.isNotEmpty()) {
                    item(key = "section_all_header") {
                        Text(
                            text = "Todas as linhas",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(
                                    start = 4.dp,
                                    top = if (favoriteLines.isNotEmpty()) 4.dp else 0.dp
                                )
                                .semantics { heading() }
                        )
                    }
                    item(key = "section_all_list") {
                        CampusGroupedList(
                            items = regularLines,
                            showDividers = false,
                            itemSpacing = 12.dp,
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) { _, line ->
                            BusLineCleanRow(
                                line = line,
                                isFavorite = false,
                                selectedDayType = selectedDayType,
                                nowMinutes = nowMinutes,
                                onClick = { previewDirectionId ->
                                    onSelectLine(line, previewDirectionId)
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
private fun BusLineCleanRow(
    line: BusLine,
    isFavorite: Boolean,
    selectedDayType: BusDayType,
    nowMinutes: Int,
    onClick: (String?) -> Unit
) {
    val preview = remember(line.id, selectedDayType, nowMinutes) {
        UfopBusScheduleCatalog.findLinePreviewNextDeparture(
            line = line,
            dayType = selectedDayType,
            nowMinutes = nowMinutes
        )
    }
    val shortOperator = remember(line.operatorName) {
        line.operatorName.removePrefix("Consórcio ").trim()
    }
    val originLabel = if (line.campusHighlight) "Campus" else shortOperator
    val subtitleText = when {
        preview == null -> "$originLabel · Sem operação"
        preview.second.isTomorrow -> "$originLabel · amanhã às ${preview.second.adjustedTime}"
        else -> "$originLabel · sai às ${preview.second.adjustedTime}"
    }
    val accentColor = campusAccentTextColor()
    val minutesValueColor = if (isFavorite) accentColor else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = CampusLimits.MinTouchTarget)
            .clickable(role = Role.Button, onClick = { onClick(preview?.first?.id) })
            .padding(horizontal = CampusSpacing.Lg, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Esquerda: número tabular limpo sem caixinha colorida
        Text(
            text = line.code,
            style = MaterialTheme.typography.titleMedium.tabularNums(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.widthIn(min = 52.dp)
        )

        // Centro: nome da rota + subtítulo discreto
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = line.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Direita: contagem regressiva destacada sem estrela repetida
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center
        ) {
            val lookup = preview?.second
            when {
                lookup == null -> {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                lookup.isTomorrow -> {
                    Text(
                        text = lookup.adjustedTime,
                        style = MaterialTheme.typography.labelLarge.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "amanhã",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                lookup.minutesUntil < 60 -> {
                    Text(
                        text = "${lookup.minutesUntil}",
                        style = MaterialTheme.typography.titleMedium.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = minutesValueColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "min",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                else -> {
                    Text(
                        text = formatCompactCountdownPtBr(lookup.minutesUntil),
                        style = MaterialTheme.typography.titleSmall.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = minutesValueColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "próx.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
