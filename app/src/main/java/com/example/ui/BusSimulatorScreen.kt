package com.example.ui

import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.game.GameEvent
import com.example.game.GameViewModel
import com.example.render.BusSceneRenderer
import com.example.ui.components.EnvironmentModeOverlay
import com.example.ui.components.GpsMiniMap
import com.example.ui.components.HornUtilityButton
import com.example.ui.components.HudActionPill
import com.example.ui.components.PedalControl
import com.example.ui.components.RouteInfoCard
import com.example.ui.components.SpeedometerGauge
import com.example.ui.components.SteeringWheelControl
import com.example.ui.components.TripCompleteOverlay
import com.example.ui.theme.BrakeSignalRed
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitGlassDark
import com.example.ui.theme.GasEmerald
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.SunsetAmber
import kotlinx.coroutines.delay

@Composable
fun BusSimulatorScreen(viewModel: GameViewModel) {
    val hud by viewModel.hudState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var bannerText by remember { mutableStateOf<String?>(null) }
    var bannerColor by remember { mutableStateOf(SunsetAmber) }

    BackHandler(enabled = hud.showModeOverlay && hud.hasStartedOnce && !hud.isTripComplete) {
        viewModel.resumeDrive()
    }

    val glSurfaceView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            preserveEGLContextOnPause = true
            setRenderer(BusSceneRenderer(viewModel.engine))
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(lifecycleOwner, glSurfaceView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    glSurfaceView.onResume()
                    viewModel.onResume()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    glSurfaceView.onPause()
                    viewModel.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glSurfaceView.onPause()
            viewModel.onPause()
        }
    }

    // One-shot feedback banners & haptics
    LaunchedEffect(viewModel) {
        viewModel.events.collect { ev ->
            when (ev) {
                is GameEvent.StopBoarded -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    bannerText = "${context.getString(ev.stopNameRes)} • ${context.getString(R.string.stop_boarded_msg)}"
                    bannerColor = GasEmerald
                }
                is GameEvent.CollisionBump -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    bannerText = "!"
                    bannerColor = BrakeSignalRed
                }
                is GameEvent.CameraChanged -> {
                    bannerText = context.getString(ev.mode.labelRes)
                    bannerColor = SunsetAmber
                }
                is GameEvent.TripCompleted -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        }
    }

    LaunchedEffect(bannerText) {
        if (bannerText != null) {
            delay(if (bannerText == "!") 400L else 1900L)
            bannerText = null
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // 3D OpenGL ES world surface (edge-to-edge)
        AndroidView(
            factory = { glSurfaceView },
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle red screen edge pulse on bump
        AnimatedVisibility(
            visible = bannerText == "!",
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BrakeSignalRed.copy(alpha = 0.22f)),
            )
        }

        // Driving HUD Layer (respects camera notch / gesture bar insets)
        if (!hud.showModeOverlay && !hud.isTripComplete) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                // Top Bar: GPS Mini-Map | Route Card | Action Pills + Speedometer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GpsMiniMap(
                            markers = hud.miniMapPoints,
                            onClick = { viewModel.cycleCamera() },
                        )
                        RouteInfoCard(hud = hud)
                    }

                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HudActionPill(
                            icon = Icons.Rounded.Tune,
                            label = stringResource(R.string.btn_mode),
                            active = false,
                            activeColor = SunsetAmber,
                            contentDesc = stringResource(R.string.cd_mode_button),
                            testTag = "mode_button",
                            onClick = { viewModel.openModeOverlay() },
                        )
                        HudActionPill(
                            icon = Icons.Rounded.Cameraswitch,
                            label = stringResource(R.string.btn_camera),
                            active = false,
                            activeColor = SunsetAmber,
                            contentDesc = stringResource(R.string.cd_camera_button),
                            testTag = "camera_button",
                            onClick = { viewModel.cycleCamera() },
                        )
                        CompactIconButton(
                            icon = Icons.Rounded.Highlight,
                            active = hud.headlightsOn,
                            activeTint = SunsetAmber,
                            contentDesc = stringResource(R.string.cd_lights_button),
                            testTag = "lights_button",
                            onClick = { viewModel.toggleHeadlights() },
                        )
                        CompactIconButton(
                            icon = if (hud.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            active = !hud.isMuted,
                            activeTint = GasEmerald,
                            contentDesc = stringResource(R.string.cd_mute_button),
                            testTag = "mute_button",
                            onClick = { viewModel.toggleMute() },
                        )
                        CompactIconButton(
                            icon = Icons.Rounded.Refresh,
                            active = false,
                            activeTint = HudTextPrimary,
                            contentDesc = stringResource(R.string.cd_restart_button),
                            testTag = "restart_button",
                            onClick = { viewModel.restartRoute() },
                        )
                        SpeedometerGauge(
                            speedKmh = hud.speedKmh,
                            gearBadge = hud.gear.badge,
                            isBraking = hud.isBraking,
                        )
                    }
                }

                // Center Floating Toast Banner (Stop boarded / Camera switched)
                AnimatedVisibility(
                    visible = bannerText != null && bannerText != "!",
                    enter = fadeIn() + slideInVertically { -it / 2 },
                    exit = fadeOut() + slideOutVertically { -it / 2 },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 74.dp),
                ) {
                    bannerText?.let { text ->
                        Surface(
                            color = CockpitGlassDark,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.border(1.5.dp, bannerColor, RoundedCornerShape(24.dp)),
                        ) {
                            Text(
                                text = text,
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = bannerColor,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            )
                        }
                    }
                }

                // Stop zone prompt when near a bus stand
                AnimatedVisibility(
                    visible = hud.isAtStopZone && bannerText == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(CockpitGlassDark)
                            .border(1.5.dp, SunsetAmber, RoundedCornerShape(18.dp))
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.stop_arrived_title),
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = SunsetAmber,
                        )
                        Text(
                            text = stringResource(R.string.stop_arrived_hint),
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            color = HudTextPrimary,
                        )
                    }
                }

                // Bottom Controls: Steering Wheel (Left) | Horn + Brake + Gas (Right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    SteeringWheelControl(
                        onSteeringChange = { viewModel.setSteering(it) },
                        wheelSize = 146.dp,
                    )

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HornUtilityButton(
                            onHornChange = { viewModel.setHornPressed(it) },
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        PedalControl(
                            labelEn = stringResource(R.string.pedal_brake),
                            labelGu = stringResource(R.string.pedal_brake_gu),
                            isGas = false,
                            contentDesc = stringResource(R.string.cd_brake_pedal),
                            testTag = "brake_pedal",
                            onPressedChange = { viewModel.setBrakePressed(it) },
                            width = 72.dp,
                            height = 104.dp,
                        )
                        PedalControl(
                            labelEn = stringResource(R.string.pedal_gas),
                            labelGu = stringResource(R.string.pedal_gas_gu),
                            isGas = true,
                            contentDesc = stringResource(R.string.cd_gas_pedal),
                            testTag = "gas_pedal",
                            onPressedChange = { viewModel.setGasPressed(it) },
                            width = 78.dp,
                            height = 122.dp,
                        )
                    }
                }
            }
        }

        // Environment Selector Overlay (initial launch + Mode button)
        EnvironmentModeOverlay(
            visible = hud.showModeOverlay,
            currentMode = hud.environmentMode,
            canResume = hud.hasStartedOnce && !hud.isTripComplete,
            onSelectMode = { viewModel.selectEnvironment(it) },
            onResume = { viewModel.resumeDrive() },
        )

        // Trip Complete Summary Overlay
        TripCompleteOverlay(
            hud = hud,
            onDriveAgain = { viewModel.restartRoute() },
            onChangeMode = {
                viewModel.restartRoute()
                viewModel.openModeOverlay()
            },
        )
    }
}

@Composable
private fun CompactIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    activeTint: Color,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .testTag(testTag)
            .semantics { contentDescription = contentDesc }
            .clip(CircleShape)
            .background(if (active) activeTint.copy(alpha = 0.22f) else CockpitGlassDark)
            .border(1.5.dp, if (active) activeTint else CockpitBorder, CircleShape),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) activeTint else HudTextPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}
