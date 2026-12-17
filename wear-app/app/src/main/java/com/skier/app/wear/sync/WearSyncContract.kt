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
    const val PATH_CMD_NEXT_CUE = "/skier/command/next_cue"
    const val PATH_CMD_PREV_CUE = "/skier/command/prev_cue"
    const val PATH_CMD_CLEAR_ROUTE = "/skier/command/clear_route"

    const val PATH_NAV_CUE = "/skier/nav_cue"

    const val KEY_ACTIVE = "active"
    const val KEY_INSTRUCTION = "instruction"
    const val KEY_NEXT_INSTRUCTION = "next_instruction"
    const val KEY_DISTANCE_M = "distance_m"
    const val KEY_EDGE_TYPE = "edge_type"
    const val KEY_EDGE_NAME = "edge_name"
    const val KEY_DIFFICULTY = "difficulty"
    const val KEY_LIFT_TYPE = "lift_type"
    const val KEY_STEP_INDEX = "step_index"
    const val KEY_TOTAL_STEPS = "total_steps"
    const val KEY_ETA_MIN = "eta_min"
    const val KEY_REMAINING_M = "remaining_m"
    const val KEY_DESTINATION = "destination"
    const val KEY_STEPS_JSON = "steps_json"
    const val KEY_HAPTIC_PATTERN = "haptic_pattern"
    const val KEY_TRIGGER_HAPTIC = "trigger_haptic"
    const val KEY_UPDATED_AT_MS = "updated_at_ms"
}
