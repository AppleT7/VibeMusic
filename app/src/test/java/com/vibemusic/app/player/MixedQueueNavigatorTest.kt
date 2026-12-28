package com.vibemusic.app.player

import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MixedQueueNavigatorTest {

    private fun track(
        id: Long,
        source: TrackSource,
        filePath: String = "/music/$id.mp3",
        uri: String = "file://$filePath"
    ) = TrackEntity(
        id = id,
        title = "Track $id",
        artist = "Artist $id",
        uri = uri,
        filePath = filePath,
        source = source,
        durationMs = 180_000L
    )

    @Test
    fun nextSkipsSyncedPlaceholdersInMixedQueue() {
        val q = listOf(
            track(1, TrackSource.DOWNLOADED),
            track(2, TrackSource.SYNCED, filePath = "", uri = "vibemusic-sync://2"),
            track(3, TrackSource.LOCAL, uri = "content://media/3")
        )
        val next = MixedQueueNavigator.nextIndex(q, 0, MixedRepeatMode.OFF) {
            it.source != TrackSource.SYNCED
        }
        assertEquals(2, next)
    }

    @Test
    fun nextReturnsNullAtEndWhenRepeatOffAndWrapsWhenRepeatAll() {
        val q = listOf(
            track(1, TrackSource.LOCAL, uri = "content://media/1"),
            track(2, TrackSource.DOWNLOADED),
            track(3, TrackSource.SYNCED, filePath = "", uri = "vibemusic-sync://3")
        )
        assertNull(MixedQueueNavigator.nextIndex(q, 1, MixedRepeatMode.OFF) { it.source != TrackSource.SYNCED })
        assertEquals(0, MixedQueueNavigator.nextIndex(q, 1, MixedRepeatMode.ALL) { it.source != TrackSource.SYNCED })
    }

    @Test
    fun previousSkipsSyncedAndWrapsOnRepeatAll() {
        val q = listOf(
            track(1, TrackSource.SYNCED, filePath = "", uri = "vibemusic-sync://1"),
            track(2, TrackSource.DOWNLOADED),
            track(3, TrackSource.LOCAL, uri = "content://media/3")
        )
        assertEquals(1, MixedQueueNavigator.previousIndex(q, 2, MixedRepeatMode.OFF) { it.source != TrackSource.SYNCED })
        assertEquals(2, MixedQueueNavigator.previousIndex(q, 1, MixedRepeatMode.ALL) { it.source != TrackSource.SYNCED })
        assertNull(MixedQueueNavigator.previousIndex(q, 1, MixedRepeatMode.OFF) { it.source != TrackSource.SYNCED })
    }

    @Test
    fun repeatOneStaysOnCurrentPlayableTrack() {
        val q = listOf(
            track(1, TrackSource.DOWNLOADED),
            track(2, TrackSource.LOCAL, uri = "content://media/2")
        )
        assertEquals(1, MixedQueueNavigator.nextIndex(q, 1, MixedRepeatMode.ONE) { true })
        assertEquals(1, MixedQueueNavigator.previousIndex(q, 1, MixedRepeatMode.ONE) { true })
    }

    @Test
    fun buildRepairPlanDemotesMissingDownloadedAndFlagsMissingLocal() {
        val existing = setOf("/music/1.mp3")
        val tracks = listOf(
            track(1, TrackSource.DOWNLOADED, filePath = "/music/1.mp3"),
            track(2, TrackSource.DOWNLOADED, filePath = "/music/missing_dl.mp3"),
            track(3, TrackSource.LOCAL, filePath = "/sdcard/missing.mp3", uri = "file:///sdcard/missing.mp3"),
            track(4, TrackSource.LOCAL, filePath = "", uri = "content://media/4"),
            track(5, TrackSource.SYNCED, filePath = "", uri = "vibemusic-sync://5")
        )
        val plan = MixedQueueNavigator.buildRepairPlan(tracks) { it in existing }
        assertEquals(listOf(2L), plan.demoteToSyncedIds)
        assertEquals(listOf(3L), plan.missingLocalIds)
        assertEquals(2, plan.healthyCount)
    }
}
