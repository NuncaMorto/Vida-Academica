package br.ufop.campus.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.ufop.campus.core.ffi.AcademicCreReport
import br.ufop.campus.core.ffi.AcademicProfileSummary
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.SemesterCreSummary
import br.ufop.campus.core.ffi.TranscriptCourseEntry
import br.ufop.campus.ui.designsystem.CampusAccordionChevronCapsule
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.semanticAbsenceRiskLevel
import br.ufop.campus.ui.theme.tabularNums
import java.util.Locale

internal fun isMatchingActiveSemester(
    summarySemester: String,
    activeSemesterDisplay: String
): Boolean {
    val normalizedSummary = summarySemester.trim().replace('.', '/')
    val normalizedActive = activeSemesterDisplay.trim().replace('.', '/')
    return normalizedSummary.isNotEmpty() && normalizedSummary == normalizedActive
}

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
    val a11y = LocalCampusAccessibility.current.settings
    val effectiveFontScale = maxOf(a11y.fontScaleMultiplier, LocalDensity.current.fontScale)
    val isLargeFont = effectiveFontScale >= 1.25f
    val isCreHidden by CampusRepositoryHolder.crePrivacyHidden.collectAsStateWithLifecycle()
    val semesterDisplay = remember(profileSummary.semester) {
        profileSummary.semester.replace('/', '.')
    }
    val coursesInAttention = remember(currentDisciplines) {
        currentDisciplines.count { semanticAbsenceRiskLevel(it.currentAbsences, it.maxAbsences) == 1 }
    }
    val riskStatusLabel = remember(profileSummary.coursesAtRisk, coursesInAttention) {
        when {
            profileSummary.coursesAtRisk > 0 -> "Crítica"
            coursesInAttention > 0 -> "Atenção"
            else -> "Controlada"
        }
    }
    val totalDeadlines = profileSummary.pendingAssessments + profileSummary.completedAssessments

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
    ) {
        // 1. Hero Card CRE + Sparkline (Figma 26:2)
        CreHeroAndImportCard(
            creReport = creReport,
            transcriptFeedbackMessage = transcriptFeedbackMessage,
            transcriptFeedbackIsError = transcriptFeedbackIsError
        )

        // 2. Faixa 3-colunas (Faltas | Disciplinas | Prazos) com separadores verticais estruturais (Opção A)
        val deadlinesCaption = if (profileSummary.completedAssessments == 1) {
            "1 concluído"
        } else {
            "${profileSummary.completedAssessments} concluídos"
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CampusRadius.CardShape,
            color = MaterialTheme.colorScheme.surface,
            border = campusCardBorder(),
            shadowElevation = campusCardElevation(1.dp)
        ) {
            if (isLargeFont) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricsKpiCompactRowItem(
                        label = "Faltas",
                        value = "${profileSummary.totalAbsences}/${profileSummary.totalMaxAbsences}",
                        caption = riskStatusLabel
                    )
                    MetricsKpiCompactRowItem(
                        label = "Disciplinas",
                        value = "${profileSummary.totalCourses}",
                        caption = "em $semesterDisplay"
                    )
                    MetricsKpiCompactRowItem(
                        label = "Prazos",
                        value = "$totalDeadlines",
                        caption = deadlinesCaption
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MetricsKpiStripColumn(
                        label = "Faltas",
                        value = "${profileSummary.totalAbsences}/${profileSummary.totalMaxAbsences}",
                        caption = riskStatusLabel,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    VerticalDivider(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(vertical = 4.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                    MetricsKpiStripColumn(
                        label = "Disciplinas",
                        value = "${profileSummary.totalCourses}",
                        caption = "em $semesterDisplay",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    VerticalDivider(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(vertical = 4.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                    MetricsKpiStripColumn(
                        label = "Prazos",
                        value = "$totalDeadlines",
                        caption = deadlinesCaption,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        // 2.1 Resumo compacto de risco de faltas do semestre atual
        MetricsAbsenceRiskSummaryBanner(
            coursesAtRisk = profileSummary.coursesAtRisk,
            coursesInAttention = coursesInAttention
        )

        // 3. HISTÓRICO POR SEMESTRE agrupado num único card com divisórias (Figma 26:2)
        Text(
            text = "HISTÓRICO POR SEMESTRE",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .semantics { heading() }
        )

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
                        text = "Importe seu Histórico Escolar (PDF) abaixo para visualizar todos os semestres cursados e simular notas do período atual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            CampusGroupedList(items = creReport.semesters) { _, semesterSummary ->
                val isCurrent = isMatchingActiveSemester(semesterSummary.semester, semesterDisplay)
                val isExpanded = expandedSemesters[semesterSummary.semester] ?: isCurrent
                GroupedSemesterHistoryRow(
                    summary = semesterSummary,
                    isCurrent = isCurrent,
                    currentAbsencesText = if (isCurrent) {
                        "${profileSummary.totalAbsences}/${profileSummary.totalMaxAbsences} faltas"
                    } else {
                        null
                    },
                    isCreHidden = isCreHidden,
                    isExpanded = isExpanded,
                    onToggleExpand = {
                        expandedSemesters[semesterSummary.semester] = !isExpanded
                    },
                    onSelectCourse = onSelectTranscriptEntry
                )
            }
        }

        // 4. Ações compactas no rodapé (Importar Histórico PDF & Matriz Curricular)
        MetricsCreFooterActionsCard(
            activeSemester = semesterDisplay,
            isImportingTranscript = isImportingTranscript,
            onImportTranscriptPdf = onImportTranscriptPdf,
            onOpenCurriculumMatrix = onOpenCurriculumMatrix
        )

        // 6. Nota discreta no rodapé sobre aulas canceladas
        CancelledClassesFooterNote(totalCancelled = profileSummary.totalCancelledClasses)
    }
}

@Composable
private fun MetricsKpiStripColumn(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabularNums(),
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MetricsKpiCompactRowItem(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabularNums(),
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MetricsAbsenceRiskSummaryBanner(
    coursesAtRisk: Int,
    coursesInAttention: Int
) {
    if (coursesAtRisk <= 0 && coursesInAttention <= 0) return

    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val riskRedText = accessibleTextColor(StatusAbsentRed, isDark, surfaceColor)
    val amberWarningBase = if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber
    val amberWarningText = accessibleTextColor(amberWarningBase, isDark, surfaceColor)

    when {
        coursesAtRisk > 0 -> {
            val riskText = if (coursesAtRisk == 1) {
                "Alerta de risco: 1 disciplina atingiu 75% ou mais do limite máximo de faltas."
            } else {
                "Alerta de risco: $coursesAtRisk disciplinas atingiram 75% ou mais do limite máximo de faltas."
            }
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
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = riskText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = riskRedText
                    )
                }
            }
        }
        coursesInAttention > 0 -> {
            val attentionText = if (coursesInAttention == 1) {
                "Atenção: 1 disciplina atingiu 50% ou mais do limite máximo de faltas."
            } else {
                "Atenção: $coursesInAttention disciplinas atingiram 50% ou mais do limite máximo de faltas."
            }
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
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = attentionText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = amberWarningText
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupedSemesterHistoryRow(
    summary: SemesterCreSummary,
    isCurrent: Boolean,
    currentAbsencesText: String?,
    isCreHidden: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectCourse: (TranscriptCourseEntry) -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val minTouchTarget = campusMinTouchTarget()
    val accessibleAccent = accessibleTextColor(MaterialTheme.colorScheme.primary, isDark, MaterialTheme.colorScheme.surface)
    val semLabel = summary.semester.replace('/', '.')
    val isAllInProgressWithoutGrades = remember(summary.courses) {
        summary.courses.isNotEmpty() &&
            summary.courses.all { it.status.equals("CS", ignoreCase = true) && it.grade == null }
    }
    val summaryText = if (isCurrent && summary.inProgressCount > 0 && currentAbsencesText != null) {
        "Em curso · ${summary.courses.size} disciplinas · $currentAbsencesText"
    } else if (summary.inProgressCount > 0 && isAllInProgressWithoutGrades) {
        "Em curso · ${summary.courses.size} disciplinas · ${summary.totalWorkloadHours}h"
    } else {
        "${summary.approvedCount} aprovadas · ${summary.totalWorkloadHours}h concluídas"
    }
    val scoreText = when {
        isCreHidden -> "••"
        isAllInProgressWithoutGrades -> "—"
        else -> String.format(Locale.forLanguageTag("pt-BR"), "%.2f", summary.cre)
    }

    val rowInteraction = remember { MutableInteractionSource() }
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minTouchTarget)
                .clickable(
                    interactionSource = rowInteraction,
                    indication = null,
                    onClick = onToggleExpand
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accessibleAccent)
                    )
                }
                Text(
                    text = semLabel,
                    style = MaterialTheme.typography.titleSmall.tabularNums(),
                    fontWeight = FontWeight.Bold,
                    color = if (isCurrent) accessibleAccent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isCurrent) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Text(
                text = scoreText,
                style = MaterialTheme.typography.titleSmall.tabularNums(),
                fontWeight = FontWeight.ExtraBold,
                color = if (isCurrent) accessibleAccent else MaterialTheme.colorScheme.onSurface
            )

            CampusAccordionChevronCapsule(
                expanded = isExpanded,
                interactionSource = rowInteraction,
                reduceMotion = reduceMotion
            )
        }

        CampusAnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
            ) {
                if (isAllInProgressWithoutGrades) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Sem notas lançadas ainda",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { summary.courses.firstOrNull()?.let(onSelectCourse) },
                            modifier = Modifier.heightIn(min = minTouchTarget),
                            shape = CampusRadius.ControlShape
                        ) {
                            Text(
                                text = "Simular notas",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Toque em uma disciplina para editar ou simular nota e faltas",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                summary.courses.forEach { entry ->
                    TranscriptCourseRow(
                        entry = entry,
                        isCreHidden = isCreHidden,
                        onClick = { onSelectCourse(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CancelledClassesFooterNote(totalCancelled: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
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
