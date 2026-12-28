package com.vibemusic.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsArtistAggregatorTest {

    @Test
    fun mergesCyrillicAndLatinAliasesFor5opka() {
        assertEquals("5opka", StatsArtistAggregator.normalizeArtistKey("5opka"))
        assertEquals("5opka", StatsArtistAggregator.normalizeArtistKey("Пятёрка"))
        assertEquals("5opka", StatsArtistAggregator.normalizeArtistKey("пятерка"))
        assertEquals("5opka", StatsArtistAggregator.normalizeArtistKey("Pyatyorka"))
        assertEquals("5opka", StatsArtistAggregator.normalizeArtistKey("5orka"))

        val events = listOf(
            PlayEventEntity(id = 1, trackId = 1, title = "T1", artist = "5opka", listenedMs = 60_000L),
            PlayEventEntity(id = 2, trackId = 2, title = "T2", artist = "Пятёрка", listenedMs = 60_000L),
            PlayEventEntity(id = 3, trackId = 3, title = "T3", artist = "5orka", listenedMs = 60_000L)
        )
        val top = StatsArtistAggregator.aggregateTopArtists(events)
        assertEquals(1, top.size)
        assertEquals(3, top.first().plays)
        assertEquals(180_000L, top.first().totalMs)
    }
}
