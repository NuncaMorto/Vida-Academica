package br.ufop.campus

import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import br.ufop.campus.core.curriculum.UfopCurriculumCatalog
import br.ufop.campus.core.diagnostics.CrashDiagnosticsStore
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.IncomingGradePreview
import br.ufop.campus.core.ffi.UfopGradeCodec
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.core.notifications.CampusNotificationChannels
import br.ufop.campus.core.notifications.CampusNotificationScheduler
import br.ufop.campus.core.planner.UfopOfferingsCatalog
import br.ufop.campus.core.security.AppLockManager
import br.ufop.campus.core.security.SecurePdfProcessor
import br.ufop.campus.core.storage.GradeExportStorage
import br.ufop.campus.core.transit.UfopBusScheduleCatalog
import br.ufop.campus.core.update.AppUpdateManager
import br.ufop.campus.ui.designsystem.CampusLaunchSplashOverlay
import br.ufop.campus.ui.designsystem.applyCampusSystemBarAppearance
import br.ufop.campus.ui.navigation.CampusNavigation
import br.ufop.campus.ui.navigation.CampusTab
import br.ufop.campus.ui.navigation.resolveWidgetTargetDestination
import br.ufop.campus.ui.security.AppLockOverlay
import br.ufop.campus.ui.security.PersistenceRecoveryScreen
import br.ufop.campus.ui.studies.StudiesSegment
import br.ufop.campus.ui.theme.CampusAccentColor
import br.ufop.campus.ui.theme.CampusTheme
import br.ufop.campus.ui.theme.LocalCampusRepository
import br.ufop.campus.ui.theme.resolveDarkThemeForAccentSelection
import br.ufop.campus.widget.VidaAcademicaWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var isAppLockedState by mutableStateOf(false)
    private var lastAppliedSystemBarsDark: Boolean = false
    private var lastBackgroundElapsedMs: Long = 0L
    private var pendingIncomingGrade by mutableStateOf<IncomingGradePreview?>(null)
    private var incomingGradeError by mutableStateOf<String?>(null)
    private var pendingWidgetTargetTab by mutableStateOf<CampusTab?>(null)
    private var pendingWidgetStudiesSegment by mutableStateOf<StudiesSegment?>(null)
    private var pendingWidgetNavNonce by mutableIntStateOf(0)
    private var pendingMapFocusRequest by mutableStateOf<MapMeetingFocusRequest?>(null)
    private var pendingMapFocusNonce by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialSystemDark =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        syncActivitySystemBars(initialSystemDark)

        syncWindowSecureFlag()

        isAppLockedState = if (savedInstanceState != null) {
            savedInstanceState.getBoolean(
                STATE_KEY_APP_LOCKED,
                AppLockManager.isLockEnabled(applicationContext)
            )
        } else {
            AppLockManager.isLockEnabled(applicationContext)
        }
        lastBackgroundElapsedMs = savedInstanceState?.getLong(STATE_KEY_LAST_BG_MS, 0L) ?: 0L

        // Inicialização sob demanda do PDFBox (economiza RAM e tempo no cold start)
        SecurePdfProcessor.registerAppContext(applicationContext)

        // Posterga tarefas auxiliares de manutenção/notificação para após o 1º frame,
        // eliminando contenção de lock com AgendaViewModel em aparelhos de 4 GB RAM.
        lifecycleScope.launch(Dispatchers.IO) {
            delay(1800L)
            runCatching {
                SecurePdfProcessor.purgeResidualPdfFiles(applicationContext)
            }
            runCatching {
                AppUpdateManager.purgeCachedApks(applicationContext)
                AppUpdateManager.checkForUpdates(applicationContext, force = false)
            }
            runCatching {
                CampusNotificationChannels.ensureChannels(applicationContext)
                CampusNotificationScheduler.rescheduleAll(applicationContext)
            }
        }

        setContent {
            val systemDark = isSystemInDarkTheme()
            var loadedRepository by remember {
                mutableStateOf(CampusRepositoryHolder.getIfCreated())
            }
            var showLaunchSplash by remember { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                if (loadedRepository == null) {
                    loadedRepository = withContext(Dispatchers.IO) {
                        CampusRepositoryHolder.getOrCreate(applicationContext)
                    }
                }
            }

            val repository = loadedRepository
            if (repository == null) {
                DisposableEffect(systemDark) {
                    syncActivitySystemBars(systemDark)
                    onDispose {}
                }
                CampusLaunchSplashOverlay(
                    visible = true,
                    isDark = systemDark,
                    reduceMotion = false,
                    modifier = Modifier.fillMaxSize()
                )
                return@setContent
            }

            val themeAndPrefs by repository.themeAndPrefsState.collectAsState()
            val persistenceLoadError by repository.persistenceLoadError.collectAsState()

            LaunchedEffect(repository) {
                if (showLaunchSplash) {
                    withFrameNanos { }
                    if (!themeAndPrefs.accessibilitySettings.reduceMotion) {
                        delay(180L)
                    }
                    showLaunchSplash = false
                }
            }

            // Pré-aquece o catálogo de salas em I/O após o 1º frame (evita contenção com CampusNavigation).
            LaunchedEffect(repository) {
                launch(Dispatchers.IO) {
                    delay(1200L)
                    runCatching {
                        CampusRepositoryHolder.warmUpRoomAllocationsOnIo(
                            context = applicationContext,
                            repository = repository
                        )
                    }
                }
            }

            var isDarkTheme by remember {
                mutableStateOf(
                    CampusRepositoryHolder.loadSavedDarkTheme(
                        context = applicationContext,
                        repository = repository,
                        systemDark = systemDark
                    )
                )
            }
            var accentColorKey by rememberSaveable {
                mutableStateOf(
                    CampusRepositoryHolder.loadSavedAccentColor(
                        context = applicationContext,
                        repository = repository
                    )
                )
            }
            var attendanceIndicatorStyle by rememberSaveable {
                mutableStateOf(
                    CampusRepositoryHolder.loadSavedAttendanceIndicatorStyle(
                        context = applicationContext,
                        repository = repository
                    )
                )
            }
            var accessibilitySettings by remember {
                mutableStateOf(
                    CampusRepositoryHolder.loadAccessibilitySettings(
                        context = applicationContext,
                        repository = repository
                    )
                )
            }

            // Mantém tema, cor, acessibilidade e FLAG_SECURE sincronizados apenas quando preferências visuais mudam.
            LaunchedEffect(
                themeAndPrefs.darkThemePreference,
                themeAndPrefs.accentColorPreference,
                themeAndPrefs.attendanceIndicatorStyle,
                themeAndPrefs.accessibilitySettings,
                systemDark
            ) {
                val syncedDark = CampusRepositoryHolder.loadSavedDarkTheme(
                    context = applicationContext,
                    repository = repository,
                    systemDark = systemDark
                )
                if (isDarkTheme != syncedDark) {
                    isDarkTheme = syncedDark
                }
                val syncedAccent = CampusRepositoryHolder.loadSavedAccentColor(
                    context = applicationContext,
                    repository = repository
                )
                if (accentColorKey != syncedAccent) {
                    accentColorKey = syncedAccent
                }
                val syncedAttendanceStyle = CampusRepositoryHolder.loadSavedAttendanceIndicatorStyle(
                    context = applicationContext,
                    repository = repository
                )
                if (attendanceIndicatorStyle != syncedAttendanceStyle) {
                    attendanceIndicatorStyle = syncedAttendanceStyle
                }
                val syncedA11y = CampusRepositoryHolder.loadAccessibilitySettings(
                    context = applicationContext,
                    repository = repository
                )
                if (accessibilitySettings != syncedA11y) {
                    accessibilitySettings = syncedA11y
                }
                syncWindowSecureFlag()
            }

            val accentColor = remember(accentColorKey) {
                CampusAccentColor.fromKey(accentColorKey)
            }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    syncActivitySystemBars(isDarkTheme)
                }
                DisposableEffect(view, isDarkTheme, systemDark) {
                    syncActivitySystemBars(isDarkTheme)
                    val repost = Runnable { syncActivitySystemBars(isDarkTheme) }
                    view.post(repost)
                    onDispose {
                        view.removeCallbacks(repost)
                    }
                }
            }

            CompositionLocalProvider(LocalCampusRepository provides repository) {
                CampusTheme(
                    darkTheme = isDarkTheme,
                    accentColor = accentColor,
                    attendanceIndicatorStyle = attendanceIndicatorStyle,
                    accessibility = accessibilitySettings,
                    onToggleDarkTheme = {
                        val nextDark = !isDarkTheme
                        isDarkTheme = nextDark
                        CampusRepositoryHolder.saveDarkTheme(
                            context = applicationContext,
                            repository = repository,
                            isDark = nextDark
                        )
                    },
                    onSelectAccentColor = { selected ->
                        val resolvedDark = resolveDarkThemeForAccentSelection(
                            accent = selected,
                            currentIsDark = isDarkTheme
                        )
                        accentColorKey = selected.storageKey
                        CampusRepositoryHolder.saveAccentColor(
                            context = applicationContext,
                            repository = repository,
                            accentKey = selected.storageKey
                        )
                        if (resolvedDark != isDarkTheme) {
                            isDarkTheme = resolvedDark
                            CampusRepositoryHolder.saveDarkTheme(
                                context = applicationContext,
                                repository = repository,
                                isDark = resolvedDark
                            )
                        }
                    },
                    onSelectAttendanceIndicatorStyle = { style ->
                        val saved = CampusRepositoryHolder.saveAttendanceIndicatorStyle(
                            context = applicationContext,
                            repository = repository,
                            style = style
                        )
                        attendanceIndicatorStyle = saved
                    },
                    onUpdateAccessibility = { updated ->
                        accessibilitySettings = updated
                        CampusRepositoryHolder.saveAccessibilitySettings(
                            context = applicationContext,
                            repository = repository,
                            settings = updated
                        )
                    }
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        val saveableStateHolder = rememberSaveableStateHolder()
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (isAppLockedState) {
                                AppLockOverlay(
                                    onUnlocked = {
                                        lastBackgroundElapsedMs = 0L
                                        isAppLockedState = false
                                    }
                                )
                            } else if (persistenceLoadError.hasError) {
                                PersistenceRecoveryScreen(
                                    repository = repository,
                                    errorState = persistenceLoadError
                                )
                            } else {
                                saveableStateHolder.SaveableStateProvider(key = "campus_main_content") {
                                    CampusNavigation(
                                        repository = repository,
                                        pendingIncomingGrade = if (isAppLockedState) null else pendingIncomingGrade,
                                        incomingGradeError = if (isAppLockedState) null else incomingGradeError,
                                        pendingTargetTab = if (isAppLockedState) null else pendingWidgetTargetTab,
                                        pendingTargetStudiesSegment = if (isAppLockedState) null else pendingWidgetStudiesSegment,
                                        pendingTargetTabNonce = pendingWidgetNavNonce,
                                        pendingMapFocus = if (isAppLockedState) null else pendingMapFocusRequest,
                                        pendingMapFocusNonce = pendingMapFocusNonce,
                                        onConsumeTargetTab = {
                                            pendingWidgetTargetTab = null
                                            pendingWidgetStudiesSegment = null
                                        },
                                        onConsumeMapFocus = { pendingMapFocusRequest = null },
                                        onConsumeIncomingGrade = { pendingIncomingGrade = null },
                                        onDismissIncomingGradeError = { incomingGradeError = null },
                                        onAppSecurityChanged = {
                                            CampusRepositoryHolder.flushIfCreatedAsync()
                                            syncWindowSecureFlag()
                                            if (!AppLockManager.isLockEnabled(applicationContext)) {
                                                isAppLockedState = false
                                            }
                                        },
                                        onExitApp = {
                                            CampusRepositoryHolder.flushIfCreatedAsync()
                                            finishAffinity()
                                        }
                                    )
                                }
                            }

                            CampusLaunchSplashOverlay(
                                visible = showLaunchSplash,
                                isDark = isDarkTheme,
                                reduceMotion = accessibilitySettings.reduceMotion,
                                backgroundColor = MaterialTheme.colorScheme.background,
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_KEY_APP_LOCKED, isAppLockedState)
        outState.putLong(STATE_KEY_LAST_BG_MS, lastBackgroundElapsedMs)
    }

    override fun onStart() {
        super.onStart()
        syncWindowSecureFlag()
        if (!AppLockManager.isLockEnabled(applicationContext)) {
            isAppLockedState = false
        } else if (!isChangingConfigurations) {
            val backgroundStartedAt = lastBackgroundElapsedMs
            if (backgroundStartedAt > 0L) {
                val elapsedBackgroundMs = SystemClock.elapsedRealtime() - backgroundStartedAt
                if (elapsedBackgroundMs >= RELOCK_BACKGROUND_THRESHOLD_MS) {
                    isAppLockedState = true
                }
            }
        }
        lastBackgroundElapsedMs = 0L
    }

    override fun onResume() {
        super.onResume()
        runCatching {
            VidaAcademicaWidgetProvider.requestWidgetUpdate(applicationContext)
        }
        runCatching {
            AppUpdateManager.onActivityResumed(this)
        }
    }

    override fun onPause() {
        runCatching {
            AppUpdateManager.onActivityPaused(this)
        }
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        CampusRepositoryHolder.flushIfCreatedAsync()
        if (!isChangingConfigurations && AppLockManager.isLockEnabled(applicationContext)) {
            lastBackgroundElapsedMs = SystemClock.elapsedRealtime()
        }
        runCatching {
            VidaAcademicaWidgetProvider.requestWidgetUpdate(applicationContext)
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            runCatching { UfopOfferingsCatalog.clearMemoryCache() }
            runCatching { UfopBusScheduleCatalog.clearMemoryCache() }
        }
    }

    private fun handleIncomingIntent(incomingIntent: Intent?) {
        if (incomingIntent == null) return
        if ((incomingIntent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return

        val widgetTarget = incomingIntent.getStringExtra(EXTRA_WIDGET_TARGET_TAB)
        if (!widgetTarget.isNullOrBlank()) {
            incomingIntent.removeExtra(EXTRA_WIDGET_TARGET_TAB)
            val normalizedTarget = widgetTarget.trim().uppercase()
            if (normalizedTarget == WIDGET_TARGET_MAP) {
                val courseCode = incomingIntent.getStringExtra(EXTRA_MAP_COURSE_CODE).orEmpty()
                val section = incomingIntent.getStringExtra(EXTRA_MAP_SECTION).orEmpty()
                val weekday = incomingIntent.getIntExtra(EXTRA_MAP_WEEKDAY, 1)
                val startTime = incomingIntent.getStringExtra(EXTRA_MAP_START_TIME).orEmpty()
                val fallbackBuilding = incomingIntent.getStringExtra(EXTRA_MAP_FALLBACK_BUILDING).orEmpty()
                incomingIntent.removeExtra(EXTRA_MAP_COURSE_CODE)
                incomingIntent.removeExtra(EXTRA_MAP_SECTION)
                incomingIntent.removeExtra(EXTRA_MAP_WEEKDAY)
                incomingIntent.removeExtra(EXTRA_MAP_START_TIME)
                incomingIntent.removeExtra(EXTRA_MAP_FALLBACK_BUILDING)
                if (courseCode.isNotBlank() || fallbackBuilding.isNotBlank()) {
                    pendingMapFocusRequest = MapMeetingFocusRequest(
                        courseCode = courseCode,
                        section = section,
                        weekday = weekday,
                        startTime = startTime,
                        fallbackBuildingRaw = fallbackBuilding
                    )
                    pendingMapFocusNonce += 1
                } else {
                    pendingWidgetTargetTab = CampusTab.CAMPUS
                    pendingWidgetStudiesSegment = null
                    pendingWidgetNavNonce += 1
                }
            } else {
                val destination = resolveWidgetTargetDestination(normalizedTarget)
                pendingWidgetTargetTab = destination.tab
                pendingWidgetStudiesSegment = destination.studiesSegment
                pendingWidgetNavNonce += 1
            }
        }

        when (incomingIntent.action) {
            Intent.ACTION_VIEW -> {
                val uri = incomingIntent.data ?: return
                setIntent(Intent(Intent.ACTION_MAIN))
                launchIncomingGradeLoad(uri = uri, inlineText = null, inlineSourceLabel = null)
            }
            Intent.ACTION_SEND -> {
                val streamUri = IntentCompat.getParcelableExtra(
                    incomingIntent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                )
                if (streamUri != null) {
                    setIntent(Intent(Intent.ACTION_MAIN))
                    launchIncomingGradeLoad(uri = streamUri, inlineText = null, inlineSourceLabel = null)
                    return
                }
                val sharedText = incomingIntent.getStringExtra(Intent.EXTRA_TEXT)
                    ?.takeIf { it.isNotBlank() }
                    ?: return
                setIntent(Intent(Intent.ACTION_MAIN))
                launchIncomingGradeLoad(
                    uri = null,
                    inlineText = sharedText,
                    inlineSourceLabel = "Texto compartilhado"
                )
            }
        }
    }

    private fun launchIncomingGradeLoad(
        uri: Uri?,
        inlineText: String?,
        inlineSourceLabel: String?
    ) {
        lifecycleScope.launch(Dispatchers.IO) {
            val previewResult = runCatching {
                val rawText: String
                val sourceLabel: String
                if (uri != null) {
                    rawText = GradeExportStorage.readPayloadFromUriSafely(applicationContext, uri)
                    sourceLabel = GradeExportStorage.resolveDisplayName(applicationContext, uri)
                        ?: "Arquivo .ufopgrade"
                } else {
                    rawText = inlineText.orEmpty()
                    sourceLabel = inlineSourceLabel ?: "Texto compartilhado"
                }
                UfopGradeCodec.parseAndValidatePreview(
                    rawText = rawText,
                    sourceLabel = sourceLabel
                ).getOrThrow()
            }
            withContext(Dispatchers.Main) {
                previewResult
                    .onSuccess { preview ->
                        incomingGradeError = null
                        pendingIncomingGrade = preview
                    }
                    .onFailure { err ->
                        CrashDiagnosticsStore.recordNonFatal(applicationContext, "incoming_grade_parse", err)
                        pendingIncomingGrade = null
                        incomingGradeError = err.message?.takeIf { it.isNotBlank() }
                            ?: "Não foi possível ler o arquivo .ufopgrade recebido."
                    }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            syncActivitySystemBars(lastAppliedSystemBarsDark)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val repo = CampusRepositoryHolder.getIfCreated()
        val systemDark = (newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val resolvedDark = if (repo != null) {
            CampusRepositoryHolder.loadSavedDarkTheme(applicationContext, repo, systemDark)
        } else {
            systemDark
        }
        syncActivitySystemBars(resolvedDark)
    }

    private fun syncActivitySystemBars(isDark: Boolean) {
        lastAppliedSystemBarsDark = isDark
        val statusBarStyle = if (isDark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        val navigationBarStyle = if (isDark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = statusBarStyle,
            navigationBarStyle = navigationBarStyle
        )
        applyCampusSystemBarAppearance(window, isDark)
    }

    private fun syncWindowSecureFlag() {
        val lockEnabled = AppLockManager.isLockEnabled(applicationContext)
        if (lockEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    companion object {
        const val STATE_KEY_APP_LOCKED = "state_app_locked"
        const val STATE_KEY_LAST_BG_MS = "state_last_bg_elapsed_ms"
        const val RELOCK_BACKGROUND_THRESHOLD_MS = 10_000L
        const val EXTRA_WIDGET_TARGET_TAB = "br.ufop.campus.EXTRA_WIDGET_TARGET_TAB"
        const val WIDGET_TARGET_AGENDA = "AGENDA"
        const val WIDGET_TARGET_ACTIVITIES = "ACTIVITIES"
        const val WIDGET_TARGET_DISCIPLINES = "DISCIPLINES"
        const val WIDGET_TARGET_MAP = "MAP"
        const val EXTRA_MAP_COURSE_CODE = "br.ufop.campus.EXTRA_MAP_COURSE_CODE"
        const val EXTRA_MAP_SECTION = "br.ufop.campus.EXTRA_MAP_SECTION"
        const val EXTRA_MAP_WEEKDAY = "br.ufop.campus.EXTRA_MAP_WEEKDAY"
        const val EXTRA_MAP_START_TIME = "br.ufop.campus.EXTRA_MAP_START_TIME"
        const val EXTRA_MAP_FALLBACK_BUILDING = "br.ufop.campus.EXTRA_MAP_FALLBACK_BUILDING"
    }
}
