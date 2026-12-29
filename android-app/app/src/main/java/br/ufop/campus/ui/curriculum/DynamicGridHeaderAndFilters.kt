package br.ufop.campus.ui.curriculum

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import br.ufop.campus.ui.designsystem.CampusMotion

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.curriculum.DynamicCurriculumMatrix
import br.ufop.campus.core.curriculum.DynamicGridSummary
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums

@Composable
internal fun DynamicGridPortraitTopBar(
    onBack: () -> Unit,
    backContentDescription: String = "Voltar"
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(onClickLabel = backContentDescription, onClick = onBack)
                .semantics {
                    role = Role.Button
                    contentDescription = backContentDescription
                },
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
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Text(
            text = "Grade Dinâmica",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        )
    }
}

@Composable
internal fun DynamicGridLandscapeToolbar(
    matrix: DynamicCurriculumMatrix,
    summary: DynamicGridSummary,
    activeSemester: String = "2026.2",
    isHorizontal: Boolean,
    isCollapsed: Boolean,
    controlHeight: Dp,
    isDark: Boolean,
    highContrast: Boolean,
    reduceMotion: Boolean,
    autoMatchNote: String?,
    isAutoCourseMatched: Boolean,
    activeRequestsCount: Int = 0,
    weeklyHoursLimit: Int = 32,
    onOpenRulesSheet: () -> Unit = {},
    backContentDescription: String = "Voltar",
    onBack: () -> Unit,
    onToggleCollapsed: () -> Unit,
    onOpenMatrixPicker: () -> Unit,
    onSelectOrientation: (Boolean) -> Unit,
    onRequestClear: () -> Unit
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val progressColor = accessibleTextColor(
        if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen,
        isDark,
        surfaceColor
    )
    val progressRatio = if (summary.totalGridHours > 0) {
        (summary.completedHours.toFloat() / summary.totalGridHours.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val semesterDisplay = activeSemester.replace('.', '/')

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .displayCutoutPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        color = surfaceColor,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation(2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (isCollapsed) 4.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCollapsed) 0.dp else 6.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val showInlineCollapsedLegend = isCollapsed && maxWidth >= 900.dp
                val compactLandscapeHeader = maxWidth < 720.dp
                val showSemesterPillInHeader = maxWidth >= 680.dp || !isCollapsed
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compactLandscapeHeader) 6.dp else 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(CircleShape)
                            .clickable(onClickLabel = backContentDescription, onClick = onBack)
                            .semantics {
                                role = Role.Button
                                contentDescription = backContentDescription
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.size(34.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Título limpo clicável para trocar matriz + % conclusão + pílula de semestre
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Selecionar matriz curricular",
                                onClick = onOpenMatrixPicker
                            )
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Selecionar matriz curricular. Atual: ${matrix.courseName}, ${summary.completionPercent}% concluído, semestre $semesterDisplay"
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (compactLandscapeHeader) matrix.courseName else "Grade Dinâmica · ${matrix.courseName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = "${summary.completionPercent}%",
                            style = MaterialTheme.typography.labelMedium.tabularNums(),
                            fontWeight = FontWeight.Bold,
                            color = progressColor,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (showSemesterPillInHeader) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = semesterDisplay,
                                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (showInlineCollapsedLegend) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactLegendDot(
                                color = if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen,
                                label = "Concluída"
                            )
                            CompactLegendDot(
                                color = MaterialTheme.colorScheme.primary,
                                label = "Cursando"
                            )
                            CompactLegendDot(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                label = "Disponível"
                            )
                            CompactLegendDot(
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                label = "Bloqueada"
                            )
                        }
                    }

                    CollapseArrowIconButton(
                        isCollapsed = isCollapsed,
                        size = 34.dp,
                        onClick = onToggleCollapsed
                    )

                    DynamicGridRulesPill(
                        activeRequestsCount = activeRequestsCount,
                        weeklyHoursLimit = weeklyHoursLimit,
                        isDark = isDark,
                        onClick = onOpenRulesSheet
                    )

                    DynamicGridOverflowMenu(
                        isHorizontal = isHorizontal,
                        completedCount = summary.completedCount,
                        onSelectOrientation = onSelectOrientation,
                        onRequestClear = onRequestClear
                    )
                }
            }

            AnimatedVisibility(
                visible = !isCollapsed,
                enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
                exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "${summary.completedHours}/${summary.totalGridHours}h (${summary.completionPercent}%) · ${summary.completedCount}/${summary.totalCount} · Compl./TCC ${matrix.requiredActivitiesHours}h · Curso ${matrix.totalCourseHours}h",
                            style = MaterialTheme.typography.labelMedium.tabularNums(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2
                        )
                        val animatedProgressRatio by animateFloatAsState(
                            targetValue = progressRatio,
                            animationSpec = CampusMotion.emphasizedTween(reduceMotion),
                            label = "DynamicGridProgressRatio"
                        )
                        val animatedProgressColor by animateColorAsState(
                            targetValue = progressColor,
                            animationSpec = CampusMotion.standardTween(reduceMotion),
                            label = "DynamicGridProgressColor"
                        )
                        LinearProgressIndicator(
                            progress = { animatedProgressRatio },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = animatedProgressColor,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        DynamicGridLegendRow(
                            isDark = isDark,
                            highContrast = highContrast
                        )
                        if (!autoMatchNote.isNullOrBlank()) {
                            Text(
                                text = autoMatchNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAutoCourseMatched) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                maxLines = if (isAutoCourseMatched) 1 else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DynamicGridRulesPill(
    activeRequestsCount: Int,
    weeklyHoursLimit: Int,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasRequests = activeRequestsCount > 0
    val (amberText, amberBg) = amberBadgeColors(isDark)
    val bgColor = if (hasRequests) amberBg else MaterialTheme.colorScheme.surfaceContainerHigh
    val fgColor = if (hasRequests) amberText else MaterialTheme.colorScheme.onSurface
    val borderColor = if (hasRequests) amberText.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant
    val label = if (hasRequests) "Requerimentos · $activeRequestsCount" else "Regras · ${weeklyHoursLimit}h"

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics {
                role = Role.Button
                contentDescription = label
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.tabularNums(),
                fontWeight = FontWeight.Bold,
                color = fgColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun CompactLegendDot(
    color: androidx.compose.ui.graphics.Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun DynamicGridSummaryCard(
    matrix: DynamicCurriculumMatrix,
    summary: DynamicGridSummary,
    isHorizontal: Boolean,
    isCollapsed: Boolean,
    onToggleCollapsed: () -> Unit,
    onOpenMatrixPicker: () -> Unit,
    onSelectOrientation: (Boolean) -> Unit,
    onRequestClear: () -> Unit,
    controlHeight: Dp,
    autoMatchNote: String?,
    isAutoCourseMatched: Boolean,
    isDark: Boolean,
    largeTouchTargets: Boolean,
    highContrast: Boolean,
    reduceMotion: Boolean,
    activeRequestsCount: Int = 0,
    weeklyHoursLimit: Int = 32,
    onOpenRulesSheet: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    @Suppress("UNUSED_VARIABLE")
    val unusedControlHeight = controlHeight
    val surfaceColor = MaterialTheme.colorScheme.surface
    val arrowButtonSize = if (largeTouchTargets) 44.dp else 36.dp
    val progressRatio = if (summary.totalGridHours > 0) {
        (summary.completedHours.toFloat() / summary.totalGridHours.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val progressColor = accessibleTextColor(
        if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen,
        isDark,
        surfaceColor
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(if (isCollapsed) 18.dp else CampusCardRadius),
        color = surfaceColor,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (isCollapsed) 14.dp else 16.dp,
                    vertical = if (isCollapsed) 10.dp else 12.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isCollapsed) 0.dp else 10.dp)
        ) {
            if (isCollapsed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${summary.completedHours}/${summary.totalGridHours}h (${summary.completionPercent}%) · ${summary.completedCount}/${summary.totalCount} disc.",
                            style = MaterialTheme.typography.labelLarge.tabularNums(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = { progressRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = progressColor,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                    }

                    CollapseArrowIconButton(
                        isCollapsed = true,
                        size = arrowButtonSize,
                        onClick = onToggleCollapsed
                    )

                    DynamicGridOverflowMenu(
                        isHorizontal = isHorizontal,
                        completedCount = summary.completedCount,
                        onSelectOrientation = onSelectOrientation,
                        onRequestClear = onRequestClear
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        MatrixSelectorDropdownChip(
                            height = arrowButtonSize,
                            compactLabel = "${matrix.courseName} · ${matrix.curriculumLabel}",
                            onClick = onOpenMatrixPicker
                        )
                    }

                    CollapseArrowIconButton(
                        isCollapsed = false,
                        size = arrowButtonSize,
                        onClick = onToggleCollapsed
                    )

                    DynamicGridOverflowMenu(
                        isHorizontal = isHorizontal,
                        completedCount = summary.completedCount,
                        onSelectOrientation = onSelectOrientation,
                        onRequestClear = onRequestClear
                    )
                }
            }

            AnimatedVisibility(
                visible = !isCollapsed,
                enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
                exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "${summary.completedHours}/${summary.totalGridHours}h da grade (${summary.completionPercent}%) · ${summary.completedCount}/${summary.totalCount} disc.",
                            style = MaterialTheme.typography.labelLarge.tabularNums(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Grade: ${summary.totalGridHours}h · Compl./TCC: ${matrix.requiredActivitiesHours}h · Total curso: ${matrix.totalCourseHours}h",
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearProgressIndicator(
                            progress = { progressRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = progressColor,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                        if (!autoMatchNote.isNullOrBlank()) {
                            Text(
                                text = autoMatchNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAutoCourseMatched) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                maxLines = if (isAutoCourseMatched) 1 else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            DynamicGridLegendRow(
                                isDark = isDark,
                                highContrast = highContrast
                            )
                        }
                        DynamicGridRulesPill(
                            activeRequestsCount = activeRequestsCount,
                            weeklyHoursLimit = weeklyHoursLimit,
                            isDark = isDark,
                            onClick = onOpenRulesSheet,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
