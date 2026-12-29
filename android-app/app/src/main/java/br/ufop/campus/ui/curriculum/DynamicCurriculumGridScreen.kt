package br.ufop.campus.ui.curriculum

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.ufop.campus.core.curriculum.DynamicCourseEvaluation
import br.ufop.campus.core.curriculum.DynamicCourseNode
import br.ufop.campus.core.curriculum.DynamicCurriculumCatalog
import br.ufop.campus.core.curriculum.DynamicCurriculumMatrix
import br.ufop.campus.core.curriculum.DynamicGridEngine
import br.ufop.campus.core.curriculum.DynamicGridPeriodCompletionResult
import br.ufop.campus.core.curriculum.DynamicGridSummary
import br.ufop.campus.core.curriculum.DynamicGridToggleAction
import br.ufop.campus.core.curriculum.UfopCurriculumCatalog
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.LocalCampusThemeController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class DynamicGridFeedbackState(
    val message: String,
    val isBlockedWarning: Boolean
)

private data class DynamicGridBoardSnapshot(
    val matrixId: String,
    val completedCodes: Set<String>,
    val summary: DynamicGridSummary,
    val evaluations: Map<String, DynamicCourseEvaluation>
)

private fun buildBoardSnapshot(
    matrix: DynamicCurriculumMatrix,
    sanitizedCompletedCodes: Set<String>
): DynamicGridBoardSnapshot {
    return DynamicGridBoardSnapshot(
        matrixId = matrix.id,
        completedCodes = sanitizedCompletedCodes,
        summary = DynamicGridEngine.summarize(
            matrix = matrix,
            completedCodes = sanitizedCompletedCodes,
            alreadySanitized = true
        ),
        evaluations = DynamicGridEngine.evaluateAll(
            matrix = matrix,
            completedCodes = sanitizedCompletedCodes
        )
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun DynamicCurriculumGridScreen(
    repository: CampusCoreRepository,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
    backContentDescription: String = "Voltar",
    enableBackHandler: Boolean = true
) {
    val context = LocalContext.current
    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val adaptive = LocalCampusAdaptiveLayout.current
    val coroutineScope = rememberCoroutineScope()
    val gridActionMutex = remember { Mutex() }

    val mutationVersion by repository.mutationVersion.collectAsStateWithLifecycle()
    val studentProfile = remember(repository, mutationVersion) { repository.getStudentProfile() }
    val creReport = remember(repository, mutationVersion) { repository.getAcademicCreReport() }
    val catalogCourses by produceState(
        initialValue = UfopCurriculumCatalog.peekCachedCourses().orEmpty(),
        key1 = context
    ) {
        if (value.isEmpty()) {
            value = withContext(Dispatchers.IO) {
                UfopCurriculumCatalog.getAllCourses(context)
            }
        }
    }
    val availableMatrices by produceState(
        initialValue = DynamicCurriculumCatalog.peekBuiltMatrices(catalogCourses)
            ?: DynamicCurriculumCatalog.curatedMatrices,
        key1 = catalogCourses
    ) {
        val cached = DynamicCurriculumCatalog.peekBuiltMatrices(catalogCourses)
        value = cached ?: withContext(Dispatchers.Default) {
            DynamicCurriculumCatalog.buildAllMatrices(catalogCourses)
        }
    }
    val autoResolution = remember(
        studentProfile.courseName,
        studentProfile.registrationNumber,
        studentProfile.campusName,
        creReport.semesters,
        catalogCourses
    ) {
        val earliestSemester = creReport.semesters
            .mapNotNull { it.semester.trim().takeIf { s -> s.isNotEmpty() } }
            .minByOrNull { raw ->
                DynamicCurriculumCatalog.parseSemesterTerm(raw)
                    ?.let { (year, sem) -> year * 10 + sem }
                    ?: Int.MAX_VALUE
            }
        val preferredVersion = catalogCourses.takeIf { it.isNotEmpty() }?.let { courses ->
            UfopCurriculumCatalog.findCourse(courses, studentProfile.courseName, studentProfile.campusName)
                ?.code
                ?.let { code -> repository.getSelectedCurriculumVersion(code) }
        }
        DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = studentProfile.courseName,
            registrationNumber = studentProfile.registrationNumber,
            earliestTranscriptSemester = earliestSemester,
            catalogCourses = catalogCourses,
            campusHint = studentProfile.campusName,
            preferredCurriculumVersion = preferredVersion
        )
    }

    val transcriptApprovedCodes = remember(creReport) {
        DynamicCurriculumCatalog.extractApprovedTranscriptCodes(creReport)
    }

    var selectedMatrixId by rememberSaveable(autoResolution.matrix.id) {
        mutableStateOf(autoResolution.matrix.id)
    }
    val activeMatrix = remember(selectedMatrixId, autoResolution, availableMatrices) {
        if (selectedMatrixId.equals(autoResolution.matrix.id, ignoreCase = true)) {
            autoResolution.matrix
        } else {
            availableMatrices.firstOrNull { matrix ->
                matrix.id.equals(selectedMatrixId, ignoreCase = true) ||
                    matrix.legacyIds.any { it.equals(selectedMatrixId, ignoreCase = true) }
            }
                ?: DynamicCurriculumCatalog.findById(selectedMatrixId, catalogCourses)
                ?: availableMatrices.firstOrNull()
                ?: DynamicCurriculumCatalog.defaultMatrix
        }
    }

    var isHorizontal by rememberSaveable {
        mutableStateOf(CampusRepositoryHolder.loadDynamicGridIsHorizontal(context))
    }
    var isHeaderCollapsed by rememberSaveable(isHorizontal) { mutableStateOf(isHorizontal) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showMatrixPickerDialog by remember { mutableStateOf(false) }
    var pendingPeriodCompletion by remember { mutableStateOf<DynamicGridPeriodCompletionResult?>(null) }
    var feedbackState by remember { mutableStateOf<DynamicGridFeedbackState?>(null) }

    // Em smartphones compactos, Horizontal rotaciona para paisagem e Vertical restaura retrato;
    // em tablets, dobráveis abertos e Split Screen, mantém rotação livre e alterna apenas o eixo da grade.
    LaunchedEffect(context, isHorizontal, adaptive.shouldForceScreenOrientation) {
        val activity = context.findActivity() ?: return@LaunchedEffect
        if (adaptive.shouldForceScreenOrientation) {
            activity.requestedOrientation = if (isHorizontal) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        } else if (activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(context) {
        val activity = context.findActivity()
        onDispose {
            if (activity != null &&
                !activity.isChangingConfigurations &&
                activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val handleDismiss: () -> Unit = {
        val activity = context.findActivity()
        if (activity != null && activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDismiss()
    }

    BackHandler(enabled = enableBackHandler, onBack = handleDismiss)

    var boardSnapshot by remember(activeMatrix.id) {
        val initialSanitized = DynamicGridEngine.sanitizeCompleted(
            matrix = activeMatrix,
            completedCodes = DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(activeMatrix) { id ->
                repository.getDynamicGridCompletedCodes(id)
            }
        )
        mutableStateOf(buildBoardSnapshot(activeMatrix, initialSanitized))
    }

    LaunchedEffect(autoResolution, transcriptApprovedCodes, activeMatrix.id) {
        if (autoResolution.isCourseMatched && transcriptApprovedCodes.isNotEmpty()) {
            val synced = withContext(Dispatchers.Default) {
                gridActionMutex.withLock {
                    DynamicCurriculumCatalog.syncTranscriptApprovedCodesIfNeeded(
                        repository = repository,
                        resolution = autoResolution,
                        creReport = creReport
                    )
                }
            }
            if (activeMatrix.id == autoResolution.matrix.id && synced != boardSnapshot.completedCodes) {
                val updatedSnapshot = withContext(Dispatchers.Default) {
                    buildBoardSnapshot(activeMatrix, synced)
                }
                boardSnapshot = updatedSnapshot
            }
        }
    }

    val completedCodes = boardSnapshot.completedCodes
    val summary = boardSnapshot.summary
    val courseEvaluations = boardSnapshot.evaluations
    val activeSemester = studentProfile.activeSemester.ifBlank { "2026.2" }
    val enrolledCodes = remember(activeSemester, creReport, mutationVersion) {
        runCatching {
            repository.listDisciplines(semester = activeSemester, departmentId = null)
                .map { it.code.trim().uppercase() }
                .filter { it.isNotBlank() }
                .toSet()
        }.getOrDefault(emptySet())
    }
    val coursesByPeriod = remember(activeMatrix) {
        activeMatrix.courses.groupBy { it.period }
    }

    val handleCourseClick: (DynamicCourseNode) -> Unit = remember(activeMatrix, repository, transcriptApprovedCodes) {
        { node ->
            coroutineScope.launch {
                val outcome = withContext(Dispatchers.Default) {
                    gridActionMutex.withLock {
                        val currentCompleted = boardSnapshot.completedCodes
                        val result = DynamicGridEngine.toggleCourse(
                            matrix = activeMatrix,
                            courseCode = node.code,
                            currentCompleted = currentCompleted
                        )
                        when (result.action) {
                            DynamicGridToggleAction.MARKED_COMPLETED -> {
                                DynamicCurriculumCatalog.markTranscriptSyncHandledForMatrix(
                                    repository = repository,
                                    matrixId = activeMatrix.id,
                                    approvedTranscriptCodes = transcriptApprovedCodes
                                )
                                repository.saveDynamicGridCompletedCodes(
                                    activeMatrix.id,
                                    result.updatedCompletedCodes,
                                    legacyIdsToClear = activeMatrix.legacyIds
                                )
                                buildBoardSnapshot(activeMatrix, result.updatedCompletedCodes) to null
                            }
                            DynamicGridToggleAction.UNMARKED_WITH_CASCADE -> {
                                DynamicCurriculumCatalog.markTranscriptSyncHandledForMatrix(
                                    repository = repository,
                                    matrixId = activeMatrix.id,
                                    approvedTranscriptCodes = transcriptApprovedCodes
                                )
                                repository.saveDynamicGridCompletedCodes(
                                    activeMatrix.id,
                                    result.updatedCompletedCodes,
                                    legacyIdsToClear = activeMatrix.legacyIds
                                )
                                val banner = if (result.cascadeRemovedCodes.isNotEmpty()) {
                                    val depCount = result.cascadeRemovedCodes.size
                                    val depLabel = if (depCount == 1) "1 dependente" else "$depCount dependentes"
                                    DynamicGridFeedbackState(
                                        message = "Desmarcada com $depLabel: ${result.cascadeRemovedCodes.joinToString(", ")}",
                                        isBlockedWarning = false
                                    )
                                } else {
                                    null
                                }
                                buildBoardSnapshot(activeMatrix, result.updatedCompletedCodes) to banner
                            }
                            DynamicGridToggleAction.BLOCKED_BY_PREREQUISITES -> {
                                val missingDetails = buildList {
                                    if (result.missingPrerequisites.isNotEmpty()) {
                                        add(result.missingPrerequisites.joinToString(", "))
                                    }
                                    if (result.missingHours > 0) {
                                        add("${result.missingHours}h mínimas pendentes")
                                    }
                                }.joinToString(" e ").ifBlank { "pré-requisitos pendentes" }
                                null to DynamicGridFeedbackState(
                                    message = "Bloqueada · Conclua primeiro: $missingDetails",
                                    isBlockedWarning = true
                                )
                            }
                            DynamicGridToggleAction.NO_CHANGE -> null to null
                        }
                    }
                }
                outcome.first?.let { updatedSnapshot ->
                    boardSnapshot = updatedSnapshot
                }
                if (outcome.first != null || outcome.second != null) {
                    feedbackState = outcome.second
                }
            }
        }
    }

    val handlePeriodClick: (Int) -> Unit = remember(activeMatrix) {
        { period ->
            coroutineScope.launch {
                val preview = withContext(Dispatchers.Default) {
                    gridActionMutex.withLock {
                        DynamicGridEngine.completePeriod(
                            matrix = activeMatrix,
                            period = period,
                            currentCompleted = boardSnapshot.completedCodes
                        )
                    }
                }
                when {
                    preview.newlyCompletedCodes.isNotEmpty() -> {
                        pendingPeriodCompletion = preview
                    }
                    preview.blockedCodes.isNotEmpty() -> {
                        pendingPeriodCompletion = null
                        val blockedCount = preview.blockedCodes.size
                        val blockedLabel = if (blockedCount == 1) "disciplina bloqueada" else "disciplinas bloqueadas"
                        feedbackState = DynamicGridFeedbackState(
                            message = "${period}º Período sem disciplinas disponíveis · $blockedCount $blockedLabel por pré-requisitos ou carga horária mínima.",
                            isBlockedWarning = true
                        )
                    }
                    preview.alreadyCompletedCodes.isEmpty() -> {
                        pendingPeriodCompletion = null
                        feedbackState = DynamicGridFeedbackState(
                            message = "Nenhuma disciplina cadastrada no ${period}º Período.",
                            isBlockedWarning = false
                        )
                    }
                    else -> {
                        pendingPeriodCompletion = null
                        feedbackState = DynamicGridFeedbackState(
                            message = "Todas as disciplinas do ${period}º Período já estão concluídas.",
                            isBlockedWarning = false
                        )
                    }
                }
            }
        }
    }

    val handleToggleOrientation: (Boolean) -> Unit = { horizontal ->
        if (isHorizontal != horizontal) {
            isHorizontal = horizontal
            CampusRepositoryHolder.saveDynamicGridIsHorizontal(context, horizontal)
        }
    }

    val handleConfirmClear: () -> Unit = {
        showClearConfirmDialog = false
        pendingPeriodCompletion = null
        feedbackState = null
        coroutineScope.launch {
            val clearedSnapshot = withContext(Dispatchers.Default) {
                gridActionMutex.withLock {
                    DynamicCurriculumCatalog.markTranscriptSyncHandledForMatrix(
                        repository = repository,
                        matrixId = activeMatrix.id,
                        approvedTranscriptCodes = transcriptApprovedCodes
                    )
                    repository.saveDynamicGridCompletedCodes(
                        activeMatrix.id,
                        emptySet(),
                        legacyIdsToClear = activeMatrix.legacyIds
                    )
                    buildBoardSnapshot(activeMatrix, emptySet())
                }
            }
            boardSnapshot = clearedSnapshot
        }
    }

    val handleConfirmCompletePeriod: (DynamicGridPeriodCompletionResult) -> Unit = { preview ->
        pendingPeriodCompletion = null
        val newlyCount = preview.newlyCompletedCodes.size
        val newlyLabel = if (newlyCount == 1) "disciplina concluída" else "disciplinas concluídas"
        val blockedCount = preview.blockedCodes.size
        feedbackState = if (blockedCount > 0) {
            val blockedLabel = if (blockedCount == 1) "permanece bloqueada" else "permanecem bloqueadas"
            DynamicGridFeedbackState(
                message = "${preview.period}º Período: $newlyCount $newlyLabel · $blockedCount $blockedLabel por pré-requisitos ou carga horária mínima.",
                isBlockedWarning = false
            )
        } else {
            DynamicGridFeedbackState(
                message = "${preview.period}º Período concluído ($newlyCount $newlyLabel).",
                isBlockedWarning = false
            )
        }
        coroutineScope.launch {
            val updatedSnapshot = withContext(Dispatchers.Default) {
                gridActionMutex.withLock {
                    repository.saveDynamicGridCompletedCodes(
                        activeMatrix.id,
                        preview.updatedCompletedCodes,
                        legacyIdsToClear = activeMatrix.legacyIds
                    )
                    buildBoardSnapshot(activeMatrix, preview.updatedCompletedCodes)
                }
            }
            boardSnapshot = updatedSnapshot
        }
    }

    val controlHeight = if (a11y.largeTouchTargets) 48.dp else 40.dp
    val autoMatchNote = if (activeMatrix.id == autoResolution.matrix.id) {
        autoResolution.note
    } else {
        null
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            if (isHorizontal) {
                DynamicGridLandscapeToolbar(
                    matrix = activeMatrix,
                    summary = summary,
                    activeSemester = activeSemester,
                    isHorizontal = isHorizontal,
                    isCollapsed = isHeaderCollapsed,
                    controlHeight = controlHeight,
                    isDark = isDark,
                    highContrast = a11y.highContrastMode,
                    reduceMotion = a11y.reduceMotion,
                    autoMatchNote = autoMatchNote,
                    isAutoCourseMatched = autoResolution.isCourseMatched,
                    backContentDescription = backContentDescription,
                    onBack = handleDismiss,
                    onToggleCollapsed = { isHeaderCollapsed = !isHeaderCollapsed },
                    onOpenMatrixPicker = { showMatrixPickerDialog = true },
                    onSelectOrientation = handleToggleOrientation,
                    onRequestClear = { showClearConfirmDialog = true }
                )
            } else {
                DynamicGridPortraitTopBar(
                    backContentDescription = backContentDescription,
                    onBack = handleDismiss
                )

                DynamicGridSummaryCard(
                    matrix = activeMatrix,
                    summary = summary,
                    isHorizontal = isHorizontal,
                    isCollapsed = isHeaderCollapsed,
                    onToggleCollapsed = { isHeaderCollapsed = !isHeaderCollapsed },
                    onOpenMatrixPicker = { showMatrixPickerDialog = true },
                    onSelectOrientation = handleToggleOrientation,
                    onRequestClear = { showClearConfirmDialog = true },
                    controlHeight = controlHeight,
                    autoMatchNote = autoMatchNote,
                    isAutoCourseMatched = autoResolution.isCourseMatched,
                    isDark = isDark,
                    largeTouchTargets = a11y.largeTouchTargets,
                    highContrast = a11y.highContrastMode,
                    reduceMotion = a11y.reduceMotion,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            feedbackState?.let { banner ->
                DynamicGridFeedbackBanner(
                    state = banner,
                    isDark = isDark,
                    onDismiss = { feedbackState = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            DynamicGridScrollableBoard(
                matrix = activeMatrix,
                coursesByPeriod = coursesByPeriod,
                completedCodes = completedCodes,
                enrolledCodes = enrolledCodes,
                courseEvaluations = courseEvaluations,
                isHorizontal = isHorizontal,
                isDark = isDark,
                highContrast = a11y.highContrastMode,
                fontScaleMultiplier = a11y.fontScaleMultiplier,
                bottomContentPadding = if (isHorizontal) 20.dp else 28.dp,
                onCourseClick = handleCourseClick,
                onPeriodClick = handlePeriodClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
    }

    if (showClearConfirmDialog) {
        DynamicGridClearConfirmDialog(
            completedCount = summary.completedCount,
            completedHours = summary.completedHours,
            courseName = activeMatrix.courseName,
            isDark = isDark,
            onConfirm = handleConfirmClear,
            onDismiss = { showClearConfirmDialog = false }
        )
    }

    pendingPeriodCompletion?.let { preview ->
        DynamicGridCompletePeriodConfirmDialog(
            result = preview,
            onConfirm = { handleConfirmCompletePeriod(preview) },
            onDismiss = { pendingPeriodCompletion = null }
        )
    }

    if (showMatrixPickerDialog) {
        DynamicMatrixPickerDialog(
            availableMatrices = availableMatrices,
            selectedMatrixId = activeMatrix.id,
            autoMatchedMatrixId = autoResolution.matrix.id.takeIf { autoResolution.isCourseMatched },
            highContrast = a11y.highContrastMode,
            onDismiss = { showMatrixPickerDialog = false },
            onSelectMatrix = { chosen ->
                selectedMatrixId = chosen.id
                showMatrixPickerDialog = false
                pendingPeriodCompletion = null
                feedbackState = null
            }
        )
    }
}

@Composable
private fun DynamicGridCompletePeriodConfirmDialog(
    result: DynamicGridPeriodCompletionResult,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val newlyCount = result.newlyCompletedCodes.size
    val newlyLine = if (newlyCount == 1) {
        "1 disciplina disponível será marcada como concluída."
    } else {
        "$newlyCount disciplinas disponíveis serão marcadas como concluídas."
    }
    val bodyMessage = if (result.blockedCodes.isNotEmpty()) {
        val blockedCount = result.blockedCodes.size
        val blockedLine = if (blockedCount == 1) {
            "1 disciplina permanecerá bloqueada por pré-requisitos ou carga horária mínima."
        } else {
            "$blockedCount disciplinas permanecerão bloqueadas por pré-requisitos ou carga horária mínima."
        }
        "$newlyLine\n\n$blockedLine"
    } else {
        newlyLine
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .safeDrawingPadding()
            .widthIn(max = 460.dp),
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Concluir o ${result.period}º Período?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = bodyMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Concluir",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
