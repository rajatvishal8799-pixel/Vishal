package com.example.render

import com.example.game.RoadSpline
import com.example.game.RouteStop
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Interleaved vertex buffer layout: [px, py, pz, nx, ny, nz, r, g, b] (9 floats / vertex).
 */
class MeshData(vertices: FloatArray) {
    val vertexCount: Int = vertices.size / FLOATS_PER_VERTEX
    val buffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(vertices)
            position(0)
        }

    companion object {
        const val FLOATS_PER_VERTEX = 9
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
    }
}

class MeshBuilder(initialFloats: Int = 4096) {
    private var data = FloatArray(initialFloats)
    private var size = 0

    private fun ensure(extra: Int) {
        if (size + extra > data.size) {
            var newCap = data.size * 2
            while (newCap < size + extra) newCap *= 2
            data = data.copyOf(newCap)
        }
    }

    fun vertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float,
    ) {
        ensure(9)
        data[size++] = x
        data[size++] = y
        data[size++] = z
        data[size++] = nx
        data[size++] = ny
        data[size++] = nz
        data[size++] = r
        data[size++] = g
        data[size++] = b
    }

    fun quad(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        r: Float, g: Float, b: Float,
        explicitNx: Float? = null,
        explicitNy: Float? = null,
        explicitNz: Float? = null,
    ) {
        val nx: Float
        val ny: Float
        val nz: Float
        if (explicitNx != null && explicitNy != null && explicitNz != null) {
            nx = explicitNx; ny = explicitNy; nz = explicitNz
        } else {
            val ux = x1 - x0; val uy = y1 - y0; val uz = z1 - z0
            val vx = x2 - x0; val vy = y2 - y0; val vz = z2 - z0
            val cx = uy * vz - uz * vy
            val cy = uz * vx - ux * vz
            val cz = ux * vy - uy * vx
            val len = sqrt(cx * cx + cy * cy + cz * cz).takeIf { it > 1e-6f } ?: 1f
            nx = cx / len; ny = cy / len; nz = cz / len
        }
        vertex(x0, y0, z0, nx, ny, nz, r, g, b)
        vertex(x1, y1, z1, nx, ny, nz, r, g, b)
        vertex(x2, y2, z2, nx, ny, nz, r, g, b)
        vertex(x0, y0, z0, nx, ny, nz, r, g, b)
        vertex(x2, y2, z2, nx, ny, nz, r, g, b)
        vertex(x3, y3, z3, nx, ny, nz, r, g, b)
    }

    fun tri(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        r: Float, g: Float, b: Float,
    ) {
        val ux = x1 - x0; val uy = y1 - y0; val uz = z1 - z0
        val vx = x2 - x0; val vy = y2 - y0; val vz = z2 - z0
        val cx = uy * vz - uz * vy
        val cy = uz * vx - ux * vz
        val cz = ux * vy - uy * vx
        val len = sqrt(cx * cx + cy * cy + cz * cz).takeIf { it > 1e-6f } ?: 1f
        val nx = cx / len; val ny = cy / len; val nz = cz / len
        vertex(x0, y0, z0, nx, ny, nz, r, g, b)
        vertex(x1, y1, z1, nx, ny, nz, r, g, b)
        vertex(x2, y2, z2, nx, ny, nz, r, g, b)
    }

    fun addBox(
        cx: Float, cy: Float, cz: Float,
        w: Float, h: Float, l: Float,
        r: Float, g: Float, b: Float,
    ) {
        val x0 = cx - w * 0.5f; val x1 = cx + w * 0.5f
        val y0 = cy - h * 0.5f; val y1 = cy + h * 0.5f
        val z0 = cz - l * 0.5f; val z1 = cz + l * 0.5f

        // +Z front
        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, 0f, 0f, 1f)
        // -Z back
        quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, 0f, 0f, -1f)
        // +X right
        quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, 1f, 0f, 0f)
        // -X left
        quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, -1f, 0f, 0f)
        // +Y top
        quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, 0f, 1f, 0f)
        // -Y bottom
        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, 0f, -1f, 0f)
    }

    /** Cylinder centered at (cx, cy, cz) along X axis (ideal for wheels). */
    fun addWheelCylinder(
        radius: Float,
        width: Float,
        segments: Int,
        tireColor: FloatArray,
        hubColor: FloatArray,
    ) {
        val x0 = -width * 0.5f
        val x1 = width * 0.5f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val y0 = sin(a0) * radius; val z0 = cos(a0) * radius
            val y1 = sin(a1) * radius; val z1 = cos(a1) * radius
            val ny = sin((a0 + a1) * 0.5f)
            val nz = cos((a0 + a1) * 0.5f)
            // Tread
            quad(
                x0, y0, z0, x1, y0, z0, x1, y1, z1, x0, y1, z1,
                tireColor[0], tireColor[1], tireColor[2],
                0f, ny, nz,
            )
            // Caps with subtle hub contrast
            val useHub = (i % 2 == 0)
            val cr = if (useHub) hubColor[0] else tireColor[0] * 1.15f
            val cg = if (useHub) hubColor[1] else tireColor[1] * 1.15f
            val cb = if (useHub) hubColor[2] else tireColor[2] * 1.15f
            vertex(x1, 0f, 0f, 1f, 0f, 0f, hubColor[0], hubColor[1], hubColor[2])
            vertex(x1, y0, z0, 1f, 0f, 0f, cr, cg, cb)
            vertex(x1, y1, z1, 1f, 0f, 0f, cr, cg, cb)

            vertex(x0, 0f, 0f, -1f, 0f, 0f, hubColor[0], hubColor[1], hubColor[2])
            vertex(x0, y1, z1, -1f, 0f, 0f, cr, cg, cb)
            vertex(x0, y0, z0, -1f, 0f, 0f, cr, cg, cb)
        }
    }

    /** Vertical cone centered at (cx, yBottom..yBottom+height, cz). */
    fun addCone(
        cx: Float, yBottom: Float, cz: Float,
        radius: Float, height: Float, segments: Int,
        r: Float, g: Float, b: Float,
    ) {
        val topY = yBottom + height
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val x0 = cx + cos(a0) * radius; val z0 = cz + sin(a0) * radius
            val x1 = cx + cos(a1) * radius; val z1 = cz + sin(a1) * radius
            tri(x0, yBottom, z0, cx, topY, cz, x1, yBottom, z1, r, g, b)
        }
    }

    /** Vertical trunk/pole box-cylinder along Y axis. */
    fun addPillar(
        cx: Float, yBottom: Float, cz: Float,
        radius: Float, height: Float,
        r: Float, g: Float, b: Float,
    ) {
        addBox(cx, yBottom + height * 0.5f, cz, radius * 2f, height, radius * 2f, r, g, b)
    }

    fun build(): MeshData = MeshData(data.copyOf(size))
}

