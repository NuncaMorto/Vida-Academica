package br.ufop.campus.ui.curriculum

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.curriculum.DynamicCourseEvaluation
import br.ufop.campus.core.curriculum.DynamicCourseNode
import br.ufop.campus.core.curriculum.DynamicCourseStatus
import br.ufop.campus.core.curriculum.DynamicCurriculumMatrix
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums

@Composable
internal fun DynamicGridScrollableBoard(
    matrix: DynamicCurriculumMatrix,
    coursesByPeriod: Map<Int, List<DynamicCourseNode>>,
    completedCodes: Set<String>,
    courseEvaluations: Map<String, DynamicCourseEvaluation>,
    isHorizontal: Boolean,
    isDark: Boolean,
    highContrast: Boolean,
    fontScaleMultiplier: Float,
    bottomContentPadding: Dp,
    onCourseClick: (DynamicCourseNode) -> Unit,
    onPeriodClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()

    Box(
        modifier = modifier
            .clipToBounds()
            .verticalScroll(verticalScrollState)
    ) {
        Box(
            modifier = Modifier
                .horizontalScroll(horizontalScrollState)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding)
        ) {
            if (isHorizontal) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    for (period in 1..matrix.totalPeriods) {
                        val periodCourses = coursesByPeriod[period].orEmpty()
                        val doneInPeriod = periodCourses.count { it.code.uppercase() in completedCodes }
                        val periodClick = remember(period, onPeriodClick) { { onPeriodClick(period) } }
                        Column(
                            modifier = Modifier.width(136.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PeriodHeaderCard(
                                period = period,
                                completedCount = doneInPeriod,
                                totalCount = periodCourses.size,
                                isDark = isDark,
                                onClick = periodClick,
                                modifier = Modifier.fillMaxWidth()
                            )
                            periodCourses.forEach { course ->
                                val evaluation = courseEvaluations[course.code.trim().uppercase()]
                                val status = evaluation?.status ?: DynamicCourseStatus.AVAILABLE
                                val missingText = if (status == DynamicCourseStatus.LOCKED) {
                                    evaluation?.missingPrerequisites.orEmpty().joinToString(", ")
                                } else {
                                    ""
                                }
                                val courseClick = remember(course.code, onCourseClick) { { onCourseClick(course) } }
                                DynamicCourseCard(
                                    course = course,
                                    status = status,
                                    missingPrerequisitesText = missingText,
                                    isDark = isDark,
                                    highContrast = highContrast,
                                    fontScaleMultiplier = fontScaleMultiplier,
                                    onClick = courseClick
                                )
                            }
                        }
                    }
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (period in 1..matrix.totalPeriods) {
                        val periodCourses = coursesByPeriod[period].orEmpty()
                        val doneInPeriod = periodCourses.count { it.code.uppercase() in completedCodes }
                        val periodClick = remember(period, onPeriodClick) { { onPeriodClick(period) } }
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
                                    val evaluation = courseEvaluations[course.code.trim().uppercase()]
                                    val status = evaluation?.status ?: DynamicCourseStatus.AVAILABLE
                                    val missingText = if (status == DynamicCourseStatus.LOCKED) {
                                        evaluation?.missingPrerequisites.orEmpty().joinToString(", ")
                                    } else {
                                        ""
                                    }
                                    val courseClick = remember(course.code, onCourseClick) { { onCourseClick(course) } }
                                    DynamicCourseCard(
                                        course = course,
                                        status = status,
                                        missingPrerequisitesText = missingText,
                                        isDark = isDark,
                                        highContrast = highContrast,
                                        fontScaleMultiplier = fontScaleMultiplier,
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

@Composable
private fun PeriodHeaderCard(
    period: Int,
    completedCount: Int,
    totalCount: Int,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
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
        "${period}º Período, $completedCount de $totalCount disciplinas concluídas. Todas concluídas."
    } else {
        "${period}º Período, $completedCount de $totalCount disciplinas concluídas. Toque para concluir as disciplinas disponíveis deste período."
    }
    val shape = RoundedCornerShape(16.dp)

    Surface(
        modifier = modifier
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${period}º Período",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$completedCount/$totalCount",
                style = MaterialTheme.typography.labelSmall.tabularNums(),
                fontWeight = FontWeight.Bold,
                color = counterColor
            )
        }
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
    val shape = RoundedCornerShape(18.dp)

    Surface(
        modifier = Modifier
            .width(92.dp)
            .heightIn(min = 114.dp)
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${period}º Período",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "$completedCount/$totalCount",
                style = MaterialTheme.typography.titleSmall.tabularNums(),
                fontWeight = FontWeight.ExtraBold,
                color = counterColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${totalHours}h",
                style = MaterialTheme.typography.labelSmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
