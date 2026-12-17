package com.skier.app.wear

/**
 * Shared Wearable Data Layer paths & payload keys mirrored verbatim in :wear-app:app.
 */
object WearSyncContract {
    // MessageClient paths (low-latency ephemeral telemetry + watch -> phone commands)
    const val PATH_TELEMETRY = "/skier/telemetry"
    const val PATH_CMD_START = "/skier/command/start"
    const val PATH_CMD_PAUSE = "/skier/command/pause"
    const val PATH_CMD_RESUME = "/skier/command/resume"
    const val PATH_CMD_STOP = "/skier/command/stop"

    // DataClient path (durable active navigation cue state synced across disconnects)
    const val PATH_NAV_CUE = "/skier/nav_cue"

    // DataMap keys for PATH_NAV_CUE
    const val KEY_INSTRUCTION = "instruction"
    const val KEY_DISTANCE_M = "distance_m"
    const val KEY_EDGE_TYPE = "edge_type"
    const val KEY_DIFFICULTY = "difficulty"
    const val KEY_TRIGGER_HAPTIC = "trigger_haptic"
    const val KEY_UPDATED_AT_MS = "updated_at_ms"
    const val KEY_ACTIVE = "active"
}
