package br.ufop.campus.ui.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.map.CampusMapMath
import br.ufop.campus.core.map.MapRect2D
import br.ufop.campus.core.uniffi.MapLayer
import br.ufop.campus.core.uniffi.PoiType
import br.ufop.campus.core.uniffi.RenderBatch
import br.ufop.campus.core.uniffi.RenderFeature
import br.ufop.campus.core.uniffi.RenderGeomKind
import br.ufop.campus.core.uniffi.RenderOccupancyKind
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.StatusAttendingGreen
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal data class StaticPolygonLayerBatch(
    val layer: MapLayer,
    val path: Path,
    val bounds: MapRect2D
)

internal data class CachedDynamicGeometry(
    val featureIndex: Int,
    val id: String,
    val layer: MapLayer,
    val geomKind: RenderGeomKind,
    val path: Path?,
    val bboxMinX: Float,
    val bboxMinY: Float,
    val bboxMaxX: Float,
    val bboxMaxY: Float,
    val minZoom: Float,
    val pointX: Float,
    val pointY: Float,
    val labelX: Float,
    val labelY: Float,
    val isMock: Boolean,
    val poiType: PoiType?,
    val categoryLower: String
)

internal enum class RenderCacheBucket {
    GROUND_STATIC,
    GROUND_OVERFLOW,
    CAMPUS_ZONE,
    OVERLAY_STATIC,
    OVERLAY_OVERFLOW,
    WALKWAY_STATIC,
    WALKWAY_OVERFLOW,
    BUS_ROUTE,
    FOREGROUND,
    POINT
}

internal fun resolveRenderCacheBucket(item: RenderFeature): RenderCacheBucket = when (item.layer) {
    MapLayer.CAMPUS_GROUND -> {
        if (item.geomKind == RenderGeomKind.POLYGON && item.ringCount == 1u && item.minZoom <= 0f) {
            RenderCacheBucket.GROUND_STATIC
        } else {
            RenderCacheBucket.GROUND_OVERFLOW
        }
    }
    MapLayer.GREEN_AREA,
    MapLayer.PARKING,
    MapLayer.SPORTS -> {
        if (item.geomKind == RenderGeomKind.POLYGON && item.ringCount == 1u && item.minZoom <= 0f) {
            RenderCacheBucket.OVERLAY_STATIC
        } else {
            RenderCacheBucket.OVERLAY_OVERFLOW
        }
    }
    MapLayer.CAMPUS_ZONE -> RenderCacheBucket.CAMPUS_ZONE
    MapLayer.WALKWAY -> {
        if (item.geomKind == RenderGeomKind.POLYLINE && item.minZoom <= 0f) {
            RenderCacheBucket.WALKWAY_STATIC
        } else {
            RenderCacheBucket.WALKWAY_OVERFLOW
        }
    }
    MapLayer.BUS_ROUTE -> RenderCacheBucket.BUS_ROUTE
    MapLayer.BUILDING,
    MapLayer.ROOM,
    MapLayer.POI -> {
        if (item.geomKind == RenderGeomKind.POINT) {
            RenderCacheBucket.POINT
        } else {
            RenderCacheBucket.FOREGROUND
        }
    }
}

internal data class CachedLabelSpec(
    val featureId: String,
    val layer: MapLayer,
    val poiType: PoiType?,
    val categoryLower: String,
    val labelX: Float,
    val labelY: Float,
    val bboxMinX: Float,
    val bboxMinY: Float,
    val bboxMaxX: Float,
    val bboxMaxY: Float,
    val minZoom: Float,
    val primaryText: String,
    val secondaryText: String?
)

/**
 * Calcula o enquadramento útil do núcleo do campus (terreno, zonas e prédios), ignorando
 * caudas distantes de trajetos de ônibus (`BUS_ROUTE`) que afastam excessivamente a câmera inicial.
 */
