package com.example.game

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Parametric curved highway representing the Santrampur - Gothib route
 * through scenic Mahisagar hills.
 *
 * Progress coordinate `z` increases forward from 0m (Santrampur Depot)
 * to ROUTE_LENGTH (Gothib Stand).
 */
object RoadSpline {
    const val ROUTE_LENGTH = 1800f
    const val ROAD_HALF_WIDTH = 5.4f
    const val SHOULDER_HALF_WIDTH = 7.4f
    const val LEFT_LANE_OFFSET = -2.45f  // Indian left-hand drive lane (player)
    const val RIGHT_LANE_OFFSET = 2.45f  // Oncoming traffic lane

    fun centerX(z: Float): Float {
        val t = z * 0.0048f
        return 34f * sin(t) +
            16f * sin(t * 2.15f + 0.9f) +
            8f * (cos(t * 0.55f) - 1f) -
            16f * sin(0.9f)
    }

    fun elevationY(z: Float): Float {
        val t = z * 0.0055f
        // Gentle rolling Mahisagar hills; flat near start & end depot
        val edgeFade = smoothStep(0f, 90f, z) * smoothStep(ROUTE_LENGTH, ROUTE_LENGTH - 90f, z)
        return edgeFade * (3.6f * sin(t) + 1.4f * sin(t * 2.3f + 1.1f))
    }

    fun dxDz(z: Float): Float {
        val eps = 0.5f
        return (centerX(z + eps) - centerX(z - eps)) / (2f * eps)
    }

    fun dyDz(z: Float): Float {
        val eps = 0.5f
        return (elevationY(z + eps) - elevationY(z - eps)) / (2f * eps)
    }

    /** Heading angle around Y axis (0 means pointing along +Z). */
    fun headingRad(z: Float): Float = atan2(dxDz(z), 1f)

    /** World point at longitudinal progress z and lateral offset (right = positive). */
    fun worldPoint(z: Float, lateral: Float, yExtra: Float = 0f): FloatArray {
        val cx = centerX(z)
        val cy = elevationY(z) + yExtra
        val dxdz = dxDz(z)
        val len = sqrt(1f + dxdz * dxdz)
        // Right normal in XZ plane perpendicular to forward tangent (dxdz, 1)
        // Forward = (dxdz, 1) / len  => Right = (1, -dxdz) / len
        val rx = 1f / len
        val rz = -dxdz / len
        return floatArrayOf(
            cx + lateral * rx,
            cy,
            z + lateral * rz,
        )
    }

    fun forwardVector(z: Float): FloatArray {
        val dxdz = dxDz(z)
        val dydz = dyDz(z)
        val len = sqrt(dxdz * dxdz + dydz * dydz + 1f)
        return floatArrayOf(dxdz / len, dydz / len, 1f / len)
    }

    fun rightVector(z: Float): FloatArray {
        val dxdz = dxDz(z)
        val len = sqrt(1f + dxdz * dxdz)
        return floatArrayOf(1f / len, 0f, -dxdz / len)
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val denom = (edge1 - edge0).takeIf { it != 0f } ?: 1f
        val t = ((x - edge0) / denom).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
