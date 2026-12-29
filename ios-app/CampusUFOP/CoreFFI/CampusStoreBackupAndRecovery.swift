import Foundation

// MARK: - CampusStore Backup, Recovery, Quarantine & Full Reset

public extension CampusStore {

    @discardableResult
    func loadPersistedEncryptedStateIfAvailable(allowQuarantineCreation: Bool = true) -> Bool {
        let fm = FileManager.default
        let primaryUrl = Self.encryptedStateFileUrl
        let backupUrl = Self.encryptedStateBackupFileUrl
        let candidates = [primaryUrl, backupUrl].filter { fm.fileExists(atPath: $0.path) }

        if candidates.isEmpty {
            persistenceBlockedDueToLoadError = false
            persistenceLoadErrorMessage = nil
            quarantinedStateFilenames = []
            return true
        }

        var sawSecurityFailure = false
        for candidate in candidates {
            guard let raw = try? String(contentsOf: candidate, encoding: .utf8),
                  !raw.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
                continue
            }
            let plainJson: String
            do {
                plainJson = try CampusCryptoEngine.decryptStatePayloadIfNeeded(raw)
            } catch {
                sawSecurityFailure = true
                continue
            }
            guard let data = plainJson.data(using: .utf8),
                  let decoded = try? JSONDecoder().decode(PersistedCampusState.self, from: data) else {
                continue
            }

            applySnapshot(decoded, resetMissingOptionalFields: false)
            persistenceBlockedDueToLoadError = false
            persistenceLoadErrorMessage = nil
            quarantinedStateFilenames = []

            if candidate != primaryUrl {
                try? raw.write(to: primaryUrl, atomically: true, encoding: .utf8)
                #if os(iOS)
                try? (primaryUrl as NSURL).setResourceValue(
                    URLFileProtection.completeUntilFirstUserAuthentication,
                    forKey: .fileProtectionKey
                )
                #endif
            }
            return true
        }

