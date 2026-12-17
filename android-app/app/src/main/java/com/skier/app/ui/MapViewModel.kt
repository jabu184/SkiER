package com.skier.app.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.skier.app.SkiErApplication
import com.skier.app.data.db.ActivitySegmentEntity
import com.skier.app.routing.FacilityLiveStatus
import com.skier.app.routing.HomeLocation
import com.skier.app.routing.NavigationCue
import com.skier.app.routing.PisteDifficulty
import com.skier.app.routing.ResortLandmark
import com.skier.app.routing.ResortStatusRepository
import com.skier.app.routing.RouteResult
import com.skier.app.routing.RoutingGraph
import com.skier.app.routing.SkiRouter
import com.skier.app.tracking.TrackingStateStore
import com.skier.app.wear.WearNavCommandBus
import com.skier.app.wear.WearSyncContract
import com.skier.app.webcam.ResortWebcam
import com.skier.app.webcam.ValThorensWebcams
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
    val showWebcams: Boolean = true,
    val showLifts: Boolean = true,
    val showPois: Boolean = true,
    val showTopoBase: Boolean = true,
    val hideClosed: Boolean = false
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
    val status: FacilityLiveStatus,
    val openingHours: String,
    val closeTime: String?,
    val queueMinutes: Int?,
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
    val hasGpsFix: Boolean,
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
    val maxDifficulty: PisteDifficulty = PisteDifficulty.EXPERT,
    val activeRoute: RouteResult? = null,
    val activeCueIndex: Int = 0,
    val routeError: String? = null,
    val layerConfig: MapLayerConfig = MapLayerConfig(),
    val inspectedFeature: InspectedFeature? = null,
    val selectedWebcam: ResortWebcam? = null,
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
    private val homeRepo = app.homeLocationRepository
    private val wearSync = app.wearSyncManager
    private val skiDao = app.database.skiDao()
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(app)

    private var graph: RoutingGraph? = null
    private var router: SkiRouter? = null
    private var rawGeoJsonText: String? = null
    private var lastHapticCueIndex: Int = -1
    private var passiveGpsStarted: Boolean = false

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    val trackingState = TrackingStateStore.state
    val facilities = statusRepo.facilities
    val statusMeta = statusRepo.meta
    val closedKeys = statusRepo.closedKeys
    val homeLocation: StateFlow<HomeLocation?> = homeRepo.home
    val sessions = skiDao.observeSessions()

    private val passiveLocationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            // If TrackingService is actively recording, it already feeds TrackingStateStore at 1 Hz
            if (TrackingStateStore.state.value.isTracking) return
            TrackingStateStore.update {
                it.copy(
                    lat = loc.latitude,
                    lon = loc.longitude,
                    elevationM = if (loc.hasAltitude()) loc.altitude else it.elevationM,
                    speedKmh = if (loc.hasSpeed()) (loc.speed.coerceAtLeast(0f) * 3.6f) else 0f,
                    hasGpsFix = true
                )
            }
        }
    }

    init {
        loadRoutingGraphAndGeoJson()
        observeLiveStatusUpdates()
        observeLocationProximityForCues()
        observeWatchNavCommands()
        refreshLiveResortStatus()
    }

    fun startPassiveGpsIfPermitted() {
        if (passiveGpsStarted) return
        val hasFine = ContextCompat.checkSelfPermission(
            app,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine) return

        passiveGpsStarted = true
        // Grab cached last known location immediately for faster lock
        runCatching {
            fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null && !TrackingStateStore.state.value.isTracking) {
                    TrackingStateStore.update {
                        it.copy(
                            lat = loc.latitude,
                            lon = loc.longitude,
                            elevationM = if (loc.hasAltitude()) loc.altitude else it.elevationM,
                            hasGpsFix = true
                        )
                    }
                }
            }

            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3_000L)
                .setMinUpdateIntervalMillis(2_000L)
                .setMinUpdateDistanceMeters(2f)
                .build()
            fusedLocationClient.requestLocationUpdates(
                req,
                passiveLocationCallback,
                Looper.getMainLooper()
            )
        }
    }

    fun observeSegments(sessionId: Long): Flow<List<ActivitySegmentEntity>> =
        skiDao.observeSegments(sessionId)

    fun refreshLiveResortStatus() {
        viewModelScope.launch {
            statusRepo.refreshLiveStatus()
        }
    }

    private fun loadRoutingGraphAndGeoJson() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val loaded = navRepo.loadGraph()
                graph = loaded
                router = SkiRouter(loaded)

                val rawGeo = app.assets.open("val_thorens.geojson").bufferedReader().use { it.readText() }
                rawGeoJsonText = rawGeo
                val searchable = parseSearchableFeatures(rawGeo)
                val enrichedGeo = injectStatusIntoGeoJson(rawGeo)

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

    private fun observeLiveStatusUpdates() {
        viewModelScope.launch(Dispatchers.Default) {
            statusRepo.statusByKey.collect {
                rawGeoJsonText?.let { raw ->
                    val updatedGeo = injectStatusIntoGeoJson(raw)
                    _uiState.update { state ->
                        val refreshedInspected = state.inspectedFeature?.let { insp ->
                            val live = statusRepo.lookupStatus(insp.name, insp.edgeType.takeIf { it == "PISTE" || it == "LIFT" })
                            if (live != null) {
                                insp.copy(
                                    status = live.status,
                                    openingHours = live.openingHours,
                                    closeTime = live.closeTime,
                                    queueMinutes = live.queueMinutes,
                                    note = live.note
                                )
                            } else {
                                insp
                            }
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
        val live = statusRepo.lookupStatus(name, edgeType.takeIf { it == "PISTE" || it == "LIFT" })
        val inspected = InspectedFeature(
            name = live?.name ?: name.ifBlank { edgeType },
            edgeType = edgeType,
            difficulty = difficulty?.takeIf { it.isNotBlank() } ?: live?.subType?.takeIf { edgeType == "PISTE" },
            liftType = liftType?.takeIf { it.isNotBlank() },
            poiType = poiType?.takeIf { it.isNotBlank() },
            lengthM = lengthM,
            eleM = eleM ?: router?.nearestNode(lat, lon)?.ele,
            lat = lat,
            lon = lon,
            status = live?.status ?: FacilityLiveStatus.OPEN,
            openingHours = live?.openingHours ?: "09:00 – 16:45",
            closeTime = live?.closeTime,
            queueMinutes = live?.queueMinutes,
            note = live?.note?.takeIf { it.isNotBlank() } ?: when (edgeType) {
                "PEAK" -> "Alpine summit"
                "STATION" -> "Lift terminal"
                "AMENITY" -> poiType?.replace("_", " ")?.replaceFirstChar { it.uppercase() } ?: "Mountain facility"
                else -> "Val Thorens / Orelle"
            }
        )
        _uiState.update { it.copy(inspectedFeature = inspected) }
    }

    fun focusFacilityByName(name: String, type: String): Boolean {
        val targetNorm = ResortStatusRepository.normalizeName(name)
        val match = _uiState.value.searchableFeatures.firstOrNull { feat ->
            feat.edgeType == type && ResortStatusRepository.normalizeName(feat.name) == targetNorm
        } ?: _uiState.value.searchableFeatures.firstOrNull { feat ->
            ResortStatusRepository.normalizeName(feat.name) == targetNorm
        } ?: return false

        selectSearchFeature(match)
        return true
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

    fun selectWebcamById(webcamId: String) {
        val cam = ValThorensWebcams.findById(webcamId) ?: return
        _uiState.update { it.copy(selectedWebcam = cam, inspectedFeature = null) }
    }

    fun dismissWebcam() {
        _uiState.update { it.copy(selectedWebcam = null) }
    }

    fun navigateToWebcam(webcam: ResortWebcam) {
        val snapped = router?.nearestNode(webcam.lat, webcam.lon) ?: return
        val destLandmark = ResortLandmark(
            label = webcam.name,
            edgeType = "WEBCAM",
            subType = webcam.sector,
            nodeId = snapped.id,
            lat = snapped.lat,
            lon = snapped.lon,
            ele = webcam.elevationM.toDouble()
        )
        _uiState.update { it.copy(selectedDestination = destLandmark, selectedWebcam = null) }
        computeRoute(useCurrentGpsStart = trackingState.value.hasGpsFix)
    }

    fun setInspectedAsHome() {
        val target = _uiState.value.inspectedFeature ?: return
        val snapped = router?.nearestNode(target.lat, target.lon) ?: return
        homeRepo.setHome(
            HomeLocation(
                name = target.name,
                edgeType = target.edgeType,
                lat = target.lat,
                lon = target.lon,
                nodeId = snapped.id
            )
        )
        _uiState.update { it.copy(inspectedFeature = null) }
    }

    fun setSearchFeatureAsHome(item: SearchableFeature) {
        val snapped = router?.nearestNode(item.lat, item.lon) ?: return
        homeRepo.setHome(
            HomeLocation(
                name = item.name,
                edgeType = item.edgeType,
                lat = item.lat,
                lon = item.lon,
                nodeId = snapped.id
            )
        )
        _uiState.update {
            it.copy(cameraFocus = CameraFocusRequest(item.lat, item.lon, zoom = 14.5))
        }
    }

    fun clearHomeLocation() {
        homeRepo.clearHome()
    }

    /**
     * Routes directly back to the saved Home lift/POI from live GPS (or selected start).
     * Returns false if no Home location has been set yet.
     */
    fun navigateReturnHome(): Boolean {
        val home = homeRepo.home.value ?: return false
        val destLandmark = ResortLandmark(
            label = "Home: ${home.name}",
            edgeType = home.edgeType,
            subType = "home",
            nodeId = home.nodeId,
            lat = home.lat,
            lon = home.lon,
            ele = graph?.nodes?.get(home.nodeId)?.ele
        )
        _uiState.update { it.copy(selectedDestination = destLandmark, inspectedFeature = null) }
        computeRoute(useCurrentGpsStart = trackingState.value.hasGpsFix)
        return true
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
        if (track.hasGpsFix) {
            _uiState.update {
                it.copy(cameraFocus = CameraFocusRequest(track.lat, track.lon, zoom = 14.8))
            }
        } else {
            // Re-center on Val Thorens village if GPS is still acquiring
            _uiState.update {
                it.copy(cameraFocus = CameraFocusRequest(45.2979, 6.5800, zoom = 13.4))
            }
        }
    }

    fun resolveSosInfo(): SosLocationInfo {
        val track = trackingState.value
        val currentGraph = graph
        val nearestNode = if (track.hasGpsFix) router?.nearestNode(track.lat, track.lon) else null
        var label = if (track.hasGpsFix) "Val Thorens Sector" else "Waiting for GPS fix"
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
            hasGpsFix = track.hasGpsFix,
            elevationM = track.elevationM,
            nearestReference = label,
            distanceToReferenceM = distM
        )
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
                closedNamesLower = closedKeys.value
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

    private fun injectStatusIntoGeoJson(raw: String): String {
        val root = JSONObject(raw)
        val features = root.optJSONArray("features") ?: return raw
        for (i in 0 until features.length()) {
            val feat = features.getJSONObject(i)
            val props = feat.optJSONObject("properties") ?: continue
            val name = props.optString("name", "")
            val edgeType = props.optString("edge_type", "")

            val lookupType = when (edgeType) {
                "PISTE" -> "PISTE"
                "LIFT", "STATION" -> "LIFT"
                else -> null
            }
            val live = if (lookupType != null) statusRepo.lookupStatus(name, lookupType) else null
            val statusStr = when (live?.status) {
                FacilityLiveStatus.OPEN -> "OPEN"
                FacilityLiveStatus.FORECAST -> "FORECAST"
                FacilityLiveStatus.CLOSED -> "CLOSED"
                null -> "UNKNOWN"
            }
            props.put("status", statusStr)
            if (live != null) {
                props.put("opening_hours", live.openingHours)
            }
            if (!props.has("label")) {
                props.put("label", name)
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

            val key = "${edgeType}_${ResortStatusRepository.normalizeName(name)}"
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
                "LIFT" -> 0
                "STATION" -> 1
                "PEAK" -> 2
                "PISTE" -> 3
                else -> 4
            }
        }.thenBy { it.name })
    }

    override fun onCleared() {
        if (passiveGpsStarted) {
            fusedLocationClient.removeLocationUpdates(passiveLocationCallback)
        }
        super.onCleared()
    }
}
