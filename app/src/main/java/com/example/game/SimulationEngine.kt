package com.example.game

import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure Kotlin driving physics, AI traffic, route stop, and HUD snapshot engine.
 * Updated from the GL render thread via [step]; inputs are safe to set from UI thread.
 */
class SimulationEngine {
    companion object {
        private const val MAX_FORWARD_MPS = 26.5f   // ~95 km/h
        private const val MAX_REVERSE_MPS = -6.0f   // ~21 km/h
        private const val ACCEL_MPS2 = 7.8f
        private const val BRAKE_MPS2 = 16.5f
        private const val DRAG_MPS2 = 2.6f
        private const val STOP_ZONE_HALF = 22f
        private const val BUS_HALF_WIDTH = 1.25f
        private const val BUS_HALF_LENGTH = 4.2f
        private const val RADAR_RANGE = 115f
    }

    // Inputs updated from Compose UI thread
    @Volatile var steeringInput: Float = 0f
    @Volatile var gasPressed: Boolean = false
    @Volatile var brakePressed: Boolean = false
    @Volatile var hornPressed: Boolean = false

    // Simulation state read by GL renderer thread
    @Volatile var environmentMode: EnvironmentMode = EnvironmentMode.DAY
        private set
    @Volatile var cameraMode: CameraMode = CameraMode.CHASE
        private set
    @Volatile var headlightsOn: Boolean = false
        private set
    @Volatile var isMuted: Boolean = false
        private set
    @Volatile var showModeOverlay: Boolean = true
        private set
    @Volatile var hasStartedOnce: Boolean = false
        private set
    @Volatile var isTripComplete: Boolean = false
        private set

    // Bus kinematics
    var busProgress: Float = 18f
        private set
    var busLateral: Float = RoadSpline.LEFT_LANE_OFFSET
        private set
    var busSpeedMps: Float = 0f
        private set
    var wheelAngleRad: Float = 0f
        private set
    var wheelSpinRad: Float = 0f
        private set
    var busHeadingOffsetRad: Float = 0f
        private set
    var bodyPitchRad: Float = 0f
        private set
    var bodyRollRad: Float = 0f
        private set
    var bumpShake: Float = 0f
        private set

    val stops = mutableListOf(
        RouteStop(0, R.string.stop_santrampur, 18f, isVisited = true),
        RouteStop(1, R.string.stop_malvan, 560f, isVisited = false),
        RouteStop(2, R.string.stop_fatepura, 1160f, isVisited = false),
        RouteStop(3, R.string.stop_gothib, 1720f, isVisited = false),
    )

    val traffic: List<TrafficVehicle> = createInitialTraffic()

    private var elapsedSecondsAccum = 0f
    private var collisionsCount = 0
    private var collisionCooldown = 0f
    private var hudEmitAccum = 0f
    private var smoothSteer = 0f

    private val _hudState = MutableStateFlow(buildHudSnapshot())
    val hudState: StateFlow<GameHudState> = _hudState.asStateFlow()

    private val _events = MutableSharedFlow<GameEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<GameEvent> = _events.asSharedFlow()

    fun selectEnvironment(mode: EnvironmentMode) {
        environmentMode = mode
        headlightsOn = mode.defaultHeadlights
        showModeOverlay = false
        hasStartedOnce = true
        _hudState.value = buildHudSnapshot()
    }

    fun openModeOverlay() {
        showModeOverlay = true
        _hudState.value = buildHudSnapshot()
    }

    fun resumeDrive() {
        showModeOverlay = false
        hasStartedOnce = true
        _hudState.value = buildHudSnapshot()
    }

    fun cycleCamera(): CameraMode {
        val next = when (cameraMode) {
            CameraMode.CHASE -> CameraMode.COCKPIT
            CameraMode.COCKPIT -> CameraMode.ROOFTOP
            CameraMode.ROOFTOP -> CameraMode.CHASE
        }
        cameraMode = next
        _events.tryEmit(GameEvent.CameraChanged(next))
        _hudState.value = buildHudSnapshot()
        return next
    }

