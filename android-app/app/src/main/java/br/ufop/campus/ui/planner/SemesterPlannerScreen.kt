package br.ufop.campus.ui.planner

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import br.ufop.campus.ui.designsystem.CampusMotion
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import br.ufop.campus.core.curriculum.DynamicCourseOverride
import br.ufop.campus.core.curriculum.DynamicCurriculumCatalog
import br.ufop.campus.core.curriculum.DynamicCurriculumMatrix
import br.ufop.campus.core.curriculum.DynamicGridEngine
import br.ufop.campus.core.curriculum.DynamicGridRuleSettings
import br.ufop.campus.core.curriculum.DynamicSeatRequestType
import br.ufop.campus.core.curriculum.UfopCurriculumCatalog
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.planner.OfferingsRefreshResult
import br.ufop.campus.core.planner.PlannerApplyPreview
import br.ufop.campus.core.planner.PlannerCatalogFilter
import br.ufop.campus.core.planner.PlannerItemStatus
import br.ufop.campus.core.planner.PlannerLegendHighlight
import br.ufop.campus.core.planner.PlannerOffering
import br.ufop.campus.core.planner.PlannerScenario
import br.ufop.campus.core.planner.PlannerSlotFilter
import br.ufop.campus.core.planner.PlannerTurnoFilter
import br.ufop.campus.core.planner.SemesterPlannerEngine
import br.ufop.campus.core.planner.SemesterPlannerPersistedState
import br.ufop.campus.core.planner.SemesterPlannerStore
import br.ufop.campus.core.planner.UfopOfferingsCatalog
import br.ufop.campus.core.planner.UfopOfferingsCatalogData
import br.ufop.campus.ui.designsystem.CampusBannerHost
import br.ufop.campus.ui.designsystem.CampusBannerItem
import br.ufop.campus.ui.designsystem.CampusBannerPriority
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PortraitPlannerTab(val label: String) {
    GRID("Grade"),
    CATALOG("Catálogo")
}

private sealed interface ActivePlannerSheet {
    data class TurmaDetail(val code: String, val turmaId: String) : ActivePlannerSheet
    data class Conflict(val day: String, val time: String) : ActivePlannerSheet
    data object Options : ActivePlannerSheet
    data object Refresh : ActivePlannerSheet
    data object ImportJson : ActivePlannerSheet
}

private data class PlannerRepoDerivedSnapshot(
    val activeSemester: String,
    val enrolledDisciplines: List<DisciplineSummaryCard>,
    val activeMatrix: DynamicCurriculumMatrix,
    val hasMatchedStudentMatrix: Boolean,
    val completedCodes: Set<String>,
    val courseOverrides: Map<String, DynamicCourseOverride>,
    val ruleSettings: DynamicGridRuleSettings
)

private data class PlannerInitialSnapshot(
    val repoDerived: PlannerRepoDerivedSnapshot,
    val baseCatalog: UfopOfferingsCatalogData,
    val customOfferings: List<PlannerOffering>,
    val scenarios: List<PlannerScenario>,
    val activeScenarioId: String,
    val combinations: List<List<br.ufop.campus.core.planner.PlannerCombinationAssignment>>,
    val evaluationsByCode: Map<String, br.ufop.campus.core.planner.PlannerCurriculumEvaluation>,
    val shouldPersistInitial: Boolean,
    val syncedMutationVersion: Long
)

private fun loadPlannerRepoDerivedSnapshot(
    context: android.content.Context,
    repository: CampusCoreRepository
): PlannerRepoDerivedSnapshot {
    val studentProfile = runCatching { repository.getStudentProfile() }.getOrNull()
    val resolvedSemester = studentProfile?.activeSemester?.ifBlank { "2026.2" } ?: "2026.2"
    val disciplines = runCatching { repository.listDisciplines(resolvedSemester, null) }.getOrDefault(emptyList())
    val creReport = runCatching { repository.getAcademicCreReport() }.getOrNull()
    val curriculumCourses = runCatching {
        UfopCurriculumCatalog.peekCachedCourses() ?: UfopCurriculumCatalog.getAllCourses(context)
    }.getOrDefault(emptyList())

    val earliestSemester = creReport?.semesters.orEmpty()
        .mapNotNull { it.semester.trim().takeIf { s -> s.isNotEmpty() } }
        .minByOrNull { raw ->
            DynamicCurriculumCatalog.parseSemesterTerm(raw)
                ?.let { (year, sem) -> year * 10 + sem }
                ?: Int.MAX_VALUE
        }
    val matrixResolution = runCatching {
        DynamicCurriculumCatalog.resolveMatrixForStudent(
            courseName = studentProfile?.courseName.orEmpty(),
            registrationNumber = studentProfile?.registrationNumber.orEmpty(),
            earliestTranscriptSemester = earliestSemester,
            catalogCourses = curriculumCourses,
            campusHint = studentProfile?.campusName.orEmpty()
        )
    }.getOrNull()
    val resolvedMatrix = matrixResolution?.matrix ?: DynamicCurriculumCatalog.defaultMatrix
    val hasMatchedStudentMatrix = (matrixResolution?.isCourseMatched == true) && resolvedMatrix.courses.isNotEmpty()

    val gridCompleted = runCatching {
        DynamicCurriculumCatalog.loadCompletedCodesWithLegacyFallback(
            matrix = resolvedMatrix,
            reader = repository::getDynamicGridCompletedCodes
        )
    }.getOrDefault(emptySet())
    val approvedStatuses = setOf("AP", "AE", "DE", "DJ", "DI")
    val transcriptApproved = creReport?.semesters.orEmpty()
        .flatMap { it.courses }
        .filter { it.status.trim().uppercase() in approvedStatuses }
        .mapNotNull { it.code.trim().takeIf { c -> c.isNotEmpty() }?.uppercase() }
        .toSet()
    val resolvedCompleted = gridCompleted + transcriptApproved
    val courseOverrides = runCatching {
        repository.getDynamicGridCourseOverrides(resolvedMatrix.id)
    }.getOrDefault(emptyMap())
    val ruleSettings = runCatching {
        repository.getDynamicGridRuleSettings()
    }.getOrDefault(DynamicGridRuleSettings())

    return PlannerRepoDerivedSnapshot(
        activeSemester = resolvedSemester,
        enrolledDisciplines = disciplines,
        activeMatrix = resolvedMatrix,
        hasMatchedStudentMatrix = hasMatchedStudentMatrix,
        completedCodes = resolvedCompleted,
        courseOverrides = courseOverrides,
        ruleSettings = ruleSettings
    )
}

