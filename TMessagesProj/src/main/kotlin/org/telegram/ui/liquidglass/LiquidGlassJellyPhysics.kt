package org.telegram.ui.liquidglass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Pure physics constants and squash/stretch + rubber-band math for the Liquid Glass floating dock.
 * Kept pure (Android-free) so unit tests can verify every bound directly.
 */
object LiquidGlassJellyMath {
    const val LEADING_DAMPING_RATIO = 0.78f
    const val LEADING_STIFFNESS = 420f

    const val TRAILING_DAMPING_RATIO = 0.58f
    const val TRAILING_STIFFNESS = 195f

    const val OVERDRAG_RESISTANCE = 0.40f
    const val MAX_OVERDRAG_FRACTION = 0.14f

    const val MIN_SCALE_X = 0.86f
    const val MAX_SCALE_X = 1.18f
    const val MIN_SCALE_Y = 0.88f
    const val MAX_SCALE_Y = 1.14f

    /**
     * Computes horizontal rubber-band displacement when dragging outside `[minOffset, maxOffset]`.
     */
    fun applyRubberBand(
        rawOffset: Float,
        minOffset: Float,
        maxOffset: Float,
        tabWidth: Float,
        resistance: Float = OVERDRAG_RESISTANCE,
        maxOverdragFraction: Float = MAX_OVERDRAG_FRACTION
    ): Float {
        if (tabWidth <= 0f) return rawOffset.coerceIn(minOffset, maxOffset)
        val maxOverdragPx = tabWidth * maxOverdragFraction
        return when {
            rawOffset < minOffset -> {
                val excess = (minOffset - rawOffset) * resistance
                val damped = (excess * maxOverdragPx) / (excess + maxOverdragPx)
                minOffset - damped.coerceAtMost(maxOverdragPx)
            }
            rawOffset > maxOffset -> {
                val excess = (rawOffset - maxOffset) * resistance
                val damped = (excess * maxOverdragPx) / (excess + maxOverdragPx)
                maxOffset + damped.coerceAtMost(maxOverdragPx)
            }
            else -> rawOffset
        }
    }

    /**
     * Computes squash-and-stretch scale factors from `lagFraction = (leading - trailing) / tabWidth`
     * and `landingCompression` (when the trailing edge catches up or overshoots).
     *
     * - During drag / jump: stretches horizontally (up to 1.18×) and thins vertically (down to 0.88×).
     * - On landing overshoot (opposite sign / velocity reversal): compresses horizontally (down to 0.86×)
     *   and bulges vertically (up to 1.14×).
     */
    fun computeSquashStretch(
        leadingOffset: Float,
        trailingOffset: Float,
        tabWidth: Float,
        travelDirection: Float = 0f,
        jellyStrength: Float = 1f
    ): JellyScale {
        if (tabWidth <= 1e-3f) return JellyScale(1f, 1f, 0f)
        val lagFraction = (leadingOffset - trailingOffset) / tabWidth
        val j = jellyStrength.coerceIn(0f, 1.8f)
        if (j <= 0.001f) return JellyScale(1f, 1f, lagFraction)
        val extra = (j - 1f).coerceAtLeast(0f)
        val minScaleX = (MIN_SCALE_X - 0.125f * extra).coerceAtLeast(0.76f)
        val maxScaleX = (MAX_SCALE_X + 0.125f * extra).coerceAtMost(1.28f)
        val minScaleY = (MIN_SCALE_Y - 0.125f * extra).coerceAtLeast(0.78f)
        val maxScaleY = (MAX_SCALE_Y + 0.125f * extra).coerceAtMost(1.24f)
        val mag = abs(lagFraction).coerceIn(0f, 1.5f)
        val isOvershoot = travelDirection != 0f && lagFraction != 0f && sign(lagFraction) != sign(travelDirection)

        return if (isOvershoot) {
            val t = (mag / 0.35f).coerceIn(0f, 1f)
            val scaleX = (1f - 0.14f * j * t).coerceIn(minScaleX, maxScaleX)
            val scaleY = (1f + 0.14f * j * t).coerceIn(minScaleY, maxScaleY)
            JellyScale(scaleX = scaleX, scaleY = scaleY, lagFraction = lagFraction)
        } else {
            val t = (mag / 0.55f).coerceIn(0f, 1f)
            val scaleX = (1f + 0.18f * j * t).coerceIn(minScaleX, maxScaleX)
            val scaleY = (1f - 0.12f * j * t).coerceIn(minScaleY, maxScaleY)
            JellyScale(scaleX = scaleX, scaleY = scaleY, lagFraction = lagFraction)
        }
    }
}

