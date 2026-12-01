package br.ufop.campus.core.ffi

import br.ufop.campus.core.uniffi.ParsedSyllabusReport
import br.ufop.campus.core.uniffi.SyllabusCourseCandidate
import br.ufop.campus.core.uniffi.parseSyllabusAutoDetectText
import br.ufop.campus.core.uniffi.parseSyllabusText

internal fun parseSyllabusForCourse(
    course: CourseSeed,
    rawText: String,
    notesByCourseId: Map<String, String>
): ParsedSyllabusReport = parseSyllabusText(
    rawText = rawText,
    targetCourseCode = course.code,
    targetCourseName = course.name,
    targetCourseNotes = notesByCourseId[course.courseId] ?: course.initialNotes,
    semester = course.semester
)

internal fun parseSyllabusAutoDetect(
    candidates: List<CourseSeed>,
    rawText: String,
    notesByCourseId: Map<String, String>,
    semester: String
): ParsedSyllabusReport = parseSyllabusAutoDetectText(
    rawText = rawText,
    candidates = candidates.map { course ->
        SyllabusCourseCandidate(
            courseId = course.courseId,
            code = course.code,
            name = course.name,
            notes = notesByCourseId[course.courseId] ?: course.initialNotes,
            semester = course.semester
        )
    },
    semester = semester
)