@Composable
fun SemesterPlannerScreen(
    repository: CampusCoreRepository,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    enableBackHandler: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalCampusThemeController.current.isDark
    val minTouch = campusTouchTargetSize()
    val mutationVersion by repository.mutationVersion.collectAsStateWithLifecycle()
    var lastSyncedMutationVersion by remember { mutableStateOf<Long?>(null) }

    val initialQuickProfile = remember(repository) {
        runCatching { repository.getStudentProfile() }.getOrNull()
    }
    val initialQuickRules = remember(repository) {
        runCatching { repository.getDynamicGridRuleSettings() }.getOrDefault(DynamicGridRuleSettings())
    }
    val initialQuickMatrix = remember(initialQuickProfile) {
        val cachedCourses = UfopCurriculumCatalog.peekCachedCourses().orEmpty()
        runCatching {
            DynamicCurriculumCatalog.resolveMatrixForStudent(
                courseName = initialQuickProfile?.courseName.orEmpty(),
                registrationNumber = initialQuickProfile?.registrationNumber.orEmpty(),
                earliestTranscriptSemester = null,
                catalogCourses = cachedCourses,
                campusHint = initialQuickProfile?.campusName.orEmpty()
            ).matrix
        }.getOrNull()
    }

    var activeSemester by remember {
        mutableStateOf(initialQuickProfile?.activeSemester?.ifBlank { "2026.2" } ?: "2026.2")
    }
    var enrolledDisciplines by remember { mutableStateOf<List<DisciplineSummaryCard>>(emptyList()) }
    var isInitialLoading by remember { mutableStateOf(true) }
    var baseCatalog by remember { mutableStateOf(UfopOfferingsCatalog.peekCachedCatalog() ?: UfopOfferingsCatalogData.empty()) }
    var customOfferings by remember { mutableStateOf<List<PlannerOffering>>(emptyList()) }
    var scenarios by remember { mutableStateOf<List<PlannerScenario>>(emptyList()) }
    var activeScenarioId by remember { mutableStateOf("plan-principal") }

    var activeMatrix by remember { mutableStateOf<DynamicCurriculumMatrix?>(initialQuickMatrix) }
    var hasMatchedStudentMatrix by remember { mutableStateOf(false) }
    var completedCodes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var courseOverrides by remember { mutableStateOf<Map<String, DynamicCourseOverride>>(emptyMap()) }
    var ruleSettings by remember { mutableStateOf(initialQuickRules) }
    var combinations by remember { mutableStateOf<List<List<br.ufop.campus.core.planner.PlannerCombinationAssignment>>>(emptyList()) }
    var evaluationsByCode by remember { mutableStateOf<Map<String, br.ufop.campus.core.planner.PlannerCurriculumEvaluation>>(emptyMap()) }

    // Estado de UI
    var portraitTab by rememberSaveable { mutableStateOf(PortraitPlannerTab.GRID) }
    var headerCollapsed by rememberSaveable { mutableStateOf(false) }
    var turnoFilter by rememberSaveable { mutableStateOf(PlannerTurnoFilter.ALL) }
    var catalogScopeFilter by rememberSaveable { mutableStateOf(PlannerCatalogScopeFilter.MATRIX_PENDING) }
    var deptFilter by rememberSaveable { mutableStateOf("ALL") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var slotFilter by remember { mutableStateOf<PlannerSlotFilter?>(null) }
    var expandedDisciplineCode by remember { mutableStateOf<String?>(null) }
    var highlightLegend by remember { mutableStateOf<PlannerLegendHighlight?>(null) }

    var activeSheet by remember { mutableStateOf<ActivePlannerSheet?>(null) }
    var pendingApplyPreview by remember { mutableStateOf<PlannerApplyPreview?>(null) }
    var isApplying by remember { mutableStateOf(false) }
    var feedbackBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    BackHandler(enabled = enableBackHandler) {
        when {
            pendingApplyPreview != null -> {
                if (!isApplying) pendingApplyPreview = null
            }
            activeSheet != null -> activeSheet = null
            else -> onDismiss()
        }
    }

    var isRefreshingOfferings by remember { mutableStateOf(false) }
    var refreshSheetMessage by remember { mutableStateOf<String?>(null) }
    var refreshSheetIsError by remember { mutableStateOf(false) }

    fun persistCurrentState(
        nextActiveId: String,
        nextScenarios: List<PlannerScenario>,
        nextCustomOfferings: List<PlannerOffering>
    ) {
        SemesterPlannerStore.saveAsync(
            context = context,
            state = SemesterPlannerPersistedState(
                activeScenarioId = nextActiveId,
                scenarios = nextScenarios,
                customOfferings = nextCustomOfferings
            )
        )
    }

    // Carregamento inicial em snapshot único assíncrono (catálogo + cenários persistidos + dados do repositório).
    // Executado apenas na montagem da tela (chaveado por context) para evitar reler o disco e sobrescrever
    // cenários/customOfferings em memória quando mutationVersion mudar (ex.: após saveAsync + apply).
    LaunchedEffect(context) {
        val snapshot = withContext(Dispatchers.IO) {
            val capturedVersion = repository.mutationVersion.value
            val repoDerived = loadPlannerRepoDerivedSnapshot(context, repository)
            val catalog = UfopOfferingsCatalog.loadCatalog(context)
            val persisted = SemesterPlannerStore.load(context)

            val resolvedCustom: List<PlannerOffering>
            val resolvedScenarios: List<PlannerScenario>
            val resolvedActiveId: String
            var shouldPersistInitial = false
            if (persisted != null && persisted.scenarios.isNotEmpty()) {
                resolvedCustom = persisted.customOfferings
                resolvedScenarios = persisted.scenarios
                resolvedActiveId = persisted.activeScenarioId
            } else {
                val slotsByCourse = repoDerived.enrolledDisciplines.associate { disc ->
                    disc.courseId to runCatching { repository.listCourseSlots(disc.courseId) }.getOrDefault(emptyList())
                }
                val initialScenario = SemesterPlannerEngine.buildInitialScenarioFromEnrolled(
                    semester = repoDerived.activeSemester,
                    enrolledDisciplines = repoDerived.enrolledDisciplines,
                    slotsByCourseId = slotsByCourse,
                    offerings = catalog.offerings
                )
                val initialDefaultLimit = DynamicGridEngine.ufopDefaultWeeklyHoursLimit(
                    repoDerived.activeMatrix.courseCode,
                    repoDerived.activeMatrix.courseName
                )
                val initialEffectiveLimit = repoDerived.ruleSettings.effectiveWeeklyLimitFor(
                    repoDerived.activeMatrix.courseCode,
                    initialDefaultLimit
                )
                resolvedCustom = emptyList()
                resolvedScenarios = listOf(initialScenario.copy(maxHours = initialEffectiveLimit))
                resolvedActiveId = initialScenario.id
                shouldPersistInitial = true
            }

            val resolvedAllOfferings = if (resolvedCustom.isEmpty()) {
                catalog.offerings
            } else {
                val customCodes = resolvedCustom.mapTo(HashSet()) { SemesterPlannerEngine.normalizeCode(it.code) }
                resolvedCustom + catalog.offerings.filterNot {
                    SemesterPlannerEngine.normalizeCode(it.code) in customCodes
                }
            }
            val resolvedActiveScenario = resolvedScenarios.firstOrNull { it.id == resolvedActiveId }
                ?: resolvedScenarios.first()

            val (initialCombinations, initialEvaluations) = withContext(Dispatchers.Default) {
                val combos = SemesterPlannerEngine.computeValidCombinations(
                    scenario = resolvedActiveScenario,
                    offerings = resolvedAllOfferings,
                    isCancelled = { !coroutineContext.isActive }
                )
                val evals = SemesterPlannerEngine.evaluateCurriculumStatusesBatch(
                    offerings = resolvedAllOfferings,
                    matrix = repoDerived.activeMatrix,
                    completedCodes = repoDerived.completedCodes,
                    planItems = resolvedActiveScenario.items,
                    courseOverrides = repoDerived.courseOverrides,
                    ruleSettings = repoDerived.ruleSettings
                )
                combos to evals
            }

            PlannerInitialSnapshot(
                repoDerived = repoDerived,
                baseCatalog = catalog,
                customOfferings = resolvedCustom,
                scenarios = resolvedScenarios,
                activeScenarioId = resolvedActiveId,
                combinations = initialCombinations,
                evaluationsByCode = initialEvaluations,
                shouldPersistInitial = shouldPersistInitial,
                syncedMutationVersion = capturedVersion
            )
        }

        activeSemester = snapshot.repoDerived.activeSemester
        enrolledDisciplines = snapshot.repoDerived.enrolledDisciplines
        baseCatalog = snapshot.baseCatalog
        customOfferings = snapshot.customOfferings
        scenarios = snapshot.scenarios
        activeScenarioId = snapshot.activeScenarioId
        activeMatrix = snapshot.repoDerived.activeMatrix
        hasMatchedStudentMatrix = snapshot.repoDerived.hasMatchedStudentMatrix
        completedCodes = snapshot.repoDerived.completedCodes
        courseOverrides = snapshot.repoDerived.courseOverrides
        ruleSettings = snapshot.repoDerived.ruleSettings
        if (!snapshot.repoDerived.hasMatchedStudentMatrix && catalogScopeFilter == PlannerCatalogScopeFilter.MATRIX_PENDING) {
            catalogScopeFilter = PlannerCatalogScopeFilter.AVAILABLE
        }
        combinations = snapshot.combinations
        evaluationsByCode = snapshot.evaluationsByCode
        lastSyncedMutationVersion = snapshot.syncedMutationVersion
        if (snapshot.shouldPersistInitial) {
            persistCurrentState(snapshot.activeScenarioId, snapshot.scenarios, snapshot.customOfferings)
        }
        isInitialLoading = false
    }

    // Atualização leve em mutações do repositório: recarrega apenas dados derivados do repositório
    // sem reler SemesterPlannerStore nem sobrescrever cenários/customOfferings em memória.
    LaunchedEffect(isInitialLoading, mutationVersion) {
        if (isInitialLoading || mutationVersion == lastSyncedMutationVersion) return@LaunchedEffect
        val derived = withContext(Dispatchers.IO) {
            loadPlannerRepoDerivedSnapshot(context, repository)
        }
        activeSemester = derived.activeSemester
        enrolledDisciplines = derived.enrolledDisciplines
        activeMatrix = derived.activeMatrix
        hasMatchedStudentMatrix = derived.hasMatchedStudentMatrix
        completedCodes = derived.completedCodes
        courseOverrides = derived.courseOverrides
        ruleSettings = derived.ruleSettings
        lastSyncedMutationVersion = mutationVersion
    }

    val allOfferings = remember(baseCatalog.offerings, customOfferings) {
        if (customOfferings.isEmpty()) {
            baseCatalog.offerings
        } else {
            val customCodes = customOfferings.mapTo(HashSet()) { SemesterPlannerEngine.normalizeCode(it.code) }
            customOfferings + baseCatalog.offerings.filterNot {
                SemesterPlannerEngine.normalizeCode(it.code) in customCodes
            }
        }
    }

    val defaultWeeklyHoursLimit = remember(activeMatrix?.courseCode, activeMatrix?.courseName) {
        DynamicGridEngine.ufopDefaultWeeklyHoursLimit(
            activeMatrix?.courseCode.orEmpty(),
            activeMatrix?.courseName.orEmpty()
        )
    }
    val effectiveMaxHours = ruleSettings.effectiveWeeklyLimitFor(
        activeMatrix?.courseCode.orEmpty(),
        defaultWeeklyHoursLimit
    )
    val weeklyHoursIncreaseExtra = (effectiveMaxHours - defaultWeeklyHoursLimit).coerceAtLeast(0)

    val activeScenario = remember(scenarios, activeScenarioId, effectiveMaxHours) {
        scenarios.firstOrNull { it.id == activeScenarioId }
            ?: scenarios.firstOrNull()
            ?: PlannerScenario(
                id = "plan-principal",
                name = "Plano ${activeSemester.replace('.', '/')} · Principal",
                maxHours = effectiveMaxHours
            )
    }

    fun updateActiveScenario(transform: (PlannerScenario) -> PlannerScenario) {
        val updated = transform(activeScenario)
        val nextList = if (scenarios.any { it.id == updated.id }) {
            scenarios.map { if (it.id == updated.id) updated else it }
        } else {
            listOf(updated)
        }
        scenarios = nextList
        activeScenarioId = updated.id
        persistCurrentState(updated.id, nextList, customOfferings)
    }

    val occupancy = remember(activeScenario, allOfferings) {
        SemesterPlannerEngine.getPlanOccupancy(activeScenario, allOfferings)
    }
    val conflicts = remember(occupancy) {
        SemesterPlannerEngine.getConflicts(occupancy)
    }

    LaunchedEffect(isInitialLoading, activeScenario, allOfferings) {
        if (isInitialLoading) return@LaunchedEffect
        combinations = withContext(Dispatchers.Default) {
            SemesterPlannerEngine.computeValidCombinations(
                scenario = activeScenario,
                offerings = allOfferings,
                isCancelled = { !coroutineContext.isActive }
            )
        }
    }

    val currentCombinationIdx = remember(activeScenario, combinations) {
        SemesterPlannerEngine.currentCombinationIndex(activeScenario, combinations)
    }

    LaunchedEffect(isInitialLoading, allOfferings, activeMatrix, completedCodes, activeScenario.items, courseOverrides, ruleSettings) {
        if (isInitialLoading) return@LaunchedEffect
        evaluationsByCode = withContext(Dispatchers.Default) {
            SemesterPlannerEngine.evaluateCurriculumStatusesBatch(
                offerings = allOfferings,
                matrix = activeMatrix,
                completedCodes = completedCodes,
                planItems = activeScenario.items,
                courseOverrides = courseOverrides,
                ruleSettings = ruleSettings
            )
        }
    }

    val handleSaveSeatRequest: (String, DynamicSeatRequestType) -> Unit = remember(activeMatrix, repository) {
        { code, nextType ->
            val matrix = activeMatrix
            if (matrix != null) {
                val upper = SemesterPlannerEngine.normalizeCode(code)
                val existing = courseOverrides[upper] ?: DynamicCourseOverride(code = upper)
                val updated = existing.copy(seatOrClassRequest = nextType)
                repository.saveDynamicGridCourseOverride(matrix.id, updated)
                courseOverrides = repository.getDynamicGridCourseOverrides(matrix.id)
                feedbackBanner = when (nextType) {
                    DynamicSeatRequestType.NONE -> "Pedido de vaga/turma removido para $upper."
                    DynamicSeatRequestType.SEAT_OPENING -> "Abertura de vaga marcada para $upper."
                    DynamicSeatRequestType.CLASS_OPENING -> "Abertura de turma marcada para $upper."
                } to false
            }
        }
    }

    val totalWeeklyHours = remember(activeScenario, allOfferings) {
        SemesterPlannerEngine.computeTotalWeeklyHours(activeScenario, allOfferings)
    }
    val matrixCourseCodes = remember(activeMatrix) {
        activeMatrix?.courses
            ?.mapTo(HashSet()) { SemesterPlannerEngine.normalizeCode(it.code) }
            .orEmpty()
    }
    val enrolledCourseCodes = remember(enrolledDisciplines, activeScenario.items) {
        buildSet {
            enrolledDisciplines.forEach { disc ->
                val code = SemesterPlannerEngine.normalizeCode(disc.code)
                if (code.isNotEmpty()) add(code)
            }
            activeScenario.items.forEach { item ->
                if (item.status == PlannerItemStatus.ENROLLED) {
                    val code = SemesterPlannerEngine.normalizeCode(item.code)
                    if (code.isNotEmpty()) add(code)
                }
            }
        }
    }
    val enrolledCount = remember(activeScenario.items) {
        activeScenario.items.count { it.status == PlannerItemStatus.ENROLLED }
    }
    val plannedCount = remember(activeScenario.items) {
        activeScenario.items.count { it.status == PlannerItemStatus.PLANNED }
    }

    fun stepCombination(delta: Int) {
        if (combinations.isEmpty()) {
            feedbackBanner = "Nenhuma combinação livre encontrada (revise conflitos ou horários bloqueados)." to true
            return
        }
        val nextIdx = if (currentCombinationIdx < 0) {
            0
        } else {
            Math.floorMod(currentCombinationIdx + delta, combinations.size)
        }
        val chosen = combinations[nextIdx]
        updateActiveScenario { SemesterPlannerEngine.applyCombination(it, chosen) }
        feedbackBanner = "Combinação ${nextIdx + 1} de ${combinations.size} aplicada." to false
    }

    fun openApplyConfirmation() {
        val preview = SemesterPlannerEngine.buildApplyToStudiesPreview(
            scenario = activeScenario,
            offerings = allOfferings,
            existingDisciplines = enrolledDisciplines
        )
        pendingApplyPreview = preview
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            val availableScreenWidth = maxWidth
            val isLandscapeSplit = availableScreenWidth >= 640.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isLandscapeSplit) 14.dp else 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
            ) {
                // Barra superior adaptativa
                PlannerTopBar(
                    availableWidth = availableScreenWidth,
                    isLandscapeSplit = isLandscapeSplit,
                    scenarios = scenarios,
                    activeScenario = activeScenario,
                    totalWeeklyHours = totalWeeklyHours,
                    effectiveMaxHours = effectiveMaxHours,
                    weeklyHoursIncreaseExtra = weeklyHoursIncreaseExtra,
                    plannedCount = plannedCount,
                    enrolledCount = enrolledCount,
                    conflictsCount = conflicts.size,
                    highlightLegend = highlightLegend,
                    onSelectScenario = { id ->
                        activeScenarioId = id
                        highlightLegend = null
                        persistCurrentState(id, scenarios, customOfferings)
                    },
                    onToggleLegend = { target ->
                        highlightLegend = if (highlightLegend == target) null else target
                        if (!isLandscapeSplit) portraitTab = PortraitPlannerTab.GRID
                    },
                    onOpenRefresh = {
                        refreshSheetMessage = null
                        refreshSheetIsError = false
                        activeSheet = ActivePlannerSheet.Refresh
                    },
                    onOpenOptions = { activeSheet = ActivePlannerSheet.Options },
                    onDismiss = onDismiss
                )

                // Cabeçalho recolhível no modo Portrait + Tabs Grade | Catálogo
                if (!isLandscapeSplit) {
                    PortraitSummaryHeader(
                        scenarios = scenarios,
                        activeScenario = activeScenario,
                        collapsed = headerCollapsed,
                        onToggleCollapse = { headerCollapsed = !headerCollapsed },
                        totalWeeklyHours = totalWeeklyHours,
                        effectiveMaxHours = effectiveMaxHours,
                        weeklyHoursIncreaseExtra = weeklyHoursIncreaseExtra,
                        plannedCount = plannedCount,
                        enrolledCount = enrolledCount,
                        conflictsCount = conflicts.size,
                        highlightLegend = highlightLegend,
                        onSelectScenario = { id ->
                            activeScenarioId = id
                            highlightLegend = null
                            persistCurrentState(id, scenarios, customOfferings)
                        },
                        onToggleLegend = { target ->
                            highlightLegend = if (highlightLegend == target) null else target
                            portraitTab = PortraitPlannerTab.GRID
                        },
                        onApplyToStudies = { openApplyConfirmation() }
                    )

                    PortraitTabBar(
                        selectedTab = portraitTab,
                        onSelectTab = { portraitTab = it }
                    )
                }

                // Banner de conflito com salto rápido
                if (conflicts.isNotEmpty()) {
                    val first = conflicts.first()
                    val conflictColor = plannerConflictColor(isDark)
                    Surface(
                        shape = CampusRadius.ControlShape,
                        color = conflictColor.copy(alpha = if (isDark) 0.20f else 0.12f),
                        border = BorderStroke(1.dp, conflictColor.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = conflictColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Conflito: ${first.entries.joinToString(" × ") { it.item.code }} (${SemesterPlannerEngine.dayLabel(first.day)} ${first.time})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    activeSheet = ActivePlannerSheet.Conflict(first.day, first.time)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = "Resolver",
                                    fontWeight = FontWeight.Bold,
                                    color = conflictColor
                                )
                            }
                        }
                    }
                }

                // Banner de retorno rápido (sucesso/aviso)
                feedbackBanner?.let { (message, isErr) ->
                    CampusBannerHost(
                        banners = listOf(
                            CampusBannerItem(
                                id = "planner_feedback",
                                priority = if (isErr) CampusBannerPriority.WARNING else CampusBannerPriority.INFO,
                                title = if (isErr) "Atenção" else "Planejador",
                                message = message,
                                dismissible = true
                            )
                        ),
                        onDismiss = { feedbackBanner = null }
                    )
                }

                if (isInitialLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Carregando ofertas de ${activeSemester.replace('.', '/')}...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (isLandscapeSplit) {
                    // Layout 2 colunas: Grade à esquerda + Catálogo à direita
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
                    ) {
                        SemesterPlannerGridPane(
                            scenario = activeScenario,
                            occupancy = occupancy,
                            turnoFilter = turnoFilter,
                            onSelectTurno = { turnoFilter = it },
                            highlightLegend = highlightLegend,
                            combinationsCount = combinations.size,
                            currentCombinationIndex = currentCombinationIdx,
                            onStepCombination = ::stepCombination,
                            isLandscapePane = true,
                            onClickOccupied = { code, turmaId ->
                                activeSheet = ActivePlannerSheet.TurmaDetail(code, turmaId)
                            },
                            onClickConflict = { day, time ->
                                activeSheet = ActivePlannerSheet.Conflict(day, time)
                            },
                            onClickEmptyCell = { day, time ->
                                slotFilter = PlannerSlotFilter(day = day, time = time)
                                catalogScopeFilter = PlannerCatalogScopeFilter.ALL
                            },
                            onToggleBlockSlot = { day, time ->
                                val (nextScenario, nowBlocked) = SemesterPlannerEngine.toggleBlockedSlot(
                                    activeScenario,
                                    day,
                                    time
                                )
                                updateActiveScenario { nextScenario }
                                feedbackBanner = (if (nowBlocked) "Horário bloqueado." else "Horário liberado.") to false
                            },
                            modifier = Modifier.weight(1f)
                        )

                        VerticalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxHeight()
                        )

                        SemesterPlannerCatalogPane(
                            offerings = allOfferings,
                            departments = baseCatalog.departments,
                            scenario = activeScenario,
                            occupancy = occupancy,
                            evaluationsByCode = evaluationsByCode,
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            catalogScopeFilter = catalogScopeFilter,
                            onCatalogScopeFilterChange = { catalogScopeFilter = it },
                            hasStudentMatrix = hasMatchedStudentMatrix,
                            matrixCourseCodes = matrixCourseCodes,
                            completedCodes = completedCodes,
                            enrolledCourseCodes = enrolledCourseCodes,
                            deptFilter = deptFilter,
                            onDeptFilterChange = { deptFilter = it },
                            slotFilter = slotFilter,
                            onClearSlotFilter = { slotFilter = null },
                            expandedDisciplineCode = expandedDisciplineCode,
                            onToggleExpand = { code ->
                                expandedDisciplineCode = if (expandedDisciplineCode == code) null else code
                            },
                            onToggleTurma = { code, turmaId ->
                                val (nextScenario, msg) = SemesterPlannerEngine.toggleTurmaInScenario(
                                    activeScenario,
                                    code,
                                    turmaId
                                )
                                updateActiveScenario { nextScenario }
                                feedbackBanner = msg to false
                            },
                            onSetSeatOrClassRequest = handleSaveSeatRequest,
                            onOpenRefreshSheet = {
                                refreshSheetMessage = null
                                refreshSheetIsError = false
                                activeSheet = ActivePlannerSheet.Refresh
                            },
                            modifier = Modifier
                                .widthIn(min = 270.dp, max = 380.dp)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    // Layout Portrait: aba ativa (Grade ou Catálogo)
                    val plannerReduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
                    AnimatedContent(
                        targetState = portraitTab,
                        transitionSpec = {
                            CampusMotion.directionalTabTransform(
                                reduceMotion = plannerReduceMotion,
                                forward = targetState.ordinal >= initialState.ordinal
                            )
                        },
                        label = "PlannerPortraitTabContent",
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) { activePortraitTab ->
                        if (activePortraitTab == PortraitPlannerTab.GRID) {
                            SemesterPlannerGridPane(
                                scenario = activeScenario,
                                occupancy = occupancy,
                                turnoFilter = turnoFilter,
                                onSelectTurno = { turnoFilter = it },
                                highlightLegend = highlightLegend,
                                combinationsCount = combinations.size,
                                currentCombinationIndex = currentCombinationIdx,
                                onStepCombination = ::stepCombination,
                                isLandscapePane = false,
                                onClickOccupied = { code, turmaId ->
                                    activeSheet = ActivePlannerSheet.TurmaDetail(code, turmaId)
                                },
                                onClickConflict = { day, time ->
                                    activeSheet = ActivePlannerSheet.Conflict(day, time)
                                },
                                onClickEmptyCell = { day, time ->
                                    slotFilter = PlannerSlotFilter(day = day, time = time)
                                    catalogScopeFilter = PlannerCatalogScopeFilter.ALL
                                    portraitTab = PortraitPlannerTab.CATALOG
                                },
                                onToggleBlockSlot = { day, time ->
                                    val (nextScenario, nowBlocked) = SemesterPlannerEngine.toggleBlockedSlot(
                                        activeScenario,
                                        day,
                                        time
                                    )
                                    updateActiveScenario { nextScenario }
                                    feedbackBanner = (if (nowBlocked) "Horário bloqueado." else "Horário liberado.") to false
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            SemesterPlannerCatalogPane(
                                offerings = allOfferings,
                                departments = baseCatalog.departments,
                                scenario = activeScenario,
                                occupancy = occupancy,
                                evaluationsByCode = evaluationsByCode,
                                searchQuery = searchQuery,
                                onSearchQueryChange = { searchQuery = it },
                                catalogScopeFilter = catalogScopeFilter,
                                onCatalogScopeFilterChange = { catalogScopeFilter = it },
                                hasStudentMatrix = hasMatchedStudentMatrix,
                                matrixCourseCodes = matrixCourseCodes,
                                completedCodes = completedCodes,
                                enrolledCourseCodes = enrolledCourseCodes,
                                deptFilter = deptFilter,
                                onDeptFilterChange = { deptFilter = it },
                                slotFilter = slotFilter,
                                onClearSlotFilter = { slotFilter = null },
                                expandedDisciplineCode = expandedDisciplineCode,
                                onToggleExpand = { code ->
                                    expandedDisciplineCode = if (expandedDisciplineCode == code) null else code
                                },
                                onToggleTurma = { code, turmaId ->
                                    val (nextScenario, msg) = SemesterPlannerEngine.toggleTurmaInScenario(
                                        activeScenario,
                                        code,
                                        turmaId
                                    )
                                    updateActiveScenario { nextScenario }
                                    feedbackBanner = msg to false
                                },
                                onSetSeatOrClassRequest = handleSaveSeatRequest,
                                onOpenRefreshSheet = {
                                    refreshSheetMessage = null
                                    refreshSheetIsError = false
                                    activeSheet = ActivePlannerSheet.Refresh
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }

    // =========================================================================
    // SHEETS ATIVOS
    // =========================================================================
    when (val sheet = activeSheet) {
        is ActivePlannerSheet.TurmaDetail -> {
            val offering = SemesterPlannerEngine.findOffering(allOfferings, sheet.code)
            val turma = SemesterPlannerEngine.findTurma(offering, sheet.turmaId)
            val planItem = activeScenario.items.firstOrNull {
                SemesterPlannerEngine.normalizeCode(it.code) == SemesterPlannerEngine.normalizeCode(sheet.code)
            }
            if (offering != null && turma != null) {
                PlannerTurmaDetailSheet(
                    offering = offering,
                    turma = turma,
                    planItem = planItem,
                    occupancy = occupancy,
                    blockedSlots = activeScenario.blockedSlots,
                    onSwitchTurma = { nextTurmaId ->
                        val (nextScenario, msg) = SemesterPlannerEngine.toggleTurmaInScenario(
                            activeScenario,
                            offering.code,
                            nextTurmaId
                        )
                        updateActiveScenario { nextScenario }
                        feedbackBanner = msg to false
                        activeSheet = null
                    },
                    onToggleStatus = {
                        updateActiveScenario { SemesterPlannerEngine.toggleItemStatus(it, offering.code) }
                        feedbackBanner = "Status de ${offering.code} atualizado." to false
                        activeSheet = null
                    },
                    onRemove = {
                        updateActiveScenario { SemesterPlannerEngine.removeDisciplineFromScenario(it, offering.code) }
                        feedbackBanner = "${offering.code} removida do plano." to false
                        activeSheet = null
                    },
                    onDismiss = { activeSheet = null }
                )
            } else {
                LaunchedEffect(sheet) {
                    activeSheet = null
                }
            }
        }

        is ActivePlannerSheet.Conflict -> {
            val entries = occupancy["${sheet.day}_${sheet.time}"].orEmpty()
            if (entries.size > 1) {
                PlannerConflictResolutionSheet(
                    day = sheet.day,
                    time = sheet.time,
                    entries = entries,
                    occupancy = occupancy,
                    blockedSlots = activeScenario.blockedSlots,
                    onSwitchTurma = { code, turmaId ->
                        val (nextScenario, msg) = SemesterPlannerEngine.toggleTurmaInScenario(
                            activeScenario,
                            code,
                            turmaId
                        )
                        updateActiveScenario { nextScenario }
                        feedbackBanner = msg to false
                        activeSheet = null
                    },
                    onRemoveDiscipline = { code ->
                        updateActiveScenario { SemesterPlannerEngine.removeDisciplineFromScenario(it, code) }
                        feedbackBanner = "$code removida do plano." to false
                        activeSheet = null
                    },
                    onDismiss = { activeSheet = null }
                )
            } else {
                LaunchedEffect(sheet) {
                    activeSheet = null
                }
            }
        }

        ActivePlannerSheet.Options -> {
            val currentCourseCode = activeMatrix?.courseCode.orEmpty()
            PlannerOptionsSheet(
                plannedCount = plannedCount,
                canDeleteScenario = scenarios.size > 1,
                courseCode = currentCourseCode,
                defaultWeeklyHoursLimit = defaultWeeklyHoursLimit,
                ruleSettings = ruleSettings,
                onSaveRuleSettings = { next ->
                    ruleSettings = next
                    repository.saveDynamicGridRuleSettings(next)
                    val newLimit = next.effectiveWeeklyLimitFor(currentCourseCode, defaultWeeklyHoursLimit)
                    updateActiveScenario { it.copy(maxHours = newLimit) }
                },
                onCreateNewScenario = {
                    val nextNum = scenarios.size + 1
                    val newScenario = PlannerScenario(
                        id = "plan-${System.currentTimeMillis()}",
                        name = "Plano ${activeSemester.replace('.', '/')} · Opção $nextNum",
                        maxHours = effectiveMaxHours
                    )
                    val nextList = scenarios + newScenario
                    scenarios = nextList
                    activeScenarioId = newScenario.id
                    persistCurrentState(newScenario.id, nextList, customOfferings)
                    activeSheet = null
                    feedbackBanner = "Novo cenário criado." to false
                },
                onApplyToStudies = {
                    activeSheet = null
                    openApplyConfirmation()
                },
                onOpenRefresh = {
                    refreshSheetMessage = null
                    refreshSheetIsError = false
                    activeSheet = ActivePlannerSheet.Refresh
                },
                onOpenImportJson = {
                    activeSheet = ActivePlannerSheet.ImportJson
                },
                onClearPlan = {
                    updateActiveScenario { it.copy(items = emptyList(), blockedSlots = emptySet()) }
                    activeSheet = null
                    feedbackBanner = "Turmas e bloqueios removidos deste cenário." to false
                },
                onDeleteScenario = {
                    if (scenarios.size > 1) {
                        val remaining = scenarios.filterNot { it.id == activeScenario.id }
                        scenarios = remaining
                        activeScenarioId = remaining.first().id
                        persistCurrentState(remaining.first().id, remaining, customOfferings)
                        activeSheet = null
                        feedbackBanner = "Cenário excluído." to false
                    }
                },
                onDismiss = { activeSheet = null }
            )
        }

        ActivePlannerSheet.Refresh -> {
            PlannerRefreshOfferingsSheet(
                catalog = baseCatalog,
                isRefreshing = isRefreshingOfferings,
                refreshStatusMessage = refreshSheetMessage,
                refreshIsError = refreshSheetIsError,
                onRefreshConsolidated = {
                    scope.launch {
                        isRefreshingOfferings = true
                        refreshSheetMessage = null
                        when (val result = UfopOfferingsCatalog.refreshConsolidatedFromRemote(context)) {
                            is OfferingsRefreshResult.Success -> {
                                baseCatalog = result.catalog
                                refreshSheetIsError = false
                                refreshSheetMessage = result.message
                            }
                            is OfferingsRefreshResult.Failure -> {
                                refreshSheetIsError = true
                                refreshSheetMessage = result.message
                            }
                        }
                        isRefreshingOfferings = false
                    }
                },
                onRefreshDepartmentLive = { dept ->
                    scope.launch {
                        isRefreshingOfferings = true
                        refreshSheetMessage = null
                        when (val result = UfopOfferingsCatalog.refreshDepartmentLiveFromZeppelin(context, dept)) {
                            is OfferingsRefreshResult.Success -> {
                                baseCatalog = result.catalog
                                refreshSheetIsError = false
                                refreshSheetMessage = result.message
                            }
                            is OfferingsRefreshResult.Failure -> {
                                refreshSheetIsError = true
                                refreshSheetMessage = result.message
                            }
                        }
                        isRefreshingOfferings = false
                    }
                },
                onDismiss = { activeSheet = null }
            )
        }

        ActivePlannerSheet.ImportJson -> {
            PlannerImportJsonSheet(
                onImportJson = { raw ->
                    val parsed = UfopOfferingsCatalog.parseCustomImportJson(raw)
                    parsed.fold(
                        onSuccess = { imported ->
                            val importedCodes = imported.mapTo(HashSet()) { SemesterPlannerEngine.normalizeCode(it.code) }
                            val mergedCustom = imported + customOfferings.filterNot {
                                SemesterPlannerEngine.normalizeCode(it.code) in importedCodes
                            }
                            customOfferings = mergedCustom
                            persistCurrentState(activeScenario.id, scenarios, mergedCustom)
                            expandedDisciplineCode = imported.firstOrNull()?.code
                            catalogScopeFilter = PlannerCatalogScopeFilter.ALL
                            deptFilter = "ALL"
                            portraitTab = PortraitPlannerTab.CATALOG
                            feedbackBanner = "${imported.size} ${if (imported.size == 1) "disciplina importada" else "disciplinas importadas"} para o catálogo." to false
                            null
                        },
                        onFailure = { err ->
                            err.message ?: "Não foi possível ler as ofertas informadas."
                        }
                    )
                },
                onDismiss = { activeSheet = null }
            )
        }

        null -> Unit
    }

    // =========================================================================
    // DIÁLOGO DE CONFIRMAÇÃO: "Aplicar inclusões nas minhas matérias"
    // =========================================================================
    pendingApplyPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = {
                if (!isApplying) pendingApplyPreview = null
            },
            title = {
                Text(
                    text = "Aplicar inclusões nas minhas matérias",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (preview.toAdd.isEmpty()) {
                        Text(
                            text = if (preview.skippedAlreadyEnrolledCodes.isNotEmpty()) {
                                "Todas as disciplinas planejadas (${preview.skippedAlreadyEnrolledCodes.joinToString(", ")}) já estão cadastradas em Estudos no semestre $activeSemester."
                            } else {
                                "Nenhuma turma planejada nova para adicionar em Estudos."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Text(
                            text = "Serão adicionadas ${preview.toAdd.size} ${if (preview.toAdd.size == 1) "matéria" else "matérias"} na aba Estudos ($activeSemester):",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        preview.toAdd.forEach { draft ->
                            Surface(
                                shape = CampusRadius.ControlShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${draft.displayName} (T${draft.turmaLabel})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val metaParts = buildList {
                                        if (draft.professor.isNotBlank()) add(draft.professor)
                                        if (draft.building.isNotBlank()) add(draft.building)
                                    }
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (draft.mergedSlots.isNotEmpty()) {
                                        val slotsText = draft.mergedSlots.joinToString(" · ") {
                                            "${SemesterPlannerEngine.dayLabel(it.dayKey)} ${it.startTime}–${it.endTime}"
                                        }
                                        Text(
                                            text = slotsText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        if (preview.skippedAlreadyEnrolledCodes.isNotEmpty()) {
                            Text(
                                text = "Já matriculadas (mantidas sem duplicar): ${preview.skippedAlreadyEnrolledCodes.joinToString(", ")}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (conflicts.isNotEmpty()) {
                            Text(
                                text = "Aviso: o cenário atual possui ${conflicts.size} conflito(s) de horário. Horários sobrepostos podem não ser cadastrados na grade de Estudos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = plannerConflictColor(isDark)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (preview.toAdd.isNotEmpty()) {
                    Button(
                        enabled = !isApplying,
                        onClick = {
                            if (isApplying) return@Button
                            isApplying = true
                            try {
                                runCatching {
                                    SemesterPlannerEngine.applyPlannedDraftsToRepository(
                                        repository = repository,
                                        semester = activeSemester,
                                        preview = preview
                                    )
                                }.onSuccess { result ->
                                    val appliedCodes = preview.toAdd.mapTo(HashSet()) {
                                        SemesterPlannerEngine.normalizeCode(it.code)
                                    }
                                    updateActiveScenario { sc ->
                                        sc.copy(
                                            items = sc.items.map { item ->
                                                if (SemesterPlannerEngine.normalizeCode(item.code) in appliedCodes) {
                                                    item.copy(status = PlannerItemStatus.ENROLLED)
                                                } else {
                                                    item
                                                }
                                            }
                                        )
                                    }
                                    val msg = buildString {
                                        append("${result.addedCoursesCount} ${if (result.addedCoursesCount == 1) "matéria adicionada" else "matérias adicionadas"} em Estudos")
                                        if (result.addedSlotsCount > 0) {
                                            append(" (${result.addedSlotsCount} horários)")
                                        }
                                        append(".")
                                        if (result.slotConflictWarnings.isNotEmpty()) {
                                            append(" ${result.slotConflictWarnings.size} horário(s) ignorado(s) por choque.")
                                        }
                                    }
                                    feedbackBanner = msg to result.slotConflictWarnings.isNotEmpty()
                                    pendingApplyPreview = null
                                }.onFailure { err ->
                                    feedbackBanner = (err.message?.takeIf { it.isNotBlank() }
                                        ?: "Não foi possível aplicar as inclusões em Estudos. Tente novamente.") to true
                                    pendingApplyPreview = null
                                }
                            } finally {
                                isApplying = false
                            }
                        },
                        modifier = Modifier.heightIn(min = minTouch)
                    ) {
                        Text("Confirmar e aplicar")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isApplying,
                    onClick = { pendingApplyPreview = null },
                    modifier = Modifier.heightIn(min = minTouch)
                ) {
                    Text(if (preview.toAdd.isEmpty()) "Fechar" else "Cancelar")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannerTopBar(
    availableWidth: Dp,
    isLandscapeSplit: Boolean,
    scenarios: List<PlannerScenario>,
    activeScenario: PlannerScenario,
    totalWeeklyHours: Int,
    effectiveMaxHours: Int,
    weeklyHoursIncreaseExtra: Int,
    plannedCount: Int,
    enrolledCount: Int,
    conflictsCount: Int,
    highlightLegend: PlannerLegendHighlight?,
    onSelectScenario: (String) -> Unit,
    onToggleLegend: (PlannerLegendHighlight) -> Unit,
    onOpenRefresh: () -> Unit,
    onOpenOptions: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val minTouch = campusTouchTargetSize()
    val compactRefreshButton = availableWidth < 400.dp
    val showInlineLandscapeMeta = isLandscapeSplit && availableWidth >= 900.dp
    val showStackedLandscapeMeta = isLandscapeSplit && availableWidth < 900.dp

    val renderLandscapeMetaContent: @Composable () -> Unit = {
        ScenarioDropdownPill(
            scenarios = scenarios,
            activeScenario = activeScenario,
            onSelectScenario = onSelectScenario,
            modifier = Modifier.widthIn(min = 160.dp, max = 230.dp)
        )

        val ratio = (totalWeeklyHours.toFloat() / effectiveMaxHours.coerceAtLeast(1).toFloat())
            .coerceIn(0f, 1f)
        val barColor = hoursProgressColor(totalWeeklyHours, effectiveMaxHours, isDark)
        Column(
            modifier = Modifier.width(72.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "$totalWeeklyHours/${effectiveMaxHours}h",
                style = MaterialTheme.typography.labelSmall.tabularNums(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CampusRadius.ChipShape),
                color = barColor,
                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                gapSize = 0.dp,
                drawStopIndicator = {}
            )
        }

        if (weeklyHoursIncreaseExtra > 0) {
            Surface(
                shape = CampusRadius.ChipShape,
                color = Color(if (isDark) 0xFF3A2B14 else 0xFFFEF5E7)
            ) {
                Text(
                    text = "+${weeklyHoursIncreaseExtra}h Aumento",
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    fontWeight = FontWeight.Bold,
                    color = Color(if (isDark) 0xFFF5C26B else 0xFF8A5608),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        LegendCounterPill(
            label = "Incl.",
            count = plannedCount,
            accentColor = plannerPlannedColor(isDark),
            selected = highlightLegend == PlannerLegendHighlight.PLANNED,
            onClick = { onToggleLegend(PlannerLegendHighlight.PLANNED) }
        )
        LegendCounterPill(
            label = "Matr.",
            count = enrolledCount,
            accentColor = plannerEnrolledColor(isDark),
            selected = highlightLegend == PlannerLegendHighlight.ENROLLED,
            onClick = { onToggleLegend(PlannerLegendHighlight.ENROLLED) }
        )
        LegendCounterPill(
            label = "Confl.",
            count = conflictsCount,
            accentColor = plannerConflictColor(isDark),
            selected = highlightLegend == PlannerLegendHighlight.CONFLICT,
            onClick = { onToggleLegend(PlannerLegendHighlight.CONFLICT) }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minWidth = minTouch, minHeight = minTouch)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Voltar para Curso"
                    )
                }

                Text(
                    text = "Planejador",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (showInlineLandscapeMeta) {
                    Spacer(modifier = Modifier.width(4.dp))
                    renderLandscapeMetaContent()
                }
            }

            if (compactRefreshButton) {
                IconButton(
                    onClick = onOpenRefresh,
                    modifier = Modifier.defaultMinSize(minWidth = minTouch, minHeight = minTouch)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Atualizar ofertas",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            } else {
                Surface(
                    onClick = onOpenRefresh,
                    shape = CampusRadius.ChipShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Atualizar ofertas",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            IconButton(
                onClick = onOpenOptions,
                modifier = Modifier.defaultMinSize(minWidth = minTouch, minHeight = minTouch)
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "Opções do Planejador"
                )
            }
        }

        if (showStackedLandscapeMeta) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                renderLandscapeMetaContent()
            }
        }
    }
}

@Composable
private fun PortraitSummaryHeader(
    scenarios: List<PlannerScenario>,
    activeScenario: PlannerScenario,
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    totalWeeklyHours: Int,
    effectiveMaxHours: Int,
    weeklyHoursIncreaseExtra: Int,
    plannedCount: Int,
    enrolledCount: Int,
    conflictsCount: Int,
    highlightLegend: PlannerLegendHighlight?,
    onSelectScenario: (String) -> Unit,
    onToggleLegend: (PlannerLegendHighlight) -> Unit,
    onApplyToStudies: () -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val minTouch = campusTouchTargetSize()
    val pct = if (effectiveMaxHours > 0) {
        ((totalWeeklyHours * 100f) / effectiveMaxHours.toFloat()).toInt()
    } else {
        0
    }
    val ratio = (totalWeeklyHours.toFloat() / effectiveMaxHours.coerceAtLeast(1).toFloat())
        .coerceIn(0f, 1f)
    val barColor = hoursProgressColor(totalWeeklyHours, effectiveMaxHours, isDark)

    CampusSurfaceCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ScenarioDropdownPill(
                    scenarios = scenarios,
                    activeScenario = activeScenario,
                    onSelectScenario = onSelectScenario,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onToggleCollapse,
                    modifier = Modifier.defaultMinSize(minWidth = minTouch, minHeight = minTouch)
                ) {
                    Icon(
                        imageVector = if (collapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                        contentDescription = if (collapsed) "Expandir resumo do plano" else "Recolher resumo do plano"
                    )
                }
            }

            if (!collapsed) {
                val turmasCount = activeScenario.items.size
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$totalWeeklyHours/${effectiveMaxHours}h semanais ($pct%) · $turmasCount ${if (turmasCount == 1) "turma" else "turmas"}",
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (weeklyHoursIncreaseExtra > 0) {
                        Surface(
                            shape = CampusRadius.ChipShape,
                            color = Color(if (isDark) 0xFF3A2B14 else 0xFFFEF5E7)
                        ) {
                            Text(
                                text = "+${weeklyHoursIncreaseExtra}h Aumento",
                                style = MaterialTheme.typography.labelSmall.tabularNums(),
                                fontWeight = FontWeight.Bold,
                                color = Color(if (isDark) 0xFFF5C26B else 0xFF8A5608),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CampusRadius.ChipShape),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendCounterPill(
                        label = "Inclusões",
                        count = plannedCount,
                        accentColor = plannerPlannedColor(isDark),
                        selected = highlightLegend == PlannerLegendHighlight.PLANNED,
                        onClick = { onToggleLegend(PlannerLegendHighlight.PLANNED) },
                        modifier = Modifier.weight(1.0f)
                    )
                    LegendCounterPill(
                        label = "Matriculadas",
                        count = enrolledCount,
                        accentColor = plannerEnrolledColor(isDark),
                        selected = highlightLegend == PlannerLegendHighlight.ENROLLED,
                        onClick = { onToggleLegend(PlannerLegendHighlight.ENROLLED) },
                        modifier = Modifier.weight(1.30f)
                    )
                    LegendCounterPill(
                        label = "Conflitos",
                        count = conflictsCount,
                        accentColor = plannerConflictColor(isDark),
                        selected = highlightLegend == PlannerLegendHighlight.CONFLICT,
                        onClick = { onToggleLegend(PlannerLegendHighlight.CONFLICT) },
                        modifier = Modifier.weight(0.95f)
                    )
                }

                if (plannedCount > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Surface(
                        onClick = onApplyToStudies,
                        shape = CampusRadius.ChipShape,
                        color = plannerPlannedColor(isDark).copy(alpha = if (isDark) 0.20f else 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = minTouch)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.PlaylistAddCheck,
                                contentDescription = null,
                                tint = plannerPlannedColor(isDark),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Aplicar inclusões nas minhas matérias ($plannedCount)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScenarioDropdownPill(
    scenarios: List<PlannerScenario>,
    activeScenario: PlannerScenario,
    onSelectScenario: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = CampusRadius.ChipShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = activeScenario.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = "Selecionar cenário",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            border = campusCardBorder()
        ) {
            scenarios.forEach { sc ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = sc.name,
                            fontWeight = if (sc.id == activeScenario.id) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        onSelectScenario(sc.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun LegendCounterPill(
    label: String,
    count: Int,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalCampusThemeController.current.isDark
    Surface(
        selected = selected,
        onClick = onClick,
        shape = CampusRadius.ChipShape,
        color = if (selected) {
            accentColor.copy(alpha = if (isDark) 0.28f else 0.18f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        border = BorderStroke(
            width = if (selected) 1.3.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics {
                this.selected = selected
                contentDescription = "$label: $count"
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CampusRadius.ChipShape)
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall.tabularNums(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private val PLANNER_TAB_SPRING_SPEC = spring<Float>(dampingRatio = 0.80f, stiffness = 420f)

@Composable
private fun PortraitTabBar(
    selectedTab: PortraitPlannerTab,
    onSelectTab: (PortraitPlannerTab) -> Unit
) {
    val tabs = PortraitPlannerTab.entries
    val tabCount = tabs.size
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val a11y = LocalCampusAccessibility.current.settings
    val reduceMotion = a11y.reduceMotion
    val highContrast = a11y.highContrastMode
    val minTouch = campusTouchTargetSize()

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

    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    var isDragging by remember { mutableStateOf(false) }
    var dragIndexFloat by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    var hoveredIndex by remember { mutableIntStateOf(selectedIndex) }
    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val currentOnSelectTab by rememberUpdatedState(onSelectTab)
    val visualSelectedTab = if (isDragging) {
        tabs[hoveredIndex.coerceIn(0, tabCount - 1)]
    } else {
        selectedTab
    }

    val animatedIndexState = animateFloatAsState(
        targetValue = if (isDragging) dragIndexFloat else selectedIndex.toFloat(),
        animationSpec = if (reduceMotion || isDragging) snap() else PLANNER_TAB_SPRING_SPEC,
        label = "PlannerTabPillSlideIndex"
    )
    val pillScaleState = animateFloatAsState(
        targetValue = if (isDragging && !reduceMotion) 1.03f else 1f,
        animationSpec = if (reduceMotion) snap() else PLANNER_TAB_SPRING_SPEC,
        label = "PlannerTabPillScale"
    )

    val pillHeight = minTouch.coerceAtLeast(44.dp)

    Surface(
        shape = CampusRadius.ChipShape,
        color = trackBg,
        border = campusCardBorder(strokeWidth = if (highContrast) 2.dp else 1.dp)
            ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CampusSpacing.Xs)
        ) {
            val gapDp = CampusSpacing.Xs
            val gapPx = with(density) { gapDp.toPx() }
            val totalWidthPx = constraints.maxWidth.toFloat()
            val slotWidthPx = ((totalWidthPx - gapPx * (tabCount - 1)) / tabCount).coerceAtLeast(0f)
            val slotWidthDp = with(density) { slotWidthPx.toDp() }
            val rtlSign = if (isRtl) -1f else 1f

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pillHeight)
                    .pointerInput(totalWidthPx, slotWidthPx, gapPx, tabCount, isRtl) {
                        val stepPx = slotWidthPx + gapPx
                        if (stepPx <= 0f || tabCount <= 0) return@pointerInput
                        fun computeIndexFloat(x: Float): Float {
                            val visualX = if (isRtl) totalWidthPx - x else x
                            return ((visualX - slotWidthPx / 2f) / stepPx)
                                .coerceIn(0f, (tabCount - 1).toFloat())
                        }
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                val idxFloat = computeIndexFloat(startOffset.x)
                                val idx = idxFloat.roundToInt().coerceIn(0, tabCount - 1)
                                dragIndexFloat = idxFloat
                                hoveredIndex = idx
                                isDragging = true
                                if (tabs[idx] != currentSelectedTab) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val idxFloat = computeIndexFloat(change.position.x)
                                val idx = idxFloat.roundToInt().coerceIn(0, tabCount - 1)
                                dragIndexFloat = idxFloat
                                if (idx != hoveredIndex) {
                                    hoveredIndex = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                val targetTab = tabs[hoveredIndex.coerceIn(0, tabCount - 1)]
                                isDragging = false
                                currentOnSelectTab(targetTab)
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
                    tabs.forEach { tab ->
                        val isVisuallySelected = visualSelectedTab == tab
                        val isSemanticallySelected = selectedTab == tab
                        val itemColor by animateColorAsState(
                            targetValue = if (isVisuallySelected) {
                                selectedContentColor
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = if (reduceMotion) snap() else spring(),
                            label = "PlannerTabContent_${tab.name}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = pillHeight)
                                .clip(CampusRadius.ChipShape)
                                .semantics {
                                    selected = isSemanticallySelected
                                    contentDescription = "Aba ${tab.label}"
                                }
                                .clickable(
                                    role = Role.Tab,
                                    onClick = { onSelectTab(tab) }
                                )
                                .padding(horizontal = CampusSpacing.Sm),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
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

private fun hoursProgressColor(totalHours: Int, maxHours: Int, isDark: Boolean): Color {
    val safeMax = maxHours.coerceAtLeast(1)
    val pct = (totalHours * 100) / safeMax
    val base = when {
        totalHours > safeMax -> plannerConflictColor(isDark)
        pct >= 90 -> StatusCancelledAmber
        else -> plannerPlannedColor(isDark)
    }
    return accessibleTextColor(base, isDark)
}
