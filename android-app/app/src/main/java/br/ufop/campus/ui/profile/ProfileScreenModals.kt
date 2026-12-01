package br.ufop.campus.ui.profile

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.ufop.campus.core.curriculum.UfopCurriculumCatalog
import br.ufop.campus.core.ffi.AcademicCreReport
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.ffi.TranscriptCourseEntry
import br.ufop.campus.core.security.CampusCryptoEngine
import br.ufop.campus.core.storage.GradeExportStorage
import br.ufop.campus.ui.curriculum.CurriculumMatrixModal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ProfileScreenModals(
    context: Context,
    repository: CampusCoreRepository,
    scope: CoroutineScope,
    activeSemester: String,
    studentProfile: StudentProfile,
    creReport: AcademicCreReport,
    avatarBitmap: ImageBitmap?,
    showCurriculumMatrixModal: Boolean,
    matrixAllowCourseSelection: Boolean,
    showEditProfileSheet: Boolean,
    showShareScheduleSheet: Boolean,
    editingTranscriptEntry: TranscriptCourseEntry?,
    logoutStep: LogoutStep,
    logoutBackupPassword: String,
    logoutBackupError: String?,
    isExportingLogoutBackup: Boolean,
    logoutBackupSavedPath: String?,
    logoutBackupShareUri: Uri?,
    logoutBackupShareFilename: String,
    isClearingForLogout: Boolean,
    onDismissCurriculumMatrix: () -> Unit,
    onDismissEditProfile: () -> Unit,
    onPickPhoto: () -> Unit,
    onAvatarRemoved: () -> Unit,
    onDismissShareSchedule: () -> Unit,
    onScheduleImported: (Int) -> Unit,
    onDismissTranscriptEntry: () -> Unit,
    onLogoutBackupPasswordChange: (String) -> Unit,
    onSetLogoutBackupError: (String?) -> Unit,
    onSetExportingLogoutBackup: (Boolean) -> Unit,
    onLogoutBackupSaved: (displayPath: String, shareUri: Uri?, filename: String) -> Unit,
    onContinueWithoutBackup: () -> Unit,
    onSetClearingForLogout: (Boolean) -> Unit,
    onSetLogoutStep: (LogoutStep) -> Unit,
    onExitApp: () -> Unit
) {
    if (showCurriculumMatrixModal) {
        Dialog(
            onDismissRequest = onDismissCurriculumMatrix,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            CurriculumMatrixModal(
                repository = repository,
                initialCourseQuery = studentProfile.courseName,
                allowCourseSelection = matrixAllowCourseSelection,
                onDismiss = onDismissCurriculumMatrix
            )
        }
    }

    if (showEditProfileSheet) {
        EditStudentProfileBottomSheet(
            initialProfile = studentProfile,
            avatarBitmap = avatarBitmap,
            onDismiss = onDismissEditProfile,
            onPickPhoto = onPickPhoto,
            onRemovePhoto = {
                val latestProfile = repository.getStudentProfile()
                repository.saveStudentProfile(latestProfile.copy(avatarPath = null))
                onAvatarRemoved()
            },
            onSave = { updated, matchedCourse ->
                repository.saveStudentProfile(updated)
                val earliestSem = resolveEarliestSemester(
                    creReport.semesters.map { it.semester }
                )
                val resolvedMatched = matchedCourse?.let { found ->
                    UfopCurriculumCatalog.resolveCourseForStudent(
                        baseCourse = found,
                        registrationNumber = updated.registrationNumber,
                        earliestTranscriptSemester = earliestSem
                    )
                }
                if (resolvedMatched != null && shouldApplyCatalogRequiredHours(
                        repository = repository,
                        registrationNumber = updated.registrationNumber,
                        course = resolvedMatched
                    )
                ) {
                    repository.setTotalRequiredHours(resolvedMatched.chTotal)
                }
                onDismissEditProfile()
            }
        )
    }

    if (showShareScheduleSheet) {
        ScheduleJsonShareBottomSheet(
            repository = repository,
            semester = activeSemester,
            onDismiss = onDismissShareSchedule,
            onImported = onScheduleImported
        )
    }

    editingTranscriptEntry?.let { entry ->
        TranscriptGradeSimulatorDialog(
            entry = entry,
            onDismiss = onDismissTranscriptEntry,
            onSave = { newGrade, newAbsences ->
                repository.updateTranscriptOrCourseGrade(
                    semester = entry.semester,
                    codeOrCourseId = entry.code.ifBlank { entry.id },
                    grade = newGrade,
                    absences = newAbsences
                )
                onDismissTranscriptEntry()
            }
        )
    }

    LogoutAccountFlowDialogs(
        step = logoutStep,
        backupPassword = logoutBackupPassword,
        onBackupPasswordChange = onLogoutBackupPasswordChange,
        backupError = logoutBackupError,
        isExportingBackup = isExportingLogoutBackup,
        backupSavedPath = logoutBackupSavedPath,
        backupShareUri = logoutBackupShareUri,
        backupShareFilename = logoutBackupShareFilename,
        isClearingAccount = isClearingForLogout,
        onDownloadBackupAndContinue = {
            val cleanPass = logoutBackupPassword.trim()
            if (cleanPass.length < 4) {
                onSetLogoutBackupError("A senha do backup deve ter pelo menos 4 caracteres.")
                return@LogoutAccountFlowDialogs
            }
            onSetExportingLogoutBackup(true)
            onSetLogoutBackupError(null)
            val filename = "campus_ufop_backup_${activeSemester.replace(".", "_")}.ufopbackup"
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        repository.flush()
                        val json = repository.exportFullAccountSnapshotJson()
                        val encrypted = CampusCryptoEngine.encryptBackupPayload(json, logoutBackupPassword.toCharArray())
                        GradeExportStorage.saveEncryptedBackup(
                            context = context,
                            repository = repository,
                            filename = filename,
                            encryptedPayload = encrypted
                        )
                    }
                }
                onSetExportingLogoutBackup(false)
                result.onSuccess { saved ->
                    onLogoutBackupSaved(saved.displayPath, saved.shareUri, filename)
                }.onFailure { err ->
                    onSetLogoutBackupError(err.message ?: "Não foi possível gerar o backup criptografado.")
                }
            }
        },
        onContinueWithoutBackup = onContinueWithoutBackup,
        onShareBackup = {
            logoutBackupShareUri?.let { uri ->
                shareBackupUri(context, uri, logoutBackupShareFilename)
            }
        },
        onConfirmFinalLogout = {
            if (isClearingForLogout) return@LogoutAccountFlowDialogs
            onSetClearingForLogout(true)
            scope.launch {
                withContext(Dispatchers.IO) {
                    CampusRepositoryHolder.clearAllUserDataAndPrefs(context, repository)
                }
                withContext(Dispatchers.Main) {
                    onSetClearingForLogout(false)
                    onSetLogoutStep(LogoutStep.NONE)
                    onExitApp()
                }
            }
        },
        onDismiss = {
            if (!isExportingLogoutBackup && !isClearingForLogout) {
                onSetLogoutStep(LogoutStep.NONE)
            }
        }
    )
}
