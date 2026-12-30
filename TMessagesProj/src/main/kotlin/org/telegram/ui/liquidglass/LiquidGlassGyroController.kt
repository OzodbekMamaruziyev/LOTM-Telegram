package org.telegram.ui.liquidglass

import android.app.Activity
import android.app.Application
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure JVM-testable directional specular light vector derived from phone tilt.
 */
data class GyroLightVector(
    val angleDeg: Float,
    val dirX: Float,
    val dirY: Float
)

/**
 * Lifecycle-aware gyroscope / gravity / accelerometer controller that drives
 * dynamic 3D specular reflections across all Liquid Glass surfaces.
 *
 * - Requires ZERO Android permissions.
 * - Registers sensor listeners ONLY when the app has a resumed Activity AND
 *   both `LiquidGlassPreferences.enabled` and `LiquidGlassPreferences.gyroSpecularEnabled` are true.
 * - Caps updates to ~25fps while tilting and emits zero updates while stationary.
 */
object LiquidGlassGyroController : SensorEventListener {

    private const val NEUTRAL_ANGLE_DEG = -90f
    private const val NEUTRAL_DIR_X = 0f
    private const val NEUTRAL_DIR_Y = -1f
    private const val MIN_UPDATE_INTERVAL_MS = 38L
    private const val MIN_TILT_DELTA = 0.025f
    private const val GLASS_NOTIFY_DELTA = 0.03f

    private var appRef: Application? = null
    private var sensorManager: SensorManager? = null
    private var activeSensor: Sensor? = null
    private var registered = false
    private var resumedCount = 0
    private var lastUpdateMs = 0L

    private var smoothedTiltX = 0f
    private var smoothedTiltY = 0f
    private var dirXState = NEUTRAL_DIR_X
    private var dirYState = NEUTRAL_DIR_Y
    private var lastNotifiedDirX = NEUTRAL_DIR_X
    private var lastNotifiedDirY = NEUTRAL_DIR_Y

    private val rotMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    /** Observed by Jetpack Compose glass surfaces. */
    var liveLightAngleDeg by mutableFloatStateOf(NEUTRAL_ANGLE_DEG)
        private set

    var liveTiltX by mutableFloatStateOf(0f)
        private set

    var liveTiltY by mutableFloatStateOf(0f)
        private set

    @JvmStatic
    fun init(app: Application) {
        if (appRef != null) return
        appRef = app
        sensorManager = runCatching {
            app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        }.getOrNull()
        activeSensor = pickBestSensor(sensorManager)

        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) {
                resumedCount++
                updateRegistration()
            }
            override fun onActivityPaused(activity: Activity) {
                resumedCount = (resumedCount - 1).coerceAtLeast(0)
                updateRegistration()
            }
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    private fun pickBestSensor(sm: SensorManager?): Sensor? {
        if (sm == null) return null
        return sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    @JvmStatic
    fun onPreferencesChanged() {
        updateRegistration()
    }

    private fun updateRegistration() {
        val want = resumedCount > 0 &&
            LiquidGlassPreferences.enabled &&
            LiquidGlassPreferences.gyroSpecularEnabled &&
            sensorManager != null &&
            activeSensor != null

        if (want && !registered) {
            runCatching {
                registered = sensorManager?.registerListener(
                    this,
                    activeSensor,
                    SensorManager.SENSOR_DELAY_UI
                ) == true
            }
        } else if (!want && registered) {
            runCatching {
                sensorManager?.unregisterListener(this)
            }
            registered = false
            resetToNeutral()
        } else if (!want) {
            resetToNeutral()
        }
    }

    private fun resetToNeutral() {
        smoothedTiltX = 0f
        smoothedTiltY = 0f
        val changed = abs(dirXState - NEUTRAL_DIR_X) > 0.01f || abs(dirYState - NEUTRAL_DIR_Y) > 0.01f
        dirXState = NEUTRAL_DIR_X
        dirYState = NEUTRAL_DIR_Y
        liveLightAngleDeg = NEUTRAL_ANGLE_DEG
        liveTiltX = 0f
        liveTiltY = 0f
        if (changed) {
            lastNotifiedDirX = NEUTRAL_DIR_X
            lastNotifiedDirY = NEUTRAL_DIR_Y
            runCatching {
                org.telegram.utils.glass.GlassEngine.notifyGyroLightChanged()
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !LiquidGlassPreferences.enabled || !LiquidGlassPreferences.gyroSpecularEnabled) {
            return
        }
        val now = SystemClock.uptimeMillis()
        if (now - lastUpdateMs < MIN_UPDATE_INTERVAL_MS) return

        val rawX: Float
        val rawY: Float
        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                if (event.values.size < 3) return
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                SensorManager.getOrientation(rotMatrix, orientation)
                // orientation[2] = roll, orientation[1] = pitch
                rawX = (orientation[2] / 0.65f).coerceIn(-1f, 1f)
                rawY = ((orientation[1] + 0.78f) / 0.65f).coerceIn(-1f, 1f)
            }
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                if (event.values.size < 3) return
                rawX = (-event.values[0] / 6.5f).coerceIn(-1f, 1f)
                rawY = ((event.values[1] - 6.0f) / 6.5f).coerceIn(-1f, 1f)
            }
            else -> return
        }

