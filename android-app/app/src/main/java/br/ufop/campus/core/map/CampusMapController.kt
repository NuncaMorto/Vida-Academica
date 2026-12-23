package br.ufop.campus.core.map

import br.ufop.campus.core.uniffi.CameraFocus
import br.ufop.campus.core.uniffi.CampusMapEngine
import br.ufop.campus.core.uniffi.CampusMapSummary
import br.ufop.campus.core.uniffi.FeatureInfo
import br.ufop.campus.core.uniffi.FloorLabel
import br.ufop.campus.core.uniffi.MapHit
import br.ufop.campus.core.uniffi.MapLayer
import br.ufop.campus.core.uniffi.OccupancyStatus
import br.ufop.campus.core.uniffi.PoiType
import br.ufop.campus.core.uniffi.RenderBatch
import br.ufop.campus.core.uniffi.Resolution
import br.ufop.campus.core.uniffi.RoomOccupancyItem
import br.ufop.campus.core.uniffi.SearchResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicLong

internal interface CampusMapEngineGateway : AutoCloseable {
    fun listCampuses(): List<CampusMapSummary>
    fun getActiveCampusId(): String
    fun setActiveCampus(campusId: String): CampusMapSummary
    fun getRenderBatch(floor: Int, timestampIso: String?): RenderBatch
    fun hitTest(mapX: Float, mapY: Float, floor: Int, zoom: Float): MapHit?
    fun getCameraFocus(featureId: String): CameraFocus?
    fun getFeature(featureId: String): FeatureInfo?
    fun search(query: String, poiTypeFilter: PoiType?, activeFloor: Int): List<SearchResult>
    fun getRoomOccupancy(roomId: String, timestampIso: String): OccupancyStatus
    fun listBuildingOccupancy(buildingId: String, timestampIso: String): List<RoomOccupancyItem>
    fun resolveMeeting(
        courseCode: String,
        section: String,
        weekday: UInt,
        startTime: String,
        fallbackBuildingRaw: String
    ): Resolution
}

private class NativeCampusMapEngineGateway(
    private val delegate: CampusMapEngine
) : CampusMapEngineGateway {
    override fun listCampuses(): List<CampusMapSummary> = delegate.listCampuses()

    override fun getActiveCampusId(): String = delegate.getActiveCampusId()

    override fun setActiveCampus(campusId: String): CampusMapSummary =
        delegate.setActiveCampus(campusId)

    override fun getRenderBatch(floor: Int, timestampIso: String?): RenderBatch =
        delegate.getRenderBatch(floor, timestampIso)

    override fun hitTest(mapX: Float, mapY: Float, floor: Int, zoom: Float): MapHit? =
        delegate.hitTest(mapX, mapY, floor, zoom)

    override fun getCameraFocus(featureId: String): CameraFocus? =
        delegate.getCameraFocus(featureId)

    override fun getFeature(featureId: String): FeatureInfo? = delegate.getFeature(featureId)

    override fun search(query: String, poiTypeFilter: PoiType?, activeFloor: Int): List<SearchResult> =
        delegate.search(query, poiTypeFilter, activeFloor)

    override fun getRoomOccupancy(roomId: String, timestampIso: String): OccupancyStatus =
        delegate.getRoomOccupancy(roomId, timestampIso)

    override fun listBuildingOccupancy(buildingId: String, timestampIso: String): List<RoomOccupancyItem> =
        delegate.listBuildingOccupancy(buildingId, timestampIso)

    override fun resolveMeeting(
        courseCode: String,
        section: String,
        weekday: UInt,
        startTime: String,
        fallbackBuildingRaw: String
    ): Resolution = delegate.resolveMeeting(
        courseCode = courseCode,
        section = section,
        weekday = weekday,
        startTime = startTime,
        fallbackBuildingRaw = fallbackBuildingRaw
    )

    override fun close() = delegate.close()
}

/**
 * Controlador stateful do motor vetorial offline 2D (`CampusMapEngine`).
 * Gera o [RenderBatch] apenas em trocas discretas de campus, andar ou horário,
 * mantendo pan e zoom 100% livres de chamadas FFI por frame e executando operações FFI
 * fora da Main Thread quando configurado com [workDispatcher].
 */
