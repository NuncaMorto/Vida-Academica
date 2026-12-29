package br.ufop.campus.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import br.ufop.campus.ui.designsystem.CampusMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import br.ufop.campus.BuildConfig
import br.ufop.campus.core.diagnostics.CrashDiagnosticsStore
import br.ufop.campus.core.diagnostics.CrashReportRecord
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.IncomingGradePreview
import br.ufop.campus.core.map.CampusMapController
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.core.map.resolveMapCampusIdFromProfile
import br.ufop.campus.core.surveys.CommunitySurveyController
import br.ufop.campus.core.update.AppUpdateManager
import br.ufop.campus.ui.agenda.AgendaScreen
import br.ufop.campus.ui.course.CourseHubScreen
import br.ufop.campus.ui.map.CampusMapScreen
import br.ufop.campus.ui.profile.ProfileViewModel
import br.ufop.campus.ui.studies.StudiesScreen
import br.ufop.campus.ui.studies.StudiesSegment
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.LocalCampusRepository
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.rememberCampusAdaptiveLayout

enum class CampusTab(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
) {
    TODAY(
        label = "Hoje",
        icon = Icons.Rounded.CalendarToday,
        selectedIcon = Icons.Rounded.CalendarMonth
    ),
    STUDIES(
        label = "Estudos",
        icon = Icons.Outlined.AutoStories,
        selectedIcon = Icons.Rounded.AutoStories
    ),
    CAMPUS(
        label = "Campus",
        icon = Icons.Outlined.Map,
        selectedIcon = Icons.Rounded.Map
    ),
    COURSE(
        label = "Curso",
        icon = Icons.Outlined.School,
        selectedIcon = Icons.Rounded.School
    ),
    PROFILE(
        label = "Perfil",
        icon = Icons.Rounded.Person,
        selectedIcon = Icons.Rounded.Person
    );

    companion object {
        val primaryTabs: List<CampusTab> = listOf(TODAY, STUDIES, CAMPUS, COURSE, PROFILE)
    }
}

data class CampusNavDestination(
    val tab: CampusTab,
    val studiesSegment: StudiesSegment? = null
)

fun resolveWidgetTargetDestination(widgetTarget: String?): CampusNavDestination {
    return when (widgetTarget?.trim()?.uppercase()) {
        "ACTIVITIES" -> CampusNavDestination(CampusTab.STUDIES, StudiesSegment.ACTIVITIES)
        "DISCIPLINES" -> CampusNavDestination(CampusTab.STUDIES, StudiesSegment.SUBJECTS)
        "MAP" -> CampusNavDestination(CampusTab.CAMPUS)
        "AGENDA" -> CampusNavDestination(CampusTab.TODAY)
        else -> CampusNavDestination(CampusTab.TODAY)
    }
}

fun resolveIncomingGradeDestination(): CampusNavDestination =
    CampusNavDestination(CampusTab.STUDIES, StudiesSegment.TIMETABLE)

/**
 * Atualiza a pilha de retorno de abas raiz ao navegar de [fromTab] para [toTab].
 *
 * - Ir para [CampusTab.TODAY] limpa a pilha (Hoje é a raiz natural do app).
 * - Deduplica ocorrências anteriores de [fromTab] e [toTab] para evitar ciclos.
 */
internal fun pushTabBackStack(
    stack: List<CampusTab>,
    fromTab: CampusTab,
    toTab: CampusTab
): List<CampusTab> {
    if (fromTab == toTab) return stack
    if (toTab == CampusTab.TODAY) return emptyList()
    return stack.filterNot { it == fromTab || it == toTab } + fromTab
}

/**
 * Resolve o destino de retorno ao pressionar Voltar na raiz de uma aba.
 * Retorna `null` quando já está em [CampusTab.TODAY] com pilha vazia (permite sair do app).
 */
