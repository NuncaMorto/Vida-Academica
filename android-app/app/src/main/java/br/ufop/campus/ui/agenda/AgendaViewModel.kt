package br.ufop.campus.ui.agenda

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import br.ufop.campus.core.agenda.AcademicTermStatus
import br.ufop.campus.core.agenda.computeNextSemesterLabel
import br.ufop.campus.core.agenda.resolveAcademicTermStatus
import br.ufop.campus.core.ffi.AcademicCalendarEvent
import br.ufop.campus.core.ffi.AgendaDayOverview
import br.ufop.campus.core.ffi.AgendaTimelineItem
import br.ufop.campus.core.ffi.AssessmentWithCourse
import br.ufop.campus.core.ffi.AttendanceStatus
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.ClassCheckInDetail
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.core.ffi.DayActivityIndicator
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.ffi.TimelineItemKind
import br.ufop.campus.core.ffi.UfopCampusInfo
import br.ufop.campus.core.ffi.formatAcademicAssessmentTitle
import br.ufop.campus.ui.activities.parseAssessmentDueDateOrNull
import br.ufop.campus.ui.components.formatIsoToBrDate
import br.ufop.campus.ui.components.isEndTimeAfterStart
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale

data class NextClassPreview(
    val courseName: String,
    val isoDate: String,
    val dayLabel: String,
    val startTime: String,
    val endTime: String,
    val location: String,
    val isHappeningNow: Boolean,
    val isToday: Boolean,
    val slotId: String? = null
)

data class UrgentDeadlineItem(
    val id: String,
    val title: String,
    val courseName: String,
    val dueDateIso: String,
    val dueTime: String,
    val isDueToday: Boolean
)

/**
 * Filtra avaliações pendentes com entrega exclusivamente para hoje ou amanhã,
 * excluindo itens concluídos, passados ou distantes.
 */
fun filterUrgentDeadlines(
    assessments: List<AssessmentWithCourse>,
    today: LocalDate = LocalDate.now()
): List<UrgentDeadlineItem> {
    val tomorrow = today.plusDays(1)
    return assessments.mapNotNull { entry ->
        if (entry.assessment.completed) return@mapNotNull null
        val dueDate = parseAssessmentDueDateOrNull(entry.assessment.dueDate) ?: return@mapNotNull null
        if (dueDate != today && dueDate != tomorrow) return@mapNotNull null
        UrgentDeadlineItem(
            id = entry.assessment.id,
            title = formatAcademicAssessmentTitle(entry.assessment.title),
            courseName = entry.courseName,
            dueDateIso = dueDate.toString(),
            dueTime = entry.assessment.dueTime,
            isDueToday = dueDate == today
        )
    }.sortedWith(compareBy<UrgentDeadlineItem>({ !it.isDueToday }, { it.dueTime }, { it.title }))
}

data class AgendaUiState(
    val selectedIsoDate: String,
    val dayOverview: AgendaDayOverview,
    val activeCampus: UfopCampusInfo,
    val studentProfile: StudentProfile,
    val hasCoursesInSemester: Boolean = false,
    val nextClassPreview: NextClassPreview? = null,
    val academicTermStatus: AcademicTermStatus? = null,
    val semesterRangeNotice: String? = null,
    val actionErrorMessage: String? = null,
    val isMonthCalendarExpanded: Boolean = false,
    val displayedYearMonth: YearMonth,
    val semesterMonths: List<YearMonth> = emptyList(),
    val monthIndicators: Map<Int, DayActivityIndicator> = emptyMap(),
    val academicEvents: List<AcademicCalendarEvent> = emptyList(),
    val activeCheckIn: ClassCheckInDetail? = null,
    val activeCheckInWorkloadHours: Int = 60,
    val activeCheckInSlot: CourseScheduleSlotItem? = null,
    val checkInEditError: String? = null,
    val activeCommitmentDetail: AgendaTimelineItem? = null,
    val editingCommitment: AgendaTimelineItem? = null,
    val isAddCommitmentSheetOpen: Boolean = false,
    val commitmentSaveError: String? = null,
    val statusBannerMessage: String? = null,
    val weekDaysWithEvents: Set<String> = emptySet(),
    val urgentDeadlines: List<UrgentDeadlineItem> = emptyList()
) {
    /** `true` quando o dia selecionado é o dia de hoje (esconde o botão flutuante "Hoje"). */
    val isViewingToday: Boolean
        get() = selectedIsoDate == LocalDate.now().toString()
}