    fun toggleHeadlights() {
        headlightsOn = !headlightsOn
        _hudState.value = buildHudSnapshot()
    }

    fun toggleMute() {
        isMuted = !isMuted
        _hudState.value = buildHudSnapshot()
    }

    fun restartRoute() {
        busProgress = 18f
        busLateral = RoadSpline.LEFT_LANE_OFFSET
        busSpeedMps = 0f
        wheelAngleRad = 0f
        wheelSpinRad = 0f
        busHeadingOffsetRad = 0f
        bodyPitchRad = 0f
        bodyRollRad = 0f
        bumpShake = 0f
        smoothSteer = 0f
        collisionsCount = 0
        collisionCooldown = 0f
        elapsedSecondsAccum = 0f
        isTripComplete = false
        showModeOverlay = false
        hasStartedOnce = true
        for (i in stops.indices) {
            stops[i] = stops[i].copy(isVisited = (i == 0))
        }
        val freshTraffic = createInitialTraffic()
        for (i in traffic.indices) {
            traffic[i].progressMeters = freshTraffic[i].progressMeters
        }
        _hudState.value = buildHudSnapshot()
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        if (dt <= 0f) return

        // Gently cruise traffic even behind the start overlay so world feels alive
        updateTraffic(dt)

        val isPaused = showModeOverlay || isTripComplete
        if (!isPaused) {
            elapsedSecondsAccum += dt
            updateBusPhysics(dt)
            checkStops()
            checkCollisions(dt)
        } else {
            // Smooth idle settle
            bumpShake *= (1f - dt * 6f).coerceAtLeast(0f)
            bodyPitchRad *= (1f - dt * 5f).coerceAtLeast(0f)
            bodyRollRad *= (1f - dt * 5f).coerceAtLeast(0f)
        }

        hudEmitAccum += dt
        if (hudEmitAccum >= 0.04f) {
            hudEmitAccum = 0f
            _hudState.value = buildHudSnapshot()
        }
    }

    private fun updateBusPhysics(dt: Float) {
        val targetSteer = steeringInput.coerceIn(-1f, 1f)
        val steerRate = if (abs(targetSteer) > abs(smoothSteer)) 9.5f else 6.5f
        smoothSteer += (targetSteer - smoothSteer) * (steerRate * dt).coerceAtMost(1f)
        wheelAngleRad = -smoothSteer * 0.42f // visual front wheel turn

        var targetAccel = 0f
        when {
            gasPressed && !brakePressed -> {
                targetAccel = ACCEL_MPS2 * (1f - (busSpeedMps / (MAX_FORWARD_MPS * 1.15f)).coerceIn(0f, 0.72f))
                busSpeedMps += targetAccel * dt
            }
            brakePressed -> {
                if (busSpeedMps > 0.35f) {
                    targetAccel = -BRAKE_MPS2
                    busSpeedMps = (busSpeedMps + targetAccel * dt).coerceAtLeast(0f)
                } else {
                    // Hold brake while stopped to gently reverse
                    targetAccel = -4.2f
                    busSpeedMps = (busSpeedMps + targetAccel * dt).coerceAtLeast(MAX_REVERSE_MPS)
                }
            }
            else -> {
                // Natural rolling resistance
                if (busSpeedMps > 0f) {
                    busSpeedMps = (busSpeedMps - DRAG_MPS2 * dt).coerceAtLeast(0f)
                } else if (busSpeedMps < 0f) {
                    busSpeedMps = (busSpeedMps + DRAG_MPS2 * dt * 1.6f).coerceAtMost(0f)
                }
            }
        }
        busSpeedMps = busSpeedMps.coerceIn(MAX_REVERSE_MPS, MAX_FORWARD_MPS)

        // Advance along the curved spline
        val speedSign = if (busSpeedMps >= 0f) 1f else -1f
        val absSpeed = abs(busSpeedMps)
        val steerFactor = (absSpeed / 7f).coerceIn(0f, 1f) * speedSign
        val lateralVel = smoothSteer * 6.2f * steerFactor
        busLateral += lateralVel * dt

        val maxLat = RoadSpline.SHOULDER_HALF_WIDTH - BUS_HALF_WIDTH - 0.15f
        if (busLateral < -maxLat) {
            busLateral = -maxLat
            busSpeedMps *= 0.94f
        } else if (busLateral > maxLat) {
            busLateral = maxLat
            busSpeedMps *= 0.94f
        }

        // Heading offset subtly rotates bus into its steering direction
        val targetHeadingOffset = smoothSteer * 0.24f * steerFactor
        busHeadingOffsetRad += (targetHeadingOffset - busHeadingOffsetRad) * (dt * 7f).coerceAtMost(1f)

        busProgress += busSpeedMps * cos(busHeadingOffsetRad) * dt
        busProgress = busProgress.coerceIn(4f, RoadSpline.ROUTE_LENGTH - 10f)

        // Rotate wheels proportionally to distance travelled
        wheelSpinRad += (busSpeedMps / 0.52f) * dt
        if (wheelSpinRad > 200f * PI.toFloat()) wheelSpinRad -= 200f * PI.toFloat()

        // Suspension pitch (gas lifts nose slightly, brake dips nose) & body roll on turns
        val targetPitch = (-targetAccel * 0.0022f).coerceIn(-0.045f, 0.045f)
        val targetRoll = (smoothSteer * steerFactor * 0.048f).coerceIn(-0.06f, 0.06f)
        bodyPitchRad += (targetPitch - bodyPitchRad) * (dt * 8f).coerceAtMost(1f)
        bodyRollRad += (targetRoll - bodyRollRad) * (dt * 7f).coerceAtMost(1f)
        bumpShake *= (1f - dt * 8f).coerceAtLeast(0f)

        // Shoulder rumble if wheels go slightly off asphalt
        if (abs(busLateral) > RoadSpline.ROAD_HALF_WIDTH - 0.5f && absSpeed > 3f) {
            bumpShake = maxOf(bumpShake, 0.06f * (absSpeed / MAX_FORWARD_MPS))
        }
    }

