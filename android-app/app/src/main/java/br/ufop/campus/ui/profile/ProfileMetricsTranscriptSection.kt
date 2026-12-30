package br.ufop.campus.ui.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import kotlinx.coroutines.delay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AcademicCreReport
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.SemesterCreSummary
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums
import java.util.Locale

internal enum class CreDeltaDirection {
    POSITIVE,
    NEUTRAL,
    NEGATIVE
}

internal data class CreDeltaSummary(
    val label: String,
    val diff: Double,
    val direction: CreDeltaDirection
)

internal fun computeCreDeltaSummary(gradedSemesters: List<SemesterCreSummary>): CreDeltaSummary? {
    if (gradedSemesters.size < 2) return null
    val prev = gradedSemesters[gradedSemesters.lastIndex - 1]
    val curr = gradedSemesters.last()
    val diff = curr.cre - prev.cre
    val direction = when {
        diff > 0.0 -> CreDeltaDirection.POSITIVE
        diff < 0.0 -> CreDeltaDirection.NEGATIVE
        else -> CreDeltaDirection.NEUTRAL
    }
    val formattedDiff = String.format(Locale.forLanguageTag("pt-BR"), "%.2f", kotlin.math.abs(diff))
    val signedDiff = when (direction) {
        CreDeltaDirection.POSITIVE -> "+$formattedDiff"
        CreDeltaDirection.NEGATIVE -> "-$formattedDiff"
        CreDeltaDirection.NEUTRAL -> formattedDiff
    }
    return CreDeltaSummary(
        label = "$signedDiff vs. ${prev.semester.replace('/', '.')}",
        diff = diff,
        direction = direction
    )
}

