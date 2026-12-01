package br.ufop.campus.core.ffi

import br.ufop.campus.core.security.SecurePdfProcessor
import br.ufop.campus.core.uniffi.CampusException
import br.ufop.campus.core.uniffi.ParsedEnrollmentCertificate
import br.ufop.campus.core.uniffi.parseEnrollmentCertificateText
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlin.math.abs

internal fun parseEnrollmentCertificate(rawText: String): ParsedEnrollmentCertificate = try {
    parseEnrollmentCertificateText(rawText)
} catch (err: CampusException) {
    throw IllegalArgumentException(
        err.message ?: "Não foi possível identificar disciplinas neste atestado de matrícula da UFOP.",
        err
    )
}

internal data class PdfWord(
    val x0: Float,
    val x1: Float,
    val y: Float,
    val text: String
) {
    val xCenter: Float get() = (x0 + x1) * 0.5f
}

internal data class PdfTimeRow(
    val y: Float,
    val startTime: String,
    val endTime: String
)

internal fun isEadIndicatorText(raw: String): Boolean =
    raw.isNotBlank() && EAD_INDICATOR_REGEX.containsMatchIn(raw)

internal data class ParsedGridToken(
    val courseCode: String,
    val turma: String,
    val kind: String, // "T" ou "P"
    val dayOfWeek: Int,
    val startTime: String,
    val endTime: String,
    val hasEadMarker: Boolean = false
)

internal fun extractPdfLinesAndWords(pdfBytes: ByteArray): Pair<List<String>, List<PdfWord>> {
    require(pdfBytes.isNotEmpty()) { "Arquivo PDF vazio." }
    data class PdfGlyph(
        val x0: Float,
        val x1: Float,
        val y: Float,
        val spaceWidth: Float,
        val ch: String
    )

    val glyphs = mutableListOf<PdfGlyph>()
    val rawText = SecurePdfProcessor.loadDocumentInMemoryOnly(pdfBytes).use { doc ->
        val stripper = object : PDFTextStripper() {
            init {
                sortByPosition = true
            }

            override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                if (textPositions != null) {
                    val pageOffset = (currentPageNo - 1).coerceAtLeast(0) * 1000f
                    for (tp in textPositions) {
                        val ch = tp.unicode ?: continue
                        if (ch.isBlank()) continue
                        glyphs.add(
                            PdfGlyph(
                                x0 = tp.xDirAdj,
                                x1 = tp.xDirAdj + tp.widthDirAdj,
                                y = tp.yDirAdj + pageOffset,
                                spaceWidth = tp.widthOfSpace,
                                ch = ch
                            )
                        )
                    }
                }
                super.writeString(text, textPositions)
            }
        }
        stripper.getText(doc)
    }

    if (glyphs.isEmpty()) {
        val fallbackLines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return fallbackLines to emptyList()
    }

    // Agrupa glifos em linhas por coordenada Y e depois em palavras pelo espaçamento horizontal.
    val sortedGlyphs = glyphs.sortedWith(compareBy<PdfGlyph> { it.y }.thenBy { it.x0 })
    val rowBuckets = mutableListOf<MutableList<PdfGlyph>>()
    for (g in sortedGlyphs) {
        val lastRow = rowBuckets.lastOrNull()
        if (lastRow != null && abs(g.y - lastRow[0].y) <= 3.0f) {
            lastRow.add(g)
        } else {
            rowBuckets.add(mutableListOf(g))
        }
    }

    val words = mutableListOf<PdfWord>()
    val lines = mutableListOf<String>()
    for (row in rowBuckets) {
        row.sortBy { it.x0 }
        val rowWords = mutableListOf<PdfWord>()
        val currentWord = StringBuilder()
        var wordX0 = 0f
        var wordX1 = 0f
        var wordYSum = 0f
        var wordCount = 0

        fun flushWord() {
            if (currentWord.isNotEmpty() && wordCount > 0) {
                rowWords.add(
                    PdfWord(
                        x0 = wordX0,
                        x1 = wordX1,
                        y = wordYSum / wordCount,
                        text = currentWord.toString()
                    )
                )
                currentWord.setLength(0)
                wordCount = 0
            }
        }

        for (g in row) {
            if (wordCount == 0) {
                wordX0 = g.x0
                wordX1 = g.x1
                wordYSum = g.y
                wordCount = 1
                currentWord.append(g.ch)
            } else {
                val gapThreshold = (g.spaceWidth * 0.5f).coerceIn(1.2f, 2.2f)
                if (g.x0 - wordX1 > gapThreshold) {
                    flushWord()
                    wordX0 = g.x0
                    wordX1 = g.x1
                    wordYSum = g.y
                    wordCount = 1
                    currentWord.append(g.ch)
                } else {
                    wordX1 = maxOf(wordX1, g.x1)
                    wordYSum += g.y
                    wordCount += 1
                    currentWord.append(g.ch)
                }
            }
        }
        flushWord()

        if (rowWords.isNotEmpty()) {
            words.addAll(rowWords)
            lines.add(rowWords.joinToString(" ") { it.text })
        }
    }
    return lines to words
}

