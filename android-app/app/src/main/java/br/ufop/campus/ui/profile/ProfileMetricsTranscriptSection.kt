package br.ufop.campus.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.ffi.AcademicCreReport
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.SemesterCreSummary
import br.ufop.campus.core.ffi.TranscriptCourseEntry
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.DepartmentMathBlue
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums

@Composable
internal fun CreHeroAndImportCard(
    creReport: AcademicCreReport,
    transcriptFeedbackMessage: String?,
    transcriptFeedbackIsError: Boolean
) {
    val context = LocalContext.current
    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val a11y = LocalCampusAccessibility.current.settings
    val minTouchTarget = campusMinTouchTarget()
    val accessibleAccent = accessibleTextColor(MaterialTheme.colorScheme.primary, isDark, surfaceColor)
    LaunchedEffect(context) {
        CampusRepositoryHolder.loadCrePrivacyHidden(context)
    }
    val isCreHidden by CampusRepositoryHolder.crePrivacyHidden.collectAsStateWithLifecycle()
    val completionRatio = remember(creReport.completedHours, creReport.totalRequiredHours) {
        val requiredHours = creReport.totalRequiredHours.coerceAtLeast(1)
        (creReport.completedHours.toFloat() / requiredHours.toFloat()).coerceIn(0f, 1f)
    }
    val formattedOverallCre = remember(creReport.overallCre) {
        formatScore(creReport.overallCre, 2)
    }
    val hoursSummaryText = remember(creReport.completedHours, creReport.totalRequiredHours) {
        "${creReport.completedHours} / ${creReport.totalRequiredHours} h"
    }
    val approvalCountsText = remember(creReport.totalApproved, creReport.totalFailedByGrade) {
        "${creReport.totalApproved} aprovadas · ${creReport.totalFailedByGrade} reprovadas"
    }
    var showCreFormulaDialog by remember { mutableStateOf(false) }

    val hasInProgressOnly = remember(creReport) {
        creReport.overallCre == 0.0 &&
            creReport.semesters.isNotEmpty() &&
            creReport.semesters.all { it.approvedCount == 0 && it.failedCount == 0 && it.inProgressCount > 0 }
    }
    val gradedSemesters = remember(creReport.semesters) {
        creReport.semesters
            .filter { it.approvedCount > 0 || it.failedCount > 0 || it.cre > 0.0 }
            .sortedBy { it.semester }
            .takeLast(4)
    }
    val deltaLabel = remember(gradedSemesters) {
        if (gradedSemesters.size >= 2) {
            val prev = gradedSemesters[gradedSemesters.lastIndex - 1]
            val curr = gradedSemesters.last()
            val diff = curr.cre - prev.cre
            val sign = if (diff >= 0.0) "+" else ""
            "$sign${String.format(java.util.Locale("pt", "BR"), "%.2f", diff)} vs. ${prev.semester.replace('.', '/')}"
        } else {
            null
        }
    }
    val greenText = accessibleTextColor(StatusAttendingGreen, isDark, surfaceColor)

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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Linha 1: Título + pílula (i) Cálculo + badge de delta (Figma 26:2)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Coeficiente de Rendimento",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = { showCreFormulaDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        shape = CampusRadius.ChipShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = 9.dp,
                                vertical = if (a11y.largeTouchTargets) 8.dp else 4.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "Ver fórmula do cálculo do CRE",
                                tint = accessibleAccent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Cálculo",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accessibleAccent,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (deltaLabel != null && !isCreHidden) {
                        Surface(
                            shape = CampusRadius.ChipShape,
                            color = StatusAttendingGreen.copy(alpha = if (isDark) 0.18f else 0.14f)
                        ) {
                            Text(
                                text = deltaLabel,
                                style = MaterialTheme.typography.labelSmall.tabularNums(),
                                fontWeight = FontWeight.Bold,
                                color = greenText,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Linha 2: CRE grande em destaque + olhinho de privacidade (Figma 26:2)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isCreHidden) {
                    Surface(
                        onClick = { CampusRepositoryHolder.setCrePrivacyHidden(context, false) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            repeat(4) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = if (hasInProgressOnly) "Em curso" else formattedOverallCre.replace('.', ','),
                        style = if (hasInProgressOnly) {
                            MaterialTheme.typography.headlineMedium
                        } else {
                            MaterialTheme.typography.displaySmall.tabularNums()
                        },
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(
                            onClickLabel = if (isCreHidden) "Exibir CRE" else "Ocultar CRE"
                        ) {
                            CampusRepositoryHolder.setCrePrivacyHidden(context, !isCreHidden)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.size(34.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isCreHidden) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = if (isCreHidden) "Exibir CRE" else "Ocultar CRE",
                                tint = accessibleAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Linha 3: Sparkline minimalista de evolução semestral (Figma 26:2)
            if (gradedSemesters.isNotEmpty() && !isCreHidden) {
                val sparklineColor = MaterialTheme.colorScheme.primary
                val minVal = remember(gradedSemesters) {
                    (gradedSemesters.minOf { it.cre } - 0.5).coerceAtLeast(0.0)
                }
                val maxVal = remember(gradedSemesters) {
                    (gradedSemesters.maxOf { it.cre } + 0.4).coerceAtMost(10.0)
                }
                val valueSpan = (maxVal - minVal).coerceAtLeast(0.8)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        val count = gradedSemesters.size
                        val padX = 14.dp.toPx()
                        val padY = 8.dp.toPx()
                        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                        val points = gradedSemesters.mapIndexed { idx, sem ->
                            val x = if (count == 1) {
                                size.width / 2f
                            } else {
                                padX + (idx.toFloat() / (count - 1).toFloat()) * usableW
                            }
                            val normY = ((sem.cre - minVal) / valueSpan).toFloat().coerceIn(0f, 1f)
                            val y = size.height - padY - normY * usableH
                            Offset(x, y)
                        }
                        if (points.size >= 2) {
                            for (i in 0 until points.lastIndex) {
                                drawLine(
                                    color = sparklineColor,
                                    start = points[i],
                                    end = points[i + 1],
                                    strokeWidth = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        points.forEach { pt ->
                            drawCircle(
                                color = sparklineColor,
                                radius = 4.dp.toPx(),
                                center = pt
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        gradedSemesters.forEachIndexed { idx, sem ->
                            val isLatest = idx == gradedSemesters.lastIndex
                            Text(
                                text = "${sem.semester.replace('.', '/')} · ${String.format(java.util.Locale("pt", "BR"), "%.2f", sem.cre)}",
                                style = MaterialTheme.typography.labelSmall.tabularNums(),
                                fontWeight = if (isLatest) FontWeight.Bold else FontWeight.Normal,
                                color = if (isLatest) accessibleAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "$hoursSummaryText integralizadas · $approvalCountsText",
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (transcriptFeedbackMessage != null) {
                StatusFeedbackBanner(
                    message = transcriptFeedbackMessage,
                    isError = transcriptFeedbackIsError
                )
            }
        }
    }

    if (showCreFormulaDialog) {
        AlertDialog(
            onDismissRequest = { showCreFormulaDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Functions,
                    contentDescription = null,
                    tint = accessibleAccent
                )
            },
            title = {
                Text(
                    text = "Fórmula do CRE (ref. acadêmica)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "CRE = Σ(Nota × CH) / Σ(CH)",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = CampusSpacing.Md, vertical = CampusSpacing.Md)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Legenda das variáveis:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Nota: nota final obtida em cada disciplina (0,0 a 10,0).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• CH: carga horária em horas-relógio (ex.: 60h relógio = 72h/a de 50 min).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Σ: somatório ponderado de todas as disciplinas cursadas com nota atribuída.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "Simulação instantânea: ao tocar em qualquer disciplina nos semestres abaixo e editar a nota ou faltas, tanto o CRE semestral quanto o CRE acumulado são recalculados automaticamente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showCreFormulaDialog = false },
                    modifier = Modifier.heightIn(min = minTouchTarget),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Text("Entendi")
                }
            }
        )
    }
}
@Composable
internal fun SemesterCreCard(
    summary: SemesterCreSummary,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectCourse: (TranscriptCourseEntry) -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val a11y = LocalCampusAccessibility.current.settings
    val minTouchTarget = campusMinTouchTarget()
    val semesterAccessibleAccent = accessibleTextColor(MaterialTheme.colorScheme.primary, isDark, surfaceColor)
    val semesterStatsLabel = remember(
        summary.courses.size,
        summary.totalWorkloadHours,
        summary.approvedCount,
        summary.failedCount,
        summary.inProgressCount
    ) {
        "${summary.courses.size} disciplinas · ${summary.totalWorkloadHours}h · ${summary.approvedCount} AP · ${summary.failedCount} REP · ${summary.inProgressCount} CS"
    }
    val formattedSemesterCre = remember(summary.cre) {
        formatScore(summary.cre, 2)
    }
    val isAllInProgressWithoutGrades = remember(summary.courses) {
        summary.courses.isNotEmpty() &&
            summary.courses.all { it.status.equals("CS", ignoreCase = true) && it.grade == null }
    }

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
                .padding(CampusSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minTouchTarget)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onToggleExpand)
                    .padding(vertical = CampusSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Semestre ${summary.semester.replace('.', '/')}",
                        style = MaterialTheme.typography.titleMedium.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = semesterStatsLabel,
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    if (isAllInProgressWithoutGrades) {
                        Surface(
                            shape = CampusRadius.ChipShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Em curso",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = CampusSpacing.Xs)
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "COEFICIENTE SEMESTRAL",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formattedSemesterCre,
                                style = MaterialTheme.typography.titleMedium.tabularNums(),
                                fontWeight = FontWeight.ExtraBold,
                                color = semesterAccessibleAccent
                            )
                        }
                    }
                    Icon(
                        imageVector = if (isExpanded) {
                            Icons.Default.KeyboardArrowUp
                        } else {
                            Icons.Default.KeyboardArrowDown
                        },
                        contentDescription = if (isExpanded) "Recolher semestre" else "Expandir semestre",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            CampusAnimatedVisibility(visible = isExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                            FilledTonalButton(
                                onClick = { summary.courses.firstOrNull()?.let(onSelectCourse) },
                                modifier = Modifier.heightIn(min = minTouchTarget),
                                shape = CampusRadius.ChipShape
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
                            onClick = { onSelectCourse(entry) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MetricsCreFooterActionsCard(
    isImportingTranscript: Boolean,
    onImportTranscriptPdf: () -> Unit,
    onOpenCurriculumMatrix: () -> Unit
) {
    val minTouchTarget = campusMinTouchTarget()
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "ATUALIZAR DADOS & CURRÍCULO",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
            Button(
                onClick = onImportTranscriptPdf,
                enabled = !isImportingTranscript,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minTouchTarget),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                shape = CampusRadius.ControlShape
            ) {
                if (isImportingTranscript) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Importando Histórico Escolar...",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Importar Histórico Escolar (PDF)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FilledTonalButton(
                onClick = onOpenCurriculumMatrix,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minTouchTarget),
                shape = CampusRadius.ControlShape
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                Text(
                    text = "Abrir Matriz Curricular (2026/2)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
