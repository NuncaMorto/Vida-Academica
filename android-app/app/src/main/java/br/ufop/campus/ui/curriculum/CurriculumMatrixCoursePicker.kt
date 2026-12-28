package br.ufop.campus.ui.curriculum

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.curriculum.CurriculumCompatibilityStatus
import br.ufop.campus.core.curriculum.UfopCourseCurriculum
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums

internal fun openExternalCurriculumUrl(context: Context, rawUrl: String) {
    val cleanUrl = rawUrl.trim()
    if (cleanUrl.isEmpty()) return
    val parsed = runCatching { Uri.parse(cleanUrl) }.getOrNull() ?: return
    val scheme = parsed.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return
    val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

@Composable
internal fun CurriculumMatrixTopBar(
    selectedCourse: UfopCourseCurriculum?,
    catalogCourseCount: Int,
    allowCourseSelection: Boolean = false,
    minTouchTarget: Dp,
    onDismiss: () -> Unit,
    onOpenCoursePicker: () -> Unit,
    onOpenDynamicGrid: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CampusSpacing.Xl, vertical = CampusSpacing.Md),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = minTouchTarget, minHeight = minTouchTarget)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Voltar", onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = campusCardBorder()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Voltar",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Text(
                text = "Matriz Curricular",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )

            if (allowCourseSelection) {
                OutlinedButton(
                    onClick = onOpenCoursePicker,
                    enabled = catalogCourseCount > 0,
                    modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                    shape = CampusRadius.ChipShape,
                    contentPadding = PaddingValues(horizontal = CampusSpacing.Md, vertical = CampusSpacing.Sm)
                ) {
                    Text(
                        text = "${catalogCourseCount.takeIf { it > 0 } ?: 54} cursos",
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.width(CampusSpacing.Xs))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Selecionar curso",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (onOpenDynamicGrid != null) {
            FilledTonalButton(
                onClick = onOpenDynamicGrid,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = minTouchTarget),
                shape = CampusRadius.ChipShape,
                contentPadding = PaddingValues(horizontal = CampusSpacing.Md, vertical = CampusSpacing.Sm)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountTree,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                Text(
                    text = "Abrir Fluxograma em Paisagem (Grade Dinâmica)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun CurriculumVersionDropdownSelector(
    availableVersions: List<UfopCourseCurriculum>,
    selectedCurriculumVersion: String,
    minTouchTarget: Dp = 48.dp,
    onSelectVersion: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val accentText = campusAccentTextColor()
    val activeVersion = availableVersions.firstOrNull { it.curriculumVersion == selectedCurriculumVersion }
        ?: availableVersions.firstOrNull()
    val selectedLabel = activeVersion?.let {
        formatCurriculumVersionLabel(it.curriculumVersion, it.effectiveFromYear, it.effectiveFromSemester)
    } ?: selectedCurriculumVersion

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minTouchTarget),
            shape = CampusRadius.ControlShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = campusCardBorder()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = CampusSpacing.Md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.bodyMedium.tabularNums(),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(CampusSpacing.Sm))
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = "Selecionar versão da matriz",
                    tint = accentText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            availableVersions.forEach { version ->
                val isSelected = version.curriculumVersion == selectedCurriculumVersion
                val label = formatCurriculumVersionLabel(
                    version.curriculumVersion,
                    version.effectiveFromYear,
                    version.effectiveFromSemester
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium.tabularNums(),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) {
                                accentText
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selecionado",
                                tint = accentText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelectVersion(version.curriculumVersion)
                    }
                )
            }
        }
    }
}

@Composable
internal fun CurriculumVersionSelectorCard(
    availableVersions: List<UfopCourseCurriculum>,
    selectedCurriculumVersion: String,
    minTouchTarget: Dp = 48.dp,
    onSelectVersion: (String) -> Unit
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
                .padding(horizontal = 14.dp, vertical = CampusSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
        ) {
            Text(
                text = "Versão da matriz curricular",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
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

@Composable
internal fun LegacyMatrixConsultationBanner(
    compatibility: CurriculumCompatibilityStatus,
    course: UfopCourseCurriculum
) {
    val effectiveStartLabel = "${course.effectiveFromYear}/${course.effectiveFromSemester}"
    val entryLabel = compatibility.studentEntryLabel ?: "anterior a $effectiveStartLabel"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = StatusCancelledAmber.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, StatusCancelledAmber.copy(alpha = 0.42f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CampusSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = StatusCancelledAmber,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Matriz de referência ${compatibility.matrixVersionLabel} · Modo Consulta",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Sua matrícula ($entryLabel) ou histórico diverge da vigência desta matriz ($effectiveStartLabel). Por isso, marcações de \"Já cursada\", \"Disponível\" e \"Falta pré-requisito\" foram ocultadas para evitar divergências com sua grade original.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Você continua podendo buscar disciplinas, abrir períodos e consultar cargas horárias e pré-requisitos livremente.",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
