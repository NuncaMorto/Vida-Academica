package br.ufop.campus.ui.map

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.transit.BusCategoryFilter
import br.ufop.campus.core.transit.BusDayType
import br.ufop.campus.core.transit.BusLine
import br.ufop.campus.core.transit.BusScheduleCatalog
import br.ufop.campus.core.transit.UfopBusScheduleCatalog
import br.ufop.campus.ui.designsystem.CampusLimits
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums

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
    todayType: BusDayType,
    nowMinutes: Int,
    isDark: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelect: (BusCategoryFilter) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSelectLine: (BusLine, String?) -> Unit,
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
            .padding(horizontal = CampusSpacing.Xl),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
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
                    modifier = Modifier.padding(horizontal = CampusSpacing.Md, vertical = CampusSpacing.Sm),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = contentColor
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = CampusLimits.MinTouchTarget),
            shape = CampusRadius.CardShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = campusCardBorder()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = CampusLimits.MinTouchTarget)
                    .padding(horizontal = 14.dp),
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
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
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
                contentPadding = PaddingValues(start = CampusSpacing.Xl, end = CampusSpacing.Xl, bottom = CampusSpacing.Xxl),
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
                        onClick = { previewDirectionId -> onSelectLine(line, previewDirectionId) }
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
    onClick: (String?) -> Unit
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
            .defaultMinSize(minHeight = CampusLimits.MinTouchTarget)
            .clip(CampusRadius.CardShape)
            .clickable(role = Role.Button, onClick = { onClick(preview?.first?.id) }),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = CampusSpacing.Md, bottom = CampusSpacing.Md, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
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
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)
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
