package com.vibemusic.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackVolumeEnvelopeTest {
    @Test
    fun sleepFadeIsNotClobberedWhenCrossfadeIsOff() {
        val vol = PlaybackVolumeEnvelope.effectiveVolume(
            positionMs = 45_000L,
            durationMs = 180_000L,
            crossfadeSeconds = 0,
            hasNextItem = true,
            sleepFadeFactor = 0.35f
        )
        assertEquals(0.35f, vol, 0.001f)
    }

    @Test
    fun sleepFadeMultipliesWithCrossfadeEnvelope() {
        val cfOnly = PlaybackVolumeEnvelope.effectiveVolume(
            positionMs = 178_000L,
            durationMs = 180_000L,
            crossfadeSeconds = 4,
            hasNextItem = true,
            sleepFadeFactor = 1.0f
        )
        val combined = PlaybackVolumeEnvelope.effectiveVolume(
            positionMs = 178_000L,
            durationMs = 180_000L,
            crossfadeSeconds = 4,
            hasNextItem = true,
            sleepFadeFactor = 0.5f
        )
        assertEquals(0.5f, cfOnly, 0.01f)
        assertEquals(0.25f, combined, 0.01f)
    }

    @Test
    fun restoredSleepFactorReturnsFullMidTrackVolume() {
        val vol = PlaybackVolumeEnvelope.effectiveVolume(
            positionMs = 90_000L,
            durationMs = 180_000L,
            crossfadeSeconds = 4,
            hasNextItem = true,
            sleepFadeFactor = 1.0f
        )
        assertEquals(1.0f, vol, 0.001f)
        assertTrue(
            PlaybackVolumeEnvelope.crossfadeFactor(500L, 180_000L, 4, hasNextItem = false) < 0.5f
        )
    }
}
