package org.telegram.ui.liquidglass

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.sin

/**
 * Floating iOS "Dynamic Island" crystal capsule helper for Telegram's in-app mini audio player,
 * live location bar, and active voice/group call banner (`FragmentContextView`).
 *
 * Pure JVM-testable animation math + allocation-free Canvas drawing.
 */
object LiquidGlassDynamicIslandHelper {

    private val capsuleRect by lazy(LazyThreadSafetyMode.NONE) { RectF() }
    private val shadowRect by lazy(LazyThreadSafetyMode.NONE) { RectF() }
    private val progressRect by lazy(LazyThreadSafetyMode.NONE) { RectF() }
    private val barRect by lazy(LazyThreadSafetyMode.NONE) { RectF() }
    private val clipPath by lazy(LazyThreadSafetyMode.NONE) { Path() }

    private val shadowPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private var lastShadowBlur = -1f

    private val auraPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    }
    private val eqPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val progressPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val headDotPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }

    @JvmStatic
    fun computeEqualizerBarHeight(
        barIndex: Int,
        timeSec: Float,
        isPlaying: Boolean
    ): Float {
        if (!isPlaying) return 0.22f
        val idx = barIndex.coerceIn(0, 3)
        val speed = when (idx) {
            0 -> 5.2f
            1 -> 6.8f
            2 -> 5.9f
            else -> 4.7f
        }
        val phase = idx * 1.45f
        val primary = (sin(timeSec * speed + phase) * 0.5f + 0.5f)
        val secondary = (sin(timeSec * (speed * 0.63f) - phase * 0.7f) * 0.5f + 0.5f)
        return (0.18f + 0.82f * (primary * 0.68f + secondary * 0.32f)).coerceIn(0.18f, 1.0f)
    }

    @JvmStatic
    @JvmOverloads
    fun computeMorphScale(
        elapsedMs: Long,
        durationMs: Long = 380L
    ): Float {
        if (elapsedMs < 0L || elapsedMs >= durationMs || durationMs <= 0L) return 1.0f
        val t = (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        val envelope = (1f - t) * (1f - t)
        val pulse = sin(t * PI.toFloat() * 1.35f)
        return (1.0f + 0.032f * pulse * envelope).coerceIn(0.985f, 1.036f)
    }

    @JvmStatic
    @JvmOverloads
    fun drawCapsuleBackground(
        canvas: Canvas,
        width: Int,
        height: Int,
        accentColor: Int,
        isDark: Boolean,
        isPlaying: Boolean,
        isCall: Boolean,
        morphElapsedMs: Long,
        rippleX: Float,
        rippleY: Float,
        rippleElapsedMs: Long,
        dpr: Float
    ) {
        if (width <= 8 || height <= 8) return
        val safeDpr = dpr.coerceAtLeast(1f)
        val insetX = 8f * safeDpr
        val insetY = 2.5f * safeDpr
        if (width - insetX * 2f <= 4f || height - insetY * 2f <= 4f) return

        capsuleRect.set(insetX, insetY, width - insetX, height - insetY)
        val radius = capsuleRect.height() * 0.5f

        // Soft ambient floating shadow below the Dynamic Island capsule
        val blurPx = (4.5f * safeDpr).coerceAtLeast(1f)
        if (kotlin.math.abs(blurPx - lastShadowBlur) > 0.3f) {
            shadowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            lastShadowBlur = blurPx
        }
        shadowRect.set(capsuleRect)
        shadowRect.offset(0f, 2.2f * safeDpr)
        shadowPaint.color = Color.argb(if (isDark) 110 else 48, 0, 0, 0)
        canvas.drawRoundRect(shadowRect, radius, radius, shadowPaint)

        // Crystal obsidian/pearl capsule glass body with gyro-reactive specular highlight
        val baseTint = when {
            isCall -> ColorUtils.blendARGB(if (isDark) Color.rgb(18, 36, 32) else Color.rgb(225, 248, 238), accentColor, 0.22f)
            isDark -> Color.argb(214, 18, 22, 30)
            else -> Color.argb(228, 244, 248, 255)
        }
        LiquidGlassPaintHelper.drawGlassRoundRect(
            canvas,
            capsuleRect,
            radius,
            baseTint,
            1f,
            false,
            true
        )

        // Animated iridescent rim aura while audio is playing or a call is active
        if (isPlaying || isCall) {
            val timeSec = SystemClock.uptimeMillis() / 1000f
            val shift = (sin(timeSec * 1.9f) * 0.5f + 0.5f)
            val strokeW = 1.25f * safeDpr
            val half = strokeW * 0.5f
            shadowRect.set(capsuleRect.left + half, capsuleRect.top + half, capsuleRect.right - half, capsuleRect.bottom - half)
            val auraA = (if (isDark) 132 else 112)
            val c1 = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(accentColor, Color.rgb(92, 225, 255), 0.45f),
                auraA
            )
            val c2 = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(accentColor, Color.rgb(186, 128, 255), 0.40f),
                (auraA * 0.65f).toInt()
            )
            val gradX = capsuleRect.left + capsuleRect.width() * (0.15f + 0.70f * shift)
            auraPaint.strokeWidth = strokeW
            auraPaint.shader = LinearGradient(
                gradX - capsuleRect.width() * 0.45f,
                capsuleRect.top,
                gradX + capsuleRect.width() * 0.45f,
                capsuleRect.bottom,
                intArrayOf(Color.TRANSPARENT, c1, c2, Color.TRANSPARENT),
                floatArrayOf(0f, 0.35f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(shadowRect, (radius - half).coerceAtLeast(1f), (radius - half).coerceAtLeast(1f), auraPaint)
            auraPaint.shader = null
        }

        // Clipped water touch ripple on tap
        val rippleP = LiquidGlassPaintHelper.computeRippleProgress(rippleElapsedMs, 440L)
        if (rippleP > 0f && rippleP < 1f) {
            clipPath.reset()
            clipPath.addRoundRect(capsuleRect, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            LiquidGlassPaintHelper.drawWaterTouchRipple(
                canvas,
                rippleX,
                rippleY,
                capsuleRect.height() * 2.4f,
                rippleP,
                accentColor,
                isDark,
                0.85f
            )
            canvas.restore()
        }
    }

    @JvmStatic
    fun drawEqualizerAndLiquidProgress(
        canvas: Canvas,
        width: Int,
        height: Int,
        progress: Float,
        accentColor: Int,
        isDark: Boolean,
        isPlaying: Boolean,
        dpr: Float,
        rightReservePx: Float
    ) {
        if (width <= 8 || height <= 8) return
        val safeDpr = dpr.coerceAtLeast(1f)
        val insetX = 8f * safeDpr
        val insetY = 2.5f * safeDpr
        capsuleRect.set(insetX, insetY, width - insetX, height - insetY)
        val radius = capsuleRect.height() * 0.5f

        val timeSec = SystemClock.uptimeMillis() / 1000f
        val barTint = ColorUtils.blendARGB(accentColor, Color.rgb(122, 232, 255), if (isDark) 0.42f else 0.25f)

        // 4 organic rounded liquid equalizer bars tucked cleanly before rightReservePx
        val barW = 2.4f * safeDpr
        val barGap = 2.2f * safeDpr
        val eqTotalW = barW * 4f + barGap * 3f
        val eqRight = (capsuleRect.right - rightReservePx).coerceAtLeast(capsuleRect.left + eqTotalW + 24f * safeDpr)
        val eqLeft = eqRight - eqTotalW
        if (eqLeft > capsuleRect.left + 84f * safeDpr) {
            val maxBarH = (capsuleRect.height() * 0.44f).coerceIn(8f * safeDpr, 16f * safeDpr)
            val centerY = capsuleRect.centerY()
            eqPaint.color = ColorUtils.setAlphaComponent(barTint, if (isPlaying) 235 else 135)
            for (i in 0 until 4) {
                val hFrac = computeEqualizerBarHeight(i, timeSec, isPlaying)
                val barH = maxBarH * hFrac
                val x = eqLeft + i * (barW + barGap)
                barRect.set(x, centerY - barH * 0.5f, x + barW, centerY + barH * 0.5f)
                canvas.drawRoundRect(barRect, barW * 0.5f, barW * 0.5f, eqPaint)
            }
        }

        // Clipped glowing liquid progress ribbon along the capsule bottom inner edge
        val p = progress.coerceIn(0f, 1f)
        if (p > 0.002f) {
            clipPath.reset()
            clipPath.addRoundRect(capsuleRect, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)

            val trackH = 2.6f * safeDpr
            val trackL = capsuleRect.left + 12f * safeDpr
            val trackR = capsuleRect.right - 12f * safeDpr
            val trackW = (trackR - trackL).coerceAtLeast(1f)
            val headX = trackL + trackW * p
            val trackB = capsuleRect.bottom - 1.5f * safeDpr
            val trackT = trackB - trackH

            progressRect.set(trackL, trackT, headX, trackB)
            progressPaint.shader = LinearGradient(
                trackL, trackT, headX.coerceAtLeast(trackL + 1f), trackT,
                intArrayOf(
                    ColorUtils.setAlphaComponent(accentColor, 200),
                    ColorUtils.setAlphaComponent(barTint, 255)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(progressRect, trackH * 0.5f, trackH * 0.5f, progressPaint)
            progressPaint.shader = null

            // Specular meniscus droplet head
            headDotPaint.color = Color.argb(235, 255, 255, 255)
            canvas.drawCircle(headX, (trackT + trackB) * 0.5f, trackH * 0.72f, headDotPaint)
            canvas.restore()
        }
    }
}
