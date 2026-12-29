package br.ufop.campus.ui.timetable

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.FriendScheduleInfo
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.ffi.TimetableCell
import br.ufop.campus.core.ffi.TimetableRow
import br.ufop.campus.core.ffi.stripLeadingCourseCodePrefix
import br.ufop.campus.core.map.extractCourseSectionFromNotes
import br.ufop.campus.core.map.isEadMapLocation
import java.io.File
import java.util.Base64
import kotlin.math.max

internal val TIME_COLUMN_WIDTH: Dp = 64.dp
internal val REDUCED_TIME_COLUMN_WIDTH: Dp = 56.dp
internal val HEADER_ROW_HEIGHT: Dp = 36.dp
internal val REDUCED_HEADER_ROW_HEIGHT: Dp = 28.dp
internal val CELL_ROW_HEIGHT: Dp = 76.dp
internal val REDUCED_CELL_ROW_HEIGHT: Dp = 48.dp

/**
 * Escala métricas verticais/horizontais da grade semanal conforme `fontScale` (>= 1.0x),
 * evitando cortes em fontes grandes (1.3x–1.95x) mantendo o alinhamento entre coluna de horários e dias.
 */
internal fun scaledTimetableMetric(
    base: Dp,
    fontScale: Float,
    maxScale: Float = 1.55f
): Dp {
    val factor = fontScale.coerceIn(1f, maxScale)
    return (base.value * factor).dp
}

/**
 * Ajusta o diâmetro mínimo do badge circular de avatar para acomodar 2 iniciais (ex.: "GM")
 * sem corte sob `fontScale` aumentado.
 */
internal fun resolveAvatarBadgeSize(
    baseSize: Dp,
    fontScale: Float,
    maxScale: Float = 1.35f
): Dp {
    val factor = fontScale.coerceIn(1f, maxScale)
    return (baseSize.value * factor).dp
}

/**
 * Preserva o semestre escolhido manualmente pelo usuário na Grade Semanal durante
 * recomposições por bloqueio do app ou mudança de tema/fonte, atualizando automaticamente
 * apenas quando o semestre ativo do perfil realmente mudar ou o semestre salvo não existir mais.
 */
internal fun resolveTimetableSemesterAfterProfileUpdate(
    currentSelectedSemester: String,
    previousProfileSemester: String,
    newProfileSemester: String,
    availableSemesters: List<String>
): String {
    if (previousProfileSemester != newProfileSemester) {
        return newProfileSemester
    }
    if (currentSelectedSemester in availableSemesters) {
        return currentSelectedSemester
    }
    return newProfileSemester.takeIf { it in availableSemesters }
        ?: availableSemesters.firstOrNull()
        ?: newProfileSemester
}

internal val FULL_WEEK_DAYS = listOf(
    1 to "SEG",
    2 to "TER",
    3 to "QUA",
    4 to "QUI",
    5 to "SEX",
    6 to "SÁB"
)

internal val FIVE_WEEK_DAYS = FULL_WEEK_DAYS.take(5)

internal fun resolveDisplayedWeekDays(
    rawRows: List<TimetableRow>,
    showFullDayGrid: Boolean
): List<Pair<Int, String>> {
    val hasSaturday = rawRows.any { row -> row.cellsByDay[6] != null }
    return if (hasSaturday || showFullDayGrid) FULL_WEEK_DAYS else FIVE_WEEK_DAYS
}

internal sealed interface TimetableGridBand {
    data class SlotRow(val row: TimetableRow) : TimetableGridBand
    data class CollapsedEmptyGap(
        val id: String,
        val startTime: String,
        val endTime: String,
        val label: String,
        val hiddenRowCount: Int
    ) : TimetableGridBand
}

internal fun fullDayNamePt(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> "Segunda-feira"
    2 -> "Terça-feira"
    3 -> "Quarta-feira"
    4 -> "Quinta-feira"
    5 -> "Sexta-feira"
    6 -> "Sábado"
    7 -> "Domingo"
    else -> "Dia letivo"
}

data class TimetableDisplayedHeaderState(
    val semester: String,
    val daysCount: Int,
    val friendName: String? = null
)