    private fun updateTraffic(dt: Float) {
        for (v in traffic) {
            v.progressMeters += v.baseSpeedMps * dt
            // Loop traffic smoothly along the highway corridor
            if (v.isOncoming && v.progressMeters < 0f) {
                v.progressMeters = RoadSpline.ROUTE_LENGTH - 20f
            } else if (!v.isOncoming && v.progressMeters > RoadSpline.ROUTE_LENGTH - 10f) {
                v.progressMeters = 30f
            }
        }
    }

    private fun checkStops() {
        val nextIdx = stops.indexOfFirst { !it.isVisited }
        if (nextIdx == -1) return
        val stop = stops[nextIdx]
        val dist = abs(busProgress - stop.progressMeters)
        val isFinal = nextIdx == stops.lastIndex
        val speedKmh = abs(busSpeedMps) * 3.6f

        if (dist <= STOP_ZONE_HALF) {
            if (!isFinal && speedKmh < 14f) {
                stops[nextIdx] = stop.copy(isVisited = true)
                _events.tryEmit(GameEvent.StopBoarded(stop.nameRes))
            } else if (isFinal && speedKmh < 32f) {
                stops[nextIdx] = stop.copy(isVisited = true)
                isTripComplete = true
                _events.tryEmit(GameEvent.TripCompleted)
            }
        } else if (isFinal && busProgress >= stop.progressMeters + 8f) {
            // Auto-complete if player drives past Gothib end stand
            stops[nextIdx] = stop.copy(isVisited = true)
            isTripComplete = true
            _events.tryEmit(GameEvent.TripCompleted)
        }
    }

