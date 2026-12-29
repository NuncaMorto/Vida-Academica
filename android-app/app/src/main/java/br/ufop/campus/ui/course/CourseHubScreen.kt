package br.ufop.campus.ui.course

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.TranscriptCourseEntry
import br.ufop.campus.core.ffi.normalizeUfopPortugueseText
import br.ufop.campus.ui.curriculum.CurriculumMatrixModal
import br.ufop.campus.ui.planner.SemesterPlannerScreen
import br.ufop.campus.ui.designsystem.CampusBannerHost
import br.ufop.campus.ui.designsystem.CampusBannerItem
import br.ufop.campus.ui.designsystem.CampusBannerPriority
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusPredictiveSubViewHost
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusSquircleIconTile
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.profile.AcademicCalendarSubView
import br.ufop.campus.ui.profile.PendingCalendarUpdateBanner
import br.ufop.campus.ui.profile.ProfileMetricsAndCreTab
import br.ufop.campus.ui.profile.ProfileViewModel
import br.ufop.campus.ui.profile.SettingsMenuRow
import br.ufop.campus.ui.profile.SettingsSubViewHeader
import br.ufop.campus.ui.profile.StatusFeedbackBanner
import br.ufop.campus.ui.profile.TranscriptGradeSimulatorDialog
import br.ufop.campus.ui.profile.formatCurriculumHours
import br.ufop.campus.ui.profile.formatScore
import br.ufop.campus.ui.profile.rememberProfileDocumentLaunchers
import br.ufop.campus.ui.theme.CampusFoldPosture
import br.ufop.campus.ui.theme.CampusWindowWidthClass
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.semanticAbsenceRiskLevel
import br.ufop.campus.ui.theme.tabularNums

internal enum class CourseSubView(val title: String) {
    CRE_METRICS("Métricas & CRE"),
    CALENDAR("Calendário Acadêmico"),
    DOCUMENTS_PDF("Importar Documentos")
}

internal data class CourseHubRouteState(
    val subView: CourseSubView?
) {
    val depth: Int
        get() = if (subView == null) 0 else 1
}

internal fun resolveParentCourseRouteState(state: CourseHubRouteState): CourseHubRouteState? =
    if (state.subView != null) CourseHubRouteState(subView = null) else null

internal enum class CourseHeroAbsenceTone {
    NEUTRAL,
    SAFE_GREEN,
    WARNING_AMBER,
    DANGER_RED
}

internal fun resolveCourseHeroAbsenceTone(
    isCreHidden: Boolean,
    totalAbsences: Int,
    totalMaxAbsences: Int,
    coursesAtRisk: Int,
    hasDisciplineInAttention: Boolean
): CourseHeroAbsenceTone {
    if (isCreHidden) return CourseHeroAbsenceTone.NEUTRAL
    val overallRisk = semanticAbsenceRiskLevel(totalAbsences, totalMaxAbsences)
    return when {
        coursesAtRisk > 0 || overallRisk >= 2 -> CourseHeroAbsenceTone.DANGER_RED
        hasDisciplineInAttention || overallRisk == 1 -> CourseHeroAbsenceTone.WARNING_AMBER
        totalMaxAbsences > 0 && totalAbsences > 0 -> CourseHeroAbsenceTone.SAFE_GREEN
        else -> CourseHeroAbsenceTone.NEUTRAL
    }
}

internal fun normalizeCourseDocumentKind(rawKind: String): String =
    if (rawKind == "TRANSCRIPT") "TRANSCRIPT" else "ENROLLMENT"

internal fun formatCourseDocumentsCtaLabel(selectedDocKind: String): String =
    when (normalizeCourseDocumentKind(selectedDocKind)) {
        "TRANSCRIPT" -> "Selecionar Histórico Escolar (PDF)"
        else -> "Selecionar Atestado de Matrícula (PDF)"
    }

private data class CourseCanonicalEntry(
    val id: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String,
    val isSelected: Boolean,
    val onClick: () -> Unit
)