internal fun computeCampusCoreBounds(batch: RenderBatch): MapRect2D {
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var found = false

    for (item in batch.items) {
        val isCoreLayer = item.layer == MapLayer.BUILDING ||
            item.layer == MapLayer.CAMPUS_ZONE ||
            item.layer == MapLayer.CAMPUS_GROUND
        if (!isCoreLayer) continue
        if (!item.bboxMinX.isFinite() || !item.bboxMinY.isFinite() ||
            !item.bboxMaxX.isFinite() || !item.bboxMaxY.isFinite()
        ) {
            continue
        }
        minX = min(minX, item.bboxMinX)
        minY = min(minY, item.bboxMinY)
        maxX = max(maxX, item.bboxMaxX)
        maxY = max(maxY, item.bboxMaxY)
        found = true
    }

    return if (found && minX.isFinite() && minY.isFinite() && maxX.isFinite() && maxY.isFinite()) {
        MapRect2D(minX = minX, minY = minY, maxX = maxX, maxY = maxY)
    } else {
        MapRect2D(
            minX = batch.bounds.minX,
            minY = batch.bounds.minY,
            maxX = batch.bounds.maxX,
            maxY = batch.bounds.maxY
        )
    }
}

/**
 * Enquadramento inicial mais próximo para o núcleo de prédios do Morro do Cruzeiro,
 * evitando excesso de encosta vazia na abertura do mapa sem alterar [computeCampusCoreBounds].
 */
internal fun computeCampusInitialBounds(batch: RenderBatch): MapRect2D {
    val isMorroDoCruzeiro = batch.campusId.equals("OP_MC", ignoreCase = true) ||
        batch.campusId.equals("op_cruzeiro", ignoreCase = true) ||
        batch.campusId.contains("cruzeiro", ignoreCase = true)
    if (!isMorroDoCruzeiro) return computeCampusCoreBounds(batch)

    var bMinX = Float.POSITIVE_INFINITY
    var bMinY = Float.POSITIVE_INFINITY
    var bMaxX = Float.NEGATIVE_INFINITY
    var bMaxY = Float.NEGATIVE_INFINITY
    var foundBuilding = false

    for (item in batch.items) {
        if (item.layer != MapLayer.BUILDING) continue
        if (!item.bboxMinX.isFinite() || !item.bboxMinY.isFinite() ||
            !item.bboxMaxX.isFinite() || !item.bboxMaxY.isFinite()
        ) {
            continue
        }
        bMinX = min(bMinX, item.bboxMinX)
        bMinY = min(bMinY, item.bboxMinY)
        bMaxX = max(bMaxX, item.bboxMaxX)
        bMaxY = max(bMaxY, item.bboxMaxY)
        foundBuilding = true
    }

    return if (foundBuilding && bMinX.isFinite() && bMinY.isFinite() && bMaxX.isFinite() && bMaxY.isFinite()) {
        val marginX = (bMaxX - bMinX) * 0.04f
        val marginY = (bMaxY - bMinY) * 0.04f
        MapRect2D(
            minX = bMinX - marginX,
            minY = bMinY - marginY,
            maxX = bMaxX + marginX,
            maxY = bMaxY + marginY
        )
    } else {
        computeCampusCoreBounds(batch)
    }
}

/**
 * Cache geométrico imutável de um [RenderBatch], desacoplado de ocupação/seleção/filtros.
 * Preserva estritamente o z-order oficial das camadas (`0..9`) agrupando polígonos estáticos
 * single-ring e todas as vias (`WALKWAY`) em paths compostos por camada, mantendo trajetos
 * de ônibus (`BUS_ROUTE`) com seus IDs preservados para destaque individual ou por filtro.
 * Também pré-indexa âncoras e metadados de rótulos fora da Main Thread (sem medir fontes).
 */
