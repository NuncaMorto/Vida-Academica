package br.ufop.campus.ui.profile

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.TranscriptCourseEntry
import br.ufop.campus.ui.theme.CampusFoldPosture
import br.ufop.campus.ui.theme.CampusWindowWidthClass
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.LocalCampusRepository
import br.ufop.campus.ui.theme.LocalCampusThemeController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun shouldShowProfileDetailBackButton(
    useTwoPaneLayout: Boolean,
    hasSettingsSubSection: Boolean
): Boolean = !useTwoPaneLayout || hasSettingsSubSection

@Composable
fun ProfilePlaceholderScreen(
    modifier: Modifier
) {
    val context = LocalContext.current
    val resolvedRepository = LocalCampusRepository.current
        ?: remember(context) { CampusRepositoryHolder.getOrCreate(context) }
    ProfilePlaceholderScreen(
        repository = resolvedRepository,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilePlaceholderScreen(
    repository: CampusCoreRepository,
    modifier: Modifier = Modifier,
    onOpenDynamicGrid: () -> Unit = {},
    onReplayGuidedTour: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onAppSecurityChanged: () -> Unit = {},
    onExitApp: () -> Unit = {},
    viewModel: ProfileViewModel? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeController = LocalCampusThemeController.current
    val adaptive = LocalCampusAdaptiveLayout.current
    val accessibilityController = LocalCampusAccessibility.current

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
    val uiState by activeViewModel.uiState.collectAsState()

    LaunchedEffect(activeViewModel, context) {
        activeViewModel.ensureCatalogLoaded(context)
    }

    val mutationVersion = uiState.mutationVersion
    val studentProfile = uiState.studentProfile
    val activeSemester = uiState.activeSemester
    val profileSummary = uiState.profileSummary
    val currentDisciplines = uiState.currentDisciplines
    val creReport = uiState.creReport
    val exportFolderConfig = uiState.exportFolderConfig
    val dynamicGridResolution = uiState.dynamicGridResolution
    val activeDynamicMatrix = dynamicGridResolution.matrix
    val dynamicGridSummary = uiState.dynamicGridSummary
    val dynamicGridSubtitle = remember(dynamicGridResolution, dynamicGridSummary, studentProfile.courseName) {
        when {
            dynamicGridResolution.isCourseMatched ->
                "${activeDynamicMatrix.courseName} · ${activeDynamicMatrix.curriculumLabel} · ${dynamicGridSummary.completedHours}/${dynamicGridSummary.totalGridHours}h (${dynamicGridSummary.completionPercent}%)"
            studentProfile.courseName.isNotBlank() ->
                "Detalhamento pendente para ${studentProfile.courseName.trim()} · Toque para explorar cursos"
            else ->
                "${activeDynamicMatrix.courseName} · ${dynamicGridSummary.completedHours}/${dynamicGridSummary.totalGridHours}h (${dynamicGridSummary.completionPercent}%)"
        }
    }

    var avatarRevision by remember { mutableIntStateOf(0) }
    val avatarBitmap = rememberAvatarBitmap(studentProfile.avatarPath, avatarRevision)

    var activeDestination by rememberSaveable { mutableStateOf<ProfileDestination?>(null) }
    var activeSettingsSection by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    var showCurriculumMatrixModal by rememberSaveable { mutableStateOf(false) }
    var matrixAllowCourseSelection by rememberSaveable { mutableStateOf(false) }
    var showEditProfileSheet by remember { mutableStateOf(false) }
    var showShareScheduleSheet by remember { mutableStateOf(false) }
    var editingTranscriptEntry by remember { mutableStateOf<TranscriptCourseEntry?>(null) }

    LaunchedEffect(activeViewModel, activeDestination, adaptive.useTwoPaneLayout) {
        activeViewModel.setVisibleDestination(activeDestination, adaptive.useTwoPaneLayout)
    }

    LaunchedEffect(activeDestination) {
        if (activeDestination != ProfileDestination.SETTINGS) {
            activeSettingsSection = null
        }
    }

    val isBackHandlerEnabled = if (adaptive.useTwoPaneLayout) {
        activeSettingsSection != null ||
            (activeDestination != null && activeDestination != ProfileDestination.METRICS_CRE)
    } else {
        activeDestination != null
    }
    BackHandler(enabled = isBackHandlerEnabled) {
        if (activeSettingsSection != null) {
            activeSettingsSection = null
        } else if (adaptive.useTwoPaneLayout) {
            activeDestination = ProfileDestination.METRICS_CRE
        } else {
            activeDestination = null
        }
    }

    var isRefreshingWeather by remember { mutableStateOf(false) }
    var weatherFeedback by remember { mutableStateOf<String?>(null) }
    var backupStatusMessage by remember { mutableStateOf<String?>(null) }

    val pendingCalendarUpdate = uiState.pendingCalendarUpdate
    val isAdminUnlocked = uiState.isAdminUnlocked
    var calendarUpdateAppliedMessage by remember { mutableStateOf<String?>(null) }
    var adminPinInput by remember { mutableStateOf("") }

    var logoutStep by rememberSaveable { mutableStateOf(LogoutStep.NONE) }
    var logoutBackupPassword by remember { mutableStateOf("") }
    var logoutBackupError by remember { mutableStateOf<String?>(null) }
    var isExportingLogoutBackup by remember { mutableStateOf(false) }
    var logoutBackupSavedPath by remember { mutableStateOf<String?>(null) }
    var logoutBackupShareUri by remember { mutableStateOf<Uri?>(null) }
    var logoutBackupShareFilename by remember { mutableStateOf("campus_ufop_backup.ufopbackup") }
    var isClearingForLogout by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        repository.refreshWeatherIfNeeded(force = false)
    }

    val launchers = rememberProfileDocumentLaunchers(
        context = context,
        repository = repository,
        scope = scope,
        activeSemester = activeSemester,
        onAvatarUpdated = { avatarRevision += 1 }
    )

    val contentScrollState = rememberScrollState()
    LaunchedEffect(activeDestination, activeSettingsSection) {
        contentScrollState.scrollTo(0)
    }

    val renderOverviewPane: @Composable () -> Unit = {
        ProfileOverviewPane(
            activeSemester = activeSemester,
            studentProfile = studentProfile,
            profileSummary = profileSummary,
            currentDisciplines = currentDisciplines,
            creReport = creReport,
            dynamicGridSummary = dynamicGridSummary,
            dynamicGridSubtitle = dynamicGridSubtitle,
            avatarBitmap = avatarBitmap,
            pendingCalendarUpdate = pendingCalendarUpdate,
            calendarUpdateAppliedMessage = calendarUpdateAppliedMessage,
            isDark = themeController.isDark,
            useTwoPaneLayout = adaptive.useTwoPaneLayout,
            activeDestination = activeDestination,
            onApplyPendingCalendarUpdate = {
                val appliedCount = repository.applyPendingCalendarUpdate()
                calendarUpdateAppliedMessage =
                    "Calendário ${pendingCalendarUpdate?.semester.orEmpty()} atualizado com sucesso ($appliedCount eventos aplicados)."
            },
            onDismissCalendarUpdateMessage = { calendarUpdateAppliedMessage = null },
            onEditProfile = { showEditProfileSheet = true },
            onSelectDestination = { activeDestination = it },
            onOpenDynamicGrid = onOpenDynamicGrid,
            onRequestLogout = {
                logoutBackupPassword = ""
                logoutBackupError = null
                logoutBackupSavedPath = null
                logoutBackupShareUri = null
                logoutStep = LogoutStep.BACKUP_PROMPT
            }
        )
    }

    val renderDestinationPane: @Composable (ProfileDestination) -> Unit = { destination ->
        when (destination) {
            ProfileDestination.METRICS_CRE -> {
                ProfileMetricsAndCreTab(
                    profileSummary = profileSummary,
                    currentDisciplines = currentDisciplines,
                    creReport = creReport,
                    isImportingTranscript = launchers.isImportingTranscript,
                    transcriptFeedbackMessage = launchers.transcriptFeedbackMessage,
                    transcriptFeedbackIsError = launchers.transcriptFeedbackIsError,
                    onImportTranscriptPdf = launchers.launchTranscriptPdfPicker,
                    onOpenCurriculumMatrix = {
                        matrixAllowCourseSelection = false
                        showCurriculumMatrixModal = true
                    },
                    onSelectTranscriptEntry = { entry ->
                        editingTranscriptEntry = entry
                    }
                )
            }

            ProfileDestination.SETTINGS -> {
                ProfileSettingsTab(
                    repository = repository,
                    activeSemester = activeSemester,
                    mutationVersion = mutationVersion,
                    studentProfile = studentProfile,
                    profileSummary = profileSummary,
                    exportFolderLabel = exportFolderConfig.displayLabel,
                    activeSection = activeSettingsSection,
                    onSelectSection = { activeSettingsSection = it },
                    themeController = themeController,
                    accessibilityController = accessibilityController,
                    onAppSecurityChanged = onAppSecurityChanged,
                    onBackupRestored = { avatarRevision += 1 },
                    onOpenCurriculumMatrix = {
                        matrixAllowCourseSelection = true
                        showCurriculumMatrixModal = true
                    },
                    onReplayGuidedTour = onReplayGuidedTour,
                    onSelectCampus = { campusId ->
                        repository.setActiveCampus(campusId)
                        repository.refreshWeatherIfNeeded(force = false)
                    },
                    isRefreshingWeather = isRefreshingWeather,
                    weatherFeedback = weatherFeedback,
                    onRefreshWeather = {
                        isRefreshingWeather = true
                        weatherFeedback = null
                        scope.launch {
                            val updated = withContext(Dispatchers.IO) {
                                repository.refreshWeatherIfNeeded(force = true)
                            }
                            isRefreshingWeather = false
                            weatherFeedback =
                                "Clima atualizado: ${updated.city} · ${updated.weatherTempC} °C (${updated.weatherCondition})"
                        }
                    },
                    isImportingPdf = launchers.isImportingPdf,
                    pdfFeedbackMessage = launchers.pdfFeedbackMessage,
                    pdfFeedbackIsError = launchers.pdfFeedbackIsError,
                    onImportEnrollmentPdf = launchers.launchEnrollmentPdfPicker,
                    isImportingTranscript = launchers.isImportingTranscript,
                    transcriptFeedbackMessage = launchers.transcriptFeedbackMessage,
                    transcriptFeedbackIsError = launchers.transcriptFeedbackIsError,
                    onImportTranscriptPdf = launchers.launchTranscriptPdfPicker,
                    onOpenShareSchedule = { showShareScheduleSheet = true },
                    backupStatusMessage = backupStatusMessage,
                    onExportLocalBackup = {
                        repository.flush()
                        backupStatusMessage =
                            "Cópia local dos dados do semestre $activeSemester atualizada neste aparelho."
                    },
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

            ProfileDestination.UPDATES -> {
                ProfileUpdatesSubView(onCheckForUpdates = onCheckForUpdates)
            }

            ProfileDestination.FAQ -> {
                ProfileFaqSubView()
            }
        }
    }

    ProfileAdaptiveScaffold(
        adaptive = adaptive,
        activeDestination = activeDestination,
        activeSettingsSection = activeSettingsSection,
        contentScrollState = contentScrollState,
        onSelectDestination = { activeDestination = it },
        onSelectSettingsSection = { activeSettingsSection = it },
        renderOverviewPane = renderOverviewPane,
        renderDestinationPane = renderDestinationPane,
        modifier = modifier
    )

    ProfileScreenModals(
        context = context,
        repository = repository,
        scope = scope,
        activeSemester = activeSemester,
        studentProfile = studentProfile,
        creReport = creReport,
        avatarBitmap = avatarBitmap,
        showCurriculumMatrixModal = showCurriculumMatrixModal,
        matrixAllowCourseSelection = matrixAllowCourseSelection,
        showEditProfileSheet = showEditProfileSheet,
        showShareScheduleSheet = showShareScheduleSheet,
        editingTranscriptEntry = editingTranscriptEntry,
        logoutStep = logoutStep,
        logoutBackupPassword = logoutBackupPassword,
        logoutBackupError = logoutBackupError,
        isExportingLogoutBackup = isExportingLogoutBackup,
        logoutBackupSavedPath = logoutBackupSavedPath,
        logoutBackupShareUri = logoutBackupShareUri,
        logoutBackupShareFilename = logoutBackupShareFilename,
        isClearingForLogout = isClearingForLogout,
        onDismissCurriculumMatrix = { showCurriculumMatrixModal = false },
        onDismissEditProfile = { showEditProfileSheet = false },
        onPickPhoto = launchers.launchAvatarPicker,
        onAvatarRemoved = { avatarRevision += 1 },
        onDismissShareSchedule = { showShareScheduleSheet = false },
        onScheduleImported = { count ->
            backupStatusMessage = "Grade importada com sucesso ($count disciplinas sincronizadas)."
        },
        onDismissTranscriptEntry = { editingTranscriptEntry = null },
        onLogoutBackupPasswordChange = {
            logoutBackupPassword = it
            logoutBackupError = null
        },
        onSetLogoutBackupError = { logoutBackupError = it },
        onSetExportingLogoutBackup = { isExportingLogoutBackup = it },
        onLogoutBackupSaved = { displayPath, shareUri, filename ->
            logoutBackupSavedPath = displayPath
            logoutBackupShareUri = shareUri
            logoutBackupShareFilename = filename
            logoutStep = LogoutStep.FINAL_CONFIRM
        },
        onContinueWithoutBackup = {
            logoutBackupSavedPath = null
            logoutBackupShareUri = null
            logoutBackupError = null
            logoutStep = LogoutStep.FINAL_CONFIRM
        },
        onSetClearingForLogout = { isClearingForLogout = it },
        onSetLogoutStep = { logoutStep = it },
        onExitApp = onExitApp
    )
}
