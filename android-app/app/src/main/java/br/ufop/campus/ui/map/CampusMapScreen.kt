package br.ufop.campus.ui.map

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.map.CampusMapBottomHudState
import br.ufop.campus.core.map.CampusMapController
import br.ufop.campus.core.map.sanitizeMapAttributionText
import br.ufop.campus.core.uniffi.FeatureInfo
import br.ufop.campus.core.uniffi.FloorLabel
import br.ufop.campus.core.uniffi.OccupancyStatus
import br.ufop.campus.core.uniffi.RoomOccupancyItem
import br.ufop.campus.ui.designsystem.CampusBannerHost
import br.ufop.campus.ui.designsystem.CampusBannerItem
import br.ufop.campus.ui.designsystem.CampusBannerPriority
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation

private data class DetailSheetSnapshot(
    val feature: FeatureInfo,
    val occupancy: OccupancyStatus?,
    val buildingOccupancy: List<RoomOccupancyItem>,
    val floorLabels: List<FloorLabel>
)

@Composable
fun CampusMapScreen(
    controller: CampusMapController,
    bottomBarClearanceDp: Dp,
    startBarClearanceDp: Dp = 0.dp,
    isActive: Boolean = true,
    isRenderVisible: Boolean = isActive,
    modifier: Modifier = Modifier
) {
    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val topState by controller.topHudState.collectAsState()
    val bottomState by controller.bottomHudState.collectAsState()
    val isPlaceDetailOpen = bottomState.selectedFeature != null
    val hasDismissibleInlineBanner = topState.isFreeRoomsModeEnabled || topState.searchQuery.isNotBlank()
    val hudStartPadding = maxOf(12.dp, startBarClearanceDp)
    var showBusSchedulesSheet by remember { mutableStateOf(false) }

    LaunchedEffect(isActive) {
        if (!isActive && showBusSchedulesSheet) {
            showBusSchedulesSheet = false
        }
    }

    BackHandler(enabled = isActive && !showBusSchedulesSheet && (isPlaceDetailOpen || hasDismissibleInlineBanner)) {
        when {
            isPlaceDetailOpen -> controller.clearSelection()
            topState.isFreeRoomsModeEnabled -> controller.setFreeRoomsMode(false)
            topState.searchQuery.isNotBlank() -> controller.updateSearchQuery("")
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .focusProperties { canFocus = isActive }
            .then(
                if (!isActive) {
                    Modifier
                        .clearAndSetSemantics {}
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                } else {
                    Modifier
                }
            )
    ) {
        CampusMapCanvas(
            controller = controller,
            showBuiltInHud = false,
            topHudInsetDp = if (isPlaceDetailOpen) 36.dp else 128.dp,
            bottomHudInsetDp = if (isPlaceDetailOpen) bottomBarClearanceDp + 188.dp else bottomBarClearanceDp + 52.dp,
            startHudInsetDp = startBarClearanceDp,
            isActive = isActive,
            isRenderVisible = isRenderVisible,
            modifier = Modifier.fillMaxSize()
        )

        // Proteção sutil na faixa da status bar para que contornos do mapa não cruzem o relógio ao dar zoom.
        val statusScrimBase = MaterialTheme.colorScheme.background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        0.0f to statusScrimBase.copy(alpha = if (isDark) 0.88f else 0.92f),
                        0.68f to statusScrimBase.copy(alpha = if (isDark) 0.62f else 0.70f),
                        1.0f to Color.Transparent
                    )
                )
                .statusBarsPadding()
                .height(14.dp)
        )

        AnimatedVisibility(
            visible = !isPlaceDetailOpen,
            enter = CampusMotion.topHudEnter(a11y.reduceMotion),
            exit = CampusMotion.topHudExit(a11y.reduceMotion),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            CampusMapTopHud(
                controller = controller,
                hudStartPadding = hudStartPadding,
                isDark = isDark,
                isActive = isActive,
                isBusScheduleOpen = showBusSchedulesSheet,
                onOpenBusSchedules = { showBusSchedulesSheet = true }
            )
        }

        CampusMapBottomHud(
            controller = controller,
            bottomState = bottomState,
            hudStartPadding = hudStartPadding,
            bottomBarClearanceDp = bottomBarClearanceDp,
            isDark = isDark,
            onOpenBusSchedules = { showBusSchedulesSheet = true },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showBusSchedulesSheet && isActive) {
        CampusBusScheduleSheet(
            onDismiss = { showBusSchedulesSheet = false }
        )
    }
}

