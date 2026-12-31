package org.telegram.ui.liquidglass

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure Canvas Liquid Glass renderer for Telegram's micro-controls:
 * switches, profile pills, checkboxes, radio buttons, seekbar thumbs, record lock pills, and send buttons.
 *
 * Zero `RuntimeShader` calls inside this helper — 100% safe on BOTH hardware and software Canvases
 * (including `Switch.overlayCanvas`, blur snapshots, and Android 6–12 devices).
 */
object LiquidGlassPaintHelper {

    private val fillPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val sheenPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val glowPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val shadowPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val rimPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
    }
    private val rippleStrokePaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    }
    private val clipPath by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val edgePath by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val tmpRect by lazy(LazyThreadSafetyMode.NONE) { RectF() }
    private val thumbRect by lazy(LazyThreadSafetyMode.NONE) { RectF() }
    private val rimRect by lazy(LazyThreadSafetyMode.NONE) { RectF() }

    @JvmStatic
    @JvmOverloads
    fun computeRippleProgress(elapsedMs: Long, durationMs: Long = 520L): Float {
        if (elapsedMs < 0L || durationMs <= 0L) return 0f
        return (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    @JvmStatic
    @JvmOverloads
    fun drawWaterTouchRipple(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        maxRadius: Float,
        progress: Float,
        accentColor: Int,
        isDark: Boolean,
        alphaMultiplier: Float = 1f
    ) {
        if (maxRadius <= 1f || progress <= 0f || progress >= 1f || alphaMultiplier <= 0.01f) return
        val waterScale = LiquidGlassPreferences.effectiveWaterIntensity()
        if (waterScale <= 0.01f) return
        val p = progress.coerceIn(0f, 1f)
        val aMult = (alphaMultiplier * waterScale).coerceIn(0f, 1.35f)
        val easeOut = 1f - (1f - p) * (1f - p) * (1f - p)
        val fade = ((1f - p) * (1f - p * 0.35f)).coerceIn(0f, 1f) * aMult

        val cyanTint = ColorUtils.blendARGB(accentColor, Color(0xFF8EE8FF), if (isDark) 0.58f else 0.42f)
        val crestWhite = Color.WHITE

        // Soft expanding radial highlight wash from touch origin
        val washR = maxRadius * (0.20f + 0.85f * easeOut)
        val washA = ((if (isDark) 62 else 46) * fade).toInt().coerceIn(0, 255)
        if (washA > 1) {
            glowPaint.shader = RadialGradient(
                cx, cy, washR.coerceAtLeast(1f),
                intArrayOf(
                    ColorUtils.setAlphaComponent(crestWhite, (washA * 0.9f).toInt()),
                    ColorUtils.setAlphaComponent(cyanTint, (washA * 0.55f).toInt()),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
            glowPaint.alpha = 255
            canvas.drawCircle(cx, cy, washR, glowPaint)
            glowPaint.shader = null
        }

        // Two concentric translucent caustic water rings + subtle chromatic cyan wake
        val ring1R = maxRadius * (0.08f + 0.92f * easeOut)
        val ring1Stroke = (maxRadius * 0.09f).coerceIn(2.0f, 7.5f) * (1f - p * 0.5f)
        val ring1Alpha = ((if (isDark) 175 else 150) * fade).toInt().coerceIn(0, 255)
        if (ring1Alpha > 1) {
            // Outer cyan chromatic wake
            rippleStrokePaint.strokeWidth = ring1Stroke * 1.45f
            rippleStrokePaint.shader = null
            rippleStrokePaint.color = ColorUtils.setAlphaComponent(cyanTint, (ring1Alpha * 0.48f).toInt())
            canvas.drawCircle(cx, cy, (ring1R + ring1Stroke * 0.65f).coerceAtLeast(1f), rippleStrokePaint)

            // Crisp bright primary caustic crest
            rippleStrokePaint.strokeWidth = ring1Stroke
            rippleStrokePaint.color = ColorUtils.setAlphaComponent(crestWhite, ring1Alpha)
            canvas.drawCircle(cx, cy, ring1R.coerceAtLeast(1f), rippleStrokePaint)
        }

        // Trailing secondary concentric ripple
        val p2 = ((p - 0.14f) / 0.86f).coerceIn(0f, 1f)
        if (p2 > 0f && p2 < 1f) {
            val ease2 = 1f - (1f - p2) * (1f - p2)
            val fade2 = (1f - p2) * (1f - p2 * 0.25f) * aMult
            val ring2R = maxRadius * (0.05f + 0.78f * ease2)
            val ring2Stroke = (maxRadius * 0.055f).coerceIn(1.2f, 4.5f) * (1f - p2 * 0.45f)
            val ring2Alpha = ((if (isDark) 120 else 98) * fade2).toInt().coerceIn(0, 255)
            if (ring2Alpha > 1) {
                rippleStrokePaint.strokeWidth = ring2Stroke
                rippleStrokePaint.color = ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(crestWhite, cyanTint, 0.35f),
                    ring2Alpha
                )
                canvas.drawCircle(cx, cy, ring2R.coerceAtLeast(1f), rippleStrokePaint)
            }
        }
    }

    @JvmStatic
    fun drawTopGlassEdge(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        cornerRadiusPx: Float,
        isDark: Boolean,
        alphaMultiplier: Float
    ) {
        if (!LiquidGlassPreferences.enabled) return
        val w = right - left
        if (w <= 4f || alphaMultiplier <= 0.01f) return
        val a = (alphaMultiplier * LiquidGlassPreferences.effectiveSpecularStrength().coerceAtMost(1.35f)).coerceIn(0f, 1f)
        val r = cornerRadiusPx.coerceIn(0f, w * 0.25f)
        val sheenH = (r * 0.85f).coerceIn(12f, 36f)

        // Soft upper liquid sheen band hugging the top edge
        val sheenTopA = ((if (isDark) 52 else 84) * a).toInt().coerceIn(0, 255)
        sheenPaint.shader = LinearGradient(
            left, top, left, top + sheenH,
            intArrayOf(
                Color.argb(sheenTopA, 255, 255, 255),
                Color.argb((sheenTopA * 0.18f).toInt(), 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        sheenPaint.alpha = 255
        clipPath.reset()
        tmpRect.set(left, top, right, top + sheenH + r)
        clipPath.addRoundRect(
            tmpRect,
            floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f),
            Path.Direction.CW
        )
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(left, top, right, top + sheenH, sheenPaint)
        canvas.restore()
        sheenPaint.shader = null

        // Crisp curved specular top rim stroke with horizontal fade at the edges
        val strokeW = (if (isDark) 1.6f else 1.85f)
        val halfS = strokeW * 0.5f
        val y = top + halfS
        edgePath.reset()
        if (r > 1f) {
            tmpRect.set(left + halfS, y, left + r * 2f - halfS, top + r * 2f - halfS)
            edgePath.arcTo(tmpRect, 180f, 90f, true)
            edgePath.lineTo(right - r, y)
            tmpRect.set(right - r * 2f + halfS, y, right - halfS, top + r * 2f - halfS)
            edgePath.arcTo(tmpRect, 270f, 90f, false)
        } else {
            edgePath.moveTo(left + halfS, y)
            edgePath.lineTo(right - halfS, y)
        }
        val midRimA = ((if (isDark) 168 else 224) * a).toInt().coerceIn(0, 255)
        val sideRimA = ((if (isDark) 28 else 48) * a).toInt().coerceIn(0, 255)
        rimPaint.strokeWidth = strokeW
        val tiltShift = (LiquidGlassGyroController.tiltX() * 0.20f).coerceIn(-0.20f, 0.20f)
        val stop1 = (0.22f + tiltShift).coerceIn(0.06f, 0.45f)
        val stop2 = (0.78f + tiltShift).coerceIn(0.55f, 0.94f)
        rimPaint.shader = LinearGradient(
            left, y, right, y,
            intArrayOf(
                Color.argb(sideRimA, 255, 255, 255),
                Color.argb(midRimA, 255, 255, 255),
                Color.argb(midRimA, 255, 255, 255),
                Color.argb(sideRimA, 255, 255, 255)
            ),
            floatArrayOf(0f, stop1, stop2, 1f),
            Shader.TileMode.CLAMP
        )
        rimPaint.alpha = 255
        canvas.drawPath(edgePath, rimPaint)
        rimPaint.shader = null
    }

    @JvmStatic
    fun drawGlassPathOverlay(
        canvas: Canvas,
        path: Path,
        bounds: Rect,
        isDark: Boolean,
        alphaMultiplier: Float
    ) {
        if (!LiquidGlassPreferences.enabled || bounds.width() <= 4 || bounds.height() <= 4 || alphaMultiplier <= 0.01f) return
        val a = (alphaMultiplier * LiquidGlassPreferences.effectiveSpecularStrength().coerceAtMost(1.35f)).coerceIn(0f, 1f)
        val top = bounds.top.toFloat()
        val left = bounds.left.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom.toFloat()
        val h = bottom - top

        // Delicate liquid sheen across upper 48% of arbitrary bubble path
        val sheenTopA = ((if (isDark) 42 else 68) * a).toInt().coerceIn(0, 255)
        sheenPaint.shader = LinearGradient(
            left, top, left, top + h * 0.48f,
            intArrayOf(
                Color.argb(sheenTopA, 255, 255, 255),
                Color.argb((sheenTopA * 0.14f).toInt(), 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        sheenPaint.alpha = 255
        canvas.save()
        canvas.clipPath(path)
        canvas.drawRect(left, top, right, top + h * 0.48f, sheenPaint)
        canvas.restore()
        sheenPaint.shader = null

        // Crisp hairline vertical-gradient specular rim along bubble path
        val strokeW = (if (isDark) 1.35f else 1.5f)
        rimPaint.strokeWidth = strokeW
        rimPaint.shader = LinearGradient(
            left, top, left, bottom,
            intArrayOf(
                Color.argb(((if (isDark) 142 else 192) * a).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb(((if (isDark) 32 else 58) * a).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb(((if (isDark) 84 else 118) * a).toInt().coerceIn(0, 255), 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        rimPaint.alpha = 255
        canvas.drawPath(path, rimPaint)
        rimPaint.shader = null
    }

    @JvmStatic
    fun drawGlassRoundRect(
        canvas: Canvas,
        rect: RectF,
        radiusPx: Float,
        baseColor: Int,
        alphaMultiplier: Float,
        isPressed: Boolean,
        drawFill: Boolean
    ) {
        if (rect.width() <= 1f || rect.height() <= 1f || alphaMultiplier <= 0.01f) return
        val clampedAlpha = alphaMultiplier.coerceIn(0f, 1f)
        val r = radiusPx.coerceIn(0f, minOf(rect.width(), rect.height()) * 0.5f)
        val lum = ColorUtils.calculateLuminance(baseColor)
        val isDark = lum < 0.35

        if (!LiquidGlassPreferences.enabled) {
            if (drawFill) {
                fillPaint.shader = null
                fillPaint.color = ColorUtils.setAlphaComponent(baseColor, (Color.alpha(baseColor) * clampedAlpha).toInt().coerceIn(0, 255))
                canvas.drawRoundRect(rect, r, r, fillPaint)
            }
            return
        }

        if (drawFill) {
            val baseA = (Color.alpha(baseColor) / 255f).coerceIn(0f, 1f)
            val rawGlassA = if (baseA >= 0.85f) {
                if (isPressed) 0.92f else 0.82f
            } else {
                (baseA * if (isPressed) 1.15f else 1f).coerceIn(0.14f, 0.88f)
            }
            val glassA = LiquidGlassPreferences.computeGlassAlpha(rawGlassA) * clampedAlpha

            val topCol = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(baseColor, Color.WHITE, if (isPressed) 0.18f else 0.10f),
                ((glassA + 0.08f * clampedAlpha).coerceAtMost(0.95f) * 255).toInt()
            )
            val midCol = ColorUtils.setAlphaComponent(baseColor, (glassA * 255).toInt())
            val botCol = ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(baseColor, Color.BLACK, if (isDark) 0.22f else 0.08f),
                ((glassA + 0.04f * clampedAlpha).coerceAtMost(0.94f) * 255).toInt()
            )
            fillPaint.shader = LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                intArrayOf(topCol, midCol, botCol),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            fillPaint.alpha = 255
            canvas.drawRoundRect(rect, r, r, fillPaint)
            fillPaint.shader = null
        }

        drawGlassOverlayOnly(canvas, rect, r, isDark, clampedAlpha, isPressed)
    }

    @JvmStatic
    fun drawGlassOverlayOnly(
        canvas: Canvas,
        rect: RectF,
        radiusPx: Float,
        isDark: Boolean,
        alphaMultiplier: Float,
        isPressed: Boolean
    ) {
        if (!LiquidGlassPreferences.enabled) return
        if (rect.width() <= 1f || rect.height() <= 1f || alphaMultiplier <= 0.01f) return
        val a = (alphaMultiplier * LiquidGlassPreferences.effectiveSpecularStrength().coerceAtMost(1.35f)).coerceIn(0f, 1f)
        val r = radiusPx.coerceIn(0f, minOf(rect.width(), rect.height()) * 0.5f)
        val h = rect.height()

        clipPath.reset()
        clipPath.addRoundRect(rect, r, r, Path.Direction.CW)

        // Upper delicate crystal sheen
        val tiltShiftX = LiquidGlassGyroController.tiltX() * rect.width() * 0.25f
        val topSheenA = ((if (isPressed) 78 else if (isDark) 34 else 58) * a).toInt().coerceIn(0, 255)
        sheenPaint.shader = LinearGradient(
            rect.centerX() + tiltShiftX, rect.top, rect.centerX() - tiltShiftX * 0.5f, rect.top + h * 0.52f,
            intArrayOf(
                Color.argb(topSheenA, 255, 255, 255),
                Color.argb((topSheenA * 0.14f).toInt(), 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        sheenPaint.alpha = 255

        // Subtle lower bounce highlight
        val bottomGlowA = ((if (isDark) 24 else 42) * a).toInt().coerceIn(0, 255)
        glowPaint.shader = LinearGradient(
            rect.centerX() - tiltShiftX * 0.5f, rect.bottom - h * 0.36f, rect.centerX() + tiltShiftX, rect.bottom,
            intArrayOf(Color.TRANSPARENT, Color.argb(bottomGlowA, 255, 255, 255)),
            null,
            Shader.TileMode.CLAMP
        )
        glowPaint.alpha = 255

        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + h * 0.58f, sheenPaint)
        canvas.drawRect(rect.left, rect.bottom - h * 0.36f, rect.right, rect.bottom, glowPaint)
        canvas.restore()
        sheenPaint.shader = null
        glowPaint.shader = null

        // Crisp vertical-gradient specular rim stroke
        val strokeW = (if (isPressed) 2.2f else 1.55f).coerceAtMost(h * 0.15f)
        val halfS = strokeW * 0.5f
        rimRect.set(rect.left + halfS, rect.top + halfS, rect.right - halfS, rect.bottom - halfS)
        val rimR = (r - halfS).coerceAtLeast(0f)
        val rimTopA = ((if (isPressed) 232 else if (isDark) 172 else 210) * a).toInt().coerceIn(0, 255)
        val rimMidA = ((if (isDark) 44 else 68) * a).toInt().coerceIn(0, 255)
        val rimBotA = ((if (isDark) 108 else 142) * a).toInt().coerceIn(0, 255)
        rimPaint.strokeWidth = strokeW
        rimPaint.shader = LinearGradient(
            rimRect.centerX() + tiltShiftX, rimRect.top, rimRect.centerX() - tiltShiftX, rimRect.bottom,
            intArrayOf(
                Color.argb(rimTopA, 255, 255, 255),
                Color.argb(rimMidA, 255, 255, 255),
                Color.argb(rimBotA, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        rimPaint.alpha = 255
        canvas.drawRoundRect(rimRect, rimR, rimR, rimPaint)
        rimPaint.shader = null
    }

    @JvmStatic
    fun drawGlassOrb(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        baseColor: Int,
        alphaMultiplier: Float,
        isPressed: Boolean
    ) {
        if (radius <= 0.5f || alphaMultiplier <= 0.01f) return
        val a = alphaMultiplier.coerceIn(0f, 1f)
        if (!LiquidGlassPreferences.enabled) {
            fillPaint.shader = null
            fillPaint.color = ColorUtils.setAlphaComponent(baseColor, (Color.alpha(baseColor) * a).toInt().coerceIn(0, 255))
            canvas.drawCircle(cx, cy, radius, fillPaint)
            return
        }
        val bodyAlpha = LiquidGlassPreferences.computeGlassAlpha(0.90f) * a
        val rimA = (a * LiquidGlassPreferences.effectiveSpecularStrength().coerceAtMost(1.35f)).coerceIn(0f, 1f)
        val lum = ColorUtils.calculateLuminance(baseColor)
        val isDark = lum < 0.35

        // Soft ambient drop shadow under crystal orb
        shadowPaint.shader = null
        shadowPaint.color = Color.argb(((if (isDark) 78 else 46) * a).toInt(), 0, 0, 0)
        canvas.drawCircle(cx, cy + radius * 0.16f, radius * 0.98f, shadowPaint)

        // Radial glass depth body
        val centerCol = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(baseColor, Color.WHITE, if (isPressed) 0.28f else 0.18f),
            ((bodyAlpha * 1.02f).coerceIn(0f, 1f) * 255).toInt()
        )
        val midCol = ColorUtils.setAlphaComponent(baseColor, (bodyAlpha.coerceIn(0f, 1f) * 255).toInt())
        val edgeCol = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(baseColor, Color.BLACK, if (isDark) 0.26f else 0.10f),
            ((bodyAlpha * 1.06f).coerceIn(0f, 1f) * 255).toInt()
        )
        fillPaint.shader = RadialGradient(
            cx - radius * 0.22f,
            cy - radius * 0.28f,
            radius * 1.18f,
            intArrayOf(centerCol, midCol, edgeCol),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        fillPaint.alpha = 255
        canvas.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.shader = null

        // Curved upper specular meniscus crescent
        val orbTiltShift = LiquidGlassGyroController.tiltX() * radius * 0.42f
        tmpRect.set(
            cx - radius * 0.62f + orbTiltShift * 0.55f,
            cy - radius * 0.80f,
            cx + radius * 0.62f + orbTiltShift * 0.55f,
            cy - radius * 0.04f
        )
        sheenPaint.shader = LinearGradient(
            cx + orbTiltShift, tmpRect.top, cx - orbTiltShift * 0.4f, tmpRect.bottom,
            intArrayOf(
                Color.argb(((if (isPressed) 225 else 185) * rimA).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb(0, 255, 255, 255)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        sheenPaint.alpha = 255
        canvas.drawOval(tmpRect, sheenPaint)
        sheenPaint.shader = null

        // Crisp outer specular rim
        val strokeW = (radius * 0.11f).coerceIn(1.0f, 2.6f)
        rimPaint.strokeWidth = strokeW
        rimPaint.shader = LinearGradient(
            cx + orbTiltShift, cy - radius, cx - orbTiltShift, cy + radius,
            intArrayOf(
                Color.argb((225 * rimA).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb((65 * rimA).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb((148 * rimA).toInt().coerceIn(0, 255), 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        rimPaint.alpha = 255
        canvas.drawCircle(cx, cy, (radius - strokeW * 0.5f).coerceAtLeast(0.5f), rimPaint)
        rimPaint.shader = null
    }

    @JvmStatic
    fun drawWaterDropLensThumb(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        baseRadius: Float,
        stretchProgress: Float,
        accentColor: Int,
        alphaMultiplier: Float,
        density: Float
    ) {
        if (baseRadius <= 0.5f || alphaMultiplier <= 0.01f) return
        val a = alphaMultiplier.coerceIn(0f, 1f)
        val d = density.coerceAtLeast(1f)
        val s = stretchProgress.coerceIn(0f, 1f)

        if (!LiquidGlassPreferences.enabled) {
            fillPaint.shader = null
            fillPaint.color = ColorUtils.setAlphaComponent(accentColor, (Color.alpha(accentColor) * a).toInt().coerceIn(0, 255))
            canvas.drawCircle(cx, cy, baseRadius, fillPaint)
            return
        }

        val rimA = (a * LiquidGlassPreferences.effectiveSpecularStrength().coerceAtMost(1.35f)).coerceIn(0f, 1f)
        val halfW = baseRadius * (1f + 0.55f * s)
        val halfH = baseRadius * (1f + 0.18f * s)
        thumbRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        val thumbR = halfH

        // Soft floating drop shadow beneath crystal orb / water droplet
        shadowPaint.shader = null
        shadowPaint.color = Color.argb(((if (s > 0.1f) 92 else 74) * a).toInt().coerceIn(0, 255), 0, 0, 0)
        tmpRect.set(thumbRect)
        tmpRect.offset(0f, (1.2f + 1.0f * s) * d)
        canvas.drawRoundRect(tmpRect, thumbR, thumbR, shadowPaint)

        // Crystal-clear interior: turns highly transparent while scrubbing so seekbar shines through
        val centerA = ((0.64f - 0.52f * s).coerceIn(0.08f, 0.72f) * a * 255f).toInt().coerceIn(0, 255)
        val edgeA = ((0.88f - 0.16f * s).coerceIn(0.55f, 0.94f) * a * 255f).toInt().coerceIn(0, 255)
        val centerCol = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accentColor, Color.WHITE, 0.65f), centerA)
        val midCol = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accentColor, Color(0xFFD6F4FF), 0.35f), (centerA * 0.75f).toInt().coerceIn(0, 255))
        val edgeCol = ColorUtils.setAlphaComponent(Color.WHITE, edgeA)

        fillPaint.shader = RadialGradient(
            cx - halfW * 0.22f,
            cy - halfH * 0.28f,
            maxOf(halfW, halfH) * 1.15f,
            intArrayOf(centerCol, midCol, edgeCol),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        fillPaint.alpha = 255
        canvas.drawRoundRect(thumbRect, thumbR, thumbR, fillPaint)
        fillPaint.shader = null

        // Upper curved meniscus specular crescent
        tmpRect.set(
            cx - halfW * 0.62f,
            cy - halfH * 0.78f,
            cx + halfW * 0.62f,
            cy - halfH * 0.08f
        )
        sheenPaint.shader = LinearGradient(
            cx, tmpRect.top, cx, tmpRect.bottom,
            intArrayOf(
                Color.argb(((205 + 40 * s) * rimA).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb(0, 255, 255, 255)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        sheenPaint.alpha = 255
        canvas.drawOval(tmpRect, sheenPaint)
        sheenPaint.shader = null

        // Subtle prismatic cyan/pink chromatic rim glint during scrub
        val strokeW = (baseRadius * 0.14f).coerceIn(1.0f, 2.4f)
        val halfS = strokeW * 0.5f
        rimRect.set(thumbRect.left + halfS, thumbRect.top + halfS, thumbRect.right - halfS, thumbRect.bottom - halfS)
        val rimR = (thumbR - halfS).coerceAtLeast(0.5f)
        if (s > 0.05f) {
            rimPaint.strokeWidth = strokeW * 1.25f
            rimPaint.shader = LinearGradient(
                rimRect.left, rimRect.top, rimRect.right, rimRect.bottom,
                intArrayOf(
                    Color.argb((130 * s * rimA).toInt().coerceIn(0, 180), 115, 228, 255),
                    Color.argb((40 * s * rimA).toInt().coerceIn(0, 120), 255, 255, 255),
                    Color.argb((110 * s * rimA).toInt().coerceIn(0, 160), 255, 188, 224)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            rimPaint.alpha = 255
            canvas.drawRoundRect(rimRect, rimR, rimR, rimPaint)
        }

        // Crisp outer specular rim
        rimPaint.strokeWidth = strokeW
        rimPaint.shader = LinearGradient(
            cx, rimRect.top, cx, rimRect.bottom,
            intArrayOf(
                Color.argb((240 * rimA).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb((80 * rimA).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb((178 * rimA).toInt().coerceIn(0, 255), 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        rimPaint.alpha = 255
        canvas.drawRoundRect(rimRect, rimR, rimR, rimPaint)
        rimPaint.shader = null
    }

    @JvmStatic
    fun drawLiquidGlassSwitchTrack(
        canvas: Canvas,
        trackRect: RectF,
        trackColor: Int,
        density: Float
    ) {
        val d = density.coerceAtLeast(1f)
        val trackR = trackRect.height() * 0.5f
        val isDarkTrack = ColorUtils.calculateLuminance(trackColor) < 0.35

        // Glassy pill track fill (subtle translucent depth)
        val trackTop = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(trackColor, Color.BLACK, 0.14f),
            Color.alpha(trackColor).coerceAtLeast(120)
        )
        val trackBot = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(trackColor, Color.WHITE, 0.12f),
            Color.alpha(trackColor).coerceAtLeast(108)
        )
        fillPaint.shader = LinearGradient(
            trackRect.left, trackRect.top, trackRect.left, trackRect.bottom,
            intArrayOf(trackTop, trackColor, trackBot),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        fillPaint.alpha = 255
        canvas.drawRoundRect(trackRect, trackR, trackR, fillPaint)
        fillPaint.shader = null

        // Subtle recessed inner highlight bar (makes magnification/refraction unmistakable inside droplet)
        val barH = (1.6f * d).coerceAtLeast(1.2f)
        tmpRect.set(
            trackRect.left + trackR * 0.55f,
            trackRect.centerY() - barH * 0.5f,
            trackRect.right - trackR * 0.55f,
            trackRect.centerY() + barH * 0.5f
        )
        if (tmpRect.width() > 2f) {
            fillPaint.color = Color.argb(if (isDarkTrack) 56 else 44, 255, 255, 255)
            canvas.drawRoundRect(tmpRect, barH * 0.5f, barH * 0.5f, fillPaint)
        }

        // Subtle track inner glass bevel & rim
        drawGlassOverlayOnly(canvas, trackRect, trackR, isDarkTrack, 0.72f, false)
    }

    @JvmStatic
    fun drawLiquidGlassSwitch(
        canvas: Canvas,
        trackRect: RectF,
        thumbCx: Float,
        thumbCy: Float,
        thumbRadius: Float,
        trackColor: Int,
        thumbColor: Int,
        progress: Float,
        isPressed: Boolean,
        density: Float
    ) {
        val d = density.coerceAtLeast(1f)
        val p = progress.coerceIn(0f, 1f)
        drawLiquidGlassSwitchTrack(canvas, trackRect, trackColor, d)

        // Luminous stretching crystal-clear water-drop thumb capsule (widens up to +30% mid-travel or pressed)
        val travelStretch = sin(p * PI).toFloat().coerceIn(0f, 1f)
        val lift = maxOf(travelStretch, if (isPressed) 0.85f else 0f)
        val stretchFactor = 1f + 0.30f * lift
        val thumbHalfW = thumbRadius * stretchFactor
        val thumbHalfH = thumbRadius * (1f + 0.10f * lift)
        thumbRect.set(
            thumbCx - thumbHalfW,
            thumbCy - thumbHalfH,
            thumbCx + thumbHalfW,
            thumbCy + thumbHalfH
        )
        val thumbR = thumbRect.height() * 0.5f

        // Soft floating thumb shadow
        shadowPaint.shader = null
        shadowPaint.color = Color.argb(if (isPressed) 84 else 60, 0, 0, 0)
        tmpRect.set(thumbRect)
        tmpRect.offset(0f, (1.35f + 0.75f * lift) * d)
        canvas.drawRoundRect(tmpRect, thumbR, thumbR, shadowPaint)

        // Crystal droplet body: pearly at rest, transparent optical glass when pressed/traveling
        val bodyAlpha = LiquidGlassViewLens.computeSwitchDropletAlpha(lift)
        val topA = ((bodyAlpha * 1.15f).coerceIn(0.18f, 0.96f) * 255f).toInt()
        val midA = ((bodyAlpha * 0.86f).coerceIn(0.06f, 0.90f) * 255f).toInt()
        val botA = ((bodyAlpha * 1.04f).coerceIn(0.14f, 0.94f) * 255f).toInt()
        val lumThumb = ColorUtils.calculateLuminance(thumbColor)
        val thumbGlassTop = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(thumbColor, Color.WHITE, 0.42f),
            topA
        )
        val thumbGlassMid = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(thumbColor, trackColor, 0.16f * lift),
            midA
        )
        val thumbGlassBot = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(thumbColor, Color(0xFFD8E4F2), if (lumThumb > 0.7) 0.24f else 0.10f),
            botA
        )
        fillPaint.shader = LinearGradient(
            thumbRect.left, thumbRect.top, thumbRect.left, thumbRect.bottom,
            intArrayOf(thumbGlassTop, thumbGlassMid, thumbGlassBot),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        fillPaint.alpha = 255
        canvas.drawRoundRect(thumbRect, thumbR, thumbR, fillPaint)
        fillPaint.shader = null

        // Inner refracted tint ring + prismatic edge glint when lifted
        if (lift > 0.05f) {
            val inset = (1.1f * d).coerceAtMost(thumbHalfH * 0.28f)
            rimRect.set(thumbRect.left + inset, thumbRect.top + inset, thumbRect.right - inset, thumbRect.bottom - inset)
            val ir = (thumbR - inset).coerceAtLeast(0.5f)
            rimPaint.strokeWidth = (1.2f * d).coerceAtMost(2.2f)
            rimPaint.shader = LinearGradient(
                rimRect.left, rimRect.top, rimRect.right, rimRect.bottom,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color(0xFF8EE8FF), (145 * lift).toInt().coerceIn(0, 180)),
                    ColorUtils.setAlphaComponent(trackColor, (125 * lift).toInt().coerceIn(0, 160)),
                    ColorUtils.setAlphaComponent(Color(0xFFFFC8E4), (120 * lift).toInt().coerceIn(0, 160))
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            rimPaint.alpha = 255
            canvas.drawRoundRect(rimRect, ir, ir, rimPaint)
            rimPaint.shader = null
        }

        // Crisp specular crescent + rim on droplet
        drawGlassOverlayOnly(canvas, thumbRect, thumbR, false, if (lift > 0.1f) 1f else 0.92f, isPressed || lift > 0.25f)
    }

    /**
     * Renders the high-fidelity frosted-glass popup card surface for the 3-Dot Liquid Bloom menu:
     * - Subtle dark frosted tint (`rgba(15, 23, 42, 0.72)` softened so Blur3 backdrop shines through)
     * - Aqua-blue refraction highlight hugging the origin anchor corner (`rgba(59, 130, 246, 0.35)`)
     * - Liquid surface-tension upper sheen + delicate `1dp` inner glow border (`rgba(255, 255, 255, 0.14)`)
     */
    @JvmStatic
    fun drawLiquidBloomPopupSurface(
        canvas: Canvas,
        rect: RectF,
        cornerRadiusPx: Float,
        originNormX: Float,
        originNormY: Float,
        isDark: Boolean,
        alphaMultiplier: Float,
        dpr: Float
    ) {
        if (!LiquidGlassPreferences.enabled) return
        val w = rect.width()
        val h = rect.height()
        if (w <= 4f || h <= 4f || alphaMultiplier <= 0.01f) return

        val safeDpr = dpr.coerceAtLeast(1f)
        val a = alphaMultiplier.coerceIn(0f, 1f)
        val r = cornerRadiusPx.coerceIn(0f, minOf(w, h) * 0.5f)
        val rimScale = LiquidGlassPreferences.effectiveSpecularStrength().coerceIn(0.25f, 1.4f)

        clipPath.reset()
        clipPath.addRoundRect(rect, r, r, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Subtle frosted tint layer allowing native Blur3 backdrop to refract cleanly behind it
        val tintBaseAlpha = if (isDark) LiquidGlassPreferences.computeGlassAlpha(0.54f) else LiquidGlassPreferences.computeGlassAlpha(0.46f)
        val tintAlpha = (tintBaseAlpha * 255f * a * 0.72f).toInt().coerceIn(0, 184)
        if (tintAlpha > 1) {
            fillPaint.shader = null
            fillPaint.color = if (isDark) {
                Color.argb(tintAlpha, 15, 23, 42)
            } else {
                Color.argb(tintAlpha, 242, 246, 252)
            }
            canvas.drawRect(rect, fillPaint)
        }

        // 2. Soft aqua-blue refraction highlight along the top-right / anchor origin corner
        val ox = rect.left + w * originNormX.coerceIn(0f, 1f)
        val oy = rect.top + h * originNormY.coerceIn(0f, 1f)
        val glowRadius = maxOf(w, h) * 0.62f
        val aquaAlpha = ((if (isDark) 0x59 else 0x42) * a * rimScale).toInt().coerceIn(0, 128)
        if (aquaAlpha > 1) {
            glowPaint.shader = RadialGradient(
                ox, oy, glowRadius.coerceAtLeast(4f),
                intArrayOf(
                    Color.argb(aquaAlpha, 59, 130, 246),
                    Color.argb((aquaAlpha * 0.40f).toInt(), 56, 189, 248),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            glowPaint.alpha = 255
            canvas.drawRect(rect, glowPaint)
            glowPaint.shader = null
        }

        // 3. Delicate liquid surface-tension bevel sheen across the top curve
        val sheenH = minOf(h * 0.36f, 44f * safeDpr)
        val sheenTopA = ((if (isDark) 36 else 72) * a * rimScale).toInt().coerceIn(0, 120)
        sheenPaint.shader = LinearGradient(
            rect.centerX(), rect.top, rect.centerX(), rect.top + sheenH,
            intArrayOf(
                Color.argb(sheenTopA, 255, 255, 255),
                Color.argb((sheenTopA * 0.16f).toInt(), 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        sheenPaint.alpha = 255
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + sheenH, sheenPaint)
        sheenPaint.shader = null

        canvas.restore()

        // 4. Delicate 1dp inner glow border (rgba(255,255,255,0.14) brightening toward anchor origin corner)
        val strokeW = (1.0f * safeDpr).coerceIn(1.0f, 2.4f)
        val halfS = strokeW * 0.5f
        rimRect.set(rect.left + halfS, rect.top + halfS, rect.right - halfS, rect.bottom - halfS)
        val rimR = (r - halfS).coerceAtLeast(0f)
        val borderBaseA = ((if (isDark) 36 else 92) * a * rimScale).toInt().coerceIn(0, 160) // ~0.14 alpha on dark
        val borderBrightA = ((if (isDark) 108 else 210) * a * rimScale).toInt().coerceIn(0, 235) // ~0.42 near origin
        val endX = rect.left + w * (1f - originNormX.coerceIn(0f, 1f))
        val endY = rect.top + h * (1f - originNormY.coerceIn(0f, 1f))
        rimPaint.strokeWidth = strokeW
        rimPaint.shader = LinearGradient(
            ox, oy, endX, endY,
            intArrayOf(
                Color.argb(borderBrightA, 255, 255, 255),
                Color.argb((borderBaseA * 1.45f).toInt().coerceIn(0, 190), 210, 230, 255),
                Color.argb(borderBaseA, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.34f, 1f),
            Shader.TileMode.CLAMP
        )
        rimPaint.alpha = 255
        canvas.drawRoundRect(rimRect, rimR, rimR, rimPaint)
        rimPaint.shader = null
    }

    // Small helper so Kotlin compiles cleanly without Compose Color import
    private fun Color(argb: Long): Int = argb.toInt()
}
