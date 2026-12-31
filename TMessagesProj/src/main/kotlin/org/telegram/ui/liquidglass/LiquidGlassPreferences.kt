package org.telegram.ui.liquidglass

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Persistent, real-time preferences controlling LOTM's iOS 26+ Liquid Glass transparency,
 * blur depth, water-glass ripple intensity, specular rim brilliance, and bottom dock bounce physics.
 *
 * Pure math helpers are safe on JVM unit tests (no Android framework calls required).
 */
object LiquidGlassPreferences {

    private const val PREFS_NAME = "lotm_liquid_glass_prefs"

    private const val KEY_ENABLED = "enabled"
    private const val KEY_GLASS_TRANSPARENCY = "glass_transparency"
    private const val KEY_BLUR_STRENGTH = "blur_strength"
    private const val KEY_WATER_EFFECT_ENABLED = "water_effect_enabled"
    private const val KEY_WATER_INTENSITY = "water_intensity"
    private const val KEY_SPECULAR_RIM_STRENGTH = "specular_rim_strength"
    private const val KEY_DOCK_PHYSICS_BOUNCE = "dock_physics_bounce"
    private const val KEY_DOCK_HAPTICS_ENABLED = "dock_haptics_enabled"
    private const val KEY_GYRO_SPECULAR_ENABLED = "gyro_specular_enabled"
    private const val KEY_METABALL_ANIMATIONS_ENABLED = "metaball_animations_enabled"
    private const val KEY_JELLY_STRENGTH = "jelly_strength"
    private const val KEY_DYNAMIC_ISLAND_ENABLED = "dynamic_island_enabled"
    private const val KEY_PROGRESSIVE_EDGE_BLUR_ENABLED = "progressive_edge_blur_enabled"
    private const val KEY_LOTM_GRAY_FOG_ENABLED = "lotm_gray_fog_enabled"

    const val DEFAULT_ENABLED = true
    const val DEFAULT_GLASS_TRANSPARENCY = 0.58f
    const val DEFAULT_BLUR_STRENGTH = 0.55f
    const val DEFAULT_WATER_EFFECT_ENABLED = true
    const val DEFAULT_WATER_INTENSITY = 1.0f
    const val DEFAULT_SPECULAR_RIM_STRENGTH = 1.0f
    const val DEFAULT_DOCK_PHYSICS_BOUNCE = true
    const val DEFAULT_DOCK_HAPTICS_ENABLED = true
    const val DEFAULT_GYRO_SPECULAR_ENABLED = true
    const val DEFAULT_METABALL_ANIMATIONS_ENABLED = true
    const val DEFAULT_JELLY_STRENGTH = 1.0f
    const val MIN_JELLY_STRENGTH = 0f
    const val MAX_JELLY_STRENGTH = 1.8f
    const val DEFAULT_DYNAMIC_ISLAND_ENABLED = true
    const val DEFAULT_PROGRESSIVE_EDGE_BLUR_ENABLED = true
    const val DEFAULT_LOTM_GRAY_FOG_ENABLED = true

    private var prefs: SharedPreferences? = null

    /** Observed by Jetpack Compose surfaces for immediate live updates on slider changes. */
    var revision by mutableIntStateOf(0)
        private set

