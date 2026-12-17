package com.skier.app.wear

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.skier.app.tracking.LiveTrackingState
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

/**
 * Phone-side Wearable Data Layer publisher:
 * - MessageClient: pushes live ski telemetry JSON every 1-2 seconds.
 * - DataClient: syncs active turn-by-turn navigation cue + haptic buzz triggers.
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
            Log.d(TAG, "Wear telemetry sync skipped (no watch paired or Play Services unavailable): ${t.message}")
        }
    }

    suspend fun pushNavigationCue(
        active: Boolean,
        instruction: String,
        distanceMeters: Int,
        edgeType: String,
        difficulty: String?,
        triggerHaptic: Boolean
    ) {
        try {
            val req = PutDataMapRequest.create(WearSyncContract.PATH_NAV_CUE).apply {
                dataMap.putBoolean(WearSyncContract.KEY_ACTIVE, active)
                dataMap.putString(WearSyncContract.KEY_INSTRUCTION, instruction)
                dataMap.putInt(WearSyncContract.KEY_DISTANCE_M, distanceMeters)
                dataMap.putString(WearSyncContract.KEY_EDGE_TYPE, edgeType)
                dataMap.putString(WearSyncContract.KEY_DIFFICULTY, difficulty ?: "")
                dataMap.putBoolean(WearSyncContract.KEY_TRIGGER_HAPTIC, triggerHaptic)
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
