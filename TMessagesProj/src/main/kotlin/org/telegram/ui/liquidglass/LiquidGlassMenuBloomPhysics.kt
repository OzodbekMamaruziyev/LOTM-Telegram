package org.telegram.ui.liquidglass

import android.content.Context
import android.provider.Settings
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Immutable frame state for the 3-Dot Liquid Bloom (Jelly Menu) container.
 * Applied strictly via GPU compositor properties (`pivotX`, `pivotY`, `scaleX`, `scaleY`, `alpha`)
 * plus a corner-radius droplet morph.
 */
data class MenuBloomFrame(
    val scaleX: Float,
    val scaleY: Float,
    val alpha: Float,
    val dropletMorph: Float
)

/**
 * Per-item staggered reveal state during the Liquid Bloom open animation.
 */
data class MenuItemFrame(
    val alpha: Float,
    val translationYPx: Float
)

/**
 * Analytical underdamped spring physics engine for the high-fidelity "3-Dot Liquid Bloom" (Jelly Menu).
 *
 * ### Where to tune the jelly wobble intensity:
 * - Increase [SPRING_STIFFNESS] (default `320f`) for a snappier pop; decrease for softer jelly.
 * - Decrease [SPRING_DAMPING] (default `18f`) for more bounce/wobble; increase for faster settle.
 * - Increase [SPRING_MASS] (default `1.0f`) for heavier, slower viscous liquid inertia.
 * - Adjust [ITEM_START_DELAY_MS] (`80ms`) and [ITEM_STAGGER_DELAY_MS] (`30ms`) for menu item wave timing.
 *
 * All math helpers are pure Kotlin (zero Android framework calls) for direct JVM unit testing.
 * Every method called from Java is annotated with public `@JvmStatic`.
 */
object LiquidGlassMenuBloomPhysics {

    // ===== Spring & Timing Tuning Constants =====
    const val SPRING_STIFFNESS = 320f
    const val SPRING_DAMPING = 18f
    const val SPRING_MASS = 1.0f

    const val PHASE_RIPPLE_MS = 120L
    const val OPEN_TOTAL_MS = 450L

    const val ITEM_START_DELAY_MS = 80L
    const val ITEM_STAGGER_DELAY_MS = 30L
    const val ITEM_FADE_DURATION_MS = 180L

    const val CLOSE_ITEM_FADE_MS = 80L
    const val CLOSE_TOTAL_MS = 280L

    const val REDUCED_MOTION_DURATION_MS = 150L

    const val DIALOG_ENTER_MS = 380L
    const val DIALOG_EXIT_MS = 220L
    const val BULLETIN_ENTER_MS = 360L
    const val BULLETIN_EXIT_MS = 190L
    const val HINT_ENTER_MS = 360L
    const val HINT_EXIT_MS = 200L
    const val REACTIONS_ENTER_MS = 380L

    // Exact cubic-bezier(0.55, 0.055, 0.675, 0.19) accelerating ease-in for close retraction
    private const val BZ_X1 = 0.55f
    private const val BZ_Y1 = 0.055f
    private const val BZ_X2 = 0.675f
    private const val BZ_Y2 = 0.19f

    private fun effectiveDamping(baseDamping: Float, jellyStrength: Float): Float {
        val j = jellyStrength.coerceIn(0f, 1.8f)
        if (j <= 0.01f) return baseDamping * 2.2f
        return baseDamping / (0.65f + 0.35f * j)
    }

    /**
     * Exact analytical step response (0 -> 1) of an underdamped harmonic oscillator.
     */
    @JvmStatic
    @JvmOverloads
    fun evaluateUnderdampedSpring(
        timeSec: Float,
        stiffness: Float = SPRING_STIFFNESS,
        damping: Float = SPRING_DAMPING,
        mass: Float = SPRING_MASS
    ): Float {
        if (timeSec <= 0f) return 0f
        val safeK = stiffness.coerceAtLeast(1f)
        val safeM = mass.coerceAtLeast(0.05f)
        val safeC = damping.coerceAtLeast(0f)

        val w0 = sqrt(safeK / safeM)
        val zeta = safeC / (2f * sqrt(safeK * safeM))
        return if (zeta < 1f) {
            val gamma = safeC / (2f * safeM)
            val wd = w0 * sqrt(1f - zeta * zeta)
            1f - exp(-gamma * timeSec) * (cos(wd * timeSec) + (gamma / wd) * sin(wd * timeSec))
        } else {
            1f - exp(-w0 * timeSec) * (1f + w0 * timeSec)
        }
    }

