package com.vibemusic.desktop.core

/**
 * Pure JVM audio FX presets (Slowed, Nightcore, Bass Boost, Vocal Clear, Podcast 1.5x)
 * combining VLC playback rate with a tailored 10-band equalizer curve.
 */
enum class DesktopAudioFxMode(
    val id: String,
    val label: String,
    val rate: Float,
    val preampDb: Float,
    val eqBands: List<Float>?
) {
    NORMAL(
        id = "normal",
        label = "Обычный",
        rate = 1.0f,
        preampDb = 0f,
        eqBands = null
    ),
    SLOWED_REVERB(
        id = "slowed",
        label = "Slowed",
        rate = 0.85f,
        preampDb = 1.0f,
        eqBands = listOf(4.5f, 3.8f, 2.2f, 0.5f, -1.0f, -0.5f, 1.5f, 2.8f, 3.2f, 2.5f)
    ),
    NIGHTCORE(
        id = "nightcore",
        label = "Nightcore",
        rate = 1.22f,
        preampDb = 0.5f,
        eqBands = listOf(2.0f, 1.5f, 0.5f, 0f, 1.0f, 2.2f, 3.5f, 4.2f, 4.5f, 3.8f)
    ),
    BASS_BOOST(
        id = "bass_boost",
        label = "Бас+",
        rate = 1.0f,
        preampDb = -1.0f,
        eqBands = listOf(7.5f, 6.2f, 4.0f, 1.5f, 0f, 0f, 0.5f, 1.0f, 1.2f, 0.8f)
    ),
    VOCAL_CLEAR(
        id = "vocal",
        label = "Вокал",
        rate = 1.0f,
        preampDb = 0.5f,
        eqBands = listOf(-2.0f, -1.5f, 0f, 2.5f, 4.2f, 4.5f, 3.0f, 1.5f, 0.5f, 0f)
    ),
    PODCAST(
        id = "podcast",
        label = "1.5×",
        rate = 1.5f,
        preampDb = 0f,
        eqBands = listOf(-3.0f, -2.0f, 0.5f, 3.0f, 3.8f, 3.2f, 1.5f, 0f, -1.0f, -1.5f)
    );

    companion object {
        fun fromId(raw: String?): DesktopAudioFxMode {
            val key = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == key || it.name.equals(key, ignoreCase = true) } ?: NORMAL
        }
    }
}

/**
 * Pure JVM smooth crossfade volume envelope helper.
 * Applies gentle fade-in on track start and fade-out during the final crossfadeSeconds.
 */
object DesktopCrossfadeCurve {
    fun effectiveVolume(
        baseVolume: Int,
        positionMs: Long,
        durationMs: Long,
        crossfadeSeconds: Int
    ): Int {
        val clampedBase = baseVolume.coerceIn(0, 100)
        val cf = crossfadeSeconds.coerceIn(0, 12)
        if (cf == 0 || clampedBase == 0 || durationMs < (cf * 2L + 4L) * 1000L) {
            return clampedBase
        }
        val cfMs = cf * 1000L
        val pos = positionMs.coerceIn(0L, durationMs)
        val remaining = (durationMs - pos).coerceAtLeast(0L)
        val factor = when {
            pos < cfMs -> (0.20f + 0.80f * (pos.toFloat() / cfMs.toFloat()))
            remaining < cfMs -> (0.12f + 0.88f * (remaining.toFloat() / cfMs.toFloat()))
            else -> 1.0f
        }
        return (clampedBase * factor).toInt().coerceIn(0, clampedBase)
    }
}