        val nextX = smoothTilt(smoothedTiltX, rawX, 0.14f)
        val nextY = smoothTilt(smoothedTiltY, rawY, 0.14f)
        if (abs(nextX - liveTiltX) < MIN_TILT_DELTA && abs(nextY - liveTiltY) < MIN_TILT_DELTA) {
            smoothedTiltX = nextX
            smoothedTiltY = nextY
            return
        }

        lastUpdateMs = now
        smoothedTiltX = nextX
        smoothedTiltY = nextY
        val vec = computeLightFromTilt(nextX, nextY)
        dirXState = vec.dirX
        dirYState = vec.dirY
        liveLightAngleDeg = vec.angleDeg
        liveTiltX = nextX
        liveTiltY = nextY

        if (abs(vec.dirX - lastNotifiedDirX) > GLASS_NOTIFY_DELTA ||
            abs(vec.dirY - lastNotifiedDirY) > GLASS_NOTIFY_DELTA
        ) {
            lastNotifiedDirX = vec.dirX
            lastNotifiedDirY = vec.dirY
            runCatching {
                org.telegram.utils.glass.GlassEngine.notifyGyroLightChanged()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    @JvmStatic
    fun lightAngleDeg(): Float =
        if (LiquidGlassPreferences.enabled && LiquidGlassPreferences.gyroSpecularEnabled) liveLightAngleDeg else NEUTRAL_ANGLE_DEG

    @JvmStatic
    fun lightDirX(): Float =
        if (LiquidGlassPreferences.enabled && LiquidGlassPreferences.gyroSpecularEnabled) dirXState else NEUTRAL_DIR_X

    @JvmStatic
    fun lightDirY(): Float =
        if (LiquidGlassPreferences.enabled && LiquidGlassPreferences.gyroSpecularEnabled) dirYState else NEUTRAL_DIR_Y

    @JvmStatic
    fun tiltX(): Float =
        if (LiquidGlassPreferences.enabled && LiquidGlassPreferences.gyroSpecularEnabled) liveTiltX else 0f

    @JvmStatic
    fun tiltY(): Float =
        if (LiquidGlassPreferences.enabled && LiquidGlassPreferences.gyroSpecularEnabled) liveTiltY else 0f

    @JvmStatic
    @JvmOverloads
    fun smoothTilt(prev: Float, target: Float, alpha: Float = 0.14f): Float {
        val a = alpha.coerceIn(0.01f, 1f)
        return prev + (target - prev) * a
    }

    @JvmStatic
    fun computeLightFromTilt(tiltX: Float, tiltY: Float): GyroLightVector {
        val cx = tiltX.coerceIn(-1f, 1f)
        val cy = tiltY.coerceIn(-1f, 1f)
        val angleDeg = (-90f + cx * 42f).coerceIn(-138f, -42f)
        val rad = Math.toRadians(angleDeg.toDouble())
        val rawDx = cos(rad).toFloat()
        val rawDy = sin(rad).toFloat() + cy * 0.22f
        val len = sqrt(rawDx * rawDx + rawDy * rawDy)
        return if (len > 0.0001f) {
            val ndx = rawDx / len
            val ndy = rawDy / len
            GyroLightVector(
                angleDeg = angleDeg,
                dirX = if (abs(ndx) < 1e-5f) 0f else ndx,
                dirY = ndy
            )
        } else {
            GyroLightVector(NEUTRAL_ANGLE_DEG, NEUTRAL_DIR_X, NEUTRAL_DIR_Y)
        }
    }
}