internal fun popTabBackStack(
    stack: List<CampusTab>,
    currentTab: CampusTab
): Pair<CampusTab, List<CampusTab>>? {
    if (stack.isNotEmpty()) {
        return stack.last() to stack.dropLast(1)
    }
    if (currentTab != CampusTab.TODAY) {
        return CampusTab.TODAY to emptyList()
    }
    return null
}

internal fun resolveDisplayedNonMapTab(
    selectedTab: CampusTab,
    lastNonMapTab: CampusTab
): CampusTab = if (selectedTab != CampusTab.CAMPUS) selectedTab else lastNonMapTab

@Composable
fun CampusNavigation(
    repository: CampusCoreRepository,
    modifier: Modifier = Modifier,
    pendingIncomingGrade: IncomingGradePreview? = null,
    incomingGradeError: String? = null,
    pendingTargetTab: CampusTab? = null,
    pendingTargetStudiesSegment: StudiesSegment? = null,
    pendingTargetTabNonce: Int = 0,
    pendingMapFocus: MapMeetingFocusRequest? = null,
    pendingMapFocusNonce: Int = 0,
    onConsumeTargetTab: () -> Unit = {},
    onConsumeMapFocus: () -> Unit = {},
    onConsumeIncomingGrade: () -> Unit = {},
    onDismissIncomingGradeError: () -> Unit = {},
    onAppSecurityChanged: () -> Unit = {},
    onExitApp: () -> Unit = {}
) {
    val context = LocalContext.current
    val navCoroutineScope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableStateOf(CampusTab.TODAY) }
    var tabBackStackNames by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var selectedStudiesSegment by rememberSaveable { mutableStateOf(StudiesSegment.SUBJECTS) }
    var showDynamicGridModal by rememberSaveable { mutableStateOf(false) }
    var dynamicGridBackLabel by rememberSaveable { mutableStateOf("Voltar") }
    var showSemesterPlannerModal by rememberSaveable { mutableStateOf(false) }
    var showCurriculumMatrixModal by rememberSaveable { mutableStateOf(false) }
    var curriculumMatrixInitialQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var curriculumMatrixAllowSelection by rememberSaveable { mutableStateOf(true) }
    var showReleaseNotesDialog by rememberSaveable { mutableStateOf(false) }
    var checkedAutoReleaseNotes by rememberSaveable { mutableStateOf(false) }
    var pendingCrashReport by remember { mutableStateOf<CrashReportRecord?>(null) }
    var checkedPendingCrash by rememberSaveable { mutableStateOf(false) }
    var pendingCrashCampusLabel by remember { mutableStateOf("") }
    var pendingTimetableFriendId by rememberSaveable { mutableStateOf<String?>(null) }
    var incomingImportErrorBanner by remember { mutableStateOf<String?>(null) }
    var isCourseSubViewActive by rememberSaveable { mutableStateOf(false) }
    var isProfileSubViewActive by rememberSaveable { mutableStateOf(false) }
    var activeSurveySheetId by rememberSaveable { mutableStateOf<String?>(null) }

    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val adaptive = rememberCampusAdaptiveLayout()
    val themeAndPrefs by repository.themeAndPrefsState.collectAsStateWithLifecycle()
    val appUpdateState by AppUpdateManager.state.collectAsStateWithLifecycle()
    val isUpdateDialogOpen by AppUpdateManager.isDialogOpen.collectAsStateWithLifecycle()
    var onboardingRefreshTick by remember { mutableIntStateOf(0) }
    var tourReplayTrigger by remember { mutableIntStateOf(0) }
    var tourDismissTick by remember { mutableIntStateOf(0) }

    var mapController by remember { mutableStateOf<CampusMapController?>(null) }
    val profileViewModel = remember(repository) { ProfileViewModel(repository = repository) }

    DisposableEffect(profileViewModel) {
        onDispose {
            profileViewModel.close()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            mapController?.close()
            mapController = null
        }
    }

    val ensureMapController: () -> CampusMapController = {
        mapController ?: CampusMapController().also { mapController = it }
    }

    val tabStateHolder = rememberSaveableStateHolder()
    val onboardingCompleted = themeAndPrefs.onboardingCompleted

    LaunchedEffect(onboardingCompleted) {
        if (!onboardingCompleted) {
            CampusTab.primaryTabs.forEach { tab ->
                tabStateHolder.removeState(tab.name)
            }
            selectedTab = CampusTab.TODAY
            tabBackStackNames = emptyList()
            selectedStudiesSegment = StudiesSegment.SUBJECTS
        }
    }

    LaunchedEffect(repository, onboardingCompleted) {
        if (!onboardingCompleted) return@LaunchedEffect
        withFrameNanos { }
        kotlinx.coroutines.delay(900L)
        profileViewModel.ensureCatalogLoaded(context)
    }
    val studentAvatarPath = themeAndPrefs.studentAvatarPath
    val studentFullName = themeAndPrefs.studentFullName
    val avatarRefreshKey = themeAndPrefs.profileAvatarVersion
    val tourCompleted = remember(
        themeAndPrefs.guidedTourCompleted,
        onboardingRefreshTick,
        tourReplayTrigger,
        tourDismissTick
    ) {
        CampusRepositoryHolder.isGuidedTourCompleted(context, repository)
    }
    val shouldShowGuidedTour = onboardingCompleted && !tourCompleted

    val tabBounds = remember { mutableStateMapOf<CampusTab, Rect>() }
    var studiesTopBannerBounds by remember { mutableStateOf<Rect?>(null) }

    val tabBackStack = remember(tabBackStackNames) {
        tabBackStackNames.mapNotNull { name ->
            CampusTab.entries.firstOrNull { it.name == name }
        }
    }

    val applySelectedTab: (CampusTab, Boolean) -> Unit = { tab, recordInBackStack ->
        if (recordInBackStack && selectedTab != tab) {
            tabBackStackNames = pushTabBackStack(
                stack = tabBackStack,
                fromTab = selectedTab,
                toTab = tab
            ).map { it.name }
        }
        if (tab == CampusTab.CAMPUS) {
            ensureMapController()
        }
        CrashDiagnosticsStore.recordBreadcrumb("nav", tab.name)
        selectedTab = tab
    }

    val handleSelectTabWithSegment: (CampusTab, StudiesSegment?) -> Unit = { tab, segment ->
        showDynamicGridModal = false
        showSemesterPlannerModal = false
        showCurriculumMatrixModal = false
        if (tab == CampusTab.STUDIES && segment != null) {
            selectedStudiesSegment = segment
        }
        applySelectedTab(tab, true)
    }
    val handleSelectTab: (CampusTab) -> Unit = { tab ->
        handleSelectTabWithSegment(tab, null)
    }

    val openMeetingInMap: (MapMeetingFocusRequest) -> Unit = { request ->
        showDynamicGridModal = false
        showSemesterPlannerModal = false
        showCurriculumMatrixModal = false
        val controller = ensureMapController()
        controller.resolveMeetingAsync(
            courseCode = request.courseCode,
            section = request.section,
            weekday = request.weekday,
            startTime = request.startTime,
            fallbackBuildingRaw = request.fallbackBuildingRaw
        )
        applySelectedTab(CampusTab.CAMPUS, true)
    }

    val isMapActive = selectedTab == CampusTab.CAMPUS
    var lastNonMapTab by rememberSaveable { mutableStateOf(CampusTab.TODAY) }
    val displayedNonMapTab = resolveDisplayedNonMapTab(
        selectedTab = selectedTab,
        lastNonMapTab = lastNonMapTab
    )
    SideEffect {
        if (!isMapActive && lastNonMapTab != selectedTab) {
            lastNonMapTab = selectedTab
        }
    }
    val nonMapLayerVisibility = remember { MutableTransitionState(!isMapActive) }
    nonMapLayerVisibility.targetState = !isMapActive
    val isMapRenderVisible = isMapActive || !nonMapLayerVisibility.isIdle || !nonMapLayerVisibility.currentState

    val hasGlobalModalOverlay = showDynamicGridModal ||
        showSemesterPlannerModal ||
        showCurriculumMatrixModal ||
        shouldShowGuidedTour ||
        !onboardingCompleted ||
        pendingCrashReport != null ||
        showReleaseNotesDialog ||
        isUpdateDialogOpen ||
        pendingIncomingGrade != null ||
        activeSurveySheetId != null

    val canPopTabBack = !hasGlobalModalOverlay && (tabBackStack.isNotEmpty() || selectedTab != CampusTab.TODAY)
    BackHandler(enabled = canPopTabBack) {
        val popped = popTabBackStack(stack = tabBackStack, currentTab = selectedTab)
        if (popped != null) {
            val (previousTab, remainingStack) = popped
            tabBackStackNames = remainingStack.map { it.name }
            applySelectedTab(previousTab, false)
        }
    }

    val renderNonMapTabContent: @Composable () -> Unit = {
        AnimatedContent(
            targetState = displayedNonMapTab,
            transitionSpec = {
                CampusMotion.mainTabTransform(
                    reduceMotion = a11y.reduceMotion,
                    forward = targetState.ordinal >= initialState.ordinal
                )
            },
            label = "CampusMainTabTransition"
        ) { activeTab ->
            tabStateHolder.SaveableStateProvider(activeTab.name) {
                when (activeTab) {
                    CampusTab.TODAY -> {
                        AgendaScreen(
                            repository = repository,
                            onOpenLocationInMap = openMeetingInMap,
                            onOpenUrgentDeadlines = {
                                handleSelectTabWithSegment(CampusTab.STUDIES, StudiesSegment.ACTIVITIES)
                            },
                            onOpenTimetable = {
                                handleSelectTabWithSegment(CampusTab.STUDIES, StudiesSegment.TIMETABLE)
                            }
                        )
                    }
                    CampusTab.STUDIES -> {
                        StudiesScreen(
                            repository = repository,
                            selectedSegment = selectedStudiesSegment,
                            onSelectSegment = { selectedStudiesSegment = it },
                            pendingTimetableFriendId = pendingTimetableFriendId,
                            onConsumeTimetableFriend = { pendingTimetableFriendId = null },
                            onOpenLocationInMap = openMeetingInMap,
                            isTimetableVisibleInForeground = selectedTab == CampusTab.STUDIES &&
                                selectedStudiesSegment == StudiesSegment.TIMETABLE,
                            onHeaderBoundsPositioned = if (shouldShowGuidedTour) {
                                { rect ->
                                    if (studiesTopBannerBounds != rect) {
                                        studiesTopBannerBounds = rect
                                    }
                                }
                            } else {
                                null
                            }
                        )
                    }
                    CampusTab.COURSE -> {
                        CourseHubScreen(
                            repository = repository,
                            onOpenDynamicGrid = {
                                dynamicGridBackLabel = "Voltar para Curso"
                                showDynamicGridModal = true
                            },
                            onOpenSemesterPlanner = { showSemesterPlannerModal = true },
                            onOpenCurriculumMatrix = { courseQuery ->
                                curriculumMatrixInitialQuery = courseQuery
                                curriculumMatrixAllowSelection = true
                                showCurriculumMatrixModal = true
                            },
                            hasExternalModalOverlay = hasGlobalModalOverlay,
                            onSubViewActiveChanged = { isCourseSubViewActive = it },
                            viewModel = profileViewModel
                        )
                    }
                    CampusTab.PROFILE -> {
                        br.ufop.campus.ui.profile.ProfilePlaceholderScreen(
                            repository = repository,
                            onOpenDynamicGrid = {
                                dynamicGridBackLabel = "Voltar para Perfil"
                                showDynamicGridModal = true
                            },
                            onReplayGuidedTour = {
                                CampusRepositoryHolder.setGuidedTourCompleted(context, repository, false)
                                selectedTab = CampusTab.TODAY
                                tourReplayTrigger += 1
                            },
                            onCheckForUpdates = {
                                AppUpdateManager.checkForUpdates(context, force = true)
                                AppUpdateManager.openUpdateDialog()
                            },
                            onAppSecurityChanged = onAppSecurityChanged,
                            onExitApp = onExitApp,
                            hasExternalModalOverlay = hasGlobalModalOverlay,
                            onSubViewActiveChanged = { isProfileSubViewActive = it },
                            viewModel = profileViewModel
                        )
                    }
                    CampusTab.CAMPUS -> Unit
                }
            }
        }
    }

    val renderWarmMapLayer: @Composable () -> Unit = {
        val activeMapController = mapController
        if (activeMapController != null) {
            CampusMapScreen(
                controller = activeMapController,
                bottomBarClearanceDp = if (adaptive.useNavigationRail) 16.dp else 82.dp,
                startBarClearanceDp = adaptive.verticalIslandClearanceDp.dp,
                isActive = isMapActive,
                isRenderVisible = isMapRenderVisible,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isMapActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val resolveDefaultMapCampusId: () -> String = {
        val profile = runCatching { repository.getStudentProfile() }.getOrNull()
        val raw = profile?.campusName?.takeIf { it.isNotBlank() }
            ?: runCatching {
                repository.getAcademicProfileSummary(
                    profile?.activeSemester?.ifBlank { "2026.2" } ?: "2026.2"
                ).activeCampus.city
            }.getOrDefault("Ouro Preto")
        resolveMapCampusIdFromProfile(raw)
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == CampusTab.CAMPUS && mapController == null) {
            ensureMapController()
        }
        mapController?.onMapTabActiveChanged(
            isActive = selectedTab == CampusTab.CAMPUS,
            resetPrefs = CampusRepositoryHolder.loadMapInactivityResetPrefs(context),
            defaultCampusId = resolveDefaultMapCampusId()
        )
    }

    DisposableEffect(lifecycleOwner, mapController, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    mapController?.onAppForegroundChanged(
                        isForeground = true,
                        resetPrefs = CampusRepositoryHolder.loadMapInactivityResetPrefs(context),
                        defaultCampusId = resolveDefaultMapCampusId()
                    )
                }
                Lifecycle.Event.ON_STOP -> {
                    mapController?.onAppForegroundChanged(
                        isForeground = false,
                        resetPrefs = CampusRepositoryHolder.loadMapInactivityResetPrefs(context),
                        defaultCampusId = resolveDefaultMapCampusId()
                    )
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(pendingTargetTab, pendingTargetStudiesSegment, pendingTargetTabNonce) {
        if (pendingTargetTab != null) {
            handleSelectTabWithSegment(pendingTargetTab, pendingTargetStudiesSegment)
            onConsumeTargetTab()
        }
    }

    LaunchedEffect(pendingMapFocus, pendingMapFocusNonce) {
        if (pendingMapFocus != null) {
            openMeetingInMap(pendingMapFocus)
            onConsumeMapFocus()
        }
    }

    LaunchedEffect(onboardingCompleted, shouldShowGuidedTour) {
        if (onboardingCompleted && !shouldShowGuidedTour && !checkedPendingCrash) {
            val foundCrash = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                CrashDiagnosticsStore.checkAndRecordHistoricalExitCrash(context)
            }
            if (foundCrash != null) {
                val profile = runCatching { repository.getStudentProfile() }.getOrNull()
                val semester = profile?.activeSemester?.ifBlank { "2026.2" } ?: "2026.2"
                val campusSummary = runCatching {
                    val active = repository.getAcademicProfileSummary(semester).activeCampus
                    "${active.city} · ${active.name} · Semestre $semester"
                }.getOrDefault(profile?.campusName?.ifBlank { "UFOP" } ?: "UFOP")
                pendingCrashCampusLabel = campusSummary
                pendingCrashReport = foundCrash
            }
            checkedPendingCrash = true
        }
    }

    LaunchedEffect(
        onboardingCompleted,
        shouldShowGuidedTour,
        checkedPendingCrash,
        pendingCrashReport,
        themeAndPrefs.lastSeenReleaseVersion
    ) {
        if (onboardingCompleted &&
            !shouldShowGuidedTour &&
            checkedPendingCrash &&
            pendingCrashReport == null &&
            !checkedAutoReleaseNotes
        ) {
            checkedAutoReleaseNotes = true
            val lastSeenVersion = CampusRepositoryHolder.getLastSeenReleaseVersion(context, repository)
            if (lastSeenVersion != CampusRepositoryHolder.CURRENT_APP_VERSION) {
                showReleaseNotesDialog = true
            }
        }
    }

    val surveyUiState by CommunitySurveyController.uiState.collectAsStateWithLifecycle()
    val profileUiStateForSurveys by profileViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(
        onboardingCompleted,
        profileUiStateForSurveys.studentProfile.registrationNumber,
        profileUiStateForSurveys.studentProfile.campusName
    ) {
        if (onboardingCompleted && !BuildConfig.IS_DEMO_BUILD) {
            CommunitySurveyController.refreshIfNeeded(
                context = context,
                profile = profileUiStateForSurveys.studentProfile,
                force = false
            )
        }
    }

    val topSurveyPopup = if (!BuildConfig.IS_DEMO_BUILD) surveyUiState.homeBannerSurvey else null
    val activeSurveySheet = activeSurveySheetId?.let { id ->
        surveyUiState.surveys.firstOrNull { it.id == id }
    }

    CompositionLocalProvider(
        LocalCampusAdaptiveLayout provides adaptive,
        LocalCampusRepository provides repository
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .onPreviewKeyEvent { event ->
                    if (!onboardingCompleted) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown && event.isCtrlPressed) {
                        val targetTab = when (event.key) {
                            Key.One, Key.NumPad1 -> CampusTab.TODAY
                            Key.Two, Key.NumPad2 -> CampusTab.STUDIES
                            Key.Three, Key.NumPad3 -> CampusTab.CAMPUS
                            Key.Four, Key.NumPad4 -> CampusTab.COURSE
                            Key.Five, Key.NumPad5 -> CampusTab.PROFILE
                            else -> null
                        }
                        if (targetTab != null) {
                            handleSelectTab(targetTab)
                            true
                        } else {
                            false
                        }
                    } else {
                        false
                    }
                }
        ) {
            if (adaptive.useNavigationRail) {
                Box(modifier = Modifier.fillMaxSize()) {
                    renderWarmMapLayer()

                    AnimatedVisibility(
                        visibleState = nonMapLayerVisibility,
                        enter = if (a11y.reduceMotion) {
                            EnterTransition.None
                        } else {
                            fadeIn(tween(110, easing = LinearOutSlowInEasing))
                        },
                        exit = if (a11y.reduceMotion) {
                            ExitTransition.None
                        } else {
                            fadeOut(tween(90))
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                // IMPORTANTE (regressão v1.9.33 / v1.9.38):
                                // NÃO chamar `consume()` aqui! Em Compose, apenas o `pointerInput` com
                                // `awaitPointerEvent(PointerEventPass.Main)` já bloqueia hit-testing para o Mapa irmão
                                // atrás da camada. Chamar `consume()` no pass Main consome micro-movimentos entre Down e Up
                                // em telas físicas 120Hz e cancela cliques nos filhos (Hoje, Estudos, Curso, Perfil).
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(PointerEventPass.Main)
                                        }
                                    }
                                }
                                .padding(start = adaptive.verticalIslandClearanceDp.dp)
                                .statusBarsPadding()
                        ) {
                            renderNonMapTabContent()
                        }
                    }

                    FloatingVerticalCampusNavigationIsland(
                        selectedTab = selectedTab,
                        isDark = isDark,
                        reduceMotion = a11y.reduceMotion,
                        avatarPath = studentAvatarPath,
                        studentName = studentFullName,
                        avatarRefreshKey = avatarRefreshKey,
                        trackTabBounds = shouldShowGuidedTour,
                        hasProfileUpdateBadge = appUpdateState.hasActionableUpdate,
                        hasProfileSurveysBadge = !BuildConfig.IS_DEMO_BUILD && surveyUiState.activeUnansweredSurveys.isNotEmpty(),
                        onSelectTab = handleSelectTab,
                        onTabPositioned = { tab, rect ->
                            if (shouldShowGuidedTour && tabBounds[tab] != rect) {
                                tabBounds[tab] = rect
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(start = 12.dp)
                    )
                }
            } else {
                val hideBottomBarForLevel2 = (selectedTab == CampusTab.COURSE && isCourseSubViewActive) ||
                    (selectedTab == CampusTab.PROFILE && isProfileSubViewActive)
                renderWarmMapLayer()

                AnimatedVisibility(
                    visibleState = nonMapLayerVisibility,
                    enter = if (a11y.reduceMotion) {
                        EnterTransition.None
                    } else {
                        fadeIn(tween(240, easing = LinearOutSlowInEasing))
                    },
                    exit = if (a11y.reduceMotion) {
                        ExitTransition.None
                    } else {
                        fadeOut(tween(200))
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            // IMPORTANTE (regressão v1.9.33 / v1.9.38):
                            // NÃO chamar `consume()` aqui! Ver comentário no bloco tablet acima.
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(PointerEventPass.Main)
                                    }
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        ) {
                            renderNonMapTabContent()
                        }

                        // Scrim Inferior contínuo cobrindo barra flutuante + navegação do sistema (somente em telas raiz)
                        AnimatedVisibility(
                            visible = !hideBottomBarForLevel2,
                            enter = if (a11y.reduceMotion) EnterTransition.None else fadeIn(tween(150, easing = LinearOutSlowInEasing)),
                            exit = if (a11y.reduceMotion) ExitTransition.None else fadeOut(tween(120)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(116.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                                                    MaterialTheme.colorScheme.background,
                                                    MaterialTheme.colorScheme.background
                                                )
                                            )
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.background)
                                        .navigationBarsPadding()
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !hideBottomBarForLevel2,
                    enter = CampusMotion.bottomBarEnter(a11y.reduceMotion),
                    exit = CampusMotion.bottomBarExit(a11y.reduceMotion),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    FloatingCampusNavigationBar(
                        selectedTab = selectedTab,
                        isDark = isDark,
                        reduceMotion = a11y.reduceMotion,
                        avatarPath = studentAvatarPath,
                        studentName = studentFullName,
                        avatarRefreshKey = avatarRefreshKey,
                        trackTabBounds = shouldShowGuidedTour,
                        hasProfileUpdateBadge = appUpdateState.hasActionableUpdate,
                        hasProfileSurveysBadge = !BuildConfig.IS_DEMO_BUILD && surveyUiState.activeUnansweredSurveys.isNotEmpty(),
                        onSelectTab = handleSelectTab,
                        onTabPositioned = { tab, rect ->
                            if (shouldShowGuidedTour && tabBounds[tab] != rect) {
                                tabBounds[tab] = rect
                            }
                        }
                    )
                }
            }

            CampusNavigationOverlays(
                context = context,
                repository = repository,
                onboardingCompleted = onboardingCompleted,
                shouldShowGuidedTour = shouldShowGuidedTour,
                showDynamicGridModal = showDynamicGridModal,
                dynamicGridBackLabel = dynamicGridBackLabel,
                showSemesterPlannerModal = showSemesterPlannerModal,
                showCurriculumMatrixModal = showCurriculumMatrixModal,
                curriculumMatrixInitialQuery = curriculumMatrixInitialQuery,
                curriculumMatrixAllowSelection = curriculumMatrixAllowSelection,
                pendingCrashReport = pendingCrashReport,
                pendingCrashCampusLabel = pendingCrashCampusLabel,
                showReleaseNotesDialog = showReleaseNotesDialog,
                appUpdateState = appUpdateState,
                isUpdateDialogOpen = isUpdateDialogOpen,
                pendingIncomingGrade = pendingIncomingGrade,
                activeIncomingError = incomingGradeError ?: incomingImportErrorBanner,
                topSurveyPopup = topSurveyPopup,
                pendingSurveysCount = surveyUiState.activeUnansweredSurveys.size,
                activeSurveySheet = activeSurveySheet,
                largeTouchTargets = a11y.largeTouchTargets,
                reduceMotion = a11y.reduceMotion,
                tabBounds = tabBounds,
                studiesTopBannerBounds = studiesTopBannerBounds,
                onDismissDynamicGridModal = { showDynamicGridModal = false },
                onDismissSemesterPlannerModal = { showSemesterPlannerModal = false },
                onDismissCurriculumMatrixModal = { showCurriculumMatrixModal = false },
                onOpenDynamicGridFromMatrix = {
                    showCurriculumMatrixModal = false
                    dynamicGridBackLabel = "Voltar para Curso"
                    showDynamicGridModal = true
                },
                onSelectTabWithSegment = handleSelectTabWithSegment,
                onFinishGuidedTour = {
                    CampusRepositoryHolder.setGuidedTourCompleted(context, repository, true)
                    tourDismissTick += 1
                    tabBackStackNames = emptyList()
                    selectedTab = CampusTab.TODAY
                },
                onOnboardingCompleted = { onboardingRefreshTick += 1 },
                onConsumePendingCrashReport = {
                    CrashDiagnosticsStore.dismissPendingCrash(context)
                },
                onDismissCrashReportDialog = { pendingCrashReport = null },
                onDismissReleaseNotes = { showReleaseNotesDialog = false },
                onConfirmIncomingGrade = { preview ->
                    navCoroutineScope.launch {
                        val importResult = withContext(Dispatchers.IO) {
                            runCatching {
                                repository.importFriendScheduleJson("", preview.rawJsonPayload)
                            }
                        }
                        importResult.onSuccess { imported ->
                            val destination = resolveIncomingGradeDestination()
                            pendingTimetableFriendId = imported.id
                            handleSelectTabWithSegment(destination.tab, destination.studiesSegment)
                            onConsumeIncomingGrade()
                        }.onFailure { err ->
                            incomingImportErrorBanner = err.message
                                ?: "Não foi possível importar a grade recebida."
                            onConsumeIncomingGrade()
                        }
                    }
                },
                onConsumeIncomingGrade = onConsumeIncomingGrade,
                onDismissIncomingError = {
                    incomingImportErrorBanner = null
                    onDismissIncomingGradeError()
                },
                onOpenSurveyPopup = { survey ->
                    activeSurveySheetId = survey.id
                },
                onDismissSurveyPopup = { survey ->
                    CommunitySurveyController.dismissHomeBanner(context, survey.id)
                },
                onAutoDismissSurveyPopup = { survey ->
                    CommunitySurveyController.dismissHomeBannerForSession(survey.id)
                },
                onDismissSurveySheet = {
                    activeSurveySheetId = null
                },
                onRequestCompleteRaForSurvey = {
                    activeSurveySheetId = null
                    handleSelectTabWithSegment(CampusTab.PROFILE, null)
                }
            )
        }
    }
}
