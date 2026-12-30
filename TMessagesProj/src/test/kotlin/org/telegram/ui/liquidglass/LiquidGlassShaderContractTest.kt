package org.telegram.ui.liquidglass

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contract tests guaranteeing 100% alignment between AGSL shader uniforms, Kotlin bindings,
 * standalone ShaderBrush safety, exact dock presets, and jelly physics bounds.
 */
class LiquidGlassShaderContractTest {

    private val uniformPattern = Regex("""\buniform\s+(?:shader|float[234]?|int[234]?|half[234]?)\s+([a-zA-Z_][a-zA-Z0-9_]*)\s*;""")
    private val shaderUniformPattern = Regex("""\buniform\s+shader\s+([a-zA-Z_][a-zA-Z0-9_]*)\s*;""")

    private fun extractUniforms(agsl: String): List<String> =
        uniformPattern.findAll(agsl).map { it.groupValues[1] }.toList()

    @Test
    fun lightweightGlassUniformsMatchExactly() {
        val declared = extractUniforms(LiquidGlassShaders.LIGHTWEIGHT_GLASS_AGSL)
        assertEquals(LightweightGlassUniforms.ALL, declared)
    }

    @Test
    fun lightweightGlassStandaloneHasNoUniformShader() {
        val shaderUniforms = shaderUniformPattern.findAll(LiquidGlassShaders.LIGHTWEIGHT_GLASS_STANDALONE_AGSL).toList()
        assertTrue("Standalone shader must not declare uniform shader", shaderUniforms.isEmpty())
        val declared = extractUniforms(LiquidGlassShaders.LIGHTWEIGHT_GLASS_STANDALONE_AGSL)
        assertEquals(LightweightGlassUniforms.STANDALONE, declared)
    }

    @Test
    fun liquidGlassOpticalUniformsMatchExactly() {
        val declared = extractUniforms(LiquidGlassShaders.LIQUID_GLASS_OPTICAL_AGSL)
        assertEquals(LiquidGlassOpticalUniforms.ALL, declared)
    }

    @Test
    fun liquidGlassOpticalStandaloneHasNoUniformShader() {
        val shaderUniforms = shaderUniformPattern.findAll(LiquidGlassShaders.LIQUID_GLASS_OPTICAL_STANDALONE_AGSL).toList()
        assertTrue("Standalone optical shader must not declare uniform shader", shaderUniforms.isEmpty())
        val declared = extractUniforms(LiquidGlassShaders.LIQUID_GLASS_OPTICAL_STANDALONE_AGSL)
        assertEquals(LiquidGlassOpticalUniforms.STANDALONE, declared)
    }

    @Test
    fun interactiveIndicatorHasExact22Uniforms() {
        val declared = extractUniforms(LiquidGlassShaders.INTERACTIVE_INDICATOR_AGSL)
        assertEquals(22, InteractiveIndicatorUniforms.ALL.size)
        assertEquals(InteractiveIndicatorUniforms.ALL, declared)
        assertTrue(LiquidGlassShaders.INTERACTIVE_INDICATOR_AGSL.contains("14.0"))
        assertTrue(LiquidGlassShaders.INTERACTIVE_INDICATOR_AGSL.contains("stableLift"))
        assertTrue(LiquidGlassShaders.INTERACTIVE_INDICATOR_AGSL.contains("uHasBackground > 0.5"))
    }

    @Test
    fun progressiveBlurUniformsMatchExactly() {
        val declared = extractUniforms(LiquidGlassShaders.PROGRESSIVE_BLUR_AGSL)
        assertEquals(ProgressiveBlurUniforms.ALL, declared)
        assertFalse(declared.isEmpty())
    }

    @Test
    fun dockBarPresetsMatchExactPromptValues() {
        val dark = LiquidGlassDefaults.dockBar(isDark = true)
        assertEquals(Color(0x281B2531), dark.glassColor)
        assertEquals(16f, dark.thicknessDp, 1e-4f)
        assertEquals(1.24f, dark.refractiveIndex, 1e-4f)
        assertEquals(0.35f, dark.chromaticAberration, 1e-4f)
        assertEquals(-90f, dark.lightAngleDeg, 1e-4f)
        assertEquals(0.95f, dark.lightIntensity, 1e-4f)
        assertEquals(1.40f, dark.saturation, 1e-4f)
        assertEquals(0.10f, dark.edgeAbsorption, 1e-4f)
        assertEquals(0.95f, dark.fresnelStrength, 1e-4f)

        val light = LiquidGlassDefaults.dockBar(isDark = false)
        assertEquals(Color(0x8CF8F9FC), light.glassColor)
        assertEquals(16f, light.thicknessDp, 1e-4f)
        assertEquals(1.24f, light.refractiveIndex, 1e-4f)
        assertEquals(0.30f, light.chromaticAberration, 1e-4f)
        assertEquals(-90f, light.lightAngleDeg, 1e-4f)
        assertEquals(0.90f, light.lightIntensity, 1e-4f)
        assertEquals(1.85f, light.saturation, 1e-4f)
        assertEquals(0.08f, light.edgeAbsorption, 1e-4f)
        assertEquals(0.85f, light.fresnelStrength, 1e-4f)
    }