object WorldGeometryFactory {
    data class StaticWorldMeshes(
        val road: MeshData,
        val ground: MeshData,
        val props: MeshData,
        val lampBulbs: MeshData,
        val stopMarkers: MeshData,
    )

    fun buildWorld(stops: List<RouteStop>): StaticWorldMeshes {
        val roadBuilder = MeshBuilder(16384)
        val groundBuilder = MeshBuilder(16384)
        val propsBuilder = MeshBuilder(32768)
        val lampBulbBuilder = MeshBuilder(4096)
        val stopMarkerBuilder = MeshBuilder(4096)

        val step = 10f
        val maxZ = RoadSpline.ROUTE_LENGTH + 160f
        val startZ = -120f
        val hw = RoadSpline.ROAD_HALF_WIDTH
        val sw = RoadSpline.SHOULDER_HALF_WIDTH

        var z = startZ
        while (z < maxZ) {
            val z1 = (z + step).coerceAtMost(maxZ)

            // Asphalt road
            val p0L = RoadSpline.worldPoint(z, -hw, 0.04f)
            val p0R = RoadSpline.worldPoint(z, hw, 0.04f)
            val p1L = RoadSpline.worldPoint(z1, -hw, 0.04f)
            val p1R = RoadSpline.worldPoint(z1, hw, 0.04f)
            val alt = ((z / step).toInt() % 2 == 0)
            val rc = if (alt) 0.16f else 0.18f
            roadBuilder.quad(
                p0L[0], p0L[1], p0L[2],
                p0R[0], p0R[1], p0R[2],
                p1R[0], p1R[1], p1R[2],
                p1L[0], p1L[1], p1L[2],
                rc, rc, rc + 0.02f, 0f, 1f, 0f,
            )

            // Gravel shoulders
            val sh0L = RoadSpline.worldPoint(z, -sw, 0.01f)
            val sh1L = RoadSpline.worldPoint(z1, -sw, 0.01f)
            val sh0R = RoadSpline.worldPoint(z, sw, 0.01f)
            val sh1R = RoadSpline.worldPoint(z1, sw, 0.01f)
            roadBuilder.quad(
                sh0L[0], sh0L[1], sh0L[2], p0L[0], p0L[1], p0L[2],
                p1L[0], p1L[1], p1L[2], sh1L[0], sh1L[1], sh1L[2],
                0.48f, 0.42f, 0.34f, 0f, 1f, 0f,
            )
            roadBuilder.quad(
                p0R[0], p0R[1], p0R[2], sh0R[0], sh0R[1], sh0R[2],
                sh1R[0], sh1R[1], sh1R[2], p1R[0], p1R[1], p1R[2],
                0.48f, 0.42f, 0.34f, 0f, 1f, 0f,
            )

            // Solid white edge lines
            addStrip(roadBuilder, z, z1, -hw + 0.25f, 0.16f, 0.06f, 0.90f, 0.90f, 0.88f)
            addStrip(roadBuilder, z, z1, hw - 0.25f, 0.16f, 0.06f, 0.90f, 0.90f, 0.88f)

            // Dashed center line (warm yellow/white Indian highway stripe)
            if (((z / step).toInt() % 2 == 0)) {
                addStrip(roadBuilder, z + 0.8f, z1 - 1.8f, 0f, 0.24f, 0.065f, 0.96f, 0.86f, 0.42f)
            }

            // Rolling ground terrain skirts (left & right)
            val gInner = sw - 0.2f
            val gMid = 36f
            val gFar = 145f
            val hillH0 = 11f + 9f * sin(z * 0.011f) + 5f * cos(z * 0.023f)
            val hillH1 = 11f + 9f * sin(z1 * 0.011f) + 5f * cos(z1 * 0.023f)
            val hillR0 = 13f + 10f * cos(z * 0.009f) + 4f * sin(z * 0.021f)
            val hillR1 = 13f + 10f * cos(z1 * 0.009f) + 4f * sin(z1 * 0.021f)

            val gl0 = RoadSpline.worldPoint(z, -gInner, -0.02f)
            val gl1 = RoadSpline.worldPoint(z1, -gInner, -0.02f)
            val gm0L = RoadSpline.worldPoint(z, -gMid, 1.4f * sin(z * 0.018f) - 0.3f)
            val gm1L = RoadSpline.worldPoint(z1, -gMid, 1.4f * sin(z1 * 0.018f) - 0.3f)
            val gf0L = RoadSpline.worldPoint(z, -gFar, hillH0)
            val gf1L = RoadSpline.worldPoint(z1, -gFar, hillH1)

            val gr0 = RoadSpline.worldPoint(z, gInner, -0.02f)
            val gr1 = RoadSpline.worldPoint(z1, gInner, -0.02f)
            val gm0R = RoadSpline.worldPoint(z, gMid, 1.4f * cos(z * 0.017f) - 0.3f)
            val gm1R = RoadSpline.worldPoint(z1, gMid, 1.4f * cos(z1 * 0.017f) - 0.3f)
            val gf0R = RoadSpline.worldPoint(z, gFar, hillR0)
            val gf1R = RoadSpline.worldPoint(z1, gFar, hillR1)

            val tone = if (alt) 1.0f else 0.94f
            groundBuilder.quad(
                gm0L[0], gm0L[1], gm0L[2], gl0[0], gl0[1], gl0[2],
                gl1[0], gl1[1], gl1[2], gm1L[0], gm1L[1], gm1L[2],
                0.88f * tone, 0.95f * tone, 0.80f * tone,
            )
            groundBuilder.quad(
                gf0L[0], gf0L[1], gf0L[2], gm0L[0], gm0L[1], gm0L[2],
                gm1L[0], gm1L[1], gm1L[2], gf1L[0], gf1L[1], gf1L[2],
                0.70f * tone, 0.80f * tone, 0.68f * tone,
            )
            groundBuilder.quad(
                gr0[0], gr0[1], gr0[2], gm0R[0], gm0R[1], gm0R[2],
                gm1R[0], gm1R[1], gm1R[2], gr1[0], gr1[1], gr1[2],
                0.88f * tone, 0.95f * tone, 0.80f * tone,
            )
            groundBuilder.quad(
                gm0R[0], gm0R[1], gm0R[2], gf0R[0], gf0R[1], gf0R[2],
                gf1R[0], gf1R[1], gf1R[2], gm1R[0], gm1R[1], gm1R[2],
                0.70f * tone, 0.80f * tone, 0.68f * tone,
            )

            z += step
        }

        // Guardrail reflector posts & street lamps
        var pz = 0f
        var postIdx = 0
        while (pz < RoadSpline.ROUTE_LENGTH + 40f) {
            val isNearStop = stops.any { kotlin.math.abs(it.progressMeters - pz) < 18f }
            if (!isNearStop) {
                // Reflective roadside bollards
                val pL = RoadSpline.worldPoint(pz, -RoadSpline.SHOULDER_HALF_WIDTH + 0.25f, 0f)
                val pR = RoadSpline.worldPoint(pz, RoadSpline.SHOULDER_HALF_WIDTH - 0.25f, 0f)
                propsBuilder.addPillar(pL[0], pL[1], pL[2], 0.14f, 0.95f, 0.88f, 0.88f, 0.88f)
                propsBuilder.addBox(pL[0], pL[1] + 0.78f, pL[2], 0.30f, 0.16f, 0.30f, 0.92f, 0.24f, 0.18f)
                propsBuilder.addPillar(pR[0], pR[1], pR[2], 0.14f, 0.95f, 0.88f, 0.88f, 0.88f)
                propsBuilder.addBox(pR[0], pR[1] + 0.78f, pR[2], 0.30f, 0.16f, 0.30f, 0.98f, 0.74f, 0.14f)
            }

            // Street lamps every 50m alternating sides
            if (postIdx % 2 == 0) {
                val side = if ((postIdx / 2) % 2 == 0) -1f else 1f
                val lp = RoadSpline.worldPoint(pz, side * (RoadSpline.SHOULDER_HALF_WIDTH + 0.6f), 0f)
                val arm = RoadSpline.worldPoint(pz, side * (RoadSpline.SHOULDER_HALF_WIDTH - 1.1f), 6.2f)
                propsBuilder.addPillar(lp[0], lp[1], lp[2], 0.14f, 6.4f, 0.34f, 0.38f, 0.42f)
                propsBuilder.addBox(
                    (lp[0] + arm[0]) * 0.5f, lp[1] + 6.3f, (lp[2] + arm[2]) * 0.5f,
                    1.9f, 0.16f, 0.16f, 0.36f, 0.40f, 0.44f,
                )
                lampBulbBuilder.addBox(arm[0], arm[1] - 0.05f, arm[2], 0.65f, 0.22f, 0.45f, 1.0f, 0.86f, 0.52f)
            }

            pz += 25f
            postIdx++
        }

        // Stylized Gujarat trees (neem, banyan, roadside palms/conifers)
        val rng = Random(4207)
        for (i in 0 until 260) {
            val tz = -60f + rng.nextFloat() * (RoadSpline.ROUTE_LENGTH + 180f)
            val side = if (rng.nextBoolean()) 1f else -1f
            val dist = 10.5f + rng.nextFloat() * 44f
            // Keep stop shelters clear
            if (side < 0f && dist < 17f && stops.any { kotlin.math.abs(it.progressMeters - tz) < 22f }) continue
            val tp = RoadSpline.worldPoint(tz, side * dist, -0.1f)
            val scale = 0.78f + rng.nextFloat() * 0.75f
            propsBuilder.addPillar(tp[0], tp[1], tp[2], 0.34f * scale, 2.8f * scale, 0.36f, 0.24f, 0.15f)
            val gShade = 0.30f + rng.nextFloat() * 0.18f
            if (i % 3 == 0) {
                // Conifer style
                propsBuilder.addCone(tp[0], tp[1] + 2.1f * scale, tp[2], 2.2f * scale, 4.4f * scale, 7, 0.12f, gShade, 0.13f)
                propsBuilder.addCone(tp[0], tp[1] + 4.2f * scale, tp[2], 1.65f * scale, 3.6f * scale, 7, 0.15f, gShade + 0.07f, 0.15f)
            } else {
                // Rounded canopy neem/mango style
                propsBuilder.addBox(tp[0], tp[1] + 3.8f * scale, tp[2], 3.4f * scale, 2.3f * scale, 3.4f * scale, 0.16f, gShade + 0.04f, 0.14f)
                propsBuilder.addBox(tp[0], tp[1] + 5.1f * scale, tp[2], 2.3f * scale, 1.5f * scale, 2.3f * scale, 0.20f, gShade + 0.11f, 0.16f)
            }
        }

        // Bus Stop Shelters, Pull-in Bays & Village Houses around each route stop
        for (stop in stops) {
            val sz = stop.progressMeters
            // Painted stopping bay on left lane
            val bayL = RoadSpline.worldPoint(sz - 12f, -RoadSpline.SHOULDER_HALF_WIDTH + 0.1f, 0.06f)
            val bayR = RoadSpline.worldPoint(sz - 12f, -RoadSpline.ROAD_HALF_WIDTH + 0.4f, 0.06f)
            val bayL2 = RoadSpline.worldPoint(sz + 12f, -RoadSpline.SHOULDER_HALF_WIDTH + 0.1f, 0.06f)
            val bayR2 = RoadSpline.worldPoint(sz + 12f, -RoadSpline.ROAD_HALF_WIDTH + 0.4f, 0.06f)
            stopMarkerBuilder.quad(
                bayL[0], bayL[1], bayL[2], bayR[0], bayR[1], bayR[2],
                bayR2[0], bayR2[1], bayR2[2], bayL2[0], bayL2[1], bayL2[2],
                0.98f, 0.72f, 0.14f, 0f, 1f, 0f,
            )

            // Shelter structure just outside left shoulder
            val shelter = RoadSpline.worldPoint(sz, -RoadSpline.SHOULDER_HALF_WIDTH - 2.6f, 0f)
            val p1 = RoadSpline.worldPoint(sz - 4.5f, -RoadSpline.SHOULDER_HALF_WIDTH - 3.6f, 0f)
            val p2 = RoadSpline.worldPoint(sz + 4.5f, -RoadSpline.SHOULDER_HALF_WIDTH - 3.6f, 0f)
            val p3 = RoadSpline.worldPoint(sz - 4.5f, -RoadSpline.SHOULDER_HALF_WIDTH - 1.4f, 0f)
            val p4 = RoadSpline.worldPoint(sz + 4.5f, -RoadSpline.SHOULDER_HALF_WIDTH - 1.4f, 0f)
            // Concrete platform
            propsBuilder.addBox(shelter[0], shelter[1] + 0.18f, shelter[2], 3.8f, 0.36f, 11.2f, 0.76f, 0.75f, 0.72f)
            // Pillars
            propsBuilder.addPillar(p1[0], p1[1], p1[2], 0.18f, 3.6f, 0.90f, 0.88f, 0.84f)
            propsBuilder.addPillar(p2[0], p2[1], p2[2], 0.18f, 3.6f, 0.90f, 0.88f, 0.84f)
            propsBuilder.addPillar(p3[0], p3[1], p3[2], 0.18f, 3.4f, 0.90f, 0.88f, 0.84f)
            propsBuilder.addPillar(p4[0], p4[1], p4[2], 0.18f, 3.4f, 0.90f, 0.88f, 0.84f)
            // Cream/crimson shelter roof
            propsBuilder.addBox(shelter[0], shelter[1] + 3.7f, shelter[2], 4.6f, 0.42f, 11.8f, 0.80f, 0.16f, 0.16f)
            propsBuilder.addBox(shelter[0], shelter[1] + 4.0f, shelter[2], 4.0f, 0.22f, 11.2f, 0.98f, 0.93f, 0.84f)
            // Glowing shelter sign beacon
            lampBulbBuilder.addBox(shelter[0], shelter[1] + 4.45f, shelter[2], 0.9f, 0.65f, 4.4f, 1.0f, 0.82f, 0.30f)

            // Nearby roadside village shops/houses
            val houseColors = listOf(
                floatArrayOf(0.95f, 0.88f, 0.72f),
                floatArrayOf(0.86f, 0.64f, 0.48f),
                floatArrayOf(0.74f, 0.85f, 0.88f),
            )
            for (hIdx in -1..1) {
                val side = if (hIdx == 0) 1f else -1f
                val lateral = side * (16f + if (hIdx == 0) 2f else 6f)
                val hz = sz + hIdx * 18f + (if (hIdx == 0) 5f else 0f)
                val hp = RoadSpline.worldPoint(hz, lateral, 0f)
                val hc = houseColors[(stop.id + hIdx + 3) % houseColors.size]
                val hh = 4.2f + (hIdx + 1) * 0.9f
                propsBuilder.addBox(hp[0], hp[1] + hh * 0.5f, hp[2], 7.2f, hh, 8.5f, hc[0], hc[1], hc[2])
                propsBuilder.addBox(hp[0], hp[1] + hh + 0.35f, hp[2], 7.9f, 0.7f, 9.2f, 0.58f, 0.24f, 0.16f)
                // Warm lit window
                lampBulbBuilder.addBox(
                    hp[0] - side * 3.65f, hp[1] + 2.1f, hp[2],
                    0.15f, 1.3f, 2.2f, 1.0f, 0.82f, 0.48f,
                )
            }
        }

        return StaticWorldMeshes(
            road = roadBuilder.build(),
            ground = groundBuilder.build(),
            props = propsBuilder.build(),
            lampBulbs = lampBulbBuilder.build(),
            stopMarkers = stopMarkerBuilder.build(),
        )
    }

    private fun addStrip(
        builder: MeshBuilder,
        z0: Float,
        z1: Float,
        lateral: Float,
        width: Float,
        yExtra: Float,
        r: Float,
        g: Float,
        b: Float,
    ) {
        val hw = width * 0.5f
        val a = RoadSpline.worldPoint(z0, lateral - hw, yExtra)
        val bPt = RoadSpline.worldPoint(z0, lateral + hw, yExtra)
        val c = RoadSpline.worldPoint(z1, lateral + hw, yExtra)
        val d = RoadSpline.worldPoint(z1, lateral - hw, yExtra)
        builder.quad(a[0], a[1], a[2], bPt[0], bPt[1], bPt[2], c[0], c[1], c[2], d[0], d[1], d[2], r, g, b, 0f, 1f, 0f)
    }
}
