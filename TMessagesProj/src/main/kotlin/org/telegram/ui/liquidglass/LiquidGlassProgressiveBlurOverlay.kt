package org.telegram.ui.liquidglass

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.abs

/**
 * Single-capture progressive Gaussian edge blur overlay for scrollable chat & dialog lists.
 *
 * - API 33+ hardware Canvas: records the list content ONCE into a `RenderNode`, draws the sharp
 *   middle band untouched, and passes top/bottom edge bands through the 2-pass separable
 *   `PROGRESSIVE_BLUR_AGSL` RenderEffect whose sigma decays smoothly to 0 at the seam.
 * - API 23–32 / software Canvas: renders content directly with a delicate atmospheric mist fade.
 * - Automatically bypasses itself while Blur3 or bottom dock backdrop capture is running.
 */
class LiquidGlassProgressiveBlurOverlay {

    // Stored as Any? so class verification on API 23–28 never resolves RenderNode.
    private var hwOverlay: Any? = null
    private var hwFailed = false
    private val fallbackPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }

    fun drawWithProgressiveEdges(
        canvas: Canvas,
        width: Int,
        height: Int,
        topBandStart: Int,
        topBandHeight: Int,
        bottomBandStart: Int,
        bottomBandHeight: Int,
        isDark: Boolean,
        dpr: Float,
        drawContent: (Canvas) -> Unit
    ) {
        if (!LiquidGlassPreferences.enabled ||
            !LiquidGlassPreferences.progressiveEdgeBlurEnabled ||
            isBlurCapturing() ||
            width <= 4 || height <= 8
        ) {
            drawContent(canvas)
            return
        }

        val safeTopStart = topBandStart.coerceIn(0, height)
        val safeTopH = topBandHeight.coerceIn(0, (height - safeTopStart).coerceAtLeast(0))
        val safeTopEnd = safeTopStart + safeTopH

        val safeBotStart = bottomBandStart.coerceIn(safeTopEnd, height)
        val safeBotH = bottomBandHeight.coerceIn(0, (height - safeBotStart).coerceAtLeast(0))
        val safeBotEnd = safeBotStart + safeBotH

        if (safeTopH < 4 && safeBotH < 4) {
            drawContent(canvas)
            return
        }

        val sigma = computeEdgeSigma(LiquidGlassPreferences.blurStrength, dpr)
        if (!hwFailed && shouldUseHardwareProgressiveBlur(
                Build.VERSION.SDK_INT,
                canvas.isHardwareAccelerated,
                LiquidGlassPreferences.enabled,
                LiquidGlassPreferences.progressiveEdgeBlurEnabled
            )
        ) {
            var contentRecordedAndDrawn = false
            val ok = runCatching {
                val drawn = drawHardware(
                    canvas = canvas,
                    width = width,
                    height = height,
                    topStart = safeTopStart,
                    topEnd = safeTopEnd,
                    botStart = safeBotStart,
                    botEnd = safeBotEnd,
                    sigma = sigma,
                    drawContent = drawContent
                )
                contentRecordedAndDrawn = drawn
                drawn
            }.getOrElse {
                hwFailed = true
                false
            }
            if (ok) return
            if (contentRecordedAndDrawn) return
        }

        // Software / API 23–32 fallback: draw directly + delicate atmospheric mist gradient at edges
        drawContent(canvas)
        val mistColor = if (isDark) Color.argb(42, 8, 12, 18) else Color.argb(38, 240, 244, 250)
        if (safeTopH >= 4) {
            fallbackPaint.shader = LinearGradient(
                0f, safeTopStart.toFloat(), 0f, safeTopEnd.toFloat(),
                mistColor, Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, safeTopStart.toFloat(), width.toFloat(), safeTopEnd.toFloat(), fallbackPaint)
        }
        if (safeBotH >= 4) {
            fallbackPaint.shader = LinearGradient(
                0f, safeBotStart.toFloat(), 0f, safeBotEnd.toFloat(),
                Color.TRANSPARENT, mistColor, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, safeBotStart.toFloat(), width.toFloat(), safeBotEnd.toFloat(), fallbackPaint)
        }
        fallbackPaint.shader = null
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawHardware(
        canvas: Canvas,
        width: Int,
        height: Int,
        topStart: Int,
        topEnd: Int,
        botStart: Int,
        botEnd: Int,
        sigma: Float,
        drawContent: (Canvas) -> Unit
    ): Boolean {
        val renderer = (hwOverlay as? HardwareRenderer) ?: HardwareRenderer().also { hwOverlay = it }
        return renderer.draw(canvas, width, height, topStart, topEnd, botStart, botEnd, sigma, drawContent)
    }

    fun discard() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            (hwOverlay as? HardwareRenderer)?.discard()
        }
        hwOverlay = null
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private class HardwareRenderer {
        private val captureNode = RenderNode("lotm_pblur_cap")
        private val topBlurNode = RenderNode("lotm_pblur_top")
        private val botBlurNode = RenderNode("lotm_pblur_bot")

        private var cachedW = -1
        private var cachedH = -1
        private var cachedTopH = -1
        private var cachedBotH = -1
        private var cachedSigmaQ = -1f

        private var topEffect: RenderEffect? = null
        private var botEffect: RenderEffect? = null

        fun draw(
            canvas: Canvas,
            width: Int,
            height: Int,
            topStart: Int,
            topEnd: Int,
            botStart: Int,
            botEnd: Int,
            sigma: Float,
            drawContent: (Canvas) -> Unit
        ): Boolean {
            val topH = (topEnd - topStart).coerceAtLeast(0)
            val botH = (botEnd - botStart).coerceAtLeast(0)
            val sigmaQ = (sigma * 2f).toInt() / 2f

            if (cachedW != width || cachedTopH != topH || abs(cachedSigmaQ - sigmaQ) > 0.4f) {
                topEffect = if (topH >= 4) {
                    LiquidGlassShaders.createProgressiveBlurEffect(
                        widthPx = width.toFloat(),
                        heightPx = topH.toFloat(),
                        maxSigma = sigmaQ,
                        falloff = 1.65f,
                        isBottomEdge = false
                    )
                } else null
                cachedTopH = topH
                if (topH >= 4 && topEffect == null) return false
            }

            if (cachedW != width || cachedBotH != botH || abs(cachedSigmaQ - sigmaQ) > 0.4f) {
                botEffect = if (botH >= 4) {
                    LiquidGlassShaders.createProgressiveBlurEffect(
                        widthPx = width.toFloat(),
                        heightPx = botH.toFloat(),
                        maxSigma = sigmaQ,
                        falloff = 1.65f,
                        isBottomEdge = true
                    )
                } else null
                cachedBotH = botH
                if (botH >= 4 && botEffect == null) return false
            }

            if (cachedW != width || cachedH != height) {
                captureNode.setPosition(0, 0, width, height)
                cachedW = width
                cachedH = height
            }
            cachedSigmaQ = sigmaQ

            // Record entire list content ONCE
            val recCanvas = captureNode.beginRecording(width, height)
            try {
                drawContent(recCanvas)
            } finally {
                captureNode.endRecording()
            }

            // 1. Sharp unblurred band above topStart (if any), middle band, and below botEnd (if any)
            if (topStart > 0) {
                canvas.save()
                canvas.clipRect(0, 0, width, topStart)
                canvas.drawRenderNode(captureNode)
                canvas.restore()
            }

            if (botStart > topEnd) {
                canvas.save()
                canvas.clipRect(0, topEnd, width, botStart)
                canvas.drawRenderNode(captureNode)
                canvas.restore()
            }

            if (botEnd < height) {
                canvas.save()
                canvas.clipRect(0, botEnd, width, height)
                canvas.drawRenderNode(captureNode)
                canvas.restore()
            }

            // 2. Top progressive blur band (sigma max at top, 0 at topEnd)
            if (topH >= 4 && topEffect != null) {
                topBlurNode.setPosition(0, 0, width, topH)
                topBlurNode.setRenderEffect(topEffect)
                val tc = topBlurNode.beginRecording(width, topH)
                try {
                    tc.save()
                    tc.translate(0f, -topStart.toFloat())
                    tc.drawRenderNode(captureNode)
                    tc.restore()
                } finally {
                    topBlurNode.endRecording()
                }
                canvas.save()
                canvas.translate(0f, topStart.toFloat())
                canvas.clipRect(0, 0, width, topH)
                canvas.drawRenderNode(topBlurNode)
                canvas.restore()
            }

            // 3. Bottom progressive blur band (sigma 0 at botStart, max at botEnd)
            if (botH >= 4 && botEffect != null) {
                botBlurNode.setPosition(0, 0, width, botH)
                botBlurNode.setRenderEffect(botEffect)
                val bc = botBlurNode.beginRecording(width, botH)
                try {
                    bc.save()
                    bc.translate(0f, -botStart.toFloat())
                    bc.drawRenderNode(captureNode)
                    bc.restore()
                } finally {
                    botBlurNode.endRecording()
                }
                canvas.save()
                canvas.translate(0f, botStart.toFloat())
                canvas.clipRect(0, 0, width, botH)
                canvas.drawRenderNode(botBlurNode)
                canvas.restore()
            }

            return true
        }

        fun discard() {
            captureNode.discardDisplayList()
            topBlurNode.discardDisplayList()
            botBlurNode.discardDisplayList()
            topEffect = null
            botEffect = null
            cachedW = -1
            cachedH = -1
            cachedTopH = -1
            cachedBotH = -1
        }
    }

    companion object {
        private var blurCaptureDepth: Int = 0

        @JvmStatic
        fun enterBlurCapture() {
            blurCaptureDepth++
        }

        @JvmStatic
        fun exitBlurCapture() {
            if (blurCaptureDepth > 0) blurCaptureDepth--
        }

        @JvmStatic
        fun isBlurCapturing(): Boolean = blurCaptureDepth > 0

        @JvmStatic
        fun shouldUseHardwareProgressiveBlur(
            sdkInt: Int,
            isHardwareAccelerated: Boolean,
            glassEnabled: Boolean,
            progressiveEnabled: Boolean
        ): Boolean = glassEnabled && progressiveEnabled && isHardwareAccelerated && sdkInt >= Build.VERSION_CODES.TIRAMISU

        @JvmStatic
        fun computeEdgeSigma(blurStrength: Float, dpr: Float): Float {
            val b = blurStrength.coerceIn(0f, 1f)
            val safeDpr = dpr.coerceAtLeast(1f)
            return ((3.5f + 7.5f * b) * safeDpr).coerceIn(2f, 28f)
        }
    }
}