    private var enabledState: Boolean = DEFAULT_ENABLED
    private var glassTransparencyState: Float = DEFAULT_GLASS_TRANSPARENCY
    private var blurStrengthState: Float = DEFAULT_BLUR_STRENGTH
    private var waterEffectEnabledState: Boolean = DEFAULT_WATER_EFFECT_ENABLED
    private var waterIntensityState: Float = DEFAULT_WATER_INTENSITY
    private var specularRimStrengthState: Float = DEFAULT_SPECULAR_RIM_STRENGTH
    private var dockPhysicsBounceState: Boolean = DEFAULT_DOCK_PHYSICS_BOUNCE
    private var dockHapticsEnabledState: Boolean = DEFAULT_DOCK_HAPTICS_ENABLED
    private var gyroSpecularEnabledState: Boolean = DEFAULT_GYRO_SPECULAR_ENABLED
    private var metaballAnimationsEnabledState: Boolean = DEFAULT_METABALL_ANIMATIONS_ENABLED
    private var jellyStrengthState: Float = DEFAULT_JELLY_STRENGTH
    private var dynamicIslandEnabledState: Boolean = DEFAULT_DYNAMIC_ISLAND_ENABLED
    private var progressiveEdgeBlurEnabledState: Boolean = DEFAULT_PROGRESSIVE_EDGE_BLUR_ENABLED
    private var lotmGrayFogEnabledState: Boolean = DEFAULT_LOTM_GRAY_FOG_ENABLED

    @JvmStatic
    var enabled: Boolean
        get() = enabledState
        set(value) {
            if (enabledState == value) return
            enabledState = value
            persistAndNotify { putBoolean(KEY_ENABLED, value) }
        }

