package com.vibemusic.app.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class AmbientSoundType(val label: String, val subtitle: String) {
    OFF("Выкл", "Только музыка"),
    RAIN("Дождь", "Шум дождя за окном"),
    VINYL("Винил", "Тёплый треск пластинки"),
    BROWN_NOISE("Глубокий шум", "Фокус, самолёт и сон"),
    WIND("Ночной ветер", "Мягкий атмосферный поток"),
    FIREPLACE("Костёр", "Уютное потрескивание")
}

data class AmbientSoundState(
    val type: AmbientSoundType = AmbientSoundType.OFF,
    val volume: Float = 0.25f,
    val isActive: Boolean = false
)

class AmbientSoundEngine(
    @Suppress("UNUSED_PARAMETER") context: Context,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(AmbientSoundState())
    val state: StateFlow<AmbientSoundState> = _state.asStateFlow()

    @Volatile
    private var currentVolume: Float = 0.25f

    private var playJob: Job? = null
    private var audioTrack: AudioTrack? = null

    fun setSound(type: AmbientSoundType) {
        if (type == AmbientSoundType.OFF) {
            stopInternal()
            _state.value = _state.value.copy(type = AmbientSoundType.OFF, isActive = false)
            return
        }
        if (_state.value.type == type && _state.value.isActive) return
        _state.value = _state.value.copy(type = type, isActive = true)
        startSynthesis(type)
    }

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        currentVolume = clamped
        _state.value = _state.value.copy(volume = clamped)
    }

    fun release() {
        stopInternal()
        _state.value = _state.value.copy(type = AmbientSoundType.OFF, isActive = false)
    }

    private fun stopInternal() {
        playJob?.cancel()
        playJob = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    private fun startSynthesis(type: AmbientSoundType) {
        stopInternal()
        playJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return@launch
            val bufferSamples = (minBuf / 2).coerceAtLeast(1024)
            val pcm = ShortArray(bufferSamples)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSamples * 2 * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            audioTrack = track
            val started = runCatching { track.play(); true }.getOrDefault(false)
            if (!started) {
                runCatching { track.release() }
                audioTrack = null
                return@launch
            }

            var brown = 0f
            var low = 0f
            var prev = 0f
            var lfoPhase = 0.0
            val rng = Random(System.currentTimeMillis())

            try {
                while (isActive) {
                    val gain = (currentVolume * 0.42f).coerceIn(0f, 0.6f)
                    for (i in pcm.indices) {
                        val white = rng.nextFloat() * 2f - 1f
                        val sample: Float = when (type) {
                            AmbientSoundType.BROWN_NOISE -> {
                                brown = ((brown + 0.03f * white) / 1.03f).coerceIn(-1f, 1f)
                                brown * 2.2f
                            }
                            AmbientSoundType.RAIN -> {
                                brown = ((brown + 0.045f * white) / 1.045f).coerceIn(-1f, 1f)
                                val hp = white - prev * 0.7f
                                prev = white
                                val drop = if (rng.nextFloat() < 0.0018f) (rng.nextFloat() - 0.5f) * 0.9f else 0f
                                (brown * 1.4f + hp * 0.24f + drop)
                            }
                            AmbientSoundType.VINYL -> {
                                low = low * 0.95f + white * 0.05f
                                val pop = if (rng.nextFloat() < 0.0012f) (rng.nextFloat() * 2f - 1f) * 0.75f else 0f
                                val microCrackle = if (rng.nextFloat() < 0.008f) (rng.nextFloat() * 2f - 1f) * 0.14f else 0f
                                (low * 0.22f + pop + microCrackle)
                            }
                            AmbientSoundType.WIND -> {
                                lfoPhase += (2.0 * PI * 0.12) / sampleRate
                                if (lfoPhase > 2.0 * PI) lfoPhase -= 2.0 * PI
                                val mod = (0.45 + 0.55 * (0.5 + 0.5 * sin(lfoPhase))).toFloat()
                                low = low * 0.965f + white * 0.035f
                                low * 2.3f * mod
                            }
                            AmbientSoundType.FIREPLACE -> {
                                brown = ((brown + 0.025f * white) / 1.025f).coerceIn(-1f, 1f)
                                val snap = if (rng.nextFloat() < 0.0022f) (rng.nextFloat() * 2f - 1f) * 0.85f else 0f
                                (brown * 1.9f + snap * 0.5f)
                            }
                            AmbientSoundType.OFF -> 0f
                        }
                        val scaled = (sample * gain * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        pcm[i] = scaled.toShort()
                    }
                    val written = runCatching { track.write(pcm, 0, pcm.size) }.getOrDefault(-1)
                    if (written < 0) break
                }
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.stop()
                    track.release()
                }
            }
        }
    }
}