internal fun parseGridTokensByCoordinates(words: List<PdfWord>): List<ParsedGridToken> {
    val headerCandidates = mutableListOf<Pair<Int, PdfWord>>()
    for (word in words) {
        val day = parseWeekdayHeaderWord(word.text) ?: continue
        headerCandidates.add(day to word)
    }
    if (headerCandidates.isEmpty()) return emptyList()

    // Seleciona a linha horizontal que concentra os cabeçalhos dos dias (Segunda..Sábado).
    val headerRows = mutableListOf<MutableList<Pair<Int, PdfWord>>>()
    for (candidate in headerCandidates.sortedBy { it.second.y }) {
        val bucket = headerRows.lastOrNull()
        if (bucket != null && abs(candidate.second.y - bucket[0].second.y) <= 8f) {
            bucket.add(candidate)
        } else {
            headerRows.add(mutableListOf(candidate))
        }
    }
    val bestHeaderRow = headerRows.maxByOrNull { row -> row.map { it.first }.distinct().size }
        ?: return emptyList()
    val dayColumns = linkedMapOf<Int, Float>()
    bestHeaderRow.forEach { (day, word) ->
        dayColumns.putIfAbsent(day, word.xCenter)
    }
    if (dayColumns.size < 3) return emptyList()

    // Agrupa palavras em linhas visuais para identificar os horários na coluna da esquerda.
    val rowBuckets = mutableListOf<MutableList<PdfWord>>()
    for (word in words.sortedWith(compareBy<PdfWord> { it.y }.thenBy { it.x0 })) {
        val last = rowBuckets.lastOrNull()
        if (last != null && abs(word.y - last[0].y) <= 3.5f) {
            last.add(word)
        } else {
            rowBuckets.add(mutableListOf(word))
        }
    }

    val timeRegex = Regex("""(\d{2}:\d{2})\s*-\s*(\d{2}:\d{2})""")
    val timeRows = mutableListOf<PdfTimeRow>()
    for (row in rowBuckets) {
        val rowText = row.sortedBy { it.x0 }.joinToString(" ") { it.text }
        val m = timeRegex.find(rowText) ?: continue
        val avgY = row.map { it.y }.average().toFloat()
        timeRows.add(PdfTimeRow(y = avgY, startTime = m.groupValues[1], endTime = m.groupValues[2]))
    }
    if (timeRows.isEmpty()) return emptyList()

    val tokenRegex = Regex("""([A-Z]{3}\d{3})\s*-\s*(\d{1,3})\s*([TP])""", RegexOption.IGNORE_CASE)
    val cellWords = linkedMapOf<Pair<Int, Int>, MutableList<PdfWord>>()
    for (word in words) {
        val nearestRowIdx = timeRows.indices.minByOrNull { abs(word.y - timeRows[it].y) } ?: continue
        if (abs(word.y - timeRows[nearestRowIdx].y) > 10f) continue
        val nearestCol = dayColumns.entries.minByOrNull { abs(word.xCenter - it.value) } ?: continue
        if (abs(word.xCenter - nearestCol.value) > 65f) continue
        cellWords.getOrPut(nearestRowIdx to nearestCol.key) { mutableListOf() }.add(word)
    }

    val tokens = mutableListOf<ParsedGridToken>()
    for ((cellKey, cellList) in cellWords) {
        val (rowIdx, dayOfWeek) = cellKey
        val row = timeRows[rowIdx]
        val cellText = cellList.sortedBy { it.x0 }.joinToString(" ") { it.text }
        val cellIsEad = isEadIndicatorText(cellText)
        tokenRegex.findAll(cellText).forEach { m ->
            tokens.add(
                ParsedGridToken(
                    courseCode = m.groupValues[1].uppercase(),
                    turma = m.groupValues[2],
                    kind = m.groupValues[3].uppercase(),
                    dayOfWeek = dayOfWeek,
                    startTime = row.startTime,
                    endTime = row.endTime,
                    hasEadMarker = cellIsEad
                )
            )
        }
    }
    return tokens
}

