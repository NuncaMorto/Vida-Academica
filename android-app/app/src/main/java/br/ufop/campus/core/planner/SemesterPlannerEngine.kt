package br.ufop.campus.core.planner

import br.ufop.campus.core.curriculum.DynamicCourseNode
import br.ufop.campus.core.curriculum.DynamicCourseOverride
import br.ufop.campus.core.curriculum.DynamicCourseRoleOverride
import br.ufop.campus.core.curriculum.DynamicCurriculumMatrix
import br.ufop.campus.core.curriculum.DynamicGridRuleSettings
import br.ufop.campus.core.curriculum.DynamicSeatRequestType
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.stripLeadingCourseCodePrefix
import java.util.Locale

enum class PlannerItemStatus {
    ENROLLED,
    PLANNED
}

enum class PlannerAvailabilityStatus {
    AVAILABLE,
    BLOCKED,
    COMPLETED,
    ENROLLED,
    PLANNED
}

enum class PlannerTurnoFilter(val key: String, val label: String) {
    ALL("all", "Todos"),
    MANHA("manha", "Manhã"),
    TARDE("tarde", "Tarde"),
    NOITE("noite", "Noite")
}

enum class PlannerCatalogFilter(val key: String, val label: String) {
    AVAILABLE("available", "Disponíveis"),
    NO_CONFLICT("no_conflict", "Sem conflito"),
    SELECTED("selected", "No plano"),
    ALL("all", "Todas")
}

enum class PlannerLegendHighlight {
    PLANNED,
    ENROLLED,
    CONFLICT
}

data class PlannerDayDef(
    val key: String,
    val label: String,
    val dayOfWeek: Int
)

data class PlannerTimeSlotDef(
    val time: String,
    val end: String,
    val turno: String
)

data class PlannerSlotFilter(
    val day: String,
    val time: String
)

data class PlannerItem(
    val code: String,
    val turmaId: String,
    val status: PlannerItemStatus
)

data class PlannerScenario(
    val id: String,
    val name: String,
    val maxHours: Int = 24,
    val items: List<PlannerItem> = emptyList(),
    val blockedSlots: Set<String> = emptySet()
)

data class PlannerOccupiedEntry(
    val item: PlannerItem,
    val offering: PlannerOffering,
    val turma: PlannerTurma
)

data class PlannerConflict(
    val key: String,
    val day: String,
    val time: String,
    val entries: List<PlannerOccupiedEntry>
)

data class PlannerCurriculumEvaluation(
    val status: PlannerAvailabilityStatus,
    val period: Int? = null,
    val missingPrerequisites: List<String> = emptyList(),
    val missingHours: Int = 0,
    val note: String? = null,
    val unlockedByWaiver: Boolean = false,
    val exceedsConsecutivePeriods: Boolean = false,
    val consecutivePeriodWaived: Boolean = false,
    val seatOrClassRequest: DynamicSeatRequestType = DynamicSeatRequestType.NONE
)

data class PlannerCombinationAssignment(
    val code: String,
    val turmaId: String
)

data class PlannerMergedSlotBlock(
    val dayOfWeek: Int,
    val dayKey: String,
    val startTime: String,
    val endTime: String,
    val kind: String = ""
)

data class PlannerStudyCourseDraft(
    val code: String,
    val displayName: String,
    val departmentId: String,
    val professor: String,
    val workloadHours: Int,
    val turmaLabel: String,
    val building: String,
    val shortLocation: String,
    val notes: String,
    val mergedSlots: List<PlannerMergedSlotBlock>
)

data class PlannerApplyPreview(
    val toAdd: List<PlannerStudyCourseDraft>,
    val skippedAlreadyEnrolledCodes: List<String>,
    val skippedMissingOfferings: List<String>
)

data class PlannerApplyResult(
    val addedCoursesCount: Int,
    val addedSlotsCount: Int,
    val skippedDuplicatesCount: Int,
    val slotConflictWarnings: List<String>
)

object SemesterPlannerEngine {

    val DAYS: List<PlannerDayDef> = listOf(
        PlannerDayDef(key = "SEG", label = "Seg", dayOfWeek = 1),
        PlannerDayDef(key = "TER", label = "Ter", dayOfWeek = 2),
        PlannerDayDef(key = "QUA", label = "Qua", dayOfWeek = 3),
        PlannerDayDef(key = "QUI", label = "Qui", dayOfWeek = 4),
        PlannerDayDef(key = "SEX", label = "Sex", dayOfWeek = 5)
    )

    val TIME_SLOTS: List<PlannerTimeSlotDef> = listOf(
        PlannerTimeSlotDef("07:30", "08:20", "manha"),
        PlannerTimeSlotDef("08:20", "09:10", "manha"),
        PlannerTimeSlotDef("09:20", "10:10", "manha"),
        PlannerTimeSlotDef("10:10", "11:00", "manha"),
        PlannerTimeSlotDef("11:10", "12:00", "manha"),
        PlannerTimeSlotDef("12:00", "12:50", "manha"),
        PlannerTimeSlotDef("13:30", "14:20", "tarde"),
        PlannerTimeSlotDef("14:20", "15:10", "tarde"),
        PlannerTimeSlotDef("15:20", "16:10", "tarde"),
        PlannerTimeSlotDef("16:10", "17:00", "tarde"),
        PlannerTimeSlotDef("17:10", "18:00", "tarde"),
        PlannerTimeSlotDef("18:00", "18:50", "tarde"),
        PlannerTimeSlotDef("19:00", "19:50", "noite"),
        PlannerTimeSlotDef("19:50", "20:40", "noite"),
        PlannerTimeSlotDef("21:00", "21:50", "noite"),
        PlannerTimeSlotDef("21:50", "22:40", "noite")
    )

