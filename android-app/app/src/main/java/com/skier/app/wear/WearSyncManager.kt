package com.skier.app.wear

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.skier.app.routing.NavigationCue
import com.skier.app.tracking.LiveTrackingState
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Phone-side Wearable Data Layer publisher:
 * - MessageClient: pushes live ski telemetry JSON every 1-2 seconds.
 * - DataClient: syncs active turn-by-turn navigation cue, full step itinerary & haptic triggers.
 */
class WearSyncManager(context: Context) {

    private val appContext = context.applicationContext
    private val messageClient by lazy { Wearable.getMessageClient(appContext) }
    private val nodeClient by lazy { Wearable.getNodeClient(appContext) }
    private val dataClient by lazy { Wearable.getDataClient(appContext) }

    suspend fun pushTelemetry(state: LiveTrackingState) {
        try {
            val connectedNodes = nodeClient.connectedNodes.await()
            if (connectedNodes.isEmpty()) return

            val payload = JSONObject().apply {
                put("isTracking", state.isTracking)
                put("isPaused", state.isPaused)
                put("state", if (state.isPaused) "PAUSED" else state.activityState.name)
                put("speedKmh", state.speedKmh.toDouble())
                put("maxSpeedKmh", state.maxSpeedKmh.toDouble())
                put("elevationM", state.elevationM)
                put("verticalDropM", state.verticalDropM)
                put("distanceM", state.distanceM)
                put("runCount", state.runCount)
                put("liftCount", state.liftCount)
                put("elapsedSeconds", state.elapsedSeconds)
            }.toString().toByteArray(Charsets.UTF_8)

            connectedNodes.forEach { node ->
                messageClient.sendMessage(node.id, WearSyncContract.PATH_TELEMETRY, payload).await()
            }
        } catch (t: Throwable) {
            Log.d(TAG, "Wear telemetry sync skipped: ${t.message}")
        }
    }

    suspend fun pushNavigationState(
        active: Boolean,
        destinationName: String = "",
        cues: List<NavigationCue> = emptyList(),
        activeCueIndex: Int = 0,
        distanceToJunctionM: Int = 0,
        etaMinutes: Int = 0,
        remainingMeters: Int = 0,
        hapticPattern: String = "NONE" // NONE | TURN | ARRIVAL
    ) {
        try {
            val current = cues.getOrNull(activeCueIndex)
            val next = cues.getOrNull(activeCueIndex + 1)

            val stepsArray = JSONArray()
            cues.forEach { cue ->
                stepsArray.put(
                    JSONObject().apply {
                        put("idx", cue.stepIndex)
                        put("instruction", cue.instruction)
                        put("edgeType", cue.edgeType)
                        put("edgeName", cue.edgeName)
                        put("difficulty", cue.difficulty ?: "")
                        put("liftType", cue.liftType ?: "")
                        put("lengthM", cue.segmentLengthM.roundToInt())
                    }
                )
            }

            val req = PutDataMapRequest.create(WearSyncContract.PATH_NAV_CUE).apply {
                dataMap.putBoolean(WearSyncContract.KEY_ACTIVE, active && current != null)
                dataMap.putString(WearSyncContract.KEY_DESTINATION, destinationName)
                dataMap.putString(WearSyncContract.KEY_INSTRUCTION, current?.instruction ?: "")
                dataMap.putString(WearSyncContract.KEY_NEXT_INSTRUCTION, next?.instruction ?: "")
                dataMap.putInt(WearSyncContract.KEY_DISTANCE_M, distanceToJunctionM)
                dataMap.putString(WearSyncContract.KEY_EDGE_TYPE, current?.edgeType ?: "")
                dataMap.putString(WearSyncContract.KEY_EDGE_NAME, current?.edgeName ?: "")
                dataMap.putString(WearSyncContract.KEY_DIFFICULTY, current?.difficulty ?: "")
                dataMap.putString(WearSyncContract.KEY_LIFT_TYPE, current?.liftType ?: "")
                dataMap.putInt(WearSyncContract.KEY_STEP_INDEX, activeCueIndex)
                dataMap.putInt(WearSyncContract.KEY_TOTAL_STEPS, cues.size)
                dataMap.putInt(WearSyncContract.KEY_ETA_MIN, etaMinutes)
                dataMap.putInt(WearSyncContract.KEY_REMAINING_M, remainingMeters)
                dataMap.putString(WearSyncContract.KEY_STEPS_JSON, stepsArray.toString())
                dataMap.putString(WearSyncContract.KEY_HAPTIC_PATTERN, hapticPattern)
                dataMap.putBoolean(WearSyncContract.KEY_TRIGGER_HAPTIC, hapticPattern != "NONE")
                dataMap.putLong(WearSyncContract.KEY_UPDATED_AT_MS, System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()

            dataClient.putDataItem(req).await()
        } catch (t: Throwable) {
            Log.d(TAG, "Wear nav cue sync skipped: ${t.message}")
        }
    }

    companion object {
        private const val TAG = "WearSyncManager"
    }
}
