package com.skier.app.routing

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class HomeLocation(
    val name: String,
    val edgeType: String, // LIFT | PISTE | STATION | PEAK | AMENITY
    val lat: Double,
    val lon: Double,
    val nodeId: Long
)

/**
 * Persists the skier's chosen Home lift / chalet / POI locally in SharedPreferences
 * for one-tap "Return to Home" offline routing.
 */
class HomeLocationRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("skier_home_prefs", Context.MODE_PRIVATE)

    private val _home = MutableStateFlow(loadSaved())
    val home: StateFlow<HomeLocation?> = _home.asStateFlow()

    fun setHome(location: HomeLocation) {
        prefs.edit()
            .putString(KEY_NAME, location.name)
            .putString(KEY_TYPE, location.edgeType)
            .putString(KEY_LAT, location.lat.toString())
            .putString(KEY_LON, location.lon.toString())
            .putLong(KEY_NODE_ID, location.nodeId)
            .apply()
        _home.value = location
    }

    fun clearHome() {
        prefs.edit().clear().apply()
        _home.value = null
    }

    private fun loadSaved(): HomeLocation? {
        val name = prefs.getString(KEY_NAME, null) ?: return null
        val lat = prefs.getString(KEY_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(KEY_LON, null)?.toDoubleOrNull() ?: return null
        val nodeId = prefs.getLong(KEY_NODE_ID, -1L)
        if (nodeId <= 0L) return null
        return HomeLocation(
            name = name,
            edgeType = prefs.getString(KEY_TYPE, "LIFT") ?: "LIFT",
            lat = lat,
            lon = lon,
            nodeId = nodeId
        )
    }

    companion object {
        private const val KEY_NAME = "home_name"
        private const val KEY_TYPE = "home_type"
        private const val KEY_LAT = "home_lat"
        private const val KEY_LON = "home_lon"
        private const val KEY_NODE_ID = "home_node_id"
    }
}
