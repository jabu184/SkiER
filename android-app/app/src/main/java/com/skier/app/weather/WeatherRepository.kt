package com.skier.app.weather

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class CurrentWeather(
    val tempC: Double,
    val feelsLikeC: Double,
    val weatherCode: Int,
    val windSpeedKmh: Double,
    val windGustsKmh: Double,
    val snowfallCm: Double,
    val snowDepthCm: Int,
    val freezingLevelM: Int?
)

data class HourlyForecastItem(
    val isoTime: String,
    val hourLabel: String, // e.g. "14:00"
    val tempC: Double,
    val weatherCode: Int,
    val snowfallCm: Double,
    val windSpeedKmh: Double
)

data class DailyForecastItem(
    val isoDate: String,
    val dayLabel: String, // e.g. "Today", "Fri 18 Dec"
    val weatherCode: Int,
    val tempMinC: Double,
    val tempMaxC: Double,
    val snowfallSumCm: Double,
    val precipProbMax: Int,
    val windMaxKmh: Double,
    val windGustsMaxKmh: Double
)

data class ResortWeatherReport(
    val elevationM: Int,
    val locationLabel: String,
    val current: CurrentWeather,
    val hourlyNext24h: List<HourlyForecastItem>,
    val daily7Days: List<DailyForecastItem>,
    val updatedAtMs: Long,
    val isFromCache: Boolean
)

