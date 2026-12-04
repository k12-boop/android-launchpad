package com.example.data.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.sin

/**
 * Synthesizes the warm, resonant 15-second Class Connect Bell alarm
 * (6 repeating 2.5s cycles of D4 -> A3 -> E4 with gentle 2x triangle harmonic overtone)
 * using native Android AudioTrack PCM synthesis.
 */
object BellAudioEngine {
    private const val SAMPLE_RATE = 44100
    private const val DURATION_SECONDS = 15.0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    @Volatile
    private var playbackJob: Job? = null
    @Volatile
    private var activeTrack: AudioTrack? = null
    @Volatile
    private var lastPlayedAtMs: Long = 0L

    private data class BellStrike(
        val freq: Double,
        val startSec: Double,
        val durationSec: Double,
        val peakGain: Double,
    )

    fun play(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && (_isPlaying.value || now - lastPlayedAtMs < 2_000L)) {
            return
        }
        if (force && _isPlaying.value) {
            stop()
        }
        lastPlayedAtMs = now
        _isPlaying.value = true

        playbackJob = scope.launch {
            var track: AudioTrack? = null
            try {
                val strikes = buildList {
                    for (cycle in 0 until 6) {
                        val base = cycle * 2.5
                        add(BellStrike(293.66, base + 0.00, 0.95, 0.30)) // D4
                        add(BellStrike(220.00, base + 0.42, 1.05, 0.26)) // A3
                        add(BellStrike(329.63, base + 0.88, 1.45, 0.32)) // E4
                    }
                }

                val minBufBytes = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(4096)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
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
                    .setBufferSizeInBytes(minBufBytes * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                activeTrack = track
                track.play()

                val totalSamples = (SAMPLE_RATE * DURATION_SECONDS).toInt()
                val chunkSize = 2048
                val buffer = ShortArray(chunkSize)
                var sampleIndex = 0

                while (isActive && sampleIndex < totalSamples) {
                    val remaining = (totalSamples - sampleIndex).coerceAtMost(chunkSize)
                    for (i in 0 until remaining) {
                        val t = (sampleIndex + i).toDouble() / SAMPLE_RATE
                        var mix = 0.0
                        for (s in strikes) {
                            val dt = t - s.startSec
                            if (dt in 0.0..s.durationSec) {
                                val attack = (dt / 0.03).coerceAtMost(1.0)
                                val decay1 = exp(-4.8 * dt / s.durationSec)
                                val fundamental = sin(2.0 * PI * s.freq * dt) * attack * decay1 * s.peakGain

                                val overtoneDur = s.durationSec * 0.55
                                val overtone = if (dt <= overtoneDur) {
                                    val decay2 = exp(-6.2 * dt / overtoneDur)
                                    val tri = (2.0 / PI) * asin(sin(2.0 * PI * (s.freq * 2.0) * dt))
                                    tri * attack * decay2 * (s.peakGain * 0.28)
                                } else {
                                    0.0
                                }
                                mix += fundamental + overtone
                            }
                        }
                        val clamped = mix.coerceIn(-0.95, 0.95)
                        buffer[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
                    }
                    val written = track.write(buffer, 0, remaining)
                    if (written < 0) break
                    sampleIndex += remaining
                }
            } catch (_: Exception) {
                // Gracefully handle audio unavailable on headless/muted devices
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Exception) {
                }
                if (activeTrack === track) {
                    activeTrack = null
                }
                _isPlaying.value = false
            }
        }
    }

    fun stop() {
        playbackJob?.cancel()
        playbackJob = null
        try {
            activeTrack?.pause()
            activeTrack?.flush()
            activeTrack?.stop()
            activeTrack?.release()
        } catch (_: Exception) {
        }
        activeTrack = null
        _isPlaying.value = false
    }
}
