package br.ufop.campus.ui.map

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import br.ufop.campus.ui.designsystem.SyncDialogSystemBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.transit.BusCategoryFilter
import br.ufop.campus.core.transit.BusRefreshResult
import br.ufop.campus.core.transit.BusScheduleCatalog
import br.ufop.campus.core.transit.UfopBusScheduleCatalog
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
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
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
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
    val todayType = remember { UfopBusScheduleCatalog.resolveDefaultDayType() }
    var selectedDayType by remember { mutableStateOf(todayType) }
    var selectedLineId by remember { mutableStateOf<String?>(null) }
    var selectedInitialDirectionId by remember { mutableStateOf<String?>(null) }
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
        modifier = Modifier.statusBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        SyncDialogSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
        ) {
            AnimatedContent(
                targetState = selectedLine,
                transitionSpec = {
                    CampusMotion.hierarchicalSubViewTransform(
                        reduceMotion = reduceMotion,
                        forward = targetState != null
                    )
                },
                label = "CampusBusListToDetailTransition"
            ) { activeLine ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (activeLine == null) {
                        BusLinesListView(
                            catalog = catalog,
                            lines = filteredLines,
                            isCatalogLoading = isCatalogLoading,
                            isRefreshing = isRefreshing,
                            refreshFeedback = refreshFeedback,
                            searchQuery = searchQuery,
                            categoryFilter = categoryFilter,
                            favoriteIds = favoriteIds,
                            selectedDayType = selectedDayType,
                            actualTodayType = todayType,
                            nowMinutes = nowMinutes,
                            isDark = isDark,
                            onSearchQueryChange = { searchQuery = it },
                            onCategorySelect = { categoryFilter = it },
                            onDayTypeSelect = { selectedDayType = it },
                            onToggleFavorite = { lineId ->
                                favoriteIds = UfopBusScheduleCatalog.toggleFavoriteLineId(context, lineId)
                            },
                            onSelectLine = { line, previewDirectionId ->
                                refreshFeedback = null
                                selectedInitialDirectionId = previewDirectionId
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
                            line = activeLine,
                            isFavorite = activeLine.id in favoriteIds,
                            selectedDayType = selectedDayType,
                            initialDirectionId = selectedInitialDirectionId,
                            nowMinutes = nowMinutes,
                            isDark = isDark,
                            onDayTypeSelect = { selectedDayType = it },
                            onBack = {
                                selectedLineId = null
                                selectedInitialDirectionId = null
                            },
                            onToggleFavorite = {
                                favoriteIds = UfopBusScheduleCatalog.toggleFavoriteLineId(context, activeLine.id)
                            },
                            onOpenOfficialSource = {
                                openBusOfficialUrl(context, activeLine.sourceUrl)
                            },
                            onDismiss = onDismiss
                        )
                    }
                }
            }
        }
    }
}