internal data class SelectedTimetableCellDetail(
    val cell: TimetableCell,
    val dayOfWeek: Int,
    val dayFullName: String,
    val startTime: String,
    val endTime: String,
    val fullLocation: String,
    val professor: String,
    val rawLocationForMap: String = fullLocation,
    val section: String = "",
    val isEad: Boolean = false,
    val currentAbsences: Int? = null,
    val maxAbsences: Int? = null,
    val scheduleDaysSummary: String = "",
    val rowStartTime: String = startTime
) {
    val selectionKey: String
        get() = buildTimetableCellSelectionKey(
            dayOfWeek = dayOfWeek,
            rowStartTime = rowStartTime,
            cell = cell
        )
}

internal fun buildTimetableCellSelectionKey(
    dayOfWeek: Int,
    rowStartTime: String,
    cell: TimetableCell
): String = "${dayOfWeek}_${rowStartTime}_${cell.slotId.ifBlank { cell.courseId }}"

internal fun formatTimetableCompactCellLocation(raw: String): String {
    val short = formatTimetableShortLocation(raw)
    if (short == "EAD" || short == "UFOP") return short
    return short
        .replace(Regex("""(?i)\bSala\s+"""), "")
        .replace(Regex("""\s*·\s*"""), " · ")
        .trim()
}

internal fun isEadLocation(raw: String): Boolean = isEadMapLocation(raw)

/**
 * Formata o local curto de forma limpa e legível nas células da grade
 * (ex.: "ICEB · Sala 19", "Bloco · Sala 205", "EAD", ou sigla do prédio como "EM" quando sem sala).
 */
internal fun formatTimetableShortLocation(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return "UFOP"
    if (isEadLocation(trimmed)) return "EAD"

    val rawTokens = trimmed
        .replace('•', '·')
        .replace("–", "-")
        .replace("—", "-")
        .split(Regex("\\s*[·\\-]\\s*"))
        .map { token ->
            token.trim().trim { ch ->
                ch == '-' || ch == '–' || ch == '—' || ch == '·' || ch == '/' || ch == ',' || ch == ':' || ch == '.'
            }.trim()
        }
        .filter { it.isNotEmpty() }

    if (rawTokens.isEmpty()) return "UFOP"

    val cleanedTokens = rawTokens.mapIndexed { index, token ->
        val lower = token.lowercase()
        when {
            lower == "escola de minas" -> "EM"
            lower == "instituto de ciências exatas e biológicas" ||
                lower == "instituto de ciencias exatas e biologicas" -> "ICEB"
            lower == "instituto de ciências sociais aplicadas" ||
                lower == "instituto de ciencias sociais aplicadas" -> "ICSA"
            lower == "instituto de ciências humanas e sociais" ||
                lower == "instituto de ciencias humanas e sociais" -> "ICHS"
            lower == "instituto de ciências exatas e aplicadas" ||
                lower == "instituto de ciencias exatas e aplicadas" -> "ICEA"
            lower == "instituto de filosofia, artes e cultura" ||
                lower == "instituto de filosofia artes e cultura" -> "IFAC"
            lower == "escola de direito, turismo e museologia" ||
                lower == "escola de direito turismo e museologia" -> "EDTM"
            lower == "escola de farmácia" || lower == "escola de farmacia" -> "EF"
            lower == "escola de nutrição" || lower == "escola de nutricao" -> "ENUT"
            lower == "escola de medicina" -> "EMED"
            lower == "escola de educação física" || lower == "escola de educacao fisica" -> "EEF"
            lower.startsWith("bloco de salas") -> "Bloco"
            lower == "pavilhão de aulas" || lower == "pavilhao de aulas" -> "Pavilhão"
            lower.startsWith("sala ") -> "Sala " + token.substring(5).trim()
            index > 0 && Regex("^\\d+[A-Za-z]?$").matches(token) -> "Sala $token"
            lower.startsWith("laborat") -> token.replaceFirst(Regex("(?i)^laborat[oó]rios?\\b"), "Lab").trim()
            lower.contains("teór") || lower.contains("teor") -> "Teórica"
            lower.contains("prát") || lower.contains("prat") -> "Prática"
            lower.startsWith("aula ") -> token.substring(5).trim()
            else -> token
        }
    }.filter { it.isNotEmpty() }.distinct()

    if (cleanedTokens.isEmpty()) return "UFOP"

    val hasConcreteRoom = cleanedTokens.any { token ->
        val l = token.lowercase()
        l.startsWith("sala ") || l.startsWith("lab") || l.startsWith("audit") || l.startsWith("anfiteatro")
    }
    val finalTokens = if (hasConcreteRoom) {
        cleanedTokens.filterNot { it == "Teórica" || it == "Prática" }
    } else {
        cleanedTokens
    }

    return finalTokens.ifEmpty { cleanedTokens }.joinToString(" · ")
}

