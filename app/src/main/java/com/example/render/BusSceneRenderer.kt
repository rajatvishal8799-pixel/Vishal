package com.example.render

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.CameraMode
import com.example.game.EnvironmentMode
import com.example.game.RoadSpline
import com.example.game.SimulationEngine
import com.example.game.TrafficVehicle
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class BusSceneRenderer(
    private val engine: SimulationEngine,
) : GLSurfaceView.Renderer {

    private var litProgram = 0
    private var skyProgram = 0
    private var beamProgram = 0

    // Lit shader handles
    private var uMvp = 0
    private var uModel = 0
    private var uColorTint = 0
    private var uEmissive = 0
    private var uLightDir = 0
    private var uSunColor = 0
    private var uAmbientColor = 0
    private var uFogColor = 0
    private var uFogDensity = 0
    private var uCameraPos = 0
    private var aPos = 0
    private var aNorm = 0
    private var aColor = 0

    // Sky shader handles
    private var sAPos = 0
    private var sUTop = 0
    private var sUHorizon = 0
    private var sUSunDir = 0
    private var sUSunColor = 0
    private var sUStars = 0
    private var sUInvYawPitch = 0

    // Beam shader handles
    private var bAPos = 0
    private var bUMvp = 0
    private var bUColor = 0

    private lateinit var world: WorldGeometryFactory.StaticWorldMeshes
    private lateinit var unitBox: MeshData
    private lateinit var wheelMesh: MeshData
    private lateinit var skyQuad: FloatBuffer
    private lateinit var beamMesh: FloatBuffer

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val whiteTint = floatArrayOf(1f, 1f, 1f)

    // Smooth camera state
    private var camX = 0f
    private var camY = 6f
    private var camZ = -10f
    private var lookX = 0f
    private var lookY = 2f
    private var lookZ = 30f
    private var cameraInitialized = false
    private var lastTimeNs = 0L

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDisable(GLES20.GL_CULL_FACE) // double-sided low-poly clarity

        litProgram = linkProgram(LIT_VERT, LIT_FRAG)
        uMvp = GLES20.glGetUniformLocation(litProgram, "uMvp")
        uModel = GLES20.glGetUniformLocation(litProgram, "uModel")
        uColorTint = GLES20.glGetUniformLocation(litProgram, "uColorTint")
        uEmissive = GLES20.glGetUniformLocation(litProgram, "uEmissive")
        uLightDir = GLES20.glGetUniformLocation(litProgram, "uLightDir")
        uSunColor = GLES20.glGetUniformLocation(litProgram, "uSunColor")
        uAmbientColor = GLES20.glGetUniformLocation(litProgram, "uAmbientColor")
        uFogColor = GLES20.glGetUniformLocation(litProgram, "uFogColor")
        uFogDensity = GLES20.glGetUniformLocation(litProgram, "uFogDensity")
        uCameraPos = GLES20.glGetUniformLocation(litProgram, "uCameraPos")
        aPos = GLES20.glGetAttribLocation(litProgram, "aPos")
        aNorm = GLES20.glGetAttribLocation(litProgram, "aNorm")
        aColor = GLES20.glGetAttribLocation(litProgram, "aColor")

        skyProgram = linkProgram(SKY_VERT, SKY_FRAG)
        sAPos = GLES20.glGetAttribLocation(skyProgram, "aPos")
        sUTop = GLES20.glGetUniformLocation(skyProgram, "uTop")
        sUHorizon = GLES20.glGetUniformLocation(skyProgram, "uHorizon")
        sUSunDir = GLES20.glGetUniformLocation(skyProgram, "uSunDir")
        sUSunColor = GLES20.glGetUniformLocation(skyProgram, "uSunColor")
        sUStars = GLES20.glGetUniformLocation(skyProgram, "uStars")
        sUInvYawPitch = GLES20.glGetUniformLocation(skyProgram, "uYawPitch")

        beamProgram = linkProgram(BEAM_VERT, BEAM_FRAG)
        bAPos = GLES20.glGetAttribLocation(beamProgram, "aPos")
        bUMvp = GLES20.glGetUniformLocation(beamProgram, "uMvp")
        bUColor = GLES20.glGetUniformLocation(beamProgram, "uColor")

        world = WorldGeometryFactory.buildWorld(engine.stops)
        unitBox = MeshBuilder(512).apply { addBox(0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f) }.build()
        wheelMesh = MeshBuilder(1024).apply {
            addWheelCylinder(
                radius = 0.52f,
                width = 0.42f,
                segments = 14,
                tireColor = floatArrayOf(0.10f, 0.10f, 0.12f),
                hubColor = floatArrayOf(0.76f, 0.78f, 0.80f),
            )
        }.build()

        skyQuad = toFloatBuffer(
            floatArrayOf(
                -1f, -1f, 1f, -1f, 1f, 1f,
                -1f, -1f, 1f, 1f, -1f, 1f,
            )
        )
        // Soft ground headlight beam cone (x, y, z, alpha)
        beamMesh = toFloatBuffer(
            floatArrayOf(
                -0.3f, 0.08f, 0f, 0.42f,
                0.3f, 0.08f, 0f, 0.42f,
                2.7f, 0.06f, 24f, 0.0f,

                -0.3f, 0.08f, 0f, 0.42f,
                2.7f, 0.06f, 24f, 0.0f,
                -2.7f, 0.06f, 24f, 0.0f,
            )
        )

        lastTimeNs = System.nanoTime()
        cameraInitialized = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 58f, aspect, 0.25f, 280f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastTimeNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
        lastTimeNs = now

        engine.step(dt)
        val env = engine.environmentMode

        // Clear
        GLES20.glClearColor(env.fogColor[0], env.fogColor[1], env.fogColor[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val busWorld = RoadSpline.worldPoint(engine.busProgress, engine.busLateral)
        val roadHeading = RoadSpline.headingRad(engine.busProgress)
        val busHeading = roadHeading + engine.busHeadingOffsetRad
        val roadSlope = RoadSpline.dyDz(engine.busProgress)

        updateCamera(dt, busWorld, busHeading, roadSlope)

        // 1. Sky backdrop (no depth write)
        drawSky(env, busHeading)

        // 2. Setup lit shader uniforms
        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, camY, camZ,
            lookX, lookY, lookZ,
            0f, 1f, 0f,
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUseProgram(litProgram)
        GLES20.glUniform3fv(uLightDir, 1, env.sunDir, 0)
        GLES20.glUniform3fv(uSunColor, 1, env.sunColor, 0)
        GLES20.glUniform3fv(uAmbientColor, 1, env.ambientColor, 0)
        GLES20.glUniform3fv(uFogColor, 1, env.fogColor, 0)
        GLES20.glUniform1f(uFogDensity, env.fogDensity)
        GLES20.glUniform3f(uCameraPos, camX, camY, camZ)

        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glEnableVertexAttribArray(aNorm)
        GLES20.glEnableVertexAttribArray(aColor)

        // Static world meshes
        drawStaticMesh(world.ground, env.groundColor, emissive = 0f)
        drawStaticMesh(world.road, whiteTint, emissive = 0f)
        drawStaticMesh(world.stopMarkers, whiteTint, emissive = 0.28f)
        drawStaticMesh(world.props, whiteTint, emissive = 0f)
        drawStaticMesh(
            world.lampBulbs,
            if (env.lampsLit) floatArrayOf(1f, 0.90f, 0.55f) else floatArrayOf(0.75f, 0.75f, 0.70f),
            emissive = if (env.lampsLit) 0.92f else 0.08f,
        )

        // Traffic vehicles
        for (v in engine.traffic) {
            drawTrafficVehicle(v, env)
        }

        // Player bus (hide outer shell top/back only in cockpit so dashboard view stays crisp)
        val busHeadingDeg = (busHeading * 180.0 / PI).toFloat()
        val slopeDeg = (kotlin.math.atan(roadSlope) * 180.0 / PI).toFloat()
        drawPlayerBus(busWorld, busHeadingDeg, slopeDeg, env)

        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aNorm)
        GLES20.glDisableVertexAttribArray(aColor)

        // 3. Soft translucent headlight beam cones at night/sunset or when lights toggled on
        if (engine.headlightsOn) {
            drawHeadlightBeams(busWorld, busHeadingDeg, slopeDeg, env)
        }
    }

    private fun updateCamera(dt: Float, busWorld: FloatArray, busHeading: Float, roadSlope: Float) {
        val fwdX = sin(busHeading)
        val fwdZ = cos(busHeading)
        val rightX = cos(busHeading)
        val rightZ = -sin(busHeading)
        val shake = engine.bumpShake
        val jitterX = if (shake > 0.01f) sin(System.nanoTime() * 0.00004f) * shake * 0.35f else 0f
        val jitterY = if (shake > 0.01f) cos(System.nanoTime() * 0.00005f) * shake * 0.25f else 0f

        val targetCamX: Float
        val targetCamY: Float
        val targetCamZ: Float
        val targetLookX: Float
        val targetLookY: Float
        val targetLookZ: Float

        when (engine.cameraMode) {
            CameraMode.CHASE -> {
                targetCamX = busWorld[0] - fwdX * 12.2f + rightX * (engine.steeringInput * 0.6f) + jitterX
                targetCamY = busWorld[1] + 5.1f - roadSlope * 3.0f + jitterY
                targetCamZ = busWorld[2] - fwdZ * 12.2f + rightZ * (engine.steeringInput * 0.6f)
                targetLookX = busWorld[0] + fwdX * 14f
                targetLookY = busWorld[1] + 2.2f + roadSlope * 6f
                targetLookZ = busWorld[2] + fwdZ * 14f
            }
            CameraMode.COCKPIT -> {
                // Inside front windshield on right (Indian driver's side)
                targetCamX = busWorld[0] + fwdX * 3.2f + rightX * 0.58f + jitterX * 0.5f
                targetCamY = busWorld[1] + 2.65f + jitterY * 0.5f
                targetCamZ = busWorld[2] + fwdZ * 3.2f + rightZ * 0.58f
                targetLookX = busWorld[0] + fwdX * 38f + rightX * (engine.steeringInput * 5.5f)
                targetLookY = busWorld[1] + 2.0f + roadSlope * 18f
                targetLookZ = busWorld[2] + fwdZ * 38f + rightZ * (engine.steeringInput * 5.5f)
            }
            CameraMode.ROOFTOP -> {
                targetCamX = busWorld[0] - fwdX * 4.5f + jitterX
                targetCamY = busWorld[1] + 6.9f + jitterY
                targetCamZ = busWorld[2] - fwdZ * 4.5f
                targetLookX = busWorld[0] + fwdX * 26f
                targetLookY = busWorld[1] + 1.4f + roadSlope * 10f
                targetLookZ = busWorld[2] + fwdZ * 26f
            }
        }

        if (!cameraInitialized) {
            camX = targetCamX; camY = targetCamY; camZ = targetCamZ
            lookX = targetLookX; lookY = targetLookY; lookZ = targetLookZ
            cameraInitialized = true
        } else {
            val lerp = if (engine.cameraMode == CameraMode.COCKPIT) 1f else (dt * 8.5f).coerceAtMost(1f)
            val lookLerp = if (engine.cameraMode == CameraMode.COCKPIT) 1f else (dt * 11f).coerceAtMost(1f)
            camX += (targetCamX - camX) * lerp
            camY += (targetCamY - camY) * lerp
            camZ += (targetCamZ - camZ) * lerp
            lookX += (targetLookX - lookX) * lookLerp
            lookY += (targetLookY - lookY) * lookLerp
            lookZ += (targetLookZ - lookZ) * lookLerp
        }
    }

    private fun drawSky(env: EnvironmentMode, busHeading: Float) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(skyProgram)
        GLES20.glUniform3fv(sUTop, 1, env.skyTop, 0)
        GLES20.glUniform3fv(sUHorizon, 1, env.skyHorizon, 0)
        GLES20.glUniform3fv(sUSunDir, 1, env.sunDir, 0)
        GLES20.glUniform3fv(sUSunColor, 1, env.sunColor, 0)
        GLES20.glUniform1f(sUStars, env.starVisibility)
        GLES20.glUniform2f(sUInvYawPitch, busHeading, 0f)

        skyQuad.position(0)
        GLES20.glEnableVertexAttribArray(sAPos)
        GLES20.glVertexAttribPointer(sAPos, 2, GLES20.GL_FLOAT, false, 0, skyQuad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDisableVertexAttribArray(sAPos)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawStaticMesh(mesh: MeshData, tint: FloatArray, emissive: Float) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, identityMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, identityMatrix, 0)
        GLES20.glUniform3fv(uColorTint, 1, tint, 0)
        GLES20.glUniform1f(uEmissive, emissive)
        bindAndDraw(mesh)
    }

    private fun drawPlayerBus(
        busWorld: FloatArray,
        headingDeg: Float,
        slopeDeg: Float,
        env: EnvironmentMode,
    ) {
        val busBase = FloatArray(16)
        Matrix.setIdentityM(busBase, 0)
        Matrix.translateM(busBase, 0, busWorld[0], busWorld[1], busWorld[2])
        Matrix.rotateM(busBase, 0, headingDeg, 0f, 1f, 0f)
        Matrix.rotateM(busBase, 0, -slopeDeg, 1f, 0f, 0f)

        // Sprung body matrix (pitch/roll suspension)
        val bodyBase = FloatArray(16)
        System.arraycopy(busBase, 0, bodyBase, 0, 16)
        Matrix.rotateM(bodyBase, 0, (engine.bodyPitchRad * 180f / PI.toFloat()), 1f, 0f, 0f)
        Matrix.rotateM(bodyBase, 0, (engine.bodyRollRad * 180f / PI.toFloat()), 0f, 0f, 1f)

        val crimson = floatArrayOf(0.78f, 0.14f, 0.14f)
        val crimsonDark = floatArrayOf(0.58f, 0.09f, 0.09f)
        val cream = floatArrayOf(0.98f, 0.93f, 0.84f)
        val glass = floatArrayOf(0.11f, 0.16f, 0.22f)
        val bumper = floatArrayOf(0.68f, 0.70f, 0.74f)
        val darkTrim = floatArrayOf(0.14f, 0.15f, 0.17f)

        if (engine.cameraMode == CameraMode.COCKPIT) {
            // Render clean dashboard hood & front pillars visible from driver seat
            drawBoxTransformed(bodyBase, 0f, 1.85f, 3.85f, 2.38f, 0.34f, 0.78f, darkTrim, 0f)
            drawBoxTransformed(bodyBase, 0f, 1.50f, 4.18f, 2.48f, 0.50f, 0.20f, crimson, 0f)
            drawBoxTransformed(bodyBase, -1.16f, 2.55f, 4.02f, 0.12f, 1.4f, 0.14f, cream, 0f)
            drawBoxTransformed(bodyBase, 1.16f, 2.55f, 4.02f, 0.12f, 1.4f, 0.14f, cream, 0f)
            drawBoxTransformed(bodyBase, 0f, 3.30f, 4.02f, 2.50f, 0.18f, 0.22f, cream, 0f)
            return
        }

        // Lower crimson body (classic Gujarat highway bus livery)
        drawBoxTransformed(bodyBase, 0f, 1.25f, 0f, 2.50f, 1.42f, 8.40f, crimson, 0f)
        // Gold-cream waist accent stripe
        drawBoxTransformed(bodyBase, 0f, 1.98f, 0f, 2.54f, 0.16f, 8.44f, floatArrayOf(0.98f, 0.74f, 0.18f), 0f)
        // Upper cream cabin
        drawBoxTransformed(bodyBase, 0f, 2.66f, 0f, 2.48f, 1.22f, 8.36f, cream, 0f)
        // Dark tinted continuous side windows
        drawBoxTransformed(bodyBase, 0f, 2.66f, -0.08f, 2.52f, 0.88f, 6.80f, glass, 0.08f)
        // Front panoramic windshield
        drawBoxTransformed(bodyBase, 0f, 2.68f, 4.16f, 2.26f, 0.96f, 0.12f, glass, 0.12f)
        // Rear window
        drawBoxTransformed(bodyBase, 0f, 2.74f, -4.16f, 1.96f, 0.76f, 0.12f, glass, 0.08f)
        // Crimson lower skirt & bumpers
        drawBoxTransformed(bodyBase, 0f, 0.54f, 0f, 2.42f, 0.24f, 8.20f, crimsonDark, 0f)
        drawBoxTransformed(bodyBase, 0f, 0.62f, 4.24f, 2.56f, 0.26f, 0.22f, bumper, 0f)
        drawBoxTransformed(bodyBase, 0f, 0.62f, -4.24f, 2.56f, 0.26f, 0.22f, bumper, 0f)

        // Roof luggage rack & AC pod
        drawBoxTransformed(bodyBase, 0f, 3.38f, 0.6f, 1.48f, 0.28f, 2.15f, floatArrayOf(0.90f, 0.91f, 0.92f), 0f)
        drawBoxTransformed(bodyBase, 0f, 3.36f, -1.9f, 2.02f, 0.20f, 3.10f, darkTrim, 0f)

        // Side mirrors
        drawBoxTransformed(bodyBase, -1.42f, 2.60f, 3.92f, 0.18f, 0.44f, 0.12f, cream, 0f)
        drawBoxTransformed(bodyBase, 1.42f, 2.60f, 3.92f, 0.18f, 0.44f, 0.12f, cream, 0f)

        // Glowing headlights
        val hlColor = if (engine.headlightsOn) floatArrayOf(1.0f, 0.95f, 0.72f) else floatArrayOf(0.75f, 0.75f, 0.70f)
        val hlEmissive = if (engine.headlightsOn) 1.0f else 0.12f
        drawBoxTransformed(bodyBase, -0.84f, 1.02f, 4.21f, 0.48f, 0.24f, 0.10f, hlColor, hlEmissive)
        drawBoxTransformed(bodyBase, 0.84f, 1.02f, 4.21f, 0.48f, 0.24f, 0.10f, hlColor, hlEmissive)

        // Destination route display board above windshield (glows softly!)
        drawBoxTransformed(bodyBase, 0f, 3.16f, 4.19f, 1.45f, 0.22f, 0.08f, floatArrayOf(1.0f, 0.78f, 0.18f), 0.7f)

        // Rear taillights + brake glow
        val braking = engine.brakePressed
        val tlColor = if (braking) floatArrayOf(1.0f, 0.16f, 0.12f) else floatArrayOf(0.72f, 0.08f, 0.08f)
        val tlEmissive = when {
            braking -> 1.0f
            engine.headlightsOn || env.lampsLit -> 0.72f
            else -> 0.18f
        }
        drawBoxTransformed(bodyBase, -0.88f, 1.06f, -4.21f, 0.46f, 0.22f, 0.10f, tlColor, tlEmissive)
        drawBoxTransformed(bodyBase, 0.88f, 1.06f, -4.21f, 0.46f, 0.22f, 0.10f, tlColor, tlEmissive)

        // Four rotating wheels (front two visibly steer)
        val spinDeg = (engine.wheelSpinRad * 180f / PI.toFloat())
        val steerDeg = (engine.wheelAngleRad * 180f / PI.toFloat())
        val wheelCoords = arrayOf(
            floatArrayOf(-1.18f, 0.52f, 2.55f, 1f),
            floatArrayOf(1.18f, 0.52f, 2.55f, 1f),
            floatArrayOf(-1.18f, 0.52f, -2.45f, 0f),
            floatArrayOf(1.18f, 0.52f, -2.45f, 0f),
        )
        for (wc in wheelCoords) {
            System.arraycopy(busBase, 0, modelMatrix, 0, 16)
            Matrix.translateM(modelMatrix, 0, wc[0], wc[1], wc[2])
            if (wc[3] > 0.5f) Matrix.rotateM(modelMatrix, 0, steerDeg, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, spinDeg, 1f, 0f, 0f)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
            GLES20.glUniform3fv(uColorTint, 1, whiteTint, 0)
            GLES20.glUniform1f(uEmissive, 0f)
            bindAndDraw(wheelMesh)
        }
    }

    private fun drawTrafficVehicle(v: TrafficVehicle, env: EnvironmentMode) {
        val pos = RoadSpline.worldPoint(v.progressMeters, v.laneOffset)
        var heading = RoadSpline.headingRad(v.progressMeters)
        if (v.isOncoming) heading += PI.toFloat()
        val headingDeg = (heading * 180f / PI.toFloat())

        val base = FloatArray(16)
        Matrix.setIdentityM(base, 0)
        Matrix.translateM(base, 0, pos[0], pos[1], pos[2])
        Matrix.rotateM(base, 0, headingDeg, 0f, 1f, 0f)

        val glass = floatArrayOf(0.10f, 0.14f, 0.20f)
        if (v.isLarge) {
            drawBoxTransformed(base, 0f, v.height * 0.5f + 0.35f, 0f, v.width, v.height, v.length, v.bodyColor, 0f)
            drawBoxTransformed(base, 0f, v.height * 0.72f + 0.35f, 0f, v.width + 0.04f, v.height * 0.36f, v.length * 0.82f, glass, 0.05f)
            drawBoxTransformed(base, 0f, v.height + 0.38f, 0f, v.width * 0.96f, 0.18f, v.length * 0.94f, v.accentColor, 0f)
        } else {
            // Sedan / SUV silhouette
            drawBoxTransformed(base, 0f, 0.68f, 0f, v.width, 0.72f, v.length, v.bodyColor, 0f)
            drawBoxTransformed(base, 0f, 1.24f, -0.2f, v.width * 0.86f, 0.56f, v.length * 0.54f, v.bodyColor, 0f)
            drawBoxTransformed(base, 0f, 1.24f, -0.2f, v.width * 0.89f, 0.38f, v.length * 0.50f, glass, 0.06f)
        }
        // Lights
        val hlEm = if (env.lampsLit) 1.0f else 0.15f
        val tlEm = if (env.lampsLit) 0.85f else 0.18f
        drawBoxTransformed(base, -v.width * 0.34f, 0.78f, v.length * 0.50f + 0.03f, 0.32f, 0.18f, 0.08f, floatArrayOf(1f, 0.94f, 0.7f), hlEm)
        drawBoxTransformed(base, v.width * 0.34f, 0.78f, v.length * 0.50f + 0.03f, 0.32f, 0.18f, 0.08f, floatArrayOf(1f, 0.94f, 0.7f), hlEm)
        drawBoxTransformed(base, -v.width * 0.34f, 0.78f, -v.length * 0.50f - 0.03f, 0.32f, 0.18f, 0.08f, floatArrayOf(0.95f, 0.16f, 0.14f), tlEm)
        drawBoxTransformed(base, v.width * 0.34f, 0.78f, -v.length * 0.50f - 0.03f, 0.32f, 0.18f, 0.08f, floatArrayOf(0.95f, 0.16f, 0.14f), tlEm)

        // Wheels
        val darkWheel = floatArrayOf(0.10f, 0.10f, 0.12f)
        val wx = v.width * 0.48f
        val wz = v.length * 0.32f
        drawBoxTransformed(base, -wx, 0.36f, wz, 0.28f, 0.68f, 0.68f, darkWheel, 0f)
        drawBoxTransformed(base, wx, 0.36f, wz, 0.28f, 0.68f, 0.68f, darkWheel, 0f)
        drawBoxTransformed(base, -wx, 0.36f, -wz, 0.28f, 0.68f, 0.68f, darkWheel, 0f)
        drawBoxTransformed(base, wx, 0.36f, -wz, 0.28f, 0.68f, 0.68f, darkWheel, 0f)
    }

    private fun drawBoxTransformed(
        base: FloatArray,
        tx: Float, ty: Float, tz: Float,
        sx: Float, sy: Float, sz: Float,
        color: FloatArray,
        emissive: Float,
    ) {
        System.arraycopy(base, 0, modelMatrix, 0, 16)
        Matrix.translateM(modelMatrix, 0, tx, ty, tz)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
        GLES20.glUniform3fv(uColorTint, 1, color, 0)
        GLES20.glUniform1f(uEmissive, emissive)
        bindAndDraw(unitBox)
    }

    private fun drawHeadlightBeams(
        busWorld: FloatArray,
        headingDeg: Float,
        slopeDeg: Float,
        env: EnvironmentMode,
    ) {
        val alphaBoost = when (env) {
            EnvironmentMode.NIGHT -> 1.0f
            EnvironmentMode.SUNSET -> 0.55f
            EnvironmentMode.DAY -> 0.22f
        }
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(beamProgram)
        GLES20.glUniform4f(bUColor, 1.0f, 0.94f, 0.68f, alphaBoost)
        GLES20.glEnableVertexAttribArray(bAPos)

        for (side in floatArrayOf(-0.84f, 0.84f)) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, busWorld[0], busWorld[1], busWorld[2])
            Matrix.rotateM(modelMatrix, 0, headingDeg, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, -slopeDeg, 1f, 0f, 0f)
            Matrix.translateM(modelMatrix, 0, side, 0.08f, 4.25f)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(bUMvp, 1, false, mvpMatrix, 0)
            beamMesh.position(0)
            GLES20.glVertexAttribPointer(bAPos, 4, GLES20.GL_FLOAT, false, 0, beamMesh)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        }

        GLES20.glDisableVertexAttribArray(bAPos)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun bindAndDraw(mesh: MeshData) {
        val buf = mesh.buffer
        buf.position(0)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, MeshData.STRIDE_BYTES, buf)
        buf.position(3)
        GLES20.glVertexAttribPointer(aNorm, 3, GLES20.GL_FLOAT, false, MeshData.STRIDE_BYTES, buf)
        buf.position(6)
        GLES20.glVertexAttribPointer(aColor, 3, GLES20.GL_FLOAT, false, MeshData.STRIDE_BYTES, buf)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun toFloatBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(arr)
            position(0)
        }

    private fun linkProgram(vertSrc: String, fragSrc: String): Int {
        val vert = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
        val frag = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vert)
        GLES20.glAttachShader(program, frag)
        GLES20.glLinkProgram(program)
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val LIT_VERT = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            attribute vec3 aPos;
            attribute vec3 aNorm;
            attribute vec3 aColor;
            varying vec3 vColor;
            varying vec3 vNormal;
            varying vec3 vWorldPos;
            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = mat3(uModel) * aNorm;
                vColor = aColor;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val LIT_FRAG = """
            precision mediump float;
            uniform vec3 uColorTint;
            uniform float uEmissive;
            uniform vec3 uLightDir;
            uniform vec3 uSunColor;
            uniform vec3 uAmbientColor;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCameraPos;
            varying vec3 vColor;
            varying vec3 vNormal;
            varying vec3 vWorldPos;
            void main() {
                vec3 baseColor = vColor * uColorTint;
                vec3 n = normalize(vNormal);
                float ndl = max(dot(n, normalize(uLightDir)), 0.0);
                float hemi = 0.5 + 0.5 * n.y;
                vec3 lighting = uAmbientColor * (0.72 + 0.35 * hemi) + uSunColor * ndl * 0.85;
                vec3 lit = mix(baseColor * lighting, baseColor * 1.25, uEmissive);
                float dist = length(vWorldPos - uCameraPos);
                float fogFactor = clamp(exp(-pow(dist * uFogDensity, 1.75)), 0.0, 1.0);
                vec3 finalColor = mix(uFogColor, lit, fogFactor);
                gl_FragColor = vec4(finalColor, 1.0);
            }
        """

        private const val SKY_VERT = """
            attribute vec2 aPos;
            varying vec2 vUv;
            void main() {
                vUv = aPos * 0.5 + 0.5;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        private const val SKY_FRAG = """
            precision mediump float;
            uniform vec3 uTop;
            uniform vec3 uHorizon;
            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            uniform float uStars;
            uniform vec2 uYawPitch;
            varying vec2 vUv;
            float hash(vec2 p) {
                return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
            }
            void main() {
                float t = clamp(pow(vUv.y, 0.72), 0.0, 1.0);
                vec3 col = mix(uHorizon, uTop, t);
                // Sun/moon subtle glow disc shifted slightly with bus heading
                vec2 sunUv = vec2(0.5 + sin(uSunDir.x - uYawPitch.x) * 0.35, clamp(0.32 + uSunDir.y * 0.42, 0.15, 0.85));
                float d = distance(vUv, sunUv);
                float glow = exp(-d * 7.5) * 0.55;
                float disc = smoothstep(0.055, 0.032, d) * 0.9;
                col += uSunColor * (glow + disc);
                if (uStars > 0.01 && vUv.y > 0.42) {
                    vec2 starCell = floor(vec2(vUv.x * 110.0 + uYawPitch.x * 18.0, vUv.y * 65.0));
                    float rnd = hash(starCell);
                    if (rnd > 0.992) {
                        col += vec3(0.95, 0.97, 1.0) * uStars * (vUv.y - 0.38);
                    }
                }
                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val BEAM_VERT = """
            uniform mat4 uMvp;
            attribute vec4 aPos;
            varying float vAlpha;
            void main() {
                vAlpha = aPos.w;
                gl_Position = uMvp * vec4(aPos.xyz, 1.0);
            }
        """

        private const val BEAM_FRAG = """
            precision mediump float;
            uniform vec4 uColor;
            varying float vAlpha;
            void main() {
                gl_FragColor = vec4(uColor.rgb, vAlpha * uColor.a);
            }
        """
    }
}
