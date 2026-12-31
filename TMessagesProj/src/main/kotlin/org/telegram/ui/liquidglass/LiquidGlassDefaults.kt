package org.telegram.ui.liquidglass

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Optical style parameters for a Liquid Glass surface.
 */
@Immutable
data class LiquidGlassStyle(
    val glassColor: Color,
    val thicknessDp: Float,
    val refractiveIndex: Float,
    val chromaticAberration: Float,
    val lightAngleDeg: Float,
    val lightIntensity: Float,
    val saturation: Float,
    val edgeAbsorption: Float,
    val fresnelStrength: Float
)

/**
 * Exact style presets for the Liquid Glass floating bottom dock and reusable surfaces.
 */
object LiquidGlassDefaults {

    fun dockBar(isDark: Boolean): LiquidGlassStyle = if (isDark) {
        LiquidGlassStyle(
            glassColor = Color(0x281B2531),
            thicknessDp = 16f,
            refractiveIndex = 1.24f,
            chromaticAberration = 0.35f,
            lightAngleDeg = -90f,
            lightIntensity = 0.95f,
            saturation = 1.40f,
            edgeAbsorption = 0.10f,
            fresnelStrength = 0.95f
        )
    } else {
        LiquidGlassStyle(
            glassColor = Color(0x8CF8F9FC),
            thicknessDp = 16f,
            refractiveIndex = 1.24f,
            chromaticAberration = 0.30f,
            lightAngleDeg = -90f,
            lightIntensity = 0.90f,
            saturation = 1.85f,
            edgeAbsorption = 0.08f,
            fresnelStrength = 0.85f
        )
    }

    val DockHeight: Dp = 62.dp
    val DockTrackPadding: Dp = 4.dp
    val LensHorizontalExpand: Dp = 12.dp
    val LensVerticalOverhang: Dp = 8.dp
    val DockPressedScale: Float = 1.025f
    val SelectedIconMaxScale: Float = 1.16f
    val RestingPillFadeThreshold: Float = 0.15f
    val OuterShadowOffsetY: Dp = 7.dp
    val OuterShadowBlur: Dp = 4.5.dp // 3.dp * 1.5
    val InnerShadowInset: Dp = 1.25.dp
}

/**
 * Reusable Liquid Glass card/panel surface with safe API 23-32 gradient + specular rim fallback.
 */
@Composable
fun LiquidGlassPanel(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    style: LiquidGlassStyle = LiquidGlassDefaults.dockBar(isDark),
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val density = LocalDensity.current
    val borderBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.14f))
        } else {
            listOf(Color.White.copy(alpha = 0.88f), Color.Black.copy(alpha = 0.06f), Color.White.copy(alpha = 0.55f))
        }
    )

    Box(
        modifier = modifier
            .shadow(elevation = if (isDark) 10.dp else 8.dp, shape = shape, clip = false)
            .clip(shape)
            .drawWithCache {
                val radiusPx = with(density) { cornerRadius.toPx() }
                val standaloneBrush = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    LiquidGlassShaders.createLightweightGlassBrush(
                        widthPx = size.width,
                        heightPx = size.height,
                        originX = 0f,
                        originY = 0f,
                        dpr = density.density,
                        cornerRadiusPx = radiusPx,
                        style = style
                    )
                } else null
                val fallbackBrush = Brush.verticalGradient(
                    colors = if (isDark) {
                        listOf(
                            Color(0x452A3646),
                            style.glassColor,
                            Color(0x30111822)
                        )
                    } else {
                        listOf(
                            Color(0xB8FFFFFF),
                            style.glassColor,
                            Color(0x78E6EAF2)
                        )
                    }
                )
                onDrawBehind {
                    if (standaloneBrush != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                        runCatching {
                            drawRect(brush = standaloneBrush)
                        }.onFailure {
                            drawRect(brush = fallbackBrush)
                        }
                    } else {
                        drawRect(brush = fallbackBrush)
                    }
                }
            }
            .border(width = 0.8.dp, brush = borderBrush, shape = shape),
        content = content
    )
}

/**
 * Reusable metaball / optical merging glass surface using LIQUID_GLASS_OPTICAL_STANDALONE_AGSL
 * on API 33+ and clean gradient fallback on API 23-32.
 */
@Composable
fun LiquidGlassOpticalSurface(
    isDark: Boolean,
    shapes: List<GlassShapeRect>,
    modifier: Modifier = Modifier,
    smoothK: Float = 24f,
    touchX: Float = 0f,
    touchY: Float = 0f,
    touchIntensity: Float = 0f,
    style: LiquidGlassStyle = LiquidGlassDefaults.dockBar(isDark),
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    Box(
        modifier = modifier.drawWithCache {
            val brush = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                LiquidGlassShaders.createOpticalMetaballBrush(
                    widthPx = size.width,
                    heightPx = size.height,
                    originX = 0f,
                    originY = 0f,
                    dpr = density.density,
                    shapes = shapes,
                    smoothK = smoothK * density.density,
                    touchX = touchX,
                    touchY = touchY,
                    touchIntensity = touchIntensity,
                    style = style
                )
            } else null
            val fallback = Brush.verticalGradient(
                colors = if (isDark) listOf(Color(0x38283444), Color(0x22141B24)) else listOf(Color(0xAAFFFFFF), Color(0x72E4E9F2))
            )
            onDrawBehind {
                if (brush != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    runCatching {
                        drawRect(brush = brush)
                    }.onFailure {
                        drawRect(brush = fallback)
                    }
                } else {
                    drawRect(brush = fallback)
                }
            }
        },
        content = content
    )
}

/**
 * Applies 2-pass chained PROGRESSIVE_BLUR_AGSL on API 33+ and falls back to a smooth gradient scrim
 * on older Android versions.
 */
fun Modifier.progressiveEdgeBlur(
    maxSigma: Float,
    falloff: Float = 1.6f,
    isBottomEdge: Boolean = true,
    fallbackColor: Color = Color(0x55000000)
): Modifier = this.then(
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Modifier.graphicsLayer {
            val effect = LiquidGlassShaders.createProgressiveBlurEffect(
                widthPx = size.width,
                heightPx = size.height,
                maxSigma = maxSigma,
                falloff = falloff,
                isBottomEdge = isBottomEdge
            )
            renderEffect = effect?.asComposeRenderEffect()
        }
    } else {
        Modifier.background(
            Brush.verticalGradient(
                colors = if (isBottomEdge) {
                    listOf(Color.Transparent, fallbackColor)
                } else {
                    listOf(fallbackColor, Color.Transparent)
                }
            )
        )
    }
)