private val STANDARD_UFOP_TIME_SLOTS = listOf(
    "07:30" to "09:10",
    "09:20" to "11:00",
    "13:30" to "15:10",
    "15:20" to "17:00",
    "17:10" to "18:50",
    "19:00" to "20:40",
    "20:50" to "22:30"
)

internal const val MAX_FRIEND_AVATAR_BASE64_CHARS: Int = 1_500_000
internal const val MAX_FRIEND_AVATAR_DECODED_BYTES: Int = 1_024 * 1024
internal const val FRIEND_AVATAR_MAX_SIDE_PX: Int = 192
internal const val FRIEND_AVATAR_CACHE_MAX_KB: Int = 4 * 1024
internal const val LOCAL_AVATAR_CACHE_MAX_KB: Int = 2 * 1024

internal val friendAvatarBitmapCache: LruCache<String, Bitmap> by lazy {
    object : LruCache<String, Bitmap>(FRIEND_AVATAR_CACHE_MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }
}
internal val localAvatarBitmapCache: LruCache<String, Bitmap> by lazy {
    object : LruCache<String, Bitmap>(LOCAL_AVATAR_CACHE_MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }
}

internal data class GradeAvatarSource(
    val displayName: String,
    val avatarBase64: String?,
    val avatarFilePath: String?
)

internal fun resolveGradeSelectorAvatarSource(
    activeFriend: FriendScheduleInfo?,
    studentProfile: StudentProfile
): GradeAvatarSource = if (activeFriend != null) {
    GradeAvatarSource(
        displayName = activeFriend.friendName.trim().ifBlank { "Amigo" },
        avatarBase64 = activeFriend.avatarBase64?.trim()?.takeIf { it.isNotEmpty() },
        avatarFilePath = null
    )
} else {
    GradeAvatarSource(
        displayName = studentProfile.fullName.trim().ifBlank { "Você" },
        avatarBase64 = null,
        avatarFilePath = studentProfile.avatarPath?.trim()?.takeIf { it.isNotEmpty() }
    )
}

internal fun buildTimetableHeaderSubtitle(
    effectiveSemester: String,
    timetableSemester: String,
    activeFriend: FriendScheduleInfo?
): String {
    if (activeFriend == null) {
        return "Semestre $effectiveSemester"
    }
    val course = activeFriend.courseName.trim()
    return if (course.isNotEmpty()) {
        "Grade compartilhada · $course · $timetableSemester"
    } else {
        "Grade compartilhada · Semestre $timetableSemester"
    }
}

internal fun computeAvatarSampleSize(width: Int, height: Int, maxSidePx: Int): Int {
    if (width <= 0 || height <= 0 || maxSidePx <= 0) return 1
    var sample = 1
    val longest = max(width, height)
    while ((longest / sample) > maxSidePx) {
        sample *= 2
    }
    return sample
}

internal fun decodeLocalAvatarFile(avatarPath: String?): Bitmap? {
    val cleanPath = avatarPath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val file = File(cleanPath)
    if (!file.exists() || !file.isFile) return null
    val cacheKey = "${cleanPath}:${file.lastModified()}"
    localAvatarBitmapCache.get(cacheKey)?.let { return it }
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(cleanPath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeAvatarSampleSize(
                width = bounds.outWidth,
                height = bounds.outHeight,
                maxSidePx = FRIEND_AVATAR_MAX_SIDE_PX
            )
        }
        BitmapFactory.decodeFile(cleanPath, opts)?.also { decoded ->
            localAvatarBitmapCache.put(cacheKey, decoded)
        }
    }.getOrNull()
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun parseMinutes(hhmm: String): Int {
    val parts = hhmm.trim().split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return h * 60 + m
}

