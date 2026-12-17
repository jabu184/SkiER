package com.skier.app.wear.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

data class WatchTelemetryState(
    val isConnected: Boolean = false,
    val isTracking: Boolean = false,
    val isPaused: Boolean = false,
    val activityState: String = "IDLE", // RUN | LIFT | PAUSED | IDLE
    val speedKmh: Float = 0f,
    val maxSpeedKmh: Float = 0f,
    val elevationM: Double = 2300.0,
    val verticalDropM: Double = 0.0,
    val distanceM: Double = 0.0,
    val runCount: Int = 0,
    val liftCount: Int = 0
)

data class WatchNavCueState(
    val active: Boolean = false,
    val instruction: String = "",
    val distanceMeters: Int = 0,
    val edgeType: String = "",
    val difficulty: String = "",
    val updatedAtMs: Long = 0L
)

object WatchTelemetryStore {
    private val _telemetry = MutableStateFlow(WatchTelemetryState())
    val telemetry: StateFlow<WatchTelemetryState> = _telemetry.asStateFlow()

    private val _navCue = MutableStateFlow(WatchNavCueState())
    val navCue: StateFlow<WatchNavCueState> = _navCue.asStateFlow()

    fun updateFromJson(rawJson: String) {
        runCatching {
            val json = JSONObject(rawJson)
            _telemetry.update {
                it.copy(
                    isConnected = true,
                    isTracking = json.optBoolean("isTracking", false),
                    isPaused = json.optBoolean("isPaused", false),
                    activityState = json.optString("state", "IDLE"),
                    speedKmh = json.optDouble("speedKmh", 0.0).toFloat(),
                    maxSpeedKmh = json.optDouble("maxSpeedKmh", 0.0).toFloat(),
                    elevationM = json.optDouble("elevationM", it.elevationM),
                    verticalDropM = json.optDouble("verticalDropM", 0.0),
                    distanceM = json.optDouble("distanceM", 0.0),
                    runCount = json.optInt("runCount", 0),
                    liftCount = json.optInt("liftCount", 0)
                )
            }
        }
    }

    fun updateNavCue(cue: WatchNavCueState) {
        _navCue.value = cue
    }
}
