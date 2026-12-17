package com.skier.app.wear.sync

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Distinct glove-perceptible haptic cues for Wear OS navigation turns, arrivals, and taps.
 */
object WatchHaptics {

    fun buzzJunctionAlert(context: Context) {
        val vibrator = resolveVibrator(context) ?: return
        // Distinct double-pulse pattern perceptible through ski jacket cuff & gloves
        val timings = longArrayOf(0L, 140L, 90L, 220L)
        val amplitudes = intArrayOf(0, 220, 0, 255)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    fun buzzArrivalAlert(context: Context) {
        val vibrator = resolveVibrator(context) ?: return
        // Celebratory triple-pulse when arriving at target lift/peak
        val timings = longArrayOf(0L, 100L, 70L, 100L, 70L, 280L)
        val amplitudes = intArrayOf(0, 200, 0, 220, 0, 255)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    fun buzzButtonClick(context: Context) {
        val vibrator = resolveVibrator(context) ?: return
        vibrator.vibrate(VibrationEffect.createOneShot(45L, 180))
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
