package com.skier.app.tracking

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class LiveTrackingState(
    val sessionId: Long? = null,
    val isTracking: Boolean = false,
    val isPaused: Boolean = false,
    val activityState: SkiActivityState = SkiActivityState.IDLE,
    val speedKmh: Float = 0f,
    val maxSpeedKmh: Float = 0f,
    val elevationM: Double = 2300.0, // Default Val Thorens village altitude before first GPS fix
    val verticalDropM: Double = 0.0,
    val distanceM: Double = 0.0,
    val runCount: Int = 0,
    val liftCount: Int = 0,
    val lat: Double = 45.2979,
    val lon: Double = 6.5800,
    val hasGpsFix: Boolean = false,
    val barometerActive: Boolean = false,
    val elapsedSeconds: Long = 0L
)

/**
 * Process-wide singleton holder for live tracking telemetry observed by Compose UI & Wear sync.
 */
object TrackingStateStore {
    private val _state = MutableStateFlow(LiveTrackingState())
    val state: StateFlow<LiveTrackingState> = _state.asStateFlow()

    fun update(transform: (LiveTrackingState) -> LiveTrackingState) {
        _state.update(transform)
    }

    fun reset() {
        _state.value = LiveTrackingState()
    }
}
