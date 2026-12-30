package br.ufop.campus.ui.timetable

import android.content.ClipData
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.FriendScheduleInfo
import br.ufop.campus.core.ffi.IncomingGradePreview
import br.ufop.campus.core.ffi.UfopGradeCodec
import br.ufop.campus.core.map.CampusUiBreadcrumbs
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.core.storage.GradeExportStorage
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.disciplines.DisciplineDetailBottomSheet
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Calcula a orientação solicitada à Activity para a Grade Semanal:
 * trava `SCREEN_ORIENTATION_LANDSCAPE` estritamente enquanto a Grade estiver visível em primeiro
 * plano, com modo horizontal ativo e em smartphone compacto; caso contrário, libera imediatamente
 * `SCREEN_ORIENTATION_UNSPECIFIED`.
 */
internal fun resolveTimetableRequestedOrientation(
    isVisibleInForeground: Boolean,
    isLandscape: Boolean,
    shouldForceScreenOrientation: Boolean
): Int {
    return if (isVisibleInForeground && isLandscape && shouldForceScreenOrientation) {
        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
}

@Composable
fun TimetableModalScreen(
    repository: CampusCoreRepository,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isEmbedded: Boolean = false,
    isVisibleInForeground: Boolean = true,
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null,
    initialFriendId: String? = null,
    onInitialFriendConsumed: () -> Unit = {},
    shareTriggerNonce: Int = 0,
    onShareTriggerConsumed: () -> Unit = {},
    onDisplayedHeaderChanged: ((TimetableDisplayedHeaderState) -> Unit)? = null
) {
    val context = LocalContext.current
    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val adaptive = LocalCampusAdaptiveLayout.current
    val minTouchTarget = if (a11y.largeTouchTargets) 56.dp else 48.dp
    val toolbarVisualHeight = if (a11y.largeTouchTargets) 52.dp else 36.dp

    val initialDisplayPrefs = remember(context) {
        CampusRepositoryHolder.loadTimetableDisplayPreferences(context)
    }

    var isLandscape by rememberSaveable(isEmbedded) {
        mutableStateOf(
            if (isEmbedded) {
                initialDisplayPrefs.isEmbeddedLandscape
            } else {
                initialDisplayPrefs.isModalLandscape
            }
        )
    }
    var isReducedMode by rememberSaveable {
        mutableStateOf(initialDisplayPrefs.isReducedMode)
    }
    var showFullDayGrid by rememberSaveable {
        mutableStateOf(initialDisplayPrefs.showFullDayGrid)
    }

    // Trava SCREEN_ORIENTATION_LANDSCAPE estritamente enquanto a Grade estiver visível em primeiro
    // plano e restaura SCREEN_ORIENTATION_UNSPECIFIED imediatamente ao trocar de segmento ou aba.
    LaunchedEffect(
        context,
        isVisibleInForeground,
        isLandscape,
        adaptive.shouldForceScreenOrientation
    ) {
        val activity = context.findActivity() ?: return@LaunchedEffect
        val targetOrientation = resolveTimetableRequestedOrientation(
            isVisibleInForeground = isVisibleInForeground,
            isLandscape = isLandscape,
            shouldForceScreenOrientation = adaptive.shouldForceScreenOrientation
        )
        if (activity.requestedOrientation != targetOrientation) {
            activity.requestedOrientation = targetOrientation
            CampusUiBreadcrumbs.record(
                "timetable_orientation",
                if (targetOrientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) "landscape" else "unspecified"
            )
        }
    }

    DisposableEffect(context) {
        val activity = context.findActivity()
        onDispose {
            if (activity != null && activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                CampusUiBreadcrumbs.record("timetable_orientation", "dispose_unspecified")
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

    BackHandler(enabled = !isEmbedded && isVisibleInForeground, onBack = handleDismiss)

    val mutationVersion by repository.mutationVersion.collectAsStateWithLifecycle()
    val studentProfile = remember(mutationVersion) {
        repository.getStudentProfile()
    }
    val availableSemesters = remember(mutationVersion) {
        repository.listAvailableSemesters().ifEmpty { listOf("2026.2") }
    }
    val profileActiveSemester = studentProfile.activeSemester.ifBlank { availableSemesters.first() }
    var lastSyncedProfileSemester by rememberSaveable {
        mutableStateOf(profileActiveSemester)
    }
    var selectedSemester by rememberSaveable {
        mutableStateOf(profileActiveSemester)
    }
    val effectiveSemester = if (selectedSemester in availableSemesters) {
        selectedSemester
    } else {
        availableSemesters.first()
    }

    val friendSchedules = remember(mutationVersion) {
        repository.listFriendSchedules()
    }
    var selectedFriendId by rememberSaveable { mutableStateOf<String?>(initialFriendId) }

    LaunchedEffect(profileActiveSemester, availableSemesters) {
        val resolved = resolveTimetableSemesterAfterProfileUpdate(
            currentSelectedSemester = selectedSemester,
            previousProfileSemester = lastSyncedProfileSemester,
            newProfileSemester = profileActiveSemester,
            availableSemesters = availableSemesters
        )
        lastSyncedProfileSemester = profileActiveSemester
        if (selectedSemester != resolved) {
            selectedSemester = resolved
        }
    }
    val activeFriend: FriendScheduleInfo? = remember(selectedFriendId, friendSchedules) {
        selectedFriendId?.let { id -> friendSchedules.find { it.id == id } }
    }

    val timetable = remember(mutationVersion, effectiveSemester, activeFriend) {
        if (activeFriend != null) {
            repository.getFriendTimetable(activeFriend.id) ?: activeFriend.timetable
        } else {
            repository.getWeeklyTimetable(semester = effectiveSemester)
        }
    }

    val displayDays = remember(timetable.rows) {
        resolveDisplayedWeekDays(timetable.rows)
    }
    LaunchedEffect(timetable.semester, displayDays.size, activeFriend?.friendName) {
        onDisplayedHeaderChanged?.invoke(
            TimetableDisplayedHeaderState(
                semester = timetable.semester.ifBlank { effectiveSemester },
                daysCount = displayDays.size,
                friendName = activeFriend?.friendName
            )
        )
    }
    val displayRows = remember(timetable.rows, displayDays, showFullDayGrid) {
        buildDisplayedTimetableRows(timetable.rows, displayDays, showFullDayGrid)
    }
    val fitAllDaysInWidth = isLandscape || displayDays.size <= 5
    var isAfternoonGapExpanded by rememberSaveable(effectiveSemester, selectedFriendId) {
        mutableStateOf(false)
    }
    val hasCollapsibleGap = remember(displayRows, showFullDayGrid, fitAllDaysInWidth) {
        fitAllDaysInWidth && !showFullDayGrid && buildTimetableGridBands(displayRows, collapseEmptyGaps = true)
            .any { it is TimetableGridBand.CollapsedEmptyGap }
    }
    val displayBands = remember(displayRows, showFullDayGrid, isAfternoonGapExpanded, fitAllDaysInWidth) {
        buildTimetableGridBands(
            displayRows = displayRows,
            collapseEmptyGaps = fitAllDaysInWidth && !showFullDayGrid && !isAfternoonGapExpanded
        )
    }

    var showImportFriendDialog by rememberSaveable { mutableStateOf(false) }
    var showShareDialog by rememberSaveable { mutableStateOf(false) }
    var activeQrSheetTab by rememberSaveable { mutableStateOf<GradeQrTab?>(null) }
    var pendingIncomingPreview by remember { mutableStateOf<IncomingGradePreview?>(null) }
    var friendPendingRemovalId by rememberSaveable { mutableStateOf<String?>(null) }
    val friendPendingRemoval: FriendScheduleInfo? = remember(friendPendingRemovalId, friendSchedules) {
        friendPendingRemovalId?.let { id -> friendSchedules.find { it.id == id } }
    }
    var selectedCellKey by rememberSaveable(effectiveSemester, selectedFriendId) {
        mutableStateOf<String?>(null)
    }
    val inspectedCellDetail = remember(displayRows, displayDays, selectedCellKey, mutationVersion, activeFriend) {
        findSelectedTimetableCellDetail(
            repository = repository,
            activeFriend = activeFriend,
            displayRows = displayRows,
            displayDays = displayDays,
            preferredSelectionKey = selectedCellKey,
            fallbackToFirst = true
        )
    }
    var friendCellDetailDialogKey by rememberSaveable(effectiveSemester, selectedFriendId) {
        mutableStateOf<String?>(null)
    }
    val activeFriendCellDetailDialog = remember(
        friendCellDetailDialogKey,
        displayRows,
        displayDays,
        mutationVersion,
        activeFriend
    ) {
        friendCellDetailDialogKey?.let { key ->
            findSelectedTimetableCellDetail(
                repository = repository,
                activeFriend = activeFriend,
                displayRows = displayRows,
                displayDays = displayDays,
                preferredSelectionKey = key,
                fallbackToFirst = false
            )
        }
    }
    var activeCourseDetailId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeCourseDetail = remember(activeCourseDetailId, mutationVersion) {
        activeCourseDetailId?.let { id ->
            runCatching { repository.getDisciplineDetail(id) }.getOrNull()
        }
    }
    val shouldExportFreshBundle = showShareDialog || activeQrSheetTab != null
    val freshExportBundleJson by produceState(
        initialValue = "",
        key1 = shouldExportFreshBundle,
        key2 = effectiveSemester,
        key3 = mutationVersion
    ) {
        value = if (shouldExportFreshBundle) {
            withContext(Dispatchers.IO) {
                repository.exportMyGradeBundleJson(effectiveSemester)
            }
        } else {
            ""
        }
    }
    var pendingSuggestedFilename by remember { mutableStateOf("grade_ufop.ufopgrade") }
    var isExportingGradeFile by remember { mutableStateOf(false) }
    var feedbackBannerMessage by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(initialFriendId, friendSchedules) {
        if (initialFriendId != null) {
            selectedFriendId = initialFriendId
            val importedFriend = friendSchedules.find { it.id == initialFriendId }
            if (importedFriend != null && feedbackBannerMessage == null) {
                val courseInfo = importedFriend.courseName
                    .takeIf { it.isNotBlank() }
                    ?.let { " · $it" }
                    .orEmpty()
                feedbackBannerMessage =
                    "Grade de ${importedFriend.friendName}$courseInfo (${importedFriend.semester}) importada!"
            }
            onInitialFriendConsumed()
        }
    }

    // Launcher para importar arquivo .ufopgrade (OpenDocument)
    val openUfopGradeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val previewResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val rawPayload = GradeExportStorage.readPayloadFromUriSafely(context, uri)
                        val displayName = GradeExportStorage.resolveDisplayName(context, uri)
                        val sourceLabel = if (!displayName.isNullOrBlank()) {
                            "Arquivo $displayName"
                        } else {
                            "Arquivo .ufopgrade"
                        }
                        UfopGradeCodec.parseAndValidatePreview(
                            rawText = rawPayload,
                            sourceLabel = sourceLabel
                        ).getOrThrow()
                    }
                }
                previewResult.onSuccess { preview ->
                    pendingIncomingPreview = preview
                }.onFailure { err ->
                    feedbackBannerMessage = err.message
                        ?: "Não foi possível importar o arquivo .ufopgrade selecionado."
                }
            }
        }
    }

    val handleStartShareGrade: () -> Unit = {
        val rawName = studentProfile.fullName.ifBlank { "estudante_ufop" }
        val sanitizedName = sanitizeFilenameToken(rawName)
        pendingSuggestedFilename = "grade_${sanitizedName}.ufopgrade"
        activeQrSheetTab = GradeQrTab.MY_QR
    }

    val handleExportGradeFile: () -> Unit = {
        if (!isExportingGradeFile) {
            coroutineScope.launch {
                isExportingGradeFile = true
                val shareUriResult = try {
                    runCatching {
                        val payload = freshExportBundleJson.ifBlank {
                            withContext(Dispatchers.IO) {
                                repository.exportMyGradeBundleJson(effectiveSemester)
                            }
                        }
                        withContext(Dispatchers.IO) {
                            GradeExportStorage.createShareableFileUri(
                                context = context,
                                filename = pendingSuggestedFilename,
                                jsonPayload = payload
                            )
                        }
                    }
                } finally {
                    isExportingGradeFile = false
                }
                shareUriResult.onSuccess { shareUri ->
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/octet-stream"
                        putExtra(Intent.EXTRA_SUBJECT, pendingSuggestedFilename)
                        putExtra(Intent.EXTRA_STREAM, shareUri)
                        clipData = ClipData.newRawUri(pendingSuggestedFilename, shareUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val chooser = Intent.createChooser(
                        sendIntent,
                        "Enviar arquivo da grade"
                    ).apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching {
                        context.startActivity(chooser)
                    }.onSuccess {
                        activeQrSheetTab = null
                        feedbackBannerMessage = "Arquivo da grade pronto para envio!"
                    }.onFailure { err ->
                        activeQrSheetTab = null
                        feedbackBannerMessage = err.message
                            ?: "Não foi possível abrir o compartilhamento do arquivo."
                    }
                }.onFailure { err ->
                    activeQrSheetTab = null
                    feedbackBannerMessage = err.message
                        ?: "Erro ao preparar o arquivo da grade para envio."
                }
            }
        }
    }

    LaunchedEffect(shareTriggerNonce) {
        if (shareTriggerNonce > 0) {
            onShareTriggerConsumed()
            handleStartShareGrade()
        }
    }

    val myCoursesCount = remember(mutationVersion, effectiveSemester) {
        runCatching { repository.listDisciplines(semester = effectiveSemester, departmentId = null).size }.getOrDefault(0)
    }
    val myWeeklySlotsCount = remember(timetable.rows) {
        timetable.rows.sumOf { row -> row.cellsByDay.size }
    }

    val selectedGradeLabel = activeFriend?.let { "Grade · ${it.friendName}" } ?: "Minha grade"
    val verticalScrollState = rememberScrollState()
    val horizontalGridScrollState = rememberScrollState()
    var inspectorCardBottomPx by remember { mutableIntStateOf(0) }
    var scrollViewportHeightPx by remember { mutableIntStateOf(0) }
    val showScrollMoreIndicator by remember(inspectedCellDetail != null) {
        derivedStateOf {
            if (!verticalScrollState.canScrollForward) return@derivedStateOf false
            if (inspectedCellDetail != null) {
                inspectorCardBottomPx > 0 &&
                    scrollViewportHeightPx > 0 &&
                    inspectorCardBottomPx > (verticalScrollState.value + scrollViewportHeightPx - 12)
            } else {
                verticalScrollState.maxValue > 64
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isEmbedded) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = if (isReducedMode) 12.dp else 16.dp,
                        end = if (isReducedMode) 12.dp else 16.dp,
                        top = if (isEmbedded) 6.dp else if (isReducedMode) 6.dp else 10.dp,
                        bottom = if (isEmbedded) 0.dp else if (isReducedMode) 6.dp else 10.dp
                    )
            ) {
                if (!isEmbedded) {
                    TimetableTopBar(
                        effectiveSemester = effectiveSemester,
                        timetableSemester = timetable.semester,
                        activeFriend = activeFriend,
                        studentProfile = studentProfile,
                        friendSchedules = friendSchedules,
                        availableSemesters = availableSemesters,
                        selectedGradeLabel = selectedGradeLabel,
                        isDark = isDark,
                        largeTouchTargets = a11y.largeTouchTargets,
                        minTouchTarget = minTouchTarget,
                        toolbarVisualHeight = toolbarVisualHeight,
                        showFullDayGrid = showFullDayGrid,
                        onSelectMyGrade = { selectedFriendId = null },
                        onSelectFriend = { friendId -> selectedFriendId = friendId },
                        onRequestRemoveFriend = { friend -> friendPendingRemovalId = friend.id },
                        onSelectSemester = { semesterOption ->
                            selectedSemester = semesterOption
                            selectedFriendId = null
                        },
                        onShareGrade = handleStartShareGrade,
                        onToggleFullDayGrid = {
                            val nextFullDay = !showFullDayGrid
                            showFullDayGrid = nextFullDay
                            CampusRepositoryHolder.saveTimetableFullDayGrid(context, nextFullDay)
                        },
                        onDismiss = handleDismiss,
                        isEmbedded = false
                    )
                } else {
                    TimetableEmbeddedControlsRow(
                        effectiveSemester = effectiveSemester,
                        activeFriend = activeFriend,
                        studentProfile = studentProfile,
                        friendSchedules = friendSchedules,
                        availableSemesters = availableSemesters,
                        selectedGradeLabel = selectedGradeLabel,
                        isDark = isDark,
                        toolbarVisualHeight = toolbarVisualHeight,
                        showFullDayGrid = showFullDayGrid,
                        onSelectMyGrade = { selectedFriendId = null },
                        onSelectFriend = { friendId -> selectedFriendId = friendId },
                        onRequestRemoveFriend = { friend -> friendPendingRemovalId = friend.id },
                        onSelectSemester = { semesterOption ->
                            selectedSemester = semesterOption
                            selectedFriendId = null
                        },
                        onToggleFullDayGrid = {
                            val nextFullDay = !showFullDayGrid
                            showFullDayGrid = nextFullDay
                            CampusRepositoryHolder.saveTimetableFullDayGrid(context, nextFullDay)
                        }
                    )
                }

                if (showShareDialog) {
                    ShareGradeDialog(
                        repository = repository,
                        effectiveSemester = effectiveSemester,
                        courseTitle = studentProfile.courseName,
                        coursesCount = myCoursesCount,
                        weeklySlotsCount = myWeeklySlotsCount,
                        pendingExportJson = freshExportBundleJson,
                        pendingSuggestedFilename = pendingSuggestedFilename,
                        minTouchTarget = minTouchTarget,
                        coroutineScope = coroutineScope,
                        onDismiss = { showShareDialog = false },
                        onFeedback = { message -> feedbackBannerMessage = message },
                        onOpenMyQrCode = { activeQrSheetTab = GradeQrTab.MY_QR },
                        onOpenQrScanner = { activeQrSheetTab = GradeQrTab.SCAN_QR },
                        onImportFile = {
                            openUfopGradeLauncher.launch(
                                arrayOf("*/*", "application/json", "application/octet-stream")
                            )
                        },
                        onOpenImportTextDialog = { showImportFriendDialog = true }
                    )
                }

                activeQrSheetTab?.let { initialTab ->
                    GradeQrCodeSheet(
                        studentName = studentProfile.fullName,
                        semester = effectiveSemester,
                        coursesCount = myCoursesCount,
                        bundleJson = freshExportBundleJson,
                        minTouchTarget = minTouchTarget,
                        initialTab = initialTab,
                        isExportingFile = isExportingGradeFile,
                        onExportFile = handleExportGradeFile,
                        onImportFile = {
                            activeQrSheetTab = null
                            openUfopGradeLauncher.launch(
                                arrayOf("*/*", "application/json", "application/octet-stream")
                            )
                        },
                        onOpenImportTextDialog = {
                            activeQrSheetTab = null
                            showImportFriendDialog = true
                        },
                        onQrScanned = { rawQr ->
                            activeQrSheetTab = null
                            UfopGradeCodec.parseAndValidatePreview(
                                rawText = rawQr,
                                sourceLabel = "QR Code"
                            ).onSuccess { preview ->
                                pendingIncomingPreview = preview
                            }.onFailure { err ->
                                feedbackBannerMessage = err.message
                                    ?: "Não foi possível ler a grade do QR Code."
                            }
                        },
                        onCopiedFeedback = { message -> feedbackBannerMessage = message },
                        onDismiss = { activeQrSheetTab = null }
                    )
                }

                pendingIncomingPreview?.let { preview ->
                    IncomingGradeConfirmSheet(
                        preview = preview,
                        minTouchTarget = minTouchTarget,
                        onConfirmImport = {
                            runCatching {
                                repository.importFriendScheduleJson("", preview.rawJsonPayload)
                            }.onSuccess { imported ->
                                selectedFriendId = imported.id
                                val courseInfo = imported.courseName
                                    .takeIf { it.isNotBlank() }
                                    ?.let { " · $it" }
                                    .orEmpty()
                                feedbackBannerMessage =
                                    "Grade de ${imported.friendName}$courseInfo (${imported.semester}) importada!"
                                pendingIncomingPreview = null
                            }.onFailure { err ->
                                feedbackBannerMessage = err.message
                                    ?: "Não foi possível importar a grade recebida."
                                pendingIncomingPreview = null
                            }
                        },
                        onDismiss = { pendingIncomingPreview = null }
                    )
                }

                if (showImportFriendDialog) {
                    ImportFriendGradeDialog(
                        repository = repository,
                        isDark = isDark,
                        minTouchTarget = minTouchTarget,
                        onDismiss = { showImportFriendDialog = false },
                        onImported = { imported ->
                            selectedFriendId = imported.id
                            feedbackBannerMessage =
                                "Grade de ${imported.friendName} (${imported.semester}) importada!"
                        }
                    )
                }

                friendPendingRemoval?.let { friendToDelete ->
                    RemoveFriendConfirmDialog(
                        friendToDelete = friendToDelete,
                        minTouchTarget = minTouchTarget,
                        onDismiss = { friendPendingRemovalId = null },
                        onConfirmRemove = {
                            if (selectedFriendId == friendToDelete.id) {
                                selectedFriendId = null
                            }
                            repository.removeFriendSchedule(friendToDelete.id)
                            feedbackBannerMessage = "Grade de ${friendToDelete.friendName} removida."
                            friendPendingRemovalId = null
                        }
                    )
                }

                if (activeCourseDetail != null) {
                    val detailCourseId = activeCourseDetail.summary.courseId
                    DisciplineDetailBottomSheet(
                        detail = activeCourseDetail,
                        onDismiss = { activeCourseDetailId = null },
                        onSaveNotes = { notes ->
                            coroutineScope.launch(Dispatchers.IO + NonCancellable) {
                                runCatching {
                                    repository.updateDisciplineNotes(
                                        courseId = detailCourseId,
                                        notes = notes
                                    )
                                }
                            }
                        },
                        onToggleAssessmentCompleted = { assessmentId, completed ->
                            coroutineScope.launch(Dispatchers.IO + NonCancellable) {
                                runCatching {
                                    repository.toggleAssessmentCompleted(
                                        assessmentId = assessmentId,
                                        completed = completed
                                    )
                                }
                            }
                        },
                        onCreateAssessment = { title, kind, dueDate, dueTime ->
                            coroutineScope.launch(Dispatchers.IO + NonCancellable) {
                                runCatching {
                                    repository.createAssessment(
                                        courseId = detailCourseId,
                                        title = title,
                                        kind = kind,
                                        dueDate = dueDate,
                                        dueTime = dueTime
                                    )
                                }
                            }
                        },
                        onDeleteAssessment = { assessmentId ->
                            coroutineScope.launch(Dispatchers.IO + NonCancellable) {
                                runCatching {
                                    repository.deleteAssessment(assessmentId)
                                }
                            }
                        },
                        onUpdateCourseDetails = { name, professor, departmentId, workloadHours ->
                            coroutineScope.launch(Dispatchers.IO + NonCancellable) {
                                runCatching {
                                    repository.updateCourse(
                                        courseId = detailCourseId,
                                        name = name,
                                        professor = professor,
                                        departmentId = departmentId,
                                        workloadHours = workloadHours
                                    )
                                }
                            }
                        },
                        onUpdateAssessment = { assessmentId, courseId, title, kind, dueDate, dueTime, completed ->
                            coroutineScope.launch(Dispatchers.IO + NonCancellable) {
                                runCatching {
                                    repository.updateAssessment(
                                        assessmentId = assessmentId,
                                        courseId = courseId,
                                        title = title,
                                        kind = kind,
                                        dueDate = dueDate,
                                        dueTime = dueTime,
                                        completed = completed
                                    )
                                }
                            }
                        },
                        onOpenLocationInMap = onOpenLocationInMap?.let { openInMap ->
                            { request ->
                                activeCourseDetailId = null
                                handleDismiss()
                                openInMap(request)
                            }
                        }
                    )
                }

                activeFriendCellDetailDialog?.let { friendCellDetail ->
                    TimetableCellDetailDialog(
                        detailInfo = friendCellDetail,
                        isDark = isDark,
                        minTouchTarget = minTouchTarget,
                        onDismiss = { friendCellDetailDialogKey = null },
                        onOpenLocationInMap = onOpenLocationInMap?.let { openInMap ->
                            { request ->
                                friendCellDetailDialogKey = null
                                handleDismiss()
                                openInMap(request)
                            }
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onSizeChanged { scrollViewportHeightPx = it.height }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(verticalScrollState)
                    ) {
                        feedbackBannerMessage?.let { message ->
                            TimetableFeedbackBanner(
                                message = message,
                                onDismiss = { feedbackBannerMessage = null }
                            )
                        }

                        TimetableWeeklyGrid(
                            displayDays = displayDays,
                            displayBands = displayBands,
                            isReducedMode = isReducedMode,
                            largeTouchTargets = a11y.largeTouchTargets,
                            isLandscape = isLandscape,
                            isDark = isDark,
                            horizontalGridScrollState = horizontalGridScrollState,
                            selectedCellKey = inspectedCellDetail?.selectionKey,
                            hasExpandableGap = hasCollapsibleGap,
                            isGapExpanded = isAfternoonGapExpanded,
                            onToggleGapExpanded = { isAfternoonGapExpanded = !isAfternoonGapExpanded },
                            onCellClick = { cell, dayOfWeek, startTime, _ ->
                                val tappedKey = buildTimetableCellSelectionKey(
                                    dayOfWeek = dayOfWeek,
                                    rowStartTime = startTime,
                                    cell = cell
                                )
                                if (inspectedCellDetail?.selectionKey == tappedKey) {
                                    if (activeFriend == null && cell.courseId.isNotBlank()) {
                                        activeCourseDetailId = cell.courseId
                                    } else {
                                        friendCellDetailDialogKey = tappedKey
                                    }
                                } else {
                                    selectedCellKey = tappedKey
                                }
                            }
                        )

                        val inspectorReduceMotion = a11y.reduceMotion
                        androidx.compose.animation.AnimatedVisibility(
                            visible = inspectedCellDetail != null,
                            enter = br.ufop.campus.ui.designsystem.CampusMotion.expandFadeEnter(inspectorReduceMotion),
                            exit = br.ufop.campus.ui.designsystem.CampusMotion.shrinkFadeExit(inspectorReduceMotion)
                        ) {
                            androidx.compose.animation.AnimatedContent(
                                targetState = inspectedCellDetail,
                                transitionSpec = {
                                    br.ufop.campus.ui.designsystem.CampusMotion.crossfadeTransform(inspectorReduceMotion)
                                },
                                label = "SelectedTimetableInspectorTransition"
                            ) { activeInspection ->
                                if (activeInspection != null) {
                                    val canOpenOwnCourse = activeFriend == null &&
                                        activeInspection.cell.courseId.isNotBlank()
                                    val canOpenDetails = canOpenOwnCourse || activeFriend != null
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onGloballyPositioned { coords ->
                                                    inspectorCardBottomPx =
                                                        (coords.positionInParent().y + coords.size.height).roundToInt()
                                                }
                                        ) {
                                            SelectedTimetableInspectorCard(
                                                detailInfo = activeInspection,
                                                isDark = isDark,
                                                minTouchTarget = minTouchTarget,
                                                canOpenCourse = canOpenDetails,
                                                actionLabel = if (canOpenOwnCourse) "Abrir matéria" else "Ver detalhes",
                                                onOpenDetailsDialog = {
                                                    if (canOpenOwnCourse) {
                                                        activeCourseDetailId = activeInspection.cell.courseId
                                                    } else if (activeFriend != null) {
                                                        friendCellDetailDialogKey = activeInspection.selectionKey
                                                    }
                                                },
                                                onOpenLocationInMap = onOpenLocationInMap?.let { openInMap ->
                                                    { request ->
                                                        handleDismiss()
                                                        openInMap(request)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(if (isReducedMode) 12.dp else 16.dp))

                        TimetableDepartmentLegend(
                            legend = timetable.legend,
                            semester = timetable.semester,
                            isReducedMode = isReducedMode
                        )

                        // Card inferior do amigo ao rolar a grade para baixo (Foto circular + Nome + Curso)
                        if (activeFriend != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            FriendScheduleFooterCard(
                                friend = activeFriend,
                                semester = timetable.semester,
                                minTouchTarget = minTouchTarget,
                                onBackToMyGrade = { selectedFriendId = null }
                            )
                        }

                        Spacer(modifier = Modifier.height(if (isEmbedded) adaptive.bottomContentPaddingDp.dp else 24.dp))
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showScrollMoreIndicator,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                    ) {
                        TimetableScrollMoreIndicator(
                            reduceMotion = a11y.reduceMotion,
                            bottomPadding = if (isEmbedded) 6.dp else 8.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimetableScrollMoreIndicator(
    reduceMotion: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp
) {
    val backgroundColor = MaterialTheme.colorScheme.background
    val bobOffsetY = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "timetable_scroll_hint")
        val value by transition.animateFloat(
            initialValue = -3f,
            targetValue = 3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "timetable_scroll_hint_y"
        )
        value
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        backgroundColor.copy(alpha = 0.86f),
                        backgroundColor
                    )
                )
            )
            .padding(bottom = bottomPadding),
        contentAlignment = Alignment.BottomCenter
    ) {
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer { translationY = bobOffsetY }
        )
    }
}

@Composable
private fun TimetableFeedbackBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(bottom = 8.dp)
            .clickable(onClick = onDismiss),
        shape = CampusRadius.ControlShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Fechar aviso",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
