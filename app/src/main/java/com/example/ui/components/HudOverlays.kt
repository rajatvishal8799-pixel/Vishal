package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.EnvironmentMode
import com.example.game.GameHudState
import com.example.game.MarkerKind
import com.example.game.MiniMapMarker
import com.example.ui.theme.BrakeSignalRed
import com.example.ui.theme.BusCrimson
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitGlassDark
import com.example.ui.theme.CockpitGlassElevated
import com.example.ui.theme.DaySkyBlue
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.GasEmerald
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.NightIndigo
import com.example.ui.theme.SunsetAmber
import com.example.ui.theme.SunsetOrange

@Composable
fun GpsMiniMap(
    markers: List<MiniMapMarker>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val desc = stringResource(R.string.cd_gps_map)
    Box(
        modifier = modifier
            .size(88.dp)
            .testTag("gps_minimap")
            .semantics { contentDescription = desc }
            .clip(CircleShape)
            .background(CockpitGlassDark)
            .border(2.dp, CockpitBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f

            // Subtle radar rings
            drawCircle(Color.White.copy(alpha = 0.08f), radius = r * 0.95f, center = c, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.10f), radius = r * 0.55f, center = c, style = Stroke(1.dp.toPx()))

            // Road ribbon ahead/behind
            val roadPoints = markers.filter { it.kind == MarkerKind.ROAD_POINT }
            for (pt in roadPoints) {
                val px = c.x + pt.relX * r
                val py = c.y - pt.relZ * r
                drawCircle(Color(0xFF607080), radius = 4.2.dp.toPx(), center = Offset(px, py))
            }

            // Traffic dots & bus stops
            for (pt in markers) {
                val px = c.x + pt.relX * r
                val py = c.y - pt.relZ * r
                when (pt.kind) {
                    MarkerKind.STOP_UPCOMING -> {
                        drawCircle(SunsetAmber, radius = 4.8.dp.toPx(), center = Offset(px, py))
                        drawCircle(Color.White, radius = 2.dp.toPx(), center = Offset(px, py))
                    }
                    MarkerKind.STOP_DONE -> {
                        drawCircle(GasEmerald, radius = 3.5.dp.toPx(), center = Offset(px, py))
                    }
                    MarkerKind.TRAFFIC_ONCOMING -> {
                        drawCircle(BrakeSignalRed, radius = 3.dp.toPx(), center = Offset(px, py))
                    }
                    MarkerKind.TRAFFIC_AHEAD -> {
                        drawCircle(DaySkyBlue, radius = 3.dp.toPx(), center = Offset(px, py))
                    }
                    MarkerKind.ROAD_POINT -> Unit
                }
            }

            // Center player bus directional arrow
            val arrow = Path().apply {
                moveTo(c.x, c.y - 7.dp.toPx())
                lineTo(c.x - 5.dp.toPx(), c.y + 5.dp.toPx())
                lineTo(c.x, c.y + 2.5.dp.toPx())
                lineTo(c.x + 5.dp.toPx(), c.y + 5.dp.toPx())
                close()
            }
            drawPath(arrow, color = BusCrimson)
            drawPath(arrow, color = Color.White, style = Stroke(width = 1.2.dp.toPx()))
        }
    }
}

@Composable
fun SpeedometerGauge(
    speedKmh: Int,
    gearBadge: String,
    isBraking: Boolean,
    modifier: Modifier = Modifier,
) {
    val speedFraction = (speedKmh / 100f).coerceIn(0f, 1f)
    val arcColor = when {
        isBraking -> BrakeSignalRed
        speedKmh >= 75 -> SunsetAmber
        else -> GasEmerald
    }

    Box(
        modifier = modifier
            .size(width = 104.dp, height = 84.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(CockpitGlassDark)
            .border(1.5.dp, CockpitBorder, RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            val arcSize = size.minDimension * 1.12f
            val left = (size.width - arcSize) / 2f
            val top = 2.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.14f),
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = Offset(left, top),
                size = Size(arcSize, arcSize),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
            )
            drawArc(
                color = arcColor,
                startAngle = 150f,
                sweepAngle = 240f * speedFraction,
                useCenter = false,
                topLeft = Offset(left, top),
                size = Size(arcSize, arcSize),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 6.dp),
        ) {
            Text(
                text = speedKmh.toString(),
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 29.sp,
                color = arcColor,
                lineHeight = 29.sp,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.speed_unit),
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = HudTextSecondary,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (gearBadge == "R") BrakeSignalRed else SunsetAmber)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = gearBadge,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = Color(0xFF141005),
                    )
                }
            }
        }
    }
}

@Composable
fun RouteInfoCard(
    hud: GameHudState,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .widthIn(min = 190.dp, max = 300.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, if (hud.isAtStopZone) SunsetAmber else CockpitBorder, RoundedCornerShape(16.dp)),
        color = CockpitGlassDark,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DirectionsBus,
                    contentDescription = null,
                    tint = SunsetAmber,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.route_badge),
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = HudTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${hud.stopsCompleted}/${hud.totalStops}",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = GasEmerald,
                )
            }
            LinearProgressIndicator(
                progress = { hud.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = SunsetAmber,
                trackColor = Color.White.copy(alpha = 0.16f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(hud.nextStopNameRes),
                    fontFamily = GujaratiFontFamily,
                    fontSize = 10.sp,
                    color = if (hud.isAtStopZone) SunsetAmber else HudTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${hud.nextStopDistanceMeters} m",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = DaySkyBlue,
                )
            }
        }
    }
}

