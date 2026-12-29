package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BrakeSignalDark
import com.example.ui.theme.BrakeSignalRed
import com.example.ui.theme.BusCrimson
import com.example.ui.theme.CockpitGlassDark
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.GasEmerald
import com.example.ui.theme.GasEmeraldDark
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.SunsetAmber
import kotlin.math.atan2

@Composable
fun SteeringWheelControl(
    onSteeringChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    wheelSize: Dp = 148.dp,
) {
    var targetNormalized by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val visualNormalized by animateFloatAsState(
        targetValue = targetNormalized,
        animationSpec = if (isDragging) {
            spring(stiffness = 2200f, dampingRatio = 1f)
        } else {
            spring(stiffness = 380f, dampingRatio = 0.72f)
        },
        label = "wheel_rotation",
    )
    val wheelDesc = stringResource(R.string.cd_steering_wheel)

    Box(
        modifier = modifier
            .size(wheelSize)
            .testTag("steering_wheel")
            .semantics { contentDescription = wheelDesc }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    isDragging = true
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    var prevAngle = atan2(down.position.y - cy, down.position.x - cx)
                    var accumAngle = targetNormalized * 1.4f

                    // Also support intuitive horizontal pull on lower wheel
                    val startX = down.position.x
                    val radius = (size.width / 2f).coerceAtLeast(1f)
                    val useLinearMode = kotlin.math.hypot(down.position.x - cx, down.position.y - cy) < radius * 0.42f

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) break
                        change.consume()

                        if (useLinearMode) {
                            val dx = (change.position.x - startX) / (radius * 0.9f)
                            targetNormalized = dx.coerceIn(-1f, 1f)
                        } else {
                            val curAngle = atan2(change.position.y - cy, change.position.x - cx)
                            var delta = curAngle - prevAngle
                            if (delta > Math.PI) delta -= (2.0 * Math.PI).toFloat()
                            if (delta < -Math.PI) delta += (2.0 * Math.PI).toFloat()
                            prevAngle = curAngle
                            accumAngle = (accumAngle + delta).coerceIn(-2.2f, 2.2f)
                            val angSteer = (accumAngle / 1.45f).coerceIn(-1f, 1f)
                            val horizHint = ((change.position.x - cx) / radius).coerceIn(-1f, 1f)
                            // Blend rotary drag gently with position feel for effortless mobile control
                            targetNormalized = (angSteer * 0.85f + horizHint * 0.15f).coerceIn(-1f, 1f)
                        }
                        onSteeringChange(targetNormalized)
                    }

                    isDragging = false
                    targetNormalized = 0f
                    onSteeringChange(0f)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(wheelSize)) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val rimWidth = radius * 0.20f
            val rimRadius = radius - rimWidth * 0.65f

            // Subtle outer ambient glow ring
            drawCircle(
                color = if (isDragging) SunsetAmber.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.42f),
                radius = radius,
                center = center,
            )

            rotate(degrees = visualNormalized * 135f, pivot = center) {
                // Dark sculpted leather outer rim
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF1A2026), Color(0xFF313942), Color(0xFF12161B)),
                        center = center,
                        radius = radius,
                    ),
                    radius = rimRadius,
                    center = center,
                    style = Stroke(width = rimWidth),
                )
                // Inner bevel highlight ring
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = rimRadius - rimWidth * 0.42f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )

                // Red racing top-center alignment stripe
                drawArc(
                    color = BusCrimson,
                    startAngle = -98f,
                    sweepAngle = 16f,
                    useCenter = false,
                    topLeft = Offset(center.x - rimRadius, center.y - rimRadius),
                    size = Size(rimRadius * 2f, rimRadius * 2f),
                    style = Stroke(width = rimWidth * 0.92f, cap = StrokeCap.Butt),
                )

                // 3 metallic steering spokes (left, right, bottom)
                val spokeBrush = Brush.linearGradient(
                    colors = listOf(Color(0xFF6B7785), Color(0xFF38424D)),
                )
                for (angle in listOf(0f, 180f, 90f)) {
                    rotate(degrees = angle, pivot = center) {
                        drawRoundRect(
                            brush = spokeBrush,
                            topLeft = Offset(center.x + radius * 0.18f, center.y - radius * 0.10f),
                            size = Size(rimRadius - radius * 0.18f, radius * 0.20f),
                            cornerRadius = CornerRadius(6.dp.toPx()),
                        )
                    }
                }

                // Sculpted center hub with Gujarat bus crimson emblem dot
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF3B444E), Color(0xFF181D23)),
                        center = Offset(center.x - 4f, center.y - 4f),
                        radius = radius * 0.34f,
                    ),
                    radius = radius * 0.32f,
                    center = center,
                )
                drawCircle(
                    color = if (isDragging) SunsetAmber else Color.White.copy(alpha = 0.32f),
                    radius = radius * 0.32f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = BusCrimson,
                    radius = radius * 0.11f,
                    center = center,
                )
                drawCircle(
                    color = SunsetAmber,
                    radius = radius * 0.045f,
                    center = center,
                )
            }
        }
    }
}

