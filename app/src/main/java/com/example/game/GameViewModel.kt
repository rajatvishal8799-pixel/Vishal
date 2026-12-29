package com.example.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.BusAudioEngine
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class GameViewModel : ViewModel() {
    val engine = SimulationEngine()
    val audio = BusAudioEngine()

    val hudState: StateFlow<GameHudState> = engine.hudState
    val events: SharedFlow<GameEvent> = engine.events

    init {
        viewModelScope.launch {
            engine.hudState.collect { state ->
                audio.updateState(
                    speedKmh = state.speedKmh.toFloat(),
                    hornActive = state.hornActive,
                    muted = state.isMuted,
                    engineActive = !state.showModeOverlay && !state.isTripComplete,
                )
            }
        }
        viewModelScope.launch {
            engine.events.collect { event ->
                when (event) {
                    is GameEvent.StopBoarded -> audio.triggerStopChime()
                    is GameEvent.TripCompleted -> audio.triggerStopChime()
                    is GameEvent.CollisionBump -> audio.triggerBump()
                    is GameEvent.CameraChanged -> Unit
                }
            }
        }
    }

    fun selectEnvironment(mode: EnvironmentMode) = engine.selectEnvironment(mode)
    fun openModeOverlay() = engine.openModeOverlay()
    fun resumeDrive() = engine.resumeDrive()
    fun cycleCamera() = engine.cycleCamera()
    fun toggleHeadlights() = engine.toggleHeadlights()
    fun toggleMute() = engine.toggleMute()
    fun restartRoute() = engine.restartRoute()

    fun setSteering(normalized: Float) {
        engine.steeringInput = normalized.coerceIn(-1f, 1f)
    }

    fun setGasPressed(pressed: Boolean) {
        engine.gasPressed = pressed
    }

    fun setBrakePressed(pressed: Boolean) {
        engine.brakePressed = pressed
    }

    fun setHornPressed(pressed: Boolean) {
        engine.hornPressed = pressed
    }

    fun onResume() {
        audio.start()
    }

    fun onPause() {
        engine.gasPressed = false
        engine.brakePressed = false
        engine.hornPressed = false
        engine.steeringInput = 0f
        audio.pause()
    }

    override fun onCleared() {
        super.onCleared()
        audio.release()
    }
}