    /**
     * Newton-Raphson solver for `cubic-bezier(0.55, 0.055, 0.675, 0.19)`.
     */
    @JvmStatic
    fun evaluateEaseInCubicBezier(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val xTarget = t.coerceIn(0f, 1f)

        // Solve B_x(u) = xTarget for u in [0, 1]
        var u = xTarget
        for (i in 0 until 6) {
            val inv = 1f - u
            val x = 3f * inv * inv * u * BZ_X1 + 3f * inv * u * u * BZ_X2 + u * u * u
            val dx = 3f * inv * inv * BZ_X1 + 6f * inv * u * (BZ_X2 - BZ_X1) + 3f * u * u * (1f - BZ_X2)
            if (abs(dx) < 1e-5f) break
            u = (u - (x - xTarget) / dx).coerceIn(0f, 1f)
        }
        val inv = 1f - u
        val y = 3f * inv * inv * u * BZ_Y1 + 3f * inv * u * u * BZ_Y2 + u * u * u
        return y.coerceIn(0f, 1f)
    }

    /**
     * Computes open frame state across Phase 1 (0-120ms droplet stretch) and
     * Phase 2 (120-450ms underdamped spring bloom with squish-and-stretch).
     */
    @JvmStatic
    @JvmOverloads
    fun computeOpenFrame(
        elapsedMs: Float,
        reducedMotion: Boolean = false,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): MenuBloomFrame {
        if (reducedMotion) {
            if (elapsedMs >= REDUCED_MOTION_DURATION_MS) return MenuBloomFrame(1f, 1f, 1f, 0f)
            val p = (elapsedMs / REDUCED_MOTION_DURATION_MS).coerceIn(0f, 1f)
            val ease = 1f - (1f - p) * (1f - p)
            val s = 0.92f + 0.08f * ease
            return MenuBloomFrame(scaleX = s, scaleY = s, alpha = ease, dropletMorph = 0f)
        }

        if (elapsedMs <= 0f) {
            return MenuBloomFrame(scaleX = 0.08f, scaleY = 0.10f, alpha = 0f, dropletMorph = 1f)
        }
        if (elapsedMs >= OPEN_TOTAL_MS) {
            return MenuBloomFrame(scaleX = 1f, scaleY = 1f, alpha = 1f, dropletMorph = 0f)
        }

        // Phase 1 (0–120ms): translucent droplet stretches downward (scaleY > scaleX)
        if (elapsedMs < PHASE_RIPPLE_MS) {
            val p = (elapsedMs / PHASE_RIPPLE_MS.toFloat()).coerceIn(0f, 1f)
            val e = 1f - (1f - p) * (1f - p)
            val sx = 0.08f + 0.26f * e
            val sy = 0.10f + 0.40f * e
            val a = (p / 0.55f).coerceIn(0f, 1f)
            val morph = 1f - 0.28f * e
            return MenuBloomFrame(scaleX = sx, scaleY = sy, alpha = a, dropletMorph = morph)
        }

        // Phase 2 (120–450ms): underdamped spring bloom + anti-phase squish-and-stretch wobble
        val j = jellyStrength.coerceIn(0f, 1.8f)
        val extra = (j - 1f).coerceAtLeast(0f) * 0.055f
        val phase2Duration = (OPEN_TOTAL_MS - PHASE_RIPPLE_MS).toFloat()
        val localMs = (elapsedMs - PHASE_RIPPLE_MS).coerceAtLeast(0f)
        val normT = (localMs / phase2Duration).coerceIn(0f, 1f)
        val springU = evaluateUnderdampedSpring(
            localMs / 1000f,
            SPRING_STIFFNESS,
            effectiveDamping(SPRING_DAMPING, j),
            SPRING_MASS
        )

        val baseX = (0.34f + 0.66f * springU.coerceIn(0f, 1.04f + extra)).coerceIn(0.34f, 1.04f + extra)
        val baseY = (0.50f + 0.50f * springU.coerceIn(0f, 1.08f + extra)).coerceIn(0.50f, 1.08f + extra)
        val settleMix = normT.pow(4f)
        val settledBaseX = baseX + (1f - baseX) * settleMix
        val settledBaseY = baseY + (1f - baseY) * settleMix

        val taper = 1f - normT * normT * normT
        val phase = sin(normT * 2f * PI.toFloat()) * exp(-2.4f * normT) * taper
        val scaleX = (settledBaseX - 0.052f * j * phase).coerceIn(0.34f, 1.055f + extra)
        val scaleY = (settledBaseY + 0.062f * j * phase).coerceIn(0.50f, 1.075f + extra)
        val dropletMorph = (0.72f * (1f - (normT / 0.55f).coerceIn(0f, 1f))).coerceIn(0f, 0.72f)

        return MenuBloomFrame(
            scaleX = scaleX,
            scaleY = scaleY,
            alpha = 1f,
            dropletMorph = dropletMorph
        )
    }

