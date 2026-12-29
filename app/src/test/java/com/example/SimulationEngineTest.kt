package com.example

import com.example.game.CameraMode
import com.example.game.EnvironmentMode
import com.example.game.Gear
import com.example.game.RoadSpline
import com.example.game.SimulationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulationEngineTest {

    @Test
    fun `initial state shows environment overlay on Santrampur route`() {
        val engine = SimulationEngine()
        val hud = engine.hudState.value
        assertTrue(hud.showModeOverlay)
        assertEquals(0, hud.speedKmh)
        assertEquals(Gear.NEUTRAL, hud.gear)
        assertEquals(1, hud.stopsCompleted)
        assertEquals(4, hud.totalStops)
    }

    @Test
    fun `selecting night mode enables headlights and dismisses overlay`() {
        val engine = SimulationEngine()
        engine.selectEnvironment(EnvironmentMode.NIGHT)
        assertFalse(engine.showModeOverlay)
        assertTrue(engine.headlightsOn)
        assertEquals(EnvironmentMode.NIGHT, engine.environmentMode)
    }

    @Test
    fun `accelerating moves bus forward and braking reverses when stopped`() {
        val engine = SimulationEngine()
        engine.selectEnvironment(EnvironmentMode.DAY)
        val startZ = engine.busProgress

        engine.gasPressed = true
        repeat(60) { engine.step(0.03f) }
        assertTrue("Bus should advance forward", engine.busProgress > startZ + 5f)
        assertTrue("Bus speed should be positive", engine.busSpeedMps > 5f)
        assertEquals(Gear.DRIVE, engine.hudState.value.gear)

        engine.gasPressed = false
        engine.brakePressed = true
        repeat(120) { engine.step(0.03f) }
        assertTrue("Holding brake after stop should reverse", engine.busSpeedMps < -0.5f)
        assertEquals(Gear.REVERSE, engine.hudState.value.gear)
    }

    @Test
    fun `steering changes lateral position and camera cycles cleanly`() {
        val engine = SimulationEngine()
        engine.selectEnvironment(EnvironmentMode.SUNSET)
        val startLat = engine.busLateral

        engine.gasPressed = true
        engine.steeringInput = 0.8f
        repeat(50) { engine.step(0.03f) }
        assertTrue("Bus should steer right", engine.busLateral > startLat + 1f)
        assertTrue("Bus should stay within shoulders", kotlin.math.abs(engine.busLateral) <= RoadSpline.SHOULDER_HALF_WIDTH)

        assertEquals(CameraMode.COCKPIT, engine.cycleCamera())
        assertEquals(CameraMode.ROOFTOP, engine.cycleCamera())
        assertEquals(CameraMode.CHASE, engine.cycleCamera())
    }
}
