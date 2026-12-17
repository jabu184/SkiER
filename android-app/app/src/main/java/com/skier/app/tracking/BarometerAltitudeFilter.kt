package com.skier.app.tracking

import android.hardware.SensorManager

/**
 * Smooths vertical altitude using the device barometer (Sensor.TYPE_PRESSURE) calibrated
 * to GPS altitude, with graceful fallback to filtered GPS altitude when no barometer exists.
 */
class BarometerAltitudeFilter(
    private val baroEmaAlpha: Double = 0.25,
    private val gpsEmaAlpha: Double = 0.20,
    private val driftCorrectionAlpha: Double = 0.02
) {
    private var calibratedOffsetM: Double? = null
    private var smoothedBaroRawM: Double? = null
    private var smoothedGpsM: Double? = null
    private var lastPressureHpa: Float? = null

    val hasBarometerReading: Boolean
        get() = smoothedBaroRawM != null

    val latestPressureHpa: Float?
        get() = lastPressureHpa

    fun onPressureSample(pressureHpa: Float) {
        if (pressureHpa <= 300f || pressureHpa >= 1200f) return
        lastPressureHpa = pressureHpa
        val rawBaroAlt = SensorManager.getAltitude(
            SensorManager.PRESSURE_STANDARD_ATMOSPHERE,
            pressureHpa
        ).toDouble()

        smoothedBaroRawM = smoothedBaroRawM?.let { prev ->
            prev + baroEmaAlpha * (rawBaroAlt - prev)
        } ?: rawBaroAlt
    }

    /**
     * Fuses a new GPS altitude fix with the barometer (if available) and returns the best
     * smooth altitude estimate in meters.
     */
    fun onGpsAltitude(gpsAltitudeM: Double, verticalAccuracyM: Float? = null): Double {
        smoothedGpsM = smoothedGpsM?.let { prev ->
            prev + gpsEmaAlpha * (gpsAltitudeM - prev)
        } ?: gpsAltitudeM

        val baroRaw = smoothedBaroRawM
        if (baroRaw == null) {
            return smoothedGpsM ?: gpsAltitudeM
        }

        val currentOffset = calibratedOffsetM
        val isReliableGps = verticalAccuracyM == null || verticalAccuracyM <= 20f

        if (currentOffset == null) {
            calibratedOffsetM = gpsAltitudeM - baroRaw
        } else if (isReliableGps) {
            // Gently track ambient weather pressure drift over long ski days
            val targetOffset = gpsAltitudeM - baroRaw
            calibratedOffsetM = currentOffset + driftCorrectionAlpha * (targetOffset - currentOffset)
        }

        return baroRaw + (calibratedOffsetM ?: 0.0)
    }

    fun currentAltitudeM(): Double? {
        val baroRaw = smoothedBaroRawM
        val offset = calibratedOffsetM
        return if (baroRaw != null && offset != null) {
            baroRaw + offset
        } else {
            smoothedGpsM
        }
    }

    fun reset() {
        calibratedOffsetM = null
        smoothedBaroRawM = null
        smoothedGpsM = null
        lastPressureHpa = null
    }
}
