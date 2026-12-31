package org.telegram.ui.liquidglass

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Tactile vibration / haptic feedback controller for LOTM's Floating Liquid Glass Bottom Dock.
 *
 * Uses [VibrationAttributes.USAGE_TOUCH] on Android 13+ (API 33+) and [AudioAttributes] on
 * Android 8–12 (API 26–32) so OEM haptic suppressors (Samsung, Xiaomi, Pixel) do not swallow
 * wall-impact vibrations. Pure calculation methods have zero Android framework dependencies so
 * they can be verified directly by JVM unit tests.
 */
object LiquidGlassHaptics {

    @JvmStatic
    fun computeWallImpactDurationMs(impactNorm: Float): Long =
        (30f + 26f * impactNorm.coerceIn(0f, 1f)).toLong().coerceIn(30L, 56L)

    @JvmStatic
    fun computeWallImpactAmplitude(impactNorm: Float): Int =
        (185f + 70f * impactNorm.coerceIn(0f, 1f)).toInt().coerceIn(185, 255)

    @JvmStatic
    fun computeTabTickDurationMs(): Long = 16L

    @JvmStatic
    fun computeTabTickAmplitude(): Int = 165

    private fun resolveVibrator(context: Context?): Vibrator? {
        val appCtx = context?.applicationContext ?: context
        if (appCtx != null) {
            val sysVib = runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    appCtx.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vibrator != null && vibrator.hasVibrator()) vibrator else null
            }.getOrNull()
            if (sysVib != null) return sysVib
        }
        return runCatching {
            val fallback = org.telegram.messenger.AndroidUtilities.getVibrator()
            if (fallback != null && fallback.hasVibrator()) fallback else null
        }.getOrNull()
    }

    private fun vibrateTouch(vibrator: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_TOUCH)
                .build()
            vibrator.vibrate(effect, attrs)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            val attrs = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attrs)
        }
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
                val effect = if (vibrator.hasAmplitudeControl()) {
                    val secondDur = (dur * 0.55f).toLong().coerceAtLeast(14L)
                    val secondAmp = (amp * 0.65f).toInt().coerceIn(95, 220)
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, dur, 14L, secondDur),
                        intArrayOf(0, amp, 0, secondAmp),
                        -1
                    )
                } else {
                    VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrateTouch(vibrator, effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(dur)
            }
            true
        }.getOrDefault(false)
        if (!fired) {
            runCatching {
                view?.performHapticFeedback(
                    HapticFeedbackConstants.LONG_PRESS,
                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING or HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                )
            }
        }
    }

    @JvmStatic
    fun performDockTabTick(context: Context?, view: View?) {
        if (!LiquidGlassPreferences.dockHapticsEnabled) return
        val fired = runCatching {
            val vibrator = resolveVibrator(context) ?: return@runCatching false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val safeAmp = if (vibrator.hasAmplitudeControl()) computeTabTickAmplitude() else VibrationEffect.DEFAULT_AMPLITUDE
                vibrateTouch(vibrator, VibrationEffect.createOneShot(computeTabTickDurationMs(), safeAmp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(computeTabTickDurationMs())
            }
            true
        }.getOrDefault(false)
        if (!fired) {
            runCatching {
                view?.performHapticFeedback(
                    HapticFeedbackConstants.CLOCK_TICK,
                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING or HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                )
            }
        }
    }

    @JvmStatic
    fun performDockLongPress(context: Context?, view: View?) {
        if (!LiquidGlassPreferences.dockHapticsEnabled) return
        val fired = runCatching {
            val vibrator = resolveVibrator(context) ?: return@runCatching false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val safeAmp = if (vibrator.hasAmplitudeControl()) 225 else VibrationEffect.DEFAULT_AMPLITUDE
                vibrateTouch(vibrator, VibrationEffect.createOneShot(32L, safeAmp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(32L)
            }
            true
        }.getOrDefault(false)
        if (!fired) {
            runCatching {
                view?.performHapticFeedback(
                    HapticFeedbackConstants.LONG_PRESS,
                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING or HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                )
            }
        }
    }
}
