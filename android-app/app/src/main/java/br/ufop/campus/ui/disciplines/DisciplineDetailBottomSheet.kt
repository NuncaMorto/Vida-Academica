package br.ufop.campus.ui.disciplines

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import br.ufop.campus.ui.designsystem.SyncDialogSystemBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AbsenceHistoryEntry
import br.ufop.campus.core.ffi.AssessmentItem
import br.ufop.campus.core.ffi.AssessmentWithCourse
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.core.ffi.DisciplineDetail
import br.ufop.campus.core.ffi.SyllabusImportReport
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.core.security.SecurePdfProcessor
import br.ufop.campus.ui.designsystem.rememberAnimatedSheetDismiss
import br.ufop.campus.ui.activities.AssessmentDetailBottomSheet
import br.ufop.campus.ui.components.defaultTodayIsoDate
import br.ufop.campus.ui.theme.CampusSheetRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusRepository
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NOTES_AUTOSAVE_DEBOUNCE_MS = 400L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DisciplineDetailPaneContent(
    detail: DisciplineDetail,
    onDismiss: () -> Unit,
    onSaveNotes: (String) -> Unit,
    modifier: Modifier = Modifier,
    onToggleAssessmentCompleted: ((assessmentId: String, completed: Boolean) -> Unit)? = null,
    onCreateAssessment: ((title: String, kind: String, dueDate: String, dueTime: String) -> Unit)? = null,
    onDeleteAssessment: ((assessmentId: String) -> Unit)? = null,
    scheduleSlots: List<CourseScheduleSlotItem>? = null,
    absenceHistory: List<AbsenceHistoryEntry>? = null,
    onAddScheduleSlot: ((dayOfWeek: Int, startTime: String, endTime: String, building: String, room: String, shortLocation: String) -> Result<CourseScheduleSlotItem>)? = null,
    onUpdateScheduleSlot: ((slotId: String, dayOfWeek: Int, startTime: String, endTime: String, building: String, room: String, shortLocation: String) -> Result<CourseScheduleSlotItem>)? = null,
    onDeleteScheduleSlot: ((slotId: String) -> Unit)? = null,
    onDeleteCourse: (() -> Unit)? = null,
    onImportSyllabusPdf: ((pdfBytes: ByteArray) -> Result<Int>)? = null,
    onUpdateAbsences: ((totalAbsences: Int) -> Unit)? = null,
    onUpdateCourseDetails: ((name: String, professor: String, departmentId: String, workloadHours: Int) -> Unit)? = null,
    onUpdateAssessment: ((assessmentId: String, courseId: String, title: String, kind: String, dueDate: String, dueTime: String, completed: Boolean) -> Unit)? = null,
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null
) {
    DisciplineDetailBottomSheet(
        detail = detail,
        onDismiss = onDismiss,
        onSaveNotes = onSaveNotes,
        onToggleAssessmentCompleted = onToggleAssessmentCompleted,
        onCreateAssessment = onCreateAssessment,
        onDeleteAssessment = onDeleteAssessment,
        scheduleSlots = scheduleSlots,
        absenceHistory = absenceHistory,
        onAddScheduleSlot = onAddScheduleSlot,
        onUpdateScheduleSlot = onUpdateScheduleSlot,
        onDeleteScheduleSlot = onDeleteScheduleSlot,
        onDeleteCourse = onDeleteCourse,
        onImportSyllabusPdf = onImportSyllabusPdf,
        onUpdateAbsences = onUpdateAbsences,
        onUpdateCourseDetails = onUpdateCourseDetails,
        onUpdateAssessment = onUpdateAssessment,
        onOpenLocationInMap = onOpenLocationInMap,
        asSidePane = true,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DisciplineDetailBottomSheet(
    detail: DisciplineDetail,
    onDismiss: () -> Unit,
    onSaveNotes: (String) -> Unit,
    onToggleAssessmentCompleted: ((assessmentId: String, completed: Boolean) -> Unit)? = null,
    onCreateAssessment: ((title: String, kind: String, dueDate: String, dueTime: String) -> Unit)? = null,
    onDeleteAssessment: ((assessmentId: String) -> Unit)? = null,
    scheduleSlots: List<CourseScheduleSlotItem>? = null,
    absenceHistory: List<AbsenceHistoryEntry>? = null,
    onAddScheduleSlot: ((dayOfWeek: Int, startTime: String, endTime: String, building: String, room: String, shortLocation: String) -> Result<CourseScheduleSlotItem>)? = null,
    onUpdateScheduleSlot: ((slotId: String, dayOfWeek: Int, startTime: String, endTime: String, building: String, room: String, shortLocation: String) -> Result<CourseScheduleSlotItem>)? = null,
    onDeleteScheduleSlot: ((slotId: String) -> Unit)? = null,
    onDeleteCourse: (() -> Unit)? = null,
    onImportSyllabusPdf: ((pdfBytes: ByteArray) -> Result<Int>)? = null,
    onUpdateAbsences: ((totalAbsences: Int) -> Unit)? = null,
    onUpdateCourseDetails: ((name: String, professor: String, departmentId: String, workloadHours: Int) -> Unit)? = null,
    onUpdateAssessment: ((assessmentId: String, courseId: String, title: String, kind: String, dueDate: String, dueTime: String, completed: Boolean) -> Unit)? = null,
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null,
    asSidePane: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val minTouchTarget = if (a11y.largeTouchTargets) 56.dp else 48.dp
    val secondaryControlHeight = if (a11y.largeTouchTargets) minTouchTarget else 38.dp
    val secondaryChipHeight = if (a11y.largeTouchTargets) minTouchTarget else 36.dp

    // Repositório via CompositionLocal para chamadas sem ViewModel (ex.: aba Atividades)
    val localRepo = LocalCampusRepository.current
    val fallbackVersion by (localRepo?.mutationVersion ?: remember { MutableStateFlow(0L) })
        .collectAsState()
    val effectiveDetail = remember(detail.summary.courseId, fallbackVersion, detail, localRepo) {
        localRepo?.let { repo ->
            runCatching { repo.getDisciplineDetail(detail.summary.courseId) }.getOrNull()
        } ?: detail
    }
    val effectiveSummary = effectiveDetail.summary
    val accentColor = remember(effectiveSummary.colorHex) { parseHexColor(effectiveSummary.colorHex) }
    val accessibleAccent = remember(accentColor, isDark) {
        accessibleTextColor(accentColor, isDark)
    }
    var notesDraft by remember(detail.summary.courseId) {
        mutableStateOf(effectiveDetail.notes)
    }
    var lastPersistedNotes by remember(detail.summary.courseId) {
        mutableStateOf(effectiveDetail.notes)
    }
    var savedConfirmation by remember(detail.summary.courseId) {
        mutableStateOf(false)
    }

    LaunchedEffect(effectiveDetail.notes) {
        if (notesDraft == lastPersistedNotes && effectiveDetail.notes != lastPersistedNotes) {
            notesDraft = effectiveDetail.notes
            lastPersistedNotes = effectiveDetail.notes
        }
    }

    val latestNotesDraft by rememberUpdatedState(notesDraft)
    val latestLastPersistedNotes by rememberUpdatedState(lastPersistedNotes)
    val latestOnSaveNotes by rememberUpdatedState(onSaveNotes)

    fun flushNotes(targetNotes: String = notesDraft, showConfirmation: Boolean = false) {
        if (targetNotes != lastPersistedNotes) {
            lastPersistedNotes = targetNotes
            onSaveNotes(targetNotes)
        }
        if (showConfirmation) {
            savedConfirmation = true
        }
    }

    LaunchedEffect(detail.summary.courseId, notesDraft) {
        if (notesDraft == lastPersistedNotes) return@LaunchedEffect
        delay(NOTES_AUTOSAVE_DEBOUNCE_MS)
        flushNotes(notesDraft, showConfirmation = false)
    }

    DisposableEffect(detail.summary.courseId) {
        onDispose {
            val pending = latestNotesDraft
            if (pending != latestLastPersistedNotes) {
                latestOnSaveNotes(pending)
            }
        }
    }

    val dismissWithNotesFlush: () -> Unit = {
        flushNotes(notesDraft, showConfirmation = false)
        onDismiss()
    }
    val animatedDismiss = rememberAnimatedSheetDismiss(
        sheetState = sheetState,
        reduceMotion = a11y.reduceMotion,
        onDismiss = dismissWithNotesFlush
    )

    val resolvedScheduleSlots = scheduleSlots ?: remember(detail.summary.courseId, fallbackVersion, localRepo) {
        localRepo?.listCourseSlots(detail.summary.courseId).orEmpty()
    }
    val resolvedAbsenceHistory = absenceHistory ?: remember(detail.summary.courseId, fallbackVersion, localRepo) {
        localRepo?.listAbsenceHistory(detail.summary.courseId).orEmpty()
    }
    val resolvedAssessments = effectiveDetail.assessments

    // Acordeões auto-fechantes (SEMPRE iniciam fechados ao abrir o sheet; nunca usar rememberSaveable!)
    var historyExpanded by remember(detail.summary.courseId) { mutableStateOf(false) }
    var slotsExpanded by remember(detail.summary.courseId) { mutableStateOf(false) }
    var assessmentsExpanded by remember(detail.summary.courseId) { mutableStateOf(false) }
    var notesExpanded by remember(detail.summary.courseId) { mutableStateOf(false) }

    var selectedAssessmentForDetailId by remember(detail.summary.courseId) { mutableStateOf<String?>(null) }

    var showEditCourseDialog by remember(detail.summary.courseId) { mutableStateOf(false) }
    var editCourseName by remember(detail.summary.courseId) { mutableStateOf(effectiveSummary.name) }
    var editCourseProfessor by remember(detail.summary.courseId) { mutableStateOf(effectiveDetail.professor) }
    var editCourseWorkloadText by remember(detail.summary.courseId) {
        mutableStateOf(effectiveSummary.workloadHours.toString())
    }

    var showEditAbsencesDialog by remember(detail.summary.courseId) { mutableStateOf(false) }
    var absencesInputDraft by remember(detail.summary.courseId) {
        mutableStateOf(effectiveSummary.currentAbsences.toString())
    }

    val handleUpdateAbsences: (Int) -> Unit = { newCount ->
        val clamped = newCount.coerceAtLeast(0)
        if (onUpdateAbsences != null) {
            onUpdateAbsences(clamped)
        } else {
            localRepo?.updateCourseAbsences(detail.summary.courseId, clamped)
        }
    }

    var isImportingSyllabus by remember(detail.summary.courseId) { mutableStateOf(false) }
    var syllabusFeedbackMessage by remember(detail.summary.courseId) { mutableStateOf<String?>(null) }
    var syllabusFeedbackTone by remember(detail.summary.courseId) { mutableStateOf(SyllabusFeedbackTone.SUCCESS) }

    val syllabusPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null || isImportingSyllabus) return@rememberLauncherForActivityResult
        isImportingSyllabus = true
        syllabusFeedbackMessage = null
        val targetCourseId = detail.summary.courseId
        val targetCourseName = effectiveSummary.name
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    try {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                            SecurePdfProcessor.readPdfStreamBounded(stream)
                        } ?: throw IllegalArgumentException("Não foi possível ler o arquivo PDF selecionado.")
                        SecurePdfProcessor.withZeroedPdfBytes(bytes) { safeBytes ->
                            when {
                                localRepo != null -> localRepo.importCourseSyllabusDetailedPdf(
                                    targetCourseId,
                                    safeBytes
                                )
                                onImportSyllabusPdf != null -> {
                                    val imported = onImportSyllabusPdf(safeBytes).getOrThrow()
                                    SyllabusImportReport(
                                        importedCount = imported,
                                        matchedCourse = true,
                                        hasGradeDistribution = imported > 0,
                                        hasAssessmentDates = imported > 0
                                    )
                                }
                                else -> throw IllegalStateException("Repositório indisponível.")
                            }
                        }
                    } finally {
                        runCatching { SecurePdfProcessor.purgeResidualPdfFiles(context) }
                    }
                }
            }
            isImportingSyllabus = false
            result.onSuccess { report ->
                val (tone, msg) = formatSyllabusImportFeedback(report, targetCourseName)
                syllabusFeedbackTone = tone
                syllabusFeedbackMessage = msg
            }.onFailure { err ->
                syllabusFeedbackTone = SyllabusFeedbackTone.ERROR
                syllabusFeedbackMessage = err.message
                    ?: "Não foi possível importar o Plano de Ensino (PDF)."
            }
        }
    }

    var showAddSlotForm by remember(detail.summary.courseId) { mutableStateOf(false) }
    var slotDraft by remember(detail.summary.courseId) { mutableStateOf(ScheduleSlotDraft(room = "")) }
    var slotErrorMessage by remember(detail.summary.courseId) { mutableStateOf<String?>(null) }

    var editingSlotId by remember(detail.summary.courseId) { mutableStateOf<String?>(null) }
    var editSlotDraft by remember(detail.summary.courseId) { mutableStateOf(ScheduleSlotDraft(room = "")) }
    var editSlotErrorMessage by remember(detail.summary.courseId) { mutableStateOf<String?>(null) }

    var confirmDeleteCourse by remember(detail.summary.courseId) { mutableStateOf(false) }

    var showAddForm by remember(detail.summary.courseId) { mutableStateOf(false) }
    var newTitle by remember(detail.summary.courseId) { mutableStateOf("") }
    var newKind by remember(detail.summary.courseId) { mutableStateOf("Trabalho") }
    var newDateText by remember(detail.summary.courseId) { mutableStateOf(defaultTodayIsoDate()) }
    var newTimeText by remember(detail.summary.courseId) { mutableStateOf("") }

    val handleAddScheduleSlot: () -> Unit = {
        val cleanBuilding = slotDraft.building.trim().ifBlank { "ICEB (III)" }
        val cleanRoom = slotDraft.room.trim()
        val cleanShort = buildShortLocationPreview(cleanBuilding, cleanRoom)
        val daysToSave = slotDraft.effectiveDays
        val blocksToSave = slotDraft.allTimeBlocks
        var firstError: String? = null

        for (day in daysToSave) {
            for (block in blocksToSave) {
                val cleanStart = block.startTime.trim().ifBlank { "08:00" }
                val cleanEnd = block.endTime.trim().ifBlank { "09:40" }
                val result = if (onAddScheduleSlot != null) {
                    onAddScheduleSlot(
                        day,
                        cleanStart,
                        cleanEnd,
                        cleanBuilding,
                        cleanRoom,
                        cleanShort
                    )
                } else {
                    runCatching {
                        val repo = localRepo
                            ?: throw IllegalStateException("Repositório indisponível.")
                        repo.addScheduleSlot(
                            courseId = detail.summary.courseId,
                            dayOfWeek = day,
                            startTime = cleanStart,
                            endTime = cleanEnd,
                            building = cleanBuilding,
                            room = cleanRoom,
                            shortLocation = cleanShort
                        )
                    }
                }
                result.onFailure { throwable ->
                    if (firstError == null) {
                        firstError = throwable.message ?: "Conflito de horário ao adicionar aula."
                    }
                }
            }
        }

        if (firstError == null) {
            slotErrorMessage = null
            showAddSlotForm = false
        } else {
            slotErrorMessage = firstError
        }
    }

    val handleUpdateScheduleSlot: (CourseScheduleSlotItem) -> Unit = { originalSlot ->
        val cleanBuilding = editSlotDraft.building.trim().ifBlank { originalSlot.building }
        val cleanRoom = editSlotDraft.room.trim()
        val cleanShort = buildShortLocationPreview(cleanBuilding, cleanRoom)
        val daysToSave = editSlotDraft.effectiveDays
        val blocksToSave = editSlotDraft.allTimeBlocks
        val primaryDay = daysToSave.first()
        val primaryBlock = blocksToSave.first()
        val primaryStart = primaryBlock.startTime.trim().ifBlank { originalSlot.startTime }
        val primaryEnd = primaryBlock.endTime.trim().ifBlank { originalSlot.endTime }

        val primaryResult = if (onUpdateScheduleSlot != null) {
            onUpdateScheduleSlot(
                originalSlot.slotId,
                primaryDay,
                primaryStart,
                primaryEnd,
                cleanBuilding,
                cleanRoom,
                cleanShort
            )
        } else {
            runCatching {
                val repo = localRepo
                    ?: throw IllegalStateException("Repositório indisponível.")
                repo.updateScheduleSlot(
                    slotId = originalSlot.slotId,
                    dayOfWeek = primaryDay,
                    startTime = primaryStart,
                    endTime = primaryEnd,
                    building = cleanBuilding,
                    room = cleanRoom,
                    shortLocation = cleanShort
                )
            }
        }

        var firstError: String? = primaryResult.exceptionOrNull()?.message
            ?: if (primaryResult.isFailure) "Conflito de horário ao atualizar aula." else null

        if (primaryResult.isSuccess) {
            for (day in daysToSave) {
                for ((blockIdx, block) in blocksToSave.withIndex()) {
                    if (day == primaryDay && blockIdx == 0) continue
                    val cleanStart = block.startTime.trim().ifBlank { primaryStart }
                    val cleanEnd = block.endTime.trim().ifBlank { primaryEnd }
                    val extraResult = if (onAddScheduleSlot != null) {
                        onAddScheduleSlot(
                            day,
                            cleanStart,
                            cleanEnd,
                            cleanBuilding,
                            cleanRoom,
                            cleanShort
                        )
                    } else {
                        runCatching {
                            val repo = localRepo
                                ?: throw IllegalStateException("Repositório indisponível.")
                            repo.addScheduleSlot(
                                courseId = detail.summary.courseId,
                                dayOfWeek = day,
                                startTime = cleanStart,
                                endTime = cleanEnd,
                                building = cleanBuilding,
                                room = cleanRoom,
                                shortLocation = cleanShort
                            )
                        }
                    }
                    extraResult.onFailure { throwable ->
                        if (firstError == null) {
                            firstError = throwable.message ?: "Conflito de horário ao adicionar bloco extra."
                        }
                    }
                }
            }
        }

        if (firstError == null) {
            editSlotErrorMessage = null
            editingSlotId = null
        } else {
            editSlotErrorMessage = firstError
        }
    }

    val handleDeleteScheduleSlot: (String) -> Unit = { slotId ->
        if (editingSlotId == slotId) {
            editingSlotId = null
            editSlotErrorMessage = null
        }
        if (onDeleteScheduleSlot != null) {
            onDeleteScheduleSlot(slotId)
        } else {
            localRepo?.deleteScheduleSlot(slotId)
        }
    }

    val handleDeleteCourse: () -> Unit = {
        if (onDeleteCourse != null) {
            onDeleteCourse()
        } else {
            localRepo?.deleteCourse(detail.summary.courseId)
        }
        confirmDeleteCourse = false
        onDismiss()
    }

    val handleToggleCompleted: (AssessmentItem) -> Unit = { item ->
        val targetCompleted = !item.completed
        if (onToggleAssessmentCompleted != null) {
            onToggleAssessmentCompleted(item.id, targetCompleted)
        } else {
            runCatching {
                localRepo?.toggleAssessmentCompleted(
                    assessmentId = item.id,
                    completed = targetCompleted
                )
            }
        }
    }

    val handleCreateAssessment: () -> Unit = {
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isNotEmpty()) {
            val formattedDueDate = normalizeAssessmentDateInput(newDateText)
            val formattedDueTime = newTimeText.trim().ifBlank { "18:00" }
            if (onCreateAssessment != null) {
                onCreateAssessment(cleanTitle, newKind, formattedDueDate, formattedDueTime)
            } else {
                runCatching {
                    localRepo?.createAssessment(
                        courseId = detail.summary.courseId,
                        title = cleanTitle,
                        kind = newKind,
                        dueDate = formattedDueDate,
                        dueTime = formattedDueTime
                    )
                }
            }
            newTitle = ""
            newKind = "Trabalho"
            newDateText = defaultTodayIsoDate()
            newTimeText = ""
            showAddForm = false
        }
    }

    val handleDeleteAssessment: (AssessmentItem) -> Unit = { item ->
        if (onDeleteAssessment != null) {
            onDeleteAssessment(item.id)
        } else {
            localRepo?.deleteAssessment(item.id)
        }
    }

    val detailBody: @Composable () -> Unit = {
        DisciplineDetailBodyContent(
            detail = effectiveDetail,
            scheduleSlots = resolvedScheduleSlots,
            absenceHistory = resolvedAbsenceHistory,
            assessments = resolvedAssessments,
            asSidePane = asSidePane,
            isDark = isDark,
            reduceMotion = a11y.reduceMotion,
            largeTouchTargets = a11y.largeTouchTargets,
            minTouchTarget = minTouchTarget,
            secondaryControlHeight = secondaryControlHeight,
            secondaryChipHeight = secondaryChipHeight,
            accentColor = accentColor,
            accessibleAccent = accessibleAccent,
            notesDraft = notesDraft,
            hasUnsavedNotesChanges = notesDraft != lastPersistedNotes,
            savedConfirmation = savedConfirmation,
            historyExpanded = historyExpanded,
            slotsExpanded = slotsExpanded,
            assessmentsExpanded = assessmentsExpanded,
            notesExpanded = notesExpanded,
            showEditCourseDialog = showEditCourseDialog,
            editCourseName = editCourseName,
            editCourseProfessor = editCourseProfessor,
            editCourseWorkloadText = editCourseWorkloadText,
            showEditAbsencesDialog = showEditAbsencesDialog,
            absencesInputDraft = absencesInputDraft,
            showAddSlotForm = showAddSlotForm,
            slotDraft = slotDraft,
            slotErrorMessage = slotErrorMessage,
            editingSlotId = editingSlotId,
            editSlotDraft = editSlotDraft,
            editSlotErrorMessage = editSlotErrorMessage,
            showAddForm = showAddForm,
            newTitle = newTitle,
            newKind = newKind,
            newDateText = newDateText,
            newTimeText = newTimeText,
            isImportingSyllabus = isImportingSyllabus,
            syllabusFeedbackMessage = syllabusFeedbackMessage,
            syllabusFeedbackTone = syllabusFeedbackTone,
            confirmDeleteCourse = confirmDeleteCourse,
            onDismiss = if (asSidePane) dismissWithNotesFlush else animatedDismiss,
            onOpenLocationInMap = onOpenLocationInMap,
            onOpenEditCourseDialog = {
                editCourseName = effectiveSummary.name
                editCourseProfessor = effectiveDetail.professor
                editCourseWorkloadText = effectiveSummary.workloadHours.toString()
                showEditCourseDialog = true
            },
            onEditCourseNameChange = { editCourseName = it },
            onEditCourseProfessorChange = { editCourseProfessor = it },
            onEditCourseWorkloadChange = { editCourseWorkloadText = it },
            onDismissEditCourseDialog = { showEditCourseDialog = false },
            onSaveCourseDetails = { cleanName, cleanProf, targetHours ->
                if (onUpdateCourseDetails != null) {
                    onUpdateCourseDetails(
                        cleanName,
                        cleanProf,
                        effectiveSummary.departmentId,
                        targetHours
                    )
                } else {
                    localRepo?.updateCourse(
                        courseId = effectiveSummary.courseId,
                        name = cleanName,
                        professor = cleanProf,
                        departmentId = effectiveSummary.departmentId,
                        workloadHours = targetHours
                    )
                }
                showEditCourseDialog = false
            },
            onOpenEditAbsencesDialog = {
                absencesInputDraft = effectiveSummary.currentAbsences.toString()
                showEditAbsencesDialog = true
            },
            onAbsencesDraftChange = { absencesInputDraft = it },
            onDismissEditAbsencesDialog = { showEditAbsencesDialog = false },
            onUpdateAbsences = handleUpdateAbsences,
            onToggleHistoryExpanded = { historyExpanded = !historyExpanded },
            onToggleSlotsExpanded = { slotsExpanded = !slotsExpanded },
            onToggleAddSlotForm = {
                showAddSlotForm = !showAddSlotForm
                slotErrorMessage = null
                if (showAddSlotForm) {
                    slotDraft = ScheduleSlotDraft(room = "")
                    editingSlotId = null
                    editSlotErrorMessage = null
                }
            },
            onSlotDraftChange = { updated ->
                slotDraft = updated
                slotErrorMessage = null
            },
            onCancelAddSlot = {
                showAddSlotForm = false
                slotErrorMessage = null
            },
            onSaveAddSlot = handleAddScheduleSlot,
            onToggleEditSlot = { slot ->
                if (editingSlotId == slot.slotId) {
                    editingSlotId = null
                    editSlotErrorMessage = null
                } else {
                    editingSlotId = slot.slotId
                    editSlotDraft = ScheduleSlotDraft(
                        dayOfWeek = slot.dayOfWeek,
                        startTime = slot.startTime,
                        endTime = slot.endTime,
                        building = slot.building,
                        room = slot.room
                    )
                    editSlotErrorMessage = null
                    showAddSlotForm = false
                }
            },
            onEditSlotDraftChange = { updated ->
                editSlotDraft = updated
                editSlotErrorMessage = null
            },
            onCancelEditSlot = {
                editingSlotId = null
                editSlotErrorMessage = null
            },
            onSaveEditSlot = handleUpdateScheduleSlot,
            onDeleteSlot = handleDeleteScheduleSlot,
            onToggleAssessmentsExpanded = { assessmentsExpanded = !assessmentsExpanded },
            onToggleAddAssessmentForm = { showAddForm = !showAddForm },
            onLaunchSyllabusPdf = {
                if (!isImportingSyllabus) {
                    syllabusFeedbackMessage = null
                    syllabusPdfLauncher.launch(arrayOf("application/pdf"))
                }
            },
            onDismissSyllabusFeedback = { syllabusFeedbackMessage = null },
            onNewTitleChange = { newTitle = it },
            onNewKindChange = { newKind = it },
            onNewDateChange = { newDateText = it },
            onNewTimeChange = { newTimeText = it },
            onCancelAddAssessment = { showAddForm = false },
            onSaveAssessment = handleCreateAssessment,
            onToggleAssessmentCompleted = handleToggleCompleted,
            onSelectAssessment = { selectedAssessmentForDetailId = it },
            onToggleNotesExpanded = { notesExpanded = !notesExpanded },
            onSaveNotesClick = {
                val trimmed = notesDraft.trim()
                notesDraft = trimmed
                flushNotes(trimmed, showConfirmation = true)
            },
            onNotesChange = {
                notesDraft = it
                savedConfirmation = false
            },
            onRequestDeleteCourse = { confirmDeleteCourse = true },
            onCancelDeleteCourse = { confirmDeleteCourse = false },
            onConfirmDeleteCourse = handleDeleteCourse
        )
    }

    if (asSidePane) {
        Surface(
            modifier = modifier.fillMaxHeight(),
            shape = RoundedCornerShape(topStart = CampusSheetRadius, bottomStart = CampusSheetRadius),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            border = campusCardBorder()
        ) {
            detailBody()
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = dismissWithNotesFlush,
            sheetState = sheetState,
            modifier = Modifier.statusBarsPadding(),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = CampusSheetRadius, topEnd = CampusSheetRadius)
        ) {
            SyncDialogSystemBars()
            detailBody()
        }
    }

    val selectedAssessmentItem = remember(selectedAssessmentForDetailId, resolvedAssessments) {
        selectedAssessmentForDetailId?.let { targetId ->
            resolvedAssessments.find { it.id == targetId }
        }
    }
    if (selectedAssessmentItem != null) {
        val semesterDisciplines = remember(effectiveDetail.semester, fallbackVersion, localRepo) {
            localRepo?.listDisciplines(effectiveDetail.semester, null).orEmpty()
        }
        val assessmentEntry = AssessmentWithCourse(
            assessment = selectedAssessmentItem,
            courseName = effectiveSummary.name,
            departmentName = effectiveSummary.departmentName,
            colorHex = effectiveSummary.colorHex
        )
        AssessmentDetailBottomSheet(
            entry = assessmentEntry,
            disciplines = semesterDisciplines,
            onDismiss = { selectedAssessmentForDetailId = null },
            onToggleCompleted = { completed ->
                if (onToggleAssessmentCompleted != null) {
                    onToggleAssessmentCompleted(selectedAssessmentItem.id, completed)
                } else {
                    runCatching {
                        localRepo?.toggleAssessmentCompleted(selectedAssessmentItem.id, completed)
                    }
                }
            },
            onSaveEdit = { targetCourseId, title, kind, dueDate, dueTime, completed ->
                if (onUpdateAssessment != null) {
                    onUpdateAssessment(
                        selectedAssessmentItem.id,
                        targetCourseId,
                        title,
                        kind,
                        dueDate,
                        dueTime,
                        completed
                    )
                } else {
                    localRepo?.updateAssessment(
                        assessmentId = selectedAssessmentItem.id,
                        courseId = targetCourseId,
                        title = title,
                        kind = kind,
                        dueDate = dueDate,
                        dueTime = dueTime,
                        completed = completed
                    )
                }
                if (targetCourseId != effectiveSummary.courseId) {
                    selectedAssessmentForDetailId = null
                }
            },
            onDelete = {
                val targetId = selectedAssessmentItem.id
                selectedAssessmentForDetailId = null
                handleDeleteAssessment(selectedAssessmentItem.copy(id = targetId))
            },
            onOpenDiscipline = null
        )
    }
}

