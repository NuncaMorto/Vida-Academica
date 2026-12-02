package br.ufop.campus.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.IncomingGradePreview
import br.ufop.campus.core.map.CampusMapController
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.core.update.AppUpdateManager
import br.ufop.campus.ui.agenda.AgendaScreen
import br.ufop.campus.ui.map.CampusMapScreen
import br.ufop.campus.ui.profile.ProfileViewModel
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
    AGENDA(
        label = "Agenda",
        icon = Icons.Rounded.CalendarToday,
        selectedIcon = Icons.Rounded.CalendarMonth
    ),
    DISCIPLINES(
        label = "Disciplinas",
        icon = Icons.Outlined.AutoStories,
        selectedIcon = Icons.Rounded.AutoStories
    ),
    ACTIVITIES(
        label = "Atividades",
        icon = Icons.Rounded.TaskAlt,
        selectedIcon = Icons.Rounded.CheckCircle
    ),
    PROFILE(
        label = "Perfil",
        icon = Icons.Rounded.Person,
        selectedIcon = Icons.Rounded.Person
    ),
    MAP(
        label = "Mapa",
        icon = Icons.Outlined.Map,
        selectedIcon = Icons.Rounded.Map
    );

    companion object {
        val primaryTabs: List<CampusTab> = listOf(AGENDA, DISCIPLINES, ACTIVITIES, MAP, PROFILE)
    }
}

