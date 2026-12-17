package com.skier.app.routing

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

data class ResortFacilityStatus(
    val name: String,
    val osmId: Long,
    val type: String, // LIFT | PISTE
    val subType: String, // lift_type or difficulty
    val isOpen: Boolean,
    val openingHours: String,
    val note: String
)

/**
 * Loads live/override lift & piste status from bundled `resort_status_sample.json`
 * and allows toggling local OPEN/CLOSED overrides so routing adapts immediately.
 */
class ResortStatusRepository(context: Context) {

    private val appContext = context.applicationContext

    private val _facilities = MutableStateFlow<List<ResortFacilityStatus>>(emptyList())
    val facilities: StateFlow<List<ResortFacilityStatus>> = _facilities.asStateFlow()

    private val _closedNames = MutableStateFlow<Set<String>>(emptySet())
    val closedNames: StateFlow<Set<String>> = _closedNames.asStateFlow()

    private val _resortName = MutableStateFlow("Val Thorens / Orelle")
    val resortName: StateFlow<String> = _resortName.asStateFlow()

    init {
        loadFromAssets()
    }

    fun loadFromAssets(assetName: String = "resort_status_sample.json") {
        runCatching {
            val raw = appContext.assets.open(assetName).bufferedReader().use { it.readText() }
            val root = JSONObject(raw)
            _resortName.value = root.optString("resort_name", "Val Thorens / Orelle")

            val items = mutableListOf<ResortFacilityStatus>()

            val lifts = root.optJSONArray("lifts")
            if (lifts != null) {
                for (i in 0 until lifts.length()) {
                    val obj = lifts.getJSONObject(i)
                    items.add(
                        ResortFacilityStatus(
                            name = obj.getString("name"),
                            osmId = obj.optLong("osm_id", 0L),
                            type = "LIFT",
                            subType = obj.optString("lift_type", "chair_lift"),
                            isOpen = obj.optString("status", "OPEN").equals("OPEN", ignoreCase = true),
                            openingHours = obj.optString("opening_hours", "09:00-16:45"),
                            note = obj.optString("note", "")
                        )
                    )
                }
            }

            val pistes = root.optJSONArray("pistes")
            if (pistes != null) {
                for (i in 0 until pistes.length()) {
                    val obj = pistes.getJSONObject(i)
                    items.add(
                        ResortFacilityStatus(
                            name = obj.getString("name"),
                            osmId = obj.optLong("osm_id", 0L),
                            type = "PISTE",
                            subType = obj.optString("difficulty", "intermediate"),
                            isOpen = obj.optString("status", "OPEN").equals("OPEN", ignoreCase = true),
                            openingHours = obj.optString("opening_hours", "09:00-16:45"),
                            note = obj.optString("note", "")
                        )
                    )
                }
            }

            _facilities.value = items
            recomputeClosedSet(items)
        }
    }

    fun toggleStatus(name: String, type: String) {
        _facilities.update { current ->
            val updated = current.map { item ->
                if (item.name == name && item.type == type) {
                    item.copy(
                        isOpen = !item.isOpen,
                        note = if (item.isOpen) "Closed (manual override)" else "Open (manual override)"
                    )
                } else {
                    item
                }
            }
            recomputeClosedSet(updated)
            updated
        }
    }

    private fun recomputeClosedSet(items: List<ResortFacilityStatus>) {
        _closedNames.value = items
            .filter { !it.isOpen }
            .map { it.name.trim().lowercase() }
            .toSet()
    }
}
