package org.telegram.ui.liquidglass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import kotlin.math.cos
import kotlin.math.sin

/**
 * Uniform contract constants and AGSL shaders for the Liquid Glass design system.
 *
 * AGSL Safety Rule:
 * - Live RenderEffect shaders declare `uniform shader uTexture;` and are ONLY ever bound
 *   through `RenderEffect.createRuntimeShaderEffect(shader, "uTexture")`.
 * - Standalone shaders do NOT declare `uniform shader` and are safe for `ShaderBrush(RuntimeShader)`.
 * - Every `RuntimeShader(...)` construction and uniform mutation is wrapped in `runCatching`.
 */
object LightweightGlassUniforms {
    const val TEXTURE = "uTexture"
    const val SIZE = "uSize"
    const val ORIGIN = "uOrigin"
    const val DPR = "uDpr"
    const val CORNER_RADIUS = "uCornerRadius"
    const val CORNER_RADII = "uCornerRadii"
    const val THICKNESS = "uThickness"
    const val REFRACTIVE_INDEX = "uRefractiveIndex"
    const val CHROMATIC_ABERRATION = "uChromaticAberration"
    const val LIGHT_DIRECTION = "uLightDirection"
    const val LIGHT_INTENSITY = "uLightIntensity"
    const val FRESNEL_STRENGTH = "uFresnelStrength"
    const val EDGE_ABSORPTION = "uEdgeAbsorption"
    const val SATURATION = "uSaturation"
    const val GLASS_COLOR = "uGlassColor"

    val ALL: List<String> = listOf(
        TEXTURE, SIZE, ORIGIN, DPR, CORNER_RADIUS, CORNER_RADII, THICKNESS,
        REFRACTIVE_INDEX, CHROMATIC_ABERRATION, LIGHT_DIRECTION, LIGHT_INTENSITY,
        FRESNEL_STRENGTH, EDGE_ABSORPTION, SATURATION, GLASS_COLOR
    )

    val STANDALONE: List<String> = ALL.filter { it != TEXTURE }
}

object LiquidGlassOpticalUniforms {
    const val TEXTURE = "uTexture"
    const val SIZE = "uSize"
    const val ORIGIN = "uOrigin"
    const val DPR = "uDpr"
    const val SHAPE_0 = "uShape0"
    const val SHAPE_1 = "uShape1"
    const val SHAPE_2 = "uShape2"
    const val SHAPE_RADII = "uShapeRadii"
    const val SHAPE_COUNT = "uShapeCount"
    const val SMOOTH_K = "uSmoothK"
    const val TOUCH_POSITION = "uTouchPosition"
    const val TOUCH_INTENSITY = "uTouchIntensity"
    const val THICKNESS = "uThickness"
    const val REFRACTIVE_INDEX = "uRefractiveIndex"
    const val CHROMATIC_ABERRATION = "uChromaticAberration"
    const val LIGHT_DIRECTION = "uLightDirection"
    const val LIGHT_INTENSITY = "uLightIntensity"
    const val FRESNEL_STRENGTH = "uFresnelStrength"
    const val EDGE_ABSORPTION = "uEdgeAbsorption"
    const val SATURATION = "uSaturation"
    const val GLASS_COLOR = "uGlassColor"

    val ALL: List<String> = listOf(
        TEXTURE, SIZE, ORIGIN, DPR, SHAPE_0, SHAPE_1, SHAPE_2, SHAPE_RADII,
        SHAPE_COUNT, SMOOTH_K, TOUCH_POSITION, TOUCH_INTENSITY, THICKNESS,
        REFRACTIVE_INDEX, CHROMATIC_ABERRATION, LIGHT_DIRECTION, LIGHT_INTENSITY,
        FRESNEL_STRENGTH, EDGE_ABSORPTION, SATURATION, GLASS_COLOR
    )

    val STANDALONE: List<String> = ALL.filter { it != TEXTURE }
}

object InteractiveIndicatorUniforms {
    const val TEXTURE = "uTexture"
    const val SIZE = "uSize"
    const val ORIGIN = "uOrigin"
    const val GLASS_COLOR = "uGlassColor"
    const val LIGHT_DIRECTION = "uLightDirection"
    const val LIGHT_INTENSITY = "uLightIntensity"
    const val AMBIENT_STRENGTH = "uAmbientStrength"
    const val SATURATION = "uSaturation"
    const val CHROMATIC_ABERRATION = "uChromaticAberration"
    const val CORNER_RADIUS = "uCornerRadius"
    const val DPR = "uDpr"
    const val GLOW_INTENSITY = "uGlowIntensity"
    const val INTERACTION_INTENSITY = "uInteractionIntensity"
    const val HAS_BACKGROUND = "uHasBackground"
    const val AMBIENT_RIM = "uAmbientRim"
    const val BASE_ALPHA_MULTIPLIER = "uBaseAlphaMultiplier"
    const val EDGE_ALPHA_MULTIPLIER = "uEdgeAlphaMultiplier"
    const val RIM_THICKNESS = "uRimThickness"
    const val RIM_SMOOTHING = "uRimSmoothing"
    const val EDGE_ABSORPTION = "uEdgeAbsorption"
    const val TEX_BOUNDS = "uTexBounds"
    const val VISIBILITY = "uVisibility"

    val ALL: List<String> = listOf(
        TEXTURE,
        SIZE,
        ORIGIN,
        GLASS_COLOR,
        LIGHT_DIRECTION,
        LIGHT_INTENSITY,
        AMBIENT_STRENGTH,
        SATURATION,
        CHROMATIC_ABERRATION,
        CORNER_RADIUS,
        DPR,
        GLOW_INTENSITY,
        INTERACTION_INTENSITY,
        HAS_BACKGROUND,
        AMBIENT_RIM,
        BASE_ALPHA_MULTIPLIER,
        EDGE_ALPHA_MULTIPLIER,
        RIM_THICKNESS,
        RIM_SMOOTHING,
        EDGE_ABSORPTION,
        TEX_BOUNDS,
        VISIBILITY
    )
}

object ProgressiveBlurUniforms {
    const val TEXTURE = "uTexture"
    const val SIZE = "uSize"
    const val DIRECTION = "uDirection"
    const val MAX_SIGMA = "uMaxSigma"
    const val FALLOFF = "uFalloff"
    const val EDGE_MODE = "uEdgeMode"

    val ALL: List<String> = listOf(
        TEXTURE, SIZE, DIRECTION, MAX_SIGMA, FALLOFF, EDGE_MODE
    )
}

object VoiceLiquidRippleUniforms {
    const val SIZE = "uSize"
    const val CENTER = "uCenter"
    const val DPR = "uDpr"
    const val TIME = "uTime"
    const val AMPLITUDE = "uAmplitude"
    const val ENERGY = "uEnergy"
    const val BASE_RADIUS = "uBaseRadius"
    const val ACCENT_COLOR = "uAccentColor"
    const val IS_DARK = "uIsDark"
    const val ALPHA = "uAlpha"

    val ALL: List<String> = listOf(
        SIZE, CENTER, DPR, TIME, AMPLITUDE, ENERGY, BASE_RADIUS, ACCENT_COLOR, IS_DARK, ALPHA
    )
}

object LiquidGlassShaders {