    private fun checkCollisions(dt: Float) {
        if (collisionCooldown > 0f) {
            collisionCooldown = (collisionCooldown - dt).coerceAtLeast(0f)
            return
        }
        for (v in traffic) {
            val dz = abs(busProgress - v.progressMeters)
            val dx = abs(busLateral - v.laneOffset)
            val minZ = BUS_HALF_LENGTH + v.length * 0.5f - 0.3f
            val minX = BUS_HALF_WIDTH + v.width * 0.5f - 0.25f
            if (dz < minZ && dx < minX) {
                collisionsCount++
                collisionCooldown = 1.25f
                bumpShake = 0.45f
                // Deflect bus cleanly away from traffic vehicle
                val pushDir = if (busLateral <= v.laneOffset) -1f else 1f
                busLateral = (busLateral + pushDir * 0.9f).coerceIn(
                    -(RoadSpline.SHOULDER_HALF_WIDTH - BUS_HALF_WIDTH - 0.1f),
                    RoadSpline.SHOULDER_HALF_WIDTH - BUS_HALF_WIDTH - 0.1f,
                )
                busSpeedMps *= 0.42f
                _events.tryEmit(GameEvent.CollisionBump)
                break
            }
        }
    }

    private fun buildHudSnapshot(): GameHudState {
        val nextStop = stops.firstOrNull { !it.isVisited } ?: stops.last()
        val distToNext = (nextStop.progressMeters - busProgress).coerceAtLeast(0f)
        val inStopZone = !nextStop.isVisited && abs(busProgress - nextStop.progressMeters) <= STOP_ZONE_HALF
        val speedKmh = (abs(busSpeedMps) * 3.6f).toInt()
        val gear = when {
            busSpeedMps < -0.25f -> Gear.REVERSE
            busSpeedMps > 0.25f -> Gear.DRIVE
            else -> Gear.NEUTRAL
        }

        // Build mini-map relative points ahead & behind
        val busWorld = RoadSpline.worldPoint(busProgress, busLateral)
        val busYaw = RoadSpline.headingRad(busProgress) + busHeadingOffsetRad
        val cosY = cos(-busYaw)
        val sinY = sin(-busYaw)
        val markers = ArrayList<MiniMapMarker>(48)

        fun addWorldMarker(wx: Float, wz: Float, kind: MarkerKind) {
            val dx = wx - busWorld[0]
            val dz = wz - busWorld[2]
            val rx = (dx * cosY + dz * sinY) / RADAR_RANGE
            val rz = (-dx * sinY + dz * cosY) / RADAR_RANGE
            if (rx * rx + rz * rz <= 1.08f) {
                markers.add(MiniMapMarker(rx, rz, kind))
            }
        }

        var zSample = (busProgress - 45f).coerceAtLeast(0f)
        val zEnd = (busProgress + RADAR_RANGE + 10f).coerceAtMost(RoadSpline.ROUTE_LENGTH)
        while (zSample <= zEnd) {
            val p = RoadSpline.worldPoint(zSample, 0f)
            addWorldMarker(p[0], p[2], MarkerKind.ROAD_POINT)
            zSample += 10f
        }
        for (stop in stops) {
            val p = RoadSpline.worldPoint(stop.progressMeters, RoadSpline.LEFT_LANE_OFFSET - 1.5f)
            addWorldMarker(
                p[0],
                p[2],
                if (stop.isVisited) MarkerKind.STOP_DONE else MarkerKind.STOP_UPCOMING,
            )
        }
        for (v in traffic) {
            val p = RoadSpline.worldPoint(v.progressMeters, v.laneOffset)
            addWorldMarker(
                p[0],
                p[2],
                if (v.isOncoming) MarkerKind.TRAFFIC_ONCOMING else MarkerKind.TRAFFIC_AHEAD,
            )
        }

        val headingDeg = (atan2(sin(busYaw), cos(busYaw)) * 180.0 / PI).toFloat()

        return GameHudState(
            speedKmh = speedKmh,
            gear = gear,
            steeringNormalized = smoothSteer,
            environmentMode = environmentMode,
            cameraMode = cameraMode,
            headlightsOn = headlightsOn,
            isMuted = isMuted,
            showModeOverlay = showModeOverlay,
            hasStartedOnce = hasStartedOnce,
            isTripComplete = isTripComplete,
            distanceKm = busProgress / 1000f,
            totalDistanceKm = RoadSpline.ROUTE_LENGTH / 1000f,
            progressFraction = (busProgress / RoadSpline.ROUTE_LENGTH).coerceIn(0f, 1f),
            nextStopNameRes = nextStop.nameRes,
            nextStopDistanceMeters = distToNext.toInt(),
            isAtStopZone = inStopZone,
            stopsCompleted = stops.count { it.isVisited },
            totalStops = stops.size,
            collisionsCount = collisionsCount,
            elapsedSeconds = elapsedSecondsAccum.toInt(),
            isBraking = brakePressed,
            hornActive = hornPressed,
            busYawDeg = headingDeg,
            miniMapPoints = markers,
        )
    }

