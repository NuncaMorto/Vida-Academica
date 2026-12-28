package br.ufop.campus.ui.map

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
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
import br.ufop.campus.core.transit.BusDayType
import br.ufop.campus.core.transit.BusLine
import br.ufop.campus.core.transit.BusScheduleCatalog
import br.ufop.campus.core.transit.UfopBusScheduleCatalog
import br.ufop.campus.ui.designsystem.CampusLimits
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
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
    selectedDayType: BusDayType,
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
    val updatedLabel = remember(catalog.generatedAt) {
        UfopBusScheduleCatalog.formatUpdatedTimestampPtBr(catalog.generatedAt)
    }
    val starAmber = if (isDark) DarkStatusCancelledAmber else Color(0xFFB37400)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CampusSpacing.Xl),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header V2 limpo (Figma 25:268): voltar circular + título/subtítulo + pílula Atualizar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Fechar horários de ônibus", onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = campusCardBorder()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Voltar",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Horários de ônibus",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = updatedLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier.minimumInteractiveComponentSize(),
                shape = CampusRadius.ChipShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = campusAccentTextColor()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = campusAccentTextColor(),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = if (isRefreshing) "Atualizando" else "Atualizar",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = campusAccentTextColor(),
                        maxLines = 1,
                        softWrap = false
                    )
                }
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

        // Busca square redondo 14.dp em superfície branca (Figma 25:268)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = CampusLimits.MinTouchTarget),
            shape = CampusRadius.InputShape,
            color = MaterialTheme.colorScheme.surface,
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

        // Chips de filtro com destaque de borda vinho + estrela âmbar em Favoritas (Figma 25:268)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BusCategoryFilter.entries.forEach { filter ->
                val isSelected = categoryFilter == filter
                Surface(
                    onClick = { onCategorySelect(filter) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics { selected = isSelected },
                    shape = CampusRadius.ChipShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (filter == BusCategoryFilter.FAVORITES) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = starAmber,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) campusAccentTextColor() else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Controle segmentado em cápsula redonda com indicador deslizável e arraste (padrão Estudos)
        BusDayTypeSegmentedSelector(
            selectedDayType = selectedDayType,
            onDayTypeSelect = onDayTypeSelect
        )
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
                        todayType = selectedDayType,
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
    val surfaceColor = MaterialTheme.colorScheme.surface
    val campusColor = accessibleTextColor(
        baseColor = if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen,
        isDarkSurface = isDark,
        surfaceColor = surfaceColor
    )
    val amberBase = if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber
    val amberText = accessibleTextColor(amberBase, isDark, surfaceColor)
    val starAmber = if (isDark) DarkStatusCancelledAmber else Color(0xFFB37400)
    val categoryLabel = if (line.category == "intermunicipal") "Intermunicipal" else "Urbano OP"
    val shortOperator = remember(line.operatorName) {
        line.operatorName.removePrefix("Consórcio ").trim()
    }
    val cardShape = RoundedCornerShape(18.dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = CampusLimits.MinTouchTarget)
            .clip(cardShape)
            .clickable(role = Role.Button, onClick = { onClick(preview?.first?.id) }),
        shape = cardShape,
        color = surfaceColor,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Linha 1: badge código + nome completo sem corte + estrela favorita (Figma 25:268)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CampusRadius.ChipShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = line.code,
                        style = MaterialTheme.typography.labelLarge.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = campusAccentTextColor(),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Text(
                    text = line.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isFavorite) {
                            "Remover linha ${line.code} das favoritas"
                        } else {
                            "Adicionar linha ${line.code} às favoritas"
                        },
                        tint = if (isFavorite) starAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Linha 2: metadados (operadora · Atende Campus) + pílula semântica à direita (Figma 25:268)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (line.campusHighlight) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(campusColor)
                        )
                    }
                    Text(
                        text = if (line.campusHighlight) {
                            "$shortOperator · Atende Campus"
                        } else {
                            "$shortOperator · $categoryLabel"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                val (pillBg, pillFg, pillText) = when {
                    preview == null -> Triple(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        "Sem operação hoje"
                    )
                    preview.second.isTomorrow -> Triple(
                        amberBase.copy(alpha = if (isDark) 0.22f else 0.14f),
                        amberText,
                        "Amanhã ${preview.second.adjustedTime}"
                    )
                    else -> Triple(
                        StatusAttendingGreen.copy(alpha = if (isDark) 0.22f else 0.14f),
                        campusColor,
                        "Próx. ${preview.second.adjustedTime}"
                    )
                }

                Surface(
                    shape = CampusRadius.ChipShape,
                    color = pillBg
                ) {
                    Text(
                        text = pillText,
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = pillFg,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

private val BUS_DAY_SEGMENT_SPRING_SPEC = spring<Float>(dampingRatio = 0.80f, stiffness = 420f)

@Composable
private fun BusDayTypeSegmentedSelector(
    selectedDayType: BusDayType,
    onDayTypeSelect: (BusDayType) -> Unit,
    modifier: Modifier = Modifier
) {
    val dayTabs = remember {
        listOf(
            BusDayType.WEEKDAY to "Dias úteis",
            BusDayType.SATURDAY to "Sábados",
            BusDayType.SUNDAY to "Domingos"
        )
    }
    val segmentCount = dayTabs.size
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val a11y = LocalCampusAccessibility.current.settings
    val minTouchTarget = campusTouchTargetSize()
    val reduceMotion = a11y.reduceMotion
    val highContrast = a11y.highContrastMode

    val trackBg = if (highContrast) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    val pillBg = if (highContrast) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val selectedContentColor = if (highContrast) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    val selectedIndex = dayTabs.indexOfFirst { it.first == selectedDayType }.coerceAtLeast(0)
    var isDragging by remember { mutableStateOf(false) }
    var dragIndexFloat by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    var hoveredIndex by remember { mutableIntStateOf(selectedIndex) }
    val currentSelectedDay by rememberUpdatedState(selectedDayType)
    val currentOnDayTypeSelect by rememberUpdatedState(onDayTypeSelect)
    val visualSelectedDay = if (isDragging) {
        dayTabs[hoveredIndex.coerceIn(0, segmentCount - 1)].first
    } else {
        selectedDayType
    }

    val animatedIndexState = animateFloatAsState(
        targetValue = if (isDragging) dragIndexFloat else selectedIndex.toFloat(),
        animationSpec = if (reduceMotion || isDragging) snap() else BUS_DAY_SEGMENT_SPRING_SPEC,
        label = "BusDaySegmentPillSlideIndex"
    )
    val pillScaleState = animateFloatAsState(
        targetValue = if (isDragging && !reduceMotion) 1.04f else 1f,
        animationSpec = if (reduceMotion) snap() else BUS_DAY_SEGMENT_SPRING_SPEC,
        label = "BusDaySegmentPillScale"
    )

    val pillHeight = if (a11y.largeTouchTargets) minTouchTarget.coerceAtLeast(48.dp) else 38.dp

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CampusRadius.ChipShape,
        color = trackBg,
        border = campusCardBorder(strokeWidth = if (highContrast) 2.dp else 1.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp)
        ) {
            val gapDp = CampusSpacing.Xs
            val gapPx = with(density) { gapDp.toPx() }
            val totalWidthPx = constraints.maxWidth.toFloat()
            val slotWidthPx = ((totalWidthPx - gapPx * (segmentCount - 1)) / segmentCount).coerceAtLeast(0f)
            val slotWidthDp = with(density) { slotWidthPx.toDp() }
            val rtlSign = if (isRtl) -1f else 1f

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pillHeight)
                    .pointerInput(totalWidthPx, slotWidthPx, gapPx, segmentCount, isRtl) {
                        val stepPx = slotWidthPx + gapPx
                        if (stepPx <= 0f || segmentCount <= 0) return@pointerInput
                        fun computeIndexFloat(x: Float): Float {
                            val visualX = if (isRtl) totalWidthPx - x else x
                            return ((visualX - slotWidthPx / 2f) / stepPx)
                                .coerceIn(0f, (segmentCount - 1).toFloat())
                        }
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                val idxFloat = computeIndexFloat(startOffset.x)
                                val idx = idxFloat.roundToInt().coerceIn(0, segmentCount - 1)
                                dragIndexFloat = idxFloat
                                hoveredIndex = idx
                                isDragging = true
                                if (dayTabs[idx].first != currentSelectedDay) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val idxFloat = computeIndexFloat(change.position.x)
                                val idx = idxFloat.roundToInt().coerceIn(0, segmentCount - 1)
                                dragIndexFloat = idxFloat
                                if (idx != hoveredIndex) {
                                    hoveredIndex = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                val targetDay = dayTabs[hoveredIndex.coerceIn(0, segmentCount - 1)].first
                                isDragging = false
                                currentOnDayTypeSelect(targetDay)
                            },
                            onDragCancel = {
                                isDragging = false
                            }
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val currentIndex = if (isDragging) dragIndexFloat else animatedIndexState.value
                            translationX = rtlSign * currentIndex * (slotWidthPx + gapPx)
                            val s = pillScaleState.value
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CampusRadius.ChipShape)
                        .background(pillBg)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gapDp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dayTabs.forEach { (dayType, label) ->
                        val isVisuallySelected = visualSelectedDay == dayType
                        val isSemanticallySelected = selectedDayType == dayType
                        val itemColor by animateColorAsState(
                            targetValue = if (isVisuallySelected) {
                                selectedContentColor
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = if (reduceMotion) snap() else spring(),
                            label = "BusDaySegmentContent_${dayType.name}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .minimumInteractiveComponentSize()
                                .clip(CampusRadius.ChipShape)
                                .semantics {
                                    selected = isSemanticallySelected
                                    contentDescription = "Horários de $label"
                                }
                                .clickable(
                                    role = Role.Tab,
                                    onClick = { onDayTypeSelect(dayType) }
                                )
                                .padding(horizontal = CampusSpacing.Sm),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isVisuallySelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = itemColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