    /**
     * 1. LIGHTWEIGHT_GLASS_AGSL — Live RenderEffect shader for dock capsule, cards, and panels.
     */
    const val LIGHTWEIGHT_GLASS_AGSL: String = """
        uniform shader uTexture;
        uniform float2 uSize;
        uniform float2 uOrigin;
        uniform float uDpr;
        uniform float uCornerRadius;
        uniform float4 uCornerRadii;
        uniform float uThickness;
        uniform float uRefractiveIndex;
        uniform float uChromaticAberration;
        uniform float2 uLightDirection;
        uniform float uLightIntensity;
        uniform float uFresnelStrength;
        uniform float uEdgeAbsorption;
        uniform float uSaturation;
        uniform float4 uGlassColor;

        float selectCornerRadius(float2 p) {
            float hasRadii = uCornerRadii.x + uCornerRadii.y + uCornerRadii.z + uCornerRadii.w;
            if (hasRadii <= 0.001) {
                return uCornerRadius;
            }
            if (p.x >= 0.0) {
                return p.y < 0.0 ? uCornerRadii.y : uCornerRadii.z;
            } else {
                return p.y < 0.0 ? uCornerRadii.x : uCornerRadii.w;
            }
        }

        float sdRoundedBox(float2 p, float2 halfSize, float r) {
            float clampedR = min(r, min(halfSize.x, halfSize.y));
            float2 q = abs(p) - halfSize + clampedR;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - clampedR;
        }

        float2 sdNormal(float2 p, float2 halfSize, float r) {
            float eps = 1.0;
            float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 0.0001 ? g / len : float2(0.0, -1.0);
        }

        float3 applySaturation(float3 color, float sat) {
            float lum = dot(color, float3(0.2126, 0.7152, 0.0722));
            return clamp(mix(float3(lum), color, sat), 0.0, 1.0);
        }

        half4 main(float2 fragCoord) {
            float dpr = max(uDpr, 1.0);
            float2 local = fragCoord - uOrigin;
            float2 halfSize = max(uSize * 0.5, float2(1.0));
            float2 p = local - halfSize;

            float r = selectCornerRadius(p);
            float sd = sdRoundedBox(p, halfSize, r);
            float aa = 1.2;
            float mask = 1.0 - smoothstep(-aa, aa, sd);
            if (mask <= 0.001) {
                return uTexture.eval(fragCoord);
            }

            float thicknessPx = max(uThickness * dpr, 2.0);
            float d = clamp(-sd, 0.0, thicknessPx);
            float edgeT = 1.0 - (d / thicknessPx);
            float bevelCurve = edgeT * edgeT * (3.0 - 2.0 * edgeT);

            float2 n2 = sdNormal(p, halfSize, r);
            float sinTheta = pow(clamp(edgeT, 0.0, 1.0), 1.35);
            float cosTheta = sqrt(max(1.0 - sinTheta * sinTheta, 0.06));
            float3 n3 = normalize(float3(n2 * sinTheta, cosTheta));

            float ior = max(uRefractiveIndex, 1.08);
            float3 ray = refract(float3(0.0, 0.0, -1.0), n3, 1.0 / ior);
            float hDome = sqrt(max(d * (2.0 * thicknessPx - d), 0.0));
            float2 rimShift = ray.xy * ((hDome + 4.4 * thicknessPx) / max(-ray.z, 0.25));
            float maxShift = thicknessPx * 1.18;
            float shiftLen = length(rimShift);
            if (shiftLen > maxShift) {
                rimShift *= (maxShift / shiftLen);
            }

            // Convex magnifying-glass (lupa) interior pull toward capsule center
            float2 lupaPull = -p * (0.048 * (1.0 - edgeT * 0.35));
            float2 refractOffset = rimShift + lupaPull;

            // Prismatic RGB dispersion along the curved outer meniscus
            float caOffset = uChromaticAberration * dpr * 6.0 * bevelCurve;
            float2 minCoord = uOrigin + float2(0.5);
            float2 maxCoord = max(uOrigin + uSize - float2(0.5), uOrigin + float2(1.0));

            float2 coordR = clamp(fragCoord + refractOffset - n2 * caOffset, minCoord, maxCoord);
            float2 coordG = clamp(fragCoord + refractOffset, minCoord, maxCoord);
            float2 coordB = clamp(fragCoord + refractOffset + n2 * caOffset, minCoord, maxCoord);

            half4 sR = uTexture.eval(coordR);
            half4 sG = uTexture.eval(coordG);
            half4 sB = uTexture.eval(coordB);
            float3 baseColor = float3(sR.r, sG.g, sB.b);
            baseColor = applySaturation(baseColor, uSaturation);

            // Blend crystal-clear optical glass tint
            float3 tinted = mix(baseColor, uGlassColor.rgb, clamp(uGlassColor.a, 0.0, 1.0));

            // Meniscus edge depth darkening (physical glass thickness ring)
            float absorption = uEdgeAbsorption * 1.25 * smoothstep(0.55, 0.96, edgeT);
            tinted *= (1.0 - absorption);

            // Dual specular catchlights (top key + bottom caustic kick) + Fresnel rim + crisp lip
            float2 lightDir = normalize(length(uLightDirection) > 0.001 ? uLightDirection : float2(0.0, -1.0));
            float rimWidth = max(1.8 * dpr, 1.5);
            float rimBand = smoothstep(rimWidth * 2.1, 0.0, -sd);

            float ndlKey = max(dot(n2, lightDir), 0.0);
            float ndlKick = max(dot(n2, -lightDir), 0.0);
            float specKey = pow(max(ndlKey, 0.0001), 2.8) * uLightIntensity * 0.68 * rimBand;
            float specKick = pow(max(ndlKick, 0.0001), 3.6) * uLightIntensity * 0.34 * rimBand;

            float fresnel = pow(max(edgeT, 0.0001), 2.8) * uFresnelStrength * 0.42;
            float hairline = (1.0 - smoothstep(0.0, max(1.15 * dpr, 1.0), abs(sd + 0.55 * dpr))) * (0.30 + 0.38 * ndlKey);

            // Subtle chromatic shimmer glint along the outer lens edge
            float3 caRim = float3(0.07, 0.02, 0.11) * uChromaticAberration * rimBand;

            float3 outRgb = clamp(tinted + float3(specKey + specKick + fresnel * 0.60 + hairline * 0.72) + caRim, 0.0, 1.0);
            return half4(outRgb * mask, mask);
        }
    """