class AgendaViewModel(
    private val repository: CampusCoreRepository,
    observerDispatcher: CoroutineDispatcher? = null,
    enableWeatherLoop: Boolean = true
) : ViewModel() {

    private val _uiState: MutableStateFlow<AgendaUiState>
    @Volatile
    private var lastHandledMutationVersion: Long = repository.mutationVersion.value

    init {
        val initialStudentProfile = repository.getStudentProfile()
        val activeSemester = initialStudentProfile.activeSemester.ifBlank { "2026.2" }
        val initialAcademicSummary = repository.getAcademicProfileSummary(activeSemester)
        val initialIsoDate = LocalDate.now().toString()
        val initialYearMonth = YearMonth.from(LocalDate.parse(initialIsoDate))
        val initialSemesterMonths = computeSemesterMonths(initialStudentProfile)
        val initialOverview = repository.getAgendaDay(initialIsoDate)
        val initialAcademicEvents = loadAcademicEvents(activeSemester)
        val initialTermStatus = computeAcademicTermStatus(
            isoDate = initialIsoDate,
            profile = initialStudentProfile,
            calendarEvents = initialAcademicEvents
        )

        val isSyncTestMode = observerDispatcher != null
        _uiState = MutableStateFlow(
            AgendaUiState(
                selectedIsoDate = initialIsoDate,
                dayOverview = initialOverview,
                activeCampus = initialAcademicSummary.activeCampus,
                studentProfile = initialStudentProfile,
                hasCoursesInSemester = repository.listDisciplines(activeSemester, null).isNotEmpty(),
                nextClassPreview = if (isSyncTestMode) computeNextClassPreview() else null,
                academicTermStatus = initialTermStatus,
                semesterRangeNotice = null,
                actionErrorMessage = null,
                displayedYearMonth = initialYearMonth,
                semesterMonths = initialSemesterMonths,
                monthIndicators = if (isSyncTestMode) {
                    repository.getMonthActivityIndicators(
                        year = initialYearMonth.year,
                        month = initialYearMonth.monthValue,
                        semester = activeSemester
                    )
                } else {
                    emptyMap()
                },
                academicEvents = initialAcademicEvents,
                weekDaysWithEvents = if (isSyncTestMode) {
                    computeWeekDaysWithEvents(initialOverview.weekDays)
                } else {
                    emptySet()
                },
                urgentDeadlines = if (isSyncTestMode) {
                    computeUrgentDeadlines(activeSemester)
                } else {
                    emptyList()
                }
            )
        )

        if (!isSyncTestMode) {
            viewModelScope.launch(Dispatchers.Default) {
                val nextPreview = computeNextClassPreview()
                val monthInds = repository.getMonthActivityIndicators(
                    year = initialYearMonth.year,
                    month = initialYearMonth.monthValue,
                    semester = activeSemester
                )
                val weekEvents = computeWeekDaysWithEvents(initialOverview.weekDays)
                val urgent = computeUrgentDeadlines(activeSemester)
                _uiState.update { latest ->
                    latest.copy(
                        nextClassPreview = nextPreview,
                        monthIndicators = if (latest.displayedYearMonth == initialYearMonth && latest.monthIndicators.isEmpty()) {
                            monthInds
                        } else {
                            latest.monthIndicators
                        },
                        weekDaysWithEvents = if (latest.selectedIsoDate == initialIsoDate && latest.weekDaysWithEvents.isEmpty()) {
                            weekEvents
                        } else {
                            latest.weekDaysWithEvents
                        },
                        urgentDeadlines = urgent
                    )
                }
            }
        }

        val mutationCollectorBlock: suspend kotlinx.coroutines.CoroutineScope.() -> Unit = {
            repository.mutationVersion
                .drop(1)
                .collectLatest { version ->
                    if (version == lastHandledMutationVersion) return@collectLatest
                    if (observerDispatcher != null) {
                        refreshDayOverview()
                    } else {
                        kotlinx.coroutines.withContext(Dispatchers.Default) {
                            refreshDayOverview()
                        }
                    }
                }
        }
        if (observerDispatcher != null) {
            viewModelScope.launch(observerDispatcher, block = mutationCollectorBlock)
        } else {
            viewModelScope.launch(block = mutationCollectorBlock)
        }

        // Atualização leve automática do clima a cada 5 minutos enquanto a Agenda está ativa
        if (enableWeatherLoop) {
            viewModelScope.launch(Dispatchers.IO) {
                while (isActive) {
                    runCatching { repository.refreshWeatherIfNeeded() }
                    delay(WEATHER_REFRESH_INTERVAL_MS)
                }
            }
        }
    }

    val uiState: StateFlow<AgendaUiState> = _uiState.asStateFlow()

    fun selectDay(isoDate: String) {
        val current = _uiState.value
        val overview = repository.getAgendaDay(isoDate)
        val selectedDate = runCatching { LocalDate.parse(overview.isoDate) }.getOrNull()
        val targetYm = selectedDate?.let { YearMonth.from(it) } ?: current.displayedYearMonth
        val semester = current.studentProfile.activeSemester.ifBlank { "2026.2" }
        val indicators = if (targetYm != current.displayedYearMonth || current.monthIndicators.isEmpty()) {
            repository.getMonthActivityIndicators(targetYm.year, targetYm.monthValue, semester)
        } else {
            current.monthIndicators
        }
        val sameWeek = current.dayOverview.weekDays.firstOrNull()?.isoDate ==
            overview.weekDays.firstOrNull()?.isoDate &&
            current.weekDaysWithEvents.isNotEmpty()
        val updatedWeekEvents = if (sameWeek) {
            current.weekDaysWithEvents
        } else {
            computeWeekDaysWithEvents(overview.weekDays)
        }

        val updatedTermStatus = computeAcademicTermStatus(
            isoDate = overview.isoDate,
            profile = current.studentProfile,
            calendarEvents = current.academicEvents
        )

        _uiState.update { latest ->
            latest.copy(
                selectedIsoDate = overview.isoDate,
                dayOverview = overview,
                academicTermStatus = updatedTermStatus,
                displayedYearMonth = targetYm,
                monthIndicators = indicators,
                activeCheckIn = null,
                activeCheckInSlot = null,
                checkInEditError = null,
                activeCommitmentDetail = null,
                editingCommitment = null,
                isAddCommitmentSheetOpen = false,
                commitmentSaveError = null,
                statusBannerMessage = null,
                weekDaysWithEvents = updatedWeekEvents
            )
        }
    }

    /** Volta imediatamente para o dia de hoje (semana atual). */
    fun jumpToToday() {
        selectDay(LocalDate.now().toString())
    }

    /** Navega para o dia da aula em andamento ou próxima aula encontrada nos próximos 14 dias. */
    fun jumpToNextClassDay() {
        val next = _uiState.value.nextClassPreview ?: return
        selectDay(next.isoDate)
    }

    fun dismissSemesterRangeNotice() {
        _uiState.update { it.copy(semesterRangeNotice = null) }
    }

    fun clearActionError() {
        _uiState.update { it.copy(actionErrorMessage = null) }
    }

    fun toggleMonthCalendar() {
        val current = _uiState.value
        val nextExpanded = !current.isMonthCalendarExpanded
        val semester = current.studentProfile.activeSemester.ifBlank { "2026.2" }
        val targetYm = if (nextExpanded) {
            runCatching { YearMonth.from(LocalDate.parse(current.selectedIsoDate)) }
                .getOrDefault(current.displayedYearMonth)
        } else {
            current.displayedYearMonth
        }
        val indicators = if (nextExpanded) {
            repository.getMonthActivityIndicators(targetYm.year, targetYm.monthValue, semester)
        } else {
            current.monthIndicators
        }
        _uiState.update { latest ->
            latest.copy(
                isMonthCalendarExpanded = nextExpanded,
                displayedYearMonth = targetYm,
                monthIndicators = indicators
            )
        }
    }

    fun collapseMonthCalendar() {
        if (!_uiState.value.isMonthCalendarExpanded) return
        _uiState.update { it.copy(isMonthCalendarExpanded = false) }
    }

    fun selectDisplayedMonth(yearMonth: YearMonth) {
        val semester = _uiState.value.studentProfile.activeSemester.ifBlank { "2026.2" }
        val indicators = repository.getMonthActivityIndicators(
            year = yearMonth.year,
            month = yearMonth.monthValue,
            semester = semester
        )
        _uiState.update { latest ->
            latest.copy(
                displayedYearMonth = yearMonth,
                monthIndicators = indicators
            )
        }
    }

    /** Seleciona [month] (1..12) preservando o ano atualmente exibido no calendário. */
    fun selectMonthInDisplayedYear(month: Int) {
        if (month !in 1..12) return
        val year = _uiState.value.displayedYearMonth.year
        selectDisplayedMonth(YearMonth.of(year, month))
    }

    fun previousMonth() {
        selectDisplayedMonth(_uiState.value.displayedYearMonth.minusMonths(1))
    }

    fun nextMonth() {
        selectDisplayedMonth(_uiState.value.displayedYearMonth.plusMonths(1))
    }

    fun openClassCheckIn(slotId: String) {
        val currentIso = _uiState.value.selectedIsoDate
        val detail = runCatching {
            repository.getClassCheckIn(slotId = slotId, isoDate = currentIso)
        }.getOrNull() ?: return
        val workload = if (detail.courseId.isNotBlank()) {
            runCatching { repository.getDisciplineDetail(detail.courseId).summary.workloadHours }
                .getOrDefault(60)
        } else {
            60
        }
        val slotItem = if (detail.courseId.isNotBlank()) {
            runCatching {
                repository.listCourseSlots(detail.courseId).find { it.slotId == detail.slotId }
            }.getOrNull()
        } else {
            null
        }
        _uiState.update { latest ->
            latest.copy(
                activeCheckIn = detail,
                activeCheckInWorkloadHours = workload,
                activeCheckInSlot = slotItem,
                checkInEditError = null,
                activeCommitmentDetail = null,
                editingCommitment = null,
                isAddCommitmentSheetOpen = false,
                commitmentSaveError = null,
                statusBannerMessage = null
            )
        }
    }

    fun dismissClassCheckIn() {
        _uiState.update { latest ->
            latest.copy(
                activeCheckIn = null,
                activeCheckInSlot = null,
                checkInEditError = null
            )
        }
    }

    fun clearCheckInEditError() {
        _uiState.update { it.copy(checkInEditError = null) }
    }

    fun saveClassCheckIn(
        slotId: String,
        status: AttendanceStatus
    ) {
        val current = _uiState.value
        val currentIso = current.selectedIsoDate
        val isExamDay = current.activeCheckIn?.examTitle != null
        // Fecha o sheet imediatamente no estado para evitar corrida com o coletor de mutationVersion.
        _uiState.update { latest ->
            latest.copy(
                activeCheckIn = null,
                activeCheckInSlot = null,
                checkInEditError = null
            )
        }
        runCatching {
            val updatedDiscipline = repository.saveClassCheckIn(
                slotId = slotId,
                isoDate = currentIso,
                status = status,
                colorOverrideHex = null
            )
            lastHandledMutationVersion = repository.mutationVersion.value
            val refreshedDay = repository.getAgendaDay(currentIso)
            val feedback = if (isExamDay) {
                when (status) {
                    AttendanceStatus.ATTENDING ->
                        "${updatedDiscipline.name}: presença na prova confirmada."
                    AttendanceStatus.ABSENT ->
                        "${updatedDiscipline.name}: marcado para prova substitutiva (não soma falta)."
                    AttendanceStatus.CANCELLED ->
                        "${updatedDiscipline.name}: prova adiada/cancelada (não soma falta)."
                }
            } else {
                when (status) {
                    AttendanceStatus.ATTENDING ->
                        "${updatedDiscipline.name}: presença confirmada (${updatedDiscipline.currentAbsences}/${updatedDiscipline.maxAbsences} faltas)."
                    AttendanceStatus.ABSENT ->
                        "${updatedDiscipline.name}: falta registrada (${updatedDiscipline.currentAbsences}/${updatedDiscipline.maxAbsences} faltas)."
                    AttendanceStatus.CANCELLED ->
                        "${updatedDiscipline.name}: aula cancelada registrada (${updatedDiscipline.cancelledClasses} canceladas · não soma falta)."
                }
            }
            Triple(refreshedDay, feedback, computeNextClassPreview())
        }.onSuccess { (refreshedDay, feedback, nextPreview) ->
            _uiState.update { latest ->
                latest.copy(
                    dayOverview = if (latest.selectedIsoDate == currentIso) refreshedDay else latest.dayOverview,
                    nextClassPreview = nextPreview,
                    activeCheckIn = null,
                    activeCheckInSlot = null,
                    checkInEditError = null,
                    actionErrorMessage = null,
                    statusBannerMessage = feedback
                )
            }
        }.onFailure { err ->
            _uiState.update { latest ->
                latest.copy(
                    actionErrorMessage = err.message ?: "Não foi possível registrar a presença da aula."
                )
            }
        }
    }

    fun saveEditedClassDetails(
        courseId: String,
        slotId: String,
        courseName: String,
        professor: String,
        departmentId: String,
        workloadHours: Int,
        dayOfWeek: Int,
        startTime: String,
        endTime: String,
        building: String,
        room: String
    ): Boolean {
        return try {
            val cleanCourseName = courseName.trim()
            require(cleanCourseName.isNotEmpty()) {
                "Informe o nome da disciplina."
            }
            require(isEndTimeAfterStart(startTime, endTime)) {
                "O horário de término deve ser após o início."
            }
            // Garante existência da disciplina e captura o horário original antes de qualquer escrita.
            repository.getDisciplineDetail(courseId)
            val originalSlot = runCatching {
                repository.listCourseSlots(courseId).find { it.slotId == slotId }
            }.getOrNull()

            // Atualiza o horário primeiro (valida conflitos de grade sem alterar o curso em caso de erro).
            repository.updateScheduleSlot(
                slotId = slotId,
                dayOfWeek = dayOfWeek,
                startTime = startTime,
                endTime = endTime,
                building = building,
                room = room,
                shortLocation = buildShortLocation(building, room)
            )
            try {
                repository.updateCourse(
                    courseId = courseId,
                    name = cleanCourseName,
                    professor = professor,
                    departmentId = departmentId,
                    workloadHours = workloadHours
                )
            } catch (courseError: Exception) {
                if (originalSlot != null) {
                    runCatching {
                        repository.updateScheduleSlot(
                            slotId = originalSlot.slotId,
                            dayOfWeek = originalSlot.dayOfWeek,
                            startTime = originalSlot.startTime,
                            endTime = originalSlot.endTime,
                            building = originalSlot.building,
                            room = originalSlot.room,
                            shortLocation = originalSlot.shortLocation
                        )
                    }
                }
                lastHandledMutationVersion = repository.mutationVersion.value
                throw courseError
            }
            lastHandledMutationVersion = repository.mutationVersion.value
            val currentIso = _uiState.value.selectedIsoDate
            val updatedDetail = repository.getClassCheckIn(slotId = slotId, isoDate = currentIso)
            val updatedSlot = runCatching {
                repository.listCourseSlots(courseId).find { it.slotId == slotId }
            }.getOrNull()
            val refreshedDay = repository.getAgendaDay(currentIso)
            val nextPreview = computeNextClassPreview()
            val semester = _uiState.value.studentProfile.activeSemester.ifBlank { "2026.2" }
            val ym = _uiState.value.displayedYearMonth
            val indicators = repository.getMonthActivityIndicators(ym.year, ym.monthValue, semester)
            val weekEvents = computeWeekDaysWithEvents(refreshedDay.weekDays)
            _uiState.update { latest ->
                latest.copy(
                    dayOverview = refreshedDay,
                    nextClassPreview = nextPreview,
                    monthIndicators = if (latest.displayedYearMonth == ym) indicators else latest.monthIndicators,
                    weekDaysWithEvents = if (latest.selectedIsoDate == currentIso) weekEvents else latest.weekDaysWithEvents,
                    activeCheckIn = if (latest.activeCheckIn != null) updatedDetail else null,
                    activeCheckInSlot = if (latest.activeCheckIn != null) updatedSlot else null,
                    checkInEditError = null,
                    actionErrorMessage = null,
                    statusBannerMessage = "Aula \"${updatedDetail.courseName}\" atualizada."
                )
            }
            true
        } catch (e: Exception) {
            _uiState.update { latest ->
                latest.copy(
                    checkInEditError = e.message ?: "Não foi possível salvar as alterações da aula."
                )
            }
            false
        }
    }

    fun openCommitmentDetail(item: AgendaTimelineItem) {
        _uiState.update { latest ->
            latest.copy(
                activeCommitmentDetail = item,
                activeCheckIn = null,
                activeCheckInSlot = null,
                editingCommitment = null,
                isAddCommitmentSheetOpen = false,
                commitmentSaveError = null,
                statusBannerMessage = null
            )
        }
    }

    fun dismissCommitmentDetail() {
        _uiState.update { it.copy(activeCommitmentDetail = null) }
    }

    fun openAddCommitmentSheet() {
        _uiState.update { latest ->
            latest.copy(
                isAddCommitmentSheetOpen = true,
                editingCommitment = null,
                commitmentSaveError = null,
                activeCommitmentDetail = null,
                activeCheckIn = null,
                activeCheckInSlot = null,
                statusBannerMessage = null
            )
        }
    }

    fun openEditCommitmentSheet(item: AgendaTimelineItem) {
        _uiState.update { latest ->
            latest.copy(
                activeCommitmentDetail = null,
                editingCommitment = item,
                isAddCommitmentSheetOpen = true,
                commitmentSaveError = null,
                activeCheckIn = null,
                activeCheckInSlot = null,
                statusBannerMessage = null
            )
        }
    }

    fun dismissAddCommitmentSheet() {
        _uiState.update { latest ->
            latest.copy(
                isAddCommitmentSheetOpen = false,
                editingCommitment = null,
                commitmentSaveError = null
            )
        }
    }

    fun clearCommitmentSaveError() {
        _uiState.update { it.copy(commitmentSaveError = null) }
    }

    fun saveCommitment(
        title: String,
        description: String,
        commitmentDate: String,
        startTime: String,
        endTime: String,
        location: String
    ) {
        val currentState = _uiState.value
        val editing = currentState.editingCommitment
        val targetDate = commitmentDate.ifBlank { currentState.selectedIsoDate }

        runCatching {
            require(isEndTimeAfterStart(startTime, endTime)) {
                "O horário de término deve ser após o início."
            }
            val feedback = if (editing != null) {
                val updated = repository.updateCommitment(
                    commitmentId = editing.id,
                    title = title,
                    description = description,
                    commitmentDate = targetDate,
                    startTime = startTime,
                    endTime = endTime,
                    location = location
                )
                "Compromisso \"${updated.title}\" atualizado (${updated.startTime}–${updated.endTime})."
            } else {
                val created = repository.createCommitment(
                    title = title,
                    description = description,
                    commitmentDate = targetDate,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                    weatherTempC = currentState.activeCampus.weatherTempC
                )
                "Compromisso \"${created.title}\" adicionado (${created.startTime}–${created.endTime})."
            }

            lastHandledMutationVersion = repository.mutationVersion.value
            val refreshedDay = repository.getAgendaDay(currentState.selectedIsoDate)
            val semester = currentState.studentProfile.activeSemester.ifBlank { "2026.2" }
            val ym = currentState.displayedYearMonth
            val indicators = repository.getMonthActivityIndicators(ym.year, ym.monthValue, semester)
            val weekEvents = computeWeekDaysWithEvents(refreshedDay.weekDays)
            arrayOf<Any>(refreshedDay, indicators, weekEvents, feedback)
        }.onSuccess { payload ->
            val refreshedDay = payload[0] as AgendaDayOverview
            @Suppress("UNCHECKED_CAST")
            val indicators = payload[1] as Map<Int, DayActivityIndicator>
            @Suppress("UNCHECKED_CAST")
            val weekEvents = payload[2] as Set<String>
            val feedback = payload[3] as String
            _uiState.update { latest ->
                latest.copy(
                    dayOverview = refreshedDay,
                    monthIndicators = indicators,
                    weekDaysWithEvents = weekEvents,
                    isAddCommitmentSheetOpen = false,
                    editingCommitment = null,
                    commitmentSaveError = null,
                    actionErrorMessage = null,
                    statusBannerMessage = feedback
                )
            }
        }.onFailure { err ->
            _uiState.update { latest ->
                latest.copy(
                    commitmentSaveError = err.message ?: "Não foi possível salvar o compromisso. Tente novamente."
                )
            }
        }
    }

    fun deleteCommitment(commitmentId: String, title: String = "Compromisso") {
        val currentState = _uiState.value
        runCatching {
            repository.deleteCommitment(commitmentId)
            lastHandledMutationVersion = repository.mutationVersion.value
            val refreshedDay = repository.getAgendaDay(currentState.selectedIsoDate)
            val semester = currentState.studentProfile.activeSemester.ifBlank { "2026.2" }
            val ym = currentState.displayedYearMonth
            val indicators = repository.getMonthActivityIndicators(ym.year, ym.monthValue, semester)
            val weekEvents = computeWeekDaysWithEvents(refreshedDay.weekDays)
            Triple(refreshedDay, indicators, weekEvents)
        }.onSuccess { (refreshedDay, indicators, weekEvents) ->
            _uiState.update { latest ->
                latest.copy(
                    dayOverview = refreshedDay,
                    monthIndicators = indicators,
                    weekDaysWithEvents = weekEvents,
                    activeCommitmentDetail = if (latest.activeCommitmentDetail?.id == commitmentId) null else latest.activeCommitmentDetail,
                    actionErrorMessage = null,
                    statusBannerMessage = "\"$title\" removido da agenda."
                )
            }
        }.onFailure { err ->
            _uiState.update { latest ->
                latest.copy(
                    actionErrorMessage = err.message ?: "Não foi possível remover \"$title\" da agenda."
                )
            }
        }
    }

    fun clearBannerMessage() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    private fun refreshDayOverview() {
        lastHandledMutationVersion = repository.mutationVersion.value
        val snapshot = _uiState.value
        val currentIso = snapshot.selectedIsoDate
        val capturedCheckInSlotId = snapshot.activeCheckIn?.slotId
        val profile = repository.getStudentProfile()
        val activeSemester = profile.activeSemester.ifBlank { "2026.2" }
        val academicSummary = repository.getAcademicProfileSummary(activeSemester)
        val updatedOverview = repository.getAgendaDay(currentIso)
        val updatedCheckIn = capturedCheckInSlotId?.let { slotId ->
            runCatching {
                repository.getClassCheckIn(slotId = slotId, isoDate = currentIso)
            }.getOrNull()
        }
        val updatedCheckInSlot = updatedCheckIn?.let { detail ->
            if (detail.courseId.isNotBlank()) {
                runCatching {
                    repository.listCourseSlots(detail.courseId).find { it.slotId == detail.slotId }
                }.getOrNull()
            } else {
                null
            }
        }
        val ym = snapshot.displayedYearMonth
        val semesterMonths = computeSemesterMonths(profile)
        val hasCourses = repository.listDisciplines(activeSemester, null).isNotEmpty()
        val nextPreview = computeNextClassPreview()
        val indicators = repository.getMonthActivityIndicators(ym.year, ym.monthValue, activeSemester)
        val academicEvents = loadAcademicEvents(activeSemester)
        val updatedTermStatus = computeAcademicTermStatus(
            isoDate = currentIso,
            profile = profile,
            calendarEvents = academicEvents
        )
        val weekDaysWithEvents = computeWeekDaysWithEvents(updatedOverview.weekDays)
        val urgentDeadlines = computeUrgentDeadlines(activeSemester)

        _uiState.update { latest ->
            val keepCheckIn = latest.activeCheckIn != null &&
                latest.activeCheckIn.slotId == capturedCheckInSlotId &&
                latest.selectedIsoDate == currentIso
            latest.copy(
                dayOverview = if (latest.selectedIsoDate == currentIso) updatedOverview else latest.dayOverview,
                activeCampus = academicSummary.activeCampus,
                studentProfile = profile,
                hasCoursesInSemester = hasCourses,
                nextClassPreview = nextPreview,
                academicTermStatus = if (latest.selectedIsoDate == currentIso) updatedTermStatus else latest.academicTermStatus,
                semesterMonths = semesterMonths,
                monthIndicators = if (latest.displayedYearMonth == ym) indicators else latest.monthIndicators,
                academicEvents = academicEvents,
                activeCheckIn = if (keepCheckIn) updatedCheckIn else latest.activeCheckIn,
                activeCheckInSlot = if (keepCheckIn) updatedCheckInSlot else latest.activeCheckInSlot,
                weekDaysWithEvents = if (latest.selectedIsoDate == currentIso) weekDaysWithEvents else latest.weekDaysWithEvents,
                urgentDeadlines = urgentDeadlines
            )
        }
    }

    private fun computeUrgentDeadlines(semester: String): List<UrgentDeadlineItem> =
        runCatching {
            filterUrgentDeadlines(repository.listAllAssessments(semester = semester, kindFilter = null))
        }.getOrDefault(emptyList())

    private fun computeWeekDaysWithEvents(weekDays: List<br.ufop.campus.core.ffi.DayPillItem>): Set<String> {
        return weekDays
            .filter { day ->
                runCatching { repository.getAgendaDay(day.isoDate).items.isNotEmpty() }.getOrDefault(false)
            }
            .mapTo(linkedSetOf()) { it.isoDate }
    }

    private fun loadAcademicEvents(semester: String): List<AcademicCalendarEvent> =
        runCatching { repository.getAcademicCalendarEvents(semester) }
            .getOrDefault(emptyList())
            .sortedBy { it.eventDate }

    private fun computeAcademicTermStatus(
        isoDate: String,
        profile: StudentProfile,
        calendarEvents: List<AcademicCalendarEvent>
    ): AcademicTermStatus {
        val date = runCatching { LocalDate.parse(isoDate) }.getOrElse { LocalDate.now() }
        val activeSemester = profile.activeSemester.ifBlank { "2026.2" }
        val nextSemester = computeNextSemesterLabel(activeSemester)
        val nextEvents = nextSemester?.let { loadAcademicEvents(it) }.orEmpty()
        return resolveAcademicTermStatus(
            date = date,
            profile = profile,
            calendarEvents = calendarEvents,
            nextSemesterEvents = nextEvents
        )
    }

    private fun computeNextClassPreview(): NextClassPreview? {
        val today = LocalDate.now()
        val now = LocalTime.now()
        val nowMinutes = now.hour * 60 + now.minute

        for (offset in 0L..14L) {
            val targetDate = today.plusDays(offset)
            val iso = targetDate.toString()
            val overview = runCatching { repository.getAgendaDay(iso) }.getOrNull() ?: continue
            val classes = overview.items
                .filter { it.kind == TimelineItemKind.CLASS_SESSION && it.status != AttendanceStatus.CANCELLED }
                .sortedBy { parseMinutesOrZero(it.startTime) }
            if (classes.isEmpty()) continue

            if (offset == 0L) {
                val ongoing = classes.firstOrNull { item ->
                    val startMin = parseMinutesOrZero(item.startTime)
                    val endMin = parseMinutesOrZero(item.endTime).coerceAtLeast(startMin + 1)
                    nowMinutes in startMin until endMin
                }
                if (ongoing != null) {
                    return NextClassPreview(
                        courseName = ongoing.title,
                        isoDate = iso,
                        dayLabel = "Hoje",
                        startTime = ongoing.startTime,
                        endTime = ongoing.endTime,
                        location = ongoing.location,
                        isHappeningNow = true,
                        isToday = true,
                        slotId = ongoing.slotId
                    )
                }

                val upcomingToday = classes.firstOrNull { item ->
                    parseMinutesOrZero(item.startTime) >= nowMinutes
                }
                if (upcomingToday != null) {
                    return NextClassPreview(
                        courseName = upcomingToday.title,
                        isoDate = iso,
                        dayLabel = "Hoje",
                        startTime = upcomingToday.startTime,
                        endTime = upcomingToday.endTime,
                        location = upcomingToday.location,
                        isHappeningNow = false,
                        isToday = true,
                        slotId = upcomingToday.slotId
                    )
                }
            } else {
                val firstClass = classes.first()
                val dayLabel = if (offset == 1L) {
                    "Amanhã"
                } else {
                    formatShortDayLabel(targetDate)
                }
                return NextClassPreview(
                    courseName = firstClass.title,
                    isoDate = iso,
                    dayLabel = dayLabel,
                    startTime = firstClass.startTime,
                    endTime = firstClass.endTime,
                    location = firstClass.location,
                    isHappeningNow = false,
                    isToday = false,
                    slotId = firstClass.slotId
                )
            }
        }
        return null
    }

    private fun parseMinutesOrZero(hhmm: String): Int {
        val parts = hhmm.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    private fun formatShortDayLabel(date: LocalDate): String {
        val weekday = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "Seg"
            DayOfWeek.TUESDAY -> "Ter"
            DayOfWeek.WEDNESDAY -> "Qua"
            DayOfWeek.THURSDAY -> "Qui"
            DayOfWeek.FRIDAY -> "Sex"
            DayOfWeek.SATURDAY -> "Sáb"
            DayOfWeek.SUNDAY -> "Dom"
        }
        val dd = String.format(Locale.ROOT, "%02d", date.dayOfMonth)
        val mm = String.format(Locale.ROOT, "%02d", date.monthValue)
        return "$weekday, $dd/$mm"
    }

    private fun computeInitialIsoDateWithNotice(
        profile: StudentProfile,
        semester: String
    ): Pair<String, String?> {
        val today = LocalDate.now()
        val start = runCatching { LocalDate.parse(profile.semesterStartDate) }.getOrNull()
        val end = runCatching { LocalDate.parse(profile.semesterEndDate) }.getOrNull()
        val adjusted = if (start != null && end != null && !end.isBefore(start)) {
            when {
                today.isBefore(start) -> start.toString()
                today.isAfter(end) -> end.toString()
                else -> today.toString()
            }
        } else {
            today.toString()
        }
        val notice = if (adjusted != today.toString()) {
            "Fora do período letivo — exibindo ${formatIsoToBrDate(adjusted)} ($semester)."
        } else {
            null
        }
        return adjusted to notice
    }

    private fun computeSemesterMonths(profile: StudentProfile): List<YearMonth> {
        val start = runCatching { LocalDate.parse(profile.semesterStartDate) }.getOrNull()
            ?: LocalDate.of(2026, 8, 24)
        val end = runCatching { LocalDate.parse(profile.semesterEndDate) }.getOrNull()
            ?: LocalDate.of(2026, 12, 23)
        val startYm = YearMonth.from(start)
        val endYm = YearMonth.from(end)
        if (endYm.isBefore(startYm)) return listOf(startYm)
        val months = mutableListOf<YearMonth>()
        var current = startYm
        while (!current.isAfter(endYm) && months.size < 12) {
            months.add(current)
            current = current.plusMonths(1)
        }
        return months
    }

    private fun buildShortLocation(building: String, room: String): String {
        val b = building.trim()
        val r = room.trim().replace("Sala ", "", ignoreCase = true).trim()
        return when {
            b.isNotBlank() && r.isNotBlank() -> "$b-$r".take(14)
            b.isNotBlank() -> b.take(14)
            r.isNotBlank() -> r.take(14)
            else -> "UFOP"
        }
    }

    companion object {
        private const val WEATHER_REFRESH_INTERVAL_MS = 5 * 60 * 1000L

        fun provideFactory(repository: CampusCoreRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AgendaViewModel(repository) as T
                }
            }
    }
}
