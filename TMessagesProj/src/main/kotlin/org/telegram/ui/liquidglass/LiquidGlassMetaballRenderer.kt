package org.telegram.ui.liquidglass

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.core.graphics.ColorUtils
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Dual-path, allocation-free liquid metaball bridge renderer connecting two glass droplets
 * (voice record → lock pill, Story FAB ↔ Compose FAB, Pull-to-Archive droplet, Swipe-to-Reply).
 *
 * - API 33+ hardware Canvas: executes standalone `LIQUID_GLASS_OPTICAL_STANDALONE_AGSL`
 *   (zero `uniform shader` — 100% safe for `Paint.shader`, wrapped in `runCatching`).
 * - API 23–32 / software Canvas: smooth concave cubic Bezier meniscus bridge with crisp
 *   specular rim highlights.
 */
object LiquidGlassMetaballRenderer {

    private var agslAllowed = true
    private var cachedShader: Shader? = null

    private val shaderPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val fillPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val rimPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    }
    private val bridgePath by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val edgePathA by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val edgePathB by lazy(LazyThreadSafetyMode.NONE) { Path() }

    @JvmStatic
    fun shouldUseAgsl(
        sdkInt: Int,
        isHardwareAccelerated: Boolean,
        agslAllowed: Boolean
    ): Boolean = sdkInt >= Build.VERSION_CODES.TIRAMISU && isHardwareAccelerated && agslAllowed

    @JvmStatic
    fun computeBridgeStrength(
        centerDistPx: Float,
        r1Px: Float,
        r2Px: Float,
        maxGapPx: Float
    ): Float {
        if (maxGapPx <= 0.5f || r1Px <= 0.5f || r2Px <= 0.5f) return 0f
        val gap = centerDistPx - (r1Px + r2Px)
        if (gap >= maxGapPx) return 0f
        if (gap <= 0f) return 1f
        val t = 1f - (gap / maxGapPx).coerceIn(0f, 1f)
        // Smooth cubic tension curve so the liquid neck pinches organically right before snapping
        return (t * t * (3f - 2f * t)).coerceIn(0f, 1f)
    }

    @JvmStatic
    @JvmOverloads
    fun drawLiquidBridge(
        canvas: Canvas,
        x1: Float,
        y1: Float,
        r1: Float,
        x2: Float,
        y2: Float,
        r2: Float,
        maxGapPx: Float,
        tintColor: Int,
        isDark: Boolean,
        dpr: Float,
        alpha: Float = 1f
    ) {
        if (!LiquidGlassPreferences.enabled || !LiquidGlassPreferences.metaballAnimationsEnabled) return
        val safeAlpha = alpha.coerceIn(0f, 1f)
        if (safeAlpha <= 0.01f || r1 <= 1f || r2 <= 1f) return

        val dx = x2 - x1
        val dy = y2 - y1
        val dist = hypot(dx, dy)
        val strength = computeBridgeStrength(dist, r1, r2, maxGapPx)
        if (strength <= 0.02f || dist <= 0.5f) return

        val safeDpr = dpr.coerceAtLeast(1f)
        val dirX = dx / dist
        val dirY = dy / dist
        val perpX = -dirY
        val perpY = dirX

        val ux = (r1 + r2) * 0.5f
        val midX = (x1 + x2) * 0.5f
        val midY = (y1 + y2) * 0.5f
        val pinchHalf = ((r1.coerceAtMost(r2)) * (0.14f + 0.68f * strength)).coerceAtLeast(1.2f)

        // Tangent anchor points along circle 1 and circle 2
        val spread = 0.58f + 0.24f * strength
        val a1x = x1 + dirX * (r1 * cos(spread)) + perpX * (r1 * sin(spread))
        val a1y = y1 + dirY * (r1 * cos(spread)) + perpY * (r1 * sin(spread))
        val b1x = x1 + dirX * (r1 * cos(spread)) - perpX * (r1 * sin(spread))
        val b1y = y1 + dirY * (r1 * cos(spread)) - perpY * (r1 * sin(spread))

        val a2x = x2 - dirX * (r2 * cos(spread)) + perpX * (r2 * sin(spread))
        val a2y = y2 - dirY * (r2 * cos(spread)) + perpY * (r2 * sin(spread))
        val b2x = x2 - dirX * (r2 * cos(spread)) - perpX * (r2 * sin(spread))
        val b2y = y2 - dirY * (r2 * cos(spread)) - perpY * (r2 * sin(spread))

        val ctrlAx = midX + perpX * pinchHalf
        val ctrlAy = midY + perpY * pinchHalf
        val ctrlBx = midX - perpX * pinchHalf
        val ctrlBy = midY - perpY * pinchHalf

        val c1AnchorAx = x1 + dirX * (r1 * 0.92f) + perpX * (pinchHalf * 0.95f)
        val c1AnchorAy = y1 + dirY * (r1 * 0.92f) + perpY * (pinchHalf * 0.95f)
        val c2AnchorAx = x2 - dirX * (r2 * 0.92f) + perpX * (pinchHalf * 0.95f)
        val c2AnchorAy = y2 - dirY * (r2 * 0.92f) + perpY * (pinchHalf * 0.95f)

        val c1AnchorBx = x1 + dirX * (r1 * 0.92f) - perpX * (pinchHalf * 0.95f)
        val c1AnchorBy = y1 + dirY * (r1 * 0.92f) - perpY * (pinchHalf * 0.95f)
        val c2AnchorBx = x2 - dirX * (r2 * 0.92f) - perpX * (pinchHalf * 0.95f)
        val c2AnchorBy = y2 - dirY * (r2 * 0.92f) - perpY * (pinchHalf * 0.95f)

        bridgePath.reset()
        bridgePath.moveTo(a1x, a1y)
        bridgePath.cubicTo(
            (a1x + ctrlAx) * 0.5f, (a1y + ctrlAy) * 0.5f,
            (a2x + ctrlAx) * 0.5f, (a2y + ctrlAy) * 0.5f,
            a2x, a2y
        )
        bridgePath.lineTo(b2x, b2y)
        bridgePath.cubicTo(
            (b2x + ctrlBx) * 0.5f, (b2y + ctrlBy) * 0.5f,
            (b1x + ctrlBx) * 0.5f, (b1y + ctrlBy) * 0.5f,
            b1x, b1y
        )
        bridgePath.close()

        // Slight inward offset for optical specular edge lines along the pinched neck
        edgePathA.reset()
        edgePathA.moveTo(a1x, a1y)
        edgePathA.cubicTo(c1AnchorAx, c1AnchorAy, c2AnchorAx, c2AnchorAy, a2x, a2y)

        edgePathB.reset()
        edgePathB.moveTo(b1x, b1y)
        edgePathB.cubicTo(c1AnchorBx, c1AnchorBy, c2AnchorBx, c2AnchorBy, b2x, b2y)

        val pad = maxOf(r1, r2) * 0.65f + 12f * safeDpr
        val left = minOf(x1 - r1, x2 - r2) - pad
        val top = minOf(y1 - r1, y2 - r2) - pad
        val right = maxOf(x1 + r1, x2 + r2) + pad
        val bottom = maxOf(y1 + r1, y2 + r2) + pad
        val boxW = (right - left).coerceAtLeast(2f)
        val boxH = (bottom - top).coerceAtLeast(2f)

        val rimScale = LiquidGlassPreferences.effectiveSpecularStrength().coerceIn(0.25f, 1.4f)
        val glassAlpha = (LiquidGlassPreferences.computeCrystalTintAlpha(isDark) * 0.95f + 0.16f) * safeAlpha * strength

        var agslDrawn = false
        if (shouldUseAgsl(Build.VERSION.SDK_INT, canvas.isHardwareAccelerated, agslAllowed)) {
            val rs = (cachedShader as? RuntimeShader) ?: runCatching {
                RuntimeShader(LiquidGlassShaders.LIQUID_GLASS_OPTICAL_STANDALONE_AGSL).also { cachedShader = it }
            }.getOrNull()

            if (rs != null) {
                agslDrawn = runCatching {
                    val s0cx = x1 - left
                    val s0cy = y1 - top
                    val s1cx = x2 - left
                    val s1cy = y2 - top
                    val smoothK = (18f + 26f * strength) * safeDpr
                    val lx = LiquidGlassGyroController.lightDirX()
                    val ly = LiquidGlassGyroController.lightDirY()
                    val tintA = (glassAlpha * 0.85f).coerceIn(0.10f, 0.72f)
                    val blendedTint = ColorUtils.blendARGB(tintColor, if (isDark) Color.rgb(185, 224, 255) else Color.WHITE, if (isDark) 0.30f else 0.45f)

                    rs.setFloatUniform(LiquidGlassOpticalUniforms.SIZE, boxW, boxH)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.ORIGIN, left, top)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.DPR, safeDpr)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_0, s0cx, s0cy, r1 * 2f, r1 * 2f)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_1, s1cx, s1cy, r2 * 2f, r2 * 2f)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_2, s0cx, s0cy, r1 * 2f, r1 * 2f)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_RADII, r1, r2, r1)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_COUNT, 2f)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.SMOOTH_K, smoothK)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.TOUCH_POSITION, midX - left, midY - top)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.TOUCH_INTENSITY, (strength * 0.70f).coerceIn(0f, 1f))
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.THICKNESS, (12f + 6f * strength))
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.REFRACTIVE_INDEX, 1.32f)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.CHROMATIC_ABERRATION, if (isDark) 0.38f else 0.30f)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.LIGHT_DIRECTION, lx, ly)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.LIGHT_INTENSITY, (if (isDark) 1.0f else 0.90f) * rimScale)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.FRESNEL_STRENGTH, 0.95f * rimScale)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.EDGE_ABSORPTION, 0.12f)
                    rs.setFloatUniform(LiquidGlassOpticalUniforms.SATURATION, 1.35f)
                    rs.setFloatUniform(
                        LiquidGlassOpticalUniforms.GLASS_COLOR,
                        Color.red(blendedTint) / 255f,
                        Color.green(blendedTint) / 255f,
                        Color.blue(blendedTint) / 255f,
                        tintA
                    )
                    shaderPaint.shader = rs
                    shaderPaint.alpha = (safeAlpha * 255f).toInt().coerceIn(0, 255)
                    canvas.save()
                    canvas.clipRect(left, top, right, bottom)
                    canvas.drawRect(left, top, right, bottom, shaderPaint)
                    canvas.restore()
                    shaderPaint.shader = null
                }.onFailure {
                    agslAllowed = false
                    cachedShader = null
                    shaderPaint.shader = null
                }.isSuccess
            }
        }

        // Translucent meniscus body (full fallback on API 23-32 / SW canvas, soft depth tie-in on API 33+)
        val bodyFactor = if (agslDrawn) 0.32f else 0.92f
        val bodyA = (glassAlpha * bodyFactor * 255f).toInt().coerceIn(0, 195)
        if (bodyA > 1) {
            val topCol = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(tintColor, Color.WHITE, if (isDark) 0.32f else 0.56f),
                bodyA
            )
            val midCol = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(tintColor, Color.rgb(160, 224, 255), 0.25f),
                (bodyA * 0.72f).toInt()
            )
            fillPaint.shader = LinearGradient(
                x1, y1, x2, y2,
                intArrayOf(topCol, midCol, topCol),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            fillPaint.alpha = 255
            canvas.drawPath(bridgePath, fillPaint)
            fillPaint.shader = null
        }

        // Crisp specular meniscus edge glints along the pinched liquid bridge
        val rimA = ((if (isDark) 172 else 210) * safeAlpha * strength * rimScale * (if (agslDrawn) 0.72f else 1f))
            .toInt().coerceIn(0, 240)
        if (rimA > 2) {
            val strokeW = (1.15f + 0.55f * strength) * safeDpr
            rimPaint.strokeWidth = strokeW.coerceAtMost(ux * 0.16f)
            rimPaint.shader = LinearGradient(
                x1, y1, x2, y2,
                intArrayOf(
                    Color.argb((rimA * 0.35f).toInt(), 255, 255, 255),
                    Color.argb(rimA, 225, 246, 255),
                    Color.argb((rimA * 0.35f).toInt(), 255, 255, 255)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(edgePathA, rimPaint)
            canvas.drawPath(edgePathB, rimPaint)
            rimPaint.shader = null
        }
    }
}
