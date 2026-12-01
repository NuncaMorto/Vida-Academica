package br.ufop.campus.core.ffi

import br.ufop.campus.core.security.SecurePdfProcessor
import br.ufop.campus.core.uniffi.ParsedEnrollmentCertificate
import br.ufop.campus.core.uniffi.ParsedSyllabusAssessment
import br.ufop.campus.core.uniffi.ParsedSyllabusReport
import br.ufop.campus.core.uniffi.ParsedTranscriptDocument

// ── Importador do ATESTADO DE MATRÍCULA UFOP ────────────────────────────────────────────────

internal fun InMemoryCampusRepository.importEnrollmentCertificatePdfImpl(
    pdfBytes: ByteArray,
    completeOnboarding: Boolean
): Int {
    require(pdfBytes.isNotEmpty()) { "Arquivo PDF vazio." }
    return SecurePdfProcessor.withZeroedPdfBytes(pdfBytes) { safeBytes ->
        val (lines, words) = extractPdfLinesAndWords(safeBytes)
        val rawText = lines.joinToString("\n")
        val parsed = parseEnrollmentCertificate(rawText)
        val coordTokens = if (words.isNotEmpty()) parseGridTokensByCoordinates(words) else emptyList()
        synchronized(lock) {
            applyImportedCertificateLocked(parsed, coordTokens, completeOnboarding)
        }
    }
}

internal fun InMemoryCampusRepository.importEnrollmentCertificateTextImpl(
    rawText: String,
    completeOnboarding: Boolean
): Int {
    val trimmed = rawText.trim()
    require(trimmed.isNotEmpty()) { "Texto do atestado vazio." }
    val parsed = parseEnrollmentCertificate(trimmed)
    return synchronized(lock) {
        applyImportedCertificateLocked(parsed, emptyList(), completeOnboarding)
    }
}

