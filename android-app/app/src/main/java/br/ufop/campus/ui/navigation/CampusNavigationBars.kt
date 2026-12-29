package br.ufop.campus.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import kotlin.math.roundToInt

private val NAV_SPRING_SPEC = spring<Float>(dampingRatio = 0.80f, stiffness = 420f)

@Composable
internal fun FloatingVerticalCampusNavigationIsland(
    selectedTab: CampusTab,
    isDark: Boolean,
    reduceMotion: Boolean,
    avatarPath: String?,
    studentName: String,
    avatarRefreshKey: Any,
    trackTabBounds: Boolean,
    hasProfileUpdateBadge: Boolean = false,
    hasProfileSurveysBadge: Boolean = false,
    onSelectTab: (CampusTab) -> Unit,
    onTabPositioned: (CampusTab, Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = CampusTab.primaryTabs
    val tabCount = tabs.size
    val avatarBitmap = rememberCachedNavAvatarBitmap(avatarPath, avatarRefreshKey)
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val highContrast = LocalCampusAccessibility.current.settings.highContrastMode
    val capsuleBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    val capsuleBorder = campusCardBorder(strokeWidth = 2.dp)
    val pillBg = if (highContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val activeAccentText = campusAccentTextColor()
    val selectedContentColor = when {
        highContrast -> MaterialTheme.colorScheme.onPrimary
        isDark -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> activeAccentText
    }

    var lastPrimaryIndex by rememberSaveable {
        mutableIntStateOf(tabs.indexOf(selectedTab).coerceAtLeast(0))
    }
    val primaryIndex = tabs.indexOf(selectedTab)
    val isPrimarySelected = primaryIndex >= 0
    val targetPrimaryIndex = if (isPrimarySelected) primaryIndex else lastPrimaryIndex
    LaunchedEffect(primaryIndex) {
        if (primaryIndex >= 0) {
            lastPrimaryIndex = primaryIndex
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragIndexFloat by remember { mutableFloatStateOf(targetPrimaryIndex.toFloat()) }
    var hoveredIndex by remember { mutableIntStateOf(targetPrimaryIndex) }
    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val currentOnSelectTab by rememberUpdatedState(onSelectTab)
    val visualSelectedTab = if (isDragging) tabs[hoveredIndex.coerceIn(0, tabCount - 1)] else selectedTab

    val animatedIndexState = animateFloatAsState(
        targetValue = if (isDragging) dragIndexFloat else targetPrimaryIndex.toFloat(),
        animationSpec = if (reduceMotion || isDragging) snap() else NAV_SPRING_SPEC,
        label = "VerticalNavPillSlideIndex"
    )
    val pillAlphaState = animateFloatAsState(
        targetValue = if (isPrimarySelected) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "VerticalNavPillAlpha"
    )
    val targetPillScale = when {
        !isPrimarySelected -> 0.86f
        isDragging && !reduceMotion -> 1.04f
        else -> 1f
    }
    val pillScaleState = animateFloatAsState(
        targetValue = targetPillScale,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "VerticalNavPillScale"
    )

    val islandWidthDp = (74f * density.fontScale.coerceIn(1f, 1.35f)).dp
    Surface(
        modifier = modifier.width(islandWidthDp),
        shape = RoundedCornerShape(999.dp),
        color = capsuleBg,
        shadowElevation = if (isDark) 14.dp else 8.dp,
        tonalElevation = 0.dp,
        border = capsuleBorder
    ) {
        val itemHeightDp = (54f * density.fontScale.coerceIn(1f, 1.4f)).dp
        val gapDp = 4.dp
        val itemHeightPx = with(density) { itemHeightDp.toPx() }
        val gapPx = with(density) { gapDp.toPx() }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp, vertical = 8.dp)
                .pointerInput(itemHeightPx, gapPx, tabCount) {
                    val stepPx = itemHeightPx + gapPx
                    if (stepPx <= 0f || tabCount <= 0) return@pointerInput
                    fun computeIndexFloat(y: Float): Float {
                        return ((y - itemHeightPx / 2f) / stepPx)
                            .coerceIn(0f, (tabCount - 1).toFloat())
                    }
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            val idxFloat = computeIndexFloat(startOffset.y)
                            val idx = idxFloat.roundToInt().coerceIn(0, tabCount - 1)
                            dragIndexFloat = idxFloat
                            hoveredIndex = idx
                            isDragging = true
                            if (tabs[idx] != currentSelectedTab) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val idxFloat = computeIndexFloat(change.position.y)
                            val idx = idxFloat.roundToInt().coerceIn(0, tabCount - 1)
                            dragIndexFloat = idxFloat
                            if (idx != hoveredIndex) {
                                hoveredIndex = idx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            val targetTab = tabs[hoveredIndex.coerceIn(0, tabCount - 1)]
                            isDragging = false
                            currentOnSelectTab(targetTab)
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeightDp)
                    .graphicsLayer {
                        val currentIndex = if (isDragging) dragIndexFloat else animatedIndexState.value
                        translationY = currentIndex * (itemHeightPx + gapPx)
                        scaleX = pillScaleState.value
                        scaleY = pillScaleState.value
                        alpha = pillAlphaState.value
                    }
                    .clip(RoundedCornerShape(999.dp))
                    .background(pillBg)
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(gapDp)
            ) {
                tabs.forEach { tab ->
                    PrimaryNavTabItem(
                        tab = tab,
                        isSelected = visualSelectedTab == tab,
                        isSemanticallySelected = selectedTab == tab,
                        reduceMotion = reduceMotion,
                        highContrast = highContrast,
                        selectedContentColor = selectedContentColor,
                        avatarBitmap = avatarBitmap,
                        studentName = studentName,
                        trackTabBounds = trackTabBounds,
                        hasProfileUpdateBadge = hasProfileUpdateBadge,
                        hasProfileSurveysBadge = hasProfileSurveysBadge,
                        labelPrefix = "VerticalIsland",
                        onSelectTab = onSelectTab,
                        onTabPositioned = onTabPositioned,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = itemHeightDp)
                            .height(itemHeightDp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun FloatingCampusNavigationBar(
    selectedTab: CampusTab,
    isDark: Boolean,
    reduceMotion: Boolean,
    avatarPath: String?,
    studentName: String,
    avatarRefreshKey: Any,
    trackTabBounds: Boolean,
    hasProfileUpdateBadge: Boolean = false,
    hasProfileSurveysBadge: Boolean = false,
    onSelectTab: (CampusTab) -> Unit,
    onTabPositioned: (CampusTab, Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = CampusTab.primaryTabs
    val tabCount = tabs.size
    val avatarBitmap = rememberCachedNavAvatarBitmap(avatarPath, avatarRefreshKey)
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val highContrast = LocalCampusAccessibility.current.settings.highContrastMode
    val capsuleBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    val capsuleBorder = campusCardBorder(strokeWidth = 2.dp)
    val pillBg = if (highContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val activeAccentText = campusAccentTextColor()
    val selectedContentColor = when {
        highContrast -> MaterialTheme.colorScheme.onPrimary
        isDark -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> activeAccentText
    }

    var lastPrimaryIndex by rememberSaveable {
        mutableIntStateOf(tabs.indexOf(selectedTab).coerceAtLeast(0))
    }
    val primaryIndex = tabs.indexOf(selectedTab)
    val isPrimarySelected = primaryIndex >= 0
    val targetPrimaryIndex = if (isPrimarySelected) primaryIndex else lastPrimaryIndex
    LaunchedEffect(primaryIndex) {
        if (primaryIndex >= 0) {
            lastPrimaryIndex = primaryIndex
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragIndexFloat by remember { mutableFloatStateOf(targetPrimaryIndex.toFloat()) }
    var hoveredIndex by remember { mutableIntStateOf(targetPrimaryIndex) }
    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val currentOnSelectTab by rememberUpdatedState(onSelectTab)
    val visualSelectedTab = if (isDragging) tabs[hoveredIndex.coerceIn(0, tabCount - 1)] else selectedTab

    val animatedIndexState = animateFloatAsState(
        targetValue = if (isDragging) dragIndexFloat else targetPrimaryIndex.toFloat(),
        animationSpec = if (reduceMotion || isDragging) snap() else NAV_SPRING_SPEC,
        label = "FloatingNavPillSlideIndex"
    )
    val pillAlphaState = animateFloatAsState(
        targetValue = if (isPrimarySelected) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "FloatingNavPillAlpha"
    )
    val targetPillScale = when {
        !isPrimarySelected -> 0.86f
        isDragging && !reduceMotion -> 1.04f
        else -> 1f
    }
    val pillScaleState = animateFloatAsState(
        targetValue = targetPillScale,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "FloatingNavPillScale"
    )

    val effectiveBarHeight = (64f * density.fontScale.coerceIn(1f, 1.4f)).dp
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .height(effectiveBarHeight),
        shape = RoundedCornerShape(999.dp),
        color = capsuleBg,
        shadowElevation = if (isDark) 14.dp else 8.dp,
        tonalElevation = 0.dp,
        border = capsuleBorder
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 5.dp)
        ) {
            val gapDp = 2.dp
            val gapPx = with(density) { gapDp.toPx() }
            val totalWidthPx = constraints.maxWidth.toFloat()
            val slotWidthPx = ((totalWidthPx - gapPx * (tabCount - 1)) / tabCount).coerceAtLeast(0f)
            val slotWidthDp = with(density) { slotWidthPx.toDp() }
            val rtlSign = if (isRtl) -1f else 1f

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(totalWidthPx, slotWidthPx, gapPx, tabCount, isRtl) {
                        val stepPx = slotWidthPx + gapPx
                        if (stepPx <= 0f || tabCount <= 0) return@pointerInput
                        fun computeIndexFloat(x: Float): Float {
                            val visualX = if (isRtl) totalWidthPx - x else x
                            return ((visualX - slotWidthPx / 2f) / stepPx)
                                .coerceIn(0f, (tabCount - 1).toFloat())
                        }
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                val idxFloat = computeIndexFloat(startOffset.x)
                                val idx = idxFloat.roundToInt().coerceIn(0, tabCount - 1)
                                dragIndexFloat = idxFloat
                                hoveredIndex = idx
                                isDragging = true
                                if (tabs[idx] != currentSelectedTab) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val idxFloat = computeIndexFloat(change.position.x)
                                val idx = idxFloat.roundToInt().coerceIn(0, tabCount - 1)
                                dragIndexFloat = idxFloat
                                if (idx != hoveredIndex) {
                                    hoveredIndex = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                val targetTab = tabs[hoveredIndex.coerceIn(0, tabCount - 1)]
                                isDragging = false
                                currentOnSelectTab(targetTab)
                            },
                            onDragCancel = {
                                isDragging = false
                            }
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val currentIndex = if (isDragging) dragIndexFloat else animatedIndexState.value
                            translationX = rtlSign * currentIndex * (slotWidthPx + gapPx)
                            val s = pillScaleState.value
                            scaleX = s
                            scaleY = s
                            alpha = pillAlphaState.value
                        }
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillBg)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gapDp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        PrimaryNavTabItem(
                            tab = tab,
                            isSelected = visualSelectedTab == tab,
                            isSemanticallySelected = selectedTab == tab,
                            reduceMotion = reduceMotion,
                            highContrast = highContrast,
                            selectedContentColor = selectedContentColor,
                            avatarBitmap = avatarBitmap,
                            studentName = studentName,
                            trackTabBounds = trackTabBounds,
                            hasProfileUpdateBadge = hasProfileUpdateBadge,
                            hasProfileSurveysBadge = hasProfileSurveysBadge,
                            labelPrefix = "FloatingNav",
                            onSelectTab = onSelectTab,
                            onTabPositioned = onTabPositioned,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryNavTabItem(
    tab: CampusTab,
    isSelected: Boolean,
    isSemanticallySelected: Boolean,
    reduceMotion: Boolean,
    highContrast: Boolean,
    selectedContentColor: Color,
    avatarBitmap: ImageBitmap?,
    studentName: String,
    trackTabBounds: Boolean,
    hasProfileUpdateBadge: Boolean = false,
    hasProfileSurveysBadge: Boolean = false,
    labelPrefix: String,
    onSelectTab: (CampusTab) -> Unit,
    onTabPositioned: (CampusTab, Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val itemColor by animateColorAsState(
        targetValue = if (isSelected) {
            selectedContentColor
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "${labelPrefix}Content_${tab.name}"
    )
    val iconScaleState = animateFloatAsState(
        targetValue = if (isSelected) 1.08f else 1.0f,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "${labelPrefix}IconScale_${tab.name}"
    )

    Box(
        modifier = modifier
            .then(
                if (trackTabBounds) {
                    Modifier.onGloballyPositioned { coords ->
                        onTabPositioned(tab, coords.boundsInRoot())
                    }
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(999.dp))
            .semantics {
                selected = isSemanticallySelected
                contentDescription = when {
                    tab == CampusTab.PROFILE && hasProfileUpdateBadge -> "Aba ${tab.label}, nova atualização disponível"
                    tab == CampusTab.PROFILE && hasProfileSurveysBadge -> "Aba ${tab.label}, pesquisa da comunidade pendente"
                    else -> "Aba ${tab.label}"
                }
            }
            .clickable(
                role = Role.Tab,
                onClick = { onSelectTab(tab) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 1.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.height(24.dp),
                contentAlignment = Alignment.Center
            ) {
                if (tab == CampusTab.PROFILE) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        ProfileTabAvatarIcon(
                            avatarBitmap = avatarBitmap,
                            studentName = studentName,
                            isSelected = isSelected,
                            highContrast = highContrast,
                            contentColor = itemColor
                        )
                        androidx.compose.animation.AnimatedVisibility(
                            visible = hasProfileUpdateBadge || hasProfileSurveysBadge,
                            enter = CampusMotion.badgePopEnter(reduceMotion),
                            exit = CampusMotion.badgePopExit(reduceMotion)
                        ) {
                            Box(
                                modifier = Modifier
                                    .offset(x = 3.dp, y = (-2).dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (hasProfileUpdateBadge) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            StatusAttendingGreen
                                        }
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = if (isSelected) tab.selectedIcon else tab.icon,
                        contentDescription = null,
                        tint = itemColor,
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer {
                                val s = iconScaleState.value
                                scaleX = s
                                scaleY = s
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = tab.label,
                fontSize = 10.5.sp,
                lineHeight = 12.sp,
                letterSpacing = (-0.25).sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = itemColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
