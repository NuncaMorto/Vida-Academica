package br.ufop.campus.ui.disciplines

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.theme.LocalCampusAccessibility

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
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
import br.ufop.campus.core.ffi.DisciplineDetail
import br.ufop.campus.core.ffi.extractDepartmentAcronym
import br.ufop.campus.core.ffi.stripLeadingCourseCodePrefix
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.core.map.extractCourseSectionFromNotes
import br.ufop.campus.core.map.isEadMapLocation
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.semanticAbsenceRiskColor
import br.ufop.campus.ui.theme.semanticAbsenceRiskLabel
import br.ufop.campus.ui.theme.semanticAbsenceRiskLevel
import br.ufop.campus.ui.theme.tabularNums
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DisciplineDetailHeaderSection(
    detail: DisciplineDetail,
    courseCode: String,
    accentColor: Color,
    accessibleAccent: Color,
    largeTouchTargets: Boolean,
    minTouchTarget: Dp,
    onDismiss: () -> Unit
) {
    val summary = detail.summary
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.align(Alignment.CenterVertically),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = extractDepartmentAcronym(summary.departmentName),
                        style = MaterialTheme.typography.labelLarge,
                        color = accessibleAccent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (courseCode.isNotBlank()) {
                    Surface(
                        modifier = Modifier.align(Alignment.CenterVertically),
                        shape = RoundedCornerShape(999.dp),
                        color = accentColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = courseCode,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accessibleAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Text(
                    text = "${summary.workloadHours}h · ${detail.semester}",
                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val cleanHeaderTitle = remember(summary.name, courseCode) {
                if (courseCode.isNotBlank()) stripLeadingCourseCodePrefix(summary.name, courseCode) else summary.name
            }
            Text(
                text = cleanHeaderTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(minTouchTarget)
        ) {
            Surface(
                modifier = Modifier.size(if (largeTouchTargets) 44.dp else 36.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fechar detalhes da disciplina",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun DisciplineDetailInfoCard(
    detail: DisciplineDetail,
    courseCode: String,
    scheduleSlots: List<CourseScheduleSlotItem>,
    accentColor: Color,
    accessibleAccent: Color,
    largeTouchTargets: Boolean,
    minTouchTarget: Dp,
    secondaryChipHeight: Dp,
    onEditCourseClick: () -> Unit,
    onDismiss: () -> Unit,
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)?
) {
    val summary = detail.summary
    val totalClasses = ((summary.workloadHours * 60) / 50).coerceAtLeast(1)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CampusCardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Informações da disciplina",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                Surface(
                    onClick = onEditCourseClick,
                    modifier = if (largeTouchTargets) {
                        Modifier.defaultMinSize(minHeight = minTouchTarget)
                    } else {
                        Modifier.minimumInteractiveComponentSize()
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.30f))
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = secondaryChipHeight)
                            .padding(
                                horizontal = 12.dp,
                                vertical = if (largeTouchTargets) 10.dp else 6.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Editar informações da disciplina",
                            tint = accessibleAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Editar",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = accessibleAccent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            DisciplineInfoDetailRow(
                icon = Icons.Outlined.Person,
                label = "Professor(a)",
                value = detail.professor.ifBlank { "Não informado (toque em Editar para adicionar)" },
                accentColor = accessibleAccent
            )

            val locationDisplay = detail.buildingAndRoom.ifBlank {
                detail.shortLocation.ifBlank { "Campus" }
            }
            val nextMapSlot = remember(scheduleSlots) {
                selectNextWeeklySlotForMap(scheduleSlots)
            }
            val isEadCourse = isEadMapLocation(locationDisplay) ||
                (scheduleSlots.isNotEmpty() && nextMapSlot == null)
            val canOpenLocationInMap = onOpenLocationInMap != null &&
                !isEadCourse &&
                locationDisplay.isNotBlank()

            DisciplineInfoDetailRow(
                icon = Icons.Outlined.LocationOn,
                label = "Prédio / Sala",
                value = locationDisplay,
                accentColor = accessibleAccent,
                trailingHint = if (canOpenLocationInMap) "Mapa" else null,
                minTouchTarget = minTouchTarget,
                onClick = if (canOpenLocationInMap) {
                    {
                        val fallbackRaw = nextMapSlot?.let {
                            listOf(it.building.trim(), it.room.trim())
                                .filter { s -> s.isNotEmpty() }
                                .joinToString(" · ")
                        }?.ifBlank { locationDisplay } ?: locationDisplay
                        val weekday = nextMapSlot?.dayOfWeek
                            ?: ZonedDateTime.now(ZoneId.of("America/Sao_Paulo")).dayOfWeek.value
                        val startTime = nextMapSlot?.startTime?.ifBlank { "08:00" } ?: "08:00"
                        val section = extractCourseSectionFromNotes(detail.notes)
                        onDismiss()
                        onOpenLocationInMap?.invoke(
                            MapMeetingFocusRequest(
                                courseCode = courseCode,
                                section = section,
                                weekday = weekday,
                                startTime = startTime,
                                fallbackBuildingRaw = fallbackRaw
                            )
                        )
                    }
                } else {
                    null
                }
            )

            DisciplineInfoDetailRow(
                icon = Icons.Outlined.School,
                label = "Carga horária e limite",
                value = "${summary.workloadHours}h · Limite ${summary.maxAbsences} faltas",
                accentColor = accessibleAccent
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DisciplineDetailAbsenceCard(
    currentAbsences: Int,
    maxAbsences: Int,
    workloadHours: Int,
    isDark: Boolean,
    accessibleAccent: Color,
    largeTouchTargets: Boolean,
    minTouchTarget: Dp,
    onOpenEditAbsences: () -> Unit,
    onUpdateAbsences: (Int) -> Unit
) {
    val totalClasses = ((workloadHours * 60) / 50).coerceAtLeast(1)
    val frequencyPercent = (((totalClasses - currentAbsences).coerceAtLeast(0).toDouble() / totalClasses.toDouble()) * 100.0)
        .coerceIn(0.0, 100.0)
    val frequencyLabel = String.format(java.util.Locale("pt", "BR"), "%.1f%% freq.", frequencyPercent)
    val remainingAbsences = maxAbsences - currentAbsences
    val remainingLabel = when {
        remainingAbsences > 1 -> "restam $remainingAbsences"
        remainingAbsences == 1 -> "resta 1"
        remainingAbsences == 0 -> "no limite"
        else -> "excedido"
    }
    val absenceRatio = (currentAbsences.toFloat() /
        maxAbsences.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val riskLevel = semanticAbsenceRiskLevel(currentAbsences, maxAbsences)
    val riskLabel = semanticAbsenceRiskLabel(currentAbsences, maxAbsences)
    val indicatorColor = semanticAbsenceRiskColor(currentAbsences, maxAbsences, isDark)
    val riskIcon = when (riskLevel) {
        2 -> Icons.Outlined.ErrorOutline
        1 -> Icons.Outlined.WarningAmber
        else -> Icons.Outlined.CheckCircle
    }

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
                .padding(18.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .defaultMinSize(minHeight = minTouchTarget)
                        .clip(RoundedCornerShape(12.dp))
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "$currentAbsences de $maxAbsences faltas. Toque para editar manualmente"
                        }
                        .clickable(
                            onClickLabel = "Editar faltas manualmente",
                            onClick = onOpenEditAbsences
                        )
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (riskLevel > 0) indicatorColor else MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                append("$currentAbsences")
                            }
                            withStyle(
                                SpanStyle(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                append(" / $maxAbsences faltas")
                            }
                        },
                        style = MaterialTheme.typography.headlineMedium.tabularNums(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        modifier = Modifier.size(28.dp),
                        shape = CircleShape,
                        color = accessibleAccent.copy(alpha = 0.12f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                tint = accessibleAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.CenterVertically),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { onUpdateAbsences((currentAbsences - 1).coerceAtLeast(0)) },
                        enabled = currentAbsences > 0,
                        modifier = Modifier.size(minTouchTarget)
                    ) {
                        Surface(
                            modifier = Modifier.size(if (largeTouchTargets) 46.dp else 40.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(
                                alpha = if (currentAbsences > 0) 1f else 0.5f
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = "Diminuir falta",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                        alpha = if (currentAbsences > 0) 1f else 0.38f
                                    ),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { onUpdateAbsences(currentAbsences + 1) },
                        modifier = Modifier.size(minTouchTarget)
                    ) {
                        Surface(
                            modifier = Modifier.size(if (largeTouchTargets) 46.dp else 40.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Adicionar falta",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterVertically),
                    shape = RoundedCornerShape(CampusPillRadius),
                    color = indicatorColor.copy(alpha = 0.14f),
                    border = campusCardBorder(1.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = riskIcon,
                            contentDescription = null,
                            tint = indicatorColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = riskLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = indicatorColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Text(
                    text = "$frequencyLabel · $remainingLabel",
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
            val animatedAbsenceRatio by animateFloatAsState(
                targetValue = absenceRatio,
                animationSpec = CampusMotion.emphasizedTween(reduceMotion),
                label = "DetailAbsenceRatio"
            )
            val animatedIndicatorColor by animateColorAsState(
                targetValue = indicatorColor,
                animationSpec = CampusMotion.standardTween(reduceMotion),
                label = "DetailAbsenceColor"
            )

            LinearProgressIndicator(
                progress = { animatedAbsenceRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = animatedIndicatorColor,
                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
        }
    }
}