internal data class MergedGridSlot(
    val dayOfWeek: Int,
    val startTime: String,
    val endTime: String,
    val kind: String,
    val weight: Int
)

internal fun mergeConsecutiveGridTokens(tokens: List<ParsedGridToken>): List<MergedGridSlot> {
    if (tokens.isEmpty()) return emptyList()
    val sorted = tokens
        .distinctBy { "${it.dayOfWeek}|${it.startTime}|${it.endTime}|${it.kind}" }
        .sortedWith(
            compareBy<ParsedGridToken> { it.dayOfWeek }
                .thenBy { parseMinutes(it.startTime) ?: Int.MAX_VALUE }
                .thenBy { it.startTime }
        )
    val merged = mutableListOf<MergedGridSlot>()
    for (token in sorted) {
        val prev = merged.lastOrNull()
        val prevEndMin = prev?.let { parseMinutes(it.endTime) }
        val nextStartMin = parseMinutes(token.startTime)
        // Intervalos padrão UFOP entre tempos de aula: 0 min, 10 min ou 20 min. Almoço/tarde >= 40 min.
        if (prev != null &&
            prev.dayOfWeek == token.dayOfWeek &&
            prev.kind == token.kind &&
            prevEndMin != null &&
            nextStartMin != null &&
            nextStartMin >= prevEndMin &&
            (nextStartMin - prevEndMin) <= 20
        ) {
            merged[merged.lastIndex] = prev.copy(
                endTime = token.endTime,
                weight = prev.weight + 1
            )
        } else {
            merged.add(
                MergedGridSlot(
                    dayOfWeek = token.dayOfWeek,
                    startTime = token.startTime,
                    endTime = token.endTime,
                    kind = token.kind,
                    weight = 1
                )
            )
        }
    }
    return merged
}

internal fun parseWeekdayHeaderWord(word: String): Int? = when (normalizeSearchText(word)) {
    "segunda", "segunda-feira", "seg" -> 1
    "terca", "terca-feira", "ter" -> 2
    "quarta", "quarta-feira", "qua" -> 3
    "quinta", "quinta-feira", "qui" -> 4
    "sexta", "sexta-feira", "sex" -> 5
    "sabado", "sab" -> 6
    else -> null
}


internal fun resolveDepartmentForCourseCode(code: String): DepartmentColorOption {
    val upper = code.trim().uppercase()
    val prefix = upper.take(3)
    val mapped = courseCodePrefixToDeptId[prefix]
        ?: "de${prefix.lowercase()}".takeIf { it in departmentById }
        ?: "decom"
    return resolveDepartmentOption(mapped)
}

internal fun normalizeKnownDepartmentId(departmentId: String): String? {
    val raw = departmentId.trim().lowercase()
    if (raw.isEmpty()) return null
    if (raw in departmentById) return raw
    legacyDepartmentAliases[raw]?.let { return it }
    if (raw.contains("·")) {
        val sigla = raw.substringBefore("·").trim()
        if (sigla in departmentById) return sigla
        legacyDepartmentAliases[sigla]?.let { return it }
    }
    return null
}

internal fun resolveDepartmentOption(departmentId: String): DepartmentColorOption {
    val resolvedId = normalizeKnownDepartmentId(departmentId) ?: "decom"
    return departmentById[resolvedId] ?: departmentById.getValue("decom")
}

