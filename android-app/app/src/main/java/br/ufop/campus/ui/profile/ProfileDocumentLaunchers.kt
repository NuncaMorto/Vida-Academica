package br.ufop.campus.ui.profile

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import br.ufop.campus.core.curriculum.UfopCurriculumCatalog
import br.ufop.campus.core.diagnostics.CrashDiagnosticsStore
import br.ufop.campus.core.ffi.AcademicCalendarUpdatePackage
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.security.SecurePdfProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
internal class ProfileDocumentLaunchersState(
    val launchAvatarPicker: () -> Unit,
    val launchEnrollmentPdfPicker: () -> Unit,
    val launchTranscriptPdfPicker: () -> Unit,
    val launchAdminCalendarPdfPicker: (targetSemester: String) -> Unit,
    val launchExportCalendarJson: (defaultFileName: String) -> Unit,
    val launchImportCalendarJson: () -> Unit,
    val isImportingPdf: Boolean,
    val pdfFeedbackMessage: String?,
    val pdfFeedbackIsError: Boolean,
    val isImportingTranscript: Boolean,
    val transcriptFeedbackMessage: String?,
    val transcriptFeedbackIsError: Boolean,
    val isPublishingCalendarPdf: Boolean,
    val isExportingCalendarJson: Boolean,
    val isImportingCalendarJson: Boolean,
    val adminFeedbackMessage: String?,
    val adminFeedbackIsError: Boolean,
    val lastPublishedPackage: AcademicCalendarUpdatePackage?,
    val setAdminFeedback: (message: String?, isError: Boolean) -> Unit
)

