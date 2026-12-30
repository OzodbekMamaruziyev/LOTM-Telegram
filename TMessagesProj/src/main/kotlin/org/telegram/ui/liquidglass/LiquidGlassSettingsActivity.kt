package org.telegram.ui.liquidglass

import android.content.Context
import android.os.SystemClock
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import kotlin.math.PI
import kotlin.math.sin

/**
 * In-app iOS 26+ Liquid Glass customization screen.
 * Built strictly with Compose Foundation/UI/Animation (no material/material3 artifacts).
 */
class LiquidGlassSettingsActivity : BaseFragment() {

    override fun createView(context: Context): View {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(true)
        actionBar.setTitle("Liquid Glass")
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                if (id == -1) {
                    finishFragment()
                }
            }
        })

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                val isDark = Theme.isCurrentThemeDark()
                val accentArgb = Theme.getColor(Theme.key_chats_actionBackground)
                val accent = remember(accentArgb) {
                    val c = Color(accentArgb)
                    if (c.alpha < 0.2f) Color(0xFF39A0FF) else c
                }
                LiquidGlassSettingsScreen(
                    isDark = isDark,
                    accentColor = accent
                )
            }
        }
        fragmentView = composeView
        return composeView
    }
}

@Composable
private fun LiquidGlassSettingsScreen(
    isDark: Boolean,
    accentColor: Color
) {
    @Suppress("UNUSED_VARIABLE")
    val rev = LiquidGlassPreferences.revision

    val enabled = LiquidGlassPreferences.enabled
    val transparency = LiquidGlassPreferences.glassTransparency
    val blur = LiquidGlassPreferences.blurStrength
    val waterEnabled = LiquidGlassPreferences.waterEffectEnabled
    val waterIntensity = LiquidGlassPreferences.waterIntensity
    val rimStrength = LiquidGlassPreferences.specularRimStrength
    val dockPhysics = LiquidGlassPreferences.dockPhysicsBounce

    val bgBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                listOf(Color(0xFF0A101A), Color(0xFF101B2C), Color(0xFF0A111C))
            )
        } else {
            Brush.verticalGradient(
                listOf(Color(0xFFEEF3FA), Color(0xFFE4ECF7), Color(0xFFF3F6FB))
            )
        }
    }
    val textPrimary = if (isDark) Color(0xFFF2F6FC) else Color(0xFF142030)
    val textSecondary = if (isDark) Color(0xFF9EB0C7) else Color(0xFF56677D)

    val previewStyle = remember(rev, isDark) {
        val base = LiquidGlassDefaults.dockBar(isDark)
        val a = LiquidGlassPreferences.computeGlassAlpha(if (isDark) 0.56f else 0.88f)
        base.copy(
            glassColor = base.glassColor.copy(alpha = a),
            lightIntensity = base.lightIntensity * LiquidGlassPreferences.effectiveSpecularStrength().coerceAtLeast(0.15f),
            fresnelStrength = base.fresnelStrength * LiquidGlassPreferences.effectiveSpecularStrength().coerceAtLeast(0.15f)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Live Interactive Preview Card
        LiveLiquidGlassPreviewCard(
            isDark = isDark,
            accentColor = accentColor,
            enabled = enabled,
            transparency = transparency,
            blurStrength = blur,
            waterIntensity = LiquidGlassPreferences.effectiveWaterIntensity(),
            rimStrength = LiquidGlassPreferences.effectiveSpecularStrength()
        )

        // Master Toggle Card
        LiquidGlassPanel(
            isDark = isDark,
            cornerRadius = 22.dp,
            style = previewStyle,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = "Liquid Glass dizayn",
                        style = TextStyle(color = textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    )
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        text = "Ilovadagi barcha oyna, tugma va panellarda jonli shisha effekti",
                        style = TextStyle(color = textSecondary, fontSize = 12.5.sp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                LiquidGlassToggle(
                    checked = enabled,
                    accentColor = accentColor,
                    isDark = isDark,
                    onCheckedChange = { LiquidGlassPreferences.enabled = it }
                )
            }
        }

        // Transparency & Presets Card
        LiquidGlassPanel(
            isDark = isDark,
            cornerRadius = 22.dp,
            style = previewStyle,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingSliderHeader(
                    title = "Shisha shaffofligi",
                    valueText = "${(transparency * 100).toInt()}%",
                    textPrimary = textPrimary,
                    accentColor = accentColor
                )
                BasicText(
                    text = "0% — quyuq xira shisha, 100% — eng tiniq shaffof kristall",
                    style = TextStyle(color = textSecondary, fontSize = 12.sp)
                )
                LiquidGlassSlider(
                    value = transparency,
                    valueRange = 0f..1f,
                    accentColor = accentColor,
                    isDark = isDark,
                    enabled = enabled,
                    onValueChange = { LiquidGlassPreferences.glassTransparency = it }
                )

                // Quick Preset Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PresetChip(
                        label = "Tiniq 80%",
                        selected = kotlin.math.abs(transparency - 0.80f) < 0.04f,
                        isDark = isDark,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f),
                        onClick = { LiquidGlassPreferences.glassTransparency = 0.80f }
                    )
                    PresetChip(
                        label = "iOS 26 58%",
                        selected = kotlin.math.abs(transparency - 0.58f) < 0.04f,
                        isDark = isDark,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f),
                        onClick = { LiquidGlassPreferences.glassTransparency = 0.58f }
                    )
                    PresetChip(
                        label = "Xira 25%",
                        selected = kotlin.math.abs(transparency - 0.25f) < 0.04f,
                        isDark = isDark,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f),
                        onClick = { LiquidGlassPreferences.glassTransparency = 0.25f }
                    )
                }

                Spacer(Modifier.height(4.dp))

                SettingSliderHeader(
                    title = "Orqa fon xiraligi (Blur)",
                    valueText = "${(blur * 100).toInt()}%",
                    textPrimary = textPrimary,
                    accentColor = accentColor
                )
                LiquidGlassSlider(
                    value = blur,
                    valueRange = 0f..1f,
                    accentColor = accentColor,
                    isDark = isDark,
                    enabled = enabled,
                    onValueChange = { LiquidGlassPreferences.blurStrength = it }
                )

                Spacer(Modifier.height(4.dp))

                SettingSliderHeader(
                    title = "Shisha yaltirashi (Qirra nuri)",
                    valueText = "${(rimStrength * 100).toInt()}%",
                    textPrimary = textPrimary,
                    accentColor = accentColor
                )
                LiquidGlassSlider(
                    value = rimStrength,
                    valueRange = 0.2f..1.5f,
                    accentColor = accentColor,
                    isDark = isDark,
                    enabled = enabled,
                    onValueChange = { LiquidGlassPreferences.specularRimStrength = it }
                )
            }
        }

        // Water Effect Card
        LiquidGlassPanel(
            isDark = isDark,
            cornerRadius = 22.dp,
            style = previewStyle,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        BasicText(
                            text = "Suv effekti va to‘lqinlar",
                            style = TextStyle(color = textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(Modifier.height(2.dp))
                        BasicText(
                            text = "Ovoz yozish, qo‘ng‘iroq, musiqa va barcha tugma to‘lqinlari",
                            style = TextStyle(color = textSecondary, fontSize = 12.sp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    LiquidGlassToggle(
                        checked = waterEnabled,
                        accentColor = Color(0xFF4CC9FF),
                        isDark = isDark,
                        onCheckedChange = { LiquidGlassPreferences.waterEffectEnabled = it }
                    )
                }

                SettingSliderHeader(
                    title = "Suv to‘lqini kuchi",
                    valueText = "${(waterIntensity * 100).toInt()}%",
                    textPrimary = textPrimary,
                    accentColor = Color(0xFF4CC9FF)
                )
                LiquidGlassSlider(
                    value = waterIntensity,
                    valueRange = 0f..1.5f,
                    accentColor = Color(0xFF4CC9FF),
                    isDark = isDark,
                    enabled = enabled && waterEnabled,
                    onValueChange = { LiquidGlassPreferences.waterIntensity = it }
                )
            }
        }

        // Dock Physics Bounce Card
        LiquidGlassPanel(
            isDark = isDark,
            cornerRadius = 22.dp,
            style = previewStyle,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = "Dock fizikasi va urilish effekti",
                        style = TextStyle(color = textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                    )
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        text = "Pastki menyudagi linzani surib yuborganda devorga urilib sakraydi va to‘xtagan bo‘limda qoladi",
                        style = TextStyle(color = textSecondary, fontSize = 12.sp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                LiquidGlassToggle(
                    checked = dockPhysics,
                    accentColor = accentColor,
                    isDark = isDark,
                    onCheckedChange = { LiquidGlassPreferences.dockPhysicsBounce = it }
                )
            }
        }

        // Reset Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            accentColor.copy(alpha = if (isDark) 0.28f else 0.16f),
                            Color(0xFF5CE1FF).copy(alpha = if (isDark) 0.22f else 0.14f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (isDark) 0.42f else 0.90f),
                            Color.White.copy(alpha = if (isDark) 0.12f else 0.35f)
                        )
                    ),
                    shape = RoundedCornerShape(24.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    LiquidGlassPreferences.resetToDefaults()
                },
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = "Standart (iOS 26) holatga qaytarish",
                style = TextStyle(
                    color = if (isDark) Color.White else Color(0xFF14355C),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LiveLiquidGlassPreviewCard(
    isDark: Boolean,
    accentColor: Color,
    enabled: Boolean,
    transparency: Float,
    blurStrength: Float,
    waterIntensity: Float,
    rimStrength: Float
) {
    var tapPos by remember { mutableStateOf(Offset.Unspecified) }
    var tapStartMs by remember { mutableLongStateOf(0L) }
    var rippleProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(tapStartMs) {
        if (tapStartMs <= 0L) return@LaunchedEffect
        val durationMs = 620L
        while (true) {
            var done = false
            withFrameNanos {
                val elapsed = SystemClock.uptimeMillis() - tapStartMs
                if (elapsed >= durationMs) {
                    rippleProgress = 0f
                    tapStartMs = 0L
                    done = true
                } else {
                    rippleProgress = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                }
            }
            if (done) break
        }
    }

    val shape = RoundedCornerShape(24.dp)
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(shape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.14f))
                ),
                shape = shape
            )
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    tapPos = offset
                    tapStartMs = SystemClock.uptimeMillis()
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Vivid LOTM twilight aurora backdrop behind the preview glass
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF0A1428), Color(0xFF1A2852), Color(0xFF0E3A5C), Color(0xFF1C1742)),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xAA43C6FF), Color.Transparent),
                    center = Offset(size.width * 0.22f, size.height * 0.30f),
                    radius = size.width * 0.42f
                ),
                radius = size.width * 0.42f,
                center = Offset(size.width * 0.22f, size.height * 0.30f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xAA9A5CFF), Color.Transparent),
                    center = Offset(size.width * 0.78f, size.height * 0.72f),
                    radius = size.width * 0.46f
                ),
                radius = size.width * 0.46f,
                center = Offset(size.width * 0.78f, size.height * 0.72f)
            )
            drawCircle(
                color = Color(0x44FFFFFF),
                radius = 18.dp.toPx(),
                center = Offset(size.width * 0.52f, size.height * 0.24f)
            )

            // Vivid colorful orbs positioned directly behind the preview glass pill & bubble
            val orbGlowAlpha = (0.92f - blurStrength * 0.28f).coerceIn(0.45f, 0.95f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF00E5FF).copy(alpha = orbGlowAlpha), Color.Transparent),
                    center = Offset(size.width * 0.26f, size.height - 46.dp.toPx()),
                    radius = 38.dp.toPx()
                ),
                radius = 38.dp.toPx(),
                center = Offset(size.width * 0.26f, size.height - 46.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF6B9D).copy(alpha = orbGlowAlpha), Color.Transparent),
                    center = Offset(size.width * 0.54f, size.height - 44.dp.toPx()),
                    radius = 36.dp.toPx()
                ),
                radius = 36.dp.toPx(),
                center = Offset(size.width * 0.54f, size.height - 44.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFD54F).copy(alpha = orbGlowAlpha * 0.9f), Color.Transparent),
                    center = Offset(size.width * 0.62f, 80.dp.toPx()),
                    radius = 34.dp.toPx()
                ),
                radius = 34.dp.toPx(),
                center = Offset(size.width * 0.62f, 80.dp.toPx())
            )

            // Faux chat stripes behind glass so transparency/blur delta is obvious
            val lineAlpha = (0.48f * (1f - blurStrength * 0.50f)).coerceIn(0.16f, 0.55f)
            drawRoundRect(
                color = Color.White.copy(alpha = lineAlpha),
                topLeft = Offset(20.dp.toPx(), 20.dp.toPx()),
                size = Size(size.width * 0.46f, 12.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx())
            )
            drawRoundRect(
                color = Color.White.copy(alpha = lineAlpha * 0.72f),
                topLeft = Offset(20.dp.toPx(), 40.dp.toPx()),
                size = Size(size.width * 0.32f, 10.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx())
            )

            val nativeCanvas = drawContext.canvas.nativeCanvas
            val glassAlpha = LiquidGlassPreferences.computeCrystalTintAlpha(isDark, transparency, enabled)
            val pillRect = android.graphics.RectF(
                20.dp.toPx(),
                size.height - 72.dp.toPx(),
                size.width - 80.dp.toPx(),
                size.height - 20.dp.toPx()
            )
            val tint = if (isDark) Color(0xFF1A2636) else Color(0xFFF5F8FF)
            val fillArgb = tint.copy(alpha = glassAlpha).toArgb()
            LiquidGlassPaintHelper.drawGlassRoundRect(
                nativeCanvas, pillRect, 26.dp.toPx(), fillArgb, 1f, false, true
            )

            val orbCx = size.width - 46.dp.toPx()
            val orbCy = size.height - 46.dp.toPx()
            val orbR = 25.dp.toPx()
            LiquidGlassPaintHelper.drawGlassOrb(
                nativeCanvas, orbCx, orbCy, orbR, accentColor.toArgb(), 1f, false
            )

            // Mini incoming message glass card
            val bubbleRect = android.graphics.RectF(
                size.width * 0.30f,
                56.dp.toPx(),
                size.width - 20.dp.toPx(),
                104.dp.toPx()
            )
            LiquidGlassPaintHelper.drawGlassRoundRect(
                nativeCanvas,
                bubbleRect,
                18.dp.toPx(),
                Color(0xFF2873B8).copy(alpha = (glassAlpha + 0.08f).coerceIn(0.10f, 0.88f)).toArgb(),
                (rimStrength / 1.0f).coerceIn(0.4f, 1.0f),
                false,
                true
            )

            if (rippleProgress > 0f && tapPos != Offset.Unspecified && waterIntensity > 0.01f) {
                LiquidGlassPaintHelper.drawWaterTouchRipple(
                    nativeCanvas,
                    tapPos.x,
                    tapPos.y,
                    120.dp.toPx(),
                    rippleProgress,
                    accentColor.toArgb(),
                    true,
                    1f
                )
            }
        }

        BasicText(
            text = "Jonli sinov • suv to‘lqini uchun bosing",
            style = TextStyle(
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            ),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
        )
        BasicText(
            text = "LOTM Liquid Glass ✨",
            style = TextStyle(
                color = Color.White.copy(alpha = 0.94f),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 128.dp, top = 71.dp)
        )
        BasicText(
            text = "Xabar yozing...",
            style = TextStyle(
                color = if (isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF1D2D44).copy(alpha = 0.75f),
                fontSize = 13.sp
            ),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 38.dp, bottom = 38.dp)
        )
        @Suppress("UNUSED_VARIABLE")
        val d = density
    }
}

