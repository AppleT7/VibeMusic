package com.vibemusic.app.player

/**
 * Ensures a newly selected playback attempt is reported only after the player
 * confirms that media is actually playing. Repeated playing/resume events for
 * the same attempt do not report a second start.
 */
internal class PlaybackStartGate {
    private var reportedAttempt: Long = -1L

    fun shouldReport(attempt: Long, isPlaying: Boolean): Boolean {
        if (!isPlaying || attempt <= 0L || attempt == reportedAttempt) return false
        reportedAttempt = attempt
        return true
    }
}