    private val canonicalSlotMap: Map<String, PlannerTimeSlotDef> = TIME_SLOTS.associateBy { it.time }
    private val dayLabelMap: Map<String, String> = DAYS.associate { it.key to it.label } + ("SAB" to "Sáb")
    private val dayNumberMap: Map<String, Int> = DAYS.associate { it.key to it.dayOfWeek } + ("SAB" to 6)
    private val numberToDayKey: Map<Int, String> = mapOf(
        1 to "SEG",
        2 to "TER",
        3 to "QUA",
        4 to "QUI",
        5 to "SEX",
        6 to "SAB"
    )

    private val COURSE_CODE_EXTRACT_REGEX = Regex("""\b([A-Z]{2,5}\d{3,4}[A-Z]?)\b""")

    fun canonicalSlotByStart(startTime: String): PlannerTimeSlotDef? = canonicalSlotMap[startTime.trim()]

    fun dayLabel(dayKey: String): String = dayLabelMap[dayKey.uppercase(Locale.ROOT)] ?: dayKey

    fun dayNumber(dayKey: String): Int = dayNumberMap[dayKey.uppercase(Locale.ROOT)] ?: 1

    fun dayKeyFromNumber(dayOfWeek: Int): String? = numberToDayKey[dayOfWeek]

    fun visibleSlots(turnoFilter: PlannerTurnoFilter): List<PlannerTimeSlotDef> =
        if (turnoFilter == PlannerTurnoFilter.ALL) {
            TIME_SLOTS
        } else {
            TIME_SLOTS.filter { it.turno == turnoFilter.key }
        }

    fun normalizeCode(raw: String): String = raw.trim().uppercase(Locale.ROOT)

    fun extractCourseCode(rawText: String): String? =
        COURSE_CODE_EXTRACT_REGEX.find(rawText.uppercase(Locale.ROOT))?.groupValues?.getOrNull(1)

    fun findOffering(offerings: List<PlannerOffering>, code: String): PlannerOffering? {
        val clean = normalizeCode(code)
        return offerings.firstOrNull { normalizeCode(it.code) == clean }
    }

    fun findTurma(offering: PlannerOffering?, turmaId: String): PlannerTurma? {
        if (offering == null) return null
        val clean = turmaId.trim()
        return offering.turmas.firstOrNull { it.id.equals(clean, ignoreCase = true) }
            ?: offering.turmas.firstOrNull { it.label.equals(clean, ignoreCase = true) }
    }

    fun getPlanOccupancy(
        scenario: PlannerScenario,
        offerings: List<PlannerOffering>
    ): Map<String, List<PlannerOccupiedEntry>> {
        val byCode = offerings.associateBy { normalizeCode(it.code) }
        val occupancy = LinkedHashMap<String, MutableList<PlannerOccupiedEntry>>()
        for (item in scenario.items) {
            val offering = byCode[normalizeCode(item.code)] ?: continue
            val turma = findTurma(offering, item.turmaId) ?: continue
            val entry = PlannerOccupiedEntry(item = item, offering = offering, turma = turma)
            for (slot in turma.slots) {
                occupancy.getOrPut(slot.key) { mutableListOf() }.add(entry)
            }
        }
        return occupancy
    }

    fun getConflicts(
        occupancy: Map<String, List<PlannerOccupiedEntry>>
    ): List<PlannerConflict> {
        val conflicts = mutableListOf<PlannerConflict>()
        for ((key, entries) in occupancy) {
            if (entries.size > 1) {
                val sepIdx = key.indexOf('_')
                val day = if (sepIdx > 0) key.substring(0, sepIdx) else ""
                val time = if (sepIdx > 0) key.substring(sepIdx + 1) else ""
                conflicts.add(
                    PlannerConflict(
                        key = key,
                        day = day,
                        time = time,
                        entries = entries
                    )
                )
            }
        }
        return conflicts.sortedWith(
            compareBy<PlannerConflict> { dayNumber(it.day) }.thenBy { it.time }
        )
    }

    fun isDisciplineInConflict(
        code: String,
        occupancy: Map<String, List<PlannerOccupiedEntry>>
    ): Boolean {
        val clean = normalizeCode(code)
        return occupancy.values.any { list ->
            list.size > 1 && list.any { normalizeCode(it.item.code) == clean }
        }
    }

    fun getTurmaConflictsWithPlan(
        code: String,
        turma: PlannerTurma,
        occupancy: Map<String, List<PlannerOccupiedEntry>>,
        blockedSlots: Set<String>
    ): List<String> {
        val clean = normalizeCode(code)
        val hits = LinkedHashSet<String>()
        for (slot in turma.slots) {
            val key = slot.key
            if (key in blockedSlots) {
                hits.add("Bloqueado")
            }
            for (existing in occupancy[key].orEmpty()) {
                if (normalizeCode(existing.item.code) != clean) {
                    hits.add(existing.item.code)
                }
            }
        }
        return hits.toList()
    }

    fun computeTotalWeeklyHours(
        scenario: PlannerScenario,
        offerings: List<PlannerOffering>
    ): Int {
        val byCode = offerings.associateBy { normalizeCode(it.code) }
        return scenario.items.sumOf { item ->
            val offering = byCode[normalizeCode(item.code)]
            offering?.hoursWeek ?: 4
        }
    }

