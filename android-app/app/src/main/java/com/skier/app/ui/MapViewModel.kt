package com.skier.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.skier.app.SkiErApplication
import com.skier.app.routing.NavigationCue
import com.skier.app.routing.PisteDifficulty
import com.skier.app.routing.ResortLandmark
import com.skier.app.routing.RouteResult
import com.skier.app.routing.RoutingGraph
import com.skier.app.routing.SkiRouter
import com.skier.app.tracking.TrackingStateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class MapUiState(
    val isGraphLoaded: Boolean = false,
    val nodeCount: Int = 0,
    val landmarks: List<ResortLandmark> = emptyList(),
    val selectedStart: ResortLandmark? = null,
    val selectedDestination: ResortLandmark? = null,
    val maxDifficulty: PisteDifficulty = PisteDifficulty.INTERMEDIATE,
    val activeRoute: RouteResult? = null,
    val activeCueIndex: Int = 0,
    val routeError: String? = null
) {
    val currentCue: NavigationCue?
        get() = activeRoute?.cues?.getOrNull(activeCueIndex)
}

class MapViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SkiErApplication
    private val navRepo = app.navGraphRepository
    private val statusRepo = app.resortStatusRepository
    private val wearSync = app.wearSyncManager

    private var graph: RoutingGraph? = null
    private var router: SkiRouter? = null
    private var lastHapticCueIndex: Int = -1

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    val trackingState = TrackingStateStore.state
    val facilities = statusRepo.facilities
    val closedNames = statusRepo.closedNames
    val resortName = statusRepo.resortName
    val sessions = app.database.skiDao().observeSessions()

    init {
        loadRoutingGraph()
        observeClosureChangesForReroute()
        observeLocationProximityForCues()
    }

    private fun loadRoutingGraph() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val loaded = navRepo.loadGraph()
                graph = loaded
                router = SkiRouter(loaded)

                // Pre-select iconic Val Thorens route defaults (Plein Sud Base -> Cime Caron Top)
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
                        selectedStart = defaultStart,
                        selectedDestination = defaultDest
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(routeError = "Failed to load offline graph: ${err.message}") }
            }
        }
    }

    private fun observeClosureChangesForReroute() {
        viewModelScope.launch {
            closedNames.collect {
                if (_uiState.value.activeRoute != null) {
                    computeRoute()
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

                    // Trigger haptic cue on Wear OS when approaching a junction within 120m
                    if (distToCueM <= 120 && lastHapticCueIndex != ui.activeCueIndex) {
                        lastHapticCueIndex = ui.activeCueIndex
                        pushCueToWatch(cue, distanceOverrideM = distToCueM, triggerHaptic = true)
                    }

                    // Auto-advance once skier passes within 30m of the junction
                    if (distToCueM <= 30 && ui.activeCueIndex < route.cues.lastIndex) {
                        advanceCue(1)
                    }
                }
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
                wearSync.pushNavigationCue(
                    active = false,
                    instruction = "",
                    distanceMeters = 0,
                    edgeType = "",
                    difficulty = null,
                    triggerHaptic = false
                )
            } else {
                lastHapticCueIndex = -1
                _uiState.update {
                    it.copy(
                        activeRoute = result,
                        activeCueIndex = 0,
                        routeError = null
                    )
                }
                result.cues.firstOrNull()?.let { firstCue ->
                    pushCueToWatch(firstCue, distanceOverrideM = firstCue.segmentLengthM.roundToInt(), triggerHaptic = true)
                }
            }
        }
    }

    fun advanceCue(delta: Int) {
        val route = _uiState.value.activeRoute ?: return
        if (route.cues.isEmpty()) return
        val nextIdx = (_uiState.value.activeCueIndex + delta).coerceIn(0, route.cues.lastIndex)
        _uiState.update { it.copy(activeCueIndex = nextIdx) }
        route.cues.getOrNull(nextIdx)?.let { cue ->
            viewModelScope.launch(Dispatchers.IO) {
                pushCueToWatch(cue, distanceOverrideM = cue.segmentLengthM.roundToInt(), triggerHaptic = true)
            }
        }
    }

    fun clearRoute() {
        lastHapticCueIndex = -1
        _uiState.update { it.copy(activeRoute = null, activeCueIndex = 0, routeError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            wearSync.pushNavigationCue(
                active = false,
                instruction = "",
                distanceMeters = 0,
                edgeType = "",
                difficulty = null,
                triggerHaptic = false
            )
        }
    }

    fun toggleFacilityStatus(name: String, type: String) {
        statusRepo.toggleStatus(name, type)
    }

    private suspend fun pushCueToWatch(
        cue: NavigationCue,
        distanceOverrideM: Int,
        triggerHaptic: Boolean
    ) {
        wearSync.pushNavigationCue(
            active = true,
            instruction = cue.instruction,
            distanceMeters = distanceOverrideM,
            edgeType = cue.edgeType,
            difficulty = cue.difficulty,
            triggerHaptic = triggerHaptic
        )
    }
}
