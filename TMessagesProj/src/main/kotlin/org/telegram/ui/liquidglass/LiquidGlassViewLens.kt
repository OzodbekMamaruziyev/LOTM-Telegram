package org.telegram.ui.liquidglass

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color as ComposeColor
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

/**
 * Pure math squash-and-stretch factor for a View-side moving water-drop lens (`tomchi`).
 * Zero Android framework calls so JVM unit tests run cleanly.
 */
data class ViewLensSquash(val scaleX: Float, val scaleY: Float)

/**
 * Reusable, allocation-free, crash-safe refractive water-drop lens (`tomchi`) engine
 * for native Android Views such as [org.telegram.ui.Components.FilterTabsView] and
 * [org.telegram.ui.Components.Switch].
 *
 * Uses the exact same 22-uniform `INTERACTIVE_INDICATOR_AGSL` shader as the floating
 * Compose bottom dock on API 33+ hardware-accelerated Canvases, and falls back cleanly
 * to a pure-Canvas crystal optical meniscus droplet on API 23–32 or software Canvases.
 */
class LiquidGlassViewLens {

    private val outerClipPath by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val lensPath by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val innerClipPath by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val tmpRect by lazy(LazyThreadSafetyMode.NONE) { RectF() }
    private val shadowRect by lazy(LazyThreadSafetyMode.NONE) { RectF() }

    private val outerShadowPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private var lastBlurPx = -1f

