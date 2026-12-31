package org.telegram.ui.liquidglass

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.RectF as AndroidRectF
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Immutable
data class DockTabItem(
    val id: Int,
    val label: String,
    val unselectedIcon: ImageVector,
    val selectedIcon: ImageVector,
    val badgeText: String? = null,
    val isBadgeAlert: Boolean = false,
    val avatarBitmap: Bitmap? = null
)

/**
 * 5-Layer Floating Liquid Glass Bottom Dock (`FloatingBottomNavBar`):
 * - Layer 1: Dock capsule background refracting live `backdropLayer` via `LIGHTWEIGHT_GLASS_AGSL`.
 * - Layer 1.5: Resting selection pill (`drawRestingSelectionPill`), 0 lens GPU cost at rest.
 * - Layer 2: Dual-layer icons (2A unselected outside lens via ClipOp.Difference; 2B selected inside lens scaled up to 1.16×).
 * - Layer 3: Lifted crystal-clear refractive lens (`LiquidGlassLiftedLensOverlay`) with `INTERACTIVE_INDICATOR_AGSL`.
 * - Layer 4: 3D outer shadow (offsetY=7dp, blur=4.5dp, EVEN_ODD outside lens) + inner top shadow deflated by 1.25dp.
 */
@Composable
fun FloatingBottomNavBar(
    tabs: List<DockTabItem>,
    selectedIndex: Int,
    isDark: Boolean,
    accentColor: Color,
    backdropDrawCallback: ((android.graphics.Canvas, Int, Int, Float, Float) -> Unit)?,
    backdropRevision: Int,
    modifier: Modifier = Modifier,
    pagerScrollPosition: Float? = null,
    onTabSelected: (Int) -> Unit,
    onTabLongPressed: (Int) -> Unit = {}
) {
    if (tabs.isEmpty()) return

    val density = LocalDensity.current
    val context = LocalContext.current
    val hostView = LocalView.current
    val recordDensity: Density = density
    val recordLayoutDirection: LayoutDirection = LocalLayoutDirection.current
    val haptic = LocalHapticFeedback.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    val prefsRevision = LiquidGlassPreferences.revision
    val baseStyle = remember(isDark) { LiquidGlassDefaults.dockBar(isDark) }
    val effectiveStyle = remember(isDark, prefsRevision) {
        val rimScale = LiquidGlassPreferences.effectiveSpecularStrength().coerceAtLeast(0.1f)
        val alphaTarget = if (LiquidGlassPreferences.enabled) {
            LiquidGlassPreferences.computeCrystalTintAlpha(isDark)
        } else {
            if (isDark) 0.88f else 0.95f
        }
        val gyroLightAngle = if (LiquidGlassPreferences.enabled && LiquidGlassPreferences.gyroSpecularEnabled) {
            LiquidGlassGyroController.liveLightAngleDeg
        } else {
            baseStyle.lightAngleDeg
        }
        baseStyle.copy(
            glassColor = baseStyle.glassColor.copy(alpha = alphaTarget),
            refractiveIndex = 1.38f,
            chromaticAberration = if (isDark) 0.44f else 0.38f,
            lightAngleDeg = gyroLightAngle,
            lightIntensity = baseStyle.lightIntensity * rimScale,
            fresnelStrength = baseStyle.fresnelStrength * rimScale
        )
    }
    val dockBlurPx = remember(prefsRevision, recordDensity.density) {
        LiquidGlassPreferences.dockBlurRadiusDp() * recordDensity.density
    }

    val dockHeightPx = with(density) { LiquidGlassDefaults.DockHeight.toPx() }
    val trackPaddingPx = with(density) { LiquidGlassDefaults.DockTrackPadding.toPx() }
    val verticalBreathingPx = with(density) { 16.dp.toPx() }
    val lensExpandXPx = with(density) { LiquidGlassDefaults.LensHorizontalExpand.toPx() }
    val lensOverhangYPx = with(density) { LiquidGlassDefaults.LensVerticalOverhang.toPx() }
    val outerShadowOffsetYPx = with(density) { LiquidGlassDefaults.OuterShadowOffsetY.toPx() }
    val outerShadowBlurPx = with(density) { LiquidGlassDefaults.OuterShadowBlur.toPx() }
    val innerShadowInsetPx = with(density) { LiquidGlassDefaults.InnerShadowInset.toPx() }

    val backdropLayer: GraphicsLayer = rememberGraphicsLayer()
    val dockCompositeLayer: GraphicsLayer = rememberGraphicsLayer()
    val dockGlassLayer: GraphicsLayer = rememberGraphicsLayer()
    val lensBackdropLayer: GraphicsLayer = rememberGraphicsLayer()
    val lensCompositeLayer: GraphicsLayer = rememberGraphicsLayer()
    val scratch = remember { DockRenderScratch() }

    var dockWidthPx by remember { mutableFloatStateOf(0f) }
    var totalHeightPx by remember { mutableFloatStateOf(dockHeightPx + verticalBreathingPx * 2f) }
    var isPressed by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var isTapTraveling by remember { mutableStateOf(false) }
    var tapTravelToken by remember { mutableIntStateOf(0) }
    var isFlinging by remember { mutableStateOf(false) }
    var flingSettlingTargetTab by remember { mutableStateOf<Int?>(null) }
    var flingSettlingUntilMs by remember { mutableLongStateOf(0L) }
    var activeFlingJob by remember { mutableStateOf<Job?>(null) }
    var lastHapticTabIndex by remember { mutableIntStateOf(selectedIndex) }
    var initialized by remember { mutableStateOf(false) }

    val wallImpactSquash = remember { Animatable(0f) }
    val dockRecoilX = remember { Animatable(0f) }
    var wallRippleWall by remember { mutableIntStateOf(0) }
    var wallRippleStartMs by remember { mutableLongStateOf(0L) }
    var wallRippleProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(wallRippleStartMs) {
        if (wallRippleStartMs <= 0L) return@LaunchedEffect
        val durationMs = 520L
        while (true) {
            var finished = false
            withFrameNanos {
                val elapsed = android.os.SystemClock.uptimeMillis() - wallRippleStartMs
                if (elapsed >= durationMs) {
                    wallRippleProgress = 0f
                    wallRippleStartMs = 0L
                    finished = true
                } else {
                    wallRippleProgress = LiquidGlassPaintHelper.computeRippleProgress(elapsed, durationMs)
                }
            }
            if (finished) break
        }
    }

    val safeSelectedIndex = selectedIndex.coerceIn(0, tabs.lastIndex)
    val trackWidthPx = (dockWidthPx - trackPaddingPx * 2f).coerceAtLeast(1f)
    val tabWidthPx = (trackWidthPx / tabs.size.toFloat()).coerceAtLeast(1f)

    val jellyPhysics = rememberLiquidGlassJellyPhysics(0f)

    LaunchedEffect(dockWidthPx, tabs.size) {
        if (dockWidthPx > 0f && !initialized) {
            jellyPhysics.snapTo(scope, safeSelectedIndex * tabWidthPx)
            initialized = true
        }
    }

    LaunchedEffect(safeSelectedIndex, tabWidthPx, isDragging, isFlinging) {
        if (!initialized || isDragging || isFlinging || dockWidthPx <= 0f) return@LaunchedEffect
        val target = safeSelectedIndex * tabWidthPx
        val dist = abs(target - jellyPhysics.leadingOffset)
        if (dist > 2f) {
            val token = ++tapTravelToken
            isTapTraveling = true
            jellyPhysics.animateToTab(scope, target)
            delay(360L)
            if (tapTravelToken == token) {
                isTapTraveling = false
            }
        } else {
            jellyPhysics.animateToTab(scope, target)
        }
    }

    LaunchedEffect(pagerScrollPosition, tabWidthPx, isDragging, isTapTraveling, isFlinging) {
        if (pagerScrollPosition != null && initialized && !isDragging && !isTapTraveling && !isFlinging && dockWidthPx > 0f) {
            val clamped = pagerScrollPosition.coerceIn(0f, tabs.lastIndex.toFloat())
            val settleTarget = flingSettlingTargetTab
            if (settleTarget != null) {
                if (android.os.SystemClock.uptimeMillis() < flingSettlingUntilMs && abs(clamped - settleTarget) > 0.15f) {
                    return@LaunchedEffect
                }
                flingSettlingTargetTab = null
            }
            jellyPhysics.animateToTab(scope, clamped * tabWidthPx)
        }
    }

    val isInteracting = isPressed || isDragging || isTapTraveling || isFlinging
    val lift by animateFloatAsState(
        targetValue = if (isInteracting) 1f else 0f,
        animationSpec = if (isInteracting) {
            spring(dampingRatio = 0.72f, stiffness = 460f)
        } else {
            tween(durationMillis = 220)
        },
        label = "lensLift"
    )
    val barScale by animateFloatAsState(
        targetValue = if (isPressed || isDragging) LiquidGlassDefaults.DockPressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "dockScale"
    )

    val unselectedPainters = tabs.map { rememberVectorPainter(it.unselectedIcon) }
    val selectedPainters = tabs.map { rememberVectorPainter(it.selectedIcon) }
    val avatarBitmaps: List<ImageBitmap?> = remember(tabs) {
        tabs.map { tab -> tab.avatarBitmap?.let { runCatching { it.asImageBitmap() }.getOrNull() } }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .padding(horizontal = 16.dp)
            .height(LiquidGlassDefaults.DockHeight + 32.dp)
            .graphicsLayer {
                clip = false
                scaleX = barScale
                scaleY = barScale
                translationX = dockRecoilX.value
            }
            .onSizeChanged { size ->
                dockWidthPx = size.width.toFloat()
                totalHeightPx = size.height.toFloat()
            }
            .pointerInput(tabs.size, tabWidthPx, trackPaddingPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downInDockY = down.position.y >= verticalBreathingPx - 12f &&
                        down.position.y <= verticalBreathingPx + dockHeightPx + 12f
                    if (!downInDockY || dockWidthPx <= 0f) {
                        return@awaitEachGesture
                    }

                    activeFlingJob?.cancel()
                    activeFlingJob = null
                    isFlinging = false

                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    down.consume()
                    isPressed = true
                    var dragged = false
                    val initialTab = ((down.position.x - trackPaddingPx) / tabWidthPx)
                        .toInt()
                        .coerceIn(0, tabs.lastIndex)
                    lastHapticTabIndex = initialTab
                    var lastEdgeHitSide = when (initialTab) {
                        0 -> -1
                        tabs.lastIndex -> 1
                        else -> 0
                    }
                    var overdragHitSide = 0
                    var lastWallHapticMs = 0L

                    fun triggerWallImpact(wall: Int, impactNorm: Float) {
                        val now = android.os.SystemClock.uptimeMillis()
                        if (now - lastWallHapticMs >= 75L) {
                            lastWallHapticMs = now
                            LiquidGlassHaptics.performDockWallImpact(context, hostView, impactNorm)
                        }
                        wallRippleWall = wall
                        wallRippleStartMs = now
                        scope.launch {
                            wallImpactSquash.snapTo(impactNorm.coerceIn(0.45f, 1f))
                            wallImpactSquash.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 520f))
                        }
                        scope.launch {
                            dockRecoilX.snapTo(wall * 4.5f * recordDensity.density * impactNorm.coerceIn(0.45f, 1f))
                            dockRecoilX.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 480f))
                        }
                    }

                    val pointerId = down.id
                    var totalDx = 0f
                    var lastX = down.position.x
                    var longPressTriggered = false
                    val longPressSlop = viewConfig.touchSlop * 0.6f
                    val longPressJob = scope.launch {
                        delay(500L)
                        if (!dragged && isPressed && totalDx < longPressSlop) {
                            longPressTriggered = true
                            isPressed = false
                            isDragging = false
                            LiquidGlassHaptics.performDockLongPress(context, hostView)
                            onTabLongPressed(initialTab)
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            change.consume()
                            longPressJob.cancel()
                            break
                        }
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        if (longPressTriggered) {
                            change.consume()
                            continue
                        }
                        val dx = change.positionChange().x
                        totalDx += abs(dx)
                        lastX = change.position.x

                        if (totalDx > longPressSlop) {
                            longPressJob.cancel()
                        }

                        if (!dragged && totalDx > viewConfig.touchSlop) {
                            dragged = true
                            isDragging = true
                        }

                        if (dragged) {
                            change.consume()
                            val minOffset = 0f
                            val maxOffset = (tabs.size - 1) * tabWidthPx
                            val rawOffset = (lastX - trackPaddingPx) - tabWidthPx * 0.5f
                            jellyPhysics.dragTo(scope, rawOffset, minOffset, maxOffset, tabWidthPx)

                            val touchWallMarginPx = 2f * recordDensity.density
                            val overdragThreshPx = 6f * recordDensity.density
                            val releaseInteriorPx = (tabWidthPx * 0.22f).coerceAtLeast(10f * recordDensity.density)
                            if ((rawOffset <= minOffset + touchWallMarginPx && lastEdgeHitSide != -1)
                                || (rawOffset < minOffset - overdragThreshPx && overdragHitSide != -1)
                            ) {
                                lastEdgeHitSide = -1
                                if (rawOffset < minOffset - overdragThreshPx) overdragHitSide = -1
                                triggerWallImpact(-1, 0.85f)
                            } else if ((rawOffset >= maxOffset - touchWallMarginPx && lastEdgeHitSide != 1)
                                || (rawOffset > maxOffset + overdragThreshPx && overdragHitSide != 1)
                            ) {
                                lastEdgeHitSide = 1
                                if (rawOffset > maxOffset + overdragThreshPx) overdragHitSide = 1
                                triggerWallImpact(1, 0.85f)
                            } else {
                                if (rawOffset > minOffset + releaseInteriorPx && rawOffset < maxOffset - releaseInteriorPx) {
                                    lastEdgeHitSide = 0
                                }
                                if (rawOffset >= minOffset && rawOffset <= maxOffset) {
                                    overdragHitSide = 0
                                }
                            }

                            val hoveredTab = ((lastX - trackPaddingPx) / tabWidthPx)
                                .toInt()
                                .coerceIn(0, tabs.lastIndex)
                            if (hoveredTab != lastHapticTabIndex) {
                                lastHapticTabIndex = hoveredTab
                                LiquidGlassHaptics.performDockTabTick(context, hostView)
                            }
                        }
                    }

                    longPressJob.cancel()
                    if (longPressTriggered) {
                        isDragging = false
                        isPressed = false
                        return@awaitEachGesture
                    }

                    val minOffset = 0f
                    val maxOffset = (tabs.size - 1) * tabWidthPx
                    val vx = velocityTracker.calculateVelocity().x.coerceIn(
                        -LiquidGlassFlingMath.MAX_FLING_VELOCITY_PX_PER_SEC,
                        LiquidGlassFlingMath.MAX_FLING_VELOCITY_PX_PER_SEC
                    )
                    val minFlingVel = LiquidGlassFlingMath.FLING_MIN_VELOCITY_DP_PER_SEC * recordDensity.density

                    if (dragged && LiquidGlassPreferences.dockPhysicsBounce && tabs.size > 1 && abs(vx) >= minFlingVel) {
                        isDragging = false
                        isPressed = false
                        isFlinging = true
                        activeFlingJob = scope.launch {
                            var pos = jellyPhysics.leadingOffset.coerceIn(minOffset, maxOffset)
                            var vel = vx
                            var prevFrameNanos = 0L
                            var elapsedTotal = 0f
                            while (true) {
                                var keepGoing = true
                                withFrameNanos { frameNanos ->
                                    val dt = if (prevFrameNanos == 0L) {
                                        1f / 120f
                                    } else {
                                        ((frameNanos - prevFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
                                    }
                                    prevFrameNanos = frameNanos
                                    elapsedTotal += dt

                                    val step = LiquidGlassFlingMath.stepFling(pos, vel, dt, minOffset, maxOffset)
                                    pos = step.position
                                    vel = step.velocity
                                    jellyPhysics.setFlingPosition(scope, pos, vel)

                                    if (step.bouncedWall != 0) {
                                        val impactNorm = (step.impactSpeed / (950f * recordDensity.density)).coerceIn(0.55f, 1f)
                                        triggerWallImpact(step.bouncedWall, impactNorm)
                                    }

                                    val hoveredTab = (pos / tabWidthPx).roundToInt().coerceIn(0, tabs.lastIndex)
                                    if (hoveredTab != lastHapticTabIndex) {
                                        lastHapticTabIndex = hoveredTab
                                        LiquidGlassHaptics.performDockTabTick(context, hostView)
                                    }

                                    if (abs(vel) < LiquidGlassFlingMath.FLING_STOP_VELOCITY_PX_PER_SEC || elapsedTotal >= 2.6f) {
                                        keepGoing = false
                                    }
                                }
                                if (!keepGoing) break
                            }

                            val stoppedTab = (pos / tabWidthPx).roundToInt().coerceIn(0, tabs.lastIndex)
                            flingSettlingTargetTab = stoppedTab
                            flingSettlingUntilMs = android.os.SystemClock.uptimeMillis() + 450L
                            jellyPhysics.animateToTab(scope, stoppedTab * tabWidthPx)
                            LiquidGlassHaptics.performDockTabTick(context, hostView)
                            onTabSelected(stoppedTab)
                            delay(180L)
                            isFlinging = false
                            activeFlingJob = null
                        }
                        return@awaitEachGesture
                    }

                    val finalTab = if (dragged) {
                        ((lastX - trackPaddingPx) / tabWidthPx).toInt().coerceIn(0, tabs.lastIndex)
                    } else {
                        initialTab
                    }

                    isDragging = false
                    isPressed = false

                    val targetOffset = finalTab * tabWidthPx
                    if (finalTab != safeSelectedIndex) {
                        val token = ++tapTravelToken
                        isTapTraveling = true
                        LiquidGlassHaptics.performDockTabTick(context, hostView)
                        onTabSelected(finalTab)
                        jellyPhysics.animateToTab(scope, targetOffset)
                        scope.launch {
                            delay(360L)
                            if (tapTravelToken == token) {
                                isTapTraveling = false
                            }
                        }
                    } else if (!dragged) {
                        onTabSelected(finalTab)
                        jellyPhysics.animateToTab(scope, targetOffset)
                    } else {
                        jellyPhysics.animateToTab(scope, targetOffset)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(LiquidGlassDefaults.DockHeight + 32.dp)
                .graphicsLayer { clip = false }
        ) {
            // Read backdropRevision to trigger live redraw when underlying Telegram content changes
            @Suppress("UNUSED_VARIABLE")
            val rev = backdropRevision

            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas

            val dockTop = verticalBreathingPx
            val dockBottom = dockTop + dockHeightPx
            val dockRect = Rect(0f, dockTop, w, dockBottom)
            val dockRadius = dockHeightPx * 0.5f

            val dockPath = scratch.dockPath
            dockPath.rewind()
            dockPath.addRoundRect(RoundRect(dockRect, CornerRadius(dockRadius, dockRadius)))

            // Compute active lens geometry with jelly squash-and-stretch + wall impact compression + clamped horizontal expansion
            val jellyMult = LiquidGlassPreferences.effectiveJellyStrength()
            val jelly = jellyPhysics.squashStretch(tabWidthPx, jellyMult)
            val wallFactor = (0.18f * jellyMult).coerceIn(0f, 0.30f)
            val squash = wallImpactSquash.value
            val (baseLeft, baseRight) = jellyPhysics.visualBounds(tabWidthPx)
            val rawLensLeft = trackPaddingPx + baseLeft
            val rawLensRight = trackPaddingPx + baseRight
            val baseCenterX = (rawLensLeft + rawLensRight) * 0.5f
            val baseHalfW = ((rawLensRight - rawLensLeft) * 0.5f) * jelly.scaleX * (1f - wallFactor * squash)

            // Horizontal expansion ±12dp * lift, strictly clamped by roomLeft / roomRight inside dock
            val roomLeft = (baseCenterX - baseHalfW - trackPaddingPx).coerceAtLeast(0f)
            val roomRight = ((w - trackPaddingPx) - (baseCenterX + baseHalfW)).coerceAtLeast(0f)
            val desiredExpandX = lensExpandXPx * lift
            val actualExpandLeft = min(desiredExpandX, roomLeft)
            val actualExpandRight = min(desiredExpandX, roomRight)

            val lensLeft = (baseCenterX - baseHalfW - actualExpandLeft).coerceAtLeast(trackPaddingPx * 0.5f)
            val lensRight = (baseCenterX + baseHalfW + actualExpandRight).coerceAtMost(w - trackPaddingPx * 0.5f)

            val basePillTop = dockTop + trackPaddingPx
            val basePillBottom = dockBottom - trackPaddingPx
            val basePillCenterY = (basePillTop + basePillBottom) * 0.5f
            val basePillHalfH = ((basePillBottom - basePillTop) * 0.5f) * jelly.scaleY * (1f + wallFactor * squash)
            val lensTop = basePillCenterY - basePillHalfH - lensOverhangYPx * lift
            val lensBottom = basePillCenterY + basePillHalfH + lensOverhangYPx * lift
            val lensRect = Rect(lensLeft, lensTop, lensRight.coerceAtLeast(lensLeft + 4f), lensBottom.coerceAtLeast(lensTop + 4f))
            val lensRadius = min(lensRect.width, lensRect.height) * 0.5f

            val lensPath = scratch.lensPath
            lensPath.rewind()
            lensPath.addRoundRect(RoundRect(lensRect, CornerRadius(lensRadius, lensRadius)))

            val restingRect = Rect(
                left = (trackPaddingPx + baseLeft).coerceAtLeast(trackPaddingPx),
                top = basePillTop,
                right = (trackPaddingPx + baseRight).coerceAtMost(w - trackPaddingPx),
                bottom = basePillBottom
            )
            val restingRadius = restingRect.height * 0.5f
            val restingPillOpacity = (1f - lift / LiquidGlassDefaults.RestingPillFadeThreshold).coerceIn(0f, 1f) * 0.42f

            val activeLensRect = if (lift > 0.005f) lensRect else restingRect
            val activeLensRadius = activeLensRect.height * 0.5f
            val activeLensPath = scratch.activeLensPath
            activeLensPath.rewind()
            activeLensPath.addRoundRect(RoundRect(activeLensRect, CornerRadius(activeLensRadius, activeLensRadius)))

            val intSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))

            // Record live backdrop content behind the dock into backdropLayer using explicit 4-arg GraphicsLayer.record
            // (avoids Compose 1.8.1 LayoutNodeDrawScope.record infinite getDensity() recursion).
            val isHwCanvas = drawContext.canvas.nativeCanvas.isHardwareAccelerated
            var hasLiveBackdrop = false
            if (isHwCanvas && backdropDrawCallback != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                hasLiveBackdrop = runCatching {
                    backdropLayer.record(
                        density = recordDensity,
                        layoutDirection = recordLayoutDirection,
                        size = intSize
                    ) {
                        backdropDrawCallback.invoke(
                            drawContext.canvas.nativeCanvas,
                            intSize.width,
                            intSize.height,
                            0f,
                            dockTop
                        )
                    }
                }.isSuccess
            }

            // Pre-record dockGlassLayer outside drawBaseDockLayers to avoid nested GraphicsLayer.record calls
            var hasDockGlassLayer = false
            if (LiquidGlassPreferences.enabled && isHwCanvas && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && hasLiveBackdrop) {
                val glassEffect = LiquidGlassShaders.createLightweightGlassEffect(
                    widthPx = dockRect.width,
                    heightPx = dockRect.height,
                    originX = dockRect.left,
                    originY = dockRect.top,
                    dpr = recordDensity.density,
                    cornerRadiusPx = dockRadius,
                    style = effectiveStyle,
                    blurRadiusPx = dockBlurPx
                )
                if (glassEffect != null) {
                    hasDockGlassLayer = runCatching {
                        dockGlassLayer.renderEffect = glassEffect.asComposeRenderEffect()
                        dockGlassLayer.record(
                            density = recordDensity,
                            layoutDirection = recordLayoutDirection,
                            size = intSize
                        ) {
                            drawLayer(backdropLayer)
                        }
                    }.isSuccess
                }
            }

            // Helper lambda to render Layers 1 + 1.5 + 2
            val drawBaseDockLayers: DrawScope.() -> Unit = {
                // === LAYER 1: Dock capsule background (LIGHTWEIGHT_GLASS_AGSL + configurable blur on API 33+ HW canvas, fallback below) ===
                drawDockCapsuleShadow(dockRect, dockRadius, isDark, scratch)
                if (hasDockGlassLayer) {
                    runCatching {
                        clipPath(dockPath) {
                            drawLayer(dockGlassLayer)
                        }
                    }.onFailure {
                        drawDockCapsuleFallback(dockRect, dockRadius, isDark, effectiveStyle)
                    }
                } else {
                    drawDockCapsuleFallback(dockRect, dockRadius, isDark, effectiveStyle)
                }
                // Crisp subtle outer rim hairline
                val rimMult = LiquidGlassPreferences.effectiveSpecularStrength().coerceIn(0f, 1.35f)
                if (rimMult > 0.05f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            if (isDark) {
                                listOf(
                                    Color.White.copy(alpha = (0.28f * rimMult).coerceAtMost(0.75f)),
                                    Color.White.copy(alpha = (0.06f * rimMult).coerceAtMost(0.25f)),
                                    Color.White.copy(alpha = (0.14f * rimMult).coerceAtMost(0.45f))
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = (0.90f * rimMult).coerceAtMost(1f)),
                                    Color.Black.copy(alpha = 0.06f),
                                    Color.White.copy(alpha = (0.55f * rimMult).coerceAtMost(0.95f))
                                )
                            }
                        ),
                        topLeft = dockRect.topLeft,
                        size = dockRect.size,
                        cornerRadius = CornerRadius(dockRadius, dockRadius),
                        style = Stroke(width = 0.85.dp.toPx())
                    )
                }

                // === LAYER 1.5: Soft resting depth pill under active Liquid Glass lens ===
                if (restingPillOpacity > 0.005f) {
                    drawRestingSelectionPill(
                        rect = restingRect,
                        cornerRadiusPx = restingRadius,
                        isDark = isDark,
                        opacity = restingPillOpacity
                    )
                }

                // === LAYER 2: Dual-layer icons (2A unselected outside lens, 2B selected inside lens ×1.16) ===
                // Layer 2A: Unselected outline icons & labels clipped outside activeLensPath (ClipOp.Difference)
                clipPath(activeLensPath, clipOp = ClipOp.Difference) {
                    drawDockTabs(
                        tabs = tabs,
                        painters = unselectedPainters,
                        avatarBitmaps = avatarBitmaps,
                        trackPaddingPx = trackPaddingPx,
                        tabWidthPx = tabWidthPx,
                        dockTop = dockTop,
                        dockHeightPx = dockHeightPx,
                        tintColor = if (isDark) Color(0xFFB8C4D4) else Color(0xFF4F5D6E),
                        scaleFactor = 1f,
                        textMeasurer = textMeasurer,
                        isSelectedPass = false,
                        accentColor = accentColor,
                        isDark = isDark,
                        scratch = scratch
                    )
                }

                // Layer 2B: Selected filled/accent icons & labels clipped inside activeLensPath, magnified up to 1.16×
                val selectedIconScale = 1f + (LiquidGlassDefaults.SelectedIconMaxScale - 1f) * lift
                clipPath(activeLensPath) {
                    drawDockTabs(
                        tabs = tabs,
                        painters = selectedPainters,
                        avatarBitmaps = avatarBitmaps,
                        trackPaddingPx = trackPaddingPx,
                        tabWidthPx = tabWidthPx,
                        dockTop = dockTop,
                        dockHeightPx = dockHeightPx,
                        tintColor = if (isDark) Color.White else accentColor,
                        scaleFactor = selectedIconScale,
                        textMeasurer = textMeasurer,
                        isSelectedPass = true,
                        accentColor = accentColor,
                        isDark = isDark,
                        scratch = scratch
                    )
                }
            }

            // Always render active Liquid Glass lens with strong magnifying-lens refraction at rest and lifted on interaction
            val lensVisibility = (0.86f + 0.14f * lift).coerceIn(0f, 1f)
            val lensInteraction = (0.70f + 0.30f * lift).coerceIn(0f, 1f)
            val restingShadowOffset = 2.5.dp.toPx()
            val outerShadowStrength = 0.48f + 0.52f * lift
            val innerShadowStrength = 0.45f + 0.55f * lift

            if (isHwCanvas) {
                val compositeRecorded = runCatching {
                    dockCompositeLayer.record(
                        density = recordDensity,
                        layoutDirection = recordLayoutDirection,
                        size = intSize
                    ) {
                        drawBaseDockLayers()
                    }
                }.isSuccess
                if (compositeRecorded) {
                    drawLayer(dockCompositeLayer)

                    // === LAYER 4 (Outer shadow part — strictly outside lens using EVEN_ODD) ===
                    drawLensOuterShadow(
                        lensRect = activeLensRect,
                        lensRadius = activeLensRadius,
                        offsetYPx = restingShadowOffset + (outerShadowOffsetYPx - restingShadowOffset) * lift,
                        blurPx = outerShadowBlurPx,
                        lift = outerShadowStrength,
                        isDark = isDark,
                        canvasWidth = w,
                        canvasHeight = h,
                        scratch = scratch
                    )

                    // === LAYER 3: Crystal-clear refractive lens ABOVE icons (active at rest & lifted) ===
                    if (LiquidGlassPreferences.enabled) {
                        drawLiquidGlassLiftedLensOverlay(
                            lensRect = activeLensRect,
                            lensRadius = activeLensRadius,
                            lensPath = activeLensPath,
                            backdropLayer = if (hasLiveBackdrop) backdropLayer else null,
                            dockCompositeLayer = dockCompositeLayer,
                            lensBackdropLayer = lensBackdropLayer,
                            lensCompositeLayer = lensCompositeLayer,
                            intSize = intSize,
                            dpr = recordDensity.density,
                            style = effectiveStyle,
                            isDark = isDark,
                            lift = lensVisibility,
                            interactionIntensity = lensInteraction,
                            dockRect = dockRect,
                            recordDensity = recordDensity,
                            recordLayoutDirection = recordLayoutDirection,
                            scratch = scratch
                        )
                    }

                    // === LAYER 4 (Upper inner shadow — deflated inward by 1.25dp) ===
                    drawLensInnerShadow(
                        lensRect = activeLensRect,
                        lensRadius = activeLensRadius,
                        insetPx = innerShadowInsetPx,
                        lift = innerShadowStrength,
                        isDark = isDark,
                        scratch = scratch
                    )
                } else {
                    drawBaseDockLayers()
                    if (LiquidGlassPreferences.enabled) {
                        drawLiquidGlassLiftedLensOverlay(
                            lensRect = activeLensRect,
                            lensRadius = activeLensRadius,
                            lensPath = activeLensPath,
                            backdropLayer = null,
                            dockCompositeLayer = dockCompositeLayer,
                            lensBackdropLayer = lensBackdropLayer,
                            lensCompositeLayer = lensCompositeLayer,
                            intSize = intSize,
                            dpr = recordDensity.density,
                            style = effectiveStyle,
                            isDark = isDark,
                            lift = lensVisibility,
                            interactionIntensity = lensInteraction,
                            dockRect = dockRect,
                            recordDensity = recordDensity,
                            recordLayoutDirection = recordLayoutDirection,
                            scratch = scratch
                        )
                    }
                }
            } else {
                drawBaseDockLayers()
                if (LiquidGlassPreferences.enabled) {
                    drawLiquidGlassLiftedLensOverlay(
                        lensRect = activeLensRect,
                        lensRadius = activeLensRadius,
                        lensPath = activeLensPath,
                        backdropLayer = null,
                        dockCompositeLayer = dockCompositeLayer,
                        lensBackdropLayer = lensBackdropLayer,
                        lensCompositeLayer = lensCompositeLayer,
                        intSize = intSize,
                        dpr = recordDensity.density,
                        style = effectiveStyle,
                        isDark = isDark,
                        lift = lensVisibility,
                        interactionIntensity = lensInteraction,
                        dockRect = dockRect,
                        recordDensity = recordDensity,
                        recordLayoutDirection = recordLayoutDirection,
                        scratch = scratch
                    )
                }
            }

            // Elastic wall-impact water ripple splash inside the dock capsule
            if (wallRippleProgress > 0f && LiquidGlassPreferences.effectiveWaterIntensity() > 0.01f) {
                val impactX = if (wallRippleWall < 0) {
                    dockRect.left + trackPaddingPx
                } else {
                    dockRect.right - trackPaddingPx
                }
                val impactY = (dockTop + dockBottom) * 0.5f
                clipPath(dockPath) {
                    LiquidGlassPaintHelper.drawWaterTouchRipple(
                        drawContext.canvas.nativeCanvas,
                        impactX,
                        impactY,
                        dockHeightPx * 1.15f,
                        wallRippleProgress,
                        accentColor.toArgb(),
                        isDark,
                        0.95f
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawDockCapsuleShadow(
    rect: Rect,
    radiusPx: Float,
    isDark: Boolean,
    scratch: DockRenderScratch
) {
    val paint = scratch.dockShadowPaint(12.dp.toPx())
    paint.color = Color.Black.copy(alpha = if (isDark) 0.42f else 0.16f).toArgb()
    val shiftY = 5.dp.toPx()
    scratch.shadowAndroidRect.set(rect.left, rect.top + shiftY, rect.right, rect.bottom + shiftY)
    drawContext.canvas.nativeCanvas.drawRoundRect(
        scratch.shadowAndroidRect,
        radiusPx,
        radiusPx,
        paint
    )
}

private fun DrawScope.drawDockCapsuleFallback(
    rect: Rect,
    radiusPx: Float,
    isDark: Boolean,
    style: LiquidGlassStyle
) {
    val gradient = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color(0xB8212D3C), Color(0x9E141B26), Color(0xAE0E141D))
        } else {
            listOf(Color(0xE0FFFFFF), style.glassColor.copy(alpha = 0.78f), Color(0xCCE6EBF2))
        },
        startY = rect.top,
        endY = rect.bottom
    )
    drawRoundRect(
        brush = gradient,
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = CornerRadius(radiusPx, radiusPx)
    )
}