@Composable
private fun SettingSliderHeader(
    title: String,
    valueText: String,
    textPrimary: Color,
    accentColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        BasicText(
            text = title,
            style = TextStyle(color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor.copy(alpha = 0.18f))
                .border(0.8.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 9.dp, vertical = 3.dp)
        ) {
            BasicText(
                text = valueText,
                style = TextStyle(color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    isDark: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(
                if (selected) accentColor.copy(alpha = if (isDark) 0.34f else 0.20f)
                else if (isDark) Color.White.copy(alpha = 0.08f)
                else Color.Black.copy(alpha = 0.05f)
            )
            .border(
                width = if (selected) 1.1.dp else 0.7.dp,
                color = if (selected) accentColor.copy(alpha = 0.75f)
                else Color.White.copy(alpha = if (isDark) 0.22f else 0.55f),
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (selected) (if (isDark) Color.White else accentColor)
                else (if (isDark) Color(0xFFC5D2E4) else Color(0xFF3E4E63)),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        )
    }
}

@Composable
private fun LiquidGlassToggle(
    checked: Boolean,
    accentColor: Color,
    isDark: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 420f),
        label = "toggleProgress"
    )
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 32.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val h = size.height
            val w = size.width
            val trackR = h * 0.5f
            val offTrack = if (isDark) Color(0xFF3A4656) else Color(0xFFD0D8E2)
            val trackColor = lerpColor(offTrack, accentColor, progress)
            drawRoundRect(
                color = trackColor.copy(alpha = 0.90f),
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(trackR, trackR)
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.14f))
                ),
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(trackR, trackR),
                style = Stroke(width = 1.dp.toPx())
            )

            val pad = 3.dp.toPx()
            val thumbBaseH = h - pad * 2f
            val stretch = sin(progress * PI).toFloat().coerceIn(0f, 1f)
            val thumbW = thumbBaseH * (1f + 0.24f * stretch)
            val travel = w - pad * 2f - thumbW
            val left = pad + travel * progress
            val cx = left + thumbW * 0.5f
            val cy = h * 0.5f

            drawRoundRect(
                color = Color.Black.copy(alpha = 0.22f),
                topLeft = Offset(left, pad + 1.5.dp.toPx()),
                size = Size(thumbW, thumbBaseH),
                cornerRadius = CornerRadius(thumbBaseH * 0.5f)
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(Color.White, Color(0xFFEAF2FC))
                ),
                topLeft = Offset(left, pad),
                size = Size(thumbW, thumbBaseH),
                cornerRadius = CornerRadius(thumbBaseH * 0.5f)
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.9f),
                topLeft = Offset(left + 0.5.dp.toPx(), pad + 0.5.dp.toPx()),
                size = Size(thumbW - 1.dp.toPx(), thumbBaseH - 1.dp.toPx()),
                cornerRadius = CornerRadius(thumbBaseH * 0.5f),
                style = Stroke(width = 1.dp.toPx())
            )
            @Suppress("UNUSED_VARIABLE")
            val unusedCx = cx
            @Suppress("UNUSED_VARIABLE")
            val unusedCy = cy
        }
    }
}

