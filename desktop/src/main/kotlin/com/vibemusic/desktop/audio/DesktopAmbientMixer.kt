package com.vibemusic.desktop.audio

import java.util.EnumMap
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class AmbientSound(val label: String) {
    RAIN("Дождь"),
    VINYL("Винил"),
    FIREPLACE("Камин"),
    WIND("Ночной ветер")
}

/**
 * Pure Java procedural ambient sound mixer (no external audio assets required).
 * Gracefully becomes a no-op if audio output hardware is unavailable (e.g. headless CI).
 */
class DesktopAmbientMixer {

    private val lock = Any()
    private val volumes = EnumMap<AmbientSound, Float>(AmbientSound::class.java).apply {
        AmbientSound.entries.forEach { put(it, 0f) }
    }

    @Volatile private var running = false
    @Volatile private var released = false
    private var worker: Thread? = null

    private var rainLpL = 0f
    private var rainLpR = 0f
    private var fireLp = 0f
    private var windPhase = 0.0
    private var windLp = 0f
    private var crackleCountdown = 0
    private var crackleAmp = 0f
    private val rng = Random(42)

    fun getVolume(sound: AmbientSound): Float = synchronized(lock) { volumes[sound] ?: 0f }

    fun allVolumes(): Map<AmbientSound, Float> = synchronized(lock) {
        AmbientSound.entries.associateWith { volumes[it] ?: 0f }
    }

    fun isActive(): Boolean = synchronized(lock) {
        !released && volumes.values.any { it > 0.01f }
    }

    fun setVolume(sound: AmbientSound, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        val shouldStart: Boolean
        synchronized(lock) {
            if (released) return
            volumes[sound] = clamped
            shouldStart = volumes.values.any { it > 0.01f } && !running
        }
        if (shouldStart) {
            startWorker()
        } else if (!isActive()) {
            running = false
        }
    }

    fun stopAll() {
        synchronized(lock) {
            AmbientSound.entries.forEach { volumes[it] = 0f }
        }
        running = false
    }

    fun release() {
        synchronized(lock) {
            released = true
            AmbientSound.entries.forEach { volumes[it] = 0f }
        }
        running = false
        worker?.interrupt()
        worker = null
    }

    private fun startWorker() {
        synchronized(lock) {
            if (running || released) return
            running = true
            val thread = Thread(::runAudioLoop, "vibemusic-ambient-mixer").apply {
                isDaemon = true
                start()
            }
            worker = thread
        }
    }

    private fun runAudioLoop() {
        val sampleRate = 44100f
        val format = AudioFormat(sampleRate, 16, 2, true, false)
        val line: SourceDataLine = try {
            val info = DataLine.Info(SourceDataLine::class.java, format)
            if (!AudioSystem.isLineSupported(info)) {
                running = false
                return
            }
            (AudioSystem.getLine(info) as SourceDataLine).also {
                it.open(format, 8192)
                it.start()
            }
        } catch (_: Throwable) {
            running = false
            return
        }

        try {
            val frames = 512
            val buffer = ByteArray(frames * 4)
            while (running && !released && isActive()) {
                val snap = allVolumes()
                var offset = 0
                for (i in 0 until frames) {
                    val (l, r) = nextStereoSample(snap, sampleRate)
                    val ls = (l.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    val rs = (r.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    buffer[offset++] = (ls.toInt() and 0xFF).toByte()
                    buffer[offset++] = ((ls.toInt() shr 8) and 0xFF).toByte()
                    buffer[offset++] = (rs.toInt() and 0xFF).toByte()
                    buffer[offset++] = ((rs.toInt() shr 8) and 0xFF).toByte()
                }
                line.write(buffer, 0, buffer.size)
            }
        } catch (_: Throwable) {
            // Audio device closed or interrupted.
        } finally {
            runCatching { line.drain() }
            runCatching { line.stop() }
            runCatching { line.close() }
            running = false
        }
    }

    internal fun nextStereoSample(vols: Map<AmbientSound, Float>, sampleRate: Float): Pair<Float, Float> {
        var left = 0f
        var right = 0f

        val rainVol = vols[AmbientSound.RAIN] ?: 0f
        if (rainVol > 0.01f) {
            val wl = rng.nextFloat() * 2f - 1f
            val wr = rng.nextFloat() * 2f - 1f
            rainLpL = rainLpL * 0.88f + wl * 0.12f
            rainLpR = rainLpR * 0.88f + wr * 0.12f
            left += rainLpL * rainVol * 0.55f
            right += rainLpR * rainVol * 0.55f
        }

        val vinylVol = vols[AmbientSound.VINYL] ?: 0f
        if (vinylVol > 0.01f) {
            val hiss = (rng.nextFloat() * 2f - 1f) * 0.025f
            if (crackleCountdown > 0) {
                crackleCountdown--
                crackleAmp *= 0.65f
            } else if (rng.nextFloat() < 0.00055f) {
                crackleCountdown = 12
                crackleAmp = (rng.nextFloat() * 0.5f + 0.3f) * (if (rng.nextBoolean()) 1f else -1f)
            } else {
                crackleAmp = 0f
            }
            val v = (hiss + crackleAmp * 0.45f) * vinylVol
            left += v
            right += v
        }

        val fireVol = vols[AmbientSound.FIREPLACE] ?: 0f
        if (fireVol > 0.01f) {
            val w = rng.nextFloat() * 2f - 1f
            fireLp = fireLp * 0.96f + w * 0.04f
            val pop = if (rng.nextFloat() < 0.0003f) (rng.nextFloat() * 0.6f) else 0f
            val f = (fireLp * 0.65f + pop * 0.5f) * fireVol
            left += f
            right += f * 0.92f
        }

        val windVol = vols[AmbientSound.WIND] ?: 0f
        if (windVol > 0.01f) {
            windPhase += (2.0 * PI * 0.11) / sampleRate
            if (windPhase > 2.0 * PI) windPhase -= 2.0 * PI
            val mod = (sin(windPhase).toFloat() * 0.5f + 0.5f) * 0.65f + 0.35f
            val w = rng.nextFloat() * 2f - 1f
            windLp = windLp * 0.985f + w * 0.015f
            val sig = windLp * mod * 0.9f * windVol
            left += sig
            right += sig
        }

        return Pair(left.coerceIn(-1f, 1f), right.coerceIn(-1f, 1f))
    }

    companion object {
        /** Deterministic offline helper to verify PCM synthesis without audio hardware. */
        fun generateStereoFrame(
            sampleCount: Int,
            volumes: Map<AmbientSound, Float>,
            sampleRate: Float = 44100f
        ): Pair<FloatArray, FloatArray> {
            val mixer = DesktopAmbientMixer()
            val left = FloatArray(sampleCount)
            val right = FloatArray(sampleCount)
            for (i in 0 until sampleCount) {
                val (l, r) = mixer.nextStereoSample(volumes, sampleRate)
                left[i] = l
                right[i] = r
            }
            return left to right
        }
    }
}
