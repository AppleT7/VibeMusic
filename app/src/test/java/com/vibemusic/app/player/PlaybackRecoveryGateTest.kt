package com.vibemusic.app.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackRecoveryGateTest {
    @Test
    fun allowsTwoAttemptsInsideWindowThenBlocks() {
        val gate = PlaybackRecoveryGate(maxAttempts = 2, windowMs = 45_000L)
        assertTrue(gate.tryAcquire("yt_abc", 1_000L))
        assertTrue(gate.tryAcquire("yt_abc", 2_000L))
        assertFalse(gate.tryAcquire("yt_abc", 3_000L))
    }

    @Test
    fun resetsBudgetAfterWindowExpires() {
        val gate = PlaybackRecoveryGate(maxAttempts = 2, windowMs = 1_000L)
        assertTrue(gate.tryAcquire("yt_abc", 1_000L))
        assertTrue(gate.tryAcquire("yt_abc", 1_500L))
        assertFalse(gate.tryAcquire("yt_abc", 2_000L))
        assertTrue(gate.tryAcquire("yt_abc", 10_000L))
    }

    @Test
    fun tracksEachRemoteIdIndependentlyAndClearsOnSuccess() {
        val gate = PlaybackRecoveryGate(maxAttempts = 1, windowMs = 10_000L)
        assertTrue(gate.tryAcquire("yt_one", 1_000L))
        assertTrue(gate.tryAcquire("yt_two", 1_000L))
        assertFalse(gate.tryAcquire("yt_one", 2_000L))
        gate.clear("yt_one")
        assertTrue(gate.tryAcquire("yt_one", 3_000L))
    }

    @Test
    fun rejectsBlankKeys() {
        val gate = PlaybackRecoveryGate()
        assertFalse(gate.tryAcquire("", 1_000L))
    }
}
