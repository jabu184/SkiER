package com.skier.app.tracking

import com.skier.app.data.db.ActivitySegmentEntity
import com.skier.app.data.db.SkiDao
import com.skier.app.data.db.SkiSessionEntity
import com.skier.app.data.db.TrackPointEntity
import com.skier.app.routing.NavEdge
import com.skier.app.routing.RoutingGraph
import com.skier.app.wear.WearSyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Interactive Val Thorens Demo Ski Simulator (for testing indoors or in cloud emulators).
 * Replays realistic movement along a route's LIFT and PISTE edges, feeding TrackingStateStore,
 * Room SQLite sessions/segments, and Wear OS telemetry sync at 1 Hz (~5x accelerated).
 */
class DemoSkiSimulator(
    private val skiDao: SkiDao,
    private val wearSync: WearSyncManager
) {
    private var simJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private data class SimFrame(
        val lat: Double,
        val lon: Double,
        val eleM: Double,
        val speedKmh: Float,
        val state: SkiActivityState,
        val edgeName: String,
        val stepDistM: Double
    )

    fun start(scope: CoroutineScope, graph: RoutingGraph, routeEdges: List<NavEdge>) {
        stop()
        val frames = buildFrames(graph, routeEdges)
        if (frames.isEmpty()) return

        _isRunning.value = true
        simJob = scope.launch(Dispatchers.IO) {
            val startMs = System.currentTimeMillis()
            var session = SkiSessionEntity(
                resortId = "val_thorens_orelle",
                startedAtMs = startMs,
                status = "ACTIVE"
            )
            val sessionId = skiDao.insertSession(session)
            session = session.copy(id = sessionId)

            var activeSegment: ActivitySegmentEntity? = null
            var prevEle = frames.first().eleM
            var totalDrop = 0.0
            var totalDist = 0.0
            var maxSpeed = 0f
            var runCount = 0
            var liftCount = 0

            TrackingStateStore.update {
                it.copy(
                    sessionId = sessionId,
                    isTracking = true,
                    isPaused = false,
                    hasGpsFix = true,
                    barometerActive = true,
                    activityState = frames.first().state,
                    lat = frames.first().lat,
                    lon = frames.first().lon,
                    elevationM = frames.first().eleM,
                    speedKmh = 0f,
                    maxSpeedKmh = 0f,
                    verticalDropM = 0.0,
                    distanceM = 0.0,
                    runCount = 0,
                    liftCount = 0,
                    elapsedSeconds = 0L
                )
            }

            try {
                for ((idx, frame) in frames.withIndex()) {
                    if (!isActive) break
                    val now = System.currentTimeMillis()
                    val eleStep = frame.eleM - prevEle
                    prevEle = frame.eleM

                    if (frame.state == SkiActivityState.RUN && eleStep < 0) {
                        totalDrop += -eleStep
                    }
                    totalDist += frame.stepDistM
                    maxSpeed = max(maxSpeed, frame.speedKmh)

                    val curSeg = activeSegment
                    if (curSeg == null || curSeg.segmentType != frame.state.name || curSeg.matchedName != frame.edgeName) {
                        curSeg?.let { skiDao.updateSegment(it.copy(endedAtMs = now)) }
                        val created = ActivitySegmentEntity(
                            sessionId = sessionId,
                            segmentType = frame.state.name,
                            matchedName = frame.edgeName,
                            startedAtMs = now,
                            startElevationM = frame.eleM,
                            endElevationM = frame.eleM,
                            maxSpeedKmh = frame.speedKmh
                        )
                        val segId = skiDao.insertSegment(created)
                        activeSegment = created.copy(id = segId)

                        if (frame.state == SkiActivityState.RUN && curSeg?.segmentType != "RUN") runCount++
                        if (frame.state == SkiActivityState.LIFT && curSeg?.segmentType != "LIFT") liftCount++
                    } else {
                        val updatedSeg = curSeg.copy(
                            endElevationM = frame.eleM,
                            verticalDeltaM = frame.eleM - curSeg.startElevationM,
                            distanceM = curSeg.distanceM + frame.stepDistM,
                            maxSpeedKmh = max(curSeg.maxSpeedKmh, frame.speedKmh)
                        )
                        activeSegment = updatedSeg
                        skiDao.updateSegment(updatedSeg)
                    }

                    skiDao.insertTrackPoint(
                        TrackPointEntity(
                            sessionId = sessionId,
                            timestampMs = now,
                            lat = frame.lat,
                            lon = frame.lon,
                            gpsAltitudeM = frame.eleM,
                            fusedAltitudeM = frame.eleM,
                            pressureHpa = (1013.25 * Math.pow(1.0 - 2.25577e-5 * frame.eleM, 5.25588)).toFloat(),
                            speedMps = frame.speedKmh / 3.6f,
                            accuracyM = 4.0f,
                            activityState = frame.state.name
                        )
                    )

                    session = session.copy(
                        totalVerticalDropM = totalDrop,
                        totalDistanceM = totalDist,
                        maxSpeedKmh = maxSpeed,
                        runCount = runCount,
                        liftCount = liftCount
                    )
                    skiDao.updateSession(session)

                    TrackingStateStore.update {
                        it.copy(
                            activityState = frame.state,
                            speedKmh = frame.speedKmh,
                            maxSpeedKmh = maxSpeed,
                            elevationM = frame.eleM,
                            verticalDropM = totalDrop,
                            distanceM = totalDist,
                            runCount = runCount,
                            liftCount = liftCount,
                            lat = frame.lat,
                            lon = frame.lon,
                            hasGpsFix = true,
                            barometerActive = true,
                            elapsedSeconds = ((idx + 1) * 4L)
                        )
                    }

                    wearSync.pushTelemetry(TrackingStateStore.state.value)
                    delay(850L)
                }
            } finally {
                val endMs = System.currentTimeMillis()
                activeSegment?.let { skiDao.updateSegment(it.copy(endedAtMs = endMs)) }
                skiDao.updateSession(session.copy(endedAtMs = endMs, status = "COMPLETED"))
                TrackingStateStore.update {
                    it.copy(
                        isTracking = false,
                        isPaused = false,
                        speedKmh = 0f,
                        activityState = SkiActivityState.IDLE
                    )
                }
                wearSync.pushTelemetry(TrackingStateStore.state.value)
                _isRunning.value = false
            }
        }
    }

    fun stop() {
        simJob?.cancel()
        simJob = null
        _isRunning.value = false
    }

    private fun buildFrames(graph: RoutingGraph, edges: List<NavEdge>): List<SimFrame> {
        val frames = mutableListOf<SimFrame>()
        for (edge in edges) {
            val pts = edge.parseCoordinatesLonLat()
            if (pts.size < 2) continue

            val startEle = graph.nodes[edge.fromNode]?.ele ?: 2350.0
            val endEle = graph.nodes[edge.toNode]?.ele ?: (startEle + edge.eleDeltaM)

            val state = when (edge.edgeType) {
                "LIFT" -> SkiActivityState.LIFT
                "PISTE" -> SkiActivityState.RUN
                else -> SkiActivityState.IDLE
            }

            val baseSpeedKmh = when (edge.edgeType) {
                "LIFT" -> when (edge.liftType) {
                    "cable_car", "gondola" -> 21f
                    "chair_lift" -> 16f
                    else -> 11f
                }
                "PISTE" -> when (edge.difficulty) {
                    "novice" -> 24f
                    "easy" -> 36f
                    "intermediate" -> 47f
                    "advanced", "expert" -> 56f
                    else -> 40f
                }
                else -> 5f
            }

            // Sample ~3-8 frames per edge depending on length so replay feels smooth & brisk
            val steps = (edge.lengthM / 90.0).toInt().coerceIn(2, 10)
            for (s in 1..steps) {
                val frac = s.toDouble() / steps.toDouble()
                val ptIdx = ((pts.size - 1) * frac).toInt().coerceIn(0, pts.lastIndex)
                val (lon, lat) = pts[ptIdx]
                val ele = startEle + (endEle - startEle) * frac
                val jitter = if (state == SkiActivityState.RUN) ((s % 3) - 1) * 4.5f else 0f
                frames.add(
                    SimFrame(
                        lat = lat,
                        lon = lon,
                        eleM = ele,
                        speedKmh = (baseSpeedKmh + jitter).coerceAtLeast(3f),
                        state = state,
                        edgeName = edge.name.ifBlank { edge.edgeType },
                        stepDistM = edge.lengthM / steps.toDouble()
                    )
                )
            }
        }
        return frames
    }
}