@Composable
internal fun rememberProfileDocumentLaunchers(
    context: Context,
    repository: CampusCoreRepository,
    scope: CoroutineScope,
    activeSemester: String,
    onAvatarUpdated: () -> Unit
): ProfileDocumentLaunchersState {
    var isImportingPdf by remember { mutableStateOf(false) }
    var pdfFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var pdfFeedbackIsError by remember { mutableStateOf(false) }

    var isImportingTranscript by remember { mutableStateOf(false) }
    var transcriptFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var transcriptFeedbackIsError by remember { mutableStateOf(false) }

    var adminTargetSemester by remember(activeSemester) { mutableStateOf(activeSemester) }
    var isPublishingCalendarPdf by remember { mutableStateOf(false) }
    var isImportingCalendarJson by remember { mutableStateOf(false) }
    var isExportingCalendarJson by remember { mutableStateOf(false) }
    var adminFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var adminFeedbackIsError by remember { mutableStateOf(false) }
    var lastPublishedPackage by remember { mutableStateOf<AcademicCalendarUpdatePackage?>(null) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                copyUriToProfileAvatarFile(context, uri)
            }
            if (savedPath != null) {
                withContext(Dispatchers.IO) {
                    val latestProfile = repository.getStudentProfile()
                    repository.saveStudentProfile(latestProfile.copy(avatarPath = savedPath))
                }
                onAvatarUpdated()
            }
        }
    }

    val adminCalendarPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isPublishingCalendarPdf = true
        adminFeedbackMessage = null
        adminFeedbackIsError = false
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    runCatching {
                        val bytes = readUriBytes(context, uri)
                        repository.adminPublishCalendarPdf(bytes, adminTargetSemester)
                    }
                } finally {
                    runCatching { SecurePdfProcessor.purgeResidualPdfFiles(context) }
                }
            }
            isPublishingCalendarPdf = false
            result.onSuccess { pkg ->
                lastPublishedPackage = pkg
                adminFeedbackIsError = false
                adminFeedbackMessage =
                    "Calendário ${pkg.semester} importado e verificado (${pkg.events.size} eventos)."
            }.onFailure { error ->
                CrashDiagnosticsStore.recordNonFatal(context, "calendar_pdf_import", error)
                adminFeedbackIsError = true
                adminFeedbackMessage =
                    error.message ?: "Falha ao processar o PDF do Calendário Acadêmico."
            }
        }
    }

    val exportCalendarJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isExportingCalendarJson = true
        adminFeedbackMessage = null
        adminFeedbackIsError = false
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = repository.exportCalendarUpdateJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Não foi possível gravar o arquivo selecionado.")
                }
            }
            isExportingCalendarJson = false
            result.onSuccess {
                adminFeedbackIsError = false
                adminFeedbackMessage =
                    "Arquivo do calendário exportado! Compartilhe com outros estudantes."
            }.onFailure { error ->
                adminFeedbackIsError = true
                adminFeedbackMessage =
                    error.message ?: "Falha ao exportar o arquivo de atualização do calendário."
            }
        }
    }

    val importCalendarJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImportingCalendarJson = true
        adminFeedbackMessage = null
        adminFeedbackIsError = false
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = readUriText(context, uri)
                    repository.importCalendarUpdateJson(json)
                }
            }
            isImportingCalendarJson = false
            result.onSuccess { pkg ->
                lastPublishedPackage = pkg
                adminFeedbackIsError = false
                adminFeedbackMessage =
                    "Atualização ${pkg.version} validada (${pkg.events.size} eventos). Toque em \"Atualizar meu calendário\" no topo do Perfil."
            }.onFailure { error ->
                adminFeedbackIsError = true
                adminFeedbackMessage =
                    error.message ?: "Arquivo de calendário inválido ou corrompido."
            }
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImportingPdf = true
        pdfFeedbackMessage = null
        pdfFeedbackIsError = false

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    runCatching {
                        val bytes = readUriBytes(context, uri)
                        val importedCourses = repository.importEnrollmentCertificatePdf(bytes)
                        if (importedCourses <= 0) {
                            throw IllegalStateException(
                                "Nenhuma disciplina identificada. Verifique se é um Atestado de Matrícula da UFOP."
                            )
                        }
                        val updatedProfile = repository.getStudentProfile()
                        val matchedCurriculum = UfopCurriculumCatalog.findCourse(
                            context = context,
                            courseNameOrCode = updatedProfile.courseName,
                            campusHint = updatedProfile.campusName
                        )?.let { found ->
                            val earliestSem = resolveEarliestSemester(
                                repository.getAcademicCreReport().semesters.map { it.semester }
                            )
                            UfopCurriculumCatalog.resolveCourseForStudent(
                                baseCourse = found,
                                registrationNumber = updatedProfile.registrationNumber,
                                earliestTranscriptSemester = earliestSem
                            )
                        }
                        if (matchedCurriculum != null && shouldApplyCatalogRequiredHours(
                                repository = repository,
                                registrationNumber = updatedProfile.registrationNumber,
                                course = matchedCurriculum
                            )
                        ) {
                            repository.setTotalRequiredHours(matchedCurriculum.chTotal)
                        }
                        val semester = updatedProfile.activeSemester.ifBlank { "2026.2" }
                        val importedSlots = repository.listDisciplines(semester, null)
                            .sumOf { repository.listCourseSlots(it.courseId).size }
                        Triple(importedCourses, importedSlots, semester)
                    }
                } finally {
                    runCatching { SecurePdfProcessor.purgeResidualPdfFiles(context) }
                }
            }
            isImportingPdf = false
            result.onSuccess { (coursesCount, slotsCount, semester) ->
                pdfFeedbackIsError = false
                pdfFeedbackMessage = if (slotsCount > 0) {
                    "$coursesCount disciplinas e $slotsCount horários importados do atestado $semester!"
                } else {
                    "$coursesCount disciplinas importadas do atestado $semester!"
                }
            }.onFailure { error ->
                CrashDiagnosticsStore.recordNonFatal(context, "enrollment_pdf_import", error)
                pdfFeedbackIsError = true
                pdfFeedbackMessage = error.message ?: "Falha ao processar o Atestado de Matrícula (PDF)."
            }
        }
    }

    val transcriptPdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImportingTranscript = true
        transcriptFeedbackMessage = null
        transcriptFeedbackIsError = false

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    runCatching {
                        val bytes = readUriBytes(context, uri)
                        repository.importAcademicTranscriptPdf(bytes)
                    }
                } finally {
                    runCatching { SecurePdfProcessor.purgeResidualPdfFiles(context) }
                }
            }
            isImportingTranscript = false
            result.onSuccess { report ->
                val totalCourses = report.semesters.sumOf { it.courses.size }
                transcriptFeedbackIsError = false
                transcriptFeedbackMessage =
                    "Histórico importado: ${report.semesters.size} semestres · $totalCourses registros · CRE ${formatScore(report.overallCre, 2)}."
            }.onFailure { error ->
                CrashDiagnosticsStore.recordNonFatal(context, "transcript_pdf_import", error)
                transcriptFeedbackIsError = true
                transcriptFeedbackMessage =
                    error.message ?: "Falha ao processar o Histórico Escolar (PDF)."
            }
        }
    }

    return ProfileDocumentLaunchersState(
        launchAvatarPicker = { avatarPickerLauncher.launch("image/*") },
        launchEnrollmentPdfPicker = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
        launchTranscriptPdfPicker = { transcriptPdfPickerLauncher.launch(arrayOf("application/pdf")) },
        launchAdminCalendarPdfPicker = { targetSemester ->
            adminTargetSemester = targetSemester
            adminCalendarPdfLauncher.launch(arrayOf("application/pdf"))
        },
        launchExportCalendarJson = { defaultFileName ->
            exportCalendarJsonLauncher.launch(defaultFileName)
        },
        launchImportCalendarJson = { importCalendarJsonLauncher.launch(arrayOf("*/*")) },
        isImportingPdf = isImportingPdf,
        pdfFeedbackMessage = pdfFeedbackMessage,
        pdfFeedbackIsError = pdfFeedbackIsError,
        isImportingTranscript = isImportingTranscript,
        transcriptFeedbackMessage = transcriptFeedbackMessage,
        transcriptFeedbackIsError = transcriptFeedbackIsError,
        isPublishingCalendarPdf = isPublishingCalendarPdf,
        isExportingCalendarJson = isExportingCalendarJson,
        isImportingCalendarJson = isImportingCalendarJson,
        adminFeedbackMessage = adminFeedbackMessage,
        adminFeedbackIsError = adminFeedbackIsError,
        lastPublishedPackage = lastPublishedPackage,
        setAdminFeedback = { message, isError ->
            adminFeedbackMessage = message
            adminFeedbackIsError = isError
        }
    )
}