        if allowQuarantineCreation && quarantinedStateFilenames.isEmpty {
            quarantinedStateFilenames = Self.createCorruptQuarantineCopies(for: candidates)
        }
        persistenceBlockedDueToLoadError = true
        persistenceLoadErrorMessage = sawSecurityFailure
            ? "Não foi possível descriptografar os dados salvos neste aparelho. Seus arquivos originais foram preservados em segurança."
            : "Os arquivos locais salvos parecem incompletos ou corrompidos. Seus arquivos originais foram preservados em segurança."
        return false
    }

    @discardableResult
    func retryLoadPersistedEncryptedState() -> Bool {
        flush()
        let recovered = loadPersistedEncryptedStateIfAvailable(allowQuarantineCreation: false)
        if recovered {
            ensureOfficialCalendarEventsLoaded()
            _ = applyRoomAllocationCatalog()
        }
        return recovered
    }

    func resetStateAfterLoadErrorAndUnlockPersistence() {
        clearPendingPersistence()
        let fm = FileManager.default
        let primaryUrl = Self.encryptedStateFileUrl
        let backupUrl = Self.encryptedStateBackupFileUrl
        let existing = [primaryUrl, backupUrl].filter { fm.fileExists(atPath: $0.path) }
        if !existing.isEmpty && quarantinedStateFilenames.isEmpty {
            _ = Self.createCorruptQuarantineCopies(for: existing)
        }
        try? fm.removeItem(at: primaryUrl)
        try? fm.removeItem(at: backupUrl)
        persistenceBlockedDueToLoadError = false
        persistenceLoadErrorMessage = nil
        quarantinedStateFilenames = []
        studentProfile = StudentProfile(onboardingCompleted: false)
        transcriptEntries = []
        isEadByCourseId = [:]
        turmaByCourseId = [:]
        dynamicGridCompletedByMatrix = [:]
        dynamicGridOverridesByMatrix = [:]
        dynamicGridRuleSettings = DynamicGridRuleSettings()
        selectedCurriculumVersionsByCourse = [:]
        attendanceIndicatorStyle = "BADGE"
        notificationPreferences = NotificationPreferences()
        timetableOrientation = "vertical"
        timetableReducedMode = false
        timetableFullDayGrid = false
        timetableModalHorizontal = true
        timetableEmbeddedHorizontal = false
        mapInactivityResetPrefs = MapInactivityResetPrefs()
        UserDefaults.standard.removeObject(forKey: "campus.ufop.selectedCurriculumVersionsByCourse")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.attendanceIndicatorStyle")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.notificationPreferences")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.timetableOrientation")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.timetableReducedMode")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.timetableFullDayGrid")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.timetableModalHorizontal")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.timetableEmbeddedHorizontal")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.mapInactivityResetPrefs")
        UserDefaults.standard.removeObject(forKey: "cre_privacy_hidden")
        CampusWidgetSnapshotStore.clear()
        CampusNotificationScheduler.shared.cancelAllAndClearTracking()
        friendSchedules = []
        selectedFriendScheduleId = nil
        requestedTimetablePresentation = false
        requestedStudiesSegment = nil
        guidedTourCompleted = false
        seedUFOP2026_2Data()
        ensureOfficialCalendarEventsLoaded()
        _ = applyRoomAllocationCatalog()
        syncSharedWidgetSnapshot()
        flush()
    }

    private static func createCorruptQuarantineCopies(for urls: [URL]) -> [String] {
        let fm = FileManager.default
        let stamp = Int64(Date().timeIntervalSince1970 * 1000.0)
        var createdNames: [String] = []
        for (idx, sourceUrl) in urls.enumerated() {
            let dir = sourceUrl.deletingLastPathComponent()
            var destUrl = dir.appendingPathComponent("\(sourceUrl.lastPathComponent).corrupt-\(stamp)")
            if fm.fileExists(atPath: destUrl.path) {
                destUrl = dir.appendingPathComponent("\(sourceUrl.lastPathComponent).corrupt-\(stamp)-\(idx)")
            }
            if (try? fm.copyItem(at: sourceUrl, to: destUrl)) != nil {
                createdNames.append(destUrl.lastPathComponent)
            }
        }
        return createdNames
    }

    func exportEncryptedBackup(password: String) throws -> String {
        flush()
        let snapshot = capturePersistedState()
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys]
        let data = try encoder.encode(snapshot)
        guard let json = String(data: data, encoding: .utf8) else {
            throw CampusCryptoError.encryptionFailed
        }
        return try CampusCryptoEngine.encryptBackupPayload(json, password: password)
    }

    @discardableResult
    func importEncryptedBackup(_ bundle: String, password: String) throws -> StudentProfile {
        let json = try CampusCryptoEngine.decryptBackupPayload(bundle, password: password)
        guard let data = json.data(using: .utf8) else {
            throw CampusCryptoError.invalidBackupFormat
        }
        let decoded = try JSONDecoder().decode(PersistedCampusState.self, from: data)
        applySnapshot(decoded, resetMissingOptionalFields: true)
        persistenceBlockedDueToLoadError = false
        persistenceLoadErrorMessage = nil
        quarantinedStateFilenames = []
        studentProfile.onboardingCompleted = true
        ensureOfficialCalendarEventsLoaded()
        _ = applyRoomAllocationCatalog()
        persistEncryptedState()
        flush()
        return studentProfile
    }

    func signOutAndResetAllData(lockManager: AppLockManager, appearance: CampusAppearanceController) {
        clearPendingPersistence()
        try? FileManager.default.removeItem(at: Self.encryptedStateFileUrl)
        try? FileManager.default.removeItem(at: Self.encryptedStateBackupFileUrl)
        persistenceBlockedDueToLoadError = false
        persistenceLoadErrorMessage = nil
        quarantinedStateFilenames = []
        SecurePdfProcessor.purgeResidualTemporaryPdfs()
        lockManager.clearAllLockData()
        appearance.resetDefaults()
        studentProfile = StudentProfile(onboardingCompleted: false)
        transcriptEntries = []
        isEadByCourseId = [:]
        turmaByCourseId = [:]
        dynamicGridCompletedByMatrix = [:]
        dynamicGridOverridesByMatrix = [:]
        dynamicGridRuleSettings = DynamicGridRuleSettings()
        selectedCurriculumVersionsByCourse = [:]
        attendanceIndicatorStyle = "BADGE"
        notificationPreferences = NotificationPreferences()
        timetableOrientation = "vertical"
        timetableReducedMode = false
        timetableFullDayGrid = false
        timetableModalHorizontal = true
        timetableEmbeddedHorizontal = false
        mapInactivityResetPrefs = MapInactivityResetPrefs()
        UserDefaults.standard.removeObject(forKey: "campus.ufop.selectedCurriculumVersionsByCourse")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.attendanceIndicatorStyle")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.notificationPreferences")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.timetableOrientation")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.timetableReducedMode")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.timetableFullDayGrid")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.timetableModalHorizontal")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.timetableEmbeddedHorizontal")
        UserDefaults.standard.removeObject(forKey: "campus.ufop.mapInactivityResetPrefs")
        UserDefaults.standard.removeObject(forKey: "cre_privacy_hidden")
        CampusWidgetSnapshotStore.clear()
        CampusNotificationScheduler.shared.cancelAllAndClearTracking()
        friendSchedules = []
        selectedFriendScheduleId = nil
        requestedTimetablePresentation = false
        requestedStudiesSegment = nil
        guidedTourCompleted = false
        seedUFOP2026_2Data()
        ensureOfficialCalendarEventsLoaded()
        _ = applyRoomAllocationCatalog()
        syncSharedWidgetSnapshot()
        flush()
    }

    internal func applySnapshot(_ snapshot: PersistedCampusState, resetMissingOptionalFields: Bool = false) {
        self.studentProfile = snapshot.studentProfile
        self.selectedSemesterFilter = snapshot.selectedSemesterFilter.isEmpty ? "2026.2" : snapshot.selectedSemesterFilter
        _ = setActiveCampus(campusId: snapshot.activeCampusId)
        self.disciplines = snapshot.disciplines
        self.courseScheduleSlots = snapshot.courseScheduleSlots
        self.timetableSlots = snapshot.timetableSlots
        self.assessmentsByDiscipline = snapshot.assessmentsByDiscipline
        self.notesByDiscipline = snapshot.notesByDiscipline
        self.agendaItemsByDate = snapshot.agendaItemsByDate
        self.recordedStatusByAgendaItem = snapshot.recordedStatusByAgendaItem
        self.absenceHistoryBySession = snapshot.absenceHistoryBySession
        self.transcriptEntries = snapshot.transcriptEntries
        self.isEadByCourseId = snapshot.isEadByCourseId
        self.turmaByCourseId = snapshot.turmaByCourseId
        self.dynamicGridCompletedByMatrix = snapshot.dynamicGridCompletedByMatrix ?? [:]
        self.dynamicGridOverridesByMatrix = snapshot.dynamicGridOverridesByMatrix ?? [:]
        self.dynamicGridRuleSettings = snapshot.dynamicGridRuleSettings ?? DynamicGridRuleSettings()
        self.friendSchedules = snapshot.friendSchedules ?? []
        if let restoredStyle = snapshot.attendanceIndicatorStyle {
            let normalized = Self.normalizeAttendanceIndicatorStyle(restoredStyle)
            self.attendanceIndicatorStyle = normalized
            UserDefaults.standard.set(normalized, forKey: "campus.ufop.attendanceIndicatorStyle")
        } else if resetMissingOptionalFields {
            self.attendanceIndicatorStyle = "BADGE"
            UserDefaults.standard.set("BADGE", forKey: "campus.ufop.attendanceIndicatorStyle")
        }
        if let restoredVersions = snapshot.selectedCurriculumVersionsByCourse {
            var normalized: [String: String] = [:]
            for (k, v) in restoredVersions {
                let cleanKey = k.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                let cleanVal = v.trimmingCharacters(in: .whitespacesAndNewlines)
                if !cleanKey.isEmpty && !cleanVal.isEmpty {
                    normalized[cleanKey] = cleanVal
                }
            }
            self.selectedCurriculumVersionsByCourse = normalized
            UserDefaults.standard.set(normalized, forKey: "campus.ufop.selectedCurriculumVersionsByCourse")
        } else if resetMissingOptionalFields {
            self.selectedCurriculumVersionsByCourse = [:]
            UserDefaults.standard.removeObject(forKey: "campus.ufop.selectedCurriculumVersionsByCourse")
        }
        if let restoredNotif = snapshot.notificationPreferences?.normalized() {
            self.notificationPreferences = restoredNotif
            if let encoded = try? JSONEncoder().encode(restoredNotif) {
                UserDefaults.standard.set(encoded, forKey: "campus.ufop.notificationPreferences")
            }
        } else if resetMissingOptionalFields {
            self.notificationPreferences = NotificationPreferences()
            UserDefaults.standard.removeObject(forKey: "campus.ufop.notificationPreferences")
        }
        if let activeFriendId = selectedFriendScheduleId,
           !self.friendSchedules.contains(where: { $0.id == activeFriendId }) {
            self.selectedFriendScheduleId = nil
        }
        rebuildAcademicActivitiesFromAssessments()
    }
}
