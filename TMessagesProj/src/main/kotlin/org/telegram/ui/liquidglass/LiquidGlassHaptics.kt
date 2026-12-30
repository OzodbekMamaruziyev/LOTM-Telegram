package org.telegram.ui.liquidglass

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Tactile vibration / haptic feedback controller for LOTM's Floating Liquid Glass Bottom Dock.
 *
 * Pure calculation methods have zero Android framework dependencies so they can be verified directly
 * by JVM unit tests. All hardware vibrator calls are wrapped in `runCatching` and gated by
 * [LiquidGlassPreferences.dockHapticsEnabled].
 */
object LiquidGlassHaptics {

    @JvmStatic
    fun computeWallImpactDurationMs(impactNorm: Float): Long =
        (14f + 16f * impactNorm.coerceIn(0f, 1f)).toLong().coerceIn(14L, 30L)

    @JvmStatic
    fun computeWallImpactAmplitude(impactNorm: Float): Int =
        (115f + 130f * impactNorm.coerceIn(0f, 1f)).toInt().coerceIn(115, 245)

    @JvmStatic
    fun computeTabTickDurationMs(): Long = 10L

    @JvmStatic
    fun computeTabTickAmplitude(): Int = 95

    private fun resolveVibrator(context: Context?): Vibrator? {
        if (context == null) return null
        return runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator != null && vibrator.hasVibrator()) vibrator else null
        }.getOrNull()
    }

    @JvmStatic
    fun performDockWallImpact(context: Context?, view: View?, impactNorm: Float) {
        if (!LiquidGlassPreferences.dockHapticsEnabled) return
        val clamped = impactNorm.coerceIn(0f, 1f)
        val dur = computeWallImpactDurationMs(clamped)
        val amp = computeWallImpactAmplitude(clamped)
        val fired = runCatching {
            val vibrator = resolveVibrator(context) ?: return@runCatching false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val safeAmp = if (vibrator.hasAmplitudeControl()) amp else VibrationEffect.DEFAULT_AMPLITUDE
                vibrator.vibrate(VibrationEffect.createOneShot(dur, safeAmp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(dur)
            }
            true
        }.getOrDefault(false)
        if (!fired) {
            runCatching {
                view?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        }
    }

    @JvmStatic
    fun performDockTabTick(context: Context?, view: View?) {
        if (!LiquidGlassPreferences.dockHapticsEnabled) return
        val fired = runCatching {
            val vibrator = resolveVibrator(context) ?: return@runCatching false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val safeAmp = if (vibrator.hasAmplitudeControl()) computeTabTickAmplitude() else VibrationEffect.DEFAULT_AMPLITUDE
                vibrator.vibrate(VibrationEffect.createOneShot(computeTabTickDurationMs(), safeAmp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(computeTabTickDurationMs())
            }
            true
        }.getOrDefault(false)
        if (!fired) {
            runCatching {
                view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    @JvmStatic
    fun performDockLongPress(context: Context?, view: View?) {
        if (!LiquidGlassPreferences.dockHapticsEnabled) return
        val fired = runCatching {
            val vibrator = resolveVibrator(context) ?: return@runCatching false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val safeAmp = if (vibrator.hasAmplitudeControl()) 190 else VibrationEffect.DEFAULT_AMPLITUDE
                vibrator.vibrate(VibrationEffect.createOneShot(22L, safeAmp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(22L)
            }
            true
        }.getOrDefault(false)
        if (!fired) {
            runCatching {
                view?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        }
    }
}