@Immutable
data class JellyScale(
    val scaleX: Float,
    val scaleY: Float,
    val lagFraction: Float
)

/**
 * Dual-spring jelly physics state powering the floating Liquid Glass lens indicator.
 */
class LiquidGlassJellyPhysics(
    initialOffset: Float = 0f
) {
    val leadingOffsetAnim: Animatable<Float, AnimationVector1D> = Animatable(initialOffset)
    val trailingOffsetAnim: Animatable<Float, AnimationVector1D> = Animatable(initialOffset)

    var lastTravelDirection: Float = 0f
        private set

    val leadingOffset: Float
        get() = leadingOffsetAnim.value

    val trailingOffset: Float
        get() = trailingOffsetAnim.value

    fun visualBounds(tabWidth: Float): Pair<Float, Float> {
        val lead = leadingOffsetAnim.value
        val trail = trailingOffsetAnim.value
        val left = minOf(lead, trail)
        val right = maxOf(lead, trail) + tabWidth
        return left to right
    }

    fun visualCenterX(tabWidth: Float): Float {
        return (leadingOffsetAnim.value + trailingOffsetAnim.value) * 0.5f + tabWidth * 0.5f
    }

    fun squashStretch(
        tabWidth: Float,
        jellyStrength: Float = LiquidGlassPreferences.effectiveJellyStrength()
    ): JellyScale {
        return LiquidGlassJellyMath.computeSquashStretch(
            leadingOffset = leadingOffsetAnim.value,
            trailingOffset = trailingOffsetAnim.value,
            tabWidth = tabWidth,
            travelDirection = lastTravelDirection,
            jellyStrength = jellyStrength
        )
    }

    fun snapTo(scope: CoroutineScope, targetOffset: Float) {
        lastTravelDirection = 0f
        scope.launch { leadingOffsetAnim.snapTo(targetOffset) }
        scope.launch { trailingOffsetAnim.snapTo(targetOffset) }
    }

    fun dragTo(scope: CoroutineScope, rawOffset: Float, minOffset: Float, maxOffset: Float, tabWidth: Float) {
        val rubber = LiquidGlassJellyMath.applyRubberBand(rawOffset, minOffset, maxOffset, tabWidth)
        val delta = rubber - leadingOffsetAnim.value
        if (abs(delta) > 0.5f) {
            lastTravelDirection = sign(delta)
        }
        scope.launch {
            leadingOffsetAnim.snapTo(rubber)
        }
        scope.launch {
            trailingOffsetAnim.animateTo(
                targetValue = rubber,
                animationSpec = spring(
                    dampingRatio = LiquidGlassJellyMath.TRAILING_DAMPING_RATIO,
                    stiffness = LiquidGlassJellyMath.TRAILING_STIFFNESS
                )
            )
        }
    }

    fun animateToTab(scope: CoroutineScope, targetOffset: Float) {
        val delta = targetOffset - leadingOffsetAnim.value
        if (abs(delta) > 0.5f) {
            lastTravelDirection = sign(delta)
        }
        scope.launch {
            leadingOffsetAnim.animateTo(
                targetValue = targetOffset,
                animationSpec = spring(
                    dampingRatio = LiquidGlassJellyMath.LEADING_DAMPING_RATIO,
                    stiffness = LiquidGlassJellyMath.LEADING_STIFFNESS
                )
            )
        }
        scope.launch {
            trailingOffsetAnim.animateTo(
                targetValue = targetOffset,
                animationSpec = spring(
                    dampingRatio = LiquidGlassJellyMath.TRAILING_DAMPING_RATIO,
                    stiffness = LiquidGlassJellyMath.TRAILING_STIFFNESS
                )
            )
        }
    }

    fun setFlingPosition(scope: CoroutineScope, offset: Float, velocity: Float) {
        if (abs(velocity) > 1f) {
            lastTravelDirection = sign(velocity)
        }
        scope.launch {
            leadingOffsetAnim.snapTo(offset)
        }
        scope.launch {
            trailingOffsetAnim.animateTo(
                targetValue = offset,
                animationSpec = spring(
                    dampingRatio = 0.62f,
                    stiffness = 240f
                )
            )
        }
    }
}

