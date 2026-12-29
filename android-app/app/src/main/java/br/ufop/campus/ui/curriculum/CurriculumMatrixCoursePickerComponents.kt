package br.ufop.campus.ui.curriculum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.curriculum.UfopCourseCurriculum
import br.ufop.campus.core.curriculum.UfopCourseOfficialLinks
import br.ufop.campus.core.curriculum.UfopLegacyReference
import br.ufop.campus.core.ffi.AcademicCreReport
import br.ufop.campus.ui.designsystem.CampusAccordionChevronCapsule
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.DepartmentMathBlue
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseWorkloadSummaryCard(
    course: UfopCourseCurriculum,
    evaluatedSubjects: List<EvaluatedSubject>,
    isConsultationMode: Boolean,
    isDark: Boolean,
    creReport: AcademicCreReport? = null,
    allowCourseSelection: Boolean = false,
    catalogCourseCount: Int = 0,
    reduceMotion: Boolean = false,
    minTouchTarget: Dp = 48.dp,
    availableVersions: List<UfopCourseCurriculum> = emptyList(),
    selectedCurriculumVersion: String = course.curriculumVersion,
    onSelectVersion: (String) -> Unit = {},
    onOpenCoursePicker: (() -> Unit)? = null
) {
    val approvedCount = evaluatedSubjects.count { it.status == SubjectProgressStatus.APPROVED }
    val inProgressCount = evaluatedSubjects.count { it.status == SubjectProgressStatus.IN_PROGRESS }
    val campusColor = accessibleTextColor(DepartmentMathBlue, isDark)
    val accentText = campusAccentTextColor()
    var isSummaryExpanded by rememberSaveable(course.code) {
        mutableStateOf(false)
    }
    val headerInteractionSource = remember { MutableInteractionSource() }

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
                .padding(horizontal = CampusSpacing.Lg, vertical = CampusSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = minTouchTarget)
                    .semantics(mergeDescendants = true) {
                        stateDescription = if (isSummaryExpanded) "Expandido" else "Recolhido"
                    }
                    .clickable(
                        interactionSource = headerInteractionSource,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = if (isSummaryExpanded) {
                            "Recolher detalhes do curso"
                        } else {
                            "Expandir detalhes do curso"
                        }
                    ) { isSummaryExpanded = !isSummaryExpanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = normalizeCurriculumDisplayName(course.name),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    val summaryLine = buildString {
                        if (course.campus.isNotBlank()) {
                            append(course.campus)
                            append(" · ")
                        }
                        append("${formatHoursPtBr(course.chTotal)}h")
                        if (!isSummaryExpanded && evaluatedSubjects.isNotEmpty() && !isConsultationMode) {
                            append(" · $approvedCount/${evaluatedSubjects.size}")
                        }
                    }
                    Text(
                        text = summaryLine,
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                CampusAccordionChevronCapsule(
                    expanded = isSummaryExpanded,
                    interactionSource = headerInteractionSource,
                    reduceMotion = reduceMotion
                )
            }

            if (allowCourseSelection && onOpenCoursePicker != null) {
                Surface(
                    onClick = onOpenCoursePicker,
                    enabled = catalogCourseCount > 0,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    shape = CampusRadius.ChipShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = accentText,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Trocar curso",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isSummaryExpanded,
                enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
                exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = course.code,
                                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = CampusSpacing.Sm, vertical = 3.dp)
                                )
                            }
                            if (course.degree.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = course.degree,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = CampusSpacing.Sm, vertical = 3.dp)
                                    )
                                }
                            }
                            if (course.campus.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = DepartmentMathBlue.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = course.campus,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = campusColor,
                                        modifier = Modifier.padding(horizontal = CampusSpacing.Sm, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        val visibleStatus = course.status
                            .trim()
                            .takeIf { it.isNotBlank() && !it.equals("Coletada", ignoreCase = true) }
                        val formattedVersion = course.curriculumVersion
                            .takeIf { it.isNotBlank() }
                            ?.let { "Versão ${formatCurriculumVersionLabel(it, course.effectiveFromYear, course.effectiveFromSemester)}" }
                        val versionText = listOfNotNull(
                            formattedVersion,
                            visibleStatus
                        ).joinToString(" · ")
                        if (versionText.isNotEmpty()) {
                            Text(
                                text = versionText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (availableVersions.size > 1) {
                            Column(
                                modifier = Modifier.padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Versão da matriz",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                CurriculumVersionDropdownSelector(
                                    availableVersions = availableVersions,
                                    selectedCurriculumVersion = selectedCurriculumVersion,
                                    minTouchTarget = minTouchTarget,
                                    onSelectVersion = onSelectVersion
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WorkloadPill(label = "Total", hours = course.chTotal, highlighted = true)
                        if (course.chMandatory > 0) WorkloadPill(label = "Obrig.", hours = course.chMandatory)
                        if (course.chOptional > 0) WorkloadPill(label = "Elet./Opt.", hours = course.chOptional)
                        if (course.chElective > 0) WorkloadPill(label = "Facult.", hours = course.chElective)
                        if (course.chExtension > 0) WorkloadPill(label = "Extensão", hours = course.chExtension)
                        if (course.chActivities > 0) WorkloadPill(label = "Ativ.", hours = course.chActivities)
                    }

                    if (evaluatedSubjects.isNotEmpty()) {
                        Text(
                            text = if (isConsultationMode) {
                                "${evaluatedSubjects.size} componentes na matriz de referência · Modo Consulta"
                            } else {
                                "${evaluatedSubjects.size} componentes na matriz · $approvedCount aprovadas · $inProgressCount cursando"
                            },
                            style = MaterialTheme.typography.labelMedium.tabularNums(),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!allowCourseSelection) {
                        Text(
                            text = "Para consultar outro curso do catálogo UFOP, acesse Perfil → Configurações.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkloadPill(
    label: String,
    hours: Int,
    highlighted: Boolean = false
) {
    Surface(
        shape = CampusRadius.ChipShape,
        color = if (highlighted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = campusCardBorder()
    ) {
        Text(
            text = "$label ${formatHoursPtBr(hours)}h",
            style = MaterialTheme.typography.labelSmall.tabularNums(),
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = CampusSpacing.Xs)
        )
    }
}

@Composable
internal fun CurriculumConfirmationBanner(
    message: String,
    isError: Boolean,
    isDark: Boolean,
    minTouchTarget: Dp,
    onDismiss: () -> Unit
) {
    val rawColor = if (isError) StatusAbsentRed else StatusAttendingGreen
    val textColor = accessibleTextColor(rawColor, isDark)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.ControlShape,
        color = rawColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, rawColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(minTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Fechar",
                    modifier = Modifier.size(16.dp),
                    tint = textColor
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CurriculumEmptySubjectsNotice(
    course: UfopCourseCurriculum,
    catalogCourseCount: Int,
    allowCourseSelection: Boolean = false,
    officialLinks: UfopCourseOfficialLinks?,
    legacyReferences: List<UfopLegacyReference>,
    isDark: Boolean,
    minTouchTarget: Dp,
    onOpenUrl: (String) -> Unit,
    onOpenCoursePicker: () -> Unit
) {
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
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = accessibleTextColor(StatusCancelledAmber, isDark)
                )
                Text(
                    text = "Resumo 2026/2 · Detalhamento PDF pendente na fonte pública",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "As cargas horárias totais de ${normalizeCurriculumDisplayName(course.name)} já estão sincronizadas com o catálogo 2026/2 (${formatHoursPtBr(course.chTotal)}h totais). A lista individual de componentes curriculares aguarda disponibilidade na grade pública.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val matrixUrl = officialLinks?.officialMatrixUrl?.takeIf { it.isNotBlank() }
            val driveUrl = officialLinks?.drivePdfUrl?.takeIf { it.isNotBlank() }
            if (matrixUrl != null || driveUrl != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                    verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    if (matrixUrl != null) {
                        Button(
                            onClick = { onOpenUrl(matrixUrl) },
                            modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Abrir matriz oficial no navegador")
                        }
                    }
                    if (driveUrl != null) {
                        OutlinedButton(
                            onClick = { onOpenUrl(driveUrl) },
                            modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Abrir PDF oficial")
                        }
                    }
                }
            }

            if (legacyReferences.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Text(
                    text = "PPCs e páginas oficiais de referência",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                legacyReferences.forEach { ref ->
                    LegacyReferenceItemRow(
                        reference = ref,
                        isDark = isDark,
                        minTouchTarget = minTouchTarget,
                        onOpenUrl = onOpenUrl
                    )
                }
            }

            if (allowCourseSelection) {
                OutlinedButton(
                    onClick = onOpenCoursePicker,
                    modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Text("Explorar outro dos $catalogCourseCount cursos")
                }
            }
        }
    }
}