/**
 * Layer 1.5 — Resting selection pill indicator.
 * - Dark mode: BlendMode.Plus 13% white + soft top white gradient.
 * - Light mode: BlendMode.ColorBurn #D2D2D2 (85%) + 7% black SrcOver.
 */
private fun DrawScope.drawRestingSelectionPill(
    rect: Rect,
    cornerRadiusPx: Float,
    isDark: Boolean,
    opacity: Float
) {
    val cr = CornerRadius(cornerRadiusPx, cornerRadiusPx)
    if (isDark) {
        drawRoundRect(
            color = Color.White.copy(alpha = 0.13f * opacity),
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = cr,
            blendMode = BlendMode.Plus
        )
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.16f * opacity),
                    Color.White.copy(alpha = 0.02f * opacity),
                    Color.Transparent
                ),
                startY = rect.top,
                endY = rect.bottom
            ),
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = cr
        )
    } else {
        drawRoundRect(
            color = Color(0xFFD2D2D2).copy(alpha = 0.85f * opacity),
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = cr,
            blendMode = BlendMode.ColorBurn
        )
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.07f * opacity),
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = cr,
            blendMode = BlendMode.SrcOver
        )
    }
}

private fun DrawScope.drawDockTabs(
    tabs: List<DockTabItem>,
    painters: List<androidx.compose.ui.graphics.painter.Painter>,
    avatarBitmaps: List<ImageBitmap?>,
    trackPaddingPx: Float,
    tabWidthPx: Float,
    dockTop: Float,
    dockHeightPx: Float,
    tintColor: Color,
    scaleFactor: Float,
    textMeasurer: TextMeasurer,
    isSelectedPass: Boolean,
    accentColor: Color,
    isDark: Boolean,
    scratch: DockRenderScratch
) {
    val iconSizePx = 22.dp.toPx()
    val badgeHeightPx = 15.dp.toPx()
    val badgeMinPadPx = 4.dp.toPx()

    tabs.forEachIndexed { index, tab ->
        val cx = trackPaddingPx + tabWidthPx * index + tabWidthPx * 0.5f
        val cy = dockTop + dockHeightPx * 0.5f

        withTransform({
            scale(scaleFactor, scaleFactor, pivot = Offset(cx, cy))
        }) {
            val iconTop = dockTop + 10.dp.toPx()
            val avatar = avatarBitmaps.getOrNull(index)
            if (avatar != null) {
                val avatarSize = 23.dp.toPx()
                val avatarRect = Rect(
                    cx - avatarSize * 0.5f,
                    iconTop - 0.5.dp.toPx(),
                    cx + avatarSize * 0.5f,
                    iconTop - 0.5.dp.toPx() + avatarSize
                )
                val avatarPath = scratch.avatarClipPath
                avatarPath.rewind()
                avatarPath.addOval(avatarRect)
                clipPath(avatarPath) {
                    drawImage(
                        image = avatar,
                        dstOffset = IntOffset(avatarRect.left.roundToInt(), avatarRect.top.roundToInt()),
                        dstSize = IntSize(avatarRect.width.roundToInt(), avatarRect.height.roundToInt())
                    )
                }
                if (isSelectedPass) {
                    drawCircle(
                        color = accentColor,
                        radius = avatarSize * 0.5f + 1.5.dp.toPx(),
                        center = avatarRect.center,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            } else {
                val painter = painters[index]
                withTransform({
                    translate(left = cx - iconSizePx * 0.5f, top = iconTop)
                }) {
                    with(painter) {
                        draw(
                            size = Size(iconSizePx, iconSizePx),
                            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tintColor)
                        )
                    }
                }
            }

            // Tab label
            val textStyle = TextStyle(
                color = tintColor,
                fontSize = 10.sp,
                fontWeight = if (isSelectedPass) FontWeight.SemiBold else FontWeight.Medium
            )
            val measured = textMeasurer.measure(
                text = tab.label,
                style = textStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            val textX = cx - measured.size.width * 0.5f
            val textY = dockTop + 36.dp.toPx()
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(textX, textY)
            )

            // Unread / permission badge
            val badge = tab.badgeText
            if (!badge.isNullOrEmpty()) {
                val badgeTextResult = textMeasurer.measure(
                    text = badge,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                val bw = max(badgeHeightPx, badgeTextResult.size.width + badgeMinPadPx * 2f)
                val bx = cx + 6.dp.toPx()
                val by = iconTop - 3.dp.toPx()
                val badgeColor = if (tab.isBadgeAlert) Color(0xFFE53935) else if (isDark) Color(0xFF4BA2F5) else accentColor
                drawRoundRect(
                    color = badgeColor,
                    topLeft = Offset(bx, by),
                    size = Size(bw, badgeHeightPx),
                    cornerRadius = CornerRadius(badgeHeightPx * 0.5f, badgeHeightPx * 0.5f)
                )
                drawText(
                    textLayoutResult = badgeTextResult,
                    topLeft = Offset(
                        bx + (bw - badgeTextResult.size.width) * 0.5f,
                        by + (badgeHeightPx - badgeTextResult.size.height) * 0.5f
                    )
                )
            }
        }
    }
}

/**
 * Layer 3 — Crystal-clear lifted refractive lens (`LiquidGlassLiftedLensOverlay`).
 * Draws `backdropLayer` first (covering ±8dp vertical overhang outside the dock), then draws
 * `dockCompositeLayer` (1:1 aligned over the dock & magnified icons) through `INTERACTIVE_INDICATOR_AGSL`.
 */
private fun DrawScope.drawLiquidGlassLiftedLensOverlay(
    lensRect: Rect,
    lensRadius: Float,
    lensPath: Path,
    backdropLayer: GraphicsLayer?,
    dockCompositeLayer: GraphicsLayer,
    lensBackdropLayer: GraphicsLayer,
    lensCompositeLayer: GraphicsLayer,
    intSize: IntSize,
    dpr: Float,
    style: LiquidGlassStyle,
    isDark: Boolean,
    lift: Float,
    interactionIntensity: Float = lift,
    dockRect: Rect,
    recordDensity: Density,
    recordLayoutDirection: LayoutDirection,
    scratch: DockRenderScratch
) {
    if (drawContext.canvas.nativeCanvas.isHardwareAccelerated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val bgEffect = LiquidGlassShaders.createInteractiveIndicatorEffect(
            lensWidthPx = lensRect.width,
            lensHeightPx = lensRect.height,
            lensOriginX = lensRect.left,
            lensOriginY = lensRect.top,
            cornerRadiusPx = lensRadius,
            dpr = dpr,
            glassColor = Color.Transparent, // uGlassColor.a = 0.0
            lightAngleDeg = style.lightAngleDeg,
            lightIntensity = if (isDark) 0.95f else 0.85f,
            ambientStrength = if (isDark) 0.45f else 0.35f,
            saturation = style.saturation,
            chromaticAberration = style.chromaticAberration * 1.15f,
            glowIntensity = if (isDark) 0.65f else 0.42f,
            interactionIntensity = interactionIntensity,
            hasBackground = true,
            ambientRim = if (isDark) 0.92f else 0.78f,
            baseAlphaMultiplier = 1.0f,
            edgeAlphaMultiplier = 1.0f,
            rimThicknessDp = 1.4f,
            rimSmoothingDp = 1.6f,
            edgeAbsorption = style.edgeAbsorption,
            texMinX = 0f,
            texMinY = 0f,
            texMaxX = size.width,
            texMaxY = size.height,
            visibility = lift
        )

        val fgEffect = LiquidGlassShaders.createInteractiveIndicatorEffect(
            lensWidthPx = lensRect.width,
            lensHeightPx = lensRect.height,
            lensOriginX = lensRect.left,
            lensOriginY = lensRect.top,
            cornerRadiusPx = lensRadius,
            dpr = dpr,
            glassColor = Color.Transparent, // uGlassColor.a = 0.0
            lightAngleDeg = style.lightAngleDeg,
            lightIntensity = if (isDark) 1.05f else 0.92f,
            ambientStrength = if (isDark) 0.50f else 0.38f,
            saturation = style.saturation,
            chromaticAberration = style.chromaticAberration * 1.25f,
            glowIntensity = if (isDark) 0.70f else 0.48f,
            interactionIntensity = interactionIntensity,
            hasBackground = true,
            ambientRim = if (isDark) 1.0f else 0.84f,
            baseAlphaMultiplier = 1.0f,
            edgeAlphaMultiplier = 1.0f,
            rimThicknessDp = 1.3f,
            rimSmoothingDp = 1.5f,
            edgeAbsorption = style.edgeAbsorption,
            texMinX = dockRect.left,
            texMinY = dockRect.top,
            texMaxX = dockRect.right,
            texMaxY = dockRect.bottom,
            visibility = lift
        )

        if (bgEffect != null && fgEffect != null) {
            val drawn = runCatching {
                if (backdropLayer != null) {
                    lensBackdropLayer.renderEffect = bgEffect.asComposeRenderEffect()
                    lensBackdropLayer.record(
                        density = recordDensity,
                        layoutDirection = recordLayoutDirection,
                        size = intSize
                    ) {
                        drawLayer(backdropLayer)
                    }
                }
                lensCompositeLayer.renderEffect = fgEffect.asComposeRenderEffect()
                lensCompositeLayer.record(
                    density = recordDensity,
                    layoutDirection = recordLayoutDirection,
                    size = intSize
                ) {
                    drawLayer(dockCompositeLayer)
                }
                scratch.lensDockClipPath.rewind()
                scratch.lensDockClipPath.addRoundRect(RoundRect(dockRect, CornerRadius(dockRect.height * 0.5f)))
                clipPath(lensPath) {
                    // First pass: live backdrop (handles ±8dp vertical overhang outside the dock)
                    if (backdropLayer != null) {
                        drawLayer(lensBackdropLayer)
                    }

                    // Second pass: 1:1 dock composite layer refracted through the same lens geometry
                    clipPath(scratch.lensDockClipPath) {
                        drawLayer(lensCompositeLayer)
                    }
                }
            }.isSuccess
            if (drawn) {
                return
            }
        }
    }

    // Safe API 23-32 fallback: crisp optical lens sheen without blur/crash
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (isDark) 0.24f else 0.42f) * lift),
                Color.Transparent,
                Color.White.copy(alpha = (if (isDark) 0.12f else 0.22f) * lift)
            ),
            startY = lensRect.top,
            endY = lensRect.bottom
        ),
        topLeft = lensRect.topLeft,
        size = lensRect.size,
        cornerRadius = CornerRadius(lensRadius, lensRadius)
    )
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (isDark) 0.72f else 0.92f) * lift),
                Color.White.copy(alpha = 0.14f * lift),
                Color.White.copy(alpha = (if (isDark) 0.40f else 0.62f) * lift)
            ),
            startY = lensRect.top,
            endY = lensRect.bottom
        ),
        topLeft = lensRect.topLeft,
        size = lensRect.size,
        cornerRadius = CornerRadius(lensRadius, lensRadius),
        style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Layer 4A — Outer shadow (offsetY = 7dp, blur = 3dp * 1.5 = 4.5dp).
 * Clipped strictly OUTSIDE the lens using `Path.FillType.EVEN_ODD` so the glass interior stays clear.
 */