internal class CampusMapGeometryCache(
    val sourceBatch: RenderBatch,
    val groundBatch: StaticPolygonLayerBatch?,
    val groundOverflow: List<CachedDynamicGeometry>,
    val campusZones: List<CachedDynamicGeometry>,
    val overlayStaticBatches: List<StaticPolygonLayerBatch>,
    val overlayStaticOverflow: List<CachedDynamicGeometry>,
    val walkwayPath: Path?,
    val walkwayBounds: MapRect2D?,
    val walkwayOverflow: List<CachedDynamicGeometry>,
    val busRouteItems: List<CachedDynamicGeometry>,
    val foregroundItems: List<CachedDynamicGeometry>,
    val pointItems: List<CachedDynamicGeometry>,
    val labelAnchorsById: Map<String, Pair<Float, Float>>,
    val orderedLabelSpecs: List<CachedLabelSpec>,
    val labelSpecsById: Map<String, CachedLabelSpec>
) {
    companion object {
        fun build(batch: RenderBatch): CampusMapGeometryCache {
            val staticPaths = mutableMapOf<MapLayer, Path>()
            val staticBounds = mutableMapOf<MapLayer, FloatArray>()
            val groundOverflow = ArrayList<CachedDynamicGeometry>()
            val campusZones = ArrayList<CachedDynamicGeometry>()
            val overlayStaticOverflow = ArrayList<CachedDynamicGeometry>()
            var walkwayPath: Path? = null
            var walkwayBounds: FloatArray? = null
            val walkwayOverflow = ArrayList<CachedDynamicGeometry>()
            val busRouteItems = ArrayList<CachedDynamicGeometry>()
            val foregroundItems = ArrayList<CachedDynamicGeometry>()
            val pointItems = ArrayList<CachedDynamicGeometry>()
            val labelAnchorsById = HashMap<String, Pair<Float, Float>>(batch.items.size)
            val orderedLabelSpecs = ArrayList<CachedLabelSpec>()
            val labelSpecsById = HashMap<String, CachedLabelSpec>()

            batch.items.forEachIndexed { index, item ->
                labelAnchorsById[item.id] = item.labelX to item.labelY

                val isLabeledLayer = item.layer == MapLayer.BUILDING ||
                    item.layer == MapLayer.CAMPUS_ZONE ||
                    item.layer == MapLayer.ROOM ||
                    item.layer == MapLayer.POI
                if (isLabeledLayer && item.primaryLabel.isNotBlank()) {
                    val spec = CachedLabelSpec(
                        featureId = item.id,
                        layer = item.layer,
                        poiType = item.poiType,
                        categoryLower = item.category.lowercase(),
                        labelX = item.labelX,
                        labelY = item.labelY,
                        bboxMinX = item.bboxMinX,
                        bboxMinY = item.bboxMinY,
                        bboxMaxX = item.bboxMaxX,
                        bboxMaxY = item.bboxMaxY,
                        minZoom = item.minZoom,
                        primaryText = item.primaryLabel,
                        secondaryText = if (item.layer == MapLayer.BUILDING && item.secondaryLabel.isNotBlank()) {
                            item.secondaryLabel
                        } else {
                            null
                        }
                    )
                    orderedLabelSpecs.add(spec)
                    labelSpecsById[item.id] = spec
                }

                when (resolveRenderCacheBucket(item)) {
                    RenderCacheBucket.GROUND_STATIC,
                    RenderCacheBucket.OVERLAY_STATIC -> {
                        val layerPath = staticPaths.getOrPut(item.layer) {
                            Path().apply { fillType = PathFillType.NonZero }
                        }
                        appendItemToPath(layerPath, item, batch)
                        val acc = staticBounds[item.layer]
                        if (acc == null) {
                            staticBounds[item.layer] = floatArrayOf(
                                item.bboxMinX,
                                item.bboxMinY,
                                item.bboxMaxX,
                                item.bboxMaxY
                            )
                        } else {
                            acc[0] = min(acc[0], item.bboxMinX)
                            acc[1] = min(acc[1], item.bboxMinY)
                            acc[2] = max(acc[2], item.bboxMaxX)
                            acc[3] = max(acc[3], item.bboxMaxY)
                        }
                    }

                    RenderCacheBucket.GROUND_OVERFLOW -> {
                        groundOverflow.add(toDynamicGeometry(index, item, batch))
                    }

                    RenderCacheBucket.OVERLAY_OVERFLOW -> {
                        overlayStaticOverflow.add(toDynamicGeometry(index, item, batch))
                    }

                    RenderCacheBucket.CAMPUS_ZONE -> {
                        campusZones.add(toDynamicGeometry(index, item, batch))
                    }

                    RenderCacheBucket.WALKWAY_STATIC -> {
                        val path = walkwayPath ?: Path().also { walkwayPath = it }
                        appendItemToPath(path, item, batch)
                        val acc = walkwayBounds
                        if (acc == null) {
                            walkwayBounds = floatArrayOf(
                                item.bboxMinX,
                                item.bboxMinY,
                                item.bboxMaxX,
                                item.bboxMaxY
                            )
                        } else {
                            acc[0] = min(acc[0], item.bboxMinX)
                            acc[1] = min(acc[1], item.bboxMinY)
                            acc[2] = max(acc[2], item.bboxMaxX)
                            acc[3] = max(acc[3], item.bboxMaxY)
                        }
                    }

                    RenderCacheBucket.WALKWAY_OVERFLOW -> {
                        walkwayOverflow.add(toDynamicGeometry(index, item, batch))
                    }

                    RenderCacheBucket.BUS_ROUTE -> {
                        busRouteItems.add(toDynamicGeometry(index, item, batch))
                    }

                    RenderCacheBucket.POINT -> {
                        pointItems.add(toDynamicGeometry(index, item, batch))
                    }

                    RenderCacheBucket.FOREGROUND -> {
                        foregroundItems.add(toDynamicGeometry(index, item, batch))
                    }
                }
            }

            val groundBatch = staticPaths[MapLayer.CAMPUS_GROUND]?.let { path ->
                val b = staticBounds.getValue(MapLayer.CAMPUS_GROUND)
                StaticPolygonLayerBatch(
                    layer = MapLayer.CAMPUS_GROUND,
                    path = path,
                    bounds = MapRect2D(b[0], b[1], b[2], b[3])
                )
            }

            val overlayStaticBatches = buildList {
                for (layer in listOf(MapLayer.GREEN_AREA, MapLayer.PARKING, MapLayer.SPORTS)) {
                    val path = staticPaths[layer] ?: continue
                    val b = staticBounds[layer] ?: continue
                    add(
                        StaticPolygonLayerBatch(
                            layer = layer,
                            path = path,
                            bounds = MapRect2D(b[0], b[1], b[2], b[3])
                        )
                    )
                }
            }

            val finalWalkwayBounds = walkwayBounds?.let { b ->
                MapRect2D(b[0], b[1], b[2], b[3])
            }

            overlayStaticOverflow.sortBy {
                when (it.layer) {
                    MapLayer.GREEN_AREA -> 0
                    MapLayer.PARKING -> 1
                    MapLayer.SPORTS -> 2
                    else -> 3
                }
            }

            orderedLabelSpecs.sortWith(
                compareBy<CachedLabelSpec> { labelPriority(it.layer) }
                    .thenByDescending { spec ->
                        val w = (spec.bboxMaxX - spec.bboxMinX).coerceAtLeast(0f)
                        val h = (spec.bboxMaxY - spec.bboxMinY).coerceAtLeast(0f)
                        w * h
                    }
            )

            return CampusMapGeometryCache(
                sourceBatch = batch,
                groundBatch = groundBatch,
                groundOverflow = groundOverflow,
                campusZones = campusZones,
                overlayStaticBatches = overlayStaticBatches,
                overlayStaticOverflow = overlayStaticOverflow,
                walkwayPath = walkwayPath,
                walkwayBounds = finalWalkwayBounds,
                walkwayOverflow = walkwayOverflow,
                busRouteItems = busRouteItems,
                foregroundItems = foregroundItems,
                pointItems = pointItems,
                labelAnchorsById = labelAnchorsById,
                orderedLabelSpecs = orderedLabelSpecs,
                labelSpecsById = labelSpecsById
            )
        }

        private fun labelPriority(layer: MapLayer): Int = when (layer) {
            MapLayer.POI -> 0
            MapLayer.ROOM -> 1
            MapLayer.BUILDING -> 2
            MapLayer.CAMPUS_ZONE -> 3
            else -> 4
        }

        private fun toDynamicGeometry(
            index: Int,
            item: RenderFeature,
            batch: RenderBatch
        ): CachedDynamicGeometry {
            val path = if (item.geomKind == RenderGeomKind.POINT) {
                null
            } else {
                Path().apply {
                    fillType = PathFillType.EvenOdd
                    appendItemToPath(this, item, batch)
                }
            }
            return CachedDynamicGeometry(
                featureIndex = index,
                id = item.id,
                layer = item.layer,
                geomKind = item.geomKind,
                path = path,
                bboxMinX = item.bboxMinX,
                bboxMinY = item.bboxMinY,
                bboxMaxX = item.bboxMaxX,
                bboxMaxY = item.bboxMaxY,
                minZoom = item.minZoom,
                pointX = item.pointX,
                pointY = item.pointY,
                labelX = item.labelX,
                labelY = item.labelY,
                isMock = item.isMock,
                poiType = item.poiType,
                categoryLower = item.category.lowercase()
            )
        }

        private fun appendItemToPath(path: Path, item: RenderFeature, batch: RenderBatch) {
            if (item.geomKind == RenderGeomKind.POINT) return
            val startRing = item.ringStartIdx.toInt()
            val endRing = minOf(startRing + item.ringCount.toInt(), batch.ringStarts.size)
            if (startRing >= endRing) return

            for (rIdx in startRing until endRing) {
                val vStart = batch.ringStarts[rIdx].toInt()
                val vCount = batch.ringCounts[rIdx].toInt()
                if (vCount < 2 || (vStart + vCount) * 2 > batch.coords.size) continue

                path.moveTo(batch.coords[vStart * 2], batch.coords[vStart * 2 + 1])
                for (k in 1 until vCount) {
                    path.lineTo(batch.coords[(vStart + k) * 2], batch.coords[(vStart + k) * 2 + 1])
                }
                if (item.geomKind == RenderGeomKind.POLYGON) {
                    path.close()
                }
            }
        }
    }
}

