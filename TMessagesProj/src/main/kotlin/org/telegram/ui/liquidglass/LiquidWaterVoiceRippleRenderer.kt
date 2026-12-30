package org.telegram.ui.liquidglass

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Water-glass acoustic ripple & 3D Liquid Glass orb renderer for Telegram's voice recording button.
 *
 * - API 33+ hardware-accelerated Canvas: renders `VOICE_LIQUID_RIPPLE_AGSL` (standalone, zero
 *   `uniform shader`) with travelling concentric water-glass rings, harmonic distortion, caustics,
 *   and chromatic R/G/B crest dispersion driven by voice amplitude & instantaneous tone delta energy.
 * - API 23–32 & software Canvas: smoothly falls back to organic concentric phase-propagating
 *   water-glass rings with specular crest arcs and soft underwater glow (zero crashes).
 */
class LiquidWaterVoiceRippleRenderer private constructor() {

    companion object {
        @JvmStatic
        internal fun shouldUseAgsl(
            sdkInt: Int,
            isHardwareAccelerated: Boolean,
            agslAllowed: Boolean
        ): Boolean = sdkInt >= Build.VERSION_CODES.TIRAMISU && isHardwareAccelerated && agslAllowed

        private var agslAllowed = true
        private var cachedShader: Shader? = null
        private var lastFrameUptimeMs = 0L
        private var timeSec = 0f
        private var smoothedAmp = 0f
        private var prevRawAmp = 0f
        private var toneEnergy = 0f

        private val shaderPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
        private val ringGlowPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
        private val ringStrokePaint by lazy(LazyThreadSafetyMode.NONE) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        }
        private val orbBodyPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
        private val orbCausticPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
        private val orbSheenPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
        private val orbRimPaint by lazy(LazyThreadSafetyMode.NONE) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
            }
        }
        private val wavePath by lazy(LazyThreadSafetyMode.NONE) { Path() }
        private val ovalTmp by lazy(LazyThreadSafetyMode.NONE) { RectF() }

        private fun stepSimulation(rawAmplitude: Float, bigWaveAmp: Float, tinyWaveAmp: Float) {
            val now = SystemClock.uptimeMillis()
            val dt = if (lastFrameUptimeMs == 0L) {
                0.016f
            } else {
                ((now - lastFrameUptimeMs) / 1000f).coerceIn(0.004f, 0.05f)
            }
            lastFrameUptimeMs = now

            val combined = maxOf(rawAmplitude, bigWaveAmp * 0.9f, tinyWaveAmp * 0.85f).coerceIn(0f, 1f)
            val delta = abs(combined - prevRawAmp)
            prevRawAmp = combined
            // Boost tone energy on sudden voice pitch/volume changes so new water rings pulse out
            toneEnergy = (toneEnergy * (1f - dt * 3.8f) + delta * 5.2f + combined * dt * 1.4f).coerceIn(0f, 1f)
            smoothedAmp += (combined - smoothedAmp) * (dt * 12f).coerceIn(0.08f, 0.65f)
            timeSec += dt * (1.0f + smoothedAmp * 0.85f + toneEnergy * 0.65f)
            if (timeSec > 10000f) {
                timeSec -= 10000f
            }
        }

        @JvmStatic
        fun drawVoiceRipples(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            baseRadius: Float,
            amplitude: Float,
            bigWaveAmp: Float,
            tinyWaveAmp: Float,
            accentColor: Int,
            enterAlpha: Float,
            isDark: Boolean,
            dpr: Float
        ) {
            if (baseRadius <= 4f || enterAlpha <= 0.01f) return
            val waterScale = LiquidGlassPreferences.effectiveWaterIntensity()
            if (waterScale <= 0.01f) return
            stepSimulation(amplitude * waterScale.coerceAtMost(1.35f), bigWaveAmp * waterScale.coerceAtMost(1.35f), tinyWaveAmp * waterScale.coerceAtMost(1.35f))
            val safeDpr = dpr.coerceAtLeast(1f)
            val alpha = (enterAlpha * waterScale).coerceIn(0f, 1.35f)
            val alphaClamped = alpha.coerceIn(0f, 1f)
            val maxR = baseRadius * 2.55f

            val hw = canvas.isHardwareAccelerated
            var shaderDrawn = false
            if (shouldUseAgsl(Build.VERSION.SDK_INT, hw, agslAllowed)) {
                val rs = (cachedShader as? RuntimeShader) ?: runCatching {
                    RuntimeShader(LiquidGlassShaders.VOICE_LIQUID_RIPPLE_AGSL).also { cachedShader = it }
                }.getOrNull()

                if (rs != null) {
                    shaderDrawn = runCatching {
                        val size = maxR * 2f
                        rs.setFloatUniform(VoiceLiquidRippleUniforms.SIZE, size, size)
                        rs.setFloatUniform(VoiceLiquidRippleUniforms.CENTER, cx, cy)
                        rs.setFloatUniform(VoiceLiquidRippleUniforms.DPR, safeDpr)
                        rs.setFloatUniform(VoiceLiquidRippleUniforms.TIME, timeSec)
                        rs.setFloatUniform(VoiceLiquidRippleUniforms.AMPLITUDE, smoothedAmp)
                        rs.setFloatUniform(VoiceLiquidRippleUniforms.ENERGY, toneEnergy)
                        rs.setFloatUniform(VoiceLiquidRippleUniforms.BASE_RADIUS, baseRadius)
                        rs.setFloatUniform(
                            VoiceLiquidRippleUniforms.ACCENT_COLOR,
                            Color.red(accentColor) / 255f,
                            Color.green(accentColor) / 255f,
                            Color.blue(accentColor) / 255f,
                            1f
                        )
                        rs.setFloatUniform(VoiceLiquidRippleUniforms.IS_DARK, if (isDark) 1f else 0f)
                        rs.setFloatUniform(VoiceLiquidRippleUniforms.ALPHA, alphaClamped)
                        shaderPaint.shader = rs
                        shaderPaint.alpha = 255
                        canvas.drawCircle(cx, cy, maxR, shaderPaint)
                        shaderPaint.shader = null
                    }.onFailure {
                        agslAllowed = false
                        cachedShader = null
                        shaderPaint.shader = null
                    }.isSuccess
                }
            }

            // Always layer crisp organic water-glass rings (acts as full fallback on API 23-32 / SW canvas,
            // and adds razor-sharp meniscus glints over the AGSL caustics on API 33+).
            val ringWeight = if (shaderDrawn) 0.52f else 1.0f
            val waterTint = ColorUtils.blendARGB(accentColor, Color.rgb(175, 232, 255), 0.45f)

            // Soft underwater radial aura
            val glowR = baseRadius * (1.58f + 0.55f * smoothedAmp + 0.25f * toneEnergy)
            val auraA = ((0.18f + 0.26f * smoothedAmp + 0.14f * toneEnergy) * alpha * ringWeight).coerceIn(0f, 0.55f)
            ringGlowPaint.shader = RadialGradient(
                cx, cy, glowR,
                intArrayOf(
                    ColorUtils.setAlphaComponent(waterTint, (auraA * 255).toInt()),
                    ColorUtils.setAlphaComponent(accentColor, (auraA * 0.45f * 255).toInt()),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.45f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, glowR, ringGlowPaint)
            ringGlowPaint.shader = null

            // 3 phase-propagating organic water-glass wave rings
            val segments = 48
            for (i in 0 until 3) {
                val p = ((timeSec * (0.48f + 0.22f * toneEnergy) + i / 3f) % 1f)
                val ringRadius = baseRadius * (1.02f + p * (0.95f + 0.58f * smoothedAmp + 0.22f * toneEnergy))
                val fade = (1f - p) * (1f - p * 0.35f) * alpha * ringWeight
                if (fade <= 0.015f) continue

                wavePath.reset()
                val wobbleMag = baseRadius * (0.032f + 0.075f * smoothedAmp + 0.055f * toneEnergy)
                val phaseOffset = i * 2.1f
                for (s in 0..segments) {
                    val theta = (s.toFloat() / segments.toFloat()) * (2f * PI.toFloat())
                    val harmonic =
                        sin(theta * 3f + timeSec * 3.4f + phaseOffset) * 0.48f +
                            cos(theta * 5f - timeSec * 4.8f + phaseOffset * 0.7f) * 0.32f +
                            sin(theta * 2f + timeSec * 2.6f) * 0.20f
                    val r = ringRadius + harmonic * wobbleMag * (0.55f + 0.45f * p)
                    val px = cx + cos(theta) * r
                    val py = cy + sin(theta) * r
                    if (s == 0) wavePath.moveTo(px, py) else wavePath.lineTo(px, py)
                }
                wavePath.close()

                val strokeW = (1.15f + (1f - p) * 1.45f + smoothedAmp * 1.35f) * safeDpr
                ringStrokePaint.strokeWidth = strokeW
                ringStrokePaint.shader = LinearGradient(
                    cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius,
                    intArrayOf(
                        Color.argb((fade * 215).toInt().coerceIn(0, 255), 255, 255, 255),
                        ColorUtils.setAlphaComponent(waterTint, (fade * 145).toInt().coerceIn(0, 255)),
                        Color.argb((fade * 165).toInt().coerceIn(0, 255), 205, 240, 255)
                    ),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawPath(wavePath, ringStrokePaint)
                ringStrokePaint.shader = null
            }
        }

        @JvmStatic
        fun drawLiquidGlassVoiceOrb(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            radius: Float,
            baseColor: Int,
            amplitude: Float,
            alpha: Float
        ) {
            if (radius <= 1f || alpha <= 0.01f) return
            val a = alpha.coerceIn(0f, 1f)
            val amp = amplitude.coerceIn(0f, 1f)

            // 3D translucent glass sphere body
            val topLight = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(baseColor, Color.WHITE, 0.24f + 0.14f * amp),
                (a * 0.94f * 255).toInt().coerceIn(0, 255)
            )
            val midTone = ColorUtils.setAlphaComponent(baseColor, (a * 0.90f * 255).toInt().coerceIn(0, 255))
            val deepEdge = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(baseColor, Color.BLACK, 0.24f),
                (a * 0.96f * 255).toInt().coerceIn(0, 255)
            )
            orbBodyPaint.shader = RadialGradient(
                cx - radius * 0.20f,
                cy - radius * 0.28f,
                radius * 1.15f,
                intArrayOf(topLight, midTone, deepEdge),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radius, orbBodyPaint)
            orbBodyPaint.shader = null

            // Internal voice-reactive caustic water-light glow
            val causticBoost = 0.20f + 0.45f * amp + 0.20f * toneEnergy
            val shiftX = sin(timeSec * 2.8f) * radius * 0.12f * (0.4f + amp)
            val shiftY = cos(timeSec * 2.1f) * radius * 0.10f * (0.4f + amp)
            orbCausticPaint.shader = RadialGradient(
                cx + shiftX,
                cy + radius * 0.22f + shiftY,
                radius * (0.72f + 0.22f * amp),
                intArrayOf(
                    Color.argb((causticBoost * a * 185).toInt().coerceIn(0, 200), 220, 246, 255),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radius * 0.96f, orbCausticPaint)
            orbCausticPaint.shader = null

            // Curved upper meniscus specular reflection
            ovalTmp.set(cx - radius * 0.64f, cy - radius * 0.82f, cx + radius * 0.64f, cy - radius * 0.06f)
            orbSheenPaint.shader = LinearGradient(
                cx, ovalTmp.top, cx, ovalTmp.bottom,
                intArrayOf(
                    Color.argb(((0.68f + 0.16f * amp) * a * 255).toInt().coerceIn(0, 255), 255, 255, 255),
                    Color.argb(0, 255, 255, 255)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawOval(ovalTmp, orbSheenPaint)
            orbSheenPaint.shader = null

            // Crisp Fresnel outer rim stroke
            val rimW = (radius * 0.065f).coerceIn(1.5f, 3.6f)
            orbRimPaint.strokeWidth = rimW
            orbRimPaint.shader = LinearGradient(
                cx, cy - radius, cx, cy + radius,
                intArrayOf(
                    Color.argb((a * 238).toInt().coerceIn(0, 255), 255, 255, 255),
                    Color.argb((a * 72).toInt().coerceIn(0, 255), 195, 235, 255),
                    Color.argb((a * 165).toInt().coerceIn(0, 255), 255, 255, 255)
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, (radius - rimW * 0.5f).coerceAtLeast(1f), orbRimPaint)
            orbRimPaint.shader = null
        }
    }
}
