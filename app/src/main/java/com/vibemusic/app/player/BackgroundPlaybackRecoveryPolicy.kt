package com.vibemusic.app.player

/**
 * Pure policy deciding whether background playback should auto-advance to the next
 * queue item after a track error (expired stream URL, missing file, transient Doze drop)
 * while preventing infinite skip loops when the entire queue is unreachable.
 */
class BackgroundPlaybackRecoveryPolicy(
    private val maxConsecutiveSkips: Int = DEFAULT_MAX_CONSECUTIVE_SKIPS
) {
    private var consecutiveSkips: Int = 0

    @Synchronized
    fun onPlaybackActive() {
        consecutiveSkips = 0
    }

    @Synchronized
    fun reset() {
        consecutiveSkips = 0
    }

    /**
     * Returns the next queue index to advance to, or null if auto-skip should stop
     * (single-item queue, end of queue with repeat OFF, or consecutive skip cap reached).
     */
    @Synchronized
    fun nextIndexAfterError(
        currentIndex: Int,
        queueSize: Int,
        hasNextItem: Boolean,
        repeatAll: Boolean
    ): Int? {
        if (queueSize <= 1 || currentIndex !in 0 until queueSize) return null
        if (consecutiveSkips >= maxConsecutiveSkips) return null
        val target = when {
            hasNextItem && currentIndex + 1 < queueSize -> currentIndex + 1
            repeatAll -> (currentIndex + 1) % queueSize
            else -> return null
        }
        if (target == currentIndex) return null
        consecutiveSkips += 1
        return target
    }

    @Synchronized
    fun currentConsecutiveSkips(): Int = consecutiveSkips

    companion object {
        const val DEFAULT_MAX_CONSECUTIVE_SKIPS = 3
    }
}
