package org.telegram.ui.liquidglass

import android.view.View
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Centralized volume-preserving Jelly (squash-and-stretch) spring physics engine for LOTM v11.
 *
 * All pure math helpers are safe on JVM unit tests (zero Android framework calls).
 * Every method called from Java is annotated with public `@JvmStatic`.
 */
object LiquidGlassJellyAnimator {

    @JvmStatic
    fun isJellyEnabled(): Boolean =
        LiquidGlassPreferences.enabled && LiquidGlassPreferences.metaballAnimationsEnabled

    @JvmStatic
    fun computeJellyOscillation(
        progress: Float,
        amplitude: Float,
        cycles: Float,
        damping: Float
    ): Float {
        if (progress <= 0f || progress >= 1f) return 0f
        val p = progress.coerceIn(0f, 1f)
        val env = exp(-damping * p) * (1f - p)
        return amplitude * env * sin(p * cycles * 2f * PI.toFloat())
    }

    @JvmStatic
    fun computePressJellyScaleX(
        pressedT: Float,
        bounceScale: Float,
        diff: Float
    ): Float {
        if (pressedT == 0f && bounceScale == 1f) return 1f
        return ((1f - diff * 0.58f * pressedT) * bounceScale).coerceIn(0.78f, 1.14f)
    }

    @JvmStatic
    fun computePressJellyScaleY(
        pressedT: Float,
        bounceScale: Float,
        diff: Float
    ): Float {
        if (pressedT == 0f && bounceScale == 1f) return 1f
        return ((1f - diff * 1.28f * pressedT) * bounceScale).coerceIn(0.76f, 1.16f)
    }

    @JvmStatic
    fun computePopupJellyScaleX(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p) * (1f - p) * (1f - p)
        val base = 0.84f + 0.16f * easeOut
        val wobble = computeJellyOscillation(p, 0.055f, 1.45f, 3.6f)
        return (base + wobble).coerceIn(0.80f, 1.10f)
    }

    @JvmStatic
    fun computePopupJellyScaleY(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p) * (1f - p) * (1f - p)
        val base = 0.90f + 0.10f * easeOut
        val wobble = -computeJellyOscillation(p, 0.050f, 1.45f, 3.6f)
        return (base + wobble).coerceIn(0.80f, 1.10f)
    }

    @JvmStatic
    fun computeSheetJellyScaleX(progress: Float): Float {
        if (progress <= 0f || progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        return (1f - computeJellyOscillation(p, 0.042f, 1.15f, 2.4f)).coerceIn(0.92f, 1.08f)
    }

    @JvmStatic
    fun computeSheetJellyScaleY(progress: Float): Float {
        if (progress <= 0f || progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        return (1f + computeJellyOscillation(p, 0.046f, 1.15f, 2.4f)).coerceIn(0.92f, 1.08f)
    }

    @JvmStatic
    fun computeScreenEnterScaleX(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p) * (1f - p) * (1f - p)
        val base = 0.964f + 0.036f * easeOut
        val wobble = computeJellyOscillation(p, 0.014f, 1.25f, 3.0f)
        return (base + wobble).coerceIn(0.94f, 1.03f)
    }

    @JvmStatic
    fun computeScreenEnterScaleY(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p) * (1f - p) * (1f - p)
        val base = 0.986f + 0.014f * easeOut
        val wobble = -computeJellyOscillation(p, 0.014f, 1.25f, 3.0f)
        return (base + wobble).coerceIn(0.94f, 1.03f)
    }

    @JvmStatic
    fun applyPopupOpenJelly(view: View?, progress: Float) {
        if (view == null) return
        if (!isJellyEnabled()) {
            resetViewScale(view)
            return
        }
        view.scaleX = computePopupJellyScaleX(progress)
        view.scaleY = computePopupJellyScaleY(progress)
    }

    @JvmStatic
    fun applySheetOpenJelly(view: View?, progress: Float) {
        if (view == null) return
        if (!isJellyEnabled()) {
            resetViewScale(view)
            return
        }
        val w = view.measuredWidth
        val h = view.measuredHeight
        if (w > 0 && h > 0) {
            view.pivotX = w * 0.5f
            view.pivotY = h.toFloat()
        }
        view.scaleX = computeSheetJellyScaleX(progress)
        view.scaleY = computeSheetJellyScaleY(progress)
    }

    @JvmStatic
    fun resetViewScale(view: View?) {
        if (view == null) return
        view.scaleX = 1f
        view.scaleY = 1f
    }
}
