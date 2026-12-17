package com.skier.app.tracking

import java.util.ArrayDeque
import kotlin.math.abs

enum class SkiActivityState {
    IDLE,
    LIFT,
    RUN
}

/**
 * Rolling 12-second window state machine that classifies ski motion into IDLE, LIFT, or RUN
 * using smoothed altitude delta and horizontal speed with hysteresis to avoid rapid flapping.
 */
class ActivityStateClassifier(
    private val windowMs: Long = 12_000L,
    private val minWindowSpanMs: Long = 6_000L
) {
    private data class Sample(
        val timestampMs: Long,
        val altitudeM: Double,
        val speedMps: Float
    )

    private val window = ArrayDeque<Sample>()
    private var currentState: SkiActivityState = SkiActivityState.IDLE

    fun update(timestampMs: Long, altitudeM: Double, speedMps: Float): SkiActivityState {
        window.addLast(Sample(timestampMs, altitudeM, speedMps))
        while (window.isNotEmpty() && timestampMs - window.first().timestampMs > windowMs) {
            window.removeFirst()
        }

        if (window.size < 3) return currentState

        val first = window.first()
        val last = window.last()
        val dtMs = last.timestampMs - first.timestampMs
        if (dtMs < minWindowSpanMs) return currentState

        val dtSec = dtMs / 1000.0
        val eleDelta = last.altitudeM - first.altitudeM
        val verticalRateMps = eleDelta / dtSec
        val avgSpeedMps = window.map { it.speedMps.toDouble() }.average()

        currentState = when {
            // Descending meaningfully at skiing speed -> RUN
            eleDelta <= -6.0 && verticalRateMps <= -0.45 && avgSpeedMps >= 2.2 -> SkiActivityState.RUN

            // Ascending steadily within realistic lift speed band (drag/chair/gondola/cable car) -> LIFT
            eleDelta >= 5.0 && verticalRateMps >= 0.35 && avgSpeedMps in 0.8..9.5 -> SkiActivityState.LIFT

            // Very slow / stopped with negligible altitude change -> IDLE
            avgSpeedMps < 1.0 && abs(eleDelta) < 3.0 -> SkiActivityState.IDLE

            // Hysteresis: retain RUN/LIFT across brief flat cat-tracks or mid-stations
            currentState == SkiActivityState.RUN && eleDelta <= -2.0 && avgSpeedMps >= 1.8 -> SkiActivityState.RUN
            currentState == SkiActivityState.LIFT && eleDelta >= 2.0 && avgSpeedMps in 0.6..9.5 -> SkiActivityState.LIFT

            else -> SkiActivityState.IDLE
        }

        return currentState
    }

    fun reset() {
        window.clear()
        currentState = SkiActivityState.IDLE
    }
}