@Composable
fun CampusNavigation(
    repository: CampusCoreRepository,
    modifier: Modifier = Modifier,
    pendingIncomingGrade: IncomingGradePreview? = null,
    incomingGradeError: String? = null,
    pendingTargetTab: CampusTab? = null,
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
    var selectedTab by rememberSaveable { mutableStateOf(CampusTab.AGENDA) }
    var showTimetableModal by rememberSaveable { mutableStateOf(false) }
    var showDynamicGridModal by rememberSaveable { mutableStateOf(false) }
    var showReleaseNotesDialog by rememberSaveable { mutableStateOf(false) }
    var checkedAutoReleaseNotes by rememberSaveable { mutableStateOf(false) }
    var pendingTimetableFriendId by rememberSaveable { mutableStateOf<String?>(null) }
    var incomingImportErrorBanner by remember { mutableStateOf<String?>(null) }

    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val adaptive = rememberCampusAdaptiveLayout()
    val themeAndPrefs by repository.themeAndPrefsState.collectAsState()
    val appUpdateState by AppUpdateManager.state.collectAsState()
    val isUpdateDialogOpen by AppUpdateManager.isDialogOpen.collectAsState()
    var onboardingRefreshTick by remember { mutableIntStateOf(0) }
    var tourReplayTrigger by remember { mutableIntStateOf(0) }
    var tourDismissTick by remember { mutableIntStateOf(0) }

    var mapController by remember { mutableStateOf<CampusMapController?>(null) }
    var profileViewModel by remember(repository) { mutableStateOf<ProfileViewModel?>(null) }

    DisposableEffect(repository) {
        onDispose {
            profileViewModel?.close()
            profileViewModel = null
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

    val ensureProfileViewModel: () -> ProfileViewModel = {
        profileViewModel ?: ProfileViewModel(repository = repository).also { profileViewModel = it }
    }

    val onboardingCompleted = themeAndPrefs.onboardingCompleted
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

    val handleSelectTab: (CampusTab) -> Unit = { tab ->
        showTimetableModal = false
        showDynamicGridModal = false
        if (tab == CampusTab.MAP) {
            ensureMapController()
        } else if (tab == CampusTab.PROFILE) {
            ensureProfileViewModel()
        }
        selectedTab = tab
    }

    val openMeetingInMap: (MapMeetingFocusRequest) -> Unit = { request ->
        showTimetableModal = false
        showDynamicGridModal = false
        val controller = ensureMapController()
        controller.resolveMeetingAsync(
            courseCode = request.courseCode,
            section = request.section,
            weekday = request.weekday,
            startTime = request.startTime,
            fallbackBuildingRaw = request.fallbackBuildingRaw
        )
        selectedTab = CampusTab.MAP
    }

    val renderActiveTabContent: @Composable () -> Unit = {
        when (selectedTab) {
            CampusTab.AGENDA -> {
                AgendaScreen(
                    repository = repository,
                    onOpenLocationInMap = openMeetingInMap
                )
            }
            CampusTab.DISCIPLINES -> {
                br.ufop.campus.ui.disciplines.DisciplinesScreen(
                    repository = repository,
                    onOpenTimetable = { showTimetableModal = true },
                    onOpenLocationInMap = openMeetingInMap
                )
            }
            CampusTab.ACTIVITIES -> {
                br.ufop.campus.ui.activities.ActivitiesPlaceholderScreen(
                    repository = repository,
                    onOpenLocationInMap = openMeetingInMap
                )
            }
            CampusTab.PROFILE -> {
                val activeProfileVm = ensureProfileViewModel()
                br.ufop.campus.ui.profile.ProfilePlaceholderScreen(
                    repository = repository,
                    onOpenDynamicGrid = { showDynamicGridModal = true },
                    onReplayGuidedTour = {
                        CampusRepositoryHolder.setGuidedTourCompleted(context, repository, false)
                        selectedTab = CampusTab.AGENDA
                        tourReplayTrigger += 1
                    },
                    onCheckForUpdates = {
                        AppUpdateManager.checkForUpdates(context, force = true)
                        AppUpdateManager.openUpdateDialog()
                    },
                    onAppSecurityChanged = onAppSecurityChanged,
                    onExitApp = onExitApp,
                    viewModel = activeProfileVm
                )
            }
            CampusTab.MAP -> {
                val activeMapController = mapController
                if (activeMapController != null) {
                    CampusMapScreen(
                        controller = activeMapController,
                        bottomBarClearanceDp = if (adaptive.useNavigationRail) 16.dp else 82.dp,
                        startBarClearanceDp = adaptive.verticalIslandClearanceDp.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                }
            }
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == CampusTab.MAP && mapController == null) {
            ensureMapController()
        } else if (selectedTab == CampusTab.PROFILE && profileViewModel == null) {
            ensureProfileViewModel()
        }
        mapController?.onMapTabActiveChanged(selectedTab == CampusTab.MAP)
        if (selectedTab != CampusTab.DISCIPLINES && showTimetableModal) {
            showTimetableModal = false
        }
    }

    LaunchedEffect(pendingTargetTab, pendingTargetTabNonce) {
        if (pendingTargetTab != null) {
            handleSelectTab(pendingTargetTab)
            onConsumeTargetTab()
        }
    }

    LaunchedEffect(pendingMapFocus, pendingMapFocusNonce) {
        if (pendingMapFocus != null) {
            openMeetingInMap(pendingMapFocus)
            onConsumeMapFocus()
        }
    }

    LaunchedEffect(onboardingCompleted, shouldShowGuidedTour, themeAndPrefs.lastSeenReleaseVersion) {
        if (onboardingCompleted && !shouldShowGuidedTour && !checkedAutoReleaseNotes) {
            checkedAutoReleaseNotes = true
            val lastSeenVersion = CampusRepositoryHolder.getLastSeenReleaseVersion(context, repository)
            if (lastSeenVersion != CampusRepositoryHolder.CURRENT_APP_VERSION) {
                showReleaseNotesDialog = true
            }
        }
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
                            Key.One, Key.NumPad1 -> CampusTab.AGENDA
                            Key.Two, Key.NumPad2 -> CampusTab.DISCIPLINES
                            Key.Three, Key.NumPad3 -> CampusTab.ACTIVITIES
                            Key.Four, Key.NumPad4 -> CampusTab.MAP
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (selectedTab == CampusTab.MAP) {
                                    Modifier
                                } else {
                                    Modifier
                                        .padding(start = adaptive.verticalIslandClearanceDp.dp)
                                        .statusBarsPadding()
                                }
                            )
                    ) {
                        renderActiveTabContent()
                    }

                    FloatingVerticalCampusNavigationIsland(
                        selectedTab = selectedTab,
                        isDark = isDark,
                        reduceMotion = a11y.reduceMotion,
                        avatarPath = studentAvatarPath,
                        studentName = studentFullName,
                        avatarRefreshKey = avatarRefreshKey,
                        trackTabBounds = shouldShowGuidedTour,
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (selectedTab == CampusTab.MAP) Modifier else Modifier.statusBarsPadding()
                        )
                ) {
                    renderActiveTabContent()
                }

                if (selectedTab != CampusTab.MAP) {
                    // Scrim Inferior contínuo na cor exata do Canvas para evitar vazamento de texto sob a barra flutuante
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(124.dp)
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
                }

                FloatingCampusNavigationBar(
                    selectedTab = selectedTab,
                    isDark = isDark,
                    reduceMotion = a11y.reduceMotion,
                    avatarPath = studentAvatarPath,
                    studentName = studentFullName,
                    avatarRefreshKey = avatarRefreshKey,
                    trackTabBounds = shouldShowGuidedTour,
                    onSelectTab = handleSelectTab,
                    onTabPositioned = { tab, rect ->
                        if (shouldShowGuidedTour && tabBounds[tab] != rect) {
                            tabBounds[tab] = rect
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            CampusNavigationOverlays(
                context = context,
                repository = repository,
                onboardingCompleted = onboardingCompleted,
                shouldShowGuidedTour = shouldShowGuidedTour,
                showTimetableModal = showTimetableModal,
                showDynamicGridModal = showDynamicGridModal,
                showReleaseNotesDialog = showReleaseNotesDialog,
                pendingTimetableFriendId = pendingTimetableFriendId,
                appUpdateState = appUpdateState,
                isUpdateDialogOpen = isUpdateDialogOpen,
                pendingIncomingGrade = pendingIncomingGrade,
                activeIncomingError = incomingGradeError ?: incomingImportErrorBanner,
                largeTouchTargets = a11y.largeTouchTargets,
                tabBounds = tabBounds,
                onDismissTimetableModal = { showTimetableModal = false },
                onConsumeInitialFriend = { pendingTimetableFriendId = null },
                onDismissDynamicGridModal = { showDynamicGridModal = false },
                onSelectTab = handleSelectTab,
                onOpenLocationInMap = openMeetingInMap,
                onFinishGuidedTour = {
                    CampusRepositoryHolder.setGuidedTourCompleted(context, repository, true)
                    tourDismissTick += 1
                },
                onOnboardingCompleted = { onboardingRefreshTick += 1 },
                onDismissReleaseNotes = { showReleaseNotesDialog = false },
                onConfirmIncomingGrade = { preview ->
                    runCatching {
                        repository.importFriendScheduleJson("", preview.rawJsonPayload)
                    }.onSuccess { imported ->
                        pendingTimetableFriendId = imported.id
                        selectedTab = CampusTab.DISCIPLINES
                        showTimetableModal = true
                        onConsumeIncomingGrade()
                    }.onFailure { err ->
                        incomingImportErrorBanner = err.message
                            ?: "Não foi possível importar a grade recebida."
                        onConsumeIncomingGrade()
                    }
                },
                onConsumeIncomingGrade = onConsumeIncomingGrade,
                onDismissIncomingError = {
                    incomingImportErrorBanner = null
                    onDismissIncomingGradeError()
                }
            )
        }
    }
}
