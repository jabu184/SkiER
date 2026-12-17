package com.skier.app.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skier.app.routing.PisteDifficulty
import com.skier.app.routing.ResortLandmark
import com.skier.app.routing.RouteResult
import com.skier.app.tracking.LiveTrackingState
import com.skier.app.tracking.TrackingService
import com.skier.app.ui.theme.GlacierCyan
import com.skier.app.ui.theme.PisteBlack
import com.skier.app.ui.theme.PisteBlue
import com.skier.app.ui.theme.PisteGreen
import com.skier.app.ui.theme.PisteRed
import com.skier.app.ui.theme.SafetyOrange
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.eq
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.match
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.roundToInt

private const val SOURCE_RESORT = "val-thorens-source"
private const val SOURCE_ROUTE = "active-route-source"
private const val SOURCE_USER = "user-location-source"

private const val LAYER_PISTES = "pistes-layer"
private const val LAYER_LIFTS = "lifts-layer"
private const val LAYER_ROUTE = "active-route-layer"
private const val LAYER_USER = "user-location-layer"

/**
 * Self-contained offline MapLibre base style (no remote tiles required to render pistes/lifts).
 */
private val OFFLINE_ALPINE_STYLE_JSON = """
{
  "version": 8,
  "name": "SkiER Offline Alpine",
  "sources": {},
  "layers": [
    {
      "id": "alpine-snow-background",
      "type": "background",
      "paint": {
        "background-color": "#DDE6F0"
      }
    }
  ]
}
""".trimIndent()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    viewModel: MapViewModel,
    hasLocationPermission: Boolean,
    onRequestLocationPermission: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tracking by viewModel.trackingState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showRouteSheet by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Offline MapLibre Native view rendering Val Thorens pistes, lifts, route & live GPS
        ValThorensMapView(
            activeRoute = uiState.activeRoute,
            tracking = tracking,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top overlay: Turn-by-turn cue banner + Max difficulty chips
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            uiState.currentCue?.let { cue ->
                NavigationCueBanner(
                    instruction = cue.instruction,
                    stepIndex = uiState.activeCueIndex,
                    totalSteps = uiState.activeRoute?.cues?.size ?: 1,
                    etaMinutes = ((uiState.activeRoute?.estimatedTimeS ?: 0.0) / 60.0).roundToInt(),
                    totalDistanceKm = (uiState.activeRoute?.totalDistanceM ?: 0.0) / 1000.0,
                    onPrev = { viewModel.advanceCue(-1) },
                    onNext = { viewModel.advanceCue(1) },
                    onClear = { viewModel.clearRoute() }
                )
            }

            uiState.routeError?.let { err ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC991B1B)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = err,
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            DifficultyFilterRow(
                selected = uiState.maxDifficulty,
                onSelect = viewModel::setMaxDifficulty
            )
        }

        // 3. Bottom overlay: Route button + Live Telemetry HUD + Start/Pause/Stop controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FloatingActionButton(
                    onClick = { showRouteSheet = true },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = GlacierCyan
                ) {
                    Icon(Icons.Default.AltRoute, contentDescription = "Plan Ski Route")
                }
            }

            TelemetryHudCard(
                tracking = tracking,
                onStart = {
                    if (!hasLocationPermission) {
                        onRequestLocationPermission()
                    } else {
                        TrackingService.sendCommand(context, TrackingService.ACTION_START)
                    }
                },
                onPauseToggle = {
                    val action = if (tracking.isPaused) {
                        TrackingService.ACTION_RESUME
                    } else {
                        TrackingService.ACTION_PAUSE
                    }
                    TrackingService.sendCommand(context, action)
                },
                onStop = {
                    TrackingService.sendCommand(context, TrackingService.ACTION_STOP)
                }
            )
        }
    }

    if (showRouteSheet) {
        ModalBottomSheet(onDismissRequest = { showRouteSheet = false }) {
            RoutePlannerSheet(
                landmarks = uiState.landmarks,
                selectedStart = uiState.selectedStart,
                selectedDestination = uiState.selectedDestination,
                hasGpsFix = tracking.hasGpsFix,
                onSelectStart = viewModel::setStartLandmark,
                onSelectDestination = viewModel::setDestinationLandmark,
                onComputeRoute = { useGps ->
                    viewModel.computeRoute(useCurrentGpsStart = useGps)
                    showRouteSheet = false
                }
            )
        }
    }
}

