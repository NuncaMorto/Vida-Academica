package br.ufop.campus.core.ffi

import br.ufop.campus.core.curriculum.DynamicCourseOverride
import br.ufop.campus.core.curriculum.DynamicGridRuleSettings
import br.ufop.campus.ui.theme.CampusAccessibilitySettings
import org.json.JSONArray
import org.json.JSONObject

internal data class PersistedCourseSnapshot(
    val courseId: String,
    val code: String,
    val semester: String,
    val departmentId: String,
    val departmentName: String,
    val resolvedColorHex: String,
    val name: String,
    val professor: String,
    val workloadHours: Int,
    val maxAbsences: Int,
    val baseAbsences: Int,
    val baseCancelledClasses: Int,
    val buildingAndRoom: String,
    val shortLocation: String,
    val notes: String
)

internal data class PersistedSessionSnapshot(
    val slotId: String,
    val courseId: String,
    val sessionDate: String,
    val status: AttendanceStatus,
    val weatherTempC: Int,
    val weatherCondition: String,
    val classWeight: Int,
    val startTime: String,
    val endTime: String
)

internal data class PersistedStateSnapshot(
    val activeCampusId: String,
    val generatedIdCounter: Long,
    val lastWeatherFetchEpochMs: Long,
    val darkThemePreference: String,
    val accentColorPreference: String,
    val attendanceIndicatorStyle: String,
    val exportFolderTreeUri: String?,
    val exportFolderDisplayLabel: String,
    val studentProfile: StudentProfile,
    val campusWeatherById: Map<String, InMemoryCampusRepository.CampusWeather>,
    val departmentColorOverrides: Map<String, String>,
    val courses: List<PersistedCourseSnapshot>,
    val slots: List<SlotSeed>,
    val sessions: List<PersistedSessionSnapshot>,
    val commitments: List<CommitmentSeed>,
    val assessments: List<AssessmentItem>,
    val friendSchedules: List<InMemoryCampusRepository.FriendScheduleEntry>,
    val calendarEventsBySemester: Map<String, List<AcademicCalendarEvent>>,
    val adminUnlocked: Boolean,
    val pendingCalendarUpdate: AcademicCalendarUpdatePackage?,
    val latestPublishedCalendarUpdate: AcademicCalendarUpdatePackage?,
    val totalRequiredHours: Int,
    val importedCompletedHours: Int,
    val transcriptEntries: List<TranscriptCourseEntry>,
    val guidedTourCompleted: Boolean,
    val lastSeenReleaseVersion: String,
    val accessibilitySettings: CampusAccessibilitySettings,
    val dynamicGridCompletedByMatrix: Map<String, List<String>>,
    val dynamicGridOverridesByMatrix: Map<String, Map<String, DynamicCourseOverride>>,
    val dynamicGridRuleSettings: DynamicGridRuleSettings,
    val selectedCurriculumVersionsByCourse: Map<String, String>,
    val notificationPreferences: NotificationPreferences
)

/**
 * Captura um snapshot imutável em memória sob o lock rápido do repositório,
 * permitindo que a serialização JSON, criptografia AES-GCM e escrita em disco
 * aconteçam fora do lock e fora da Main Thread.
 */