private fun InMemoryCampusRepository.applyImportedCertificateLocked(
    parsed: ParsedEnrollmentCertificate,
    coordTokens: List<ParsedGridToken>,
    completeOnboarding: Boolean
): Int {
    val semester = parsed.semester.ifBlank { "2026.2" }

    // Remove apenas disciplinas e horários do semestre sendo reimportado (preserva semestres anteriores).
    clearSemesterCoursesAndSlotsLocked(semester)

    parsed.campusId?.let { cid ->
        activeCampusId = cid
    }
    val activeCampus = activeCampusLocked()

    val useCoordTokens = coordTokens.isNotEmpty()
    val coordTokensByCourse = if (useCoordTokens) coordTokens.groupBy { it.courseCode } else emptyMap()
    val rustTokensByCourse = parsed.gridTokens.groupBy { it.courseCode }
    val rustMergedByCourse = parsed.mergedSlots.groupBy { it.courseCode }
    val semesterSlug = semester.replace(".", "_")

    for (row in parsed.courses) {
        val courseCoordTokens = coordTokensByCourse[row.code].orEmpty()
        val courseRustTokens = rustTokensByCourse[row.code].orEmpty()
        val weeklySlotsCount = if (useCoordTokens) courseCoordTokens.size else courseRustTokens.size
        val workloadHours = if (weeklySlotsCount <= 0) {
            60
        } else {
            (((weeklySlotsCount * 15) + 7) / 15 * 15).coerceIn(15, 180)
        }
        val maxAbsences = (workloadHours * 3) / 10
        val dept = resolveDepartmentForCourseCode(row.code)
        val prettyName = row.name.ifBlank { normalizeUfopPortugueseText(row.code) }
        val isEadCourse = row.isEad ||
            (if (useCoordTokens) courseCoordTokens.any { it.hasEadMarker } else courseRustTokens.any { it.hasEadMarker })
        val prettyBuilding = if (isEadCourse) {
            "Ensino a Distância (EAD)"
        } else {
            prettyBuildingName(row.building)
        }
        val shortLoc = if (isEadCourse) {
            "EAD"
        } else {
            buildCertificateShortLocation(prettyBuilding)
        }
        val courseId = "${row.code.lowercase()}_$semesterSlug"
        val knownTranscriptProfessor = transcriptEntries.firstOrNull {
            it.semester == semester && it.code.equals(row.code, ignoreCase = true) && it.professor.isNotBlank()
        }?.professor?.trim()
        val professorLabel = knownTranscriptProfessor.orEmpty()

        val mergedSlots: List<MergedGridSlot> = if (useCoordTokens) {
            mergeConsecutiveGridTokens(courseCoordTokens)
        } else {
            rustMergedByCourse[row.code].orEmpty().map { slot ->
                MergedGridSlot(
                    dayOfWeek = slot.dayOfWeek.toInt(),
                    startTime = slot.startTime,
                    endTime = slot.endTime,
                    kind = slot.kind,
                    weight = slot.weight.toInt()
                )
            }
        }
        val activeAllocIndex = roomAllocationIndex?.takeIf { it.semester == semester }
        val createdCourseSlots = mutableListOf<SlotSeed>()

        mergedSlots.forEachIndexed { idx, merged ->
            val slotId = "slot_${courseId}_d${merged.dayOfWeek}_${merged.startTime.replace(":", "")}_${idx + 1}"
            val slotBuilding: String
            val slotRoom: String
            val slotShortLoc: String
            if (isEadCourse) {
                slotBuilding = "Ensino a Distância (EAD)"
                slotRoom = ""
                slotShortLoc = "EAD"
            } else {
                val match = activeAllocIndex?.lookup(
                    courseCode = row.code,
                    turma = row.turma,
                    dayOfWeek = merged.dayOfWeek,
                    startTime = merged.startTime,
                    kind = merged.kind
                )
                if (match != null) {
                    slotBuilding = match.building
                    slotRoom = match.room
                    slotShortLoc = buildRoomShortLocation(match.building, match.room)
                } else {
                    slotBuilding = prettyBuilding
                    slotRoom = ""
                    slotShortLoc = buildCertificateShortLocation(prettyBuilding)
                }
            }
            val newSlot = SlotSeed(
                slotId = slotId,
                courseId = courseId,
                dayOfWeek = merged.dayOfWeek,
                startTime = merged.startTime,
                endTime = merged.endTime,
                building = slotBuilding,
                room = slotRoom,
                shortLocation = slotShortLoc,
                defaultTempC = activeCampus.weatherTempC,
                weatherCondition = activeCampus.weatherCondition,
                classWeight = merged.weight
            )
            createdCourseSlots.add(newSlot)
            slots.add(newSlot)
        }

        val buildingAndRoomLabel = if (isEadCourse) {
            "Ensino a Distância (EAD)"
        } else {
            buildCleanCourseBuildingAndRoom(prettyBuilding, createdCourseSlots)
        }
        val resolvedCourseShortLoc = if (isEadCourse) {
            "EAD"
        } else {
            createdCourseSlots.firstOrNull { it.room.isNotBlank() }?.shortLocation ?: shortLoc
        }

        courses[courseId] = CourseSeed(
            courseId = courseId,
            semester = semester,
            name = prettyName,
            departmentId = dept.id,
            departmentName = dept.name,
            defaultColorHex = dept.colorHex,
            workloadHours = workloadHours,
            baseAbsences = 0,
            maxAbsences = maxAbsences,
            baseCancelledClasses = 0,
            professor = professorLabel,
            buildingAndRoom = buildingAndRoomLabel,
            shortLocation = resolvedCourseShortLoc,
            assessments = emptyList(),
            initialNotes = "Código: ${row.code} · Turma ${row.turma} · ${normalizeUfopPortugueseText(row.language)}",
            code = row.code.uppercase()
        )
        notesByCourseId[courseId] = courses[courseId]?.initialNotes.orEmpty()
        assessmentsByCourseId[courseId] = mutableListOf()
    }

    val defaultBounds = resolveDefaultSemesterBounds(semester)
    studentProfile = studentProfile.copy(
        fullName = parsed.studentName ?: studentProfile.fullName,
        registrationNumber = parsed.registrationNumber ?: studentProfile.registrationNumber,
        courseName = parsed.courseName ?: studentProfile.courseName,
        campusName = parsed.campusName ?: activeCampus.city,
        activeSemester = semester,
        semesterStartDate = parsed.semesterStartDate ?: defaultBounds.first,
        semesterEndDate = parsed.semesterEndDate ?: defaultBounds.second,
        onboardingCompleted = if (completeOnboarding) true else studentProfile.onboardingCompleted
    )

    persistStateLocked()
    _mutationVersion.value += 1L
    return parsed.courses.size
}

// ── Importador de Plano de Ensino (PDF/Texto) ───────────────────────────────────────────────

internal fun InMemoryCampusRepository.importCourseSyllabusPdfImpl(
    courseId: String,
    pdfBytes: ByteArray
): Int {
    require(pdfBytes.isNotEmpty()) { "Arquivo PDF vazio." }
    return SecurePdfProcessor.withZeroedPdfBytes(pdfBytes) { safeBytes ->
        val rawText = extractPdfTextWithPdfBox(safeBytes)
        importCourseSyllabusTextImpl(courseId, rawText)
    }
}