    private fun createInitialTraffic(): List<TrafficVehicle> {
        return listOf(
            // Oncoming lane (right side in India)
            TrafficVehicle(1, RoadSpline.RIGHT_LANE_OFFSET, 160f, -12.5f, floatArrayOf(0.95f, 0.96f, 0.97f), floatArrayOf(0.18f, 0.25f, 0.35f), 1.85f, 1.55f, 4.3f, true, false),
            TrafficVehicle(2, RoadSpline.RIGHT_LANE_OFFSET, 340f, -10.0f, floatArrayOf(0.98f, 0.72f, 0.14f), floatArrayOf(0.20f, 0.20f, 0.22f), 2.1f, 2.5f, 6.2f, true, true),
            TrafficVehicle(3, RoadSpline.RIGHT_LANE_OFFSET, 520f, -14.0f, floatArrayOf(0.16f, 0.48f, 0.85f), floatArrayOf(0.85f, 0.90f, 0.95f), 1.85f, 1.55f, 4.4f, true, false),
            TrafficVehicle(4, RoadSpline.RIGHT_LANE_OFFSET, 760f, -11.5f, floatArrayOf(0.18f, 0.62f, 0.42f), floatArrayOf(0.92f, 0.94f, 0.92f), 1.9f, 1.65f, 4.6f, true, false),
            TrafficVehicle(5, RoadSpline.RIGHT_LANE_OFFSET, 980f, -9.5f, floatArrayOf(0.15f, 0.45f, 0.78f), floatArrayOf(0.96f, 0.96f, 0.98f), 2.3f, 2.85f, 7.6f, true, true),
            TrafficVehicle(6, RoadSpline.RIGHT_LANE_OFFSET, 1220f, -13.5f, floatArrayOf(0.75f, 0.78f, 0.82f), floatArrayOf(0.18f, 0.20f, 0.24f), 1.8f, 1.5f, 4.2f, true, false),
            TrafficVehicle(7, RoadSpline.RIGHT_LANE_OFFSET, 1480f, -12.0f, floatArrayOf(0.90f, 0.38f, 0.18f), floatArrayOf(0.95f, 0.92f, 0.88f), 2.1f, 2.4f, 6.0f, true, true),
            TrafficVehicle(8, RoadSpline.RIGHT_LANE_OFFSET, 1690f, -13.0f, floatArrayOf(0.45f, 0.22f, 0.65f), floatArrayOf(0.92f, 0.92f, 0.96f), 1.85f, 1.55f, 4.3f, true, false),
            // Slower same-lane vehicles to overtake gently
            TrafficVehicle(9, RoadSpline.LEFT_LANE_OFFSET, 280f, 8.2f, floatArrayOf(0.96f, 0.80f, 0.22f), floatArrayOf(0.15f, 0.15f, 0.18f), 1.8f, 1.55f, 4.2f, false, false),
            TrafficVehicle(10, RoadSpline.LEFT_LANE_OFFSET, 860f, 7.5f, floatArrayOf(0.88f, 0.90f, 0.92f), floatArrayOf(0.22f, 0.28f, 0.35f), 2.05f, 2.35f, 5.8f, false, true),
            TrafficVehicle(11, RoadSpline.LEFT_LANE_OFFSET, 1380f, 8.6f, floatArrayOf(0.22f, 0.64f, 0.72f), floatArrayOf(0.92f, 0.95f, 0.98f), 1.85f, 1.6f, 4.4f, false, false),
        )
    }
}
