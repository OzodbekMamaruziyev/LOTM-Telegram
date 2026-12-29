package org.telegram.ui.liquidglass

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.graphics.ColorUtils

/**
 * Universal iOS 26/27 Liquid Glass Drawable for Telegram's View-based buttons, pills, and FABs.
 *
 * - Android 13+ (API 33+): Uses LIGHTWEIGHT_GLASS_STANDALONE_AGSL (zero `uniform shader` — safe
 *   for `Paint.shader`, wrapped in `runCatching`) layered with a crisp specular rim stroke.
 * - Android 12 & below (API 23-32): Multi-stop luminous glass gradient, specular top bevel,
 *   and vertical-gradient outer rim stroke with zero crashes.
 */
class LiquidGlassButtonDrawable private constructor(
    private var baseColor: Int,
    radii: FloatArray?,
    private val isCircle: Boolean,
    private val paddingRect: Rect
) : Drawable() {

    companion object {
        @JvmStatic
        fun createRounded(color: Int, radiusPx: Float): LiquidGlassButtonDrawable {
            val r = radiusPx.coerceAtLeast(0f)
            return LiquidGlassButtonDrawable(
                baseColor = color,
                radii = floatArrayOf(r, r, r, r, r, r, r, r),
                isCircle = false,
                paddingRect = Rect()
            )
        }

        @JvmStatic
        @JvmOverloads
        fun createRounded(color: Int, radii: FloatArray, insetPx: Int = 0): LiquidGlassButtonDrawable {
            val safeRadii = FloatArray(8) { idx -> radii.getOrElse(idx) { radii.lastOrNull() ?: 0f }.coerceAtLeast(0f) }
            val pad = insetPx.coerceAtLeast(0)
            return LiquidGlassButtonDrawable(
                baseColor = color,
                radii = safeRadii,
                isCircle = false,
                paddingRect = Rect(pad, pad, pad, pad)
            )
        }

        @JvmStatic
        fun createCircle(color: Int): LiquidGlassButtonDrawable {
            return LiquidGlassButtonDrawable(
                baseColor = color,
                radii = null,
                isCircle = true,
                paddingRect = Rect()
            )
        }
    }

    private val cornerRadii: FloatArray = radii?.copyOf() ?: FloatArray(8)
    private val contentRect = RectF()
    private val clipPath = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private var isPressedState = false
    private var alphaOverride = 255
    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var cachedColor = 0
    private var cachedPressed = false
    private var cachedAgslShader: Shader? = null
    private var cachedFallbackGradient: Shader? = null
    private var cachedSheenGradient: Shader? = null
    private var cachedRimGradient: Shader? = null
    private var shaderMatrix = Matrix()

    fun getColor(): Int = baseColor

    fun setColor(color: Int) {
        if (baseColor != color) {
            baseColor = color
            invalidateShaderCache()
            invalidateSelf()
        }
    }

    fun setCornerRadius(radiusPx: Float) {
        val r = radiusPx.coerceAtLeast(0f)
        for (i in cornerRadii.indices) {
            cornerRadii[i] = r
        }
        invalidateShaderCache()
        invalidateSelf()
    }

    fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        paddingRect.set(left, top, right, bottom)
        invalidateShaderCache()
        invalidateSelf()
    }

    override fun getPadding(padding: Rect): Boolean {
        if (paddingRect.left == 0 && paddingRect.top == 0 && paddingRect.right == 0 && paddingRect.bottom == 0) {
            return super.getPadding(padding)
        }
        padding.set(paddingRect)
        return true
    }

    override fun isStateful(): Boolean = true

    override fun onStateChange(state: IntArray): Boolean {
        var pressed = false
        for (s in state) {
            if (s == android.R.attr.state_pressed) {
                pressed = true
                break
            }
        }
        if (pressed != isPressedState) {
            isPressedState = pressed
            invalidateShaderCache()
            invalidateSelf()
            return true
        }
        return false
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        invalidateShaderCache()
    }

    private fun invalidateShaderCache() {
        cachedWidth = -1f
        cachedHeight = -1f
    }

    private fun ensureShaders(rect: RectF, dpr: Float) {
        val w = rect.width()
        val h = rect.height()
        if (w == cachedWidth && h == cachedHeight && baseColor == cachedColor && isPressedState == cachedPressed) {
            return
        }
        cachedWidth = w
        cachedHeight = h
        cachedColor = baseColor
        cachedPressed = isPressedState

        val lum = ColorUtils.calculateLuminance(baseColor)
        val isDarkSurface = lum < 0.35
        val baseAlpha = (Color.alpha(baseColor) / 255f).coerceIn(0f, 1f)
        // Rich optical glass translucency (keeps text crisp and legible while showing liquid depth)
        val glassAlpha = if (baseAlpha >= 0.85f) {
            if (isPressedState) 0.90f else 0.78f
        } else {
            (baseAlpha * if (isPressedState) 1.15f else 1f).coerceIn(0.18f, 0.88f)
        }

        val brightenedBase = ColorUtils.blendARGB(baseColor, Color.WHITE, if (isPressedState) 0.16f else 0.08f)
        val darkenedBase = ColorUtils.blendARGB(baseColor, Color.BLACK, if (isDarkSurface) 0.22f else 0.08f)
        val topStop = ColorUtils.setAlphaComponent(brightenedBase, ((glassAlpha + 0.10f).coerceAtMost(0.95f) * 255).toInt())
        val midStop = ColorUtils.setAlphaComponent(baseColor, (glassAlpha * 255).toInt())
        val bottomStop = ColorUtils.setAlphaComponent(darkenedBase, ((glassAlpha + 0.05f).coerceAtMost(0.92f) * 255).toInt())

        cachedFallbackGradient = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            intArrayOf(topStop, midStop, bottomStop),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        cachedSheenGradient = LinearGradient(
            rect.left, rect.top, rect.left, rect.top + h * 0.56f,
            intArrayOf(
                Color.argb(if (isPressedState) 120 else 86, 255, 255, 255),
                Color.argb(14, 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.46f, 1f),
            Shader.TileMode.CLAMP
        )

        cachedRimGradient = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            intArrayOf(
                Color.argb(if (isPressedState) 235 else 198, 255, 255, 255),
                Color.argb(if (isDarkSurface) 52 else 78, 255, 255, 255),
                Color.argb(if (isPressedState) 150 else 118, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        cachedAgslShader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && w >= 2f && h >= 2f) {
            val rTL = if (isCircle) minOf(w, h) * 0.5f else cornerRadii[0]
            val rTR = if (isCircle) minOf(w, h) * 0.5f else cornerRadii[2]
            val rBR = if (isCircle) minOf(w, h) * 0.5f else cornerRadii[4]
            val rBL = if (isCircle) minOf(w, h) * 0.5f else cornerRadii[6]
            val uniformR = (rTL + rTR + rBR + rBL) * 0.25f

            runCatching {
                val rs = RuntimeShader(LiquidGlassShaders.LIGHTWEIGHT_GLASS_STANDALONE_AGSL)
                rs.setFloatUniform(LightweightGlassUniforms.SIZE, w.coerceAtLeast(1f), h.coerceAtLeast(1f))
                rs.setFloatUniform(LightweightGlassUniforms.ORIGIN, rect.left, rect.top)
                rs.setFloatUniform(LightweightGlassUniforms.DPR, dpr)
                rs.setFloatUniform(LightweightGlassUniforms.CORNER_RADIUS, uniformR)
                rs.setFloatUniform(LightweightGlassUniforms.CORNER_RADII, rTL, rTR, rBR, rBL)
                rs.setFloatUniform(LightweightGlassUniforms.THICKNESS, 14f)
                rs.setFloatUniform(LightweightGlassUniforms.REFRACTIVE_INDEX, 1.24f)
                rs.setFloatUniform(LightweightGlassUniforms.CHROMATIC_ABERRATION, if (isPressedState) 0.45f else 0.35f)
                rs.setFloatUniform(LightweightGlassUniforms.LIGHT_DIRECTION, 0f, -1f)
                rs.setFloatUniform(LightweightGlassUniforms.LIGHT_INTENSITY, if (isPressedState) 1.25f else 0.95f)
                rs.setFloatUniform(LightweightGlassUniforms.FRESNEL_STRENGTH, 0.95f)
                rs.setFloatUniform(LightweightGlassUniforms.EDGE_ABSORPTION, 0.10f)
                rs.setFloatUniform(LightweightGlassUniforms.SATURATION, 1.40f)
                rs.setFloatUniform(
                    LightweightGlassUniforms.GLASS_COLOR,
                    Color.red(baseColor) / 255f,
                    Color.green(baseColor) / 255f,
                    Color.blue(baseColor) / 255f,
                    glassAlpha
                )
                rs
            }.getOrNull()
        } else {
            null
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty || Color.alpha(baseColor) == 0 || alphaOverride <= 0) return

        contentRect.set(
            (b.left + paddingRect.left).toFloat(),
            (b.top + paddingRect.top).toFloat(),
            (b.right - paddingRect.right).toFloat(),
            (b.bottom - paddingRect.bottom).toFloat()
        )
        if (contentRect.width() <= 1f || contentRect.height() <= 1f) return

        // Infer approximate pixel density safely without requiring Context
        val dpr = (canvas.density / 160f).takeIf { it >= 0.75f } ?: 2.75f
        ensureShaders(contentRect, dpr)

        clipPath.reset()
        if (isCircle) {
            val r = minOf(contentRect.width(), contentRect.height()) * 0.5f
            clipPath.addRoundRect(contentRect, r, r, Path.Direction.CW)
        } else {
            clipPath.addRoundRect(contentRect, cornerRadii, Path.Direction.CW)
        }

        // Base optical fill (AGSL on API 33+, multi-stop glass gradient below)
        fillPaint.alpha = alphaOverride
        fillPaint.shader = cachedAgslShader ?: cachedFallbackGradient
        canvas.drawPath(clipPath, fillPaint)

        // Subtle luminous top bevel sheen
        if (cachedSheenGradient != null) {
            sheenPaint.shader = cachedSheenGradient
            sheenPaint.alpha = (alphaOverride * 0.75f).toInt()
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawRect(contentRect.left, contentRect.top, contentRect.right, contentRect.top + contentRect.height() * 0.58f, sheenPaint)
            canvas.restore()
        }

        // Razor-crisp vertical-gradient specular outer rim stroke
        val strokeW = (0.85f * dpr).coerceAtLeast(1f)
        val halfStroke = strokeW * 0.5f
        rimPaint.strokeWidth = strokeW
        rimPaint.shader = cachedRimGradient
        rimPaint.alpha = alphaOverride
        val rimRect = RectF(
            contentRect.left + halfStroke,
            contentRect.top + halfStroke,
            contentRect.right - halfStroke,
            contentRect.bottom - halfStroke
        )
        if (isCircle) {
            val r = minOf(rimRect.width(), rimRect.height()) * 0.5f
            canvas.drawRoundRect(rimRect, r, r, rimPaint)
        } else {
            val insetRadii = FloatArray(8) { (cornerRadii[it] - halfStroke).coerceAtLeast(0f) }
            val rimPath = Path()
            rimPath.addRoundRect(rimRect, insetRadii, Path.Direction.CW)
            canvas.drawPath(rimPath, rimPaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        if (alphaOverride != alpha) {
            alphaOverride = alpha
            invalidateSelf()
        }
    }

    override fun getAlpha(): Int = alphaOverride

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        rimPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java", ReplaceWith("PixelFormat.TRANSLUCENT"))
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
