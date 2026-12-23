package br.ufop.campus.ui.course

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.ufop.campus.core.curriculum.UfopCurriculumCatalog
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.TranscriptCourseEntry
import br.ufop.campus.core.ffi.normalizeUfopPortugueseText
import br.ufop.campus.ui.curriculum.CurriculumMatrixModal
import br.ufop.campus.ui.planner.SemesterPlannerScreen
import br.ufop.campus.ui.designsystem.CampusBannerHost
import br.ufop.campus.ui.designsystem.CampusBannerItem
import br.ufop.campus.ui.designsystem.CampusBannerPriority
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusMetricTile
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusPredictiveSubViewHost
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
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
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.tabularNums

internal enum class CourseSubView(val title: String) {
    CRE_METRICS("Métricas & CRE"),
    CALENDAR("Calendário Acadêmico"),
    DOCUMENTS_PDF("Importar Documentos (PDF)")
}

internal data class CourseHubRouteState(
    val subView: CourseSubView?
) {
    val depth: Int
        get() = if (subView == null) 0 else 1
}

internal fun resolveParentCourseRouteState(state: CourseHubRouteState): CourseHubRouteState? =
    if (state.subView != null) CourseHubRouteState(subView = null) else null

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
    }

    val launchers = rememberProfileDocumentLaunchers(
        context = context,
        repository = repository,
        scope = scope,
        activeSemester = activeSemester,
        onAvatarUpdated = {}
    )

    val matchedCourse = uiState.matchedCatalogCourse

    val matrixSubtitle = remember(matchedCourse, studentProfile.courseName) {
        when {
            matchedCourse != null && matchedCourse.subjects.isNotEmpty() -> {
                val versionSuffix = matchedCourse.curriculumVersion.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                "${matchedCourse.code}$versionSuffix · ${matchedCourse.subjects.size} componentes · ${formatCurriculumHours(matchedCourse.chTotal)}h total"
            }
            matchedCourse != null -> {
                "${matchedCourse.code} · ${matchedCourse.name} · ${formatCurriculumHours(matchedCourse.chTotal)}h total"
            }
            studentProfile.courseName.isNotBlank() -> {
                "${normalizeUfopPortugueseText(studentProfile.courseName)} · 54 cursos UFOP"
            }
            else -> "Consultar catálogo com 54 cursos UFOP"
        }
    }

    val dynamicGridSubtitle = remember(dynamicGridResolution, dynamicGridSummary, studentProfile.courseName) {
        val completedStr = formatCurriculumHours(dynamicGridSummary.completedHours)
        val gridTotalStr = formatCurriculumHours(dynamicGridSummary.totalGridHours)
        when {
            dynamicGridResolution.isCourseMatched ->
                "${activeDynamicMatrix.courseName} · ${activeDynamicMatrix.curriculumLabel} · $completedStr/${gridTotalStr}h em disciplinas (${dynamicGridSummary.completionPercent}%)"
            studentProfile.courseName.isNotBlank() ->
                "Detalhamento pendente para ${studentProfile.courseName.trim()} · Toque para explorar"
            else ->
                "${activeDynamicMatrix.courseName} · $completedStr/${gridTotalStr}h em disciplinas (${dynamicGridSummary.completionPercent}%)"
        }
    }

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
    val integralHoursLabel = remember(resolvedCompletedHours, resolvedTotalCourseHours) {
        "${formatCurriculumHours(resolvedCompletedHours)}/${formatCurriculumHours(resolvedTotalCourseHours)}h"
    }
    val completionRatio = remember(resolvedCompletedHours, resolvedTotalCourseHours) {
        (resolvedCompletedHours.toFloat() / resolvedTotalCourseHours.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    }

    val courseHeaderSubtitle = remember(studentProfile.courseName, activeSemester) {
        val cleanCourse = studentProfile.courseName.trim()
        if (cleanCourse.isNotBlank()) {
            "${normalizeUfopPortugueseText(cleanCourse)} · Semestre $activeSemester"
        } else {
            "Jornada Acadêmica · Semestre $activeSemester"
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
            id = "course_semester_planner",
            icon = Icons.AutoMirrored.Outlined.EventNote,
            title = "Planejador de Semestre",
            subtitle = "Monte horários de ${activeSemester.replace('.', '/')} sem conflitos e aplique em Estudos",
            isSelected = false,
            onClick = openPlannerAction
        ),
        CourseCanonicalEntry(
            id = "course_dynamic_grid",
            icon = Icons.Outlined.AccountTree,
            title = "Grade Dinâmica",
            subtitle = dynamicGridSubtitle,
            isSelected = false,
            onClick = onOpenDynamicGrid
        ),
        CourseCanonicalEntry(
            id = "course_curriculum_matrix",
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            title = "Matriz Curricular",
            subtitle = matrixSubtitle,
            isSelected = false,
            onClick = openCurriculumMatrixAction
        ),
        CourseCanonicalEntry(
            id = "course_documents_pdf",
            icon = Icons.Outlined.PictureAsPdf,
            title = "Importar Documentos (PDF)",
            subtitle = "Histórico Escolar e Atestado de Matrícula · leitura local em memória",
            isSelected = adaptive.useTwoPaneLayout && rightSubView == CourseSubView.DOCUMENTS_PDF,
            onClick = { activeSubView = CourseSubView.DOCUMENTS_PDF }
        ),
        CourseCanonicalEntry(
            id = "course_academic_calendar",
            icon = Icons.Outlined.CalendarMonth,
            title = "Calendário Acadêmico",
            subtitle = "2026.2, 2027.1 e 2027.2 · ${profileSummary.calendarEvents.size} marcos ativos",
            isSelected = adaptive.useTwoPaneLayout && rightSubView == CourseSubView.CALENDAR,
            onClick = { activeSubView = CourseSubView.CALENDAR }
        ),
        CourseCanonicalEntry(
            id = "course_metrics_cre",
            icon = Icons.Outlined.Analytics,
            title = "Métricas & CRE",
            subtitle = "Histórico por semestre, simulador de notas e frequência",
            isSelected = adaptive.useTwoPaneLayout && rightSubView == CourseSubView.CRE_METRICS,
            onClick = { activeSubView = CourseSubView.CRE_METRICS }
        )
    )

    val renderOverviewPane: @Composable () -> Unit = {
        CampusPageHeader(
            title = "Curso",
            subtitle = courseHeaderSubtitle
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            CampusMetricTile(
                value = creDisplayValue,
                label = "CRE Geral",
                caption = "${creReport.totalApproved} aprovadas",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                onClick = { activeSubView = CourseSubView.CRE_METRICS }
            )
            CampusMetricTile(
                value = "$integralPercent%",
                label = "Integralizado",
                caption = integralHoursLabel,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                onClick = onOpenDynamicGrid
            )
        }

        CampusSurfaceCard {
            Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
                Text(
                    text = "Resumo de Progresso",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                LinearProgressIndicator(
                    progress = { completionRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CampusRadius.ChipShape),
                    color = accessibleTextColor(StatusAttendingGreen, isDark, MaterialTheme.colorScheme.surface),
                    trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )

                Text(
                    text = "$integralHoursLabel do curso · ${profileSummary.totalAbsences}/${profileSummary.totalMaxAbsences} faltas no semestre $activeSemester",
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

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
                CampusSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)) {
                        Text(
                            text = "Documentos Oficiais da UFOP",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Importe o Histórico Escolar para atualizar CRE, horas concluídas e Grade Dinâmica, ou o Atestado de Matrícula para preencher sua grade semanal do semestre $activeSemester.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = launchers.launchTranscriptPdfPicker,
                            enabled = !launchers.isImportingTranscript,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouchTarget),
                            shape = CampusRadius.ChipShape
                        ) {
                            if (launchers.isImportingTranscript) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                                Text(
                                    text = "Processando Histórico...",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                                Text(
                                    text = "Importar Histórico Escolar (PDF)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = launchers.launchEnrollmentPdfPicker,
                            enabled = !launchers.isImportingPdf,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouchTarget),
                            shape = CampusRadius.ChipShape
                        ) {
                            if (launchers.isImportingPdf) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                                Text(
                                    text = "Processando Atestado...",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                                Text(
                                    text = "Importar Atestado de Matrícula (PDF)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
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
                    }
                }

                CampusSurfaceCard(useSurface2 = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)) {
                            Text(
                                text = "Privacidade garantida",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Os documentos PDF são lidos exclusivamente em memória no seu dispositivo e descartados logo após a extração. Nenhum arquivo é enviado para servidores externos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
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
                        .padding(bottom = adaptive.bottomContentPaddingDp.dp),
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
                onDismiss = { showCurriculumMatrixModal = false }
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