private fun formatSyllabusImportFeedback(
    report: SyllabusImportReport,
    courseName: String
): Pair<SyllabusFeedbackTone, String> {
    val importedPhrase = if (report.importedCount == 1) {
        "1 avaliação adicionada"
    } else {
        "${report.importedCount} avaliações adicionadas"
    }
    if (!report.matchedCourse) {
        val message = report.errorMessage
            ?: "Este PDF parece ser de outra disciplina e não de $courseName. Nenhuma alteração foi feita."
        return SyllabusFeedbackTone.ERROR to message
    }
    if (!report.warningMessage.isNullOrBlank()) {
        val prefix = buildList {
            if (report.importedCount > 0) {
                add("$importedPhrase.")
            }
            if (report.extractedProfessor.isNotBlank()) {
                add("Docente: ${report.extractedProfessor}.")
            }
        }.joinToString(" ")
        val message = if (prefix.isNotEmpty()) "$prefix ${report.warningMessage}" else report.warningMessage
        return SyllabusFeedbackTone.WARNING to message
    }
    val profSuffix = if (report.extractedProfessor.isNotBlank()) {
        " Docente: ${report.extractedProfessor}."
    } else {
        ""
    }
    val message = if (report.importedCount > 0) {
        "Plano de Ensino importado! $importedPhrase em $courseName.$profSuffix"
    } else {
        "Plano de Ensino verificado para $courseName (nenhuma nova data pendente).$profSuffix"
    }
    return SyllabusFeedbackTone.SUCCESS to message
}
