package org.telegram.ui.liquidglass

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Centralized volume-preserving Jelly (squash-and-stretch) spring physics engine for LOTM v12.
 *
 * Includes:
 * - Pure JVM-testable curves for press, tap impulse, popup liquid anchor-bloom open & retract close,
 *   bottom sheets, and screen-enter transitions (zero Android framework calls in math helpers).
 * - Unified UI-thread View animation controller using `WeakHashMap` so programmatic `setPressed()`
 *   and universal touch dispatch never fight or cancel each other's tap rebound.
 *
 * Every method called from Java is annotated with public `@JvmStatic`.
 */
object LiquidGlassJellyAnimator {

    private class ActiveJelly(
        var animator: ValueAnimator? = null,
        var isTapRebound: Boolean = false,
        var isPressedDown: Boolean = false,
        var detachListener: View.OnAttachStateChangeListener? = null
    )

    private val activeMap = WeakHashMap<View, ActiveJelly>()
    private val pressInterpolator by lazy(LazyThreadSafetyMode.NONE) { DecelerateInterpolator() }
    private val linearInterpolator by lazy(LazyThreadSafetyMode.NONE) { LinearInterpolator() }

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
        return ((1f - diff * 0.48f * pressedT) * bounceScale).coerceIn(0.78f, 1.14f)
    }

    @JvmStatic
    fun computePressJellyScaleY(
        pressedT: Float,
        bounceScale: Float,
        diff: Float
    ): Float {
        if (pressedT == 0f && bounceScale == 1f) return 1f
        return ((1f - diff * 1.42f * pressedT) * bounceScale).coerceIn(0.74f, 1.18f)
    }

    /**
     * Unmistakable tap Jelly impulse curves (even on a 25ms quick tap).
     * Exact 1.0f at progress <= 0f and >= 1f.
     */
    @JvmStatic
    fun computeTapJellyScaleX(
        progress: Float,
        strength: Float,
        isWideRow: Boolean
    ): Float {
        if (progress <= 0f || progress >= 1f) return 1f
        val s = strength.coerceIn(0.2f, 1.3f)
        val osc = computeJellyOscillation(progress, 1f, 1.75f, 2.55f)
        return if (!isWideRow) {
            (1f + 0.145f * s * osc).coerceIn(0.84f, 1.16f)
        } else {
            (1f - 0.030f * s * abs(osc) - 0.020f * s * osc).coerceIn(0.94f, 1.025f)
        }
    }

    @JvmStatic
    fun computeTapJellyScaleY(
        progress: Float,
        strength: Float,
        isWideRow: Boolean
    ): Float {
        if (progress <= 0f || progress >= 1f) return 1f
        val s = strength.coerceIn(0.2f, 1.3f)
        val osc = computeJellyOscillation(progress, 1f, 1.75f, 2.55f)
        return if (!isWideRow) {
            (1f - 0.175f * s * osc).coerceIn(0.82f, 1.18f)
        } else {
            (1f - 0.120f * s * osc).coerceIn(0.90f, 1.06f)
        }
    }

    /**
     * Liquid anchor-bloom open curves for 3-dot and context popup menus.
     * Starts as a small droplet right at the anchor corner and blooms outward with subtle jelly wobble.
     */
    @JvmStatic
    fun computePopupBloomScaleX(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeX = 1f - (1f - p).pow(3.4f)
        val wobble = computeJellyOscillation(p, 1f, 1.55f, 2.8f)
        return (0.14f + 0.86f * easeX + 0.068f * wobble).coerceIn(0.12f, 1.055f)
    }

    @JvmStatic
    fun computePopupBloomScaleY(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeY = 1f - (1f - p).pow(2.5f)
        val wobble = computeJellyOscillation(p, 1f, 1.55f, 2.8f)
        return (0.10f + 0.90f * easeY - 0.062f * wobble).coerceIn(0.08f, 1.055f)
    }

    @JvmStatic
    fun computePopupBloomAlpha(progress: Float): Float {
        if (progress >= 1f) return 1f
        return (progress.coerceIn(0f, 1f) / 0.28f).coerceIn(0f, 1f)
    }

    /**
     * Liquid anchor-retract close curves for 3-dot and context popup menus.
     * Brief suction tug before smoothly retracting back into the anchor corner.
     */
    @JvmStatic
    fun computePopupRetractScaleX(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val easeIn = p * p * (0.4f + 0.6f * p)
        val prePull = sin((p / 0.25f).coerceIn(0f, 1f) * PI.toFloat()) * (1f - easeIn)
        return (1f + 0.036f * prePull - 0.88f * easeIn).coerceIn(0.12f, 1.045f)
    }

    @JvmStatic
    fun computePopupRetractScaleY(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val easeIn = p * p * (0.4f + 0.6f * p)
        val prePull = sin((p / 0.25f).coerceIn(0f, 1f) * PI.toFloat()) * (1f - easeIn)
        return (1f - 0.042f * prePull - 0.92f * easeIn).coerceIn(0.08f, 1.04f)
    }

    @JvmStatic
    fun computePopupRetractAlpha(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return (1f - ((p - 0.42f) / 0.58f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
    }

    @JvmStatic
    fun computePopupJellyScaleX(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p) * (1f - p) * (1f - p)
        val base = 0.82f + 0.18f * easeOut
        val wobble = computeJellyOscillation(p, 0.072f, 1.55f, 3.2f)
        return (base + wobble).coerceIn(0.78f, 1.12f)
    }

    @JvmStatic
    fun computePopupJellyScaleY(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p) * (1f - p) * (1f - p)
        val base = 0.89f + 0.11f * easeOut
        val wobble = -computeJellyOscillation(p, 0.066f, 1.55f, 3.2f)
        return (base + wobble).coerceIn(0.78f, 1.12f)
    }

    @JvmStatic
    fun computeSheetJellyScaleX(progress: Float): Float {
        if (progress <= 0f || progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        return (1f - computeJellyOscillation(p, 0.052f, 1.25f, 2.3f)).coerceIn(0.91f, 1.09f)
    }

    @JvmStatic
    fun computeSheetJellyScaleY(progress: Float): Float {
        if (progress <= 0f || progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        return (1f + computeJellyOscillation(p, 0.056f, 1.25f, 2.3f)).coerceIn(0.91f, 1.09f)
    }

    @JvmStatic
    fun computeScreenEnterScaleX(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p) * (1f - p) * (1f - p)
        val base = 0.958f + 0.042f * easeOut
        val wobble = computeJellyOscillation(p, 0.018f, 1.25f, 3.0f)
        return (base + wobble).coerceIn(0.93f, 1.04f)
    }

    @JvmStatic
    fun computeScreenEnterScaleY(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p) * (1f - p) * (1f - p)
        val base = 0.984f + 0.016f * easeOut
        val wobble = -computeJellyOscillation(p, 0.018f, 1.25f, 3.0f)
        return (base + wobble).coerceIn(0.93f, 1.04f)
    }

    @JvmStatic
    fun applyPopupBloomOpen(
        view: View?,
        progress: Float,
        anchorNormX: Float,
        anchorNormY: Float
    ) {
        if (view == null) return
        if (!isJellyEnabled()) {
            resetViewScale(view)
            view.alpha = 1f
            return
        }
        val w = view.measuredWidth
        val h = view.measuredHeight
        if (w > 0 && h > 0) {
            view.pivotX = w * anchorNormX.coerceIn(0.02f, 0.98f)
            view.pivotY = h * anchorNormY.coerceIn(0.02f, 0.98f)
        }
        view.scaleX = computePopupBloomScaleX(progress)
        view.scaleY = computePopupBloomScaleY(progress)
        view.alpha = computePopupBloomAlpha(progress)
    }

    @JvmStatic
    fun applyPopupRetractClose(
        view: View?,
        progress: Float,
        anchorNormX: Float,
        anchorNormY: Float
    ) {
        if (view == null) return
        val w = view.measuredWidth
        val h = view.measuredHeight
        if (w > 0 && h > 0) {
            view.pivotX = w * anchorNormX.coerceIn(0.02f, 0.98f)
            view.pivotY = h * anchorNormY.coerceIn(0.02f, 0.98f)
        }
        view.scaleX = computePopupRetractScaleX(progress)
        view.scaleY = computePopupRetractScaleY(progress)
        view.alpha = computePopupRetractAlpha(progress)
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

    private fun ensureDetachListener(view: View, entry: ActiveJelly) {
        if (entry.detachListener != null) return
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                cancelAndReset(v)
            }
        }
        entry.detachListener = listener
        view.addOnAttachStateChangeListener(listener)
    }

    private fun cleanupEntry(view: View, entry: ActiveJelly) {
        entry.detachListener?.let { view.removeOnAttachStateChangeListener(it) }
        entry.detachListener = null
        entry.animator = null
        entry.isTapRebound = false
        entry.isPressedDown = false
        if (activeMap[view] === entry) {
            activeMap.remove(view)
        }
    }

    private fun canStartUntracked(view: View): Boolean {
        if (activeMap.containsKey(view)) return true
        // Never hijack intentionally scaled views (zoomed photos, hidden 0f FABs, shrinking headers)
        return abs(view.scaleX - 1f) <= 0.04f && abs(view.scaleY - 1f) <= 0.04f
    }

    @JvmStatic
    fun animatePressDown(view: View?, isWideRow: Boolean) {
        if (!isJellyEnabled() || view == null || !view.isAttachedToWindow) return
        if (!canStartUntracked(view)) return

        val entry = activeMap.getOrPut(view) { ActiveJelly() }
        entry.animator?.cancel()
        ensureDetachListener(view, entry)

        if (view.width > 0 && view.height > 0) {
            view.pivotX = view.width * 0.5f
            view.pivotY = view.height * 0.5f
        }
        val startX = view.scaleX
        val startY = view.scaleY
        val targetX = if (isWideRow) 0.972f else 1.055f
        val targetY = if (isWideRow) 0.945f else 0.910f

        entry.isPressedDown = true
        entry.isTapRebound = false
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = 75L
        anim.interpolator = pressInterpolator
        anim.addUpdateListener { a ->
            val t = a.animatedValue as Float
            view.scaleX = startX + (targetX - startX) * t
            view.scaleY = startY + (targetY - startY) * t
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (entry.animator === animation) {
                    entry.animator = null
                }
            }
        })
        entry.animator = anim
        anim.start()
    }

    @JvmStatic
    @JvmOverloads
    fun playTapJelly(view: View?, isWideRow: Boolean, strength: Float = 1f) {
        if (!isJellyEnabled() || view == null || !view.isAttachedToWindow) return
        if (!canStartUntracked(view)) return

        val entry = activeMap.getOrPut(view) { ActiveJelly() }
        entry.animator?.cancel()
        ensureDetachListener(view, entry)

        if (view.width > 0 && view.height > 0) {
            view.pivotX = view.width * 0.5f
            view.pivotY = view.height * 0.5f
        }
        val startX = view.scaleX
        val startY = view.scaleY

        entry.isTapRebound = true
        entry.isPressedDown = false
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = 420L
        anim.interpolator = linearInterpolator
        anim.addUpdateListener { a ->
            val t = a.animatedValue as Float
            val curveX = computeTapJellyScaleX(t, strength, isWideRow)
            val curveY = computeTapJellyScaleY(t, strength, isWideRow)
            if (t < 0.14f) {
                val blend = t / 0.14f
                view.scaleX = startX + (curveX - startX) * blend
                view.scaleY = startY + (curveY - startY) * blend
            } else {
                view.scaleX = curveX
                view.scaleY = curveY
            }
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
                if (entry.animator === animation) {
                    entry.animator = null
                }
            }

            override fun onAnimationEnd(animation: Animator) {
                if (entry.animator === animation) {
                    view.scaleX = 1f
                    view.scaleY = 1f
                    if (!cancelled) {
                        cleanupEntry(view, entry)
                    } else {
                        entry.animator = null
                    }
                }
            }
        })
        entry.animator = anim
        anim.start()
    }

    @JvmStatic
    fun cancelPressJelly(view: View?) {
        if (view == null) return
        val entry = activeMap[view] ?: return
        if (entry.isTapRebound) return

        entry.animator?.cancel()
        entry.isPressedDown = false
        val startX = view.scaleX
        val startY = view.scaleY
        if (abs(startX - 1f) <= 0.002f && abs(startY - 1f) <= 0.002f) {
            view.scaleX = 1f
            view.scaleY = 1f
            cleanupEntry(view, entry)
            return
        }
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = 150L
        anim.interpolator = pressInterpolator
        anim.addUpdateListener { a ->
            val t = a.animatedValue as Float
            view.scaleX = startX + (1f - startX) * t
            view.scaleY = startY + (1f - startY) * t
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
                if (entry.animator === animation) {
                    entry.animator = null
                }
            }

            override fun onAnimationEnd(animation: Animator) {
                if (entry.animator === animation) {
                    view.scaleX = 1f
                    view.scaleY = 1f
                    if (!cancelled) {
                        cleanupEntry(view, entry)
                    } else {
                        entry.animator = null
                    }
                }
            }
        })
        entry.animator = anim
        anim.start()
    }

    @JvmStatic
    fun onProgrammaticPressed(view: View?, pressed: Boolean, isWideRow: Boolean) {
        if (view == null) return
        if (!isJellyEnabled()) {
            if (activeMap.containsKey(view)) {
                cancelAndReset(view)
            }
            return
        }
        val entry = activeMap[view]
        if (pressed) {
            if (entry == null || (!entry.isPressedDown && !entry.isTapRebound)) {
                animatePressDown(view, isWideRow)
            }
        } else {
            if (entry == null || entry.isTapRebound) return
            if (entry.isPressedDown) {
                cancelPressJelly(view)
            }
        }
    }

    @JvmStatic
    fun cancelAndReset(view: View?) {
        if (view == null) return
        val entry = activeMap.remove(view)
        if (entry != null) {
            val anim = entry.animator
            entry.animator = null
            anim?.cancel()
            entry.detachListener?.let { view.removeOnAttachStateChangeListener(it) }
            entry.detachListener = null
            entry.isTapRebound = false
            entry.isPressedDown = false
            view.scaleX = 1f
            view.scaleY = 1f
        }
    }

    // ===== Back-navigation window Jelly physics curves =====

    @JvmStatic
    fun computeScreenBackExitScaleX(progress: Float): Float {
        if (progress <= 0f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val e = LiquidGlassMenuBloomPhysics.evaluateEaseInCubicBezier(p)
        return (1f - 0.085f * e).coerceIn(0.90f, 1f)
    }

    @JvmStatic
    fun computeScreenBackExitScaleY(progress: Float): Float {
        if (progress <= 0f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val e = LiquidGlassMenuBloomPhysics.evaluateEaseInCubicBezier(p)
        return (1f + 0.022f * sin(p * PI.toFloat()) - 0.048f * e).coerceIn(0.94f, 1.03f)
    }

    @JvmStatic
    fun computeScreenBackReturnScaleX(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p).pow(3f)
        val base = 0.952f + 0.048f * easeOut
        val wobble = computeJellyOscillation(p, 0.020f, 1.30f, 2.9f)
        return (base + wobble).coerceIn(0.94f, 1.03f)
    }

    @JvmStatic
    fun computeScreenBackReturnScaleY(progress: Float): Float {
        if (progress >= 1f) return 1f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p).pow(3f)
        val base = 0.974f + 0.026f * easeOut
        val wobble = -computeJellyOscillation(p, 0.018f, 1.30f, 2.9f)
        return (base + wobble).coerceIn(0.95f, 1.03f)
    }

    @JvmStatic
    fun computePredictiveBackScaleX(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return (1f - 0.026f * sin(p * (PI.toFloat() * 0.5f))).coerceIn(0.96f, 1f)
    }

    @JvmStatic
    fun computePredictiveBackScaleY(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return (1f + 0.018f * sin(p * (PI.toFloat() * 0.5f))).coerceIn(1f, 1.025f)
    }

    @JvmStatic
    fun computeSwipeBackUnderScaleX(progress: Float): Float {
        if (progress >= 1f) return 1f
        if (progress <= 0f) return 0.962f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p) * (1f - p)
        return (0.962f + 0.038f * easeOut).coerceIn(0.96f, 1f)
    }

    @JvmStatic
    fun computeSwipeBackUnderScaleY(progress: Float): Float {
        if (progress >= 1f) return 1f
        if (progress <= 0f) return 0.976f
        val p = progress.coerceIn(0f, 1f)
        val easeOut = 1f - (1f - p) * (1f - p)
        return (0.976f + 0.024f * easeOut).coerceIn(0.97f, 1f)
    }

    @JvmStatic
    fun computeScreenSettleScaleX(progress: Float): Float {
        if (progress <= 0f || progress >= 1f) return 1f
        return (1f + computeJellyOscillation(progress, 0.024f, 1.35f, 3.0f)).coerceIn(0.97f, 1.03f)
    }

    @JvmStatic
    fun computeScreenSettleScaleY(progress: Float): Float {
        if (progress <= 0f || progress >= 1f) return 1f
        return (1f - computeJellyOscillation(progress, 0.020f, 1.35f, 3.0f)).coerceIn(0.97f, 1.03f)
    }

    @JvmStatic
    fun playScreenSettleJelly(view: View?, fromLeftEdge: Boolean) {
        if (view == null) return
        if (!isJellyEnabled() || LiquidGlassMenuBloomPhysics.isReducedMotion(view.context)) {
            cancelAndReset(view)
            return
        }
        cancelAndReset(view)
        if (!view.isAttachedToWindow) return

        val entry = activeMap.getOrPut(view) { ActiveJelly() }
        ensureDetachListener(view, entry)
        if (view.measuredWidth > 0 && view.measuredHeight > 0) {
            view.pivotX = view.measuredWidth * (if (fromLeftEdge) 0.18f else 0.82f)
            view.pivotY = view.measuredHeight * 0.5f
        }
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = 260L
        anim.interpolator = linearInterpolator
        anim.addUpdateListener { a ->
            val t = a.animatedValue as Float
            view.scaleX = computeScreenSettleScaleX(t)
            view.scaleY = computeScreenSettleScaleY(t)
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
                if (entry.animator === animation) {
                    view.scaleX = 1f
                    view.scaleY = 1f
                    entry.animator = null
                }
            }

            override fun onAnimationEnd(animation: Animator) {
                if (entry.animator === animation) {
                    view.scaleX = 1f
                    view.scaleY = 1f
                    if (!cancelled) {
                        cleanupEntry(view, entry)
                    } else {
                        entry.animator = null
                    }
                }
            }
        })
        entry.animator = anim
        anim.start()
    }
}
