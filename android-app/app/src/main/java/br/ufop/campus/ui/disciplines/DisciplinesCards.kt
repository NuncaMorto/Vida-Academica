package br.ufop.campus.ui.disciplines

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.theme.LocalCampusAccessibility

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.campusAccentTextColor
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.stripLeadingCourseCodePrefix
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.parseHexColor
import br.ufop.campus.ui.theme.semanticAbsenceRiskColor
import br.ufop.campus.ui.theme.semanticAbsenceRiskLabel
import br.ufop.campus.ui.theme.semanticAbsenceRiskLevel
import br.ufop.campus.ui.theme.tabularNums

internal fun formatAbsenceSlackLabel(currentAbsences: Int, maxAbsences: Int): String {
    val remaining = maxAbsences - currentAbsences
    return when {
        remaining > 1 -> "restam $remaining aulas"
        remaining == 1 -> "resta 1 aula"
        remaining == 0 -> "no limite"
        else -> "limite excedido"
    }
}

private data class DisciplineCardDisplayState(
    val accentColor: Color,
    val accessibleDeptTextColor: Color,
    val codeChipLabel: String,
    val displayTitle: String,
    val scheduleSummary: String?,
    val progress: Float,
    val riskLevel: Int,
    val riskLabel: String,
    val riskColor: Color,
    val cardDescription: String
)

@Composable
private fun rememberDisciplineCardDisplayState(
    card: DisciplineSummaryCard,
    slots: List<CourseScheduleSlotItem>,
    isDark: Boolean
): DisciplineCardDisplayState {
    val accentColor = remember(card.colorHex) { parseHexColor(card.colorHex) }
    val accessibleDeptTextColor = remember(accentColor, isDark) {
        accessibleTextColor(accentColor, isDark)
    }
    val deptAcronym = remember(card.departmentId, card.departmentName) {
        card.departmentId.trim().uppercase()
            .ifBlank { card.departmentName.substringBefore(" ·").trim() }
    }
    val codeChipLabel = remember(deptAcronym, card.code) {
        card.code.trim().ifBlank { deptAcronym }
    }
    val displayTitle = remember(card.name, card.code, codeChipLabel) {
        stripLeadingCourseCodePrefix(card.name, card.code.ifBlank { codeChipLabel })
    }
    val scheduleSummary = remember(slots) { formatCourseSlotsSummary(slots) }
    val progress = (card.currentAbsences.toFloat() / card.maxAbsences.coerceAtLeast(1).toFloat())
        .coerceIn(0f, 1f)
    val riskLevel = semanticAbsenceRiskLevel(card.currentAbsences, card.maxAbsences)
    val riskLabel = semanticAbsenceRiskLabel(card.currentAbsences, card.maxAbsences)
    val riskColor = semanticAbsenceRiskColor(card.currentAbsences, card.maxAbsences, isDark)
    val cardDescription = buildString {
        append(displayTitle)
        append(", ")
        append(codeChipLabel)
        if (!scheduleSummary.isNullOrBlank()) {
            append(", horário ")
            append(scheduleSummary)
        }
        append(", ${card.currentAbsences} de ${card.maxAbsences} faltas, situação $riskLabel")
    }
    return DisciplineCardDisplayState(
        accentColor = accentColor,
        accessibleDeptTextColor = accessibleDeptTextColor,
        codeChipLabel = codeChipLabel,
        displayTitle = displayTitle,
        scheduleSummary = scheduleSummary,
        progress = progress,
        riskLevel = riskLevel,
        riskLabel = riskLabel,
        riskColor = riskColor,
        cardDescription = cardDescription
    )
}