internal fun InMemoryCampusRepository.importCourseSyllabusTextImpl(
    courseId: String,
    rawText: String
): Int {
    val trimmed = rawText.trim()
    require(trimmed.isNotEmpty()) { "Texto do plano de ensino vazio." }

    return synchronized(lock) {
        val course = courses[courseId]
            ?: throw IllegalArgumentException("Disciplina não encontrada: $courseId")
        var parsed = parseSyllabusForCourse(course, trimmed, notesByCourseId)
        if (!parsed.matchedCourse && parsed.detectedCode == null) {
            // API direta (não detalhada) aceita cronogramas sem cabeçalho formal da disciplina.
            parsed = parseSyllabusForCourse(course, "DISCIPLINA: ${course.name}\n$trimmed", notesByCourseId)
        }
        val importedCount = appendSyllabusAssessmentsLocked(courseId, parsed.assessments)
        if (importedCount > 0) {
            persistStateLocked()
            _mutationVersion.value += 1L
        }
        importedCount
    }
}

internal fun InMemoryCampusRepository.importCourseSyllabusDetailedPdfImpl(
    courseId: String,
    pdfBytes: ByteArray
): SyllabusImportReport {
    require(pdfBytes.isNotEmpty()) { "Arquivo PDF vazio." }
    return SecurePdfProcessor.withZeroedPdfBytes(pdfBytes) { safeBytes ->
        val rawText = extractPdfTextWithPdfBox(safeBytes)
        importCourseSyllabusDetailedTextImpl(courseId, rawText)
    }
}

internal fun InMemoryCampusRepository.importCourseSyllabusDetailedTextImpl(
    courseId: String,
    rawText: String
): SyllabusImportReport {
    val trimmed = rawText.trim()
    require(trimmed.isNotEmpty()) { "Texto do plano de ensino vazio." }

    return synchronized(lock) {
        val initialCourse = courses[courseId]
            ?: throw IllegalArgumentException("Disciplina não encontrada: $courseId")
        val parsed = parseSyllabusForCourse(initialCourse, trimmed, notesByCourseId)
        applyParsedSyllabusReportLocked(initialCourse, parsed)
    }
}

internal fun InMemoryCampusRepository.importSyllabusPdfAutoDetectCourseImpl(
    semester: String,
    pdfBytes: ByteArray
): SyllabusImportReport {
    require(pdfBytes.isNotEmpty()) { "Arquivo PDF vazio." }
    return SecurePdfProcessor.withZeroedPdfBytes(pdfBytes) { safeBytes ->
        val rawText = extractPdfTextWithPdfBox(safeBytes)
        importSyllabusTextAutoDetectCourseImpl(semester, rawText)
    }
}

internal fun InMemoryCampusRepository.importSyllabusTextAutoDetectCourseImpl(
    semester: String,
    rawText: String
): SyllabusImportReport {
    val trimmed = rawText.trim()
    require(trimmed.isNotEmpty()) { "Texto do plano de ensino vazio." }

    return synchronized(lock) {
        val targetSemester = semester.trim()
        val candidates = courses.values
            .filter { targetSemester.isBlank() || it.semester.equals(targetSemester, ignoreCase = true) }
            .sortedBy { it.name }

        val parsed = parseSyllabusAutoDetect(candidates, trimmed, notesByCourseId, targetSemester)
        val winnerId = parsed.matchedCourseId
        val winner = if (parsed.matchedCourse && winnerId != null) courses[winnerId] else null
        if (winner == null) {
            return@synchronized SyllabusImportReport(
                importedCount = 0,
                matchedCourse = false,
                matchedCourseCode = parsed.detectedCode,
                matchedCourseTitle = parsed.detectedTitle,
                extractedProfessor = "",
                hasGradeDistribution = false,
                hasAssessmentDates = false,
                warningMessage = null,
                errorMessage = parsed.errorMessage
            )
        }
        applyParsedSyllabusReportLocked(winner, parsed).copy(
            matchedCourseId = winner.courseId,
            matchedCourseTitle = winner.name
        )
    }
}

