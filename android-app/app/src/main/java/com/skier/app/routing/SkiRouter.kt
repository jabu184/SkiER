package com.skier.app.routing

import java.util.PriorityQueue
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class PisteDifficulty(val rank: Int, val displayName: String) {
    NOVICE(1, "Green"),
    EASY(2, "Blue"),
    INTERMEDIATE(3, "Red"),
    ADVANCED(4, "Black"),
    EXPERT(5, "Expert");

    companion object {
        fun fromOsm(raw: String?): PisteDifficulty = when (raw?.trim()?.lowercase()) {
            "novice" -> NOVICE
            "easy" -> EASY
            "intermediate" -> INTERMEDIATE
            "advanced" -> ADVANCED
            "expert" -> EXPERT
            else -> INTERMEDIATE
        }
    }
}

data class NavigationCue(
    val stepIndex: Int,
    val instruction: String,
    val edgeType: String, // LIFT | PISTE
    val edgeName: String,
    val difficulty: String?,
    val liftType: String?,
    val segmentLengthM: Double,
    val distanceFromStartM: Double,
    val targetLat: Double,
    val targetLon: Double
)

data class RouteResult(
    val edges: List<NavEdge>,
    val cues: List<NavigationCue>,
    val totalDistanceM: Double,
    val estimatedTimeS: Double,
    val verticalClimbM: Double,
    val verticalDropM: Double,
    val polylineLonLat: List<Pair<Double, Double>>
)

/**
 * Offline A* / Dijkstra mountain router over `val_thorens_graph.db`.
 * - Excludes CLOSED lifts and pistes from ResortStatusRepository.
 * - Enforces user's max piste difficulty filter.
 * - Synthesizes concise turn-by-turn cues whenever edge name or type changes.
 */
class SkiRouter(private val graph: RoutingGraph) {

    private data class QueueEntry(val nodeId: Long, val fScore: Double, val gScore: Double)

    fun nearestNode(lat: Double, lon: Double): NavNode? {
        var best: NavNode? = null
        var bestDist = Double.MAX_VALUE
        for (node in graph.nodes.values) {
            val d = haversineM(lat, lon, node.lat, node.lon)
            if (d < bestDist) {
                bestDist = d
                best = node
            }
        }
        return best
    }

    /**
     * Computes the fastest valid route from [startNodeId] to [goalNodeId] using A* search
     * (admissible heuristic based on max skiing speed = 15 m/s).
     */
    fun findRoute(
        startNodeId: Long,
        goalNodeId: Long,
        maxDifficulty: PisteDifficulty = PisteDifficulty.EXPERT,
        closedNamesLower: Set<String> = emptySet()
    ): RouteResult? {
        val startNode = graph.nodes[startNodeId] ?: return null
        val goalNode = graph.nodes[goalNodeId] ?: return null
        if (startNodeId == goalNodeId) {
            return RouteResult(emptyList(), emptyList(), 0.0, 0.0, 0.0, 0.0, listOf(startNode.lon to startNode.lat))
        }

        val gScore = HashMap<Long, Double>(512)
        val prevEdge = HashMap<Long, NavEdge>(512)
        val openSet = PriorityQueue<QueueEntry>(compareBy { it.fScore })

        gScore[startNodeId] = 0.0
        openSet.add(QueueEntry(startNodeId, heuristicSeconds(startNode, goalNode), 0.0))

        while (openSet.isNotEmpty()) {
            val current = openSet.poll() ?: break
            val bestKnownG = gScore[current.nodeId] ?: Double.POSITIVE_INFINITY
            if (current.gScore > bestKnownG + 1e-6) continue

            if (current.nodeId == goalNodeId) {
                return buildRouteResult(reconstructEdges(goalNodeId, prevEdge))
            }

            val outgoing = graph.adjacency[current.nodeId].orEmpty()
            for (edge in outgoing) {
                if (!isEdgeAllowed(edge, maxDifficulty, closedNamesLower)) continue

                val tentativeG = current.gScore + edge.estTimeS
                if (tentativeG < (gScore[edge.toNode] ?: Double.POSITIVE_INFINITY)) {
                    gScore[edge.toNode] = tentativeG
                    prevEdge[edge.toNode] = edge
                    val nextNode = graph.nodes[edge.toNode] ?: continue
                    val f = tentativeG + heuristicSeconds(nextNode, goalNode)
                    openSet.add(QueueEntry(edge.toNode, f, tentativeG))
                }
            }
        }

        return null
    }

    private fun isEdgeAllowed(
        edge: NavEdge,
        maxDifficulty: PisteDifficulty,
        closedNamesLower: Set<String>
    ): Boolean {
        if (edge.edgeType == "CONNECTOR") return true

        val normalizedName = ResortStatusRepository.normalizeName(edge.name)
        if (normalizedName.isNotEmpty() && normalizedName in closedNamesLower) {
            return false
        }

        if (edge.edgeType == "PISTE") {
            val edgeDiff = PisteDifficulty.fromOsm(edge.difficulty)
            if (edgeDiff.rank > maxDifficulty.rank) {
                return false
            }
        }
        return true
    }