@Composable
private fun CampusMapTopHud(
    controller: CampusMapController,
    hudStartPadding: Dp,
    isDark: Boolean,
    isActive: Boolean,
    isBusScheduleOpen: Boolean,
    onOpenBusSchedules: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topState by controller.topHudState.collectAsState()
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val activeFloorLabel = remember(topState.activeFloor, topState.availableFloors) {
        resolveFloorDisplayLabel(topState.activeFloor, topState.availableFloors)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = hudStartPadding, top = 12.dp, end = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CampusMapSearchBar(
            query = topState.searchQuery,
            hasActiveFilters = topState.activePoiFilter != null || topState.isFreeRoomsModeEnabled,
            isDark = isDark,
            isInteractive = isActive,
            onQueryChange = { newQuery ->
                if (newQuery.isNotBlank() && topState.isFreeRoomsModeEnabled) {
                    controller.setFreeRoomsMode(false)
                }
                controller.updateSearchQuery(newQuery)
            },
            onClearAll = {
                controller.clearSearchAndFilters()
                if (topState.isFreeRoomsModeEnabled) {
                    controller.setFreeRoomsMode(false)
                }
            },
            campuses = topState.campuses,
            activeCampusId = topState.activeCampusId,
            onSelectCampus = controller::selectCampus
        )

        CampusMapFilterChipsRow(
            isFreeRoomsEnabled = topState.isFreeRoomsModeEnabled,
            activePoiFilter = topState.activePoiFilter,
            isDark = isDark,
            onToggleFreeRooms = {
                if (!topState.isFreeRoomsModeEnabled) {
                    controller.clearSearchAndFilters()
                    controller.clearSelection()
                }
                controller.toggleFreeRoomsMode()
            },
            onTogglePoiFilter = { poiType ->
                if (topState.activePoiFilter != poiType && topState.isFreeRoomsModeEnabled) {
                    controller.setFreeRoomsMode(false)
                }
                controller.togglePoiFilter(poiType)
            },
            isBusScheduleOpen = isBusScheduleOpen,
            onOpenBusSchedules = onOpenBusSchedules
        )

        val showSearchCard = topState.searchResults.isNotEmpty() || topState.searchQuery.isNotBlank()
        val showFreeRoomsCard = !showSearchCard && topState.isFreeRoomsModeEnabled

        AnimatedVisibility(
            visible = showSearchCard,
            enter = CampusMotion.expandFadeEnter(reduceMotion),
            exit = CampusMotion.shrinkFadeExit(reduceMotion)
        ) {
            CampusMapSearchResultsCard(
                results = topState.searchResults,
                searchQuery = topState.searchQuery,
                activeFloor = topState.activeFloor,
                floorLabels = topState.availableFloors,
                isDark = isDark,
                onSelectResult = controller::selectSearchResult
            )
        }

        AnimatedVisibility(
            visible = showFreeRoomsCard,
            enter = CampusMotion.expandFadeEnter(reduceMotion),
            exit = CampusMotion.shrinkFadeExit(reduceMotion)
        ) {
            FreeRoomsSummaryCard(
                freeRooms = topState.freeRoomsOnActiveFloor,
                summary = topState.floorOccupancySummary,
                activeFloorLabel = activeFloorLabel,
                isDark = isDark,
                onSelectRoomId = controller::focusFeature,
                onCloseMode = { controller.setFreeRoomsMode(false) }
            )
        }

        topState.resolutionNotice?.let { notice ->
            CampusBannerHost(
                banners = listOf(
                    CampusBannerItem(
                        id = "map_resolution_notice",
                        priority = CampusBannerPriority.INFO,
                        title = "Aviso do mapa",
                        message = notice,
                        dismissible = true
                    )
                ),
                onDismiss = { controller.clearResolutionNotice() }
            )
        }
    }
}

@Composable
private fun CampusMapBottomHud(
    controller: CampusMapController,
    bottomState: CampusMapBottomHudState,
    hudStartPadding: Dp,
    bottomBarClearanceDp: Dp,
    isDark: Boolean,
    onOpenBusSchedules: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreditsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = hudStartPadding, end = 12.dp, bottom = bottomBarClearanceDp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
        val selected = bottomState.selectedFeature
        var lastSnapshot by remember { mutableStateOf<DetailSheetSnapshot?>(null) }
        if (selected != null) {
            lastSnapshot = DetailSheetSnapshot(
                feature = selected,
                occupancy = bottomState.selectedOccupancy,
                buildingOccupancy = bottomState.selectedBuildingOccupancy,
                floorLabels = bottomState.availableFloors
            )
        }

        AnimatedVisibility(
            visible = selected != null,
            enter = CampusMotion.bottomSheetEnter(reduceMotion),
            exit = CampusMotion.bottomSheetExit(reduceMotion)
        ) {
            lastSnapshot?.let { snap ->
                CampusMapDetailSheet(
                    feature = snap.feature,
                    occupancy = snap.occupancy,
                    buildingOccupancy = snap.buildingOccupancy,
                    floorLabels = snap.floorLabels,
                    isDark = isDark,
                    onSelectRoomId = controller::focusFeature,
                    onOpenBusSchedules = onOpenBusSchedules,
                    onDismiss = controller::clearSelection
                )
            }
        }

        if (selected == null && !bottomState.isNativeAvailable && !bottomState.isLoading) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CampusCardRadius),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                border = campusCardBorder(),
                shadowElevation = campusCardElevation(2.dp)
            ) {
                Text(
                    text = bottomState.errorMessage ?: "Motor vetorial offline pronto para carga nativa.",
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (bottomState.availableFloors.isNotEmpty() || !bottomState.attribution.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (bottomState.availableFloors.isNotEmpty()) {
                    FloorSelectorBar(
                        floors = bottomState.availableFloors,
                        activeFloor = bottomState.activeFloor,
                        onSelectFloor = controller::selectFloor,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                if (!bottomState.attribution.isNullOrBlank()) {
                    Surface(
                        onClick = { showCreditsDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.90f else 0.94f),
                        border = campusCardBorder(),
                        shadowElevation = campusCardElevation(1.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "© OSM · UFOP",
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "Créditos cartográficos",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreditsDialog) {
        val sanitizedCredits = sanitizeMapAttributionText(bottomState.attribution)
        AlertDialog(
            onDismissRequest = { showCreditsDialog = false },
            shape = RoundedCornerShape(CampusCardRadius),
            title = {
                Text(
                    text = "Créditos Cartográficos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "$sanitizedCredits\n\nMapa vetorial 100% offline. Layouts de salas são representações esquemáticas para orientação estudantil.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { showCreditsDialog = false }) {
                    Text("Fechar")
                }
            }
        )
    }
}