private fun InMemoryCampusRepository.applyParsedSyllabusReportLocked(
    initialCourse: CourseSeed,
    parsed: ParsedSyllabusReport
): SyllabusImportReport {
    if (!parsed.matchedCourse) {
        return SyllabusImportReport(
            importedCount = 0,
            matchedCourse = false,
            matchedCourseCode = parsed.detectedCode,
            matchedCourseTitle = parsed.detectedTitle,
            extractedProfessor = "",
            hasGradeDistribution = false,
            hasAssessmentDates = false,
            warningMessage = null,
            errorMessage = parsed.errorMessage
        )
    }

    val courseId = initialCourse.courseId
    val extractedProfessor = parsed.extractedProfessor
    var currentCourse = initialCourse
    var professorUpdated = false
    if (extractedProfessor.isNotBlank() && extractedProfessor != initialCourse.professor) {
        currentCourse = initialCourse.copy(professor = extractedProfessor)
        courses[courseId] = currentCourse
        professorUpdated = true
    }

    val importedCount = appendSyllabusAssessmentsLocked(courseId, parsed.assessments)
    val existingCountAfter = assessmentsByCourseId[courseId]?.size ?: 0
    val hasAssessmentDates = importedCount > 0 || existingCountAfter > 0 || parsed.hasAssessmentDates
    val hasGradeDistribution = parsed.hasGradeDistribution

    val warningMessage = when {
        !hasGradeDistribution && !hasAssessmentDates ->
            "Aviso: apenas a disciplina e o professor foram identificados neste plano (sem divisão de notas e sem datas de avaliações no semestre). Você precisará inserir as datas manualmente mais tarde."
        !hasGradeDistribution ->
            "Aviso: foram encontradas datas, mas o plano não detalha a divisão de notas do semestre. Confira os pesos/datas manualmente mais tarde."
        !hasAssessmentDates ->
            "Aviso: apenas a identificação da disciplina/professor (e critérios) foi achada — nenhuma data específica de avaliação constava no plano. Adicione as datas manualmente mais tarde."
        else -> null
    }

    if (professorUpdated || importedCount > 0) {
        persistStateLocked()
        _mutationVersion.value += 1L
    }

    return SyllabusImportReport(
        importedCount = importedCount,
        matchedCourse = true,
        matchedCourseId = currentCourse.courseId,
        matchedCourseCode = parsed.detectedCode ?: currentCourse.code.takeIf { it.isNotBlank() },
        matchedCourseTitle = parsed.detectedTitle ?: currentCourse.name,
        extractedProfessor = extractedProfessor,
        hasGradeDistribution = hasGradeDistribution,
        hasAssessmentDates = hasAssessmentDates,
        warningMessage = warningMessage,
        errorMessage = null
    )
}

private fun InMemoryCampusRepository.appendSyllabusAssessmentsLocked(
    courseId: String,
    parsedAssessments: List<ParsedSyllabusAssessment>
): Int {
    val existingList = assessmentsByCourseId.getOrPut(courseId) { mutableListOf() }
    val seenKeys = existingList.map { it.dueDate to normalizeDedupKey(it.title) }.toMutableSet()
    var importedCount = 0
    for (item in parsedAssessments) {
        val dedupKey = item.dueDate to normalizeDedupKey(item.title)
        if (!seenKeys.add(dedupKey)) continue
        generatedIdCounter += 1L
        existingList.add(
            AssessmentItem(
                id = "assess_${courseId}_$generatedIdCounter",
                courseId = courseId,
                dayNumber = item.dayNumber,
                monthShort = item.monthShort,
                title = item.title,
                kind = item.kind,
                dueTime = item.dueTime,
                dueDate = item.dueDate,
                completed = false
            )
        )
        importedCount += 1
    }
    return importedCount
}

// ── Importador do Histórico Escolar UFOP ────────────────────────────────────────────────────

internal fun InMemoryCampusRepository.importAcademicTranscriptPdfImpl(
    pdfBytes: ByteArray
): AcademicCreReport {
    require(pdfBytes.isNotEmpty()) { "Arquivo PDF vazio." }
    val rawText = SecurePdfProcessor.withZeroedPdfBytes(pdfBytes) { safeBytes ->
        extractPdfTextWithPdfBox(safeBytes)
    }
    return importAcademicTranscriptTextImpl(rawText)
}

