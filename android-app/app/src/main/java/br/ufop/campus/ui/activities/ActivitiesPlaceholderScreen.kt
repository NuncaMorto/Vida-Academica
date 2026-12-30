package br.ufop.campus.ui.activities

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.ufop.campus.core.ffi.AssessmentWithCourse
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.DisciplineDetail
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSearchWithFilterBar
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.disciplines.DisciplineDetailBottomSheet
import br.ufop.campus.ui.theme.CampusWindowWidthClass
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.accessibleTextColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch

@Composable
fun ActivitiesPlaceholderScreen(
    repository: CampusCoreRepository,
    modifier: Modifier = Modifier,
    embeddedInStudies: Boolean = false,
    addDeadlineNonce: Int = 0,
    onAddDeadlineConsumed: () -> Unit = {},
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null
) {
    val isDark = LocalCampusThemeController.current.isDark
    val adaptive = LocalCampusAdaptiveLayout.current
    val a11y = LocalCampusAccessibility.current.settings
    val minTouchTarget = campusTouchTargetSize()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun showActionErrorSnackbar(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
        }
    }

    fun showActionFeedbackSnackbar(
        message: String,
        actionLabel: String? = null,
        duration: SnackbarDuration = SnackbarDuration.Short,
        onAction: (() -> Unit)? = null
    ) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                withDismissAction = actionLabel == null,
                duration = duration
            )
            if (result == SnackbarResult.ActionPerformed && onAction != null) {
                onAction()
            }
        }
    }

    fun handleToggleAssessmentCompleted(
        assessmentId: String,
        nextCompleted: Boolean,
        titleForFeedback: String? = null
    ) {
        runCatching {
            repository.toggleAssessmentCompleted(
                assessmentId = assessmentId,
                completed = nextCompleted
            )
        }.onSuccess {
            if (!titleForFeedback.isNullOrBlank()) {
                val feedbackMsg = if (nextCompleted) {
                    "\"$titleForFeedback\" marcada como concluída"
                } else {
                    "\"$titleForFeedback\" reaberta"
                }
                showActionFeedbackSnackbar(
                    message = feedbackMsg,
                    actionLabel = "Desfazer",
                    duration = SnackbarDuration.Long,
                    onAction = {
                        runCatching {
                            repository.toggleAssessmentCompleted(
                                assessmentId = assessmentId,
                                completed = !nextCompleted
                            )
                        }.onFailure { revertErr ->
                            showActionErrorSnackbar(
                                revertErr.message?.takeIf { it.isNotBlank() }
                                    ?: "Não foi possível desfazer a alteração."
                            )
                        }
                    }
                )
            }
        }.onFailure { err ->
            showActionErrorSnackbar(
                err.message?.takeIf { it.isNotBlank() }
                    ?: "Não foi possível atualizar o status da avaliação."
            )
        }
    }

    val mutationVersion by repository.mutationVersion.collectAsStateWithLifecycle()
    val activeSemester = remember(mutationVersion) {
        repository.getStudentProfile().activeSemester.ifBlank { "2026.2" }
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTypesList by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val selectedTypes = remember(selectedTypesList) { selectedTypesList.toSet() }
    var onlyCompleted by rememberSaveable { mutableStateOf(false) }
    var selectedFilterCourseIdsList by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val selectedFilterCourseIds = remember(selectedFilterCourseIdsList) { selectedFilterCourseIdsList.toSet() }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var activeAssessmentDetailId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeCourseDetailId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCreateAssessmentSheet by rememberSaveable { mutableStateOf(false) }
    var emptyCoursesNotice by remember { mutableStateOf(false) }

    val allSemesterEntries = remember(mutationVersion, activeSemester) {
        repository.listAllAssessments(semester = activeSemester, kindFilter = null)
    }

    val disciplines = remember(mutationVersion, activeSemester) {
        repository.listDisciplines(semester = activeSemester, departmentId = null)
    }

    LaunchedEffect(addDeadlineNonce) {
        if (addDeadlineNonce > 0) {
            if (disciplines.isEmpty()) {
                emptyCoursesNotice = true
            } else {
                emptyCoursesNotice = false
                showCreateAssessmentSheet = true
            }
            onAddDeadlineConsumed()
        }
    }
    val courseCodeById = remember(disciplines) {
        disciplines.associate { it.courseId to it.code.trim() }
    }

    val filteredEntries = remember(
        allSemesterEntries,
        selectedTypes,
        onlyCompleted,
        selectedFilterCourseIds,
        searchQuery,
        courseCodeById
    ) {
        filterActivityEntries(
            entries = allSemesterEntries,
            selectedTypes = selectedTypes,
            onlyCompleted = onlyCompleted,
            selectedCourseIds = selectedFilterCourseIds,
            searchQuery = searchQuery,
            courseCodeById = courseCodeById
        )
    }
    val typeFilterLabel = remember(selectedTypes, onlyCompleted, searchQuery) {
        val trimmedQuery = searchQuery.trim()
        if (trimmedQuery.isNotEmpty()) trimmedQuery else formatActivityTypeFilterLabel(selectedTypes, onlyCompleted)
    }
    val activeFilterCount = countActiveActivityFilters(
        selectedTypes = selectedTypes,
        onlyCompleted = onlyCompleted,
        selectedCourseIds = selectedFilterCourseIds
    )

    val activeAssessmentEntry: AssessmentWithCourse? = remember(
        activeAssessmentDetailId,
        allSemesterEntries
    ) {
        activeAssessmentDetailId?.let { id ->
            allSemesterEntries.find { it.assessment.id == id }
        }
    }

    val activeDetail: DisciplineDetail? = remember(activeCourseDetailId, mutationVersion) {
        activeCourseDetailId?.let { id ->
            runCatching { repository.getDisciplineDetail(id) }.getOrNull()
        }
    }

    val pendingCount = allSemesterEntries.count { !it.assessment.completed }
    val completedCount = allSemesterEntries.count { it.assessment.completed }
    val useTwoColumnCards = adaptive.widthClass != CampusWindowWidthClass.COMPACT
    val horizonGroups = remember(filteredEntries) {
        partitionPendingActivitiesByHorizon(filteredEntries)
    }
    val completedMatchingEntries = remember(filteredEntries) {
        filteredEntries.filter { it.assessment.completed }
    }
    var completedSectionExpanded by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxHeight()
                .then(
                    if (adaptive.widthClass != CampusWindowWidthClass.COMPACT) {
                        Modifier
                            .widthIn(max = 960.dp)
                            .fillMaxWidth()
                    } else {
                        Modifier.fillMaxSize()
                    }
                ),
            contentPadding = PaddingValues(
                start = CampusSpacing.Xl,
                end = CampusSpacing.Xl,
                top = if (embeddedInStudies) CampusSpacing.Sm else CampusSpacing.Xl,
                bottom = (adaptive.bottomContentPaddingDp + 52).dp
            ),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            if (!embeddedInStudies) {
                item(key = "activities_header") {
                    ActivitiesHeader(
                        activeSemester = activeSemester,
                        pendingCount = pendingCount,
                        completedCount = completedCount,
                        largeTouchTargets = a11y.largeTouchTargets,
                        minTouchTarget = minTouchTarget,
                        onNewDeadlineClick = {
                            if (disciplines.isEmpty()) {
                                emptyCoursesNotice = true
                            } else {
                                emptyCoursesNotice = false
                                showCreateAssessmentSheet = true
                            }
                        }
                    )
                }
            }

            if (emptyCoursesNotice && disciplines.isEmpty()) {
                item(key = "activities_empty_courses_banner") {
                    ActivitiesEmptyCoursesBanner()
                }
            }

            item(key = "activities_filter_bar") {
                CampusSearchWithFilterBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Buscar atividade, disciplina ou tipo...",
                    activeFilterCount = activeFilterCount,
                    onOpenFilters = { showFilterSheet = true },
                    searchContentDescription = "Buscar atividade, disciplina ou tipo"
                )
            }

            if (filteredEntries.isEmpty()) {
                item(key = "activities_empty_state") {
                    ActivitiesEmptyStateCard(
                        hasDisciplines = disciplines.isNotEmpty(),
                        typeFilterLabel = typeFilterLabel
                    )
                }
            } else if (onlyCompleted) {
                if (useTwoColumnCards) {
                    val completedRows = filteredEntries.chunked(2)
                    items(
                        items = completedRows,
                        key = { row -> "act_onlydone_row_${row.joinToString("_") { it.assessment.id }}" }
                    ) { rowEntries ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                    fadeOutSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                    placementSpec = CampusMotion.spatialSnappy(a11y.reduceMotion)
                                ),
                            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md),
                            verticalAlignment = Alignment.Top
                        ) {
                            rowEntries.forEach { entry ->
                                Box(modifier = Modifier.weight(1f)) {
                                    ConsolidatedAssessmentCard(
                                        entry = entry,
                                        courseCode = courseCodeById[entry.assessment.courseId].orEmpty(),
                                        isDark = isDark,
                                        minTouchTarget = minTouchTarget,
                                        onToggleCompleted = {
                                            handleToggleAssessmentCompleted(
                                                assessmentId = entry.assessment.id,
                                                nextCompleted = !entry.assessment.completed,
                                                titleForFeedback = entry.assessment.title
                                            )
                                        },
                                        onClick = { activeAssessmentDetailId = entry.assessment.id }
                                    )
                                }
                            }
                            if (rowEntries.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    item(
                        key = "onlydone_grouped_list",
                        contentType = "activities_grouped_list"
                    ) {
                        CampusGroupedList(
                            items = filteredEntries,
                            showDividers = false,
                            itemSpacing = 4.dp,
                            contentPadding = PaddingValues(vertical = CampusSpacing.Sm),
                            modifier = Modifier.animateItem(
                                fadeInSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                fadeOutSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                placementSpec = CampusMotion.spatialSnappy(a11y.reduceMotion)
                            )
                        ) { _, entry ->
                            ConsolidatedAssessmentGroupedRow(
                                entry = entry,
                                courseCode = courseCodeById[entry.assessment.courseId].orEmpty(),
                                isDark = isDark,
                                minTouchTarget = minTouchTarget,
                                onToggleCompleted = {
                                    handleToggleAssessmentCompleted(
                                        assessmentId = entry.assessment.id,
                                        nextCompleted = !entry.assessment.completed,
                                        titleForFeedback = entry.assessment.title
                                    )
                                },
                                onClick = { activeAssessmentDetailId = entry.assessment.id }
                            )
                        }
                    }
                }
            } else {
                horizonGroups.forEach { group ->
                    item(key = "horizon_header_${group.horizon.name}") {
                        Box(
                            modifier = Modifier.animateItem(
                                fadeInSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                fadeOutSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                placementSpec = CampusMotion.spatialSnappy(a11y.reduceMotion)
                            )
                        ) {
                            ActivitiesHorizonHeader(
                                horizon = group.horizon,
                                label = group.label,
                                count = group.items.size,
                                isDark = isDark
                            )
                        }
                    }
                    if (useTwoColumnCards) {
                        val rows = group.items.chunked(2)
                        items(
                            items = rows,
                            key = { row -> "hz_${group.horizon.name}_${row.joinToString("_") { it.assessment.id }}" }
                        ) { rowEntries ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                        fadeOutSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                        placementSpec = CampusMotion.spatialSnappy(a11y.reduceMotion)
                                    ),
                                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md),
                                verticalAlignment = Alignment.Top
                            ) {
                                rowEntries.forEach { entry ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        ConsolidatedAssessmentCard(
                                            entry = entry,
                                            courseCode = courseCodeById[entry.assessment.courseId].orEmpty(),
                                            isDark = isDark,
                                            minTouchTarget = minTouchTarget,
                                            onToggleCompleted = {
                                                handleToggleAssessmentCompleted(
                                                    assessmentId = entry.assessment.id,
                                                    nextCompleted = !entry.assessment.completed,
                                                    titleForFeedback = entry.assessment.title
                                                )
                                            },
                                            onClick = { activeAssessmentDetailId = entry.assessment.id }
                                        )
                                    }
                                }
                                if (rowEntries.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        item(
                            key = "hz_group_${group.horizon.name}",
                            contentType = "activities_grouped_list"
                        ) {
                            CampusGroupedList(
                                items = group.items,
                                showDividers = false,
                                itemSpacing = 4.dp,
                                contentPadding = PaddingValues(vertical = CampusSpacing.Sm),
                                modifier = Modifier.animateItem(
                                    fadeInSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                    fadeOutSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                    placementSpec = CampusMotion.spatialSnappy(a11y.reduceMotion)
                                )
                            ) { _, entry ->
                                ConsolidatedAssessmentGroupedRow(
                                    entry = entry,
                                    courseCode = courseCodeById[entry.assessment.courseId].orEmpty(),
                                    isDark = isDark,
                                    minTouchTarget = minTouchTarget,
                                    onToggleCompleted = {
                                        handleToggleAssessmentCompleted(
                                            assessmentId = entry.assessment.id,
                                            nextCompleted = !entry.assessment.completed,
                                            titleForFeedback = entry.assessment.title
                                        )
                                    },
                                    onClick = { activeAssessmentDetailId = entry.assessment.id }
                                )
                            }
                        }
                    }
                }

                if (completedMatchingEntries.isNotEmpty()) {
                    item(key = "completed_collapse_header") {
                        Spacer(modifier = Modifier.height(4.dp))
                        ActivitiesCompletedCollapseHeader(
                            count = completedMatchingEntries.size,
                            expanded = completedSectionExpanded,
                            isDark = isDark,
                            minTouchTarget = minTouchTarget,
                            onToggle = { completedSectionExpanded = !completedSectionExpanded }
                        )
                    }
                    item(
                        key = "completed_collapse_body",
                        contentType = "activities_completed_body"
                    ) {
                        AnimatedVisibility(
                            visible = completedSectionExpanded,
                            enter = CampusMotion.expandFadeEnter(a11y.reduceMotion),
                            exit = CampusMotion.shrinkFadeExit(a11y.reduceMotion)
                        ) {
                            if (useTwoColumnCards) {
                                val doneRows = completedMatchingEntries.chunked(2)
                                Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)) {
                                    doneRows.forEach { rowEntries ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            rowEntries.forEach { entry ->
                                                Box(modifier = Modifier.weight(1f)) {
                                                    ConsolidatedAssessmentCard(
                                                        entry = entry,
                                                        courseCode = courseCodeById[entry.assessment.courseId].orEmpty(),
                                                        isDark = isDark,
                                                        minTouchTarget = minTouchTarget,
                                                        onToggleCompleted = {
                                                            handleToggleAssessmentCompleted(
                                                                assessmentId = entry.assessment.id,
                                                                nextCompleted = !entry.assessment.completed,
                                                                titleForFeedback = entry.assessment.title
                                                            )
                                                        },
                                                        onClick = { activeAssessmentDetailId = entry.assessment.id }
                                                    )
                                                }
                                            }
                                            if (rowEntries.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            } else {
                                CampusGroupedList(
                                    items = completedMatchingEntries,
                                    showDividers = false,
                                    itemSpacing = 4.dp,
                                    contentPadding = PaddingValues(vertical = CampusSpacing.Sm)
                                ) { _, entry ->
                                    ConsolidatedAssessmentGroupedRow(
                                        entry = entry,
                                        courseCode = courseCodeById[entry.assessment.courseId].orEmpty(),
                                        isDark = isDark,
                                        minTouchTarget = minTouchTarget,
                                        onToggleCompleted = {
                                            handleToggleAssessmentCompleted(
                                                assessmentId = entry.assessment.id,
                                                nextCompleted = !entry.assessment.completed,
                                                titleForFeedback = entry.assessment.title
                                            )
                                        },
                                        onClick = { activeAssessmentDetailId = entry.assessment.id }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "activities_footer") {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Toque em uma avaliação para editar data, horário ou título, excluir ou marcar como concluída.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Spacer(modifier = Modifier.navigationBarsPadding())
            }
        }

        // Snackbar escura editorial (Opção A) para ações, exclusão com Desfazer e importação de plano
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = CampusSpacing.Lg, end = CampusSpacing.Lg, bottom = 112.dp)
        ) { snackbarData ->
            val darkSnackbarBg = if (isDark) Color(0xFF282325) else Color(0xFF1F1C1E)
            val actionAccent = accessibleTextColor(
                baseColor = MaterialTheme.colorScheme.primary,
                isDarkSurface = true,
                surfaceColor = darkSnackbarBg
            )
            Surface(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = CampusRadius.ControlShape,
                color = darkSnackbarBg,
                contentColor = Color.White,
                border = if (isDark || a11y.highContrastMode) {
                    BorderStroke(1.dp, Color.White.copy(alpha = if (a11y.highContrastMode) 0.45f else 0.14f))
                } else {
                    null
                },
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = CampusSpacing.Lg,
                            end = CampusSpacing.Sm,
                            top = 10.dp,
                            bottom = 10.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    Text(
                        text = snackbarData.visuals.message,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val actionLabel = snackbarData.visuals.actionLabel
                    if (!actionLabel.isNullOrBlank()) {
                        TextButton(
                            onClick = { snackbarData.performAction() },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = actionAccent
                            )
                        }
                    } else if (snackbarData.visuals.withDismissAction) {
                        IconButton(
                            onClick = { snackbarData.dismiss() },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Fechar aviso",
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        if (activeAssessmentEntry != null) {
            AssessmentDetailBottomSheet(
                entry = activeAssessmentEntry,
                disciplines = disciplines,
                onDismiss = { activeAssessmentDetailId = null },
                onToggleCompleted = { completed ->
                    handleToggleAssessmentCompleted(
                        assessmentId = activeAssessmentEntry.assessment.id,
                        nextCompleted = completed,
                        titleForFeedback = activeAssessmentEntry.assessment.title
                    )
                },
                onSaveEdit = { courseId, title, kind, dueDate, dueTime, completed ->
                    runCatching {
                        repository.updateAssessment(
                            assessmentId = activeAssessmentEntry.assessment.id,
                            courseId = courseId,
                            title = title,
                            kind = kind,
                            dueDate = dueDate,
                            dueTime = dueTime,
                            completed = completed
                        )
                    }.onFailure { err ->
                        showActionErrorSnackbar(
                            err.message?.takeIf { it.isNotBlank() }
                                ?: "Não foi possível salvar as alterações da avaliação."
                        )
                    }
                },
                onDelete = {
                    val deletedItem = activeAssessmentEntry.assessment
                    runCatching {
                        repository.deleteAssessment(deletedItem.id)
                    }.onSuccess {
                        activeAssessmentDetailId = null
                        showActionFeedbackSnackbar(
                            message = "Avaliação \"${deletedItem.title}\" excluída",
                            actionLabel = "Desfazer",
                            duration = SnackbarDuration.Long,
                            onAction = {
                                runCatching {
                                    val restored = repository.createAssessment(
                                        courseId = deletedItem.courseId,
                                        title = deletedItem.title,
                                        kind = deletedItem.kind,
                                        dueDate = deletedItem.dueDate,
                                        dueTime = deletedItem.dueTime
                                    )
                                    if (deletedItem.completed) {
                                        repository.toggleAssessmentCompleted(restored.id, true)
                                    }
                                }.onFailure { restoreErr ->
                                    showActionErrorSnackbar(
                                        restoreErr.message?.takeIf { it.isNotBlank() }
                                            ?: "Não foi possível restaurar a avaliação."
                                    )
                                }
                            }
                        )
                    }.onFailure { err ->
                        showActionErrorSnackbar(
                            err.message?.takeIf { it.isNotBlank() }
                                ?: "Não foi possível excluir \"${deletedItem.title}\"."
                        )
                    }
                },
                onOpenDiscipline = {
                    val targetCourseId = activeAssessmentEntry.assessment.courseId
                    activeAssessmentDetailId = null
                    activeCourseDetailId = targetCourseId
                }
            )
        }

        if (activeDetail != null) {
            val detailCourseId = activeDetail.summary.courseId
            DisciplineDetailBottomSheet(
                detail = activeDetail,
                onDismiss = { activeCourseDetailId = null },
                onSaveNotes = { notes ->
                    scope.launch(Dispatchers.IO + NonCancellable) {
                        runCatching {
                            repository.updateDisciplineNotes(
                                courseId = detailCourseId,
                                notes = notes
                            )
                        }
                    }
                },
                onToggleAssessmentCompleted = { assessmentId, completed ->
                    handleToggleAssessmentCompleted(
                        assessmentId = assessmentId,
                        nextCompleted = completed
                    )
                },
                onCreateAssessment = { title, kind, dueDate, dueTime ->
                    runCatching {
                        repository.createAssessment(
                            courseId = activeDetail.summary.courseId,
                            title = title,
                            kind = kind,
                            dueDate = dueDate,
                            dueTime = dueTime
                        )
                    }.onFailure { err ->
                        showActionErrorSnackbar(
                            err.message?.takeIf { it.isNotBlank() }
                                ?: "Não foi possível criar a avaliação."
                        )
                    }
                },
                onDeleteAssessment = { assessmentId ->
                    runCatching {
                        repository.deleteAssessment(assessmentId)
                    }.onFailure { err ->
                        showActionErrorSnackbar(
                            err.message?.takeIf { it.isNotBlank() }
                                ?: "Não foi possível excluir a avaliação."
                        )
                    }
                },
                onUpdateCourseDetails = { name, professor, departmentId, workloadHours ->
                    repository.updateCourse(
                        courseId = activeDetail.summary.courseId,
                        name = name,
                        professor = professor,
                        departmentId = departmentId,
                        workloadHours = workloadHours
                    )
                },
                onUpdateAssessment = { assessmentId, courseId, title, kind, dueDate, dueTime, completed ->
                    repository.updateAssessment(
                        assessmentId = assessmentId,
                        courseId = courseId,
                        title = title,
                        kind = kind,
                        dueDate = dueDate,
                        dueTime = dueTime,
                        completed = completed
                    )
                },
                onOpenLocationInMap = onOpenLocationInMap
            )
        }

        if (showFilterSheet) {
            ActivitiesFilterBottomSheet(
                selectedTypes = selectedTypes,
                onlyCompleted = onlyCompleted,
                disciplines = disciplines,
                selectedFilterCourseIds = selectedFilterCourseIds,
                onToggleTypeFilter = { typeKey ->
                    selectedTypesList = if (typeKey in selectedTypes) {
                        selectedTypesList.filterNot { it == typeKey }
                    } else {
                        (selectedTypesList + typeKey).distinct()
                    }
                },
                onToggleOnlyCompleted = {
                    onlyCompleted = !onlyCompleted
                },
                onToggleCourseId = { courseId ->
                    selectedFilterCourseIdsList = if (courseId in selectedFilterCourseIds) {
                        selectedFilterCourseIdsList.filterNot { it == courseId }
                    } else {
                        (selectedFilterCourseIdsList + courseId).distinct()
                    }
                },
                onClearCourseIds = {
                    selectedFilterCourseIdsList = emptyList()
                },
                onClearAllFilters = {
                    selectedTypesList = emptyList()
                    onlyCompleted = false
                    selectedFilterCourseIdsList = emptyList()
                },
                onDismiss = { showFilterSheet = false }
            )
        }

        if (showCreateAssessmentSheet && disciplines.isNotEmpty()) {
            CreateAssessmentBottomSheet(
                repository = repository,
                semester = activeSemester,
                disciplines = disciplines,
                initialCourseId = selectedFilterCourseIds.firstOrNull() ?: disciplines.first().courseId,
                onDismiss = { showCreateAssessmentSheet = false },
                onSyllabusImported = { message, _ ->
                    showCreateAssessmentSheet = false
                    showActionFeedbackSnackbar(
                        message = message,
                        duration = SnackbarDuration.Long
                    )
                },
                onSave = { courseId, title, kind, dueDate, dueTime ->
                    runCatching {
                        repository.createAssessment(
                            courseId = courseId,
                            title = title,
                            kind = kind,
                            dueDate = dueDate,
                            dueTime = dueTime
                        )
                    }.onFailure { err ->
                        showActionErrorSnackbar(
                            err.message?.takeIf { it.isNotBlank() }
                                ?: "Não foi possível salvar a avaliação."
                        )
                    }
                    showCreateAssessmentSheet = false
                }
            )
        }
    }
}
