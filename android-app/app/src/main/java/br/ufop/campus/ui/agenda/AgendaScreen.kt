package br.ufop.campus.ui.agenda

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import br.ufop.campus.BuildConfig
import br.ufop.campus.core.agenda.AcademicTermPhase
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.TimelineItemKind
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.core.map.extractCourseSectionFromNotes
import br.ufop.campus.core.surveys.CommunitySurveyController
import br.ufop.campus.ui.designsystem.CampusBannerHost
import br.ufop.campus.ui.designsystem.CampusBannerItem
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.surveys.SurveyHomeBannerCard
import br.ufop.campus.ui.surveys.SurveyParticipationSheet
import br.ufop.campus.ui.theme.CampusFoldPosture
import br.ufop.campus.ui.theme.CampusWindowWidthClass
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.LocalCampusThemeController

@Composable
fun AgendaScreen(
    repository: CampusCoreRepository,
    modifier: Modifier = Modifier,
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null,
    onOpenUrgentDeadlines: () -> Unit = {},
    onOpenTimetable: () -> Unit = {},
    onOpenProfileForRa: () -> Unit = {},
    viewModel: AgendaViewModel = viewModel(factory = AgendaViewModel.provideFactory(repository))
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val surveyUiState by CommunitySurveyController.uiState.collectAsStateWithLifecycle()
    val studentProfile = remember(repository, uiState.activeCampus) {
        repository.getStudentProfile()
    }
    var activeSurveySheetId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(studentProfile.registrationNumber, studentProfile.campusName) {
        if (!BuildConfig.IS_DEMO_BUILD) {
            CommunitySurveyController.refreshIfNeeded(
                context = context,
                profile = studentProfile,
                force = false
            )
        }
    }
    val homeBannerSurvey = if (!BuildConfig.IS_DEMO_BUILD) surveyUiState.homeBannerSurvey else null
    val themeController = LocalCampusThemeController.current
    val adaptive = LocalCampusAdaptiveLayout.current
    val a11y = LocalCampusAccessibility.current.settings
    val density = LocalDensity.current
    val dayOverview = uiState.dayOverview
    var isAcademicEventsExpanded by rememberSaveable { mutableStateOf(false) }
    val academicEventsModel = remember(uiState.academicEvents, uiState.selectedIsoDate) {
        buildAcademicEventsDisplayModel(
            events = uiState.academicEvents,
            selectedIsoDate = uiState.selectedIsoDate
        )
    }

    val anyAgendaSheetOpen = uiState.activeCheckIn != null ||
        uiState.activeCommitmentDetail != null ||
        uiState.isAddCommitmentSheetOpen

    BackHandler(enabled = uiState.isMonthCalendarExpanded && !anyAgendaSheetOpen) {
        viewModel.collapseMonthCalendar()
    }

    val calendarOverlayProgress by animateFloatAsState(
        targetValue = if (uiState.isMonthCalendarExpanded) 1f else 0f,
        animationSpec = CampusMotion.standardTween(a11y.reduceMotion),
        label = "MonthCalendarGpuOverlayProgress"
    )
    val shouldComposeCalendarOverlay =
        uiState.isMonthCalendarExpanded || calendarOverlayProgress > 0.001f

    val calendarFocusRequester = remember { FocusRequester() }
    LaunchedEffect(uiState.isMonthCalendarExpanded) {
        if (uiState.isMonthCalendarExpanded) {
            runCatching { calendarFocusRequester.requestFocus() }
        }
    }

    var rootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var selectorAnchorBottomPx by remember { mutableFloatStateOf(0f) }
    val updateSelectorAnchor: (LayoutCoordinates) -> Unit = { selectorCoords ->
        val root = rootCoordinates
        if (root != null && root.isAttached && selectorCoords.isAttached) {
            val topLeftInRoot = root.localPositionOf(selectorCoords, Offset.Zero)
            val bottomPx = (topLeftInRoot.y + selectorCoords.size.height).coerceAtLeast(0f)
            if (bottomPx != selectorAnchorBottomPx) {
                selectorAnchorBottomPx = bottomPx
            }
        }
    }

    val agendaBanners = remember(
        uiState.actionErrorMessage,
        uiState.semesterRangeNotice,
        uiState.statusBannerMessage
    ) {
        buildAgendaBannerItems(
            actionErrorMessage = uiState.actionErrorMessage,
            semesterRangeNotice = uiState.semesterRangeNotice,
            statusBannerMessage = uiState.statusBannerMessage
        )
    }
    val onDismissAgendaBanner: (CampusBannerItem) -> Unit = { banner ->
        when (banner.id) {
            AGENDA_BANNER_ERROR_ID -> viewModel.clearActionError()
            AGENDA_BANNER_SEMESTER_ID -> viewModel.dismissSemesterRangeNotice()
            AGENDA_BANNER_STATUS_ID -> viewModel.clearBannerMessage()
        }
    }

    val renderCalendarOverlay: @Composable (Modifier) -> Unit = { overlayCardModifier ->
        if (shouldComposeCalendarOverlay) {
            val anchorTopDp = with(density) {
                if (selectorAnchorBottomPx > 0f) {
                    (selectorAnchorBottomPx.toDp() + 8.dp).coerceAtLeast(72.dp)
                } else {
                    124.dp
                }
            }
            val slideUpOffsetPx = with(density) { 12.dp.toPx() }
            val scrimInteractionSource = remember { MutableInteractionSource() }

            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = calendarOverlayProgress }
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.22f))
                        .then(
                            if (uiState.isMonthCalendarExpanded) {
                                Modifier.clickable(
                                    interactionSource = scrimInteractionSource,
                                    indication = null,
                                    onClickLabel = "Fechar calendário mensal"
                                ) {
                                    viewModel.collapseMonthCalendar()
                                }
                            } else {
                                Modifier
                            }
                        )
                )

                Box(
                    modifier = overlayCardModifier
                        .padding(top = anchorTopDp)
                        .graphicsLayer {
                            val p = calendarOverlayProgress
                            alpha = p
                            scaleY = 0.90f + 0.10f * p
                            transformOrigin = TransformOrigin(0.5f, 0f)
                            translationY = (1f - p) * (-slideUpOffsetPx)
                        }
                ) {
                    ExpandableSemesterCalendarCard(
                        displayedYearMonth = uiState.displayedYearMonth,
                        selectedIsoDate = uiState.selectedIsoDate,
                        monthIndicators = uiState.monthIndicators,
                        reduceMotion = a11y.reduceMotion,
                        largeTouchTargets = a11y.largeTouchTargets,
                        onPreviousMonth = { viewModel.previousMonth() },
                        onNextMonth = { viewModel.nextMonth() },
                        onSelectMonth = { ym -> viewModel.selectDisplayedMonth(ym) },
                        onSelectDay = { isoDate -> viewModel.selectDay(isoDate) },
                        focusRequester = calendarFocusRequester
                    )
                }
            }
        }
    }

    val mergeTermStatusIntoEmptyCard = dayOverview.items.isEmpty() &&
        uiState.academicTermStatus?.shouldSuppressRegularClasses == true
    val hideNextClassHero = uiState.academicTermStatus?.phase == AcademicTermPhase.VACATION_AFTER_TERM ||
        uiState.academicTermStatus?.phase == AcademicTermPhase.SPECIAL_EXAMS ||
        mergeTermStatusIntoEmptyCard

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onGloballyPositioned { rootCoordinates = it },
        contentAlignment = Alignment.TopCenter
    ) {
        if (adaptive.useTwoPaneLayout) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight()
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 12.dp,
                            top = 18.dp,
                            bottom = adaptive.bottomContentPaddingDp.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item(key = "pane_left_header") {
                            AgendaHeaderSection(
                                campusCity = uiState.activeCampus.city,
                                weatherTempC = uiState.activeCampus.weatherTempC,
                                isDark = themeController.isDark
                            )
                        }
                        item(key = "pane_left_week_month_strip") {
                            Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
                                Box(modifier = Modifier.onGloballyPositioned(updateSelectorAnchor)) {
                                    MonthAndWeekSelectorRow(
                                        monthYearLabel = if (uiState.isMonthCalendarExpanded) {
                                            formatYearMonthTitle(uiState.displayedYearMonth)
                                        } else {
                                            dayOverview.monthYearLabel
                                        },
                                        isCalendarExpanded = uiState.isMonthCalendarExpanded,
                                        showTodayButton = !uiState.isViewingToday,
                                        reduceMotion = a11y.reduceMotion,
                                        largeTouchTargets = a11y.largeTouchTargets,
                                        onToggleCalendar = { viewModel.toggleMonthCalendar() },
                                        onJumpToToday = { viewModel.jumpToToday() }
                                    )
                                }
                                WeekDayPillsRow(
                                    days = dayOverview.weekDays,
                                    selectedIsoDate = uiState.selectedIsoDate,
                                    isDark = themeController.isDark,
                                    largeTouchTargets = a11y.largeTouchTargets,
                                    daysWithEvents = uiState.weekDaysWithEvents,
                                    onSelectDay = { isoDate -> viewModel.selectDay(isoDate) }
                                )
                            }
                        }
                        if (!mergeTermStatusIntoEmptyCard) {
                            uiState.academicTermStatus
                                ?.takeIf { it.phase != AcademicTermPhase.IN_TERM }
                                ?.let { termStatus ->
                                    item(key = "pane_left_term_status") {
                                        AcademicTermStatusCard(
                                            status = termStatus,
                                            isDark = themeController.isDark,
                                            largeTouchTargets = a11y.largeTouchTargets,
                                            onOpenTimetable = onOpenTimetable,
                                            onOpenActivities = onOpenUrgentDeadlines
                                        )
                                    }
                                }
                        }
                        if (uiState.urgentDeadlines.isNotEmpty()) {
                            item(key = "pane_left_urgent_deadlines") {
                                UrgentDeadlinesRadarCard(
                                    items = uiState.urgentDeadlines,
                                    isDark = themeController.isDark,
                                    largeTouchTargets = a11y.largeTouchTargets,
                                    onClick = onOpenUrgentDeadlines
                                )
                            }
                        }
                        if (homeBannerSurvey != null) {
                            item(key = "pane_left_community_survey_${homeBannerSurvey.id}") {
                                SurveyHomeBannerCard(
                                    survey = homeBannerSurvey,
                                    pendingCount = surveyUiState.activeUnansweredSurveys.size,
                                    largeTouchTargets = a11y.largeTouchTargets,
                                    onRespond = { activeSurveySheetId = homeBannerSurvey.id },
                                    onDismiss = {
                                        CommunitySurveyController.dismissHomeBanner(context, homeBannerSurvey.id)
                                    }
                                )
                            }
                        }
                        if (!hideNextClassHero) {
                            uiState.nextClassPreview
                                ?.takeIf { it.isoDate != uiState.selectedIsoDate }
                                ?.let { nextClass ->
                                    item(key = "pane_left_next_class") {
                                        NextClassHeroCard(
                                            preview = nextClass,
                                            isSameSelectedDay = false,
                                            isDark = themeController.isDark,
                                            largeTouchTargets = a11y.largeTouchTargets,
                                            onJumpToNextClass = { viewModel.jumpToNextClassDay() }
                                        )
                                    }
                                }
                        }
                        academicEventsAccordionItems(
                            keyPrefix = "pane_left",
                            model = academicEventsModel,
                            expanded = isAcademicEventsExpanded,
                            onToggleExpanded = { isAcademicEventsExpanded = !isAcademicEventsExpanded },
                            isDark = themeController.isDark,
                            reduceMotion = a11y.reduceMotion,
                            largeTouchTargets = a11y.largeTouchTargets
                        )
                        item(key = "pane_left_bottom_spacer") {
                            Spacer(modifier = Modifier.navigationBarsPadding())
                        }
                    }

                    renderCalendarOverlay(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp)
                    )
                }

                if (adaptive.foldPosture == CampusFoldPosture.BOOK_VERTICAL_HINGE) {
                    Spacer(modifier = Modifier.width(adaptive.hingeWidthDp.coerceAtLeast(16).dp))
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 20.dp,
                        top = 18.dp,
                        bottom = adaptive.bottomContentPaddingDp.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (agendaBanners.isNotEmpty()) {
                        item(key = "pane_right_banner_host") {
                            CampusBannerHost(
                                banners = agendaBanners,
                                onDismiss = onDismissAgendaBanner
                            )
                        }
                    }
                    item(key = "pane_right_day_summary") {
                        DaySummaryHeader(
                            selectedIsoDate = uiState.selectedIsoDate,
                            formattedDate = dayOverview.formattedDate,
                            classesCount = dayOverview.classesCount,
                            commitmentsCount = dayOverview.commitmentsCount,
                            largeTouchTargets = a11y.largeTouchTargets,
                            onAddCommitmentClick = { viewModel.openAddCommitmentSheet() }
                        )
                    }
                    if (dayOverview.items.isEmpty()) {
                        item(key = "pane_right_empty_state") {
                            AgendaEmptyStateCard(
                                hasCoursesInSemester = uiState.hasCoursesInSemester,
                                nextClassPreview = uiState.nextClassPreview,
                                largeTouchTargets = a11y.largeTouchTargets,
                                onJumpToNextClass = { viewModel.jumpToNextClassDay() },
                                onAddCommitmentClick = { viewModel.openAddCommitmentSheet() },
                                academicTermStatus = uiState.academicTermStatus,
                                isDark = themeController.isDark,
                                onOpenTimetable = onOpenTimetable,
                                onOpenActivities = onOpenUrgentDeadlines
                            )
                        }
                    } else {
                        val nextClassOnSelectedDay = uiState.nextClassPreview
                            ?.takeIf { it.isoDate == uiState.selectedIsoDate }
                        itemsIndexed(
                            items = dayOverview.items,
                            key = { _, item -> item.id },
                            contentType = { _, item -> item.kind }
                        ) { index, item ->
                            val previousItem = dayOverview.items.getOrNull(index - 1)
                            val freeWindowMinutes = computeFreeWindowMinutesBetween(previousItem, item)
                            val inlineNextClassLabel = resolveTodayClassHighlightLabel(
                                item = item,
                                nextClassOnSelectedDay = nextClassOnSelectedDay
                            )
                            Column(
                            modifier = if (a11y.reduceMotion) {
                                Modifier
                            } else {
                                Modifier.animateItem(
                                    fadeInSpec = CampusMotion.fastTween(false),
                                    fadeOutSpec = CampusMotion.fastTween(false),
                                    placementSpec = CampusMotion.snappySpring(false)
                                )
                            },
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                                if (freeWindowMinutes != null) {
                                    FreeWindowDivider(gapMinutes = freeWindowMinutes)
                                }
                                AgendaTimelineCard(
                                    item = item,
                                    isDark = themeController.isDark,
                                    largeTouchTargets = a11y.largeTouchTargets,
                                    inlineNextClassLabel = inlineNextClassLabel,
                                    onClick = {
                                        when (item.kind) {
                                            TimelineItemKind.CLASS_SESSION -> {
                                                item.slotId?.let { viewModel.openClassCheckIn(it) }
                                            }
                                            TimelineItemKind.COMMITMENT -> {
                                                viewModel.openCommitmentDetail(item)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                    item(key = "pane_right_bottom_spacer") {
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(
                        if (adaptive.widthClass == CampusWindowWidthClass.MEDIUM) {
                            Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxWidth()
                        } else {
                            Modifier.fillMaxSize()
                        }
                    ),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 18.dp,
                    bottom = adaptive.bottomContentPaddingDp.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Header editorial compacto ("Agenda" + pílula discreta de clima/campus)
                item(key = "agenda_header") {
                    AgendaHeaderSection(
                        campusCity = uiState.activeCampus.city,
                        weatherTempC = uiState.activeCampus.weatherTempC,
                        isDark = themeController.isDark
                    )
                }

                // 2. Faixa de semana e seletor de mês (calendário mensal em overlay GPU ancorado)
                item(key = "agenda_week_month_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
                        Box(modifier = Modifier.onGloballyPositioned(updateSelectorAnchor)) {
                            MonthAndWeekSelectorRow(
                                monthYearLabel = if (uiState.isMonthCalendarExpanded) {
                                    formatYearMonthTitle(uiState.displayedYearMonth)
                                } else {
                                    dayOverview.monthYearLabel
                                },
                                isCalendarExpanded = uiState.isMonthCalendarExpanded,
                                showTodayButton = !uiState.isViewingToday,
                                reduceMotion = a11y.reduceMotion,
                                largeTouchTargets = a11y.largeTouchTargets,
                                onToggleCalendar = { viewModel.toggleMonthCalendar() },
                                onJumpToToday = { viewModel.jumpToToday() }
                            )
                        }

                        WeekDayPillsRow(
                            days = dayOverview.weekDays,
                            selectedIsoDate = uiState.selectedIsoDate,
                            isDark = themeController.isDark,
                            largeTouchTargets = a11y.largeTouchTargets,
                            daysWithEvents = uiState.weekDaysWithEvents,
                            onSelectDay = { isoDate -> viewModel.selectDay(isoDate) }
                        )
                    }
                }

                // Banner único priorizado (ERROR > WARNING > INFO)
                if (agendaBanners.isNotEmpty()) {
                    item(key = "agenda_banner_host") {
                        CampusBannerHost(
                            banners = agendaBanners,
                            onDismiss = onDismissAgendaBanner
                        )
                    }
                }

                // 3. Resumo do Dia + botão "+ Compromisso"
                item(key = "agenda_day_summary") {
                    DaySummaryHeader(
                        selectedIsoDate = uiState.selectedIsoDate,
                        formattedDate = dayOverview.formattedDate,
                        classesCount = dayOverview.classesCount,
                        commitmentsCount = dayOverview.commitmentsCount,
                        largeTouchTargets = a11y.largeTouchTargets,
                        onAddCommitmentClick = { viewModel.openAddCommitmentSheet() }
                    )
                }

                // 3.0 Card contextual de Fim de Semestre / Exames Especiais / Férias / Recesso
                // Quando não há itens no dia e o período suspende aulas regulares, o aviso é integrado ao quadro vazio.
                if (!mergeTermStatusIntoEmptyCard) {
                    uiState.academicTermStatus
                        ?.takeIf { it.phase != AcademicTermPhase.IN_TERM }
                        ?.let { termStatus ->
                            item(key = "agenda_term_status") {
                                AcademicTermStatusCard(
                                    status = termStatus,
                                    isDark = themeController.isDark,
                                    largeTouchTargets = a11y.largeTouchTargets,
                                    onOpenTimetable = onOpenTimetable,
                                    onOpenActivities = onOpenUrgentDeadlines
                                )
                            }
                        }
                }

                // 3a. Radar discreto de prazos urgentes (hoje/amanhã) -> salto para Estudos -> Atividades
                if (uiState.urgentDeadlines.isNotEmpty()) {
                    item(key = "agenda_urgent_deadlines") {
                        UrgentDeadlinesRadarCard(
                            items = uiState.urgentDeadlines,
                            isDark = themeController.isDark,
                            largeTouchTargets = a11y.largeTouchTargets,
                            onClick = onOpenUrgentDeadlines
                        )
                    }
                }

                // 3a.2 Cartão discreto de Pesquisa da Comunidade (quando houver pesquisa aberta não respondida)
                if (homeBannerSurvey != null) {
                    item(key = "agenda_community_survey_${homeBannerSurvey.id}") {
                        SurveyHomeBannerCard(
                            survey = homeBannerSurvey,
                            pendingCount = surveyUiState.activeUnansweredSurveys.size,
                            largeTouchTargets = a11y.largeTouchTargets,
                            onRespond = { activeSurveySheetId = homeBannerSurvey.id },
                            onDismiss = {
                                CommunitySurveyController.dismissHomeBanner(context, homeBannerSurvey.id)
                            }
                        )
                    }
                }

                // 3b. Hero Card "Em andamento agora" / "Próxima aula" (IHC-01) — somente quando visualizando outro dia letivo
                if (!hideNextClassHero) {
                    uiState.nextClassPreview
                        ?.takeIf { it.isoDate != uiState.selectedIsoDate }
                        ?.let { nextClass ->
                            item(key = "agenda_next_class") {
                                NextClassHeroCard(
                                    preview = nextClass,
                                    isSameSelectedDay = false,
                                    isDark = themeController.isDark,
                                    largeTouchTargets = a11y.largeTouchTargets,
                                    onJumpToNextClass = { viewModel.jumpToNextClassDay() }
                                )
                            }
                        }
                }

                // 4. Timeline de Cards ou Estado Vazio (com aviso de encerramento/férias integrado quando aplicável)
                if (dayOverview.items.isEmpty()) {
                    item(key = "agenda_empty_state") {
                        AgendaEmptyStateCard(
                            hasCoursesInSemester = uiState.hasCoursesInSemester,
                            nextClassPreview = uiState.nextClassPreview,
                            largeTouchTargets = a11y.largeTouchTargets,
                            onJumpToNextClass = { viewModel.jumpToNextClassDay() },
                            onAddCommitmentClick = { viewModel.openAddCommitmentSheet() },
                            academicTermStatus = uiState.academicTermStatus,
                            isDark = themeController.isDark,
                            onOpenTimetable = onOpenTimetable,
                            onOpenActivities = onOpenUrgentDeadlines
                        )
                    }
                } else {
                    val nextClassOnSelectedDay = uiState.nextClassPreview
                        ?.takeIf { it.isoDate == uiState.selectedIsoDate }
                    itemsIndexed(
                        items = dayOverview.items,
                        key = { _, item -> item.id },
                        contentType = { _, item -> item.kind }
                    ) { index, item ->
                        val previousItem = dayOverview.items.getOrNull(index - 1)
                        val freeWindowMinutes = computeFreeWindowMinutesBetween(previousItem, item)
                        val inlineNextClassLabel = resolveTodayClassHighlightLabel(
                            item = item,
                            nextClassOnSelectedDay = nextClassOnSelectedDay
                        )
                        Column(
                            modifier = if (a11y.reduceMotion) {
                                Modifier
                            } else {
                                Modifier.animateItem(
                                    fadeInSpec = CampusMotion.fastTween(false),
                                    fadeOutSpec = CampusMotion.fastTween(false),
                                    placementSpec = CampusMotion.snappySpring(false)
                                )
                            },
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (freeWindowMinutes != null) {
                                FreeWindowDivider(gapMinutes = freeWindowMinutes)
                            }
                            AgendaTimelineCard(
                                item = item,
                                isDark = themeController.isDark,
                                largeTouchTargets = a11y.largeTouchTargets,
                                inlineNextClassLabel = inlineNextClassLabel,
                                onClick = {
                                    when (item.kind) {
                                        TimelineItemKind.CLASS_SESSION -> {
                                            item.slotId?.let { viewModel.openClassCheckIn(it) }
                                        }
                                        TimelineItemKind.COMMITMENT -> {
                                            viewModel.openCommitmentDetail(item)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                // 6. Acordeão achatado em itens chaveados: Próximos eventos do Calendário Acadêmico
                academicEventsAccordionItems(
                    keyPrefix = "agenda_single",
                    model = academicEventsModel,
                    expanded = isAcademicEventsExpanded,
                    onToggleExpanded = { isAcademicEventsExpanded = !isAcademicEventsExpanded },
                    isDark = themeController.isDark,
                    reduceMotion = a11y.reduceMotion,
                    largeTouchTargets = a11y.largeTouchTargets
                )

                // Folga inferior explícita para barra flutuante + navegação do sistema (IHC-03)
                item(key = "agenda_bottom_spacer") {
                    Spacer(modifier = Modifier.navigationBarsPadding())
                }
            }

            renderCalendarOverlay(
                Modifier
                    .then(
                        if (adaptive.widthClass == CampusWindowWidthClass.MEDIUM) {
                            Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxWidth()
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    )
                    .padding(horizontal = 20.dp)
            )
        }

        // Bottom Sheet: Check-in e edição rápida da aula
        uiState.activeCheckIn?.let { checkInDetail ->
            val checkInCourseDetail = androidx.compose.runtime.remember(checkInDetail.courseId) {
                checkInDetail.courseId.takeIf { it.isNotBlank() }?.let { cid ->
                    runCatching { repository.getDisciplineDetail(cid) }.getOrNull()
                }
            }
            ClassCheckInBottomSheet(
                detail = checkInDetail,
                slotItem = uiState.activeCheckInSlot,
                workloadHours = uiState.activeCheckInWorkloadHours,
                selectedIsoDate = uiState.selectedIsoDate,
                courseCode = checkInCourseDetail?.code.orEmpty(),
                courseSection = extractCourseSectionFromNotes(checkInCourseDetail?.notes.orEmpty()),
                editError = uiState.checkInEditError,
                onClearEditError = { viewModel.clearCheckInEditError() },
                onDismiss = { viewModel.dismissClassCheckIn() },
                onOpenLocationInMap = onOpenLocationInMap,
                onSave = { slotId, status ->
                    viewModel.saveClassCheckIn(
                        slotId = slotId,
                        status = status
                    )
                },
                onSaveEdit = { courseId, slotId, name, prof, deptId, workload, dow, start, end, building, room ->
                    viewModel.saveEditedClassDetails(
                        courseId = courseId,
                        slotId = slotId,
                        courseName = name,
                        professor = prof,
                        departmentId = deptId,
                        workloadHours = workload,
                        dayOfWeek = dow,
                        startTime = start,
                        endTime = end,
                        building = building,
                        room = room
                    )
                }
            )
        }

        // Bottom Sheet: Detalhes do Compromisso Extra (Editar / Excluir / Concluído)
        uiState.activeCommitmentDetail?.let { commitmentItem ->
            CommitmentDetailBottomSheet(
                item = commitmentItem,
                formattedDate = dayOverview.formattedDate,
                onDismiss = { viewModel.dismissCommitmentDetail() },
                onEdit = { viewModel.openEditCommitmentSheet(commitmentItem) },
                onDelete = { viewModel.deleteCommitment(commitmentItem.id, commitmentItem.title) }
            )
        }

        // Bottom Sheet: Criar ou Editar Compromisso
        if (uiState.isAddCommitmentSheetOpen) {
            AddCommitmentBottomSheet(
                formattedDate = dayOverview.formattedDate,
                selectedIsoDate = uiState.selectedIsoDate,
                campusLabel = uiState.activeCampus.city,
                weatherTempC = uiState.activeCampus.weatherTempC,
                editingCommitment = uiState.editingCommitment,
                onDismiss = { viewModel.dismissAddCommitmentSheet() },
                onSave = { title, description, commitmentDate, startTime, endTime, location ->
                    viewModel.saveCommitment(
                        title = title,
                        description = description,
                        commitmentDate = commitmentDate,
                        startTime = startTime,
                        endTime = endTime,
                        location = location
                    )
                }
            )
        }

        val activeSurvey = activeSurveySheetId?.let { id ->
            surveyUiState.surveys.firstOrNull { it.id == id }
        }
        if (activeSurvey != null) {
            SurveyParticipationSheet(
                survey = activeSurvey,
                studentProfile = repository.getStudentProfile(),
                onDismiss = { activeSurveySheetId = null },
                onRequestCompleteRa = onOpenProfileForRa
            )
        }
    }
}