internal fun InMemoryCampusRepository.capturePersistedStateSnapshotLocked(): PersistedStateSnapshot {
    val slotById = slots.associateBy { it.slotId }
    val courseSnapshots = courses.values.map { course ->
        PersistedCourseSnapshot(
            courseId = course.courseId,
            code = resolveCourseCode(course),
            semester = course.semester,
            departmentId = course.departmentId,
            departmentName = resolveDepartmentName(course),
            resolvedColorHex = resolveCourseColor(course),
            name = course.name,
            professor = course.professor,
            workloadHours = course.workloadHours,
            maxAbsences = course.maxAbsences,
            baseAbsences = course.baseAbsences,
            baseCancelledClasses = course.baseCancelledClasses,
            buildingAndRoom = course.buildingAndRoom,
            shortLocation = course.shortLocation,
            notes = notesByCourseId[course.courseId] ?: course.initialNotes
        )
    }

    val sessionSnapshots = ArrayList<PersistedSessionSnapshot>(checkInStatusBySessionKey.size)
    checkInStatusBySessionKey.forEach { (key, status) ->
        val separator = key.lastIndexOf('_')
        if (separator > 0) {
            val slotId = key.substring(0, separator)
            val sessionDate = key.substring(separator + 1)
            val slot = slotById[slotId]
            sessionSnapshots.add(
                PersistedSessionSnapshot(
                    slotId = slotId,
                    courseId = slot?.courseId ?: "",
                    sessionDate = sessionDate,
                    status = status,
                    weatherTempC = slot?.defaultTempC ?: 22,
                    weatherCondition = slot?.weatherCondition ?: "Ensolarado",
                    classWeight = if (status == AttendanceStatus.ABSENT) (slot?.classWeight ?: 1) else 0,
                    startTime = slot?.startTime ?: "08:00",
                    endTime = slot?.endTime ?: "09:40"
                )
            )
        }
    }

    val assessmentSnapshots = ArrayList<AssessmentItem>()
    assessmentsByCourseId.values.forEach { list ->
        assessmentSnapshots.addAll(list)
    }

    val calendarSnapshots = LinkedHashMap<String, List<AcademicCalendarEvent>>(calendarEventsBySemester.size)
    calendarEventsBySemester.forEach { (sem, list) ->
        calendarSnapshots[sem] = list.toList()
    }

    val dynamicGridSnapshots = LinkedHashMap<String, List<String>>(dynamicGridCompletedByMatrix.size)
    dynamicGridCompletedByMatrix.forEach { (matrixId, codes) ->
        dynamicGridSnapshots[matrixId] = codes.toList()
    }

    val dynamicGridOverridesSnapshots = LinkedHashMap<String, Map<String, DynamicCourseOverride>>(dynamicGridOverridesByMatrix.size)
    dynamicGridOverridesByMatrix.forEach { (matrixId, overridesMap) ->
        if (overridesMap.isNotEmpty()) {
            dynamicGridOverridesSnapshots[matrixId] = LinkedHashMap(overridesMap)
        }
    }

    return PersistedStateSnapshot(
        activeCampusId = activeCampusId,
        generatedIdCounter = generatedIdCounter,
        lastWeatherFetchEpochMs = lastWeatherFetchEpochMs,
        darkThemePreference = darkThemePreference,
        accentColorPreference = accentColorPreference,
        attendanceIndicatorStyle = attendanceIndicatorStyle,
        exportFolderTreeUri = exportFolderTreeUri,
        exportFolderDisplayLabel = exportFolderDisplayLabel,
        studentProfile = studentProfile,
        campusWeatherById = LinkedHashMap(campusWeatherById),
        departmentColorOverrides = LinkedHashMap(departmentColorOverrides),
        courses = courseSnapshots,
        slots = slots.toList(),
        sessions = sessionSnapshots,
        commitments = commitments.toList(),
        assessments = assessmentSnapshots,
        friendSchedules = friendSchedules.toList(),
        calendarEventsBySemester = calendarSnapshots,
        adminUnlocked = adminUnlocked,
        pendingCalendarUpdate = pendingCalendarUpdate,
        latestPublishedCalendarUpdate = latestPublishedCalendarUpdate,
        totalRequiredHours = totalRequiredHours,
        importedCompletedHours = importedCompletedHours,
        transcriptEntries = transcriptEntries.toList(),
        guidedTourCompleted = guidedTourCompleted,
        lastSeenReleaseVersion = lastSeenReleaseVersion,
        accessibilitySettings = accessibilitySettings,
        dynamicGridCompletedByMatrix = dynamicGridSnapshots,
        dynamicGridOverridesByMatrix = dynamicGridOverridesSnapshots,
        dynamicGridRuleSettings = dynamicGridRuleSettings,
        selectedCurriculumVersionsByCourse = LinkedHashMap(selectedCurriculumVersionsByCourse),
        notificationPreferences = notificationPreferences
    )
}