internal fun formatBlockClassCountBadge(startTime: String, endTime: String): String? {
    val durationMinutes = parseMinutes(endTime) - parseMinutes(startTime)
    if (durationMinutes <= 0) return null
    return when {
        durationMinutes < 70 -> "(1 aula)"
        durationMinutes < 125 -> null
        durationMinutes < 185 -> "(3 aulas)"
        else -> "(4 aulas)"
    }
}

internal fun sanitizeFilenameToken(raw: String): String {
    val normalized = java.text.Normalizer.normalize(raw.trim(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
    return normalized.ifBlank { "ufop" }
}

internal fun decodeFriendAvatarBase64Bytes(
    avatarBase64: String?,
    maxBase64Chars: Int = MAX_FRIEND_AVATAR_BASE64_CHARS,
    maxDecodedBytes: Int = MAX_FRIEND_AVATAR_DECODED_BYTES
): ByteArray? {
    val clean = avatarBase64?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val rawPayload = clean.substringAfter("base64,", clean).trim()
    if (rawPayload.isEmpty() || rawPayload.length > maxBase64Chars) return null
    val bytes = runCatching { Base64.getMimeDecoder().decode(rawPayload) }.getOrNull() ?: return null
    if (bytes.isEmpty() || bytes.size > maxDecodedBytes) return null
    return bytes
}

internal fun decodeAvatarBase64(avatarBase64: String?): Bitmap? {
    val clean = avatarBase64?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val rawPayload = clean.substringAfter("base64,", clean).trim()
    if (rawPayload.isEmpty() || rawPayload.length > MAX_FRIEND_AVATAR_BASE64_CHARS) return null
    runCatching { friendAvatarBitmapCache.get(clean) }.getOrNull()?.let { return it }
    val bytes = decodeFriendAvatarBase64Bytes(clean) ?: return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeAvatarSampleSize(
                width = bounds.outWidth,
                height = bounds.outHeight,
                maxSidePx = FRIEND_AVATAR_MAX_SIDE_PX
            )
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.also { decoded ->
            friendAvatarBitmapCache.put(clean, decoded)
        }
    }.getOrNull()
}

internal fun buildInitials(name: String): String {
    val tokens = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        tokens.isEmpty() -> "UF"
        tokens.size == 1 -> tokens[0].take(2).uppercase()
        else -> "${tokens.first().first().uppercaseChar()}${tokens.last().first().uppercaseChar()}"
    }
}

private fun buildFullDayTimetableRows(
    rawRows: List<TimetableRow>,
    days: List<Pair<Int, String>>
): List<TimetableRow> {
    val occupiedRows = rawRows.filter { row ->
        row.cellsByDay.values.any { it != null }
    }.map { row ->
        val normalizedMap = days.associate { (day, _) -> day to row.cellsByDay[day] }
        row.copy(cellsByDay = normalizedMap)
    }
    val combined = occupiedRows.toMutableList()
    val emptyCellsMap = days.associate { (day, _) -> day to null as TimetableCell? }

    for ((stdStart, stdEnd) in STANDARD_UFOP_TIME_SLOTS) {
        val stdStartMin = parseMinutes(stdStart)
        val stdEndMin = parseMinutes(stdEnd)
        val overlapsOccupied = occupiedRows.any { row ->
            val rStart = parseMinutes(row.startTime)
            val rEnd = parseMinutes(row.endTime).coerceAtLeast(rStart + 1)
            stdStartMin < rEnd && stdEndMin > rStart
        }
        if (!overlapsOccupied) {
            combined.add(
                TimetableRow(
                    startTime = stdStart,
                    endTime = stdEnd,
                    cellsByDay = emptyCellsMap
                )
            )
        }
    }

    return combined.sortedWith(
        compareBy<TimetableRow> { parseMinutes(it.startTime) }
            .thenBy { parseMinutes(it.endTime) }
    )
}