@Composable
private fun LiquidGlassSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    isDark: Boolean,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-4f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    fun updateFromX(x: Float) {
        if (!enabled) return
        val pad = 14f
        val usable = (widthPx - pad * 2f).coerceAtLeast(1f)
        val f = ((x - pad) / usable).coerceIn(0f, 1f)
        onValueChange(valueRange.start + f * span)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled, valueRange) {
                detectTapGestures { offset -> updateFromX(offset.x) }
            }
            .pointerInput(enabled, valueRange) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    updateFromX(change.position.x)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pad = 12.dp.toPx()
            val cy = size.height * 0.5f
            val trackH = 8.dp.toPx()
            val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
            val thumbX = pad + trackW * fraction
            val alphaMult = if (enabled) 1f else 0.42f

            // Track background
            drawLine(
                color = (if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)),
                start = Offset(pad, cy),
                end = Offset(size.width - pad, cy),
                strokeWidth = trackH,
                cap = StrokeCap.Round
            )
            // Active glowing fill
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(
                        accentColor.copy(alpha = 0.78f * alphaMult),
                        Color(0xFF7DE8FF).copy(alpha = 0.92f * alphaMult)
                    )
                ),
                start = Offset(pad, cy),
                end = Offset(thumbX, cy),
                strokeWidth = trackH,
                cap = StrokeCap.Round
            )

            // 3D Crystal Orb Thumb
            val r = 13.dp.toPx()
            drawCircle(
                color = Color.Black.copy(alpha = 0.28f * alphaMult),
                radius = r,
                center = Offset(thumbX, cy + 2.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFE0EEFF).copy(alpha = 0.92f * alphaMult)),
                    center = Offset(thumbX - r * 0.25f, cy - r * 0.28f),
                    radius = r * 1.2f
                ),
                radius = r,
                center = Offset(thumbX, cy)
            )
            drawCircle(
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.95f * alphaMult), accentColor.copy(alpha = 0.45f * alphaMult))
                ),
                radius = r - 0.75.dp.toPx(),
                center = Offset(thumbX, cy),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

private fun lerpColor(start: Color, end: Color, t: Float): Color {
    val f = t.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * f,
        green = start.green + (end.green - start.green) * f,
        blue = start.blue + (end.blue - start.blue) * f,
        alpha = start.alpha + (end.alpha - start.alpha) * f
    )
}
