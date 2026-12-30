package br.ufop.campus.ui.studies

import androidx.compose.animation.AnimatedContent
import br.ufop.campus.ui.designsystem.CampusMotion

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.ui.activities.ActivitiesPlaceholderScreen
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import br.ufop.campus.ui.designsystem.CampusHeaderIconAction
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.disciplines.DisciplinesScreen
import br.ufop.campus.ui.theme.CampusWindowWidthClass
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusAdaptiveLayout
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.timetable.TimetableDisplayedHeaderState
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
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null,
    isTimetableVisibleInForeground: Boolean = selectedSegment == StudiesSegment.TIMETABLE,
    onHeaderBoundsPositioned: ((Rect) -> Unit)? = null
) {
    val adaptive = LocalCampusAdaptiveLayout.current
    val a11y = LocalCampusAccessibility.current.settings
    val minTouchTarget = campusTouchTargetSize()
    val mutationVersion by repository.mutationVersion.collectAsStateWithLifecycle()

    val activeSemester = remember(mutationVersion) {
        repository.getStudentProfile().activeSemester.ifBlank { "2026.2" }
    }
    val subjectsCount = remember(mutationVersion, activeSemester, selectedSegment) {
        if (selectedSegment == StudiesSegment.SUBJECTS || selectedSegment == StudiesSegment.TIMETABLE) {
            runCatching { repository.listDisciplines(semester = activeSemester, departmentId = null).size }.getOrDefault(0)
        } else {
            0
        }
    }
    val timetableDaysCount = remember(mutationVersion, activeSemester, selectedSegment) {
        if (selectedSegment == StudiesSegment.TIMETABLE) {
            runCatching {
                val hasSaturday = repository.getWeeklyTimetable(semester = activeSemester)
                    .rows.any { row -> row.cellsByDay[6] != null }
                if (hasSaturday) 6 else 5
            }.getOrDefault(5)
        } else {
            5
        }
    }
    val pendingAssessmentsCount = remember(mutationVersion, activeSemester, selectedSegment) {
        if (selectedSegment == StudiesSegment.ACTIVITIES) {
            runCatching {
                repository.listAllAssessments(semester = activeSemester, kindFilter = null)
                    .count { !it.assessment.completed }
            }.getOrDefault(0)
        } else {
            0
        }
    }

    var addCourseNonce by remember { mutableIntStateOf(0) }
    var addDeadlineNonce by remember { mutableIntStateOf(0) }
    var shareTimetableNonce by remember { mutableIntStateOf(0) }
    var displayedTimetableHeader by remember { mutableStateOf<TimetableDisplayedHeaderState?>(null) }

    val handleSelectSegment: (StudiesSegment) -> Unit = { next ->
        addCourseNonce = 0
        addDeadlineNonce = 0
        shareTimetableNonce = 0
        onSelectSegment(next)
    }

    LaunchedEffect(selectedSegment) {
        addCourseNonce = 0
        addDeadlineNonce = 0
        shareTimetableNonce = 0
    }

    val headerSubtitle = when (selectedSegment) {
        StudiesSegment.SUBJECTS -> when (subjectsCount) {
            0 -> "$activeSemester · Matérias"
            1 -> "$activeSemester · 1 matéria"
            else -> "$activeSemester · $subjectsCount matérias"
        }
        StudiesSegment.ACTIVITIES -> if (pendingAssessmentsCount == 1) {
            "$activeSemester · 1 prazo pendente"
        } else {
            "$activeSemester · $pendingAssessmentsCount prazos pendentes"
        }
        StudiesSegment.TIMETABLE -> {
            val header = displayedTimetableHeader
            val sem = header?.semester?.ifBlank { activeSemester } ?: activeSemester
            val friend = header?.friendName?.takeIf { it.isNotBlank() }
            if (friend != null) {
                "Grade de $friend · $sem"
            } else {
                when (subjectsCount) {
                    0 -> "$sem · Grade semanal"
                    1 -> "$sem · 1 matéria"
                    else -> "$sem · $subjectsCount matérias"
                }
            }
        }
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
                    top = if (a11y.largeTouchTargets) 14.dp else 10.dp,
                    bottom = CampusSpacing.Xs
                )
                .then(
                    if (onHeaderBoundsPositioned != null) {
                        Modifier.onGloballyPositioned { coords ->
                            onHeaderBoundsPositioned(coords.boundsInRoot())
                        }
                    } else {
                        Modifier
                    }
                ),
            verticalArrangement = Arrangement.spacedBy(if (a11y.largeTouchTargets) CampusSpacing.Md else CampusSpacing.Sm)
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
                    StudiesSegment.TIMETABLE -> {
                        {
                            StudiesHeaderActionButton(
                                icon = Icons.Outlined.Share,
                                contentDescription = "Compartilhar grade",
                                minTouchTarget = minTouchTarget,
                                onClick = { shareTimetableNonce += 1 }
                            )
                        }
                    }
                }
            )

            StudiesSegmentedSelector(
                selectedSegment = selectedSegment,
                minTouchTarget = minTouchTarget,
                onSelectSegment = handleSelectSegment
            )
        }

        AnimatedContent(
            targetState = selectedSegment,
            transitionSpec = {
                CampusMotion.directionalTabTransform(
                    reduceMotion = a11y.reduceMotion,
                    forward = targetState.ordinal >= initialState.ordinal
                )
            },
            label = "StudiesSegmentContent",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { activeSegment ->
            when (activeSegment) {
                StudiesSegment.SUBJECTS -> {
                    DisciplinesScreen(
                        repository = repository,
                        embeddedInStudies = true,
                        addCourseNonce = addCourseNonce,
                        onAddCourseConsumed = { addCourseNonce = 0 },
                        onOpenLocationInMap = onOpenLocationInMap
                    )
                }
                StudiesSegment.ACTIVITIES -> {
                    ActivitiesPlaceholderScreen(
                        repository = repository,
                        embeddedInStudies = true,
                        addDeadlineNonce = addDeadlineNonce,
                        onAddDeadlineConsumed = { addDeadlineNonce = 0 },
                        onOpenLocationInMap = onOpenLocationInMap
                    )
                }
                StudiesSegment.TIMETABLE -> {
                    TimetableModalScreen(
                        repository = repository,
                        onDismiss = { handleSelectSegment(StudiesSegment.SUBJECTS) },
                        isEmbedded = true,
                        isVisibleInForeground = isTimetableVisibleInForeground &&
                            activeSegment == StudiesSegment.TIMETABLE,
                        onOpenLocationInMap = onOpenLocationInMap,
                        initialFriendId = pendingTimetableFriendId,
                        onInitialFriendConsumed = onConsumeTimetableFriend,
                        shareTriggerNonce = shareTimetableNonce,
                        onShareTriggerConsumed = { shareTimetableNonce = 0 },
                        onDisplayedHeaderChanged = { displayedTimetableHeader = it }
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
    StudiesHeaderActionButton(
        icon = Icons.Rounded.Add,
        contentDescription = contentDescription,
        minTouchTarget = minTouchTarget,
        onClick = onClick
    )
}

@Composable
private fun StudiesHeaderActionButton(
    icon: ImageVector,
    contentDescription: String,
    minTouchTarget: Dp,
    onClick: () -> Unit
) {
    CampusHeaderIconAction(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick
    )
}

private val STUDIES_SEGMENT_SPRING_SPEC = spring<Float>(dampingRatio = 0.80f, stiffness = 420f)

@Composable
private fun StudiesSegmentedSelector(
    selectedSegment: StudiesSegment,
    minTouchTarget: Dp,
    onSelectSegment: (StudiesSegment) -> Unit,
    modifier: Modifier = Modifier
) {
    val segments = StudiesSegment.entries
    val segmentCount = segments.size
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val a11y = LocalCampusAccessibility.current.settings
    val isDark = LocalCampusThemeController.current.isDark
    val reduceMotion = a11y.reduceMotion
    val highContrast = a11y.highContrastMode

    val trackBg = if (highContrast) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.82f else 0.72f)
    }
    val pillBg = MaterialTheme.colorScheme.surface
    val selectedContentColor = campusAccentTextColor()
    val innerRadius = RoundedCornerShape(8.dp)

    val selectedIndex = segments.indexOf(selectedSegment).coerceAtLeast(0)
    var isDragging by remember { mutableStateOf(false) }
    var dragIndexFloat by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    var hoveredIndex by remember { mutableIntStateOf(selectedIndex) }
    val currentSelectedSegment by rememberUpdatedState(selectedSegment)
    val currentOnSelectSegment by rememberUpdatedState(onSelectSegment)
    val visualSelectedSegment = if (isDragging) {
        segments[hoveredIndex.coerceIn(0, segmentCount - 1)]
    } else {
        selectedSegment
    }

    val animatedIndexState = animateFloatAsState(
        targetValue = if (isDragging) dragIndexFloat else selectedIndex.toFloat(),
        animationSpec = if (reduceMotion || isDragging) snap() else STUDIES_SEGMENT_SPRING_SPEC,
        label = "StudiesSegmentPillSlideIndex"
    )
    val targetPillScale = if (isDragging && !reduceMotion) 1.04f else 1f
    val pillScaleState = animateFloatAsState(
        targetValue = targetPillScale,
        animationSpec = if (reduceMotion) snap() else STUDIES_SEGMENT_SPRING_SPEC,
        label = "StudiesSegmentPillScale"
    )

    val visualPillHeight = if (a11y.largeTouchTargets) minTouchTarget.coerceAtLeast(48.dp) else 38.dp
    val trackPadding = 4.dp
    val visualTrackHeight = visualPillHeight + trackPadding * 2
    val interactiveHeight = maxOf(minTouchTarget.coerceAtLeast(48.dp), visualTrackHeight)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(interactiveHeight),
        contentAlignment = Alignment.Center
    ) {
        val gapDp = CampusSpacing.Xs
        val gapPx = with(density) { gapDp.toPx() }
        val padPx = with(density) { trackPadding.toPx() }
        val innerWidthPx = (constraints.maxWidth.toFloat() - padPx * 2f).coerceAtLeast(0f)
        val slotWidthPx = ((innerWidthPx - gapPx * (segmentCount - 1)) / segmentCount).coerceAtLeast(0f)
        val slotWidthDp = with(density) { slotWidthPx.toDp() }
        val rtlSign = if (isRtl) -1f else 1f

        // Fundo visual compacto do segmentado elevado (Rodada 3 · Opção A: radius 12 / 8)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(visualTrackHeight),
            shape = CampusRadius.ControlShape,
            color = trackBg,
            border = if (highContrast) {
                campusCardBorder(strokeWidth = 1.5.dp)
            } else {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(trackPadding)
            ) {
                Surface(
                    modifier = Modifier
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val currentIndex = if (isDragging) dragIndexFloat else animatedIndexState.value
                            translationX = rtlSign * currentIndex * (slotWidthPx + gapPx)
                            val s = pillScaleState.value
                            scaleX = s
                            scaleY = s
                        },
                    shape = innerRadius,
                    color = pillBg,
                    shadowElevation = campusCardElevation(1.dp),
                    border = if (highContrast) {
                        campusCardBorder(1.5.dp)
                    } else if (isDark) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    } else {
                        null
                    }
                ) {}
            }
        }

        // Camada interativa com alvo tátil real >= 48dp (arraste horizontal + toque por aba)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = trackPadding)
                .pointerInput(innerWidthPx, slotWidthPx, gapPx, segmentCount, isRtl) {
                    val stepPx = slotWidthPx + gapPx
                    if (stepPx <= 0f || segmentCount <= 0) return@pointerInput
                    fun computeIndexFloat(x: Float): Float {
                        val visualX = if (isRtl) innerWidthPx - x else x
                        return ((visualX - slotWidthPx / 2f) / stepPx)
                            .coerceIn(0f, (segmentCount - 1).toFloat())
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            val idxFloat = computeIndexFloat(startOffset.x)
                            val idx = idxFloat.roundToInt().coerceIn(0, segmentCount - 1)
                            dragIndexFloat = idxFloat
                            hoveredIndex = idx
                            isDragging = true
                            if (segments[idx] != currentSelectedSegment) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val idxFloat = computeIndexFloat(change.position.x)
                            val idx = idxFloat.roundToInt().coerceIn(0, segmentCount - 1)
                            dragIndexFloat = idxFloat
                            if (idx != hoveredIndex) {
                                hoveredIndex = idx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            val targetSegment = segments[hoveredIndex.coerceIn(0, segmentCount - 1)]
                            isDragging = false
                            currentOnSelectSegment(targetSegment)
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                }
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gapDp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                segments.forEach { segment ->
                    val isVisuallySelected = visualSelectedSegment == segment
                    val isSemanticallySelected = selectedSegment == segment
                    val itemColor by animateColorAsState(
                        targetValue = if (isVisuallySelected) {
                            selectedContentColor
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = if (reduceMotion) snap() else spring(),
                        label = "StudiesSegmentContent_${segment.name}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .minimumInteractiveComponentSize()
                            .clip(innerRadius)
                            .semantics {
                                selected = isSemanticallySelected
                                contentDescription = "Seção ${segment.label}"
                            }
                            .clickable(
                                role = Role.Tab,
                                onClick = { onSelectSegment(segment) }
                            )
                            .padding(horizontal = CampusSpacing.Sm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = segment.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isVisuallySelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = itemColor,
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
