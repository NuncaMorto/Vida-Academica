package br.ufop.campus.core.agenda

import br.ufop.campus.core.ffi.AcademicCalendarEvent
import br.ufop.campus.core.ffi.StudentProfile
import java.text.Normalizer
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Fase acadêmica do dia em relação ao período letivo ativo do estudante.
 */
enum class AcademicTermPhase {
    /** Período letivo regular em andamento. */
    IN_TERM,

    /** Reta final do semestre (últimos 14 dias antes do fim das aulas regulares / exames especiais). */
    FINALS_STRETCH,

    /** Janela oficial de Exames Especiais / finais — aulas regulares encerradas. */
    SPECIAL_EXAMS,

    /** Férias / recesso após o encerramento do semestre ativo. */
    VACATION_AFTER_TERM,

    /** Recesso anterior ao início do semestre ativo. */
    PRE_TERM_BREAK,

    /** Feriado ou recesso acadêmico dentro do semestre letivo. */
    HOLIDAY_OR_RECESS
}

/**
 * Estado acadêmico resolvido para uma data específica na Agenda e no agendador de notificações.
 */
data class AcademicTermStatus(
    val phase: AcademicTermPhase,
    val activeSemester: String,
    val targetDateIso: String,
    val daysRemainingInTerm: Int? = null,
    val nextSemesterLabel: String? = null,
    val nextSemesterStartIso: String? = null,
    val daysUntilNextSemester: Int? = null,
    val activeEventTitle: String? = null,
    val shouldSuppressRegularClasses: Boolean = false
) {
    val isBreakOrVacation: Boolean
        get() = phase == AcademicTermPhase.VACATION_AFTER_TERM ||
            phase == AcademicTermPhase.PRE_TERM_BREAK ||
            phase == AcademicTermPhase.HOLIDAY_OR_RECESS

    val isFinalsOrSpecialExams: Boolean
        get() = phase == AcademicTermPhase.FINALS_STRETCH ||
            phase == AcademicTermPhase.SPECIAL_EXAMS
}

private const val FINALS_STRETCH_WINDOW_DAYS = 14L

private val RANGE_SAME_MONTH_REGEX = Regex("""\((\d{1,2})\s+a\s+(\d{1,2})/(\d{1,2})\)""")
private val RANGE_CROSS_MONTH_REGEX = Regex("""\((\d{1,2})/(\d{1,2})\s+a\s+(\d{1,2})/(\d{1,2})\)""")
private val RANGE_TWO_DAYS_REGEX = Regex("""\((\d{1,2})\s+e\s+(\d{1,2})/(\d{1,2})\)""")

/**
 * Calcula o rótulo do próximo semestre letivo a partir do semestre atual (ex.: `2026.2` -> `2027.1`).
 */
fun computeNextSemesterLabel(semester: String): String? {
    val match = Regex("""(\d{4})[./]([12])""").find(semester.trim()) ?: return null
    val year = match.groupValues[1].toIntOrNull() ?: return null
    val term = match.groupValues[2].toIntOrNull() ?: return null
    return if (term == 1) "$year.2" else "${year + 1}.1"
}

/**
 * Resolve a fase do período letivo para [date] considerando:
 * - Limites `[semesterStartDate, semesterEndDate]` do [profile];
 * - Janela oficial de Exames Especiais no [calendarEvents] (encerra aulas regulares antes/durante finais);
 * - Feriados e recessos oficiais (respeitando escopo de campus quando municipal);
 * - Próximo período letivo conhecido em [nextSemesterEvents] para contagem regressiva nas férias.
 */
