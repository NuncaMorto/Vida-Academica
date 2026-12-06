package br.ufop.campus.ui.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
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
    startHudInsetDp: Dp = 0.dp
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
    var gestureInterruptToken by remember { mutableIntStateOf(0) }

    val focusAnimProgress = remember { Animatable(0f) }
    val selectionPulseProgress = remember { Animatable(1f) }
    val canvasScope = rememberCoroutineScope()

    LaunchedEffect(canvasState.selectedFeatureId, a11y.reduceMotion) {
        if (canvasState.selectedFeatureId == null || a11y.reduceMotion) {
            selectionPulseProgress.snapTo(1f)
        } else {
            selectionPulseProgress.snapTo(0f)
            selectionPulseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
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
        if (geometryCache != null && batch != null) {
            CampusMapLabelCache.build(batch = batch, palette = palette, textMeasurer = textMeasurer)
        } else {
            null
        }
    }

    LaunchedEffect(batch, viewportSize) {
        if (!hasInitialFit && batch != null && viewportSize.width > 0 && viewportSize.height > 0) {
            transform = CampusMapMath.computeCameraTarget(
                bounds = MapRect2D(
                    minX = batch.bounds.minX,
                    minY = batch.bounds.minY,
                    maxX = batch.bounds.maxX,
                    maxY = batch.bounds.maxY
                ),
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                density = density,
                topInsetDp = topHudInsetDp.value,
                bottomInsetDp = bottomHudInsetDp.value,
                startInsetDp = startHudInsetDp.value
            )
            hasInitialFit = true
        }
    }

    LaunchedEffect(canvasState.pendingFocus, viewportSize, gestureInterruptToken) {
        val focus = canvasState.pendingFocus ?: return@LaunchedEffect
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return@LaunchedEffect

        val target = CampusMapMath.computeCameraTarget(
            bounds = MapRect2D(
                minX = focus.bounds.minX,
                minY = focus.bounds.minY,
                maxX = focus.bounds.maxX,
                maxY = focus.bounds.maxY
            ),
            viewportWidthPx = viewportSize.width.toFloat(),
            viewportHeightPx = viewportSize.height.toFloat(),
            density = density,
            topInsetDp = topHudInsetDp.value,
            bottomInsetDp = bottomHudInsetDp.value,
            startInsetDp = startHudInsetDp.value
        )
        hasInitialFit = true
        val tokenAtStart = gestureInterruptToken
        if (a11y.reduceMotion) {
            transform = target
        } else {
            val start = transform
            focusAnimProgress.snapTo(0f)
            focusAnimProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            ) {
                if (gestureInterruptToken != tokenAtStart) return@animateTo
                val t = value
                transform = MapViewportTransform(
                    offsetX = start.offsetX + (target.offsetX - start.offsetX) * t,
                    offsetY = start.offsetY + (target.offsetY - start.offsetY) * t,
                    zoomDpPerMeter = start.zoomDpPerMeter + (target.zoomDpPerMeter - start.zoomDpPerMeter) * t
                )
            }
            if (gestureInterruptToken == tokenAtStart) {
                transform = target
            }
        }
        controller.consumePendingFocus()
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
                .pointerInput(density) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        if (focusAnimProgress.isRunning) {
                            gestureInterruptToken += 1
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
                .pointerInput(density, a11y.reduceMotion) {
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
                        },
                        onDoubleTap = { offset ->
                            val start = transform
                            val target = CampusMapMath.applyPanAndZoom(
                                current = start,
                                panDeltaX = 0f,
                                panDeltaY = 0f,
                                zoomFactor = 1.75f,
                                centroidX = offset.x,
                                centroidY = offset.y,
                                density = density
                            )
                            if (a11y.reduceMotion) {
                                transform = target
                            } else {
                                gestureInterruptToken += 1
                                val tokenAtStart = gestureInterruptToken
                                canvasScope.launch {
                                    focusAnimProgress.snapTo(0f)
                                    focusAnimProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                                    ) {
                                        if (gestureInterruptToken != tokenAtStart) return@animateTo
                                        val t = value
                                        transform = MapViewportTransform(
                                            offsetX = start.offsetX + (target.offsetX - start.offsetX) * t,
                                            offsetY = start.offsetY + (target.offsetY - start.offsetY) * t,
                                            zoomDpPerMeter = start.zoomDpPerMeter + (target.zoomDpPerMeter - start.zoomDpPerMeter) * t
                                        )
                                    }
                                    if (gestureInterruptToken == tokenAtStart) {
                                        transform = target
                                    }
                                }
                            }
                        }
                    )
                }
        ) {
            val geo = geometryCache ?: return@Canvas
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
                    renderBatch = batch,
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
                    renderBatch = batch,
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
                    renderBatch = batch,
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
                    renderBatch = batch,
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
                    renderBatch = batch,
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

            // Pulso expansivo breve (1 onda, sem loop infinito) no local selecionado.
            val pulseT = selectionPulseProgress.value
            if (selectedId != null && pulseT < 0.99f && !a11y.reduceMotion) {
                val pulseTarget = batch?.items?.firstOrNull { it.id == selectedId }
                if (pulseTarget != null) {
                    val sx = pulseTarget.labelX * pxPerMeter + transform.offsetX
                    val sy = pulseTarget.labelY * pxPerMeter + transform.offsetY
                    val baseRadiusPx = 14f * density
                    val expandedRadiusPx = baseRadiusPx + (34f * density) * pulseT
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
                    activePoiFilter = activePoiFilter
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
    activePoiFilter: PoiType?
) {
    collisionBuffer.reset()
    val marginPx = 8f * density

    if (selectedId != null) {
        labelCache.byId[selectedId]?.let { selectedLabel ->
            tryDrawCachedLabel(
                entry = selectedLabel,
                collisionBuffer = collisionBuffer,
                visibleRect = visibleRect,
                transform = transform,
                zoomDpPerM = zoomDpPerM,
                pxPerMeter = pxPerMeter,
                density = density,
                paddingPx = marginPx
            )
        }
    }

    for (entry in labelCache.orderedLabels) {
        if (entry.featureId == selectedId) continue
        if (activePoiFilter != null &&
            entry.layer == MapLayer.POI &&
            !matchesRenderPoiFilter(entry.layer, entry.poiType, entry.categoryLower, activePoiFilter)
        ) {
            continue
        }
        tryDrawCachedLabel(
            entry = entry,
            collisionBuffer = collisionBuffer,
            visibleRect = visibleRect,
            transform = transform,
            zoomDpPerM = zoomDpPerM,
            pxPerMeter = pxPerMeter,
            density = density,
            paddingPx = marginPx
        )
    }
}

private fun DrawScope.tryDrawCachedLabel(
    entry: CachedMapLabel,
    collisionBuffer: LabelCollisionBuffer,
    visibleRect: MapRect2D,
    transform: MapViewportTransform,
    zoomDpPerM: Float,
    pxPerMeter: Float,
    density: Float,
    paddingPx: Float
) {
    if (zoomDpPerM < entry.minZoom) return
    if (!CampusMapMath.pointInRect(entry.labelX, entry.labelY, visibleRect)) return

    val primaryW = entry.primaryLayout.size.width.toFloat()
    val primaryH = entry.primaryLayout.size.height.toFloat()
    if (entry.layer == MapLayer.ROOM) {
        val fits = CampusMapMath.shouldShowSecondaryLabel(
            bboxMinX = entry.bboxMinX,
            bboxMaxX = entry.bboxMaxX,
            zoomDpPerMeter = zoomDpPerM,
            density = density,
            textWidthPx = primaryW
        )
        if (!fits) return
    }

    val screenX = entry.labelX * pxPerMeter + transform.offsetX
    val screenY = entry.labelY * pxPerMeter + transform.offsetY
    val left = screenX - primaryW * 0.5f
    val top = if (entry.layer == MapLayer.POI) {
        screenY + (POI_BADGE_BASE_RADIUS_DP + 3f) * density
    } else {
        screenY - primaryH * 0.5f
    }
    val right = left + primaryW
    val bottom = top + primaryH

    if (right < 0f || left > size.width || bottom < 0f || top > size.height) return
    if (!collisionBuffer.tryPlace(left, top, right, bottom, paddingPx = paddingPx)) return

    drawText(
        textLayoutResult = entry.primaryLayout,
        topLeft = Offset(x = left, y = top)
    )

    val secLayout = entry.secondaryLayout ?: return
    val secW = secLayout.size.width.toFloat()
    val secH = secLayout.size.height.toFloat()
    if (CampusMapMath.shouldShowSecondaryLabel(
            bboxMinX = entry.bboxMinX,
            bboxMaxX = entry.bboxMaxX,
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
