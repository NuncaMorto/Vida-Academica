package br.ufop.campus.ui.navigation

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.diagnostics.CrashReportRecord
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.IncomingGradePreview
import br.ufop.campus.core.surveys.CommunitySurvey
import br.ufop.campus.core.update.AppUpdateManager
import br.ufop.campus.core.update.AppUpdateUiState
import br.ufop.campus.ui.designsystem.CampusPredictiveOverlayHost
import br.ufop.campus.ui.profile.CrashReportDialog
import br.ufop.campus.ui.profile.ReleaseNotesDialog
import br.ufop.campus.ui.studies.StudiesSegment
import br.ufop.campus.ui.surveys.SurveyParticipationSheet
import br.ufop.campus.ui.surveys.SurveyTopNotificationPopup
import br.ufop.campus.ui.update.AppUpdateDialog
import br.ufop.campus.ui.update.InAppUpdateBanner

@Composable
internal fun BoxScope.CampusNavigationOverlays(
    context: Context,
    repository: CampusCoreRepository,
    onboardingCompleted: Boolean,
    shouldShowGuidedTour: Boolean,
    showDynamicGridModal: Boolean,
    dynamicGridBackLabel: String = "Voltar",
    showSemesterPlannerModal: Boolean,
    showCurriculumMatrixModal: Boolean,
    curriculumMatrixInitialQuery: String?,
    curriculumMatrixAllowSelection: Boolean,
    pendingCrashReport: CrashReportRecord?,
    pendingCrashCampusLabel: String,
    showReleaseNotesDialog: Boolean,
    appUpdateState: AppUpdateUiState,
    isUpdateDialogOpen: Boolean,
    pendingIncomingGrade: IncomingGradePreview?,
    activeIncomingError: String?,
    topSurveyPopup: CommunitySurvey?,
    pendingSurveysCount: Int,
    activeSurveySheet: CommunitySurvey?,
    largeTouchTargets: Boolean,
    reduceMotion: Boolean,
    tabBounds: Map<CampusTab, Rect>,
    studiesTopBannerBounds: Rect? = null,
    onDismissDynamicGridModal: () -> Unit,
    onDismissSemesterPlannerModal: () -> Unit,
    onDismissCurriculumMatrixModal: () -> Unit,
    onOpenDynamicGridFromMatrix: (() -> Unit)? = null,
    onSelectTabWithSegment: (CampusTab, StudiesSegment?) -> Unit,
    onFinishGuidedTour: () -> Unit,
    onOnboardingCompleted: () -> Unit,
    onConsumePendingCrashReport: () -> Unit,
    onDismissCrashReportDialog: () -> Unit,
    onDismissReleaseNotes: () -> Unit,
    onConfirmIncomingGrade: (IncomingGradePreview) -> Unit,
    onConsumeIncomingGrade: () -> Unit,
    onDismissIncomingError: () -> Unit,
    onOpenSurveyPopup: (CommunitySurvey) -> Unit,
    onDismissSurveyPopup: (CommunitySurvey) -> Unit,
    onAutoDismissSurveyPopup: (CommunitySurvey) -> Unit = onDismissSurveyPopup,
    onDismissSurveySheet: () -> Unit,
    onRequestCompleteRaForSurvey: () -> Unit
) {
    val hasHigherPriorityOverlay = !onboardingCompleted ||
        shouldShowGuidedTour ||
        pendingCrashReport != null ||
        showReleaseNotesDialog ||
        isUpdateDialogOpen ||
        pendingIncomingGrade != null ||
        activeSurveySheet != null

    CampusPredictiveOverlayHost(
        visible = showDynamicGridModal,
        reduceMotion = reduceMotion,
        onDismiss = onDismissDynamicGridModal,
        backEnabled = showDynamicGridModal && !hasHigherPriorityOverlay && !showSemesterPlannerModal && !showCurriculumMatrixModal,
        modifier = Modifier.fillMaxSize(),
        label = "DynamicCurriculumGridOverlay"
    ) {
        br.ufop.campus.ui.curriculum.DynamicCurriculumGridScreen(
            repository = repository,
            onDismiss = onDismissDynamicGridModal,
            backContentDescription = dynamicGridBackLabel,
            enableBackHandler = false
        )
    }

    CampusPredictiveOverlayHost(
        visible = showSemesterPlannerModal,
        reduceMotion = reduceMotion,
        onDismiss = onDismissSemesterPlannerModal,
        backEnabled = showSemesterPlannerModal && !hasHigherPriorityOverlay && !showCurriculumMatrixModal,
        modifier = Modifier.fillMaxSize(),
        label = "SemesterPlannerOverlay"
    ) {
        br.ufop.campus.ui.planner.SemesterPlannerScreen(
            repository = repository,
            onDismiss = onDismissSemesterPlannerModal,
            enableBackHandler = false
        )
    }

    CampusPredictiveOverlayHost(
        visible = showCurriculumMatrixModal,
        reduceMotion = reduceMotion,
        onDismiss = onDismissCurriculumMatrixModal,
        backEnabled = showCurriculumMatrixModal && !hasHigherPriorityOverlay,
        modifier = Modifier.fillMaxSize(),
        label = "CurriculumMatrixOverlay"
    ) {
        br.ufop.campus.ui.curriculum.CurriculumMatrixModal(
            repository = repository,
            initialCourseQuery = curriculumMatrixInitialQuery,
            allowCourseSelection = curriculumMatrixAllowSelection,
            onDismiss = onDismissCurriculumMatrixModal,
            enableBackHandler = false,
            onOpenDynamicGrid = onOpenDynamicGridFromMatrix
        )
    }

    AnimatedVisibility(
        visible = shouldShowGuidedTour,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(220)),
        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(220)),
        modifier = Modifier.fillMaxSize()
    ) {
        GuidedTourOverlay(
            tabBounds = tabBounds,
            topBannerBounds = studiesTopBannerBounds,
            onSelectTabWithSegment = onSelectTabWithSegment,
            onFinish = onFinishGuidedTour
        )
    }

    if (!onboardingCompleted) {
        br.ufop.campus.ui.profile.StudentOnboardingOverlay(
            repository = repository,
            onCompleted = onOnboardingCompleted
        )
    }

    if (onboardingCompleted && !shouldShowGuidedTour && pendingCrashReport != null) {
        CrashReportDialog(
            report = pendingCrashReport,
            campusLabel = pendingCrashCampusLabel,
            onReportConsumed = onConsumePendingCrashReport,
            onDismissDialog = onDismissCrashReportDialog
        )
    }

    if (showReleaseNotesDialog && pendingCrashReport == null) {
        ReleaseNotesDialog(
            onDismiss = {
                onDismissReleaseNotes()
                CampusRepositoryHolder.setLastSeenReleaseVersion(
                    context = context,
                    repository = repository,
                    version = CampusRepositoryHolder.CURRENT_APP_VERSION
                )
            }
        )
    }

    val canShowUpdateTopPopup = onboardingCompleted &&
        !shouldShowGuidedTour &&
        !hasHigherPriorityOverlay &&
        activeIncomingError == null

    InAppUpdateBanner(
        state = appUpdateState,
        onOpenDetails = { AppUpdateManager.openUpdateDialog() },
        onDismissBanner = { AppUpdateManager.dismissBannerForCurrentRelease(context) },
        visible = canShowUpdateTopPopup,
        reduceMotion = reduceMotion,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )

    if (isUpdateDialogOpen) {
        AppUpdateDialog(
            state = appUpdateState,
            onDismiss = { AppUpdateManager.closeUpdateDialog() }
        )
    }

    if (onboardingCompleted && pendingIncomingGrade != null) {
        val incomingTouchTarget = if (largeTouchTargets) 56.dp else 48.dp
        br.ufop.campus.ui.timetable.IncomingGradeConfirmSheet(
            preview = pendingIncomingGrade,
            minTouchTarget = incomingTouchTarget,
            onConfirmImport = { onConfirmIncomingGrade(pendingIncomingGrade) },
            onDismiss = onConsumeIncomingGrade
        )
    }

    val isUpdateTopBannerVisible = canShowUpdateTopPopup && appUpdateState.isTopPopupVisible
    val canShowSurveyTopPopup = onboardingCompleted &&
        !shouldShowGuidedTour &&
        !hasHigherPriorityOverlay &&
        !isUpdateTopBannerVisible &&
        activeIncomingError == null &&
        !showDynamicGridModal &&
        !showSemesterPlannerModal &&
        !showCurriculumMatrixModal

    SurveyTopNotificationPopup(
        survey = topSurveyPopup,
        pendingCount = pendingSurveysCount,
        visible = canShowSurveyTopPopup,
        largeTouchTargets = largeTouchTargets,
        reduceMotion = reduceMotion,
        onRespond = onOpenSurveyPopup,
        onDismiss = onDismissSurveyPopup,
        onAutoDismiss = onAutoDismissSurveyPopup,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )

    if (activeSurveySheet != null) {
        SurveyParticipationSheet(
            survey = activeSurveySheet,
            studentProfile = repository.getStudentProfile(),
            onDismiss = onDismissSurveySheet,
            onRequestCompleteRa = onRequestCompleteRaForSurvey
        )
    }

    if (onboardingCompleted && activeIncomingError != null) {
        val errorCloseTouchTarget = if (largeTouchTargets) 56.dp else 48.dp
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Não foi possível abrir a grade",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeIncomingError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismissIncomingError,
                    modifier = Modifier
                        .defaultMinSize(minWidth = errorCloseTouchTarget, minHeight = errorCloseTouchTarget)
                        .semantics { contentDescription = "Fechar aviso de erro" }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Fechar",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