class CampusMapController private constructor(
    initialTimestampIso: String?,
    private val engineFactory: () -> CampusMapEngineGateway,
    workDispatcher: CoroutineDispatcher?,
    private val searchDebounceMs: Long,
    private val monotonicClockMs: () -> Long,
    @Suppress("UNUSED_PARAMETER") marker: Boolean
) : AutoCloseable {

    constructor(initialTimestampIso: String? = null) : this(
        initialTimestampIso = initialTimestampIso,
        engineFactory = { NativeCampusMapEngineGateway(CampusMapEngine.newBundled()) },
        workDispatcher = Dispatchers.Default,
        searchDebounceMs = DEFAULT_SEARCH_DEBOUNCE_MS,
        monotonicClockMs = { android.os.SystemClock.elapsedRealtime() },
        marker = true
    )

    internal constructor(
        initialTimestampIso: String? = null,
        engineFactory: () -> CampusMapEngineGateway
    ) : this(
        initialTimestampIso = initialTimestampIso,
        engineFactory = engineFactory,
        workDispatcher = null,
        searchDebounceMs = 0L,
        monotonicClockMs = { System.nanoTime() / 1_000_000L },
        marker = true
    )

    internal constructor(
        initialTimestampIso: String? = null,
        engineFactory: () -> CampusMapEngineGateway,
        workDispatcher: CoroutineDispatcher?,
        searchDebounceMs: Long
    ) : this(
        initialTimestampIso = initialTimestampIso,
        engineFactory = engineFactory,
        workDispatcher = workDispatcher,
        searchDebounceMs = searchDebounceMs.coerceAtLeast(0L),
        monotonicClockMs = { System.nanoTime() / 1_000_000L },
        marker = true
    )

    internal constructor(
        initialTimestampIso: String? = null,
        engineFactory: () -> CampusMapEngineGateway,
        workDispatcher: CoroutineDispatcher? = null,
        searchDebounceMs: Long = 0L,
        monotonicClockMs: () -> Long
    ) : this(
        initialTimestampIso = initialTimestampIso,
        engineFactory = engineFactory,
        workDispatcher = workDispatcher,
        searchDebounceMs = searchDebounceMs.coerceAtLeast(0L),
        monotonicClockMs = monotonicClockMs,
        marker = true
    )

    private val engineLock = Any()
    private val stateLock = Any()
    private val inactivityLock = Any()
    private val jobLock = Any()
    private var nativeEngine: CampusMapEngineGateway? = null
    @Volatile
    private var closed: Boolean = false

    private val controllerScope: CoroutineScope? = workDispatcher?.let {
        CoroutineScope(SupervisorJob() + it)
    }
    @Volatile
    private var loadJob: Job? = null
    @Volatile
    private var searchJob: Job? = null
    @Volatile
    private var mapActionJob: Job? = null
    private val navigationGeneration = AtomicLong(0L)
    private val tapGeneration = AtomicLong(0L)
    private val timestampGeneration = AtomicLong(0L)
    private val focusGeneration = AtomicLong(0L)

    private var isMapTabActive: Boolean = false
    private var isAppInForeground: Boolean = true
    private var lastInactiveMonotonicMs: Long? = null
    private var focusGenerationAtInactivityStart: Long = 0L

    private val _state = MutableStateFlow(
        CampusMapUiState(
            timestampIso = initialTimestampIso,
            isLoading = controllerScope != null
        )
    )
    val state: StateFlow<CampusMapUiState> = _state.asStateFlow()

    private val _canvasState = MutableStateFlow(_state.value.toCanvasState())
    val canvasState: StateFlow<CampusMapCanvasState> = _canvasState.asStateFlow()

    private val _topHudState = MutableStateFlow(_state.value.toTopHudState())
    val topHudState: StateFlow<CampusMapTopHudState> = _topHudState.asStateFlow()

    private val _bottomHudState = MutableStateFlow(_state.value.toBottomHudState())
    val bottomHudState: StateFlow<CampusMapBottomHudState> = _bottomHudState.asStateFlow()

    private var cachedBatchForHud: RenderBatch? = null
    private var cachedFreeRoomsForHud: List<br.ufop.campus.core.uniffi.RenderFeature> = emptyList()
    private var cachedFloorSummaryForHud: FloorOccupancySummary = FloorOccupancySummary(0, 0, 0, 0)

    init {
        if (controllerScope != null) {
            loadJob = controllerScope.launch {
                loadBundledEngineLocked(initialTimestampIso)
            }
        } else {
            loadBundledEngineLocked(initialTimestampIso)
        }
    }

    private fun commitState(transform: (CampusMapUiState) -> CampusMapUiState) {
        synchronized(stateLock) {
            val updated = transform(_state.value)
            if (updated.renderBatch !== cachedBatchForHud) {
                cachedBatchForHud = updated.renderBatch
                cachedFreeRoomsForHud = updated.freeRoomsOnActiveFloor
                cachedFloorSummaryForHud = updated.floorOccupancySummary
            }
            _state.value = updated
            _canvasState.value = updated.toCanvasState()
            _topHudState.value = updated.toTopHudState(
                cachedFreeRooms = cachedFreeRoomsForHud,
                cachedFloorSummary = cachedFloorSummaryForHud
            )
            _bottomHudState.value = updated.toBottomHudState()
        }
    }

    private fun loadBundledEngineLocked(initialTimestampIso: String?) {
        synchronized(engineLock) {
            if (closed) return
            try {
                val engine = engineFactory()
                if (closed) {
                    runCatching { engine.close() }
                    return
                }
                nativeEngine = engine
                val campuses = engine.listCampuses()
                val activeId = engine.getActiveCampusId()
                val defaultFloor = campuses.firstOrNull { it.campusId == activeId }?.defaultFloor ?: 0
                val batch = engine.getRenderBatch(defaultFloor, effectiveTimestampIso(initialTimestampIso))
                val floors = resolveAvailableFloorsLocked(engine, null, batch)
                commitState { prev ->
                    val nextGeoRev = nextGeometryRevision(prev.renderBatch, batch, prev.geometryRevision)
                    CampusMapUiState(
                        campuses = campuses,
                        activeCampusId = activeId,
                        activeFloor = defaultFloor,
                        timestampIso = initialTimestampIso,
                        renderBatch = batch,
                        geometryRevision = nextGeoRev,
                        availableFloors = floors,
                        isNativeAvailable = true,
                        isLoading = false
                    )
                }
            } catch (err: Throwable) {
                nativeEngine = null
                commitState {
                    CampusMapUiState(
                        timestampIso = initialTimestampIso,
                        isNativeAvailable = false,
                        isLoading = false,
                        errorMessage = err.message ?: "Biblioteca nativa do mapa indisponível."
                    )
                }
            }
        }
    }

    private fun cancelSearchJob() {
        synchronized(jobLock) {
            searchJob?.cancel()
            searchJob = null
        }
    }

    private fun replaceSearchJob(newJob: Job) {
        synchronized(jobLock) {
            searchJob?.cancel()
            searchJob = newJob
        }
    }

    private fun replaceMapActionJob(newJob: Job) {
        synchronized(jobLock) {
            mapActionJob?.cancel()
            mapActionJob = newJob
        }
    }

    private fun cancelAllJobs() {
        synchronized(jobLock) {
            searchJob?.cancel()
            searchJob = null
            mapActionJob?.cancel()
            mapActionJob = null
            loadJob?.cancel()
            loadJob = null
        }
    }

    fun selectCampus(campusId: String) {
        cancelSearchJob()
        val scope = controllerScope
        if (scope == null) {
            selectCampusLocked(campusId)
            return
        }
        val gen = navigationGeneration.incrementAndGet()
        tapGeneration.incrementAndGet()
        replaceMapActionJob(
            scope.launch {
                loadJob?.join()
                if (!isActive || closed || navigationGeneration.get() != gen) return@launch
                selectCampusLocked(campusId, expectedGeneration = gen)
            }
        )
    }

    private fun selectCampusLocked(campusId: String, expectedGeneration: Long? = null) {
        synchronized(engineLock) {
            if (closed) return
            if (expectedGeneration != null && navigationGeneration.get() != expectedGeneration) return
            val engine = nativeEngine ?: return
            try {
                val summary = engine.setActiveCampus(campusId)
                val current = _state.value
                val effectiveTs = effectiveTimestampIso(current.timestampIso)
                val batch = engine.getRenderBatch(summary.defaultFloor, effectiveTs)
                val refreshedResults = runSearchIfActiveLocked(
                    engine = engine,
                    query = current.searchQuery,
                    poiFilter = current.activePoiFilter,
                    activeFloor = summary.defaultFloor
                )
                val floors = resolveAvailableFloorsLocked(engine, null, batch)
                commitState { prev ->
                    val nextGeoRev = nextGeometryRevision(prev.renderBatch, batch, prev.geometryRevision)
                    prev.copy(
                        activeCampusId = summary.campusId,
                        activeFloor = summary.defaultFloor,
                        renderBatch = batch,
                        geometryRevision = nextGeoRev,
                        availableFloors = floors,
                        selectedFeature = null,
                        selectedOccupancy = null,
                        selectedBuildingOccupancy = emptyList(),
                        searchResults = refreshedResults,
                        pendingFocus = CameraFocus(
                            campusId = summary.campusId,
                            featureId = summary.campusId,
                            targetFloor = summary.defaultFloor,
                            bounds = summary.bounds
                        ),
                        resolutionNotice = null,
                        errorMessage = null
                    )
                }
            } catch (err: Throwable) {
                commitState { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun selectFloor(floor: Int) {
        cancelSearchJob()
        val scope = controllerScope
        if (scope == null) {
            selectFloorLocked(floor)
            return
        }
        val previousFloor = _state.value.activeFloor
        if (previousFloor == floor) return
        val gen = navigationGeneration.incrementAndGet()
        tapGeneration.incrementAndGet()
        // Atualização otimista imediata da pílula de andar (paridade com iOS, 0ms de delay).
        commitState { prev -> prev.copy(activeFloor = floor, errorMessage = null) }
        replaceMapActionJob(
            scope.launch {
                loadJob?.join()
                if (!isActive || closed || navigationGeneration.get() != gen) return@launch
                selectFloorLocked(floor, expectedGeneration = gen, rollbackFloor = previousFloor)
            }
        )
    }

    private fun selectFloorLocked(
        floor: Int,
        expectedGeneration: Long? = null,
        rollbackFloor: Int? = null
    ) {
        synchronized(engineLock) {
            if (closed) return
            if (expectedGeneration != null && navigationGeneration.get() != expectedGeneration) return
            val current = _state.value
            if (rollbackFloor == null && current.activeFloor == floor) return
            if (current.renderBatch?.activeFloor == floor && current.activeFloor == floor) return
            val engine = nativeEngine ?: return
            try {
                val effectiveTs = effectiveTimestampIso(current.timestampIso)
                val batch = engine.getRenderBatch(floor, effectiveTs)
                val refreshedResults = runSearchIfActiveLocked(
                    engine = engine,
                    query = current.searchQuery,
                    poiFilter = current.activePoiFilter,
                    activeFloor = floor
                )
                val keepSelected = current.selectedFeature?.let { sel ->
                    sel.layer != MapLayer.ROOM || sel.floor == null || sel.floor == floor
                } ?: false
                val nextSelected = if (keepSelected) current.selectedFeature else null
                val floors = resolveAvailableFloorsLocked(engine, nextSelected, batch)
                commitState { prev ->
                    val nextGeoRev = nextGeometryRevision(prev.renderBatch, batch, prev.geometryRevision)
                    prev.copy(
                        activeFloor = floor,
                        renderBatch = batch,
                        geometryRevision = nextGeoRev,
                        availableFloors = floors,
                        selectedFeature = nextSelected,
                        selectedOccupancy = if (keepSelected) prev.selectedOccupancy else null,
                        selectedBuildingOccupancy = if (keepSelected) prev.selectedBuildingOccupancy else emptyList(),
                        searchResults = refreshedResults,
                        errorMessage = null
                    )
                }
            } catch (err: Throwable) {
                commitState { prev ->
                    prev.copy(
                        activeFloor = rollbackFloor ?: prev.activeFloor,
                        errorMessage = err.message
                    )
                }
            }
        }
    }

    fun updateTimestamp(timestampIso: String?) {
        val scope = controllerScope
        if (scope == null) {
            updateTimestampLocked(timestampIso)
            return
        }
        val gen = timestampGeneration.incrementAndGet()
        scope.launch {
            loadJob?.join()
            if (!isActive || closed || timestampGeneration.get() != gen) return@launch
            updateTimestampLocked(timestampIso, expectedGeneration = gen)
        }
    }

    private fun updateTimestampLocked(timestampIso: String?, expectedGeneration: Long? = null) {
        synchronized(engineLock) {
            if (closed) return
            if (expectedGeneration != null && timestampGeneration.get() != expectedGeneration) return
            val engine = nativeEngine ?: return
            try {
                val current = _state.value
                val floor = current.activeFloor
                val effectiveTs = effectiveTimestampIso(timestampIso)
                val batch = engine.getRenderBatch(floor, effectiveTs)
                val selected = current.selectedFeature
                val occ = resolveOccupancyLocked(engine, selected, effectiveTs)
                val buildingOcc = resolveBuildingOccupancyLocked(engine, selected, effectiveTs)
                val floors = resolveAvailableFloorsLocked(engine, selected, batch)
                commitState { prev ->
                    val nextGeoRev = nextGeometryRevision(prev.renderBatch, batch, prev.geometryRevision)
                    prev.copy(
                        timestampIso = timestampIso,
                        renderBatch = batch,
                        geometryRevision = nextGeoRev,
                        availableFloors = floors,
                        selectedOccupancy = occ,
                        selectedBuildingOccupancy = buildingOcc,
                        errorMessage = null
                    )
                }
            } catch (err: Throwable) {
                commitState { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        cancelSearchJob()
        val scope = controllerScope
        if (scope == null) {
            synchronized(engineLock) {
                if (closed) return
                val engine = nativeEngine
                if (engine == null) {
                    commitState { it.copy(searchQuery = query, searchResults = emptyList()) }
                    return
                }
                val current = _state.value
                val results = runSearchIfActiveLocked(
                    engine = engine,
                    query = query,
                    poiFilter = current.activePoiFilter,
                    activeFloor = current.activeFloor
                )
                commitState {
                    it.copy(
                        searchQuery = query,
                        searchResults = results
                    )
                }
            }
            return
        }

        val currentFilter = _state.value.activePoiFilter
        if (query.isBlank() && currentFilter == null) {
            commitState { it.copy(searchQuery = query, searchResults = emptyList()) }
            return
        }
        commitState { it.copy(searchQuery = query) }
        replaceSearchJob(
            scope.launch {
                if (searchDebounceMs > 0L) {
                    delay(searchDebounceMs)
                }
                loadJob?.join()
                if (!isActive || closed) return@launch
                synchronized(engineLock) {
                    if (!isActive || closed) return@synchronized
                    val engine = nativeEngine
                    if (engine == null) {
                        commitState { it.copy(searchResults = emptyList()) }
                        return@synchronized
                    }
                    val current = _state.value
                    if (current.searchQuery != query) return@synchronized
                    val campusAtStart = current.activeCampusId
                    val floorAtStart = current.activeFloor
                    val results = runSearchIfActiveLocked(
                        engine = engine,
                        query = query,
                        poiFilter = current.activePoiFilter,
                        activeFloor = floorAtStart
                    )
                    commitState { latest ->
                        if (latest.searchQuery == query &&
                            latest.activeCampusId == campusAtStart &&
                            latest.activeFloor == floorAtStart
                        ) {
                            latest.copy(searchResults = results)
                        } else {
                            latest
                        }
                    }
                }
            }
        )
    }

    fun togglePoiFilter(poiType: PoiType) {
        cancelSearchJob()
        val scope = controllerScope
        if (scope == null) {
            synchronized(engineLock) {
                if (closed) return
                val current = _state.value
                val nextFilter = if (current.activePoiFilter == poiType) null else poiType
                val engine = nativeEngine
                if (engine == null) {
                    commitState { it.copy(activePoiFilter = nextFilter, searchResults = emptyList()) }
                    return
                }
                val results = runSearchIfActiveLocked(
                    engine = engine,
                    query = current.searchQuery,
                    poiFilter = nextFilter,
                    activeFloor = current.activeFloor
                )
                commitState {
                    it.copy(
                        activePoiFilter = nextFilter,
                        searchResults = results
                    )
                }
            }
            return
        }

        var queryNow = ""
        var nextFilterNow: PoiType? = null
        commitState { current ->
            val nextFilter = if (current.activePoiFilter == poiType) null else poiType
            queryNow = current.searchQuery
            nextFilterNow = nextFilter
            if (nextFilter == null && queryNow.isBlank()) {
                current.copy(activePoiFilter = null, searchResults = emptyList())
            } else {
                current.copy(activePoiFilter = nextFilter)
            }
        }
        if (nextFilterNow == null && queryNow.isBlank()) {
            return
        }
        replaceSearchJob(
            scope.launch {
                loadJob?.join()
                if (!isActive || closed) return@launch
                synchronized(engineLock) {
                    if (!isActive || closed) return@synchronized
                    val engine = nativeEngine ?: return@synchronized
                    val current = _state.value
                    val campusAtStart = current.activeCampusId
                    val floorAtStart = current.activeFloor
                    val results = runSearchIfActiveLocked(
                        engine = engine,
                        query = current.searchQuery,
                        poiFilter = current.activePoiFilter,
                        activeFloor = floorAtStart
                    )
                    commitState { latest ->
                        if (latest.activePoiFilter == current.activePoiFilter &&
                            latest.searchQuery == current.searchQuery &&
                            latest.activeCampusId == campusAtStart &&
                            latest.activeFloor == floorAtStart
                        ) {
                            latest.copy(searchResults = results)
                        } else {
                            latest
                        }
                    }
                }
            }
        )
    }

    fun clearSearchAndFilters() {
        cancelSearchJob()
        commitState {
            it.copy(
                searchQuery = "",
                activePoiFilter = null,
                searchResults = emptyList()
            )
        }
    }

    fun selectSearchResult(result: SearchResult) {
        cancelSearchJob()
        val scope = controllerScope
        if (scope == null) {
            synchronized(engineLock) {
                if (closed) return
                focusFeatureLocked(result.feature.id)
                commitState {
                    it.copy(
                        searchQuery = "",
                        searchResults = emptyList()
                    )
                }
            }
            return
        }

        commitState {
            it.copy(
                searchQuery = "",
                searchResults = emptyList()
            )
        }
        focusFeature(result.feature.id)
    }

    fun toggleFreeRoomsMode() {
        setFreeRoomsMode(!_state.value.isFreeRoomsModeEnabled)
    }

    fun setFreeRoomsMode(enabled: Boolean) {
        val scope = controllerScope
        if (scope == null) {
            setFreeRoomsModeLocked(enabled)
            return
        }
        commitState { it.copy(isFreeRoomsModeEnabled = enabled) }
        if (!enabled) return
        val current = _state.value
        if (current.timestampIso != null && current.renderBatch != null) return

        val gen = timestampGeneration.incrementAndGet()
        scope.launch {
            loadJob?.join()
            if (!isActive || closed || timestampGeneration.get() != gen) return@launch
            synchronized(engineLock) {
                if (!isActive || closed || timestampGeneration.get() != gen) return@synchronized
                val engine = nativeEngine ?: return@synchronized
                val latest = _state.value
                if (!latest.isFreeRoomsModeEnabled) return@synchronized
                val refreshedBatch = runCatching {
                    engine.getRenderBatch(latest.activeFloor, effectiveTimestampIso(latest.timestampIso))
                }.getOrNull() ?: return@synchronized
                val floors = resolveAvailableFloorsLocked(engine, latest.selectedFeature, refreshedBatch)
                commitState { prev ->
                    val nextGeoRev = nextGeometryRevision(prev.renderBatch, refreshedBatch, prev.geometryRevision)
                    prev.copy(
                        renderBatch = refreshedBatch,
                        geometryRevision = nextGeoRev,
                        availableFloors = floors
                    )
                }
            }
        }
    }

    private fun setFreeRoomsModeLocked(enabled: Boolean) {
        synchronized(engineLock) {
            if (closed) return
            val engine = nativeEngine
            if (engine == null) {
                commitState { it.copy(isFreeRoomsModeEnabled = enabled) }
                return
            }
            val current = _state.value
            val refreshedBatch = if (enabled && current.timestampIso == null) {
                runCatching {
                    engine.getRenderBatch(current.activeFloor, effectiveTimestampIso(null))
                }.getOrNull()
            } else {
                null
            }
            commitState { prev ->
                val targetBatch = refreshedBatch ?: prev.renderBatch
                val nextGeoRev = if (refreshedBatch != null) {
                    nextGeometryRevision(prev.renderBatch, refreshedBatch, prev.geometryRevision)
                } else {
                    prev.geometryRevision
                }
                prev.copy(
                    isFreeRoomsModeEnabled = enabled,
                    renderBatch = targetBatch,
                    geometryRevision = nextGeoRev
                )
            }
        }
    }

    fun clearResolutionNotice() {
        commitState { it.copy(resolutionNotice = null) }
    }

    fun currentFocusGeneration(): Long = focusGeneration.get()

    fun onMapTabActiveChanged(
        isActive: Boolean,
        resetPrefs: MapInactivityResetPrefs = MapInactivityResetPrefs(),
        defaultCampusId: String? = null
    ) {
        if (!isActive) {
            cancelSearchJob()
            synchronized(inactivityLock) {
                if (isMapTabActive && lastInactiveMonotonicMs == null) {
                    lastInactiveMonotonicMs = monotonicClockMs()
                    focusGenerationAtInactivityStart = focusGeneration.get()
                }
                isMapTabActive = false
            }
            return
        }

        val shouldEvaluate = synchronized(inactivityLock) {
            isMapTabActive = true
            isAppInForeground
        }
        if (shouldEvaluate) {
            evaluateInactivityResetIfNeeded(resetPrefs, defaultCampusId)
        }
    }

    fun onAppForegroundChanged(
        isForeground: Boolean,
        resetPrefs: MapInactivityResetPrefs = MapInactivityResetPrefs(),
        defaultCampusId: String? = null
    ) {
        if (!isForeground) {
            cancelSearchJob()
            synchronized(inactivityLock) {
                if (isAppInForeground && lastInactiveMonotonicMs == null) {
                    lastInactiveMonotonicMs = monotonicClockMs()
                    focusGenerationAtInactivityStart = focusGeneration.get()
                }
                isAppInForeground = false
            }
            return
        }

        val shouldEvaluate = synchronized(inactivityLock) {
            isAppInForeground = true
            isMapTabActive
        }
        if (shouldEvaluate) {
            evaluateInactivityResetIfNeeded(resetPrefs, defaultCampusId)
        }
    }

    private fun evaluateInactivityResetIfNeeded(
        resetPrefs: MapInactivityResetPrefs,
        defaultCampusId: String?
    ) {
        val (inactiveSince, savedFocusGen) = synchronized(inactivityLock) {
            val start = lastInactiveMonotonicMs ?: return
            val gen = focusGenerationAtInactivityStart
            lastInactiveMonotonicMs = null
            start to gen
        }

        if (focusGeneration.get() != savedFocusGen) {
            CampusUiBreadcrumbs.record("map_ttl", "skipped_focus_gen")
            return
        }

        val elapsedMs = monotonicClockMs() - inactiveSince
        if (elapsedMs < MAP_INACTIVITY_TTL_MS) {
            return
        }

        if (!resetPrefs.hasAnyResetEnabled) {
            CampusUiBreadcrumbs.record("map_ttl", "expired_all_disabled")
            return
        }

        applyInactivityReset(resetPrefs, defaultCampusId)
    }

    private fun applyInactivityReset(
        resetPrefs: MapInactivityResetPrefs,
        defaultCampusId: String?
    ) {
        cancelSearchJob()
        val scope = controllerScope
        if (scope == null) {
            applyInactivityResetLocked(resetPrefs, defaultCampusId)
            return
        }
        val gen = navigationGeneration.incrementAndGet()
        tapGeneration.incrementAndGet()
        replaceMapActionJob(
            scope.launch {
                loadJob?.join()
                if (!isActive || closed || navigationGeneration.get() != gen) return@launch
                applyInactivityResetLocked(resetPrefs, defaultCampusId, expectedGeneration = gen)
            }
        )
    }

    private fun applyInactivityResetLocked(
        resetPrefs: MapInactivityResetPrefs,
        defaultCampusId: String?,
        expectedGeneration: Long? = null
    ) {
        synchronized(engineLock) {
            if (closed) return
            if (expectedGeneration != null && navigationGeneration.get() != expectedGeneration) return
            val engine = nativeEngine
            val current = _state.value

            val targetDefaultCampusId = defaultCampusId
                ?.trim()
                ?.takeIf { it.isNotEmpty() && current.campuses.any { c -> c.campusId == it } }
            val shouldSwitchCampus = resetPrefs.resetToDefaultCampus &&
                targetDefaultCampusId != null &&
                targetDefaultCampusId != current.activeCampusId

            val nextQuery = if (resetPrefs.resetSelectionAndFilters) "" else current.searchQuery
            val nextPoiFilter = if (resetPrefs.resetSelectionAndFilters) null else current.activePoiFilter
            val nextFreeRooms = if (resetPrefs.resetSelectionAndFilters) false else current.isFreeRoomsModeEnabled

            if (engine == null) {
                commitState { prev ->
                    prev.copy(
                        selectedFeature = if (resetPrefs.resetSelectionAndFilters) null else prev.selectedFeature,
                        selectedOccupancy = if (resetPrefs.resetSelectionAndFilters) null else prev.selectedOccupancy,
                        selectedBuildingOccupancy = if (resetPrefs.resetSelectionAndFilters) emptyList() else prev.selectedBuildingOccupancy,
                        searchQuery = nextQuery,
                        activePoiFilter = nextPoiFilter,
                        searchResults = if (resetPrefs.resetSelectionAndFilters) emptyList() else prev.searchResults,
                        isFreeRoomsModeEnabled = nextFreeRooms,
                        resolutionNotice = if (resetPrefs.resetSelectionAndFilters) null else prev.resolutionNotice
                    )
                }
                return
            }

            try {
                if (shouldSwitchCampus) {
                    val summary = engine.setActiveCampus(targetDefaultCampusId!!)
                    val effectiveTs = effectiveTimestampIso(current.timestampIso)
                    val batch = engine.getRenderBatch(summary.defaultFloor, effectiveTs)
                    val refreshedResults = runSearchIfActiveLocked(
                        engine = engine,
                        query = nextQuery,
                        poiFilter = nextPoiFilter,
                        activeFloor = summary.defaultFloor
                    )
                    val floors = resolveAvailableFloorsLocked(engine, null, batch)
                    commitState { prev ->
                        val nextGeoRev = nextGeometryRevision(prev.renderBatch, batch, prev.geometryRevision)
                        prev.copy(
                            activeCampusId = summary.campusId,
                            activeFloor = summary.defaultFloor,
                            renderBatch = batch,
                            geometryRevision = nextGeoRev,
                            availableFloors = floors,
                            selectedFeature = null,
                            selectedOccupancy = null,
                            selectedBuildingOccupancy = emptyList(),
                            searchQuery = nextQuery,
                            activePoiFilter = nextPoiFilter,
                            searchResults = refreshedResults,
                            isFreeRoomsModeEnabled = nextFreeRooms,
                            pendingFocus = CameraFocus(
                                campusId = summary.campusId,
                                featureId = summary.campusId,
                                targetFloor = summary.defaultFloor,
                                bounds = summary.bounds
                            ),
                            resolutionNotice = null,
                            errorMessage = null
                        )
                    }
                    CampusUiBreadcrumbs.record("map_ttl", "reset_default_campus")
                    return
                }

                val activeSummary = current.campuses.firstOrNull { it.campusId == current.activeCampusId }
                val targetFloor = if (resetPrefs.resetCameraAndFloor) {
                    activeSummary?.defaultFloor ?: 0
                } else {
                    current.activeFloor
                }
                val floorChanged = targetFloor != current.activeFloor
                val effectiveTs = effectiveTimestampIso(current.timestampIso)
                val nextBatch = if (floorChanged || current.renderBatch == null) {
                    engine.getRenderBatch(targetFloor, effectiveTs)
                } else {
                    current.renderBatch
                }
                val keepSelection = !resetPrefs.resetSelectionAndFilters &&
                    current.selectedFeature?.let { sel ->
                        sel.layer != MapLayer.ROOM || sel.floor == null || sel.floor == targetFloor
                    } == true
                val nextSelected = if (keepSelection) current.selectedFeature else null
                val nextOcc = if (keepSelection) current.selectedOccupancy else null
                val nextBuildingOcc = if (keepSelection) current.selectedBuildingOccupancy else emptyList()
                val refreshedResults = runSearchIfActiveLocked(
                    engine = engine,
                    query = nextQuery,
                    poiFilter = nextPoiFilter,
                    activeFloor = targetFloor
                )
                val floors = resolveAvailableFloorsLocked(engine, nextSelected, nextBatch)
                val nextPendingFocus = if (resetPrefs.resetCameraAndFloor && activeSummary != null) {
                    CameraFocus(
                        campusId = activeSummary.campusId,
                        featureId = activeSummary.campusId,
                        targetFloor = targetFloor,
                        bounds = activeSummary.bounds
                    )
                } else {
                    current.pendingFocus
                }

                commitState { prev ->
                    val nextGeoRev = nextGeometryRevision(prev.renderBatch, nextBatch, prev.geometryRevision)
                    prev.copy(
                        activeFloor = targetFloor,
                        renderBatch = nextBatch,
                        geometryRevision = nextGeoRev,
                        availableFloors = floors,
                        selectedFeature = nextSelected,
                        selectedOccupancy = nextOcc,
                        selectedBuildingOccupancy = nextBuildingOcc,
                        searchQuery = nextQuery,
                        activePoiFilter = nextPoiFilter,
                        searchResults = refreshedResults,
                        isFreeRoomsModeEnabled = nextFreeRooms,
                        pendingFocus = nextPendingFocus,
                        resolutionNotice = if (resetPrefs.resetSelectionAndFilters) null else prev.resolutionNotice,
                        errorMessage = null
                    )
                }
                CampusUiBreadcrumbs.record(
                    "map_ttl",
                    "reset_sel=${resetPrefs.resetSelectionAndFilters}_cam=${resetPrefs.resetCameraAndFloor}"
                )
            } catch (err: Throwable) {
                commitState { it.copy(errorMessage = err.message) }
            }
        }
    }

    private fun prepareExternalMeetingFocus(): Long {
        cancelSearchJob()
        val nextFocusGen = focusGeneration.incrementAndGet()
        synchronized(inactivityLock) {
            lastInactiveMonotonicMs = null
            focusGenerationAtInactivityStart = nextFocusGen
        }
        commitState { prev ->
            prev.copy(
                searchQuery = "",
                activePoiFilter = null,
                searchResults = emptyList(),
                isFreeRoomsModeEnabled = false,
                resolutionNotice = null
            )
        }
        CampusUiBreadcrumbs.record("map_focus", "open_meeting_gen_$nextFocusGen")
        return nextFocusGen
    }

    fun onMapTap(mapX: Float, mapY: Float, zoom: Float) {
        val scope = controllerScope
        if (scope == null) {
            handleTap(mapX, mapY, zoom)
            return
        }
        val gen = tapGeneration.incrementAndGet()
        val navGen = navigationGeneration.get()
        scope.launch {
            loadJob?.join()
            if (!isActive || closed || tapGeneration.get() != gen || navigationGeneration.get() != navGen) return@launch
            handleTap(mapX, mapY, zoom, expectedTapGen = gen, expectedNavGen = navGen)
        }
    }

    fun handleTap(
        mapX: Float,
        mapY: Float,
        zoom: Float,
        expectedTapGen: Long? = null,
        expectedNavGen: Long? = null
    ): MapHit? {
        synchronized(engineLock) {
            if (closed) return null
            if (expectedTapGen != null && tapGeneration.get() != expectedTapGen) return null
            if (expectedNavGen != null && navigationGeneration.get() != expectedNavGen) return null
            val engine = nativeEngine ?: return null
            val current = _state.value
            val hit = try {
                engine.hitTest(mapX, mapY, current.activeFloor, zoom)
            } catch (err: Throwable) {
                commitState { it.copy(errorMessage = err.message) }
                return null
            }
            if (hit == null) {
                val floors = resolveAvailableFloorsLocked(engine, null, current.renderBatch)
                commitState {
                    it.copy(
                        selectedFeature = null,
                        selectedOccupancy = null,
                        selectedBuildingOccupancy = emptyList(),
                        availableFloors = floors
                    )
                }
                return null
            }
            val effectiveTs = effectiveTimestampIso(current.timestampIso)
            val occ = resolveOccupancyLocked(engine, hit.feature, effectiveTs)
            val buildingOcc = resolveBuildingOccupancyLocked(engine, hit.feature, effectiveTs)
            val floors = resolveAvailableFloorsLocked(engine, hit.feature, current.renderBatch)
            commitState {
                it.copy(
                    selectedFeature = hit.feature,
                    selectedOccupancy = occ,
                    selectedBuildingOccupancy = buildingOcc,
                    availableFloors = floors,
                    errorMessage = null
                )
            }
            return hit
        }
    }

    fun focusFeature(featureId: String) {
        val scope = controllerScope
        if (scope == null) {
            synchronized(engineLock) {
                if (closed) return
                focusFeatureLocked(featureId)
            }
            return
        }
        val gen = navigationGeneration.incrementAndGet()
        tapGeneration.incrementAndGet()
        replaceMapActionJob(
            scope.launch {
                loadJob?.join()
                if (!isActive || closed || navigationGeneration.get() != gen) return@launch
                synchronized(engineLock) {
                    if (!isActive || closed || navigationGeneration.get() != gen) return@synchronized
                    focusFeatureLocked(featureId)
                }
            }
        )
    }

    private fun focusFeatureLocked(featureId: String) {
        val engine = nativeEngine ?: return
        try {
            val focus = engine.getCameraFocus(featureId) ?: return
            val prepared = prepareCameraFocusLocked(engine, focus)
            val batch = prepared?.batch
            val feat = runCatching { engine.getFeature(focus.featureId) }.getOrNull()
            val effectiveTs = effectiveTimestampIso(_state.value.timestampIso)
            val occ = resolveOccupancyLocked(engine, feat, effectiveTs)
            val buildingOcc = resolveBuildingOccupancyLocked(engine, feat, effectiveTs)
            val floors = resolveAvailableFloorsLocked(engine, feat, batch ?: _state.value.renderBatch)
            commitState { prev ->
                val targetBatch = batch ?: prev.renderBatch
                val nextGeoRev = if (batch != null) {
                    nextGeometryRevision(prev.renderBatch, batch, prev.geometryRevision)
                } else {
                    prev.geometryRevision
                }
                prev.copy(
                    activeCampusId = prepared?.focus?.campusId ?: prev.activeCampusId,
                    activeFloor = prepared?.focus?.targetFloor ?: prev.activeFloor,
                    renderBatch = targetBatch,
                    geometryRevision = nextGeoRev,
                    pendingFocus = prepared?.focus ?: prev.pendingFocus,
                    selectedFeature = feat,
                    selectedOccupancy = occ,
                    selectedBuildingOccupancy = buildingOcc,
                    availableFloors = floors,
                    errorMessage = null
                )
            }
        } catch (err: Throwable) {
            commitState { it.copy(errorMessage = err.message) }
        }
    }

    fun resolveMeetingAsync(
        courseCode: String,
        section: String,
        weekday: Int,
        startTime: String,
        fallbackBuildingRaw: String
    ) {
        val scope = controllerScope
        if (scope == null) {
            resolveMeeting(courseCode, section, weekday, startTime, fallbackBuildingRaw)
            return
        }
        prepareExternalMeetingFocus()
        val gen = navigationGeneration.incrementAndGet()
        tapGeneration.incrementAndGet()
        replaceMapActionJob(
            scope.launch {
                loadJob?.join()
                if (!isActive || closed || navigationGeneration.get() != gen) return@launch
                resolveMeeting(
                    courseCode = courseCode,
                    section = section,
                    weekday = weekday,
                    startTime = startTime,
                    fallbackBuildingRaw = fallbackBuildingRaw,
                    expectedNavGen = gen,
                    alreadyPreparedExternalFocus = true
                )
            }
        )
    }

    fun resolveMeeting(
        courseCode: String,
        section: String,
        weekday: Int,
        startTime: String,
        fallbackBuildingRaw: String,
        expectedNavGen: Long? = null,
        alreadyPreparedExternalFocus: Boolean = false
    ): Resolution {
        if (!alreadyPreparedExternalFocus) {
            prepareExternalMeetingFocus()
        }
        synchronized(engineLock) {
            if (closed) return Resolution.Unmapped
            if (expectedNavGen != null && navigationGeneration.get() != expectedNavGen) return Resolution.Unmapped
            val engine = nativeEngine ?: return Resolution.Unmapped
            val res = try {
                engine.resolveMeeting(
                    courseCode = courseCode,
                    section = section,
                    weekday = weekday.coerceAtLeast(1).toUInt(),
                    startTime = startTime,
                    fallbackBuildingRaw = fallbackBuildingRaw
                )
            } catch (err: Throwable) {
                commitState { it.copy(errorMessage = err.message) }
                return Resolution.Unmapped
            }
            val effectiveTs = effectiveTimestampIso(_state.value.timestampIso)
            when (res) {
                is Resolution.ExactRoom -> {
                    val prepared = prepareCameraFocusLocked(engine, res.cameraFocus)
                    val batch = prepared?.batch
                    val isBuildingFallbackFocus = res.cameraFocus.featureId != res.roomId
                    val feat = if (isBuildingFallbackFocus) {
                        runCatching { engine.getFeature(res.cameraFocus.featureId) }.getOrNull()
                            ?: runCatching { engine.getFeature(res.buildingId) }.getOrNull()
                    } else {
                        runCatching { engine.getFeature(res.roomId) }.getOrNull()
                            ?: runCatching { engine.getFeature(res.buildingId) }.getOrNull()
                    }
                    val occ = if (!isBuildingFallbackFocus) {
                        resolveOccupancyLocked(engine, feat, effectiveTs)
                    } else {
                        null
                    }
                    val buildingOcc = if (isBuildingFallbackFocus && feat != null) {
                        resolveBuildingOccupancyLocked(engine, feat, effectiveTs)
                    } else {
                        emptyList()
                    }
                    val floors = resolveAvailableFloorsLocked(engine, feat, batch ?: _state.value.renderBatch)
                    commitState { prev ->
                        val targetBatch = batch ?: prev.renderBatch
                        val nextGeoRev = if (batch != null) {
                            nextGeometryRevision(prev.renderBatch, batch, prev.geometryRevision)
                        } else {
                            prev.geometryRevision
                        }
                        prev.copy(
                            activeCampusId = prepared?.focus?.campusId ?: prev.activeCampusId,
                            activeFloor = prepared?.focus?.targetFloor ?: prev.activeFloor,
                            renderBatch = targetBatch,
                            geometryRevision = nextGeoRev,
                            pendingFocus = prepared?.focus ?: prev.pendingFocus,
                            selectedFeature = feat,
                            selectedOccupancy = occ,
                            selectedBuildingOccupancy = buildingOcc,
                            availableFloors = floors,
                            resolutionNotice = if (isBuildingFallbackFocus) {
                                "Sala ${res.roomId} sem planta interna — exibindo o prédio."
                            } else {
                                null
                            },
                            errorMessage = null
                        )
                    }
                }
                is Resolution.BuildingFallback -> {
                    val prepared = prepareCameraFocusLocked(engine, res.cameraFocus)
                    val batch = prepared?.batch
                    val feat = runCatching { engine.getFeature(res.buildingId) }.getOrNull()
                    val buildingOcc = if (feat != null) {
                        resolveBuildingOccupancyLocked(engine, feat, effectiveTs)
                    } else {
                        runCatching { engine.listBuildingOccupancy(res.buildingId, effectiveTs) }
                            .getOrDefault(emptyList())
                    }
                    val floors = resolveAvailableFloorsLocked(engine, feat, batch ?: _state.value.renderBatch)
                    commitState { prev ->
                        val targetBatch = batch ?: prev.renderBatch
                        val nextGeoRev = if (batch != null) {
                            nextGeometryRevision(prev.renderBatch, batch, prev.geometryRevision)
                        } else {
                            prev.geometryRevision
                        }
                        prev.copy(
                            activeCampusId = prepared?.focus?.campusId ?: prev.activeCampusId,
                            activeFloor = prepared?.focus?.targetFloor ?: prev.activeFloor,
                            renderBatch = targetBatch,
                            geometryRevision = nextGeoRev,
                            pendingFocus = prepared?.focus ?: prev.pendingFocus,
                            selectedFeature = feat,
                            selectedOccupancy = null,
                            selectedBuildingOccupancy = buildingOcc,
                            availableFloors = floors,
                            resolutionNotice = "Sala específica sem mapa interno — exibindo o prédio.",
                            errorMessage = null
                        )
                    }
                }
                Resolution.Unmapped -> {
                    commitState {
                        it.copy(
                            resolutionNotice = "Local não mapeado neste campus. Use a busca para encontrar o prédio."
                        )
                    }
                }
            }
            return res
        }
    }

    fun consumePendingFocus() {
        commitState { it.copy(pendingFocus = null) }
    }

    fun clearSelection() {
        val current = _state.value
        val fallbackFloors = current.renderBatch?.floorLabels.orEmpty()
        commitState {
            it.copy(
                selectedFeature = null,
                selectedOccupancy = null,
                selectedBuildingOccupancy = emptyList(),
                availableFloors = fallbackFloors
            )
        }
    }

    fun availableFloorsForUi(): List<FloorLabel> = _state.value.availableFloors

    private fun resolveAvailableFloorsLocked(
        engine: CampusMapEngineGateway?,
        selected: FeatureInfo?,
        batch: RenderBatch?
    ): List<FloorLabel> {
        if (selected != null && selected.floorLabels.isNotEmpty()) {
            return selected.floorLabels
        }
        val parentId = selected?.buildingId ?: selected?.parentId
        if (!parentId.isNullOrBlank() && engine != null) {
            val parentLabels = runCatching { engine.getFeature(parentId)?.floorLabels }.getOrNull()
            if (!parentLabels.isNullOrEmpty()) {
                return parentLabels
            }
        }
        return batch?.floorLabels.orEmpty()
    }

    private data class PreparedCameraFocus(
        val focus: CameraFocus,
        val batch: RenderBatch?
    )

    private fun prepareCameraFocusLocked(
        engine: CampusMapEngineGateway,
        focus: CameraFocus
    ): PreparedCameraFocus? {
        if (focus.campusId != _state.value.activeCampusId) {
            val switched = runCatching { engine.setActiveCampus(focus.campusId) }.isSuccess
            if (!switched) return null
        }
        val batch = runCatching {
            engine.getRenderBatch(focus.targetFloor, effectiveTimestampIso(_state.value.timestampIso))
        }.getOrNull()
        return PreparedCameraFocus(focus = focus, batch = batch)
    }

    private fun nextGeometryRevision(
        previous: RenderBatch?,
        next: RenderBatch,
        currentRevision: Long
    ): Long = if (hasSameBatchGeometry(previous, next)) {
        currentRevision
    } else {
        currentRevision + 1L
    }

    private fun runSearchIfActiveLocked(
        engine: CampusMapEngineGateway,
        query: String,
        poiFilter: PoiType?,
        activeFloor: Int
    ): List<SearchResult> {
        if (query.isBlank() && poiFilter == null) return emptyList()
        return runCatching {
            engine.search(query.trim(), poiFilter, activeFloor)
        }.getOrDefault(emptyList())
    }

    private fun resolveOccupancyLocked(
        engine: CampusMapEngineGateway,
        feature: FeatureInfo?,
        effectiveTs: String
    ): OccupancyStatus? {
        if (feature == null || feature.layer != MapLayer.ROOM) return null
        return runCatching { engine.getRoomOccupancy(feature.id, effectiveTs) }.getOrNull()
    }

    private fun resolveBuildingOccupancyLocked(
        engine: CampusMapEngineGateway,
        feature: FeatureInfo?,
        effectiveTs: String
    ): List<RoomOccupancyItem> {
        if (feature == null) return emptyList()
        if (feature.layer != MapLayer.BUILDING && feature.layer != MapLayer.CAMPUS_ZONE) {
            return emptyList()
        }
        return runCatching { engine.listBuildingOccupancy(feature.id, effectiveTs) }
            .getOrDefault(emptyList())
    }

    private fun effectiveTimestampIso(timestampIso: String?): String =
        timestampIso ?: ZonedDateTime.now(SAO_PAULO_ZONE)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    override fun close() {
        closed = true
        cancelAllJobs()
        controllerScope?.cancel()
        synchronized(engineLock) {
            nativeEngine?.close()
            nativeEngine = null
        }
    }

    internal companion object {
        const val DEFAULT_SEARCH_DEBOUNCE_MS = 75L
        const val MAP_INACTIVITY_TTL_MS = 5 * 60 * 1_000L
        val SAO_PAULO_ZONE: ZoneId = ZoneId.of("America/Sao_Paulo")
    }
}
