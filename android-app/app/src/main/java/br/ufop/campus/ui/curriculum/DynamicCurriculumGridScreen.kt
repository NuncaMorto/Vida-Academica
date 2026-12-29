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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.ufop.campus.core.curriculum.DynamicCourseEvaluation
import br.ufop.campus.core.curriculum.DynamicCourseNode
import br.ufop.campus.core.curriculum.DynamicCourseOverride
import br.ufop.campus.core.curriculum.DynamicCourseStatus
import br.ufop.campus.core.curriculum.DynamicCurriculumCatalog
import br.ufop.campus.core.curriculum.DynamicCurriculumMatrix
import br.ufop.campus.core.curriculum.DynamicGridEngine
import br.ufop.campus.core.curriculum.DynamicGridPeriodCompletionResult
import br.ufop.campus.core.curriculum.DynamicGridRuleSettings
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
    sanitizedCompletedCodes: Set<String>,
    overrides: Map<String, DynamicCourseOverride> = emptyMap(),
    ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
): DynamicGridBoardSnapshot {
    return DynamicGridBoardSnapshot(
        matrixId = matrix.id,
        completedCodes = sanitizedCompletedCodes,
        summary = DynamicGridEngine.summarize(
            matrix = matrix,
            completedCodes = sanitizedCompletedCodes,
            overrides = overrides,
            ruleSettings = ruleSettings,
            alreadySanitized = true
        ),
        evaluations = DynamicGridEngine.evaluateAll(
            matrix = matrix,
            completedCodes = sanitizedCompletedCodes,
            overrides = overrides,
            ruleSettings = ruleSettings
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

    var didUserSelectMatrix by rememberSaveable { mutableStateOf(false) }
    var selectedMatrixId by rememberSaveable {
        mutableStateOf(autoResolution.matrix.id)
    }
    LaunchedEffect(autoResolution.matrix.id, didUserSelectMatrix) {
        if (!didUserSelectMatrix && !selectedMatrixId.equals(autoResolution.matrix.id, ignoreCase = true)) {
            selectedMatrixId = autoResolution.matrix.id
        }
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
    var showRulesSheet by remember { mutableStateOf(false) }
    var selectedCourseForSheet by remember { mutableStateOf<DynamicCourseNode?>(null) }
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
            selectedCourseForSheet = null
            showRulesSheet = false
            showMatrixPickerDialog = false
            showClearConfirmDialog = false
            pendingPeriodCompletion = null
            if (activity != null &&
                !activity.isChangingConfigurations &&
                activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val handleDismiss: () -> Unit = {
        selectedCourseForSheet = null
        showRulesSheet = false
        showMatrixPickerDialog = false
        showClearConfirmDialog = false
        pendingPeriodCompletion = null
        val activity = context.findActivity()
        if (activity != null && activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDismiss()
    }

    BackHandler(enabled = enableBackHandler, onBack = handleDismiss)

    var overridesByCode by remember(activeMatrix.id, repository) {
        mutableStateOf(repository.getDynamicGridCourseOverrides(activeMatrix.id))
    }
    var ruleSettings by remember(repository) {
        mutableStateOf(repository.getDynamicGridRuleSettings())
    }

    val currentMatrixId by rememberUpdatedState(activeMatrix.id)
    val latestCompletedByMatrix = remember { mutableMapOf<String, Set<String>>() }

    // Re-sync overrides/rules if external mutations occur (e.g., from SemesterPlanner)
    LaunchedEffect(activeMatrix.id, mutationVersion) {
        overridesByCode = repository.getDynamicGridCourseOverrides(activeMatrix.id)
        ruleSettings = repository.getDynamicGridRuleSettings()
    }

    // Higiene anti-bug de pop-ups presos ao trocar matriz
    LaunchedEffect(activeMatrix.id) {
        selectedCourseForSheet = null
        showRulesSheet = false
        showMatrixPickerDialog = false
        showClearConfirmDialog = false
        pendingPeriodCompletion = null
        feedbackState = null
    }

    var boardSnapshot by remember(activeMatrix.id) {
        val initialOverrides = repository.getDynamicGridCourseOverrides(activeMatrix.id)
        val initialRules = repository.getDynamicGridRuleSettings()
        val initialSanitized = DynamicGridEngine.sanitizeCompleted(
            matrix = activeMatrix,
            completedCodes = DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(activeMatrix) { id ->
                repository.getDynamicGridCompletedCodes(id)
            },
            overrides = initialOverrides,
            ruleSettings = initialRules
        )
        latestCompletedByMatrix[activeMatrix.id] = initialSanitized
        mutableStateOf(buildBoardSnapshot(activeMatrix, initialSanitized, initialOverrides, initialRules))
    }

    // Recalcula snapshot quando overrides ou regras mudam (centralizado sob gridActionMutex)
    LaunchedEffect(activeMatrix.id, overridesByCode, ruleSettings) {
        val targetMatrix = activeMatrix
        val targetOverrides = overridesByCode
        val targetRules = ruleSettings
        val recomputed = withContext(Dispatchers.Default) {
            gridActionMutex.withLock {
                val baseCompleted = latestCompletedByMatrix[targetMatrix.id]
                    ?: DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(targetMatrix) { id ->
                        repository.getDynamicGridCompletedCodes(id)
                    }
                val sanitized = DynamicGridEngine.sanitizeCompleted(
                    matrix = targetMatrix,
                    completedCodes = baseCompleted,
                    overrides = targetOverrides,
                    ruleSettings = targetRules
                )
                latestCompletedByMatrix[targetMatrix.id] = sanitized
                buildBoardSnapshot(targetMatrix, sanitized, targetOverrides, targetRules)
            }
        }
        if (currentMatrixId == targetMatrix.id) {
            boardSnapshot = recomputed
        }
    }

    LaunchedEffect(autoResolution, transcriptApprovedCodes, activeMatrix.id) {
        val targetMatrix = activeMatrix
        if (autoResolution.isCourseMatched && transcriptApprovedCodes.isNotEmpty() && targetMatrix.id == autoResolution.matrix.id) {
            val updatedSnapshot = withContext(Dispatchers.Default) {
                gridActionMutex.withLock {
                    val synced = DynamicCurriculumCatalog.syncTranscriptApprovedCodesIfNeeded(
                        repository = repository,
                        resolution = autoResolution,
                        creReport = creReport
                    )
                    val previous = latestCompletedByMatrix[targetMatrix.id]
                    if (previous != null && synced == previous) {
                        null
                    } else {
                        val freshOverrides = repository.getDynamicGridCourseOverrides(targetMatrix.id)
                        val freshRules = repository.getDynamicGridRuleSettings()
                        val sanitized = DynamicGridEngine.sanitizeCompleted(
                            matrix = targetMatrix,
                            completedCodes = synced,
                            overrides = freshOverrides,
                            ruleSettings = freshRules
                        )
                        latestCompletedByMatrix[targetMatrix.id] = sanitized
                        buildBoardSnapshot(targetMatrix, sanitized, freshOverrides, freshRules)
                    }
                }
            }
            if (updatedSnapshot != null && currentMatrixId == targetMatrix.id) {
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

    val handleCourseLongClick: (DynamicCourseNode) -> Unit = remember {
        { node -> selectedCourseForSheet = node }
    }

    val handleCourseClick: (DynamicCourseNode) -> Unit = remember(activeMatrix, repository, transcriptApprovedCodes, overridesByCode, ruleSettings) {
        { node ->
            val currentEval = boardSnapshot.evaluations[node.code.trim().uppercase()]
            // Toque simples em card bloqueado abre diretamente o painel de Detalhes/Requerimentos
            if (currentEval?.status == DynamicCourseStatus.LOCKED) {
                selectedCourseForSheet = node
            } else {
                val targetMatrix = activeMatrix
                coroutineScope.launch {
                    val outcome = withContext(Dispatchers.Default) {
                        gridActionMutex.withLock {
                            val currentCompleted = latestCompletedByMatrix[targetMatrix.id]
                                ?: DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(targetMatrix) { id ->
                                    repository.getDynamicGridCompletedCodes(id)
                                }
                            val freshOverrides = repository.getDynamicGridCourseOverrides(targetMatrix.id)
                            val freshRules = repository.getDynamicGridRuleSettings()
                            val result = DynamicGridEngine.toggleCourse(
                                matrix = targetMatrix,
                                courseCode = node.code,
                                currentCompleted = currentCompleted,
                                overrides = freshOverrides,
                                ruleSettings = freshRules
                            )
                            when (result.action) {
                                DynamicGridToggleAction.MARKED_COMPLETED -> {
                                    DynamicCurriculumCatalog.markTranscriptSyncHandledForMatrix(
                                        repository = repository,
                                        matrixId = targetMatrix.id,
                                        approvedTranscriptCodes = transcriptApprovedCodes
                                    )
                                    repository.saveDynamicGridCompletedCodes(
                                        targetMatrix.id,
                                        result.updatedCompletedCodes,
                                        legacyIdsToClear = targetMatrix.legacyIds
                                    )
                                    latestCompletedByMatrix[targetMatrix.id] = result.updatedCompletedCodes
                                    buildBoardSnapshot(targetMatrix, result.updatedCompletedCodes, freshOverrides, freshRules) to null
                                }
                                DynamicGridToggleAction.UNMARKED_WITH_CASCADE -> {
                                    DynamicCurriculumCatalog.markTranscriptSyncHandledForMatrix(
                                        repository = repository,
                                        matrixId = targetMatrix.id,
                                        approvedTranscriptCodes = transcriptApprovedCodes
                                    )
                                    repository.saveDynamicGridCompletedCodes(
                                        targetMatrix.id,
                                        result.updatedCompletedCodes,
                                        legacyIdsToClear = targetMatrix.legacyIds
                                    )
                                    latestCompletedByMatrix[targetMatrix.id] = result.updatedCompletedCodes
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
                                    buildBoardSnapshot(targetMatrix, result.updatedCompletedCodes, freshOverrides, freshRules) to banner
                                }
                                DynamicGridToggleAction.BLOCKED_BY_PREREQUISITES -> {
                                    null to null
                                }
                                DynamicGridToggleAction.NO_CHANGE -> null to null
                            }
                        }
                    }
                    if (currentMatrixId == targetMatrix.id) {
                        outcome.first?.let { updatedSnapshot ->
                            boardSnapshot = updatedSnapshot
                        }
                        if (outcome.first != null || outcome.second != null) {
                            feedbackState = outcome.second
                        }
                    }
                }
            }
        }
    }

    val handlePeriodClick: (Int) -> Unit = remember(activeMatrix, overridesByCode, ruleSettings) {
        { period ->
            val targetMatrix = activeMatrix
            coroutineScope.launch {
                val preview = withContext(Dispatchers.Default) {
                    gridActionMutex.withLock {
                        val currentCompleted = latestCompletedByMatrix[targetMatrix.id]
                            ?: DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(targetMatrix) { id ->
                                repository.getDynamicGridCompletedCodes(id)
                            }
                        val freshOverrides = repository.getDynamicGridCourseOverrides(targetMatrix.id)
                        val freshRules = repository.getDynamicGridRuleSettings()
                        DynamicGridEngine.completePeriod(
                            matrix = targetMatrix,
                            period = period,
                            currentCompleted = currentCompleted,
                            overrides = freshOverrides,
                            ruleSettings = freshRules
                        )
                    }
                }
                if (currentMatrixId != targetMatrix.id) return@launch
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
        val targetMatrix = activeMatrix
        coroutineScope.launch {
            val clearedSnapshot = withContext(Dispatchers.Default) {
                gridActionMutex.withLock {
                    DynamicCurriculumCatalog.markTranscriptSyncHandledForMatrix(
                        repository = repository,
                        matrixId = targetMatrix.id,
                        approvedTranscriptCodes = transcriptApprovedCodes
                    )
                    repository.saveDynamicGridCompletedCodes(
                        targetMatrix.id,
                        emptySet(),
                        legacyIdsToClear = targetMatrix.legacyIds
                    )
                    latestCompletedByMatrix[targetMatrix.id] = emptySet()
                    val freshOverrides = repository.getDynamicGridCourseOverrides(targetMatrix.id)
                    val freshRules = repository.getDynamicGridRuleSettings()
                    buildBoardSnapshot(targetMatrix, emptySet(), freshOverrides, freshRules)
                }
            }
            if (currentMatrixId == targetMatrix.id) {
                boardSnapshot = clearedSnapshot
            }
        }
    }

    val handleConfirmCompletePeriod: (DynamicGridPeriodCompletionResult) -> Unit = { preview ->
        pendingPeriodCompletion = null
        val newlyCount = preview.newlyCompletedCodes.size
        val newlyLabel = if (newlyCount == 1) "disciplina concluída" else "disciplinas concluídas"
        val blockedCount = preview.blockedCodes.size
        val targetBanner = if (blockedCount > 0) {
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
        val targetMatrix = activeMatrix
        coroutineScope.launch {
            val updatedSnapshot = withContext(Dispatchers.Default) {
                gridActionMutex.withLock {
                    repository.saveDynamicGridCompletedCodes(
                        targetMatrix.id,
                        preview.updatedCompletedCodes,
                        legacyIdsToClear = targetMatrix.legacyIds
                    )
                    latestCompletedByMatrix[targetMatrix.id] = preview.updatedCompletedCodes
                    val freshOverrides = repository.getDynamicGridCourseOverrides(targetMatrix.id)
                    val freshRules = repository.getDynamicGridRuleSettings()
                    buildBoardSnapshot(targetMatrix, preview.updatedCompletedCodes, freshOverrides, freshRules)
                }
            }
            if (currentMatrixId == targetMatrix.id) {
                boardSnapshot = updatedSnapshot
                feedbackState = targetBanner
            }
        }
    }

    val controlHeight = if (a11y.largeTouchTargets) 48.dp else 40.dp
    val autoMatchNote = if (activeMatrix.id == autoResolution.matrix.id) {
        autoResolution.note
    } else {
        null
    }
    val defaultWeeklyLimit = remember(activeMatrix.courseCode, activeMatrix.courseName) {
        DynamicGridEngine.ufopDefaultWeeklyHoursLimit(activeMatrix.courseCode, activeMatrix.courseName)
    }
    val effectiveWeeklyLimit = ruleSettings.effectiveWeeklyLimitFor(activeMatrix.courseCode, defaultWeeklyLimit)
    val activeRequestsCount = remember(overridesByCode, effectiveWeeklyLimit, defaultWeeklyLimit) {
        overridesByCode.values.count { !it.isDefault } +
            if (effectiveWeeklyLimit > defaultWeeklyLimit) 1 else 0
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
                    activeRequestsCount = activeRequestsCount,
                    weeklyHoursLimit = effectiveWeeklyLimit,
                    onOpenRulesSheet = { showRulesSheet = true },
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
                    activeRequestsCount = activeRequestsCount,
                    weeklyHoursLimit = effectiveWeeklyLimit,
                    onOpenRulesSheet = { showRulesSheet = true },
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
                courseOverrides = overridesByCode,
                isHorizontal = isHorizontal,
                isDark = isDark,
                highContrast = a11y.highContrastMode,
                fontScaleMultiplier = a11y.fontScaleMultiplier,
                bottomContentPadding = if (isHorizontal) 20.dp else 28.dp,
                onCourseClick = handleCourseClick,
                onCourseLongClick = handleCourseLongClick,
                onPeriodClick = handlePeriodClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
    }

    selectedCourseForSheet?.let { course ->
        val upperCode = course.code.trim().uppercase()
        val eval = courseEvaluations[upperCode] ?: DynamicCourseEvaluation(
            code = course.code,
            status = DynamicCourseStatus.AVAILABLE
        )
        DynamicCourseExceptionsSheet(
            course = course,
            evaluation = eval,
            existingOverride = overridesByCode[upperCode],
            isDark = isDark,
            onSave = { updatedOverride ->
                selectedCourseForSheet = null
                val targetMatrix = activeMatrix
                coroutineScope.launch {
                    val outcome = withContext(Dispatchers.Default) {
                        gridActionMutex.withLock {
                            repository.saveDynamicGridCourseOverride(targetMatrix.id, updatedOverride)
                            val freshOverrides = repository.getDynamicGridCourseOverrides(targetMatrix.id)
                            val freshRules = repository.getDynamicGridRuleSettings()
                            val currentCompleted = latestCompletedByMatrix[targetMatrix.id]
                                ?: DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(targetMatrix) { id ->
                                    repository.getDynamicGridCompletedCodes(id)
                                }
                            val sanitized = DynamicGridEngine.sanitizeCompleted(
                                matrix = targetMatrix,
                                completedCodes = currentCompleted,
                                overrides = freshOverrides,
                                ruleSettings = freshRules
                            )
                            val removed = (currentCompleted - sanitized).sorted()
                            if (removed.isNotEmpty()) {
                                DynamicCurriculumCatalog.markTranscriptSyncHandledForMatrix(
                                    repository = repository,
                                    matrixId = targetMatrix.id,
                                    approvedTranscriptCodes = transcriptApprovedCodes
                                )
                                repository.saveDynamicGridCompletedCodes(
                                    targetMatrix.id,
                                    sanitized,
                                    legacyIdsToClear = targetMatrix.legacyIds
                                )
                            }
                            latestCompletedByMatrix[targetMatrix.id] = sanitized
                            Triple(
                                freshOverrides,
                                buildBoardSnapshot(targetMatrix, sanitized, freshOverrides, freshRules),
                                removed
                            )
                        }
                    }
                    if (currentMatrixId == targetMatrix.id) {
                        overridesByCode = outcome.first
                        boardSnapshot = outcome.second
                        val removed = outcome.third
                        feedbackState = if (removed.isNotEmpty()) {
                            DynamicGridFeedbackState(
                                message = "Requerimento de ${course.code} atualizado. Removida(s) em cascata: ${removed.joinToString(", ")}.",
                                isBlockedWarning = true
                            )
                        } else {
                            DynamicGridFeedbackState(
                                message = "Requerimento de ${course.code} atualizado.",
                                isBlockedWarning = false
                            )
                        }
                    }
                }
            },
            onToggleCompletion = { updatedOverride ->
                selectedCourseForSheet = null
                val targetMatrix = activeMatrix
                coroutineScope.launch {
                    val outcome = withContext(Dispatchers.Default) {
                        gridActionMutex.withLock {
                            repository.saveDynamicGridCourseOverride(targetMatrix.id, updatedOverride)
                            val freshOverrides = repository.getDynamicGridCourseOverrides(targetMatrix.id)
                            val freshRules = repository.getDynamicGridRuleSettings()
                            val currentCompleted = latestCompletedByMatrix[targetMatrix.id]
                                ?: DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(targetMatrix) { id ->
                                    repository.getDynamicGridCompletedCodes(id)
                                }
                            val result = DynamicGridEngine.toggleCourse(
                                matrix = targetMatrix,
                                courseCode = course.code,
                                currentCompleted = currentCompleted,
                                overrides = freshOverrides,
                                ruleSettings = freshRules
                            )
                            val nextCompleted = if (result.action == DynamicGridToggleAction.MARKED_COMPLETED ||
                                result.action == DynamicGridToggleAction.UNMARKED_WITH_CASCADE
                            ) {
                                DynamicCurriculumCatalog.markTranscriptSyncHandledForMatrix(
                                    repository = repository,
                                    matrixId = targetMatrix.id,
                                    approvedTranscriptCodes = transcriptApprovedCodes
                                )
                                repository.saveDynamicGridCompletedCodes(
                                    targetMatrix.id,
                                    result.updatedCompletedCodes,
                                    legacyIdsToClear = targetMatrix.legacyIds
                                )
                                result.updatedCompletedCodes
                            } else {
                                val sanitized = DynamicGridEngine.sanitizeCompleted(
                                    matrix = targetMatrix,
                                    completedCodes = currentCompleted,
                                    overrides = freshOverrides,
                                    ruleSettings = freshRules
                                )
                                if (sanitized != currentCompleted) {
                                    repository.saveDynamicGridCompletedCodes(
                                        targetMatrix.id,
                                        sanitized,
                                        legacyIdsToClear = targetMatrix.legacyIds
                                    )
                                }
                                sanitized
                            }
                            latestCompletedByMatrix[targetMatrix.id] = nextCompleted
                            Triple(
                                freshOverrides,
                                buildBoardSnapshot(targetMatrix, nextCompleted, freshOverrides, freshRules),
                                result
                            )
                        }
                    }
                    if (currentMatrixId == targetMatrix.id) {
                        overridesByCode = outcome.first
                        boardSnapshot = outcome.second
                        feedbackState = when (outcome.third.action) {
                            DynamicGridToggleAction.MARKED_COMPLETED -> DynamicGridFeedbackState(
                                message = "${course.code} marcada como concluída.",
                                isBlockedWarning = false
                            )
                            DynamicGridToggleAction.UNMARKED_WITH_CASCADE -> DynamicGridFeedbackState(
                                message = if (outcome.third.cascadeRemovedCodes.isNotEmpty()) {
                                    "${course.code} desmarcada com dependentes: ${outcome.third.cascadeRemovedCodes.joinToString(", ")}"
                                } else {
                                    "${course.code} desmarcada."
                                },
                                isBlockedWarning = false
                            )
                            else -> null
                        }
                    }
                }
            },
            onDismiss = { selectedCourseForSheet = null }
        )
    }

    if (showRulesSheet) {
        DynamicSemesterRulesSheet(
            matrix = activeMatrix,
            completedCodes = completedCodes,
            overridesByCode = overridesByCode,
            ruleSettings = ruleSettings,
            isDark = isDark,
            onSaveRuleSettings = { next ->
                val targetMatrix = activeMatrix
                coroutineScope.launch {
                    val outcome = withContext(Dispatchers.Default) {
                        gridActionMutex.withLock {
                            repository.saveDynamicGridRuleSettings(next)
                            val savedRules = repository.getDynamicGridRuleSettings()
                            val freshOverrides = repository.getDynamicGridCourseOverrides(targetMatrix.id)
                            val currentCompleted = latestCompletedByMatrix[targetMatrix.id]
                                ?: DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(targetMatrix) { id ->
                                    repository.getDynamicGridCompletedCodes(id)
                                }
                            val sanitized = DynamicGridEngine.sanitizeCompleted(
                                matrix = targetMatrix,
                                completedCodes = currentCompleted,
                                overrides = freshOverrides,
                                ruleSettings = savedRules
                            )
                            val removed = (currentCompleted - sanitized).sorted()
                            if (removed.isNotEmpty()) {
                                DynamicCurriculumCatalog.markTranscriptSyncHandledForMatrix(
                                    repository = repository,
                                    matrixId = targetMatrix.id,
                                    approvedTranscriptCodes = transcriptApprovedCodes
                                )
                                repository.saveDynamicGridCompletedCodes(
                                    targetMatrix.id,
                                    sanitized,
                                    legacyIdsToClear = targetMatrix.legacyIds
                                )
                            }
                            latestCompletedByMatrix[targetMatrix.id] = sanitized
                            Triple(
                                savedRules,
                                buildBoardSnapshot(targetMatrix, sanitized, freshOverrides, savedRules),
                                removed
                            )
                        }
                    }
                    if (currentMatrixId == targetMatrix.id) {
                        ruleSettings = outcome.first
                        boardSnapshot = outcome.second
                        if (outcome.third.isNotEmpty()) {
                            feedbackState = DynamicGridFeedbackState(
                                message = "Regras atualizadas. Removida(s) em cascata: ${outcome.third.joinToString(", ")}.",
                                isBlockedWarning = true
                            )
                        }
                    }
                }
            },
            onOpenCourse = { target ->
                showRulesSheet = false
                selectedCourseForSheet = target
            },
            onResetAll = {
                val targetMatrix = activeMatrix
                val targetDefaultLimit = defaultWeeklyLimit
                showRulesSheet = false
                coroutineScope.launch {
                    val outcome = withContext(Dispatchers.Default) {
                        gridActionMutex.withLock {
                            repository.clearDynamicGridCourseOverrides(targetMatrix.id)
                            val currentRules = repository.getDynamicGridRuleSettings()
                            val nextRules = currentRules
                                .withWeeklyLimitFor(targetMatrix.courseCode, null, targetDefaultLimit)
                                .copy(
                                    consecutivePeriodsWindow = 4,
                                    showConsecutivePeriodsAlert = true
                                )
                            repository.saveDynamicGridRuleSettings(nextRules)
                            val savedRules = repository.getDynamicGridRuleSettings()
                            val currentCompleted = latestCompletedByMatrix[targetMatrix.id]
                                ?: DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(targetMatrix) { id ->
                                    repository.getDynamicGridCompletedCodes(id)
                                }
                            val sanitized = DynamicGridEngine.sanitizeCompleted(
                                matrix = targetMatrix,
                                completedCodes = currentCompleted,
                                overrides = emptyMap(),
                                ruleSettings = savedRules
                            )
                            val removed = (currentCompleted - sanitized).sorted()
                            if (removed.isNotEmpty()) {
                                DynamicCurriculumCatalog.markTranscriptSyncHandledForMatrix(
                                    repository = repository,
                                    matrixId = targetMatrix.id,
                                    approvedTranscriptCodes = transcriptApprovedCodes
                                )
                                repository.saveDynamicGridCompletedCodes(
                                    targetMatrix.id,
                                    sanitized,
                                    legacyIdsToClear = targetMatrix.legacyIds
                                )
                            }
                            latestCompletedByMatrix[targetMatrix.id] = sanitized
                            Triple(
                                savedRules,
                                buildBoardSnapshot(targetMatrix, sanitized, emptyMap(), savedRules),
                                removed
                            )
                        }
                    }
                    if (currentMatrixId == targetMatrix.id) {
                        overridesByCode = emptyMap()
                        ruleSettings = outcome.first
                        boardSnapshot = outcome.second
                        val removed = outcome.third
                        feedbackState = if (removed.isNotEmpty()) {
                            DynamicGridFeedbackState(
                                message = "Regras restauradas para o padrão UFOP. Removida(s) em cascata: ${removed.joinToString(", ")}.",
                                isBlockedWarning = true
                            )
                        } else {
                            DynamicGridFeedbackState(
                                message = "Regras e requerimentos restaurados para o padrão UFOP.",
                                isBlockedWarning = false
                            )
                        }
                    }
                }
            },
            onDismiss = { showRulesSheet = false }
        )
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
                didUserSelectMatrix = true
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
