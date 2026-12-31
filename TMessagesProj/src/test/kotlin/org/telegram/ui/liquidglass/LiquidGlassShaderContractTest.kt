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

    @Test
    fun liquidGlassPreferencesComputeAlphaAndWaterBounds() {
        try {
            LiquidGlassPreferences.resetToDefaults()
            assertEquals(true, LiquidGlassPreferences.enabled)
            assertEquals(0.58f, LiquidGlassPreferences.glassTransparency, 1e-4f)
            assertEquals(0.55f, LiquidGlassPreferences.blurStrength, 1e-4f)
            assertEquals(1.0f, LiquidGlassPreferences.effectiveWaterIntensity(), 1e-4f)

            // Disabled returns base alphas unmodified and 0 water/blur/specular
            assertEquals(0.80f, LiquidGlassPreferences.computeGlassAlpha(0.80f, transparency = 0.90f, isEnabled = false), 1e-4f)
            assertEquals(255, LiquidGlassPreferences.computeBubbleAlpha(255, transparency = 0.90f, isEnabled = false))
            assertEquals(0f, LiquidGlassPreferences.effectiveWaterIntensity(isEnabled = false, waterEnabled = true, intensity = 1.2f), 1e-4f)
            assertEquals(0f, LiquidGlassPreferences.dockBlurRadiusDp(blur = 0.8f, isEnabled = false), 1e-4f)

            // Enabled alpha scales cleanly with transparency 0%, 58%, 100%
            assertEquals(0.80f, LiquidGlassPreferences.computeGlassAlpha(0.80f, transparency = 0.0f, isEnabled = true), 1e-4f)
            assertEquals(0.80f * (1f - 0.58f * 0.80f), LiquidGlassPreferences.computeGlassAlpha(0.80f, transparency = 0.58f, isEnabled = true), 1e-4f)
            assertEquals(0.16f, LiquidGlassPreferences.computeGlassAlpha(0.80f, transparency = 1.0f, isEnabled = true), 1e-4f)
            assertEquals(0.14f, LiquidGlassPreferences.computeGlassAlpha(0.20f, transparency = 1.0f, isEnabled = true), 1e-4f)

            // Bubble alpha scales gently (up to -30%)
            assertEquals(255, LiquidGlassPreferences.computeBubbleAlpha(255, transparency = 0.0f, isEnabled = true))
            assertEquals((255 * (1f - 0.58f * 0.30f)).toInt(), LiquidGlassPreferences.computeBubbleAlpha(255, transparency = 0.58f, isEnabled = true))
            assertEquals((255 * 0.70f).toInt(), LiquidGlassPreferences.computeBubbleAlpha(255, transparency = 1.0f, isEnabled = true))

            // Water intensity clamped 0..1.5 and 0 when water disabled
            assertEquals(0f, LiquidGlassPreferences.effectiveWaterIntensity(isEnabled = true, waterEnabled = false, intensity = 1.0f), 1e-4f)
            assertEquals(0f, LiquidGlassPreferences.effectiveWaterIntensity(isEnabled = true, waterEnabled = true, intensity = -0.5f), 1e-4f)
            assertEquals(1.5f, LiquidGlassPreferences.effectiveWaterIntensity(isEnabled = true, waterEnabled = true, intensity = 2.4f), 1e-4f)

            // Blur radius dp bounds (crisp optical curve: 0..8dp)
            assertEquals(0f, LiquidGlassPreferences.dockBlurRadiusDp(blur = 0.0f, isEnabled = true), 1e-4f)
            assertEquals(8f, LiquidGlassPreferences.dockBlurRadiusDp(blur = 1.0f, isEnabled = true), 1e-4f)

            // Mutate and verify resetToDefaults restores exact defaults
            LiquidGlassPreferences.enabled = false
            LiquidGlassPreferences.glassTransparency = 0.92f
            LiquidGlassPreferences.waterIntensity = 0.25f
            LiquidGlassPreferences.resetToDefaults()
            assertTrue(LiquidGlassPreferences.enabled)
            assertEquals(LiquidGlassPreferences.DEFAULT_GLASS_TRANSPARENCY, LiquidGlassPreferences.glassTransparency, 1e-4f)
            assertEquals(LiquidGlassPreferences.DEFAULT_WATER_INTENSITY, LiquidGlassPreferences.waterIntensity, 1e-4f)
        } finally {
            LiquidGlassPreferences.resetToDefaults()
        }
    }

    @Test
    fun dockFlingPhysicsBouncesOffWallsAndLandsNaturally() {
        val rightBounce = LiquidGlassFlingMath.simulateFlingToRest(
            startOffset = 0f,
            initialVelocity = 3500f,
            minOffset = 0f,
            maxOffset = 300f,
            tabWidth = 100f,
            tabCount = 4
        )
        assertTrue("Expected rightward fling to bounce off wall, got $rightBounce", rightBounce.bounceCount >= 1)
        assertTrue(rightBounce.stoppedTab in 0..3)
        assertTrue(rightBounce.finalOffset in 0f..300f)

        val leftBounce = LiquidGlassFlingMath.simulateFlingToRest(
            startOffset = 300f,
            initialVelocity = -3500f,
            minOffset = 0f,
            maxOffset = 300f,
            tabWidth = 100f,
            tabCount = 4
        )
        assertTrue("Expected leftward fling to bounce off wall, got $leftBounce", leftBounce.bounceCount >= 1)
        assertTrue(leftBounce.stoppedTab in 0..3)
        assertTrue(leftBounce.finalOffset in 0f..300f)

        val gentleGlide = LiquidGlassFlingMath.simulateFlingToRest(
            startOffset = 0f,
            initialVelocity = 400f,
            minOffset = 0f,
            maxOffset = 300f,
            tabWidth = 100f,
            tabCount = 4
        )
        assertEquals("Gentle glide should not hit a wall", 0, gentleGlide.bounceCount)
        assertTrue("Gentle glide should move rightward, got $gentleGlide", gentleGlide.finalOffset > 40f)
        assertTrue(gentleGlide.stoppedTab in 1..2)
    }

    @Test
    fun crystalTintAlphaLiveBlurAndPopupAlphaInvariants() {
        // Disabled falls back cleanly
        assertEquals(0.90f, LiquidGlassPreferences.computeCrystalTintAlpha(isDark = true, transparency = 0.8f, isEnabled = false), 1e-4f)
        assertEquals(0.94f, LiquidGlassPreferences.computeCrystalTintAlpha(isDark = false, transparency = 0.8f, isEnabled = false), 1e-4f)
        assertEquals(0f, LiquidGlassPreferences.liveGlassBlurDp(blur = 0.8f, isEnabled = false), 1e-4f)
        assertEquals(255, LiquidGlassPreferences.computePopupAlpha(baseAlpha = 255, transparency = 0.8f, isEnabled = false))

        // Dark crystal tint is strictly monotonic and clear (~21.5% at default 58%)
        val d0 = LiquidGlassPreferences.computeCrystalTintAlpha(isDark = true, transparency = 0.0f, isEnabled = true)
        val d58 = LiquidGlassPreferences.computeCrystalTintAlpha(isDark = true, transparency = 0.58f, isEnabled = true)
        val d100 = LiquidGlassPreferences.computeCrystalTintAlpha(isDark = true, transparency = 1.0f, isEnabled = true)
        assertEquals(0.44f, d0, 1e-4f)
        assertEquals(0.44f * (1f - 0.58f * 0.88f), d58, 1e-4f)
        assertEquals(0.44f * 0.12f, d100, 1e-4f)
        assertTrue(d0 > d58 && d58 > d100)

        // Light crystal tint is strictly monotonic and clear (~36% at default 58%)
        val l0 = LiquidGlassPreferences.computeCrystalTintAlpha(isDark = false, transparency = 0.0f, isEnabled = true)
        val l58 = LiquidGlassPreferences.computeCrystalTintAlpha(isDark = false, transparency = 0.58f, isEnabled = true)
        val l100 = LiquidGlassPreferences.computeCrystalTintAlpha(isDark = false, transparency = 1.0f, isEnabled = true)
        assertEquals(0.66f, l0, 1e-4f)
        assertEquals(0.66f * (1f - 0.58f * 0.78f), l58, 1e-4f)
        assertEquals(0.66f * 0.22f, l100, 1e-4f)
        assertTrue(l0 > l58 && l58 > l100)

        // Live optical blur curve stays crisp (0..7dp) and monotonic
        val b0 = LiquidGlassPreferences.liveGlassBlurDp(blur = 0.0f, isEnabled = true)
        val b55 = LiquidGlassPreferences.liveGlassBlurDp(blur = 0.55f, isEnabled = true)
        val b100 = LiquidGlassPreferences.liveGlassBlurDp(blur = 1.0f, isEnabled = true)
        assertEquals(0f, b0, 1e-4f)
        assertEquals(0.45f + 6.55f * 0.55f * 0.55f, b55, 1e-4f)
        assertEquals(7.0f, b100, 1e-4f)
        assertTrue(b0 < b55 && b55 < b100)

        // Popup alpha curve stays legible and monotonic
        val p0 = LiquidGlassPreferences.computePopupAlpha(baseAlpha = 255, transparency = 0.0f, isEnabled = true)
        val p58 = LiquidGlassPreferences.computePopupAlpha(baseAlpha = 255, transparency = 0.58f, isEnabled = true)
        val p100 = LiquidGlassPreferences.computePopupAlpha(baseAlpha = 255, transparency = 1.0f, isEnabled = true)
        assertEquals((255 * 0.94f).toInt(), p0)
        assertEquals((255 * (0.94f - 0.58f * 0.24f)).toInt(), p58)
        assertEquals((255 * 0.70f).toInt(), p100)
        assertTrue(p0 > p58 && p58 > p100)
    }

    private fun readRawShader(name: String): String {
        val candidates = listOf(
            java.io.File("src/main/res/raw/$name"),
            java.io.File("TMessagesProj/src/main/res/raw/$name")
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Raw shader $name not found in ${candidates.map { it.absolutePath }}")
        return file.readText()
    }

    @Test
    fun nativeBlur3LiquidGlassShadersMatchDockOptics() {
        val expectedBase = listOf(
            "img",
            "center",
            "size",
            "radius",
            "thickness",
            "refract_index",
            "refract_intensity",
            "foreground_color_premultiplied",
            "light_dir"
        )
        val plain = readRawShader("liquid_glass_shader.agsl")
        val arrow = readRawShader("liquid_glass_arrow_shader.agsl")

        assertEquals(expectedBase, extractUniforms(plain))
        assertEquals(expectedBase + listOf("arrow", "arrow_axis"), extractUniforms(arrow))

        for ((name, src) in listOf("liquid_glass_shader.agsl" to plain, "liquid_glass_arrow_shader.agsl" to arrow)) {
            assertTrue("$name must use Snell's law refract(", src.contains("refract("))
            assertTrue("$name must apply convex lupaPull", src.contains("lupaPull"))
            assertTrue("$name must apply RGB chromatic aberration", src.contains("sR.r, sG.g, sB.b"))
            assertTrue("$name must render specular catchlights", src.contains("specKey") && src.contains("specKick") && src.contains("fresnel"))
            assertTrue("$name must bind light_dir inside main", src.contains("length(light_dir)"))
        }
    }

    @Test
    fun viewLensSquashZeroAndSymmetric() {
        val rest = LiquidGlassViewLens.computeViewLensSquash(0f)
        assertEquals(1f, rest.scaleX, 1e-4f)
        assertEquals(1f, rest.scaleY, 1e-4f)

        val pos = LiquidGlassViewLens.computeViewLensSquash(0.8f)
        val neg = LiquidGlassViewLens.computeViewLensSquash(-0.8f)
        assertEquals(pos.scaleX, neg.scaleX, 1e-4f)
        assertEquals(pos.scaleY, neg.scaleY, 1e-4f)
        assertTrue("Expected X stretch > 1, got ${pos.scaleX}", pos.scaleX > 1f)
        assertTrue("Expected Y squash < 1, got ${pos.scaleY}", pos.scaleY < 1f)
    }

    @Test
    fun switchDropletAlphaClearsOnLift() {
        val a0 = LiquidGlassViewLens.computeSwitchDropletAlpha(0f)
        val a5 = LiquidGlassViewLens.computeSwitchDropletAlpha(0.5f)
        val a1 = LiquidGlassViewLens.computeSwitchDropletAlpha(1f)
        assertTrue("Resting droplet should be pearly (> 0.70), got $a0", a0 > 0.70f)
        assertTrue("Lifted droplet should be crystal-clear (<= 0.10), got $a1", a1 <= 0.10f)
        assertTrue("Droplet alpha must strictly decrease with lift", a0 > a5 && a5 > a1)
    }

    @Test
    fun viewLensHardwareAgslGuard() {
        assertEquals(false, LiquidGlassViewLens.shouldUseHardwareAgslLens(sdkInt = 32, isHardwareAccelerated = true, glassEnabled = true))
        assertEquals(false, LiquidGlassViewLens.shouldUseHardwareAgslLens(sdkInt = 33, isHardwareAccelerated = false, glassEnabled = true))
        assertEquals(false, LiquidGlassViewLens.shouldUseHardwareAgslLens(sdkInt = 34, isHardwareAccelerated = true, glassEnabled = false))
        assertEquals(true, LiquidGlassViewLens.shouldUseHardwareAgslLens(sdkInt = 33, isHardwareAccelerated = true, glassEnabled = true))
        assertEquals(true, LiquidGlassViewLens.shouldUseHardwareAgslLens(sdkInt = 35, isHardwareAccelerated = true, glassEnabled = true))
    }

    @Test
    fun interactiveIndicatorClampsEdgeZoneForCompactPills() {
        val shader = LiquidGlassShaders.INTERACTIVE_INDICATOR_AGSL
        assertTrue("Expected edgeZone clamped by minHalf", shader.contains("minHalf") && shader.contains("min(14.0 * dpr, minHalf"))
        assertTrue("Expected lupaPull capped by maxLupa", shader.contains("maxLupa"))
        assertTrue("Expected chromatic dispersion restricted via caEdge", shader.contains("caEdge"))
    }

    @Test
    fun gyroLightMathNormalizesAndClamps() {
        val neutral = LiquidGlassGyroController.computeLightFromTilt(0f, 0f)
        assertEquals(-90f, neutral.angleDeg, 1e-4f)
        assertEquals(0f, neutral.dirX, 1e-4f)
        assertEquals(-1f, neutral.dirY, 1e-4f)

        val extremePos = LiquidGlassGyroController.computeLightFromTilt(5f, 3f)
        assertTrue("Expected clamped positive angle <= -42, got ${extremePos.angleDeg}", extremePos.angleDeg <= -42f)
        val lenPos = kotlin.math.sqrt(extremePos.dirX * extremePos.dirX + extremePos.dirY * extremePos.dirY)
        assertEquals(1f, lenPos, 1e-3f)

        val extremeNeg = LiquidGlassGyroController.computeLightFromTilt(-5f, -3f)
        assertTrue("Expected clamped negative angle >= -138, got ${extremeNeg.angleDeg}", extremeNeg.angleDeg >= -138f)
        val lenNeg = kotlin.math.sqrt(extremeNeg.dirX * extremeNeg.dirX + extremeNeg.dirY * extremeNeg.dirY)
        assertEquals(1f, lenNeg, 1e-3f)

        val s1 = LiquidGlassGyroController.smoothTilt(0f, 1f, 0.14f)
        val s2 = LiquidGlassGyroController.smoothTilt(s1, 1f, 0.14f)
        assertTrue("Expected monotonic smoothing 0 < $s1 < $s2 < 1", s1 in 0f..1f && s2 > s1 && s2 < 1f)
    }

    @Test
    fun metaballBridgeStrengthAndHardwareGuard() {
        assertEquals(1f, LiquidGlassMetaballRenderer.computeBridgeStrength(30f, 20f, 20f, 60f), 1e-4f)
        assertEquals(0f, LiquidGlassMetaballRenderer.computeBridgeStrength(120f, 20f, 20f, 60f), 1e-4f)
        val mid = LiquidGlassMetaballRenderer.computeBridgeStrength(70f, 20f, 20f, 60f)
        assertTrue("Expected mid bridge strength in (0, 1), got $mid", mid > 0f && mid < 1f)

        assertFalse(LiquidGlassMetaballRenderer.shouldUseAgsl(sdkInt = 32, isHardwareAccelerated = true, agslAllowed = true))
        assertFalse(LiquidGlassMetaballRenderer.shouldUseAgsl(sdkInt = 34, isHardwareAccelerated = false, agslAllowed = true))
        assertFalse(LiquidGlassMetaballRenderer.shouldUseAgsl(sdkInt = 34, isHardwareAccelerated = true, agslAllowed = false))
        assertTrue(LiquidGlassMetaballRenderer.shouldUseAgsl(sdkInt = 33, isHardwareAccelerated = true, agslAllowed = true))
    }

    @Test
    fun dynamicIslandEqualizerAndMorphBounds() {
        assertEquals(0.22f, LiquidGlassDynamicIslandHelper.computeEqualizerBarHeight(0, 1.5f, isPlaying = false), 1e-4f)
        for (i in 0 until 4) {
            val h = LiquidGlassDynamicIslandHelper.computeEqualizerBarHeight(i, 1.25f + i * 0.3f, isPlaying = true)
            assertTrue("Expected eq height in 0.18..1.0, got $h", h in 0.18f..1.0f)
        }
        val mStart = LiquidGlassDynamicIslandHelper.computeMorphScale(0L, 380L)
        val mMid = LiquidGlassDynamicIslandHelper.computeMorphScale(95L, 380L)
        val mEnd = LiquidGlassDynamicIslandHelper.computeMorphScale(400L, 380L)
        assertEquals(1.0f, mStart, 1e-4f)
        assertTrue("Expected gentle morph overshoot during transition, got $mMid", mMid > 1.0f && mMid <= 1.036f)
        assertEquals(1.0f, mEnd, 1e-4f)
    }

    @Test
    fun progressiveBlurOverlayGuardsAndSigmaCurve() {
        assertFalse(LiquidGlassProgressiveBlurOverlay.shouldUseHardwareProgressiveBlur(32, true, true, true))
        assertFalse(LiquidGlassProgressiveBlurOverlay.shouldUseHardwareProgressiveBlur(34, false, true, true))
        assertFalse(LiquidGlassProgressiveBlurOverlay.shouldUseHardwareProgressiveBlur(34, true, false, true))
        assertFalse(LiquidGlassProgressiveBlurOverlay.shouldUseHardwareProgressiveBlur(34, true, true, false))
        assertTrue(LiquidGlassProgressiveBlurOverlay.shouldUseHardwareProgressiveBlur(33, true, true, true))

        val s0 = LiquidGlassProgressiveBlurOverlay.computeEdgeSigma(0f, 2f)
        val s1 = LiquidGlassProgressiveBlurOverlay.computeEdgeSigma(1f, 2f)
        assertTrue("Expected monotonic clamped edge sigma 2 <= $s0 < $s1 <= 28", s0 >= 2f && s1 > s0 && s1 <= 28f)
    }

    @Test
    fun lotmGrayFogParticleBounds() {
        for (i in 0 until 18) {
            val p = LotmGrayFogRenderer.computeFogParticle(i, 3.7f, 400f, 800f, 2.75f)
            assertTrue("Particle x out of bounds: ${p.x}", p.x in 0f..400f)
            assertTrue("Particle y out of bounds: ${p.y}", p.y in 0f..800f)
            assertTrue("Particle alpha out of bounds: ${p.alpha}", p.alpha in 0f..0.6f)
            assertTrue("Particle radius must be positive: ${p.radiusPx}", p.radiusPx > 0f)
        }
    }

    @Test
    fun v10FeaturePreferencesDefaultTrueAndResetCleanly() {
        try {
            LiquidGlassPreferences.resetToDefaults()
            assertTrue(LiquidGlassPreferences.gyroSpecularEnabled)
            assertTrue(LiquidGlassPreferences.metaballAnimationsEnabled)
            assertTrue(LiquidGlassPreferences.dynamicIslandEnabled)
            assertTrue(LiquidGlassPreferences.progressiveEdgeBlurEnabled)
            assertTrue(LiquidGlassPreferences.lotmGrayFogEnabled)

            LiquidGlassPreferences.gyroSpecularEnabled = false
            LiquidGlassPreferences.metaballAnimationsEnabled = false
            LiquidGlassPreferences.dynamicIslandEnabled = false
            LiquidGlassPreferences.progressiveEdgeBlurEnabled = false
            LiquidGlassPreferences.lotmGrayFogEnabled = false

            assertFalse(LiquidGlassPreferences.gyroSpecularEnabled)
            assertFalse(LiquidGlassPreferences.metaballAnimationsEnabled)
            assertFalse(LiquidGlassPreferences.dynamicIslandEnabled)
            assertFalse(LiquidGlassPreferences.progressiveEdgeBlurEnabled)
            assertFalse(LiquidGlassPreferences.lotmGrayFogEnabled)

            LiquidGlassPreferences.resetToDefaults()
            assertTrue(LiquidGlassPreferences.gyroSpecularEnabled)
            assertTrue(LiquidGlassPreferences.metaballAnimationsEnabled)
            assertTrue(LiquidGlassPreferences.dynamicIslandEnabled)
            assertTrue(LiquidGlassPreferences.progressiveEdgeBlurEnabled)
            assertTrue(LiquidGlassPreferences.lotmGrayFogEnabled)
        } finally {
            LiquidGlassPreferences.resetToDefaults()
        }
    }

    @Test
    fun jellyAnimatorSettlementAndBounds() {
        // Exact 1.0f settlement at progress == 1.0f and > 1.0f
        assertEquals(1f, LiquidGlassJellyAnimator.computePopupJellyScaleX(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePopupJellyScaleY(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePopupJellyScaleX(1.25f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePopupJellyScaleY(1.25f), 0f)

        assertEquals(1f, LiquidGlassJellyAnimator.computeSheetJellyScaleX(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeSheetJellyScaleY(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeSheetJellyScaleX(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeSheetJellyScaleY(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeSheetJellyScaleX(1.3f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeSheetJellyScaleY(1.3f), 0f)

        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenEnterScaleX(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenEnterScaleY(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenEnterScaleX(1.5f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenEnterScaleY(1.5f), 0f)

        // Anti-phase asymmetric squash-and-stretch and safe bounds across progress
        var sawPopupAsymmetry = false
        var sawSheetAntiPhase = false
        var sawScreenAsymmetry = false
        for (step in 1 until 20) {
            val p = step / 20f
            val px = LiquidGlassJellyAnimator.computePopupJellyScaleX(p)
            val py = LiquidGlassJellyAnimator.computePopupJellyScaleY(p)
            assertTrue("Popup scaleX out of bounds at $p: $px", px in 0.78f..1.12f)
            assertTrue("Popup scaleY out of bounds at $p: $py", py in 0.78f..1.12f)
            if (kotlin.math.abs(px - py) > 0.01f) sawPopupAsymmetry = true

            val sx = LiquidGlassJellyAnimator.computeSheetJellyScaleX(p)
            val sy = LiquidGlassJellyAnimator.computeSheetJellyScaleY(p)
            assertTrue("Sheet scaleX out of bounds at $p: $sx", sx in 0.91f..1.09f)
            assertTrue("Sheet scaleY out of bounds at $p: $sy", sy in 0.91f..1.09f)
            if ((sx - 1f) * (sy - 1f) < -1e-6f) sawSheetAntiPhase = true

            val ex = LiquidGlassJellyAnimator.computeScreenEnterScaleX(p)
            val ey = LiquidGlassJellyAnimator.computeScreenEnterScaleY(p)
            assertTrue("Screen enter scaleX out of bounds at $p: $ex", ex in 0.93f..1.04f)
            assertTrue("Screen enter scaleY out of bounds at $p: $ey", ey in 0.93f..1.04f)
            if (kotlin.math.abs(ex - ey) > 0.005f) sawScreenAsymmetry = true
        }
        assertTrue("Expected asymmetric popup jelly scaleX != scaleY", sawPopupAsymmetry)
        assertTrue("Expected anti-phase sheet jelly wobble", sawSheetAntiPhase)
        assertTrue("Expected asymmetric screen-enter jelly scaleX != scaleY", sawScreenAsymmetry)
    }

    @Test
    fun jellyPressAsymmetricSquashAndRest() {
        assertEquals(1f, LiquidGlassJellyAnimator.computePressJellyScaleX(0f, 1f, 0.08f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePressJellyScaleY(0f, 1f, 0.08f), 0f)

        val pressedX = LiquidGlassJellyAnimator.computePressJellyScaleX(1f, 1f, 0.08f)
        val pressedY = LiquidGlassJellyAnimator.computePressJellyScaleY(1f, 1f, 0.08f)
        assertTrue("Expected pressedX in (0.78, 1.0), got $pressedX", pressedX in 0.78f..0.999f)
        assertTrue("Expected pressedY compressed more deeply than pressedX: x=$pressedX, y=$pressedY", pressedY < pressedX && pressedY >= 0.74f)

        val reboundX = LiquidGlassJellyAnimator.computePressJellyScaleX(-0.35f, 1f, 0.08f)
        val reboundY = LiquidGlassJellyAnimator.computePressJellyScaleY(-0.35f, 1f, 0.08f)
        assertTrue("Expected rebound stretch > 1.0: x=$reboundX, y=$reboundY", reboundX > 1f && reboundY > reboundX && reboundY <= 1.18f)
    }

    @Test
    fun tapJellyImpulseCompactAndWideRows() {
        assertEquals(1f, LiquidGlassJellyAnimator.computeTapJellyScaleX(0f, 1f, false), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeTapJellyScaleY(0f, 1f, false), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeTapJellyScaleX(1f, 1f, false), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeTapJellyScaleY(1f, 1f, false), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeTapJellyScaleX(1.2f, 1f, true), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeTapJellyScaleY(1.2f, 1f, true), 0f)

        var maxCompactDx = 0f
        var maxCompactDy = 0f
        var sawCompactAntiPhase = false
        for (i in 1 until 40) {
            val t = i / 40f
            val cx = LiquidGlassJellyAnimator.computeTapJellyScaleX(t, 1f, false)
            val cy = LiquidGlassJellyAnimator.computeTapJellyScaleY(t, 1f, false)
            assertTrue("Compact tap scaleX out of bounds: $cx", cx in 0.84f..1.16f)
            assertTrue("Compact tap scaleY out of bounds: $cy", cy in 0.82f..1.18f)
            maxCompactDx = maxOf(maxCompactDx, kotlin.math.abs(cx - 1f))
            maxCompactDy = maxOf(maxCompactDy, kotlin.math.abs(cy - 1f))
            if ((cx - 1f) * (cy - 1f) < -1e-5f) sawCompactAntiPhase = true

            val wx = LiquidGlassJellyAnimator.computeTapJellyScaleX(t, 1f, true)
            val wy = LiquidGlassJellyAnimator.computeTapJellyScaleY(t, 1f, true)
            assertTrue("Wide row tap scaleX out of safe margin bounds: $wx", wx in 0.94f..1.025f)
            assertTrue("Wide row tap scaleY out of bounds: $wy", wy in 0.90f..1.06f)
        }
        assertTrue("Compact tap impulse X must be clearly noticeable (>= 0.05), got $maxCompactDx", maxCompactDx >= 0.05f)
        assertTrue("Compact tap impulse Y must be clearly noticeable (>= 0.07), got $maxCompactDy", maxCompactDy >= 0.07f)
        assertTrue("Compact tap impulse must oscillate in anti-phase", sawCompactAntiPhase)
    }

    @Test
    fun popupBloomOpenAndRetractCloseCurves() {
        val bx0 = LiquidGlassJellyAnimator.computePopupBloomScaleX(0f)
        val by0 = LiquidGlassJellyAnimator.computePopupBloomScaleY(0f)
        assertTrue("Bloom X must start small at anchor (<= 0.15), got $bx0", bx0 <= 0.15f)
        assertTrue("Bloom Y must start small at anchor (<= 0.15), got $by0", by0 <= 0.15f)
        assertEquals(0f, LiquidGlassJellyAnimator.computePopupBloomAlpha(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePopupBloomScaleX(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePopupBloomScaleY(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePopupBloomAlpha(1f), 0f)

        assertEquals(1f, LiquidGlassJellyAnimator.computePopupRetractScaleX(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePopupRetractScaleY(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePopupRetractAlpha(0f), 0f)
        assertTrue("Retract X must shrink to <= 0.15, got ${LiquidGlassJellyAnimator.computePopupRetractScaleX(1f)}", LiquidGlassJellyAnimator.computePopupRetractScaleX(1f) <= 0.15f)
        assertTrue("Retract Y must shrink to <= 0.15, got ${LiquidGlassJellyAnimator.computePopupRetractScaleY(1f)}", LiquidGlassJellyAnimator.computePopupRetractScaleY(1f) <= 0.15f)
        assertEquals(0f, LiquidGlassJellyAnimator.computePopupRetractAlpha(1f), 0f)

        for (i in 1 until 25) {
            val t = i / 25f
            val bx = LiquidGlassJellyAnimator.computePopupBloomScaleX(t)
            val by = LiquidGlassJellyAnimator.computePopupBloomScaleY(t)
            assertTrue("Bloom peak must stay <= 1.055 to prevent popup clipping: x=$bx y=$by", bx <= 1.055f && by <= 1.055f)
            assertTrue("Retract scale must stay valid: ${LiquidGlassJellyAnimator.computePopupRetractScaleX(t)}", LiquidGlassJellyAnimator.computePopupRetractScaleX(t) in 0.12f..1.045f)
        }
    }

    @Test
    fun touchJellyDispatcherEligibilityAndSkipRules() {
        assertTrue(LiquidGlassTouchJellyDispatcher.isWideRowTarget(900, 1080))
        assertFalse(LiquidGlassTouchJellyDispatcher.isWideRowTarget(240, 1080))

        assertFalse(LiquidGlassTouchJellyDispatcher.isEligibleTargetSize(8, 8, 1080, 2400, false))
        assertFalse(LiquidGlassTouchJellyDispatcher.isEligibleTargetSize(1080, 1800, 1080, 2400, false))
        assertFalse(LiquidGlassTouchJellyDispatcher.isEligibleTargetSize(1080, 1400, 1080, 2400, true))
        assertTrue(LiquidGlassTouchJellyDispatcher.isEligibleTargetSize(120, 120, 1080, 2400, false))
        assertTrue(LiquidGlassTouchJellyDispatcher.isEligibleTargetSize(1080, 190, 1080, 2400, true))

        assertTrue(LiquidGlassTouchJellyDispatcher.isSkippedClassName("androidx.compose.ui.platform.AndroidComposeView"))
        assertTrue(LiquidGlassTouchJellyDispatcher.isSkippedClassName("android.webkit.WebView"))
        assertTrue(LiquidGlassTouchJellyDispatcher.isSkippedClassName("android.widget.EditText"))
        assertTrue(LiquidGlassTouchJellyDispatcher.isSkippedClassName("org.telegram.ui.Components.SeekBarView"))
        assertTrue(LiquidGlassTouchJellyDispatcher.isSkippedClassName("org.telegram.ui.Components.ProfileActionsView"))
        assertTrue(LiquidGlassTouchJellyDispatcher.isSkippedClassName("androidx.recyclerview.widget.RecyclerView"))
        assertFalse(LiquidGlassTouchJellyDispatcher.isSkippedClassName("org.telegram.ui.ActionBar.ActionBarMenuItem"))
        assertFalse(LiquidGlassTouchJellyDispatcher.isSkippedClassName("org.telegram.ui.Cells.DialogCell"))
        assertFalse(LiquidGlassTouchJellyDispatcher.isSkippedClassName("org.telegram.ui.Cells.TextSettingsCell"))
    }

    @Test
    fun menuBloomUnderdampedSpringOvershootsAndSettles() {
        assertEquals(0f, LiquidGlassMenuBloomPhysics.evaluateUnderdampedSpring(0f), 0f)
        var peak = 0f
        for (i in 1..40) {
            val tSec = i * 0.01f
            val u = LiquidGlassMenuBloomPhysics.evaluateUnderdampedSpring(
                tSec,
                LiquidGlassMenuBloomPhysics.SPRING_STIFFNESS,
                LiquidGlassMenuBloomPhysics.SPRING_DAMPING,
                LiquidGlassMenuBloomPhysics.SPRING_MASS
            )
            if (u > peak) peak = u
        }
        assertTrue("Expected underdamped spring (320, 18, 1.0) to overshoot > 1.08, got $peak", peak > 1.08f)
        val settled = LiquidGlassMenuBloomPhysics.evaluateUnderdampedSpring(1.2f)
        assertTrue("Expected spring settled near 1.0 at 1.2s, got $settled", kotlin.math.abs(settled - 1f) < 0.005f)
    }

    @Test
    fun menuBloomThreePhasesAndReducedMotion() {
        // Phase 1 (0-120ms): droplet stretches downward (scaleY > scaleX) with circular morph
        val p1 = LiquidGlassMenuBloomPhysics.computeOpenFrame(60f, false)
        assertTrue("Phase 1 droplet must stretch taller: x=${p1.scaleX}, y=${p1.scaleY}", p1.scaleY > p1.scaleX)
        assertTrue("Phase 1 dropletMorph must be > 0.5, got ${p1.dropletMorph}", p1.dropletMorph > 0.5f)

        // Phase 2 (120-450ms): squish-and-stretch shoots taller, then settles exactly to (1,1,1,0)
        var maxScaleY = 0f
        var sawTallStretch = false
        for (ms in 125..445 step 10) {
            val f = LiquidGlassMenuBloomPhysics.computeOpenFrame(ms.toFloat(), false)
            if (f.scaleY > maxScaleY) maxScaleY = f.scaleY
            if (f.scaleY > 1.02f && f.scaleY > f.scaleX) sawTallStretch = true
            assertTrue("Bloom X out of bounds at ${ms}ms: ${f.scaleX}", f.scaleX in 0.34f..1.055f)
            assertTrue("Bloom Y out of bounds at ${ms}ms: ${f.scaleY}", f.scaleY in 0.50f..1.075f)
        }
        assertTrue("Expected Phase 2 overshoot scaleY > 1.02, got $maxScaleY", sawTallStretch)
        val openEnd = LiquidGlassMenuBloomPhysics.computeOpenFrame(450f, false)
        assertEquals(1f, openEnd.scaleX, 0f)
        assertEquals(1f, openEnd.scaleY, 0f)
        assertEquals(1f, openEnd.alpha, 0f)
        assertEquals(0f, openEnd.dropletMorph, 0f)

        // Staggered item wave (80ms start + 30ms per item)
        val i0Early = LiquidGlassMenuBloomPhysics.computeOpenItemFrame(100f, 0, 4, false, 10f, false)
        val i1Early = LiquidGlassMenuBloomPhysics.computeOpenItemFrame(100f, 1, 4, false, 10f, false)
        val i2Early = LiquidGlassMenuBloomPhysics.computeOpenItemFrame(100f, 2, 4, false, 10f, false)
        assertTrue("Item 0 must reveal before item 1", i0Early.alpha > i1Early.alpha)
        assertEquals("Item 2 must wait until 140ms", 0f, i2Early.alpha, 0f)
        val i3Done = LiquidGlassMenuBloomPhysics.computeOpenItemFrame(450f, 3, 4, false, 10f, false)
        assertEquals(1f, i3Done.alpha, 1e-4f)
        assertEquals(0f, i3Done.translationYPx, 1e-4f)

        // Phase 3 (0-280ms close): items fade out completely by 80ms; container shrinks to circular 0.05 droplet
        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeCloseItemAlpha(0f, false), 0f)
        assertEquals(0f, LiquidGlassMenuBloomPhysics.computeCloseItemAlpha(80f, false), 0f)
        assertEquals(0f, LiquidGlassMenuBloomPhysics.evaluateEaseInCubicBezier(0f), 0f)
        assertEquals(1f, LiquidGlassMenuBloomPhysics.evaluateEaseInCubicBezier(1f), 0f)
        assertTrue("Ease-in bezier must accelerate (val at 0.5 < 0.35)", LiquidGlassMenuBloomPhysics.evaluateEaseInCubicBezier(0.5f) < 0.35f)
        val closeEnd = LiquidGlassMenuBloomPhysics.computeCloseFrame(280f, false)
        assertTrue("Close end scaleX must be <= 0.06, got ${closeEnd.scaleX}", closeEnd.scaleX <= 0.06f)
        assertTrue("Close end scaleY must be <= 0.06, got ${closeEnd.scaleY}", closeEnd.scaleY <= 0.06f)
        assertEquals(1f, closeEnd.dropletMorph, 0f)
        assertEquals(0f, closeEnd.alpha, 0f)

        // Reduced motion fallback (150ms crisp fade+scale, zero overshoot, no droplet morph)
        for (ms in 0..150 step 15) {
            val rf = LiquidGlassMenuBloomPhysics.computeOpenFrame(ms.toFloat(), true)
            assertTrue("Reduced motion must not overshoot: ${rf.scaleX}", rf.scaleX <= 1.0f && rf.scaleY <= 1.0f)
            assertEquals(0f, rf.dropletMorph, 0f)
        }
        val rmCloseEnd = LiquidGlassMenuBloomPhysics.computeCloseFrame(150f, true)
        assertEquals(0f, rmCloseEnd.alpha, 0f)
        assertEquals(0f, rmCloseEnd.dropletMorph, 0f)
    }

    @Test
    fun dialogBulletinHintReactionsSheetAndFabBloomCurves() {
        // AlertDialog enter/exit
        var dialogPeakY = 0f
        for (ms in 10..370 step 10) {
            val f = LiquidGlassMenuBloomPhysics.computeDialogEnterFrame(ms.toFloat(), false)
            if (f.scaleY > dialogPeakY) dialogPeakY = f.scaleY
            assertTrue("Dialog enter scaleX out of bounds at $ms: ${f.scaleX}", f.scaleX in 0.70f..1.06f)
            assertTrue("Dialog enter scaleY out of bounds at $ms: ${f.scaleY}", f.scaleY in 0.76f..1.07f)
            assertTrue("Dialog enter alpha out of bounds at $ms: ${f.alpha}", f.alpha in 0f..1f)
        }
        assertTrue("Expected AlertDialog spring overshoot > 1.01, got $dialogPeakY", dialogPeakY > 1.01f)
        val dEnd = LiquidGlassMenuBloomPhysics.computeDialogEnterFrame(LiquidGlassMenuBloomPhysics.DIALOG_ENTER_MS.toFloat(), false)
        assertEquals(1f, dEnd.scaleX, 0f)
        assertEquals(1f, dEnd.scaleY, 0f)
        assertEquals(1f, dEnd.alpha, 0f)
        assertEquals(0f, dEnd.dropletMorph, 0f)
        val dExitMid = LiquidGlassMenuBloomPhysics.computeDialogExitFrame(110f, false)
        assertTrue("Dialog exit must ease-in gently at midpoint: ${dExitMid.scaleX}", dExitMid.scaleX > 0.88f)
        val dExitEnd = LiquidGlassMenuBloomPhysics.computeDialogExitFrame(LiquidGlassMenuBloomPhysics.DIALOG_EXIT_MS.toFloat(), false)
        assertEquals(0f, dExitEnd.alpha, 0f)

        // Bulletin enter/exit
        var bulletinPeakY = 0f
        for (ms in 10..350 step 10) {
            val f = LiquidGlassMenuBloomPhysics.computeBulletinEnterFrame(ms.toFloat(), false)
            if (f.scaleY > bulletinPeakY) bulletinPeakY = f.scaleY
            assertTrue("Bulletin enter scaleX out of bounds at $ms: ${f.scaleX}", f.scaleX in 0.82f..1.06f)
            assertTrue("Bulletin enter scaleY out of bounds at $ms: ${f.scaleY}", f.scaleY in 0.70f..1.07f)
        }
        assertTrue("Expected Bulletin overshoot > 1.01, got $bulletinPeakY", bulletinPeakY > 1.01f)
        val bEnd = LiquidGlassMenuBloomPhysics.computeBulletinEnterFrame(LiquidGlassMenuBloomPhysics.BULLETIN_ENTER_MS.toFloat(), false)
        assertEquals(1f, bEnd.scaleX, 0f)
        assertEquals(1f, bEnd.scaleY, 0f)
        assertEquals(1f, bEnd.alpha, 0f)
        val bExitEnd = LiquidGlassMenuBloomPhysics.computeBulletinExitFrame(LiquidGlassMenuBloomPhysics.BULLETIN_EXIT_MS.toFloat(), false)
        assertTrue("Bulletin exit compresses cleanly", bExitEnd.scaleX <= 0.88f && bExitEnd.scaleY <= 0.78f && bExitEnd.alpha <= 0.10f)

        // HintView & HintView2 anisotropy + exact rest
        val hV0 = LiquidGlassMenuBloomPhysics.computeHintEnterFrame(0f, true, false)
        val hH0 = LiquidGlassMenuBloomPhysics.computeHintEnterFrame(0f, false, false)
        assertTrue("Vertical hint stretches Y ahead of X at start", hV0.scaleY < hV0.scaleX)
        assertTrue("Horizontal hint stretches X ahead of Y at start", hH0.scaleX < hH0.scaleY)
        val hEnd = LiquidGlassMenuBloomPhysics.computeHintEnterFrame(LiquidGlassMenuBloomPhysics.HINT_ENTER_MS.toFloat(), true, false)
        assertEquals(1f, hEnd.scaleX, 0f)
        assertEquals(1f, hEnd.scaleY, 0f)
        assertEquals(1f, hEnd.alpha, 0f)
        val hExitEnd = LiquidGlassMenuBloomPhysics.computeHintExitFrame(LiquidGlassMenuBloomPhysics.HINT_EXIT_MS.toFloat(), true, false)
        assertEquals(0f, hExitEnd.alpha, 0f)
        assertTrue("Hint exit shrinks to <= 0.31", hExitEnd.scaleX <= 0.31f && hExitEnd.scaleY <= 0.31f)

        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeHint2ScaleX(1f, true, true), 0f)
        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeHint2ScaleY(1f, true, true), 0f)
        var hint2PeakY = 0f
        for (i in 1 until 20) {
            val t = i / 20f
            val sx = LiquidGlassMenuBloomPhysics.computeHint2ScaleX(t, true, true)
            val sy = LiquidGlassMenuBloomPhysics.computeHint2ScaleY(t, true, true)
            if (sy > hint2PeakY) hint2PeakY = sy
            assertTrue("Hint2 open scale out of bounds at $t: x=$sx y=$sy", sx in 0.55f..1.06f && sy in 0.55f..1.08f)
            val cx = LiquidGlassMenuBloomPhysics.computeHint2ScaleX(t, false, true)
            val cy = LiquidGlassMenuBloomPhysics.computeHint2ScaleY(t, false, true)
            assertTrue("Hint2 close pinches cross-axis tighter: cx=$cx cy=$cy", cx <= cy && cx in 0.55f..1f && cy in 0.55f..1f)
        }
        assertTrue("Hint2 opening should peak subtly > 1.01 on arrow axis, got $hint2PeakY", hint2PeakY > 1.01f)

        // Reactions, Sheet dismiss, FAB
        var rPeakY = 0f
        for (ms in 10..370 step 10) {
            val rf = LiquidGlassMenuBloomPhysics.computeReactionsBloomFrame(ms.toFloat(), false)
            if (rf.scaleY > rPeakY) rPeakY = rf.scaleY
            assertTrue("Reactions scale out of bounds at $ms", rf.scaleX in 0.66f..1.07f && rf.scaleY in 0.56f..1.09f)
        }
        assertTrue("Expected reactions overshoot > 1.01, got $rPeakY", rPeakY > 1.01f)
        val rEnd = LiquidGlassMenuBloomPhysics.computeReactionsBloomFrame(LiquidGlassMenuBloomPhysics.REACTIONS_ENTER_MS.toFloat(), false)
        assertEquals(1f, rEnd.scaleX, 0f)
        assertEquals(1f, rEnd.scaleY, 0f)

        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeSheetDismissScaleX(0f), 0f)
        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeSheetDismissScaleY(0f), 0f)
        assertTrue(LiquidGlassMenuBloomPhysics.computeSheetDismissScaleX(1f) in 0.94f..0.97f)
        assertTrue(LiquidGlassMenuBloomPhysics.computeSheetDismissScaleY(1f) in 0.94f..0.97f)

        assertEquals(0.35f, LiquidGlassMenuBloomPhysics.computeFabBloomScaleX(0f), 0f)
        assertEquals(0.35f, LiquidGlassMenuBloomPhysics.computeFabBloomScaleY(0f), 0f)
        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeFabBloomScaleX(1f), 0f)
        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeFabBloomScaleY(1f), 0f)
        for (i in 1 until 20) {
            val f = i / 20f
            val fx = LiquidGlassMenuBloomPhysics.computeFabBloomScaleX(f)
            val fy = LiquidGlassMenuBloomPhysics.computeFabBloomScaleY(f)
            assertTrue("FAB bloom out of bounds at $f: $fx $fy", fx in 0.35f..1.07f && fy in 0.35f..1.07f)
        }

        // Reduced motion finishes cleanly at REDUCED_MOTION_DURATION_MS
        val rmMs = LiquidGlassMenuBloomPhysics.REDUCED_MOTION_DURATION_MS.toFloat()
        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeDialogEnterFrame(rmMs, true).alpha, 0f)
        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeBulletinEnterFrame(rmMs, true).alpha, 0f)
        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeHintEnterFrame(rmMs, true, true).alpha, 0f)
        assertEquals(1f, LiquidGlassMenuBloomPhysics.computeReactionsBloomFrame(rmMs, true).alpha, 0f)
        assertTrue(LiquidGlassMenuBloomPhysics.computeDialogEnterFrame(75f, true).scaleY <= 1f)
        assertTrue(LiquidGlassMenuBloomPhysics.computeBulletinEnterFrame(75f, true).scaleY <= 1f)
        assertTrue(LiquidGlassMenuBloomPhysics.computeHintEnterFrame(75f, true, true).scaleY <= 1f)
        assertTrue(LiquidGlassMenuBloomPhysics.computeReactionsBloomFrame(75f, true).scaleY <= 1f)
    }

    @Test
    fun dockHapticsPreferenceAndImpactBounds() {
        try {
            LiquidGlassPreferences.resetToDefaults()
            assertTrue(LiquidGlassPreferences.dockHapticsEnabled)
            LiquidGlassPreferences.dockHapticsEnabled = false
            assertFalse(LiquidGlassPreferences.dockHapticsEnabled)
            LiquidGlassPreferences.resetToDefaults()
            assertTrue(LiquidGlassPreferences.dockHapticsEnabled)

            val d0 = LiquidGlassHaptics.computeWallImpactDurationMs(0f)
            val dMid = LiquidGlassHaptics.computeWallImpactDurationMs(0.5f)
            val d1 = LiquidGlassHaptics.computeWallImpactDurationMs(1f)
            val dClamp = LiquidGlassHaptics.computeWallImpactDurationMs(2f)
            assertTrue("Duration must be in 30..56 and monotonic: $d0, $dMid, $d1", d0 == 30L && dMid in 31L..55L && d1 == 56L && dClamp == 56L)

            val a0 = LiquidGlassHaptics.computeWallImpactAmplitude(0f)
            val aMid = LiquidGlassHaptics.computeWallImpactAmplitude(0.5f)
            val a1 = LiquidGlassHaptics.computeWallImpactAmplitude(1f)
            val aClamp = LiquidGlassHaptics.computeWallImpactAmplitude(-1f)
            assertTrue("Amplitude must be in 185..255 and monotonic: $a0, $aMid, $a1", a0 == 185 && aMid in 186..254 && a1 == 255 && aClamp == 185)
        } finally {
            LiquidGlassPreferences.resetToDefaults()
        }
    }

    @Test
    fun lotmAppUpdaterParsesGithubReleasesAndComparesVersions() {
        val sampleJson = """
            [
              {
                "tag_name": "v13.4.6-lotm-v99",
                "draft": true,
                "body": "versionCode: 74999\nlotm-build: 99",
                "assets": [
                  { "name": "LOTM-v13.4.6-arm64-lotm-v99.apk", "browser_download_url": "https://example.com/draft.apk", "size": 50000000 }
                ]
              },
              {
                "tag_name": "v13.4.6-lotm-v16",
                "draft": false,
                "body": "No APK attached",
                "assets": []
              },
              {
                "tag_name": "v13.4.6-lotm-v15",
                "draft": false,
                "body": "versionCode: 74239\nlotm-build: 15\n\nNew Liquid Glass update!",
                "assets": [
                  { "name": "LOTM-v13.4.6-armeabi-lotm-v15.apk", "browser_download_url": "https://example.com/arm32.apk", "size": 44000000 },
                  { "name": "LOTM-v13.4.6-arm64-lotm-v15.apk", "browser_download_url": "https://example.com/arm64.apk", "size": 48650000 }
                ]
              },
              {
                "tag_name": "v13.4.6-lotm-v14",
                "draft": false,
                "body": "versionCode: 74229\nlotm-build: 14",
                "assets": [
                  { "name": "LOTM-v13.4.6-arm64-lotm-v14.apk", "browser_download_url": "https://example.com/v14.apk", "size": 48500000 }
                ]
              }
            ]
        """.trimIndent()

        val rel = LotmAppUpdater.parseReleasesJson(sampleJson, preferArm64 = true)
        org.junit.Assert.assertNotNull("Expected valid parsed release", rel)
        assertEquals("v13.4.6-lotm-v15", rel!!.tagName)
        assertEquals("13.4.6", rel.versionName)
        assertEquals(74239L, rel.versionCode)
        assertEquals(15, rel.lotmBuild)
        assertEquals("https://example.com/arm64.apk", rel.apkUrl)
        assertEquals(48650000L, rel.apkSizeBytes)

        assertTrue(LotmAppUpdater.isNewerRelease(74229L, 14, rel))
        assertFalse(LotmAppUpdater.isNewerRelease(74239L, 15, rel))
        assertFalse(LotmAppUpdater.isNewerRelease(74259L, 16, rel))
    }

    @Test
    fun screenBackNavigationJellyCurves() {
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenBackExitScaleX(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenBackExitScaleY(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenBackReturnScaleX(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenBackReturnScaleY(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePredictiveBackScaleX(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computePredictiveBackScaleY(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeSwipeBackUnderScaleX(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeSwipeBackUnderScaleY(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenSettleScaleX(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenSettleScaleX(1f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenSettleScaleY(0f), 0f)
        assertEquals(1f, LiquidGlassJellyAnimator.computeScreenSettleScaleY(1f), 0f)

        var sawReturnAsymmetry = false
        var sawSettleAntiPhase = false
        for (i in 1 until 20) {
            val p = i / 20f
            val ex = LiquidGlassJellyAnimator.computeScreenBackExitScaleX(p)
            val ey = LiquidGlassJellyAnimator.computeScreenBackExitScaleY(p)
            assertTrue("Back exit out of bounds at $p: $ex $ey", ex in 0.90f..1f && ey in 0.94f..1.03f)

            val rx = LiquidGlassJellyAnimator.computeScreenBackReturnScaleX(p)
            val ry = LiquidGlassJellyAnimator.computeScreenBackReturnScaleY(p)
            assertTrue("Back return out of bounds at $p: $rx $ry", rx in 0.94f..1.03f && ry in 0.95f..1.03f)
            if (kotlin.math.abs(rx - ry) > 0.005f) sawReturnAsymmetry = true

            val px = LiquidGlassJellyAnimator.computePredictiveBackScaleX(p)
            val py = LiquidGlassJellyAnimator.computePredictiveBackScaleY(p)
            assertTrue("Predictive back must squash X and stretch Y: $px $py", px in 0.96f..1f && py in 1f..1.025f)

            val ux = LiquidGlassJellyAnimator.computeSwipeBackUnderScaleX(p)
            val uy = LiquidGlassJellyAnimator.computeSwipeBackUnderScaleY(p)
            assertTrue("Swipe under-scale out of bounds at $p: $ux $uy", ux in 0.96f..1f && uy in 0.97f..1f)

            val sx = LiquidGlassJellyAnimator.computeScreenSettleScaleX(p)
            val sy = LiquidGlassJellyAnimator.computeScreenSettleScaleY(p)
            assertTrue("Settle scale out of bounds at $p: $sx $sy", sx in 0.97f..1.03f && sy in 0.97f..1.03f)
            if ((sx - 1f) * (sy - 1f) < -1e-6f) sawSettleAntiPhase = true
        }
        assertTrue("Expected asymmetric back-return jelly", sawReturnAsymmetry)
        assertTrue("Expected anti-phase screen settle jelly", sawSettleAntiPhase)
    }

    @Test
    fun jellyStrengthPreferenceScalesAllJellyCurvesSafely() {
        try {
            LiquidGlassPreferences.resetToDefaults()
            assertEquals(1.0f, LiquidGlassPreferences.jellyStrength, 0f)
            assertEquals(1.0f, LiquidGlassPreferences.effectiveJellyStrength(), 0f)

            LiquidGlassPreferences.jellyStrength = -0.5f
            assertEquals(0f, LiquidGlassPreferences.jellyStrength, 0f)
            LiquidGlassPreferences.jellyStrength = 2.6f
            assertEquals(1.8f, LiquidGlassPreferences.jellyStrength, 0f)

            LiquidGlassPreferences.metaballAnimationsEnabled = false
            assertEquals(0f, LiquidGlassPreferences.effectiveJellyStrength(), 0f)
            LiquidGlassPreferences.metaballAnimationsEnabled = true
            LiquidGlassPreferences.enabled = false
            assertEquals(0f, LiquidGlassPreferences.effectiveJellyStrength(), 0f)
            LiquidGlassPreferences.resetToDefaults()
            assertEquals(1.0f, LiquidGlassPreferences.jellyStrength, 0f)
            assertEquals(1.0f, LiquidGlassPreferences.effectiveJellyStrength(), 0f)

            // At 0f, curves must stay completely flat at 1f
            for (i in 1 until 20) {
                val p = i / 20f
                assertEquals(1f, LiquidGlassJellyAnimator.computeTapJellyScaleX(p, 1f, false, 0f), 0f)
                assertEquals(1f, LiquidGlassJellyAnimator.computeTapJellyScaleY(p, 1f, false, 0f), 0f)
                assertEquals(1f, LiquidGlassJellyAnimator.computeSheetJellyScaleX(p, 0f), 0f)
                assertEquals(1f, LiquidGlassJellyAnimator.computeSheetJellyScaleY(p, 0f), 0f)
                assertEquals(1f, LiquidGlassJellyAnimator.computeScreenSettleScaleX(p, 0f), 0f)
                assertEquals(1f, LiquidGlassJellyAnimator.computeScreenSettleScaleY(p, 0f), 0f)
            }
            val flatDock = LiquidGlassJellyMath.computeSquashStretch(60f, 0f, 100f, 1f, 0f)
            assertEquals(1f, flatDock.scaleX, 0f)
            assertEquals(1f, flatDock.scaleY, 0f)

            // Monotonic peak scaling across 0.5f < 1.0f < 1.8f within safe positive bounds
            fun peakTapDev(j: Float): Float {
                var peak = 0f
                for (i in 1 until 40) {
                    val t = i / 40f
                    val x = LiquidGlassJellyAnimator.computeTapJellyScaleX(t, 1f, false, j)
                    val y = LiquidGlassJellyAnimator.computeTapJellyScaleY(t, 1f, false, j)
                    assertTrue("Tap scale out of safe bounds for j=$j: $x $y", x in 0.5f..1.35f && y in 0.5f..1.35f)
                    peak = maxOf(peak, kotlin.math.abs(x - 1f), kotlin.math.abs(y - 1f))
                }
                return peak
            }

            fun peakMenuOvershoot(j: Float): Float {
                var peak = 0f
                for (ms in 120..450 step 5) {
                    val f = LiquidGlassMenuBloomPhysics.computeOpenFrame(ms.toFloat(), false, j)
                    assertTrue("Open bloom scale out of safe bounds for j=$j: $f", f.scaleX in 0.3f..1.35f && f.scaleY in 0.4f..1.35f)
                    peak = maxOf(peak, f.scaleX - 1f, f.scaleY - 1f)
                }
                return peak
            }

            val tapLow = peakTapDev(0.5f)
            val tapMid = peakTapDev(1.0f)
            val tapHigh = peakTapDev(1.8f)
            assertTrue("Expected tap peak monotonic: $tapLow < $tapMid < $tapHigh", tapLow < tapMid && tapMid < tapHigh)

            val dockLow = kotlin.math.abs(LiquidGlassJellyMath.computeSquashStretch(60f, 0f, 100f, 1f, 0.5f).scaleX - 1f)
            val dockMid = kotlin.math.abs(LiquidGlassJellyMath.computeSquashStretch(60f, 0f, 100f, 1f, 1.0f).scaleX - 1f)
            val dockHigh = kotlin.math.abs(LiquidGlassJellyMath.computeSquashStretch(60f, 0f, 100f, 1f, 1.8f).scaleX - 1f)
            assertTrue("Expected dock peak monotonic: $dockLow < $dockMid < $dockHigh", dockLow < dockMid && dockMid < dockHigh)

            val menuLow = peakMenuOvershoot(0.5f)
            val menuMid = peakMenuOvershoot(1.0f)
            val menuHigh = peakMenuOvershoot(1.8f)
            assertTrue("Expected menu bloom overshoot monotonic: $menuLow < $menuMid < $menuHigh", menuLow < menuMid && menuMid < menuHigh)
        } finally {
            LiquidGlassPreferences.resetToDefaults()
        }
    }
}