    /**
     * Cruza uma disciplina de oferta com a Grade Dinâmica (pré-requisitos, carga horária mínima,
     * concluídas) e com o plano ativo (matriculada ou inclusão planejada).
     * 100% puro em JVM (sem dependência nativa).
     */
    fun evaluateCurriculumStatus(
        code: String,
        matrix: DynamicCurriculumMatrix?,
        completedCodes: Set<String>,
        planItems: List<PlannerItem>,
        courseOverrides: Map<String, DynamicCourseOverride> = emptyMap(),
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ): PlannerCurriculumEvaluation {
        val cleanCode = normalizeCode(code)
        val normalizedCompleted = completedCodes.mapTo(HashSet(completedCodes.size * 2)) { normalizeCode(it) }
        val normalizedOverrides = normalizeOverridesMap(courseOverrides)
        val satisfiedPrereqs = buildSatisfiedPrereqs(matrix, normalizedCompleted, normalizedOverrides)
        val planStatusByCode = HashMap<String, PlannerItemStatus>(planItems.size * 2).apply {
            for (item in planItems) {
                val key = normalizeCode(item.code)
                if (key.isNotEmpty() && key !in this) {
                    put(key, item.status)
                }
            }
        }
        val coursesByCode = if (matrix != null) {
            HashMap<String, DynamicCourseNode>(matrix.courses.size * 2).apply {
                for (course in matrix.courses) {
                    put(normalizeCode(course.code), course)
                }
            }
        } else {
            emptyMap()
        }
        val completedHours = if (matrix != null) {
            var sum = 0
            for (course in matrix.courses) {
                if (normalizeCode(course.code) in normalizedCompleted) {
                    sum += course.workloadHours
                }
            }
            sum
        } else {
            0
        }
        val earliestPendingMandatory = findEarliestPendingMandatoryPeriod(matrix, normalizedCompleted, normalizedOverrides)
        return evaluateCurriculumStatusIndexed(
            cleanCode = cleanCode,
            coursesByCode = coursesByCode,
            normalizedCompleted = normalizedCompleted,
            satisfiedPrereqs = satisfiedPrereqs,
            completedHours = completedHours,
            planStatusByCode = planStatusByCode,
            normalizedOverrides = normalizedOverrides,
            consecutiveWindow = ruleSettings.effectiveConsecutiveWindow,
            earliestPendingMandatoryPeriod = earliestPendingMandatory
        )
    }

    /**
     * Avalia em lote todas as ofertas contra a Grade Dinâmica em O(N + M),
     * pré-indexando concluídas, mapa da matriz, carga horária acumulada e itens do plano.
     */
    fun evaluateCurriculumStatusesBatch(
        offerings: List<PlannerOffering>,
        matrix: DynamicCurriculumMatrix?,
        completedCodes: Set<String>,
        planItems: List<PlannerItem>,
        courseOverrides: Map<String, DynamicCourseOverride> = emptyMap(),
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ): Map<String, PlannerCurriculumEvaluation> {
        val normalizedCompleted = completedCodes.mapTo(HashSet(completedCodes.size * 2)) { normalizeCode(it) }
        val normalizedOverrides = normalizeOverridesMap(courseOverrides)
        val satisfiedPrereqs = buildSatisfiedPrereqs(matrix, normalizedCompleted, normalizedOverrides)
        val planStatusByCode = HashMap<String, PlannerItemStatus>(planItems.size * 2).apply {
            for (item in planItems) {
                val key = normalizeCode(item.code)
                if (key.isNotEmpty() && key !in this) {
                    put(key, item.status)
                }
            }
        }
        val coursesByCode = if (matrix != null) {
            HashMap<String, DynamicCourseNode>(matrix.courses.size * 2).apply {
                for (course in matrix.courses) {
                    put(normalizeCode(course.code), course)
                }
            }
        } else {
            emptyMap()
        }
        val completedHours = if (matrix != null) {
            var sum = 0
            for (course in matrix.courses) {
                if (normalizeCode(course.code) in normalizedCompleted) {
                    sum += course.workloadHours
                }
            }
            sum
        } else {
            0
        }
        val earliestPendingMandatory = findEarliestPendingMandatoryPeriod(matrix, normalizedCompleted, normalizedOverrides)
        val consecutiveWindow = ruleSettings.effectiveConsecutiveWindow

        val result = HashMap<String, PlannerCurriculumEvaluation>(offerings.size * 2)
        for (offering in offerings) {
            val cleanCode = normalizeCode(offering.code)
            if (cleanCode.isEmpty() || cleanCode in result) continue
            result[cleanCode] = evaluateCurriculumStatusIndexed(
                cleanCode = cleanCode,
                coursesByCode = coursesByCode,
                normalizedCompleted = normalizedCompleted,
                satisfiedPrereqs = satisfiedPrereqs,
                completedHours = completedHours,
                planStatusByCode = planStatusByCode,
                normalizedOverrides = normalizedOverrides,
                consecutiveWindow = consecutiveWindow,
                earliestPendingMandatoryPeriod = earliestPendingMandatory
            )
        }
        return result
    }

