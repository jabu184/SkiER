package com.skier.app.wear

import android.content.Intent
import androidx.core.content.ContextCompat
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.skier.app.tracking.TrackingService

/**
 * Receives glove-friendly tracking & navigation commands from the Wear OS companion
 * and dispatches them to TrackingService or WearNavCommandBus.
 */
class PhoneWearListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            WearSyncContract.PATH_CMD_NEXT_CUE,
            WearSyncContract.PATH_CMD_PREV_CUE,
            WearSyncContract.PATH_CMD_CLEAR_ROUTE -> {
                WearNavCommandBus.emit(messageEvent.path)
                return
            }
        }

        val action = when (messageEvent.path) {
            WearSyncContract.PATH_CMD_START -> TrackingService.ACTION_START
            WearSyncContract.PATH_CMD_PAUSE -> TrackingService.ACTION_PAUSE
            WearSyncContract.PATH_CMD_RESUME -> TrackingService.ACTION_RESUME
            WearSyncContract.PATH_CMD_STOP -> TrackingService.ACTION_STOP
            else -> null
        } ?: return

        val intent = Intent(this, TrackingService::class.java).setAction(action)
        if (action == TrackingService.ACTION_START) {
            ContextCompat.startForegroundService(this, intent)
        } else {
            startService(intent)
        }
    }
}