    private fun reconstructEdges(goalNodeId: Long, prevEdge: Map<Long, NavEdge>): List<NavEdge> {
        val result = ArrayList<NavEdge>()
        var cursor = goalNodeId
        while (true) {
            val edge = prevEdge[cursor] ?: break
            result.add(edge)
            cursor = edge.fromNode
        }
        result.reverse()
        return result
    }

    private fun buildRouteResult(edges: List<NavEdge>): RouteResult {
        var totalDist = 0.0
        var totalTime = 0.0
        var climb = 0.0
        var drop = 0.0
        val polyline = ArrayList<Pair<Double, Double>>()

        for (edge in edges) {
            totalDist += edge.lengthM
            totalTime += edge.estTimeS
            if (edge.eleDeltaM > 0) climb += edge.eleDeltaM else drop += -edge.eleDeltaM

            val pts = edge.parseCoordinatesLonLat()
            for (pt in pts) {
                if (polyline.isEmpty() || polyline.last() != pt) {
                    polyline.add(pt)
                }
            }
        }

        val cues = generateTurnByTurnCues(edges)
        return RouteResult(
            edges = edges,
            cues = cues,
            totalDistanceM = totalDist,
            estimatedTimeS = totalTime,
            verticalClimbM = climb,
            verticalDropM = drop,
            polylineLonLat = polyline
        )
    }

    /**
     * Merges consecutive edges sharing the same name & type, skips internal 35m connectors,
     * and creates concise skier-friendly turn-by-turn cues.
     */
    private fun generateTurnByTurnCues(edges: List<NavEdge>): List<NavigationCue> {
        data class MergedStep(
            val edgeType: String,
            val name: String,
            val difficulty: String?,
            val liftType: String?,
            var lengthM: Double,
            val startDistM: Double,
            val startNodeId: Long
        )

        val merged = mutableListOf<MergedStep>()
        var cumulativeDist = 0.0

        for (edge in edges) {
            val edgeStartDist = cumulativeDist
            cumulativeDist += edge.lengthM

            if (edge.edgeType == "CONNECTOR") continue

            val prev = merged.lastOrNull()
            if (prev != null && prev.edgeType == edge.edgeType && prev.name == edge.name) {
                prev.lengthM += edge.lengthM
            } else {
                merged.add(
                    MergedStep(
                        edgeType = edge.edgeType,
                        name = edge.name,
                        difficulty = edge.difficulty,
                        liftType = edge.liftType,
                        lengthM = edge.lengthM,
                        startDistM = edgeStartDist,
                        startNodeId = edge.fromNode
                    )
                )
            }
        }

        return merged.mapIndexed { idx, step ->
            val node = graph.nodes[step.startNodeId]
            val readableLift = formatLiftType(step.liftType)
            val distToNext = if (idx == 0) 0 else merged[idx - 1].lengthM.roundToInt()

            val instruction = when {
                step.edgeType == "LIFT" && idx == 0 ->
                    "Board ${step.name} $readableLift"
                step.edgeType == "LIFT" ->
                    "In ${formatDistance(distToNext)}, take ${step.name} $readableLift"
                step.edgeType == "PISTE" && idx == 0 -> {
                    val diff = PisteDifficulty.fromOsm(step.difficulty).displayName
                    "Ski ${step.name} ($diff) for ${formatDistance(step.lengthM.roundToInt())}"
                }
                else -> {
                    val diff = PisteDifficulty.fromOsm(step.difficulty).displayName
                    "In ${formatDistance(distToNext)}, continue onto ${step.name} ($diff)"
                }
            }

            NavigationCue(
                stepIndex = idx,
                instruction = instruction,
                edgeType = step.edgeType,
                edgeName = step.name,
                difficulty = step.difficulty,
                liftType = step.liftType,
                segmentLengthM = step.lengthM,
                distanceFromStartM = step.startDistM,
                targetLat = node?.lat ?: 45.2979,
                targetLon = node?.lon ?: 6.5800
            )
        }
    }

    private fun formatLiftType(raw: String?): String = when (raw?.lowercase()) {
        "chair_lift" -> "chairlift"
        "gondola" -> "gondola"
        "cable_car" -> "cable car"
        "drag_lift", "platter", "t-bar", "j-bar" -> "drag lift"
        "magic_carpet" -> "magic carpet"
        "mixed_lift" -> "mixed lift"
        else -> "lift"
    }

    private fun formatDistance(meters: Int): String =
        if (meters >= 1000) String.format("%.1f km", meters / 1000.0) else "${meters}m"

    private fun heuristicSeconds(a: NavNode, b: NavNode): Double {
        // Optimistic upper bound speed (15 m/s) keeps A* admissible and optimal.
        return haversineM(a.lat, a.lon, b.lat, b.lon) / 15.0
    }

    companion object {
        private const val EARTH_RADIUS_M = 6371000.0

        fun haversineM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val phi1 = Math.toRadians(lat1)
            val phi2 = Math.toRadians(lat2)
            val dPhi = Math.toRadians(lat2 - lat1)
            val dLam = Math.toRadians(lon2 - lon1)
            val a = sin(dPhi / 2.0) * sin(dPhi / 2.0) +
                cos(phi1) * cos(phi2) * sin(dLam / 2.0) * sin(dLam / 2.0)
            return 2.0 * EARTH_RADIUS_M * asin(min(1.0, sqrt(a)))
        }
    }
}