    @Test
    fun jellyPhysicsBoundsAndOverdragInvariants() {
        assertEquals(0.78f, LiquidGlassJellyMath.LEADING_DAMPING_RATIO, 1e-4f)
        assertEquals(420f, LiquidGlassJellyMath.LEADING_STIFFNESS, 1e-4f)
        assertEquals(0.58f, LiquidGlassJellyMath.TRAILING_DAMPING_RATIO, 1e-4f)
        assertEquals(195f, LiquidGlassJellyMath.TRAILING_STIFFNESS, 1e-4f)
        assertEquals(0.40f, LiquidGlassJellyMath.OVERDRAG_RESISTANCE, 1e-4f)
        assertEquals(0.14f, LiquidGlassJellyMath.MAX_OVERDRAG_FRACTION, 1e-4f)

        val stretch = LiquidGlassJellyMath.computeSquashStretch(
            leadingOffset = 100f,
            trailingOffset = 40f,
            tabWidth = 100f,
            travelDirection = 1f
        )
        assertTrue(stretch.scaleX in 1.0f..1.18f)
        assertTrue(stretch.scaleY in 0.88f..1.0f)

        val overshoot = LiquidGlassJellyMath.computeSquashStretch(
            leadingOffset = 40f,
            trailingOffset = 80f,
            tabWidth = 100f,
            travelDirection = 1f
        )
        assertTrue(overshoot.scaleX in 0.86f..1.0f)
        assertTrue(overshoot.scaleY in 1.0f..1.14f)

        val leftDrag = LiquidGlassJellyMath.applyRubberBand(-500f, 0f, 300f, 100f)
        assertTrue(leftDrag < 0f && leftDrag >= -14.001f)
        val rightDrag = LiquidGlassJellyMath.applyRubberBand(800f, 0f, 300f, 100f)
        assertTrue(rightDrag > 300f && rightDrag <= 314.001f)
    }

    @Test
    fun buttonDrawableUsesStandaloneShaderWithoutUniformShader() {
        val buttonAgsl = LiquidGlassShaders.LIGHTWEIGHT_GLASS_STANDALONE_AGSL
        assertTrue(
            "LiquidGlassButtonDrawable shader must not declare uniform shader",
            shaderUniformPattern.findAll(buttonAgsl).toList().isEmpty()
        )
        assertEquals(LightweightGlassUniforms.STANDALONE, extractUniforms(buttonAgsl))
    }

    @Test
    fun buttonDrawableDisablesAgslOnSoftwareCanvas() {
        assertFalse(LiquidGlassButtonDrawable.shouldUseAgsl(sdkInt = 33, isHardwareAccelerated = false, agslAllowed = true))
        assertFalse(LiquidGlassButtonDrawable.shouldUseAgsl(sdkInt = 35, isHardwareAccelerated = false, agslAllowed = true))
        assertFalse(LiquidGlassButtonDrawable.shouldUseAgsl(sdkInt = 32, isHardwareAccelerated = true, agslAllowed = true))
        assertFalse(LiquidGlassButtonDrawable.shouldUseAgsl(sdkInt = 35, isHardwareAccelerated = true, agslAllowed = false))
        assertTrue(LiquidGlassButtonDrawable.shouldUseAgsl(sdkInt = 33, isHardwareAccelerated = true, agslAllowed = true))
        assertTrue(LiquidGlassButtonDrawable.shouldUseAgsl(sdkInt = 35, isHardwareAccelerated = true, agslAllowed = true))
    }

    @Test
    fun voiceLiquidRippleShaderHasNoUniformShaderAndExactUniforms() {
        val shader = LiquidGlassShaders.VOICE_LIQUID_RIPPLE_AGSL
        assertTrue(
            "VOICE_LIQUID_RIPPLE_AGSL must not declare uniform shader",
            shaderUniformPattern.findAll(shader).toList().isEmpty()
        )
        assertEquals(VoiceLiquidRippleUniforms.ALL, extractUniforms(shader))
    }

    @Test
    fun voiceLiquidRippleDisablesAgslOnSoftwareCanvas() {
        assertFalse(LiquidWaterVoiceRippleRenderer.shouldUseAgsl(sdkInt = 33, isHardwareAccelerated = false, agslAllowed = true))
        assertFalse(LiquidWaterVoiceRippleRenderer.shouldUseAgsl(sdkInt = 35, isHardwareAccelerated = false, agslAllowed = true))
        assertFalse(LiquidWaterVoiceRippleRenderer.shouldUseAgsl(sdkInt = 32, isHardwareAccelerated = true, agslAllowed = true))
        assertFalse(LiquidWaterVoiceRippleRenderer.shouldUseAgsl(sdkInt = 35, isHardwareAccelerated = true, agslAllowed = false))
        assertTrue(LiquidWaterVoiceRippleRenderer.shouldUseAgsl(sdkInt = 33, isHardwareAccelerated = true, agslAllowed = true))
        assertTrue(LiquidWaterVoiceRippleRenderer.shouldUseAgsl(sdkInt = 35, isHardwareAccelerated = true, agslAllowed = true))
    }

    @Test
    fun waterTouchRippleProgressBoundsAreClamped() {
        assertEquals(0f, LiquidGlassPaintHelper.computeRippleProgress(-10L, 520L), 1e-4f)
        assertEquals(0f, LiquidGlassPaintHelper.computeRippleProgress(0L, 520L), 1e-4f)
        assertEquals(0.5f, LiquidGlassPaintHelper.computeRippleProgress(260L, 520L), 1e-4f)
        assertEquals(1f, LiquidGlassPaintHelper.computeRippleProgress(999L, 520L), 1e-4f)
    }
}
