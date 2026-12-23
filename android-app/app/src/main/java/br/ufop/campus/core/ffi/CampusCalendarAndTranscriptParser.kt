package br.ufop.campus.core.ffi

import br.ufop.campus.core.security.SecurePdfProcessor
import br.ufop.campus.core.uniffi.CampusException
import br.ufop.campus.core.uniffi.ParsedTranscriptDocument
import br.ufop.campus.core.uniffi.ParsedTranscriptEntry
import br.ufop.campus.core.uniffi.computeTranscriptCreReport
import br.ufop.campus.core.uniffi.parseAcademicCalendarText
import br.ufop.campus.core.uniffi.parseAcademicTranscriptText
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.LocalDate
import kotlin.math.roundToInt

private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""")

internal fun normalizeSearchText(value: String): String =
    stripDiacriticsLower(value).trim()

internal fun resolveYearFromSemesterLabel(
    semester: String?,
    fallbackYear: Int = LocalDate.now().year
): Int {
    val parsed = semester?.let {
        Regex("""(\d{4})""").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }
    return if (parsed != null && parsed in 1990..2100) parsed else fallbackYear.coerceIn(1990, 2100)
}

internal fun parseDueDateParts(
    dueDateInput: String,
    defaultYear: Int = LocalDate.now().year
): Triple<String, String, String> {
    val safeYear = defaultYear.coerceIn(1990, 2100)
    val trimmed = dueDateInput.trim()
    val monthNumToShort = mapOf(
        "01" to "JAN", "02" to "FEV", "03" to "MAR", "04" to "ABR",
        "05" to "MAI", "06" to "JUN", "07" to "JUL", "08" to "AGO",
        "09" to "SET", "10" to "OUT", "11" to "NOV", "12" to "DEZ"
    )
    val monthShortToNum = monthNumToShort.entries.associate { (k, v) -> v to k }

    // Formato ISO: YYYY-MM-DD
    val isoParts = trimmed.split("-")
    if (isoParts.size == 3 && isoParts[0].length == 4) {
        val monthNum = isoParts[1].padStart(2, '0')
        val dayNum = isoParts[2].take(2).padStart(2, '0')
        val monthShort = monthNumToShort[monthNum] ?: "NOV"
        return Triple("${isoParts[0]}-$monthNum-$dayNum", dayNum, monthShort)
    }

    // Formato DD/MM, DD/MM/YYYY ou DD MMM
    val tokens = trimmed.replace("/", " ").split(Regex("\\s+")).filter { it.isNotBlank() }
    if (tokens.size >= 2) {
        val dayNum = tokens[0].filter { it.isDigit() }.padStart(2, '0').ifBlank { "28" }
        val second = tokens[1].uppercase()
        val monthShort = when {
            second in monthShortToNum -> second
            second.padStart(2, '0') in monthNumToShort -> monthNumToShort[second.padStart(2, '0')] ?: "NOV"
            else -> monthShortToNum.keys.firstOrNull { second.startsWith(it) } ?: "NOV"
        }
        val monthNum = monthShortToNum[monthShort] ?: "11"
        val explicitYear = tokens.getOrNull(2)
            ?.filter { it.isDigit() }
            ?.takeIf { it.length == 4 }
            ?.toIntOrNull()
            ?.takeIf { it in 1990..2100 }
        val resolvedYear = explicitYear ?: safeYear
        return Triple("$resolvedYear-$monthNum-$dayNum", dayNum, monthShort)
    }

    return Triple("$safeYear-11-28", "28", "NOV")
}

internal fun parseOfficialCalendarEvents(
    rawText: String,
    semester: String,
    defaultYear: Int
): List<AcademicCalendarEvent> = parseAcademicCalendarText(
    rawText = rawText,
    semester = semester,
    defaultYear = defaultYear.coerceAtLeast(1900).toUInt()
).map { ev ->
    AcademicCalendarEvent(
        id = ev.id,
        semester = ev.semester,
        eventDate = ev.eventDate,
        dayNumber = ev.dayNumber,
        monthShort = ev.monthShort,
        title = ev.title,
        category = ev.category
    )
}

internal fun parseTranscriptDocument(rawText: String): ParsedTranscriptDocument = try {
    parseAcademicTranscriptText(rawText)
} catch (err: CampusException) {
    throw IllegalArgumentException(
        err.message ?: "Não foi possível identificar disciplinas neste Histórico Escolar da UFOP.",
        err
    )
}

internal fun computeCreReportFromEntries(
    entries: List<TranscriptCourseEntry>,
    totalRequiredHours: Int,
    importedCompletedHours: Int
): AcademicCreReport {
    val uniffiEntries = entries.map { entry ->
        ParsedTranscriptEntry(
            id = entry.id,
            semester = entry.semester,
            code = entry.code,
            name = entry.name,
            workloadHours = entry.workloadHours.coerceAtLeast(0).toUInt(),
            grade = entry.grade,
            absences = entry.absences.coerceAtLeast(0).toUInt(),
            totalClasses = entry.totalClasses.coerceAtLeast(0).toUInt(),
            status = entry.status,
            professor = entry.professor
        )
    }
    val report = computeTranscriptCreReport(
        entries = uniffiEntries,
        totalRequiredHours = totalRequiredHours.coerceAtLeast(0).toUInt(),
        extraCourses = emptyList()
    )
    val computedCompleted = report.completedHours.toInt()
    val effectiveCompleted = if (computedCompleted > 0) computedCompleted else importedCompletedHours
    return AcademicCreReport(
        overallCre = report.overallCre,
        totalRequiredHours = report.totalRequiredHours.toInt(),
        completedHours = effectiveCompleted,
        totalApproved = report.totalApproved.toInt(),
        totalFailedByGrade = report.totalFailedByGrade.toInt(),
        totalFailedByAbsence = report.totalFailedByAbsence.toInt(),
        semesters = report.semesters.map { sem ->
            SemesterCreSummary(
                semester = sem.semester,
                cre = sem.cre,
                totalWorkloadHours = sem.totalWorkloadHours.toInt(),
                approvedCount = sem.approvedCount.toInt(),
                failedCount = sem.failedCount.toInt(),
                inProgressCount = sem.inProgressCount.toInt(),
                courses = sem.courses.map { c ->
                    TranscriptCourseEntry(
                        id = c.id,
                        semester = c.semester,
                        code = c.code,
                        name = c.name,
                        workloadHours = c.workloadHours.toInt(),
                        grade = c.grade,
                        absences = c.absences.toInt(),
                        totalClasses = c.totalClasses.toInt(),
                        status = c.status,
                        professor = c.professor
                    )
                }
            )
        }
    )
}

internal fun computeCalendarSignatureSha256(
    version: String,
    semester: String,
    publishedBy: String,
    publishedAt: String,
    events: List<AcademicCalendarEvent>
): String {
    val canonical = buildString {
        append("ufop-cal-v1|")
        append(version).append('|')
        append(semester).append('|')
        append(publishedBy).append('|')
        append(publishedAt).append('|')
        events.sortedWith(
            compareBy<AcademicCalendarEvent> { it.eventDate }
                .thenBy { it.id }
                .thenBy { it.title }
        ).forEach { ev ->
            append(ev.id).append(':')
            append(ev.semester).append(':')
            append(ev.eventDate).append(':')
            append(ev.dayNumber).append(':')
            append(ev.monthShort).append(':')
            append(ev.title).append(':')
            append(ev.category).append(';')
        }
    }
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(canonical.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

internal fun calendarPackageToJson(pkg: AcademicCalendarUpdatePackage): JSONObject {
    val eventsArr = JSONArray()
    pkg.events.forEach { ev ->
        eventsArr.put(
            JSONObject().apply {
                put("id", ev.id)
                put("semester", ev.semester)
                put("eventDate", ev.eventDate)
                put("dayNumber", ev.dayNumber)
                put("monthShort", ev.monthShort)
                put("title", ev.title)
                put("category", ev.category)
            }
        )
    }
    return JSONObject().apply {
        put("format", "ufopcal-v1")
        put("version", pkg.version)
        put("semester", pkg.semester)
        put("publishedBy", pkg.publishedBy)
        put("publishedAt", pkg.publishedAt)
        put("signatureSha256", pkg.signatureSha256)
        put("events", eventsArr)
    }
}

internal fun parseCalendarPackageFromJson(obj: JSONObject?): AcademicCalendarUpdatePackage? {
    if (obj == null) return null
    val version = obj.optNonNullString("version").trim()
    val semester = obj.optNonNullString("semester").trim()
    val publishedBy = obj.optNonNullString("publishedBy").trim()
    val publishedAt = obj.optNonNullString("publishedAt").trim()
    val signatureSha256 = obj.optNonNullString("signatureSha256").trim()
    if (version.isEmpty() || semester.isEmpty() || signatureSha256.isEmpty()) return null

    val eventsArr = obj.optJSONArray("events") ?: return null
    val parsedEvents = mutableListOf<AcademicCalendarEvent>()
    for (i in 0 until eventsArr.length()) {
        val evObj = eventsArr.optJSONObject(i) ?: continue
        val evId = evObj.optNonNullString("id").trim()
        val evSemester = evObj.optNonNullString("semester", semester).trim()
        val eventDate = evObj.optNonNullString("eventDate").trim()
        val title = evObj.optNonNullString("title").trim()
        if (evId.isEmpty() || eventDate.isEmpty() || title.isEmpty()) continue
        val (_, parsedDay, parsedMonth) = parseDueDateParts(
            dueDateInput = eventDate,
            defaultYear = resolveYearFromSemesterLabel(evSemester)
        )
        parsedEvents.add(
            AcademicCalendarEvent(
                id = evId,
                semester = evSemester,
                eventDate = eventDate,
                dayNumber = evObj.optNonNullString("dayNumber", parsedDay).ifBlank { parsedDay },
                monthShort = evObj.optNonNullString("monthShort", parsedMonth).ifBlank { parsedMonth },
                title = title,
                category = evObj.optNonNullString("category", "Acadêmico").ifBlank { "Acadêmico" }
            )
        )
    }
    if (parsedEvents.isEmpty()) return null
    return AcademicCalendarUpdatePackage(
        version = version,
        semester = semester,
        publishedBy = publishedBy,
        publishedAt = publishedAt,
        signatureSha256 = signatureSha256,
        events = parsedEvents
    )
}

internal fun extractPdfTextWithPdfBox(pdfBytes: ByteArray): String {
    require(pdfBytes.isNotEmpty()) { "Arquivo PDF vazio." }
    return SecurePdfProcessor.loadDocumentInMemoryOnly(pdfBytes).use { doc ->
        PDFTextStripper().apply {
            sortByPosition = true
        }.getText(doc)
    }
}

internal fun normalizeDedupKey(raw: String): String =
    normalizeSearchText(raw)
        .replace(NON_ALNUM_REGEX, " ")
        .trim()

internal fun roundCre2(value: Double): Double =
    if (!value.isFinite()) 0.0 else (value * 100.0).roundToInt() / 100.0

internal fun parseIsoDateOrNull(isoDate: String): LocalDate? = try {
    val clean = isoDate.trim()
    if (clean.length < 10) null else LocalDate.parse(clean.take(10))
} catch (_: Throwable) {
    null
}

internal fun parseIsoDateOrToday(isoDate: String): LocalDate =
    parseIsoDateOrNull(isoDate) ?: LocalDate.now()

internal fun formatPortugueseDate(isoDate: String): String =
    parseIsoDateOrNull(isoDate)?.let { formatPortugueseDate(it) } ?: isoDate

internal fun formatPortugueseDate(date: LocalDate): String {
    val weekday = when (date.dayOfWeek.value) {
        1 -> "Segunda-feira"
        2 -> "Terça-feira"
        3 -> "Quarta-feira"
        4 -> "Quinta-feira"
        5 -> "Sexta-feira"
        6 -> "Sábado"
        7 -> "Domingo"
        else -> "Segunda-feira"
    }
    return "$weekday, ${date.dayOfMonth} de ${portugueseMonthLower(date.monthValue)}"
}

internal fun formatMonthYearLabel(date: LocalDate): String {
    val monthCap = portugueseMonthLower(date.monthValue).replaceFirstChar { it.titlecase() }
    return "$monthCap ${date.year}"
}

internal fun portugueseMonthLower(month: Int): String = when (month) {
    1 -> "janeiro"
    2 -> "fevereiro"
    3 -> "março"
    4 -> "abril"
    5 -> "maio"
    6 -> "junho"
    7 -> "julho"
    8 -> "agosto"
    9 -> "setembro"
    10 -> "outubro"
    11 -> "novembro"
    12 -> "dezembro"
    else -> "novembro"
}

internal fun toCourseScheduleSlotItem(slot: SlotSeed): CourseScheduleSlotItem =
    CourseScheduleSlotItem(
        slotId = slot.slotId,
        courseId = slot.courseId,
        dayOfWeek = slot.dayOfWeek,
        dayLabel = dayLabelFor(slot.dayOfWeek),
        startTime = slot.startTime,
        endTime = slot.endTime,
        building = slot.building,
        room = slot.room,
        shortLocation = slot.shortLocation
    )

internal fun dayLabelFor(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> "SEG"
    2 -> "TER"
    3 -> "QUA"
    4 -> "QUI"
    5 -> "SEX"
    6 -> "SÁB"
    7 -> "DOM"
    else -> "SEG"
}

internal fun buildShortLocation(building: String, room: String): String {
    if (isEadIndicatorText(building) || building.contains("Ensino a Distância", ignoreCase = true) || building.contains("Ensino a Distancia", ignoreCase = true)) {
        return "EAD"
    }
    val shortB = building.trim()
        .removePrefix("Prédio ")
        .removePrefix("Bloco ")
        .trim()
    val shortR = room.trim()
        .removePrefix("Sala ")
        .replace("Laboratório ", "Lab ")
        .trim()
    return when {
        shortB.isNotEmpty() && shortR.isNotEmpty() -> "$shortB · $shortR"
        shortB.isNotEmpty() -> shortB
        shortR.isNotEmpty() -> shortR
        else -> "UFOP"
    }
}

internal fun timesOverlap(startA: String, endA: String, startB: String, endB: String): Boolean {
    val a0 = parseMinutes(startA) ?: return startA == startB
    val a1 = parseMinutes(endA) ?: return startA == startB
    val b0 = parseMinutes(startB) ?: return startA == startB
    val b1 = parseMinutes(endB) ?: return startA == startB
    if (a0 >= a1 || b0 >= b1) return startA == startB
    return a0 < b1 && b0 < a1
}

internal fun parseMinutes(hhmm: String): Int? {
    val parts = hhmm.trim().split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

internal fun JSONObject.optNonNullString(key: String, fallback: String = ""): String =
    if (isNull(key)) fallback else optString(key, fallback)

internal fun resolveCourseCode(course: CourseSeed, notesByCourseId: Map<String, String>): String {
    val currentNotes = notesByCourseId[course.courseId] ?: course.initialNotes
    return deriveCourseCodeFallback(course.code, currentNotes, course.courseId, course.name)
}