internal fun InMemoryCampusRepository.importAcademicTranscriptTextImpl(
    rawText: String
): AcademicCreReport {
    val trimmed = rawText.trim()
    require(trimmed.isNotEmpty()) { "Texto do Histórico Escolar vazio." }

    val parsed = parseTranscriptDocument(trimmed)
    val entries = parsed.entries.map { e ->
        TranscriptCourseEntry(
            id = e.id,
            semester = e.semester,
            code = e.code,
            name = e.name,
            workloadHours = e.workloadHours.toInt(),
            grade = e.grade,
            absences = e.absences.toInt(),
            totalClasses = e.totalClasses.toInt(),
            status = e.status,
            professor = e.professor
        )
    }

    return synchronized(lock) {
        applyImportedTranscriptLocked(parsed, entries)
    }
}

private fun InMemoryCampusRepository.applyImportedTranscriptLocked(
    parsed: ParsedTranscriptDocument,
    entries: List<TranscriptCourseEntry>
): AcademicCreReport {
    transcriptEntries.clear()
    transcriptEntries.addAll(entries)

    val reqHours = parsed.totalRequiredHours?.toInt()
    if (reqHours != null && reqHours > 0) {
        totalRequiredHours = reqHours
    }
    val compHours = parsed.completedHours?.toInt()
    if (compHours != null && compHours >= 0) {
        importedCompletedHours = compHours
    }

    val latestCsSemester = entries
        .filter { it.status == "CS" }
        .maxOfOrNull { it.semester }
    val latestSemester = latestCsSemester ?: entries.maxOfOrNull { it.semester }

    studentProfile = studentProfile.copy(
        fullName = parsed.fullName ?: studentProfile.fullName,
        registrationNumber = parsed.registrationNumber ?: studentProfile.registrationNumber,
        courseName = parsed.courseName ?: studentProfile.courseName,
        activeSemester = if (!studentProfile.onboardingCompleted || studentProfile.activeSemester.isBlank()) {
            latestSemester ?: studentProfile.activeSemester.ifBlank { "2026.2" }
        } else {
            studentProfile.activeSemester
        },
        onboardingCompleted = true
    )

    for (entry in entries) {
        val matchingCourse = courses.values.firstOrNull { c ->
            c.semester == entry.semester && (
                resolveCourseCode(c).equals(entry.code, ignoreCase = true) ||
                    c.courseId.equals("${entry.code.lowercase()}_${entry.semester.replace(".", "_")}", ignoreCase = true) ||
                    normalizeDedupKey(c.name) == normalizeDedupKey(entry.name)
                )
        }
        val maxAbs = if (entry.totalClasses > 0) {
            (entry.totalClasses / 4).coerceAtLeast(1)
        } else {
            ((entry.workloadHours * 3) / 10).coerceAtLeast(1)
        }

        if (matchingCourse != null) {
            val updatedProf = entry.professor.ifBlank { matchingCourse.professor }
            val updatedBaseAbsences = if (entry.status != "CS" || matchingCourse.baseAbsences == 0) {
                val extraAbs = computeExtraCheckInAbsencesLocked(matchingCourse.courseId)
                (entry.absences - extraAbs).coerceAtLeast(0)
            } else {
                matchingCourse.baseAbsences
            }
            courses[matchingCourse.courseId] = matchingCourse.copy(
                name = entry.name,
                code = entry.code,
                workloadHours = entry.workloadHours,
                maxAbsences = maxAbs,
                baseAbsences = updatedBaseAbsences,
                professor = updatedProf
            )
        } else {
            val semSlug = entry.semester.replace(".", "_")
            var courseId = "${entry.code.lowercase()}_$semSlug"
            if (courseId in courses) {
                generatedIdCounter += 1L
                courseId = "${courseId}_$generatedIdCounter"
            }
            val dept = resolveDepartmentForCourseCode(entry.code)
            val gradeLabel = entry.grade?.let { " · Média: $it" } ?: ""
            val initialNote = "Código: ${entry.code} · Situação: ${entry.status}$gradeLabel"
            courses[courseId] = CourseSeed(
                courseId = courseId,
                semester = entry.semester,
                name = entry.name,
                departmentId = dept.id,
                departmentName = dept.name,
                defaultColorHex = dept.colorHex,
                workloadHours = entry.workloadHours,
                baseAbsences = entry.absences,
                maxAbsences = maxAbs,
                baseCancelledClasses = 0,
                professor = entry.professor,
                buildingAndRoom = "Campus UFOP",
                shortLocation = "UFOP",
                assessments = emptyList(),
                initialNotes = initialNote,
                code = entry.code
            )
            notesByCourseId[courseId] = initialNote
            assessmentsByCourseId[courseId] = mutableListOf()
        }
    }

    persistStateLocked()
    _mutationVersion.value += 1L
    return getAcademicCreReportLocked()
}
