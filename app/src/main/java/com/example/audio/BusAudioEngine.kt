package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/**
 * Lightweight procedural audio synthesizer for bus diesel rumble,
 * dual-tone Indian highway horn, stop arrival chime, and bump thud.
 * Runs completely offline with zero bundled audio files or permissions.
 */
class BusAudioEngine {
    companion object {
        private const val SAMPLE_RATE = 22050
        private const val CHUNK_SAMPLES = 512
    }

    @Volatile private var running = false
    @Volatile private var muted = false
    @Volatile private var speedKmh = 0f
    @Volatile private var hornActive = false
    @Volatile private var chimeTimeLeft = 0f
    @Volatile private var bumpTimeLeft = 0f
    @Volatile private var engineActive = false

    private var workerThread: Thread? = null
    private var enginePhase = 0.0
    private var hornPhaseA = 0.0
    private var hornPhaseB = 0.0
    private var chimePhase = 0.0
    private var bumpPhase = 0.0
    private var smoothFreq = 46.0

    fun updateState(speedKmh: Float, hornActive: Boolean, muted: Boolean, engineActive: Boolean) {
        this.speedKmh = speedKmh
        this.hornActive = hornActive
        this.muted = muted
        this.engineActive = engineActive
    }

    fun triggerStopChime() {
        chimeTimeLeft = 0.55f
        chimePhase = 0.0
    }

    fun triggerBump() {
        bumpTimeLeft = 0.22f
        bumpPhase = 0.0
    }

    fun start() {
        if (running) return
        running = true
        workerThread = thread(start = true, isDaemon = true, name = "BusAudioSynth") {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(CHUNK_SAMPLES * 4)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Throwable) {
                running = false
                return@thread
            }

            try {
                track.play()
                val buf = ShortArray(CHUNK_SAMPLES)
                val twoPi = 2.0 * PI
                val invSr = 1.0 / SAMPLE_RATE

                while (running) {
                    val isMuted = muted
                    val targetFreq = 46.0 + (speedKmh.coerceIn(0f, 100f) * 0.72)
                    val hornOn = hornActive
                    val active = engineActive

                    for (i in 0 until CHUNK_SAMPLES) {
                        var sample = 0.0
                        if (!isMuted) {
                            // Warm diesel engine rumble
                            if (active) {
                                smoothFreq += (targetFreq - smoothFreq) * 0.004
                                enginePhase += twoPi * smoothFreq * invSr
                                if (enginePhase > twoPi) enginePhase -= twoPi
                                val engineAmp = 0.065 + (speedKmh.coerceIn(0f, 100f) / 100.0) * 0.06
                                sample += (sin(enginePhase) * 0.65 + sin(enginePhase * 2.0) * 0.25 + sin(enginePhase * 3.0) * 0.10) * engineAmp
                            }

                            // Classic dual-tone highway bus horn
                            if (hornOn) {
                                hornPhaseA += twoPi * 368.0 * invSr
                                hornPhaseB += twoPi * 464.0 * invSr
                                if (hornPhaseA > twoPi) hornPhaseA -= twoPi
                                if (hornPhaseB > twoPi) hornPhaseB -= twoPi
                                val h1 = sin(hornPhaseA) + 0.35 * sin(hornPhaseA * 2.0)
                                val h2 = sin(hornPhaseB) + 0.35 * sin(hornPhaseB * 2.0)
                                sample += (h1 + h2) * 0.18
                            }

                            // Pleasant ascending stop arrival chime
                            if (chimeTimeLeft > 0f) {
                                val f = when {
                                    chimeTimeLeft > 0.36f -> 523.25 // C5
                                    chimeTimeLeft > 0.18f -> 659.25 // E5
                                    else -> 783.99                  // G5
                                }
                                chimePhase += twoPi * f * invSr
                                val env = (chimeTimeLeft / 0.55f).coerceIn(0f, 1f)
                                sample += sin(chimePhase) * 0.22 * env
                                chimeTimeLeft -= invSr.toFloat()
                            }

                            // Short low thud on traffic bump
                            if (bumpTimeLeft > 0f) {
                                val env = (bumpTimeLeft / 0.22f).coerceIn(0f, 1f)
                                bumpPhase += twoPi * (90.0 * env + 36.0) * invSr
                                sample += sin(bumpPhase) * 0.34 * env
                                bumpTimeLeft -= invSr.toFloat()
                            }
                        }

                        val clamped = (sample.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt()
                        buf[i] = clamped.toShort()
                    }
                    track.write(buf, 0, CHUNK_SAMPLES)
                }
            } catch (_: Throwable) {
                // Swallow cleanly on teardown
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun pause() {
        running = false
        workerThread?.interrupt()
        workerThread = null
    }

    fun release() {
        pause()
    }
}
