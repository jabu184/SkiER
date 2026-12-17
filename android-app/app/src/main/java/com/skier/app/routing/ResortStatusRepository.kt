package com.skier.app.routing

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class FacilityLiveStatus {
    OPEN,
    CLOSED,
    FORECAST
}

data class ResortFacilityStatus(
    val name: String,
    val normalizedKey: String,
    val osmId: Long = 0L,
    val type: String, // LIFT | PISTE
    val subType: String, // difficulty or lift type
    val status: FacilityLiveStatus,
    val openTime: String?, // e.g. "09:00"
    val closeTime: String?, // e.g. "16:45"
    val openingHours: String, // e.g. "09:00 – 16:45"
    val queueMinutes: Int? = null, // null when public feed doesn't publish live turnstile queue times
    val note: String = ""
) {
    val isOpen: Boolean
        get() = status == FacilityLiveStatus.OPEN
}

data class ResortStatusFeedMeta(
    val resortName: String = "Val Thorens / Orelle",
    val sourceLabel: String = "Offline cache",
    val lastUpdatedMs: Long = 0L,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Fetches live Val Thorens / Orelle lift & piste operational status + exact opening/closing hours
 * from the official Les 3 Vallées live openings page, caches the result locally for offline use,
 * and falls back cleanly to the bundled asset snapshot when offline on first launch.
 */
class ResortStatusRepository(context: Context) {

    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.filesDir, "live_resort_status_cache.json")

    private val _facilities = MutableStateFlow<List<ResortFacilityStatus>>(emptyList())
    val facilities: StateFlow<List<ResortFacilityStatus>> = _facilities.asStateFlow()

    /** Map of normalized name -> FacilityLiveStatus for instant map & router lookup */
    private val _statusByKey = MutableStateFlow<Map<String, ResortFacilityStatus>>(emptyMap())
    val statusByKey: StateFlow<Map<String, ResortFacilityStatus>> = _statusByKey.asStateFlow()

    private val _closedKeys = MutableStateFlow<Set<String>>(emptySet())
    val closedKeys: StateFlow<Set<String>> = _closedKeys.asStateFlow()

    private val _meta = MutableStateFlow(ResortStatusFeedMeta())
    val meta: StateFlow<ResortStatusFeedMeta> = _meta.asStateFlow()

    init {
        if (!loadFromDiskCache()) {
            loadFromBundledAssets()
        }
    }

    suspend fun refreshLiveStatus(): Boolean {
        _meta.value = _meta.value.copy(isRefreshing = true, errorMessage = null)

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val html = fetchUrlText(LIVE_URL_VAL_THORENS)
                val parsed = parseLes3ValleesHtml(html)
                if (parsed.isEmpty()) {
                    error("Live feed returned 0 facilities")
                }
                parsed
            }
        }

        return result.fold(
            onSuccess = { liveItems ->
                val now = System.currentTimeMillis()
                applyFacilities(liveItems)
                saveToDiskCache(liveItems, now)
                _meta.value = ResortStatusFeedMeta(
                    resortName = "Val Thorens / Orelle",
                    sourceLabel = "Live • Les 3 Vallées",
                    lastUpdatedMs = now,
                    isRefreshing = false,
                    errorMessage = null
                )
                true
            },
            onFailure = { err ->
                _meta.value = _meta.value.copy(
                    isRefreshing = false,
                    errorMessage = "Offline or feed unavailable (${err.message ?: "network error"})"
                )
                false
            }
        )
    }

    fun lookupStatus(name: String, edgeType: String? = null): ResortFacilityStatus? {
        val key = normalizeName(name)
        if (key.isEmpty()) return null
        val map = _statusByKey.value
        val direct = map[key]
        if (direct != null && (edgeType == null || direct.type == edgeType)) return direct
        // Fallback: check prefix/contains match for subtle OSM naming variants (e.g. "Orelle" vs "Telecabine d'Orelle")
        return map.values.firstOrNull { item ->
            (edgeType == null || item.type == edgeType) &&
                (item.normalizedKey == key ||
                    (key.length >= 5 && item.normalizedKey.contains(key)) ||
                    (item.normalizedKey.length >= 5 && key.contains(item.normalizedKey)))
        }
    }

    fun isClosedByName(name: String): Boolean {
        val key = normalizeName(name)
        return key.isNotEmpty() && key in _closedKeys.value
    }

    private fun applyFacilities(items: List<ResortFacilityStatus>) {
        // Deduplicate by (type, normalizedKey), preferring OPEN if duplicate sectors exist
        val dedup = LinkedHashMap<String, ResortFacilityStatus>()
        for (item in items) {
            val k = "${item.type}:${item.normalizedKey}"
            val existing = dedup[k]
            if (existing == null || (existing.status != FacilityLiveStatus.OPEN && item.status == FacilityLiveStatus.OPEN)) {
                dedup[k] = item
            }
        }
        val sorted = dedup.values.sortedWith(
            compareBy<ResortFacilityStatus> { if (it.type == "LIFT") 0 else 1 }
                .thenBy {
                    when (it.status) {
                        FacilityLiveStatus.OPEN -> 0
                        FacilityLiveStatus.FORECAST -> 1
                        FacilityLiveStatus.CLOSED -> 2
                    }
                }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )

        _facilities.value = sorted
        val keyMap = HashMap<String, ResortFacilityStatus>(sorted.size * 2)
        val closed = HashSet<String>()
        for (item in sorted) {
            keyMap[item.normalizedKey] = item
            if (item.status == FacilityLiveStatus.CLOSED) {
                closed.add(item.normalizedKey)
            }
        }
        _statusByKey.value = keyMap
        _closedKeys.value = closed
    }

    private fun fetchUrlText(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "SkiER-Android/1.0")
            setRequestProperty("Accept-Language", "en-GB,en;q=0.9")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                error("HTTP ${conn.responseCode}")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseLes3ValleesHtml(html: String): List<ResortFacilityStatus> {
        val results = mutableListOf<ResortFacilityStatus>()
        val itemRegex = Regex("""<div class="prl__state-track-item"[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
        val nameRegex = Regex("""<span class="prl__state-track-label-container">\s*<span>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
        val schedRegex = Regex("""<span class="prl__state-track-label-schedule">(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
        val tagRegex = Regex("""<span class="tag[^"]*">(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
        val circleFillRegex = Regex("""<circle[^>]+fill="([^"]+)"""", RegexOption.IGNORE_CASE)
        val timePairRegex = Regex("""(\d{2}:\d{2})\s+(\d{2}:\d{2})""")

        for (match in itemRegex.findAll(html)) {
            val block = match.groupValues[1]
            val rawName = nameRegex.find(block)?.groupValues?.get(1) ?: continue
            val cleanName = unescapeHtml(rawName).trim().trimEnd('.')
            if (cleanName.isBlank()) continue

            val isPiste = block.contains("<circle", ignoreCase = true)
            val type = if (isPiste) "PISTE" else "LIFT"

            val rawTag = tagRegex.find(block)?.groupValues?.get(1)?.let { unescapeHtml(it).trim() }.orEmpty()
            val status = when {
                rawTag.contains("open", ignoreCase = true) -> FacilityLiveStatus.OPEN
                rawTag.contains("forecast", ignoreCase = true) || rawTag.contains("hold", ignoreCase = true) ->
                    FacilityLiveStatus.FORECAST
                else -> FacilityLiveStatus.CLOSED
            }

            val rawSched = schedRegex.find(block)?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
            val timeMatch = timePairRegex.find(rawSched)
            val openTime = timeMatch?.groupValues?.get(1)
            val closeTime = timeMatch?.groupValues?.get(2)
            val formattedHours = if (openTime != null && closeTime != null) {
                "$openTime – $closeTime"
            } else {
                rawSched.ifBlank { "Hours unavailable" }
            }

            val subType = if (isPiste) {
                val fill = circleFillRegex.find(block)?.groupValues?.get(1)?.lowercase(Locale.ROOT).orEmpty()
                when {
                    fill.contains("00a0ff") || fill.contains("3498db") || fill.contains("007") -> "easy"
                    fill.contains("d71b0d") || fill.contains("e74c3c") || fill.contains("ff0000") -> "intermediate"
                    fill == "#000" || fill == "#000000" || fill.contains("111") -> "advanced"
                    fill.contains("2ecc71") || fill.contains("00b") || fill.contains("22c55e") || fill.contains("38a169") || fill.contains("008") -> "novice"
                    else -> "piste"
                }
            } else {
                "lift"
            }

            results.add(
                ResortFacilityStatus(
                    name = cleanName,
                    normalizedKey = normalizeName(cleanName),
                    type = type,
                    subType = subType,
                    status = status,
                    openTime = openTime,
                    closeTime = closeTime,
                    openingHours = formattedHours,
                    queueMinutes = null,
                    note = rawTag
                )
            )
        }
        return results
    }

    private fun saveToDiskCache(items: List<ResortFacilityStatus>, updatedAtMs: Long) {
        runCatching {
            val arr = JSONArray()
            for (it in items) {
                arr.put(
                    JSONObject().apply {
                        put("name", it.name)
                        put("type", it.type)
                        put("subType", it.subType)
                        put("status", it.status.name)
                        put("openTime", it.openTime ?: "")
                        put("closeTime", it.closeTime ?: "")
                        put("openingHours", it.openingHours)
                        if (it.queueMinutes != null) put("queueMinutes", it.queueMinutes)
                        put("note", it.note)
                    }
                )
            }
            val wrapper = JSONObject().apply {
                put("updatedAtMs", updatedAtMs)
                put("items", arr)
            }
            cacheFile.writeText(wrapper.toString(), Charsets.UTF_8)
        }
    }

    private fun loadFromDiskCache(): Boolean {
        if (!cacheFile.exists()) return false
        return runCatching {
            val root = JSONObject(cacheFile.readText(Charsets.UTF_8))
            val updatedAt = root.optLong("updatedAtMs", 0L)
            val arr = root.optJSONArray("items") ?: return false
            val loaded = ArrayList<ResortFacilityStatus>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.getString("name")
                val status = runCatching {
                    FacilityLiveStatus.valueOf(obj.optString("status", "OPEN"))
                }.getOrDefault(FacilityLiveStatus.OPEN)
                loaded.add(
                    ResortFacilityStatus(
                        name = name,
                        normalizedKey = normalizeName(name),
                        type = obj.optString("type", "LIFT"),
                        subType = obj.optString("subType", ""),
                        status = status,
                        openTime = obj.optString("openTime").takeIf { it.isNotBlank() },
                        closeTime = obj.optString("closeTime").takeIf { it.isNotBlank() },
                        openingHours = obj.optString("openingHours", "09:00 – 16:45"),
                        queueMinutes = if (obj.has("queueMinutes")) obj.optInt("queueMinutes") else null,
                        note = obj.optString("note", "")
                    )
                )
            }
            if (loaded.isEmpty()) return false
            applyFacilities(loaded)
            _meta.value = ResortStatusFeedMeta(
                resortName = "Val Thorens / Orelle",
                sourceLabel = "Cached • Pull to refresh",
                lastUpdatedMs = updatedAt
            )
            true
        }.getOrDefault(false)
    }

    private fun loadFromBundledAssets(assetName: String = "resort_status_sample.json") {
        runCatching {
            val raw = appContext.assets.open(assetName).bufferedReader().use { it.readText() }
            val root = JSONObject(raw)
            val items = mutableListOf<ResortFacilityStatus>()

            fun parseArray(arr: JSONArray?, type: String, subKey: String) {
                if (arr == null) return
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val name = obj.getString("name")
                    val hours = obj.optString("opening_hours", "09:00-16:45")
                    val parts = hours.split("-")
                    val status = if (obj.optString("status", "OPEN").equals("OPEN", ignoreCase = true)) {
                        FacilityLiveStatus.OPEN
                    } else {
                        FacilityLiveStatus.CLOSED
                    }
                    items.add(
                        ResortFacilityStatus(
                            name = name,
                            normalizedKey = normalizeName(name),
                            osmId = obj.optLong("osm_id", 0L),
                            type = type,
                            subType = obj.optString(subKey, ""),
                            status = status,
                            openTime = parts.getOrNull(0)?.trim(),
                            closeTime = parts.getOrNull(1)?.trim(),
                            openingHours = hours.replace("-", " – "),
                            queueMinutes = null,
                            note = obj.optString("note", "")
                        )
                    )
                }
            }

            parseArray(root.optJSONArray("lifts"), "LIFT", "lift_type")
            parseArray(root.optJSONArray("pistes"), "PISTE", "difficulty")
            applyFacilities(items)
            _meta.value = ResortStatusFeedMeta(
                resortName = root.optString("resort_name", "Val Thorens / Orelle"),
                sourceLabel = "Offline baseline • Pull to refresh"
            )
        }
    }

    companion object {
        const val LIVE_URL_VAL_THORENS =
            "https://www.les3vallees.com/en/live/lifts-and-trails-opening/val-thorens"

        private val PREFIX_REGEX = Regex(
            """^(tsd|tc|tph|tk|tm|telesiege|telecabine|telepherique|teleski|funitel|tapis)\s+(de\s+la\s+|de\s+l'|des\s+|de\s+|du\s+|d'|la\s+|le\s+|l')?"""
        )
        private val ARTICLE_REGEX = Regex("""^(la\s+|le\s+|les\s+|l')""")
        private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""")
        private val COMBINING_MARKS_REGEX = Regex("""\p{InCombiningDiacriticalMarks}+""")

        fun unescapeHtml(raw: String): String = raw
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")

        /**
         * Strips French accents, lift prefixes (TSD/TC/Funitel/Télécabine), and punctuation
         * so official Les 3 Vallées names match OpenStreetMap piste/lift names reliably.
         */
        fun normalizeName(raw: String): String {
            val unescaped = unescapeHtml(raw)
            val decomposed = Normalizer.normalize(unescaped, Normalizer.Form.NFD)
            val ascii = COMBINING_MARKS_REGEX.replace(decomposed, "")
                .lowercase(Locale.ROOT)
                .trim()
                .trimEnd('.')
            val noPrefix = PREFIX_REGEX.replaceFirst(ascii, "")
            val noArticle = ARTICLE_REGEX.replaceFirst(noPrefix, "")
            return NON_ALNUM_REGEX.replace(noArticle, " ").trim()
        }

        /**
         * Returns minutes until closing in Val Thorens local time (Europe/Paris),
         * or null if closing time is unavailable or already passed.
         */
        fun minutesUntilClose(closeTime: String?): Int? {
            if (closeTime == null || !closeTime.contains(":")) return null
            val parts = closeTime.split(":")
            val closeH = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val closeM = parts.getOrNull(1)?.toIntOrNull() ?: return null

            val fmt = SimpleDateFormat("HH:mm", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Europe/Paris")
            }
            val nowParts = fmt.format(Date()).split(":")
            val nowH = nowParts[0].toInt()
            val nowM = nowParts[1].toInt()

            val diff = (closeH * 60 + closeM) - (nowH * 60 + nowM)
            return if (diff in 1..600) diff else null
        }
    }
}
