package br.ufop.campus.ui.curriculum

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.curriculum.DynamicCourseEvaluation
import br.ufop.campus.core.curriculum.DynamicCourseNode
import br.ufop.campus.core.curriculum.DynamicCourseOverride
import br.ufop.campus.core.curriculum.DynamicCourseStatus
import br.ufop.campus.core.curriculum.DynamicCurriculumMatrix
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums

@Composable
internal fun DynamicGridScrollableBoard(
    matrix: DynamicCurriculumMatrix,
    coursesByPeriod: Map<Int, List<DynamicCourseNode>>,
    completedCodes: Set<String>,
    enrolledCodes: Set<String> = emptySet(),
    courseEvaluations: Map<String, DynamicCourseEvaluation>,
    courseOverrides: Map<String, DynamicCourseOverride> = emptyMap(),
    isHorizontal: Boolean,
    isDark: Boolean,
    highContrast: Boolean,
    fontScaleMultiplier: Float,
    bottomContentPadding: Dp,
    onCourseClick: (DynamicCourseNode) -> Unit,
    onCourseLongClick: (DynamicCourseNode) -> Unit = {},
    onPeriodClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()
    val currentEnrolledPeriod = remember(coursesByPeriod, enrolledCodes) {
        if (enrolledCodes.isEmpty()) {
            null
        } else {
            coursesByPeriod.entries
                .map { (period, courses) ->
                    period to courses.count { it.code.trim().uppercase() in enrolledCodes }
                }
                .filter { it.second > 0 }
                .maxByOrNull { it.second }
                ?.first
        }
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .verticalScroll(verticalScrollState)
    ) {
        Box(
            modifier = Modifier
                .horizontalScroll(horizontalScrollState)
                .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = bottomContentPadding)
        ) {
            if (isHorizontal) {
                var boardCoordinates by remember(matrix.id) { mutableStateOf<LayoutCoordinates?>(null) }
                val cardBoundsByCode = remember(matrix.id) { mutableStateMapOf<String, Rect>() }
                val completedLineColor = if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen
                val enrolledLineColor = MaterialTheme.colorScheme.primary
                val neutralLineColor = MaterialTheme.colorScheme.outlineVariant
                val prerequisiteEdges = remember(matrix) {
                    val periodByCode = matrix.courses.associate { it.code.trim().uppercase() to it.period }
                    matrix.courses.flatMap { target ->
                        val targetCode = target.code.trim().uppercase()
                        target.prerequisites
                            .map { it.trim().uppercase() }
                            .filter { prereq ->
                                val prereqPeriod = periodByCode[prereq]
                                prereqPeriod != null && target.period - prereqPeriod == 1
                            }
                            .map { prereq -> prereq to targetCode }
                    }
                }

                Box(
                    modifier = Modifier.onGloballyPositioned { coords ->
                        boardCoordinates = coords
                    }
                ) {
                    // Trilho visual de agrupamento por semestre + conectores de pré-requisitos entre colunas adjacentes
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val periodRailWidth = 2.dp.toPx()
                        for (period in 1..matrix.totalPeriods) {
                            val periodCourses = coursesByPeriod[period].orEmpty()
                            if (periodCourses.size < 2) continue
                            val rects = periodCourses.mapNotNull { course ->
                                cardBoundsByCode[course.code.trim().uppercase()]
                            }.sortedBy { it.top }
                            if (rects.size < 2) continue
                            val allDone = periodCourses.all { it.code.trim().uppercase() in completedCodes }
                            val isCurrent = currentEnrolledPeriod == period
                            val railColor = when {
                                allDone -> completedLineColor.copy(alpha = if (isDark) 0.44f else 0.36f)
                                isCurrent -> enrolledLineColor.copy(alpha = if (isDark) 0.50f else 0.38f)
                                else -> neutralLineColor.copy(alpha = if (isDark) 0.72f else 0.85f)
                            }
                            val first = rects.first()
                            val last = rects.last()
                            drawLine(
                                color = railColor,
                                start = Offset(first.center.x, first.center.y),
                                end = Offset(last.center.x, last.center.y),
                                strokeWidth = periodRailWidth,
                                cap = StrokeCap.Round
                            )
                        }

                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        val strokeWidth = 1.8.dp.toPx()
                        prerequisiteEdges.forEach { (fromCode, toCode) ->
                            val fromRect = cardBoundsByCode[fromCode] ?: return@forEach
                            val toRect = cardBoundsByCode[toCode] ?: return@forEach
                            val start = Offset(fromRect.right, fromRect.center.y)
                            val end = Offset(toRect.left, toRect.center.y)
                            val fromCompleted = fromCode in completedCodes
                            val toCompleted = toCode in completedCodes
                            val toEnrolled = toCode in enrolledCodes
                            val color = when {
                                toEnrolled && !toCompleted -> enrolledLineColor
                                fromCompleted && toCompleted -> completedLineColor
                                fromCompleted -> completedLineColor.copy(alpha = 0.65f)
                                else -> neutralLineColor
                            }
                            val pathEffect = if (fromCompleted || toEnrolled) null else dashEffect
                            val midX = (start.x + end.x) / 2f
                            val path = Path().apply {
                                moveTo(start.x, start.y)
                                cubicTo(
                                    midX, start.y,
                                    midX, end.y,
                                    end.x, end.y
                                )
                            }
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(
                                    width = strokeWidth,
                                    cap = StrokeCap.Round,
                                    pathEffect = pathEffect
                                )
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        for (period in 1..matrix.totalPeriods) {
                            val periodCourses = coursesByPeriod[period].orEmpty()
                            val doneInPeriod = periodCourses.count { it.code.uppercase() in completedCodes }
                            val isCurrentPeriod = currentEnrolledPeriod == period
                            val periodClick = remember(period, onPeriodClick) { { onPeriodClick(period) } }
                            Column(
                                modifier = Modifier.width(176.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PeriodHeaderCard(
                                    period = period,
                                    completedCount = doneInPeriod,
                                    totalCount = periodCourses.size,
                                    isCurrentPeriod = isCurrentPeriod,
                                    isDark = isDark,
                                    onClick = periodClick,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                periodCourses.forEach { course ->
                                    val upperCode = course.code.trim().uppercase()
                                    val evaluation = courseEvaluations[upperCode]
                                    val status = evaluation?.status ?: DynamicCourseStatus.AVAILABLE
                                    val missingText = if (status == DynamicCourseStatus.LOCKED) {
                                        evaluation?.missingPrerequisites.orEmpty().joinToString(", ")
                                    } else {
                                        ""
                                    }
                                    val courseClick = remember(course.code, onCourseClick) { { onCourseClick(course) } }
                                    val courseLongClick = remember(course.code, onCourseLongClick) { { onCourseLongClick(course) } }
                                    DynamicCourseCard(
                                        course = course,
                                        status = status,
                                        missingPrerequisitesText = missingText,
                                        isDark = isDark,
                                        highContrast = highContrast,
                                        fontScaleMultiplier = fontScaleMultiplier,
                                        isEnrolled = upperCode in enrolledCodes,
                                        unlockedByWaiver = evaluation?.unlockedByWaiver ?: false,
                                        exceedsConsecutivePeriods = evaluation?.exceedsConsecutivePeriods ?: false,
                                        consecutivePeriodWaived = evaluation?.consecutivePeriodWaived ?: false,
                                        courseOverride = courseOverrides[upperCode],
                                        modifier = Modifier.onGloballyPositioned { coords ->
                                            val root = boardCoordinates
                                            if (root != null && root.isAttached && coords.isAttached) {
                                                val topLeft = root.localPositionOf(coords, Offset.Zero)
                                                val rect = Rect(
                                                    left = topLeft.x,
                                                    top = topLeft.y,
                                                    right = topLeft.x + coords.size.width.toFloat(),
                                                    bottom = topLeft.y + coords.size.height.toFloat()
                                                )
                                                if (cardBoundsByCode[upperCode] != rect) {
                                                    cardBoundsByCode[upperCode] = rect
                                                }
                                            }
                                        },
                                        onLongClick = courseLongClick,
                                        onClick = courseClick
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val completedRailColor = if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen
                val enrolledRailColor = MaterialTheme.colorScheme.primary
                val neutralRailColor = MaterialTheme.colorScheme.outlineVariant

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (period in 1..matrix.totalPeriods) {
                        val periodCourses = coursesByPeriod[period].orEmpty()
                        val doneInPeriod = periodCourses.count { it.code.uppercase() in completedCodes }
                        val allDoneInPeriod = periodCourses.isNotEmpty() && doneInPeriod == periodCourses.size
                        val isCurrentPeriod = currentEnrolledPeriod == period
                        val periodClick = remember(period, onPeriodClick) { { onPeriodClick(period) } }
                        val rowRailColor = when {
                            allDoneInPeriod -> completedRailColor.copy(alpha = if (isDark) 0.44f else 0.36f)
                            isCurrentPeriod -> enrolledRailColor.copy(alpha = if (isDark) 0.50f else 0.38f)
                            else -> neutralRailColor.copy(alpha = if (isDark) 0.72f else 0.85f)
                        }
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (periodCourses.isNotEmpty()) {
                                Canvas(modifier = Modifier.matchParentSize()) {
                                    val centerY = size.height / 2f
                                    val startX = 38.dp.toPx()
                                    val endX = (size.width - 88.dp.toPx()).coerceAtLeast(startX)
                                    drawLine(
                                        color = rowRailColor,
                                        start = Offset(startX, centerY),
                                        end = Offset(endX, centerY),
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PeriodRowBadgeCard(
                                    period = period,
                                    completedCount = doneInPeriod,
                                    totalCount = periodCourses.size,
                                    totalHours = periodCourses.sumOf { it.workloadHours },
                                    isDark = isDark,
                                    onClick = periodClick
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    periodCourses.forEach { course ->
                                        val upperCode = course.code.trim().uppercase()
                                        val evaluation = courseEvaluations[upperCode]
                                        val status = evaluation?.status ?: DynamicCourseStatus.AVAILABLE
                                        val missingText = if (status == DynamicCourseStatus.LOCKED) {
                                            evaluation?.missingPrerequisites.orEmpty().joinToString(", ")
                                        } else {
                                            ""
                                        }
                                        val courseClick = remember(course.code, onCourseClick) { { onCourseClick(course) } }
                                        val courseLongClick = remember(course.code, onCourseLongClick) { { onCourseLongClick(course) } }
                                        DynamicCourseCard(
                                            course = course,
                                            status = status,
                                            missingPrerequisitesText = missingText,
                                            isDark = isDark,
                                            highContrast = highContrast,
                                            fontScaleMultiplier = fontScaleMultiplier,
                                            isEnrolled = upperCode in enrolledCodes,
                                            unlockedByWaiver = evaluation?.unlockedByWaiver ?: false,
                                            exceedsConsecutivePeriods = evaluation?.exceedsConsecutivePeriods ?: false,
                                            consecutivePeriodWaived = evaluation?.consecutivePeriodWaived ?: false,
                                            courseOverride = courseOverrides[upperCode],
                                            onLongClick = courseLongClick,
                                            onClick = courseClick
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodHeaderCard(
    period: Int,
    completedCount: Int,
    totalCount: Int,
    isCurrentPeriod: Boolean = false,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allDone = totalCount > 0 && completedCount == totalCount
    val greenColor = if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen
    val headerTextColor = when {
        isCurrentPeriod -> campusAccentTextColor()
        allDone -> greenColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val clickActionLabel = if (allDone) {
        "Verificar ${period}º período concluído"
    } else {
        "Concluir disciplinas disponíveis do ${period}º período"
    }
    val a11yDescription = if (allDone) {
        "${period}º Período, $completedCount de $totalCount disciplinas concluídas. Todas concluídas."
    } else {
        "${period}º Período, $completedCount de $totalCount disciplinas concluídas. Toque para concluir as disciplinas disponíveis deste período."
    }

    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClickLabel = clickActionLabel, onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = a11yDescription
                onClick(label = clickActionLabel) {
                    onClick()
                    true
                }
            }
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (isCurrentPeriod) "${period}° PERÍODO · ATUAL" else "${period}° PERÍODO",
            style = MaterialTheme.typography.labelSmall.copy(
                letterSpacing = 0.6.sp,
                fontWeight = if (isCurrentPeriod) FontWeight.Bold else FontWeight.SemiBold
            ),
            color = headerTextColor,
            maxLines = 1
        )
        Text(
            text = "$completedCount/$totalCount",
            style = MaterialTheme.typography.labelSmall.tabularNums(),
            fontWeight = FontWeight.SemiBold,
            color = headerTextColor.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun PeriodRowBadgeCard(
    period: Int,
    completedCount: Int,
    totalCount: Int,
    totalHours: Int,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val allDone = totalCount > 0 && completedCount == totalCount
    val container = if (allDone) {
        if (isDark) Color(0xFF173320) else Color(0xFFE0F2E2)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val greenCounterColor = accessibleTextColor(
        if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen,
        isDark,
        container
    )
    val counterColor = if (allDone) greenCounterColor else MaterialTheme.colorScheme.onSurface
    val clickActionLabel = if (allDone) {
        "Verificar ${period}º período concluído"
    } else {
        "Concluir disciplinas disponíveis do ${period}º período"
    }
    val a11yDescription = if (allDone) {
        "${period}º Período, $completedCount de $totalCount disciplinas concluídas, ${totalHours} horas. Todas concluídas."
    } else {
        "${period}º Período, $completedCount de $totalCount disciplinas concluídas, ${totalHours} horas. Toque para concluir as disciplinas disponíveis deste período."
    }
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = Modifier
            .width(76.dp)
            .heightIn(min = 74.dp)
            .minimumInteractiveComponentSize()
            .clip(shape)
            .clickable(onClickLabel = clickActionLabel, onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = a11yDescription
                onClick(label = clickActionLabel) {
                    onClick()
                    true
                }
            },
        shape = shape,
        color = container,
        border = if (allDone) {
            BorderStroke(1.dp, greenCounterColor.copy(alpha = 0.5f))
        } else {
            campusCardBorder()
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${period}º Per.",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "$completedCount/$totalCount",
                style = MaterialTheme.typography.titleSmall.tabularNums(),
                fontWeight = FontWeight.ExtraBold,
                color = counterColor,
                maxLines = 1
            )
        }
    }
}