internal fun buildDisplayedTimetableRows(
    rawRows: List<TimetableRow>,
    days: List<Pair<Int, String>>,
    showFullDayGrid: Boolean
): List<TimetableRow> {
    val fullRows = buildFullDayTimetableRows(rawRows, days)
    if (showFullDayGrid) return fullRows

    val firstOccupiedIdx = fullRows.indexOfFirst { row -> row.cellsByDay.values.any { it != null } }
    val lastOccupiedIdx = fullRows.indexOfLast { row -> row.cellsByDay.values.any { it != null } }
    return if (firstOccupiedIdx >= 0 && lastOccupiedIdx >= firstOccupiedIdx) {
        fullRows.subList(firstOccupiedIdx, lastOccupiedIdx + 1)
    } else {
        // Sem aulas cadastradas: exibe faixa diurna padrão (07:30–19:00)
        fullRows.filter { parseMinutes(it.startTime) < parseMinutes("19:00") }
            .ifEmpty { fullRows }
    }
}

internal fun buildTimetableGridBands(
    displayRows: List<TimetableRow>,
    collapseEmptyGaps: Boolean
): List<TimetableGridBand> {
    if (!collapseEmptyGaps || displayRows.isEmpty()) {
        return displayRows.map { TimetableGridBand.SlotRow(it) }
    }
    val bands = mutableListOf<TimetableGridBand>()
    var i = 0
    while (i < displayRows.size) {
        val row = displayRows[i]
        val isEmpty = row.cellsByDay.values.all { it == null }
        if (!isEmpty) {
            bands.add(TimetableGridBand.SlotRow(row))
            i++
            continue
        }
        var j = i
        while (j < displayRows.size && displayRows[j].cellsByDay.values.all { it == null }) {
            j++
        }
        val runLength = j - i
        val hasBefore = bands.any { it is TimetableGridBand.SlotRow }
        val hasAfter = j < displayRows.size
        if (runLength >= 2 && hasBefore && hasAfter) {
            val firstEmpty = displayRows[i]
            val lastEmpty = displayRows[j - 1]
            val gapStartMin = parseMinutes(firstEmpty.startTime)
            val gapEndMin = parseMinutes(lastEmpty.endTime)
            val gapLabel = if (gapStartMin >= 11 * 60 && gapEndMin <= 19 * 60 + 10) {
                "Sem aulas à tarde"
            } else {
                "Sem aulas neste período"
            }
            bands.add(
                TimetableGridBand.CollapsedEmptyGap(
                    id = "gap_${firstEmpty.startTime}_${lastEmpty.endTime}",
                    startTime = firstEmpty.startTime,
                    endTime = lastEmpty.endTime,
                    label = gapLabel,
                    hiddenRowCount = runLength
                )
            )
        } else {
            for (k in i until j) {
                bands.add(TimetableGridBand.SlotRow(displayRows[k]))
            }
        }
        i = j
    }
    return bands
}

