package br.ufop.campus.ui.disciplines

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import br.ufop.campus.ui.designsystem.CampusMotion
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AbsenceHistoryEntry
import br.ufop.campus.core.ffi.AssessmentItem
import br.ufop.campus.core.ffi.AttendanceStatus
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.core.ffi.formatAcademicAssessmentTitle
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusGroupedRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums

internal val EDIT_WORKLOAD_PRESETS = listOf(30, 45, 60, 72, 90, 120)
internal enum class SyllabusFeedbackTone {
    SUCCESS,
    WARNING,
    ERROR
}
@Composable
internal fun DisciplineInfoDetailRow(
    icon: ImageVector,
    label: String,
    value: String,
    accentColor: Color,
    trailingHint: String? = null,
    minTouchTarget: Dp = 48.dp,
    onClick: (() -> Unit)? = null
) {
    val rowModifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp)
    } else {
        Modifier.fillMaxWidth()
    }
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.size(36.dp),
            shape = RoundedCornerShape(12.dp),
            color = accentColor.copy(alpha = 0.12f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (onClick != null) {
            if (!trailingHint.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(CampusPillRadius),
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = trailingHint,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
@Composable
internal fun DisciplineGroupedSectionContainer(
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CampusGroupedRadius),
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
internal fun DisciplineAccordionCard(
    title: String,
    summaryPillText: String,
    accentColor: Color,
    accessibleAccent: Color = accentColor,
    expanded: Boolean,
    previewSubtitle: String? = null,
    reduceMotion: Boolean = false,
    minTouchTarget: Dp = 48.dp,
    grouped: Boolean = true,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val chevronRotationState = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "DisciplineAccordionChevron"
    )
    val rowContent: @Composable ColumnScope.() -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minTouchTarget)
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!expanded && !previewSubtitle.isNullOrBlank()) {
                    Text(
                        text = previewSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(CampusPillRadius),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = campusCardBorder(1.dp)
            ) {
                Text(
                    text = summaryPillText,
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    fontWeight = FontWeight.SemiBold,
                    color = accessibleAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "Recolher $title" else "Expandir $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { rotationZ = chevronRotationState.value }
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = CampusMotion.expandFadeEnter(reduceMotion),
            exit = CampusMotion.shrinkFadeExit(reduceMotion)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                content = content
            )
        }
    }

    if (grouped) {
        Column(modifier = Modifier.fillMaxWidth(), content = rowContent)
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(CampusCardRadius),
            color = MaterialTheme.colorScheme.surface,
            border = campusCardBorder(),
            shadowElevation = campusCardElevation()
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = rowContent)
        }
    }
}
@Composable
internal fun ScheduleSlotRowCard(
    slot: CourseScheduleSlotItem,
    accentColor: androidx.compose.ui.graphics.Color,
    accessibleAccent: androidx.compose.ui.graphics.Color = accentColor,
    isEditing: Boolean,
    minTouchTarget: Dp = 48.dp,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isEditing) {
            accentColor.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = if (isEditing) {
            BorderStroke(1.5.dp, accentColor.copy(alpha = 0.65f))
        } else {
            br.ufop.campus.ui.theme.campusCardBorder()
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(12.dp),
                color = accentColor.copy(alpha = 0.12f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = accessibleAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                val timeAndShort = if (slot.shortLocation.isNotBlank()) {
                    "${slot.dayLabel} ${slot.startTime}–${slot.endTime} · ${slot.shortLocation}"
                } else {
                    "${slot.dayLabel} ${slot.startTime}–${slot.endTime}"
                }
                val buildingAndRoomText = if (slot.room.isNotBlank()) {
                    "${slot.building} · ${slot.room}"
                } else {
                    slot.building
                }
                Text(
                    text = timeAndShort,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (buildingAndRoomText.isNotBlank()) {
                    Text(
                        text = buildingAndRoomText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(minTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Editar horário",
                    tint = if (isEditing) accessibleAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(minTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Remover horário",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
@Composable
internal fun AbsenceHistoryRowCard(
    entry: AbsenceHistoryEntry,
    isDark: Boolean = false
) {
    val isAbsent = entry.status == AttendanceStatus.ABSENT
    val isSubstitutiveExam = entry.isExamDay && isAbsent
    val pillColor = accessibleTextColor(
        baseColor = when {
            isSubstitutiveExam -> StatusCancelledAmber
            isAbsent -> StatusAbsentRed
            else -> StatusAttendingGreen
        },
        isDarkSurface = isDark
    )
    val pillLabel = when {
        isSubstitutiveExam -> "Substitutiva (0 faltas)"
        isAbsent -> "Falta (+${entry.classWeight})"
        entry.isExamDay -> "Prova adiada (0 faltas)"
        else -> "Cancelada (0 faltas)"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = br.ufop.campus.ui.theme.campusCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.formattedDate,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${entry.startTime}–${entry.endTime}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = pillColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, pillColor.copy(alpha = 0.35f))
            ) {
                Text(
                    text = pillLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = pillColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
@Composable
internal fun AssessmentRowCard(
    item: AssessmentItem,
    accentColor: androidx.compose.ui.graphics.Color,
    courseBadgeText: String? = null,
    isDark: Boolean = LocalCampusThemeController.current.isDark,
    minTouchTarget: Dp = 48.dp,
    onToggleCompleted: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val isCompleted = item.completed
    val baseBadgeColor = if (isCompleted) StatusAttendingGreen else accentColor
    val badgeColor = accessibleTextColor(baseBadgeColor, isDark)

    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (isCompleted) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = if (isCompleted) {
            BorderStroke(1.dp, StatusAttendingGreen.copy(alpha = 0.35f))
        } else {
            br.ufop.campus.ui.theme.campusCardBorder()
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onToggleCompleted != null) {
                IconButton(
                    onClick = onToggleCompleted,
                    modifier = Modifier.size(minTouchTarget)
                ) {
                    Icon(
                        imageVector = if (isCompleted) {
                            Icons.Default.CheckCircle
                        } else {
                            Icons.Outlined.RadioButtonUnchecked
                        },
                        contentDescription = if (isCompleted) {
                            "Marcar como pendente"
                        } else {
                            "Marcar como concluída"
                        },
                        tint = if (isCompleted) {
                            accessibleTextColor(StatusAttendingGreen, isDark)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Bloco de data à esquerda em pílula quadrada (ex: 20 NOV, 24 NOV, 27 NOV)
                Surface(
                    modifier = Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 52.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = baseBadgeColor.copy(alpha = 0.12f),
                    border = campusCardBorder(1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = item.dayNumber,
                            style = MaterialTheme.typography.titleMedium.tabularNums(),
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                        Text(
                            text = item.monthShort.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    if (!courseBadgeText.isNullOrBlank()) {
                        Text(
                            text = courseBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = accessibleTextColor(accentColor, isDark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    Text(
                        text = formatAcademicAssessmentTitle(item.title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isCompleted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textDecoration = if (isCompleted) {
                            TextDecoration.LineThrough
                        } else {
                            TextDecoration.None
                        }
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val statusSuffix = if (isCompleted) " · Concluída" else ""
                    val timePart = if (item.dueTime.isNotBlank()) " · ${item.dueTime}" else ""
                    Text(
                        text = "${item.kind}$timePart$statusSuffix",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCompleted) {
                            accessibleTextColor(StatusAttendingGreen, isDark)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(minTouchTarget)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remover avaliação",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
internal fun normalizeAssessmentDateInput(rawDate: String): String {
    val trimmed = rawDate.trim()
    if (trimmed.isEmpty()) return "2026-11-28"
    if (trimmed.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
        return trimmed
    }
    val parts = trimmed.uppercase().split(Regex("[\\s/.-]+")).filter { it.isNotBlank() }
    if (parts.size >= 2) {
        val day = parts[0].padStart(2, '0').takeLast(2)
        val monthMap = mapOf(
            "JAN" to "01", "FEV" to "02", "MAR" to "03", "ABR" to "04",
            "MAI" to "05", "JUN" to "06", "JUL" to "07", "AGO" to "08",
            "SET" to "09", "OUT" to "10", "NOV" to "11", "DEZ" to "12"
        )
        val monthToken = parts[1]
        val monthNum = monthMap[monthToken.take(3)] ?: monthToken.padStart(2, '0').takeLast(2)
        val year = if (parts.size >= 3 && parts[2].matches(Regex("\\d{4}"))) parts[2] else "2026"
        return "$year-$monthNum-$day"
    }
    return trimmed
}

internal fun selectNextWeeklySlotForMap(
    slots: List<CourseScheduleSlotItem>,
    now: java.time.ZonedDateTime = java.time.ZonedDateTime.now(java.time.ZoneId.of("America/Sao_Paulo"))
): CourseScheduleSlotItem? {
    val presentialSlots = slots.filter { slot ->
        val loc = listOf(slot.building, slot.room, slot.shortLocation)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        !br.ufop.campus.core.map.isEadMapLocation(loc)
    }
    if (presentialSlots.isEmpty()) return null

    val currentWeekday = now.dayOfWeek.value
    val currentMinutes = now.hour * 60 + now.minute

    fun parseMinutes(hhmm: String): Int {
        val parts = hhmm.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    return presentialSlots.minByOrNull { slot ->
        val rawDaysAhead = (slot.dayOfWeek - currentWeekday + 7) % 7
        val startMin = parseMinutes(slot.startTime)
        val endMin = parseMinutes(slot.endTime).coerceAtLeast(startMin + 1)
        val effectiveDaysAhead = if (rawDaysAhead == 0 && endMin <= currentMinutes) 7 else rawDaysAhead
        effectiveDaysAhead * 1440 + startMin
    }
}
