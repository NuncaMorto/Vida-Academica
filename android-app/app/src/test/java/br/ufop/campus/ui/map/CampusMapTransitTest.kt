package br.ufop.campus.ui.map

import androidx.compose.ui.graphics.Color
import br.ufop.campus.core.map.isCampusTransitFeature
import br.ufop.campus.core.map.localizeCampusMapCategory
import br.ufop.campus.core.map.localizeMapLayer
import br.ufop.campus.core.map.resolveCampusFeatureCategoryLabel
import br.ufop.campus.core.uniffi.FeatureInfo
import br.ufop.campus.core.uniffi.IndoorStatus
import br.ufop.campus.core.uniffi.MapLayer
import br.ufop.campus.core.uniffi.PoiType
import br.ufop.campus.core.uniffi.Rect2D
import br.ufop.campus.core.uniffi.RenderFeature
import br.ufop.campus.core.uniffi.RenderGeomKind
import br.ufop.campus.core.uniffi.RenderOccupancyKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusMapTransitTest {

    private fun makeFeatureInfo(
        id: String,
        layer: MapLayer,
        category: String,
        poiType: PoiType? = null
    ): FeatureInfo = FeatureInfo(
        id = id,
        campusId = "OP_MC",
        layer = layer,
        code = null,
        name = "Feição de Teste",
        category = category,
        buildingId = null,
        parentId = null,
        floor = null,
        availableFloors = emptyList(),
        floorLabels = emptyList(),
        defaultFloor = null,
        poiType = poiType,
        indoorStatus = IndoorStatus.EXTERIOR_ONLY,
        isMock = false,
        aliases = emptyList(),
        departments = emptyList(),
        notes = null,
        minZoom = 0f,
        bounds = Rect2D(0f, 0f, 10f, 10f),
        labelX = 5f,
        labelY = 5f
    )

    private fun makeRenderFeature(
        id: String,
        layer: MapLayer,
        geomKind: RenderGeomKind,
        category: String,
        poiType: PoiType? = null,
        minZoom: Float = 0f
    ): RenderFeature = RenderFeature(
        id = id,
        layer = layer,
        geomKind = geomKind,
        ringStartIdx = 0u,
        ringCount = 1u,
        pointX = 0f,
        pointY = 0f,
        labelX = 0f,
        labelY = 0f,
        bboxMinX = 0f,
        bboxMinY = 0f,
        bboxMaxX = 10f,
        bboxMaxY = 10f,
        minZoom = minZoom,
        primaryLabel = "Linha 100",
        secondaryLabel = "",
        category = category,
        poiType = poiType,
        indoorStatus = IndoorStatus.EXTERIOR_ONLY,
        isMock = false,
        occupancy = RenderOccupancyKind.NONE,
        occupancyLabel = null
    )

    @Test
    fun presentationHelpersLocalizeBusRouteAndBusStopInPtBr() {
        assertEquals("Ponto de ônibus", localizeCampusMapCategory("bus_stop"))
        assertEquals("Trajeto de ônibus", localizeCampusMapCategory("bus_route"))
        assertEquals("Trajeto de ônibus", localizeMapLayer(MapLayer.BUS_ROUTE))

        for (layer in MapLayer.entries) {
            val label = localizeMapLayer(layer)
            assertTrue("Expected non-blank label for $layer", label.isNotBlank())
            assertFalse("Raw underscore leaked in $label", label.contains('_'))
        }

        val routeBlankCat = makeFeatureInfo("route_1", MapLayer.BUS_ROUTE, "")
        assertEquals("Trajeto de ônibus", resolveCampusFeatureCategoryLabel(routeBlankCat))

        val stopBlankCat = makeFeatureInfo("stop_1", MapLayer.POI, "", PoiType.BUS_STOP)
        assertEquals("Ponto de ônibus", resolveCampusFeatureCategoryLabel(stopBlankCat))
    }

    @Test
    fun isCampusTransitFeatureDetectsBusStopsAndBusRoutes() {
        assertTrue(
            isCampusTransitFeature(
                makeFeatureInfo("stop_poi", MapLayer.POI, "bus_stop", PoiType.BUS_STOP)
            )
        )
        assertTrue(
            isCampusTransitFeature(
                makeFeatureInfo("stop_cat", MapLayer.POI, "BUS_STOP", null)
            )
        )
        assertTrue(
            isCampusTransitFeature(
                makeFeatureInfo("route_layer", MapLayer.BUS_ROUTE, "bus_route", null)
            )
        )
        assertTrue(
            isCampusTransitFeature(
                makeFeatureInfo("route_no_cat", MapLayer.BUS_ROUTE, "", null)
            )
        )
        assertFalse(
            isCampusTransitFeature(
                makeFeatureInfo("library_1", MapLayer.POI, "library", PoiType.LIBRARY)
            )
        )
        assertFalse(
            isCampusTransitFeature(
                makeFeatureInfo("room_1", MapLayer.ROOM, "classroom", null)
            )
        )
    }

    @Test
    fun renderCacheSeparatesBusRouteFromWalkwayAndResolvesColors() {
        val busRouteFeature = makeRenderFeature(
            id = "OSM_BUS_ROUTE_OP_MC_21451880",
            layer = MapLayer.BUS_ROUTE,
            geomKind = RenderGeomKind.POLYLINE,
            category = "bus_route"
        )
        val walkwayFeature = makeRenderFeature(
            id = "walkway_1",
            layer = MapLayer.WALKWAY,
            geomKind = RenderGeomKind.POLYLINE,
            category = "footpath"
        )

        assertEquals(RenderCacheBucket.BUS_ROUTE, resolveRenderCacheBucket(busRouteFeature))
        assertEquals(RenderCacheBucket.WALKWAY_STATIC, resolveRenderCacheBucket(walkwayFeature))

        for (isDark in listOf(false, true)) {
            for (highContrast in listOf(false, true)) {
                val palette = MapCanvasPalette.resolve(isDark = isDark, highContrast = highContrast)
                val colors = CampusMapDrawColors.resolve(palette = palette, isDark = isDark)

                assertTrue(palette.busRouteStroke.alpha in 0.1f..0.95f)
                assertEquals(1f, palette.busRouteHighlightStroke.alpha, 0.001f)
                assertNotEquals(palette.busRouteStroke, palette.busRouteHighlightStroke)

                assertEquals(
                    Color.Transparent,
                    fillColorFor(MapLayer.BUS_ROUTE, RenderOccupancyKind.NONE, isSelected = true, palette = palette)
                )
                assertEquals(
                    palette.busRouteStroke,
                    strokeColorFor(MapLayer.BUS_ROUTE, palette = palette, colors = colors)
                )
            }
        }
    }

    @Test
    fun busRouteHighlightAndPoiFilterMatchingWorkForFilterAndSelection() {
        assertTrue(matchesRenderPoiFilter(MapLayer.BUS_ROUTE, null, "bus_route", PoiType.BUS_STOP))
        assertTrue(matchesRenderPoiFilter(MapLayer.POI, PoiType.BUS_STOP, "bus_stop", PoiType.BUS_STOP))
        assertFalse(matchesRenderPoiFilter(MapLayer.BUS_ROUTE, null, "bus_route", PoiType.DINING))

        val routeId = "OSM_BUS_ROUTE_OP_MC_21451880"
        assertFalse(isBusRouteHighlighted(routeId, selectedFeatureId = null, activePoiFilter = null))
        assertFalse(isBusRouteHighlighted(routeId, selectedFeatureId = "other", activePoiFilter = PoiType.LIBRARY))
        assertTrue(isBusRouteHighlighted(routeId, selectedFeatureId = null, activePoiFilter = PoiType.BUS_STOP))
        assertTrue(isBusRouteHighlighted(routeId, selectedFeatureId = routeId, activePoiFilter = null))
        assertTrue(isBusRouteHighlighted(routeId, selectedFeatureId = routeId, activePoiFilter = PoiType.DINING))
    }
}
