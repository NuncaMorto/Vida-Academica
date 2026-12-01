package br.ufop.campus.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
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
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder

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
    onSelectTab: (CampusTab) -> Unit,
    onTabPositioned: (CampusTab, Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val avatarBitmap = rememberCachedNavAvatarBitmap(avatarPath, avatarRefreshKey)
    val density = LocalDensity.current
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
        mutableIntStateOf(CampusTab.primaryTabs.indexOf(selectedTab).coerceAtLeast(0))
    }
    val primaryIndex = CampusTab.primaryTabs.indexOf(selectedTab)
    val isPrimarySelected = primaryIndex >= 0
    val targetPrimaryIndex = if (isPrimarySelected) primaryIndex else lastPrimaryIndex
    LaunchedEffect(primaryIndex) {
        if (primaryIndex >= 0) {
            lastPrimaryIndex = primaryIndex
        }
    }

    val animatedIndexState = animateFloatAsState(
        targetValue = targetPrimaryIndex.toFloat(),
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "VerticalNavPillSlideIndex"
    )
    val pillAlphaState = animateFloatAsState(
        targetValue = if (isPrimarySelected) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "VerticalNavPillAlpha"
    )
    val pillScaleState = animateFloatAsState(
        targetValue = if (isPrimarySelected) 1f else 0.86f,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "VerticalNavPillScale"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.width(74.dp),
            shape = RoundedCornerShape(999.dp),
            color = capsuleBg,
            shadowElevation = if (isDark) 14.dp else 8.dp,
            tonalElevation = 0.dp,
            border = capsuleBorder
        ) {
            val itemHeightDp = 58.dp
            val gapDp = 4.dp
            val itemHeightPx = with(density) { itemHeightDp.toPx() }
            val gapPx = with(density) { gapDp.toPx() }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 5.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeightDp)
                        .graphicsLayer {
                            translationY = animatedIndexState.value * (itemHeightPx + gapPx)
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
                    CampusTab.primaryTabs.forEach { tab ->
                        PrimaryNavTabItem(
                            tab = tab,
                            isSelected = selectedTab == tab,
                            reduceMotion = reduceMotion,
                            highContrast = highContrast,
                            selectedContentColor = selectedContentColor,
                            avatarBitmap = avatarBitmap,
                            studentName = studentName,
                            trackTabBounds = trackTabBounds,
                            labelPrefix = "VerticalIsland",
                            onSelectTab = onSelectTab,
                            onTabPositioned = onTabPositioned,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(itemHeightDp)
                        )
                    }
                }
            }
        }

        FloatingMapTabButton(
            isSelected = selectedTab == CampusTab.MAP,
            isDark = isDark,
            reduceMotion = reduceMotion,
            capsuleBg = capsuleBg,
            capsuleBorder = capsuleBorder,
            pillBg = pillBg,
            selectedContentColor = selectedContentColor,
            trackTabBounds = trackTabBounds,
            labelPrefix = "VerticalIsland",
            onSelectMap = { onSelectTab(CampusTab.MAP) },
            onTabPositioned = onTabPositioned
        )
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
    onSelectTab: (CampusTab) -> Unit,
    onTabPositioned: (CampusTab, Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val avatarBitmap = rememberCachedNavAvatarBitmap(avatarPath, avatarRefreshKey)
    val density = LocalDensity.current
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
        mutableIntStateOf(CampusTab.primaryTabs.indexOf(selectedTab).coerceAtLeast(0))
    }
    val primaryIndex = CampusTab.primaryTabs.indexOf(selectedTab)
    val isPrimarySelected = primaryIndex >= 0
    val targetPrimaryIndex = if (isPrimarySelected) primaryIndex else lastPrimaryIndex
    LaunchedEffect(primaryIndex) {
        if (primaryIndex >= 0) {
            lastPrimaryIndex = primaryIndex
        }
    }

    val animatedIndexState = animateFloatAsState(
        targetValue = targetPrimaryIndex.toFloat(),
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "FloatingNavPillSlideIndex"
    )
    val pillAlphaState = animateFloatAsState(
        targetValue = if (isPrimarySelected) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "FloatingNavPillAlpha"
    )
    val pillScaleState = animateFloatAsState(
        targetValue = if (isPrimarySelected) 1f else 0.86f,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "FloatingNavPillScale"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(64.dp),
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
                val tabCount = CampusTab.primaryTabs.size
                val gapDp = 2.dp
                val gapPx = with(density) { gapDp.toPx() }
                val totalWidthPx = constraints.maxWidth.toFloat()
                val slotWidthPx = ((totalWidthPx - gapPx * (tabCount - 1)) / tabCount).coerceAtLeast(0f)
                val slotWidthDp = with(density) { slotWidthPx.toDp() }
                val rtlSign = if (isRtl) -1f else 1f

                Box(
                    modifier = Modifier
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = rtlSign * animatedIndexState.value * (slotWidthPx + gapPx)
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
                    CampusTab.primaryTabs.forEach { tab ->
                        PrimaryNavTabItem(
                            tab = tab,
                            isSelected = selectedTab == tab,
                            reduceMotion = reduceMotion,
                            highContrast = highContrast,
                            selectedContentColor = selectedContentColor,
                            avatarBitmap = avatarBitmap,
                            studentName = studentName,
                            trackTabBounds = trackTabBounds,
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

        FloatingMapTabButton(
            isSelected = selectedTab == CampusTab.MAP,
            isDark = isDark,
            reduceMotion = reduceMotion,
            capsuleBg = capsuleBg,
            capsuleBorder = capsuleBorder,
            pillBg = pillBg,
            selectedContentColor = selectedContentColor,
            trackTabBounds = trackTabBounds,
            labelPrefix = "Floating",
            onSelectMap = { onSelectTab(CampusTab.MAP) },
            onTabPositioned = onTabPositioned
        )
    }
}

@Composable
private fun PrimaryNavTabItem(
    tab: CampusTab,
    isSelected: Boolean,
    reduceMotion: Boolean,
    highContrast: Boolean,
    selectedContentColor: Color,
    avatarBitmap: ImageBitmap?,
    studentName: String,
    trackTabBounds: Boolean,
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
        animationSpec = if (reduceMotion) snap() else spring(),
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
                selected = isSelected
                contentDescription = "Aba ${tab.label}"
            }
            .clickable(
                role = Role.Tab,
                onClick = { onSelectTab(tab) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (tab == CampusTab.PROFILE) {
                ProfileTabAvatarIcon(
                    avatarBitmap = avatarBitmap,
                    studentName = studentName,
                    isSelected = isSelected,
                    highContrast = highContrast,
                    contentColor = itemColor
                )
            } else {
                Icon(
                    imageVector = if (isSelected) tab.selectedIcon else tab.icon,
                    contentDescription = tab.label,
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

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = tab.label,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                letterSpacing = (-0.2).sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = itemColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FloatingMapTabButton(
    isSelected: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    capsuleBg: Color,
    capsuleBorder: BorderStroke?,
    pillBg: Color,
    selectedContentColor: Color,
    trackTabBounds: Boolean,
    labelPrefix: String,
    onSelectMap: () -> Unit,
    onTabPositioned: (CampusTab, Rect) -> Unit
) {
    val mapPillAlphaState = animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "${labelPrefix}MapBtnAlpha"
    )
    val mapPillScaleState = animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.84f,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "${labelPrefix}MapBtnScale"
    )
    val mapIconScaleState = animateFloatAsState(
        targetValue = if (isSelected) 1.08f else 1.0f,
        animationSpec = if (reduceMotion) snap() else NAV_SPRING_SPEC,
        label = "${labelPrefix}MapIconScale"
    )
    val mapIconColor by animateColorAsState(
        targetValue = if (isSelected) {
            selectedContentColor
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (reduceMotion) snap() else spring(),
        label = "${labelPrefix}MapBtnIcon"
    )

    Surface(
        modifier = Modifier.size(64.dp),
        shape = CircleShape,
        color = capsuleBg,
        shadowElevation = if (isDark) 14.dp else 8.dp,
        tonalElevation = 0.dp,
        border = capsuleBorder
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
                .then(
                    if (trackTabBounds) {
                        Modifier.onGloballyPositioned { coords ->
                            onTabPositioned(CampusTab.MAP, coords.boundsInRoot())
                        }
                    } else {
                        Modifier
                    }
                )
                .clip(CircleShape)
                .semantics {
                    selected = isSelected
                    contentDescription = "Aba Mapa"
                }
                .clickable(
                    role = Role.Tab,
                    onClick = onSelectMap
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = mapPillScaleState.value
                        scaleX = s
                        scaleY = s
                        alpha = mapPillAlphaState.value
                    }
                    .clip(CircleShape)
                    .background(pillBg)
            )
            Icon(
                imageVector = if (isSelected) CampusTab.MAP.selectedIcon else CampusTab.MAP.icon,
                contentDescription = "Mapa",
                tint = mapIconColor,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        val s = mapIconScaleState.value
                        scaleX = s
                        scaleY = s
                    }
            )
        }
    }
}