internal fun PersistedStateSnapshot.toJsonObject(): JSONObject {
    val root = JSONObject()
    root.put("schemaVersion", PERSISTED_SCHEMA_VERSION)
    root.put("activeCampusId", activeCampusId)
    root.put("generatedIdCounter", generatedIdCounter)
    root.put("lastWeatherFetchEpochMs", lastWeatherFetchEpochMs)
    root.put("darkThemePreference", darkThemePreference)
    root.put("accentColorPreference", accentColorPreference)
    root.put("accent_color_key", accentColorPreference)
    root.put("attendanceIndicatorStyle", attendanceIndicatorStyle)
    if (exportFolderTreeUri != null) {
        root.put("exportFolderTreeUri", exportFolderTreeUri)
    } else {
        root.put("exportFolderTreeUri", JSONObject.NULL)
    }
    root.put("exportFolderDisplayLabel", exportFolderDisplayLabel)

    val profileJson = JSONObject().apply {
        put("fullName", studentProfile.fullName)
        put("registrationNumber", studentProfile.registrationNumber)
        put("courseName", studentProfile.courseName)
        put("campusName", studentProfile.campusName)
        put("activeSemester", studentProfile.activeSemester)
        put("semesterStartDate", studentProfile.semesterStartDate)
        put("semesterEndDate", studentProfile.semesterEndDate)
        if (studentProfile.avatarPath != null) {
            put("avatarPath", studentProfile.avatarPath)
        }
        put("onboardingCompleted", studentProfile.onboardingCompleted)
    }
    root.put("studentProfile", profileJson)

    val weatherJson = JSONObject()
    campusWeatherById.forEach { (cId, cw) ->
        weatherJson.put(cId, JSONObject().apply {
            put("tempC", cw.tempC)
            put("condition", cw.condition)
        })
    }
    root.put("campusWeather", weatherJson)

    val deptColorsJson = JSONObject()
    departmentColorOverrides.forEach { (deptId, colorHex) ->
        deptColorsJson.put(deptId, colorHex)
    }
    root.put("departmentColorOverrides", deptColorsJson)

    val coursesArr = JSONArray()
    courses.forEach { course ->
        val obj = JSONObject()
        obj.put("id", course.courseId)
        obj.put("courseId", course.courseId)
        obj.put("code", course.code)
        obj.put("semester", course.semester)
        obj.put("departmentId", course.departmentId)
        obj.put("departmentName", course.departmentName)
        obj.put("colorOverrideHex", course.resolvedColorHex)
        obj.put("defaultColorHex", course.resolvedColorHex)
        obj.put("name", course.name)
        obj.put("professor", course.professor)
        obj.put("workloadHours", course.workloadHours)
        obj.put("maxAbsences", course.maxAbsences)
        obj.put("manualAbsences", course.baseAbsences)
        obj.put("baseCancelledClasses", course.baseCancelledClasses)
        obj.put("buildingAndRoom", course.buildingAndRoom)
        obj.put("shortLocation", course.shortLocation)
        obj.put("notes", course.notes)
        coursesArr.put(obj)
    }
    root.put("courses", coursesArr)

    val slotsArr = JSONArray()
    slots.forEach { slot ->
        val obj = JSONObject()
        obj.put("slotId", slot.slotId)
        obj.put("courseId", slot.courseId)
        obj.put("dayOfWeek", slot.dayOfWeek)
        obj.put("startTime", slot.startTime)
        obj.put("endTime", slot.endTime)
        obj.put("building", slot.building)
        obj.put("room", slot.room)
        obj.put("shortLocation", slot.shortLocation)
        obj.put("defaultTempC", slot.defaultTempC)
        obj.put("weatherCondition", slot.weatherCondition)
        obj.put("classWeight", slot.classWeight)
        slotsArr.put(obj)
    }
    root.put("slots", slotsArr)

    val sessionsArr = JSONArray()
    sessions.forEach { session ->
        val obj = JSONObject()
        obj.put("slotId", session.slotId)
        obj.put("courseId", session.courseId)
        obj.put("sessionDate", session.sessionDate)
        obj.put("status", session.status.name)
        obj.put("weatherTempC", session.weatherTempC)
        obj.put("weatherCondition", session.weatherCondition)
        obj.put("classWeight", session.classWeight)
        obj.put("startTime", session.startTime)
        obj.put("endTime", session.endTime)
        sessionsArr.put(obj)
    }
    root.put("sessions", sessionsArr)

    val commitmentsArr = JSONArray()
    commitments.forEach { comm ->
        val obj = JSONObject()
        obj.put("id", comm.id)
        obj.put("isoDate", comm.isoDate)
        obj.put("title", comm.title)
        obj.put("startTime", comm.startTime)
        obj.put("endTime", comm.endTime)
        obj.put("location", comm.location)
        obj.put("subtitle", comm.subtitle)
        obj.put("colorHex", comm.colorHex)
        obj.put("weatherTempC", comm.weatherTempC)
        commitmentsArr.put(obj)
    }
    root.put("commitments", commitmentsArr)

    val assessmentsArr = JSONArray()
    assessments.forEach { item ->
        val obj = JSONObject()
        obj.put("id", item.id)
        obj.put("courseId", item.courseId)
        obj.put("dayNumber", item.dayNumber)
        obj.put("monthShort", item.monthShort)
        obj.put("title", item.title)
        obj.put("kind", item.kind)
        obj.put("dueTime", item.dueTime)
        obj.put("dueDate", item.dueDate)
        obj.put("completed", item.completed)
        assessmentsArr.put(obj)
    }
    root.put("assessments", assessmentsArr)

    val friendsArr = JSONArray()
    friendSchedules.forEach { friend ->
        val fObj = JSONObject()
        fObj.put("id", friend.id)
        fObj.put("friendName", friend.friendName)
        fObj.put("courseName", friend.courseName)
        fObj.put("semester", friend.semester)
        if (!friend.avatarBase64.isNullOrBlank()) {
            fObj.put("avatarBase64", friend.avatarBase64)
        }
        val fcArr = JSONArray()
        friend.courses.forEach { fc ->
            fcArr.put(JSONObject().apply {
                put("courseId", fc.courseId)
                put("code", deriveCourseCodeFallback(fc.code, "", fc.courseId, fc.name))
                put("name", fc.name)
                put("departmentId", fc.departmentId)
            })
        }
        fObj.put("courses", fcArr)
        val fsArr = JSONArray()
        friend.slots.forEach { fs ->
            fsArr.put(JSONObject().apply {
                put("slotId", fs.slotId)
                put("courseId", fs.courseId)
                put("dayOfWeek", fs.dayOfWeek)
                put("startTime", fs.startTime)
                put("endTime", fs.endTime)
                put("shortLocation", fs.shortLocation)
            })
        }
        fObj.put("slots", fsArr)
        friendsArr.put(fObj)
    }
    root.put("friendSchedules", friendsArr)

    val calEventsJson = JSONObject()
    calendarEventsBySemester.forEach { (sem, list) ->
        val arr = JSONArray()
        list.forEach { ev ->
            arr.put(JSONObject().apply {
                put("id", ev.id)
                put("semester", ev.semester)
                put("eventDate", ev.eventDate)
                put("dayNumber", ev.dayNumber)
                put("monthShort", ev.monthShort)
                put("title", ev.title)
                put("category", ev.category)
            })
        }
        calEventsJson.put(sem, arr)
    }
    root.put("calendarEventsBySemester", calEventsJson)
    root.put("adminUnlocked", adminUnlocked)
    pendingCalendarUpdate?.let { root.put("pendingCalendarUpdate", calendarPackageToJson(it)) }
    latestPublishedCalendarUpdate?.let { root.put("latestPublishedCalendarUpdate", calendarPackageToJson(it)) }

    root.put("totalRequiredHours", totalRequiredHours)
    root.put("importedCompletedHours", importedCompletedHours)
    val txArr = JSONArray()
    transcriptEntries.forEach { entry ->
        txArr.put(JSONObject().apply {
            put("id", entry.id)
            put("semester", entry.semester)
            put("code", entry.code)
            put("name", entry.name)
            put("workloadHours", entry.workloadHours)
            if (entry.grade != null) {
                put("grade", entry.grade)
            } else {
                put("grade", JSONObject.NULL)
            }
            put("absences", entry.absences)
            put("totalClasses", entry.totalClasses)
            put("status", entry.status)
            put("professor", entry.professor)
        })
    }
    root.put("transcriptEntries", txArr)

    root.put("guidedTourCompleted", guidedTourCompleted)
    root.put("lastSeenReleaseVersion", lastSeenReleaseVersion)
    root.put(
        "accessibilitySettings",
        JSONObject().apply {
            put("screenReaderOptimized", accessibilitySettings.screenReaderOptimized)
            put("fontScaleMultiplier", accessibilitySettings.fontScaleMultiplier.toDouble())
            put("highContrastMode", accessibilitySettings.highContrastMode)
            put("reduceMotion", accessibilitySettings.reduceMotion)
            put("largeTouchTargets", accessibilitySettings.largeTouchTargets)
            put("boldTextBoost", accessibilitySettings.boldTextBoost)
        }
    )

    val dynamicGridJson = JSONObject()
    dynamicGridCompletedByMatrix.forEach { (matrixId, codes) ->
        val arr = JSONArray()
        codes.forEach { code -> arr.put(code) }
        dynamicGridJson.put(matrixId, arr)
    }
    root.put("dynamicGridCompletedByMatrix", dynamicGridJson)

    val dynamicGridOverridesJson = JSONObject()
    dynamicGridOverridesByMatrix.forEach { (matrixId, overridesMap) ->
        val matrixObj = JSONObject()
        overridesMap.forEach { (code, ov) ->
            if (!ov.isDefault) {
                matrixObj.put(
                    code,
                    JSONObject().apply {
                        put("code", ov.code)
                        put("prerequisiteWaived", ov.prerequisiteWaived)
                        put("consecutivePeriodWaived", ov.consecutivePeriodWaived)
                        put("seatOrClassRequest", ov.seatOrClassRequest.key)
                        put("requestStatus", ov.requestStatus.key)
                        put("roleOverride", ov.roleOverride.key)
                        put("countsAsPrereqWhenWaived", ov.countsAsPrereqWhenWaived)
                        put("note", ov.note)
                    }
                )
            }
        }
        if (matrixObj.length() > 0) {
            dynamicGridOverridesJson.put(matrixId, matrixObj)
        }
    }
    root.put("dynamicGridOverridesByMatrix", dynamicGridOverridesJson)

    root.put(
        "dynamicGridRuleSettings",
        JSONObject().apply {
            if (dynamicGridRuleSettings.weeklyHoursLimitOverride != null) {
                put("weeklyHoursLimitOverride", dynamicGridRuleSettings.weeklyHoursLimitOverride)
            } else {
                put("weeklyHoursLimitOverride", JSONObject.NULL)
            }
            put("weeklyHoursIncreaseRequested", dynamicGridRuleSettings.weeklyHoursIncreaseRequested)
            put("consecutivePeriodsWindow", dynamicGridRuleSettings.consecutivePeriodsWindow)
            put("showConsecutivePeriodsAlert", dynamicGridRuleSettings.showConsecutivePeriodsAlert)
            if (dynamicGridRuleSettings.weeklyHoursLimitByCourse.isNotEmpty()) {
                val byCourseJson = JSONObject()
                dynamicGridRuleSettings.weeklyHoursLimitByCourse.forEach { (rawCode, rawLimit) ->
                    val cleanCode = rawCode.trim().uppercase()
                    if (cleanCode.isNotEmpty() && rawLimit > 0) {
                        byCourseJson.put(cleanCode, rawLimit.coerceIn(8, 60))
                    }
                }
                put("weeklyHoursLimitByCourse", byCourseJson)
            }
        }
    )

    val curriculumVersionsJson = JSONObject()
    selectedCurriculumVersionsByCourse.forEach { (courseCode, version) ->
        curriculumVersionsJson.put(courseCode, version)
    }
    root.put("selectedCurriculumVersionsByCourse", curriculumVersionsJson)

    root.put(
        "notificationPreferences",
        JSONObject().apply {
            put("classReminderEnabled", notificationPreferences.classReminderEnabled)
            put("classLeadMinutes", notificationPreferences.classLeadMinutes)
            put("liveActivityEnabled", notificationPreferences.liveActivityEnabled)
            put("deadlineReminderEnabled", notificationPreferences.deadlineReminderEnabled)
            put("absenceAlertEnabled", notificationPreferences.absenceAlertEnabled)
            put("morningSummaryEnabled", notificationPreferences.morningSummaryEnabled)
        }
    )

    return root
}

internal fun InMemoryCampusRepository.buildPersistedJsonLocked(): JSONObject =
    capturePersistedStateSnapshotLocked().toJsonObject()