internal fun resolveSelectedTimetableCellDetail(
    repository: CampusCoreRepository,
    activeFriend: FriendScheduleInfo?,
    cell: TimetableCell,
    dayOfWeek: Int,
    startTime: String,
    endTime: String
): SelectedTimetableCellDetail {
    val dayName = fullDayNamePt(dayOfWeek)
    val detail = if (activeFriend == null && cell.courseId.isNotBlank()) {
        runCatching { repository.getDisciplineDetail(cell.courseId) }.getOrNull()
    } else {
        null
    }
    val allCourseSlots = if (activeFriend == null && cell.courseId.isNotBlank()) {
        runCatching { repository.listCourseSlots(cell.courseId) }.getOrDefault(emptyList())
    } else {
        emptyList()
    }
    val slot = allCourseSlots.find { it.slotId == cell.slotId }
    val combinedSlotLocation = listOfNotNull(
        slot?.building?.trim()?.takeIf { it.isNotEmpty() },
        slot?.room?.trim()?.takeIf { it.isNotEmpty() }
    ).joinToString(" · ")
    val rawLocationCandidate = when {
        combinedSlotLocation.isNotBlank() -> combinedSlotLocation
        !detail?.buildingAndRoom.isNullOrBlank() -> detail!!.buildingAndRoom.trim()
        else -> cell.shortLocation
    }
    val isEad = isEadLocation(rawLocationCandidate) || isEadLocation(cell.shortLocation)
    val resolvedLocation = if (isEad) {
        "Ensino a Distância (EAD)"
    } else {
        formatTimetableShortLocation(rawLocationCandidate)
    }
    val resolvedProfessor = detail?.professor
        ?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals("Docente UFOP", ignoreCase = true) }
        .orEmpty()
    val resolvedCode = cell.code.ifBlank { detail?.code.orEmpty() }
    val cleanCourseName = stripLeadingCourseCodePrefix(cell.courseName, resolvedCode)
    val resolvedSection = extractCourseSectionFromNotes(detail?.notes.orEmpty())
    val resolvedStart = slot?.startTime?.ifBlank { startTime } ?: startTime
    val resolvedEnd = slot?.endTime?.ifBlank { endTime } ?: endTime

    val sameTimeDays = allCourseSlots
        .filter { it.startTime == resolvedStart }
        .map { it.dayOfWeek }
        .distinct()
        .sorted()
    val shortDayName: (Int) -> String = { dow ->
        when (dow) {
            1 -> "Seg"
            2 -> "Ter"
            3 -> "Qua"
            4 -> "Qui"
            5 -> "Sex"
            6 -> "Sáb"
            else -> "Dom"
        }
    }
    val daysJoined = when {
        sameTimeDays.size == 2 -> "${shortDayName(sameTimeDays[0])} e ${shortDayName(sameTimeDays[1])}"
        sameTimeDays.size > 2 -> sameTimeDays.joinToString(", ") { shortDayName(it) }
        else -> shortDayName(dayOfWeek)
    }

    return SelectedTimetableCellDetail(
        cell = cell.copy(code = resolvedCode, courseName = cleanCourseName),
        dayOfWeek = dayOfWeek,
        dayFullName = dayName,
        startTime = resolvedStart,
        endTime = resolvedEnd,
        fullLocation = resolvedLocation,
        professor = resolvedProfessor,
        rawLocationForMap = rawLocationCandidate.ifBlank { resolvedLocation },
        section = resolvedSection,
        isEad = isEad,
        currentAbsences = detail?.summary?.currentAbsences,
        maxAbsences = detail?.summary?.maxAbsences,
        scheduleDaysSummary = "$daysJoined · $resolvedStart–$resolvedEnd",
        rowStartTime = startTime
    )
}

internal fun findSelectedTimetableCellDetail(
    repository: CampusCoreRepository,
    activeFriend: FriendScheduleInfo?,
    displayRows: List<TimetableRow>,
    displayDays: List<Pair<Int, String>>,
    preferredSelectionKey: String?,
    fallbackToFirst: Boolean = true
): SelectedTimetableCellDetail? {
    var firstMatch: Triple<TimetableRow, Int, TimetableCell>? = null
    for (row in displayRows) {
        for ((dayNum, _) in displayDays) {
            val cell = row.cellsByDay[dayNum] ?: continue
            if (firstMatch == null) {
                firstMatch = Triple(row, dayNum, cell)
            }
            if (!preferredSelectionKey.isNullOrBlank()) {
                val candidateKey = buildTimetableCellSelectionKey(
                    dayOfWeek = dayNum,
                    rowStartTime = row.startTime,
                    cell = cell
                )
                if (candidateKey == preferredSelectionKey) {
                    return resolveSelectedTimetableCellDetail(
                        repository = repository,
                        activeFriend = activeFriend,
                        cell = cell,
                        dayOfWeek = dayNum,
                        startTime = row.startTime,
                        endTime = row.endTime
                    )
                }
            }
        }
    }
    if (!fallbackToFirst) return null
    val (row, dayNum, cell) = firstMatch ?: return null
    return resolveSelectedTimetableCellDetail(
        repository = repository,
        activeFriend = activeFriend,
        cell = cell,
        dayOfWeek = dayNum,
        startTime = row.startTime,
        endTime = row.endTime
    )
}
