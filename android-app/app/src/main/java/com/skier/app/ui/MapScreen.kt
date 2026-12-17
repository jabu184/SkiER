package com.skier.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.skier.app.routing.FacilityLiveStatus
import com.skier.app.routing.HomeLocation
import com.skier.app.routing.PisteDifficulty
import com.skier.app.routing.ResortLandmark
import com.skier.app.routing.ResortStatusRepository
import com.skier.app.routing.RouteResult
import com.skier.app.tracking.LiveTrackingState
import com.skier.app.tracking.TrackingService
import com.skier.app.ui.theme.GlacierCyan
import com.skier.app.ui.theme.PisteBlack
import com.skier.app.ui.theme.PisteBlue
import com.skier.app.ui.theme.PisteGreen
import com.skier.app.ui.theme.PisteRed
import com.skier.app.ui.theme.SafetyOrange
import com.skier.app.webcam.ValThorensWebcams
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.all
import org.maplibre.android.style.expressions.Expression.any
import org.maplibre.android.style.expressions.Expression.eq
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.match
import org.maplibre.android.style.expressions.Expression.neq
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.switchCase
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.symbolPlacement
import org.maplibre.android.style.layers.PropertyFactory.symbolSpacing
import org.maplibre.android.style.layers.PropertyFactory.textAnchor
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textOffset
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.roundToInt

private const val SOURCE_RESORT = "val-thorens-source"
private const val SOURCE_WEBCAMS = "val-thorens-webcams-source"
private const val SOURCE_ROUTE = "active-route-source"
private const val SOURCE_USER = "user-location-source"
private const val SOURCE_HOME = "home-location-source"

private const val IMAGE_NO_ENTRY = "no-entry-sign-icon"
private const val IMAGE_WEBCAM = "webcam-pin-icon"

private const val LAYER_TOPO = "topo-base-layer"
private const val LAYER_PISTES_CASING = "pistes-casing-layer"
private const val LAYER_PISTES_OPEN = "pistes-open-layer"
private const val LAYER_PISTES_CLOSED = "pistes-closed-layer"
private const val LAYER_LIFTS_CASING = "lifts-casing-layer"
private const val LAYER_LIFTS_OPEN = "lifts-open-layer"
private const val LAYER_LIFTS_CLOSED = "lifts-closed-layer"
private const val LAYER_CLOSED_NO_ENTRY = "closed-no-entry-layer"
private const val LAYER_POIS = "pois-circle-layer"
private const val LAYER_WEBCAMS = "webcams-symbol-layer"
private const val LAYER_WEBCAM_LABELS = "webcams-label-layer"
private const val LAYER_PISTE_LABELS = "pistes-label-layer"
private const val LAYER_LIFT_LABELS = "lifts-label-layer"
private const val LAYER_POI_LABELS = "pois-label-layer"
private const val LAYER_ROUTE_CASING = "active-route-casing-layer"
private const val LAYER_ROUTE = "active-route-layer"
private const val LAYER_HOME_PIN = "home-pin-layer"
private const val LAYER_HOME_LABEL = "home-label-layer"
private const val LAYER_USER_HALO = "user-location-halo-layer"
private const val LAYER_USER = "user-location-layer"

/**
 * Offline-resilient alpine MapLibre style:
 * - Renders crisp snow background offline with zero network dependency.
 * - Optional OpenTopoMap contour underlay & MapLibre vector glyphs when online.
 */