private fun DrawScope.drawLensOuterShadow(
    lensRect: Rect,
    lensRadius: Float,
    offsetYPx: Float,
    blurPx: Float,
    lift: Float,
    isDark: Boolean,
    canvasWidth: Float,
    canvasHeight: Float,
    scratch: DockRenderScratch
) {
    val nativeCanvas = drawContext.canvas.nativeCanvas
    val outerClip = scratch.outerShadowClip
    outerClip.rewind()
    outerClip.fillType = AndroidPath.FillType.EVEN_ODD
    outerClip.addRect(-40f, -40f, canvasWidth + 40f, canvasHeight + 60f, AndroidPath.Direction.CW)
    scratch.tmpAndroidRect.set(lensRect.left, lensRect.top, lensRect.right, lensRect.bottom)
    outerClip.addRoundRect(scratch.tmpAndroidRect, lensRadius, lensRadius, AndroidPath.Direction.CW)

    val shadowPaint = scratch.lensShadowPaint(blurPx.coerceAtLeast(1f))
    shadowPaint.color = Color.Black.copy(alpha = (if (isDark) 0.50f else 0.24f) * lift).toArgb()

    scratch.shadowAndroidRect.set(
        lensRect.left,
        lensRect.top + offsetYPx,
        lensRect.right,
        lensRect.bottom + offsetYPx
    )
    nativeCanvas.save()
    nativeCanvas.clipPath(outerClip)
    nativeCanvas.drawRoundRect(scratch.shadowAndroidRect, lensRadius, lensRadius, shadowPaint)
    nativeCanvas.restore()
}

