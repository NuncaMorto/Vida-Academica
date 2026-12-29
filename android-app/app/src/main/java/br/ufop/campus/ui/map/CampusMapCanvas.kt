package br.ufop.campus.ui.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import br.ufop.campus.ui.designsystem.CampusMotion
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.map.CampusMapController
import br.ufop.campus.core.map.CampusMapMath
import br.ufop.campus.core.map.LabelCollisionBuffer
import br.ufop.campus.core.map.MapRect2D
import br.ufop.campus.core.map.MapViewportTransform
import br.ufop.campus.core.uniffi.MapLayer
import br.ufop.campus.core.uniffi.PoiType
import br.ufop.campus.core.uniffi.RenderBatch
import br.ufop.campus.core.uniffi.RenderGeomKind
import br.ufop.campus.core.uniffi.RenderOccupancyKind
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController

internal fun resolveCampusInitialPaddingDp(campusId: String): Float {
    val isMorro = campusId.equals("OP_MC", ignoreCase = true) ||
        campusId.equals("op_cruzeiro", ignoreCase = true) ||
        campusId.contains("cruzeiro", ignoreCase = true)
    return if (isMorro) 8f else 18f
}

internal fun shouldDeduplicateMapLabel(layer: MapLayer): Boolean =
    layer == MapLayer.BUILDING || layer == MapLayer.CAMPUS_ZONE

internal fun isMapLabelVisibleInCanvas(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    topHudInsetPx: Float = 0f,
    bottomHudInsetPx: Float = 0f,
    elevateAbovePolygon: Boolean = false
): Boolean {
    if (right < 0f || left > viewportWidthPx) return false
    return if (elevateAbovePolygon) {
        val safeTop = topHudInsetPx.coerceAtLeast(0f)
        val safeBottom = viewportHeightPx - bottomHudInsetPx.coerceAtLeast(0f)
        top >= safeTop && bottom <= safeBottom
    } else {
        bottom >= 0f && top <= viewportHeightPx
    }
}

/**
 * Componente Canvas 2D offline nativo para renderização vetorial dos campi UFOP.
 * Pan e pinch-to-zoom atuam exclusivamente sobre a matriz local sem cruzar FFI por frame,
 * com culling de viewport, pré-medição de rótulos e cache de geometria separado da ocupação.
 */
