package com.skier.app.tracking

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.skier.app.MainActivity
import com.skier.app.data.db.ActivitySegmentEntity
import com.skier.app.data.db.SkiDao
import com.skier.app.data.db.SkiDatabase
import com.skier.app.data.db.SkiSessionEntity
import com.skier.app.data.db.TrackPointEntity
import com.skier.app.wear.WearSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Foreground ski tracking engine combining FusedLocationProviderClient + barometer altitude
 * filtering + rolling 12s IDLE/LIFT/RUN classifier + Room SQLite persistence + Wear OS sync.
 */
class TrackingService : LifecycleService(), SensorEventListener {

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var sensorManager: SensorManager
    private lateinit var skiDao: SkiDao
    private lateinit var wearSyncManager: WearSyncManager

    private val altitudeFilter = BarometerAltitudeFilter()
    private val activityClassifier = ActivityStateClassifier(windowMs = 12_000L)

    private var pressureSensor: Sensor? = null
    private var activeSession: SkiSessionEntity? = null
    private var activeSegment: ActivitySegmentEntity? = null
    private var lastLocation: Location? = null
    private var lastAltitudeM: Double? = null
    private var isPaused: Boolean = false
    private var sessionStartMs: Long = 0L

    private var wearTickerJob: Job? = null
    private var lastNotificationUpdateMs: Long = 0L

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            if (isPaused) return
            handleNewLocation(loc)
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        skiDao = SkiDatabase.getInstance(this).skiDao()
        wearSyncManager = WearSyncManager(this)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> startTrackingSession()
            ACTION_PAUSE -> pauseTracking()
            ACTION_RESUME -> resumeTracking()
            ACTION_STOP -> stopTrackingSession()
        }
        return START_STICKY
    }

    private fun startTrackingSession() {
        if (activeSession != null && !isPaused) return

        startForeground(NOTIFICATION_ID, buildNotification("Starting ski tracking..."))
        altitudeFilter.reset()
        activityClassifier.reset()
        lastLocation = null
        lastAltitudeM = null
        isPaused = false
        sessionStartMs = System.currentTimeMillis()

        lifecycleScope.launch(Dispatchers.IO) {
            val newSession = SkiSessionEntity(
                startedAtMs = sessionStartMs,
                status = "ACTIVE"
            )
            val id = skiDao.insertSession(newSession)
            activeSession = newSession.copy(id = id)

            TrackingStateStore.update {
                it.copy(
                    sessionId = id,
                    isTracking = true,
                    isPaused = false,
                    activityState = SkiActivityState.IDLE,
                    speedKmh = 0f,
                    maxSpeedKmh = 0f,
                    verticalDropM = 0.0,
                    distanceM = 0.0,
                    runCount = 0,
                    liftCount = 0,
                    elapsedSeconds = 0L,
                    barometerActive = pressureSensor != null
                )
            }
        }

        registerBarometer()
        startLocationUpdates()
        startWearSyncLoop()
    }

    private fun pauseTracking() {
        if (activeSession == null || isPaused) return
        isPaused = true
        TrackingStateStore.update { it.copy(isPaused = true, speedKmh = 0f) }
        updateNotification("Paused • ${TrackingStateStore.state.value.verticalDropM.toInt()}m vert")
        lifecycleScope.launch(Dispatchers.IO) {
            activeSession?.let { s ->
                val updated = s.copy(status = "PAUSED")
                activeSession = updated
                skiDao.updateSession(updated)
            }
            wearSyncManager.pushTelemetry(TrackingStateStore.state.value)
        }
    }

    private fun resumeTracking() {
        if (activeSession == null || !isPaused) return
        isPaused = false
        lastLocation = null // avoid teleport jump after pause
        TrackingStateStore.update { it.copy(isPaused = false) }
        updateNotification("Resumed tracking")
        lifecycleScope.launch(Dispatchers.IO) {
            activeSession?.let { s ->
                val updated = s.copy(status = "ACTIVE")
                activeSession = updated
                skiDao.updateSession(updated)
            }
            wearSyncManager.pushTelemetry(TrackingStateStore.state.value)
        }
    }

    private fun stopTrackingSession() {
        wearTickerJob?.cancel()
        stopLocationUpdates()
        unregisterBarometer()

        val finishedSession = activeSession
        val finishedSegment = activeSegment
        val now = System.currentTimeMillis()

        activeSession = null
        activeSegment = null
        isPaused = false

        lifecycleScope.launch(Dispatchers.IO) {
            finishedSegment?.let { seg ->
                skiDao.updateSegment(seg.copy(endedAtMs = now))
            }
            finishedSession?.let { s ->
                skiDao.updateSession(s.copy(endedAtMs = now, status = "COMPLETED"))
            }
            TrackingStateStore.update {
                it.copy(
                    isTracking = false,
                    isPaused = false,
                    speedKmh = 0f,
                    activityState = SkiActivityState.IDLE
                )
            }
            wearSyncManager.pushTelemetry(TrackingStateStore.state.value)
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun handleNewLocation(loc: Location) {
        val now = loc.time.takeIf { it > 0L } ?: System.currentTimeMillis()
        val vertAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && loc.hasVerticalAccuracy()) {
            loc.verticalAccuracyMeters
        } else {
            null
        }

        val fusedAlt = altitudeFilter.onGpsAltitude(loc.altitude, vertAcc)
        val speedMps = if (loc.hasSpeed()) loc.speed.coerceAtLeast(0f) else 0f
        val speedKmh = speedMps * 3.6f

        val prevLoc = lastLocation
        val stepDistM = if (prevLoc != null) {
            val d = prevLoc.distanceTo(loc).toDouble()
            if (d in 0.5..150.0) d else 0.0
        } else {
            0.0
        }

        val prevAlt = lastAltitudeM
        val altStepM = if (prevAlt != null) fusedAlt - prevAlt else 0.0
        val newState = activityClassifier.update(now, fusedAlt, speedMps)

        lastLocation = loc
        lastAltitudeM = fusedAlt

        val session = activeSession ?: return

        lifecycleScope.launch(Dispatchers.IO) {
            // Persist raw point
            skiDao.insertTrackPoint(
                TrackPointEntity(
                    sessionId = session.id,
                    timestampMs = now,
                    lat = loc.latitude,
                    lon = loc.longitude,
                    gpsAltitudeM = loc.altitude,
                    fusedAltitudeM = fusedAlt,
                    pressureHpa = altitudeFilter.latestPressureHpa,
                    speedMps = speedMps,
                    accuracyM = loc.accuracy,
                    activityState = newState.name
                )
            )

            // Vertical drop accrues during RUN descents (or significant downhill motion)
            val verticalDropAdd = if (newState == SkiActivityState.RUN && altStepM < -0.2) {
                -altStepM
            } else {
                0.0
            }

            // Manage segment transitions (RUN / LIFT / IDLE)
            var runIncrement = 0
            var liftIncrement = 0
            val curSeg = activeSegment

            if (curSeg == null || curSeg.segmentType != newState.name) {
                curSeg?.let { closing ->
                    skiDao.updateSegment(closing.copy(endedAtMs = now))
                }
                val started = ActivitySegmentEntity(
                    sessionId = session.id,
                    segmentType = newState.name,
                    startedAtMs = now,
                    startElevationM = fusedAlt,
                    endElevationM = fusedAlt
                )
                val segId = skiDao.insertSegment(started)
                activeSegment = started.copy(id = segId)

                if (newState == SkiActivityState.RUN) runIncrement = 1
                if (newState == SkiActivityState.LIFT) liftIncrement = 1
            } else {
                val updatedSeg = curSeg.copy(
                    endElevationM = fusedAlt,
                    verticalDeltaM = fusedAlt - curSeg.startElevationM,
                    distanceM = curSeg.distanceM + stepDistM,
                    maxSpeedKmh = max(curSeg.maxSpeedKmh, speedKmh)
                )
                activeSegment = updatedSeg
                skiDao.updateSegment(updatedSeg)
            }

            // Update session summary in Room
            val updatedSession = session.copy(
                totalVerticalDropM = session.totalVerticalDropM + verticalDropAdd,
                totalDistanceM = session.totalDistanceM + stepDistM,
                maxSpeedKmh = max(session.maxSpeedKmh, speedKmh),
                runCount = session.runCount + runIncrement,
                liftCount = session.liftCount + liftIncrement
            )
            activeSession = updatedSession
            skiDao.updateSession(updatedSession)

            TrackingStateStore.update {
                it.copy(
                    activityState = newState,
                    speedKmh = speedKmh,
                    maxSpeedKmh = updatedSession.maxSpeedKmh,
                    elevationM = fusedAlt,
                    verticalDropM = updatedSession.totalVerticalDropM,
                    distanceM = updatedSession.totalDistanceM,
                    runCount = updatedSession.runCount,
                    liftCount = updatedSession.liftCount,
                    lat = loc.latitude,
                    lon = loc.longitude,
                    hasGpsFix = true,
                    barometerActive = altitudeFilter.hasBarometerReading,
                    elapsedSeconds = (now - sessionStartMs).coerceAtLeast(0L) / 1000L
                )
            }

            if (now - lastNotificationUpdateMs >= 3_000L) {
                lastNotificationUpdateMs = now
                updateNotification(
                    "${newState.name} • ${speedKmh.toInt()} km/h • " +
                        "${fusedAlt.toInt()}m • ${updatedSession.totalVerticalDropM.toInt()}m vert"
                )
            }
        }
    }

    private fun startLocationUpdates() {
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine) return

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
            .setMinUpdateIntervalMillis(1_000L)
            .setMinUpdateDistanceMeters(1.5f)
            .build()

        fusedLocationClient.requestLocationUpdates(
            request,
            locationCallback,
            Looper.getMainLooper()
        )
    }

    private fun stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
    }

    private fun registerBarometer() {
        pressureSensor?.let { sensor ->
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    private fun unregisterBarometer() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_PRESSURE && event.values.isNotEmpty()) {
            altitudeFilter.onPressureSample(event.values[0])
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun startWearSyncLoop() {
        wearTickerJob?.cancel()
        wearTickerJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                if (activeSession != null && !isPaused) {
                    val elapsed = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L) / 1000L
                    TrackingStateStore.update { it.copy(elapsedSeconds = elapsed) }
                }
                wearSyncManager.pushTelemetry(TrackingStateStore.state.value)
                delay(1_500L)
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Ski Tracking",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active GPS & barometer ski tracking telemetry"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SkiER • Val Thorens")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .build()
    }

    private fun updateNotification(contentText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    override fun onDestroy() {
        wearTickerJob?.cancel()
        stopLocationUpdates()
        unregisterBarometer()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.skier.app.action.START"
        const val ACTION_PAUSE = "com.skier.app.action.PAUSE"
        const val ACTION_RESUME = "com.skier.app.action.RESUME"
        const val ACTION_STOP = "com.skier.app.action.STOP"

        private const val CHANNEL_ID = "skier_tracking_channel"
        private const val NOTIFICATION_ID = 4041

        fun sendCommand(context: Context, action: String) {
            val intent = Intent(context, TrackingService::class.java).setAction(action)
            if (action == ACTION_START) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