/**
 * Layer 4B — Upper inner shadow deflated inward by 1.25dp so the outermost 0..1.25dp specular rim stays bright.
 */
private fun DrawScope.drawLensInnerShadow(
    lensRect: Rect,
    lensRadius: Float,
    insetPx: Float,
    lift: Float,
    isDark: Boolean,
    scratch: DockRenderScratch
) {
    val innerRect = lensRect.deflate(insetPx)
    if (innerRect.width <= 2f || innerRect.height <= 2f) return
    val innerRadius = (lensRadius - insetPx).coerceAtLeast(1f)
    val innerPath = scratch.innerShadowPath
    innerPath.rewind()
    innerPath.addRoundRect(RoundRect(innerRect, CornerRadius(innerRadius, innerRadius)))
    clipPath(innerPath) {
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = (if (isDark) 0.22f else 0.11f) * lift),
                    Color.Transparent
                ),
                startY = innerRect.top,
                endY = innerRect.top + innerRect.height * 0.34f
            ),
            topLeft = innerRect.topLeft,
            size = innerRect.size,
            cornerRadius = CornerRadius(innerRadius, innerRadius)
        )
        // Bright outer rim accent inside top edge
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = (if (isDark) 0.42f else 0.72f) * lift),
                    Color.Transparent
                ),
                startY = innerRect.top,
                endY = innerRect.top + innerRect.height * 0.45f
            ),
            topLeft = innerRect.topLeft,
            size = innerRect.size,
            cornerRadius = CornerRadius(innerRadius, innerRadius),
            style = Stroke(width = 0.75.dp.toPx())
        )
    }
}

private class DockRenderScratch {
    val dockPath = Path()
    val lensPath = Path()
    val activeLensPath = Path()
    val innerShadowPath = Path()
    val avatarClipPath = Path()
    val lensDockClipPath = Path()
    val outerShadowClip = AndroidPath()
    val tmpAndroidRect = AndroidRectF()
    val shadowAndroidRect = AndroidRectF()

    private val dockShadowPaintField = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    private var lastDockBlurPx = -1f

    private val lensShadowPaintField = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    private var lastLensBlurPx = -1f

    fun dockShadowPaint(blurPx: Float): AndroidPaint {
        if (abs(blurPx - lastDockBlurPx) > 0.25f) {
            dockShadowPaintField.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            lastDockBlurPx = blurPx
        }
        return dockShadowPaintField
    }

    fun lensShadowPaint(blurPx: Float): AndroidPaint {
        if (abs(blurPx - lastLensBlurPx) > 0.25f) {
            lensShadowPaintField.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            lastLensBlurPx = blurPx
        }
        return lensShadowPaintField
    }
}
