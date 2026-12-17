package com.skier.app.wear.sync

/**
 * Shared Wearable Data Layer contract matching :android-app:app verbatim.
 */
object WearSyncContract {
    const val PATH_TELEMETRY = "/skier/telemetry"
    const val PATH_CMD_START = "/skier/command/start"
    const val PATH_CMD_PAUSE = "/skier/command/pause"
    const val PATH_CMD_RESUME = "/skier/command/resume"
    const val PATH_CMD_STOP = "/skier/command/stop"

    const val PATH_NAV_CUE = "/skier/nav_cue"

    const val KEY_INSTRUCTION = "instruction"
    const val KEY_DISTANCE_M = "distance_m"
    const val KEY_EDGE_TYPE = "edge_type"
    const val KEY_DIFFICULTY = "difficulty"
    const val KEY_TRIGGER_HAPTIC = "trigger_haptic"
    const val KEY_UPDATED_AT_MS = "updated_at_ms"
    const val KEY_ACTIVE = "active"
}
