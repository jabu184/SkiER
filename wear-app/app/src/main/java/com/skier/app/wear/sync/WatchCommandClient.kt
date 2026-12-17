package com.skier.app.wear.sync

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await

/**
 * Sends Start / Pause / Resume / Stop commands from the watch to the paired phone
 * so GPS & barometer logging stays on the phone to preserve watch battery.
 */
class WatchCommandClient(context: Context) {

    private val appContext = context.applicationContext
    private val messageClient by lazy { Wearable.getMessageClient(appContext) }
    private val nodeClient by lazy { Wearable.getNodeClient(appContext) }

    suspend fun sendCommand(path: String): Boolean {
        return try {
            val nodes = nodeClient.connectedNodes.await()
            if (nodes.isEmpty()) return false
            nodes.forEach { node ->
                messageClient.sendMessage(node.id, path, ByteArray(0)).await()
            }
            true
        } catch (t: Throwable) {
            Log.d(TAG, "Command $path failed: ${t.message}")
            false
        }
    }

    companion object {
        private const val TAG = "WatchCommandClient"
    }
}
