package br.ufop.campus.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.ffi.AcademicCreReport
import br.ufop.campus.core.ffi.AcademicProfileSummary
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.TranscriptCourseEntry
import br.ufop.campus.core.ffi.normalizeUfopPortugueseText
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.parseHexColor
import br.ufop.campus.ui.theme.semanticAbsenceRiskColor
import br.ufop.campus.ui.theme.semanticAbsenceRiskLabel
import br.ufop.campus.ui.theme.semanticAbsenceRiskLevel
import br.ufop.campus.ui.theme.tabularNums

@Composable
internal fun ProfileMetricsAndCreTab(
    profileSummary: AcademicProfileSummary,
    currentDisciplines: List<DisciplineSummaryCard>,
    creReport: AcademicCreReport,
    isImportingTranscript: Boolean,
    transcriptFeedbackMessage: String?,
    transcriptFeedbackIsError: Boolean,
    onImportTranscriptPdf: () -> Unit,
    onOpenCurriculumMatrix: () -> Unit,
    onSelectTranscriptEntry: (TranscriptCourseEntry) -> Unit
) {
    val expandedSemesters = remember { mutableStateMapOf<String, Boolean>() }
    val defaultExpandedSemesters = remember(creReport.semesters, profileSummary.semester) {
        buildSet {
            creReport.semesters.firstOrNull()?.semester?.let { add(it) }
            creReport.semesters
                .firstOrNull { it.semester == profileSummary.semester || it.inProgressCount > 0 }
                ?.semester
                ?.let { add(it) }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Lg)
    ) {
        // 1. Faltas do Semestre Atual
        CurrentSemesterAbsencesCard(
            profileSummary = profileSummary,
            currentDisciplines = currentDisciplines
        )

        // 2. Hero Card CRE & Histórico Escolar
        CreHeroAndImportCard(
            creReport = creReport,
            isImportingTranscript = isImportingTranscript,
            transcriptFeedbackMessage = transcriptFeedbackMessage,
            transcriptFeedbackIsError = transcriptFeedbackIsError,
            onImportTranscriptPdf = onImportTranscriptPdf,
            onOpenCurriculumMatrix = onOpenCurriculumMatrix
        )

        // 3. Lista por Semestre + Simulador/Editor de Notas & Faltas
        if (creReport.semesters.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CampusRadius.CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = campusCardBorder(),
                shadowElevation = campusCardElevation(1.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    Text(
                        text = "Nenhum histórico semestral carregado",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Importe seu Histórico Escolar (PDF) acima para visualizar todos os semestres cursados, professores e simular notas do período atual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            creReport.semesters.forEach { semesterSummary ->
                val isExpanded = expandedSemesters[semesterSummary.semester]
                    ?: (semesterSummary.semester in defaultExpandedSemesters)
                SemesterCreCard(
                    summary = semesterSummary,
                    isExpanded = isExpanded,
                    onToggleExpand = {
                        expandedSemesters[semesterSummary.semester] = !isExpanded
                    },
                    onSelectCourse = onSelectTranscriptEntry
                )
            }
        }

        // 4. Nota discreta no rodapé sobre aulas canceladas
        CancelledClassesFooterNote(totalCancelled = profileSummary.totalCancelledClasses)
    }
}
@Composable
private fun CurrentSemesterAbsencesCard(
    profileSummary: AcademicProfileSummary,
    currentDisciplines: List<DisciplineSummaryCard>
) {
    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val absenceRatio = remember(profileSummary.totalAbsences, profileSummary.totalMaxAbsences) {
        (profileSummary.totalAbsences.toFloat() /
            profileSummary.totalMaxAbsences.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    }
    val normalizedDisciplineNames = remember(currentDisciplines) {
        currentDisciplines.associate { it.courseId to normalizeUfopPortugueseText(it.name) }
    }
    val coursesInAttention = remember(currentDisciplines) {
        currentDisciplines.count { semanticAbsenceRiskLevel(it.currentAbsences, it.maxAbsences) == 1 }
    }
    val hasCourseAtRisk = profileSummary.coursesAtRisk > 0
    val overallBarColor = if (hasCourseAtRisk) {
        semanticAbsenceRiskColor(1, 1, isDark)
    } else if (coursesInAttention > 0) {
        if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber
    } else {
        semanticAbsenceRiskColor(profileSummary.totalAbsences, profileSummary.totalMaxAbsences, isDark)
    }
    val riskRedText = accessibleTextColor(StatusAbsentRed, isDark, surfaceColor)
    val amberWarningBase = if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber
    val amberWarningText = accessibleTextColor(amberWarningBase, isDark, surfaceColor)
    val safeGreenText = accessibleTextColor(StatusAttendingGreen, isDark, surfaceColor)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = surfaceColor,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Faltas do Semestre Atual · ${profileSummary.semester}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )

            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFeatureSettings = "tnum"
                        )
                    ) {
                        append("${profileSummary.totalAbsences}")
                    }
                    withStyle(
                        SpanStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFeatureSettings = "tnum"
                        )
                    ) {
                        append(" / ${profileSummary.totalMaxAbsences}")
                    }
                    withStyle(
                        SpanStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        append(" faltas no semestre")
                    }
                }
            )

            LinearProgressIndicator(
                progress = { absenceRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CampusRadius.ChipShape),
                color = overallBarColor,
                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatSummaryBox(
                    value = "${profileSummary.totalCourses}",
                    label = "Disciplinas",
                    modifier = Modifier.weight(1f)
                )
                StatSummaryBox(
                    value = "${profileSummary.pendingAssessments}",
                    label = "Prazos pendentes",
                    modifier = Modifier.weight(1f)
                )
                StatSummaryBox(
                    value = "${profileSummary.completedAssessments}",
                    label = "Prazos concluídos",
                    modifier = Modifier.weight(1f)
                )
            }

            if (hasCourseAtRisk) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.ControlShape,
                    color = StatusAbsentRed.copy(alpha = if (isDark) 0.18f else 0.10f),
                    border = campusCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = riskRedText,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Alerta de risco: ${profileSummary.coursesAtRisk} disciplina(s) atingiu(ram) >= 75% do limite máximo de faltas.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = riskRedText
                        )
                    }
                }
            } else if (coursesInAttention > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.ControlShape,
                    color = amberWarningBase.copy(alpha = if (isDark) 0.18f else 0.12f),
                    border = campusCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = amberWarningText,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Atenção: $coursesInAttention disciplina(s) atingiu(ram) >= 50% do limite máximo de faltas.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = amberWarningText
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.ControlShape,
                    color = StatusAttendingGreen.copy(alpha = if (isDark) 0.16f else 0.10f)
                ) {
                    Text(
                        text = "Frequência controlada: nenhuma disciplina está na faixa crítica (>= 50% do limite).",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = safeGreenText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            if (currentDisciplines.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Progresso por disciplina",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    currentDisciplines.forEach { discipline ->
                        val ratio = if (discipline.maxAbsences > 0) {
                            (discipline.currentAbsences.toFloat() / discipline.maxAbsences.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val riskLevel = semanticAbsenceRiskLevel(discipline.currentAbsences, discipline.maxAbsences)
                        val riskColor = semanticAbsenceRiskColor(
                            discipline.currentAbsences,
                            discipline.maxAbsences,
                            isDark
                        )
                        val riskLabel = semanticAbsenceRiskLabel(discipline.currentAbsences, discipline.maxAbsences)
                        val deptColor = parseHexColor(discipline.colorHex)
                        val deptBadgeTextColor = accessibleTextColor(deptColor, isDark, surfaceColor)

                        Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (discipline.code.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = deptColor.copy(alpha = if (isDark) 0.22f else 0.14f)
                                        ) {
                                            Text(
                                                text = discipline.code,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = deptBadgeTextColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = normalizedDisciplineNames[discipline.courseId] ?: discipline.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (riskLevel >= 1) {
                                        Surface(
                                            shape = CampusRadius.ChipShape,
                                            color = riskColor.copy(alpha = 0.16f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.WarningAmber,
                                                    contentDescription = null,
                                                    tint = riskColor,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = riskLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = riskColor
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${discipline.currentAbsences}/${discipline.maxAbsences}",
                                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                                        fontWeight = FontWeight.Bold,
                                        color = if (riskLevel >= 1) riskColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CampusRadius.ChipShape),
                                color = riskColor,
                                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CancelledClassesFooterNote(totalCancelled: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = CampusSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            val cancelledLabel = if (totalCancelled == 1) {
                "1 aula cancelada neste semestre · aulas canceladas não somam faltas."
            } else {
                "$totalCancelled aulas canceladas neste semestre · aulas canceladas não somam faltas."
            }
            Text(
                text = cancelledLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
