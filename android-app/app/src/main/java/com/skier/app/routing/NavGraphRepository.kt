package com.skier.app.routing

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import java.io.File

data class NavNode(
    val id: Long,
    val lat: Double,
    val lon: Double,
    val ele: Double?
)

data class NavEdge(
    val id: Long,
    val fromNode: Long,
    val toNode: Long,
    val edgeType: String, // PISTE | LIFT | CONNECTOR
    val name: String,
    val difficulty: String?,
    val liftType: String?,
    val lengthM: Double,
    val eleDeltaM: Double,
    val estTimeS: Double,
    val geometryJson: String
) {
    fun parseCoordinatesLonLat(): List<Pair<Double, Double>> {
        val arr = JSONArray(geometryJson)
        val pts = ArrayList<Pair<Double, Double>>(arr.length())
        for (i in 0 until arr.length()) {
            val pt = arr.getJSONArray(i)
            pts.add(pt.getDouble(0) to pt.getDouble(1))
        }
        return pts
    }
}

data class RoutingGraph(
    val nodes: Map<Long, NavNode>,
    val adjacency: Map<Long, List<NavEdge>>,
    val landmarks: List<ResortLandmark>
)

data class ResortLandmark(
    val label: String,
    val edgeType: String,
    val subType: String,
    val nodeId: Long,
    val lat: Double,
    val lon: Double,
    val ele: Double?
)

/**
 * Extracts `val_thorens_graph.db` from APK assets into app-internal storage (once)
 * and loads the directed weighted graph into memory for sub-10ms offline routing.
 */
class NavGraphRepository(context: Context) {

    private val appContext = context.applicationContext

    @Volatile
    private var cachedGraph: RoutingGraph? = null

    fun loadGraph(assetDbName: String = "val_thorens_graph.db"): RoutingGraph {
        cachedGraph?.let { return it }
        synchronized(this) {
            cachedGraph?.let { return it }

            val dbFile = ensureDatabaseCopied(assetDbName)
            val db = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )

            val nodes = HashMap<Long, NavNode>(2048)
            val adjacency = HashMap<Long, MutableList<NavEdge>>(2048)
            val landmarkMap = LinkedHashMap<String, ResortLandmark>()

            db.use { sqlite ->
                sqlite.rawQuery("SELECT id, lat, lon, ele FROM nav_nodes", null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val lat = c.getDouble(1)
                        val lon = c.getDouble(2)
                        val ele = if (c.isNull(3)) null else c.getDouble(3)
                        nodes[id] = NavNode(id, lat, lon, ele)
                    }
                }

                sqlite.rawQuery(
                    """
                    SELECT id, from_node, to_node, edge_type, name, difficulty,
                           lift_type, length_m, ele_delta_m, est_time_s, geometry_json
                    FROM nav_edges
                    """.trimIndent(),
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        val edge = NavEdge(
                            id = c.getLong(0),
                            fromNode = c.getLong(1),
                            toNode = c.getLong(2),
                            edgeType = c.getString(3),
                            name = c.getString(4) ?: "",
                            difficulty = if (c.isNull(5)) null else c.getString(5),
                            liftType = if (c.isNull(6)) null else c.getString(6),
                            lengthM = c.getDouble(7),
                            eleDeltaM = if (c.isNull(8)) 0.0 else c.getDouble(8),
                            estTimeS = c.getDouble(9),
                            geometryJson = c.getString(10)
                        )
                        adjacency.getOrPut(edge.fromNode) { mutableListOf() }.add(edge)

                        if (edge.edgeType == "LIFT" && edge.name.isNotBlank() && !edge.name.startsWith("Lift ")) {
                            val baseKey = "${edge.name} (Base)"
                            val topKey = "${edge.name} (Top)"
                            if (!landmarkMap.containsKey(baseKey)) {
                                nodes[edge.fromNode]?.let { n ->
                                    landmarkMap[baseKey] = ResortLandmark(
                                        label = baseKey,
                                        edgeType = "LIFT",
                                        subType = edge.liftType ?: "lift",
                                        nodeId = n.id,
                                        lat = n.lat,
                                        lon = n.lon,
                                        ele = n.ele
                                    )
                                }
                            }
                            nodes[edge.toNode]?.let { n ->
                                landmarkMap[topKey] = ResortLandmark(
                                    label = topKey,
                                    edgeType = "LIFT",
                                    subType = edge.liftType ?: "lift",
                                    nodeId = n.id,
                                    lat = n.lat,
                                    lon = n.lon,
                                    ele = n.ele
                                )
                            }
                        }
                    }
                }
            }

            val graph = RoutingGraph(
                nodes = nodes,
                adjacency = adjacency,
                landmarks = landmarkMap.values.sortedBy { it.label }
            )
            cachedGraph = graph
            return graph
        }
    }

    private fun ensureDatabaseCopied(assetName: String): File {
        val outFile = File(appContext.filesDir, assetName)
        val assetLen = runCatching {
            appContext.assets.openFd(assetName).use { it.length }
        }.getOrDefault(-1L)

        if (outFile.exists() && (assetLen <= 0L || outFile.length() == assetLen)) {
            return outFile
        }

        appContext.assets.open(assetName).use { input ->
            outFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        return outFile
    }
}