fun resolveAcademicTermStatus(
    date: LocalDate,
    profile: StudentProfile,
    calendarEvents: List<AcademicCalendarEvent>,
    nextSemesterEvents: List<AcademicCalendarEvent> = emptyList()
): AcademicTermStatus {
    val activeSemester = profile.activeSemester.ifBlank { "2026.2" }
    val targetIso = date.toString()
    val startDate = parseIsoDateSafe(profile.semesterStartDate)
    val endDate = parseIsoDateSafe(profile.semesterEndDate)
    val hasValidBounds = startDate != null && endDate != null && !endDate.isBefore(startDate)

    val specialExamsWindow = findSpecialExamsWindow(calendarEvents, endDate)
    val effectiveTermEnd = when {
        endDate != null && specialExamsWindow != null -> maxOf(endDate, specialExamsWindow.second)
        else -> endDate
    }
    val regularClassesEnd = when {
        specialExamsWindow != null && startDate != null && specialExamsWindow.first.isAfter(startDate) ->
            specialExamsWindow.first.minusDays(1)
        else -> endDate
    }

    val nextSemesterLabel = computeNextSemesterLabel(activeSemester)
    val nextSemesterStart = findTermStartDate(nextSemesterEvents)

    // 1. Antes do início do semestre letivo ativo
    if (hasValidBounds && date.isBefore(startDate!!)) {
        val daysUntilStart = ChronoUnit.DAYS.between(date, startDate).toInt().coerceAtLeast(0)
        return AcademicTermStatus(
            phase = AcademicTermPhase.PRE_TERM_BREAK,
            activeSemester = activeSemester,
            targetDateIso = targetIso,
            nextSemesterLabel = activeSemester,
            nextSemesterStartIso = startDate.toString(),
            daysUntilNextSemester = daysUntilStart,
            activeEventTitle = "Recesso antes de $activeSemester",
            shouldSuppressRegularClasses = true
        )
    }

    // 2. Após o término efetivo do semestre (incluindo Exames Especiais) -> Férias
    if (hasValidBounds && effectiveTermEnd != null && date.isAfter(effectiveTermEnd)) {
        val daysUntilNext = nextSemesterStart
            ?.takeIf { !it.isBefore(date) }
            ?.let { ChronoUnit.DAYS.between(date, it).toInt() }
        return AcademicTermStatus(
            phase = AcademicTermPhase.VACATION_AFTER_TERM,
            activeSemester = activeSemester,
            targetDateIso = targetIso,
            nextSemesterLabel = nextSemesterLabel,
            nextSemesterStartIso = nextSemesterStart?.toString(),
            daysUntilNextSemester = daysUntilNext,
            activeEventTitle = "Férias acadêmicas",
            shouldSuppressRegularClasses = true
        )
    }

    // 3. Janela oficial de Exames Especiais / Finais (aulas regulares encerradas)
    if (specialExamsWindow != null &&
        !date.isBefore(specialExamsWindow.first) &&
        !date.isAfter(specialExamsWindow.second)
    ) {
        val daysRemaining = ChronoUnit.DAYS.between(date, specialExamsWindow.second).toInt().coerceAtLeast(0)
        return AcademicTermStatus(
            phase = AcademicTermPhase.SPECIAL_EXAMS,
            activeSemester = activeSemester,
            targetDateIso = targetIso,
            daysRemainingInTerm = daysRemaining,
            nextSemesterLabel = nextSemesterLabel,
            nextSemesterStartIso = nextSemesterStart?.toString(),
            activeEventTitle = "Período de Exames Especiais",
            shouldSuppressRegularClasses = true
        )
    }

    // 4. Feriado ou Recesso acadêmico dentro do semestre (respeitando campus em feriados municipais)
    val matchingBreakEvent = findMatchingHolidayOrRecess(
        date = date,
        calendarEvents = calendarEvents,
        campusName = profile.campusName
    )
    if (matchingBreakEvent != null) {
        return AcademicTermStatus(
            phase = AcademicTermPhase.HOLIDAY_OR_RECESS,
            activeSemester = activeSemester,
            targetDateIso = targetIso,
            activeEventTitle = matchingBreakEvent.title,
            shouldSuppressRegularClasses = true
        )
    }

    // 5. Reta final do semestre (últimos 14 dias de aulas regulares)
    if (hasValidBounds && regularClassesEnd != null) {
        val daysToRegularEnd = ChronoUnit.DAYS.between(date, regularClassesEnd)
        if (daysToRegularEnd in 0..FINALS_STRETCH_WINDOW_DAYS) {
            return AcademicTermStatus(
                phase = AcademicTermPhase.FINALS_STRETCH,
                activeSemester = activeSemester,
                targetDateIso = targetIso,
                daysRemainingInTerm = daysToRegularEnd.toInt(),
                activeEventTitle = if (specialExamsWindow != null) {
                    "Reta final de aulas antes dos Exames Especiais"
                } else {
                    "Reta final do semestre $activeSemester"
                },
                shouldSuppressRegularClasses = false
            )
        }
    }

    val daysRemaining = regularClassesEnd?.let {
        ChronoUnit.DAYS.between(date, it).toInt().coerceAtLeast(0)
    }
    return AcademicTermStatus(
        phase = AcademicTermPhase.IN_TERM,
        activeSemester = activeSemester,
        targetDateIso = targetIso,
        daysRemainingInTerm = daysRemaining,
        shouldSuppressRegularClasses = false
    )
}

