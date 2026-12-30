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
            assertTrue("Popup scaleX out of bounds at $p: $px", px in 0.80f..1.10f)
            assertTrue("Popup scaleY out of bounds at $p: $py", py in 0.80f..1.10f)
            if (kotlin.math.abs(px - py) > 0.01f) sawPopupAsymmetry = true

            val sx = LiquidGlassJellyAnimator.computeSheetJellyScaleX(p)
            val sy = LiquidGlassJellyAnimator.computeSheetJellyScaleY(p)
            assertTrue("Sheet scaleX out of bounds at $p: $sx", sx in 0.92f..1.08f)
            assertTrue("Sheet scaleY out of bounds at $p: $sy", sy in 0.92f..1.08f)
            if ((sx - 1f) * (sy - 1f) < -1e-6f) sawSheetAntiPhase = true

            val ex = LiquidGlassJellyAnimator.computeScreenEnterScaleX(p)
            val ey = LiquidGlassJellyAnimator.computeScreenEnterScaleY(p)
            assertTrue("Screen enter scaleX out of bounds at $p: $ex", ex in 0.94f..1.03f)
            assertTrue("Screen enter scaleY out of bounds at $p: $ey", ey in 0.94f..1.03f)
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
        assertTrue("Expected pressedY compressed more deeply than pressedX: x=$pressedX, y=$pressedY", pressedY < pressedX && pressedY >= 0.76f)

        val reboundX = LiquidGlassJellyAnimator.computePressJellyScaleX(-0.35f, 1f, 0.08f)
        val reboundY = LiquidGlassJellyAnimator.computePressJellyScaleY(-0.35f, 1f, 0.08f)
        assertTrue("Expected rebound stretch > 1.0: x=$reboundX, y=$reboundY", reboundX > 1f && reboundY > reboundX && reboundY <= 1.16f)
    }
}