@Composable
fun PedalControl(
    labelEn: String,
    labelGu: String,
    isGas: Boolean,
    contentDesc: String,
    testTag: String,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 74.dp,
    height: Dp = 112.dp,
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(stiffness = 1200f, dampingRatio = 0.72f),
        label = "pedal_scale",
    )

    val topColor = if (isGas) GasEmerald else BrakeSignalRed
    val bottomColor = if (isGas) GasEmeraldDark else BrakeSignalDark
    val borderColor = if (pressed) Color.White.copy(alpha = 0.90f) else topColor.copy(alpha = 0.68f)

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .scale(scale)
            .testTag(testTag)
            .semantics { contentDescription = contentDesc }
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        topColor.copy(alpha = if (pressed) 0.94f else 0.76f),
                        bottomColor.copy(alpha = if (pressed) 0.98f else 0.84f),
                    )
                )
            )
            .border(
                width = if (pressed) 2.5.dp else 1.5.dp,
                color = borderColor,
                shape = RoundedCornerShape(18.dp),
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    pressed = true
                    onPressedChange(true)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) break
                        change.consume()
                    }
                    pressed = false
                    onPressedChange(false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Metallic grip grooves
        Canvas(modifier = Modifier.matchParentSize()) {
            val grooveW = size.width * 0.62f
            val left = (size.width - grooveW) / 2f
            for (i in 0 until 3) {
                val y = size.height * (0.18f + i * 0.11f)
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.25f),
                    topLeft = Offset(left, y),
                    size = Size(grooveW, 5.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            }
        }
        Column(
            modifier = Modifier.align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Text(
                text = labelEn,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Color.White,
                letterSpacing = 1.sp,
            )
            Text(
                text = labelGu,
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.90f),
            )
            Box(modifier = Modifier.size(8.dp))
        }
    }
}

@Composable
fun HornUtilityButton(
    onHornChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var active by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (active) 0.90f else 1f,
        animationSpec = spring(stiffness = 1000f, dampingRatio = 0.7f),
        label = "horn_scale",
    )
    val desc = stringResource(R.string.cd_horn_button)

    Box(
        modifier = modifier
            .size(56.dp)
            .scale(scale)
            .testTag("horn_button")
            .semantics { contentDescription = desc }
            .clip(CircleShape)
            .background(if (active) SunsetAmber else CockpitGlassDark)
            .border(
                width = if (active) 2.5.dp else 1.5.dp,
                color = if (active) Color.White else SunsetAmber.copy(alpha = 0.65f),
                shape = CircleShape,
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    active = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onHornChange(true)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) break
                        change.consume()
                    }
                    active = false
                    onHornChange(false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.Campaign,
                contentDescription = null,
                tint = if (active) Color(0xFF1A1405) else SunsetAmber,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = stringResource(R.string.btn_horn),
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = if (active) Color(0xFF1A1405) else HudTextPrimary,
            )
        }
    }
}
