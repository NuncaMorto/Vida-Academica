package br.ufop.campus.core.map

import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import br.ufop.campus.core.curriculum.UfopCourseCurriculum
import br.ufop.campus.core.curriculum.UfopCurriculumCatalog
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.uniffi.CameraFocus
import br.ufop.campus.core.uniffi.CampusMapSummary
import br.ufop.campus.core.uniffi.FeatureInfo
import br.ufop.campus.core.uniffi.FloorLabel
import br.ufop.campus.core.uniffi.IndoorStatus
import br.ufop.campus.core.uniffi.MapHit
import br.ufop.campus.core.uniffi.MapLayer
import br.ufop.campus.core.uniffi.OccupancyStatus
import br.ufop.campus.core.uniffi.PoiType
import br.ufop.campus.core.uniffi.Rect2D
import br.ufop.campus.core.uniffi.RenderBatch
import br.ufop.campus.core.uniffi.Resolution
import br.ufop.campus.core.uniffi.RoomOccupancyItem
import br.ufop.campus.core.uniffi.SearchResult
import br.ufop.campus.ui.designsystem.shouldEnablePredictiveSubViewBack
import br.ufop.campus.ui.profile.ProfileDestination
import br.ufop.campus.ui.profile.ProfileSubViewRouteState
import br.ufop.campus.ui.profile.ProfileViewModel
import br.ufop.campus.ui.profile.SettingsSection
import br.ufop.campus.ui.profile.resolveParentProfileRouteState
import br.ufop.campus.ui.timetable.resolveTimetableRequestedOrientation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Slice1ContinuityAndMapTtlTest {

    private class FakeTtlMapGateway(
        initialCampusId: String = "OP_MC"
    ) : CampusMapEngineGateway {
        var currentCampusId: String = initialCampusId
        val mcBounds = Rect2D(-100f, -100f, 100f, 100f)
        val iceaBounds = Rect2D(-80f, -60f, 80f, 60f)
        val roomBounds = Rect2D(10f, 10f, 20f, 20f)

        val campusesList = listOf(
            CampusMapSummary(
                campusId = "OP_MC",
                name = "Morro do Cruzeiro",
                city = "Ouro Preto",
                defaultFloor = 0,
                availableFloors = listOf(0, 1),
                floorLabels = listOf(FloorLabel(0, "Térreo"), FloorLabel(1, "2º Pav")),
                bounds = mcBounds,
                attribution = "UFOP"
            ),
            CampusMapSummary(
                campusId = "JM_ICEA",
                name = "ICEA",
                city = "João Monlevade",
                defaultFloor = 0,
                availableFloors = listOf(0, 2),
                floorLabels = listOf(FloorLabel(0, "Térreo"), FloorLabel(2, "3º Pav")),
                bounds = iceaBounds,
                attribution = "UFOP"
            )
        )

        val roomFeature = FeatureInfo(
            id = "room_iceb_h104",
            campusId = "OP_MC",
            layer = MapLayer.ROOM,
            code = "H104",
            name = "Sala H104",
            category = "Sala",
            buildingId = "bldg_iceb",
            parentId = "bldg_iceb",
            floor = 1,
            availableFloors = emptyList(),
            floorLabels = emptyList(),
            defaultFloor = null,
            poiType = null,
            indoorStatus = IndoorStatus.FLOORPLAN,
            isMock = false,
            aliases = listOf("H104"),
            departments = listOf("DECOM"),
            notes = null,
            minZoom = 0.5f,
            bounds = roomBounds,
            labelX = 15f,
            labelY = 15f
        )

        val busStopFeature = FeatureInfo(
            id = "poi_bus_stop_1",
            campusId = "OP_MC",
            layer = MapLayer.POI,
            code = null,
            name = "Ponto ICEB",
            category = "Transporte",
            buildingId = null,
            parentId = null,
            floor = 0,
            availableFloors = emptyList(),
            floorLabels = emptyList(),
            defaultFloor = null,
            poiType = PoiType.BUS_STOP,
            indoorStatus = IndoorStatus.PROVISIONAL,
            isMock = false,
            aliases = emptyList(),
            departments = emptyList(),
            notes = null,
            minZoom = 0.2f,
            bounds = Rect2D(5f, 5f, 8f, 8f),
            labelX = 6f,
            labelY = 6f
        )

        var nextHit: MapHit? = MapHit(feature = busStopFeature, distanceM = 0f)
        var nextResolution: Resolution = Resolution.ExactRoom(
            campusId = "OP_MC",
            buildingId = "bldg_iceb",
            roomId = "room_iceb_h104",
            floor = 1,
            cameraFocus = CameraFocus(
                campusId = "OP_MC",
                featureId = "room_iceb_h104",
                targetFloor = 1,
                bounds = roomBounds
            )
        )

        override fun listCampuses(): List<CampusMapSummary> = campusesList

        override fun getActiveCampusId(): String = currentCampusId

        override fun setActiveCampus(campusId: String): CampusMapSummary {
            currentCampusId = campusId
            return campusesList.first { it.campusId == campusId }
        }

        override fun getRenderBatch(floor: Int, timestampIso: String?): RenderBatch {
            val summary = campusesList.first { it.campusId == currentCampusId }
            return RenderBatch(
                campusId = summary.campusId,
                campusName = summary.name,
                activeFloor = floor,
                availableFloors = summary.availableFloors,
                floorLabels = summary.floorLabels,
                bounds = summary.bounds,
                attribution = summary.attribution,
                coords = emptyList(),
                ringStarts = emptyList(),
                ringCounts = emptyList(),
                items = emptyList()
            )
        }

        override fun hitTest(mapX: Float, mapY: Float, floor: Int, zoom: Float): MapHit? = nextHit

        override fun getCameraFocus(featureId: String): CameraFocus? =
            if (featureId == roomFeature.id) {
                CameraFocus("OP_MC", roomFeature.id, 1, roomBounds)
            } else {
                null
            }

        override fun getFeature(featureId: String): FeatureInfo? = when (featureId) {
            roomFeature.id -> roomFeature
            busStopFeature.id -> busStopFeature
            else -> null
        }

        override fun search(query: String, poiTypeFilter: PoiType?, activeFloor: Int): List<SearchResult> =
            if (query.isNotBlank() || poiTypeFilter != null) {
                listOf(SearchResult(busStopFeature, 90u, "name"))
            } else {
                emptyList()
            }

        override fun getRoomOccupancy(roomId: String, timestampIso: String): OccupancyStatus =
            OccupancyStatus.NoRegularClass

        override fun listBuildingOccupancy(buildingId: String, timestampIso: String): List<RoomOccupancyItem> =
            emptyList()

        override fun resolveMeeting(
            courseCode: String,
            section: String,
            weekday: UInt,
            startTime: String,
            fallbackBuildingRaw: String
        ): Resolution = nextResolution

        override fun close() = Unit
    }

    private class InMemoryPrefs : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private val removals = linkedSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
                if (key != null) pending[key] = values?.toSet()
            }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals.add(key) }
            override fun clear() = apply { clearAll = true }

            private fun flush() {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                pending.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
            }

            override fun commit(): Boolean {
                flush()
                return true
            }

            override fun apply() = flush()
        }
    }

    @Test
    fun mapInactivityTtl_preservesStateUnderFiveMinutesAndResetsConfiguredScopesAfterFiveMinutes() {
        var nowMs = 1_000L
        val gateway = FakeTtlMapGateway()
        CampusMapController(
            initialTimestampIso = "2026-10-12T10:00:00-03:00",
            engineFactory = { gateway },
            monotonicClockMs = { nowMs }
        ).use { controller ->
            controller.onMapTabActiveChanged(true)
            controller.selectFloor(1)
            controller.handleTap(6f, 6f, 1.2f)
            controller.updateSearchQuery("ICEB")
            controller.setFreeRoomsMode(true)
            controller.consumePendingFocus()

            assertEquals(1, controller.state.value.activeFloor)
            assertNotNull(controller.state.value.selectedFeature)
            assertEquals("ICEB", controller.state.value.searchQuery)
            assertTrue(controller.state.value.isFreeRoomsModeEnabled)

            // Sai da aba por 4m59s (< 5 min): preserva todo o estado
            controller.onMapTabActiveChanged(false)
            nowMs += CampusMapController.MAP_INACTIVITY_TTL_MS - 1_000L
            controller.onMapTabActiveChanged(true)

            assertEquals(1, controller.state.value.activeFloor)
            assertNotNull(controller.state.value.selectedFeature)
            assertEquals("ICEB", controller.state.value.searchQuery)
            assertTrue(controller.state.value.isFreeRoomsModeEnabled)
            assertNull(controller.state.value.pendingFocus)

            // Sai da aba por exatamente 5 min com escopo padrão (seleção/filtros + câmera/andar, sem trocar campus)
            controller.selectCampus("JM_ICEA")
            controller.selectFloor(2)
            controller.consumePendingFocus()
            controller.updateSearchQuery("Biblioteca")

            controller.onMapTabActiveChanged(false)
            nowMs += CampusMapController.MAP_INACTIVITY_TTL_MS
            controller.onMapTabActiveChanged(
                isActive = true,
                resetPrefs = MapInactivityResetPrefs(
                    resetSelectionAndFilters = true,
                    resetCameraAndFloor = true,
                    resetToDefaultCampus = false
                ),
                defaultCampusId = "OP_MC"
            )

            assertEquals("JM_ICEA", controller.state.value.activeCampusId)
            assertEquals(0, controller.state.value.activeFloor)
            assertNull(controller.state.value.selectedFeature)
            assertEquals("", controller.state.value.searchQuery)
            assertNotNull(controller.state.value.pendingFocus)
            assertEquals("JM_ICEA", controller.state.value.pendingFocus?.campusId)

            // Quando resetToDefaultCampus = true, também retorna ao campus padrão do perfil após 5 min em background
            controller.consumePendingFocus()
            controller.onAppForegroundChanged(isForeground = false)
            nowMs += CampusMapController.MAP_INACTIVITY_TTL_MS + 5_000L
            controller.onAppForegroundChanged(
                isForeground = true,
                resetPrefs = MapInactivityResetPrefs(
                    resetSelectionAndFilters = true,
                    resetCameraAndFloor = true,
                    resetToDefaultCampus = true
                ),
                defaultCampusId = "OP_MC"
            )

            assertEquals("OP_MC", controller.state.value.activeCampusId)
            assertEquals(0, controller.state.value.activeFloor)
            assertEquals("OP_MC", controller.state.value.pendingFocus?.campusId)
        }
    }

    @Test
    fun mapInactivityTtl_openMeetingInMapFocusGenerationPreventsTtlWipeout() {
        var nowMs = 10_000L
        val gateway = FakeTtlMapGateway()
        CampusUiBreadcrumbs.clear()

        CampusMapController(
            initialTimestampIso = "2026-10-12T10:00:00-03:00",
            engineFactory = { gateway },
            monotonicClockMs = { nowMs }
        ).use { controller ->
            controller.onMapTabActiveChanged(true)
            controller.updateSearchQuery(" Ônibus ")
            controller.togglePoiFilter(PoiType.BUS_STOP)
            controller.setFreeRoomsMode(true)

            // Estudante sai da aba Campus e fica 12 minutos na aba Hoje
            controller.onMapTabActiveChanged(false)
            nowMs += 12 * 60 * 1_000L

            val genBefore = controller.currentFocusGeneration()

            // Na aba Hoje, toca em "Ver no mapa" (openMeetingInMap dispara resolveMeeting antes da ativação da aba)
            controller.resolveMeeting(
                courseCode = "BCC221",
                section = "11",
                weekday = 1,
                startTime = "10:00",
                fallbackBuildingRaw = "ICEB"
            )
            assertTrue(controller.currentFocusGeneration() > genBefore)

            // Filtros antigos foram limpos imediatamente e a sala alvo H104 (andar 1) foi focada
            assertEquals("", controller.state.value.searchQuery)
            assertNull(controller.state.value.activePoiFilter)
            assertFalse(controller.state.value.isFreeRoomsModeEnabled)
            assertEquals("room_iceb_h104", controller.state.value.selectedFeature?.id)
            assertEquals(1, controller.state.value.activeFloor)

            // Em seguida, LaunchedEffect(selectedTab) notifica onMapTabActiveChanged(true) — NÃO pode atropelar H104
            controller.onMapTabActiveChanged(
                isActive = true,
                resetPrefs = MapInactivityResetPrefs(
                    resetSelectionAndFilters = true,
                    resetCameraAndFloor = true,
                    resetToDefaultCampus = true
                ),
                defaultCampusId = "JM_ICEA"
            )

            assertEquals("OP_MC", controller.state.value.activeCampusId)
            assertEquals(1, controller.state.value.activeFloor)
            assertEquals("room_iceb_h104", controller.state.value.selectedFeature?.id)
        }
    }

    @Test
    fun timetableDisplayPreferences_persistSeparatelyAndPurgeOnSignOutWithVisibilityScopedOrientation() {
        val prefs = InMemoryPrefs()

        // Defaults iniciais
        val defaults = CampusRepositoryHolder.loadTimetableDisplayPreferencesFromPrefs(prefs)
        assertFalse(defaults.isReducedMode)
        assertFalse(defaults.showFullDayGrid)
        assertTrue(defaults.isModalLandscape)
        assertFalse(defaults.isEmbeddedLandscape)

        // Persiste alterações separando orientação modal vs embutida em Estudos -> Grade
        CampusRepositoryHolder.saveTimetableReducedModeToPrefs(prefs, true)
        CampusRepositoryHolder.saveTimetableFullDayGridToPrefs(prefs, true)
        CampusRepositoryHolder.saveTimetableLandscapeForContextToPrefs(prefs, isEmbedded = true, isLandscape = true)
        CampusRepositoryHolder.saveTimetableLandscapeForContextToPrefs(prefs, isEmbedded = false, isLandscape = false)

        val updated = CampusRepositoryHolder.loadTimetableDisplayPreferencesFromPrefs(prefs)
        assertTrue(updated.isReducedMode)
        assertTrue(updated.showFullDayGrid)
        assertFalse(updated.isModalLandscape)
        assertTrue(updated.isEmbeddedLandscape)

        // Preferências de TTL do mapa também persistem e são limpas no logout/reset
        CampusRepositoryHolder.saveMapInactivityResetPrefsToPrefs(
            prefs,
            MapInactivityResetPrefs(
                resetSelectionAndFilters = false,
                resetCameraAndFloor = true,
                resetToDefaultCampus = true
            )
        )
        val savedMapPrefs = CampusRepositoryHolder.loadMapInactivityResetPrefsFromPrefs(prefs)
        assertFalse(savedMapPrefs.resetSelectionAndFilters)
        assertTrue(savedMapPrefs.resetCameraAndFloor)
        assertTrue(savedMapPrefs.resetToDefaultCampus)

        CampusRepositoryHolder.clearAllLocalPreferencesFromPrefs(prefs)

        val afterReset = CampusRepositoryHolder.loadTimetableDisplayPreferencesFromPrefs(prefs)
        assertEquals(defaults, afterReset)
        assertEquals(MapInactivityResetPrefs(), CampusRepositoryHolder.loadMapInactivityResetPrefsFromPrefs(prefs))

        // Trava de orientação horizontal estritamente enquanto visível em primeiro plano em telefones compactos
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            resolveTimetableRequestedOrientation(
                isVisibleInForeground = true,
                isLandscape = true,
                shouldForceScreenOrientation = true
            )
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            resolveTimetableRequestedOrientation(
                isVisibleInForeground = false,
                isLandscape = true,
                shouldForceScreenOrientation = true
            )
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            resolveTimetableRequestedOrientation(
                isVisibleInForeground = true,
                isLandscape = false,
                shouldForceScreenOrientation = true
            )
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            resolveTimetableRequestedOrientation(
                isVisibleInForeground = true,
                isLandscape = true,
                shouldForceScreenOrientation = false
            )
        )
    }

    @Test
    fun profileViewModel_decouplesCourseHubAndProfileDestinationsAndPrecomputesMatchedCourse() = runBlocking {
        val assetCandidates = listOf(
            File("app/src/main/assets/ufop_matrizes_2026_2.json"),
            File("src/main/assets/ufop_matrizes_2026_2.json"),
            File("android-app/app/src/main/assets/ufop_matrizes_2026_2.json")
        )
        val assetFile = assetCandidates.firstOrNull { it.isFile }
        assertNotNull(assetFile)
        val catalog: List<UfopCourseCurriculum> =
            UfopCurriculumCatalog.loadFromJsonString(assetFile!!.readText(Charsets.UTF_8))

        val repo = InMemoryCampusRepository(
            configuredAdminPin = "TEST-ADMIN-PIN"
        ).apply { wipeAllUserDataForLogout() }
        repo.saveStudentProfile(
            StudentProfile(
                fullName = "Estudante Teste",
                registrationNumber = "24.2.1165",
                courseName = "Ciência da Computação",
                campusName = "Ouro Preto",
                activeSemester = "2026.2",
                onboardingCompleted = true
            )
        )
        repo.createCourse(
            semester = "2026.2",
            departmentId = "decom",
            name = "BCC701 - Programação de Computadores I",
            professor = "Prof. Teste",
            workloadHours = 60
        )

        val vm = ProfileViewModel(
            repository = repo,
            catalogProvider = { catalog },
            ioDispatcher = Dispatchers.Unconfined,
            computeDispatcher = Dispatchers.Unconfined
        )
        try {
            vm.refreshNow()
            assertNotNull(vm.uiState.value.matchedCatalogCourse)
            assertEquals("COM", vm.uiState.value.matchedCatalogCourse?.code)

            // Perfil abre Configurações e desbloqueia admin; Curso abre Métricas & CRE: nenhum sobrescreve o outro
            repo.unlockAdminMode("TEST-ADMIN-PIN")
            vm.setVisibleDestination(ProfileDestination.SETTINGS, useTwoPane = false)
            vm.setCourseHubVisibleState(needsMetrics = true, needsAdmin = false)
            vm.refreshNow()

            assertTrue(vm.uiState.value.isAdminUnlocked)
            assertEquals(1, vm.uiState.value.currentDisciplines.size)
        } finally {
            vm.close()
        }
    }

    @Test
    fun predictiveSubViewBack_gatesOnModalsAndRestrictsTwoPaneToSettingsSubSection() {
        val level2State = ProfileSubViewRouteState(
            destination = ProfileDestination.SETTINGS,
            settingsSection = SettingsSection.PERSONALIZATION
        )
        val level1SettingsState = ProfileSubViewRouteState(
            destination = ProfileDestination.SETTINGS,
            settingsSection = null
        )
        val level1FeedbackState = ProfileSubViewRouteState(
            destination = ProfileDestination.FEEDBACK,
            settingsSection = null
        )
        val rootState = ProfileSubViewRouteState(
            destination = null,
            settingsSection = null
        )

        // Single-pane (celular): desempilha SettingsSection -> Settings -> Overview
        val singlePaneParentFromLevel2 = resolveParentProfileRouteState(level2State, useTwoPaneLayout = false)
        assertEquals(level1SettingsState, singlePaneParentFromLevel2)
        assertTrue(
            shouldEnablePredictiveSubViewBack(
                hasParentState = singlePaneParentFromLevel2 != null,
                useTwoPaneLayout = false,
                allowInTwoPane = false,
                hasModalOverlay = false
            )
        )

        val singlePaneParentFromLevel1 = resolveParentProfileRouteState(level1SettingsState, useTwoPaneLayout = false)
        assertEquals(rootState, singlePaneParentFromLevel1)
        assertTrue(
            shouldEnablePredictiveSubViewBack(
                hasParentState = singlePaneParentFromLevel1 != null,
                useTwoPaneLayout = false,
                allowInTwoPane = false,
                hasModalOverlay = false
            )
        )

        // Bloqueado quando há modal/sheet/dialog aberto por cima
        assertFalse(
            shouldEnablePredictiveSubViewBack(
                hasParentState = true,
                useTwoPaneLayout = false,
                allowInTwoPane = true,
                hasModalOverlay = true
            )
        )

        // Two-pane (tablet): permite pop apenas de sub-seção de Configurações, nunca de destinos raiz
        val twoPaneParentFromLevel2 = resolveParentProfileRouteState(level2State, useTwoPaneLayout = true)
        assertEquals(level1SettingsState, twoPaneParentFromLevel2)
        assertTrue(
            shouldEnablePredictiveSubViewBack(
                hasParentState = twoPaneParentFromLevel2 != null,
                useTwoPaneLayout = true,
                allowInTwoPane = level2State.settingsSection != null,
                hasModalOverlay = false
            )
        )

        assertNull(resolveParentProfileRouteState(level1SettingsState, useTwoPaneLayout = true))
        assertNull(resolveParentProfileRouteState(level1FeedbackState, useTwoPaneLayout = true))
        assertFalse(
            shouldEnablePredictiveSubViewBack(
                hasParentState = false,
                useTwoPaneLayout = true,
                allowInTwoPane = false,
                hasModalOverlay = false
            )
        )
    }
}
