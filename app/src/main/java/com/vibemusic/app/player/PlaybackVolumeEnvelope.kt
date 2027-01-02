package com.vibemusic.app.player

/**
 * Pure helper combining the crossfade envelope and sleep-timer fade factor
 * so crossfade progress ticks never overwrite an active sleep-timer fade-out.
 */
object PlaybackVolumeEnvelope {
    fun crossfadeFactor(
        positionMs: Long,
        durationMs: Long,
        crossfadeSeconds: Int,
        hasNextItem: Boolean
    ): Float {
        if (crossfadeSeconds <= 0 || durationMs <= crossfadeSeconds * 2500L) return 1.0f
        val cfMs = crossfadeSeconds * 1000L
        val pos = positionMs.coerceAtLeast(0L)
        return when {
            hasNextItem && durationMs - pos in 0..cfMs ->
                ((durationMs - pos).toFloat() / cfMs.toFloat()).coerceIn(0.08f, 1.0f)
            pos in 0..(cfMs / 2) ->
                (0.25f + 0.75f * (pos.toFloat() / (cfMs / 2f))).coerceIn(0.25f, 1.0f)
            else -> 1.0f
        }
    }

    fun effectiveVolume(
        positionMs: Long,
        durationMs: Long,
        crossfadeSeconds: Int,
        hasNextItem: Boolean,
        sleepFadeFactor: Float
    ): Float {
        val cf = crossfadeFactor(positionMs, durationMs, crossfadeSeconds, hasNextItem)
        val sleep = sleepFadeFactor.coerceIn(0f, 1f)
        return (cf * sleep).coerceIn(0f, 1f)
    }
}
