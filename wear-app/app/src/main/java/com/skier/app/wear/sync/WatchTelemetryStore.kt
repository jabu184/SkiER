package com.skier.app.wear.sync

import com.google.android.gms.wearable.DataMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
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

data class WatchRouteStep(
    val index: Int,
    val instruction: String,
    val edgeType: String,
    val edgeName: String,
    val difficulty: String,
    val liftType: String,
    val lengthM: Int
)

data class WatchNavCueState(
    val active: Boolean = false,
    val destinationName: String = "",
    val instruction: String = "",
    val nextInstruction: String = "",
    val distanceMeters: Int = 0,
    val edgeType: String = "",
    val edgeName: String = "",
    val difficulty: String = "",
    val liftType: String = "",
    val stepIndex: Int = 0,
    val totalSteps: Int = 0,
    val etaMinutes: Int = 0,
    val remainingMeters: Int = 0,
    val steps: List<WatchRouteStep> = emptyList(),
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

    fun updateFromDataMap(map: DataMap): WatchNavCueState {
        val parsedSteps = parseSteps(map.getString(WearSyncContract.KEY_STEPS_JSON, "[]"))
        val state = WatchNavCueState(
            active = map.getBoolean(WearSyncContract.KEY_ACTIVE, false),
            destinationName = map.getString(WearSyncContract.KEY_DESTINATION, ""),
            instruction = map.getString(WearSyncContract.KEY_INSTRUCTION, ""),
            nextInstruction = map.getString(WearSyncContract.KEY_NEXT_INSTRUCTION, ""),
            distanceMeters = map.getInt(WearSyncContract.KEY_DISTANCE_M, 0),
            edgeType = map.getString(WearSyncContract.KEY_EDGE_TYPE, ""),
            edgeName = map.getString(WearSyncContract.KEY_EDGE_NAME, ""),
            difficulty = map.getString(WearSyncContract.KEY_DIFFICULTY, ""),
            liftType = map.getString(WearSyncContract.KEY_LIFT_TYPE, ""),
            stepIndex = map.getInt(WearSyncContract.KEY_STEP_INDEX, 0),
            totalSteps = map.getInt(WearSyncContract.KEY_TOTAL_STEPS, parsedSteps.size),
            etaMinutes = map.getInt(WearSyncContract.KEY_ETA_MIN, 0),
            remainingMeters = map.getInt(WearSyncContract.KEY_REMAINING_M, 0),
            steps = parsedSteps,
            updatedAtMs = map.getLong(WearSyncContract.KEY_UPDATED_AT_MS, 0L)
        )
        _navCue.value = state
        return state
    }

    private fun parseSteps(rawJson: String): List<WatchRouteStep> {
        return runCatching {
            val arr = JSONArray(rawJson)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                WatchRouteStep(
                    index = obj.optInt("idx", i),
                    instruction = obj.optString("instruction", ""),
                    edgeType = obj.optString("edgeType", ""),
                    edgeName = obj.optString("edgeName", ""),
                    difficulty = obj.optString("difficulty", ""),
                    liftType = obj.optString("liftType", ""),
                    lengthM = obj.optInt("lengthM", 0)
                )
            }
        }.getOrDefault(emptyList())
    }
}
