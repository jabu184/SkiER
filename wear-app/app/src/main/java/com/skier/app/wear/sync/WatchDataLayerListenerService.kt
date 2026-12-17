package com.skier.app.wear.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/**
 * Background WearableListenerService receiving:
 * 1. Live telemetry frames from the phone via MessageClient (/skier/telemetry)
 * 2. Active navigation cues via DataClient (/skier/nav_cue) + haptic alert trigger
 */
class WatchDataLayerListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == WearSyncContract.PATH_TELEMETRY) {
            val payload = String(messageEvent.data, Charsets.UTF_8)
            WatchTelemetryStore.updateFromJson(payload)
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        dataEvents.forEach { event ->
            if (event.type == DataEvent.TYPE_CHANGED &&
                event.dataItem.uri.path == WearSyncContract.PATH_NAV_CUE
            ) {
                val map = DataMapItem.fromDataItem(event.dataItem).dataMap
                val active = map.getBoolean(WearSyncContract.KEY_ACTIVE, false)
                val instruction = map.getString(WearSyncContract.KEY_INSTRUCTION, "")
                val distanceM = map.getInt(WearSyncContract.KEY_DISTANCE_M, 0)
                val edgeType = map.getString(WearSyncContract.KEY_EDGE_TYPE, "")
                val difficulty = map.getString(WearSyncContract.KEY_DIFFICULTY, "")
                val triggerHaptic = map.getBoolean(WearSyncContract.KEY_TRIGGER_HAPTIC, false)
                val updatedAtMs = map.getLong(WearSyncContract.KEY_UPDATED_AT_MS, 0L)

                WatchTelemetryStore.updateNavCue(
                    WatchNavCueState(
                        active = active,
                        instruction = instruction,
                        distanceMeters = distanceM,
                        edgeType = edgeType,
                        difficulty = difficulty,
                        updatedAtMs = updatedAtMs
                    )
                )

                if (active && triggerHaptic) {
                    WatchHaptics.buzzJunctionAlert(this)
                }
            }
        }
    }
}