internal data class MeasuredMapLabel(
    val primaryLayout: TextLayoutResult,
    val secondaryLayout: TextLayoutResult?
)

/**
 * Cache lazy de medição de rótulos: mede cada texto sob demanda apenas quando entra
 * no viewport e satisfaz o `minZoom` atual, evitando bloquear a Main Thread medindo
 * centenas de salas invisíveis durante a composição/entrada na aba.
 */
internal class CampusMapLabelCache(
    geometryCache: CampusMapGeometryCache,
    palette: MapCanvasPalette,
    private val textMeasurer: TextMeasurer
) {
    val orderedSpecs: List<CachedLabelSpec> = geometryCache.orderedLabelSpecs
    val specsById: Map<String, CachedLabelSpec> = geometryCache.labelSpecsById

    private val buildingStyle = TextStyle(
        color = palette.labelColor,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )
    private val roomStyle = TextStyle(
        color = palette.labelColor,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold
    )
    private val secondaryStyle = TextStyle(
        color = palette.secondaryLabelColor,
        fontSize = 10.sp,
        fontWeight = FontWeight.Normal
    )

    private val measuredById = HashMap<String, MeasuredMapLabel>(32)

    fun getOrMeasure(spec: CachedLabelSpec): MeasuredMapLabel {
        measuredById[spec.featureId]?.let { return it }
        val style = if (spec.layer == MapLayer.ROOM) roomStyle else buildingStyle
        val primaryLayout = textMeasurer.measure(text = spec.primaryText, style = style)
        val secondaryLayout = spec.secondaryText?.let { sec ->
            textMeasurer.measure(text = sec, style = secondaryStyle)
        }
        val measured = MeasuredMapLabel(
            primaryLayout = primaryLayout,
            secondaryLayout = secondaryLayout
        )
        measuredById[spec.featureId] = measured
        return measured
    }
}