    @JvmStatic
    var glassTransparency: Float
        get() = glassTransparencyState
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (glassTransparencyState == clamped) return
            glassTransparencyState = clamped
            persistAndNotify { putFloat(KEY_GLASS_TRANSPARENCY, clamped) }
        }

    @JvmStatic
    var blurStrength: Float
        get() = blurStrengthState
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (blurStrengthState == clamped) return
            blurStrengthState = clamped
            persistAndNotify { putFloat(KEY_BLUR_STRENGTH, clamped) }
        }

    @JvmStatic
    var waterEffectEnabled: Boolean
        get() = waterEffectEnabledState
        set(value) {
            if (waterEffectEnabledState == value) return
            waterEffectEnabledState = value
            persistAndNotify { putBoolean(KEY_WATER_EFFECT_ENABLED, value) }
        }

    @JvmStatic
    var waterIntensity: Float
        get() = waterIntensityState
        set(value) {
            val clamped = value.coerceIn(0f, 1.5f)
            if (waterIntensityState == clamped) return
            waterIntensityState = clamped
            persistAndNotify { putFloat(KEY_WATER_INTENSITY, clamped) }
        }

    @JvmStatic
    var specularRimStrength: Float
        get() = specularRimStrengthState
        set(value) {
            val clamped = value.coerceIn(0.2f, 1.5f)
            if (specularRimStrengthState == clamped) return
            specularRimStrengthState = clamped
            persistAndNotify { putFloat(KEY_SPECULAR_RIM_STRENGTH, clamped) }
        }

    @JvmStatic
    var dockPhysicsBounce: Boolean
        get() = dockPhysicsBounceState
        set(value) {
            if (dockPhysicsBounceState == value) return
            dockPhysicsBounceState = value
            persistAndNotify { putBoolean(KEY_DOCK_PHYSICS_BOUNCE, value) }
        }

    @JvmStatic
    var dockHapticsEnabled: Boolean
        get() = dockHapticsEnabledState
        set(value) {
            if (dockHapticsEnabledState == value) return
            dockHapticsEnabledState = value
            persistAndNotify { putBoolean(KEY_DOCK_HAPTICS_ENABLED, value) }
        }

    @JvmStatic
    var gyroSpecularEnabled: Boolean
        get() = gyroSpecularEnabledState
        set(value) {
            if (gyroSpecularEnabledState == value) return
            gyroSpecularEnabledState = value
            persistAndNotify { putBoolean(KEY_GYRO_SPECULAR_ENABLED, value) }
        }

    @JvmStatic
    var metaballAnimationsEnabled: Boolean
        get() = metaballAnimationsEnabledState
        set(value) {
            if (metaballAnimationsEnabledState == value) return
            metaballAnimationsEnabledState = value
            persistAndNotify { putBoolean(KEY_METABALL_ANIMATIONS_ENABLED, value) }
        }

    @JvmStatic
    var jellyStrength: Float
        get() = jellyStrengthState
        set(value) {
            val clamped = value.coerceIn(MIN_JELLY_STRENGTH, MAX_JELLY_STRENGTH)
            if (jellyStrengthState == clamped) return
            jellyStrengthState = clamped
            persistAndNotify { putFloat(KEY_JELLY_STRENGTH, clamped) }
        }

    @JvmStatic
    var dynamicIslandEnabled: Boolean
        get() = dynamicIslandEnabledState
        set(value) {
            if (dynamicIslandEnabledState == value) return
            dynamicIslandEnabledState = value
            persistAndNotify { putBoolean(KEY_DYNAMIC_ISLAND_ENABLED, value) }
        }

    @JvmStatic
    var progressiveEdgeBlurEnabled: Boolean
        get() = progressiveEdgeBlurEnabledState
        set(value) {
            if (progressiveEdgeBlurEnabledState == value) return
            progressiveEdgeBlurEnabledState = value
            persistAndNotify { putBoolean(KEY_PROGRESSIVE_EDGE_BLUR_ENABLED, value) }
        }

    @JvmStatic
    var lotmGrayFogEnabled: Boolean
        get() = lotmGrayFogEnabledState
        set(value) {
            if (lotmGrayFogEnabledState == value) return
            lotmGrayFogEnabledState = value
            persistAndNotify { putBoolean(KEY_LOTM_GRAY_FOG_ENABLED, value) }
        }

    @JvmStatic
    fun isEnabled(): Boolean = enabledState

    @JvmStatic
    fun setEnabledFlag(value: Boolean) {
        enabled = value
    }

    @JvmStatic
    fun init(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        enabledState = sp.getBoolean(KEY_ENABLED, DEFAULT_ENABLED)
        glassTransparencyState = sp.getFloat(KEY_GLASS_TRANSPARENCY, DEFAULT_GLASS_TRANSPARENCY).coerceIn(0f, 1f)
        blurStrengthState = sp.getFloat(KEY_BLUR_STRENGTH, DEFAULT_BLUR_STRENGTH).coerceIn(0f, 1f)
        waterEffectEnabledState = sp.getBoolean(KEY_WATER_EFFECT_ENABLED, DEFAULT_WATER_EFFECT_ENABLED)
        waterIntensityState = sp.getFloat(KEY_WATER_INTENSITY, DEFAULT_WATER_INTENSITY).coerceIn(0f, 1.5f)
        specularRimStrengthState = sp.getFloat(KEY_SPECULAR_RIM_STRENGTH, DEFAULT_SPECULAR_RIM_STRENGTH).coerceIn(0.2f, 1.5f)
        dockPhysicsBounceState = sp.getBoolean(KEY_DOCK_PHYSICS_BOUNCE, DEFAULT_DOCK_PHYSICS_BOUNCE)
        dockHapticsEnabledState = sp.getBoolean(KEY_DOCK_HAPTICS_ENABLED, DEFAULT_DOCK_HAPTICS_ENABLED)
        gyroSpecularEnabledState = sp.getBoolean(KEY_GYRO_SPECULAR_ENABLED, DEFAULT_GYRO_SPECULAR_ENABLED)
        metaballAnimationsEnabledState = sp.getBoolean(KEY_METABALL_ANIMATIONS_ENABLED, DEFAULT_METABALL_ANIMATIONS_ENABLED)
        jellyStrengthState = sp.getFloat(KEY_JELLY_STRENGTH, DEFAULT_JELLY_STRENGTH).coerceIn(MIN_JELLY_STRENGTH, MAX_JELLY_STRENGTH)
        dynamicIslandEnabledState = sp.getBoolean(KEY_DYNAMIC_ISLAND_ENABLED, DEFAULT_DYNAMIC_ISLAND_ENABLED)
        progressiveEdgeBlurEnabledState = sp.getBoolean(KEY_PROGRESSIVE_EDGE_BLUR_ENABLED, DEFAULT_PROGRESSIVE_EDGE_BLUR_ENABLED)
        lotmGrayFogEnabledState = sp.getBoolean(KEY_LOTM_GRAY_FOG_ENABLED, DEFAULT_LOTM_GRAY_FOG_ENABLED)
        revision++
        notifyEngine()
    }

    @JvmStatic
    fun resetToDefaults() {
        enabledState = DEFAULT_ENABLED
        glassTransparencyState = DEFAULT_GLASS_TRANSPARENCY
        blurStrengthState = DEFAULT_BLUR_STRENGTH
        waterEffectEnabledState = DEFAULT_WATER_EFFECT_ENABLED
        waterIntensityState = DEFAULT_WATER_INTENSITY
        specularRimStrengthState = DEFAULT_SPECULAR_RIM_STRENGTH
        dockPhysicsBounceState = DEFAULT_DOCK_PHYSICS_BOUNCE
        dockHapticsEnabledState = DEFAULT_DOCK_HAPTICS_ENABLED
        gyroSpecularEnabledState = DEFAULT_GYRO_SPECULAR_ENABLED
        metaballAnimationsEnabledState = DEFAULT_METABALL_ANIMATIONS_ENABLED
        jellyStrengthState = DEFAULT_JELLY_STRENGTH
        dynamicIslandEnabledState = DEFAULT_DYNAMIC_ISLAND_ENABLED
        progressiveEdgeBlurEnabledState = DEFAULT_PROGRESSIVE_EDGE_BLUR_ENABLED
        lotmGrayFogEnabledState = DEFAULT_LOTM_GRAY_FOG_ENABLED
        persistAndNotify {
            putBoolean(KEY_ENABLED, enabledState)
            putFloat(KEY_GLASS_TRANSPARENCY, glassTransparencyState)
            putFloat(KEY_BLUR_STRENGTH, blurStrengthState)
            putBoolean(KEY_WATER_EFFECT_ENABLED, waterEffectEnabledState)
            putFloat(KEY_WATER_INTENSITY, waterIntensityState)
            putFloat(KEY_SPECULAR_RIM_STRENGTH, specularRimStrengthState)
            putBoolean(KEY_DOCK_PHYSICS_BOUNCE, dockPhysicsBounceState)
            putBoolean(KEY_DOCK_HAPTICS_ENABLED, dockHapticsEnabledState)
            putBoolean(KEY_GYRO_SPECULAR_ENABLED, gyroSpecularEnabledState)
            putBoolean(KEY_METABALL_ANIMATIONS_ENABLED, metaballAnimationsEnabledState)
            putFloat(KEY_JELLY_STRENGTH, jellyStrengthState)
            putBoolean(KEY_DYNAMIC_ISLAND_ENABLED, dynamicIslandEnabledState)
            putBoolean(KEY_PROGRESSIVE_EDGE_BLUR_ENABLED, progressiveEdgeBlurEnabledState)
            putBoolean(KEY_LOTM_GRAY_FOG_ENABLED, lotmGrayFogEnabledState)
        }
    }

    private fun persistAndNotify(editBlock: SharedPreferences.Editor.() -> Unit) {
        prefs?.edit()?.apply {
            editBlock()
            apply()
        }
        revision++
        notifyEngine()
    }

    private fun notifyEngine() {
        runCatching {
            org.telegram.utils.glass.GlassEngine.notifyCustomGlassSettingsChanged()
        }
        runCatching {
            LiquidGlassGyroController.onPreferencesChanged()
        }
    }

    @JvmStatic
    @JvmOverloads
    fun computeGlassAlpha(
        baseAlpha: Float,
        transparency: Float = glassTransparencyState,
        isEnabled: Boolean = enabledState
    ): Float {
        if (!isEnabled) return baseAlpha.coerceIn(0f, 1f)
        val factor = 1.0f - transparency.coerceIn(0f, 1f) * 0.80f
        return (baseAlpha * factor).coerceIn(0.14f, 0.96f)
    }

    @JvmStatic
    @JvmOverloads
    fun computeBubbleAlpha(
        baseAlpha: Int,
        transparency: Float = glassTransparencyState,
        isEnabled: Boolean = enabledState
    ): Int {
        if (!isEnabled) return baseAlpha.coerceIn(0, 255)
        val factor = 1.0f - transparency.coerceIn(0f, 1f) * 0.30f
        return (baseAlpha * factor).toInt().coerceIn(0, 255)
    }

    @JvmStatic
    @JvmOverloads
    fun effectiveWaterIntensity(
        isEnabled: Boolean = enabledState,
        waterEnabled: Boolean = waterEffectEnabledState,
        intensity: Float = waterIntensityState
    ): Float {
        if (!isEnabled || !waterEnabled) return 0f
        return intensity.coerceIn(0f, 1.5f)
    }

    @JvmStatic
    @JvmOverloads
    fun effectiveSpecularStrength(
        isEnabled: Boolean = enabledState,
        rim: Float = specularRimStrengthState
    ): Float {
        if (!isEnabled) return 0f
        return rim.coerceIn(0.2f, 1.5f)
    }

    @JvmStatic
    @JvmOverloads
    fun effectiveJellyStrength(
        isEnabled: Boolean = enabledState,
        jellyEnabled: Boolean = metaballAnimationsEnabledState,
        strength: Float = jellyStrengthState
    ): Float {
        if (!isEnabled || !jellyEnabled) return 0f
        return strength.coerceIn(MIN_JELLY_STRENGTH, MAX_JELLY_STRENGTH)
    }

    @JvmStatic
    fun currentRevision(): Int = revision

    @JvmStatic
    @JvmOverloads
    fun computeCrystalTintAlpha(
        isDark: Boolean,
        transparency: Float = glassTransparencyState,
        isEnabled: Boolean = enabledState
    ): Float {
        if (!isEnabled) return if (isDark) 0.90f else 0.94f
        val t = transparency.coerceIn(0f, 1f)
        return if (isDark) {
            (0.44f * (1f - t * 0.88f)).coerceIn(0.05f, 0.56f)
        } else {
            (0.66f * (1f - t * 0.78f)).coerceIn(0.14f, 0.76f)
        }
    }

    @JvmStatic
    @JvmOverloads
    fun liveGlassBlurDp(
        blur: Float = blurStrengthState,
        isEnabled: Boolean = enabledState
    ): Float {
        if (!isEnabled || blur <= 0.02f) return 0f
        val b = blur.coerceIn(0f, 1f)
        return 0.45f + 6.55f * b * b
    }

    @JvmStatic
    @JvmOverloads
    fun dockBlurRadiusDp(
        blur: Float = blurStrengthState,
        isEnabled: Boolean = enabledState
    ): Float {
        if (!isEnabled || blur <= 0.02f) return 0f
        val b = blur.coerceIn(0f, 1f)
        return 0.40f + 7.60f * b * b
    }

    @JvmStatic
    @JvmOverloads
    fun computePopupAlpha(
        baseAlpha: Int,
        transparency: Float = glassTransparencyState,
        isEnabled: Boolean = enabledState
    ): Int {
        if (!isEnabled) return baseAlpha.coerceIn(0, 255)
        val t = transparency.coerceIn(0f, 1f)
        return (baseAlpha * (0.94f - t * 0.24f)).toInt().coerceIn(0, 255)
    }

    @JvmStatic
    fun summarySubtitle(): String {
        if (!enabledState) return "O‘chirilgan"
        return "Shaffoflik ${(glassTransparencyState * 100).toInt()}% • Suv ${(effectiveWaterIntensity() * 100).toInt()}% • Jley ${(effectiveJellyStrength() * 100).toInt()}%"
    }
}
