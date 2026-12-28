package br.ufop.campus.ui.disciplines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AbsenceHistoryEntry
import br.ufop.campus.core.ffi.AssessmentItem
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.core.ffi.DisciplineDetail
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.accessibleTextColor

@Composable
internal fun DisciplineDetailBodyContent(
    detail: DisciplineDetail,
    scheduleSlots: List<CourseScheduleSlotItem>,
    absenceHistory: List<AbsenceHistoryEntry>,
    assessments: List<AssessmentItem>,
    asSidePane: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    largeTouchTargets: Boolean,
    minTouchTarget: Dp,
    secondaryControlHeight: Dp,
    secondaryChipHeight: Dp,
    accentColor: Color,
    accessibleAccent: Color,
    notesDraft: String,
    hasUnsavedNotesChanges: Boolean,
    savedConfirmation: Boolean,
    historyExpanded: Boolean,
    slotsExpanded: Boolean,
    assessmentsExpanded: Boolean,
    notesExpanded: Boolean,
    showEditCourseDialog: Boolean,
    editCourseName: String,
    editCourseProfessor: String,
    editCourseWorkloadText: String,
    showEditAbsencesDialog: Boolean,
    absencesInputDraft: String,
    showAddSlotForm: Boolean,
    slotDraft: ScheduleSlotDraft,
    slotErrorMessage: String?,
    editingSlotId: String?,
    editSlotDraft: ScheduleSlotDraft,
    editSlotErrorMessage: String?,
    showAddForm: Boolean,
    newTitle: String,
    newKind: String,
    newDateText: String,
    newTimeText: String,
    isImportingSyllabus: Boolean,
    syllabusFeedbackMessage: String?,
    syllabusFeedbackTone: SyllabusFeedbackTone,
    confirmDeleteCourse: Boolean,
    onDismiss: () -> Unit,
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)?,
    onOpenEditCourseDialog: () -> Unit,
    onEditCourseNameChange: (String) -> Unit,
    onEditCourseProfessorChange: (String) -> Unit,
    onEditCourseWorkloadChange: (String) -> Unit,
    onDismissEditCourseDialog: () -> Unit,
    onSaveCourseDetails: (name: String, professor: String, workloadHours: Int) -> Unit,
    onOpenEditAbsencesDialog: () -> Unit,
    onAbsencesDraftChange: (String) -> Unit,
    onDismissEditAbsencesDialog: () -> Unit,
    onUpdateAbsences: (Int) -> Unit,
    onToggleHistoryExpanded: () -> Unit,
    onToggleSlotsExpanded: () -> Unit,
    onToggleAddSlotForm: () -> Unit,
    onSlotDraftChange: (ScheduleSlotDraft) -> Unit,
    onCancelAddSlot: () -> Unit,
    onSaveAddSlot: () -> Unit,
    onToggleEditSlot: (CourseScheduleSlotItem) -> Unit,
    onEditSlotDraftChange: (ScheduleSlotDraft) -> Unit,
    onCancelEditSlot: () -> Unit,
    onSaveEditSlot: (CourseScheduleSlotItem) -> Unit,
    onDeleteSlot: (String) -> Unit,
    onToggleAssessmentsExpanded: () -> Unit,
    onToggleAddAssessmentForm: () -> Unit,
    onLaunchSyllabusPdf: () -> Unit,
    onDismissSyllabusFeedback: () -> Unit,
    onNewTitleChange: (String) -> Unit,
    onNewKindChange: (String) -> Unit,
    onNewDateChange: (String) -> Unit,
    onNewTimeChange: (String) -> Unit,
    onCancelAddAssessment: () -> Unit,
    onSaveAssessment: () -> Unit,
    onToggleAssessmentCompleted: (AssessmentItem) -> Unit,
    onSelectAssessment: (String) -> Unit,
    onToggleNotesExpanded: () -> Unit,
    onSaveNotesClick: () -> Unit,
    onNotesChange: (String) -> Unit,
    onRequestDeleteCourse: () -> Unit,
    onCancelDeleteCourse: () -> Unit,
    onConfirmDeleteCourse: () -> Unit
) {
    val summary = detail.summary
    val courseCode = detail.code.ifBlank { summary.code }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = if (asSidePane) 18.dp else 6.dp)
            .navigationBarsPadding()
            .padding(bottom = 44.dp)
    ) {
        DisciplineDetailHeaderSection(
            detail = detail,
            courseCode = courseCode,
            accentColor = accentColor,
            accessibleAccent = accessibleAccent,
            largeTouchTargets = largeTouchTargets,
            minTouchTarget = minTouchTarget,
            onDismiss = onDismiss
        )

        Spacer(modifier = Modifier.height(16.dp))

        DisciplineDetailInfoCard(
            detail = detail,
            courseCode = courseCode,
            scheduleSlots = scheduleSlots,
            accentColor = accentColor,
            accessibleAccent = accessibleAccent,
            largeTouchTargets = largeTouchTargets,
            minTouchTarget = minTouchTarget,
            secondaryChipHeight = secondaryChipHeight,
            onEditCourseClick = onOpenEditCourseDialog,
            onDismiss = onDismiss,
            onOpenLocationInMap = onOpenLocationInMap
        )

        if (showEditCourseDialog) {
            val parsedWorkload = editCourseWorkloadText.toIntOrNull()?.coerceIn(15, 360)
            DisciplineEditCourseDialog(
                name = editCourseName,
                professor = editCourseProfessor,
                workloadText = editCourseWorkloadText,
                parsedWorkload = parsedWorkload,
                accentColor = accentColor,
                accessibleAccent = accessibleAccent,
                chipMinHeight = secondaryChipHeight,
                minTouchTarget = minTouchTarget,
                onNameChange = onEditCourseNameChange,
                onProfessorChange = onEditCourseProfessorChange,
                onWorkloadTextChange = onEditCourseWorkloadChange,
                onDismiss = onDismissEditCourseDialog,
                onSave = {
                    val cleanName = editCourseName.trim().ifBlank { summary.name }
                    val cleanProf = editCourseProfessor.trim()
                    val targetHours = parsedWorkload ?: summary.workloadHours
                    onSaveCourseDetails(cleanName, cleanProf, targetHours)
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        DisciplineDetailAbsenceCard(
            currentAbsences = summary.currentAbsences,
            maxAbsences = summary.maxAbsences,
            workloadHours = summary.workloadHours,
            isDark = isDark,
            accessibleAccent = accessibleAccent,
            largeTouchTargets = largeTouchTargets,
            minTouchTarget = minTouchTarget,
            onOpenEditAbsences = onOpenEditAbsencesDialog,
            onUpdateAbsences = onUpdateAbsences
        )

        if (showEditAbsencesDialog) {
            DisciplineEditAbsencesDialog(
                courseName = summary.name,
                currentAbsences = summary.currentAbsences,
                maxAbsences = summary.maxAbsences,
                absencesInputDraft = absencesInputDraft,
                accentColor = accentColor,
                accessibleAccent = accessibleAccent,
                minTouchTarget = minTouchTarget,
                onDraftChange = onAbsencesDraftChange,
                onDismiss = onDismissEditAbsencesDialog,
                onApply = { nextTotal ->
                    onUpdateAbsences(nextTotal)
                    onDismissEditAbsencesDialog()
                }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        val totalAbsenceWeight = absenceHistory.sumOf { it.classWeight }
        val historySummaryText = if (absenceHistory.isEmpty()) {
            "0 reg."
        } else {
            "${absenceHistory.size} (${totalAbsenceWeight}f)"
        }
        val slotsSummaryPill = "${scheduleSlots.size}"
        val completedAssessmentsCount = assessments.count { it.completed }
        val assessmentsSummaryPill = "$completedAssessmentsCount/${assessments.size}"
        val notesSummaryPill = when {
            hasUnsavedNotesChanges -> "Editando"
            notesDraft.isBlank() -> "Sem notas"
            else -> "Salva"
        }

        DisciplineGroupedSectionContainer {
            DisciplineAbsenceHistoryAccordion(
                absenceHistory = absenceHistory,
                historySummaryText = historySummaryText,
                accentColor = accentColor,
                accessibleAccent = accessibleAccent,
                isDark = isDark,
                expanded = historyExpanded,
                reduceMotion = reduceMotion,
                minTouchTarget = minTouchTarget,
                onToggle = onToggleHistoryExpanded
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                thickness = 1.dp
            )

            DisciplineScheduleSlotsAccordion(
                courseName = summary.name,
                scheduleSlots = scheduleSlots,
                slotsSummaryPill = slotsSummaryPill,
                accentColor = accentColor,
                accessibleAccent = accessibleAccent,
                expanded = slotsExpanded,
                reduceMotion = reduceMotion,
                minTouchTarget = minTouchTarget,
                secondaryControlHeight = secondaryControlHeight,
                secondaryChipHeight = secondaryChipHeight,
                showAddSlotForm = showAddSlotForm,
                slotDraft = slotDraft,
                slotErrorMessage = slotErrorMessage,
                editingSlotId = editingSlotId,
                editSlotDraft = editSlotDraft,
                editSlotErrorMessage = editSlotErrorMessage,
                onToggleExpanded = onToggleSlotsExpanded,
                onToggleAddSlotForm = onToggleAddSlotForm,
                onSlotDraftChange = onSlotDraftChange,
                onCancelAddSlot = onCancelAddSlot,
                onSaveAddSlot = onSaveAddSlot,
                onToggleEditSlot = onToggleEditSlot,
                onEditSlotDraftChange = onEditSlotDraftChange,
                onCancelEditSlot = onCancelEditSlot,
                onSaveEditSlot = onSaveEditSlot,
                onDeleteSlot = onDeleteSlot
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                thickness = 1.dp
            )

            DisciplineAssessmentsAccordion(
                courseName = summary.name,
                assessments = assessments,
                completedCount = completedAssessmentsCount,
                assessmentsSummaryPill = assessmentsSummaryPill,
                accentColor = accentColor,
                accessibleAccent = accessibleAccent,
                isDark = isDark,
                expanded = assessmentsExpanded,
                reduceMotion = reduceMotion,
                minTouchTarget = minTouchTarget,
                secondaryControlHeight = secondaryControlHeight,
                secondaryChipHeight = secondaryChipHeight,
                showAddForm = showAddForm,
                newTitle = newTitle,
                newKind = newKind,
                newDateText = newDateText,
                newTimeText = newTimeText,
                isImportingSyllabus = isImportingSyllabus,
                syllabusFeedbackMessage = syllabusFeedbackMessage,
                syllabusFeedbackTone = syllabusFeedbackTone,
                onToggleExpanded = onToggleAssessmentsExpanded,
                onToggleAddForm = onToggleAddAssessmentForm,
                onLaunchSyllabusPdf = onLaunchSyllabusPdf,
                onDismissSyllabusFeedback = onDismissSyllabusFeedback,
                onTitleChange = onNewTitleChange,
                onKindChange = onNewKindChange,
                onDateChange = onNewDateChange,
                onTimeChange = onNewTimeChange,
                onCancelAddForm = onCancelAddAssessment,
                onSaveAssessment = onSaveAssessment,
                onToggleAssessmentCompleted = onToggleAssessmentCompleted,
                onSelectAssessment = onSelectAssessment
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                thickness = 1.dp
            )

            DisciplineNotesAccordion(
                notesDraft = notesDraft,
                notesSummaryPill = notesSummaryPill,
                hasUnsavedNotesChanges = hasUnsavedNotesChanges,
                savedConfirmation = savedConfirmation,
                accentColor = accentColor,
                accessibleAccent = accessibleAccent,
                expanded = notesExpanded,
                reduceMotion = reduceMotion,
                minTouchTarget = minTouchTarget,
                secondaryControlHeight = secondaryControlHeight,
                onToggleExpanded = onToggleNotesExpanded,
                onSaveClick = onSaveNotesClick,
                onNotesChange = onNotesChange
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        val accessibleDeleteRed = accessibleTextColor(StatusAbsentRed, isDark)
        DisciplineDeleteCourseSection(
            courseName = summary.name,
            confirmDeleteCourse = confirmDeleteCourse,
            accessibleDeleteRed = accessibleDeleteRed,
            secondaryControlHeight = secondaryControlHeight,
            minTouchTarget = minTouchTarget,
            onRequestConfirm = onRequestDeleteCourse,
            onCancelConfirm = onCancelDeleteCourse,
            onConfirmDelete = onConfirmDeleteCourse
        )

        Spacer(modifier = Modifier.height(18.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Aulas canceladas (${summary.cancelledClasses}) não somam faltas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "As marcações salvas na Agenda atualizam automaticamente este relatório.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