internal class CampusMapDrawColors(
    val freeHighlightColor: Color,
    val roomFreeHighlightedFill: Color,
    val dimmedBuildingFill: Color,
    val dimmedRoomOccupiedFill: Color,
    val dimmedRoomFreeFill: Color,
    val dimmedRoomNoDataFill: Color,
    val dimmedRoomOutOfTermFill: Color,
    val dimmedRoomStroke: Color,
    val dimmedOtherStroke: Color,
    val defaultOtherStroke: Color,
    val poiHaloColor: Color,
    val dimmedPoiFill: Color,
    val dimmedPoiStroke: Color
) {
    companion object {
        fun resolve(palette: MapCanvasPalette, isDark: Boolean): CampusMapDrawColors =
            CampusMapDrawColors(
                freeHighlightColor = if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen,
                roomFreeHighlightedFill = palette.roomFreeFill.copy(alpha = 0.96f),
                dimmedBuildingFill = palette.buildingFill.copy(alpha = 0.30f),
                dimmedRoomOccupiedFill = palette.roomOccupiedFill.copy(alpha = 0.30f),
                dimmedRoomFreeFill = palette.roomFreeFill.copy(alpha = 0.30f),
                dimmedRoomNoDataFill = palette.roomNoDataFill.copy(alpha = 0.30f),
                dimmedRoomOutOfTermFill = palette.roomOutOfTermFill.copy(alpha = 0.30f),
                dimmedRoomStroke = palette.roomStroke.copy(alpha = 0.35f),
                dimmedOtherStroke = palette.buildingStroke.copy(alpha = 0.35f),
                defaultOtherStroke = palette.buildingStroke.copy(alpha = 0.45f),
                poiHaloColor = palette.poiFill.copy(alpha = 0.28f),
                dimmedPoiFill = palette.poiFill.copy(alpha = 0.30f),
                dimmedPoiStroke = Color.White.copy(alpha = 0.35f)
            )
    }
}

