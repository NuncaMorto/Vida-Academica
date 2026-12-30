package br.ufop.campus.ui.curriculum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.designsystem.CampusAccordionChevronCapsule
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSegmentedControl
import br.ufop.campus.ui.theme.DepartmentMathBlue
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums

@Composable
internal fun CurriculumSearchAndModeBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    groupMode: MatrixGroupMode,
    onGroupModeChange: (MatrixGroupMode) -> Unit,
    minTouchTarget: Dp
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Buscar código, nome ou departamento...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null
                )
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.size(minTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Limpar busca"
                        )
                    }
                }
            } else {
                null
            },
            singleLine = true,
            shape = CampusRadius.InputShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )
        )

        CampusSegmentedControl(
            items = MatrixGroupMode.entries,
            selectedItem = groupMode,
            onSelect = onGroupModeChange,
            label = { it.label }
        )
    }
}

@Composable
internal fun CurriculumNoSearchResultsCard(
    searchQuery: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        Text(
            text = "Nenhum componente encontrado para \"$searchQuery\".",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp)
        )
    }
}

internal fun LazyListScope.matrixAccordionSectionItems(
    groupKey: String,
    title: String,
    subjects: List<EvaluatedSubject>,
    isDepartmentGroup: Boolean,
    isConsultationMode: Boolean,
    isExpanded: Boolean,
    isDark: Boolean,
    minTouchTarget: Dp,
    onToggleExpand: () -> Unit,
    onSelectSubject: (EvaluatedSubject) -> Unit,
    reduceMotion: Boolean = false
) {
    item(
        key = "${groupKey}_grouped_card",
        contentType = "matrix_accordion_group"
    ) {
        MatrixAccordionGroup(
            title = title,
            subjects = subjects,
            isDepartmentGroup = isDepartmentGroup,
            isConsultationMode = isConsultationMode,
            isExpanded = isExpanded,
            isDark = isDark,
            reduceMotion = reduceMotion,
            minTouchTarget = minTouchTarget,
            onToggleExpand = onToggleExpand,
            onSelectSubject = onSelectSubject
        )
    }
}

@Composable
internal fun MatrixAccordionGroup(
    title: String,
    subjects: List<EvaluatedSubject>,
    isDepartmentGroup: Boolean,
    isConsultationMode: Boolean,
    isExpanded: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    minTouchTarget: Dp,
    onToggleExpand: () -> Unit,
    onSelectSubject: (EvaluatedSubject) -> Unit
) {
    val totalCha = remember(subjects) { subjects.sumOf { it.subject.cha } }
    val deptColor = if (isDepartmentGroup) departmentColorFor(title) else DepartmentMathBlue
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
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = minTouchTarget)
                    .semantics(mergeDescendants = true) {
                        heading()
                        stateDescription = if (isExpanded) "Expandido" else "Recolhido"
                    }
                    .clickable(
                        interactionSource = headerInteractionSource,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = if (isExpanded) "Recolher $title" else "Expandir $title",
                        onClick = onToggleExpand
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isDepartmentGroup) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(deptColor)
                        )
                    }
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val totalClockHours = remember(subjects) {
                            subjects.sumOf { resolveMatrixSubjectDisplayClockHours(it.subject.chs, it.subject.cha) }
                        }
                        Text(
                            text = "${subjects.size} componentes · ${formatHoursPtBr(totalClockHours)}h (${formatHoursPtBr(totalCha)}h/a)",
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                CampusAccordionChevronCapsule(
                    expanded = isExpanded,
                    interactionSource = headerInteractionSource,
                    reduceMotion = reduceMotion
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
                exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    subjects.forEach { item ->
                        MatrixSubjectRow(
                            evaluated = item,
                            isConsultationMode = isConsultationMode,
                            isDark = isDark,
                            minTouchTarget = minTouchTarget,
                            onClick = { onSelectSubject(item) }
                        )
                    }
                }
            }
        }
    }
}

internal fun formatWeeklyHoursPtBr(weeklyTheory: Int, weeklyPractice: Int): String {
    val theoryLabel = if (weeklyTheory == 1) "teórica" else "teóricas"
    val practiceLabel = if (weeklyPractice == 1) "prática" else "práticas"
    return "$weeklyTheory $theoryLabel · $weeklyPractice $practiceLabel/sem."
}

@Composable
internal fun MatrixSubjectRow(
    evaluated: EvaluatedSubject,
    isConsultationMode: Boolean,
    isDark: Boolean,
    minTouchTarget: Dp,
    onClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") shape: androidx.compose.ui.graphics.Shape = CampusRadius.ControlShape
) {
    val subject = evaluated.subject
    val deptColor = departmentColorFor(subject.departmentCode)
    val displaySubjectName = normalizeCurriculumDisplayName(subject.name)
    val clockHours = resolveMatrixSubjectDisplayClockHours(subject.chs, subject.cha)

    val (statusLabel, statusColor) = when (evaluated.status) {
        SubjectProgressStatus.APPROVED -> "✓ Aprovada" to accessibleTextColor(StatusAttendingGreen, isDark)
        SubjectProgressStatus.IN_PROGRESS -> "● Cursando" to accessibleTextColor(DepartmentMathBlue, isDark)
        SubjectProgressStatus.AVAILABLE -> "Pendente" to MaterialTheme.colorScheme.onSurfaceVariant
        SubjectProgressStatus.BLOCKED_PREREQ -> "Pré-req." to accessibleTextColor(StatusCancelledAmber, isDark)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minTouchTarget)
            .clip(CampusRadius.ControlShape)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(deptColor)
                )
                Text(
                    text = "${subject.code} · ${subject.departmentCode} · ${clockHours}h",
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = displaySubjectName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            val weeklyHoursText = formatWeeklyHoursPtBr(subject.weeklyTheory, subject.weeklyPractice)
            if (isConsultationMode) {
                val consultInfo = buildString {
                    append(subject.type)
                    if (subject.weeklyTheory > 0 || subject.weeklyPractice > 0) {
                        append(" · $weeklyHoursText")
                    }
                    if (subject.prerequisites.isNotEmpty()) {
                        append(" · Pré-req: ${subject.prerequisites.joinToString(", ")}")
                    }
                }
                Text(
                    text = consultInfo,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (evaluated.status == SubjectProgressStatus.BLOCKED_PREREQ && evaluated.missingPrerequisites.isNotEmpty()) {
                Text(
                    text = "Falta pré-req: ${evaluated.missingPrerequisites.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accessibleTextColor(StatusCancelledAmber, isDark),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (subject.weeklyTheory > 0 || subject.weeklyPractice > 0) {
                Text(
                    text = "${subject.type} · $weeklyHoursText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!isConsultationMode) {
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (evaluated.status == SubjectProgressStatus.APPROVED || evaluated.status == SubjectProgressStatus.IN_PROGRESS) {
                    FontWeight.SemiBold
                } else {
                    FontWeight.Medium
                },
                color = statusColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
