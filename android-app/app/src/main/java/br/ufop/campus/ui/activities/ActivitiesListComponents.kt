package br.ufop.campus.ui.activities

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AssessmentWithCourse
import br.ufop.campus.core.ffi.extractLeadingCourseCode
import br.ufop.campus.core.ffi.formatAcademicAssessmentTitle
import br.ufop.campus.core.ffi.stripLeadingCourseCodePrefix
import br.ufop.campus.ui.designsystem.CampusHeaderIconAction
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.disciplines.normalizeAssessmentDateInput
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.parseHexColor
import br.ufop.campus.ui.theme.tabularNums
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal enum class ActivityTimeHorizon {
    OVERDUE,
    THIS_WEEK,
    UPCOMING
}

internal data class ActivityHorizonGroup(
    val horizon: ActivityTimeHorizon,
    val label: String,
    val items: List<AssessmentWithCourse>
)

internal fun parseAssessmentDueDateOrNull(raw: String): LocalDate? {
    val iso = normalizeAssessmentDateInput(raw)
    if (iso.isBlank()) return null
    return runCatching { LocalDate.parse(iso) }.getOrNull()
}

internal fun overdueDaysFor(dueDateRaw: String, today: LocalDate = LocalDate.now()): Long? {
    val due = parseAssessmentDueDateOrNull(dueDateRaw) ?: return null
    val days = ChronoUnit.DAYS.between(due, today)
    return if (days > 0L) days else null
}

internal fun partitionPendingActivitiesByHorizon(
    entries: List<AssessmentWithCourse>,
    today: LocalDate = LocalDate.now()
): List<ActivityHorizonGroup> {
    val weekCutoff = today.plusDays(7)
    val overdue = mutableListOf<AssessmentWithCourse>()
    val thisWeek = mutableListOf<AssessmentWithCourse>()
    val upcoming = mutableListOf<AssessmentWithCourse>()

    entries.filter { !it.assessment.completed }.forEach { entry ->
        val due = parseAssessmentDueDateOrNull(entry.assessment.dueDate)
        when {
            due != null && due.isBefore(today) -> overdue.add(entry)
            due != null && !due.isAfter(weekCutoff) -> thisWeek.add(entry)
            else -> upcoming.add(entry)
        }
    }

    return buildList {
        if (overdue.isNotEmpty()) {
            add(ActivityHorizonGroup(ActivityTimeHorizon.OVERDUE, "Em atraso", overdue))
        }
        if (thisWeek.isNotEmpty()) {
            add(ActivityHorizonGroup(ActivityTimeHorizon.THIS_WEEK, "Esta semana", thisWeek))
        }
        if (upcoming.isNotEmpty()) {
            add(ActivityHorizonGroup(ActivityTimeHorizon.UPCOMING, "Próximos prazos", upcoming))
        }
    }
}

@Composable
internal fun ActivitiesHeader(
    activeSemester: String,
    pendingCount: Int,
    completedCount: Int,
    largeTouchTargets: Boolean,
    minTouchTarget: Dp,
    onNewDeadlineClick: () -> Unit
) {
    val subtitle = if (pendingCount == 1) {
        "$activeSemester · 1 pendente · $completedCount concluídas"
    } else {
        "$activeSemester · $pendingCount pendentes · $completedCount concluídas"
    }
    CampusPageHeader(
        title = "Atividades",
        subtitle = subtitle,
        trailingAction = {
            CampusHeaderIconAction(
                icon = Icons.Rounded.Add,
                contentDescription = "Novo prazo",
                onClick = onNewDeadlineClick
            )
        }
    )
}

@Composable
internal fun ActivitiesSyllabusImportBanner(
    message: String,
    isWarning: Boolean,
    isDark: Boolean,
    minTouchTarget: Dp,
    onDismiss: () -> Unit
) {
    val rawBannerColor = if (isWarning) {
        StatusCancelledAmber
    } else {
        StatusAttendingGreen
    }
    val bannerTextColor = accessibleTextColor(rawBannerColor, isDark)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, rawBannerColor.copy(alpha = 0.35f)),
        shadowElevation = campusCardElevation()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = CampusSpacing.Lg, end = CampusSpacing.Xs, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = bannerTextColor,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .defaultMinSize(minWidth = minTouchTarget, minHeight = minTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Fechar aviso",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun ActivitiesEmptyCoursesBanner() {
    CampusSurfaceCard(
        useSurface2 = true,
        contentPadding = PaddingValues(horizontal = CampusSpacing.Lg, vertical = CampusSpacing.Md)
    ) {
        Text(
            text = "Adicione ou importe disciplinas primeiro na aba Estudos ou no Perfil para cadastrar prazos.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun ActivitiesEmptyStateCard(
    hasDisciplines: Boolean,
    typeFilterLabel: String
) {
    CampusSurfaceCard(
        contentPadding = PaddingValues(CampusSpacing.Xl)
    ) {
        val emptyText = if (!hasDisciplines) {
            "Nenhuma avaliação cadastrada ainda. Importe seu atestado ou crie disciplinas para adicionar prazos."
        } else {
            "Nenhuma avaliação encontrada para o filtro \"$typeFilterLabel\"."
        }
        Text(
            text = emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun ActivitiesHorizonHeader(
    horizon: ActivityTimeHorizon,
    label: String,
    count: Int,
    isDark: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = CampusSpacing.Sm, bottom = 2.dp, start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium.tabularNums(),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun ActivitiesCompletedCollapseHeader(
    count: Int,
    expanded: Boolean,
    isDark: Boolean,
    minTouchTarget: Dp,
    onToggle: () -> Unit
) {
    val greenColor = accessibleTextColor(StatusAttendingGreen, isDark)
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val chevronRotationState = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "ActivitiesCompletedChevron"
    )
    Surface(
        onClick = onToggle,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = minTouchTarget)
            .semantics { role = Role.Button },
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CampusSpacing.Lg, vertical = CampusSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = greenColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Concluídas",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "· $count",
                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Recolher concluídas" else "Expandir concluídas",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = chevronRotationState.value }
            )
        }
    }
}

@Composable
internal fun ConsolidatedAssessmentGroupedRow(
    entry: AssessmentWithCourse,
    courseCode: String,
    isDark: Boolean,
    minTouchTarget: Dp,
    onToggleCompleted: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val a11y = LocalCampusAccessibility.current.settings
    val minRowHeight = if (a11y.largeTouchTargets) 64.dp else 56.dp

    AssessmentRowBody(
        entry = entry,
        courseCode = courseCode,
        isDark = isDark,
        minTouchTarget = minTouchTarget,
        onToggleCompleted = onToggleCompleted,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minRowHeight)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = CampusSpacing.Lg, top = 8.dp, bottom = 8.dp)
    )
}