internal class CampusMapStrokeCache(private val density: Float) {
    private var lastPxPerMeter: Float = -1f
    private var lastDashBucket: Int = Int.MIN_VALUE
    private var dashEffect: PathEffect? = null
    private var busDashEffect: PathEffect? = null

    var normalStroke = Stroke(width = 1f)
        private set
    var selectedStroke = Stroke(width = 1f)
        private set
    var highlightStroke = Stroke(width = 1f)
        private set
    var mockNormalStroke = Stroke(width = 1f)
        private set
    var mockSelectedStroke = Stroke(width = 1f)
        private set
    var mockHighlightStroke = Stroke(width = 1f)
        private set
    var walkwayStroke = Stroke(width = 1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        private set
    var busRouteStroke = Stroke(width = 1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        private set
    var busRouteHighlightStroke = Stroke(width = 1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        private set

    fun updateIfNeeded(pxPerMeter: Float) {
        val safePx = pxPerMeter.coerceAtLeast(0.05f)
        val bucket = CampusMapMath.zoomDashBucket(safePx)
        val bucketChanged = bucket != lastDashBucket
        val scaleChanged = lastPxPerMeter <= 0f ||
            (abs(safePx - lastPxPerMeter) / lastPxPerMeter) > 0.02f

        if (!bucketChanged && !scaleChanged) return

        if (bucketChanged) {
            lastDashBucket = bucket
            val onM = (5f * density) / safePx
            val offM = (3.5f * density) / safePx
            dashEffect = PathEffect.dashPathEffect(floatArrayOf(onM, offM), 0f)
            val busOnM = (7f * density) / safePx
            val busOffM = (6f * density) / safePx
            busDashEffect = PathEffect.dashPathEffect(floatArrayOf(busOnM, busOffM), 0f)
        }

        lastPxPerMeter = safePx
        val normalW = (1.2f * density) / safePx
        val selectedW = (2.5f * density) / safePx
        val highlightW = (2.2f * density) / safePx

        normalStroke = Stroke(width = normalW)
        selectedStroke = Stroke(width = selectedW)
        highlightStroke = Stroke(width = highlightW)
        mockNormalStroke = Stroke(width = normalW, pathEffect = dashEffect)
        mockSelectedStroke = Stroke(width = selectedW, pathEffect = dashEffect)
        mockHighlightStroke = Stroke(width = highlightW, pathEffect = dashEffect)
        walkwayStroke = Stroke(
            width = maxOf(1.4f, density / safePx),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        busRouteStroke = Stroke(
            width = (1.8f * density) / safePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = busDashEffect
        )
        busRouteHighlightStroke = Stroke(
            width = (3.4f * density) / safePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = busDashEffect
        )
    }
}

internal fun fillColorFor(
    layer: MapLayer,
    occupancy: RenderOccupancyKind,
    isSelected: Boolean,
    palette: MapCanvasPalette
): Color {
    if (isSelected && (layer == MapLayer.ROOM || layer == MapLayer.BUILDING || layer == MapLayer.CAMPUS_ZONE)) {
        return palette.selectedFill
    }
    return when (layer) {
        MapLayer.CAMPUS_GROUND -> palette.campusGroundFill
        MapLayer.CAMPUS_ZONE -> palette.campusZoneFill
        MapLayer.GREEN_AREA -> palette.greenAreaFill
        MapLayer.PARKING -> palette.parkingFill
        MapLayer.SPORTS -> palette.sportsFill
        MapLayer.WALKWAY, MapLayer.BUS_ROUTE -> Color.Transparent
        MapLayer.BUILDING -> palette.buildingFill
        MapLayer.ROOM -> when (occupancy) {
            RenderOccupancyKind.OCCUPIED -> palette.roomOccupiedFill
            RenderOccupancyKind.NO_REGULAR_CLASS -> palette.roomFreeFill
            RenderOccupancyKind.NO_DATA -> palette.roomNoDataFill
            RenderOccupancyKind.OUT_OF_TERM -> palette.roomOutOfTermFill
            RenderOccupancyKind.NONE -> palette.buildingFill
        }
        MapLayer.POI -> palette.poiFill
    }
}

internal fun dimmedRoomFillFor(
    occupancy: RenderOccupancyKind,
    colors: CampusMapDrawColors
): Color = when (occupancy) {
    RenderOccupancyKind.OCCUPIED -> colors.dimmedRoomOccupiedFill
    RenderOccupancyKind.NO_REGULAR_CLASS -> colors.dimmedRoomFreeFill
    RenderOccupancyKind.NO_DATA -> colors.dimmedRoomNoDataFill
    RenderOccupancyKind.OUT_OF_TERM -> colors.dimmedRoomOutOfTermFill
    RenderOccupancyKind.NONE -> colors.dimmedBuildingFill
}

internal fun strokeColorFor(
    layer: MapLayer,
    palette: MapCanvasPalette,
    colors: CampusMapDrawColors
): Color = when (layer) {
    MapLayer.CAMPUS_GROUND -> palette.campusGroundStroke
    MapLayer.CAMPUS_ZONE -> palette.campusZoneStroke
    MapLayer.BUS_ROUTE -> palette.busRouteStroke
    MapLayer.BUILDING -> palette.buildingStroke
    MapLayer.ROOM -> palette.roomStroke
    else -> colors.defaultOtherStroke
}

internal fun matchesRenderPoiFilter(
    layer: MapLayer,
    poiType: PoiType?,
    categoryLower: String,
    filter: PoiType
): Boolean {
    if (poiType == filter) return true
    return when (filter) {
        PoiType.LIBRARY -> categoryLower == "library"
        PoiType.DINING -> categoryLower == "dining"
        PoiType.PARKING -> layer == MapLayer.PARKING || categoryLower == "parking"
        PoiType.FACULTY_OFFICE -> categoryLower == "faculty_office"
        PoiType.ACADEMIC -> (layer == MapLayer.BUILDING || layer == MapLayer.CAMPUS_ZONE || layer == MapLayer.ROOM) &&
            (categoryLower == "academic" ||
                categoryLower == "academic_zone" ||
                categoryLower == "classroom" ||
                categoryLower == "lab")
        PoiType.BUS_STOP -> layer == MapLayer.BUS_ROUTE ||
            categoryLower == "bus_stop" ||
            categoryLower == "bus_route"
        PoiType.TOILET, PoiType.ENTRANCE -> false
    }
}

internal fun isBusRouteHighlighted(
    entryId: String,
    selectedFeatureId: String?,
    activePoiFilter: PoiType?
): Boolean = activePoiFilter == PoiType.BUS_STOP || entryId == selectedFeatureId
