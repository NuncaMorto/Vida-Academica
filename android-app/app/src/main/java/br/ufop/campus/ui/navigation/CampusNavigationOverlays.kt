package br.ufop.campus.ui.navigation

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.IncomingGradePreview
import br.ufop.campus.core.update.AppUpdateManager
import br.ufop.campus.core.update.AppUpdateUiState
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.profile.ReleaseNotesDialog
import br.ufop.campus.ui.studies.StudiesSegment
import br.ufop.campus.ui.update.AppUpdateDialog
import br.ufop.campus.ui.update.InAppUpdateBanner

@Composable
internal fun BoxScope.CampusNavigationOverlays(
    context: Context,
    repository: CampusCoreRepository,
    onboardingCompleted: Boolean,
    shouldShowGuidedTour: Boolean,
    showDynamicGridModal: Boolean,
    showSemesterPlannerModal: Boolean,
    showCurriculumMatrixModal: Boolean,
    curriculumMatrixInitialQuery: String?,
    curriculumMatrixAllowSelection: Boolean,
    showReleaseNotesDialog: Boolean,
    appUpdateState: AppUpdateUiState,
    isUpdateDialogOpen: Boolean,
    pendingIncomingGrade: IncomingGradePreview?,
    activeIncomingError: String?,
    largeTouchTargets: Boolean,
    reduceMotion: Boolean,
    tabBounds: Map<CampusTab, Rect>,
    onDismissDynamicGridModal: () -> Unit,
    onDismissSemesterPlannerModal: () -> Unit,
    onDismissCurriculumMatrixModal: () -> Unit,
    onSelectTabWithSegment: (CampusTab, StudiesSegment?) -> Unit,
    onFinishGuidedTour: () -> Unit,
    onOnboardingCompleted: () -> Unit,
    onDismissReleaseNotes: () -> Unit,
    onConfirmIncomingGrade: (IncomingGradePreview) -> Unit,
    onConsumeIncomingGrade: () -> Unit,
    onDismissIncomingError: () -> Unit
) {
    AnimatedVisibility(
        visible = showDynamicGridModal,
        enter = CampusMotion.fullScreenOverlayEnter(reduceMotion),
        exit = CampusMotion.fullScreenOverlayExit(reduceMotion),
        modifier = Modifier.fillMaxSize(),
        label = "DynamicCurriculumGridOverlay"
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            br.ufop.campus.ui.curriculum.DynamicCurriculumGridScreen(
                repository = repository,
                onDismiss = onDismissDynamicGridModal
            )
        }
    }

    AnimatedVisibility(
        visible = showSemesterPlannerModal,
        enter = CampusMotion.fullScreenOverlayEnter(reduceMotion),
        exit = CampusMotion.fullScreenOverlayExit(reduceMotion),
        modifier = Modifier.fillMaxSize(),
        label = "SemesterPlannerOverlay"
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            br.ufop.campus.ui.planner.SemesterPlannerScreen(
                repository = repository,
                onDismiss = onDismissSemesterPlannerModal
            )
        }
    }

    AnimatedVisibility(
        visible = showCurriculumMatrixModal,
        enter = CampusMotion.fullScreenOverlayEnter(reduceMotion),
        exit = CampusMotion.fullScreenOverlayExit(reduceMotion),
        modifier = Modifier.fillMaxSize(),
        label = "CurriculumMatrixOverlay"
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            br.ufop.campus.ui.curriculum.CurriculumMatrixModal(
                repository = repository,
                initialCourseQuery = curriculumMatrixInitialQuery,
                allowCourseSelection = curriculumMatrixAllowSelection,
                onDismiss = onDismissCurriculumMatrixModal
            )
        }
    }

    if (shouldShowGuidedTour) {
        GuidedTourOverlay(
            tabBounds = tabBounds,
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

    if (showReleaseNotesDialog) {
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

    if (onboardingCompleted && !shouldShowGuidedTour) {
        InAppUpdateBanner(
            state = appUpdateState,
            onOpenDetails = { AppUpdateManager.openUpdateDialog() },
            onDismissBanner = { AppUpdateManager.dismissBannerForCurrentRelease(context) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }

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