@Composable
private fun ValThorensMapView(
    activeRoute: RouteResult?,
    tracking: LiveTrackingState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    LaunchedEffect(activeRoute, styleReady) {
        if (!styleReady) return@LaunchedEffect
        val style = mapRef?.style ?: return@LaunchedEffect
        val routeSource = style.getSourceAs<GeoJsonSource>(SOURCE_ROUTE) ?: return@LaunchedEffect
        if (activeRoute == null || activeRoute.polylineLonLat.size < 2) {
            routeSource.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        } else {
            val points = activeRoute.polylineLonLat.map { (lon, lat) -> Point.fromLngLat(lon, lat) }
            routeSource.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(points)))
        }
    }

    LaunchedEffect(tracking.lat, tracking.lon, tracking.hasGpsFix, styleReady) {
        if (!styleReady) return@LaunchedEffect
        val style = mapRef?.style ?: return@LaunchedEffect
        val userSource = style.getSourceAs<GeoJsonSource>(SOURCE_USER) ?: return@LaunchedEffect
        userSource.setGeoJson(Feature.fromGeometry(Point.fromLngLat(tracking.lon, tracking.lat)))
    }

    AndroidView(
        factory = {
            mapView.apply {
                onCreate(null)
                getMapAsync { map ->
                    mapRef = map
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(45.2979, 6.5800)) // Val Thorens village center
                        .zoom(13.2)
                        .build()

                    map.setStyle(Style.Builder().fromJson(OFFLINE_ALPINE_STYLE_JSON)) { style ->
                        installResortLayers(context, style)
                        styleReady = true
                    }
                }
            }
        },
        modifier = modifier
    )
}

private fun installResortLayers(context: Context, style: Style) {
    val geoJson = runCatching {
        context.assets.open("val_thorens.geojson").bufferedReader().use { it.readText() }
    }.getOrElse { """{"type":"FeatureCollection","features":[]}""" }

    style.addSource(GeoJsonSource(SOURCE_RESORT, geoJson))
    style.addSource(GeoJsonSource(SOURCE_ROUTE, FeatureCollection.fromFeatures(emptyArray())))
    style.addSource(GeoJsonSource(SOURCE_USER, Feature.fromGeometry(Point.fromLngLat(6.5800, 45.2979))))

    // Color-coded downhill pistes
    val pisteLayer = LineLayer(LAYER_PISTES, SOURCE_RESORT).apply {
        setFilter(eq(get("edge_type"), literal("PISTE")))
        setProperties(
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(3.2f),
            lineOpacity(0.92f),
            lineColor(
                match(
                    get("difficulty"),
                    literal("#e74c3c"),
                    stop("novice", "#2ecc71"),
                    stop("easy", "#3498db"),
                    stop("intermediate", "#e74c3c"),
                    stop("advanced", "#111111"),
                    stop("expert", "#111111")
                )
            )
        )
    }

    // Dashed ski lifts
    val liftLayer = LineLayer(LAYER_LIFTS, SOURCE_RESORT).apply {
        setFilter(eq(get("edge_type"), literal("LIFT")))
        setProperties(
            lineCap(Property.LINE_CAP_BUTT),
            lineJoin(Property.LINE_JOIN_MITER),
            lineWidth(2.4f),
            lineColor("#334155"),
            lineDasharray(arrayOf(2.5f, 1.5f))
        )
    }

    // Active A* navigation route overlay
    val routeLayer = LineLayer(LAYER_ROUTE, SOURCE_ROUTE).apply {
        setProperties(
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(6.0f),
            lineColor("#00E5FF"),
            lineOpacity(0.95f)
        )
    }

    // Current skier location marker
    val userLayer = CircleLayer(LAYER_USER, SOURCE_USER).apply {
        setProperties(
            circleRadius(7f),
            circleColor("#FF6B35"),
            circleStrokeWidth(2.5f),
            circleStrokeColor("#FFFFFF")
        )
    }

    style.addLayer(pisteLayer)
    style.addLayer(liftLayer)
    style.addLayer(routeLayer)
    style.addLayer(userLayer)
}