data class WeatherUiState(
    val selectedElevationM: Int = 2300,
    val report: ResortWeatherReport? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Fetches elevation-adjusted daily (24h hourly) & 7-day weekly alpine ski forecasts
 * for Val Thorens Village (2300m) and Cime Caron Summit (3200m) from Open-Meteo,
 * with local disk caching for offline viewing on the mountain.
 */
class WeatherRepository(context: Context) {

    private val appContext = context.applicationContext

    private val _uiState = MutableStateFlow(WeatherUiState())
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    init {
        loadFromCache(2300)?.let { cached ->
            _uiState.value = WeatherUiState(selectedElevationM = 2300, report = cached)
        }
    }

    suspend fun selectElevation(elevationM: Int) {
        val cached = loadFromCache(elevationM)
        _uiState.value = _uiState.value.copy(
            selectedElevationM = elevationM,
            report = cached ?: _uiState.value.report,
            errorMessage = null
        )
        refresh(elevationM)
    }

    suspend fun refresh(elevationM: Int = _uiState.value.selectedElevationM) {
        _uiState.value = _uiState.value.copy(
            selectedElevationM = elevationM,
            isLoading = true,
            errorMessage = null
        )

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val raw = fetchForecastJson(elevationM)
                val now = System.currentTimeMillis()
                val parsed = parseForecast(raw, elevationM, now, isFromCache = false)
                cacheFile(elevationM).writeText(
                    JSONObject().apply {
                        put("updatedAtMs", now)
                        put("payload", raw)
                    }.toString(),
                    Charsets.UTF_8
                )
                parsed
            }
        }

        result.onSuccess { report ->
            if (_uiState.value.selectedElevationM == elevationM) {
                _uiState.value = _uiState.value.copy(
                    report = report,
                    isLoading = false,
                    errorMessage = null
                )
            }
        }.onFailure { err ->
            val fallback = loadFromCache(elevationM)
            _uiState.value = _uiState.value.copy(
                report = fallback ?: _uiState.value.report,
                isLoading = false,
                errorMessage = "Offline or weather service unavailable (${err.message ?: "network error"})"
            )
        }
    }

    private fun cacheFile(elevationM: Int): File =
        File(appContext.filesDir, "weather_cache_${elevationM}.json")

    private fun loadFromCache(elevationM: Int): ResortWeatherReport? {
        val file = cacheFile(elevationM)
        if (!file.exists()) return null
        return runCatching {
            val wrapper = JSONObject(file.readText(Charsets.UTF_8))
            val updatedAt = wrapper.optLong("updatedAtMs", 0L)
            val raw = wrapper.getString("payload")
            parseForecast(raw, elevationM, updatedAt, isFromCache = true)
        }.getOrNull()
    }

    private fun fetchForecastJson(elevationM: Int): String {
        val urlStr = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=45.2979&longitude=6.5800&elevation=$elevationM" +
            "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,wind_gusts_10m,snowfall,snow_depth" +
            "&hourly=temperature_2m,weather_code,snowfall,wind_speed_10m,freezing_level_height" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,snowfall_sum,precipitation_probability_max,wind_speed_10m_max,wind_gusts_10m_max" +
            "&forecast_days=7&timezone=Europe%2FParis"

        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "SkiER-Android/1.0")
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

    private fun parseForecast(
        rawJson: String,
        elevationM: Int,
        updatedAtMs: Long,
        isFromCache: Boolean
    ): ResortWeatherReport {
        val root = JSONObject(rawJson)
        val cur = root.getJSONObject("current")
        val hourly = root.getJSONObject("hourly")
        val daily = root.getJSONObject("daily")

        val hTimes = hourly.getJSONArray("time")
        val hTemps = hourly.getJSONArray("temperature_2m")
        val hCodes = hourly.getJSONArray("weather_code")
        val hSnow = hourly.getJSONArray("snowfall")
        val hWind = hourly.getJSONArray("wind_speed_10m")
        val hFreeze = hourly.optJSONArray("freezing_level_height")

        // Find current hour index in Europe/Paris time so next-24h starts right now
        val nowHourPrefix = SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Europe/Paris")
        }.format(Date())

        var startIdx = 0
        for (i in 0 until hTimes.length()) {
            if (hTimes.getString(i).startsWith(nowHourPrefix)) {
                startIdx = i
                break
            }
        }

        val currentFreezeM = if (hFreeze != null && startIdx < hFreeze.length() && !hFreeze.isNull(startIdx)) {
            hFreeze.optDouble(startIdx).toInt()
        } else {
            null
        }

        val hourlyList = mutableListOf<HourlyForecastItem>()
        val endIdx = minOf(startIdx + 24, hTimes.length())
        for (i in startIdx until endIdx) {
            val iso = hTimes.getString(i)
            val hhmm = iso.substringAfter("T", iso).take(5)
            hourlyList.add(
                HourlyForecastItem(
                    isoTime = iso,
                    hourLabel = hhmm,
                    tempC = hTemps.optDouble(i, 0.0),
                    weatherCode = hCodes.optInt(i, 0),
                    snowfallCm = hSnow.optDouble(i, 0.0),
                    windSpeedKmh = hWind.optDouble(i, 0.0)
                )
            )
        }

        val dTimes = daily.getJSONArray("time")
        val dCodes = daily.getJSONArray("weather_code")
        val dMax = daily.getJSONArray("temperature_2m_max")
        val dMin = daily.getJSONArray("temperature_2m_min")
        val dSnow = daily.getJSONArray("snowfall_sum")
        val dProb = daily.getJSONArray("precipitation_probability_max")
        val dWind = daily.getJSONArray("wind_speed_10m_max")
        val dGust = daily.getJSONArray("wind_gusts_10m_max")

        val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val outFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())

        val dailyList = mutableListOf<DailyForecastItem>()
        for (i in 0 until dTimes.length()) {
            val isoDate = dTimes.getString(i)
            val label = when (i) {
                0 -> "Today"
                1 -> "Tomorrow"
                else -> runCatching { inFmt.parse(isoDate)?.let { outFmt.format(it) } }.getOrNull() ?: isoDate
            }
            dailyList.add(
                DailyForecastItem(
                    isoDate = isoDate,
                    dayLabel = label,
                    weatherCode = dCodes.optInt(i, 0),
                    tempMinC = dMin.optDouble(i, 0.0),
                    tempMaxC = dMax.optDouble(i, 0.0),
                    snowfallSumCm = dSnow.optDouble(i, 0.0),
                    precipProbMax = dProb.optInt(i, 0),
                    windMaxKmh = dWind.optDouble(i, 0.0),
                    windGustsMaxKmh = dGust.optDouble(i, 0.0)
                )
            )
        }

        val snowDepthMeters = cur.optDouble("snow_depth", 0.0)
        val current = CurrentWeather(
            tempC = cur.optDouble("temperature_2m", 0.0),
            feelsLikeC = cur.optDouble("apparent_temperature", 0.0),
            weatherCode = cur.optInt("weather_code", 0),
            windSpeedKmh = cur.optDouble("wind_speed_10m", 0.0),
            windGustsKmh = cur.optDouble("wind_gusts_10m", 0.0),
            snowfallCm = cur.optDouble("snowfall", 0.0),
            snowDepthCm = (snowDepthMeters * 100.0).toInt().coerceAtLeast(0),
            freezingLevelM = currentFreezeM
        )

        val locLabel = if (elevationM >= 3000) "Cime Caron Summit (${elevationM}m)" else "Val Thorens Village (${elevationM}m)"

        return ResortWeatherReport(
            elevationM = elevationM,
            locationLabel = locLabel,
            current = current,
            hourlyNext24h = hourlyList,
            daily7Days = dailyList,
            updatedAtMs = updatedAtMs,
            isFromCache = isFromCache
        )
    }

    companion object {
        fun describeWmoCode(code: Int): Pair<String, String> = when (code) {
            0 -> "Clear Sky" to "☀️"
            1 -> "Mostly Clear" to "🌤️"
            2 -> "Partly Cloudy" to "⛅"
            3 -> "Overcast" to "☁️"
            45, 48 -> "Alpine Fog" to "🌫️"
            51, 53, 55, 56, 57 -> "Freezing Drizzle" to "🌦️"
            61, 63, 65, 66, 67 -> "Rain / Sleet" to "🌧️"
            71 -> "Light Snow" to "🌨️"
            73 -> "Moderate Snow" to "❄️"
            75 -> "Heavy Snow" to "❄️"
            77 -> "Snow Grains" to "🌨️"
            80, 81, 82 -> "Showers" to "🌧️"
            85, 86 -> "Snow Showers" to "🌨️"
            95, 96, 99 -> "Thunderstorm" to "⛈️"
            else -> "Mountain Weather" to "🏔️"
        }
    }
}