    /**
     * Standalone (no `uniform shader`) counterpart of LIGHTWEIGHT_GLASS_AGSL, safe for ShaderBrush.
     */
    const val LIGHTWEIGHT_GLASS_STANDALONE_AGSL: String = """
        uniform float2 uSize;
        uniform float2 uOrigin;
        uniform float uDpr;
        uniform float uCornerRadius;
        uniform float4 uCornerRadii;
        uniform float uThickness;
        uniform float uRefractiveIndex;
        uniform float uChromaticAberration;
        uniform float2 uLightDirection;
        uniform float uLightIntensity;
        uniform float uFresnelStrength;
        uniform float uEdgeAbsorption;
        uniform float uSaturation;
        uniform float4 uGlassColor;

        float selectCornerRadius(float2 p) {
            float hasRadii = uCornerRadii.x + uCornerRadii.y + uCornerRadii.z + uCornerRadii.w;
            if (hasRadii <= 0.001) {
                return uCornerRadius;
            }
            if (p.x >= 0.0) {
                return p.y < 0.0 ? uCornerRadii.y : uCornerRadii.z;
            } else {
                return p.y < 0.0 ? uCornerRadii.x : uCornerRadii.w;
            }
        }

        float sdRoundedBox(float2 p, float2 halfSize, float r) {
            float clampedR = min(r, min(halfSize.x, halfSize.y));
            float2 q = abs(p) - halfSize + clampedR;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - clampedR;
        }

        float2 sdNormal(float2 p, float2 halfSize, float r) {
            float eps = 1.0;
            float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 0.0001 ? g / len : float2(0.0, -1.0);
        }

        half4 main(float2 fragCoord) {
            float dpr = max(uDpr, 1.0);
            float2 local = fragCoord - uOrigin;
            float2 halfSize = max(uSize * 0.5, float2(1.0));
            float2 p = local - halfSize;

            float r = selectCornerRadius(p);
            float sd = sdRoundedBox(p, halfSize, r);
            float mask = 1.0 - smoothstep(-1.0, 1.0, sd);
            if (mask <= 0.001) {
                return half4(0.0);
            }

            float thicknessPx = max(uThickness * dpr, 2.0);
            float edgeT = 1.0 - clamp(-sd / thicknessPx, 0.0, 1.0);
            float2 n2 = sdNormal(p, halfSize, r);
            float2 lightDir = normalize(length(uLightDirection) > 0.001 ? uLightDirection : float2(0.0, -1.0));

            float ndlKey = max(dot(n2, lightDir), 0.0);
            float ndlKick = max(dot(n2, -lightDir), 0.0);
            float rimBand = smoothstep(max(2.4 * dpr, 2.0), 0.0, -sd);
            float spec = (pow(max(ndlKey, 0.0001), 2.8) * 0.68 + pow(max(ndlKick, 0.0001), 3.6) * 0.34) * uLightIntensity * rimBand;
            float fresnel = pow(max(edgeT, 0.0001), 2.8) * uFresnelStrength * 0.38;
            float hairline = (1.0 - smoothstep(0.0, max(1.15 * dpr, 1.0), abs(sd + 0.55 * dpr))) * (0.28 + 0.36 * ndlKey);
            float caHint = uChromaticAberration * rimBand * 0.14;
            float absorption = 1.0 - uEdgeAbsorption * 1.15 * smoothstep(0.55, 0.96, edgeT);
            float bodyAlpha = uGlassColor.a * (0.68 + 0.32 * edgeT);

            float3 col = clamp(
                uGlassColor.rgb * absorption +
                    float3(spec + fresnel + hairline * 0.6 + caHint * 1.1, spec + fresnel + hairline * 0.6 + caHint * 0.25, spec + fresnel + hairline * 0.6 + caHint * 1.45),
                0.0,
                1.0
            );
            float a = clamp(bodyAlpha + spec * 0.72 + fresnel * 0.52 + hairline * 0.55, 0.0, 1.0) * mask;
            return half4(col * a, a);
        }
    """

    /**
     * 2. LIQUID_GLASS_OPTICAL_AGSL — Metaball / merging liquid glass shapes with smooth-minimum SDF
     * and touch ripple wave.
     */
    const val LIQUID_GLASS_OPTICAL_AGSL: String = """
        uniform shader uTexture;
        uniform float2 uSize;
        uniform float2 uOrigin;
        uniform float uDpr;
        uniform float4 uShape0;
        uniform float4 uShape1;
        uniform float4 uShape2;
        uniform float3 uShapeRadii;
        uniform float uShapeCount;
        uniform float uSmoothK;
        uniform float2 uTouchPosition;
        uniform float uTouchIntensity;
        uniform float uThickness;
        uniform float uRefractiveIndex;
        uniform float uChromaticAberration;
        uniform float2 uLightDirection;
        uniform float uLightIntensity;
        uniform float uFresnelStrength;
        uniform float uEdgeAbsorption;
        uniform float uSaturation;
        uniform float4 uGlassColor;

        float sdRoundedRect(float2 p, float2 halfSize, float r) {
            float clampedR = min(r, min(halfSize.x, halfSize.y));
            float2 q = abs(p) - halfSize + clampedR;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - clampedR;
        }

        float smin(float a, float b, float k) {
            float safeK = max(k, 0.001);
            float h = clamp(0.5 + 0.5 * (b - a) / safeK, 0.0, 1.0);
            return mix(b, a, h) - safeK * h * (1.0 - h);
        }

        float sceneSdf(float2 local) {
            float d = sdRoundedRect(local - uShape0.xy, max(uShape0.zw * 0.5, float2(0.5)), uShapeRadii.x);
            if (uShapeCount > 1.5) {
                float d1 = sdRoundedRect(local - uShape1.xy, max(uShape1.zw * 0.5, float2(0.5)), uShapeRadii.y);
                d = smin(d, d1, uSmoothK);
            }
            if (uShapeCount > 2.5) {
                float d2 = sdRoundedRect(local - uShape2.xy, max(uShape2.zw * 0.5, float2(0.5)), uShapeRadii.z);
                d = smin(d, d2, uSmoothK);
            }
            return d;
        }

        float2 sceneNormal(float2 local) {
            float eps = 1.2;
            float dx = sceneSdf(local + float2(eps, 0.0)) - sceneSdf(local - float2(eps, 0.0));
            float dy = sceneSdf(local + float2(0.0, eps)) - sceneSdf(local - float2(0.0, eps));
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 0.0001 ? g / len : float2(0.0, -1.0);
        }

        float3 applySaturation(float3 color, float sat) {
            float lum = dot(color, float3(0.2126, 0.7152, 0.0722));
            return clamp(mix(float3(lum), color, sat), 0.0, 1.0);
        }

        half4 main(float2 fragCoord) {
            float dpr = max(uDpr, 1.0);
            float2 local = fragCoord - uOrigin;
            float sd = sceneSdf(local);
            float mask = 1.0 - smoothstep(-1.1, 1.1, sd);
            if (mask <= 0.001) {
                return uTexture.eval(fragCoord);
            }

            float thicknessPx = max(uThickness * dpr, 2.0);
            float edgeT = 1.0 - clamp(-sd / thicknessPx, 0.0, 1.0);
            float bevel = edgeT * edgeT * (3.0 - 2.0 * edgeT);
            float2 n2 = sceneNormal(local);

            // Touch light ripple wave
            float touchDist = length(local - uTouchPosition);
            float rippleDecay = exp(-touchDist / max(58.0 * dpr, 1.0));
            float rippleWave = sin(touchDist / max(8.0 * dpr, 1.0) - 1.6) * rippleDecay * uTouchIntensity;
            float touchGlow = rippleDecay * uTouchIntensity * 0.42;

            float2 refractOffset = -n2 * (max(uRefractiveIndex - 1.0, 0.0) * thicknessPx * 0.65 * bevel + rippleWave * 3.0 * dpr);
            float caOffset = uChromaticAberration * dpr * 3.0 * bevel;
            float2 maxCoord = max(uOrigin + uSize - float2(1.0), uOrigin + float2(1.0));

            float2 cR = clamp(fragCoord + refractOffset - n2 * caOffset, uOrigin, maxCoord);
            float2 cG = clamp(fragCoord + refractOffset, uOrigin, maxCoord);
            float2 cB = clamp(fragCoord + refractOffset + n2 * caOffset, uOrigin, maxCoord);

            float3 bg = float3(uTexture.eval(cR).r, uTexture.eval(cG).g, uTexture.eval(cB).b);
            bg = applySaturation(bg, uSaturation);
            float3 col = mix(bg, uGlassColor.rgb, clamp(uGlassColor.a, 0.0, 1.0));
            col *= (1.0 - uEdgeAbsorption * edgeT);

            float2 lightDir = normalize(length(uLightDirection) > 0.001 ? uLightDirection : float2(0.0, -1.0));
            float rimBand = smoothstep(max(2.0 * dpr, 1.5), 0.0, -sd);
            float ndlKey = max(dot(n2, lightDir), 0.0);
            float ndlKick = max(dot(n2, -lightDir), 0.0);
            float spec = (pow(max(ndlKey, 0.0001), 3.0) * 0.62 + pow(max(ndlKick, 0.0001), 4.0) * 0.30) * uLightIntensity * rimBand;
            float fresnel = pow(max(edgeT, 0.0001), 3.0) * uFresnelStrength * 0.38;

            float3 outRgb = clamp(col + float3(spec + fresnel * 0.55 + max(touchGlow + rippleWave * 0.14, 0.0)), 0.0, 1.0);
            return half4(outRgb * mask, mask);
        }
    """

