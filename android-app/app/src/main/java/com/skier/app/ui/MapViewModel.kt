package com.skier.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.skier.app.SkiErApplication
import com.skier.app.data.db.ActivitySegmentEntity
import com.skier.app.routing.NavigationCue
import com.skier.app.routing.PisteDifficulty
import com.skier.app.routing.ResortLandmark
import com.skier.app.routing.RouteResult
import com.skier.app.routing.RoutingGraph
import com.skier.app.routing.SkiRouter
import com.skier.app.tracking.DemoSkiSimulator
import com.skier.app.tracking.TrackingStateStore
import com.skier.app.wear.WearNavCommandBus
import com.skier.app.wear.WearSyncContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.roundToInt

data class MapLayerConfig(
    val showLabels: Boolean = true,
    val showStatusColors: Boolean = true,
    val showLifts: Boolean = true,
    val showPois: Boolean = true,
    val showTopoBase: Boolean = true,
    val hideClosed: Boolean = false,
    val visibleDifficulties: Set<PisteDifficulty> = setOf(
        PisteDifficulty.NOVICE,
        PisteDifficulty.EASY,
        PisteDifficulty.INTERMEDIATE,
        PisteDifficulty.ADVANCED,
        PisteDifficulty.EXPERT
    )
)

data class InspectedFeature(
    val name: String,
    val edgeType: String, // PISTE | LIFT | STATION | PEAK | AMENITY
    val difficulty: String?,
    val liftType: String?,
    val poiType: String?,
    val lengthM: Double,
    val eleM: Double?,
    val lat: Double,
    val lon: Double,
    val isOpen: Boolean,
    val openingHours: String,
    val note: String
)

data class SearchableFeature(
    val name: String,
    val edgeType: String,
    val subType: String,
    val lat: Double,
    val lon: Double,
    val eleM: Double?,
    val lengthM: Double
)

data class CameraFocusRequest(
    val lat: Double,
    val lon: Double,
    val zoom: Double = 14.8,
    val token: Long = System.currentTimeMillis()
)

data class SosLocationInfo(
    val lat: Double,
    val lon: Double,
    val elevationM: Double,
    val nearestReference: String,
    val distanceToReferenceM: Int
)

data class MapUiState(
    val isGraphLoaded: Boolean = false,
    val nodeCount: Int = 0,
    val landmarks: List<ResortLandmark> = emptyList(),
    val searchableFeatures: List<SearchableFeature> = emptyList(),
    val selectedStart: ResortLandmark? = null,
    val selectedDestination: ResortLandmark? = null,
    val maxDifficulty: PisteDifficulty = PisteDifficulty.INTERMEDIATE,
    val activeRoute: RouteResult? = null,
    val activeCueIndex: Int = 0,
    val routeError: String? = null,
    val layerConfig: MapLayerConfig = MapLayerConfig(),
    val inspectedFeature: InspectedFeature? = null,
    val cameraFocus: CameraFocusRequest? = null,
    val statusGeoJson: String? = null
) {
    val currentCue: NavigationCue?
        get() = activeRoute?.cues?.getOrNull(activeCueIndex)
}

class MapViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SkiErApplication
    private val navRepo = app.navGraphRepository
    private val statusRepo = app.resortStatusRepository
    private val wearSync = app.wearSyncManager
    private val skiDao = app.database.skiDao()
    private val simulator = DemoSkiSimulator(skiDao, wearSync)

    private var graph: RoutingGraph? = null
    private var router: SkiRouter? = null
    private var rawGeoJsonText: String? = null
    private var lastHapticCueIndex: Int = -1

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    val trackingState = TrackingStateStore.state
    val facilities = statusRepo.facilities
    val closedNames = statusRepo.closedNames
    val resortName = statusRepo.resortName
    val sessions = skiDao.observeSessions()
    val isDemoSimulating: StateFlow<Boolean> = simulator.isRunning

    init {
        loadRoutingGraphAndGeoJson()
        observeClosureChanges()
        observeLocationProximityForCues()
        observeWatchNavCommands()
    }

    fun observeSegments(sessionId: Long): Flow<List<ActivitySegmentEntity>> =
        skiDao.observeSegments(sessionId)

    private fun loadRoutingGraphAndGeoJson() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val loaded = navRepo.loadGraph()
                graph = loaded
                router = SkiRouter(loaded)

                val rawGeo = app.assets.open("val_thorens.geojson").bufferedReader().use { it.readText() }
                rawGeoJsonText = rawGeo
                val searchable = parseSearchableFeatures(rawGeo)
                val enrichedGeo = injectStatusIntoGeoJson(rawGeo, closedNames.value)

                val defaultStart = loaded.landmarks.firstOrNull {
                    it.label.contains("Plein Sud", ignoreCase = true) && it.label.contains("Base")
                } ?: loaded.landmarks.firstOrNull()
                val defaultDest = loaded.landmarks.firstOrNull {
                    it.label.contains("Cime Caron", ignoreCase = true) && it.label.contains("Top")
                } ?: loaded.landmarks.lastOrNull()

                _uiState.update {
                    it.copy(
                        isGraphLoaded = true,
                        nodeCount = loaded.nodes.size,
                        landmarks = loaded.landmarks,
                        searchableFeatures = searchable,
                        selectedStart = defaultStart,
                        selectedDestination = defaultDest,
                        statusGeoJson = enrichedGeo
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(routeError = "Failed to load offline graph: ${err.message}") }
            }
        }
    }

    private fun observeClosureChanges() {
        viewModelScope.launch(Dispatchers.Default) {
            closedNames.collect { closed ->
                rawGeoJsonText?.let { raw ->
                    val updatedGeo = injectStatusIntoGeoJson(raw, closed)
                    _uiState.update { state ->
                        val refreshedInspected = state.inspectedFeature?.let { insp ->
                            val isClosed = insp.name.trim().lowercase() in closed
                            insp.copy(isOpen = !isClosed)
                        }
                        state.copy(statusGeoJson = updatedGeo, inspectedFeature = refreshedInspected)
                    }
                }
                if (_uiState.value.activeRoute != null) {
                    computeRoute()
                }
            }
        }
    }

    private fun observeWatchNavCommands() {
        viewModelScope.launch {
            WearNavCommandBus.commands.collect { path ->
                when (path) {
                    WearSyncContract.PATH_CMD_NEXT_CUE -> advanceCue(1)
                    WearSyncContract.PATH_CMD_PREV_CUE -> advanceCue(-1)
                    WearSyncContract.PATH_CMD_CLEAR_ROUTE -> clearRoute()
                }
            }
        }
    }

    private fun observeLocationProximityForCues() {
        viewModelScope.launch(Dispatchers.Default) {
            combine(trackingState, _uiState) { track, ui -> track to ui }
                .collect { (track, ui) ->
                    val route = ui.activeRoute ?: return@collect
                    val cue = route.cues.getOrNull(ui.activeCueIndex) ?: return@collect
                    if (!track.hasGpsFix) return@collect

                    val distToCueM = SkiRouter.haversineM(
                        track.lat,
                        track.lon,
                        cue.targetLat,
                        cue.targetLon
                    ).roundToInt()

                    if (distToCueM <= 140 && lastHapticCueIndex != ui.activeCueIndex) {
                        lastHapticCueIndex = ui.activeCueIndex
                        val pattern = if (ui.activeCueIndex == route.cues.lastIndex) "ARRIVAL" else "TURN"
                        pushRouteToWatch(route, ui.activeCueIndex, distToCueM, pattern)
                    }

                    if (distToCueM <= 45 && ui.activeCueIndex < route.cues.lastIndex) {
                        advanceCue(1)
                    }
                }
        }
    }

    fun updateLayerConfig(transform: (MapLayerConfig) -> MapLayerConfig) {
        _uiState.update { it.copy(layerConfig = transform(it.layerConfig)) }
    }

    fun toggleDifficultyVisibility(diff: PisteDifficulty) {
        _uiState.update { state ->
            val current = state.layerConfig.visibleDifficulties
            val updated = if (diff in current && current.size > 1) current - diff else current + diff
            state.copy(layerConfig = state.layerConfig.copy(visibleDifficulties = updated))
        }
    }

    fun inspectMapFeature(
        name: String,
        edgeType: String,
        difficulty: String?,
        liftType: String?,
        poiType: String?,
        lengthM: Double,
        eleM: Double?,
        lat: Double,
        lon: Double
    ) {
        val normalized = name.trim().lowercase()
        val matchedStatus = facilities.value.firstOrNull {
            it.name.trim().lowercase() == normalized && (edgeType == it.type || edgeType !in listOf("PISTE", "LIFT"))
        }

        val inspected = InspectedFeature(
            name = name.ifBlank { edgeType },
            edgeType = edgeType,
            difficulty = difficulty?.takeIf { it.isNotBlank() },
            liftType = liftType?.takeIf { it.isNotBlank() },
            poiType = poiType?.takeIf { it.isNotBlank() },
            lengthM = lengthM,
            eleM = eleM ?: router?.nearestNode(lat, lon)?.ele,
            lat = lat,
            lon = lon,
            isOpen = matchedStatus?.isOpen ?: (normalized !in closedNames.value),
            openingHours = matchedStatus?.openingHours ?: "09:00-16:45",
            note = matchedStatus?.note ?: when (edgeType) {
                "PEAK" -> "Alpine summit"
                "STATION" -> "Lift terminal"
                "AMENITY" -> poiType?.replace("_", " ")?.replaceFirstChar { it.uppercase() } ?: "Mountain facility"
                else -> "Val Thorens / Orelle"
            }
        )
        _uiState.update { it.copy(inspectedFeature = inspected) }
    }

    fun selectSearchFeature(item: SearchableFeature) {
        _uiState.update {
            it.copy(cameraFocus = CameraFocusRequest(item.lat, item.lon, zoom = 14.8))
        }
        inspectMapFeature(
            name = item.name,
            edgeType = item.edgeType,
            difficulty = if (item.edgeType == "PISTE") item.subType else null,
            liftType = if (item.edgeType == "LIFT") item.subType else null,
            poiType = if (item.edgeType in listOf("PEAK", "STATION", "AMENITY")) item.subType else null,
            lengthM = item.lengthM,
            eleM = item.eleM,
            lat = item.lat,
            lon = item.lon
        )
    }

    fun dismissInspector() {
        _uiState.update { it.copy(inspectedFeature = null) }
    }

    fun navigateToInspected(useCurrentGpsStart: Boolean) {
        val target = _uiState.value.inspectedFeature ?: return
        val currentRouter = router ?: return
        val snapped = currentRouter.nearestNode(target.lat, target.lon) ?: return

        val destLandmark = ResortLandmark(
            label = target.name,
            edgeType = target.edgeType,
            subType = target.difficulty ?: target.liftType ?: target.poiType ?: "",
            nodeId = snapped.id,
            lat = snapped.lat,
            lon = snapped.lon,
            ele = snapped.ele
        )
        _uiState.update { it.copy(selectedDestination = destLandmark, inspectedFeature = null) }
        computeRoute(useCurrentGpsStart = useCurrentGpsStart)
    }

    fun setInspectedAsStart() {
        val target = _uiState.value.inspectedFeature ?: return
        val currentRouter = router ?: return
        val snapped = currentRouter.nearestNode(target.lat, target.lon) ?: return

        val startLandmark = ResortLandmark(
            label = target.name,
            edgeType = target.edgeType,
            subType = target.difficulty ?: target.liftType ?: target.poiType ?: "",
            nodeId = snapped.id,
            lat = snapped.lat,
            lon = snapped.lon,
            ele = snapped.ele
        )
        _uiState.update { it.copy(selectedStart = startLandmark, inspectedFeature = null) }
    }

    fun centerCameraOnUser() {
        val track = trackingState.value
        _uiState.update {
            it.copy(cameraFocus = CameraFocusRequest(track.lat, track.lon, zoom = 14.6))
        }
    }

    fun resolveSosInfo(): SosLocationInfo {
        val track = trackingState.value
        val currentGraph = graph
        val nearestNode = router?.nearestNode(track.lat, track.lon)
        var label = "Val Thorens Sector"
        var distM = 0
        if (nearestNode != null && currentGraph != null) {
            distM = SkiRouter.haversineM(track.lat, track.lon, nearestNode.lat, nearestNode.lon).roundToInt()
            val edge = currentGraph.adjacency[nearestNode.id]
                ?.firstOrNull { it.edgeType != "CONNECTOR" && it.name.isNotBlank() }
            if (edge != null) {
                label = "${edge.name} (${edge.edgeType})"
            }
        }
        return SosLocationInfo(
            lat = track.lat,
            lon = track.lon,
            elevationM = track.elevationM,
            nearestReference = label,
            distanceToReferenceM = distM
        )
    }

    fun toggleDemoSimulation() {
        if (simulator.isRunning.value) {
            simulator.stop()
            return
        }
        val currentGraph = graph ?: return
        val currentRouter = router ?: return

        viewModelScope.launch(Dispatchers.Default) {
            // Use active route if present, otherwise compute iconic Plein Sud -> Cime Caron demo route
            var route = _uiState.value.activeRoute
            if (route == null) {
                val start = _uiState.value.selectedStart ?: currentGraph.landmarks.firstOrNull()
                val dest = _uiState.value.selectedDestination ?: currentGraph.landmarks.lastOrNull()
                if (start != null && dest != null) {
                    route = currentRouter.findRoute(
                        startNodeId = start.nodeId,
                        goalNodeId = dest.nodeId,
                        maxDifficulty = PisteDifficulty.EXPERT,
                        closedNamesLower = closedNames.value
                    )
                    if (route != null) {
                        _uiState.update { it.copy(activeRoute = route, activeCueIndex = 0, routeError = null) }
                        pushRouteToWatch(route, 0, route.cues.firstOrNull()?.segmentLengthM?.roundToInt() ?: 0, "TURN")
                    }
                }
            }
            val edges = route?.edges ?: return@launch
            simulator.start(viewModelScope, currentGraph, edges)
        }
    }

    fun setMaxDifficulty(difficulty: PisteDifficulty) {
        _uiState.update { it.copy(maxDifficulty = difficulty) }
        if (_uiState.value.activeRoute != null) {
            computeRoute()
        }
    }

    fun setStartLandmark(landmark: ResortLandmark?) {
        _uiState.update { it.copy(selectedStart = landmark) }
    }

    fun setDestinationLandmark(landmark: ResortLandmark?) {
        _uiState.update { it.copy(selectedDestination = landmark) }
    }

    fun computeRoute(useCurrentGpsStart: Boolean = false) {
        val currentRouter = router ?: return
        val state = _uiState.value
        val dest = state.selectedDestination ?: return

        viewModelScope.launch(Dispatchers.Default) {
            val startNodeId = if (useCurrentGpsStart && trackingState.value.hasGpsFix) {
                currentRouter.nearestNode(trackingState.value.lat, trackingState.value.lon)?.id
            } else {
                state.selectedStart?.nodeId
            }

            if (startNodeId == null) {
                _uiState.update { it.copy(routeError = "Select a starting point or acquire GPS fix.") }
                return@launch
            }

            val result = currentRouter.findRoute(
                startNodeId = startNodeId,
                goalNodeId = dest.nodeId,
                maxDifficulty = state.maxDifficulty,
                closedNamesLower = closedNames.value
            )

            if (result == null) {
                _uiState.update {
                    it.copy(
                        activeRoute = null,
                        activeCueIndex = 0,
                        routeError = "No open route found matching max difficulty (${state.maxDifficulty.displayName})."
                    )
                }
                wearSync.pushNavigationState(active = false)
            } else {
                lastHapticCueIndex = -1
                _uiState.update {
                    it.copy(
                        activeRoute = result,
                        activeCueIndex = 0,
                        routeError = null,
                        cameraFocus = result.cues.firstOrNull()?.let { c ->
                            CameraFocusRequest(c.targetLat, c.targetLon, zoom = 13.8)
                        }
                    )
                }
                pushRouteToWatch(
                    route = result,
                    cueIndex = 0,
                    distanceOverrideM = result.cues.firstOrNull()?.segmentLengthM?.roundToInt() ?: 0,
                    hapticPattern = "TURN"
                )
            }
        }
    }

    fun advanceCue(delta: Int) {
        val route = _uiState.value.activeRoute ?: return
        if (route.cues.isEmpty()) return
        val nextIdx = (_uiState.value.activeCueIndex + delta).coerceIn(0, route.cues.lastIndex)
        _uiState.update { it.copy(activeCueIndex = nextIdx) }
        val cue = route.cues.getOrNull(nextIdx) ?: return
        viewModelScope.launch(Dispatchers.IO) {
            pushRouteToWatch(route, nextIdx, cue.segmentLengthM.roundToInt(), "TURN")
        }
    }

    fun clearRoute() {
        lastHapticCueIndex = -1
        _uiState.update { it.copy(activeRoute = null, activeCueIndex = 0, routeError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            wearSync.pushNavigationState(active = false)
        }
    }

    fun toggleFacilityStatus(name: String, type: String) {
        statusRepo.toggleStatus(name, type)
    }

    private suspend fun pushRouteToWatch(
        route: RouteResult,
        cueIndex: Int,
        distanceOverrideM: Int,
        hapticPattern: String
    ) {
        val remainingM = route.cues.drop(cueIndex).sumOf { it.segmentLengthM }.roundToInt()
        val frac = if (route.totalDistanceM > 0) (remainingM / route.totalDistanceM).coerceIn(0.0, 1.0) else 1.0
        val etaMin = ((route.estimatedTimeS * frac) / 60.0).roundToInt().coerceAtLeast(1)

        wearSync.pushNavigationState(
            active = true,
            destinationName = _uiState.value.selectedDestination?.label ?: "Destination",
            cues = route.cues,
            activeCueIndex = cueIndex,
            distanceToJunctionM = distanceOverrideM,
            etaMinutes = etaMin,
            remainingMeters = remainingM,
            hapticPattern = hapticPattern
        )
    }

    private fun injectStatusIntoGeoJson(raw: String, closedLower: Set<String>): String {
        val root = JSONObject(raw)
        val features = root.optJSONArray("features") ?: return raw
        for (i in 0 until features.length()) {
            val feat = features.getJSONObject(i)
            val props = feat.optJSONObject("properties") ?: continue
            val name = props.optString("name", "").trim().lowercase()
            val edgeType = props.optString("edge_type", "")
            val status = if (edgeType in listOf("PISTE", "LIFT") && name in closedLower) "CLOSED" else "OPEN"
            props.put("status", status)
            if (!props.has("label")) {
                props.put("label", props.optString("name", ""))
            }
        }
        return root.toString()
    }

    private fun parseSearchableFeatures(raw: String): List<SearchableFeature> {
        val root = JSONObject(raw)
        val features = root.optJSONArray("features") ?: return emptyList()
        val seen = LinkedHashMap<String, SearchableFeature>()

        for (i in 0 until features.length()) {
            val feat = features.getJSONObject(i)
            val props = feat.optJSONObject("properties") ?: continue
            val geom = feat.optJSONObject("geometry") ?: continue
            val name = props.optString("name", "").trim()
            if (name.isEmpty() || name.startsWith("Piste ") || name.startsWith("Lift ")) continue

            val edgeType = props.optString("edge_type", "")
            val subType = when (edgeType) {
                "PISTE" -> props.optString("difficulty", "intermediate")
                "LIFT" -> props.optString("lift_type", "lift")
                else -> props.optString("poi_type", edgeType.lowercase())
            }
            val ele = if (props.has("ele_m") && !props.isNull("ele_m")) props.optDouble("ele_m") else null
            val len = props.optDouble("length_m", 0.0)

            val coords = geom.optJSONArray("coordinates") ?: continue
            val (lon, lat) = if (geom.optString("type") == "Point") {
                coords.getDouble(0) to coords.getDouble(1)
            } else {
                val mid = coords.getJSONArray(coords.length() / 2)
                mid.getDouble(0) to mid.getDouble(1)
            }

            val key = "${edgeType}_${name.lowercase()}"
            if (!seen.containsKey(key)) {
                seen[key] = SearchableFeature(
                    name = name,
                    edgeType = edgeType,
                    subType = subType,
                    lat = lat,
                    lon = lon,
                    eleM = ele,
                    lengthM = len
                )
            }
        }
        return seen.values.sortedWith(compareBy<SearchableFeature> {
            when (it.edgeType) {
                "PEAK" -> 0
                "LIFT" -> 1
                "PISTE" -> 2
                "STATION" -> 3
                else -> 4
            }
        }.thenBy { it.name })
    }

    override fun onCleared() {
        simulator.stop()
        super.onCleared()
    }
}
