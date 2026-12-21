package com.vibemusic.app.player

/**
 * Limits automatic stream re-resolution attempts for a failed online track so a
 * permanently unavailable source cannot trap playback in an endless retry loop.
 */
internal class PlaybackRecoveryGate(
    private val maxAttempts: Int = 2,
    private val windowMs: Long = 45_000L
) {
    private val attempts = mutableMapOf<String, Pair<Long, Int>>()

    @Synchronized
    fun tryAcquire(key: String, nowMs: Long): Boolean {
        if (key.isBlank()) return false
        val (lastTs, count) = attempts[key] ?: (0L to 0)
        val effectiveCount = if (lastTs > 0L && nowMs - lastTs <= windowMs) count else 0
        if (effectiveCount >= maxAttempts) return false
        attempts[key] = nowMs to (effectiveCount + 1)
        if (attempts.size > 64) {
            val cutoff = nowMs - windowMs * 4L
            attempts.entries.removeAll { it.value.first < cutoff }
        }
        return true
    }

    @Synchronized
    fun clear(key: String) {
        attempts.remove(key)
    }
}
