package com.example.engine.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.engine.racing.RaceFeedbackEvent

/**
 * Tactile haptics feedback engine mapping discrete TideForge Racing events
 * (gate clears, landings, collisions, hot-swap blasts, capsizes, countdown, and finish)
 * to crisp, non-fatiguing vibration pulses with safe API-level fallbacks.
 */
class RacingHapticsEngine(context: Context) {

    @Volatile
    private var enabled = true

    private var lastPulseMs = 0L

    private val vibrator: Vibrator? = runCatching {
        val appCtx = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
    }

    fun onFeedbackEvent(event: RaceFeedbackEvent) {
        if (!enabled) return
        val vib = vibrator ?: return
        if (!runCatching { vib.hasVibrator() }.getOrDefault(false)) return

        val now = System.currentTimeMillis()
        // Prevent rapid double-triggers within 45 ms so vibration stays crisp
        if (now - lastPulseMs < 45L && event !is RaceFeedbackEvent.RaceFinished && event !is RaceFeedbackEvent.RaceGo) {
            return
        }
        lastPulseMs = now

        when (event) {
            is RaceFeedbackEvent.CountdownTick -> pulse(vib, 18L, 95)
            is RaceFeedbackEvent.RaceGo -> pulse(vib, 60L, 210)
            is RaceFeedbackEvent.GateCleared -> pulse(vib, 22L, 120)
            is RaceFeedbackEvent.HotSwapBlast -> pulse(vib, 55L, 200)
            is RaceFeedbackEvent.LandingImpact -> {
                val k = event.intensity.coerceIn(0.2f, 1f)
                pulse(vib, (22L + (k * 36f).toLong()), (110 + (k * 125f).toInt()).coerceIn(60, 245))
            }
            is RaceFeedbackEvent.CollisionBump -> {
                val k = event.intensity.coerceIn(0.2f, 1f)
                pulse(vib, (20L + (k * 30f).toLong()), (115 + (k * 120f).toInt()).coerceIn(60, 240))
            }
            is RaceFeedbackEvent.BoostIgnite -> pulse(vib, 28L, 145)
            is RaceFeedbackEvent.CapsizeTriggered -> pulse(vib, 85L, 235)
            is RaceFeedbackEvent.UprightRecovered -> pulse(vib, 32L, 140)
            is RaceFeedbackEvent.LapCompleted -> pulse(vib, 42L, 165)
            is RaceFeedbackEvent.RaceFinished -> pulse(vib, 95L, 220)
        }
    }

    @Suppress("DEPRECATION")
    private fun pulse(vib: Vibrator, durationMs: Long, amplitude: Int) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (vib.hasAmplitudeControl()) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amp))
            } else {
                vib.vibrate(durationMs)
            }
        }
    }
}
