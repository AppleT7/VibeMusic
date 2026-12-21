package com.vibemusic.app

import com.vibemusic.app.data.local.PlayEventEntity
import com.vibemusic.app.data.local.StatsArtistAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsArtistAggregatorTest {

    @Test
    fun splitsCollaborationsAndDeduplicatesAcrossFormats() {
        val events = listOf(
            PlayEventEntity(id = 1, trackId = 1, title = "XXL", artist = "5opka, MellSher", listenedMs = 150_000L, completed = true),
            PlayEventEntity(id = 2, trackId = 2, title = "VPN", artist = "MellSher, 5opka", listenedMs = 120_000L, completed = true),
            PlayEventEntity(id = 3, trackId = 3, title = "Track 3", artist = "5opka & SLAVA MARLOW", listenedMs = 100_000L, completed = true),
            PlayEventEntity(id = 4, trackId = 4, title = "Track 4", artist = "5opka feat. MellSher", listenedMs = 90_000L, completed = true),
            PlayEventEntity(id = 5, trackId = 5, title = "Алмазы", artist = "5opka", listenedMs = 140_000L, completed = true),
            // Short skip should be ignored
            PlayEventEntity(id = 6, trackId = 6, title = "Skip", artist = "SkipArtist", listenedMs = 4_000L, completed = false)
        )

        val top = StatsArtistAggregator.aggregateTopArtists(events, limit = 10)
        assertEquals(3, top.size)
        assertTrue(top.none { it.artist.contains(",") })
        assertTrue(top.none { it.artist == "SkipArtist" })

        assertEquals("5opka", top[0].artist)
        assertEquals(5, top[0].plays)
        assertEquals(600_000L, top[0].totalMs)

        assertEquals("MellSher", top[1].artist)
        assertEquals(3, top[1].plays)
        assertEquals(360_000L, top[1].totalMs)

        assertEquals("SLAVA MARLOW", top[2].artist)
        assertEquals(1, top[2].plays)
        assertEquals(100_000L, top[2].totalMs)
    }

    @Test
    fun doesNotDoubleCreditSameArtistInsideOneEvent() {
        val events = listOf(
            PlayEventEntity(id = 1, trackId = 1, title = "Song", artist = "5opka, 5opka", listenedMs = 60_000L, completed = true)
        )
        val top = StatsArtistAggregator.aggregateTopArtists(events)
        assertEquals(1, top.size)
        assertEquals(1, top[0].plays)
        assertEquals(60_000L, top[0].totalMs)
    }
}