private fun findSpecialExamsWindow(
    events: List<AcademicCalendarEvent>,
    semesterEndDate: LocalDate?
): Pair<LocalDate, LocalDate>? {
    val match = events.firstOrNull { event ->
        val norm = normalizeForSearch(event.title)
        (norm.contains("periodo de exames especiais") || norm.contains("exames especiais")) &&
            !norm.contains("bcc104") &&
            !norm.contains("bcc701")
    } ?: return null

    val baseDate = parseIsoDateSafe(match.eventDate) ?: return null
    val parsedRange = extractDateRangeFromTitle(match.title, baseDate)
    if (parsedRange != null) return parsedRange

    val end = if (semesterEndDate != null && !semesterEndDate.isBefore(baseDate)) {
        semesterEndDate
    } else {
        baseDate
    }
    return baseDate to end
}

private fun findTermStartDate(events: List<AcademicCalendarEvent>): LocalDate? {
    val match = events.firstOrNull { event ->
        val norm = normalizeForSearch(event.title)
        norm.contains("inicio das aulas") || norm.contains("inicio do periodo letivo")
    } ?: return null
    return parseIsoDateSafe(match.eventDate)
}

private fun findMatchingHolidayOrRecess(
    date: LocalDate,
    calendarEvents: List<AcademicCalendarEvent>,
    campusName: String
): AcademicCalendarEvent? {
    val normCampus = normalizeForSearch(campusName)
    return calendarEvents.firstOrNull { event ->
        val normCat = normalizeForSearch(event.category)
        val normTitle = normalizeForSearch(event.title)
        val isBreakCategory = normCat.contains("feriado") || normCat.contains("recesso")
        if (!isBreakCategory) return@firstOrNull false

        // Ignora feriado municipal de outro campus quando o campus do aluno é conhecido
        if (normTitle.contains("feriado municipal") && normCampus.isNotBlank()) {
            val matchesCampus = when {
                normCampus.contains("ouro preto") -> normTitle.contains("ouro preto")
                normCampus.contains("mariana") -> normTitle.contains("mariana")
                normCampus.contains("monlevade") -> normTitle.contains("monlevade")
                normCampus.contains("ipatinga") -> normTitle.contains("ipatinga")
                else -> true
            }
            if (!matchesCampus) return@firstOrNull false
        }

        val eventDate = parseIsoDateSafe(event.eventDate) ?: return@firstOrNull false
        val range = extractDateRangeFromTitle(event.title, eventDate)
        if (range != null) {
            !date.isBefore(range.first) && !date.isAfter(range.second)
        } else {
            date == eventDate
        }
    }
}

internal fun extractDateRangeFromTitle(title: String, baseDate: LocalDate): Pair<LocalDate, LocalDate>? {
    RANGE_CROSS_MONTH_REGEX.find(title)?.let { m ->
        val d1 = m.groupValues[1].toIntOrNull() ?: return@let
        val m1 = m.groupValues[2].toIntOrNull() ?: return@let
        val d2 = m.groupValues[3].toIntOrNull() ?: return@let
        val m2 = m.groupValues[4].toIntOrNull() ?: return@let
        val start = runCatching { LocalDate.of(baseDate.year, m1, d1) }.getOrNull() ?: return@let
        val endYear = if (m2 < m1) baseDate.year + 1 else baseDate.year
        val end = runCatching { LocalDate.of(endYear, m2, d2) }.getOrNull() ?: return@let
        if (!end.isBefore(start)) return start to end
    }
    RANGE_SAME_MONTH_REGEX.find(title)?.let { m ->
        val d1 = m.groupValues[1].toIntOrNull() ?: return@let
        val d2 = m.groupValues[2].toIntOrNull() ?: return@let
        val month = m.groupValues[3].toIntOrNull() ?: return@let
        val start = runCatching { LocalDate.of(baseDate.year, month, d1) }.getOrNull() ?: return@let
        val end = runCatching { LocalDate.of(baseDate.year, month, d2) }.getOrNull() ?: return@let
        if (!end.isBefore(start)) return start to end
    }
    RANGE_TWO_DAYS_REGEX.find(title)?.let { m ->
        val d1 = m.groupValues[1].toIntOrNull() ?: return@let
        val d2 = m.groupValues[2].toIntOrNull() ?: return@let
        val month = m.groupValues[3].toIntOrNull() ?: return@let
        val start = runCatching { LocalDate.of(baseDate.year, month, d1) }.getOrNull() ?: return@let
        val end = runCatching { LocalDate.of(baseDate.year, month, d2) }.getOrNull() ?: return@let
        if (!end.isBefore(start)) return start to end
    }
    return null
}

private fun parseIsoDateSafe(raw: String?): LocalDate? {
    val clean = raw?.trim().orEmpty()
    if (clean.isBlank()) return null
    return runCatching { LocalDate.parse(clean) }.getOrNull()
}

private fun normalizeForSearch(raw: String): String {
    val decomposed = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{Mn}+"), "")
}