@Composable
internal fun DisciplinesEmptyStateCard(
    searchQuery: String,
    minTouchTarget: Dp,
    onClearSearch: () -> Unit,
    onAddCourse: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CampusCardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (searchQuery.isNotBlank()) {
                    "Nenhuma disciplina encontrada para \"$searchQuery\""
                } else {
                    "Nenhuma disciplina cadastrada"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (searchQuery.isNotBlank()) {
                    "Tente outro termo de busca ou limpe o filtro."
                } else {
                    "Adicione uma disciplina manualmente ou importe seu Atestado de Matrícula (PDF) na aba Perfil."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            FilledTonalButton(
                onClick = {
                    if (searchQuery.isNotBlank()) {
                        onClearSearch()
                    } else {
                        onAddCourse()
                    }
                },
                modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                shape = CampusRadius.ControlShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = campusAccentTextColor()
                )
            ) {
                if (searchQuery.isBlank()) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = if (searchQuery.isNotBlank()) {
                        "Limpar busca"
                    } else {
                        "Adicionar disciplina"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun formatCourseSlotsSummary(slots: List<CourseScheduleSlotItem>): String? {
    if (slots.isEmpty()) return null
    val allEad = slots.all {
        it.shortLocation.equals("EAD", ignoreCase = true) ||
            it.building.contains("EAD", ignoreCase = true) ||
            it.building.contains("Distância", ignoreCase = true) ||
            it.building.contains("Distancia", ignoreCase = true)
    }
    if (allEad) {
        return "EAD · Ensino a distância"
    }
    val sorted = slots.sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }))
    val daysJoined = sorted.map {
        it.dayLabel.trim().lowercase().replaceFirstChar { c -> c.uppercase() }.take(3)
    }.distinct().joinToString("/")
    val primary = sorted.first()
    val cleanRoom = primary.room.trim()
    val cleanBuilding = primary.building.trim()
    val cleanShort = primary.shortLocation.trim().trimEnd('·', ' ')
    val locationLabel = if (cleanRoom.isNotBlank()) {
        if (cleanShort.contains(cleanRoom, ignoreCase = true) && cleanShort.isNotBlank()) {
            cleanShort
        } else {
            val shortBuilding = when {
                cleanBuilding.startsWith("Bloco de Salas", ignoreCase = true) ||
                    cleanBuilding.startsWith("Blocos de Salas", ignoreCase = true) -> "Bloco"
                else -> cleanBuilding
            }
            listOf(shortBuilding, cleanRoom).filter { it.isNotBlank() }.joinToString(" · ")
        }
    } else {
        cleanBuilding.ifBlank { cleanShort }
    }
    return if (locationLabel.isNotBlank()) {
        "$daysJoined ${primary.startTime} · $locationLabel"
    } else {
        "$daysJoined ${primary.startTime}"
    }
}

@Composable
private fun DisciplineCodeDotLine(
    codeLabel: String,
    workloadHours: Int,
    accentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Text(
            text = if (workloadHours > 0) "$codeLabel · ${workloadHours}h" else codeLabel,
            style = MaterialTheme.typography.labelSmall.tabularNums(),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun DisciplineGroupedListRow(
    card: DisciplineSummaryCard,
    slots: List<CourseScheduleSlotItem>,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val state = rememberDisciplineCardDisplayState(card = card, slots = slots, isDark = isDark)
    val a11y = LocalCampusAccessibility.current.settings
    val minRowHeight = if (a11y.largeTouchTargets) 64.dp else 56.dp
    val absencePct = if (card.maxAbsences > 0) {
        ((card.currentAbsences * 100f) / card.maxAbsences).toInt().coerceAtLeast(0)
    } else {
        0
    }
    val absenceSubtitle = if (state.riskLevel >= 1) {
        state.riskLabel
    } else {
        "$absencePct% faltas"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minRowHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = CampusSpacing.Lg, vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = state.cardDescription
            },
        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            DisciplineCodeDotLine(
                codeLabel = state.codeChipLabel,
                workloadHours = card.workloadHours,
                accentColor = state.accentColor
            )
            Text(
                text = state.displayTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = state.scheduleSummary ?: "Horário a definir",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "${card.currentAbsences}/${card.maxAbsences}",
                style = MaterialTheme.typography.titleSmall.tabularNums(),
                fontWeight = FontWeight.SemiBold,
                color = if (state.riskLevel > 0) state.riskColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = absenceSubtitle,
                style = MaterialTheme.typography.labelSmall.tabularNums(),
                color = if (state.riskLevel > 0) state.riskColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun DisciplineGridCard(
    card: DisciplineSummaryCard,
    slots: List<CourseScheduleSlotItem>,
    isDark: Boolean,
    showColorAccentBar: Boolean = false,
    onClick: () -> Unit
) {
    val state = rememberDisciplineCardDisplayState(card = card, slots = slots, isDark = isDark)
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.975f else 1f,
        animationSpec = CampusMotion.pressSpring(reduceMotion),
        label = "DisciplineGridCardPressScale"
    )
    val absencePct = if (card.maxAbsences > 0) {
        ((card.currentAbsences * 100f) / card.maxAbsences).toInt().coerceAtLeast(0)
    } else {
        0
    }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = 124.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .semantics(mergeDescendants = true) {
                contentDescription = state.cardDescription
            },
        shape = RoundedCornerShape(CampusCardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DisciplineCodeDotLine(
                    codeLabel = state.codeChipLabel,
                    workloadHours = card.workloadHours,
                    accentColor = state.accentColor
                )
                Text(
                    text = state.displayTitle,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.sp
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "${card.currentAbsences}/${card.maxAbsences}",
                        style = MaterialTheme.typography.titleMedium.tabularNums(),
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.riskLevel > 0) state.riskColor else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = if (state.riskLevel >= 1) state.riskLabel else "$absencePct% faltas",
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        color = if (state.riskLevel > 0) state.riskColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val animatedProgress = br.ufop.campus.ui.designsystem.rememberFillOnEnterProgress(
                    target = state.progress,
                    reduceMotion = reduceMotion,
                    key = card.courseId
                )
                val animatedRiskColor by animateColorAsState(
                    targetValue = state.riskColor,
                    animationSpec = CampusMotion.standardTween(reduceMotion),
                    label = "DisciplineCardRiskColor"
                )

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = animatedRiskColor,
                    trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
            }
        }
    }
}

@Composable
internal fun DisciplineListCard(
    card: DisciplineSummaryCard,
    slots: List<CourseScheduleSlotItem>,
    isDark: Boolean,
    showColorAccentBar: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CampusCardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        DisciplineGroupedListRow(
            card = card,
            slots = slots,
            isDark = isDark,
            onClick = onClick
        )
    }
}
