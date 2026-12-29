package br.ufop.campus.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.DisciplineDetail
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.SyllabusImportReport
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.DepartmentMathBlue
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.parseHexColor

@Composable
internal fun OnboardingStep2SyllabusUpload(
    disciplines: List<DisciplineSummaryCard>,
    disciplineDetailsById: Map<String, DisciplineDetail?>,
    syllabusReports: Map<String, SyllabusImportReport>,
    uploadingCourseId: String?,
    onUploadSyllabus: (DisciplineSummaryCard) -> Unit,
    onBack: () -> Unit,
    onSkipOrContinue: () -> Unit,
    buttonMinHeight: androidx.compose.ui.unit.Dp
) {
    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val accessibleRed = accessibleTextColor(StatusAbsentRed, isDark, surfaceColor)
    val accessibleAmber = accessibleTextColor(StatusCancelledAmber, isDark, surfaceColor)
    val accessibleGreen = accessibleTextColor(StatusAttendingGreen, isDark, surfaceColor)
    val accessibleMathBlue = accessibleTextColor(DepartmentMathBlue, isDark, surfaceColor)

    if (disciplines.isEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CampusRadius.CardShape,
            color = MaterialTheme.colorScheme.surface,
            border = campusCardBorder(),
            shadowElevation = campusCardElevation()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(CampusSpacing.Xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = campusAccentTextColor(),
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = "Sem disciplinas importadas ainda",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Como você optou pelo modo manual, poderá adicionar suas disciplinas na aba Disciplinas — com campo de professor em branco para preenchimento livre ou envio do Plano de Ensino (PDF) depois.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            disciplines.forEach { course ->
                val detail = disciplineDetailsById[course.courseId]
                val report = syllabusReports[course.courseId]
                val isUploading = uploadingCourseId == course.courseId
                val professorName = detail?.professor?.trim().orEmpty()
                val shortLoc = detail?.shortLocation?.trim().orEmpty()
                val isEad = shortLoc.contains("EAD", ignoreCase = true) ||
                    detail?.buildingAndRoom?.contains("EAD", ignoreCase = true) == true

                val (statusLabel, statusBgColor, statusTextColor) = when {
                    report == null -> Triple(
                        "Opcional · Pendente",
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    !report.matchedCourse -> Triple(
                        "PDF de outra disciplina",
                        StatusAbsentRed,
                        accessibleRed
                    )
                    report.warningMessage != null -> Triple(
                        "Aviso parcial",
                        StatusCancelledAmber,
                        accessibleAmber
                    )
                    else -> Triple(
                        "Plano completo importado",
                        StatusAttendingGreen,
                        accessibleGreen
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = when {
                        report == null -> campusCardBorder()
                        !report.matchedCourse -> BorderStroke(1.dp, StatusAbsentRed.copy(alpha = 0.50f))
                        report.warningMessage != null -> BorderStroke(1.dp, StatusCancelledAmber.copy(alpha = 0.55f))
                        else -> BorderStroke(1.dp, StatusAttendingGreen.copy(alpha = 0.50f))
                    },
                    shadowElevation = campusCardElevation()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(CampusSpacing.Lg),
                        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(44.dp)
                                    .clip(CampusRadius.ChipShape)
                                    .background(parseHexColor(course.colorHex))
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val metaLine = buildString {
                                    if (course.code.isNotBlank()) append(course.code)
                                    if (isEad) {
                                        if (isNotEmpty()) append(" · ")
                                        append("EAD")
                                    }
                                }
                                if (metaLine.isNotBlank()) {
                                    Text(
                                        text = metaLine,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isEad) accessibleMathBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Text(
                                    text = course.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Text(
                                    text = if (professorName.isNotBlank()) {
                                        "Docente: $professorName"
                                    } else {
                                        "Professor em branco (preencha ou envie plano)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(statusBgColor)
                                )
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = statusTextColor
                                )
                            }

                            OutlinedButton(
                                onClick = { onUploadSyllabus(course) },
                                enabled = uploadingCourseId == null,
                                shape = CampusRadius.ControlShape,
                                border = campusCardBorder()
                            ) {
                                if (isUploading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Lendo...",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.UploadFile,
                                        contentDescription = null,
                                        tint = campusAccentTextColor(),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Enviar Plano (PDF)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        if (report != null) {
                            SyllabusImportFeedbackBanner(report = report)
                        }
                    }
                }
            }
        }
    }

    // Ações de rodapé da Tela 2
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                enabled = uploadingCourseId == null,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = buttonMinHeight),
                shape = CampusRadius.ControlShape,
                border = campusCardBorder()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Voltar",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = onSkipOrContinue,
                enabled = uploadingCourseId == null,
                modifier = Modifier
                    .weight(1.3f)
                    .defaultMinSize(minHeight = buttonMinHeight),
                shape = CampusRadius.ControlShape
            ) {
                Text(
                    text = "Continuar",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        TextButton(
            onClick = onSkipOrContinue,
            enabled = uploadingCourseId == null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Pular esta etapa",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
@Composable
private fun SyllabusImportFeedbackBanner(
    report: SyllabusImportReport
) {
    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val accessibleRed = accessibleTextColor(StatusAbsentRed, isDark, surfaceColor)
    val accessibleAmber = accessibleTextColor(StatusCancelledAmber, isDark, surfaceColor)
    val accessibleGreen = accessibleTextColor(StatusAttendingGreen, isDark, surfaceColor)

    when {
        !report.matchedCourse -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = StatusAbsentRed.copy(alpha = if (isDark) 0.18f else 0.12f),
                border = BorderStroke(1.dp, accessibleRed.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CampusSpacing.Md, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = accessibleRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = report.errorMessage?.takeIf { it.isNotBlank() }
                            ?: "Este plano de ensino não parece pertencer a esta disciplina. Confira o PDF enviado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = accessibleRed
                    )
                }
            }
        }

        report.warningMessage != null -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = StatusCancelledAmber.copy(alpha = if (isDark) 0.18f else 0.14f),
                border = BorderStroke(1.dp, accessibleAmber.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CampusSpacing.Md, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = accessibleAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (report.extractedProfessor.isNotBlank()) {
                            Text(
                                text = "Docente identificado: ${report.extractedProfessor}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accessibleAmber
                            )
                        }
                        Text(
                            text = report.warningMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        else -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = StatusAttendingGreen.copy(alpha = if (isDark) 0.18f else 0.12f),
                border = BorderStroke(1.dp, accessibleGreen.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CampusSpacing.Md, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = accessibleGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    val details = buildString {
                        if (report.extractedProfessor.isNotBlank()) {
                            append("Docente: ${report.extractedProfessor} · ")
                        }
                        append(
                            if (report.importedCount == 1) {
                                "1 avaliação importada"
                            } else {
                                "${report.importedCount} avaliações importadas"
                            }
                        )
                    }
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accessibleGreen
                    )
                }
            }
        }
    }
}