internal fun buildSparklineContentDescription(gradedSemesters: List<SemesterCreSummary>): String {
    if (gradedSemesters.isEmpty()) return "Sem histórico de CRE disponível"
    val locale = Locale.forLanguageTag("pt-BR")
    val pointsSummary = gradedSemesters.joinToString(separator = "; ") { sem ->
        "${sem.semester.replace('/', '.')} com CRE ${String.format(locale, "%.2f", sem.cre)}"
    }
    return "Gráfico de evolução do CRE nos últimos ${gradedSemesters.size} semestres: $pointsSummary"
}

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
        val approvedLabel = if (creReport.totalApproved == 1) "1 aprovada" else "${creReport.totalApproved} aprovadas"
        val failedLabel = if (creReport.totalFailedByGrade == 1) "1 reprovada" else "${creReport.totalFailedByGrade} reprovadas"
        "$approvedLabel · $failedLabel"
    }
    var showCreFormulaDialog by remember { mutableStateOf(false) }
    var showTransientSuccessToast by remember(transcriptFeedbackMessage, transcriptFeedbackIsError) {
        mutableStateOf(transcriptFeedbackMessage != null && !transcriptFeedbackIsError)
    }
    LaunchedEffect(transcriptFeedbackMessage, transcriptFeedbackIsError) {
        if (transcriptFeedbackMessage != null && !transcriptFeedbackIsError) {
            showTransientSuccessToast = true
            delay(3500L)
            showTransientSuccessToast = false
        } else {
            showTransientSuccessToast = false
        }
    }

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
    val deltaSummary = remember(gradedSemesters) {
        computeCreDeltaSummary(gradedSemesters)
    }
    val greenText = accessibleTextColor(StatusAttendingGreen, isDark, surfaceColor)
    val redText = accessibleTextColor(StatusAbsentRed, isDark, surfaceColor)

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
            // Linha 1: Título + ação limpa Cálculo + delta sem pílula (Opção A)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Coeficiente (CRE)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CampusRadius.ControlShape)
                            .clickable(
                                onClickLabel = "Ver fórmula do cálculo do CRE",
                                onClick = { showCreFormulaDialog = true }
                            )
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "Ver fórmula do cálculo do CRE",
                            tint = accessibleAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Cálculo",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accessibleAccent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                if (deltaSummary != null && !isCreHidden) {
                    Spacer(modifier = Modifier.width(6.dp))
                    val deltaFg = when (deltaSummary.direction) {
                        CreDeltaDirection.POSITIVE -> greenText
                        CreDeltaDirection.NEGATIVE -> redText
                        CreDeltaDirection.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = deltaSummary.label,
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        fontWeight = FontWeight.SemiBold,
                        color = deltaFg,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Linha 2: CRE grande em destaque + olhinho de privacidade (Figma 26:2)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedContent(
                    targetState = isCreHidden,
                    transitionSpec = { CampusMotion.numericCrossfadeTransform(a11y.reduceMotion) },
                    label = "MetricsCrePrivacyToggle"
                ) { hidden ->
                    if (hidden) {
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
                            AnimatedContent(
                                targetState = isCreHidden,
                                transitionSpec = { CampusMotion.iconPopTransform(a11y.reduceMotion) },
                                label = "MetricsCreEyeIcon"
                            ) { hidden ->
                                Icon(
                                    imageVector = if (hidden) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = if (hidden) "Exibir CRE" else "Ocultar CRE",
                                    tint = accessibleAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Linha 3: Sparkline minimalista (Rodada 3 · Opção A): coeficientes acima das bolinhas + apenas semestres abaixo
            CampusAnimatedVisibility(visible = gradedSemesters.isNotEmpty() && !isCreHidden) {
                val sparklineColor = accessibleAccent
                val onSurfaceColor = MaterialTheme.colorScheme.onSurface
                val sparklineDescription = remember(gradedSemesters) {
                    buildSparklineContentDescription(gradedSemesters)
                }
                val minVal = remember(gradedSemesters) {
                    (gradedSemesters.minOf { it.cre } - 0.5).coerceAtLeast(0.0)
                }
                val maxVal = remember(gradedSemesters) {
                    (gradedSemesters.maxOf { it.cre } + 0.4).coerceAtMost(10.0)
                }
                val valueSpan = (maxVal - minVal).coerceAtLeast(0.8)
                val sparklineReveal = remember(gradedSemesters, a11y.reduceMotion) {
                    Animatable(if (a11y.reduceMotion) 1f else 0f)
                }
                LaunchedEffect(gradedSemesters, a11y.reduceMotion) {
                    if (a11y.reduceMotion) {
                        sparklineReveal.snapTo(1f)
                    } else {
                        sparklineReveal.snapTo(0f)
                        sparklineReveal.animateTo(1f, CampusMotion.dataRevealTween(false))
                    }
                }
                val textMeasurer = rememberTextMeasurer()
                val ptBrLocale = remember { Locale.forLanguageTag("pt-BR") }
                val baseLabelStyle = MaterialTheme.typography.labelSmall.tabularNums()
                val latestLabelStyle = baseLabelStyle.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = sparklineColor
                )
                val regularLabelStyle = baseLabelStyle.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = onSurfaceColor
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                            .semantics { contentDescription = sparklineDescription }
                    ) {
                        val count = gradedSemesters.size
                        val padTop = 26.dp.toPx()
                        val padBottom = 10.dp.toPx()
                        val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                        val progress = sparklineReveal.value.coerceIn(0f, 1f)
                        val points = gradedSemesters.mapIndexed { idx, sem ->
                            val x = ((idx + 0.5f) / count.toFloat()) * size.width
                            val normY = ((sem.cre - minVal) / valueSpan).toFloat().coerceIn(0f, 1f)
                            val y = size.height - padBottom - normY * usableH
                            Offset(x, y)
                        }
                        if (points.size >= 2 && progress > 0.001f) {
                            val fullPath = Path().apply {
                                moveTo(points[0].x, points[0].y)
                                for (i in 1..points.lastIndex) {
                                    lineTo(points[i].x, points[i].y)
                                }
                            }
                            val strokeStyle = Stroke(
                                width = 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                            if (progress >= 0.999f) {
                                drawPath(path = fullPath, color = sparklineColor, style = strokeStyle)
                            } else {
                                val measure = PathMeasure().apply { setPath(fullPath, false) }
                                val partialPath = Path()
                                measure.getSegment(0f, measure.length * progress, partialPath, true)
                                drawPath(path = partialPath, color = sparklineColor, style = strokeStyle)
                            }
                        }
                        points.forEachIndexed { idx, pt ->
                            val threshold = if (points.size <= 1) 0f else idx.toFloat() / points.lastIndex.toFloat()
                            val dotScale = ((progress - threshold * 0.78f) / 0.22f).coerceIn(0f, 1f)
                            if (dotScale > 0.01f) {
                                val isLatest = idx == points.lastIndex
                                val dotRadius = (if (isLatest) 4.5.dp.toPx() else 3.5.dp.toPx()) * dotScale
                                if (isLatest) {
                                    drawCircle(
                                        color = sparklineColor.copy(alpha = 0.22f * dotScale),
                                        radius = 7.dp.toPx() * dotScale,
                                        center = pt
                                    )
                                }
                                drawCircle(
                                    color = sparklineColor,
                                    radius = dotRadius,
                                    center = pt
                                )
                                val coeffText = String.format(ptBrLocale, "%.2f", gradedSemesters[idx].cre)
                                val baseStyle = if (isLatest) latestLabelStyle else regularLabelStyle
                                val layout = textMeasurer.measure(
                                    text = coeffText,
                                    style = baseStyle.copy(color = baseStyle.color.copy(alpha = dotScale))
                                )
                                val textX = (pt.x - layout.size.width / 2f)
                                    .coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f))
                                val textY = (pt.y - dotRadius - layout.size.height - 6.dp.toPx())
                                    .coerceAtLeast(0f)
                                drawText(
                                    textLayoutResult = layout,
                                    topLeft = Offset(textX, textY)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        gradedSemesters.forEachIndexed { idx, sem ->
                            val isLatest = idx == gradedSemesters.lastIndex
                            Text(
                                text = sem.semester.replace('/', '.'),
                                style = MaterialTheme.typography.labelSmall.tabularNums(),
                                fontWeight = if (isLatest) FontWeight.Bold else FontWeight.Normal,
                                color = if (isLatest) accessibleAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Linha 4: Carga Horária Integralizada (preenche suavemente de 0 -> valor ao abrir)
            val animatedCompletionRatio = br.ufop.campus.ui.designsystem.rememberFillOnEnterProgress(
                target = completionRatio,
                reduceMotion = a11y.reduceMotion,
                key = creReport.totalRequiredHours
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Carga horária integralizada",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = hoursSummaryText,
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedCompletionRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CampusRadius.ChipShape),
                    color = accessibleAccent,
                    trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
                Text(
                    text = approvalCountsText,
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (transcriptFeedbackMessage != null && transcriptFeedbackIsError) {
                StatusFeedbackBanner(
                    message = transcriptFeedbackMessage,
                    isError = true
                )
            } else {
                AnimatedVisibility(
                    visible = showTransientSuccessToast && !transcriptFeedbackMessage.isNullOrBlank(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CampusRadius.ChipShape,
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = transcriptFeedbackMessage.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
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
                    shape = CampusRadius.ControlShape
                ) {
                    Text("Entendi")
                }
            }
        )
    }
}
@Composable
internal fun MetricsCreFooterActionsCard(
    activeSemester: String,
    isImportingTranscript: Boolean,
    onImportTranscriptPdf: () -> Unit,
    onOpenCurriculumMatrix: () -> Unit
) {
    val minTouchTarget = campusMinTouchTarget()
    val semesterLabel = remember(activeSemester) { activeSemester.replace('/', '.') }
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
                    text = "Abrir Matriz Curricular ($semesterLabel)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