    /**
     * Standalone (no `uniform shader`) counterpart of LIQUID_GLASS_OPTICAL_AGSL, safe for ShaderBrush.
     */
    const val LIQUID_GLASS_OPTICAL_STANDALONE_AGSL: String = """
        uniform float2 uSize;
        uniform float2 uOrigin;
        uniform float uDpr;
        uniform float4 uShape0;
        uniform float4 uShape1;
        uniform float4 uShape2;
        uniform float3 uShapeRadii;
        uniform float uShapeCount;
        uniform float uSmoothK;
        uniform float2 uTouchPosition;
        uniform float uTouchIntensity;
        uniform float uThickness;
        uniform float uRefractiveIndex;
        uniform float uChromaticAberration;
        uniform float2 uLightDirection;
        uniform float uLightIntensity;
        uniform float uFresnelStrength;
        uniform float uEdgeAbsorption;
        uniform float uSaturation;
        uniform float4 uGlassColor;

        float sdRoundedRect(float2 p, float2 halfSize, float r) {
            float clampedR = min(r, min(halfSize.x, halfSize.y));
            float2 q = abs(p) - halfSize + clampedR;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - clampedR;
        }

        float smin(float a, float b, float k) {
            float safeK = max(k, 0.001);
            float h = clamp(0.5 + 0.5 * (b - a) / safeK, 0.0, 1.0);
            return mix(b, a, h) - safeK * h * (1.0 - h);
        }

        float sceneSdf(float2 local) {
            float d = sdRoundedRect(local - uShape0.xy, max(uShape0.zw * 0.5, float2(0.5)), uShapeRadii.x);
            if (uShapeCount > 1.5) {
                float d1 = sdRoundedRect(local - uShape1.xy, max(uShape1.zw * 0.5, float2(0.5)), uShapeRadii.y);
                d = smin(d, d1, uSmoothK);
            }
            if (uShapeCount > 2.5) {
                float d2 = sdRoundedRect(local - uShape2.xy, max(uShape2.zw * 0.5, float2(0.5)), uShapeRadii.z);
                d = smin(d, d2, uSmoothK);
            }
            return d;
        }

        float2 sceneNormal(float2 local) {
            float eps = 1.2;
            float dx = sceneSdf(local + float2(eps, 0.0)) - sceneSdf(local - float2(eps, 0.0));
            float dy = sceneSdf(local + float2(0.0, eps)) - sceneSdf(local - float2(0.0, eps));
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 0.0001 ? g / len : float2(0.0, -1.0);
        }

        half4 main(float2 fragCoord) {
            float dpr = max(uDpr, 1.0);
            float2 local = fragCoord - uOrigin;
            float sd = sceneSdf(local);
            float mask = 1.0 - smoothstep(-1.1, 1.1, sd);
            if (mask <= 0.001) {
                return half4(0.0);
            }

            float thicknessPx = max(uThickness * dpr, 2.0);
            float edgeT = 1.0 - clamp(-sd / thicknessPx, 0.0, 1.0);
            float2 n2 = sceneNormal(local);
            float2 lightDir = normalize(length(uLightDirection) > 0.001 ? uLightDirection : float2(0.0, -1.0));
            float rimBand = smoothstep(max(2.0 * dpr, 1.5), 0.0, -sd);
            float ndl = max(dot(n2, lightDir), 0.0);

            float touchDist = length(local - uTouchPosition);
            float ripple = exp(-touchDist / max(58.0 * dpr, 1.0)) * uTouchIntensity * 0.35;
            float spec = pow(max(ndl, 0.0001), 3.0) * uLightIntensity * rimBand * 0.6;
            float fresnel = pow(max(edgeT, 0.0001), 3.0) * uFresnelStrength * 0.32;
            float caHint = uChromaticAberration * rimBand * 0.06;

            float3 col = clamp(uGlassColor.rgb * (1.0 - uEdgeAbsorption * edgeT) + float3(spec + fresnel + ripple + caHint, spec + fresnel + ripple, spec + fresnel + ripple), 0.0, 1.0);
            float a = clamp(uGlassColor.a + spec * 0.7 + fresnel * 0.5 + ripple * 0.4, 0.0, 1.0) * mask;
            return half4(col * a, a);
        }
    """