/**
 * Pure rigid-body momentum fling + viscous/Coulomb friction + elastic wall-bounce engine
 * for the floating Liquid Glass bottom dock puck. Safe on pure JVM unit tests.
 */
object LiquidGlassFlingMath {
    const val FLING_MIN_VELOCITY_DP_PER_SEC = 95f
    const val FLING_STOP_VELOCITY_PX_PER_SEC = 85f
    const val FLING_VISCOUS_DRAG = 2.35f
    const val FLING_COULOMB_FRICTION = 260f
    const val WALL_RESTITUTION = 0.72f
    const val MAX_FLING_VELOCITY_PX_PER_SEC = 6800f

    data class FlingStepResult(
        val position: Float,
        val velocity: Float,
        val bouncedWall: Int,
        val impactSpeed: Float
    )

    data class FlingOutcome(
        val finalOffset: Float,
        val stoppedTab: Int,
        val bounceCount: Int
    )

    fun stepFling(
        position: Float,
        velocity: Float,
        dtSec: Float,
        minOffset: Float,
        maxOffset: Float,
        viscousDrag: Float = FLING_VISCOUS_DRAG,
        coulombFriction: Float = FLING_COULOMB_FRICTION,
        restitution: Float = WALL_RESTITUTION
    ): FlingStepResult {
        if (maxOffset <= minOffset) {
            return FlingStepResult(minOffset, 0f, 0, 0f)
        }
        val dt = dtSec.coerceIn(0.001f, 0.032f)
        var x = position + velocity * dt
        var v = velocity
        var bouncedWall = 0
        var impactSpeed = 0f

        var iter = 0
        while (iter < 4 && (x < minOffset || x > maxOffset)) {
            if (x < minOffset) {
                impactSpeed = maxOf(impactSpeed, abs(v))
                x = minOffset + (minOffset - x)
                v = abs(v) * restitution
                bouncedWall = -1
            } else if (x > maxOffset) {
                impactSpeed = maxOf(impactSpeed, abs(v))
                x = maxOffset - (x - maxOffset)
                v = -abs(v) * restitution
                bouncedWall = 1
            }
            iter++
        }

        x = x.coerceIn(minOffset, maxOffset)
        v *= exp((-viscousDrag * dt).toDouble()).toFloat()
        val frictionDrop = coulombFriction * dt
        v = if (abs(v) <= frictionDrop) 0f else v - sign(v) * frictionDrop

        return FlingStepResult(
            position = x,
            velocity = v,
            bouncedWall = bouncedWall,
            impactSpeed = impactSpeed
        )
    }

    fun simulateFlingToRest(
        startOffset: Float,
        initialVelocity: Float,
        minOffset: Float,
        maxOffset: Float,
        tabWidth: Float,
        tabCount: Int,
        dtSec: Float = 1f / 120f
    ): FlingOutcome {
        var x = startOffset.coerceIn(minOffset, maxOffset)
        var v = initialVelocity.coerceIn(-MAX_FLING_VELOCITY_PX_PER_SEC, MAX_FLING_VELOCITY_PX_PER_SEC)
        var bounces = 0
        var elapsed = 0f

        while (abs(v) >= FLING_STOP_VELOCITY_PX_PER_SEC && elapsed < 3.0f) {
            val step = stepFling(x, v, dtSec, minOffset, maxOffset)
            x = step.position
            v = step.velocity
            if (step.bouncedWall != 0) bounces++
            elapsed += dtSec
        }

        val stoppedTab = if (tabWidth > 0f && tabCount > 0) {
            ((x - minOffset) / tabWidth).roundToInt().coerceIn(0, tabCount - 1)
        } else {
            0
        }
        return FlingOutcome(finalOffset = x, stoppedTab = stoppedTab, bounceCount = bounces)
    }
}

@Composable
fun rememberLiquidGlassJellyPhysics(initialOffset: Float = 0f): LiquidGlassJellyPhysics {
    return remember { LiquidGlassJellyPhysics(initialOffset) }
}