private val ALPINE_STYLE_JSON = """
{
  "version": 8,
  "name": "SkiER Alpine",
  "glyphs": "https://demotiles.maplibre.org/font/{fontstack}/{range}.pbf",
  "sources": {
    "topo-base": {
      "type": "raster",
      "tiles": [
        "https://a.tile.opentopomap.org/{z}/{x}/{y}.png",
        "https://b.tile.opentopomap.org/{z}/{x}/{y}.png"
      ],
      "tileSize": 256,
      "maxzoom": 17
    }
  },
  "layers": [
    {
      "id": "alpine-snow-background",
      "type": "background",
      "paint": {
        "background-color": "#E2EBF4"
      }
    },
    {
      "id": "$LAYER_TOPO",
      "type": "raster",
      "source": "topo-base",
      "paint": {
        "raster-opacity": 0.55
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
    val homeLocation by viewModel.homeLocation.collectAsStateWithLifecycle()
    val facilities by viewModel.facilities.collectAsStateWithLifecycle()
    val statusMeta by viewModel.statusMeta.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showRouteSheet by remember { mutableStateOf(false) }
    var showLayerSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showHomePickerSheet by remember { mutableStateOf(false) }
    var showSosDialog by remember { mutableStateOf(false) }

    val openLiftsCount = remember(facilities) { facilities.count { it.type == "LIFT" && it.isOpen } }
    val closedLiftsCount = remember(facilities) { facilities.count { it.type == "LIFT" && !it.isOpen } }
    val closedPistesCount = remember(facilities) { facilities.count { it.type == "PISTE" && !it.isOpen } }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Offline-ready MapLibre Native view with live status colors, GPS puck, Home pin & tap inspection
        ValThorensMapView(
            statusGeoJson = uiState.statusGeoJson,
            layerConfig = uiState.layerConfig,
            activeRoute = uiState.activeRoute,
            tracking = tracking,
            homeLocation = homeLocation,
            cameraFocus = uiState.cameraFocus,
            onFeatureTapped = { name, type, diff, liftType, poiType, len, ele, lat, lon ->
                viewModel.inspectMapFeature(name, type, diff, liftType, poiType, len, ele, lat, lon)
            },
            onWebcamTapped = { webcamId ->
                viewModel.selectWebcamById(webcamId)
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top overlay: Active Turn-by-Turn Cue OR Quick Resort Search + Filter Chips + GPS/Status Indicators
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val cue = uiState.currentCue
            if (cue != null) {
                NavigationCueBanner(
                    instruction = cue.instruction,
                    nextInstruction = uiState.activeRoute?.cues?.getOrNull(uiState.activeCueIndex + 1)?.instruction,
                    stepIndex = uiState.activeCueIndex,
                    totalSteps = uiState.activeRoute?.cues?.size ?: 1,
                    etaMinutes = ((uiState.activeRoute?.estimatedTimeS ?: 0.0) / 60.0).roundToInt(),
                    totalDistanceKm = (uiState.activeRoute?.totalDistanceM ?: 0.0) / 1000.0,
                    onPrev = { viewModel.advanceCue(-1) },
                    onNext = { viewModel.advanceCue(1) },
                    onClear = { viewModel.clearRoute() }
                )
            } else {
                QuickSearchBar(onClick = { showSearchSheet = true })
            }

            uiState.routeError?.let { err ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xDD991B1B)),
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

            QuickMapFilterChips(
                layerConfig = uiState.layerConfig,
                onToggleLabels = { viewModel.updateLayerConfig { it.copy(showLabels = !it.showLabels) } },
                onToggleStatus = { viewModel.updateLayerConfig { it.copy(showStatusColors = !it.showStatusColors) } },
                onToggleWebcams = { viewModel.updateLayerConfig { it.copy(showWebcams = !it.showWebcams) } },
                onTogglePois = { viewModel.updateLayerConfig { it.copy(showPois = !it.showPois) } }
            )

            // Live GPS acquisition banner ("Waiting for GPS...") + Live Status legend pill
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                GpsStatusPill(
                    hasPermission = hasLocationPermission,
                    hasGpsFix = tracking.hasGpsFix,
                    onRequestPermission = onRequestLocationPermission,
                    onCenterGps = { viewModel.centerCameraOnUser() }
                )

                if (uiState.layerConfig.showStatusColors) {
                    LiveStatusLegendPill(
                        openLifts = openLiftsCount,
                        closedLifts = closedLiftsCount,
                        closedPistes = closedPistesCount,
                        sourceLabel = statusMeta.sourceLabel
                    )
                }
            }
        }

        // 3. Right-side floating alpine controls (Layers, Return Home, Center GPS, SOS, Route Planner)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SmallFloatingActionButton(
                onClick = { showLayerSheet = true },
                containerColor = Color(0xEE141F33),
                contentColor = GlacierCyan
            ) {
                Icon(Icons.Default.Layers, contentDescription = "Map Layers & Filters")
            }

            // Return to Home button (routes straight back to saved Home lift/POI, or opens Home picker)
            SmallFloatingActionButton(
                onClick = {
                    if (!viewModel.navigateReturnHome()) {
                        showHomePickerSheet = true
                    }
                },
                containerColor = if (homeLocation != null) Color(0xFFD97706) else Color(0xEE141F33),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Home, contentDescription = "Return to Home")
            }

            SmallFloatingActionButton(
                onClick = {
                    if (!hasLocationPermission) {
                        onRequestLocationPermission()
                    } else {
                        viewModel.centerCameraOnUser()
                    }
                },
                containerColor = Color(0xEE141F33),
                contentColor = if (tracking.hasGpsFix) GlacierCyan else Color.White
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Center on GPS Location")
            }

            SmallFloatingActionButton(
                onClick = { showSosDialog = true },
                containerColor = Color(0xEE991B1B),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.HealthAndSafety, contentDescription = "Ski Patrol SOS")
            }

            FloatingActionButton(
                onClick = { showRouteSheet = true },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = GlacierCyan
            ) {
                Icon(Icons.Default.AltRoute, contentDescription = "Plan Ski Route")
            }
        }

        // 4. Bottom overlay: Live Telemetry HUD + Start/Pause/Stop
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            TelemetryHudCard(
                tracking = tracking,
                homeLocation = homeLocation,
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

    // Live Webcam Preview Dialog (tap any camera marker on the map)
    uiState.selectedWebcam?.let { webcam ->
        WebcamPreviewDialog(
            webcam = webcam,
            onNavigateHere = { viewModel.navigateToWebcam(webcam) },
            onDismiss = { viewModel.dismissWebcam() }
        )
    }

    // Feature Inspector Sheet (tap any piste, lift, peak, station, or chalet on the map)
    uiState.inspectedFeature?.let { inspected ->
        val isCurrentHome = homeLocation?.name.equals(inspected.name, ignoreCase = true)
        ModalBottomSheet(onDismissRequest = { viewModel.dismissInspector() }) {
            FeatureInspectorSheet(
                feature = inspected,
                hasGpsFix = tracking.hasGpsFix,
                isHome = isCurrentHome,
                onNavigateHere = { useGps -> viewModel.navigateToInspected(useGps) },
                onSetAsStart = { viewModel.setInspectedAsStart() },
                onSetAsHome = { viewModel.setInspectedAsHome() }
            )
        }
    }

    // Map Layer & Filter Sheet
    if (showLayerSheet) {
        ModalBottomSheet(onDismissRequest = { showLayerSheet = false }) {
            MapLayersFilterSheet(
                config = uiState.layerConfig,
                homeLocation = homeLocation,
                onUpdate = viewModel::updateLayerConfig,
                onChangeHome = {
                    showLayerSheet = false
                    showHomePickerSheet = true
                },
                onClearHome = { viewModel.clearHomeLocation() }
            )
        }
    }

    // Quick Resort Search Sheet
    if (showSearchSheet) {
        ModalBottomSheet(onDismissRequest = { showSearchSheet = false }) {
            ResortSearchSheet(
                title = "Explore Val Thorens / Orelle",
                features = uiState.searchableFeatures,
                onPick = { item ->
                    viewModel.selectSearchFeature(item)
                    showSearchSheet = false
                }
            )
        }
    }

    // Choose Home Lift / POI Sheet (shown when tapping Return Home with no Home saved yet)
    if (showHomePickerSheet) {
        ModalBottomSheet(onDismissRequest = { showHomePickerSheet = false }) {
            ResortSearchSheet(
                title = "Set Home Base (Lift or POI)",
                features = uiState.searchableFeatures,
                onPick = { item ->
                    viewModel.setSearchFeatureAsHome(item)
                    showHomePickerSheet = false
                }
            )
        }
    }

    // Route Planner Sheet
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

    // Offline Ski Patrol SOS Dialog
    if (showSosDialog) {
        val sos = remember(tracking.lat, tracking.lon, tracking.elevationM, tracking.hasGpsFix) {
            viewModel.resolveSosInfo()
        }
        SkiPatrolSosDialog(
            sos = sos,
            onCallNumber = { phone ->
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                context.startActivity(intent)
            },
            onDismiss = { showSosDialog = false }
        )
    }
}

@Composable
private fun GpsStatusPill(
    hasPermission: Boolean,
    hasGpsFix: Boolean,
    onRequestPermission: () -> Unit,
    onCenterGps: () -> Unit
) {
    when {
        !hasPermission -> {
            Surface(
                color = Color(0xE6B45309),
                shape = RoundedCornerShape(50),
                modifier = Modifier.clickable(onClick = onRequestPermission)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(Icons.Default.GpsFixed, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tap to enable GPS", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
        !hasGpsFix -> {
            Surface(
                color = Color(0xE60F172A),
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    CircularProgressIndicator(
                        color = GlacierCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Waiting for GPS...", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        else -> {
            Surface(
                color = Color(0xE615803D),
                shape = RoundedCornerShape(50),
                modifier = Modifier.clickable(onClick = onCenterGps)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(Icons.Default.GpsFixed, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("GPS Live", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun LiveStatusLegendPill(
    openLifts: Int,
    closedLifts: Int,
    closedPistes: Int,
    sourceLabel: String
) {
    Surface(
        color = Color(0xE60B1320),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Box(Modifier.size(8.dp).background(Color(0xFF16A34A), CircleShape))
            Text("$openLifts lifts open", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Box(Modifier.size(8.dp).background(Color(0xFFDC2626), CircleShape))
            Text("${closedLifts}L / ${closedPistes}P closed", color = Color(0xFFFCA5A5), style = MaterialTheme.typography.labelSmall)
            if (sourceLabel.startsWith("Live")) {
                Text("• LIVE", color = Color(0xFF22C55E), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun ValThorensMapView(
    statusGeoJson: String?,
    layerConfig: MapLayerConfig,
    activeRoute: RouteResult?,
    tracking: LiveTrackingState,
    homeLocation: HomeLocation?,
    cameraFocus: CameraFocusRequest?,
    onFeatureTapped: (
        name: String,
        edgeType: String,
        difficulty: String?,
        liftType: String?,
        poiType: String?,
        lengthM: Double,
        eleM: Double?,
        lat: Double,
        lon: Double
    ) -> Unit,
    onWebcamTapped: (webcamId: String) -> Unit,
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

    // Keep resort GeoJSON synced with live OPEN/CLOSED/FORECAST statuses
    LaunchedEffect(statusGeoJson, styleReady) {
        if (!styleReady || statusGeoJson == null) return@LaunchedEffect
        val style = mapRef?.style ?: return@LaunchedEffect
        style.getSourceAs<GeoJsonSource>(SOURCE_RESORT)?.setGeoJson(statusGeoJson)
    }

    // Apply Map Layer & Filter toggles live
    LaunchedEffect(layerConfig, styleReady) {
        if (!styleReady) return@LaunchedEffect
        val style = mapRef?.style ?: return@LaunchedEffect
        applyLayerConfig(style, layerConfig)
    }

    // Update active A* route polyline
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

    // Update Home pin marker
    LaunchedEffect(homeLocation, styleReady) {
        if (!styleReady) return@LaunchedEffect
        val style = mapRef?.style ?: return@LaunchedEffect
        val homeSource = style.getSourceAs<GeoJsonSource>(SOURCE_HOME) ?: return@LaunchedEffect
        if (homeLocation == null) {
            homeSource.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        } else {
            val feat = Feature.fromGeometry(Point.fromLngLat(homeLocation.lon, homeLocation.lat)).apply {
                addStringProperty("label", "HOME: ${homeLocation.name}")
            }
            homeSource.setGeoJson(feat)
        }
    }

    // Only show real GPS puck when a genuine GPS fix is present
    LaunchedEffect(tracking.lat, tracking.lon, tracking.hasGpsFix, styleReady) {
        if (!styleReady) return@LaunchedEffect
        val style = mapRef?.style ?: return@LaunchedEffect
        val vis = if (tracking.hasGpsFix) Property.VISIBLE else Property.NONE
        style.getLayer(LAYER_USER)?.setProperties(visibility(vis))
        style.getLayer(LAYER_USER_HALO)?.setProperties(visibility(vis))
        if (tracking.hasGpsFix) {
            style.getSourceAs<GeoJsonSource>(SOURCE_USER)
                ?.setGeoJson(Feature.fromGeometry(Point.fromLngLat(tracking.lon, tracking.lat)))
        }
    }

    // Smooth camera focus when picking search result / route / recenter
    LaunchedEffect(cameraFocus, styleReady) {
        if (!styleReady || cameraFocus == null) return@LaunchedEffect
        val map = mapRef ?: return@LaunchedEffect
        val pos = CameraPosition.Builder()
            .target(LatLng(cameraFocus.lat, cameraFocus.lon))
            .zoom(cameraFocus.zoom)
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 550)
    }

    AndroidView(
        factory = {
            mapView.apply {
                onCreate(null)
                getMapAsync { map ->
                    mapRef = map
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(45.2979, 6.5800))
                        .zoom(13.2)
                        .build()

                    map.setStyle(Style.Builder().fromJson(ALPINE_STYLE_JSON)) { style ->
                        installResortLayers(style, statusGeoJson)
                        applyLayerConfig(style, layerConfig)
                        styleReady = true
                    }

                    map.addOnMapClickListener { latLng ->
                        val screenPt = map.projection.toScreenLocation(latLng)
                        val hitBox = RectF(
                            screenPt.x - 28f,
                            screenPt.y - 28f,
                            screenPt.x + 28f,
                            screenPt.y + 28f
                        )
                        // Check webcam pins first so tapping a camera opens live preview immediately
                        val camHits = map.queryRenderedFeatures(hitBox, LAYER_WEBCAMS)
                        val camId = camHits.firstOrNull()?.safeString("webcam_id")
                        if (camId != null) {
                            onWebcamTapped(camId)
                            return@addOnMapClickListener true
                        }

                        val hits = map.queryRenderedFeatures(
                            hitBox,
                            LAYER_POIS,
                            LAYER_LIFTS_OPEN,
                            LAYER_LIFTS_CLOSED,
                            LAYER_PISTES_OPEN,
                            LAYER_PISTES_CLOSED
                        )
                        val feat = hits.firstOrNull() ?: return@addOnMapClickListener false

                        val name = feat.safeString("name") ?: return@addOnMapClickListener false
                        val edgeType = feat.safeString("edge_type") ?: "PISTE"
                        val difficulty = feat.safeString("difficulty")
                        val liftType = feat.safeString("lift_type")
                        val poiType = feat.safeString("poi_type")
                        val lengthM = feat.safeDouble("length_m") ?: 0.0
                        val eleM = feat.safeDouble("ele_m")

                        onFeatureTapped(
                            name,
                            edgeType,
                            difficulty,
                            liftType,
                            poiType,
                            lengthM,
                            eleM,
                            latLng.latitude,
                            latLng.longitude
                        )
                        true
                    }
                }
            }
        },
        modifier = modifier
    )
}

private fun Feature.safeString(key: String): String? {
    if (!hasProperty(key)) return null
    return runCatching { getStringProperty(key) }.getOrNull()?.takeIf { it.isNotBlank() }
}

private fun Feature.safeDouble(key: String): Double? {
    if (!hasProperty(key)) return null
    return runCatching { getNumberProperty(key)?.toDouble() }.getOrNull()
}

private fun difficultyColorExpression(): Expression = match(
    get("difficulty"),
    literal("#e74c3c"),
    stop("novice", "#2ecc71"),
    stop("easy", "#3498db"),
    stop("intermediate", "#e74c3c"),
    stop("advanced", "#111111"),
    stop("expert", "#111111")
)

private fun createNoEntryBitmap(): Bitmap {
    val size = 56
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f

    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#DC2626") }

    // Classic European No-Entry road sign: white rim, crimson circle, thick white horizontal bar
    canvas.drawCircle(cx, cy, size / 2f - 1f, whitePaint)
    canvas.drawCircle(cx, cy, size / 2f - 5f, redPaint)
    canvas.drawRoundRect(
        RectF(size * 0.20f, cy - 4.5f, size * 0.80f, cy + 4.5f),
        3f,
        3f,
        whitePaint
    )
    return bmp
}

private fun createWebcamPinBitmap(): Bitmap {
    val size = 64
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f

    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#0284C7") }
    val lensPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#0B1320") }

    // Outer white ring + glacier-blue badge
    canvas.drawCircle(cx, cy, size / 2f - 1f, whitePaint)
    canvas.drawCircle(cx, cy, size / 2f - 5f, bgPaint)

    // Camera viewfinder bump + rectangular camera body + dark circular lens
    canvas.drawRoundRect(RectF(cx - 8f, cy - 15f, cx + 8f, cy - 8f), 2.5f, 2.5f, whitePaint)
    canvas.drawRoundRect(RectF(cx - 16f, cy - 10f, cx + 16f, cy + 12f), 4f, 4f, whitePaint)
    canvas.drawCircle(cx, cy + 1f, 6.5f, lensPaint)
    canvas.drawCircle(cx, cy + 1f, 3.0f, bgPaint)
    return bmp
}

private fun installResortLayers(style: Style, initialGeoJson: String?) {
    val geoJson = initialGeoJson ?: """{"type":"FeatureCollection","features":[]}"""
    style.addImage(IMAGE_NO_ENTRY, createNoEntryBitmap())
    style.addImage(IMAGE_WEBCAM, createWebcamPinBitmap())
    style.addSource(GeoJsonSource(SOURCE_RESORT, geoJson))

    val webcamFeatures = ValThorensWebcams.all.map { cam ->
        Feature.fromGeometry(Point.fromLngLat(cam.lon, cam.lat)).apply {
            addStringProperty("webcam_id", cam.id)
            addStringProperty("label", "${cam.name} (${cam.elevationM}m)")
        }
    }
    style.addSource(GeoJsonSource(SOURCE_WEBCAMS, FeatureCollection.fromFeatures(webcamFeatures)))
    style.addSource(GeoJsonSource(SOURCE_ROUTE, FeatureCollection.fromFeatures(emptyArray())))
    style.addSource(GeoJsonSource(SOURCE_HOME, FeatureCollection.fromFeatures(emptyArray())))
    style.addSource(GeoJsonSource(SOURCE_USER, FeatureCollection.fromFeatures(emptyArray())))

    // White halo casing beneath pistes so every trail color pops against snow/topo
    val pisteCasing = LineLayer(LAYER_PISTES_CASING, SOURCE_RESORT).apply {
        setFilter(eq(get("edge_type"), literal("PISTE")))
        setProperties(
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(5.8f),
            lineColor("#FFFFFF"),
            lineOpacity(0.85f)
        )
    }

    // Open downhill pistes: solid line in real difficulty color
    val pistesOpen = LineLayer(LAYER_PISTES_OPEN, SOURCE_RESORT).apply {
        setFilter(all(eq(get("edge_type"), literal("PISTE")), neq(get("status"), literal("CLOSED"))))
        setProperties(
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(3.5f),
            lineOpacity(0.95f),
            lineColor(difficultyColorExpression())
        )
    }

    // Closed downhill pistes: SAME difficulty color, dashed line
    val pistesClosed = LineLayer(LAYER_PISTES_CLOSED, SOURCE_RESORT).apply {
        setFilter(all(eq(get("edge_type"), literal("PISTE")), eq(get("status"), literal("CLOSED"))))
        setProperties(
            lineCap(Property.LINE_CAP_BUTT),
            lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(3.5f),
            lineOpacity(0.85f),
            lineColor(difficultyColorExpression()),
            lineDasharray(arrayOf(2.2f, 1.8f))
        )
    }

    // White halo casing beneath ski lifts for high contrast
    val liftsCasing = LineLayer(LAYER_LIFTS_CASING, SOURCE_RESORT).apply {
        setFilter(eq(get("edge_type"), literal("LIFT")))
        setProperties(
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(5.2f),
            lineColor("#FFFFFF"),
            lineOpacity(0.82f)
        )
    }

    // Open ski lifts: solid crisp dark slate line
    val liftsOpen = LineLayer(LAYER_LIFTS_OPEN, SOURCE_RESORT).apply {
        setFilter(all(eq(get("edge_type"), literal("LIFT")), neq(get("status"), literal("CLOSED"))))
        setProperties(
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(3.0f),
            lineColor("#1E293B")
        )
    }

    // Closed ski lifts: dashed line in matching lift color
    val liftsClosed = LineLayer(LAYER_LIFTS_CLOSED, SOURCE_RESORT).apply {
        setFilter(all(eq(get("edge_type"), literal("LIFT")), eq(get("status"), literal("CLOSED"))))
        setProperties(
            lineCap(Property.LINE_CAP_BUTT),
            lineJoin(Property.LINE_JOIN_MITER),
            lineWidth(3.2f),
            lineColor("#1E293B"),
            lineDasharray(arrayOf(2.2f, 1.8f))
        )
    }

    // Bold No-Entry signs overlaid cleanly along all CLOSED pistes and CLOSED lifts
    val closedNoEntryLayer = SymbolLayer(LAYER_CLOSED_NO_ENTRY, SOURCE_RESORT).apply {
        setFilter(
            all(
                eq(get("status"), literal("CLOSED")),
                any(
                    eq(get("edge_type"), literal("PISTE")),
                    eq(get("edge_type"), literal("LIFT"))
                )
            )
        )
        setProperties(
            symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
            symbolSpacing(95f),
            iconImage(IMAGE_NO_ENTRY),
            iconSize(0.50f),
            iconAllowOverlap(true),
            iconIgnorePlacement(true),
            iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT)
        )
    }

    // Alpine POIs (peaks, lift stations, mountain restaurants/chalets)
    val poiLayer = CircleLayer(LAYER_POIS, SOURCE_RESORT).apply {
        setFilter(
            any(
                eq(get("edge_type"), literal("PEAK")),
                eq(get("edge_type"), literal("STATION")),
                eq(get("edge_type"), literal("AMENITY"))
            )
        )
        setProperties(
            circleRadius(5.8f),
            circleStrokeWidth(2.0f),
            circleStrokeColor("#FFFFFF"),
            circleColor("#0F172A")
        )
    }

    // Inline piste name labels
    val pisteLabels = SymbolLayer(LAYER_PISTE_LABELS, SOURCE_RESORT).apply {
        setFilter(eq(get("edge_type"), literal("PISTE")))
        setProperties(
            symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
            textField(get("label")),
            textFont(arrayOf("Noto Sans Regular")),
            textSize(10.5f),
            textColor("#0F172A"),
            textHaloColor("#FFFFFF"),
            textHaloWidth(1.6f)
        )
    }

    // Inline lift name labels
    val liftLabels = SymbolLayer(LAYER_LIFT_LABELS, SOURCE_RESORT).apply {
        setFilter(eq(get("edge_type"), literal("LIFT")))
        setProperties(
            symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
            textField(get("label")),
            textFont(arrayOf("Noto Sans Regular")),
            textSize(10.8f),
            textColor("#1E3A8A"),
            textHaloColor("#FFFFFF"),
            textHaloWidth(1.6f)
        )
    }

    // Peak / station / chalet labels
    val poiLabels = SymbolLayer(LAYER_POI_LABELS, SOURCE_RESORT).apply {
        setFilter(
            any(
                eq(get("edge_type"), literal("PEAK")),
                eq(get("edge_type"), literal("STATION")),
                eq(get("edge_type"), literal("AMENITY"))
            )
        )
        setProperties(
            textField(get("label")),
            textFont(arrayOf("Noto Sans Regular")),
            textSize(10.5f),
            textAnchor(Property.TEXT_ANCHOR_TOP),
            textOffset(arrayOf(0f, 0.85f)),
            textColor("#1E293B"),
            textHaloColor("#FFFFFF"),
            textHaloWidth(1.6f)
        )
    }

    // Active route glow casing + cyan line
    val routeCasing = LineLayer(LAYER_ROUTE_CASING, SOURCE_ROUTE).apply {
        setProperties(
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(9.5f),
            lineColor("#0B1320"),
            lineOpacity(0.75f)
        )
    }

    val routeLayer = LineLayer(LAYER_ROUTE, SOURCE_ROUTE).apply {
        setProperties(
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(5.8f),
            lineColor("#00E5FF"),
            lineOpacity(0.98f)
        )
    }

    // Saved Home Base pin (gold circle + bold label)
    val homePin = CircleLayer(LAYER_HOME_PIN, SOURCE_HOME).apply {
        setProperties(
            circleRadius(9.0f),
            circleColor("#F59E0B"),
            circleStrokeWidth(3.0f),
            circleStrokeColor("#FFFFFF")
        )
    }

    val homeLabel = SymbolLayer(LAYER_HOME_LABEL, SOURCE_HOME).apply {
        setProperties(
            textField(get("label")),
            textFont(arrayOf("Noto Sans Regular")),
            textSize(11.5f),
            textAnchor(Property.TEXT_ANCHOR_BOTTOM),
            textOffset(arrayOf(0f, -1.0f)),
            textColor("#92400E"),
            textHaloColor("#FFFFFF"),
            textHaloWidth(2.0f)
        )
    }

    // Live GPS skier puck (hidden until hasGpsFix == true)
    val userHalo = CircleLayer(LAYER_USER_HALO, SOURCE_USER).apply {
        setProperties(
            visibility(Property.NONE),
            circleRadius(16f),
            circleColor("#2563EB"),
            circleOpacity(0.28f)
        )
    }

    val userLayer = CircleLayer(LAYER_USER, SOURCE_USER).apply {
        setProperties(
            visibility(Property.NONE),
            circleRadius(8f),
            circleColor("#2563EB"),
            circleStrokeWidth(2.8f),
            circleStrokeColor("#FFFFFF")
        )
    }

    // Live Webcam icon markers + labels
    val webcamLayer = SymbolLayer(LAYER_WEBCAMS, SOURCE_WEBCAMS).apply {
        setProperties(
            iconImage(IMAGE_WEBCAM),
            iconSize(0.58f),
            iconAllowOverlap(true),
            iconIgnorePlacement(true)
        )
    }

    val webcamLabels = SymbolLayer(LAYER_WEBCAM_LABELS, SOURCE_WEBCAMS).apply {
        setProperties(
            textField(get("label")),
            textFont(arrayOf("Noto Sans Regular")),
            textSize(10.5f),
            textAnchor(Property.TEXT_ANCHOR_TOP),
            textOffset(arrayOf(0f, 1.35f)),
            textColor("#0369A1"),
            textHaloColor("#FFFFFF"),
            textHaloWidth(1.8f)
        )
    }

    style.addLayer(pisteCasing)
    style.addLayer(pistesOpen)
    style.addLayer(pistesClosed)
    style.addLayer(liftsCasing)
    style.addLayer(liftsOpen)
    style.addLayer(liftsClosed)
    style.addLayer(poiLayer)
    style.addLayer(pisteLabels)
    style.addLayer(liftLabels)
    style.addLayer(poiLabels)
    style.addLayer(closedNoEntryLayer)
    style.addLayer(webcamLayer)
    style.addLayer(webcamLabels)
    style.addLayer(routeCasing)
    style.addLayer(routeLayer)
    style.addLayer(homePin)
    style.addLayer(homeLabel)
    style.addLayer(userHalo)
    style.addLayer(userLayer)
}

private fun applyLayerConfig(style: Style, cfg: MapLayerConfig) {
    style.getLayer(LAYER_TOPO)?.setProperties(
        visibility(if (cfg.showTopoBase) Property.VISIBLE else Property.NONE)
    )

    val allPistesFilter = if (cfg.hideClosed) {
        all(eq(get("edge_type"), literal("PISTE")), neq(get("status"), literal("CLOSED")))
    } else {
        eq(get("edge_type"), literal("PISTE"))
    }
    val openPistesFilter = if (cfg.showStatusColors) {
        all(eq(get("edge_type"), literal("PISTE")), neq(get("status"), literal("CLOSED")))
    } else {
        allPistesFilter
    }
    val closedPistesFilter = all(eq(get("edge_type"), literal("PISTE")), eq(get("status"), literal("CLOSED")))

    (style.getLayer(LAYER_PISTES_CASING) as? LineLayer)?.setFilter(allPistesFilter)
    (style.getLayer(LAYER_PISTES_OPEN) as? LineLayer)?.setFilter(openPistesFilter)
    (style.getLayer(LAYER_PISTES_CLOSED) as? LineLayer)?.apply {
        setFilter(closedPistesFilter)
        setProperties(
            visibility(if (cfg.showStatusColors && !cfg.hideClosed) Property.VISIBLE else Property.NONE)
        )
    }

    val allLiftsFilter = if (cfg.hideClosed) {
        all(eq(get("edge_type"), literal("LIFT")), neq(get("status"), literal("CLOSED")))
    } else {
        eq(get("edge_type"), literal("LIFT"))
    }
    val openLiftsFilter = if (cfg.showStatusColors) {
        all(eq(get("edge_type"), literal("LIFT")), neq(get("status"), literal("CLOSED")))
    } else {
        allLiftsFilter
    }
    val closedLiftsFilter = all(eq(get("edge_type"), literal("LIFT")), eq(get("status"), literal("CLOSED")))

    val liftsVis = if (cfg.showLifts) Property.VISIBLE else Property.NONE
    (style.getLayer(LAYER_LIFTS_CASING) as? LineLayer)?.apply {
        setFilter(allLiftsFilter)
        setProperties(visibility(liftsVis))
    }
    (style.getLayer(LAYER_LIFTS_OPEN) as? LineLayer)?.apply {
        setFilter(openLiftsFilter)
        setProperties(visibility(liftsVis))
    }
    (style.getLayer(LAYER_LIFTS_CLOSED) as? LineLayer)?.apply {
        setFilter(closedLiftsFilter)
        setProperties(
            visibility(if (cfg.showLifts && cfg.showStatusColors && !cfg.hideClosed) Property.VISIBLE else Property.NONE)
        )
    }

    // No-Entry sign overlay on closed pistes (and closed lifts when lifts are shown)
    val closedSignFilter = if (cfg.showLifts) {
        all(
            eq(get("status"), literal("CLOSED")),
            any(eq(get("edge_type"), literal("PISTE")), eq(get("edge_type"), literal("LIFT")))
        )
    } else {
        all(eq(get("status"), literal("CLOSED")), eq(get("edge_type"), literal("PISTE")))
    }
    (style.getLayer(LAYER_CLOSED_NO_ENTRY) as? SymbolLayer)?.apply {
        setFilter(closedSignFilter)
        setProperties(
            visibility(if (cfg.showStatusColors && !cfg.hideClosed) Property.VISIBLE else Property.NONE)
        )
    }

    // POIs: lift stations also reflect open/closed status cleanly
    (style.getLayer(LAYER_POIS) as? CircleLayer)?.apply {
        setProperties(
            visibility(if (cfg.showPois) Property.VISIBLE else Property.NONE),
            circleColor(
                if (cfg.showStatusColors) {
                    switchCase(
                        all(eq(get("edge_type"), literal("STATION")), eq(get("status"), literal("OPEN"))),
                        literal("#16A34A"),
                        all(eq(get("edge_type"), literal("STATION")), eq(get("status"), literal("CLOSED"))),
                        literal("#DC2626"),
                        all(eq(get("edge_type"), literal("STATION")), eq(get("status"), literal("FORECAST"))),
                        literal("#F59E0B"),
                        eq(get("edge_type"), literal("PEAK")),
                        literal("#7C3AED"),
                        eq(get("edge_type"), literal("AMENITY")),
                        literal("#EA580C"),
                        literal("#0F172A")
                    )
                } else {
                    match(
                        get("edge_type"),
                        literal("#F59E0B"),
                        stop("PEAK", "#7C3AED"),
                        stop("STATION", "#0F172A"),
                        stop("AMENITY", "#EA580C")
                    )
                }
            )
        )
    }

    style.getLayer(LAYER_PISTE_LABELS)?.apply {
        (this as? SymbolLayer)?.setFilter(allPistesFilter)
        setProperties(visibility(if (cfg.showLabels) Property.VISIBLE else Property.NONE))
    }
    style.getLayer(LAYER_LIFT_LABELS)?.apply {
        (this as? SymbolLayer)?.setFilter(allLiftsFilter)
        setProperties(visibility(if (cfg.showLabels && cfg.showLifts) Property.VISIBLE else Property.NONE))
    }
    style.getLayer(LAYER_POI_LABELS)?.setProperties(
        visibility(if (cfg.showLabels && cfg.showPois) Property.VISIBLE else Property.NONE)
    )
    style.getLayer(LAYER_WEBCAMS)?.setProperties(
        visibility(if (cfg.showWebcams) Property.VISIBLE else Property.NONE)
    )
    style.getLayer(LAYER_WEBCAM_LABELS)?.setProperties(
        visibility(if (cfg.showWebcams && cfg.showLabels) Property.VISIBLE else Property.NONE)
    )
}

@Composable
private fun QuickSearchBar(onClick: () -> Unit) {
    Surface(
        color = Color(0xEC0B1320),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = GlacierCyan)
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Search pistes, lifts, peaks, chalets...",
                color = Color(0xFFCBD5E1),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun QuickMapFilterChips(
    layerConfig: MapLayerConfig,
    onToggleLabels: () -> Unit,
    onToggleStatus: () -> Unit,
    onToggleWebcams: () -> Unit,
    onTogglePois: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = layerConfig.showLabels,
            onClick = onToggleLabels,
            label = { Text("Names") }
        )
        FilterChip(
            selected = layerConfig.showStatusColors,
            onClick = onToggleStatus,
            label = { Text("Status") }
        )
        FilterChip(
            selected = layerConfig.showWebcams,
            onClick = onToggleWebcams,
            label = { Text("Webcams") }
        )
        FilterChip(
            selected = layerConfig.showPois,
            onClick = onTogglePois,
            label = { Text("POIs") }
        )
    }
}

@Composable
private fun NavigationCueBanner(
    instruction: String,
    nextInstruction: String?,
    stepIndex: Int,
    totalSteps: Int,
    etaMinutes: Int,
    totalDistanceKm: Double,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClear: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xF20B1320)),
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
                    if (!nextInstruction.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Next: $nextInstruction",
                            color = Color(0xFF94A3B8),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
private fun FeatureInspectorSheet(
    feature: InspectedFeature,
    hasGpsFix: Boolean,
    isHome: Boolean,
    onNavigateHere: (useGpsStart: Boolean) -> Unit,
    onSetAsStart: () -> Unit,
    onSetAsHome: () -> Unit
) {
    val badgeColor = when (feature.difficulty?.lowercase()) {
        "novice" -> PisteGreen
        "easy" -> PisteBlue
        "intermediate" -> PisteRed
        "advanced", "expert" -> PisteBlack
        else -> if (feature.edgeType == "LIFT") Color(0xFF334155) else Color(0xFF7C3AED)
    }
    val statusBg = when (feature.status) {
        FacilityLiveStatus.OPEN -> Color(0xFF15803D)
        FacilityLiveStatus.FORECAST -> Color(0xFFD97706)
        FacilityLiveStatus.CLOSED -> Color(0xFFB91C1C)
    }
    val minsToClose = remember(feature.closeTime, feature.status) {
        if (feature.status == FacilityLiveStatus.OPEN) {
            ResortStatusRepository.minutesUntilClose(feature.closeTime)
        } else {
            null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column {
            Text(
                text = feature.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = badgeColor, shape = RoundedCornerShape(6.dp)) {
                    val tag = feature.difficulty?.uppercase()
                        ?: feature.liftType?.replace("_", " ")?.uppercase()
                        ?: feature.poiType?.replace("_", " ")?.uppercase()
                        ?: feature.edgeType
                    Text(
                        text = tag,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (feature.edgeType in listOf("PISTE", "LIFT", "STATION")) {
                    Surface(color = statusBg, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = feature.status.name,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (isHome) {
                    Surface(color = Color(0xFFD97706), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "HOME BASE",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        if (feature.edgeType in listOf("PISTE", "LIFT", "STATION")) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AccessTime, contentDescription = null, tint = GlacierCyan, modifier = Modifier.size(16.dp))
                Text(
                    text = "Hours: ${feature.openingHours}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (minsToClose != null && minsToClose <= 60) {
                    Surface(color = Color(0xFFD97706), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "Closes in ${minsToClose}m",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        val detailParts = buildList {
            if (feature.lengthM > 10.0) add("Length: ${feature.lengthM.roundToInt()}m")
            feature.eleM?.let { add("Elev: ${it.roundToInt()}m") }
            if (feature.queueMinutes != null) add("Wait: ${feature.queueMinutes} min")
        }
        if (detailParts.isNotEmpty()) {
            Text(
                text = detailParts.joinToString("  •  "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (feature.note.isNotBlank()) {
            Text(
                text = feature.note,
                style = MaterialTheme.typography.bodySmall,
                color = GlacierCyan
            )
        }

        HorizontalDivider()

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = { onNavigateHere(hasGpsFix) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Navigation, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Navigate Here", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onSetAsStart,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Flag, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Set as Start")
            }
        }

        OutlinedButton(
            onClick = onSetAsHome,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            Icon(Icons.Default.Home, contentDescription = null, tint = Color(0xFFF59E0B))
            Spacer(Modifier.width(6.dp))
            Text(if (isHome) "Saved as Home Base" else "Set as Home (Return Home Target)")
        }
    }
}

@Composable
private fun MapLayersFilterSheet(
    config: MapLayerConfig,
    homeLocation: HomeLocation?,
    onUpdate: ((MapLayerConfig) -> MapLayerConfig) -> Unit,
    onChangeHome: () -> Unit,
    onClearHome: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Map Layers & Filters", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        LayerToggleRow("Piste & Lift Names", config.showLabels) { checked ->
            onUpdate { it.copy(showLabels = checked) }
        }
        LayerToggleRow("Closed Status (Dashed + No-Entry)", config.showStatusColors) { checked ->
            onUpdate { it.copy(showStatusColors = checked) }
        }
        LayerToggleRow("Hide Closed Runs & Lifts", config.hideClosed) { checked ->
            onUpdate { it.copy(hideClosed = checked) }
        }
        LayerToggleRow("Show Ski Lifts", config.showLifts) { checked ->
            onUpdate { it.copy(showLifts = checked) }
        }
        LayerToggleRow("Show Live Webcams", config.showWebcams) { checked ->
            onUpdate { it.copy(showWebcams = checked) }
        }
        LayerToggleRow("Show Peaks, Stations & Chalets", config.showPois) { checked ->
            onUpdate { it.copy(showPois = checked) }
        }
        LayerToggleRow("Alpine Topo Contours (Online)", config.showTopoBase) { checked ->
            onUpdate { it.copy(showTopoBase = checked) }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Home Base", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = homeLocation?.name ?: "Not set (tap Return Home or any lift/POI)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onChangeHome) { Text(if (homeLocation != null) "Change" else "Set") }
            if (homeLocation != null) {
                TextButton(onClick = onClearHome) { Text("Clear", color = Color(0xFFEF4444)) }
            }
        }
    }
}

@Composable
private fun LayerToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ResortSearchSheet(
    title: String,
    features: List<SearchableFeature>,
    onPick: (SearchableFeature) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(features, query, typeFilter) {
        features.filter { item ->
            val typeOk = typeFilter == "ALL" || item.edgeType == typeFilter
            val queryOk = query.isBlank() || item.name.contains(query.trim(), ignoreCase = true)
            typeOk && queryOk
        }.take(60)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search piste, lift, peak, chalet...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ALL", "LIFT", "PISTE", "STATION", "PEAK", "AMENITY").forEach { t ->
                FilterChip(
                    selected = typeFilter == t,
                    onClick = { typeFilter = t },
                    label = { Text(t) }
                )
            }
        }
        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
            items(filtered, key = { "${it.edgeType}_${it.name}_${it.lat}" }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(item) }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${item.edgeType} • ${item.subType}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = item.eleM?.let { "${it.roundToInt()}m" }
                            ?: if (item.lengthM > 10) "${item.lengthM.roundToInt()}m" else "",
                        color = GlacierCyan,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SkiPatrolSosDialog(
    sos: SosLocationInfo,
    onCallNumber: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = Color(0xFFEF4444))
                Spacer(Modifier.width(8.dp))
                Text("Emergency Ski Patrol", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Share these offline coordinates with rescue:", style = MaterialTheme.typography.bodySmall)
                if (sos.hasGpsFix) {
                    Text(
                        text = "GPS: ${String.format("%.5f", sos.lat)}, ${String.format("%.5f", sos.lon)}",
                        fontWeight = FontWeight.Bold,
                        color = GlacierCyan
                    )
                    Text("Altitude: ${sos.elevationM.roundToInt()} m", fontWeight = FontWeight.SemiBold)
                    Text("Nearest: ${sos.nearestReference} (~${sos.distanceToReferenceM}m)")
                } else {
                    Text("Waiting for GPS lock...", fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                }
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { onCallNumber("+33479000180") },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Val Thorens Secours (+33 4 79 00 01 80)")
                }
                OutlinedButton(
                    onClick = { onCallNumber("112") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Call 112 (European Emergency)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun TelemetryHudCard(
    tracking: LiveTrackingState,
    homeLocation: HomeLocation?,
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
                    text = when {
                        homeLocation != null -> "Home: ${homeLocation.name}"
                        tracking.barometerActive -> "Barometer + GPS"
                        else -> "Tap any piste or lift to inspect"
                    },
                    color = Color(0xFF94A3B8),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricCell("SPEED", "${tracking.speedKmh.roundToInt()}", "km/h")
                MetricCell(
                    "ELEVATION",
                    if (tracking.hasGpsFix) "${tracking.elevationM.roundToInt()}" else "--",
                    "m"
                )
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
