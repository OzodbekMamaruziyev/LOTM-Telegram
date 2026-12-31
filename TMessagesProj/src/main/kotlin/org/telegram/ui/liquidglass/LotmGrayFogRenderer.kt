package org.telegram.ui.liquidglass

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure JVM-testable particle state for Lord of the Mysteries "Gray Fog" dust motes.
 */
data class FogParticle(
    val x: Float,
    val y: Float,
    val radiusPx: Float,
    val alpha: Float
)

/**
 * Ethereal "Gray Fog" (Lord of the Mysteries) atmospheric particle & mystic astral halo renderer
 * for IntroActivity, ProfileActivity header, and the Liquid Glass live preview card.
 *
 * Zero allocations in hot draw paths except lightweight radial gradients for drifting clouds.
 */
object LotmGrayFogRenderer {

    private const val PARTICLE_COUNT = 18

    private val cloudPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val motePaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val haloPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    }
    private val haloRect by lazy(LazyThreadSafetyMode.NONE) { RectF() }

    @JvmStatic
    fun computeFogParticle(
        index: Int,
        timeSec: Float,
        width: Float,
        height: Float,
        dpr: Float
    ): FogParticle {
        val safeW = width.coerceAtLeast(1f)
        val safeH = height.coerceAtLeast(1f)
        val safeDpr = dpr.coerceAtLeast(1f)

        // Deterministic golden-ratio pseudo-random seeding
        val seedA = ((index * 0.6180339f) % 1f).let { if (it < 0f) it + 1f else it }
        val seedB = (((index + 3) * 0.3819660f) % 1f).let { if (it < 0f) it + 1f else it }
        val seedC = (((index + 7) * 0.7548777f) % 1f).let { if (it < 0f) it + 1f else it }

        val riseSpeed = 0.022f + seedB * 0.028f
        val yNorm = 1f - (((seedA + timeSec * riseSpeed) % 1f).let { if (it < 0f) it + 1f else it })
        val sway = sin(timeSec * (0.45f + seedC * 0.55f) + index * 1.9f) * 0.045f
        val xNorm = (seedB + sway).coerceIn(0.03f, 0.97f)

        val breath = (sin(timeSec * (0.8f + seedA * 0.9f) + index * 2.3f) * 0.5f + 0.5f)
        val edgeFade = (yNorm * 4f).coerceIn(0f, 1f) * ((1f - yNorm) * 4f).coerceIn(0f, 1f)
        val alpha = ((0.08f + 0.38f * breath) * (0.35f + 0.65f * edgeFade)).coerceIn(0.04f, 0.46f)
        val radiusPx = (1.1f + seedC * 2.1f) * safeDpr

        return FogParticle(
            x = xNorm * safeW,
            y = yNorm * safeH,
            radiusPx = radiusPx,
            alpha = alpha
        )
    }

    @JvmStatic
    @JvmOverloads
    fun drawGrayFog(
        canvas: Canvas,
        width: Float,
        height: Float,
        dpr: Float,
        isDark: Boolean,
        alphaMultiplier: Float = 1f,
        drawMysticHalo: Boolean = false,
        centerX: Float = width * 0.5f,
        centerY: Float = height * 0.5f,
        haloRadius: Float = minOf(width, height) * 0.34f
    ) {
        if (!LiquidGlassPreferences.enabled || !LiquidGlassPreferences.lotmGrayFogEnabled) return
        val aMult = alphaMultiplier.coerceIn(0f, 1f)
        if (aMult <= 0.01f || width <= 4f || height <= 4f) return

        val safeDpr = dpr.coerceAtLeast(1f)
        val timeSec = SystemClock.uptimeMillis() / 1000f
        val pxShift = LiquidGlassGyroController.tiltX() * 14f * safeDpr
        val pyShift = LiquidGlassGyroController.tiltY() * 10f * safeDpr

        // 3 layered drifting pale silver-gray ethereal fog clouds
        for (c in 0 until 3) {
            val phase = c * 2.1f
            val driftX = sin(timeSec * (0.18f + c * 0.07f) + phase) * width * 0.16f + pxShift * (0.6f + c * 0.3f)
            val driftY = cos(timeSec * (0.14f + c * 0.05f) + phase) * height * 0.10f + pyShift * (0.5f + c * 0.2f)
            val cx = width * (0.28f + c * 0.22f) + driftX
            val cy = height * (0.36f + (c % 2) * 0.26f) + driftY
            val rad = maxOf(width, height) * (0.40f + c * 0.08f)
            val cloudAlpha = ((if (isDark) 42 else 52) * aMult * (1f - c * 0.16f)).toInt().coerceIn(0, 72)
            val tintR = if (isDark) 172 else 208
            val tintG = if (isDark) 184 else 216
            val tintB = if (isDark) 204 else 230
            cloudPaint.shader = RadialGradient(
                cx, cy, rad.coerceAtLeast(4f),
                intArrayOf(
                    Color.argb(cloudAlpha, tintR, tintG, tintB),
                    Color.argb((cloudAlpha * 0.35f).toInt(), tintR, tintG, tintB),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, rad, cloudPaint)
        }
        cloudPaint.shader = null

        // Subtle rotating LOTM mystic astral double-arc halo around emblem / avatar
        if (drawMysticHalo && haloRadius > 8f) {
            val rotDeg = (timeSec * 8f) % 360f
            val rOuter = haloRadius + sin(timeSec * 0.9f) * 2.5f * safeDpr
            val rInner = haloRadius * 0.86f
            val haloAlpha = ((if (isDark) 96 else 74) * aMult).toInt().coerceIn(0, 140)

            haloPaint.strokeWidth = 1.2f * safeDpr
            haloRect.set(centerX - rOuter, centerY - rOuter, centerX + rOuter, centerY + rOuter)
            // Pale astral silver-gold arc
            haloPaint.color = Color.argb(haloAlpha, 224, 212, 184)
            canvas.drawArc(haloRect, rotDeg, 96f, false, haloPaint)
            canvas.drawArc(haloRect, rotDeg + 180f, 84f, false, haloPaint)

            // Faint crimson-moon outer whisper arc
            haloPaint.strokeWidth = 0.9f * safeDpr
            haloRect.set(centerX - rInner, centerY - rInner, centerX + rInner, centerY + rInner)
            haloPaint.color = Color.argb((haloAlpha * 0.62f).toInt(), 214, 118, 128)
            canvas.drawArc(haloRect, -rotDeg * 1.25f + 45f, 68f, false, haloPaint)
            canvas.drawArc(haloRect, -rotDeg * 1.25f + 225f, 52f, false, haloPaint)

            // Orbiting starlight specks along outer halo
            val orbitRad = (rotDeg * PI.toFloat() / 180f)
            motePaint.color = Color.argb((haloAlpha * 1.2f).toInt().coerceIn(0, 210), 245, 236, 206)
            canvas.drawCircle(centerX + cos(orbitRad) * rOuter, centerY + sin(orbitRad) * rOuter, 1.8f * safeDpr, motePaint)
            canvas.drawCircle(centerX - cos(orbitRad) * rOuter, centerY - sin(orbitRad) * rOuter, 1.4f * safeDpr, motePaint)
        }

        // 18 upward-drifting ethereal Gray Fog dust motes
        for (i in 0 until PARTICLE_COUNT) {
            val p = computeFogParticle(i, timeSec, width, height, safeDpr)
            val moteAlpha = (p.alpha * aMult * 255f).toInt().coerceIn(0, 145)
            val mx = (p.x + pxShift * 0.45f * (0.4f + (i % 3) * 0.3f))
            val my = (p.y + pyShift * 0.35f)
            val warm = (i % 5 == 0)
            motePaint.color = if (warm) {
                Color.argb(moteAlpha, 238, 224, 192)
            } else {
                Color.argb(moteAlpha, if (isDark) 216 else 188, if (isDark) 226 else 200, if (isDark) 240 else 218)
            }
            canvas.drawCircle(mx, my, p.radiusPx, motePaint)
        }
    }
}
