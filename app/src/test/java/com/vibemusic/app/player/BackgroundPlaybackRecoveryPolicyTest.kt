package com.vibemusic.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackgroundPlaybackRecoveryPolicyTest {
    @Test
    fun advancesToNextItemUpToConsecutiveCap() {
        val policy = BackgroundPlaybackRecoveryPolicy(maxConsecutiveSkips = 3)
        assertEquals(1, policy.nextIndexAfterError(0, 5, hasNextItem = true, repeatAll = false))
        assertEquals(2, policy.nextIndexAfterError(1, 5, hasNextItem = true, repeatAll = false))
        assertEquals(3, policy.nextIndexAfterError(2, 5, hasNextItem = true, repeatAll = false))
        // 4th consecutive failure stops to prevent an infinite offline loop
        assertNull(policy.nextIndexAfterError(3, 5, hasNextItem = true, repeatAll = false))
    }

    @Test
    fun resetsCounterOncePlaybackSucceeds() {
        val policy = BackgroundPlaybackRecoveryPolicy(maxConsecutiveSkips = 2)
        assertEquals(1, policy.nextIndexAfterError(0, 4, hasNextItem = true, repeatAll = false))
        assertEquals(2, policy.nextIndexAfterError(1, 4, hasNextItem = true, repeatAll = false))
        assertNull(policy.nextIndexAfterError(2, 4, hasNextItem = true, repeatAll = false))

        policy.onPlaybackActive()
        assertEquals(0, policy.currentConsecutiveSkips())
        assertEquals(3, policy.nextIndexAfterError(2, 4, hasNextItem = true, repeatAll = false))
    }

    @Test
    fun respectsQueueBoundariesAndRepeatAll() {
        val policy = BackgroundPlaybackRecoveryPolicy()
        assertNull(policy.nextIndexAfterError(0, 1, hasNextItem = false, repeatAll = true))
        assertNull(policy.nextIndexAfterError(2, 3, hasNextItem = false, repeatAll = false))
        assertEquals(0, policy.nextIndexAfterError(2, 3, hasNextItem = false, repeatAll = true))
    }
}
