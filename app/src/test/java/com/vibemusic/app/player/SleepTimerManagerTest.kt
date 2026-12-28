package com.vibemusic.app.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerManagerTest {

    @Test
    fun ignoresNonPositiveMinutes() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            var finished = 0
            val manager = SleepTimerManager(
                scope = scope,
                dispatcher = Dispatchers.Unconfined,
                delayFn = {}
            ) { finished++ }
            manager.startTimerMinutes(0)
            assertFalse(manager.state.value.isActive)
            manager.startTimerMinutes(-5)
            assertFalse(manager.state.value.isActive)
            assertEquals(0, finished)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun countsDownFadesVolumeAndFiresOnce() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val volumes = mutableListOf<Float>()
            var finished = 0
            val manager = SleepTimerManager(
                scope = scope,
                onVolumeFactor = { volumes += it },
                dispatcher = Dispatchers.Unconfined,
                delayFn = {}
            ) { finished++ }

            manager.startTimerMinutes(1)
            assertFalse(manager.state.value.isActive)
            assertEquals(1, finished)
            assertTrue(volumes.any { it < 0.2f })
            assertEquals(1.0f, volumes.last(), 0.001f)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun stopAtEndOfTrackConsumesOnlyOnce() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            var finished = 0
            val manager = SleepTimerManager(
                scope = scope,
                dispatcher = Dispatchers.Unconfined,
                delayFn = {}
            ) { finished++ }

            manager.setStopAtEndOfTrack()
            assertTrue(manager.state.value.stopAtEndOfTrack)
            assertTrue(manager.onTrackEndedIfNeeded())
            assertFalse(manager.onTrackEndedIfNeeded())
            assertEquals(1, finished)
        } finally {
            scope.cancel()
        }
    }
}
