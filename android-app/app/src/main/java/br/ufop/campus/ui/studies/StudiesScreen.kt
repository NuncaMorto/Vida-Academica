package br.ufop.campus.ui.studies

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.ui.activities.ActivitiesPlaceholderScreen
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.disciplines.DisciplinesScreen
import br.ufop.campus.ui.theme.CampusWindowWidthClass
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.timetable.TimetableModalScreen

enum class StudiesSegment(val label: String) {
    SUBJECTS("Matérias"),
    ACTIVITIES("Atividades"),
    TIMETABLE("Grade")
}

@Composable
fun StudiesScreen(
    repository: CampusCoreRepository,
    selectedSegment: StudiesSegment,
    onSelectSegment: (StudiesSegment) -> Unit,
    modifier: Modifier = Modifier,
    pendingTimetableFriendId: String? = null,
    onConsumeTimetableFriend: () -> Unit = {},
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null
) {
    val adaptive = LocalCampusAdaptiveLayout.current
    val a11y = LocalCampusAccessibility.current.settings
    val minTouchTarget = campusTouchTargetSize()
    val mutationVersion by repository.mutationVersion.collectAsState()

    val activeSemester = remember(mutationVersion) {
        repository.getStudentProfile().activeSemester.ifBlank { "2026.2" }
    }
    val pendingAssessmentsCount = remember(mutationVersion, activeSemester) {
        if (selectedSegment == StudiesSegment.ACTIVITIES) {
            runCatching {
                repository.listAllAssessments(semester = activeSemester, kindFilter = null)
                    .count { !it.assessment.completed }
            }.getOrDefault(0)
        } else {
            0
        }
    }

    var addCourseNonce by rememberSaveable { mutableIntStateOf(0) }
    var addDeadlineNonce by rememberSaveable { mutableIntStateOf(0) }

    val headerSubtitle = when (selectedSegment) {
        StudiesSegment.SUBJECTS -> "Semestre $activeSemester · Matérias"
        StudiesSegment.ACTIVITIES -> if (pendingAssessmentsCount == 1) {
            "Semestre $activeSemester · 1 prazo pendente"
        } else {
            "Semestre $activeSemester · $pendingAssessmentsCount prazos pendentes"
        }
        StudiesSegment.TIMETABLE -> "Semestre $activeSemester · Grade semanal"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (adaptive.widthClass != CampusWindowWidthClass.COMPACT) {
                        Modifier
                            .widthIn(max = 960.dp)
                            .fillMaxWidth()
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )
                .padding(
                    start = CampusSpacing.Xl,
                    end = CampusSpacing.Xl,
                    top = if (a11y.largeTouchTargets) 18.dp else 14.dp,
                    bottom = CampusSpacing.Xs
                ),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            CampusPageHeader(
                title = "Estudos",
                subtitle = headerSubtitle,
                trailingAction = when (selectedSegment) {
                    StudiesSegment.SUBJECTS -> {
                        {
                            StudiesAddActionButton(
                                contentDescription = "Adicionar disciplina",
                                minTouchTarget = minTouchTarget,
                                onClick = { addCourseNonce += 1 }
                            )
                        }
                    }
                    StudiesSegment.ACTIVITIES -> {
                        {
                            StudiesAddActionButton(
                                contentDescription = "Novo prazo",
                                minTouchTarget = minTouchTarget,
                                onClick = { addDeadlineNonce += 1 }
                            )
                        }
                    }
                    StudiesSegment.TIMETABLE -> null
                }
            )

            StudiesSegmentedSelector(
                selectedSegment = selectedSegment,
                minTouchTarget = minTouchTarget,
                onSelectSegment = onSelectSegment
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (selectedSegment) {
                StudiesSegment.SUBJECTS -> {
                    DisciplinesScreen(
                        repository = repository,
                        embeddedInStudies = true,
                        addCourseNonce = addCourseNonce,
                        onOpenLocationInMap = onOpenLocationInMap
                    )
                }
                StudiesSegment.ACTIVITIES -> {
                    ActivitiesPlaceholderScreen(
                        repository = repository,
                        embeddedInStudies = true,
                        addDeadlineNonce = addDeadlineNonce,
                        onOpenLocationInMap = onOpenLocationInMap
                    )
                }
                StudiesSegment.TIMETABLE -> {
                    TimetableModalScreen(
                        repository = repository,
                        onDismiss = { onSelectSegment(StudiesSegment.SUBJECTS) },
                        isEmbedded = true,
                        onOpenLocationInMap = onOpenLocationInMap,
                        initialFriendId = pendingTimetableFriendId,
                        onInitialFriendConsumed = onConsumeTimetableFriend
                    )
                }
            }
        }
    }
}

@Composable
private fun StudiesAddActionButton(
    contentDescription: String,
    minTouchTarget: Dp,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .defaultMinSize(minWidth = minTouchTarget, minHeight = minTouchTarget)
            .clip(CircleShape)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        border = campusCardBorder()
    ) {
        Box(
            modifier = Modifier.size(minTouchTarget),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun StudiesSegmentedSelector(
    selectedSegment: StudiesSegment,
    minTouchTarget: Dp,
    onSelectSegment: (StudiesSegment) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CampusRadius.ChipShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = campusCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CampusSpacing.Xs),
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudiesSegment.entries.forEach { segment ->
                val isSelected = segment == selectedSegment
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = minTouchTarget)
                        .clip(CampusRadius.ChipShape)
                        .semantics {
                            selected = isSelected
                            role = Role.Tab
                            contentDescription = "Seção ${segment.label}"
                        }
                        .clickable { onSelectSegment(segment) },
                    shape = CampusRadius.ChipShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                    },
                    contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(minTouchTarget)
                            .padding(horizontal = CampusSpacing.Sm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = segment.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
