package com.skier.app.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material.MaterialTheme
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.skier.app.wear.sync.WatchCommandClient
import com.skier.app.wear.sync.WatchHaptics
import com.skier.app.wear.sync.WatchNavCueState
import com.skier.app.wear.sync.WatchTelemetryStore
import com.skier.app.wear.sync.WearSyncContract
import com.skier.app.wear.ui.WearTelemetryScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class WearMainActivity : ComponentActivity() {

    private lateinit var commandClient: WatchCommandClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        commandClient = WatchCommandClient(this)

        setContent {
            MaterialTheme {
                val telemetry by WatchTelemetryStore.telemetry.collectAsStateWithLifecycle()
                val navCue by WatchTelemetryStore.navCue.collectAsStateWithLifecycle()

                WearTelemetryScreen(
                    telemetry = telemetry,
                    navCue = navCue,
                    onStart = {
                        WatchHaptics.buzzButtonClick(this)
                        sendPhoneCommand(WearSyncContract.PATH_CMD_START)
                    },
                    onPauseResume = {
                        WatchHaptics.buzzButtonClick(this)
                        val cmd = if (telemetry.isPaused) {
                            WearSyncContract.PATH_CMD_RESUME
                        } else {
                            WearSyncContract.PATH_CMD_PAUSE
                        }
                        sendPhoneCommand(cmd)
                    },
                    onStop = {
                        WatchHaptics.buzzButtonClick(this)
                        sendPhoneCommand(WearSyncContract.PATH_CMD_STOP)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshLatestNavCue()
    }

    private fun sendPhoneCommand(path: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            commandClient.sendCommand(path)
        }
    }

    private fun refreshLatestNavCue() {
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val items = Wearable.getDataClient(this@WearMainActivity).dataItems.await()
                try {
                    items.forEach { item ->
                        if (item.uri.path == WearSyncContract.PATH_NAV_CUE) {
                            val map = DataMapItem.fromDataItem(item).dataMap
                            WatchTelemetryStore.updateNavCue(
                                WatchNavCueState(
                                    active = map.getBoolean(WearSyncContract.KEY_ACTIVE, false),
                                    instruction = map.getString(WearSyncContract.KEY_INSTRUCTION, ""),
                                    distanceMeters = map.getInt(WearSyncContract.KEY_DISTANCE_M, 0),
                                    edgeType = map.getString(WearSyncContract.KEY_EDGE_TYPE, ""),
                                    difficulty = map.getString(WearSyncContract.KEY_DIFFICULTY, ""),
                                    updatedAtMs = map.getLong(WearSyncContract.KEY_UPDATED_AT_MS, 0L)
                                )
                            )
                        }
                    }
                } finally {
                    items.release()
                }
            }
        }
    }
}