    private fun normalizeOverridesMap(
        courseOverrides: Map<String, DynamicCourseOverride>
    ): Map<String, DynamicCourseOverride> {
        if (courseOverrides.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, DynamicCourseOverride>(courseOverrides.size)
        for ((k, v) in courseOverrides) {
            val key = normalizeCode(v.code.ifBlank { k })
            if (key.isNotEmpty() && !v.isDefault) {
                map[key] = v.copy(code = key)
            }
        }
        return map
    }

    private fun buildSatisfiedPrereqs(
        matrix: DynamicCurriculumMatrix?,
        normalizedCompleted: Set<String>,
        normalizedOverrides: Map<String, DynamicCourseOverride>
    ): Set<String> {
        if (matrix == null || normalizedOverrides.isEmpty()) return normalizedCompleted
        val satisfied = HashSet<String>(normalizedCompleted)
        for (course in matrix.courses) {
            val key = normalizeCode(course.code)
            val ov = normalizedOverrides[key]
            if (ov != null &&
                ov.roleOverride == DynamicCourseRoleOverride.WAIVED &&
                ov.countsAsPrereqWhenWaived
            ) {
                satisfied.add(key)
            }
        }
        return satisfied
    }

    private fun findEarliestPendingMandatoryPeriod(
        matrix: DynamicCurriculumMatrix?,
        normalizedCompleted: Set<String>,
        normalizedOverrides: Map<String, DynamicCourseOverride>
    ): Int? {
        if (matrix == null) return null
        return matrix.courses
            .filter { course ->
                if (course.period <= 0) return@filter false
                val key = normalizeCode(course.code)
                if (key in normalizedCompleted) return@filter false
                val explicit = normalizedOverrides[key]?.roleOverride
                val effectiveRole = if (explicit == null || explicit == DynamicCourseRoleOverride.MATRIX_DEFAULT) {
                    if (course.isElective) DynamicCourseRoleOverride.ELECTIVE else DynamicCourseRoleOverride.MANDATORY
                } else {
                    explicit
                }
                effectiveRole == DynamicCourseRoleOverride.MANDATORY
            }
            .minOfOrNull { it.period }
    }

    private fun evaluateCurriculumStatusIndexed(
        cleanCode: String,
        coursesByCode: Map<String, DynamicCourseNode>,
        normalizedCompleted: Set<String>,
        satisfiedPrereqs: Set<String>,
        completedHours: Int,
        planStatusByCode: Map<String, PlannerItemStatus>,
        normalizedOverrides: Map<String, DynamicCourseOverride>,
        consecutiveWindow: Int,
        earliestPendingMandatoryPeriod: Int?
    ): PlannerCurriculumEvaluation {
        val node = coursesByCode[cleanCode]
        val period = node?.period?.takeIf { it > 0 }
        val override = normalizedOverrides[cleanCode]
        val prereqWaived = override?.prerequisiteWaived == true
        val pcWaived = override?.consecutivePeriodWaived == true
        val seatRequest = override?.seatOrClassRequest ?: DynamicSeatRequestType.NONE
        val exceedsPc = consecutiveWindow > 0 &&
            period != null &&
            override?.roleOverride != DynamicCourseRoleOverride.WAIVED &&
            !pcWaived &&
            earliestPendingMandatoryPeriod != null &&
            period >= earliestPendingMandatoryPeriod + consecutiveWindow

        val planStatus = planStatusByCode[cleanCode]
        if (planStatus != null) {
            val status = if (planStatus == PlannerItemStatus.ENROLLED) {
                PlannerAvailabilityStatus.ENROLLED
            } else {
                PlannerAvailabilityStatus.PLANNED
            }
            return PlannerCurriculumEvaluation(
                status = status,
                period = period,
                unlockedByWaiver = prereqWaived,
                exceedsConsecutivePeriods = exceedsPc,
                consecutivePeriodWaived = pcWaived,
                seatOrClassRequest = seatRequest
            )
        }

        if (cleanCode in normalizedCompleted) {
            return PlannerCurriculumEvaluation(
                status = PlannerAvailabilityStatus.COMPLETED,
                period = period,
                note = "Já concluída no seu histórico",
                seatOrClassRequest = seatRequest
            )
        }

        if (override?.roleOverride == DynamicCourseRoleOverride.WAIVED) {
            return PlannerCurriculumEvaluation(
                status = PlannerAvailabilityStatus.COMPLETED,
                period = period,
                note = "Dispensada na Grade Dinâmica",
                seatOrClassRequest = seatRequest
            )
        }

        if (node != null) {
            val missingPrereqs = node.prerequisites
                .map { normalizeCode(it) }
                .filter { it.isNotEmpty() && it !in satisfiedPrereqs }
            val missingHours = (node.minHoursRequired - completedHours).coerceAtLeast(0)

            if (missingPrereqs.isNotEmpty() || missingHours > 0) {
                val parts = mutableListOf<String>()
                if (missingPrereqs.isNotEmpty()) {
                    val prereqText = missingPrereqs.joinToString(", ") { req ->
                        val reqName = coursesByCode[req]?.name
                        if (reqName != null) "$req ($reqName)" else req
                    }
                    parts.add("Requer $prereqText")
                }
                if (missingHours > 0) {
                    parts.add("Requer ${node.minHoursRequired}h concluídas (faltam ${missingHours}h)")
                }
                if (prereqWaived) {
                    return PlannerCurriculumEvaluation(
                        status = PlannerAvailabilityStatus.AVAILABLE,
                        period = period,
                        missingPrerequisites = missingPrereqs,
                        missingHours = missingHours,
                        note = "Liberada por quebra de pré-requisito/CH · " + parts.joinToString(" · "),
                        unlockedByWaiver = true,
                        exceedsConsecutivePeriods = exceedsPc,
                        consecutivePeriodWaived = pcWaived,
                        seatOrClassRequest = seatRequest
                    )
                }
                return PlannerCurriculumEvaluation(
                    status = PlannerAvailabilityStatus.BLOCKED,
                    period = period,
                    missingPrerequisites = missingPrereqs,
                    missingHours = missingHours,
                    note = parts.joinToString(" · "),
                    exceedsConsecutivePeriods = exceedsPc,
                    consecutivePeriodWaived = pcWaived,
                    seatOrClassRequest = seatRequest
                )
            }
        }

        return PlannerCurriculumEvaluation(
            status = PlannerAvailabilityStatus.AVAILABLE,
            period = period,
            unlockedByWaiver = false,
            exceedsConsecutivePeriods = exceedsPc,
            consecutivePeriodWaived = pcWaived,
            seatOrClassRequest = seatRequest
        )
    }

    /**
     * Pré-popula o cenário principal a partir das matérias já matriculadas no semestre ativo.
     */
    fun buildInitialScenarioFromEnrolled(
        semester: String,
        enrolledDisciplines: List<DisciplineSummaryCard>,
        slotsByCourseId: Map<String, List<CourseScheduleSlotItem>>,
        offerings: List<PlannerOffering>
    ): PlannerScenario {
        val normalizedSemester = semester.trim().ifBlank { "2026.2" }.replace('.', '/')
        val items = mutableListOf<PlannerItem>()
        val addedCodes = HashSet<String>()

        for (disc in enrolledDisciplines) {
            val code = disc.code.trim().takeIf { it.isNotEmpty() }?.let(::normalizeCode)
                ?: extractCourseCode(disc.name)
                ?: continue
            if (code in addedCodes) continue

            val offering = findOffering(offerings, code) ?: continue
            if (offering.turmas.isEmpty()) continue

            val enrolledSlots = slotsByCourseId[disc.courseId].orEmpty()
            val bestTurma = pickBestMatchingTurma(offering.turmas, enrolledSlots)
            items.add(
                PlannerItem(
                    code = offering.code,
                    turmaId = bestTurma.id,
                    status = PlannerItemStatus.ENROLLED
                )
            )
            addedCodes.add(code)
        }

        return PlannerScenario(
            id = "plan-principal",
            name = "Plano $normalizedSemester · Principal",
            maxHours = 24,
            items = items,
            blockedSlots = emptySet()
        )
    }

    private fun pickBestMatchingTurma(
        turmas: List<PlannerTurma>,
        enrolledSlots: List<CourseScheduleSlotItem>
    ): PlannerTurma {
        if (enrolledSlots.isEmpty() || turmas.size == 1) return turmas.first()
        val enrolledKeys = HashSet<String>()
        for (slot in enrolledSlots) {
            val dayKey = dayKeyFromNumber(slot.dayOfWeek) ?: continue
            val parsed = UfopOfferingsCatalog.parseZeppelinScheduleString(
                "$dayKey ${slot.startTime}-${slot.endTime}"
            )
            if (parsed.isNotEmpty()) {
                parsed.forEach { enrolledKeys.add(it.key) }
            } else {
                enrolledKeys.add("${dayKey}_${slot.startTime}")
            }
        }
        val exactMatch = turmas.maxByOrNull { turma ->
            turma.slots.count { it.key in enrolledKeys }
        }
        if (exactMatch != null && exactMatch.slots.any { it.key in enrolledKeys }) {
            return exactMatch
        }
        // Fallback por sobreposição temporal no mesmo dia (ex.: horário digitado manualmente como 10:00–11:40)
        return turmas.maxByOrNull { turma ->
            var overlapMinutes = 0
            for (enrolled in enrolledSlots) {
                val dayKey = dayKeyFromNumber(enrolled.dayOfWeek) ?: continue
                val eStart = parseMinutes(enrolled.startTime) ?: continue
                val eEnd = parseMinutes(enrolled.endTime) ?: continue
                for (tSlot in turma.slots) {
                    if (!tSlot.day.equals(dayKey, ignoreCase = true)) continue
                    val tStart = parseMinutes(tSlot.time) ?: continue
                    val tEnd = parseMinutes(tSlot.end) ?: continue
                    val overlap = minOf(eEnd, tEnd) - maxOf(eStart, tStart)
                    if (overlap > 0) overlapMinutes += overlap
                }
            }
            overlapMinutes
        } ?: turmas.first()
    }

    const val DEFAULT_MAX_BACKTRACK_NODES: Int = 50_000

    /**
     * Backtracking para gerar até [maxResults] (padrão 24) combinações sem conflito:
     * - Disciplinas `ENROLLED` permanecem travadas na turma atual.
     * - Disciplinas `PLANNED` permutam entre todas as turmas disponíveis da disciplina.
     * - Respeita `blockedSlots` pessoais.
     * - Aplica ordenação MRV (disciplinas com menos turmas válidas primeiro) para falhar rápido,
     *   teto de nós visitados ([maxNodesVisited]) contra explosão exponencial `O(T^N)` e
     *   checagem cooperativa de cancelamento ([isCancelled]).
     */
    fun computeValidCombinations(
        scenario: PlannerScenario,
        offerings: List<PlannerOffering>,
        maxResults: Int = 24,
        maxNodesVisited: Int = DEFAULT_MAX_BACKTRACK_NODES,
        isCancelled: () -> Boolean = { false }
    ): List<List<PlannerCombinationAssignment>> {
        if (scenario.items.isEmpty() || maxResults <= 0 || maxNodesVisited <= 0 || isCancelled()) {
            return emptyList()
        }
        val byCode = offerings.associateBy { normalizeCode(it.code) }
        val blocked = scenario.blockedSlots

        data class Option(
            val code: String,
            val turmaId: String,
            val slotKeys: List<String>
        )

        val optionsPerItem = scenario.items.map { item ->
            val offering = byCode[normalizeCode(item.code)] ?: return emptyList()
            val rawOptions = if (item.status == PlannerItemStatus.ENROLLED) {
                val fixedTurma = findTurma(offering, item.turmaId) ?: return emptyList()
                listOf(
                    Option(
                        code = item.code,
                        turmaId = fixedTurma.id,
                        slotKeys = fixedTurma.slots.map { it.key }
                    )
                )
            } else {
                offering.turmas.map { t ->
                    Option(
                        code = item.code,
                        turmaId = t.id,
                        slotKeys = t.slots.map { it.key }
                    )
                }
            }
            if (blocked.isEmpty()) {
                rawOptions
            } else {
                rawOptions.filter { opt -> opt.slotKeys.none { it in blocked } }
            }
        }
        if (optionsPerItem.any { it.isEmpty() }) return emptyList()

        // Heurística MRV (Minimum Remaining Values): avalia primeiro disciplinas com menos opções
        // válidas (incluindo matriculadas travadas) para podar conflitos cedo.
        val searchOrder = optionsPerItem.indices.sortedWith(
            compareBy<Int> { optionsPerItem[it].size }.thenBy { it }
        )

        val results = ArrayList<List<PlannerCombinationAssignment>>()
        val usedSlots = HashSet<String>()
        val chosenByOriginalIndex = arrayOfNulls<PlannerCombinationAssignment>(optionsPerItem.size)
        var visitedNodes = 0

        fun backtrack(depth: Int) {
            if (results.size >= maxResults || visitedNodes >= maxNodesVisited || isCancelled()) return
            visitedNodes += 1
            if (depth == searchOrder.size) {
                val orderedResult = ArrayList<PlannerCombinationAssignment>(chosenByOriginalIndex.size)
                for (entry in chosenByOriginalIndex) {
                    orderedResult.add(entry!!)
                }
                results.add(orderedResult)
                return
            }
            val itemIndex = searchOrder[depth]
            for (opt in optionsPerItem[itemIndex]) {
                if (results.size >= maxResults || visitedNodes >= maxNodesVisited || isCancelled()) return
                var ok = true
                for (key in opt.slotKeys) {
                    if (key in usedSlots) {
                        ok = false
                        break
                    }
                }
                if (!ok) continue

                opt.slotKeys.forEach(usedSlots::add)
                chosenByOriginalIndex[itemIndex] =
                    PlannerCombinationAssignment(code = opt.code, turmaId = opt.turmaId)
                backtrack(depth + 1)
                chosenByOriginalIndex[itemIndex] = null
                opt.slotKeys.forEach(usedSlots::remove)
            }
        }

        backtrack(0)
        return results
    }

    fun combinationSignature(items: List<PlannerCombinationAssignment>): String =
        items
            .map { "${normalizeCode(it.code)}:${it.turmaId.uppercase(Locale.ROOT)}" }
            .sorted()
            .joinToString("|")

    fun scenarioSignature(scenario: PlannerScenario): String =
        scenario.items
            .map { "${normalizeCode(it.code)}:${it.turmaId.uppercase(Locale.ROOT)}" }
            .sorted()
            .joinToString("|")

    fun currentCombinationIndex(
        scenario: PlannerScenario,
        combinations: List<List<PlannerCombinationAssignment>>
    ): Int {
        if (combinations.isEmpty()) return -1
        val curSig = scenarioSignature(scenario)
        return combinations.indexOfFirst { combinationSignature(it) == curSig }
    }

    fun applyCombination(
        scenario: PlannerScenario,
        combination: List<PlannerCombinationAssignment>
    ): PlannerScenario {
        val byCode = combination.associateBy({ normalizeCode(it.code) }, { it.turmaId })
        val updatedItems = scenario.items.map { item ->
            val nextTurma = byCode[normalizeCode(item.code)]
            if (nextTurma != null) item.copy(turmaId = nextTurma) else item
        }
        return scenario.copy(items = updatedItems)
    }

    fun toggleTurmaInScenario(
        scenario: PlannerScenario,
        code: String,
        turmaId: String
    ): Pair<PlannerScenario, String> {
        val cleanCode = normalizeCode(code)
        val existingIdx = scenario.items.indexOfFirst { normalizeCode(it.code) == cleanCode }
        val mutable = scenario.items.toMutableList()
        return if (existingIdx >= 0) {
            val current = mutable[existingIdx]
            if (current.turmaId.equals(turmaId, ignoreCase = true)) {
                mutable.removeAt(existingIdx)
                scenario.copy(items = mutable) to "$cleanCode removida do plano"
            } else {
                mutable[existingIdx] = current.copy(turmaId = turmaId, status = PlannerItemStatus.PLANNED)
                scenario.copy(items = mutable) to "$cleanCode alterada para turma $turmaId"
            }
        } else {
            mutable.add(PlannerItem(code = cleanCode, turmaId = turmaId, status = PlannerItemStatus.PLANNED))
            scenario.copy(items = mutable) to "$cleanCode-$turmaId adicionada ao plano"
        }
    }

    fun removeDisciplineFromScenario(scenario: PlannerScenario, code: String): PlannerScenario {
        val cleanCode = normalizeCode(code)
        return scenario.copy(items = scenario.items.filterNot { normalizeCode(it.code) == cleanCode })
    }

    fun toggleItemStatus(scenario: PlannerScenario, code: String): PlannerScenario {
        val cleanCode = normalizeCode(code)
        val updated = scenario.items.map { item ->
            if (normalizeCode(item.code) == cleanCode) {
                val nextStatus = if (item.status == PlannerItemStatus.ENROLLED) {
                    PlannerItemStatus.PLANNED
                } else {
                    PlannerItemStatus.ENROLLED
                }
                item.copy(status = nextStatus)
            } else {
                item
            }
        }
        return scenario.copy(items = updated)
    }

    fun toggleBlockedSlot(scenario: PlannerScenario, day: String, time: String): Pair<PlannerScenario, Boolean> {
        val key = "${day.uppercase(Locale.ROOT)}_${time.trim()}"
        val updated = LinkedHashSet(scenario.blockedSlots)
        val isNowBlocked = if (key in updated) {
            updated.remove(key)
            false
        } else {
            updated.add(key)
            true
        }
        return scenario.copy(blockedSlots = updated) to isNowBlocked
    }

    fun filterOfferings(
        offerings: List<PlannerOffering>,
        scenario: PlannerScenario,
        occupancy: Map<String, List<PlannerOccupiedEntry>>,
        evaluationsByCode: Map<String, PlannerCurriculumEvaluation>,
        query: String,
        catalogFilter: PlannerCatalogFilter,
        deptFilter: String,
        slotFilter: PlannerSlotFilter?
    ): List<PlannerOffering> {
        val normQuery = UfopOfferingsCatalog.normalizeSearch(query)
        val itemsByCode = scenario.items.associateBy { normalizeCode(it.code) }

        return offerings.filter { offering ->
            if (deptFilter != "ALL" && !offering.department.equals(deptFilter, ignoreCase = true)) {
                return@filter false
            }
            if (normQuery.isNotEmpty()) {
                val matchesCode = UfopOfferingsCatalog.normalizeSearch(offering.code).contains(normQuery)
                val matchesName = UfopOfferingsCatalog.normalizeSearch(offering.name).contains(normQuery)
                val matchesDept = UfopOfferingsCatalog.normalizeSearch(offering.department).contains(normQuery) ||
                    UfopOfferingsCatalog.normalizeSearch(offering.departmentName).contains(normQuery)
                val matchesTurma = offering.turmas.any { turma ->
                    UfopOfferingsCatalog.normalizeSearch(turma.building).contains(normQuery) ||
                        turma.professors.any { UfopOfferingsCatalog.normalizeSearch(it).contains(normQuery) }
                }
                if (!matchesCode && !matchesName && !matchesDept && !matchesTurma) {
                    return@filter false
                }
            }

            val evalStatus = evaluationsByCode[normalizeCode(offering.code)]?.status
                ?: PlannerAvailabilityStatus.AVAILABLE
            val isBlocked = evalStatus == PlannerAvailabilityStatus.BLOCKED
            val selectedItem = itemsByCode[normalizeCode(offering.code)]

            when (catalogFilter) {
                PlannerCatalogFilter.AVAILABLE -> if (isBlocked || evalStatus == PlannerAvailabilityStatus.COMPLETED) {
                    return@filter false
                }
                PlannerCatalogFilter.SELECTED -> if (selectedItem == null) {
                    return@filter false
                }
                PlannerCatalogFilter.NO_CONFLICT -> {
                    if (isBlocked || evalStatus == PlannerAvailabilityStatus.COMPLETED) return@filter false
                    val hasFreeTurma = offering.turmas.any { turma ->
                        getTurmaConflictsWithPlan(
                            code = offering.code,
                            turma = turma,
                            occupancy = occupancy,
                            blockedSlots = scenario.blockedSlots
                        ).isEmpty()
                    }
                    if (!hasFreeTurma) return@filter false
                }
                PlannerCatalogFilter.ALL -> Unit
            }

            if (slotFilter != null) {
                val hasMatchingSlot = offering.turmas.any { turma ->
                    turma.slots.any {
                        it.day.equals(slotFilter.day, ignoreCase = true) && it.time == slotFilter.time
                    }
                }
                if (!hasMatchingSlot) return@filter false
            }
            true
        }
    }

    fun formatSlotsCompact(slots: List<PlannerSlot>): String {
        if (slots.isEmpty()) return "Horário a definir"
        val merged = mergeConsecutiveSlotsForStudies(slots)
        return merged.joinToString(" · ") { block ->
            "${dayLabel(block.dayKey)} ${block.startTime}–${block.endTime}"
        }
    }

    /**
     * Mescla slots consecutivos do mesmo dia (incluindo intervalos de 10 min entre blocos UFOP
     * como `08:20-09:10` + `09:20-10:10`) para gerar blocos contínuos limpos na aba Estudos.
     */
    fun mergeConsecutiveSlotsForStudies(slots: List<PlannerSlot>): List<PlannerMergedSlotBlock> {
        if (slots.isEmpty()) return emptyList()
        val sorted = slots.sortedWith(
            compareBy<PlannerSlot> { dayNumber(it.day) }.thenBy { parseMinutes(it.time) ?: Int.MAX_VALUE }
        )
        val merged = mutableListOf<PlannerMergedSlotBlock>()
        for (slot in sorted) {
            val dNum = dayNumber(slot.day)
            val sMin = parseMinutes(slot.time)
            val prev = merged.lastOrNull()
            val prevEndMin = prev?.let { parseMinutes(it.endTime) }
            if (prev != null &&
                prev.dayKey == slot.day &&
                sMin != null &&
                prevEndMin != null &&
                sMin >= prevEndMin &&
                (sMin - prevEndMin) <= 15
            ) {
                merged[merged.lastIndex] = prev.copy(endTime = slot.end)
            } else {
                merged.add(
                    PlannerMergedSlotBlock(
                        dayOfWeek = dNum,
                        dayKey = slot.day,
                        startTime = slot.time,
                        endTime = slot.end,
                        kind = slot.kind
                    )
                )
            }
        }
        return merged
    }

    /**
     * Prepara a prévia de confirmação para "Aplicar inclusões nas minhas matérias",
     * incluindo apenas itens `PLANNED` e deduplicando disciplinas já matriculadas em Estudos.
     */
    fun buildApplyToStudiesPreview(
        scenario: PlannerScenario,
        offerings: List<PlannerOffering>,
        existingDisciplines: List<DisciplineSummaryCard>
    ): PlannerApplyPreview {
        val existingCodes = HashSet<String>()
        val existingNormNames = HashSet<String>()
        for (disc in existingDisciplines) {
            disc.code.trim().takeIf { it.isNotEmpty() }?.let { existingCodes.add(normalizeCode(it)) }
            extractCourseCode(disc.name)?.let { existingCodes.add(it) }
            val strippedName = stripLeadingCourseCodePrefix(disc.name, disc.code)
            existingNormNames.add(UfopOfferingsCatalog.normalizeSearch(strippedName))
        }

        val byCode = offerings.associateBy { normalizeCode(it.code) }
        val toAdd = mutableListOf<PlannerStudyCourseDraft>()
        val skippedDuplicates = mutableListOf<String>()
        val skippedMissing = mutableListOf<String>()

        for (item in scenario.items) {
            if (item.status != PlannerItemStatus.PLANNED) continue
            val cleanCode = normalizeCode(item.code)
            val offering = byCode[cleanCode]
            val turma = findTurma(offering, item.turmaId)
            if (offering == null || turma == null) {
                skippedMissing.add(cleanCode)
                continue
            }

            val normOfferingName = UfopOfferingsCatalog.normalizeSearch(
                stripLeadingCourseCodePrefix(offering.name, offering.code)
            )
            if (cleanCode in existingCodes || (normOfferingName.isNotEmpty() && normOfferingName in existingNormNames)) {
                skippedDuplicates.add(cleanCode)
                continue
            }

            val building = turma.building.trim().ifBlank { "Campus UFOP" }
            val shortLoc = turma.shortBuilding.ifBlank { "UFOP" }
            val turmaLabel = turma.displayLabel
            val notes = buildString {
                append("Código: ${offering.code} · Turma $turmaLabel")
                if (offering.modality.isNotBlank()) append(" · ${offering.modality}")
                append(" · Adicionada pelo Planejador de Semestre")
            }

            toAdd.add(
                PlannerStudyCourseDraft(
                    code = offering.code,
                    displayName = "${offering.code} - ${offering.name}",
                    departmentId = offering.department.lowercase(Locale.ROOT),
                    professor = turma.professorSummary,
                    workloadHours = offering.hoursTotal.coerceAtLeast(30),
                    turmaLabel = turmaLabel,
                    building = building,
                    shortLocation = shortLoc,
                    notes = notes,
                    mergedSlots = mergeConsecutiveSlotsForStudies(turma.slots)
                )
            )
            existingCodes.add(cleanCode)
        }

        return PlannerApplyPreview(
            toAdd = toAdd,
            skippedAlreadyEnrolledCodes = skippedDuplicates,
            skippedMissingOfferings = skippedMissing
        )
    }

    /**
     * Cadastra as turmas planejadas (`PLANNED`) diretamente na aba Estudos via [CampusCoreRepository],
     * preservando deduplicação e lidando com eventuais choques de horário sem abortar as demais matérias.
     */
    fun applyPlannedDraftsToRepository(
        repository: CampusCoreRepository,
        semester: String,
        preview: PlannerApplyPreview
    ): PlannerApplyResult {
        var addedCourses = 0
        var addedSlots = 0
        val warnings = mutableListOf<String>()

        for (draft in preview.toAdd) {
            val createAttempt = runCatching {
                repository.createCourse(
                    semester = semester,
                    departmentId = draft.departmentId,
                    name = draft.displayName,
                    professor = draft.professor,
                    workloadHours = draft.workloadHours
                )
            }
            val created = createAttempt.getOrNull()
            if (created == null) {
                val err = createAttempt.exceptionOrNull()
                warnings.add("${draft.code}: ${err?.message ?: "não foi possível cadastrar"}")
                continue
            }

            addedCourses += 1
            runCatching {
                repository.updateDisciplineNotes(created.courseId, draft.notes)
            }

            for (slot in draft.mergedSlots) {
                val roomHint = when (slot.kind.uppercase(Locale.ROOT)) {
                    "P" -> "Aula prática"
                    "T" -> "Aula teórica"
                    else -> ""
                }
                val slotAdded = runCatching {
                    repository.addScheduleSlot(
                        courseId = created.courseId,
                        dayOfWeek = slot.dayOfWeek,
                        startTime = slot.startTime,
                        endTime = slot.endTime,
                        building = draft.building,
                        room = roomHint,
                        shortLocation = draft.shortLocation
                    )
                }
                if (slotAdded.isSuccess) {
                    addedSlots += 1
                } else {
                    warnings.add(
                        "${draft.code} (${dayLabel(slot.dayKey)} ${slot.startTime}): horário já ocupado em Estudos."
                    )
                }
            }
        }

        return PlannerApplyResult(
            addedCoursesCount = addedCourses,
            addedSlotsCount = addedSlots,
            skippedDuplicatesCount = preview.skippedAlreadyEnrolledCodes.size,
            slotConflictWarnings = warnings
        )
    }

    private fun parseMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(':')
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }
}