@Composable
private fun NavigationCueBanner(
    instruction: String,
    stepIndex: Int,
    totalSteps: Int,
    etaMinutes: Int,
    totalDistanceKm: Double,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClear: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xEE0B1320)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "STEP ${stepIndex + 1}/$totalSteps • ~${etaMinutes} min • ${String.format("%.1f", totalDistanceKm)} km",
                        color = GlacierCyan,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = instruction,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onPrev, enabled = stepIndex > 0) {
                    Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Previous cue", tint = Color.White)
                }
                IconButton(onClick = onNext, enabled = stepIndex < totalSteps - 1) {
                    Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Next cue", tint = Color.White)
                }
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Close, contentDescription = "Clear route", tint = Color.LightGray)
                }
            }
        }
    }
}

@Composable
private fun DifficultyFilterRow(
    selected: PisteDifficulty,
    onSelect: (PisteDifficulty) -> Unit
) {
    val options = listOf(
        PisteDifficulty.NOVICE to PisteGreen,
        PisteDifficulty.EASY to PisteBlue,
        PisteDifficulty.INTERMEDIATE to PisteRed,
        PisteDifficulty.EXPERT to PisteBlack
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (diff, swatch) ->
            FilterChip(
                selected = selected == diff,
                onClick = { onSelect(diff) },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(swatch, RoundedCornerShape(50))
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Max ${diff.displayName}")
                    }
                }
            )
        }
    }
}

@Composable
private fun TelemetryHudCard(
    tracking: LiveTrackingState,
    onStart: () -> Unit,
    onPauseToggle: () -> Unit,
    onStop: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xF0141F33)),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = when {
                        tracking.isPaused -> Color(0xFFB45309)
                        tracking.isTracking -> Color(0xFF0E7490)
                        else -> Color(0xFF334155)
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = when {
                            !tracking.isTracking -> "READY"
                            tracking.isPaused -> "PAUSED"
                            else -> tracking.activityState.name
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = if (tracking.barometerActive) "Barometer + GPS" else "GPS Altitude",
                    color = Color(0xFF94A3B8),
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricCell("SPEED", "${tracking.speedKmh.roundToInt()}", "km/h")
                MetricCell("ELEVATION", "${tracking.elevationM.roundToInt()}", "m")
                MetricCell("VERT DROP", "${tracking.verticalDropM.roundToInt()}", "m")
                MetricCell("RUNS", "${tracking.runCount}", "runs")
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!tracking.isTracking) {
                    Button(
                        onClick = onStart,
                        colors = ButtonDefaults.buttonColors(containerColor = SafetyOrange),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Start Ski Tracking", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onPauseToggle,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (tracking.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (tracking.isPaused) "Resume" else "Pause")
                    }
                    OutlinedButton(
                        onClick = onStop,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, tint = Color(0xFFEF4444))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop", color = Color(0xFFEF4444))
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCell(label: String, value: String, unit: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Spacer(Modifier.width(3.dp))
            Text(unit, fontSize = 11.sp, color = Color(0xFFCBD5E1), modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun RoutePlannerSheet(
    landmarks: List<ResortLandmark>,
    selectedStart: ResortLandmark?,
    selectedDestination: ResortLandmark?,
    hasGpsFix: Boolean,
    onSelectStart: (ResortLandmark) -> Unit,
    onSelectDestination: (ResortLandmark) -> Unit,
    onComputeRoute: (useGpsStart: Boolean) -> Unit
) {
    var pickingDestination by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }

    val filtered = remember(landmarks, search) {
        if (search.isBlank()) landmarks
        else landmarks.filter { it.label.contains(search.trim(), ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Offline Mountain Router", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilterChip(
                selected = !pickingDestination,
                onClick = { pickingDestination = false },
                label = { Text("Start: ${selectedStart?.label ?: "Select"}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = pickingDestination,
                onClick = { pickingDestination = true },
                label = { Text("Dest: ${selectedDestination?.label ?: "Select"}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text(if (pickingDestination) "Search destination lift/peak" else "Search starting lift") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
            items(filtered, key = { "${it.label}_${it.nodeId}" }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (pickingDestination) onSelectDestination(item) else onSelectStart(item)
                        }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(item.label, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = item.ele?.let { "${it.roundToInt()}m" } ?: "",
                        color = GlacierCyan,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hasGpsFix) {
                OutlinedButton(
                    onClick = { onComputeRoute(true) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("From My GPS")
                }
            }
            Button(
                onClick = { onComputeRoute(false) },
                modifier = Modifier.weight(1f),
                enabled = selectedStart != null && selectedDestination != null
            ) {
                Text("Calculate Route")
            }
        }
    }
}