@Composable
fun CampusMapCanvas(
    controller: CampusMapController,
    modifier: Modifier = Modifier,
    showBuiltInHud: Boolean = true,
    topHudInsetDp: Dp = 0.dp,
    bottomHudInsetDp: Dp = 0.dp,
    startHudInsetDp: Dp = 0.dp,
    isActive: Boolean = true,
    isRenderVisible: Boolean = isActive
) {
    val canvasState by controller.canvasState.collectAsState()
    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val palette = remember(isDark, a11y.highContrastMode) {
        MapCanvasPalette.resolve(isDark = isDark, highContrast = a11y.highContrastMode)
    }
    val drawColors = remember(palette, isDark) {
        CampusMapDrawColors.resolve(palette = palette, isDark = isDark)
    }
    val accentColor = MaterialTheme.colorScheme.primary
    val onAccentColor = MaterialTheme.colorScheme.onPrimary
    val poiPainters = rememberPoiVectorPainters()

    val densityConfig = LocalDensity.current
    val density = densityConfig.density
    val fontScale = densityConfig.fontScale
    val textMeasurer = rememberTextMeasurer()
    val strokeCache = remember(density) { CampusMapStrokeCache(density) }
    val collisionBuffer = remember { LabelCollisionBuffer() }
    val poiNormalBorderStroke = remember(density, a11y.highContrastMode) {
        Stroke(width = (if (a11y.highContrastMode) 1.8f else 1.4f) * density)
    }
    val poiHighlightBorderStroke = remember(density) {
        Stroke(width = 2.0f * density)
    }
    val poiHighlightedFilter = remember(onAccentColor) { ColorFilter.tint(onAccentColor) }
    val poiDimmedFilter = remember(palette.poiIconTint) { ColorFilter.tint(palette.poiIconTint.copy(alpha = 0.40f)) }
    val poiNormalFilter = remember(palette.poiIconTint) { ColorFilter.tint(palette.poiIconTint) }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var transform by remember { mutableStateOf(MapViewportTransform()) }
    var hasInitialFit by remember { mutableStateOf(false) }
    var focusAnimationJob by remember { mutableStateOf<Job?>(null) }

    val focusAnimProgress = remember { Animatable(0f) }
    val selectionPulseProgress = remember { Animatable(1f) }
    val canvasScope = rememberCoroutineScope()

    LaunchedEffect(canvasState.selectedFeatureId, a11y.reduceMotion, isActive) {
        if (!isActive || canvasState.selectedFeatureId == null || a11y.reduceMotion) {
            selectionPulseProgress.snapTo(1f)
        } else {
            selectionPulseProgress.snapTo(0f)
            selectionPulseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = CampusMotion.DecelerateEasing)
            )
        }
    }

    val batch = canvasState.renderBatch
    val geometryCache by produceState<CampusMapGeometryCache?>(
        initialValue = null,
        key1 = canvasState.geometryRevision
    ) {
        val currentBatch = batch
        if (currentBatch == null) {
            value = null
        } else {
            value = withContext(Dispatchers.Default) {
                CampusMapGeometryCache.build(currentBatch)
            }
        }
    }
    val labelCache = remember(geometryCache, palette, density, fontScale) {
        geometryCache?.let { geo ->
            CampusMapLabelCache(geometryCache = geo, palette = palette, textMeasurer = textMeasurer)
        }
    }

    LaunchedEffect(batch, viewportSize) {
        if (!hasInitialFit && batch != null && viewportSize.width > 0 && viewportSize.height > 0) {
            val initialBounds = computeCampusInitialBounds(batch)
            transform = CampusMapMath.computeCameraTarget(
                bounds = initialBounds,
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                density = density,
                paddingDp = resolveCampusInitialPaddingDp(batch.campusId),
                topInsetDp = topHudInsetDp.value,
                bottomInsetDp = bottomHudInsetDp.value,
                startInsetDp = startHudInsetDp.value
            )
            hasInitialFit = true
        }
    }

    LaunchedEffect(canvasState.pendingFocus, viewportSize) {
        val focus = canvasState.pendingFocus ?: return@LaunchedEffect
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return@LaunchedEffect

        val isWholeCampusFocus = focus.featureId == focus.campusId
        val targetBounds = if (isWholeCampusFocus && batch != null && batch.campusId == focus.campusId) {
            computeCampusInitialBounds(batch)
        } else {
            MapRect2D(
                minX = focus.bounds.minX,
                minY = focus.bounds.minY,
                maxX = focus.bounds.maxX,
                maxY = focus.bounds.maxY
            )
        }
        val target = CampusMapMath.computeCameraTarget(
            bounds = targetBounds,
            viewportWidthPx = viewportSize.width.toFloat(),
            viewportHeightPx = viewportSize.height.toFloat(),
            density = density,
            paddingDp = if (isWholeCampusFocus) resolveCampusInitialPaddingDp(focus.campusId) else 36f,
            topInsetDp = topHudInsetDp.value,
            bottomInsetDp = bottomHudInsetDp.value,
            startInsetDp = startHudInsetDp.value
        )
        hasInitialFit = true
        focusAnimationJob?.cancel()
        focusAnimationJob = null
        controller.consumePendingFocus()
        if (a11y.reduceMotion || !isActive) {
            transform = target
        } else {
            val start = transform
            focusAnimationJob = canvasScope.launch {
                focusAnimProgress.snapTo(0f)
                focusAnimProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = CampusMotion.cameraTween(false)
                ) {
                    val t = value
                    transform = MapViewportTransform(
                        offsetX = start.offsetX + (target.offsetX - start.offsetX) * t,
                        offsetY = start.offsetY + (target.offsetY - start.offsetY) * t,
                        zoomDpPerMeter = start.zoomDpPerMeter + (target.zoomDpPerMeter - start.zoomDpPerMeter) * t
                    )
                }
                transform = target
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportSize = it }
                .then(
                    if (isActive) {
                        Modifier
                            .pointerInput(density) {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    if (focusAnimationJob != null) {
                                        focusAnimationJob?.cancel()
                                        focusAnimationJob = null
                                    }
                                    transform = CampusMapMath.applyPanAndZoom(
                                        current = transform,
                                        panDeltaX = pan.x,
                                        panDeltaY = pan.y,
                                        zoomFactor = zoom,
                                        centroidX = centroid.x,
                                        centroidY = centroid.y,
                                        density = density
                                    )
                                }
                            }
                            .pointerInput(density) {
                                // Apenas onTap (sem onDoubleTap) garante resposta instantânea (0ms de delay)
                                // em toques simples no mapa, mantendo pinça fluida e paridade com iOS.
                                detectTapGestures(
                                    onTap = { offset ->
                                        val mapPt = CampusMapMath.screenToMap(
                                            screenX = offset.x,
                                            screenY = offset.y,
                                            transform = transform,
                                            density = density
                                        )
                                        controller.onMapTap(
                                            mapX = mapPt.x,
                                            mapY = mapPt.y,
                                            zoom = transform.zoomDpPerMeter
                                        )
                                    }
                                )
                            }
                    } else {
                        Modifier
                    }
                )
        ) {
            if (!isRenderVisible) return@Canvas
            val geo = geometryCache ?: return@Canvas
            val drawBatch = if (batch != null &&
                batch.campusId == geo.sourceBatch.campusId &&
                batch.activeFloor == geo.sourceBatch.activeFloor
            ) {
                batch
            } else {
                geo.sourceBatch
            }
            val zoomDpPerM = CampusMapMath.clampZoom(transform.zoomDpPerMeter)
            val pxPerMeter = zoomDpPerM * density
            val selectedId = canvasState.selectedFeatureId
            val isFreeRoomsMode = canvasState.isFreeRoomsModeEnabled
            val activePoiFilter = canvasState.activePoiFilter
            val visibleRect = CampusMapMath.visibleMapRect(
                viewportWidthPx = size.width,
                viewportHeightPx = size.height,
                transform = transform,
                density = density,
                marginPx = 48f * density
            )

            strokeCache.updateIfNeeded(pxPerMeter)

            withTransform({
                translate(left = transform.offsetX, top = transform.offsetY)
                scale(scaleX = pxPerMeter, scaleY = pxPerMeter, pivot = Offset.Zero)
            }) {
                geo.groundBatch?.let { ground ->
                    drawStaticBatch(
                        batch = ground,
                        visibleRect = visibleRect,
                        activePoiFilter = activePoiFilter,
                        palette = palette,
                        colors = drawColors,
                        strokes = strokeCache
                    )
                }
                drawDynamicList(
                    items = geo.groundOverflow,
                    renderBatch = drawBatch,
                    visibleRect = visibleRect,
                    zoomDpPerM = zoomDpPerM,
                    pxPerMeter = pxPerMeter,
                    density = density,
                    selectedId = selectedId,
                    isFreeRoomsMode = isFreeRoomsMode,
                    activePoiFilter = activePoiFilter,
                    palette = palette,
                    colors = drawColors,
                    strokes = strokeCache
                )

                drawDynamicList(
                    items = geo.campusZones,
                    renderBatch = drawBatch,
                    visibleRect = visibleRect,
                    zoomDpPerM = zoomDpPerM,
                    pxPerMeter = pxPerMeter,
                    density = density,
                    selectedId = selectedId,
                    isFreeRoomsMode = isFreeRoomsMode,
                    activePoiFilter = activePoiFilter,
                    palette = palette,
                    colors = drawColors,
                    strokes = strokeCache
                )

                for (staticLayer in geo.overlayStaticBatches) {
                    drawStaticBatch(
                        batch = staticLayer,
                        visibleRect = visibleRect,
                        activePoiFilter = activePoiFilter,
                        palette = palette,
                        colors = drawColors,
                        strokes = strokeCache
                    )
                }
                drawDynamicList(
                    items = geo.overlayStaticOverflow,
                    renderBatch = drawBatch,
                    visibleRect = visibleRect,
                    zoomDpPerM = zoomDpPerM,
                    pxPerMeter = pxPerMeter,
                    density = density,
                    selectedId = selectedId,
                    isFreeRoomsMode = isFreeRoomsMode,
                    activePoiFilter = activePoiFilter,
                    palette = palette,
                    colors = drawColors,
                    strokes = strokeCache
                )

                val walkwayPath = geo.walkwayPath
                val walkwayBounds = geo.walkwayBounds
                if (walkwayPath != null &&
                    walkwayBounds != null &&
                    CampusMapMath.rectsIntersect(walkwayBounds, visibleRect)
                ) {
                    drawPath(
                        path = walkwayPath,
                        color = palette.walkwayStroke,
                        style = strokeCache.walkwayStroke
                    )
                }
                drawDynamicList(
                    items = geo.walkwayOverflow,
                    renderBatch = drawBatch,
                    visibleRect = visibleRect,
                    zoomDpPerM = zoomDpPerM,
                    pxPerMeter = pxPerMeter,
                    density = density,
                    selectedId = selectedId,
                    isFreeRoomsMode = isFreeRoomsMode,
                    activePoiFilter = activePoiFilter,
                    palette = palette,
                    colors = drawColors,
                    strokes = strokeCache
                )

                drawBusRoutes(
                    items = geo.busRouteItems,
                    visibleRect = visibleRect,
                    zoomDpPerM = zoomDpPerM,
                    selectedId = selectedId,
                    activePoiFilter = activePoiFilter,
                    palette = palette,
                    strokes = strokeCache
                )

                drawDynamicList(
                    items = geo.foregroundItems,
                    renderBatch = drawBatch,
                    visibleRect = visibleRect,
                    zoomDpPerM = zoomDpPerM,
                    pxPerMeter = pxPerMeter,
                    density = density,
                    selectedId = selectedId,
                    isFreeRoomsMode = isFreeRoomsMode,
                    activePoiFilter = activePoiFilter,
                    palette = palette,
                    colors = drawColors,
                    strokes = strokeCache
                )
            }

            // POIs pontuais desenhados em coordenadas de tela com os ícones dos seletores.
            drawVisiblePointItems(
                items = geo.pointItems,
                visibleRect = visibleRect,
                transform = transform,
                zoomDpPerM = zoomDpPerM,
                pxPerMeter = pxPerMeter,
                density = density,
                selectedId = selectedId,
                activePoiFilter = activePoiFilter,
                palette = palette,
                accentColor = accentColor,
                poiNormalBorderStroke = poiNormalBorderStroke,
                poiHighlightBorderStroke = poiHighlightBorderStroke,
                poiHighlightedFilter = poiHighlightedFilter,
                poiDimmedFilter = poiDimmedFilter,
                poiNormalFilter = poiNormalFilter,
                poiPainters = poiPainters
            )

            // Pulso expansivo breve (1 onda, lookup O(1) via labelAnchorsById) no local selecionado.
            val pulseT = selectionPulseProgress.value
            if (selectedId != null && pulseT < 0.99f && !a11y.reduceMotion) {
                val anchor = geo.labelAnchorsById[selectedId]
                if (anchor != null) {
                    val sx = anchor.first * pxPerMeter + transform.offsetX
                    val sy = anchor.second * pxPerMeter + transform.offsetY
                    val baseRadiusPx = 14f * density
                    val expandedRadiusPx = baseRadiusPx + (32f * density) * pulseT
                    val pulseAlpha = ((1f - pulseT) * 0.42f).coerceIn(0f, 0.42f)
                    drawCircle(
                        color = accentColor.copy(alpha = pulseAlpha),
                        radius = expandedRadiusPx,
                        center = Offset(sx, sy),
                        style = poiHighlightBorderStroke
                    )
                }
            }

            // Rótulos pré-medidos fora do loop com culling de viewport e evitação simples de colisão (AARB).
            if (labelCache != null) {
                drawCachedLabels(
                    labelCache = labelCache,
                    collisionBuffer = collisionBuffer,
                    visibleRect = visibleRect,
                    transform = transform,
                    zoomDpPerM = zoomDpPerM,
                    pxPerMeter = pxPerMeter,
                    density = density,
                    selectedId = selectedId,
                    activePoiFilter = activePoiFilter,
                    topHudInsetPx = topHudInsetDp.toPx(),
                    bottomHudInsetPx = bottomHudInsetDp.toPx(),
                    labelHaloColor = palette.background.copy(alpha = if (isDark) 0.76f else 0.84f)
                )
            }
        }

        if (showBuiltInHud) {
            val bottomState by controller.bottomHudState.collectAsState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                if (bottomState.availableFloors.isNotEmpty()) {
                    FloorSelectorBar(
                        floors = bottomState.availableFloors,
                        activeFloor = bottomState.activeFloor,
                        onSelectFloor = controller::selectFloor
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                val selected = bottomState.selectedFeature
                if (selected != null) {
                    SelectedFeatureSheetCard(
                        feature = selected,
                        occupancy = bottomState.selectedOccupancy,
                        isDark = isDark,
                        onDismiss = controller::clearSelection
                    )
                } else if (!bottomState.isNativeAvailable && !bottomState.isLoading) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.94f)
                    ) {
                        Text(
                            text = bottomState.errorMessage ?: "Motor vetorial offline pronto para carga nativa.",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawStaticBatch(
    batch: StaticPolygonLayerBatch,
    visibleRect: MapRect2D,
    activePoiFilter: PoiType?,
    palette: MapCanvasPalette,
    colors: CampusMapDrawColors,
    strokes: CampusMapStrokeCache
) {
    if (!CampusMapMath.rectsIntersect(batch.bounds, visibleRect)) return
    val isHighlightedParking = activePoiFilter == PoiType.PARKING && batch.layer == MapLayer.PARKING
    val fill = fillColorFor(
        layer = batch.layer,
        occupancy = RenderOccupancyKind.NONE,
        isSelected = false,
        palette = palette
    )
    drawPath(path = batch.path, color = fill, style = Fill)

    val strokeColor = if (isHighlightedParking) {
        palette.poiFill
    } else {
        strokeColorFor(layer = batch.layer, palette = palette, colors = colors)
    }
    drawPath(
        path = batch.path,
        color = strokeColor,
        style = if (isHighlightedParking) strokes.highlightStroke else strokes.normalStroke
    )
}

private fun DrawScope.drawBusRoutes(
    items: List<CachedDynamicGeometry>,
    visibleRect: MapRect2D,
    zoomDpPerM: Float,
    selectedId: String?,
    activePoiFilter: PoiType?,
    palette: MapCanvasPalette,
    strokes: CampusMapStrokeCache
) {
    if (items.isEmpty()) return
    for (entry in items) {
        if (zoomDpPerM < entry.minZoom) continue
        if (entry.geomKind != RenderGeomKind.POLYLINE) continue
        if (!CampusMapMath.bboxIntersects(
                minX = entry.bboxMinX,
                minY = entry.bboxMinY,
                maxX = entry.bboxMaxX,
                maxY = entry.bboxMaxY,
                viewport = visibleRect
            )
        ) {
            continue
        }
        val path = entry.path ?: continue
        val isHighlighted = isBusRouteHighlighted(
            entryId = entry.id,
            selectedFeatureId = selectedId,
            activePoiFilter = activePoiFilter
        )
        drawPath(
            path = path,
            color = if (isHighlighted) palette.busRouteHighlightStroke else palette.busRouteStroke,
            style = if (isHighlighted) strokes.busRouteHighlightStroke else strokes.busRouteStroke
        )
    }
}

private fun DrawScope.drawDynamicList(
    items: List<CachedDynamicGeometry>,
    renderBatch: RenderBatch?,
    visibleRect: MapRect2D,
    zoomDpPerM: Float,
    pxPerMeter: Float,
    density: Float,
    selectedId: String?,
    isFreeRoomsMode: Boolean,
    activePoiFilter: PoiType?,
    palette: MapCanvasPalette,
    colors: CampusMapDrawColors,
    strokes: CampusMapStrokeCache
) {
    val batchItems = renderBatch?.items
    for (entry in items) {
        if (zoomDpPerM < entry.minZoom) continue

        if (entry.geomKind == RenderGeomKind.POINT) continue

        if (!CampusMapMath.bboxIntersects(
                minX = entry.bboxMinX,
                minY = entry.bboxMinY,
                maxX = entry.bboxMaxX,
                maxY = entry.bboxMaxY,
                viewport = visibleRect
            )
        ) {
            continue
        }

        val path = entry.path ?: continue
        if (entry.geomKind == RenderGeomKind.POLYLINE) {
            drawPath(
                path = path,
                color = palette.walkwayStroke,
                style = strokes.walkwayStroke
            )
            continue
        }

        val isSelected = entry.id == selectedId
        val occupancy = batchItems?.getOrNull(entry.featureIndex)?.occupancy ?: RenderOccupancyKind.NONE
        val isHighlightedFreeRoom = isFreeRoomsMode &&
            entry.layer == MapLayer.ROOM &&
            occupancy == RenderOccupancyKind.NO_REGULAR_CLASS
        val isDimmedRoom = isFreeRoomsMode &&
            entry.layer == MapLayer.ROOM &&
            !isHighlightedFreeRoom &&
            !isSelected
        val isHighlightedPoiPolygon = activePoiFilter != null &&
            matchesRenderPoiFilter(entry.layer, entry.poiType, entry.categoryLower, activePoiFilter)

        val finalFill = when {
            isSelected && (entry.layer == MapLayer.ROOM || entry.layer == MapLayer.BUILDING || entry.layer == MapLayer.CAMPUS_ZONE) ->
                palette.selectedFill
            isHighlightedFreeRoom -> colors.roomFreeHighlightedFill
            isDimmedRoom -> dimmedRoomFillFor(occupancy, colors)
            else -> fillColorFor(entry.layer, occupancy, false, palette)
        }
        drawPath(path = path, color = finalFill, style = Fill)

        val strokeColor = when {
            isSelected -> palette.selectedStroke
            isHighlightedFreeRoom -> colors.freeHighlightColor
            isHighlightedPoiPolygon -> palette.poiFill
            isDimmedRoom -> colors.dimmedRoomStroke
            else -> strokeColorFor(entry.layer, palette, colors)
        }
        val strokeStyle = if (entry.isMock && entry.layer == MapLayer.ROOM) {
            when {
                isSelected -> strokes.mockSelectedStroke
                isHighlightedFreeRoom || isHighlightedPoiPolygon -> strokes.mockHighlightStroke
                else -> strokes.mockNormalStroke
            }
        } else {
            when {
                isSelected -> strokes.selectedStroke
                isHighlightedFreeRoom || isHighlightedPoiPolygon -> strokes.highlightStroke
                else -> strokes.normalStroke
            }
        }
        drawPath(path = path, color = strokeColor, style = strokeStyle)
    }
}

private fun DrawScope.drawCachedLabels(
    labelCache: CampusMapLabelCache,
    collisionBuffer: LabelCollisionBuffer,
    visibleRect: MapRect2D,
    transform: MapViewportTransform,
    zoomDpPerM: Float,
    pxPerMeter: Float,
    density: Float,
    selectedId: String?,
    activePoiFilter: PoiType?,
    topHudInsetPx: Float,
    bottomHudInsetPx: Float,
    labelHaloColor: Color
) {
    collisionBuffer.reset()
    val marginPx = (if (zoomDpPerM < 0.75f) 11f else 8f) * density
    // Evita rótulos duplicados de prédios/zonas (ex.: "EEF" em bloco + zona adjacente)
    val drawnNonRoomTexts = HashMap<String, MutableList<Pair<Float, Float>>>()

    if (selectedId != null) {
        labelCache.specsById[selectedId]?.let { selectedSpec ->
            tryDrawCachedLabel(
                spec = selectedSpec,
                labelCache = labelCache,
                collisionBuffer = collisionBuffer,
                drawnNonRoomTexts = drawnNonRoomTexts,
                visibleRect = visibleRect,
                transform = transform,
                zoomDpPerM = zoomDpPerM,
                pxPerMeter = pxPerMeter,
                density = density,
                paddingPx = marginPx,
                topHudInsetPx = topHudInsetPx,
                bottomHudInsetPx = bottomHudInsetPx,
                labelHaloColor = labelHaloColor
            )
        }
    }

    for (spec in labelCache.orderedSpecs) {
        if (spec.featureId == selectedId) continue
        if (activePoiFilter != null &&
            spec.layer == MapLayer.POI &&
            !matchesRenderPoiFilter(spec.layer, spec.poiType, spec.categoryLower, activePoiFilter)
        ) {
            continue
        }
        tryDrawCachedLabel(
            spec = spec,
            labelCache = labelCache,
            collisionBuffer = collisionBuffer,
            drawnNonRoomTexts = drawnNonRoomTexts,
            visibleRect = visibleRect,
            transform = transform,
            zoomDpPerM = zoomDpPerM,
            pxPerMeter = pxPerMeter,
            density = density,
            paddingPx = marginPx,
            topHudInsetPx = topHudInsetPx,
            bottomHudInsetPx = bottomHudInsetPx,
            labelHaloColor = labelHaloColor
        )
    }
}

private fun DrawScope.tryDrawCachedLabel(
    spec: CachedLabelSpec,
    labelCache: CampusMapLabelCache,
    collisionBuffer: LabelCollisionBuffer,
    drawnNonRoomTexts: MutableMap<String, MutableList<Pair<Float, Float>>>,
    visibleRect: MapRect2D,
    transform: MapViewportTransform,
    zoomDpPerM: Float,
    pxPerMeter: Float,
    density: Float,
    paddingPx: Float,
    topHudInsetPx: Float,
    bottomHudInsetPx: Float,
    labelHaloColor: Color
) {
    if (zoomDpPerM < spec.minZoom) return
    if (!CampusMapMath.pointInRect(spec.labelX, spec.labelY, visibleRect)) return

    val measured = labelCache.getOrMeasure(spec)
    val primaryW = measured.primaryLayout.size.width.toFloat()
    val primaryH = measured.primaryLayout.size.height.toFloat()
    if (spec.layer == MapLayer.ROOM) {
        val fits = CampusMapMath.shouldShowSecondaryLabel(
            bboxMinX = spec.bboxMinX,
            bboxMaxX = spec.bboxMaxX,
            zoomDpPerMeter = zoomDpPerM,
            density = density,
            textWidthPx = primaryW
        )
        if (!fits) return
    }

    val screenX = spec.labelX * pxPerMeter + transform.offsetX
    val screenY = spec.labelY * pxPerMeter + transform.offsetY

    // Deduplica rótulos idênticos apenas de prédios/zonas (nunca POIs) próximos no mesmo enquadramento
    val dedupKey = if (shouldDeduplicateMapLabel(spec.layer)) {
        spec.primaryText.trim().uppercase()
    } else {
        null
    }
    if (dedupKey != null) {
        val existing = drawnNonRoomTexts[dedupKey]
        val minDedupDistPx = 150f * density
        if (existing != null && existing.any { (ex, ey) ->
                val dx = screenX - ex
                val dy = screenY - ey
                (dx * dx + dy * dy) < (minDedupDistPx * minDedupDistPx)
            }
        ) {
            return
        }
    }

    // Na planta ampliada (>= 2.0 dp/m), eleva rótulos de prédios/alas (ex.: "ICEB — Ala Sul")
    // acima do polígono para nunca cobrir os números das salas (como a sala 10).
    val elevateAbovePolygon = spec.layer == MapLayer.BUILDING && (
        zoomDpPerM >= 2.0f ||
            (zoomDpPerM >= 1.35f && spec.primaryText.contains("Ala", ignoreCase = true))
        )
    val polygonTopScreenY = spec.bboxMinY * pxPerMeter + transform.offsetY
    val left = screenX - primaryW * 0.5f
    val top = when {
        spec.layer == MapLayer.POI -> screenY + (POI_BADGE_BASE_RADIUS_DP + 3f) * density
        elevateAbovePolygon -> polygonTopScreenY - primaryH - 9f * density
        else -> screenY - primaryH * 0.5f
    }
    val right = left + primaryW
    val bottom = top + primaryH

    if (!isMapLabelVisibleInCanvas(
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            viewportWidthPx = size.width,
            viewportHeightPx = size.height,
            topHudInsetPx = topHudInsetPx,
            bottomHudInsetPx = bottomHudInsetPx,
            elevateAbovePolygon = elevateAbovePolygon
        )
    ) {
        return
    }
    if (!collisionBuffer.tryPlace(left, top, right, bottom, paddingPx = paddingPx)) return

    if (dedupKey != null) {
        drawnNonRoomTexts.getOrPut(dedupKey) { ArrayList(2) }.add(screenX to screenY)
    }

    if (spec.layer != MapLayer.ROOM) {
        // Margem horizontal extra em rótulos curtos (ex.: "CS") para respiro visual limpo
        val isShortAcronym = spec.primaryText.trim().length <= 3
        val padH = (if (elevateAbovePolygon) 8f else if (isShortAcronym) 6f else 4f) * density
        val padV = (if (elevateAbovePolygon) 3f else 1.8f) * density
        val corner = (if (elevateAbovePolygon) 10f else 5f) * density
        drawRoundRect(
            color = labelHaloColor,
            topLeft = Offset(x = left - padH, y = top - padV),
            size = Size(width = primaryW + padH * 2f, height = primaryH + padV * 2f),
            cornerRadius = CornerRadius(corner, corner)
        )
    }

    drawText(
        textLayoutResult = measured.primaryLayout,
        topLeft = Offset(x = left, y = top)
    )

    if (elevateAbovePolygon) return
    val secLayout = measured.secondaryLayout ?: return
    val secW = secLayout.size.width.toFloat()
    val secH = secLayout.size.height.toFloat()
    if (CampusMapMath.shouldShowSecondaryLabel(
            bboxMinX = spec.bboxMinX,
            bboxMaxX = spec.bboxMaxX,
            zoomDpPerMeter = zoomDpPerM,
            density = density,
            textWidthPx = secW
        )
    ) {
        val secLeft = screenX - secW * 0.5f
        val secTop = bottom + 2f * density
        val secRight = secLeft + secW
        val secBottom = secTop + secH
        if (secRight >= 0f && secLeft <= size.width && secBottom >= 0f && secTop <= size.height &&
            collisionBuffer.tryPlace(
                left = secLeft,
                top = secTop,
                right = secRight,
                bottom = secBottom,
                paddingPx = paddingPx,
                ignoreLastPlaced = true
            )
        ) {
            val padH = 2.5f * density
            val padV = 1f * density
            val corner = 3.5f * density
            drawRoundRect(
                color = labelHaloColor,
                topLeft = Offset(x = secLeft - padH, y = secTop - padV),
                size = Size(width = secW + padH * 2f, height = secH + padV * 2f),
                cornerRadius = CornerRadius(corner, corner)
            )
            drawText(
                textLayoutResult = secLayout,
                topLeft = Offset(x = secLeft, y = secTop)
            )
        }
    }
}

private const val POI_BADGE_BASE_RADIUS_DP = 11f

@Composable
private fun rememberPoiVectorPainters(): Map<PoiType, VectorPainter> {
    val toilet = rememberVectorPainter(poiIconFor(PoiType.TOILET))
    val faculty = rememberVectorPainter(poiIconFor(PoiType.FACULTY_OFFICE))
    val entrance = rememberVectorPainter(poiIconFor(PoiType.ENTRANCE))
    val dining = rememberVectorPainter(poiIconFor(PoiType.DINING))
    val library = rememberVectorPainter(poiIconFor(PoiType.LIBRARY))
    val busStop = rememberVectorPainter(poiIconFor(PoiType.BUS_STOP))
    val parking = rememberVectorPainter(poiIconFor(PoiType.PARKING))
    val academic = rememberVectorPainter(poiIconFor(PoiType.ACADEMIC))
    return remember(toilet, faculty, entrance, dining, library, busStop, parking, academic) {
        mapOf(
            PoiType.TOILET to toilet,
            PoiType.FACULTY_OFFICE to faculty,
            PoiType.ENTRANCE to entrance,
            PoiType.DINING to dining,
            PoiType.LIBRARY to library,
            PoiType.BUS_STOP to busStop,
            PoiType.PARKING to parking,
            PoiType.ACADEMIC to academic
        )
    }
}

private fun DrawScope.drawVisiblePointItems(
    items: List<CachedDynamicGeometry>,
    visibleRect: MapRect2D,
    transform: MapViewportTransform,
    zoomDpPerM: Float,
    pxPerMeter: Float,
    density: Float,
    selectedId: String?,
    activePoiFilter: PoiType?,
    palette: MapCanvasPalette,
    accentColor: Color,
    poiNormalBorderStroke: Stroke,
    poiHighlightBorderStroke: Stroke,
    poiHighlightedFilter: ColorFilter,
    poiDimmedFilter: ColorFilter,
    poiNormalFilter: ColorFilter,
    poiPainters: Map<PoiType, VectorPainter>
) {
    if (items.isEmpty()) return
    val pointMarginM = (20f * density) / pxPerMeter.coerceAtLeast(0.05f)

    for (entry in items) {
        if (zoomDpPerM < entry.minZoom) continue
        if (!CampusMapMath.pointInRect(entry.pointX, entry.pointY, visibleRect, pointMarginM)) {
            continue
        }

        val isSelected = entry.id == selectedId
        val matchesPoi = activePoiFilter != null &&
            matchesRenderPoiFilter(entry.layer, entry.poiType, entry.categoryLower, activePoiFilter)
        val dimmedPoi = activePoiFilter != null && entry.layer == MapLayer.POI && !matchesPoi
        val isHighlighted = isSelected || matchesPoi

        val screenX = entry.pointX * pxPerMeter + transform.offsetX
        val screenY = entry.pointY * pxPerMeter + transform.offsetY
        val badgeRadiusDp = when {
            isSelected -> 13f
            matchesPoi -> 12.5f
            dimmedPoi -> 9f
            else -> POI_BADGE_BASE_RADIUS_DP
        }
        val badgeRadiusPx = badgeRadiusDp * density
        val center = Offset(screenX, screenY)

        if (isHighlighted) {
            drawCircle(
                color = accentColor.copy(alpha = 0.28f),
                radius = badgeRadiusPx * 1.55f,
                center = center
            )
        }

        val fillColor = when {
            isHighlighted -> accentColor
            dimmedPoi -> palette.poiBadgeBackground.copy(alpha = 0.45f)
            else -> palette.poiBadgeBackground
        }
        val borderColor = when {
            isSelected -> palette.selectedStroke
            matchesPoi -> Color.White
            dimmedPoi -> palette.poiBadgeBorder.copy(alpha = 0.35f)
            else -> palette.poiBadgeBorder
        }

        drawCircle(
            color = fillColor,
            radius = badgeRadiusPx,
            center = center
        )
        drawCircle(
            color = borderColor,
            radius = badgeRadiusPx,
            center = center,
            style = if (isHighlighted) poiHighlightBorderStroke else poiNormalBorderStroke
        )

        val painter = entry.poiType?.let { poiPainters[it] }
        if (painter != null) {
            val iconSizePx = badgeRadiusPx * 1.25f
            val iconFilter = when {
                isHighlighted -> poiHighlightedFilter
                dimmedPoi -> poiDimmedFilter
                else -> poiNormalFilter
            }
            translate(
                left = screenX - iconSizePx * 0.5f,
                top = screenY - iconSizePx * 0.5f
            ) {
                with(painter) {
                    draw(
                        size = Size(iconSizePx, iconSizePx),
                        colorFilter = iconFilter
                    )
                }
            }
        } else {
            drawCircle(
                color = if (dimmedPoi) palette.poiIconTint.copy(alpha = 0.35f) else palette.poiIconTint,
                radius = badgeRadiusPx * 0.32f,
                center = center
            )
        }
    }
}