    /**
     * Staggered fade + slight upward slide per menu item (`delay: 30ms` starting `80ms` in).
     */
    @JvmStatic
    @JvmOverloads
    fun computeOpenItemFrame(
        elapsedMs: Float,
        itemIndex: Int,
        totalItems: Int,
        fromBottom: Boolean,
        slidePx: Float,
        reducedMotion: Boolean = false
    ): MenuItemFrame {
        if (reducedMotion) {
            val p = (elapsedMs / REDUCED_MOTION_DURATION_MS).coerceIn(0f, 1f)
            return MenuItemFrame(alpha = 1f - (1f - p) * (1f - p), translationYPx = 0f)
        }
        val idx = if (fromBottom) (totalItems - 1 - itemIndex).coerceAtLeast(0) else itemIndex.coerceAtLeast(0)
        val startMs = ITEM_START_DELAY_MS + idx * ITEM_STAGGER_DELAY_MS
        val p = ((elapsedMs - startMs) / ITEM_FADE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
        val eased = 1f - (1f - p) * (1f - p) * (1f - p)
        val ty = (1f - eased) * (if (fromBottom) -slidePx else slidePx)
        return MenuItemFrame(alpha = eased, translationYPx = ty)
    }

    /**
     * Phase 3 (0–280ms): accelerating ease-in liquid retraction back into a circular 0.05 droplet.
     */
    @JvmStatic
    @JvmOverloads
    fun computeCloseFrame(
        elapsedMs: Float,
        reducedMotion: Boolean = false
    ): MenuBloomFrame {
        if (reducedMotion) {
            val p = (elapsedMs / REDUCED_MOTION_DURATION_MS).coerceIn(0f, 1f)
            val e = p * p
            val s = 1f - 0.08f * e
            return MenuBloomFrame(scaleX = s, scaleY = s, alpha = (1f - p).coerceIn(0f, 1f), dropletMorph = 0f)
        }
        if (elapsedMs <= 0f) {
            return MenuBloomFrame(scaleX = 1f, scaleY = 1f, alpha = 1f, dropletMorph = 0f)
        }
        if (elapsedMs >= CLOSE_TOTAL_MS) {
            return MenuBloomFrame(scaleX = 0.05f, scaleY = 0.05f, alpha = 0f, dropletMorph = 1f)
        }

        val pTotal = (elapsedMs / CLOSE_TOTAL_MS.toFloat()).coerceIn(0f, 1f)
        val compressT = ((elapsedMs - 35f) / (CLOSE_TOTAL_MS - 35f).toFloat()).coerceIn(0f, 1f)
        val e = evaluateEaseInCubicBezier(compressT)
        val sx = (1f - 0.95f * e).coerceIn(0.05f, 1f)
        val sy = (1f - 0.95f * e * (1f - 0.10f * sin(pTotal * PI.toFloat()))).coerceIn(0.05f, 1f)
        val morph = e.coerceIn(0f, 1f)
        val a = (1f - ((e - 0.65f) / 0.35f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        return MenuBloomFrame(scaleX = sx, scaleY = sy, alpha = a, dropletMorph = morph)
    }

    /**
     * Rapidly collapses text items first (`80ms`) before container liquid suction finishes.
     */
    @JvmStatic
    @JvmOverloads
    fun computeCloseItemAlpha(
        elapsedMs: Float,
        reducedMotion: Boolean = false
    ): Float {
        val dur = if (reducedMotion) 120f else CLOSE_ITEM_FADE_MS.toFloat()
        return (1f - (elapsedMs / dur).coerceIn(0f, 1f)).coerceIn(0f, 1f)
    }

    @JvmStatic
    fun isReducedMotion(context: Context?): Boolean {
        val sysReduced = context?.let { ctx ->
            runCatching {
                Settings.Global.getFloat(
                    ctx.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                ) == 0f
            }.getOrDefault(false)
        } ?: false
        val appDisabled = runCatching { !org.telegram.messenger.SharedConfig.animationsEnabled() }.getOrDefault(false)
        return sysReduced || appDisabled
    }

    @JvmStatic
    fun applyFrame(
        view: View?,
        frame: MenuBloomFrame,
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
        view.scaleX = frame.scaleX
        view.scaleY = frame.scaleY
        view.alpha = frame.alpha
    }

    /**
     * AlertDialog enter bloom (`380ms` underdamped spring from `0.72/0.78` with anti-phase jelly wobble).
     */
    @JvmStatic
    @JvmOverloads
    fun computeDialogEnterFrame(
        elapsedMs: Float,
        reducedMotion: Boolean = false,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): MenuBloomFrame {
        if (reducedMotion) {
            if (elapsedMs >= REDUCED_MOTION_DURATION_MS) return MenuBloomFrame(1f, 1f, 1f, 0f)
            val p = (elapsedMs / REDUCED_MOTION_DURATION_MS).coerceIn(0f, 1f)
            val ease = 1f - (1f - p) * (1f - p)
            val s = 0.93f + 0.07f * ease
            return MenuBloomFrame(scaleX = s, scaleY = s, alpha = ease, dropletMorph = 0f)
        }
        if (elapsedMs <= 0f) return MenuBloomFrame(scaleX = 0.72f, scaleY = 0.78f, alpha = 0f, dropletMorph = 0f)
        if (elapsedMs >= DIALOG_ENTER_MS) return MenuBloomFrame(scaleX = 1f, scaleY = 1f, alpha = 1f, dropletMorph = 0f)

        val j = jellyStrength.coerceIn(0f, 1.8f)
        val extra = (j - 1f).coerceAtLeast(0f) * 0.055f
        val normT = (elapsedMs / DIALOG_ENTER_MS.toFloat()).coerceIn(0f, 1f)
        val springU = evaluateUnderdampedSpring(
            elapsedMs / 1000f,
            SPRING_STIFFNESS,
            effectiveDamping(SPRING_DAMPING, j),
            SPRING_MASS
        )
        val baseX = 0.72f + 0.28f * springU
        val baseY = 0.78f + 0.22f * springU
        val settleMix = normT.pow(4f)
        val taper = 1f - normT * normT * normT
        val phase = sin(normT * 2f * PI.toFloat()) * exp(-2.4f * normT) * taper
        val scaleX = ((baseX + (1f - baseX) * settleMix) - 0.028f * j * phase).coerceIn(0.70f, 1.06f + extra)
        val scaleY = ((baseY + (1f - baseY) * settleMix) + 0.036f * j * phase).coerceIn(0.76f, 1.07f + extra)
        val alpha = (elapsedMs / 110f).coerceIn(0f, 1f)
        return MenuBloomFrame(scaleX = scaleX, scaleY = scaleY, alpha = alpha, dropletMorph = 0f)
    }

    /**
     * AlertDialog exit suction (`220ms` cubic-bezier ease-in retraction).
     */
    @JvmStatic
    @JvmOverloads
    fun computeDialogExitFrame(
        elapsedMs: Float,
        reducedMotion: Boolean = false
    ): MenuBloomFrame {
        if (reducedMotion) {
            val dur = 140f
            if (elapsedMs >= dur) return MenuBloomFrame(0.92f, 0.92f, 0f, 0f)
            val p = (elapsedMs / dur).coerceIn(0f, 1f)
            val e = p * p
            val s = 1f - 0.08f * e
            return MenuBloomFrame(scaleX = s, scaleY = s, alpha = (1f - p).coerceIn(0f, 1f), dropletMorph = 0f)
        }
        if (elapsedMs <= 0f) return MenuBloomFrame(scaleX = 1f, scaleY = 1f, alpha = 1f, dropletMorph = 0f)
        if (elapsedMs >= DIALOG_EXIT_MS) return MenuBloomFrame(scaleX = 0.72f, scaleY = 0.78f, alpha = 0f, dropletMorph = 0f)

        val p = (elapsedMs / DIALOG_EXIT_MS.toFloat()).coerceIn(0f, 1f)
        val e = evaluateEaseInCubicBezier(p)
        val scaleX = (1f - 0.28f * e).coerceIn(0.70f, 1f)
        val scaleY = (1f - 0.22f * e + 0.03f * sin(p * PI.toFloat())).coerceIn(0.74f, 1.03f)
        val alpha = (1f - ((e - 0.15f) / 0.85f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        return MenuBloomFrame(scaleX = scaleX, scaleY = scaleY, alpha = alpha, dropletMorph = 0f)
    }

    /**
     * Bulletin notification pill enter bloom (`360ms` underdamped spring with anti-phase pill jelly wobble).
     */
    @JvmStatic
    @JvmOverloads
    fun computeBulletinEnterFrame(
        elapsedMs: Float,
        reducedMotion: Boolean = false,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): MenuBloomFrame {
        if (reducedMotion) {
            if (elapsedMs >= REDUCED_MOTION_DURATION_MS) return MenuBloomFrame(1f, 1f, 1f, 0f)
            val p = (elapsedMs / REDUCED_MOTION_DURATION_MS).coerceIn(0f, 1f)
            val ease = 1f - (1f - p) * (1f - p)
            val s = 0.96f + 0.04f * ease
            return MenuBloomFrame(scaleX = s, scaleY = s, alpha = ease, dropletMorph = 0f)
        }
        if (elapsedMs <= 0f) return MenuBloomFrame(scaleX = 0.84f, scaleY = 0.72f, alpha = 0f, dropletMorph = 0f)
        if (elapsedMs >= BULLETIN_ENTER_MS) return MenuBloomFrame(scaleX = 1f, scaleY = 1f, alpha = 1f, dropletMorph = 0f)

        val j = jellyStrength.coerceIn(0f, 1.8f)
        val extra = (j - 1f).coerceAtLeast(0f) * 0.055f
        val normT = (elapsedMs / BULLETIN_ENTER_MS.toFloat()).coerceIn(0f, 1f)
        val springU = evaluateUnderdampedSpring(
            elapsedMs / 1000f,
            340f,
            effectiveDamping(19f, j),
            1.0f
        )
        val baseX = 0.84f + 0.16f * springU
        val baseY = 0.72f + 0.28f * springU
        val settleMix = normT.pow(4f)
        val taper = 1f - normT * normT * normT
        val phase = sin(normT * 2f * PI.toFloat()) * exp(-2.5f * normT) * taper
        val scaleX = ((baseX + (1f - baseX) * settleMix) - 0.036f * j * phase).coerceIn(0.82f, 1.06f + extra)
        val scaleY = ((baseY + (1f - baseY) * settleMix) + 0.040f * j * phase).coerceIn(0.70f, 1.07f + extra)
        val alpha = (elapsedMs / 95f).coerceIn(0f, 1f)
        return MenuBloomFrame(scaleX = scaleX, scaleY = scaleY, alpha = alpha, dropletMorph = 0f)
    }

    /**
     * Bulletin exit compression (`190ms` cubic-bezier ease-in).
     */
    @JvmStatic
    @JvmOverloads
    fun computeBulletinExitFrame(
        elapsedMs: Float,
        reducedMotion: Boolean = false
    ): MenuBloomFrame {
        if (reducedMotion) {
            val dur = 140f
            if (elapsedMs >= dur) return MenuBloomFrame(0.96f, 0.96f, 0f, 0f)
            val p = (elapsedMs / dur).coerceIn(0f, 1f)
            val s = 1f - 0.04f * (p * p)
            return MenuBloomFrame(scaleX = s, scaleY = s, alpha = (1f - p).coerceIn(0f, 1f), dropletMorph = 0f)
        }
        if (elapsedMs <= 0f) return MenuBloomFrame(scaleX = 1f, scaleY = 1f, alpha = 1f, dropletMorph = 0f)
        if (elapsedMs >= BULLETIN_EXIT_MS) return MenuBloomFrame(scaleX = 0.86f, scaleY = 0.76f, alpha = 0.08f, dropletMorph = 0f)

        val p = (elapsedMs / BULLETIN_EXIT_MS.toFloat()).coerceIn(0f, 1f)
        val e = evaluateEaseInCubicBezier(p)
        val scaleX = (1f - 0.14f * e).coerceIn(0.84f, 1f)
        val scaleY = (1f - 0.24f * e).coerceIn(0.74f, 1f)
        val alpha = (1f - e * 0.92f).coerceIn(0f, 1f)
        return MenuBloomFrame(scaleX = scaleX, scaleY = scaleY, alpha = alpha, dropletMorph = 0f)
    }

    /**
     * HintView tooltip bloom (`360ms` underdamped spring emerging from arrow pivot).
     */
    @JvmStatic
    @JvmOverloads
    fun computeHintEnterFrame(
        elapsedMs: Float,
        verticalAxis: Boolean,
        reducedMotion: Boolean = false,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): MenuBloomFrame {
        if (reducedMotion) {
            if (elapsedMs >= REDUCED_MOTION_DURATION_MS) return MenuBloomFrame(1f, 1f, 1f, 0f)
            val p = (elapsedMs / REDUCED_MOTION_DURATION_MS).coerceIn(0f, 1f)
            val ease = 1f - (1f - p) * (1f - p)
            val s = 0.90f + 0.10f * ease
            return MenuBloomFrame(scaleX = s, scaleY = s, alpha = ease, dropletMorph = 0f)
        }
        val arrowStart = 0.28f
        val crossStart = 0.36f
        if (elapsedMs <= 0f) {
            return MenuBloomFrame(
                scaleX = if (verticalAxis) crossStart else arrowStart,
                scaleY = if (verticalAxis) arrowStart else crossStart,
                alpha = 0f,
                dropletMorph = 0f
            )
        }
        if (elapsedMs >= HINT_ENTER_MS) return MenuBloomFrame(scaleX = 1f, scaleY = 1f, alpha = 1f, dropletMorph = 0f)

        val j = jellyStrength.coerceIn(0f, 1.8f)
        val extra = (j - 1f).coerceAtLeast(0f) * 0.055f
        val normT = (elapsedMs / HINT_ENTER_MS.toFloat()).coerceIn(0f, 1f)
        val springU = evaluateUnderdampedSpring(
            elapsedMs / 1000f,
            360f,
            effectiveDamping(19f, j),
            1.0f
        )
        val settleMix = normT.pow(4f)
        val taper = 1f - normT * normT * normT
        val phase = sin(normT * 2f * PI.toFloat()) * exp(-2.5f * normT) * taper

        val arrowBase = arrowStart + (1f - arrowStart) * springU
        val crossBase = crossStart + (1f - crossStart) * springU
        val arrowScale = ((arrowBase + (1f - arrowBase) * settleMix) + 0.045f * j * phase).coerceIn(0.24f, 1.09f + extra)
        val crossScale = ((crossBase + (1f - crossBase) * settleMix) - 0.038f * j * phase).coerceIn(0.30f, 1.07f + extra)
        val alpha = (elapsedMs / 90f).coerceIn(0f, 1f)
        return MenuBloomFrame(
            scaleX = if (verticalAxis) crossScale else arrowScale,
            scaleY = if (verticalAxis) arrowScale else crossScale,
            alpha = alpha,
            dropletMorph = 0f
        )
    }

    /**
     * HintView tooltip exit suction back toward arrow pivot (`200ms` cubic-bezier ease-in).
     */
    @JvmStatic
    @JvmOverloads
    fun computeHintExitFrame(
        elapsedMs: Float,
        verticalAxis: Boolean,
        reducedMotion: Boolean = false
    ): MenuBloomFrame {
        if (reducedMotion) {
            val dur = 140f
            if (elapsedMs >= dur) return MenuBloomFrame(0.90f, 0.90f, 0f, 0f)
            val p = (elapsedMs / dur).coerceIn(0f, 1f)
            val s = 1f - 0.10f * (p * p)
            return MenuBloomFrame(scaleX = s, scaleY = s, alpha = (1f - p).coerceIn(0f, 1f), dropletMorph = 0f)
        }
        if (elapsedMs <= 0f) return MenuBloomFrame(scaleX = 1f, scaleY = 1f, alpha = 1f, dropletMorph = 0f)
        if (elapsedMs >= HINT_EXIT_MS) {
            return MenuBloomFrame(
                scaleX = if (verticalAxis) 0.24f else 0.30f,
                scaleY = if (verticalAxis) 0.30f else 0.24f,
                alpha = 0f,
                dropletMorph = 0f
            )
        }

        val p = (elapsedMs / HINT_EXIT_MS.toFloat()).coerceIn(0f, 1f)
        val e = evaluateEaseInCubicBezier(p)
        val crossScale = (1f - 0.76f * e).coerceIn(0.24f, 1f)
        val arrowScale = (1f - 0.70f * e + 0.045f * sin(p * PI.toFloat())).coerceIn(0.24f, 1.05f)
        val alpha = (1f - ((e - 0.2f) / 0.8f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        return MenuBloomFrame(
            scaleX = if (verticalAxis) crossScale else arrowScale,
            scaleY = if (verticalAxis) arrowScale else crossScale,
            alpha = alpha,
            dropletMorph = 0f
        )
    }

    /**
     * Anisotropic jelly scale curves for `HintView2`'s `AnimatedFloat` (`showT` in `0..1`).
     */
    @JvmStatic
    @JvmOverloads
    fun computeHint2ScaleX(
        showT: Float,
        opening: Boolean,
        verticalAxis: Boolean,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): Float = computeHint2AxisScale(showT, opening, isArrowAxis = !verticalAxis, jellyStrength = jellyStrength)

    @JvmStatic
    @JvmOverloads
    fun computeHint2ScaleY(
        showT: Float,
        opening: Boolean,
        verticalAxis: Boolean,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): Float = computeHint2AxisScale(showT, opening, isArrowAxis = verticalAxis, jellyStrength = jellyStrength)

    private fun computeHint2AxisScale(
        showT: Float,
        opening: Boolean,
        isArrowAxis: Boolean,
        jellyStrength: Float
    ): Float {
        if (showT <= 0f) return 0.55f
        if (showT >= 1f) return 1f
        val j = jellyStrength.coerceIn(0f, 1.8f)
        val extra = (j - 1f).coerceAtLeast(0f) * 0.055f
        val p = showT.coerceIn(0f, 1f)
        return if (opening) {
            val base = 0.62f + 0.38f * (1f - (1f - p).pow(3f))
            if (isArrowAxis) {
                (base + 0.11f * j * p * sin(p * PI.toFloat())).coerceIn(0.55f, 1.08f + extra)
            } else {
                (base - 0.048f * j * sin(p * 2f * PI.toFloat()) * (1f - p)).coerceIn(0.55f, 1.06f + extra)
            }
        } else {
            val e = evaluateEaseInCubicBezier(1f - p)
            val factor = if (isArrowAxis) 0.34f else 0.42f
            (1f - factor * e).coerceIn(0.55f, 1f)
        }
    }

    /**
     * ReactionsContainerLayout liquid bloom enter (`380ms` underdamped spring).
     */
    @JvmStatic
    @JvmOverloads
    fun computeReactionsBloomFrame(
        elapsedMs: Float,
        reducedMotion: Boolean = false,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): MenuBloomFrame {
        if (reducedMotion) {
            if (elapsedMs >= REDUCED_MOTION_DURATION_MS) return MenuBloomFrame(1f, 1f, 1f, 0f)
            val p = (elapsedMs / REDUCED_MOTION_DURATION_MS).coerceIn(0f, 1f)
            val ease = 1f - (1f - p) * (1f - p)
            val s = 0.92f + 0.08f * ease
            return MenuBloomFrame(scaleX = s, scaleY = s, alpha = ease, dropletMorph = 0f)
        }
        if (elapsedMs <= 0f) return MenuBloomFrame(scaleX = 0.68f, scaleY = 0.58f, alpha = 0f, dropletMorph = 0f)
        if (elapsedMs >= REACTIONS_ENTER_MS) return MenuBloomFrame(scaleX = 1f, scaleY = 1f, alpha = 1f, dropletMorph = 0f)

        val j = jellyStrength.coerceIn(0f, 1.8f)
        val extra = (j - 1f).coerceAtLeast(0f) * 0.055f
        val normT = (elapsedMs / REACTIONS_ENTER_MS.toFloat()).coerceIn(0f, 1f)
        val springU = evaluateUnderdampedSpring(
            elapsedMs / 1000f,
            SPRING_STIFFNESS,
            effectiveDamping(SPRING_DAMPING, j),
            SPRING_MASS
        )
        val baseX = 0.68f + 0.32f * springU
        val baseY = 0.58f + 0.42f * springU
        val settleMix = normT.pow(4f)
        val taper = 1f - normT * normT * normT
        val phase = sin(normT * 2f * PI.toFloat()) * exp(-2.4f * normT) * taper
        val scaleX = ((baseX + (1f - baseX) * settleMix) - 0.040f * j * phase).coerceIn(0.66f, 1.07f + extra)
        val scaleY = ((baseY + (1f - baseY) * settleMix) + 0.052f * j * phase).coerceIn(0.56f, 1.09f + extra)
        val alpha = (elapsedMs / 90f).coerceIn(0f, 1f)
        return MenuBloomFrame(scaleX = scaleX, scaleY = scaleY, alpha = alpha, dropletMorph = 0f)
    }

    /**
     * BottomSheet dismiss jelly compression anchored to bottom-center edge.
     */
    @JvmStatic
    @JvmOverloads
    fun computeSheetDismissScaleX(
        progress: Float,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): Float {
        val j = jellyStrength.coerceIn(0f, 1.6f)
        if (j <= 0.001f) return 1f
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0f) return 1f
        val e = evaluateEaseInCubicBezier(p)
        return (1f - 0.048f * j * e).coerceIn(0.90f, 1f)
    }

    @JvmStatic
    @JvmOverloads
    fun computeSheetDismissScaleY(
        progress: Float,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): Float {
        val j = jellyStrength.coerceIn(0f, 1.6f)
        if (j <= 0.001f) return 1f
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0f) return 1f
        val e = evaluateEaseInCubicBezier(p)
        return (1f + 0.032f * j * sin(p * PI.toFloat()) - 0.040f * j * e).coerceIn(0.90f, 1.06f)
    }

    @JvmStatic
    fun applySheetDismissJelly(view: View?, progress: Float) {
        if (view == null) return
        val w = view.measuredWidth
        val h = view.measuredHeight
        if (w > 0 && h > 0) {
            view.pivotX = w * 0.5f
            view.pivotY = h.toFloat()
        }
        view.scaleX = computeSheetDismissScaleX(progress)
        view.scaleY = computeSheetDismissScaleY(progress)
    }

    /**
     * FragmentFloatingButton droplet bloom visibility curves (`factor` in `0..1`).
     */
    @JvmStatic
    @JvmOverloads
    fun computeFabBloomScaleX(
        factor: Float,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): Float {
        if (factor <= 0f) return 0.35f
        if (factor >= 1f) return 1f
        val j = jellyStrength.coerceIn(0f, 1.8f)
        val extra = (j - 1f).coerceAtLeast(0f) * 0.055f
        val f = factor.coerceIn(0f, 1f)
        val base = 0.35f + 0.65f * (1f - (1f - f).pow(2.4f))
        val wave = 0.055f * j * sin(f * 2f * PI.toFloat()) * (1f - f)
        return (base - wave).coerceIn(0.35f, 1.07f + extra)
    }

    @JvmStatic
    @JvmOverloads
    fun computeFabBloomScaleY(
        factor: Float,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): Float {
        if (factor <= 0f) return 0.35f
        if (factor >= 1f) return 1f
        val j = jellyStrength.coerceIn(0f, 1.8f)
        val extra = (j - 1f).coerceAtLeast(0f) * 0.055f
        val f = factor.coerceIn(0f, 1f)
        val base = 0.35f + 0.65f * (1f - (1f - f).pow(2.4f))
        val wave = 0.055f * j * sin(f * 2f * PI.toFloat()) * (1f - f)
        return (base + wave).coerceIn(0.35f, 1.07f + extra)
    }
}