@Composable
fun CourseHubScreen(
    repository: CampusCoreRepository,
    onOpenDynamicGrid: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSemesterPlanner: (() -> Unit)? = null,
    onOpenCurriculumMatrix: ((initialCourseQuery: String) -> Unit)? = null,
    hasExternalModalOverlay: Boolean = false,
    onSubViewActiveChanged: (Boolean) -> Unit = {},
    viewModel: ProfileViewModel? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val adaptive = LocalCampusAdaptiveLayout.current
    val a11y = LocalCampusAccessibility.current.settings
    val isDark = LocalCampusThemeController.current.isDark
    val minTouchTarget = campusTouchTargetSize()

    val fallbackViewModel = if (viewModel == null) {
        remember(repository) { ProfileViewModel(repository = repository) }
    } else {
        null
    }
    DisposableEffect(fallbackViewModel) {
        onDispose {
            fallbackViewModel?.close()
        }
    }
    val activeViewModel = viewModel ?: fallbackViewModel!!
    val uiState by activeViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(activeViewModel, context) {
        activeViewModel.ensureCatalogLoaded(context)
    }

    val mutationVersion = uiState.mutationVersion
    val studentProfile = uiState.studentProfile
    val activeSemester = uiState.activeSemester
    val profileSummary = uiState.profileSummary
    val currentDisciplines = uiState.currentDisciplines
    val creReport = uiState.creReport
    val dynamicGridResolution = uiState.dynamicGridResolution
    val activeDynamicMatrix = dynamicGridResolution.matrix
    val dynamicGridSummary = uiState.dynamicGridSummary
    val pendingCalendarUpdate = uiState.pendingCalendarUpdate
    val isAdminUnlocked = uiState.isAdminUnlocked

    var activeSubView by rememberSaveable { mutableStateOf<CourseSubView?>(null) }
    var showCurriculumMatrixModal by rememberSaveable { mutableStateOf(false) }
    var showSemesterPlannerModal by rememberSaveable { mutableStateOf(false) }
    var editingTranscriptEntry by remember { mutableStateOf<TranscriptCourseEntry?>(null) }
    var calendarUpdateAppliedMessage by remember { mutableStateOf<String?>(null) }
    var adminPinInput by remember { mutableStateOf("") }

    LaunchedEffect(activeViewModel, activeSubView, adaptive.useTwoPaneLayout) {
        activeViewModel.setCourseHubVisibleState(
            needsMetrics = adaptive.useTwoPaneLayout || activeSubView == CourseSubView.CRE_METRICS,
            needsAdmin = activeSubView == CourseSubView.CALENDAR
        )
        onSubViewActiveChanged(!adaptive.useTwoPaneLayout && activeSubView != null)
    }

    LaunchedEffect(context) {
        CampusRepositoryHolder.loadCrePrivacyHidden(context)
    }
    val isCreHidden by CampusRepositoryHolder.crePrivacyHidden.collectAsStateWithLifecycle()

    val launchers = rememberProfileDocumentLaunchers(
        context = context,
        repository = repository,
        scope = scope,
        activeSemester = activeSemester,
        onAvatarUpdated = {}
    )

    val matchedCourse = uiState.matchedCatalogCourse

    val creAllInProgressNoGrades = remember(creReport) {
        creReport.overallCre == 0.0 &&
            creReport.semesters.isNotEmpty() &&
            creReport.semesters.all { it.approvedCount == 0 && it.failedCount == 0 && it.inProgressCount > 0 }
    }
    val creDisplayValue = if (creAllInProgressNoGrades) {
        "Em curso"
    } else {
        formatScore(creReport.overallCre, 2)
    }
    val resolvedCompletedHours = remember(creReport.completedHours, dynamicGridSummary.completedHours) {
        if (creReport.completedHours > 0) creReport.completedHours else dynamicGridSummary.completedHours
    }
    val resolvedTotalCourseHours = remember(
        creReport.completedHours,
        creReport.totalRequiredHours,
        matchedCourse?.chTotal,
        dynamicGridResolution.isCourseMatched,
        activeDynamicMatrix.totalCourseHours,
        dynamicGridSummary.totalGridHours
    ) {
        when {
            creReport.completedHours > 0 && creReport.totalRequiredHours > 0 -> creReport.totalRequiredHours
            matchedCourse != null && matchedCourse.chTotal > 0 -> matchedCourse.chTotal
            dynamicGridResolution.isCourseMatched && activeDynamicMatrix.totalCourseHours > 0 -> activeDynamicMatrix.totalCourseHours
            else -> dynamicGridSummary.totalGridHours.coerceAtLeast(1)
        }
    }
    val integralPercent = remember(resolvedCompletedHours, resolvedTotalCourseHours) {
        ((resolvedCompletedHours.toDouble() / resolvedTotalCourseHours.coerceAtLeast(1)) * 100.0)
            .toInt()
            .coerceIn(0, 100)
    }
    val completionRatio = remember(resolvedCompletedHours, resolvedTotalCourseHours) {
        (resolvedCompletedHours.toFloat() / resolvedTotalCourseHours.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    }
    val hasDisciplineInAttention = remember(currentDisciplines) {
        currentDisciplines.any { semanticAbsenceRiskLevel(it.currentAbsences, it.maxAbsences) == 1 }
    }

    val resolvedGridHours = remember(
        dynamicGridSummary.totalGridHours,
        resolvedTotalCourseHours
    ) {
        dynamicGridSummary.totalGridHours.takeIf { it > 0 } ?: resolvedTotalCourseHours
    }
    val displaySemester = remember(activeSemester) { activeSemester.replace('.', '/') }
    val courseHeaderSubtitle = remember(studentProfile.courseName, displaySemester) {
        val cleanCourse = studentProfile.courseName.trim()
        if (cleanCourse.isNotBlank()) {
            "${normalizeUfopPortugueseText(cleanCourse)} · Período $displaySemester"
        } else {
            "Jornada Acadêmica · Período $displaySemester"
        }
    }

    val hasCourseModalOverlay = hasExternalModalOverlay ||
        showSemesterPlannerModal ||
        showCurriculumMatrixModal ||
        editingTranscriptEntry != null

    val rightSubView = activeSubView ?: CourseSubView.CRE_METRICS
    val overviewScrollState = rememberScrollState()
    val contentScrollState = rememberScrollState()
    LaunchedEffect(activeSubView) {
        if (activeSubView != null) {
            contentScrollState.scrollTo(0)
        }
    }

    val openPlannerAction: () -> Unit = {
        if (onOpenSemesterPlanner != null) {
            onOpenSemesterPlanner()
        } else {
            showSemesterPlannerModal = true
        }
    }
    val openCurriculumMatrixAction: () -> Unit = {
        if (onOpenCurriculumMatrix != null) {
            onOpenCurriculumMatrix(studentProfile.courseName)
        } else {
            showCurriculumMatrixModal = true
        }
    }

    val canonicalEntries = listOf(
        CourseCanonicalEntry(
            id = "course_metrics_cre",
            icon = Icons.AutoMirrored.Outlined.ShowChart,
            title = "Métricas & CRE",
            subtitle = "Evolução semestral, médias e aprovações",
            isSelected = adaptive.useTwoPaneLayout && rightSubView == CourseSubView.CRE_METRICS,
            onClick = { activeSubView = CourseSubView.CRE_METRICS }
        ),
        CourseCanonicalEntry(
            id = "course_curriculum_matrix",
            icon = Icons.Outlined.GridView,
            title = "Matriz Curricular",
            subtitle = "Obrigatórias, optativas e carga por período",
            isSelected = false,
            onClick = openCurriculumMatrixAction
        ),
        CourseCanonicalEntry(
            id = "course_dynamic_grid",
            icon = Icons.Outlined.Hub,
            title = "Grade Dinâmica",
            subtitle = "Mapa visual de pré-requisitos em paisagem",
            isSelected = false,
            onClick = onOpenDynamicGrid
        ),
        CourseCanonicalEntry(
            id = "course_semester_planner",
            icon = Icons.Outlined.Calculate,
            title = "Planejador de Semestre",
            subtitle = "Monte combinações de horários sem conflitos",
            isSelected = false,
            onClick = openPlannerAction
        )
    )

    val secondaryCourseEntries = listOf(
        CourseCanonicalEntry(
            id = "course_academic_calendar",
            icon = Icons.Outlined.CalendarMonth,
            title = "Calendário Acadêmico",
            subtitle = "Datas letivas e marcos · ${profileSummary.calendarEvents.size} eventos",
            isSelected = adaptive.useTwoPaneLayout && rightSubView == CourseSubView.CALENDAR,
            onClick = { activeSubView = CourseSubView.CALENDAR }
        ),
        CourseCanonicalEntry(
            id = "course_documents_pdf",
            icon = Icons.Outlined.Description,
            title = "Importar Documentos (PDF)",
            subtitle = "Atestado de matrícula e histórico escolar",
            isSelected = adaptive.useTwoPaneLayout && rightSubView == CourseSubView.DOCUMENTS_PDF,
            onClick = { activeSubView = CourseSubView.DOCUMENTS_PDF }
        )
    )

    val renderOverviewPane: @Composable () -> Unit = {
        CampusPageHeader(
            title = "Curso",
            subtitle = courseHeaderSubtitle,
            trailingAction = null
        )

        if (pendingCalendarUpdate != null) {
            PendingCalendarUpdateBanner(
                pkg = pendingCalendarUpdate,
                onApply = {
                    val appliedCount = repository.applyPendingCalendarUpdate()
                    calendarUpdateAppliedMessage =
                        "Calendário ${pendingCalendarUpdate.semester} atualizado com sucesso ($appliedCount eventos aplicados)."
                }
            )
        } else if (calendarUpdateAppliedMessage != null) {
            CampusBannerHost(
                banners = listOf(
                    CampusBannerItem(
                        id = "course_calendar_applied",
                        priority = CampusBannerPriority.INFO,
                        title = "Calendário atualizado",
                        message = calendarUpdateAppliedMessage,
                        dismissible = true
                    )
                ),
                onDismiss = { calendarUpdateAppliedMessage = null }
            )
        }

        // Card Hero Unificado: CRE (com olhinho de privacidade) + Integralização + Resumo de Progresso
        CampusSurfaceCard(
            onClick = { activeSubView = CourseSubView.CRE_METRICS }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "CRE ATUAL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val creReduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnimatedContent(
                                targetState = isCreHidden,
                                transitionSpec = { CampusMotion.numericCrossfadeTransform(creReduceMotion) },
                                label = "CourseHubCrePrivacyValue"
                            ) { hidden ->
                                if (hidden) {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(
                                                role = Role.Button,
                                                onClickLabel = "Exibir CRE"
                                            ) {
                                                CampusRepositoryHolder.setCrePrivacyHidden(context, false)
                                            },
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                            ) {
                                                repeat(4) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Text(
                                        text = creDisplayValue,
                                        style = MaterialTheme.typography.headlineLarge.tabularNums(),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable(
                                        onClickLabel = if (isCreHidden) "Exibir CRE" else "Ocultar CRE"
                                    ) {
                                        CampusRepositoryHolder.setCrePrivacyHidden(context, !isCreHidden)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    modifier = Modifier.size(34.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = campusCardBorder(1.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        AnimatedContent(
                                            targetState = isCreHidden,
                                            transitionSpec = { CampusMotion.iconPopTransform(creReduceMotion) },
                                            label = "CourseHubCreEyeIcon"
                                        ) { hidden ->
                                            Icon(
                                                imageVector = if (hidden) {
                                                    Icons.Outlined.VisibilityOff
                                                } else {
                                                    Icons.Outlined.Visibility
                                                },
                                                contentDescription = if (hidden) "Exibir CRE" else "Ocultar CRE",
                                                tint = if (hidden) {
                                                    if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CampusRadius.ChipShape)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Abrir Grade Dinâmica",
                                    onClick = onOpenDynamicGrid
                                ),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Surface(
                                shape = CampusRadius.ChipShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "$integralPercent% integralizado",
                                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        val approvedLabel = if (creReport.totalApproved == 1) {
                            "1 aprovada"
                        } else {
                            "${creReport.totalApproved} aprovadas"
                        }
                        Text(
                            text = if (isCreHidden) "CRE oculto" else approvedLabel,
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val animatedCompletionRatio = br.ufop.campus.ui.designsystem.rememberFillOnEnterProgress(
                    target = completionRatio,
                    reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion,
                    key = resolvedTotalCourseHours
                )
                LinearProgressIndicator(
                    progress = { animatedCompletionRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CampusRadius.ChipShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val disciplineHoursText = if (resolvedTotalCourseHours > resolvedGridHours) {
                        "${formatCurriculumHours(resolvedCompletedHours)}h concluídas de ${formatCurriculumHours(resolvedGridHours)}h em disciplinas"
                    } else {
                        "${formatCurriculumHours(resolvedCompletedHours)}h concluídas de ${formatCurriculumHours(resolvedTotalCourseHours)}h"
                    }
                    Text(
                        text = disciplineHoursText,
                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val complementHours = (resolvedTotalCourseHours - resolvedGridHours).coerceAtLeast(0)
                    val workloadFootnote = if (complementHours > 0) {
                        "Total do curso: ${formatCurriculumHours(resolvedTotalCourseHours)}h (inclui ${formatCurriculumHours(complementHours)}h compl./TCC)"
                    } else {
                        "Semestre $displaySemester · Total do curso: ${formatCurriculumHours(resolvedTotalCourseHours)}h"
                    }
                    Text(
                        text = workloadFootnote,
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Text(
            text = "EXPLORAR CURSO",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        CampusGroupedList(items = canonicalEntries) { _, entry ->
            SettingsMenuRow(
                icon = entry.icon,
                iconTint = MaterialTheme.colorScheme.primary,
                title = entry.title,
                subtitle = entry.subtitle,
                isSelected = entry.isSelected,
                onClick = entry.onClick
            )
        }

        Text(
            text = "DOCUMENTOS E CALENDÁRIO",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        CampusGroupedList(items = secondaryCourseEntries) { _, entry ->
            SettingsMenuRow(
                icon = entry.icon,
                iconTint = MaterialTheme.colorScheme.primary,
                title = entry.title,
                subtitle = entry.subtitle,
                isSelected = entry.isSelected,
                onClick = entry.onClick
            )
        }
    }

    val renderSubViewContent: @Composable (CourseSubView) -> Unit = { subView ->
        when (subView) {
            CourseSubView.CRE_METRICS -> {
                ProfileMetricsAndCreTab(
                    profileSummary = profileSummary,
                    currentDisciplines = currentDisciplines,
                    creReport = creReport,
                    isImportingTranscript = launchers.isImportingTranscript,
                    transcriptFeedbackMessage = launchers.transcriptFeedbackMessage,
                    transcriptFeedbackIsError = launchers.transcriptFeedbackIsError,
                    onImportTranscriptPdf = launchers.launchTranscriptPdfPicker,
                    onOpenCurriculumMatrix = openCurriculumMatrixAction,
                    onSelectTranscriptEntry = { entry -> editingTranscriptEntry = entry }
                )
            }
            CourseSubView.CALENDAR -> {
                AcademicCalendarSubView(
                    repository = repository,
                    activeSemester = activeSemester,
                    mutationVersion = mutationVersion,
                    isAdminUnlocked = isAdminUnlocked,
                    adminPinInput = adminPinInput,
                    onAdminPinChange = { adminPinInput = it },
                    onUnlockAdmin = {
                        val unlocked = repository.unlockAdminMode(adminPinInput)
                        if (unlocked) {
                            adminPinInput = ""
                            launchers.setAdminFeedback(
                                "Modo administrador desbloqueado. Agora você pode importar o calendário em PDF.",
                                false
                            )
                        } else {
                            launchers.setAdminFeedback(
                                "PIN inválido. Acesso administrador negado.",
                                true
                            )
                        }
                    },
                    isPublishingCalendarPdf = launchers.isPublishingCalendarPdf,
                    onPublishCalendarPdf = launchers.launchAdminCalendarPdfPicker,
                    isExportingCalendarJson = launchers.isExportingCalendarJson,
                    onExportCalendarJson = { targetSemester ->
                        val defaultFileName =
                            "calendario_ufop_${targetSemester.replace(".", "_")}.ufopcal.json"
                        launchers.launchExportCalendarJson(defaultFileName)
                    },
                    isImportingCalendarJson = launchers.isImportingCalendarJson,
                    onImportCalendarJson = launchers.launchImportCalendarJson,
                    activePkg = pendingCalendarUpdate ?: launchers.lastPublishedPackage,
                    adminFeedbackMessage = launchers.adminFeedbackMessage,
                    adminFeedbackIsError = launchers.adminFeedbackIsError
                )
            }
            CourseSubView.DOCUMENTS_PDF -> {
                var selectedDocKind by rememberSaveable { mutableStateOf("ENROLLMENT") }
                val effectiveDocKind = normalizeCourseDocumentKind(selectedDocKind)
                val safeOfflineGreen = accessibleTextColor(StatusAttendingGreen, isDark, MaterialTheme.colorScheme.surface)
                val isBusyImporting = launchers.isImportingPdf || launchers.isImportingTranscript
                val ctaHeight = maxOf(52.dp, minTouchTarget)

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.ControlShape,
                    color = StatusAttendingGreen.copy(alpha = if (isDark) 0.16f else 0.12f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = safeOfflineGreen,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Leitura local neste aparelho",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = safeOfflineGreen
                            )
                            Text(
                                text = "Seus PDFs da Minha UFOP são lidos localmente no aparelho e nunca saem do dispositivo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = "DOCUMENTOS COMPATÍVEIS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                CampusGroupedList(
                    items = listOf(
                        Triple(
                            "ENROLLMENT",
                            "Atestado de Matrícula" to "Recomendado",
                            "Preenche grade semanal, salas e professores do semestre"
                        ),
                        Triple(
                            "TRANSCRIPT",
                            "Histórico Escolar" to "Completo",
                            "Calcula CRE, integralização e libera Grade Dinâmica"
                        )
                    )
                ) { _, (kind, titleBadge, subtitle) ->
                    val isSelected = effectiveDocKind == kind
                    DocumentAcceptedRow(
                        title = titleBadge.first,
                        badge = titleBadge.second,
                        subtitle = subtitle,
                        accentBadge = kind == "ENROLLMENT",
                        selected = isSelected,
                        onClick = { selectedDocKind = kind }
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.ControlShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = campusCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Plano de Ensino",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Para importar provas e prazos de um Plano de Ensino, abra a disciplina em Estudos → Matérias → Prazos e avaliações.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.ControlShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.72f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Como baixar na Minha UFOP?",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Acesse Minha UFOP → Documentos → salve o PDF original (não use print da tela) e selecione abaixo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                launchers.transcriptFeedbackMessage?.let { msg ->
                    StatusFeedbackBanner(
                        message = msg,
                        isError = launchers.transcriptFeedbackIsError
                    )
                }

                launchers.pdfFeedbackMessage?.let { msg ->
                    StatusFeedbackBanner(
                        message = msg,
                        isError = launchers.pdfFeedbackIsError
                    )
                }

                Button(
                    onClick = {
                        when (effectiveDocKind) {
                            "TRANSCRIPT" -> launchers.launchTranscriptPdfPicker()
                            else -> launchers.launchEnrollmentPdfPicker()
                        }
                    },
                    enabled = !isBusyImporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ctaHeight),
                    shape = CampusRadius.ControlShape
                ) {
                    if (isBusyImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                        Text(
                            text = "Processando arquivo PDF...",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.FileUpload,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                        Text(
                            text = formatCourseDocumentsCtaLabel(effectiveDocKind),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (adaptive.useTwoPaneLayout) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.40f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 12.dp, top = 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = adaptive.bottomContentPaddingDp.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                renderOverviewPane()
            }

            if (adaptive.foldPosture == CampusFoldPosture.BOOK_VERTICAL_HINGE) {
                Spacer(modifier = Modifier.width(adaptive.hingeWidthDp.coerceAtLeast(16).dp))
            }

            Column(
                modifier = Modifier
                    .weight(0.60f)
                    .fillMaxHeight()
            ) {
                SettingsSubViewHeader(
                    title = rightSubView.title,
                    showBackButton = false,
                    onBack = {}
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(contentScrollState)
                        .padding(start = 12.dp, end = 20.dp, top = 14.dp)
                        .navigationBarsPadding()
                        .padding(bottom = adaptive.bottomContentPaddingDp.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    renderSubViewContent(rightSubView)
                }
            }
        }
    } else {
        CampusPredictiveSubViewHost(
            currentState = CourseHubRouteState(activeSubView),
            parentStateOf = ::resolveParentCourseRouteState,
            depthOf = { it.depth },
            hasModalOverlay = hasCourseModalOverlay,
            reduceMotion = a11y.reduceMotion,
            useTwoPaneLayout = false,
            onBackCommit = { activeSubView = null },
            label = "CourseHubPredictiveSubViewHost",
            modifier = modifier.fillMaxSize()
        ) { routeState ->
            val layerSubView = routeState.subView
            val layerScroll = if (layerSubView == null) overviewScrollState else contentScrollState

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (layerSubView != null) {
                    SettingsSubViewHeader(
                        title = layerSubView.title,
                        backLabel = "Voltar para Curso",
                        trailingContent = if (layerSubView == CourseSubView.CRE_METRICS) {
                            {
                                Surface(
                                    shape = CampusRadius.ChipShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = displaySemester,
                                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        onBack = { activeSubView = null }
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (adaptive.widthClass == CampusWindowWidthClass.MEDIUM) {
                                Modifier
                                    .widthIn(max = 720.dp)
                                    .fillMaxWidth()
                            } else {
                                Modifier.fillMaxWidth()
                            }
                        )
                        .verticalScroll(layerScroll)
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = if (layerSubView == null) 20.dp else 14.dp
                        )
                        .navigationBarsPadding()
                        .padding(
                            bottom = if (layerSubView == null) adaptive.bottomContentPaddingDp.dp else 24.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (layerSubView == null) {
                        renderOverviewPane()
                    } else {
                        renderSubViewContent(layerSubView)
                    }
                }
            }
        }
    }

    if (showSemesterPlannerModal) {
        Dialog(
            onDismissRequest = { showSemesterPlannerModal = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            SemesterPlannerScreen(
                repository = repository,
                onDismiss = { showSemesterPlannerModal = false }
            )
        }
    }

    if (showCurriculumMatrixModal) {
        Dialog(
            onDismissRequest = { showCurriculumMatrixModal = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            CurriculumMatrixModal(
                repository = repository,
                initialCourseQuery = studentProfile.courseName,
                allowCourseSelection = true,
                onDismiss = { showCurriculumMatrixModal = false },
                onOpenDynamicGrid = {
                    showCurriculumMatrixModal = false
                    onOpenDynamicGrid()
                }
            )
        }
    }

    editingTranscriptEntry?.let { entry ->
        TranscriptGradeSimulatorDialog(
            entry = entry,
            onDismiss = { editingTranscriptEntry = null },
            onSave = { newGrade, newAbsences ->
                repository.updateTranscriptOrCourseGrade(
                    semester = entry.semester,
                    codeOrCourseId = entry.code.ifBlank { entry.id },
                    grade = newGrade,
                    absences = newAbsences
                )
                editingTranscriptEntry = null
            }
        )
    }
}

@Composable
private fun DocumentAcceptedRow(
    title: String,
    badge: String,
    subtitle: String,
    accentBadge: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CampusSquircleIconTile(
            icon = Icons.Outlined.Description,
            size = 40.dp,
            iconSize = 20.dp,
            selected = selected
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = CampusRadius.ChipShape,
                    color = if (accentBadge) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (accentBadge) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selecionado",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
