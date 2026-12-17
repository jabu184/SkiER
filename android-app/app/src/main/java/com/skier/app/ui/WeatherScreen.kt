package com.skier.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skier.app.ui.theme.GlacierCyan
import com.skier.app.weather.DailyForecastItem
import com.skier.app.weather.HourlyForecastItem
import com.skier.app.weather.ResortWeatherReport
import com.skier.app.weather.WeatherRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Alpine Ski Weather tab powered by Open-Meteo (Val Thorens 2300m Village & 3200m Summit):
 * - Pull-down to refresh with offline caching
 * - Live conditions (temp, feels-like, wind/gusts, snow depth, freezing level)
 * - Next 24h daily hourly strip
 * - 7-day weekly snowfall & wind forecast
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(weatherRepository: WeatherRepository) {
    val uiState by weatherRepository.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(Unit) {
        if (uiState.report == null || uiState.report?.isFromCache == true) {
            weatherRepository.refresh(uiState.selectedElevationM)
        }
    }

    PullToRefreshBox(
        isRefreshing = uiState.isLoading,
        onRefresh = { scope.launch { weatherRepository.refresh(uiState.selectedElevationM) } },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Header + Elevation switcher
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mountain Weather", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        val sub = uiState.report?.let { rep ->
                            val src = if (rep.isFromCache) "Cached" else "Live • Open-Meteo"
                            val ts = if (rep.updatedAtMs > 0L) " • ${timeFmt.format(Date(rep.updatedAtMs))}" else ""
                            "$src$ts"
                        } ?: "Pull down to load forecast"
                        Text(sub, color = GlacierCyan, style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(onClick = { scope.launch { weatherRepository.refresh(uiState.selectedElevationM) } }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh weather", tint = GlacierCyan)
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = uiState.selectedElevationM == 2300,
                        onClick = { scope.launch { weatherRepository.selectElevation(2300) } },
                        label = { Text("Village 2300m") }
                    )
                    FilterChip(
                        selected = uiState.selectedElevationM == 3200,
                        onClick = { scope.launch { weatherRepository.selectElevation(3200) } },
                        label = { Text("Cime Caron 3200m") }
                    )
                }

                uiState.errorMessage?.let { err ->
                    Spacer(Modifier.height(6.dp))
                    Text(err, color = Color(0xFFF59E0B), style = MaterialTheme.typography.labelSmall)
                }
            }

            val report = uiState.report
            if (report == null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (uiState.isLoading) "Loading Val Thorens alpine forecast..." else "Pull down to fetch daily & weekly forecast.",
                            modifier = Modifier.padding(20.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // 1. Current Alpine Conditions Hero Card
                item {
                    CurrentWeatherHeroCard(report)
                }

                // 2. Daily (Next 24h Hourly) Forecast Strip
                item {
                    Text(
                        text = "Today — Hourly Forecast",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(report.hourlyNext24h, key = { it.isoTime }) { hour ->
                            HourlyCard(hour)
                        }
                    }
                }

                // 3. Weekly (7-Day) Forecast Section
                item {
                    Spacer(Modifier.height(4.dp))
                    val weekSnow = report.daily7Days.sumOf { it.snowfallSumCm }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "7-Day Weekly Forecast",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (weekSnow > 0.1) {
                            Surface(color = Color(0xFF0E7490), shape = RoundedCornerShape(50)) {
                                Text(
                                    text = "7d Snow: ${String.format("%.1f", weekSnow)} cm",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                items(report.daily7Days, key = { it.isoDate }) { day ->
                    DailyForecastRow(day)
                }
            }
        }
    }
}

@Composable
private fun CurrentWeatherHeroCard(report: ResortWeatherReport) {
    val cur = report.current
    val (label, emoji) = WeatherRepository.describeWmoCode(cur.weatherCode)
    val highWind = cur.windGustsKmh >= 50.0

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(report.locationLabel, style = MaterialTheme.typography.labelMedium, color = GlacierCyan)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${cur.tempC.roundToInt()}°C",
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.padding(bottom = 6.dp)) {
                            Text(label, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(
                                text = "Feels like ${cur.feelsLikeC.roundToInt()}°C",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(emoji, fontSize = 44.sp)
            }

            if (highWind) {
                Surface(color = Color(0xFFB45309), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "High gusts (${cur.windGustsKmh.roundToInt()} km/h) — watch for upper lift wind holds",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                WeatherStatCell("WIND / GUSTS", "${cur.windSpeedKmh.roundToInt()} / ${cur.windGustsKmh.roundToInt()} km/h")
                WeatherStatCell("SNOW DEPTH", "${cur.snowDepthCm} cm")
                WeatherStatCell("FREEZING LVL", cur.freezingLevelM?.let { "${it}m" } ?: "--")
            }
        }
    }
}

@Composable
private fun WeatherStatCell(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
    }
}

@Composable
private fun HourlyCard(item: HourlyForecastItem) {
    val (_, emoji) = WeatherRepository.describeWmoCode(item.weatherCode)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.width(74.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 6.dp)
        ) {
            Text(item.hourLabel, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
            Text(emoji, fontSize = 22.sp)
            Text("${item.tempC.roundToInt()}°", fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text(
                text = if (item.snowfallCm >= 0.1) "${String.format("%.1f", item.snowfallCm)}cm" else "${item.windSpeedKmh.roundToInt()}km/h",
                style = MaterialTheme.typography.labelSmall,
                color = if (item.snowfallCm >= 0.1) GlacierCyan else Color(0xFF94A3B8)
            )
        }
    }
}

@Composable
private fun DailyForecastRow(day: DailyForecastItem) {
    val (label, emoji) = WeatherRepository.describeWmoCode(day.weatherCode)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(emoji, fontSize = 24.sp)
                Column {
                    Text(day.dayLabel, fontWeight = FontWeight.Bold)
                    Text(
                        text = "$label • Wind ${day.windGustsMaxKmh.roundToInt()} km/h",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (day.snowfallSumCm >= 0.2) {
                    Surface(color = Color(0xFF0E7490), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "❄️ ${String.format("%.1f", day.snowfallSumCm)}cm",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else if (day.precipProbMax >= 20) {
                    Text(
                        text = "${day.precipProbMax}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = GlacierCyan
                    )
                }

                Text(
                    text = "${day.tempMinC.roundToInt()}° / ${day.tempMaxC.roundToInt()}°",
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }
        }
    }
}