@Composable
internal fun ConsolidatedAssessmentCard(
    entry: AssessmentWithCourse,
    courseCode: String,
    isDark: Boolean,
    minTouchTarget: Dp,
    onToggleCompleted: () -> Unit,
    onClick: () -> Unit
) {
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.975f else 1f,
        animationSpec = CampusMotion.pressSpring(reduceMotion),
        label = "ConsolidatedAssessmentCardPress"
    )
    val isCompleted = entry.assessment.completed

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        shape = CampusRadius.CardShape,
        color = if (isCompleted) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = campusCardBorder(),
        shadowElevation = if (isCompleted) 0.dp else campusCardElevation()
    ) {
        AssessmentRowBody(
            entry = entry,
            courseCode = courseCode,
            isDark = isDark,
            minTouchTarget = minTouchTarget,
            onToggleCompleted = onToggleCompleted,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = CampusSpacing.Md, top = 10.dp, bottom = 10.dp)
        )
    }
}

@Composable
private fun AssessmentRowBody(
    entry: AssessmentWithCourse,
    courseCode: String,
    isDark: Boolean,
    minTouchTarget: Dp,
    onToggleCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = remember(entry.colorHex) { parseHexColor(entry.colorHex) }
    val accessibleGreen = remember(isDark) {
        accessibleTextColor(StatusAttendingGreen, isDark)
    }
    val accessibleRed = remember(isDark) {
        accessibleTextColor(StatusAbsentRed, isDark)
    }
    val item = entry.assessment
    val isCompleted = item.completed
    val overdueDays = remember(item.dueDate, isCompleted) {
        if (!isCompleted) overdueDaysFor(item.dueDate) else null
    }
    val isOverdue = overdueDays != null
    val formattedTitle = remember(item.title) { formatAcademicAssessmentTitle(item.title) }
    val resolvedCode = remember(courseCode, entry.courseName) {
        courseCode.trim().ifBlank { extractLeadingCourseCode(entry.courseName) }
    }
    val cleanCourseName = remember(entry.courseName, resolvedCode) {
        stripLeadingCourseCodePrefix(entry.courseName, resolvedCode)
    }
    val courseLine = remember(resolvedCode, cleanCourseName) {
        listOf(resolvedCode, cleanCourseName).filter { it.isNotBlank() }.joinToString(" · ")
    }
    val dateCompact = remember(item.dayNumber, item.monthShort) {
        "${item.dayNumber} ${item.monthShort.lowercase()}"
    }
    val subtitleLine = remember(item.kind, item.dueTime, isCompleted) {
        buildList {
            if (item.kind.isNotBlank()) add(item.kind)
            if (item.dueTime.isNotBlank()) add(item.dueTime)
            if (isCompleted) add("Concluída")
        }.joinToString(" · ")
    }
    val rowAccessibilityDescription = remember(
        formattedTitle,
        courseLine,
        dateCompact,
        subtitleLine,
        overdueDays,
        isCompleted
    ) {
        buildString {
            append(formattedTitle)
            if (courseLine.isNotBlank()) append(", $courseLine")
            if (subtitleLine.isNotBlank()) append(", $subtitleLine")
            append(", entrega em $dateCompact")
            if (overdueDays != null) {
                append(", em atraso há $overdueDays ")
                append(if (overdueDays == 1L) "dia" else "dias")
            } else if (isCompleted) {
                append(", concluída")
            }
        }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onToggleCompleted,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .defaultMinSize(minWidth = minTouchTarget, minHeight = minTouchTarget)
        ) {
            Icon(
                imageVector = if (isCompleted) {
                    Icons.Default.CheckCircle
                } else {
                    Icons.Outlined.RadioButtonUnchecked
                },
                contentDescription = if (isCompleted) {
                    "Desmarcar conclusão de $formattedTitle"
                } else {
                    "Marcar $formattedTitle como concluída"
                },
                tint = if (isCompleted) {
                    accessibleGreen
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(2.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {
                    contentDescription = rowAccessibilityDescription
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (courseLine.isNotBlank()) {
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
                            text = courseLine,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = formattedTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCompleted) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textDecoration = if (isCompleted) {
                        TextDecoration.LineThrough
                    } else {
                        TextDecoration.None
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitleLine.isNotBlank()) {
                    Text(
                        text = subtitleLine,
                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                        color = if (isCompleted) {
                            accessibleGreen
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Atraso com sinal único (Opção A): apenas a data em vermelho quando atrasada
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = dateCompact,
                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                    fontWeight = if (isOverdue) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isOverdue) {
                        accessibleRed
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