    /**
     * 3. INTERACTIVE_INDICATOR_AGSL — Crystal-clear lifted refractive lens for the floating dock.
     * Exact 22 uniforms matching InteractiveIndicatorUniforms.ALL.
     * - uGlassColor.a = 0.0, blur = 0.0 (zero frost)
     * - 14dp curved edge zone with quadratically stabilized lift (`stableLift = 1 - (1 - lift)^2`)
     * - Zero double-ghosting when `uHasBackground > 0.5` (`glassAlpha = uVisibility`)
     */
    const val INTERACTIVE_INDICATOR_AGSL: String = """
        uniform shader uTexture;
        uniform float2 uSize;
        uniform float2 uOrigin;
        uniform float4 uGlassColor;
        uniform float2 uLightDirection;
        uniform float uLightIntensity;
        uniform float uAmbientStrength;
        uniform float uSaturation;
        uniform float uChromaticAberration;
        uniform float uCornerRadius;
        uniform float uDpr;
        uniform float uGlowIntensity;
        uniform float uInteractionIntensity;
        uniform float uHasBackground;
        uniform float uAmbientRim;
        uniform float uBaseAlphaMultiplier;
        uniform float uEdgeAlphaMultiplier;
        uniform float uRimThickness;
        uniform float uRimSmoothing;
        uniform float uEdgeAbsorption;
        uniform float4 uTexBounds;
        uniform float uVisibility;

        float sdRoundedBox(float2 p, float2 halfSize, float r) {
            float clampedR = min(r, min(halfSize.x, halfSize.y));
            float2 q = abs(p) - halfSize + clampedR;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - clampedR;
        }

        float2 sdNormal(float2 p, float2 halfSize, float r) {
            float eps = 1.0;
            float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 0.0001 ? g / len : float2(0.0, -1.0);
        }

        float3 applySaturation(float3 color, float sat) {
            float lum = dot(color, float3(0.2126, 0.7152, 0.0722));
            return clamp(mix(float3(lum), color, sat), 0.0, 1.0);
        }

        half4 main(float2 fragCoord) {
            float dpr = max(uDpr, 1.0);
            float2 local = fragCoord - uOrigin;
            float2 halfSize = max(uSize * 0.5, float2(1.0));
            float2 p = local - halfSize;

            float sd = sdRoundedBox(p, halfSize, uCornerRadius);
            float aa = 1.15;
            float mask = 1.0 - smoothstep(-aa, aa, sd);
            if (mask <= 0.001 || uVisibility <= 0.001) {
                return half4(0.0);
            }

            // Quadratic stabilization eliminates spring jitter in refraction
            float rawLift = clamp(uInteractionIntensity, 0.0, 1.0);
            float invLift = 1.0 - rawLift;
            float stableLift = 1.0 - invLift * invLift;

            // Curved meniscus edge zone clamped proportionally so compact pills keep razor-sharp readable text
            float minHalf = min(halfSize.x, halfSize.y);
            float edgeZone = min(14.0 * dpr, minHalf * 0.34);
            float distInside = max(-sd, 0.0);
            float edgeT = 1.0 - clamp(distInside / max(edgeZone, 1.0), 0.0, 1.0);
            float curvedEdge = edgeT * edgeT * (3.0 - 2.0 * edgeT);

            float2 n2 = sdNormal(p, halfSize, uCornerRadius);
            float sinTheta = pow(clamp(edgeT, 0.0, 1.0), 1.45);
            float cosTheta = sqrt(max(1.0 - sinTheta * sinTheta, 0.08));
            float3 n3 = normalize(float3(n2 * sinTheta, cosTheta));
            float3 ray = refract(float3(0.0, 0.0, -1.0), n3, 1.0 / 1.38);
            float hDome = sqrt(max(distInside * (2.0 * edgeZone - distInside), 0.0));
            float2 rimShift = ray.xy * ((hDome + 2.0 * edgeZone) / max(-ray.z, 0.30)) * stableLift;
            float maxRimShift = edgeZone * 0.40 * curvedEdge * stableLift;
            float rLen = length(rimShift);
            if (rLen > maxRimShift && rLen > 0.0001) {
                rimShift *= (maxRimShift / rLen);
            }

            // Gentle convex water-drop interior lupa magnification capped so letters stay crisp
            float2 lupaPull = -p * (0.026 * stableLift);
            float maxLupa = min(1.8 * dpr, minHalf * 0.12);
            float lLen = length(lupaPull);
            if (lLen > maxLupa && lLen > 0.0001) {
                lupaPull *= (maxLupa / lLen);
            }
            float2 uvOffset = rimShift + lupaPull;

            // Chromatic dispersion restricted strictly to the outermost curved meniscus lip
            float caEdge = pow(clamp(edgeT, 0.0, 1.0), 2.6);
            float caStrength = uChromaticAberration * dpr * 1.55 * caEdge * stableLift;
            float2 boundsMin = uTexBounds.xy;
            float2 boundsMax = max(uTexBounds.zw, boundsMin + float2(1.0));

            float2 coordR = clamp(fragCoord + uvOffset - n2 * caStrength, boundsMin, boundsMax);
            float2 coordG = clamp(fragCoord + uvOffset, boundsMin, boundsMax);
            float2 coordB = clamp(fragCoord + uvOffset + n2 * caStrength, boundsMin, boundsMax);

            half4 sR = uTexture.eval(coordR);
            half4 sG = uTexture.eval(coordG);
            half4 sB = uTexture.eval(coordB);
            float3 refracted = float3(sR.r, sG.g, sB.b);
            float sampledAlpha = max(sG.a, max(sR.a, sB.a));

            refracted = applySaturation(refracted, uSaturation);

            // Crystal-clear interior (uGlassColor.a = 0.0 by default)
            float3 glassRgb = mix(refracted, uGlassColor.rgb, clamp(uGlassColor.a, 0.0, 1.0));

            // Meniscus edge absorption
            float meniscus = smoothstep(0.35, 1.0, edgeT) * uEdgeAbsorption * stableLift;
            glassRgb *= (1.0 - meniscus);

            // Lighting: key + opposing kick specular, vertical bevel, Fresnel rim, subtle glow
            float2 lightDir = normalize(length(uLightDirection) > 0.001 ? uLightDirection : float2(0.0, -1.0));
            float rimWidthPx = max(uRimThickness * dpr, 0.8);
            float rimSmoothPx = max(uRimSmoothing * dpr, 0.8);
            float rimMask = 1.0 - smoothstep(rimWidthPx, rimWidthPx + rimSmoothPx, distInside);

            float ndlKey = max(dot(n2, lightDir), 0.0);
            float ndlKick = max(dot(n2, -lightDir), 0.0);

            float specKey = pow(max(ndlKey, 0.0001), 2.8) * uLightIntensity * 0.78 * rimMask;
            float specKick = pow(max(ndlKick, 0.0001), 3.6) * uLightIntensity * 0.36 * rimMask;

            float verticalCoord = clamp((p.y / halfSize.y), -1.0, 1.0);
            float topBevel = smoothstep(0.25, -1.0, verticalCoord) * (0.09 + 0.06 * stableLift);
            float bottomBevel = smoothstep(0.2, 1.0, verticalCoord) * (0.05 * stableLift);

            float fresnel = pow(max(edgeT, 0.0001), 3.0) * (uAmbientRim * 0.42 + uAmbientStrength * 0.24) * stableLift;
            float innerGlow = (1.0 - edgeT) * uGlowIntensity * 0.05 * stableLift;

            // Subtle neutral optical shimmer glint right on the outer edge
            float3 caRim = float3(0.018, 0.015, 0.022) * uChromaticAberration * rimMask * stableLift;

            float3 litRgb = clamp(
                glassRgb + float3(specKey + specKick + fresnel + topBevel + innerGlow) - float3(bottomBevel) + caRim,
                0.0,
                1.0
            );

            // Prevent double-ghosting when replacing a live background layer
            float glassAlpha;
            if (uHasBackground > 0.5) {
                glassAlpha = uVisibility * mask;
                return half4(litRgb * glassAlpha, glassAlpha);
            } else {
                float rimAlpha = rimMask * uEdgeAlphaMultiplier;
                float baseAlpha = uBaseAlphaMultiplier * sampledAlpha;
                glassAlpha = clamp(max(baseAlpha, rimAlpha) * uVisibility, 0.0, 1.0) * mask;
                return half4(litRgb * glassAlpha, glassAlpha);
            }
        }
    """

    /**
     * 4. PROGRESSIVE_BLUR_AGSL — Variable-sigma separable Gaussian blur for top/bottom screen edges.
     * Executed in 2 passes (horizontal + vertical) via RenderEffect.createChainEffect.
     */
    const val PROGRESSIVE_BLUR_AGSL: String = """
        uniform shader uTexture;
        uniform float2 uSize;
        uniform float2 uDirection;
        uniform float uMaxSigma;
        uniform float uFalloff;
        uniform float uEdgeMode;

        half4 main(float2 fragCoord) {
            float safeHeight = max(uSize.y, 1.0);
            float ny = clamp(fragCoord.y / safeHeight, 0.0, 1.0);
            // uEdgeMode < 0.5 => top edge fades downward; uEdgeMode >= 0.5 => bottom edge fades upward
            float g = uEdgeMode < 0.5 ? ny : (1.0 - ny);
            float sigma = uMaxSigma * pow(max(1.0 - g, 0.0001), max(uFalloff, 0.01));

            if (sigma < 0.25) {
                return uTexture.eval(fragCoord);
            }

            float invTwoSigmaSq = 1.0 / (2.0 * sigma * sigma);
            float2 maxCoord = max(uSize - float2(1.0), float2(1.0));
            half4 sum = half4(0.0);
            float weightSum = 0.0;

            for (int i = -6; i <= 6; i++) {
                float fi = float(i);
                float offsetPx = fi * (sigma / 2.2);
                float w = exp(-(offsetPx * offsetPx) * invTwoSigmaSq);
                float2 sampleCoord = clamp(fragCoord + uDirection * offsetPx, float2(0.0), maxCoord);
                sum += uTexture.eval(sampleCoord) * w;
                weightSum += w;
            }

            return weightSum > 0.0001 ? sum / weightSum : uTexture.eval(fragCoord);
        }
    """