@Composable
fun HudActionPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .testTag(testTag)
            .semantics { contentDescription = contentDesc }
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = 1.5.dp,
                color = if (active) activeColor else CockpitBorder,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick),
        color = if (active) activeColor.copy(alpha = 0.24f) else CockpitGlassDark,
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) activeColor else HudTextPrimary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = if (active) activeColor else HudTextPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun EnvironmentModeOverlay(
    visible: Boolean,
    currentMode: EnvironmentMode,
    canResume: Boolean,
    onSelectMode: (EnvironmentMode) -> Unit,
    onResume: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.96f),
        exit = fadeOut() + scaleOut(targetScale = 0.96f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8070B12))
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(CockpitGlassElevated)
                    .border(1.5.dp, CockpitBorder, RoundedCornerShape(28.dp))
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.env_select_title),
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = HudTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "${stringResource(R.string.env_select_subtitle)}  •  ${stringResource(R.string.route_badge)}",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.sp,
                        color = SunsetAmber,
                        textAlign = TextAlign.Center,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EnvironmentModeCard(
                        title = stringResource(R.string.mode_day_title),
                        subtitle = stringResource(R.string.mode_day_subtitle),
                        description = stringResource(R.string.mode_day_desc),
                        icon = Icons.Rounded.WbSunny,
                        gradient = listOf(Color(0xFF2196F3), Color(0xFF64B5F6)),
                        selected = currentMode == EnvironmentMode.DAY && canResume,
                        testTag = "mode_day_button",
                        onClick = { onSelectMode(EnvironmentMode.DAY) },
                        modifier = Modifier.weight(1f),
                    )
                    EnvironmentModeCard(
                        title = stringResource(R.string.mode_sunset_title),
                        subtitle = stringResource(R.string.mode_sunset_subtitle),
                        description = stringResource(R.string.mode_sunset_desc),
                        icon = Icons.Rounded.WbTwilight,
                        gradient = listOf(SunsetOrange, SunsetAmber),
                        selected = currentMode == EnvironmentMode.SUNSET && canResume,
                        testTag = "mode_sunset_button",
                        onClick = { onSelectMode(EnvironmentMode.SUNSET) },
                        modifier = Modifier.weight(1f),
                    )
                    EnvironmentModeCard(
                        title = stringResource(R.string.mode_night_title),
                        subtitle = stringResource(R.string.mode_night_subtitle),
                        description = stringResource(R.string.mode_night_desc),
                        icon = Icons.Rounded.NightsStay,
                        gradient = listOf(Color(0xFF1A237E), NightIndigo),
                        selected = currentMode == EnvironmentMode.NIGHT && canResume,
                        testTag = "mode_night_button",
                        onClick = { onSelectMode(EnvironmentMode.NIGHT) },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (canResume) {
                    OutlinedButton(
                        onClick = onResume,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("resume_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.resume_drive),
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = HudTextPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EnvironmentModeCard(
    title: String,
    subtitle: String,
    description: String,
    icon: ImageVector,
    gradient: List<Color>,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .height(132.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(gradient))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.35f),
                shape = RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = subtitle,
            tint = Color.White,
            modifier = Modifier.size(34.dp),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = Color.White,
            )
            Text(
                text = subtitle,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.92f),
            )
            Text(
                text = description,
                fontFamily = GujaratiFontFamily,
                fontSize = 9.sp,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TripCompleteOverlay(
    hud: GameHudState,
    onDriveAgain: () -> Unit,
    onChangeMode: () -> Unit,
) {
    AnimatedVisibility(
        visible = hud.isTripComplete,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut(),
    ) {
        val mins = hud.elapsedSeconds / 60
        val secs = hud.elapsedSeconds % 60
        val formattedTime = "%d:%02d".format(mins, secs)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xC0070B12))
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(CockpitGlassElevated)
                    .border(2.dp, SunsetAmber.copy(alpha = 0.7f), RoundedCornerShape(28.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flag,
                    contentDescription = null,
                    tint = GasEmerald,
                    modifier = Modifier.size(44.dp),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.trip_complete_title),
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        color = HudTextPrimary,
                    )
                    Text(
                        text = stringResource(R.string.trip_complete_subtitle),
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = SunsetAmber,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatChip(stringResource(R.string.stat_time), formattedTime, DaySkyBlue, Modifier.weight(1f))
                    StatChip(stringResource(R.string.stat_stops), "${hud.stopsCompleted}/${hud.totalStops}", GasEmerald, Modifier.weight(1f))
                    StatChip(stringResource(R.string.stat_bumps), "${hud.collisionsCount}", if (hud.collisionsCount == 0) GasEmerald else BrakeSignalRed, Modifier.weight(1f))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onChangeMode,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("trip_change_mode_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_change_mode),
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                    Button(
                        onClick = onDriveAgain,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("drive_again_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SunsetAmber,
                            contentColor = Color(0xFF141005),
                        ),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_drive_again),
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, CockpitBorder, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            color = valueColor,
        )
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            fontSize = 10.sp,
            color = HudTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
