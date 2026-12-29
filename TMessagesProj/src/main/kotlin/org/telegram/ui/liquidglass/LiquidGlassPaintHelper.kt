package org.telegram.ui.liquidglass

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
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

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val clipPath = Path()
    private val tmpRect = RectF()
    private val thumbRect = RectF()
    private val rimRect = RectF()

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

        if (drawFill) {
            val baseA = (Color.alpha(baseColor) / 255f).coerceIn(0f, 1f)
            val glassA = if (baseA >= 0.85f) {
                if (isPressed) 0.92f else 0.82f
            } else {
                (baseA * if (isPressed) 1.15f else 1f).coerceIn(0.14f, 0.88f)
            } * clampedAlpha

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
        if (rect.width() <= 1f || rect.height() <= 1f || alphaMultiplier <= 0.01f) return
        val a = alphaMultiplier.coerceIn(0f, 1f)
        val r = radiusPx.coerceIn(0f, minOf(rect.width(), rect.height()) * 0.5f)
        val h = rect.height()

        clipPath.reset()
        clipPath.addRoundRect(rect, r, r, Path.Direction.CW)

        // Upper curved liquid sheen
        val topSheenA = ((if (isPressed) 118 else 82) * a).toInt().coerceIn(0, 255)
        sheenPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.top + h * 0.58f,
            intArrayOf(
                Color.argb(topSheenA, 255, 255, 255),
                Color.argb((topSheenA * 0.16f).toInt(), 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        sheenPaint.alpha = 255

        // Subtle lower bounce highlight
        val bottomGlowA = ((if (isDark) 34 else 52) * a).toInt().coerceIn(0, 255)
        glowPaint.shader = LinearGradient(
            rect.left, rect.bottom - h * 0.36f, rect.left, rect.bottom,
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
            rimRect.left, rimRect.top, rimRect.left, rimRect.bottom,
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
        val lum = ColorUtils.calculateLuminance(baseColor)
        val isDark = lum < 0.35

        // Soft ambient drop shadow under crystal orb
        shadowPaint.shader = null
        shadowPaint.color = Color.argb(((if (isDark) 78 else 46) * a).toInt(), 0, 0, 0)
        canvas.drawCircle(cx, cy + radius * 0.16f, radius * 0.98f, shadowPaint)

        // Radial glass depth body
        val centerCol = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(baseColor, Color.WHITE, if (isPressed) 0.28f else 0.18f),
            ((0.92f * a).coerceIn(0f, 1f) * 255).toInt()
        )
        val midCol = ColorUtils.setAlphaComponent(baseColor, ((0.88f * a).coerceIn(0f, 1f) * 255).toInt())
        val edgeCol = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(baseColor, Color.BLACK, if (isDark) 0.26f else 0.10f),
            ((0.96f * a).coerceIn(0f, 1f) * 255).toInt()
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
        tmpRect.set(cx - radius * 0.62f, cy - radius * 0.80f, cx + radius * 0.62f, cy - radius * 0.04f)
        sheenPaint.shader = LinearGradient(
            cx, tmpRect.top, cx, tmpRect.bottom,
            intArrayOf(
                Color.argb(((if (isPressed) 225 else 185) * a).toInt().coerceIn(0, 255), 255, 255, 255),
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
            cx, cy - radius, cx, cy + radius,
            intArrayOf(
                Color.argb((225 * a).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb((65 * a).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb((148 * a).toInt().coerceIn(0, 255), 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        rimPaint.alpha = 255
        canvas.drawCircle(cx, cy, (radius - strokeW * 0.5f).coerceAtLeast(0.5f), rimPaint)
        rimPaint.shader = null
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
        val trackR = trackRect.height() * 0.5f
        val isDarkTrack = ColorUtils.calculateLuminance(trackColor) < 0.35

        // Glassy pill track fill (subtle translucent depth)
        val trackTop = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(trackColor, Color.BLACK, 0.14f),
            Color.alpha(trackColor).coerceAtLeast(110)
        )
        val trackBot = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(trackColor, Color.WHITE, 0.10f),
            Color.alpha(trackColor).coerceAtLeast(95)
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

        // Subtle track inner glass bevel & rim
        drawGlassOverlayOnly(canvas, trackRect, trackR, isDarkTrack, 0.68f, false)

        // Luminous stretching crystal-glass thumb capsule (widens up to +22% mid-travel or pressed)
        val travelStretch = sin(p * PI).toFloat().coerceIn(0f, 1f)
        val stretchFactor = 1f + 0.22f * maxOf(travelStretch, if (isPressed) 0.72f else 0f)
        val thumbHalfW = thumbRadius * stretchFactor
        val thumbHalfH = thumbRadius * (if (isPressed) 1.06f else 1f)
        thumbRect.set(
            thumbCx - thumbHalfW,
            thumbCy - thumbHalfH,
            thumbCx + thumbHalfW,
            thumbCy + thumbHalfH
        )
        val thumbR = thumbRect.height() * 0.5f

        // Soft floating thumb shadow
        shadowPaint.shader = null
        shadowPaint.color = Color.argb(if (isPressed) 78 else 58, 0, 0, 0)
        tmpRect.set(thumbRect)
        tmpRect.offset(0f, 1.35f * d)
        canvas.drawRoundRect(tmpRect, thumbR, thumbR, shadowPaint)

        // Translucent luminous white/tinted crystal thumb body
        val lumThumb = ColorUtils.calculateLuminance(thumbColor)
        val thumbGlassTop = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(thumbColor, Color.WHITE, 0.35f),
            if (isPressed) 228 else 248
        )
        val thumbGlassMid = ColorUtils.setAlphaComponent(thumbColor, if (isPressed) 202 else 236)
        val thumbGlassBot = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(thumbColor, Color(0xFFD8E4F2), if (lumThumb > 0.7) 0.22f else 0.08f),
            if (isPressed) 216 else 242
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

        // Crisp specular crescent + rim on thumb
        drawGlassOverlayOnly(canvas, thumbRect, thumbR, false, if (isPressed) 1f else 0.92f, isPressed)
    }

    // Small helper so Kotlin compiles cleanly without Compose Color import
    private fun Color(argb: Long): Int = argb.toInt()
}