internal fun resolveCampusIdFromText(text: String): String? {
    val norm = normalizeSearchText(text)
    return when {
        norm.contains("ouro preto") || norm.contains("cruzeiro") -> "op_cruzeiro"
        norm.contains("mariana") || norm.contains("ichs") || norm.contains("icsa") -> "mar_ichs"
        norm.contains("monlevade") || norm.contains("icea") -> "jm_icea"
        else -> null
    }
}

internal fun prettyBuildingName(raw: String): String {
    val trimmed = raw.trim()
    return when (normalizeSearchText(trimmed)) {
        "iceb", "icea", "ichs", "icsa", "emed", "efar", "edtm", "enut", "cedufop",
        "decom", "defis", "demat", "degeo", "deart", "depro", "cead" -> trimmed.uppercase()
        "escola de minas" -> "Escola de Minas"
        else -> normalizeUfopPortugueseText(trimmed)
    }
}

internal fun buildCertificateShortLocation(prettyBuilding: String): String = when {
    prettyBuilding.equals("Escola de Minas", ignoreCase = true) -> "EM"
    prettyBuilding.startsWith("Bloco de Salas", ignoreCase = true) ||
        prettyBuilding.startsWith("Blocos de Salas", ignoreCase = true) -> "Bloco"
    prettyBuilding.length <= 6 -> prettyBuilding
    else -> prettyBuilding.split(" ").joinToString("") { it.take(1).uppercase() }.take(4).ifBlank { "UFOP" }
}

internal fun buildRoomShortLocation(building: String, room: String): String {
    if (isEadIndicatorText(building) ||
        building.contains("Ensino a Distância", ignoreCase = true) ||
        building.contains("Ensino a Distancia", ignoreCase = true)
    ) {
        return "EAD"
    }
    val cleanB = building.trim()
    val shortB = when {
        cleanB.startsWith("Bloco de Salas", ignoreCase = true) ||
            cleanB.startsWith("Blocos de Salas", ignoreCase = true) ||
            cleanB.equals("Bloco", ignoreCase = true) -> "Bloco"
        else -> buildCertificateShortLocation(cleanB)
    }
    val cleanR = room.trim()
    return when {
        cleanR.isEmpty() -> shortB
        shortB.isEmpty() -> cleanR
        else -> "$shortB · $cleanR"
    }
}

internal fun buildCleanCourseBuildingAndRoom(
    fallbackBuilding: String,
    courseSlots: List<SlotSeed>
): String {
    if (isEadIndicatorText(fallbackBuilding) ||
        fallbackBuilding.contains("Ensino a Distância", ignoreCase = true) ||
        fallbackBuilding.contains("Ensino a Distancia", ignoreCase = true)
    ) {
        return "Ensino a Distância (EAD)"
    }
    val nonGenericSlots = courseSlots.filter { slot ->
        val r = slot.room.trim()
        r.isNotEmpty() && r.lowercase() !in GENERIC_REPLACEABLE_ROOMS
    }
    if (nonGenericSlots.isNotEmpty()) {
        val byBuilding = nonGenericSlots.groupBy { slot ->
            slot.building.trim().ifBlank { fallbackBuilding.trim().ifBlank { "Campus UFOP" } }
        }
        return byBuilding.entries.joinToString(" · ") { (b, bSlots) ->
            val distinctRooms = bSlots.map { it.room.trim() }.filter { it.isNotEmpty() }.distinct()
            when {
                distinctRooms.isEmpty() -> b
                distinctRooms.size == 1 -> "$b · ${distinctRooms.first()}"
                distinctRooms.all { it.startsWith("Sala ", ignoreCase = true) } -> {
                    val nums = distinctRooms.map { it.substringAfter(" ").trim() }
                    "$b · Salas ${nums.joinToString(" / ")}"
                }
                else -> "$b · ${distinctRooms.joinToString(" / ")}"
            }
        }
    }
    val slotBuilding = courseSlots.firstOrNull()?.building?.trim()?.takeIf { it.isNotEmpty() }
    val cleanFallback = fallbackBuilding.substringBefore("·").trim()
    return (slotBuilding ?: cleanFallback).ifBlank { "Campus UFOP" }
}