    private val innerShadowPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val rimPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    }
    private val fallbackFillPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val chromaticPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    }

    // Stored as Any? so class verification never touches RenderNode on API 23–28.
    private var hwRenderer: Any? = null

    private var leadingLeft = 0f
    private var leadingRight = 0f
    private var trailingLeft = 0f
    private var trailingRight = 0f
    private var initialized = false
    private var lastFrameMs = 0L

    var currentLift: Float = 0f
        private set

    fun stepTracking(
        targetLeft: Float,
        targetRight: Float,
        targetLift: Float,
        nowMs: Long
    ): Boolean {
        val clampedLift = targetLift.coerceIn(0f, 1f)
        if (!initialized) {
            leadingLeft = targetLeft
            leadingRight = targetRight
            trailingLeft = targetLeft
            trailingRight = targetRight
            currentLift = clampedLift
            lastFrameMs = nowMs
            initialized = true
            return false
        }

        val dt = ((nowMs - lastFrameMs) / 1000f).coerceIn(0.001f, 0.032f)
        lastFrameMs = nowMs

        val leadAlpha = 1f - exp(-24f * dt)
        val trailAlpha = 1f - exp(-11f * dt)
        val liftAlpha = 1f - exp(-16f * dt)

        leadingLeft += (targetLeft - leadingLeft) * leadAlpha
        leadingRight += (targetRight - leadingRight) * leadAlpha
        trailingLeft += (targetLeft - trailingLeft) * trailAlpha
        trailingRight += (targetRight - trailingRight) * trailAlpha
        currentLift += (clampedLift - currentLift) * liftAlpha

        val moving = abs(leadingLeft - targetLeft) > 0.35f ||
            abs(leadingRight - targetRight) > 0.35f ||
            abs(trailingLeft - targetLeft) > 0.35f ||
            abs(trailingRight - targetRight) > 0.35f ||
            abs(currentLift - clampedLift) > 0.008f

        if (!moving) {
            leadingLeft = targetLeft
            leadingRight = targetRight
            trailingLeft = targetLeft
            trailingRight = targetRight
            currentLift = clampedLift
        }
        return moving
    }

    fun snapHorizontal(left: Float, right: Float) {
        leadingLeft = left
        leadingRight = right
        trailingLeft = left
        trailingRight = right
        initialized = true
    }

    fun currentBounds(
        outRect: RectF,
        baseTop: Float,
        baseBottom: Float,
        expandXPx: Float,
        overhangYPx: Float,
        minX: Float,
        maxX: Float
    ) {
        val visualLeft = min(leadingLeft, trailingLeft)
        val visualRight = if (leadingRight > trailingRight) leadingRight else trailingRight
        val baseW = (visualRight - visualLeft).coerceAtLeast(2f)
        val leadCenter = (leadingLeft + leadingRight) * 0.5f
        val trailCenter = (trailingLeft + trailingRight) * 0.5f
        val lagFraction = (leadCenter - trailCenter) / baseW
        val squash = computeViewLensSquash(lagFraction)

        val centerX = (visualLeft + visualRight) * 0.5f
        val halfW = (baseW * 0.5f) * squash.scaleX + expandXPx
        val centerY = (baseTop + baseBottom) * 0.5f
        val baseHalfH = ((baseBottom - baseTop) * 0.5f).coerceAtLeast(1f)
        val halfH = baseHalfH * squash.scaleY + overhangYPx

        val clampedMaxX = maxX.coerceAtLeast(minX + 2f)
        val left = (centerX - halfW).coerceAtLeast(minX)
        val right = (centerX + halfW).coerceAtMost(clampedMaxX).coerceAtLeast(left + 2f)
        outRect.set(left, centerY - halfH, right, centerY + halfH)
    }

    @JvmOverloads
    fun drawRefractiveLens(
        canvas: Canvas,
        hostWidth: Int,
        hostHeight: Int,
        lensRect: RectF,
        cornerRadiusPx: Float,
        dpr: Float,
        isDark: Boolean,
        lift: Float,
        alpha: Float,
        interactionIntensity: Float,
        chromaticBoost: Float = 1.15f,
        recordSource: (Canvas) -> Unit
    ) {
        val effectiveAlpha = alpha.coerceIn(0f, 1f)
        if (effectiveAlpha <= 0.01f || lensRect.width() < 2f || lensRect.height() < 2f) {
            return
        }
        val safeDpr = dpr.coerceAtLeast(1f)
        val safeLift = lift.coerceIn(0f, 1f)
        val safeR = cornerRadiusPx.coerceIn(0f, min(lensRect.width(), lensRect.height()) * 0.5f)

        lensPath.rewind()
        lensPath.addRoundRect(lensRect, safeR, safeR, Path.Direction.CW)

        // 1. Draw 3D outer drop shadow clipped strictly outside the lens (EVEN_ODD)
        drawOuterShadow(canvas, hostWidth, hostHeight, lensRect, safeR, safeDpr, isDark, safeLift * effectiveAlpha)

        // 2. Try API 33+ hardware AGSL refractive lens pass (exact 22-uniform bottom dock shader)
        var drawnHw = false
        if (shouldUseHardwareAgslLens(Build.VERSION.SDK_INT, canvas.isHardwareAccelerated, LiquidGlassPreferences.enabled)
            && hostWidth > 1 && hostHeight > 1
        ) {
            drawnHw = runCatching {
                drawHardwareAgsl(
                    canvas = canvas,
                    hostWidth = hostWidth,
                    hostHeight = hostHeight,
                    lensRect = lensRect,
                    cornerRadiusPx = safeR,
                    dpr = safeDpr,
                    isDark = isDark,
                    effectiveAlpha = effectiveAlpha,
                    interactionIntensity = interactionIntensity.coerceIn(0.35f, 1f),
                    chromaticBoost = chromaticBoost,
                    recordSource = recordSource
                )
            }.getOrDefault(false)
        }

        if (!drawnHw) {
            drawCrystalMeniscusFallback(canvas, lensRect, safeR, safeDpr, isDark, safeLift, effectiveAlpha)
        }

        // 3. Draw upper inner specular bevel shadow (deflated 1.25dp so outermost rim stays bright)
        drawInnerTopBevel(canvas, lensRect, safeR, safeDpr, isDark, safeLift * effectiveAlpha)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawHardwareAgsl(
        canvas: Canvas,
        hostWidth: Int,
        hostHeight: Int,
        lensRect: RectF,
        cornerRadiusPx: Float,
        dpr: Float,
        isDark: Boolean,
        effectiveAlpha: Float,
        interactionIntensity: Float,
        chromaticBoost: Float,
        recordSource: (Canvas) -> Unit
    ): Boolean {
        val renderer = (hwRenderer as? HardwareLensRenderer) ?: HardwareLensRenderer().also {
            hwRenderer = it
        }
        return renderer.draw(
            canvas = canvas,
            lensPath = lensPath,
            hostWidth = hostWidth,
            hostHeight = hostHeight,
            lensRect = lensRect,
            cornerRadiusPx = cornerRadiusPx,
            dpr = dpr,
            isDark = isDark,
            effectiveAlpha = effectiveAlpha,
            interactionIntensity = interactionIntensity,
            chromaticBoost = chromaticBoost,
            recordSource = recordSource
        )
    }

    private fun drawOuterShadow(
        canvas: Canvas,
        hostWidth: Int,
        hostHeight: Int,
        lensRect: RectF,
        cornerRadiusPx: Float,
        dpr: Float,
        isDark: Boolean,
        strength: Float
    ) {
        if (strength <= 0.02f) return
        val blurPx = (3.5f * dpr).coerceAtLeast(1f)
        if (abs(blurPx - lastBlurPx) > 0.25f) {
            outerShadowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            lastBlurPx = blurPx
        }
        val shadowAlpha = ((if (isDark) 0.48f else 0.22f) * strength * 255f).toInt().coerceIn(0, 255)
        if (shadowAlpha <= 1) return
        outerShadowPaint.color = Color.argb(shadowAlpha, 0, 0, 0)

        outerClipPath.rewind()
        outerClipPath.fillType = Path.FillType.EVEN_ODD
        val pad = 24f * dpr
        outerClipPath.addRect(
            -pad,
            -pad,
            hostWidth.toFloat() + pad,
            hostHeight.toFloat() + pad,
            Path.Direction.CW
        )
        outerClipPath.addRoundRect(lensRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

        shadowRect.set(lensRect)
        shadowRect.offset(0f, 3.5f * dpr * strength.coerceIn(0.25f, 1f))

        canvas.save()
        canvas.clipPath(outerClipPath)
        canvas.drawRoundRect(shadowRect, cornerRadiusPx, cornerRadiusPx, outerShadowPaint)
        canvas.restore()
    }

    private fun drawCrystalMeniscusFallback(
        canvas: Canvas,
        lensRect: RectF,
        cornerRadiusPx: Float,
        dpr: Float,
        isDark: Boolean,
        lift: Float,
        effectiveAlpha: Float
    ) {
        val a = (effectiveAlpha * LiquidGlassPreferences.effectiveSpecularStrength().coerceAtMost(1.35f)).coerceIn(0f, 1f)
        val h = lensRect.height()

        // Ultra-clear optical body (never cloudy)
        val centerA = ((if (isDark) 18 else 24) * a).toInt().coerceIn(0, 48)
        val edgeA = ((if (isDark) 52 else 74) * a).toInt().coerceIn(0, 120)
        fallbackFillPaint.shader = LinearGradient(
            lensRect.left, lensRect.top, lensRect.left, lensRect.bottom,
            intArrayOf(
                Color.argb(edgeA, 255, 255, 255),
                Color.argb(centerA, 255, 255, 255),
                Color.argb((edgeA * 0.65f).toInt(), 255, 255, 255)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(lensRect, cornerRadiusPx, cornerRadiusPx, fallbackFillPaint)
        fallbackFillPaint.shader = null

        // Subtle prismatic chromatic edge hint
        val caStroke = (1.15f * dpr).coerceAtMost(h * 0.14f)
        val caHalf = caStroke * 0.5f
        tmpRect.set(
            lensRect.left + caHalf,
            lensRect.top + caHalf,
            lensRect.right - caHalf,
            lensRect.bottom - caHalf
        )
        val caR = (cornerRadiusPx - caHalf).coerceAtLeast(0f)
        val caA = ((if (isDark) 78 else 64) * a * (0.55f + 0.45f * lift)).toInt().coerceIn(0, 140)
        chromaticPaint.strokeWidth = caStroke
        chromaticPaint.shader = LinearGradient(
            tmpRect.left, tmpRect.top, tmpRect.right, tmpRect.bottom,
            intArrayOf(
                Color.argb(caA, 120, 224, 255),
                Color.argb((caA * 0.25f).toInt(), 255, 255, 255),
                Color.argb(caA, 255, 190, 225)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(tmpRect, caR, caR, chromaticPaint)
        chromaticPaint.shader = null

        // Crisp top/bottom specular meniscus rim
        val rimStroke = (1.1f * dpr).coerceAtMost(h * 0.12f)
        rimPaint.strokeWidth = rimStroke
        rimPaint.shader = LinearGradient(
            tmpRect.left, tmpRect.top, tmpRect.left, tmpRect.bottom,
            intArrayOf(
                Color.argb(((if (isDark) 195 else 235) * a).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb(((if (isDark) 42 else 68) * a).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb(((if (isDark) 118 else 156) * a).toInt().coerceIn(0, 255), 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(tmpRect, caR, caR, rimPaint)
        rimPaint.shader = null
    }

    private fun drawInnerTopBevel(
        canvas: Canvas,
        lensRect: RectF,
        cornerRadiusPx: Float,
        dpr: Float,
        isDark: Boolean,
        strength: Float
    ) {
        if (strength <= 0.02f) return
        val inset = 1.25f * dpr
        tmpRect.set(
            lensRect.left + inset,
            lensRect.top + inset,
            lensRect.right - inset,
            lensRect.bottom - inset
        )
        if (tmpRect.width() <= 2f || tmpRect.height() <= 2f) return
        val innerR = (cornerRadiusPx - inset).coerceAtLeast(1f)
        innerClipPath.rewind()
        innerClipPath.addRoundRect(tmpRect, innerR, innerR, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(innerClipPath)

        // Delicate upper inner dark bevel
        val topShadowA = ((if (isDark) 52 else 28) * strength).toInt().coerceIn(0, 110)
        innerShadowPaint.shader = LinearGradient(
            tmpRect.left, tmpRect.top, tmpRect.left, tmpRect.top + tmpRect.height() * 0.34f,
            Color.argb(topShadowA, 0, 0, 0),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(tmpRect.left, tmpRect.top, tmpRect.right, tmpRect.top + tmpRect.height() * 0.34f, innerShadowPaint)

        // Bright upper inner specular crescent
        val topGlowA = ((if (isDark) 96 else 168) * strength).toInt().coerceIn(0, 210)
        innerShadowPaint.shader = LinearGradient(
            tmpRect.left, tmpRect.top, tmpRect.left, tmpRect.top + tmpRect.height() * 0.44f,
            Color.argb(topGlowA, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(tmpRect.left, tmpRect.top, tmpRect.right, tmpRect.top + tmpRect.height() * 0.44f, innerShadowPaint)
        innerShadowPaint.shader = null
        canvas.restore()
    }

    fun discard() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            (hwRenderer as? HardwareLensRenderer)?.discard()
        }
        hwRenderer = null
        initialized = false
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private class HardwareLensRenderer {
        private val sourceNode = RenderNode("lg_view_src")
        private val lensNode = RenderNode("lg_view_lens")
        private var lastW = -1
        private var lastH = -1

        fun draw(
            canvas: Canvas,
            lensPath: Path,
            hostWidth: Int,
            hostHeight: Int,
            lensRect: RectF,
            cornerRadiusPx: Float,
            dpr: Float,
            isDark: Boolean,
            effectiveAlpha: Float,
            interactionIntensity: Float,
            chromaticBoost: Float,
            recordSource: (Canvas) -> Unit
        ): Boolean {
            val effect = LiquidGlassShaders.createInteractiveIndicatorEffect(
                lensWidthPx = lensRect.width(),
                lensHeightPx = lensRect.height(),
                lensOriginX = lensRect.left,
                lensOriginY = lensRect.top,
                cornerRadiusPx = cornerRadiusPx,
                dpr = dpr,
                glassColor = ComposeColor.Transparent,
                lightAngleDeg = LiquidGlassGyroController.lightAngleDeg(),
                lightIntensity = if (isDark) 0.98f else 0.90f,
                ambientStrength = if (isDark) 0.44f else 0.36f,
                saturation = if (isDark) 1.38f else 1.55f,
                chromaticAberration = (if (isDark) 0.28f else 0.24f) * chromaticBoost,
                glowIntensity = if (isDark) 0.65f else 0.44f,
                interactionIntensity = interactionIntensity,
                hasBackground = true,
                ambientRim = if (isDark) 0.96f else 0.82f,
                baseAlphaMultiplier = 1.0f,
                edgeAlphaMultiplier = 1.0f,
                rimThicknessDp = 1.35f,
                rimSmoothingDp = 1.5f,
                edgeAbsorption = if (isDark) 0.10f else 0.08f,
                texMinX = 0f,
                texMinY = 0f,
                texMaxX = hostWidth.toFloat(),
                texMaxY = hostHeight.toFloat(),
                visibility = effectiveAlpha
            ) ?: return false

            if (lastW != hostWidth || lastH != hostHeight) {
                sourceNode.setPosition(0, 0, hostWidth, hostHeight)
                lensNode.setPosition(0, 0, hostWidth, hostHeight)
                lastW = hostWidth
                lastH = hostHeight
            }

            val srcCanvas = sourceNode.beginRecording(hostWidth, hostHeight)
            try {
                recordSource(srcCanvas)
            } finally {
                sourceNode.endRecording()
            }

            lensNode.setRenderEffect(effect)
            lensNode.alpha = effectiveAlpha
            val lensCanvas = lensNode.beginRecording(hostWidth, hostHeight)
            try {
                lensCanvas.drawRenderNode(sourceNode)
            } finally {
                lensNode.endRecording()
            }

            canvas.save()
            canvas.clipPath(lensPath)
            canvas.drawRenderNode(lensNode)
            canvas.restore()
            return true
        }

        fun discard() {
            sourceNode.discardDisplayList()
            lensNode.discardDisplayList()
            lastW = -1
            lastH = -1
        }
    }

    companion object {
        @JvmStatic
        @JvmOverloads
        fun computeViewLensSquash(
            lagFraction: Float,
            maxStretchX: Float = 0.16f,
            maxSquashY: Float = 0.10f
        ): ViewLensSquash {
            val mag = min(abs(lagFraction).coerceIn(0f, 1.2f), 1f)
            return ViewLensSquash(
                scaleX = 1f + mag * maxStretchX,
                scaleY = 1f - mag * maxSquashY
            )
        }

        @JvmStatic
        fun computeSwitchDropletAlpha(lift: Float): Float {
            val l = lift.coerceIn(0f, 1f)
            return (0.78f - 0.70f * l).coerceIn(0.08f, 0.78f)
        }

        @JvmStatic
        fun shouldUseHardwareAgslLens(
            sdkInt: Int,
            isHardwareAccelerated: Boolean,
            glassEnabled: Boolean
        ): Boolean = glassEnabled && isHardwareAccelerated && sdkInt >= Build.VERSION_CODES.TIRAMISU
    }
}
