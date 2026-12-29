package com.example.game

import androidx.annotation.StringRes
import com.example.R

enum class EnvironmentMode(
    val skyTop: FloatArray,
    val skyHorizon: FloatArray,
    val fogColor: FloatArray,
    val fogDensity: Float,
    val ambientColor: FloatArray,
    val sunColor: FloatArray,
    val sunDir: FloatArray,
    val groundColor: FloatArray,
    val hillColor: FloatArray,
    val defaultHeadlights: Boolean,
    val lampsLit: Boolean,
    val starVisibility: Float,
) {
    DAY(
        skyTop = floatArrayOf(0.24f, 0.59f, 0.91f),
        skyHorizon = floatArrayOf(0.76f, 0.90f, 0.99f),
        fogColor = floatArrayOf(0.74f, 0.87f, 0.97f),
        fogDensity = 0.0052f,
        ambientColor = floatArrayOf(0.56f, 0.60f, 0.64f),
        sunColor = floatArrayOf(1.00f, 0.97f, 0.88f),
        sunDir = floatArrayOf(0.42f, 0.82f, 0.38f),
        groundColor = floatArrayOf(0.30f, 0.48f, 0.22f),
        hillColor = floatArrayOf(0.26f, 0.41f, 0.25f),
        defaultHeadlights = false,
        lampsLit = false,
        starVisibility = 0.0f,
    ),
    SUNSET(
        skyTop = floatArrayOf(0.24f, 0.17f, 0.38f),
        skyHorizon = floatArrayOf(0.98f, 0.56f, 0.22f),
        fogColor = floatArrayOf(0.92f, 0.54f, 0.29f),
        fogDensity = 0.0068f,
        ambientColor = floatArrayOf(0.45f, 0.32f, 0.30f),
        sunColor = floatArrayOf(1.00f, 0.66f, 0.32f),
        sunDir = floatArrayOf(-0.68f, 0.28f, 0.68f),
        groundColor = floatArrayOf(0.28f, 0.31f, 0.16f),
        hillColor = floatArrayOf(0.28f, 0.22f, 0.22f),
        defaultHeadlights = true,
        lampsLit = true,
        starVisibility = 0.2f,
    ),
    NIGHT(
        skyTop = floatArrayOf(0.03f, 0.05f, 0.13f),
        skyHorizon = floatArrayOf(0.09f, 0.14f, 0.28f),
        fogColor = floatArrayOf(0.06f, 0.09f, 0.19f),
        fogDensity = 0.0085f,
        ambientColor = floatArrayOf(0.16f, 0.20f, 0.32f),
        sunColor = floatArrayOf(0.35f, 0.42f, 0.65f),
        sunDir = floatArrayOf(0.25f, 0.72f, -0.55f),
        groundColor = floatArrayOf(0.09f, 0.15f, 0.10f),
        hillColor = floatArrayOf(0.07f, 0.10f, 0.16f),
        defaultHeadlights = true,
        lampsLit = true,
        starVisibility = 1.0f,
    ),
}

enum class CameraMode(@StringRes val labelRes: Int) {
    CHASE(R.string.cam_chase),
    COCKPIT(R.string.cam_cockpit),
    ROOFTOP(R.string.cam_rooftop),
}

enum class Gear(val badge: String) {
    REVERSE("R"),
    NEUTRAL("N"),
    DRIVE("D"),
}

data class RouteStop(
    val id: Int,
    @StringRes val nameRes: Int,
    val progressMeters: Float,
    val isVisited: Boolean = false,
)

data class TrafficVehicle(
    val id: Int,
    val laneOffset: Float,
    var progressMeters: Float,
    val baseSpeedMps: Float,
    val bodyColor: FloatArray,
    val accentColor: FloatArray,
    val width: Float,
    val height: Float,
    val length: Float,
    val isOncoming: Boolean,
    val isLarge: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TrafficVehicle) return false
        return id == other.id
    }

    override fun hashCode(): Int = id
}

data class MiniMapMarker(
    val relX: Float, // right relative to bus forward, normalized in radar range
    val relZ: Float, // forward relative to bus forward, normalized in radar range
    val kind: MarkerKind,
)

enum class MarkerKind {
    ROAD_POINT,
    STOP_UPCOMING,
    STOP_DONE,
    TRAFFIC_ONCOMING,
    TRAFFIC_AHEAD,
}

sealed class GameEvent {
    data class StopBoarded(val stopNameRes: Int) : GameEvent()
    data object CollisionBump : GameEvent()
    data class CameraChanged(val mode: CameraMode) : GameEvent()
    data object TripCompleted : GameEvent()
}

data class GameHudState(
    val speedKmh: Int = 0,
    val gear: Gear = Gear.NEUTRAL,
    val steeringNormalized: Float = 0f,
    val environmentMode: EnvironmentMode = EnvironmentMode.DAY,
    val cameraMode: CameraMode = CameraMode.CHASE,
    val headlightsOn: Boolean = false,
    val isMuted: Boolean = false,
    val showModeOverlay: Boolean = true,
    val hasStartedOnce: Boolean = false,
    val isTripComplete: Boolean = false,
    val distanceKm: Float = 0f,
    val totalDistanceKm: Float = RoadSpline.ROUTE_LENGTH / 1000f,
    val progressFraction: Float = 0f,
    @StringRes val nextStopNameRes: Int = R.string.stop_malvan,
    val nextStopDistanceMeters: Int = 560,
    val isAtStopZone: Boolean = false,
    val stopsCompleted: Int = 1,
    val totalStops: Int = 4,
    val collisionsCount: Int = 0,
    val elapsedSeconds: Int = 0,
    val isBraking: Boolean = false,
    val hornActive: Boolean = false,
    val busYawDeg: Float = 0f,
    val miniMapPoints: List<MiniMapMarker> = emptyList(),
)
