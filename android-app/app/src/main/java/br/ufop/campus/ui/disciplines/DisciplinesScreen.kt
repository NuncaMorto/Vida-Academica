package br.ufop.campus.ui.disciplines

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CalendarViewMonth
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.ui.designsystem.CampusFilterBar
import br.ufop.campus.ui.designsystem.CampusFilterChip
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.theme.CampusFoldPosture
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.campusCardBorder

@Composable
fun DisciplinesScreen(
    repository: CampusCoreRepository,
    onOpenTimetable: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null
) {
    val viewModel: DisciplinesViewModel = viewModel(
        factory = DisciplinesViewModel.provideFactory(repository)
    )
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val isDark = LocalCampusThemeController.current.isDark
    val adaptive = LocalCampusAdaptiveLayout.current
    val a11y = LocalCampusAccessibility.current.settings
    val minTouchTarget = campusTouchTargetSize()

    var layoutMode by rememberSaveable {
        mutableStateOf(CampusRepositoryHolder.loadDisciplinesLayoutMode(context))
    }
    var showCurriculumMatrix by remember { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    val activeFilterCount = countActiveDisciplineFilters(
        selectedDepartmentId = uiState.selectedDepartmentId,
        selectedSemester = uiState.selectedSemester,
        defaultSemester = uiState.availableSemesters.firstOrNull()
    )
    val activeDetail = uiState.activeDetail
    val showSideDetail = adaptive.useTwoPaneLayout && activeDetail != null
    val columns = adaptive.disciplineGridColumns(hasSideDetailOpen = showSideDetail)
    val gridRows = remember(uiState.disciplines, columns) {
        uiState.disciplines.chunked(columns)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = if (a11y.largeTouchTargets) 18.dp else 14.dp,
                    bottom = adaptive.bottomContentPaddingDp.dp
                ),
                verticalArrangement = Arrangement.spacedBy(if (a11y.largeTouchTargets) 12.dp else 10.dp)
            ) {
                // 1. Header compacto: Título + Semestre + único botão "+" (>= 48.dp)
                item(key = "disciplines_header") {
                    CampusPageHeader(
                        title = "Disciplinas",
                        subtitle = "Semestre ${uiState.selectedSemester}",
                        trailingAction = {
                            Surface(
                                onClick = { viewModel.openAddCourseSheet() },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = minTouchTarget, minHeight = minTouchTarget)
                                    .clip(CircleShape)
                                    .semantics { role = Role.Button },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                border = campusCardBorder()
                            ) {
                                Box(
                                    modifier = Modifier.size(minTouchTarget),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Adicionar disciplina",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    )
                }

                // 2. Busca compacta + chip "Filtros" / "Filtros (N)" + acesso discreto a Matriz/Grade
                item(key = "disciplines_search_and_filters") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactDisciplinesSearchField(
                                query = uiState.searchQuery,
                                onQueryChange = { viewModel.onSearchQueryChange(it) },
                                height = minTouchTarget,
                                minTouchTarget = minTouchTarget,
                                modifier = Modifier.weight(1f)
                            )

                            CampusFilterChip(
                                label = formatDisciplineFiltersChipLabel(activeFilterCount),
                                selected = activeFilterCount > 0,
                                onClick = { showFilterSheet = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                contentDescription = if (activeFilterCount > 0) {
                                    "Abrir filtros ($activeFilterCount ativos)"
                                } else {
                                    "Abrir filtros e visualização"
                                }
                            )
                        }

                        CampusFilterBar {
                            CampusFilterChip(
                                label = "Matriz",
                                selected = false,
                                onClick = { showCurriculumMatrix = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                contentDescription = "Abrir matriz curricular"
                            )
                            CampusFilterChip(
                                label = "Grade",
                                selected = false,
                                onClick = onOpenTimetable,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarViewMonth,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                contentDescription = "Abrir grade de horários"
                            )
                        }
                    }
                }

                // Lista ou Grade de 2 Colunas de Cards de Disciplinas
                if (uiState.disciplines.isEmpty()) {
                    item(key = "disciplines_empty") {
                        DisciplinesEmptyStateCard(
                            searchQuery = uiState.searchQuery,
                            minTouchTarget = minTouchTarget,
                            onClearSearch = { viewModel.onSearchQueryChange("") },
                            onAddCourse = { viewModel.openAddCourseSheet() }
                        )
                    }
                } else if (layoutMode == "LIST") {
                    items(
                        items = uiState.disciplines,
                        key = { "list_${it.courseId}" },
                        contentType = { "discipline_list_card" }
                    ) { card ->
                        val courseSlots = uiState.slotsByCourseId[card.courseId].orEmpty()
                        DisciplineListCard(
                            card = card,
                            slots = courseSlots,
                            isDark = isDark,
                            onClick = { viewModel.openDisciplineDetail(card.courseId) }
                        )
                    }
                } else {
                    items(
                        items = gridRows,
                        key = { row -> "grid_${columns}_${row.joinToString("_") { it.courseId }}" },
                        contentType = { "discipline_grid_row" }
                    ) { rowCards ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowCards.forEach { card ->
                                val courseSlots = uiState.slotsByCourseId[card.courseId].orEmpty()
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    DisciplineGridCard(
                                        card = card,
                                        slots = courseSlots,
                                        isDark = isDark,
                                        onClick = { viewModel.openDisciplineDetail(card.courseId) }
                                    )
                                }
                            }
                            val missingColumns = (columns - rowCards.size).coerceAtLeast(0)
                            repeat(missingColumns) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Rodapé explicativo abaixo do grid
                item(key = "disciplines_footer") {
                    val totalCancelled = remember(uiState.disciplines) {
                        uiState.disciplines.sumOf { it.cancelledClasses }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (totalCancelled > 0) {
                                "Aulas canceladas ($totalCancelled) não somam faltas. As marcações salvas na Agenda atualizam estes relatórios."
                            } else {
                                "Aulas canceladas não somam faltas. As marcações salvas na Agenda atualizam estes relatórios."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Cores padronizadas por departamento · status de faltas em semáforo acessível.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }
            }

            if (adaptive.useTwoPaneLayout && activeDetail != null) {
                if (adaptive.foldPosture == CampusFoldPosture.BOOK_VERTICAL_HINGE) {
                    Spacer(modifier = Modifier.width(adaptive.hingeWidthDp.coerceAtLeast(16).dp))
                }
                DisciplineDetailSidePane(
                    detail = activeDetail,
                    scheduleSlots = uiState.activeDetailSlots,
                    absenceHistory = uiState.activeDetailHistory,
                    viewModel = viewModel,
                    onOpenLocationInMap = onOpenLocationInMap,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(min = 340.dp, max = 480.dp)
                        .fillMaxHeight()
                )
            }
        }

        DisciplinesModalOverlays(
            repository = repository,
            uiState = uiState,
            adaptive = adaptive,
            showCurriculumMatrix = showCurriculumMatrix,
            onDismissCurriculumMatrix = { showCurriculumMatrix = false },
            viewModel = viewModel,
            onOpenLocationInMap = onOpenLocationInMap
        )

        if (showFilterSheet) {
            DisciplinesFilterBottomSheet(
                selectedDepartmentId = uiState.selectedDepartmentId,
                departments = uiState.departments,
                selectedSemester = uiState.selectedSemester,
                availableSemesters = uiState.availableSemesters,
                layoutMode = layoutMode,
                onSelectDepartment = { viewModel.selectDepartment(it) },
                onSelectSemester = { viewModel.selectSemester(it) },
                onSelectLayoutMode = { mode ->
                    layoutMode = mode
                    CampusRepositoryHolder.saveDisciplinesLayoutMode(context, mode)
                },
                onDismiss = { showFilterSheet = false }
            )
        }
    }
}
