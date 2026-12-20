package com.vibemusic.app.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStartGateTest {
    @Test
    fun reportsOnlyOnceAfterActualPlaybackForEachAttempt() {
        val gate = PlaybackStartGate()

        assertFalse(gate.shouldReport(attempt = 1L, isPlaying = false))
        assertTrue(gate.shouldReport(attempt = 1L, isPlaying = true))

        // Duplicate playing callbacks and pause/resume reuse the same attempt.
        assertFalse(gate.shouldReport(attempt = 1L, isPlaying = true))
        assertFalse(gate.shouldReport(attempt = 1L, isPlaying = false))
        assertFalse(gate.shouldReport(attempt = 1L, isPlaying = true))

        // A newly selected item (including a reselected/repeated track) is a new attempt.
        assertTrue(gate.shouldReport(attempt = 2L, isPlaying = true))
        assertFalse(gate.shouldReport(attempt = 2L, isPlaying = true))
        // Delayed callbacks from an older attempt must not reopen an earlier gate.
        assertFalse(gate.shouldReport(attempt = 1L, isPlaying = true))
    }

    @Test
    fun ignoresInvalidAttemptIds() {
        val gate = PlaybackStartGate()
        assertFalse(gate.shouldReport(attempt = 0L, isPlaying = true))
        assertFalse(gate.shouldReport(attempt = -1L, isPlaying = true))
    }
}