    /**
     * 5. VOICE_LIQUID_RIPPLE_AGSL — Standalone (zero `uniform shader`) water-glass acoustic ripple
     * shader for the voice recording orb. Safe for `Paint.shader` on API 33+ hardware canvases.
     */
    const val VOICE_LIQUID_RIPPLE_AGSL: String = """
        uniform float2 uSize;
        uniform float2 uCenter;
        uniform float uDpr;
        uniform float uTime;
        uniform float uAmplitude;
        uniform float uEnergy;
        uniform float uBaseRadius;
        uniform float4 uAccentColor;
        uniform float uIsDark;
        uniform float uAlpha;

        half4 main(float2 fragCoord) {
            float dpr = max(uDpr, 1.0);
            float2 rel = fragCoord - uCenter;
            float dist = length(rel);
            float maxDist = max(uBaseRadius * 2.55, 8.0);
            if (dist > maxDist || uAlpha <= 0.001) {
                return half4(0.0);
            }

            float angle = atan(rel.y, rel.x);
            float amp = clamp(uAmplitude, 0.0, 1.0);
            float energy = clamp(uEnergy, 0.0, 1.0);

            // 4-mode organic harmonic water distortion driven by voice amplitude & tone energy
            float h1 = sin(angle * 2.0 + uTime * 3.1) * (0.045 + 0.14 * energy);
            float h2 = cos(angle * 3.0 - uTime * 4.4) * (0.032 + 0.11 * amp);
            float h3 = sin(angle * 5.0 + uTime * 6.2) * (0.020 + 0.08 * energy);
            float h4 = cos(angle * 7.0 - uTime * 5.3) * (0.014 + 0.05 * amp * energy);
            float harmonic = (h1 + h2 + h3 + h4) * uBaseRadius * (0.35 + 0.65 * amp);

            float dNorm = (dist - harmonic) / max(uBaseRadius, 1.0);
            // Only draw outside the inner orb core
            float outerMask = smoothstep(0.72, 1.02, dist / max(uBaseRadius, 1.0));
            float env = outerMask * (1.0 - smoothstep(1.45, 2.52, dist / max(uBaseRadius, 1.0)));

            // Travelling concentric water-glass wave rings
            float waveSpeed = 4.6 + 3.2 * energy;
            float waveFreq = 11.5 + 3.5 * energy;
            float phase = dNorm * waveFreq - uTime * waveSpeed;
            float wPrimary = sin(phase);
            float wSecondary = sin(dNorm * (waveFreq * 1.48) - uTime * (waveSpeed * 1.24) + 1.3);
            float crest = pow(max(wPrimary * 0.62 + wSecondary * 0.38, 0.0), 3.0);

            // Analytical radial caustic normal & specular light
            float2 dir = dist > 0.001 ? rel / dist : float2(0.0, -1.0);
            float2 lightDir = normalize(float2(-0.35, -0.94));
            float spec = pow(max(dot(dir, lightDir), 0.0), 2.5) * 0.72 + pow(max(dot(dir, -lightDir), 0.0), 3.2) * 0.38;

            // Chromatic R/G/B wave-crest dispersion (prism water-glass shimmer)
            float disp = (0.28 + 0.55 * energy) * 0.45;
            float cR = pow(max(sin(phase + disp), 0.0), 3.2);
            float cG = crest;
            float cB = pow(max(sin(phase - disp), 0.0), 3.2);

            float bodyGlow = (0.14 + 0.34 * amp + 0.22 * energy) * exp(-max(dNorm - 0.95, 0.0) * 1.85);
            float3 prism = float3(cR, cG, cB) * (0.45 + 0.65 * amp + 0.45 * energy);
            float3 waterTint = mix(uAccentColor.rgb, float3(0.72, 0.92, 1.0), 0.42);
            float3 causticColor = waterTint * bodyGlow + prism * (0.48 + 0.65 * spec) * (uIsDark > 0.5 ? 1.05 : 0.88);
            float rimSpark = crest * spec * (0.35 + 0.55 * amp + 0.40 * energy);
            float3 outRgb = clamp(causticColor + float3(rimSpark), 0.0, 1.0);

            float outA = clamp((bodyGlow * 0.62 + crest * (0.34 + 0.38 * amp + 0.25 * energy)) * env * uAlpha, 0.0, 0.88);
            return half4(outRgb * outA, outA);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createLightweightGlassEffect(
        widthPx: Float,
        heightPx: Float,
        originX: Float,
        originY: Float,
        dpr: Float,
        cornerRadiusPx: Float,
        style: LiquidGlassStyle,
        cornerRadii: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
        blurRadiusPx: Float = 0f
    ): RenderEffect? = runCatching {
        val shader = RuntimeShader(LIGHTWEIGHT_GLASS_AGSL)
        val angleRad = Math.toRadians(style.lightAngleDeg.toDouble())
        shader.setFloatUniform(LightweightGlassUniforms.SIZE, widthPx.coerceAtLeast(1f), heightPx.coerceAtLeast(1f))
        shader.setFloatUniform(LightweightGlassUniforms.ORIGIN, originX, originY)
        shader.setFloatUniform(LightweightGlassUniforms.DPR, dpr.coerceAtLeast(1f))
        shader.setFloatUniform(LightweightGlassUniforms.CORNER_RADIUS, cornerRadiusPx)
        shader.setFloatUniform(
            LightweightGlassUniforms.CORNER_RADII,
            cornerRadii.getOrElse(0) { 0f },
            cornerRadii.getOrElse(1) { 0f },
            cornerRadii.getOrElse(2) { 0f },
            cornerRadii.getOrElse(3) { 0f }
        )
        shader.setFloatUniform(LightweightGlassUniforms.THICKNESS, style.thicknessDp)
        shader.setFloatUniform(LightweightGlassUniforms.REFRACTIVE_INDEX, style.refractiveIndex)
        shader.setFloatUniform(LightweightGlassUniforms.CHROMATIC_ABERRATION, style.chromaticAberration)
        shader.setFloatUniform(
            LightweightGlassUniforms.LIGHT_DIRECTION,
            cos(angleRad).toFloat(),
            sin(angleRad).toFloat()
        )
        shader.setFloatUniform(LightweightGlassUniforms.LIGHT_INTENSITY, style.lightIntensity)
        shader.setFloatUniform(LightweightGlassUniforms.FRESNEL_STRENGTH, style.fresnelStrength)
        shader.setFloatUniform(LightweightGlassUniforms.EDGE_ABSORPTION, style.edgeAbsorption)
        shader.setFloatUniform(LightweightGlassUniforms.SATURATION, style.saturation)
        shader.setFloatUniform(
            LightweightGlassUniforms.GLASS_COLOR,
            style.glassColor.red,
            style.glassColor.green,
            style.glassColor.blue,
            style.glassColor.alpha
        )
        val shaderEffect = RenderEffect.createRuntimeShaderEffect(shader, LightweightGlassUniforms.TEXTURE)
        if (blurRadiusPx > 0.5f) {
            val blurEffect = RenderEffect.createBlurEffect(
                blurRadiusPx,
                blurRadiusPx,
                android.graphics.Shader.TileMode.CLAMP
            )
            RenderEffect.createChainEffect(shaderEffect, blurEffect)
        } else {
            shaderEffect
        }
    }.getOrNull()

    /**
     * Safe standalone ShaderBrush factory (uses LIGHTWEIGHT_GLASS_STANDALONE_AGSL with zero `uniform shader`).
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createLightweightGlassBrush(
        widthPx: Float,
        heightPx: Float,
        originX: Float,
        originY: Float,
        dpr: Float,
        cornerRadiusPx: Float,
        style: LiquidGlassStyle,
        cornerRadii: FloatArray = floatArrayOf(0f, 0f, 0f, 0f)
    ): ShaderBrush? = runCatching {
        val shader = RuntimeShader(LIGHTWEIGHT_GLASS_STANDALONE_AGSL)
        val angleRad = Math.toRadians(style.lightAngleDeg.toDouble())
        shader.setFloatUniform(LightweightGlassUniforms.SIZE, widthPx.coerceAtLeast(1f), heightPx.coerceAtLeast(1f))
        shader.setFloatUniform(LightweightGlassUniforms.ORIGIN, originX, originY)
        shader.setFloatUniform(LightweightGlassUniforms.DPR, dpr.coerceAtLeast(1f))
        shader.setFloatUniform(LightweightGlassUniforms.CORNER_RADIUS, cornerRadiusPx)
        shader.setFloatUniform(
            LightweightGlassUniforms.CORNER_RADII,
            cornerRadii.getOrElse(0) { 0f },
            cornerRadii.getOrElse(1) { 0f },
            cornerRadii.getOrElse(2) { 0f },
            cornerRadii.getOrElse(3) { 0f }
        )
        shader.setFloatUniform(LightweightGlassUniforms.THICKNESS, style.thicknessDp)
        shader.setFloatUniform(LightweightGlassUniforms.REFRACTIVE_INDEX, style.refractiveIndex)
        shader.setFloatUniform(LightweightGlassUniforms.CHROMATIC_ABERRATION, style.chromaticAberration)
        shader.setFloatUniform(
            LightweightGlassUniforms.LIGHT_DIRECTION,
            cos(angleRad).toFloat(),
            sin(angleRad).toFloat()
        )
        shader.setFloatUniform(LightweightGlassUniforms.LIGHT_INTENSITY, style.lightIntensity)
        shader.setFloatUniform(LightweightGlassUniforms.FRESNEL_STRENGTH, style.fresnelStrength)
        shader.setFloatUniform(LightweightGlassUniforms.EDGE_ABSORPTION, style.edgeAbsorption)
        shader.setFloatUniform(LightweightGlassUniforms.SATURATION, style.saturation)
        shader.setFloatUniform(
            LightweightGlassUniforms.GLASS_COLOR,
            style.glassColor.red,
            style.glassColor.green,
            style.glassColor.blue,
            style.glassColor.alpha
        )
        ShaderBrush(shader)
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createOpticalMetaballEffect(
        widthPx: Float,
        heightPx: Float,
        originX: Float,
        originY: Float,
        dpr: Float,
        shapes: List<GlassShapeRect>,
        smoothK: Float,
        touchX: Float,
        touchY: Float,
        touchIntensity: Float,
        style: LiquidGlassStyle
    ): RenderEffect? = runCatching {
        val shader = RuntimeShader(LIQUID_GLASS_OPTICAL_AGSL)
        val angleRad = Math.toRadians(style.lightAngleDeg.toDouble())
        val s0 = shapes.getOrElse(0) { GlassShapeRect(widthPx * 0.5f, heightPx * 0.5f, widthPx, heightPx, 24f * dpr) }
        val s1 = shapes.getOrElse(1) { s0 }
        val s2 = shapes.getOrElse(2) { s0 }
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SIZE, widthPx.coerceAtLeast(1f), heightPx.coerceAtLeast(1f))
        shader.setFloatUniform(LiquidGlassOpticalUniforms.ORIGIN, originX, originY)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.DPR, dpr.coerceAtLeast(1f))
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_0, s0.centerX, s0.centerY, s0.width, s0.height)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_1, s1.centerX, s1.centerY, s1.width, s1.height)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_2, s2.centerX, s2.centerY, s2.width, s2.height)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_RADII, s0.radiusPx, s1.radiusPx, s2.radiusPx)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_COUNT, shapes.size.coerceIn(1, 3).toFloat())
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SMOOTH_K, smoothK.coerceAtLeast(1f))
        shader.setFloatUniform(LiquidGlassOpticalUniforms.TOUCH_POSITION, touchX, touchY)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.TOUCH_INTENSITY, touchIntensity.coerceIn(0f, 1f))
        shader.setFloatUniform(LiquidGlassOpticalUniforms.THICKNESS, style.thicknessDp)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.REFRACTIVE_INDEX, style.refractiveIndex)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.CHROMATIC_ABERRATION, style.chromaticAberration)
        shader.setFloatUniform(
            LiquidGlassOpticalUniforms.LIGHT_DIRECTION,
            cos(angleRad).toFloat(),
            sin(angleRad).toFloat()
        )
        shader.setFloatUniform(LiquidGlassOpticalUniforms.LIGHT_INTENSITY, style.lightIntensity)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.FRESNEL_STRENGTH, style.fresnelStrength)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.EDGE_ABSORPTION, style.edgeAbsorption)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SATURATION, style.saturation)
        shader.setFloatUniform(
            LiquidGlassOpticalUniforms.GLASS_COLOR,
            style.glassColor.red,
            style.glassColor.green,
            style.glassColor.blue,
            style.glassColor.alpha
        )
        RenderEffect.createRuntimeShaderEffect(shader, LiquidGlassOpticalUniforms.TEXTURE)
    }.getOrNull()

    /**
     * Safe standalone ShaderBrush factory (uses LIQUID_GLASS_OPTICAL_STANDALONE_AGSL with zero `uniform shader`).
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createOpticalMetaballBrush(
        widthPx: Float,
        heightPx: Float,
        originX: Float,
        originY: Float,
        dpr: Float,
        shapes: List<GlassShapeRect>,
        smoothK: Float,
        touchX: Float,
        touchY: Float,
        touchIntensity: Float,
        style: LiquidGlassStyle
    ): ShaderBrush? = runCatching {
        val shader = RuntimeShader(LIQUID_GLASS_OPTICAL_STANDALONE_AGSL)
        val angleRad = Math.toRadians(style.lightAngleDeg.toDouble())
        val s0 = shapes.getOrElse(0) { GlassShapeRect(widthPx * 0.5f, heightPx * 0.5f, widthPx, heightPx, 24f * dpr) }
        val s1 = shapes.getOrElse(1) { s0 }
        val s2 = shapes.getOrElse(2) { s0 }
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SIZE, widthPx.coerceAtLeast(1f), heightPx.coerceAtLeast(1f))
        shader.setFloatUniform(LiquidGlassOpticalUniforms.ORIGIN, originX, originY)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.DPR, dpr.coerceAtLeast(1f))
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_0, s0.centerX, s0.centerY, s0.width, s0.height)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_1, s1.centerX, s1.centerY, s1.width, s1.height)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_2, s2.centerX, s2.centerY, s2.width, s2.height)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_RADII, s0.radiusPx, s1.radiusPx, s2.radiusPx)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SHAPE_COUNT, shapes.size.coerceIn(1, 3).toFloat())
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SMOOTH_K, smoothK.coerceAtLeast(1f))
        shader.setFloatUniform(LiquidGlassOpticalUniforms.TOUCH_POSITION, touchX, touchY)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.TOUCH_INTENSITY, touchIntensity.coerceIn(0f, 1f))
        shader.setFloatUniform(LiquidGlassOpticalUniforms.THICKNESS, style.thicknessDp)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.REFRACTIVE_INDEX, style.refractiveIndex)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.CHROMATIC_ABERRATION, style.chromaticAberration)
        shader.setFloatUniform(
            LiquidGlassOpticalUniforms.LIGHT_DIRECTION,
            cos(angleRad).toFloat(),
            sin(angleRad).toFloat()
        )
        shader.setFloatUniform(LiquidGlassOpticalUniforms.LIGHT_INTENSITY, style.lightIntensity)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.FRESNEL_STRENGTH, style.fresnelStrength)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.EDGE_ABSORPTION, style.edgeAbsorption)
        shader.setFloatUniform(LiquidGlassOpticalUniforms.SATURATION, style.saturation)
        shader.setFloatUniform(
            LiquidGlassOpticalUniforms.GLASS_COLOR,
            style.glassColor.red,
            style.glassColor.green,
            style.glassColor.blue,
            style.glassColor.alpha
        )
        ShaderBrush(shader)
    }.getOrNull()

    /**
     * Binds all 22 uniforms of INTERACTIVE_INDICATOR_AGSL to a RenderEffect.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createInteractiveIndicatorEffect(
        lensWidthPx: Float,
        lensHeightPx: Float,
        lensOriginX: Float,
        lensOriginY: Float,
        cornerRadiusPx: Float,
        dpr: Float,
        glassColor: Color,
        lightAngleDeg: Float,
        lightIntensity: Float,
        ambientStrength: Float,
        saturation: Float,
        chromaticAberration: Float,
        glowIntensity: Float,
        interactionIntensity: Float,
        hasBackground: Boolean,
        ambientRim: Float,
        baseAlphaMultiplier: Float,
        edgeAlphaMultiplier: Float,
        rimThicknessDp: Float,
        rimSmoothingDp: Float,
        edgeAbsorption: Float,
        texMinX: Float,
        texMinY: Float,
        texMaxX: Float,
        texMaxY: Float,
        visibility: Float
    ): RenderEffect? = runCatching {
        val shader = RuntimeShader(INTERACTIVE_INDICATOR_AGSL)
        val angleRad = Math.toRadians(lightAngleDeg.toDouble())
        shader.setFloatUniform(
            InteractiveIndicatorUniforms.SIZE,
            lensWidthPx.coerceAtLeast(1f),
            lensHeightPx.coerceAtLeast(1f)
        )
        shader.setFloatUniform(InteractiveIndicatorUniforms.ORIGIN, lensOriginX, lensOriginY)
        shader.setFloatUniform(
            InteractiveIndicatorUniforms.GLASS_COLOR,
            glassColor.red,
            glassColor.green,
            glassColor.blue,
            0.0f // Crystal clear optical lens (uGlassColor.a = 0.0, blur = 0.0)
        )
        shader.setFloatUniform(
            InteractiveIndicatorUniforms.LIGHT_DIRECTION,
            cos(angleRad).toFloat(),
            sin(angleRad).toFloat()
        )
        shader.setFloatUniform(InteractiveIndicatorUniforms.LIGHT_INTENSITY, lightIntensity)
        shader.setFloatUniform(InteractiveIndicatorUniforms.AMBIENT_STRENGTH, ambientStrength)
        shader.setFloatUniform(InteractiveIndicatorUniforms.SATURATION, saturation)
        shader.setFloatUniform(InteractiveIndicatorUniforms.CHROMATIC_ABERRATION, chromaticAberration)
        shader.setFloatUniform(InteractiveIndicatorUniforms.CORNER_RADIUS, cornerRadiusPx)
        shader.setFloatUniform(InteractiveIndicatorUniforms.DPR, dpr.coerceAtLeast(1f))
        shader.setFloatUniform(InteractiveIndicatorUniforms.GLOW_INTENSITY, glowIntensity)
        shader.setFloatUniform(InteractiveIndicatorUniforms.INTERACTION_INTENSITY, interactionIntensity.coerceIn(0f, 1f))
        shader.setFloatUniform(InteractiveIndicatorUniforms.HAS_BACKGROUND, if (hasBackground) 1.0f else 0.0f)
        shader.setFloatUniform(InteractiveIndicatorUniforms.AMBIENT_RIM, ambientRim)
        shader.setFloatUniform(InteractiveIndicatorUniforms.BASE_ALPHA_MULTIPLIER, baseAlphaMultiplier)
        shader.setFloatUniform(InteractiveIndicatorUniforms.EDGE_ALPHA_MULTIPLIER, edgeAlphaMultiplier)
        shader.setFloatUniform(InteractiveIndicatorUniforms.RIM_THICKNESS, rimThicknessDp)
        shader.setFloatUniform(InteractiveIndicatorUniforms.RIM_SMOOTHING, rimSmoothingDp)
        shader.setFloatUniform(InteractiveIndicatorUniforms.EDGE_ABSORPTION, edgeAbsorption)
        shader.setFloatUniform(
            InteractiveIndicatorUniforms.TEX_BOUNDS,
            texMinX,
            texMinY,
            texMaxX.coerceAtLeast(texMinX + 1f),
            texMaxY.coerceAtLeast(texMinY + 1f)
        )
        shader.setFloatUniform(InteractiveIndicatorUniforms.VISIBILITY, visibility.coerceIn(0f, 1f))
        RenderEffect.createRuntimeShaderEffect(shader, InteractiveIndicatorUniforms.TEXTURE)
    }.getOrNull()

    /**
     * 2-pass chained progressive Gaussian blur (horizontal + vertical) for top/bottom screen edges.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createProgressiveBlurEffect(
        widthPx: Float,
        heightPx: Float,
        maxSigma: Float,
        falloff: Float = 1.6f,
        isBottomEdge: Boolean = true
    ): RenderEffect? = runCatching {
        val safeW = widthPx.coerceAtLeast(1f)
        val safeH = heightPx.coerceAtLeast(1f)
        val edgeMode = if (isBottomEdge) 1.0f else 0.0f

        val hShader = RuntimeShader(PROGRESSIVE_BLUR_AGSL)
        hShader.setFloatUniform(ProgressiveBlurUniforms.SIZE, safeW, safeH)
        hShader.setFloatUniform(ProgressiveBlurUniforms.DIRECTION, 1.0f, 0.0f)
        hShader.setFloatUniform(ProgressiveBlurUniforms.MAX_SIGMA, maxSigma.coerceAtLeast(0f))
        hShader.setFloatUniform(ProgressiveBlurUniforms.FALLOFF, falloff.coerceAtLeast(0.01f))
        hShader.setFloatUniform(ProgressiveBlurUniforms.EDGE_MODE, edgeMode)

        val vShader = RuntimeShader(PROGRESSIVE_BLUR_AGSL)
        vShader.setFloatUniform(ProgressiveBlurUniforms.SIZE, safeW, safeH)
        vShader.setFloatUniform(ProgressiveBlurUniforms.DIRECTION, 0.0f, 1.0f)
        vShader.setFloatUniform(ProgressiveBlurUniforms.MAX_SIGMA, maxSigma.coerceAtLeast(0f))
        vShader.setFloatUniform(ProgressiveBlurUniforms.FALLOFF, falloff.coerceAtLeast(0.01f))
        vShader.setFloatUniform(ProgressiveBlurUniforms.EDGE_MODE, edgeMode)

        val horizontal = RenderEffect.createRuntimeShaderEffect(hShader, ProgressiveBlurUniforms.TEXTURE)
        val vertical = RenderEffect.createRuntimeShaderEffect(vShader, ProgressiveBlurUniforms.TEXTURE)
        RenderEffect.createChainEffect(vertical, horizontal)
    }.getOrNull()
}

data class GlassShapeRect(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val radiusPx: Float
)
